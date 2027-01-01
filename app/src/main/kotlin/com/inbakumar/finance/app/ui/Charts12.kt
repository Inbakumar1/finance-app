@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.inbakumar.finance.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.inbakumar.finance.core.wealth.AssetClass
import com.inbakumar.finance.core.wealth.Targets
import java.time.LocalDate

/** 1.2.0 charts: each answers one question, with its words on the chart rather than in a legend. */

/** A colour per asset class, the same on every chart. */
@Composable
fun classColor(c: AssetClass): Color {
    val p = aagaaru.categories
    return when (c) {
        AssetClass.EQUITY -> p[1 % p.size]
        AssetClass.DEBT -> p[3 % p.size]
        AssetClass.GOLD -> aagaaru.gold
        AssetClass.CASH -> p[0]
        AssetClass.PROPERTY -> p[5 % p.size]
        AssetClass.OTHER -> MaterialTheme.colorScheme.outline
    }
}

/**
 * C1: value (solid) against what was put in (dashed), day by day. The gap between the lines is the
 * gain or loss, so "is my money growing?" is read without numbers.
 */
@Composable
fun ValueVsInvested(values: List<Long>, invested: List<Long>, description: String, modifier: Modifier = Modifier) {
    if (values.size < 2 || invested.size != values.size) return
    val up = values.last() >= invested.last()
    val valueColor = if (up) aagaaru.good else aagaaru.outflow
    val investedColor = MaterialTheme.colorScheme.onSurfaceVariant
    val lo = minOf(values.min(), invested.min())
    val hi = maxOf(values.max(), invested.max()).coerceAtLeast(lo + 1)
    Canvas(modifier.fillMaxWidth().height(96.dp).semantics { contentDescription = description }) {
        fun x(i: Int) = size.width * i / (values.size - 1)
        fun y(p: Long) = size.height * (1f - (p - lo).toFloat() / (hi - lo)) * 0.9f + size.height * 0.05f
        fun path(points: List<Long>) = Path().apply { points.forEachIndexed { i, p -> if (i == 0) moveTo(x(i), y(p)) else lineTo(x(i), y(p)) } }
        drawPath(path(invested), investedColor, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))))
        drawPath(path(values), valueColor, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
    }
}

/**
 * C4: the mix as one 100% bar, with a tick where Don's target for each class ends. A segment running
 * past its tick is more than planned; falling short of it is less.
 */
@Composable
fun AllocationBar(percents: Map<AssetClass, Int>, targets: Targets?, modifier: Modifier = Modifier) {
    val order = listOf(AssetClass.EQUITY, AssetClass.DEBT, AssetClass.GOLD, AssetClass.CASH)
    val shown = order.filter { (percents[it] ?: 0) > 0 }
    if (shown.isEmpty()) return
    val colors = order.associateWith { classColor(it) }
    val tick = MaterialTheme.colorScheme.onSurface
    val description = "Your mix: " + shown.joinToString { "${it.label} ${percents[it]}%" + (targets?.percent(it)?.let { t -> ", target $t%" } ?: "") }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.fillMaxWidth().height(16.dp).semantics { contentDescription = description }) {
            var x = 0f
            shown.forEach { c ->
                val w = size.width * (percents[c] ?: 0) / 100f
                drawRoundRect(colors.getValue(c), Offset(x, 0f), Size((w - 2.dp.toPx()).coerceAtLeast(1f), size.height), CornerRadius(3.dp.toPx()))
                x += w
            }
            if (targets != null && targets.valid) {
                var t = 0
                order.dropLast(1).forEach { c ->
                    t += targets.percent(c) ?: 0
                    val tx = size.width * t / 100f
                    drawLine(tick, Offset(tx, -4f), Offset(tx, size.height + 4f), strokeWidth = 2.dp.toPx())
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            shown.forEach { c ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).background(colors.getValue(c), CircleShape))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "${c.label} ${percents[c]}%" + (targets?.takeIf { it.valid }?.percent(c)?.let { " · target $it%" } ?: ""),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * C8 (P20): a stock's price against Don's two lines: green band below the buy line, amber above the
 * pause line, the dot is today's price.
 */
@Composable
fun PriceBand(pricePaise: Long, buyBelowPaise: Long?, pauseAbovePaise: Long?, description: String, modifier: Modifier = Modifier) {
    val lines = listOfNotNull(buyBelowPaise, pauseAbovePaise, pricePaise)
    val lo = lines.min() * 85 / 100
    val hi = (lines.max() * 115 / 100).coerceAtLeast(lo + 1)
    val good = aagaaru.good
    val warn = aagaaru.warn
    val track = MaterialTheme.colorScheme.outlineVariant
    val dot = MaterialTheme.colorScheme.onSurface
    Canvas(modifier.fillMaxWidth().height(14.dp).semantics { contentDescription = description }) {
        fun x(p: Long) = size.width * (p - lo).toFloat() / (hi - lo)
        val h = size.height * 0.5f
        val top = (size.height - h) / 2
        drawRoundRect(track, Offset(0f, top), Size(size.width, h), CornerRadius(h / 2))
        buyBelowPaise?.let { drawRoundRect(good.copy(alpha = 0.55f), Offset(0f, top), Size(x(it), h), CornerRadius(h / 2)) }
        pauseAbovePaise?.let { drawRoundRect(warn.copy(alpha = 0.55f), Offset(x(it), top), Size(size.width - x(it), h), CornerRadius(h / 2)) }
        drawCircle(dot, size.height / 2, Offset(x(pricePaise), size.height / 2))
    }
}

/** Plain bars, one per month, the last one in the strong colour: "am I putting in as much as before?". */
@Composable
fun MonthBars(months: List<Pair<String, Long>>, description: String, modifier: Modifier = Modifier) {
    if (months.isEmpty() || months.all { it.second <= 0 }) return
    val top = months.maxOf { it.second }.coerceAtLeast(1L)
    val strong = MaterialTheme.colorScheme.primary
    val quiet = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    Column(modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(56.dp).semantics { contentDescription = description }) {
            val slot = size.width / months.size
            months.forEachIndexed { i, (_, v) ->
                val h = size.height * v / top
                drawRoundRect(if (i == months.lastIndex) strong else quiet, Offset(slot * i + slot * 0.2f, size.height - h), Size(slot * 0.6f, h), CornerRadius(3.dp.toPx()))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            months.forEach { (label, _) ->
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

/**
 * C10: each day of the period as a square, darker for more spent, so the heavy days stand out. Week
 * rows start on Monday. [days] maps each day to its spend.
 */
@Composable
fun CalendarHeatmap(from: LocalDate, toExclusive: LocalDate, days: Map<LocalDate, Long>, modifier: Modifier = Modifier) {
    val list = generateSequence(from) { it.plusDays(1) }.takeWhile { it < toExclusive }.toList()
    if (list.isEmpty()) return
    val top = days.values.maxOrNull()?.coerceAtLeast(1L) ?: 1L
    val base = aagaaru.outflow
    val empty = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    val lead = from.dayOfWeek.value - 1
    val weeks = (lead + list.size + 6) / 7
    val heavy = days.entries.sortedByDescending { it.value }.take(3).filter { it.value > 0 }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(
            Modifier.fillMaxWidth().height((weeks * 18).dp).semantics {
                contentDescription = "Spend by day. Heaviest: " + heavy.joinToString { "${it.key.dayOfMonth} ${it.key.month.name.lowercase().take(3)} ${rupeesWhole(it.value)}" }
            },
        ) {
            val cell = minOf(size.width / 7, size.height / weeks)
            val gap = 2.dp.toPx()
            list.forEachIndexed { i, d ->
                val slot = lead + i
                val v = days[d] ?: 0L
                val c = if (v <= 0) empty else base.copy(alpha = 0.18f + 0.82f * (v.toFloat() / top))
                drawRoundRect(c, Offset((slot % 7) * cell, (slot / 7) * cell), Size(cell - gap, cell - gap), CornerRadius(3.dp.toPx()))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            }
        }
    }
}

/** How far through the spending month today is, 0 to 1, from the month's start day in Settings. */
fun monthPace(today: LocalDate = LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"))): Float {
    val startDay = com.inbakumar.finance.app.data.Period.startDay.coerceIn(1, 28)
    val start = if (today.dayOfMonth >= startDay) today.withDayOfMonth(startDay) else today.minusMonths(1).withDayOfMonth(startDay)
    val length = java.time.temporal.ChronoUnit.DAYS.between(start, start.plusMonths(1)).toFloat()
    return ((java.time.temporal.ChronoUnit.DAYS.between(start, today) + 1) / length).coerceIn(0f, 1f)
}

/**
 * A budget bar with a pace tick: the tick is where spending would be today if spread evenly over the
 * month, so a bar past its tick means "spending faster than the month is going".
 */
@Composable
fun PaceBar(fraction: Float, pace: Float, color: Color, description: String, modifier: Modifier = Modifier) {
    val track = MaterialTheme.colorScheme.outlineVariant
    val tick = MaterialTheme.colorScheme.onSurface
    Canvas(modifier.fillMaxWidth().height(8.dp).semantics { contentDescription = description }) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = r)
        val w = size.width * fraction.coerceIn(0f, 1f)
        if (w > 0) drawRoundRect(color, size = Size(maxOf(w, size.height), size.height), cornerRadius = r)
        val tx = size.width * pace.coerceIn(0f, 1f)
        drawLine(tick, Offset(tx, -3f), Offset(tx, size.height + 3f), strokeWidth = 2.dp.toPx())
    }
}
