package com.plus.mualiy.larp.one.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plus.mualiy.larp.one.ui.MainViewModel
import com.plus.mualiy.larp.one.ui.miui.MiuiButton
import com.plus.mualiy.larp.one.ui.miui.MiuiCard
import com.plus.mualiy.larp.one.ui.miui.MiuiChip
import com.plus.mualiy.larp.one.ui.miui.MiuiRow
import com.plus.mualiy.larp.one.ui.miui.MiuiSectionTitle
import com.plus.mualiy.larp.one.ui.miui.MiuiSwitch
import com.plus.mualiy.larp.one.ui.theme.MiuiColors

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val ui by vm.ui.collectAsState()
    val s = vm.settings
    var license by remember { mutableStateOf("") }
    var licenseMsg by remember { mutableStateOf<String?>(null) }
    var v6 by remember { mutableStateOf(s.includeV6) }
    var experimental by remember { mutableStateOf(s.includeExperimental) }
    var transport by remember { mutableStateOf(s.transportMode) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(26.dp))
        Text("Settings", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = MiuiColors.Text)

        MiuiSectionTitle("Account")
        MiuiCard {
            MiuiRow(
                title = if (ui.accountReady) "WARP identity ready" else "No WARP identity",
                subtitle = if (ui.accountReady) "${ui.accountType} · warp+=${ui.warpPlus}"
                else "Register to obtain a Cloudflare WARP profile",
                trailing = {
                    if (!ui.accountReady) {
                        MiuiChip("REGISTER", MiuiColors.Accent)
                    }
                },
                onClick = { vm.ensureAccount() },
            )
            if (ui.accountReady) {
                androidx.compose.material3.OutlinedTextField(
                    value = license,
                    onValueChange = { license = it },
                    label = { Text("WARP+ license key", color = MiuiColors.TextDim) },
                    singleLine = true,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MiuiButton(
                        "Apply license",
                        onClick = { vm.applyLicense(license) { licenseMsg = it } },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (licenseMsg != null) {
                    Text(
                        licenseMsg ?: "",
                        color = MiuiColors.TextDim,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }

        MiuiSectionTitle("Connection")
        MiuiCard {
            MiuiRow(
                title = "Transport mode",
                subtitle = when (transport) {
                    "auto" -> "Dynamic success — WireGuard first, MASQUE TCP 443 fallback"
                    "wireguard" -> "WireGuard UDP only"
                    else -> "MASQUE (CONNECT-IP) over TCP 443 only"
                },
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("auto" to "AUTO", "wireguard" to "WG", "masque" to "MASQUE").forEach { (id, lbl) ->
                            MiuiChip(
                                lbl,
                                if (transport == id) MiuiColors.Accent else MiuiColors.TextFaint,
                                dim = transport != id,
                            )
                        }
                    }
                },
                onClick = {
                    transport = when (transport) {
                        "auto" -> "wireguard"
                        "wireguard" -> "masque"
                        else -> "auto"
                    }
                    vm.setTransportMode(transport)
                },
            )
            MiuiRow(
                title = "MTU",
                subtitle = "Fixed at 1280 — WireGuard-safe tunnel MTU",
                trailing = { MiuiChip("1280", MiuiColors.Accent) },
            )
            MiuiRow(
                title = "DNS",
                subtitle = s.dns,
            )
            MiuiRow(
                title = "Keepalive",
                subtitle = "${s.keepalive}s — NAT traversal",
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MiuiChip("−", MiuiColors.Accent, dim = true)
                        MiuiChip("+", MiuiColors.Accent, dim = true)
                    }
                },
                onClick = {
                    s.keepalive = when (s.keepalive) {
                        15 -> 25
                        25 -> 60
                        else -> 15
                    }
                },
            )
        }

        MiuiSectionTitle("Advanced")
        MiuiCard {
            MiuiRow(
                title = "Include IPv6 ranges",
                subtitle = "2606:4700:d0::/64, d1::/64 in scans",
                trailing = {
                    MiuiSwitch(v6) {
                        v6 = it
                        s.includeV6 = it
                    }
                },
            )
            MiuiRow(
                title = "Experimental prefixes",
                subtitle = "162.159.193/204 — mostly non-terminating",
                trailing = {
                    MiuiSwitch(experimental) {
                        experimental = it
                        s.includeExperimental = it
                    }
                },
            )
            MiuiRow(
                title = "Wipe local state",
                subtitle = "Removes the WARP identity and learned cache",
                trailing = { MiuiChip("WIPE", MiuiColors.Bad) },
                onClick = { vm.wipe() },
            )
        }

        Spacer(Modifier.height(16.dp))
        Text(
            "DeCast One 1.1.0 · Mualiy Labs V3",
            color = MiuiColors.TextFaint,
            fontSize = 11.sp,
            modifier = Modifier.padding(bottom = 28.dp),
        )
    }
}
