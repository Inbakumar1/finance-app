package com.inbakumar.finance.core.bills

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

/** Made-up bills. */
class PaidCheckTest {
    private val today = LocalDate.of(2026, 12, 22)

    @Test fun paidTwoDaysLateIsFlaggedForAWhile() {
        val b = PaidCheck.Bill(1, "Card", 5_000_00, LocalDate.of(2027, 1, 5), LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 7))
        val f = PaidCheck.flags(listOf(b), emptyMap(), today).single()
        assertEquals(PaidCheck.Kind.LATE, f.kind)
        assertEquals(2L, f.days)
        assertTrue(PaidCheck.flags(listOf(b), emptyMap(), LocalDate.of(2027, 1, 25)).none { it.kind == PaidCheck.Kind.LATE })
    }

    @Test fun shortAndUnpaidPastTheDueDate() {
        val short = PaidCheck.Bill(2, "Card", 5_000_00, LocalDate.of(2026, 12, 20), null, null)
        val none = PaidCheck.Bill(3, "Phone", 500_00, LocalDate.of(2026, 12, 18), null, null)
        val notYet = PaidCheck.Bill(4, "Rent", 1_000_00, LocalDate.of(2026, 12, 25), null, null)
        val flags = PaidCheck.flags(listOf(short, none, notYet), mapOf(2L to 1_000_00L), today)
        assertEquals(listOf(PaidCheck.Kind.SHORT, PaidCheck.Kind.UNPAID), flags.map { it.kind })
        assertEquals(1_000_00L, flags[0].paidPaise)
    }
}
