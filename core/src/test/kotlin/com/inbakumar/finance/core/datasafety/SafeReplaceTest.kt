package com.inbakumar.finance.core.datasafety

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/** Outside audit X3: a failed backup write must never leave the folder without a good backup. */
class SafeReplaceTest {
    /** A folder in memory that can fail at a chosen step. */
    private class FakeFolder : BackupFolder {
        val files = LinkedHashMap<String, Pair<String, ByteArray>>() // id to name and bytes
        private var next = 1
        var failCreate: (String) -> Boolean = { false }
        var failWrite: (String) -> Boolean = { false }
        var shortWrite: (String) -> Boolean = { false }

        override fun list() = files.map { (id, f) -> BackupFolder.Doc(id, f.first) }
        override fun create(name: String): String {
            if (failCreate(name)) throw java.io.IOException("create failed")
            val id = "d" + next++
            files[id] = name to ByteArray(0)
            return id
        }
        override fun write(id: String, bytes: ByteArray) {
            val name = files.getValue(id).first
            if (failWrite(name)) throw java.io.IOException("write failed")
            files[id] = name to (if (shortWrite(name)) bytes.copyOf(bytes.size / 2) else bytes)
        }
        override fun read(id: String) = files.getValue(id).second
        override fun delete(id: String) { files.remove(id) }
        fun byName(name: String) = files.values.filter { it.first == name }.map { it.second }
        fun add(name: String, bytes: ByteArray) { files["d" + next++] = name to bytes }
    }

    private val today = "Aagaaru-backup-2026-12-21.aagaaru"
    private val old = "old backup".toByteArray()
    private val new = "new backup".toByteArray()

    @Test fun replacesTodaysBackupAndLeavesNoTempFile() {
        val f = FakeFolder().apply { add(today, old) }
        SafeReplace.write(f, today, new)
        assertEquals(1, f.byName(today).size)
        assertArrayEquals(new, f.byName(today).single())
        assertTrue(f.byName(SafeReplace.writingName(today)).isEmpty())
    }

    @Test fun failedFirstWriteKeepsTheOldBackup() {
        val f = FakeFolder().apply { add(today, old); failWrite = { it.contains("-writing") } }
        assertThrows<java.io.IOException> { SafeReplace.write(f, today, new) }
        assertArrayEquals(old, f.byName(today).single())
        assertTrue(f.byName(SafeReplace.writingName(today)).isEmpty())
    }

    @Test fun halfWrittenFileIsCaughtAndTheOldBackupKept() {
        val f = FakeFolder().apply { add(today, old); shortWrite = { it.contains("-writing") } }
        assertThrows<java.io.IOException> { SafeReplace.write(f, today, new) }
        assertArrayEquals(old, f.byName(today).single())
    }

    @Test fun failedCreateKeepsTheOldBackup() {
        val f = FakeFolder().apply { add(today, old); failCreate = { true } }
        assertThrows<java.io.IOException> { SafeReplace.write(f, today, new) }
        assertArrayEquals(old, f.byName(today).single())
    }

    @Test fun failedFinalWriteLeavesTheCheckedCopy() {
        val f = FakeFolder().apply { add(today, old); failWrite = { it == today } }
        assertThrows<java.io.IOException> { SafeReplace.write(f, today, new) }
        // Today's old file is gone, but the checked new copy is still in the folder.
        assertArrayEquals(new, f.byName(SafeReplace.writingName(today)).single())
    }

    @Test fun keepsTheNewestFiveAndIgnoresTempFiles() {
        val f = FakeFolder()
        (14..20).forEach { f.add("Aagaaru-backup-2026-12-$it.aagaaru", old) }
        f.add("Aagaaru-backup-2026-12-13-writing.aagaaru", old)
        f.add("notes.txt", old)
        SafeReplace.write(f, today, new)
        val dated = f.files.values.map { it.first }.filter { SafeReplace.isDatedBackup(it) }.sorted()
        assertEquals(listOf(17, 18, 19, 20, 21).map { "Aagaaru-backup-2026-12-$it.aagaaru" }, dated)
        assertTrue(f.files.values.any { it.first == "notes.txt" })
    }

    @Test fun cleanupRunsOnlyAfterASuccessfulWrite() {
        val f = FakeFolder()
        (14..20).forEach { f.add("Aagaaru-backup-2026-12-$it.aagaaru", old) }
        f.failWrite = { true }
        assertThrows<java.io.IOException> { SafeReplace.write(f, today, new) }
        assertEquals(7, f.files.values.count { SafeReplace.isDatedBackup(it.first) })
    }

    @Test fun anEarlierUncheckedTempFileIsReplaced() {
        val f = FakeFolder().apply { add(SafeReplace.writingName(today), "partial".toByteArray()) }
        SafeReplace.write(f, today, new)
        assertTrue(f.byName(SafeReplace.writingName(today)).isEmpty())
        assertArrayEquals(new, f.byName(today).single())
    }

    @Test fun anEarlierCheckedCopyStaysWhenTodaysWriteFails() {
        // Second audit Y3: the leftover "-writing" copy from a failed run is that day's only good backup.
        val f = FakeFolder().apply { add(SafeReplace.writingName(today), old) }
        f.failWrite = { true }
        assertThrows<java.io.IOException> { SafeReplace.write(f, today, new) }
        assertArrayEquals(old, f.byName(SafeReplace.writingName(today)).single())
    }

    @Test fun anEarlierCheckedCopyStaysWhenTheFinalWriteFails() {
        val f = FakeFolder().apply { add(SafeReplace.writingName(today), old) }
        f.failWrite = { it == today }
        assertThrows<java.io.IOException> { SafeReplace.write(f, today, new) }
        val copies = f.byName(SafeReplace.writingName(today))
        assertTrue(copies.any { it.contentEquals(old) })
        assertTrue(copies.any { it.contentEquals(new) })
    }
}
