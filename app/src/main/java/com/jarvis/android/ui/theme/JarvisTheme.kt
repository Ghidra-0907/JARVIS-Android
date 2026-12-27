package com.jarvis.android.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.jarvis.android.core.model.HudColorTheme
import com.jarvis.android.core.model.JarvisState

data class JarvisPalette(
    val primary: Color,
    val secondary: Color,
    val backgroundDeep: Color = Color(0xFF030811),
    val surfaceGlass: Color = Color(0xCC08172A),
    val surfaceBorder: Color = Color(0x5500E5FF),
    val textPrimary: Color = Color(0xFFE6F9FF),
    val textSecondary: Color = Color(0xFF88B4C8),
    val warning: Color = Color(0xFFFFB300),
    val danger: Color = Color(0xFFFF3D57),
    val success: Color = Color(0xFF00E676)
)

val LocalJarvisPalette = staticCompositionLocalOf {
    JarvisPalette(
        primary = Color(0xFF00E5FF),
        secondary = Color(0xFF0091EA)
    )
}

fun JarvisState.accentColor(basePrimary: Color): Color = when (this) {
    JarvisState.IDLE -> basePrimary
    JarvisState.LISTENING -> Color(0xFF00FFC8)
    JarvisState.THINKING -> Color(0xFF448AFF)
    JarvisState.EXECUTING -> Color(0xFF00E676)
    JarvisState.SPEAKING -> Color(0xFF40C4FF)
    JarvisState.CONFIRMATION -> Color(0xFF80D8FF)
    JarvisState.ERROR -> Color(0xFFFF3D57)
    JarvisState.OFFLINE -> Color(0xFF546E7A)
}

private val JarvisTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        letterSpacing = 1.5.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        letterSpacing = 1.2.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        letterSpacing = 0.5.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 21.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.8.sp
    )
)

@Composable
fun JarvisTheme(
    hudColorTheme: HudColorTheme = HudColorTheme.CYAN_CORE,
    content: @Composable () -> Unit
) {
    val primary = Color(hudColorTheme.primaryHex)
    val secondary = Color(hudColorTheme.secondaryHex)
    val palette = JarvisPalette(
        primary = primary,
        secondary = secondary,
        surfaceBorder = primary.copy(alpha = 0.35f)
    )

    val colorScheme = darkColorScheme(
        primary = primary,
        onPrimary = Color(0xFF00131A),
        secondary = secondary,
        onSecondary = Color.White,
        tertiary = Color(0xFF00E676),
        background = palette.backgroundDeep,
        onBackground = palette.textPrimary,
        surface = Color(0xFF071525),
        onSurface = palette.textPrimary,
        surfaceVariant = Color(0xFF0D2138),
        onSurfaceVariant = palette.textSecondary,
        error = palette.danger,
        onError = Color.White
    )

    CompositionLocalProvider(LocalJarvisPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = JarvisTypography,
            content = content
        )
    }
}
