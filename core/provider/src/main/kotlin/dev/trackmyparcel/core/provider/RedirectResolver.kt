package dev.trackmyparcel.core.provider

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.head
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import java.net.URI

/**
 * Resolves server-side HTTP redirect chains (email click-trackers like SparkPost/SendGrid
 * and URL shorteners like amzn.in / fkrt.it / bit.ly) using ONLY `Location` headers.
 *
 * Requires an [HttpClient] configured with `followRedirects = false`.
 * Never downloads bodies, never solves CAPTCHAs, and only follows `https://` targets.
 */
class RedirectResolver(
    private val httpClient: HttpClient,
    private val maxHops: Int = 5
) {
    private val shortenerHosts = setOf(
        "amzn.in", "amzn.to", "a.co",
        "fkrt.it", "fkrt.co", "myntr.it",
        "bit.ly", "tinyurl.com", "t.co", "rb.gy", "is.gd", "shorturl.at"
    )
    private val trackerPathMarkers = listOf("/f/a/", "/ls/click", "/CL0/", "/r.html", "/track/click")

    /** True when the URL looks like a click-tracker or shortener worth resolving. */
    fun shouldResolve(url: String?, isGenericCourier: Boolean): Boolean {
        if (url == null || !url.startsWith("https://", ignoreCase = true)) return false
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        val host = uri.host?.lowercase()?.removePrefix("www.") ?: return false
        val path = uri.rawPath.orEmpty()
        if (host in shortenerHosts) return true
        if (trackerPathMarkers.any { path.contains(it, ignoreCase = true) }) return true
        return isGenericCourier
    }

    /**
     * Follows up to [maxHops] HTTP 301/302/303/307/308 `Location` redirects and returns the
     * final HTTPS URL (or the original URL if no redirect occurred / offline / error).
     */
    suspend fun resolve(startUrl: String): String {
        if (!startUrl.startsWith("https://", ignoreCase = true)) return startUrl
        var current = startUrl
        repeat(maxHops) {
            val location = fetchRedirectLocation(current) ?: return current
            val next = resolveRelativeLocation(current, location) ?: return current
            if (!next.startsWith("https://", ignoreCase = true)) return current
            if (next == current) return current
            current = next
        }
        return current
    }

    private suspend fun fetchRedirectLocation(url: String): String? {
        val headResponse = runCatching {
            httpClient.head(url) {
                header(HttpHeaders.UserAgent, "TrackMyParcel/1.0")
            }
        }.getOrNull()

        if (headResponse != null) {
            if (isRedirect(headResponse.status)) {
                return headResponse.headers[HttpHeaders.Location]
            }
            if (headResponse.status != HttpStatusCode.MethodNotAllowed &&
                headResponse.status != HttpStatusCode.BadRequest &&
                headResponse.status != HttpStatusCode.Forbidden
            ) {
                return null
            }
        }

        val getResponse = runCatching {
            httpClient.get(url) {
                header(HttpHeaders.UserAgent, "Mozilla/5.0 TrackMyParcel/1.0")
            }
        }.getOrNull() ?: return null

        return if (isRedirect(getResponse.status)) {
            getResponse.headers[HttpHeaders.Location]
        } else {
            null
        }
    }

    private fun isRedirect(status: HttpStatusCode): Boolean = status.value in setOf(301, 302, 303, 307, 308)

    private fun resolveRelativeLocation(baseUrl: String, location: String): String? {
        val trimmed = location.trim().takeIf { it.isNotEmpty() } ?: return null
        return runCatching {
            val resolved = URI(baseUrl).resolve(trimmed).toString()
            if (resolved.startsWith("http://", ignoreCase = true)) {
                "https://" + resolved.removePrefix("http://").removePrefix("HTTP://")
            } else {
                resolved
            }
        }.getOrNull()
    }
}
