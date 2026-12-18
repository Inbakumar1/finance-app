package com.inbakumar.finance.core.report

import com.inbakumar.finance.core.importer.BackupCsvImporter
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test

/** Runs only with BACKUP_CSV set. Prints counts only, never amounts or names. */
class RealBackupReportSmokeTest {
    @Test fun reportsOnRealBackup() {
        val path = System.getProperty("backup.csv").orEmpty()
        assumeTrue(path.isNotEmpty() && File(path).exists())
        val txns = File(path).bufferedReader().use { BackupCsvImporter().import(it) }.transactions
        val today = LocalDate.of(2026, 12, 18)
        for (m in listOf(YearMonth.of(2026, 11), YearMonth.of(2026, 12))) {
            val r = MonthReporter().report(txns, m, today, emptyMap())
            println("month=$m complete=${r.isComplete} history=${r.historyMonths} rises=${r.rises.size} " +
                "risesWithMerchants=${r.rises.count { it.merchants.isNotEmpty() }} savings=${r.savings.size} oneOffs=${r.oneOffs.size} " +
                "aboveTypical=${r.changePaise > 0}")
        }
    }
}
