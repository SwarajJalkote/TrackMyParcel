package dev.trackmyparcel.android.ui.detail

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.trackmyparcel.android.ui.Formatters
import dev.trackmyparcel.android.ui.components.CurvedHeroRouteCanvas
import dev.trackmyparcel.android.ui.components.GlassCircleIconButton
import dev.trackmyparcel.android.ui.components.parcelCardStyle
import dev.trackmyparcel.android.ui.theme.AppPalette
import dev.trackmyparcel.core.model.Parcel
import dev.trackmyparcel.core.model.ShipmentStage
import dev.trackmyparcel.core.model.SyncError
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
    val style = parcelCardStyle(parcel)
    val pagerState = rememberPagerState(pageCount = { 2 })
    val scope = rememberCoroutineScope()
    var showEditDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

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
        // Header matching mockup 3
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
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            GlassCircleIconButton(
                icon = Icons.Rounded.Share,
                contentDescription = "Share tracking link",
                onClick = { onShare("${parcel.title}\n${parcel.trackingUrl}") }
            )
        }

        // Hero Gradient Card with curved wavy Bezier route path
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(style.brush)
                .then(
                    if (style.isDarkGlass) {
                        Modifier.border(1.dp, AppPalette.CardBorderSubtle, RoundedCornerShape(28.dp))
                    } else {
                        Modifier
                    }
                )
                .padding(22.dp)
        ) {
            Column {
                Text(
                    text = subEtaLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.8f)
                )
                Text(
                    text = bigEtaText,
                    style = MaterialTheme.typography.displaySmall,
                    color = Color.White
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = parcel.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = listOfNotNull(courierLabel, parcel.trackingNumber?.let { "#$it" }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(10.dp))
                CurvedHeroRouteCanvas(
                    route = parcel.eta.routeProgress,
                    stage = parcel.stage,
                    accentColor = Color(0xFFEF4444)
                )
            }
        }

        // Fetch Error Bar (matches mockup 3)
        val lastError = parcel.sync.lastError
        if (!parcel.stage.isTerminal && lastError != null) {
            Spacer(Modifier.height(14.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                    .clickable(onClick = onFixTracking)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = AppPalette.WarningYellow,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
                val shortErr = when (lastError) {
                    is SyncError.HttpFailure -> "Couldn't auto-fetch (HTTP ${lastError.code})"
                    SyncError.Offline -> "Offline — saved data"
                    is SyncError.RateLimited -> "Rate limited"
                    else -> "Couldn't auto-fetch"
                }
                Text(
                    text = shortErr,
                    style = MaterialTheme.typography.bodySmall,
                    color = AppPalette.WarningYellow,
                    fontWeight = FontWeight.Medium,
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
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(22.dp))

        // Carousel header ("Journey" + pill/dot page indicator matching mockup 3)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            Text(
                text = if (pagerState.currentPage == 0) "Journey" else "Details",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                repeat(2) { idx ->
                    val selected = pagerState.currentPage == idx
                    val width by animateDpAsState(if (selected) 24.dp else 7.dp, label = "carousel_dot")
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(width)
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.onBackground
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            )
                            .clickable { scope.launch { pagerState.animateScrollToPage(idx) } }
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Horizontal peek carousel (Journey card + Details card)
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(start = 20.dp, end = 48.dp),
            pageSpacing = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize()
        ) { page ->
            if (page == 0) {
                JourneyCarouselCard(parcel = parcel)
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
private fun JourneyCarouselCard(parcel: Parcel) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.padding(20.dp)
        ) {
            if (parcel.events.isNotEmpty()) {
                parcel.events.take(4).forEachIndexed { idx, ev ->
                    JourneyRow(
                        dotColor = if (idx == 0) AppPalette.BrandBlue else AppPalette.Emerald,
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
                    dotColor = AppPalette.BrandBlue,
                    isHollow = false,
                    title = parcel.stage.displayLabel,
                    subtitle = "Courier hasn't sent a new scan"
                )
                JourneyRow(
                    dotColor = AppPalette.Emerald,
                    isHollow = false,
                    title = "Shipment registered",
                    subtitle = parcel.eta.routeProgress.originLabel ?: "Source"
                )
            }
            if (!parcel.stage.isTerminal) {
                val window = Formatters.formatWindow(parcel.eta.earliestDate, parcel.eta.latestDate)
                val dest = parcel.eta.routeProgress.destinationLabel ?: "Destination"
                JourneyRow(
                    dotColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    isHollow = true,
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
    isHollow: Boolean,
    title: String,
    subtitle: String
) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .padding(top = 4.dp)
                .size(12.dp)
                .then(
                    if (isHollow) {
                        Modifier.border(2.2.dp, dotColor, CircleShape)
                    } else {
                        Modifier.clip(CircleShape).background(dotColor)
                    }
                )
        )
        Spacer(Modifier.width(14.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (isHollow) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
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
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(20.dp)
        ) {
            Text("Details", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            DetailKeyValue("Courier", courierLabel)
            DetailKeyValue("Tracking", parcel.trackingNumber ?: "—")
            DetailKeyValue("Destination", parcel.destination?.label ?: "Not set")
            parcel.eta.reasons.firstOrNull()?.let {
                DetailKeyValue("Estimate", Formatters.describeReason(it))
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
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
                ActionMiniChip(Icons.Rounded.Delete, "Delete", onDelete, Modifier.weight(1f), tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun DetailKeyValue(key: String, value: String) {
    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
        Text(key, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ActionMiniChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp, horizontal = 8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = tint)
    }
}
