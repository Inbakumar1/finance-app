package com.inbakumar.finance.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inbakumar.finance.core.insights.MeterFigures

/** A circle that fills to [fraction] (more than 1 shows full), with [label] in the middle. */
@Composable
fun ProgressRing(fraction: Float, color: Color, diameter: Dp = 44.dp, label: String? = null, description: String = "") {
    val track = MaterialTheme.colorScheme.outlineVariant
    Box(Modifier.size(diameter), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(diameter).semantics { contentDescription = description }) {
            val stroke = size.width * 0.12f
            val arc = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(stroke / 2, stroke / 2)
            drawArc(track, 0f, 360f, false, topLeft, arc, style = Stroke(stroke))
            val sweep = 360f * fraction.coerceIn(0f, 1f)
            if (sweep > 0f) drawArc(color, -90f, sweep, false, topLeft, arc, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        if (label != null) {
            Text(label, fontSize = (diameter.value * 0.26f).sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/** A thin bar filled to [fraction], for comparing rows at a glance. */
@Composable
fun ShareBar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    val track = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier.fillMaxWidth().height(6.dp)) {
        val r = size.height / 2
        drawRoundRect(track, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r))
        val w = size.width * fraction.coerceIn(0f, 1f)
        if (w > 0f) drawRoundRect(color, size = Size(maxOf(w, size.height), size.height), cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r))
    }
}

/** A rounded tile with an icon in [tint], used at the start of rows. */
@Composable
fun IconTile(icon: ImageVector, tint: Color, size: Dp = 36.dp) {
    Box(
        Modifier.size(size).background(tint.copy(alpha = 0.14f), RoundedCornerShape(size * 0.3f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.56f))
    }
}

/** A small coloured dot with a label and figure, for chart legends. */
@Composable
fun LegendRow(color: Color, label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** An icon for a bill, from its type or name. */
fun billIcon(billType: String, name: String): ImageVector {
    val t = (billType + " " + name).lowercase()
    return when {
        "card" in t -> Icons.Rounded.CreditCard
        "mobile" in t || "postpaid" in t -> Icons.Rounded.PhoneAndroid
        "dth" in t -> Icons.Rounded.Tv
        "fibre" in t || "fiber" in t || "broadband" in t -> Icons.Rounded.Router
        "policy" in t || "insurance" in t -> Icons.Rounded.HealthAndSafety
        "emi" in t || "loan" in t -> Icons.Rounded.AccountBalance
        "own" == billType.lowercase() -> Icons.Rounded.Event
        else -> Icons.Rounded.Payments
    }
}

/** An icon for an account row: cash, a card or a bank account. */
fun accountIcon(bank: String?, last4: String?): ImageVector = when {
    bank.equals("Cash", ignoreCase = true) -> Icons.Rounded.Payments
    bank?.contains("card", ignoreCase = true) == true -> Icons.Rounded.CreditCard
    last4 != null && last4.length == 4 -> Icons.Rounded.CreditCard
    else -> Icons.Rounded.AccountBalance
}

/**
 * The Aagaaru meter: a half circle split between money in (left, teal) and money out (right),
 * with the surplus or deficit in the middle and how much of money in was spent. Each figure is
 * rounded to the rupee once, so the three always add up on screen. Named after Kural 478.
 */
@Composable
fun AagaaruMeter(inPaise: Long, outPaise: Long, modifier: Modifier = Modifier) {
    val m = MeterFigures.of(inPaise, outPaise)
    val inColor = aagaaru.good
    val outColor = aagaaru.outflow
    val track = MaterialTheme.colorScheme.outlineVariant
    val total = (m.inPaise + m.outPaise).coerceAtLeast(1)
    val inShare = m.inPaise.toFloat() / total
    val surplus = m.surplusPaise >= 0
    // The arc fills and the centre figure counts up once (item 15), unless animations are off.
    val intro = rememberIntro(m.inPaise to m.outPaise, durationMillis = 900)
    val shownSurplus = Math.round((if (surplus) m.surplusPaise else -m.surplusPaise) * intro.toDouble() / 100.0) * 100
    // With very large text (A14) the line under the figure moves below the arc, and the two
    // amounts stack, so nothing overlaps or breaks inside a number.
    val bigText = androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.5f
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth(0.82f).aspectRatio(2f), contentAlignment = Alignment.BottomCenter) {
            Canvas(
                Modifier.fillMaxWidth().aspectRatio(2f).semantics {
                    contentDescription = "Money in ${rupeesWhole(m.inPaise)}, money out ${rupeesWhole(m.outPaise)}"
                },
            ) {
                val stroke = size.width * 0.09f
                val d = size.width - stroke
                val topLeft = Offset(stroke / 2, stroke / 2)
                val arc = Size(d, d)
                if (m.inPaise + m.outPaise <= 0) {
                    drawArc(track, 180f, 180f, false, topLeft, arc, style = Stroke(stroke, cap = StrokeCap.Butt))
                    return@Canvas
                }
                val gap = if (m.inPaise > 0 && m.outPaise > 0) 1.5f else 0f
                if (intro < 1f) drawArc(track, 180f, 180f, false, topLeft, arc, style = Stroke(stroke, cap = StrokeCap.Butt))
                val inSweep = 180f * inShare
                if (inSweep > 0f) drawArc(inColor, 180f, ((inSweep - gap / 2) * intro).coerceAtLeast(0.5f), false, topLeft, arc, style = Stroke(stroke))
                if (inSweep < 180f) {
                    drawArc(
                        outColor, 180f + inSweep + gap / 2, ((180f - inSweep - gap / 2) * intro).coerceAtLeast(0.5f), false,
                        topLeft, arc, style = Stroke(stroke),
                    )
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(bottom = 2.dp)) {
                Text(
                    if (surplus) "Surplus" else "Deficit",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (surplus) inColor else outColor,
                )
                Text(
                    rupeesWhole(if (intro >= 1f) (if (surplus) m.surplusPaise else -m.surplusPaise) else shownSurplus),
                    style = MaterialTheme.typography.headlineMedium,
                    color = if (surplus) MaterialTheme.colorScheme.onSurface else outColor,
                )
                if (!bigText) {
                    m.percentSpent?.let { pct ->
                        Text(
                            "Spent $pct% of money in",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (bigText) {
            m.percentSpent?.let { pct ->
                Text("Spent $pct% of money in", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text("Money in", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(rupeesWhole(m.inPaise), style = MaterialTheme.typography.titleMedium, color = inColor)
                Text("Money out", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(rupeesWhole(m.outPaise), style = MaterialTheme.typography.titleMedium, color = outColor)
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Money in", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(rupeesWhole(m.inPaise), style = MaterialTheme.typography.titleMedium, color = inColor)
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text("Money out", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(rupeesWhole(m.outPaise), style = MaterialTheme.typography.titleMedium, color = outColor, textAlign = TextAlign.End)
                }
            }
        }
    }
}

/**
 * Kural 478, which Aagaaru is named from: its number with a book icon, then the two Tamil lines
 * and the English meaning, all left-aligned on the card's margins.
 */
@Composable
fun KuralLine(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, tint = aagaaru.gold, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Kural 478", style = MaterialTheme.typography.labelLarge, color = aagaaru.gold)
        }
        Text(
            "ஆகாறு அளவிட்டி தாயினும் கேடில்லை\nபோகாறு அகலாக் கடை",
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = NotoTamil, fontFeatureSettings = null),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            "Even when little comes in, there is no harm, as long as what goes out is not wider.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
