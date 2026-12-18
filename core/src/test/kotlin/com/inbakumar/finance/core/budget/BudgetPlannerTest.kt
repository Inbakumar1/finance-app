package com.inbakumar.finance.core.budget

import com.inbakumar.finance.core.model.Transaction
import com.inbakumar.finance.core.model.TxnKind
import java.time.LocalDate
import java.time.ZoneId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BudgetPlannerTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 12, 18)

    private fun spend(date: String, rupees: Long, category: String?, kind: TxnKind = TxnKind.EXPENSE) = Transaction(
        sourceRow = 0,
        time = LocalDate.parse(date).atTime(12, 0).atZone(zone).toInstant(),
        amountPaise = rupees * 100,
        currency = "INR",
        kind = kind,
        rawType = kind.name,
        bank = null, accountLast4 = null, merchant = null, note = null,
        category = category, referenceNo = null, fromSms = false,
    )

    @Test fun medianOfSixCompleteMonthsRoundedUp() {
        val spends = listOf(
            spend("2026-06-10", 4_000, "Groceries"),
            spend("2026-07-10", 4_200, "Groceries"),
            spend("2026-08-10", 3_900, "Groceries"),
            spend("2026-09-10", 4_100, "Groceries"),
            spend("2026-10-10", 4_300, "Groceries"),
            spend("2026-11-10", 20_000, "Groceries"), // a one-off big month
            spend("2026-12-05", 9_999, "Groceries"), // current month: ignored
        )
        val s = BudgetPlanner(zone).suggest(spends, today).single()
        assertEquals("Groceries", s.category)
        assertEquals(415_000, s.medianPaise) // (4,100 + 4,200) / 2
        assertEquals(4_500_00, s.monthlyPaise) // rounded up to the next ₹500
        assertEquals(6, s.monthsWithSpend)
        assertEquals(20_000_00, s.highestPaise)
    }

    @Test fun oneOffCategoriesAreLeftOut() {
        val spends = listOf(spend("2026-08-01", 60_000, "Electronics"), spend("2026-11-01", 500, "Electronics"))
        assertTrue(BudgetPlanner(zone).suggest(spends, today).isEmpty())
    }

    @Test fun blankCategoryAndNonSpendsHandled() {
        val spends = (6..11).map { spend("2026-%02d-15".format(it), 1_000, "  ") } +
            (6..11).map { spend("2026-%02d-15".format(it), 50_000, "Salary", TxnKind.INCOME) }
        val s = BudgetPlanner(zone).suggest(spends, today).single()
        assertEquals(UNCATEGORISED, s.category)
        assertEquals(1_000_00, s.monthlyPaise)
    }

    @Test fun alertSteps() {
        assertNull(alertLevel(6_999, 10_000))
        assertEquals(70, alertLevel(7_000, 10_000))
        assertEquals(90, alertLevel(9_500, 10_000))
        assertEquals(100, alertLevel(12_000, 10_000))
        assertNull(alertLevel(100, 0))
    }
}
