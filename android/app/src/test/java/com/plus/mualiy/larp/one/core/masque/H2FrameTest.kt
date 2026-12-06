package com.plus.mualiy.larp.one.core.masque

import org.junit.Assert.assertEquals
import org.junit.Test

class H2FrameTest {

    @Test
    fun `frame header layout is spec compliant`() {
        val payload = ByteArray(300) { it.toByte() }
        val f = H2Connection.frame(H2Connection.TYPE_DATA, 0x01, 0x12345, payload)
        assertEquals(309, f.size)
        // length = 300 (24-bit big endian)
        assertEquals(0, f[0].toInt())
        assertEquals(1, f[1].toInt())
        assertEquals(44, f[2].toInt()) // 300 = 0x012C
        assertEquals(H2Connection.TYPE_DATA, f[3].toInt() and 0xFF)
        assertEquals(0x01, f[4].toInt() and 0xFF)
        assertEquals(0x12345, ((f[5].toInt() and 0x7F) shl 24) or ((f[6].toInt() and 0xFF) shl 16) or ((f[7].toInt() and 0xFF) shl 8) or (f[8].toInt() and 0xFF))
    }
}
