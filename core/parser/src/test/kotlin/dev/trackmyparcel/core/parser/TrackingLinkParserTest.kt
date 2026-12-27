package dev.trackmyparcel.core.parser

import dev.trackmyparcel.core.model.CourierId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackingLinkParserTest {
    private val parser = DefaultTrackingLinkParser()

    @Test
    fun `normalizes tracking url and strips utm params`() {
        val result = parser.parse(
            "http://www.delhivery.com/track/package/1234567890123?utm_source=sms&fbclid=abc&waybill=1234567890123"
        )
        assertEquals(CourierId("delhivery"), result.courierId)
        assertEquals("1234567890123", result.trackingNumber)
        assertEquals("https://delhivery.com/track/package/1234567890123?waybill=1234567890123", result.canonicalUrl)
        assertTrue(result.confidence >= 0.9f)
    }

    @Test
    fun `extracts url from noisy share sheet message`() {
        val shareText = "Your order has shipped! Track here: https://www.ups.com/track?tracknum=1Z999AA10123456784&utm_medium=email."
        val result = parser.parse(shareText)
        assertEquals(CourierId("ups"), result.courierId)
        assertEquals("1Z999AA10123456784", result.trackingNumber)
        assertEquals("https://ups.com/track?tracknum=1Z999AA10123456784", result.canonicalUrl)
    }

    @Test
    fun `detects bare india post tracking number`() {
        val result = parser.parse("ee123456789in")
        assertEquals(CourierId("indiapost"), result.courierId)
        assertEquals("EE123456789IN", result.trackingNumber)
        assertNull(result.canonicalUrl)
    }

    @Test
    fun `builds suggested tracking url for bare delhivery id`() {
        val result = parser.parse("1091414416994")
        assertEquals(CourierId("delhivery"), result.courierId)
        assertEquals("1091414416994", result.trackingNumber)
        assertNull(result.canonicalUrl)
        assertEquals("https://www.delhivery.com/track/package/1091414416994", result.suggestedTrackingUrl)
    }

    @Test
    fun `rejects non-http schemes safely`() {
        val result = parser.parse("javascript:alert(1)")
        assertNull(result.canonicalUrl)
        assertEquals(CourierId.GENERIC, result.courierId)
    }

    @Test
    fun `loads bundled courier rules`() {
        assertTrue(parser.allCouriers().size >= 10)
        assertNotNull(parser.courierDisplayName(CourierId("shiprocket")))
        assertTrue(parser.isClosedEcosystem(CourierId("amazon")))
        assertTrue(parser.isClosedEcosystem(CourierId("1mg")))
    }

    @Test
    fun `extracts amazon india order id date and stage from share text`() {
        val fixedClock = object : kotlinx.datetime.Clock {
            override fun now() = kotlinx.datetime.Instant.parse("2026-12-27T06:00:00Z")
        }
        val testParser = DefaultTrackingLinkParser(clock = fixedClock, timeZoneProvider = { kotlinx.datetime.TimeZone.UTC })
        val result = testParser.parse(
            "Your Amazon.in order #404-1234567-7654321 has shipped! Arriving by 30 Dec 2026. https://amzn.in/d/abc123?tag=foo-21"
        )
        assertEquals(CourierId("amazon"), result.courierId)
        assertTrue(result.isClosedEcosystem)
        assertEquals("404-1234567-7654321", result.trackingNumber)
        assertEquals("https://amzn.in/d/abc123", result.canonicalUrl)
        assertEquals(kotlinx.datetime.LocalDate(2026, 12, 30), result.extractedExpectedDate)
        assertEquals(dev.trackmyparcel.core.model.ShipmentStage.IN_TRANSIT, result.extractedStage)
        assertEquals("Amazon", result.extractedStoreName)
    }

    @Test
    fun `extracts tata 1mg details from text without url`() {
        val fixedClock = object : kotlinx.datetime.Clock {
            override fun now() = kotlinx.datetime.Instant.parse("2026-12-27T06:00:00Z")
        }
        val testParser = DefaultTrackingLinkParser(clock = fixedClock, timeZoneProvider = { kotlinx.datetime.TimeZone.UTC })
        val result = testParser.parse(
            "Your Tata 1mg order ID: 1MG98765432 is out for delivery today"
        )
        assertEquals(CourierId("1mg"), result.courierId)
        assertTrue(result.isClosedEcosystem)
        assertEquals("1MG98765432", result.trackingNumber)
        assertEquals(kotlinx.datetime.LocalDate(2026, 12, 27), result.extractedExpectedDate)
        assertEquals(dev.trackmyparcel.core.model.ShipmentStage.OUT_FOR_DELIVERY, result.extractedStage)
        assertEquals("Tata 1mg", result.extractedStoreName)
    }

    @Test
    fun `unwraps amazon email redirect url and extracts orderId`() {
        val wrapped = "https://www.amazon.in/gp/r.html?C=29DYNBFGCCQL3&K=21IBG6R23Y4FL&M=urn:rtn:msg:20261224230026e1423e67e1684cf1a14807777680p0eu&R=3JUYZJY7C96QZ&T=C&U=https%3A%2F%2Fwww.amazon.in%2Fprogress-tracker%2Fpackage%3ForderId%3D406-3246759-5128355%26packageIndex%3D0%26shipmentId%3DTnHqVn0vz%26vt%3DNOTIFICATIONS&H=CTC0ZM1RFJZKVZ4HE6HRDTXAEDKA"
        val result = parser.parse(wrapped)
        assertEquals(CourierId("amazon"), result.courierId)
        assertTrue(result.isClosedEcosystem)
        assertEquals("406-3246759-5128355", result.trackingNumber)
        assertEquals(
            "https://amazon.in/progress-tracker/package?orderId=406-3246759-5128355&packageIndex=0&shipmentId=TnHqVn0vz",
            result.canonicalUrl
        )
        assertNull(result.extractedExpectedDate)
    }

    @Test
    fun `extracts separate ordered and expected dates from browser page text`() {
        val fixedClock = object : kotlinx.datetime.Clock {
            override fun now() = kotlinx.datetime.Instant.parse("2026-12-27T06:00:00Z")
        }
        val testParser = DefaultTrackingLinkParser(clock = fixedClock, timeZoneProvider = { kotlinx.datetime.TimeZone.UTC })
        val pageText = """
            https://amazon.in/progress-tracker/package?orderId=406-3246759-5128355
            Ordered on 24 Dec 2026
            Shipped
            Arriving Tuesday, 29 Dec 2026
        """.trimIndent()
        val result = testParser.parse(pageText)
        assertEquals(CourierId("amazon"), result.courierId)
        assertEquals("406-3246759-5128355", result.trackingNumber)
        assertEquals(kotlinx.datetime.LocalDate(2026, 12, 24), result.extractedOrderedDate)
        assertEquals(kotlinx.datetime.LocalDate(2026, 12, 29), result.extractedExpectedDate)
        assertEquals(dev.trackmyparcel.core.model.ShipmentStage.IN_TRANSIT, result.extractedStage)
    }
}
