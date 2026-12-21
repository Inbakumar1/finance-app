package com.inbakumar.finance.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.InvalidKeyException
import java.security.KeyStore
import java.security.SecureRandom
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
 */
internal object DatabaseKey {
    private const val ALIAS = "finance_db_wrap_v1"
    private const val FILE = "db_key_v1.bin"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val UNWRAP_TRIES = 3
    private const val RETRY_WAIT_MS = 400L

    /** Moves [file] to "<name>.setaside", replacing an older set-aside copy. */
    fun setAside(file: File) {
        if (!file.exists()) return
        val kept = File(file.path + ".setaside")
        kept.delete()
        if (!file.renameTo(kept)) file.delete()
    }

    fun passphrase(
        context: Context,
        databaseExists: Boolean,
        keyFileName: String = FILE,
        onKeyLost: () -> Unit,
    ): ByteArray {
        val file = File(context.noBackupFilesDir, keyFileName)
        if (file.exists()) {
            // A Keystore that is busy just after boot can fail once, so try a few times before
            // treating the key as lost (audit E1).
            repeat(UNWRAP_TRIES) { attempt ->
                runCatching { return unwrap(file.readBytes(), wrappingKey()) }
                if (attempt < UNWRAP_TRIES - 1) Thread.sleep(RETRY_WAIT_MS)
            }
            // The Keystore key changed (for example after a device reset of the Keystore). The
            // wrapped key is set aside, never deleted, in case the Keystore comes back.
            setAside(file)
        }
        if (databaseExists) onKeyLost()
        val wrapKey = wrappingKey()
        val passphrase = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val wrapped = try {
            wrap(passphrase, wrapKey)
        } catch (e: InvalidKeyException) {
            // The Keystore key itself is unusable (KeyPermanentlyInvalidatedException is one kind):
            // replace it once rather than leave the app unable to open its database.
            deleteWrappingKey()
            wrap(passphrase, wrappingKey())
        }
        val tmp = File(file.path + ".tmp")
        tmp.writeBytes(wrapped)
        check(tmp.renameTo(file)) { "Could not save the database key" }
        return passphrase
    }

    /** Seals a small secret (the backup password) with the same Keystore key, for the no-backup folder. */
    fun seal(plain: ByteArray): ByteArray = wrap(plain, wrappingKey())

    /** Opens what [seal] made, or null when the Keystore key changed. */
    fun open(blob: ByteArray): ByteArray? = runCatching { unwrap(blob, wrappingKey()) }.getOrNull()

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

    /** Removes the Keystore key itself, for "Delete all my data" (audit E17). */
    fun forgetAll() = runCatching { deleteWrappingKey() }

    private fun deleteWrappingKey() {
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(ALIAS)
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
