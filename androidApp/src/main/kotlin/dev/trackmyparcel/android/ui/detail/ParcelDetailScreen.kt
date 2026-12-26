package dev.trackmyparcel.android.ui.detail

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.trackmyparcel.android.ui.Formatters
import dev.trackmyparcel.android.ui.components.CourierAvatar
import dev.trackmyparcel.android.ui.components.ExpressiveStatusPill
import dev.trackmyparcel.android.ui.components.ParcelRouteFlowBar
import dev.trackmyparcel.android.ui.components.statusVisual
import dev.trackmyparcel.core.model.Parcel
import dev.trackmyparcel.core.model.ShipmentStage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParcelDetailScreen(
    parcel: Parcel,
    courierLabel: String,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onMarkStage: (ShipmentStage) -> Unit,
    onUpdateUserFields: (title: String, destination: String, expectedIso: String, notes: String) -> Unit,
    onDelete: () -> Unit
) {
    var showEditDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val (badgeColor, badgeIcon) = statusVisual(parcel.stage, parcel.eta.timingStatus)
    val badgeText = if (parcel.stage.isTerminal) parcel.stage.displayLabel else parcel.eta.timingStatus.displayLabel

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = { Text(parcel.title, maxLines = 1, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    FilledTonalIconButton(
                        onClick = onBack,
                        modifier = Modifier.padding(start = 8.dp).size(38.dp)
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            modifier = Modifier.size(19.dp)
                        )
                    }
                },
                actions = {
                    FilledTonalIconButton(
                        onClick = { showEditDialog = true },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit parcel", modifier = Modifier.size(19.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    FilledTonalIconButton(
                        onClick = onRefresh,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh parcel", modifier = Modifier.size(19.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    FilledTonalIconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.padding(end = 8.dp).size(38.dp)
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete parcel", modifier = Modifier.size(19.dp))
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            item {
                // Hero gradient status card
                Card(
                    shape = RoundedCornerShape(26.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.25f)),
                    modifier = Modifier.animateContentSize()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        badgeColor.copy(alpha = 0.14f),
                                        MaterialTheme.colorScheme.surface
                                    )
                                )
                            )
                            .padding(20.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                CourierAvatar(
                                    courierId = parcel.courierId,
                                    displayName = courierLabel,
                                    size = 48.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = courierLabel,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    parcel.trackingNumber?.let {
                                        Text(
                                            text = "#$it",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                ExpressiveStatusPill(text = badgeText, color = badgeColor, icon = badgeIcon)
                            }

                            val expected = parcel.effectiveExpectedDate
                            Column {
                                Text(
                                    text = when {
                                        parcel.stage == ShipmentStage.DELIVERED && parcel.actualDeliveredDate != null ->
                                            "Delivered ${Formatters.formatDate(parcel.actualDeliveredDate!!)}"
                                        expected != null -> "Expected ${Formatters.formatDate(expected)}"
                                        else -> parcel.stage.displayLabel
                                    },
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                val window = Formatters.formatWindow(parcel.eta.earliestDate, parcel.eta.latestDate)
                                if (!parcel.stage.isTerminal && window != null) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "Window: $window  •  ${parcel.eta.confidence.displayLabel} confidence",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            ParcelRouteFlowBar(
                                route = parcel.eta.routeProgress,
                                stage = parcel.stage,
                                accentColor = badgeColor
                            )
                        }
                    }
                }
            }

            if (parcel.eta.reasons.isNotEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Why this estimate",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            parcel.eta.reasons.forEach { reason ->
                                Text(
                                    text = "• ${Formatters.describeReason(reason)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        if (parcel.trackingUrl.startsWith("https://")) {
                            Button(
                                onClick = { onOpenUrl(parcel.trackingUrl) },
                                shape = RoundedCornerShape(16.dp),
                                contentPadding = PaddingValues(vertical = 13.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Open link", fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (!parcel.stage.isTerminal) {
                            FilledTonalButton(
                                onClick = { onMarkStage(ShipmentStage.DELIVERED) },
                                shape = RoundedCornerShape(16.dp),
                                contentPadding = PaddingValues(vertical = 13.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Delivered", fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            FilledTonalButton(
                                onClick = { onMarkStage(ShipmentStage.IN_TRANSIT) },
                                shape = RoundedCornerShape(16.dp),
                                contentPadding = PaddingValues(vertical = 13.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Move to In Transit", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    if (!parcel.stage.isTerminal) {
                        TextButton(
                            onClick = { onMarkStage(ShipmentStage.CANCELLED) },
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        ) {
                            Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Mark as Cancelled")
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Tracking timeline",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (parcel.events.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No carrier scan events yet. Pull to refresh, add a courier API token in Settings, or open the tracking link directly.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                itemsIndexed(parcel.events, key = { _, ev -> ev.id }) { index, ev ->
                    val isLatest = index == 0
                    val isLast = index == parcel.events.lastIndex
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.width(24.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 14.dp)
                                    .size(if (isLatest) 12.dp else 9.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isLatest) badgeColor else MaterialTheme.colorScheme.outlineVariant
                                    )
                            )
                            if (!isLast) {
                                Box(
                                    modifier = Modifier
                                        .width(2.dp)
                                        .height(44.dp)
                                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                                Text(
                                    text = ev.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isLatest) FontWeight.Bold else FontWeight.Medium
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = listOfNotNull(
                                        ev.location?.label,
                                        Formatters.formatRelativeTime(ev.occurredAt)
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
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
            text = { Text("This removes \"${parcel.title}\" and its local tracking history from your device.") },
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
