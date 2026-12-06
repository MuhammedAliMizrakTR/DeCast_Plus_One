package com.plus.mualiy.larp.one.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * DeCast One 3.0-era design language — **Material 3 Expressive**.
 *
 * Identity: a deep ink canvas, a single electric-mint accent, violet/sky
 * secondaries used only for hierarchy, oversized radii, heavy display type and
 * springy motion. Everything else is deliberately quiet so the connection
 * state is the hero of the screen.
 */
object EColors {
    val Bg = Color(0xFF080B0A)
    val BgElevated = Color(0xFF0E1412)
    val Surface = Color(0xFF141B18)
    val SurfaceHi = Color(0xFF1C2622)
    val SurfaceLine = Color(0xFF26332D)

    val Accent = Color(0xFF63F2B0)        // electric mint
    val AccentDeep = Color(0xFF0E7A52)
    val Accent2 = Color(0xFF8FD6FF)       // sky
    val Tertiary = Color(0xFFC7A8FF)      // violet
    val Warn = Color(0xFFFFC65C)
    val Bad = Color(0xFFFF7A7A)
    val Ok = Accent

    val Text = Color(0xFFF2F7F4)
    val TextDim = Color(0xFFA3B4AC)
    val TextFaint = Color(0xFF6B7C74)
    val OnAccent = Color(0xFF00281A)

    // Light theme counterparts
    val LBg = Color(0xFFF4FBF7)
    val LSurface = Color(0xFFFFFFFF)
    val LText = Color(0xFF10201A)
    val LTextDim = Color(0xFF476057)

    val GradStart = Color(0xFF0B1512)
    val GradEnd = Color(0xFF0A0E0D)
}

private val DarkScheme = darkColorScheme(
    primary = EColors.Accent,
    onPrimary = EColors.OnAccent,
    primaryContainer = Color(0xFF113D2C),
    onPrimaryContainer = Color(0xFFA9F5D3),
    secondary = EColors.Accent2,
    onSecondary = Color(0xFF00283A),
    secondaryContainer = Color(0xFF123443),
    onSecondaryContainer = Color(0xFFCDEBFF),
    tertiary = EColors.Tertiary,
    onTertiary = Color(0xFF2A1055),
    tertiaryContainer = Color(0xFF3A2266),
    onTertiaryContainer = Color(0xFFEADDFF),
    background = EColors.Bg,
    onBackground = EColors.Text,
    surface = EColors.Bg,
    onSurface = EColors.Text,
    surfaceVariant = EColors.Surface,
    onSurfaceVariant = EColors.TextDim,
    surfaceContainerLowest = EColors.Bg,
    surfaceContainerLow = EColors.BgElevated,
    surfaceContainer = EColors.Surface,
    surfaceContainerHigh = EColors.SurfaceHi,
    surfaceContainerHighest = EColors.SurfaceHi,
    outline = EColors.SurfaceLine,
    outlineVariant = Color(0xFF1C2622),
    error = EColors.Bad,
    onError = Color(0xFF3A0A0A),
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFF08784F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB9F2D6),
    onPrimaryContainer = Color(0xFF002114),
    secondary = Color(0xFF00639A),
    tertiary = Color(0xFF6A3FC0),
    background = EColors.LBg,
    onBackground = EColors.LText,
    surface = EColors.LBg,
    onSurface = EColors.LText,
    surfaceVariant = Color(0xFFE3EFE8),
    onSurfaceVariant = EColors.LTextDim,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF0F9F4),
    surfaceContainer = EColors.LSurface,
    surfaceContainerHigh = Color(0xFFE9F4EE),
    surfaceContainerHighest = Color(0xFFE2EFE8),
    outline = Color(0xFFB9CCC2),
    outlineVariant = Color(0xFFD6E4DC),
    error = Color(0xFFB3261E),
    onError = Color.White,
)

private val ExpressiveShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

private val base = Typography()

private val ExpressiveType = Typography(
    displayLarge = base.displayLarge.copy(fontWeight = FontWeight.Black, letterSpacing = (-1).sp),
    displayMedium = base.displayMedium.copy(fontWeight = FontWeight.Black, letterSpacing = (-0.5).sp),
    displaySmall = base.displaySmall.copy(fontWeight = FontWeight.Black),
    headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.Black),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Black),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.Bold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    titleSmall = base.titleSmall.copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.copy(fontWeight = FontWeight.Medium),
    bodyMedium = base.bodyMedium.copy(fontWeight = FontWeight.Medium),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.3.sp),
    labelMedium = base.labelMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp),
    labelSmall = base.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
)

/** Monospace style for keys, endpoints and timers. */
val MonoStyle: TextStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Medium,
    fontSize = 12.sp,
    letterSpacing = 0.2.sp,
)

@Composable
fun DeCastOneTheme(
    mode: String = "system",
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    MaterialExpressiveTheme(
        colorScheme = if (dark) DarkScheme else LightScheme,
        shapes = ExpressiveShapes,
        typography = ExpressiveType,
        content = content,
    )
}
