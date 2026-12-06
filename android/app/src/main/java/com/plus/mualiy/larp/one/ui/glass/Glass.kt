package com.plus.mualiy.larp.one.ui.glass

import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.plus.mualiy.larp.one.ui.theme.GlassColors
import kotlin.math.cos
import kotlin.math.sin

/**
 * Liquid Glass design language: layered translucency, specular top edge,
 * drifting gradient orbs behind frosted panels. On API 31+ panels use real
 * background blur; below that a tuned translucent fill keeps the same look.
 */

private val GlassShape: Shape = RoundedCornerShape(28.dp)

@Composable
fun LiquidBackground(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "orbs")
    val t by transition.animateFloat(
        initialValue = 0f, targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(24_000, easing = LinearEasing), RepeatMode.Restart),
        label = "orbPhase",
    )
    Box(
        modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(GlassColors.SkyTop)
                // three drifting glows
                val r = size.minDimension * 0.45f
                val cx = size.width / 2f
                val cy = size.height / 2f
                drawCircle(
                    Brush.radialGradient(listOf(GlassColors.OrbA, Color.Transparent), radius = r),
                    radius = r, center = Offset(cx + cos(t) * r * 0.8f, cy * 0.55f + sin(t) * r * 0.3f),
                )
                drawCircle(
                    Brush.radialGradient(listOf(GlassColors.OrbB, Color.Transparent), radius = r),
                    radius = r, center = Offset(cx - cos(t * 0.7f) * r, cy * 1.1f + sin(t * 1.3f) * r * 0.25f),
                )
                drawCircle(
                    Brush.radialGradient(listOf(GlassColors.OrbC, Color.Transparent), radius = r * 0.8f),
                    radius = r * 0.8f, center = Offset(cx + sin(t * 0.5f) * r * 0.6f, cy * 1.5f),
                )
            }
    )
}

@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = GlassShape,
    cornerRadius: Dp = 28.dp,
    glowing: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val blurAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    Box(
        modifier = modifier
            .graphicsLayer {
                if (blurAvailable) {
                    // frosted glass: translucent fill + real background blur
                    alpha = 0.999f
                }
            }
            .then(if (blurAvailable) Modifier.blur(18.dp) else Modifier)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        GlassColors.Panel.copy(alpha = 0.55f),
                        GlassColors.Panel.copy(alpha = 0.28f),
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.35f),
                        if (glowing) GlassColors.PanelBorderHot else Color.White.copy(alpha = 0.08f),
                    )
                ),
                shape = shape,
            )
            .drawBehind {
                // soft inner top highlight
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.10f), Color.Transparent),
                        startY = 0f, endY = size.height * 0.45f,
                    ),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(cornerRadius.toPx()),
                )
            },
        contentAlignment = Alignment.Center,
        content = content,
    )
}

@Composable
fun GlassButton(
    text: String,
    modifier: Modifier = Modifier,
    accent: Color = GlassColors.Accent,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    GlassPanel(
        modifier = modifier
            .graphicsLayer { this.alpha = if (enabled) 1f else 0.45f }
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 16.dp, horizontal = 28.dp),
        shape = RoundedCornerShape(22.dp),
        cornerRadius = 22.dp,
        glowing = true,
    ) {
        androidx.compose.material3.Text(
            text = text,
            color = accent,
            style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
        )
    }
}

/** Big glass status ring used on the connect button. */
@Composable
fun GlassRing(
    active: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val transition = rememberInfiniteTransition(label = "ring")
    val pulse by transition.animateFloat(
        initialValue = 0.55f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1_800), RepeatMode.Reverse),
        label = "pulse",
    )
    val stroke = if (active) GlassColors.Accent.copy(alpha = pulse) else Color.White.copy(alpha = 0.18f)
    Box(
        modifier = modifier
            .graphicsLayer { shadowElevation = 24f; shape = androidx.compose.foundation.shape.CircleShape; clip = false }
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(
                Brush.radialGradient(
                    listOf(
                        if (active) GlassColors.Accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.06f),
                        Color.Transparent,
                    )
                )
            )
            .border(2.dp, stroke, androidx.compose.foundation.shape.CircleShape),
        contentAlignment = Alignment.Center,
        content = content,
    )
}
