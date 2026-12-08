package com.plus.mualiy.larp.one.core.net

import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress

/**
 * The single WARP destination of 2.2.
 *
 * Earlier builds probed a list of anycast prefixes and picked a "ranked"
 * endpoint; that added seconds of dead time and often dialled a host that
 * refused the handshake. Cloudflare publishes one anycast **name** for the
 * public WARP service, and the edge nearest to the current egress picks up the
 * session — which, inside UrbanVPN, is the German edge for a German exit.
 *
 * So: resolve the name once (system DNS, before the TUN exists), and dial it.
 *
 *  - WireGuard: `engage.cloudflareclient.com:2408/udp`
 *  - MASQUE:    `engage.cloudflareclient.com:443/tcp` (TLS + HTTP/2)
 *
 * No scanning, no prefix lists, no user-visible "endpoint search".
 */
object WarpTarget {

    const val HOST = "engage.cloudflareclient.com"
    const val WG_PORT = 2408
    const val MASQUE_PORT = 443

    /** Documented engage anycast IPv4, used only when DNS itself is unavailable. */
    private val ANYCAST_FALLBACK = listOf("162.159.192.1")

    /**
     * Addresses in resolver order. At most [limit] entries are returned so a
     * refused first address costs one quick retry, not a scan.
     *
     * Pass [ipv4Only] = true when dialling over [com.plus.mualiy.larp.one.core.urban.UrbanInnerTransport]
     * because `Ipv4Udp` only frames IPv4 packets; dual-stack carriers often
     * return IPv6 first, which otherwise fails silently inside the inner tunnel.
     */
    fun resolve(limit: Int = 2, ipv4Only: Boolean = false): List<InetAddress> {
        val resolved = runCatching { InetAddress.getAllByName(HOST).toList() }
            .getOrDefault(emptyList())
            .filter { !it.isAnyLocalAddress && !it.isLoopbackAddress }
            .filter { !ipv4Only || it is Inet4Address }
        if (resolved.isNotEmpty()) return resolved.take(limit)
        return ANYCAST_FALLBACK.mapNotNull { ip -> runCatching { InetAddress.getByName(ip) }.getOrNull() }
            .take(limit)
    }

    fun udpTargets(limit: Int = 2, ipv4Only: Boolean = false): List<InetSocketAddress> =
        resolve(limit, ipv4Only).map { InetSocketAddress(it, WG_PORT) }

    fun label(): String = "$HOST:$WG_PORT"
}
