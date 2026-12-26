package dev.trackmyparcel.android.ui.detail

import android.provider.Settings
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.trackmyparcel.android.ui.Formatters
import dev.trackmyparcel.android.ui.components.CardTruckRouteBar
import dev.trackmyparcel.android.ui.components.GlassCircleIconButton
import dev.trackmyparcel.android.ui.components.parcelCardStyle
import dev.trackmyparcel.android.ui.theme.AppPalette
import dev.trackmyparcel.core.model.Parcel
import dev.trackmyparcel.core.model.ShipmentStage
import dev.trackmyparcel.core.model.SyncError
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ParcelDetailScreen(
    parcel: Parcel,
    courierLabel: String,
    onBack: () -> Unit,
    onShare: (String) -> Unit,
    onRefresh: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onFixTracking: () -> Unit,
    onMarkStage: (ShipmentStage) -> Unit,
    onUpdateUserFields: (title: String, destination: String, expectedIso: String, notes: String) -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val reduceMotion = remember {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }

    val style = parcelCardStyle(parcel)
    val pagerState = rememberPagerState(pageCount = { 2 })
    val scope = rememberCoroutineScope()
    var showEditDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    // `.rise` entrance animations matching HTML (hero 0ms, journey 150ms)
    val heroRise = remember { Animatable(if (reduceMotion) 1f else 0f) }
    val timelineRise = remember { Animatable(if (reduceMotion) 1f else 0f) }
    LaunchedEffect(parcel.id.value) {
        if (!reduceMotion) {
            launch {
                heroRise.animateTo(1f, spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow))
            }
            launch {
                delay(150L)
                timelineRise.animateTo(1f, spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow))
            }
        }
    }

    val expected = parcel.effectiveExpectedDate
    val bigEtaText = when {
        parcel.stage == ShipmentStage.DELIVERED && parcel.actualDeliveredDate != null ->
            Formatters.formatDate(parcel.actualDeliveredDate!!)
        expected != null -> Formatters.formatDate(expected)
        else -> parcel.stage.displayLabel
    }
    val subEtaLabel = when {
        parcel.stage == ShipmentStage.DELIVERED -> "Delivered"
        parcel.stage == ShipmentStage.CANCELLED -> "Cancelled"
        parcel.stage == ShipmentStage.RETURNED_TO_SENDER -> "Returned"
        expected != null -> "Arriving"
        else -> "Status"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        // Header matching HTML
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            GlassCircleIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                onClick = onBack
            )
            Text(
                text = "Live tracking",
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground
            )
            GlassCircleIconButton(
                icon = Icons.Rounded.Share,
                contentDescription = "Share tracking link",
                onClick = { onShare("${parcel.title}\n${parcel.trackingUrl}") }
            )
        }

        // Hero Gradient Card (30dp radius, same horizontal flowing route bar as Home card)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .graphicsLayer {
                    alpha = heroRise.value.coerceIn(0f, 1f)
                    translationY = (1f - heroRise.value) * 30.dp.toPx()
                }
                .clip(RoundedCornerShape(30.dp))
                .background(style.brush)
                .border(1.dp, AppPalette.CardBorderSubtle, RoundedCornerShape(30.dp))
                .padding(20.dp)
        ) {
            Column {
                Text(
                    text = subEtaLabel,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = Color.White.copy(alpha = 0.75f)
                )
                Text(
                    text = bigEtaText,
                    style = MaterialTheme.typography.displaySmall.copy(fontSize = 36.sp, lineHeight = 42.sp),
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
                Text(
                    text = parcel.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = listOfNotNull(courierLabel, parcel.trackingNumber?.let { "#$it" }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = Color.White.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(20.dp))
                // Same horizontal flowing route bar as Home (truck anchored accurately at real progress)
                CardTruckRouteBar(
                    route = parcel.eta.routeProgress,
                    stage = parcel.stage,
                    isDarkGlass = style.isDarkGlass,
                    truckTint = style.accent,
                    reduceMotion = reduceMotion
                )
            }
        }

        // Glass Fetch Error Bar (matches HTML)
        val lastError = parcel.sync.lastError
        if (!parcel.stage.isTerminal && lastError != null) {
            Spacer(Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.07f))
                    .border(1.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(16.dp))
                    .clickable(onClick = onFixTracking)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = Color(0xFFFDE68A),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(8.dp))
                val shortErr = when (lastError) {
                    is SyncError.HttpFailure -> "Couldn't auto-fetch (HTTP ${lastError.code})"
                    SyncError.Offline -> "Offline — showing saved data"
                    is SyncError.RateLimited -> "Rate limited"
                    else -> "Couldn't auto-fetch"
                }
                Text(
                    text = shortErr,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = Color(0xFFFDE68A),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (parcel.trackingUrl.startsWith("https://")) {
                    Spacer(Modifier.width(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { onOpenUrl(parcel.trackingUrl) }
                    ) {
                        Text(
                            text = "Open link",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        // Carousel header ("Journey" / "Details" + animated pill/dot indicator)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            Text(
                text = if (pagerState.currentPage == 0) "Journey" else "Details",
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                repeat(2) { idx ->
                    val selected = pagerState.currentPage == idx
                    val width by animateDpAsState(if (selected) 20.dp else 6.dp, label = "carousel_dot")
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(width)
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                if (selected) Color.White else Color.White.copy(alpha = 0.3f)
                            )
                            .clickable { scope.launch { pagerState.animateScrollToPage(idx) } }
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Peek Horizontal Pager (Journey + Details cards)
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(start = 20.dp, end = 48.dp),
            pageSpacing = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize()
        ) { page ->
            if (page == 0) {
                JourneyCarouselCard(
                    parcel = parcel,
                    reduceMotion = reduceMotion,
                    modifier = Modifier.graphicsLayer {
                        alpha = timelineRise.value.coerceIn(0f, 1f)
                        translationY = (1f - timelineRise.value) * 30.dp.toPx()
                    }
                )
            } else {
                DetailsCarouselCard(
                    parcel = parcel,
                    courierLabel = courierLabel,
                    onEdit = { showEditDialog = true },
                    onRefresh = onRefresh,
                    onMarkStage = onMarkStage,
                    onDelete = { showDeleteConfirm = true }
                )
            }
        }
    }

    if (showEditDialog) {
        var title by remember { mutableStateOf(parcel.title) }
        var dest by remember { mutableStateOf(parcel.destination?.label.orEmpty()) }
        var etaOverride by remember { mutableStateOf(parcel.userExpectedDateOverride?.toString().orEmpty()) }
        var notes by remember { mutableStateOf(parcel.notes.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            shape = RoundedCornerShape(26.dp),
            title = { Text("Edit parcel", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true, shape = RoundedCornerShape(14.dp))
                    OutlinedTextField(value = dest, onValueChange = { dest = it }, label = { Text("Destination city") }, singleLine = true, shape = RoundedCornerShape(14.dp))
                    OutlinedTextField(value = etaOverride, onValueChange = { etaOverride = it }, label = { Text("Expected date (YYYY-MM-DD)") }, singleLine = true, shape = RoundedCornerShape(14.dp))
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, shape = RoundedCornerShape(14.dp))
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateUserFields(title, dest, etaOverride, notes)
                        showEditDialog = false
                    },
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            shape = RoundedCornerShape(26.dp),
            title = { Text("Delete parcel?", fontWeight = FontWeight.Bold) },
            text = { Text("This removes \"${parcel.title}\" and its local history from your device.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun JourneyCarouselCard(
    parcel: Parcel,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = Color.White.copy(alpha = 0.07f),
        contentColor = Color.White,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            if (parcel.events.isNotEmpty()) {
                parcel.events.take(5).forEachIndexed { idx, ev ->
                    JourneyRow(
                        dotColor = if (idx == 0) Color(0xFF7C8CFF) else Color(0xFF34D399),
                        isPing = idx == 0 && !parcel.stage.isTerminal && !reduceMotion,
                        isHollow = false,
                        title = ev.description,
                        subtitle = listOfNotNull(
                            ev.location?.label,
                            Formatters.formatRelativeTime(ev.occurredAt)
                        ).joinToString(" · ")
                    )
                }
            } else {
                JourneyRow(
                    dotColor = Color(0xFF7C8CFF),
                    isPing = !parcel.stage.isTerminal && !reduceMotion,
                    isHollow = false,
                    title = parcel.stage.displayLabel,
                    subtitle = "Courier hasn't sent a new scan"
                )
                JourneyRow(
                    dotColor = Color(0xFF34D399),
                    isPing = false,
                    isHollow = false,
                    title = "Shipment registered",
                    subtitle = parcel.eta.routeProgress.originLabel ?: "Source"
                )
            }
            if (!parcel.stage.isTerminal) {
                val window = Formatters.formatWindow(parcel.eta.earliestDate, parcel.eta.latestDate)
                val dest = parcel.eta.routeProgress.destinationLabel ?: "Destination"
                JourneyRow(
                    dotColor = Color.White,
                    isPing = false,
                    isHollow = true,
                    dimmed = true,
                    title = "Delivery",
                    subtitle = listOfNotNull(dest, window).joinToString(" · ")
                )
            }
        }
    }
}

@Composable
private fun JourneyRow(
    dotColor: Color,
    isPing: Boolean,
    isHollow: Boolean,
    title: String,
    subtitle: String,
    dimmed: Boolean = false
) {
    val pingScale by if (isPing) {
        rememberInfiniteTransition(label = "journey_ping").animateFloat(
            initialValue = 1f,
            targetValue = 2.1f,
            animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Restart),
            label = "ping_scale"
        )
    } else remember { mutableFloatStateOf(1f) }

    val pingAlpha by if (isPing) {
        rememberInfiniteTransition(label = "journey_ping_alpha").animateFloat(
            initialValue = 0.7f,
            targetValue = 0f,
            animationSpec = infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Restart),
            label = "ping_alpha"
        )
    } else remember { mutableFloatStateOf(0f) }

    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier.alpha(if (dimmed) 0.5f else 1f)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .padding(top = 4.dp)
                .size(12.dp)
        ) {
            if (isPing) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .graphicsLayer {
                            scaleX = pingScale
                            scaleY = pingScale
                            alpha = pingAlpha
                        }
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .then(
                        if (isHollow) {
                            Modifier.border(2.dp, dotColor, CircleShape)
                        } else {
                            Modifier.clip(CircleShape).background(dotColor)
                        }
                    )
            )
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                fontWeight = FontWeight.SemiBold,
                color = Color.White
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                color = Color.White.copy(alpha = if (dimmed) 0.9f else 0.5f)
            )
        }
    }
}

@Composable
private fun DetailsCarouselCard(
    parcel: Parcel,
    courierLabel: String,
    onEdit: () -> Unit,
    onRefresh: () -> Unit,
    onMarkStage: (ShipmentStage) -> Unit,
    onDelete: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = Color.White.copy(alpha = 0.07f),
        contentColor = Color.White,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Text(
                text = "Details",
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                fontWeight = FontWeight.Bold
            )
            DetailKeyValue("Courier", courierLabel)
            DetailKeyValue("Tracking ID", parcel.trackingNumber ?: "—")
            DetailKeyValue("Destination", parcel.destination?.label ?: "Not set")
            parcel.eta.reasons.firstOrNull()?.let {
                DetailKeyValue("Estimate", Formatters.describeReason(it))
            }

            // Full-width "Copy tracking ID" pill button matching HTML
            val copyText = parcel.trackingNumber ?: parcel.trackingUrl
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White.copy(alpha = 0.1f))
                    .clickable {
                        clipboard.setText(AnnotatedString(copyText))
                        copied = true
                    }
                    .padding(vertical = 10.dp)
            ) {
                Text(
                    text = if (copied) "Copied" else "Copy tracking ID",
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                    fontWeight = FontWeight.SemiBold,
                    color = if (copied) Color(0xFF34D399) else Color.White
                )
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ActionMiniChip(Icons.Rounded.Edit, "Edit", onEdit, Modifier.weight(1f))
                ActionMiniChip(Icons.Rounded.Refresh, "Refresh", onRefresh, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                if (!parcel.stage.isTerminal) {
                    ActionMiniChip(Icons.Rounded.CheckCircle, "Delivered", { onMarkStage(ShipmentStage.DELIVERED) }, Modifier.weight(1f))
                } else {
                    ActionMiniChip(Icons.Rounded.Refresh, "Reopen", { onMarkStage(ShipmentStage.IN_TRANSIT) }, Modifier.weight(1f))
                }
                ActionMiniChip(Icons.Rounded.Delete, "Delete", onDelete, Modifier.weight(1f), tint = Color(0xFFFF8A80))
            }
        }
    }
}

@Composable
private fun DetailKeyValue(key: String, value: String) {
    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
        Text(
            text = key,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
            color = Color.White.copy(alpha = 0.5f)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
            color = Color.White,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ActionMiniChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Color.White
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = tint)
    }
}
