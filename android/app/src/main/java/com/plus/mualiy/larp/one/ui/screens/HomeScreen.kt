package com.plus.mualiy.larp.one.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plus.mualiy.larp.one.ui.MainViewModel
import com.plus.mualiy.larp.one.ui.glass.GlassPanel
import com.plus.mualiy.larp.one.ui.glass.GlassRing
import com.plus.mualiy.larp.one.ui.theme.GlassColors
import com.plus.mualiy.larp.one.vpn.VpnController
import java.util.Locale

@Composable
fun HomeScreen(onConnect: (String?) -> Unit, vm: MainViewModel) {
    val state by VpnController.state.collectAsState()
    val ui by vm.ui.collectAsState()
    val connected = state.status == VpnController.Status.CONNECTED
    val busy = state.status == VpnController.Status.CONNECTING || state.status == VpnController.Status.VERIFYING
    val pulse by animateFloatAsState(if (connected) 1.04f else 1f, label = "btnScale")

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(48.dp))
        Text("DeCast One", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = GlassColors.Text)
        Text(
            "Mualiy Labs V3 · country-selectable WARP",
            color = GlassColors.TextDim, fontSize = 13.sp,
        )

        Spacer(Modifier.height(36.dp))

        // Big connect button
        val context = androidx.compose.ui.platform.LocalContext.current
        GlassRing(active = connected || busy, modifier = Modifier.size(230.dp)) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .scale(pulse)
                    .clickable {
                        if (connected) {
                            com.plus.mualiy.larp.one.vpn.LarpVpnService.stop(context)
                        } else {
                            onConnect(state.country)
                        }
                    },
            ) {
                Text(
                    state.flag, fontSize = 54.sp,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    when (state.status) {
                        VpnController.Status.CONNECTED -> "TAP TO DISCONNECT"
                        VpnController.Status.CONNECTING -> "CONNECTING…"
                        VpnController.Status.VERIFYING -> "VERIFYING…"
                        VpnController.Status.ERROR -> "RETRY"
                        else -> "TAP TO CONNECT"
                    },
                    color = GlassColors.Accent,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        Text(
            when (state.status) {
                VpnController.Status.CONNECTED -> "Connected · ${state.countryLabel}"
                VpnController.Status.CONNECTING -> state.message ?: "Connecting"
                VpnController.Status.VERIFYING ->
                    "Verifying egress (${state.attempt}/${state.maxAttempts}) — ${state.endpoint ?: ""}"
                VpnController.Status.ERROR -> state.message ?: "Error"
                else -> "Disconnected"
            },
            color = when (state.status) {
                VpnController.Status.CONNECTED -> GlassColors.Ok
                VpnController.Status.ERROR -> GlassColors.Bad
                else -> GlassColors.TextDim
            },
            fontSize = 15.sp, textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(26.dp))

        // Stats glass cards
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            StatCard(Modifier.weight(1f), "SESSION", formatDuration(state.connectedAt))
            StatCard(Modifier.weight(1f), "COLO", state.coloLabel)
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            StatCard(Modifier.weight(1f), "UPLOAD", formatBytes(state.txBytes))
            StatCard(Modifier.weight(1f), "DOWNLOAD", formatBytes(state.rxBytes))
        }

        Spacer(Modifier.height(14.dp))

        GlassPanel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp)) {
                Text("EXIT ENDPOINT", color = GlassColors.TextDim, fontSize = 11.sp)
                Text(
                    state.endpoint ?: "engage.cloudflareclient.com:2408",
                    color = GlassColors.Text, fontSize = 14.sp,
                )
                Spacer(Modifier.height(10.dp))
                Text("ACCOUNT", color = GlassColors.TextDim, fontSize = 11.sp)
                Text(
                    when {
                        !ui.accountReady -> "not registered — tap connect to create one"
                        ui.warpPlus -> "WARP+ · ${ui.accountType}"
                        else -> "WARP free · ${ui.accountType}"
                    },
                    color = GlassColors.Text, fontSize = 14.sp,
                )
            }
        }

        Spacer(Modifier.height(30.dp))
    }
}

@Composable
private fun StatCard(modifier: Modifier, label: String, value: String) {
    GlassPanel(modifier = modifier) {
        Column(
            Modifier.padding(vertical = 16.dp, horizontal = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label, color = GlassColors.TextDim, fontSize = 10.sp)
            Spacer(Modifier.height(4.dp))
            Text(value, color = GlassColors.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    bytes < 1024 * 1024 * 1024 -> String.format(Locale.US, "%.1f MB", bytes / 1048576.0)
    else -> String.format(Locale.US, "%.2f GB", bytes / 1073741824.0)
}

private fun formatDuration(since: Long): String {
    if (since == 0L) return "—"
    val s = ((System.currentTimeMillis() - since) / 1000).coerceAtLeast(0)
    return String.format(Locale.US, "%02d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
}
