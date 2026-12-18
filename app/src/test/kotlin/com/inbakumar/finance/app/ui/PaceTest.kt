package com.inbakumar.finance.app.ui

import com.inbakumar.finance.core.report.MonthReport
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PaceTest {
    private fun report(total: Long, typical: Long, history: Int = 6, complete: Boolean = false, day: Int = 18) = MonthReport(
        month = YearMonth.of(2026, 12), isComplete = complete, throughDay = day, totalPaise = total,
        typicalTotalPaise = typical, budgetTotalPaise = 0, overruns = emptyList(), rises = emptyList(),
        savings = emptyList(), oneOffs = emptyList(), historyMonths = history,
    )

    @Test fun lessThanUsual() =
        assertEquals(Pace("₹3,200 less than your usual by the 18th", true), paceOf(report(40_000_00, 43_200_00)))

    @Test fun moreThanUsual() =
        assertEquals(Pace("₹1,500 more than your usual by the 2nd", false), paceOf(report(11_500_00, 10_000_00, day = 2)))

    @Test fun withinTwoPercentIsAboutUsual() =
        assertEquals(Pace("About your usual by the 21st", null), paceOf(report(10_100_00, 10_000_00, day = 21)))

    @Test fun noLineWithoutThreeMonthsOfHistoryOrForAFinishedMonth() {
        assertNull(paceOf(report(1, 2, history = 2)))
        assertNull(paceOf(report(1, 2, complete = true)))
    }

    @Test fun ordinals() = assertEquals(
        listOf("1st", "2nd", "3rd", "4th", "11th", "12th", "13th", "21st", "22nd", "23rd", "31st"),
        listOf(1, 2, 3, 4, 11, 12, 13, 21, 22, 23, 31).map(::ordinal),
    )
}
