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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
) {
    val measurer = rememberTextMeasurer()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val grid = MaterialTheme.colorScheme.outlineVariant
    val valueStyle = TextStyle(fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface, fontFeatureSettings = "tnum")
    val labelStyle = TextStyle(fontSize = 11.sp, color = muted)
    val description = labels.zip(totals).joinToString(", ") { (l, v) -> "$l ${shortRupees(v)}" } +
        if (averagePaise > 0) ", average ${shortRupees(averagePaise)}" else ""
    Column(modifier.fillMaxWidth()) {
    Canvas(Modifier.fillMaxWidth().height(height).semantics { contentDescription = description }) {
        if (totals.isEmpty()) return@Canvas
        val top = 22.dp.toPx()
        val bottom = size.height - 20.dp.toPx()
        val left = 12.dp.toPx()
        val right = size.width - 12.dp.toPx()
        val max = maxOf(totals.max(), averagePaise, 1L).toFloat()
        val step = if (totals.size > 1) (right - left) / (totals.size - 1) else 0f
        fun x(i: Int) = if (totals.size > 1) left + i * step else (left + right) / 2
        fun y(v: Long) = bottom - (v / max) * (bottom - top)

        drawLine(grid, Offset(left, bottom), Offset(right, bottom), strokeWidth = 1.dp.toPx())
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
            drawCircle(color, radius = (if (last) 5 else 3).dp.toPx(), center = Offset(x(i), y(v)))
            val text = measurer.measure(shortRupees(v), valueStyle)
            val tx = (x(i) - text.size.width / 2).coerceIn(0f, size.width - text.size.width)
            drawText(text, topLeft = Offset(tx, y(v) - text.size.height - 4.dp.toPx()))
            val label = measurer.measure(labels.getOrElse(i) { "" }, labelStyle)
            val lx = (x(i) - label.size.width / 2).coerceIn(0f, size.width - label.size.width)
            drawText(label, topLeft = Offset(lx, bottom + 4.dp.toPx()))
        }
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
                "Monthly average ${shortRupees(averagePaise)}",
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
    center: @Composable BoxScope.() -> Unit = {},
) {
    val track = MaterialTheme.colorScheme.outlineVariant
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(color = Color.White, fontSize = 12.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
    Box(modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(1f).semantics { contentDescription = description }) {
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
                val sweep = v / total * 360f
                drawArc(
                    colors.getOrElse(i) { track }, start + gap / 2, (sweep - gap).coerceAtLeast(0.5f), false,
                    topLeft, arcSize, style = Stroke(stroke),
                )
                val pct = Math.round(v * 100f / total)
                if (percentLabels && pct >= 6) {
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
