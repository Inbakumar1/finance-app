package com.inbakumar.finance.core.sms

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.assertFalse

/** 1.1.1: banks that were missed, unknown bank-like senders, utility bills and "not a transaction". Made-up SMS only. */
class MissedSendersTest {
    private fun sms(sender: String, body: String) = SmsMessage(1, sender, body, 1_767_225_600_000)

    @Test
    fun newBanksAreRead() {
        val r = SmsParser.parse(sms("AD-INDBNK-S", "Your A/c XX1234 is debited for Rs.250.00 on 30-12-26 by UPI ref 123456789012."))
        assertIs<SmsResult.Money>(r)
        val r2 = SmsParser.parse(sms("VM-IOBCHN-S", "Rs.500.00 debited from A/c XX5678 on 30-12-26. UPI ref 223456789012."))
        assertIs<SmsResult.Money>(r2)
    }

    @Test
    fun anUnknownBankLikeSenderIsNamedButAShopIsNot() {
        assertEquals("ABCBNK", SmsParser.unknownBankSender(sms("AD-ABCBNK-S", "Rs 300 debited from your a/c XX1111 on 30 Dec.")))
        assertNull(SmsParser.unknownBankSender(sms("AD-SHOPPY-S", "Your order of Rs 300 is confirmed and paid.")))
        assertNull(SmsParser.unknownBankSender(sms("AD-ABCBNK-P", "Rs 300 debited from your a/c XX1111 on 30 Dec.")))
        assertNull(SmsParser.unknownBankSender(sms("AD-ABCBNK-S", "123456 is your OTP for Rs 300 debit from a/c XX1111.")))
        assertNull(SmsParser.unknownBankSender(sms("9876543210", "Rs 300 debited from your a/c XX1111.")))
    }

    @Test
    fun anElectricityBillBecomesABill() {
        val st = SmsParser.utilityBill(sms("VK-POWERX-S", "Dear consumer, electricity bill for consumer no 123456789 is Rs. 1,234.00. Bill amount Rs 1,234.00 due date 15-01-2027."))
        requireNotNull(st)
        assertEquals("POWERX", st.bank)
        assertEquals("6789", st.last4)
        assertEquals(123_400, st.totalDuePaise)
        assertEquals(LocalDate.of(2027, 1, 15), st.dueDate)
        assertNull(SmsParser.utilityBill(sms("VK-POWERX-S", "Payment of Rs 1,234 received for consumer no 123456789. Thank you.")))
    }

    @Test
    fun notATransactionSkipsOnlyTheSameWording() {
        val body = "Rs 99 has been reserved on your card XX1234 for the mandate at SHOPNAME. It is not a charge."
        val rule = TaughtSms.teach("SBI", body, 0, false, null, TaughtSms.NOT_MONEY)
        assertTrue(TaughtSms.skips("SBI", body.replace("99", "149"), listOf(rule)))
        assertFalse(TaughtSms.skips("SBI", "Rs 149 spent on your card XX1234 at SHOPNAME on 30 Dec.", listOf(rule)))
        assertFalse(TaughtSms.skips("HDFC", body, listOf(rule)))
    }
}
