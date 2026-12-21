package com.inbakumar.finance.core.datasafety

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class BackupCryptoTest {
    private val data = "{\"tables\":{}} ₹ ஆகாறு".toByteArray()

    @Test fun roundTrip() {
        val file = BackupCrypto.encrypt(data, "correct horse".toCharArray(), rounds = 20_000)
        assertTrue(BackupCrypto.looksLikeBackup(file))
        assertContentEquals(data, BackupCrypto.decrypt(file, "correct horse".toCharArray()))
    }

    /** Backups made before 0.10.0 used 210,000 rounds and must still open (audit E2). */
    @Test fun olderRoundsStillOpen() {
        val old = BackupCrypto.encrypt(data, "correct horse".toCharArray(), rounds = 210_000)
        assertContentEquals(data, BackupCrypto.decrypt(old, "correct horse".toCharArray()))
        assertTrue(BackupCrypto.ROUNDS >= 600_000)
    }

    @Test fun wrongPasswordIsCaught() {
        val file = BackupCrypto.encrypt(data, "correct horse".toCharArray(), rounds = 20_000)
        assertFailsWith<BackupCrypto.WrongPassword> { BackupCrypto.decrypt(file, "wrong horse".toCharArray()) }
    }

    @Test fun changedFileIsCaught() {
        val file = BackupCrypto.encrypt(data, "correct horse".toCharArray(), rounds = 20_000)
        file[file.size - 1] = (file[file.size - 1].toInt() xor 1).toByte()
        assertFailsWith<BackupCrypto.WrongPassword> { BackupCrypto.decrypt(file, "correct horse".toCharArray()) }
    }

    @Test fun otherFilesAreRefused() {
        assertFailsWith<BackupCrypto.NotABackup> { BackupCrypto.decrypt("Date,Amount\n".toByteArray(), "correct horse".toCharArray()) }
    }

    @Test fun shortPasswordIsRefused() {
        assertFailsWith<IllegalArgumentException> { BackupCrypto.encrypt(data, "short".toCharArray()) }
    }
}
