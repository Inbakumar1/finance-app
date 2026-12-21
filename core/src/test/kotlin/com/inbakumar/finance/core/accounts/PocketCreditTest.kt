package com.inbakumar.finance.core.accounts

import com.inbakumar.finance.core.accounts.PocketCredit.Spend
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PocketCreditTest {
    @Test fun lightCardUseWithSavingsIsBalanced() {
        val r = PocketCredit.of(listOf(Spend(30_000_00, false), Spend(10_000_00, true)), savingsPaise = 2_00_000_00, cardRoomPaise = 90_000_00)
        assertEquals(30_000_00, r.pocketPaise)
        assertEquals(10_000_00, r.creditPaise)
        assertEquals(10, r.cardUsePercent)
        assertEquals(PocketCredit.Level.BALANCED, r.level)
        assertEquals(0.25f, r.creditShare, 0.001f)
    }

    @Test fun heavyCardUseAboveSavingsIsStretched() {
        val r = PocketCredit.of(listOf(Spend(1_000_00, false), Spend(80_000_00, true)), savingsPaise = 20_000_00, cardRoomPaise = 20_000_00)
        assertEquals(80, r.cardUsePercent)
        assertEquals(PocketCredit.Level.STRETCHED, r.level)
        assertTrue(r.reasons.first().contains("80%"))
    }

    @Test fun missingSmsFiguresStillGiveAShare() {
        val r = PocketCredit.of(listOf(Spend(5_000_00, false)), savingsPaise = null, cardRoomPaise = null)
        assertNull(r.cardUsePercent)
        assertEquals(100, r.score)
        assertTrue(r.reasons.first().startsWith("No card spends"))
    }

    @Test fun cardDetection() {
        assertTrue(PocketCredit.looksLikeCard("SBI Card", hasCardLimit = false, linkedToCard = false))
        assertTrue(PocketCredit.looksLikeCard("HDFC", hasCardLimit = true, linkedToCard = false))
        assertEquals(false, PocketCredit.looksLikeCard("Kotak", hasCardLimit = false, linkedToCard = false))
    }
}
