package com.plus.mualiy.larp.one.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plus.mualiy.larp.one.core.net.ColoDb
import com.plus.mualiy.larp.one.ui.MainViewModel
import com.plus.mualiy.larp.one.ui.ScreenSpacer
import com.plus.mualiy.larp.one.ui.expressive.ECard
import com.plus.mualiy.larp.one.ui.expressive.EChip
import com.plus.mualiy.larp.one.ui.expressive.EDot
import com.plus.mualiy.larp.one.ui.expressive.HopChain
import com.plus.mualiy.larp.one.ui.expressive.MetricTile
import com.plus.mualiy.larp.one.ui.expressive.PowerOrb
import com.plus.mualiy.larp.one.ui.expressive.SpeedBars
import com.plus.mualiy.larp.one.ui.theme.EColors
import com.plus.mualiy.larp.one.vpn.LarpVpnService
import com.plus.mualiy.larp.one.vpn.VpnController
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun HomeScreen(
    vm: MainViewModel,
    onConnect: (String?) -> Unit,
    onBrowseCountries: () -> Unit,
) {
    val state by VpnController.state.collectAsState()
    val ui by vm.ui.collectAsState()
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
        if (rxHistory.size > 16) rxHistory.removeAt(0)
    }
    LaunchedEffect(state.txSpeed) {
        txHistory.add(state.txSpeed.toFloat().coerceAtLeast(0f))
        if (txHistory.size > 16) txHistory.removeAt(0)
    }

    val connected = state.status == VpnController.Status.CONNECTED
    val busy = state.isBusy
    val error = state.status == VpnController.Status.ERROR
    val statusColor = when {
        connected -> EColors.Accent
        busy -> EColors.Warn
        error -> EColors.Bad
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
    val countryCode = state.exitLoc ?: state.country ?: ui.lastCountry
    val countryName = if (countryCode != null) ColoDb.countryName(countryCode) else "En hızlı WARP"
    val flag = if (countryCode != null) ColoDb.flag(countryCode) else "🌐"

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(14.dp))

        // -- header ---------------------------------------------------------
        Row(verticalAlignment = Alignment.CenterVertically) {
            LogoMark()
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "DeCast One",
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.6).sp,
                )
                Text(
                    "İki katmanlı gizlilik · UrbanVPN → WARP",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            EChip("v2.1", EColors.Accent2)
        }

        Spacer(Modifier.height(18.dp))

        // -- hero -----------------------------------------------------------
        ECard(corner = 36.dp, fill = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 20.dp, bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(statusColor.copy(alpha = 0.12f))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    EDot(statusColor)
                    Spacer(Modifier.width(7.dp))
                    Text(
                        statusText,
                        color = statusColor,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 1.2.sp,
                    )
                    if (connected) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "· ${state.transportShort}",
                            color = statusColor.copy(alpha = 0.8f),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                PowerOrb(
                    active = connected,
                    busy = busy,
                    label = when {
                        connected -> "DURDUR"
                        busy -> "BEKLE"
                        else -> "BAŞLAT"
                    },
                    sublabel = when {
                        connected -> sessionTime(state.connectedAt, now)
                        busy -> (state.phase ?: "bağlanıyor").take(24)
                        else -> "dokun ve bağlan"
                    },
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (connected || busy) {
                            LarpVpnService.stop(context)
                        } else {
                            onConnect(countryCode)
                        }
                    },
                )

                Spacer(Modifier.height(6.dp))

                // country selector pill
                Row(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(
                            interactionSource = MutableInteractionSource(),
                            indication = null,
                            onClick = onBrowseCountries,
                        )
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(flag, fontSize = 18.sp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        countryName,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        Icons.Filled.KeyboardArrowRight,
                        contentDescription = "Ülke seç",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        if (state.message != null && error) {
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = EColors.Bad.copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    state.message ?: "",
                    color = EColors.Bad,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        } else if (busy && state.phase != null) {
            Spacer(Modifier.height(10.dp))
            Text(
                state.phase ?: "",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(16.dp))

        // -- live metrics ---------------------------------------------------
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile(
                "İndirme",
                speed(state.rxSpeed),
                "/s",
                Modifier.weight(1f),
                accent = EColors.Accent,
            )
            MetricTile(
                "Yükleme",
                speed(state.txSpeed),
                "/s",
                Modifier.weight(1f),
                accent = EColors.Accent2,
            )
            MetricTile(
                if (connected) "Süre" else "Deneme",
                if (connected) sessionTime(state.connectedAt, now) else "${state.round}",
                null,
                Modifier.weight(1f),
                accent = EColors.Tertiary,
            )
        }

        Spacer(Modifier.height(12.dp))

        // -- throughput + route --------------------------------------------
        ECard(corner = 24.dp) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Canlı trafik",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        "${bytes(state.rxBytes)} ↓ · ${bytes(state.txBytes)} ↑",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SpeedBars(rxHistory.toList(), EColors.Accent, Modifier.weight(1f).height(34.dp))
                    SpeedBars(txHistory.toList(), EColors.Accent2, Modifier.weight(1f).height(34.dp))
                }
                Spacer(Modifier.height(14.dp))
                HopChain(nodes = hopNodes(state, connected))
                if (state.endpoint != null || connected) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        state.endpoint ?: "",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        // -- quality of life ------------------------------------------------
        Spacer(Modifier.height(20.dp))
        Text(
            "HAZIR KOMUTLAR",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.4.sp,
            modifier = Modifier.padding(start = 6.dp, bottom = 8.dp),
        )

        ECard(corner = 24.dp) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Otomatik yeniden bağlan",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "Tünel düşerse aynı ülkeye geri döner",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.5.sp,
                    )
                }
                Switch(
                    checked = ui.autoReconnect,
                    onCheckedChange = { vm.setAutoReconnect(it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = EColors.OnAccent,
                        checkedTrackColor = EColors.Accent,
                    ),
                )
            }
        }

        if (ui.recents.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            ECard(corner = 24.dp) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = null,
                            tint = EColors.Accent2,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            "Son kullanılan",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (code in ui.recents.take(4)) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.clickable(
                                    interactionSource = MutableInteractionSource(),
                                    indication = null,
                                ) { onConnect(code) },
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(ColoDb.flag(code), fontSize = 14.sp)
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        code,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (ui.favorites.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            ECard(corner = 24.dp) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Star,
                            contentDescription = null,
                            tint = EColors.Warn,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            "Favoriler",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (code in ui.favorites.take(4)) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = EColors.Accent.copy(alpha = 0.12f),
                                modifier = Modifier.clickable(
                                    interactionSource = MutableInteractionSource(),
                                    indication = null,
                                ) { onConnect(code) },
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(ColoDb.flag(code), fontSize = 14.sp)
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        ColoDb.countryName(code),
                                        color = EColors.Accent,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Text(
            "UrbanVPN katmanı trafik istatistiği toplayabilir; WARP katmanı içeriği şifreler.",
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
            fontSize = 10.5.sp,
            lineHeight = 14.sp,
            modifier = Modifier.padding(horizontal = 8.dp),
        )

        ScreenSpacer()
    }
}

@Composable
private fun LogoMark() {
    Box(
        Modifier
            .size(46.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.linearGradient(
                    listOf(EColors.Accent, EColors.Accent2)
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(28.dp)) {
            val c = Color(0xFF06231A)
            drawCircle(color = c, radius = size.minDimension * 0.30f, style = Stroke(width = 2.6.dp.toPx()))
            drawCircle(color = c, radius = 2.6.dp.toPx(), center = center)
            drawLine(
                c, Offset(center.x, 0f), Offset(center.x, size.height * 0.18f),
                strokeWidth = 2.6.dp.toPx(), cap = StrokeCap.Round,
            )
            drawLine(
                c, Offset(center.x, size.height * 0.82f), Offset(center.x, size.height),
                strokeWidth = 2.6.dp.toPx(), cap = StrokeCap.Round,
            )
        }
    }
}

private fun hopNodes(state: VpnController.ConnectionInfo, connected: Boolean): List<Triple<String, String, String>> {
    val urban = state.hops.firstOrNull { it.id == "urban" }
    val warp = state.hops.firstOrNull { it.id == "warp" }
    val urbanActive = state.transport == VpnController.Transport.URBAN_WG.id ||
        state.transport == VpnController.Transport.URBAN_HTTPS.id
    val urbanState = urban?.state
    return listOf(
        Triple("📱", "Cihaz", "up"),
        Triple(
            "🛡️",
            when {
                urban != null -> urban.label.take(16)
                urbanActive -> "UrbanVPN"
                else -> "Doğrudan"
            },
            when {
                urbanState != null && urbanState != "idle" -> urbanState
                urbanActive -> "wait"
                else -> "idle"
            },
        ),
        Triple("⚡", "WARP", if (connected) "up" else (warp?.state ?: "idle")),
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
    bytesPerSec < 1024 * 1024 -> String.format(Locale.US, "%.0f", bytesPerSec / 1024.0)
    else -> String.format(Locale.US, "%.1f", bytesPerSec / 1048576.0)
}

private fun bytes(v: Long): String = when {
    v < 1024 -> "$v B"
    v < 1024 * 1024 -> String.format(Locale.US, "%.0f KB", v / 1024.0)
    v < 1024L * 1024 * 1024 -> String.format(Locale.US, "%.1f MB", v / 1048576.0)
    else -> String.format(Locale.US, "%.2f GB", v / 1073741824.0)
}
