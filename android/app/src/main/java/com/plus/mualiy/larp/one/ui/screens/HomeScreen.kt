package com.plus.mualiy.larp.one.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plus.mualiy.larp.one.R
import com.plus.mualiy.larp.one.core.net.ColoDb
import com.plus.mualiy.larp.one.ui.MainViewModel
import com.plus.mualiy.larp.one.ui.ScreenBottomPadding
import com.plus.mualiy.larp.one.ui.expressive.ECard
import com.plus.mualiy.larp.one.ui.expressive.EChip
import com.plus.mualiy.larp.one.ui.expressive.EDot
import com.plus.mualiy.larp.one.ui.expressive.MetricTile
import com.plus.mualiy.larp.one.ui.expressive.PowerOrb
import com.plus.mualiy.larp.one.ui.expressive.RouteFlow
import com.plus.mualiy.larp.one.ui.expressive.SpeedBars
import com.plus.mualiy.larp.one.ui.theme.LocalPalette
import com.plus.mualiy.larp.one.vpn.LarpVpnService
import com.plus.mualiy.larp.one.vpn.VpnController
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun HomeScreen(
    vm: MainViewModel,
    onConnect: (String?) -> Unit,
    onBrowseCountries: () -> Unit,
    onOpenSettings: () -> Unit = {},
) {
    val state by VpnController.state.collectAsState()
    val ui by vm.ui.collectAsState()
    val pal = LocalPalette.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.connectedAt) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val rxHistory = remember { mutableStateListOf<Float>() }
    val txHistory = remember { mutableStateListOf<Float>() }
    LaunchedEffect(state.rxSpeed) {
        rxHistory.add(state.rxSpeed.toFloat().coerceAtLeast(0f))
        if (rxHistory.size > 18) rxHistory.removeAt(0)
    }
    LaunchedEffect(state.txSpeed) {
        txHistory.add(state.txSpeed.toFloat().coerceAtLeast(0f))
        if (txHistory.size > 18) txHistory.removeAt(0)
    }

    val connected = state.status == VpnController.Status.CONNECTED
    val busy = state.isBusy
    val error = state.status == VpnController.Status.ERROR
    val statusColor = when {
        connected -> pal.accent
        busy -> pal.warn
        error -> pal.bad
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val statusText = when (state.status) {
        VpnController.Status.CONNECTED -> "BAĞLI"
        VpnController.Status.CONNECTING -> "BAĞLANIYOR"
        VpnController.Status.VERIFYING -> "DOĞRULANIYOR"
        VpnController.Status.RETRYING -> "YENİDEN DENENİYOR"
        VpnController.Status.ERROR -> "HATA"
        VpnController.Status.DISCONNECTED -> "HAZIR"
    }
    val requestedCode = state.country ?: ui.lastCountry
    val displayCode = state.exitLoc ?: requestedCode
    val countryName = when {
        displayCode != null && requestedCode != null && !displayCode.equals(requestedCode, true) ->
            "${ColoDb.countryName(requestedCode)} → ${displayCode.uppercase()}"
        displayCode != null -> ColoDb.countryName(displayCode)
        else -> "En hızlı WARP"
    }
    val flag = if (displayCode != null) ColoDb.flag(displayCode) else "🌐"

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Spacer(Modifier.height(10.dp)) }

        // -- header ---------------------------------------------------------
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(R.drawable.ic_mark),
                    contentDescription = null,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(15.dp)),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "DeCast One",
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-0.6).sp,
                        maxLines = 1,
                    )
                    Text(
                        "İki katmanlı gizlilik · UrbanVPN → WARP",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                EChip("v2.2.2", pal.accent)
            }
        }

        // -- hero -----------------------------------------------------------
        item {
            ECard(corner = 36.dp) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp, bottom = 16.dp, start = 12.dp, end = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(statusColor.copy(alpha = 0.14f))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        EDot(statusColor)
                        Spacer(Modifier.width(7.dp))
                        Text(
                            statusText,
                            color = statusColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.1.sp,
                            maxLines = 1,
                        )
                        if (connected) {
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "· ${state.transportShort}",
                                color = statusColor.copy(alpha = 0.85f),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    BoxWithConstraints {
                        val orb = minOf(maxWidth * 0.66f, 232.dp)
                        PowerOrb(
                            active = connected,
                            busy = busy,
                            label = when {
                                connected -> "DURDUR"
                                busy -> "BEKLE"
                                else -> "BAŞLAT"
                            },
                            size = orb,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (connected || busy) {
                                    LarpVpnService.stop(context)
                                } else {
                                    onConnect(requestedCode)
                                }
                            },
                        )
                    }

                    // Detail lives outside the orb: long phases (WireGuard
                    // endpoints, errors) can never overflow the circle.
                    Spacer(Modifier.height(2.dp))
                    Text(
                        when {
                            connected -> sessionTime(state.connectedAt, now)
                            busy -> state.phase ?: "bağlanıyor…"
                            error -> state.message ?: "bağlantı kurulamadı"
                            else -> "dokun ve bağlan"
                        },
                        color = if (error) pal.bad else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 15.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp),
                    )

                    Spacer(Modifier.height(8.dp))

                    Row(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(
                                interactionSource = MutableInteractionSource(),
                                indication = ripple(bounded = true),
                                onClick = onBrowseCountries,
                            )
                            .background(pal.accent.copy(alpha = 0.10f))
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(flag, fontSize = 17.sp)
                        Spacer(Modifier.width(7.dp))
                        Text(
                            countryName,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Ülke seç",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        // -- error / phase --------------------------------------------------
        if (error && state.message != null) {
            item {
                Text(
                    state.message ?: "",
                    color = pal.bad,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                )
            }
        }

        // -- live metrics ----------------------------------------------------
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                MetricTile(
                    "İndirme",
                    speed(state.rxSpeed),
                    "/s",
                    Modifier.weight(1f),
                    accent = pal.accent,
                )
                MetricTile(
                    "Yükleme",
                    speed(state.txSpeed),
                    "/s",
                    Modifier.weight(1f),
                    accent = pal.accent2,
                )
                MetricTile(
                    if (connected) "Süre" else "Deneme",
                    if (connected) sessionTime(state.connectedAt, now) else "${state.round}",
                    null,
                    Modifier.weight(1f),
                    accent = pal.tertiary,
                )
            }
        }

        // -- throughput + route ---------------------------------------------
        item {
            ECard(corner = 26.dp) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Canlı trafik",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            "${bytes(state.rxBytes)} ↓ · ${bytes(state.txBytes)} ↑",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(10.dp))

                    SpeedLine(
                        label = "İndirme",
                        value = "${speed(state.rxSpeed)}/s",
                        history = rxHistory.toList(),
                        color = pal.accent,
                    )
                    Spacer(Modifier.height(8.dp))
                    SpeedLine(
                        label = "Yükleme",
                        value = "${speed(state.txSpeed)}/s",
                        history = txHistory.toList(),
                        color = pal.accent2,
                    )

                    Spacer(Modifier.height(12.dp))
                    RouteFlow(nodes = hopNodes(state, connected))

                    val endpoint = state.endpoint
                    if (!endpoint.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            endpoint,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        // -- quality of life -------------------------------------------------
        item {
            ECard(corner = 24.dp) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Otomatik yeniden bağlan",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        Text(
                            "Tünel düşerse aynı ülkeye geri döner",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            maxLines = 2,
                        )
                    }
                    Switch(
                        checked = ui.autoReconnect,
                        onCheckedChange = { vm.setAutoReconnect(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = pal.onAccent,
                            checkedTrackColor = pal.accent,
                        ),
                    )
                }
            }
        }

        item {
            Text(
                "UrbanVPN katmanı trafik istatistiği toplayabilir; WARP katmanı içeriği şifreler.",
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                fontSize = 10.sp,
                lineHeight = 14.sp,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }

        item { Spacer(Modifier.height(ScreenBottomPadding)) }
    }
}

/** One labelled throughput lane: numeric value + sparkline, full width. */
@Composable
private fun SpeedLine(label: String, value: String, history: List<Float>, color: androidx.compose.ui.graphics.Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(80.dp)) {
            Text(
                label.uppercase(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                maxLines = 1,
            )
            Text(
                value,
                color = color,
                fontSize = 13.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        SpeedBars(
            values = history,
            color = color,
            modifier = Modifier
                .weight(1f)
                .height(28.dp),
        )
    }
}

private fun hopNodes(state: VpnController.ConnectionInfo, connected: Boolean): List<Triple<String, String, String>> {
    val urbanActive = state.transport == VpnController.Transport.URBAN_WG.id ||
        state.transport == VpnController.Transport.URBAN_HTTPS.id
    val urbanHop = state.hops.firstOrNull { it.id == "urban" }
    val warpHop = state.hops.firstOrNull { it.id == "warp" }
    val city = state.country ?: state.exitLoc
    return listOf(
        Triple("📱", "Cihaz", "up"),
        Triple(
            "🛡️",
            if (urbanActive && city != null) "UrbanVPN $city"
            else if (urbanActive) "UrbanVPN"
            else "Doğrudan",
            if (urbanActive) (urbanHop?.state ?: "up") else "idle",
        ),
        Triple("⚡", "WARP", warpHop?.state ?: if (connected) "up" else "idle"),
        Triple("🌍", "İnternet", if (connected) "up" else "idle"),
    )
}

private fun sessionTime(since: Long, now: Long): String {
    if (since <= 0) return "—"
    val s = ((now - since) / 1000).coerceAtLeast(0)
    val h = s / 3600
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, (s % 3600) / 60, s % 60)
    } else {
        String.format(Locale.US, "%02d:%02d", s / 60, s % 60)
    }
}

private fun speed(bytesPerSec: Long): String = when {
    bytesPerSec < 1024 -> "$bytesPerSec"
    bytesPerSec < 1024 * 1024 -> String.format(Locale.US, "%.0fK", bytesPerSec / 1024.0)
    else -> String.format(Locale.US, "%.1fM", bytesPerSec / 1048576.0)
}

private fun bytes(v: Long): String = when {
    v < 1024 -> "$v B"
    v < 1024 * 1024 -> String.format(Locale.US, "%.0f KB", v / 1024.0)
    v < 1024L * 1024 * 1024 -> String.format(Locale.US, "%.1f MB", v / 1048576.0)
    else -> String.format(Locale.US, "%.2f GB", v / 1073741824.0)
}
