package dev.trackmyparcel.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.trackmyparcel.android.ui.theme.StatusColors
import dev.trackmyparcel.core.model.CourierId
import dev.trackmyparcel.core.model.ShipmentStage
import dev.trackmyparcel.core.model.TimingStatus

/**
 * Single owner for courier monogram colors & initials across cards, sheets, and detail views.
 */
data class CourierVisual(val initials: String, val startColor: Color, val endColor: Color)

fun courierVisual(courierId: CourierId, displayName: String): CourierVisual = when (courierId.value.lowercase()) {
    "shiprocket" -> CourierVisual("SR", Color(0xFF7C3AED), Color(0xFF4F46E5))
    "delhivery" -> CourierVisual("DL", Color(0xFFEF4444), Color(0xFFB91C1C))
    "bluedart" -> CourierVisual("BD", Color(0xFF2563EB), Color(0xFF1D4ED8))
    "indiapost" -> CourierVisual("IP", Color(0xFFDC2626), Color(0xFFF59E0B))
    "ekart" -> CourierVisual("EK", Color(0xFF0EA5E9), Color(0xFF2563EB))
    "dtdc" -> CourierVisual("DT", Color(0xFF1E3A8A), Color(0xFF3B82F6))
    "ups" -> CourierVisual("UP", Color(0xFFD97706), Color(0xFF78350F))
    "usps" -> CourierVisual("US", Color(0xFF1E40AF), Color(0xFF3730A3))
    "fedex" -> CourierVisual("FX", Color(0xFF6D28D9), Color(0xFFEA580C))
    "dhl" -> CourierVisual("DH", Color(0xFFF59E0B), Color(0xFFDC2626))
    "amazon" -> CourierVisual("AZ", Color(0xFFF97316), Color(0xFF1E293B))
    "flipkart" -> CourierVisual("FK", Color(0xFF2563EB), Color(0xFFFACC15))
    "shopify" -> CourierVisual("SH", Color(0xFF10B981), Color(0xFF047857))
    else -> {
        val initials = displayName.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifEmpty { "PX" }
        CourierVisual(initials, Color(0xFF6366F1), Color(0xFF3B82F6))
    }
}

fun statusVisual(stage: ShipmentStage, timingStatus: TimingStatus): Pair<Color, ImageVector> = when (stage) {
    ShipmentStage.DELIVERED -> StatusColors.Delivered to Icons.Rounded.CheckCircle
    ShipmentStage.CANCELLED, ShipmentStage.RETURNED_TO_SENDER -> StatusColors.Cancelled to Icons.Rounded.Cancel
    ShipmentStage.OUT_FOR_DELIVERY -> StatusColors.ArrivingToday to Icons.Rounded.LocalShipping
    ShipmentStage.EXCEPTION, ShipmentStage.DELIVERY_ATTEMPT_FAILED -> StatusColors.Delayed to Icons.Rounded.WarningAmber
    else -> when (timingStatus) {
        TimingStatus.ARRIVING_TODAY -> StatusColors.ArrivingToday to Icons.Rounded.Today
        TimingStatus.LIKELY_EARLY -> StatusColors.Early to Icons.Rounded.RocketLaunch
        TimingStatus.LIKELY_LATE -> StatusColors.LikelyLate to Icons.Rounded.Schedule
        TimingStatus.DELAYED -> StatusColors.Delayed to Icons.Rounded.WarningAmber
        else -> StatusColors.OnTrack to Icons.Rounded.LocalShipping
    }
}

@Composable
fun CourierAvatar(
    courierId: CourierId,
    displayName: String,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val visual = courierVisual(courierId, displayName)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.linearGradient(colors = listOf(visual.startColor, visual.endColor))
            )
    ) {
        Text(
            text = visual.initials,
            color = Color.White,
            style = if (size >= 48.dp) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun ExpressiveStatusPill(
    text: String,
    color: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(999.dp),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = text,
                color = color,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
