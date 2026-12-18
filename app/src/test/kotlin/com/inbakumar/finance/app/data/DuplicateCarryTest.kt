package com.inbakumar.finance.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** A re-import must not throw away Don's duplicate calls. Synthetic rows only. */
class DuplicateCarryTest {
    private fun spend(id: Long, row: Int, time: Long, paise: Long, ref: String? = null) = TransactionEntity(
        id = id, sourceRow = row, timeMillis = time, amountPaise = paise, currency = "INR", kind = "EXPENSE",
        rawType = "EXPENSE", bank = "TESTBANK", accountLast4 = "0000", merchant = "Sample Store", note = null,
        category = "Food", referenceNo = ref, fromSms = true, origin = ORIGIN_IMPORT,
    )

    @Test fun decisionFollowsTheSameSpendsAfterReimport() {
        // Old import: ids 1 and 2, decided "same".
        val old = DuplicatePairWithSpends(
            DuplicatePairEntity(id = 9, firstId = 1, secondId = 2, certain = false, decision = DECISION_SAME,
                decidedAtMillis = 500, origin = ORIGIN_IMPORT),
            spend(1, 10, 1_000, 25_000), spend(2, 11, 1_060, 25_000),
        )
        val carried = carriedDecisions(listOf(old))
        // New import: same spends, new ids and row numbers, plus an unrelated new pair.
        val byId = listOf(spend(40, 30, 1_000, 25_000), spend(41, 31, 1_060, 25_000),
            spend(42, 32, 9_000, 7_500), spend(43, 33, 9_030, 7_500)).associateBy { it.id }
        val pairs = listOf(
            DuplicatePairEntity(firstId = 40, secondId = 41, certain = false, origin = ORIGIN_IMPORT),
            DuplicatePairEntity(firstId = 42, secondId = 43, certain = false, origin = ORIGIN_IMPORT),
        )
        val out = applyCarriedDecisions(pairs, byId, carried)
        assertEquals(DECISION_SAME, out[0].decision)
        assertEquals(500L, out[0].decidedAtMillis)
        assertEquals(DECISION_PENDING, out[1].decision)
    }

    @Test fun pendingPairsAreNotCarried() {
        val pending = DuplicatePairWithSpends(
            DuplicatePairEntity(firstId = 1, secondId = 2, certain = false, origin = ORIGIN_IMPORT),
            spend(1, 1, 1, 1), spend(2, 2, 2, 1),
        )
        assertEquals(0, carriedDecisions(listOf(pending)).size)
    }
}
