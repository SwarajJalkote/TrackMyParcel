package dev.trackmyparcel.android.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.trackmyparcel.android.ui.theme.AppMotion
import dev.trackmyparcel.core.model.RouteProgress
import dev.trackmyparcel.core.model.ShipmentStage

/**
 * Reusable horizontal source -> current location -> destination flow bar.
 * Reads precomputed [RouteProgress] owned by EtaEstimator (no duplicate math in UI).
 */
@Composable
fun ParcelRouteFlowBar(
    route: RouteProgress,
    stage: ShipmentStage,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val originText = route.originLabel ?: "Source"
    val destText = route.destinationLabel ?: "Destination"
    val currentText = when {
        stage == ShipmentStage.DELIVERED -> null
        stage == ShipmentStage.CANCELLED -> "Cancelled"
        stage == ShipmentStage.RETURNED_TO_SENDER -> "Returned"
        else -> buildString {
            append(route.currentLabel ?: stage.displayLabel)
            route.distanceRemainingKm?.takeIf { it > 0 }?.let { km ->
                append(" · ~$km km left")
            }
        }
    }

    val isCancelled = stage == ShipmentStage.CANCELLED || stage == ShipmentStage.RETURNED_TO_SENDER
    val isDelivered = stage == ShipmentStage.DELIVERED
    val targetFraction = route.fraction.coerceIn(0f, 1f)
    val clampedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = AppMotion.progressSpring(),
        label = "route_progress_fraction"
    )
    val trackBg = MaterialTheme.colorScheme.outlineVariant
    val surfaceColor = MaterialTheme.colorScheme.surface
    val targetActiveColor = if (isCancelled) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f) else accentColor
    val activeColor by animateColorAsState(
        targetValue = targetActiveColor,
        animationSpec = AppMotion.colorSpring(),
        label = "route_progress_color"
    )

    val accessibilityLabel = when {
        isDelivered -> "Delivered from $originText to $destText"
        isCancelled -> "Shipment from $originText to $destText, ${stage.displayLabel}"
        else -> "Route from $originText to $destText, currently at ${route.currentLabel ?: stage.displayLabel}, ${(targetFraction * 100).toInt()} percent complete"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = accessibilityLabel }
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .padding(horizontal = 4.dp)
        ) {
            val y = size.height / 2f
            val endX = size.width
            val dotRadius = 4.dp.toPx()
            val markerRadius = 6.dp.toPx()
            val haloRadius = 10.dp.toPx()
            val strokeWidth = 3.dp.toPx()

            val startX = dotRadius
            val usableEndX = (endX - dotRadius).coerceAtLeast(startX + 1f)
            val markerX = startX + (usableEndX - startX) * clampedFraction

            // Remaining track (subtle dashed line)
            drawLine(
                color = trackBg,
                start = Offset(startX, y),
                end = Offset(usableEndX, y),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
            )

            // Completed track (solid accent line)
            if (clampedFraction > 0f && !isCancelled) {
                drawLine(
                    color = activeColor,
                    start = Offset(startX, y),
                    end = Offset(markerX, y),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )
            }

            // Origin dot
            drawCircle(
                color = if (isCancelled) activeColor else activeColor,
                radius = dotRadius,
                center = Offset(startX, y)
            )

            // Destination dot (filled if delivered, ring otherwise)
            if (isDelivered) {
                drawCircle(
                    color = activeColor,
                    radius = markerRadius,
                    center = Offset(usableEndX, y)
                )
            } else {
                drawCircle(
                    color = surfaceColor,
                    radius = dotRadius,
                    center = Offset(usableEndX, y)
                )
                drawCircle(
                    color = trackBg,
                    radius = dotRadius,
                    center = Offset(usableEndX, y),
                    style = Stroke(width = 2.dp.toPx())
                )
            }

            // Current parcel position marker (only while active / in transit)
            if (!isDelivered && !isCancelled) {
                drawCircle(
                    color = activeColor.copy(alpha = 0.2f),
                    radius = haloRadius,
                    center = Offset(markerX, y)
                )
                drawCircle(
                    color = activeColor,
                    radius = markerRadius,
                    center = Offset(markerX, y)
                )
                drawCircle(
                    color = surfaceColor,
                    radius = 2.4.dp.toPx(),
                    center = Offset(markerX, y)
                )
            }
        }

        Spacer(Modifier.height(2.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = originText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (currentText != null) {
                Text(
                    text = currentText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isCancelled) MaterialTheme.colorScheme.onSurfaceVariant else activeColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1.4f)
                        .padding(horizontal = 4.dp)
                )
            }
            Text(
                text = destText,
                style = MaterialTheme.typography.labelSmall,
                color = if (isDelivered) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (isDelivered) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
