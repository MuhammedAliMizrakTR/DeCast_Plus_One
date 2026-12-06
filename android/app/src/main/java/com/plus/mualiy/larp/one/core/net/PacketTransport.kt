package com.plus.mualiy.larp.one.core.net

import android.net.VpnService
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Datagram pipe used by the WireGuard engine.
 *
 * Two implementations exist:
 *  - [DirectUdpTransport] — a protected UDP socket straight to a WARP anycast
 *    endpoint (the classic path).
 *  - `UrbanInnerTransport` — the same WireGuard datagrams sent as inner
 *    IPv4/UDP packets through the UrbanVPN LinkX tunnel, so WARP sees the
 *    UrbanVPN exit IP.
 *
 * Keeping this behind an interface lets [com.plus.mualiy.larp.one.core.wireguard.Engine]
 * stay transport-agnostic: it always speaks "one WireGuard datagram in, one
 * WireGuard datagram out".
 */
interface PacketTransport {
    var onPacket: ((ByteArray) -> Unit)?

    /** Allocate the socket / bind callbacks. Must be called before [pump]. */
    fun open()

    /** Blocking receive loop; returns when [close] is called. */
    fun pump()

    fun send(packet: ByteArray)

    fun close()

    val isOpen: Boolean
}

/** Direct (protected) UDP socket to a WARP endpoint. */
class DirectUdpTransport(
    private val endpoint: InetSocketAddress,
    private val protector: VpnService?,
) : PacketTransport {

    private val open = AtomicBoolean(false)
    private var socket: DatagramSocket? = null

    override var onPacket: ((ByteArray) -> Unit)? = null

    override val isOpen: Boolean get() = open.get()

    override fun open() {
        if (!open.compareAndSet(false, true)) return
        val s = DatagramSocket()
        protector?.protect(s)
        s.connect(endpoint)
        s.soTimeout = 1_000
        socket = s
    }

    override fun pump() {
        val s = socket ?: return
        val buf = ByteArray(4096)
        while (open.get()) {
            try {
                val pkt = DatagramPacket(buf, buf.size)
                s.receive(pkt)
                onPacket?.invoke(buf.copyOf(pkt.length))
            } catch (_: java.net.SocketTimeoutException) {
                // idle — loop and re-check the flag
            } catch (_: Exception) {
                if (open.get()) {
                    // A transient error must not spin the CPU.
                    runCatching { Thread.sleep(100) }
                } else {
                    break
                }
            }
        }
    }

    override fun send(packet: ByteArray) {
        if (!open.get()) return
        try {
            socket?.send(DatagramPacket(packet, packet.size))
        } catch (_: Exception) {
        }
    }

    override fun close() {
        if (!open.compareAndSet(true, false)) return
        runCatching { socket?.close() }
        socket = null
    }
}
