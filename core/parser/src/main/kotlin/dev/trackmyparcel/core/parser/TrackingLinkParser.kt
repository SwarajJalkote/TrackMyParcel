package dev.trackmyparcel.core.parser

import dev.trackmyparcel.core.model.CourierId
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
    val trackingUrlTemplate: String? = null
)

data class ParsedLink(
    val rawInput: String,
    val canonicalUrl: String?,
    val courierId: CourierId,
    val courierDisplayName: String,
    val trackingNumber: String?,
    val suggestedTitle: String?,
    val confidence: Float,
    val suggestedTrackingUrl: String? = null
)

interface TrackingLinkParser {
    fun parse(rawInput: String): ParsedLink
    fun courierDisplayName(courierId: CourierId): String
    fun allCouriers(): List<CourierRule>
}

class DefaultTrackingLinkParser(
    private val rules: List<CourierRule> = loadDefaultCourierRules()
) : TrackingLinkParser {

    private val rulesById = rules.associateBy { CourierId(it.id) }
    private val urlExtractRegex = Regex("""https?://[^\s<>"')\]]+""", RegexOption.IGNORE_CASE)
    private val bareIdRegex = Regex("""^[A-Za-z0-9\-_]{6,32}$""")
    private val volatileParams = setOf(
        "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content",
        "fbclid", "gclid", "mc_eid", "ref", "ref_", "igshid", "si"
    )
    private val maxInputLength = 4096

    override fun allCouriers(): List<CourierRule> = rules

    override fun courierDisplayName(courierId: CourierId): String =
        rulesById[courierId]?.displayName ?: courierId.value.replaceFirstChar { it.uppercase() }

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

        val extractedUrl = urlExtractRegex.find(safeInput)?.value?.trimEnd('.', ',', ';')
        if (extractedUrl != null) {
            return parseUrl(safeInput, extractedUrl)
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
                    suggestedTrackingUrl = suggestedUrl,
                    courierId = CourierId(matchedRule.id),
                    courierDisplayName = matchedRule.displayName,
                    trackingNumber = id,
                    suggestedTitle = "${matchedRule.displayName} • ${id.takeLast(6)}",
                    confidence = 0.85f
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

        return ParsedLink(
            rawInput = safeInput,
            canonicalUrl = null,
            courierId = CourierId.GENERIC,
            courierDisplayName = "Other",
            trackingNumber = null,
            suggestedTitle = safeInput.lineSequence().firstOrNull()?.take(40)?.trim(),
            confidence = 0.1f
        )
    }

    private fun parseUrl(rawInput: String, rawUrl: String): ParsedLink {
        val uri = runCatching { URI(rawUrl) }.getOrNull()
            ?: return ParsedLink(
                rawInput = rawInput,
                canonicalUrl = null,
                courierId = CourierId.GENERIC,
                courierDisplayName = "Other",
                trackingNumber = null,
                suggestedTitle = null,
                confidence = 0f
            )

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
                suggestedTrackingUrl = canonicalUrl,
                courierId = CourierId(matchedRule.id),
                courierDisplayName = matchedRule.displayName,
                trackingNumber = trackingNumber,
                suggestedTitle = title,
                confidence = if (trackingNumber != null) 0.95f else 0.7f
            )
        }

        val genericId = cleanedParams.entries.firstOrNull { (k, _) ->
            k.lowercase() in setOf("tracking", "trackingnumber", "awb", "id", "order", "code")
        }?.value
        val hostLabel = host.substringBefore('.').replaceFirstChar { it.uppercase() }

        return ParsedLink(
            rawInput = rawInput,
            canonicalUrl = canonicalUrl,
            suggestedTrackingUrl = canonicalUrl,
            courierId = CourierId.GENERIC,
            courierDisplayName = hostLabel,
            trackingNumber = genericId,
            suggestedTitle = genericId?.let { "$hostLabel • ${it.takeLast(6)}" } ?: "$hostLabel parcel",
            confidence = if (genericId != null) 0.55f else 0.4f
        )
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
