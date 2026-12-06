package com.plus.mualiy.larp.one.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plus.mualiy.larp.one.ui.MainViewModel
import com.plus.mualiy.larp.one.ui.ScreenSpacer
import com.plus.mualiy.larp.one.ui.expressive.ECard
import com.plus.mualiy.larp.one.ui.expressive.ECardRow
import com.plus.mualiy.larp.one.ui.expressive.EChip
import com.plus.mualiy.larp.one.ui.expressive.ESectionTitle
import com.plus.mualiy.larp.one.ui.theme.EColors

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val ui by vm.ui.collectAsState()
    var license by remember { mutableStateOf("") }
    var licenseMsg by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(14.dp))
        Text(
            "Ayarlar",
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 30.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (-0.6).sp,
        )
        Text(
            "Bağlantı profili, görünüm ve kimlik",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )

        // -- connection recipe ---------------------------------------------
        ESectionTitle("Bağlantı profili")
        ECard(corner = 24.dp) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    "Strateji",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    modeDescription(ui.transportMode),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    ModeChip("Oto", ui.transportMode == "auto") { vm.setTransportMode("auto") }
                    ModeChip("Urban", ui.transportMode == "urban") { vm.setTransportMode("urban") }
                    ModeChip("WG", ui.transportMode == "wireguard") { vm.setTransportMode("wireguard") }
                    ModeChip("MASQUE", ui.transportMode == "masque") { vm.setTransportMode("masque") }
                }
                Spacer(Modifier.height(6.dp))
            }
            ToggleRow(
                title = "Sadece TLS proxy",
                subtitle = "UrbanVPN CONNECT'i 443/TLS üzerinden dener (DPI aşımı)",
                checked = ui.tlsProxy,
                onChange = { vm.setTlsProxy(it) },
            )
            ToggleRow(
                title = "Otomatik yeniden bağlan",
                subtitle = "Tünel düşünce aynı ülkeye geri döner",
                checked = ui.autoReconnect,
                onChange = { vm.setAutoReconnect(it) },
            )
            ECardRow(
                icon = Icons.Filled.Refresh,
                title = "Keepalive",
                subtitle = "NAT bağlamasını canlı tut",
                trailing = { EChip("${ui.keepalive}s", EColors.Accent) },
                onClick = {
                    vm.setKeepalive(
                        when (ui.keepalive) {
                            15 -> 25
                            25 -> 60
                            else -> 15
                        }
                    )
                },
            )
            ECardRow(
                icon = Icons.Filled.Settings,
                title = "DNS",
                subtitle = "Tünelle birlikte kullanılan çözümleyici",
                trailing = { EChip(ui.dns, EColors.Accent2) },
                onClick = {
                    val list = listOf("1.1.1.1", "1.0.0.1", "9.9.9.9", "8.8.8.8", "2606:4700:4700::1111")
                    val next = list[(list.indexOf(ui.dns).coerceAtLeast(0) + 1) % list.size]
                    vm.setDns(next)
                },
            )
        }

        // -- appearance -----------------------------------------------------
        ESectionTitle("Görünüm")
        ECard(corner = 24.dp) {
            Row(
                Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Tema",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "Material 3 Expressive",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.5.sp,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ModeChip("Sistem", ui.themeMode == "system") { vm.setThemeMode("system") }
                    ModeChip("Koyu", ui.themeMode == "dark") { vm.setThemeMode("dark") }
                    ModeChip("Açık", ui.themeMode == "light") { vm.setThemeMode("light") }
                }
            }
        }

        // -- identity -------------------------------------------------------
        ESectionTitle("WARP kimliği")
        ECard(corner = 24.dp) {
            ECardRow(
                icon = Icons.Filled.Info,
                title = if (ui.accountReady) "Kimlik hazır · ${ui.deviceId}…" else "Kimlik yok",
                subtitle = if (ui.accountReady) {
                    "${ui.accountType} · WARP+ ${if (ui.warpPlus) "aktif" else "yok"}"
                } else {
                    "İlk bağlantıda otomatik kayıt yapılır"
                },
                trailing = {
                    EChip(if (ui.accountReady) "HAZIR" else "YOK", if (ui.accountReady) EColors.Accent else EColors.Warn)
                },
                onClick = { vm.ensureAccount() },
            )
            ECardRow(
                icon = Icons.Filled.Refresh,
                title = "Yeni anahtar üret",
                subtitle = "WARP X25519 kimliğini sıfırlar · 2.1 yeni anahtar",
                trailing = { EChip("ROTATE", EColors.Warn) },
                onClick = { vm.rotateWarpIdentity() },
                iconTint = EColors.Warn,
            )
            if (ui.accountReady) {
                OutlinedTextField(
                    value = license,
                    onValueChange = { license = it },
                    label = { Text("WARP+ lisans anahtarı") },
                    placeholder = { Text("XXXX-XXXX-XXXX-XXXX") },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                )
                Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Button(
                        onClick = {
                            if (license.isBlank()) {
                                licenseMsg = "Bir lisans anahtarı girin"
                            } else {
                                vm.applyLicense(license) { licenseMsg = it }
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EColors.Accent,
                            contentColor = EColors.OnAccent,
                        ),
                    ) {
                        Text("Lisansı uygula", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
                if (licenseMsg != null) {
                    Text(
                        licenseMsg ?: "",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.5.sp,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                    )
                }
            }
        }

        // -- advanced -------------------------------------------------------
        ESectionTitle("Gelişmiş")
        ECard(corner = 24.dp) {
            ToggleRow(
                title = "IPv6 uçları",
                subtitle = "2606:4700:d0::/64 ve d1::/64 taramalara eklenir",
                checked = ui.includeV6,
                onChange = { vm.setV6(it) },
            )
            ToggleRow(
                title = "Deneysel önekler",
                subtitle = "162.159.193/204 ve Lumen blokları — çoğu ağda sonlanmaz",
                checked = ui.includeExperimental,
                onChange = { vm.setExperimental(it) },
            )
            ECardRow(
                icon = Icons.Filled.Warning,
                title = "Yerel durumu sıfırla",
                subtitle = "WARP kimliği ve öğrenilen önbellek silinir",
                trailing = { EChip("SİL", EColors.Bad) },
                onClick = { vm.wipe() },
                iconTint = EColors.Bad,
                titleColor = EColors.Bad,
            )
        }

        if (ui.message != null) {
            Spacer(Modifier.height(12.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(14.dp),
            ) {
                Text(
                    ui.message ?: "",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.5.sp,
                )
            }
        }

        // -- about ----------------------------------------------------------
        ESectionTitle("Hakkında")
        ECard(corner = 24.dp) {
            Column(Modifier.padding(18.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Star,
                        contentDescription = null,
                        tint = EColors.Accent,
                        modifier = Modifier.height(18.dp),
                    )
                    Spacer(Modifier.height(0.dp))
                    Text(
                        "  DeCast One 2.1.0",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Mualiy Labs V3 · iki katmanlı çıkış: UrbanVPN LinkX (WireGuard) → " +
                        "Cloudflare WARP. UDP engellenirse UrbanVPN HTTPS proxy + WARP MASQUE " +
                        "TCP 443 devreye girer. Her bağlantı /cdn-cgi/trace ile doğrulanır.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Gizlilik: UrbanVPN altyapısı trafik/istatistik verisi toplayabilir " +
                        "(vendor gizlilik politikası geçerlidir). WARP katmanı içeriği şifreler. " +
                        "Bu resmi olmayan bir istemcidir.",
                    color = EColors.Warn.copy(alpha = 0.9f),
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Apache-2.0 · github.com/MuhammedAliMizrakTR/DeCast_Plus_One",
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    fontSize = 9.5.sp,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }

        ScreenSpacer()
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = EColors.OnAccent,
                checkedTrackColor = EColors.Accent,
            ),
        )
    }
}

@Composable
private fun ModeChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .clickable(
                interactionSource = MutableInteractionSource(),
                indication = null,
                onClick = onClick,
            )
            .background(if (selected) EColors.Accent else MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 11.dp, vertical = 7.dp),
    ) {
        Text(
            text,
            color = if (selected) EColors.OnAccent else MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

private fun modeDescription(mode: String): String = when (mode) {
    "auto" -> "UrbanVPN LinkX (WireGuard) → WARP; olmazsa HTTPS proxy + WARP MASQUE; " +
        "sonra doğrudan WARP WireGuard ve MASQUE."
    "urban" -> "Yalnızca UrbanVPN zinciri: LinkX WireGuard, olmazsa HTTPS proxy. " +
        "Doğrudan WARP denenmez."
    "wireguard" -> "Yalnızca doğrudan WARP WireGuard (UDP). En hızlı, DPI'ya en açık."
    "masque" -> "Yalnızca doğrudan WARP MASQUE (TCP 443/TLS). DPI dostu, tek katman."
    "proxy" -> "Yalnızca UrbanVPN HTTPS CONNECT + WARP MASQUE. Ülke garantisi, TCP."
    else -> mode
}
