package com.inbakumar.finance.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

/** ₹82K, ₹1.4L or ₹2.3Cr: short Indian amounts for chart labels. */
fun shortRupees(paise: Long): String {
    if (AmountDisplay.hidden) return "₹••"
    val r = paise / 100.0
    return when {
        r >= 1_00_00_000 -> String.format(Locale.ENGLISH, "₹%.1fCr", r / 1_00_00_000)
        r >= 1_00_000 -> String.format(Locale.ENGLISH, "₹%.1fL", r / 1_00_000)
        r >= 1_000 -> String.format(Locale.ENGLISH, "₹%.0fK", r / 1_000)
        else -> String.format(Locale.ENGLISH, "₹%.0f", r)
    }.replace(".0L", "L").replace(".0Cr", "Cr")
}

/**
 * A month-by-month line with a soft fill, the value over each point, the month under it and a
 * dashed line at [averagePaise]. The last point (this month) is drawn larger.
 */
@Composable
fun TrendChart(
    totals: List<Long>,
    labels: List<String>,
    averagePaise: Long,
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 170.dp,
    /** Opens the month at this index; with it, touching a point shows its figures and an Open button. */
    onOpen: ((Int) -> Unit)? = null,
    openLabel: String = "Open month",
    /** Months shown at once; with more, arrows move the view one month earlier or later (#102). */
    window: Int = 6,
    /** The months behind [totals], for the "Jul 2026 – Dec 2026" line over the arrows. */
    months: List<java.time.YearMonth> = emptyList(),
) {
    val all = List(totals.size) { labels.getOrElse(it) { "" } }
    val title = { i: Int -> months.getOrNull(i)?.let { monthYearShort(it) } ?: all[i] }
    ChartPager(totals.size, window, title, modifier) { from, to ->
        TrendChartBody(
            totals.subList(from, to), all.subList(from, to), averagePaise, color,
            Modifier, height, onOpen?.let { open -> { i: Int -> open(from + i) } }, openLabel,
        )
    }
}

/** "Dec 2026". */
fun monthYearShort(m: java.time.YearMonth): String =
    shownMonth(m).let { it.month.getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH) + " " + it.year }

/**
 * #102: when a chart has more months than fit, a row of arrows above it moves the view one month
 * earlier or later. It opens on the newest months.
 */
@Composable
fun ChartPager(
    count: Int,
    window: Int,
    labelOf: (Int) -> String,
    modifier: Modifier = Modifier,
    content: @Composable (from: Int, to: Int) -> Unit,
) {
    if (count <= window || window <= 0) {
        Column(modifier.fillMaxWidth()) { content(0, count) }
        return
    }
    var end by remember(count) { mutableIntStateOf(count) }
    val to = end.coerceIn(window, count)
    val from = to - window
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { end = (to - 1).coerceAtLeast(window) }, enabled = from > 0) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Earlier month")
            }
            Text(
                labelOf(from) + " – " + labelOf(to - 1),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { end = (to + 1).coerceAtMost(count) }, enabled = to < count) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Later month")
            }
        }
        content(from, to)
    }
}

@Composable
private fun TrendChartBody(
    totals: List<Long>,
    labels: List<String>,
    averagePaise: Long,
    color: Color,
    modifier: Modifier,
    height: Dp,
    onOpen: ((Int) -> Unit)?,
    openLabel: String,
) {
    var picked by remember(totals) { mutableStateOf<Int?>(null) }
    val intro = rememberIntro(totals.size)
    val measurer = rememberTextMeasurer()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val grid = MaterialTheme.colorScheme.outlineVariant
    val valueStyle = TextStyle(fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface, fontFeatureSettings = "tnum")
    val labelStyle = TextStyle(fontSize = 11.sp, color = muted)
    val description = labels.zip(totals).joinToString(", ") { (l, v) -> "$l ${shortRupees(v)}" } +
        if (averagePaise > 0) ", average ${shortRupees(averagePaise)}" else ""
    Column(modifier.fillMaxWidth()) {
    val edge = with(LocalDensity.current) { 12.dp.toPx() }
    fun indexAt(x: Float, width: Float): Int {
        if (totals.size <= 1) return 0
        val step = (width - 2 * edge) / (totals.size - 1)
        return Math.round((x - edge) / step).coerceIn(0, totals.lastIndex)
    }
    val touch = if (onOpen != null && totals.isNotEmpty()) {
        Modifier.chartTouch(totals, ::indexAt, onIndex = { picked = it }, onTap = { picked = it })
    } else Modifier
    Canvas(Modifier.fillMaxWidth().height(height).semantics { contentDescription = description }.then(touch)) {
        if (totals.isEmpty()) return@Canvas
        val top = 22.dp.toPx()
        val bottom = size.height - 20.dp.toPx()
        val left = 12.dp.toPx()
        val right = size.width - 12.dp.toPx()
        val max = maxOf(totals.max(), averagePaise, 1L).toFloat()
        val step = if (totals.size > 1) (right - left) / (totals.size - 1) else 0f
        fun x(i: Int) = if (totals.size > 1) left + i * step else (left + right) / 2
        // Points rise from the baseline as the chart draws in (items 15 and 22).
        fun y(v: Long) = bottom - (v / max) * (bottom - top) * intro
        picked?.let { p ->
            drawLine(grid, Offset(x(p), top), Offset(x(p), bottom), strokeWidth = 1.dp.toPx())
        }

        drawLine(grid, Offset(left, bottom), Offset(right, bottom), strokeWidth = 1.dp.toPx())
        // 1.2.0 average band: a usual month (the average give or take one spread of past months), shaded,
        // so a point outside it reads as unusual without doing sums.
        usualSpread(totals, averagePaise)?.let { sd ->
            val hi = y(averagePaise + sd).coerceAtLeast(top)
            val lo = y((averagePaise - sd).coerceAtLeast(0L)).coerceAtMost(bottom)
            if (lo > hi) drawRect(muted.copy(alpha = 0.12f), Offset(left, hi), androidx.compose.ui.geometry.Size(right - left, lo - hi))
        }
        val line = Path().apply {
            totals.forEachIndexed { i, v -> if (i == 0) moveTo(x(i), y(v)) else lineTo(x(i), y(v)) }
        }
        val area = Path().apply {
            addPath(line)
            lineTo(x(totals.lastIndex), bottom)
            lineTo(x(0), bottom)
            close()
        }
        drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.28f), color.copy(alpha = 0.02f)), top, bottom))
        drawPath(line, color, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
        if (averagePaise > 0) {
            val ay = y(averagePaise)
            drawLine(
                muted, Offset(left, ay), Offset(right, ay), strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())),
            )
        }
        totals.forEachIndexed { i, v ->
            val last = i == totals.lastIndex
            drawCircle(color, radius = (if (last || i == picked) 5 else 3).dp.toPx(), center = Offset(x(i), y(v)))
            val text = measurer.measure(shortRupees(v), valueStyle)
            val tx = (x(i) - text.size.width / 2).coerceIn(0f, size.width - text.size.width)
            drawText(text, topLeft = Offset(tx, y(v) - text.size.height - 4.dp.toPx()))
            val label = measurer.measure(labels.getOrElse(i) { "" }, labelStyle)
            val lx = (x(i) - label.size.width / 2).coerceIn(0f, size.width - label.size.width)
            drawText(label, topLeft = Offset(lx, bottom + 4.dp.toPx()))
        }
    }
    val p = picked
    if (onOpen != null && p != null && p in totals.indices) {
        val v = totals[p]
        val vsAvg = if (averagePaise > 0) ((v - averagePaise) * 100 / averagePaise) else null
        ChartReadout(
            title = labels.getOrElse(p) { "" } + " · " + shortRupees(v),
            figures = listOfNotNull(
                vsAvg?.let { "Against average" to (if (it >= 0) "+$it%" else "$it%") },
                if (p > 0) "Month before" to shortRupees(totals[p - 1]) else null,
            ),
            action = openLabel,
            onAction = { onOpen(p) },
            onClose = { picked = null },
        )
    } else if (onOpen != null && totals.isNotEmpty()) {
        Text(
            "Touch a month for its figures",
            style = MaterialTheme.typography.bodySmall,
            color = muted,
            modifier = Modifier.padding(start = 12.dp, top = 2.dp),
        )
    }
    // The average is named under the chart, so its label never sits on top of a point's value.
    if (averagePaise > 0) {
        Row(Modifier.padding(start = 12.dp, top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.width(18.dp).height(8.dp)) {
                drawLine(
                    muted, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())),
                )
            }
            Text(
                "Monthly average ${shortRupees(averagePaise)}" + (usualSpread(totals, averagePaise)?.let { " · shaded: a usual month" } ?: ""),
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
    }
    }
}

/** A donut of [values] in [colors], with a small gap between slices, and anything in its middle. */
@Composable
fun DonutChart(
    values: List<Long>,
    colors: List<Color>,
    modifier: Modifier = Modifier,
    thickness: Dp = 34.dp,
    description: String = "",
    /** When true, each slice of 6% or more shows its % in white on the ring. */
    percentLabels: Boolean = false,
    /** Called with the slice a tap lands on (#88); that slice is drawn thicker. */
    onSlice: ((Int) -> Unit)? = null,
    selected: Int? = null,
    center: @Composable BoxScope.() -> Unit = {},
) {
    val track = MaterialTheme.colorScheme.outlineVariant
    val intro = rememberIntro(values.size)
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(color = Color.White, fontSize = 12.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
    Box(modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
        val tap = if (onSlice != null) {
            Modifier.pointerInput(values) {
                detectTapGestures { pos ->
                    val total = values.sum().toFloat()
                    if (total <= 0f) return@detectTapGestures
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val dist = Math.hypot((pos.x - cx).toDouble(), (pos.y - cy).toDouble())
                    val outer = size.width / 2.0
                    val inner = outer - thickness.toPx() * 1.6
                    if (dist < inner || dist > outer + 8) return@detectTapGestures
                    // Angle from the top, clockwise, as the slices are drawn.
                    var angle = Math.toDegrees(Math.atan2((pos.y - cy).toDouble(), (pos.x - cx).toDouble())) + 90.0
                    if (angle < 0) angle += 360.0
                    var start = 0.0
                    values.forEachIndexed { i, v ->
                        val sweep = v / total * 360.0
                        if (angle >= start && angle < start + sweep) { onSlice(i); return@detectTapGestures }
                        start += sweep
                    }
                }
            }
        } else Modifier
        Canvas(Modifier.fillMaxWidth().aspectRatio(1f).semantics { contentDescription = description }.then(tap)) {
            val stroke = thickness.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.minDimension - stroke, size.minDimension - stroke)
            val topLeft = Offset((size.width - arcSize.width) / 2, inset)
            val total = values.sum().toFloat()
            if (total <= 0f) {
                drawArc(track, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
                return@Canvas
            }
            val gap = if (values.size > 1) 1.6f else 0f
            var start = -90f
            values.forEachIndexed { i, v ->
                // The ring sweeps round as it draws in (items 15 and 22).
                val sweep = v / total * 360f * intro
                drawArc(
                    colors.getOrElse(i) { track }, start + gap / 2, (sweep - gap).coerceAtLeast(0.5f), false,
                    topLeft, arcSize, style = Stroke(if (i == selected) stroke * 1.25f else stroke),
                )
                val pct = Math.round(v * 100f / total)
                if (percentLabels && pct >= 6 && intro >= 1f) {
                    val mid = Math.toRadians((start + sweep / 2).toDouble())
                    val r = arcSize.width / 2
                    val cx = topLeft.x + r + (r * Math.cos(mid)).toFloat()
                    val cy = topLeft.y + r + (r * Math.sin(mid)).toFloat()
                    val text = measurer.measure("$pct%", labelStyle)
                    drawText(text, topLeft = Offset(cx - text.size.width / 2f, cy - text.size.height / 2f))
                }
                start += sweep
            }
        }
        center()
    }
}

/** One spread of the past months around the average (this month left out); null with under 3 past months. */
private fun usualSpread(totals: List<Long>, averagePaise: Long): Long? {
    val past = totals.dropLast(1).filter { it > 0 }
    if (past.size < 3 || averagePaise <= 0) return null
    val mean = past.average()
    return Math.round(kotlin.math.sqrt(past.sumOf { (it - mean) * (it - mean) } / past.size))
}
