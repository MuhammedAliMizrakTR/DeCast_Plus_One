package com.plus.mualiy.larp.one.ui.expressive

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plus.mualiy.larp.one.ui.theme.EColors

/**
 * Material 3 Expressive component vocabulary for DeCast One.
 *
 * Dependency-light on purpose (core Compose + Material3 + the core icon set) so
 * the minified release APK stays small and R8-safe.
 */

@Composable
fun AuroraBackground(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val dark = MaterialTheme.colorScheme.background.isDark()
    val top = if (dark) EColors.GradStart else Color(0xFFEAFBF3)
    val bottom = if (dark) EColors.GradEnd else Color(0xFFF8FDFA)
    Box(
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(top, bottom)))
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            EColors.Accent.copy(alpha = if (dark) 0.15f else 0.20f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.86f, size.height * 0.03f),
                        radius = size.width * 0.92f,
                    ),
                    radius = size.width * 0.92f,
                    center = Offset(size.width * 0.86f, size.height * 0.03f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            EColors.Tertiary.copy(alpha = if (dark) 0.09f else 0.13f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.04f, size.height * 0.58f),
                        radius = size.width * 0.72f,
                    ),
                    radius = size.width * 0.72f,
                    center = Offset(size.width * 0.04f, size.height * 0.58f),
                )
            },
    ) { content() }
}

private fun Color.isDark(): Boolean =
    (red * 0.299f + green * 0.587f + blue * 0.114f) < 0.5f

/** Elevated, softly bordered card — the workhorse surface. */
@Composable
fun ECard(
    modifier: Modifier = Modifier,
    corner: Dp = 26.dp,
    fill: Color = MaterialTheme.colorScheme.surfaceContainer,
    content: @Composable ColumnScope.() -> Unit,
) {
    val outline = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, outline, RoundedCornerShape(corner)),
        shape = RoundedCornerShape(corner),
        color = fill,
        tonalElevation = 0.dp,
    ) {
        Column(content = content)
    }
}

@Composable
fun ECardRow(
    icon: ImageVector? = null,
    title: String,
    subtitle: String? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    iconTint: Color = EColors.Accent,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clickable(
                    interactionSource = MutableInteractionSource(),
                    indication = ripple(),
                    onClick = onClick,
                ) else Modifier
            )
            .padding(horizontal = 18.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(iconTint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = titleColor,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            Row(verticalAlignment = Alignment.CenterVertically) { trailing() }
        }
    }
}

@Composable
fun ESectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.4.sp,
        modifier = modifier.padding(start = 6.dp, top = 22.dp, bottom = 8.dp),
    )
}

@Composable
fun EChip(
    text: String,
    color: Color = EColors.Accent,
    filled: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = if (filled) color else color.copy(alpha = 0.13f),
    ) {
        Text(
            text,
            color = if (filled) EColors.OnAccent else color,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.4.sp,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
        )
    }
}

@Composable
fun EDot(color: Color, size: Dp = 8.dp) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(color)
    )
}

// -- hero power orb -------------------------------------------------------

@Composable
fun PowerOrb(
    active: Boolean,
    busy: Boolean,
    label: String,
    sublabel: String,
    onClick: () -> Unit,
) {
    val tint by animateColorAsState(
        when {
            busy -> EColors.Warn
            active -> EColors.Accent
            else -> EColors.Accent2
        },
        animationSpec = tween(500), label = "orbTint",
    )
    val pulse = rememberInfiniteTransition(label = "orb").animateFloat(
        initialValue = 0.94f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (busy) 900 else 2_400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "orbPulse",
    )
    val breathe by animateFloatAsState(
        if (active || busy) pulse.value else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 120f),
        label = "orbBreathe",
    )
    val sweep = rememberInfiniteTransition(label = "sweep").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(9_000, easing = LinearEasing)),
        label = "sweep",
    )

    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(260.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(tint.copy(alpha = 0.22f), Color.Transparent),
                    center = center,
                    radius = r,
                ),
                radius = r,
                center = center,
            )
        }
        Canvas(Modifier.size(214.dp).rotate(sweep.value)) {
            val radius = size.minDimension / 2f - 2.dp.toPx()
            drawCircle(
                color = tint.copy(alpha = 0.35f),
                radius = radius,
                style = Stroke(width = 1.4.dp.toPx()),
            )
            drawCircle(
                color = tint,
                radius = 4.5.dp.toPx(),
                center = Offset(center.x + radius, center.y),
            )
        }
        Box(
            Modifier
                .size((168f * breathe).dp)
                .clip(CircleShape)
                .background(Brush.verticalGradient(listOf(tint, tint.copy(alpha = 0.72f))))
                .border(1.5.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                .clickable(
                    interactionSource = MutableInteractionSource(),
                    indication = ripple(bounded = true),
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                PowerGlyph(color = EColors.OnAccent, size = 42.dp)
                Spacer(Modifier.height(8.dp))
                Text(
                    label,
                    color = EColors.OnAccent,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 2.sp,
                )
                Text(
                    sublabel,
                    color = EColors.OnAccent.copy(alpha = 0.72f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 18.dp),
                )
            }
        }
    }
}

@Composable
private fun PowerGlyph(color: Color, size: Dp) {
    Canvas(Modifier.size(size)) {
        val stroke = 4.dp.toPx()
        val r = this.size.minDimension * 0.42f
        drawArc(
            color = color,
            startAngle = -55f,
            sweepAngle = 290f,
            useCenter = false,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
            topLeft = Offset(center.x - r, center.y - r),
            size = Size(r * 2, r * 2),
        )
        drawLine(
            color = color,
            start = Offset(center.x, center.y - r - stroke),
            end = Offset(center.x, center.y - r * 0.30f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

// -- hop chain ------------------------------------------------------------

@Composable
fun HopChain(
    nodes: List<Triple<String, String, String>>, // emoji, label, state
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        nodes.forEachIndexed { i, (emoji, label, state) ->
            val color by animateColorAsState(
                when (state) {
                    "up" -> EColors.Accent
                    "wait" -> EColors.Warn
                    "down" -> EColors.Bad
                    else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                },
                label = "hopColor",
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(color.copy(alpha = 0.12f))
                        .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(emoji, fontSize = 18.sp)
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    label,
                    color = color,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(76.dp),
                    textAlign = TextAlign.Center,
                )
            }
            if (i != nodes.lastIndex) {
                Box(
                    Modifier
                        .width(22.dp)
                        .height(1.5.dp)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f))
                )
            }
        }
    }
}

// -- metric tile ----------------------------------------------------------

@Composable
fun MetricTile(
    label: String,
    value: String,
    unit: String? = null,
    modifier: Modifier = Modifier,
    accent: Color = EColors.Accent,
) {
    ECard(modifier, corner = 20.dp) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 13.dp)) {
            Text(
                label.uppercase(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                maxLines = 1,
            )
            Spacer(Modifier.height(3.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    value,
                    color = accent,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                )
                if (unit != null) {
                    Text(
                        unit,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 3.dp, bottom = 2.dp),
                    )
                }
            }
        }
    }
}

/** Tiny bar-style sparkline for live throughput. */
@Composable
fun SpeedBars(values: List<Float>, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        if (values.isEmpty()) {
            val base = 2.dp.toPx()
            drawRoundRect(
                color = color.copy(alpha = 0.18f),
                topLeft = Offset(0f, size.height - base),
                size = Size(size.width, base),
                cornerRadius = CornerRadius(base / 2, base / 2),
            )
            return@Canvas
        }
        val max = values.maxOrNull()?.coerceAtLeast(1f) ?: 1f
        val gap = 2.dp.toPx()
        val barW = ((size.width - gap * (values.size - 1)) / values.size).coerceAtLeast(1f)
        values.forEachIndexed { i, v ->
            val h = (size.height * (v / max)).coerceAtLeast(2.dp.toPx())
            drawRoundRect(
                color = color.copy(alpha = 0.35f + 0.65f * (i + 1f) / values.size),
                topLeft = Offset(i * (barW + gap), size.height - h),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW / 2, barW / 2),
            )
        }
    }
}
