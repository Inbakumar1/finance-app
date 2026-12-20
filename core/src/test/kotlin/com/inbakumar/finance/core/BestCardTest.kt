package com.inbakumar.finance.core

import com.inbakumar.finance.core.rewards.BestCard
import com.inbakumar.finance.core.rewards.RewardRuleLoader
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Ranks the made-up sample cards; figures follow the rule book, not a statement. */
class BestCardTest {
    private val book = RewardRuleLoader.sample()
    private fun place(id: String) = BestCard.places.first { it.id == id }

    @Test fun onlineShopPicksCashbackCard() {
        val picks = BestCard.rank(book, place("online"), 100_000)
        assertEquals("card_a", picks.first().card.id)
        assertEquals(4_000L, picks.first().valuePaise) // 4% of ₹1,000
        assertEquals(book.cards.size, picks.size)
    }

    @Test fun airtelBillPicksTelecomCard() {
        val picks = BestCard.rank(book, place("airtel"), 100_000)
        assertEquals("card_b", picks.first().card.id)
    }

    @Test fun fuelIsExcludedOnCashbackCards() {
        val cashback = BestCard.rank(book, place("fuel"), 100_000).first { it.card.id == "card_a" }
        assertTrue(cashback.excluded)
        assertEquals(0L, cashback.valuePaise)
    }

    @Test fun movieCardsEarnOnlyOnMilestones() {
        val movie = BestCard.rank(book, place("movies"), 50_000).first { it.card.id == "card_f" }
        assertTrue(movie.milestoneOnly)
        assertTrue(movie.unsure)
    }

    @Test fun shopNamesMapToPlaces() {
        assertEquals("amazon", BestCard.placeForShop("Amazon.in")?.id)
        assertEquals("tata", BestCard.placeForShop("Croma Store")?.id)
        assertEquals("dining", BestCard.placeForShop("swiggy")?.id)
        assertNull(BestCard.placeForShop("Republic stores"))
        assertNull(BestCard.placeForShop("x"))
    }
}
