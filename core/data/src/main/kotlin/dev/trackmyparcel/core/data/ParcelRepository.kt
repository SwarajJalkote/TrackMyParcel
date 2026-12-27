package dev.trackmyparcel.core.data

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import dev.trackmyparcel.core.data.db.Parcels
import dev.trackmyparcel.core.data.db.TrackMyParcelDb
import dev.trackmyparcel.core.data.db.Tracking_events
import dev.trackmyparcel.core.eta.EtaEstimator
import dev.trackmyparcel.core.model.CourierId
import dev.trackmyparcel.core.model.GeoPlace
import dev.trackmyparcel.core.model.Parcel
import dev.trackmyparcel.core.model.ParcelId
import dev.trackmyparcel.core.model.ParcelSection
import dev.trackmyparcel.core.model.ProviderCapability
import dev.trackmyparcel.core.model.ShipmentStage
import dev.trackmyparcel.core.model.SyncError
import dev.trackmyparcel.core.model.SyncMetadata
import dev.trackmyparcel.core.model.TimingStatus
import dev.trackmyparcel.core.model.TrackingEvent
import dev.trackmyparcel.core.provider.FetchResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

data class NewParcelDraft(
    val title: String,
    val trackingUrl: String,
    val canonicalUrl: String?,
    val courierId: CourierId,
    val trackingNumber: String?,
    val capability: ProviderCapability,
    val destination: GeoPlace? = null,
    val userExpectedDateOverride: LocalDate? = null,
    val notes: String? = null,
    val storeName: String? = null,
    val initialStage: ShipmentStage = ShipmentStage.AWAITING_UPDATE
)

sealed interface AddResult {
    data class Created(val parcelId: ParcelId) : AddResult
    data class Existing(val parcelId: ParcelId) : AddResult
}

data class UserParcelUpdate(
    val title: String,
    val destination: GeoPlace?,
    val userExpectedDateOverride: LocalDate?,
    val notes: String?,
    val storeName: String? = null,
    val orderedDate: LocalDate? = null,
    val trackingUrl: String? = null,
    val canonicalUrl: String? = null,
    val courierId: CourierId? = null,
    val trackingNumber: String? = null,
    val stage: ShipmentStage? = null
)

data class ImportSummary(
    val imported: Int,
    val skippedDuplicates: Int
)

@Serializable
data class BackupPayload(
    val schemaVersion: Int = 1,
    val exportedAt: Instant,
    val parcels: List<Parcel>
)

interface ParcelRepository {
    fun observeAll(): Flow<List<Parcel>>
    fun observeBySection(section: ParcelSection): Flow<List<Parcel>>
    fun observeById(id: ParcelId): Flow<Parcel?>
    suspend fun getAllSnapshot(): List<Parcel>
    suspend fun getById(id: ParcelId): Parcel?
    suspend fun getDeliveringTodayCandidates(today: LocalDate): List<Parcel>
    suspend fun getEtag(id: ParcelId): String?
    suspend fun addOrGetExisting(draft: NewParcelDraft): AddResult
    suspend fun updateUserFields(id: ParcelId, update: UserParcelUpdate)
    suspend fun updateTrackingIdentity(
        id: ParcelId,
        trackingUrl: String,
        canonicalUrl: String?,
        courierId: CourierId,
        trackingNumber: String?
    )
    suspend fun markStageManually(id: ParcelId, stage: ShipmentStage, deliveredDate: LocalDate? = null)
    suspend fun applySyncResult(id: ParcelId, capability: ProviderCapability, result: FetchResult, now: Instant)
    suspend fun markTodayNotified(ids: List<ParcelId>, date: LocalDate)
    suspend fun markStageNotified(id: ParcelId, stage: ShipmentStage)
    suspend fun restore(parcel: Parcel)
    suspend fun delete(id: ParcelId)
    suspend fun clearDelivered()
    suspend fun clearAll()
    suspend fun exportJson(): String
    suspend fun importJson(rawJson: String): ImportSummary
    suspend fun getHostRateLimit(host: String): Instant?
    suspend fun recordHostRateLimit(host: String, nextAllowedAt: Instant, consecutive429: Int)
}

/**
 * Single owner of parcel persistence, deduplication, and ETA projection.
 */
class SqlDelightParcelRepository(
    private val db: TrackMyParcelDb,
    private val etaEstimator: EtaEstimator = EtaEstimator(),
    private val clock: Clock = Clock.System,
    private val timeZoneProvider: () -> TimeZone = { TimeZone.currentSystemDefault() },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ParcelRepository {

    private val queries = db.trackMyParcelQueries
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    override fun observeAll(): Flow<List<Parcel>> {
        val parcelsFlow = queries.selectAllParcels().asFlow().mapToList(ioDispatcher)
        val eventsFlow = queries.selectAllEvents().asFlow().mapToList(ioDispatcher)
        return combine(parcelsFlow, eventsFlow) { rows, eventRows ->
            val eventsByParcel = eventRows.groupBy { it.parcel_id }
            val now = clock.now()
            val tz = timeZoneProvider()
            rows.map { row ->
                row.toDomain(
                    eventRows = eventsByParcel[row.id].orEmpty(),
                    now = now,
                    tz = tz
                )
            }
        }.distinctUntilChanged()
    }

    override fun observeBySection(section: ParcelSection): Flow<List<Parcel>> =
        observeAll().map { list -> list.filter { it.section == section } }

    override fun observeById(id: ParcelId): Flow<Parcel?> =
        observeAll().map { list -> list.firstOrNull { it.id == id } }

    override suspend fun getAllSnapshot(): List<Parcel> = withContext(ioDispatcher) {
        val rows = queries.selectAllParcels().executeAsList()
        val eventsByParcel = queries.selectAllEvents().executeAsList().groupBy { it.parcel_id }
        val now = clock.now()
        val tz = timeZoneProvider()
        rows.map { it.toDomain(eventsByParcel[it.id].orEmpty(), now, tz) }
    }

    override suspend fun getById(id: ParcelId): Parcel? = withContext(ioDispatcher) {
        val row = queries.selectParcelById(id.value).executeAsOneOrNull() ?: return@withContext null
        val events = queries.selectEventsByParcelId(id.value).executeAsList()
        row.toDomain(events, clock.now(), timeZoneProvider())
    }

    override suspend fun getDeliveringTodayCandidates(today: LocalDate): List<Parcel> {
        return getAllSnapshot().filter { parcel ->
            !parcel.stage.isTerminal &&
                parcel.sync.lastNotifiedTodayDate != today &&
                (parcel.eta.timingStatus == TimingStatus.ARRIVING_TODAY ||
                    parcel.effectiveExpectedDate == today)
        }
    }

    override suspend fun getEtag(id: ParcelId): String? = withContext(ioDispatcher) {
        queries.selectParcelById(id.value).executeAsOneOrNull()?.etag
    }

    override suspend fun addOrGetExisting(draft: NewParcelDraft): AddResult = withContext(ioDispatcher) {
        val existingByUrl = draft.canonicalUrl?.let {
            queries.selectParcelByCanonicalUrl(it).executeAsOneOrNull()
        }
        if (existingByUrl != null) return@withContext AddResult.Existing(ParcelId(existingByUrl.id))

        val existingByTracking = draft.trackingNumber?.let {
            queries.selectParcelByCourierAndTracking(draft.courierId.value, it).executeAsOneOrNull()
        }
        if (existingByTracking != null) return@withContext AddResult.Existing(ParcelId(existingByTracking.id))

        val id = ParcelId(UUID.randomUUID().toString())
        val nowMs = clock.now().toEpochMilliseconds()
        queries.insertParcel(
            id = id.value,
            title = draft.title.trim().ifEmpty { "Parcel" },
            store_name = draft.storeName?.trim()?.ifEmpty { null },
            tracking_url = draft.trackingUrl.trim(),
            canonical_url = draft.canonicalUrl,
            courier_id = draft.courierId.value,
            tracking_number = draft.trackingNumber?.trim()?.ifEmpty { null },
            capability = draft.capability.name,
            stage = draft.initialStage.name,
            origin_json = null,
            current_location_json = null,
            destination_json = draft.destination?.let { json.encodeToString(it) },
            ordered_date = null,
            carrier_expected_date = null,
            user_expected_date_override = draft.userExpectedDateOverride?.toString(),
            actual_delivered_date = null,
            notes = draft.notes?.trim()?.ifEmpty { null },
            etag = null,
            last_attempt_at = null,
            last_success_at = null,
            consecutive_failures = 0L,
            next_eligible_at = null,
            last_error_json = null,
            last_notified_today_date = null,
            last_notified_stage = null,
            created_at = nowMs,
            updated_at = nowMs
        )
        AddResult.Created(id)
    }

    override suspend fun updateUserFields(id: ParcelId, update: UserParcelUpdate) = withContext(ioDispatcher) {
        val existing = queries.selectParcelById(id.value).executeAsOneOrNull() ?: return@withContext
        val now = clock.now()
        val nextStage = update.stage ?: runCatching { ShipmentStage.valueOf(existing.stage) }
            .getOrDefault(ShipmentStage.AWAITING_UPDATE)
        val deliveredDate = when (nextStage) {
            ShipmentStage.DELIVERED -> existing.actual_delivered_date
                ?: now.toLocalDateTime(timeZoneProvider()).date.toString()
            else -> null
        }
        val nextTrackingUrl = update.trackingUrl?.trim()?.ifEmpty { null } ?: existing.tracking_url
        val nextCanonicalUrl = if (update.trackingUrl != null) {
            update.canonicalUrl?.trim()?.ifEmpty { null }
        } else {
            existing.canonical_url
        }
        val nextCourierId = update.courierId?.value?.trim()?.ifEmpty { null } ?: existing.courier_id
        val nextTrackingNumber = if (update.trackingNumber != null) {
            update.trackingNumber.trim().ifEmpty { null }
        } else {
            existing.tracking_number
        }
        queries.updateUserFields(
            title = update.title.trim().ifEmpty { "Parcel" },
            store_name = update.storeName?.trim()?.ifEmpty { null },
            tracking_url = nextTrackingUrl,
            canonical_url = nextCanonicalUrl,
            courier_id = nextCourierId,
            tracking_number = nextTrackingNumber,
            stage = nextStage.name,
            actual_delivered_date = deliveredDate,
            destination_json = update.destination?.let { json.encodeToString(it) },
            ordered_date = update.orderedDate?.toString(),
            user_expected_date_override = update.userExpectedDateOverride?.toString(),
            notes = update.notes?.trim()?.ifEmpty { null },
            updated_at = now.toEpochMilliseconds(),
            id = id.value
        )
    }

    override suspend fun updateTrackingIdentity(
        id: ParcelId,
        trackingUrl: String,
        canonicalUrl: String?,
        courierId: CourierId,
        trackingNumber: String?
    ) = withContext(ioDispatcher) {
        queries.updateTrackingIdentity(
            tracking_url = trackingUrl.trim(),
            canonical_url = canonicalUrl,
            courier_id = courierId.value,
            tracking_number = trackingNumber?.trim()?.ifEmpty { null },
            updated_at = clock.now().toEpochMilliseconds(),
            id = id.value
        )
    }

    override suspend fun markStageManually(
        id: ParcelId,
        stage: ShipmentStage,
        deliveredDate: LocalDate?
    ) = withContext(ioDispatcher) {
        val now = clock.now()
        val finalDeliveredDate = when (stage) {
            ShipmentStage.DELIVERED -> deliveredDate ?: now.toLocalDateTime(timeZoneProvider()).date
            else -> null
        }
        queries.updateStageManually(
            stage = stage.name,
            actual_delivered_date = finalDeliveredDate?.toString(),
            updated_at = now.toEpochMilliseconds(),
            id = id.value
        )
    }

    override suspend fun applySyncResult(
        id: ParcelId,
        capability: ProviderCapability,
        result: FetchResult,
        now: Instant
    ) = withContext(ioDispatcher) {
        val existing = queries.selectParcelById(id.value).executeAsOneOrNull() ?: return@withContext
        val nowMs = now.toEpochMilliseconds()
        when (result) {
            is FetchResult.Updated -> {
                val snap = result.snapshot
                val upgradedTitle = snap.suggestedTitle?.takeIf { candidate ->
                    candidate.isNotBlank() && isPlaceholderTitle(existing.title, existing.tracking_number)
                }
                val candidateUrl = snap.trackingUrl?.trim()?.takeIf { it.startsWith("https://") }
                // Only promote a discovered URL when the user did not supply one (canonical_url == null).
                val canPromoteUrl = candidateUrl != null &&
                    existing.canonical_url == null &&
                    (queries.selectParcelByCanonicalUrl(candidateUrl).executeAsOneOrNull()?.let { it.id == id.value } ?: true)
                val promotedUrl = if (canPromoteUrl) candidateUrl else null
                db.transaction {
                    queries.updateAfterSyncSuccess(
                        title = upgradedTitle,
                        storeName = snap.storeName?.trim()?.ifEmpty { null },
                        trackingUrl = promotedUrl,
                        canonicalUrl = promotedUrl,
                        stage = snap.stage.name,
                        capability = capability.name,
                        originJson = snap.origin?.let { json.encodeToString(it) },
                        currentLocationJson = snap.currentLocation?.let { json.encodeToString(it) },
                        destinationJson = snap.destination?.let { json.encodeToString(it) },
                        orderedDate = snap.orderedDate?.toString(),
                        carrierExpectedDate = snap.carrierExpectedDate?.toString(),
                        actualDeliveredDate = snap.actualDeliveredDate?.toString(),
                        etag = snap.etag,
                        lastAttemptAt = nowMs,
                        lastSuccessAt = nowMs,
                        updatedAt = nowMs,
                        id = id.value
                    )
                    for (ev in snap.events) {
                        queries.upsertEvent(
                            id = ev.id,
                            parcel_id = id.value,
                            occurred_at = ev.occurredAt.toEpochMilliseconds(),
                            description = ev.description,
                            location_json = ev.location?.let { json.encodeToString(it) },
                            inferred_stage = ev.inferredStage?.name
                        )
                    }
                }
            }
            FetchResult.NotModified -> {
                queries.updateAfterSyncNotModified(
                    last_attempt_at = nowMs,
                    last_success_at = nowMs,
                    id = id.value
                )
            }
            is FetchResult.Failed -> {
                val error = result.error
                val failures = existing.consecutive_failures.toInt() + 1
                val backoff = when {
                    error is SyncError.RateLimited -> {
                        val secs = error.retryAfterSeconds?.coerceAtLeast(30L) ?: 3600L
                        now + kotlin.time.Duration.parse("${secs}s")
                    }
                    error is SyncError.RequiresUserAuthOrCaptcha -> now + 24.hours
                    error is SyncError.UnsupportedFormat -> now + 24.hours
                    failures == 1 -> now + 15.minutes
                    failures == 2 -> now + 1.hours
                    failures == 3 -> now + 4.hours
                    failures == 4 -> now + 12.hours
                    else -> now + 24.hours
                }
                queries.updateAfterSyncFailure(
                    last_attempt_at = nowMs,
                    consecutive_failures = failures.toLong(),
                    next_eligible_at = backoff.toEpochMilliseconds(),
                    last_error_json = json.encodeToString(error),
                    id = id.value
                )
            }
        }
    }

    override suspend fun markTodayNotified(ids: List<ParcelId>, date: LocalDate) = withContext(ioDispatcher) {
        val dateStr = date.toString()
        db.transaction {
            for (id in ids) {
                queries.markTodayNotified(last_notified_today_date = dateStr, id = id.value)
            }
        }
    }

    override suspend fun markStageNotified(id: ParcelId, stage: ShipmentStage) = withContext(ioDispatcher) {
        queries.markStageNotified(last_notified_stage = stage.name, id = id.value)
    }

    override suspend fun restore(parcel: Parcel) = withContext(ioDispatcher) {
        db.transaction {
            val dup = queries.selectParcelById(parcel.id.value).executeAsOneOrNull()
            if (dup != null) return@transaction
            queries.insertParcel(
                id = parcel.id.value,
                title = parcel.title,
                store_name = parcel.storeName,
                tracking_url = parcel.trackingUrl,
                canonical_url = parcel.canonicalUrl,
                courier_id = parcel.courierId.value,
                tracking_number = parcel.trackingNumber,
                capability = parcel.capability.name,
                stage = parcel.stage.name,
                origin_json = parcel.origin?.let { json.encodeToString(it) },
                current_location_json = parcel.currentLocation?.let { json.encodeToString(it) },
                destination_json = parcel.destination?.let { json.encodeToString(it) },
                ordered_date = parcel.orderedDate?.toString(),
                carrier_expected_date = parcel.carrierExpectedDate?.toString(),
                user_expected_date_override = parcel.userExpectedDateOverride?.toString(),
                actual_delivered_date = parcel.actualDeliveredDate?.toString(),
                notes = parcel.notes,
                etag = null,
                last_attempt_at = parcel.sync.lastAttemptAt?.toEpochMilliseconds(),
                last_success_at = parcel.sync.lastSuccessAt?.toEpochMilliseconds(),
                consecutive_failures = parcel.sync.consecutiveFailures.toLong(),
                next_eligible_at = parcel.sync.nextEligibleAt?.toEpochMilliseconds(),
                last_error_json = parcel.sync.lastError?.let { json.encodeToString(it) },
                last_notified_today_date = parcel.sync.lastNotifiedTodayDate?.toString(),
                last_notified_stage = parcel.sync.lastNotifiedStage?.name,
                created_at = parcel.createdAt.toEpochMilliseconds(),
                updated_at = parcel.updatedAt.toEpochMilliseconds()
            )
            for (ev in parcel.events) {
                queries.upsertEvent(
                    id = ev.id,
                    parcel_id = parcel.id.value,
                    occurred_at = ev.occurredAt.toEpochMilliseconds(),
                    description = ev.description,
                    location_json = ev.location?.let { json.encodeToString(it) },
                    inferred_stage = ev.inferredStage?.name
                )
            }
        }
    }

    override suspend fun delete(id: ParcelId) = withContext(ioDispatcher) {
        queries.deleteParcel(id.value)
    }

    override suspend fun clearDelivered() = withContext(ioDispatcher) {
        queries.deleteDeliveredParcels()
    }

    override suspend fun clearAll() = withContext(ioDispatcher) {
        queries.deleteAllParcels()
    }

    override suspend fun exportJson(): String = withContext(ioDispatcher) {
        val payload = BackupPayload(
            schemaVersion = 1,
            exportedAt = clock.now(),
            parcels = getAllSnapshot()
        )
        json.encodeToString(payload)
    }

    override suspend fun importJson(rawJson: String): ImportSummary = withContext(ioDispatcher) {
        val payload = json.decodeFromString<BackupPayload>(rawJson)
        require(payload.schemaVersion == 1) { "Unsupported backup schema version: ${payload.schemaVersion}" }
        var imported = 0
        var skipped = 0
        db.transaction {
            for (parcel in payload.parcels) {
                val dupUrl = parcel.canonicalUrl?.let { queries.selectParcelByCanonicalUrl(it).executeAsOneOrNull() }
                val dupTrack = parcel.trackingNumber?.let {
                    queries.selectParcelByCourierAndTracking(parcel.courierId.value, it).executeAsOneOrNull()
                }
                val dupId = queries.selectParcelById(parcel.id.value).executeAsOneOrNull()
                if (dupUrl != null || dupTrack != null || dupId != null) {
                    skipped++
                    continue
                }
                queries.insertParcel(
                    id = parcel.id.value,
                    title = parcel.title,
                    store_name = parcel.storeName,
                    tracking_url = parcel.trackingUrl,
                    canonical_url = parcel.canonicalUrl,
                    courier_id = parcel.courierId.value,
                    tracking_number = parcel.trackingNumber,
                    capability = parcel.capability.name,
                    stage = parcel.stage.name,
                    origin_json = parcel.origin?.let { json.encodeToString(it) },
                    current_location_json = parcel.currentLocation?.let { json.encodeToString(it) },
                    destination_json = parcel.destination?.let { json.encodeToString(it) },
                    ordered_date = parcel.orderedDate?.toString(),
                    carrier_expected_date = parcel.carrierExpectedDate?.toString(),
                    user_expected_date_override = parcel.userExpectedDateOverride?.toString(),
                    actual_delivered_date = parcel.actualDeliveredDate?.toString(),
                    notes = parcel.notes,
                    etag = null,
                    last_attempt_at = parcel.sync.lastAttemptAt?.toEpochMilliseconds(),
                    last_success_at = parcel.sync.lastSuccessAt?.toEpochMilliseconds(),
                    consecutive_failures = parcel.sync.consecutiveFailures.toLong(),
                    next_eligible_at = parcel.sync.nextEligibleAt?.toEpochMilliseconds(),
                    last_error_json = parcel.sync.lastError?.let { json.encodeToString(it) },
                    last_notified_today_date = parcel.sync.lastNotifiedTodayDate?.toString(),
                    last_notified_stage = parcel.sync.lastNotifiedStage?.name,
                    created_at = parcel.createdAt.toEpochMilliseconds(),
                    updated_at = parcel.updatedAt.toEpochMilliseconds()
                )
                for (ev in parcel.events) {
                    queries.upsertEvent(
                        id = ev.id,
                        parcel_id = parcel.id.value,
                        occurred_at = ev.occurredAt.toEpochMilliseconds(),
                        description = ev.description,
                        location_json = ev.location?.let { json.encodeToString(it) },
                        inferred_stage = ev.inferredStage?.name
                    )
                }
                imported++
            }
        }
        ImportSummary(imported = imported, skippedDuplicates = skipped)
    }

    override suspend fun getHostRateLimit(host: String): Instant? = withContext(ioDispatcher) {
        queries.selectHostRateLimit(host).executeAsOneOrNull()?.let {
            Instant.fromEpochMilliseconds(it.next_allowed_at)
        }
    }

    override suspend fun recordHostRateLimit(host: String, nextAllowedAt: Instant, consecutive429: Int) =
        withContext(ioDispatcher) {
            queries.upsertHostRateLimit(
                host = host,
                next_allowed_at = nextAllowedAt.toEpochMilliseconds(),
                consecutive_429 = consecutive429.toLong()
            )
        }

    private fun isPlaceholderTitle(title: String, trackingNumber: String?): Boolean {
        val t = title.trim()
        if (t.isEmpty() || t.equals("Parcel", ignoreCase = true)) return true
        if (t.endsWith(" parcel", ignoreCase = true)) return true
        if (trackingNumber != null && (t == trackingNumber || t.endsWith("• ${trackingNumber.takeLast(6)}"))) return true
        if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(t)) return true // accidentally pasted date
        return false
    }

    private fun Parcels.toDomain(
        eventRows: List<Tracking_events>,
        now: Instant,
        tz: TimeZone
    ): Parcel {
        val domainStage = runCatching { ShipmentStage.valueOf(stage) }.getOrDefault(ShipmentStage.AWAITING_UPDATE)
        val domainCapability = runCatching { ProviderCapability.valueOf(capability) }
            .getOrDefault(ProviderCapability.MANUAL_ONLY)
        val origin = origin_json?.let { runCatching { json.decodeFromString<GeoPlace>(it) }.getOrNull() }
        val current = current_location_json?.let { runCatching { json.decodeFromString<GeoPlace>(it) }.getOrNull() }
        val destination = destination_json?.let { runCatching { json.decodeFromString<GeoPlace>(it) }.getOrNull() }
        val orderedDate = ordered_date?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val carrierDate = carrier_expected_date?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val overrideDate = user_expected_date_override?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val deliveredDate = actual_delivered_date?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val events = eventRows.map { row ->
            TrackingEvent(
                id = row.id,
                occurredAt = Instant.fromEpochMilliseconds(row.occurred_at),
                description = row.description,
                location = row.location_json?.let { runCatching { json.decodeFromString<GeoPlace>(it) }.getOrNull() },
                inferredStage = row.inferred_stage?.let { runCatching { ShipmentStage.valueOf(it) }.getOrNull() }
            )
        }
        val effectiveLocation = current ?: events.firstOrNull { it.location != null }?.location
        val eta = etaEstimator.estimate(
            stage = domainStage,
            carrierExpectedDate = carrierDate,
            userExpectedDateOverride = overrideDate,
            actualDeliveredDate = deliveredDate,
            currentLocation = effectiveLocation,
            destination = destination,
            events = events,
            now = now,
            timeZone = tz,
            origin = origin,
            orderedDate = orderedDate
        )
        return Parcel(
            id = ParcelId(id),
            title = title,
            storeName = store_name,
            trackingUrl = tracking_url,
            canonicalUrl = canonical_url,
            courierId = CourierId(courier_id),
            trackingNumber = tracking_number,
            capability = domainCapability,
            stage = domainStage,
            currentLocation = effectiveLocation,
            origin = origin,
            destination = destination,
            orderedDate = orderedDate,
            carrierExpectedDate = carrierDate,
            userExpectedDateOverride = overrideDate,
            actualDeliveredDate = deliveredDate,
            events = events,
            eta = eta,
            sync = SyncMetadata(
                lastAttemptAt = last_attempt_at?.let(Instant::fromEpochMilliseconds),
                lastSuccessAt = last_success_at?.let(Instant::fromEpochMilliseconds),
                consecutiveFailures = consecutive_failures.toInt(),
                nextEligibleAt = next_eligible_at?.let(Instant::fromEpochMilliseconds),
                lastError = last_error_json?.let { runCatching { json.decodeFromString<SyncError>(it) }.getOrNull() },
                lastNotifiedTodayDate = last_notified_today_date?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
                lastNotifiedStage = last_notified_stage?.let { runCatching { ShipmentStage.valueOf(it) }.getOrNull() }
            ),
            notes = notes,
            createdAt = Instant.fromEpochMilliseconds(created_at),
            updatedAt = Instant.fromEpochMilliseconds(updated_at)
        )
    }
}
