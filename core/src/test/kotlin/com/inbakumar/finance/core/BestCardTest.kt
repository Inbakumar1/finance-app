package com.inbakumar.finance.core

import com.inbakumar.finance.core.rewards.BestCard
import com.inbakumar.finance.core.rewards.CardCycle
import com.inbakumar.finance.core.rewards.Channel
import com.inbakumar.finance.core.rewards.Spend
import java.time.LocalDate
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
        assertEquals("swiggy", BestCard.placeForShop("swiggy")?.id)
        assertEquals("dining", BestCard.placeForShop("zomato")?.id)
        assertEquals("flipkart", BestCard.placeForShop("Myntra")?.id)
        assertNull(BestCard.placeForShop("Republic stores"))
        assertNull(BestCard.placeForShop("x"))
    }

    // ---- 0.8.0: this cycle's spends, caps and milestones (sheet rows 10 to 12) ----

    @Test fun usedUpCapEarnsNothingMore() {
        val online = place("online")
        val alone = BestCard.rank(book, online, 100_000).first { it.card.id == "card_a" }
        assertEquals(4_000L, alone.valuePaise)
        val cycle = mapOf("card_a" to listOf(Spend("s1", 2_500_000, Channel.ONLINE)))
        val linked = BestCard.rank(book, online, 100_000, cycleSpends = cycle).first { it.card.id == "card_a" }
        assertEquals(0L, linked.valuePaise)
        assertTrue(linked.capped && linked.cycleCounted)
    }

    @Test fun paymentThatReachesAMilestoneCountsItsBonus() {
        val cycle = mapOf("card_c" to listOf(Spend("s1", 2_450_000, Channel.OFFLINE)))
        val pick = BestCard.rank(book, place("offline"), 100_000, cycleSpends = cycle).first { it.card.id == "card_c" }
        assertEquals(1_000.0, pick.milestoneUnits, 0.001)
        // 2 points per 100 on 1,000 plus the 1,000 bonus points, at 0.25 each.
        assertEquals(25_500L, pick.valuePaise)
    }

    @Test fun statementCycleStartsTheDayAfterTheStatement() {
        assertEquals(LocalDate.of(2026, 12, 13), CardCycle.start(LocalDate.of(2026, 12, 20), 12))
        assertEquals(LocalDate.of(2026, 11, 13), CardCycle.start(LocalDate.of(2026, 12, 12), 12))
        assertEquals(LocalDate.of(2026, 3, 1), CardCycle.start(LocalDate.of(2026, 3, 5), 31))
        assertEquals(LocalDate.of(2026, 12, 1), CardCycle.start(LocalDate.of(2026, 12, 20), null))
    }

    @Test fun progressShowsMilestonesAndFeeWaiver() {
        val card = book.cards.first { it.id == "card_c" }
        val p = CardCycle.progress(card, LocalDate.of(2026, 12, 1), listOf(Spend("s", 1_000_000, Channel.OFFLINE)), 12_000_000)
        assertEquals(10_000L, p.milestones.single().doneRupees)
        assertEquals(25_000, p.milestones.single().needRupees)
    }

    @Test fun pvrAndInoxAreTheirOwnPlace() {
        assertEquals("pvr_inox", BestCard.placeForShop("PVR INOX Forum")?.id)
        assertEquals("movies", BestCard.placeForShop("BookMyShow")?.id)
    }

    // T18 (0.15.0): a card whose variant isn't confirmed is never ranked first, however much it would earn.
    @Test fun anUnconfirmedCardIsNeverTheRecommendation() {
        fun card(id: String, confirmed: Boolean, per100: Double) = com.inbakumar.finance.core.rewards.CardRules(
            id = id, name = id, issuer = "Bank", variantConfirmed = confirmed,
            confidence = com.inbakumar.finance.core.rewards.Confidence.HIGH, unitValueRupees = 1.0, unitValueConfirmed = true,
            unitName = "cashback", earn = listOf(com.inbakumar.finance.core.rewards.EarnRule("base", per100)),
        )
        val book = com.inbakumar.finance.core.rewards.RewardRuleBook("2026-12-01", "test", "", listOf(card("A", false, 5.0), card("B", true, 1.0)))
        val picks = com.inbakumar.finance.core.rewards.BestCard.rank(book, com.inbakumar.finance.core.rewards.BestCard.places.first(), 100_000)
        assertEquals("B", picks.first().card.id)
    }
}
