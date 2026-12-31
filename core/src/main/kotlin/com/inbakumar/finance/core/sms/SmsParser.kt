package com.inbakumar.finance.core.sms

import com.inbakumar.finance.core.model.TxnKind

/** One SMS as the phone's inbox holds it. [id] is the inbox's own row id. */
data class SmsMessage(val id: Long, val sender: String, val body: String, val timeMillis: Long)

/** What one SMS turned out to be. */
sealed interface SmsResult {
    /** Money moved: a spend, money in, a card bill payment or a cash withdrawal. */
    data class Money(
        val kind: TxnKind,
        val amountPaise: Long,
        val bank: String,
        /** Last 3 or 4 digits of the account or card, never more. */
        val last4: String?,
        /** Shop, person or UPI handle, with long digit runs (phone numbers) masked. */
        val merchant: String?,
        val referenceNo: String?,
        val viaCard: Boolean,
        /**
         * Last digits of the account the money went to, when the SMS names only an account number
         * and no shop or person ("to A/c XX5050"). The app marks it a transfer between Don's own
         * accounts when these digits are one of his.
         */
        val payeeLast4: String? = null,
        /** The account balance the SMS gives after this payment, when it gives one (sheet row 23). */
        val balancePaise: Long? = null,
        /** The card's available limit the SMS gives, when it gives one (sheet row 23). */
        val availableLimitPaise: Long? = null,
        /**
         * 1.1.1 (R1): a spend in another currency ("USD 20.00") with no rupee value in the SMS. Then
         * [amountPaise] holds the foreign amount in its own minor units, never rupees, and the app asks
         * Don for the rupee value before it counts.
         */
        val foreignCurrency: String? = null,
        /** 1.1.1 (R5): the SMS is about a debit card, so its balance belongs to the account behind the card. */
        val debitCard: Boolean = false,
    ) : SmsResult

    /**
     * A card statement (sheet row 22): what is due and by when. [dueDate] is null when the SMS
     * gives none. Becomes a card bill reminder in the app.
     */
    data class Statement(
        val bank: String,
        val last4: String?,
        val totalDuePaise: Long,
        val minDuePaise: Long?,
        val dueDate: java.time.LocalDate?,
    ) : SmsResult

    /** From a bank and about money, but no rule here could read it. Kept for Don to see. */
    data class NotUnderstood(val bank: String, val reason: String) : SmsResult

    /** From a bank but not a transaction: OTP, bill due, statement, offer, declined payment. */
    data class Ignored(val bank: String, val reason: String) : SmsResult

    /** Not from a bank, or a promotional sender. */
    data object NotBank : SmsResult
}

/**
 * Reads Indian bank and card SMS on the phone. Written from the common formats of HDFC, ICICI,
 * SBI and SBI Card, Axis, Kotak and IndusInd (common Indian banks) and a few others; anything with an
 * amount and money words that it can't read is returned as [SmsResult.NotUnderstood], never dropped.
 */
object SmsParser {
    /**
     * Goes up whenever the rules read more formats. The app then reads again the SMS it marked
     * "Not understood", so a fixed format is picked up without Don doing anything.
     * 2: HDFC "Txn Rs… On HDFC Bank Card… At <UPI id> by UPI" card spends (19 Dec 2026).
     * 3: transfers to an account number (NEFT, IMPS, RTGS, "to A/c XX1234") read as transfers, not spends.
     * 4: card statements read as bills, balances and available limits read (0.8.0); rules in a data file.
     * 5: payments credited to a credit card read as card payments, not money in (0.10.0, #100).
     * 6: reminder words no longer drop a real payment (0.13.1, U1). Words match whole words only, an OTP
     *    is skipped only when it carries a code, and a reminder after the payment's own sentence
     *    ("never share your OTP", "it will show in your statement") leaves the payment in. Bank SMS
     *    skipped in the last [REREAD_SKIPPED_DAYS] days are read again once.
     * 8: FASTag: a toll paid from the FASTag wallet is a spend, a top-up into FASTag is not (0.15.0).
     * 7: card bills worded "amount due on your card by date", card bill payment thanks, standing-instruction
     *    charges, and more offers and notices (limit raise, EMI conversion, mandate set-up, warnings) (0.14.0, #127-#131).
     * 9: 1.1.1 money fixes. A limit or balance is never read as the amount (R1); a spend in another currency
     *    waits for its rupee value (R1); a refund or cashback to a card is money in, not a card bill payment
     *    (R2); a card bill paid through CRED is a card bill payment, and a SIP, fixed deposit or loan EMI is
     *    money saved or repaid, not spending (R4); a debit card's balance is marked as such (R5).
     */
    const val VERSION = 9

    /** How far back a rules update reads again the bank SMS it skipped before (0.13.1, U1). */
    const val REREAD_SKIPPED_DAYS = 60

    /**
     * Bank SMS that are not money but are worth passing on to Don's assistant: what each
     * [SmsResult.Ignored] reason means as a reminder. OTPs, offers and declined payments are not here.
     */
    val LEFTOVER_REASONS = setOf(
        "bill due", "statement", "reward points expiring", "insurance renewal", "refund pending",
    )

    /** DLT sender codes (the part after "XX-") to the bank's name, and reminder phrases, from sms/sms-rules.json. */
    private val rules = SmsRules.bundled()
    private val banks = rules.banks.map { it.code to it.bank }

    /** Each reminder phrase as a whole-word match: "otp" never matches inside "HOTPOT" (U1). */
    private val ignore = rules.reminders.map { wholeWords(it.phrase) to it.kind }

    private fun wholeWords(phrase: String) = Regex("""(?<![a-z0-9])""" + Regex.escape(phrase) + """(?![a-z0-9])""")

    private const val OTP_KIND = "one-time password"
    private val failureKinds = setOf("declined payment", "failed payment")
    private const val CODE_WORDS =
        """(?:otp|one time password|one-time password|verification code|passcode|security code|login code|authentication code)"""

    /** An SMS that carries a one-time code. Only these are skipped as OTPs; a warning about OTPs is not one. */
    private val otpCodeRes = listOf(
        Regex("""\b$CODE_WORDS\b\s*(?:is|:|-|=)?\s*:?\s*\d{4,8}\b"""),
        Regex("""\b\d{4,8}\b\s*(?:is|as)\s+(?:your|the)\b(?:[^.]|\.(?=\d)){0,30}?\b$CODE_WORDS\b"""),
        Regex("""\b$CODE_WORDS\b(?:[^.]|\.(?=\d)){0,60}?\bis\s*:?\s*\d{4,8}\b"""),
    )

    /** "If the txn failed…", "in case of a failed payment…": a failure word that only says what would happen. */
    private val conditionalBefore = Regex("""\b(?:if|in case|incase|case of|for any)\b[^.]{0,30}$""")

    /** A sentence break in the SMS text. "Rs. 450" is not one: a capital letter must follow. */
    private val sentenceBreak = Regex("""(?<=[A-Za-z0-9)\]])[.!?]\s+(?=[A-Z])""")

    private val amountRe = Regex(
        """(?:rs\.?|inr|₹)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)|(?:debited|credited)\s+(?:by|with|for)\s+(?:rs\.?|inr|₹)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE,
    )
    private val outWords = Regex("""\b(debited|spent|paid|withdrawn|purchase|used for|sent|transferred|deducted|debit|processed payment)\b""", RegexOption.IGNORE_CASE)
    /**
     * FASTag (0.15.0, Don's default): a toll paid from the FASTag wallet is the spend ("NETC FASTag payment
     * for <vehicle> … is successful"); putting money into FASTag is a wallet top-up, not a spend.
     */
    private val fastagTollRe = Regex("""\bfastag\b.{0,40}\b(?:payment|toll|deducted|charged)\b""", RegexOption.IGNORE_CASE)
    private val fastagTopUpRe = Regex("""\bfastag\b.{0,80}\b(?:recharge|recharged|top ?up|topped up|loaded|load money|added)\b|\b(?:recharge|top ?up)\b.{0,60}\bfastag\b""")

    /** "Thank you for your payment of INR … towards your credit card" (#129): a card bill payment. */
    private val thanksPayRe = Regex("""\bthank you for (?:your |the )?payment\b""", RegexOption.IGNORE_CASE)

    /** "Processed payment of INR … to Merchant …, as per Standing Instruction" (#128): a card charge by mandate. */
    private val standingSpendRe = Regex("""\bprocessed payment\b.{0,80}\bstanding instruction""")
    private val inWords = Regex("""\b(credited|received|deposited|refund|refunded|reversed|reversal|cashback)\b""", RegexOption.IGNORE_CASE)
    /**
     * HDFC's card alert with no direction word: "Txn Rs.735.00 On HDFC Bank Card 1234 At <UPI id>
     * by UPI <ref> On 12-12". A "Txn" on a card is always money going out.
     */
    private val cardTxnRe = Regex("""^\s*txn\s+(?:of\s+)?(?:rs\.?|inr|₹)\s*[0-9][0-9,]*(?:\.[0-9]{1,2})?\s+on\s+[a-z ]{0,30}\bcard\b""", RegexOption.IGNORE_CASE)
    private val pointsExpiryRe = Regex("""\bpoints?\b.{0,80}\bexpir""")
    private val moneyWords = Regex("""\b(txn|transaction|a/c|acct|account|card|upi)\b""", RegexOption.IGNORE_CASE)
    private val last4Re = Regex(
        """(?:a/c|a/c no\.?|ac|acct|account|card(?: no\.?)?|ending(?: with)?)\s*(?:no\.?\s*)?[xX*•]*\s*(\d{3,4})\b""",
        RegexOption.IGNORE_CASE,
    )
    private val maskedDigitsRe = Regex("""[xX*•]{1,}(\d{3,4})\b""")
    private val refRe = Regex(
        """(?:upi\s*ref(?:erence)?(?:\s*no)?|ref(?:erence)?\s*no|refno|ref|rrn|txn\s*id|upi)[\s.:#-]*([a-z0-9]{6,})""",
        RegexOption.IGNORE_CASE,
    )
    private val upiPathRe = Regex("""UPI/P2[AM]/(\d{6,})/([^/\n]+?)\s*(?:\n|$)""", RegexOption.IGNORE_CASE)
    private val merchantRes = listOf(
        // A standing-instruction charge: "to Merchant Amazon, as per Standing Instruction".
        Regex("""\bto\s+merchant\s+([A-Za-z0-9][A-Za-z0-9 &'._@*-]{1,40}?)(?=,|\.\s|\.$|\s+as per|\s+on\b|$)""", RegexOption.IGNORE_CASE),
        // A UPI id paid with a card: "At *ab12@pty by UPI". The bank masks part of it already.
        Regex("""\bat\s+(\*?[A-Za-z0-9][A-Za-z0-9._@*-]{1,40}?)\s+by\s+upi\b""", RegexOption.IGNORE_CASE),
        Regex(""";\s*([A-Za-z0-9][A-Za-z0-9 &'._@*-]{1,40}?)\s+credited""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:trf to|transferred to)\s+([A-Za-z0-9][A-Za-z0-9 &'._@*-]{1,40}?)(?=\s+ref|\s+on\b|\.|,|$)""", RegexOption.IGNORE_CASE),
        Regex("""\bat\s+([A-Za-z0-9][A-Za-z0-9 &'._@*/-]{1,40}?)(?=\s+on\b|\s+via\b|\.\s|\.$|,|\s+avl|\s+avbl|\s+ref|\s+bal|$)""", RegexOption.IGNORE_CASE),
        Regex("""\bto\s+(?:vpa\s+)?([A-Za-z0-9][A-Za-z0-9 &'._@*-]{1,40}?)(?=\s+on\b|\s+via\b|\.\s|\.$|,|\s+ref|\s+upi|$)""", RegexOption.IGNORE_CASE),
        Regex("""\d{2}-[A-Za-z]{3}-\d{2,4}\s+(?:on|at)\s+([A-Za-z0-9][A-Za-z0-9 &'._@*-]{1,40}?)(?=\.\s|\.$|,|$)""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:from|by)\s+(?:vpa\s+)?([A-Za-z0-9][A-Za-z0-9 &'._@*-]{1,40}?)(?=\s+on\b|\s+via\b|\.\s|\.$|,|\s+\(|\s+ref|\s+has|\s+upi|$)""", RegexOption.IGNORE_CASE),
        Regex("""\binfo:?\s*([A-Za-z0-9][A-Za-z0-9 &'._@*/-]{1,40}?)(?=\.\s|\.$|,|$)""", RegexOption.IGNORE_CASE),
    )
    /** Words that show the "merchant" found is part of the bank's own wording. */
    private val notMerchant = Regex(
        """^(your|you|the|a/c|ac|account|card|hdfc|icici|sbi|axis|kotak|indusind|bank|credit card|debit card|upi|neft|imps|date|rs|inr)\b""",
        RegexOption.IGNORE_CASE,
    )

    /** The bank behind [sender], or null when it isn't a known bank's transactional sender. */
    fun bankOf(sender: String): String? {
        val code = sender.uppercase().trim()
        // DLT headers end in -P for promotions; those are never transactions.
        if (code.endsWith("-P")) return null
        val core = code.split('-').firstOrNull { part -> banks.any { part.contains(it.first) } } ?: return null
        return banks.first { core.contains(it.first) }.second
    }

    fun parse(sms: SmsMessage): SmsResult {
        val bank = bankOf(sms.sender) ?: return SmsResult.NotBank
        val text = sms.body.replace(Regex("""\s+"""), " ").trim()
        val lower = text.lowercase()
        // Only an SMS that carries a code is an OTP; it is skipped and its text never kept.
        if (otpCodeRes.any { it.containsMatchIn(lower) }) return SmsResult.Ignored(bank, OTP_KIND)

        // R1: a limit, balance or outstanding figure is never the amount moved.
        val notAmount = (limitRe.findAll(text) + balanceRe.findAll(text) + outstandingRe.findAll(text)).map { it.range }.toList()
        val amountMatch = amountRe.findAll(text).firstOrNull { m -> notAmount.none { r -> m.range.first in r || r.first in m.range } }
        val foreign = foreignIn(text)
        val outMatch = outWords.find(text) ?: fastagTollRe.find(text)
        val inMatch = inWords.find(text) ?: thanksPayRe.find(text)
        val cardTxn = cardTxnRe.find(text)
        val outAt = outMatch?.range?.first ?: cardTxn?.let { 0 }
        val inAt = inMatch?.range?.first

        // A payment (an amount and a direction) is judged by its own sentence only: a reminder, offer or
        // warning after it doesn't drop it (U1). Anything else is judged by its whole text, as before.
        val head = if (amountMatch != null && (outAt != null || inAt != null)) {
            val directionEnd = listOfNotNull(outMatch?.range?.last, inMatch?.range?.last, cardTxn?.range?.last).min()
            val from = maxOf(amountMatch.range.last, directionEnd)
            lower.substring(0, sentenceBreak.find(text, from)?.range?.first ?: text.length)
        } else lower
        val tail = lower.substring(head.length)

        if (pointsExpiryRe.containsMatchIn(head)) return SmsResult.Ignored(bank, "reward points expiring")
        statementOf(bank, text, lower)?.let { return it }
        ignore.firstOrNull { (re, kind) -> kind != OTP_KIND && found(re, kind, head) }
            ?.let { return SmsResult.Ignored(bank, it.second) }
        // A payment that says further on that it failed or was declined: Don checks it, rather than it being dropped or counted.
        if (tail.isNotEmpty() && ignore.any { (re, kind) -> kind in failureKinds && found(re, kind, tail) }) {
            return SmsResult.NotUnderstood(bank, "payment may have failed")
        }
        // R1: a spend in another currency. A rupee figure right after it ("USD 20.00 (INR 1,705.32)") is its
        // rupee value; otherwise the rupee value isn't in the SMS and Don is asked for it.
        val foreignOnly = foreign != null && outAt != null &&
            (amountMatch == null || amountMatch.range.first > foreign.range.last + 30)
        if (foreignOnly) {
            val code = foreign!!.code
            val minor = toPaise(foreign.number) ?: return SmsResult.NotUnderstood(bank, "foreign amount unreadable")
            if (minor <= 0) return SmsResult.NotUnderstood(bank, "foreign amount unreadable")
            val last4 = (last4Re.find(text)?.groupValues?.get(1) ?: maskedDigitsRe.find(text)?.groupValues?.get(1))?.takeLast(4)
            val shop = (findMerchant(text) ?: lineMerchant(sms.body))?.let { com.inbakumar.finance.core.names.ShopName.tidy(it) }?.let(::cleanMerchant)
            return SmsResult.Money(
                TxnKind.EXPENSE, minor, bank, last4, shop, null, Regex("""\bcard\b""").containsMatchIn(lower), null,
                foreignCurrency = code,
            )
        }
        if (amountMatch == null) {
            val onlyLimit = notAmount.isNotEmpty() && amountRe.containsMatchIn(text)
            return when {
                // R1: the only figure is a limit or balance: not readable as a payment, kept for Don.
                outAt != null || inAt != null -> SmsResult.NotUnderstood(bank, if (onlyLimit) MoneyFixes.ONLY_LIMIT else "no amount found")
                // A balance or limit notice with no direction is judged as before 1.1.1.
                onlyLimit && moneyWords.containsMatchIn(text) -> SmsResult.NotUnderstood(bank, "can't tell money in from money out")
                onlyLimit -> SmsResult.Ignored(bank, "no transaction words")
                else -> SmsResult.Ignored(bank, "no amount")
            }
        }
        if (outAt == null && inAt == null) {
            return if (moneyWords.containsMatchIn(text)) SmsResult.NotUnderstood(bank, "can't tell money in from money out")
            else SmsResult.Ignored(bank, "no transaction words")
        }
        val amountText = amountMatch.groupValues[1].ifEmpty { amountMatch.groupValues[2] }
        val amountPaise = toPaise(amountText) ?: return SmsResult.NotUnderstood(bank, "amount unreadable")
        if (amountPaise <= 0) return SmsResult.Ignored(bank, "zero amount")

        val out = when {
            outAt == null -> false
            inAt == null -> true
            else -> outAt < inAt
        }
        val viaCard = Regex("""\bcard\b""", RegexOption.IGNORE_CASE).containsMatchIn(text)
        val kind = when {
            // A standing-instruction charge names the card it went on ("for … Credit Card"): a spend, not a card bill payment.
            out && standingSpendRe.containsMatchIn(lower) -> TxnKind.EXPENSE
            // R4: money out to CRED pays a card bill; a SIP, fund, fixed deposit or other investment is saved;
            // a loan EMI is a repayment. None of them is spending. Only the payment's own sentence is read,
            // so an EMI offer after a spend ("convert to EMI") doesn't change it.
            out && credRe.containsMatchIn(head) -> TxnKind.CARD_PAYMENT
            out && (depositRe.containsMatchIn(head) || com.inbakumar.finance.core.classify.InvestmentRule.isInvestment(null, head)) -> TxnKind.INVESTED
            out && emiRe.containsMatchIn(head) -> TxnKind.LOAN_EMI
            // R2: a refund or cashback to a card is money back, never a card bill payment, or a bill looks paid.
            !out && refundWordsRe.containsMatchIn(head) -> if (head.contains("cashback") && !head.contains("refund")) TxnKind.CASHBACK else TxnKind.REFUND
            !out && lower.contains("payment") && viaCard && (lower.contains("towards") || lower.contains("received")) -> TxnKind.CARD_PAYMENT
            // "Payment of Rs … credited to your … Credit Card" (#100): money into a card is a bill payment, never money in.
            !out && cardCreditRe.containsMatchIn(lower) -> TxnKind.CARD_PAYMENT
            out && Regex("""(towards|for) (your )?[\w ]{0,20}credit card|card bill|cc payment""").containsMatchIn(lower) -> TxnKind.CARD_PAYMENT
            out && lower.contains("atm") && lower.contains("withdrawn") -> TxnKind.ATM
            out -> TxnKind.EXPENSE
            lower.contains("refund") || lower.contains("reversed") || lower.contains("reversal") -> TxnKind.REFUND
            lower.contains("cashback") -> TxnKind.CASHBACK
            else -> TxnKind.INCOME
        }
        val upiPath = upiPathRe.find(sms.body)
        val found = (upiPath?.groupValues?.get(2) ?: findMerchant(text) ?: lineMerchant(sms.body))
            ?.let { raw -> if (accountNumberOnly(raw.trim()) != null) raw else com.inbakumar.finance.core.names.ShopName.tidy(raw) }
            ?.let(::cleanMerchant)
        val last4 = (last4Re.find(text)?.groupValues?.get(1) ?: maskedDigitsRe.find(text)?.groupValues?.get(1))?.takeLast(4)
        val ref = upiPath?.groupValues?.get(1) ?: refRe.findAll(text).map { it.groupValues[1] }.firstOrNull { it.any(Char::isDigit) }
        // A "merchant" that is only a masked account number ("X5050") is an account, never a shop.
        val accountOnly = found?.let { accountNumberOnly(it) }
        val merchant = if (accountOnly != null) null else found
        val payeeLast4 = accountOnly ?: if (out) transferToAccountRe.find(text)?.groupValues?.get(1)?.takeLast(4) else null
        val transferKind = out && kind == TxnKind.EXPENSE && upiPath == null &&
            (accountOnly != null || (payeeLast4 != null && transferWordsRe.containsMatchIn(lower)))
        val fastag = Regex("""\bfastag\b""").containsMatchIn(lower) && out
        val finalKind = when {
            fastag && fastagTopUpRe.containsMatchIn(lower) -> TxnKind.WALLET_RECHARGE
            fastag -> TxnKind.WALLET_EXPENSE
            transferKind -> TxnKind.TRANSFER
            else -> kind
        }
        return SmsResult.Money(
            finalKind, amountPaise, bank, last4, if (fastag) (if (finalKind == TxnKind.WALLET_EXPENSE) "FASTag toll" else "FASTag top-up") else merchant,
            ref?.takeLast(20), viaCard, if (fastag) null else payeeLast4,
            balancePaise = balanceRe.find(text)?.let { toPaise(it.groupValues[1]) },
            availableLimitPaise = limitRe.find(text)?.let { toPaise(it.groupValues[1]) },
            debitCard = debitCardRe.containsMatchIn(lower),
        )
    }

    /** R1: a figure in another currency ("USD 20.00", "AED 45", "$20"): where it is, its currency code and number. */
    private class Foreign(val range: IntRange, val code: String, val number: String)

    private val foreignCodeRe = Regex(
        """\b(usd|eur|gbp|aed|sgd|aud|cad|jpy|chf|sar|qar|thb|myr|hkd|nzd|cny|kwd|omr|bhd|lkr|npr|idr|vnd|php|krw|zar|try)\s*\.?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val foreignSymbolRe = Regex("""([${'$'}€£])\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""")
    private val symbolCurrency = mapOf("${'$'}" to "USD", "€" to "EUR", "£" to "GBP")

    private fun foreignIn(text: String): Foreign? {
        val code = foreignCodeRe.find(text)?.let { Foreign(it.range, it.groupValues[1].uppercase(), it.groupValues[2]) }
        val symbol = foreignSymbolRe.find(text)?.let { Foreign(it.range, symbolCurrency.getValue(it.groupValues[1]), it.groupValues[2]) }
        return listOfNotNull(code, symbol).minByOrNull { it.range.first }
    }

    /** R1: "Total outstanding Rs …", "O/s Rs …": what is owed on the card, never the amount moved. */
    private val outstandingRe = Regex(
        """\b(?:total\s+)?(?:outstanding|o/s|amt\s+due|amount\s+due|total\s+due)\s*(?:amt\.?|amount)?\s*(?:is|of|:|-)?\s*(?:rs\.?|inr|₹)\s*[0-9][0-9,]*(?:\.[0-9]{1,2})?""",
        RegexOption.IGNORE_CASE,
    )

    /** R4: CRED, the card bill app, whole word only ("credited" never matches). */
    private val credRe = Regex("""(?<![a-z0-9])cred(?:\s*club)?(?![a-z0-9])""")
    private val depositRe = Regex("""\b(?:fixed deposit|term deposit|recurring deposit|fd booking|fd opened|fd a/c|fd account|new fd|towards fd|to fd|for fd)\b""")
    private val emiRe = Regex("""\b(?:emi|loan)\b""")
    private val refundWordsRe = Regex("""\b(?:refund|refunded|cashback)\b""")
    private val debitCardRe = Regex("""\bdebit\s*card\b""")

    /** R7: a business sender's header ("AD-XYZBNK-S"): two letters, a dash, six letters or digits, maybe a type. */
    private val dltSenderRe = Regex("""^[A-Z]{2}-([A-Z0-9]{6})(?:-[STGP])?$""")
    private val unknownMoneyRe = Regex("""\b(debited|credited|withdrawn|spent on)\b""")
    private val unknownAccountRe = Regex("""\b(a/c|acct|account|card|upi)\b""")

    /**
     * 1.1.1 (R7): the header of a business sender that is not on the bank list but whose SMS reads like a
     * bank's money message (an amount and account or payment words, and no one-time code). Such an SMS is
     * kept in Not understood with this header, so a missed bank is never invisible. Null otherwise.
     */
    fun unknownBankSender(sms: SmsMessage): String? {
        if (bankOf(sms.sender) != null) return null
        val code = dltSenderRe.matchEntire(sms.sender.uppercase().trim())?.groupValues?.get(1) ?: return null
        if (sms.sender.uppercase().trim().endsWith("-P")) return null
        val lower = sms.body.replace(Regex("""\s+"""), " ").lowercase()
        if (otpCodeRes.any { it.containsMatchIn(lower) }) return null
        // A shop's order message says "paid"; a bank says "debited from your a/c" or "credited to your account".
        if (!amountRe.containsMatchIn(sms.body) || !unknownMoneyRe.containsMatchIn(lower) || !unknownAccountRe.containsMatchIn(lower)) return null
        if (utilityBill(sms) != null) return null
        return code
    }

    private val billWordsRe = Regex("""\b(bill|electricity|power|energy|gas|water)\b""")
    private val billAmountRe = Regex(
        """\b(?:bill\s*(?:amount|amt\.?|of)|amount\s*(?:due|payable)|amt\s*due|net\s*payable|total\s*payable|payable\s*amount)\s*(?:is|of|:|-)?\s*(?:rs\.?|inr|₹)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE,
    )
    private val consumerRe = Regex("""\b(?:consumer|ca|k|account|acct|a/c|bp|customer|service)\s*(?:no\.?|number|id)?\s*[:.-]?\s*[xX*]*(\d{4,})""", RegexOption.IGNORE_CASE)
    private val paidBillRe = Regex("""\b(received|paid|payment of|thank you|successful)\b""")

    /**
     * 1.1.1 (R10): an electricity, gas or water bill from the company's own sender (not a bank): the
     * amount due and the due date become a bill with a reminder. [SmsResult.Statement.bank] is the
     * sender's header, [SmsResult.Statement.last4] the last 4 digits of the consumer number when given.
     * A payment receipt is not a bill. Null when the SMS isn't one.
     */
    fun utilityBill(sms: SmsMessage): SmsResult.Statement? {
        if (bankOf(sms.sender) != null) return null
        val header = sms.sender.uppercase().trim()
        val code = dltSenderRe.matchEntire(header)?.groupValues?.get(1) ?: return null
        if (header.endsWith("-P")) return null
        val text = sms.body.replace(Regex("""\s+"""), " ").trim()
        val lower = text.lowercase()
        if (!billWordsRe.containsMatchIn(lower) || paidBillRe.containsMatchIn(lower)) return null
        val total = billAmountRe.find(text)?.let { toPaise(it.groupValues[1]) }?.takeIf { it > 0 } ?: return null
        val due = (dueDateRe.find(text) ?: byDateRe.find(text))?.let { m -> dateOf(m.groupValues[1], m.groupValues[2], m.groupValues[3]) } ?: return null
        val consumer = consumerRe.find(text)?.groupValues?.get(1)?.takeLast(4)
        return SmsResult.Statement(code, consumer, total, null, due)
    }

    /** [re] found in [part], leaving out a failure word that only says what would happen ("if it failed"). */
    private fun found(re: Regex, kind: String, part: String): Boolean =
        re.findAll(part).any { m -> kind !in failureKinds || !conditionalBefore.containsMatchIn(part.substring(0, m.range.first)) }

    private const val AMOUNT ="""(?:rs\.?|inr|₹)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
    private val balanceRe = Regex(
        """\b(?:(?:avl|avbl|available|avail|clear|closing)\.?\s*)?bal(?:ance)?\.?\s*(?:is|:|-)?\s*(?:in\s+a/c[^:]{0,20}:?)?\s*""" + AMOUNT,
        RegexOption.IGNORE_CASE,
    )
    private val limitRe = Regex(
        """\b(?:avl|avbl|available|avail)\.?\s*(?:credit\s*|cr\.?\s*)?(?:lmt|limit)\.?\s*(?:is|:|-)?\s*""" + AMOUNT,
        RegexOption.IGNORE_CASE,
    )
    private val totalDueRe = Regex(
        """\btotal\s*(?:amt\.?|amount)?\s*due\s*(?:is|of|:|-)?\s*""" + AMOUNT,
        RegexOption.IGNORE_CASE,
    )
    private val minDueRe = Regex(
        """\bmin(?:imum|\.)?\s*(?:amt\.?|amount)?\s*due\s*(?:is|of|:|-)?\s*""" + AMOUNT,
        RegexOption.IGNORE_CASE,
    )
    private val dueDateRe = Regex(
        """\b(?:payment\s*)?due\s*(?:date|by|on)\s*(?:is|:|-)?\s*(\d{1,2})(?:st|nd|rd|th)?[-/ .]+([a-z]{3,9}|\d{1,2})[-/ .,]+(\d{2,4})\b""",
        RegexOption.IGNORE_CASE,
    )

    /** "INR 1,000.00 due on your … Credit Card XX1234 by 04/01/27" (#127): a card bill with no "total due" words. */
    private val billDueRe = Regex(
        """(?:rs\.?|inr|₹)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)\s+(?:is\s+)?due\s+(?:on|for|towards)\s+(?:your\s+)?[a-z ]{0,40}?\bcard\b""",
        RegexOption.IGNORE_CASE,
    )
    private val byDateRe = Regex("""\bby\s+(\d{1,2})[-/ .]+([a-z]{3,9}|\d{1,2})[-/ .,]+(\d{2,4})\b""", RegexOption.IGNORE_CASE)

    /**
     * A card bill from an SMS the user taught as "Bill due" (#127): [totalPaise] is the amount they picked;
     * the card digits, minimum and due date are read from the text when it gives them.
     */
    fun billOf(bank: String, body: String, totalPaise: Long): SmsResult.Statement {
        val text = body.replace(Regex("""\s+"""), " ").trim()
        val min = minDueRe.find(text)?.let { toPaise(it.groupValues[1]) }
        val due = (dueDateRe.find(text) ?: byDateRe.find(text))?.let { m -> dateOf(m.groupValues[1], m.groupValues[2], m.groupValues[3]) }
        val last4 = (last4Re.find(text)?.groupValues?.get(1) ?: maskedDigitsRe.find(text)?.groupValues?.get(1))?.takeLast(4)
        return SmsResult.Statement(bank, last4, totalPaise, min, due)
    }

    /** A card statement or card bill with a total due, or null when [text] isn't one. */
    private fun statementOf(bank: String, text: String, lower: String): SmsResult.Statement? {
        if (!lower.contains("statement") && !lower.contains("due")) return null
        // A payment received that also says what is still due is a payment, not a statement.
        if (lower.contains("payment") && paymentDoneRe.containsMatchIn(lower)) return null
        val total = (totalDueRe.find(text) ?: billDueRe.find(text))?.let { toPaise(it.groupValues[1]) } ?: return null
        if (total <= 0) return null
        val min = minDueRe.find(text)?.let { toPaise(it.groupValues[1]) }
        val due = (dueDateRe.find(text) ?: byDateRe.find(text))?.let { m -> dateOf(m.groupValues[1], m.groupValues[2], m.groupValues[3]) }
        val last4 = (last4Re.find(text)?.groupValues?.get(1) ?: maskedDigitsRe.find(text)?.groupValues?.get(1))?.takeLast(4)
        return SmsResult.Statement(bank, last4, total, min, due)
    }

    private val cardCreditRe = Regex("""\b(?:payment|amount|rs\.?|inr)\b.{0,60}\bcredited\b.{0,40}\bcredit\s*card\b|\bcredit\s*card\b.{0,60}\b(?:payment|amount)\b.{0,30}\b(?:credited|received)\b""")

    private val paymentDoneRe = Regex("""\b(received|credited|thank you|successful|paid)\b""")

    private val monthNames = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

    /** "05", "jan" or "01", "27" or "2027" as a date, or null when it isn't one. */
    internal fun dateOf(day: String, month: String, year: String): java.time.LocalDate? = runCatching {
        val m = month.toIntOrNull() ?: (monthNames.indexOf(month.lowercase().take(3)) + 1).takeIf { it > 0 } ?: return null
        val y = year.toInt().let { if (it < 100) 2000 + it else it }
        java.time.LocalDate.of(y, m, day.toInt())
    }.getOrNull()

    private val accountNumberOnlyRe = Regex("""^(?:a/?c|acct|account|card)?\s*(?:no\.?)?\s*[xX*•.]*(\d{3,4})$""", RegexOption.IGNORE_CASE)
    private val transferToAccountRe = Regex(
        """\b(?:to|trf to|transferred to|credited to|beneficiary)\s+(?:your\s+)?(?:a/?c|acct|account|ac)\.?\s*(?:no\.?)?\s*[xX*•.]+(\d{3,4})\b""",
        RegexOption.IGNORE_CASE,
    )
    private val transferWordsRe = Regex("""\b(neft|imps|rtgs|transferred|trf|transfer|fund transfer|sent)\b""")

    /** The digits when [text] is only a masked account or card number ("X5050", "A/c XX1234"), else null. */
    fun accountNumberOnly(text: String): String? {
        val t = text.trim()
        if (!t.any { it == 'x' || it == 'X' || it == '*' || it == '•' } && !t.lowercase().startsWith("a")) return null
        return accountNumberOnlyRe.matchEntire(t)?.groupValues?.get(1)
    }

    private fun findMerchant(text: String): String? {
        for (re in merchantRes) {
            for (m in re.findAll(text)) {
                val candidate = m.groupValues[1].trim().trimEnd('.', ',', ';')
                if (candidate.length < 2 || notMerchant.containsMatchIn(candidate)) continue
                if (candidate.all { it.isDigit() || it == ',' || it == '.' }) continue
                return candidate
            }
        }
        return null
    }

    /** Axis Bank puts the merchant on a line of its own: the first plain line after the date. */
    private fun lineMerchant(body: String): String? {
        val lines = body.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.size < 4) return null
        val skip = Regex("""(?i)(inr|rs\.?|₹|avl|card|a/c|not you|sms|block|bank|ist|\d{2}[-/]\d{2}[-/]\d{2,4})""")
        return lines.drop(1).firstOrNull { !skip.containsMatchIn(it) && it.any(Char::isLetter) }
    }

    /** Trims, caps at 40 characters and masks digit runs of 5 or more (phone numbers in UPI handles). */
    fun cleanMerchant(raw: String): String? {
        val masked = raw.trim().replace(Regex("""\d{5,}""")) { "••" + it.value.takeLast(4) }
        val clean = masked.replace(Regex("""\s+"""), " ").removePrefix("VPA ").removePrefix("vpa ").trim().take(40)
        return clean.ifEmpty { null }
    }

    /**
     * Masks digit runs of 5 or more, for SMS text kept in the "Not understood" list. Digits written
     * in groups ("4111 1111 1111 1111", "4111-1111-…") count as one run (second audit Y10); the
     * last 4 stay so Don can tell cards apart.
     */
    fun maskForReview(body: String): String = body
        .replace(groupedDigits) { m -> m.value.filter(Char::isDigit).let { d -> if (d.length >= 9) "••" + d.takeLast(4) else m.value } }
        .replace(Regex("""\d{5,}""")) { "••" + it.value.takeLast(4) }
        .take(400)

    private val groupedDigits = Regex("""\b\d{2,6}(?:[ -]\d{2,6}){2,}\b""")

    private fun toPaise(text: String): Long? = com.inbakumar.finance.core.model.Money.exactPaise(text)
}
