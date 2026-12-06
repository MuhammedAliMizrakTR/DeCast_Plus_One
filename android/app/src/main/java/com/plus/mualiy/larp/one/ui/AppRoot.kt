package com.plus.mualiy.larp.one.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.plus.mualiy.larp.one.ui.miui.MiuiBackground
import com.plus.mualiy.larp.one.ui.miui.MiuiDock
import com.plus.mualiy.larp.one.ui.screens.CountriesScreen
import com.plus.mualiy.larp.one.ui.screens.EndpointsScreen
import com.plus.mualiy.larp.one.ui.screens.HomeScreen
import com.plus.mualiy.larp.one.ui.screens.SettingsScreen

@Composable
fun AppRoot(onConnect: (String?) -> Unit, vm: MainViewModel = viewModel()) {
    var tab by remember { mutableIntStateOf(0) }

    Box(Modifier.fillMaxSize()) {
        MiuiBackground()
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                when (tab) {
                    0 -> HomeScreen(onConnect = onConnect, vm = vm)
                    1 -> CountriesScreen(onConnect = onConnect, vm = vm)
                    2 -> EndpointsScreen(vm = vm)
                    else -> SettingsScreen(vm = vm)
                }
            }
            MiuiDock(
                selected = tab,
                items = listOf(
                    "⌂" to "Home",
                    "◉" to "Countries",
                    "⇄" to "Endpoints",
                    "⚙" to "Settings",
                ),
                onSelect = { tab = it },
            )
        }
    }
}
