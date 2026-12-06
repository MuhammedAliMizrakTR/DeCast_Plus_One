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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plus.mualiy.larp.one.ui.theme.EColors
import com.plus.mualiy.larp.one.ui.theme.LocalGlass
import com.plus.mualiy.larp.one.ui.theme.LocalPalette
import com.plus.mualiy.larp.one.ui.theme.LocalStyle
import com.plus.mualiy.larp.one.ui.theme.ThemeStyle

/**
 * Component vocabulary shared by the three DeCast One looks.
 *
 * LiquidGlass is emulated with translucent gradients, a hairline specular
 * border and a diagonal sheen over an animated background — no backdrop-blur
 * API is required (Android 12+ only), so the same code renders on API 24.
 */

@Composable
fun AuroraBackground(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val style = LocalStyle.current
    val glass = LocalGlass.current
    val pal = LocalPalette.current
    val dark = glass.dark
    val transition = rememberInfiniteTransition(label = "aurora")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(22_000, easing = LinearEasing), RepeatMode.Reverse),
        label = "drift",
    )
    val drift2 by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(16_000, easing = LinearEasing), RepeatMode.Reverse),
        label = "drift2",
    )

    val base = when (style) {
        ThemeStyle.LIQUID -> if (dark) {
            listOf(EColors.LiquidTop, Color(0xFF0B1A2C), EColors.LiquidBottom)
        } else {
            listOf(EColors.LiquidLightTop, Color(0xFFF0F8FF), EColors.LiquidLightBottom)
        }
        ThemeStyle.MATERIAL -> if (dark) listOf(EColors.GradStart, EColors.GradEnd) else listOf(Color(0xFFEAFBF3), Color(0xFFF8FDFA))
        ThemeStyle.MIUI -> if (dark) listOf(Color(0xFF0A0A0C), Color(0xFF101014)) else listOf(Color(0xFFF5F6F8), Color(0xFFFAFBFC))
    }

    Box(
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(base))
            .drawBehind {
                if (style == ThemeStyle.MIUI) {
                    // HyperOS: one soft cobalt wash at the top.
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(pal.accent.copy(alpha = if (dark) 0.10f else 0.09f), Color.Transparent),
                            center = Offset(size.width * 0.5f, -size.height * 0.05f),
                            radius = size.width * 0.9f,
                        ),
                        radius = size.width * 0.9f,
                        center = Offset(size.width * 0.5f, -size.height * 0.05f),
                    )
                } else {
                    val a = if (style == ThemeStyle.LIQUID) 0.34f else if (dark) 0.15f else 0.20f
                    val b = if (style == ThemeStyle.LIQUID) 0.26f else if (dark) 0.09f else 0.13f
                    blob(
                        center = Offset(size.width * (0.88f - 0.10f * drift), size.height * (0.06f + 0.03f * drift)),
                        radius = size.width * 0.95f,
                        color = pal.accent.copy(alpha = a),
                    )
                    blob(
                        center = Offset(size.width * (0.06f + 0.12f * drift2), size.height * (0.52f + 0.04f * drift)),
                        radius = size.width * 0.80f,
                        color = pal.accent2.copy(alpha = b),
                    )
                    if (style == ThemeStyle.LIQUID) {
                        blob(
                            center = Offset(size.width * (0.55f + 0.18f * drift2), size.height * (0.92f - 0.05f * drift2)),
                            radius = size.width * 0.70f,
                            color = pal.tertiary.copy(alpha = if (dark) 0.22f else 0.16f),
                        )
                    }
                }
            },
    ) { content() }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.blob(center: Offset, radius: Float, color: Color) {
    drawCircle(
        brush = Brush.radialGradient(listOf(color, Color.Transparent), center = center, radius = radius),
        radius = radius,
        center = center,
    )
}

/** Elevated card — flat for M3/MiuiX, frosted glass for LiquidGlass. */
@Composable
fun ECard(
    modifier: Modifier = Modifier,
    corner: Dp = 28.dp,
    fill: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val glass = LocalGlass.current
    val shape = RoundedCornerShape(corner)
    val base = fill ?: MaterialTheme.colorScheme.surfaceContainer
    val background = if (glass.enabled) {
        Brush.linearGradient(listOf(glass.fillTop, glass.fillBottom))
    } else {
        Brush.linearGradient(listOf(base, base))
    }
    Box(
        modifier
            .fillMaxWidth()
            .then(if (glass.enabled) Modifier.shadow(14.dp, shape, clip = false) else Modifier)
            .clip(shape)
            .background(background)
            .then(
                if (glass.enabled) {
                    Modifier.border(
                        1.dp,
                        Brush.linearGradient(
                            listOf(glass.borderTop, glass.borderBottom, glass.borderTop.copy(alpha = 0.35f)),
                        ),
                        shape,
                    )
                } else {
                    Modifier.border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), shape)
                }
            )
            .drawBehind {
                if (glass.enabled) {
                    drawRect(
                        Brush.linearGradient(
                            listOf(glass.sheen, Color.Transparent, Color.White.copy(alpha = glass.sheen.alpha * 0.35f)),
                            start = Offset.Zero,
                            end = Offset(size.width, size.height * 1.35f),
                        )
                    )
                }
            },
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
    iconTint: Color = LocalPalette.current.accent,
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
            val pal = LocalPalette.current
            Box(
                Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(iconTint.copy(alpha = 0.14f)),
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
        letterSpacing = 1.3.sp,
        modifier = modifier.padding(start = 6.dp, top = 22.dp, bottom = 8.dp),
    )
}

@Composable
fun EChip(
    text: String,
    color: Color = LocalPalette.current.accent,
    filled: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val pal = LocalPalette.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = if (filled) color else color.copy(alpha = 0.14f),
    ) {
        Text(
            text,
            color = if (filled) pal.onAccent else color,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.3.sp,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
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
    modifier: Modifier = Modifier,
    size: Dp = 244.dp,
    onClick: () -> Unit,
) {
    val pal = LocalPalette.current
    val glass = LocalGlass.current
    val tint by animateColorAsState(
        when {
            busy -> pal.warn
            active -> pal.accent
            else -> pal.accent2
        },
        animationSpec = tween(500), label = "orbTint",
    )
    val pulse = rememberInfiniteTransition(label = "orb").animateFloat(
        initialValue = 0.96f,
        targetValue = 1.03f,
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
        animationSpec = infiniteRepeatable(tween(11_000, easing = LinearEasing)),
        label = "sweep",
    )

    Box(contentAlignment = Alignment.Center, modifier = modifier.size(size)) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2f
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(tint.copy(alpha = if (glass.enabled) 0.30f else 0.22f), Color.Transparent),
                    center = center,
                    radius = r,
                ),
                radius = r,
                center = center,
            )
        }
        Canvas(Modifier.size(size * 0.84f).rotate(sweep.value)) {
            val radius = this.size.minDimension / 2f - 1.dp.toPx()
            drawArc(
                brush = Brush.sweepGradient(listOf(tint.copy(alpha = 0.05f), tint.copy(alpha = 0.65f), tint.copy(alpha = 0.05f))),
                startAngle = 0f,
                sweepAngle = 300f,
                useCenter = false,
                style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round),
                topLeft = Offset(center.x - radius, center.y - radius),
                size = Size(radius * 2, radius * 2),
            )
            drawCircle(color = tint, radius = 4.dp.toPx(), center = Offset(center.x + radius, center.y))
        }
        val disc = size * 0.655f * breathe
        Box(
            Modifier
                .size(disc)
                .clip(CircleShape)
                .background(
                    if (glass.enabled) {
                        Brush.radialGradient(
                            listOf(
                                tint.copy(alpha = 0.94f),
                                tint.copy(alpha = 0.72f),
                                tint.copy(alpha = 0.44f),
                            ),
                            center = Offset(0.34f, 0.26f).scale(disc.value * 2f),
                            radius = disc.value * 1.35f,
                        )
                    } else {
                        Brush.verticalGradient(listOf(tint, tint.copy(alpha = 0.74f)))
                    }
                )
                .border(1.4.dp, Color.White.copy(alpha = if (glass.enabled) 0.50f else 0.25f), CircleShape)
                .clickable(
                    interactionSource = MutableInteractionSource(),
                    indication = ripple(bounded = true),
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                PowerGlyph(color = pal.onAccent, size = size * 0.165f)
                Spacer(Modifier.height(6.dp))
                Text(
                    label,
                    color = pal.onAccent,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.6.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    sublabel,
                    color = pal.onAccent.copy(alpha = 0.80f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 1.dp),
                )
            }
        }
    }
}

private fun Offset.scale(f: Float) = Offset(x * f, y * f)

@Composable
private fun PowerGlyph(color: Color, size: Dp) {
    Canvas(Modifier.size(size)) {
        val stroke = this.size.minDimension * 0.14f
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
            start = Offset(center.x, center.y - r - stroke * 0.4f),
            end = Offset(center.x, center.y - r * 0.30f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

// -- route chain ----------------------------------------------------------

/**
 * Device → UrbanVPN → WARP → Internet. Uses FlowRow so narrow screens (or
 * large font scales) wrap instead of truncating the labels, which is what the
 * fixed-width 2.1 chain did.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RouteFlow(
    nodes: List<Triple<String, String, String>>, // emoji, label, state
    modifier: Modifier = Modifier,
) {
    val pal = LocalPalette.current
    val idle = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        nodes.forEachIndexed { i, (emoji, label, state) ->
            val color by animateColorAsState(
                when (state) {
                    "up" -> pal.accent
                    "wait" -> pal.warn
                    "down" -> pal.bad
                    else -> idle
                },
                label = "hopColor",
            )
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(color.copy(alpha = 0.10f))
                    .border(0.8.dp, color.copy(alpha = 0.35f), RoundedCornerShape(50))
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(emoji, fontSize = 12.sp)
                Spacer(Modifier.width(5.dp))
                Text(
                    label,
                    color = color,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (i != nodes.lastIndex) {
                Text(
                    "›",
                    color = idle,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 1.dp),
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
    accent: Color = LocalPalette.current.accent,
) {
    ECard(modifier, corner = 22.dp) {
        BoxWithConstraints(Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
            val big = maxWidth > 88.dp
            Column {
                Text(
                    label.uppercase(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        value,
                        color = accent,
                        fontSize = if (big) 18.sp else 15.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (unit != null) {
                        Text(
                            unit,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(start = 2.dp, bottom = 2.dp),
                        )
                    }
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

// -- theme mode glyphs ----------------------------------------------------

/** Hand-drawn stand-ins for the phone / sun / moon icons of the mode switch. */
@Composable
fun ThemeModeGlyph(kind: String, tint: Color, hole: Color, size: Dp = 20.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        val stroke = (s * 0.075f).coerceAtLeast(1.6.dp.toPx())
        when (kind) {
            "light" -> {
                drawCircle(tint, radius = s * 0.20f, style = Stroke(width = stroke))
                repeat(8) { i ->
                    rotate(degrees = i * 45f) {
                        drawLine(
                            tint,
                            start = Offset(center.x, center.y - s * 0.29f),
                            end = Offset(center.x, center.y - s * 0.42f),
                            strokeWidth = stroke,
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }
            "dark" -> {
                // Crescent: full disc minus an offset disc painted with the pill colour.
                val path = Path().apply {
                    addOval(
                        androidx.compose.ui.geometry.Rect(
                            center = Offset(center.x - s * 0.04f, center.y - s * 0.06f),
                            radius = s * 0.30f,
                        )
                    )
                }
                drawPath(path, tint)
                drawCircle(hole, radius = s * 0.27f, center = Offset(center.x + s * 0.16f, center.y - s * 0.14f))
            }
            else -> {
                val w = s * 0.46f
                val h = s * 0.72f
                drawRoundRect(
                    tint,
                    topLeft = Offset(center.x - w / 2, center.y - h / 2),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(s * 0.10f, s * 0.10f),
                    style = Stroke(width = stroke),
                )
                drawLine(
                    tint,
                    start = Offset(center.x - s * 0.07f, center.y + h / 2 - s * 0.10f),
                    end = Offset(center.x + s * 0.07f, center.y + h / 2 - s * 0.10f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

@Composable
fun ThemeModeSwitch(mode: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val glass = LocalGlass.current
    val pal = LocalPalette.current
    val options = listOf(
        Triple("system", "system", "Sistem"),
        Triple("light", "light", "Açık"),
        Triple("dark", "dark", "Koyu"),
    )
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(if (glass.enabled) glass.fillBottom else MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(
                1.dp,
                if (glass.enabled) glass.borderBottom else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                RoundedCornerShape(50),
            )
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEach { (id, kind, label) ->
            val selected = mode == id
            val bg = if (selected) pal.accent else Color.Transparent
            val tint = if (selected) pal.onAccent else pal.accent.copy(alpha = 0.85f)
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(bg)
                    .clickable(
                        interactionSource = MutableInteractionSource(),
                        indication = ripple(bounded = true),
                    ) { onChange(id) }
                    .semantics { contentDescription = label }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                ThemeModeGlyph(kind = kind, tint = tint, hole = pal.accent, size = 21.dp)
            }
        }
    }
}

// -- dropdowns ------------------------------------------------------------

/**
 * A settings row that opens a menu. [allowCustom] adds an "Özel…" entry; the
 * actual text-entry dialog lives in the caller so this stays presentational.
 */
@Composable
fun DropdownSetting(
    title: String,
    subtitle: String?,
    valueLabel: String,
    options: List<Pair<String, String>>,
    selectedId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    allowCustom: Boolean = false,
    customLabel: String = "Özel…",
    onCustom: (() -> Unit)? = null,
) {
    val pal = LocalPalette.current
    var open by remember { mutableStateOf(false) }
    Box(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = MutableInteractionSource(),
                    indication = ripple(),
                ) { open = true }
                .padding(horizontal = 18.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(pal.accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = null, tint = pal.accent, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(14.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        subtitle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(pal.accent.copy(alpha = 0.14f))
                    .clickable(
                        interactionSource = MutableInteractionSource(),
                        indication = ripple(bounded = true),
                    ) { open = true }
                    .padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    valueLabel,
                    color = pal.accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Icon(
                    Icons.Filled.KeyboardArrowDown,
                    contentDescription = "Seçenekler",
                    tint = pal.accent,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (id, label) ->
                DropdownMenuItem(
                    text = {
                        Text(
                            label,
                            fontWeight = if (id == selectedId) FontWeight.Bold else FontWeight.Normal,
                            color = if (id == selectedId) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    },
                    onClick = {
                        open = false
                        onSelect(id)
                    },
                )
            }
            if (allowCustom && onCustom != null) {
                DropdownMenuItem(
                    text = { Text(customLabel) },
                    onClick = {
                        open = false
                        onCustom()
                    },
                )
            }
        }
    }
}
