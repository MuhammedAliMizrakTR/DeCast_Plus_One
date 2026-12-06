package com.plus.mualiy.larp.one.core.masque

import android.net.VpnService
import com.plus.mualiy.larp.one.core.wireguard.Engine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * TUN ⇄ MASQUE bridge with the same shape as the WireGuard [Engine]: reads IP
 * packets from the TUN fd and ships them as CONNECT-IP DATAGRAM capsules over
 * TCP 443; writes decapsulated packets back to the TUN. MTU is fixed at 1280
 * (the tunnel's safe MTU for both transports).
 */
class MasqueEngine(
    private val client: MasqueClient,
    private val service: VpnService?,
    private val scope: CoroutineScope,
    private val keepaliveSeconds: Int = 25,
) {
    companion object {
        const val TUNNEL_MTU = 1280
    }

    class Stats {
        val txBytes = AtomicLong()
        val rxBytes = AtomicLong()
        val packets = AtomicLong()
    }

    val stats = Stats()
    private val running = AtomicBoolean(false)
    private var tunIn: FileInputStream? = null
    private var tunOut: FileOutputStream? = null
    private var tunJob: Job? = null
    private var keepaliveJob: Job? = null

    fun start(tunFd: java.io.FileDescriptor) {
        if (!running.compareAndSet(false, true)) return
        tunIn = FileInputStream(tunFd)
        tunOut = FileOutputStream(tunFd)

        client.onIpPacket = { pkt ->
            try {
                tunOut?.write(pkt)
                tunOut?.flush()
                stats.rxBytes.addAndGet(pkt.size.toLong())
                stats.packets.incrementAndGet()
            } catch (_: Exception) {
            }
        }

        tunJob = scope.launch(Dispatchers.IO) {
            val buf = ByteArray(TUNNEL_MTU + 64)
            while (running.get() && scope.isActive) {
                try {
                    val len = tunIn?.read(buf) ?: break
                    if (len <= 0) continue
                    client.sendIp(buf.copyOf(len))
                    stats.txBytes.addAndGet(len.toLong())
                    stats.packets.incrementAndGet()
                } catch (_: Exception) {
                    if (!running.get()) break
                    delay(200)
                }
            }
        }

        // L4 keepalive: empty DATAGRAM capsule keeps NAT/middleboxes warm.
        // 0 = disabled (otherwise this would spin on delay(0)).
        if (keepaliveSeconds > 0) keepaliveJob = scope.launch(Dispatchers.IO) {
            while (running.get() && scope.isActive) {
                delay(keepaliveSeconds * 1000L)
                try {
                    client.sendIp(ByteArray(0))
                } catch (_: Exception) {
                    if (!running.get()) break
                }
            }
        }
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        tunJob?.cancel()
        keepaliveJob?.cancel()
        runCatching { tunIn?.close() }
        runCatching { tunOut?.close() }
        tunIn = null
        tunOut = null
        client.close()
    }

    /** Liveness for the dynamic success monitor. */
    fun isAlive(): Boolean = client.alive && running.get()
}
