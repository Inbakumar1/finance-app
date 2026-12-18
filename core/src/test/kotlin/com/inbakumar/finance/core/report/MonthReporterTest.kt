package com.inbakumar.finance.core.report

import com.inbakumar.finance.core.budget.UNCATEGORISED
import com.inbakumar.finance.core.model.Transaction
import com.inbakumar.finance.core.model.TxnKind
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class MonthReporterTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private var row = 0

    private fun spend(date: String, rupees: Long, category: String?, merchant: String?, kind: TxnKind = TxnKind.EXPENSE) =
        Transaction(
            sourceRow = row++, time = LocalDate.parse(date).atTime(12, 0).atZone(zone).toInstant(),
            amountPaise = rupees * 100, currency = "INR", kind = kind, rawType = kind.name, bank = null,
            accountLast4 = null, merchant = merchant, note = null, category = category, referenceNo = null, fromSms = true,
        )

    /** Six earlier months of steady food (₹6,000) and fuel (₹3,000) spending, June to November. */
    private fun history() = (6..11).flatMap { m ->
        val mm = "%02d".format(m)
        listOf(spend("2026-$mm-05", 4_000, "Food", "Swiggy"), spend("2026-$mm-20", 2_000, "Food", "Zomato"),
            spend("2026-$mm-10", 3_000, "Fuel", "Indian Oil"))
    }

    private val reporter = MonthReporter(zone)

    @Test fun findsTheCategoryAndMerchantBehindAnOverspend() {
        val nov = YearMonth.of(2026, 12)
        val spends = history() + listOf(
            spend("2026-12-03", 4_000, "Food", "Swiggy"), spend("2026-12-12", 5_500, "Food", "swiggy "),
            spend("2026-12-20", 2_000, "Food", "Zomato"), spend("2026-12-10", 3_000, "Fuel", "Indian Oil"),
        )
        val r = reporter.report(spends, nov, LocalDate.of(2027, 1, 2), mapOf("Food" to 6_500_00L, "Fuel" to 3_000_00L))
        assertTrue(r.isComplete)
        assertEquals(14_500_00, r.totalPaise)
        assertEquals(9_000_00, r.typicalTotalPaise)
        assertEquals(listOf("Food"), r.overruns.map { it.category })
        assertEquals(5_000_00, r.overruns.single().overByPaise)
        val food = r.rises.single()
        assertEquals(5_500_00, food.changePaise)
        assertEquals("Swiggy", food.merchants.first().merchant) // "swiggy " counts as the same place
        assertEquals(2, food.merchants.first().count)
        assertEquals(6, r.historyMonths)
    }

    @Test fun callsOutBigSpendsAtNewMerchantsAndSavings() {
        val spends = history() + listOf(
            spend("2026-12-05", 6_000, "Food", "Swiggy"),
            spend("2026-12-08", 12_000, "Shopping", "Croma"),
            spend("2026-12-09", 9_000, "Shopping", "Swiggy"), // big, but not a new merchant
        )
        val r = reporter.report(spends, YearMonth.of(2026, 12), LocalDate.of(2027, 1, 1), emptyMap())
        assertEquals(listOf("Croma"), r.oneOffs.map { it.merchant })
        assertEquals(listOf("Fuel"), r.savings.map { it.category })
        assertEquals(-3_000_00, r.savings.single().changePaise)
        assertEquals(0, r.budgetTotalPaise)
    }

    @Test fun aHalfMonthIsComparedWithTheSameDaysOfEarlierMonths() {
        val spends = history() + listOf(spend("2026-12-04", 4_000, "Food", "Swiggy"))
        val r = reporter.report(spends, YearMonth.of(2026, 12), LocalDate.of(2026, 12, 15), emptyMap())
        assertFalse(r.isComplete)
        assertEquals(15, r.throughDay)
        // Earlier months up to day 15: Swiggy ₹4,000 + fuel ₹3,000 = ₹7,000 (Zomato on the 20th left out)
        assertEquals(7_000_00, r.typicalTotalPaise)
        assertEquals(listOf("Fuel"), r.savings.map { it.category })
    }

    @Test fun ignoresNonSpendsAndPutsBlankCategoriesTogether() {
        val spends = listOf(
            spend("2026-12-02", 700, null, null), spend("2026-12-03", 800, " ", ""),
            spend("2026-12-04", 50_000, "Salary", "Employer", TxnKind.INCOME),
            spend("2026-12-05", 20_000, "Card", "Bank", TxnKind.CARD_PAYMENT),
        )
        val r = reporter.report(spends, YearMonth.of(2026, 12), LocalDate.of(2027, 1, 1), emptyMap())
        assertEquals(1_500_00, r.totalPaise)
        assertEquals(UNCATEGORISED, r.rises.single().category)
        assertEquals(UNKNOWN_MERCHANT, r.rises.single().merchants.single().merchant)
        assertEquals(0, r.historyMonths)
    }

    @Test fun refusesAFutureMonth() {
        assertThrows<IllegalArgumentException> {
            reporter.report(emptyList(), YearMonth.of(2027, 2), LocalDate.of(2026, 12, 18), emptyMap())
        }
    }
}
