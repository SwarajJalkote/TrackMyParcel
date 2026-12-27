package dev.trackmyparcel.core.parser

import dev.trackmyparcel.core.model.CourierId
import dev.trackmyparcel.core.model.ShipmentStage
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

@Serializable
data class CourierRule(
    val id: String,
    val displayName: String,
    val hosts: List<String> = emptyList(),
    val urlPathRegex: String? = null,
    val queryKeys: List<String> = emptyList(),
    val trackingIdRegex: String? = null,
    val trackingUrlTemplate: String? = null,
    val isClosedEcosystem: Boolean = false,
    val keywords: List<String> = emptyList()
)

data class ParsedLink(
    val rawInput: String,
    val canonicalUrl: String?,
    val courierId: CourierId,
    val courierDisplayName: String,
    val trackingNumber: String?,
    val suggestedTitle: String?,
    val confidence: Float,
    val suggestedTrackingUrl: String? = null,
    val isClosedEcosystem: Boolean = false,
    val extractedExpectedDate: LocalDate? = null,
    val extractedStage: ShipmentStage? = null,
    val extractedStoreName: String? = null,
    val extractedOrderedDate: LocalDate? = null
)

interface TrackingLinkParser {
    fun parse(rawInput: String): ParsedLink
    fun courierDisplayName(courierId: CourierId): String
    fun isClosedEcosystem(courierId: CourierId): Boolean
    fun allCouriers(): List<CourierRule>
}

class DefaultTrackingLinkParser(
    private val rules: List<CourierRule> = loadDefaultCourierRules(),
    private val clock: Clock = Clock.System,
    private val timeZoneProvider: () -> TimeZone = { TimeZone.currentSystemDefault() }
) : TrackingLinkParser {

    private val rulesById = rules.associateBy { CourierId(it.id) }
    private val urlExtractRegex = Regex("""https?://[^\s<>"')\]]+""", RegexOption.IGNORE_CASE)
    private val bareIdRegex = Regex("""^[A-Za-z0-9\-_]{6,32}$""")
    private val amazonOrderIdRegex = Regex("""\b(\d{3}-\d{7}-\d{7})\b""")
    private val embeddedOrderIdRegex = Regex(
        """(?i)(?:order(?:\s*(?:id|no|number|#))?|tracking(?:\s*(?:id|no|number|#))?|awb(?:\s*(?:no|number|#))?)\s*[:#\-]?\s*([A-Z0-9][A-Z0-9\-]{5,24})"""
    )
    private val isoDateRegex = Regex("""\b(\d{4}-\d{2}-\d{2})\b""")
    private val dayMonthYearRegex = Regex(
        """(?i)\b(\d{1,2})\s+(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\.?,?\s+(\d{4})?\b"""
    )
    private val monthDayYearRegex = Regex(
        """(?i)\b(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*\.?\s+(\d{1,2})(?:st|nd|rd|th)?,?\s+(\d{4})?\b"""
    )
    private val monthNumbers = mapOf(
        "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "may" to 5, "jun" to 6,
        "jul" to 7, "aug" to 8, "sep" to 9, "oct" to 10, "nov" to 11, "dec" to 12
    )
    private val volatileParams = setOf(
        "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content",
        "fbclid", "gclid", "mc_eid", "ref", "ref_", "igshid", "si", "tag", "linkCode",
        "ascsubtag", "psc", "sprefix", "crid", "dib", "dib_tag", "sr", "vt"
    )
    private val redirectParamKeys = setOf(
        "u", "url", "target", "redirect", "redirect_url", "redirect_uri", "next", "dest", "destination", "goto"
    )
    private val maxInputLength = 32768

    override fun allCouriers(): List<CourierRule> = rules

    override fun courierDisplayName(courierId: CourierId): String =
        rulesById[courierId]?.displayName ?: courierId.value.replaceFirstChar { it.uppercase() }

    override fun isClosedEcosystem(courierId: CourierId): Boolean =
        rulesById[courierId]?.isClosedEcosystem == true

    override fun parse(rawInput: String): ParsedLink {
        val safeInput = rawInput.trim().take(maxInputLength)
        if (safeInput.isEmpty()) {
            return ParsedLink(
                rawInput = rawInput,
                canonicalUrl = null,
                courierId = CourierId.GENERIC,
                courierDisplayName = "Other",
                trackingNumber = null,
                suggestedTitle = null,
                confidence = 0f
            )
        }

        val today = clock.now().toLocalDateTime(timeZoneProvider()).date
        val expectedDate = extractExpectedDate(safeInput, today)
        val orderedDate = extractOrderedDate(safeInput, today)
        val inferredStage = extractStage(safeInput)
        val extractedOrderId = extractEmbeddedOrderId(safeInput)

        val extractedUrl = urlExtractRegex.find(safeInput)?.value?.trimEnd('.', ',', ';')
        if (extractedUrl != null) {
            val urlParsed = parseUrl(safeInput, extractedUrl)
            val finalTrackingId = urlParsed.trackingNumber ?: extractedOrderId
            return urlParsed.copy(
                trackingNumber = finalTrackingId,
                suggestedTitle = urlParsed.suggestedTitle?.let { current ->
                    if (finalTrackingId != null && urlParsed.trackingNumber == null) {
                        "${urlParsed.courierDisplayName} • ${finalTrackingId.takeLast(6)}"
                    } else {
                        current
                    }
                },
                extractedExpectedDate = expectedDate,
                extractedStage = inferredStage,
                extractedStoreName = if (urlParsed.isClosedEcosystem) urlParsed.courierDisplayName else null,
                extractedOrderedDate = orderedDate
            )
        }

        val compactToken = safeInput.replace(" ", "")
        if (bareIdRegex.matches(compactToken)) {
            val matchedRule = rules.firstOrNull { rule ->
                rule.trackingIdRegex?.let { Regex(it, RegexOption.IGNORE_CASE).matches(compactToken) } == true
            }
            if (matchedRule != null) {
                val id = compactToken.uppercase()
                val suggestedUrl = matchedRule.trackingUrlTemplate?.replace("{id}", id)
                return ParsedLink(
                    rawInput = safeInput,
                    canonicalUrl = null,
                    courierId = CourierId(matchedRule.id),
                    courierDisplayName = matchedRule.displayName,
                    trackingNumber = id,
                    suggestedTitle = "${matchedRule.displayName} • ${id.takeLast(6)}",
                    confidence = 0.85f,
                    suggestedTrackingUrl = suggestedUrl,
                    isClosedEcosystem = matchedRule.isClosedEcosystem,
                    extractedStoreName = if (matchedRule.isClosedEcosystem) matchedRule.displayName else null
                )
            }
            return ParsedLink(
                rawInput = safeInput,
                canonicalUrl = null,
                courierId = CourierId.GENERIC,
                courierDisplayName = "Other",
                trackingNumber = compactToken,
                suggestedTitle = "Parcel • ${compactToken.takeLast(6)}",
                confidence = 0.35f
            )
        }

        // Free-form share message without a URL (e.g., "Your Tata 1mg order 1MG12345 arriving 29 Dec is shipped")
        val keywordRule = matchKeywordRule(safeInput)
        val fallbackTitle = safeInput.lineSequence().firstOrNull()?.take(48)?.trim()
        if (keywordRule != null) {
            val id = extractedOrderId?.uppercase()
            val suggestedUrl = id?.let { keywordRule.trackingUrlTemplate?.replace("{id}", it) }
            val title = id?.let { "${keywordRule.displayName} • ${it.takeLast(6)}" }
                ?: "${keywordRule.displayName} order"
            return ParsedLink(
                rawInput = safeInput,
                canonicalUrl = null,
                courierId = CourierId(keywordRule.id),
                courierDisplayName = keywordRule.displayName,
                trackingNumber = id,
                suggestedTitle = title,
                confidence = if (id != null) 0.72f else 0.55f,
                suggestedTrackingUrl = suggestedUrl,
                isClosedEcosystem = keywordRule.isClosedEcosystem,
                extractedExpectedDate = expectedDate,
                extractedStage = inferredStage,
                extractedStoreName = if (keywordRule.isClosedEcosystem) keywordRule.displayName else null,
                extractedOrderedDate = orderedDate
            )
        }

        return ParsedLink(
            rawInput = safeInput,
            canonicalUrl = null,
            courierId = CourierId.GENERIC,
            courierDisplayName = "Other",
            trackingNumber = extractedOrderId,
            suggestedTitle = extractedOrderId?.let { "Order • ${it.takeLast(6)}" } ?: fallbackTitle,
            confidence = if (extractedOrderId != null) 0.3f else 0.1f,
            extractedExpectedDate = expectedDate,
            extractedStage = inferredStage,
            extractedOrderedDate = orderedDate
        )
    }

    private fun unwrapRedirectUrl(rawUrl: String, depth: Int = 0): String {
        if (depth >= 2) return rawUrl
        val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return rawUrl
        val params = parseQueryParams(uri.rawQuery)
        val embedded = params.entries.firstOrNull { (k, v) ->
            k.lowercase() in redirectParamKeys &&
                (v.startsWith("https://", ignoreCase = true) || v.startsWith("http://", ignoreCase = true))
        }?.value ?: return rawUrl
        return unwrapRedirectUrl(embedded, depth + 1)
    }

    private fun parseUrl(rawInput: String, rawUrl: String): ParsedLink {
        val unwrappedUrl = unwrapRedirectUrl(rawUrl)
        val uri = runCatching { URI(unwrappedUrl) }.getOrNull()
            ?: return ParsedLink(rawInput, null, CourierId.GENERIC, "Other", null, null, 0f)

        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") {
            return ParsedLink(rawInput, null, CourierId.GENERIC, "Other", null, null, 0f)
        }

        val host = uri.host?.lowercase()?.removePrefix("www.") ?: return ParsedLink(
            rawInput, null, CourierId.GENERIC, "Other", null, null, 0f
        )
        val path = uri.rawPath.orEmpty()
        val queryParams = parseQueryParams(uri.rawQuery)
        val cleanedParams = queryParams.filterKeys { it.lowercase() !in volatileParams }
        val canonicalQuery = cleanedParams
            .toSortedMap()
            .entries
            .joinToString("&") { (k, v) -> if (v.isEmpty()) k else "$k=$v" }
            .ifEmpty { null }
        val canonicalUrl = buildString {
            append("https://")
            append(host)
            append(path.trimEnd('/').ifEmpty { "/" })
            if (canonicalQuery != null) {
                append('?')
                append(canonicalQuery)
            }
        }

        val matchedRule = rules.firstOrNull { rule ->
            rule.hosts.any { candidate ->
                val normalized = candidate.lowercase().removePrefix("www.")
                host == normalized || host.endsWith(".$normalized")
            }
        }

        if (matchedRule != null) {
            val trackingNumber = extractTrackingId(matchedRule, path, cleanedParams)
            val title = if (trackingNumber != null) {
                "${matchedRule.displayName} • ${trackingNumber.takeLast(6)}"
            } else {
                "${matchedRule.displayName} parcel"
            }
            return ParsedLink(
                rawInput = rawInput,
                canonicalUrl = canonicalUrl,
                courierId = CourierId(matchedRule.id),
                courierDisplayName = matchedRule.displayName,
                trackingNumber = trackingNumber,
                suggestedTitle = title,
                confidence = if (trackingNumber != null) 0.95f else 0.7f,
                suggestedTrackingUrl = canonicalUrl,
                isClosedEcosystem = matchedRule.isClosedEcosystem
            )
        }

        val genericId = cleanedParams.entries.firstOrNull { (k, _) ->
            k.lowercase() in setOf("tracking", "trackingnumber", "awb", "id", "order", "orderid", "order_id", "code")
        }?.value
        val hostLabel = host.substringBefore('.').replaceFirstChar { it.uppercase() }

        return ParsedLink(
            rawInput = rawInput,
            canonicalUrl = canonicalUrl,
            courierId = CourierId.GENERIC,
            courierDisplayName = hostLabel,
            trackingNumber = genericId,
            suggestedTitle = genericId?.let { "$hostLabel • ${it.takeLast(6)}" } ?: "$hostLabel parcel",
            confidence = if (genericId != null) 0.55f else 0.4f,
            suggestedTrackingUrl = canonicalUrl
        )
    }

    private fun matchKeywordRule(text: String): CourierRule? {
        val lower = text.lowercase()
        return rules.firstOrNull { rule ->
            rule.keywords.any { kw -> kw.lowercase() in lower }
        } ?: rules.firstOrNull { rule ->
            rule.displayName.length >= 4 && rule.displayName.lowercase() in lower
        }
    }

    private fun extractEmbeddedOrderId(text: String): String? {
        amazonOrderIdRegex.find(text)?.groupValues?.getOrNull(1)?.let { return it }
        val match = embeddedOrderIdRegex.find(text)?.groupValues?.getOrNull(1)
        return match?.takeIf { candidate -> candidate.any { it.isDigit() } && candidate.length >= 6 }
    }

    private fun extractOrderedDate(text: String, today: LocalDate): LocalDate? {
        val orderedLine = text.lineSequence().firstOrNull { line ->
            val l = line.lowercase()
            "ordered on" in l || "order date" in l || "placed on" in l || "order placed" in l
        } ?: return null
        return parseFirstDateInText(orderedLine, today, allowPastWithoutYear = true)
    }

    private fun extractExpectedDate(text: String, today: LocalDate): LocalDate? {
        val lower = text.lowercase()
        // First inspect lines explicitly mentioning delivery/arrival/expected so an "Ordered" date never wins.
        val etaLine = text.lineSequence().firstOrNull { line ->
            val l = line.lowercase()
            ("arriving" in l || "expected" in l || "delivery" in l || "delivered on" in l) &&
                "ordered on" !in l && "order date" !in l
        }
        if (etaLine != null) {
            val etaLower = etaLine.lowercase()
            if ("today" in etaLower) return today
            if ("tomorrow" in etaLower) return today.plus(1, DateTimeUnit.DAY)
            parseFirstDateInText(etaLine, today, allowPastWithoutYear = false)?.let { return it }
        }
        if ("arriving today" in lower || "delivery today" in lower || "delivering today" in lower ||
            "out for delivery" in lower
        ) {
            return today
        }
        if ("arriving tomorrow" in lower || "delivery tomorrow" in lower || "expected tomorrow" in lower) {
            return today.plus(1, DateTimeUnit.DAY)
        }
        return parseFirstDateInText(text, today, allowPastWithoutYear = false)
    }

    private fun parseFirstDateInText(text: String, today: LocalDate, allowPastWithoutYear: Boolean): LocalDate? {
        isoDateRegex.find(text)?.groupValues?.getOrNull(1)?.let { iso ->
            runCatching { LocalDate.parse(iso) }.getOrNull()?.let { return it }
        }
        dayMonthYearRegex.find(text)?.let { match ->
            val day = match.groupValues[1].toIntOrNull()
            val month = monthNumbers[match.groupValues[2].lowercase().take(3)]
            val year = match.groupValues[3].toIntOrNull() ?: today.year
            if (day != null && month != null) {
                runCatching {
                    val candidate = LocalDate(year, month, day)
                    if (!allowPastWithoutYear && match.groupValues[3].isEmpty() && candidate < today) {
                        LocalDate(year + 1, month, day)
                    } else {
                        candidate
                    }
                }.getOrNull()?.let { return it }
            }
        }
        monthDayYearRegex.find(text)?.let { match ->
            val month = monthNumbers[match.groupValues[1].lowercase().take(3)]
            val day = match.groupValues[2].toIntOrNull()
            val year = match.groupValues[3].toIntOrNull() ?: today.year
            if (day != null && month != null) {
                runCatching {
                    val candidate = LocalDate(year, month, day)
                    if (!allowPastWithoutYear && match.groupValues[3].isEmpty() && candidate < today) {
                        LocalDate(year + 1, month, day)
                    } else {
                        candidate
                    }
                }.getOrNull()?.let { return it }
            }
        }
        return null
    }

    private fun extractStage(text: String): ShipmentStage? {
        val lower = text.lowercase()
        return when {
            "out for delivery" in lower -> ShipmentStage.OUT_FOR_DELIVERY
            "has been delivered" in lower || "was delivered" in lower || "order delivered" in lower ->
                ShipmentStage.DELIVERED
            "cancelled" in lower || "canceled" in lower -> ShipmentStage.CANCELLED
            "returned" in lower || "rto" in lower -> ShipmentStage.RETURNED_TO_SENDER
            "shipped" in lower || "dispatched" in lower || "in transit" in lower || "on the way" in lower ->
                ShipmentStage.IN_TRANSIT
            "order placed" in lower || "order confirmed" in lower || "confirmed" in lower ->
                ShipmentStage.LABEL_CREATED
            else -> null
        }
    }

    private fun extractTrackingId(
        rule: CourierRule,
        path: String,
        params: Map<String, String>
    ): String? {
        rule.urlPathRegex?.let { regexText ->
            val match = Regex(regexText, RegexOption.IGNORE_CASE).find(path)
            val group = match?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
            if (group != null) return group
        }
        val lowerParams = params.entries.associate { (k, v) -> k.lowercase() to v }
        for (key in rule.queryKeys) {
            val value = lowerParams[key.lowercase()]?.takeIf { it.isNotBlank() }
            if (value != null && key.lowercase() != "loc") {
                return value.substringBefore(',').trim()
            }
        }
        return null
    }

    private fun parseQueryParams(rawQuery: String?): Map<String, String> {
        if (rawQuery.isNullOrBlank()) return emptyMap()
        return buildMap {
            for (pair in rawQuery.split('&')) {
                if (pair.isBlank()) continue
                val idx = pair.indexOf('=')
                val key = decode(if (idx >= 0) pair.substring(0, idx) else pair)
                val value = if (idx >= 0) decode(pair.substring(idx + 1)) else ""
                if (key.isNotBlank()) put(key, value)
            }
        }
    }

    private fun decode(s: String): String =
        runCatching { URLDecoder.decode(s, StandardCharsets.UTF_8.name()) }.getOrDefault(s)

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun loadDefaultCourierRules(): List<CourierRule> {
            val stream = DefaultTrackingLinkParser::class.java.classLoader
                ?.getResourceAsStream("courier_rules.json")
                ?: return emptyList()
            return stream.bufferedReader(StandardCharsets.UTF_8).use { reader ->
                json.decodeFromString<List<CourierRule>>(reader.readText())
            }
        }
    }
}
