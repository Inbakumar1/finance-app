package com.inbakumar.finance.core.device

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BrandGuideTest {
    @Test
    fun knownBrandsGetAGuide() {
        assertTrue(BrandGuide.of("vivo")!!.hasAutostartPage)
        assertEquals("Xiaomi, Redmi and POCO", BrandGuide.of("Xiaomi", "POCO")?.brand)
        assertFalse(BrandGuide.of("samsung")!!.hasAutostartPage)
        assertEquals("OPPO, realme and OnePlus", BrandGuide.of("OnePlus")?.brand)
    }

    @Test
    fun unknownBrandGetsNone() {
        assertNull(BrandGuide.of("SomeMaker", "Generic"))
    }
}
