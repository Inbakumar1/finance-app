package com.inbakumar.finance.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * 1.1 (Stage C): the few chart shapes the purpose needs, each answering one question at a glance.
 * Every chart carries its own headline (what it says, in words) and direct labels in place of a
 * legend, and a description for TalkBack. Drawn by the app itself; no chart library.
 */

/** A chart's headline: the one thing it says, in a sentence, above the chart. */
@Composable
fun ChartHeadline(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleSmall, modifier = modifier)
}

/** A thin line of the values over time, with a dot on the newest one. For trend at a glance (net worth, a bill's amount). */
@Composable
fun Sparkline(points: List<Long>, color: Color, description: String, modifier: Modifier = Modifier, height: Dp = 44.dp) {
    if (points.size < 2) return
    val min = points.min()
    val max = points.max()
    val span = (max - min).takeIf { it > 0 } ?: 1L
    val baseline = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier.fillMaxWidth().height(height).semantics { contentDescription = description }) {
        val pad = 4.dp.toPx()
        val w = size.width - 2 * pad
        val h = size.height - 2 * pad
        fun at(i: Int) = Offset(pad + w * i / (points.size - 1), pad + h * (1f - (points[i] - min).toFloat() / span))
        drawLine(baseline, Offset(pad, size.height - pad), Offset(size.width - pad, size.height - pad), strokeWidth = 1.dp.toPx())
        val path = Path().apply {
            moveTo(at(0).x, at(0).y)
            for (i in 1 until points.size) lineTo(at(i).x, at(i).y)
        }
        drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        drawCircle(color, 3.5.dp.toPx(), at(points.lastIndex))
    }
}

/** One part of a [SegmentBar]: its name, amount and colour. */
data class Segment(val label: String, val paise: Long, val color: Color)

/**
 * One bar split into parts, with each part named under it (no legend). For "what makes up this total":
 * what Don owns by kind, or a month's money out.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SegmentBar(segments: List<Segment>, description: String, modifier: Modifier = Modifier) {
    val parts = segments.filter { it.paise > 0 }
    val total = parts.sumOf { it.paise }
    if (total <= 0) return
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.fillMaxWidth().height(14.dp).semantics { contentDescription = description }) {
            var x = 0f
            val gap = 2.dp.toPx()
            parts.forEachIndexed { i, s ->
                val w = size.width * s.paise / total
                val drawn = (w - if (i < parts.lastIndex) gap else 0f).coerceAtLeast(1f)
                drawRoundRect(s.color, Offset(x, 0f), Size(drawn, size.height), CornerRadius(3.dp.toPx(), 3.dp.toPx()))
                x += w
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            parts.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).background(s.color, CircleShape))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "${s.label} ${rupeesWhole(s.paise)} (${(s.paise * 100 / total)}%)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * Own against owe: two bars from one centre line, what Don owns to the right and what he owes to the
 * left, so the gap between them reads as net worth.
 */
@Composable
fun OwnOweBars(ownPaise: Long, owePaise: Long, modifier: Modifier = Modifier) {
    val top = maxOf(ownPaise, owePaise, 1L)
    val ownColor = aagaaru.good
    val oweColor = aagaaru.outflow
    val axis = MaterialTheme.colorScheme.outline
    Column(modifier.fillMaxWidth()) {
        Canvas(
            Modifier.fillMaxWidth().height(18.dp).semantics {
                contentDescription = "You own ${rupeesWhole(ownPaise)} and owe ${rupeesWhole(owePaise)}"
            },
        ) {
            val mid = size.width / 2
            val half = size.width / 2 - 2.dp.toPx()
            val r = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            val ow = half * owePaise / top
            val nw = half * ownPaise / top
            if (ow > 0) drawRoundRect(oweColor, Offset(mid - ow, 0f), Size(ow, size.height), r)
            if (nw > 0) drawRoundRect(ownColor, Offset(mid, 0f), Size(nw, size.height), r)
            drawLine(axis, Offset(mid, -2f), Offset(mid, size.height + 2f), strokeWidth = 1.5.dp.toPx())
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text("Owe ${rupeesWhole(owePaise)}", style = MaterialTheme.typography.bodySmall, color = oweColor, modifier = Modifier.weight(1f))
            Text(
                "Own ${rupeesWhole(ownPaise)}", style = MaterialTheme.typography.bodySmall, color = ownColor,
                textAlign = TextAlign.End, modifier = Modifier.weight(1f),
            )
        }
    }
}

/** A mark on a [TimelineStrip]: the day from today, what it is, and whether it needs action now. */
data class TimelineMark(val dayFromToday: Int, val label: String, val urgent: Boolean)

/**
 * The next [days] days as one line, a dot on each bill's due day: red within 3 days, otherwise the
 * quiet colour. Answers "when do my bills fall?" without reading dates.
 */
@Composable
fun TimelineStrip(marks: List<TimelineMark>, days: Int = 30, modifier: Modifier = Modifier) {
    val line = MaterialTheme.colorScheme.outlineVariant
    val quiet = MaterialTheme.colorScheme.primary
    val urgent = aagaaru.outflow
    val shown = marks.filter { it.dayFromToday in 0..days }
    Column(modifier.fillMaxWidth()) {
        Canvas(
            Modifier.fillMaxWidth().height(22.dp).semantics {
                contentDescription = if (shown.isEmpty()) "No bills in the next $days days" else
                    shown.joinToString("; ") { "${it.label} in ${it.dayFromToday} days" }
            },
        ) {
            val y = size.height / 2
            val pad = 6.dp.toPx()
            val w = size.width - 2 * pad
            drawLine(line, Offset(pad, y), Offset(size.width - pad, y), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            // Week ticks, so a dot's distance reads as days.
            for (d in 7..days step 7) {
                val x = pad + w * d / days
                drawLine(line, Offset(x, y - 4.dp.toPx()), Offset(x, y + 4.dp.toPx()), strokeWidth = 1.dp.toPx())
            }
            shown.sortedBy { it.urgent }.forEach { m ->
                drawCircle(if (m.urgent) urgent else quiet, 5.dp.toPx(), Offset(pad + w * m.dayFromToday / days, y))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Text(tr("Today"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text("$days days", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Value against a target: the bar is how far along, the tick is the target. For "am I on track?"
 * (dues against savings, a budget).
 */
@Composable
fun BulletBar(valuePaise: Long, targetPaise: Long, over: Boolean, description: String, modifier: Modifier = Modifier) {
    val track = MaterialTheme.colorScheme.outlineVariant
    val fill = if (over) aagaaru.outflow else aagaaru.good
    val tick = MaterialTheme.colorScheme.onSurface
    val top = maxOf(valuePaise, targetPaise, 1L) * 11 / 10
    Canvas(modifier.fillMaxWidth().height(12.dp).semantics { contentDescription = description }) {
        val r = CornerRadius(size.height / 2, size.height / 2)
        drawRoundRect(track, cornerRadius = r)
        val w = size.width * valuePaise / top
        if (w > 0) drawRoundRect(fill, size = Size(maxOf(w, size.height), size.height), cornerRadius = r)
        val tx = size.width * targetPaise / top
        drawLine(tick, Offset(tx, -3f), Offset(tx, size.height + 3f), strokeWidth = 2.dp.toPx())
    }
}

/** One month of the ribbon: its short name and its Regular and Exceptional spends. */
data class RibbonMonth(val label: String, val regularPaise: Long, val exceptionalPaise: Long)

/**
 * P6 (1.1): Regular as a steady band at the bottom, Exceptional stacked on top, month after month,
 * so a one-off month stands out against the steady base. Labels sit at the right end, not in a legend.
 */
@Composable
fun RibbonChart(months: List<RibbonMonth>, modifier: Modifier = Modifier) {
    if (months.size < 2) return
    val regular = MaterialTheme.colorScheme.primary
    // Amber, as on Home's split: red is kept for what needs acting on now.
    val exceptional = aagaaru.warn
    val top = months.maxOf { it.regularPaise + it.exceptionalPaise }.coerceAtLeast(1L)
    val last = months.last()
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Bottom) {
            Canvas(
                Modifier.weight(1f).height(120.dp).semantics {
                    contentDescription = months.joinToString("; ") {
                        "${it.label}: regular ${rupeesWhole(it.regularPaise)}, exceptional ${rupeesWhole(it.exceptionalPaise)}"
                    }
                },
            ) {
                val n = months.size
                fun x(i: Int) = size.width * i / (n - 1)
                fun y(p: Long) = size.height * (1f - p.toFloat() / top)
                val base = Path().apply {
                    moveTo(0f, size.height)
                    months.forEachIndexed { i, m -> lineTo(x(i), y(m.regularPaise)) }
                    lineTo(size.width, size.height)
                    close()
                }
                val band = Path().apply {
                    months.forEachIndexed { i, m -> if (i == 0) moveTo(x(i), y(m.regularPaise + m.exceptionalPaise)) else lineTo(x(i), y(m.regularPaise + m.exceptionalPaise)) }
                    for (i in n - 1 downTo 0) lineTo(x(i), y(months[i].regularPaise))
                    close()
                }
                drawPath(base, regular.copy(alpha = 0.55f))
                drawPath(band, exceptional.copy(alpha = 0.55f))
                // Dashed grid at half the top, so heights read without an axis.
                drawLine(
                    regular.copy(alpha = 0.25f), Offset(0f, size.height / 2), Offset(size.width, size.height / 2),
                    strokeWidth = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                )
            }
            Column(Modifier.padding(start = 8.dp).width(96.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Exceptional ${rupeesWhole(last.exceptionalPaise)}", style = MaterialTheme.typography.labelSmall, color = exceptional)
                Text("Regular ${rupeesWhole(last.regularPaise)}", style = MaterialTheme.typography.labelSmall, color = regular)
            }
        }
        Row(Modifier.fillMaxWidth().padding(end = 104.dp)) {
            Text(months.first().label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text(last.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
