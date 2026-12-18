package com.inbakumar.finance.app.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.inbakumar.finance.core.budget.BudgetPlanner
import com.inbakumar.finance.core.budget.alertLevel
import com.inbakumar.finance.core.dedupe.DuplicateDetector
import com.inbakumar.finance.core.importer.BackupCsvImporter
import com.inbakumar.finance.core.report.MonthReport
import com.inbakumar.finance.core.report.MonthReporter
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The one place that reads and writes money data. Everything stays on the phone:
 * the app has no internet permission.
 */
class FinanceRepository(
    private val context: Context,
    val zone: ZoneId = ZoneId.of("Asia/Kolkata"),
) {
    private val openLock = Mutex()
    @Volatile private var db: FinanceDatabase? = null

    suspend fun database(): FinanceDatabase = db ?: openLock.withLock {
        db ?: withContext(Dispatchers.IO) { FinanceDatabase.open(context) }.also { db = it }
    }

    /**
     * Reads a backup file the user picked and replaces any earlier backup import with it,
     * in one database transaction (all or nothing). The picked file itself is not copied.
     */
    suspend fun importBackupCsv(uri: Uri, nowMillis: Long = System.currentTimeMillis()): ImportEntity =
        withContext(Dispatchers.IO) {
            val parsed = context.contentResolver.openInputStream(uri)?.use { stream ->
                BackupCsvImporter(zone).import(utf8Reader(stream))
            } ?: error("The file could not be opened.")
            val pairs = DuplicateDetector().findPairs(parsed.transactions)
            val r = parsed.report
            val summary = ImportEntity(
                importedAtMillis = nowMillis,
                records = r.records,
                transactions = parsed.transactions.size,
                categoryRules = parsed.categoryRules.size,
                billReminders = parsed.billReminders.size,
                categories = parsed.categories.size,
                skipped = r.skippedNoDate + r.skippedBadAmount,
                duplicatePairs = pairs.size,
            )
            val database = database()
            database.withTransaction {
                database.duplicates().deleteByOrigin(ORIGIN_IMPORT)
                database.transactions().deleteByOrigin(ORIGIN_IMPORT)
                database.reference().deleteRules(ORIGIN_IMPORT)
                database.reference().deleteBills(ORIGIN_IMPORT)
                val idsBySourceRow = HashMap<Int, Long>(parsed.transactions.size * 2)
                parsed.transactions.chunked(CHUNK).forEach { batch ->
                    val ids = database.transactions().insertAll(batch.map { it.toEntity(ORIGIN_IMPORT) })
                    batch.forEachIndexed { i, t -> idsBySourceRow[t.sourceRow] = ids[i] }
                }
                database.duplicates().insertAll(linkDuplicatePairs(pairs, idsBySourceRow, ORIGIN_IMPORT))
                parsed.categoryRules.chunked(CHUNK).forEach { batch ->
                    database.reference().insertRules(batch.map { it.toEntity(ORIGIN_IMPORT) })
                }
                database.reference().insertBills(parsed.billReminders.map { it.toEntity(ORIGIN_IMPORT) })
                database.reference().upsertCategories(parsed.categories.map { it.toEntity() })
                database.imports().insert(summary)
            }
            summary
        }

    /**
     * Records Don's call on one pair. "Same spend" hides the later row from totals; "different"
     * keeps both. Nothing is deleted, so [undoDuplicate] can put it back.
     */
    suspend fun decideDuplicate(pairId: Long, sameSpend: Boolean, nowMillis: Long = System.currentTimeMillis()) {
        val database = database()
        database.withTransaction {
            val pair = database.duplicates().get(pairId) ?: return@withTransaction
            database.duplicates().setDecision(pairId, if (sameSpend) DECISION_SAME else DECISION_DIFFERENT, nowMillis)
            database.transactions().setExcluded(pair.secondId, sameSpend)
        }
    }

    suspend fun undoDuplicate(pairId: Long) {
        val database = database()
        database.withTransaction {
            val pair = database.duplicates().get(pairId) ?: return@withTransaction
            database.duplicates().setDecision(pairId, DECISION_PENDING, null)
            if (database.duplicates().otherSameCalls(pair.secondId, pairId) == 0) {
                database.transactions().setExcluded(pair.secondId, false)
            }
        }
    }

    /**
     * Sets budgets from the last 6 complete months (see BudgetPlanner). Budgets Don edited himself
     * are kept as they are. Returns how many budgets were set.
     */
    suspend fun suggestBudgets(nowMillis: Long = System.currentTimeMillis()): Int = withContext(Dispatchers.IO) {
        val database = database()
        val now = Instant.ofEpochMilli(nowMillis)
        val (thisMonthStart, _) = monthRange(now, zone)
        val from = YearMonth.from(now.atZone(zone)).minusMonths(6).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val spends = database.transactions().spendsBetween(SPEND_KINDS, from, thisMonthStart).map { it.toModel() }
        val suggestions = BudgetPlanner(zone).suggest(spends, now.atZone(zone).toLocalDate())
        database.withTransaction {
            val existing = database.budgets().allNow().associateBy { it.category }
            existing.values.filter { it.source == BUDGET_AUTO && suggestions.none { s -> s.category == it.category } }
                .forEach { database.budgets().delete(it.category) }
            database.budgets().upsert(
                suggestions.filter { existing[it.category]?.source != BUDGET_MANUAL }.map {
                    BudgetEntity(it.category, it.monthlyPaise, BUDGET_AUTO, nowMillis)
                },
            )
        }
        suggestions.size
    }

    suspend fun setBudget(category: String, monthlyPaise: Long, nowMillis: Long = System.currentTimeMillis()) {
        require(monthlyPaise > 0) { "A budget must be more than zero." }
        database().budgets().upsert(listOf(BudgetEntity(category, monthlyPaise, BUDGET_MANUAL, nowMillis)))
    }

    suspend fun removeBudget(category: String) = database().budgets().delete(category)

    /**
     * Finds budgets that crossed 70, 90 or 100% this month and haven't alerted at that step yet.
     * Each step is recorded as sent before it is returned, so it alerts once a month.
     */
    suspend fun newBudgetAlerts(nowMillis: Long = System.currentTimeMillis()): List<BudgetAlert> =
        withContext(Dispatchers.IO) {
            val database = database()
            val now = Instant.ofEpochMilli(nowMillis)
            val (from, to) = monthRange(now, zone)
            val month = YearMonth.from(now.atZone(zone)).toString()
            val spent = database.transactions().spendByCategoryNow(SPEND_KINDS, from, to)
                .associate { it.category to it.totalPaise }
            database.budgets().allNow().mapNotNull { b ->
                val used = spent[b.category] ?: 0
                val level = alertLevel(used, b.monthlyPaise) ?: return@mapNotNull null
                val inserted = database.budgets().recordAlert(BudgetAlertEntity(b.category, month, level, nowMillis))
                if (inserted == -1L) null else BudgetAlert(b.category, level, used, b.monthlyPaise)
            }
        }

    /**
     * Explains [month]: what went over budget, what rose against a typical month and which
     * merchants drove it (see MonthReporter). Budgets compared are the ones set now.
     */
    suspend fun monthReport(month: YearMonth, nowMillis: Long = System.currentTimeMillis()): MonthReport =
        withContext(Dispatchers.IO) {
            val database = database()
            val (from, to) = reportRange(month, zone)
            val spends = database.transactions().spendsBetween(SPEND_KINDS, from, to).map { it.toModel() }
            val budgets = database.budgets().allNow().associate { it.category to it.monthlyPaise }
            val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
            MonthReporter(zone).report(spends, month, today, budgets)
        }

    /** The month of the oldest counted spend, or null with none. */
    suspend fun oldestSpendMonth(): YearMonth? = withContext(Dispatchers.IO) {
        database().transactions().oldestSpendMillis(SPEND_KINDS)?.let { YearMonth.from(Instant.ofEpochMilli(it).atZone(zone)) }
    }

    private companion object {
        const val CHUNK = 1_000

        /** UTF-8 reader that drops a leading byte-order mark, which some exports add. */
        fun utf8Reader(stream: InputStream): BufferedReader {
            val reader = BufferedReader(InputStreamReader(stream, Charsets.UTF_8))
            reader.mark(1)
            if (reader.read() != 0xFEFF) reader.reset()
            return reader
        }
    }
}
