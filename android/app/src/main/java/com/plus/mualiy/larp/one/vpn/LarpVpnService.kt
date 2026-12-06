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
import com.plus.mualiy.larp.one.core.masque.MasqueClient
import com.plus.mualiy.larp.one.core.masque.MasqueEngine
import com.plus.mualiy.larp.one.core.net.ColoDb
import com.plus.mualiy.larp.one.core.net.EndpointScanner
import com.plus.mualiy.larp.one.core.net.Endpoints
import com.plus.mualiy.larp.one.core.net.Selector
import com.plus.mualiy.larp.one.core.store.AccountStore
import com.plus.mualiy.larp.one.core.urban.UrbanHop
import com.plus.mualiy.larp.one.core.warp.WarpApi
import com.plus.mualiy.larp.one.core.wireguard.Engine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.URL

/**
 * Full VPN service with **dynamic success mode**: rank → verify → learn, and
 * when a round fails it keeps retrying with backoff and automatically falls
 * back from WireGuard UDP to MASQUE (CONNECT-IP over TCP 443) — whichever
 * transport first verifies the target exit wins and stays monitored.
 */
class LarpVpnService : VpnService() {

    companion object {
        const val ACTION_CONNECT = "com.plus.mualiy.larp.one.CONNECT"
        const val ACTION_DISCONNECT = "com.plus.mualiy.larp.one.DISCONNECT"
        const val EXTRA_COUNTRY = "country"
        private const val CHANNEL_ID = "larp_vpn"
        private const val NOTIF_ID = 1

        /** Fixed tunnel MTU (1280 = WireGuard-safe). */
        const val TUNNEL_MTU = 1280

        private const val ATTEMPTS_PER_ROUND = 6
        private const val HANDSHAKE_WAIT_MS = 9_000L
        private const val BACKOFF_BASE_S = 8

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
    private var masqueEngine: MasqueEngine? = null
    @Volatile private var running = true

    override fun onCreate() {
        super.onCreate()
        store = AccountStore(this)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISCONNECT -> {
                running = false
                teardown("Disconnected")
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_CONNECT -> {
                val country = intent.getStringExtra(EXTRA_COUNTRY) ?: store.targetCountry
                running = true
                startForeground(NOTIF_ID, notification(getString(R.string.notif_connecting)))
                scope.launch { dynamicConnectLoop(country) }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        teardown(null)
        scope.cancel()
        super.onDestroy()
    }

    override fun onRevoke() {
        running = false
        teardown("VPN permission revoked")
        stopSelf()
        super.onRevoke()
    }

    // -- dynamic success mode ----------------------------------------------

    private suspend fun dynamicConnectLoop(country: String?) {
        var round = 0
        while (scope.isActive && running) {
            round++
            val ok = try {
                attemptRound(country, round)
            } catch (e: Exception) {
                VpnController.update { it.copy(message = e.message) }
                false
            }
            if (ok) {
                monitorUntilDead(country)
                if (!running) return
                VpnController.update {
                    it.copy(status = VpnController.Status.RETRYING, message = "Tunnel lost — reconnecting…", round = round)
                }
            } else if (running) {
                val wait = (BACKOFF_BASE_S * round).coerceAtMost(60)
                for (s in wait downTo 1) {
                    if (!running || !scope.isActive) return
                    VpnController.update {
                        it.copy(
                            status = VpnController.Status.RETRYING,
                            message = "Round $round failed — retrying in ${s}s",
                            round = round,
                        )
                    }
                    delay(1_000)
                }
            }
        }
    }

    /** One full round: scan → WireGuard attempts → MASQUE fallback. */
    private suspend fun attemptRound(country: String?, round: Int): Boolean {
        VpnController.update {
            it.copy(
                status = VpnController.Status.CONNECTING,
                country = country,
                round = round,
                attempt = 0,
                maxAttempts = ATTEMPTS_PER_ROUND,
                message = null,
                phase = "Preparing WARP identity…",
            )
        }

        // 0. WARP identity (register if needed).
        val account = store.loadAccount() ?: run {
            val reg = WarpApi.register()
            store.saveAccount(reg)
            store.loadAccount()!!
        }

        // 1. Scan (protected sockets) + rank candidates.
        val candidates = Endpoints.smartCandidates(
            perPrefix = 8,
            ports = Endpoints.DEFAULT_PORTS,
            includeV6 = store.includeV6,
            includeExperimental = store.includeExperimental,
        )
        val scan = if (country != null) {
            VpnController.update { it.copy(phase = "Scanning WARP endpoints…") }
            EndpointScanner.scan(candidates, account.keys(), protector = this).also { results ->
                store.mergeScanResults(
                    results.map {
                        AccountStore.EndpointScannerResult(it.candidate.label, it.alive, it.rttMs, it.replyKind)
                    }
                )
            }
        } else emptyList()

        val ranked = if (country != null) {
            Selector.rank(country.uppercase(), store, freshScan = scan, untested = candidates)
        } else {
            Selector.rank("??", store, freshScan = scan, untested = candidates)
        }
        val base = ranked.ifEmpty {
            candidates.take(ATTEMPTS_PER_ROUND).map {
                Selector.RankedCandidate(it, 1.0, "fallback", null, null, null)
            }
        }

        // 2. CHAIN (2.0 default path): UrbanVPN <country> → WARP → internet.
        if (country != null && store.transportMode != VpnController.Transport.WIREGUARD.id &&
            store.transportMode != VpnController.Transport.MASQUE.id
        ) {
            if (!running) return false
            if (tryChain(account, country)) return true
        }

        // 3. WireGuard attempts (skip if transport forced to masque).
        if (store.transportMode != VpnController.Transport.MASQUE.id) {
            for ((i, cand) in base.take(ATTEMPTS_PER_ROUND).withIndex()) {
                if (!running) return false
                VpnController.update {
                    it.copy(
                        status = VpnController.Status.VERIFYING,
                        endpoint = cand.endpoint.label,
                        transport = VpnController.Transport.WIREGUARD.id,
                        attempt = i + 1,
                        phase = "WireGuard · ${cand.endpoint.label}",
                        message = "Handshaking…",
                    )
                }
                try {
                    startWgTunnel(account, cand.endpoint)
                    val up = engine?.waitConnected(HANDSHAKE_WAIT_MS) ?: false
                    if (up) {
                        val (colo, loc, warpOn) = probeTrace()
                        store.mergeTrace(cand.endpoint.label, colo, loc, warpOn)
                        if (matches(country, loc, warpOn)) {
                            connected(VpnController.Transport.WIREGUARD, cand.endpoint.label, colo, loc, country)
                            return true
                        }
                    }
                } catch (_: Exception) {
                }
                teardownTunnelOnly()
            }
        }

        // 3. MASQUE over TCP 443 fallback (skip if transport forced to wireguard).
        if (store.transportMode != VpnController.Transport.WIREGUARD.id) {
            if (!running) return false
            VpnController.update {
                it.copy(
                    status = VpnController.Status.VERIFYING,
                    endpoint = "engage.cloudflareclient.com:443",
                    transport = VpnController.Transport.MASQUE.id,
                    attempt = ATTEMPTS_PER_ROUND,
                    phase = "MASQUE · TCP 443",
                    message = "Connecting CONNECT-IP tunnel…",
                )
            }
            try {
                startMasqueTunnel(account)
                val (colo, loc, warpOn) = probeTrace()
                if (matches(country, loc, warpOn)) {
                    connected(VpnController.Transport.MASQUE, "engage.cloudflareclient.com:443", colo, loc, country)
                    return true
                }
            } catch (_: Exception) {
            }
            teardownTunnelOnly()
        }
        return false
    }

    /**
     * 2.0 chain: device → [UrbanVPN in <country>] → [WARP] → internet.
     * Hop 1 = HTTP CONNECT through the Urban proxy; hop 2 = WARP MASQUE
     * CONNECT-IP speaking TLS through that tunnel. The exit is verified with
     * /cdn-cgi/trace like every other path.
     */
    private suspend fun tryChain(account: AccountStore.Account, country: String): Boolean {
        fun hops(h1: String, h2: String) = VpnController.update {
            it.copy(
                chain = true,
                hops = listOf(
                    VpnController.HopState("urban", "UrbanVPN $country", h1),
                    VpnController.HopState("warp", "WARP", h2),
                    VpnController.HopState("internet", "Internet", if (h2 == "up") "up" else "idle"),
                ),
            )
        }
        hops("wait", "idle")
        var hop: UrbanHop.HopConnection? = null
        try {
            VpnController.update {
                it.copy(
                    status = VpnController.Status.VERIFYING,
                    transport = VpnController.Transport.CHAIN.id,
                    endpoint = "UrbanVPN $country → WARP",
                    phase = "UrbanVPN $country bağlantısı…",
                    message = null,
                )
            }
            hop = withContext(Dispatchers.IO) {
                UrbanHop.connect(country, protector = this@LarpVpnService)
            }
            hops("up", "wait")

            VpnController.update { it.copy(phase = "WARP (MASQUE TCP 443) zincir üzerinden…") }
            val client = MasqueClient(
                authToken = account.token,
                protector = this,
                preConnectedSocket = hop.socket,
            )
            client.connect()
            establishTun(account)
            masqueEngine = MasqueEngine(client, this, scope, store.keepalive).also {
                it.start(tun!!.fileDescriptor)
            }
            hops("up", "up")

            val (colo, loc, warpOn) = probeTrace()
            if (matches(country, loc, warpOn)) {
                connected(
                    VpnController.Transport.CHAIN,
                    "UrbanVPN $country → WARP",
                    colo, loc, country,
                )
                VpnController.update { it.copy(chain = true) }
                hops("up", "up")
                return true
            }
            return false
        } catch (e: Exception) {
            VpnController.update { it.copy(message = "Chain: ${e.message?.take(80)}") }
            return false
        } finally {
            if (masqueEngine == null) {
                // chain failed mid-way — close the hop socket
                runCatching { hop?.socket?.close() }
            }
        }
    }

    private fun matches(country: String?, loc: String?, warpOn: Boolean): Boolean =
        when {
            !warpOn -> false
            country == null -> true
            else -> loc != null && loc.equals(country, true)
        }

    private suspend fun monitorUntilDead(country: String?) {
        while (scope.isActive && running) {
            delay(5_000)
            val dead = when {
                masqueEngine != null -> masqueEngine?.isAlive() != true
                engine != null -> engine?.state is Engine.State.Error || engine?.state is Engine.State.Stopped
                else -> true
            }
            if (dead) return
            val e = engine
            if (e != null) {
                VpnController.update {
                    it.copy(txBytes = e.stats.txBytes.get(), rxBytes = e.stats.rxBytes.get())
                }
            }
            val m = masqueEngine
            if (m != null) {
                VpnController.update {
                    it.copy(txBytes = m.stats.txBytes.get(), rxBytes = m.stats.rxBytes.get())
                }
            }
        }
    }

    private fun AccountStore.Account.keys() = Crypto.keyPairFromPrivate(privateKey)

    // -- tunnels ------------------------------------------------------------

    private fun establishTun(account: AccountStore.Account) {
        val builder = Builder()
            .setSession("DeCast One")
            .setMtu(TUNNEL_MTU) // fixed 1280
            .addAddress(account.addressV4, 32)
            .addRoute("0.0.0.0", 0)
            .addDnsServer(store.dns)
        if (account.addressV6.isNotBlank()) {
            runCatching { builder.addAddress(account.addressV6, 128) }
            runCatching { builder.addRoute("::", 0) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) builder.setMetered(false)
        tun = builder.establish() ?: throw IllegalStateException("VpnService builder failed")
    }

    private fun startWgTunnel(account: AccountStore.Account, endpoint: Endpoints.Candidate) {
        teardownTunnelOnly()
        establishTun(account)
        engine = Engine(
            config = Engine.Config(
                localKeys = account.keys(),
                remoteStatic = android.util.Base64.decode(WarpApi.WARP_SERVER_PUBLIC_KEY, android.util.Base64.DEFAULT),
                endpoint = InetSocketAddress(
                    java.net.InetAddress.getByName(endpoint.ip), endpoint.port
                ),
                keepaliveSeconds = store.keepalive,
                mtu = TUNNEL_MTU,
            ),
            service = this,
            scope = scope,
        ).also { it.start(tun!!.fileDescriptor) }
    }

    private fun startMasqueTunnel(account: AccountStore.Account) {
        teardownTunnelOnly()
        val client = MasqueClient(authToken = account.token, protector = this)
        client.connect()
        establishTun(account)
        masqueEngine = MasqueEngine(client, this, scope, store.keepalive).also {
            it.start(tun!!.fileDescriptor)
        }
    }

    /** Fetch /cdn-cgi/trace *through* the tunnel — the only exit ground truth. */
    private suspend fun probeTrace(): Triple<String?, String?, Boolean> {
        repeat(3) { attempt ->
            try {
                val text = URL("https://www.cloudflare.com/cdn-cgi/trace")
                    .openConnection().apply { connectTimeout = 8_000; readTimeout = 8_000 }
                    .getInputStream().bufferedReader().readText()
                val (colo, loc, warp) = ColoDb.parseTrace(text)
                if (colo != null || loc != null) return Triple(colo, loc, warp)
            } catch (_: Exception) {
            }
            delay(1_000L * (attempt + 1))
        }
        return Triple(null, null, false)
    }

    private fun connected(
        transport: VpnController.Transport,
        endpointLabel: String,
        colo: String?,
        loc: String?,
        country: String?,
    ) {
        val now = System.currentTimeMillis()
        VpnController.update {
            it.copy(
                status = VpnController.Status.CONNECTED,
                endpoint = endpointLabel,
                transport = transport.id,
                colo = colo,
                exitLoc = loc ?: country,
                connectedAt = now,
                message = null,
                phase = null,
            )
        }
        store.targetCountry = country
        startForeground(NOTIF_ID, notification(getString(R.string.notif_connected, VpnController.state.value.countryLabel)))
    }

    private fun fail(message: String) {
        teardownTunnelOnly()
        VpnController.update { it.copy(status = VpnController.Status.ERROR, message = message) }
        startForeground(NOTIF_ID, notification(message))
    }

    private fun teardownTunnelOnly() {
        engine?.stop(); engine = null
        masqueEngine?.stop(); masqueEngine = null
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
