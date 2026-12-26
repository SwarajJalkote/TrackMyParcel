package dev.trackmyparcel.core.provider

import dev.trackmyparcel.core.model.CourierId
import dev.trackmyparcel.core.model.GeoPlace
import dev.trackmyparcel.core.model.ProviderCapability
import dev.trackmyparcel.core.model.ShipmentStage
import dev.trackmyparcel.core.model.SyncError
import dev.trackmyparcel.core.model.TrackingEvent
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException

/**
 * USPS Tracking API v3 REST provider (`GET /tracking/v3/tracking/{trackingNumber}?expand=DETAIL`).
 * Requires a user-supplied OAuth 2.0 Bearer token (BYOK).
 */
class UspsProvider(
    private val httpClient: HttpClient,
    private val tokenProvider: () -> String?,
    private val baseUrl: String = DEFAULT_BASE_URL
) : TrackingProvider {

    override val id: String = PROVIDER_ID
    override val supportedCouriers: Set<CourierId> = setOf(CourierId("usps"))
    override val capability: ProviderCapability = ProviderCapability.BYOK_API

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    override fun canHandle(request: FetchRequest): Boolean =
        request.courierId in supportedCouriers &&
            !request.trackingNumber.isNullOrBlank() &&
            !tokenProvider().isNullOrBlank()

    override suspend fun fetch(request: FetchRequest): FetchResult {
        val number = request.trackingNumber?.trim()?.takeIf { it.isNotEmpty() }
            ?: return FetchResult.Failed(SyncError.UnsupportedFormat)
        val token = tokenProvider()?.trim()?.takeIf { it.isNotEmpty() }
            ?: return FetchResult.Failed(SyncError.MissingApiKey(PROVIDER_ID))

        val url = "${baseUrl.trimEnd('/')}/tracking/v3/tracking/$number?expand=DETAIL"
        val response = try {
            httpClient.get(url) {
                header(HttpHeaders.Accept, "application/json")
                header(HttpHeaders.Authorization, "Bearer $token")
            }
        } catch (_: IOException) {
            return FetchResult.Failed(SyncError.Offline)
        } catch (e: Exception) {
            return FetchResult.Failed(SyncError.Unknown(e.message ?: "Network request failed"))
        }

        mapHttpFailure(
            response,
            request.canonicalUrl ?: "https://tools.usps.com/go/TrackConfirmAction?tLabels=$number"
        )?.let { return it }

        val body = runCatching { response.bodyAsText() }.getOrElse {
            return FetchResult.Failed(SyncError.Unknown(it.message ?: "Unable to read response"))
        }
        val payload = runCatching { json.decodeFromString<UspsTrackResponse>(body) }.getOrNull()
            ?: return FetchResult.Failed(SyncError.UnsupportedFormat)

        val events = payload.trackingEvents.mapNotNull { ev ->
            val occurredAt = ev.eventTimestamp?.let { runCatching { Instant.parse(it) }.getOrNull() }
                ?: return@mapNotNull null
            val description = ev.eventType?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val label = listOfNotNull(ev.eventCity, ev.eventState, ev.eventCountry ?: "US")
                .filter { it.isNotBlank() }
                .joinToString(", ")
            val location = if (label.isNotEmpty()) {
                GeoPlace(label, ev.eventCountry ?: "US", ev.eventState, ev.eventZIPCode)
            } else {
                null
            }
            TrackingEvent(
                id = TrackingEvent.deterministicId(request.parcelId, occurredAt, location?.label, description),
                occurredAt = occurredAt,
                description = description,
                location = location,
                inferredStage = StageClassifier.classify(description)
            )
        }.sortedByDescending { it.occurredAt }

        val stage = StageClassifier.classify(payload.statusCategory)
            ?: StageClassifier.classify(payload.statusSummary)
            ?: events.firstOrNull()?.inferredStage
            ?: ShipmentStage.IN_TRANSIT

        val expectedDate = payload.expectedDeliveryDate?.let {
            runCatching { LocalDate.parse(it.take(10)) }.getOrNull()
        }
        val actualDeliveredDate = if (stage == ShipmentStage.DELIVERED) {
            events.firstOrNull { it.inferredStage == ShipmentStage.DELIVERED }
                ?.occurredAt?.let { LocalDate.parse(it.toString().take(10)) }
        } else {
            null
        }

        return FetchResult.Updated(
            ProviderSnapshot(
                stage = stage,
                events = events,
                carrierExpectedDate = expectedDate,
                currentLocation = events.firstOrNull { it.location != null }?.location,
                origin = events.lastOrNull { it.location != null }?.location,
                destination = if (stage == ShipmentStage.DELIVERED) events.firstOrNull { it.location != null }?.location else null,
                actualDeliveredDate = actualDeliveredDate,
                trackingUrl = "https://tools.usps.com/go/TrackConfirmAction?tLabels=$number"
            )
        )
    }

    companion object {
        const val PROVIDER_ID = "usps"
        const val DEFAULT_BASE_URL = "https://apis.usps.com"
    }
}

@Serializable
internal data class UspsTrackResponse(
    val statusCategory: String? = null,
    val statusSummary: String? = null,
    val expectedDeliveryDate: String? = null,
    val trackingEvents: List<UspsTrackingEvent> = emptyList()
)

@Serializable
internal data class UspsTrackingEvent(
    val eventType: String? = null,
    val eventTimestamp: String? = null,
    val eventCity: String? = null,
    val eventState: String? = null,
    val eventZIPCode: String? = null,
    val eventCountry: String? = null
)
