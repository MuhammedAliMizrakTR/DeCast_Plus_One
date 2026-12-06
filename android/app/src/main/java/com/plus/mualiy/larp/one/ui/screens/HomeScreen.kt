package com.plus.mualiy.larp.one.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.plus.mualiy.larp.one.ui.miui.MiuiCard
import com.plus.mualiy.larp.one.ui.miui.MiuiChip
import com.plus.mualiy.larp.one.ui.miui.MiuiPowerButton
import com.plus.mualiy.larp.one.ui.theme.MiuiColors
import com.plus.mualiy.larp.one.vpn.LarpVpnService
import com.plus.mualiy.larp.one.vpn.VpnController
import java.util.Locale

@Composable
fun HomeScreen(onConnect: (String?) -> Unit, vm: MainViewModel) {
    val state by VpnController.state.collectAsState()
    val ui by vm.ui.collectAsState()
    val context = LocalContext.current

    val connected = state.status == VpnController.Status.CONNECTED
    val busy = state.status == VpnController.Status.CONNECTING ||
        state.status == VpnController.Status.VERIFYING
    val retrying = state.status == VpnController.Status.RETRYING

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(26.dp))
        Text("DeCast One", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = MiuiColors.Text)
        Text(
            "Mualiy Labs V3 · country-selectable WARP",
            color = MiuiColors.TextDim, fontSize = 13.sp,
        )

        Spacer(Modifier.height(18.dp))

        // -- hero card ------------------------------------------------------
        MiuiCard {
            Row(
                Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(state.flag, fontSize = 46.sp)
                Spacer(Modifier.height(0.dp))
                Column(Modifier.padding(start = 14.dp).weight(1f)) {
                    Text(
                        when {
                            connected -> state.countryLabel
                            busy -> "Connecting…"
                            retrying -> "Retrying…"
                            state.status == VpnController.Status.ERROR -> "Not connected"
                            else -> "Tap to connect"
                        },
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        color = MiuiColors.Text,
                    )
                    Text(
                        when {
                            connected -> "${state.coloLabel} · ${state.transportLabel}"
                            state.phase != null -> state.phase ?: ""
                            else -> "Auto · WireGuard → MASQUE TCP 443"
                        },
                        fontSize = 12.sp,
                        color = MiuiColors.TextDim,
                    )
                }
            }
            Row(
                Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (connected) {
                    MiuiChip(state.exitLoc ?: "—", MiuiColors.Ok)
                    MiuiChip(state.transportLabel, MiuiColors.Accent)
                }
                if (state.message != null && !connected) {
                    MiuiChip(state.message ?: "", MiuiColors.Bad)
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        Spacer(Modifier.height(22.dp))

        // -- power button ---------------------------------------------------
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            MiuiPowerButton(
                active = connected,
                busy = busy || retrying,
                label = when {
                    connected -> "STOP"
                    busy || retrying -> "WAIT"
                    else -> "START"
                },
                onClick = {
                    if (connected || busy || retrying) {
                        LarpVpnService.stop(context)
                    } else {
                        onConnect(state.country ?: ui.let { vm.settings.targetCountry })
                    }
                },
            )
        }

        Spacer(Modifier.height(22.dp))

        // -- stats ----------------------------------------------------------
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("Download", humanBytes(state.rxBytes), Modifier.weight(1f))
            StatCard("Upload", humanBytes(state.txBytes), Modifier.weight(1f))
            StatCard(
                if (connected) "Session" else "Round",
                if (connected) sessionTime(state.connectedAt) else "${state.round}",
                Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(12.dp))

        // -- dynamic mode ----------------------------------------------------
        MiuiCard {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("∞", fontSize = 26.sp, color = MiuiColors.Accent)
                Column(Modifier.padding(start = 12.dp)) {
                    Text(
                        "Dynamic success mode",
                        color = MiuiColors.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "Keeps trying with backoff and falls back to MASQUE over TCP 443 " +
                            "when WireGuard UDP is blocked. MTU fixed at 1280.",
                        color = MiuiColors.TextDim, fontSize = 12.sp,
                    )
                }
            }
        }

        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun StatCard(title: String, value: String, modifier: Modifier = Modifier) {
    MiuiCard(modifier) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(title, color = MiuiColors.TextFaint, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(value, color = MiuiColors.Text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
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
