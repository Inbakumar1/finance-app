package com.inbakumar.finance.core.insights

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class InsightsTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(date: String, rupees: Long, category: String = "Food") =
        SpendPoint(LocalDate.parse(date).atTime(12, 0).atZone(zone).toInstant().toEpochMilli(), rupees * 100, category)

    @Test fun monthlyTotalsFillGapsOldestFirst() {
        val totals = Insights.monthlyTotals(
            listOf(at("2026-10-03", 100), at("2026-10-20", 50), at("2026-12-01", 70), at("2026-05-01", 999)),
            YearMonth.of(2026, 12), 3, zone,
        )
        assertEquals(listOf(YearMonth.of(2026, 10), YearMonth.of(2026, 11), YearMonth.of(2026, 12)), totals.map { it.month })
        assertEquals(listOf(15_000L, 0L, 7_000L), totals.map { it.totalPaise })
    }

    @Test fun monthStartsAtLocalMidnight() {
        // 30 Nov 23:30 IST is still November even though it is 30 Nov 18:00 UTC.
        val lateNov = LocalDate.parse("2026-11-30").atTime(23, 30).atZone(zone).toInstant().toEpochMilli()
        val totals = Insights.monthlyTotals(listOf(SpendPoint(lateNov, 100, "x")), YearMonth.of(2026, 12), 2, zone)
        assertEquals(100L, totals[0].totalPaise)
        assertEquals(0L, totals[1].totalPaise)
    }

    @Test fun averageSkipsCurrentAndEmptyMonths() {
        val totals = listOf(
            MonthTotal(YearMonth.of(2026, 9), 0),
            MonthTotal(YearMonth.of(2026, 10), 300),
            MonthTotal(YearMonth.of(2026, 11), 100),
            MonthTotal(YearMonth.of(2026, 12), 5_000),
        )
        assertEquals(200L, Insights.averageOfCompleteMonths(totals, YearMonth.of(2026, 12)))
        assertEquals(0L, Insights.averageOfCompleteMonths(totals.take(1), YearMonth.of(2026, 12)))
    }

    @Test fun percentRoundsAndNeedsABase() {
        assertEquals(57, Insights.percentOf(82_289, 144_857))
        assertNull(Insights.percentOf(10, 0))
    }

    @Test fun safePerDayCountsToday() {
        // 19 Dec: 13 days left including today.
        assertEquals(1_000L, Insights.safePerDay(20_000, 7_000, LocalDate.of(2026, 12, 19)))
        assertEquals(0L, Insights.safePerDay(5_000, 7_000, LocalDate.of(2026, 12, 19)))
        assertEquals(500L, Insights.safePerDay(1_000, 500, LocalDate.of(2026, 12, 31)))
    }

    @Test fun smallSlicesJoinOther() {
        val s = Insights.slices(mapOf("Food" to 600L, "Fuel" to 300L, "Tea" to 10L, "Gifts" to 90L, "None" to 0L), maxSlices = 3)
        assertEquals(listOf("Food", "Fuel", Insights.OTHER), s.map { it.category })
        assertEquals(listOf(600L, 300L, 100L), s.map { it.totalPaise })
        assertEquals(listOf(60, 30, 10), s.map { it.percent })
        assertEquals(emptyList<Slice>(), Insights.slices(emptyMap()))
    }

    @Test fun `average takes only the chosen number of complete months`() {
        val dec = java.time.YearMonth.of(2026, 12)
        val totals = (12 downTo 0).map { MonthTotal(dec.minusMonths(it.toLong()), (it + 1) * 100L) }
        // Sep, Oct, Nov: 400, 300, 200
        assertEquals(300L, Insights.averageOfLast(totals, dec, 3))
        assertEquals(450L, Insights.averageOfLast(totals, dec, 6))
    }
}
