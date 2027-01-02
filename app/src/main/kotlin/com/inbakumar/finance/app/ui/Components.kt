package com.inbakumar.finance.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import com.inbakumar.finance.app.R
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inbakumar.finance.core.model.Money
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun LargeTitle(text: String) {
    Text(
        tr(text),
        style = MaterialTheme.typography.titleLarge,
        // R21 (1.1.1): the title sits close under the top bar, not a big gap below it.
        modifier = Modifier.padding(start = 20.dp, top = 2.dp, bottom = 4.dp),
    )
    if (LocalDecoration.current == DECORATION_SUBTLE) KolamLine(Modifier.padding(start = 20.dp, bottom = 6.dp))
}

/**
 * BR1 (0.17.0): the "Subtle" Tamil decoration, an original kolam line: a row of dots with a looping
 * line woven round them, in the logo's gold, kept faint so it never competes with figures.
 */
@Composable
fun KolamLine(modifier: Modifier = Modifier) {
    val gold = aagaaru.gold.copy(alpha = 0.55f)
    androidx.compose.foundation.Canvas(modifier.size(width = 84.dp, height = 10.dp)) {
        val dots = 6
        val step = size.width / dots
        val mid = size.height / 2
        val r = size.height * 0.11f
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(0f, mid)
            for (i in 0 until dots) {
                val x0 = i * step
                val up = if (i % 2 == 0) -1f else 1f
                cubicTo(x0 + step * 0.25f, mid + up * size.height * 0.5f, x0 + step * 0.75f, mid + up * size.height * 0.5f, x0 + step, mid)
            }
        }
        drawPath(path, gold, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.2.dp.toPx()))
        for (i in 0 until dots) drawCircle(gold, r, androidx.compose.ui.geometry.Offset(i * step + step / 2, mid))
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(
        tr(text).uppercase(),
        style = MaterialTheme.typography.bodySmall,
        letterSpacing = 0.4.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 32.dp, top = 8.dp),
    )
}

/** A white rounded group, like an iOS inset grouped list. */
@Composable
fun Group(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(Space.cardCorner)),
        content = content,
    )
}

@Composable
fun GroupRow(
    title: String,
    value: String,
    subtitle: String? = null,
    divider: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .heightIn(min = Space.minTouch)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 16.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            // X8: two lines before "…", so a long label is read whole on a narrow phone.
            Text(tr(title), maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(
                    tr(subtitle), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                    maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
        }
        Text(value, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 12.dp))
    }
    if (divider) HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

/** The app icon as a rounded tile, for screen headers. */
@Composable
fun BrandTile(size: Dp = 34.dp) {
    Image(painterResource(R.drawable.ic_brand_tile), contentDescription = null, modifier = Modifier.size(size))
}

/**
 * Settings > Hide amounts. A Compose state, so every amount on screen changes as soon as Don
 * flips the switch.
 */
object AmountDisplay {
    var hidden by mutableStateOf(false)
    const val MASK = "₹ ••••"
}

/** R22 (1.1.1): paise only when there are some, the same on every screen: ₹450, but ₹449.50. */
fun rupees(paise: Long): String = if (AmountDisplay.hidden) AmountDisplay.MASK else Money.format(paise).removeSuffix(".00")

/** Whole rupees for headlines: ₹3,200 rather than ₹3,200.00, rounded to the nearest rupee. */
fun rupeesWhole(paise: Long): String =
    if (AmountDisplay.hidden) AmountDisplay.MASK else Money.format(Money.roundToRupee(paise)).removeSuffix(".00")

private val shortDate = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val longDate = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.ENGLISH)

fun shortDate(millis: Long, zone: ZoneId): String = shortDate.format(Instant.ofEpochMilli(millis).atZone(zone))
fun longDate(millis: Long, zone: ZoneId): String = longDate.format(Instant.ofEpochMilli(millis).atZone(zone))

/**
 * P1 (0.19.0): text kept on one line, shrinking in small steps (never below [minSize]) until it fits
 * the width it is given, so a long word such as "Transactions" or a kural line never breaks in two.
 */
@Composable
fun OneLineText(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    modifier: Modifier = Modifier,
    color: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified,
    minSize: androidx.compose.ui.unit.TextUnit = 10.sp,
    textAlign: androidx.compose.ui.text.style.TextAlign? = null,
) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        val maxPx = constraints.maxWidth
        val base = if (style.fontSize.isSp) style.fontSize else 14.sp
        val fitted = androidx.compose.runtime.remember(text, style, maxPx) {
            var size = base
            if (maxPx != androidx.compose.ui.unit.Constraints.Infinity) {
                while (size.value > minSize.value &&
                    measurer.measure(text, style.copy(fontSize = size), maxLines = 1, softWrap = false).size.width > maxPx
                ) {
                    size = (size.value - 0.5f).sp
                }
            }
            size
        }
        Text(
            text, style = style.copy(fontSize = fitted, lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified),
            color = color, maxLines = 1, softWrap = false,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, textAlign = textAlign,
        )
    }
}
