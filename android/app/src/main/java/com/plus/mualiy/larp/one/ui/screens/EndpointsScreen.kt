package com.plus.mualiy.larp.one.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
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
import com.plus.mualiy.larp.one.ui.MainViewModel
import com.plus.mualiy.larp.one.ui.miui.MiuiButton
import com.plus.mualiy.larp.one.ui.miui.MiuiCard
import com.plus.mualiy.larp.one.ui.miui.MiuiChip
import com.plus.mualiy.larp.one.ui.miui.MiuiRow
import com.plus.mualiy.larp.one.ui.miui.MiuiSectionTitle
import com.plus.mualiy.larp.one.ui.theme.MiuiColors

@Composable
fun EndpointsScreen(vm: MainViewModel) {
    val ui by vm.ui.collectAsState()

    LazyColumn(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
    ) {
        item {
            Spacer(Modifier.height(26.dp))
            Text("Endpoints", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = MiuiColors.Text)
            Text(
                "WARP anycast candidates — alive = handshake reply (type 2/3).",
                color = MiuiColors.TextDim, fontSize = 12.sp,
            )
            Spacer(Modifier.height(14.dp))
            MiuiButton(
                if (ui.scanning) "Scanning…" else "Scan endpoints",
                onClick = { vm.scan() },
                enabled = !ui.scanning,
            )
            Spacer(Modifier.height(8.dp))
            if (ui.message != null) {
                Text(ui.message ?: "", color = MiuiColors.TextDim, fontSize = 12.sp)
            }
            MiuiSectionTitle(if (ui.scanResults.isEmpty()) "Learned cache" else "Scan results")
        }

        val rows = ui.scanResults.ifEmpty { emptyList() }
        items(rows) { r ->
            MiuiCard {
                MiuiRow(
                    title = r.candidate.label,
                    subtitle = when {
                        r.rttMs != null -> String.format(java.util.Locale.US, "%.0f ms", r.rttMs)
                        else -> "timeout"
                    },
                    trailing = {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MiuiChip(if (r.alive) "ALIVE" else "DOWN", if (r.alive) MiuiColors.Ok else MiuiColors.Bad)
                            if (r.replyKind != null) MiuiChip(r.replyKind ?: "", MiuiColors.Accent, dim = true)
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
                    "No scan yet — tap “Scan endpoints” to probe the anycast ranges.",
                    color = MiuiColors.TextFaint, fontSize = 12.sp,
                )
            }
        }
        item { Spacer(Modifier.height(28.dp)) }
    }
}
