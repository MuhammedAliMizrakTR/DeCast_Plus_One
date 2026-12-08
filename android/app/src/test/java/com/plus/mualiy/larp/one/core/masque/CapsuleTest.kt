package com.plus.mualiy.larp.one.core.masque

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CapsuleTest {

    @Test
    fun `varint roundtrip covers all four encodings`() {
        for (v in listOf(0L, 1L, 63L, 64L, 16383L, 16384L, 1L shl 30, 1L shl 40, Long.MAX_VALUE / 4)) {
            val enc = Capsule.encodeVarint(v)
            val r = Capsule.VarintReader(enc)
            assertEquals("varint $v", v, r.read())
            assertEquals(0, r.remaining)
        }
    }

    @Test
    fun `single byte varint boundary`() {
        assertEquals(1, Capsule.encodeVarint(0).size)
        assertEquals(1, Capsule.encodeVarint(63).size)
        assertEquals(2, Capsule.encodeVarint(64).size)
        assertEquals(2, Capsule.encodeVarint(16383).size)
        assertEquals(4, Capsule.encodeVarint(16384).size)
        assertEquals(8, Capsule.encodeVarint(1L shl 32).size)
    }

    @Test
    fun `datagram capsule roundtrip`() {
        val pkt = ByteArray(1500) { (it % 251).toByte() }
        val enc = Capsule.encodeDatagram(pkt)
        val all = Capsule.decodeAll(enc)
        assertEquals(1, all.size)
        assertEquals(Capsule.TYPE_DATAGRAM, all[0].type)
        assertArrayEquals(pkt, all[0].payload)
    }

    @Test
    fun `empty datagram is a legal keepalive`() {
        val all = Capsule.decodeAll(Capsule.encodeDatagram(ByteArray(0)))
        assertEquals(1, all.size)
        assertEquals(0, all[0].payload.size)
    }

    @Test
    fun `multiple capsules in one frame payload`() {
        val a = Capsule.encodeDatagram(byteArrayOf(1, 2, 3))
        val b = Capsule.encode(Capsule.TYPE_ROUTE_ADVERTISEMENT, byteArrayOf(9))
        val all = Capsule.decodeAll(a + b)
        assertEquals(2, all.size)
        assertEquals(Capsule.TYPE_DATAGRAM, all[0].type)
        assertEquals(Capsule.TYPE_ROUTE_ADVERTISEMENT, all[1].type)
        assertTrue(all[1].payload.contentEquals(byteArrayOf(9)))
    }

    @Test
    fun `stream decoder reassembles capsule split across arbitrary chunks`() {
        val pkt1 = ByteArray(100) { (it + 1).toByte() }
        val pkt2 = ByteArray(40) { (it + 7).toByte() }
        val wire = Capsule.encodeDatagram(pkt1) + Capsule.encodeDatagram(pkt2)

        val decoder = Capsule.StreamDecoder()
        val collected = ArrayList<Capsule.CapsuleData>()
        var off = 0
        val chunkSizes = listOf(1, 2, 37, 65, wire.size)
        for (step in chunkSizes) {
            if (off >= wire.size) break
            val end = minOf(wire.size, off + step)
            collected += decoder.feed(wire.copyOfRange(off, end))
            off = end
        }
        assertEquals(2, collected.size)
        assertArrayEquals(pkt1, collected[0].payload)
        assertArrayEquals(pkt2, collected[1].payload)
    }
}
