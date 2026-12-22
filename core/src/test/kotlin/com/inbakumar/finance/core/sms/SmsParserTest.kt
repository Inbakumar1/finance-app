package com.inbakumar.finance.core.sms

import com.inbakumar.finance.core.model.TxnKind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Made-up SMS in the common formats of common Indian banks (HDFC, ICICI, SBI and SBI Card, Axis, Kotak,
 * IndusInd). All numbers are invented.
 */
class SmsParserTest {
    private fun parse(sender: String, body: String) = SmsParser.parse(SmsMessage(1, sender, body, 0))

    private fun money(sender: String, body: String): SmsResult.Money {
        val r = parse(sender, body)
        assertTrue(r is SmsResult.Money, "expected money, got $r for: $body")
        return r as SmsResult.Money
    }

    @Test fun hdfcCardSpend() {
        val m = money(
            "VM-HDFCBK-S",
            "Spent Rs.1,250.00 On HDFC Bank Card 1234 At SWIGGY On 2026-12-18:20:15:31 Bal Rs.45,678.00 Not You? Call 18002586161/SMS BLOCK DC 1234 to 7308080808",
        )
        assertEquals(TxnKind.EXPENSE, m.kind)
        assertEquals(125_000L, m.amountPaise)
        assertEquals("HDFC Bank", m.bank)
        assertEquals("1234", m.last4)
        assertEquals("Swiggy", m.merchant)
        assertTrue(m.viaCard)
    }

    @Test fun hdfcUpiSentOnSeveralLines() {
        val m = money(
            "AD-HDFCBK",
            "Sent Rs.500.00\nFrom HDFC Bank A/C *1234\nTo ZOMATO LTD\nOn 18/12/26\nRef 612345678901\nNot You?\nCall 18002586161/SMS BLOCK UPI to 7308080808",
        )
        assertEquals(TxnKind.EXPENSE, m.kind)
        assertEquals(50_000L, m.amountPaise)
        assertEquals("1234", m.last4)
        assertEquals("Zomato Ltd", m.merchant)
        assertEquals("612345678901", m.referenceNo)
    }

    @Test fun hdfcMoneyInMasksPhoneNumbersInHandles() {
        val m = money(
            "JM-HDFCBK",
            "Credit Alert!\nRs.25,000.00 credited to HDFC Bank A/c XX1234 on 18-12-26 from VPA 9876543210@ybl (UPI 612345678901)",
        )
        assertEquals(TxnKind.INCOME, m.kind)
        assertEquals(2_500_000L, m.amountPaise)
        assertEquals("1234", m.last4)
        assertEquals("••3210@ybl", m.merchant)
        assertEquals("612345678901", m.referenceNo)
    }

    @Test fun iciciCardSpend() {
        val m = money(
            "VK-ICICIT-S",
            "INR 2,499.00 spent using ICICI Bank Card XX5678 on 18-Dec-26 on AMAZON PAY IN. Avl Limit: INR 1,23,456.00. If not you, call 1800 2662/SMS BLOCK 5678 to 9215676766.",
        )
        assertEquals(TxnKind.EXPENSE, m.kind)
        assertEquals(249_900L, m.amountPaise)
        assertEquals("5678", m.last4)
        assertEquals("Amazon Pay In", m.merchant)
    }

    @Test fun iciciAccountDebitNamesWhoWasPaid() {
        val m = money(
            "AX-ICICIB",
            "ICICI Bank Acct XX123 debited for Rs 1,200.00 on 18-Dec-26; CORNER BAKERY credited. UPI:612345678901. Call 18002662 for dispute. SMS BLOCK 123 to 9215676766.",
        )
        assertEquals(TxnKind.EXPENSE, m.kind)
        assertEquals(120_000L, m.amountPaise)
        assertEquals("123", m.last4)
        assertEquals("Corner Bakery", m.merchant)
        assertEquals("612345678901", m.referenceNo)
    }

    @Test fun iciciRefundIsMoneyIn() {
        val m = money("VM-ICICIT", "Refund of Rs.499.00 from AMAZON has been credited to your ICICI Bank Card XX5678 on 17-Dec-26.")
        assertEquals(TxnKind.REFUND, m.kind)
        assertEquals("Amazon", m.merchant)
        assertEquals("5678", m.last4)
    }

    /** #100: a payment worded as "credited to your credit card" is a card payment, not money in. Made-up text. */
    @Test fun paymentCreditedToACardIsACardPayment() {
        val m = money("AX-HDFCBK", "Payment of Rs.4,500.00 has been credited to your HDFC Bank Credit Card XX1234 on 19-12-26.")
        assertEquals(TxnKind.CARD_PAYMENT, m.kind)
        val salary = money("AX-HDFCBK", "Rs.50,000.00 credited to your A/c XX5678 on 01-12-26 by NEFT from EMPLOYER LTD.")
        assertEquals(TxnKind.INCOME, salary.kind)
    }

    @Test fun sbiCardSpendAndPayment() {
        val spend = money("BP-SBICRD", "Rs.799.00 spent on your SBI Credit Card ending 4321 at FLIPKART on 18/12/26. Trxn. not done by you? Report at sbicard.com/Dispute")
        assertEquals(TxnKind.EXPENSE, spend.kind)
        assertEquals("SBI Card", spend.bank)
        assertEquals("4321", spend.last4)
        assertEquals("Flipkart", spend.merchant)
        val paid = money(
            "BP-SBICRD",
            "We have received payment of Rs.15,000.00 towards your SBI Credit Card ending 4321 on 15/12/26. Your available limit is Rs.1,50,000.00.",
        )
        assertEquals(TxnKind.CARD_PAYMENT, paid.kind)
        assertEquals(1_500_000L, paid.amountPaise)
    }

    @Test fun sbiUpiWithoutRupeeSign() {
        val m = money(
            "VM-SBIUPI",
            "Dear UPI user A/C X9876 debited by 250.0 on date 18Dec26 trf to RAJU TEA STALL Refno 612345678901. If not u? call 1800111109. -SBI",
        )
        assertEquals(TxnKind.EXPENSE, m.kind)
        assertEquals(25_000L, m.amountPaise)
        assertEquals("SBI", m.bank)
        assertEquals("9876", m.last4)
        assertEquals("Raju Tea Stall", m.merchant)
        assertEquals("612345678901", m.referenceNo)
    }

    @Test fun axisCardMerchantOnItsOwnLine() {
        val m = money(
            "AX-AXISBK-S",
            "Spent INR 1,999.00\nAxis Bank Card no. XX7890\n18-12-26 19:32:10 IST\nAMAZON\nAvl Limit: INR 98,765.43\nNot you? SMS BLOCK 7890 to 919951860002",
        )
        assertEquals(199_900L, m.amountPaise)
        assertEquals("Axis Bank", m.bank)
        assertEquals("7890", m.last4)
        assertEquals("Amazon", m.merchant)
    }

    @Test fun axisUpiPath() {
        val m = money(
            "JD-AXISBK",
            "INR 500.00 debited\nA/c no. XX1234\n18-12-26, 10:15:20\nUPI/P2M/612345678901/SWIGGY\nNot you? SMS BLOCKUPI Cust ID to 919951860002\nAxis Bank",
        )
        assertEquals(TxnKind.EXPENSE, m.kind)
        assertEquals("1234", m.last4)
        assertEquals("Swiggy", m.merchant)
        assertEquals("612345678901", m.referenceNo)
    }

    @Test fun kotakUpiAndCard() {
        val upi = money("JD-KOTAKB-S", "Sent Rs.300.00 from Kotak Bank AC X5678 to swiggy@icici on 18-12-26.UPI Ref 612345678901. Not you, kotak.com/KBANKT/Fraud")
        assertEquals("Kotak", upi.bank)
        assertEquals("5678", upi.last4)
        assertEquals("swiggy@icici", upi.merchant)
        assertEquals("612345678901", upi.referenceNo)
        val card = money("VM-KOTAKB", "Rs.1500.00 spent on your Kotak Credit Card x4567 at CITY CINEMAS on 18/12/2026. Avl limit Rs.45,000.00")
        assertEquals(150_000L, card.amountPaise)
        assertEquals("4567", card.last4)
        assertEquals("City Cinemas", card.merchant)
    }

    @Test fun indusIndCard() {
        val m = money("VM-INDUSB", "INR 2,000.00 spent on IndusInd Card XX3456 on 18-12-2026 18:30:00 at EAZYDINER. Avl Lmt: INR 1,00,000.00")
        assertEquals("IndusInd Bank", m.bank)
        assertEquals("3456", m.last4)
        assertEquals("Eazydiner", m.merchant)
    }

    @Test fun cardBillPaidFromAccountIsNotASpend() {
        val m = money("AD-HDFCBK", "Rs 12,000.00 debited from A/c XX1234 towards your HDFC Bank Credit Card payment on 15-12-26.")
        assertEquals(TxnKind.CARD_PAYMENT, m.kind)
    }

    @Test fun atmWithdrawal() {
        assertEquals(TxnKind.ATM, money("VM-SBIINB", "Rs.5,000.00 withdrawn at ATM S1AB123 from A/c X9876 on 18Dec26.").kind)
    }

    @Test fun otpAndDeclinedAreIgnoredAndAStatementIsABill() {
        assertTrue(parse("VM-HDFCBK", "123456 is your OTP for txn of Rs.1,000 at AMAZON on HDFC Bank card 1234. Valid for 10 mins.") is SmsResult.Ignored)
        // From 0.8.0 a statement with amounts is a bill (sheet row 22), no longer just a reminder.
        assertTrue(parse("VM-HDFCBK", "Your HDFC Bank Credit Card XX1234 statement: Total due Rs.12,345.00, Min due Rs.620.00, Due date 05-Jan-27.") is SmsResult.Statement)
        assertTrue(parse("VM-ICICIT", "Txn of Rs.500 on your card XX1234 at ABC was declined due to insufficient balance.") is SmsResult.Ignored)
    }

    @Test fun promotionsAndOtherSendersAreNotBanks() {
        assertEquals(SmsResult.NotBank, parse("AD-HDFCBK-P", "Get cashback up to Rs.500 on your card. Apply now"))
        assertEquals(SmsResult.NotBank, parse("AX-SWIGGY", "Your order of Rs.240 is on the way"))
        assertEquals(SmsResult.NotBank, parse("+919876543210", "Sent Rs.100"))
    }

    @Test fun unreadableMoneySmsIsKeptForReview() {
        val r = parse("AX-AXISBK", "Rs 450 txn approved on card 9999")
        assertTrue(r is SmsResult.NotUnderstood, "got $r")
        assertEquals("Axis Bank", (r as SmsResult.NotUnderstood).bank)
    }

    @Test fun reviewTextMasksLongNumbers() {
        assertEquals("Call ••0808 ref ••8901 Rs 450", SmsParser.maskForReview("Call 7308080808 ref 612345678901 Rs 450"))
        // Second audit Y10: grouped card numbers are masked too (a made-up test number).
        assertEquals("Card ••1111 used", SmsParser.maskForReview("Card 4111 1111 1111 1111 used"))
        assertEquals("Card ••1111 used", SmsParser.maskForReview("Card 4111-1111-1111-1111 used"))
        // A date or a short amount is left alone.
        assertEquals("on 12 03 26 Rs 450", SmsParser.maskForReview("on 12 03 26 Rs 450"))
    }

    // An HDFC SMS format that 0.4.0 left unread, with every detail made up.
    @Test fun hdfcCardTxnByUpiWithNoDirectionWord() {
        val m = money(
            "VM-HDFCBK-S",
            "Txn Rs.735.00\nOn HDFC Bank Card 1234\nAt *ab12@pty\nby UPI 000011112222\nOn 12-12\nNot You?\nCall 18002586161/SMS BLOCK CC 1234 to 7308080808",
        )
        assertEquals(TxnKind.EXPENSE, m.kind)
        assertEquals(73_500L, m.amountPaise)
        assertEquals("HDFC Bank", m.bank)
        assertEquals("1234", m.last4)
        assertEquals("*ab12@pty", m.merchant)
        assertEquals("000011112222", m.referenceNo)
        assertTrue(m.viaCard)
    }

    @Test fun hdfcSmallCardTxnByUpi() {
        val m = money(
            "VM-HDFCBK-S",
            "Txn Rs.20.00\nOn HDFC Bank Card 1234\nAt *9876@hdfcb\nby UPI 000033334444\nOn 18-12\nNot You?\nCall 18002586161/SMS BLOCK CC 1234 to 7308080808",
        )
        assertEquals(2_000L, m.amountPaise)
        assertEquals("*9876@hdfcb", m.merchant)
    }

    @Test fun txnWithoutCardStaysNotUnderstood() {
        val r = parse("VM-HDFCBK-S", "Txn Rs.100.00 on your A/c 1234 noted. Ref 000011112222")
        assertTrue(r is SmsResult.NotUnderstood, "got $r")
    }

    @Test fun remindersAreKeptAsLeftovers() {
        val cases = mapOf(
            "Dear Customer, 1,200 reward points on your Card XX1234 will expire on 31-12-2026. Redeem now." to "reward points expiring",
            "Your policy renewal premium of Rs.12,345 is due on 05-01-2027 for policy no ending 1234." to "insurance renewal",
            "Refund initiated of Rs.499.00 to your Card XX1234. It will reflect in 5-7 days." to "refund pending",
            "Payment of Rs.5,000 for your HDFC Bank Credit Card XX1234 is due on 25-12-2026. Min due Rs.250." to "bill due",
        )
        cases.forEach { (body, reason) ->
            val r = parse("VM-HDFCBK-S", body)
            assertEquals(SmsResult.Ignored("HDFC Bank", reason), r, body)
            assertTrue(reason in SmsParser.LEFTOVER_REASONS)
        }
    }

    @Test fun transferToAnAccountNumberIsNotASpend() {
        val imps = money("VM-KOTAKB", "Rs.12500.00 debited from your A/c X5050 to A/c XX4321 by IMPS on 12-12-26. Ref 612345678901. Not you? kotak.com/fraud")
        assertEquals(TxnKind.TRANSFER, imps.kind)
        assertEquals("4321", imps.payeeLast4)
        assertEquals(null, imps.merchant)
        assertEquals("5050", imps.last4)

        // Only the account is named, no shop or person: an account number is never a shop name.
        val bare = money("VM-KOTAKB", "Rs.12500.00 debited from X5050 on 12-12-26. UPI Ref 612345678901")
        assertEquals(null, bare.merchant)
    }

    @Test fun moneyToAPersonOrShopStaysASpend() {
        val neft = money("AD-HDFCBK", "Rs.12000.00 debited from A/c **1234 by NEFT to RAMESH KUMAR on 12-12-26. Ref N123456789")
        assertEquals(TxnKind.EXPENSE, neft.kind)
        val upi = money("JD-KOTAKB-S", "Sent Rs.300.00 from Kotak Bank AC X5678 to swiggy@icici on 18-12-26.UPI Ref 612345678901.")
        assertEquals(TxnKind.EXPENSE, upi.kind)
        assertEquals(null, upi.payeeLast4)
    }

    @Test fun accountNumberOnlyReadsMaskedNumbers() {
        assertEquals("5050", SmsParser.accountNumberOnly("X5050"))
        assertEquals("1234", SmsParser.accountNumberOnly("A/c XX1234"))
        assertEquals(null, SmsParser.accountNumberOnly("SWIGGY"))
        assertEquals(null, SmsParser.accountNumberOnly("SHOP 1234"))
    }

    // ---- 0.8.0: statements, balances and limits (sheet rows 22, 23), rules from a file (row 21) ----

    private fun statement(sender: String, body: String): SmsResult.Statement {
        val r = parse(sender, body)
        assertTrue(r is SmsResult.Statement, "expected statement, got $r for: $body")
        return r as SmsResult.Statement
    }

    @Test fun cardStatementsBecomeBills() {
        val hdfc = statement(
            "VM-HDFCBK",
            "Statement for HDFC Bank Credit Card ending 1234 has been sent to your email. Total Amt Due: Rs 12,345.67, " +
                "Min Amt Due: Rs 620.00, Payment Due Date: 05-01-2027.",
        )
        assertEquals("1234", hdfc.last4)
        assertEquals(1_234_567L, hdfc.totalDuePaise)
        assertEquals(62_000L, hdfc.minDuePaise)
        assertEquals(java.time.LocalDate.of(2027, 1, 5), hdfc.dueDate)
        val sbi = statement(
            "AD-SBICRD",
            "Your SBI Card statement for card ending 5678 dated 12-Dec-26: Total Amount Due Rs 9,999.00; Minimum Amount Due Rs 500.00; Payment Due Date 01-Jan-27.",
        )
        assertEquals("5678", sbi.last4)
        assertEquals(999_900L, sbi.totalDuePaise)
        assertEquals(java.time.LocalDate.of(2027, 1, 1), sbi.dueDate)
        val icici = statement(
            "JD-ICICIB",
            "ICICI Bank Credit Card XX4321 Statement: Total Amount due: INR 3,210.00, Minimum Amount due: INR 160.00. Due by 05-JAN-27.",
        )
        assertEquals("4321", icici.last4)
        assertEquals(java.time.LocalDate.of(2027, 1, 5), icici.dueDate)
    }

    @Test fun statementWithoutAmountsStaysAReminder() {
        val r = parse("VM-HDFCBK", "Your HDFC Bank Credit Card statement has been emailed to you.")
        assertEquals(SmsResult.Ignored("HDFC Bank", "statement"), r)
    }

    @Test fun paymentReceivedIsNotAStatement() {
        val r = parse("VM-HDFCBK", "Payment of Rs 5,000.00 received towards your HDFC Bank Credit Card ending 1234. Total due Rs 2,000.00. Thank you.")
        assertTrue(r !is SmsResult.Statement, "got $r")
    }

    @Test fun balanceAndLimitAreRead() {
        val spend = money(
            "VM-HDFCBK-S",
            "Spent Rs.1,250.00 On HDFC Bank Card 1234 At SWIGGY On 2026-12-18:20:15:31 Bal Rs.45,678.00 Not You? Call 18002586161",
        )
        assertEquals(4_567_800L, spend.balancePaise)
        val upi = money("AD-SBIUPI", "Dear UPI user A/C X9876 debited by 250.0 on date 18Dec26 trf to SWIGGY Refno 612345678901. Avl Bal Rs 10,000.50")
        assertEquals(1_000_050L, upi.balancePaise)
        val card = money(
            "VM-AXISCC",
            "INR 999.00 spent on Axis Bank Card XX1111 at AMAZON on 18-12-26. Avl Lmt INR 50,000.00. Not you? SMS BLOCK 1111",
        )
        assertEquals(5_000_000L, card.availableLimitPaise)
        assertEquals(null, card.balancePaise)
    }

    @Test fun bundledRulesListBanksAndReminders() {
        val rules = SmsRules.bundled()
        assertTrue(rules.banks.any { it.code == "HDFCBK" && it.bank == "HDFC Bank" })
        assertTrue(rules.reminders.any { it.phrase == "otp" })
        assertEquals("Kotak", SmsParser.bankOf("VM-KOTAKB"))
    }

    // ---- 0.13.1 (U1): reminder words no longer drop real payments. All messages are made up. ----

    @Test fun wordsInsideShopNamesDontDropASpend() {
        // "otp" inside HOTPOT, "statement" style words inside names: whole words only.
        assertEquals(45_000L, money("VM-HDFCBK-S", "Spent Rs.450.00 On HDFC Bank Card 1234 At HOTPOT KITCHEN On 2026-12-18").amountPaise)
        assertEquals(129_900L, money("VM-HDFCBK-S", "Spent Rs.1,299.00 On HDFC Bank Card 1234 At FOOTPRINT SHOES On 2026-12-18").amountPaise)
    }

    @Test fun aReminderAfterThePaymentLeavesItIn() {
        val tails = listOf(
            "Never share your OTP with anyone.",
            "You are eligible for an EMI offer on this purchase.",
            "It will appear in your next statement.",
            "If txn failed, amount will be reversed in 5 days.",
            "In case of a failed transaction call us.",
            "Your 500 points will expire on 31-12-2026.",
        )
        tails.forEach { tail ->
            val m = money("VM-ICICIT", "INR 750.00 spent on ICICI Bank Card XX4321 at ABC STORE on 18-Dec-26. $tail")
            assertEquals(75_000L, m.amountPaise, tail)
            assertEquals(TxnKind.EXPENSE, m.kind, tail)
        }
    }

    @Test fun anOtpIsSkippedOnlyWhenItCarriesACode() {
        val withCode = listOf(
            "OTP 482913 for txn of Rs.2,000 at SHOP on your card XX1234. Do not share.",
            "Your one time password is 482913 for payment of Rs 2,000.",
            "OTP for txn of Rs.2,000 debited on card XX1234 is 482913. Valid 5 mins.",
            "482913 is the verification code for Rs.2,000 paid on card XX1234.",
        )
        withCode.forEach { body ->
            assertEquals(SmsResult.Ignored("HDFC Bank", "one-time password"), parse("VM-HDFCBK", body), body)
        }
        // A phone number after "OTP" is not a code.
        val m = money("VM-HDFCBK", "Rs.300.00 debited from A/c XX1234 to SHOP on 18-12-26. Not you? Never share OTP 18002586161 is our helpline.")
        assertEquals(30_000L, m.amountPaise)
    }

    @Test fun aFailureMentionedAfterThePaymentGoesToReview() {
        val r = parse("VM-HDFCBK", "Rs.900.00 debited from A/c XX1234 to SHOP on 18-12-26. Transaction failed, amount will be refunded.")
        assertTrue(r is SmsResult.NotUnderstood, "got $r")
        // In the payment's own sentence it is still a declined payment.
        val declined = parse("VM-HDFCBK", "Rs.900.00 debit on card XX1234 declined at SHOP.")
        assertEquals(SmsResult.Ignored("HDFC Bank", "declined payment"), declined)
    }

    @Test fun messagesThatAreNotPaymentsAreStillSkipped() {
        assertEquals(SmsResult.Ignored("HDFC Bank", "offer"), parse("VM-HDFCBK", "You are eligible for a pre-approved loan of Rs 5,00,000. Apply now."))
        assertEquals(SmsResult.Ignored("HDFC Bank", "future debit notice"), parse("VM-HDFCBK", "Rs 1,500 will be debited from A/c XX1234 on 05-01-27 for your SIP."))
        assertEquals(SmsResult.Ignored("HDFC Bank", "payment request"), parse("VM-HDFCBK", "ABC has requested money of Rs 200 on UPI. Pay or decline in your app."))
    }

    // ---- 0.14.0 (#127-#131): bill-due wording, card payment thanks, standing instructions, offers. Made up. ----

    @Test fun billDueWithoutTotalDueWordsIsACardBill() {
        val b = statement(
            "VM-INDUSB",
            "INR 1,234.00 due on your Indusind Bank Credit Card XX1111 by 04/01/27. Min. Due: INR 60.00. If dues unpaid or over limit, click here to pay online.",
        )
        assertEquals(123_400L, b.totalDuePaise)
        assertEquals(6_000L, b.minDuePaise)
        assertEquals("1111", b.last4)
        assertEquals(java.time.LocalDate.of(2027, 1, 4), b.dueDate)
    }

    @Test fun thanksForYourCardPaymentIsACardBillPayment() {
        val m = money("VM-INDUSB", "Dear Customer, thank you for your Payment of INR 2,000.00 towards your IndusInd Bank Credit Card on 04/12/2026 - IndusInd Bank")
        assertEquals(TxnKind.CARD_PAYMENT, m.kind)
        assertEquals(200_000L, m.amountPaise)
    }

    @Test fun standingInstructionChargeIsASpendAtTheMerchant() {
        val m = money(
            "VM-ICICIT",
            "We have successfully processed payment of INR 123.40 to Merchant Bookshop, as per Standing Instruction Ab12Cd on 03/12/2026 for ICICI Bank Credit Card 4321. To manage your Standing Instructions, visit the bank website. Call 1800 000 0000 for queries.",
        )
        assertEquals(TxnKind.EXPENSE, m.kind)
        assertEquals(12_340L, m.amountPaise)
        assertEquals("4321", m.last4)
        assertTrue(m.merchant?.contains("Bookshop", ignoreCase = true) == true, "merchant ${m.merchant}")
    }

    @Test fun offersNoticesAndWarningsAreNotMoney() {
        listOf(
            "Convert your purchase of Rs 5,000 on Card XX1111 to EMI. Reply EMI.",
            "Important: Proceed to convert outstanding INR 5000 on Credit Card xx1111 to Easy EMIs. Confirm now.",
            "You're eligible: INR 5000.50 credit Card outstanding can now be converted into Easy EMIs here.",
            "Manage spends effectively by increasing the limit on ICICI Bank Credit Card XX1111 from Rs 1,00,000 to Rs 2,00,000. SMS CRLIM to raise the limit",
            "Dear Cardholder, your payment e-Mandate set at merchant platform with your credit card ending 1111 has been registered. e-Mandate Limit Amount (INR): 399.00. Please note that you have authorised debit of 2.00 from your account.",
            "Never update your KYC or enter credit card details / OTP on unknown links received over WhatsApp or SMS.",
            "Update! From 1 Jan 2027, the bank will stop UPI SMS alerts up to Rs.500. All UPI email alerts continue.",
        ).forEach { body ->
            val r = parse("VM-ICICIT", body)
            assertTrue(r is SmsResult.Ignored, "expected skipped, got $r for: $body")
        }
    }

    @Test fun aLoanEmiDebitIsStillASpend() {
        assertEquals(250_000L, money("VM-HDFCBK", "Rs.2,500.00 debited from A/c XX1234 for EMI of loan ending 5678 on 05-12-26.").amountPaise)
    }

    // ---- 0.15.0: FASTag (Don's default: the toll is the spend, a top-up is not). Made-up vehicle and numbers. ----

    @Test fun aFastagTollIsTheSpendAndATopUpIsNot() {
        val toll = money("VM-AIRBNK", "Airtel Payments Bank NETC FASTag payment for AB12CD3456 with Rs.120.00 on 09-11-2026 is successful, Txn ID - 000111. Not You?Call 0000 - Airtel Payments Bank")
        assertEquals(TxnKind.WALLET_EXPENSE, toll.kind)
        assertEquals(12_000L, toll.amountPaise)
        assertEquals("FASTag toll", toll.merchant)
        val topUp = money("VM-HDFCBK", "Rs.500.00 debited from A/c XX1234 for FASTag recharge of vehicle AB12CD3456 on 10-11-26. Ref 612345678901")
        assertEquals(TxnKind.WALLET_RECHARGE, topUp.kind)
        assertTrue(!topUp.kind.isSpend)
    }
}
