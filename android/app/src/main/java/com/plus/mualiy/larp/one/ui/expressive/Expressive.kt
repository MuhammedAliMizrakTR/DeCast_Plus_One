package com.plus.mualiy.larp.one.ui.expressive

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plus.mualiy.larp.one.ui.theme.EColors

/**
 * Material 3 Expressive component kit: chunky rounded surfaces, vibrant
 * accents, hop-chain visual and a big round power button.
 */

@Composable
fun EBackground(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(0.dp) // background handled by theme; placeholder for gradients
    )
}

@Composable
fun ECard(
    modifier: Modifier = Modifier,
    fill: Color = MaterialTheme.colorScheme.surfaceContainer,
    cornerRadius: androidx.compose.ui.unit.Dp = 26.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(cornerRadius),
        color = fill,
    ) {
        Column(content = content)
    }
}

@Composable
fun ESectionTitle(text: String) {
    Text(
        text,
        color = EColors.Accent,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.6.sp,
        modifier = Modifier.padding(start = 4.dp, top = 20.dp, bottom = 10.dp),
    )
}

@Composable
fun ERow(
    title: String,
    subtitle: String? = null,
    leadingEmoji: String? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clickable(
                    interactionSource = MutableInteractionSource(),
                    indication = androidx.compose.material3.ripple(),
                    onClick = onClick,
                ) else Modifier
            )
            .padding(horizontal = 18.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingEmoji != null) {
            Text(leadingEmoji, fontSize = 22.sp)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = EColors.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            if (subtitle != null) {
                Text(subtitle, color = EColors.TextDim, fontSize = 12.sp)
            }
        }
        if (trailing != null) trailing()
    }
}

@Composable
fun EChip(text: String, color: Color = EColors.Accent, dim: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (dim) Color(0xFF242C28) else color.copy(alpha = 0.16f),
    ) {
        Text(
            text,
            color = if (dim) EColors.TextDim else color,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
fun EButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(52.dp),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = EColors.Accent,
            contentColor = EColors.OnAccent,
        ),
    ) {
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun ETonalButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(52.dp),
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = EColors.SurfaceHi,
            contentColor = EColors.Text,
        ),
    ) {
        Text(text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun ESwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Switch(checked = checked, onCheckedChange = onCheckedChange)
}

// -- power button ---------------------------------------------------------

@Composable
fun EPowerButton(active: Boolean, busy: Boolean, label: String, onClick: () -> Unit) {
    val glow by animateColorAsState(
        when {
            busy -> EColors.Warn
            active -> EColors.Ok
            else -> EColors.Accent
        },
        label = "glow",
    )
    Box(contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(196.dp)
                .clip(CircleShape)
                .background(glow.copy(alpha = 0.10f))
                .border(1.5.dp, glow.copy(alpha = 0.30f), CircleShape)
        )
        Box(
            Modifier
                .size(152.dp)
                .shadow(10.dp, CircleShape)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(listOf(glow, glow.copy(alpha = 0.78f)))
                )
                .clickable(
                    interactionSource = MutableInteractionSource(),
                    indication = null,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("⏻", color = EColors.OnAccent, fontSize = 42.sp, fontWeight = FontWeight.Light)
                Text(
                    label,
                    color = EColors.OnAccent,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.4.sp,
                )
            }
        }
    }
}

// -- hop chain visual -----------------------------------------------------

@Composable
fun EHopChain(
    nodes: List<Triple<String, String, String>>, // (emoji, label, state)
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        nodes.forEachIndexed { i, (emoji, label, state) ->
            HopNode(emoji, label, state)
            if (i != nodes.lastIndex) {
                Text(
                    "  →  ",
                    color = EColors.TextFaint,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun HopNode(emoji: String, label: String, state: String) {
    val c by animateColorAsState(
        when (state) {
            "up" -> EColors.Ok
            "wait" -> EColors.Warn
            "down" -> EColors.Bad
            else -> EColors.TextFaint
        },
        label = "hop",
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(52.dp)
                .shadow(4.dp, RoundedCornerShape(20.dp))
                .clip(RoundedCornerShape(20.dp))
                .background(c.copy(alpha = 0.18f))
                .border(1.5.dp, c.copy(alpha = 0.55f), RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(emoji, fontSize = 21.sp)
        }
        Spacer(Modifier.height(5.dp))
        Text(label, color = c, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

// -- stat tile ------------------------------------------------------------

@Composable
fun EStatTile(title: String, value: String, modifier: Modifier = Modifier) {
    ECard(modifier) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 13.dp)) {
            Text(title, color = EColors.TextFaint, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(value, color = EColors.Text, fontSize = 18.sp, fontWeight = FontWeight.Black)
        }
    }
}
