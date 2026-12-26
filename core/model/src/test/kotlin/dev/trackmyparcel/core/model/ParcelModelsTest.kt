package dev.trackmyparcel.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ParcelModelsTest {
    @Test
    fun `every stage maps to one of the three sections`() {
        assertEquals(ParcelSection.IN_TRANSIT, ShipmentStage.AWAITING_UPDATE.section)
        assertEquals(ParcelSection.IN_TRANSIT, ShipmentStage.LABEL_CREATED.section)
        assertEquals(ParcelSection.IN_TRANSIT, ShipmentStage.IN_TRANSIT.section)
        assertEquals(ParcelSection.IN_TRANSIT, ShipmentStage.CUSTOMS_HOLD.section)
        assertEquals(ParcelSection.IN_TRANSIT, ShipmentStage.OUT_FOR_DELIVERY.section)
        assertEquals(ParcelSection.IN_TRANSIT, ShipmentStage.DELIVERY_ATTEMPT_FAILED.section)
        assertEquals(ParcelSection.IN_TRANSIT, ShipmentStage.EXCEPTION.section)

        assertEquals(ParcelSection.DELIVERED, ShipmentStage.DELIVERED.section)
        assertEquals(ParcelSection.CANCELLED, ShipmentStage.CANCELLED.section)
        assertEquals(ParcelSection.CANCELLED, ShipmentStage.RETURNED_TO_SENDER.section)

        assertTrue(ShipmentStage.DELIVERED.isTerminal)
        assertTrue(ShipmentStage.CANCELLED.isTerminal)
        assertTrue(ShipmentStage.RETURNED_TO_SENDER.isTerminal)
        assertTrue(!ShipmentStage.OUT_FOR_DELIVERY.isTerminal)
    }

    @Test
    fun `deterministic event id ignores whitespace and casing`() {
        val instant = kotlinx.datetime.Instant.fromEpochMilliseconds(1_735_000_000_000L)
        val a = TrackingEvent.deterministicId(ParcelId("p1"), instant, "Pune, MH", "Arrived at Hub")
        val b = TrackingEvent.deterministicId(ParcelId("p1"), instant, "  pune, mh ", "arrived at hub  ")
        val c = TrackingEvent.deterministicId(ParcelId("p1"), instant, "Mumbai, MH", "Arrived at Hub")
        assertEquals(a, b)
        assertNotEquals(a, c)
    }
}
