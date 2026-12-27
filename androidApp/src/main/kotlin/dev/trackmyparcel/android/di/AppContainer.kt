package dev.trackmyparcel.android.di

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import dev.trackmyparcel.android.logos.CourierLogoStore
import dev.trackmyparcel.android.notification.AndroidDeliveryNotifier
import dev.trackmyparcel.android.settings.SettingsStore
import dev.trackmyparcel.core.data.ParcelRepository
import dev.trackmyparcel.core.data.SqlDelightParcelRepository
import dev.trackmyparcel.core.data.SyncEngine
import dev.trackmyparcel.core.data.db.TrackMyParcelDb
import dev.trackmyparcel.core.eta.EtaEstimator
import dev.trackmyparcel.core.eta.GeoCatalog
import dev.trackmyparcel.core.eta.OfflineGeoCatalog
import dev.trackmyparcel.core.parser.DefaultTrackingLinkParser
import dev.trackmyparcel.core.parser.TrackingLinkParser
import dev.trackmyparcel.core.provider.BlueDartProvider
import dev.trackmyparcel.core.provider.DelhiveryProvider
import dev.trackmyparcel.core.provider.ManualOnlyProvider
import dev.trackmyparcel.core.provider.ProviderRegistry
import dev.trackmyparcel.core.provider.RedirectResolver
import dev.trackmyparcel.core.provider.ShiprocketProvider
import dev.trackmyparcel.core.provider.ShiprocketPublicPageProvider
import dev.trackmyparcel.core.provider.StructuredPageProvider
import dev.trackmyparcel.core.provider.UpsProvider
import dev.trackmyparcel.core.provider.UspsProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout

/**
 * Lightweight manual dependency container (zero Hilt/kapt overhead; easy to mirror in KMP shells).
 */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    val settingsStore: SettingsStore = SettingsStore(appContext)
    val linkParser: TrackingLinkParser = DefaultTrackingLinkParser()
    val geoCatalog: GeoCatalog = OfflineGeoCatalog()
    val etaEstimator: EtaEstimator = EtaEstimator(geoCatalog)
    val notifier: AndroidDeliveryNotifier = AndroidDeliveryNotifier(appContext)

    val httpClient: HttpClient = HttpClient(Android) {
        install(HttpTimeout) {
            requestTimeoutMillis = 15_000
            connectTimeoutMillis = 10_000
            socketTimeoutMillis = 15_000
        }
    }

    private val redirectHttpClient: HttpClient = HttpClient(Android) {
        followRedirects = false
        install(HttpTimeout) {
            requestTimeoutMillis = 6_000
            connectTimeoutMillis = 5_000
            socketTimeoutMillis = 6_000
        }
    }

    val redirectResolver: RedirectResolver = RedirectResolver(redirectHttpClient)

    val logoStore: CourierLogoStore = CourierLogoStore(appContext, httpClient)

    val providerRegistry: ProviderRegistry = ProviderRegistry(
        providers = listOf(
            ShiprocketProvider(
                httpClient = httpClient,
                tokenProvider = { settingsStore.getApiKey(ShiprocketProvider.PROVIDER_ID) }
            ),
            DelhiveryProvider(
                httpClient = httpClient,
                tokenProvider = { settingsStore.getApiKey(DelhiveryProvider.PROVIDER_ID) }
            ),
            UpsProvider(
                httpClient = httpClient,
                tokenProvider = { settingsStore.getApiKey(UpsProvider.PROVIDER_ID) }
            ),
            UspsProvider(
                httpClient = httpClient,
                tokenProvider = { settingsStore.getApiKey(UspsProvider.PROVIDER_ID) }
            ),
            BlueDartProvider(
                httpClient = httpClient,
                credentialsProvider = { settingsStore.getApiKey(BlueDartProvider.PROVIDER_ID) }
            ),
            ShiprocketPublicPageProvider(httpClient),
            StructuredPageProvider(httpClient),
            ManualOnlyProvider()
        ),
        closedEcosystemCouriers = linkParser.allCouriers()
            .filter { it.isClosedEcosystem }
            .map { dev.trackmyparcel.core.model.CourierId(it.id) }
            .toSet()
    )

    private val driver = AndroidSqliteDriver(
        schema = TrackMyParcelDb.Schema,
        context = appContext,
        name = "trackmyparcel.db",
        callback = object : AndroidSqliteDriver.Callback(TrackMyParcelDb.Schema) {
            override fun onConfigure(db: SupportSQLiteDatabase) {
                super.onConfigure(db)
                db.setForeignKeyConstraintsEnabled(true)
            }
        }
    )

    val database: TrackMyParcelDb = TrackMyParcelDb(driver)
    val repository: ParcelRepository = SqlDelightParcelRepository(
        db = database,
        etaEstimator = etaEstimator
    )
    val syncEngine: SyncEngine = SyncEngine(
        repository = repository,
        providerRegistry = providerRegistry
    )
}
