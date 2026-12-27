package dev.trackmyparcel.android.ui

import dev.trackmyparcel.android.ui.settings.formatTimeLabel
import dev.trackmyparcel.core.model.CourierId
import dev.trackmyparcel.core.model.DayRange
import dev.trackmyparcel.core.model.EtaAssessment
import dev.trackmyparcel.core.model.Parcel
import dev.trackmyparcel.core.model.ParcelId
import dev.trackmyparcel.core.model.ProviderCapability
import dev.trackmyparcel.core.model.ShipmentStage
import dev.trackmyparcel.core.model.SyncError
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class FormattersTest {
    private val baseNow = Instant.parse("2026-12-27T10:00:00Z")
    private val today = baseNow.toLocalDateTime(TimeZone.currentSystemDefault()).date

    @Test
    fun `formatDate returns Today Tomorrow Yesterday and absolute dates`() {
        assertEquals("Today", Formatters.formatDate(today, baseNow))
        assertEquals("Tomorrow", Formatters.formatDate(today.plus(DatePeriod(days = 1)), baseNow))
        assertEquals("Yesterday", Formatters.formatDate(today.minus(DatePeriod(days = 1)), baseNow))
        assertEquals("5 Jan", Formatters.formatDateAbsolute(LocalDate(2027, 1, 5)))
    }

    @Test
    fun `formatWindow omits identical or missing endpoints`() {
        val d1 = LocalDate(2026, 12, 27)
        val d2 = LocalDate(2026, 12, 29)
        assertNull(Formatters.formatWindow(null, d2))
        assertNull(Formatters.formatWindow(d1, null))
        assertNull(Formatters.formatWindow(d1, d1))
        assertEquals("27 Dec – 29 Dec", Formatters.formatWindow(d1, d2))
    }

    @Test
    fun `formatRelativeTime formats minutes hours and days`() {
        assertEquals("just now", Formatters.formatRelativeTime(baseNow, baseNow))
        assertEquals("12m ago", Formatters.formatRelativeTime(baseNow - 12.minutes, baseNow))
        assertEquals("3h ago", Formatters.formatRelativeTime(baseNow - 3.hours, baseNow))
        assertEquals("2d ago", Formatters.formatRelativeTime(baseNow - 2.days, baseNow))
    }

    @Test
    fun `parcelHeadline combines product and store without duplication`() {
        assertEquals("Coffee Beans - Blue Tokai", Formatters.parcelHeadline(sampleParcel("Coffee Beans", "Blue Tokai")))
        assertEquals("Blue Tokai", Formatters.parcelHeadline(sampleParcel("Blue Tokai", "Blue Tokai")))
        assertEquals("Blue Tokai Coffee", Formatters.parcelHeadline(sampleParcel("Blue Tokai Coffee", "Blue Tokai")))
        assertEquals("Keyboard", Formatters.parcelHeadline(sampleParcel("Keyboard", null)))
    }

    @Test
    fun `deliveryDeltaBadge reports early late and on time`() {
        assertNull(Formatters.deliveryDeltaBadge(sampleParcel("A", null, delta = null)))
        assertEquals("2d early", Formatters.deliveryDeltaBadge(sampleParcel("A", null, delta = DayRange(-2, -2))))
        assertEquals("1d late", Formatters.deliveryDeltaBadge(sampleParcel("A", null, delta = DayRange(1, 1))))
        assertEquals("On time", Formatters.deliveryDeltaBadge(sampleParcel("A", null, delta = DayRange(0, 0))))
    }

    @Test
    fun `describeSyncError maps typed errors to readable copy`() {
        assertEquals("Offline — showing saved data", Formatters.describeSyncError(SyncError.Offline))
        assertEquals("Tracking link returned 404", Formatters.describeSyncError(SyncError.NotFound))
        assertEquals(
            "Couldn't auto-fetch (HTTP 503) — open link",
            Formatters.describeSyncError(SyncError.HttpFailure(503, "Unavailable"))
        )
        assertEquals(
            "Add API key for delhivery in Settings",
            Formatters.describeSyncError(SyncError.MissingApiKey("delhivery"))
        )
    }

    @Test
    fun `formatTimeLabel handles 12h and 24h formats`() {
        assertEquals("12:00 AM", formatTimeLabel(0, 0, is24Hour = false))
        assertEquals("8:30 AM", formatTimeLabel(8, 30, is24Hour = false))
        assertEquals("12:05 PM", formatTimeLabel(12, 5, is24Hour = false))
        assertEquals("9:45 PM", formatTimeLabel(21, 45, is24Hour = false))
        assertEquals("00:00", formatTimeLabel(0, 0, is24Hour = true))
        assertEquals("08:30", formatTimeLabel(8, 30, is24Hour = true))
        assertEquals("21:45", formatTimeLabel(21, 45, is24Hour = true))
    }

    private fun sampleParcel(title: String, store: String?, delta: DayRange? = null): Parcel = Parcel(
        id = ParcelId("p-1"),
        title = title,
        storeName = store,
        trackingUrl = "https://example.com/track/1",
        canonicalUrl = "https://example.com/track/1",
        courierId = CourierId("delhivery"),
        trackingNumber = "12345",
        capability = ProviderCapability.PUBLIC_API,
        stage = ShipmentStage.IN_TRANSIT,
        eta = EtaAssessment(deltaDaysFromCarrier = delta),
        createdAt = baseNow,
        updatedAt = baseNow
    )
}
