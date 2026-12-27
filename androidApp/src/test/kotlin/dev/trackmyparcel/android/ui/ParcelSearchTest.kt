package dev.trackmyparcel.android.ui

import dev.trackmyparcel.core.model.CourierId
import dev.trackmyparcel.core.model.GeoPlace
import dev.trackmyparcel.core.model.Parcel
import dev.trackmyparcel.core.model.ParcelId
import dev.trackmyparcel.core.model.ProviderCapability
import dev.trackmyparcel.core.model.ShipmentStage
import kotlinx.datetime.Instant
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ParcelSearchTest {
    private val now = Instant.parse("2026-12-27T10:00:00Z")
    private val parcel = Parcel(
        id = ParcelId("p-1"),
        title = "Mechanical Keyboard",
        storeName = "Meckeys",
        trackingUrl = "https://example.com/track/DLH998877",
        canonicalUrl = "https://example.com/track/DLH998877",
        courierId = CourierId("delhivery"),
        trackingNumber = "DLH998877",
        capability = ProviderCapability.PUBLIC_API,
        stage = ShipmentStage.IN_TRANSIT,
        origin = GeoPlace(label = "Cuttack, OD, IN", countryCode = "IN", regionCode = "OD", postalCode = null),
        currentLocation = GeoPlace(label = "Nagpur, MH, IN", countryCode = "IN", regionCode = "MH", postalCode = null),
        destination = GeoPlace(label = "Pune, MH, IN", countryCode = "IN", regionCode = "MH", postalCode = null),
        notes = "Leave at reception",
        createdAt = now,
        updatedAt = now
    )

    @Test
    fun `blank query matches any parcel`() {
        assertTrue(matchesParcelSearch(parcel, "", "Delhivery"))
        assertTrue(matchesParcelSearch(parcel, "   ", "Delhivery"))
    }

    @Test
    fun `matches title store tracking number courier route and notes case-insensitively`() {
        assertTrue(matchesParcelSearch(parcel, "keyboard", "Delhivery"))
        assertTrue(matchesParcelSearch(parcel, "MECKEYS", "Delhivery"))
        assertTrue(matchesParcelSearch(parcel, "dlh9988", "Delhivery"))
        assertTrue(matchesParcelSearch(parcel, "delhivery", "Delhivery Courier"))
        assertTrue(matchesParcelSearch(parcel, "courier", "Delhivery Courier"))
        assertTrue(matchesParcelSearch(parcel, "cuttack", "Delhivery"))
        assertTrue(matchesParcelSearch(parcel, "nagpur", "Delhivery"))
        assertTrue(matchesParcelSearch(parcel, "pune", "Delhivery"))
        assertTrue(matchesParcelSearch(parcel, "reception", "Delhivery"))
    }

    @Test
    fun `returns false when no field matches`() {
        assertFalse(matchesParcelSearch(parcel, "headphones", "Delhivery"))
    }
}
