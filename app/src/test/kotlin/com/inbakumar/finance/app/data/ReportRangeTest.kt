package com.inbakumar.finance.app.data

import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class ReportRangeTest {
    @Test fun coversSixMonthsBeforeThroughTheEndOfTheMonth() {
        val zone = ZoneId.of("Asia/Kolkata")
        val (from, to) = reportRange(YearMonth.of(2026, 11), zone)
        assertEquals(Instant.parse("2026-04-30T18:30:00Z").toEpochMilli(), from) // 1 May 00:00 IST
        assertEquals(Instant.parse("2026-11-30T18:30:00Z").toEpochMilli(), to) // 1 Dec 00:00 IST
    }

    @Test fun crossesYears() {
        val zone = ZoneId.of("Asia/Kolkata")
        val (from, to) = reportRange(YearMonth.of(2027, 1), zone)
        assertEquals(Instant.parse("2026-06-30T18:30:00Z").toEpochMilli(), from)
        assertEquals(Instant.parse("2027-01-31T18:30:00Z").toEpochMilli(), to)
    }
}
