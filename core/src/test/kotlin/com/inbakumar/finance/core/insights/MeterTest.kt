package com.inbakumar.finance.core.insights

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MeterTest {
    @Test fun surplusAddsUpOnScreen() {
        // Paise that made 0.5.0 show ₹12,436 from ₹94,260 and ₹81,823.
        val m = MeterFigures.of(94_260_40, 81_823_49)
        assertEquals(94_260_00, m.inPaise)
        assertEquals(81_823_00, m.outPaise)
        assertEquals(12_437_00, m.surplusPaise)
        assertEquals(87, m.percentSpent)
    }

    @Test fun deficitAndNoMoneyIn() {
        assertEquals(-5_000_00, MeterFigures.of(10_000_00, 15_000_00).surplusPaise)
        assertNull(MeterFigures.of(0, 500_00).percentSpent)
    }
}
