package com.inbakumar.finance.core.sms

import com.inbakumar.finance.core.importer.BackupCsvImporter
import java.io.File
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test

/**
 * Runs only with BACKUP_CSV set. Learns from spends before 1 Nov 2026, guesses the categories
 * of later ones and prints how many it got right. Counts only, never names or amounts.
 */
class RealBackupGuessSmokeTest {
    @Test fun guessesOnRealBackup() {
        val path = System.getProperty("backup.csv").orEmpty()
        assumeTrue(path.isNotEmpty() && File(path).exists())
        val parsed = File(path).bufferedReader().use { BackupCsvImporter().import(it) }
        val cut = java.time.Instant.parse("2026-10-31T18:30:00Z")
        val spends = parsed.transactions.filter { it.kind.isSpend && !it.merchant.isNullOrBlank() && !it.category.isNullOrBlank() }
        val (before, after) = spends.partition { it.time.isBefore(cut) }
        val history = before.groupBy { it.merchant!! }
            .mapValues { (_, v) -> v.groupingBy { it.category!! }.eachCount().maxBy { it.value }.key }
        val g = CategoryGuesser(history)
        var right = 0; var wrong = 0; var none = 0
        after.forEach { t -> when (g.guess(t.merchant)) { null -> none++; t.category -> right++; else -> wrong++ } }
        println("guessTest later=${after.size} right=$right wrong=$wrong none=$none")
    }
}
