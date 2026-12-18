package com.inbakumar.finance.core

import com.inbakumar.finance.core.rewards.Channel
import com.inbakumar.finance.core.rewards.RewardEngine
import com.inbakumar.finance.core.rewards.RewardRuleLoader
import com.inbakumar.finance.core.rewards.Spend
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RewardEngineTest {
    private val book = RewardRuleLoader.bundledDraft()
    private fun card(id: String) = book.cards.single { it.id == id }
    private val engine = RewardEngine()
    private fun rupees(r: Int) = r * 100L

    @Test fun `draft covers every card and every card names a source`() {
        val families = book.cards.map { it.id.substringBefore("_infinity").substringBefore("_plus") }
        assertTrue(book.cards.size >= 8)
        assertTrue(book.cards.all { it.sources.isNotEmpty() && it.sources.all { s -> s.read == "2026-12-18" } })
        assertTrue("card_d" in families)
    }

    @Test fun `cashback card pays 5 percent online up to the 2000 cap and nothing on fuel`() {
        val c = card("card_a")
        val e = engine.estimateCycle(c, listOf(
            Spend("a", rupees(30_000), Channel.ONLINE),
            Spend("b", rupees(20_000), Channel.ONLINE),
            Spend("c", rupees(10_000), Channel.OFFLINE),
            Spend("d", rupees(5_000), Channel.OFFLINE, category = "FUEL"),
        ))
        assertEquals(1500.0, e.perSpend[0].units, 0.001)
        assertEquals(500.0, e.perSpend[1].units, 0.001) // cap reached
        assertEquals(100.0, e.perSpend[2].units, 0.001)
        assertTrue(e.perSpend[3].excluded)
        assertEquals(rupees(2_100), e.totalValuePaise)
    }

    @Test fun `Airtel cashback is capped at twice the base cashback`() {
        val c = card("card_b")
        val e = engine.estimateCycle(c, listOf(
            Spend("other", rupees(20_000), Channel.ONLINE),
            Spend("airtel", rupees(4_000), Channel.ONLINE, category = "TELECOM", merchantGroup = "AIRTEL_THANKS_AIRTEL"),
        ))
        assertEquals(200.0, e.perSpend[0].units, 0.001)
        assertEquals(400.0, e.perSpend[1].units, 0.001) // 25% would be 1000, cap is 2 x 200
    }

    @Test fun `points card apparel bonus stops at 7000 then earns base rate, plus the 30k milestone`() {
        val c = card("card_c")
        val e = engine.estimateCycle(c, listOf(
            Spend("shirt", rupees(10_000), Channel.OFFLINE, category = "APPAREL"),
            Spend("rest", rupees(20_000), Channel.ONLINE),
        ))
        assertEquals(1120.0 + 3_000 * 0.016, e.perSpend[0].units, 0.01)
        assertEquals(1500.0, e.milestoneUnits, 0.001)
    }

    @Test fun `partner brand UPI earnings stop at 500 points and do not fall back to base`() {
        val c = card("card_d")
        val e = engine.estimateCycle(c, listOf(Spend("upi", rupees(50_000), Channel.UPI, merchantGroup = "PARTNER_UPI")))
        assertEquals(500.0, e.totalUnits, 0.001)
    }

    @Test fun `Amazon pays 5 percent only with the Prime flag`() {
        val c = card("card_e")
        val spend = listOf(Spend("amz", rupees(1_000), Channel.ONLINE, merchantGroup = "AMAZON"))
        assertEquals(30.0, RewardEngine().estimateCycle(c, spend).totalUnits, 0.001)
        assertEquals(50.0, RewardEngine(setOf("amazon_prime")).estimateCycle(c, spend).totalUnits, 0.001)
    }

    @Test fun `movie card gives tickets at 10000 but rent does not count`() {
        val c = card("card_f")
        val short = engine.estimateCycle(c, listOf(Spend("r", rupees(6_000), Channel.ONLINE, category = "RENT"), Spend("s", rupees(5_000), Channel.OFFLINE)))
        assertEquals(0.0, short.totalUnits, 0.001)
        val met = engine.estimateCycle(c, listOf(Spend("s", rupees(10_000), Channel.OFFLINE)))
        assertEquals(rupees(800), met.totalValuePaise)
    }
}
