package dev.trackmyparcel.core.provider

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RedirectResolverTest {

    @Test
    fun `resolves SparkPost mmtrkr 302 redirect to Tata 1mg URL`() = runTest {
        val wrapped = "https://sp-t1.mmtrkr.com/f/a/abc123/AASgtxA~/xyz"
        val target = "https://www.1mg.com/trackOrder?orderId=PO35926515732151&utm_source=email&utm_campaign=TrackOrder"
        val client = HttpClient(MockEngine { request ->
            if (request.url.toString() == wrapped) {
                respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, target))
            } else {
                respond("", HttpStatusCode.OK)
            }
        }) {
            followRedirects = false
        }

        val resolver = RedirectResolver(client)
        assertTrue(resolver.shouldResolve(wrapped, isGenericCourier = true))
        assertEquals(target, resolver.resolve(wrapped))
    }

    @Test
    fun `falls back from HEAD 405 to GET redirect`() = runTest {
        val shortUrl = "https://amzn.in/d/abc123"
        val target = "https://www.amazon.in/progress-tracker/package?orderId=406-3246759-5128355"
        val client = HttpClient(MockEngine { request ->
            if (request.url.toString() == shortUrl && request.method.value == "HEAD") {
                respond("", HttpStatusCode.MethodNotAllowed)
            } else if (request.url.toString() == shortUrl) {
                respond("", HttpStatusCode.MovedPermanently, headersOf(HttpHeaders.Location, target))
            } else {
                respond("", HttpStatusCode.OK)
            }
        }) {
            followRedirects = false
        }

        val resolver = RedirectResolver(client)
        assertEquals(target, resolver.resolve(shortUrl))
    }

    @Test
    fun `does not flag clean known courier URLs`() {
        val client = HttpClient(MockEngine { respond("", HttpStatusCode.OK) }) { followRedirects = false }
        val resolver = RedirectResolver(client)
        assertFalse(resolver.shouldResolve("https://shiprocket.co/tracking/1091414416994", isGenericCourier = false))
    }
}
