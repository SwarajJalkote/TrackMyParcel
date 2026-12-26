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
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShiprocketProviderTest {
    private val sampleJson = """
        {
          "tracking_data": {
            "track_status": 1,
            "shipment_status": 17,
            "shipment_track": [
              {
                "awb_code": "1411234567890",
                "current_status": "Out for Delivery",
                "destination": "Pune",
                "etd": "2026-12-26 00:00:00",
                "courier_name": "Delhivery"
              }
            ],
            "shipment_track_activities": [
              {
                "date": "2026-12-26 08:15:00",
                "status": "Out for Delivery",
                "activity": "Out for delivery with courier executive",
                "location": "Pune"
              },
              {
                "date": "2026-12-24 19:00:00",
                "status": "In Transit",
                "activity": "Departed sorting hub",
                "location": "Mumbai"
              }
            ],
            "is_return": 0
          }
        }
    """.trimIndent()

    @Test
    fun `skips handling when no token is configured`() {
        val client = HttpClient(MockEngine { respond("", HttpStatusCode.OK) })
        val provider = ShiprocketProvider(client, tokenProvider = { null })
        val req = FetchRequest(
            parcelId = ParcelId("p1"),
            courierId = CourierId("shiprocket"),
            canonicalUrl = "https://shiprocket.co/tracking/1411234567890",
            trackingNumber = "1411234567890"
        )
        assertFalse(provider.canHandle(req))
    }

    @Test
    fun `parses Shiprocket tracking_data fixture into normalized snapshot`() = runTest {
        var authHeader: String? = null
        val client = HttpClient(MockEngine { request ->
            authHeader = request.headers[HttpHeaders.Authorization]
            respond(sampleJson, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        })
        val provider = ShiprocketProvider(client, tokenProvider = { "test-jwt" })
        val req = FetchRequest(
            parcelId = ParcelId("p1"),
            courierId = CourierId("shiprocket"),
            canonicalUrl = "https://shiprocket.co/tracking/1411234567890",
            trackingNumber = "1411234567890"
        )
        assertTrue(provider.canHandle(req))

        val result = provider.fetch(req)
        assertEquals("Bearer test-jwt", authHeader)
        assertTrue(result is FetchResult.Updated)
        val snap = (result as FetchResult.Updated).snapshot
        assertEquals(ShipmentStage.OUT_FOR_DELIVERY, snap.stage)
        assertEquals(LocalDate(2026, 12, 26), snap.carrierExpectedDate)
        assertEquals("Pune", snap.destination?.label)
        assertEquals("Mumbai", snap.origin?.label)
        assertEquals("Pune", snap.currentLocation?.label)
        assertEquals(2, snap.events.size)
    }

    @Test
    fun `maps 401 token error cleanly`() = runTest {
        val client = HttpClient(MockEngine {
            respond("Unauthorized", HttpStatusCode.Unauthorized)
        })
        val provider = ShiprocketProvider(client, tokenProvider = { "expired" })
        val result = provider.fetch(
            FetchRequest(ParcelId("p1"), CourierId("shiprocket"), "https://shiprocket.co/tracking/123", "123")
        )
        assertTrue(result is FetchResult.Failed)
        assertTrue((result as FetchResult.Failed).error is SyncError.RequiresUserAuthOrCaptcha)
    }

    @Test
    fun `maps return flag to RETURNED_TO_SENDER`() = runTest {
        val rtoJson = """
            {
              "tracking_data": {
                "track_status": 1,
                "shipment_status": 10,
                "shipment_track": [{"awb_code": "999", "current_status": "RTO Initiated"}],
                "shipment_track_activities": [],
                "is_return": 1
              }
            }
        """.trimIndent()
        val client = HttpClient(MockEngine { respond(rtoJson, HttpStatusCode.OK) })
        val provider = ShiprocketProvider(client, tokenProvider = { "tok" })
        val result = provider.fetch(
            FetchRequest(ParcelId("p2"), CourierId("shiprocket"), null, "999")
        )
        assertTrue(result is FetchResult.Updated)
        assertEquals(ShipmentStage.RETURNED_TO_SENDER, (result as FetchResult.Updated).snapshot.stage)
    }

    @Test
    fun `public page provider extracts server-rendered apidata for bare delhivery awb`() = runTest {
        val html = """
            <html><head></head><body>
              <script>
                var apidata = {
                  "meta": {"title": "Corridor Seven Coffee Roasters - Order Tracking - By Shiprocket"},
                  "company": {"name": "Corridor Seven Coffee Roasters"},
                  "order": {"order_date": "25 Dec 2026"},
                  "tracking_data": {
                    "track_status": 1,
                    "shipment_status": 6,
                    "etd": "2026-12-28 10:47:40",
                    "shipment_track": [{
                      "awb_code": "1091414416994",
                      "current_status": "Shipped",
                      "origin": "Nagpur",
                      "destination": "Amravati",
                      "edd": "2026-12-30 23:59:59",
                      "courier_name": "Delhivery Air"
                    }],
                    "shipment_track_activities": [{
                      "date": "2026-12-26 18:37:21",
                      "status": "X-PIOM",
                      "sr-status-label": "SHIPPED",
                      "activity": "In Transit - Shipment Recieved at Origin Center",
                      "location": "Nagpur_KhadgaonRd_D (Maharashtra)"
                    }]
                  }
                };
              </script>
            </body></html>
        """.trimIndent()
        val provider = ShiprocketPublicPageProvider(HttpClient(MockEngine { respond(html, HttpStatusCode.OK) }))
        val req = FetchRequest(ParcelId("p3"), CourierId("delhivery"), null, "1091414416994")
        assertTrue(provider.canHandle(req))
        val result = provider.fetch(req)
        assertTrue(result is FetchResult.Updated)
        val snap = (result as FetchResult.Updated).snapshot
        assertEquals(ShipmentStage.IN_TRANSIT, snap.stage)
        assertEquals(LocalDate(2026, 12, 25), snap.orderedDate)
        assertEquals(LocalDate(2026, 12, 28), snap.carrierExpectedDate)
        assertEquals("Corridor Seven Coffee Roasters", snap.storeName)
        assertEquals("https://shiprocket.co/tracking/1091414416994", snap.trackingUrl)
        assertEquals("Nagpur", snap.origin?.label)
        assertEquals("Amravati", snap.destination?.label)
        assertEquals("Corridor Seven Coffee Roasters", snap.suggestedTitle)
        assertEquals(1, snap.events.size)
    }
}
