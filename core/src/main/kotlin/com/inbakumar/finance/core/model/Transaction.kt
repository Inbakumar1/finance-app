package com.inbakumar.finance.core.model

import java.time.Instant

enum class TxnKind {
    EXPENSE, INCOME, TRANSFER, BILL, CARD_PAYMENT, REFUND, ATM,
    WALLET_EXPENSE, WALLET_IN, WALLET_RECHARGE, CASHBACK, OTHER,

    /** 1.1: a repayment on one of Don's loan accounts. Money out once, never a spend or card use. */
    LOAN_EMI,

    /** 1.1: money put into a SIP, fund, broker, PPF or NPS. Money out once and saved, never a spend. */
    INVESTED;

    /**
     * Money that left Don's pocket for goods or services (counts towards budgets and rewards).
     * BILL is not a spend: the backup file's BILL rows are bill notices ("your card bill of X is due"),
     * and the spends behind them are already counted, so counting the notice would count them twice.
     */
    val isSpend: Boolean get() = this == EXPENSE || this == WALLET_EXPENSE

    /** 1.1: money that leaves for a loan or an investment: counted once in money out, not in spending. */
    val isCommitted: Boolean get() = this == LOAN_EMI || this == INVESTED

    companion object {
        /** Maps the backup file's free-text type column onto our kinds. Unknown values become OTHER. */
        fun fromBackupCsv(type: String): TxnKind = when (type.trim().uppercase()) {
            "EXPENSE" -> EXPENSE
            "INCOME", "PAYMENT RECEIPT" -> INCOME
            "TRANSFER" -> TRANSFER
            "BILL", "BANK BILL" -> BILL
            "CREDIT CARD PAYMENT" -> CARD_PAYMENT
            "REFUND" -> REFUND
            "ATMWDL", "ATM" -> ATM
            "WALLET EXPENSE" -> WALLET_EXPENSE
            "WALLET TRANSFER IN" -> WALLET_IN
            "WALLET RECHARGE" -> WALLET_RECHARGE
            "CASHBACK" -> CASHBACK
            else -> OTHER
        }
    }
}

/**
 * One money movement. Never holds a full card or account number: [accountLast4] is at most 4 characters.
 */
data class Transaction(
    val sourceRow: Int,
    val time: Instant,
    val amountPaise: Long,
    val currency: String,
    val kind: TxnKind,
    val rawType: String,
    val bank: String?,
    val accountLast4: String?,
    val merchant: String?,
    val note: String?,
    val category: String?,
    val referenceNo: String?,
    val fromSms: Boolean,
)

/** The backup file's "merchant text -> category" rule. Becomes a row in the editable alias table. */
data class CategoryRule(val merchantKey: String, val category: String, val accountName: String?)

/**
 * The backup file's mapping-10 rows. Despite the name used so far, the 17 Dec backup shows these are the backup file's
 * per-category monthly budget history (20 names x 7 months, no due dates), not bills.
 * Real bills come from [BillNotice].
 */
data class BillReminder(val name: String, val amountPaise: Long?, val accountLast4: String?, val time: Instant?)

/** A category the other app knows about. The other app keeps its icon name in the amount column of these rows. */
data class CategoryDef(val name: String, val iconKey: String?)

/**
 * One bill notice the other app read from an SMS: a card statement, mobile, DTH, EMI, policy or mandate bill.
 * Never holds a full account number.
 */
data class BillNotice(
    val sourceRow: Int,
    /** The backup file's account type, e.g. "CREDIT CARD", "MOBILE BILL", "EMI". */
    val billType: String,
    val bank: String?,
    val accountLast4: String?,
    val amountPaise: Long,
    val due: Instant?,
    val paidAt: Instant?,
    val amountPaidPaise: Long?,
    /** The backup file's bill_status code. "5" appears on every notice with a paid time. */
    val status: String,
) {
    val isPaid: Boolean get() = paidAt != null || status == "5"
}
