package com.inbakumar.finance.core.datasafety

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException

/** Second audit Y1: a set-aside job stopped after any move is finished on the next start, under the same names. */
class MoveJournalTest {
    @TempDir lateinit var dir: File

    private fun files(): List<File> {
        val db = File(dir, "finance.db")
        val all = listOf(File(dir, "finance.db-wal"), File(dir, "finance.db-shm"), db, File(dir, "db_key_v1.bin"))
        all.forEach { it.writeText("data of " + it.name) }
        return all
    }

    private fun plan(all: List<File>, ending: String) = all.map { MoveJournal.Move(it, File(it.path + ending)) }

    @Test fun movesEveryFileAndLeavesNoJournal() {
        val all = files()
        val journal = File(dir, "journal.txt")
        val ending = MoveJournal.freeEnding(all, 1000)
        assertEquals(4, MoveJournal.run(journal, "aside:1000", plan(all, ending)))
        all.forEach { assertFalse(it.exists()); assertEquals("data of " + it.name, File(it.path + ending).readText()) }
        assertFalse(journal.exists())
    }

    @Test fun aStopAfterEachMoveIsFinishedWithTheSameNames() {
        for (stopAfter in 0..3) {
            dir.listFiles()!!.forEach { it.delete() }
            val all = files()
            val journal = File(dir, "journal.txt")
            val ending = MoveJournal.freeEnding(all, 2000)
            var done = 0
            assertThrows<IOException> {
                MoveJournal.run(journal, "aside:2000", plan(all, ending)) { a, b ->
                    if (done == stopAfter) throw IOException("phone stopped")
                    MoveJournal.rename(a, b); done++
                }
            }
            assertTrue(journal.exists(), "journal kept after a stop at move $stopAfter")
            val finished = MoveJournal.resume(journal)!!
            assertEquals("aside:2000", finished.tag)
            assertEquals(4 - stopAfter, finished.moved)
            all.forEach { assertFalse(it.exists()); assertEquals("data of " + it.name, File(it.path + ending).readText()) }
            assertFalse(journal.exists())
        }
    }

    @Test fun neverMovesOverAFileThatIsThere() {
        val all = files()
        val journal = File(dir, "journal.txt")
        File(all[2].path + ".setaside-3").writeText("older copy")
        assertThrows<IOException> { MoveJournal.run(journal, "x", plan(all, ".setaside-3")) }
        assertEquals("older copy", File(all[2].path + ".setaside-3").readText())
        assertEquals("data of finance.db", all[2].readText())
    }

    @Test fun freeEndingIsSharedByAllFiles() {
        val all = files()
        File(all[3].path + ".setaside-5").writeText("key copy")
        // The key's name is taken, so every file moves to -2, keeping database and key paired.
        assertEquals(".setaside-5-2", MoveJournal.freeEnding(all, 5))
    }

    @Test fun missingFilesAreSkipped() {
        val all = files()
        all[1].delete()
        assertEquals(3, MoveJournal.run(File(dir, "j"), "x", plan(all, ".setaside-9")))
        assertFalse(File(all[1].path + ".setaside-9").exists())
    }

    @Test fun noJournalMeansNothingToFinish() {
        assertNull(MoveJournal.resume(File(dir, "none")))
    }

    @Test fun aSecondJobWaitsForTheFirst() {
        val all = files()
        val journal = File(dir, "journal.txt")
        journal.writeText("AGMJ1\tfirst\n")
        assertThrows<IOException> { MoveJournal.run(journal, "second", plan(all, ".setaside-1")) }
        all.forEach { assertTrue(it.exists()) }
    }
}
