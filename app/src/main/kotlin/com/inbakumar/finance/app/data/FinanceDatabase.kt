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
    ],
    version = 3,
    // From version 3 the schema is exported (app/schemas) so each migration can be checked.
    exportSchema = true,
)
abstract class FinanceDatabase : RoomDatabase() {
    abstract fun transactions(): TransactionDao
    abstract fun reference(): ReferenceDao
    abstract fun imports(): ImportDao
    abstract fun duplicates(): DuplicateDao
    abstract fun budgets(): BudgetDao

    companion object {
        const val FILE_NAME = "finance.db"

        /** Opens the SQLCipher-encrypted database. Call off the main thread: it touches the Keystore. */
        fun open(context: Context): FinanceDatabase {
            val app = context.applicationContext
            System.loadLibrary("sqlcipher")
            val dbFile = app.getDatabasePath(FILE_NAME)
            val passphrase = DatabaseKey.passphrase(app, databaseExists = dbFile.exists()) {
                // The key is gone (app data partly cleared). The old file can never be read again,
                // so remove it; Don re-imports his backup.
                app.deleteDatabase(FILE_NAME)
            }
            return Room.databaseBuilder(app, FinanceDatabase::class.java, FILE_NAME)
                .openHelperFactory(SupportOpenHelperFactory(passphrase))
                // Version 1 held only the backup import, which Don can re-import. Every later
                // version change gets a real migration.
                .fallbackToDestructiveMigrationFrom(1)
                // Version 2 holds Don's duplicate decisions, so it is migrated, not rebuilt.
                .addMigrations(MIGRATION_2_3)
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
