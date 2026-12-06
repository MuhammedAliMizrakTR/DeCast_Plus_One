package com.plus.mualiy.larp.one.core.urban

import android.net.VpnService
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Hop 1 of the 2.0 chain: an HTTP CONNECT tunnel through an UrbanVPN proxy in
 * the requested country to `engage.cloudflareclient.com:443`. Hop 2 (WARP
 * MASQUE) then speaks TLS through this socket, so Cloudflare sees the session
 * coming from UrbanVPN's exit in that country and terminates WARP there:
 *
 *   device → [UrbanVPN <country>] → [WARP] → internet
 */
object UrbanHop {

    const val TARGET_HOST = "engage.cloudflareclient.com"
    const val TARGET_PORT = 443

    data class HopConnection(
        val socket: Socket,
        val server: UrbanApi.Server,
        val proxyUser: String,
    ) {
        val label: String get() = "UrbanVPN ${server.countryIso2}"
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
     * Establish the chained socket: Urban tokens → server pick → proxy token →
     * CONNECT. The returned socket is a raw TCP tunnel to TARGET_HOST:TARGET_PORT.
     */
    fun connect(
        iso2: String,
        protector: VpnService?,
        timeoutMs: Int = 20_000,
    ): HopConnection {
        // 1–2. anonymous registration + security token
        val auth = UrbanApi.registerAnonymous()
        val security = UrbanApi.getSecurityToken(auth.value)

        // 3. country servers
        val servers = UrbanApi.listServers(security.value)
        val server = UrbanApi.pickServer(servers, iso2)
            ?: throw UrbanApi.UrbanApiException("UrbanVPN has no server in $iso2")

        // 4. per-server proxy username token
        val proxyToken = UrbanApi.getProxyToken(security.value, server.signature)

        // HTTP CONNECT with Basic auth (username = token, password = "1")
        val socket = Socket()
        try {
            protector?.protect(socket)
            socket.tcpNoDelay = true
            socket.connect(InetSocketAddress(server.host, server.port), timeoutMs)
            socket.soTimeout = timeoutMs

            val authHeader = b64("${proxyToken.value}:${UrbanApi.PROXY_PASSWORD}".toByteArray(Charsets.UTF_8))
            val req = buildString {
                append("CONNECT $TARGET_HOST:$TARGET_PORT HTTP/1.1\r\n")
                append("Host: $TARGET_HOST:$TARGET_PORT\r\n")
                append("Proxy-Authorization: Basic $authHeader\r\n")
                append("Proxy-Connection: Keep-Alive\r\n")
                append("User-Agent: UrbanVPN-Chain/2.0\r\n")
                append("\r\n")
            }
            socket.getOutputStream().apply { write(req.toByteArray(Charsets.US_ASCII)); flush() }

            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.US_ASCII))
            val statusLine = reader.readLine()
                ?: throw UrbanApi.UrbanApiException("Urban proxy closed before response")
            // drain headers until blank line
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
            }
            if (!statusLine.contains("200")) {
                throw UrbanApi.UrbanApiException("Urban proxy CONNECT rejected: ${statusLine.take(80)}")
            }
            socket.soTimeout = 0
            return HopConnection(socket, server, proxyToken.value)
        } catch (e: Exception) {
            runCatching { socket.close() }
            throw e
        }
    }
}
