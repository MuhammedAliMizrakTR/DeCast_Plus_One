package com.plus.mualiy.larp.one.core

import com.plus.mualiy.larp.one.core.crypto.Crypto
import com.plus.mualiy.larp.one.core.wireguard.Handshake
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Full-loopback handshake + transport test: the Kotlin initiator and
 * responder talk to each other over memory. Validates the entire
 * Noise_IKpsk2 state machine and the transport AEAD/replay logic without a
 * network — the same flows a real WARP edge exercises.
 */
class LoopbackSessionTest {

    @Test
    fun `full handshake and bidirectional transport`() {
        val serverStatic = Crypto.generateKeyPair()
        val clientStatic = Crypto.generateKeyPair()

        // 1. client creates initiation (with state for later response consumption)
        val (init, pending) = Handshake.createInitiationWithState(
            localStatic = clientStatic,
            remoteStatic = serverStatic.publicKey,
            senderIndex = 0x11111111,
        )

        // 2. server consumes initiation
        val consumed = Handshake.consumeInitiation(init.packet, serverStatic)
        assertNotNull(consumed)
        assertArrayEquals(clientStatic.publicKey, consumed!!.remoteStatic)
        assertEquals(0x11111111, consumed.remoteIndex)

        // 3. server creates response → derives its transport session
        val response = Handshake.createResponse(
            consumed, serverStatic, senderIndex = 0x22222222,
        )
        assertEquals(Handshake.RESPONSE_LEN, response.packet.size)

        // 4. client consumes response → derives its transport session
        val consumedResp = Handshake.consumeResponse(
            packet = response.packet,
            localStatic = clientStatic,
            localEphemeral = pending.ephemeral,
            handshakeChainKey = pending.chainKey,
            handshakeHash = pending.hash,
        )
        assertNotNull(consumedResp)
        val clientSession = consumedResp!!.session
        val serverSession = response.session

        // keys must be mirrored: client.send == server.recv and vice versa
        assertArrayEquals(clientSession.sendKey, serverSession.recvKey)
        assertArrayEquals(clientSession.recvKey, serverSession.sendKey)

        // 5. client → server transport data
        val (c1, ct1) = clientSession.seal("GET /cdn-cgi/trace".toByteArray())
        val pt1 = serverSession.open(c1, ct1)
        assertNotNull(pt1)
        assertEquals("GET /cdn-cgi/trace", String(pt1!!))

        // 6. server → client transport data
        val (s1, ct2) = serverSession.seal("colo=IST\nloc=TR\nwarp=on\n".toByteArray())
        val pt2 = clientSession.open(s1, ct2)
        assertNotNull(pt2)
        assertEquals("colo=IST", String(pt2!!).lineSequence().first())

        // 7. keepalive (empty payload) works
        val (c2, ct3) = clientSession.seal(ByteArray(0))
        val pt3 = serverSession.open(c2, ct3)
        assertNotNull(pt3)
        assertEquals(0, pt3!!.size)

        // 8. replay is rejected
        assertNull(serverSession.open(c1, ct1))

        // 9. out-of-order delivery within the window is fine
        val (c3, ctA) = clientSession.seal("pkt-3".toByteArray())
        val (c4, ctB) = clientSession.seal("pkt-4".toByteArray())
        assertNotNull(serverSession.open(c4, ctB))
        assertNotNull(serverSession.open(c3, ctA))
    }

    @Test
    fun `tampered handshake is rejected`() {
        val serverStatic = Crypto.generateKeyPair()
        val clientStatic = Crypto.generateKeyPair()
        val (init, _) = Handshake.createInitiationWithState(clientStatic, serverStatic.publicKey)

        val bad = init.packet.copyOf()
        bad[45] = (bad[45].toInt() xor 0x40).toByte() // flip a bit inside enc_static
        assertNull(Handshake.consumeInitiation(bad, serverStatic))
    }

    @Test
    fun `tampered response is rejected`() {
        val serverStatic = Crypto.generateKeyPair()
        val clientStatic = Crypto.generateKeyPair()
        val (init, pending) = Handshake.createInitiationWithState(clientStatic, serverStatic.publicKey)
        val consumed = Handshake.consumeInitiation(init.packet, serverStatic)!!
        val response = Handshake.createResponse(consumed, serverStatic)

        val bad = response.packet.copyOf()
        bad[50] = (bad[50].toInt() xor 0x20).toByte() // flip inside enc_empty
        assertNull(
            Handshake.consumeResponse(
                bad, clientStatic, pending.ephemeral, pending.chainKey, pending.hash,
            )
        )
    }
}
