package com.inbakumar.finance.core.datasafety

/**
 * A folder of files, as the backup writer sees it. The app's version wraps Android's folder
 * access; tests use a fake that can fail at any step.
 */
interface BackupFolder {
    data class Doc(val id: String, val name: String)

    fun list(): List<Doc>

    /** Makes an empty file and returns its id. */
    fun create(name: String): String

    fun write(id: String, bytes: ByteArray)

    fun read(id: String): ByteArray

    fun delete(id: String)
}

/**
 * Writes a backup so that a failure at any step still leaves at least one good backup with
 * today's name or a checked copy beside it (outside audit X3). The order:
 *
 * 1. Write the new backup under a "-writing" name and read it back. If it doesn't match, it is
 *    removed and the old backup is untouched.
 * 2. Only now remove the old backup with today's name: the checked copy stands in for it.
 * 3. Write the backup again under today's name and read it back.
 * 4. Remove the "-writing" copy, then keep only the newest [keep] backups.
 *
 * If step 3 fails, the checked "-writing" copy stays in the folder, so a backup is never lost.
 * A "-writing" copy left by an earlier run is removed only after step 3 has been checked.
 */
object SafeReplace {
    const val PREFIX = "Aagaaru-backup-"
    const val SUFFIX = ".aagaaru"
    private const val WRITING = "-writing"

    fun writingName(name: String): String = name.removeSuffix(SUFFIX) + WRITING + SUFFIX

    /** Backups that count for keeping the newest few: dated ones, not "-writing" copies. */
    fun isDatedBackup(name: String): Boolean = name.startsWith(PREFIX) && name.endsWith(SUFFIX) && WRITING !in name

    /** Returns the id of the backup under [name]. Throws when the backup couldn't be written and checked. */
    fun write(folder: BackupFolder, name: String, bytes: ByteArray, keep: Int = 5): String {
        val temp = writingName(name)
        val before = folder.list()
        // A "-writing" copy left by an earlier failed run may be the only checked copy of that
        // day's backup (second audit Y3), so it stays until today's backup is written and checked.
        val leftovers = before.filter { it.name == temp }

        val tempId = writeChecked(folder, temp, bytes)
        before.filter { it.name == name }.forEach { folder.delete(it.id) }
        val finalId = writeChecked(folder, name, bytes) // on failure the checked temp copies stay
        runCatching { folder.delete(tempId) }
        leftovers.forEach { runCatching { folder.delete(it.id) } }

        before.filter { it.name != name && isDatedBackup(it.name) }
            .sortedByDescending { it.name }.drop(keep - 1)
            .forEach { runCatching { folder.delete(it.id) } }
        return finalId
    }

    /** Writes [bytes] as [name] and reads them back. A copy that doesn't match is removed and this throws. */
    private fun writeChecked(folder: BackupFolder, name: String, bytes: ByteArray): String {
        val id = folder.create(name)
        val ok = runCatching {
            folder.write(id, bytes)
            folder.read(id).contentEquals(bytes)
        }.getOrDefault(false)
        if (!ok) {
            runCatching { folder.delete(id) }
            throw java.io.IOException("The backup file couldn't be written and checked: $name")
        }
        return id
    }
}
