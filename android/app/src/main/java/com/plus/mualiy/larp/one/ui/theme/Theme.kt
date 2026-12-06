package com.plus.mualiy.larp.one.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * DeCast One 2.0 — **Material 3 Expressive** design language: vibrant mint
 * accents, chunky rounded shapes, bold type. Palette tuned for the dark
 * canvas (the app keeps its OLED-dark identity).
 */
object EColors {
    val Bg = Color(0xFF0E1211)
    val Surface = Color(0xFF1A211E)
    val SurfaceHi = Color(0xFF232B27)
    val Accent = Color(0xFF5EE6A8)        // expressive mint
    val Accent2 = Color(0xFF7DD3FC)       // sky
    val Tertiary = Color(0xFFD8B4FE)      // violet
    val Ok = Color(0xFF5EE6A8)
    val Bad = Color(0xFFFF6B6B)
    val Warn = Color(0xFFFFC24B)
    val Text = Color(0xFFF0F5F2)
    val TextDim = Color(0xFF9DB0A7)
    val TextFaint = Color(0xFF64756D)

    val OnAccent = Color(0xFF002116)
}

private val DarkScheme = darkColorScheme(
    primary = EColors.Accent,
    onPrimary = EColors.OnAccent,
    primaryContainer = Color(0xFF113226),
    onPrimaryContainer = Color(0xFF8FF0C6),
    secondary = EColors.Accent2,
    onSecondary = Color(0xFF00263A),
    secondaryContainer = Color(0xFF0E3B52),
    onSecondaryContainer = Color(0xFFB5E4FF),
    tertiary = EColors.Tertiary,
    onTertiary = Color(0xFF2E1065),
    tertiaryContainer = Color(0xFF3F2277),
    onTertiaryContainer = Color(0xFFE9DDFF),
    background = EColors.Bg,
    onBackground = EColors.Text,
    surface = EColors.Bg,
    onSurface = EColors.Text,
    surfaceVariant = EColors.Surface,
    onSurfaceVariant = EColors.TextDim,
    surfaceContainer = EColors.Surface,
    surfaceContainerHigh = EColors.SurfaceHi,
    surfaceContainerHighest = EColors.SurfaceHi,
    outline = Color(0xFF2E3A34),
    outlineVariant = Color(0xFF232D28),
    error = EColors.Bad,
    onError = Color(0xFF2A0606),
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFF0E7A52),
    onPrimary = Color.White,
    secondary = Color(0xFF00639A),
    tertiary = Color(0xFF6A3FC0),
    background = Color(0xFFF2FAF5),
    surface = Color(0xFFF2FAF5),
    onSurface = Color(0xFF12201A),
    onSurfaceVariant = Color(0xFF40554C),
)

private val ExpressiveShapes = Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(26.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(32.dp),
)

private val ExpressiveType = Typography(
    displaySmall = Typography().displaySmall.copy(fontWeight = FontWeight.Bold),
    headlineMedium = Typography().headlineMedium.copy(fontWeight = FontWeight.Bold),
    headlineSmall = Typography().headlineSmall.copy(fontWeight = FontWeight.Bold),
    titleLarge = Typography().titleLarge.copy(fontWeight = FontWeight.Bold),
    titleMedium = Typography().titleMedium.copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = Typography().bodyLarge.copy(fontWeight = FontWeight.Medium),
    labelLarge = Typography().labelLarge.copy(fontWeight = FontWeight.Bold),
)

@Composable
fun DeCastOneTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialExpressiveTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        shapes = ExpressiveShapes,
        typography = ExpressiveType,
        content = content,
    )
}
