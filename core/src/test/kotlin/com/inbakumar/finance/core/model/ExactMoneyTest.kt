package com.inbakumar.finance.core.model

import com.inbakumar.finance.core.importer.StatementCsv
import com.inbakumar.finance.core.input.QuickEntry
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** Second audit Y5 and Y7: one exact parser; huge or odd amounts are refused, never wrapped or cut. */
class ExactMoneyTest {
    @Test fun readsUsualAmounts() {
        assertEquals(123450L, Money.exactPaise("1,234.50"))
        assertEquals(123400L, Money.exactPaise("1234."))
        assertEquals(5L, Money.exactPaise("0.05"))
        assertEquals(12346L, Money.exactPaise("123.455")) // half up
        assertEquals(Money.MAX_PAISE, Money.exactPaise("1000000000"))
    }

    @Test fun refusesHugeAndOddText() {
        assertNull(Money.exactPaise("1000000000.01"))
        assertNull(Money.exactPaise("99999999999999999999"))
        assertNull(Money.exactPaise("92233720368547758.07"))
        assertNull(Money.exactPaise("1e5"))
        assertNull(Money.exactPaise("-5"))
        assertNull(Money.exactPaise(""))
        assertNull(Money.exactPaise("12.3.4"))
    }

    @Test fun multiplyStopsAtTheLimit() {
        assertEquals(500_000L, Money.timesOrNull(500, 1000))
        assertNull(Money.timesOrNull(Long.MAX_VALUE / 10, 1000))
    }

    @Test fun quickEntryRefusesAHugeAmount() {
        assertNull(QuickEntry.parse("spent 99999999999999999k on books"))
        assertEquals(50_000L, QuickEntry.parse("spent 500 on books")?.amountPaise)
    }

    @Test fun statementCsvSkipsOutOfRangeValues() {
        assertNull(StatementCsv.paise("92233720368547758.08"))
        assertEquals(-123450L, StatementCsv.paise("-1,234.50"))
        assertEquals(123450L, StatementCsv.paise("1,234.50 Cr"))
    }
}
