package dev.trackmyparcel.android.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.trackmyparcel.android.di.AppContainer
import dev.trackmyparcel.android.notification.NotificationDispatcher
import dev.trackmyparcel.android.settings.AppSettings
import dev.trackmyparcel.android.widget.ParcelWidgetProvider
import dev.trackmyparcel.android.worker.WorkScheduler
import dev.trackmyparcel.core.data.AddResult
import dev.trackmyparcel.core.data.NewParcelDraft
import dev.trackmyparcel.core.data.SyncTrigger
import dev.trackmyparcel.core.data.UserParcelUpdate
import dev.trackmyparcel.core.model.GeoPlace
import dev.trackmyparcel.core.model.Parcel
import dev.trackmyparcel.core.model.ParcelId
import dev.trackmyparcel.core.model.ParcelSection
import dev.trackmyparcel.core.model.ProviderCapability
import dev.trackmyparcel.core.model.ShipmentStage
import dev.trackmyparcel.core.parser.ParsedLink
import dev.trackmyparcel.core.provider.FetchRequest
import dev.trackmyparcel.core.provider.FetchResult
import dev.trackmyparcel.core.provider.ProviderSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate

/** Single owner for parcel search matching across title, company, tracking ID, courier, route, and notes. */
fun matchesParcelSearch(parcel: Parcel, rawQuery: String, courierDisplayName: String): Boolean {
    val q = rawQuery.trim().lowercase()
    if (q.isEmpty()) return true
    return parcel.title.lowercase().contains(q) ||
        parcel.storeName?.lowercase()?.contains(q) == true ||
        parcel.trackingNumber?.lowercase()?.contains(q) == true ||
        parcel.courierId.value.lowercase().contains(q) ||
        courierDisplayName.lowercase().contains(q) ||
        parcel.origin?.label?.lowercase()?.contains(q) == true ||
        parcel.currentLocation?.label?.lowercase()?.contains(q) == true ||
        parcel.destination?.label?.lowercase()?.contains(q) == true ||
        parcel.notes?.lowercase()?.contains(q) == true
}

sealed interface PreviewFetchState {
    data object Idle : PreviewFetchState
    data object Fetching : PreviewFetchState
    data class Success(
        val parsed: ParsedLink,
        val capability: ProviderCapability,
        val snapshot: ProviderSnapshot
    ) : PreviewFetchState
    data class NeedsManualOrBrowser(
        val parsed: ParsedLink,
        val reason: String,
        val browserUrl: String?
    ) : PreviewFetchState
}

data class HomeUiState(
    val selectedSection: ParcelSection = ParcelSection.IN_TRANSIT,
    val searchQuery: String = "",
    val allParcels: List<Parcel> = emptyList(),
    val inTransitCount: Int = 0,
    val deliveredCount: Int = 0,
    val cancelledCount: Int = 0,
    val isRefreshing: Boolean = false
)

class MainViewModel(private val container: AppContainer) : ViewModel() {
    private val selectedSection = MutableStateFlow(ParcelSection.IN_TRANSIT)
    private val searchQuery = MutableStateFlow("")
    private val isRefreshing = MutableStateFlow(false)
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    private val _pendingUndoParcel = MutableStateFlow<Parcel?>(null)
    val pendingUndoParcel: StateFlow<Parcel?> = _pendingUndoParcel.asStateFlow()

    val settings: StateFlow<AppSettings> = container.settingsStore.settings

    val homeState: StateFlow<HomeUiState> = combine(
        container.repository.observeAll(),
        selectedSection,
        searchQuery,
        isRefreshing
    ) { all, section, query, refreshing ->
        HomeUiState(
            selectedSection = section,
            searchQuery = query,
            allParcels = all,
            inTransitCount = all.count { it.section == ParcelSection.IN_TRANSIT },
            deliveredCount = all.count { it.section == ParcelSection.DELIVERED },
            cancelledCount = all.count { it.section == ParcelSection.CANCELLED },
            isRefreshing = refreshing
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    init {
        refreshOnAppOpen()
    }

    fun selectSection(section: ParcelSection) {
        selectedSection.value = section
    }

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun consumeMessage() {
        _message.value = null
    }

    fun parseInput(raw: String): ParsedLink = container.linkParser.parse(raw)

    suspend fun resolveTrackingInput(raw: String): ParsedLink {
        val initial = container.linkParser.parse(raw)
        val url = initial.canonicalUrl
        val isGeneric = initial.courierId == dev.trackmyparcel.core.model.CourierId.GENERIC
        if (!container.redirectResolver.shouldResolve(url, isGeneric)) return initial
        val resolvedUrl = container.redirectResolver.resolve(url!!)
        if (resolvedUrl == url) return initial
        val resolved = container.linkParser.parse(resolvedUrl)
        return resolved.copy(
            extractedExpectedDate = resolved.extractedExpectedDate ?: initial.extractedExpectedDate,
            extractedOrderedDate = resolved.extractedOrderedDate ?: initial.extractedOrderedDate,
            extractedStage = resolved.extractedStage ?: initial.extractedStage,
            extractedStoreName = resolved.extractedStoreName ?: initial.extractedStoreName
        )
    }

    fun searchCities(query: String): List<GeoPlace> = container.geoCatalog.search(query)

    fun courierDisplayName(courierId: dev.trackmyparcel.core.model.CourierId): String =
        container.linkParser.courierDisplayName(courierId)

    fun allCourierRules(): List<dev.trackmyparcel.core.parser.CourierRule> =
        container.linkParser.allCouriers()

    fun isClosedEcosystem(courierId: dev.trackmyparcel.core.model.CourierId): Boolean =
        container.linkParser.isClosedEcosystem(courierId)

    fun refreshOnAppOpen() {
        viewModelScope.launch {
            isRefreshing.value = true
            runCatching {
                container.syncEngine.refreshActiveParcels(SyncTrigger.APP_OPEN)
                ParcelWidgetProvider.refreshAll(container.appContext)
                notifyTodayIfNeeded()
            }
            isRefreshing.value = false
        }
    }

    fun refreshAllManual() {
        viewModelScope.launch {
            isRefreshing.value = true
            val report = runCatching {
                container.syncEngine.refreshActiveParcels(SyncTrigger.USER_PULL)
            }.getOrNull()
            ParcelWidgetProvider.refreshAll(container.appContext)
            notifyTodayIfNeeded()
            isRefreshing.value = false
            if (report != null) {
                _message.value = when {
                    report.attempted == 0 -> "No auto-trackable active parcels"
                    report.updated > 0 -> "Updated ${report.updated} of ${report.attempted} parcel(s)"
                    else -> "Could not refresh — showing saved data"
                }
            }
        }
    }

    fun refreshParcel(id: ParcelId) {
        viewModelScope.launch {
            isRefreshing.value = true
            runCatching {
                container.syncEngine.refreshParcel(id, SyncTrigger.USER_PULL)
                ParcelWidgetProvider.refreshAll(container.appContext)
                notifyTodayIfNeeded()
            }
            isRefreshing.value = false
        }
    }

    suspend fun previewFetch(raw: String): PreviewFetchState {
        val parsed = resolveTrackingInput(raw)
        val browserUrl = (parsed.canonicalUrl ?: parsed.suggestedTrackingUrl)
            ?.takeIf { it.startsWith("https://", ignoreCase = true) }

        if (parsed.isClosedEcosystem) {
            return PreviewFetchState.NeedsManualOrBrowser(
                parsed = parsed,
                reason = "${parsed.courierDisplayName} tracks deliveries behind sign-in / private API.",
                browserUrl = browserUrl
            )
        }

        val request = FetchRequest(
            parcelId = ParcelId("preview"),
            courierId = parsed.courierId,
            canonicalUrl = parsed.canonicalUrl,
            trackingNumber = parsed.trackingNumber
        )
        val provider = container.providerRegistry.resolve(request)
        if (provider.capability == ProviderCapability.MANUAL_ONLY) {
            return PreviewFetchState.NeedsManualOrBrowser(
                parsed = parsed,
                reason = "No automatic API available for this link yet.",
                browserUrl = browserUrl
            )
        }

        return when (val result = runCatching { provider.fetch(request) }.getOrNull()) {
            is FetchResult.Updated -> PreviewFetchState.Success(parsed, provider.capability, result.snapshot)
            is FetchResult.Failed -> PreviewFetchState.NeedsManualOrBrowser(
                parsed = parsed,
                reason = Formatters.describeSyncError(result.error),
                browserUrl = browserUrl
            )
            FetchResult.NotModified, null -> PreviewFetchState.NeedsManualOrBrowser(
                parsed = parsed,
                reason = "Couldn't fetch live details right now.",
                browserUrl = browserUrl
            )
        }
    }

    fun parseBrowserPageText(pageUrl: String, visibleText: String, fallbackUrl: String): ParsedLink {
        val combined = "$pageUrl\n$visibleText"
        val fromPage = container.linkParser.parse(combined)
        val fromFallback = container.linkParser.parse(fallbackUrl)
        return fromPage.copy(
            courierId = if (fromPage.courierId != dev.trackmyparcel.core.model.CourierId.GENERIC) fromPage.courierId else fromFallback.courierId,
            courierDisplayName = if (fromPage.courierId != dev.trackmyparcel.core.model.CourierId.GENERIC) fromPage.courierDisplayName else fromFallback.courierDisplayName,
            canonicalUrl = fromFallback.canonicalUrl ?: fromPage.canonicalUrl,
            trackingNumber = fromPage.trackingNumber ?: fromFallback.trackingNumber,
            isClosedEcosystem = fromPage.isClosedEcosystem || fromFallback.isClosedEcosystem,
            extractedStoreName = fromPage.extractedStoreName ?: fromFallback.extractedStoreName
        )
    }

    fun applyBrowserExtractToParcel(id: ParcelId, parsed: ParsedLink) {
        viewModelScope.launch {
            val existing = container.repository.getById(id) ?: return@launch
            val hasUpdates = parsed.extractedExpectedDate != null ||
                parsed.extractedOrderedDate != null ||
                parsed.extractedStage != null
            if (!hasUpdates) {
                _message.value = "Couldn't find a delivery date or status on that page — open the order details page and try again"
                return@launch
            }
            if (parsed.extractedExpectedDate != null || parsed.extractedOrderedDate != null) {
                container.repository.updateUserFields(
                    id = id,
                    update = UserParcelUpdate(
                        title = existing.title,
                        storeName = existing.storeName ?: parsed.extractedStoreName,
                        destination = existing.destination,
                        orderedDate = parsed.extractedOrderedDate ?: existing.orderedDate,
                        userExpectedDateOverride = parsed.extractedExpectedDate ?: existing.userExpectedDateOverride,
                        notes = existing.notes
                    )
                )
            }
            parsed.extractedStage?.let { stage ->
                container.repository.markStageManually(id, stage)
            }
            ParcelWidgetProvider.refreshAll(container.appContext)
            val summary = listOfNotNull(
                parsed.extractedStage?.displayLabel,
                parsed.extractedExpectedDate?.let { "Expected ${Formatters.formatDateAbsolute(it)}" },
                parsed.extractedOrderedDate?.let { "Ordered ${Formatters.formatDateAbsolute(it)}" }
            ).joinToString(" · ")
            _message.value = "Updated from browser: $summary"
        }
    }

    fun addParcel(
        rawInput: String,
        titleOverride: String,
        destinationText: String,
        expectedDateText: String,
        notes: String,
        orderedDateText: String = "",
        overrideCourierId: dev.trackmyparcel.core.model.CourierId? = null,
        overrideStoreName: String? = null,
        prefetchedParsed: ParsedLink? = null,
        prefetchedCapability: ProviderCapability? = null,
        prefetchedSnapshot: ProviderSnapshot? = null,
        browserExtractedStage: ShipmentStage? = null,
        onAdded: (ParcelId, Boolean) -> Unit
    ) {
        viewModelScope.launch {
            val parsed = prefetchedParsed ?: resolveTrackingInput(rawInput)
            val effectiveCourierId = overrideCourierId ?: parsed.courierId
            val trackingUrl = parsed.canonicalUrl ?: parsed.suggestedTrackingUrl ?: rawInput.trim()
            val destination = destinationText.trim().takeIf { it.isNotEmpty() }?.let { text ->
                container.geoCatalog.resolve(GeoPlace(label = text))
            } ?: prefetchedSnapshot?.destination
            val expectedDate = expectedDateText.trim().takeIf { it.isNotEmpty() }?.let {
                runCatching { LocalDate.parse(it) }.getOrNull()
            } ?: parsed.extractedExpectedDate
            val orderedDate = orderedDateText.trim().takeIf { it.isNotEmpty() }?.let {
                runCatching { LocalDate.parse(it) }.getOrNull()
            } ?: parsed.extractedOrderedDate
            val resolvedProvider = container.providerRegistry.resolve(
                FetchRequest(
                    parcelId = ParcelId("probe"),
                    courierId = effectiveCourierId,
                    canonicalUrl = parsed.canonicalUrl,
                    trackingNumber = parsed.trackingNumber
                )
            )
            val effectiveCapability = if (overrideCourierId == dev.trackmyparcel.core.model.CourierId.GENERIC) {
                ProviderCapability.MANUAL_ONLY
            } else {
                prefetchedCapability
                    ?: if (parsed.isClosedEcosystem) ProviderCapability.MANUAL_ONLY else resolvedProvider.capability
            }
            val defaultTitle = prefetchedSnapshot?.storeName
                ?: overrideStoreName
                ?: prefetchedSnapshot?.suggestedTitle
                ?: parsed.suggestedTitle
                ?: "Parcel"
            val draft = NewParcelDraft(
                title = titleOverride.trim().ifEmpty { defaultTitle },
                trackingUrl = trackingUrl,
                canonicalUrl = parsed.canonicalUrl,
                courierId = effectiveCourierId,
                trackingNumber = parsed.trackingNumber,
                capability = effectiveCapability,
                destination = destination,
                userExpectedDateOverride = expectedDate,
                notes = notes.trim().ifEmpty { null },
                storeName = overrideStoreName ?: prefetchedSnapshot?.storeName ?: parsed.extractedStoreName,
                initialStage = browserExtractedStage ?: parsed.extractedStage ?: ShipmentStage.AWAITING_UPDATE
            )
            when (val result = container.repository.addOrGetExisting(draft)) {
                is AddResult.Created -> {
                    if (prefetchedSnapshot != null) {
                        val safeSnapshot = if (orderedDate != null && prefetchedSnapshot.orderedDate == null) {
                            prefetchedSnapshot.copy(orderedDate = orderedDate)
                        } else {
                            prefetchedSnapshot
                        }
                        container.repository.applySyncResult(
                            id = result.parcelId,
                            capability = effectiveCapability,
                            result = FetchResult.Updated(safeSnapshot),
                            now = Clock.System.now()
                        )
                        notifyTodayIfNeeded()
                    } else {
                        if (orderedDate != null) {
                            container.repository.updateUserFields(
                                id = result.parcelId,
                                update = UserParcelUpdate(
                                    title = draft.title,
                                    storeName = draft.storeName,
                                    destination = draft.destination,
                                    orderedDate = orderedDate,
                                    userExpectedDateOverride = draft.userExpectedDateOverride,
                                    notes = draft.notes
                                )
                            )
                        }
                        if (!parsed.isClosedEcosystem && effectiveCapability != ProviderCapability.MANUAL_ONLY) {
                            container.syncEngine.refreshParcel(result.parcelId, SyncTrigger.USER_ADD)
                            notifyTodayIfNeeded()
                        }
                    }
                    ParcelWidgetProvider.refreshAll(container.appContext)
                    onAdded(result.parcelId, true)
                }
                is AddResult.Existing -> {
                    _message.value = "This tracking link is already in your list"
                    onAdded(result.parcelId, false)
                }
            }
        }
    }

    fun updateParcel(
        id: ParcelId,
        title: String,
        storeName: String,
        trackingUrlInput: String,
        trackingNumberInput: String,
        courierId: dev.trackmyparcel.core.model.CourierId,
        stage: ShipmentStage,
        destinationText: String,
        orderedDateText: String,
        expectedDateText: String,
        notes: String
    ) {
        viewModelScope.launch {
            val destination = destinationText.trim().takeIf { it.isNotEmpty() }?.let {
                container.geoCatalog.resolve(GeoPlace(label = it))
            }
            val orderedDate = orderedDateText.trim().takeIf { it.isNotEmpty() }?.let {
                runCatching { LocalDate.parse(it) }.getOrNull()
            }
            val expectedDate = expectedDateText.trim().takeIf { it.isNotEmpty() }?.let {
                runCatching { LocalDate.parse(it) }.getOrNull()
            }
            val parsedUrl = trackingUrlInput.trim().takeIf { it.isNotEmpty() }?.let { container.linkParser.parse(it) }
            val cleanUrl = parsedUrl?.canonicalUrl ?: trackingUrlInput.trim().ifEmpty { null }
            val canonical = parsedUrl?.canonicalUrl ?: cleanUrl?.takeIf { it.startsWith("https://", ignoreCase = true) }
            container.repository.updateUserFields(
                id,
                UserParcelUpdate(
                    title = title,
                    storeName = storeName,
                    trackingUrl = cleanUrl,
                    canonicalUrl = canonical,
                    courierId = courierId,
                    trackingNumber = trackingNumberInput.trim(),
                    stage = stage,
                    destination = destination,
                    orderedDate = orderedDate,
                    userExpectedDateOverride = expectedDate,
                    notes = notes.trim().ifEmpty { null }
                )
            )
            if (stage == ShipmentStage.DELIVERED) {
                container.repository.markStageNotified(id, ShipmentStage.DELIVERED)
            }
            ParcelWidgetProvider.refreshAll(container.appContext)
            _message.value = "Parcel updated"
        }
    }

    fun markStage(id: ParcelId, stage: ShipmentStage) {
        viewModelScope.launch {
            container.repository.markStageManually(id, stage)
            if (stage == ShipmentStage.DELIVERED) {
                container.repository.markStageNotified(id, ShipmentStage.DELIVERED)
            }
            ParcelWidgetProvider.refreshAll(container.appContext)
            _message.value = "Marked as ${stage.displayLabel}"
        }
    }

    fun deleteParcel(id: ParcelId) {
        viewModelScope.launch {
            val snapshot = container.repository.getById(id)
            container.repository.delete(id)
            ParcelWidgetProvider.refreshAll(container.appContext)
            if (snapshot != null) {
                _pendingUndoParcel.value = snapshot
            } else {
                _message.value = "Parcel removed"
            }
        }
    }

    fun undoDelete() {
        val snapshot = _pendingUndoParcel.value ?: return
        _pendingUndoParcel.value = null
        viewModelScope.launch {
            container.repository.restore(snapshot)
            ParcelWidgetProvider.refreshAll(container.appContext)
            _message.value = "Restored ${snapshot.title}"
        }
    }

    fun consumePendingUndo() {
        _pendingUndoParcel.value = null
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        container.settingsStore.update(transform)
        WorkScheduler.applySettings(container.appContext, container.settingsStore.settings.value)
    }

    fun getApiKey(providerId: String): String = container.settingsStore.getApiKey(providerId).orEmpty()

    fun setApiKey(providerId: String, key: String) {
        container.settingsStore.setApiKey(providerId, key)
        _message.value = "API key saved securely"
    }

    fun exportBackup(onReady: (String) -> Unit) {
        viewModelScope.launch {
            val json = container.repository.exportJson()
            onReady(json)
        }
    }

    fun importBackup(rawJson: String) {
        viewModelScope.launch {
            runCatching { container.repository.importJson(rawJson) }
                .onSuccess { summary ->
                    ParcelWidgetProvider.refreshAll(container.appContext)
                    _message.value = "Imported ${summary.imported} parcel(s), skipped ${summary.skippedDuplicates} duplicate(s)"
                }
                .onFailure {
                    _message.value = "Backup import failed: ${it.message}"
                }
        }
    }

    fun clearDelivered() {
        viewModelScope.launch {
            container.repository.clearDelivered()
            ParcelWidgetProvider.refreshAll(container.appContext)
            _message.value = "Cleared delivered parcels"
        }
    }

    fun updateTrackingAndRetry(id: ParcelId, rawInput: String) {
        viewModelScope.launch {
            isRefreshing.value = true
            val parsed = resolveTrackingInput(rawInput)
            val trackingUrl = parsed.canonicalUrl ?: parsed.suggestedTrackingUrl ?: rawInput.trim()
            container.repository.updateTrackingIdentity(
                id = id,
                trackingUrl = trackingUrl,
                canonicalUrl = parsed.canonicalUrl,
                courierId = parsed.courierId,
                trackingNumber = parsed.trackingNumber
            )
            if (parsed.isClosedEcosystem) {
                ParcelWidgetProvider.refreshAll(container.appContext)
                isRefreshing.value = false
                _message.value = "${parsed.courierDisplayName} tracks orders in their own app — update status below"
                return@launch
            }
            val result = runCatching {
                container.syncEngine.refreshParcel(id, SyncTrigger.USER_PULL)
            }.getOrNull()
            ParcelWidgetProvider.refreshAll(container.appContext)
            notifyTodayIfNeeded()
            isRefreshing.value = false
            _message.value = if (result is dev.trackmyparcel.core.provider.FetchResult.Updated) {
                "Tracking updated!"
            } else {
                "Still couldn't auto-fetch — try opening courier page"
            }
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            container.repository.clearAll()
            ParcelWidgetProvider.refreshAll(container.appContext)
            _message.value = "All parcels deleted"
        }
    }

    fun checkTodayNotifications() {
        viewModelScope.launch { notifyTodayIfNeeded() }
    }

    private suspend fun notifyTodayIfNeeded() {
        NotificationDispatcher.dispatch(container)
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = MainViewModel(container) as T
    }
}
