package com.plus.mualiy.larp.one.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.plus.mualiy.larp.one.ui.expressive.AuroraBackground
import com.plus.mualiy.larp.one.ui.screens.CountriesScreen
import com.plus.mualiy.larp.one.ui.screens.HomeScreen
import com.plus.mualiy.larp.one.ui.screens.SettingsScreen
import com.plus.mualiy.larp.one.ui.theme.DeCastOneTheme
import com.plus.mualiy.larp.one.ui.theme.LocalGlass
import com.plus.mualiy.larp.one.ui.theme.LocalPalette
import com.plus.mualiy.larp.one.vpn.VpnController

/** Bottom padding that clears the floating navigation bar on every screen. */
val ScreenBottomPadding = 16.dp

private data class Tab(val title: String, val icon: ImageVector)

private val TABS = listOf(
    Tab("Bağlantı", Icons.Filled.Home),
    Tab("Ülkeler", Icons.Filled.Search),
    Tab("Ayarlar", Icons.Filled.Settings),
)

@Composable
fun AppRoot(onConnect: (String?) -> Unit, vm: MainViewModel = viewModel()) {
    val ui by vm.ui.collectAsState()
    val vpnState by VpnController.state.collectAsState()
    var tab by remember { mutableIntStateOf(0) }

    LaunchedEffect(vpnState.status) {
        vm.refresh()
    }

    DeCastOneTheme(mode = ui.themeMode, style = ui.themeStyle) {
        AuroraBackground {
            // Scaffold keeps the floating bar *outside* the content area, so
            // cards can never sit underneath it (2.2.0 drew the bar on top of
            // the scrolling list).
            Scaffold(
                containerColor = Color.Transparent,
                bottomBar = {
                    BottomBar(
                        selected = tab,
                        onSelect = { tab = it },
                        modifier = Modifier
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                },
            ) { inner ->
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(inner)
                ) {
                    Crossfade(targetState = tab, animationSpec = tween(220), label = "tabs") { current ->
                        when (current) {
                            0 -> HomeScreen(
                                vm = vm,
                                onConnect = onConnect,
                                onBrowseCountries = { tab = 1 },
                                onOpenSettings = { tab = 2 },
                            )
                            1 -> CountriesScreen(
                                vm = vm,
                                onConnect = onConnect,
                                onConnected = { tab = 0 },
                            )
                            else -> SettingsScreen(vm = vm)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BottomBar(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val glass = LocalGlass.current
    val pal = LocalPalette.current
    val shape = RoundedCornerShape(32.dp)
    Row(
        modifier
            .fillMaxWidth()
            .shadow(18.dp, shape, clip = false)
            .clip(shape)
            .background(
                if (glass.enabled) {
                    Brush.verticalGradient(listOf(glass.fillTop, glass.fillBottom))
                } else {
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                    )
                }
            )
            .border(
                1.dp,
                if (glass.enabled) glass.borderTop.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                shape,
            )
            .padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TABS.forEachIndexed { index, tab ->
            val active = index == selected
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (active) pal.accent else Color.Transparent)
                    .clickable(
                        interactionSource = MutableInteractionSource(),
                        indication = ripple(bounded = true),
                    ) { onSelect(index) }
                    .padding(horizontal = if (active) 16.dp else 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    tab.icon,
                    contentDescription = tab.title,
                    tint = if (active) pal.onAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                if (active) {
                    Spacer(Modifier.width(7.dp))
                    Text(
                        tab.title,
                        color = pal.onAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
fun ScreenSpacer() {
    Spacer(Modifier.height(ScreenBottomPadding))
}
