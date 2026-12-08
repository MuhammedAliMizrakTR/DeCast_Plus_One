package com.plus.mualiy.larp.one.core.wireguard

import android.net.VpnService
import com.plus.mualiy.larp.one.core.crypto.Crypto
import com.plus.mualiy.larp.one.core.net.DirectUdpTransport
import com.plus.mualiy.larp.one.core.net.PacketTransport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Userspace WireGuard tunnel engine (initiator role).
 *
 * The datagram plane is pluggable via [PacketTransport]:
 *  - direct protected UDP to a WARP anycast endpoint (default), or
 *  - WARP WireGuard nested inside the UrbanVPN LinkX tunnel, so Cloudflare sees
 *    the UrbanVPN exit IP (the 2.1 two-hop chain).
 *
 * Threads/loops:
 *  - transport pump : WireGuard datagrams in, decapsulated IP packets to TUN
 *  - TUN reader     : IP packets from the OS → transport data → datagram plane
 *  - timers         : handshake retransmit (5s), keepalive (25s), rekey
 */
class Engine(
    private val config: Config,
    private val service: VpnService?,
    private val scope: CoroutineScope,
    /** Optional pre-built datagram plane (chain mode). */
    private val providedTransport: PacketTransport? = null,
) {
    data class Config(
        val localKeys: Crypto.KeyPair,
        val remoteStatic: ByteArray,          // peer public key (WARP or UrbanVPN)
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

    private class ActiveSession(
        val session: Handshake.TransportSession,
        val localIndex: Int,
        val remoteIndex: Int,
        val bornAt: Long,
    )

    @Volatile var state: State = State.Handshaking
        private set
    val stats = Stats()

    private var transport: PacketTransport? = null
    private var tunIn: FileInputStream? = null
    private var tunOut: FileOutputStream? = null

    private val handshakeLock = Any()
    @Volatile private var pending: Handshake.PendingInitiation? = null
    @Volatile private var pendingLocalIndex = 0
    @Volatile private var activeSession: ActiveSession? = null
    @Volatile private var previousSession: ActiveSession? = null
    @Volatile private var lastTxAt = 0L
    @Volatile private var lastInitiationAt = 0L
    @Volatile private var handshakeAttempts = 0

    private var udpJob: Job? = null
    private var tunJob: Job? = null
    private var timerJob: Job? = null
    private val running = AtomicBoolean(false)

    fun start(tunFd: java.io.FileDescriptor) {
        if (!running.compareAndSet(false, true)) return
        tunIn = FileInputStream(tunFd)
        tunOut = FileOutputStream(tunFd)

        val t = providedTransport ?: DirectUdpTransport(config.endpoint, service)
        t.onPacket = { data -> handleUdp(data) }
        t.open()
        transport = t

        udpJob = scope.launch(Dispatchers.IO) { t.pump() }
        tunJob = scope.launch(Dispatchers.IO) { tunLoop() }
        timerJob = scope.launch(Dispatchers.IO) { timerLoop() }

        scope.launch(Dispatchers.IO) { initiateHandshake() }
    }

    fun stop(preserveError: Boolean = false) {
        if (!running.compareAndSet(true, false)) return
        if (!preserveError || state !is State.Error) {
            state = State.Stopped
        }
        udpJob?.cancel(); tunJob?.cancel(); timerJob?.cancel()
        runCatching { transport?.close() }
        runCatching { tunIn?.close() }
        runCatching { tunOut?.close() }
        transport = null
        activeSession = null
        previousSession = null
        pending = null
    }

    fun isAlive(): Boolean = running.get() && state !is State.Stopped && state !is State.Error

    /**
     * Suspend until the handshake completes (State.Connected) or the attempt
     * definitively fails/times out.
     */
    suspend fun waitConnected(timeoutMs: Long = 10_000): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            when (state) {
                is State.Connected -> return true
                is State.Error, is State.Stopped -> return false
                else -> delay(150)
            }
        }
        return false
    }

    // -- handshake ----------------------------------------------------------

    private fun initiateHandshake() {
        val t = transport ?: return
        if (!t.isOpen || !running.get()) return
        runCatching {
            val (init, pendingState) = synchronized(handshakeLock) {
                Handshake.createInitiationWithState(
                    localStatic = config.localKeys,
                    remoteStatic = config.remoteStatic,
                    psk = config.psk,
                ).also { (res, pend) ->
                    pending = pend
                    pendingLocalIndex = res.senderIndex
                    lastInitiationAt = System.currentTimeMillis()
                }
            }
            t.send(init.packet)
        }
    }

    private fun handleUdp(data: ByteArray) {
        if (data.isEmpty()) return
        when (data[0].toInt() and 0xFF) {
            Handshake.MSG_RESPONSE -> handleResponse(data)
            Handshake.MSG_TRANSPORT -> handleTransport(data)
            Handshake.MSG_COOKIE -> {
                // Cookie reply = endpoint rate-limiting; back off and retry.
                scope.launch(Dispatchers.IO) {
                    delay(2_000)
                    if (running.get() && activeSession == null) initiateHandshake()
                }
            }
        }
    }

    private fun handleResponse(data: ByteArray) {
        if (data.size < Handshake.RESPONSE_LEN) return
        val receiverIndex = Handshake.u32(data, 8)
        val pend = synchronized(handshakeLock) {
            val p = pending ?: return
            if (receiverIndex != pendingLocalIndex) return
            p
        }
        val consumed = Handshake.consumeResponse(
            packet = data,
            localStatic = config.localKeys,
            localEphemeral = pend.ephemeral,
            handshakeChainKey = pend.chainKey,
            handshakeHash = pend.hash,
            psk = config.psk,
        ) ?: return

        val newActive = ActiveSession(
            session = consumed.session,
            localIndex = pend.senderIndex,
            remoteIndex = Handshake.u32(data, 4), // peer's sender index
            bornAt = System.currentTimeMillis(),
        )
        synchronized(handshakeLock) {
            // Retain the old keypair briefly for in-flight packets during rekey;
            // keep localIndex isolated from pendingLocalIndex so rekey initiation
            // never drops packets belonging to the active session.
            previousSession = activeSession
            activeSession = newActive
            pending = null
            handshakeAttempts = 0
        }
        lastTxAt = 0L
        stats.handshakes.incrementAndGet()
        state = State.Connected
    }

    private fun handleTransport(data: ByteArray) {
        if (data.size < Handshake.TRANSPORT_HEADER) return
        val rxIndex = Handshake.u32(data, 4)
        val matched = when {
            activeSession?.localIndex == rxIndex -> activeSession
            previousSession?.localIndex == rxIndex -> previousSession
            else -> null
        } ?: return

        var counter = 0L
        for (i in 0 until 8) counter = counter or ((data[8 + i].toLong() and 0xFF) shl (8 * i))
        val plaintext = matched.session.open(
            counter,
            data.copyOfRange(Handshake.TRANSPORT_HEADER, data.size),
        ) ?: return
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
                val active = activeSession ?: continue
                val (counter, ct) = active.session.seal(buf.copyOf(len))
                val out = ByteArray(Handshake.TRANSPORT_HEADER + ct.size)
                out[0] = Handshake.MSG_TRANSPORT.toByte()
                Handshake.putU32(out, 4, active.remoteIndex)
                for (i in 0 until 8) out[8 + i] = ((counter ushr (8 * i)) and 0xFF).toByte()
                System.arraycopy(ct, 0, out, Handshake.TRANSPORT_HEADER, ct.size)
                transport?.send(out)
                stats.txBytes.addAndGet(len.toLong())
                lastTxAt = System.currentTimeMillis()
            } catch (_: Exception) {
                if (!running.get()) break
                runCatching { Thread.sleep(50) }
            }
        }
    }

    // -- timers -------------------------------------------------------------

    private suspend fun timerLoop() {
        while (running.get() && scope.isActive) {
            delay(1_000)
            val now = System.currentTimeMillis()
            val active = activeSession

            if (active == null) {
                if (now - lastInitiationAt >= REKEY_TIMEOUT_MS) {
                    if (handshakeAttempts < MAX_HANDSHAKE_ATTEMPTS) {
                        handshakeAttempts++
                        initiateHandshake() // fresh ephemeral, like wireguard-go
                    } else {
                        state = State.Error("handshake timeout")
                        stop(preserveError = true)
                        return
                    }
                }
                continue
            }

            val age = now - active.bornAt
            if (age > REJECT_AFTER_MS || active.session.sendCounter > REKEY_AFTER_MESSAGES) {
                state = State.Handshaking
                activeSession = null
                previousSession = null
                handshakeAttempts = 0
                initiateHandshake()
                continue
            }
            if (age > REKEY_AFTER_MS && now - lastInitiationAt >= REKEY_TIMEOUT_MS) {
                // Negotiate a fresh session while activeSession keeps forwarding.
                initiateHandshake()
            }

            if (config.keepaliveSeconds > 0 && now - lastTxAt >= config.keepaliveSeconds * 1000L) {
                val (counter, ct) = active.session.seal(ByteArray(0))
                val out = ByteArray(Handshake.TRANSPORT_HEADER + ct.size)
                out[0] = Handshake.MSG_TRANSPORT.toByte()
                Handshake.putU32(out, 4, active.remoteIndex)
                for (i in 0 until 8) out[8 + i] = ((counter ushr (8 * i)) and 0xFF).toByte()
                System.arraycopy(ct, 0, out, Handshake.TRANSPORT_HEADER, ct.size)
                transport?.send(out)
                lastTxAt = now
            }
        }
    }
}
