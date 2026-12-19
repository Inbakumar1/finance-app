package com.inbakumar.finance.app.reinstall

import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.inbakumar.finance.app.FinanceApp
import com.inbakumar.finance.app.datasafety.BackupFile
import com.inbakumar.finance.app.data.BudgetEntity
import com.inbakumar.finance.app.data.MonthlyBudgetEntity
import com.inbakumar.finance.app.data.ORIGIN_MANUAL
import com.inbakumar.finance.app.data.TransactionEditEntity
import com.inbakumar.finance.app.data.TransactionEntity
import com.inbakumar.finance.core.datasafety.BackupCrypto
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/*
 * A real backup, uninstall, reinstall and restore. CI runs step 1, then step 2 as a separate run:
 * the build tool uninstalls the app between runs, which wipes its database and its Keystore key,
 * exactly as a lost or reset phone would. The backup file waits in /data/local/tmp, outside the app.
 * Made-up data only.
 */
internal const val SHARED_FILE = "/data/local/tmp/aagaaru-reinstall-test.aagaaru"
internal const val TEST_PASSWORD = "made-up-test-pw-2026"
internal const val ROWS = 250

internal fun sample(i: Int) = TransactionEntity(
    sourceRow = 0, timeMillis = 1_766_000_000_000L + i * 60_000L, amountPaise = 100_00L + i, currency = "INR",
    kind = if (i % 10 == 0) "INCOME" else "EXPENSE", rawType = "EXPENSE", bank = "TESTBANK", accountLast4 = "0000",
    merchant = "Sample shop $i", note = if (i % 7 == 0) "#test tag" else null, category = "Food",
    referenceNo = null, fromSms = false, origin = ORIGIN_MANUAL,
)

@RunWith(AndroidJUnit4::class)
class BackupStep1WriteTest {
    @Test
    fun writeBackupBeforeUninstall() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<FinanceApp>()
        val db = app.repository.database()
        db.transactions().insertAll((1..ROWS).map(::sample))
        db.budgets().upsert(listOf(BudgetEntity("Food", 8_000_00, "manual", 1)))
        db.budgets().upsertMonthly(MonthlyBudgetEntity("2026-12", 60_000_00, 2))
        db.edits().upsert(TransactionEditEntity("key", "Fuel", 3, amountPaise = 735_00, merchant = "Edited shop"))
        val locked = BackupCrypto.encrypt(BackupFile.dump(db), TEST_PASSWORD.toCharArray())
        val ui = InstrumentationRegistry.getInstrumentation().uiAutomation
        val pipes = ui.executeShellCommandRw("dd of=$SHARED_FILE")
        ParcelFileDescriptor.AutoCloseOutputStream(pipes[1]).use { it.write(locked) }
        ParcelFileDescriptor.AutoCloseInputStream(pipes[0]).use { it.readBytes() }
        val check = ui.executeShellCommand("ls -l $SHARED_FILE")
        val listing = ParcelFileDescriptor.AutoCloseInputStream(check).use { it.readBytes().toString(Charsets.UTF_8) }
        assertTrue("backup file was not written: $listing", listing.contains("aagaaru-reinstall-test"))
    }
}

@RunWith(AndroidJUnit4::class)
class BackupStep2RestoreTest {
    @Test
    fun restoreAfterReinstall() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<FinanceApp>()
        val db = app.repository.database()
        // A fresh install: nothing from step 1 is left in the app itself.
        assertEquals(0, db.transactions().count().first())
        assertFalse(BackupFile.password(app) != null)
        val ui = InstrumentationRegistry.getInstrumentation().uiAutomation
        val file = ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand("cat $SHARED_FILE")).use { it.readBytes() }
        assertTrue("backup file missing after reinstall (${file.size} bytes)", BackupCrypto.looksLikeBackup(file))
        val restored = BackupFile.restore(db, BackupCrypto.decrypt(file, TEST_PASSWORD.toCharArray()))
        assertEquals(ROWS, restored)
        assertEquals(ROWS, db.transactions().count().first())
        assertEquals(60_000_00L, db.budgets().monthlyChanges().first().single().amountPaise)
        assertEquals(8_000_00L, db.budgets().allNow().single().monthlyPaise)
        assertEquals("Edited shop", db.edits().find("key")?.merchant)
        ui.executeShellCommand("rm $SHARED_FILE").close()
    }
}
