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
    /** 1.4.0 (C4): card statement charges to raise with the bank, and where they open. */
    cardActs: List<String> = emptyList(),
    onCards: () -> Unit = {},
    onLoadCards: () -> Unit = {},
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
    /** 1.1.1 (R13): opens Data health, where a balance that doesn't match is explained. */
    onDataHealth: () -> Unit = {},
    /** D4 (1.1.1): when the email file Aagaaru last read was made, while a shared folder is set; else null. */
    emailFileMillis: Long? = null,
    onEmailFile: () -> Unit = {},
) {
    LazyColumn(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Spacer(Modifier.height(4.dp)); androidx.compose.runtime.LaunchedEffect(Unit) { onLoadCards() } }
        // HD-01: greeting by the time of day, and the money month's dates.
        if (ownerName.isNotEmpty()) item { HomeGreeting(ownerName, state.periodLabel ?: monthTitle(state.month), zone) }
        // R26 (1.1.1): with spends in, data checks and setup join the one Needs you line under the figures.
        val quietTop = state.transactionCount > 0 && state.error == null
        if (state.health.isNotEmpty() && !state.loading && !quietTop) item { HealthBanner(state.health, onFixHealth) }
        if (!smsCanRead && !state.loading && state.error == null) item { SmsTurnOnCard(onTurnOnSms, onSmsSettings) }
        val setupOpen = showSetup && setupTotal > 0 && setupDone < setupTotal
        if (setupOpen && !state.loading && !quietTop) item { SetupCard(setupDone, setupTotal, onSetup) }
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
                // R26: everything that waits on Don is one line; with more than one kind, a tap opens each with its own fix.
                // 1.1.1 (R13): a bank balance Aagaaru's entries don't explain is in it, so a wrong total is seen the day it happens.
                val needs = buildList {
                    dashboard?.balanceWarning?.let { g -> add(NeedItem(balanceGapText(g), true, onDataHealth)) }
                    cardActs.forEach { add(NeedItem(it, true, onCards)) }
                    if (waiting > 0) add(NeedItem(parts.joinToString(" · ").replaceFirstChar { it.uppercase() }, false, onQuestions, waiting))
                    state.health.forEach { h -> add(NeedItem(h.text, false, { onFixHealth(h.fixRoute) })) }
                    if (setupOpen) add(NeedItem("Finish setting up: $setupDone of $setupTotal done", false, onSetup))
                    // D4: the daily email file stopped coming, so email-only spends are being missed.
                    emailFileMillis?.takeIf { System.currentTimeMillis() - it > 2 * 86_400_000L }?.let { at ->
                        add(NeedItem("No new email file since ${shortDate(at, zone)}", false, onEmailFile))
                    }
                }
                if (needs.isNotEmpty()) item { NeedsYouLine(needs) }
                // V1 (1.1): Home answers three things, in this order: where you stand (above), what to act on
                // (the line above and the top 3 insights, each opening its fix), and how the month is going.
                // Charts by month, the class split and the bill calendar live on Insights and Bills.
                if (state.insights.isNotEmpty()) item { InsightsCard(state.insights.take(3), onInsight) }
                // HD-07: cash flow this month.
                if (state.moneyInPaise > 0 || state.monthSpendPaise > 0) item { MeterCard(state, onMoneyIn) }
                // HD-09: expense overview with the budget.
                item { ExpenseOverviewCard(state, onViewCharts) }
                // HD-08: the day's kural on wealth, last, as a close to the page.
                item { DailyKuralCard(zone) }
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
            Button(onClick = onImport) { Text(tr("Import backup file")) }
            androidx.compose.material3.OutlinedButton(onClick = onStartFromSms) { Text(tr("Start from bank SMS")) }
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



@Composable
private fun Bar(fraction: Float, over: Boolean) {
    // 1.2.0: the tick is today's pace; a bar past it is spending faster than the month is going.
    val pace = monthPace()
    PaceBar(
        fraction, pace, if (over) aagaaru.outflow else if (fraction > pace + 0.05f) aagaaru.warn else aagaaru.good,
        "${(fraction * 100).toInt()}% of budget used, ${(pace * 100).toInt()}% of the month gone",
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
        androidx.compose.material3.TextButton(onClick = onReadNow, enabled = !reading) { Text(tr("Read now")) }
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
            GroupRow("Net worth", (if (n.totalPaise < 0) "−" else "") + rupeesWhole(kotlin.math.abs(n.totalPaise)), onClick = onWealth, divider = false)
            // 1.2.0: the last 90 days of net worth as one small line, green when up.
            val days = d.netWorthDays.takeLast(90)
            if (days.size >= 3) {
                val up = days.last().second >= days.first().second
                Sparkline(
                    days.map { it.second }, if (up) aagaaru.good else aagaaru.outflow,
                    "Net worth over the last ${days.size} days, " + if (up) "up" else "down",
                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp), height = 28.dp,
                )
            }
            HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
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
