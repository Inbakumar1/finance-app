package com.inbakumar.finance.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.io.File
import java.io.IOException
import java.security.InvalidKeyException
import java.security.KeyStore
import java.security.SecureRandom
import java.security.UnrecoverableKeyException
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The database passphrase: 32 random bytes, stored only in wrapped form.
 *
 * The wrapping key is an AES-256 key that lives inside the Android Keystore and never leaves it.
 * The wrapped passphrase sits in the app's no-backup folder, so it is excluded from cloud and
 * device-transfer backups as well (see data_extraction_rules.xml).
 *
 * 0.12.0 (outside audit X1, X2): only a key that is really gone counts as lost. Any other error
 * (a busy Keystore after a restart, a file that can't be read) stops with [KeyUnavailableException]
 * and touches no file, so the screen can offer "Try again". A set-aside copy is never deleted or
 * replaced: each one gets its own dated name, and a failed move stops instead of deleting.
 */
internal object DatabaseKey {
    private const val ALIAS = "finance_db_wrap_v1"
    private const val FILE = "db_key_v1.bin"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val UNWRAP_TRIES = 3
    private const val RETRY_WAIT_MS = 400L
    const val SET_ASIDE = ".setaside"

    /** The key can't be read just now, but nothing says it is gone. No file was changed. */
    class KeyUnavailableException(cause: Throwable) :
        IOException("The database key can't be read just now; nothing was changed", cause)

    /** The Keystore holds no key under our name while a wrapped key file exists. */
    class KeyMissingException : Exception("The Keystore has no database wrapping key")

    /** The wrapped key file is too short to be a wrapped key. */
    class KeyFileDamagedException : Exception("The database key file is damaged")

    enum class Failure { TEMPORARY, LOST }

    /**
     * Sorts a failure to read the key. Only these mean the key is gone for good: Android says the
     * Keystore key was invalidated or can't be recovered, the Keystore no longer has the key, the
     * key file is damaged, or the stored key was locked with a different key (the GCM check
     * fails). Everything else (Keystore busy, file read errors, unknown errors) is TEMPORARY.
     */
    fun classify(error: Throwable): Failure {
        var e: Throwable? = error
        var depth = 0
        while (e != null && depth < 8) {
            when (e) {
                is KeyPermanentlyInvalidatedException, is UnrecoverableKeyException,
                is KeyMissingException, is KeyFileDamagedException, is AEADBadTagException,
                -> return Failure.LOST
            }
            e = e.cause
            depth++
        }
        return Failure.TEMPORARY
    }

    /**
     * Moves [file] to "<name>.setaside-<stamp>" (with "-2", "-3" if that name is taken) and
     * returns the new file. Never deletes anything: if the move fails it throws and [file] stays.
     */
    fun setAside(file: File, stamp: Long): File? {
        if (!file.exists()) return null
        var kept = File(file.path + SET_ASIDE + "-" + stamp)
        var n = 2
        while (kept.exists()) kept = File(file.path + SET_ASIDE + "-" + stamp + "-" + n++)
        if (!file.renameTo(kept)) throw IOException("Could not set aside " + file.name + "; nothing was deleted")
        return kept
    }

    /** Every set-aside copy of [file] made by any version: "<name>.setaside" and "<name>.setaside-…". */
    fun setAsideCopies(file: File): List<File> =
        file.parentFile?.listFiles()?.filter { it.name.startsWith(file.name + SET_ASIDE) }.orEmpty()

    /**
     * Tries [read] up to [tries] times. Returns its value, or the last error once it is sorted as
     * LOST (no more tries: a gone key won't come back by waiting) or the tries run out.
     */
    fun <T> tryRead(tries: Int = UNWRAP_TRIES, waitMs: Long = RETRY_WAIT_MS, read: () -> T): Result<T> {
        var last: Throwable = IllegalStateException("key read not tried")
        for (attempt in 0 until tries) {
            try {
                return Result.success(read())
            } catch (e: Throwable) {
                last = e
                if (classify(e) == Failure.LOST) break
            }
            if (attempt < tries - 1 && waitMs > 0) Thread.sleep(waitMs)
        }
        return Result.failure(last)
    }

    fun passphrase(
        context: Context,
        databaseExists: Boolean,
        keyFileName: String = FILE,
        onKeyLost: () -> Unit,
    ): ByteArray {
        val file = File(context.noBackupFilesDir, keyFileName)
        if (file.exists()) {
            val read = tryRead { unwrap(readKeyFile(file), existingWrappingKey()) }
            read.getOrNull()?.let { return it }
            val error = read.exceptionOrNull() ?: IllegalStateException("key read failed")
            if (classify(error) == Failure.TEMPORARY) throw KeyUnavailableException(error)
            // The key is gone for good. [onKeyLost] sets the key file and the database aside as
            // one journaled job (second audit Y1); nothing is deleted.
            onKeyLost()
        } else if (databaseExists) {
            onKeyLost()
        }
        // Never write a new key over one that is still there.
        check(!file.exists()) { "The old database key is still there; nothing was replaced" }
        return newKey(file)
    }

    /** Makes and saves a new database key. */
    private fun newKey(file: File): ByteArray {
        val wrapKey = wrappingKey()
        val passphrase = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val wrapped = try {
            wrap(passphrase, wrapKey)
        } catch (e: InvalidKeyException) {
            // The Keystore key itself is unusable (KeyPermanentlyInvalidatedException is one kind):
            // replace it once rather than leave the app unable to make a new database.
            deleteWrappingKey()
            wrap(passphrase, wrappingKey())
        }
        val tmp = File(file.path + ".tmp")
        tmp.writeBytes(wrapped)
        check(tmp.readBytes().contentEquals(wrapped)) { "Could not save the database key" }
        com.inbakumar.finance.core.datasafety.MoveJournal.rename(tmp, file)
        return passphrase
    }

    private fun readKeyFile(file: File): ByteArray {
        val bytes = file.readBytes()
        if (bytes.size <= IV_BYTES + TAG_BITS / 8) throw KeyFileDamagedException()
        return bytes
    }

    /**
     * True when [keyFile] (a set-aside key) can still be opened with today's Keystore key, so the
     * data set aside with it can come back. Changes nothing.
     */
    fun canOpen(keyFile: File): Boolean = runCatching { unwrap(readKeyFile(keyFile), existingWrappingKey()) }.isSuccess

    /** Seals a small secret (the backup password) with the same Keystore key, for the no-backup folder. */
    fun seal(plain: ByteArray): ByteArray = wrap(plain, wrappingKey())

    /** Opens what [seal] made, or null when the Keystore key changed. */
    fun open(blob: ByteArray): ByteArray? = runCatching { unwrap(blob, existingWrappingKey()) }.getOrNull()

    private fun wrap(plain: ByteArray, key: SecretKey): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        return cipher.iv + cipher.doFinal(plain)
    }

    private fun unwrap(blob: ByteArray, key: SecretKey): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, blob, 0, IV_BYTES))
        return cipher.doFinal(blob, IV_BYTES, blob.size - IV_BYTES)
    }

    /**
     * Second audit Y13: where the phone keeps the key that locks the database. "StrongBox" (a
     * separate security chip), "Secure hardware" (the phone's trusted area), "Software only", or
     * null when it can't be told. Changes nothing.
     */
    fun keyStorage(): String? = runCatching {
        val key = existingWrappingKey()
        val factory = javax.crypto.SecretKeyFactory.getInstance(key.algorithm, "AndroidKeyStore")
        val info = factory.getKeySpec(key, android.security.keystore.KeyInfo::class.java) as android.security.keystore.KeyInfo
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            when (info.securityLevel) {
                KeyProperties.SECURITY_LEVEL_STRONGBOX -> "StrongBox"
                KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT -> "Secure hardware"
                KeyProperties.SECURITY_LEVEL_SOFTWARE -> "Software only"
                else -> null
            }
        } else {
            @Suppress("DEPRECATION") val inside = info.isInsideSecureHardware
            if (inside) "Secure hardware" else "Software only"
        }
    }.getOrNull()

    /** Removes the Keystore key itself, for "Delete all my data" (audit E17). */
    fun forgetAll() = runCatching { deleteWrappingKey() }

    private fun deleteWrappingKey() {
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(ALIAS)
    }

    /** The existing Keystore key. Never makes one: reading must not replace a key that is only slow. */
    private fun existingWrappingKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!store.containsAlias(ALIAS)) throw KeyMissingException()
        return store.getKey(ALIAS, null) as? SecretKey ?: throw KeyMissingException()
    }

    private fun wrappingKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }
}
