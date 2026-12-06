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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.plus.mualiy.larp.one.ui.expressive.EButton
import com.plus.mualiy.larp.one.ui.expressive.ECard
import com.plus.mualiy.larp.one.ui.expressive.EChip
import com.plus.mualiy.larp.one.ui.expressive.ERow
import com.plus.mualiy.larp.one.ui.expressive.ESectionTitle
import com.plus.mualiy.larp.one.ui.expressive.ESwitch
import com.plus.mualiy.larp.one.ui.expressive.ETonalButton
import com.plus.mualiy.larp.one.ui.theme.EColors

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
        Text(
            "Settings",
            fontSize = 32.sp,
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.onBackground,
        )

        ESectionTitle("Hesap")
        ECard {
            ERow(
                title = if (ui.accountReady) "WARP kimliği hazır" else "WARP kimliği yok",
                subtitle = if (ui.accountReady) "${ui.accountType} · warp+=${ui.warpPlus}"
                else "Cloudflare WARP profili edinmek için dokunun",
                trailing = { if (!ui.accountReady) EChip("KAYIT", EColors.Accent) },
                onClick = { vm.ensureAccount() },
            )
            if (ui.accountReady) {
                OutlinedTextField(
                    value = license,
                    onValueChange = { license = it },
                    label = { Text("WARP+ lisans anahtarı") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    EButton(
                        "Lisansı uygula",
                        onClick = { vm.applyLicense(license) { licenseMsg = it } },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (licenseMsg != null) {
                    Text(
                        licenseMsg ?: "",
                        color = EColors.TextDim,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }

        ESectionTitle("Bağlantı")
        ECard {
            ERow(
                title = "Taşıma modu",
                subtitle = when (transport) {
                    "auto" -> "2.0 zincir: UrbanVPN → WARP (önerilen)"
                    "wireguard" -> "Yalnızca WireGuard UDP"
                    else -> "Yalnızca MASQUE TCP 443"
                },
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("auto" to "ZİNCİR", "wireguard" to "WG", "masque" to "MASQUE").forEach { (id, lbl) ->
                            EChip(lbl, if (transport == id) EColors.Accent else EColors.TextFaint, dim = transport != id)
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
            ERow(
                title = "MTU",
                subtitle = "1280 — sabit (WireGuard-güvenli)",
                trailing = { EChip("1280", EColors.Accent) },
            )
            ERow(
                title = "DNS",
                subtitle = s.dns,
            )
            ERow(
                title = "Keepalive",
                subtitle = "${s.keepalive}s — NAT tutma",
                trailing = { EChip("DEĞİŞTİR", EColors.Accent2, dim = true) },
                onClick = {
                    s.keepalive = when (s.keepalive) {
                        15 -> 25
                        25 -> 60
                        else -> 15
                    }
                },
            )
        }

        ESectionTitle("Gelişmiş")
        ECard {
            ERow(
                title = "IPv6 aralıkları",
                subtitle = "2606:4700:d0::/64, d1::/64 taramalara dahil",
                trailing = {
                    ESwitch(v6) { v6 = it; s.includeV6 = it }
                },
            )
            ERow(
                title = "Deneysel ön ekler",
                subtitle = "162.159.193/204 — çoğunlukla sonlanmıyor",
                trailing = {
                    ESwitch(experimental) { experimental = it; s.includeExperimental = it }
                },
            )
            ERow(
                title = "Yerel durumu sıfırla",
                subtitle = "WARP kimliği ve öğrenilen önbellek silinir",
                trailing = { EChip("SIFIRLA", EColors.Bad) },
                onClick = { vm.wipe() },
            )
        }

        Spacer(Modifier.height(10.dp))
        ETonalButton(
            "UrbanVPN gizlilik notu: bu altyapı trafik verisi toplayabilir",
            onClick = { },
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            "DeCast One 2.0.0 · Mualiy Labs V3",
            color = EColors.TextFaint,
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 12.dp, bottom = 28.dp),
        )
    }
}
