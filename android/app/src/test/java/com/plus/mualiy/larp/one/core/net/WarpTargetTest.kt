package com.plus.mualiy.larp.one.core.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.Inet4Address

/** 2.2: WARP has exactly one destination — the public anycast name. */
class WarpTargetTest {

    @Test
    fun `warp always dials the engage anycast name`() {
        assertEquals("engage.cloudflareclient.com", WarpTarget.HOST)
        assertEquals(2408, WarpTarget.WG_PORT)
        assertEquals(443, WarpTarget.MASQUE_PORT)
        assertEquals("engage.cloudflareclient.com:2408", WarpTarget.label())
    }

    @Test
    fun `resolution never returns an empty plan`() {
        // Either DNS answers, or the documented anycast IPv4 fallback is used;
        // the service must never end up with "nothing to dial".
        assertTrue(WarpTarget.resolve().isNotEmpty())
    }

    @Test
    fun `ipv4Only returns only IPv4 socket addresses`() {
        val targets = WarpTarget.udpTargets(ipv4Only = true)
        assertTrue(targets.isNotEmpty())
        assertTrue(targets.all { it.address is Inet4Address })
    }
}
