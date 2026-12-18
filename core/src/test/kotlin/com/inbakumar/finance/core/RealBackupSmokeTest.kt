package com.inbakumar.finance.core

import com.inbakumar.finance.core.dedupe.DuplicateDetector
import com.inbakumar.finance.core.importer.BackupCsvImporter
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Runs only when BACKUP_CSV points at a real export on this machine. Prints counts only,
 * never rows, and checks that no full account number survives the import.
 */
class RealBackupSmokeTest {
    @Test fun `real backup imports cleanly`() {
        val path = System.getProperty("backup.csv").orEmpty()
        if (path.isBlank()) return
        val result = File(path).reader(Charsets.UTF_8).use { BackupCsvImporter().import(it) }
        val r = result.report
        println("records=${r.records} txns=${r.transactions} rules=${r.categoryRules} accountNames=${r.accountMappings} " +
            "bills=${r.billReminders} categories=${r.categories} noDate=${r.skippedNoDate} badAmount=${r.skippedBadAmount} " +
            "masked=${r.maskedAccounts} other=${r.other}")
        println("duplicatePairs=${DuplicateDetector().findPairs(result.transactions).size}")
        assertTrue(result.transactions.all { (it.accountLast4?.count(Char::isDigit) ?: 0) <= 4 })
        assertTrue(r.transactions > 0)
    }
}
