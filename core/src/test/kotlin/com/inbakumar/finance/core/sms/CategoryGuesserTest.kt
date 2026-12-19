package com.inbakumar.finance.core.sms

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class CategoryGuesserTest {
    private val g = CategoryGuesser(mapOf("Corner Bakery" to "Food", "AMAZON PAY IN" to "Shopping"))

    @Test fun matchesPastMerchantsIgnoringCaseAndPunctuation() {
        assertEquals("Food", g.guess("CORNER BAKERY"))
        assertEquals("Shopping", g.guess("amazon-pay in"))
    }

    @Test fun newMerchantsGetNothing() {
        assertNull(g.guess("Unknown Shop"))
        assertNull(g.guess(null))
        assertNull(g.guess("***"))
    }
}
