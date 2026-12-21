package com.inbakumar.finance.core.bills

/**
 * Finds the payments that settle a bill's current due date (#99, 21 Dec 2026), so a paid bill
 * stops showing as unpaid without Don tapping Mark paid.
 *
 * A payment counts when it falls from [DAYS_BEFORE] days before the due date to [DAYS_AFTER] days
 * after it, and:
 * - for a card bill: it is a card payment on the same card (last digits), or a card payment of
 *   about the bill's amount (bank-side SMS often name the bank account, not the card);
 * - for any other bill: it is a spend at a shop whose name shares a word with the bill's name
 *   ("Airtel" in "Airtel mobile bill"), for about the bill's amount.
 * The bill is fully paid when the payments add up to at least [FULL_SHARE] of its amount, or when
 * its amount is unknown. Less than that is a part payment, shown but not closed.
 */
object BillPaymentMatch {
    data class Bill(
        val id: Long,
        val name: String,
        val billType: String,
        val last4: String?,
        val amountPaise: Long?,
        val dueEpochDay: Long,
    )

    data class Payment(
        val id: Long,
        val epochDay: Long,
        val amountPaise: Long,
        val kind: String,
        val last4: String?,
        val merchant: String?,
    )

    data class Result(val billId: Long, val paidPaise: Long, val full: Boolean, val lastPaymentDay: Long)

    const val DAYS_BEFORE = 30L
    const val DAYS_AFTER = 10L
    const val FULL_SHARE = 0.95

    private val genericWords = setOf(
        "bill", "bills", "card", "credit", "mobile", "broadband", "policy", "premium", "autopay", "mandate",
        "e-mandate", "emi", "loan", "fibre", "fiber", "dth", "bank", "payment", "recharge",
    )

    fun match(bills: List<Bill>, payments: List<Payment>): List<Result> {
        val used = HashSet<Long>()
        return bills.mapNotNull { bill ->
            val window = (bill.dueEpochDay - DAYS_BEFORE)..(bill.dueEpochDay + DAYS_AFTER)
            val candidates = payments.filter { it.epochDay in window && it.id !in used }
            val matched = if (bill.billType.uppercase().contains("CARD")) cardPayments(bill, candidates) else otherPayments(bill, candidates)
            if (matched.isEmpty()) return@mapNotNull null
            used += matched.map { it.id }
            val paid = matched.sumOf { it.amountPaise }
            val full = bill.amountPaise == null || bill.amountPaise <= 0 || paid >= bill.amountPaise * FULL_SHARE
            Result(bill.id, paid, full, matched.maxOf { it.epochDay })
        }
    }

    private fun cardPayments(bill: Bill, payments: List<Payment>): List<Payment> {
        val cardPayments = payments.filter { it.kind == "CARD_PAYMENT" }
        val last4 = bill.last4?.takeLast(4)
        val sameCard = if (last4 != null) cardPayments.filter { it.last4?.takeLast(4) == last4 } else emptyList()
        if (sameCard.isNotEmpty()) return sameCard
        val amount = bill.amountPaise ?: return emptyList()
        // One card payment of about the bill's amount, when the SMS names the bank account instead.
        return cardPayments.filter { kotlin.math.abs(it.amountPaise - amount) <= amount / 100 + 100 }.take(1)
    }

    private fun otherPayments(bill: Bill, payments: List<Payment>): List<Payment> {
        val words = wordsOf(bill.name)
        if (words.isEmpty()) return emptyList()
        val amount = bill.amountPaise
        return payments.filter { p ->
            p.kind in setOf("EXPENSE", "BILL", "WALLET_EXPENSE") &&
                wordsOf(p.merchant.orEmpty()).any { it in words } &&
                (amount == null || kotlin.math.abs(p.amountPaise - amount) <= amount * 15 / 100)
        }.sortedBy { it.epochDay }.take(1)
    }

    private fun wordsOf(text: String): Set<String> =
        text.lowercase().split(Regex("""[^a-z]+""")).filter { it.length >= 4 && it !in genericWords }.toSet()
}
