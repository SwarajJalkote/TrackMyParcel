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

/** Curated obsidian-indigo dark palette matching the reference mockups. */
private val DarkColors = darkColorScheme(
    primary = Color(0xFF7B73FF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF2B285A),
    onPrimaryContainer = Color(0xFFE7E4FF),
    secondary = Color(0xFF9EA2BA),
    onSecondary = Color(0xFF141522),
    secondaryContainer = Color(0xFF1E1F2E),
    onSecondaryContainer = Color(0xFFE4E6F5),
    tertiary = Color(0xFF22D39A),
    onTertiary = Color(0xFF00291D),
    background = Color(0xFF0A0A12),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF151520),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF1F202E),
    onSurfaceVariant = Color(0xFF9698AD),
    outlineVariant = Color(0xFF2B2C3D),
    error = Color(0xFFFF6B6B)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF5358FF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE4E5FF),
    onPrimaryContainer = Color(0xFF13134F),
    secondary = Color(0xFF5A5F7A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFECEEF7),
    onSecondaryContainer = Color(0xFF181B2C),
    tertiary = Color(0xFF10B981),
    onTertiary = Color.White,
    background = Color(0xFFF3F4FA),
    onBackground = Color(0xFF111322),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111322),
    surfaceVariant = Color(0xFFE8EAF3),
    onSurfaceVariant = Color(0xFF5E6278),
    outlineVariant = Color(0xFFD5D9E8),
    error = Color(0xFFDC2626)
)

object AppPalette {
    val Emerald = Color(0xFF22C58B)
    val WarningYellow = Color(0xFFFCD34D)
    val WarningText = Color(0xFF1D1800)
    val BrandBlue = Color(0xFF4F78FF)
    val BrandViolet = Color(0xFF8355FF)
    val SunsetStart = Color(0xFFD6451A)
    val SunsetEnd = Color(0xFFD61E5C)
    val TealStart = Color(0xFF0E9F6E)
    val TealEnd = Color(0xFF047481)
    val SlateCardStart = Color(0xFF1E1F2B)
    val SlateCardEnd = Color(0xFF14151E)
    val CardBorderSubtle = Color(0xFF2B2C3B)
    val TopRadialGlow = Color(0xFF261E56)
    val FixWarnStart = Color(0xFF3A2A10)
    val FixWarnEnd = Color(0xFF211610)
    val FixWarnBorder = Color(0xFF5C4018)
}

object StatusColors {
    val ArrivingToday = Color(0xFF5B6EFF)
    val Early = Color(0xFF22C58B)
    val OnTrack = Color(0xFFE03E52)
    val LikelyLate = Color(0xFFF59E0B)
    val Delayed = Color(0xFFEF4444)
    val Delivered = Color(0xFF22C58B)
    val Cancelled = Color(0xFF64748B)
}

private val ExpressiveShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

private val ExpressiveTypography = Typography(
    displaySmall = TextStyle(
        fontSize = 38.sp,
        lineHeight = 42.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.8).sp
    ),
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
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Bold
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold
    ),
    labelSmall = TextStyle(
        fontSize = 11.5.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium
    )
)

@Composable
fun TrackMyParcelTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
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
