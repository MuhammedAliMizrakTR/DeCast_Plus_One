package com.plus.mualiy.larp.one.core.urban

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrbanApiTest {

    private val fixture = JSONObject(
        """
        {
          "countries": { "elements": [
            {
              "code": {"iso2": "de"}, "title": "Germany", "accessType": "ACCESSIBLE",
              "servers": { "elements": [
                {"signature": "sig-de-1", "address": {"primary": {"host": "de1.urban-vpn.example", "port": 8080, "ip": "1.2.3.4"}}},
                {"signature": "sig-de-2", "address": {"primary": {"host": "de2.urban-vpn.example", "port": 8081, "ip": "1.2.3.5"}}}
              ]}
            },
            {
              "code": {"iso2": "TR"}, "title": "Turkiye", "accessType": "ACCESSIBLE",
              "servers": { "elements": [
                {"signature": "sig-tr-1", "address": {"primary": {"host": "tr1.urban-vpn.example", "port": 8080, "ip": "2.2.2.2"}}}
              ]}
            },
            {
              "code": {"iso2": "XX"}, "title": "Nowhere", "accessType": "INACCESSIBLE",
              "servers": {"elements": []}
            }
          ]}
        }
        """.trimIndent()
    )

    @Test
    fun `parses the countries endpoint shape`() {
        val servers = UrbanApi.parseServers(fixture)
        assertEquals(3, servers.size)
        assertEquals("DE", servers[0].countryIso2)
        assertEquals("Germany", servers[0].countryTitle)
        assertEquals("de1.urban-vpn.example", servers[0].host)
        assertEquals(8080, servers[0].port)
        assertEquals("sig-de-1", servers[0].signature)
    }

    @Test
    fun `pickServer prefers exact iso2 match`() {
        val servers = UrbanApi.parseServers(fixture)
        assertEquals("sig-tr-1", UrbanApi.pickServer(servers, "tr")?.signature)
        assertEquals("sig-de-1", UrbanApi.pickServer(servers, "DE")?.signature)
        assertEquals(null, UrbanApi.pickServer(servers, "XX")) // no servers parsed
        assertEquals(null, UrbanApi.pickServer(servers, "JP"))
    }

    @Test
    fun `pickServers returns all candidates for fallback rotation`() {
        val servers = UrbanApi.parseServers(fixture)
        val de = UrbanApi.pickServers(servers, "de")
        assertEquals(listOf("sig-de-1", "sig-de-2"), de.map { it.signature })
        assertTrue(UrbanApi.pickServers(servers, "JP").isEmpty())
    }

    @Test
    fun `basic auth base64 matches the standard encoding`() {
        assertEquals("dG9rZW46MQ==", UrbanHop.b64("token:1".toByteArray()))
        assertEquals("QQ==", UrbanHop.b64(byteArrayOf(65)))
        assertEquals("", UrbanHop.b64(ByteArray(0)))
    }
}
