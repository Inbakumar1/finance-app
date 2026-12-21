package com.inbakumar.finance.core.insights

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

/** Made-up figures only. */
class MonthInsightsTest {
    @Test fun allLinesWithBudgetAfterTenDays() {
        val lines = MonthInsights.build(
            spentPaise = 50_000_00, monthlyBudgetPaise = 80_000_00, averagePaise = 90_000_00, lastMonthPaise = 93_000_00,
            topCategory = "Food" to 20_000_00, exceptionalPaise = 10_000_00, today = LocalDate.of(2026, 12, 15),
        )
        assertEquals(InsightLine.Kind.entries.toList(), lines.map { it.kind })
        assertEquals("₹30,000 of your ₹80,000 budget is left, about ₹1,764 a day for 17 days.", lines[0].text)
        // 50,000 over 15 of 31 days: about 1,03,333 by month end, above the 80,000 budget.
        assertEquals(InsightLine.Tone.WARN, lines[1].tone)
        assertTrue(lines[1].text.startsWith("At this pace the month ends near ₹1,03,333"), lines[1].text)
        assertEquals("Food is the biggest share: ₹20,000, 40% of the month.", lines[2].text)
        assertEquals("Last month was ₹93,000. By this day it would have been about ₹45,000, so you're ₹5,000 ahead of it.", lines[4].text)
    }

    @Test fun noProjectionBeforeTenDaysAndNoBudgetLineWithoutBudget() {
        val lines = MonthInsights.build(10_000_00, null, 0, null, null, 0, LocalDate.of(2026, 12, 5))
        assertTrue(lines.isEmpty())
    }

    @Test fun overBudgetWarns() {
        val line = MonthInsights.build(90_000_00, 80_000_00, 0, null, null, 0, LocalDate.of(2026, 12, 5)).single()
        assertEquals("₹10,000 over your ₹80,000 budget.", line.text)
        assertEquals(InsightLine.Tone.WARN, line.tone)
    }

    @Test fun rupeesIndianGrouping() {
        assertEquals("₹999", MonthInsights.rupees(999_00))
        assertEquals("₹1,23,456", MonthInsights.rupees(123_456_00))
    }
}
