package com.plus.mualiy.larp.one.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.plus.mualiy.larp.one.ui.glass.GlassPanel
import com.plus.mualiy.larp.one.ui.glass.LiquidBackground
import com.plus.mualiy.larp.one.ui.screens.CountriesScreen
import com.plus.mualiy.larp.one.ui.screens.EndpointsScreen
import com.plus.mualiy.larp.one.ui.screens.HomeScreen
import com.plus.mualiy.larp.one.ui.screens.SettingsScreen
import com.plus.mualiy.larp.one.ui.theme.GlassColors

enum class Tab(val label: String) {
    HOME("Home"), COUNTRIES("Countries"), ENDPOINTS("Endpoints"), SETTINGS("Settings")
}

@Composable
fun AppRoot(onConnect: (String?) -> Unit, vm: MainViewModel = viewModel()) {
    var tab by remember { mutableStateOf(Tab.HOME) }

    Box(Modifier.fillMaxSize()) {
        LiquidBackground()
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                when (tab) {
                    Tab.HOME -> HomeScreen(onConnect = onConnect, vm = vm)
                    Tab.COUNTRIES -> CountriesScreen(onConnect = onConnect, vm = vm)
                    Tab.ENDPOINTS -> EndpointsScreen(vm = vm)
                    Tab.SETTINGS -> SettingsScreen(vm = vm)
                }
            }
            GlassPanel(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                cornerRadius = 24.dp,
            ) {
                androidx.compose.foundation.layout.Row {
                    Tab.entries.forEach { t ->
                        val selected = t == tab
                        androidx.compose.material3.TextButton(onClick = { tab = t }) {
                            Text(
                                text = t.label,
                                color = if (selected) GlassColors.Accent else GlassColors.TextDim,
                            )
                        }
                    }
                }
            }
        }
    }
}
