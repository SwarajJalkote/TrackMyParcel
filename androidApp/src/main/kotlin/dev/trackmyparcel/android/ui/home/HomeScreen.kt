package dev.trackmyparcel.android.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.trackmyparcel.android.ui.Formatters
import dev.trackmyparcel.android.ui.HomeUiState
import dev.trackmyparcel.android.ui.components.CardTruckRouteBar
import dev.trackmyparcel.android.ui.components.GlassCircleIconButton
import dev.trackmyparcel.android.ui.components.parcelCardStyle
import dev.trackmyparcel.android.ui.components.parcelCategoryIcon
import dev.trackmyparcel.android.ui.theme.AppMotion
import dev.trackmyparcel.android.ui.theme.AppPalette
import dev.trackmyparcel.core.model.CourierId
import dev.trackmyparcel.core.model.Parcel
import dev.trackmyparcel.core.model.ParcelId
import dev.trackmyparcel.core.model.ParcelSection
import dev.trackmyparcel.core.model.ShipmentStage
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
    onFixTrackingClick: (ParcelId) -> Unit,
    onSettingsClick: () -> Unit
) {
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Subtle radial violet glow behind header (matching mockup 1)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            AppPalette.TopRadialGlow.copy(alpha = 0.52f),
                            Color.Transparent
                        ),
                        radius = 780f
                    )
                )
        )

        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = 84.dp)
                )
            }
        ) { _ ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .shadow(
                                elevation = 12.dp,
                                shape = RoundedCornerShape(14.dp),
                                ambientColor = AppPalette.BrandViolet,
                                spotColor = AppPalette.BrandViolet
                            )
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.linearGradient(listOf(AppPalette.BrandBlue, AppPalette.BrandViolet))
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Inventory2,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "TrackMyParcel",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                    GlassCircleIconButton(
                        icon = Icons.Rounded.Refresh,
                        contentDescription = "Refresh parcels",
                        onClick = onRefresh
                    )
                    Spacer(Modifier.width(10.dp))
                    GlassCircleIconButton(
                        icon = Icons.Rounded.Settings,
                        contentDescription = "Settings",
                        onClick = onSettingsClick
                    )
                }

                // Segmented white-pill tabs
                SegmentedWhitePillTabs(
                    selectedIndex = pagerState.currentPage,
                    counts = listOf(state.inTransitCount, state.deliveredCount, state.cancelledCount),
                    onSelect = { index ->
                        scope.launch { pagerState.animateScrollToPage(index) }
                    },
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                )

                AnimatedVisibility(
                    visible = state.isRefreshing,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    LinearProgressIndicator(
                        color = AppPalette.BrandViolet,
                        trackColor = Color.Transparent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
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
                            EmptyStatePanel(
                                section = pageSection,
                                hasQuery = state.searchQuery.isNotBlank()
                            )
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(
                                    start = 20.dp,
                                    end = 20.dp,
                                    top = 14.dp,
                                    bottom = 120.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                items(pageParcels, key = { it.id.value }) { parcel ->
                                    GradientParcelCard(
                                        parcel = parcel,
                                        courierLabel = courierName(parcel.courierId),
                                        onClick = { onParcelClick(parcel.id) },
                                        onFixClick = { onFixTrackingClick(parcel.id) },
                                        modifier = Modifier.animateItem()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom floating Search pill + glowing gradient + FAB (matching mockup 1)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 14.dp)
        ) {
            Spacer(Modifier.width(56.dp))
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                        RoundedCornerShape(999.dp)
                    )
                    .padding(horizontal = 18.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (state.searchQuery.isEmpty()) {
                            Text(
                                text = "Search",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        BasicTextField(
                            value = state.searchQuery,
                            onValueChange = onSearchChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(AppPalette.BrandViolet),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (state.searchQuery.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { onSearchChange("") }
                        )
                    }
                }
            }
            Spacer(Modifier.width(14.dp))
            // Glowing circular + button
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(56.dp)
                    .shadow(
                        elevation = 16.dp,
                        shape = CircleShape,
                        ambientColor = AppPalette.BrandViolet,
                        spotColor = AppPalette.BrandViolet
                    )
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(listOf(AppPalette.BrandBlue, AppPalette.BrandViolet))
                    )
                    .clickable(onClick = onAddClick)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Add parcel",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }
}

@Composable
private fun SegmentedWhitePillTabs(
    selectedIndex: Int,
    counts: List<Int>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val sections = ParcelSection.entries
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = modifier.fillMaxWidth()
    ) {
        BoxWithConstraints(modifier = Modifier.padding(4.dp)) {
            val tabWidth = maxWidth / sections.size
            val offset by animateDpAsState(
                targetValue = tabWidth * selectedIndex,
                animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.8f, stiffness = 420f),
                label = "pill_tab_offset"
            )
            // Solid white active pill (dark ink) matching mockup 1
            Box(
                modifier = Modifier
                    .offset(x = offset)
                    .width(tabWidth)
                    .height(38.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White)
            )

            Row(modifier = Modifier.fillMaxWidth()) {
                sections.forEachIndexed { index, section ->
                    val selected = index == selectedIndex
                    val count = counts[index]
                    val label = if (count > 0) "${section.displayName} · $count" else section.displayName
                    val textColor by animateColorAsState(
                        targetValue = if (selected) Color(0xFF0E0E18) else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = AppMotion.colorSpec(),
                        label = "tab_label_color"
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .width(tabWidth)
                            .height(38.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onSelect(index) }
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GradientParcelCard(
    parcel: Parcel,
    courierLabel: String,
    onClick: () -> Unit,
    onFixClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val style = parcelCardStyle(parcel)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.975f else 1f,
        animationSpec = AppMotion.pressSpring(),
        label = "gradient_card_scale"
    )
    val hasFetchError = !parcel.stage.isTerminal && parcel.sync.lastError != null
    val expected = parcel.effectiveExpectedDate
    val etaText = when {
        parcel.stage == ShipmentStage.DELIVERED && parcel.actualDeliveredDate != null ->
            Formatters.formatDate(parcel.actualDeliveredDate!!)
        expected != null -> Formatters.formatDate(expected)
        else -> "No date yet"
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(26.dp))
            .background(style.brush)
            .then(
                if (style.isDarkGlass) {
                    Modifier.border(1.dp, AppPalette.CardBorderSubtle, RoundedCornerShape(26.dp))
                } else {
                    Modifier
                }
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(20.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // Top row: translucent icon squircle + title + courier subtitle
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(Color.White.copy(alpha = if (style.isDarkGlass) 0.09f else 0.22f))
                ) {
                    Icon(
                        imageVector = parcelCategoryIcon(parcel.title),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = parcel.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = listOfNotNull(courierLabel, parcel.trackingNumber?.let { "#$it" })
                            .joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                        color = Color.White.copy(alpha = if (style.isDarkGlass) 0.55f else 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Middle row: Large bold ETA + right-side status pill
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = etaText,
                    style = MaterialTheme.typography.headlineLarge,
                    color = if (expected == null && style.isDarkGlass) {
                        Color.White.copy(alpha = 0.5f)
                    } else {
                        Color.White
                    },
                    maxLines = 1
                )

                when {
                    hasFetchError -> {
                        // Bright yellow tappable pill opening Fix tracking
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(AppPalette.WarningYellow)
                                .clickable(onClick = onFixClick)
                                .padding(horizontal = 11.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = AppPalette.WarningText,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "Couldn't auto-fetch",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = AppPalette.WarningText
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = AppPalette.WarningText,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    parcel.stage == ShipmentStage.DELIVERED -> {
                        val badge = Formatters.deliveryDeltaBadge(parcel) ?: "Delivered"
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = style.pillTextColor
                            )
                        }
                    }
                    parcel.currentLocation != null -> {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "In ${parcel.currentLocation!!.label.substringBefore(',')}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = style.pillTextColor,
                                maxLines = 1
                            )
                        }
                    }
                    else -> {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White.copy(alpha = 0.14f))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (parcel.events.isEmpty()) "No data yet" else parcel.stage.displayLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }

            // Bottom: horizontal dashed truck route flow bar
            CardTruckRouteBar(
                route = parcel.eta.routeProgress,
                stage = parcel.stage,
                isDarkGlass = style.isDarkGlass,
                truckTint = style.accent
            )
        }
    }
}

@Composable
private fun EmptyStatePanel(section: ParcelSection, hasQuery: Boolean) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(84.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f))
        ) {
            Icon(
                imageVector = Icons.Rounded.Inventory2,
                contentDescription = null,
                tint = AppPalette.BrandViolet,
                modifier = Modifier.size(38.dp)
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = when {
                hasQuery -> "No matching parcels"
                section == ParcelSection.IN_TRANSIT -> "No active parcels"
                section == ParcelSection.DELIVERED -> "Nothing delivered yet"
                else -> "No cancelled orders"
            },
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (section == ParcelSection.IN_TRANSIT && !hasQuery) {
                "Tap + below to paste a tracking link or share one straight to TrackMyParcel."
            } else {
                "Parcels moved here stay saved on your device."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
