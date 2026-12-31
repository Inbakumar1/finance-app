package com.inbakumar.finance.core.sms

import com.inbakumar.finance.core.accounts.MyAccounts
import com.inbakumar.finance.core.classify.AutoKinds
import com.inbakumar.finance.core.model.TxnKind
import com.inbakumar.finance.core.questions.QEntry
import com.inbakumar.finance.core.questions.QuestionFinder
import com.inbakumar.finance.core.questions.QuestionKind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.ZoneId

/**
 * 1.1.1: the five money faults from the 1.1.0 test report, each with the message that showed it.
 * Every message here is made up, in common Indian bank wording, with invented numbers.
 */
class MoneyFixesTest {
    private fun parse(sender: String, body: String) = SmsParser.parse(SmsMessage(1, sender, body, 0))
    private fun money(sender: String, body: String): SmsResult.Money {
        val r = parse(sender, body)
        assertTrue(r is SmsResult.Money, "expected money, got $r for: $body")
        return r as SmsResult.Money
    }

    // ---- R1: a foreign spend, or a limit read as the amount ----

    @Test fun aDollarSpendIsNeverTheCardLimit() {
        val m = money("VM-HDFCBK", "USD 20.00 spent on HDFC Bank Card XX1111 at DEMOSHOP on 30-12-26. Avl Lmt: INR 1,45,400.00")
        assertEquals("USD", m.foreignCurrency)
        assertEquals(2_000L, m.amountPaise)
        assertEquals(TxnKind.EXPENSE, m.kind)
        assertEquals("1111", m.last4)
    }

    @Test fun aDirhamSpendWaitsForItsRupeeValue() {
        val m = money("VM-ICICIB", "AED 45.00 spent using ICICI Bank Card XX2222 on 30-Dec-26 on DEMOSTORE. Avl Limit: INR 80,000.00")
        assertEquals("AED", m.foreignCurrency)
        assertEquals(4_500L, m.amountPaise)
    }

    @Test fun aForeignSpendWithItsRupeeValueIsReadInRupees() {
        val m = money("VM-HDFCBK", "USD 20.00 (INR 1,705.32) spent on HDFC Bank Card XX1111 at DEMOSHOP on 30-12-26. Avl Lmt: INR 1,45,400.00")
        assertNull(m.foreignCurrency)
        assertEquals(170_532L, m.amountPaise)
    }

    @Test fun aRupeeSpendStillReadsItsAmountBesideTheLimit() {
        val m = money("VM-HDFCBK", "Rs 480.00 spent on HDFC Bank Card XX1111 at DEMOFOOD on 30-12-26. Avl Lmt: INR 1,45,400.00")
        assertEquals(48_000L, m.amountPaise)
        assertEquals(14_540_000L, m.availableLimitPaise)
        assertNull(m.foreignCurrency)
    }

    @Test fun aLimitBeforeTheSpendIsStillNotTheAmount() {
        val m = money("VM-HDFCBK", "Avl Lmt INR 1,45,400.00 on HDFC Bank Card XX1111 after Rs 480.00 spent at DEMOFOOD on 30-12-26.")
        assertEquals(48_000L, m.amountPaise)
    }

    @Test fun aBalanceNoticeWithNoDirectionIsAsBefore() {
        val r = parse("VM-HDFCBK", "Your HDFC Bank A/c XX4444 balance is Rs 98,000.00 as on 30-12-26.")
        assertFalse(r is SmsResult.Money, "got $r")
    }

    @Test fun aMessageWithOnlyALimitIsKeptForDon() {
        val r = parse("VM-HDFCBK", "Your HDFC Bank Card XX1111 was used for a purchase at DEMOSHOP on 30-12-26. Avl Lmt: INR 1,45,400.00")
        assertTrue(r is SmsResult.NotUnderstood && r.reason == MoneyFixes.ONLY_LIMIT, "got $r")
    }

    // ---- R2: a refund or cashback to a credit card ----

    @Test fun aRefundToACreditCardIsMoneyBackNotABillPayment() {
        val m = money("VM-SBICRD", "Refund of Rs 1,299.00 has been credited to your SBI Credit Card ending 3333 on 30-12-26.")
        assertEquals(TxnKind.REFUND, m.kind)
    }

    @Test fun cashbackToACreditCardIsCashback() {
        val m = money("VM-HDFCBK", "Cashback of Rs 250 credited to your HDFC Bank Credit Card XX1111 on 30-12-26.")
        assertEquals(TxnKind.CASHBACK, m.kind)
    }

    @Test fun aRealCardBillPaymentIsStillOne() {
        assertEquals(TxnKind.CARD_PAYMENT, money("VM-SBICRD", "Payment of Rs 10,000.00 credited to your SBI Credit Card ending 3333 on 30-12-26.").kind)
        assertEquals(TxnKind.CARD_PAYMENT, money("VM-HDFCBK", "Payment of Rs 10,000 received towards your HDFC Bank Credit Card XX1111. For refund queries call us.").kind)
    }

    // ---- R4: CRED, fixed deposit, loan EMI and SIP are not spending ----

    @Test fun aCredPaymentIsACardBillPayment() {
        assertEquals(TxnKind.CARD_PAYMENT, money("VM-HDFCBK", "Rs 5,000.00 debited from A/c XX4444 on 30-12-26 to CRED. UPI Ref 123456789012").kind)
        assertEquals(TxnKind.CARD_PAYMENT, money("VM-HDFCBK", "Sent Rs.5,000.00 From HDFC Bank A/C *4444 To cred.club@demo On 30/12/26 Ref 123456789013").kind)
    }

    @Test fun creditedIsNeverCred() {
        assertEquals(TxnKind.INCOME, money("VM-HDFCBK", "Rs 2,000.00 credited to A/c XX4444 on 30-12-26 by DEMO PERSON.").kind)
    }

    @Test fun aFixedDepositIsInvested() {
        assertEquals(TxnKind.INVESTED, money("VM-SBIINB", "Rs 50,000.00 debited from A/c XX5555 on 30-12-26 for Fixed Deposit booking.").kind)
    }

    @Test fun aLoanEmiFromSavingsIsALoanRepayment() {
        assertEquals(TxnKind.LOAN_EMI, money("VM-SBIINB", "Rs 12,000.00 debited from A/c XX5555 on 05-12-26 towards Loan EMI.").kind)
    }

    @Test fun aSipIsInvested() {
        assertEquals(TxnKind.INVESTED, money("VM-HDFCBK", "Rs 5,000.00 debited from A/c XX4444 on 05-12-26 towards SIP.").kind)
    }

    @Test fun anEmiOfferAfterASpendLeavesItASpend() {
        val m = money("VM-HDFCBK", "Rs 30,000.00 spent on HDFC Bank Card XX1111 at DEMOELECTRONICS on 30-12-26. Convert it to EMI, SMS EMI to 5676712.")
        assertEquals(TxnKind.EXPENSE, m.kind)
    }

    @Test fun theSavingsSideEmiReadFromSmsCountsOnceWithTheLoanAccount() {
        val rows = listOf(
            AutoKinds.Row(1, "k1", "LOAN_EMI", 1_200_000, 1_780_000_000_000L, "817", null, null),
            AutoKinds.Row(2, "k2", "LOAN_EMI", 1_200_000, 1_780_000_000_000L + 3_600_000, "5555", null, null),
        )
        val changes = AutoKinds.plan(rows, listOf("817"), AutoKinds.State())
        assertEquals(listOf(AutoKinds.Change(2, "k2", "LOAN_EMI", "TRANSFER")), changes)
        // Undone when the loan account is unmarked.
        val state = AutoKinds.after(AutoKinds.State(), changes)
        val back = AutoKinds.plan(rows.map { if (it.id == 2L) it.copy(kind = "TRANSFER") else it }, emptyList(), state)
        assertEquals(listOf(AutoKinds.Change(2, "k2", "TRANSFER", "LOAN_EMI")), back)
    }

    @Test fun theNoShopQuestionOffersLoanEmiAndInvestment() {
        val e = QEntry(1, 1_800_000_000_000L - 60_000, 500_000, "EXPENSE", null, null, "sms", "4444")
        val q = QuestionFinder.find(listOf(e), emptySet(), emptyMap(), emptyMap(), emptyList(), 1_800_000_000_000L, ZoneId.of("Asia/Kolkata"), limit = 10)
            .single { it.kind == QuestionKind.SPEND_OR_TRANSFER }
        assertTrue(q.answers.map { it.code }.containsAll(listOf(QuestionFinder.LOAN_EMI, QuestionFinder.INVESTED)))
    }

    // ---- R3: two equal spends minutes apart ----

    @Test fun aSecondBankSmsIsASecondPaymentUnlessItIsTheSameText() {
        val body = "Rs 480.00 spent on HDFC Bank Card XX1111 at DEMOFOOD on 30-12-26."
        assertFalse(MoneyFixes.sameMoney(listOf("sms" to "Rs 480.00 spent on HDFC Bank Card XX1111 at DEMOFOOD on 30-12-26 ref 2."), body))
        assertFalse(MoneyFixes.sameMoney(listOf("sms" to null), body))
        assertTrue(MoneyFixes.sameMoney(listOf("sms" to "Rs 480.00  spent on HDFC Bank Card XX1111 at DEMOFOOD on 30-12-26."), body))
        // The email copy, an import or a typed entry is the same money, as before.
        assertTrue(MoneyFixes.sameMoney(listOf("email" to null), body))
        assertTrue(MoneyFixes.sameMoney(listOf("import" to null), body))
        assertTrue(MoneyFixes.sameMoney(listOf("manual" to null), body))
    }

    @Test fun twoBankSmsForTheSameAmountAreAskedAboutEvenWithoutAShop() {
        val now = 1_800_000_000_000L
        val a = QEntry(1, now - 5 * 60_000, 48_000, "EXPENSE", null, null, "sms", "1111")
        val b = QEntry(2, now - 2 * 60_000, 48_000, "EXPENSE", null, null, "sms", "1111")
        val qs = QuestionFinder.find(listOf(a, b), emptySet(), emptyMap(), emptyMap(), emptyList(), now, ZoneId.of("Asia/Kolkata"), limit = 20)
        assertEquals(1, qs.count { it.kind == QuestionKind.DOUBLE_CHARGE })
    }

    // ---- R5: a debit card's balance is its account's ----

    @Test fun aDebitCardBalanceIsMarked() {
        val m = money("VM-HDFCBK", "Rs 480.00 spent on Debit Card XX9999 at DEMOFOOD on 30-12-26. Avl Bal Rs 98,000.00")
        assertTrue(m.debitCard)
        assertEquals(9_800_000L, m.balancePaise)
        assertFalse(money("VM-HDFCBK", "Rs 480.00 spent on HDFC Bank Card XX1111 at DEMOFOOD. Avl Lmt INR 50,000").debitCard)
    }

    @Test fun netWorthCountsAnAccountOnceThroughItsDebitCard() {
        val readings = listOf(Triple("4444", "HDFC Bank", 4_790_100L), Triple("9999", "HDFC Bank", 9_800_000L))
        val seen = MyAccounts().seenDebitCard("9999")
        // Not answered yet: the card is most likely the account, so it is left out.
        assertEquals(listOf(4_790_100L), seen.netWorthBalances(readings))
        // Linked to the account: still once.
        assertEquals(listOf(4_790_100L), seen.linkDebitCard("9999", "4444").netWorthBalances(readings))
        assertEquals("4444", seen.linkDebitCard("9999", "4444").accountForCard("9999"))
        // Its own account: both count.
        assertEquals(2, seen.linkDebitCard("9999", MyAccounts.OWN_ACCOUNT).netWorthBalances(readings).size)
        // The only balance at its bank: it counts.
        assertEquals(listOf(9_800_000L), seen.netWorthBalances(listOf(Triple("9999", "HDFC Bank", 9_800_000L))))
        // Seen twice, noted once.
        assertEquals(1, seen.seenDebitCard("9999").debitCards.size)
    }

    // ---- R6: entries already saved wrongly ----

    private fun saved(kind: String, paise: Long, touched: Boolean = false) = MoneyFixes.Saved(7, kind, paise, touched)

    @Test fun savedEntriesAreFixedFromTheirSms() {
        val foreign = parse("VM-HDFCBK", "USD 20.00 spent on HDFC Bank Card XX1111 at DEMOSHOP on 30-12-26. Avl Lmt: INR 1,45,400.00")
        val f1 = MoneyFixes.plan(1, saved("EXPENSE", 14_540_000), foreign)!!
        assertEquals(MoneyFixes.Action.HOLD_FOREIGN, f1.action)
        assertEquals("USD", f1.toCurrency)
        assertEquals("OTHER", f1.toKind)

        val refund = parse("VM-SBICRD", "Refund of Rs 1,299.00 has been credited to your SBI Credit Card ending 3333 on 30-12-26.")
        assertEquals("REFUND", MoneyFixes.plan(2, saved("CARD_PAYMENT", 129_900), refund)!!.toKind)

        val sip = parse("VM-HDFCBK", "Rs 5,000.00 debited from A/c XX4444 on 05-12-26 towards SIP.")
        assertEquals("INVESTED", MoneyFixes.plan(3, saved("EXPENSE", 500_000), sip)!!.toKind)

        val limitOnly = parse("VM-HDFCBK", "Your HDFC Bank Card XX1111 was used for a purchase at DEMOSHOP on 30-12-26. Avl Lmt: INR 1,45,400.00")
        assertEquals(MoneyFixes.Action.HOLD, MoneyFixes.plan(4, saved("EXPENSE", 14_540_000), limitOnly)!!.action)
    }

    @Test fun entriesDonChangedAndRightOnesAreLeftAlone() {
        val sip = parse("VM-HDFCBK", "Rs 5,000.00 debited from A/c XX4444 on 05-12-26 towards SIP.")
        assertNull(MoneyFixes.plan(3, saved("EXPENSE", 500_000, touched = true), sip))
        assertNull(MoneyFixes.plan(3, saved("INVESTED", 500_000), sip))
        val shop = parse("VM-HDFCBK", "Rs 480.00 spent on HDFC Bank Card XX1111 at DEMOFOOD on 30-12-26. Avl Lmt: INR 1,45,400.00")
        assertNull(MoneyFixes.plan(5, saved("EXPENSE", 48_000), shop))
        // Never any other type change, such as a spend into money in.
        val income = parse("VM-HDFCBK", "Rs 2,000.00 credited to A/c XX4444 on 30-12-26 by DEMO PERSON.")
        assertNull(MoneyFixes.plan(6, saved("EXPENSE", 200_000), income))
    }

    @Test fun theLogSurvivesBeingSaved() {
        val log = MoneyFixes.Log(listOf(MoneyFixes.Fix(1, 2, MoneyFixes.Action.SET_KIND, "EXPENSE", "INVESTED", 5, 5)), ran = true)
        assertEquals(log, MoneyFixes.Log.fromJson(MoneyFixes.Log.toJson(log)))
    }
}
