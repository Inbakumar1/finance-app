package com.inbakumar.finance.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.inbakumar.finance.app.FinanceApp
import com.inbakumar.finance.app.data.FinanceDatabase
import com.inbakumar.finance.app.bills.BillNotifier
import com.inbakumar.finance.app.budget.BudgetNotifier
import com.inbakumar.finance.app.data.BillEntity
import com.inbakumar.finance.app.data.BUDGET_MANUAL
import com.inbakumar.finance.app.data.BudgetProgress
import com.inbakumar.finance.app.data.DuplicatePairWithSpends
import com.inbakumar.finance.app.data.ImportEntity
import com.inbakumar.finance.app.data.SPEND_KINDS
import com.inbakumar.finance.app.data.TransactionEntity
import com.inbakumar.finance.app.data.monthRange
import com.inbakumar.finance.core.report.MonthReport
import java.time.Instant
import java.time.YearMonth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TodayState(
    val loading: Boolean = true,
    val transactionCount: Int = 0,
    val monthSpendCount: Int = 0,
    val monthSpendPaise: Long = 0,
    val recentSpends: List<TransactionEntity> = emptyList(),
    val lastImport: ImportEntity? = null,
    val pendingDuplicates: Int = 0,
    val nextBill: BillEntity? = null,
    val error: String? = null,
    /** This month against the usual pace, e.g. "₹3,200 less than your usual by the 18th". */
    val pace: Pace? = null,
)

/** [good] is true for less than usual, false for more, null for about usual. */
data class Pace(val text: String, val good: Boolean?)

/** One line on how this month is going against the usual for the same days; null without 3 months of history. */
fun paceOf(r: MonthReport): Pace? {
    if (r.isComplete || r.historyMonths < 3 || r.typicalTotalPaise <= 0) return null
    val diff = r.totalPaise - r.typicalTotalPaise
    val by = "by the " + ordinal(r.throughDay)
    return when {
        kotlin.math.abs(diff) * 50 < r.typicalTotalPaise -> Pace("About your usual $by", null)
        diff < 0 -> Pace("${rupeesWhole(-diff)} less than your usual $by", true)
        else -> Pace("${rupeesWhole(diff)} more than your usual $by", false)
    }
}

fun ordinal(n: Int): String = n.toString() + when {
    n % 100 in 11..13 -> "th"
    n % 10 == 1 -> "st"
    n % 10 == 2 -> "nd"
    n % 10 == 3 -> "rd"
    else -> "th"
}

data class BillsState(
    val bills: List<BillEntity> = emptyList(),
    val message: String? = null,
)

data class BudgetsState(
    val rows: List<BudgetProgress> = emptyList(),
    val working: Boolean = false,
    val message: String? = null,
)

data class ReviewState(
    val pending: List<DuplicatePairWithSpends> = emptyList(),
    val decided: List<DuplicatePairWithSpends> = emptyList(),
)

data class ReportState(
    val month: YearMonth? = null,
    val earliest: YearMonth? = null,
    val loading: Boolean = false,
    val report: MonthReport? = null,
    val error: String? = null,
)

sealed interface ImportUi {
    data object Idle : ImportUi
    data object Running : ImportUi
    data class Done(val summary: ImportEntity) : ImportUi
    data class Failed(val message: String, val details: String? = null) : ImportUi
}

@OptIn(ExperimentalCoroutinesApi::class)
class FinanceViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = (app as FinanceApp).repository
    private val crashLog = (app as FinanceApp).crashLog
    private val database = MutableStateFlow<FinanceDatabase?>(null)
    private val openError = MutableStateFlow<String?>(null)

    private val pace = MutableStateFlow<Pace?>(null)
    private val _importUi = MutableStateFlow<ImportUi>(ImportUi.Idle)
    val importUi: StateFlow<ImportUi> = _importUi.asStateFlow()

    val today: StateFlow<TodayState> = combine(database, openError) { db, error -> db to error }
        .flatMapLatest { (db, error) ->
            when {
                error != null -> flowOf(TodayState(loading = false, error = error))
                db == null -> flowOf(TodayState())
                else -> {
                    val (from, to) = monthRange(Instant.now(), repository.zone)
                    combine(
                        db.transactions().count(),
                        db.transactions().spendBetween(SPEND_KINDS, from, to),
                        db.transactions().recentSpends(SPEND_KINDS, RECENT_LIMIT),
                        db.imports().latest(),
                        db.duplicates().pendingCount(),
                    ) { count, month, recent, latest, pendingDuplicates ->
                        TodayState(
                            loading = false,
                            transactionCount = count,
                            monthSpendCount = month.count,
                            monthSpendPaise = month.totalPaise ?: 0,
                            recentSpends = recent,
                            lastImport = latest,
                            pendingDuplicates = pendingDuplicates,
                        )
                    }.combine(db.bills().next()) { state, next -> state.copy(nextBill = next) }
                }
            }
        }
        .combine(pace) { state, p -> state.copy(pace = p) }
        .orOnError(TodayState(loading = false, error = "This screen could not be loaded."), "Today screen")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayState())

    val review: StateFlow<ReviewState> = database
        .flatMapLatest { db ->
            if (db == null) flowOf(ReviewState())
            else combine(db.duplicates().pending(), db.duplicates().recentlyDecided(DECIDED_LIMIT)) { p, d ->
                ReviewState(pending = p, decided = d)
            }
        }
        .orOnError(ReviewState(), "Review screen")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReviewState())

    fun decide(pairId: Long, sameSpend: Boolean) {
        viewModelScope.launch {
            runCatching { repository.decideDuplicate(pairId, sameSpend) }.onFailure { crashLog.record("Duplicate call not saved", it) }
            checkBudgets()
        }
    }

    fun undo(pairId: Long) {
        viewModelScope.launch {
            runCatching { repository.undoDuplicate(pairId) }.onFailure { crashLog.record("Duplicate undo not saved", it) }
            checkBudgets()
        }
    }

    private val budgetWork = MutableStateFlow(false to (null as String?))

    val budgets: StateFlow<BudgetsState> = database
        .flatMapLatest { db ->
            if (db == null) {
                flowOf(emptyList<BudgetProgress>())
            } else {
                val (from, to) = monthRange(Instant.now(), repository.zone)
                combine(db.budgets().all(), db.transactions().spendByCategory(SPEND_KINDS, from, to)) { budgets, spent ->
                    val byCategory = spent.associate { it.category to it.totalPaise }
                    budgets.map {
                        BudgetProgress(it.category, it.monthlyPaise, byCategory[it.category] ?: 0, it.source == BUDGET_MANUAL)
                    }
                }
            }
        }
        .combine(budgetWork) { rows, (working, message) -> BudgetsState(rows, working, message) }
        .orOnError(BudgetsState(message = "Budgets could not be loaded."), "Budgets screen")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BudgetsState())

    fun suggestBudgets() = runBudgetWork {
        val n = repository.suggestBudgets()
        if (n == 0) "Not enough history yet: a category needs spends in at least 3 of the last 6 months."
        else "Set $n budgets from your last 6 months. Any you edited were kept."
    }

    fun setBudget(category: String, rupees: Long) = runBudgetWork {
        repository.setBudget(category, rupees * 100)
        null
    }

    fun removeBudget(category: String) = runBudgetWork {
        repository.removeBudget(category)
        null
    }

    /** Called after anything that can move a budget or a bill, and when the app opens. */
    fun checkBudgets() {
        viewModelScope.launch {
            pace.value = runCatching { paceOf(repository.monthReport(YearMonth.now(repository.zone))) }
                .onFailure { crashLog.record("Today pace not worked out", it) }
                .getOrNull()
            // A notification that cannot be posted must never close the app.
            runCatching { BudgetNotifier.post(getApplication<Application>(), repository.newBudgetAlerts()) }
                .onFailure { crashLog.record("Budget alert not posted", it) }
            runCatching { BillNotifier.post(getApplication<Application>(), repository.newBillReminders(), repository.zone) }
                .onFailure { crashLog.record("Bill reminder not posted", it) }
        }
    }

    private fun runBudgetWork(block: suspend () -> String?) {
        if (budgetWork.value.first) return
        budgetWork.value = true to null
        viewModelScope.launch {
            val message = runCatching { block() }.getOrElse { it.message ?: "That didn't work." }
            budgetWork.value = false to message
            checkBudgets()
        }
    }

    private val billMessage = MutableStateFlow<String?>(null)

    val bills: StateFlow<BillsState> = database
        .flatMapLatest { db -> if (db == null) flowOf(emptyList<BillEntity>()) else db.bills().all() }
        .combine(billMessage) { rows, message -> BillsState(rows, message) }
        .orOnError(BillsState(message = "Bills could not be loaded."), "Bills screen")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BillsState())

    fun markBillPaid(id: Long) = billWork { repository.markBillPaid(id) }
    fun undoBillPaid(id: Long) = billWork { repository.undoBillPaid(id) }
    fun stopBill(id: Long) = billWork { repository.stopBill(id) }
    fun resumeBill(id: Long) = billWork { repository.resumeBill(id) }

    /** [rupees] null means the amount is unknown. */
    fun saveBill(id: Long?, name: String, rupees: Long?, dueDay: Int, intervalMonths: Int) =
        billWork { repository.saveBill(id, name, rupees?.times(100), dueDay, intervalMonths) }

    private fun billWork(block: suspend () -> Unit) {
        viewModelScope.launch {
            billMessage.value = runCatching { block() }.fold({ null }, { it.message ?: "That didn't work." })
            checkBudgets()
        }
    }

    private val _report = MutableStateFlow(ReportState())
    val report: StateFlow<ReportState> = _report.asStateFlow()
    private var reportJob: Job? = null

    /**
     * Builds the report for [month], or for last month when none is picked yet. Called when the
     * Report tab opens, so it always reflects the latest import and duplicate decisions.
     */
    fun loadReport(month: YearMonth? = _report.value.month) {
        val current = YearMonth.now(repository.zone)
        val target = (month ?: current.minusMonths(1)).let { if (it.isAfter(current)) current else it }
        _report.value = _report.value.copy(month = target, loading = true, error = null)
        reportJob?.cancel()
        reportJob = viewModelScope.launch {
            runCatching { repository.oldestSpendMonth() to repository.monthReport(target) }
                .onSuccess { (earliest, r) -> _report.value = ReportState(target, earliest, false, r, null) }
                .onFailure {
                    if (it is CancellationException) throw it // a newer month was picked
                    _report.value = _report.value.copy(loading = false, error = "The report could not be made.")
                }
        }
    }

    init {
        viewModelScope.launch {
            runCatching { repository.database() }
                .onSuccess { database.value = it; checkBudgets() }
                .onFailure { openError.value = "The secure database could not be opened." }
        }
    }

    fun importBackupCsv(uri: Uri) {
        if (_importUi.value == ImportUi.Running) return
        _importUi.value = ImportUi.Running
        viewModelScope.launch {
            runCatching { repository.importBackupCsv(uri) }
                .onSuccess { _importUi.value = ImportUi.Done(it); checkBudgets() }
                .onFailure { importFailed(it) }
        }
    }

    /** The phone could not open a file picker, or the import failed: say so instead of closing. */
    fun importFailed(error: Throwable) {
        crashLog.record("Import stopped", error)
        _importUi.value = ImportUi.Failed(
            // Our own importer messages are short and hold no data ("Not a supported backup file").
            message = when (error) {
                is OutOfMemoryError -> "The phone ran out of memory reading the backup."
                is SecurityException -> "The app was not allowed to read that file. Try picking it again from Files or Drive."
                is IllegalArgumentException, is IllegalStateException -> error.message ?: "The backup could not be read."
                else -> "The backup could not be read."
            },
            details = crashLog.pendingReport(),
        )
    }

    /** A database error on one screen shows a message there instead of closing the app. */
    private fun <T> Flow<T>.orOnError(fallback: T, where: String): Flow<T> = catch {
        crashLog.record("$where error", it)
        emit(fallback)
    }

    private companion object {
        const val RECENT_LIMIT = 15
        const val DECIDED_LIMIT = 10
    }
}
