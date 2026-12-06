package com.plus.mualiy.larp.one.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.plus.mualiy.larp.one.MainActivity
import com.plus.mualiy.larp.one.R
import com.plus.mualiy.larp.one.core.crypto.Crypto
import com.plus.mualiy.larp.one.core.net.ColoDb
import com.plus.mualiy.larp.one.core.net.EndpointScanner
import com.plus.mualiy.larp.one.core.net.Endpoints
import com.plus.mualiy.larp.one.core.net.Selector
import com.plus.mualiy.larp.one.core.store.AccountStore
import com.plus.mualiy.larp.one.core.warp.WarpApi
import com.plus.mualiy.larp.one.core.wireguard.Engine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.net.InetSocketAddress
import java.net.URL

/**
 * Full VPN service: owns the TUN interface, runs the userspace WireGuard
 * engine against the WARP anycast edge and executes the rank→verify→learn
 * country-selection loop until /cdn-cgi/trace confirms the target country.
 */
class LarpVpnService : VpnService() {

    companion object {
        const val ACTION_CONNECT = "com.plus.mualiy.larp.one.CONNECT"
        const val ACTION_DISCONNECT = "com.plus.mualiy.larp.one.DISCONNECT"
        const val EXTRA_COUNTRY = "country"
        private const val CHANNEL_ID = "larp_vpn"
        private const val NOTIF_ID = 1

        fun start(context: Context, country: String?) {
            val intent = Intent(context, LarpVpnService::class.java).setAction(ACTION_CONNECT)
            if (country != null) intent.putExtra(EXTRA_COUNTRY, country)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, LarpVpnService::class.java).setAction(ACTION_DISCONNECT)
            )
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var store: AccountStore
    private var tun: ParcelFileDescriptor? = null
    private var engine: Engine? = null

    override fun onCreate() {
        super.onCreate()
        store = AccountStore(this)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISCONNECT -> {
                teardown("Disconnected")
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_CONNECT -> {
                val country = intent.getStringExtra(EXTRA_COUNTRY) ?: store.targetCountry
                startForeground(NOTIF_ID, notification(getString(R.string.notif_connecting)))
                scope.launch { connect(country) }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        teardown(null)
        scope.cancel()
        super.onDestroy()
    }

    override fun onRevoke() {
        teardown("VPN permission revoked")
        stopSelf()
        super.onRevoke()
    }

    // -- connect pipeline ---------------------------------------------------

    private suspend fun connect(country: String?) {
        try {
            VpnController.update { it.copy(status = VpnController.Status.CONNECTING, country = country, message = null) }

            // 1. Ensure a WARP identity exists.
            val account = store.loadAccount() ?: run {
                val reg = WarpApi.register()
                store.saveAccount(reg)
                store.loadAccount()!!
            }

            // 2. Rank candidates for the target country.
            val candidates = Endpoints.smartCandidates(
                perPrefix = 8,
                ports = Endpoints.DEFAULT_PORTS,
                includeV6 = store.includeV6,
                includeExperimental = store.includeExperimental,
            )
            val scan = if (country != null) {
                VpnController.update { it.copy(message = "Scanning endpoints…") }
                val results = EndpointScanner.scan(
                    candidates, account.keys(), timeoutMs = 1_500,
                )
                store.mergeScanResults(
                    results.map {
                        AccountStore.EndpointScannerResult(
                            it.candidate.label, it.alive, it.rttMs, it.replyKind
                        )
                    }
                )
                results
            } else emptyList()

            val ranked = if (country != null) {
                Selector.rank(country.uppercase(), store, freshScan = scan, untested = candidates)
            } else {
                Selector.rank("??", store, freshScan = scan, untested = candidates).ifEmpty {
                    listOf(Selector.RankedCandidate(candidates.first(), 1.0, "default", null, null, null))
                }
            }

            // 3. Verify loop: tunnel up → /cdn-cgi/trace → loc == target?
            val maxAttempts = 8
            var verified: Triple<String, String?, String?>? = null // endpoint, colo, loc
            val base = ranked.ifEmpty { listOf(Selector.RankedCandidate(candidates.first(), 1.0, "fallback", null, null, null)) }
            for ((i, cand) in base.take(maxAttempts).withIndex()) {
                VpnController.update {
                    it.copy(
                        status = VpnController.Status.VERIFYING,
                        endpoint = cand.endpoint.label,
                        attempt = i + 1,
                        maxAttempts = maxAttempts,
                        message = "Verifying ${cand.endpoint.label}…",
                    )
                }
                startTunnel(account, cand.endpoint)
                val (colo, loc, warpOn) = probeTrace()
                store.mergeTrace(cand.endpoint.label, colo, loc, warpOn)

                val ok = country == null || (loc != null && loc.equals(country, true) && warpOn)
                if (ok) {
                    verified = Triple(cand.endpoint.label, colo, loc)
                    break
                }
                teardownTunnelOnly()
            }

            if (verified == null) {
                fail("Could not reach ${country ?: "any exit"} in $maxAttempts attempts")
                return
            }

            // 4. Final tunnel on the verified endpoint.
            val endpointLabel = verified.first
            val endpoint = Selector.candidateOf(endpointLabel)
            startTunnel(account, endpoint)
            val now = System.currentTimeMillis()
            VpnController.update {
                it.copy(
                    status = VpnController.Status.CONNECTED,
                    endpoint = endpointLabel,
                    colo = verified.second,
                    exitLoc = verified.third ?: country,
                    connectedAt = now,
                    message = null,
                )
            }
            store.targetCountry = country
            startForeground(NOTIF_ID, notification(getString(R.string.notif_connected, VpnController.state.value.countryLabel)))
            startStatsLoop()
        } catch (e: Exception) {
            fail(e.message ?: "connection failed")
        }
    }

    private fun AccountStore.Account.keys() = Crypto.keyPairFromPrivate(privateKey)

    private fun startTunnel(account: AccountStore.Account, endpoint: Endpoints.Candidate) {
        teardownTunnelOnly()
        val builder = Builder()
            .setSession("DeCast One")
            .setMtu(store.mtu)
            .addAddress(account.addressV4, 32)
            .addRoute("0.0.0.0", 0)
            .addDnsServer(store.dns)
        if (account.addressV6.isNotBlank()) {
            runCatching { builder.addAddress(account.addressV6, 128) }
            runCatching { builder.addRoute("::", 0) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) builder.setMetered(false)
        tun = builder.establish() ?: throw IllegalStateException("VpnService builder failed")

        engine = Engine(
            config = Engine.Config(
                localKeys = account.keys(),
                remoteStatic = android.util.Base64.decode(WarpApi.WARP_SERVER_PUBLIC_KEY, android.util.Base64.DEFAULT),
                endpoint = InetSocketAddress(
                    java.net.InetAddress.getByName(endpoint.ip), endpoint.port
                ),
                keepaliveSeconds = store.keepalive,
                mtu = store.mtu,
            ),
            service = this,
            scope = scope,
        ).also { it.start(tun!!.fileDescriptor) }
    }

    /** Fetch /cdn-cgi/trace *through* the tunnel (the only ground truth). */
    private suspend fun probeTrace(): Triple<String?, String?, Boolean> {
        return try {
            val text = URL("https://www.cloudflare.com/cdn-cgi/trace")
                .openConnection().apply { connectTimeout = 8_000; readTimeout = 8_000 }
                .getInputStream().bufferedReader().readText()
            val (colo, loc, warp) = ColoDb.parseTrace(text)
            Triple(colo, loc, warp)
        } catch (_: Exception) {
            Triple(null, null, false)
        }
    }

    private fun startStatsLoop() {
        scope.launch {
            while (true) {
                kotlinx.coroutines.delay(2_000)
                val e = engine ?: break
                VpnController.update {
                    it.copy(txBytes = e.stats.txBytes.get(), rxBytes = e.stats.rxBytes.get())
                }
            }
        }
    }

    private fun fail(message: String) {
        teardownTunnelOnly()
        VpnController.update { it.copy(status = VpnController.Status.ERROR, message = message) }
        startForeground(NOTIF_ID, notification(message))
    }

    private fun teardownTunnelOnly() {
        engine?.stop(); engine = null
        tun?.close(); tun = null
    }

    private fun teardown(message: String?) {
        teardownTunnelOnly()
        VpnController.reset(message)
    }

    // -- notifications ------------------------------------------------------

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(NotificationManager::class.java)
            mgr.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notif_channel_name),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply { description = getString(R.string.notif_channel_desc) }
            )
        }
    }

    private fun notification(text: String): Notification {
        val pi = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setContentIntent(pi)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }
}
