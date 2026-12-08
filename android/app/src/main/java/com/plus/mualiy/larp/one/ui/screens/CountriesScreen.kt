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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plus.mualiy.larp.one.core.net.ColoDb
import com.plus.mualiy.larp.one.core.net.UrbanCountries
import com.plus.mualiy.larp.one.ui.MainViewModel
import com.plus.mualiy.larp.one.ui.ScreenSpacer
import com.plus.mualiy.larp.one.ui.expressive.EChip
import com.plus.mualiy.larp.one.ui.theme.LocalGlass
import com.plus.mualiy.larp.one.ui.theme.LocalPalette
import com.plus.mualiy.larp.one.vpn.VpnController

private enum class Filter { ALL, FAVORITES, RECENT }

@Composable
fun CountriesScreen(
    vm: MainViewModel,
    onConnect: (String?) -> Unit,
    onConnected: () -> Unit,
) {
    val ui by vm.ui.collectAsState()
    val state by VpnController.state.collectAsState()
    val pal = LocalPalette.current
    val glass = LocalGlass.current
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(Filter.ALL) }

    val source = when (filter) {
        Filter.ALL -> UrbanCountries.ALL
        Filter.FAVORITES -> UrbanCountries.ALL.filter { e -> ui.favorites.any { it.equals(e.iso2, true) } }
        Filter.RECENT -> ui.recents.mapNotNull { code ->
            UrbanCountries.byIso(code)?.let { UrbanCountries.Entry(it.iso2, it.name) }
        }
    }
    val filtered = if (query.isBlank()) source else source.filter {
        it.name.contains(query, true) || it.iso2.contains(query, true)
    }
    val sorted = filtered.sortedWith(
        compareBy<UrbanCountries.Entry>(
            { e -> !ui.favorites.any { it.equals(e.iso2, true) } },
            { e -> e.name },
        )
    )

    LazyColumn(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
    ) {
        item {
            Spacer(Modifier.height(14.dp))
            Text(
                "Ülkeler",
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 30.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-0.6).sp,
            )
            Text(
                "UrbanVPN LinkX → WARP · seçtiğin ülkeden çıkış",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Ülke ara…", fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Temizle")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip("Tümü", filter == Filter.ALL) { filter = Filter.ALL }
                FilterChip("Favoriler", filter == Filter.FAVORITES) { filter = Filter.FAVORITES }
                FilterChip("Son", filter == Filter.RECENT) { filter = Filter.RECENT }
                Spacer(Modifier.weight(1f))
                if (ui.favorites.isNotEmpty()) {
                    EChip("${ui.favorites.size} favori", pal.warn)
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        if (filter == Filter.ALL && query.isBlank()) {
            item(key = "__direct_fastest__") {
                val active = state.country == null && (state.isConnected || state.isBusy)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .clickable(
                            interactionSource = MutableInteractionSource(),
                            indication = null,
                        ) {
                            vm.setTargetCountry(null)
                            onConnect(null)
                            onConnected()
                        }
                        .background(
                            when {
                                active -> pal.accent.copy(alpha = 0.14f)
                                glass.enabled -> glass.fillTop.copy(alpha = 0.55f)
                                else -> MaterialTheme.colorScheme.surfaceContainer
                            }
                        )
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("🌐", fontSize = 21.sp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "En hızlı WARP (Doğrudan)",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "UrbanVPN olmadan en yakın Cloudflare çıkışı",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.height(9.dp))
            }
        }

        if (sorted.isEmpty()) {
            item {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 46.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("🌍", fontSize = 38.sp)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            when {
                                query.isNotBlank() -> "\"$query\" için sonuç yok"
                                filter == Filter.FAVORITES -> "Henüz favori yok"
                                filter == Filter.RECENT -> "Henüz bağlantı geçmişi yok"
                                else -> "Ülke bulunamadı"
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }

        items(sorted, key = { it.iso2 }) { entry ->
            val active = state.country.equals(entry.iso2, true) || state.exitLoc.equals(entry.iso2, true)
            val favorite = ui.favorites.any { it.equals(entry.iso2, true) }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .clickable(
                        interactionSource = MutableInteractionSource(),
                        indication = null,
                    ) {
                        onConnect(entry.iso2)
                        onConnected()
                    }
                    .background(
                        when {
                            active -> pal.accent.copy(alpha = 0.14f)
                            glass.enabled -> glass.fillTop.copy(alpha = 0.55f)
                            else -> MaterialTheme.colorScheme.surfaceContainer
                        }
                    )
                    .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(ColoDb.flag(entry.iso2), fontSize = 21.sp)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        entry.name,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            entry.iso2,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp,
                        )
                    }
                }
                if (active) {
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(pal.accent)
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            tint = pal.onAccent,
                            modifier = Modifier.size(12.dp),
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            "AKTİF",
                            color = pal.onAccent,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Black,
                        )
                    }
                }
                IconButton(onClick = { vm.toggleFavorite(entry.iso2) }) {
                    Icon(
                        Icons.Filled.Star,
                        contentDescription = if (favorite) "Favoriden çıkar" else "Favoriye ekle",
                        tint = if (favorite) pal.warn else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.height(7.dp))
        }

        item { ScreenSpacer() }
    }
}

@Composable
private fun FilterChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val pal = LocalPalette.current
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .clickable(
                interactionSource = MutableInteractionSource(),
                indication = null,
                onClick = onClick,
            )
            .background(
                if (selected) pal.accent
                else MaterialTheme.colorScheme.surfaceContainerHigh
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(
            text,
            color = if (selected) pal.onAccent else MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}
