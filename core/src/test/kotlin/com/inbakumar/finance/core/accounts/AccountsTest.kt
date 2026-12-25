package com.inbakumar.finance.core.accounts

import com.inbakumar.finance.core.accounts.PocketCredit.Spend
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AccountsTest {
    @Test fun realCardUseFromLimitsAndDuesAgainstSavings() {
        // Made-up figures: limit 1,00,000, room 40,000 → 60% used; dues 50,000 over savings 20,000.
        val r = PocketCredit.of(
            listOf(Spend(10_00_000, true)), savingsPaise = 20_000_00, cardRoomPaise = 40_000_00,
            cardLimitPaise = 1_00_000_00, cardDuePaise = 50_000_00,
        )
        assertEquals(60, r.cardUsePercent)
        assertTrue(r.reasons.contains("Card dues are more than your savings balance."))
        assertEquals(100 - 30 - 30 - 10, r.score)
    }

    @Test fun spentMoreThanCameIn() {
        val r = PocketCredit.of(listOf(Spend(5_000_00, false)), null, null, moneyInPaise = 4_000_00, spentPaise = 5_000_00)
        assertEquals(80, r.score)
        assertEquals(PocketCredit.Level.BALANCED, r.level)
    }

    @Test fun myAccountsRoundTripAndFind() {
        val a = MyAccounts().put(MyAccount("1", "Main", AccountKind.SAVINGS.name, "Bank A", "1234"))
            .put(MyAccount(MyAccounts.CASH_ID, "Cash", AccountKind.CASH.name, "Cash", openingPaise = 5_000_00, openingAtMillis = 1))
        val back = MyAccounts.fromJson(MyAccounts.toJson(a))
        assertEquals(a, back)
        assertEquals("Main", back.find("bank a", "001234")?.name)
        assertEquals(AccountKind.CASH, back.find("Cash", null)?.accountKind)
        assertNull(back.find("Bank B", "9999"))
        assertEquals(1, back.remove("1").accounts.size)
    }

    @Test fun guessKindAndCash() {
        assertEquals(AccountKind.CASH, MyAccounts.guessKind("cash", false))
        assertEquals(AccountKind.CARD, MyAccounts.guessKind("Bank Card", true))
        assertEquals(6_000_00L, CashWallet.balance(5_000_00, 2_000_00, 1_000_00))
    }

    @Test fun billsBeforeSalaryOverSavingsLeftCostScore() {
        // Made-up figures: savings 30,000, card dues 20,000, other bills 15,000 before the month ends.
        val spends = listOf(Spend(5_000_00, false))
        val base = PocketCredit.of(spends, savingsPaise = 30_000_00, cardRoomPaise = null, cardDuePaise = 20_000_00)
        val tight = PocketCredit.of(
            spends, savingsPaise = 30_000_00, cardRoomPaise = null, cardDuePaise = 20_000_00, billsDueBeforeSalaryPaise = 15_000_00,
        )
        assertEquals(base.score - 15, tight.score)
        assertTrue(tight.reasons.any { it.startsWith("Bills due before your next month starts") })
        // Bills that fit in what is left cost nothing.
        val fine = PocketCredit.of(
            spends, savingsPaise = 30_000_00, cardRoomPaise = null, cardDuePaise = 20_000_00, billsDueBeforeSalaryPaise = 5_000_00,
        )
        assertEquals(base.score, fine.score)
    }

    @Test fun threeDigitLoanAccountsMatchTheirEntries() {
        val loan = MyAccount("l", "Home loan", kind = AccountKind.LOAN.name, bank = "Bank", last4 = "321")
        val mine = MyAccounts(listOf(loan))
        assertEquals(loan, mine.find("Bank", "321"))
        assertEquals(loan, mine.find("Bank", "9321"))
        assertNull(mine.find("Bank", "2468"))
        assertTrue(MyAccounts.sameDigits("XX321", "4321"))
        assertEquals(false, MyAccounts.sameDigits("17", "321"))
    }
}
