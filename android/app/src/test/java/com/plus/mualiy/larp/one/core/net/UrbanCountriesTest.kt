package com.plus.mualiy.larp.one.core.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrbanCountriesTest {

    @Test
    fun `country count is fixed at exactly 82`() {
        assertEquals(82, UrbanCountries.ALL.size)
    }

    @Test
    fun `iso2 codes are unique and well formed`() {
        val codes = UrbanCountries.ALL.map { it.iso2 }
        assertEquals(codes.size, codes.toSet().size)
        assertTrue(codes.all { it.length == 2 && it.all(Char::isLetter) })
        assertTrue(codes.all { it == it.uppercase() })
    }

    @Test
    fun `lookup by iso works case-insensitively`() {
        assertNotNull(UrbanCountries.byIso("de"))
        assertEquals("Germany", UrbanCountries.byIso("de")?.name)
        assertEquals("Türkiye", UrbanCountries.byIso("TR")?.name)
        assertEquals("United States", UrbanCountries.byIso("US")?.name)
    }

    @Test
    fun `core chain targets are present`() {
        for (code in listOf("DE", "TR", "US", "GB", "NL", "FR", "JP", "KG", "PR")) {
            assertNotNull("missing $code", UrbanCountries.byIso(code))
        }
    }
}
