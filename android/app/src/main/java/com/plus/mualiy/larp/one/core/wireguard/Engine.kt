package com.plus.mualiy.larp.one.core.wireguard

import android.net.VpnService
import com.plus.mualiy.larp.one.core.crypto.Crypto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Userspace WireGuard tunnel engine (initiator role) for the WARP data plane.
 *
 * Threads/loops:
 *  - UDP reader loop  : dispatch handshake responses / transport data
 *  - TUN reader loop  : IP packets from the OS → transport data → UDP
 *  - timers coroutine : handshake retransmit (5s), keepalive (25s), rekey
 *
 * The UDP socket is protected (bypasses the VpnService tunnel) — the classic
 * WireGuard routing dance.
 */
class Engine(
    private val config: Config,
    private val service: VpnService?,
    private val scope: CoroutineScope,
) {
    data class Config(
        val localKeys: Crypto.KeyPair,
        val remoteStatic: ByteArray,          // WARP server public key
        val endpoint: InetSocketAddress,
        val keepaliveSeconds: Int = 25,
        val mtu: Int = 1280,
        val psk: ByteArray = Handshake.ZERO_PSK,
    )

    sealed class State {
        data object Handshaking : State()
        data object Connected : State()
        data object Stopped : State()
        data class Error(val message: String) : State()
    }

    data class Stats(
        val txBytes: AtomicLong = AtomicLong(),
        val rxBytes: AtomicLong = AtomicLong(),
        val handshakes: AtomicLong = AtomicLong(),
    )

    companion object {
        const val REKEY_TIMEOUT_MS = 5_000L
        const val REKEY_AFTER_MS = 120_000L
        const val REJECT_AFTER_MS = 180_000L
        const val REKEY_AFTER_MESSAGES = (1L shl 31) // IETF-nonce safe margin
        const val MAX_HANDSHAKE_ATTEMPTS = 8

        /** Tunnel MTU is fixed at 1280 — the WireGuard-safe MTU (WG adds 60B overhead). */
        const val TUNNEL_MTU = 1280
    }

    @Volatile var state: State = State.Handshaking
        private set
    val stats = Stats()

    private var socket: DatagramSocket? = null
    private var tunIn: FileInputStream? = null
    private var tunOut: FileOutputStream? = null

    private var pending: Handshake.PendingInitiation? = null
    private var session: Handshake.TransportSession? = null
    private var sessionBornAt = 0L
    private var lastTxAt = 0L
    private var lastInitiationAt = 0L
    private var handshakeAttempts = 0
    private var localIndex = 0   // our handshake sender index
    private var remoteIndex = 0  // peer's handshake sender index

    private var udpJob: Job? = null
    private var tunJob: Job? = null
    private var timerJob: Job? = null
    private val running = AtomicBoolean(false)

    fun start(tunFd: java.io.FileDescriptor) {
        if (!running.compareAndSet(false, true)) return
        tunIn = FileInputStream(tunFd)
        tunOut = FileOutputStream(tunFd)

        val s = DatagramSocket()
        service?.protect(s)
        s.connect(config.endpoint)
        s.soTimeout = 0
        socket = s

        udpJob = scope.launch(Dispatchers.IO) { udpLoop() }
        tunJob = scope.launch(Dispatchers.IO) { tunLoop() }
        timerJob = scope.launch(Dispatchers.IO) { timerLoop() }

        scope.launch(Dispatchers.IO) { initiateHandshake() }
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        state = State.Stopped
        udpJob?.cancel(); tunJob?.cancel(); timerJob?.cancel()
        runCatching { socket?.close() }
        runCatching { tunIn?.close() }
        runCatching { tunOut?.close() }
        socket = null
    }

    /**
     * Suspend until the handshake completes (State.Connected) or the attempt
     * definitively fails/times out. Dynamic success mode uses this instead of
     * fire-and-forget probing.
     */
    suspend fun waitConnected(timeoutMs: Long = 10_000): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            when (state) {
                is State.Connected -> return true
                is State.Error, is State.Stopped -> return false
                else -> kotlinx.coroutines.delay(150)
            }
        }
        return false
    }

    // -- handshake ----------------------------------------------------------

    private fun initiateHandshake() {
        val (init, pendingState) = Handshake.createInitiationWithState(
            localStatic = config.localKeys,
            remoteStatic = config.remoteStatic,
            psk = config.psk,
        )
        pending = pendingState
        localIndex = init.senderIndex
        lastInitiationAt = System.currentTimeMillis()
        send(init.packet)
    }

    private fun send(packet: ByteArray) {
        try {
            socket?.send(DatagramPacket(packet, packet.size))
        } catch (_: Exception) {
            // socket closed during shutdown
        }
    }

    private fun udpLoop() {
        val buf = ByteArray(2048)
        while (running.get() && scope.isActive) {
            try {
                val pkt = DatagramPacket(buf, buf.size)
                socket?.receive(pkt) ?: break
                handleUdp(buf.copyOf(pkt.length))
            } catch (_: Exception) {
                if (!running.get()) break
            }
        }
    }

    private fun handleUdp(data: ByteArray) {
        if (data.isEmpty()) return
        when (data[0].toInt()) {
            Handshake.MSG_RESPONSE -> handleResponse(data)
            Handshake.MSG_TRANSPORT -> handleTransport(data)
            Handshake.MSG_COOKIE -> {
                // Cookie reply = endpoint rate-limiting; back off briefly and retry.
                scope.launch(Dispatchers.IO) {
                    delay(2_000)
                    if (running.get() && session == null) initiateHandshake()
                }
            }
        }
    }

    private fun handleResponse(data: ByteArray) {
        val pend = pending ?: return
        val consumed = Handshake.consumeResponse(
            packet = data,
            localStatic = config.localKeys,
            localEphemeral = pend.ephemeral,
            handshakeChainKey = pend.chainKey,
            handshakeHash = pend.hash,
            psk = config.psk,
        ) ?: return
        remoteIndex = Handshake.u32(data, 4) // peer's sender index
        session = consumed.session
        sessionBornAt = System.currentTimeMillis()
        lastTxAt = 0L
        stats.handshakes.incrementAndGet()
        state = State.Connected
        pending = null
    }

    private fun handleTransport(data: ByteArray) {
        if (data.size < Handshake.TRANSPORT_HEADER) return
        val sess = session ?: return
        if (Handshake.u32(data, 4) != localIndex) return
        var counter = 0L
        for (i in 0 until 8) counter = counter or ((data[8 + i].toLong() and 0xFF) shl (8 * i))
        val plaintext = sess.open(counter, data.copyOfRange(Handshake.TRANSPORT_HEADER, data.size)) ?: return
        stats.rxBytes.addAndGet(data.size.toLong())
        if (plaintext.isEmpty()) return // keepalive
        try {
            tunOut?.write(plaintext)
            tunOut?.flush()
        } catch (_: Exception) {
        }
    }

    // -- tun ----------------------------------------------------------------

    private fun tunLoop() {
        val buf = ByteArray(config.mtu + 64)
        while (running.get() && scope.isActive) {
            try {
                val len = tunIn?.read(buf) ?: break
                if (len <= 0) continue
                val sess = session ?: continue
                val (counter, ct) = sess.seal(buf.copyOf(len))
                val out = ByteArray(Handshake.TRANSPORT_HEADER + ct.size)
                out[0] = Handshake.MSG_TRANSPORT.toByte()
                Handshake.putU32(out, 4, remoteIndex)
                for (i in 0 until 8) out[8 + i] = ((counter ushr (8 * i)) and 0xFF).toByte()
                System.arraycopy(ct, 0, out, Handshake.TRANSPORT_HEADER, ct.size)
                send(out)
                stats.txBytes.addAndGet(len.toLong())
                lastTxAt = System.currentTimeMillis()
            } catch (_: Exception) {
                if (!running.get()) break
            }
        }
    }

    // -- timers -------------------------------------------------------------

    private suspend fun timerLoop() {
        while (running.get() && scope.isActive) {
            delay(1_000)
            val now = System.currentTimeMillis()
            val sess = session

            if (sess == null) {
                // retransmit initiation every REKEY_TIMEOUT_MS
                if (now - lastInitiationAt >= REKEY_TIMEOUT_MS) {
                    if (handshakeAttempts < MAX_HANDSHAKE_ATTEMPTS) {
                        handshakeAttempts++
                        initiateHandshake() // fresh ephemeral, like wireguard-go
                    } else {
                        state = State.Error("handshake timeout")
                        stop()
                    }
                }
                continue
            }

            // rekey / reject
            val age = now - sessionBornAt
            if (age > REJECT_AFTER_MS || sess.sendCounter > REKEY_AFTER_MESSAGES) {
                state = State.Handshaking
                session = null
                handshakeAttempts = 0
                initiateHandshake()
                continue
            }
            if (age > REKEY_AFTER_MS && now - lastInitiationAt >= REKEY_TIMEOUT_MS) {
                initiateHandshake() // negotiate a fresh session while the old one still works
            }

            // persistent keepalive
            if (config.keepaliveSeconds > 0 && now - lastTxAt >= config.keepaliveSeconds * 1000L) {
                val (counter, ct) = sess.seal(ByteArray(0))
                val out = ByteArray(Handshake.TRANSPORT_HEADER + ct.size)
                out[0] = Handshake.MSG_TRANSPORT.toByte()
                Handshake.putU32(out, 4, remoteIndex)
                for (i in 0 until 8) out[8 + i] = ((counter ushr (8 * i)) and 0xFF).toByte()
                System.arraycopy(ct, 0, out, Handshake.TRANSPORT_HEADER, ct.size)
                send(out)
                lastTxAt = now
            }
        }
    }
}
