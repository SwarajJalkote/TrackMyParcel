package dev.trackmyparcel.android.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val LightColors = lightColorScheme(
    primary = Color(0xFF2D5BFF),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE4FF),
    onPrimaryContainer = Color(0xFF00174D),
    secondary = Color(0xFF4F5D75),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE6EAF2),
    onSecondaryContainer = Color(0xFF1A2230),
    background = Color(0xFFF7F8FB),
    onBackground = Color(0xFF141820),
    surface = Color.White,
    onSurface = Color(0xFF141820),
    surfaceVariant = Color(0xFFECEFF5),
    onSurfaceVariant = Color(0xFF4C5566),
    error = Color(0xFFBA1A1A)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB3C5FF),
    onPrimary = Color(0xFF002A78),
    primaryContainer = Color(0xFF103FBE),
    onPrimaryContainer = Color(0xFFDCE4FF),
    secondary = Color(0xFFB8C3D9),
    onSecondary = Color(0xFF223047),
    secondaryContainer = Color(0xFF334056),
    onSecondaryContainer = Color(0xFFE6EAF2),
    background = Color(0xFF0F1218),
    onBackground = Color(0xFFE6E9F0),
    surface = Color(0xFF161B24),
    onSurface = Color(0xFFE6E9F0),
    surfaceVariant = Color(0xFF222938),
    onSurfaceVariant = Color(0xFFB4BDCB),
    error = Color(0xFFFFB4AB)
)

object StatusColors {
    val ArrivingToday = Color(0xFF2563EB)
    val Early = Color(0xFF059669)
    val OnTrack = Color(0xFF4F5D75)
    val LikelyLate = Color(0xFFD97706)
    val Delayed = Color(0xFFDC2626)
    val Delivered = Color(0xFF059669)
    val Cancelled = Color(0xFF6B7280)
}

fun supportsDynamicColor(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Composable
fun TrackMyParcelTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && supportsDynamicColor() -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }
    MaterialTheme(colorScheme = colorScheme, content = content)
}
