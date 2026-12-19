package com.inbakumar.finance.core.insights

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Made-up spends; no real shop history. */
class SubscriptionsTest {
    private val day = 86_400_000L
    private val now = 400 * day

    private fun c(daysAgo: Int, rupees: Long, shop: String) = Charge(now - daysAgo * day, rupees * 100, shop)

    @Test fun monthlyChargeIsFoundWithNextDate() {
        val subs = Subscriptions.find(listOf(c(95, 199, "NETFLIX"), c(65, 199, "Netflix"), c(35, 199, "NETFLIX ••1234"), c(5, 199, "NETFLIX")), now)
        assertEquals(1, subs.size)
        val s = subs.single()
        assertEquals(4, s.months)
        assertEquals(19_900L, s.lastAmountPaise)
        assertEquals(now + 25 * day, s.nextMillis)
        assertFalse(s.priceUp)
    }

    @Test fun priceRiseIsFlagged() {
        val s = Subscriptions.find(listOf(c(70, 499, "Hotstar"), c(40, 499, "Hotstar"), c(10, 599, "Hotstar")), now).single()
        assertTrue(s.priceUp)
        assertEquals(49_900L, s.previousAmountPaise)
    }

    @Test fun twoChargesAreNotEnough() {
        assertTrue(Subscriptions.find(listOf(c(40, 199, "Spotify"), c(10, 199, "Spotify")), now).isEmpty())
    }

    @Test fun stoppedSubscriptionIsLeftOut() {
        assertTrue(Subscriptions.find(listOf(c(150, 199, "Gym"), c(120, 199, "Gym"), c(90, 199, "Gym")), now).isEmpty())
    }

    @Test fun shopPaidOftenIsNotASubscription() {
        val coffee = (0..90 step 3).map { c(it, 180, "Cafe") }
        assertTrue(Subscriptions.find(coffee, now).isEmpty())
    }

    @Test fun differentAmountsAreNotOneSubscription() {
        assertTrue(Subscriptions.find(listOf(c(70, 200, "Shop"), c(40, 900, "Shop"), c(10, 3_000, "Shop")), now).isEmpty())
    }
}
