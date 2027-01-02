package com.inbakumar.finance.core.cards

import com.inbakumar.finance.core.rewards.CardRules
import com.inbakumar.finance.core.rewards.Confidence
import com.inbakumar.finance.core.rewards.EarnRule
import com.inbakumar.finance.core.rewards.RewardRuleBook
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

/** Every figure, name and card number here is made up. */
class CardStatementTest {
    private val lines = listOf(
        "SAMPLE BANK CREDIT CARD STATEMENT",
        "Card Number XXXX XXXX XXXX 4321",
        "Statement Date 15/03/2030",
        "Payment Due Date 04/04/2030",
        "Total Amount Due ₹12,345.00",
        "Minimum Amount Due ₹620.00",
        "Date Transaction Details Amount",
        "02/03/2030 PAYMENT RECEIVED THANK YOU 9,000.00 Cr",
        "03/03/2030 ALPHA KIOSK MUMBAI 450.00",
        "05/03/2030 BETA FOODS ONLINE 1,234.50",
        "06/03/2030 14:22 GAMMA FUEL STATION 2,000.00",
        "06/03/2030 FUEL SURCHARGE 20.00",
        "08/03/2030 REFUND DELTA STORE 300.00 Cr",
        "10/03/2030 ANNUAL FEE 499.00",
        "10/03/2030 IGST 18% 89.82",
        "12/03/2030 LATE PAYMENT FEE 500.00",
        "12/03/2030 IGST ON LATE FEE 90.00",
        "Reward Points Summary",
        "Opening Balance 1,000 Earned 20 Redeemed 0 Closing Balance 1,020",
        "Points expiring 100 on 31/03/2030",
    )

    @Test fun aStatementGivesItsDatesDuesAndLines() {
        val s = CardStatementReader.read(lines)
        assertEquals("4321", s.last4)
        assertEquals(LocalDate.of(2030, 3, 15), s.statementDate)
        assertEquals(LocalDate.of(2030, 4, 4), s.dueDate)
        assertEquals(1_234_500L, s.totalDuePaise)
        assertEquals(62_000L, s.minimumDuePaise)
        assertEquals(3, s.purchases.size)
        assertEquals(1, s.payments.size)
        assertEquals(CardStatement.Kind.REFUND, s.lines.first { it.text.startsWith("REFUND") }.kind)
        assertEquals(setOf(CardStatement.Kind.FUEL_SURCHARGE, CardStatement.Kind.ANNUAL_FEE, CardStatement.Kind.GST, CardStatement.Kind.LATE_FEE), s.charges.map { it.kind }.toSet())
        assertEquals(20L, s.points?.earned)
        assertEquals(1020L, s.points?.closing)
        assertEquals(100L, s.points?.expiring)
        val f = s.found()
        assertEquals(4, f.size)
        assertTrue(f.all { it.card && it.last4 == "4321" })
        assertEquals(1, f.count { it.moneyIn })
    }

    private val card = CardRules(
        "sample", "Sample Card", "Sample Bank", true, Confidence.HIGH, 0.25, true, "points",
        annualFeeRupees = 499, feeWaiverSpendRupees = 100_000,
        earn = listOf(EarnRule("base", 2.0)),
    )

    @Test fun chargesThatLookWrongAreFoundWithWordsForTheBank() {
        val s = CardStatementReader.read(lines)
        val prev = CardStatement("4321", LocalDate.of(2030, 2, 15), LocalDate.of(2030, 3, 4), 900_000, 45_000, emptyList(), null, 0)
        val f = CardChecks.charges(s, prev, card, 12_000_000)
        val keys = f.map { it.key }.toSet()
        assertTrue("fee-waiver" in keys, keys.toString())
        assertTrue("late-fee-on-time" in keys, keys.toString())
        assertTrue("fuel-surcharge" in keys, keys.toString())
        assertNotNull(f.first { it.key == "fee-waiver" }.wordsToBank)
        assertTrue("paid-short" !in keys)
    }

    @Test fun rewardsBelowTheEstimateAreFlagged() {
        val s = CardStatementReader.read(lines)
        val r = CardChecks.rewards(s, card)
        assertNotNull(r)
        assertEquals("rewards-gap", r!!.key)
        assertNull(CardChecks.rewards(s.copy(points = null), card))
    }

    @Test fun lookBackFindsTheBetterCardAndValueGivesAVerdict() {
        val better = card.copy(id = "better", name = "Better Card", annualFeeRupees = null, feeWaiverSpendRupees = null, earn = listOf(EarnRule("all", 5.0)), unitValueRupees = 1.0)
        val book = RewardRuleBook("2030-01-01", "test", "", listOf(card, better))
        val spends = listOf(com.inbakumar.finance.core.rewards.BestCard.spendOf("1", 100_000, "Alpha Kiosk", null) to "sample")
        val lb = CardChecks.lookBack(book, spends)
        assertTrue(lb.missedPaise > 0)
        assertEquals("Better Card", lb.byPlace.first().bestCard)
        val v = CardChecks.value(card, List(12) { spends.first().first })
        assertEquals(CardChecks.Verdict.CLOSE, v.verdict)
        assertTrue(CardChecks.cheatSheet(book).isNotEmpty())
    }
}
