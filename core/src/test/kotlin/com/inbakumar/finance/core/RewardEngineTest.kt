package com.inbakumar.finance.core

import com.inbakumar.finance.core.rewards.Channel
import com.inbakumar.finance.core.rewards.RewardEngine
import com.inbakumar.finance.core.rewards.RewardRuleLoader
import com.inbakumar.finance.core.rewards.Spend
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The engine on the made-up sample cards; real card rules live only on Don's phone. */
class RewardEngineTest {
    private val book = RewardRuleLoader.sample()
    private fun card(id: String) = book.cards.single { it.id == id }
    private val engine = RewardEngine()
    private fun rupees(r: Int) = r * 100L

    @Test fun `sample has every card kind and every card names a source`() {
        assertEquals(6, book.cards.size)
        assertTrue(book.cards.all { it.sources.isNotEmpty() })
        assertTrue(book.status.startsWith("SAMPLE"))
    }

    @Test fun `cashback card pays 4 percent online up to the 1000 cap and nothing on fuel`() {
        val c = card("card_a")
        val e = engine.estimateCycle(c, listOf(
            Spend("a", rupees(20_000), Channel.ONLINE),
            Spend("b", rupees(10_000), Channel.ONLINE),
            Spend("c", rupees(10_000), Channel.OFFLINE),
            Spend("d", rupees(5_000), Channel.OFFLINE, category = "FUEL"),
        ))
        assertEquals(800.0, e.perSpend[0].units, 0.001)
        assertEquals(200.0, e.perSpend[1].units, 0.001) // cap reached
        assertEquals(100.0, e.perSpend[2].units, 0.001)
        assertTrue(e.perSpend[3].excluded)
        assertEquals(rupees(1_100), e.totalValuePaise)
    }

    @Test fun `telecom cashback is capped at twice the base cashback`() {
        val c = card("card_b")
        val e = engine.estimateCycle(c, listOf(
            Spend("other", rupees(20_000), Channel.ONLINE),
            Spend("phone", rupees(4_000), Channel.ONLINE, merchantGroup = "AIRTEL_THANKS_AIRTEL"),
        ))
        assertEquals(200.0, e.perSpend[0].units, 0.001)
        assertEquals(400.0, e.perSpend[1].units, 0.001) // 20% would be 800, cap is 2 x 200
    }

    @Test fun `apparel bonus stops at the cap then earns base rate, plus the 25k milestone`() {
        val c = card("card_c")
        val e = engine.estimateCycle(c, listOf(
            Spend("shirt", rupees(10_000), Channel.OFFLINE, category = "APPAREL"),
            Spend("rest", rupees(20_000), Channel.ONLINE),
        ))
        assertEquals(1000.0 + 5_000 * 0.02, e.perSpend[0].units, 0.01)
        assertEquals(1000.0, e.milestoneUnits, 0.001)
    }

    @Test fun `UPI earnings stop at the cap and do not fall back to base`() {
        val c = card("card_d")
        val e = engine.estimateCycle(c, listOf(Spend("upi", rupees(50_000), Channel.UPI, merchantGroup = "PARTNER_UPI")))
        assertEquals(400.0, e.totalUnits, 0.001)
    }

    @Test fun `store pays 5 percent only with the member flag`() {
        val c = card("card_e")
        val spend = listOf(Spend("shop", rupees(1_000), Channel.ONLINE, merchantGroup = "AMAZON"))
        assertEquals(30.0, RewardEngine().estimateCycle(c, spend).totalUnits, 0.001)
        assertEquals(50.0, RewardEngine(setOf("amazon_prime")).estimateCycle(c, spend).totalUnits, 0.001)
    }

    @Test fun `movie card gives tickets at 10000 but rent does not count`() {
        val c = card("card_f")
        val short = engine.estimateCycle(c, listOf(Spend("r", rupees(6_000), Channel.ONLINE, category = "RENT"), Spend("s", rupees(5_000), Channel.OFFLINE)))
        assertEquals(0.0, short.totalUnits, 0.001)
        val met = engine.estimateCycle(c, listOf(Spend("s", rupees(10_000), Channel.OFFLINE)))
        assertEquals(rupees(600), met.totalValuePaise)
    }
}
