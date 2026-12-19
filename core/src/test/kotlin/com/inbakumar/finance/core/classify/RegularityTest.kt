package com.inbakumar.finance.core.classify

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RegularityTest {
    @Test fun `own choice beats shop rule beats category rule`() {
        assertEquals(Regularity.EXCEPTIONAL, Regularity.resolve(Regularity.EXCEPTIONAL, Regularity.REGULAR, Regularity.REGULAR))
        assertEquals(Regularity.REGULAR, Regularity.resolve(null, Regularity.REGULAR, Regularity.EXCEPTIONAL))
        assertEquals(Regularity.EXCEPTIONAL, Regularity.resolve(null, null, Regularity.EXCEPTIONAL))
        assertEquals(Regularity.UNCLASSIFIED, Regularity.resolve(null, null, null))
    }

    @Test fun `split always adds up to the total`() {
        val s = RegularitySplit.of(
            listOf(100L to Regularity.REGULAR, 250L to Regularity.EXCEPTIONAL, 40L to Regularity.UNCLASSIFIED, 10L to Regularity.UNCLASSIFIED),
        )
        assertEquals(100L, s.regularPaise)
        assertEquals(250L, s.exceptionalPaise)
        assertEquals(50L, s.unclassifiedPaise)
        assertEquals(2, s.unclassifiedCount)
        assertTrue(s.check)
        assertFalse(RegularitySplit.of(listOf(100L to Regularity.REGULAR), totalPaise = 120L).check)
    }
}
