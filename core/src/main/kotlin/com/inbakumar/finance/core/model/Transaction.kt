package com.inbakumar.finance.core.model

import java.time.Instant

enum class TxnKind {
    EXPENSE, INCOME, TRANSFER, BILL, CARD_PAYMENT, REFUND, ATM,
    WALLET_EXPENSE, WALLET_IN, WALLET_RECHARGE, CASHBACK, OTHER;

    /** Money that left Don's pocket for goods or services (counts towards budgets and rewards). */
    val isSpend: Boolean get() = this == EXPENSE || this == BILL || this == WALLET_EXPENSE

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

data class BillReminder(val name: String, val amountPaise: Long?, val accountLast4: String?, val time: Instant?)

/** A category the other app knows about. The other app keeps its icon name in the amount column of these rows. */
data class CategoryDef(val name: String, val iconKey: String?)
