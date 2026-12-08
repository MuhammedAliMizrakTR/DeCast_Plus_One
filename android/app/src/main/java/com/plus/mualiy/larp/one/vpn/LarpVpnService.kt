package com.plus.mualiy.larp.one.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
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
import com.plus.mualiy.larp.one.core.net.WarpTarget
import com.plus.mualiy.larp.one.core.store.AccountStore
import com.plus.mualiy.larp.one.core.urban.UrbanApi
import com.plus.mualiy.larp.one.core.urban.UrbanHop
import com.plus.mualiy.larp.one.core.urban.UrbanInnerTransport
import com.plus.mualiy.larp.one.core.urban.UrbanWgTunnel
import com.plus.mualiy.larp.one.core.warp.WarpApi
import com.plus.mualiy.larp.one.core.wireguard.Engine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The VPN service — a full VpnService with a **layered success strategy**:
 *
 * ```
 * 1. UrbanVPN LinkX (WireGuard)  ──► WARP WireGuard nested in it
 * 2. UrbanVPN HTTPS CONNECT      ──► WARP MASQUE (CONNECT-IP over TLS 443)
 * 3. direct WARP WireGuard       ──► engage.cloudflareclient.com:2408
 * 4. direct WARP MASQUE          ──► engage.cloudflareclient.com:443
 * ```
 *
 * Steps 1–2 only run when a country is selected. Step 1 delivers "WARP over the
 * new UrbanVPN IP"; if the vendor's WireGuard backend is down (503) or UDP is
 * filtered, step 2 keeps the same exit using an HTTPS-shaped tunnel.
 *
 * 2.2 removed endpoint discovery entirely: WARP is one anycast **name**
 * ([WarpTarget.HOST]) and Cloudflare routes the session to the edge nearest to
 * the current egress. Probing prefixes only added delay and handshakes against
 * hosts that could not answer.
 *
 * Every success is proven with Cloudflare's own `/cdn-cgi/trace` (`loc=` and
 * `warp=on`) before the UI says "connected".
 */
class LarpVpnService : VpnService() {

    companion object {
        const val ACTION_CONNECT = "com.plus.mualiy.larp.one.CONNECT"
        const val ACTION_DISCONNECT = "com.plus.mualiy.larp.one.DISCONNECT"
        const val EXTRA_COUNTRY = "country"
        private const val CHANNEL_ID = "larp_vpn"
        private const val NOTIF_ID = 1

        /** Fixed tunnel MTU (1280 = WireGuard-safe, also safe inside UrbanVPN's 1420). */
        const val TUNNEL_MTU = 1280

        private const val HANDSHAKE_WAIT_MS = 6_500L
        private const val MASQUE_WAIT_MS = 9_000L
        private const val BACKOFF_BASE_S = 4
        private const val MAX_DIRECT_ATTEMPTS = 5

        fun start(context: Context, country: String?) {
            val intent = Intent(context, LarpVpnService::class.java).setAction(ACTION_CONNECT)
            if (country != null) intent.putExtra(EXTRA_COUNTRY, country)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        /**
         * Tear down and stop. `stopService` is the only reliable background-safe
         * route: a plain `startService(DISCONNECT)` throws on Android 8+ and a
         * foreground-started disconnect intent must post a notification within
         * 5 s (the old 2.0 code crashed with ForegroundServiceDidNotStartInTime).
         */
        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, LarpVpnService::class.java))
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var store: AccountStore
    private var tun: ParcelFileDescriptor? = null
    private var engine: Engine? = null
    private var masqueEngine: MasqueEngine? = null
    private var urbanTunnel: UrbanWgTunnel? = null
    private var connectJob: Job? = null
    private val running = AtomicBoolean(false)

    private var lastRx = 0L
    private var lastTx = 0L
    private var lastSampleAt = 0L

    override fun onCreate() {
        super.onCreate()
        store = AccountStore(this)
        createChannel()
        // Trace probes create a fresh connection per attempt; pooled sockets
        // opened before the tunnel would leak the real IP.
        System.setProperty("http.keepAlive", "false")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISCONNECT -> return stopEverything()
            ACTION_CONNECT -> {
                val country = intent.getStringExtra(EXTRA_COUNTRY) ?: store.targetCountry
                startSession(country)
                return START_STICKY
            }
            null -> {
                // System restart (START_STICKY): only resume if the user asked
                // for auto-reconnect.
                val country = store.targetCountry
                if (store.autoReconnect && country != null) {
                    startSession(country)
                    return START_STICKY
                }
                stopSelf(startId)
                return START_NOT_STICKY
            }
        }
        return START_STICKY
    }

    private fun startSession(country: String?) {
        running.set(true)
        VpnController.log("Connect requested${country?.let { " · $it" } ?: ""}")
        startForegroundCompat(notification(getString(R.string.notif_connecting)))
        // A second connect while a round is running replaces it cleanly.
        connectJob?.cancel()
        connectJob = scope.launch { connectLoop(country) }
    }

    private fun stopEverything(): Int {
        running.set(false)
        connectJob?.cancel()
        teardownTunnelOnly()
        VpnController.reset(getString(R.string.notif_disconnected))
        VpnController.log("Disconnected", "warn")
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running.set(false)
        teardownTunnelOnly()
        scope.cancel()
        VpnController.reset(null)
        super.onDestroy()
    }

    override fun onRevoke() {
        running.set(false)
        teardownTunnelOnly()
        VpnController.update {
            it.copy(status = VpnController.Status.ERROR, message = "VPN permission revoked")
        }
        VpnController.log("VPN permission revoked by the system", "error")
        stopSelf()
        super.onRevoke()
    }

    // -- connection loop ----------------------------------------------------

    private suspend fun connectLoop(country: String?) {
        var round = 0
        while (scope.isActive && running.get()) {
            round++
            val ok = runCatching { attemptRound(country, round) }
                .onFailure {
                    VpnController.log("Round $round: ${it.message?.take(140)}", "error")
                }
                .getOrDefault(false)

            if (ok) {
                monitorUntilDead()
                if (!running.get()) return
                teardownTunnelOnly()
                if (!store.autoReconnect) {
                    VpnController.update {
                        it.copy(
                            status = VpnController.Status.ERROR,
                            message = "Tunnel lost · auto-reconnect is off",
                        )
                    }
                    return
                }
                VpnController.update {
                    it.copy(
                        status = VpnController.Status.RETRYING,
                        message = "Tunnel lost — reconnecting…",
                        round = round,
                    )
                }
                VpnController.log("Tunnel lost, reconnecting", "warn")
            }

            if (!running.get()) return
            if (!store.autoReconnect) {
                VpnController.update {
                    it.copy(
                        status = VpnController.Status.ERROR,
                        message = it.message ?: "Connection failed · auto-reconnect is off",
                    )
                }
                return
            }

            val wait = (BACKOFF_BASE_S * round).coerceAtMost(45)
            for (s in wait downTo 1) {
                if (!running.get() || !scope.isActive) return
                VpnController.update {
                    it.copy(
                        status = VpnController.Status.RETRYING,
                        message = "Retrying in ${s}s",
                        round = round,
                    )
                }
                delay(1_000)
            }
        }
    }

    /** One full pass through the strategy ladder. */
    private suspend fun attemptRound(country: String?, round: Int): Boolean {
        teardownTunnelOnly()
        VpnController.update {
            it.copy(
                status = VpnController.Status.CONNECTING,
                country = country,
                round = round,
                attempt = 0,
                maxAttempts = 0,
                message = null,
                phase = "Preparing WARP identity…",
                hops = emptyList(),
                txSpeed = 0,
                rxSpeed = 0,
            )
        }

        val account = ensureAccount()
        val mode = store.transportMode
        val wantUrban = country != null && mode in setOf("auto", "urban", "proxy")
        val wantUrbanWg = country != null && mode in setOf("auto", "urban")
        val wantUrbanHttps = country != null && mode in setOf("auto", "urban", "proxy")
        // Do NOT fall back to direct WARP in "auto" mode when a country is selected:
        // direct WARP uses the user's local ISP anycast edge instead of the chosen
        // country. Direct paths only run for "En hızlı WARP" (country == null) or
        // explicit "wireguard" / "masque" modes.
        val wantDirectWg = mode == "wireguard" || (mode == "auto" && country == null)
        val wantDirectMasque = mode == "masque" || (mode == "auto" && country == null)

        if (country != null) {
            if (wantUrbanWg && running.get() && tryUrbanWireGuard(account, country)) return true
            if (wantUrbanHttps && running.get() && tryUrbanHttps(account, country)) return true
        }
        if (wantDirectWg && running.get()) {
            if (tryDirectWireGuard(account, country, round)) return true
        }
        if (wantDirectMasque && running.get()) {
            if (tryDirectMasque(account, country)) return true
        }
        return false
    }

    // -- hop 1a: UrbanVPN WireGuard → WARP --------------------------------

    /**
     * "WireGuard first": register a free UrbanVPN peer, handshake over UDP and
     * nest WARP's WireGuard datagrams inside that tunnel. The WARP exit is
     * therefore seen by Cloudflare as the UrbanVPN IP in [country].
     */
    private suspend fun tryUrbanWireGuard(account: AccountStore.Account, country: String): Boolean {
        var hopRef: UrbanWgTunnel? = null
        try {
            VpnController.update {
                it.copy(
                    status = VpnController.Status.CONNECTING,
                    transport = VpnController.Transport.URBAN_WG.id,
                    phase = "UrbanVPN LinkX kaydı…",
                    hops = listOf(
                        VpnController.HopState("urban", "UrbanVPN $country", "wait"),
                        VpnController.HopState("warp", "WARP", "idle"),
                        VpnController.HopState("internet", "İnternet", "idle"),
                    ),
                )
            }
            // The vendor exposes the protocol via a feature flag; if it says
            // anything other than "wg", don't waste 10 s trying.
            val proto = runCatching { UrbanApi.protocol(country) }.getOrNull()
            if (proto != null && proto.isNotBlank() && proto != "wg") {
                VpnController.log("UrbanVPN $country uses '$proto', skipping LinkX", "warn")
                return false
            }

            val keys = Crypto.generateKeyPair()
            val cfg = UrbanApi.registerPeer(country, keys)
            VpnController.log("Urban peer ${cfg.endpointHost}:${cfg.endpointPort} · ${cfg.address}")

            VpnController.update { it.copy(phase = "UrbanVPN WireGuard el sıkışması…") }
            val tunnel = UrbanWgTunnel(cfg, this, scope)
            hopRef = tunnel
            urbanTunnel = tunnel
            if (!tunnel.connect(HANDSHAKE_WAIT_MS)) {
                VpnController.log(
                    "LinkX handshake failed: ${(tunnel.state as? UrbanWgTunnel.State.Failed)?.reason}",
                    "warn",
                )
                return false
            }
            VpnController.update {
                it.copy(
                    phase = "WARP, UrbanVPN çıkışı üzerinden…",
                    hops = listOf(
                        VpnController.HopState("urban", "UrbanVPN $country", "up"),
                        VpnController.HopState("warp", "WARP", "wait"),
                        VpnController.HopState("internet", "İnternet", "idle"),
                    ),
                )
            }
            VpnController.log("UrbanVPN LinkX up · ${cfg.endpointHost}:${cfg.endpointPort} · ${cfg.address}", "ok")

            // Straight to the public WARP anycast name. The UrbanVPN exit is
            // already in [country], so Cloudflare's nearest edge is the one we
            // want; there is nothing to search or rank.
            // Ipv4Udp frames IPv4/UDP only, so filter out IPv6 DNS answers on
            // dual-stack carriers to avoid silent encapsulation failures.
            val targets = withContext(Dispatchers.IO) { WarpTarget.udpTargets(ipv4Only = true) }
            if (targets.isEmpty()) {
                VpnController.log("${WarpTarget.HOST} çözümlenemedi", "warn")
                return false
            }
            for (target in targets) {
                if (!running.get() || !scope.isActive) return false
                val ip = target.address.hostAddress ?: continue
                if (!startWgTunnel(account, target, UrbanInnerTransport(tunnel, ip, target.port))) continue
                if (verifyExit(country, "WARP engage · $ip")) {
                    connected(
                        VpnController.Transport.URBAN_WG,
                        "UrbanVPN $country → WARP",
                        VpnController.state.value.colo,
                        VpnController.state.value.exitLoc,
                        country,
                    )
                    return true
                }
                stopWarpOnly()
            }
            return false
        } catch (e: Exception) {
            VpnController.log(
                if (UrbanApi.isBackendDown(e)) "UrbanVPN WireGuard backend 503 — HTTPS yoluna geçiliyor"
                else "LinkX: ${e.message?.take(120)}",
                "warn",
            )
            return false
        } finally {
            if (masqueEngine == null && engine == null) {
                runCatching { hopRef?.close() }
                runCatching { tun?.close() }
                tun = null
                if (urbanTunnel === hopRef) urbanTunnel = null
            }
        }
    }

    // -- hop 1b: UrbanVPN HTTPS → WARP MASQUE -----------------------------

    /**
     * DPI fallback: HTTP CONNECT through UrbanVPN (optionally wrapped in TLS
     * to the proxy on 443), carrying Cloudflare MASQUE CONNECT-IP over TLS 443.
     * On the wire this is an ordinary HTTPS session.
     */
    private suspend fun tryUrbanHttps(account: AccountStore.Account, country: String): Boolean {
        var hopRef: UrbanHop.HopConnection? = null
        try {
            VpnController.update {
                it.copy(
                    status = VpnController.Status.CONNECTING,
                    transport = VpnController.Transport.URBAN_HTTPS.id,
                    phase = "UrbanVPN HTTPS tüneli…",
                    hops = listOf(
                        VpnController.HopState("urban", "UrbanVPN $country", "wait"),
                        VpnController.HopState("warp", "WARP", "idle"),
                        VpnController.HopState("internet", "İnternet", "idle"),
                    ),
                )
            }
            val mode = if (store.tlsProxy) UrbanHop.Mode.TLS else UrbanHop.Mode.AUTO
            val hop = UrbanHop.connect(
                country, this, mode = mode,
                onAttempt = { VpnController.log("Urban CONNECT: $it") },
            )
            hopRef = hop
            VpnController.update {
                it.copy(
                    phase = "WARP MASQUE · ${WarpTarget.HOST}:443",
                    hops = listOf(
                        VpnController.HopState("urban", hop.label, "up"),
                        VpnController.HopState("warp", "WARP", "wait"),
                        VpnController.HopState("internet", "İnternet", "idle"),
                    ),
                )
            }

            val client = MasqueClient(
                authToken = account.token,
                protector = this,
                preConnectedSocket = hop.socket,
            )
            client.connect(MASQUE_WAIT_MS.toInt())
            establishTun(account)
            masqueEngine = MasqueEngine(client, this, scope, store.keepalive).also {
                it.start(tun!!.fileDescriptor)
            }
            VpnController.update {
                it.copy(hops = it.hops.map { h -> if (h.id == "warp") h.copy(state = "up") else h })
            }

            if (verifyExit(country, "MASQUE over UrbanVPN")) {
                connected(
                    VpnController.Transport.URBAN_HTTPS,
                    hop.label,
                    VpnController.state.value.colo,
                    VpnController.state.value.exitLoc,
                    country,
                )
                return true
            }
            teardownTunnelOnly()
            return false
        } catch (e: Exception) {
            VpnController.log("Urban HTTPS: ${e.message?.take(120)}", "warn")
            return false
        } finally {
            // If no engine took ownership of the socket, close it here.
            if (masqueEngine == null) runCatching { hopRef?.socket?.close() }
        }
    }

    // -- direct WARP paths -------------------------------------------------

    private suspend fun tryDirectWireGuard(
        account: AccountStore.Account,
        country: String?,
        round: Int,
    ): Boolean {
        teardownTunnelOnly()
        val targets = withContext(Dispatchers.IO) { WarpTarget.udpTargets() }
        VpnController.update {
            it.copy(
                status = VpnController.Status.VERIFYING,
                transport = VpnController.Transport.WIREGUARD.id,
                endpoint = WarpTarget.label(),
                maxAttempts = targets.size,
                round = round,
                phase = "WARP WireGuard · ${WarpTarget.HOST}",
            )
        }
        if (targets.isEmpty()) {
            VpnController.log("${WarpTarget.HOST} çözümlenemedi (DNS?)", "warn")
            return false
        }
        for ((i, target) in targets.withIndex()) {
            if (!running.get() || !scope.isActive) return false
            val ip = target.address.hostAddress ?: continue
            VpnController.update {
                it.copy(attempt = i + 1, phase = "WireGuard · $ip:${target.port}")
            }
            if (!startWgTunnel(account, target, null)) continue
            if (verifyExit(country, "WireGuard $ip:${target.port}")) {
                connected(
                    VpnController.Transport.WIREGUARD,
                    WarpTarget.label(),
                    VpnController.state.value.colo,
                    VpnController.state.value.exitLoc,
                    country,
                )
                return true
            }
            teardownTunnelOnly()
        }
        return false
    }

    private suspend fun tryDirectMasque(account: AccountStore.Account, country: String?): Boolean {
        teardownTunnelOnly()
        VpnController.update {
            it.copy(
                status = VpnController.Status.VERIFYING,
                transport = VpnController.Transport.MASQUE.id,
                endpoint = "${WarpTarget.HOST}:${WarpTarget.MASQUE_PORT}",
                phase = "WARP MASQUE · ${WarpTarget.HOST}:443",
            )
        }
        return try {
            val client = MasqueClient(authToken = account.token, protector = this)
            client.connect(MASQUE_WAIT_MS.toInt())
            establishTun(account)
            masqueEngine = MasqueEngine(client, this, scope, store.keepalive).also {
                it.start(tun!!.fileDescriptor)
            }
            if (verifyExit(country, "Direct MASQUE")) {
                connected(
                    VpnController.Transport.MASQUE,
                    "${WarpTarget.HOST}:${WarpTarget.MASQUE_PORT}",
                    VpnController.state.value.colo,
                    VpnController.state.value.exitLoc,
                    country,
                )
                true
            } else {
                teardownTunnelOnly()
                false
            }
        } catch (e: Exception) {
            VpnController.log("MASQUE: ${e.message?.take(120)}", "warn")
            false
        }
    }

    // -- tunnel plumbing ---------------------------------------------------

    private fun ensureAccount(): AccountStore.Account = store.loadAccount() ?: run {
        VpnController.update { it.copy(phase = "WARP hesabı oluşturuluyor…") }
        val reg = WarpApi.register()
        store.saveAccount(reg)
        store.loadAccount() ?: error("WARP registration failed")
    }

    private fun AccountStore.Account.keys() = Crypto.keyPairFromPrivate(privateKey)

    private fun establishTun(account: AccountStore.Account) {
        val builder = Builder()
            .setSession("DeCast One")
            .setMtu(TUNNEL_MTU)
            .addAddress(account.addressV4, 32)
            .addRoute("0.0.0.0", 0)
        // Guard against malformed user-entered custom DNS crashing TUN creation.
        val dnsAdded = runCatching { builder.addDnsServer(store.dns) }.isSuccess
        if (!dnsAdded || store.dns != "1.1.1.1") {
            runCatching { builder.addDnsServer("1.1.1.1") }
        }
        if (account.addressV6.isNotBlank()) {
            runCatching { builder.addAddress(account.addressV6, 128) }
            runCatching { builder.addRoute("::", 0) }
            runCatching { builder.addDnsServer("2606:4700:4700::1111") }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) builder.setMetered(false)
        tun = builder.establish() ?: error("VpnService.Builder.establish() returned null")
    }

    private fun startWgTunnel(
        account: AccountStore.Account,
        endpoint: InetSocketAddress,
        transport: UrbanInnerTransport?,
    ): Boolean {
        runCatching { establishTun(account) }.onFailure {
            VpnController.log("TUN: ${it.message}", "error")
            return false
        }
        val e = Engine(
            config = Engine.Config(
                localKeys = account.keys(),
                remoteStatic = android.util.Base64.decode(
                    WarpApi.WARP_SERVER_PUBLIC_KEY, android.util.Base64.DEFAULT
                ),
                endpoint = endpoint,
                keepaliveSeconds = store.keepalive,
                mtu = TUNNEL_MTU,
            ),
            service = this,
            scope = scope,
            providedTransport = transport,
        )
        engine = e
        e.start(tun!!.fileDescriptor)
        return true
    }

    /** Waits for the WARP handshake, then proves the exit with /cdn-cgi/trace. */
    private suspend fun verifyExit(country: String?, what: String): Boolean {
        VpnController.update {
            it.copy(status = VpnController.Status.VERIFYING, phase = "El sıkışması · $what")
        }
        // MASQUE is already connected by the time we get here; only the
        // WireGuard engine needs a handshake await.
        val up = engine?.waitConnected(HANDSHAKE_WAIT_MS) ?: true
        if (!up) {
            VpnController.log("$what: handshake timeout", "warn")
            return false
        }
        VpnController.update {
            it.copy(
                status = VpnController.Status.VERIFYING,
                phase = "Çıkış doğrulanıyor…",
                hops = it.hops.map { h ->
                    if (h.id == "warp") h.copy(state = "up") else h
                },
            )
        }
        val trace = probeTrace()
        VpnController.update {
            it.copy(colo = trace.colo, exitLoc = trace.loc, exitIp = trace.ip)
        }
        // The tunnel is the goal; the requested country is a preference. UrbanVPN's
        // free exits sometimes geolocate to a neighbouring country, and rejecting
        // that used to throw away a perfectly working two-hop tunnel and restart
        // the whole ladder. Accept warp=on and report the observed exit.
        val reachable = trace.loc != null || trace.colo != null || trace.ip != null
        // Require warp=on from /cdn-cgi/trace: accepting !reachable previously
        // marked a blackholed tunnel as CONNECTED even when 1.1.1.1 failed.
        val ok = trace.warpOn
        if (trace.warpOn) {
            VpnController.log("$what → loc=${trace.loc} colo=${trace.colo} warp=on", "ok")
        } else if (!reachable) {
            VpnController.log("$what → el sıkışma tamam, trace alınamadı (DNS/443?)", "warn")
        } else {
            VpnController.log(
                "$what → loc=${trace.loc ?: "?"} colo=${trace.colo ?: "?"} warp=${trace.warpOn}",
                "warn",
            )
        }
        if (ok && country != null && !trace.loc.equals(country, true)) {
            VpnController.log("İstenen $country, gözlenen çıkış ${trace.loc ?: "?"}", "warn")
        }
        return ok
    }

    private data class Trace(val colo: String?, val loc: String?, val ip: String?, val warpOn: Boolean)

    /** The only ground truth: Cloudflare's trace, fetched *through* the tunnel. */
    private suspend fun probeTrace(): Trace {
        val urls = listOf(
            "https://www.cloudflare.com/cdn-cgi/trace",
            "https://1.1.1.1/cdn-cgi/trace",
        )
        // One shot per URL: the old 2×7 s retry loop could burn 28 s per ladder
        // step, which is what made "doğrulanıyor" feel stuck. A live tunnel answers
        // immediately; a dead one is not worth waiting for.
        for ((i, url) in urls.withIndex()) {
            try {
                val conn = URL(url).openConnection()
                conn.connectTimeout = if (i == 0) 5_000 else 4_000
                conn.readTimeout = if (i == 0) 5_000 else 4_000
                conn.setRequestProperty("Connection", "close")
                conn.setRequestProperty("Cache-Control", "no-cache")
                val text = conn.getInputStream().bufferedReader().use { it.readText() }
                val (colo, loc, warp) = ColoDb.parseTrace(text)
                val ip = text.lineSequence()
                    .firstOrNull { it.startsWith("ip=") }?.removePrefix("ip=")?.trim()
                if (colo != null || loc != null || ip != null) return Trace(colo, loc, ip, warp)
            } catch (_: Exception) {
            }
        }
        return Trace(null, null, null, false)
    }

    private fun connected(
        transport: VpnController.Transport,
        endpointLabel: String,
        colo: String?,
        loc: String?,
        country: String?,
    ) {
        val now = System.currentTimeMillis()
        val info = VpnController.state.value
        VpnController.update {
            it.copy(
                status = VpnController.Status.CONNECTED,
                endpoint = endpointLabel,
                transport = transport.id,
                colo = colo ?: info.colo,
                exitLoc = loc ?: info.exitLoc ?: country,
                connectedAt = now,
                message = null,
                phase = null,
                txSpeed = 0,
                rxSpeed = 0,
                hops = listOf(
                    VpnController.HopState("urban", it.hops.firstOrNull { h -> h.id == "urban" }?.label
                        ?: "Doğrudan", if (transport == VpnController.Transport.URBAN_WG ||
                        transport == VpnController.Transport.URBAN_HTTPS) "up" else "idle"),
                    VpnController.HopState("warp", transport.label, "up"),
                    VpnController.HopState("internet", "İnternet", "up"),
                ),
            )
        }
        country?.let { store.addRecent(it) }
        store.targetCountry = country
        startForegroundCompat(
            notification(getString(R.string.notif_connected, VpnController.state.value.countryLabel))
        )
        VpnController.log("Connected · ${transport.label} · ${VpnController.state.value.exitLoc}", "ok")
    }

    /** Samples stats and watches for a dead tunnel. */
    private suspend fun monitorUntilDead() {
        lastSampleAt = 0L
        lastRx = 0L
        lastTx = 0L
        while (scope.isActive && running.get()) {
            delay(1_000)
            val alive = when {
                urbanTunnel != null && !urbanTunnel!!.isUp && engine != null -> false
                engine != null -> engine!!.isAlive()
                masqueEngine != null -> masqueEngine!!.isAlive()
                else -> false
            }
            val now = System.currentTimeMillis()
            val tx = engine?.stats?.txBytes?.get() ?: masqueEngine?.stats?.txBytes?.get() ?: 0L
            val rx = engine?.stats?.rxBytes?.get() ?: masqueEngine?.stats?.rxBytes?.get() ?: 0L
            val dt = if (lastSampleAt == 0L) 1L else ((now - lastSampleAt) / 1000).coerceAtLeast(1)
            VpnController.update {
                it.copy(
                    txBytes = tx,
                    rxBytes = rx,
                    txSpeed = if (lastSampleAt == 0L) 0 else ((tx - lastTx) / dt).coerceAtLeast(0),
                    rxSpeed = if (lastSampleAt == 0L) 0 else ((rx - lastRx) / dt).coerceAtLeast(0),
                )
            }
            lastTx = tx
            lastRx = rx
            lastSampleAt = now
            if (!alive) {
                VpnController.log("Tunnel no longer alive", "warn")
                return
            }
        }
    }

    // -- notifications -----------------------------------------------------

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(NotificationManager::class.java)
            mgr.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notif_channel_name),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = getString(R.string.notif_channel_desc)
                    setShowBadge(false)
                }
            )
        }
    }

    private fun notification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val disconnect = PendingIntent.getService(
            this, 1,
            Intent(this, LarpVpnService::class.java).setAction(ACTION_DISCONNECT),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val info = VpnController.state.value
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setSubText(if (info.isConnected) info.transportLabel else null)
            .setContentIntent(open)
            .addAction(0, getString(R.string.action_disconnect), disconnect)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun startForegroundCompat(n: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    // -- teardown ----------------------------------------------------------

    /** Stops the WARP engine / TUN but leaves an UrbanVPN LinkX hop running. */
    @Synchronized
    private fun stopWarpOnly() {
        runCatching { engine?.stop() }
        engine = null
        runCatching { masqueEngine?.stop() }
        masqueEngine = null
        runCatching { tun?.close() }
        tun = null
    }

    @Synchronized
    private fun teardownTunnelOnly() {
        runCatching { engine?.stop() }
        engine = null
        runCatching { masqueEngine?.stop() }
        masqueEngine = null
        runCatching { urbanTunnel?.close() }
        urbanTunnel = null
        runCatching { tun?.close() }
        tun = null
    }
}
