package dev.trackmyparcel.android.ui.fix

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.trackmyparcel.android.ui.components.CourierLogoBadge
import dev.trackmyparcel.android.ui.components.GlassCircleIconButton
import dev.trackmyparcel.android.ui.components.GradientPrimaryButton
import dev.trackmyparcel.android.ui.theme.AppPalette
import dev.trackmyparcel.core.model.Parcel
import dev.trackmyparcel.core.model.ShipmentStage
import dev.trackmyparcel.core.model.SyncError

/**
 * Dedicated "Fix tracking" screen matching mockup 5:
 * warm warning hero -> step 1 retry -> step 2 open courier page -> step 3 manual 2x2 status picker.
 */
@Composable
fun FixTrackingScreen(
    parcel: Parcel,
    courierLabel: String,
    isClosedEcosystem: Boolean = false,
    onBack: () -> Unit,
    onRetryFetch: (newInput: String) -> Unit,
    onOpenCourierPage: (String) -> Unit,
    onSaveManualStage: (ShipmentStage) -> Unit
) {
    var trackingInput by remember(parcel.id) {
        mutableStateOf(parcel.trackingNumber ?: parcel.trackingUrl)
    }
    var selectedStage by remember(parcel.id) {
        mutableStateOf(
            when (parcel.stage) {
                ShipmentStage.OUT_FOR_DELIVERY -> ShipmentStage.OUT_FOR_DELIVERY
                ShipmentStage.DELIVERED -> ShipmentStage.DELIVERED
                ShipmentStage.CANCELLED, ShipmentStage.RETURNED_TO_SENDER -> ShipmentStage.CANCELLED
                else -> ShipmentStage.IN_TRANSIT
            }
        )
    }

    val errorReasonCode = when (val err = parcel.sync.lastError) {
        is SyncError.HttpFailure -> "HTTP ${err.code}"
        SyncError.Offline -> "Offline"
        is SyncError.RateLimited -> "Rate limited"
        is SyncError.RequiresUserAuthOrCaptcha -> "Sign-in required"
        SyncError.NotFound -> "Not found"
        else -> "Sync error"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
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
                    text = if (isClosedEcosystem) "Update tracking" else "Fix tracking",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        // Info hero (calm indigo for closed-ecosystem merchants; warm amber for fetch failures)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.linearGradient(
                        if (isClosedEcosystem) listOf(Color(0xFF1F2442), Color(0xFF141628))
                        else listOf(AppPalette.FixWarnStart, AppPalette.FixWarnEnd)
                    )
                )
                .border(
                    1.dp,
                    if (isClosedEcosystem) Color(0xFF3E4A82) else AppPalette.FixWarnBorder,
                    RoundedCornerShape(24.dp)
                )
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isClosedEcosystem) Color(0xFF6C7CFF).copy(alpha = 0.25f) else AppPalette.WarningYellow)
                    ) {
                        Icon(
                            imageVector = if (isClosedEcosystem) Icons.Rounded.Info else Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = if (isClosedEcosystem) Color(0xFFBFDBFE) else AppPalette.WarningText,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(
                            text = if (isClosedEcosystem) "Tracked in $courierLabel app" else "Couldn't auto-fetch",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Text(
                            text = if (isClosedEcosystem) "${parcel.title} · Private API / app only" else "${parcel.title} · $errorReasonCode",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.72f)
                        )
                    }
                }
                Text(
                    text = if (isClosedEcosystem) {
                        "$courierLabel manages deliveries behind their own app and private API. Open their page to check live status, update it below, or paste a third-party courier AWB (e.g., Delhivery / Shiprocket) to enable auto-tracking."
                    } else {
                        "The courier rejected our request, so the status may be out of date. Your parcel is not necessarily delayed."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f)
                )
            }
        }

        // Step 1 — Check tracking ID + Retry fetch
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(18.dp)
            ) {
                Text(
                    text = if (isClosedEcosystem) "1. Switch to a courier AWB or link" else "1. Check the tracking ID",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                OutlinedTextField(
                    value = trackingInput,
                    onValueChange = { trackingInput = it },
                    label = { Text("$courierLabel ID or link") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.65f),
                        focusedContainerColor = MaterialTheme.colorScheme.background.copy(alpha = 0.85f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                GradientPrimaryButton(
                    text = "Retry fetch",
                    leadingIcon = Icons.Rounded.Refresh,
                    enabled = trackingInput.isNotBlank(),
                    onClick = { onRetryFetch(trackingInput) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Step 2 — Open courier page
        if (parcel.trackingUrl.startsWith("https://")) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clickable { onOpenCourierPage(parcel.trackingUrl) }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(16.dp)
                ) {
                    CourierLogoBadge(
                        courierId = parcel.courierId,
                        canonicalUrl = parcel.canonicalUrl,
                        fallbackIcon = Icons.Rounded.Language,
                        size = 42.dp,
                        cornerRadius = 13.dp,
                        fallbackContainerColor = AppPalette.BrandBlue.copy(alpha = 0.16f),
                        fallbackTint = AppPalette.BrandBlue
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isClosedEcosystem) "2. Open $courierLabel page" else "2. Open courier page",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "See the latest status on $courierLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Step 3 — Update status yourself (2x2 radio grid)
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = androidx.compose.foundation.BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(18.dp)
            ) {
                Column {
                    Text(
                        text = "3. Update status yourself",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Choose one option",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    RadioStatusOption(
                        label = "In transit",
                        selected = selectedStage == ShipmentStage.IN_TRANSIT,
                        onClick = { selectedStage = ShipmentStage.IN_TRANSIT },
                        modifier = Modifier.weight(1f)
                    )
                    RadioStatusOption(
                        label = "Out for delivery",
                        selected = selectedStage == ShipmentStage.OUT_FOR_DELIVERY,
                        onClick = { selectedStage = ShipmentStage.OUT_FOR_DELIVERY },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    RadioStatusOption(
                        label = "Delivered",
                        selected = selectedStage == ShipmentStage.DELIVERED,
                        onClick = { selectedStage = ShipmentStage.DELIVERED },
                        modifier = Modifier.weight(1f)
                    )
                    RadioStatusOption(
                        label = "Cancelled",
                        selected = selectedStage == ShipmentStage.CANCELLED,
                        onClick = { selectedStage = ShipmentStage.CANCELLED },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(2.dp))
                GradientPrimaryButton(
                    text = "Save status",
                    onClick = { onSaveManualStage(selectedStage) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun RadioStatusOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (selected) AppPalette.BrandViolet.copy(alpha = 0.22f) else MaterialTheme.colorScheme.background.copy(alpha = 0.45f)
    val borderColor = if (selected) AppPalette.BrandViolet else MaterialTheme.colorScheme.outlineVariant
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.2.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(20.dp)
                .then(
                    if (selected) {
                        Modifier.clip(CircleShape).background(Color(0xFFD6D4FF))
                    } else {
                        Modifier.border(1.8.dp, MaterialTheme.colorScheme.onSurfaceVariant, CircleShape)
                    }
                )
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}
