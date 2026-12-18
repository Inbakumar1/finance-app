package com.inbakumar.finance.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** One money movement. [accountLast4] never holds more than 4 characters. */
@Entity(
    tableName = "transactions",
    indices = [Index("timeMillis"), Index("kind"), Index("category")],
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

/** Totals for one month of spending. */
data class SpendTotal(val count: Int, val totalPaise: Long?)
