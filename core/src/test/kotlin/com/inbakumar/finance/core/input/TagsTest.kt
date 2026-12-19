package com.inbakumar.finance.core.input

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TagsTest {
    @Test fun readsTags() {
        assertEquals(listOf("trip", "goa"), Tags.inNote("Dinner #Trip with #goa and #trip"))
        assertEquals(emptyList(), Tags.inNote(null))
    }

    @Test fun suggestsMostUsedFirst() {
        val past = listOf("#trip", "#trip #tax", "#tea", null, "#office")
        assertEquals(listOf("trip", "tax", "tea"), Tags.suggest(past, "t"))
        assertEquals(listOf("tax", "tea"), Tags.suggest(past, "t", current = "lunch #trip "))
    }

    @Test fun completesTheWordBeingTyped() {
        assertEquals("tr", Tags.typing("Dinner #tr"))
        assertNull(Tags.typing("Dinner #trip done"))
        assertEquals("Dinner #trip ", Tags.complete("Dinner #tr", "trip"))
    }
}
