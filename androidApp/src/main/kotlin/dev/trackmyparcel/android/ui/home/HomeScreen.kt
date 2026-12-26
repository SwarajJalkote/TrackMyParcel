package dev.trackmyparcel.android.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.trackmyparcel.android.ui.Formatters
import dev.trackmyparcel.android.ui.HomeUiState
import dev.trackmyparcel.android.ui.components.CourierAvatar
import dev.trackmyparcel.android.ui.components.ExpressiveStatusPill
import dev.trackmyparcel.android.ui.components.ParcelRouteFlowBar
import dev.trackmyparcel.android.ui.components.statusVisual
import dev.trackmyparcel.android.ui.theme.AppMotion
import dev.trackmyparcel.android.ui.theme.StatusColors
import dev.trackmyparcel.core.model.CourierId
import dev.trackmyparcel.core.model.Parcel
import dev.trackmyparcel.core.model.ParcelId
import dev.trackmyparcel.core.model.ParcelSection
import dev.trackmyparcel.core.model.ProviderCapability
import dev.trackmyparcel.core.model.ShipmentStage
import dev.trackmyparcel.core.model.TimingStatus
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    snackbarHostState: SnackbarHostState,
    courierName: (CourierId) -> String,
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

    val arrivingTodayCount = remember(state.allParcels) {
        state.allParcels.count {
            !it.stage.isTerminal &&
                (it.eta.timingStatus == TimingStatus.ARRIVING_TODAY || it.stage == ShipmentStage.OUT_FOR_DELIVERY)
        }
    }
    val delayedCount = remember(state.allParcels) {
        state.allParcels.count {
            !it.stage.isTerminal &&
                (it.eta.timingStatus == TimingStatus.DELAYED || it.eta.timingStatus == TimingStatus.LIKELY_LATE)
        }
    }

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
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
            ) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.primary,
                                                MaterialTheme.colorScheme.tertiary
                                            )
                                        )
                                    )
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Inventory2,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "TrackMyParcel",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    },
                    actions = {
                        FilledTonalIconButton(
                            onClick = {
                                searchOpen = !searchOpen
                                if (!searchOpen) onSearchChange("")
                            },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = if (searchOpen) Icons.Rounded.Close else Icons.Rounded.Search,
                                contentDescription = if (searchOpen) "Close search" else "Search parcels",
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        FilledTonalIconButton(
                            onClick = onRefresh,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh parcels",
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        FilledTonalIconButton(
                            onClick = onSettingsClick,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Settings",
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                )

                // Live delivery pulse strip (compact, lively summary pills)
                AnimatedVisibility(
                    visible = state.allParcels.isNotEmpty() && !searchOpen,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 10.dp)
                    ) {
                        SummaryPulsePill(
                            label = if (arrivingTodayCount == 1) "1 today" else "$arrivingTodayCount today",
                            icon = Icons.Rounded.Today,
                            accent = StatusColors.ArrivingToday,
                            highlighted = arrivingTodayCount > 0,
                            modifier = Modifier.weight(1f)
                        )
                        SummaryPulsePill(
                            label = "${state.inTransitCount} active",
                            icon = Icons.Rounded.LocalShipping,
                            accent = MaterialTheme.colorScheme.primary,
                            highlighted = false,
                            modifier = Modifier.weight(1f)
                        )
                        SummaryPulsePill(
                            label = if (delayedCount > 0) "$delayedCount delayed" else "${state.deliveredCount} done",
                            icon = if (delayedCount > 0) Icons.Rounded.WarningAmber else Icons.Rounded.CheckCircle,
                            accent = if (delayedCount > 0) StatusColors.Delayed else StatusColors.Delivered,
                            highlighted = delayedCount > 0,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                AnimatedVisibility(
                    visible = searchOpen,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = onSearchChange,
                        placeholder = { Text("Search parcel, courier, ID, city...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedBorderColor = Color.Transparent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 10.dp)
                    )
                }

                PillSegmentedTabs(
                    selectedIndex = pagerState.currentPage,
                    counts = listOf(state.inTransitCount, state.deliveredCount, state.cancelledCount),
                    onSelect = { index ->
                        scope.launch { pagerState.animateScrollToPage(index) }
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )

                Spacer(Modifier.height(4.dp))
                AnimatedVisibility(visible = state.isRefreshing) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )
                }
            }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddClick,
                shape = RoundedCornerShape(20.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Track parcel", fontWeight = FontWeight.SemiBold) }
            )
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
                    compareBy<Parcel> { it.effectiveExpectedDate ?: LocalDate(9999, 12, 31) }
                        .thenByDescending { it.updatedAt }
                )

            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize()
            ) {
                if (pageParcels.isEmpty()) {
                    EmptySectionState(
                        section = pageSection,
                        hasQuery = state.searchQuery.isNotBlank(),
                        onAddClick = onAddClick
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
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
                        item { Spacer(Modifier.height(84.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryPulsePill(
    label: String,
    icon: ImageVector,
    accent: Color,
    highlighted: Boolean,
    modifier: Modifier = Modifier
) {
    val bgColor = if (highlighted) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface
    val contentColor = if (highlighted) accent else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = if (highlighted) BorderStroke(1.dp, accent.copy(alpha = 0.3f)) else null,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (highlighted) FontWeight.Bold else FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PillSegmentedTabs(
    selectedIndex: Int,
    counts: List<Int>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val sections = ParcelSection.entries
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        modifier = modifier.fillMaxWidth()
    ) {
        BoxWithConstraints(modifier = Modifier.padding(4.dp)) {
            val tabWidth = maxWidth / sections.size
            val indicatorOffset by animateDpAsState(
                targetValue = tabWidth * selectedIndex,
                animationSpec = androidx.compose.animation.core.spring(
                    dampingRatio = 0.78f,
                    stiffness = 420f
                ),
                label = "tab_pill_offset"
            )
            // Sliding white/surface pill indicator
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(tabWidth)
                    .height(40.dp)
            ) {}

            Row(modifier = Modifier.fillMaxWidth()) {
                sections.forEachIndexed { index, section ->
                    val selected = index == selectedIndex
                    val textColor by animateColorAsState(
                        targetValue = if (selected) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = AppMotion.colorSpec(),
                        label = "tab_text_color"
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .width(tabWidth)
                            .height(40.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onSelect(index) }
                    ) {
                        Text(
                            text = section.displayName,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (counts[index] > 0) {
                            Spacer(Modifier.width(4.dp))
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .background(
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.12f)
                                        },
                                        shape = CircleShape
                                    )
                                    .padding(horizontal = 6.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = counts[index].toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) MaterialTheme.colorScheme.primary else textColor
                                )
                            }
                        }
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
    val (badgeColor, badgeIcon) = statusVisual(parcel.stage, parcel.eta.timingStatus)
    val badgeText = when (parcel.stage) {
        ShipmentStage.DELIVERED -> Formatters.deliveryDeltaBadge(parcel) ?: "Delivered"
        ShipmentStage.RETURNED_TO_SENDER -> "Returned"
        ShipmentStage.CANCELLED -> "Cancelled"
        ShipmentStage.OUT_FOR_DELIVERY -> "Out for delivery"
        else -> parcel.eta.timingStatus.displayLabel
    }

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.975f else 1f,
        animationSpec = AppMotion.pressSpring(),
        label = "card_press_scale"
    )
    val isHighlighted = !parcel.stage.isTerminal &&
        (parcel.eta.timingStatus == TimingStatus.ARRIVING_TODAY ||
            parcel.eta.timingStatus == TimingStatus.DELAYED ||
            parcel.stage == ShipmentStage.OUT_FOR_DELIVERY)

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isHighlighted) 3.dp else 1.dp),
        border = if (isHighlighted) BorderStroke(1.2.dp, badgeColor.copy(alpha = 0.28f)) else null,
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                CourierAvatar(courierId = parcel.courierId, displayName = courierLabel, size = 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = parcel.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = listOfNotNull(courierLabel, parcel.trackingNumber?.let { "#$it" })
                            .joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                ExpressiveStatusPill(text = badgeText, color = badgeColor, icon = badgeIcon)
            }

            Spacer(Modifier.height(14.dp))

            val expected = parcel.effectiveExpectedDate
            val window = Formatters.formatWindow(parcel.eta.earliestDate, parcel.eta.latestDate)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Text(
                        text = when {
                            parcel.stage == ShipmentStage.DELIVERED && parcel.actualDeliveredDate != null ->
                                "Delivered ${Formatters.formatDate(parcel.actualDeliveredDate!!)}"
                            expected != null -> Formatters.formatDate(expected)
                            else -> parcel.stage.displayLabel
                        },
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (!parcel.stage.isTerminal && window != null) {
                        Text(
                            text = "Window: $window",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                val lastUpdate = parcel.events.firstOrNull()?.occurredAt?.let(Formatters::formatRelativeTime)
                if (lastUpdate != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = lastUpdate,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            ParcelRouteFlowBar(
                route = parcel.eta.routeProgress,
                stage = parcel.stage,
                accentColor = badgeColor
            )

            val syncHint = when {
                parcel.capability == ProviderCapability.MANUAL_ONLY && !parcel.stage.isTerminal ->
                    "Manual tracking — tap to update or open link"
                parcel.sync.lastError != null && !parcel.stage.isTerminal ->
                    Formatters.describeSyncError(parcel.sync.lastError!!)
                else -> null
            }
            if (syncHint != null) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = syncHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptySectionState(
    section: ParcelSection,
    hasQuery: Boolean,
    onAddClick: () -> Unit
) {
    val floatTransition = rememberInfiniteTransition(label = "empty_float")
    val offsetY by floatTransition.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "float_y"
    )
    val (accent, icon) = when (section) {
        ParcelSection.IN_TRANSIT -> MaterialTheme.colorScheme.primary to Icons.Rounded.LocalShipping
        ParcelSection.DELIVERED -> StatusColors.Delivered to Icons.Rounded.CheckCircle
        ParcelSection.CANCELLED -> StatusColors.Cancelled to Icons.Rounded.Cancel
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(104.dp)
                .graphicsLayer { translationY = offsetY }
                .clip(RoundedCornerShape(30.dp))
                .background(
                    Brush.linearGradient(
                        listOf(accent.copy(alpha = 0.22f), accent.copy(alpha = 0.08f))
                    )
                )
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(48.dp)
            )
        }
        Spacer(Modifier.height(22.dp))
        Text(
            text = if (hasQuery) {
                "No matching parcels"
            } else {
                when (section) {
                    ParcelSection.IN_TRANSIT -> "All clear for now!"
                    ParcelSection.DELIVERED -> "No delivered parcels yet"
                    ParcelSection.CANCELLED -> "No cancelled orders"
                }
            },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (section == ParcelSection.IN_TRANSIT && !hasQuery) {
                "Paste a tracking link or share one straight from your browser, SMS, or email app."
            } else {
                "Parcels moved here stay neatly archived on your device."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (section == ParcelSection.IN_TRANSIT && !hasQuery) {
            Spacer(Modifier.height(20.dp))
            FilledTonalButton(
                onClick = onAddClick,
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add tracking link", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
