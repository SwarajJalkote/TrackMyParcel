package dev.trackmyparcel.core.eta

import dev.trackmyparcel.core.model.EtaReason
import dev.trackmyparcel.core.model.GeoPlace
import dev.trackmyparcel.core.model.ShipmentStage
import dev.trackmyparcel.core.model.TimingStatus
import dev.trackmyparcel.core.model.TrackingEvent
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EtaEstimatorTest {
    private val estimator = EtaEstimator()
    private val tz = TimeZone.UTC
    private val now = Instant.parse("2026-12-26T09:00:00Z")

    @Test
    fun `out for delivery resolves to arriving today`() {
        val result = estimator.estimate(
            stage = ShipmentStage.OUT_FOR_DELIVERY,
            carrierExpectedDate = LocalDate(2026, 12, 27),
            userExpectedDateOverride = null,
            actualDeliveredDate = null,
            currentLocation = GeoPlace("Pune, MH"),
            destination = GeoPlace("Pune, MH"),
            events = emptyList(),
            now = now,
            timeZone = tz
        )
        assertEquals(TimingStatus.ARRIVING_TODAY, result.timingStatus)
        assertEquals(LocalDate(2026, 12, 26), result.expectedDate)
        assertTrue(result.reasons.any { it is EtaReason.OutForDelivery })
    }

    @Test
    fun `close to destination flags likely early`() {
        val result = estimator.estimate(
            stage = ShipmentStage.IN_TRANSIT,
            carrierExpectedDate = LocalDate(2026, 12, 29),
            userExpectedDateOverride = null,
            actualDeliveredDate = null,
            currentLocation = GeoPlace("Mumbai, IN"),
            destination = GeoPlace("Pune, IN"),
            events = listOf(
                TrackingEvent("e1", Instant.parse("2026-12-26T06:00:00Z"), "Departed hub")
            ),
            now = now,
            timeZone = tz
        )
        assertEquals(TimingStatus.LIKELY_EARLY, result.timingStatus)
        assertTrue(result.reasons.any { it is EtaReason.CloseToDestination })
    }

    @Test
    fun `far from destination with next day eta flags likely late`() {
        val result = estimator.estimate(
            stage = ShipmentStage.IN_TRANSIT,
            carrierExpectedDate = LocalDate(2026, 12, 27),
            userExpectedDateOverride = null,
            actualDeliveredDate = null,
            currentLocation = GeoPlace("Delhi, IN"),
            destination = GeoPlace("Bengaluru, IN"),
            events = listOf(
                TrackingEvent("e1", Instant.parse("2026-12-26T05:00:00Z"), "In transit")
            ),
            now = now,
            timeZone = tz
        )
        assertEquals(TimingStatus.LIKELY_LATE, result.timingStatus)
        assertTrue(result.latestDate!! > LocalDate(2026, 12, 27))
    }

    @Test
    fun `stale tracking over 48 hours warns and widens window`() {
        val result = estimator.estimate(
            stage = ShipmentStage.IN_TRANSIT,
            carrierExpectedDate = LocalDate(2026, 12, 28),
            userExpectedDateOverride = null,
            actualDeliveredDate = null,
            currentLocation = GeoPlace("Nagpur, IN"),
            destination = GeoPlace("Pune, IN"),
            events = listOf(
                TrackingEvent("e1", Instant.parse("2026-12-23T01:00:00Z"), "Arrived at sorting")
            ),
            now = now,
            timeZone = tz
        )
        assertEquals(TimingStatus.LIKELY_LATE, result.timingStatus)
        assertTrue(result.reasons.any { it is EtaReason.StaleTracking })
    }

    @Test
    fun `passed expected date marks delayed`() {
        val result = estimator.estimate(
            stage = ShipmentStage.IN_TRANSIT,
            carrierExpectedDate = LocalDate(2026, 12, 24),
            userExpectedDateOverride = null,
            actualDeliveredDate = null,
            currentLocation = null,
            destination = null,
            events = emptyList(),
            now = now,
            timeZone = tz
        )
        assertEquals(TimingStatus.DELAYED, result.timingStatus)
        assertTrue(result.reasons.any { it is EtaReason.PassedExpectedDate })
    }

    @Test
    fun `international shipment includes customs reason`() {
        val result = estimator.estimate(
            stage = ShipmentStage.IN_TRANSIT,
            carrierExpectedDate = null,
            userExpectedDateOverride = null,
            actualDeliveredDate = null,
            currentLocation = GeoPlace("Shenzhen, CN"),
            destination = GeoPlace("Pune, IN"),
            events = emptyList(),
            now = now,
            timeZone = tz
        )
        assertTrue(result.reasons.any { it is EtaReason.InternationalCustoms })
    }

    @Test
    fun `computes distance-based route progress from origin to destination`() {
        val result = estimator.estimate(
            stage = ShipmentStage.IN_TRANSIT,
            carrierExpectedDate = LocalDate(2026, 12, 29),
            userExpectedDateOverride = null,
            actualDeliveredDate = null,
            origin = GeoPlace("Delhi, IN"),
            currentLocation = GeoPlace("Nagpur, IN"),
            destination = GeoPlace("Bengaluru, IN"),
            events = emptyList(),
            now = now,
            timeZone = tz
        )
        assertTrue(result.routeProgress.isDistanceBased)
        assertEquals("Delhi", result.routeProgress.originLabel)
        assertEquals("Nagpur", result.routeProgress.currentLabel)
        assertEquals("Bengaluru", result.routeProgress.destinationLabel)
        assertTrue(result.routeProgress.fraction in 0.4f..0.65f)
        assertTrue((result.routeProgress.distanceRemainingKm ?: 0) > 800)
    }

    @Test
    fun `delivered parcel completes route flow to 100 percent`() {
        val result = estimator.estimate(
            stage = ShipmentStage.DELIVERED,
            carrierExpectedDate = LocalDate(2026, 12, 26),
            userExpectedDateOverride = null,
            actualDeliveredDate = LocalDate(2026, 12, 26),
            origin = GeoPlace("Mumbai, IN"),
            currentLocation = GeoPlace("Pune, IN"),
            destination = GeoPlace("Pune, IN"),
            events = emptyList(),
            now = now,
            timeZone = tz
        )
        assertEquals(1f, result.routeProgress.fraction)
        assertEquals(0, result.routeProgress.distanceRemainingKm)
    }

    @Test
    fun `updates route progress dynamically from ordered and expected dates`() {
        val earlier = estimator.estimate(
            stage = ShipmentStage.IN_TRANSIT,
            carrierExpectedDate = LocalDate(2026, 12, 30),
            userExpectedDateOverride = null,
            actualDeliveredDate = null,
            currentLocation = null,
            destination = null,
            events = emptyList(),
            now = now, // 2026-12-26
            timeZone = tz,
            orderedDate = LocalDate(2026, 12, 22) // 4/8 = 0.50
        )
        val pushedLater = estimator.estimate(
            stage = ShipmentStage.IN_TRANSIT,
            carrierExpectedDate = LocalDate(2027, 1, 3),
            userExpectedDateOverride = null,
            actualDeliveredDate = null,
            currentLocation = null,
            destination = null,
            events = emptyList(),
            now = now, // 2026-12-26
            timeZone = tz,
            orderedDate = LocalDate(2026, 12, 25) // 1/9 ≈ 0.11
        )
        assertTrue(pushedLater.routeProgress.fraction < earlier.routeProgress.fraction)
        assertEquals(0.50f, earlier.routeProgress.fraction, 0.02f)
    }
}
