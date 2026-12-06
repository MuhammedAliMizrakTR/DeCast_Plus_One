package com.plus.mualiy.larp.one.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.plus.mualiy.larp.one.ui.expressive.AuroraBackground
import com.plus.mualiy.larp.one.ui.diagnostics.DiagnosticsScreen
import com.plus.mualiy.larp.one.ui.screens.CountriesScreen
import com.plus.mualiy.larp.one.ui.screens.HomeScreen
import com.plus.mualiy.larp.one.ui.screens.SettingsScreen
import com.plus.mualiy.larp.one.ui.theme.DeCastOneTheme
import com.plus.mualiy.larp.one.ui.theme.EColors

private data class Tab(val title: String, val icon: ImageVector)

private val TABS = listOf(
    Tab("Bağlantı", Icons.Filled.Home),
    Tab("Ülkeler", Icons.Filled.Search),
    Tab("Ağ", Icons.Filled.List),
    Tab("Ayarlar", Icons.Filled.Settings),
)

@Composable
fun AppRoot(onConnect: (String?) -> Unit, vm: MainViewModel = viewModel()) {
    val ui by vm.ui.collectAsState()
    var tab by remember { mutableIntStateOf(0) }

    DeCastOneTheme(mode = ui.themeMode) {
        AuroraBackground {
            Scaffold(containerColor = Color.Transparent) { _ ->
                Box(
                    Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                ) {
                    Crossfade(targetState = tab, animationSpec = tween(220), label = "tabs") { current ->
                        when (current) {
                            0 -> HomeScreen(
                                vm = vm,
                                onConnect = onConnect,
                                onBrowseCountries = { tab = 1 },
                            )
                            1 -> CountriesScreen(
                                vm = vm,
                                onConnect = onConnect,
                                onConnected = { tab = 0 },
                            )
                            2 -> DiagnosticsScreen(vm = vm, onBrowseCountries = { tab = 1 })
                            else -> SettingsScreen(vm = vm)
                        }
                    }
                    BottomBar(
                        selected = tab,
                        onSelect = { tab = it },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomBar(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(30.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
        tonalElevation = 0.dp,
        shadowElevation = 12.dp,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TABS.forEachIndexed { index, tab ->
                val active = selected == index
                val tint = if (active) EColors.OnAccent else MaterialTheme.colorScheme.onSurfaceVariant
                Column(
                    Modifier
                        .clip(RoundedCornerShape(22.dp))
                        .clickable(
                            interactionSource = MutableInteractionSource(),
                            indication = null,
                        ) { onSelect(index) }
                        .background(
                            if (active) EColors.Accent
                            else Color.Transparent
                        )
                        .padding(horizontal = if (active) 18.dp else 14.dp, vertical = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(tab.icon, contentDescription = tab.title, tint = tint, modifier = Modifier.size(20.dp))
                        if (active) {
                            Spacer(Modifier.width(7.dp))
                            Text(
                                tab.title,
                                color = tint,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Shared vertical rhythm for the scrollable screens (room for the bottom bar). */
val ScreenBottomPadding = 116.dp

@Composable
fun ScreenSpacer() {
    Spacer(Modifier.height(ScreenBottomPadding))
}
