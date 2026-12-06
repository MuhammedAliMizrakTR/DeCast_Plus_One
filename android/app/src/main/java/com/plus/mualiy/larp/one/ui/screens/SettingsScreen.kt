package com.plus.mualiy.larp.one.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plus.mualiy.larp.one.ui.MainViewModel
import com.plus.mualiy.larp.one.ui.glass.GlassButton
import com.plus.mualiy.larp.one.ui.glass.GlassPanel
import com.plus.mualiy.larp.one.ui.theme.GlassColors

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val ui by vm.ui.collectAsState()
    var license by remember { mutableStateOf("") }
    var licenseResult by remember { mutableStateOf<String?>(null) }
    var dns by remember { mutableStateOf(vm.settings.dns) }
    var mtu by remember { mutableStateOf(vm.settings.mtu.toString()) }
    var keepalive by remember { mutableStateOf(vm.settings.keepalive.toString()) }
    var includeV6 by remember { mutableStateOf(vm.settings.includeV6) }
    var includeExp by remember { mutableStateOf(vm.settings.includeExperimental) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(44.dp))
        Text("Settings", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = GlassColors.Text)
        Spacer(Modifier.height(16.dp))

        GlassPanel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp)) {
                Text("WARP+ LICENSE", color = GlassColors.TextDim, fontSize = 11.sp)
                Spacer(Modifier.height(8.dp))
                TextField(
                    value = license, onValueChange = { license = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("XXXX-XXXX-XXXX-XXXX", color = GlassColors.TextDim) },
                    singleLine = true,
                    colors = fieldColors(),
                )
                Spacer(Modifier.height(10.dp))
                GlassButton(text = "Apply", onClick = {
                    vm.applyLicense(license) { licenseResult = it }
                })
                licenseResult?.let {
                    Spacer(Modifier.height(8.dp))
                    Text(it, color = GlassColors.Accent2, fontSize = 12.sp)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    if (ui.warpPlus) "Status: WARP+ active · ${ui.accountType}"
                    else "Status: ${ui.accountType}",
                    color = GlassColors.TextDim, fontSize = 12.sp,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        GlassPanel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp)) {
                Text("TUNNEL", color = GlassColors.TextDim, fontSize = 11.sp)
                Spacer(Modifier.height(10.dp))
                SettingField("DNS", dns, { dns = it })
                SettingField("MTU", mtu, { mtu = it })
                SettingField("Keepalive (s)", keepalive, { keepalive = it })
                Spacer(Modifier.height(6.dp))
                SettingSwitch("IPv6 endpoints", includeV6) { includeV6 = it; vm.settings.includeV6 = it }
                SettingSwitch("Experimental prefixes", includeExp) { includeExp = it; vm.settings.includeExperimental = it }
                Spacer(Modifier.height(10.dp))
                GlassButton(text = "Save tunnel settings", onClick = {
                    vm.settings.dns = dns
                    vm.settings.mtu = mtu.toIntOrNull() ?: 1280
                    vm.settings.keepalive = keepalive.toIntOrNull() ?: 25
                    licenseResult = "Saved ✓"
                })
            }
        }

        Spacer(Modifier.height(14.dp))

        GlassPanel(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp)) {
                Text("ACCOUNT & DATA", color = GlassColors.TextDim, fontSize = 11.sp)
                Spacer(Modifier.height(10.dp))
                GlassButton(text = "Erase account & cache", accent = GlassColors.Bad, onClick = { vm.wipe() })
                Spacer(Modifier.height(14.dp))
                Text("DeCast One 1.0.0 — Mualiy Labs V3", color = GlassColors.TextDim, fontSize = 11.sp)
                Text(
                    "Reverse-engineered WARP anycast · Apache-2.0",
                    color = GlassColors.TextDim, fontSize = 11.sp,
                )
            }
        }
        Spacer(Modifier.height(110.dp))
    }
}

@Composable
private fun SettingField(label: String, value: String, onChange: (String) -> Unit) {
    Column {
        Text(label, color = GlassColors.TextDim, fontSize = 11.sp)
        TextField(
            value = value, onValueChange = onChange,
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            colors = fieldColors(),
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = GlassColors.Text, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = GlassColors.Accent,
                checkedTrackColor = GlassColors.Accent.copy(alpha = 0.35f),
            ),
        )
    }
}

@Composable
private fun fieldColors() = TextFieldDefaults.colors(
    focusedContainerColor = Color.White.copy(alpha = 0.06f),
    unfocusedContainerColor = Color.White.copy(alpha = 0.04f),
    focusedIndicatorColor = GlassColors.Accent,
    unfocusedIndicatorColor = Color.Transparent,
    cursorColor = GlassColors.Accent,
    focusedTextColor = GlassColors.Text,
    unfocusedTextColor = GlassColors.Text,
)
