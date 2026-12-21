package com.inbakumar.finance.core.ai

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AiShareTest {
    @Test
    fun numbersAndCodesAreTakenOut() {
        val text = "Spent Rs 500 on card XX1234 at Cafe. OTP 482913. Account 123456789012, call 98765 43210, mail a.b@example.com"
        val out = AiShare.clean(text)
        assertFalse(out.contains("1234"), out)
        assertFalse(out.contains("482913"), out)
        assertFalse(out.contains("123456789012"), out)
        assertFalse(out.contains("98765"), out)
        assertFalse(out.contains("example.com"), out)
        assertTrue(out.contains("Rs 500"), out)
        assertTrue(out.contains("Cafe"), out)
    }

    @Test
    fun totalsAndDatesStay() {
        val text = "December 2026: spent ₹42,310 in 18 days, 12% less than November. Food ₹8,200."
        assertEquals(text, AiShare.clean(text))
    }

    @Test
    fun unknownAppFallsBackToChatGpt() {
        assertEquals(AiShare.App.CHATGPT, AiShare.App.of("nope"))
        assertEquals(AiShare.App.CLAUDE, AiShare.App.of("claude"))
    }

    @Test
    fun promptHoldsQuestionAndCleanFigures() {
        val p = AiShare.prompt("Where can I save?", "Card ending 4321 spent ₹900")
        assertTrue(p.startsWith("Where can I save?"))
        assertFalse(p.contains("4321"))
        assertTrue(p.contains("₹900"))
    }
}
