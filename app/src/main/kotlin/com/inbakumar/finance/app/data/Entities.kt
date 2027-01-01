package com.inbakumar.finance.app.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/** One money movement. [accountLast4] never holds more than 4 characters. */
@Entity(
    tableName = "transactions",
    indices = [Index("timeMillis"), Index("kind"), Index("category"), Index("excluded")],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceRow: Int,
    val timeMillis: Long,
    val amountPaise: Long,
    val currency: String,
    val kind: String,
    val rawType: String,
    val bank: String?,
    val accountLast4: String?,
    val merchant: String?,
    val note: String?,
    val category: String?,
    val referenceNo: String?,
    val fromSms: Boolean,
    /** "import" for rows from the backup file; later "sms" or "manual". */
    val origin: String,
    /** True when Don marked this row as a duplicate. Kept (not deleted) so the choice can be undone. */
    @ColumnInfo(defaultValue = "0") val excluded: Boolean = false,
    /**
     * Don's own Regular or Exceptional choice for this spend (a [REGULARITY_REGULAR]-style name), or
     * null when he hasn't chosen. Suggestions from shop and category rules are worked out when read.
     */
    val regularityOwn: String? = null,
)

/** Merchant text to category. This is the editable alias table the SMS parser will use. */
@Entity(tableName = "category_rules", indices = [Index("merchantKey")])
data class CategoryRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val merchantKey: String,
    val category: String,
    val accountName: String?,
    val origin: String,
)

@Entity(tableName = "bill_reminders")
data class BillReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val amountPaise: Long?,
    val accountLast4: String?,
    val timeMillis: Long?,
    val origin: String,
)

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val name: String,
    val iconKey: String?,
    /**
     * False for categories Don keeps out of charts, reports and budgets (investments, one-offs),
     *. The spends stay visible in lists.
     */
    @ColumnInfo(defaultValue = "1") val counted: Boolean = true,
    /** Regular or Exceptional for every spend in this category unless a shop rule or Don's own choice says otherwise. */
    val regularity: String? = null,
    /** Don's colour for this category: a place in the 12-colour set. Null: picked from the name. */
    val colorIndex: Int? = null,
)

/**
 * A category Don renamed. A new backup import brings the old name back on imported rows, so the
 * import turns [fromName] into [toName] again. Renaming back removes the row.
 */
@Entity(tableName = "category_renames")
data class CategoryRenameEntity(
    @PrimaryKey val fromName: String,
    val toName: String,
    val updatedAtMillis: Long,
)

/**
 * Don's answer to one question the app asked (Questions card, item #76), so it is never asked
 * again. [questionKey] names the question and the entry it is about.
 */
@Entity(tableName = "question_answers")
data class QuestionAnswerEntity(
    @PrimaryKey val questionKey: String,
    val answer: String,
    val answeredAtMillis: Long,
)

/**
 * Which of Don's accounts or cards (by last digits) a card in his rules file is, and the day its
 * statement is made, so Best card can count this cycle's spends, caps and milestones.
 */
@Entity(tableName = "card_links")
data class CardLinkEntity(
    @PrimaryKey val cardId: String,
    val last4: String?,
    /** Day of the month the statement is made, 1 to 28; null means calendar months. */
    val statementDay: Int?,
    val updatedAtMillis: Long,
)

/** The newest balance or available card limit a bank SMS gave for one account or card. */
@Entity(tableName = "account_balances")
data class AccountBalanceEntity(
    @PrimaryKey val last4: String,
    val bank: String?,
    val balancePaise: Long?,
    val availableLimitPaise: Long?,
    val atMillis: Long,
)

/**
 * Don's changes to one transaction, kept by what the spend was before any change ([spendKey]),
 * so they survive the next backup import, which replaces every imported row. A null field means
 * "not changed". [editedKey] is the row's key after the change, to find this edit again;
 * [original] says what the row was, in words, so the original is never lost.
 */
@Entity(tableName = "transaction_edits")
data class TransactionEditEntity(
    @PrimaryKey val spendKey: String,
    val category: String?,
    val updatedAtMillis: Long,
    val amountPaise: Long? = null,
    val merchant: String? = null,
    val timeMillis: Long? = null,
    val kind: String? = null,
    val editedKey: String? = null,
    val original: String? = null,
    /** Don's Regular or Exceptional choice, carried to the same spend after a new backup import. */
    val regularity: String? = null,
)

/** Regular or Exceptional for every spend at one shop. [merchantKey] is the shop name, trimmed and lower case. */
@Entity(tableName = "class_rules")
data class ClassRuleEntity(
    @PrimaryKey val merchantKey: String,
    val regularity: String,
    val updatedAtMillis: Long,
)

/**
 * A payee Don marked as his own or his family's account: money sent there is a transfer, never a
 * spend, for past entries and every new SMS. [payeeKey] is the payee's name, trimmed and lower case,
 * or "acct:" and the account's last digits.
 */
@Entity(tableName = "payee_rules")
data class PayeeRuleEntity(
    @PrimaryKey val payeeKey: String,
    val label: String,
    val updatedAtMillis: Long,
)

const val REGULARITY_REGULAR = "REGULAR"
const val REGULARITY_EXCEPTIONAL = "EXCEPTIONAL"
const val REGULARITY_UNCLASSIFIED = "UNCLASSIFIED"

/** One spending class's total for a month: [regularity] is one of the REGULARITY_ names. */
data class ClassTotal(val regularity: String, val totalPaise: Long, val count: Int)

/** How often each category is used, for the category picker's most-used-first order. */
data class CategoryUse(val category: String, val uses: Int)

/** What a chart needs from one spend. Blank categories come back as "Uncategorised". */
data class SpendRow(val timeMillis: Long, val amountPaise: Long, val category: String)

/** One bank account or card, from the transactions that name it. */
/** One entry for the summary and report (#84, #93). [regularity] is REGULAR, EXCEPTIONAL or UNCLASSIFIED. */
data class SummaryRow(
    val timeMillis: Long,
    val amountPaise: Long,
    val kind: String,
    val category: String?,
    val merchant: String?,
    val regularity: String?,
)

data class AccountSummary(
    val bank: String?,
    val accountLast4: String?,
    val count: Int,
    val lastMillis: Long,
    val monthSpendPaise: Long,
)

/** One row per import, so the app can say what came in and when. */
@Entity(tableName = "imports")
data class ImportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val importedAtMillis: Long,
    val records: Int,
    val transactions: Int,
    val categoryRules: Int,
    val billReminders: Int,
    val categories: Int,
    val skipped: Int,
    val duplicatePairs: Int,
)

/** Two spends that may be the same money counted twice, waiting for Don's call. */
@Entity(tableName = "duplicate_pairs", indices = [Index("decision"), Index("firstId"), Index("secondId")])
data class DuplicatePairEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val firstId: Long,
    val secondId: Long,
    /** Both rows carry the same bank reference number. */
    val certain: Boolean,
    val decision: String = DECISION_PENDING,
    val decidedAtMillis: Long? = null,
    val origin: String,
)

const val DECISION_PENDING = "PENDING"
const val DECISION_SAME = "SAME"
const val DECISION_DIFFERENT = "DIFFERENT"

data class DuplicatePairWithSpends(
    @Embedded val pair: DuplicatePairEntity,
    @Relation(parentColumn = "firstId", entityColumn = "id") val first: TransactionEntity?,
    @Relation(parentColumn = "secondId", entityColumn = "id") val second: TransactionEntity?,
)

/** Don's monthly budget for one category. [source] is "auto" (from history) or "manual" (he edited it). */
@Entity(tableName = "budgets")
data class BudgetEntity(
    @PrimaryKey val category: String,
    val monthlyPaise: Long,
    val source: String,
    val updatedAtMillis: Long,
)

/**
 * Don's one fixed monthly budget, kept by the month it starts from ("2026-12"), so past months
 * keep the budget they had when he changes it. No carry-forward between months.
 */
@Entity(tableName = "monthly_budget")
data class MonthlyBudgetEntity(
    @PrimaryKey val fromMonth: String,
    val amountPaise: Long,
    val updatedAtMillis: Long,
)

const val BUDGET_AUTO = "auto"
const val BUDGET_MANUAL = "manual"

/** One row per alert already sent, so each step (70, 90, 100%) alerts once a month. */
@Entity(tableName = "budget_alerts", primaryKeys = ["category", "month", "level"])
data class BudgetAlertEntity(
    val category: String,
    /** "2026-12" */
    val month: String,
    val level: Int,
    val sentAtMillis: Long,
)

data class CategorySpend(val category: String, val totalPaise: Long)

/** Totals for one month of spending. */
data class SpendTotal(val count: Int, val totalPaise: Long?)

/** A budget step just crossed, ready to show as a notification. */
data class BudgetAlert(val category: String, val level: Int, val spentPaise: Long, val budgetPaise: Long)

/** One budget with this month's spend against it, for the Budgets screen. */
data class BudgetProgress(val category: String, val budgetPaise: Long, val spentPaise: Long, val edited: Boolean)

/**
 * A bill to remind about. Auto bills come from the backup file's bill notices (see BillPlanner) and carry
 * [autoKey]; Don's own bills have none. Paying happens in his bank or card app; this only reminds.
 */
@Entity(tableName = "bills", indices = [Index(value = ["autoKey"], unique = true)])
data class BillEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val autoKey: String?,
    val name: String,
    val billType: String,
    val accountLast4: String?,
    /** Last bill's amount for auto bills, Don's figure for his own; null when unknown. */
    val amountPaise: Long?,
    val intervalMonths: Int,
    val dueDay: Int,
    val nextDueEpochDay: Long,
    /** The due date Don last marked paid in the app, so Undo can put it back. */
    val lastPaidDueEpochDay: Long?,
    val lastPaidAtMillis: Long?,
    val source: String,
    /** Don changed it, so a new import leaves it alone. */
    val edited: Boolean,
    /** False when Don stopped reminders for it. */
    val active: Boolean,
    val updatedAtMillis: Long,
)

const val BILL_AUTO = "auto"
const val BILL_MANUAL = "manual"

/** A card bill read from a statement SMS (0.8.0). */
const val BILL_SMS = "sms"

/** A bill the email feed listed (N17). */
const val BILL_EMAIL = "email"

/** One row per reminder sent, so each step (5 days, 2 days, due day) fires once per due date. */
@Entity(tableName = "bill_alerts", primaryKeys = ["billId", "dueEpochDay", "step"])
data class BillAlertEntity(
    val billId: Long,
    val dueEpochDay: Long,
    val step: Int,
    val sentAtMillis: Long,
)

/** A bill reminder ready to show as a notification. */
data class BillDue(val billId: Long, val name: String, val dueEpochDay: Long, val amountPaise: Long?, val step: Int)

/**
 * One inbox SMS already looked at, so it is read once. [outcome] is one of the SMS_ constants.
 * Only a "not understood" SMS keeps its text, with long numbers masked, for Don to look at;
 * every other SMS keeps no text at all.
 */
@Entity(tableName = "sms_seen", indices = [Index("outcome"), Index("receivedMillis")])
data class SmsSeenEntity(
    @PrimaryKey val smsId: Long,
    val receivedMillis: Long,
    val bank: String?,
    val outcome: String,
    val transactionId: Long?,
    val maskedText: String?,
    @ColumnInfo(defaultValue = "0") val dismissed: Boolean = false,
)

const val SMS_ADDED = "ADDED"
const val SMS_DUPLICATE = "DUPLICATE"
const val SMS_NOT_UNDERSTOOD = "NOT_UNDERSTOOD"
const val SMS_IGNORED = "IGNORED"

/** What one SMS read added up to, for the Bank SMS screen. */
data class SmsCounts(val added: Int, val duplicates: Int, val notUnderstood: Int, val ignored: Int, val lastReadMillis: Long?)

/** One spend's category and amount. */
data class CategoryAmount(val category: String, val amountPaise: Long)

/** Merchant to its most used category, from past spends. */
data class MerchantCategory(val merchant: String, val category: String, val uses: Int)

/** P6 (1.2.0): a shop and how many spends it has. */
data class MerchantCount(val merchant: String, val count: Int)

/** P6 (1.2.0): one spend's id, category and shop, for undoing an AI change. */
data class ShopEntry(val id: Long, val category: String?, val merchant: String?)

/**
 * A bank SMS that isn't money but is a reminder worth passing to Ilakya: a bill due, a statement,
 * reward points expiring, an insurance renewal or a refund on its way. Only the kind, the bank and
 * the date are kept; never the text.
 */
@Entity(tableName = "sms_leftovers", indices = [Index("receivedMillis")])
data class SmsLeftoverEntity(
    @PrimaryKey val smsId: Long,
    val receivedMillis: Long,
    val bank: String?,
    val kind: String,
)

/** A bank email from Ilakya's file, read once: matched to a spend, added as one, or skipped. */
@Entity(tableName = "email_seen")
data class EmailSeenEntity(
    @PrimaryKey val emailId: String,
    val readAtMillis: Long,
    val transactionId: Long?,
    val outcome: String,
    /**
     * What the read changed, as it was before, so Undo can put it all back (second audit Y4):
     * {"merchant","note","kind"} of a spend or credit it matched, or {"bill": the bill before,
     * or "new"} for a bill. Null for a row it added.
     */
    val beforeJson: String? = null,
)

const val EMAIL_MATCHED = "MATCHED"
const val EMAIL_ADDED = "ADDED"
/** Added from the email file but not counted until Don keeps it on the Questions card (second audit Y8). */
const val EMAIL_PENDING = "PENDING"
/** Don removed it on the Questions card. */
const val EMAIL_REMOVED = "REMOVED"
const val ORIGIN_EMAIL = "email"

/** What a subscription search needs from one spend. */
data class ChargeRow(val timeMillis: Long, val amountPaise: Long, val merchant: String)

/** One bank SMS's bank and time, for the missing SMS check (G1). */
data class SmsTime(val bank: String, val receivedMillis: Long)
