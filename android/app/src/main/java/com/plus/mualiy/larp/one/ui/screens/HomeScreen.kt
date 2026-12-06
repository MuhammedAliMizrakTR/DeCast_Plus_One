package com.plus.mualiy.larp.one.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plus.mualiy.larp.one.ui.MainViewModel
import com.plus.mualiy.larp.one.ui.expressive.ECard
import com.plus.mualiy.larp.one.ui.expressive.EChip
import com.plus.mualiy.larp.one.ui.expressive.EHopChain
import com.plus.mualiy.larp.one.ui.expressive.EPowerButton
import com.plus.mualiy.larp.one.ui.expressive.EStatTile
import com.plus.mualiy.larp.one.ui.theme.EColors
import com.plus.mualiy.larp.one.vpn.LarpVpnService
import com.plus.mualiy.larp.one.vpn.VpnController
import java.util.Locale

@Composable
fun HomeScreen(onConnect: (String?) -> Unit, vm: MainViewModel) {
    val state by VpnController.state.collectAsState()
    val context = LocalContext.current

    val connected = state.status == VpnController.Status.CONNECTED
    val busy = state.status == VpnController.Status.CONNECTING ||
        state.status == VpnController.Status.VERIFYING
    val retrying = state.status == VpnController.Status.RETRYING

    // hop chain nodes: device → urban → warp → internet
    val hops = state.hops
    val nodes = buildList {
        add(Triple("📱", "Cihaz", "up"))
        val urban = hops.firstOrNull { it.id == "urban" }
        val warp = hops.firstOrNull { it.id == "warp" }
        add(Triple("🛡️", urban?.label ?: "UrbanVPN", urban?.state ?: "idle"))
        add(Triple("⚡", "WARP", warp?.state ?: "idle"))
        add(Triple("🌍", "İnternet", if (connected) "up" else "idle"))
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(26.dp))
        Text(
            "DeCast One",
            fontSize = 32.sp,
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            "2.0 · UrbanVPN → WARP zinciri · 80 ülke",
            color = EColors.TextDim, fontSize = 13.sp, fontWeight = FontWeight.Medium,
        )

        Spacer(Modifier.height(18.dp))

        // -- chain card ------------------------------------------------------
        ECard {
            Spacer(Modifier.height(16.dp))
            EHopChain(nodes)
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.Center,
            ) {
                if (connected) {
                    EChip(state.flag + "  " + state.exitLoc.orEmpty(), EColors.Ok)
                    Spacer(Modifier.width(8.dp))
                    EChip(state.transportLabel, EColors.Accent)
                } else if (state.message != null) {
                    EChip(state.message ?: "", EColors.Bad)
                } else {
                    EChip(
                        when {
                            busy || retrying -> state.phase ?: "Bağlanıyor…"
                            else -> "Bağlantı için başlatın"
                        },
                        EColors.Accent2, dim = true,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        Spacer(Modifier.height(22.dp))

        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            EPowerButton(
                active = connected,
                busy = busy || retrying,
                label = when {
                    connected -> "STOP"
                    busy || retrying -> "WAIT"
                    else -> "START"
                },
                onClick = {
                    if (connected || busy || retrying) LarpVpnService.stop(context)
                    else onConnect(vm.settings.targetCountry)
                },
            )
        }

        Spacer(Modifier.height(22.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            EStatTile("Download", humanBytes(state.rxBytes), Modifier.weight(1f))
            EStatTile("Upload", humanBytes(state.txBytes), Modifier.weight(1f))
            EStatTile(
                if (connected) "Session" else "Round",
                if (connected) sessionTime(state.connectedAt) else "${state.round}",
                Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(12.dp))

        ECard {
            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("∞", fontSize = 26.sp, color = EColors.Accent)
                Column(Modifier.padding(start = 14.dp)) {
                    Text(
                        "Dinamik başarı modu",
                        color = EColors.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "Zincir (UrbanVPN → WARP) → doğrudan WARP → WireGuard sırasıyla " +
                            "denenir; her tur backoff ile yeniden denenir. MTU 1280 sabit.",
                        color = EColors.TextDim, fontSize = 12.sp,
                    )
                }
            }
        }

        Spacer(Modifier.height(28.dp))
    }
}

private fun humanBytes(v: Long): String = when {
    v < 1024 -> "$v B"
    v < 1024 * 1024 -> String.format(Locale.US, "%.0f KB", v / 1024.0)
    else -> String.format(Locale.US, "%.1f MB", v / 1048576.0)
}

private fun sessionTime(since: Long): String {
    if (since <= 0) return "—"
    val s = ((System.currentTimeMillis() - since) / 1000).coerceAtLeast(0)
    return String.format(Locale.US, "%02d:%02d", s / 60, s % 60)
}
