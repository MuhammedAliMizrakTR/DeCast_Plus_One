package com.plus.mualiy.larp.one.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.plus.mualiy.larp.one.ui.MainViewModel
import com.plus.mualiy.larp.one.ui.expressive.EButton
import com.plus.mualiy.larp.one.ui.expressive.ECard
import com.plus.mualiy.larp.one.ui.expressive.EChip
import com.plus.mualiy.larp.one.ui.expressive.ERow
import com.plus.mualiy.larp.one.ui.expressive.ESectionTitle
import com.plus.mualiy.larp.one.ui.theme.EColors
import java.util.Locale

@Composable
fun EndpointsScreen(vm: MainViewModel) {
    val ui by vm.ui.collectAsState()
    val rows = ui.scanResults

    LazyColumn(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
    ) {
        item {
            Spacer(Modifier.height(26.dp))
            Text(
                "Endpoints",
                fontSize = 32.sp,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                "WARP anycast adayları — alive = el sıkışma yanıtı.",
                color = EColors.TextDim, fontSize = 13.sp, fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(14.dp))
            EButton(
                if (ui.scanning) "Taranıyor…" else "Uç noktaları tara",
                onClick = { vm.scan() },
                enabled = !ui.scanning,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            if (ui.message != null) {
                Text(ui.message ?: "", color = EColors.TextDim, fontSize = 12.sp)
            }
            ESectionTitle(if (rows.isEmpty()) "Önbellek boş" else "Tarama sonuçları")
        }
        items(rows) { r ->
            ECard {
                ERow(
                    title = r.candidate.label,
                    subtitle = r.rttMs?.let { String.format(Locale.US, "%.0f ms", it) } ?: "timeout",
                    trailing = {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            EChip(if (r.alive) "ALIVE" else "DOWN", if (r.alive) EColors.Ok else EColors.Bad)
                            if (r.replyKind != null) EChip(r.replyKind ?: "", EColors.Accent2, dim = true)
                        }
                    },
                )
            }
            Spacer(Modifier.height(8.dp))
        }
        if (rows.isEmpty()) {
            item {
                Spacer(Modifier.height(10.dp))
                Text(
                    "Henüz tarama yok — zincir modu taramayı otomatik de yapar.",
                    color = EColors.TextFaint, fontSize = 12.sp,
                )
            }
        }
        item { Spacer(Modifier.height(28.dp)) }
    }
}
