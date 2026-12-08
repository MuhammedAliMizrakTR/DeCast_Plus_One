package com.plus.mualiy.larp.one.core.masque

/**
 * Minimal HPACK (RFC 7541) for the MASQUE HTTP/2 session.
 *
 * Encoder: literal header fields without indexing, raw strings (tiny blocks).
 * Decoder: full wire format — indexed fields, all literal forms, dynamic
 * table adds, table size updates and Huffman-coded strings. The Huffman
 * table is the exact canonical code (RFC 7541 Appendix B).
 */
object Hpack {

    private val CODES = longArrayOf(
        8184, 8388568, 268435426, 268435427, 268435428,
        268435429, 268435430, 268435431, 268435432, 16777194,
        1073741820, 268435433, 268435434, 1073741821, 268435435,
        268435436, 268435437, 268435438, 268435439, 268435440,
        268435441, 268435442, 1073741822, 268435443, 268435444,
        268435445, 268435446, 268435447, 268435448, 268435449,
        268435450, 268435451, 20, 1016, 1017,
        4090, 8185, 21, 248, 2042,
        1018, 1019, 249, 2043, 250,
        22, 23, 24, 0, 1,
        2, 25, 26, 27, 28,
        29, 30, 31, 92, 251,
        32764, 32, 4091, 1020, 8186,
        33, 93, 94, 95, 96,
        97, 98, 99, 100, 101,
        102, 103, 104, 105, 106,
        107, 108, 109, 110, 111,
        112, 113, 114, 252, 115,
        253, 8187, 524272, 8188, 16380,
        34, 32765, 3, 35, 4,
        36, 5, 37, 38, 39,
        6, 116, 117, 40, 41,
        42, 7, 43, 118, 44,
        8, 9, 45, 119, 120,
        121, 122, 123, 32766, 2044,
        16381, 8189, 268435452, 1048550, 4194258,
        1048551, 1048552, 4194259, 4194260, 4194261,
        8388569, 4194262, 8388570, 8388571, 8388572,
        8388573, 8388574, 16777195, 8388575, 16777196,
        16777197, 4194263, 8388576, 16777198, 8388577,
        8388578, 8388579, 8388580, 2097116, 4194264,
        8388581, 4194265, 8388582, 8388583, 16777199,
        4194266, 2097117, 1048553, 4194267, 4194268,
        8388584, 8388585, 2097118, 8388586, 4194269,
        4194270, 16777200, 2097119, 4194271, 8388587,
        8388588, 2097120, 2097121, 4194272, 2097122,
        8388589, 4194273, 8388590, 8388591, 1048554,
        4194274, 4194275, 4194276, 8388592, 4194277,
        4194278, 8388593, 67108832, 67108833, 1048555,
        524273, 4194279, 8388594, 4194280, 33554412,
        67108834, 67108835, 67108836, 134217694, 134217695,
        67108837, 16777201, 33554413, 524274, 2097123,
        67108838, 134217696, 134217697, 67108839, 134217698,
        16777202, 2097124, 2097125, 67108840, 67108841,
        268435453, 134217699, 134217700, 134217701, 1048556,
        16777203, 1048557, 2097126, 4194281, 2097127,
        2097128, 8388595, 4194282, 4194283, 33554414,
        33554415, 16777204, 16777205, 67108842, 8388596,
        67108843, 134217702, 67108844, 67108845, 134217703,
        134217704, 134217705, 134217706, 134217707, 268435454,
        134217708, 134217709, 134217710, 134217711, 134217712,
        67108846, 1073741823,
    )

    private val LENS = intArrayOf(
        13, 23, 28, 28, 28, 28, 28, 28, 28, 24, 30, 28,
        28, 30, 28, 28, 28, 28, 28, 28, 28, 28, 30, 28,
        28, 28, 28, 28, 28, 28, 28, 28, 6, 10, 10, 12,
        13, 6, 8, 11, 10, 10, 8, 11, 8, 6, 6, 6,
        5, 5, 5, 6, 6, 6, 6, 6, 6, 6, 7, 8,
        15, 6, 12, 10, 13, 6, 7, 7, 7, 7, 7, 7,
        7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7, 7,
        7, 7, 7, 7, 8, 7, 8, 13, 19, 13, 14, 6,
        15, 5, 6, 5, 6, 5, 6, 6, 6, 5, 7, 7,
        6, 6, 6, 5, 6, 7, 6, 5, 5, 6, 7, 7,
        7, 7, 7, 15, 11, 14, 13, 28, 20, 22, 20, 20,
        22, 22, 22, 23, 22, 23, 23, 23, 23, 23, 24, 23,
        24, 24, 22, 23, 24, 23, 23, 23, 23, 21, 22, 23,
        22, 23, 23, 24, 22, 21, 20, 22, 22, 23, 23, 21,
        23, 22, 22, 24, 21, 22, 23, 23, 21, 21, 22, 21,
        23, 22, 23, 23, 20, 22, 22, 22, 23, 22, 22, 23,
        26, 26, 20, 19, 22, 23, 22, 25, 26, 26, 26, 27,
        27, 26, 24, 25, 19, 21, 26, 27, 27, 26, 27, 24,
        21, 21, 26, 26, 28, 27, 27, 27, 20, 24, 20, 21,
        22, 21, 21, 23, 22, 22, 25, 25, 24, 24, 26, 23,
        26, 27, 26, 26, 27, 27, 27, 27, 27, 28, 27, 27,
        27, 27, 27, 26, 30,
    )

    fun huffmanEncode(data: ByteArray): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        var acc = 0L
        var bits = 0
        for (b in data) {
            val sym = b.toInt() and 0xFF
            acc = (acc shl LENS[sym]) or CODES[sym]
            bits += LENS[sym]
            while (bits >= 8) {
                out.write(((acc ushr (bits - 8)) and 0xFF).toInt())
                bits -= 8
            }
        }
        if (bits > 0) {
            acc = (acc shl (8 - bits)) or ((1L shl (8 - bits)) - 1)
            out.write((acc and 0xFF).toInt())
        }
        return out.toByteArray()
    }

    fun huffmanDecode(data: ByteArray): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        var acc = 0L
        var bits = 0
        for (b in data) {
            acc = (acc shl 8) or (b.toLong() and 0xFF)
            bits += 8
            var progress = true
            while (progress) {
                progress = false
                for (sym in 0..255) {
                    val len = LENS[sym]
                    if (len > bits) continue
                    val mask = (1L shl len) - 1
                    // next symbol sits at the TOP of the valid window
                    if (((acc ushr (bits - len)) and mask) == CODES[sym]) {
                        out.write(sym)
                        bits -= len
                        acc = acc and ((1L shl bits) - 1) // keep window right-aligned
                        progress = true
                        break
                    }
                }
            }
        }
        return out.toByteArray()
    }

    private val STATIC: List<Pair<String, String>> = listOf(
        ":authority" to "",
        ":method" to "GET",
        ":method" to "POST",
        ":path" to "/",
        ":path" to "/index.html",
        ":scheme" to "http",
        ":scheme" to "https",
        ":status" to "200",
        ":status" to "204",
        ":status" to "206",
        ":status" to "304",
        ":status" to "400",
        ":status" to "404",
        ":status" to "500",
        "accept-charset" to "",
        "accept-encoding" to "gzip, deflate",
        "accept-language" to "",
        "accept-ranges" to "",
        "accept" to "",
        "access-control-allow-origin" to "",
        "age" to "",
        "allow" to "",
        "authorization" to "",
        "cache-control" to "",
        "content-disposition" to "",
        "content-encoding" to "",
        "content-language" to "",
        "content-length" to "",
        "content-location" to "",
        "content-range" to "",
        "content-type" to "",
        "cookie" to "",
        "date" to "",
        "etag" to "",
        "expect" to "",
        "expires" to "",
        "from" to "",
        "host" to "",
        "if-match" to "",
        "if-modified-since" to "",
        "if-none-match" to "",
        "if-range" to "",
        "if-unmodified-since" to "",
        "last-modified" to "",
        "link" to "",
        "location" to "",
        "max-forwards" to "",
        "proxy-authenticate" to "",
        "proxy-authorization" to "",
        "range" to "",
        "referer" to "",
        "refresh" to "",
        "retry-after" to "",
        "server" to "",
        "set-cookie" to "",
        "strict-transport-security" to "",
        "transfer-encoding" to "",
        "user-agent" to "",
        "vary" to "",
        "via" to "",
        "www-authenticate" to ""
    )

    private class Reader(val buf: ByteArray) {
        var pos = 0
        fun u8(): Int {
            if (pos >= buf.size) throw java.io.IOException("HPACK truncated")
            return buf[pos++].toInt() and 0xFF
        }
        fun bytes(n: Int): ByteArray {
            if (n < 0 || pos + n > buf.size) throw java.io.IOException("HPACK string truncated: $n")
            return buf.copyOfRange(pos, pos + n).also { pos += n }
        }
    }

    private fun readInt(r: Reader, first: Int, prefixBits: Int): Int {
        val mask = (1 shl prefixBits) - 1
        var v = first and mask
        if (v < mask) return v
        var m = 0
        while (true) {
            val b = r.u8()
            v += (b and 0x7F) shl m
            if (b and 0x80 == 0) break
            m += 7
        }
        return v
    }

    private fun writeInt(out: java.io.ByteArrayOutputStream, value: Int, prefixBits: Int, flags: Int) {
        val mask = (1 shl prefixBits) - 1
        if (value < mask) {
            out.write(flags or value)
            return
        }
        out.write(flags or mask)
        var v = value - mask
        while (v >= 128) {
            out.write((v and 0x7F) or 0x80)
            v = v ushr 7
        }
        out.write(v)
    }

    private fun readString(r: Reader): String {
        val first = r.u8()
        val huffman = first and 0x80 != 0
        val len = readInt(r, first, 7)
        val raw = r.bytes(len)
        return String(if (huffman) huffmanDecode(raw) else raw, Charsets.UTF_8)
    }

    private fun writeString(out: java.io.ByteArrayOutputStream, s: String) {
        val raw = s.toByteArray(Charsets.UTF_8)
        if (raw.size < 127) {
            out.write(raw.size) // raw literal, 7-bit length
        } else {
            writeInt(out, raw.size, 7, 0x00)
        }
        out.write(raw)
    }

    /** Literal-without-indexing, raw strings — tiny request blocks only. */
    fun encode(headers: List<Pair<String, String>>): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        for ((name, value) in headers) {
            out.write(0x00) // literal without indexing, new name
            writeString(out, name.lowercase())
            writeString(out, value)
        }
        return out.toByteArray()
    }

    fun decode(block: ByteArray): List<Pair<String, String>> {
        val r = Reader(block)
        val dynamic = ArrayDeque<Pair<String, String>>()
        var maxTableBytes = 4096
        var tableBytes = 0
        val out = ArrayList<Pair<String, String>>()
        fun entrySize(pair: Pair<String, String>) =
            pair.first.toByteArray(Charsets.UTF_8).size + pair.second.toByteArray(Charsets.UTF_8).size + 32
        fun evict() {
            while (tableBytes > maxTableBytes && dynamic.isNotEmpty()) {
                tableBytes -= entrySize(dynamic.removeLast())
            }
        }
        fun addDynamic(pair: Pair<String, String>) {
            val sz = entrySize(pair)
            if (sz > maxTableBytes) {
                dynamic.clear()
                tableBytes = 0
                return
            }
            tableBytes += sz
            dynamic.addFirst(pair)
            evict()
        }
        fun entry(index: Int): Pair<String, String> = when {
            index in 1..STATIC.size -> STATIC[index - 1]
            index - STATIC.size - 1 in dynamic.indices -> dynamic.elementAt(index - STATIC.size - 1)
            else -> throw java.io.IOException("HPACK index out of range: " + index)
        }
        while (r.pos < block.size) {
            val first = r.u8()
            when {
                first and 0x80 != 0 -> {
                    val idx = readInt(r, first, 7)
                    out.add(entry(idx))
                }
                first and 0x40 != 0 -> {
                    val idx = readInt(r, first, 6)
                    val pair = if (idx == 0) readString(r) to readString(r)
                        else entry(idx).first to readString(r)
                    addDynamic(pair)
                    out.add(pair)
                }
                first and 0x20 != 0 -> {
                    maxTableBytes = readInt(r, first, 5).coerceAtLeast(0)
                    evict()
                }
                else -> {
                    val idx = readInt(r, first, 4)
                    val (name, value) = if (idx == 0) readString(r) to readString(r)
                        else entry(idx).first to readString(r)
                    out.add(name to value)
                }
            }
        }
        return out
    }
}
