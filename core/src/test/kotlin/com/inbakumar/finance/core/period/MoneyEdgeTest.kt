package com.inbakumar.finance.core.period

import com.inbakumar.finance.core.model.Money
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * Outside audit X10: the places money sums go wrong quietly. Month edges, leap years, the
 * early-salary rule (#110) and paise rounding.
 */
class MoneyEdgeTest {
    private val ist = ZoneId.of("Asia/Kolkata")

    @Test fun `start day 28 runs 28th to 27th across the year end`() {
        assertEquals(YearMonth.of(2026, 12), FinMonth.of(LocalDate.of(2026, 12, 28), 28))
        assertEquals(YearMonth.of(2026, 12), FinMonth.of(LocalDate.of(2027, 1, 27), 28))
        assertEquals(YearMonth.of(2027, 1), FinMonth.of(LocalDate.of(2027, 1, 28), 28))
        assertEquals(YearMonth.of(2026, 11), FinMonth.of(LocalDate.of(2026, 12, 27), 28))
    }

    @Test fun `February is short in a normal year and one day longer in a leap year`() {
        // Calendar months.
        assertEquals(28, FinMonth.length(YearMonth.of(2027, 2), 1))
        assertEquals(29, FinMonth.length(YearMonth.of(2028, 2), 1))
        // Start day 28: 28 Jan to 27 Feb, then 28 Feb to 27 Mar.
        assertEquals(31, FinMonth.length(YearMonth.of(2027, 1), 28))
        assertEquals(28, FinMonth.length(YearMonth.of(2027, 2), 28))
        assertEquals(LocalDate.of(2028, 2, 29), FinMonth.start(YearMonth.of(2028, 2), 28).plusDays(1))
        assertEquals(YearMonth.of(2028, 2), FinMonth.of(LocalDate.of(2028, 2, 29), 28))
    }

    @Test fun `period bounds join with no gap and no overlap`() {
        var month = YearMonth.of(2027, 1)
        repeat(24) {
            val (_, end) = FinMonth.bounds(month, ist, 28)
            val (nextStart, _) = FinMonth.bounds(month.plusMonths(1), ist, 28)
            assertEquals(end, nextStart, month.toString())
            month = month.plusMonths(1)
        }
    }

    @Test fun `days left counts today and never drops below one`() {
        assertEquals(1, FinMonth.daysLeft(LocalDate.of(2027, 1, 27), 28))
        assertEquals(31, FinMonth.daysLeft(LocalDate.of(2026, 12, 28), 28))
        assertEquals(1, FinMonth.daysLeft(LocalDate.of(2028, 2, 29), 1))
    }

    @Test fun `early salary counts in the month it pays for`() {
        // Month starts on the 28th; the salary came two days early, on the 26th.
        val early = LocalDate.of(2027, 1, 26)
        assertEquals(YearMonth.of(2026, 12), FinMonth.moneyInMonth(early, 28, isSalary = true, earlyDays = 0))
        assertEquals(YearMonth.of(2026, 12), FinMonth.moneyInMonth(early, 28, isSalary = true, earlyDays = 1))
        assertEquals(YearMonth.of(2027, 1), FinMonth.moneyInMonth(early, 28, isSalary = true, earlyDays = 2))
        assertEquals(YearMonth.of(2027, 1), FinMonth.moneyInMonth(early, 28, isSalary = true, earlyDays = 3))
        // Only salary moves; a refund on the same day stays.
        assertEquals(YearMonth.of(2026, 12), FinMonth.moneyInMonth(early, 28, isSalary = false, earlyDays = 3))
        // A salary on time is unchanged.
        assertEquals(YearMonth.of(2027, 1), FinMonth.moneyInMonth(LocalDate.of(2027, 1, 28), 28, true, 3))
        // Calendar months: a salary on 30 December counts in January.
        assertEquals(YearMonth.of(2027, 1), FinMonth.moneyInMonth(LocalDate.of(2026, 12, 30), 1, true, 2))
        assertEquals(YearMonth.of(2026, 12), FinMonth.moneyInMonth(LocalDate.of(2026, 12, 29), 1, true, 2))
    }

    @Test fun `paise never drift and half a rupee rounds up`() {
        assertEquals(10L, Money.parsePaise("0.1"))
        assertEquals(30L, Money.parsePaise("0.1")!! + Money.parsePaise("0.2")!!)
        assertEquals(12346L, Money.parsePaise("123.455")) // half up at the paisa
        assertEquals(-4500L, Money.parsePaise("-45.00"))
        assertEquals(12345650L, Money.parsePaise("1,23,456.50"))
        assertNull(Money.parsePaise(""))
        assertNull(Money.parsePaise("12a"))
        assertEquals(12400L, Money.roundToRupee(12350))
        assertEquals(12300L, Money.roundToRupee(12349))
        assertEquals(-12300L, Money.roundToRupee(-12350)) // -123.50 rounds towards the larger value
        assertEquals("₹0.00", Money.format(0))
        assertEquals("-₹1,23,456.50", Money.format(-12345650))
        assertEquals("₹1,00,00,000.00", Money.format(1_000_000_000))
    }

    @Test fun `a month is named after the calendar month holding most of its days`() {
        // #121: 26 Nov to 25 Dec is December; 5 Dec to 4 Jan stays December; the 1st changes nothing.
        assertEquals(YearMonth.of(2026, 12), FinMonth.nameMonth(YearMonth.of(2026, 11), 26))
        assertEquals(YearMonth.of(2026, 12), FinMonth.nameMonth(YearMonth.of(2026, 12), 5))
        assertEquals(YearMonth.of(2026, 12), FinMonth.nameMonth(YearMonth.of(2026, 12), 1))
        assertEquals(YearMonth.of(2027, 1), FinMonth.nameMonth(YearMonth.of(2026, 12), 26))
        // 16 Nov to 15 Dec: 15 days each side, so it keeps the month it starts in.
        assertEquals(YearMonth.of(2026, 11), FinMonth.nameMonth(YearMonth.of(2026, 11), 16))
    }
}
