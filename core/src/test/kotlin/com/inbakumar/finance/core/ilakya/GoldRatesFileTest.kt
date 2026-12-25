package com.inbakumar.finance.core.ilakya

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.LocalDate

class GoldRatesFileTest {
    @Test fun readsTheDaysGoldRates() {
        val f = IlakyaFiles.parseInbox(
            """{"emails":[],"goldRates":{"date":"2026-12-25","source":"Test source","perGram24k":8000.5,"perGram22k":7350,"perGram18k":6000}}""",
        )
        val g = f.goldRates!!
        assertEquals(LocalDate.of(2026, 12, 25).toEpochDay(), g.epochDay)
        assertEquals(800_050, g.rate24Paise)
        assertEquals(735_000, g.rate22Paise)
        assertEquals(600_000, g.rate18Paise)
        assertEquals("Test source", g.source)
    }

    @Test fun leavesOutMissingOrSillyRates() {
        assertNull(IlakyaFiles.parseInbox("""{"emails":[]}""").goldRates)
        assertNull(IlakyaFiles.parseInbox("""{"goldRates":{"date":"2026-12-25","perGram24k":5}}""").goldRates)
        assertNull(IlakyaFiles.parseInbox("""{"goldRates":{"date":"soon","perGram24k":8000}}""").goldRates)
    }
}
