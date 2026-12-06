package com.plus.mualiy.larp.one.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/** DeCast One "Liquid Glass" palette — deep space blues + warm orange accent. */
object GlassColors {
    val BgDeep = Color(0xFF0B0E14)
    val BgMid = Color(0xFF101728)
    val Panel = Color(0x33202B42)        // translucent glass fill
    val PanelBorder = Color(0x33FFFFFF)  // specular edge
    val PanelBorderHot = Color(0x66F6821F)
    val Accent = Color(0xFFF6821F)       // WARP orange
    val Accent2 = Color(0xFF4DA3FF)
    val Ok = Color(0xFF2ECC71)
    val Bad = Color(0xFFE74C3C)
    val Warn = Color(0xFFF1C40F)
    val Text = Color(0xFFE6EDF7)
    val TextDim = Color(0xFF8B98AD)

    val OrbA = Color(0x55F6821F)
    val OrbB = Color(0x554DA3FF)
    val OrbC = Color(0x448B5CF6)

    val SkyTop = Brush.verticalGradient(listOf(Color(0xFF1A2336), BgDeep))
    val Deep = Brush.radialGradient(
        colors = listOf(BgMid, BgDeep),
        radius = 1600f,
    )
}

private val DarkScheme = darkColorScheme(
    primary = GlassColors.Accent,
    onPrimary = Color(0xFF16100A),
    secondary = GlassColors.Accent2,
    background = GlassColors.BgDeep,
    surface = GlassColors.BgMid,
    onSurface = GlassColors.Text,
    error = GlassColors.Bad,
)

private val LightScheme = lightColorScheme(
    primary = GlassColors.Accent,
    onPrimary = Color(0xFF16100A),
    secondary = GlassColors.Accent2,
)

@Composable
fun DeCastOneTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    // Liquid Glass identity lives in the dark palette; light follows system but
    // keeps the same glass components.
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else DarkScheme,
        content = content,
    )
}
