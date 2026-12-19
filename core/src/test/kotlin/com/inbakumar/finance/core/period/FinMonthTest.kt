package com.inbakumar.finance.core.period

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.YearMonth

class FinMonthTest {
    @Test fun `start day 1 is the calendar month`() {
        val d = LocalDate.of(2026, 12, 19)
        assertEquals(YearMonth.of(2026, 12), FinMonth.of(d, 1))
        assertEquals(31, FinMonth.length(YearMonth.of(2026, 12), 1))
        assertEquals(19, FinMonth.dayIndex(d, 1))
        assertEquals(13, FinMonth.daysLeft(d, 1))
        assertNull(FinMonth.rangeLabel(YearMonth.of(2026, 12), 1))
    }

    @Test fun `salary-day month runs from the start day to the day before the next`() {
        assertEquals(YearMonth.of(2026, 11), FinMonth.of(LocalDate.of(2026, 12, 24), 25))
        assertEquals(YearMonth.of(2026, 12), FinMonth.of(LocalDate.of(2026, 12, 25), 25))
        assertEquals(YearMonth.of(2026, 12), FinMonth.of(LocalDate.of(2027, 1, 24), 25))
        assertEquals(31, FinMonth.length(YearMonth.of(2026, 12), 25))
        assertEquals(1, FinMonth.dayIndex(LocalDate.of(2026, 12, 25), 25))
        assertEquals("25 Dec – 24 Jan", FinMonth.rangeLabel(YearMonth.of(2026, 12), 25))
    }

    @Test fun `start day is kept between 1 and 28`() {
        assertEquals(LocalDate.of(2027, 2, 28), FinMonth.start(YearMonth.of(2027, 2), 31))
        assertEquals(LocalDate.of(2027, 2, 1), FinMonth.start(YearMonth.of(2027, 2), 0))
    }
}
