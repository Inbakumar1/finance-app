package com.inbakumar.finance.core.suggest

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SuggestTest {
    private fun p(shop: String?, cat: String, rupees: Long, hour: Int = 13, age: Int = 10) =
        CategorySuggester.Past(shop, cat, rupees * 100, hour, age)

    @Test fun shopChoiceComesFirstWithItsReason() {
        val past = listOf(p("Made Up Cafe", "Food", 300), p("made up cafe", "Food", 280), p("Other Shop", "Fuel", 300), p("Other Shop", "Fuel", 310))
        val s = CategorySuggester.suggest(past, "Made Up Cafe", 29_000, 13)
        assertEquals("Food", s.first().category)
        assertEquals("You chose Food for this shop 2 times", s.first().reason)
    }

    @Test fun similarAmountAndTimeBeatPlainUse() {
        val past = listOf(p(null, "Groceries", 1200, 19), p(null, "Groceries", 1100, 20)) + List(3) { p(null, "Bills", 50, 9) }
        val s = CategorySuggester.suggest(past, "New Shop", 115_000, 19)
        assertEquals("Groceries", s.first().category)
        assertEquals("Your usual pick for similar spends", s.first().reason)
    }

    @Test fun oldChoicesAndUncategorisedAreLeftOut() {
        val past = listOf(p(null, "Travel", 5000, age = 400), p(null, "Uncategorised", 100))
        assertTrue(CategorySuggester.suggest(past, null, 10_000, 12).isEmpty())
    }

    @Test fun hoursWrapAroundMidnight() {
        val s = CategorySuggester.suggest(listOf(p(null, "Food", 200, hour = 23, age = 120)), null, 20_000, 0)
        assertEquals("Your usual pick for similar spends", s.single().reason)
    }

    @Test fun orderedPutsSuggestionsFirstThenAToZ() {
        val all = listOf("Travel", "food", "Bills", "Groceries")
        val o = CategorySuggester.ordered(all, listOf(CategorySuggester.Suggestion("Groceries", "")))
        assertEquals(listOf("Groceries", "Bills", "food", "Travel"), o)
    }

    @Test fun pastEntriesMatchByWordStartNewestFirstOnePerName() {
        val e = listOf(
            PastEntries.Entry("Made Up Cafe", "Food", "Bank A", "0001", 25_000, 1),
            PastEntries.Entry("made up cafe", "Food", "Bank A", "0001", 30_000, 5),
            PastEntries.Entry("Cafe Two", "Food", null, null, 10_000, 3),
            PastEntries.Entry("Fuel Stop", "Fuel", null, null, 50_000, 4),
        )
        val m = PastEntries.matching(e, "caf")
        assertEquals(listOf("made up cafe", "Cafe Two"), m.map { it.name })
        assertEquals(30_000L, m.first().amountPaise)
        assertTrue(PastEntries.matching(e, "c").isEmpty())
    }
}
