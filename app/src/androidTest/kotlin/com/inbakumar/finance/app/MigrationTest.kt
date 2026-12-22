package com.inbakumar.finance.app

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.inbakumar.finance.app.data.FinanceDatabase
import com.inbakumar.finance.app.data.MIGRATION_2_3
import com.inbakumar.finance.app.data.MIGRATION_3_4
import com.inbakumar.finance.app.data.MIGRATION_4_5
import com.inbakumar.finance.app.data.MIGRATION_5_6
import com.inbakumar.finance.app.data.MIGRATION_6_7
import com.inbakumar.finance.app.data.MIGRATION_7_8
import com.inbakumar.finance.app.data.MIGRATION_8_9
import com.inbakumar.finance.app.data.MIGRATION_9_10
import com.inbakumar.finance.app.data.MIGRATION_10_11
import androidx.sqlite.db.SupportSQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * An app update must keep Don's data. Builds each older database layout from Room's saved
 * schema, adds made-up rows, upgrades to the current version and checks the layout and the rows.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), FinanceDatabase::class.java)

    private fun SupportSQLiteDatabase.addSampleRows() {
        execSQL(
            "INSERT INTO transactions (id, sourceRow, timeMillis, amountPaise, currency, kind, rawType, bank, " +
                "accountLast4, merchant, note, category, referenceNo, fromSms, origin, excluded) VALUES " +
                "(1, 1, 1000, 25000, 'INR', 'EXPENSE', 'EXPENSE', 'TESTBANK', '0000', 'Sample Store', NULL, 'Food', NULL, 1, 'import', 0), " +
                "(2, 2, 1060, 25000, 'INR', 'EXPENSE', 'EXPENSE', 'TESTBANK', '0000', 'Sample Store', NULL, 'Food', NULL, 1, 'import', 1)",
        )
        execSQL(
            "INSERT INTO duplicate_pairs (id, firstId, secondId, certain, decision, decidedAtMillis, origin) " +
                "VALUES (1, 1, 2, 0, 'SAME', 500, 'import')",
        )
    }

    private fun SupportSQLiteDatabase.single(sql: String): Long = query(sql).use { it.moveToFirst(); it.getLong(0) }
    private fun SupportSQLiteDatabase.text(sql: String): String = query(sql).use { it.moveToFirst(); it.getString(0) }

    private fun SupportSQLiteDatabase.assertSampleRowsKept() {
        assertEquals(2L, single("SELECT COUNT(*) FROM transactions"))
        assertEquals(1L, single("SELECT excluded FROM transactions WHERE id = 2"))
        assertEquals(1L, single("SELECT COUNT(*) FROM duplicate_pairs WHERE decision = 'SAME'"))
        assertEquals(0L, single("SELECT COUNT(*) FROM bills"))
    }

    @Test
    fun version3To4KeepsDataAndBudgets() {
        helper.createDatabase("m3.db", 3).apply {
            addSampleRows()
            execSQL("INSERT INTO budgets (category, monthlyPaise, source, updatedAtMillis) VALUES ('Food', 800000, 'manual', 1)")
            close()
        }
        val db = helper.runMigrationsAndValidate("m3.db", 4, true, MIGRATION_3_4)
        db.assertSampleRowsKept()
        assertEquals(800000L, db.single("SELECT monthlyPaise FROM budgets WHERE category = 'Food'"))
        // The new bills table works.
        db.execSQL(
            "INSERT INTO bills (name, billType, intervalMonths, dueDay, nextDueEpochDay, source, edited, active, updatedAtMillis) " +
                "VALUES ('Rent', 'MANUAL', 1, 5, 20000, 'manual', 0, 1, 1)",
        )
        assertEquals(1L, db.single("SELECT COUNT(*) FROM bills"))
    }

    /** Version 2's schema was not saved; it is version 3 without the two budget tables. */
    @Test
    fun version2To4KeepsDuplicateCalls() {
        helper.createDatabase("m2.db", 3).apply {
            addSampleRows()
            execSQL("DROP TABLE budgets")
            execSQL("DROP TABLE budget_alerts")
            execSQL("PRAGMA user_version = 2")
            close()
        }
        val db = helper.runMigrationsAndValidate("m2.db", 4, true, MIGRATION_2_3, MIGRATION_3_4)
        db.assertSampleRowsKept()
        assertEquals(0L, db.single("SELECT COUNT(*) FROM budgets"))
    }

    @Test
    fun version4To5KeepsDataAndCountsEveryCategory() {
        helper.createDatabase("m4.db", 4).apply {
            addSampleRows()
            execSQL("INSERT INTO categories (name, iconKey) VALUES ('Food', NULL), ('Investment', 'chart')")
            close()
        }
        val db = helper.runMigrationsAndValidate("m4.db", 5, true, MIGRATION_4_5)
        db.assertSampleRowsKept()
        assertEquals(2L, db.single("SELECT COUNT(*) FROM categories WHERE counted = 1"))
        db.execSQL("UPDATE categories SET counted = 0 WHERE name = 'Investment'")
        assertEquals(1L, db.single("SELECT COUNT(*) FROM categories WHERE counted = 0"))
        db.execSQL("INSERT INTO transaction_edits (spendKey, category, updatedAtMillis) VALUES ('k', 'Food', 1)")
        assertEquals(1L, db.single("SELECT COUNT(*) FROM transaction_edits"))
    }

    @Test
    fun version5To6KeepsDataAndAddsSmsRecord() {
        helper.createDatabase("m5.db", 5).apply {
            addSampleRows()
            close()
        }
        val db = helper.runMigrationsAndValidate("m5.db", 6, true, MIGRATION_5_6)
        db.assertSampleRowsKept()
        db.execSQL("INSERT INTO sms_seen (smsId, receivedMillis, bank, outcome) VALUES (1, 2, 'HDFC Bank', 'IGNORED')")
        assertEquals(1L, db.single("SELECT COUNT(*) FROM sms_seen WHERE dismissed = 0"))
    }

    @Test
    fun version6To7KeepsDataAndAddsReminderAndEmailTables() {
        helper.createDatabase("m6.db", 6).apply {
            addSampleRows()
            execSQL("INSERT INTO sms_seen (smsId, receivedMillis, bank, outcome) VALUES (1, 2, 'HDFC Bank', 'NOT_UNDERSTOOD')")
            close()
        }
        val db = helper.runMigrationsAndValidate("m6.db", 7, true, MIGRATION_6_7)
        db.assertSampleRowsKept()
        assertEquals(1L, db.single("SELECT COUNT(*) FROM sms_seen"))
        db.execSQL("INSERT INTO sms_leftovers (smsId, receivedMillis, bank, kind) VALUES (5, 6, 'HDFC Bank', 'bill due')")
        db.execSQL("INSERT INTO email_seen (emailId, readAtMillis, transactionId, outcome) VALUES ('m1', 7, 1, 'MATCHED')")
        assertEquals(1L, db.single("SELECT COUNT(*) FROM email_seen WHERE transactionId = 1"))
    }

    @Test
    fun version7To8KeepsDataAndAddsMonthlyBudget() {
        helper.createDatabase("m7.db", 7).apply {
            addSampleRows()
            execSQL("INSERT INTO email_seen (emailId, readAtMillis, transactionId, outcome) VALUES ('m1', 7, 1, 'MATCHED')")
            close()
        }
        val db = helper.runMigrationsAndValidate("m7.db", 8, true, MIGRATION_7_8)
        db.assertSampleRowsKept()
        assertEquals(1L, db.single("SELECT COUNT(*) FROM email_seen"))
        db.execSQL("INSERT INTO monthly_budget (fromMonth, amountPaise, updatedAtMillis) VALUES ('2026-12', 10000000, 8)")
        assertEquals(10000000L, db.single("SELECT amountPaise FROM monthly_budget WHERE fromMonth = '2026-12'"))
        db.execSQL("INSERT INTO transaction_edits (spendKey, category, updatedAtMillis, amountPaise, merchant) VALUES ('k', 'Food', 9, 73500, 'Shop')")
        assertEquals(73_500L, db.single("SELECT amountPaise FROM transaction_edits WHERE spendKey = 'k'"))
    }

    @Test
    fun version8To9RemovesFakeCategoriesAndFixesAccountTransfers() {
        helper.createDatabase("m8.db", 8).apply {
            addSampleRows()
            // 0.6.0 read the backup file's colour codes as names; a real category and one in use stay.
            execSQL("INSERT INTO categories (name, iconKey, counted) VALUES ('-11534436', NULL, 1), ('sBGColor16', NULL, 1), " +
                "('CategoryColorBills', NULL, 1), ('Food', NULL, 1), ('Gift', NULL, 1), ('-42940', NULL, 1)")
            execSQL("UPDATE transactions SET category = '-42940' WHERE id = 2")
            // An SMS "spend" whose shop is only a masked account number was a transfer.
            execSQL(
                "INSERT INTO transactions (id, sourceRow, timeMillis, amountPaise, currency, kind, rawType, bank, accountLast4, " +
                    "merchant, note, category, referenceNo, fromSms, origin, excluded) VALUES " +
                    "(3, 0, 2000, 1200000, 'INR', 'EXPENSE', 'SMS', 'Kotak', '5050', 'X5050', NULL, NULL, NULL, 1, 'sms', 0), " +
                    "(4, 0, 3000, 30000, 'INR', 'EXPENSE', 'SMS', 'Kotak', '5050', 'SWIGGY', NULL, NULL, NULL, 1, 'sms', 0), " +
                    // Rows from a backup import, under an older origin name, and an older review-pair name.
                    "(5, 7, 4000, 50000, 'INR', 'EXPENSE', 'EXPENSE', 'TESTBANK', '0000', 'Corner Shop', NULL, 'Food', NULL, 1, 'oldname', 0)",
            )
            execSQL("INSERT INTO duplicate_pairs (id, firstId, secondId, certain, decision, decidedAtMillis, origin) VALUES (2, 4, 5, 0, 'PENDING', NULL, 'sms-oldname')")
            close()
        }
        val db = helper.runMigrationsAndValidate("m8.db", 9, true, MIGRATION_8_9)
        assertEquals(5L, db.single("SELECT COUNT(*) FROM transactions"))
        assertEquals("import", db.text("SELECT origin FROM transactions WHERE id = 5"))
        assertEquals("sms-import", db.text("SELECT origin FROM duplicate_pairs WHERE id = 2"))
        assertEquals(1L, db.single("SELECT COUNT(*) FROM transactions WHERE id = 3 AND origin = 'sms'"))
        assertEquals(1L, db.single("SELECT excluded FROM transactions WHERE id = 2"))
        assertEquals(1L, db.single("SELECT COUNT(*) FROM duplicate_pairs WHERE decision = 'SAME'"))
        // Gone: the unused colour codes. Kept: real names, and a code a spend still uses.
        assertEquals(0L, db.single("SELECT COUNT(*) FROM categories WHERE name IN ('-11534436', 'sBGColor16', 'CategoryColorBills')"))
        assertEquals(3L, db.single("SELECT COUNT(*) FROM categories WHERE name IN ('Food', 'Gift', '-42940')"))
        assertEquals(1L, db.single("SELECT COUNT(*) FROM transactions WHERE id = 3 AND kind = 'TRANSFER' AND merchant IS NULL"))
        assertEquals(1L, db.single("SELECT COUNT(*) FROM transactions WHERE id = 4 AND kind = 'EXPENSE' AND merchant = 'SWIGGY'"))
        // The new tables and columns work.
        db.execSQL("INSERT INTO payee_rules (payeeKey, label, updatedAtMillis) VALUES ('mom upi', 'Mom UPI', 1)")
        db.execSQL("INSERT INTO class_rules (merchantKey, regularity, updatedAtMillis) VALUES ('swiggy', 'REGULAR', 1)")
        db.execSQL("UPDATE transactions SET regularityOwn = 'EXCEPTIONAL' WHERE id = 4")
        db.execSQL("UPDATE categories SET regularity = 'REGULAR' WHERE name = 'Food'")
        assertEquals(1L, db.single("SELECT COUNT(*) FROM transactions WHERE regularityOwn = 'EXCEPTIONAL'"))
    }

    @Test
    fun version9To10KeepsDataAndAddsCategoryLooksQuestionsCardsAndBalances() {
        helper.createDatabase("m9.db", 9).apply {
            addSampleRows()
            execSQL("INSERT INTO categories (name, iconKey, counted, regularity) VALUES ('Food', NULL, 1, 'REGULAR')")
            execSQL("INSERT INTO class_rules (merchantKey, regularity, updatedAtMillis) VALUES ('sample store', 'REGULAR', 1)")
            close()
        }
        val db = helper.runMigrationsAndValidate("m9.db", 10, true, MIGRATION_9_10)
        db.assertSampleRowsKept()
        assertEquals("REGULAR", db.text("SELECT regularity FROM categories WHERE name = 'Food'"))
        assertEquals(1L, db.single("SELECT COUNT(*) FROM categories WHERE name = 'Food' AND colorIndex IS NULL"))
        assertEquals(1L, db.single("SELECT COUNT(*) FROM class_rules"))
        db.execSQL("UPDATE categories SET iconKey = 'restaurant', colorIndex = 3 WHERE name = 'Food'")
        db.execSQL("INSERT INTO category_renames (fromName, toName, updatedAtMillis) VALUES ('Food', 'Eating out', 1)")
        db.execSQL("INSERT INTO question_answers (questionKey, answer, answeredAtMillis) VALUES ('big:1', 'KEEP', 1)")
        db.execSQL("INSERT INTO card_links (cardId, last4, statementDay, updatedAtMillis) VALUES ('card_a', '0000', 12, 1)")
        db.execSQL("INSERT INTO account_balances (last4, bank, balancePaise, availableLimitPaise, atMillis) VALUES ('0000', 'TESTBANK', 100, NULL, 1)")
        assertEquals(3L, db.single("SELECT colorIndex FROM categories WHERE name = 'Food'"))
        assertEquals("Eating out", db.text("SELECT toName FROM category_renames WHERE fromName = 'Food'"))
        assertEquals(12L, db.single("SELECT statementDay FROM card_links WHERE cardId = 'card_a'"))
    }

    @Test
    fun version10To11KeepsDataAndAddsTheEmailUndoRecord() {
        helper.createDatabase("m10.db", 10).apply {
            addSampleRows()
            execSQL("INSERT INTO email_seen (emailId, readAtMillis, transactionId, outcome) VALUES ('e1', 1, NULL, 'ADDED')")
            close()
        }
        val db = helper.runMigrationsAndValidate("m10.db", 11, true, MIGRATION_10_11)
        db.assertSampleRowsKept()
        assertEquals(1L, db.single("SELECT COUNT(*) FROM email_seen WHERE emailId = 'e1' AND beforeJson IS NULL"))
        db.execSQL("UPDATE email_seen SET beforeJson = '{}' WHERE emailId = 'e1'")
        assertEquals("{}", db.text("SELECT beforeJson FROM email_seen WHERE emailId = 'e1'"))
    }
}
