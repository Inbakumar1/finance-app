package com.inbakumar.finance.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.inbakumar.finance.app.data.FinanceDatabase
import com.inbakumar.finance.app.data.ORIGIN_IMPORT
import com.inbakumar.finance.app.data.TransactionEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** The real database on a real Android: SQLCipher, the Keystore-wrapped key, and the lost-key path. */
@RunWith(AndroidJUnit4::class)
class EncryptedDatabaseTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    // Its own file and key, so the app's real database is never touched.
    private val dbName = "encryption-test.db"
    private val keyName = "encryption_test_key.bin"
    private val keyFile get() = File(context.noBackupFilesDir, keyName)
    private fun open() = FinanceDatabase.open(context, dbName, keyName)

    private fun sample() = TransactionEntity(
        sourceRow = 1, timeMillis = 1_000, amountPaise = 25_000, currency = "INR", kind = "EXPENSE",
        rawType = "EXPENSE", bank = "TESTBANK", accountLast4 = "0000", merchant = "Sample Store", note = null,
        category = "Food", referenceNo = null, fromSms = true, origin = ORIGIN_IMPORT,
    )

    private fun wipe() {
        context.deleteDatabase(dbName)
        keyFile.delete()
    }

    @Before fun setUp() = wipe()
    @After fun tearDown() = wipe()

    @Test
    fun dataSurvivesReopenAndFileIsEncrypted() = runBlocking {
        open().apply {
            transactions().insertAll(listOf(sample()))
            close()
        }
        val file = context.getDatabasePath(dbName)
        val header = file.inputStream().use { s -> ByteArray(16).also { s.read(it) } }
        assertFalse("database file must not be plain SQLite", String(header, Charsets.US_ASCII).startsWith("SQLite format 3"))
        assertTrue("wrapped key must exist", keyFile.exists())
        assertFalse("key file must not hold the raw 32-byte key", keyFile.length() == 32L)

        val reopened = open()
        assertEquals(1, reopened.transactions().count().first())
        reopened.close()
    }

    @Test
    fun lostKeyStartsAnEmptyDatabaseInsteadOfCrashing() = runBlocking {
        open().apply {
            transactions().insertAll(listOf(sample()))
            close()
        }
        keyFile.delete()
        val fresh = open()
        assertEquals(0, fresh.transactions().count().first())
        fresh.close()
    }
}
