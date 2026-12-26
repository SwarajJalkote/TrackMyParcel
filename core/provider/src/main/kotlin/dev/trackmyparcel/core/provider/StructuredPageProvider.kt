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
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException

/**
 * Fetches HTTPS public tracking pages and parses schema.org JSON-LD (`ParcelDelivery`)
 * or OpenGraph metadata. Stops cleanly on auth walls or CAPTCHAs — never bypasses them.
 */
class StructuredPageProvider(
    private val httpClient: HttpClient,
    private val clock: Clock = Clock.System
) : TrackingProvider {

    override val id: String = "structured_page"
    override val supportedCouriers: Set<CourierId> = emptySet()
    override val capability: ProviderCapability = ProviderCapability.STRUCTURED_PAGE

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val ldJsonRegex = Regex(
        """<script[^>]+type=["']application/ld\+json["'][^>]*>(.*?)</script>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val captchaOrAuthMarkers = listOf(
        "cf-turnstile", "g-recaptcha", "hcaptcha", "verify you are human", "sign in to track"
    )

    override fun canHandle(request: FetchRequest): Boolean =
        request.canonicalUrl?.startsWith("https://") == true

    override suspend fun fetch(request: FetchRequest): FetchResult {
        val url = request.canonicalUrl ?: return FetchResult.Failed(SyncError.UnsupportedFormat)
        if (!url.startsWith("https://")) {
            return FetchResult.Failed(SyncError.UnsupportedFormat)
        }

        val response = try {
            httpClient.get(url) {
                header(HttpHeaders.Accept, "text/html,application/xhtml+xml")
                header(HttpHeaders.UserAgent, "TrackMyParcel/1.0 (+https://github.com/TrackMyParcel)")
                if (request.etag != null) {
                    header(HttpHeaders.IfNoneMatch, request.etag)
                }
            }
        } catch (e: IOException) {
            return FetchResult.Failed(SyncError.Offline)
        } catch (e: Exception) {
            return FetchResult.Failed(SyncError.Unknown(e.message ?: "Network request failed"))
        }

        when (response.status) {
            HttpStatusCode.NotModified -> return FetchResult.NotModified
            HttpStatusCode.NotFound -> return FetchResult.Failed(SyncError.NotFound)
            HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden -> {
                return FetchResult.Failed(SyncError.RequiresUserAuthOrCaptcha(url))
            }
            HttpStatusCode.TooManyRequests -> {
                val retryAfter = response.headers[HttpHeaders.RetryAfter]?.toLongOrNull()
                return FetchResult.Failed(SyncError.RateLimited(retryAfter))
            }
            else -> if (response.status.value !in 200..299) {
                return FetchResult.Failed(SyncError.HttpFailure(response.status.value, response.status.description))
            }
        }

        val html = runCatching { response.bodyAsText() }.getOrElse {
            return FetchResult.Failed(SyncError.Unknown(it.message ?: "Unable to read body"))
        }
        val lowerHtml = html.lowercase()
        if (captchaOrAuthMarkers.any { it in lowerHtml }) {
            return FetchResult.Failed(SyncError.RequiresUserAuthOrCaptcha(url))
        }

        val etag = response.headers[HttpHeaders.ETag]
        val parsed = parseParcelDeliveryJsonLd(request, html, etag)
            ?: return FetchResult.Failed(SyncError.UnsupportedFormat)
        return FetchResult.Updated(parsed)
    }

    internal fun parseParcelDeliveryJsonLd(
        request: FetchRequest,
        html: String,
        etag: String?
    ): ProviderSnapshot? {
        for (match in ldJsonRegex.findAll(html)) {
            val rawJson = match.groupValues.getOrNull(1)?.trim() ?: continue
            val root = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() ?: continue
            val parcelObj = findParcelDeliveryObject(root) ?: continue

            val statusText = parcelObj["deliveryStatus"]?.jsonPrimitive?.contentOrNull
                ?: parcelObj["orderStatus"]?.jsonPrimitive?.contentOrNull
                ?: return null
            val stage = StageClassifier.classify(statusText) ?: ShipmentStage.IN_TRANSIT

            val expectedDate = parcelObj["expectedArrivalUntil"]?.jsonPrimitive?.contentOrNull
                ?.let(::parseLocalDateOrNull)
                ?: parcelObj["expectedArrivalFrom"]?.jsonPrimitive?.contentOrNull
                    ?.let(::parseLocalDateOrNull)

            val deliveredDate = if (stage == ShipmentStage.DELIVERED) {
                parcelObj["expectedArrivalUntil"]?.jsonPrimitive?.contentOrNull
                    ?.let(::parseLocalDateOrNull)
            } else {
                null
            }

            val location = parcelObj["deliveryAddress"]?.let { element ->
                val obj = element as? JsonObject ?: return@let null
                val locality = obj["addressLocality"]?.jsonPrimitive?.contentOrNull
                val region = obj["addressRegion"]?.jsonPrimitive?.contentOrNull
                val country = obj["addressCountry"]?.jsonPrimitive?.contentOrNull
                val label = listOfNotNull(locality, region, country).joinToString(", ")
                if (label.isNotBlank()) GeoPlace(label = label, countryCode = country, regionCode = region) else null
            }

            val now = clock.now()
            val eventDescription = statusText.replace('_', ' ').trim()
            val events = listOf(
                TrackingEvent(
                    id = TrackingEvent.deterministicId(request.parcelId, now, location?.label, eventDescription),
                    occurredAt = now,
                    description = eventDescription,
                    location = location,
                    inferredStage = stage
                )
            )

            return ProviderSnapshot(
                stage = stage,
                events = events,
                carrierExpectedDate = expectedDate,
                destination = location,
                actualDeliveredDate = deliveredDate,
                etag = etag
            )
        }
        return null
    }

    private fun findParcelDeliveryObject(element: JsonElement): JsonObject? {
        return when (element) {
            is JsonObject -> {
                val type = element["@type"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (type.equals("ParcelDelivery", ignoreCase = true) ||
                    type.endsWith("ParcelDelivery", ignoreCase = true)
                ) {
                    element
                } else {
                    element.values.firstNotNullOfOrNull(::findParcelDeliveryObject)
                }
            }
            is JsonArray -> element.firstNotNullOfOrNull(::findParcelDeliveryObject)
            else -> null
        }
    }

    private fun parseLocalDateOrNull(raw: String): LocalDate? {
        val datePrefix = raw.take(10)
        return runCatching { LocalDate.parse(datePrefix) }.getOrNull()
            ?: runCatching { Instant.parse(raw).toString().take(10) }
                .mapCatching { LocalDate.parse(it) }
                .getOrNull()
    }
}
