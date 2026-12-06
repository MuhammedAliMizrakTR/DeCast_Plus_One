package com.plus.mualiy.larp.one

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.core.content.ContextCompat
import com.plus.mualiy.larp.one.ui.AppRoot
import com.plus.mualiy.larp.one.vpn.LarpVpnService

/**
 * Single-activity host. Two runtime permissions matter:
 *  - VPN consent (one-time system dialog, re-asked only when revoked)
 *  - POST_NOTIFICATIONS (Android 13+) for the foreground status notification
 *
 * Registration happens in property initialisers so callbacks exist before the
 * activity reaches STARTED — calling registerForActivityResult late is what
 * crashed the 2.0 build on some OEM ROMs.
 */
class MainActivity : ComponentActivity() {

    private var pendingCountry: String? = null

    private val vpnPermission =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                LarpVpnService.start(this, pendingCountry)
            }
        }

    private val notifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* optional */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // OEM "huge font" settings (up to 2x) blew up the hero orb and the
            // live-traffic card in 2.2.0. The UI is laid out for a readable
            // 1.0–1.2x range; dp sizes stay untouched, only glyph scaling is
            // capped. Everything remains scrollable and accessible.
            val base = LocalDensity.current
            val capped = Density(base.density, base.fontScale.coerceAtMost(1.15f))
            CompositionLocalProvider(LocalDensity provides capped) {
                AppRoot(onConnect = ::requestVpnAndConnect)
            }
        }
        requestNotificationsIfNeeded()
    }

    /** Connect flow: VPN consent (one-time) → foreground service. */
    fun requestVpnAndConnect(country: String?) {
        pendingCountry = country
        val intent = try {
            VpnService.prepare(this)
        } catch (_: Exception) {
            null
        }
        if (intent != null) {
            vpnPermission.launch(intent)
        } else {
            LarpVpnService.start(this, country)
        }
    }

    private fun requestNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
