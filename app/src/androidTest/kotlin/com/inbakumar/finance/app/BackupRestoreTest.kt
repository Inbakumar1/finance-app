package com.inbakumar.finance.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.inbakumar.finance.app.datasafety.BackupFile
import com.inbakumar.finance.app.data.FinanceDatabase
import com.inbakumar.finance.app.reinstall.sample
import com.inbakumar.finance.core.datasafety.BackupCrypto
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Backup and restore on a real Android, with a new key in between, as on a new phone. */
@RunWith(AndroidJUnit4::class)
class BackupRestoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dbName = "backup-test.db"
    private val keyName = "backup_test_key.bin"
    private fun open() = FinanceDatabase.open(context, dbName, keyName)
    private fun wipe() {
        context.deleteDatabase(dbName)
        File(context.noBackupFilesDir, keyName).delete()
    }

    @Before fun setUp() = wipe()
    @After fun tearDown() = wipe()

    @Test
    fun backupOpensWithANewKeyAndReplacesEverything() = runBlocking {
        val first = open()
        first.transactions().insertAll((1..40).map(::sample))
        val locked = BackupCrypto.encrypt(BackupFile.dump(first), "made-up-test-pw".toCharArray())
        first.close()
        wipe() // the old key and database are gone, as on a new phone

        val fresh = open()
        fresh.transactions().insertAll(listOf(sample(999))) // something that the restore must replace
        val n = BackupFile.restore(fresh, BackupCrypto.decrypt(locked, "made-up-test-pw".toCharArray()))
        assertEquals(40, n)
        assertEquals(40, fresh.transactions().count().first())
        assertTrue(fresh.transactions().exportBetween(0, Long.MAX_VALUE).none { it.merchant == "Sample shop 999" })
        fresh.close()
    }

    /**
     * E5 (1.1.1): a damaged, cut or wrong backup leaves every entry as it was. A row that breaks the
     * insert half way must roll back the tables already cleared, so nothing is lost.
     */
    @Test
    fun aBadBackupChangesNothing() = runBlocking {
        val db = open()
        db.transactions().insertAll((1..12).map(::sample))
        val good = BackupFile.dump(db).toString(Charsets.UTF_8)
        val bad = listOf(
            "not a backup at all",
            good.take(good.length / 2),
            good.replace("\"Aagaaru\"", "\"Another app\""),
            good.replace(Regex("\"dbVersion\"\\s*:\\s*\\d+"), "\"dbVersion\":999"),
            // A transactions row with a missing cell fails part way, after the tables were cleared.
            good.replaceFirst(Regex("\"rows\"\\s*:\\s*\\[\\s*\\["), "\"rows\":[[]],\"x\":[["),
        )
        bad.forEach { text ->
            runCatching { BackupFile.restore(db, text.toByteArray(Charsets.UTF_8)) }
            assertEquals("after a bad backup", 12, db.transactions().count().first())
        }
        db.close()
    }

    @Test
    fun wrongPasswordChangesNothing() = runBlocking {
        val db = open()
        db.transactions().insertAll((1..5).map(::sample))
        val locked = BackupCrypto.encrypt(BackupFile.dump(db), "made-up-test-pw".toCharArray())
        var refused = false
        try { BackupCrypto.decrypt(locked, "not-the-password".toCharArray()) } catch (e: BackupCrypto.WrongPassword) { refused = true }
        assertTrue(refused)
        assertEquals(5, db.transactions().count().first())
        db.close()
    }
}
