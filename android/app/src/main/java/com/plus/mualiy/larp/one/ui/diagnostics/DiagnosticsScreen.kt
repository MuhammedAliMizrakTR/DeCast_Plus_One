package com.plus.mualiy.larp.one.ui.diagnostics

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plus.mualiy.larp.one.core.net.ColoDb
import com.plus.mualiy.larp.one.ui.MainViewModel
import com.plus.mualiy.larp.one.ui.ScreenSpacer
import com.plus.mualiy.larp.one.ui.expressive.ECard
import com.plus.mualiy.larp.one.ui.expressive.ECardRow
import com.plus.mualiy.larp.one.ui.expressive.EChip
import com.plus.mualiy.larp.one.ui.expressive.ESectionTitle
import com.plus.mualiy.larp.one.ui.theme.EColors
import com.plus.mualiy.larp.one.vpn.VpnController
import java.util.Locale

@Composable
fun DiagnosticsScreen(vm: MainViewModel, onBrowseCountries: () -> Unit) {
    val ui by vm.ui.collectAsState()
    val state by VpnController.state.collectAsState()
    val clipboard = LocalClipboardManager.current

    val alive = ui.scanResults.count { it.alive }

    LazyColumn(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
    ) {
        item {
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Ağ",
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-0.6).sp,
                    )
                    Text(
                        "Uç taraması, rota ve teşhis kayıtları",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                EChip(if (state.isConnected) "CANLI" else "BOŞTA", if (state.isConnected) EColors.Accent else EColors.TextFaint)
            }
            Spacer(Modifier.height(16.dp))
        }

        item {
            ECard(corner = 26.dp) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "WARP uç noktaları",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                if (ui.scanning) "Taranıyor… ${ui.scanResults.size} sonuç"
                                else "${alive} canlı · ${ui.scanResults.size} prob",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.5.sp,
                            )
                        }
                        ScanButton(busy = ui.scanning) { vm.scan() }
                    }
                    if (ui.message != null) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            ui.message ?: "",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        EChip("Mod · ${modeLabel(ui.transportMode)}", EColors.Accent2)
                        EChip("DNS · ${ui.dns}", EColors.Tertiary)
                        EChip("MTU · 1280", EColors.TextDim)
                    }
                }
            }
        }

        item {
            ESectionTitle("Aktif rota")
            ECard(corner = 24.dp) {
                ECardRow(
                    icon = Icons.Filled.Info,
                    title = if (state.isConnected) state.transportLabel else "Bağlantı yok",
                    subtitle = when {
                        state.isConnected ->
                            "${state.flag} ${ColoDb.countryName(state.exitLoc)} · colo ${state.colo ?: "—"}"
                        state.phase != null -> state.phase
                        else -> "Bağlantı kurulunca rota burada görünür"
                    },
                    trailing = {
                        if (state.isConnected) {
                            EChip("UP", EColors.Accent, filled = true)
                        }
                    },
                )
                if (state.endpoint != null) {
                    RouteRow("Uç nokta", state.endpoint ?: "")
                }
                if (state.exitIp != null) {
                    RouteRow("Çıkış IP", state.exitIp ?: "")
                }
                RouteRow("Round", "${state.round} · deneme ${state.attempt}/${state.maxAttempts.coerceAtLeast(0)}")
            }
        }

        item {
            ESectionTitle("Teşhis kayıtları")
            ECard(corner = 24.dp) {
                if (state.logs.isEmpty()) {
                    Text(
                        "Henüz kayıt yok.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(18.dp),
                    )
                } else {
                    for (line in state.logs.take(12)) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text(
                                line.time,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.width(58.dp),
                            )
                            Text(
                                line.text,
                                color = when (line.level) {
                                    "error" -> EColors.Bad
                                    "warn" -> EColors.Warn
                                    "ok" -> EColors.Accent
                                    else -> MaterialTheme.colorScheme.onSurface
                                },
                                fontSize = 10.5.sp,
                                lineHeight = 14.sp,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(0.dp))
                        .clickable(
                            interactionSource = MutableInteractionSource(),
                            indication = null,
                        ) {
                            clipboard.setText(
                                AnnotatedString(
                                    buildString {
                                        appendLine("DeCast One v2.1 diagnostics")
                                        appendLine("mode=${ui.transportMode} dns=${ui.dns}")
                                        appendLine("status=${state.status} transport=${state.transport}")
                                        appendLine("endpoint=${state.endpoint} exit=${state.exitLoc}/${state.exitIp}")
                                        state.logs.forEach { appendLine("${it.time} ${it.level} ${it.text}") }
                                    }
                                )
                            )
                        }
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(
                        "Kayıtları kopyala",
                        color = EColors.Accent2,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        if (ui.scanResults.isNotEmpty()) {
            item { ESectionTitle("Tarama sonuçları") }
            items(ui.scanResults.take(40), key = { it.candidate.label }) { r ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (r.alive) EColors.Accent else EColors.TextFaint)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        r.candidate.label,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        r.rttMs?.let { String.format(Locale.US, "%.0f ms", it) } ?: "—",
                        color = if (r.alive) EColors.Accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.height(6.dp))
            }
        }

        item {
            Spacer(Modifier.height(16.dp))
            ECardRow(
                icon = Icons.Filled.Warning,
                title = "Ülke doğrulanmadı mı?",
                subtitle = "Ülke listesinden farklı bir çıkış seçin; her deneme öğrenilir.",
                onClick = onBrowseCountries,
                iconTint = EColors.Warn,
            )
            ScreenSpacer()
        }
    }
}

@Composable
private fun RouteRow(label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 5.dp)
    ) {
        Text(
            label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
            modifier = Modifier.width(86.dp),
        )
        Text(
            value,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
        )
    }
}

@Composable
private fun ScanButton(busy: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .clickable(
                interactionSource = MutableInteractionSource(),
                indication = null,
                onClick = if (busy) ({}) else onClick,
            )
            .background(if (busy) MaterialTheme.colorScheme.surfaceContainerHigh else EColors.Accent)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.Refresh,
            contentDescription = null,
            tint = if (busy) MaterialTheme.colorScheme.onSurfaceVariant else EColors.OnAccent,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            if (busy) "Taranıyor" else "Tara",
            color = if (busy) MaterialTheme.colorScheme.onSurfaceVariant else EColors.OnAccent,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

private fun modeLabel(mode: String): String = when (mode) {
    "auto" -> "Oto"
    "urban" -> "Urban"
    "wireguard" -> "WG"
    "masque" -> "MASQUE"
    "proxy" -> "HTTPS"
    else -> mode
}
