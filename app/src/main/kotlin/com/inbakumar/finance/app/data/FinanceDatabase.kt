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
        ClassRuleEntity::class,
        PayeeRuleEntity::class,
        CategoryRenameEntity::class,
        QuestionAnswerEntity::class,
        CardLinkEntity::class,
        AccountBalanceEntity::class,
    ],
    version = 11,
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
    abstract fun rules(): RuleDao
    abstract fun extras(): ExtrasDao

    companion object {
        const val FILE_NAME = "finance.db"

        /** The journal of a file-move job (second audit Y1), in the no-backup folder. */
        internal fun moveJournal(context: Context) = java.io.File(context.noBackupFilesDir, "setaside-journal.txt")

        /** The database files in the order they move: journal files first, the database, then the key. */
        internal fun dataFiles(dbFile: java.io.File, keyFile: java.io.File): List<java.io.File> =
            listOf("-wal", "-shm", "-journal", "").map { java.io.File(dbFile.path + it) } + keyFile

        /**
         * Sets the database, its journal files and its key aside together under one free ending,
         * as one journaled job: a stop part-way is finished on the next start under the same names,
         * so the database and its key stay paired. Nothing is deleted (outside audit X2, second
         * audit Y1). Returns the stamp to record.
         */
        internal fun setAsideAll(context: Context, dbFile: java.io.File, keyFile: java.io.File, stamp: Long): Long {
            val files = dataFiles(dbFile, keyFile)
            val ending = com.inbakumar.finance.core.datasafety.MoveJournal.freeEnding(files, stamp, DatabaseKey.SET_ASIDE)
            com.inbakumar.finance.core.datasafety.MoveJournal.run(
                moveJournal(context), (if (dbFile.exists()) "aside:" else "asidekey:") + stamp,
                files.map { com.inbakumar.finance.core.datasafety.MoveJournal.Move(it, java.io.File(it.path + ending)) },
            )
            return stamp
        }

        /**
         * Finishes a file-move job a stop left half done, before anything opens the database.
         * A set-aside job records its stamp so Home offers the backup; a bring-back job clears it.
         */
        internal fun finishInterruptedMove(context: Context) {
            val done = com.inbakumar.finance.core.datasafety.MoveJournal.resume(moveJournal(context)) ?: return
            val settings = com.inbakumar.finance.app.settings.AppSettings(context)
            when {
                done.tag.startsWith("aside:") -> done.tag.removePrefix("aside:").toLongOrNull()?.let { settings.dbSetAsideMillis = it }
                done.tag == "back" -> settings.dbSetAsideMillis = 0
            }
        }
        const val KEY_FILE_NAME = "db_key_v1.bin"

        /** Opens the SQLCipher-encrypted database. Call off the main thread: it touches the Keystore. */
        fun open(context: Context, fileName: String = FILE_NAME, keyFileName: String = KEY_FILE_NAME): FinanceDatabase {
            val app = context.applicationContext
            System.loadLibrary("sqlcipher")
            val dbFile = app.getDatabasePath(fileName)
            finishInterruptedMove(app)
            val passphrase = DatabaseKey.passphrase(app, databaseExists = dbFile.exists(), keyFileName = keyFileName) {
                // The key is really gone (Android says so). The database is set aside with its key,
                // Aagaaru starts empty and Home offers the backup. Nothing is deleted. A key that is
                // only slow to read never gets here: open() throws and the screen offers Try again.
                val hadData = dbFile.exists()
                val stamp = setAsideAll(app, dbFile, java.io.File(app.noBackupFilesDir, keyFileName), System.currentTimeMillis())
                if (hadData) com.inbakumar.finance.app.settings.AppSettings(app).dbSetAsideMillis = stamp
            }
            return Room.databaseBuilder(app, FinanceDatabase::class.java, fileName)
                .openHelperFactory(SupportOpenHelperFactory(passphrase))
                // Version 1 held only the backup import, which Don can re-import. Every later
                // version change gets a real migration.
                .fallbackToDestructiveMigrationFrom(1)
                // Version 2 holds Don's duplicate decisions, so it is migrated, not rebuilt.
                .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11)
                // One line in the phone's log with the layout version, so the upgrade check in CI can
                // see that the release build opened and upgraded the database. No data is logged.
                .addCallback(object : RoomDatabase.Callback() {
                    override fun onOpen(db: SupportSQLiteDatabase) {
                        android.util.Log.i("AagaaruDb", "opened version " + db.version)
                    }
                })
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

/** The SQL MIGRATION_8_9 runs; MigrationSqlTest checks it against the exported version 9 schema. */
val MIGRATION_8_9_SQL = listOf(
    "ALTER TABLE `transactions` ADD COLUMN `regularityOwn` TEXT",
    "ALTER TABLE `categories` ADD COLUMN `regularity` TEXT",
    "ALTER TABLE `transaction_edits` ADD COLUMN `regularity` TEXT",
    "CREATE TABLE IF NOT EXISTS `class_rules` (`merchantKey` TEXT NOT NULL, `regularity` TEXT NOT NULL, " +
        "`updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`merchantKey`))",
    "CREATE TABLE IF NOT EXISTS `payee_rules` (`payeeKey` TEXT NOT NULL, `label` TEXT NOT NULL, " +
        "`updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`payeeKey`))",
)

/**
 * Data fixes that come with version 9, kept apart from the table changes so the schema check
 * covers only the tables. Both only touch rows that are surely wrong.
 */
val MIGRATION_8_9_FIXES = listOf(
    // 0.6.0 and older read the backup file's colour codes as category names ("-11534436", "sBGColor16",
    // "CategoryColorBills"). Remove them where nothing uses them.
    "DELETE FROM `categories` WHERE (" +
        "(LTRIM(`name`, '-') != '' AND LTRIM(`name`, '-') NOT GLOB '*[^0-9]*') OR " +
        "`name` GLOB 'sBGColor*' OR `name` GLOB 'CategoryColor*') " +
        "AND `name` NOT IN (SELECT DISTINCT TRIM(`category`) FROM `transactions` WHERE `category` IS NOT NULL) " +
        "AND `name` NOT IN (SELECT `category` FROM `category_rules`) " +
        "AND `name` NOT IN (SELECT `category` FROM `budgets`)",
    // An SMS spend whose "shop" is only a masked account number ("X5050") was money sent to an
    // account: a transfer, not a spend. Don's own edits to such a row are kept.
    "UPDATE `transactions` SET `kind` = 'TRANSFER', `merchant` = NULL WHERE `origin` = 'sms' AND `kind` = 'EXPENSE' " +
        "AND `merchant` IS NOT NULL AND RTRIM(`merchant`, '0123456789') != '' " +
        "AND RTRIM(`merchant`, '0123456789') NOT GLOB '*[^xX*]*' " +
        "AND LENGTH(`merchant`) - LENGTH(RTRIM(`merchant`, '0123456789')) BETWEEN 3 AND 4",
)

/**
 * 0.6.0 and older stored other names for where a row came from. Today's names are "import",
 * "sms-import", "manual", "sms" and "email"; any other name came from a backup import, so it
 * becomes "import" (and an "sms-…" review pair becomes "sms-import"). Run when upgrading to 9 and
 * after restoring a backup made by an older version, so old rows keep counting the same way.
 */
val ORIGIN_RENAME_SQL = listOf("transactions", "duplicate_pairs", "category_rules", "bill_reminders").flatMap { table ->
    listOf(
        "UPDATE `$table` SET `origin` = 'sms-import' WHERE `origin` LIKE 'sms-%' AND `origin` != 'sms-import'",
        "UPDATE `$table` SET `origin` = 'import' WHERE `origin` NOT IN ('import', 'sms-import', 'manual', 'sms', 'email')",
    )
}

/** Adds Regular/Exceptional classes, shop rules and own-account payees; removes fake categories. */
val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_8_9_SQL.forEach(db::execSQL)
        MIGRATION_8_9_FIXES.forEach(db::execSQL)
        ORIGIN_RENAME_SQL.forEach(db::execSQL)
        android.util.Log.i("AagaaruDb", "upgraded 8 to 9")
    }
}

/** The SQL MIGRATION_9_10 runs; MigrationSqlTest checks it against the exported version 10 schema. */
val MIGRATION_9_10_SQL = listOf(
    "ALTER TABLE `categories` ADD COLUMN `colorIndex` INTEGER",
    "CREATE TABLE IF NOT EXISTS `category_renames` (`fromName` TEXT NOT NULL, `toName` TEXT NOT NULL, " +
        "`updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`fromName`))",
    "CREATE TABLE IF NOT EXISTS `question_answers` (`questionKey` TEXT NOT NULL, `answer` TEXT NOT NULL, " +
        "`answeredAtMillis` INTEGER NOT NULL, PRIMARY KEY(`questionKey`))",
    "CREATE TABLE IF NOT EXISTS `card_links` (`cardId` TEXT NOT NULL, `last4` TEXT, `statementDay` INTEGER, " +
        "`updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`cardId`))",
    "CREATE TABLE IF NOT EXISTS `account_balances` (`last4` TEXT NOT NULL, `bank` TEXT, `balancePaise` INTEGER, " +
        "`availableLimitPaise` INTEGER, `atMillis` INTEGER NOT NULL, PRIMARY KEY(`last4`))",
)

/** Adds category colours and renames, the Questions card's answers, card links and balances (0.8.0). */
val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_9_10_SQL.forEach(db::execSQL)
        android.util.Log.i("AagaaruDb", "upgraded 9 to 10")
    }
}

/**
 * 0.13.0 (second audit Y4): the email record keeps what each read changed, so Undo can put back
 * names, refunds and bills, not only the spends it added. A nullable column, so nothing else changes.
 */
const val MIGRATION_10_11_SQL = "ALTER TABLE `email_seen` ADD COLUMN `beforeJson` TEXT"

val MIGRATION_10_11 = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(MIGRATION_10_11_SQL)
        android.util.Log.i("AagaaruDb", "upgraded 10 to 11")
    }
}
