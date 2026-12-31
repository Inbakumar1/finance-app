package com.inbakumar.finance.core.suggest

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class KnownShopsTest {
    @Test
    fun wellKnownKindsOfShopGetACategory() {
        assertEquals("Food", KnownShops.categoryFor("SWIGGY LIMITED"))
        assertEquals("Fuel", KnownShops.categoryFor("Indian Oil Petrol Pump"))
        assertEquals("Groceries", KnownShops.categoryFor("blinkit"))
        assertEquals("Travel", KnownShops.categoryFor("IRCTC E-TICKET"))
        assertNull(KnownShops.categoryFor("XYZ TRADERS PVT"))
        assertNull(KnownShops.categoryFor("Olaf Design"))
    }
}
