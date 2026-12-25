package com.inbakumar.finance.core.classify

import com.inbakumar.finance.core.classify.AutoKinds.Change
import com.inbakumar.finance.core.classify.AutoKinds.Row
import com.inbakumar.finance.core.classify.AutoKinds.State
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AutoKindsTest {
    private val day = 86_400_000L
    private val t0 = 1_780_000_000_000L
    private fun row(id: Long, last4: String?, amount: Long = 2_500_000, time: Long = t0, kind: String = "EXPENSE", merchant: String? = null, note: String? = null) =
        Row(id, "k$id", kind, amount, time, last4, merchant, note)

    @Test fun debitsOnALoanAccountAreEmis() {
        val changes = AutoKinds.plan(listOf(row(1, "321"), row(2, "2468", amount = 50_000, merchant = "Grocer")), listOf("321"), State())
        assertEquals(listOf(Change(1, "k1", "EXPENSE", "LOAN_EMI")), changes)
    }

    @Test fun threeDigitLoanMatchesFourDigitEntries() {
        assertTrue(AutoKinds.onLoan("9321", listOf("321")))
        assertTrue(AutoKinds.onLoan("XX321", listOf("321")))
        assertEquals(false, AutoKinds.onLoan("2468", listOf("321")))
    }

    @Test fun theSavingsCopyOfAnEmiBecomesATransfer() {
        val rows = listOf(
            row(1, "321"),
            row(2, "2468", time = t0 + day, merchant = "ACH D- BANK LOAN"),
            row(3, "2468", time = t0 + day, merchant = "Grocer"),
        )
        val changes = AutoKinds.plan(rows, listOf("321"), State())
        assertEquals(setOf(Change(1, "k1", "EXPENSE", "LOAN_EMI"), Change(2, "k2", "EXPENSE", "TRANSFER")), changes.toSet())
    }

    @Test fun aShopSpendOfTheSameAmountStaysASpend() {
        val rows = listOf(row(1, "321"), row(2, "2468", time = t0 + day, merchant = "Electronics Store"))
        assertEquals(listOf(Change(1, "k1", "EXPENSE", "LOAN_EMI")), AutoKinds.plan(rows, listOf("321"), State()))
    }

    @Test fun copiesOutsideThreeDaysStay() {
        val rows = listOf(row(1, "321"), row(2, "2468", time = t0 + 4 * day))
        assertEquals(listOf(Change(1, "k1", "EXPENSE", "LOAN_EMI")), AutoKinds.plan(rows, listOf("321"), State()))
    }

    @Test fun investmentsAreFound() {
        val changes = AutoKinds.plan(listOf(row(1, "2468", amount = 500_000, merchant = "BSE STAR MF")), emptyList(), State())
        assertEquals(listOf(Change(1, "k1", "EXPENSE", "INVESTED")), changes)
    }

    @Test fun lockedEntriesAreLeftAlone() {
        val changes = AutoKinds.plan(listOf(row(1, "321")), listOf("321"), State(locked = setOf("k1")))
        assertTrue(changes.isEmpty())
    }

    @Test fun turningTheLoanBackRestoresEntries() {
        val first = AutoKinds.plan(listOf(row(1, "321"), row(2, "2468", time = t0, merchant = "EMI")), listOf("321"), State())
        val state = AutoKinds.after(State(), first)
        assertEquals(mapOf("k1" to "EXPENSE", "k2" to "EXPENSE"), state.originals)
        val now = listOf(row(1, "321", kind = "LOAN_EMI"), row(2, "2468", kind = "TRANSFER", merchant = "EMI"))
        val back = AutoKinds.plan(now, emptyList(), state)
        assertEquals(setOf(Change(1, "k1", "LOAN_EMI", "EXPENSE"), Change(2, "k2", "TRANSFER", "EXPENSE")), back.toSet())
        assertTrue(AutoKinds.after(state, back).originals.isEmpty())
    }

    @Test fun runningTwiceChangesNothing() {
        val rows = listOf(row(1, "321"))
        val state = AutoKinds.after(State(), AutoKinds.plan(rows, listOf("321"), State()))
        assertTrue(AutoKinds.plan(listOf(row(1, "321", kind = "LOAN_EMI")), listOf("321"), state).isEmpty())
    }

    @Test fun stateSurvivesItsFile() {
        val s = State(mapOf("k5" to "EXPENSE"), setOf("k9"))
        assertEquals(s, State.fromJson(State.toJson(s)))
        assertEquals(State(), State.fromJson(null))
    }
}
