package dev.trackmyparcel.android.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.trackmyparcel.android.settings.AppSettings
import dev.trackmyparcel.android.settings.ThemeMode
import dev.trackmyparcel.android.ui.theme.StatusColors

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
    var showApiKeys by remember { mutableStateOf(false) }
    var shiprocketToken by remember { mutableStateOf(getApiKey("shiprocket")) }
    var delhiveryToken by remember { mutableStateOf(getApiKey("delhivery")) }
    var upsToken by remember { mutableStateOf(getApiKey("ups")) }
    var uspsToken by remember { mutableStateOf(getApiKey("usps")) }
    var blueDartCreds by remember { mutableStateOf(getApiKey("bluedart")) }
    var showClearConfirm by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = { Text("Settings", fontWeight = FontWeight.Bold) },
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
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SettingsCard(
                title = "Appearance",
                icon = Icons.Rounded.Palette,
                accent = MaterialTheme.colorScheme.primary
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onUpdateSettings { it.copy(themeMode = mode) } },
                            shape = RoundedCornerShape(12.dp),
                            label = { Text(mode.label) }
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Material You dynamic color", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Match colors from your wallpaper",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.useDynamicColor,
                        onCheckedChange = { checked -> onUpdateSettings { it.copy(useDynamicColor = checked) } }
                    )
                }
            }

            SettingsCard(
                title = "Background sync",
                icon = Icons.Rounded.Sync,
                accent = StatusColors.OnTrack
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "Off", 6 to "6h", 12 to "12h", 24 to "24h").forEach { (hours, label) ->
                        FilterChip(
                            selected = settings.syncIntervalHours == hours,
                            onClick = { onUpdateSettings { it.copy(syncIntervalHours = hours) } },
                            shape = RoundedCornerShape(12.dp),
                            label = { Text(label) }
                        )
                    }
                }
            }

            SettingsCard(
                title = "Notifications",
                icon = Icons.Rounded.Notifications,
                accent = StatusColors.ArrivingToday
            ) {
                if (!hasNotificationPermission) {
                    FilledTonalButton(
                        onClick = onRequestNotificationPermission,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Allow notifications") }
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
            }

            SettingsCard(
                title = "Courier API tokens (BYOK)",
                icon = Icons.Rounded.Key,
                accent = StatusColors.LikelyLate
            ) {
                Text(
                    "Encrypted on-device with Android Keystore. India Post has no public self-service API.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilledTonalButton(
                    onClick = { showApiKeys = !showApiKeys },
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(if (showApiKeys) "Hide tokens" else "Configure courier tokens (5)")
                }
                AnimatedVisibility(
                    visible = showApiKeys,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CourierKeyField("Shiprocket Bearer token", shiprocketToken, { shiprocketToken = it }) {
                            onSaveApiKey("shiprocket", shiprocketToken)
                        }
                        CourierKeyField("Delhivery API Token", delhiveryToken, { delhiveryToken = it }) {
                            onSaveApiKey("delhivery", delhiveryToken)
                        }
                        CourierKeyField("UPS OAuth Bearer token", upsToken, { upsToken = it }) {
                            onSaveApiKey("ups", upsToken)
                        }
                        CourierKeyField("USPS v3 OAuth Bearer token", uspsToken, { uspsToken = it }) {
                            onSaveApiKey("usps", uspsToken)
                        }
                        CourierKeyField("Blue Dart (jwt|loginId|licenceKey)", blueDartCreds, { blueDartCreds = it }) {
                            onSaveApiKey("bluedart", blueDartCreds)
                        }
                    }
                }
            }

            SettingsCard(
                title = "Data & privacy",
                icon = Icons.Rounded.Backup,
                accent = StatusColors.Delivered
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    FilledTonalButton(
                        onClick = onExportClick,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) { Text("Export JSON") }
                    FilledTonalButton(
                        onClick = onImportClick,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) { Text("Import JSON") }
                }
                TextButton(onClick = { showClearConfirm = true }) {
                    Text("Clear all local parcels", color = MaterialTheme.colorScheme.error)
                }
            }

            Text(
                text = "TrackMyParcel v1.0.0  •  Android 14+  •  MIT License\nLocal-first • Zero telemetry • Zero sensitive permissions",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            shape = RoundedCornerShape(26.dp),
            title = { Text("Clear all data?", fontWeight = FontWeight.Bold) },
            text = { Text("This deletes every parcel and event stored on this device.") },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirm = false
                        onClearAll()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Delete all") }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: ImageVector,
    accent: Color,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f))
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            content()
        }
    }
}

@Composable
private fun CourierKeyField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    onSave: () -> Unit
) {
    val connected = value.isNotBlank()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (connected) StatusColors.Delivered else MaterialTheme.colorScheme.outlineVariant)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (connected) "Configured" else "Not set",
                style = MaterialTheme.typography.labelSmall,
                color = if (connected) StatusColors.Delivered else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )
        FilledTonalButton(onClick = onSave, shape = RoundedCornerShape(12.dp)) {
            Text("Save")
        }
    }
}
