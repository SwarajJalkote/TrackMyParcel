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
 * Shiprocket official REST API provider (`GET /v1/external/courier/track/awb/{awb}`).
 * Requires a user-supplied Bearer token (BYOK).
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

        mapHttpFailure(response, request.canonicalUrl ?: "https://shiprocket.co/tracking/$awb")
            ?.let { return it }

        val body = runCatching { response.bodyAsText() }.getOrElse {
            return FetchResult.Failed(SyncError.Unknown(it.message ?: "Unable to read response"))
        }
        val payload = runCatching { json.decodeFromString<ShiprocketTrackResponse>(body) }.getOrNull()
            ?: return FetchResult.Failed(SyncError.UnsupportedFormat)
        return mapShiprocketTrackingData(request, awb, payload.trackingData, payload.meta?.title, payload.company?.name, payload.order?.orderDate)
    }

    companion object {
        const val PROVIDER_ID = "shiprocket"
        const val DEFAULT_BASE_URL = "https://apiv2.shiprocket.in"
    }
}

/**
 * Unauthenticated Shiprocket public tracking page provider (`https://shiprocket.co/tracking/{awb}`).
 * Parses the server-rendered `var apidata = { ... };` JSON injected by Twig — zero API key, zero CAPTCHA bypass.
 * Also acts as a fallback for bare Delhivery AWBs (since many Indian D2C stores ship Delhivery via Shiprocket).
 */
class ShiprocketPublicPageProvider(
    private val httpClient: HttpClient,
    private val baseUrl: String = DEFAULT_PUBLIC_BASE_URL
) : TrackingProvider {

    override val id: String = PROVIDER_ID
    override val supportedCouriers: Set<CourierId> = setOf(CourierId("shiprocket"), CourierId("delhivery"))
    override val capability: ProviderCapability = ProviderCapability.STRUCTURED_PAGE

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val captchaChallengeMarkers = listOf(
        "class=\"cf-turnstile\"", "class='cf-turnstile'",
        "class=\"g-recaptcha\"", "class='g-recaptcha'",
        "class=\"h-captcha\"", "verify you are human"
    )

    override fun canHandle(request: FetchRequest): Boolean {
        if (request.courierId in supportedCouriers && !request.trackingNumber.isNullOrBlank()) {
            return true
        }
        return request.canonicalUrl?.contains("shiprocket.co/tracking/", ignoreCase = true) == true
    }

    override suspend fun fetch(request: FetchRequest): FetchResult {
        val awb = request.trackingNumber?.trim()?.takeIf { it.isNotEmpty() }
            ?: request.canonicalUrl?.substringAfterLast("/tracking/")?.substringBefore('?')
                ?.trim()?.takeIf { it.isNotEmpty() }
            ?: return FetchResult.Failed(SyncError.UnsupportedFormat)

        val url = "${baseUrl.trimEnd('/')}/tracking/$awb"
        val response = try {
            httpClient.get(url) {
                header(HttpHeaders.Accept, "text/html,application/xhtml+xml")
                header(HttpHeaders.UserAgent, "Mozilla/5.0 (Linux; Android 14) TrackMyParcel/1.0")
            }
        } catch (_: IOException) {
            return FetchResult.Failed(SyncError.Offline)
        } catch (e: Exception) {
            return FetchResult.Failed(SyncError.Unknown(e.message ?: "Network request failed"))
        }

        mapHttpFailure(response, url)?.let { return it }

        val html = runCatching { response.bodyAsText() }.getOrElse {
            return FetchResult.Failed(SyncError.Unknown(it.message ?: "Unable to read response"))
        }
        val lower = html.lowercase()
        if (captchaChallengeMarkers.any { it in lower }) {
            return FetchResult.Failed(SyncError.RequiresUserAuthOrCaptcha(url))
        }

        val apiDataJson = extractJsObject(html, "var apidata = ")
            ?: return FetchResult.Failed(SyncError.UnsupportedFormat)
        val payload = runCatching { json.decodeFromString<ShiprocketPublicApiData>(apiDataJson) }.getOrNull()
            ?: return FetchResult.Failed(SyncError.UnsupportedFormat)
        return mapShiprocketTrackingData(request, awb, payload.trackingData, payload.meta?.title, payload.company?.name, payload.order?.orderDate)
    }

    /** Brace-balanced extraction of a top-level JS object literal (handles escaped quotes cleanly). */
    internal fun extractJsObject(source: String, marker: String): String? {
        val idx = source.indexOf(marker)
        if (idx < 0) return null
        val start = source.indexOf('{', idx + marker.length)
        if (start < 0) return null
        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until source.length) {
            val ch = source[i]
            if (inString) {
                when {
                    escaped -> escaped = false
                    ch == '\\' -> escaped = true
                    ch == '"' -> inString = false
                }
            } else {
                when (ch) {
                    '"' -> inString = true
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) return source.substring(start, i + 1)
                    }
                }
            }
        }
        return null
    }

    companion object {
        const val PROVIDER_ID = "shiprocket_public_page"
        const val DEFAULT_PUBLIC_BASE_URL = "https://shiprocket.co"
    }
}

private val shiprocketIstZone = TimeZone.of("Asia/Kolkata")

internal fun mapShiprocketTrackingData(
    request: FetchRequest,
    awb: String,
    data: ShiprocketTrackingData?,
    metaTitle: String?,
    companyName: String? = null,
    orderDate: String? = null
): FetchResult {
    if (data == null) return FetchResult.Failed(SyncError.NotFound)
    if (data.trackStatus == 0 && data.shipmentTrack.isEmpty() && data.shipmentTrackActivities.isEmpty()) {
        return FetchResult.Failed(SyncError.NotFound)
    }

    val summary = data.shipmentTrack.firstOrNull()
    val events = data.shipmentTrackActivities.mapNotNull { activity ->
        val occurredAt = parseShiprocketTimestamp(activity.date) ?: return@mapNotNull null
        val description = activity.activity?.trim()?.takeIf { it.isNotEmpty() }
            ?: activity.statusLabel?.trim()?.takeIf { it.isNotEmpty() }
            ?: activity.status?.trim()?.takeIf { it.isNotEmpty() }
            ?: return@mapNotNull null
        val location = activity.location?.trim()?.takeIf { it.isNotEmpty() }?.let {
            GeoPlace(label = it, countryCode = "IN")
        }
        val inferredStage = StageClassifier.classify(activity.statusLabel)
            ?: StageClassifier.classify(activity.status)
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
            ?: mapShiprocketStatusCode(data.shipmentStatus)
            ?: ShipmentStage.IN_TRANSIT
    }

    val origin = summary?.origin?.trim()?.takeIf { it.isNotEmpty() }?.let { GeoPlace(it, "IN") }
        ?: events.lastOrNull { it.location != null }?.location
    val destination = summary?.destination?.trim()?.takeIf { it.isNotEmpty() }?.let { GeoPlace(it, "IN") }
    val currentLocation = events.firstOrNull { it.location != null }?.location
    val orderedDate = parseShiprocketOrderDate(orderDate)
    val carrierExpectedDate = parseShiprocketDate(data.etd)
        ?: parseShiprocketDate(summary?.etd)
        ?: parseShiprocketDate(summary?.edd)

    val actualDeliveredDate = if (stage == ShipmentStage.DELIVERED) {
        (parseShiprocketDate(summary?.deliveredDate)
            ?: events.firstOrNull { it.inferredStage == ShipmentStage.DELIVERED }
                ?.occurredAt?.let { LocalDate.parse(it.toString().take(10)) })
    } else {
        null
    }

    val brandTitle = companyName?.trim()?.takeIf { it.isNotEmpty() && !it.equals("Shiprocket", ignoreCase = true) }
        ?: metaTitle
            ?.substringBefore(" - Order Tracking")
            ?.trim()
            ?.takeIf { it.isNotEmpty() && !it.equals("Shiprocket", ignoreCase = true) }

    return FetchResult.Updated(
        ProviderSnapshot(
            stage = stage,
            events = events,
            orderedDate = orderedDate,
            carrierExpectedDate = carrierExpectedDate,
            currentLocation = currentLocation,
            origin = origin,
            destination = destination,
            actualDeliveredDate = actualDeliveredDate,
            suggestedTitle = brandTitle ?: summary?.courierName?.takeIf { it.isNotBlank() }?.let { "$it • ${awb.takeLast(6)}" },
            storeName = brandTitle,
            trackingUrl = "https://shiprocket.co/tracking/$awb"
        )
    )
}

private fun mapShiprocketStatusCode(code: Int?): ShipmentStage? = when (code) {
    7 -> ShipmentStage.DELIVERED
    8 -> ShipmentStage.CANCELLED
    9, 10, 14, 15, 16 -> ShipmentStage.RETURNED_TO_SENDER
    17 -> ShipmentStage.OUT_FOR_DELIVERY
    6, 18, 20, 42 -> ShipmentStage.IN_TRANSIT // 6 = SHIPPED
    21, 22 -> ShipmentStage.DELIVERY_ATTEMPT_FAILED
    1, 2, 3, 4, 5 -> ShipmentStage.LABEL_CREATED
    else -> null
}

private fun parseShiprocketDate(raw: String?): LocalDate? =
    raw?.trim()?.takeIf { it.length >= 10 }?.let {
        runCatching { LocalDate.parse(it.take(10)) }.getOrNull()
    }

private val monthNames = mapOf(
    "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "may" to 5, "jun" to 6,
    "jul" to 7, "aug" to 8, "sep" to 9, "oct" to 10, "nov" to 11, "dec" to 12
)

/** Parses Shiprocket `order.order_date` values like `"25 Dec 2026"` or `"2026-12-25"`. */
private fun parseShiprocketOrderDate(raw: String?): LocalDate? {
    val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    parseShiprocketDate(text)?.let { return it }
    val match = Regex("""^(\d{1,2})\s+([A-Za-z]{3,})\.?,?\s+(\d{4})""").find(text) ?: return null
    val day = match.groupValues[1].toIntOrNull() ?: return null
    val month = monthNames[match.groupValues[2].lowercase().take(3)] ?: return null
    val year = match.groupValues[3].toIntOrNull() ?: return null
    return runCatching { LocalDate(year, month, day) }.getOrNull()
}

private fun parseShiprocketTimestamp(raw: String?): Instant? {
    val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    runCatching {
        return LocalDateTime.parse(text.replace(' ', 'T').take(19)).toInstant(shiprocketIstZone)
    }
    return runCatching { Instant.parse(text) }.getOrNull()
}

@Serializable
internal data class ShiprocketTrackResponse(
    @SerialName("tracking_data") val trackingData: ShiprocketTrackingData? = null,
    val meta: ShiprocketMeta? = null,
    val company: ShiprocketCompany? = null,
    val order: ShiprocketOrder? = null
)

@Serializable
internal data class ShiprocketPublicApiData(
    @SerialName("tracking_data") val trackingData: ShiprocketTrackingData? = null,
    val meta: ShiprocketMeta? = null,
    val company: ShiprocketCompany? = null,
    val order: ShiprocketOrder? = null
)

@Serializable
internal data class ShiprocketOrder(
    @SerialName("order_date") val orderDate: String? = null
)

@Serializable
internal data class ShiprocketCompany(
    val name: String? = null,
    val website: String? = null,
    val logo: String? = null
)

@Serializable
internal data class ShiprocketMeta(
    val title: String? = null
)

@Serializable
internal data class ShiprocketTrackingData(
    @SerialName("track_status") val trackStatus: Int? = null,
    @SerialName("shipment_status") val shipmentStatus: Int? = null,
    val etd: String? = null,
    @SerialName("shipment_track") val shipmentTrack: List<ShiprocketShipmentTrack> = emptyList(),
    @SerialName("shipment_track_activities") val shipmentTrackActivities: List<ShiprocketActivity> = emptyList(),
    @SerialName("is_return") val isReturn: Int? = null
)

@Serializable
internal data class ShiprocketShipmentTrack(
    @SerialName("awb_code") val awbCode: String? = null,
    @SerialName("current_status") val currentStatus: String? = null,
    val origin: String? = null,
    val destination: String? = null,
    val etd: String? = null,
    val edd: String? = null,
    @SerialName("delivered_date") val deliveredDate: String? = null,
    @SerialName("courier_name") val courierName: String? = null
)

@Serializable
internal data class ShiprocketActivity(
    val date: String? = null,
    val status: String? = null,
    @SerialName("sr-status-label") val statusLabel: String? = null,
    val activity: String? = null,
    val location: String? = null
)
