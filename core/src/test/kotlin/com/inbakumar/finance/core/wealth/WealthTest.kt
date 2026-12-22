package com.inbakumar.finance.core.wealth

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

/** Made-up loans, policies and amounts. */
class WealthTest {
    // ₹1,00,000 over 12 months at 12% a year: the EMI is ₹8,884.88.
    private val loan = Loan("l", "Test loan", 1_00_000_00, 12.0, 8_884_88, LocalDate.of(2026, 1, 5).toEpochDay(), 12)

    @Test fun aLoanHalfPaidShowsWhatIsLeft() {
        val s = LoanMath.status(loan, LocalDate.of(2026, 6, 10))
        assertEquals(6, s.paidEmis)
        assertEquals(6, s.monthsLeft)
        assertTrue(s.outstandingPaise in 51_400_00..51_600_00, "outstanding ${s.outstandingPaise}")
        assertTrue(s.interestPaidPaise in 4_700_00..4_900_00, "interest ${s.interestPaidPaise}")
        assertEquals(LocalDate.of(2026, 12, 5), s.payoffDate)
    }

    @Test fun aLoanIsZeroOnceEveryEmiIsPaidAndUntouchedBeforeTheFirst() {
        assertEquals(0L, LoanMath.status(loan, LocalDate.of(2027, 3, 1)).outstandingPaise)
        assertEquals(1_00_000_00L, LoanMath.status(loan, LocalDate.of(2025, 12, 1)).outstandingPaise)
    }

    @Test fun netWorthCountsGoldOnceAndShowsItsShareOfTheEmergencyFund() {
        val w = Wealth(
            assets = listOf(
                Asset("g", "Gold", AssetKind.GOLD, 2_00_000_00, 0),
                Asset("f", "Deposit", AssetKind.DEPOSIT, 1_00_000_00, 0, emergency = true),
                Asset("p", "PF", AssetKind.PF, 3_00_000_00, 0),
            ),
            loans = listOf(loan),
        )
        val n = NetWorth.of(listOf(50_000_00), listOf(20_000_00), w, LocalDate.of(2027, 1, 1))
        assertEquals(50_000_00L + 6_00_000_00L - 20_000_00L, n.totalPaise)
        assertEquals(3_00_000_00L, n.emergencyPaise)
        assertEquals(2_00_000_00L, n.emergencyGoldPaise)
        assertEquals(6.0, n.emergencyMonths(50_000_00))
        assertNull(n.emergencyMonths(0))
    }

    @Test fun aYearlyPolicyRollsToItsNextRenewal() {
        val p = Policy("h", "Health", PolicyKind.HEALTH, 20_000_00, 12, LocalDate.of(2024, 3, 1).toEpochDay(), 5_00_000_00)
        assertEquals(LocalDate.of(2027, 3, 1), p.nextRenewal(LocalDate.of(2026, 12, 22)))
    }

    @Test fun savingsRateAndRoundTrip() {
        assertEquals(25, savingsRatePercent(1_00_000_00, 75_000_00))
        assertNull(savingsRatePercent(0, 10))
        val w = Wealth(policies = listOf(Policy("t", "Term", PolicyKind.TERM, 1, 12, 0, 2, decided = true)))
        assertEquals(w, Wealth.fromJson(Wealth.toJson(w)))
        assertEquals(Wealth(), Wealth.fromJson("bad"))
    }
}
