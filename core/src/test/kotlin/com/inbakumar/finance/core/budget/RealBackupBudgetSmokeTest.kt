package com.inbakumar.finance.core.budget

import com.inbakumar.finance.core.importer.BackupCsvImporter
import java.io.File
import java.time.LocalDate
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test

/** Runs only with BACKUP_CSV set. Prints counts only, never amounts or names. */
class RealBackupBudgetSmokeTest {
    @Test fun suggestsBudgetsFromRealBackup() {
        val path = System.getProperty("backup.csv").orEmpty()
        assumeTrue(path.isNotEmpty() && File(path).exists())
        val txns = File(path).bufferedReader().use { BackupCsvImporter().import(it) }.transactions
        val s = BudgetPlanner().suggest(txns, LocalDate.of(2026, 12, 18))
        println("budgetCategories=${s.size} sixOfSix=${s.count { it.monthsWithSpend == 6 }} uncategorisedIncluded=${s.any { it.category == UNCATEGORISED }}")
    }
}
