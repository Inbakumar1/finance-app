package com.inbakumar.finance.app.ui

import androidx.compose.ui.graphics.asImageBitmap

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
import com.inbakumar.finance.app.data.AccountSummary
import com.inbakumar.finance.app.data.BudgetProgress
import com.inbakumar.finance.app.data.CategoryEntity
import com.inbakumar.finance.app.data.DuplicatePairWithSpends
import com.inbakumar.finance.app.data.ImportEntity
import com.inbakumar.finance.app.data.SPEND_KINDS
import com.inbakumar.finance.app.data.MONEY_IN_KINDS
import com.inbakumar.finance.app.data.oneEach
import com.inbakumar.finance.app.data.LOAN_KINDS
import com.inbakumar.finance.app.data.INVESTED_KINDS
import com.inbakumar.finance.app.ilakya.SharedFolder
import com.inbakumar.finance.app.settings.AppSettings
import com.inbakumar.finance.core.insights.Subscription
import com.inbakumar.finance.core.rewards.BestCard
import com.inbakumar.finance.core.rewards.CardPick
import com.inbakumar.finance.core.rewards.Place
import com.inbakumar.finance.core.rewards.RewardRuleBook
import com.inbakumar.finance.app.data.SmsSeenEntity
import com.inbakumar.finance.app.sms.SmsInbox
import com.inbakumar.finance.app.data.TransactionEntity
import com.inbakumar.finance.app.data.monthRange
import com.inbakumar.finance.app.data.Period
import com.inbakumar.finance.app.data.REGULARITY_EXCEPTIONAL
import com.inbakumar.finance.app.data.REGULARITY_REGULAR
import com.inbakumar.finance.app.data.REGULARITY_UNCLASSIFIED
import com.inbakumar.finance.core.classify.Regularity
import com.inbakumar.finance.core.classify.RegularitySplit
import com.inbakumar.finance.core.insights.Insights
import com.inbakumar.finance.core.insights.MonthTotal
import com.inbakumar.finance.core.insights.Slice
import com.inbakumar.finance.core.report.MonthReport
import java.time.LocalDate
import java.time.ZoneId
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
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

/** A spend's category as budgets and charts name it. */
fun categoryName(raw: String?): String = raw?.trim()?.ifEmpty { null } ?: "Uncategorised"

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
    /** Part payments found for unpaid bills (#99): bill id to paise paid toward the current due date. */
    val paidSoFar: Map<Long, Long> = emptyMap(),
    /** 1.1.1: each SMS bill's last amounts by its auto key, oldest first (last 6 bills, bill hike). */
    val history: Map<String, List<com.inbakumar.finance.core.bills.BillHistory.Point>> = emptyMap(),
)

data class BudgetsState(
    val rows: List<BudgetProgress> = emptyList(),
    val working: Boolean = false,
    val message: String? = null,
    /** Don's one fixed monthly budget for this month, or null when he hasn't set one. */
    val monthlyBudgetPaise: Long? = null,
    /** Counted spends this month, what the fixed budget is measured against. */
    val monthSpendPaise: Long = 0,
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

/** One category budget on Home, with what is still safe to spend per day. */
data class BudgetLine(val progress: BudgetProgress, val safePerDayPaise: Long)

/**
 * Home: Expenses (month total against the average, 6-month trend),
 * Budgets (safe to spend per day), Latest transactions, Cash and Accounts, Bills.
 */
data class HomeState(
    val loading: Boolean = true,
    val error: String? = null,
    val transactionCount: Int = 0,
    val month: YearMonth = YearMonth.now(ZoneId.of("Asia/Kolkata")),
    val monthSpendPaise: Long = 0,
    val monthSpendCount: Int = 0,
    val averagePaise: Long = 0,
    val percentOfAverage: Int? = null,
    val trend: List<MonthTotal> = emptyList(),
    val pace: Pace? = null,
    val budgetTotalPaise: Long = 0,
    val safePerDayPaise: Long = 0,
    val budgets: List<BudgetLine> = emptyList(),
    val latest: List<TransactionEntity> = emptyList(),
    val accountCount: Int = 0,
    val cashSpendPaise: Long = 0,
    val bills: List<BillEntity> = emptyList(),
    val unpaidBills: Int = 0,
    /** Unpaid bills overdue or due within 5 days: the number on the bell. */
    val billsDueSoon: Int = 0,
    /** R11 (1.1.1): part payments toward bills' current due dates, so Dues shows what is still unpaid. */
    val paidSoFar: Map<Long, Long> = emptyMap(),
    val pendingDuplicates: Int = 0,
    val lastImport: ImportEntity? = null,
    /** Salary, refunds and cashback this month, for the Aagaaru meter. */
    val moneyInPaise: Long = 0,
    /** 1.1 (P8): loan EMIs paid this month: money out, never a spend. */
    val loanEmiPaise: Long = 0,
    /** 1.1 (P16a): money invested this month (SIPs, funds, PPF, NPS): money out that is kept. */
    val investedPaise: Long = 0,
    /** C1: what's safe to spend this month after bills, with the month-end forecast; null with nothing to measure against. */
    val safe: com.inbakumar.finance.core.insights.SafeToSpend.Result? = null,
    /** C1: unpaid bills due from today to the month's end, for the bill calendar. */
    val monthBills: List<BillEntity> = emptyList(),
    /** Money in and money out for each week of this month, for the meter's strip (#98). */
    val weeks: List<Pair<Long, Long>> = emptyList(),
    /** Don's one fixed monthly budget for this month, or null when he hasn't set one. */
    val monthlyBudgetPaise: Long? = null,
    /** This month split into Regular, Exceptional and Unclassified. */
    val split: RegularitySplit? = null,
    /** Things that quietly stopped working: SMS reading, Ilakya sharing, backup. */
    val health: List<HealthIssue> = emptyList(),
    /** "25 Dec – 24 Jan" when the month doesn't start on the 1st. */
    val periodLabel: String? = null,
    /** Refunds that came in this month, shown against spending on the Regular/Exceptional card. */
    val refundsPaise: Long = 0,
    /** T16: the month's spend and money in are shown after refunds. */
    val netOfRefunds: Boolean = false,
    /** This month in a few lines: budget, projection, top category, one-offs, last month (item 21). */
    val insights: List<com.inbakumar.finance.core.insights.InsightLine> = emptyList(),
    /** The month's biggest category, which its insight line opens (#89). */
    val insightCategory: String? = null,
)

/** One problem the health banner shows, with the screen that fixes it. */
data class HealthIssue(val text: String, val fixRoute: String)

/** One category's share of a month, for the bar list and the donut. */
data class CategoryShare(val category: String, val totalPaise: Long, val percent: Int)

data class ExpensesState(
    val loading: Boolean = true,
    val month: YearMonth = YearMonth.now(ZoneId.of("Asia/Kolkata")),
    val totalPaise: Long = 0,
    val count: Int = 0,
    val slices: List<Slice> = emptyList(),
    val shares: List<CategoryShare> = emptyList(),
    val trend: List<MonthTotal> = emptyList(),
    val averagePaise: Long = 0,
    /** Each month of the last year by class, with that month's budget (item 18). Oldest first. */
    val splits: List<MonthSplit> = emptyList(),
)

/** One month on the combination chart: Regular, Exceptional and Unclassified, and the budget then. */
/** Months on the combination chart: this one and the 11 before it. */
const val SPLIT_MONTHS = 24

data class MonthSplit(
    val month: YearMonth,
    val regularPaise: Long,
    val exceptionalPaise: Long,
    val unclassifiedPaise: Long,
    val budgetPaise: Long?,
) {
    val totalPaise: Long get() = regularPaise + exceptionalPaise + unclassifiedPaise
}

data class CategoryDetailState(
    val category: String? = null,
    val month: YearMonth = YearMonth.now(ZoneId.of("Asia/Kolkata")),
    /** Categories with spends this month, biggest first: the strip across the top. */
    val strip: List<String> = emptyList(),
    val rows: List<TransactionEntity> = emptyList(),
    val totalPaise: Long = 0,
    val trend: List<MonthTotal> = emptyList(),
    val averagePaise: Long = 0,
    val allTimePaise: Long = 0,
)

/** The quick time filters above the transaction list, as in the concept. */
enum class QuickFilter(val label: String) { ALL("All"), TODAY("Today"), YESTERDAY("Yesterday"), WEEK("This week") }

/** The filter button's choice: which kinds of entry the list shows. */
enum class KindFilter(val label: String) { ALL("Everything"), SPENDS("Spends"), MONEY_IN("Money in"), OTHER("Transfers and others") }

data class TransactionsState(
    val loading: Boolean = true,
    val month: YearMonth = YearMonth.now(ZoneId.of("Asia/Kolkata")),
    val query: String = "",
    val rows: List<TransactionEntity> = emptyList(),
    val spendPaise: Long = 0,
    val quick: QuickFilter = QuickFilter.ALL,
    val kinds: KindFilter = KindFilter.ALL,
    val filters: SearchFilters = SearchFilters(),
    /** Each listed spend's Regular/Exceptional class, by row id. */
    val regularity: Map<Long, Regularity> = emptyMap(),
    /** The search returned as many rows as it keeps: there may be more. */
    val hitLimit: Boolean = false,
    /** UI2 (0.18.0): the spends counted in [spendPaise], so each day's figure adds up to it. */
    val countedSpendIds: Set<Long> = emptySet(),
    /** UI2 (0.18.0): salary, refunds and cashback among the listed rows; transfers and card bills stay out. */
    val moneyInPaise: Long = 0,
    /** V9 (1.1): last month's spends up to the same day; null when searching or for a quick range. */
    val lastMonthSpendPaise: Long? = null,
    /** T3 (1.1.1): each category's Regular or Exceptional class, for the sheet to say where a spend's class comes from. */
    val categoryClass: Map<String, Regularity> = emptyMap(),
)

/**
 * The filter sheet's choices. Any of them searches all of Don's history instead of one month.
 * Dates are whole days, both included.
 */
data class SearchFilters(
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    val last4: String? = null,
    val category: String? = null,
    val minRupees: Long? = null,
    val maxRupees: Long? = null,
) {
    val active: Boolean get() = from != null || to != null || last4 != null || category != null || minRupees != null || maxRupees != null
    val count: Int get() = listOf(from != null || to != null, last4 != null, category != null, minRupees != null || maxRupees != null).count { it }
}

/** One entry from the Add transaction screen, ready to save. */
data class NewEntry(
    val typeLabel: String,
    val kind: String,
    val amountPaise: Long,
    val merchant: String,
    val category: String,
    val bank: String,
    val last4: String?,
    val note: String,
    val timeMillis: Long,
)

data class CategoriesState(val rows: List<CategoryEntity> = emptyList())

/** Money in for one month (S35): salary and other income, refunds and cashback, with 6 months of totals. */
data class MyAiState(
    val on: Boolean = false,
    val app: com.inbakumar.finance.core.ai.AiShare.App = com.inbakumar.finance.core.ai.AiShare.App.CHATGPT,
    val automation: Boolean = false,
)

data class MoneyInState(
    val loading: Boolean = true,
    val month: YearMonth = YearMonth.now(ZoneId.of("Asia/Kolkata")),
    val rows: List<TransactionEntity> = emptyList(),
    /** "Income", "Refunds", "Cashback" with their totals, biggest first. */
    val groups: List<Pair<String, Long>> = emptyList(),
    val totalPaise: Long = 0,
    val trend: List<MonthTotal> = emptyList(),
    /** #120: credits left out of money in this month as Don's own transfers, so none vanish silently. */
    val leftOutCount: Int = 0,
    val leftOutPaise: Long = 0,
)

/** Which money-in group a row belongs to on the money-in screen. */
fun moneyInGroup(t: TransactionEntity): String = when (t.kind) {
    "REFUND" -> "Refunds"
    "CASHBACK" -> "Cashback"
    else -> if (t.category?.contains("salary", ignoreCase = true) == true || t.merchant?.contains("salary", ignoreCase = true) == true) "Salary" else "Income"
}

data class AccountsState(
    val rows: List<AccountSummary> = emptyList(),
    /** The newest balance or available limit per account or card, from bank SMS (sheet row 23). */
    val balances: Map<String, com.inbakumar.finance.app.data.AccountBalanceEntity> = emptyMap(),
    /** Pocket vs credit this month (#87), null with no accounts. */
    val pocket: com.inbakumar.finance.core.accounts.PocketCredit.Result? = null,
    /** Last 4 digits of the accounts that are credit cards. */
    val cards: Set<String> = emptySet(),
    /** Accounts Don set up or changed himself (#115 to #117). */
    val mine: com.inbakumar.finance.core.accounts.MyAccounts = com.inbakumar.finance.core.accounts.MyAccounts(),
    /** Card bills by last 4 digits, for each card's due (#113). */
    val cardBills: Map<String, com.inbakumar.finance.app.data.BillEntity> = emptyMap(),
    /** Cash and wallet amounts by account id (#116). */
    val inHand: Map<String, Long> = emptyMap(),
)

/** The five inputs of the Accounts screen, gathered before the work that needs suspending. */
data class AccountsInputs(
    val rows: List<AccountSummary>,
    val balances: List<com.inbakumar.finance.app.data.AccountBalanceEntity>,
    val links: List<com.inbakumar.finance.app.data.CardLinkEntity>,
    val bills: List<com.inbakumar.finance.app.data.BillEntity>,
    val inOut: Pair<Long, Long>,
)

/** Bank SMS reading: whether it's allowed, what it has done, and SMS it couldn't read. */
data class SmsState(
    val canRead: Boolean = false,
    val reading: Boolean = false,
    val added: Int = 0,
    val duplicates: Int = 0,
    val lastReadMillis: Long? = null,
    val notUnderstood: List<SmsSeenEntity> = emptyList(),
    /** OTPs, offers, bill reminders and other bank SMS that aren't money. */
    val ignored: Int = 0,
    /** What the last read with newer rules brought back from earlier skipped SMS (#130). */
    val reread: AppSettings.Reread? = null,
    /** E3 (1.1.1): bank SMS skipped on purpose lately, each with its reason only. */
    val skipped: List<SmsSeenEntity> = emptyList(),
)

/** Best card to use: where Don is paying, how much, and his cards ranked for it. */
data class BestCardState(
    val place: Place = BestCard.places.first(),
    val amountRupees: Long = 1_000,
    val shop: String = "",
    val picks: List<CardPick> = emptyList(),
    val rulesDate: String = "",
    val error: String? = null,
    /** True when Don hasn't added his card rules file on this phone yet. */
    val needsRules: Boolean = false,
    /** Each card's link to an account and its statement day (sheet rows 10 and 11). */
    val links: Map<String, com.inbakumar.finance.app.data.CardLinkEntity> = emptyMap(),
    /** Linked cards' milestones this cycle and fee waiver this year (sheet row 12). */
    val progress: Map<String, com.inbakumar.finance.core.rewards.CardProgress> = emptyMap(),
    /** Card and account digits the user's entries name, to link a card to. */
    val accountDigits: List<String> = emptyList(),
    /** The cards picked by name or typed in (#90). */
    val myCards: com.inbakumar.finance.core.rewards.MyCards = com.inbakumar.finance.core.rewards.MyCards(),
)

data class SubscriptionsState(
    val loading: Boolean = true,
    val rows: List<Subscription> = emptyList(),
    val error: String? = null,
)

/** Settings: screenshots, and the folder shared with Ilakya. */
data class SettingsState(
    /** Second audit Y13: where the database key is kept, or null until known. */
    val keyStorage: String? = null,
    val allowScreenshots: Boolean = true,
    val hideAmounts: Boolean = false,
    val theme: String = AppSettings.THEME_SYSTEM,
    /** One of the four colour themes. */
    val palette: String = "emerald",
    /** Tamil decoration: "subtle" or "minimal". */
    val decoration: String = "subtle",
    val fadeNonSpend: Boolean = false,
    /** T16: month totals after refunds (off while the old app still runs). */
    val netOfRefunds: Boolean = false,
    /** P6 (1.2.0): the daily summary asks Don's AI; its sure answers are used, each with Undo. */
    val aiBridgeOn: Boolean = false,
    /** S2 (1.1.1): whether Don answered the one question about another expense app. */
    val oldAppAnswered: Boolean = false,
    val appLockOn: Boolean = true,
    val widgetShowsAmounts: Boolean = false,
    /** The on-phone welcome (#101) still waits to be shown. */
    val welcomeDone: Boolean = true,
    val ownerName: String = "",
    val backupFolderName: String? = null,
    val backupPasswordSet: Boolean = false,
    val lastBackupMillis: Long = 0,
    val lastBackupBytes: Long = 0,
    /** A backup or restore is running. */
    val backupWorking: Boolean = false,
    /** A backup file was picked and waits for its password. */
    val restoreAsksPassword: Boolean = false,
    /** A backup was opened: what it holds, waiting for Don to confirm the restore. */
    val restoreReady: com.inbakumar.finance.app.datasafety.BackupFile.Summary? = null,
    /** F24: the picked backup is only being checked: it is opened and counted, never restored. */
    val restoreCheckOnly: Boolean = false,
    val backupMessage: String? = null,
    val folderName: String? = null,
    val sharing: Boolean = false,
    val lastSharedMillis: Long = 0,
    /** The last email file read (N19), or null. */
    val emailImport: com.inbakumar.finance.app.settings.AppSettings.EmailImport? = null,
    val monthStartDay: Int = 1,
    val salaryEarlyDays: Int = 0,
    val averageMonths: Int = 6,
    val cashIsSpend: Boolean = false,
    val setupDismissed: Boolean = false,
    /** Payees Don marked as his own or family's accounts. */
    val ownPayees: List<com.inbakumar.finance.app.data.PayeeRuleEntity> = emptyList(),
    /** Shops with a Regular or Exceptional rule. */
    val shopRules: List<com.inbakumar.finance.app.data.ClassRuleEntity> = emptyList(),
    /** E4 (1.1.1): shops with Don's "always this category" rule. */
    val shopCategories: List<com.inbakumar.finance.app.data.CategoryRuleEntity> = emptyList(),
)

/** The app comparison screen: each month in both apps, and the month Don opened. */
data class ComparisonState(
    val loading: Boolean = true,
    val months: List<com.inbakumar.finance.app.data.MonthComparison> = emptyList(),
    val selected: YearMonth? = null,
    val hasOtherApp: Boolean = true,
    val error: String? = null,
    /** F25: the months come from a file Don picked for a compare-only check, not from an import. */
    val fromFile: Boolean = false,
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

    /** Ticks when a counting setting changes (month start, average, cash), so every total is worked out again. */
    private val periodTick = MutableStateFlow(0)
    private val dbFlow: Flow<FinanceDatabase?> = combine(database, periodTick) { d, _ -> d }

    private val pace = MutableStateFlow<Pace?>(null)
    private val _importUi = MutableStateFlow<ImportUi>(ImportUi.Idle)
    val importUi: StateFlow<ImportUi> = _importUi.asStateFlow()

    val today: StateFlow<TodayState> = combine(dbFlow, openError) { db, error -> db to error }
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
                    }.combine(db.bills().all()) { state, all ->
                        state.copy(nextBill = all.oneEach().filter { it.active }.minByOrNull { it.nextDueEpochDay })
                    }
                }
            }
        }
        .combine(pace) { state, p -> state.copy(pace = p) }
        .orOnError(TodayState(loading = false, error = "This screen could not be loaded."), "Today screen")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayState())

    val review: StateFlow<ReviewState> = dbFlow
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

    val budgets: StateFlow<BudgetsState> = dbFlow
        .flatMapLatest { db ->
            if (db == null) {
                flowOf(BudgetsState())
            } else {
                val (from, to) = monthRange(Instant.now(), repository.zone)
                combine(
                    db.budgets().all(),
                    db.transactions().spendByCategory(SPEND_KINDS, from, to),
                    db.budgets().monthlyChanges(),
                    db.transactions().spendBetween(SPEND_KINDS, from, to),
                ) { budgets, spent, monthly, total ->
                    val byCategory = spent.associate { it.category to it.totalPaise }
                    BudgetsState(
                        rows = budgets.map {
                            BudgetProgress(it.category, it.monthlyPaise, byCategory[it.category] ?: 0, it.source == BUDGET_MANUAL)
                        }.sortedByDescending { it.spentPaise * 1_000 / maxOf(it.budgetPaise, 1) },
                        monthlyBudgetPaise = monthlyBudgetFor(monthly, repository.thisMonth()),
                        monthSpendPaise = total.totalPaise ?: 0,
                    )
                }
            }
        }
        .combine(budgetWork) { state, (working, message) -> state.copy(working = working, message = message) }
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

    /** Sets the fixed monthly budget from this month on; 0 removes it from this month on. */
    fun setMonthlyBudget(rupees: Long) = dataWork(if (rupees > 0) "Monthly budget saved" else "Monthly budget removed") {
        repository.setMonthlyBudget(rupees * 100, repository.thisMonth())
    }

    private fun monthlyBudgetFor(rows: List<com.inbakumar.finance.app.data.MonthlyBudgetEntity>, month: YearMonth): Long? =
        com.inbakumar.finance.core.budget.MonthlyBudget.forMonth(
            rows.mapNotNull { r ->
                runCatching { YearMonth.parse(r.fromMonth) }.getOrNull()?.let {
                    com.inbakumar.finance.core.budget.MonthlyBudget.Change(it, r.amountPaise)
                }
            },
            month,
        )

    fun removeBudget(category: String) = runBudgetWork {
        repository.removeBudget(category)
        null
    }

    /** Called after anything that can move a budget or a bill, and when the app opens. */
    fun checkBudgets() {
        viewModelScope.launch {
            pace.value = runCatching { paceOf(repository.monthReport(repository.thisMonth())) }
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

    val bills: StateFlow<BillsState> = dbFlow
        .flatMapLatest { db -> if (db == null) flowOf(emptyList<BillEntity>()) else db.bills().all() }
        .map { it.oneEach() }
        .combine(billMessage) { rows, message -> BillsState(rows, message) }
        .combine(repository.billPaidSoFar) { state, paid -> state.copy(paidSoFar = paid, history = repository.billHistory()) }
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
        val current = repository.thisMonth()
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


    // ---- Home, Expenses, Transactions, Categories, Accounts  ----

    /** A short message for the bottom of the screen, such as "Saved" or why something didn't save. */
    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()
    fun noticeShown() { _notice.value = null }

    /** A short line for the snackbar. */
    fun notice(text: String) { _notice.value = text }

    /** 1.1.1: a change the snackbar offers to undo. */
    data class Undoable(val message: String, val undo: () -> Unit)
    private val _undoable = MutableStateFlow<Undoable?>(null)
    val undoable: StateFlow<Undoable?> = _undoable.asStateFlow()
    fun undoableShown() { _undoable.value = null }

    /**
     * T5: removes any entry, whatever added it, with Undo; it never comes back from an SMS, the email file or a
     * backup import. T4 ([notTransaction]): also skips messages worded like its SMS from now on.
     */
    fun removeEntry(t: TransactionEntity, notTransaction: Boolean = false) {
        viewModelScope.launch {
            runCatching {
                val body = if (notTransaction) {
                    repository.smsIdFor(t.id)?.let { com.inbakumar.finance.app.sms.SmsInbox.byId(getApplication(), it)?.body }
                        ?: error("The bank SMS behind this entry is no longer on the phone, so only this entry can be removed.")
                } else null
                repository.removeEntry(t.id, body)
            }.onSuccess { key ->
                if (key != null) {
                    _undoable.value = Undoable(if (notTransaction) "Removed. Messages like it are skipped from now on." else "Entry removed") {
                        viewModelScope.launch { runCatching { repository.restoreEntry(key) }.onSuccess { _notice.value = "Brought back" } }
                    }
                }
            }.onFailure {
                if (it is CancellationException) throw it
                crashLog.record("Remove failed", it)
                _notice.value = it.message?.takeIf { m -> m.length < 160 } ?: "That didn't save."
            }
        }
    }

    /** Data health's list of removed entries, newest first. */
    fun removedEntries(): List<com.inbakumar.finance.core.entries.RemovedEntries.Entry> = repository.removedEntries().asReversed()

    fun restoreEntry(key: String) = dataWork("Brought back") { repository.restoreEntry(key); loadDataHealth() }

    /** X6: removes the spends the last email file added. */
    fun undoLastEmailImport() {
        viewModelScope.launch {
            runCatching { repository.undoLastEmailImport() }
                .onSuccess { n ->
                    appSettings.emailImport?.let { e ->
                        appSettings.emailImport = e.copy(added = 0, matched = 0)
                        _settings.value = _settings.value.copy(emailImport = appSettings.emailImport)
                    }
                    notice(if (n == 0) "Nothing to undo." else "Put back $n changes the last email read made: entries it added, names and refunds it set, and bills. They won't come back.")
                }
                .onFailure {
                    if (it is CancellationException) throw it
                    crashLog.record("Email undo stopped", it)
                    notice("Couldn't undo the email import. Nothing was changed.")
                }
        }
    }

    private data class HomeParts(
        val count: Int,
        val month: com.inbakumar.finance.app.data.SpendTotal,
        val latest: List<TransactionEntity>,
        val budgets: List<com.inbakumar.finance.app.data.BudgetEntity>,
        val byCategory: List<com.inbakumar.finance.app.data.CategorySpend>,
    )

    private data class HomeInputs(
        val parts: HomeParts,
        val more: HomeMore,
        val monthly: List<com.inbakumar.finance.app.data.MonthlyBudgetEntity>,
        val classes: List<com.inbakumar.finance.app.data.ClassTotal>,
        val refunds: Refunds,
    )

    /** This month's refunds and whether Don counts totals after them (T16), with loan EMIs and money invested (1.1). */
    private data class Refunds(val paise: Long, val net: Boolean, val loanPaise: Long = 0, val investedPaise: Long = 0)

    /** T16: off until Don retires the old app (his 19 Dec rule); Settings turns it on. */
    private val netOfRefunds = MutableStateFlow(AppSettings(app).netOfRefunds)

    private data class HomeMore(
        val bills: List<BillEntity>,
        val pending: Int,
        val latestImport: ImportEntity?,
        val accounts: List<AccountSummary>,
        val moneyInPaise: Long,
    )

    val home: StateFlow<HomeState> = combine(dbFlow, openError) { db, error -> db to error }
        .flatMapLatest { (db, error) ->
            when {
                error != null -> flowOf(HomeState(loading = false, error = error))
                db == null -> flowOf(HomeState())
                else -> {
                    val month = repository.thisMonth()
                    val (from, to) = monthRange(Instant.now(), repository.zone)
                    val parts = combine(
                        db.transactions().count(),
                        db.transactions().spendBetween(SPEND_KINDS, from, to),
                        db.transactions().recentSpends(SPEND_KINDS, HOME_LATEST),
                        db.budgets().all(),
                        db.transactions().spendByCategory(SPEND_KINDS, from, to),
                    ) { count, m, latest, budgets, byCategory -> HomeParts(count, m, latest, budgets, byCategory) }
                    val more = combine(
                        db.bills().all().map { it.oneEach() },
                        db.duplicates().pendingCount(),
                        db.imports().latest(),
                        db.transactions().accounts(SPEND_KINDS, from, activeSince()),
                        db.transactions().moneyInBetween(MONEY_IN_KINDS, from, to, Period.salaryEarlyMillis),
                    ) { bills, pending, latestImport, accounts, moneyIn ->
                        HomeMore(bills, pending, latestImport, accounts, moneyIn.totalPaise ?: 0)
                    }
                    combine(
                        parts, more, db.budgets().monthlyChanges(), db.transactions().classTotals(SPEND_KINDS, from, to),
                        combine(
                            db.transactions().moneyBetween(listOf("REFUND"), from, to), netOfRefunds,
                            db.transactions().moneyBetween(LOAN_KINDS, from, to), db.transactions().moneyBetween(INVESTED_KINDS, from, to),
                        ) { r, net, loan, invested -> Refunds(r.totalPaise ?: 0, net, loan.totalPaise ?: 0, invested.totalPaise ?: 0) },
                    ) { p, m, monthly, classes, refunds -> HomeInputs(p, m, monthly, classes, refunds) }
                        .mapLatest { (p, m, monthly, classes, refunds) ->
                        val trend = if (p.count == 0) emptyList() else repository.monthlyTotals(month, trendFetch())
                        val byClass = classes.associate { it.regularity to it.totalPaise }
                        val split = RegularitySplit(
                            regularPaise = byClass[REGULARITY_REGULAR] ?: 0,
                            exceptionalPaise = byClass[REGULARITY_EXCEPTIONAL] ?: 0,
                            unclassifiedPaise = byClass[REGULARITY_UNCLASSIFIED] ?: 0,
                            totalPaise = p.month.totalPaise ?: 0,
                            unclassifiedCount = classes.firstOrNull { it.regularity == REGULARITY_UNCLASSIFIED }?.count ?: 0,
                        )
                        val plain = homeState(month, p, m, trend)
                        // T16: with totals after refunds on, a refund comes off the month's spend and is not
                        // also counted as money in, so the meter and savings rate don't count it twice.
                        val netted = if (refunds.net && refunds.paise > 0) plain.copy(
                            monthSpendPaise = (plain.monthSpendPaise - refunds.paise).coerceAtLeast(0),
                            moneyInPaise = (plain.moneyInPaise - refunds.paise).coerceAtLeast(0),
                        ) else plain
                        val base = netted.copy(
                            loanEmiPaise = refunds.loanPaise,
                            investedPaise = refunds.investedPaise,
                            netOfRefunds = refunds.net,
                            monthlyBudgetPaise = monthlyBudgetFor(monthly, month),
                            split = split,
                            health = healthIssues(p.count),
                            periodLabel = com.inbakumar.finance.core.period.FinMonth.rangeLabel(month, Period.startDay),
                            refundsPaise = refunds.paise,
                            weeks = runCatching { repository.weeklyInOut(from, minOf(to, System.currentTimeMillis())) }.getOrDefault(emptyList()),
                        )
                        val today = LocalDate.now(repository.zone)
                        val monthEnd = com.inbakumar.finance.core.period.FinMonth.endExclusive(month, Period.startDay).toEpochDay()
                        val monthBills = m.bills.filter { it.active && it.nextDueEpochDay in today.toEpochDay() until monthEnd }
                            .sortedBy { it.nextDueEpochDay }
                        base.copy(
                            monthBills = monthBills,
                            paidSoFar = repository.billPaidSoFar.value,
                            safe = com.inbakumar.finance.core.insights.SafeToSpend.of(
                                moneyInPaise = base.moneyInPaise,
                                monthlyBudgetPaise = base.monthlyBudgetPaise,
                                spentPaise = base.monthSpendPaise,
                                billsDuePaise = monthBills.sumOf { it.amountPaise ?: 0 },
                                today = today,
                                startDay = Period.startDay,
                            ),
                            insightCategory = p.byCategory.maxByOrNull { it.totalPaise }?.category,
                            insights = com.inbakumar.finance.core.insights.MonthInsights.build(
                                spentPaise = base.monthSpendPaise,
                                monthlyBudgetPaise = base.monthlyBudgetPaise,
                                averagePaise = base.averagePaise,
                                lastMonthPaise = trend.firstOrNull { it.month == month.minusMonths(1) }?.totalPaise,
                                topCategory = p.byCategory.maxByOrNull { it.totalPaise }?.let { it.category to it.totalPaise },
                                exceptionalPaise = split.exceptionalPaise,
                                today = LocalDate.now(repository.zone),
                                startDay = Period.startDay,
                            ),
                        )
                        }
                }
            }
        }
        .combine(pace) { state, pc -> state.copy(pace = pc) }
        .orOnError(HomeState(loading = false, error = "Home could not be loaded."), "Home screen")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())

    // 1.1: once the data opens, apply the loan, investment and default-class rules to what is already here,
    // so entries from before the update are counted the new way without an import.
    init {
        viewModelScope.launch {
            runCatching {
                database.first { it != null }
                repository.applyRulesNow()
            }.onFailure { if (it is CancellationException) throw it; crashLog.record("Rules not applied", it) }
        }
    }

    // The Home screen widget (#41) shows the latest figures, saved whenever Home works them out.
    init {
        viewModelScope.launch {
            home.collect { h ->
                if (h.loading || h.error != null || h.transactionCount == 0) return@collect
                val left = (h.monthlyBudgetPaise ?: h.budgetTotalPaise.takeIf { it > 0 })?.let { it - h.monthSpendPaise }
                val line = when {
                    left == null -> "${h.monthSpendCount} spends"
                    left >= 0 -> "${rupeesPlainWhole(left)} left of budget"
                    else -> "${rupeesPlainWhole(-left)} over budget"
                }
                val bills = if (h.billsDueSoon > 0) "${h.billsDueSoon} bill" + (if (h.billsDueSoon > 1) "s" else "") + " due soon" else ""
                runCatching { com.inbakumar.finance.app.widget.SpendWidget.save(app, h.monthSpendPaise, line, bills) }
                // 1.4.0: the Today widget.
                runCatching {
                    val safe = if (h.safePerDayPaise > 0) "${rupeesPlainWhole(h.safePerDayPaise)} safe today" else "Nothing safe to spend today"
                    val asks = listOfNotNull(
                        h.billsDueSoon.takeIf { it > 0 }?.let { "$it bill" + (if (it > 1) "s" else "") + " due" },
                        h.pendingDuplicates.takeIf { it > 0 }?.let { "$it to review" },
                    ).joinToString(" · ").ifBlank { "Nothing needs you" }
                    val card = repository.cardRules()?.let { book ->
                        com.inbakumar.finance.core.cards.CardChecks.cheatSheet(book).firstOrNull { it.first == "Any shop in person" }?.let { "In a shop: ${it.second}" }
                    } ?: ""
                    com.inbakumar.finance.app.widget.TodayWidget.save(app, safe, asks, card)
                }
            }
        }
    }

    private fun rupeesPlainWhole(paise: Long) =
        com.inbakumar.finance.core.model.Money.format(com.inbakumar.finance.core.model.Money.roundToRupee(paise)).removeSuffix(".00")

    private fun homeState(month: YearMonth, p: HomeParts, m: HomeMore, trend: List<MonthTotal>): HomeState {
        val today = LocalDate.now(repository.zone)
        val spent = p.month.totalPaise ?: 0
        val average = Insights.averageOfLast(trend, month, Period.averageMonths)
        val byCategory = p.byCategory.associate { it.category to it.totalPaise }
        val budgetTotal = p.budgets.sumOf { it.monthlyPaise }
        val lines = p.budgets.map { b ->
            val used = byCategory[b.category] ?: 0
            BudgetLine(
                BudgetProgress(b.category, b.monthlyPaise, used, b.source == BUDGET_MANUAL),
                Insights.safePerDay(b.monthlyPaise, used, today, Period.startDay),
            )
        }.sortedByDescending { it.progress.spentPaise * 1_000 / maxOf(it.progress.budgetPaise, 1) }
        val todayDay = today.toEpochDay()
        val active = m.bills.filter { it.active }
        // Paid this round: marked paid and the next due date is more than 5 days off.
        val paid = active.filter { it.lastPaidAtMillis != null && it.nextDueEpochDay - todayDay > 5 }
            .sortedByDescending { it.lastPaidAtMillis }
        val unpaid = active.filter { it !in paid }.sortedBy { it.nextDueEpochDay }
        return HomeState(
            loading = false,
            transactionCount = p.count,
            month = month,
            monthSpendPaise = spent,
            monthSpendCount = p.month.count,
            averagePaise = average,
            percentOfAverage = Insights.percentOf(spent, average),
            trend = trend.takeLast(CHART_MONTHS).forChart(),
            budgetTotalPaise = budgetTotal,
            safePerDayPaise = if (budgetTotal > 0) Insights.safePerDay(budgetTotal, spent, today, Period.startDay) else 0,
            budgets = lines,
            latest = p.latest,
            accountCount = m.accounts.count { !it.bank.equals("Cash", ignoreCase = true) },
            cashSpendPaise = m.accounts.filter { it.bank.equals("Cash", ignoreCase = true) }.sumOf { it.monthSpendPaise },
            bills = (unpaid + paid).take(HOME_BILLS),
            unpaidBills = unpaid.size,
            billsDueSoon = unpaid.count { it.nextDueEpochDay - todayDay <= 5 },
            pendingDuplicates = m.pending,
            lastImport = m.latestImport,
            moneyInPaise = m.moneyInPaise,
        )
    }

    private val expensesMonth = MutableStateFlow(repository.thisMonth())

    /** #103: Expenses starts on this month when opened from the menu, a tab or Home. */
    fun expensesThisMonth() { expensesMonth.value = repository.thisMonth() }

    fun setExpensesMonth(month: YearMonth) {
        expensesMonth.value = month.coerceAtMost(repository.thisMonth())
    }

    val expenses: StateFlow<ExpensesState> = combine(dbFlow, expensesMonth) { db, mo -> db to mo }
        .flatMapLatest { (db, month) ->
            if (db == null) flowOf(ExpensesState(month = month)) else {
                val (from, to) = monthBounds(month)
                combine(
                    db.transactions().spendByCategory(SPEND_KINDS, from, to),
                    db.transactions().spendBetween(SPEND_KINDS, from, to),
                    db.budgets().monthlyChanges(),
                ) { byCategory, total, monthly -> Triple(byCategory, total, monthly) }.mapLatest { (byCategory, total, monthly) ->
                    val map = byCategory.associate { it.category to it.totalPaise }
                    val sum = total.totalPaise ?: 0
                    val fetched = repository.monthlyTotals(month, trendFetch())
                    val trend = fetched.takeLast(CHART_MONTHS).forChart()
                    val splits = (SPLIT_MONTHS - 1 downTo 0).map { back ->
                        val m = repository.thisMonth().minusMonths(back.toLong())
                        val (f, t) = monthBounds(m)
                        val byClass = repository.classTotals(f, t).associate { it.regularity to it.totalPaise }
                        MonthSplit(
                            m, byClass[REGULARITY_REGULAR] ?: 0, byClass[REGULARITY_EXCEPTIONAL] ?: 0,
                            byClass[REGULARITY_UNCLASSIFIED] ?: 0, monthlyBudgetFor(monthly, m),
                        )
                    }.dropWhile { it.totalPaise == 0L }
                    ExpensesState(
                        splits = splits,
                        loading = false,
                        month = month,
                        totalPaise = sum,
                        count = total.count,
                        slices = Insights.slices(map),
                        shares = byCategory.filter { it.totalPaise > 0 }.sortedByDescending { it.totalPaise }
                            .map { CategoryShare(it.category, it.totalPaise, Insights.percentOf(it.totalPaise, sum) ?: 0) },
                        trend = trend,
                        averagePaise = Insights.averageOfLast(fetched, month, Period.averageMonths),
                    )
                }
            }
        }
        .orOnError(ExpensesState(loading = false), "Expenses screen")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExpensesState())

    private val selectedCategory = MutableStateFlow<String?>(null)

    fun openCategory(category: String) { selectedCategory.value = category }

    val categoryDetail: StateFlow<CategoryDetailState> =
        combine(dbFlow, expensesMonth, selectedCategory) { db, mo, c -> Triple(db, mo, c) }
            .flatMapLatest { (db, month, category) ->
                if (db == null || category == null) flowOf(CategoryDetailState(category, month)) else {
                    val (from, to) = monthBounds(month)
                    combine(
                        db.transactions().inCategory(SPEND_KINDS, category, from, to),
                        db.transactions().spendByCategory(SPEND_KINDS, from, to),
                    ) { rows, byCategory -> rows to byCategory }.mapLatest { (rows, byCategory) ->
                        val fetched = repository.categoryTotals(category, month, trendFetch())
                        val trend = fetched.takeLast(CHART_MONTHS).forChart()
                        val strip = byCategory.filter { it.totalPaise > 0 }.sortedByDescending { it.totalPaise }.map { it.category }
                        CategoryDetailState(
                            category = category,
                            month = month,
                            strip = if (category in strip) strip else listOf(category) + strip,
                            rows = rows,
                            totalPaise = rows.sumOf { it.amountPaise },
                            trend = trend,
                            averagePaise = Insights.averageOfLast(fetched, month, Period.averageMonths),
                            allTimePaise = trend.takeLast(TREND_MONTHS).sumOf { it.totalPaise },
                        )
                    }
                }
            }
            .orOnError(CategoryDetailState(), "Category screen")
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CategoryDetailState())

    private val txMonth = MutableStateFlow(repository.thisMonth())
    private val txQuery = MutableStateFlow("")

    /** What is typed in Search, straight away, so typing never waits for the search to finish. */
    val queryText: StateFlow<String> = txQuery

    /** The spending month today falls in, by Don's month start day. */
    fun currentMonth(): YearMonth = repository.thisMonth()

    fun setTransactionsMonth(month: YearMonth) { txMonth.value = month.coerceAtMost(repository.thisMonth()) }
    fun setQuery(text: String) { txQuery.value = text.take(60) }

    private val txQuick = MutableStateFlow(QuickFilter.ALL)
    private val txKinds = MutableStateFlow(KindFilter.ALL)
    fun setQuickFilter(f: QuickFilter) { txQuick.value = f }
    fun setKindFilter(f: KindFilter) { txKinds.value = f }

    /** Start and end (exclusive) of a quick filter's days, or null for All. Weeks start on Monday. */
    private fun quickRange(f: QuickFilter): Pair<Long, Long>? {
        val zone = repository.zone
        val today = LocalDate.now(zone)
        fun start(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()
        return when (f) {
            QuickFilter.ALL -> null
            QuickFilter.TODAY -> start(today) to start(today.plusDays(1))
            QuickFilter.YESTERDAY -> start(today.minusDays(1)) to start(today)
            QuickFilter.WEEK -> start(today.minusDays((today.dayOfWeek.value - 1).toLong())) to start(today.plusDays(1))
        }
    }

    private val txFilters = MutableStateFlow(SearchFilters())
    fun setSearchFilters(f: SearchFilters) { txFilters.value = f }

    val transactions: StateFlow<TransactionsState> =
        combine(
            combine(dbFlow, txMonth, txQuery) { db, mo, q -> Triple(db, mo, q) },
            combine(txQuick, txKinds, txFilters) { quick, kinds, f -> Triple(quick, kinds, f) },
        ) { (db, mo, q), (quick, kinds, f) -> TxArgs(db, mo, q, quick, kinds, f) }
        .flatMapLatest { (db, month, query, quick, kinds, filters) ->
            if (db == null) flowOf(TransactionsState(month = month, query = query, quick = quick, kinds = kinds, filters = filters)) else {
                val text = query.trim()
                val range = quickRange(quick)
                val searching = text.length >= 2 || filters.active
                val rows = when {
                    searching -> db.transactions().search(
                        text = if (text.length >= 2) text else "",
                        fromMillis = filters.from?.atStartOfDay(repository.zone)?.toInstant()?.toEpochMilli(),
                        toMillis = filters.to?.plusDays(1)?.atStartOfDay(repository.zone)?.toInstant()?.toEpochMilli(),
                        last4 = filters.last4,
                        category = filters.category,
                        minPaise = filters.minRupees?.times(100),
                        maxPaise = filters.maxRupees?.times(100),
                        limit = SEARCH_LIMIT,
                    )
                    range != null -> db.transactions().listBetween(range.first, range.second)
                    else -> monthBounds(month).let { (from, to) -> db.transactions().listBetween(from, to) }
                }
                // V9 (1.1): last month's spends to the same day, so "vs last month" compares like with like.
                val before = if (!searching && range == null) {
                    val (from, to) = monthBounds(month)
                    val (pFrom, pTo) = monthBounds(month.minusMonths(1))
                    val now = System.currentTimeMillis()
                    val cut = if (now in from until to) minOf(pTo, pFrom + (now - from)) else pTo
                    db.transactions().spendBetween(SPEND_KINDS, pFrom, cut).map { it.totalPaise }
                } else flowOf(null)
                combine(rows, db.categories().all(), db.rules().classRules(), before) { all, categories, shopRules, lastMonth ->
                    val uncounted = categories.filter { !it.counted }.map { it.name }.toSet()
                    val categoryClass = categories.mapNotNull { c -> Regularity.from(c.regularity)?.let { c.name to it } }.toMap()
                    val shopClass = shopRules.mapNotNull { r -> Regularity.from(r.regularity)?.let { r.merchantKey to it } }.toMap()
                    val list = all.filter { t ->
                        when (kinds) {
                            KindFilter.ALL -> true
                            KindFilter.SPENDS -> t.kind in SPEND_KINDS
                            KindFilter.MONEY_IN -> t.kind in MONEY_IN_KINDS
                            KindFilter.OTHER -> t.kind !in SPEND_KINDS && t.kind !in MONEY_IN_KINDS
                        }
                    }
                    TransactionsState(
                        loading = false, month = month, query = query, rows = list, quick = quick, kinds = kinds, filters = filters,
                        spendPaise = list.filter { it.kind in SPEND_KINDS && categoryName(it.category) !in uncounted }
                            .sumOf { it.amountPaise },
                        countedSpendIds = list.filter { it.kind in SPEND_KINDS && categoryName(it.category) !in uncounted }.map { it.id }.toSet(),
                        moneyInPaise = list.filter { it.kind in MONEY_IN_KINDS }.sumOf { it.amountPaise },
                        regularity = list.filter { it.kind in SPEND_KINDS }.associate { t ->
                            t.id to Regularity.resolve(
                                Regularity.from(t.regularityOwn),
                                t.merchant?.trim()?.lowercase()?.let { shopClass[it] },
                                categoryClass[categoryName(t.category)],
                            )
                        },
                        hitLimit = searching && all.size >= SEARCH_LIMIT,
                        lastMonthSpendPaise = lastMonth,
                        categoryClass = categoryClass,
                    )
                }
            }
        }
        .orOnError(TransactionsState(loading = false), "Transactions screen")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TransactionsState())

    /** How often each category is used, for the picker's most-used-first order. */
    val categoryUses: StateFlow<Map<String, Int>> = dbFlow
        .flatMapLatest { db -> if (db == null) flowOf(emptyList()) else db.transactions().categoryUses() }
        .mapLatest { list -> list.associate { it.category to it.uses } }
        .orOnError(emptyMap(), "Category order")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val categories: StateFlow<CategoriesState> = dbFlow
        .flatMapLatest { db -> if (db == null) flowOf(emptyList<CategoryEntity>()) else db.categories().all() }
        .mapLatest { CategoriesState(it) }
        .orOnError(CategoriesState(), "Categories screen")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CategoriesState())

    /** The Questions card (#76): what the app isn't sure about, newest data first, a handful at a time. */
    val questions: StateFlow<List<com.inbakumar.finance.core.questions.Question>> = dbFlow
        .flatMapLatest { db ->
            if (db == null) flowOf(emptyList()) else combine(
                db.transactions().listBetween(System.currentTimeMillis() - 46L * 86_400_000L, Long.MAX_VALUE),
                db.extras().answersFlow(),
                db.categories().all(),
            ) { _, _, _ -> Unit }.mapLatest { repository.questions() }
        }
        .orOnError(emptyList(), "Questions")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Don's tap on a question's answer. Fix-it answers open the editor instead and are not recorded. */
    fun answerQuestion(q: com.inbakumar.finance.core.questions.Question, code: String) = dataWork(
        when (code) {
            com.inbakumar.finance.core.questions.QuestionFinder.TRANSFER -> "Marked as a transfer"
            com.inbakumar.finance.core.questions.QuestionFinder.CARD_BILL -> "Marked as a card bill payment"
            com.inbakumar.finance.core.questions.QuestionFinder.SAME -> "Your copy removed"
            else -> "Thanks, noted"
        },
    ) { repository.answerQuestion(q, code) }

    /** One entry by id, for the editor a question opens. */
    suspend fun transactionById(id: Long): TransactionEntity? = repository.transaction(id)

    /** UI2 question 4 (0.18.0): the purchase a refund most likely belongs to, for a hint only. */
    suspend fun likelyPurchaseFor(t: TransactionEntity): TransactionEntity? = runCatching { repository.likelyPurchaseFor(t) }.getOrNull()

    private val myAccounts = MutableStateFlow(com.inbakumar.finance.core.accounts.MyAccounts())

    val accounts: StateFlow<AccountsState> = combine(dbFlow, myAccounts) { db, mine -> db to mine }
        .flatMapLatest { (db, mine) ->
            if (db == null) flowOf(AccountsState(mine = mine)) else {
                val (from, to) = monthRange(Instant.now(), repository.zone)
                val money = combine(
                    db.transactions().moneyInBetween(MONEY_IN_KINDS, from, to, Period.salaryEarlyMillis),
                    db.transactions().spendBetween(SPEND_KINDS, from, to),
                ) { inn, out -> (inn.totalPaise ?: 0L) to (out.totalPaise ?: 0L) }
                combine(
                    db.transactions().accounts(SPEND_KINDS, from, activeSince()),
                    db.extras().balances(),
                    db.extras().cardLinks(),
                    db.bills().all().map { it.oneEach() },
                    money,
                ) { rows, balanceRows, links, bills, inOut -> AccountsInputs(rows, balanceRows, links, bills, inOut) }
                    .mapLatest { (rows, balanceRows, links, bills, inOut) ->
                        val balances = balanceRows.associateBy { it.last4 }
                        val linked = links.mapNotNull { it.last4 }.toSet()
                        fun isCard(a: AccountSummary): Boolean {
                            val l4 = a.accountLast4?.takeLast(4)
                            mine.find(a.bank, l4)?.let { return it.accountKind == com.inbakumar.finance.core.accounts.AccountKind.CARD }
                            return com.inbakumar.finance.core.accounts.PocketCredit.looksLikeCard(
                                a.bank, l4?.let { balances[it]?.availableLimitPaise } != null, l4 != null && l4 in linked,
                            )
                        }
                        val cards = (rows.filter(::isCard).mapNotNull { it.accountLast4?.takeLast(4) } +
                            mine.accounts.filter { it.accountKind == com.inbakumar.finance.core.accounts.AccountKind.CARD }
                                .mapNotNull { it.last4?.takeLast(4) }).toSet()
                        val savings = balances.values.filter { it.last4 !in cards && it.balancePaise != null }
                            .takeIf { it.isNotEmpty() }?.sumOf { it.balancePaise ?: 0L }
                        val room = balances.values.filter { it.availableLimitPaise != null }
                            .takeIf { it.isNotEmpty() }?.sumOf { it.availableLimitPaise ?: 0L }
                        val limits = mine.accounts.filter { it.accountKind == com.inbakumar.finance.core.accounts.AccountKind.CARD && it.limitPaise != null }
                            .takeIf { it.isNotEmpty() }?.sumOf { it.limitPaise ?: 0L }
                        val cardBills = bills.filter { it.active && it.accountLast4 != null && it.accountLast4.takeLast(4) in cards }
                            .associateBy { it.accountLast4!!.takeLast(4) }
                        val today = LocalDate.now(repository.zone).toEpochDay()
                        val dues = cardBills.values.filter { b -> !(b.lastPaidAtMillis != null && b.nextDueEpochDay - today > 5) }
                            .mapNotNull { it.amountPaise }.takeIf { it.isNotEmpty() }?.sum()
                        // #112: other bills still to pay before the next month (salary) starts.
                        val monthEnd = com.inbakumar.finance.core.period.FinMonth.endExclusive(
                            com.inbakumar.finance.core.period.FinMonth.of(LocalDate.now(repository.zone), Period.startDay), Period.startDay,
                        ).toEpochDay()
                        val billsBeforeSalary = bills.filter { b ->
                            b.active && b.nextDueEpochDay in today until monthEnd && b.lastPaidDueEpochDay != b.nextDueEpochDay &&
                                (b.accountLast4 == null || b.accountLast4.takeLast(4) !in cards)
                        }.mapNotNull { it.amountPaise }.takeIf { it.isNotEmpty() }?.sum()
                        val pocket = if (rows.isEmpty()) null else com.inbakumar.finance.core.accounts.PocketCredit.of(
                            rows.map { com.inbakumar.finance.core.accounts.PocketCredit.Spend(it.monthSpendPaise, isCard(it)) }, savings, room,
                            cardLimitPaise = limits, cardDuePaise = dues,
                            moneyInPaise = inOut.first.takeIf { it > 0 }, spentPaise = inOut.second,
                            billsDueBeforeSalaryPaise = billsBeforeSalary,
                        )
                        val inHand = mine.accounts.mapNotNull { a ->
                            runCatching { repository.cashInHand(a) }.getOrNull()?.let { a.id to it }
                        }.toMap()
                        AccountsState(rows, balances, pocket, cards, mine, cardBills, inHand)
                    }
            }
        }
        .orOnError(AccountsState(), "Accounts screen")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountsState())

    /** Reads Don's own account list (#115 to #117); called when Accounts opens. */
    fun loadMyAccounts() {
        viewModelScope.launch {
            runCatching { repository.myAccounts() }.onSuccess { myAccounts.value = it }
                .onFailure { if (it is CancellationException) throw it; crashLog.record("Accounts not loaded", it) }
        }
    }

    fun saveMyAccount(a: com.inbakumar.finance.core.accounts.MyAccount) {
        viewModelScope.launch {
            runCatching { repository.saveMyAccount(a); repository.myAccounts() }
                .onSuccess { myAccounts.value = it; _notice.value = "${a.name} saved" }
                .onFailure { if (it is CancellationException) throw it; crashLog.record("Account not saved", it); _notice.value = "Couldn't save the account." }
        }
    }

    fun removeMyAccount(id: String) {
        viewModelScope.launch {
            runCatching { repository.removeMyAccount(id); repository.myAccounts() }
                .onSuccess { myAccounts.value = it }
                .onFailure { if (it is CancellationException) throw it; crashLog.record("Account not removed", it) }
        }
    }

    fun setCategory(transactionId: Long, category: String) = dataWork("Category changed") {
        repository.setTransactionCategory(transactionId, category)
    }

    fun addSpend(rupees: Long, merchant: String, category: String, paidWith: String, date: LocalDate) = dataWork("Spend added") {
        val now = java.time.LocalTime.now(repository.zone)
        val time = if (date == LocalDate.now(repository.zone)) date.atTime(now) else date.atTime(12, 0)
        repository.addSpend(rupees * 100, merchant, category, paidWith, time.atZone(repository.zone).toInstant().toEpochMilli())
    }

    /** Saves an entry from the Add transaction screen; [onResult] says whether it saved. */
    fun addTransaction(e: NewEntry, onResult: (saved: Boolean) -> Unit) {
        viewModelScope.launch {
            runCatching {
                repository.addTransaction(e.kind, e.typeLabel, e.amountPaise, e.merchant, e.category, e.bank, e.last4, e.note, e.timeMillis)
            }.onSuccess {
                _notice.value = "${e.typeLabel} saved"
                tagNotes.value = (listOf(e.note) + tagNotes.value).filter { it.contains('#') }
                onResult(true)
            }.onFailure {
                if (it is CancellationException) throw it
                crashLog.record("Entry not saved", it)
                _notice.value = it.message?.takeIf { m -> m.length < 120 } ?: "That didn't save."
                onResult(false)
            }
        }
    }

    /** Past notes with #tags, for suggestions while typing a note. */
    private val tagNotes = MutableStateFlow<List<String>>(emptyList())
    val pastTagNotes: StateFlow<List<String>> = tagNotes.asStateFlow()
    // ---- #106 and #107: suggestions from Don's own earlier choices ----

    private val history = MutableStateFlow<List<com.inbakumar.finance.app.data.HistoryRow>>(emptyList())
    private val _pastEntries = MutableStateFlow<List<com.inbakumar.finance.core.suggest.PastEntries.Entry>>(emptyList())
    val pastEntries: StateFlow<List<com.inbakumar.finance.core.suggest.PastEntries.Entry>> = _pastEntries.asStateFlow()

    /** Reads a year of categorised spends for the suggestions; cheap enough to repeat on each open. */
    private val _namesGiven = MutableStateFlow<Set<String>>(emptySet())
    /** #109: shop names Don gave himself, lower case. */
    val namesGiven: StateFlow<Set<String>> = _namesGiven.asStateFlow()

    /** UI2 (0.17.0): Don's own shop pictures, by shop name in lower case. */
    private val _shopPictures = MutableStateFlow<Map<String, androidx.compose.ui.graphics.ImageBitmap>>(emptyMap())
    val shopPictures: StateFlow<Map<String, androidx.compose.ui.graphics.ImageBitmap>> = _shopPictures.asStateFlow()

    fun loadShopPictures() {
        viewModelScope.launch {
            runCatching {
                repository.shopPictures().mapNotNull { (k, b) ->
                    android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size)?.let { k to it.asImageBitmap() }
                }.toMap()
            }.onSuccess { _shopPictures.value = it }
                .onFailure { if (it is CancellationException) throw it; crashLog.record("Shop pictures not loaded", it) }
        }
    }

    fun setShopPicture(shop: String, uri: android.net.Uri) = dataWork("Picture kept for $shop") {
        repository.setShopPicture(shop, uri)
        loadShopPictures()
    }

    fun removeShopPicture(shop: String) = dataWork("Picture removed for $shop") {
        repository.removeShopPicture(shop)
        loadShopPictures()
    }

    fun loadHistory() {
        viewModelScope.launch { runCatching { _namesGiven.value = repository.namesGiven() } }
        viewModelScope.launch {
            runCatching { repository.history() }
                .onSuccess { rows ->
                    history.value = rows
                    _pastEntries.value = rows.mapNotNull { r ->
                        r.merchant?.trim()?.ifEmpty { null }?.let {
                            com.inbakumar.finance.core.suggest.PastEntries.Entry(it, r.category, r.bank, r.accountLast4, r.amountPaise, r.timeMillis)
                        }
                    }
                }
                .onFailure { if (it is CancellationException) throw it; crashLog.record("Suggestions not loaded", it) }
        }
    }

    /** The categories to offer first for a spend, each with its reason (#106). */
    fun categorySuggestions(merchant: String?, amountPaise: Long, timeMillis: Long): List<com.inbakumar.finance.core.suggest.CategorySuggester.Suggestion> {
        val now = System.currentTimeMillis()
        val zone = repository.zone
        fun hourOf(t: Long) = java.time.Instant.ofEpochMilli(t).atZone(zone).hour
        val past = history.value.map { r ->
            com.inbakumar.finance.core.suggest.CategorySuggester.Past(
                r.merchant?.trim()?.lowercase(), r.category.orEmpty(), r.amountPaise, hourOf(r.timeMillis), ((now - r.timeMillis) / 86_400_000L).toInt(),
            )
        }
        return com.inbakumar.finance.core.suggest.CategorySuggester.suggest(past, merchant, amountPaise, hourOf(timeMillis))
    }

    fun loadTagNotes() {
        viewModelScope.launch {
            runCatching { repository.notesWithTags() }.onSuccess { tagNotes.value = it }
                .onFailure { if (it is CancellationException) throw it; crashLog.record("Tags not loaded", it) }
        }
    }

    /** Saves Don's correction to any field of one transaction. */
    fun editTransaction(t: TransactionEntity, amountPaise: Long, merchant: String, timeMillis: Long, kind: String, renameAll: Boolean = false) =
        dataWork(if (renameAll) "Changes saved, shop renamed everywhere" else "Changes saved") {
            repository.editTransaction(t.id, amountPaise, merchant, timeMillis, kind, t.category.orEmpty())
            val old = t.merchant?.trim().orEmpty()
            if (renameAll && old.isNotEmpty() && merchant.isNotBlank() && !old.equals(merchant.trim(), ignoreCase = false)) {
                repository.renameShop(old, merchant)
            }
        }

    /** What [t] was before Don's first change to it, or null. */
    suspend fun originalOf(t: TransactionEntity): String? = runCatching { repository.originalOf(t) }.getOrNull()

    fun deleteSpend(id: Long) = dataWork("Spend deleted") {
        if (!repository.deleteSpend(id)) error("Only spends you added yourself can be deleted.")
    }

    fun addCategory(name: String) = dataWork("Category added") { repository.addCategory(name) }

    /** A new category with Don's icon and colour (#79). */
    fun addCategoryWithLook(edit: CategoryEdit) =
        dataWork("Category added") { repository.addCategory(edit.name, edit.iconKey, edit.colorIndex) }

    /** Saves the category editor (#80): a new name moves everything to it, then the icon and colour. */
    fun editCategory(oldName: String, edit: CategoryEdit) {
        viewModelScope.launch {
            runCatching {
                val merged = repository.renameCategory(oldName, edit.name)
                repository.setCategoryLook(edit.name.trim(), edit.iconKey, edit.colorIndex)
                merged
            }.onSuccess { merged ->
                _notice.value = when {
                    merged -> "Merged into ${edit.name.trim()}"
                    oldName != edit.name.trim() -> "Renamed to ${edit.name.trim()}"
                    else -> "Category saved"
                }
            }.onFailure {
                if (it is CancellationException) throw it
                _notice.value = it.message?.takeIf { m -> m.length < 160 } ?: "That didn't save."
            }
        }
    }

    fun deleteCategory(name: String) = dataWork("$name deleted") { repository.deleteCategory(name) }

    fun setCategoryCounted(name: String, counted: Boolean) = dataWork(null) { repository.setCategoryCounted(name, counted) }

    private fun dataWork(done: String?, block: suspend () -> Unit) {
        viewModelScope.launch {
            runCatching { block() }
                .onSuccess {
                    if (done != null) {
                        _notice.value = done
                        repository.logChange(com.inbakumar.finance.core.health.ChangeLog.YOU, done)
                    }
                }
                .onFailure {
                    if (it is CancellationException) throw it
                    crashLog.record("Change not saved", it)
                    _notice.value = it.message?.takeIf { m -> m.length < 120 } ?: "That didn't save."
                }
            checkBudgets()
        }
    }

    /** Accounts used in the last 90 days count as current. */
    private fun activeSince(): Long = System.currentTimeMillis() - 90L * 86_400_000L

    private fun monthBounds(month: YearMonth): Pair<Long, Long> = com.inbakumar.finance.app.data.monthBounds(month, repository.zone)

    // ---- 0.9.0: summary (#84), money in (S35) ----

    private val _summaries = MutableStateFlow<List<com.inbakumar.finance.core.insights.PeriodSummary.Summary>?>(null)
    /** The four period summaries, or null while they load. */
    val summaries: StateFlow<List<com.inbakumar.finance.core.insights.PeriodSummary.Summary>?> = _summaries.asStateFlow()

    fun loadSummaries() {
        viewModelScope.launch {
            runCatching { repository.periodSummaries() }
                .onSuccess { _summaries.value = it }
                .onFailure { _summaries.value = emptyList(); _notice.value = "Summary couldn't load. Try again." }
        }
    }

    /** The figures the user previews before they go to their AI app: the four summaries as text. */
    val aiFigures: StateFlow<String?> = _summaries
        .map { list -> list?.takeIf { it.isNotEmpty() }?.let { com.inbakumar.finance.core.insights.PeriodSummary.asText(it) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val moneyInMonth = MutableStateFlow(repository.thisMonth())
    fun setMoneyInMonth(month: YearMonth) { moneyInMonth.value = month.coerceAtMost(repository.thisMonth()) }

    val moneyIn: StateFlow<MoneyInState> = combine(dbFlow, moneyInMonth) { db, month -> db to month }
        .flatMapLatest { (db, month) ->
            if (db == null) flowOf(MoneyInState(month = month)) else {
                val (from, to) = monthBounds(month)
                db.transactions().moneyInRowsShifted(MONEY_IN_KINDS, from, to, Period.salaryEarlyMillis).mapLatest { rows ->
                    val trend = (CHART_MONTHS - 1 downTo 0).map { back ->
                        val m = month.minusMonths(back.toLong())
                        val (f, t) = monthBounds(m)
                        MonthTotal(m, db.transactions().moneyInBetweenNow(MONEY_IN_KINDS, f, t, Period.salaryEarlyMillis).totalPaise ?: 0L)
                    }
                    val leftOut = db.transactions().leftOutTransfers(appSettings.moneyInChecked.toList(), from, to)
                    MoneyInState(
                        loading = false, month = month, rows = rows,
                        leftOutCount = leftOut.size, leftOutPaise = leftOut.sumOf { it.amountPaise },
                        groups = rows.groupBy { moneyInGroup(it) }.map { (g, list) -> g to list.sumOf { it.amountPaise } }
                            .sortedByDescending { it.second },
                        totalPaise = rows.sumOf { it.amountPaise },
                        trend = trend.forChart(),
                    )
                }
            }
        }
        .orOnError(MoneyInState(), "Money in screen")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MoneyInState())

    /** Months to read for a trend chart and its average (Settings > Average duration). */
    private fun trendFetch(): Int = maxOf(CHART_MONTHS, Period.averageMonths + 1)

    /** #102: a chart's months from the first one with any money, but never fewer than six. */
    private fun List<MonthTotal>.forChart(): List<MonthTotal> {
        val first = indexOfFirst { it.totalPaise > 0 }
        val start = if (first < 0) size - TREND_MONTHS else minOf(first, size - TREND_MONTHS)
        return drop(start.coerceAtLeast(0))
    }


    // ---- Bank SMS ----

    private val smsAllowed = MutableStateFlow(SmsInbox.canRead(app))
    private val smsReading = MutableStateFlow(false)
    val smsReadingNow: StateFlow<Boolean> = smsReading.asStateFlow()

    val sms: StateFlow<SmsState> = combine(database, smsAllowed, smsReading) { db, allowed, reading -> Triple(db, allowed, reading) }
        .flatMapLatest { (db, allowed, reading) ->
            if (db == null) flowOf(SmsState(canRead = allowed, reading = reading))
            else combine(db.sms().counts(), db.sms().notUnderstood(), db.sms().skipped()) { counts, list, skipped ->
                SmsState(
                    canRead = allowed, reading = reading, added = counts?.added ?: 0, duplicates = counts?.duplicates ?: 0,
                    // R6a: when Aagaaru last read the inbox, not when the newest bank SMS came.
                    lastReadMillis = appSettings.lastSmsReadMillis.takeIf { it > 0 } ?: counts?.lastReadMillis, notUnderstood = list, ignored = counts?.ignored ?: 0,
                    reread = appSettings.lastReread,
                    skipped = skipped,
                )
            }
        }
        .orOnError(SmsState(), "Bank SMS screen")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SmsState())

    /** Called after the permission question and when the app comes back, since Don can change it in Settings. */
    fun smsPermissionChanged() {
        val now = SmsInbox.canRead(getApplication())
        val turnedOn = now && !smsAllowed.value
        smsAllowed.value = now
        if (turnedOn) readSms(quiet = false)
    }

    /** #118: a quiet SMS read when Aagaaru comes back to the screen, once the data is open. */
    fun readSmsOnReturn() {
        if (started && database.value != null) readSms(quiet = true)
    }

    /** Reads new bank SMS. [quiet] skips the message when nothing new came in. */
    fun readSms(quiet: Boolean = false) {
        if (smsReading.value || !SmsInbox.canRead(getApplication())) return
        smsReading.value = true
        viewModelScope.launch {
            runCatching {
                val from = repository.smsReadFrom()
                repository.syncSms(SmsInbox.read(getApplication(), from))
            }.onSuccess { r ->
                val parts = listOfNotNull(
                    if (r.added > 0) "Added ${r.added} from bank SMS" else null,
                    if (r.notUnderstood > 0) "${r.notUnderstood} not understood" else null,
                )
                if (parts.isNotEmpty()) _notice.value = parts.joinToString(", ")
                else if (!quiet) _notice.value = "No new bank SMS to add"
            }.onFailure {
                if (it is CancellationException) throw it
                crashLog.record("SMS read stopped", it)
                _notice.value = "Bank SMS could not be read just now."
            }
            smsReading.value = false
            checkBudgets()
        }
    }

    fun dismissSms(smsId: Long) = dataWork(null) { repository.dismissSms(smsId) }

    /** Teach me this SMS (A5). */
    fun teachSms(row: SmsSeenEntity, amountIndex: Int, amountPaise: Long, moneyIn: Boolean, merchant: String?, kind: String) =
        dataWork(
            when (kind) {
                com.inbakumar.finance.core.sms.TaughtSms.BILL -> "Saved as this card's bill. Messages worded like this update it from now on."
                com.inbakumar.finance.core.sms.TaughtSms.NOT_MONEY -> "Skipped. Messages worded like this are skipped from now on."
                else -> "Added. Messages worded like this are read from now on."
            },
        ) {
            repository.teachSms(row, amountIndex, amountPaise, moneyIn, merchant, kind)
        }

    // ---- Best card to use ----

    private var ruleBook: RewardRuleBook? = null
    private val _bestCard = MutableStateFlow(BestCardState())
    val bestCard: StateFlow<BestCardState> = _bestCard.asStateFlow()

    private fun rankCards(next: BestCardState) {
        _bestCard.value = next
        viewModelScope.launch {
            runCatching {
                val book = ruleBook ?: repository.cardRules()?.also { ruleBook = it }
                book?.let {
                    val (cycles, progress) = repository.cardCycles(it)
                    Ranked(it, BestCard.rank(it, next.place, next.amountRupees * 100, cycleSpends = cycles), progress)
                }
            }.onSuccess { ranked ->
                if (_bestCard.value != next) return@onSuccess
                val links = runCatching { repository.cardLinks().associateBy { it.cardId } }.getOrDefault(emptyMap())
                val digits = runCatching { repository.accountDigits() }.getOrDefault(emptyList())
                val mine = runCatching { repository.myCards() }.getOrDefault(com.inbakumar.finance.core.rewards.MyCards())
                _bestCard.value = if (ranked == null) {
                    next.copy(picks = emptyList(), needsRules = true, myCards = mine)
                } else {
                    next.copy(
                        picks = ranked.picks, rulesDate = ranked.book.draftDate, error = null, needsRules = false,
                        links = links, progress = ranked.progress, accountDigits = digits, myCards = mine,
                    )
                }
            }.onFailure {
                if (it is CancellationException) throw it
                crashLog.record("Best card error", it)
                _bestCard.value = next.copy(error = "The card rules could not be read.")
            }
        }
    }

    private data class Ranked(
        val book: com.inbakumar.finance.core.rewards.RewardRuleBook,
        val picks: List<CardPick>,
        val progress: Map<String, com.inbakumar.finance.core.rewards.CardProgress>,
    )

    fun openBestCard() { if (_bestCard.value.picks.isEmpty()) rankCards(_bestCard.value) }

    /** Links a card to its account digits and statement day (or unlinks it), then ranks again. */
    fun linkCard(cardId: String, last4: String?, statementDay: Int?) {
        viewModelScope.launch {
            runCatching { repository.setCardLink(cardId, last4, statementDay) }
                .onSuccess {
                    _notice.value = if (last4 == null) "Card unlinked" else "Card linked to ••$last4"
                    rankCards(_bestCard.value.copy())
                }
                .onFailure {
                    if (it is CancellationException) throw it
                    _notice.value = it.message?.takeIf { m -> m.length < 120 } ?: "That didn't save."
                }
        }
    }

    /** Don picked his card rules file: keep it on the phone and rank his cards with it. */
    fun cardRulesPicked(uri: Uri) {
        viewModelScope.launch {
            runCatching { repository.saveCardRules(uri) }
                .onSuccess {
                    ruleBook = null
                    rankCards(_bestCard.value.copy(needsRules = false, error = null))
                }
                .onFailure {
                    if (it is CancellationException) throw it
                    _bestCard.value = _bestCard.value.copy(error = "That file isn't a card rules file. Nothing was changed.")
                }
        }
    }
    /** Card names that start or contain what the user typed (#90). */
    fun searchCards(typed: String): List<com.inbakumar.finance.core.rewards.CardRules> =
        com.inbakumar.finance.core.rewards.MyCards.search(repository.cardCatalogue, typed).take(6)

    private fun changeMyCards(change: (com.inbakumar.finance.core.rewards.MyCards) -> com.inbakumar.finance.core.rewards.MyCards) {
        viewModelScope.launch {
            runCatching { repository.saveMyCards(change(repository.myCards())) }
                .onSuccess { ruleBook = null; rankCards(_bestCard.value.copy(error = null)) }
                .onFailure { if (it is CancellationException) throw it; _notice.value = "That card wasn't saved." }
        }
    }

    fun catalogueNames(): Map<String, String> = repository.cardCatalogue.cards.associate { it.id to it.name }

    fun addCatalogueCard(id: String) = changeMyCards { it.withCatalogue(id) }
    fun addOwnCard(name: String, percentBack: Double) = changeMyCards { it.withOwn(name, percentBack) }
    fun removeMyCard(idOrName: String) = changeMyCards { it.without(idOrName) }

    fun setBestCardPlace(place: Place) = rankCards(_bestCard.value.copy(place = place))
    fun setBestCardAmount(rupees: Long) = rankCards(_bestCard.value.copy(amountRupees = rupees.coerceIn(1, 10_000_000)))

    /** A typed shop name picks the place it most likely is; the place stays when no word matches. */
    fun setBestCardShop(text: String) {
        val cur = _bestCard.value
        val place = BestCard.placeForShop(text) ?: cur.place
        if (place == cur.place) _bestCard.value = cur.copy(shop = text) else rankCards(cur.copy(shop = text, place = place))
    }

    // ---- Subscriptions ----

    private val _subscriptions = MutableStateFlow(SubscriptionsState())
    val subscriptions: StateFlow<SubscriptionsState> = _subscriptions.asStateFlow()

    fun loadSubscriptions() {
        viewModelScope.launch {
            runCatching { repository.subscriptions() }
                .onSuccess { _subscriptions.value = SubscriptionsState(loading = false, rows = it) }
                .onFailure {
                    if (it is CancellationException) throw it
                    crashLog.record("Subscriptions error", it)
                    _subscriptions.value = SubscriptionsState(loading = false, error = "Subscriptions could not be worked out just now.")
                }
        }
    }

    // ---- Settings ----

    private val appSettings = AppSettings(app)
    private val _settings = MutableStateFlow(
        SettingsState(
            allowScreenshots = appSettings.allowScreenshots,
            hideAmounts = appSettings.hideAmounts,
            theme = appSettings.theme,
            palette = appSettings.palette,
            decoration = appSettings.decoration,
            fadeNonSpend = appSettings.fadeNonSpend,
            netOfRefunds = appSettings.netOfRefunds,
            aiBridgeOn = appSettings.aiBridgeOn,
            appLockOn = appSettings.appLockOn,
            widgetShowsAmounts = appSettings.widgetShowsAmounts,
            welcomeDone = appSettings.welcomeDone,
            ownerName = appSettings.ownerName,
            backupFolderName = appSettings.backupFolder?.let { SharedFolder.name(app, it) ?: "Picked folder" },
            backupPasswordSet = com.inbakumar.finance.app.datasafety.BackupFile.password(app) != null,
            lastBackupMillis = appSettings.lastBackupMillis,
            lastBackupBytes = appSettings.lastBackupBytes,
            folderName = appSettings.ilakyaFolder?.let { SharedFolder.name(app, it) ?: "Picked folder" },
            lastSharedMillis = appSettings.lastSharedMillis,
            emailImport = appSettings.emailImport,
            oldAppAnswered = appSettings.oldAppAnswered,
            monthStartDay = appSettings.monthStartDay,
            salaryEarlyDays = appSettings.salaryEarlyDays,
            averageMonths = appSettings.averageMonths,
            cashIsSpend = appSettings.cashIsSpend,
            setupDismissed = appSettings.setupDismissed,
        ),
    )
    val settings: StateFlow<SettingsState> = _settings.asStateFlow()

    private val _myAi = MutableStateFlow(
        MyAiState(appSettings.myAiOn, com.inbakumar.finance.core.ai.AiShare.App.of(appSettings.myAiApp), appSettings.automationOn),
    )
    /** My AI (#85, #94): off until the user turns it on; the switch also allows the automation action (#86). */
    val myAi: StateFlow<MyAiState> = _myAi.asStateFlow()

    fun setMyAiOn(on: Boolean) {
        appSettings.myAiOn = on
        if (!on) appSettings.automationOn = false
        _myAi.value = _myAi.value.copy(on = on, automation = on && _myAi.value.automation)
    }

    fun setMyAiApp(app: com.inbakumar.finance.core.ai.AiShare.App) {
        appSettings.myAiApp = app.key
        _myAi.value = _myAi.value.copy(app = app)
    }

    fun setAutomation(on: Boolean) {
        val allowed = on && _myAi.value.on
        appSettings.automationOn = allowed
        _myAi.value = _myAi.value.copy(automation = allowed)
    }


    init { AmountDisplay.hidden = appSettings.hideAmounts }

    init {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val where = com.inbakumar.finance.app.data.DatabaseKey.keyStorage()
            _settings.value = _settings.value.copy(keyStorage = where)
        }
    }

    fun setHideAmounts(hide: Boolean) {
        appSettings.hideAmounts = hide
        AmountDisplay.hidden = hide
        _settings.value = _settings.value.copy(hideAmounts = hide)
        com.inbakumar.finance.app.widget.SpendWidget.redraw(getApplication())
        com.inbakumar.finance.app.widget.TodayWidget.redraw(getApplication())
    }

    fun setWidgetShowsAmounts(show: Boolean) {
        appSettings.widgetShowsAmounts = show
        _settings.value = _settings.value.copy(widgetShowsAmounts = show)
        com.inbakumar.finance.app.widget.SpendWidget.redraw(getApplication())
        com.inbakumar.finance.app.widget.TodayWidget.redraw(getApplication())
    }

    fun setTheme(theme: String) {
        appSettings.theme = theme
        _settings.value = _settings.value.copy(theme = theme)
    }

    fun setPalette(palette: String) {
        appSettings.palette = palette
        _settings.value = _settings.value.copy(palette = palette)
    }

    fun setDecoration(decoration: String) {
        appSettings.decoration = decoration
        _settings.value = _settings.value.copy(decoration = decoration)
    }

    /** P6 (1.2.0): the AI bridge on or off. */
    fun setAiBridge(on: Boolean) {
        appSettings.aiBridgeOn = on
        _settings.value = _settings.value.copy(aiBridgeOn = on)
        _notice.value = if (on) "Your AI will be asked in the next daily summary" else "Your AI won't be asked any more"
        viewModelScope.launch { runCatching { repository.logChange(com.inbakumar.finance.core.health.ChangeLog.YOU, if (on) "AI sorting turned on" else "AI sorting turned off") } }
    }

    /** T16: turned on once Don retires the old app; Home's spend and meter then count refunds off. */
    fun setNetOfRefunds(on: Boolean) {
        appSettings.oldAppAnswered = true
        _settings.value = _settings.value.copy(oldAppAnswered = true)
        appSettings.netOfRefunds = on
        netOfRefunds.value = on
        _settings.value = _settings.value.copy(netOfRefunds = on)
        viewModelScope.launch {
            runCatching { repository.logChange(com.inbakumar.finance.core.health.ChangeLog.YOU, if (on) "Old app retired: totals after refunds, comparison hidden" else "Old app back in use: totals before refunds, comparison shown") }
        }
    }

    fun setFadeNonSpend(fade: Boolean) {
        appSettings.fadeNonSpend = fade
        _settings.value = _settings.value.copy(fadeNonSpend = fade)
    }

    /** Ends the on-phone welcome (#101). No account and no sign-in: the name stays on this phone. */
    fun finishWelcome(name: String) {
        val clean = name.trim().replace(Regex("\\s+"), " ").take(30)
        appSettings.ownerName = clean
        appSettings.welcomeDone = true
        _settings.value = _settings.value.copy(ownerName = clean, welcomeDone = true)
    }

    /** Settings > Show the welcome again. */
    fun showWelcomeAgain() {
        appSettings.welcomeDone = false
        _settings.value = _settings.value.copy(welcomeDone = false)
    }

    fun setAppLock(on: Boolean) {
        appSettings.appLockOn = on
        _settings.value = _settings.value.copy(appLockOn = on)
        com.inbakumar.finance.app.widget.SpendWidget.redraw(getApplication())
        com.inbakumar.finance.app.widget.TodayWidget.redraw(getApplication())
    }

    // ---- Backup, restore, CSV ----

    private fun backupNote(message: String?) { _settings.value = _settings.value.copy(backupMessage = message) }

    fun setBackupPassword(password: CharArray) {
        if (password.size < com.inbakumar.finance.core.datasafety.BackupCrypto.MIN_PASSWORD) {
            backupNote("Use at least 8 characters."); return
        }
        com.inbakumar.finance.app.datasafety.BackupFile.savePassword(getApplication(), password)
        password.fill(' ')
        _settings.value = _settings.value.copy(backupPasswordSet = true, backupMessage = "Backup password saved. Keep a copy in your password manager.")
        if (appSettings.backupFolder != null) backupNow()
    }

    fun setBackupFolder(uri: Uri) {
        appSettings.backupFolder = uri
        _settings.value = _settings.value.copy(backupFolderName = SharedFolder.name(getApplication(), uri) ?: "Picked folder")
        if (_settings.value.backupPasswordSet) backupNow()
    }

    fun backupNow() {
        val folder = appSettings.backupFolder ?: return backupNote("Choose a backup folder first.")
        if (_settings.value.backupWorking) return
        _settings.value = _settings.value.copy(backupWorking = true, backupMessage = null)
        viewModelScope.launch {
            runCatching { repository.backupNow(folder) }
                .onSuccess { size ->
                    _settings.value = _settings.value.copy(
                        backupWorking = false, lastBackupMillis = appSettings.lastBackupMillis, lastBackupBytes = size,
                        backupMessage = "Backup saved.",
                    )
                }
                .onFailure {
                    if (it is CancellationException) throw it
                    crashLog.record("Backup not written", it)
                    _settings.value = _settings.value.copy(backupWorking = false, backupMessage = it.message?.takeIf { m -> m.length < 120 } ?: "The backup wasn't written.")
                }
        }
    }

    private var restoreUri: Uri? = null
    private var restoreBytes: ByteArray? = null

    fun restoreFilePicked(uri: Uri, checkOnly: Boolean = false) {
        restoreUri = uri
        _settings.value = _settings.value.copy(restoreAsksPassword = true, restoreReady = null, backupMessage = null, restoreCheckOnly = checkOnly)
    }

    fun openRestore(password: CharArray) {
        val uri = restoreUri ?: return
        _settings.value = _settings.value.copy(backupWorking = true)
        viewModelScope.launch {
            runCatching { repository.openBackup(uri, password).also { password.fill(' ') } }
                .onSuccess { bytes ->
                    val summary = runCatching { com.inbakumar.finance.app.datasafety.BackupFile.summary(bytes) }.getOrNull()
                    // F24: a check only opens and counts; the bytes are not kept for a restore.
                    if (_settings.value.restoreCheckOnly) {
                        if (summary != null) appSettings.lastBackupCheck = AppSettings.BackupCheck(System.currentTimeMillis(), summary.createdAtMillis, summary.transactions)
                        restoreUri = null
                    } else restoreBytes = bytes
                    _settings.value = _settings.value.copy(
                        backupWorking = false, restoreAsksPassword = summary == null, restoreReady = summary,
                        backupMessage = if (summary == null) "This file isn't an Aagaaru backup." else null,
                    )
                }
                .onFailure {
                    if (it is CancellationException) throw it
                    _settings.value = _settings.value.copy(backupWorking = false, backupMessage = it.message ?: "That backup couldn't be opened.")
                }
        }
    }

    fun cancelRestore() {
        restoreUri = null; restoreBytes = null
        _settings.value = _settings.value.copy(restoreAsksPassword = false, restoreReady = null, restoreCheckOnly = false)
    }

    fun confirmRestore() {
        if (_settings.value.restoreCheckOnly) return cancelRestore()
        val bytes = restoreBytes ?: return
        _settings.value = _settings.value.copy(backupWorking = true, restoreReady = null)
        viewModelScope.launch {
            runCatching { repository.restoreBackup(bytes) }
                .onSuccess { n ->
                    restoreBytes = null; restoreUri = null
                    appSettings.dbSetAsideMillis = 0
                    _settings.value = _settings.value.copy(backupWorking = false, restoreAsksPassword = false, backupMessage = "Restored $n transactions.")
                    checkBudgets()
                    loadShopPictures()
                }
                .onFailure {
                    if (it is CancellationException) throw it
                    crashLog.record("Restore stopped", it)
                    _settings.value = _settings.value.copy(backupWorking = false, backupMessage = (it.message ?: "The restore didn't finish.") + " Nothing was changed.")
                }
        }
    }

    /** A CSV export waiting for the user to check its columns (A16). */
    data class StatementImport(
        val table: com.inbakumar.finance.core.importer.StatementCsv.Table,
        val mapping: com.inbakumar.finance.core.importer.StatementCsv.Mapping,
        val working: Boolean = false,
        val result: String? = null,
    )

    private val _statement = MutableStateFlow<StatementImport?>(null)
    val statement: StateFlow<StatementImport?> = _statement.asStateFlow()

    /** 1.3.0: the last statement or screenshot import, shown on Import with Undo and Add anyway. */
    private val _lastImport = MutableStateFlow<com.inbakumar.finance.app.data.FinanceRepository.ImportBatch?>(null)
    val lastImport: StateFlow<com.inbakumar.finance.app.data.FinanceRepository.ImportBatch?> = _lastImport.asStateFlow()

    private fun importDone(b: com.inbakumar.finance.app.data.FinanceRepository.ImportBatch) {
        _lastImport.value = b
        _notice.value = importSummary(b)
    }

    // ---- 1.4.0: card statement PDFs (C2 to C5) and what the Cards screen shows from them ----

    /** A card statement that needs its password typed; [wrong] after a password that didn't open it. */
    data class CardPasswordAsk(val uri: Uri?, val fileName: String?, val wrong: Boolean = false, val waiting: Int = 0)

    private val _cardPassword = MutableStateFlow<CardPasswordAsk?>(null)
    val cardPassword: StateFlow<CardPasswordAsk?> = _cardPassword.asStateFlow()
    private val _lastCardStatement = MutableStateFlow<com.inbakumar.finance.app.data.FinanceRepository.SavedCardStatement?>(null)
    val lastCardStatement: StateFlow<com.inbakumar.finance.app.data.FinanceRepository.SavedCardStatement?> = _lastCardStatement.asStateFlow()
    private val _cardInsights = MutableStateFlow<com.inbakumar.finance.app.data.FinanceRepository.CardInsights?>(null)
    val cardInsights: StateFlow<com.inbakumar.finance.app.data.FinanceRepository.CardInsights?> = _cardInsights.asStateFlow()

    /** Card statements in the Drive folder that wait for their password (C1). */
    fun statementsWaiting(): Int = AppSettings(getApplication()).statementsWaiting.size

    fun cardStatementPicked(uri: Uri, fileName: String?, password: String? = null) {
        viewModelScope.launch {
            runCatching { repository.cardStatement(uri, fileName, password) }
                .onSuccess { r ->
                    when (r) {
                        is com.inbakumar.finance.app.data.FinanceRepository.CardStatementFile.Added -> {
                            _cardPassword.value = null
                            _lastCardStatement.value = r.statement
                            importDone(r.batch)
                            loadCardInsights()
                        }
                        com.inbakumar.finance.app.data.FinanceRepository.CardStatementFile.NeedsPassword ->
                            _cardPassword.value = CardPasswordAsk(uri, fileName, wrong = password != null)
                        com.inbakumar.finance.app.data.FinanceRepository.CardStatementFile.NotAStatement -> {
                            _cardPassword.value = null
                            _notice.value = "That PDF has no statement text Aagaaru can read. A scanned statement can't be read yet."
                        }
                    }
                }
                .onFailure {
                    if (it is CancellationException) throw it
                    crashLog.record("Card statement not read", it)
                    _cardPassword.value = null
                    _notice.value = "That statement couldn't be read."
                }
        }
    }

    /** Opens the password box for the statements waiting in the Drive folder. */
    fun askWaitingStatementPassword() { _cardPassword.value = CardPasswordAsk(null, null, waiting = statementsWaiting()) }

    fun submitCardPassword(password: String) {
        val ask = _cardPassword.value ?: return
        if (ask.uri != null) { cardStatementPicked(ask.uri, ask.fileName, password); return }
        viewModelScope.launch {
            val read = runCatching { repository.retryWaitingStatements(password) }.getOrDefault(0)
            if (read == 0) _cardPassword.value = ask.copy(wrong = true)
            else { _cardPassword.value = null; _notice.value = "$read card statement${if (read == 1) "" else "s"} read from your Drive folder."; loadCardInsights() }
        }
    }

    fun cancelCardPassword() { _cardPassword.value = null }

    private val _reports14 = MutableStateFlow<com.inbakumar.finance.app.data.FinanceRepository.Reports?>(null)
    val reports14: StateFlow<com.inbakumar.finance.app.data.FinanceRepository.Reports?> = _reports14.asStateFlow()

    /** 1.4.0: this month's review, waterfall, Pareto, payment modes, buying pattern and quiet months. */
    fun loadReports14() {
        viewModelScope.launch {
            _reports14.value = runCatching { repository.reports() }.onFailure { if (it is CancellationException) throw it; crashLog.record("Reports error", it) }.getOrNull()
        }
    }

    fun loadCardInsights() {
        viewModelScope.launch { _cardInsights.value = runCatching { repository.cardInsights() }.getOrNull() }
    }

    fun forgetStatementPasswords() { repository.forgetStatementPasswords(); _notice.value = "Statement passwords removed from this phone." }

    /** 1.3.0 (I1): a UPI statement (Excel or CSV) is added at once; any other table goes to the column picker. */
    fun statementPicked(uri: Uri) {
        val app = getApplication<Application>()
        val name = runCatching {
            app.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull()
        val pdf = app.contentResolver.getType(uri)?.contains("pdf") == true || name?.lowercase()?.endsWith(".pdf") == true
        if (pdf) { cardStatementPicked(uri, name); return }
        viewModelScope.launch {
            runCatching { repository.readStatementFile(uri) }
                .onSuccess { r ->
                    when (r) {
                        is com.inbakumar.finance.app.data.FinanceRepository.StatementFile.Added -> importDone(r.batch)
                        is com.inbakumar.finance.app.data.FinanceRepository.StatementFile.Table -> {
                            val t = r.table
                            if (t.header.size < 2 || t.rows.isEmpty()) _notice.value = "That file has no rows Aagaaru can read."
                            else _statement.value = StatementImport(t, com.inbakumar.finance.core.importer.StatementCsv.guess(t.header))
                        }
                    }
                }
                .onFailure {
                    if (it is CancellationException) throw it
                    crashLog.record("Statement not read", it)
                    _notice.value = it.message ?: "That file couldn't be read."
                }
        }
    }

    /** 1.3.0 (I3): screenshot payments waiting on Don's check list, each with what the repeat check said. */
    data class ScreenshotCheck(
        val working: Boolean = true,
        val results: List<com.inbakumar.finance.core.importer.ImportMatch.Result> = emptyList(),
        val ticked: Set<Int> = emptySet(),
        val pictures: Int = 0,
        val unreadPictures: Int = 0,
        /** 1.3.1 (I7): what the phone read in the screenshots, shown when no payment is found. */
        val seenLines: Int = 0,
        val seenAmounts: Int = 0,
        val seenDates: Int = 0,
    )

    private val _screenshots = MutableStateFlow<ScreenshotCheck?>(null)
    val screenshots: StateFlow<ScreenshotCheck?> = _screenshots.asStateFlow()

    fun screenshotsPicked(uris: List<Uri>) {
        if (uris.isEmpty()) return
        _screenshots.value = ScreenshotCheck(working = true, pictures = uris.size)
        viewModelScope.launch {
            val found = ArrayList<com.inbakumar.finance.core.importer.Found>()
            var unread = 0
            var seenLines = 0
            var seenAmounts = 0
            var seenDates = 0
            for (u in uris.take(20)) {
                val r = runCatching { com.inbakumar.finance.app.importer.ScreenshotReader.read(getApplication<Application>(), u, repository.zone) }
                r.onSuccess {
                    found += it.found
                    if (it.found.isEmpty()) unread++
                    seenLines += it.seen.lines; seenAmounts += it.seen.amounts; seenDates += it.seen.dates
                }.onFailure {
                    if (it is CancellationException) throw it
                    crashLog.record("Screenshot not read", it)
                    unread++
                }
            }
            // Two screenshots of one screen show the same payments: keep each once.
            val once = found.distinctBy { listOf(it.date, it.time, it.amountPaise, it.moneyIn, it.name) }
            runCatching { repository.checkFound(once) }
                .onSuccess { res ->
                    // An amount whose rupee sign wasn't read may be off, so it waits unticked (I7).
                    val ticked = res.indices.filter { res[it].verdict != com.inbakumar.finance.core.importer.ImportMatch.Verdict.SURE && !res[it].found.amountDoubt }.toSet()
                    _screenshots.value = ScreenshotCheck(false, res, ticked, uris.size, unread, seenLines, seenAmounts, seenDates)
                }
                .onFailure {
                    if (it is CancellationException) throw it
                    _screenshots.value = null
                    _notice.value = "Those screenshots couldn't be checked."
                }
        }
    }

    fun tickScreenshotRow(index: Int, on: Boolean) {
        val s = _screenshots.value ?: return
        _screenshots.value = s.copy(ticked = if (on) s.ticked + index else s.ticked - index)
    }

    fun cancelScreenshots() { _screenshots.value = null }

    fun addScreenshotRows() {
        val s = _screenshots.value ?: return
        _screenshots.value = s.copy(working = true)
        viewModelScope.launch {
            runCatching { repository.addFound(s.results.map { it.found }, com.inbakumar.finance.app.data.ORIGIN_SCREENSHOT, only = s.ticked) }
                .onSuccess { b -> _screenshots.value = null; importDone(b) }
                .onFailure {
                    if (it is CancellationException) throw it
                    crashLog.record("Screenshot rows not added", it)
                    _screenshots.value = s.copy(working = false)
                    _notice.value = "Nothing was added."
                }
        }
    }

    fun undoImport(batchId: String) {
        viewModelScope.launch {
            runCatching { repository.undoImport(batchId) }
                .onSuccess { n ->
                    _notice.value = if (n == 0) "Nothing to undo." else "Took out the $n entries that import added."
                    _lastImport.value = repository.importBatches().firstOrNull { it.id == batchId }
                }
                .onFailure { if (it is CancellationException) throw it; _notice.value = "That didn't undo." }
        }
    }

    fun addSkippedAnyway(batchId: String, index: Int) {
        viewModelScope.launch {
            runCatching { repository.addSkippedAnyway(batchId, index) }
                .onSuccess { ok ->
                    _notice.value = if (ok) "Added as a separate payment" else "That was already added."
                    _lastImport.value = repository.importBatches().firstOrNull { it.id == batchId }
                }
                .onFailure { if (it is CancellationException) throw it; _notice.value = "That didn't save." }
        }
    }

    fun setStatementMapping(m: com.inbakumar.finance.core.importer.StatementCsv.Mapping) {
        _statement.value = _statement.value?.copy(mapping = m, result = null)
    }

    fun cancelStatement() { _statement.value = null }

    fun importStatement() {
        val s = _statement.value ?: return
        _statement.value = s.copy(working = true)
        viewModelScope.launch {
            runCatching { repository.importStatement(s.table, s.mapping) }
                .onSuccess { b ->
                    _statement.value = null
                    importDone(b)
                }
                .onFailure {
                    if (it is CancellationException) throw it
                    crashLog.record("CSV import stopped", it)
                    _statement.value = s.copy(working = false, result = "Import stopped. Nothing was added.")
                }
        }
    }

    /** The PDF report to [uri] (#93). */
    fun writePdfReport(uri: Uri) = dataWork(null) {
        val pages = repository.writePdfReport(uri)
        _notice.value = "Report saved, $pages pages"
    }

    /** All transactions ([month] null) or one month, to CSV at [uri]. */
    fun exportCsv(uri: Uri, month: YearMonth?, excel: Boolean = false) = dataWork(null) {
        val n = repository.exportCsv(uri, month, excel)
        _notice.value = "Exported $n transactions"
    }

    fun setAllowScreenshots(allow: Boolean) {
        appSettings.allowScreenshots = allow
        _settings.value = _settings.value.copy(allowScreenshots = allow)
    }

    /** Don picked a folder for Ilakya; the activity has already kept the permission to use it. */
    fun setIlakyaFolder(uri: Uri) {
        appSettings.ilakyaFolder = uri
        _settings.value = _settings.value.copy(folderName = SharedFolder.name(getApplication(), uri) ?: "Picked folder")
        shareWithIlakya()
    }

    /** Stops sharing. Returns the folder so the activity can let go of its permission. */
    fun stopSharing(): Uri? {
        val old = appSettings.ilakyaFolder
        appSettings.ilakyaFolder = null
        _settings.value = _settings.value.copy(folderName = null)
        return old
    }

    fun shareWithIlakya() {
        val folder = appSettings.ilakyaFolder ?: return
        if (_settings.value.sharing) return
        _settings.value = _settings.value.copy(sharing = true)
        viewModelScope.launch {
            runCatching { repository.shareWithIlakya(folder) }
                .onSuccess { r ->
                    val parts = listOfNotNull(
                        if (r.emailsMatched > 0) "${r.emailsMatched} bank emails added detail" else null,
                        if (r.emailsAdded > 0) "${r.emailsAdded} spends added from email" else null,
                    )
                    _notice.value = (listOf("Daily summary written") + parts).joinToString(", ")
                }
                .onFailure {
                    if (it is CancellationException) throw it
                    crashLog.record("Ilakya share stopped", it)
                    _notice.value = "Couldn't write to the shared folder. Pick it again in Settings."
                }
            _settings.value = _settings.value.copy(sharing = false, lastSharedMillis = appSettings.lastSharedMillis, emailImport = appSettings.emailImport)
        }
    }

    // ---- 0.7.0: counting settings, classes, own accounts, app comparison, setup ----

    fun setMonthStartDay(day: Int) {
        appSettings.monthStartDay = day
        periodChanged()
    }

    fun setSalaryEarlyDays(days: Int) {
        appSettings.salaryEarlyDays = days
        periodChanged()
    }

    fun setAverageMonths(months: Int) {
        appSettings.averageMonths = months
        periodChanged()
    }

    fun setCashIsSpend(on: Boolean) {
        appSettings.cashIsSpend = on
        periodChanged()
    }

    private fun periodChanged() {
        appSettings.applyPeriod()
        _settings.value = _settings.value.copy(
            monthStartDay = appSettings.monthStartDay, averageMonths = appSettings.averageMonths, cashIsSpend = appSettings.cashIsSpend,
            salaryEarlyDays = appSettings.salaryEarlyDays,
        )
        txMonth.value = repository.thisMonth()
        expensesMonth.value = repository.thisMonth()
        periodTick.value = periodTick.value + 1
        checkBudgets()
    }

    fun dismissSetup() {
        appSettings.setupDismissed = true
        _settings.value = _settings.value.copy(setupDismissed = true)
    }

    fun showSetupAgain() {
        appSettings.setupDismissed = false
        _settings.value = _settings.value.copy(setupDismissed = false)
    }

    /** Don's Regular or Exceptional choice for one spend; [wholeShop] makes it the rule for the shop. */
    fun setRegularity(t: TransactionEntity, regularity: Regularity?, wholeShop: Boolean) =
        dataWork(if (regularity == null) "Choice cleared" else regularity.label + if (wholeShop) " for every spend here" else "") {
            repository.setRegularity(t.id, regularity?.name, wholeShop)
        }

    fun setCategoryRegularity(category: String, regularity: Regularity?) =
        dataWork(null) { repository.setCategoryRegularity(category, regularity?.name) }

    fun removeShopRule(merchantKey: String) = dataWork("Shop rule removed") { repository.removeShopRule(merchantKey) }

    /** E4 (1.1.1): every spend at this shop, earlier and later, goes in [category]. */
    fun alwaysCategoryForShop(merchant: String, category: String) {
        viewModelScope.launch {
            runCatching { repository.alwaysCategoryForShop(merchant, category) }
                .onSuccess { n -> _notice.value = if (n > 1) "$n spends at this shop are now in $category, and later ones will be" else "Later spends at this shop go in $category" }
                .onFailure { if (it is CancellationException) throw it; _notice.value = it.message ?: "That didn't save." }
        }
    }

    fun removeShopCategoryRule(key: String) = dataWork("Removed. Spends already moved stay where they are.") { repository.removeShopCategoryRule(key) }

    /** Marks the payee of [t] as Don's own or family account: its spends become transfers. */
    fun markOwnPayee(t: TransactionEntity) {
        viewModelScope.launch {
            runCatching { repository.markOwnPayee(t.id) }
                .onSuccess { n -> _notice.value = if (n == 1) "Marked as a transfer to your own account" else "$n entries are now transfers to your own account" }
                .onFailure {
                    if (it is CancellationException) throw it
                    _notice.value = it.message?.takeIf { m -> m.length < 120 } ?: "That didn't save."
                }
            checkBudgets()
        }
    }

    fun removeOwnPayee(payeeKey: String) = dataWork("Removed. Entries already changed stay transfers.") { repository.removeOwnPayee(payeeKey) }

    private val rulesFlow = dbFlow.flatMapLatest { db ->
        if (db == null) flowOf(Triple(emptyList<com.inbakumar.finance.app.data.PayeeRuleEntity>(), emptyList<com.inbakumar.finance.app.data.ClassRuleEntity>(), emptyList<com.inbakumar.finance.app.data.CategoryRuleEntity>()))
        else combine(db.rules().payeeRules(), db.rules().classRules(), db.reference().shopCategoryRules()) { a, b, c -> Triple(a, b, c) }
    }

    /** Settings with the rule lists filled in. */
    val settingsWithRules: StateFlow<SettingsState> = combine(_settings, rulesFlow) { st, (payees, shops, categories) ->
        st.copy(ownPayees = payees, shopRules = shops, shopCategories = categories)
    }
        .orOnError(SettingsState(), "Settings rules")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsState())

    private val _comparison = MutableStateFlow(ComparisonState())
    val comparison: StateFlow<ComparisonState> = _comparison.asStateFlow()

    fun loadComparison(select: YearMonth? = _comparison.value.selected) {
        _comparison.value = _comparison.value.copy(loading = true, error = null)
        viewModelScope.launch {
            runCatching { repository.otherAppComparison() to (repository.lastBackupImportMillis() != null) }
                .onSuccess { (months, has) ->
                    val pick = select ?: months.lastOrNull { it.differencePaise != 0L }?.month ?: months.lastOrNull()?.month
                    _comparison.value = ComparisonState(loading = false, months = months, selected = pick, hasOtherApp = has)
                }
                .onFailure {
                    if (it is CancellationException) throw it
                    crashLog.record("Comparison error", it)
                    _comparison.value = ComparisonState(loading = false, error = "The comparison could not be worked out.")
                }
        }
    }

    // ---- 0.15.0: Net worth screen and the Home dashboard (F11, F12, F15, F23, G14, G19) ----

    private val _wealth = MutableStateFlow(WealthState())
    val wealth: StateFlow<WealthState> = _wealth.asStateFlow()

    fun loadWealth() {
        viewModelScope.launch {
            runCatching { repository.wealth() to repository.dashboard() }
                .onSuccess { (w, d) ->
                    val plans = runCatching { repository.plansView() }.onFailure { if (it is CancellationException) throw it; crashLog.record("Plans error", it) }.getOrNull()
                    _wealth.value = WealthState(loading = false, wealth = w, dashboard = d, plans = plans)
                }
                .onFailure {
                    if (it is CancellationException) throw it
                    crashLog.record("Net worth error", it)
                    _wealth.value = _wealth.value.copy(loading = false, error = "Net worth could not be worked out just now.")
                }
        }
    }

    private fun changeWealth(what: String, change: (com.inbakumar.finance.core.wealth.Wealth) -> com.inbakumar.finance.core.wealth.Wealth) {
        viewModelScope.launch {
            runCatching { repository.updateWealth(what, change) }
                .onSuccess { _notice.value = what; loadWealth() }
                .onFailure {
                    if (it is CancellationException) throw it
                    crashLog.record("Net worth not saved", it)
                    _notice.value = "That didn't save."
                }
        }
    }

    val wealthActions = WealthActions(
        onSaveAsset = { a -> changeWealth("Saved ${a.name}") { w -> w.copy(assets = w.assets.filterNot { it.id == a.id } + a) } },
        onRemoveAsset = { id -> changeWealth("Removed") { w -> w.copy(assets = w.assets.filterNot { it.id == id }) } },
        onSaveLoan = { l -> changeWealth("Saved ${l.name}") { w -> w.copy(loans = w.loans.filterNot { it.id == l.id } + l) } },
        onRemoveLoan = { id -> changeWealth("Removed") { w -> w.copy(loans = w.loans.filterNot { it.id == id }) } },
        onSavePolicy = { p -> changeWealth("Saved ${p.name}") { w -> w.copy(policies = w.policies.filterNot { it.id == p.id } + p) } },
        onRemovePolicy = { id -> changeWealth("Removed") { w -> w.copy(policies = w.policies.filterNot { it.id == id }) } },
        onSavingsTarget = { t, warn ->
            appSettings.savingsTargetPercent = t
            appSettings.savingsWarnPercent = warn
            _notice.value = "Savings target saved"
            loadWealth()
        },
        onGoldRate = { paise ->
            runCatching { repository.typeGoldRate(paise, LocalDate.now(repository.zone).toEpochDay()) }
                .onSuccess { _notice.value = "Gold rate saved for today"; loadWealth() }
                .onFailure { _notice.value = it.message ?: "That didn't save." }
        },
        // P22 (1.2.0): money owed back.
        onSaveOwed = { o -> changeWealth("Saved ${o.what}") { w -> w.copy(owed = w.owed.filterNot { it.id == o.id } + o) } },
        onRemoveOwed = { id -> changeWealth("Removed") { w -> w.copy(owed = w.owed.filterNot { it.id == id }) } },
        onOwedArrived = { id ->
            val day = LocalDate.now(repository.zone).toEpochDay()
            changeWealth("Marked as arrived") { w -> w.copy(owed = w.owed.map { if (it.id == id) it.copy(receivedEpochDay = day, receivedKey = null) else it }) }
        },
        onOwedNotArrived = { id ->
            viewModelScope.launch {
                runCatching { repository.reopenOwed(id) }
                    .onSuccess { _notice.value = "Back on the list; that payment won't be matched to it again"; loadWealth() }
                    .onFailure { if (it is CancellationException) throw it; _notice.value = "That didn't save." }
            }
        },
        // 1.4.0 (P17, P21): goals and the year to be free to stop working.
        onSaveGoal = { g -> changeWealth("Saved ${g.name}") { w -> w.copy(goals = w.goals.filterNot { it.id == g.id } + g) } },
        onRemoveGoal = { id -> changeWealth("Removed") { w -> w.copy(goals = w.goals.filterNot { it.id == id }) } },
        onFreedomYear = { y -> changeWealth(if (y == null) "Year removed" else "Saved: free by $y") { w -> w.copy(freedom = w.freedom.copy(byYear = y)) } },
    )

    // ---- 1.2.0: Investments (P16, P19, P20) ----

    private val _invest = MutableStateFlow(InvestState())
    val invest: StateFlow<InvestState> = _invest.asStateFlow()

    fun loadInvestments() {
        viewModelScope.launch {
            runCatching { repository.investments() }
                .onSuccess { _invest.value = InvestState(loading = false, view = it) }
                .onFailure {
                    if (it is CancellationException) throw it
                    crashLog.record("Investments error", it)
                    _invest.value = _invest.value.copy(loading = false, error = "Investments could not be worked out just now.")
                }
        }
    }

    private fun changeInvestments(what: String, change: (com.inbakumar.finance.core.wealth.Wealth) -> com.inbakumar.finance.core.wealth.Wealth) {
        viewModelScope.launch {
            runCatching { repository.updateWealth(what, change) }
                .onSuccess { _notice.value = what; loadInvestments() }
                .onFailure {
                    if (it is CancellationException) throw it
                    crashLog.record("Investments not saved", it)
                    _notice.value = "That didn't save."
                }
        }
    }

    val investActions = InvestActions(
        onSaveHolding = { h -> changeInvestments("Saved ${h.name}") { w -> w.copy(holdings = w.holdings.filterNot { it.id == h.id } + h) } },
        onRemoveHolding = { id -> changeInvestments("Removed") { w -> w.copy(holdings = w.holdings.filterNot { it.id == id }) } },
        onSaveTargets = { t -> changeInvestments(if (t == null) "Target mix removed" else "Target mix saved") { w -> w.copy(targets = t) } },
    )

    /** P6 (1.2.0): undoes what Don's AI changed in the last 7 days. */
    fun undoAiChanges() {
        viewModelScope.launch {
            runCatching { repository.undoAiChanges(System.currentTimeMillis() - 7L * 86_400_000L) }
                .onSuccess { n -> _notice.value = if (n == 0) "Nothing to undo." else "Undid $n changes by your AI."; loadDataHealth() }
                .onFailure {
                    if (it is CancellationException) throw it
                    crashLog.record("Undo AI failed", it)
                    _notice.value = "That didn't undo."
                }
        }
    }

    private val _dataHealth = MutableStateFlow(DataHealthState())
    val dataHealth: StateFlow<DataHealthState> = _dataHealth.asStateFlow()

    /** Data health (F26): job times, balance check, quiet banks and time on screen. Reads only. */
    /** 1.1.1: undoes the fixes made to saved entries, then shows Data health again. */
    fun undoMoneyFixes() {
        viewModelScope.launch {
            runCatching { repository.undoMoneyFixes() }
                .onSuccess { n -> _notice.value = if (n == 0) "Nothing to undo." else "Undid $n fixes."; loadDataHealth(); loadWealth() }
                .onFailure {
                    if (it is CancellationException) throw it
                    crashLog.record("Undo fixes failed", it)
                    _notice.value = "That didn't undo."
                }
        }
    }

    fun loadDataHealth() {
        _dataHealth.value = _dataHealth.value.copy(loading = true, error = null)
        viewModelScope.launch {
            runCatching { repository.dataHealth() }
                .onSuccess { _dataHealth.value = DataHealthState(loading = false, health = it) }
                .onFailure {
                    if (it is CancellationException) throw it
                    crashLog.record("Data health error", it)
                    _dataHealth.value = DataHealthState(loading = false, error = "The checks could not be run just now.")
                }
        }
    }

    /** F25: compares Aagaaru's own reads with another app's backup file. Nothing is imported or changed. */
    fun compareWithFile(uri: Uri) {
        _comparison.value = ComparisonState(loading = true, fromFile = true)
        viewModelScope.launch {
            runCatching { repository.compareWithBackupFile(uri) }
                .onSuccess { months ->
                    val pick = months.lastOrNull { it.onlyInAagaaru.isNotEmpty() || it.onlyInOther.isNotEmpty() }?.month ?: months.lastOrNull()?.month
                    _comparison.value = ComparisonState(loading = false, months = months, selected = pick, fromFile = true)
                }
                .onFailure {
                    if (it is CancellationException) throw it
                    crashLog.record("Compare file error", it)
                    _comparison.value = ComparisonState(
                        loading = false, fromFile = true,
                        error = (it as? IllegalArgumentException)?.message ?: "That file could not be compared. Is it the other app's backup file?",
                    )
                }
        }
    }

    fun selectComparisonMonth(month: YearMonth) { _comparison.value = _comparison.value.copy(selected = month) }

    /** Fills Aagaaru from bank SMS alone, from [from] on: the start for Don without a backup file. */
    fun startFromSms(from: LocalDate) {
        if (smsReading.value || !SmsInbox.canRead(getApplication())) {
            _notice.value = "Allow SMS reading first."
            return
        }
        smsReading.value = true
        viewModelScope.launch {
            runCatching {
                val fromMillis = from.atStartOfDay(repository.zone).toInstant().toEpochMilli()
                repository.syncSms(SmsInbox.read(getApplication(), fromMillis, limit = 20_000))
            }.onSuccess { r ->
                _notice.value = "Read your bank SMS from " + from.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy")) +
                    ": added ${r.added}" + if (r.notUnderstood > 0) ", ${r.notUnderstood} not understood" else ""
            }.onFailure {
                if (it is CancellationException) throw it
                crashLog.record("SMS start read stopped", it)
                _notice.value = "Bank SMS could not be read just now."
            }
            smsReading.value = false
            checkBudgets()
        }
    }

    /** What the health banner shows: each thing that quietly stopped, with where to fix it. */
    private fun healthIssues(transactionCount: Int): List<HealthIssue> {
        val app = getApplication<Application>()
        val now = System.currentTimeMillis()
        val day = 86_400_000L
        val out = ArrayList<HealthIssue>()
        if (recoverableEnding != null) {
            out += HealthIssue("Your earlier data can be opened again. Tap to bring it back; today's data is kept aside.", "bring_back")
        } else if (appSettings.dbSetAsideMillis > 0) {
            out += HealthIssue(
                "Your saved data couldn't be opened on this phone, so Aagaaru started empty. The old copy is kept. Restore your latest backup in Settings.",
                "settings",
            )
        }
        if (SmsInbox.canRead(app) && appSettings.lastSmsReadMillis in 1 until now - day) {
            out += HealthIssue("Bank SMS haven't been read for over a day. Allow Aagaaru to run in the background.", "setup")
        }
        // N20: the email feed writes a new file every morning; one over 26 hours old means it stopped.
        appSettings.emailImport?.let { e ->
            if (appSettings.ilakyaFolder != null && e.fileMillis > 0 && e.fileMillis < now - 26 * 3_600_000L) {
                out += HealthIssue("The email file is over 26 hours old. Check that your daily email task is still running.", "settings")
            }
        }
        if (appSettings.ilakyaFolder != null && appSettings.ilakyaFailedMillis > 0) {
            out += HealthIssue("The last daily summary couldn't be written. Pick the folder again.", "settings")
        }
        if (transactionCount > 0) {
            val last = appSettings.lastBackupMillis
            when {
                appSettings.backupFolder == null || last == 0L -> out += HealthIssue("No backup yet. Set a backup password and folder.", "settings")
                last < now - 7 * day -> out += HealthIssue("Your last backup is over 7 days old.", "settings")
            }
        }
        return out
    }

    /** Deletes all of Aagaaru's data on this phone (audit E17), then calls [then] to restart the app. */
    fun deleteAllData(then: () -> Unit) {
        viewModelScope.launch {
            runCatching { repository.deleteAllData() }
                .onSuccess { then() }
                .onFailure {
                    if (it is CancellationException) throw it
                    _settings.value = _settings.value.copy(backupMessage = "Not everything could be deleted. Try again.")
                }
        }
    }

    private var started = false

    /**
     * Opens Aagaaru's data on screen. Called when the app is unlocked (or the lock is off), so
     * nothing is read into the screens before the fingerprint or PIN (audit E14). Background work
     * (bank SMS, backups, the daily summary) still runs while locked, as before.
     */
    fun start() {
        if (started) return
        started = true
        viewModelScope.launch {
            runCatching { repository.database() }
                .onSuccess {
                    // X1: data set aside before 0.12.0 whose key works again can come back (Home offers it).
                    runCatching { recoverableEnding = repository.recoverableSetAside() }
                    database.value = it
                    runCatching { repository.tidyOnce() }.onFailure { e -> crashLog.record("Name clean-up stopped", e) }
                    runCatching { repository.checkMoneyInOnce() }.onFailure { e -> crashLog.record("Money-in check stopped", e) }
                    runCatching { repository.checkBillsPaid() }.onFailure { e -> crashLog.record("Bill check stopped", e) }
                    // N21: read a new email file on opening, at most once an hour.
                    appSettings.ilakyaFolder?.let { folder ->
                        if ((appSettings.emailImport?.atMillis ?: 0L) < System.currentTimeMillis() - 3_600_000L) {
                            runCatching { repository.readEmailFile(folder) }.onFailure { e -> crashLog.record("Email file read stopped", e) }
                        }
                    }
                    checkBudgets(); readSms(quiet = true)
                }
                .onFailure { e ->
                    if (e is CancellationException) throw e
                    crashLog.record("Database open stopped", e)
                    openError.value = if (e is com.inbakumar.finance.app.data.DatabaseKey.KeyUnavailableException) {
                        "Your data couldn't be opened just now. Nothing was changed. Try again in a moment."
                    } else {
                        "Your data couldn't be opened. Nothing was changed."
                    }
                }
        }
    }

    /** Data set aside earlier that can be opened again (X1), or null. */
    @Volatile private var recoverableEnding: String? = null

    /** Try again after the data couldn't be opened (X1): nothing was changed, so this is safe. */
    fun retryOpen() {
        openError.value = null
        started = false
        start()
    }

    /** Sets today's unreadable data aside, never deleting it, and restarts empty (X1). */
    fun startEmptyKeepingData(then: () -> Unit) {
        viewModelScope.launch {
            runCatching { repository.startEmptyKeepingData() }
                .onSuccess { then() }
                .onFailure {
                    if (it is CancellationException) throw it
                    crashLog.record("Start empty stopped", it)
                    openError.value = "Couldn't set the data aside, so nothing was changed. Try again."
                }
        }
    }

    /** Brings back data set aside earlier (X1); today's data is set aside, not deleted. Restarts the app. */
    fun bringBackSetAside(then: () -> Unit) {
        val ending = recoverableEnding ?: return
        viewModelScope.launch {
            runCatching { repository.bringBackSetAside(ending) }
                .onSuccess { then() }
                .onFailure {
                    if (it is CancellationException) throw it
                    crashLog.record("Bring back stopped", it)
                    _settings.value = _settings.value.copy(backupMessage = "Couldn't bring the earlier data back. Nothing was deleted.")
                }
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
        const val HOME_LATEST = 3
        const val HOME_BILLS = 3
        const val TREND_MONTHS = 6
        /** How far back the charts' arrows reach (#102). */
        const val CHART_MONTHS = 24
        /** Search reaches back through all of Don's history; this only keeps a very broad search quick. */
        const val SEARCH_LIMIT = 5_000
    }
}

private data class TxArgs(
    val db: FinanceDatabase?,
    val month: YearMonth,
    val query: String,
    val quick: QuickFilter,
    val kinds: KindFilter,
    val filters: SearchFilters,
)

/** 1.3.0: one line on what an import did, for the notice. */
internal fun importSummary(b: com.inbakumar.finance.app.data.FinanceRepository.ImportBatch): String = buildList {
    add("Added ${b.addedCount}")
    if (b.skipped.isNotEmpty()) add("${b.skipped.size} already in Aagaaru")
    if (b.maybeCount > 0) add("${b.maybeCount} to check on Review")
    if (b.unreadable > 0) add("${b.unreadable} not read")
}.joinToString(", ")

