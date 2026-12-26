package dev.trackmyparcel.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val LightColors = lightColorScheme(
    primary = Color(0xFF2B54FF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE5FF),
    onPrimaryContainer = Color(0xFF001453),
    secondary = Color(0xFF535D78),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3E8F6),
    onSecondaryContainer = Color(0xFF141C31),
    tertiary = Color(0xFF0EA5A4),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFCCFBF1),
    onTertiaryContainer = Color(0xFF042F2E),
    background = Color(0xFFF3F5FC),
    onBackground = Color(0xFF111622),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111622),
    surfaceVariant = Color(0xFFE7ECF7),
    onSurfaceVariant = Color(0xFF475069),
    outlineVariant = Color(0xFFCFD6E6),
    error = Color(0xFFDC2626)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB4C5FF),
    onPrimary = Color(0xFF00257B),
    primaryContainer = Color(0xFF1D3FA8),
    onPrimaryContainer = Color(0xFFDDE5FF),
    secondary = Color(0xFFBBC5E0),
    onSecondary = Color(0xFF232E47),
    secondaryContainer = Color(0xFF29324A),
    onSecondaryContainer = Color(0xFFE3E8F6),
    tertiary = Color(0xFF5EEAD4),
    onTertiary = Color(0xFF003736),
    tertiaryContainer = Color(0xFF0F4C4C),
    onTertiaryContainer = Color(0xFFCCFBF1),
    background = Color(0xFF0B0F17),
    onBackground = Color(0xFFE8ECF5),
    surface = Color(0xFF141A26),
    onSurface = Color(0xFFE8ECF5),
    surfaceVariant = Color(0xFF1E2638),
    onSurfaceVariant = Color(0xFFB0BACF),
    outlineVariant = Color(0xFF2F3A52),
    error = Color(0xFFFF8A80)
)

object StatusColors {
    val ArrivingToday = Color(0xFF2563EB)
    val Early = Color(0xFF10B981)
    val OnTrack = Color(0xFF0EA5E9)
    val LikelyLate = Color(0xFFF59E0B)
    val Delayed = Color(0xFFEF4444)
    val Delivered = Color(0xFF10B981)
    val Cancelled = Color(0xFF64748B)
}

private val ExpressiveShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

private val ExpressiveTypography = Typography(
    headlineLarge = TextStyle(
        fontSize = 30.sp,
        lineHeight = 36.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontSize = 26.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.4).sp
    ),
    headlineSmall = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.SemiBold
    ),
    labelLarge = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold
    )
)

/**
 * Android 14+ (minSdk = 34): Material You dynamic color is natively supported on every device.
 */
@Composable
fun TrackMyParcelTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (dynamicColor) {
        val context = LocalContext.current
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        if (darkTheme) DarkColors else LightColors
    }
    MaterialTheme(
        colorScheme = colorScheme,
        shapes = ExpressiveShapes,
        typography = ExpressiveTypography,
        content = content
    )
}
