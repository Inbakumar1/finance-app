package com.inbakumar.finance.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inbakumar.finance.core.insights.InsightLine
import com.inbakumar.finance.core.questions.Question
import java.time.YearMonth

/**
 * The Questions card (#76): what Aagaaru isn't sure about, each with one-tap answers. Nothing
 * changes until Don taps; each question says why it asks.
 */
@Composable
fun QuestionsCard(questions: List<Question>, onAnswer: (Question, String) -> Unit) {
    if (questions.isEmpty()) return
    Group {
        Column(Modifier.padding(16.dp).testTag("questions-card"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Quiz, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(
                    if (questions.size == 1) "1 question for you" else "${questions.size} questions for you",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            questions.forEachIndexed { i, q ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(q.title, style = MaterialTheme.typography.titleSmall)
                Text(q.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    q.answers.forEach { a -> OutlinedButton(onClick = { onAnswer(q, a.code) }) { Text(a.label) } }
                }
            }
        }
    }
}

/** This month in a few lines (item 21): budget, projection, top category, one-offs and last month. */
@Composable
fun InsightsCard(lines: List<InsightLine>, onLine: ((InsightLine) -> Unit)? = null) {
    if (lines.isEmpty()) return
    Group {
        Column(Modifier.padding(16.dp).testTag("insights-card"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Insights", style = MaterialTheme.typography.titleMedium)
            lines.forEach { line ->
                val color = when (line.tone) {
                    InsightLine.Tone.GOOD -> aagaaru.good
                    InsightLine.Tone.WARN -> aagaaru.outflow
                    InsightLine.Tone.PLAIN -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                // Each line opens what it talks about (#89).
                Row(
                    Modifier.heightIn(min = Space.minTouch).fillMaxWidth().clickable(enabled = onLine != null) { onLine?.invoke(line) },
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(Modifier.padding(top = 6.dp).size(8.dp).background(color, RoundedCornerShape(4.dp)))
                    Spacer(Modifier.width(10.dp))
                    Text(line.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    if (onLine != null) {
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * The combination chart (item 18): each month's spending as stacked Regular (teal), Exceptional
 * (terracotta) and Unclassified (grey) bars, a blue dashed budget line from the month a budget was
 * set, and a grey dashed average. Tap a month to see its breakdown below.
 */
@Composable
fun CombinationChart(
    splits: List<MonthSplit>,
    averagePaise: Long,
    selected: YearMonth,
    onMonth: (YearMonth) -> Unit,
    modifier: Modifier = Modifier,
    /** Opens that month's spends; shown as "See spends" beside the touched month's figures (#83, #89). */
    onOpenMonth: ((YearMonth) -> Unit)? = null,
    /** Months shown at once; arrows move the view a month at a time (#102). */
    window: Int = 12,
) {
    ChartPager(splits.size, window, { monthYearShort(splits[it].month) }, modifier) { from, to ->
        CombinationChartBody(splits.subList(from, to), averagePaise, selected, onMonth, Modifier, onOpenMonth)
    }
}

@Composable
private fun CombinationChartBody(
    splits: List<MonthSplit>,
    averagePaise: Long,
    selected: YearMonth,
    onMonth: (YearMonth) -> Unit,
    modifier: Modifier,
    onOpenMonth: ((YearMonth) -> Unit)?,
) {
    if (splits.isEmpty()) return
    var picked by remember(splits) { mutableStateOf<Int?>(null) }
    val intro = rememberIntro(splits.size)
    val edgePx = with(androidx.compose.ui.platform.LocalDensity.current) { 8.dp.toPx() }
    val regular = MaterialTheme.colorScheme.primary
    val exceptional = aagaaru.outflow
    val unclassified = MaterialTheme.colorScheme.outlineVariant
    val budgetColor = aagaaru.info
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(fontSize = 10.sp, color = muted)
    val selectedStyle = TextStyle(fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurface)
    val description = splits.joinToString(", ") { s -> "${trendLabels(listOf(s.month)).first()} ${shortRupees(s.totalPaise)}" }
    Column(modifier.fillMaxWidth()) {
        Canvas(
            Modifier.fillMaxWidth().height(200.dp).testTag("combination-chart")
                .semantics { contentDescription = "Monthly spending by class: $description" }
                .chartTouch(
                    splits,
                    indexAt = { x, width ->
                        val slot = (width - 2 * edgePx) / splits.size
                        ((x - edgePx) / slot).toInt().coerceIn(0, splits.lastIndex)
                    },
                    onIndex = { picked = it },
                    onTap = { picked = it; onMonth(splits[it].month) },
                ),
        ) {
            val top = 12.dp.toPx()
            val bottom = size.height - 18.dp.toPx()
            val left = 8.dp.toPx()
            val slot = (size.width - 2 * left) / splits.size
            val barWidth = slot * 0.6f
            val max = maxOf(
                splits.maxOf { it.totalPaise }, averagePaise, splits.mapNotNull { it.budgetPaise }.maxOrNull() ?: 0L, 1L,
            ).toFloat()
            // Bars grow from the baseline as the chart draws in (items 15 and 22).
            fun y(v: Long) = bottom - (v / max) * (bottom - top) * intro
            splits.forEachIndexed { i, s ->
                val x = left + i * slot + (slot - barWidth) / 2
                var base = bottom
                listOf(s.regularPaise to regular, s.exceptionalPaise to exceptional, s.unclassifiedPaise to unclassified).forEach { (v, c) ->
                    if (v > 0) {
                        val h = bottom - y(v)
                        drawRect(c, Offset(x, base - h), Size(barWidth, h))
                        base -= h
                    }
                }
                if (s.month == selected || i == picked) {
                    drawRect(muted.copy(alpha = if (i == picked) 0.20f else 0.12f), Offset(left + i * slot, top), Size(slot, bottom - top))
                }
                val label = measurer.measure(trendLabels(listOf(s.month)).first(), if (s.month == selected) selectedStyle else labelStyle)
                drawText(label, topLeft = Offset(left + i * slot + (slot - label.size.width) / 2, bottom + 3.dp.toPx()))
            }
            // The budget line steps month by month, from the first month with a budget.
            splits.forEachIndexed { i, s ->
                val b = s.budgetPaise ?: return@forEachIndexed
                drawLine(
                    budgetColor, Offset(left + i * slot, y(b)), Offset(left + (i + 1) * slot, y(b)), strokeWidth = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
                )
            }
            if (averagePaise > 0) {
                drawLine(
                    muted, Offset(left, y(averagePaise)), Offset(size.width - left, y(averagePaise)), strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
                )
            }
        }
        val p = picked
        if (p != null && p in splits.indices) {
            val m = splits[p]
            val vsAvg = if (averagePaise > 0) (m.totalPaise - averagePaise) * 100 / averagePaise else null
            ChartReadout(
                title = monthTitle(m.month) + " · " + shortRupees(m.totalPaise),
                figures = listOfNotNull(
                    "Regular" to shortRupees(m.regularPaise),
                    "Exceptional" to shortRupees(m.exceptionalPaise),
                    "Unclassified" to shortRupees(m.unclassifiedPaise),
                    m.budgetPaise?.let { "Budget" to shortRupees(it) },
                    vsAvg?.let { "Against average" to (if (it >= 0) "+$it%" else "$it%") },
                ),
                action = if (onOpenMonth != null) "See spends" else null,
                onAction = onOpenMonth?.let { open -> { open(m.month) } },
            )
        } else {
            Text(
                "Touch or slide across the bars for each month's figures",
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                modifier = Modifier.padding(start = 12.dp, top = 4.dp),
            )
        }
        Row(Modifier.padding(start = 8.dp, top = 4.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Legend(regular, "Regular", dashed = false)
            Legend(exceptional, "Exceptional", dashed = false)
            Legend(unclassified, "Unclassified", dashed = false)
            if (splits.any { it.budgetPaise != null }) Legend(budgetColor, "Budget", dashed = true)
            if (averagePaise > 0) Legend(muted, "Average ${shortRupees(averagePaise)}", dashed = true)
        }
    }
}

@Composable
private fun Legend(color: Color, label: String, dashed: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (dashed) {
            Canvas(Modifier.width(16.dp).height(8.dp)) {
                drawLine(
                    color, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), strokeWidth = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())),
                )
            }
        } else {
            Box(Modifier.size(10.dp).background(color, RoundedCornerShape(3.dp)))
        }
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * A card's line under "Your cards this cycle" (sheet rows 10 to 12): which account it is, when its
 * statement is made, and progress to its milestones and fee waiver. Tap to link or change.
 */
@Composable
fun CardCycleRow(
    card: com.inbakumar.finance.core.rewards.CardRules,
    link: com.inbakumar.finance.app.data.CardLinkEntity?,
    progress: com.inbakumar.finance.core.rewards.CardProgress?,
    onOpen: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(card.name, style = MaterialTheme.typography.bodyLarge)
        val linked = link?.last4
        Text(
            if (linked == null) "Not linked. Tap to pick its card digits and statement day, so caps and milestones count."
            else "Card ••$linked · " + (link.statementDay?.let { "statement on day $it" } ?: "calendar months") +
                (progress?.let { " · ${shortRupees(it.cycleSpendRupees * 100)} this cycle" } ?: ""),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        progress?.milestones?.forEach { m ->
            ProgressLine(m.description, m.doneRupees, m.needRupees.toLong(), if (m.reached) aagaaru.good else MaterialTheme.colorScheme.primary)
        }
        progress?.feeWaiver?.let { (done, need) ->
            ProgressLine("Annual fee waived at ${shortRupees(need * 100L)} a year", done, need.toLong(), aagaaru.gold)
        }
    }
}

@Composable
private fun ProgressLine(label: String, done: Long, need: Long, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row {
            Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            Text(
                "${shortRupees(done * 100)} of ${shortRupees(need * 100)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ShareBar(if (need <= 0) 1f else (done.toFloat() / need).coerceIn(0f, 1f), color)
    }
}

/** Link a card to the digits on Don's card and the day its statement is made, or unlink it. */
@Composable
fun LinkCardDialog(
    cardName: String,
    current: com.inbakumar.finance.app.data.CardLinkEntity?,
    digits: List<String>,
    onSave: (last4: String?, statementDay: Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    var last4 by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(current?.last4) }
    var dayText by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(current?.statementDay?.toString().orEmpty()) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Link $cardName") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Pick the last digits on this card, as your bank SMS show them, and the day its statement is made. " +
                        "Aagaaru then counts this cycle's spends, so caps and milestones show right.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (digits.isEmpty()) {
                    Text("No card digits yet. They appear once bank SMS are read.", style = MaterialTheme.typography.bodySmall)
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    digits.forEach { d ->
                        androidx.compose.material3.FilterChip(selected = last4 == d, onClick = { last4 = d }, label = { Text("••$d") })
                    }
                }
                androidx.compose.material3.OutlinedTextField(
                    value = dayText,
                    onValueChange = { dayText = it.filter(Char::isDigit).take(2) },
                    label = { Text("Statement day (1 to 31), empty for calendar months") },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                    ),
                )
                if (current?.last4 != null) {
                    androidx.compose.material3.TextButton(onClick = { onSave(null, null) }) { Text("Unlink this card") }
                }
            }
        },
        confirmButton = {
            val day = dayText.toIntOrNull()
            androidx.compose.material3.TextButton(
                onClick = { onSave(last4, day) },
                enabled = last4 != null && (dayText.isEmpty() || day in 1..31),
            ) { Text(tr("Save")) }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}
