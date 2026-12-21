package com.inbakumar.finance.core.input

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class QuickEntryTest {
    @Test
    fun shortLine() {
        val d = QuickEntry.parse("250 food at cafe")!!
        assertEquals(25_000L, d.amountPaise)
        assertEquals(false, d.moneyIn)
        assertEquals("Food", d.category?.replaceFirstChar { it.uppercase() })
        assertEquals("cafe", d.merchant)
    }

    @Test
    fun sentenceWithRupeeSign() {
        val d = QuickEntry.parse("Spent ₹1,200.50 on groceries at Big Basket.")!!
        assertEquals(120_050L, d.amountPaise)
        assertEquals("groceries", d.category)
        assertEquals("Big Basket", d.merchant)
    }

    @Test
    fun moneyIn() {
        val d = QuickEntry.parse("received 5k salary")!!
        assertEquals(500_000L, d.amountPaise)
        assertEquals(true, d.moneyIn)
        assertEquals("salary", d.category)
    }

    @Test
    fun noAmountIsNothing() {
        assertNull(QuickEntry.parse("hello there"))
        assertNull(QuickEntry.parse(""))
    }
}
