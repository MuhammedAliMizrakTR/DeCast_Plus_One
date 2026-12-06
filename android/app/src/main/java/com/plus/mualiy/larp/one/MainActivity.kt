package com.plus.mualiy.larp.one

import android.app.Activity
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.plus.mualiy.larp.one.ui.AppRoot
import com.plus.mualiy.larp.one.ui.theme.DeCastOneTheme
import com.plus.mualiy.larp.one.ui.theme.GlassColors
import com.plus.mualiy.larp.one.vpn.LarpVpnService

class MainActivity : ComponentActivity() {

    private var pendingCountry: String? = null

    private val vpnPermission =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                LarpVpnService.start(this, pendingCountry)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            DeCastOneTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = GlassColors.BgDeep) {
                    AppRoot(onConnect = ::requestVpnAndConnect)
                }
            }
        }
        maybeRequestNotifications()
    }

    /** Connect flow: VPN consent (one-time) → foreground service. */
    fun requestVpnAndConnect(country: String?) {
        pendingCountry = country
        val intent = VpnService.prepare(this)
        if (intent != null) {
            vpnPermission.launch(intent)
        } else {
            LarpVpnService.start(this, country)
        }
    }

    private fun maybeRequestNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
                .launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
