package com.plus.mualiy.larp.one.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.plus.mualiy.larp.one.core.net.ColoDb
import com.plus.mualiy.larp.one.ui.MainViewModel
import com.plus.mualiy.larp.one.ui.glass.GlassPanel
import com.plus.mualiy.larp.one.ui.theme.GlassColors

@Composable
fun CountriesScreen(onConnect: (String?) -> Unit, vm: MainViewModel) {
    val ui by vm.ui.collectAsState()
    var query by remember { mutableStateOf("") }

    // Learned countries first (verified on this network), then the global list.
    val learned = ui.learnedCountries.toMap()
    val all = ColoDb.COUNTRY_NAMES.keys.sorted()
    val rows = all.filter {
        query.isBlank() ||
            ColoDb.countryName(it).contains(query, true) ||
            it.contains(query, true)
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(44.dp))
        Text("Choose exit country", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = GlassColors.Text)
        Text(
            "Verified on your network first · then global",
            color = GlassColors.TextDim, fontSize = 12.sp,
        )
        Spacer(Modifier.height(16.dp))

        TextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search country…", color = GlassColors.TextDim) },
            singleLine = true,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.White.copy(alpha = 0.06f),
                unfocusedContainerColor = Color.White.copy(alpha = 0.04f),
                focusedIndicatorColor = GlassColors.Accent,
                unfocusedIndicatorColor = Color.Transparent,
                cursorColor = GlassColors.Accent,
                focusedTextColor = GlassColors.Text,
                unfocusedTextColor = GlassColors.Text,
            ),
        )

        Spacer(Modifier.height(12.dp))

        LazyColumn(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
            // ⚡ fastest = no country pin (nearest colo)
            item {
                CountryRow(
                    flag = "⚡", name = "Fastest (nearest colo)", code = "AUTO",
                    verified = false, onClick = { onConnect(null) },
                )
            }
            items(rows) { cc ->
                CountryRow(
                    flag = ColoDb.flag(cc),
                    name = ColoDb.countryName(cc),
                    code = cc,
                    verified = learned.containsKey(cc),
                    count = learned[cc],
                    onClick = { onConnect(cc) },
                )
            }
        }
        Spacer(Modifier.height(90.dp))
    }
}

@Composable
private fun CountryRow(
    flag: String,
    name: String,
    code: String,
    verified: Boolean,
    count: Int? = null,
    onClick: () -> Unit,
) {
    GlassPanel(Modifier.fillMaxWidth().clickable(onClick = onClick), cornerRadius = 20.dp) {
        Row(
            Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(flag, fontSize = 26.sp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(name, color = GlassColors.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text(code, color = GlassColors.TextDim, fontSize = 11.sp)
            }
            if (verified) {
                Text(
                    "✓ verified${count?.let { " · $it" } ?: ""}",
                    color = GlassColors.Ok, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
