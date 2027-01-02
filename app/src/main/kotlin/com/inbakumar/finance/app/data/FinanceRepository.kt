package com.inbakumar.finance.app.data

import com.inbakumar.finance.core.period.FinMonth

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.inbakumar.finance.core.bills.BillPlanner
import com.inbakumar.finance.core.bills.RecurringBill
import com.inbakumar.finance.core.bills.billReminderStep
import com.inbakumar.finance.core.budget.BudgetPlanner
import com.inbakumar.finance.core.budget.alertLevel
import com.inbakumar.finance.core.dedupe.DuplicateDetector
import com.inbakumar.finance.core.importer.BackupCsvImporter
import com.inbakumar.finance.core.insights.Insights
import com.inbakumar.finance.core.insights.MonthTotal
import com.inbakumar.finance.core.insights.SpendPoint
import com.inbakumar.finance.core.report.MonthReport
import com.inbakumar.finance.core.model.TxnKind
import com.inbakumar.finance.core.report.MonthReporter
import com.inbakumar.finance.core.sms.CategoryGuesser
import com.inbakumar.finance.core.sms.MoneyFixes
import com.inbakumar.finance.core.sms.SmsMessage
import com.inbakumar.finance.core.sms.SmsParser
import com.inbakumar.finance.core.sms.SmsResult
import com.inbakumar.finance.core.questions.QEntry
import com.inbakumar.finance.core.rewards.BestCard
import com.inbakumar.finance.core.rewards.CardCycle
import com.inbakumar.finance.core.rewards.CardProgress
import com.inbakumar.finance.core.rewards.RewardRuleBook
import com.inbakumar.finance.core.rewards.Spend
import com.inbakumar.finance.core.questions.Question
import com.inbakumar.finance.core.questions.QuestionFinder
import com.inbakumar.finance.core.ilakya.DailySummary
import com.inbakumar.finance.core.bills.BillPaymentMatch
import com.inbakumar.finance.core.classify.MoneyInCheck
import com.inbakumar.finance.core.ilakya.EMAIL_FILE
import com.inbakumar.finance.core.ilakya.IlakyaFiles
import com.inbakumar.finance.core.ilakya.MatchCandidate
import com.inbakumar.finance.core.ilakya.SUMMARY_FILE
import com.inbakumar.finance.core.ilakya.SummaryBill
import com.inbakumar.finance.core.ilakya.SummaryBudget
import com.inbakumar.finance.core.ilakya.SummaryCategory
import com.inbakumar.finance.core.ilakya.SummaryReminder
import com.inbakumar.finance.core.ilakya.SummarySubscription
import com.inbakumar.finance.core.insights.Charge
import com.inbakumar.finance.core.insights.Subscription
import com.inbakumar.finance.core.insights.Subscriptions
import com.inbakumar.finance.app.ilakya.SharedFolder
import com.inbakumar.finance.app.settings.AppSettings
import java.time.format.TextStyle
import java.util.Locale
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import com.inbakumar.finance.core.wealth.nextRenewal
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The one place that reads and writes money data. Everything stays on the phone:
 * the app has no internet permission.
 */
/** What one SMS read did. */
data class SmsSyncResult(val added: Int, val duplicates: Int, val notUnderstood: Int)

/** What one share with Ilakya did: bank emails matched to spends, emails added as spends, summary written. */
data class IlakyaShareResult(val emailsMatched: Int, val emailsAdded: Int)

/** Keys in the email-seen table for refunds and bills from the feed, so their ids never clash with payments'. */
private const val REFUND_ID = "refund:"
private const val BILL_ID = "bill:"
private const val EMAIL_KEEP = "EMAIL_KEEP"
private const val BACKUP_CSV_MAX_BYTES = 50L * 1024 * 1024
private const val BACKUP_CSV_MAX_ROWS = 300_000
private const val EMAIL_REMOVE = "EMAIL_REMOVE"

class FinanceRepository(
    private val context: Context,
    val zone: ZoneId = ZoneId.of("Asia/Kolkata"),
) {
    private val openLock = Mutex()
    private val settings = AppSettings(context)

    private val paidSoFar = kotlinx.coroutines.flow.MutableStateFlow<Map<Long, Long>>(emptyMap())

    /** Part payments found for each unpaid bill's current due date (#99): bill id to paise paid. */
    val billPaidSoFar: kotlinx.coroutines.flow.StateFlow<Map<Long, Long>> = paidSoFar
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
            // Second audit Y15: the same kind of limit as the bank statement import, so a huge or
            // wrong file stops with a message instead of filling the phone's memory.
            val bytes = readLimited(uri, BACKUP_CSV_MAX_BYTES, "That file is too big to be a backup file (over 50 MB).")
            val parsed = BackupCsvImporter(zone).import(utf8Reader(java.io.ByteArrayInputStream(bytes)))
            require(parsed.report.records <= BACKUP_CSV_MAX_ROWS) { "That file has more than 300,000 rows, so it isn't read." }
            val pairs = DuplicateDetector().findPairs(parsed.transactions)
            val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
            val plannedBills = BillPlanner(zone).plan(parsed.billNotices, today)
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
                // Keep Don's duplicate calls: they are matched to the new rows by content after insert.
                val carried = carriedDecisions(database.duplicates().allDecided())
                // Don's category changes on imported rows, matched to the new rows by what each spend is.
                val edits = database.edits().all().associateBy { it.spendKey }
                database.duplicates().deleteByOrigin(ORIGIN_IMPORT)
                database.transactions().deleteByOrigin(ORIGIN_IMPORT)
                database.reference().deleteRules(ORIGIN_IMPORT)
                database.reference().deleteBills(ORIGIN_IMPORT)
                val idsBySourceRow = HashMap<Int, Long>(parsed.transactions.size * 2)
                // 1.1.1 (T5): an entry Don removed stays removed when the backup brings it again.
                val removed = removedEntries()
                val toImport = if (removed.isEmpty()) parsed.transactions else parsed.transactions.filterNot { t ->
                    val e = t.toEntity(ORIGIN_IMPORT)
                    com.inbakumar.finance.core.entries.RemovedEntries.covers(removed, spendKey(e), e.amountPaise, e.timeMillis, e.accountLast4)
                }
                toImport.chunked(CHUNK).forEach { batch ->
                    val ids = database.transactions().insertAll(batch.map { it.toEntity(ORIGIN_IMPORT).withEdit(edits) })
                    batch.forEachIndexed { i, t -> idsBySourceRow[t.sourceRow] = ids[i] }
                }
                val entitiesById = HashMap<Long, TransactionEntity>(parsed.transactions.size * 2)
                parsed.transactions.forEach { t ->
                    idsBySourceRow[t.sourceRow]?.let { id -> entitiesById[id] = t.toEntity(ORIGIN_IMPORT).copy(id = id) }
                }
                val newPairs = applyCarriedDecisions(
                    linkDuplicatePairs(pairs, idsBySourceRow, ORIGIN_IMPORT), entitiesById, carried,
                )
                database.duplicates().insertAll(newPairs)
                newPairs.filter { it.decision == DECISION_SAME }.forEach { database.transactions().setExcluded(it.secondId, true) }
                parsed.categoryRules.chunked(CHUNK).forEach { batch ->
                    database.reference().insertRules(batch.map { it.toEntity(ORIGIN_IMPORT) })
                }
                database.reference().insertBills(parsed.billReminders.map { it.toEntity(ORIGIN_IMPORT) })
                // New categories are added; ones already here keep Don's "Counted in reports" choice.
                database.categories().insertNew(parsed.categories.map { it.toEntity() })
                reapplyRenames(database)
                database.categories().fillFromTransactions()
                database.transactions().applyPayeeRules(SPEND_KINDS)
                applyAutoKinds(database)
                syncAutoBills(database, plannedBills, nowMillis)
                // T24 (0.14.0): nothing is deleted. Spends read from SMS that this backup surely holds are
                // marked "same spend" on Review, so they count once and Undo brings them back. Ones that
                // only may be in it (card digits missing) wait on Review.
                val keptDifferent = database.duplicates().secondIdsDecided(ORIGIN_SMS_IMPORT, DECISION_DIFFERENT).toSet()
                database.transactions().allSmsExcludedByImport().forEach { database.transactions().setExcluded(it, false) }
                database.duplicates().deleteByOrigin(ORIGIN_SMS_IMPORT)
                val sure = database.transactions().smsSurelyInImport()
                val sureIds = sure.map { it.smsId }.toSet()
                database.duplicates().insertAll(
                    sure.map { p ->
                        val different = p.smsId in keptDifferent
                        DuplicatePairEntity(
                            firstId = p.importedId, secondId = p.smsId, certain = true,
                            decision = if (different) DECISION_DIFFERENT else DECISION_SAME,
                            decidedAtMillis = nowMillis, origin = ORIGIN_SMS_IMPORT,
                        )
                    },
                )
                sure.filter { it.smsId !in keptDifferent }.forEach { database.transactions().setExcluded(it.smsId, true) }
                database.duplicates().insertAll(
                    database.transactions().smsMaybeInImport().filter { it.smsId !in sureIds }.map { p ->
                        val different = p.smsId in keptDifferent
                        DuplicatePairEntity(
                            firstId = p.importedId, secondId = p.smsId, certain = false,
                            decision = if (different) DECISION_DIFFERENT else DECISION_PENDING,
                            decidedAtMillis = if (different) nowMillis else null, origin = ORIGIN_SMS_IMPORT,
                        )
                    },
                )
                // UI3 (0.17.0): a spend that may be a second copy of one in the backup waits, out of the
                // totals, until Don answers on Review; "Different" brings it back.
                database.duplicates().secondIdsDecided(ORIGIN_SMS_IMPORT, DECISION_PENDING)
                    .forEach { database.transactions().setExcluded(it, true) }
                database.sms().markReplaced()
                database.imports().insert(summary)
            }
            logChange(com.inbakumar.finance.core.health.ChangeLog.YOU, "Imported a backup file (earlier import replaced)", summary.transactions, nowMillis)
            summary
        }

    /**
     * Records Don's call on one pair. "Same spend" hides the later row from totals; "different"
     * keeps both. A bank SMS that may be a copy of a backup row is already out of the totals while it waits. Nothing is deleted, so [undoDuplicate] can put it back.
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
            // UI3 (0.17.0): a possible copy of a backup row waits out of the totals again until answered.
            if (pair.origin == ORIGIN_SMS_IMPORT || pair.origin == ORIGIN_IMPORT_CHECK) {
                database.transactions().setExcluded(pair.secondId, true)
            } else if (database.duplicates().otherSameCalls(pair.secondId, pairId) == 0) {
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
        val from = monthBounds(currentMonth(zone).minusMonths(6), zone).first
        // B5 (1.1.1): a one-off holiday or phone isn't a monthly need, so Exceptional spends don't set budgets.
        val spends = database.transactions().usualSpendsBetween(SPEND_KINDS, from, thisMonthStart).map { it.toModel() }
        val suggestions = BudgetPlanner(zone, startDay = Period.startDay).suggest(spends, now.atZone(zone).toLocalDate())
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
            val month = FinMonth.of(now.atZone(zone).toLocalDate(), Period.startDay).toString()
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
     * Brings auto bills in line with a new import. Bills Don edited are left alone, and so is a
     * due date he already marked paid in the app; auto bills that no longer show up are removed.
     */
    private suspend fun syncAutoBills(database: FinanceDatabase, planned: List<RecurringBill>, nowMillis: Long) {
        // Bills from the backup file only; card bills read from statement SMS keep their own key.
        val existing = database.bills().allNow().filter { it.autoKey != null && it.source == BILL_AUTO }.associateBy { it.autoKey!! }
        for (p in planned) {
            val old = existing[p.key]
            val nextDue = p.nextDue.toEpochDay()
            if (old == null) {
                database.bills().insert(
                    BillEntity(
                        autoKey = p.key, name = p.name, billType = p.billType, accountLast4 = p.accountLast4,
                        amountPaise = p.lastAmountPaise, intervalMonths = p.intervalMonths, dueDay = p.dueDay,
                        nextDueEpochDay = nextDue, lastPaidDueEpochDay = null, lastPaidAtMillis = null,
                        source = BILL_AUTO, edited = false, active = true, updatedAtMillis = nowMillis,
                    ),
                )
            } else if (!old.edited) {
                val keepMark = old.lastPaidDueEpochDay != null && old.lastPaidDueEpochDay >= nextDue
                database.bills().update(
                    old.copy(
                        name = p.name, billType = p.billType, accountLast4 = p.accountLast4, amountPaise = p.lastAmountPaise,
                        intervalMonths = p.intervalMonths, dueDay = p.dueDay,
                        nextDueEpochDay = if (keepMark) old.nextDueEpochDay else nextDue,
                        updatedAtMillis = nowMillis,
                    ),
                )
            }
        }
        val plannedKeys = planned.map { it.key }.toSet()
        existing.values.filter { !it.edited && it.autoKey !in plannedKeys }.forEach { database.bills().delete(it.id) }
    }

    /** Marks the current due date paid and moves the bill to its next due date. Undo puts it back. */
    suspend fun markBillPaid(id: Long, nowMillis: Long = System.currentTimeMillis()) {
        val database = database()
        database.withTransaction {
            val bill = database.bills().get(id) ?: return@withTransaction
            // P12 (1.1): the same bill from an SMS and an email is marked paid together.
            for (b in listOf(bill) + billCopies(database.bills().allNow(), bill)) {
                val due = LocalDate.ofEpochDay(b.nextDueEpochDay)
                database.bills().update(
                    b.copy(
                        lastPaidDueEpochDay = b.nextDueEpochDay,
                        lastPaidAtMillis = nowMillis,
                        nextDueEpochDay = BillPlanner.advance(due, b.intervalMonths, b.dueDay).toEpochDay(),
                        updatedAtMillis = nowMillis,
                    ),
                )
            }
        }
    }

    suspend fun undoBillPaid(id: Long, nowMillis: Long = System.currentTimeMillis()) {
        val database = database()
        database.withTransaction {
            val bill = database.bills().get(id) ?: return@withTransaction
            val paidDue = bill.lastPaidDueEpochDay ?: return@withTransaction
            // P12: copies marked paid with it, for the same due date, come back too.
            val copies = database.bills().allNow().filter {
                it.id != bill.id && it.active && it.lastPaidDueEpochDay == paidDue && it.nextDueEpochDay == bill.nextDueEpochDay &&
                    com.inbakumar.finance.core.bills.BillGroups.bankKey(it.name) == com.inbakumar.finance.core.bills.BillGroups.bankKey(bill.name)
            }.filter { c -> billCopies(listOf(c.copy(nextDueEpochDay = paidDue)), bill.copy(nextDueEpochDay = paidDue)).isNotEmpty() }
            for (b in listOf(bill) + copies) {
                database.bills().update(
                    b.copy(nextDueEpochDay = paidDue, lastPaidDueEpochDay = null, lastPaidAtMillis = null, updatedAtMillis = nowMillis),
                )
            }
        }
    }

    /**
     * Adds Don's own bill ([id] null) or changes one. A new bill is first due on [dueDay] this month,
     * or next month if that day has passed. A changed bill keeps its current due month.
     */
    suspend fun saveBill(
        id: Long?,
        name: String,
        amountPaise: Long?,
        dueDay: Int,
        intervalMonths: Int,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        require(name.isNotBlank()) { "Give the bill a name." }
        require(dueDay in 1..31) { "The due day must be between 1 and 31." }
        require(intervalMonths in 1..12) { "A bill repeats every 1 to 12 months." }
        require(amountPaise == null || amountPaise > 0) { "The amount must be more than zero." }
        val database = database()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        database.withTransaction {
            val old = id?.let { database.bills().get(it) }
            if (old == null) {
                var first = YearMonth.from(today).let { it.atDay(minOf(dueDay, it.lengthOfMonth())) }
                if (first.isBefore(today)) first = BillPlanner.advance(first, 1, dueDay)
                database.bills().insert(
                    BillEntity(
                        autoKey = null, name = name.trim(), billType = "OWN", accountLast4 = null, amountPaise = amountPaise,
                        intervalMonths = intervalMonths, dueDay = dueDay, nextDueEpochDay = first.toEpochDay(),
                        lastPaidDueEpochDay = null, lastPaidAtMillis = null, source = BILL_MANUAL, edited = true,
                        active = true, updatedAtMillis = nowMillis,
                    ),
                )
            } else {
                val month = YearMonth.from(LocalDate.ofEpochDay(old.nextDueEpochDay))
                database.bills().update(
                    old.copy(
                        name = name.trim(), amountPaise = amountPaise, dueDay = dueDay, intervalMonths = intervalMonths,
                        nextDueEpochDay = month.atDay(minOf(dueDay, month.lengthOfMonth())).toEpochDay(),
                        edited = true, updatedAtMillis = nowMillis,
                    ),
                )
            }
        }
    }

    /** Stops reminders. Don's own bills are deleted; found bills are kept switched off so an import doesn't bring them back. */
    suspend fun stopBill(id: Long, nowMillis: Long = System.currentTimeMillis()) {
        val database = database()
        database.withTransaction {
            val b = database.bills().get(id) ?: return@withTransaction
            if (b.source == BILL_MANUAL) database.bills().delete(id)
            else database.bills().update(b.copy(active = false, edited = true, updatedAtMillis = nowMillis))
        }
    }

    suspend fun resumeBill(id: Long, nowMillis: Long = System.currentTimeMillis()) {
        val database = database()
        val b = database.bills().get(id) ?: return
        database.bills().update(b.copy(active = true, updatedAtMillis = nowMillis))
    }

    /**
     * Bills that reached a reminder step (5 days, 2 days, due day) and haven't had it yet.
     * Each step is recorded as sent before it is returned, so it fires once per due date.
     */
    suspend fun newBillReminders(nowMillis: Long = System.currentTimeMillis()): List<BillDue> =
        withContext(Dispatchers.IO) {
            val database = database()
            val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
            database.bills().allNow().oneEach().filter { it.active }.mapNotNull { b ->
                val step = billReminderStep(today, LocalDate.ofEpochDay(b.nextDueEpochDay)) ?: return@mapNotNull null
                val inserted = database.bills().recordAlert(BillAlertEntity(b.id, b.nextDueEpochDay, step, nowMillis))
                if (inserted == -1L) null else BillDue(b.id, b.name, b.nextDueEpochDay, b.amountPaise, step)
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
            MonthReporter(zone, startDay = Period.startDay).report(spends, month, today, budgets)
        }

    /** The month of the oldest counted spend, or null with none. */
    suspend fun oldestSpendMonth(): YearMonth? = withContext(Dispatchers.IO) {
        database().transactions().oldestSpendMillis(SPEND_KINDS)?.let { FinMonth.of(it, zone, Period.startDay) }
    }

    /**
     * Changes one transaction's category. On a imported row the change is also kept by what the
     * spend is, so the next backup import doesn't undo it.
     */
    /**
     * E4 (1.1.1): "Always use [category] for [merchant]": every spend there, past and future, goes in it.
     * Returns how many earlier spends moved. Removing the rule leaves them where they are.
     */
    suspend fun alwaysCategoryForShop(merchant: String, category: String): Int = withContext(Dispatchers.IO) {
        val key = merchant.trim().lowercase()
        val name = category.trim()
        require(key.isNotEmpty() && name.isNotEmpty()) { "Pick a shop and a category." }
        val db = database()
        db.withTransaction {
            db.reference().deleteShopCategoryRule(key)
            db.reference().insertRules(listOf(CategoryRuleEntity(merchantKey = key, category = name, accountName = null, origin = "shop")))
            db.categories().insertNew(listOf(CategoryEntity(name, null)))
            db.transactions().setShopCategory(key, name, SPEND_KINDS)
        }
    }

    suspend fun removeShopCategoryRule(key: String) = withContext(Dispatchers.IO) { database().reference().deleteShopCategoryRule(key) }

    suspend fun setTransactionCategory(id: Long, category: String, nowMillis: Long = System.currentTimeMillis()) {
        val name = category.trim()
        require(name.isNotEmpty()) { "Pick a category." }
        val database = database()
        database.withTransaction {
            val row = database.transactions().get(id) ?: return@withTransaction
            database.transactions().setCategory(id, name)
            if (row.origin == ORIGIN_IMPORT) {
                val key = spendKey(row)
                val old = database.edits().find(key)
                database.edits().upsert(
                    (old ?: TransactionEditEntity(key, null, nowMillis)).copy(category = name, updatedAtMillis = nowMillis),
                )
            }
            database.categories().insertNew(listOf(CategoryEntity(name, null)))
        }
    }

    /**
     * Changes any field Don corrects on one transaction: amount, shop, date and time, and type.
     * The row is updated at once, and the change is saved by what the spend was before any
     * change, with the original in words, so a backup import puts the edit back and nothing is lost.
     */
    suspend fun editTransaction(
        id: Long,
        amountPaise: Long,
        merchant: String,
        timeMillis: Long,
        kind: String,
        category: String,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        require(amountPaise in 1..com.inbakumar.finance.core.input.AmountExpression.MAX_PAISE) { "Enter an amount above zero." }
        val database = database()
        database.withTransaction {
            val row = database.transactions().get(id) ?: return@withTransaction
            val currentKey = spendKey(row)
            val old = database.edits().find(currentKey)
            // R1: Don gave a foreign spend its rupee value: it is a rupee spend from now on, and counts.
            val wasForeign = row.currency != "INR"
            val updated = row.copy(
                amountPaise = amountPaise,
                merchant = merchant.trim().ifEmpty { null },
                timeMillis = timeMillis,
                kind = if (wasForeign && kind == TxnKind.OTHER.name) TxnKind.EXPENSE.name else kind,
                category = category.trim().ifEmpty { row.category },
                currency = "INR",
            )
            database.transactions().update(updated)
            if (kind != row.kind) lockAutoKind(row)
            // #120: a credit Don sets to Transfer is his own money; later credits from the same sender follow.
            if (row.kind in MONEY_IN_KINDS && kind == TxnKind.TRANSFER.name) {
                senderKey(row)?.let { settings.ownMoneySenders = settings.ownMoneySenders + it }
            } else if (row.kind == TxnKind.TRANSFER.name && kind in MONEY_IN_KINDS) {
                senderKey(row)?.let { settings.ownMoneySenders = settings.ownMoneySenders - it }
            }
            database.edits().upsert(
                TransactionEditEntity(
                    spendKey = old?.spendKey ?: currentKey,
                    category = updated.category,
                    updatedAtMillis = nowMillis,
                    amountPaise = amountPaise,
                    merchant = updated.merchant,
                    timeMillis = timeMillis,
                    kind = updated.kind,
                    editedKey = spendKey(updated),
                    original = old?.original ?: describeOriginal(row),
                ),
            )
            updated.category?.let { database.categories().insertNew(listOf(CategoryEntity(it, null))) }
        }
    }

    /** Spends in [fromMillis, toMillis) by Regular, Exceptional and Unclassified, for the combination chart. */
    suspend fun classTotals(fromMillis: Long, toMillis: Long): List<ClassTotal> =
        withContext(Dispatchers.IO) { database().transactions().classTotalsNow(SPEND_KINDS, fromMillis, toMillis) }

    suspend fun transaction(id: Long): TransactionEntity? = withContext(Dispatchers.IO) { database().transactions().get(id) }

    /** Last month, this month, this year and last year (#84), from counted spends and money in. */
    suspend fun periodSummaries(today: java.time.LocalDate = java.time.LocalDate.now(zone)):
        List<com.inbakumar.finance.core.insights.PeriodSummary.Summary> = withContext(Dispatchers.IO) {
        val from = FinMonth.start(java.time.YearMonth.of(today.year - 2, 1), Period.startDay).atStartOfDay(zone).toInstant().toEpochMilli()
        val rows = database().transactions().summaryRows(SPEND_KINDS, MONEY_IN_KINDS, from)
        val spendKinds = SPEND_KINDS.toSet()
        com.inbakumar.finance.core.insights.PeriodSummary.build(
            rows.map {
                com.inbakumar.finance.core.insights.PeriodSummary.Entry(
                    it.timeMillis, it.amountPaise, spend = it.kind in spendKinds, moneyIn = it.kind in MONEY_IN_KINDS,
                    category = it.category, regularity = it.regularity, merchant = it.merchant,
                )
            },
            today, zone, Period.startDay,
        )
    }

    /** What a row was before Don's first change to it, or null when he hasn't changed it. */
    suspend fun originalOf(row: TransactionEntity): String? = database().edits().find(spendKey(row))?.original

    /**
     * Saves a spend Don typed in with the + button. [paidWith] is "Cash", "Card", "UPI" or a
     * bank name; it shows as the account. The amount must be more than zero.
     */
    suspend fun addSpend(
        amountPaise: Long,
        merchant: String,
        category: String,
        paidWith: String,
        timeMillis: Long,
    ): Long {
        require(amountPaise > 0) { "The amount must be more than zero." }
        require(category.isNotBlank()) { "Pick a category." }
        val database = database()
        return database.withTransaction {
            database.categories().insertNew(listOf(CategoryEntity(category.trim(), null)))
            database.transactions().insert(
                TransactionEntity(
                    sourceRow = 0, timeMillis = timeMillis, amountPaise = amountPaise, currency = "INR",
                    kind = "EXPENSE", rawType = "EXPENSE", bank = paidWith.trim().ifEmpty { "Cash" }, accountLast4 = null,
                    merchant = merchant.trim().ifEmpty { null }, note = null, category = category.trim(), referenceNo = null,
                    fromSms = false, origin = ORIGIN_MANUAL,
                ),
            )
        }
    }

    /**
     * Saves an entry from the Add transaction screen. [kind] is one of [ENTRY_TYPES]'s kinds and
     * [rawType] its label, kept as the backup file has it. [bank] is "Cash" or an account's bank,
     * with [last4] its last 4 digits. Only Expense needs a category; others default to their label.
     */
    suspend fun addTransaction(
        kind: String,
        rawType: String,
        amountPaise: Long,
        merchant: String,
        category: String,
        bank: String,
        last4: String?,
        note: String,
        timeMillis: Long,
    ): Long {
        require(amountPaise > 0) { "The amount must be more than zero." }
        require(kind != "EXPENSE" || category.isNotBlank()) { "Pick a category." }
        val cat = category.trim().ifEmpty { rawType }
        val database = database()
        return database.withTransaction {
            database.categories().insertNew(listOf(CategoryEntity(cat, null)))
            database.transactions().insert(
                TransactionEntity(
                    sourceRow = 0, timeMillis = timeMillis, amountPaise = amountPaise, currency = "INR",
                    kind = kind, rawType = rawType.uppercase(), bank = bank.trim().ifEmpty { "Cash" },
                    accountLast4 = last4?.filter(Char::isDigit)?.takeLast(4)?.ifEmpty { null },
                    merchant = merchant.trim().ifEmpty { null }, note = note.trim().take(500).ifEmpty { null },
                    category = cat, referenceNo = null, fromSms = false, origin = ORIGIN_MANUAL,
                ),
            )
        }
    }

    /** When the newest imported spend happened, or null when no backup file was imported. */
    suspend fun lastBackupImportMillis(): Long? = database().transactions().latestImportedMillis()

    /** The spending month today falls in (Settings > Month start day). */
    fun thisMonth(): YearMonth = currentMonth(zone)

    /**
     * Don's Regular or Exceptional choice for one spend ([regularity] null clears it). It is kept by
     * what the spend is, so a backup import keeps it. With [wholeShop] it becomes the rule for every
     * spend at that shop, past and future, unless he chose otherwise on one.
     */
    suspend fun setRegularity(id: Long, regularity: String?, wholeShop: Boolean, nowMillis: Long = System.currentTimeMillis()) {
        val database = database()
        database.withTransaction {
            val row = database.transactions().get(id) ?: return@withTransaction
            val shop = row.merchant?.trim()?.lowercase()?.ifEmpty { null }
            if (wholeShop && shop != null && regularity != null) {
                database.rules().upsertClassRule(ClassRuleEntity(shop, regularity, nowMillis))
                database.transactions().setRegularityOwn(id, null)
                saveRegularityEdit(database, row, null, nowMillis)
            } else {
                database.transactions().setRegularityOwn(id, regularity)
                saveRegularityEdit(database, row, regularity, nowMillis)
            }
        }
    }

    private suspend fun saveRegularityEdit(database: FinanceDatabase, row: TransactionEntity, regularity: String?, nowMillis: Long) {
        if (row.origin != ORIGIN_IMPORT) return
        val key = spendKey(row)
        val old = database.edits().find(key)
        database.edits().upsert((old ?: TransactionEditEntity(key, null, nowMillis)).copy(regularity = regularity, updatedAtMillis = nowMillis))
    }

    /** Regular or Exceptional for every spend in [category]; null clears the rule. */
    suspend fun setCategoryRegularity(category: String, regularity: String?) = database().rules().setCategoryRegularity(category, regularity)

    suspend fun removeShopRule(merchantKey: String) = database().rules().deleteClassRule(merchantKey)

    /**
     * Marks the payee of [id] as Don's own or his family's account: every spend paid there, past and
     * future, becomes a transfer. Returns how many entries changed.
     */
    suspend fun markOwnPayee(id: Long, nowMillis: Long = System.currentTimeMillis()): Int {
        val database = database()
        return database.withTransaction {
            val row = database.transactions().get(id) ?: return@withTransaction 0
            val shop = row.merchant?.trim()?.ifEmpty { null }
            require(shop != null) { "This entry has no payee name to remember." }
            database.rules().upsertPayeeRule(PayeeRuleEntity(shop.lowercase(), shop, nowMillis))
            val changed = database.transactions().applyPayeeRules(SPEND_KINDS)
            applyAutoKinds(database)
            changed
        }
    }

    /** Stops treating a payee as Don's own. Entries already changed stay transfers; he can edit any back. */
    suspend fun removeOwnPayee(payeeKey: String) = database().rules().deletePayeeRule(payeeKey)

    /**
     * Each of the last [months] months as Aagaaru counts it and as the backup file alone would,
     * with the entries that make the difference. Only meaningful after a backup import.
     */
    suspend fun otherAppComparison(months: Int = 6): List<MonthComparison> = withContext(Dispatchers.IO) {
        val database = database()
        val last = thisMonth()
        val from = monthBounds(last.minusMonths((months - 1).toLong()), zone).first
        val to = monthBounds(last, zone).second
        val uncounted = database.categories().allNow().filter { !it.counted }.map { it.name }.toSet()
        val rows = database.transactions().allSpendsBetween(SPEND_KINDS, from, to)
        val byMonth = rows.groupBy { FinMonth.of(it.timeMillis, zone, Period.startDay) }
        (0 until months).map { i ->
            val month = last.minusMonths((months - 1 - i).toLong())
            val list = byMonth[month].orEmpty()
            val counted = { t: TransactionEntity -> !t.excluded && categoryOrUncategorised(t.category) !in uncounted }
            val imported = list.filter { it.origin == ORIGIN_IMPORT }
            MonthComparison(
                month = month,
                aagaaruPaise = list.filter(counted).sumOf { it.amountPaise },
                otherAppPaise = imported.sumOf { it.amountPaise },
                onlyInAagaaru = list.filter { it.origin != ORIGIN_IMPORT && counted(it) },
                markedSame = imported.filter { it.excluded },
                notCounted = imported.filter { !it.excluded && categoryOrUncategorised(it.category) in uncounted },
            )
        }
    }

    /**
     * Compare-only check against another app's backup file (F25): each of the last [months] months as
     * Aagaaru holds it from its own reads (SMS, email, typed) and as the file holds it, with the entries
     * only one side has. The file is read in memory; nothing is imported, changed or deleted.
     */
    suspend fun compareWithBackupFile(uri: Uri, months: Int = 3): List<MonthComparison> = withContext(Dispatchers.IO) {
        val bytes = readLimited(uri, BACKUP_CSV_MAX_BYTES, "That file is too big to be a backup file (over 50 MB).")
        val parsed = BackupCsvImporter(zone).import(utf8Reader(java.io.ByteArrayInputStream(bytes)))
        require(parsed.report.records <= BACKUP_CSV_MAX_ROWS) { "That file has more than 300,000 rows, so it isn't read." }
        val database = database()
        val last = thisMonth()
        val from = monthBounds(last.minusMonths((months - 1).toLong()), zone).first
        val to = monthBounds(last, zone).second
        val spendKinds = SPEND_KINDS.toSet()
        val uncounted = database.categories().allNow().filter { !it.counted }.map { it.name }.toSet()
        val mine = database.transactions().allSpendsBetween(SPEND_KINDS, from, to)
            .filter { it.origin != ORIGIN_IMPORT && !it.excluded && categoryOrUncategorised(it.category) !in uncounted }
        val other = parsed.transactions
            .filter { it.kind.name in spendKinds && it.time.toEpochMilli() in from until to }
            .map { it.toEntity(ORIGIN_COMPARE) }
        (0 until months).map { i ->
            val month = last.minusMonths((months - 1 - i).toLong())
            val m = mine.filter { FinMonth.of(it.timeMillis, zone, Period.startDay) == month }
            val o = other.filter { FinMonth.of(it.timeMillis, zone, Period.startDay) == month }
            val r = com.inbakumar.finance.core.report.CrossCheck.compare(
                m.map { com.inbakumar.finance.core.report.CrossCheck.Item(it.timeMillis, it.amountPaise) },
                o.map { com.inbakumar.finance.core.report.CrossCheck.Item(it.timeMillis, it.amountPaise) },
            )
            MonthComparison(
                month = month,
                aagaaruPaise = m.sumOf { it.amountPaise },
                otherAppPaise = o.sumOf { it.amountPaise },
                onlyInAagaaru = r.onlyMine.map { m[it] },
                markedSame = emptyList(),
                notCounted = emptyList(),
                onlyInOther = r.onlyOther.map { o[it] },
                paired = r.paired,
            )
        }
    }

    /** Notes with #tags, newest first, for tag suggestions on the Add transaction screen. */
    suspend fun notesWithTags(): List<String> = database().transactions().notesWithTags(500)

    /** Sets Don's fixed monthly budget from [fromMonth] on. Months before it keep their budget. */
    suspend fun setMonthlyBudget(amountPaise: Long, fromMonth: java.time.YearMonth) {
        require(amountPaise in 0..com.inbakumar.finance.core.input.AmountExpression.MAX_PAISE) { "Enter a budget up to ₹99,99,999." }
        database().budgets().upsertMonthly(MonthlyBudgetEntity(fromMonth.toString(), amountPaise, System.currentTimeMillis()))
    }

    /** Deletes a spend Don added himself. Imported rows can't be deleted here. */
    suspend fun deleteSpend(id: Long): Boolean = database().transactions().deleteManual(id) > 0

    suspend fun addCategory(name: String, iconKey: String? = null, colorIndex: Int? = null) {
        val clean = checkCategoryName(name)
        val categories = database().categories()
        categories.insertNew(listOf(CategoryEntity(clean, iconKey, colorIndex = colorIndex)))
        if (iconKey != null || colorIndex != null) categories.setLook(clean, iconKey, colorIndex)
    }

    private fun checkCategoryName(name: String): String {
        val clean = name.trim()
        require(clean.isNotEmpty()) { "Give the category a name." }
        require(clean.length <= 40) { "Keep the name under 40 letters." }
        require(clean.equals("Uncategorised", ignoreCase = true).not()) { "That name is kept for spends with no category." }
        return clean
    }

    /** Don's icon and colour for a category (#79). Null puts back the one picked from the name. */
    suspend fun setCategoryLook(name: String, iconKey: String?, colorIndex: Int?) =
        database().categories().setLook(name, iconKey, colorIndex)

    /**
     * Renames a category (#80): its spends, Don's edits, shop rules and budget move to the new name.
     * Renaming to a name that exists merges the two. The rename is kept, so a later backup import,
     * which brings the old name back on imported spends, is renamed again. Returns true on a merge.
     */
    suspend fun renameCategory(from: String, to: String, nowMillis: Long = System.currentTimeMillis()): Boolean =
        withContext(Dispatchers.IO) {
            val old = from.trim()
            val new = checkCategoryName(to)
            if (old == new) return@withContext false
            val database = database()
            var merged = false
            database.withTransaction {
                val c = database.categories()
                val source = c.byName(old) ?: error("That category is no longer here.")
                merged = c.byName(new) != null
                if (!merged) c.insertNew(listOf(source.copy(name = new)))
                moveCategory(c, old, new)
                c.followRename(old, new)
                c.putRename(CategoryRenameEntity(old, new, nowMillis))
                c.clearRenamesFrom(new)
            }
            merged
        }

    private suspend fun moveCategory(c: CategoryDao, old: String, new: String) {
        c.renameInTransactions(old, new)
        c.renameInEdits(old, new)
        c.renameInRules(old, new)
        c.dropBudgetIfTaken(old, new)
        c.renameInBudgets(old, new)
        c.dropAlerts(old)
        c.delete(old)
    }

    /** Puts Don's renames back after a backup import brought the old names in again. */
    private suspend fun reapplyRenames(database: FinanceDatabase) {
        val c = database.categories()
        c.renames().forEach { r -> moveCategory(c, r.fromName, r.toName) }
    }

    /** Deletes a category nothing uses (#80); refuses one with spends, a budget or shop rules. */
    suspend fun deleteCategory(name: String) = withContext(Dispatchers.IO) {
        val c = database().categories()
        val uses = c.uses(name)
        require(uses == 0) { "$name is still in use. Rename it into another category instead." }
        c.delete(name)
    }

    suspend fun setCategoryCounted(name: String, counted: Boolean) = database().categories().setCounted(name, counted)

    /** Counted spend totals for the [count] months ending with [last], oldest first. */
    suspend fun monthlyTotals(last: YearMonth, count: Int = 6): List<MonthTotal> = withContext(Dispatchers.IO) {
        val from = monthBounds(last.minusMonths((count - 1).toLong()), zone).first
        val to = monthBounds(last, zone).second
        val rows = database().transactions().spendRows(SPEND_KINDS, from, to)
        Insights.monthlyTotals(rows.map { SpendPoint(it.timeMillis, it.amountPaise, it.category) }, last, count, zone, Period.startDay)
    }

    /** One category's totals for the [count] months ending with [last], oldest first. */
    suspend fun categoryTotals(category: String, last: YearMonth, count: Int = 6): List<MonthTotal> = withContext(Dispatchers.IO) {
        val from = monthBounds(last.minusMonths((count - 1).toLong()), zone).first
        val to = monthBounds(last, zone).second
        val rows = database().transactions().categorySpendRows(SPEND_KINDS, category, from, to)
        Insights.monthlyTotals(rows.map { SpendPoint(it.timeMillis, it.amountPaise, it.category) }, last, count, zone, Period.startDay)
    }

    /**
     * Where an SMS read starts: an hour before the last SMS already read, or on the first read
     * a day before the newest imported spend (the overlap is matched away), or 60 days back
     * when there is no backup import.
     */
    suspend fun smsReadFrom(nowMillis: Long = System.currentTimeMillis()): Long {
        val database = database()
        val usual = database.sms().lastReceivedMillis()?.let { it - 3_600_000L }
            ?: database.transactions().latestImportedMillis()?.let { it - 86_400_000L }
            ?: (nowMillis - 60L * 86_400_000L)
        // Newer SMS rules: go back far enough to read the "Not understood" SMS again, and the bank SMS
        // skipped in the last 60 days (0.13.1, U1: reminder words had dropped real spends).
        if (settings.smsRulesVersion < SmsParser.VERSION) {
            val skippedFrom = nowMillis - SmsParser.REREAD_SKIPPED_DAYS * 86_400_000L
            val notUnderstood = database.sms().earliestNotUnderstood()?.let { it - 1 } ?: usual
            return minOf(usual, skippedFrom, notUnderstood)
        }
        return usual
    }

    /**
     * Reads bank SMS into transactions. Each SMS is read once: spends already held (from the other app,
     * an earlier SMS or the same bank reference) are skipped, and money SMS that can't be read
     * are kept for Don to look at. Everything happens on the phone.
     */
    suspend fun syncSms(messages: List<SmsMessage>, nowMillis: Long = System.currentTimeMillis()): SmsSyncResult =
        withContext(Dispatchers.IO) {
            settings.lastSmsReadMillis = nowMillis
            if (messages.isEmpty()) return@withContext SmsSyncResult(0, 0, 0)
            val database = database()
            smsLock.withLock {
                val rereading = settings.smsRulesVersion < SmsParser.VERSION
                if (rereading) messages.map { it.id }.chunked(500).forEach { database.sms().forgetNotUnderstood(it) }
                // Bank SMS skipped in the last 60 days get one more read with the newer rules (U1). Their old
                // row stays unless the new read finds money; spends already held are still caught as duplicates.
                val skippedFrom = nowMillis - SmsParser.REREAD_SKIPPED_DAYS * 86_400_000L
                val skipped = if (rereading) {
                    messages.filter { it.timeMillis >= skippedFrom }.map { it.id }.chunked(500)
                        .flatMap { database.sms().skipped(it) }.toSet()
                } else emptySet()
                val seen = messages.map { it.id }.chunked(500).flatMap { database.sms().seen(it) }.toSet() - skipped
                // 1.1.1: entries saved wrongly before the money fixes are put right from their own SMS, once.
                runCatching { fixSavedEntries(database, messages, nowMillis) }
                val fresh = messages.filter { it.id !in seen }.sortedBy { it.timeMillis }
                if (fresh.isEmpty()) {
                    if (rereading) settings.smsRulesVersion = SmsParser.VERSION
                    return@withLock SmsSyncResult(0, 0, 0)
                }
                val history = database.transactions().merchantCategories(SPEND_KINDS)
                    .groupBy { it.merchant }.mapValues { (_, v) -> v.maxBy { it.uses }.category }
                // E4 (1.1.1): a shop Don set a category for always gets it, whatever it was used for before.
                val guesser = CategoryGuesser(history + database.reference().shopCategoryRulesNow().associate { it.merchantKey to it.category })
                val ownLast4 = database.transactions().ownLast4().map { it.takeLast(4) }.toSet()
                val payeeKeys = database.rules().payeeRulesNow().map { it.payeeKey }.toSet()
                val taught = taughtRules()
                val removed = removedEntries()
                val utilityBills = ArrayList<SmsResult.Statement>()
                var added = 0
                var duplicates = 0
                var notUnderstood = 0
                val balanceReadings = ArrayList<com.inbakumar.finance.core.health.BalanceHistory.Entry>()
                val learnedNames = LinkedHashMap<String, String>()
                // 1.1.1 (R3, R5): the SMS behind entries added in this read, and debit cards seen with a balance.
                val bodies = messages.associate { it.id to it.body }
                val addedNow = HashMap<Long, Long>()
                val accounts = runCatching { myAccounts() }.getOrNull()
                val debitCardsSeen = LinkedHashSet<String>()
                database.withTransaction {
                    val rows = ArrayList<SmsSeenEntity>()
                    val leftovers = ArrayList<SmsLeftoverEntity>()
                    val statements = ArrayList<SmsResult.Statement>()
                    val reread = ArrayList<Long>()
                    for (sms in fresh) {
                        // R7: a sender not on the bank list whose SMS reads like a bank's money message is kept
                        // in Not understood under its own header, where Teach me can show how to read it.
                        val r = SmsParser.parse(sms).let { first ->
                            if (first != SmsResult.NotBank) first
                            else SmsParser.unknownBankSender(sms)?.let { SmsResult.NotUnderstood(it, "sender not on the bank list") } ?: first
                        }
                        if (sms.id in skipped) {
                            // Still not money: keep the row it already has.
                            if (r is SmsResult.Ignored || r is SmsResult.Statement || r == SmsResult.NotBank) continue
                            reread += sms.id
                        }
                        when (r) {
                            is SmsResult.Money -> {
                                // R1: a spend in another currency waits, out of totals, for its rupee value.
                                val foreignCode = r.foreignCurrency
                                if (foreignCode != null) {
                                    val id = database.transactions().insert(
                                        TransactionEntity(
                                            sourceRow = 0, timeMillis = sms.timeMillis, amountPaise = r.amountPaise, currency = foreignCode,
                                            kind = TxnKind.OTHER.name, rawType = "SMS", bank = r.bank, accountLast4 = r.last4,
                                            merchant = r.merchant, note = null, category = null,
                                            referenceNo = r.referenceNo, fromSms = true, origin = ORIGIN_SMS,
                                        ),
                                    )
                                    added++
                                    rows += SmsSeenEntity(sms.id, sms.timeMillis, r.bank, SMS_ADDED, id, null)
                                    continue
                                }
                                // R5: a debit card's balance is its account's, once Don has said which account.
                                val cardDigits = r.last4
                                val balanceDigits = if (r.debitCard && cardDigits != null) {
                                    if (r.balancePaise != null) debitCardsSeen += cardDigits
                                    accounts?.accountForCard(cardDigits) ?: cardDigits
                                } else cardDigits
                                keepBalance(database, r.copy(last4 = balanceDigits), sms.timeMillis)
                                val digits = balanceDigits
                                if (digits != null && (r.balancePaise != null || r.availableLimitPaise != null)) {
                                    balanceReadings += com.inbakumar.finance.core.health.BalanceHistory.Entry(
                                        digits, sms.timeMillis, r.balancePaise, r.availableLimitPaise,
                                    )
                                }
                                // Money in to one of Don's accounts just as the same amount left another
                                // is a transfer between them: the spend becomes a transfer, this SMS its other half.
                                val inLast4 = r.last4
                                val pairedSpend = if (r.kind in MONEY_IN_SMS && inLast4 != null) {
                                    database.transactions().spendFromOtherAccount(r.amountPaise, SPEND_KINDS, sms.timeMillis, inLast4)
                                } else null
                                if (pairedSpend != null) {
                                    database.transactions().markTransfer(pairedSpend)
                                    duplicates++
                                    rows += SmsSeenEntity(sms.id, sms.timeMillis, r.bank, SMS_DUPLICATE, pairedSpend, null)
                                    continue
                                }
                                val kind = if (r.kind.isSpend && r.payeeLast4 != null &&
                                    (r.payeeLast4 in ownLast4 || "acct:" + r.payeeLast4 in payeeKeys)
                                ) TxnKind.TRANSFER else r.kind
                                val kinds = sameDirection(kind)
                                // T4: Don said messages worded like this are not transactions; T5: he removed this money.
                                if (com.inbakumar.finance.core.sms.TaughtSms.skips(r.bank, sms.body, taught)) {
                                    rows += SmsSeenEntity(sms.id, sms.timeMillis, r.bank, SMS_IGNORED, null, SKIPPED_BY_YOU)
                                    continue
                                }
                                if (com.inbakumar.finance.core.entries.RemovedEntries.covers(removed, null, r.amountPaise, sms.timeMillis, r.last4)) {
                                    duplicates++
                                    rows += SmsSeenEntity(sms.id, sms.timeMillis, r.bank, SMS_DUPLICATE, null, null)
                                    continue
                                }
                                val ref = r.referenceNo
                                // R3: an entry from an import, the email file or typed by Don is the same money; another
                                // bank SMS is a second payment unless it is the same text sent twice ("Charged twice?" asks).
                                val duplicate = (ref != null && database.transactions().withReference(ref) > 0) ||
                                    database.transactions().sameMoneyRows(r.amountPaise, kinds, sms.timeMillis, r.last4, r.referenceNo)
                                        .takeIf { it.isNotEmpty() }
                                        ?.let { matches -> MoneyFixes.sameMoney(matches.map { m -> m.origin to smsTextOf(database, m, addedNow, bodies) }, sms.body) } == true
                                if (duplicate) {
                                    duplicates++
                                    rows += SmsSeenEntity(sms.id, sms.timeMillis, r.bank, SMS_DUPLICATE, null, null)
                                    // #109: Don typed this spend himself; the name he gave goes on later SMS from that shop.
                                    val bankName = r.merchant
                                    if (bankName != null) database.transactions().typedNameFor(r.amountPaise, kinds, sms.timeMillis)
                                        ?.takeIf { !it.equals(bankName, ignoreCase = true) }
                                        ?.let { typed -> learnedNames[bankName.trim().lowercase()] = typed }
                                } else {
                                    val id = database.transactions().insert(
                                        TransactionEntity(
                                            sourceRow = 0, timeMillis = sms.timeMillis, amountPaise = r.amountPaise, currency = "INR",
                                            kind = kind.name, rawType = "SMS", bank = r.bank, accountLast4 = r.last4,
                                            merchant = r.merchant, note = null,
                                            category = if (kind.isSpend) guesser.guess(r.merchant) else null,
                                            referenceNo = r.referenceNo, fromSms = true, origin = ORIGIN_SMS,
                                        ),
                                    )
                                    added++
                                    addedNow[id] = sms.id
                                    rows += SmsSeenEntity(sms.id, sms.timeMillis, r.bank, SMS_ADDED, id, null)
                                }
                            }
                            is SmsResult.NotUnderstood -> {
                                // A wording the user taught as a card bill (#127) or as not money (#128).
                                val taughtRule = com.inbakumar.finance.core.sms.TaughtSms.match(r.bank, sms.body, taught)
                                if (taughtRule?.kind == com.inbakumar.finance.core.sms.TaughtSms.NOT_MONEY) {
                                    rows += SmsSeenEntity(sms.id, sms.timeMillis, r.bank, SMS_IGNORED, null, null)
                                    continue
                                }
                                if (taughtRule?.kind == com.inbakumar.finance.core.sms.TaughtSms.BILL) {
                                    val total = com.inbakumar.finance.core.sms.TaughtSms.amounts(sms.body).getOrNull(taughtRule.amountIndex)?.paise
                                    if (total != null && total > 0) {
                                        rows += SmsSeenEntity(sms.id, sms.timeMillis, r.bank, SMS_IGNORED, null, null)
                                        leftovers += SmsLeftoverEntity(sms.id, sms.timeMillis, r.bank, "statement")
                                        statements += SmsParser.billOf(r.bank, sms.body, total)
                                        continue
                                    }
                                }
                                // A wording the user taught (A5) is read the way they showed.
                                val read = com.inbakumar.finance.core.sms.TaughtSms.read(r.bank, sms.body, taught)
                                    ?.takeIf { it.first.kind == com.inbakumar.finance.core.sms.TaughtSms.MONEY }
                                if (read != null) {
                                    val (rule, paise) = read
                                    val kind = if (rule.moneyIn) TxnKind.INCOME else TxnKind.EXPENSE
                                    if (database.transactions().sameMoney(paise, sameDirection(kind), sms.timeMillis, null, null) > 0) {
                                        duplicates++
                                        rows += SmsSeenEntity(sms.id, sms.timeMillis, r.bank, SMS_DUPLICATE, null, null)
                                    } else {
                                        val id = database.transactions().insert(
                                            TransactionEntity(
                                                sourceRow = 0, timeMillis = sms.timeMillis, amountPaise = paise, currency = "INR",
                                                kind = kind.name, rawType = "SMS", bank = r.bank, accountLast4 = null,
                                                merchant = rule.merchant, note = null,
                                                category = if (kind.isSpend) guesser.guess(rule.merchant) else null,
                                                referenceNo = null, fromSms = true, origin = ORIGIN_SMS,
                                            ),
                                        )
                                        added++
                                        rows += SmsSeenEntity(sms.id, sms.timeMillis, r.bank, SMS_ADDED, id, null)
                                    }
                                    continue
                                }
                                notUnderstood++
                                rows += SmsSeenEntity(
                                    sms.id, sms.timeMillis, r.bank, SMS_NOT_UNDERSTOOD, null, SmsParser.maskForReview(sms.body),
                                )
                            }
                            is SmsResult.Ignored -> {
                                // E3: the reason is kept (never the text), for the Skipped list on Bank SMS.
                                rows += SmsSeenEntity(sms.id, sms.timeMillis, r.bank, SMS_IGNORED, null, r.reason)
                                if (r.reason in SmsParser.LEFTOVER_REASONS) leftovers += SmsLeftoverEntity(sms.id, sms.timeMillis, r.bank, r.reason)
                            }
                            // A card statement becomes a card bill reminder (sheet row 22), and Ilakya still hears of it.
                            is SmsResult.Statement -> {
                                rows += SmsSeenEntity(sms.id, sms.timeMillis, r.bank, SMS_IGNORED, null, null)
                                leftovers += SmsLeftoverEntity(sms.id, sms.timeMillis, r.bank, "statement")
                                statements += r
                            }
                            // Personal and shop messages are not recorded at all. R10: an electricity, gas or water
                            // bill from the company's own sender becomes a bill with a reminder.
                            SmsResult.NotBank -> SmsParser.utilityBill(sms)?.let { st ->
                                rows += SmsSeenEntity(sms.id, sms.timeMillis, st.bank, SMS_IGNORED, null, "bill")
                                utilityBills += st
                            }
                        }
                    }
                    reread.chunked(500).forEach { database.sms().forget(it) }
                    if (rereading) {
                        val back = reread.toSet()
                        settings.lastReread = com.inbakumar.finance.app.settings.AppSettings.Reread(
                            nowMillis,
                            added = rows.count { it.smsId in back && it.outcome == SMS_ADDED },
                            toCheck = rows.count { it.smsId in back && it.outcome == SMS_NOT_UNDERSTOOD },
                        )
                    }
                    database.sms().insert(rows)
                    database.sms().insertLeftovers(leftovers)
                    statements.forEach { keepCardBill(database, it, nowMillis) }
                    utilityBills.forEach { keepUtilityBill(database, it, nowMillis) }
                    database.categories().fillFromTransactions()
                    database.transactions().applyPayeeRules(SPEND_KINDS)
                    applyAutoKinds(database)
                    checkMoneyIn(database, sinceMillis = (fresh.firstOrNull()?.timeMillis ?: nowMillis) - MoneyInCheck.TWO_DAYS)
                    closePaidBills(database, nowMillis)
                    if (learnedNames.isNotEmpty()) runCatching { learnTypedNames(learnedNames) }
                    applyShopNames(database)
                }
                if (balanceReadings.isNotEmpty()) runCatching { keepBalanceHistory(balanceReadings) }
                if (debitCardsSeen.isNotEmpty()) runCatching { noteDebitCards(debitCardsSeen) }
                val auto = com.inbakumar.finance.core.health.ChangeLog.AUTO
                logChange(auto, if (rereading) "Added from bank SMS (read again with newer rules)" else "Added from bank SMS", added, nowMillis)
                logChange(auto, "Bank SMS already held, not added again", duplicates, nowMillis)
                logChange(auto, "Bank SMS left in Not understood", notUnderstood, nowMillis)
                logMoneyInChanges()
                // P22 (1.2.0): money owed back that just came in comes off the list.
                runCatching { matchOwed(nowMillis) }
                if (rereading) settings.smsRulesVersion = SmsParser.VERSION
                SmsSyncResult(added, duplicates, notUnderstood)
            }
        }

    suspend fun dismissSms(smsId: Long) = database().sms().dismiss(smsId)

    /**
     * Moves card bill payments and the second side of transfers out of money in (#100). Runs after
     * each SMS or email read, and once over the last 13 months when 0.10.0 first opens. An entry is
     * changed at most once, so if Don sets one back to money in, it stays.
     */
    /** Who a credit came from, as a key (#120): its cleaned name, or its UPI handle; null when unnamed. */
    private fun senderKey(t: TransactionEntity): String? {
        val raw = t.merchant?.trim()?.ifEmpty { null } ?: return null
        val named = com.inbakumar.finance.core.names.ShopName.clean(raw) ?: com.inbakumar.finance.core.names.ShopName.upiHandle(raw) ?: return null
        return com.inbakumar.finance.core.questions.QuestionFinder.shopKey(named)
    }

    private suspend fun checkMoneyIn(database: FinanceDatabase, sinceMillis: Long): Int {
        val rows = database.transactions().since(sinceMillis)
        if (rows.isEmpty()) return 0
        val own = rows.filter { it.fromSms }.mapNotNull { it.accountLast4?.takeLast(4) }.toSet()
        val cards = database.bills().allNow()
            .filter { it.billType.uppercase().contains("CARD") }
            .mapNotNull { it.accountLast4?.takeLast(4) }.toSet() +
            database.extras().cardLinksNow().mapNotNull { it.last4?.takeLast(4) }
        val done = settings.moneyInChecked
        val changes = MoneyInCheck.check(
            rows.filter { it.id !in done }.map {
                MoneyInCheck.Row(it.id, it.timeMillis, it.amountPaise, it.kind, it.accountLast4, it.category, senderKey(it))
            },
            ownLast4 = own,
            cardLast4 = cards,
            ownSenders = settings.ownMoneySenders,
        )
        changes.forEach { database.transactions().setKind(it.id, it.newKind) }
        // Noted in the change history once the database transaction is done (T13).
        moneyInChanged += changes.size
        if (changes.isNotEmpty()) settings.moneyInChecked = done + changes.map { it.id }
        return changes.size
    }

    /**
     * Closes each active bill whose current due date a payment has settled (#99), the way Mark paid
     * does, and keeps part payments for the Bills screen. Runs after each SMS or email read and when
     * 0.10.0 first opens.
     */
    private suspend fun closePaidBills(database: FinanceDatabase, nowMillis: Long): Int {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate().toEpochDay()
        val open = database.bills().allNow().filter { it.active && it.nextDueEpochDay <= today + BillPaymentMatch.DAYS_AFTER }
        if (open.isEmpty()) { paidSoFar.value = emptyMap(); return 0 }
        val from = open.minOf { it.nextDueEpochDay } - BillPaymentMatch.DAYS_BEFORE
        val fromMillis = java.time.LocalDate.ofEpochDay(from).atStartOfDay(zone).toInstant().toEpochMilli()
        val payments = database.transactions().since(fromMillis).map {
            BillPaymentMatch.Payment(
                it.id, Instant.ofEpochMilli(it.timeMillis).atZone(zone).toLocalDate().toEpochDay(),
                it.amountPaise, it.kind, it.accountLast4, it.merchant,
            )
        }
        val results = BillPaymentMatch.match(
            open.map { BillPaymentMatch.Bill(it.id, it.name, it.billType, it.accountLast4, it.amountPaise, it.nextDueEpochDay) },
            payments,
        )
        var closed = 0
        val partial = HashMap<Long, Long>()
        val done = HashSet<Long>()
        for (r in results) {
            val bill = open.first { it.id == r.billId }
            if (bill.id in done) continue
            if (r.full) {
                // P12 (1.1): a payment that closes one copy of a bill closes its SMS or email copy too.
                for (b in listOf(bill) + billCopies(open, bill)) {
                    if (!done.add(b.id)) continue
                    val due = LocalDate.ofEpochDay(b.nextDueEpochDay)
                    database.bills().update(
                        b.copy(
                            lastPaidDueEpochDay = b.nextDueEpochDay,
                            lastPaidAtMillis = LocalDate.ofEpochDay(r.lastPaymentDay).atStartOfDay(zone).toInstant().toEpochMilli(),
                            nextDueEpochDay = BillPlanner.advance(due, b.intervalMonths, b.dueDay).toEpochDay(),
                            updatedAtMillis = nowMillis,
                        ),
                    )
                    closed++
                }
            } else {
                val b = bill
                partial[b.id] = r.paidPaise
            }
        }
        paidSoFar.value = partial - done
        return closed
    }

    /** A year of categorised spends, newest first, for #106 and #107. */
    suspend fun history(): List<HistoryRow> = withContext(Dispatchers.IO) {
        val from = System.currentTimeMillis() - 400L * 86_400_000L
        database().transactions().history(SPEND_KINDS, from, 5_000)
    }

    /** Money in and money out for each 7-day week from [fromMillis] to [toMillis], for the meter's strip (#98). */
    suspend fun weeklyInOut(fromMillis: Long, toMillis: Long): List<Pair<Long, Long>> = withContext(Dispatchers.IO) {
        val t = database().transactions()
        val week = 7L * 86_400_000L
        val weeks = mutableListOf<Pair<Long, Long>>()
        var start = fromMillis
        while (start < toMillis) {
            val end = minOf(start + week, toMillis)
            // 1.1: a loan EMI is money out too; money invested is kept, so it is left out.
            weeks += (t.moneyBetweenNow(MONEY_IN_KINDS, start, end).totalPaise ?: 0) to
                ((t.spendBetweenNow(SPEND_KINDS, start, end).totalPaise ?: 0) + (t.moneyBetweenNow(LOAN_KINDS, start, end).totalPaise ?: 0))
            start += week
        }
        weeks
    }

    /**
     * Deletes everything Aagaaru keeps on this phone (audit E17): the database and its key, the
     * set-aside copy, the sealed files, settings and the crash note, and stops its background work.
     * Backups Don saved in his own folder and files in the shared Drive folder are his and stay.
     * The app closes afterwards and starts empty.
     */
    suspend fun deleteAllData() = withContext(Dispatchers.IO) {
        smsLock.withLock {
            openLock.withLock {
                db?.close()
                db = null
            }
            androidx.work.WorkManager.getInstance(context).cancelAllWork()
            val dbFile = context.getDatabasePath(FinanceDatabase.FILE_NAME)
            for (suffix in listOf("", "-wal", "-shm", "-journal")) {
                val f = java.io.File(dbFile.path + suffix)
                f.delete()
                // Every set-aside copy, from any version, goes too: this is the one place that deletes them.
                DatabaseKey.setAsideCopies(f).forEach { it.delete() }
            }
            listOf(context.filesDir, context.noBackupFilesDir).forEach { dir ->
                dir.listFiles()?.forEach { if (it.isFile) it.delete() }
            }
            context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
            for (name in listOf("aagaaru_settings", "widget", "diagnostics")) {
                context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
            }
            DatabaseKey.forgetAll()
            // Clears every other settings file too, whatever its name.
            java.io.File(context.applicationInfo.dataDir, "shared_prefs").listFiles()?.forEach { f ->
                context.getSharedPreferences(f.nameWithoutExtension, Context.MODE_PRIVATE).edit().clear().commit()
            }
        }
    }

    /**
     * Data set aside earlier whose key today's Keystore can still open (outside audit X1). Before
     * 0.12.0 a key that was only slow to read could count as lost; such data can come back.
     * Returns the set-aside name ending (like ".setaside-1766300000000"), or null. Changes nothing.
     */
    suspend fun recoverableSetAside(): String? = withContext(Dispatchers.IO) {
        val keyFile = java.io.File(context.noBackupFilesDir, FinanceDatabase.KEY_FILE_NAME)
        val dbFile = context.getDatabasePath(FinanceDatabase.FILE_NAME)
        DatabaseKey.setAsideCopies(keyFile).sortedByDescending { it.lastModified() }.firstNotNullOfOrNull { k ->
            val ending = k.name.removePrefix(keyFile.name)
            ending.takeIf { java.io.File(dbFile.path + it).exists() && DatabaseKey.canOpen(k) }
        }
    }

    /**
     * Brings back data set aside under [ending]: today's data and key are set aside first (kept,
     * never deleted), then the earlier ones move back. The app restarts afterwards.
     */
    suspend fun bringBackSetAside(ending: String) = withContext(Dispatchers.IO) {
        smsLock.withLock {
            openLock.withLock {
                db?.close()
                db = null
                val keyFile = java.io.File(context.noBackupFilesDir, FinanceDatabase.KEY_FILE_NAME)
                val dbFile = context.getDatabasePath(FinanceDatabase.FILE_NAME)
                val oldKey = java.io.File(keyFile.path + ending)
                val oldDb = java.io.File(dbFile.path + ending)
                check(oldKey.exists() && oldDb.exists()) { "The earlier data is no longer there" }
                // One journaled job (second audit Y1): today's data and key go aside under a free
                // ending, then the earlier ones come back. A stop part-way is finished on the next start.
                val files = FinanceDatabase.dataFiles(dbFile, keyFile)
                val now = com.inbakumar.finance.core.datasafety.MoveJournal.freeEnding(files, System.currentTimeMillis(), DatabaseKey.SET_ASIDE)
                val moves = files.map { com.inbakumar.finance.core.datasafety.MoveJournal.Move(it, java.io.File(it.path + now)) } +
                    files.map { com.inbakumar.finance.core.datasafety.MoveJournal.Move(java.io.File(it.path + ending), it) }
                com.inbakumar.finance.core.datasafety.MoveJournal.run(FinanceDatabase.moveJournal(context), "back", moves)
                settings.dbSetAsideMillis = 0
            }
        }
    }

    /**
     * For when the data can't be opened and Try again keeps failing: sets today's data and key
     * aside (kept, never deleted) so Aagaaru can start empty. The app restarts afterwards; Home
     * then offers the backup, and brings the data back if its key starts working again.
     */
    suspend fun startEmptyKeepingData() = withContext(Dispatchers.IO) {
        smsLock.withLock {
            openLock.withLock {
                db?.close()
                db = null
                val stamp = FinanceDatabase.setAsideAll(
                    context, context.getDatabasePath(FinanceDatabase.FILE_NAME),
                    java.io.File(context.noBackupFilesDir, FinanceDatabase.KEY_FILE_NAME), System.currentTimeMillis(),
                )
                settings.dbSetAsideMillis = stamp
            }
        }
    }

    /**
     * X6: removes the spends the newest email read added (ones with no matching bank SMS), for
     * when a bad run of the email task added wrong ones. Returns how many were removed. They don't
     * come back with the next read.
     */
    suspend fun undoLastEmailImport(): Int = withContext(Dispatchers.IO) {
        val database = database()
        smsLock.withLock {
            database.withTransaction {
                val at = database.emails().lastAddedAt() ?: return@withTransaction 0
                var undone = 0
                // Second audit Y4: everything that read changed goes back, not only the spends it added.
                for (row in database.emails().changedAt(at)) {
                    val id = row.transactionId
                    val before = row.beforeJson?.let { runCatching { org.json.JSONObject(it) }.getOrNull() }
                    when {
                        (row.outcome == EMAIL_ADDED || row.outcome == EMAIL_PENDING) && id != null ->
                            undone += database.transactions().deleteEmailRows(listOf(id))
                        row.outcome == EMAIL_MATCHED && id != null && before != null -> {
                            val now = database.transactions().get(id) ?: continue
                            database.transactions().restoreFields(
                                id, before.optString("kind", now.kind),
                                before.opt("merchant").takeUnless { it == org.json.JSONObject.NULL } as String?,
                                before.opt("note").takeUnless { it == org.json.JSONObject.NULL } as String?,
                            )
                            undone++
                        }
                        before != null && before.has("bill") -> {
                            val bill = database.bills().allNow().firstOrNull { it.autoKey == before.optString("key") } ?: continue
                            if (bill.edited) continue // Don changed it since; his change stays.
                            val was = before.opt("bill")
                            if (was == "new") {
                                database.bills().delete(bill.id)
                            } else if (was is org.json.JSONObject) {
                                database.bills().update(
                                    bill.copy(
                                        amountPaise = if (was.isNull("amountPaise")) null else was.getLong("amountPaise"),
                                        dueDay = was.getInt("dueDay"), nextDueEpochDay = was.getLong("nextDueEpochDay"),
                                    ),
                                )
                            }
                            undone++
                        }
                    }
                }
                database.emails().markUndone(at)
                undone
            }
        }
    }

    /** Second audit Y8: Don keeps or removes one entry the email file added. */
    suspend fun reviewEmailEntry(transactionId: Long, keep: Boolean) = withContext(Dispatchers.IO) {
        val database = database()
        smsLock.withLock {
            database.withTransaction {
                val row = database.emails().pendingFor(transactionId) ?: return@withTransaction
                if (keep) {
                    database.transactions().setExcluded(transactionId, false)
                    database.emails().setOutcome(row.emailId, EMAIL_ADDED)
                } else {
                    database.transactions().deleteEmailRows(listOf(transactionId))
                    database.emails().setOutcome(row.emailId, EMAIL_REMOVED)
                }
            }
        }
    }

    /** Checks bills against payments now, for the Bills screen and after an import. */
    suspend fun checkBillsPaid(nowMillis: Long = System.currentTimeMillis()): Int = withContext(Dispatchers.IO) {
        val database = database()
        smsLock.withLock { database.withTransaction { closePaidBills(database, nowMillis) } }
    }

    private val shopNamesFile get() = java.io.File(context.filesDir, "shop-names.json")
    private val shopPicturesFile get() = java.io.File(context.filesDir, SHOP_PICTURES_FILE)

    /**
     * UI2 (0.17.0): Don's own pictures for shops, kept only on this phone and in his locked backup:
     * the shop's name in lower case to a small JPEG (base64). Never anywhere else.
     */
    suspend fun shopPictures(): Map<String, ByteArray> = withContext(Dispatchers.IO) {
        runCatching {
            val text = SealedText.read(shopPicturesFile) ?: return@runCatching emptyMap()
            val o = org.json.JSONObject(text)
            o.keys().asSequence().associateWith { android.util.Base64.decode(o.getString(it), android.util.Base64.NO_WRAP) }
        }.getOrDefault(emptyMap())
    }

    /** Shrinks the picture Don picked to a 128-pixel square and keeps it for [shop]. */
    suspend fun setShopPicture(shop: String, uri: Uri) = withContext(Dispatchers.IO) {
        val key = shop.trim().lowercase()
        require(key.isNotEmpty()) { "This spend has no shop name to keep a picture for." }
        val bytes = readLimited(uri, 30L * 1024 * 1024, "That picture is too big.")
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "That file isn't a picture the phone can open." }
        var sample = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= SHOP_PICTURE_PX) sample *= 2
        val full = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
            ?: error("That file isn't a picture the phone can open.")
        val side = minOf(full.width, full.height)
        val square = android.graphics.Bitmap.createBitmap(full, (full.width - side) / 2, (full.height - side) / 2, side, side)
        val small = android.graphics.Bitmap.createScaledBitmap(square, SHOP_PICTURE_PX, SHOP_PICTURE_PX, true)
        val out = java.io.ByteArrayOutputStream()
        small.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, out)
        val text = SealedText.read(shopPicturesFile)
        val o = if (text == null) org.json.JSONObject() else org.json.JSONObject(text)
        o.put(key, android.util.Base64.encodeToString(out.toByteArray(), android.util.Base64.NO_WRAP))
        SealedText.write(shopPicturesFile, o.toString())
    }

    suspend fun removeShopPicture(shop: String) = withContext(Dispatchers.IO) {
        val text = SealedText.read(shopPicturesFile) ?: return@withContext
        val o = org.json.JSONObject(text)
        o.remove(shop.trim().lowercase())
        SealedText.write(shopPicturesFile, o.toString())
    }

    /** Shops Don renamed (#97): old name, lower case, to his name. Applied to new entries too. */
    private fun shopNames(): Map<String, String> {
        // A file that can't be opened throws here, so a rename never writes over the others (X1).
        val text = SealedText.read(shopNamesFile) ?: return emptyMap()
        return runCatching {
            val o = org.json.JSONObject(text)
            o.keys().asSequence().associateWith { o.getString(it) }
        }.getOrDefault(emptyMap())
    }

    /** #109: the shop names Don gave (lower case), so a spend can show "Named by you". */
    suspend fun namesGiven(): Set<String> = withContext(Dispatchers.IO) {
        runCatching { shopNames().values.map { it.trim().lowercase() }.toSet() }.getOrDefault(emptySet())
    }

    /** Renames [oldName] to [newName] on every entry, now and when new ones arrive. Returns how many changed. */
    suspend fun renameShop(oldName: String, newName: String): Int = withContext(Dispatchers.IO) {
        val oldKey = oldName.trim().lowercase()
        val clean = newName.trim().take(60)
        require(oldKey.isNotEmpty() && clean.isNotEmpty()) { "Enter a shop name." }
        val names = shopNames().toMutableMap()
        names[oldKey] = clean
        names.entries.filter { it.value.equals(oldName.trim(), ignoreCase = true) }.forEach { names[it.key] = clean }
        SealedText.write(shopNamesFile, org.json.JSONObject(names as Map<*, *>).toString())
        database().transactions().renameShop(oldKey, clean)
    }

    /**
     * #109: names Don typed for spends that SMS later turned out to be, kept against the bank's wording
     * or UPI id. A name he chose with Rename is never replaced.
     */
    private fun learnTypedNames(learned: Map<String, String>) {
        val names = shopNames().toMutableMap()
        var changed = false
        learned.forEach { (key, typed) ->
            if (key !in names) { names[key] = typed.trim().take(60); changed = true }
        }
        if (changed) SealedText.write(shopNamesFile, org.json.JSONObject(names as Map<*, *>).toString())
    }

    private suspend fun applyShopNames(database: FinanceDatabase) {
        shopNames().forEach { (old, new) -> database.transactions().renameShop(old, new) }
    }

    /**
     * Once, when 0.10.0 first opens: cleans bank wording out of saved shop names (#97), keeping the
     * old text in the note when a name was left; and seals the small files kept beside the database
     * (audit E13).
     */
    suspend fun tidyOnce() = withContext(Dispatchers.IO) {
        if (settings.tidyVersion >= 1) return@withContext
        listOf(taughtFile, cardRulesFile, myCardsFile).forEach { runCatching { SealedText.sealIfPlain(it) } }
        val database = database()
        smsLock.withLock {
            database.withTransaction {
                for (r in database.transactions().shopFields()) {
                    val raw = r.merchant ?: continue
                    val tidy = com.inbakumar.finance.core.names.ShopName.tidy(raw)
                    if (tidy == raw) continue
                    val wordingCut = tidy != null && !tidy.equals(raw.trim(), ignoreCase = true)
                    val note = if (wordingCut) listOfNotNull(r.note, "Bank text: " + raw.take(60)).joinToString(" · ") else r.note
                    database.transactions().setShop(r.id, tidy, note)
                }
                // Saved corrections are found by a key that holds the shop name, so their keys are tidied too.
                for (e in database.edits().all()) {
                    val key = tidySpendKey(e.spendKey)
                    val edited = e.editedKey?.let(::tidySpendKey)
                    if (key != e.spendKey || edited != e.editedKey) {
                        database.edits().delete(e.spendKey)
                        database.edits().upsert(e.copy(spendKey = key, editedKey = edited))
                    }
                }
            }
        }
        settings.tidyVersion = 1
    }

    /** The one-time money-in check over the last 13 months, the first time 0.10.0 opens. */
    suspend fun checkMoneyInOnce(nowMillis: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        if (settings.moneyInCheckVersion >= 2) return@withContext
        val database = database()
        smsLock.withLock {
            database.withTransaction {
                // #122 (0.13.0): refunds, cashback and credits an older backup saved with a minus sign.
                if (settings.minusFixed < 0) settings.minusFixed = database.transactions().fixMinusMoneyIn()
                // Run again in 0.13.0 for #120: credits filed under Transfer leave money in.
                checkMoneyIn(database, nowMillis - 400L * 86_400_000L)
            }
        }
        settings.moneyInCheckVersion = 2
        logMoneyInChanges()
    }

    private val taughtFile get() = java.io.File(context.filesDir, "taught-sms.json")

    // ---- 0.15.0: what Don owns and owes (F11, F12, F15), the dashboard (F23), bills paid late or short (G19) ----

    private val wealthFile get() = java.io.File(context.filesDir, "wealth.json")
    private val wealthLock = kotlinx.coroutines.sync.Mutex()

    suspend fun wealth(): com.inbakumar.finance.core.wealth.Wealth = withContext(Dispatchers.IO) {
        SealedText.read(wealthFile)?.let { com.inbakumar.finance.core.wealth.Wealth.fromJson(it) } ?: com.inbakumar.finance.core.wealth.Wealth()
    }

    /** Changes the wealth file in one step; the file is read fresh first, so nothing typed elsewhere is lost. */
    suspend fun updateWealth(what: String, change: (com.inbakumar.finance.core.wealth.Wealth) -> com.inbakumar.finance.core.wealth.Wealth) {
        withContext(Dispatchers.IO) {
            wealthLock.withLock {
                val next = change(wealth())
                SealedText.write(wealthFile, com.inbakumar.finance.core.wealth.Wealth.toJson(next))
            }
        }
        logChange(com.inbakumar.finance.core.health.ChangeLog.YOU, what)
    }

    /** The dashboard's figures (F23): net worth, emergency cover, savings rate, dues, flags. Reads only. */
    suspend fun dashboard(nowMillis: Long = System.currentTimeMillis()): Dashboard = withContext(Dispatchers.IO) {
        val database = database()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val w = wealth()
        val balances = database.extras().balances().first()
        val bills = database.bills().allNow().oneEach().filter { it.active }
        val cardDues = bills.filter { it.billType.uppercase().contains("CARD") && it.nextDueEpochDay >= today.toEpochDay() - 60 }
            .mapNotNull { b -> b.amountPaise?.let { (it - (paidSoFar.value[b.id] ?: 0L)).coerceAtLeast(0) } }
        val gold = runCatching { goldRates() }.getOrNull()
        // R5: an account seen through its debit card counts once.
        val accounts = runCatching { myAccounts() }.getOrDefault(com.inbakumar.finance.core.accounts.MyAccounts())
        val net = com.inbakumar.finance.core.wealth.NetWorth.of(
            bankBalances = accounts.netWorthBalances(
                balances.filter { it.balancePaise != null && it.availableLimitPaise == null }.map { Triple(it.last4, it.bank, it.balancePaise!!) },
            ),
            cardDues = cardDues, wealth = w, today = today, gold = gold, prices = runCatching { prices() }.getOrDefault(emptyMap()),
        )
        val month = thisMonth()
        val totals = monthlyTotals(month.minusMonths(1), 3)
        val avgSpend = totals.map { it.totalPaise }.filter { it > 0 }.let { if (it.isEmpty()) 0L else it.sum() / it.size }
        val flags = com.inbakumar.finance.core.bills.PaidCheck.flags(
            bills.map {
                com.inbakumar.finance.core.bills.PaidCheck.Bill(
                    it.id, it.name, it.amountPaise, LocalDate.ofEpochDay(it.nextDueEpochDay),
                    it.lastPaidDueEpochDay?.let(LocalDate::ofEpochDay),
                    it.lastPaidAtMillis?.let { ms -> Instant.ofEpochMilli(ms).atZone(zone).toLocalDate() },
                )
            },
            paidSoFar.value, today,
        )
        val renewals = w.policies.map { it to it.nextRenewal(today) }.filter { (_, d) -> !d.isAfter(today.plusDays(30)) }
        Dashboard(
            netWorth = net,
            hasWealth = w.assets.isNotEmpty() || w.loans.isNotEmpty() || balances.any { it.balancePaise != null },
            averageMonthSpendPaise = avgSpend,
            billFlags = flags,
            renewalsSoon = renewals.map { (p, d) -> p.name to d },
            savingsTargetPercent = settings.savingsTargetPercent,
            savingsWarnPercent = settings.savingsWarnPercent,
            policiesNotDecided = w.policies.count { !it.decided },
            cardLimitPaise = runCatching {
                myAccounts().accounts.filter { it.accountKind == com.inbakumar.finance.core.accounts.AccountKind.CARD }
                    .mapNotNull { it.limitPaise }.takeIf { it.isNotEmpty() }?.sum()
            }.getOrNull(),
            netWorthLastMonthPaise = runCatching { netWorthMonths(month, net.totalPaise) }.getOrNull(),
            goldRates = gold,
            netWorthDays = runCatching { netWorthDays(today.toEpochDay(), net.totalPaise) }.getOrDefault(emptyList()),
            balanceWarning = runCatching { balanceWarning(nowMillis) }.getOrNull(),
        )
    }

    // ---- P2, P3 (1.1): the day's gold rates, and one net worth figure a day for the trend ----

    private val goldRatesFile get() = java.io.File(context.filesDir, GOLD_RATES_FILE)
    private val netWorthDaysFile get() = java.io.File(context.filesDir, NET_WORTH_DAYS_FILE)

    /** The newest gold rates the morning file gave, or null before the first. */
    fun goldRates(): com.inbakumar.finance.core.wealth.GoldRates? =
        SealedText.read(goldRatesFile)?.let { com.inbakumar.finance.core.wealth.GoldRates.fromJson(it) }

    /**
     * S4 (1.1.1): Don types today's 22K rate per gram from his jeweller or a site he trusts, when the
     * morning file brings none. A later rate from the file replaces it.
     */
    fun typeGoldRate(rate22Paise: Long, todayEpochDay: Long) {
        require(rate22Paise in 100_000..10_000_000_00L) { "Type the rate for one gram, like 7,200." }
        SealedText.write(
            goldRatesFile,
            com.inbakumar.finance.core.wealth.GoldRates.toJson(
                com.inbakumar.finance.core.wealth.GoldRates(todayEpochDay, rate22Paise * 24 / 22, rate22Paise, null, "typed"),
            ),
        )
    }

    private fun keepGoldRates(r: com.inbakumar.finance.core.wealth.GoldRates) {
        val old = goldRates()
        if (old != null && old.epochDay >= r.epochDay) return
        SealedText.write(goldRatesFile, com.inbakumar.finance.core.wealth.GoldRates.toJson(r))
    }

    /** Keeps today's net worth (the last 120 days) and returns the days kept, oldest first. */
    private fun netWorthDays(today: Long, totalPaise: Long): List<Pair<Long, Long>> {
        val text = SealedText.read(netWorthDaysFile)
        val o = if (text == null) org.json.JSONObject() else org.json.JSONObject(text)
        val key = today.toString()
        if (!o.has(key) || o.getLong(key) != totalPaise) {
            o.put(key, totalPaise)
            o.keys().asSequence().toList().filter { (it.toLongOrNull() ?: 0) < today - NET_WORTH_DAYS_KEPT }.forEach { o.remove(it) }
            SealedText.write(netWorthDaysFile, o.toString())
        }
        return o.keys().asSequence().mapNotNull { k -> k.toLongOrNull()?.let { it to o.getLong(k) } }.sortedBy { it.first }.toList()
    }

    /**
     * UI2 question 4 (0.18.0): for a refund, the one earlier purchase at the same shop within 60 days
     * of at least the refund's amount; null when none or more than one fits. Shown as a hint only:
     * nothing is linked and no total changes.
     */
    suspend fun likelyPurchaseFor(t: TransactionEntity): TransactionEntity? = withContext(Dispatchers.IO) {
        if (t.kind != TxnKind.REFUND.name) return@withContext null
        val shop = com.inbakumar.finance.core.names.ShopName.clean(t.merchant)?.lowercase() ?: return@withContext null
        val fits = database().transactions().since(t.timeMillis - 60L * 86_400_000L).filter {
            it.kind in SPEND_KINDS && it.timeMillis < t.timeMillis && it.amountPaise >= t.amountPaise &&
                com.inbakumar.finance.core.names.ShopName.clean(it.merchant)?.lowercase() == shop
        }
        fits.singleOrNull()
    }

    private val netWorthMonthsFile get() = java.io.File(context.filesDir, NET_WORTH_MONTHS_FILE)

    /**
     * UI1 question 8 (0.18.0): keeps this month's net worth (the latest figure seen in the month) and
     * returns last month's, or null until a month has been kept, so Home shows "from next month"
     * rather than a made-up change.
     */
    private fun netWorthMonths(month: YearMonth, totalPaise: Long): Long? {
        val text = SealedText.read(netWorthMonthsFile)
        val o = if (text == null) org.json.JSONObject() else org.json.JSONObject(text)
        if (!o.has(month.toString()) || o.getLong(month.toString()) != totalPaise) {
            o.put(month.toString(), totalPaise)
            SealedText.write(netWorthMonthsFile, o.toString())
        }
        val last = month.minusMonths(1).toString()
        return if (o.has(last)) o.getLong(last) else null
    }

    // ---- Data health (F26): job run times, balance check (T25), missing SMS (G1), time on screen ----

    private val balanceFile get() = java.io.File(context.filesDir, "balance-history.json")
    private val changeFile get() = java.io.File(context.filesDir, "change-log.json")
    private val changeLock = kotlinx.coroutines.sync.Mutex()
    @Volatile private var moneyInChanged = 0

    private suspend fun logMoneyInChanges() {
        val n = moneyInChanged
        moneyInChanged = 0
        logChange(com.inbakumar.finance.core.health.ChangeLog.AUTO, "Money in re-checked: type changed (transfer, salary or refund)", n)
    }

    /**
     * Change history (T13): notes what changed entries and who did it. Never stops the change itself:
     * a note that can't be written is skipped.
     */
    suspend fun logChange(by: String, what: String, count: Int = 1, nowMillis: Long = System.currentTimeMillis()) {
        if (count <= 0) return
        withContext(Dispatchers.IO) {
            changeLock.withLock {
                runCatching {
                    val log = com.inbakumar.finance.core.health.ChangeLog
                    val list = SealedText.read(changeFile)?.let { log.fromJson(it) } ?: emptyList()
                    SealedText.write(changeFile, log.toJson(log.with(list, com.inbakumar.finance.core.health.ChangeLog.Entry(nowMillis, by, what.take(120), count))))
                }
            }
        }
    }

    /** The newest [limit] changes, newest first (T13). */
    suspend fun recentChanges(limit: Int = 30): List<com.inbakumar.finance.core.health.ChangeLog.Entry> = withContext(Dispatchers.IO) {
        runCatching { SealedText.read(changeFile)?.let { com.inbakumar.finance.core.health.ChangeLog.fromJson(it) } }.getOrNull()
            .orEmpty().sortedByDescending { it.atMillis }.take(limit)
    }

    private fun balanceHistory(): List<com.inbakumar.finance.core.health.BalanceHistory.Entry> =
        SealedText.read(balanceFile)?.let { com.inbakumar.finance.core.health.BalanceHistory.fromJson(it) } ?: emptyList()

    /** Adds the balances and limits bank SMS just gave to the history kept on the phone (T25). */
    private fun keepBalanceHistory(add: List<com.inbakumar.finance.core.health.BalanceHistory.Entry>) {
        val history = com.inbakumar.finance.core.health.BalanceHistory
        val all = add.fold(balanceHistory()) { list, e -> history.with(list, e) }
        SealedText.write(balanceFile, history.toJson(all))
    }

    /** Stretches where an account's bank balance moved differently from Aagaaru's entries (T25), newest first. */
    private suspend fun balanceGaps(
        database: FinanceDatabase,
        history: List<com.inbakumar.finance.core.health.BalanceHistory.Entry>,
        from: Long,
    ): List<BalanceGap> {
        val entries = database.transactions().since(from).filter { !it.excluded && it.currency == "INR" }
        return history.groupBy { it.last4 }.flatMap { (last4, readings) ->
            val mine = entries.filter { t -> t.accountLast4?.takeLast(4)?.let { it == last4 || it.endsWith(last4) || last4.endsWith(it) } == true }
            val card = readings.count { it.limitPaise != null } > readings.count { it.balancePaise != null }
            val read = readings.mapNotNull { r -> (if (card) r.limitPaise else r.balancePaise)?.let { com.inbakumar.finance.core.health.BalanceCheck.Reading(r.atMillis, it) } }
            val moves = mine.map { com.inbakumar.finance.core.health.BalanceCheck.Move(it.timeMillis, signedFor(it, card)) }
            com.inbakumar.finance.core.health.BalanceCheck.check(read, moves).map { BalanceGap(last4, card, it) }
        }.sortedByDescending { it.gap.toMillis }
    }

    /**
     * 1.1.1 (R13): the biggest recent stretch, in the last 30 days, where a bank balance moved by ₹1,000 or
     * more than Aagaaru's entries explain, for Home to show. Null when all match. Reads only.
     */
    suspend fun balanceWarning(nowMillis: Long = System.currentTimeMillis()): BalanceGap? = withContext(Dispatchers.IO) {
        val from = nowMillis - 30L * 86_400_000L
        val history = runCatching { balanceHistory() }.getOrDefault(emptyList()).filter { it.atMillis >= from }
        if (history.isEmpty()) return@withContext null
        balanceGaps(database(), history, from)
            .filter { kotlin.math.abs(it.gap.unexplainedPaise) >= BALANCE_WARNING_PAISE }
            .maxByOrNull { kotlin.math.abs(it.gap.unexplainedPaise) }
    }

    /**
     * What Data health shows (F26): when each daily job last ran, accounts whose bank balance moved
     * differently from Aagaaru's entries (T25), banks that went quiet (G1) and time on screen.
     * It only reads; nothing is changed.
     */
    suspend fun dataHealth(nowMillis: Long = System.currentTimeMillis()): DataHealth = withContext(Dispatchers.IO) {
        val database = database()
        val from = nowMillis - 60L * 86_400_000L
        val gaps = com.inbakumar.finance.core.health.SmsGaps.find(
            database.sms().receivedSince(from).map { it.bank to it.receivedMillis }, from, nowMillis,
        )
        val history = runCatching { balanceHistory() }.getOrDefault(emptyList()).filter { it.atMillis >= from }
        val balanceGaps = balanceGaps(database, history, from)
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val screen = settings.screenTime()
        DataHealth(
            smsLastReadMillis = settings.lastSmsReadMillis.takeIf { it > 0 },
            emailImportMillis = settings.emailImport?.atMillis,
            backupMillis = settings.lastBackupMillis.takeIf { it > 0 },
            backupCheck = settings.lastBackupCheck,
            summaryMillis = settings.lastSharedMillis.takeIf { it > 0 },
            smsGaps = gaps,
            balanceGaps = balanceGaps,
            balanceAccounts = history.map { it.last4 }.distinct().size,
            screenSecondsToday = screen[today] ?: 0L,
            screenSecondsWeek = screen.filterKeys { it > today.minusDays(7) }.values.sum(),
            changes = recentChanges(),
            startupsMillis = settings.startups,
            moneyFixes = moneyFixes(),
            aiChanges = aiChanges(),
            aiBridgeOn = settings.aiBridgeOn,
        )
    }

    /** How an entry moves an account's balance (or a card's available limit, when [card]). */
    private fun signedFor(t: TransactionEntity, card: Boolean): Long {
        val kind = runCatching { TxnKind.valueOf(t.kind) }.getOrNull() ?: return 0
        val sign = when (kind) {
            TxnKind.INCOME, TxnKind.REFUND, TxnKind.CASHBACK -> 1
            // Paying a card bill takes money out of the bank and frees the card's limit.
            TxnKind.CARD_PAYMENT -> if (card) 1 else -1
            TxnKind.EXPENSE, TxnKind.TRANSFER, TxnKind.ATM, TxnKind.WALLET_RECHARGE, TxnKind.LOAN_EMI, TxnKind.INVESTED -> -1
            else -> 0
        }
        return sign * t.amountPaise
    }

    /** The SMS wordings the user taught (A5), kept in the app's private folder. */
    fun taughtRules(): List<com.inbakumar.finance.core.sms.TaughtSms.Rule> {
        // Throws when the file exists but can't be opened, so teaching never writes over it (X1).
        val text = SealedText.read(taughtFile) ?: return emptyList()
        return runCatching { com.inbakumar.finance.core.sms.TaughtSms.fromJson(text) }.getOrDefault(emptyList())
    }

    /**
     * Teach me this SMS (A5): keeps the wording of [row] so the next SMS worded the same way is
     * read, and adds this one now with the amount the user confirmed.
     */
    suspend fun teachSms(
        row: SmsSeenEntity,
        amountIndex: Int,
        amountPaise: Long,
        moneyIn: Boolean,
        merchant: String?,
        kind: String = com.inbakumar.finance.core.sms.TaughtSms.MONEY,
        nowMillis: Long = System.currentTimeMillis(),
    ): Long = withContext(Dispatchers.IO) {
        val body = row.maskedText ?: error("That message is no longer kept.")
        val taught = com.inbakumar.finance.core.sms.TaughtSms
        require(kind == taught.NOT_MONEY || amountPaise > 0) { "Enter the amount." }
        val bank = row.bank ?: "Bank"
        val bill = if (kind == taught.BILL) SmsParser.billOf(bank, body, amountPaise) else null
        require(bill == null || bill.dueDate != null) { "This message gives no due date I can read, so I can't make a bill from it." }
        val rule = taught.teach(bank, body, amountIndex, moneyIn, merchant, kind)
        val rules = taughtRules().filterNot { it.bank == bank && taught.likeness(it.words, rule.words) >= 0.95 } + rule
        SealedText.write(taughtFile, taught.toJson(rules))
        val db = database()
        // Not money (#128): skipped from now on, never added. Its text is forgotten now.
        if (kind == taught.NOT_MONEY) {
            db.sms().markNotMoney(row.smsId)
            return@withContext 0L
        }
        // A card bill (#127): becomes the card's bill reminder, never a spend.
        if (kind == taught.BILL) {
            db.withTransaction {
                keepCardBill(db, bill!!, nowMillis)
                db.sms().insertLeftovers(listOf(SmsLeftoverEntity(row.smsId, row.receivedMillis, bank, "statement")))
                db.sms().markNotMoney(row.smsId)
            }
            return@withContext 0L
        }
        db.withTransaction {
            val kind = if (moneyIn) TxnKind.INCOME else TxnKind.EXPENSE
            val id = db.transactions().insert(
                TransactionEntity(
                    sourceRow = 0, timeMillis = row.receivedMillis, amountPaise = amountPaise, currency = "INR",
                    kind = kind.name, rawType = "SMS", bank = bank, accountLast4 = null,
                    merchant = rule.merchant, note = null, category = null,
                    referenceNo = null, fromSms = true, origin = ORIGIN_SMS,
                ),
            )
            db.sms().markTaught(row.smsId, id)
            id
        }
    }

    // ---- Best card: linked cards, statement cycles and progress (sheet rows 10 to 12) ----

    /** The last digits of the cards and accounts Don's entries name, newest first. */
    suspend fun accountDigits(): List<String> = withContext(Dispatchers.IO) {
        database().transactions().ownLast4().map { it.takeLast(4) }.distinct().sorted()
    }

    suspend fun cardLinks(): List<CardLinkEntity> = withContext(Dispatchers.IO) { database().extras().cardLinksNow() }

    /** Links a card in Don's rules file to his account digits and statement day; null digits unlink it. */
    suspend fun setCardLink(cardId: String, last4: String?, statementDay: Int?, nowMillis: Long = System.currentTimeMillis()) {
        require(last4 == null || last4.length in 3..4 && last4.all(Char::isDigit)) { "Pick the card's last digits." }
        require(statementDay == null || statementDay in 1..31) { "The statement day is 1 to 31." }
        database().extras().putCardLink(CardLinkEntity(cardId, last4, statementDay, nowMillis))
    }

    /** Linked cards' spends this cycle (for ranking) and their progress (milestones, fee waiver). */
    suspend fun cardCycles(
        book: RewardRuleBook,
        today: LocalDate = LocalDate.now(zone),
    ): Pair<Map<String, List<Spend>>, Map<String, CardProgress>> = withContext(Dispatchers.IO) {
        val links = database().extras().cardLinksNow().filter { it.last4 != null }.associateBy { it.cardId }
        val spends = HashMap<String, List<Spend>>()
        val progress = HashMap<String, CardProgress>()
        val t = database().transactions()
        for (card in book.cards) {
            val link = links[card.id] ?: continue
            val start = CardCycle.start(today, link.statementDay)
            val startMillis = start.atStartOfDay(zone).toInstant().toEpochMilli()
            val cycle = t.onAccountSince(SPEND_KINDS, link.last4!!, startMillis)
                .map { BestCard.spendOf(it.id.toString(), it.amountPaise, it.merchant, it.category) }
            val yearStart = today.minusYears(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val year = t.onAccountSince(SPEND_KINDS, link.last4, yearStart).sumOf { it.amountPaise }
            spends[card.id] = cycle
            progress[card.id] = CardCycle.progress(card, start, cycle, year)
        }
        spends to progress
    }

    // ---- Questions card (#76) ----

    /** What to ask Don now: at most a handful, never one he answered. */
    suspend fun questions(nowMillis: Long = System.currentTimeMillis()): List<Question> = withContext(Dispatchers.IO) {
        val database = database()
        val t = database.transactions()
        // Only this spending month's entries (#82), and any dated in the future (a typing slip).
        val month = FinMonth.of(nowMillis, zone, Period.startDay)
        val monthStart = FinMonth.start(month, Period.startDay).atStartOfDay(zone).toInstant().toEpochMilli()
        val recent = t.since(monthStart)
        // Second audit Y8: entries the email file added wait here for Keep or Remove; they count only once kept.
        val fromEmail = database.emails().pending().mapNotNull { p ->
            val row = t.get(p.transactionId ?: return@mapNotNull null) ?: return@mapNotNull null
            val what = if (row.kind == TxnKind.REFUND.name) "refund" else "spend"
            val shop = com.inbakumar.finance.core.names.ShopName.clean(row.merchant)
            Question(
                "email:" + p.emailId, com.inbakumar.finance.core.questions.QuestionKind.EMAIL_REVIEW, row.id,
                "New from email: ${com.inbakumar.finance.core.model.Money.format(row.amountPaise)} $what" + (shop?.let { " at $it" } ?: ""),
                "From the email file, not a bank SMS. It counts only after you keep it." +
                    (row.note?.substringAfter("listed;", "")?.takeIf { it.isNotBlank() }?.let { " Possible double:$it" } ?: ""),
                listOf(
                    com.inbakumar.finance.core.questions.QAnswer(EMAIL_KEEP, "Keep"),
                    com.inbakumar.finance.core.questions.QAnswer(EMAIL_REMOVE, "Remove"),
                ),
            )
        }
        val answered = database.extras().answers().map { it.questionKey }.toSet()
        val fixesAsked = moneyFixQuestions(database, answered)
        if (recent.isEmpty()) return@withContext fromEmail + fixesAsked
        val usual = QuestionFinder.usualCategories(t.merchantCategories(SPEND_KINDS).map { Triple(it.merchant, it.category, it.uses) })
        val typical = QuestionFinder.medians(
            t.categoryAmounts(SPEND_KINDS, nowMillis - 365L * 86_400_000L).map { it.category to it.amountPaise },
        )
        val suggestions = t.merchantCategories(SPEND_KINDS).groupBy { it.category }
            .mapValues { (_, v) -> v.sumOf { it.uses } }.entries.sortedByDescending { it.value }.map { it.key }
            .filter { it.lowercase() !in setOf("misc", "others", "other", "uncategorised") }
        fromEmail + fixesAsked + QuestionFinder.find(
            recent.map { QEntry(it.id, it.timeMillis, it.amountPaise, it.kind, it.merchant, it.category, it.origin, it.accountLast4) },
            answered, usual, typical, suggestions, nowMillis, zone, sinceMillis = monthStart,
            // 0.18.0: the Questions inbox lists them all; Home shows only the count.
            limit = INBOX_QUESTIONS,
        )
    }

    /**
     * 1.1.1: a spend in another currency waiting for its rupee value (R1), and a debit card whose account
     * isn't known yet (R5). Each is asked once.
     */
    private suspend fun moneyFixQuestions(database: FinanceDatabase, answered: Set<String>): List<Question> {
        val foreign = database.transactions().foreignWaiting().filter { "foreign:${it.id}" !in answered }.map { t ->
            val amount = t.currency + " " + com.inbakumar.finance.core.model.Money.format(t.amountPaise).removePrefix("₹").removeSuffix(".00")
            val shop = com.inbakumar.finance.core.names.ShopName.clean(t.merchant)
            val day = Instant.ofEpochMilli(t.timeMillis).atZone(zone).toLocalDate().format(java.time.format.DateTimeFormatter.ofPattern("d MMM"))
            Question(
                "foreign:${t.id}", com.inbakumar.finance.core.questions.QuestionKind.FOREIGN, t.id,
                "$amount spent" + (shop?.let { " at $it" } ?: "") + " on $day: how much in rupees?",
                "The bank SMS gives no rupee value, so it isn't counted yet. Your card bill or bank app shows it.",
                listOf(com.inbakumar.finance.core.questions.QAnswer(QuestionFinder.EDIT, "Add rupee amount"), com.inbakumar.finance.core.questions.QAnswer(QuestionFinder.KEEP, "Not my spend")),
            )
        }
        val accounts = runCatching { myAccounts() }.getOrNull() ?: return foreign
        val balances = database.extras().balances().first()
        val cards = accounts.debitCards.filterValues { it.isEmpty() }.keys.filter { "debit:$it" !in answered }.mapNotNull { card ->
            val bank = balances.firstOrNull { com.inbakumar.finance.core.accounts.MyAccounts.sameDigits(it.last4, card) }?.bank
            val choices = balances.filter {
                it.balancePaise != null && it.availableLimitPaise == null && !com.inbakumar.finance.core.accounts.MyAccounts.sameDigits(it.last4, card) &&
                    it.bank != null && it.bank.equals(bank, ignoreCase = true) && accounts.debitCards.keys.none { c -> com.inbakumar.finance.core.accounts.MyAccounts.sameDigits(c, it.last4) }
            }.map { it.last4 }.distinct().take(3)
            Question(
                "debit:$card", com.inbakumar.finance.core.questions.QuestionKind.DEBIT_CARD, 0,
                "Which account is debit card ••$card on?",
                "Its SMS gives a balance. Linking it to its account counts that account once in net worth.",
                choices.map { com.inbakumar.finance.core.questions.QAnswer(DEBIT_PREFIX + "$card:$it", "Account ••$it") } +
                    com.inbakumar.finance.core.questions.QAnswer(DEBIT_PREFIX + "$card:" + com.inbakumar.finance.core.accounts.MyAccounts.OWN_ACCOUNT, "Its own account"),
            )
        }
        return foreign + cards
    }

    /**
     * Acts on Don's answer to one question and remembers it, so it isn't asked again. Only the
     * entry the question names changes; for a new shop, its other spends with no category too.
     */
    suspend fun answerQuestion(q: Question, code: String, nowMillis: Long = System.currentTimeMillis()) {
        val database = database()
        when {
            code == EMAIL_KEEP -> { reviewEmailEntry(q.entryId, keep = true); return }
            code == EMAIL_REMOVE -> { reviewEmailEntry(q.entryId, keep = false); return }
            code == QuestionFinder.SALARY -> setTransactionCategory(q.entryId, "Salary", nowMillis)
            code == QuestionFinder.TRANSFER -> database.transactions().markTransfer(q.entryId)
            code == QuestionFinder.CARD_BILL -> database.transactions().setKind(q.entryId, TxnKind.CARD_PAYMENT.name)
            // R4: an SMS with no shop that was a loan EMI or an investment: never counted as spending.
            code == QuestionFinder.LOAN_EMI || code == QuestionFinder.INVESTED -> {
                database.transactions().get(q.entryId)?.let { lockAutoKind(it) }
                database.transactions().setKind(q.entryId, if (code == QuestionFinder.LOAN_EMI) TxnKind.LOAN_EMI.name else TxnKind.INVESTED.name)
            }
            code.startsWith(DEBIT_PREFIX) -> {
                val (card, account) = code.removePrefix(DEBIT_PREFIX).split(":", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
                if (account.isNotEmpty()) linkDebitCard(card, account)
            }
            code == QuestionFinder.SAME -> deleteSpend(q.entryId)
            code == QuestionFinder.HIDE_SECOND -> database.transactions().setExcluded(q.entryId, true)
            code == QuestionFinder.EXCEPTIONAL -> setRegularity(q.entryId, REGULARITY_EXCEPTIONAL, false, nowMillis)
            code == QuestionFinder.USE_USUAL -> q.usualCategory?.let { setTransactionCategory(q.entryId, it, nowMillis) }
            code.startsWith(QuestionFinder.CATEGORY_PREFIX) -> {
                val category = code.removePrefix(QuestionFinder.CATEGORY_PREFIX)
                setTransactionCategory(q.entryId, category, nowMillis)
                q.merchant?.let { shop ->
                    database.transactions().uncategorisedAtShop(shop.trim().lowercase(), SPEND_KINDS)
                        .forEach { setTransactionCategory(it, category, nowMillis) }
                }
            }
        }
        database.extras().answer(QuestionAnswerEntity(q.key, code, nowMillis))
    }

    /** R3: the text of the SMS behind an entry, when it is a bank SMS entry and that SMS is in this read. */
    private suspend fun smsTextOf(database: FinanceDatabase, t: TransactionEntity, addedNow: Map<Long, Long>, bodies: Map<Long, String>): String? {
        if (t.origin != ORIGIN_SMS) return null
        val smsId = addedNow[t.id] ?: database.sms().smsFor(t.id) ?: return null
        return bodies[smsId]
    }

    /** R5: notes debit cards whose SMS gave a balance, so Aagaaru can ask once which account each is on. */
    private fun noteDebitCards(cards: Collection<String>) {
        val now = myAccounts()
        val next = cards.fold(now) { a, c -> a.seenDebitCard(c) }
        if (next != now) SealedText.write(myAccountsFile, com.inbakumar.finance.core.accounts.MyAccounts.toJson(next))
    }

    /** R5: Don's answer: this debit card is on account [account], or is its own account. */
    suspend fun linkDebitCard(card: String, account: String) = withContext(Dispatchers.IO) {
        SealedText.write(myAccountsFile, com.inbakumar.finance.core.accounts.MyAccounts.toJson(myAccounts().linkDebitCard(card, account)))
        logChange(com.inbakumar.finance.core.health.ChangeLog.YOU, "Linked debit card ••$card" + if (account == com.inbakumar.finance.core.accounts.MyAccounts.OWN_ACCOUNT) " as its own account" else " to account ••$account")
    }

    // ---- 1.1.1: entries saved before the money fixes, put right from their own SMS ----

    private val fixesFile get() = java.io.File(context.filesDir, MONEY_FIXES_FILE)

    /** What 1.1.1 fixed, for Data health; null when the record can't be opened. */
    fun moneyFixes(): MoneyFixes.Log? =
        runCatching { MoneyFixes.Log.fromJson(SealedText.read(fixesFile)) }.getOrNull()

    /**
     * Reads again, with the 1.1.1 rules, the bank SMS behind each entry an SMS added, and fixes entries Don
     * hasn't touched (R1, R2, R4). A second bank SMS for the same amount that was dropped as already held
     * is added back this money month, for "Charged twice?" to ask about (R3). Runs until it has seen
     * about 60 days of SMS, then never again, and never after Don undoes the fixes.
     */
    private suspend fun fixSavedEntries(database: FinanceDatabase, messages: List<SmsMessage>, nowMillis: Long) {
        val log = MoneyFixes.Log.fromJson(SealedText.read(fixesFile))
        if (log.ran || log.undone || messages.isEmpty()) return
        val auto = com.inbakumar.finance.core.classify.AutoKinds.State.fromJson(SealedText.read(autoKindsFile))
        val editKeys = database.edits().all().flatMap { listOfNotNull(it.spendKey, it.editedKey) }.toSet()
        val answered = database.extras().answers().map { it.questionKey }.toSet()
        val byId = messages.associateBy { it.id }
        val bodies = messages.associate { it.id to it.body }
        val month = FinMonth.of(nowMillis, zone, Period.startDay)
        val monthStart = FinMonth.start(month, Period.startDay).atStartOfDay(zone).toInstant().toEpochMilli()
        val made = ArrayList<MoneyFixes.Fix>()
        val seenRows = messages.map { it.id }.chunked(500).flatMap { database.sms().rows(it) }
        database.withTransaction {
            for (row in seenRows) {
                val sms = byId[row.smsId] ?: continue
                val now = SmsParser.parse(sms)
                when (row.outcome) {
                    SMS_ADDED -> {
                        val id = row.transactionId ?: continue
                        val t = database.transactions().get(id) ?: continue
                        if (t.origin != ORIGIN_SMS || t.currency != "INR") continue
                        val key = autoKindKey(t)
                        val touched = t.excluded || spendKey(t) in editKeys || key in auto.locked || key in auto.originals ||
                            "kind:$id" in answered || t.regularityOwn != null
                        val fix = MoneyFixes.plan(row.smsId, MoneyFixes.Saved(id, t.kind, t.amountPaise, touched), now, nowMillis) ?: continue
                        database.transactions().update(
                            t.copy(
                                kind = fix.toKind, amountPaise = fix.toPaise, currency = fix.toCurrency,
                                category = if (TxnKind.valueOf(fix.toKind).isSpend) t.category else null,
                            ),
                        )
                        if (fix.action == MoneyFixes.Action.HOLD) {
                            database.sms().setOutcome(row.smsId, SMS_NOT_UNDERSTOOD, id, SmsParser.maskForReview(sms.body))
                        }
                        made += fix
                    }
                    SMS_DUPLICATE -> {
                        if (row.transactionId != null || sms.timeMillis < monthStart) continue
                        val r = now as? SmsResult.Money ?: continue
                        if (r.foreignCurrency != null || !r.kind.isSpend) continue
                        val kinds = sameDirection(r.kind)
                        val matches = database.transactions().sameMoneyRows(r.amountPaise, kinds, sms.timeMillis, r.last4, r.referenceNo)
                        if (matches.isEmpty() || r.referenceNo?.let { database.transactions().withReference(it) > 0 } == true) continue
                        val texts = matches.map { m -> m.origin to smsTextOf(database, m, emptyMap(), bodies) }
                        if (MoneyFixes.sameMoney(texts, sms.body)) continue
                        val id = database.transactions().insert(
                            TransactionEntity(
                                sourceRow = 0, timeMillis = sms.timeMillis, amountPaise = r.amountPaise, currency = "INR",
                                kind = r.kind.name, rawType = "SMS", bank = r.bank, accountLast4 = r.last4,
                                merchant = r.merchant, note = null, category = matches.firstOrNull { it.category != null }?.category,
                                referenceNo = r.referenceNo, fromSms = true, origin = ORIGIN_SMS,
                            ),
                        )
                        database.sms().setOutcome(row.smsId, SMS_ADDED, id, null)
                        made += MoneyFixes.Fix(row.smsId, id, MoneyFixes.Action.ADD_BACK, r.kind.name, r.kind.name, 0, r.amountPaise, atMillis = nowMillis)
                    }
                }
            }
        }
        // About 60 days read: done for good. A shorter read (a date Don picked) fixes what it saw and tries again later.
        val covered = messages.minOf { it.timeMillis } <= nowMillis - 50L * 86_400_000L
        SealedText.write(fixesFile, MoneyFixes.Log.toJson(log.copy(fixes = log.fixes + made, ran = covered)))
        if (made.isNotEmpty()) logChange(com.inbakumar.finance.core.health.ChangeLog.AUTO, "Fixed from their bank SMS (1.1.1)", made.size, nowMillis)
    }

    /** Undoes every 1.1.1 fix that Don hasn't changed since, and stops them for good. Returns how many were undone. */
    suspend fun undoMoneyFixes(nowMillis: Long = System.currentTimeMillis()): Int = withContext(Dispatchers.IO) {
        val log = MoneyFixes.Log.fromJson(SealedText.read(fixesFile))
        val database = database()
        var undone = 0
        database.withTransaction {
            for (f in log.fixes.reversed()) {
                val t = database.transactions().get(f.txnId) ?: continue
                if (f.action == MoneyFixes.Action.ADD_BACK) {
                    if (!t.excluded) {
                        database.transactions().setExcluded(t.id, true)
                        database.sms().setOutcome(f.smsId, SMS_DUPLICATE, null, null)
                        undone++
                    }
                    continue
                }
                // Left as it is when Don changed it after the fix.
                if (t.kind != f.toKind || t.amountPaise != f.toPaise || t.currency != f.toCurrency) continue
                database.transactions().update(t.copy(kind = f.fromKind, amountPaise = f.fromPaise, currency = f.fromCurrency))
                if (f.action == MoneyFixes.Action.HOLD) database.sms().setOutcome(f.smsId, SMS_ADDED, t.id, null)
                undone++
            }
        }
        SealedText.write(fixesFile, MoneyFixes.Log.toJson(log.copy(undone = true, ran = true)))
        logChange(com.inbakumar.finance.core.health.ChangeLog.YOU, "Undid the 1.1.1 fixes", undone, nowMillis)
        undone
    }

    /** Keeps the newest balance and available card limit a bank SMS gave for an account (sheet row 23). */
    private suspend fun keepBalance(database: FinanceDatabase, r: SmsResult.Money, atMillis: Long) {
        val last4 = r.last4 ?: return
        if (r.balancePaise == null && r.availableLimitPaise == null) return
        val old = database.extras().balance(last4)
        if (old != null && old.atMillis > atMillis) return
        database.extras().putBalance(
            AccountBalanceEntity(
                last4 = last4, bank = r.bank,
                balancePaise = r.balancePaise ?: old?.balancePaise.takeIf { r.availableLimitPaise == null },
                availableLimitPaise = r.availableLimitPaise ?: old?.availableLimitPaise.takeIf { r.balancePaise == null },
                atMillis = atMillis,
            ),
        )
    }

    /**
     * A card statement SMS becomes that card's bill (sheet row 22): the total due on the due date,
     * reminded like any bill. A bill Don edited, or already marked paid for that date, is left alone.
     */
    private suspend fun keepCardBill(database: FinanceDatabase, st: SmsResult.Statement, nowMillis: Long) {
        val due = st.dueDate ?: return
        val key = "sms-card-" + (st.last4 ?: st.bank.lowercase().replace(' ', '-'))
        // R24: "SBI Card" is not "SBI Card card".
        val name = (if (st.bank.trim().endsWith("card", ignoreCase = true)) st.bank.trim() else st.bank.trim() + " card") + (st.last4?.let { " ••$it" } ?: "")
        val old = database.bills().allNow().firstOrNull { it.autoKey == key }
        recordBill(key, due.toEpochDay(), st.totalDuePaise)
        if (old == null) {
            database.bills().insert(
                BillEntity(
                    autoKey = key, name = name, billType = "CARD", accountLast4 = st.last4, amountPaise = st.totalDuePaise,
                    intervalMonths = 1, dueDay = due.dayOfMonth, nextDueEpochDay = due.toEpochDay(), lastPaidDueEpochDay = null,
                    lastPaidAtMillis = null, source = BILL_SMS, edited = false, active = true, updatedAtMillis = nowMillis,
                ),
            )
        } else if (!old.edited && (old.lastPaidDueEpochDay == null || old.lastPaidDueEpochDay < due.toEpochDay())) {
            database.bills().update(
                old.copy(amountPaise = st.totalDuePaise, dueDay = due.dayOfMonth, nextDueEpochDay = due.toEpochDay(), updatedAtMillis = nowMillis),
            )
        }
    }

    /**
     * R10: an electricity, gas or water bill SMS becomes that bill's reminder, like a card statement. One bill
     * per sender and consumer number; a bill Don edited, or already marked paid for that date, is left alone.
     */
    private suspend fun keepUtilityBill(database: FinanceDatabase, st: SmsResult.Statement, nowMillis: Long) {
        val due = st.dueDate ?: return
        val key = "sms-bill-" + st.bank.lowercase() + (st.last4?.let { "-$it" } ?: "")
        val name = "Bill from " + st.bank + (st.last4?.let { " ••$it" } ?: "")
        val old = database.bills().allNow().firstOrNull { it.autoKey == key }
        recordBill(key, due.toEpochDay(), st.totalDuePaise)
        if (old == null) {
            database.bills().insert(
                BillEntity(
                    autoKey = key, name = name, billType = "UTILITY", accountLast4 = st.last4, amountPaise = st.totalDuePaise,
                    intervalMonths = 1, dueDay = due.dayOfMonth, nextDueEpochDay = due.toEpochDay(), lastPaidDueEpochDay = null,
                    lastPaidAtMillis = null, source = BILL_SMS, edited = false, active = true, updatedAtMillis = nowMillis,
                ),
            )
        } else if (!old.edited && (old.lastPaidDueEpochDay == null || old.lastPaidDueEpochDay < due.toEpochDay())) {
            database.bills().update(
                old.copy(amountPaise = st.totalDuePaise, dueDay = due.dayOfMonth, nextDueEpochDay = due.toEpochDay(), updatedAtMillis = nowMillis),
            )
        }
    }

    // ---- 1.3.0: spends from a UPI app's statement (Excel or CSV) and from payment screenshots (I1 to I6) ----

    private val importBatchesFile get() = java.io.File(context.filesDir, IMPORT_BATCHES_FILE)

    /** One import: what it added (for Undo) and what it left out as already in Aagaaru (for Add anyway). */
    data class ImportBatch(
        val id: String,
        val atMillis: Long,
        val source: String,
        val fileName: String?,
        val addedIds: List<Long>,
        val maybeCount: Int,
        val skipped: List<SkippedRow>,
        val unreadable: Int,
        val undone: Boolean = false,
    ) {
        val addedCount: Int get() = addedIds.size - maybeCount
    }

    /** A row left out as a sure repeat, with enough to add it back. */
    data class SkippedRow(
        val atMillis: Long, val amountPaise: Long, val moneyIn: Boolean, val name: String?, val ref: String?,
        val last4: String?, val card: Boolean, val why: String, val added: Boolean = false,
    )

    fun importBatches(): List<ImportBatch> = runCatching {
        val arr = org.json.JSONArray(SealedText.read(importBatchesFile) ?: return emptyList())
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val ids = o.getJSONArray("added")
            val sk = o.getJSONArray("skipped")
            ImportBatch(
                id = o.getString("id"), atMillis = o.getLong("at"), source = o.getString("source"),
                fileName = o.optString("file").ifBlank { null },
                addedIds = (0 until ids.length()).map { ids.getLong(it) },
                maybeCount = o.optInt("maybe"), unreadable = o.optInt("unreadable"), undone = o.optBoolean("undone"),
                skipped = (0 until sk.length()).map { j ->
                    val r = sk.getJSONObject(j)
                    SkippedRow(
                        r.getLong("at"), r.getLong("amount"), r.optBoolean("in"), r.optString("name").ifBlank { null },
                        r.optString("ref").ifBlank { null }, r.optString("last4").ifBlank { null }, r.optBoolean("card"),
                        r.optString("why"), r.optBoolean("added"),
                    )
                },
            )
        }
    }.getOrDefault(emptyList())

    private fun saveImportBatches(list: List<ImportBatch>) {
        val arr = org.json.JSONArray()
        list.takeLast(20).forEach { b ->
            arr.put(
                org.json.JSONObject()
                    .put("id", b.id).put("at", b.atMillis).put("source", b.source).put("file", b.fileName ?: "")
                    .put("added", org.json.JSONArray(b.addedIds)).put("maybe", b.maybeCount).put("unreadable", b.unreadable)
                    .put("undone", b.undone)
                    .put(
                        "skipped",
                        org.json.JSONArray(
                            b.skipped.map { r ->
                                org.json.JSONObject().put("at", r.atMillis).put("amount", r.amountPaise).put("in", r.moneyIn)
                                    .put("name", r.name ?: "").put("ref", r.ref ?: "").put("last4", r.last4 ?: "")
                                    .put("card", r.card).put("why", r.why).put("added", r.added)
                            },
                        ),
                    ),
            )
        }
        SealedText.write(importBatchesFile, arr.toString())
    }

    private val importOutKinds: List<String>
        get() = TxnKind.entries.map { it.name } - MONEY_IN_KINDS.toSet() - setOf(TxnKind.BILL.name, TxnKind.OTHER.name, TxnKind.WALLET_IN.name)
    private val importInKinds: List<String> get() = MONEY_IN_KINDS + TxnKind.WALLET_IN.name

    private fun foundMillis(f: com.inbakumar.finance.core.importer.Found): Long =
        java.time.LocalDateTime.of(f.date, f.time ?: java.time.LocalTime.NOON).atZone(zone).toInstant().toEpochMilli()

    /** I4: sorts rows against what Aagaaru has, without changing anything; for the screenshot check list. */
    suspend fun checkFound(found: List<com.inbakumar.finance.core.importer.Found>): List<com.inbakumar.finance.core.importer.ImportMatch.Result> =
        withContext(Dispatchers.IO) {
            if (found.isEmpty()) return@withContext emptyList()
            val from = found.minOf { foundMillis(it) } - 2 * 86_400_000L
            val to = found.maxOf { foundMillis(it) } + 2 * 86_400_000L
            val db = database()
            val saved = (db.transactions().kindsBetween(importOutKinds, from, to).map { it to false } +
                db.transactions().kindsBetween(importInKinds, from, to).map { it to true })
                .map { (t, moneyIn) -> com.inbakumar.finance.core.importer.ImportMatch.Saved(t.id, t.timeMillis, t.amountPaise, moneyIn, t.referenceNo, t.accountLast4, t.merchant) }
            com.inbakumar.finance.core.importer.ImportMatch.sort(found, saved, zone)
        }

    /**
     * I4, I5: adds what is new, asks about maybes on Review (the new row waits out of the totals until
     * Don answers), and leaves sure repeats out, listed with Add anyway. Nothing saved is changed or
     * deleted. [only], when given, is the rows Don ticked on the check list.
     */
    suspend fun addFound(
        found: List<com.inbakumar.finance.core.importer.Found>,
        source: String,
        fileName: String? = null,
        unreadable: Int = 0,
        only: Set<Int>? = null,
        nowMillis: Long = System.currentTimeMillis(),
    ): ImportBatch = withContext(Dispatchers.IO) {
        val results = checkFound(found)
        val db = database()
        val history = db.transactions().merchantCategories(SPEND_KINDS).groupBy { it.merchant }.mapValues { (_, v) -> v.maxBy { it.uses }.category }
        val guesser = com.inbakumar.finance.core.sms.CategoryGuesser(history)
        val removed = removedEntries()
        val added = ArrayList<Long>()
        val skipped = ArrayList<SkippedRow>()
        var maybe = 0
        var left = 0
        smsLock.withLock {
            db.withTransaction {
                results.forEachIndexed { i, r ->
                    if (only != null && i !in only) return@forEachIndexed
                    val f = r.found
                    val at = foundMillis(f)
                    if (r.verdict == com.inbakumar.finance.core.importer.ImportMatch.Verdict.SURE) {
                        skipped += SkippedRow(at, f.amountPaise, f.moneyIn, f.name, f.ref, f.last4, f.card, r.why)
                        return@forEachIndexed
                    }
                    // An entry Don removed stays out, as with every other way in.
                    if (com.inbakumar.finance.core.entries.RemovedEntries.covers(removed, null, f.amountPaise, at, f.last4)) { left++; return@forEachIndexed }
                    val id = db.transactions().insert(foundEntity(f, source, guesser))
                    added += id
                    val savedId = r.savedId
                    if (r.verdict == com.inbakumar.finance.core.importer.ImportMatch.Verdict.MAYBE && savedId != null) {
                        db.duplicates().insertAll(listOf(DuplicatePairEntity(firstId = savedId, secondId = id, certain = false, origin = ORIGIN_IMPORT_CHECK)))
                        db.transactions().setExcluded(id, true)
                        maybe++
                    }
                }
                if (added.isNotEmpty()) {
                    db.categories().fillFromTransactions()
                    db.transactions().applyPayeeRules(SPEND_KINDS)
                    applyAutoKinds(db)
                    applyShopNames(db)
                }
            }
        }
        val batch = ImportBatch(
            java.util.UUID.randomUUID().toString(), nowMillis, source, fileName, added, maybe,
            skipped, unreadable + left,
        )
        saveImportBatches(importBatches() + batch)
        val auto = com.inbakumar.finance.core.health.ChangeLog.AUTO
        val what = when (source) { ORIGIN_SCREENSHOT -> "screenshot"; ORIGIN_CARD_STATEMENT -> "card statement"; else -> "statement" }
        logChange(auto, "Added from a $what", added.size - maybe, nowMillis)
        logChange(auto, "From a $what, waiting on Review as a possible repeat", maybe, nowMillis)
        logChange(auto, "From a $what, already in Aagaaru, not added", skipped.size, nowMillis)
        batch
    }

    private fun foundEntity(
        f: com.inbakumar.finance.core.importer.Found,
        source: String,
        guesser: com.inbakumar.finance.core.sms.CategoryGuesser,
    ): TransactionEntity {
        val cardStatement = source == ORIGIN_CARD_STATEMENT
        val kind = if (f.moneyIn) (if (cardStatement) TxnKind.REFUND else TxnKind.INCOME) else TxnKind.EXPENSE
        val shop = f.name?.let { com.inbakumar.finance.core.sms.SmsParser.maskForReview(it) }
        return TransactionEntity(
            sourceRow = f.line, timeMillis = foundMillis(f), amountPaise = f.amountPaise, currency = "INR",
            kind = kind.name, rawType = when (source) { ORIGIN_SCREENSHOT -> "SCREENSHOT"; ORIGIN_CARD_STATEMENT -> "CARD_STATEMENT"; else -> "STATEMENT" },
            bank = null, accountLast4 = f.last4, merchant = shop,
            note = when { cardStatement -> "From the card statement"; f.card -> "Paid by card on UPI"; else -> null },
            category = if (kind.isSpend) guesser.guess(shop) else null,
            referenceNo = f.ref, fromSms = false, origin = source,
        )
    }

    /** I4: adds one row the import left out as already in Aagaaru, because Don says it is a separate payment. */
    suspend fun addSkippedAnyway(batchId: String, index: Int, nowMillis: Long = System.currentTimeMillis()): Boolean = withContext(Dispatchers.IO) {
        val all = importBatches()
        val b = all.firstOrNull { it.id == batchId } ?: return@withContext false
        val r = b.skipped.getOrNull(index)?.takeIf { !it.added } ?: return@withContext false
        val at = Instant.ofEpochMilli(r.atMillis).atZone(zone)
        val f = com.inbakumar.finance.core.importer.Found(at.toLocalDate(), at.toLocalTime(), r.amountPaise, r.moneyIn, r.name, r.ref, r.last4, r.card)
        val db = database()
        val history = db.transactions().merchantCategories(SPEND_KINDS).groupBy { it.merchant }.mapValues { (_, v) -> v.maxBy { it.uses }.category }
        val id = db.transactions().insert(foundEntity(f, b.source, com.inbakumar.finance.core.sms.CategoryGuesser(history)))
        saveImportBatches(all.map { if (it.id == batchId) it.copy(addedIds = it.addedIds + id, skipped = it.skipped.mapIndexed { j, s -> if (j == index) s.copy(added = true) else s }) else it })
        logChange(com.inbakumar.finance.core.health.ChangeLog.YOU, "Added a statement row that looked like a repeat", 1, nowMillis)
        true
    }

    /** I4: one Undo for a whole import: what it added comes out, with its Review questions. */
    suspend fun undoImport(batchId: String): Int = withContext(Dispatchers.IO) {
        val all = importBatches()
        val b = all.firstOrNull { it.id == batchId && !it.undone } ?: return@withContext 0
        val db = database()
        var n = 0
        db.withTransaction {
            if (b.addedIds.isNotEmpty()) b.addedIds.chunked(500).forEach { db.duplicates().deleteFor(it) }
            b.addedIds.forEach { n += db.transactions().deleteAny(it) }
        }
        saveImportBatches(all.map { if (it.id == batchId) it.copy(undone = true) else it })
        logChange(com.inbakumar.finance.core.health.ChangeLog.YOU, "Undid a statement import", n)
        n
    }

    /** What a picked or shared file turned out to be. */
    sealed interface StatementFile {
        /** A UPI app's statement: it was read and added. */
        data class Added(val batch: ImportBatch) : StatementFile
        /** Some other table: the column picker takes it from here. */
        data class Table(val table: com.inbakumar.finance.core.importer.StatementCsv.Table) : StatementFile
    }

    /** I1: an Excel or CSV file: a UPI statement is added at once; any other table goes to the column picker. */
    suspend fun readStatementFile(uri: Uri, nowMillis: Long = System.currentTimeMillis()): StatementFile = withContext(Dispatchers.IO) {
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull()
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("Could not open that file.")
        statementFromBytes(bytes, name, nowMillis)
    }

    private suspend fun statementFromBytes(bytes: ByteArray, name: String?, nowMillis: Long): StatementFile {
        val zip = bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
        val rows = if (zip) com.inbakumar.finance.core.importer.Xlsx.rows(bytes.inputStream())
        else com.inbakumar.finance.core.importer.StatementCsv.table(String(bytes, Charsets.UTF_8)).let { t -> listOf(t.header) + t.rows }
        val upi = com.inbakumar.finance.core.importer.UpiStatement.read(rows)
        if (upi.layout) return StatementFile.Added(addFound(upi.found, ORIGIN_STATEMENT, name, upi.skipped, nowMillis = nowMillis))
        // Not a UPI statement: the first row with a date-like heading is the header, as for CSV.
        val at = rows.indexOfFirst { r -> r.any { c -> c.trim().lowercase().let { it == "date" || it.contains("txn date") || it.contains("transaction date") || it.contains("value dt") } } }.coerceAtLeast(0)
        return StatementFile.Table(com.inbakumar.finance.core.importer.StatementCsv.Table(rows.getOrNull(at).orEmpty().map { it.trim() }, rows.drop(at + 1).filter { r -> r.any { it.isNotBlank() } }, ','))
    }

    /**
     * I2: statements Don drops into the shared folder are read on their own, once each: Excel files,
     * and CSV files whose name says statement.
     */
    private suspend fun importFolderStatements(tree: Uri, nowMillis: Long): Int {
        val seen = settings.folderStatementsSeen
        var added = 0
        val files = SharedFolder.list(context, tree) { n ->
            val l = n.lowercase()
            l.endsWith(".xlsx") || (l.endsWith(".csv") && "statement" in l) || l.endsWith(".pdf")
        }
        val next = seen.toMutableSet()
        for ((name, f) in files) {
            val key = "$name|${f.size}|${f.modifiedMillis}"
            if (key in seen || f.size > 10L * 1024 * 1024) continue
            if (name.lowercase().endsWith(".pdf")) {
                // 1.4.0 (C1): a card statement the morning task saved. One that needs a password Don
                // hasn't typed yet waits on Import, and is tried again after he types it.
                when (val r = runCatching { cardStatement(f.uri, name, null, nowMillis) }.getOrNull()) {
                    is CardStatementFile.Added -> { next += key; added += r.batch.addedIds.size }
                    is CardStatementFile.NeedsPassword -> settings.statementsWaiting = (settings.statementsWaiting + name).toList().takeLast(20).toSet()
                    else -> next += key
                }
                continue
            }
            next += key
            val bytes = runCatching { context.contentResolver.openInputStream(f.uri)?.use { it.readBytes() } }.getOrNull() ?: continue
            when (val r = runCatching { statementFromBytes(bytes, name, nowMillis) }.getOrNull()) {
                is StatementFile.Added -> added += r.batch.addedIds.size
                else -> Unit
            }
        }
        settings.folderStatementsSeen = next.toList().takeLast(200).toSet()
        return added
    }

    // ---- 1.4.0: payment mode (G18), buying pattern (G20), quiet months (G1), Pareto (C12), waterfall (C9), month review (G5) ----

    private val cardLast4Cache = java.util.concurrent.atomic.AtomicReference<Set<String>>(emptySet())

    fun paymentMode(t: TransactionEntity): com.inbakumar.finance.core.insights.PaymentMode =
        com.inbakumar.finance.core.insights.PaymentModes.of(reportRow(t))

    private fun reportRow(t: TransactionEntity) = com.inbakumar.finance.core.insights.Row(
        YearMonth.from(Instant.ofEpochMilli(t.timeMillis).atZone(zone)), t.amountPaise, t.merchant, t.category, t.note, t.rawType,
        t.accountLast4, t.accountLast4 != null && t.accountLast4 in cardLast4Cache.get(), !t.referenceNo.isNullOrBlank(),
    )

    data class Reports(
        val month: YearMonth,
        val modes: List<Pair<com.inbakumar.finance.core.insights.PaymentMode, Long>>,
        val buying: List<Pair<com.inbakumar.finance.core.insights.BuyingPattern.Kind, Long>>,
        val gaps: List<com.inbakumar.finance.core.insights.MonthGaps.Gap>,
        val pareto: List<com.inbakumar.finance.core.insights.Pareto.Shop>,
        val waterfall: List<com.inbakumar.finance.core.insights.Waterfall.Step>,
        val review: List<com.inbakumar.finance.core.insights.MonthReview.Point>,
    )

    suspend fun reports(today: java.time.LocalDate = java.time.LocalDate.now(zone)): Reports = withContext(Dispatchers.IO) {
        val db = database()
        cardLast4Cache.set(db.extras().cardLinksNow().mapNotNull { it.last4 }.toSet())
        val month = YearMonth.from(today)
        val since = month.minusMonths(7).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val all = db.transactions().since(since).filter { !it.excluded }
        val (mFrom, mTo) = monthBounds(month, zone)
        val thisMonth = all.filter { it.timeMillis in mFrom until mTo }
        val spends = thisMonth.filter { it.kind in SPEND_KINDS }
        val rows = spends.map(::reportRow)
        val groceries = rows.filter { it.category.orEmpty().lowercase().let { c -> "grocer" in c || "kirana" in c || "vegetable" in c } }
        val moneyIn = thisMonth.filter { it.kind == TxnKind.INCOME.name }.sumOf { it.amountPaise }
        val byCat = spends.groupBy { categoryOrUncategorised(it.category) }.mapValues { (_, v) -> v.sumOf { it.amountPaise } }
        val usual = all.filter { it.timeMillis < mFrom && it.kind in SPEND_KINDS }
            .groupBy { categoryOrUncategorised(it.category) }.mapValues { (_, v) -> v.sumOf { it.amountPaise } / 6 }
        val look = runCatching { cardInsights(today).lookBack }.getOrNull()
        Reports(
            month,
            com.inbakumar.finance.core.insights.PaymentModes.split(rows),
            com.inbakumar.finance.core.insights.BuyingPattern.split(groceries),
            com.inbakumar.finance.core.insights.MonthGaps.find(all.filter { it.fromSms }.map(::reportRow), month),
            com.inbakumar.finance.core.insights.Pareto.of(rows),
            com.inbakumar.finance.core.insights.Waterfall.of(
                moneyIn, byCat.entries.map { it.key to it.value },
                thisMonth.filter { it.kind == TxnKind.LOAN_EMI.name }.sumOf { it.amountPaise },
                thisMonth.filter { it.kind == TxnKind.INVESTED.name }.sumOf { it.amountPaise },
            ),
            com.inbakumar.finance.core.insights.MonthReview.of(
                byCat, usual, today.dayOfMonth, month.lengthOfMonth(), look?.missedPaise,
                look?.byPlace?.firstOrNull()?.let { "Pay ${it.label.lowercase()} with ${it.bestCard}." }, 0,
            ),
        )
    }

    // ---- 1.4.0: goals (P17), freedom number (P21, G15), tax-saving tally (P18), loan and insurance checks (P23, G17) ----

    data class PlansView(
        val goals: List<com.inbakumar.finance.core.wealth.Plans.GoalStatus>,
        val freedom: com.inbakumar.finance.core.wealth.Plans.Freedom?,
        val tax: List<com.inbakumar.finance.core.wealth.Plans.TaxLine>,
        val loans: List<com.inbakumar.finance.core.wealth.Plans.LoanAdvice>,
        val cover: List<com.inbakumar.finance.core.wealth.Plans.Cover>,
        /** What a goal can be linked to: holdings and assets by id, with their names. */
        val linkable: List<Pair<String, String>>,
        val investedPerMonthPaise: Long,
    )

    suspend fun plansView(today: java.time.LocalDate = java.time.LocalDate.now(zone)): PlansView = withContext(Dispatchers.IO) {
        val w = wealth()
        val plans = com.inbakumar.finance.core.wealth.Plans
        val prices = prices()
        val gold = goldRates()
        val holdingValues = w.holdings.associate { it.id to com.inbakumar.finance.core.wealth.Investments.value(it, prices) }
        val assetValues = w.assets.associate { it.id to com.inbakumar.finance.core.wealth.GoldValue.of(it, gold) }
        val t = database().transactions()
        val yearAgo = today.minusYears(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val year = t.since(yearAgo).filter { !it.excluded }
        val spent = year.filter { it.kind in SPEND_KINDS }.sumOf { it.amountPaise }
        val income = year.filter { it.kind == TxnKind.INCOME.name }.sumOf { it.amountPaise }
        val invested = year.filter { it.kind == TxnKind.INVESTED.name }
        val perMonth = invested.sumOf { it.amountPaise } / 12
        val fyStart = plans.financialYearStart(today).atStartOfDay(zone).toInstant().toEpochMilli()
        val fy = invested.filter { it.timeMillis >= fyStart }.map { listOfNotNull(it.merchant, it.note, it.category).joinToString(" ") to it.amountPaise }
        val investedNow = holdingValues.values.sum() + w.assets.filter { it.kind != com.inbakumar.finance.core.wealth.AssetKind.PROPERTY }.sumOf { assetValues[it.id] ?: 0 }
        PlansView(
            goals = w.goals.map { plans.goal(it, holdingValues + assetValues, emptyMap(), today, perMonth) },
            freedom = if (spent > 0) plans.freedom(w.freedom, spent, investedNow, perMonth, today) else null,
            tax = plans.taxTally(fy, w.policies, 0),
            loans = w.loans.mapNotNull { plans.loanAdvice(it, today) },
            cover = plans.coverCheck(w.policies, income.takeIf { it > 0 }),
            linkable = w.holdings.map { it.id to it.name } + w.assets.map { it.id to it.name },
            investedPerMonthPaise = perMonth,
        )
    }

    // ---- 1.4.0: credit card statements (C2 to C7), card value (G10), cheat sheet (G11), no-reward spends (G12), late or short payment (G19) ----

    private val statementPasswordsFile get() = java.io.File(context.filesDir, STATEMENT_PASSWORDS_FILE)
    private val cardStatementsFile get() = java.io.File(context.filesDir, CARD_STATEMENTS_FILE)

    /** C2: the statement passwords Don typed, sealed with this phone's key. Never in a backup, Drive or a file he shares. */
    private fun statementPasswords(): List<String> = runCatching {
        val arr = org.json.JSONArray(SealedText.read(statementPasswordsFile) ?: return emptyList())
        List(arr.length()) { arr.getString(it) }
    }.getOrDefault(emptyList())

    private fun keepStatementPassword(pw: String) {
        val list = (listOf(pw) + statementPasswords().filter { it != pw }).take(20)
        SealedText.write(statementPasswordsFile, org.json.JSONArray(list).toString())
    }

    /** Forgets every statement password kept on this phone. */
    fun forgetStatementPasswords() { statementPasswordsFile.delete() }

    /** One statement as Aagaaru keeps it: the figures and what the checks found, not its lines. */
    data class SavedCardStatement(
        val id: String, val fileName: String?, val readAtMillis: Long, val last4: String?, val cardName: String?,
        val statementDate: java.time.LocalDate?, val dueDate: java.time.LocalDate?, val totalDuePaise: Long?, val minimumDuePaise: Long?,
        val points: com.inbakumar.finance.core.cards.CardStatement.Points?, val pointValuePaise: Long?,
        val chargesPaise: Long, val findings: List<com.inbakumar.finance.core.cards.CardChecks.Finding>, val batchId: String?,
    ) {
        fun asPrevious() = com.inbakumar.finance.core.cards.CardStatement(last4, statementDate, dueDate, totalDuePaise, minimumDuePaise, emptyList(), points, 0)
    }

    fun cardStatements(): List<SavedCardStatement> = runCatching {
        val arr = org.json.JSONArray(SealedText.read(cardStatementsFile) ?: return emptyList())
        fun d(o: org.json.JSONObject, k: String) = o.optString(k).takeIf { it.isNotBlank() }?.let(java.time.LocalDate::parse)
        fun l(o: org.json.JSONObject, k: String) = if (o.has(k) && !o.isNull(k)) o.getLong(k) else null
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            val pts = o.optJSONObject("points")?.let { p ->
                com.inbakumar.finance.core.cards.CardStatement.Points(l(p, "opening"), l(p, "earned"), l(p, "redeemed"), l(p, "closing"), l(p, "expiring"), d(p, "expiringOn"))
            }
            val fs = o.optJSONArray("findings") ?: org.json.JSONArray()
            SavedCardStatement(
                o.getString("id"), o.optString("fileName").ifBlank { null }, o.getLong("readAt"), o.optString("last4").ifBlank { null },
                o.optString("cardName").ifBlank { null }, d(o, "statementDate"), d(o, "dueDate"), l(o, "totalDue"), l(o, "minimumDue"),
                pts, l(o, "pointValue"), o.optLong("charges"),
                List(fs.length()) { j ->
                    val f = fs.getJSONObject(j)
                    com.inbakumar.finance.core.cards.CardChecks.Finding(
                        f.getString("key"), com.inbakumar.finance.core.cards.CardChecks.Level.valueOf(f.getString("level")),
                        f.getString("title"), f.getString("detail"), f.optLong("amount"), f.optString("words").ifBlank { null },
                    )
                },
                o.optString("batchId").ifBlank { null },
            )
        }
    }.getOrDefault(emptyList())

    private fun saveCardStatements(list: List<SavedCardStatement>) {
        val arr = org.json.JSONArray()
        list.takeLast(48).forEach { s ->
            arr.put(org.json.JSONObject().apply {
                put("id", s.id); put("fileName", s.fileName ?: ""); put("readAt", s.readAtMillis); put("last4", s.last4 ?: "")
                put("cardName", s.cardName ?: ""); put("statementDate", s.statementDate?.toString() ?: ""); put("dueDate", s.dueDate?.toString() ?: "")
                s.totalDuePaise?.let { put("totalDue", it) }; s.minimumDuePaise?.let { put("minimumDue", it) }
                s.pointValuePaise?.let { put("pointValue", it) }; put("charges", s.chargesPaise); put("batchId", s.batchId ?: "")
                s.points?.let { p ->
                    put("points", org.json.JSONObject().apply {
                        p.opening?.let { put("opening", it) }; p.earned?.let { put("earned", it) }; p.redeemed?.let { put("redeemed", it) }
                        p.closing?.let { put("closing", it) }; p.expiring?.let { put("expiring", it) }; put("expiringOn", p.expiringOn?.toString() ?: "")
                    })
                }
                put("findings", org.json.JSONArray().apply {
                    s.findings.forEach { f ->
                        put(org.json.JSONObject().apply {
                            put("key", f.key); put("level", f.level.name); put("title", f.title); put("detail", f.detail)
                            put("amount", f.amountPaise); put("words", f.wordsToBank ?: "")
                        })
                    }
                })
            })
        }
        SealedText.write(cardStatementsFile, arr.toString())
    }

    sealed interface CardStatementFile {
        data class Added(val batch: ImportBatch, val statement: SavedCardStatement) : CardStatementFile
        data object NeedsPassword : CardStatementFile
        data object NotAStatement : CardStatementFile
    }

    /**
     * C2 to C5: opens a card statement PDF on the phone (with [password], or one typed before), adds the
     * purchases Aagaaru missed through the import's repeat check, and checks the charges and rewards.
     */
    suspend fun cardStatement(uri: Uri, fileName: String?, password: String?, nowMillis: Long = System.currentTimeMillis()): CardStatementFile = withContext(Dispatchers.IO) {
        val tries = listOfNotNull(password) + statementPasswords()
        val opened = com.inbakumar.finance.app.importer.CardStatementPdf.open(context, uri, tries)
        val text = when (opened) {
            is com.inbakumar.finance.app.importer.CardStatementPdf.Opened.Text -> opened
            com.inbakumar.finance.app.importer.CardStatementPdf.Opened.NeedsPassword -> return@withContext CardStatementFile.NeedsPassword
            com.inbakumar.finance.app.importer.CardStatementPdf.Opened.NoText -> return@withContext CardStatementFile.NotAStatement
        }
        val st = com.inbakumar.finance.core.cards.CardStatementReader.read(text.lines)
        if (st.lines.isEmpty() && st.totalDuePaise == null) return@withContext CardStatementFile.NotAStatement
        text.password?.let { keepStatementPassword(it) }
        val saved = cardStatements()
        saved.firstOrNull { it.last4 == st.last4 && it.statementDate != null && it.statementDate == st.statementDate }?.let { same ->
            val b = same.batchId?.let { id -> importBatches().firstOrNull { it.id == id } }
            if (b != null) return@withContext CardStatementFile.Added(b, same)
        }
        val book = cardRules()
        val link = st.last4?.let { l4 -> database().extras().cardLinksNow().firstOrNull { it.last4 == l4 } }
        val rules = link?.let { lk -> book?.cards?.firstOrNull { it.id == lk.cardId } }
        val yearSpend = st.last4?.let { l4 ->
            val since = (st.statementDate ?: java.time.LocalDate.now(zone)).minusYears(1).atStartOfDay(zone).toInstant().toEpochMilli()
            database().transactions().onAccountSince(SPEND_KINDS, l4, since).sumOf { it.amountPaise }
        }
        val thisDate = st.statementDate
        val previous = saved.filter { it.last4 == st.last4 && it.statementDate != null && thisDate != null && it.statementDate.isBefore(thisDate) }
            .maxByOrNull { it.statementDate!! }
        val checks = com.inbakumar.finance.core.cards.CardChecks
        val findings = checks.charges(st, previous?.asPrevious(), rules, yearSpend) +
            listOfNotNull(checks.rewards(st, rules, previousGapTooBig = previous?.findings?.any { it.key == "rewards-gap" } == true))
        val batch = addFound(st.found(), ORIGIN_CARD_STATEMENT, fileName, st.unreadLines, nowMillis = nowMillis)
        val record = SavedCardStatement(
            java.util.UUID.randomUUID().toString(), fileName, nowMillis, st.last4, rules?.name,
            st.statementDate, st.dueDate, st.totalDuePaise, st.minimumDuePaise, st.points,
            st.points?.closing?.let { c -> rules?.let { Math.round(c * it.unitValueRupees * 100) } },
            st.charges.sumOf { it.amountPaise }, findings, batch.id,
        )
        saveCardStatements(saved + record)
        fileName?.let { n -> settings.statementsWaiting = settings.statementsWaiting - n }
        logChange(com.inbakumar.finance.core.health.ChangeLog.AUTO, "Card statement read" + (st.last4?.let { " (card ending $it)" } ?: ""), batch.addedIds.size, nowMillis)
        CardStatementFile.Added(batch, record)
    }

    /** C1: statements in the Drive folder that wait for their password; read again once Don types it. */
    suspend fun retryWaitingStatements(password: String, nowMillis: Long = System.currentTimeMillis()): Int = withContext(Dispatchers.IO) {
        val tree = settings.ilakyaFolder ?: return@withContext 0
        val waiting = settings.statementsWaiting
        if (waiting.isEmpty()) return@withContext 0
        var read = 0
        for ((name, f) in SharedFolder.list(context, tree) { it in waiting }) {
            if (cardStatement(f.uri, name, password, nowMillis) is CardStatementFile.Added) read++
        }
        read
    }

    /** What the Cards screen shows from the statements and the rules: points, value, look-back and cheat sheet. */
    data class CardInsights(
        val points: List<SavedCardStatement>,
        val values: List<com.inbakumar.finance.core.cards.CardChecks.CardValue>,
        val lookBack: com.inbakumar.finance.core.cards.CardChecks.LookBack?,
        val cheatSheet: List<Pair<String, String>>,
        val toAct: List<Pair<SavedCardStatement, com.inbakumar.finance.core.cards.CardChecks.Finding>>,
        /** G13: cards that carry spends they earn little on, as "card: what lands on it". */
        val planAgainstReality: List<String>,
    )

    suspend fun cardInsights(today: java.time.LocalDate = java.time.LocalDate.now(zone)): CardInsights = withContext(Dispatchers.IO) {
        val statements = cardStatements()
        val latest = statements.filter { it.last4 != null }.groupBy { it.last4 }.mapNotNull { (_, v) -> v.maxByOrNull { it.statementDate ?: java.time.LocalDate.MIN } }
        val toAct = latest.flatMap { s -> s.findings.filter { it.level == com.inbakumar.finance.core.cards.CardChecks.Level.ACT }.map { s to it } }
        val book = cardRules() ?: return@withContext CardInsights(latest, emptyList(), null, emptyList(), toAct, emptyList())
        val links = database().extras().cardLinksNow().filter { it.last4 != null }
        val byLast4 = links.associate { it.last4!! to it.cardId }
        val t = database().transactions()
        val yearStart = today.minusYears(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val values = links.mapNotNull { lk ->
            val card = book.cards.firstOrNull { it.id == lk.cardId } ?: return@mapNotNull null
            val spends = t.onAccountSince(SPEND_KINDS, lk.last4!!, yearStart).map { com.inbakumar.finance.core.rewards.BestCard.spendOf(it.id.toString(), it.amountPaise, it.merchant, it.category) }
            com.inbakumar.finance.core.cards.CardChecks.value(card, spends)
        }
        // C7 and G6: last month's spends, each with the card it went on when Aagaaru knows it.
        val monthStart = today.minusMonths(1).withDayOfMonth(1)
        val from = monthStart.atStartOfDay(zone).toInstant().toEpochMilli()
        val to = monthStart.plusMonths(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val last = t.since(from).filter { it.timeMillis < to && it.kind in SPEND_KINDS && !it.excluded }
        val lookBack = if (last.isEmpty()) null else com.inbakumar.finance.core.cards.CardChecks.lookBack(
            book, last.map { com.inbakumar.finance.core.rewards.BestCard.spendOf(it.id.toString(), it.amountPaise, it.merchant, it.category) to it.accountLast4?.let(byLast4::get) },
        )
        val plan = values.filter { it.verdict != com.inbakumar.finance.core.cards.CardChecks.Verdict.KEEP }.map { "${it.card.name}: ${it.why}" }
        CardInsights(latest, values, lookBack, com.inbakumar.finance.core.cards.CardChecks.cheatSheet(book), toAct, plan)
    }

    // ---- 1.2.0: investments (P16, P20), owners (P19), money owed (P22), the AI bridge (P6) ----

    private val pricesFile get() = java.io.File(context.filesDir, PRICES_FILE)
    private val investDaysFile get() = java.io.File(context.filesDir, INVEST_DAYS_FILE)
    private val zonesFile get() = java.io.File(context.filesDir, ZONES_FILE)
    private val aiLogFile get() = java.io.File(context.filesDir, AI_LOG_FILE)

    /** The newest price per fund or stock code, from the morning file. */
    fun prices(): Map<String, com.inbakumar.finance.core.wealth.Price> =
        runCatching { com.inbakumar.finance.core.wealth.Investments.pricesFromJson(SealedText.read(pricesFile)) }.getOrDefault(emptyMap())

    /** P16: units from the file's allotments go into the holdings, and its prices are kept. */
    private suspend fun keepInvestments(file: com.inbakumar.finance.core.ilakya.EmailFile, nowMillis: Long) {
        val inv = com.inbakumar.finance.core.wealth.Investments
        if (file.prices.isNotEmpty()) SealedText.write(pricesFile, inv.pricesToJson(inv.keepPrices(prices(), file.prices)))
        if (file.allotments.isNotEmpty()) {
            val before = wealth().holdings
            val merged = inv.mergeAllotments(before, file.allotments) { java.util.UUID.randomUUID().toString() }
            if (merged != before) {
                wealthLock.withLock {
                    val w = wealth()
                    SealedText.write(wealthFile, com.inbakumar.finance.core.wealth.Wealth.toJson(w.copy(holdings = inv.mergeAllotments(w.holdings, file.allotments) { java.util.UUID.randomUUID().toString() })))
                }
                logChange(com.inbakumar.finance.core.health.ChangeLog.AUTO, "Units added from the morning file", file.allotments.size, nowMillis)
            }
        }
    }

    /** What the Investments screen shows. */
    data class InvestView(
        val holdings: List<HoldingRow>,
        val valuePaise: Long,
        val costPaise: Long,
        val investedThisMonthPaise: Long,
        val sips: List<com.inbakumar.finance.core.wealth.Sip>,
        val days: List<com.inbakumar.finance.core.wealth.Investments.Day>,
        val classes: Map<com.inbakumar.finance.core.wealth.AssetClass, Long>,
        val percents: Map<com.inbakumar.finance.core.wealth.AssetClass, Int>,
        val drift: Map<com.inbakumar.finance.core.wealth.AssetClass, Int>,
        val targets: com.inbakumar.finance.core.wealth.Targets?,
        val owners: Map<com.inbakumar.finance.core.wealth.Owner, Long>,
        val homes: List<com.inbakumar.finance.core.wealth.Asset>,
        /** Invested by month, oldest first: month's first day to paise, the last 6 months. */
        val byMonth: List<Pair<LocalDate, Long>>,
    )

    data class HoldingRow(
        val h: com.inbakumar.finance.core.wealth.Holding,
        val valuePaise: Long,
        val price: com.inbakumar.finance.core.wealth.Price?,
        val zone: com.inbakumar.finance.core.wealth.Zone?,
        val overweight: Boolean,
    )

    suspend fun investments(nowMillis: Long = System.currentTimeMillis()): InvestView = withContext(Dispatchers.IO) {
        val inv = com.inbakumar.finance.core.wealth.Investments
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val w = wealth()
        val p = prices()
        val over = inv.overweight(w.holdings, p)
        val rows = w.holdings.map { h ->
            val price = inv.priceFor(h, p)
            HoldingRow(h, inv.value(h, p), price, inv.zone(h, price), h.id in over)
        }.sortedByDescending { it.valuePaise }
        val value = rows.sumOf { it.valuePaise }
        val cost = inv.totalCost(w.holdings)
        val days = runCatching {
            val d = inv.recordDay(inv.daysFromJson(SealedText.read(investDaysFile)), today.toEpochDay(), value, cost)
            if (w.holdings.isNotEmpty()) SealedText.write(investDaysFile, inv.daysToJson(d))
            d
        }.getOrDefault(emptyList())
        val db = database()
        val from = today.withDayOfMonth(1).minusMonths(5).atStartOfDay(zone).toInstant().toEpochMilli()
        val invested = db.transactions().kindsSince(INVESTED_KINDS, from)
        val byMonth = (0..5).map { i -> today.withDayOfMonth(1).minusMonths((5 - i).toLong()) }.map { m ->
            m to invested.filter { Instant.ofEpochMilli(it.timeMillis).atZone(zone).toLocalDate().withDayOfMonth(1) == m }.sumOf { it.amountPaise }
        }
        val sips = inv.sips(
            invested.map { com.inbakumar.finance.core.wealth.Investments.Debit(com.inbakumar.finance.core.names.ShopName.clean(it.merchant) ?: it.merchant ?: it.bank ?: "Investment", it.amountPaise, Instant.ofEpochMilli(it.timeMillis).atZone(zone).toLocalDate().toEpochDay()) },
            today,
        )
        val (monthFrom, monthTo) = monthRange(Instant.ofEpochMilli(nowMillis), zone)
        val thisMonth = invested.filter { it.timeMillis in monthFrom until monthTo }.sumOf { it.amountPaise }
        val dash = runCatching { dashboard(nowMillis) }.getOrNull()
        val bank = dash?.netWorth?.bankPaise ?: 0L
        val gold = runCatching { goldRates() }.getOrNull()
        val classes = com.inbakumar.finance.core.wealth.Allocation.byClass(bank, w, p, gold)
        val percents = com.inbakumar.finance.core.wealth.Allocation.liquidPercents(classes)
        InvestView(
            holdings = rows, valuePaise = value, costPaise = cost, investedThisMonthPaise = thisMonth, sips = sips, days = days,
            classes = classes, percents = percents, drift = com.inbakumar.finance.core.wealth.Allocation.drift(percents, w.targets), targets = w.targets,
            owners = com.inbakumar.finance.core.wealth.Allocation.byOwner(bankByOwner(), w, p, gold),
            homes = w.assets.filter { it.kind == com.inbakumar.finance.core.wealth.AssetKind.PROPERTY },
            byMonth = byMonth,
        )
    }

    /** P19: bank balances by the owner of each account; an account Don hasn't marked counts as his. */
    private suspend fun bankByOwner(): Map<com.inbakumar.finance.core.wealth.Owner, Long> {
        val mine = runCatching { myAccounts() }.getOrDefault(com.inbakumar.finance.core.accounts.MyAccounts())
        val balances = database().extras().balances().first().filter { it.balancePaise != null && it.availableLimitPaise == null }
        val kept = mine.netWorthBalances(balances.map { Triple(it.last4, it.bank, it.balancePaise!!) }).toMutableList()
        val out = HashMap<com.inbakumar.finance.core.wealth.Owner, Long>()
        balances.forEach { b ->
            val v = b.balancePaise!!
            if (!kept.remove(v)) return@forEach
            val owner = mine.accounts.firstOrNull { a -> a.last4?.takeLast(3) == b.last4.takeLast(3) }?.owner ?: com.inbakumar.finance.core.wealth.Owner.YOU
            out[owner] = (out[owner] ?: 0L) + v
        }
        return out
    }

    /**
     * P20, P16: after new prices, the one investment notification of the day: stocks that crossed a line,
     * else a monthly investment that didn't go. Zones are remembered so only a change alerts.
     */
    suspend fun investmentAlert(nowMillis: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        val inv = com.inbakumar.finance.core.wealth.Investments
        val v = investments(nowMillis)
        val now = v.holdings.mapNotNull { r -> r.zone?.let { r.h.id to it } }.toMap()
        val before = inv.zonesFromJson(SealedText.read(zonesFile))
        SealedText.write(zonesFile, inv.zonesToJson(now))
        val changed = inv.zoneChanges(before, now)
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate().toEpochDay()
        if (changed.isNotEmpty()) {
            val names = changed.mapNotNull { (id, z) -> v.holdings.firstOrNull { it.h.id == id }?.let { it.h.name + ": " + z.label.lowercase() } }
            com.inbakumar.finance.app.budget.InvestNotifier.post(context, today, if (names.size == 1) names[0] else "${names.size} stocks crossed a line in your plan", names.joinToString(" · "))
        } else v.sips.firstOrNull { it.missed }?.let { s ->
            com.inbakumar.finance.app.budget.InvestNotifier.post(context, today, "${s.name}: this month's investment didn't go", "It usually goes around the ${s.day}. Check it with your bank or fund house.")
        }
    }

    /** P22: money owed back that arrived is matched to its money-in entry and taken off the list on its own. */
    private suspend fun matchOwed(nowMillis: Long) {
        val w = wealth()
        if (w.owed.none { it.open }) return
        val from = (w.owed.filter { it.open }.minOf { it.createdEpochDay }).let { LocalDate.ofEpochDay(it).atStartOfDay(zone).toInstant().toEpochMilli() }
        val credits = database().transactions().kindsSince(MONEY_IN_KINDS, from).map {
            com.inbakumar.finance.core.wealth.OwedMatch.Credit(spendKey(it), it.amountPaise, Instant.ofEpochMilli(it.timeMillis).atZone(zone).toLocalDate().toEpochDay(), it.merchant)
        }
        val matches = com.inbakumar.finance.core.wealth.OwedMatch.match(w.owed, credits).toMap()
        if (matches.isEmpty()) return
        updateWealth("Money owed back arrived") { cur ->
            cur.copy(owed = cur.owed.map { o -> matches[o.id]?.let { c -> if (o.open) o.copy(receivedEpochDay = c.epochDay, receivedKey = c.key) else o } ?: o })
        }
    }

    /** P22: Undo for a match Aagaaru made: the item is owed again and won't match that entry. */
    suspend fun reopenOwed(id: String) = updateWealth("Money owed back marked as not arrived") { w ->
        w.copy(owed = w.owed.map { if (it.id == id) it.copy(receivedEpochDay = null, receivedKey = null, notKeys = (it.notKeys + listOfNotNull(it.receivedKey)).takeLast(20)) else it })
    }

    private fun shopHash(key: String): String =
        java.security.MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).take(6).joinToString("") { "%02x".format(it) }

    /** P6: today's questions for Don's AI, with each shop by an id that carries no digits from the bank. */
    private suspend fun aiQuestions(nowMillis: Long): com.inbakumar.finance.core.ilakya.AiBridge.Questions {
        val db = database()
        val from = nowMillis - 90L * 86_400_000L
        val max = com.inbakumar.finance.core.ilakya.AiBridge.MAX_QUESTIONS
        val shops = db.transactions().uncategorisedShops(SPEND_KINDS, from, max)
            .filter { com.inbakumar.finance.core.names.ShopName.clean(it.merchant) != null }
            .map { com.inbakumar.finance.core.ilakya.AiBridge.ShopQuestion(shopHash(it.merchant.lowercase()), com.inbakumar.finance.core.names.ShopName.clean(it.merchant)!!, it.count) }
        val named = shopNames().keys
        val names = db.transactions().shopNamesSince(SPEND_KINDS, from)
            .filter { com.inbakumar.finance.core.names.ShopName.clean(it) == null && it.lowercase() !in named }
            .take(max)
            .map { com.inbakumar.finance.core.ilakya.AiBridge.NameQuestion(shopHash(it.lowercase()), it) }
        val pairs = db.duplicates().pendingNow(max).mapNotNull { p ->
            val a = p.first ?: return@mapNotNull null
            val b = p.second ?: return@mapNotNull null
            // Both sides have the same amount, so it is left out; the summary drops long digit runs anyway.
            fun side(t: TransactionEntity) = listOfNotNull(
                java.time.format.DateTimeFormatter.ofPattern("d MMM, h:mm a", java.util.Locale.ENGLISH).format(Instant.ofEpochMilli(t.timeMillis).atZone(zone)),
                t.merchant, t.bank, t.origin,
            ).joinToString(", ")
            com.inbakumar.finance.core.ilakya.AiBridge.PairQuestion(p.pair.id, side(a), side(b))
        }
        val categories = db.categories().allNow().map { it.name }
        return com.inbakumar.finance.core.ilakya.AiBridge.Questions(categories, shops, names, pairs)
    }

    /** P6: the AI's changes, newest last. */
    fun aiChanges(): List<com.inbakumar.finance.core.ilakya.AiBridge.Change> =
        runCatching { com.inbakumar.finance.core.ilakya.AiBridge.logFromJson(SealedText.read(aiLogFile)) }.getOrDefault(emptyList())

    /** P6: uses the AI's sure answers to questions that are still open; returns how many things changed. */
    private suspend fun applyAiAnswers(answers: com.inbakumar.finance.core.ilakya.AiBridge.Answers, nowMillis: Long): Int {
        val bridge = com.inbakumar.finance.core.ilakya.AiBridge
        val q = aiQuestions(nowMillis)
        val db = database()
        val shopKeys = db.transactions().uncategorisedShops(SPEND_KINDS, nowMillis - 90L * 86_400_000L, 500)
            .associate { shopHash(it.merchant.lowercase()) to it.merchant }
        val nameKeys = q.names.associate { it.key to it.raw }
        val plan = bridge.plan(answers, q.categories, shopKeys.keys, nameKeys.keys, q.pairs.map { it.id }.toSet())
        if (plan.size == 0) return 0
        val log = ArrayList<com.inbakumar.finance.core.ilakya.AiBridge.Change>()
        plan.categories.forEach { (hash, cat) ->
            val merchant = shopKeys[hash] ?: return@forEach
            val key = merchant.trim().lowercase()
            val before = db.transactions().atShop(key, SPEND_KINDS)
            runCatching { alwaysCategoryForShop(merchant, cat) }.onSuccess {
                log += com.inbakumar.finance.core.ilakya.AiBridge.Change(nowMillis, "category", key, cat, before.map { it.id }, before.map { it.category })
            }
        }
        plan.names.forEach { (hash, name) ->
            val raw = nameKeys[hash] ?: return@forEach
            val key = raw.trim().lowercase()
            val before = db.transactions().atShop(key, SPEND_KINDS)
            runCatching { renameShop(raw, name) }.onSuccess {
                log += com.inbakumar.finance.core.ilakya.AiBridge.Change(nowMillis, "name", key, name, before.map { it.id }, before.map { it.merchant })
            }
        }
        plan.pairs.forEach { (pair, same) ->
            runCatching { decideDuplicate(pair, same, nowMillis) }.onSuccess {
                log += com.inbakumar.finance.core.ilakya.AiBridge.Change(nowMillis, "pair", pair.toString(), if (same) "same" else "different")
            }
        }
        if (log.isNotEmpty()) {
            SealedText.write(aiLogFile, bridge.logToJson(aiChanges() + log))
            logChange(com.inbakumar.finance.core.health.ChangeLog.AUTO, "Your AI sorted categories, names or duplicates", log.size, nowMillis)
        }
        return log.size
    }

    /** P6: undoes every AI change not yet undone since [sinceMillis]; returns how many were undone. */
    suspend fun undoAiChanges(sinceMillis: Long): Int = withContext(Dispatchers.IO) {
        val all = aiChanges()
        val db = database()
        var n = 0
        val next = all.map { c ->
            if (c.undone || c.atMillis < sinceMillis) return@map c
            when (c.kind) {
                "category" -> {
                    db.reference().deleteShopCategoryRule(c.key)
                    c.ids.zip(c.before).forEach { (id, cat) -> db.transactions().setCategory(id, cat) }
                }
                "name" -> {
                    val names = shopNames().toMutableMap()
                    names.remove(c.key)
                    SealedText.write(shopNamesFile, org.json.JSONObject(names as Map<*, *>).toString())
                    c.ids.zip(c.before).forEach { (id, m) -> db.transactions().setMerchant(id, m) }
                }
                "pair" -> c.key.toLongOrNull()?.let { undoDuplicate(it) }
            }
            n++
            c.copy(undone = true)
        }
        SealedText.write(aiLogFile, com.inbakumar.finance.core.ilakya.AiBridge.logToJson(next))
        if (n > 0) logChange(com.inbakumar.finance.core.health.ChangeLog.YOU, "Undid your AI's changes", n)
        n
    }

    // ---- 1.1.1: each SMS bill's last amounts (last 6 bills, E9 bill hike) ----

    private val billHistoryFile get() = java.io.File(context.filesDir, BILL_HISTORY_FILE)

    /** Each SMS bill's last amounts by its key, oldest first. Empty when none or when the file can't be opened. */
    fun billHistory(): Map<String, List<com.inbakumar.finance.core.bills.BillHistory.Point>> =
        runCatching { com.inbakumar.finance.core.bills.BillHistory.fromJson(SealedText.read(billHistoryFile)) }.getOrDefault(emptyMap())

    private fun recordBill(key: String, dueEpochDay: Long, amountPaise: Long?) {
        runCatching {
            val all = billHistory()
            val next = com.inbakumar.finance.core.bills.BillHistory.record(all[key].orEmpty(), dueEpochDay, amountPaise)
            if (next != all[key]) SealedText.write(billHistoryFile, com.inbakumar.finance.core.bills.BillHistory.toJson(all + (key to next)))
        }
    }

    // ---- 1.1.1 (T4, T5): Don removes any entry, with Undo ----

    private val removedFile get() = java.io.File(context.filesDir, REMOVED_ENTRIES_FILE)

    /** Entries Don removed, oldest first. Empty when none or when the file can't be opened. */
    fun removedEntries(): List<com.inbakumar.finance.core.entries.RemovedEntries.Entry> =
        runCatching { com.inbakumar.finance.core.entries.RemovedEntries.fromJson(SealedText.read(removedFile)) }.getOrDefault(emptyList())

    /**
     * T5: removes any entry, whatever added it, keeping all of it for Undo and remembering it, so the same
     * money never comes back from an SMS, the email file or a backup import. T4: with [notMoneyBody], the SMS
     * text behind the entry, messages worded like it from that bank are skipped from now on too.
     * Returns the removed entry's key, for Undo, or null when there was nothing to remove.
     */
    suspend fun removeEntry(id: Long, notMoneyBody: String? = null, nowMillis: Long = System.currentTimeMillis()): String? = withContext(Dispatchers.IO) {
        val db = database()
        val t = db.transactions().get(id) ?: return@withContext null
        val lib = com.inbakumar.finance.core.entries.RemovedEntries
        val taught = com.inbakumar.finance.core.sms.TaughtSms
        val bank = t.bank ?: "Bank"
        val rule = notMoneyBody?.let { taught.teach(bank, it, 0, false, null, taught.NOT_MONEY) }
        val entry = com.inbakumar.finance.core.entries.RemovedEntries.Entry(
            key = spendKey(t), timeMillis = t.timeMillis, amountPaise = t.amountPaise, currency = t.currency, kind = t.kind,
            rawType = t.rawType, bank = t.bank, accountLast4 = t.accountLast4, merchant = t.merchant, note = t.note,
            category = t.category, referenceNo = t.referenceNo, fromSms = t.fromSms, origin = t.origin, regularityOwn = t.regularityOwn,
            removedAtMillis = nowMillis, skipWords = rule?.words, skipBank = rule?.bank,
        )
        SealedText.write(removedFile, lib.toJson(lib.with(removedEntries(), entry)))
        if (rule != null) {
            val rules = taughtRules().filterNot { it.bank == rule.bank && taught.likeness(it.words, rule.words) >= 0.95 } + rule
            SealedText.write(taughtFile, taught.toJson(rules))
        }
        db.withTransaction {
            db.transactions().deleteAny(id)
            db.sms().smsFor(id)?.let { db.sms().setOutcome(it, if (rule != null) SMS_IGNORED else SMS_DUPLICATE, null, if (rule != null) SKIPPED_BY_YOU else null) }
        }
        logChange(com.inbakumar.finance.core.health.ChangeLog.YOU, if (rule != null) "Marked not a transaction" else "Removed an entry", 1, nowMillis)
        entry.key
    }

    /** Undo for [removeEntry]: the entry comes back as it was, and a "not a transaction" rule it made is dropped. */
    suspend fun restoreEntry(key: String, nowMillis: Long = System.currentTimeMillis()): Boolean = withContext(Dispatchers.IO) {
        val lib = com.inbakumar.finance.core.entries.RemovedEntries
        val list = removedEntries()
        val e = list.lastOrNull { it.key == key } ?: return@withContext false
        val db = database()
        db.transactions().insert(
            TransactionEntity(
                sourceRow = 0, timeMillis = e.timeMillis, amountPaise = e.amountPaise, currency = e.currency, kind = e.kind,
                rawType = e.rawType, bank = e.bank, accountLast4 = e.accountLast4, merchant = e.merchant, note = e.note,
                category = e.category, referenceNo = e.referenceNo, fromSms = e.fromSms, origin = e.origin, regularityOwn = e.regularityOwn,
            ),
        )
        SealedText.write(removedFile, lib.toJson(lib.without(list, key)))
        val words = e.skipWords
        if (words != null) {
            val taught = com.inbakumar.finance.core.sms.TaughtSms
            val rules = taughtRules().filterNot { it.kind == taught.NOT_MONEY && it.bank == e.skipBank && taught.likeness(it.words, words) >= 0.95 }
            SealedText.write(taughtFile, taught.toJson(rules))
        }
        logChange(com.inbakumar.finance.core.health.ChangeLog.YOU, "Brought back a removed entry", 1, nowMillis)
        true
    }

    /** The SMS inbox id behind an entry an SMS added, for "Not a transaction" to read its wording. */
    suspend fun smsIdFor(id: Long): Long? = withContext(Dispatchers.IO) { database().sms().smsFor(id) }

    /** E3: bank SMS skipped on purpose lately, with the reason only (never the text). */
    suspend fun skippedSms(): List<SmsSeenEntity> = withContext(Dispatchers.IO) { database().sms().skippedRecent() }

    /** Subscriptions in the last 7 months of spends, soonest next charge first. */
    suspend fun subscriptions(nowMillis: Long = System.currentTimeMillis()): List<Subscription> = withContext(Dispatchers.IO) {
        val rows = database().transactions().chargesSince(SPEND_KINDS, nowMillis - 210L * 86_400_000L)
        Subscriptions.find(rows.map { Charge(it.timeMillis, it.amountPaise, it.merchant) }, nowMillis)
    }

    /**
     * Shares with Ilakya through the folder Don picked: first reads the bank emails Ilakya left
     * there (matched to spends, or added), then writes today's summary. Nothing else leaves the app.
     */
    // ---- Backup, restore and CSV export ----

    /**
     * Writes a backup, locked with Don's backup password, into his backup folder. Keeps the newest
     * five there. Returns the file's size in bytes.
     */
    suspend fun backupNow(tree: Uri, nowMillis: Long = System.currentTimeMillis()): Long = withContext(Dispatchers.IO) {
        val plain = com.inbakumar.finance.app.datasafety.BackupFile.dump(database(), nowMillis, sideFilesForBackup())
        val locked = com.inbakumar.finance.app.datasafety.BackupFile.lock(context, plain)
        com.inbakumar.finance.app.datasafety.BackupFile.writeToFolder(
            context, tree, com.inbakumar.finance.app.datasafety.BackupFile.fileName(nowMillis, zone), locked,
        )
        settings.lastBackupMillis = nowMillis
        settings.lastBackupBytes = locked.size.toLong()
        locked.size.toLong()
    }

    /**
     * Reads a file Don picked, stopping as soon as it passes [maxBytes] (audit E16), so a huge or
     * wrong file can't fill the phone's memory. The size the picker reports is checked first.
     */
    private fun readLimited(uri: Uri, maxBytes: Long, tooBig: String): ByteArray {
        val declared = runCatching {
            context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else null
            }
        }.getOrNull()
        require(declared == null || declared < maxBytes) { tooBig }
        val stream = context.contentResolver.openInputStream(uri) ?: error("Could not open that file.")
        return stream.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                require(out.size() < maxBytes) { tooBig }
            }
            out.toByteArray()
        }
    }

    /** Opens a backup file with [password]: the backup's own data, still to be confirmed before restoring. */
    suspend fun openBackup(uri: Uri, password: CharArray): ByteArray = withContext(Dispatchers.IO) {
        val file = readLimited(uri, 200L * 1024 * 1024, "That file is too big to be an Aagaaru backup.")
        com.inbakumar.finance.core.datasafety.BackupCrypto.decrypt(file, password)
    }

    /** Replaces everything on this phone with an opened backup. Returns how many transactions came back. */
    suspend fun restoreBackup(plain: ByteArray): Int = withContext(Dispatchers.IO) {
        val files = com.inbakumar.finance.app.datasafety.BackupFile.files(plain)
        val n = com.inbakumar.finance.app.datasafety.BackupFile.restore(database(), plain)
        // A 0.17.0 or later backup also brings back the files kept beside the database; an older one
        // leaves this phone's copies as they are.
        files.forEach { (name, text) -> if (name in SIDE_FILES) SealedText.write(java.io.File(context.filesDir, name), text) }
        n
    }

    /** The sealed files beside the database that a backup carries; ones missing or unreadable are skipped. */
    private fun sideFilesForBackup(): Map<String, String> = SIDE_FILES.mapNotNull { name ->
        runCatching { SealedText.read(java.io.File(context.filesDir, name)) }.getOrNull()?.let { name to it }
    }.toMap()

    private val cardRulesFile get() = java.io.File(context.filesDir, "card-rules.json")

    /** Don's card rules, kept only on this phone; null until he adds his rules file. */
    suspend fun cardRules(): com.inbakumar.finance.core.rewards.RewardRuleBook? = withContext(Dispatchers.IO) {
        val file = SealedText.read(cardRulesFile)?.let(com.inbakumar.finance.core.rewards.RewardRuleLoader::parse)
        myCards().merge(file, cardCatalogue)
    }

    /** Common cards from the banks' public pages (#90), bundled with the app. */
    val cardCatalogue: com.inbakumar.finance.core.rewards.RewardRuleBook by lazy {
        com.inbakumar.finance.core.rewards.RewardRuleLoader.catalogue()
    }

    // ---- #115 to #117: accounts Don sets up himself, sealed on the phone ----

    private val myAccountsFile get() = java.io.File(context.filesDir, "my-accounts.json")

    fun myAccounts(): com.inbakumar.finance.core.accounts.MyAccounts =
        com.inbakumar.finance.core.accounts.MyAccounts.fromJson(SealedText.read(myAccountsFile))

    suspend fun saveMyAccount(a: com.inbakumar.finance.core.accounts.MyAccount) = withContext(Dispatchers.IO) {
        SealedText.write(myAccountsFile, com.inbakumar.finance.core.accounts.MyAccounts.toJson(myAccounts().put(a)))
        applyAutoKinds(database())
    }

    suspend fun removeMyAccount(id: String) = withContext(Dispatchers.IO) {
        SealedText.write(myAccountsFile, com.inbakumar.finance.core.accounts.MyAccounts.toJson(myAccounts().remove(id)))
        applyAutoKinds(database())
    }

    // ---- P8, P16a (1.1): loan repayments, the savings copy of an EMI, and money invested ----

    private val autoKindsFile get() = java.io.File(context.filesDir, AUTO_KINDS_FILE)

    /**
     * Applies the loan and investment rules (see AutoKinds) and returns how many entries changed. Run
     * after every import, every SMS read and every account change. When the rules' file can't be opened,
     * nothing changes, so the record of what came before is never written over.
     */
    suspend fun applyAutoKinds(database: FinanceDatabase): Int {
        val state = runCatching { com.inbakumar.finance.core.classify.AutoKinds.State.fromJson(SealedText.read(autoKindsFile)) }
            .getOrElse { return 0 }
        val loans = myAccounts().accounts
            .filter { it.accountKind == com.inbakumar.finance.core.accounts.AccountKind.LOAN }
            .mapNotNull { it.last4 }
        val rows = database.transactions().autoKindRows().map {
            com.inbakumar.finance.core.classify.AutoKinds.Row(it.id, autoKindKey(it), it.kind, it.amountPaise, it.timeMillis, it.accountLast4, it.merchant, it.note)
        }
        runCatching { seedDefaultClasses(database) }
        val changes = com.inbakumar.finance.core.classify.AutoKinds.plan(rows, loans, state)
        if (changes.isEmpty()) return 0
        database.withTransaction { changes.forEach { database.transactions().setKind(it.id, it.to) } }
        SealedText.write(autoKindsFile, com.inbakumar.finance.core.classify.AutoKinds.State.toJson(com.inbakumar.finance.core.classify.AutoKinds.after(state, changes)))
        return changes.size
    }

    /**
     * P14 (1.1): gives categories with no class a default from their name (bills, groceries and fuel are
     * Regular; travel, gifts and gadgets Exceptional), and travel shops Exceptional. Each category and
     * shop gets a default once only, so a class Don sets or clears later is never changed back. Categories
     * and shops that already have a class keep it.
     */
    private suspend fun seedDefaultClasses(database: FinanceDatabase, nowMillis: Long = System.currentTimeMillis()): Int {
        val seeded = settings.classSeeded
        val add = HashSet<String>()
        var changed = 0
        for (c in database.categories().allNow()) {
            val key = "c:" + c.name.trim().lowercase()
            if (key in seeded) continue
            add += key
            if (c.regularity != null) continue
            val d = com.inbakumar.finance.core.classify.DefaultClasses.forCategory(c.name) ?: continue
            database.rules().setCategoryRegularity(c.name, d.name)
            changed++
        }
        val ruled = database.rules().classRulesNow().map { it.merchantKey }.toSet()
        for (shop in database.transactions().shopKeys(SPEND_KINDS)) {
            val key = "s:$shop"
            if (key in seeded || shop in ruled) continue
            if (!com.inbakumar.finance.core.classify.DefaultClasses.isTravelShop(shop)) continue
            add += key
            database.rules().upsertClassRule(ClassRuleEntity(shop, REGULARITY_EXCEPTIONAL, nowMillis))
            changed++
        }
        if (add.isNotEmpty()) settings.classSeeded = seeded + add
        return changed
    }

    /** 1.1: applies the loan, investment and default-class rules now (on opening, for entries from before the update). */
    suspend fun applyRulesNow(): Int = withContext(Dispatchers.IO) { applyAutoKinds(database()) }

    /** Don set this entry's type himself: the loan and investment rules leave it alone from now on. */
    private fun lockAutoKind(row: TransactionEntity) {
        val key = autoKindKey(row)
        val state = runCatching { com.inbakumar.finance.core.classify.AutoKinds.State.fromJson(SealedText.read(autoKindsFile)) }.getOrElse { return }
        if (key in state.locked && key !in state.originals) return
        SealedText.write(
            autoKindsFile,
            com.inbakumar.finance.core.classify.AutoKinds.State.toJson(state.copy(originals = state.originals - key, locked = state.locked + key)),
        )
    }

    /** The entry's key without its type, so it stays the same when a rule changes the type and after a restore. */
    private fun autoKindKey(t: TransactionEntity): String = listOf(
        t.timeMillis, t.amountPaise, t.bank.orEmpty().trim().uppercase(), t.accountLast4.orEmpty(), shopKeyPart(t.merchant), t.referenceNo.orEmpty().trim(),
    ).joinToString("|")

    /** #116: cash in hand: the amount Don counted, plus ATM withdrawals and less cash spends since. */
    suspend fun cashInHand(a: com.inbakumar.finance.core.accounts.MyAccount): Long? = withContext(Dispatchers.IO) {
        val opening = a.openingPaise ?: return@withContext null
        val since = a.openingAtMillis ?: return@withContext opening
        val t = database().transactions()
        com.inbakumar.finance.core.accounts.CashWallet.balance(
            opening,
            if (a.accountKind == com.inbakumar.finance.core.accounts.AccountKind.CASH) t.withdrawnSince(TxnKind.ATM.name, since) else 0L,
            if (a.accountKind == com.inbakumar.finance.core.accounts.AccountKind.CASH) t.cashSpentSince(SPEND_KINDS, since) else 0L,
        )
    }

    private val myCardsFile get() = java.io.File(context.filesDir, "my-cards.json")

    /** The cards the user picked by name or typed in, kept on this phone. */
    fun myCards(): com.inbakumar.finance.core.rewards.MyCards =
        com.inbakumar.finance.core.rewards.MyCards.fromJson(SealedText.read(myCardsFile))

    suspend fun saveMyCards(cards: com.inbakumar.finance.core.rewards.MyCards) = withContext(Dispatchers.IO) {
        SealedText.write(myCardsFile, com.inbakumar.finance.core.rewards.MyCards.toJson(cards))
    }

    /** Reads the card rules file Don picked, checks it, and keeps a copy on this phone. */
    suspend fun saveCardRules(uri: Uri): com.inbakumar.finance.core.rewards.RewardRuleBook = withContext(Dispatchers.IO) {
        val bytes = readLimited(uri, 1_000_000, "That file is too big to be card rules.")
        val text = bytes.toString(Charsets.UTF_8)
        val book = com.inbakumar.finance.core.rewards.RewardRuleLoader.parse(text)
        require(book.cards.isNotEmpty()) { "That file has no cards." }
        SealedText.write(cardRulesFile, text)
        book
    }

    /** Writes transactions as CSV for Excel: all of them, or one [month]. Returns how many rows. */
    /** Reads a bank or app CSV export for the column-mapping import (A16). */
    suspend fun readStatementCsv(uri: Uri): com.inbakumar.finance.core.importer.StatementCsv.Table = withContext(Dispatchers.IO) {
        val bytes = readLimited(uri, 20_000_000, "That file is too big.")
        val table = com.inbakumar.finance.core.importer.StatementCsv.table(bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF"))
        require(table.header.size >= 2 && table.rows.isNotEmpty()) { "That file has no rows Aagaaru can read." }
        table
    }

    /**
     * CSV or Excel with Don's column choices. I6 (1.3.0): rows go through the same repeat check as a UPI
     * statement (sure repeats left out with Add anyway, maybes asked, one Undo), not the old same-day skip.
     */
    suspend fun importStatement(
        table: com.inbakumar.finance.core.importer.StatementCsv.Table,
        mapping: com.inbakumar.finance.core.importer.StatementCsv.Mapping,
    ): ImportBatch = withContext(Dispatchers.IO) {
        val (rows, unreadable) = com.inbakumar.finance.core.importer.StatementCsv.read(table, mapping)
        val found = rows.mapIndexed { i, r ->
            com.inbakumar.finance.core.importer.Found(r.date, null, r.amountPaise, r.moneyIn, r.description.ifBlank { null }, null, null, line = i + 2)
        }
        addFound(found, ORIGIN_CSV, unreadable = unreadable)
    }

    /** The PDF report (#93) to [uri]; returns its page count. */
    suspend fun writePdfReport(uri: Uri): Int = withContext(Dispatchers.IO) {
        val today = java.time.LocalDate.now(zone)
        val data = com.inbakumar.finance.app.report.PdfReport.Data(
            made = today,
            summaries = periodSummaries(today),
            months = monthlyTotals(thisMonth(), 12),
            month = runCatching { monthReport(thisMonth()) }.getOrNull(),
        )
        context.contentResolver.openOutputStream(uri, "w")?.use { out ->
            com.inbakumar.finance.app.report.PdfReport.write(out, data)
        } ?: error("Could not write that file.")
    }

    suspend fun exportCsv(uri: Uri, month: YearMonth?, excel: Boolean = false): Int = withContext(Dispatchers.IO) {
        val (from, to) = if (month == null) 0L to Long.MAX_VALUE else monthBounds(month, zone)
        val rows = database().transactions().exportBetween(from, to)
        val date = java.time.format.DateTimeFormatter.ISO_LOCAL_DATE
        val time = java.time.format.DateTimeFormatter.ofPattern("HH:mm")
        if (excel) {
            // G7 (1.4.0): amounts as numbers and a payment mode column (G18).
            val header = listOf("Date", "Time", "Type", "Amount", "Shop", "Category", "Account", "Card last 4", "Paid by", "Note", "Source")
            val data = rows.map { t ->
                val at = Instant.ofEpochMilli(t.timeMillis).atZone(zone)
                listOf<Any?>(
                    date.format(at), time.format(at), t.kind, java.math.BigDecimal.valueOf(t.amountPaise).movePointLeft(2),
                    t.merchant, t.category, t.bank, t.accountLast4, paymentMode(t).label, t.note, t.origin,
                )
            }
            context.contentResolver.openOutputStream(uri, "w")?.use { out ->
                com.inbakumar.finance.core.importer.XlsxWriter.write(out, "Aagaaru", listOf(header) + data)
            } ?: error("Could not write that file.")
            return@withContext rows.size
        }
        context.contentResolver.openOutputStream(uri, "w")?.bufferedWriter(Charsets.UTF_8)?.use { out ->
            com.inbakumar.finance.core.datasafety.Csv.write(
                listOf("Date", "Time", "Type", "Amount", "Shop", "Category", "Account", "Card last 4", "Note", "Source"),
                rows.asSequence().map { t ->
                    val at = Instant.ofEpochMilli(t.timeMillis).atZone(zone)
                    listOf(
                        date.format(at), time.format(at), t.kind,
                        java.math.BigDecimal.valueOf(t.amountPaise).movePointLeft(2).setScale(2).toPlainString(),
                        t.merchant, t.category, t.bank, t.accountLast4, t.note, t.origin,
                    )
                },
                out,
            )
        } ?: error("Could not write that file.")
        rows.size
    }

    suspend fun shareWithIlakya(tree: Uri, nowMillis: Long = System.currentTimeMillis()): IlakyaShareResult =
        withContext(Dispatchers.IO) {
            val result = readIlakyaEmails(tree, nowMillis)
            runCatching { importFolderStatements(tree, nowMillis) }
            SharedFolder.write(context, tree, SUMMARY_FILE, IlakyaFiles.summaryJson(dailySummary(nowMillis), zone))
            settings.lastSharedMillis = nowMillis
            settings.ilakyaFailedMillis = 0
            result
        }

    /** Reads only the email file, without writing the summary (N21: the later morning run and app open). */
    suspend fun readEmailFile(tree: Uri, nowMillis: Long = System.currentTimeMillis()): IlakyaShareResult =
        withContext(Dispatchers.IO) {
            readIlakyaEmails(tree, nowMillis).also { runCatching { importFolderStatements(tree, nowMillis) } }
        }

    private suspend fun readIlakyaEmails(tree: Uri, nowMillis: Long): IlakyaShareResult {
        val (found, text) = SharedFolder.readFound(context, tree, EMAIL_FILE) ?: return IlakyaShareResult(0, 0)
        val file = IlakyaFiles.parseInbox(text, nowMillis)
        // P2 (1.1): the day's gold rates ride in the same file; the newest are kept on the phone.
        file.goldRates?.let { runCatching { keepGoldRates(it) } }
        // 1.2.0 (P16): units and prices for the investments; P6: the AI's answers, used after the spends below.
        runCatching { keepInvestments(file, nowMillis) }
        val database = database()
        val allIds = file.emails.map { it.id } + file.refunds.map { REFUND_ID + it.id } + file.bills.map { BILL_ID + it.id }
        val seen = allIds.chunked(500).flatMap { database.emails().seen(it) }.toSet()
        var matched = 0
        var added = 0
        var already = 0
        smsLock.withLock {
            database.withTransaction {
                val removed = removedEntries()
                for (e in file.emails.sortedBy { it.timeMillis }) {
                    if (e.id in seen) { already++; continue }
                    // 1.1.1 (T5): the email copy of an entry Don removed stays out.
                    if (com.inbakumar.finance.core.entries.RemovedEntries.covers(removed, null, e.amountPaise, e.timeMillis, e.last4)) {
                        database.emails().insert(EmailSeenEntity(e.id, nowMillis, null, EMAIL_REMOVED))
                        already++
                        continue
                    }
                    val window = 3 * 3_600_000L
                    val candidates = database.transactions()
                        .emailCandidates(e.amountPaise, SPEND_KINDS, e.timeMillis - window, e.timeMillis + window)
                        .map { MatchCandidate(it.id, it.timeMillis, it.amountPaise, it.accountLast4) }
                    when (val m = IlakyaFiles.matchOutcome(e, candidates)) {
                        is IlakyaFiles.EmailMatch.One -> {
                            val before = database.transactions().get(m.id)?.let(::fieldsJson)
                            database.transactions().addEmailDetails(m.id, e.merchant, IlakyaFiles.noteFor(e))
                            database.emails().insert(EmailSeenEntity(e.id, nowMillis, m.id, EMAIL_MATCHED, before))
                            matched++
                        }
                        else -> {
                            // Second audit Y8, Y9: a spend only the email reports waits on the Questions
                            // card and counts only after Don keeps it. When several spends could be it,
                            // it attaches to none and says so.
                            val twin = if (m is IlakyaFiles.EmailMatch.Several) " Same amount as ${m.count} spends already listed; keep it only if it is a separate spend." else ""
                            val newId = database.transactions().insert(
                                TransactionEntity(
                                    sourceRow = 0, timeMillis = e.timeMillis, amountPaise = e.amountPaise, currency = "INR",
                                    kind = TxnKind.EXPENSE.name, rawType = "EMAIL", bank = e.bank, accountLast4 = e.last4,
                                    merchant = e.merchant, note = (IlakyaFiles.noteFor(e) ?: "From email") + twin,
                                    category = null, referenceNo = null, fromSms = false, origin = ORIGIN_EMAIL, excluded = true,
                                ),
                            )
                            database.emails().insert(EmailSeenEntity(e.id, nowMillis, newId, EMAIL_PENDING))
                            added++
                        }
                    }
                }
                // Refunds (N17): a credit becomes a refund only when exactly one credit of the same
                // amount fits within 3 days and it isn't salary (second audit Y6). Otherwise the
                // refund waits on the Questions card, so a wrong guess never changes money in.
                for (r in file.refunds.sortedBy { it.timeMillis }) {
                    val key = REFUND_ID + r.id
                    if (key in seen) { already++; continue }
                    val window = 3L * 86_400_000L
                    val fits = database.transactions()
                        .emailCandidates(r.amountPaise, MONEY_IN_KINDS, r.timeMillis - window, r.timeMillis + window)
                    val usable = fits.filterNot { isSalaryRow(it) }
                    if (fits.size == 1 && usable.size == 1) {
                        val existing = usable.single()
                        val before = fieldsJson(existing)
                        database.transactions().setKind(existing.id, TxnKind.REFUND.name)
                        database.transactions().addEmailDetails(existing.id, r.merchant, "Refund, from email")
                        database.emails().insert(EmailSeenEntity(key, nowMillis, existing.id, EMAIL_MATCHED, before))
                        matched++
                    } else {
                        val twin = if (fits.isNotEmpty()) " Same amount as ${fits.size} money-in entries already listed; keep it only if it is a separate refund." else ""
                        val newId = database.transactions().insert(
                            TransactionEntity(
                                sourceRow = 0, timeMillis = r.timeMillis, amountPaise = r.amountPaise, currency = "INR",
                                kind = TxnKind.REFUND.name, rawType = "EMAIL", bank = null, accountLast4 = null,
                                merchant = r.merchant, note = "Refund, from email.$twin",
                                category = null, referenceNo = null, fromSms = false, origin = ORIGIN_EMAIL, excluded = true,
                            ),
                        )
                        database.emails().insert(EmailSeenEntity(key, nowMillis, newId, EMAIL_PENDING))
                        added++
                    }
                }
                // Bills (N17): each becomes a reminder, or updates the one with the same name.
                // What it was before is kept, so Undo can put it back (second audit Y4).
                for (b in file.bills) {
                    val key = BILL_ID + b.id
                    if (key in seen) { already++; continue }
                    val before = keepEmailBill(database, b, nowMillis) ?: continue
                    database.emails().insert(EmailSeenEntity(key, nowMillis, null, EMAIL_ADDED, before))
                    added++
                }
                closePaidBills(database, nowMillis)
            }
        }
        settings.emailImport = AppSettings.EmailImport(
            atMillis = nowMillis, fileMillis = found.modifiedMillis,
            matched = matched, added = added, skipped = file.skipped + already,
        )
        // 1.2.0: the AI's answers, money owed back that arrived, and the day's one investment alert.
        file.ai?.let { a -> runCatching { applyAiAnswers(a, nowMillis) } }
        runCatching { matchOwed(nowMillis) }
        if (file.prices.isNotEmpty() || file.allotments.isNotEmpty()) runCatching { investmentAlert(nowMillis) }
        return IlakyaShareResult(matched, added)
    }

    /**
     * A bill from the email feed (N17): kept like a card statement's bill, under its own name.
     * Returns what it was before as JSON ({"key", "bill": old bill or "new"}), or null when nothing changed.
     */
    private suspend fun keepEmailBill(database: FinanceDatabase, b: com.inbakumar.finance.core.ilakya.BillRecord, nowMillis: Long): String? {
        val key = "email-" + b.name.lowercase().replace(Regex("""[^a-z]+"""), "-").trim('-')
        val old = database.bills().allNow().firstOrNull { it.autoKey == key }
        if (old == null) {
            database.bills().insert(
                BillEntity(
                    autoKey = key, name = b.name, billType = if (b.name.lowercase().contains("card")) "CARD" else "BILL",
                    accountLast4 = null, amountPaise = b.amountPaise, intervalMonths = 1, dueDay = b.due.dayOfMonth,
                    nextDueEpochDay = b.due.toEpochDay(), lastPaidDueEpochDay = null, lastPaidAtMillis = null,
                    source = BILL_EMAIL, edited = false, active = true, updatedAtMillis = nowMillis,
                ),
            )
            return org.json.JSONObject().put("key", key).put("bill", "new").toString()
        } else if (!old.edited && (old.lastPaidDueEpochDay == null || old.lastPaidDueEpochDay < b.due.toEpochDay())) {
            database.bills().update(
                old.copy(amountPaise = b.amountPaise ?: old.amountPaise, dueDay = b.due.dayOfMonth, nextDueEpochDay = b.due.toEpochDay(), updatedAtMillis = nowMillis),
            )
            val was = org.json.JSONObject()
                .put("amountPaise", old.amountPaise ?: org.json.JSONObject.NULL)
                .put("dueDay", old.dueDay).put("nextDueEpochDay", old.nextDueEpochDay)
            return org.json.JSONObject().put("key", key).put("bill", was).toString()
        }
        return null
    }

    /** The fields an email read may change on a row, as JSON for Undo (second audit Y4). */
    private fun fieldsJson(t: TransactionEntity): String = org.json.JSONObject()
        .put("kind", t.kind)
        .put("merchant", t.merchant ?: org.json.JSONObject.NULL)
        .put("note", t.note ?: org.json.JSONObject.NULL)
        .toString()

    private fun isSalaryRow(t: TransactionEntity) =
        t.category?.contains("salary", true) == true || t.merchant?.contains("salary", true) == true

    /** Today's summary for Ilakya: totals and what's coming up. Names lose any digits on the way out. */
    private suspend fun dailySummary(nowMillis: Long): DailySummary {
        val database = database()
        val now = Instant.ofEpochMilli(nowMillis)
        val today = now.atZone(zone).toLocalDate()
        val month = FinMonth.of(today, Period.startDay)
        val (from, to) = monthRange(now, zone)
        val dayStart = { d: LocalDate -> d.atStartOfDay(zone).toInstant().toEpochMilli() }
        val spent = database.transactions().spendBetweenNow(SPEND_KINDS, from, to)
        val moneyIn = database.transactions().moneyInBetweenNow(MONEY_IN_KINDS, from, to, Period.salaryEarlyMillis)
        val yesterday = database.transactions().spendBetweenNow(SPEND_KINDS, dayStart(today.minusDays(1)), dayStart(today))
        val byCategory = database.transactions().spendByCategoryNow(SPEND_KINDS, from, to)
        val spentBy = byCategory.associate { it.category to it.totalPaise }
        val todayDay = today.toEpochDay()
        val bills = database.bills().allNow().oneEach()
            // A bill marked paid moves to its next due date, so these are the unpaid ones.
            .filter { it.active && it.nextDueEpochDay in todayDay..todayDay + 7 }
            .sortedBy { it.nextDueEpochDay }
            .map { SummaryBill(it.name, it.amountPaise, LocalDate.ofEpochDay(it.nextDueEpochDay)) }
        val weekAhead = nowMillis + 7L * 86_400_000L
        val subs = subscriptions(nowMillis).filter { it.nextMillis in nowMillis..weekAhead }.map {
            SummarySubscription(it.merchant, it.lastAmountPaise, Instant.ofEpochMilli(it.nextMillis).atZone(zone).toLocalDate(), it.priceUp)
        }
        val reminders = database.sms().leftoversSince(nowMillis - 7L * 86_400_000L).map {
            SummaryReminder(it.kind, it.bank, Instant.ofEpochMilli(it.receivedMillis).atZone(zone).toLocalDate())
        }
        return DailySummary(
            writtenAt = now,
            monthName = FinMonth.nameMonth(month, Period.startDay).let { it.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + it.year },
            moneyInPaise = moneyIn.totalPaise ?: 0,
            moneyOutPaise = spent.totalPaise ?: 0,
            spendCount = spent.count,
            yesterdaySpendPaise = yesterday.totalPaise ?: 0,
            topCategories = byCategory.sortedByDescending { it.totalPaise }.take(5).map { SummaryCategory(it.category, it.totalPaise) },
            budgets = database.budgets().allNow().map { SummaryBudget(it.category, it.monthlyPaise, spentBy[it.category] ?: 0) },
            billsDueSoon = bills,
            subscriptionsDueSoon = subs,
            reminders = reminders,
            // P6 (1.2.0): only when Don turned the AI bridge on in Settings.
            ai = if (settings.aiBridgeOn) runCatching { aiQuestions(nowMillis) }.getOrNull() else null,
        )
    }

    private val smsLock = Mutex()

    private companion object {
        const val CHUNK = 1_000

        /** Kinds an SMS of [kind] could already be held as (the other app names some kinds differently). */
        val MONEY_IN_SMS = setOf(TxnKind.INCOME, TxnKind.REFUND, TxnKind.CASHBACK)

        fun sameDirection(kind: TxnKind): List<String> = when (kind) {
            TxnKind.EXPENSE, TxnKind.WALLET_EXPENSE, TxnKind.ATM, TxnKind.CARD_PAYMENT, TxnKind.TRANSFER, TxnKind.BILL, TxnKind.OTHER,
            TxnKind.LOAN_EMI, TxnKind.INVESTED ->
                listOf(
                    TxnKind.EXPENSE, TxnKind.WALLET_EXPENSE, TxnKind.ATM, TxnKind.CARD_PAYMENT, TxnKind.TRANSFER, TxnKind.OTHER,
                    TxnKind.LOAN_EMI, TxnKind.INVESTED,
                )
            TxnKind.INCOME, TxnKind.REFUND, TxnKind.CASHBACK, TxnKind.WALLET_IN, TxnKind.WALLET_RECHARGE ->
                listOf(TxnKind.INCOME, TxnKind.REFUND, TxnKind.CASHBACK, TxnKind.WALLET_IN, TxnKind.WALLET_RECHARGE, TxnKind.TRANSFER, TxnKind.OTHER)
        }.map { it.name }

        /** Puts back the category Don chose for this spend before, if any. */
        fun TransactionEntity.withEdit(edits: Map<String, TransactionEditEntity>): TransactionEntity {
            if (edits.isEmpty()) return this
            val e = edits[spendKey(this)] ?: return this
            return copy(
                category = e.category ?: category,
                amountPaise = e.amountPaise ?: amountPaise,
                merchant = if (e.amountPaise != null || e.merchant != null) e.merchant else merchant,
                timeMillis = e.timeMillis ?: timeMillis,
                kind = e.kind ?: kind,
                regularityOwn = e.regularity ?: regularityOwn,
            )
        }

        /** "₹735.00 · *ab12@pty · 12 Dec 2026, 9:30 AM · EXPENSE": a row in words, before any change. */
        fun describeOriginal(t: TransactionEntity): String = listOfNotNull(
            com.inbakumar.finance.core.model.Money.format(t.amountPaise),
            t.merchant?.trim()?.ifEmpty { null },
            java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", java.util.Locale.ENGLISH)
                .format(Instant.ofEpochMilli(t.timeMillis).atZone(ZoneId.of("Asia/Kolkata"))),
            t.kind,
        ).joinToString(" · ")

        /** UTF-8 reader that drops a leading byte-order mark, which some exports add. */
        fun utf8Reader(stream: InputStream): BufferedReader {
            val reader = BufferedReader(InputStreamReader(stream, Charsets.UTF_8))
            reader.mark(1)
            if (reader.read() != 0xFEFF) reader.reset()
            return reader
        }
    }
}

/** One month in Aagaaru and in the backup file, and the entries behind the difference. */
/** The dashboard's figures (F23). */
data class Dashboard(
    val netWorth: com.inbakumar.finance.core.wealth.NetWorth,
    /** False until a balance, asset or loan is known, so the net worth line isn't a lonely zero. */
    val hasWealth: Boolean,
    val averageMonthSpendPaise: Long,
    val billFlags: List<com.inbakumar.finance.core.bills.PaidCheck.Flag>,
    val renewalsSoon: List<Pair<String, LocalDate>>,
    val savingsTargetPercent: Int,
    val savingsWarnPercent: Int,
    val policiesNotDecided: Int,
    /** UI1 (0.18.0): the card limits Don typed, added up; null when none is typed, so no use % is made up. */
    val cardLimitPaise: Long? = null,
    /** UI1 (0.18.0): net worth kept for last month, or null until there is one. */
    val netWorthLastMonthPaise: Long? = null,
    /** P2 (1.1): the gold rates used, with their date; null before the morning file gives any. */
    val goldRates: com.inbakumar.finance.core.wealth.GoldRates? = null,
    /** P3 (1.1): net worth on each day the app was opened (epoch day to paise), oldest first. */
    val netWorthDays: List<Pair<Long, Long>> = emptyList(),
    /** 1.1.1 (R13): a recent bank balance that Aagaaru's entries don't explain, by ₹1,000 or more. */
    val balanceWarning: BalanceGap? = null,
)

/** What Data health shows (F26). Times are null when the job never ran. */
data class DataHealth(
    val smsLastReadMillis: Long?,
    val emailImportMillis: Long?,
    val backupMillis: Long?,
    val backupCheck: com.inbakumar.finance.app.settings.AppSettings.BackupCheck?,
    val summaryMillis: Long?,
    val smsGaps: List<com.inbakumar.finance.core.health.SmsGaps.Gap>,
    val balanceGaps: List<BalanceGap>,
    /** How many accounts and cards have bank balances to check against. */
    val balanceAccounts: Int,
    val screenSecondsToday: Long,
    val screenSecondsWeek: Long,
    /** The newest changes to entries, newest first (T13). */
    val changes: List<com.inbakumar.finance.core.health.ChangeLog.Entry> = emptyList(),
    /** T11: the last cold starts to the first screen, in milliseconds, newest last. */
    val startupsMillis: List<Long> = emptyList(),
    /** 1.1.1: entries put right from their bank SMS, and whether Don undid them. */
    val moneyFixes: MoneyFixes.Log? = null,
    /** P6 (1.2.0): what Don's AI changed, newest last, and whether the bridge is on. */
    val aiChanges: List<com.inbakumar.finance.core.ilakya.AiBridge.Change> = emptyList(),
    val aiBridgeOn: Boolean = false,
)

/** A stretch where one account's bank balance moved differently from Aagaaru's entries (T25). */
data class BalanceGap(val last4: String, val card: Boolean, val gap: com.inbakumar.finance.core.health.BalanceCheck.Gap)

data class MonthComparison(
    val month: YearMonth,
    val aagaaruPaise: Long,
    val otherAppPaise: Long,
    /** Spends read from SMS or added by hand, which the backup file doesn't hold. */
    val onlyInAagaaru: List<TransactionEntity>,
    /** imported spends Don marked as the same as another entry, so Aagaaru counts them once. */
    val markedSame: List<TransactionEntity>,
    /** imported spends in categories Don keeps out of totals. */
    val notCounted: List<TransactionEntity>,
    /** In a compare-only check (F25): entries the other app's file holds that Aagaaru doesn't. */
    val onlyInOther: List<TransactionEntity> = emptyList(),
    /** In a compare-only check: entries found on both sides. */
    val paired: Int = 0,
) {
    val differencePaise: Long get() = aagaaruPaise - otherAppPaise

    /** What the three lists explain; the rest is edits Don made to amounts and types. */
    val explainedPaise: Long get() = onlyInAagaaru.sumOf { it.amountPaise } - markedSame.sumOf { it.amountPaise } - notCounted.sumOf { it.amountPaise }
}

private fun categoryOrUncategorised(raw: String?): String = raw?.trim()?.ifEmpty { null } ?: "Uncategorised"

/** 0.17.0: the files kept beside the database that a backup carries, so a restore brings them back. */
internal const val SHOP_PICTURES_FILE = "shop-pictures.json"
internal const val NET_WORTH_MONTHS_FILE = "net-worth-months.json"
/** 1.1: what the loan and investment rules changed, and the entries Don set himself. */
internal const val AUTO_KINDS_FILE = "auto-kinds.json"

/** 1.1.1 (R13): a bank balance off by this much or more from Aagaaru's entries shows on Home. */
internal const val BALANCE_WARNING_PAISE = 1_000L * 100

/** 1.1.1 (R5): the start of a debit card question's answer code: "DEBIT:<card>:<account or own>". */
internal const val DEBIT_PREFIX = "DEBIT:"

/** 1.3.0 (I4): the last statement and screenshot imports, for Undo and Add anyway. */
internal const val IMPORT_BATCHES_FILE = "import-batches.json"

/** 1.4.0: statement passwords stay on this phone only, so this file is never in SIDE_FILES (backups). */
internal const val STATEMENT_PASSWORDS_FILE = "statement-passwords.json"
internal const val CARD_STATEMENTS_FILE = "card-statements.json"

/** 1.2.0 (P16): the newest price per fund or stock, from the morning file. */
internal const val PRICES_FILE = "investment-prices.json"

/** 1.2.0 (P16): the investments' value and cost, one figure a day, for the value against invested chart. */
internal const val INVEST_DAYS_FILE = "investment-days.json"

/** 1.2.0 (P20): each stock's last zone, so only a change alerts. */
internal const val ZONES_FILE = "stock-zones.json"

/** 1.2.0 (P6): what Don's AI changed, with what each entry was before, for Undo. */
internal const val AI_LOG_FILE = "ai-changes.json"

/** 1.1.1: each SMS bill's last 6 amounts, for Bills (last bills, bill hike). */
internal const val BILL_HISTORY_FILE = "bill-history.json"

/** 1.1.1 (T4, T5): entries Don removed, kept whole for Undo and so the same money never comes back. */
internal const val REMOVED_ENTRIES_FILE = "removed-entries.json"

/** E3: the reason kept for an SMS skipped because Don said messages worded like it are not transactions. */
internal const val SKIPPED_BY_YOU = "you said not a transaction"

/** 1.1.1: the fixes made to entries saved before the money fixes, with what each was, for undo. */
internal const val MONEY_FIXES_FILE = "money-fixes.json"
/** 1.1: the day's gold rates from the morning file. */
internal const val GOLD_RATES_FILE = "gold-rates.json"
private const val NET_WORTH_DAYS_KEPT = 120L
/** 1.1: one net worth figure a day, for the trend line. */
internal const val NET_WORTH_DAYS_FILE = "net-worth-days.json"
/** 0.18.0: how many questions the inbox holds at once. */
internal const val INBOX_QUESTIONS = 30
private const val SHOP_PICTURE_PX = 128
internal val SIDE_FILES = setOf(
    "shop-names.json", SHOP_PICTURES_FILE, "taught-sms.json", "wealth.json", "balance-history.json",
    "change-log.json", "card-rules.json", "my-accounts.json", "my-cards.json", NET_WORTH_MONTHS_FILE,
    AUTO_KINDS_FILE, GOLD_RATES_FILE, NET_WORTH_DAYS_FILE, MONEY_FIXES_FILE, REMOVED_ENTRIES_FILE, BILL_HISTORY_FILE,
    PRICES_FILE, INVEST_DAYS_FILE, ZONES_FILE, AI_LOG_FILE, IMPORT_BATCHES_FILE, CARD_STATEMENTS_FILE,
)
