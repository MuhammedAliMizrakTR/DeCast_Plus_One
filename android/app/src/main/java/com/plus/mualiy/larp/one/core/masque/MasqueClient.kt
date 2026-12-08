package com.plus.mualiy.larp.one.core.masque

import android.net.VpnService
import java.io.DataInputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.security.SecureRandom
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket

/**
 * MASQUE CONNECT-IP client (RFC 9484) over HTTP/2 on **TCP 443** — the
 * censorship-resistant fallback transport when WireGuard UDP is interfered
 * with. IP packets travel as DATAGRAM capsules (RFC 9298) inside the CONNECT
 * stream's DATA frames.
 *
 * Auth: WARP registration token (Bearer) + Cloudflare client headers, matching
 * the official client's identity. If the edge rejects the session the caller
 * (dynamic success mode) keeps WireGuard retrying.
 */
class MasqueClient(
    private val host: String = "engage.cloudflareclient.com",
    private val port: Int = 443,
    private val authToken: String,
    private val protector: VpnService?,
    /**
     * 2.0 chain mode: a pre-connected TCP tunnel (e.g. UrbanVPN HTTP CONNECT
     * hop) to host:port. When set, no direct dial happens — TLS is layered on
     * top of this socket instead.
     */
    private val preConnectedSocket: Socket? = null,
) {
    companion object {
        const val CLIENT_VERSION = "a-6.38.9-5641"
        const val USER_AGENT = "1.1.1.1/6.38.9-5641 (Android 16.0.0)"
    }

    private var socket: Socket? = null
    private var h2: H2Connection? = null
    private val connected = java.util.concurrent.atomic.AtomicBoolean(false)

    val alive: Boolean
        get() = connected.get() && (h2?.closed?.get() == false)

    /** Callback for IP packets arriving from the MASQUE tunnel. */
    var onIpPacket: ((ByteArray) -> Unit)? = null

    fun connect(timeoutMs: Int = 15_000) {
        val plain = preConnectedSocket ?: Socket().also { s ->
            protector?.protect(s)
            s.tcpNoDelay = true
            s.connect(InetSocketAddress(host, port), timeoutMs)
            s.soTimeout = 0
        }

        var ssl: SSLSocket? = null
        var conn: H2Connection? = null
        try {
            val ctx = SSLContext.getInstance("TLS").apply { init(null, null, SecureRandom()) }
            ssl = ctx.socketFactory.createSocket(plain, host, port, true) as SSLSocket
            trySetAlpn(ssl)
            ssl.soTimeout = 0
            ssl.startHandshake()
            val alpn = try {
                ssl.javaClass.getMethod("getApplicationProtocol").invoke(ssl) as? String
            } catch (_: Exception) { null }
            if (alpn != null && alpn.isNotEmpty() && alpn != "h2") {
                throw java.io.IOException("MASQUE requires HTTP/2, ALPN negotiated: $alpn")
            }

            val decoder = Capsule.StreamDecoder()
            conn = H2Connection(DataInputStream(ssl.inputStream), ssl.outputStream)
            conn.onStreamClose = { streamId ->
                if (streamId == 1) close()
            }
            conn.onData(1) { payload ->
                for (c in decoder.feed(payload)) {
                    if (c.type == Capsule.TYPE_DATAGRAM && c.payload.isNotEmpty()) {
                        onIpPacket?.invoke(c.payload)
                    }
                }
            }
            conn.start()

            val headers = listOf(
                ":method" to "CONNECT",
                ":protocol" to "connect-ip",
                ":scheme" to "https",
                ":authority" to "$host:$port",
                ":path" to "/",
                "authorization" to "Bearer $authToken",
                "cf-client-version" to CLIENT_VERSION,
                "capsule-protocol" to "?1",           // RFC 9484 CONNECT-IP
                "user-agent" to USER_AGENT,
            )
            conn.sendHeaders(1, headers)
            val resp = conn.awaitHeaders(20_000)
            val status = resp.firstOrNull { it.first == ":status" }?.second ?: "0"
            if (status != "200") {
                throw java.io.IOException("MASQUE CONNECT-IP rejected: :status $status")
            }

            h2 = conn
            socket = ssl
            connected.set(true)
        } catch (e: Exception) {
            runCatching { conn?.close() }
            runCatching { ssl?.close() }
            runCatching { plain.close() }
            throw e
        }
    }

    /** Encapsulate one IP packet into a DATAGRAM capsule on the CONNECT stream. */
    fun sendIp(packet: ByteArray) {
        val conn = h2 ?: throw java.io.IOException("MASQUE not connected")
        conn.sendData(1, Capsule.encodeDatagram(packet))
    }

    fun close() {
        connected.set(false)
        runCatching { h2?.close() }
        runCatching { socket?.close() }
        h2 = null
        socket = null
    }

    private fun trySetAlpn(ssl: SSLSocket) {
        try {
            val params = ssl.sslParameters
            val m = params.javaClass.getMethod("setApplicationProtocols", Array<String>::class.java)
            m.invoke(params, arrayOf("h2"))
            ssl.sslParameters = params
        } catch (_: Exception) {
            // API < 33: no public ALPN; some deployments still accept the h2 preface.
        }
    }
}
