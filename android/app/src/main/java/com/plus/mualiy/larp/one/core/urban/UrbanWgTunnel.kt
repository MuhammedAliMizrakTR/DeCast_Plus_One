package com.plus.mualiy.larp.one.core.urban

import android.net.VpnService
import android.util.Base64
import com.plus.mualiy.larp.one.core.crypto.Crypto
import com.plus.mualiy.larp.one.core.net.PacketTransport
import com.plus.mualiy.larp.one.core.wireguard.Handshake
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Hop 1 of the 2.1 chain: a **userspace WireGuard (UrbanVPN LinkX)** tunnel to
 * an UrbanVPN edge in the requested country.
 *
 * UrbanVPN's Android client registers a WireGuard peer and runs a stock
 * WireGuard engine; the peer exchange is reverse engineered in [UrbanApi]. This
 * class performs the Noise_IKpsk2 handshake (same code as the WARP engine) and
 * exposes a tiny "send one inner UDP datagram" surface:
 *
 *   WARP WireGuard datagram → IPv4/UDP (assigned Urban IP → WARP endpoint)
 *       → ChaCha20-Poly1305 (Urban session) → UDP → UrbanVPN edge
 *
 * The return path is decrypted, the inner IPv4/UDP is parsed and handed back
 * to the WARP engine. That is how WARP egresses from UrbanVPN's IP without
 * needing a TCP stack: both layers are UDP.
 *
 * If the vendor's WireGuard backend is unavailable (503) or the handshake is
 * blocked by DPI, the caller falls back to the HTTPS CONNECT path in
 * [UrbanHop] + Cloudflare MASQUE (see `LarpVpnService`).
 */
class UrbanWgTunnel(
    private val config: UrbanApi.WireGuardConfig,
    private val protector: VpnService?,
    private val scope: CoroutineScope,
    private val localPort: Int = LOCAL_PORT,
) {
    companion object {
        const val LOCAL_PORT = 51820
        private const val HANDSHAKE_RETRY_MS = 5_000L
        private const val MAX_HANDSHAKES = 4
        private const val KEEPALIVE_MS = 20_000L
        private const val REKEY_AFTER_MS = 120_000L
        private const val REJECT_AFTER_MS = 180_000L
        private const val REKEY_AFTER_MESSAGES = (1L shl 31)
    }

    sealed class State {
        data object Handshaking : State()
        data object Up : State()
        data class Failed(val reason: String) : State()
        data object Closed : State()
    }

    private class ActiveSession(
        val session: Handshake.TransportSession,
        val localIndex: Int,
        val remoteIndex: Int,
        val bornAt: Long,
    )

    @Volatile var state: State = State.Handshaking
        private set

    val isUp: Boolean get() = state is State.Up

    /** Called with (srcIp, srcPort, payload) for every decrypted inner UDP packet. */
    var onInnerUdp: ((String, Int, ByteArray) -> Unit)? = null

    private val running = AtomicBoolean(false)
    private val handshakeLock = Any()
    private var socket: DatagramSocket? = null
    private var pumpJob: Job? = null
    private var timerJob: Job? = null

    @Volatile private var pending: Handshake.PendingInitiation? = null
    @Volatile private var pendingLocalIndex = 0
    @Volatile private var activeSession: ActiveSession? = null
    @Volatile private var previousSession: ActiveSession? = null
    @Volatile private var handshakes = 0
    @Volatile private var lastInitiation = 0L
    @Volatile private var lastTx = 0L

    private val srcIp: String = config.address.substringBefore('/').trim()
    private val psk: ByteArray = decodeKey(config.presharedKey) ?: Handshake.ZERO_PSK
    private val peerKey: ByteArray = decodeKey(config.peerPublicKey)
        ?: throw IllegalArgumentException("UrbanVPN peer public key is not valid base64")
    private val localKeys = Crypto.keyPairFromPrivate(config.privateKey)

    /** Opens the UDP socket and runs the handshake. */
    suspend fun connect(timeoutMs: Long = 10_000L): Boolean {
        if (!running.compareAndSet(false, true)) return isUp
        val s = DatagramSocket()
        protector?.protect(s)
        s.connect(InetSocketAddress(config.endpointHost, config.endpointPort))
        s.soTimeout = 1_000
        socket = s

        pumpJob = scope.launch(Dispatchers.IO) { pumpLoop() }
        initiate()
        timerJob = scope.launch(Dispatchers.IO) { timerLoop() }

        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            when (state) {
                is State.Up -> return true
                is State.Failed, is State.Closed -> return false
                else -> delay(100)
            }
        }
        fail("UrbanVPN handshake timed out")
        return false
    }

    private fun initiate() {
        if (!running.get()) return
        runCatching {
            val initPacket = synchronized(handshakeLock) {
                val (init, pendingState) = Handshake.createInitiationWithState(
                    localStatic = localKeys,
                    remoteStatic = peerKey,
                    psk = psk,
                )
                pending = pendingState
                pendingLocalIndex = init.senderIndex
                lastInitiation = System.currentTimeMillis()
                init.packet
            }
            send(initPacket)
        }.onFailure { fail("UrbanVPN handshake: ${it.message}") }
    }

    private fun pumpLoop() {
        val buf = ByteArray(4096)
        val s = socket ?: return
        while (running.get() && scope.isActive) {
            try {
                val pkt = DatagramPacket(buf, buf.size)
                s.receive(pkt)
                handle(buf.copyOf(pkt.length))
            } catch (_: java.net.SocketTimeoutException) {
            } catch (_: Exception) {
                if (!running.get()) break
                runCatching { Thread.sleep(50) }
            }
        }
    }

    private fun handle(data: ByteArray) {
        if (data.isEmpty()) return
        when (data[0].toInt() and 0xFF) {
            Handshake.MSG_RESPONSE -> consumeResponse(data)
            Handshake.MSG_TRANSPORT -> consumeTransport(data)
            Handshake.MSG_COOKIE -> {
                // Rate limited: the next timer tick retries with a fresh key.
            }
        }
    }

    private fun consumeResponse(data: ByteArray) {
        if (data.size < Handshake.RESPONSE_LEN) return
        val receiverIndex = Handshake.u32(data, 8)
        val pend = synchronized(handshakeLock) {
            val p = pending ?: return
            if (receiverIndex != pendingLocalIndex) return
            p
        }
        val consumed = Handshake.consumeResponse(
            packet = data,
            localStatic = localKeys,
            localEphemeral = pend.ephemeral,
            handshakeChainKey = pend.chainKey,
            handshakeHash = pend.hash,
            psk = psk,
        ) ?: return

        val next = ActiveSession(
            session = consumed.session,
            localIndex = pend.senderIndex,
            remoteIndex = Handshake.u32(data, 4),
            bornAt = System.currentTimeMillis(),
        )
        synchronized(handshakeLock) {
            previousSession = activeSession
            activeSession = next
            pending = null
            handshakes = 0
        }
        lastTx = 0L
        state = State.Up
    }

    private fun consumeTransport(data: ByteArray) {
        if (data.size < Handshake.TRANSPORT_HEADER) return
        val rxIndex = Handshake.u32(data, 4)
        val matched = when {
            activeSession?.localIndex == rxIndex -> activeSession
            previousSession?.localIndex == rxIndex -> previousSession
            else -> null
        } ?: return

        var counter = 0L
        for (i in 0 until 8) counter = counter or ((data[8 + i].toLong() and 0xFF) shl (8 * i))
        val plain = matched.session.open(
            counter,
            data.copyOfRange(Handshake.TRANSPORT_HEADER, data.size),
        ) ?: return
        if (plain.isEmpty()) return // keepalive
        val udp = Ipv4Udp.parse(plain) ?: return
        if (udp.dstPort != localPort) return
        onInnerUdp?.invoke(udp.srcIp, udp.srcPort, udp.payload)
    }

    /** Encapsulates one WARP datagram and ships it through the Urban tunnel. */
    fun sendInnerUdp(dstIp: String, dstPort: Int, payload: ByteArray) {
        val active = activeSession ?: return
        if (!running.get()) return
        runCatching {
            val inner = Ipv4Udp.build(srcIp, dstIp, localPort, dstPort, payload)
            val (counter, ct) = active.session.seal(inner)
            val out = ByteArray(Handshake.TRANSPORT_HEADER + ct.size)
            out[0] = Handshake.MSG_TRANSPORT.toByte()
            Handshake.putU32(out, 4, active.remoteIndex)
            for (i in 0 until 8) out[8 + i] = ((counter ushr (8 * i)) and 0xFF).toByte()
            System.arraycopy(ct, 0, out, Handshake.TRANSPORT_HEADER, ct.size)
            send(out)
            lastTx = System.currentTimeMillis()
        }
    }

    private fun send(packet: ByteArray) {
        try {
            socket?.send(DatagramPacket(packet, packet.size))
        } catch (_: Exception) {
        }
    }

    private suspend fun timerLoop() {
        while (running.get() && scope.isActive) {
            delay(1_000)
            val now = System.currentTimeMillis()
            val active = activeSession
            if (active == null) {
                if (now - lastInitiation >= HANDSHAKE_RETRY_MS) {
                    if (handshakes >= MAX_HANDSHAKES) {
                        fail("UrbanVPN did not answer the handshake (DPI/UDP blocked?)")
                        return
                    }
                    handshakes++
                    initiate()
                }
                continue
            }

            // WireGuard peers expire transport keys after 180s (REJECT_AFTER_MS).
            // Rekey proactively at 120s so long-running LinkX sessions do not die.
            val age = now - active.bornAt
            if (age > REJECT_AFTER_MS || active.session.sendCounter > REKEY_AFTER_MESSAGES) {
                fail("UrbanVPN LinkX session expired before rekey completed")
                return
            }
            if (age > REKEY_AFTER_MS && now - lastInitiation >= HANDSHAKE_RETRY_MS) {
                handshakes++
                initiate()
            }
            if (now - lastTx >= KEEPALIVE_MS) {
                sendKeepalive(active)
            }
        }
    }

    private fun sendKeepalive(active: ActiveSession) {
        runCatching {
            val (counter, ct) = active.session.seal(ByteArray(0))
            val out = ByteArray(Handshake.TRANSPORT_HEADER + ct.size)
            out[0] = Handshake.MSG_TRANSPORT.toByte()
            Handshake.putU32(out, 4, active.remoteIndex)
            for (i in 0 until 8) out[8 + i] = ((counter ushr (8 * i)) and 0xFF).toByte()
            System.arraycopy(ct, 0, out, Handshake.TRANSPORT_HEADER, ct.size)
            send(out)
            lastTx = System.currentTimeMillis()
        }
    }

    private fun fail(reason: String) {
        if (state is State.Closed) return
        state = State.Failed(reason)
        running.set(false)
        runCatching { socket?.close() }
        socket = null
    }

    fun close() {
        if (!running.compareAndSet(true, false)) {
            state = State.Closed
            return
        }
        state = State.Closed
        pumpJob?.cancel()
        timerJob?.cancel()
        runCatching { socket?.close() }
        socket = null
        activeSession = null
        previousSession = null
        pending = null
    }

    private fun decodeKey(b64: String): ByteArray? {
        if (b64.isBlank()) return null
        return runCatching {
            val raw = Base64.decode(b64, Base64.DEFAULT)
            if (raw.size == 32) raw else null
        }.getOrNull()
    }
}

/**
 * [PacketTransport] adapter that wraps WARP WireGuard packets inside the Urban
 * WireGuard tunnel. One instance is bound to a single WARP endpoint, which is
 * exactly what the engine needs.
 */
class UrbanInnerTransport(
    private val tunnel: UrbanWgTunnel,
    private val dstIp: String,
    private val dstPort: Int,
) : PacketTransport {

    private val open = AtomicBoolean(false)
    override var onPacket: ((ByteArray) -> Unit)? = null

    override val isOpen: Boolean get() = open.get() && tunnel.isUp

    override fun open() {
        if (!open.compareAndSet(false, true)) return
        tunnel.onInnerUdp = { _, srcPort, payload ->
            // WireGuard replies are self-identifying (type 1..4). Anycast
            // edges may answer from a different address *and* port than the
            // one we dialled, so filtering by source tuple silently dropped
            // valid handshake responses. The Urban peer carries only our WARP
            // traffic, so anything WireGuard-shaped is ours.
            val looksWireGuard = payload.isNotEmpty() && (payload[0].toInt() and 0xFF) in 1..4
            if (looksWireGuard || srcPort == dstPort) onPacket?.invoke(payload)
        }
    }

    override fun pump() {
        // Delivery is push-based from the Urban tunnel's reader; no receive
        // loop is needed, so this returns immediately.
    }

    override fun send(packet: ByteArray) {
        if (open.get()) tunnel.sendInnerUdp(dstIp, dstPort, packet)
    }

    override fun close() {
        if (open.compareAndSet(true, false)) tunnel.onInnerUdp = null
    }
}
