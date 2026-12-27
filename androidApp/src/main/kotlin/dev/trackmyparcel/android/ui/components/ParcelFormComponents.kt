package dev.trackmyparcel.android.ui.components

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.trackmyparcel.android.ocr.ScreenshotTextExtractor
import dev.trackmyparcel.android.ui.theme.AppPalette
import dev.trackmyparcel.core.model.CourierId
import dev.trackmyparcel.core.model.ShipmentStage
import dev.trackmyparcel.core.parser.CourierRule
import kotlinx.coroutines.launch
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime

/**
 * Opens Android's zero-permission Photo Picker, runs on-device ML Kit OCR via [ScreenshotTextExtractor],
 * and delivers the extracted text to [onTextExtracted] so callers can reuse `DefaultTrackingLinkParser`.
 */
@Composable
fun ScanScreenshotButton(
    onTextExtracted: (String) -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Scan screenshot",
    textExtractor: suspend (Context, Uri) -> Result<String> = ScreenshotTextExtractor::extractText
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isScanning by remember { mutableStateOf(false) }

    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isScanning = true
        scope.launch {
            val result = textExtractor(context, uri)
            isScanning = false
            result.onSuccess { text ->
                if (text.isBlank()) {
                    onError("Couldn't read any text from that image — try a clearer order screenshot.")
                } else {
                    onTextExtracted(text)
                }
            }.onFailure { err ->
                onError(
                    err.localizedMessage?.takeIf { it.isNotBlank() }
                        ?.let { "Couldn't scan image: $it" }
                        ?: "Couldn't scan that image — please try again."
                )
            }
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(Color(0xFF6C7CFF).copy(alpha = 0.16f))
            .border(1.dp, Color(0xFF93C5FD).copy(alpha = 0.32f), RoundedCornerShape(999.dp))
            .clickable(enabled = !isScanning) {
                pickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            .padding(horizontal = 16.dp)
    ) {
        if (isScanning) {
            CircularProgressIndicator(
                color = Color(0xFFBFDBFE),
                strokeWidth = 2.dp,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Reading screenshot...",
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.5.sp),
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.ImageSearch,
                contentDescription = null,
                tint = Color(0xFFBFDBFE),
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.5.sp),
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}

/** Shared dark-glass date picker tile used by both AddParcelSheet and EditParcelBottomSheet. */
@Composable
fun DatePickerTile(
    label: String,
    valueText: String,
    hasValue: Boolean,
    onClick: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = Color.White.copy(alpha = 0.58f)
            )
            if (hasValue) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear $label",
                    tint = Color.White.copy(alpha = 0.65f),
                    modifier = Modifier
                        .size(14.dp)
                        .clickable(onClick = onClear)
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.CalendarToday,
                    contentDescription = null,
                    tint = Color(0xFFAEB8FF),
                    modifier = Modifier.size(13.dp)
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = valueText,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
            fontWeight = FontWeight.SemiBold,
            color = if (hasValue) Color.White else Color.White.copy(alpha = 0.72f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Single shared Material 3 DatePickerDialog converting UTC millis cleanly to [LocalDate]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParcelDatePickerDialog(
    initialDate: LocalDate?,
    onSelect: (LocalDate) -> Unit,
    onDismiss: () -> Unit
) {
    val initialMillis = initialDate?.atStartOfDayIn(TimeZone.UTC)?.toEpochMilliseconds()
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                pickerState.selectedDateMillis?.let { millis ->
                    val date = Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.UTC).date
                    onSelect(date)
                }
                onDismiss()
            }) {
                Text("Set")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    ) {
        DatePicker(state = pickerState)
    }
}

/**
 * Shared delivery-company selector: pick any courier/store from [courierRules] or choose "Other"
 * to type a custom company name.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeliveryCompanySelector(
    courierRules: List<CourierRule>,
    selectedCourierId: CourierId,
    customCompanyName: String,
    onSelectCourier: (CourierId, String) -> Unit,
    onCustomCompanyNameChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showPicker by remember { mutableStateOf(false) }
    val isOther = selectedCourierId == CourierId.GENERIC
    val displayLabel = remember(selectedCourierId, customCompanyName, courierRules) {
        if (isOther) {
            customCompanyName.ifBlank { "Other (custom)" }
        } else {
            courierRules.firstOrNull { it.id == selectedCourierId.value }?.displayName
                ?: selectedCourierId.value.replaceFirstChar { it.uppercase() }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Color.White.copy(alpha = 0.06f))
                .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(18.dp))
                .clickable { showPicker = true }
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            CourierLogoBadge(
                courierId = selectedCourierId,
                canonicalUrl = null,
                fallbackIcon = Icons.Rounded.LocalShipping,
                size = 30.dp,
                cornerRadius = 10.dp,
                fallbackContainerColor = Color(0xFF6C7CFF).copy(alpha = 0.22f),
                fallbackTint = Color(0xFFAEB8FF)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Delivery company",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = Color.White.copy(alpha = 0.58f)
                )
                Text(
                    text = displayLabel,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Choose company",
                tint = Color.White.copy(alpha = 0.65f)
            )
        }

        AnimatedVisibility(visible = isOther) {
            OutlinedTextField(
                value = customCompanyName,
                onValueChange = onCustomCompanyNameChange,
                label = { Text("Custom company / store name") },
                placeholder = { Text("e.g., Blue Tokai, Local Courier") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = Color.White.copy(alpha = 0.06f),
                    focusedContainerColor = Color.White.copy(alpha = 0.09f),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.1f),
                    focusedBorderColor = AppPalette.BrandVioletLight,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showPicker) {
        var search by remember { mutableStateOf("") }
        val filtered = remember(search, courierRules) {
            val q = search.trim().lowercase()
            courierRules.filter { q.isEmpty() || it.displayName.lowercase().contains(q) || it.id.contains(q) }
                .sortedBy { it.displayName.lowercase() }
        }
        ModalBottomSheet(
            onDismissRequest = { showPicker = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = Color(0xFF15161F),
            contentColor = Color.White
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Delivery company",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    GlassCircleIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "Close",
                        onClick = { showPicker = false },
                        size = 34.dp
                    )
                }
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search couriers & stores...") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = Color.White.copy(alpha = 0.06f),
                        focusedContainerColor = Color.White.copy(alpha = 0.09f),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.1f),
                        focusedBorderColor = AppPalette.BrandVioletLight,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp)
                ) {
                    item(key = "other_option") {
                        CompanyRow(
                            courierId = CourierId.GENERIC,
                            name = "Other (add custom company)",
                            selected = selectedCourierId == CourierId.GENERIC,
                            onClick = {
                                onSelectCourier(CourierId.GENERIC, customCompanyName)
                                showPicker = false
                            }
                        )
                    }
                    items(filtered, key = { it.id }) { rule ->
                        val cid = CourierId(rule.id)
                        CompanyRow(
                            courierId = cid,
                            name = rule.displayName,
                            selected = selectedCourierId == cid,
                            onClick = {
                                onSelectCourier(cid, rule.displayName)
                                showPicker = false
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompanyRow(
    courierId: CourierId,
    name: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) AppPalette.BrandViolet.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.05f),
        border = BorderStroke(
            1.dp,
            if (selected) AppPalette.BrandVioletLight else Color.White.copy(alpha = 0.07f)
        ),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            CourierLogoBadge(
                courierId = courierId,
                canonicalUrl = null,
                fallbackIcon = Icons.Rounded.LocalShipping,
                size = 32.dp,
                cornerRadius = 10.dp,
                fallbackContainerColor = Color(0xFF6C7CFF).copy(alpha = 0.22f),
                fallbackTint = Color(0xFFAEB8FF)
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = Color.White,
                modifier = Modifier.weight(1f)
            )
            if (selected) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = AppPalette.Emerald, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** Compact horizontal status picker pills used in EditParcelBottomSheet. */
@Composable
fun StagePillSelector(
    selected: ShipmentStage,
    onSelect: (ShipmentStage) -> Unit,
    modifier: Modifier = Modifier
) {
    val options = listOf(
        ShipmentStage.AWAITING_UPDATE to "Ordered",
        ShipmentStage.IN_TRANSIT to "In transit",
        ShipmentStage.OUT_FOR_DELIVERY to "Out for delivery",
        ShipmentStage.DELIVERED to "Delivered",
        ShipmentStage.CANCELLED to "Cancelled"
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = modifier.fillMaxWidth()) {
        Text(
            text = "Status",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
            color = Color.White.copy(alpha = 0.58f),
            modifier = Modifier.padding(start = 4.dp)
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
        ) {
            options.forEach { (stage, label) ->
                val isSelected = selected == stage ||
                    (stage == ShipmentStage.IN_TRANSIT && selected == ShipmentStage.LABEL_CREATED) ||
                    (stage == ShipmentStage.CANCELLED && selected == ShipmentStage.RETURNED_TO_SENDER)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(36.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (isSelected) AppPalette.BrandViolet.copy(alpha = 0.28f)
                            else Color.White.copy(alpha = 0.06f)
                        )
                        .border(
                            1.dp,
                            if (isSelected) AppPalette.BrandVioletLight else Color.White.copy(alpha = 0.1f),
                            RoundedCornerShape(999.dp)
                        )
                        .clickable { onSelect(stage) }
                        .padding(horizontal = 14.dp)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) Color.White else Color.White.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}
