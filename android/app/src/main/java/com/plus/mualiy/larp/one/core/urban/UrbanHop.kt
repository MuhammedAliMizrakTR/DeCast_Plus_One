package com.plus.mualiy.larp.one.core.urban

import android.net.VpnService
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket

/**
 * Hop 1 of the **DPI-resistant** path: an HTTP CONNECT tunnel through an
 * UrbanVPN proxy in the requested country.
 *
 * This is the second half of the "WireGuard failed → HTTPS" rule:
 *
 *  - If UrbanVPN's WireGuard (UDP) handshake is blocked or their peer backend
 *    returns 503, we fall back to this proxy.
 *  - The CONNECT tunnel then carries Cloudflare MASQUE (CONNECT-IP over HTTP/2
 *    on TCP 443/TLS), so on the wire the whole chain looks like an ordinary
 *    HTTPS session. That is what gets past DPI in restrictive networks.
 *
 * Two dial modes are attempted, in order:
 *  1. plain CONNECT to the vendor's published proxy port (usually 8080)
 *  2. CONNECT over **TLS** to the same proxy host on 443 (and 8443), for
 *     networks that only allow TLS traffic.
 */
object UrbanHop {

    const val TARGET_HOST = "engage.cloudflareclient.com"
    const val TARGET_PORT = 443

    enum class Mode { AUTO, PLAIN, TLS }

    data class HopConnection(
        val socket: Socket,
        val server: UrbanApi.Server,
        val proxyUser: String,
        val tls: Boolean,
        val proxyPort: Int,
    ) {
        val label: String get() = "UrbanVPN ${server.countryIso2}${if (tls) " · HTTPS" else ""}"
    }

    /** Minimal base64 without java.util.Base64 (API 26+) — header use only. */
    internal fun b64(data: ByteArray): String {
        val tbl = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toByteArray()
        val out = StringBuilder((data.size + 2) / 3 * 4)
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val b1 = if (i + 1 < data.size) data[i + 1].toInt() and 0xFF else 0
            val b2 = if (i + 2 < data.size) data[i + 2].toInt() and 0xFF else 0
            out.append(tbl[b0 shr 2].toInt().toChar())
            out.append(tbl[((b0 and 0x03) shl 4) or (b1 shr 4)].toInt().toChar())
            out.append(if (i + 1 < data.size) tbl[((b1 and 0x0F) shl 2) or (b2 shr 6)].toInt().toChar() else '=')
            out.append(if (i + 2 < data.size) tbl[b2 and 0x3F].toInt().toChar() else '=')
            i += 3
        }
        return out.toString()
    }

    /**
     * Establish the chained socket. Returns the first working CONNECT tunnel;
     * the raw socket is already protected from the VPN (otherwise it would
     * black-hole into our own TUN interface).
     */
    fun connect(
        iso2: String,
        protector: VpnService?,
        mode: Mode = Mode.AUTO,
        timeoutMs: Int = 15_000,
        onAttempt: ((String) -> Unit)? = null,
    ): HopConnection {
        val servers = UrbanApi.servers()
        val candidates = UrbanApi.pickServers(servers, iso2).take(3)
        if (candidates.isEmpty()) {
            throw UrbanApi.UrbanApiException("UrbanVPN has no server in $iso2")
        }

        var lastError: Exception? = null
        val tlsPorts = listOf(443, 8443)

        for (server in candidates) {
            val plainPorts = listOf(server.port).filter { it > 0 && it != 443 }.distinct()
            val plans: List<Triple<Boolean, Int, String>> = when (mode) {
                Mode.PLAIN -> plainPorts.map { Triple(false, it, "HTTP") } +
                    if (plainPorts.isEmpty()) listOf(Triple(false, 8080, "HTTP")) else emptyList()
                Mode.TLS -> tlsPorts.map { Triple(true, it, "HTTPS") }
                Mode.AUTO -> plainPorts.map { Triple(false, it, "HTTP") } +
                    tlsPorts.map { Triple(true, it, "HTTPS") }
            }

            for ((tls, port, label) in plans) {
                onAttempt?.invoke("$label · ${server.host}:$port")
                try {
                    return dial(server, iso2, tls, port, protector, timeoutMs)
                } catch (e: Exception) {
                    lastError = e
                    onAttempt?.invoke("$label reddedildi: ${e.message?.take(60)}")
                }
            }
        }
        throw lastError ?: UrbanApi.UrbanApiException("UrbanVPN CONNECT failed")
    }

    private fun dial(
        server: UrbanApi.Server,
        iso2: String,
        tls: Boolean,
        proxyPort: Int,
        protector: VpnService?,
        timeoutMs: Int,
    ): HopConnection {
        // Proxy tokens are per-server and short-lived, so mint one per attempt.
        val proxyToken = try {
            UrbanApi.getProxyToken(UrbanApi.securityToken().value, server.signature)
        } catch (e: UrbanApi.UrbanApiException) {
            if (e.status == 401 || e.status == 403) {
                UrbanApi.getProxyToken(UrbanApi.securityToken(force = true).value, server.signature)
            } else {
                throw e
            }
        }
        val signatureOk = proxyToken.value.isNotBlank()

        val raw = Socket()
        var socket: Socket? = null
        try {
            protector?.protect(raw)
            raw.tcpNoDelay = true
            raw.connect(InetSocketAddress(server.host, proxyPort), timeoutMs)
            raw.soTimeout = timeoutMs

            socket = if (tls) {
                val ctx = SSLContext.getInstance("TLS").apply { init(null, null, null) }
                (ctx.socketFactory.createSocket(raw, server.host, proxyPort, true) as SSLSocket).apply {
                    soTimeout = timeoutMs
                    startHandshake()
                }
            } else raw

            val authHeader = b64(
                "${proxyToken.value}:${UrbanApi.PROXY_PASSWORD}".toByteArray(Charsets.UTF_8)
            )
            val req = buildString {
                append("CONNECT $TARGET_HOST:$TARGET_PORT HTTP/1.1\r\n")
                append("Host: $TARGET_HOST:$TARGET_PORT\r\n")
                append("Proxy-Authorization: Basic $authHeader\r\n")
                append("Proxy-Connection: Keep-Alive\r\n")
                append("User-Agent: DeCastOne/2.2\r\n")
                append("\r\n")
            }
            socket.getOutputStream().apply {
                write(req.toByteArray(Charsets.US_ASCII))
                flush()
            }

            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.US_ASCII))
            val statusLine = reader.readLine()
                ?: throw UrbanApi.UrbanApiException("Urban proxy closed before response")
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
            }
            if (!statusLine.contains(" 200")) {
                throw UrbanApi.UrbanApiException(
                    "Urban proxy CONNECT rejected: ${statusLine.take(80)}" +
                        if (!signatureOk) " (no server signature)" else ""
                )
            }
            socket.soTimeout = 0
            return HopConnection(socket, server.copy(countryIso2 = iso2.uppercase()), proxyToken.value, tls, proxyPort)
        } catch (e: Exception) {
            runCatching { socket?.close() }
            runCatching { raw.close() }
            throw e
        }
    }
}
