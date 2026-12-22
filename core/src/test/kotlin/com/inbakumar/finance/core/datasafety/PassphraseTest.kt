package com.inbakumar.finance.core.datasafety

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Second audit Y12: a suggested passphrase is strong; short or repeated passwords rate weak. */
class PassphraseTest {
    @Test fun suggestionIsFourWordsAndStrong() {
        val p = Passphrase.suggest()
        assertEquals(4, p.split('-').size)
        assertTrue(p.split('-').all { it.length == 6 })
        assertEquals(Passphrase.Strength.STRONG, Passphrase.rate(p))
        assertNotEquals(p, Passphrase.suggest())
    }

    @Test fun ratesCommonShapes() {
        assertEquals(Passphrase.Strength.WEAK, Passphrase.rate("abc"))
        assertEquals(Passphrase.Strength.WEAK, Passphrase.rate("aaaaaaaaaaaa"))
        assertEquals(Passphrase.Strength.WEAK, Passphrase.rate("password"))
        assertEquals(Passphrase.Strength.FAIR, Passphrase.rate("Tq8#vLm2"))
        assertEquals(Passphrase.Strength.STRONG, Passphrase.rate("correct-horse-battery-staple"))
    }
}
