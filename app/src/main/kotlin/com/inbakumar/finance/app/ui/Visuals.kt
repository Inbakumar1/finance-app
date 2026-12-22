package com.inbakumar.finance.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.AccountBalanceWallet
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

/** #108: one steady colour per bank, so each account is known at a glance everywhere. */
private val bankPalette = listOf(
    Color(0xFF1F6F78), Color(0xFFB4532A), Color(0xFF2F6FDB), Color(0xFF7A4FB5),
    Color(0xFF2E7D4F), Color(0xFFC2185B), Color(0xFF8D6E00), Color(0xFF00838F),
)

fun bankColor(bank: String?): Color {
    val key = bank?.trim()?.lowercase()?.ifEmpty { null } ?: return Color(0xFF607D8B)
    if (key == "cash") return Color(0xFF2E7D4F)
    return bankPalette[Math.floorMod(key.hashCode(), bankPalette.size)]
}

/**
 * #108, #114: an account's badge: the bank's colour with its first letter; the shape tells the
 * kind (round for savings, a card shape for credit cards); cash and wallets get their own icon.
 */
@Composable
fun BankBadge(bank: String?, kind: com.inbakumar.finance.core.accounts.AccountKind, size: Dp = 36.dp) {
    val color = bankColor(bank)
    val shape = when (kind) {
        com.inbakumar.finance.core.accounts.AccountKind.SAVINGS, com.inbakumar.finance.core.accounts.AccountKind.CURRENT -> CircleShape
        else -> RoundedCornerShape(size * 0.22f)
    }
    Box(Modifier.size(size).background(color, shape), contentAlignment = Alignment.Center) {
        // Small badges (in a list line) are the account's colour and shape only.
        if (size < 24.dp) return@Box
        when (kind) {
            com.inbakumar.finance.core.accounts.AccountKind.CASH ->
                Icon(Icons.Rounded.Payments, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.56f))
            com.inbakumar.finance.core.accounts.AccountKind.WALLET ->
                Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.56f))
            else -> Text(
                (bank?.trim()?.firstOrNull { it.isLetterOrDigit() } ?: '?').uppercaseChar().toString(),
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleMedium,
            )
        }
        if (kind == com.inbakumar.finance.core.accounts.AccountKind.CARD) {
            Icon(
                Icons.Rounded.CreditCard, contentDescription = null, tint = Color.White,
                modifier = Modifier.align(Alignment.BottomEnd).size(size * 0.36f),
            )
        }
    }
}

/** A kind for an account seen in SMS or picked in Add (#108). */
fun guessKind(bank: String?, last4: String?, cards: Set<String> = emptySet()): com.inbakumar.finance.core.accounts.AccountKind =
    com.inbakumar.finance.core.accounts.MyAccounts.guessKind(
        bank, (last4 != null && last4.takeLast(4) in cards) || bank?.contains("card", ignoreCase = true) == true,
    )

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
 * The Aagaaru meter (#98, 0.10.0): a gauge of how much of this month's money in has been spent.
 * The arc runs from 0% on the left to 150% on the right, with a marked line at 100%, the line
 * Kural 478 says not to cross. Teal up to the line, terracotta past it. The needle sweeps in and
 * settles, the figure counts up, and the 100% line pulses once when spending has passed it. A tap
 * plays it again and opens a strip of money in and out for each week. With animations off it
 * simply shows the result. Each figure is rounded to the rupee once, so the figures add up.
 */
@Composable
fun AagaaruMeter(inPaise: Long, outPaise: Long, modifier: Modifier = Modifier, weeks: List<Pair<Long, Long>> = emptyList()) {
    val m = MeterFigures.of(inPaise, outPaise)
    val inColor = aagaaru.good
    val outColor = aagaaru.outflow
    val track = MaterialTheme.colorScheme.outlineVariant
    val ink = MaterialTheme.colorScheme.onSurface
    val surplus = m.surplusPaise >= 0
    // Share of money in spent; with no money in, a spend fills the gauge.
    val share = when {
        m.inPaise > 0 -> m.outPaise.toFloat() / m.inPaise
        m.outPaise > 0 -> MAX_SHARE
        else -> 0f
    }.coerceIn(0f, MAX_SHARE)
    val reduce = reduceMotion()
    var replay by remember { mutableIntStateOf(0) }
    var showWeeks by remember { mutableStateOf(false) }
    val needle = remember(m.inPaise to m.outPaise, replay) { androidx.compose.animation.core.Animatable(if (reduce) share else 0f) }
    val pulse = remember(m.inPaise to m.outPaise, replay) { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(m.inPaise to m.outPaise, replay, reduce) {
        if (reduce) { needle.snapTo(share); return@LaunchedEffect }
        needle.animateTo(
            share,
            androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = androidx.compose.animation.core.Spring.StiffnessVeryLow),
        )
        if (share >= 1f) {
            pulse.animateTo(1f, androidx.compose.animation.core.tween(260))
            pulse.animateTo(0f, androidx.compose.animation.core.tween(420))
        }
    }
    val shown = needle.value.coerceIn(0f, MAX_SHARE)
    val over = m.inPaise > 0 && m.outPaise > m.inPaise || m.inPaise == 0L && m.outPaise > 0
    val countUp = if (share > 0f) (shown / share).coerceIn(0f, 1f) else 1f
    val shownSurplus = Math.round((if (surplus) m.surplusPaise else -m.surplusPaise) * countUp.toDouble() / 100.0) * 100
    val bigText = androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.5f
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth(0.82f).aspectRatio(2f)
                .clickable(onClickLabel = "Play the meter again and show weeks") {
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                    replay++
                    showWeeks = !showWeeks
                },
            contentAlignment = Alignment.BottomCenter,
        ) {
            Canvas(
                Modifier.fillMaxWidth().aspectRatio(2f).semantics {
                    contentDescription = "Money in ${rupeesWhole(m.inPaise)}, money out ${rupeesWhole(m.outPaise)}" +
                        (m.percentSpent?.let { ", spent $it% of money in" } ?: "")
                },
            ) {
                val stroke = size.width * 0.09f
                val d = size.width - stroke
                val topLeft = Offset(stroke / 2, stroke / 2)
                val arc = Size(d, d)
                val centre = Offset(size.width / 2, stroke / 2 + d / 2)
                val radius = d / 2
                drawArc(track, 180f, 180f, false, topLeft, arc, style = Stroke(stroke, cap = StrokeCap.Butt))
                // #119: the arc runs from nothing spent (left) to all of money in spent (right), like a
                // fuel gauge. Past 100% the whole arc turns red and the needle rests at the end.
                val lineAngle = 180f
                val sweep = 180f * (shown / MAX_SHARE)
                if (sweep > 0f) drawArc(if (over) outColor else inColor, 180f, minOf(sweep, lineAngle), false, topLeft, arc, style = Stroke(stroke))
                // A small mark at half way.
                val h = Math.toRadians(270.0)
                drawLine(
                    ink.copy(alpha = 0.35f),
                    Offset(centre.x + ((radius - stroke * 0.5f) * kotlin.math.cos(h)).toFloat(), centre.y + ((radius - stroke * 0.5f) * kotlin.math.sin(h)).toFloat()),
                    Offset(centre.x + ((radius + stroke * 0.5f) * kotlin.math.cos(h)).toFloat(), centre.y + ((radius + stroke * 0.5f) * kotlin.math.sin(h)).toFloat()),
                    strokeWidth = stroke * 0.08f,
                )
                // The 100% line at the end of the arc; it pulses once when spending passes it.
                val a = Math.toRadians((180f + lineAngle).toDouble())
                val inner = radius - stroke * (0.75f + 0.35f * pulse.value)
                val outer = radius + stroke * (0.75f + 0.35f * pulse.value)
                drawLine(
                    ink,
                    Offset(centre.x + (inner * kotlin.math.cos(a)).toFloat(), centre.y + (inner * kotlin.math.sin(a)).toFloat()),
                    Offset(centre.x + (outer * kotlin.math.cos(a)).toFloat(), centre.y + (outer * kotlin.math.sin(a)).toFloat()),
                    strokeWidth = stroke * (0.16f + 0.12f * pulse.value),
                    cap = StrokeCap.Round,
                )
                // The needle, from the centre to the arc.
                val n = Math.toRadians((180f + 180f * (shown / MAX_SHARE)).toDouble())
                val tip = radius - stroke * 0.9f
                drawLine(
                    if (over) outColor else ink,
                    centre,
                    Offset(centre.x + (tip * kotlin.math.cos(n)).toFloat(), centre.y + (tip * kotlin.math.sin(n)).toFloat()),
                    strokeWidth = stroke * 0.14f,
                    cap = StrokeCap.Round,
                )
                drawCircle(if (over) outColor else ink, radius = stroke * 0.22f, center = centre)
            }
        }
        // #119: the scale's ends and the figures sit under the arc, so the needle never crosses them.
        Row(Modifier.fillMaxWidth(0.82f)) {
            Text("0%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text("50%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text("100%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 4.dp)) {
            Text(
                if (surplus) "Surplus" else "Over by",
                style = MaterialTheme.typography.labelLarge,
                color = if (surplus) inColor else outColor,
            )
            Text(
                rupeesWhole(if (countUp >= 1f) (if (surplus) m.surplusPaise else -m.surplusPaise) else shownSurplus),
                style = MaterialTheme.typography.headlineMedium,
                color = if (surplus) MaterialTheme.colorScheme.onSurface else outColor,
            )
        }
        m.percentSpent?.let { pct ->
            Text(
                "Spent $pct% of money in",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        if (bigText) {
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
        androidx.compose.animation.AnimatedVisibility(visible = showWeeks && weeks.isNotEmpty()) {
            WeekStrip(weeks, inColor, outColor)
        }
    }
}

/** #119: the meter's arc is all of money in; past that the needle rests at the end and turns red. */
private const val MAX_SHARE = 1f

/** Money in and out for each week of the month, side by side (#98). */
@Composable
private fun WeekStrip(weeks: List<Pair<Long, Long>>, inColor: Color, outColor: Color) {
    val top = weeks.maxOf { maxOf(it.first, it.second) }.coerceAtLeast(1)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Each week: money in, money out", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        weeks.forEachIndexed { i, (inP, outP) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Week ${i + 1}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(64.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    ShareBar(inP.toFloat() / top, inColor)
                    ShareBar(outP.toFloat() / top, outColor)
                }
                Text(
                    rupeesWhole(outP),
                    style = MaterialTheme.typography.bodySmall,
                    color = outColor,
                    modifier = Modifier.padding(start = 8.dp).width(72.dp),
                    textAlign = TextAlign.End,
                )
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
