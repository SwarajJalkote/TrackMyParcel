package dev.trackmyparcel.android.ui.settings

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.trackmyparcel.android.settings.AppSettings
import dev.trackmyparcel.android.settings.ThemeMode
import dev.trackmyparcel.android.ui.components.GlassCircleIconButton
import dev.trackmyparcel.android.ui.components.GradientPrimaryButton
import dev.trackmyparcel.android.ui.theme.AppPalette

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
    onClearDelivered: () -> Unit,
    onClearAll: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val versionName = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull() ?: "1.1.0"
    }

    var showIntervalSheet by remember { mutableStateOf(false) }
    var showAlertTimeSheet by remember { mutableStateOf(false) }
    var showThemeSheet by remember { mutableStateOf(false) }
    var showDestDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showApiKeys by remember { mutableStateOf(false) }
    var showClearDeliveredConfirm by remember { mutableStateOf(false) }
    var showClearAllConfirm by remember { mutableStateOf(false) }

    var shiprocketToken by remember { mutableStateOf(getApiKey("shiprocket")) }
    var delhiveryToken by remember { mutableStateOf(getApiKey("delhivery")) }
    var upsToken by remember { mutableStateOf(getApiKey("ups")) }
    var uspsToken by remember { mutableStateOf(getApiKey("usps")) }
    var blueDartCreds by remember { mutableStateOf(getApiKey("bluedart")) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp)
    ) {
        // Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            GlassCircleIconButton(
                icon = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                onClick = onBack
            )
            Box(contentAlignment = Alignment.Center, modifier = Modifier.weight(1f).padding(end = 40.dp)) {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        // TRACKING
        SectionHeader("TRACKING")
        GroupedSettingsCard {
            SettingsToggleRow(
                icon = Icons.Rounded.Refresh,
                iconBg = Color(0xFF1D3557),
                iconTint = Color(0xFF60A5FA),
                title = "Auto-refresh",
                checked = settings.autoRefreshEnabled,
                onCheckedChange = { checked -> onUpdateSettings { it.copy(autoRefreshEnabled = checked) } }
            )
            RowDivider()
            SettingsNavRow(
                icon = Icons.Rounded.Schedule,
                iconBg = Color(0xFF332757),
                iconTint = Color(0xFFA78BFA),
                title = "Check every",
                value = "${settings.syncIntervalHours} hour${if (settings.syncIntervalHours == 1) "" else "s"}",
                onClick = { showIntervalSheet = true }
            )
        }

        // NOTIFICATIONS
        SectionHeader("NOTIFICATIONS")
        GroupedSettingsCard {
            if (!hasNotificationPermission) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onRequestNotificationPermission)
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    IconTile(Icons.Rounded.Warning, Color(0xFF423110), AppPalette.WarningYellow)
                    Spacer(Modifier.width(14.dp))
                    Text("Allow notification permission", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                RowDivider()
            }
            SettingsToggleRow(
                icon = Icons.Rounded.LocalShipping,
                iconBg = Color(0xFF282A5A),
                iconTint = Color(0xFF9399FF),
                title = "Arriving today",
                checked = settings.notifyDeliveringToday,
                onCheckedChange = { checked -> onUpdateSettings { it.copy(notifyDeliveringToday = checked) } }
            )
            RowDivider()
            SettingsNavRow(
                icon = Icons.Rounded.Alarm,
                iconBg = Color(0xFF20344A),
                iconTint = Color(0xFF38BDF8),
                title = "Daily check time",
                value = formatTimeLabel(
                    hour = settings.morningAlertHour,
                    minute = settings.morningAlertMinute,
                    is24Hour = DateFormat.is24HourFormat(context)
                ),
                onClick = { showAlertTimeSheet = true }
            )
            RowDivider()
            SettingsToggleRow(
                icon = Icons.Rounded.Warning,
                iconBg = Color(0xFF3E3012),
                iconTint = AppPalette.WarningYellow,
                title = "Delays & fetch errors",
                checked = settings.notifyDelaysAndErrors,
                onCheckedChange = { checked -> onUpdateSettings { it.copy(notifyDelaysAndErrors = checked) } }
            )
            RowDivider()
            SettingsToggleRow(
                icon = Icons.Rounded.Check,
                iconBg = Color(0xFF133A2E),
                iconTint = AppPalette.Emerald,
                title = "Delivered",
                checked = settings.notifyDelivered,
                onCheckedChange = { checked -> onUpdateSettings { it.copy(notifyDelivered = checked) } }
            )
        }

        // GENERAL
        SectionHeader("GENERAL")
        GroupedSettingsCard {
            SettingsNavRow(
                icon = Icons.Rounded.LocationOn,
                iconBg = Color(0xFF47202C),
                iconTint = Color(0xFFFB7185),
                title = "Default destination",
                value = settings.defaultDestination.ifBlank { "Not set" },
                onClick = { showDestDialog = true }
            )
            RowDivider()
            SettingsNavRow(
                icon = Icons.Rounded.Palette,
                iconBg = Color(0xFF2E2656),
                iconTint = Color(0xFFB794F4),
                title = "Theme",
                value = if (settings.useDynamicColor) "${settings.themeMode.label} · You" else settings.themeMode.label,
                onClick = { showThemeSheet = true }
            )
            RowDivider()
            SettingsNavRow(
                icon = Icons.Rounded.Key,
                iconBg = Color(0xFF3B2E16),
                iconTint = Color(0xFFFBBF24),
                title = "Courier API tokens",
                value = "5 BYOK",
                onClick = { showApiKeys = !showApiKeys }
            )
            AnimatedVisibility(
                visible = showApiKeys,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    CourierTokenRow("Shiprocket Bearer", shiprocketToken, { shiprocketToken = it }) {
                        onSaveApiKey("shiprocket", shiprocketToken)
                    }
                    CourierTokenRow("Delhivery Token", delhiveryToken, { delhiveryToken = it }) {
                        onSaveApiKey("delhivery", delhiveryToken)
                    }
                    CourierTokenRow("UPS OAuth Bearer", upsToken, { upsToken = it }) {
                        onSaveApiKey("ups", upsToken)
                    }
                    CourierTokenRow("USPS v3 Bearer", uspsToken, { uspsToken = it }) {
                        onSaveApiKey("usps", uspsToken)
                    }
                    CourierTokenRow("Blue Dart (jwt|id|key)", blueDartCreds, { blueDartCreds = it }) {
                        onSaveApiKey("bluedart", blueDartCreds)
                    }
                }
            }
            RowDivider()
            SettingsNavRow(
                icon = Icons.Rounded.Archive,
                iconBg = Color(0xFF282936),
                iconTint = Color(0xFFC5C7D6),
                title = "Clear delivered",
                onClick = { showClearDeliveredConfirm = true }
            )
            RowDivider()
            SettingsNavRow(
                icon = Icons.Rounded.Info,
                iconBg = Color(0xFF282936),
                iconTint = Color(0xFFC5C7D6),
                title = "About",
                value = "v$versionName",
                onClick = { showAboutDialog = true }
            )
        }

        // DATA & BACKUP — matches the grouped card design strategy
        SectionHeader("DATA & BACKUP")
        GroupedSettingsCard {
            SettingsActionRow(
                icon = Icons.Rounded.Upload,
                iconBg = Color(0xFF133A2E),
                iconTint = AppPalette.Emerald,
                title = "Export JSON backup",
                subtitle = "Save parcels & history to a file",
                onClick = onExportClick
            )
            RowDivider()
            SettingsActionRow(
                icon = Icons.Rounded.Download,
                iconBg = Color(0xFF1D3557),
                iconTint = Color(0xFF60A5FA),
                title = "Import JSON backup",
                subtitle = "Restore parcels from a backup file",
                onClick = onImportClick
            )
            RowDivider()
            SettingsActionRow(
                icon = Icons.Rounded.DeleteOutline,
                iconBg = Color(0xFF471F28),
                iconTint = Color(0xFFFDA4AF),
                title = "Clear all local data",
                subtitle = "Remove every parcel stored on this device",
                titleColor = Color(0xFFFDA4AF),
                onClick = { showClearAllConfirm = true }
            )
        }
    }

    // Custom dark glass Check-every sheet
    if (showIntervalSheet) {
        ModalBottomSheet(
            onDismissRequest = { showIntervalSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = Color(0xFF15161F),
            contentColor = Color.White
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp)
            ) {
                SheetHeader("Check every") { showIntervalSheet = false }
                listOf(1, 6, 12, 24).forEach { hrs ->
                    val label = "$hrs hour${if (hrs == 1) "" else "s"}"
                    val subtitle = if (hrs == 24) "Recommended · saves battery" else null
                    OptionSheetRow(
                        icon = Icons.Rounded.Schedule,
                        title = label,
                        subtitle = subtitle,
                        selected = settings.syncIntervalHours == hrs,
                        onClick = {
                            onUpdateSettings { it.copy(syncIntervalHours = hrs) }
                            showIntervalSheet = false
                        }
                    )
                }
            }
        }
    }

    // Custom dark glass Daily check time sheet
    if (showAlertTimeSheet) {
        val timePickerState = rememberTimePickerState(
            initialHour = settings.morningAlertHour,
            initialMinute = settings.morningAlertMinute,
            is24Hour = DateFormat.is24HourFormat(context)
        )
        ModalBottomSheet(
            onDismissRequest = { showAlertTimeSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = Color(0xFF15161F),
            contentColor = Color.White
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp)
            ) {
                SheetHeader("Daily check time") { showAlertTimeSheet = false }
                TimePicker(
                    state = timePickerState,
                    colors = TimePickerDefaults.colors(
                        clockDialColor = Color.White.copy(alpha = 0.06f),
                        selectorColor = AppPalette.BrandViolet,
                        containerColor = Color(0xFF15161F),
                        periodSelectorBorderColor = Color.White.copy(alpha = 0.14f),
                        periodSelectorSelectedContainerColor = AppPalette.BrandViolet.copy(alpha = 0.35f),
                        periodSelectorSelectedContentColor = Color.White,
                        periodSelectorUnselectedContentColor = Color.White.copy(alpha = 0.7f),
                        timeSelectorSelectedContainerColor = AppPalette.BrandViolet.copy(alpha = 0.35f),
                        timeSelectorUnselectedContainerColor = Color.White.copy(alpha = 0.06f),
                        timeSelectorSelectedContentColor = Color.White,
                        timeSelectorUnselectedContentColor = Color.White.copy(alpha = 0.8f),
                        clockDialSelectedContentColor = Color.White,
                        clockDialUnselectedContentColor = Color.White.copy(alpha = 0.8f)
                    )
                )
                GradientPrimaryButton(
                    text = "Save time",
                    onClick = {
                        onUpdateSettings {
                            it.copy(
                                morningAlertHour = timePickerState.hour,
                                morningAlertMinute = timePickerState.minute
                            )
                        }
                        showAlertTimeSheet = false
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    // Custom dark glass Theme sheet matching app design strategy
    if (showThemeSheet) {
        ModalBottomSheet(
            onDismissRequest = { showThemeSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = Color(0xFF15161F),
            contentColor = Color.White
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp)
            ) {
                SheetHeader("Appearance") { showThemeSheet = false }
                ThemeMode.entries.forEach { mode ->
                    val (icon, sub) = when (mode) {
                        ThemeMode.DARK -> Icons.Rounded.DarkMode to "Obsidian-indigo look (default)"
                        ThemeMode.LIGHT -> Icons.Rounded.LightMode to "Crisp bright surface"
                        ThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto to "Follows device setting"
                    }
                    OptionSheetRow(
                        icon = icon,
                        title = mode.label,
                        subtitle = sub,
                        selected = settings.themeMode == mode,
                        onClick = {
                            onUpdateSettings { it.copy(themeMode = mode) }
                        }
                    )
                }
                Spacer(Modifier.height(2.dp))
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color.White.copy(alpha = 0.06f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Material You dynamic color", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = Color.White)
                            Text("Adapt accents to your wallpaper", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.55f))
                        }
                        Switch(
                            checked = settings.useDynamicColor,
                            onCheckedChange = { checked -> onUpdateSettings { it.copy(useDynamicColor = checked) } },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = AppPalette.Emerald,
                                uncheckedThumbColor = Color.White,
                                uncheckedTrackColor = Color(0xFF343547),
                                uncheckedBorderColor = Color.Transparent
                            )
                        )
                    }
                }
            }
        }
    }

    if (showDestDialog) {
        var text by remember { mutableStateOf(settings.defaultDestination) }
        AlertDialog(
            onDismissRequest = { showDestDialog = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text("Default destination", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("e.g., Pune, IN") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateSettings { it.copy(defaultDestination = text.trim()) }
                        showDestDialog = false
                    },
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showDestDialog = false }) { Text("Cancel") } }
        )
    }

    if (showClearDeliveredConfirm) {
        AlertDialog(
            onDismissRequest = { showClearDeliveredConfirm = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text("Clear delivered parcels?", fontWeight = FontWeight.Bold) },
            text = { Text("Removes all delivered parcels from your archive.") },
            confirmButton = {
                Button(
                    onClick = {
                        showClearDeliveredConfirm = false
                        onClearDelivered()
                    },
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Clear") }
            },
            dismissButton = { TextButton(onClick = { showClearDeliveredConfirm = false }) { Text("Cancel") } }
        )
    }

    if (showClearAllConfirm) {
        AlertDialog(
            onDismissRequest = { showClearAllConfirm = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text("Clear all data?", fontWeight = FontWeight.Bold) },
            text = { Text("Deletes every parcel and event stored locally.") },
            confirmButton = {
                Button(
                    onClick = {
                        showClearAllConfirm = false
                        onClearAll()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Delete all") }
            },
            dismissButton = { TextButton(onClick = { showClearAllConfirm = false }) { Text("Cancel") } }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text("Track My Parcel v$versionName", fontWeight = FontWeight.Bold) },
            text = { Text("Open-source (MIT) • Local-first • Android 14+\n\nNo accounts, no telemetry, no SMS/location permissions. Optional courier API keys are encrypted with Android Keystore.") },
            confirmButton = { TextButton(onClick = { showAboutDialog = false }) { Text("Close") } }
        )
    }
}

@Composable
private fun SheetHeader(title: String, onClose: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color.White)
        GlassCircleIconButton(Icons.Rounded.Close, contentDescription = "Close", onClick = onClose, size = 34.dp)
    }
}

@Composable
private fun OptionSheetRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (selected) AppPalette.BrandViolet.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.05f),
        border = BorderStroke(
            1.dp,
            if (selected) AppPalette.BrandVioletLight else Color.White.copy(alpha = 0.08f)
        ),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (selected) AppPalette.BrandViolet.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.08f))
            ) {
                Icon(icon, contentDescription = null, tint = if (selected) Color.White else Color.White.copy(alpha = 0.72f), modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = Color.White)
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.55f))
                }
            }
            if (selected) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = AppPalette.Emerald, modifier = Modifier.size(21.dp))
            }
        }
    }
}

internal fun formatTimeLabel(hour: Int, minute: Int, is24Hour: Boolean): String {
    val mm = minute.toString().padStart(2, '0')
    return if (is24Hour) {
        "${hour.toString().padStart(2, '0')}:$mm"
    } else {
        val period = if (hour < 12) "AM" else "PM"
        val displayHour = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        "$displayHour:$mm $period"
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.1.sp, fontSize = 12.sp),
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 32.dp, top = 18.dp, bottom = 8.dp)
    )
}

@Composable
private fun GroupedSettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
    ) {
        Column(content = content)
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
        modifier = Modifier.padding(start = 66.dp)
    )
}

@Composable
private fun IconTile(icon: ImageVector, bg: Color, tint: Color) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(bg)
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        IconTile(icon, iconBg, iconTint)
        Spacer(Modifier.width(14.dp))
        Text(text = title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = AppPalette.Emerald,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = Color(0xFF343547),
                uncheckedBorderColor = Color.Transparent
            )
        )
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    value: String? = null,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 13.dp)
    ) {
        IconTile(icon, iconBg, iconTint)
        Spacer(Modifier.width(14.dp))
        Text(text = title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (value != null) {
            Text(text = value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(4.dp))
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        IconTile(icon, iconBg, iconTint)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = titleColor)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun CourierTokenRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    onSave: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onSave) { Text("Save") }
    }
}
