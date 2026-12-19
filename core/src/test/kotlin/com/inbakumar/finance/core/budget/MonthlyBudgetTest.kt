package com.inbakumar.finance.core.budget

import com.inbakumar.finance.core.budget.MonthlyBudget.Change
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MonthlyBudgetTest {
    private val changes = listOf(Change(YearMonth.of(2026, 10), 1_20_000_00), Change(YearMonth.of(2026, 12), 1_28_500_00))

    @Test fun pastMonthsKeepTheirBudget() {
        assertNull(MonthlyBudget.forMonth(changes, YearMonth.of(2026, 9)))
        assertEquals(1_20_000_00, MonthlyBudget.forMonth(changes, YearMonth.of(2026, 11)))
        assertEquals(1_28_500_00, MonthlyBudget.forMonth(changes, YearMonth.of(2027, 2)))
    }

    @Test fun zeroMeansNoBudget() {
        assertNull(MonthlyBudget.forMonth(changes + Change(YearMonth.of(2027, 1), 0), YearMonth.of(2027, 1)))
    }

    @Test fun daysLeftCountsToday() {
        assertEquals(13, MonthlyBudget.daysLeft(YearMonth.of(2026, 12), 19))
        assertEquals(1, MonthlyBudget.daysLeft(YearMonth.of(2026, 12), 31))
    }
}
