package dev.trackmyparcel.android.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.PhoneIphone
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.trackmyparcel.android.logos.CourierLogoStore
import dev.trackmyparcel.android.ui.theme.AppMotion
import dev.trackmyparcel.android.ui.theme.AppPalette
import dev.trackmyparcel.core.model.CourierId
import dev.trackmyparcel.core.model.Parcel
import dev.trackmyparcel.core.model.RouteProgress
import dev.trackmyparcel.core.model.ShipmentStage
import dev.trackmyparcel.core.model.TimingStatus

/** Local provider so screens render cached courier logos without parameter drilling. */
val LocalCourierLogoStore = compositionLocalOf<CourierLogoStore?> { null }

/**
 * Displays the courier's locally cached/bundled logo (fetching once and storing forever if missing).
 * Falls back cleanly to [fallbackIcon] when offline & uncached.
 */
@Composable
fun CourierLogoBadge(
    courierId: CourierId,
    canonicalUrl: String?,
    fallbackIcon: ImageVector,
    size: Dp = 40.dp,
    cornerRadius: Dp = 14.dp,
    fallbackContainerColor: Color = Color.White.copy(alpha = 0.2f),
    fallbackTint: Color = Color.White,
    modifier: Modifier = Modifier
) {
    val logoStore = LocalCourierLogoStore.current
    var bitmap by remember(courierId, canonicalUrl) {
        mutableStateOf<ImageBitmap?>(logoStore?.peek(courierId, canonicalUrl))
    }

    LaunchedEffect(courierId, canonicalUrl, logoStore) {
        if (logoStore != null && bitmap == null) {
            bitmap = logoStore.getOrFetch(courierId, canonicalUrl)
        }
    }

    val loaded = bitmap
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(if (loaded != null) Color.White else fallbackContainerColor)
    ) {
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = "${courierId.value} logo",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(size - 10.dp)
                    .clip(RoundedCornerShape((cornerRadius - 4.dp).coerceAtLeast(4.dp)))
            )
        } else {
            Icon(
                imageVector = fallbackIcon,
                contentDescription = null,
                tint = fallbackTint,
                modifier = Modifier.size(size * 0.5f)
            )
        }
    }
}

/** Single owner for picking each parcel card's rich gradient theme matching the mockups. */
data class ParcelCardStyle(
    val brush: Brush,
    val isDarkGlass: Boolean,
    val accent: Color,
    val pillTextColor: Color
)

fun parcelCardStyle(parcel: Parcel): ParcelCardStyle {
    return when {
        parcel.stage == ShipmentStage.DELIVERED -> ParcelCardStyle(
            brush = Brush.linearGradient(listOf(AppPalette.TealStart, AppPalette.TealEnd)),
            isDarkGlass = false,
            accent = AppPalette.TealStart,
            pillTextColor = Color(0xFF045D44)
        )
        parcel.stage == ShipmentStage.CANCELLED || parcel.stage == ShipmentStage.RETURNED_TO_SENDER -> ParcelCardStyle(
            brush = Brush.linearGradient(listOf(Color(0xFF232432), Color(0xFF171822))),
            isDarkGlass = true,
            accent = Color(0xFF64748B),
            pillTextColor = Color.White
        )
        parcel.stage == ShipmentStage.OUT_FOR_DELIVERY ||
            parcel.eta.timingStatus == TimingStatus.ARRIVING_TODAY ||
            parcel.sync.lastError != null -> ParcelCardStyle(
            brush = Brush.linearGradient(listOf(AppPalette.BrandBlue, AppPalette.BrandViolet)),
            isDarkGlass = false,
            accent = AppPalette.BrandBlue,
            pillTextColor = AppPalette.BrandBlue
        )
        parcel.effectiveExpectedDate == null && parcel.events.isEmpty() -> ParcelCardStyle(
            brush = Brush.linearGradient(listOf(AppPalette.SlateCardStart, AppPalette.SlateCardEnd)),
            isDarkGlass = true,
            accent = Color(0xFF9EA2BA),
            pillTextColor = Color.White
        )
        else -> ParcelCardStyle(
            brush = Brush.linearGradient(listOf(AppPalette.SunsetStart, AppPalette.SunsetEnd)),
            isDarkGlass = false,
            accent = AppPalette.SunsetEnd,
            pillTextColor = Color(0xFFC2185B)
        )
    }
}

fun parcelCategoryIcon(title: String): ImageVector {
    val lower = title.lowercase()
    return when {
        "keyboard" in lower || "keycap" in lower -> Icons.Rounded.Keyboard
        "phone" in lower || "case" in lower || "iphone" in lower -> Icons.Rounded.PhoneIphone
        "headphone" in lower || "earbud" in lower || "audio" in lower -> Icons.Rounded.Headphones
        "shoe" in lower || "sneaker" in lower || "bag" in lower || "shirt" in lower -> Icons.Rounded.ShoppingBag
        else -> Icons.Rounded.Inventory2
    }
}

@Composable
fun GlassCircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp
) {
    val bg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
    val border = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, border, CircleShape)
            .clickable(onClick = onClick)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
fun GradientPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = AppMotion.pressSpring(),
        label = "gradient_btn_scale"
    )
    val brush = if (enabled) {
        Brush.horizontalGradient(listOf(AppPalette.BrandBlue, AppPalette.BrandViolet))
    } else {
        Brush.horizontalGradient(listOf(Color(0xFF3A3B4C), Color(0xFF2E2F3E)))
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(54.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .shadow(
                elevation = if (enabled) 14.dp else 0.dp,
                shape = RoundedCornerShape(999.dp),
                ambientColor = AppPalette.BrandViolet,
                spotColor = AppPalette.BrandViolet
            )
            .clip(RoundedCornerShape(999.dp))
            .background(brush)
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 24.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (leadingIcon != null) {
                Icon(leadingIcon, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
            }
            Text(
                text = text,
                color = if (enabled) Color.White else Color.White.copy(alpha = 0.45f),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * Horizontal flowing dashed track with truthful truck placement.
 * The truck stays anchored at the parcel's real progress fraction (gliding via spring only when updated);
 * the dashed line flows forward to show active transit.
 */
@Composable
fun CardTruckRouteBar(
    route: RouteProgress,
    stage: ShipmentStage,
    isDarkGlass: Boolean,
    truckTint: Color,
    reduceMotion: Boolean = false,
    modifier: Modifier = Modifier
) {
    val originText = route.originLabel ?: "Source"
    val destText = route.destinationLabel ?: "Destination"
    val isDelivered = stage == ShipmentStage.DELIVERED
    val isCancelled = stage == ShipmentStage.CANCELLED || stage == ShipmentStage.RETURNED_TO_SENDER
    val isIdleSlate = isDarkGlass && stage == ShipmentStage.AWAITING_UPDATE

    val baseFraction = route.fraction.coerceIn(0.06f, 0.94f)

    val infinite = rememberInfiniteTransition(label = "card_route_motion")
    val flowPhase by if (!reduceMotion && !isDelivered && !isCancelled) {
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = -24f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 800, easing = androidx.compose.animation.core.LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "dash_flow_phase"
        )
    } else {
        remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    }

    // Truck glides smoothly ONLY when route.fraction actually changes (no back-and-forth oscillation).
    val truckFraction by animateFloatAsState(
        targetValue = if (isDelivered) 1f else baseFraction,
        animationSpec = AppMotion.progressSpring(),
        label = "truck_fraction"
    )

    val idlePulse by if (!reduceMotion && isIdleSlate) {
        infinite.animateFloat(
            initialValue = 0.45f,
            targetValue = 0.95f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "idle_dot_pulse"
        )
    } else {
        remember { androidx.compose.runtime.mutableFloatStateOf(0.6f) }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = "Route from $originText to $destText, ${(baseFraction * 100).toInt()} percent complete"
            }
    ) {
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxWidth().height(28.dp)) {
                val y = size.height / 2f
                val startX = 6.dp.toPx()
                val endX = size.width - 6.dp.toPx()

                if (isDelivered) {
                    drawLine(
                        color = Color.White,
                        start = Offset(0f, y),
                        end = Offset(endX, y),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                } else {
                    // Continuously flowing dashed track (direction: source -> destination)
                    drawLine(
                        color = Color.White.copy(alpha = if (isIdleSlate) 0.22f else 0.38f),
                        start = Offset(0f, y),
                        end = Offset(endX, y),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 12f), flowPhase)
                    )
                    if (!isIdleSlate && !isCancelled) {
                        val markerX = startX + (endX - startX) * truckFraction
                        drawLine(
                            color = Color.White,
                            start = Offset(0f, y),
                            end = Offset(markerX, y),
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                    // Destination ring
                    drawCircle(
                        color = Color.White.copy(alpha = if (isIdleSlate) 0.4f else 1f),
                        radius = 5.5.dp.toPx(),
                        center = Offset(endX, y),
                        style = Stroke(width = 2.dp.toPx())
                    )
                    if (isIdleSlate) {
                        drawCircle(
                            color = Color.White.copy(alpha = idlePulse),
                            radius = 5.5.dp.toPx(),
                            center = Offset(startX, y)
                        )
                    }
                }
            }

            if (isDelivered) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(28.dp)
                        .shadow(6.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Color.White)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = AppPalette.TealStart,
                        modifier = Modifier.size(16.dp)
                    )
                }
            } else if (!isIdleSlate && !isCancelled) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.weight(truckFraction.coerceAtLeast(0.001f)))
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(28.dp)
                            .shadow(6.dp, CircleShape)
                            .clip(CircleShape)
                            .background(Color.White)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalShipping,
                            contentDescription = null,
                            tint = truckTint,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Spacer(modifier = Modifier.weight((1f - truckFraction).coerceAtLeast(0.001f)))
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
        ) {
            Text(
                text = originText,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = if (isIdleSlate) 0.55f else 0.72f)
            )
            Text(
                text = destText,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = if (isIdleSlate) 0.55f else 0.78f),
                fontWeight = if (isDelivered) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

/**
 * Curved wavy dashed Bezier route path matching the Live Tracking Hero card mockup.
 */
@Composable
fun CurvedHeroRouteCanvas(
    route: RouteProgress,
    stage: ShipmentStage,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val originText = route.originLabel ?: "Source"
    val destText = route.destinationLabel ?: "Destination"
    val targetFraction = route.fraction.coerceIn(0.08f, 1f)
    val fraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = AppMotion.progressSpring(),
        label = "curved_fraction"
    )
    val pulse by rememberInfiniteTransition(label = "hero_pulse").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "hero_pulse_val"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(86.dp)
        ) {
            val w = size.width
            val h = size.height
            val start = Offset(20.dp.toPx(), h * 0.76f)
            val end = Offset(w - 22.dp.toPx(), h * 0.30f)

            val path = Path().apply {
                moveTo(start.x, start.y)
                cubicTo(
                    w * 0.34f, h * 0.08f,
                    w * 0.56f, h * 0.82f,
                    end.x, end.y
                )
            }

            // Full dashed arc
            drawPath(
                path = path,
                color = Color.White.copy(alpha = 0.55f),
                style = Stroke(
                    width = 3.2.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 14f), 0f)
                )
            )

            // Source dot
            drawCircle(color = Color.White, radius = 6.dp.toPx(), center = start)

            // Destination glowing dot
            drawCircle(
                color = Color.White.copy(alpha = 0.25f + (1f - pulse) * 0.15f),
                radius = 12.dp.toPx() + pulse * 4.dp.toPx(),
                center = end
            )
            drawCircle(color = Color.White, radius = 7.dp.toPx(), center = end)

            // Position along cubic curve
            val measure = PathMeasure().apply { setPath(path, false) }
            val pos = measure.getPosition(measure.length * fraction.coerceIn(0.06f, 0.96f))

            if (stage != ShipmentStage.DELIVERED && stage != ShipmentStage.CANCELLED) {
                drawCircle(
                    color = Color.White.copy(alpha = (1f - pulse) * 0.32f),
                    radius = 14.dp.toPx() + pulse * 10.dp.toPx(),
                    center = pos
                )
                drawCircle(color = Color.White, radius = 14.dp.toPx(), center = pos)
                // Little red-accent truck glyph drawn cleanly as vector-like rects
                val tw = 12.dp.toPx()
                drawRoundRect(
                    color = accentColor,
                    topLeft = Offset(pos.x - tw * 0.55f, pos.y - tw * 0.36f),
                    size = androidx.compose.ui.geometry.Size(tw * 0.7f, tw * 0.56f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx(), 2.dp.toPx())
                )
                drawRoundRect(
                    color = AppPalette.SunsetStart,
                    topLeft = Offset(pos.x + tw * 0.18f, pos.y - tw * 0.22f),
                    size = androidx.compose.ui.geometry.Size(tw * 0.4f, tw * 0.42f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                )
                drawCircle(color = Color(0xFF1A1A26), radius = 2.dp.toPx(), center = Offset(pos.x - tw * 0.25f, pos.y + tw * 0.24f))
                drawCircle(color = Color(0xFF1A1A26), radius = 2.dp.toPx(), center = Offset(pos.x + tw * 0.34f, pos.y + tw * 0.24f))
            }
        }
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
        ) {
            Text(
                text = originText,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.85f)
            )
            Text(
                text = destText,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.92f),
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
