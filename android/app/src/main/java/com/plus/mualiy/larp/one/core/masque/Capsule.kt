package com.plus.mualiy.larp.one.core.masque

import java.io.ByteArrayOutputStream
import java.io.IOException

/**
 * MASQUE capsule protocol (RFC 9298 §3): `Type (i)`, `Length (i)`, `Length`
 * bytes of data. CONNECT-IP (RFC 9484) carries IP packets inside DATAGRAM
 * capsules (type 0x00) on the CONNECT stream's DATA frames.
 */
object Capsule {
    const val TYPE_DATAGRAM = 0x00L
    const val TYPE_CLOSE = 0x02L
    const val TYPE_ADDRESS_ASSIGN = 0x01L
    const val TYPE_ADDRESS_REQUEST = 0x02L
    const val TYPE_ROUTE_ADVERTISEMENT = 0x03L

    data class CapsuleData(val type: Long, val payload: ByteArray) {
        override fun equals(other: Any?): Boolean =
            other is CapsuleData && other.type == type && other.payload.contentEquals(payload)
        override fun hashCode(): Int = type.hashCode() * 31 + payload.contentHashCode()
    }

    // -- varint (RFC 9000 §16) --------------------------------------------

    fun encodeVarint(v: Long): ByteArray = when {
        v < 0x40L -> byteArrayOf(v.toByte())
        v < 0x4000L -> byteArrayOf(((v ushr 8) or 0x40).toByte(), v.toByte())
        v < 0x40000000L -> byteArrayOf(
            ((v ushr 24) or 0x80).toByte(), (v ushr 16).toByte(), (v ushr 8).toByte(), v.toByte(),
        )
        v < 0x4000000000000000L -> byteArrayOf(
            ((v ushr 56) or 0xC0).toByte(), (v ushr 48).toByte(), (v ushr 40).toByte(),
            (v ushr 32).toByte(), (v ushr 24).toByte(), (v ushr 16).toByte(),
            (v ushr 8).toByte(), v.toByte(),
        )
        else -> throw IllegalArgumentException("varint too large: $v")
    }

    class VarintReader(val buf: ByteArray) {
        var pos = 0
        fun read(): Long {
            if (pos >= buf.size) throw IOException("varint past end")
            val first = buf[pos].toLong() and 0xFF
            val prefixBits = when (first shr 6) {
                0L -> 6; 1L -> 14; 2L -> 30; else -> 62
            }
            val len = when (prefixBits) { 6 -> 1; 14 -> 2; 30 -> 4; else -> 8 }
            if (pos + len > buf.size) throw IOException("varint truncated")
            var v = first and ((1L shl prefixBits) - 1)
            for (i in 1 until len) {
                v = (v shl 8) or (buf[pos + i].toLong() and 0xFF)
            }
            pos += len
            return v
        }
        val remaining: Int get() = buf.size - pos
    }

    // -- capsule codec ------------------------------------------------------

    fun encode(type: Long, payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(encodeVarint(type))
        out.write(encodeVarint(payload.size.toLong()))
        out.write(payload)
        return out.toByteArray()
    }

    fun encodeDatagram(ipPacket: ByteArray): ByteArray = encode(TYPE_DATAGRAM, ipPacket)

    /** Parse a DATA-frame payload: a sequence of capsules. */
    fun decodeAll(payload: ByteArray): List<CapsuleData> {
        val r = VarintReader(payload)
        val out = ArrayList<CapsuleData>()
        while (r.remaining > 0) {
            val type = r.read()
            val len = r.read()
            if (len > r.remaining) throw IOException("capsule truncated")
            val data = r.buf.copyOfRange(r.pos, r.pos + len.toInt())
            r.pos += len.toInt()
            out.add(CapsuleData(type, data))
        }
        return out
    }
}
