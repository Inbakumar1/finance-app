package com.inbakumar.finance.core.insights

import com.inbakumar.finance.core.importer.BackupCsvImporter
import java.io.File
import java.time.Instant
import java.time.ZoneId
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test

/** Runs only with BACKUP_CSV set. Prints counts only, never amounts or shop names. */
class RealBackupSubscriptionsSmokeTest {
    @Test fun subscriptionsOnRealBackup() {
        val path = System.getProperty("backup.csv").orEmpty()
        assumeTrue(path.isNotEmpty() && File(path).exists())
        val zone = ZoneId.of("Asia/Kolkata")
        val txns = File(path).bufferedReader().use { BackupCsvImporter(zone).import(it) }.transactions
        val charges = txns.filter { it.kind.isSpend && !it.merchant.isNullOrBlank() }
            .map { Charge(it.time.toEpochMilli(), it.amountPaise, it.merchant!!) }
        val now = Instant.parse("2026-12-17T12:00:00Z").toEpochMilli()
        val subs = Subscriptions.find(charges, now)
        println("chargesWithShop=${charges.size} subscriptions=${subs.size} priceUp=${subs.count { it.priceUp }} months=${subs.map { it.months }.sorted()}")
    }
}
