package com.plus.mualiy.larp.one.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plus.mualiy.larp.one.core.net.ColoDb
import com.plus.mualiy.larp.one.core.net.UrbanCountries
import com.plus.mualiy.larp.one.ui.MainViewModel
import com.plus.mualiy.larp.one.ui.expressive.ECard
import com.plus.mualiy.larp.one.ui.expressive.EChip
import com.plus.mualiy.larp.one.ui.expressive.ERow
import com.plus.mualiy.larp.one.ui.theme.EColors
import com.plus.mualiy.larp.one.vpn.VpnController

@Composable
fun CountriesScreen(onConnect: (String?) -> Unit, vm: MainViewModel) {
    val state by VpnController.state.collectAsState()
    val all = UrbanCountries.ALL // fixed 80

    LazyColumn(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
    ) {
        item {
            Spacer(Modifier.height(26.dp))
            Text(
                "Countries",
                fontSize = 32.sp,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                "80 sabit çıkış · UrbanVPN → WARP zinciri aynı ülkede",
                color = EColors.TextDim, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(14.dp))
        }
        items(all) { e ->
            val active = state.country.equals(e.iso2, true) || state.exitLoc.equals(e.iso2, true)
            ECard {
                ERow(
                    title = "${ColoDb.flag(e.iso2)}  ${e.name}",
                    subtitle = e.iso2 + (if (active) " · aktif zincir" else ""),
                    trailing = {
                        if (active) EChip("ACTIVE", EColors.Ok)
                        else EChip("ZİNCİR", EColors.Accent, dim = true)
                    },
                    onClick = { onConnect(e.iso2) },
                )
            }
            Spacer(Modifier.height(8.dp))
        }
        item { Spacer(Modifier.height(28.dp)) }
    }
}
