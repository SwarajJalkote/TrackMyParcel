package dev.trackmyparcel.android.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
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
 * Lively horizontal source -> current location -> destination flow bar
 * with spring-animated progress, gradient track, and subtle radar pulse while active.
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
                append(" · ~$km km")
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
    val trackBg = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
    val surfaceColor = MaterialTheme.colorScheme.surface
    val targetActiveColor = if (isCancelled) {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    } else {
        accentColor
    }
    val activeColor by animateColorAsState(
        targetValue = targetActiveColor,
        animationSpec = AppMotion.colorSpec(),
        label = "route_progress_color"
    )

    val pulseTransition = rememberInfiniteTransition(label = "route_pulse")
    val pulseProgress by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_radius"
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
                .height(28.dp)
                .padding(horizontal = 4.dp)
        ) {
            val y = size.height / 2f
            val dotRadius = 4.5.dp.toPx()
            val markerRadius = 6.5.dp.toPx()
            val strokeWidth = 4.5.dp.toPx()
            val startX = dotRadius + 2.dp.toPx()
            val usableEndX = (size.width - dotRadius - 2.dp.toPx()).coerceAtLeast(startX + 1f)
            val markerX = startX + (usableEndX - startX) * clampedFraction

            // Remaining track (rounded dashed line)
            drawLine(
                color = trackBg,
                start = Offset(startX, y),
                end = Offset(usableEndX, y),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 12f), 0f)
            )

            // Active gradient track
            if (clampedFraction > 0f && !isCancelled) {
                val startGlow = activeColor.copy(alpha = 0.55f)
                drawLine(
                    brush = Brush.horizontalGradient(
                        colors = listOf(startGlow, activeColor),
                        startX = startX,
                        endX = markerX.coerceAtLeast(startX + 1f)
                    ),
                    start = Offset(startX, y),
                    end = Offset(markerX, y),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round
                )
            }

            // Origin dot
            drawCircle(
                color = activeColor,
                radius = dotRadius,
                center = Offset(startX, y)
            )

            // Destination endpoint
            if (isDelivered) {
                drawCircle(
                    color = activeColor.copy(alpha = 0.22f),
                    radius = 11.dp.toPx(),
                    center = Offset(usableEndX, y)
                )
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
                    style = Stroke(width = 2.4.dp.toPx())
                )
            }

            // Live pulsing parcel marker while in transit
            if (!isDelivered && !isCancelled) {
                val haloRadius = markerRadius + (9.dp.toPx() * pulseProgress)
                val haloAlpha = (1f - pulseProgress) * 0.35f
                drawCircle(
                    color = activeColor.copy(alpha = haloAlpha),
                    radius = haloRadius,
                    center = Offset(markerX, y)
                )
                drawCircle(
                    color = activeColor,
                    radius = markerRadius,
                    center = Offset(markerX, y)
                )
                drawCircle(
                    color = Color.White,
                    radius = 2.6.dp.toPx(),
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
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1.6f)
                        .padding(horizontal = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .background(
                                color = if (isCancelled) {
                                    MaterialTheme.colorScheme.surfaceVariant
                                } else {
                                    activeColor.copy(alpha = 0.12f)
                                },
                                shape = RoundedCornerShape(999.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = currentText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isCancelled) MaterialTheme.colorScheme.onSurfaceVariant else activeColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            Text(
                text = destText,
                style = MaterialTheme.typography.labelSmall,
                color = if (isDelivered) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (isDelivered) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
