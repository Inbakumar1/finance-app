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

/** Totals for one month of spending. */
data class SpendTotal(val count: Int, val totalPaise: Long?)
