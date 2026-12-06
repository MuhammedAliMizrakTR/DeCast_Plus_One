package com.plus.mualiy.larp.one.ui.miui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plus.mualiy.larp.one.ui.theme.MiuiColors

/**
 * MIUI/HyperOS ("miuix") component kit: solid rounded cards, grouped list
 * rows, MIUI switches, chips, a big power button and a floating dock.
 */

// -- surfaces -------------------------------------------------------------

@Composable
fun MiuiBackground(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF101218), MiuiColors.Bg, MiuiColors.Bg),
                )
            )
    )
}

@Composable
fun MiuiCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    fill: Color = MiuiColors.Card,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .shadow(0.dp, RoundedCornerShape(cornerRadius))
            .clip(RoundedCornerShape(cornerRadius))
            .background(fill)
            .border(0.5.dp, MiuiColors.Divider, RoundedCornerShape(cornerRadius))
            .padding(vertical = 6.dp),
        content = content,
    )
}

// -- rows -----------------------------------------------------------------

@Composable
fun MiuiRow(
    title: String,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val base = Modifier
        .fillMaxWidth()
        .then(
            if (onClick != null) Modifier.clickable(
                interactionSource = MutableInteractionSource(),
                indication = androidx.compose.material3.ripple(),
                onClick = onClick,
            ) else Modifier
        )
        .padding(horizontal = 16.dp, vertical = 12.dp)
    Row(base, verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = MiuiColors.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            if (subtitle != null) {
                Text(subtitle, color = MiuiColors.TextDim, fontSize = 12.sp)
            }
        }
        if (trailing != null) trailing()
    }
}

@Composable
fun MiuiDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp)
            .height(0.6.dp)
            .background(MiuiColors.Divider)
    )
}

@Composable
fun MiuiSectionTitle(text: String) {
    Text(
        text.uppercase(),
        color = MiuiColors.TextFaint,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 8.dp),
    )
}

// -- controls -------------------------------------------------------------

@Composable
fun MiuiButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Boolean = true,
    enabled: Boolean = true,
) {
    val bg by animateColorAsState(
        when {
            !enabled -> MiuiColors.CardHi
            accent -> MiuiColors.Accent
            else -> MiuiColors.CardHi
        },
        label = "btnBg",
    )
    Box(
        modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (accent && enabled) Color.White else MiuiColors.TextDim,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun MiuiSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val track by animateColorAsState(
        if (checked) MiuiColors.Accent else Color(0xFF3A3A3C), label = "track",
    )
    val thumb by animateDpAsState(if (checked) 24.dp else 4.dp, label = "thumb")
    Box(
        Modifier
            .width(46.dp)
            .height(28.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(track)
            .clickable(
                interactionSource = MutableInteractionSource(),
                indication = null,
            ) { onCheckedChange(!checked) },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .padding(start = thumb)
                .size(22.dp)
                .shadow(2.dp, CircleShape)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

@Composable
fun MiuiChip(text: String, color: Color = MiuiColors.Accent, dim: Boolean = false) {
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (dim) Color(0xFF232326) else color.copy(alpha = 0.18f))
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(text, color = if (dim) MiuiColors.TextDim else color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

// -- hero power button ----------------------------------------------------

@Composable
fun MiuiPowerButton(
    active: Boolean,
    busy: Boolean,
    label: String,
    onClick: () -> Unit,
) {
    val ring by animateFloatAsState(if (active) 1f else 0f, label = "ring")
    val glow by animateColorAsState(
        when {
            busy -> MiuiColors.Warn
            active -> MiuiColors.Ok
            else -> MiuiColors.Accent
        },
        label = "glow",
    )
    Box(contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(190.dp)
                .clip(CircleShape)
                .background(glow.copy(alpha = 0.10f + 0.10f * ring))
                .border(1.2.dp, glow.copy(alpha = 0.35f + 0.35f * ring), CircleShape),
        )
        Box(
            Modifier
                .size(148.dp)
                .shadow(8.dp, CircleShape)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(glow.copy(alpha = 0.92f), glow.copy(alpha = 0.72f))
                    )
                )
                .clickable(
                    interactionSource = MutableInteractionSource(),
                    indication = null,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("⏻", color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.Light)
                Spacer(Modifier.height(2.dp))
                Text(
                    label,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                )
            }
        }
    }
}

// -- dock -----------------------------------------------------------------

@Composable
fun MiuiDock(selected: Int, items: List<Pair<String, String>>, onSelect: (Int) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp)
            .shadow(6.dp, RoundedCornerShape(24.dp))
            .clip(RoundedCornerShape(24.dp))
            .background(MiuiColors.Card)
            .border(0.5.dp, MiuiColors.Divider, RoundedCornerShape(24.dp))
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        items.forEachIndexed { i, (glyph, title) ->
            val sel = i == selected
            Column(
                Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(
                        interactionSource = MutableInteractionSource(),
                        indication = null,
                    ) { onSelect(i) }
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    glyph,
                    fontSize = 18.sp,
                    color = if (sel) MiuiColors.Accent else MiuiColors.TextFaint,
                )
                Text(
                    title,
                    fontSize = 10.sp,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                    color = if (sel) MiuiColors.Accent else MiuiColors.TextFaint,
                )
            }
        }
    }
}
