package com.inbakumar.finance.core.kural

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WealthKuralsTest {
    @Test
    fun thirtyDifferentKuralsWithBothLinesAndMeaning() {
        assertEquals(30, WealthKurals.all.size)
        assertEquals(30, WealthKurals.all.map { it.number }.toSet().size)
        WealthKurals.all.forEach {
            assertTrue(it.number in 1..1330)
            assertTrue(it.line1.isNotBlank() && it.line2.isNotBlank() && it.english.isNotBlank())
            assertTrue(it.line1.any { c -> c in '\u0B80'..'\u0BFF' }, "Tamil letters in kural ${it.number}")
        }
    }

    @Test
    fun kural478ComesFirstAndTheDayDecides() {
        assertEquals(478, WealthKurals.forDay(0).number)
        assertEquals(WealthKurals.forDay(5), WealthKurals.forDay(35))
        assertEquals(WealthKurals.forDay(-1), WealthKurals.all.last())
    }
}
