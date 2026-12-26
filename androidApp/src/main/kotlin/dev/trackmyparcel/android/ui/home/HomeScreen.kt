package dev.trackmyparcel.android.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.trackmyparcel.android.ui.Formatters
import dev.trackmyparcel.android.ui.HomeUiState
import dev.trackmyparcel.android.ui.components.ParcelRouteFlowBar
import dev.trackmyparcel.android.ui.theme.StatusColors
import dev.trackmyparcel.core.model.Parcel
import dev.trackmyparcel.core.model.ParcelId
import dev.trackmyparcel.core.model.ParcelSection
import dev.trackmyparcel.core.model.ProviderCapability
import dev.trackmyparcel.core.model.ShipmentStage
import dev.trackmyparcel.core.model.TimingStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    snackbarHostState: SnackbarHostState,
    courierName: (dev.trackmyparcel.core.model.CourierId) -> String,
    onSelectSection: (ParcelSection) -> Unit,
    onSearchChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onAddClick: () -> Unit,
    onParcelClick: (ParcelId) -> Unit,
    onSettingsClick: () -> Unit
) {
    var searchOpen by remember { mutableStateOf(false) }
    val pagerState = rememberPagerState(
        initialPage = state.selectedSection.ordinal,
        pageCount = { ParcelSection.entries.size }
    )
    val scope = rememberCoroutineScope()

    LaunchedEffect(pagerState.currentPage) {
        val target = ParcelSection.entries[pagerState.currentPage]
        if (target != state.selectedSection) {
            onSelectSection(target)
        }
    }
    LaunchedEffect(state.selectedSection) {
        if (pagerState.currentPage != state.selectedSection.ordinal) {
            pagerState.animateScrollToPage(state.selectedSection.ordinal)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column {
                TopAppBar(
                    title = { Text("TrackMyParcel", fontWeight = FontWeight.SemiBold) },
                    actions = {
                        IconButton(onClick = {
                            searchOpen = !searchOpen
                            if (!searchOpen) onSearchChange("")
                        }) {
                            Icon(
                                imageVector = if (searchOpen) Icons.Rounded.Close else Icons.Rounded.Search,
                                contentDescription = if (searchOpen) "Close search" else "Search parcels"
                            )
                        }
                        IconButton(onClick = onRefresh) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh parcels")
                        }
                        IconButton(onClick = onSettingsClick) {
                            Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                        }
                    }
                )
                AnimatedVisibility(
                    visible = searchOpen,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = onSearchChange,
                        placeholder = { Text("Search title, tracking ID, courier, city") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
                TabRow(selectedTabIndex = pagerState.currentPage) {
                    ParcelSection.entries.forEach { section ->
                        val count = when (section) {
                            ParcelSection.IN_TRANSIT -> state.inTransitCount
                            ParcelSection.DELIVERED -> state.deliveredCount
                            ParcelSection.CANCELLED -> state.cancelledCount
                        }
                        Tab(
                            selected = pagerState.currentPage == section.ordinal,
                            onClick = {
                                scope.launch { pagerState.animateScrollToPage(section.ordinal) }
                            },
                            text = {
                                Text(
                                    text = "${section.displayName} ($count)",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
                AnimatedVisibility(visible = state.isRefreshing) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddClick) {
                Icon(Icons.Rounded.Add, contentDescription = "Add parcel")
            }
        }
    ) { padding ->
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) { pageIndex ->
            val pageSection = ParcelSection.entries[pageIndex]
            val q = state.searchQuery.trim().lowercase()
            val pageParcels = state.allParcels
                .filter { it.section == pageSection }
                .filter { p ->
                    q.isEmpty() ||
                        p.title.lowercase().contains(q) ||
                        p.trackingNumber?.lowercase()?.contains(q) == true ||
                        p.courierId.value.lowercase().contains(q) ||
                        p.destination?.label?.lowercase()?.contains(q) == true
                }
                .sortedWith(
                    compareBy<Parcel> { it.effectiveExpectedDate ?: kotlinx.datetime.LocalDate(9999, 12, 31) }
                        .thenByDescending { it.updatedAt }
                )

            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize()
            ) {
                if (pageParcels.isEmpty()) {
                    EmptySectionState(section = pageSection, hasQuery = state.searchQuery.isNotBlank())
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(pageParcels, key = { it.id.value }) { parcel ->
                            ParcelCard(
                                parcel = parcel,
                                courierLabel = courierName(parcel.courierId),
                                onClick = { onParcelClick(parcel.id) },
                                modifier = Modifier.animateItem()
                            )
                        }
                        item { Spacer(Modifier.height(72.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ParcelCard(
    parcel: Parcel,
    courierLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val badgeColor = when (parcel.stage) {
        ShipmentStage.DELIVERED -> StatusColors.Delivered
        ShipmentStage.CANCELLED, ShipmentStage.RETURNED_TO_SENDER -> StatusColors.Cancelled
        ShipmentStage.OUT_FOR_DELIVERY -> StatusColors.ArrivingToday
        else -> when (parcel.eta.timingStatus) {
            TimingStatus.ARRIVING_TODAY -> StatusColors.ArrivingToday
            TimingStatus.LIKELY_EARLY -> StatusColors.Early
            TimingStatus.LIKELY_LATE -> StatusColors.LikelyLate
            TimingStatus.DELAYED -> StatusColors.Delayed
            else -> StatusColors.OnTrack
        }
    }

    val badgeText = when (parcel.stage) {
        ShipmentStage.DELIVERED -> Formatters.deliveryDeltaBadge(parcel) ?: "Delivered"
        ShipmentStage.RETURNED_TO_SENDER -> "Returned"
        ShipmentStage.CANCELLED -> "Cancelled"
        ShipmentStage.OUT_FOR_DELIVERY -> "Out for delivery"
        else -> parcel.eta.timingStatus.displayLabel
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = parcel.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                StatusPill(text = badgeText, color = badgeColor)
            }

            Spacer(Modifier.height(4.dp))
            Text(
                text = listOfNotNull(courierLabel, parcel.trackingNumber?.let { "#$it" }).joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(Modifier.height(10.dp))
            val expected = parcel.effectiveExpectedDate
            val window = Formatters.formatWindow(parcel.eta.earliestDate, parcel.eta.latestDate)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = when {
                        parcel.stage == ShipmentStage.DELIVERED && parcel.actualDeliveredDate != null ->
                            "Delivered ${Formatters.formatDate(parcel.actualDeliveredDate!!)}"
                        expected != null -> "Est. ${Formatters.formatDate(expected)}"
                        else -> parcel.stage.displayLabel
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.alignByBaseline()
                )
                if (!parcel.stage.isTerminal && window != null) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "($window)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.alignByBaseline()
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            ParcelRouteFlowBar(
                route = parcel.eta.routeProgress,
                stage = parcel.stage,
                accentColor = badgeColor
            )

            val lastUpdate = parcel.events.firstOrNull()?.occurredAt?.let(Formatters::formatRelativeTime)
            if (lastUpdate != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Updated $lastUpdate",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            val syncHint = when {
                parcel.capability == ProviderCapability.MANUAL_ONLY && !parcel.stage.isTerminal ->
                    "Manual tracking — tap to update or open link"
                parcel.sync.lastError != null && !parcel.stage.isTerminal ->
                    Formatters.describeSyncError(parcel.sync.lastError!!)
                else -> null
            }
            if (syncHint != null) {
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = syncHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun StatusPill(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(999.dp)
    ) {
        Text(
            text = text,
            color = color,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun EmptySectionState(section: ParcelSection, hasQuery: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.LocalShipping,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(56.dp)
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = if (hasQuery) {
                "No matching parcels"
            } else {
                when (section) {
                    ParcelSection.IN_TRANSIT -> "Nothing in transit"
                    ParcelSection.DELIVERED -> "No delivered parcels yet"
                    ParcelSection.CANCELLED -> "No cancelled parcels"
                }
            },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (section == ParcelSection.IN_TRANSIT && !hasQuery) {
                "Tap + to paste a tracking link, or share any link straight to TrackMyParcel."
            } else {
                "Parcels moved here will stay saved locally on your device."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
