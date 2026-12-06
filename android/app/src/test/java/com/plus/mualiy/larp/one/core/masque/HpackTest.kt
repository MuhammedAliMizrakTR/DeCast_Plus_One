package com.plus.mualiy.larp.one.core.masque

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class HpackTest {

    @Test
    fun `fixture from reference encoder decodes exactly`() {
        // produced by python-hpack: [(":status","200"), ("server","cloudflare")]
        val hex = "8876872507b649681d85"
        val block = ByteArray(hex.length / 2) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
        val decoded = Hpack.decode(block)
        assertEquals(2, decoded.size)
        assertEquals(":status", decoded[0].first)
        assertEquals("200", decoded[0].second)
        assertEquals("server", decoded[1].first)
        assertEquals("cloudflare", decoded[1].second)
    }

    @Test
    fun `huffman roundtrip`() {
        val samples = listOf(
            "Hello, world!".toByteArray(),
            ByteArray(256) { it.toByte() },
            "engage.cloudflareclient.com".toByteArray(),
        )
        for (s in samples) {
            assertArrayEquals(s, Hpack.huffmanDecode(Hpack.huffmanEncode(s)))
        }
    }

    @Test
    fun `encode then decode roundtrip (raw literals)`() {
        val headers = listOf(
            ":method" to "CONNECT",
            ":protocol" to "connect-ip",
            ":authority" to "engage.cloudflareclient.com:443",
            "authorization" to "Bearer test-token-123",
        )
        val decoded = Hpack.decode(Hpack.encode(headers))
        assertEquals(headers.map { it.first to it.second }, decoded)
    }
}
