package com.inbakumar.finance.core.datasafety

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Moves a set of files as one job that can always be finished (second audit Y1).
 *
 * Before the first move, the whole plan (every "from" and "to" name, and a tag saying what the
 * job is) is written to a small journal file in one step. Then the files move one by one. If the
 * app stops part-way, [resume] on the next start reads the journal and finishes the same moves
 * under the same names, so a set-aside database and its key always end up with the same ending.
 *
 * Nothing is ever deleted or written over. A move whose target already exists stops the job with
 * an error and leaves both files where they are.
 */
object MoveJournal {
    data class Move(val from: File, val to: File)

    /** What [resume] finished: the job's tag and how many files it moved. */
    data class Finished(val tag: String, val moved: Int)

    /** Moves one file in one rename, never over an existing file. Throws when it can't. */
    fun rename(from: File, to: File) {
        if (to.exists()) throw IOException("Can't move " + from.name + ": " + to.name + " is already there")
        Files.move(from.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE)
    }

    /**
     * The first ending ".setaside-<stamp>", then "-2", "-3" and so on, that is free for every file
     * in [files], so files set aside together always share one ending.
     */
    fun freeEnding(files: List<File>, stamp: Long, base: String = ".setaside"): String {
        var ending = "$base-$stamp"
        var n = 2
        while (files.any { File(it.path + ending).exists() }) ending = "$base-$stamp-" + n++
        return ending
    }

    /**
     * Runs [moves] as one job tagged [tag]. Files that don't exist are skipped. Throws on the first
     * move that fails; the journal then stays, so [resume] can finish the job later.
     */
    fun run(journal: File, tag: String, moves: List<Move>, mover: (File, File) -> Unit = ::rename): Int {
        if (journal.exists()) throw IOException("An earlier file move hasn't finished yet")
        require('\n' !in tag && '\t' !in tag) { "bad tag" }
        val text = buildString {
            append("AGMJ1\t").append(tag).append('\n')
            moves.forEach { append(it.from.path).append('\t').append(it.to.path).append('\n') }
        }
        val tmp = File(journal.path + ".tmp")
        tmp.writeText(text)
        check(tmp.readText() == text) { "The move plan did not read back" }
        Files.move(tmp.toPath(), journal.toPath(), StandardCopyOption.ATOMIC_MOVE)
        val moved = apply(moves, mover)
        journal.delete()
        return moved
    }

    /**
     * Finishes a job a stop left half done. Returns what it finished, or null when there was no
     * job. Throws, keeping the journal, when a move still can't be made.
     */
    fun resume(journal: File, mover: (File, File) -> Unit = ::rename): Finished? {
        File(journal.path + ".tmp").takeIf { it.exists() }?.delete() // a plan that never started
        if (!journal.exists()) return null
        val lines = journal.readLines().filter { it.isNotEmpty() }
        val head = lines.firstOrNull()?.split('\t')
        if (head == null || head.size != 2 || head[0] != "AGMJ1") throw IOException("The move plan is damaged")
        val moves = lines.drop(1).map { line ->
            val parts = line.split('\t')
            if (parts.size != 2) throw IOException("The move plan is damaged")
            Move(File(parts[0]), File(parts[1]))
        }
        val moved = apply(moves, mover)
        journal.delete()
        return Finished(head[1], moved)
    }

    private fun apply(moves: List<Move>, mover: (File, File) -> Unit): Int {
        var moved = 0
        for (m in moves) {
            when {
                !m.from.exists() -> Unit // already moved, or never there
                m.to.exists() -> throw IOException("Can't move " + m.from.name + ": " + m.to.name + " is already there")
                else -> { mover(m.from, m.to); moved++ }
            }
        }
        return moved
    }
}
