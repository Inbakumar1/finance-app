package com.inbakumar.finance.core.bills

import com.inbakumar.finance.core.model.BillNotice
import java.time.LocalDate
import java.time.ZoneId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BillPlannerTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private var row = 0
    private val today = LocalDate.of(2026, 12, 18)

    private fun notice(due: String, rupees: Long, paid: Boolean, type: String = "CREDIT CARD", bank: String = "HDFC", last4: String = "1234") =
        BillNotice(
            sourceRow = row++, billType = type, bank = bank, accountLast4 = last4, amountPaise = rupees * 100,
            due = LocalDate.parse(due).atTime(10, 0).atZone(zone).toInstant(),
            paidAt = if (paid) LocalDate.parse(due).minusDays(1).atStartOfDay(zone).toInstant() else null,
            amountPaidPaise = null, status = if (paid) "5" else "3",
        )

    private val planner = BillPlanner(zone)

    @Test fun projectsTheNextMonthlyCardBill() {
        val b = planner.plan(listOf(
            notice("2026-09-22", 12_000, true), notice("2026-10-21", 15_000, true),
            notice("2026-11-22", 9_000, true), notice("2026-11-22", 9_000, true), // repeat SMS for one bill
        ), today).single()
        assertEquals("HDFC card bill ••1234", b.name)
        assertEquals(1, b.intervalMonths)
        assertEquals(LocalDate.of(2026, 12, 22), b.nextDue)
        assertEquals(9_000_00, b.lastAmountPaise)
        assertEquals(3, b.cycles)
    }

    @Test fun anUnpaidBillStaysDueEvenAfterItsDate() {
        val b = planner.plan(listOf(notice("2026-11-15", 500, true), notice("2026-12-15", 600, false)), today).single()
        assertEquals(LocalDate.of(2026, 12, 15), b.nextDue)
        assertFalse(b.lastPaid)
    }

    @Test fun findsQuarterlyGaps() {
        val q = planner.plan(listOf(
            notice("2026-03-10", 2_000, true, "POLICY", "LIC", "9876"),
            notice("2026-06-10", 2_000, true, "POLICY", "LIC", "9876"),
            notice("2026-09-10", 2_000, true, "POLICY", "LIC", "9876"),
        ), today).single()
        assertEquals(3, q.intervalMonths)
        assertEquals(LocalDate.of(2027, 3, 10), q.nextDue) // 10 Dec has passed and was never billed
        assertEquals("LIC policy premium ••9876", q.name)
    }

    @Test fun dropsOneOffsAndClosedAccounts() {
        val bills = planner.plan(listOf(
            notice("2026-12-01", 1_000, true, "DTH BILL", "Tata Play", "5555"), // only one bill
            notice("2026-02-05", 1_000, true, last4 = "1111"), notice("2026-03-05", 1_000, true, last4 = "1111"), // stopped in March
        ), today)
        assertTrue(bills.isEmpty())
    }

    @Test fun keepsTheMonthEndForShortMonths() {
        assertEquals(LocalDate.of(2027, 2, 28), BillPlanner.advance(LocalDate.of(2027, 1, 31), 1, 31))
        assertEquals(LocalDate.of(2027, 3, 31), BillPlanner.advance(LocalDate.of(2027, 2, 28), 1, 31))
    }

    @Test fun remindsFiveDaysTwoDaysAndOnTheDay() {
        val due = LocalDate.of(2026, 12, 22)
        assertNull(billReminderStep(LocalDate.of(2026, 12, 16), due))
        assertEquals(5, billReminderStep(LocalDate.of(2026, 12, 17), due))
        assertEquals(5, billReminderStep(LocalDate.of(2026, 12, 19), due))
        assertEquals(2, billReminderStep(LocalDate.of(2026, 12, 20), due))
        assertEquals(0, billReminderStep(due, due))
        assertEquals(0, billReminderStep(LocalDate.of(2026, 12, 25), due))
    }

    @Test fun namesBillsWithoutABankOrDigits() {
        assertEquals("Mobile bill", BillPlanner.nameOf(notice("2026-12-01", 100, true, "MOBILE BILL", " ", "Jio")))
    }
}
