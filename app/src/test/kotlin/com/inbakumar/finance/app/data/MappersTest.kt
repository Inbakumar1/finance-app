package com.inbakumar.finance.app.data

import com.inbakumar.finance.core.model.Transaction
import com.inbakumar.finance.core.model.TxnKind
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MappersTest {
    private val sample = Transaction(
        sourceRow = 7,
        time = Instant.parse("2026-12-05T04:30:00Z"),
        amountPaise = 123_45,
        currency = "INR",
        kind = TxnKind.EXPENSE,
        rawType = "Expense",
        bank = "TESTBANK",
        accountLast4 = "4444",
        merchant = "Test Grocer",
        note = null,
        category = "Groceries",
        referenceNo = "REF1",
        fromSms = true,
    )

    @Test fun transactionRoundTrips() {
        val entity = sample.toEntity(ORIGIN_IMPORT)
        assertEquals(ORIGIN_IMPORT, entity.origin)
        assertEquals("EXPENSE", entity.kind)
        assertEquals(sample, entity.toModel())
    }

    @Test fun neverStoresMoreThanFourAccountCharacters() {
        val entity = sample.copy(accountLast4 = "1111222233334444").toEntity(ORIGIN_IMPORT)
        assertEquals("4444", entity.accountLast4)
    }

    @Test fun unknownKindReadsAsOther() {
        val entity = sample.toEntity(ORIGIN_IMPORT).copy(kind = "SOMETHING_NEW")
        assertEquals(TxnKind.OTHER, entity.toModel().kind)
    }

    @Test fun spendKindsMatchCoreModel() {
        assertEquals(setOf("EXPENSE", "BILL", "WALLET_EXPENSE"), SPEND_KINDS.toSet())
    }

    @Test fun monthRangeUsesIndianTime() {
        val zone = ZoneId.of("Asia/Kolkata")
        // 31 Dec 2026, 20:00 UTC is already 1 Jan 2027 in India.
        val (from, to) = monthRange(Instant.parse("2026-12-31T20:00:00Z"), zone)
        assertEquals(Instant.parse("2026-12-31T18:30:00Z").toEpochMilli(), from)
        assertEquals(Instant.parse("2027-01-31T18:30:00Z").toEpochMilli(), to)
        assertTrue(from < to)
    }
}

class LinkDuplicatePairsTest {
    private fun txn(row: Int) = Transaction(
        sourceRow = row, time = Instant.parse("2026-12-05T04:30:00Z"), amountPaise = 500_00, currency = "INR",
        kind = TxnKind.EXPENSE, rawType = "Expense", bank = "TESTBANK", accountLast4 = "4444",
        merchant = null, note = null, category = null, referenceNo = null, fromSms = true,
    )

    @Test fun pairsPointAtSavedIds() {
        val pairs = listOf(
            com.inbakumar.finance.core.dedupe.DuplicateDetector.Pair(txn(3), txn(4), certain = true),
            com.inbakumar.finance.core.dedupe.DuplicateDetector.Pair(txn(5), txn(9), certain = false),
        )
        val linked = linkDuplicatePairs(pairs, mapOf(3 to 30L, 4 to 40L, 5 to 50L), ORIGIN_IMPORT)
        // Row 9 was never saved, so the second pair is dropped.
        assertEquals(1, linked.size)
        assertEquals(30L, linked[0].firstId)
        assertEquals(40L, linked[0].secondId)
        assertTrue(linked[0].certain)
        assertEquals(DECISION_PENDING, linked[0].decision)
    }
}
