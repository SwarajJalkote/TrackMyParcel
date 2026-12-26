package dev.trackmyparcel.core.provider

import dev.trackmyparcel.core.model.CourierId
import dev.trackmyparcel.core.model.ParcelId
import dev.trackmyparcel.core.model.ShipmentStage
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CourierProvidersTest {

    @Test
    fun `delhivery parses shipment data and scans with Token auth`() = runTest {
        var auth: String? = null
        val json = """
            {
              "ShipmentData": [{
                "Shipment": {
                  "AWB": "1234567890123",
                  "Origin": "Delhi",
                  "Destination": "Mumbai",
                  "ExpectedDeliveryDate": "2026-12-29T23:59:59",
                  "Status": {"Status": "In Transit", "UpdateDateTime": "2026-12-26T14:20:00"},
                  "Scans": [
                    {"ScanDetail": {"Scan": "In Transit", "ScanTime": "2026-12-26T14:20:00", "ScannedLocation": "Nagpur Hub", "Instructions": "In transit to Mumbai"}},
                    {"ScanDetail": {"Scan": "Manifested", "ScanTime": "2026-12-24T11:00:00", "ScannedLocation": "Delhi Hub", "Instructions": "Shipment info received"}}
                  ]
                }
              }]
            }
        """.trimIndent()
        val provider = DelhiveryProvider(
            HttpClient(MockEngine { req ->
                auth = req.headers[HttpHeaders.Authorization]
                respond(json, HttpStatusCode.OK)
            }),
            tokenProvider = { "delhivery-tok" }
        )
        val result = provider.fetch(FetchRequest(ParcelId("p1"), CourierId("delhivery"), null, "1234567890123"))
        assertEquals("Token delhivery-tok", auth)
        assertTrue(result is FetchResult.Updated)
        val snap = (result as FetchResult.Updated).snapshot
        assertEquals(ShipmentStage.IN_TRANSIT, snap.stage)
        assertEquals("Delhi", snap.origin?.label)
        assertEquals("Mumbai", snap.destination?.label)
        assertEquals("Nagpur Hub", snap.currentLocation?.label)
        assertEquals(LocalDate(2026, 12, 29), snap.carrierExpectedDate)
        assertEquals(2, snap.events.size)
    }

    @Test
    fun `ups parses trackResponse and sends transId header`() = runTest {
        var transId: String? = null
        val json = """
            {
              "trackResponse": {
                "shipment": [{
                  "shipTo": {"address": {"city": "Austin", "stateProvince": "TX", "postalCode": "78701", "countryCode": "US"}},
                  "package": [{
                    "currentStatus": {"description": "Out for Delivery", "simplifiedCode": "OUT_FOR_DELIVERY"},
                    "deliveryDate": [{"date": "20261226"}],
                    "activity": [{
                      "date": "20261226", "time": "083000",
                      "status": {"description": "Out for Delivery"},
                      "location": {"address": {"city": "Austin", "stateProvince": "TX", "countryCode": "US"}}
                    }]
                  }]
                }]
              }
            }
        """.trimIndent()
        val provider = UpsProvider(
            HttpClient(MockEngine { req ->
                transId = req.headers["transId"]
                respond(json, HttpStatusCode.OK)
            }),
            tokenProvider = { "ups-bearer" }
        )
        val result = provider.fetch(FetchRequest(ParcelId("p2"), CourierId("ups"), null, "1Z999AA10123456784"))
        assertTrue(!transId.isNullOrBlank())
        assertTrue(result is FetchResult.Updated)
        val snap = (result as FetchResult.Updated).snapshot
        assertEquals(ShipmentStage.OUT_FOR_DELIVERY, snap.stage)
        assertEquals(LocalDate(2026, 12, 26), snap.carrierExpectedDate)
        assertEquals("Austin, TX, US", snap.destination?.label)
    }

    @Test
    fun `usps parses v3 trackingEvents`() = runTest {
        val json = """
            {
              "statusCategory": "Delivered",
              "expectedDeliveryDate": "2026-12-26T00:00:00Z",
              "trackingEvents": [{
                "eventType": "Delivered",
                "eventTimestamp": "2026-12-26T14:32:00Z",
                "eventCity": "Seattle",
                "eventState": "WA",
                "eventZIPCode": "98101",
                "eventCountry": "US"
              }]
            }
        """.trimIndent()
        val provider = UspsProvider(
            HttpClient(MockEngine { respond(json, HttpStatusCode.OK) }),
            tokenProvider = { "usps-bearer" }
        )
        val result = provider.fetch(FetchRequest(ParcelId("p3"), CourierId("usps"), null, "9400111899223456789012"))
        assertTrue(result is FetchResult.Updated)
        val snap = (result as FetchResult.Updated).snapshot
        assertEquals(ShipmentStage.DELIVERED, snap.stage)
        assertEquals(LocalDate(2026, 12, 26), snap.actualDeliveredDate)
        assertEquals("Seattle, WA, US", snap.currentLocation?.label)
    }

    @Test
    fun `blue dart parses JWTToken credentials and ShipmentData`() = runTest {
        var jwt: String? = null
        val json = """
            {
              "ShipmentData": {
                "Shipment": [{
                  "Status": "SHIPMENT DELIVERED",
                  "StatusType": "Delivered",
                  "StatusDate": "26 December 2026",
                  "ExpectedDeliveryDate": "26 December 2026",
                  "Destination": "PNQ",
                  "DestinationArea": "Pune",
                  "Scans": {
                    "ScanDetail": [{
                      "ScanDate": "26 December 2026",
                      "ScanTime": "1423",
                      "ScanLocation": "Pune",
                      "ScanCode": "Delivered",
                      "Remarks": "Delivered to recipient"
                    }]
                  }
                }]
              }
            }
        """.trimIndent()
        val provider = BlueDartProvider(
            HttpClient(MockEngine { req ->
                jwt = req.headers["JWTToken"]
                respond(json, HttpStatusCode.OK)
            }),
            credentialsProvider = { "myjwt|mylogin|mykey" }
        )
        assertTrue(provider.canHandle(FetchRequest(ParcelId("p4"), CourierId("bluedart"), null, "76662235090")))
        val result = provider.fetch(FetchRequest(ParcelId("p4"), CourierId("bluedart"), null, "76662235090"))
        assertEquals("myjwt", jwt)
        assertTrue(result is FetchResult.Updated)
        val snap = (result as FetchResult.Updated).snapshot
        assertEquals(ShipmentStage.DELIVERED, snap.stage)
        assertEquals(LocalDate(2026, 12, 26), snap.actualDeliveredDate)
        assertEquals("Pune, PNQ", snap.destination?.label)
    }

    @Test
    fun `blue dart rejects malformed credentials cleanly`() {
        val provider = BlueDartProvider(
            HttpClient(MockEngine { respond("", HttpStatusCode.OK) }),
            credentialsProvider = { "only-one-part" }
        )
        assertFalse(provider.canHandle(FetchRequest(ParcelId("p5"), CourierId("bluedart"), null, "76662235090")))
    }
}
