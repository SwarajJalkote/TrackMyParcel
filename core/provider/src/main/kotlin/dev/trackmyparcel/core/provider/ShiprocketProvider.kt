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
import io.ktor.http.HttpStatusCode
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException

/**
 * Shiprocket official REST API provider (`GET /v1/external/courier/track/awb/{awb}`).
 * Requires a user-supplied Bearer token (BYOK). Never bypasses web auth or CAPTCHAs.
 */
class ShiprocketProvider(
    private val httpClient: HttpClient,
    private val tokenProvider: () -> String?,
    private val baseUrl: String = DEFAULT_BASE_URL
) : TrackingProvider {

    override val id: String = PROVIDER_ID
    override val supportedCouriers: Set<CourierId> = setOf(CourierId("shiprocket"))
    override val capability: ProviderCapability = ProviderCapability.BYOK_API

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val istZone = TimeZone.of("Asia/Kolkata")

    override fun canHandle(request: FetchRequest): Boolean =
        request.courierId in supportedCouriers &&
            !request.trackingNumber.isNullOrBlank() &&
            !tokenProvider().isNullOrBlank()

    override suspend fun fetch(request: FetchRequest): FetchResult {
        val awb = request.trackingNumber?.trim()?.takeIf { it.isNotEmpty() }
            ?: return FetchResult.Failed(SyncError.UnsupportedFormat)
        val token = tokenProvider()?.trim()?.takeIf { it.isNotEmpty() }
            ?: return FetchResult.Failed(SyncError.MissingApiKey(PROVIDER_ID))

        val endpoint = "${baseUrl.trimEnd('/')}/v1/external/courier/track/awb/$awb"
        val response = try {
            httpClient.get(endpoint) {
                header(HttpHeaders.Accept, "application/json")
                header(HttpHeaders.Authorization, "Bearer $token")
            }
        } catch (_: IOException) {
            return FetchResult.Failed(SyncError.Offline)
        } catch (e: Exception) {
            return FetchResult.Failed(SyncError.Unknown(e.message ?: "Network request failed"))
        }

        when (response.status) {
            HttpStatusCode.NotFound -> return FetchResult.Failed(SyncError.NotFound)
            HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden -> {
                return FetchResult.Failed(
                    SyncError.RequiresUserAuthOrCaptcha(
                        request.canonicalUrl ?: "https://shiprocket.co/tracking/$awb"
                    )
                )
            }
            HttpStatusCode.TooManyRequests -> {
                val retryAfter = response.headers[HttpHeaders.RetryAfter]?.toLongOrNull()
                return FetchResult.Failed(SyncError.RateLimited(retryAfter))
            }
            else -> if (response.status.value !in 200..299) {
                return FetchResult.Failed(
                    SyncError.HttpFailure(response.status.value, response.status.description)
                )
            }
        }

        val body = runCatching { response.bodyAsText() }.getOrElse {
            return FetchResult.Failed(SyncError.Unknown(it.message ?: "Unable to read response"))
        }
        val payload = runCatching { json.decodeFromString<ShiprocketTrackResponse>(body) }.getOrNull()
            ?: return FetchResult.Failed(SyncError.UnsupportedFormat)
        val data = payload.trackingData ?: return FetchResult.Failed(SyncError.NotFound)
        if (data.trackStatus == 0 && data.shipmentTrack.isEmpty() && data.shipmentTrackActivities.isEmpty()) {
            return FetchResult.Failed(SyncError.NotFound)
        }

        val summary = data.shipmentTrack.firstOrNull()
        val events = data.shipmentTrackActivities.mapNotNull { activity ->
            val occurredAt = parseTimestamp(activity.date) ?: return@mapNotNull null
            val description = activity.activity?.trim()?.takeIf { it.isNotEmpty() }
                ?: activity.status?.trim()?.takeIf { it.isNotEmpty() }
                ?: return@mapNotNull null
            val location = activity.location?.trim()?.takeIf { it.isNotEmpty() }?.let {
                GeoPlace(label = it, countryCode = "IN")
            }
            val inferredStage = StageClassifier.classify(activity.status)
                ?: StageClassifier.classify(description)
            TrackingEvent(
                id = TrackingEvent.deterministicId(request.parcelId, occurredAt, location?.label, description),
                occurredAt = occurredAt,
                description = description,
                location = location,
                inferredStage = inferredStage
            )
        }.sortedByDescending { it.occurredAt }

        val stage = when {
            data.isReturn == 1 && StageClassifier.classify(summary?.currentStatus) != ShipmentStage.DELIVERED ->
                ShipmentStage.RETURNED_TO_SENDER
            else -> StageClassifier.classify(summary?.currentStatus)
                ?: events.firstOrNull()?.inferredStage
                ?: mapStatusCode(data.shipmentStatus)
                ?: ShipmentStage.IN_TRANSIT
        }

        val destination = summary?.destination?.trim()?.takeIf { it.isNotEmpty() }?.let {
            GeoPlace(label = it, countryCode = "IN")
        }
        val origin = events.lastOrNull { it.location != null }?.location
        val currentLocation = events.firstOrNull { it.location != null }?.location
        val carrierExpectedDate = summary?.etd?.let(::parseLocalDate)
        val actualDeliveredDate = if (stage == ShipmentStage.DELIVERED) {
            events.firstOrNull { it.inferredStage == ShipmentStage.DELIVERED }
                ?.occurredAt
                ?.let { LocalDate.parse(it.toString().take(10)) }
        } else {
            null
        }

        return FetchResult.Updated(
            ProviderSnapshot(
                stage = stage,
                events = events,
                carrierExpectedDate = carrierExpectedDate,
                currentLocation = currentLocation,
                origin = origin,
                destination = destination,
                actualDeliveredDate = actualDeliveredDate,
                suggestedTitle = summary?.courierName?.takeIf { it.isNotBlank() }?.let { "$it • ${awb.takeLast(6)}" }
            )
        )
    }

    private fun mapStatusCode(code: Int?): ShipmentStage? = when (code) {
        6, 7 -> ShipmentStage.DELIVERED
        8 -> ShipmentStage.CANCELLED
        9, 10, 14, 15, 16 -> ShipmentStage.RETURNED_TO_SENDER
        17 -> ShipmentStage.OUT_FOR_DELIVERY
        18, 20, 42 -> ShipmentStage.IN_TRANSIT
        21, 22 -> ShipmentStage.DELIVERY_ATTEMPT_FAILED
        1, 2, 3, 4, 5 -> ShipmentStage.LABEL_CREATED
        else -> null
    }

    private fun parseLocalDate(raw: String): LocalDate? =
        runCatching { LocalDate.parse(raw.trim().take(10)) }.getOrNull()

    private fun parseTimestamp(raw: String?): Instant? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        // Shiprocket returns "YYYY-MM-DD HH:MM:SS" in IST.
        runCatching {
            val iso = text.replace(' ', 'T').take(19)
            return LocalDateTime.parse(iso).toInstant(istZone)
        }
        return runCatching { Instant.parse(text) }.getOrNull()
    }

    companion object {
        const val PROVIDER_ID = "shiprocket"
        const val DEFAULT_BASE_URL = "https://apiv2.shiprocket.in"
    }
}

@Serializable
internal data class ShiprocketTrackResponse(
    @SerialName("tracking_data") val trackingData: ShiprocketTrackingData? = null
)

@Serializable
internal data class ShiprocketTrackingData(
    @SerialName("track_status") val trackStatus: Int? = null,
    @SerialName("shipment_status") val shipmentStatus: Int? = null,
    @SerialName("shipment_track") val shipmentTrack: List<ShiprocketShipmentTrack> = emptyList(),
    @SerialName("shipment_track_activities") val shipmentTrackActivities: List<ShiprocketActivity> = emptyList(),
    @SerialName("is_return") val isReturn: Int? = null
)

@Serializable
internal data class ShiprocketShipmentTrack(
    @SerialName("awb_code") val awbCode: String? = null,
    @SerialName("current_status") val currentStatus: String? = null,
    val destination: String? = null,
    val etd: String? = null,
    @SerialName("courier_name") val courierName: String? = null
)

@Serializable
internal data class ShiprocketActivity(
    val date: String? = null,
    val status: String? = null,
    val activity: String? = null,
    val location: String? = null
)
