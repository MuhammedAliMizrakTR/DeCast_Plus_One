package com.plus.mualiy.larp.one.core.masque

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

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

    @Test
    fun `continuation frame reassembles split headers and data end_stream closes stream`() {
        val encoded = Hpack.encode(listOf(":status" to "200", "server" to "cloudflare"))
        val split = encoded.size / 2
        val headersFrame = H2Connection.frame(
            H2Connection.TYPE_HEADERS,
            0x0,
            1,
            encoded.copyOfRange(0, split),
        )
        val contFrame = H2Connection.frame(
            H2Connection.TYPE_CONTINUATION,
            H2Connection.FLAG_END_HEADERS,
            1,
            encoded.copyOfRange(split, encoded.size),
        )
        val endDataFrame = H2Connection.frame(
            H2Connection.TYPE_DATA,
            H2Connection.FLAG_END_STREAM,
            1,
            ByteArray(0),
        )

        val closedLatch = CountDownLatch(1)
        val conn = H2Connection(
            DataInputStream(ByteArrayInputStream(headersFrame + contFrame + endDataFrame)),
            ByteArrayOutputStream(),
        )
        conn.onStreamClose = { id -> if (id == 1) closedLatch.countDown() }
        conn.start()

        val resp = conn.awaitHeaders(2_000)
        assertEquals("200", resp.first { it.first == ":status" }.second)
        assertEquals("cloudflare", resp.first { it.first == "server" }.second)
        assertTrue(closedLatch.await(2, TimeUnit.SECONDS))
        conn.close()
    }
}
