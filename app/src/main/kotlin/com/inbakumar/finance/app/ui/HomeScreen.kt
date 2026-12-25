package com.inbakumar.finance.app.ui

import androidx.compose.foundation.background
import com.inbakumar.finance.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inbakumar.finance.app.data.BillEntity
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * Home, in this order: Expenses, Budgets, Latest transactions, Cash and Accounts, Bills.
 * Each card's link opens the full screen for it. Aagaaru's own look, words and icons.
 */
@Composable
fun HomeScreen(
    state: HomeState,
    zone: ZoneId,
    onViewCharts: () -> Unit,
    onManageBudgets: () -> Unit,
    onViewTransactions: () -> Unit,
    onOpenTransaction: (Long) -> Unit,
    onCash: () -> Unit,
    onAccounts: () -> Unit,
    onViewBills: () -> Unit,
    onBillPaid: (Long) -> Unit,
    onImport: () -> Unit,
    onReview: () -> Unit,
    modifier: Modifier = Modifier,
    smsCanRead: Boolean = true,
    onTurnOnSms: () -> Unit = {},
    onSmsSettings: () -> Unit = {},
    smsNotUnderstood: Int = 0,
    /** #118: when bank SMS were last read, and a button to read them now. */
    smsLastRead: Long? = null,
    smsReading: Boolean = false,
    onReadSmsNow: () -> Unit = {},
    onOpenSms: () -> Unit = {},
    onFixHealth: (String) -> Unit = {},
    /** X1: the data couldn't be opened. Try again changes nothing; Start empty sets the data aside. */
    onRetryOpen: () -> Unit = {},
    onStartEmpty: () -> Unit = {},
    setupDone: Int = 0,
    setupTotal: Int = 0,
    showSetup: Boolean = false,
    onSetup: () -> Unit = {},
    onClassify: () -> Unit = {},
    questions: List<com.inbakumar.finance.core.questions.Question> = emptyList(),
    onAnswer: (com.inbakumar.finance.core.questions.Question, String) -> Unit = { _, _ -> },
    /** Opens Expenses at a month touched on the Home chart (#88, #89). */
    onExpensesMonth: (java.time.YearMonth) -> Unit = { onViewCharts() },
    /** Opens what an insight line is about (#89). */
    onInsight: ((com.inbakumar.finance.core.insights.InsightLine) -> Unit)? = null,
    /** Opens the money-in screen from the meter (S35, #89). */
    onMoneyIn: (() -> Unit)? = null,
    /** The name from the welcome (#101); empty shows no greeting. */
    ownerName: String = "",
    /** F23 (0.15.0): net worth, savings rate, dues and flags for the dashboard card. */
    dashboard: com.inbakumar.finance.app.data.Dashboard? = null,
    onWealth: () -> Unit = {},
    /** 0.18.0: opens the one Questions inbox. */
    onQuestions: () -> Unit = onReview,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Spacer(Modifier.height(4.dp)) }
        // HD-01: greeting by the time of day, and the money month's dates.
        if (ownerName.isNotEmpty()) item { HomeGreeting(ownerName, state.periodLabel ?: monthTitle(state.month), zone) }
        if (state.health.isNotEmpty() && !state.loading) item { HealthBanner(state.health, onFixHealth) }
        if (!smsCanRead && !state.loading && state.error == null) item { SmsTurnOnCard(onTurnOnSms, onSmsSettings) }
        if (showSetup && setupTotal > 0 && setupDone < setupTotal && !state.loading) item { SetupCard(setupDone, setupTotal, onSetup) }
        when {
            state.error != null -> item {
                Group {
                    GroupRow(state.error, "", subtitle = "Your data stays on this phone.")
                    GroupRow("Try again", "", onClick = onRetryOpen)
                    GroupRow("Start empty, keep this data aside", "", subtitle = "Only if Try again keeps failing", divider = false, onClick = onStartEmpty)
                }
            }
            state.loading -> item { Group { GroupRow("Opening your data…", "", divider = false) } }
            state.transactionCount == 0 -> item { EmptyHome(onImport, onSetup) }
            else -> {
                // HD-02 to HD-05: the four figures that answer "where do I stand?", above the fold.
                item { KpiGrid(state, dashboard, zone, onWealth, onViewBills, onAccounts) }
                // HD-06: everything that waits on Don, as one line that opens the Questions inbox.
                val stale = smsCanRead && smsLastRead != null && System.currentTimeMillis() - smsLastRead > 26L * 3_600_000
                val parts = listOfNotNull(
                    questions.size.takeIf { it > 0 }?.let { if (it == 1) "1 question" else "$it questions" },
                    state.pendingDuplicates.takeIf { it > 0 }?.let { if (it == 1) "1 possible duplicate" else "$it possible duplicates" },
                    smsNotUnderstood.takeIf { it > 0 }?.let { "$it SMS not understood" },
                    state.billsDueSoon.takeIf { it > 0 }?.let { if (it == 1) "1 bill due soon" else "$it bills due soon" },
                    "bank SMS not read for over a day".takeIf { stale },
                )
                val waiting = questions.size + state.pendingDuplicates + smsNotUnderstood + state.billsDueSoon + (if (stale) 1 else 0)
                if (waiting > 0) item { AttentionLine(waiting, parts.joinToString(" · ").replaceFirstChar { it.uppercase() }, onQuestions) }
                // HD-07: cash flow this month.
                if (state.moneyInPaise > 0 || state.monthSpendPaise > 0) item { MeterCard(state, onMoneyIn) }
                // HD-08: the day's kural on wealth.
                item { DailyKuralCard(zone) }
                // HD-09 and HD-10: expense overview, then the months before it.
                item { ExpenseOverviewCard(state, onViewCharts) }
                item { ExpensesCard(state, onViewCharts, onExpensesMonth) }
                // HD-11: Regular, Exceptional and Unclassified.
                state.split?.let { split -> if (split.totalPaise > 0) item { SplitDonutCard(split, onClassify) } }
                // HD-12: financial intelligence.
                if (state.insights.isNotEmpty()) item { InsightsCard(state.insights, onInsight) }
                state.safe?.let { safe -> if (state.monthBills.isNotEmpty() || safe.forecastSpentPaise != null) item { SafeCard(state, safe, onViewBills) } }
                if (smsCanRead) item { SmsLastReadRow(smsLastRead, smsReading, zone, onReadSmsNow) }
                item { FooterLinks(state, zone, onImport, onReview) }
            }
        }
        // Room above the + button.
        item { Spacer(Modifier.height(88.dp)) }
    }
}

@Composable
private fun EmptyHome(onImport: () -> Unit, onStartFromSms: () -> Unit) {
    Group {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BrandTile(48.dp)
            Text("Welcome to Aagaaru", style = MaterialTheme.typography.titleMedium)
            Text(
                "Start from your bank SMS, or import a backup file, to fill Home with your spending, budgets and bills.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            listOf(
                "Private: no internet permission, and your data is encrypted on this phone.",
                "Automatic: spends are added from bank SMS as they arrive.",
                "Yours: send a summary to your own AI assistant only when you choose.",
            ).forEach { line ->
                Row {
                    Text("•  ", color = MaterialTheme.colorScheme.primary)
                    Text(line, style = MaterialTheme.typography.bodySmall)
                }
            }
            Button(onClick = onImport) { Text("Import backup file") }
            androidx.compose.material3.OutlinedButton(onClick = onStartFromSms) { Text("Start from bank SMS") }
        }
    }
}

/** A Home card: title (with an optional figure on the right), content and a link at the bottom. */
@Composable
private fun HomeCard(
    title: String,
    trailing: String? = null,
    action: String? = null,
    onAction: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Group {
        if (androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.5f) {
            // Very large text (A14): the date goes under the title, so the title never breaks mid-word.
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (trailing != null) Text(trailing, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (trailing != null) Text(trailing, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        content()
        if (action != null) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                action,
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.fillMaxWidth().clickable(onClick = onAction).heightIn(min = Space.minTouch)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    }
}

private fun monthName(state: HomeState): String =
    monthTitle(state.month) +
        (state.periodLabel?.let { " ($it)" } ?: "")

/** Three-letter month names for the trend chart. */
fun trendLabels(months: List<java.time.YearMonth>): List<String> =
    months.map { shownMonth(it).month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH) }

/** HD-07: money in against money out this month; the meter shows the surplus or deficit and the share spent. */
@Composable
private fun MeterCard(state: HomeState, onMoneyIn: (() -> Unit)?) {
    HomeCard(
        "Cash flow this month", trailing = monthName(state),
        action = if (onMoneyIn != null) stringResource(R.string.home_see_money_in) else null, onAction = { onMoneyIn?.invoke() },
    ) {
        // 1.1: loan EMIs are money out (never a spend); money invested is kept, so the meter leaves it out.
        AagaaruMeter(state.moneyInPaise, state.monthSpendPaise + state.loanEmiPaise, Modifier.padding(top = 4.dp), weeks = state.weeks)
        if (state.loanEmiPaise > 0 || state.investedPaise > 0) {
            Text(
                listOfNotNull(
                    "Spends ${rupeesWhole(state.monthSpendPaise)}",
                    state.loanEmiPaise.takeIf { it > 0 }?.let { "loan EMIs ${rupeesWhole(it)}" },
                    state.investedPaise.takeIf { it > 0 }?.let { "invested ${rupeesWhole(it)} (kept, not spent)" },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        if (state.moneyInPaise == 0L) {
            Text(
                "No money in recorded this month yet. Salary and refunds show here once a bank SMS or import has them.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
    }
}

/**
 * C1 (0.10.0): one number for the month, what can still be spent after the bills still due, with
 * the month-end forecast and a small calendar of the bills left this month.
 */
@Composable
private fun SafeCard(state: HomeState, safe: com.inbakumar.finance.core.insights.SafeToSpend.Result, onViewBills: () -> Unit) {
    val over = safe.safePaise < 0
    HomeCard(stringResource(R.string.home_safe_to_spend), trailing = "${safe.daysLeft} days left", action = stringResource(R.string.home_view_bills), onAction = onViewBills) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                if (over) "${rupeesWhole(-safe.safePaise)} over" else rupeesWhole(safe.safePaise),
                style = MaterialTheme.typography.headlineMedium,
                color = if (over) aagaaru.outflow else aagaaru.good,
            )
            Text(
                if (over) {
                    "Spending and the bills still due are past " + (if (safe.fromBudget) "your monthly budget." else "this month's money in.")
                } else {
                    "About ${rupeesWhole(safe.perDayPaise)} a day. " +
                        (if (safe.fromBudget) "From your monthly budget, as no money in is recorded yet" else "From money in") +
                        (if (safe.billsDuePaise > 0) ", after ${rupeesWhole(safe.billsDuePaise)} of bills still due." else ".")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            safe.forecastSpentPaise?.let { f ->
                val ahead = f + safe.billsDuePaise - safe.basePaise
                Text(
                    "At this pace the month ends near ${rupeesWhole(f)} spent" +
                        (if (ahead > 0) ", ${rupeesWhole(ahead)} more than " + (if (safe.fromBudget) "your budget." else "money in.") else ", within " + (if (safe.fromBudget) "your budget." else "money in.")),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (ahead > 0) aagaaru.outflow else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (state.monthBills.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.monthBills.forEach { b ->
                    val due = java.time.LocalDate.ofEpochDay(b.nextDueEpochDay)
                    Column(
                        Modifier.background(MaterialTheme.colorScheme.surfaceVariant, androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                            .heightIn(min = Space.minTouch).clickable(onClick = onViewBills).padding(horizontal = 12.dp, vertical = 8.dp)
                            .semantics(mergeDescendants = true) {},
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(due.dayOfMonth.toString(), style = MaterialTheme.typography.titleMedium)
                        Text(due.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH), style = MaterialTheme.typography.labelSmall)
                        Text(b.name, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 96.dp))
                        b.amountPaise?.let { Text(rupeesWhole(it), style = MaterialTheme.typography.labelSmall, color = aagaaru.outflow) }
                    }
                }
            }
        } else {
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ExpensesCard(state: HomeState, onViewCharts: () -> Unit, onExpensesMonth: (java.time.YearMonth) -> Unit) {
    HomeCard("Spending analysis", trailing = "Last months", action = stringResource(R.string.home_view_charts), onAction = onViewCharts) {
        // The whole card opens the expenses analysis.
        Column(Modifier.fillMaxWidth().clickable(onClick = onViewCharts)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(rupeesWhole(state.monthSpendPaise), style = MaterialTheme.typography.headlineMedium)
                Text(if (state.netOfRefunds) monthName(state) + " · after refunds" else monthName(state), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            state.percentOfAverage?.let { pct ->
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        "$pct%",
                        style = MaterialTheme.typography.headlineMedium,
                        color = if (pct > 100) aagaaru.outflow else MaterialTheme.colorScheme.onSurface,
                    )
                    Text("of monthly avg", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        state.monthlyBudgetPaise?.let { budget ->
            val left = budget - state.monthSpendPaise
            Text(
                "Budget ${rupeesWhole(budget)} · " + if (left >= 0) "${rupeesWhole(left)} left" else "over by ${rupeesWhole(-left)}",
                style = MaterialTheme.typography.bodySmall,
                color = if (left >= 0) MaterialTheme.colorScheme.onSurfaceVariant else aagaaru.outflow,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            )
        }
        state.pace?.let { p ->
            Text(
                p.text,
                color = when (p.good) { true -> aagaaru.good; false -> aagaaru.outflow; null -> MaterialTheme.colorScheme.onSurfaceVariant },
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        if (state.trend.isNotEmpty()) {
            TrendChart(
                totals = state.trend.map { it.totalPaise },
                labels = trendLabels(state.trend.map { it.month }),
                averagePaise = state.averagePaise,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                onOpen = { i -> onExpensesMonth(state.trend[i].month) },
                openLabel = "Analyse month",
                months = state.trend.map { it.month },
            )
        }
        }
    }
}

@Composable
private fun Bar(fraction: Float, over: Boolean) {
    LinearProgressIndicator(
        progress = { fraction.coerceIn(0f, 1f) },
        color = if (over) aagaaru.outflow else aagaaru.good,
        trackColor = MaterialTheme.colorScheme.outlineVariant,
        modifier = Modifier.fillMaxWidth().height(8.dp),
        gapSize = 0.dp,
        drawStopIndicator = {},
    )
}

@Composable
private fun BudgetsCard(state: HomeState, onManageBudgets: () -> Unit) {
    if (state.budgets.isEmpty() && state.monthlyBudgetPaise == null) {
        HomeCard(stringResource(R.string.nav_budgets), action = stringResource(R.string.home_set_budgets), onAction = onManageBudgets) {
            Text(
                "No budgets yet. Aagaaru can set them from your last 6 months in one tap.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        return
    }
    HomeCard(stringResource(R.string.nav_budgets), action = stringResource(R.string.home_manage_budgets), onAction = onManageBudgets) {
        val monthly = state.monthlyBudgetPaise
        if (monthly != null) {
            MonthlyBudgetBlock(monthly, state.monthSpendPaise, LocalDate.now(ZoneId.of("Asia/Kolkata")), Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        } else if (state.budgetTotalPaise > 0) Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Text("All category budgets", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                Text(
                    "${rupeesWhole(state.monthSpendPaise)} of ${rupeesWhole(state.budgetTotalPaise)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Bar(state.monthSpendPaise.toFloat() / state.budgetTotalPaise, state.monthSpendPaise > state.budgetTotalPaise)
            SafeLine(state.safePerDayPaise)
            Text(
                "Set one monthly budget on Budgets to see days left and what's safe to spend.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.budgets.isNotEmpty()) {
            Text(
                "Category budgets · most over first",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, top = 8.dp),
            )
        }
        state.budgets.take(3).forEach { line ->
            val p = line.progress
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CategoryBadge(p.category, 32.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row {
                        Text(p.category, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Text(
                            "${rupeesWhole(p.spentPaise)} of ${rupeesWhole(p.budgetPaise)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Bar(p.spentPaise.toFloat() / p.budgetPaise, p.spentPaise > p.budgetPaise)
                    if (p.spentPaise > p.budgetPaise) {
                        OverByText(p.spentPaise, p.budgetPaise)
                    } else {
                        SafeLine(line.safePerDayPaise)
                    }
                }
            }
        }
    }
}

@Composable
private fun SafeLine(paise: Long) {
    Text(
        if (paise > 0) "Safe to spend ${rupeesWhole(paise)} a day" else "Budget used up for this month",
        style = MaterialTheme.typography.bodySmall,
        color = if (paise > 0) MaterialTheme.colorScheme.onSurfaceVariant else aagaaru.outflow,
        modifier = Modifier.fillMaxWidth(),
        textAlign = androidx.compose.ui.text.style.TextAlign.End,
    )
}

@Composable
private fun LatestCard(state: HomeState, zone: ZoneId, onViewTransactions: () -> Unit, onOpen: (Long) -> Unit) {
    HomeCard(
        stringResource(R.string.home_latest),
        trailing = "${state.monthSpendCount} this month",
        action = stringResource(R.string.home_view_transactions),
        onAction = onViewTransactions,
    ) {
        state.latest.forEachIndexed { i, t ->
            TransactionRow(t, zone, divider = i < state.latest.lastIndex, onClick = { onOpen(t.id) })
        }
    }
}

@Composable
private fun TilesRow(state: HomeState, onCash: () -> Unit, onAccounts: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Tile(Icons.Rounded.Payments, aagaaru.gold, "Cash", rupeesWhole(state.cashSpendPaise) + " this month", onCash, Modifier.weight(1f))
        Tile(
            Icons.Rounded.AccountBalance, MaterialTheme.colorScheme.primary, "Accounts",
            if (state.accountCount == 1) "1 account or card" else "${state.accountCount} accounts and cards",
            onAccounts, Modifier.weight(1f),
        )
    }
}

@Composable
private fun Tile(icon: ImageVector, tint: androidx.compose.ui.graphics.Color, title: String, value: String, onClick: () -> Unit, modifier: Modifier) {
    Row(
        modifier.background(MaterialTheme.colorScheme.surface, RoundedCornerShape(Space.cardCorner))
            .clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon, tint, 40.dp)
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, style = MaterialTheme.typography.labelLarge)
            Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        }
    }
}

private val paidDate = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

@Composable
private fun BillsCard(state: HomeState, zone: ZoneId, onViewBills: () -> Unit, onPaid: (Long) -> Unit) {
    val trailing = when (state.unpaidBills) { 0 -> "All paid"; 1 -> "1 unpaid bill"; else -> "${state.unpaidBills} unpaid bills" }
    HomeCard(stringResource(R.string.nav_bills), trailing = trailing, action = stringResource(R.string.home_view_all_bills), onAction = onViewBills) {
        if (state.bills.isEmpty()) {
            Text(
                "No bills found yet. Add your own on the Bills screen.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        val today = LocalDate.now(zone).toEpochDay()
        state.bills.forEachIndexed { i, b -> HomeBillRow(b, today, zone, onPaid, divider = i < state.bills.lastIndex) }
    }
}

@Composable
private fun HomeBillRow(b: BillEntity, todayEpochDay: Long, zone: ZoneId, onPaid: (Long) -> Unit, divider: Boolean) {
    val paid = b.lastPaidAtMillis != null && b.nextDueEpochDay - todayEpochDay > 5
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryBadge(b.name, 32.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(b.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (paid) "Paid " + paidDate.format(java.time.Instant.ofEpochMilli(b.lastPaidAtMillis!!).atZone(zone))
                else nextBillText(b.nextDueEpochDay, zone),
                style = MaterialTheme.typography.bodySmall,
                color = if (!paid && b.nextDueEpochDay < todayEpochDay) aagaaru.outflow else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(b.amountPaise?.let(::rupeesWhole) ?: "", color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (paid) {
            Icon(
                Icons.Rounded.CheckCircle, contentDescription = "Paid", tint = aagaaru.good,
                modifier = Modifier.padding(12.dp).size(24.dp),
            )
        } else {
            IconButton(onClick = { onPaid(b.id) }) {
                Icon(Icons.Rounded.RadioButtonUnchecked, contentDescription = "Mark ${b.name} paid", tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
    if (divider) HorizontalDivider(Modifier.padding(start = 60.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

/** Bank SMS Aagaaru couldn't read, so they aren't missed on the Bank SMS screen. */
@Composable
private fun SmsLastReadRow(lastRead: Long?, reading: Boolean, zone: ZoneId, onReadNow: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            when {
                reading -> "Reading bank SMS…"
                lastRead == null || lastRead <= 0 -> "Bank SMS not read yet"
                else -> "Bank SMS last read " + whenText(lastRead, zone)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        androidx.compose.material3.TextButton(onClick = onReadNow, enabled = !reading) { Text("Read now") }
    }
}

/**
 * F23 (0.15.0): where Don stands at one look: net worth, this month's savings rate against his target,
 * what's safe to spend, what's due in 7 days, and bills paid late or short or policies renewing soon.
 */
@Composable
private fun StandingCard(
    state: HomeState,
    d: com.inbakumar.finance.app.data.Dashboard?,
    zone: ZoneId,
    onWealth: () -> Unit,
    onViewBills: () -> Unit,
) {
    val today = java.time.LocalDate.now(zone).toEpochDay()
    val due7 = state.bills.filter { it.active && it.nextDueEpochDay in today..(today + 7) }
    val rate = com.inbakumar.finance.core.wealth.savingsRatePercent(state.moneyInPaise, state.monthSpendPaise + state.loanEmiPaise)
    SectionLabel("Where you stand")
    Group {
        if (d != null && d.hasWealth) {
            val n = d.netWorth
            GroupRow("Net worth", (if (n.totalPaise < 0) "−" else "") + rupeesWhole(kotlin.math.abs(n.totalPaise)), onClick = onWealth)
        } else {
            GroupRow("Net worth", "Add what you own", subtitle = "Gold, deposits, PF and loans make one figure", onClick = onWealth)
        }
        rate?.let { r ->
            val target = d?.savingsTargetPercent ?: 30
            val warn = d?.savingsWarnPercent ?: 10
            val note = when {
                r >= target -> "on target ($target%)"
                r < warn -> "below your warning level ($warn%)"
                else -> "under your $target% target"
            }
            GroupRow("Savings rate this month", "$r%", subtitle = note, onClick = onWealth)
        }
        state.safe?.let { s -> GroupRow("Safe to spend", rupeesWhole(s.safePaise.coerceAtLeast(0)) + if (s.safePaise < 0) " (over by ${rupeesWhole(-s.safePaise)})" else "") }
        GroupRow(
            "Due in 7 days",
            if (due7.isEmpty()) "Nothing" else "${due7.size} · ${rupeesWhole(due7.sumOf { it.amountPaise ?: 0L })}",
            onClick = onViewBills,
            divider = d != null && (d.billFlags.isNotEmpty() || d.renewalsSoon.isNotEmpty()),
        )
        if (d != null) {
            val lines = d.billFlags.map { f ->
                when (f.kind) {
                    com.inbakumar.finance.core.bills.PaidCheck.Kind.LATE -> "${f.name}: paid ${f.days} days late. Check the next statement for a late fee or interest."
                    com.inbakumar.finance.core.bills.PaidCheck.Kind.SHORT -> "${f.name}: only ${rupeesWhole(f.paidPaise)} paid, ${f.days} days past due."
                    com.inbakumar.finance.core.bills.PaidCheck.Kind.UNPAID -> "${f.name}: no payment found, ${f.days} days past due."
                }
            } + d.renewalsSoon.map { (name, day) -> "$name renews ${day.dayOfMonth} ${day.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH)}" }
            lines.forEachIndexed { i, line ->
                Text(
                    line,
                    style = MaterialTheme.typography.bodySmall,
                    color = aagaaru.warn,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
                if (i == lines.lastIndex) Spacer(Modifier.height(6.dp))
            }
        }
    }
}

/**
 * O14: one inbox for everything that waits on Don: questions (doubtful entries, email entries to keep),
 * possible duplicates, bank SMS not understood and bills due soon. Each line opens where it's answered.
 */
@Composable
private fun NeedsYouCard(
    questions: Int,
    duplicates: Int,
    notUnderstood: Int,
    billsDue: Int,
    onReview: () -> Unit,
    onOpenSms: () -> Unit,
    onViewBills: () -> Unit,
) {
    val rows = buildList {
        if (questions > 0) add(Triple(if (questions == 1) "1 question about an entry" else "$questions questions about entries", "Below", null))
        if (duplicates > 0) add(Triple(if (duplicates == 1) "1 possible duplicate" else "$duplicates possible duplicates", "Check", onReview))
        if (notUnderstood > 0) add(Triple(if (notUnderstood == 1) "1 bank SMS not understood" else "$notUnderstood bank SMS not understood", "Teach", onOpenSms))
        if (billsDue > 0) add(Triple(if (billsDue == 1) "1 bill due soon or late" else "$billsDue bills due soon or late", "Bills", onViewBills))
    }
    SectionLabel("Needs you")
    Group {
        rows.forEachIndexed { i, (title, action, open) ->
            GroupRow(title, action, divider = i < rows.lastIndex, onClick = open)
        }
    }
}

@Composable
private fun FooterLinks(state: HomeState, zone: ZoneId, onImport: () -> Unit, onReview: () -> Unit) {
    Column(Modifier.padding(horizontal = 32.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (state.pendingDuplicates > 0) {
            Text(
                "${state.pendingDuplicates} possible duplicates to review",
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.heightIn(min = Space.minTouch).clickable(onClick = onReview).padding(vertical = 8.dp).wrapContentHeight(),
            )
        }
        state.lastImport?.let {
            Text(
                "${state.transactionCount} transactions · imported ${longDate(it.importedAtMillis, zone)}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
        }
        Text(
            "Import a newer backup file",
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.heightIn(min = Space.minTouch).clickable(onClick = onImport).padding(vertical = 8.dp).wrapContentHeight(),
        )
    }
}

/** "Due today", "Due tomorrow", "Due in 4 days" or "Overdue since 12 Dec". */
internal fun nextBillText(dueEpochDay: Long, zone: ZoneId): String {
    val today = LocalDate.now(zone).toEpochDay()
    val days = dueEpochDay - today
    return when {
        days < 0 -> "Overdue since " + LocalDate.ofEpochDay(dueEpochDay).format(paidDate)
        days == 0L -> "Due today"
        days == 1L -> "Due tomorrow"
        else -> "Due in $days days"
    }
}
