package com.inbakumar.finance.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inbakumar.finance.core.classify.RegularitySplit
import java.time.ZoneId

/*
 * 0.18.0 Home (UI1, HD-01 to HD-12): greeting and cycle, four tiles, one attention line, cash flow,
 * the day's kural, expense overview, spending analysis, the Regular/Exceptional donut and insights.
 * Every figure comes from the existing calculations; a missing figure says so and is never shown as 0.
 */

/** HD-01: the greeting by the time of day and the money month's dates. */
@Composable
fun HomeGreeting(name: String, cycle: String, zone: ZoneId) {
    val hour = java.time.LocalTime.now(zone).hour
    val greeting = androidx.compose.ui.res.stringResource(
        when { hour < 12 -> com.inbakumar.finance.app.R.string.home_morning; hour < 17 -> com.inbakumar.finance.app.R.string.home_afternoon; else -> com.inbakumar.finance.app.R.string.home_evening },
        name,
    )
    Column(Modifier.padding(horizontal = 20.dp)) {
        Text(greeting, style = MaterialTheme.typography.titleLarge)
        Text("Money month: $cycle", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** HD-02 to HD-05: net worth, safe to spend, dues this week and card use, two by two. */
@Composable
fun KpiGrid(
    state: HomeState,
    d: com.inbakumar.finance.app.data.Dashboard?,
    zone: ZoneId,
    onWealth: () -> Unit,
    onBills: () -> Unit,
    onCards: () -> Unit,
) {
    val today = java.time.LocalDate.now(zone).toEpochDay()
    val due7 = state.bills.filter { it.active && it.nextDueEpochDay in today..(today + 7) && it.lastPaidDueEpochDay != it.nextDueEpochDay }
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val nw = d?.takeIf { it.hasWealth }?.netWorth?.totalPaise
            val lastMonth = d?.netWorthLastMonthPaise
            KpiTile(
                Icons.Rounded.AccountBalanceWallet, "Net worth",
                nw?.let { (if (it < 0) "−" else "") + rupeesWhole(kotlin.math.abs(it)) } ?: "Add what you own",
                when {
                    nw == null -> "Gold, deposits, loans"
                    lastMonth == null -> "Change from next month"
                    else -> changeText(nw, lastMonth)
                },
                strong = true, onClick = onWealth, modifier = Modifier.weight(1f),
            )
            val safe = state.safe
            KpiTile(
                Icons.Rounded.Savings, "Safe to spend",
                when { safe == null -> "Not yet"; safe.safePaise < 0 -> "Over " + rupeesWhole(-safe.safePaise); else -> rupeesWhole(safe.safePaise) },
                when { safe == null -> "Needs money in or a budget"; safe.safePaise < 0 -> "Past what came in"; else -> "About ${rupeesWhole(safe.perDayPaise)} a day" },
                strong = true, warn = safe != null && safe.safePaise < 0, modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KpiTile(
                Icons.Rounded.Event, "Dues this week",
                // R11: the unpaid part, as Card use shows it.
                if (due7.isEmpty()) "Nothing due" else rupeesWhole(due7.sumOf { ((it.amountPaise ?: 0L) - (state.paidSoFar[it.id] ?: 0L)).coerceAtLeast(0) }),
                if (due7.isEmpty()) "Next 7 days" else if (due7.size == 1) "1 bill" else "${due7.size} bills",
                warn = due7.isNotEmpty(), onClick = onBills, modifier = Modifier.weight(1f),
            )
            val dues = d?.netWorth?.cardDuesPaise
            val limit = d?.cardLimitPaise
            KpiTile(
                Icons.Rounded.CreditCard, "Card use",
                dues?.let { rupeesWhole(it) } ?: "No card dues",
                when {
                    dues == null -> "From card bills"
                    limit == null || limit <= 0 -> "Add card limits to see %"
                    else -> "${(dues * 100 / limit)}% of your limits"
                },
                onClick = onCards, modifier = Modifier.weight(1f),
            )
        }
    }
}

private fun changeText(now: Long, before: Long): String {
    if (before == 0L) return "Last month ₹0"
    val pct = (now - before) * 1000 / kotlin.math.abs(before)
    val sign = if (pct >= 0) "+" else "−"
    return "$sign${kotlin.math.abs(pct) / 10}.${kotlin.math.abs(pct) % 10}% from last month"
}

@Composable
private fun KpiTile(
    icon: ImageVector,
    label: String,
    value: String,
    note: String,
    modifier: Modifier = Modifier,
    strong: Boolean = false,
    warn: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    // R19 (1.1.1): an overspent tile turns the warning colour, even when it is a strong one.
    val bg = when { strong && warn -> aagaaru.outflow; strong -> MaterialTheme.colorScheme.primary; else -> MaterialTheme.colorScheme.surface }
    val fg = if (strong) androidx.compose.ui.graphics.Color.White.takeIf { warn } ?: MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    val sub = if (strong) fg.copy(alpha = 0.85f) else if (warn) aagaaru.outflow else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier.heightIn(min = 96.dp).background(bg, RoundedCornerShape(Space.cardCorner))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(12.dp).semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = if (strong) fg else aagaaru.gold, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        FitText(value, MaterialTheme.typography.titleMedium, fg)
        Text(note, style = MaterialTheme.typography.bodySmall, color = sub, maxLines = 2)
    }
}

/** HD-06: one line with the count of what waits on Don; opens the Questions inbox. */
@Composable
fun AttentionLine(count: Int, detail: String, onOpen: () -> Unit) {
    Row(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth()
            .background(aagaaru.warn.copy(alpha = 0.10f), RoundedCornerShape(Space.cardCorner))
            .clickable(onClick = onOpen).heightIn(min = Space.minTouch).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = aagaaru.warn)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(if (count == 1) "1 thing needs you" else "$count things need you", style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Open the questions", tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * 1.1.1 (R13): one account's bank balance moved by more than Aagaaru's entries explain. Opens Data health.
 * "Out" means more left than Aagaaru shows (an entry missing or too small); "in", more came in.
 */
@Composable
fun BalanceWarningLine(g: com.inbakumar.finance.app.data.BalanceGap, onOpen: () -> Unit) {
    val diff = g.gap.unexplainedPaise
    val what = (if (g.card) "Card" else "Account") + " ••${g.last4}"
    val detail = if (diff < 0) "${rupeesWhole(-diff)} more left it than your entries show. An entry may be missing or wrong."
    else "${rupeesWhole(diff)} more came in than your entries show. An entry may be counted twice or too big."
    Row(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth()
            .background(aagaaru.outflow.copy(alpha = 0.10f), RoundedCornerShape(Space.cardCorner))
            .clickable(onClick = onOpen).heightIn(min = Space.minTouch).padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("balance-warning"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = aagaaru.outflow)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("$what doesn't match your bank", style = MaterialTheme.typography.titleSmall)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Open Data health", tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** R26 (1.1.1): one thing that waits on Don; [count] is how many it stands for (a question line is many). */
data class NeedItem(val text: String, val urgent: Boolean, val onOpen: () -> Unit, val count: Int = 1)

/** R13's words for a balance that doesn't match, for the Needs you line. */
fun balanceGapText(g: com.inbakumar.finance.app.data.BalanceGap): String {
    val diff = g.gap.unexplainedPaise
    val what = (if (g.card) "Card" else "Account") + " ••${g.last4}"
    return if (diff < 0) "$what: ${rupeesWhole(-diff)} more left it than your entries show"
    else "$what: ${rupeesWhole(diff)} more came in than your entries show"
}

/**
 * R26 (1.1.1): the one Needs you line on Home. One item opens its fix at once; more than one opens the
 * list, each row going to its own fix. Red when a balance doesn't match, amber otherwise.
 */
@Composable
fun NeedsYouLine(items: List<NeedItem>) {
    var open by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val count = items.sumOf { it.count }
    val tint = if (items.any { it.urgent }) aagaaru.outflow else aagaaru.warn
    Column(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth()
            .background(tint.copy(alpha = 0.10f), RoundedCornerShape(Space.cardCorner))
            .then(if (items.any { it.urgent }) Modifier.testTag("balance-warning") else Modifier),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable { if (items.size == 1) items.first().onOpen() else open = !open }
                .heightIn(min = Space.minTouch).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = tint)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(if (count == 1) "1 thing needs you" else "$count things need you", style = MaterialTheme.typography.titleSmall)
                if (!open) Text(
                    items.joinToString(" · ") { it.text }, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                if (items.size > 1 && open) Icons.Rounded.ExpandLess else if (items.size > 1) Icons.Rounded.ExpandMore else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = if (items.size > 1) (if (open) "Close the list" else "Show each one") else "Open",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (open) items.forEach { item ->
            Row(
                Modifier.fillMaxWidth().clickable(onClick = item.onOpen).heightIn(min = Space.minTouch)
                    .padding(start = 48.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(item.text, style = MaterialTheme.typography.bodyMedium, color = if (item.urgent) aagaaru.outflow else MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** HD-08: the day's kural from the set of thirty on wealth, Tamil first, then its meaning. */
@Composable
fun DailyKuralCard(zone: ZoneId) {
    val k = com.inbakumar.finance.core.kural.WealthKurals.forDay(java.time.LocalDate.now(zone).toEpochDay())
    Group {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, tint = aagaaru.gold, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Thirukkural", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text("Kural ${k.number}", style = MaterialTheme.typography.labelMedium, color = aagaaru.gold)
            }
            // P1 (Don, 24 Dec): the two kural lines stay two lines, in body size, shrinking a little to fit.
            val tamil = MaterialTheme.typography.bodyMedium.copy(fontFamily = NotoTamil, fontFeatureSettings = null)
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                OneLineText(k.line1, tamil, Modifier.fillMaxWidth(), minSize = 11.sp)
                OneLineText(k.line2, tamil, Modifier.fillMaxWidth(), minSize = 11.sp)
            }
            Spacer(Modifier.height(2.dp))
            Text(k.english, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** HD-09: this month, the six-month average, the budget and what is left, with a % used bar. */
@Composable
fun ExpenseOverviewCard(state: HomeState, onOpen: () -> Unit) {
    val budget = state.monthlyBudgetPaise ?: state.budgetTotalPaise.takeIf { it > 0 }
    Group {
        Column(Modifier.clickable(onClick = onOpen).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Expense overview", style = MaterialTheme.typography.titleSmall)
            // R17 (1.1.1): two by two, so four figures never touch on a narrow phone or with large text.
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Figure("This month", rupeesWhole(state.monthSpendPaise), Modifier.weight(1f))
                Figure("Average", if (state.averagePaise > 0) rupeesWhole(state.averagePaise) else "Not yet", Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Figure("Budget", budget?.let { rupeesWhole(it) } ?: "None set", Modifier.weight(1f))
                val left = budget?.let { it - state.monthSpendPaise }
                Figure(
                    if (left != null && left < 0) "Over by" else "Remaining",
                    left?.let { rupeesWhole(kotlin.math.abs(it)) } ?: "–",
                    Modifier.weight(1f),
                    color = if (left != null && left < 0) aagaaru.outflow else aagaaru.good,
                )
            }
            if (budget != null && budget > 0) {
                val used = (state.monthSpendPaise * 1000 / budget).toInt()
                LinearProgressIndicator(
                    progress = { (used / 1000f).coerceIn(0f, 1f) },
                    color = if (used > 1000) aagaaru.outflow else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                    gapSize = 0.dp, drawStopIndicator = {},
                )
                Text("${used / 10}.${used % 10}% of the budget used", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // Owed from 1.1: the ribbon's line on Home: this month's Regular against one-off spending.
            val split = state.split
            if (split != null && split.regularPaise + split.exceptionalPaise > 0) {
                SegmentBar(
                    listOf(
                        Segment("Regular", split.regularPaise, MaterialTheme.colorScheme.primary),
                        Segment("Exceptional", split.exceptionalPaise, aagaaru.warn),
                        Segment("Not sorted", split.unclassifiedPaise, MaterialTheme.colorScheme.outline),
                    ),
                    description = "Regular ${rupeesWhole(split.regularPaise)}, exceptional ${rupeesWhole(split.exceptionalPaise)}",
                )
            }
            if (state.netOfRefunds) Text("After refunds", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Figure(label: String, value: String, modifier: Modifier, color: Color = MaterialTheme.colorScheme.onSurface) {
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        FitText(value, MaterialTheme.typography.titleSmall, color)
    }
}

/** HD-11: Regular, Exceptional and Unclassified as a donut, each with its amount and %. */
@Composable
fun SplitDonutCard(split: RegularitySplit, onClassify: () -> Unit) {
    if (split.totalPaise <= 0) return
    val parts = listOf(
        Triple("Regular", split.regularPaise, MaterialTheme.colorScheme.primary),
        Triple("Exceptional", split.exceptionalPaise, aagaaru.warn),
        Triple("Unclassified", split.unclassifiedPaise, MaterialTheme.colorScheme.outline),
    )
    Group {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Regular and exceptional", style = MaterialTheme.typography.titleSmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(120.dp)) {
                    DonutChart(
                        values = parts.map { it.second }, colors = parts.map { it.third }, thickness = 16.dp,
                        description = parts.joinToString { "${it.first} ${rupeesWhole(it.second)}" },
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(rupeesWhole(split.totalPaise), style = MaterialTheme.typography.titleSmall)
                            Text("spent", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    parts.forEach { (label, paise, color) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).background(color, RoundedCornerShape(5.dp)))
                            Spacer(Modifier.width(8.dp))
                            Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Column(horizontalAlignment = Alignment.End) {
                                Text(rupeesWhole(paise), style = MaterialTheme.typography.titleSmall)
                                Text("${(paise * 100 / split.totalPaise)}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            if (!split.check) {
                Text("These don't add up to this month's ${rupeesWhole(split.totalPaise)}. Please send a screenshot.", style = MaterialTheme.typography.bodySmall, color = aagaaru.outflow)
            }
            if (split.unclassifiedCount > 0) {
                Text(
                    "${split.unclassifiedCount} spends are unclassified. Tap to set classes in Categories.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.heightIn(min = Space.minTouch).clickable(onClick = onClassify),
                )
            }
        }
    }
}

/**
 * R16 (1.1.1): one line that gets smaller until it fits, so an amount is never cut to "₹1,23,…".
 * Stops at 60% of the style's size; past that the end is clipped rather than replaced by dots.
 */
@Composable
fun FitText(text: String, style: androidx.compose.ui.text.TextStyle, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    var scale by androidx.compose.runtime.remember(text) { androidx.compose.runtime.mutableFloatStateOf(1f) }
    var ready by androidx.compose.runtime.remember(text) { androidx.compose.runtime.mutableStateOf(false) }
    Text(
        text,
        style = style.copy(fontSize = style.fontSize * scale),
        color = color,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        modifier = modifier.drawWithContent { if (ready) drawContent() },
        onTextLayout = { r ->
            if (r.hasVisualOverflow && scale > 0.6f) scale = (scale - 0.08f).coerceAtLeast(0.6f) else ready = true
        },
    )
}
