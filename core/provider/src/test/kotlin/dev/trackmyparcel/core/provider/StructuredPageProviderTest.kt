package dev.trackmyparcel.core.provider

import dev.trackmyparcel.core.model.CourierId
import dev.trackmyparcel.core.model.ParcelId
import dev.trackmyparcel.core.model.ShipmentStage
import dev.trackmyparcel.core.model.SyncError
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StructuredPageProviderTest {
    private val fixedClock = object : Clock {
        override fun now(): Instant = Instant.parse("2026-12-26T08:00:00Z")
    }

    @Test
    fun `parses schema org ParcelDelivery json ld`() = runTest {
        val html = """
            <html><head>
              <script type="application/ld+json">
                {
                  "@context": "https://schema.org",
                  "@type": "ParcelDelivery",
                  "deliveryStatus": "Out for delivery",
                  "expectedArrivalUntil": "2026-12-26",
                  "deliveryAddress": {
                    "addressLocality": "Pune",
                    "addressRegion": "MH",
                    "addressCountry": "IN"
                  }
                }
              </script>
            </head><body>Tracking</body></html>
        """.trimIndent()
        val client = HttpClient(MockEngine {
            respond(html, HttpStatusCode.OK, headersOf(HttpHeaders.ETag, "\"v1\""))
        })
        val provider = StructuredPageProvider(client, fixedClock)
        val result = provider.fetch(
            FetchRequest(ParcelId("p1"), CourierId.GENERIC, "https://example.com/track/1", "1")
        )
        assertTrue(result is FetchResult.Updated)
        val snapshot = (result as FetchResult.Updated).snapshot
        assertEquals(ShipmentStage.OUT_FOR_DELIVERY, snapshot.stage)
        assertEquals(LocalDate(2026, 12, 26), snapshot.carrierExpectedDate)
        assertEquals("\"v1\"", snapshot.etag)
    }

    @Test
    fun `stops gracefully on captcha challenge`() = runTest {
        val html = """<html><body><div class="cf-turnstile">Verify you are human</div></body></html>"""
        val client = HttpClient(MockEngine { respond(html, HttpStatusCode.OK) })
        val provider = StructuredPageProvider(client, fixedClock)
        val result = provider.fetch(
            FetchRequest(ParcelId("p1"), CourierId.GENERIC, "https://example.com/track/1", "1")
        )
        assertTrue(result is FetchResult.Failed)
        assertTrue((result as FetchResult.Failed).error is SyncError.RequiresUserAuthOrCaptcha)
    }

    @Test
    fun `propagates rate limit retry after header`() = runTest {
        val client = HttpClient(MockEngine {
            respond("Too many requests", HttpStatusCode.TooManyRequests, headersOf(HttpHeaders.RetryAfter, "120"))
        })
        val provider = StructuredPageProvider(client, fixedClock)
        val result = provider.fetch(
            FetchRequest(ParcelId("p1"), CourierId.GENERIC, "https://example.com/track/1", "1")
        )
        assertTrue(result is FetchResult.Failed)
        val error = (result as FetchResult.Failed).error as SyncError.RateLimited
        assertEquals(120L, error.retryAfterSeconds)
    }
}
