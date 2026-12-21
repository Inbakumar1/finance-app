package com.inbakumar.finance.app.data

import android.app.Application
import android.security.keystore.KeyPermanentlyInvalidatedException
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.security.KeyStoreException
import java.security.ProviderException
import java.security.UnrecoverableKeyException
import javax.crypto.AEADBadTagException

/**
 * Outside audit X1 and X2: a key that is only slow to read must never count as lost, and
 * setting data aside must never delete it. These tests fake each failure.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class DatabaseKeyTest {
    @Test fun onlyRealKeyLossCountsAsLost() {
        val lost = listOf(
            KeyPermanentlyInvalidatedException(), UnrecoverableKeyException(), AEADBadTagException(),
            DatabaseKey.KeyMissingException(), DatabaseKey.KeyFileDamagedException(),
            // Android often wraps the cause.
            IllegalStateException("wrapped", KeyPermanentlyInvalidatedException()),
        )
        lost.forEach { assertEquals(it.toString(), DatabaseKey.Failure.LOST, DatabaseKey.classify(it)) }
    }

    @Test fun busyKeystoreAndFileErrorsAreTemporary() {
        val temporary = listOf(
            KeyStoreException("busy after boot"), ProviderException("keystore daemon not ready"),
            IOException("read failed"), IllegalStateException("unknown"), RuntimeException(),
        )
        temporary.forEach { assertEquals(it.toString(), DatabaseKey.Failure.TEMPORARY, DatabaseKey.classify(it)) }
    }

    @Test fun aSlowKeystoreIsTriedAgainAndThenWorks() {
        var calls = 0
        val result = DatabaseKey.tryRead(tries = 3, waitMs = 0) {
            calls++
            if (calls < 3) throw ProviderException("busy") else "key"
        }
        assertEquals("key", result.getOrNull())
        assertEquals(3, calls)
    }

    @Test fun aKeystoreThatStaysBusyEndsAsTemporary() {
        val result = DatabaseKey.tryRead(tries = 3, waitMs = 0) { throw KeyStoreException("busy") }
        assertEquals(DatabaseKey.Failure.TEMPORARY, DatabaseKey.classify(result.exceptionOrNull()!!))
    }

    @Test fun aLostKeyIsNotTriedAgain() {
        var calls = 0
        val result = DatabaseKey.tryRead(tries = 3, waitMs = 0) { calls++; throw KeyPermanentlyInvalidatedException() }
        assertEquals(1, calls)
        assertEquals(DatabaseKey.Failure.LOST, DatabaseKey.classify(result.exceptionOrNull()!!))
    }

    @Test fun setAsideNeverReplacesAnEarlierCopy() {
        val dir = Files.createTempDirectory("aside").toFile()
        val db = File(dir, "finance.db")
        db.writeText("first data")
        val first = DatabaseKey.setAside(db, 1000)!!
        db.writeText("second data")
        val second = DatabaseKey.setAside(db, 1000)!! // same stamp: gets its own name
        assertFalse(db.exists())
        assertEquals("first data", first.readText())
        assertEquals("second data", second.readText())
        assertEquals(2, DatabaseKey.setAsideCopies(db).size)
    }

    @Test fun setAsideStopsWithoutDeletingWhenTheMoveFails() {
        val dir = Files.createTempDirectory("aside").toFile()
        val db = File(dir, "finance.db")
        db.writeText("real data")
        // The folder is read-only, so the move fails.
        assertTrue(dir.setWritable(false))
        try {
            DatabaseKey.setAside(db, 2000)
            // Some test machines run as root and can still write; then the move simply worked.
            assertTrue(DatabaseKey.setAsideCopies(db).isNotEmpty())
        } catch (e: IOException) {
            assertEquals("real data", db.readText())
        } finally {
            dir.setWritable(true)
        }
    }

    @Test fun findsCopiesFromOlderVersionsToo() {
        val dir = Files.createTempDirectory("aside").toFile()
        val key = File(dir, "db_key_v1.bin")
        File(dir, "db_key_v1.bin.setaside").writeText("0.10.0 copy")
        File(dir, "db_key_v1.bin.setaside-123").writeText("0.12.0 copy")
        File(dir, "other.bin").writeText("not a copy")
        assertEquals(setOf("db_key_v1.bin.setaside", "db_key_v1.bin.setaside-123"), DatabaseKey.setAsideCopies(key).map { it.name }.toSet())
    }

    @Test fun missingFileIsNothingToSetAside() {
        val dir = Files.createTempDirectory("aside").toFile()
        assertEquals(null, DatabaseKey.setAside(File(dir, "none"), 1))
        if (File(dir, "none").exists()) fail("made a file")
    }
}
