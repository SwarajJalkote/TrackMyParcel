package dev.trackmyparcel.core.data

import dev.trackmyparcel.core.model.Parcel
import dev.trackmyparcel.core.model.ParcelId
import dev.trackmyparcel.core.model.ProviderCapability
import dev.trackmyparcel.core.model.SyncError
import dev.trackmyparcel.core.provider.FetchRequest
import dev.trackmyparcel.core.provider.FetchResult
import dev.trackmyparcel.core.provider.ProviderRegistry
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import java.net.URI
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

enum class SyncTrigger(val bypassTtl: Boolean) {
    APP_OPEN(false),
    BACKGROUND_PERIODIC(false),
    USER_PULL(true),
    USER_ADD(true),
    DETAIL_OPEN(false)
}

data class SyncBatchReport(
    val attempted: Int = 0,
    val updated: Int = 0,
    val failed: Int = 0,
    val skipped: Int = 0
)

/**
 * Single owner of refresh eligibility, staleness TTL, per-host rate limits, and concurrency.
 */
class SyncEngine(
    private val repository: ParcelRepository,
    private val providerRegistry: ProviderRegistry,
    private val clock: Clock = Clock.System,
    private val appOpenTtl: Duration = 6.hours,
    private val detailOpenTtl: Duration = 15.minutes,
    private val maxConcurrency: Int = 3
) {
    private val semaphore = Semaphore(maxConcurrency)

    suspend fun refreshActiveParcels(trigger: SyncTrigger): SyncBatchReport = coroutineScope {
        val now = clock.now()
        val all = repository.getAllSnapshot()
        val active = all.filter { !it.stage.isTerminal }
        val eligible = active.filter { isEligible(it, trigger, now) }
        val skipped = active.size - eligible.size

        if (eligible.isEmpty()) {
            return@coroutineScope SyncBatchReport(skipped = skipped)
        }

        val results = eligible.map { parcel ->
            async {
                semaphore.withPermit {
                    refreshInternal(parcel, trigger)
                }
            }
        }.awaitAll()

        SyncBatchReport(
            attempted = results.size,
            updated = results.count { it is FetchResult.Updated || it is FetchResult.NotModified },
            failed = results.count { it is FetchResult.Failed },
            skipped = skipped
        )
    }

    suspend fun refreshParcel(id: ParcelId, trigger: SyncTrigger): FetchResult {
        val parcel = repository.getById(id) ?: return FetchResult.Failed(SyncError.NotFound)
        if (!trigger.bypassTtl && !isEligible(parcel, trigger, clock.now())) {
            return FetchResult.NotModified
        }
        return semaphore.withPermit { refreshInternal(parcel, trigger) }
    }

    private suspend fun refreshInternal(parcel: Parcel, trigger: SyncTrigger): FetchResult {
        val now = clock.now()
        val host = parcel.canonicalUrl?.let { runCatching { URI(it).host?.lowercase() }.getOrNull() }
        if (host != null) {
            val hostAllowedAt = repository.getHostRateLimit(host)
            if (hostAllowedAt != null && now < hostAllowedAt) {
                val remaining = (hostAllowedAt - now).inWholeSeconds.coerceAtLeast(1L)
                return FetchResult.Failed(SyncError.RateLimited(remaining))
            }
        }

        val etag = repository.getEtag(parcel.id)
        val request = FetchRequest(
            parcelId = parcel.id,
            courierId = parcel.courierId,
            canonicalUrl = parcel.canonicalUrl,
            trackingNumber = parcel.trackingNumber,
            destinationHint = parcel.destination,
            etag = etag
        )
        val provider = providerRegistry.resolve(request)
        if (provider.capability == ProviderCapability.MANUAL_ONLY) {
            return FetchResult.Failed(SyncError.UnsupportedFormat)
        }

        val result = provider.fetch(request)
        repository.applySyncResult(parcel.id, provider.capability, result, now)

        if (host != null && result is FetchResult.Failed) {
            val error = result.error
            if (error is SyncError.RateLimited) {
                val retrySecs = (error.retryAfterSeconds ?: 60L).coerceAtLeast(30L)
                repository.recordHostRateLimit(host, now + retrySecs.seconds, 1)
            }
        }
        return result
    }

    private fun isEligible(parcel: Parcel, trigger: SyncTrigger, now: Instant): Boolean {
        if (trigger.bypassTtl) return true
        if (parcel.capability == ProviderCapability.MANUAL_ONLY) return false
        val nextEligible = parcel.sync.nextEligibleAt
        if (nextEligible != null && now < nextEligible) return false
        val lastAttempt = parcel.sync.lastAttemptAt ?: return true
        val ttl = when (trigger) {
            SyncTrigger.DETAIL_OPEN -> detailOpenTtl
            SyncTrigger.APP_OPEN, SyncTrigger.BACKGROUND_PERIODIC -> appOpenTtl
            SyncTrigger.USER_PULL, SyncTrigger.USER_ADD -> Duration.ZERO
        }
        return (now - lastAttempt) >= ttl
    }
}
