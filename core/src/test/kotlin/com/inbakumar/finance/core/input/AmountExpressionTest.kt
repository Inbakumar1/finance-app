package com.inbakumar.finance.core.input

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AmountExpressionTest {
    @Test fun addsAmounts() {
        assertEquals(17_550L, AmountExpression.totalPaise("120+45.50+10"))
        assertEquals(73_500L, AmountExpression.totalPaise("735"))
        assertEquals(50L, AmountExpression.totalPaise("0.5"))
    }

    @Test fun rejectsBadText() {
        assertNull(AmountExpression.totalPaise(""))
        assertNull(AmountExpression.totalPaise("12+"))
        assertNull(AmountExpression.totalPaise("+12"))
        assertNull(AmountExpression.totalPaise("0"))
        assertNull(AmountExpression.totalPaise("1.234"))
        assertNull(AmountExpression.totalPaise("99999999+1"))
    }

    @Test fun keypadNeverMakesBadText() {
        var t = ""
        for (k in listOf("+", ".", "5", ".", ".", "2", "5", "9", "+", "+", "0", "0", "7", "⌫")) t = AmountExpression.press(t, k)
        assertEquals("0.52+", t)
        assertEquals("1", AmountExpression.press("0", "1"))
        assertEquals("12345678", AmountExpression.press("12345678", "9"))
    }
}
