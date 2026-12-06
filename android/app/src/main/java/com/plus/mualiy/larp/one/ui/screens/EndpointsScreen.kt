package com.plus.mualiy.larp.one.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.plus.mualiy.larp.one.ui.MainViewModel
import com.plus.mualiy.larp.one.ui.glass.GlassButton
import com.plus.mualiy.larp.one.ui.glass.GlassPanel
import com.plus.mualiy.larp.one.ui.theme.GlassColors
import java.util.Locale

@Composable
fun EndpointsScreen(vm: MainViewModel) {
    val ui by vm.ui.collectAsState()

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(44.dp))
        Text("WARP endpoint scan", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = GlassColors.Text)
        Text(
            "Stateless 148B handshake probes across the anycast pools",
            color = GlassColors.TextDim, fontSize = 12.sp,
        )
        Spacer(Modifier.height(16.dp))

        GlassButton(
            text = if (ui.scanning) "Scanning…" else "Scan now",
            enabled = !ui.scanning,
            onClick = vm::scan,
        )

        Spacer(Modifier.height(12.dp))
        ui.message?.let {
            Text(it, color = GlassColors.Accent2, fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
        }

        Row(Modifier.fillMaxWidth()) {
            Text("ENDPOINT", color = GlassColors.TextDim, fontSize = 10.sp, modifier = Modifier.weight(1.6f))
            Text("RTT", color = GlassColors.TextDim, fontSize = 10.sp, modifier = Modifier.weight(0.7f))
            Text("REPLY", color = GlassColors.TextDim, fontSize = 10.sp, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(6.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ui.scanResults.filter { it.alive }.take(60)) { r ->
                GlassPanel(Modifier.fillMaxWidth(), cornerRadius = 16.dp) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            r.candidate.label,
                            color = GlassColors.Text, fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1.6f),
                        )
                        Text(
                            String.format(Locale.US, "%.0f ms", r.rttMs ?: 0.0),
                            color = GlassColors.Ok, fontSize = 12.sp, modifier = Modifier.weight(0.7f),
                        )
                        Text(
                            r.replyKind ?: "—",
                            color = GlassColors.TextDim, fontSize = 10.sp, modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            if (ui.scanResults.none { it.alive } && !ui.scanning) {
                item {
                    Spacer(Modifier.height(20.dp))
                    Text(
                        "No alive endpoints yet — run a scan.\nA reply of type handshake_response or cookie_reply proves a live WARP edge.",
                        color = GlassColors.TextDim, fontSize = 12.sp,
                    )
                }
            }
        }
        Spacer(Modifier.height(90.dp))
    }
}
