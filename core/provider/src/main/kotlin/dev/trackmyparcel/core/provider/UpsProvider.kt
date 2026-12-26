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
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import java.util.UUID

/**
 * UPS Track API v1 REST provider (`GET /api/track/v1/details/{inquiryNumber}`).
 * Requires a user-supplied OAuth 2.0 Bearer token (BYOK).
 */
class UpsProvider(
    private val httpClient: HttpClient,
    private val tokenProvider: () -> String?,
    private val baseUrl: String = DEFAULT_BASE_URL
) : TrackingProvider {

    override val id: String = PROVIDER_ID
    override val supportedCouriers: Set<CourierId> = setOf(CourierId("ups"))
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

        val url = "${baseUrl.trimEnd('/')}/api/track/v1/details/$number?locale=en_US&returnSignature=false"
        val response = try {
            httpClient.get(url) {
                header(HttpHeaders.Accept, "application/json")
                header(HttpHeaders.Authorization, "Bearer $token")
                header("transId", UUID.randomUUID().toString())
                header("transactionSrc", "TrackMyParcel")
            }
        } catch (_: IOException) {
            return FetchResult.Failed(SyncError.Offline)
        } catch (e: Exception) {
            return FetchResult.Failed(SyncError.Unknown(e.message ?: "Network request failed"))
        }

        mapHttpFailure(response, request.canonicalUrl ?: "https://www.ups.com/track?tracknum=$number")
            ?.let { return it }

        val body = runCatching { response.bodyAsText() }.getOrElse {
            return FetchResult.Failed(SyncError.Unknown(it.message ?: "Unable to read response"))
        }
        val payload = runCatching { json.decodeFromString<UpsTrackResponse>(body) }.getOrNull()
            ?: return FetchResult.Failed(SyncError.UnsupportedFormat)
        val shipment = payload.trackResponse?.shipment?.firstOrNull()
            ?: return FetchResult.Failed(SyncError.NotFound)
        val pkg = shipment.pkg.firstOrNull() ?: return FetchResult.Failed(SyncError.NotFound)

        val events = pkg.activity.mapNotNull { act ->
            val occurredAt = parseUpsDateTime(act.date, act.time) ?: return@mapNotNull null
            val description = act.status?.description?.trim()?.takeIf { it.isNotEmpty() }
                ?: return@mapNotNull null
            val location = act.location?.address?.toGeoPlace()
            TrackingEvent(
                id = TrackingEvent.deterministicId(request.parcelId, occurredAt, location?.label, description),
                occurredAt = occurredAt,
                description = description,
                location = location,
                inferredStage = StageClassifier.classify(description)
            )
        }.sortedByDescending { it.occurredAt }

        val stage = StageClassifier.classify(pkg.currentStatus?.status)
            ?: StageClassifier.classify(pkg.currentStatus?.description)
            ?: StageClassifier.classify(pkg.currentStatus?.simplifiedCode)
            ?: events.firstOrNull()?.inferredStage
            ?: ShipmentStage.IN_TRANSIT

        val destination = shipment.shipTo?.address?.toGeoPlace()
        val origin = events.lastOrNull { it.location != null }?.location
        val currentLocation = events.firstOrNull { it.location != null }?.location
        val expectedDate = pkg.deliveryDate.firstOrNull()?.date?.let(::parseUpsDate)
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
                currentLocation = currentLocation,
                origin = origin,
                destination = destination,
                actualDeliveredDate = actualDeliveredDate,
                trackingUrl = "https://www.ups.com/track?tracknum=$number"
            )
        )
    }

    private fun UpsAddress.toGeoPlace(): GeoPlace? {
        val label = listOfNotNull(city, stateProvince, countryCode).filter { it.isNotBlank() }.joinToString(", ")
        return if (label.isEmpty()) null else GeoPlace(
            label = label,
            countryCode = countryCode,
            regionCode = stateProvince,
            postalCode = postalCode
        )
    }

    private fun parseUpsDate(raw: String?): LocalDate? {
        val d = raw?.trim()?.takeIf { it.length == 8 } ?: return null
        return runCatching {
            LocalDate(d.substring(0, 4).toInt(), d.substring(4, 6).toInt(), d.substring(6, 8).toInt())
        }.getOrNull()
    }

    private fun parseUpsDateTime(date: String?, time: String?): Instant? {
        val d = parseUpsDate(date) ?: return null
        val t = time?.trim().orEmpty().padEnd(6, '0')
        return runCatching {
            LocalDateTime(
                year = d.year,
                monthNumber = d.monthNumber,
                dayOfMonth = d.dayOfMonth,
                hour = t.substring(0, 2).toInt(),
                minute = t.substring(2, 4).toInt(),
                second = t.substring(4, 6).toInt()
            ).toInstant(TimeZone.UTC)
        }.getOrNull()
    }

    companion object {
        const val PROVIDER_ID = "ups"
        const val DEFAULT_BASE_URL = "https://onlinetools.ups.com"
    }
}

@Serializable
internal data class UpsTrackResponse(val trackResponse: UpsTrackBody? = null)

@Serializable
internal data class UpsTrackBody(val shipment: List<UpsShipment> = emptyList())

@Serializable
internal data class UpsShipment(
    @kotlinx.serialization.SerialName("package") val pkg: List<UpsPackage> = emptyList(),
    val shipTo: UpsParty? = null
)

@Serializable
internal data class UpsParty(val address: UpsAddress? = null)

@Serializable
internal data class UpsPackage(
    val currentStatus: UpsCurrentStatus? = null,
    val activity: List<UpsActivity> = emptyList(),
    val deliveryDate: List<UpsDeliveryDate> = emptyList()
)

@Serializable
internal data class UpsCurrentStatus(
    val description: String? = null,
    val simplifiedCode: String? = null,
    val status: String? = null
)

@Serializable
internal data class UpsDeliveryDate(val date: String? = null)

@Serializable
internal data class UpsActivity(
    val date: String? = null,
    val time: String? = null,
    val status: UpsActivityStatus? = null,
    val location: UpsLocation? = null
)

@Serializable
internal data class UpsActivityStatus(val description: String? = null)

@Serializable
internal data class UpsLocation(val address: UpsAddress? = null)

@Serializable
internal data class UpsAddress(
    val city: String? = null,
    val stateProvince: String? = null,
    val postalCode: String? = null,
    val countryCode: String? = null
)
