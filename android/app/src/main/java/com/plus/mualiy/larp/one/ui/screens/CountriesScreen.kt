package com.plus.mualiy.larp.one.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plus.mualiy.larp.one.core.net.ColoDb
import com.plus.mualiy.larp.one.ui.MainViewModel
import com.plus.mualiy.larp.one.ui.miui.MiuiCard
import com.plus.mualiy.larp.one.ui.miui.MiuiChip
import com.plus.mualiy.larp.one.ui.miui.MiuiDivider
import com.plus.mualiy.larp.one.ui.miui.MiuiRow
import com.plus.mualiy.larp.one.ui.miui.MiuiSectionTitle
import com.plus.mualiy.larp.one.ui.theme.MiuiColors
import com.plus.mualiy.larp.one.vpn.VpnController

@Composable
fun CountriesScreen(onConnect: (String?) -> Unit, vm: MainViewModel) {
    val ui by vm.ui.collectAsState()
    val state by VpnController.state.collectAsState()
    val learned = ui.learnedCountries.toMap()
    val all = (ColoDb.COLOS.values.map { it.country } + learned.keys + listOf("TR", "DE", "US", "NL", "GB"))
        .filter { it.length == 2 }
        .map { it.uppercase() }
        .distinct()
        .sorted()

    LazyColumn(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
    ) {
        item {
            Spacer(Modifier.height(26.dp))
            Text("Countries", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = MiuiColors.Text)
            Text(
                "Pick an exit country — the selector scans and verifies via cdn-cgi/trace.",
                color = MiuiColors.TextDim, fontSize = 12.sp,
            )
            MiuiSectionTitle("Exits")
            Spacer(Modifier.height(2.dp))
        }
        items(all) { cc ->
            MiuiCard {
                MiuiRow(
                    title = "${ColoDb.flag(cc)}  ${ColoDb.countryName(cc)}",
                    subtitle = cc + (learned[cc]?.let { " · $it colo(s) known" } ?: ""),
                    trailing = {
                        if (state.country.equals(cc, true) || state.exitLoc.equals(cc, true)) {
                            MiuiChip("ACTIVE", MiuiColors.Ok)
                        } else {
                            MiuiChip(cc, MiuiColors.Accent, dim = true)
                        }
                    },
                    onClick = { onConnect(cc) },
                )
            }
            Spacer(Modifier.height(8.dp))
        }
        item { Spacer(Modifier.height(28.dp)) }
    }
}
