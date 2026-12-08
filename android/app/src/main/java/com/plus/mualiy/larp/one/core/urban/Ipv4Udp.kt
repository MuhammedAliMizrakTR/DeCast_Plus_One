package com.plus.mualiy.larp.one.core.urban

/**
 * Minimal IPv4 + UDP framing used to carry WireGuard datagrams inside the
 * UrbanVPN LinkX tunnel.
 *
 * We do not need a TCP/IP stack here: both layers we tunnel are UDP, so the
 * only work is a 20-byte IPv4 header (with checksum) and an 8-byte UDP header
 * in front of the WireGuard packet. The tunnel's assigned source address is
 * used verbatim so the Urban peer accepts the packet.
 */
object Ipv4Udp {

    const val PROTO_UDP = 17

    data class UdpPacket(
        val srcIp: String,
        val dstIp: String,
        val srcPort: Int,
        val dstPort: Int,
        val payload: ByteArray,
    )

    /** Builds `IPv4 | UDP | payload` with a valid header checksum. */
    fun build(
        srcIp: String,
        dstIp: String,
        srcPort: Int,
        dstPort: Int,
        payload: ByteArray,
        ttl: Int = 64,
    ): ByteArray {
        val src = parseIp(srcIp) ?: throw IllegalArgumentException("bad source IP $srcIp")
        val dst = parseIp(dstIp) ?: throw IllegalArgumentException("bad destination IP $dstIp")
        val total = 20 + 8 + payload.size
        val out = ByteArray(total)

        out[0] = 0x45                                   // version 4, IHL 5
        out[1] = 0                                      // DSCP / ECN
        out[2] = ((total ushr 8) and 0xFF).toByte()
        out[3] = (total and 0xFF).toByte()
        out[4] = 0                                      // identification
        out[5] = 0
        // Leave DF=0: double-hop WireGuard (inner WG + Ipv4Udp + outer WG)
        // reaches ~1400B, which exceeds some LTE/PPPoE MTUs if DF is forced.
        out[6] = 0
        out[7] = 0
        out[8] = ttl.toByte()
        out[9] = PROTO_UDP.toByte()
        out[10] = 0; out[11] = 0                        // checksum hole
        System.arraycopy(src, 0, out, 12, 4)
        System.arraycopy(dst, 0, out, 16, 4)
        val csum = checksum(out, 0, 20)
        out[10] = ((csum ushr 8) and 0xFF).toByte()
        out[11] = (csum and 0xFF).toByte()

        // UDP header (checksum 0 is legal for IPv4 and saves a pseudo-header math pass)
        putU16(out, 20, srcPort)
        putU16(out, 22, dstPort)
        putU16(out, 24, 8 + payload.size)
        putU16(out, 26, 0)
        System.arraycopy(payload, 0, out, 28, payload.size)
        return out
    }

    /** Parses an IPv4 packet; returns null for anything that is not clean UDP. */
    fun parse(packet: ByteArray): UdpPacket? {
        if (packet.size < 28) return null
        if ((packet[0].toInt() and 0xF0) != 0x40) return null
        val ihl = (packet[0].toInt() and 0x0F) * 4
        if (ihl < 20 || packet.size < ihl + 8) return null
        if ((packet[9].toInt() and 0xFF) != PROTO_UDP) return null
        val total = u16(packet, 2).coerceAtMost(packet.size)
        if (total < ihl + 8) return null
        val udpLen = u16(packet, ihl + 4)
        if (udpLen < 8 || ihl + udpLen > total) return null

        val srcIp = ipToString(packet, 12)
        val dstIp = ipToString(packet, 16)
        val srcPort = u16(packet, ihl)
        val dstPort = u16(packet, ihl + 2)
        val payload = packet.copyOfRange(ihl + 8, ihl + udpLen)
        return UdpPacket(srcIp, dstIp, srcPort, dstPort, payload)
    }

    fun parseIp(ip: String): ByteArray? {
        val parts = ip.trim().split('.')
        if (parts.size != 4) return null
        val out = ByteArray(4)
        for (i in 0 until 4) {
            val v = parts[i].toIntOrNull() ?: return null
            if (v !in 0..255) return null
            out[i] = v.toByte()
        }
        return out
    }

    private fun ipToString(b: ByteArray, off: Int): String =
        "${b[off].toInt() and 0xFF}.${b[off + 1].toInt() and 0xFF}." +
            "${b[off + 2].toInt() and 0xFF}.${b[off + 3].toInt() and 0xFF}"

    private fun putU16(buf: ByteArray, off: Int, v: Int) {
        buf[off] = ((v ushr 8) and 0xFF).toByte()
        buf[off + 1] = (v and 0xFF).toByte()
    }

    private fun u16(buf: ByteArray, off: Int): Int =
        ((buf[off].toInt() and 0xFF) shl 8) or (buf[off + 1].toInt() and 0xFF)

    /** RFC 1071 one's-complement checksum over [len] bytes. */
    fun checksum(buf: ByteArray, off: Int, len: Int): Int {
        var sum = 0L
        var i = off
        while (i + 1 < off + len) {
            sum += ((buf[i].toInt() and 0xFF) shl 8) or (buf[i + 1].toInt() and 0xFF)
            i += 2
        }
        if (i < off + len) sum += (buf[i].toInt() and 0xFF) shl 8
        while (sum shr 16 != 0L) sum = (sum and 0xFFFF) + (sum shr 16)
        return (sum.inv() and 0xFFFF).toInt()
    }
}
