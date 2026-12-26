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
 * Blue Dart Apigee REST API provider (`GET /in/transportation/tracking/v1/shipment`).
 * Credentials string format (BYOK): `jwtToken|loginId|licenceKey`.
 */
class BlueDartProvider(
    private val httpClient: HttpClient,
    private val credentialsProvider: () -> String?,
    private val baseUrl: String = DEFAULT_BASE_URL
) : TrackingProvider {

    override val id: String = PROVIDER_ID
    override val supportedCouriers: Set<CourierId> = setOf(CourierId("bluedart"))
    override val capability: ProviderCapability = ProviderCapability.BYOK_API

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val istZone = TimeZone.of("Asia/Kolkata")
    private val monthMap = mapOf(
        "january" to 1, "february" to 2, "march" to 3, "april" to 4,
        "may" to 5, "june" to 6, "july" to 7, "august" to 8,
        "september" to 9, "october" to 10, "november" to 11, "december" to 12
    )

    private data class Creds(val jwt: String, val loginId: String, val licenceKey: String)

    private fun parseCreds(): Creds? {
        val parts = credentialsProvider()?.split('|')?.map { it.trim() } ?: return null
        if (parts.size != 3 || parts.any { it.isEmpty() }) return null
        return Creds(parts[0], parts[1], parts[2])
    }

    override fun canHandle(request: FetchRequest): Boolean =
        request.courierId in supportedCouriers &&
            !request.trackingNumber.isNullOrBlank() &&
            parseCreds() != null

    override suspend fun fetch(request: FetchRequest): FetchResult {
        val awb = request.trackingNumber?.trim()?.takeIf { it.isNotEmpty() }
            ?: return FetchResult.Failed(SyncError.UnsupportedFormat)
        val creds = parseCreds() ?: return FetchResult.Failed(SyncError.MissingApiKey(PROVIDER_ID))

        val url = "${baseUrl.trimEnd('/')}/in/transportation/tracking/v1/shipment" +
            "?handler=tnt&action=custawbquery&loginid=${creds.loginId}&awb=awb" +
            "&numbers=$awb&format=json&lickey=${creds.licenceKey}&verno=1&scan=1"

        val response = try {
            httpClient.get(url) {
                header(HttpHeaders.Accept, "application/json")
                header("JWTToken", creds.jwt)
            }
        } catch (_: IOException) {
            return FetchResult.Failed(SyncError.Offline)
        } catch (e: Exception) {
            return FetchResult.Failed(SyncError.Unknown(e.message ?: "Network request failed"))
        }

        mapHttpFailure(response, request.canonicalUrl ?: "https://www.bluedart.com/tracking?numbers=$awb")
            ?.let { return it }

        val body = runCatching { response.bodyAsText() }.getOrElse {
            return FetchResult.Failed(SyncError.Unknown(it.message ?: "Unable to read response"))
        }
        val payload = runCatching { json.decodeFromString<BlueDartResponse>(body) }.getOrNull()
            ?: return FetchResult.Failed(SyncError.UnsupportedFormat)
        val shipment = payload.shipmentData?.shipment?.firstOrNull()
            ?: return FetchResult.Failed(SyncError.NotFound)

        val events = shipment.scans?.scanDetail.orEmpty().mapNotNull { scan ->
            val date = parseLongDate(scan.scanDate) ?: return@mapNotNull null
            val occurredAt = toIstInstant(date, scan.scanTime)
            val description = scan.remarks?.trim()?.takeIf { it.isNotEmpty() }
                ?: scan.scanCode?.trim()?.takeIf { it.isNotEmpty() }
                ?: return@mapNotNull null
            val location = scan.scanLocation?.trim()?.takeIf { it.isNotEmpty() }?.let { GeoPlace(it, "IN") }
            TrackingEvent(
                id = TrackingEvent.deterministicId(request.parcelId, occurredAt, location?.label, description),
                occurredAt = occurredAt,
                description = description,
                location = location,
                inferredStage = StageClassifier.classify(scan.scanCode) ?: StageClassifier.classify(description)
            )
        }.sortedByDescending { it.occurredAt }

        val stage = StageClassifier.classify(shipment.statusType)
            ?: StageClassifier.classify(shipment.status)
            ?: events.firstOrNull()?.inferredStage
            ?: ShipmentStage.IN_TRANSIT

        val destination = listOfNotNull(shipment.destinationArea, shipment.destination)
            .filter { it.isNotBlank() }
            .joinToString(", ")
            .takeIf { it.isNotEmpty() }
            ?.let { GeoPlace(it, "IN") }

        val expectedDate = parseLongDate(shipment.expectedDeliveryDate)
        val actualDeliveredDate = if (stage == ShipmentStage.DELIVERED) parseLongDate(shipment.statusDate) else null

        return FetchResult.Updated(
            ProviderSnapshot(
                stage = stage,
                events = events,
                carrierExpectedDate = expectedDate,
                currentLocation = events.firstOrNull { it.location != null }?.location,
                origin = events.lastOrNull { it.location != null }?.location,
                destination = destination,
                actualDeliveredDate = actualDeliveredDate,
                trackingUrl = "https://www.bluedart.com/tracking?numbers=$awb"
            )
        )
    }

    private fun parseLongDate(raw: String?): LocalDate? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        runCatching { return LocalDate.parse(text.take(10)) }
        val parts = text.split(Regex("\\s+"))
        if (parts.size != 3) return null
        val day = parts[0].toIntOrNull() ?: return null
        val month = monthMap[parts[1].lowercase()] ?: return null
        val year = parts[2].toIntOrNull() ?: return null
        return runCatching { LocalDate(year, month, day) }.getOrNull()
    }

    private fun toIstInstant(date: LocalDate, hhmm: String?): Instant {
        val cleaned = hhmm?.filter { it.isDigit() }.orEmpty().padEnd(4, '0')
        val hour = cleaned.substring(0, 2).toIntOrNull()?.coerceIn(0, 23) ?: 0
        val minute = cleaned.substring(2, 4).toIntOrNull()?.coerceIn(0, 59) ?: 0
        return LocalDateTime(date.year, date.monthNumber, date.dayOfMonth, hour, minute).toInstant(istZone)
    }

    companion object {
        const val PROVIDER_ID = "bluedart"
        const val DEFAULT_BASE_URL = "https://apigateway.bluedart.com"
    }
}

@Serializable
internal data class BlueDartResponse(
    @SerialName("ShipmentData") val shipmentData: BlueDartShipmentData? = null
)

@Serializable
internal data class BlueDartShipmentData(
    @SerialName("Shipment") val shipment: List<BlueDartShipment> = emptyList()
)

@Serializable
internal data class BlueDartShipment(
    @SerialName("Status") val status: String? = null,
    @SerialName("StatusType") val statusType: String? = null,
    @SerialName("StatusDate") val statusDate: String? = null,
    @SerialName("ExpectedDeliveryDate") val expectedDeliveryDate: String? = null,
    @SerialName("Destination") val destination: String? = null,
    @SerialName("DestinationArea") val destinationArea: String? = null,
    @SerialName("Scans") val scans: BlueDartScans? = null
)

@Serializable
internal data class BlueDartScans(
    @SerialName("ScanDetail") val scanDetail: List<BlueDartScanDetail> = emptyList()
)

@Serializable
internal data class BlueDartScanDetail(
    @SerialName("ScanDate") val scanDate: String? = null,
    @SerialName("ScanTime") val scanTime: String? = null,
    @SerialName("ScanLocation") val scanLocation: String? = null,
    @SerialName("ScanCode") val scanCode: String? = null,
    @SerialName("Remarks") val remarks: String? = null
)
