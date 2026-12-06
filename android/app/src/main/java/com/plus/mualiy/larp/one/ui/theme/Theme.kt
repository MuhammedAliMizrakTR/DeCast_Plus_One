package com.plus.mualiy.larp.one.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * MIUI / HyperOS design language (dark): pure-black canvas, solid rounded
 * cards, one accent blue, bold large titles — the "miuix" look.
 */
object MiuiColors {
    val Bg = Color(0xFF0A0A0B)              // MIUI dark canvas
    val Card = Color(0xFF1C1C1E)            // grouped list / card surface
    val CardHi = Color(0xFF242426)          // pressed / hero surface
    val Divider = Color(0xFF2B2B2D)
    val Accent = Color(0xFF4E7DFF)          // MIUI blue
    val AccentSoft = Color(0x334E7DFF)
    val Ok = Color(0xFF5BD67A)
    val Bad = Color(0xFFFF5F5F)
    val Warn = Color(0xFFFFB946)
    val Text = Color(0xFFF2F3F5)
    val TextDim = Color(0xFF9A9CA3)
    val TextFaint = Color(0xFF63646B)
}

private val MiuiScheme = darkColorScheme(
    primary = MiuiColors.Accent,
    onPrimary = Color.White,
    secondary = MiuiColors.Accent,
    background = MiuiColors.Bg,
    onBackground = MiuiColors.Text,
    surface = MiuiColors.Card,
    onSurface = MiuiColors.Text,
    surfaceVariant = MiuiColors.CardHi,
    onSurfaceVariant = MiuiColors.TextDim,
    outline = MiuiColors.Divider,
    error = MiuiColors.Bad,
)

private val MiuiTypography = Typography(
    headlineLarge = Typography().headlineLarge.copy(fontWeight = FontWeight.Bold),
    titleLarge = Typography().titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = Typography().titleMedium.copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = Typography().bodyLarge.copy(fontWeight = FontWeight.Medium),
    labelLarge = Typography().labelLarge.copy(fontWeight = FontWeight.SemiBold),
    labelSmall = Typography().labelSmall.copy(fontSize = 10.sp),
)

@Composable
fun DeCastOneTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = MiuiScheme,
        typography = MiuiTypography,
        content = content,
    )
}
