package com.inbakumar.finance.core.insights

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SafeToSpendTest {
    @Test fun billsAreSetAsideFromMoneyIn() {
        val r = SafeToSpend.of(10_000_000, null, 4_000_000, 1_000_000, LocalDate.of(2026, 12, 21))!!
        assertEquals(5_000_000, r.safePaise)
        assertEquals(11, r.daysLeft)
        assertEquals(5_000_000 / 11, r.perDayPaise)
        assertEquals(4_000_000L * 31 / 21, r.forecastSpentPaise)
    }

    @Test fun budgetIsUsedWhenNoMoneyInYet() {
        val r = SafeToSpend.of(0, 6_000_000, 1_000_000, 0, LocalDate.of(2026, 12, 3))!!
        assertTrue(r.fromBudget)
        assertNull(r.forecastSpentPaise)
    }

    @Test fun nothingToMeasureAgainst() {
        assertNull(SafeToSpend.of(0, null, 1_000_000, 0, LocalDate.of(2026, 12, 3)))
    }
}
