package com.plus.mualiy.larp.one.core.net

import com.plus.mualiy.larp.one.core.crypto.Crypto
import com.plus.mualiy.larp.one.core.wireguard.Handshake
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress

/**
 * Stateless WARP endpoint scanner: sends a valid WireGuard handshake
 * initiation (148B) to each candidate; type-2/3 replies prove liveness.
 */
object EndpointScanner {

    data class Result(
        val candidate: Endpoints.Candidate,
        val alive: Boolean,
        val rttMs: Double?,
        val replyKind: String?,   // handshake_response | cookie_reply
        val colo: String? = null,
        val loc: String? = null,
        val observedAt: Long = System.currentTimeMillis(),
    )

    suspend fun scan(
        candidates: List<Endpoints.Candidate>,
        localKeys: Crypto.KeyPair,
        timeoutMs: Long = 2_000,
        concurrency: Int = 32,
        onProgress: ((Int, Int) -> Unit)? = null,
    ): List<Result> = coroutineScope {
        var done = 0
        val total = candidates.size
        candidates.chunked(concurrency).flatMap { chunk ->
            chunk.map { c ->
                async(Dispatchers.IO) {
                    val r = probe(c, localKeys, timeoutMs)
                    done++
                    onProgress?.invoke(done, total)
                    r
                }
            }.awaitAll()
        }
    }

    fun probe(
        candidate: Endpoints.Candidate,
        localKeys: Crypto.KeyPair,
        timeoutMs: Long = 2_000,
    ): Result = probeWithPacket(candidate, buildProbePacket(localKeys), timeoutMs)

    private fun buildProbePacket(localKeys: Crypto.KeyPair): ByteArray =
        Handshake.createInitiation(
            localStatic = localKeys,
            remoteStatic = android.util.Base64.decode(
                com.plus.mualiy.larp.one.core.warp.WarpApi.WARP_SERVER_PUBLIC_KEY,
                android.util.Base64.DEFAULT,
            ),
        ).packet

    private fun probeWithPacket(
        candidate: Endpoints.Candidate,
        packet: ByteArray,
        timeoutMs: Long,
    ): Result {
        val start = System.nanoTime()
        return try {
            DatagramSocket().use { sock ->
                sock.soTimeout = timeoutMs.toInt()
                val addr = try { candidate.socketAddress() } catch (_: Exception) {
                    return Result(candidate, false, null, null)
                }
                sock.send(DatagramPacket(packet, packet.size, addr))
                val buf = ByteArray(256)
                val resp = DatagramPacket(buf, buf.size)
                try {
                    sock.receive(resp)
                } catch (_: Exception) {
                    return Result(candidate, false, null, null)
                }
                val data = buf.copyOf(resp.length)
                val kind = when {
                    data.isEmpty() -> null
                    data[0].toInt() == Handshake.MSG_RESPONSE && data.size >= Handshake.RESPONSE_LEN -> "handshake_response"
                    data[0].toInt() == Handshake.MSG_COOKIE && data.size >= Handshake.COOKIE_LEN -> "cookie_reply"
                    else -> null
                }
                val rtt = (System.nanoTime() - start) / 1e6
                Result(candidate, kind != null, if (kind != null) rtt else null, kind)
            }
        } catch (_: Exception) {
            Result(candidate, false, null, null)
        }
    }
}
