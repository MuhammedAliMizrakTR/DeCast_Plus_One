package com.plus.mualiy.larp.one.core.urban

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure-logic tests for the 2.1 UrbanVPN LinkX + inner IPv4/UDP framing. */
class UrbanWireGuardTest {

    @Test
    fun `peer reply with flat fields parses into a dialable config`() {
        val root = JSONObject(
            """
            {
              "publicKey": "peer-pub-b64",
              "endpoint": "wg-de.urban-vpn.example:51820",
              "address": "10.44.7.2/32",
              "dns": "10.44.0.1",
              "presharedKey": "psk-b64",
              "mtu": "1420",
              "country": "DE"
            }
            """.trimIndent()
        )
        val cfg = UrbanApi.parsePeer(root, "de")
        assertEquals("DE", cfg.countryIso2)
        assertEquals("peer-pub-b64", cfg.peerPublicKey)
        assertEquals("wg-de.urban-vpn.example", cfg.endpointHost)
        assertEquals(51820, cfg.endpointPort)
        assertEquals("10.44.7.2", cfg.address)
        assertEquals("10.44.0.1", cfg.dns)
        assertEquals("psk-b64", cfg.presharedKey)
        assertEquals(1420, cfg.mtu)
    }

    @Test
    fun `nested camelCase reply and split host-port are accepted`() {
        val root = JSONObject(
            """
            {
              "result": {
                "peer": { "peerPublicKey": "abc=", "serverAddress": "185.1.2.3" },
                "port": "2408",
                "internalAddress": "10.9.9.9/32"
              }
            }
            """.trimIndent()
        )
        val cfg = UrbanApi.parsePeer(root, "us")
        assertEquals("abc=", cfg.peerPublicKey)
        assertEquals("185.1.2.3", cfg.endpointHost)
        assertEquals(2408, cfg.endpointPort)
        assertEquals("10.9.9.9", cfg.address)
        assertEquals("1.1.1.1", cfg.dns) // default
        assertEquals("0.0.0.0/0", cfg.allowedIps) // default
    }

    @Test(expected = UrbanApi.UrbanApiException::class)
    fun `peer reply without a key is rejected instead of producing a dead tunnel`() {
        UrbanApi.parsePeer(
            JSONObject("""{"endpoint":"1.2.3.4:51820","address":"10.0.0.2/32"}"""),
            "de",
        )
    }

    @Test
    fun `backend outage is recognised as a service failure`() {
        assertTrue(UrbanApi.isBackendDown(UrbanApi.UrbanApiException("UrbanVPN 503: WireGuard Unavailable")))
        assertTrue(UrbanApi.isBackendDown(UrbanApi.UrbanApiException("WireGuard Unavailable")))
        assertFalse(UrbanApi.isBackendDown(UrbanApi.UrbanApiException("400 bad request")))
    }

    @Test
    fun `ipv4 udp packet round-trips and carries a valid header checksum`() {
        val payload = ByteArray(48) { (it * 3).toByte() }
        val packet = Ipv4Udp.build("10.44.7.2", "162.159.192.1", 51820, 2408, payload)

        assertEquals(20 + 8 + payload.size, packet.size)
        assertEquals(0x45, packet[0].toInt() and 0xFF)
        assertEquals(17, packet[9].toInt() and 0xFF)
        // checksum of the 20-byte header (with checksum field) must be 0
        assertEquals(0, Ipv4Udp.checksum(packet, 0, 20))

        val parsed = Ipv4Udp.parse(packet)
        assertEquals("10.44.7.2", parsed?.srcIp)
        assertEquals("162.159.192.1", parsed?.dstIp)
        assertEquals(51820, parsed?.srcPort)
        assertEquals(2408, parsed?.dstPort)
        assertArrayEquals(payload, parsed?.payload)
    }

    @Test
    fun `non-udp and truncated packets are ignored`() {
        val tcp = Ipv4Udp.build("10.0.0.2", "1.1.1.1", 1234, 443, ByteArray(8))
        tcp[9] = 6 // TCP
        assertNull(Ipv4Udp.parse(tcp))
        assertNull(Ipv4Udp.parse(ByteArray(12)))
    }

    @Test
    fun `ip parser rejects bad literals`() {
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), Ipv4Udp.parseIp("1.2.3.4"))
        assertNull(Ipv4Udp.parseIp("1.2.3"))
        assertNull(Ipv4Udp.parseIp("1.2.3.999"))
        assertNull(Ipv4Udp.parseIp("::1"))
    }
}
