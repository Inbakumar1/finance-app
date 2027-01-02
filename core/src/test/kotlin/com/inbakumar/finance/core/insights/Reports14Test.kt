package com.inbakumar.finance.core.insights

import com.inbakumar.finance.core.importer.Xlsx
import com.inbakumar.finance.core.importer.XlsxWriter
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.YearMonth

/** Every name and figure here is made up. */
class Reports14Test {
    private val m = YearMonth.of(2030, 3)
    private fun row(p: Long, shop: String? = null, note: String? = null, raw: String? = "SMS", acct: String? = "1111", card: Boolean = false, ref: Boolean = false, month: YearMonth = m) =
        Row(month, p, shop, "Groceries", note, raw, acct, card, ref)

    @Test fun paymentModeComesFromTheWords() {
        assertEquals(PaymentMode.AUTO, PaymentModes.of(row(100, note = "NACH debit")))
        assertEquals(PaymentMode.CARD, PaymentModes.of(row(100, card = true)))
        assertEquals(PaymentMode.UPI, PaymentModes.of(row(100, note = "UPI/123")))
        assertEquals(PaymentMode.CASH, PaymentModes.of(row(100, raw = "MANUAL", acct = null)))
    }

    @Test fun groceriesSplitIntoBulkFreshAndQuick() {
        val s = BuyingPattern.split(listOf(row(50_000, "Alpha Quick zepto"), row(40_000, "Local veg"), row(45_000, "Corner shop"), row(5_00_000, "Big store")))
        assertEquals(setOf(BuyingPattern.Kind.QUICK, BuyingPattern.Kind.FRESH, BuyingPattern.Kind.BULK), s.map { it.first }.toSet())
    }

    @Test fun aQuietMonthIsFound() {
        val rows = (1..6).flatMap { k -> List(10) { row(100, month = m.minusMonths(k.toLong() + 1)) } } + List(2) { row(100, month = m.minusMonths(1)) }
        val g = MonthGaps.find(rows, m)
        assertEquals(m.minusMonths(1), g.first().month)
    }

    @Test fun paretoWaterfallDrawdownAndReview() {
        val p = Pareto.of(listOf(row(800, "A"), row(150, "B"), row(50, "C")))
        assertEquals(80, p.first().cumulativePercent)
        val w = Waterfall.of(100_000, listOf("Food" to 40_000L, "Fuel" to 10_000L), 20_000, 10_000)
        assertEquals(20_000, w.last().paise)
        assertEquals(listOf(0, 0, -50, 0), Drawdown.of(listOf(100, 200, 100, 300)))
        val r = MonthReview.of(mapOf("Dining" to 6_000_00), mapOf("Dining" to 6_000_00), 10, 30, 500_00, "Use card B for dining", 0)
        assertTrue(r.any { it.what.startsWith("Dining") })
        assertTrue(r.any { it.fix.contains("card B") })
    }

    @Test fun excelExportReadsBack() {
        val out = ByteArrayOutputStream()
        XlsxWriter.write(out, "Spends", listOf(listOf("Date", "Shop", "Amount"), listOf("2030-03-01", "Alpha & Co", 45.5)))
        val rows = Xlsx.rows(ByteArrayInputStream(out.toByteArray()))
        assertEquals("Alpha & Co", rows[1][1])
        assertEquals("45.5", rows[1][2])
    }
}
