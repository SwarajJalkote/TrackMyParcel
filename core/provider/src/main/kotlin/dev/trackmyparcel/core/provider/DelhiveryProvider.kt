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
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException

/**
 * Delhivery official REST API provider (`GET /api/v1/packages/json/?waybill={awb}`).
 * Requires a user-supplied `Token` (BYOK).
 */
class DelhiveryProvider(
    private val httpClient: HttpClient,
    private val tokenProvider: () -> String?,
    private val baseUrl: String = DEFAULT_BASE_URL
) : TrackingProvider {

    override val id: String = PROVIDER_ID
    override val supportedCouriers: Set<CourierId> = setOf(CourierId("delhivery"))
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

        val url = "${baseUrl.trimEnd('/')}/api/v1/packages/json/?waybill=$awb"
        val response = try {
            httpClient.get(url) {
                header(HttpHeaders.Accept, "application/json")
                header(HttpHeaders.Authorization, "Token $token")
            }
        } catch (_: IOException) {
            return FetchResult.Failed(SyncError.Offline)
        } catch (e: Exception) {
            return FetchResult.Failed(SyncError.Unknown(e.message ?: "Network request failed"))
        }

        mapHttpFailure(response, request.canonicalUrl ?: "https://www.delhivery.com/track/package/$awb")
            ?.let { return it }

        val body = runCatching { response.bodyAsText() }.getOrElse {
            return FetchResult.Failed(SyncError.Unknown(it.message ?: "Unable to read response"))
        }
        val payload = runCatching { json.decodeFromString<DelhiveryResponse>(body) }.getOrNull()
            ?: return FetchResult.Failed(SyncError.UnsupportedFormat)
        val shipment = payload.shipmentData.firstOrNull()?.shipment
            ?: return FetchResult.Failed(SyncError.NotFound)

        val events = shipment.scans.mapNotNull { wrapper ->
            val detail = wrapper.scanDetail ?: return@mapNotNull null
            val occurredAt = parseIstTimestamp(detail.scanTime) ?: return@mapNotNull null
            val description = detail.instructions?.trim()?.takeIf { it.isNotEmpty() }
                ?: detail.scan?.trim()?.takeIf { it.isNotEmpty() }
                ?: return@mapNotNull null
            val location = detail.scannedLocation?.trim()?.takeIf { it.isNotEmpty() }?.let {
                GeoPlace(label = it, countryCode = "IN")
            }
            val inferredStage = StageClassifier.classify(detail.scan)
                ?: StageClassifier.classify(description)
            TrackingEvent(
                id = TrackingEvent.deterministicId(request.parcelId, occurredAt, location?.label, description),
                occurredAt = occurredAt,
                description = description,
                location = location,
                inferredStage = inferredStage
            )
        }.sortedByDescending { it.occurredAt }

        val stage = StageClassifier.classify(shipment.status?.status)
            ?: StageClassifier.classify(shipment.status?.subStatus)
            ?: events.firstOrNull()?.inferredStage
            ?: ShipmentStage.IN_TRANSIT

        val origin = shipment.origin?.trim()?.takeIf { it.isNotEmpty() }?.let { GeoPlace(it, "IN") }
            ?: events.lastOrNull { it.location != null }?.location
        val destination = shipment.destination?.trim()?.takeIf { it.isNotEmpty() }?.let { GeoPlace(it, "IN") }
            ?: shipment.consignee?.city?.trim()?.takeIf { it.isNotEmpty() }?.let {
                GeoPlace(listOfNotNull(it, shipment.consignee.state).joinToString(", "), "IN", postalCode = shipment.consignee.pinCode)
            }
        val currentLocation = events.firstOrNull { it.location != null }?.location
        val expectedDate = shipment.expectedDeliveryDate?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }
        val actualDeliveredDate = if (stage == ShipmentStage.DELIVERED) {
            (events.firstOrNull { it.inferredStage == ShipmentStage.DELIVERED }?.occurredAt
                ?: parseIstTimestamp(shipment.status?.updateDateTime))
                ?.let { LocalDate.parse(it.toString().take(10)) }
        } else {
            null
        }

        return FetchResult.Updated(
            ProviderSnapshot(
                stage = stage,
                events = events,
                carrierExpectedDate = expectedDate,
                currentLocation = currentLocation,
                origin = origin,
                destination = destination,
                actualDeliveredDate = actualDeliveredDate,
                trackingUrl = "https://www.delhivery.com/track/package/$awb"
            )
        )
    }

    private fun parseIstTimestamp(raw: String?): Instant? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        runCatching { return Instant.parse(text) }
        return runCatching { LocalDateTime.parse(text.replace(' ', 'T').take(19)).toInstant(istZone) }.getOrNull()
    }

    companion object {
        const val PROVIDER_ID = "delhivery"
        const val DEFAULT_BASE_URL = "https://track.delhivery.com"
    }
}

@Serializable
internal data class DelhiveryResponse(
    @SerialName("ShipmentData") val shipmentData: List<DelhiveryShipmentWrapper> = emptyList()
)

@Serializable
internal data class DelhiveryShipmentWrapper(
    @SerialName("Shipment") val shipment: DelhiveryShipment? = null
)

@Serializable
internal data class DelhiveryShipment(
    @SerialName("AWB") val awb: String? = null,
    @SerialName("Origin") val origin: String? = null,
    @SerialName("Destination") val destination: String? = null,
    @SerialName("ExpectedDeliveryDate") val expectedDeliveryDate: String? = null,
    @SerialName("Status") val status: DelhiveryStatus? = null,
    @SerialName("Consignee") val consignee: DelhiveryConsignee? = null,
    @SerialName("Scans") val scans: List<DelhiveryScanWrapper> = emptyList()
)

@Serializable
internal data class DelhiveryStatus(
    @SerialName("Status") val status: String? = null,
    @SerialName("SubStatus") val subStatus: String? = null,
    @SerialName("UpdateDateTime") val updateDateTime: String? = null
)

@Serializable
internal data class DelhiveryConsignee(
    @SerialName("City") val city: String? = null,
    @SerialName("State") val state: String? = null,
    @SerialName("PinCode") val pinCode: String? = null
)

@Serializable
internal data class DelhiveryScanWrapper(
    @SerialName("ScanDetail") val scanDetail: DelhiveryScanDetail? = null
)

@Serializable
internal data class DelhiveryScanDetail(
    @SerialName("Scan") val scan: String? = null,
    @SerialName("ScanTime") val scanTime: String? = null,
    @SerialName("ScannedLocation") val scannedLocation: String? = null,
    @SerialName("Instructions") val instructions: String? = null
)
