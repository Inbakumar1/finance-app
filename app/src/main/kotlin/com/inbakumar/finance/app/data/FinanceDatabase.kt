package com.inbakumar.finance.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [
        TransactionEntity::class,
        CategoryRuleEntity::class,
        BillReminderEntity::class,
        CategoryEntity::class,
        ImportEntity::class,
        DuplicatePairEntity::class,
        BudgetEntity::class,
        BudgetAlertEntity::class,
        BillEntity::class,
        BillAlertEntity::class,
        TransactionEditEntity::class,
        SmsSeenEntity::class,
        SmsLeftoverEntity::class,
        EmailSeenEntity::class,
        MonthlyBudgetEntity::class,
    ],
    version = 8,
    // From version 3 the schema is exported (app/schemas) so each migration can be checked.
    exportSchema = true,
)
abstract class FinanceDatabase : RoomDatabase() {
    abstract fun transactions(): TransactionDao
    abstract fun reference(): ReferenceDao
    abstract fun imports(): ImportDao
    abstract fun duplicates(): DuplicateDao
    abstract fun budgets(): BudgetDao
    abstract fun bills(): BillDao
    abstract fun categories(): CategoryDao
    abstract fun edits(): TransactionEditDao
    abstract fun sms(): SmsDao
    abstract fun emails(): EmailDao

    companion object {
        const val FILE_NAME = "finance.db"
        const val KEY_FILE_NAME = "db_key_v1.bin"

        /** Opens the SQLCipher-encrypted database. Call off the main thread: it touches the Keystore. */
        fun open(context: Context, fileName: String = FILE_NAME, keyFileName: String = KEY_FILE_NAME): FinanceDatabase {
            val app = context.applicationContext
            System.loadLibrary("sqlcipher")
            val dbFile = app.getDatabasePath(fileName)
            val passphrase = DatabaseKey.passphrase(app, databaseExists = dbFile.exists(), keyFileName = keyFileName) {
                // The key is gone (app data partly cleared). The old file can never be read again,
                // so remove it; Don re-imports his backup.
                app.deleteDatabase(fileName)
            }
            return Room.databaseBuilder(app, FinanceDatabase::class.java, fileName)
                .openHelperFactory(SupportOpenHelperFactory(passphrase))
                // Version 1 held only the backup import, which Don can re-import. Every later
                // version change gets a real migration.
                .fallbackToDestructiveMigrationFrom(1)
                // Version 2 holds Don's duplicate decisions, so it is migrated, not rebuilt.
                .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
                .build()
        }
    }
}

/** Adds budgets and the record of alerts sent. Matches the tables Room expects for version 3. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `budgets` (`category` TEXT NOT NULL, `monthlyPaise` INTEGER NOT NULL, " +
                "`source` TEXT NOT NULL, `updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`category`))",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `budget_alerts` (`category` TEXT NOT NULL, `month` TEXT NOT NULL, " +
                "`level` INTEGER NOT NULL, `sentAtMillis` INTEGER NOT NULL, PRIMARY KEY(`category`, `month`, `level`))",
        )
    }
}

/** The SQL MIGRATION_3_4 runs; MigrationSqlTest checks it against the exported version 4 schema. */
val MIGRATION_3_4_SQL = listOf(
    "CREATE TABLE IF NOT EXISTS `bills` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `autoKey` TEXT, " +
        "`name` TEXT NOT NULL, `billType` TEXT NOT NULL, `accountLast4` TEXT, `amountPaise` INTEGER, " +
        "`intervalMonths` INTEGER NOT NULL, `dueDay` INTEGER NOT NULL, `nextDueEpochDay` INTEGER NOT NULL, " +
        "`lastPaidDueEpochDay` INTEGER, `lastPaidAtMillis` INTEGER, `source` TEXT NOT NULL, " +
        "`edited` INTEGER NOT NULL, `active` INTEGER NOT NULL, `updatedAtMillis` INTEGER NOT NULL)",
    "CREATE UNIQUE INDEX IF NOT EXISTS `index_bills_autoKey` ON `bills` (`autoKey`)",
    "CREATE TABLE IF NOT EXISTS `bill_alerts` (`billId` INTEGER NOT NULL, `dueEpochDay` INTEGER NOT NULL, " +
        "`step` INTEGER NOT NULL, `sentAtMillis` INTEGER NOT NULL, PRIMARY KEY(`billId`, `dueEpochDay`, `step`))",
)

/** Adds bills and the record of bill reminders sent. Bills fill in on the next backup import. */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_3_4_SQL.forEach(db::execSQL)
    }
}

/** The SQL MIGRATION_4_5 runs; MigrationSqlTest checks the new table against the exported version 5 schema. */
val MIGRATION_4_5_SQL = listOf(
    "ALTER TABLE `categories` ADD COLUMN `counted` INTEGER NOT NULL DEFAULT 1",
    "CREATE TABLE IF NOT EXISTS `transaction_edits` (`spendKey` TEXT NOT NULL, `category` TEXT, " +
        "`updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`spendKey`))",
)

/**
 * Adds the "Counted in reports" switch to categories (on for every existing one) and the table
 * that keeps Don's category changes across backup imports. Nothing existing changes.
 */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_4_5_SQL.forEach(db::execSQL)
    }
}

/** The SQL MIGRATION_5_6 runs; MigrationSqlTest checks it against the exported version 6 schema. */
val MIGRATION_5_6_SQL = listOf(
    "CREATE TABLE IF NOT EXISTS `sms_seen` (`smsId` INTEGER NOT NULL, `receivedMillis` INTEGER NOT NULL, `bank` TEXT, " +
        "`outcome` TEXT NOT NULL, `transactionId` INTEGER, `maskedText` TEXT, `dismissed` INTEGER NOT NULL DEFAULT 0, " +
        "PRIMARY KEY(`smsId`))",
    "CREATE INDEX IF NOT EXISTS `index_sms_seen_outcome` ON `sms_seen` (`outcome`)",
    "CREATE INDEX IF NOT EXISTS `index_sms_seen_receivedMillis` ON `sms_seen` (`receivedMillis`)",
)

/** Adds the record of bank SMS already read. Nothing existing changes. */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_5_6_SQL.forEach(db::execSQL)
    }
}

/** The SQL MIGRATION_6_7 runs; MigrationSqlTest checks it against the exported version 7 schema. */
val MIGRATION_6_7_SQL = listOf(
    "CREATE TABLE IF NOT EXISTS `sms_leftovers` (`smsId` INTEGER NOT NULL, `receivedMillis` INTEGER NOT NULL, " +
        "`bank` TEXT, `kind` TEXT NOT NULL, PRIMARY KEY(`smsId`))",
    "CREATE INDEX IF NOT EXISTS `index_sms_leftovers_receivedMillis` ON `sms_leftovers` (`receivedMillis`)",
    "CREATE TABLE IF NOT EXISTS `email_seen` (`emailId` TEXT NOT NULL, `readAtMillis` INTEGER NOT NULL, " +
        "`transactionId` INTEGER, `outcome` TEXT NOT NULL, PRIMARY KEY(`emailId`))",
)

/** Adds bank reminders kept for Ilakya and the record of bank emails read. Nothing existing changes. */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_6_7_SQL.forEach(db::execSQL)
    }
}

/** The SQL MIGRATION_7_8 runs; MigrationSqlTest checks it against the exported version 8 schema. */
val MIGRATION_7_8_SQL = listOf(
    "CREATE TABLE IF NOT EXISTS `monthly_budget` (`fromMonth` TEXT NOT NULL, `amountPaise` INTEGER NOT NULL, " +
        "`updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`fromMonth`))",
    "ALTER TABLE `transaction_edits` ADD COLUMN `amountPaise` INTEGER",
    "ALTER TABLE `transaction_edits` ADD COLUMN `merchant` TEXT",
    "ALTER TABLE `transaction_edits` ADD COLUMN `timeMillis` INTEGER",
    "ALTER TABLE `transaction_edits` ADD COLUMN `kind` TEXT",
    "ALTER TABLE `transaction_edits` ADD COLUMN `editedKey` TEXT",
    "ALTER TABLE `transaction_edits` ADD COLUMN `original` TEXT",
)

/**
 * Adds Don's one fixed monthly budget, and room in his saved edits for amount, shop, date and type.
 * Transactions and every other table stay as they are.
 */
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_7_8_SQL.forEach(db::execSQL)
    }
}
