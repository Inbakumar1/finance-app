package com.inbakumar.finance.core.datasafety

import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Locks an Aagaaru backup with Don's own password, not the phone's key, so it can be opened on a
 * new phone. The key comes from the password with PBKDF2 (SHA-256, many rounds) and a random salt;
 * the data is sealed with AES-256-GCM, so a wrong password or a changed file is caught.
 *
 * File layout: the magic line, then salt (16 bytes), rounds (4 bytes), IV (12 bytes), sealed data.
 */
object BackupCrypto {
    private val MAGIC = "AAGAARU-BACKUP-1\n".toByteArray(Charsets.US_ASCII)
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    /** OWASP 2023 advice for PBKDF2-HMAC-SHA256 (audit E2). Each file stores its own rounds, so older backups still open. */
    const val ROUNDS = 600_000
    const val MIN_PASSWORD = 8

    class WrongPassword : Exception("That password doesn't open this backup.")
    class NotABackup : Exception("This file isn't an Aagaaru backup.")

    fun encrypt(plain: ByteArray, password: CharArray, rounds: Int = ROUNDS): ByteArray {
        require(password.size >= MIN_PASSWORD) { "Use a password of at least $MIN_PASSWORD characters." }
        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(password, salt, rounds), GCMParameterSpec(128, iv))
        cipher.updateAAD(MAGIC)
        val sealed = cipher.doFinal(plain)
        return ByteBuffer.allocate(MAGIC.size + SALT_BYTES + 4 + IV_BYTES + sealed.size)
            .put(MAGIC).put(salt).putInt(rounds).put(iv).put(sealed).array()
    }

    fun decrypt(file: ByteArray, password: CharArray): ByteArray {
        if (file.size < MAGIC.size + SALT_BYTES + 4 + IV_BYTES + 16 || !file.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) {
            throw NotABackup()
        }
        val buf = ByteBuffer.wrap(file, MAGIC.size, file.size - MAGIC.size)
        val salt = ByteArray(SALT_BYTES).also { buf.get(it) }
        val rounds = buf.int
        if (rounds !in 10_000..5_000_000) throw NotABackup()
        val iv = ByteArray(IV_BYTES).also { buf.get(it) }
        val sealed = ByteArray(buf.remaining()).also { buf.get(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(password, salt, rounds), GCMParameterSpec(128, iv))
        cipher.updateAAD(MAGIC)
        return try {
            cipher.doFinal(sealed)
        } catch (e: AEADBadTagException) {
            throw WrongPassword()
        }
    }

    /** True when [file] starts like an Aagaaru backup. */
    fun looksLikeBackup(file: ByteArray): Boolean = file.size > MAGIC.size && file.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)

    private fun key(password: CharArray, salt: ByteArray, rounds: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, rounds, 256)
        try {
            val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(bytes, "AES")
        } finally {
            spec.clearPassword()
        }
    }
}
