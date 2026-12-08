package com.plus.mualiy.larp.one.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plus.mualiy.larp.one.ui.MainViewModel
import com.plus.mualiy.larp.one.ui.ScreenBottomPadding
import com.plus.mualiy.larp.one.ui.expressive.DropdownSetting
import com.plus.mualiy.larp.one.ui.expressive.ECard
import com.plus.mualiy.larp.one.ui.expressive.ECardRow
import com.plus.mualiy.larp.one.ui.expressive.EChip
import com.plus.mualiy.larp.one.ui.expressive.ESectionTitle
import com.plus.mualiy.larp.one.ui.expressive.ThemeModeSwitch
import com.plus.mualiy.larp.one.ui.theme.LocalPalette
import com.plus.mualiy.larp.one.ui.theme.ThemeStyle

private val STRATEGIES = listOf(
    "auto" to "Otomatik · LinkX → HTTPS → doğrudan",
    "urban" to "Yalnız UrbanVPN (LinkX / HTTPS)",
    "proxy" to "Yalnız UrbanVPN HTTPS · MASQUE 443",
    "wireguard" to "Yalnız doğrudan WARP · WireGuard",
    "masque" to "Yalnız doğrudan WARP · MASQUE 443",
)

private val KEEPALIVE = listOf(
    "0" to "Kapalı",
    "15" to "15 saniye",
    "25" to "25 saniye (önerilen)",
    "50" to "50 saniye",
    "120" to "2 dakika",
)

private val DNS = listOf(
    "1.1.1.1" to "Cloudflare 1.1.1.1",
    "1.0.0.1" to "Cloudflare 1.0.0.1",
    "9.9.9.9" to "Quad9 9.9.9.9",
    "8.8.8.8" to "Google 8.8.8.8",
    "2606:4700:4700::1111" to "Cloudflare IPv6",
)

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val ui by vm.ui.collectAsState()
    val pal = LocalPalette.current
    var license by remember { mutableStateOf("") }
    var licenseMsg by remember { mutableStateOf<String?>(null) }
    var customKeepalive by remember { mutableStateOf(false) }
    var customDns by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp),
    ) {
        item {
            Spacer(Modifier.height(10.dp))
            Text(
                "Ayarlar",
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 30.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-0.7).sp,
            )
            Text(
                "Görünüm, bağlantı ve kimlik",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
        }

        // -- appearance -----------------------------------------------------
        item { ESectionTitle("Görünüm") }
        item {
            ECard(corner = 26.dp) {
                DropdownSetting(
                    title = "Tema",
                    subtitle = "Arayüz dili · LiquidGlass varsayılan",
                    valueLabel = ThemeStyle.fromId(ui.themeStyle).label,
                    options = ThemeStyle.entries.map { it.id to it.label },
                    selectedId = ui.themeStyle,
                    onSelect = { vm.setThemeStyle(it) },
                    icon = Icons.Filled.Star,
                )
                Column(Modifier.padding(horizontal = 18.dp, vertical = 6.dp)) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Görünüm modu",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "Sistem · açık · koyu",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.5.sp,
                    )
                    Spacer(Modifier.height(10.dp))
                    ThemeModeSwitch(mode = ui.themeMode, onChange = { vm.setThemeMode(it) })
                    Spacer(Modifier.height(8.dp))
                }
            }
        }

        // -- connection -----------------------------------------------------
        item { ESectionTitle("Bağlantı") }
        item {
            ECard(corner = 26.dp) {
                DropdownSetting(
                    title = "Strateji",
                    subtitle = strategyHint(ui.transportMode),
                    valueLabel = STRATEGIES.firstOrNull { it.first == ui.transportMode }?.second
                        ?.substringBefore(" ·") ?: "Otomatik",
                    options = STRATEGIES.map { it.first to it.second },
                    selectedId = ui.transportMode,
                    onSelect = { vm.setTransportMode(it) },
                    icon = Icons.Filled.Settings,
                )
                DropdownSetting(
                    title = "KeepAlive",
                    subtitle = "NAT bağlamasını canlı tutar",
                    valueLabel = if (ui.keepalive == 0) "Kapalı" else "${ui.keepalive} sn",
                    options = KEEPALIVE,
                    selectedId = ui.keepalive.toString(),
                    onSelect = { vm.setKeepalive(it.toIntOrNull() ?: 25) },
                    icon = Icons.Filled.Refresh,
                    allowCustom = true,
                    customLabel = "Özel saniye gir…",
                    onCustom = {
                        draft = ui.keepalive.toString()
                        customKeepalive = true
                    },
                )
                DropdownSetting(
                    title = "DNS",
                    subtitle = "Tünel içinde kullanılan çözümleyici",
                    valueLabel = ui.dns,
                    options = DNS,
                    selectedId = ui.dns,
                    onSelect = { vm.setDns(it) },
                    icon = Icons.Filled.Info,
                    allowCustom = true,
                    customLabel = "Özel adres gir (IPv4/IPv6)…",
                    onCustom = {
                        draft = ui.dns
                        customDns = true
                    },
                )
                ToggleRow(
                    title = "Sadece TLS proxy",
                    subtitle = "UrbanVPN CONNECT'i 443/TLS üzerinden dener (DPI aşımı)",
                    checked = ui.tlsProxy,
                    onChange = { vm.setTlsProxy(it) },
                )
            }
        }

        // -- identity -------------------------------------------------------
        item { ESectionTitle("WARP kimliği") }
        item {
            ECard(corner = 26.dp) {
                ECardRow(
                    icon = Icons.Filled.Person,
                    title = if (ui.accountReady) "Kimlik hazır · ${ui.deviceId}…" else "Kimlik yok",
                    subtitle = if (ui.accountReady) {
                        "${ui.accountType} · WARP+ ${if (ui.warpPlus) "aktif" else "yok"}"
                    } else {
                        "İlk bağlantıda otomatik kayıt yapılır"
                    },
                    trailing = {
                        EChip(
                            if (ui.accountReady) "HAZIR" else "YOK",
                            if (ui.accountReady) pal.accent else pal.warn,
                        )
                    },
                    onClick = { vm.ensureAccount() },
                )
                ECardRow(
                    icon = Icons.Filled.Refresh,
                    title = "Yeni anahtar üret",
                    subtitle = "WARP X25519 kimliğini sıfırlar",
                    trailing = { EChip("ROTATE", pal.warn) },
                    onClick = { vm.rotateWarpIdentity() },
                    iconTint = pal.warn,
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
                                containerColor = pal.accent,
                                contentColor = pal.onAccent,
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
        }

        // -- advanced -------------------------------------------------------
        item { ESectionTitle("Gelişmiş") }
        item {
            ECard(corner = 26.dp) {
                ECardRow(
                    icon = Icons.Filled.Warning,
                    title = "Yerel durumu sıfırla",
                    subtitle = "WARP kimliği ve seçimler silinir",
                    trailing = { EChip("SİL", pal.bad) },
                    onClick = { vm.wipe() },
                    iconTint = pal.bad,
                    titleColor = pal.bad,
                )
            }
        }

        if (ui.message != null) {
            item {
                Spacer(Modifier.height(10.dp))
                Text(
                    ui.message ?: "",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.5.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                            RoundedCornerShape(16.dp),
                        )
                        .padding(14.dp),
                )
            }
        }

        // -- about ----------------------------------------------------------
        item { ESectionTitle("Hakkında") }
        item {
            ECard(corner = 26.dp) {
                Column(Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Star,
                            contentDescription = null,
                            tint = pal.accent,
                            modifier = Modifier.width(18.dp),
                        )
                        Text(
                            "  DeCast One 2.2.2",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "UrbanVPN LinkX (WireGuard) → Cloudflare WARP. UDP kısıtlıysa " +
                            "UrbanVPN HTTPS + WARP MASQUE (443) devreye girer. WARP her zaman " +
                            "engage.cloudflareclient.com anycast adına bağlanır; uç nokta taranmaz. " +
                            "Her bağlantı /cdn-cgi/trace ile doğrulanır.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Gizlilik: UrbanVPN altyapısı trafik/istatistik verisi toplayabilir " +
                            "(vendor gizlilik politikası geçerlidir). WARP katmanı içeriği şifreler. " +
                            "Bu resmi olmayan bir istemcidir.",
                        color = pal.warn.copy(alpha = 0.95f),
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
        }

        item { Spacer(Modifier.height(ScreenBottomPadding)) }
    }

    if (customKeepalive) {
        AlertDialog(
            onDismissRequest = { customKeepalive = false },
            title = { Text("KeepAlive (saniye)") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.filter { c -> c.isDigit() }.take(4) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    label = { Text("0 – 3600") },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val v = draft.toIntOrNull() ?: 25
                    vm.setKeepalive(v.coerceIn(0, 3600))
                    customKeepalive = false
                }) { Text("Kaydet") }
            },
            dismissButton = {
                TextButton(onClick = { customKeepalive = false }) { Text("Vazgeç") }
            },
        )
    }

    if (customDns) {
        AlertDialog(
            onDismissRequest = { customDns = false },
            title = { Text("Özel DNS") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.trim().take(45) },
                    singleLine = true,
                    label = { Text("IPv4 veya IPv6") },
                    placeholder = { Text("1.1.1.1") },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (draft.isNotBlank()) vm.setDns(draft)
                    customDns = false
                }) { Text("Kaydet") }
            },
            dismissButton = {
                TextButton(onClick = { customDns = false }) { Text("Vazgeç") }
            },
        )
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val pal = LocalPalette.current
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
                maxLines = 1,
            )
            Text(
                subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
                maxLines = 2,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = pal.onAccent,
                checkedTrackColor = pal.accent,
            ),
        )
    }
}

private fun strategyHint(mode: String): String = when (mode) {
    "auto" -> "UrbanVPN LinkX → HTTPS → doğrudan WARP sırayla denenir"
    "urban" -> "Yalnız UrbanVPN zinciri; doğrudan WARP denenmez"
    "proxy" -> "LinkX atlanır; yalnız UrbanVPN HTTPS + WARP MASQUE 443 kullanılır"
    "wireguard" -> "Yalnız doğrudan WARP WireGuard (UDP 2408)"
    "masque" -> "Yalnız doğrudan WARP MASQUE (TCP 443/TLS)"
    else -> mode
}
