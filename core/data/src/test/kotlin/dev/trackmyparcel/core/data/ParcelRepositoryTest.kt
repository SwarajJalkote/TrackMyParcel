package dev.trackmyparcel.core.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.trackmyparcel.core.data.db.TrackMyParcelDb
import dev.trackmyparcel.core.model.CourierId
import dev.trackmyparcel.core.model.GeoPlace
import dev.trackmyparcel.core.model.ParcelSection
import dev.trackmyparcel.core.model.ProviderCapability
import dev.trackmyparcel.core.model.ShipmentStage
import dev.trackmyparcel.core.provider.FetchResult
import dev.trackmyparcel.core.provider.ProviderSnapshot
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ParcelRepositoryTest {
    private lateinit var repository: SqlDelightParcelRepository
    private val fixedClock = object : Clock {
        override fun now(): Instant = Instant.parse("2026-12-26T08:00:00Z")
    }

    @Before
    fun setup() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        TrackMyParcelDb.Schema.create(driver)
        val db = TrackMyParcelDb(driver)
        repository = SqlDelightParcelRepository(
            db = db,
            clock = fixedClock,
            timeZoneProvider = { TimeZone.UTC }
        )
    }

    @Test
    fun `deduplicates parcels by canonical url`() = runTest {
        val draft = NewParcelDraft(
            title = "Keyboard",
            trackingUrl = "https://delhivery.com/track/package/123456789012",
            canonicalUrl = "https://delhivery.com/track/package/123456789012",
            courierId = CourierId("delhivery"),
            trackingNumber = "123456789012",
            capability = ProviderCapability.STRUCTURED_PAGE,
            destination = GeoPlace("Pune, IN")
        )
        val first = repository.addOrGetExisting(draft)
        val second = repository.addOrGetExisting(draft.copy(title = "Duplicate"))
        assertTrue(first is AddResult.Created)
        assertTrue(second is AddResult.Existing)
        assertEquals((first as AddResult.Created).parcelId, (second as AddResult.Existing).parcelId)
    }

    @Test
    fun `tracks delivering today notification deduplication`() = runTest {
        val add = repository.addOrGetExisting(
            NewParcelDraft(
                title = "Headphones",
                trackingUrl = "https://example.com/track/1",
                canonicalUrl = "https://example.com/track/1",
                courierId = CourierId.GENERIC,
                trackingNumber = "1",
                capability = ProviderCapability.STRUCTURED_PAGE
            )
        ) as AddResult.Created
        repository.applySyncResult(
            id = add.parcelId,
            capability = ProviderCapability.STRUCTURED_PAGE,
            result = FetchResult.Updated(
                ProviderSnapshot(
                    stage = ShipmentStage.OUT_FOR_DELIVERY,
                    carrierExpectedDate = LocalDate(2026, 12, 26)
                )
            ),
            now = fixedClock.now()
        )
        val today = LocalDate(2026, 12, 26)
        assertEquals(1, repository.getDeliveringTodayCandidates(today).size)
        repository.markTodayNotified(listOf(add.parcelId), today)
        assertEquals(0, repository.getDeliveringTodayCandidates(today).size)
    }

    @Test
    fun `backup export and import skips duplicates and keeps sections`() = runTest {
        val add = repository.addOrGetExisting(
            NewParcelDraft(
                title = "Mouse",
                trackingUrl = "https://example.com/track/2",
                canonicalUrl = "https://example.com/track/2",
                courierId = CourierId.GENERIC,
                trackingNumber = "2",
                capability = ProviderCapability.MANUAL_ONLY
            )
        ) as AddResult.Created
        repository.markStageManually(add.parcelId, ShipmentStage.DELIVERED, LocalDate(2026, 12, 25))
        val exported = repository.exportJson()

        val dupImport = repository.importJson(exported)
        assertEquals(0, dupImport.imported)
        assertEquals(1, dupImport.skippedDuplicates)

        repository.clearAll()
        val freshImport = repository.importJson(exported)
        assertEquals(1, freshImport.imported)
        assertEquals(1, repository.getAllSnapshot().count { it.section == ParcelSection.DELIVERED })
    }

    @Test
    fun `auto upgrades placeholder title from suggestedTitle without overwriting custom name`() = runTest {
        val placeholder = repository.addOrGetExisting(
            NewParcelDraft(
                title = "Delhivery • 416994",
                trackingUrl = "https://shiprocket.co/tracking/1091414416994",
                canonicalUrl = "https://shiprocket.co/tracking/1091414416994",
                courierId = CourierId("delhivery"),
                trackingNumber = "1091414416994",
                capability = ProviderCapability.STRUCTURED_PAGE
            )
        ) as AddResult.Created
        val custom = repository.addOrGetExisting(
            NewParcelDraft(
                title = "Morning Coffee Beans",
                trackingUrl = "https://shiprocket.co/tracking/2222222222222",
                canonicalUrl = "https://shiprocket.co/tracking/2222222222222",
                courierId = CourierId("shiprocket"),
                trackingNumber = "2222222222222",
                capability = ProviderCapability.STRUCTURED_PAGE
            )
        ) as AddResult.Created

        repository.applySyncResult(
            id = placeholder.parcelId,
            capability = ProviderCapability.STRUCTURED_PAGE,
            result = FetchResult.Updated(
                ProviderSnapshot(stage = ShipmentStage.IN_TRANSIT, suggestedTitle = "Corridor Seven Coffee Roasters")
            ),
            now = fixedClock.now()
        )
        repository.applySyncResult(
            id = custom.parcelId,
            capability = ProviderCapability.STRUCTURED_PAGE,
            result = FetchResult.Updated(
                ProviderSnapshot(stage = ShipmentStage.IN_TRANSIT, suggestedTitle = "Corridor Seven Coffee Roasters")
            ),
            now = fixedClock.now()
        )

        assertEquals("Corridor Seven Coffee Roasters", repository.getById(placeholder.parcelId)?.title)
        assertEquals("Morning Coffee Beans", repository.getById(custom.parcelId)?.title)
    }

    @Test
    fun `promotes discovered tracking url only when user added bare id`() = runTest {
        val bareId = repository.addOrGetExisting(
            NewParcelDraft(
                title = "Coffee",
                trackingUrl = "https://www.delhivery.com/track/package/1091414416994",
                canonicalUrl = null,
                courierId = CourierId("delhivery"),
                trackingNumber = "1091414416994",
                capability = ProviderCapability.STRUCTURED_PAGE
            )
        ) as AddResult.Created
        val fromLink = repository.addOrGetExisting(
            NewParcelDraft(
                title = "Keyboard",
                trackingUrl = "https://example.com/track/999",
                canonicalUrl = "https://example.com/track/999",
                courierId = CourierId("shiprocket"),
                trackingNumber = "999",
                capability = ProviderCapability.STRUCTURED_PAGE
            )
        ) as AddResult.Created

        repository.applySyncResult(
            id = bareId.parcelId,
            capability = ProviderCapability.STRUCTURED_PAGE,
            result = FetchResult.Updated(
                ProviderSnapshot(
                    stage = ShipmentStage.IN_TRANSIT,
                    trackingUrl = "https://shiprocket.co/tracking/1091414416994"
                )
            ),
            now = fixedClock.now()
        )
        repository.applySyncResult(
            id = fromLink.parcelId,
            capability = ProviderCapability.STRUCTURED_PAGE,
            result = FetchResult.Updated(
                ProviderSnapshot(
                    stage = ShipmentStage.IN_TRANSIT,
                    trackingUrl = "https://shiprocket.co/tracking/999"
                )
            ),
            now = fixedClock.now()
        )

        val healed = repository.getById(bareId.parcelId)!!
        assertEquals("https://shiprocket.co/tracking/1091414416994", healed.trackingUrl)
        assertEquals("https://shiprocket.co/tracking/1091414416994", healed.canonicalUrl)
        assertEquals("1091414416994", healed.trackingNumber)

        val preserved = repository.getById(fromLink.parcelId)!!
        assertEquals("https://example.com/track/999", preserved.trackingUrl)
        assertEquals("https://example.com/track/999", preserved.canonicalUrl)
    }
}
