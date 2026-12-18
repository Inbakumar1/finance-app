package com.inbakumar.finance.core.bills

import com.inbakumar.finance.core.importer.BackupCsvImporter
import java.io.File
import java.time.LocalDate
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test

/** Runs only with BACKUP_CSV set. Prints counts only, never amounts or names. */
class RealBackupBillSmokeTest {
    @Test fun findsBillsInRealBackup() {
        val path = System.getProperty("backup.csv").orEmpty()
        assumeTrue(path.isNotEmpty() && File(path).exists())
        val imp = File(path).bufferedReader().use { BackupCsvImporter().import(it) }
        val today = LocalDate.of(2026, 12, 18)
        val bills = BillPlanner().plan(imp.billNotices, today)
        println("notices=${imp.billNotices.size} withDue=${imp.billNotices.count { it.due != null }} bills=${bills.size} " +
            "types=${bills.groupingBy { it.billType }.eachCount()} intervals=${bills.groupingBy { it.intervalMonths }.eachCount()} " +
            "unpaidLast=${bills.count { !it.lastPaid }} overdue=${bills.count { it.nextDue.isBefore(today) }} dueIn7=${bills.count { !it.nextDue.isAfter(today.plusDays(7)) }}")
    }
}
