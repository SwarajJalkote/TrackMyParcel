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
    }
}
