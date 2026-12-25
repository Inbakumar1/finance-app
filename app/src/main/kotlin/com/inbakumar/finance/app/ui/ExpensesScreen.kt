package com.inbakumar.finance.app.ui

import androidx.compose.foundation.background
import com.inbakumar.finance.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.inbakumar.finance.app.data.TransactionEntity
import java.time.YearMonth
import java.time.ZoneId

/**
 * Expenses analysis: the month as a donut, a bar list or a plain list, and the
 * monthly trend with its average below. Tapping a category opens its own page.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpensesScreen(
    state: ExpensesState,
    onMonth: (YearMonth) -> Unit,
    onCategory: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** Opens a month's spends from the monthly chart (#83, #89). */
    onOpenMonth: (YearMonth) -> Unit = onMonth,
) {
    var view by rememberSaveable { mutableIntStateOf(0) }
    LazyColumn(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        item { LargeTitle(stringResource(R.string.nav_expenses)) }
        item { MonthSwitcher(state.month, onMonth) }
        item {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                listOf("Chart", "Bars", "List").forEachIndexed { i, label ->
                    SegmentedButton(
                        selected = view == i,
                        onClick = { view = i },
                        shape = SegmentedButtonDefaults.itemShape(i, 3),
                    ) { Text(label) }
                }
            }
        }
        if (!state.loading && state.totalPaise == 0L) {
            item { Group { GroupRow("No counted spends in ${monthTitle(state.month)}.", "", divider = false) } }
        } else {
            when (view) {
                0 -> item { DonutCard(state, onCategory) }
                1 -> item { BarsCard(state, onCategory) }
                else -> item { ListCard(state, onCategory) }
            }
        }
        if (state.splits.isNotEmpty()) {
            // Item 18: every month by class, with the budget and the average; tap a month to open it.
            item { SectionLabel(stringResource(R.string.label_monthly_expenses_touch)) }
            item {
                Group { CombinationChart(state.splits, state.averagePaise, state.month, onMonth, Modifier.padding(8.dp), onOpenMonth = onOpenMonth) }
            }
            // P6 (1.1): the ribbon: Regular as the steady base, Exceptional on top, so a one-off month stands out.
            val ribbon = state.splits.takeLast(12)
            if (ribbon.size >= 3) {
                item {
                    Group {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            val avgEx = ribbon.dropLast(1).map { it.exceptionalPaise }.average().toLong()
                            val now = ribbon.last()
                            ChartHeadline(
                                when {
                                    now.exceptionalPaise > avgEx * 3 / 2 && now.exceptionalPaise > 0 ->
                                        "One-off spends are high this month: ${rupeesWhole(now.exceptionalPaise)} against ${rupeesWhole(avgEx)} usual"
                                    else -> "Regular ${rupeesWhole(now.regularPaise)} and one-off ${rupeesWhole(now.exceptionalPaise)} this month"
                                },
                            )
                            RibbonChart(ribbon.map { RibbonMonth(monthYearShort(it.month), it.regularPaise, it.exceptionalPaise) })
                        }
                    }
                }
            }
        } else if (state.trend.isNotEmpty()) {
            item { SectionLabel(stringResource(R.string.label_monthly_expenses)) }
            item {
                Group {
                    TrendChart(
                        totals = state.trend.map { it.totalPaise },
                        labels = trendLabels(state.trend.map { it.month }),
                        averagePaise = state.averagePaise,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(8.dp),
                        height = 190.dp,
                        onOpen = { i -> onOpenMonth(state.trend[i].month) },
                        openLabel = "See spends",
                        months = state.trend.map { it.month },
                    )
                }
            }
        }
        item {
            Text(
                "Categories switched off in Categories are left out of these totals.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp),
            )
        }
        item { Spacer(Modifier.height(88.dp)) }
    }
}

@Composable
private fun DonutCard(state: ExpensesState, onCategory: (String) -> Unit) {
    val colors = state.slices.map { categoryColor(it.category) }
    Group {
        DonutChart(
            values = state.slices.map { it.totalPaise },
            colors = colors,
            modifier = Modifier.padding(horizontal = 32.dp, vertical = 16.dp),
            thickness = 46.dp,
            percentLabels = true,
            description = state.slices.joinToString(", ") { "${it.category} ${it.percent}%" },
            // A tap on a slice opens that category, like its row below (#88).
            onSlice = { i ->
                val c = state.slices[i].category
                if (c != com.inbakumar.finance.core.insights.Insights.OTHER) onCategory(c)
            },
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(monthTitle(state.month), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(rupeesWhole(state.totalPaise), style = MaterialTheme.typography.titleLarge)
                Text("${state.count} spends", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        state.slices.forEachIndexed { i, s ->
            Row(
                Modifier.fillMaxWidth()
                    .clickable(enabled = s.category != com.inbakumar.finance.core.insights.Insights.OTHER) { onCategory(s.category) }
                    .heightIn(min = Space.minTouch).padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(12.dp).background(colors[i], CircleShape))
                Spacer(Modifier.width(12.dp))
                Text(s.category, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${s.percent}%", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(end = 12.dp))
                Text(rupeesWhole(s.totalPaise))
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun BarsCard(state: ExpensesState, onCategory: (String) -> Unit) {
    val top = state.shares.firstOrNull()?.totalPaise ?: 1L
    Group {
        Text(
            "${monthTitle(state.month)} · ${rupeesWhole(state.totalPaise)}",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(16.dp),
        )
        state.shares.forEach { s ->
            val color = categoryColor(s.category)
            Column(
                Modifier.heightIn(min = Space.minTouch).fillMaxWidth().clickable { onCategory(s.category) }.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row {
                    Text(s.category, color = color, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                    Text(rupeesWhole(s.totalPaise), style = MaterialTheme.typography.labelLarge)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.fillMaxWidth(fraction = (s.totalPaise.toFloat() / top).coerceIn(0.02f, 1f) * 0.85f)
                            .height(14.dp).clip(RoundedCornerShape(7.dp)).background(color),
                    )
                    Text(
                        "${s.percent}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ListCard(state: ExpensesState, onCategory: (String) -> Unit) {
    Group {
        state.shares.forEachIndexed { i, s ->
            Row(
                Modifier.fillMaxWidth().clickable { onCategory(s.category) }.heightIn(min = 56.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CategoryBadge(s.category)
                Spacer(Modifier.width(12.dp))
                Text(s.category, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Column(horizontalAlignment = Alignment.End) {
                    Text(rupees(s.totalPaise))
                    Text("${s.percent}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (i < state.shares.lastIndex) HorizontalDivider(Modifier.padding(start = 64.dp), color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

/**
 * One category: a strip of this month's categories to swipe
 * across, the month, its spends and its own trend.
 */
@Composable
fun CategoryDetailScreen(
    state: CategoryDetailState,
    zone: ZoneId,
    onCategory: (String) -> Unit,
    onMonth: (YearMonth) -> Unit,
    onOpen: (TransactionEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val category = state.category ?: return
    val color = categoryColor(category)
    LazyColumn(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        item {
            LazyRow(
                Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
            ) {
                items(state.strip) { c ->
                    val selected = c == category
                    Column(
                        Modifier.clip(RoundedCornerShape(12.dp))
                            .background(if (selected) categoryColor(c).copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface)
                            .heightIn(min = Space.minTouch).clickable { onCategory(c) }.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CategoryBadge(c, 32.dp)
                        Text(
                            c, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(64.dp), textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
        item {
            Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                CategoryBadge(category, 44.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(category, style = MaterialTheme.typography.titleLarge, color = color)
                    Text(
                        "${rupeesWhole(state.totalPaise)} in ${monthTitle(state.month)}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item { MonthSwitcher(state.month, onMonth) }
        if (state.rows.isEmpty()) {
            item { Group { GroupRow("No spends in this category this month.", "", divider = false) } }
        } else {
            item {
                Group { state.rows.forEachIndexed { i, t -> TransactionRow(t, zone, divider = i < state.rows.lastIndex, onClick = { onOpen(t) }) } }
            }
        }
        if (state.trend.isNotEmpty()) {
            item { SectionLabel("$category trend") }
            item {
                Group {
                    Text(
                        "Last ${minOf(state.trend.size, 6)} months: ${rupeesWhole(state.allTimePaise)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, top = 12.dp),
                    )
                    TrendChart(
                        totals = state.trend.map { it.totalPaise },
                        labels = trendLabels(state.trend.map { it.month }),
                        averagePaise = state.averagePaise,
                        color = color,
                        modifier = Modifier.padding(8.dp),
                        onOpen = { i -> onMonth(state.trend[i].month) },
                        openLabel = "Show month",
                        months = state.trend.map { it.month },
                    )
                }
            }
        }
        item { Spacer(Modifier.height(88.dp)) }
    }
}
