package com.inbakumar.finance.core.sms

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TaughtSmsTest {
    // Synthetic messages only.
    private val first = "Dear Customer, INR 1,250.00 paid from your wallet to SHOP ONE on 02-12. Avl bal INR 3,400.00"
    private val next = "Dear Customer, INR 640.50 paid from your wallet to SHOP TWO on 05-12. Avl bal INR 2,759.50"

    @Test
    fun amountsAreFoundInOrder() {
        val a = TaughtSms.amounts(first)
        assertEquals(listOf(125_000L, 340_000L), a.map { it.paise })
    }

    @Test
    fun aTaughtRuleReadsTheNextMessageWordedTheSameWay() {
        val rule = TaughtSms.teach("Test Bank", first, amountIndex = 0, moneyIn = false, merchant = null)
        val read = TaughtSms.read("Test Bank", next, listOf(rule))
        assertEquals(64_050L, read?.second)
        assertEquals(false, read?.first?.moneyIn)
    }

    @Test
    fun otherWordingOrOtherBankIsNotRead() {
        val rule = TaughtSms.teach("Test Bank", first, 0, false, null)
        assertNull(TaughtSms.read("Other Bank", next, listOf(rule)))
        assertNull(TaughtSms.read("Test Bank", "Your OTP for login is 1234. Do not share.", listOf(rule)))
    }

    @Test
    fun rulesSurviveJson() {
        val rules = listOf(TaughtSms.teach("Test Bank", first, 1, true, " Shop "))
        val back = TaughtSms.fromJson(TaughtSms.toJson(rules))
        assertEquals(rules, back)
        assertEquals("Shop", back[0].merchant)
        assertTrue(TaughtSms.fromJson("not json").isEmpty())
    }
}
