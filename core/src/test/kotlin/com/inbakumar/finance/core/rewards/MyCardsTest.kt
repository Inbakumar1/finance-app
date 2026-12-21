package com.inbakumar.finance.core.rewards

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MyCardsTest {
    private val book = RewardRuleLoader.catalogue()

    @Test
    fun catalogueLoadsWithSourcesAndDates() {
        assertTrue(book.cards.size >= 10)
        book.cards.forEach { c ->
            assertTrue(c.sources.isNotEmpty(), c.id)
            assertTrue(c.sources.all { it.read.matches(Regex("""\d{4}-\d{2}-\d{2}""")) }, c.id)
            assertTrue(c.earn.isNotEmpty(), c.id)
        }
    }

    @Test
    fun typeAheadFindsByNameOrBank() {
        assertEquals("cat_swiggy_hdfc", MyCards.search(book, "swig").first().id)
        assertTrue(MyCards.search(book, "axis").all { it.issuer == "Axis Bank" })
        assertTrue(MyCards.search(book, "nothing like this").isEmpty())
    }

    @Test
    fun mergeAddsPickedAndTypedCardsAndKeepsTheFileFirst() {
        assertNull(MyCards().merge(null, book))
        val mine = MyCards().withCatalogue("cat_sbi_cashback").withOwn("Shop card", 2.0)
        val merged = mine.merge(null, book)!!
        assertEquals(listOf("cat_sbi_cashback", "own_0"), merged.cards.map { it.id })
        val fileCard = book.cards.first { it.id == "cat_sbi_cashback" }.copy(variantConfirmed = true)
        val withFile = mine.merge(RewardRuleBook("2026-12-01", "mine", "x", listOf(fileCard)), book)!!
        assertEquals(1, withFile.cards.count { it.id == "cat_sbi_cashback" })
        assertTrue(withFile.cards.first().variantConfirmed)
    }

    @Test
    fun rankingUsesCatalogueCards() {
        val merged = MyCards().withCatalogue("cat_swiggy_hdfc").withCatalogue("cat_sbi_cashback").merge(null, book)!!
        val swiggy = BestCard.places.first { it.id == "swiggy" }
        val ranked = BestCard.rank(merged, swiggy, 100_000)
        assertEquals("cat_swiggy_hdfc", ranked.first().card.id)
    }

    @Test
    fun jsonRoundTrip() {
        val mine = MyCards().withCatalogue("a").withOwn(" B ", 3.0)
        assertEquals(mine, MyCards.fromJson(MyCards.toJson(mine)))
        assertEquals(MyCards(), MyCards.fromJson("junk"))
    }
}
