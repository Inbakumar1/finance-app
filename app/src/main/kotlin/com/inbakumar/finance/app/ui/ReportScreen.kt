package com.inbakumar.finance.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import com.inbakumar.finance.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inbakumar.finance.core.report.MonthReport
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private val monthName = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
private val dayMonth = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val Red: Color @Composable get() = aagaaru.outflow
private val Green: Color @Composable get() = aagaaru.good

/** "What went wrong": one month explained against budgets and a typical month. */
@Composable
fun ReportScreen(
    state: ReportState,
    hasTransactions: Boolean,
    onOpen: () -> Unit,
    onMonth: (YearMonth) -> Unit,
    modifier: Modifier = Modifier,
    /** 1.4.0: this month's review, where the money went, the few shops behind most of it, how it was paid. */
    extra: com.inbakumar.finance.app.data.FinanceRepository.Reports? = null,
    onLoadExtra: () -> Unit = {},
) {
    // Rebuilt each time the tab opens, so imports and duplicate decisions show up.
    LaunchedEffect(Unit) { if (hasTransactions) { onOpen(); onLoadExtra() } }

    LazyColumn(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { LargeTitle(stringResource(R.string.nav_report)) }
        item {
            Text(
                "What went wrong this month",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
        if (!hasTransactions) {
            item { Note("Start from your bank SMS or import your backup file, and this will explain each month's spending.") }
            return@LazyColumn
        }
        val month = state.month
        val error = state.error
        val report = state.report
        if (month != null) item { MonthSwitcher(month, state.earliest, onMonth) }
        when {
            error != null -> item { Note(error) }
            state.loading || report == null -> item {
                Row(Modifier.fillMaxWidth().padding(32.dp), horizontalArrangement = Arrangement.Center) {
                    CircularProgressIndicator()
                }
            }
            else -> reportItems(this, report)
        }
        extra?.let { reports14Items(it) }
        item { androidx.compose.foundation.layout.Spacer(Modifier.padding(16.dp)) }
    }
}

/** 1.4.0 (G5, C9, C12, G18, G20, G1). */
private fun androidx.compose.foundation.lazy.LazyListScope.reports14Items(r: com.inbakumar.finance.app.data.FinanceRepository.Reports) {
    val monthName = r.month.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH)
    if (r.review.isNotEmpty()) {
        item { SectionLabel("$monthName so far: what to fix") }
        item {
            Group {
                r.review.forEachIndexed { i, p -> GroupRow(p.what, "", subtitle = p.fix, divider = i < r.review.lastIndex) }
            }
        }
    }
    if (r.waterfall.size > 2 && r.waterfall.first().paise > 0) {
        item { SectionLabel("Where $monthName's money in went") }
        item {
            Group {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val top = r.waterfall.first().paise.toFloat()
                    r.waterfall.forEach { st ->
                        val last = st === r.waterfall.last()
                        val color = when {
                            st === r.waterfall.first() -> aagaaru.good
                            last && st.paise < 0 -> aagaaru.outflow
                            last -> aagaaru.good
                            else -> MaterialTheme.colorScheme.outline
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(st.label, Modifier.fillMaxWidth(0.34f), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                            androidx.compose.foundation.layout.Box(
                                Modifier.weight(1f).height(12.dp),
                            ) {
                                androidx.compose.foundation.layout.Box(
                                    Modifier.fillMaxWidth((kotlin.math.abs(st.paise) / top).coerceIn(0.02f, 1f)).height(12.dp)
                                        .background(color, androidx.compose.foundation.shape.RoundedCornerShape(3.dp)),
                                )
                            }
                            Text((if (st.paise < 0 && !last) "−" else "") + rupeesWhole(kotlin.math.abs(st.paise)), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
    if (r.pareto.size >= 3) {
        item { SectionLabel("The few shops behind most of it") }
        item {
            Group {
                val cut = r.pareto.indexOfFirst { it.cumulativePercent >= 80 }.let { if (it < 0) r.pareto.lastIndex else it }
                r.pareto.take(cut + 1).take(6).forEachIndexed { i, sh ->
                    GroupRow(sh.name, rupeesWhole(sh.paise), subtitle = "${sh.cumulativePercent}% of spending up to here", divider = i < minOf(cut, 5))
                }
            }
        }
    }
    if (r.modes.size > 1) {
        item { SectionLabel("How you paid") }
        item {
            Group {
                Column(Modifier.padding(16.dp)) {
                    val palette = aagaaru.categories
                    val segs = r.modes.mapIndexed { i, (m, p) -> Segment(m.label, p, palette[i % palette.size]) }
                    SegmentBar(segs, "How you paid: " + segs.joinToString { "${it.label} ${rupeesWhole(it.paise)}" })
                }
            }
        }
    }
    if (r.buying.size > 1) {
        item { SectionLabel("How groceries were bought") }
        item {
            Group {
                Column(Modifier.padding(16.dp)) {
                    val palette = aagaaru.categories
                    val segs = r.buying.mapIndexed { i, (k, p) -> Segment(k.label, p, palette[(i + 3) % palette.size]) }
                    SegmentBar(segs, "Groceries: " + segs.joinToString { "${it.label} ${rupeesWhole(it.paise)}" })
                }
            }
        }
    }
    if (r.gaps.isNotEmpty()) {
        item { SectionLabel("Months that look quiet") }
        item {
            Group {
                r.gaps.take(4).forEachIndexed { i, g ->
                    GroupRow(
                        "Account ending ${g.accountLast4}, " + g.month.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH),
                        "${g.entries} of about ${g.usual}",
                        subtitle = "Far fewer bank SMS than usual; some spends may be missing. A statement import fills them in.",
                        divider = i < minOf(3, r.gaps.lastIndex),
                    )
                }
            }
        }
    }
}

private fun reportItems(scope: androidx.compose.foundation.lazy.LazyListScope, r: MonthReport) = with(scope) {
    item { Headline(r) }
    // R24, D2: no line about "usual" with nothing to compare, and the right plural.
    if (r.historyMonths in 1..2) {
        val months = if (r.historyMonths == 1) "1 earlier month has" else "${r.historyMonths} earlier months have"
        item { Note("Only $months spends, so \"usual\" is a rough guide here.") }
    }
    if (r.totalPaise == 0L) return@with

    if (r.overruns.isNotEmpty()) {
        item { SectionLabel(stringResource(R.string.label_over_budget)) }
        item {
            Group {
                r.overruns.forEachIndexed { i, o ->
                    AmountRow(o.category, "+" + rupees(o.overByPaise), Red,
                        "${rupees(o.spentPaise)} of ${rupees(o.budgetPaise)}", i < r.overruns.lastIndex)
                }
            }
        }
    }
    if (r.rises.isNotEmpty()) {
        item { SectionLabel(stringResource(R.string.label_spent_more)) }
        item {
            Group {
                r.rises.forEachIndexed { i, c ->
                    AmountRow(c.category, "+" + rupees(c.changePaise), Red,
                        "${rupees(c.spentPaise)}, usually ${rupees(c.typicalPaise)}",
                        divider = c.merchants.isNotEmpty() || i < r.rises.lastIndex)
                    c.merchants.forEachIndexed { j, m ->
                        AmountRow(m.merchant, "+" + rupees(m.risePaise), null,
                            "${m.count} spend${if (m.count == 1) "" else "s"}, usually ${rupees(m.typicalPaise)}",
                            divider = j < c.merchants.lastIndex || i < r.rises.lastIndex, indent = true)
                    }
                }
            }
        }
    }
    if (r.oneOffs.isNotEmpty()) {
        item { SectionLabel(stringResource(R.string.label_big_one_off)) }
        item {
            Group {
                r.oneOffs.forEachIndexed { i, o ->
                    AmountRow(o.merchant, rupees(o.amountPaise), null,
                        "${o.category}, ${dayMonth.format(o.date)}, first time in 6 months", i < r.oneOffs.lastIndex)
                }
            }
        }
    }
    if (r.savings.isNotEmpty()) {
        item { SectionLabel(stringResource(R.string.label_went_well)) }
        item {
            Group {
                r.savings.forEachIndexed { i, c ->
                    AmountRow(c.category, "−" + rupees(-c.changePaise), Green,
                        "${rupees(c.spentPaise)}, usually ${rupees(c.typicalPaise)}", i < r.savings.lastIndex)
                }
            }
        }
    }
    item {
        Note(
            "\"Usual\" is the middle month of the 6 before" +
                (if (r.isComplete) "" else ", counted up to the same date") +
                ". Budgets shown are the ones set now. Spends you marked as duplicates are left out.",
        )
    }
}

@Composable
private fun MonthSwitcher(month: YearMonth, earliest: YearMonth?, onMonth: (YearMonth) -> Unit) {
    val current = com.inbakumar.finance.app.data.currentMonth(java.time.ZoneId.of("Asia/Kolkata"))
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        IconButton(onClick = { onMonth(month.minusMonths(1)) }, enabled = earliest == null || month.isAfter(earliest)) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
        }
        Text(monthName.format(shownMonth(month)), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        IconButton(onClick = { onMonth(month.plusMonths(1)) }, enabled = month.isBefore(current)) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
        }
    }
}

@Composable
private fun Headline(r: MonthReport) {
    val name = shownMonth(r.month).month.getDisplayName(java.time.format.TextStyle.FULL, Locale.ENGLISH)
    val period = if (r.isComplete) "in $name" else "so far this month (to ${r.throughDay} $name)"
    val change = r.changePaise
    val compare = when {
        r.historyMonths == 0 -> "There's no earlier month to compare with yet."
        change > 0 -> "That's ${rupees(change)} more than usual" + (if (r.isComplete) "." else " by this date.")
        change < 0 -> "That's ${rupees(-change)} less than usual" + (if (r.isComplete) "." else " by this date.")
        else -> "That's about usual."
    }
    Group {
        Column(Modifier.padding(16.dp)) {
            Text(
                rupees(r.totalPaise),
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = when { r.historyMonths == 0 -> Color.Unspecified; change > 0 -> Red; change < 0 -> Green; else -> Color.Unspecified },
            )
            Text("Spent $period. $compare", color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (r.budgetTotalPaise > 0 && r.isComplete) {
                Text(
                    "Your budgets add up to ${rupees(r.budgetTotalPaise)} a month; ${r.overruns.size} went over.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun AmountRow(
    title: String,
    value: String,
    valueColor: Color?,
    subtitle: String,
    divider: Boolean,
    indent: Boolean = false,
) {
    Row(
        Modifier.fillMaxWidth().padding(start = if (indent) 32.dp else 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, maxLines = 1, fontSize = if (indent) 15.sp else 17.sp)
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, maxLines = 1)
        }
        Text(value, color = valueColor ?: MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 12.dp))
    }
    if (divider) HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.background)
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 13.sp,
        modifier = Modifier.padding(horizontal = 32.dp, vertical = 4.dp),
    )
}
