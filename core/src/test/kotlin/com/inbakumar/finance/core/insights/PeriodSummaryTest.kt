package com.inbakumar.finance.core.insights

import com.inbakumar.finance.core.insights.PeriodSummary.Entry
import com.inbakumar.finance.core.insights.PeriodSummary.Kind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneId

/** Made-up entries only. */
class PeriodSummaryTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 12, 15)
    private fun at(d: LocalDate) = d.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
    private fun spend(d: LocalDate, rupees: Long, cat: String, reg: String? = "REGULAR", shop: String? = "Shop") =
        Entry(at(d), rupees * 100, spend = true, moneyIn = false, category = cat, regularity = reg, merchant = shop)
    private fun income(d: LocalDate, rupees: Long) = Entry(at(d), rupees * 100, spend = false, moneyIn = true, category = null, regularity = null, merchant = null)

    @Test fun fourPeriodsWithTotalsAndLines() {
        val entries = listOf(
            spend(LocalDate.of(2026, 12, 2), 3_000, "Food"),
            spend(LocalDate.of(2026, 12, 5), 7_000, "Travel", "EXCEPTIONAL", "Airline"),
            income(LocalDate.of(2026, 12, 1), 50_000),
            spend(LocalDate.of(2026, 11, 10), 5_000, "Food"),
            spend(LocalDate.of(2025, 6, 1), 12_000, "Fuel"),
        )
        val s = PeriodSummary.build(entries, today, zone)
        assertEquals(listOf(Kind.THIS_MONTH, Kind.LAST_MONTH, Kind.THIS_YEAR, Kind.LAST_YEAR), s.map { it.kind })
        val dec = s[0]
        assertEquals(10_000_00, dec.spendPaise)
        assertEquals(50_000_00, dec.moneyInPaise)
        assertEquals(7_000_00, dec.exceptionalPaise)
        assertEquals("Travel", dec.top.first().name)
        assertEquals(100, dec.changePercent) // ₹10,000 against ₹5,000 last month
        assertTrue(dec.lines.any { it.contains("kept ₹40,000 (80%)") })
        assertTrue(dec.lines.any { it.startsWith("Biggest single spend: ₹7,000 at Airline") })
        assertEquals("2026", s[2].title)
        assertEquals(15_000_00, s[2].spendPaise)
        assertEquals(12_000_00, s[3].spendPaise)
    }

    @Test fun emptyPeriodSaysSo() {
        val s = PeriodSummary.build(emptyList(), today, zone)
        assertTrue(s[0].lines.single().startsWith("No spends recorded"))
        assertTrue(PeriodSummary.asText(s).contains("This month (December 2026)"))
    }
}
