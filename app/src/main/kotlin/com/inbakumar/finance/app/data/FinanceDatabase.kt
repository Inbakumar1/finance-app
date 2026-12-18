package com.inbakumar.finance.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [
        TransactionEntity::class,
        CategoryRuleEntity::class,
        BillReminderEntity::class,
        CategoryEntity::class,
        ImportEntity::class,
        DuplicatePairEntity::class,
    ],
    version = 2,
    // Schema export comes with the first migration of data that can't be rebuilt from a backup.
    exportSchema = false,
)
abstract class FinanceDatabase : RoomDatabase() {
    abstract fun transactions(): TransactionDao
    abstract fun reference(): ReferenceDao
    abstract fun imports(): ImportDao
    abstract fun duplicates(): DuplicateDao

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
                .build()
        }
    }
}
