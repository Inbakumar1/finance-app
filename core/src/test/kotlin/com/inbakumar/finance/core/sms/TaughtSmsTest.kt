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

    // 0.14.0 (#127, #128): a wording can be taught as a card bill or as not money. Made-up messages.
    @Test fun aWordingCanBeTaughtAsABillOrAsNotMoney() {
        val billText = "Your card XX1111 bill of Rs 900.00 is pending, pay by 05/01/27 to avoid charges"
        val bill = TaughtSms.teach("Bank", billText, 0, moneyIn = true, merchant = "Shop", kind = TaughtSms.BILL)
        assertEquals(TaughtSms.BILL, bill.kind)
        assertEquals(false, bill.moneyIn)
        assertEquals(null, bill.merchant)
        val notice = TaughtSms.teach("Bank", "Your card XX1111 limit notice for Rs 10,000 is ready to view", 0, false, null, TaughtSms.NOT_MONEY)
        val rules = listOf(bill, notice)
        assertEquals(TaughtSms.BILL, TaughtSms.match("Bank", "Your card XX2222 bill of Rs 1,500.00 is pending, pay by 05/02/27 to avoid charges", rules)?.kind)
        assertEquals(TaughtSms.NOT_MONEY, TaughtSms.match("Bank", "Your card XX3333 limit notice for Rs 20,000 is ready to view", rules)?.kind)
        val st = SmsParser.billOf("Bank", billText, 90_000L)
        assertEquals(java.time.LocalDate.of(2027, 1, 5), st.dueDate)
        assertEquals("1111", st.last4)
        // Rules saved before 0.14.0 have no kind: they read as money.
        val old = TaughtSms.fromJson("""[{"bank":"Bank","words":["spent"],"amountIndex":0,"moneyIn":false}]""")
        assertEquals(TaughtSms.MONEY, old.single().kind)
    }
}
