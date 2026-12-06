package com.plus.mualiy.larp.one.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * DeCast One theme vocabulary.
 *
 * Three fully independent looks share one component set:
 *
 *  - **LiquidGlass** (default) — deep navy canvas with animated mint/sky/violet
 *    blobs, frosted translucent panels, thin specular borders. Inspired by the
 *    iOS 26 "liquid glass" language, implemented without a backdrop-blur API
 *    (not available below API 31) by layering translucent white and gradient
 *    sheen over the moving background.
 *  - **Material 3** — the 2.x mint “ink” palette, flat expressive surfaces.
 *  - **MiuiX** — MIUI/HyperOS-like: near-white cards, big radii, cobalt accent,
 *    dense list rows.
 */

enum class ThemeStyle(val id: String, val label: String) {
    LIQUID("liquid", "LiquidGlass"),
    MATERIAL("material", "Material 3"),
    MIUI("miui", "MiuiX");

    companion object {
        fun fromId(id: String?): ThemeStyle = entries.firstOrNull { it.id == id } ?: LIQUID
    }
}

/** Accent colours handed to every component so themes can swap them wholesale. */
data class Palette(
    val accent: Color,
    val accent2: Color,
    val tertiary: Color,
    val warn: Color,
    val bad: Color,
    val onAccent: Color,
)

/** Glass recipe for the active theme (disabled for M3/MiuiX). */
data class GlassTokens(
    val enabled: Boolean,
    val dark: Boolean,
    val fillTop: Color,
    val fillBottom: Color,
    val borderTop: Color,
    val borderBottom: Color,
    val sheen: Color,
    val navFill: Color,
)

val LocalPalette = staticCompositionLocalOf {
    Palette(EColors.Accent, EColors.Accent2, EColors.Tertiary, EColors.Warn, EColors.Bad, EColors.OnAccent)
}

val LocalGlass = staticCompositionLocalOf {
    GlassTokens(
        enabled = false, dark = true,
        fillTop = Color.Transparent, fillBottom = Color.Transparent,
        borderTop = Color.Transparent, borderBottom = Color.Transparent,
        sheen = Color.Transparent, navFill = EColors.Surface,
    )
}

val LocalStyle = staticCompositionLocalOf { ThemeStyle.LIQUID }

object EColors {
    // Material 3 / legacy accents (kept for compatibility)
    val Bg = Color(0xFF080B0A)
    val BgElevated = Color(0xFF0E1412)
    val Surface = Color(0xFF141B18)
    val SurfaceHi = Color(0xFF1C2622)
    val SurfaceLine = Color(0xFF26332D)

    val Accent = Color(0xFF63F2B0)
    val AccentDeep = Color(0xFF0E7A52)
    val Accent2 = Color(0xFF8FD6FF)
    val Tertiary = Color(0xFFC7A8FF)
    val Warn = Color(0xFFFFC65C)
    val Bad = Color(0xFFFF7A7A)
    val Ok = Accent

    val Text = Color(0xFFF2F7F4)
    val TextDim = Color(0xFFA3B4AC)
    val TextFaint = Color(0xFF6B7C74)
    val OnAccent = Color(0xFF00281A)

    val LBg = Color(0xFFF4FBF7)
    val LSurface = Color(0xFFFFFFFF)
    val LText = Color(0xFF10201A)
    val LTextDim = Color(0xFF476057)

    val GradStart = Color(0xFF0B1512)
    val GradEnd = Color(0xFF0A0E0D)

    // LiquidGlass canvas
    val LiquidTop = Color(0xFF071120)
    val LiquidBottom = Color(0xFF050A12)
    val LiquidLightTop = Color(0xFFE8F2FF)
    val LiquidLightBottom = Color(0xFFF6FBFF)
}

private fun liquidScheme(dark: Boolean): ColorScheme = if (dark) {
    darkColorScheme(
        primary = Color(0xFF7BF7C7),
        onPrimary = Color(0xFF03251A),
        primaryContainer = Color(0xFF14402F),
        onPrimaryContainer = Color(0xFFC8FFE7),
        secondary = Color(0xFF9BD6FF),
        onSecondary = Color(0xFF00283D),
        secondaryContainer = Color(0xFF163B50),
        onSecondaryContainer = Color(0xFFD6EEFF),
        tertiary = Color(0xFFFFB0DA),
        onTertiary = Color(0xFF3A0A25),
        tertiaryContainer = Color(0xFF4A1B39),
        onTertiaryContainer = Color(0xFFFFD9EC),
        background = EColors.LiquidTop,
        onBackground = Color(0xFFEFF7FF),
        surface = Color(0xFF0A1524),
        onSurface = Color(0xFFEFF7FF),
        surfaceVariant = Color(0xFF101C2E),
        onSurfaceVariant = Color(0xFFA7BBD1),
        surfaceContainerLowest = Color(0xFF060D18),
        surfaceContainerLow = Color(0xFF0A1424),
        surfaceContainer = Color(0xFF0E1B2D),
        surfaceContainerHigh = Color(0xFF132238),
        surfaceContainerHighest = Color(0xFF182A44),
        outline = Color(0xFF4C6B8C),
        outlineVariant = Color(0xFF243A55),
        error = Color(0xFFFF8E8E),
        onError = Color(0xFF3A0A0A),
    )
} else {
    lightColorScheme(
        primary = Color(0xFF0A7D57),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFB9F2DA),
        onPrimaryContainer = Color(0xFF002116),
        secondary = Color(0xFF0B6CAE),
        onSecondary = Color.White,
        tertiary = Color(0xFFB03A83),
        background = EColors.LiquidLightTop,
        onBackground = Color(0xFF0B1B2B),
        surface = Color.White,
        onSurface = Color(0xFF0B1B2B),
        surfaceVariant = Color(0xFFE3EDF9),
        onSurfaceVariant = Color(0xFF4E6278),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFF4F9FF),
        surfaceContainer = Color(0xFFEDF5FF),
        surfaceContainerHigh = Color(0xFFE4EFFC),
        surfaceContainerHighest = Color(0xFFDCE9F8),
        outline = Color(0xFF9FB6CE),
        outlineVariant = Color(0xFFC9DAEC),
        error = Color(0xFFBA1A1A),
        onError = Color.White,
    )
}

private fun materialScheme(dark: Boolean): ColorScheme = if (dark) {
    darkColorScheme(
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
} else {
    lightColorScheme(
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
}

private fun miuiScheme(dark: Boolean): ColorScheme = if (dark) {
    darkColorScheme(
        primary = Color(0xFF5B96FF),
        onPrimary = Color.White,
        primaryContainer = Color(0xFF1C2F52),
        onPrimaryContainer = Color(0xFFD7E4FF),
        secondary = Color(0xFF6FD3FF),
        onSecondary = Color(0xFF002A3A),
        secondaryContainer = Color(0xFF0F3546),
        onSecondaryContainer = Color(0xFFC7F0FF),
        tertiary = Color(0xFFFFB25C),
        onTertiary = Color(0xFF3A2000),
        background = Color(0xFF0A0A0C),
        onBackground = Color(0xFFF3F4F6),
        surface = Color(0xFF141417),
        onSurface = Color(0xFFF3F4F6),
        surfaceVariant = Color(0xFF1B1B1F),
        onSurfaceVariant = Color(0xFF9AA1AC),
        surfaceContainerLowest = Color(0xFF08080A),
        surfaceContainerLow = Color(0xFF101013),
        surfaceContainer = Color(0xFF17171B),
        surfaceContainerHigh = Color(0xFF1E1E23),
        surfaceContainerHighest = Color(0xFF26262C),
        outline = Color(0xFF35353C),
        outlineVariant = Color(0xFF24242A),
        error = Color(0xFFFF6B6B),
        onError = Color(0xFF2A0000),
    )
} else {
    lightColorScheme(
        primary = Color(0xFF3482FF),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFDCE8FF),
        onPrimaryContainer = Color(0xFF001A41),
        secondary = Color(0xFF1F9ED8),
        onSecondary = Color.White,
        tertiary = Color(0xFFFF8A3D),
        onTertiary = Color.White,
        background = Color(0xFFF5F6F8),
        onBackground = Color(0xFF14161A),
        surface = Color.White,
        onSurface = Color(0xFF14161A),
        surfaceVariant = Color(0xFFF0F1F4),
        onSurfaceVariant = Color(0xFF868C96),
        surfaceContainerLowest = Color.White,
        surfaceContainerLow = Color(0xFFFAFBFC),
        surfaceContainer = Color(0xFFFFFFFF),
        surfaceContainerHigh = Color(0xFFF4F5F7),
        surfaceContainerHighest = Color(0xFFEDEEF1),
        outline = Color(0xFFE1E3E8),
        outlineVariant = Color(0xFFEDEFF2),
        error = Color(0xFFE5484D),
        onError = Color.White,
    )
}

private fun paletteOf(style: ThemeStyle, dark: Boolean): Palette = when (style) {
    ThemeStyle.LIQUID -> if (dark) Palette(
        accent = Color(0xFF7BF7C7),
        accent2 = Color(0xFF9BD6FF),
        tertiary = Color(0xFFFFB0DA),
        warn = Color(0xFFFFCC73),
        bad = Color(0xFFFF8E8E),
        onAccent = Color(0xFF04251B),
    ) else Palette(
        accent = Color(0xFF0A7D57),
        accent2 = Color(0xFF0B6CAE),
        tertiary = Color(0xFFB03A83),
        warn = Color(0xFF9A6400),
        bad = Color(0xFFB3261E),
        onAccent = Color.White,
    )
    ThemeStyle.MATERIAL -> Palette(
        accent = if (dark) EColors.Accent else Color(0xFF08784F),
        accent2 = if (dark) EColors.Accent2 else Color(0xFF00639A),
        tertiary = if (dark) EColors.Tertiary else Color(0xFF6A3FC0),
        warn = EColors.Warn,
        bad = if (dark) EColors.Bad else Color(0xFFB3261E),
        onAccent = if (dark) EColors.OnAccent else Color.White,
    )
    ThemeStyle.MIUI -> Palette(
        accent = if (dark) Color(0xFF5B96FF) else Color(0xFF3482FF),
        accent2 = if (dark) Color(0xFF6FD3FF) else Color(0xFF1F9ED8),
        tertiary = if (dark) Color(0xFFFFB25C) else Color(0xFFFF8A3D),
        warn = if (dark) Color(0xFFFFC65C) else Color(0xFFB26A00),
        bad = if (dark) Color(0xFFFF6B6B) else Color(0xFFE5484D),
        onAccent = Color.White,
    )
}

private fun glassOf(style: ThemeStyle, dark: Boolean): GlassTokens = when {
    style != ThemeStyle.LIQUID -> GlassTokens(
        enabled = false, dark = dark,
        fillTop = Color.Transparent, fillBottom = Color.Transparent,
        borderTop = Color.Transparent, borderBottom = Color.Transparent,
        sheen = Color.Transparent,
        navFill = if (dark) EColors.SurfaceHi else Color.White,
    )
    dark -> GlassTokens(
        enabled = true, dark = true,
        fillTop = Color.White.copy(alpha = 0.085f),
        fillBottom = Color.White.copy(alpha = 0.025f),
        borderTop = Color.White.copy(alpha = 0.50f),
        borderBottom = Color.White.copy(alpha = 0.06f),
        sheen = Color.White.copy(alpha = 0.05f),
        navFill = Color(0xFF0B1626).copy(alpha = 0.80f),
    )
    else -> GlassTokens(
        enabled = true, dark = false,
        fillTop = Color.White.copy(alpha = 0.66f),
        fillBottom = Color.White.copy(alpha = 0.40f),
        borderTop = Color.White.copy(alpha = 0.95f),
        borderBottom = Color.White.copy(alpha = 0.35f),
        sheen = Color.White.copy(alpha = 0.30f),
        navFill = Color.White.copy(alpha = 0.72f),
    )
}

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
    style: String = ThemeStyle.LIQUID.id,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val themeStyle = ThemeStyle.fromId(style)
    val scheme = when (themeStyle) {
        ThemeStyle.LIQUID -> liquidScheme(dark)
        ThemeStyle.MATERIAL -> materialScheme(dark)
        ThemeStyle.MIUI -> miuiScheme(dark)
    }
    CompositionLocalProvider(
        LocalPalette provides paletteOf(themeStyle, dark),
        LocalGlass provides glassOf(themeStyle, dark),
        LocalStyle provides themeStyle,
    ) {
        MaterialExpressiveTheme(
            colorScheme = scheme,
            shapes = ExpressiveShapes,
            typography = ExpressiveType,
            content = content,
        )
    }
}
