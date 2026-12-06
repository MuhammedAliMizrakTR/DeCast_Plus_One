package com.plus.mualiy.larp.one.core

import com.plus.mualiy.larp.one.core.net.ColoDb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test

class ColoDbTest {

    @Test
    fun `known colos resolve to city and country`() {
        val fra = ColoDb.lookup("fra")
        assertNotNull(fra)
        assertEquals("DE", fra!!.country)
        assertEquals("Frankfurt (DE)", fra.label)

        val ist = ColoDb.lookup("IST")
        assertEquals("TR", ist!!.country)
        assertEquals("Istanbul", ist.city)
    }

    @Test
    fun `unknown colo degrades gracefully`() {
        assertNull(ColoDb.lookup("ZZZ"))
        assertNull(ColoDb.lookup(null))
        assertEquals("Unknown", ColoDb.countryName("ZZ"))
    }

    @Test
    fun `emoji flags derive from iso codes`() {
        assertEquals("🇹🇷", ColoDb.flag("TR"))
        assertEquals("🇩🇪", ColoDb.flag("de"))
        assertEquals("🌍", ColoDb.flag(null))
        assertEquals("🌍", ColoDb.flag("TOOLONG"))
    }

    @Test
    fun `trace parsing reads colo loc and warp`() {
        val (colo, loc, warp) = ColoDb.parseTrace(
            """
            fl=abc
            h=www.cloudflare.com
            ip=172.16.0.2
            colo=IST
            loc=TR
            tls=TLSv1.3
            warp=on
            """.trimIndent()
        )
        assertEquals("IST", colo)
        assertEquals("TR", loc)
        assertEquals(true, warp)

        val (c2, l2, w2) = ColoDb.parseTrace("colo=LAX\nwarp=off\nloc=US")
        assertEquals("LAX", c2)
        assertEquals("US", l2)
        assertEquals(false, w2)
    }

    @Test
    fun `country names cover the flag list`() {
        for (cc in ColoDb.COUNTRY_NAMES.keys) {
            assertEquals(2, cc.length)
            assertEquals(cc, cc.uppercase())
        }
    }
}
