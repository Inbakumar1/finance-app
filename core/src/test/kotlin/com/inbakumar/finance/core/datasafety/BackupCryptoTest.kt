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
