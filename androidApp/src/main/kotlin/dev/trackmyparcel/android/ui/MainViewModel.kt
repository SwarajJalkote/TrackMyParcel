package dev.trackmyparcel.android.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.trackmyparcel.android.di.AppContainer
import dev.trackmyparcel.android.settings.AppSettings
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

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
            extractedStage = resolved.extractedStage ?: initial.extractedStage
        )
    }

    fun searchCities(query: String): List<GeoPlace> = container.geoCatalog.search(query)

    fun courierDisplayName(courierId: dev.trackmyparcel.core.model.CourierId): String =
        container.linkParser.courierDisplayName(courierId)

    fun isClosedEcosystem(courierId: dev.trackmyparcel.core.model.CourierId): Boolean =
        container.linkParser.isClosedEcosystem(courierId)

    fun refreshOnAppOpen() {
        viewModelScope.launch {
            isRefreshing.value = true
            runCatching {
                container.syncEngine.refreshActiveParcels(SyncTrigger.APP_OPEN)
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
                notifyTodayIfNeeded()
            }
            isRefreshing.value = false
        }
    }

    fun addParcel(
        rawInput: String,
        titleOverride: String,
        destinationText: String,
        expectedDateText: String,
        notes: String,
        onAdded: (ParcelId, Boolean) -> Unit
    ) {
        viewModelScope.launch {
            val parsed = resolveTrackingInput(rawInput)
            val trackingUrl = parsed.canonicalUrl ?: parsed.suggestedTrackingUrl ?: rawInput.trim()
            val destination = destinationText.trim().takeIf { it.isNotEmpty() }?.let { text ->
                container.geoCatalog.resolve(GeoPlace(label = text))
            }
            val expectedDate = expectedDateText.trim().takeIf { it.isNotEmpty() }?.let {
                runCatching { LocalDate.parse(it) }.getOrNull()
            } ?: parsed.extractedExpectedDate
            val resolvedProvider = container.providerRegistry.resolve(
                FetchRequest(
                    parcelId = ParcelId("probe"),
                    courierId = parsed.courierId,
                    canonicalUrl = parsed.canonicalUrl,
                    trackingNumber = parsed.trackingNumber
                )
            )
            val draft = NewParcelDraft(
                title = titleOverride.trim().ifEmpty { parsed.suggestedTitle ?: "Parcel" },
                trackingUrl = trackingUrl,
                canonicalUrl = parsed.canonicalUrl,
                courierId = parsed.courierId,
                trackingNumber = parsed.trackingNumber,
                capability = if (parsed.isClosedEcosystem) ProviderCapability.MANUAL_ONLY else resolvedProvider.capability,
                destination = destination,
                userExpectedDateOverride = expectedDate,
                notes = notes.trim().ifEmpty { null },
                storeName = parsed.extractedStoreName,
                initialStage = parsed.extractedStage ?: ShipmentStage.AWAITING_UPDATE
            )
            when (val result = container.repository.addOrGetExisting(draft)) {
                is AddResult.Created -> {
                    if (!parsed.isClosedEcosystem && resolvedProvider.capability != ProviderCapability.MANUAL_ONLY) {
                        container.syncEngine.refreshParcel(result.parcelId, SyncTrigger.USER_ADD)
                        notifyTodayIfNeeded()
                    }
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
            container.repository.updateUserFields(
                id,
                UserParcelUpdate(
                    title = title,
                    storeName = storeName,
                    destination = destination,
                    orderedDate = orderedDate,
                    userExpectedDateOverride = expectedDate,
                    notes = notes.trim().ifEmpty { null }
                )
            )
            _message.value = "Parcel updated"
        }
    }

    fun markStage(id: ParcelId, stage: ShipmentStage) {
        viewModelScope.launch {
            container.repository.markStageManually(id, stage)
            _message.value = "Marked as ${stage.displayLabel}"
        }
    }

    fun deleteParcel(id: ParcelId) {
        viewModelScope.launch {
            val snapshot = container.repository.getById(id)
            container.repository.delete(id)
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
                isRefreshing.value = false
                _message.value = "${parsed.courierDisplayName} tracks orders in their own app — update status below"
                return@launch
            }
            val result = runCatching {
                container.syncEngine.refreshParcel(id, SyncTrigger.USER_PULL)
            }.getOrNull()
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
            _message.value = "All parcels deleted"
        }
    }

    fun checkTodayNotifications() {
        viewModelScope.launch { notifyTodayIfNeeded() }
    }

    private suspend fun notifyTodayIfNeeded() {
        if (!container.settingsStore.settings.value.notifyDeliveringToday) return
        val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
        val candidates = container.repository.getDeliveringTodayCandidates(today)
        if (candidates.isNotEmpty() && container.notifier.notifyDeliveringToday(candidates)) {
            container.repository.markTodayNotified(candidates.map { it.id }, today)
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = MainViewModel(container) as T
    }
}
