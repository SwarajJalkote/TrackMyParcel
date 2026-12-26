package dev.trackmyparcel.android.ui.detail

import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.trackmyparcel.android.ui.Formatters
import dev.trackmyparcel.android.ui.components.ParcelRouteFlowBar
import dev.trackmyparcel.android.ui.home.StatusPill
import dev.trackmyparcel.android.ui.theme.StatusColors
import dev.trackmyparcel.core.model.Parcel
import dev.trackmyparcel.core.model.ShipmentStage
import dev.trackmyparcel.core.model.TimingStatus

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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(parcel.title, maxLines = 1) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showEditDialog = true }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit parcel")
                    }
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh parcel")
                    }
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete parcel")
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
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.animateContentSize()
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = listOfNotNull(courierLabel, parcel.trackingNumber).joinToString(" • "),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            StatusPill(
                                text = if (parcel.stage.isTerminal) parcel.stage.displayLabel else parcel.eta.timingStatus.displayLabel,
                                color = badgeColor
                            )
                        }

                        val expected = parcel.effectiveExpectedDate
                        Text(
                            text = when {
                                parcel.stage == ShipmentStage.DELIVERED && parcel.actualDeliveredDate != null ->
                                    "Delivered ${Formatters.formatDate(parcel.actualDeliveredDate!!)}"
                                expected != null -> "Expected ${Formatters.formatDate(expected)}"
                                else -> parcel.stage.displayLabel
                            },
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )

                        val window = Formatters.formatWindow(parcel.eta.earliestDate, parcel.eta.latestDate)
                        if (!parcel.stage.isTerminal && window != null) {
                            Text(
                                text = "Possible window: $window • Confidence: ${parcel.eta.confidence.displayLabel}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(Modifier.height(4.dp))
                        ParcelRouteFlowBar(
                            route = parcel.eta.routeProgress,
                            stage = parcel.stage,
                            accentColor = badgeColor
                        )

                        if (parcel.eta.reasons.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Why this estimate",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            parcel.eta.reasons.forEach { reason ->
                                Text(
                                    text = "• ${Formatters.describeReason(reason)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    if (parcel.trackingUrl.startsWith("https://")) {
                        Button(
                            onClick = { onOpenUrl(parcel.trackingUrl) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open Link")
                        }
                    }
                    if (!parcel.stage.isTerminal) {
                        OutlinedButton(
                            onClick = { onMarkStage(ShipmentStage.DELIVERED) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Delivered")
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onMarkStage(ShipmentStage.IN_TRANSIT) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Move to In Transit")
                        }
                    }
                }
                if (!parcel.stage.isTerminal) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = { onMarkStage(ShipmentStage.CANCELLED) }) {
                        Icon(Icons.Rounded.Cancel, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Mark as Cancelled")
                    }
                }
            }

            item {
                Text(
                    text = "Tracking timeline",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (parcel.events.isEmpty()) {
                item {
                    Text(
                        text = "No carrier scan events yet. Pull to refresh or open the link directly.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(parcel.events, key = { it.id }) { ev ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .padding(top = 6.dp)
                                .size(10.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(ev.description, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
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

    if (showEditDialog) {
        var title by remember { mutableStateOf(parcel.title) }
        var dest by remember { mutableStateOf(parcel.destination?.label.orEmpty()) }
        var etaOverride by remember { mutableStateOf(parcel.userExpectedDateOverride?.toString().orEmpty()) }
        var notes by remember { mutableStateOf(parcel.notes.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("Edit parcel") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                    OutlinedTextField(value = dest, onValueChange = { dest = it }, label = { Text("Destination city") }, singleLine = true)
                    OutlinedTextField(value = etaOverride, onValueChange = { etaOverride = it }, label = { Text("Expected date (YYYY-MM-DD)") }, singleLine = true)
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onUpdateUserFields(title, dest, etaOverride, notes)
                    showEditDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete parcel?") },
            text = { Text("This removes \"${parcel.title}\" and its local tracking history from your device.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDelete()
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}
