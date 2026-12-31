package com.inbakumar.finance.core.bills

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BillHistoryTest {
    @Test
    fun keepsTheLastSixAndFlagsAHike() {
        var p = emptyList<BillHistory.Point>()
        (1L..8L).forEach { p = BillHistory.record(p, it * 30, 100_000) }
        assertEquals(6, p.size)
        assertEquals(90L, p.first().dueEpochDay)
        assertNull(BillHistory.hikePercent(p))
        p = BillHistory.record(p, 270, 130_000)
        assertEquals(30, BillHistory.hikePercent(p))
        p = BillHistory.record(p, 270, 110_000)
        assertNull(BillHistory.hikePercent(p))
        assertEquals(p, BillHistory.fromJson(BillHistory.toJson(mapOf("k" to p)))["k"])
        assertNull(BillHistory.hikePercent(listOf(BillHistory.Point(1, 100), BillHistory.Point(2, 900))))
    }
}
