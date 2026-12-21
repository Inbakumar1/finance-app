package com.inbakumar.finance.app.data

import java.io.File

/**
 * Small text files kept sealed with the app's Keystore key (audit E13): taught SMS wordings, Don's
 * card list, card rules, shop names he renamed and the widget's figures. Before 0.10.0 these were
 * plain files; a plain file is still read once and sealed on the next write.
 */
internal object SealedText {
    private val MAGIC = "AGS1".toByteArray(Charsets.US_ASCII)

    /** A sealed file exists but can't be opened just now. Nothing should be written over it. */
    class SealedUnavailableException(name: String) : java.io.IOException("Could not open $name just now")

    /**
     * The file's text, or null when it is missing. When the file exists but can't be read or
     * opened, this throws [SealedUnavailableException] instead of returning null (outside audit X1):
     * a caller that reads, changes and writes back would otherwise replace the whole file with
     * only its change.
     */
    fun read(file: File): String? {
        if (!file.exists()) return null
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: throw SealedUnavailableException(file.name)
        if (bytes.size >= MAGIC.size && bytes.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) {
            return DatabaseKey.open(bytes.copyOfRange(MAGIC.size, bytes.size))?.toString(Charsets.UTF_8)
                ?: throw SealedUnavailableException(file.name)
        }
        return bytes.toString(Charsets.UTF_8)
    }

    /** Seals [text] into [file], replacing it in one step. */
    fun write(file: File, text: String) {
        val tmp = File(file.path + ".tmp")
        tmp.writeBytes(MAGIC + DatabaseKey.seal(text.toByteArray(Charsets.UTF_8)))
        if (!tmp.renameTo(file)) {
            file.delete()
            check(tmp.renameTo(file)) { "Could not save ${file.name}" }
        }
    }

    /** Seals a file written before 0.10.0 in place. */
    fun sealIfPlain(file: File) {
        if (!file.exists()) return
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return
        if (bytes.size >= MAGIC.size && bytes.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) return
        write(file, bytes.toString(Charsets.UTF_8))
    }
}
