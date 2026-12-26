package dev.trackmyparcel.core.provider

import dev.trackmyparcel.core.model.SyncError
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode

/**
 * Shared HTTP status-to-SyncError mapper for courier API providers.
 * Returns null when the response is 2xx and ready for body parsing.
 */
internal fun mapHttpFailure(
    response: HttpResponse,
    authFallbackUrl: String
): FetchResult? = when (response.status) {
    HttpStatusCode.NotModified -> FetchResult.NotModified
    HttpStatusCode.NotFound -> FetchResult.Failed(SyncError.NotFound)
    HttpStatusCode.Unauthorized, HttpStatusCode.Forbidden ->
        FetchResult.Failed(SyncError.RequiresUserAuthOrCaptcha(authFallbackUrl))
    HttpStatusCode.TooManyRequests -> {
        val retryAfter = response.headers[HttpHeaders.RetryAfter]?.toLongOrNull()
        FetchResult.Failed(SyncError.RateLimited(retryAfter))
    }
    else -> if (response.status.value !in 200..299) {
        FetchResult.Failed(SyncError.HttpFailure(response.status.value, response.status.description))
    } else {
        null
    }
}
