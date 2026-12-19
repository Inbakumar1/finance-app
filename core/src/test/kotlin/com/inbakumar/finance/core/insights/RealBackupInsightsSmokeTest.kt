package com.inbakumar.finance.core.insights

import com.inbakumar.finance.core.importer.BackupCsvImporter
import com.inbakumar.finance.core.model.TxnKind
import java.io.File
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test

/** Runs only with BACKUP_CSV set. Prints counts only, never amounts, names or account digits. */
class RealBackupInsightsSmokeTest {
    @Test fun homeFiguresOnRealBackup() {
        val path = System.getProperty("backup.csv").orEmpty()
        assumeTrue(path.isNotEmpty() && File(path).exists())
        val zone = ZoneId.of("Asia/Kolkata")
        val txns = File(path).bufferedReader().use { BackupCsvImporter(zone).import(it) }.transactions
        val spends = txns.filter { it.kind.isSpend }
        val points = spends.map { SpendPoint(it.time.toEpochMilli(), it.amountPaise, it.category ?: "Uncategorised") }
        val month = YearMonth.of(2026, 12)
        val trend = Insights.monthlyTotals(points, month, 6, zone)
        val avg = Insights.averageOfCompleteMonths(trend, month)
        println("trendMonthsWithSpend=${trend.count { it.totalPaise > 0 }} percentOfAvgKnown=${Insights.percentOf(trend.last().totalPaise, avg) != null}")
        val dec = points.filter { YearMonth.from(Instant.ofEpochMilli(it.timeMillis).atZone(zone)) == month }
        val slices = Insights.slices(dec.groupBy { it.category }.mapValues { (_, v) -> v.sumOf { it.amountPaise } })
        println("decCategories=${dec.map { it.category }.toSet().size} slices=${slices.size} percentSum=${slices.sumOf { it.percent }}")
        val groups = txns.filter { it.kind != TxnKind.BILL && (it.bank != null || it.accountLast4 != null) }
            .groupBy { (it.bank?.trim() ?: "") + "|" + (it.accountLast4 ?: "") }
        val withLast4 = groups.filterKeys { !it.endsWith("|") }
        val recentCut = Instant.parse("2026-09-18T00:00:00Z").toEpochMilli()
        println(
            "accountGroups=${groups.size} withLast4=${withLast4.size} withLast4AtLeast3=${withLast4.count { it.value.size >= 3 }} " +
                "withLast4UsedLast90Days=${withLast4.count { g -> g.value.any { it.time.toEpochMilli() >= recentCut } }} " +
                "withLast4AtLeast3AndRecent=${withLast4.count { g -> g.value.size >= 3 && g.value.any { it.time.toEpochMilli() >= recentCut } }}",
        )
    }
}
