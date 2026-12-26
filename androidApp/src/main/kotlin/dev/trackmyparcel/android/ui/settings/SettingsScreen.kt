package dev.trackmyparcel.android.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import dev.trackmyparcel.android.settings.AppSettings
import dev.trackmyparcel.android.settings.ThemeMode
import dev.trackmyparcel.android.ui.theme.supportsDynamicColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    hasNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onUpdateSettings: ((AppSettings) -> AppSettings) -> Unit,
    onSaveApiKey: (providerId: String, value: String) -> Unit,
    getApiKey: (providerId: String) -> String,
    onExportClick: () -> Unit,
    onImportClick: () -> Unit,
    onClearAll: () -> Unit,
    onBack: () -> Unit
) {
    var shiprocketToken by remember { mutableStateOf(getApiKey("shiprocket")) }
    var showClearConfirm by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Appearance", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.themeMode == mode,
                        onClick = { onUpdateSettings { it.copy(themeMode = mode) } },
                        label = { Text(mode.label) }
                    )
                }
            }
            if (supportsDynamicColor()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Material You dynamic color", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Match colors from your wallpaper (Android 12+)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.useDynamicColor,
                        onCheckedChange = { checked -> onUpdateSettings { it.copy(useDynamicColor = checked) } }
                    )
                }
            } else {
                Text(
                    "Using TrackMyParcel Material 3 palette (dynamic wallpaper colors require Android 12+).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider()
            Text("Background sync interval", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "Off", 6 to "6h", 12 to "12h", 24 to "24h").forEach { (hours, label) ->
                    FilterChip(
                        selected = settings.syncIntervalHours == hours,
                        onClick = { onUpdateSettings { it.copy(syncIntervalHours = hours) } },
                        label = { Text(label) }
                    )
                }
            }

            HorizontalDivider()
            Text("Notifications", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)

            if (!hasNotificationPermission) {
                OutlinedButton(onClick = onRequestNotificationPermission, modifier = Modifier.fillMaxWidth()) {
                    Text("Allow notifications for today's deliveries")
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Delivering today alerts", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Daily morning check (works offline)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.notifyDeliveringToday,
                    onCheckedChange = { checked -> onUpdateSettings { it.copy(notifyDeliveringToday = checked) } }
                )
            }

            HorizontalDivider()
            Text("Optional BYOK API token", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "Stored encrypted on-device with Android Keystore. Shiprocket's official tracking API requires a Bearer token; leave empty to use manual tracking or open links in your browser.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = shiprocketToken,
                onValueChange = { shiprocketToken = it },
                label = { Text("Shiprocket Bearer token") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(onClick = { onSaveApiKey("shiprocket", shiprocketToken) }) {
                Text("Save Shiprocket token")
            }

            HorizontalDivider()
            Text("Data & backup", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onExportClick, modifier = Modifier.weight(1f)) { Text("Export JSON") }
                OutlinedButton(onClick = onImportClick, modifier = Modifier.weight(1f)) { Text("Import JSON") }
            }
            TextButton(onClick = { showClearConfirm = true }) {
                Text("Clear all local parcels", color = MaterialTheme.colorScheme.error)
            }

            HorizontalDivider()
            Text(
                text = "TrackMyParcel v1.0.0 • MIT License\nLocal-first, no telemetry, no SMS or location permissions.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear all data?") },
            text = { Text("This deletes every parcel and event stored on this device.") },
            confirmButton = {
                TextButton(onClick = {
                    showClearConfirm = false
                    onClearAll()
                }) { Text("Delete all") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
            }
        )
    }
}
