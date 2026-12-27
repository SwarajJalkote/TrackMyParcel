package dev.trackmyparcel.android.ui.home

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.trackmyparcel.android.ui.Formatters
import dev.trackmyparcel.android.ui.HomeUiState
import dev.trackmyparcel.android.ui.matchesParcelSearch
import dev.trackmyparcel.android.ui.components.CardTruckRouteBar
import dev.trackmyparcel.android.ui.components.CourierLogoBadge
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    snackbarHostState: SnackbarHostState,
    courierName: (CourierId) -> String,
    isClosedEcosystem: (CourierId) -> Boolean = { false },
    onSelectSection: (ParcelSection) -> Unit,
    onSearchChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onAddClick: () -> Unit,
    onParcelClick: (ParcelId) -> Unit,
    onFixTrackingClick: (ParcelId) -> Unit,
    onSettingsClick: () -> Unit
) {
    val context = LocalContext.current
    val reduceMotion = remember {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }

    val pagerState = rememberPagerState(
        initialPage = state.selectedSection.ordinal,
        pageCount = { ParcelSection.entries.size }
    )
    val scope = rememberCoroutineScope()
    var refreshTurns by remember { mutableIntStateOf(0) }
    val refreshRotation by animateFloatAsState(
        targetValue = refreshTurns * 360f,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "refresh_spin"
    )

    // Drifting ambient glow blob matching `.blob` (9s ease-in-out alternate)
    val drift = rememberInfiniteTransition(label = "bg_blob_drift")
    val blobX by if (!reduceMotion) {
        drift.animateFloat(
            initialValue = 0f,
            targetValue = 40f,
            animationSpec = infiniteRepeatable(tween(9000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "blob_x"
        )
    } else remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val blobY by if (!reduceMotion) {
        drift.animateFloat(
            initialValue = 0f,
            targetValue = 30f,
            animationSpec = infiniteRepeatable(tween(9000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "blob_y"
        )
    } else remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val blobScale by if (!reduceMotion) {
        drift.animateFloat(
            initialValue = 1f,
            targetValue = 1.25f,
            animationSpec = infiniteRepeatable(tween(9000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "blob_scale"
        )
    } else remember { androidx.compose.runtime.mutableFloatStateOf(1f) }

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
        // Drifting top-left radial glow blob (`#4F6BFF` at 30% opacity)
        Box(
            modifier = Modifier
                .offset(x = (-80).dp, y = (-96).dp)
                .size(288.dp)
                .graphicsLayer {
                    translationX = blobX * density
                    translationY = blobY * density
                    scaleX = blobScale
                    scaleY = blobScale
                }
                .background(
                    Brush.radialGradient(
                        colors = listOf(AppPalette.TopRadialGlow.copy(alpha = 0.34f), Color.Transparent)
                    ),
                    shape = CircleShape
                )
        )

        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = 92.dp)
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
                            .size(40.dp)
                            .shadow(
                                elevation = 14.dp,
                                shape = RoundedCornerShape(14.dp),
                                ambientColor = AppPalette.BrandBlue,
                                spotColor = AppPalette.BrandVioletLight
                            )
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.linearGradient(listOf(AppPalette.BrandBlue, AppPalette.BrandVioletLight))
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Inventory2,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "TrackMyParcel",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f)
                    )
                    GlassCircleIconButton(
                        icon = Icons.Rounded.Refresh,
                        contentDescription = "Refresh parcels",
                        onClick = {
                            refreshTurns++
                            onRefresh()
                        },
                        modifier = Modifier.graphicsLayer { rotationZ = refreshRotation }
                    )
                    Spacer(Modifier.width(8.dp))
                    GlassCircleIconButton(
                        icon = Icons.Rounded.Settings,
                        contentDescription = "Settings",
                        onClick = onSettingsClick
                    )
                }

                // Segmented white-pill tabs with bouncy thumb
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
                        color = AppPalette.BrandVioletLight,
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
                    val pageParcels = state.allParcels
                        .filter { it.section == pageSection }
                        .filter { p -> matchesParcelSearch(p, state.searchQuery, courierName(p.courierId)) }
                        .sortedWith(
                            compareBy<Parcel> { it.effectiveExpectedDate ?: LocalDate(9999, 12, 31) }
                                .thenByDescending { it.updatedAt }
                        )

                    PullToRefreshBox(
                        isRefreshing = state.isRefreshing,
                        onRefresh = {
                            refreshTurns++
                            onRefresh()
                        },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (pageParcels.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 14.dp)) {
                                EmptyStateGlassCard(
                                    section = pageSection,
                                    hasQuery = state.searchQuery.isNotBlank()
                                )
                            }
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(
                                    start = 20.dp,
                                    end = 20.dp,
                                    top = 14.dp,
                                    bottom = 128.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                itemsIndexed(pageParcels, key = { _, p -> p.id.value }) { idx, parcel ->
                                    GradientParcelCard(
                                        parcel = parcel,
                                        courierLabel = courierName(parcel.courierId),
                                        closedEcosystem = isClosedEcosystem(parcel.courierId),
                                        entranceDelayMs = (idx.coerceAtMost(4)) * 100,
                                        reduceMotion = reduceMotion,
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

        // Bottom fade scrim + centered Search pill + glowing + FAB matching HTML footer
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            MaterialTheme.colorScheme.background.copy(alpha = 0.85f),
                            MaterialTheme.colorScheme.background
                        )
                    )
                )
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 24.dp, bottom = 18.dp)
        ) {
            // Centered 176.dp Search pill
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .align(Alignment.Center)
                    .width(184.dp)
                    .height(54.dp)
                    .shadow(16.dp, RoundedCornerShape(999.dp))
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.95f))
                    .border(1.dp, AppPalette.CardBorderSubtle, RoundedCornerShape(999.dp))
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
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (state.searchQuery.isEmpty()) {
                            Text(
                                text = "Search",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        BasicTextField(
                            value = state.searchQuery,
                            onValueChange = onSearchChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(AppPalette.BrandVioletLight),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (state.searchQuery.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { onSearchChange("") }
                        )
                    }
                }
            }

            // Right-aligned glowing circular + FAB
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(54.dp)
                    .shadow(
                        elevation = 18.dp,
                        shape = CircleShape,
                        ambientColor = AppPalette.BrandBlue,
                        spotColor = AppPalette.BrandVioletLight
                    )
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(listOf(AppPalette.BrandBlue, AppPalette.BrandVioletLight))
                    )
                    .clickable(onClick = onAddClick)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Add parcel",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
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
        color = Color.White.copy(alpha = 0.07f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f)),
        modifier = modifier.fillMaxWidth().height(44.dp)
    ) {
        BoxWithConstraints(modifier = Modifier.padding(4.dp)) {
            val tabWidth = maxWidth / sections.size
            // Bouncy thumb matching cubic-bezier(.3, 1.3, .5, 1)
            val offset by animateDpAsState(
                targetValue = tabWidth * selectedIndex,
                animationSpec = spring(dampingRatio = 0.62f, stiffness = 360f),
                label = "pill_tab_offset"
            )
            Box(
                modifier = Modifier
                    .offset(x = offset)
                    .width(tabWidth)
                    .height(36.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White)
            )

            Row(modifier = Modifier.fillMaxWidth()) {
                sections.forEachIndexed { index, section ->
                    val selected = index == selectedIndex
                    val count = counts[index]
                    val label = if (count > 0) "${section.displayName} · $count" else section.displayName
                    val textColor by animateColorAsState(
                        targetValue = if (selected) Color.Black else Color.White.copy(alpha = 0.6f),
                        animationSpec = AppMotion.colorSpec(),
                        label = "tab_label_color"
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .width(tabWidth)
                            .height(36.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { onSelect(index) }
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                            fontWeight = FontWeight.SemiBold,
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
    closedEcosystem: Boolean,
    entranceDelayMs: Int,
    reduceMotion: Boolean,
    onClick: () -> Unit,
    onFixClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val style = parcelCardStyle(parcel)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = AppMotion.pressSpring(),
        label = "gradient_card_scale"
    )

    // Staggered `.rise` entrance animation
    val riseProgress = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(parcel.id.value) {
        if (!reduceMotion && riseProgress.value < 1f) {
            delay(entranceDelayMs.toLong())
            riseProgress.animateTo(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow)
            )
        }
    }

    val hasFetchError = !parcel.stage.isTerminal && !closedEcosystem && parcel.sync.lastError != null
    val expected = parcel.effectiveExpectedDate
    val etaText = when {
        parcel.stage == ShipmentStage.DELIVERED && parcel.actualDeliveredDate != null ->
            Formatters.formatDate(parcel.actualDeliveredDate!!)
        expected != null -> Formatters.formatDate(expected)
        else -> "No date yet"
    }

    // 176.dp baseline card height, allowing graceful expansion for 2-line headlines
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 176.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = riseProgress.value.coerceIn(0f, 1f)
                translationY = (1f - riseProgress.value) * 24.dp.toPx()
            }
            .clip(RoundedCornerShape(24.dp))
            .background(style.brush)
            .border(1.dp, AppPalette.CardBorderSubtle, RoundedCornerShape(24.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(16.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            // Top row: cached/bundled courier logo badge + up to 2-line headline + courier subtitle
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 40.dp)) {
                CourierLogoBadge(
                    courierId = parcel.courierId,
                    canonicalUrl = parcel.canonicalUrl,
                    fallbackIcon = parcelCategoryIcon(parcel.title),
                    size = 40.dp,
                    cornerRadius = 14.dp,
                    fallbackContainerColor = Color.White.copy(alpha = if (style.isDarkGlass) 0.1f else 0.2f),
                    fallbackTint = Color.White
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = Formatters.parcelHeadline(parcel),
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, lineHeight = 19.sp),
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = listOfNotNull(courierLabel, parcel.trackingNumber?.let { "#$it" })
                            .joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
                        color = Color.White.copy(alpha = if (style.isDarkGlass) 0.55f else 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Middle row: ETA (+ ordered date when available) + status pill
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = etaText,
                        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 22.sp, lineHeight = 26.sp),
                        fontWeight = FontWeight.ExtraBold,
                        color = if (expected == null && style.isDarkGlass) {
                            Color.White.copy(alpha = 0.5f)
                        } else {
                            Color.White
                        },
                        maxLines = 1
                    )
                    parcel.orderedDate?.let { ordered ->
                        Text(
                            text = "Ordered ${Formatters.formatDateAbsolute(ordered)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 14.sp),
                            color = Color.White.copy(alpha = if (style.isDarkGlass) 0.55f else 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                when {
                    hasFetchError -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(AppPalette.WarningYellow)
                                .clickable(onClick = onFixClick)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = AppPalette.WarningText,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "Couldn't auto-fetch",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                fontWeight = FontWeight.Bold,
                                color = AppPalette.WarningText
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = AppPalette.WarningText,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                    parcel.stage == ShipmentStage.DELIVERED -> {
                        val badge = Formatters.deliveryDeltaBadge(parcel) ?: "Delivered"
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                fontWeight = FontWeight.Bold,
                                color = style.pillTextColor
                            )
                        }
                    }
                    parcel.currentLocation != null -> {
                        val shortHub = parcel.currentLocation!!.label
                            .substringBefore(',')
                            .substringBefore('_')
                            .substringBefore('(')
                            .trim()
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "In $shortHub",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                fontWeight = FontWeight.Bold,
                                color = style.pillTextColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    else -> {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.White.copy(alpha = 0.12f))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = when {
                                    closedEcosystem && parcel.stage == ShipmentStage.AWAITING_UPDATE -> "In $courierLabel app"
                                    parcel.events.isEmpty() && parcel.stage == ShipmentStage.AWAITING_UPDATE -> "No data yet"
                                    else -> parcel.stage.displayLabel
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                fontWeight = FontWeight.Bold,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }

            // Bottom flowing route track + oscillating truck
            CardTruckRouteBar(
                route = parcel.eta.routeProgress,
                stage = parcel.stage,
                isDarkGlass = style.isDarkGlass,
                truckTint = style.accent,
                reduceMotion = reduceMotion
            )
        }
    }
}

/** Frosted glass empty state card matching `.card.glass` height (176.dp). */
@Composable
private fun EmptyStateGlassCard(section: ParcelSection, hasQuery: Boolean) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(176.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(24.dp))
            .padding(20.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Inventory2,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.4f),
            modifier = Modifier.size(34.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = when {
                hasQuery -> "No matching parcels"
                section == ParcelSection.IN_TRANSIT -> "Nothing in transit"
                section == ParcelSection.DELIVERED -> "Nothing delivered yet"
                else -> "Nothing cancelled"
            },
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Text(
            text = when {
                hasQuery -> "Try a different keyword."
                section == ParcelSection.IN_TRANSIT -> "Tap + to paste a tracking link."
                section == ParcelSection.DELIVERED -> "Delivered parcels show up here."
                else -> "Cancelled parcels show up here."
            },
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
            color = Color.White.copy(alpha = 0.5f),
            textAlign = TextAlign.Center
        )
    }
}
