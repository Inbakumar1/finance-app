package com.inbakumar.finance.core.classify

import com.inbakumar.finance.core.classify.MoneyInCheck.Row
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Synthetic rows only: made-up accounts and amounts. */
class MoneyInCheckTest {
    private val hour = 3_600_000L

    @Test fun creditNextToTransferOutIsATransfer() {
        val rows = listOf(
            Row(1, 10 * hour, 1_500_000, "TRANSFER", "1111"),
            Row(2, 11 * hour, 1_500_000, "INCOME", "2222"),
            Row(3, 12 * hour, 1_500_000, "INCOME", "2222"),
        )
        val changes = MoneyInCheck.check(rows, ownLast4 = setOf("1111", "2222"), cardLast4 = emptySet())
        assertEquals(listOf(2L), changes.map { it.id })
        assertEquals("TRANSFER", changes.single().newKind)
    }

    @Test fun creditToACardIsACardPayment() {
        val rows = listOf(Row(1, hour, 500_000, "INCOME", "XX9999"))
        val changes = MoneyInCheck.check(rows, ownLast4 = emptySet(), cardLast4 = setOf("9999"))
        assertEquals("CARD_PAYMENT", changes.single().newKind)
    }

    @Test fun quickMoveBetweenOwnAccountsChangesBothSides() {
        val rows = listOf(
            Row(1, hour, 200_000, "EXPENSE", "1111"),
            Row(2, hour + 5 * 60_000, 200_000, "INCOME", "2222"),
        )
        val changes = MoneyInCheck.check(rows, ownLast4 = setOf("1111", "2222"), cardLast4 = emptySet())
        assertEquals(setOf(1L, 2L), changes.map { it.id }.toSet())
    }

    @Test fun salaryAndRepaymentsStayMoneyIn() {
        val rows = listOf(
            Row(1, hour, 200_000, "EXPENSE", "1111"),
            // Same amount back from a friend an hour later: not a transfer.
            Row(2, 2 * hour, 200_000, "INCOME", "2222"),
            Row(3, 3 * hour, 9_000_000, "INCOME", "1111"),
        )
        val changes = MoneyInCheck.check(rows, ownLast4 = setOf("1111", "2222"), cardLast4 = emptySet())
        assertTrue(changes.isEmpty())
    }

    @Test fun sameAccountIsNeverItsOwnTransfer() {
        val rows = listOf(
            Row(1, hour, 100_000, "TRANSFER", "1111"),
            Row(2, hour + 60_000, 100_000, "INCOME", "1111"),
        )
        assertTrue(MoneyInCheck.check(rows, setOf("1111"), emptySet()).isEmpty())
    }
}
