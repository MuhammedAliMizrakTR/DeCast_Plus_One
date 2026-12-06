package com.plus.mualiy.larp.one.core.net

import java.net.InetAddress
import java.net.InetSocketAddress

/**
 * WARP WireGuard anycast inventory (reverse engineered — see docs/RE-ANALYSIS.md).
 * Sources: bepass-org/warp-plus endpoint pools + XTLS WARP documentation +
 * field prefix→colo maps.
 */
object Endpoints {
    val V4_PREFIXES = listOf(
        "162.159.192.0/24",
        "162.159.195.0/24",
        "188.114.96.0/24",
        "188.114.97.0/24",
        "188.114.98.0/24",
        "188.114.99.0/24",
    )
    val V6_PREFIXES = listOf("2606:4700:d0::/64", "2606:4700:d1::/64")
    val EXPERIMENTAL_PREFIXES = listOf(
        "162.159.193.0/24", "162.159.204.0/24",
        "8.6.112.0/24", "8.34.70.0/24", "8.34.146.0/24", "8.35.211.0/24",
        "8.39.125.0/24", "8.39.204.0/24", "8.39.214.0/24", "8.47.69.0/24",
    )
    val PORTS = intArrayOf(
        500, 854, 859, 864, 878, 880, 890, 891, 894, 903, 908, 928, 934, 939,
        942, 943, 945, 946, 955, 968, 987, 988, 1002, 1010, 1014, 1018, 1070,
        1074, 1180, 1387, 1701, 1843, 2371, 2408, 2506, 3138, 3476, 3581, 3854,
        4177, 4198, 4233, 4500, 5279, 5956, 7103, 7152, 7156, 7281, 7559, 8319,
        8742, 8854, 8886,
    )
    val DEFAULT_PORTS = intArrayOf(2408, 500, 1701, 4500)
    const val DEFAULT_HOST = "engage.cloudflareclient.com"
    const val DEFAULT_PORT = 2408

    data class Candidate(val ip: String, val port: Int, val prefix: String) {
        val label: String get() = if (ip.contains(":")) "[$ip]:$port" else "$ip:$port"
        fun socketAddress(): InetSocketAddress = InetSocketAddress(InetAddress.getByName(ip), port)
    }

    /** Cheap sweep set: a few IPs per /24 on the common ports (BGP routes whole prefixes). */
    fun smartCandidates(
        perPrefix: Int = 8,
        ports: IntArray = DEFAULT_PORTS,
        includeV6: Boolean = false,
        includeExperimental: Boolean = false,
    ): List<Candidate> {
        val prefixes = V4_PREFIXES +
            (if (includeV6) V6_PREFIXES else emptyList()) +
            (if (includeExperimental) EXPERIMENTAL_PREFIXES else emptyList())
        val out = ArrayList<Candidate>()
        for (prefix in prefixes) {
            val isV6 = prefix.contains(":")
            val step = 254 / perPrefix
            for (i in 0 until perPrefix) {
                val host = 2 + i * step
                val ip = if (isV6) {
                    prefix.removeSuffix("::/64") + "::" + Integer.toHexString(host + 2)
                } else {
                    prefix.removeSuffix(".0/24") + ".$host"
                }
                for (port in ports) out.add(Candidate(ip, port, prefix))
            }
        }
        return out
    }
}
