package com.plus.mualiy.larp.one.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.plus.mualiy.larp.one.ui.screens.CountriesScreen
import com.plus.mualiy.larp.one.ui.screens.EndpointsScreen
import com.plus.mualiy.larp.one.ui.screens.HomeScreen
import com.plus.mualiy.larp.one.ui.screens.SettingsScreen
import com.plus.mualiy.larp.one.ui.theme.EColors

@Composable
fun AppRoot(onConnect: (String?) -> Unit, vm: MainViewModel = viewModel()) {
    var tab by remember { mutableIntStateOf(0) }

    val tabs = listOf("Home", "Countries", "Endpoints", "Settings")
    val glyphs = listOf("⌂", "◉", "⇄", "⚙")

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> HomeScreen(onConnect = onConnect, vm = vm)
                1 -> CountriesScreen(onConnect = onConnect, vm = vm)
                2 -> EndpointsScreen(vm = vm)
                else -> SettingsScreen(vm = vm)
            }
        }
        NavigationBar(containerColor = EColors.Surface) {
            tabs.forEachIndexed { i, title ->
                NavigationBarItem(
                    selected = tab == i,
                    onClick = { tab = i },
                    icon = { Text(glyphs[i], fontSize = 18.sp) },
                    label = { Text(title) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = EColors.OnAccent,
                        selectedTextColor = EColors.Accent,
                        indicatorColor = EColors.Accent,
                        unselectedIconColor = EColors.TextDim,
                        unselectedTextColor = EColors.TextDim,
                    ),
                )
            }
        }
    }
}
