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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.inbakumar.finance.app.data.MonthComparison
import com.inbakumar.finance.app.data.TransactionEntity
import com.inbakumar.finance.core.classify.Regularity
import com.inbakumar.finance.core.classify.RegularitySplit
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import com.inbakumar.finance.core.period.FinMonth
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

// ---- Home: health banner, setup card, Regular/Exceptional split (0.7.0) ----

/** Things that quietly stopped (sheet row 17). Each line opens the screen that fixes it. */
@Composable
fun HealthBanner(issues: List<HealthIssue>, onFix: (String) -> Unit) {
    if (issues.isEmpty()) return
    Group {
        issues.forEachIndexed { i, issue ->
            Row(
                Modifier.fillMaxWidth().clickable { onFix(issue.fixRoute) }.heightIn(min = Space.minTouch).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = aagaaru.warn, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(12.dp))
                Text(issue.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (i < issues.lastIndex) HorizontalDivider(Modifier.padding(start = 50.dp), color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

/** "Finish setting up: 4 of 6 done", until every step is done or Don closes it. */
@Composable
fun SetupCard(done: Int, total: Int, onOpen: () -> Unit) {
    Group {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onOpen).heightIn(min = Space.minTouch).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Finish setting up", style = MaterialTheme.typography.titleSmall)
                Text("$done of $total done", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ProgressBar(done.toFloat() / total.coerceAtLeast(1), MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.width(12.dp))
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Open setup checklist", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ProgressBar(fraction: Float, color: Color) {
    Box(Modifier.fillMaxWidth().height(6.dp).background(MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(3.dp))) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(6.dp).background(color, RoundedCornerShape(3.dp)))
    }
}

/**
 * This month as Regular, Exceptional and Unclassified, one bar split three ways (items 19 and 23).
 * The three parts always add up to the month's spending; the card says so when they don't.
 */
@Composable
fun SplitCard(split: RegularitySplit, onClassify: () -> Unit, refundsPaise: Long = 0) {
    if (split.totalPaise <= 0) return
    val regular = MaterialTheme.colorScheme.primary
    val exceptional = aagaaru.outflow
    val unclassified = MaterialTheme.colorScheme.outlineVariant
    Group {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Regular and exceptional", style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth().height(12.dp)) {
                val total = split.totalPaise.toFloat()
                listOf(split.regularPaise to regular, split.exceptionalPaise to exceptional, split.unclassifiedPaise to unclassified)
                    .filter { it.first > 0 }
                    .forEach { (v, c) -> Box(Modifier.weight(v / total).height(12.dp).background(c, RoundedCornerShape(3.dp))) }
            }
            SplitLine("Regular", split.regularPaise, regular)
            SplitLine("Exceptional", split.exceptionalPaise, exceptional)
            SplitLine("Unclassified", split.unclassifiedPaise, unclassified)
            if (refundsPaise > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row {
                    Text("Refunds this month", modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("−" + rupeesWhole(refundsPaise), color = aagaaru.good)
                }
                Row {
                    Text("Spent after refunds", modifier = Modifier.weight(1f))
                    Text(rupeesWhole((split.totalPaise - refundsPaise).coerceAtLeast(0)), style = MaterialTheme.typography.titleSmall)
                }
            }
            if (!split.check) {
                Text(
                    "These don't add up to this month's ${rupeesWhole(split.totalPaise)}. Please send a screenshot.",
                    style = MaterialTheme.typography.bodySmall, color = aagaaru.outflow,
                )
            }
            if (split.unclassifiedCount > 0) {
                Text(
                    "${split.unclassifiedCount} spends are unclassified. Set a class for a category in Categories, or open a spend.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.heightIn(min = Space.minTouch).clickable(onClick = onClassify),
                )
            }
        }
    }
}

@Composable
private fun SplitLine(label: String, paise: Long, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(color, RoundedCornerShape(5.dp)))
        Spacer(Modifier.width(8.dp))
        Text(label, modifier = Modifier.weight(1f))
        Text(rupeesWhole(paise), style = MaterialTheme.typography.titleSmall)
    }
}

/**
 * A small tag on a spend row: "Regular", "Exceptional", or "Review" for a spend not sorted yet (#32),
 * so the unsorted ones stand out. Rows that aren't spends pass null and show nothing.
 */
@Composable
fun RegularityTag(r: Regularity?) {
    if (r == null) return
    val color = when (r) {
        Regularity.REGULAR -> MaterialTheme.colorScheme.primary
        Regularity.EXCEPTIONAL -> aagaaru.outflow
        Regularity.UNCLASSIFIED -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(
        if (r == Regularity.UNCLASSIFIED) "Review" else r.label,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = Modifier.background(color.copy(alpha = 0.12f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

/** In the transaction sheet: Regular or Exceptional for this spend, or for every spend at the shop. */
@Composable
fun RegularityPicker(
    current: Regularity?,
    hasShop: Boolean,
    onPick: (Regularity?, Boolean) -> Unit,
    /** T3 (1.1.1): Don's own choice for this one spend, the category's name and its class. */
    own: Regularity? = null,
    category: String? = null,
    categoryClass: Regularity? = null,
    onCategoryClass: ((Regularity?) -> Unit)? = null,
) {
    var wholeShop by remember { mutableStateOf(false) }
    Text("Regular or exceptional", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
    // T3 (1.1.1): the class comes from the category by default; this spend only overrides it.
    if (category != null && onCategoryClass != null) {
        if (categoryClass != null && categoryClass != Regularity.UNCLASSIFIED) {
            Text(
                "${categoryClass.label}, from $category" + if (own != null && own != Regularity.UNCLASSIFIED && own != categoryClass) ". This spend: ${own.label}" else "",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val other = if (categoryClass == Regularity.REGULAR) Regularity.EXCEPTIONAL else Regularity.REGULAR
            val thisTime = own == other
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.heightIn(min = Space.minTouch).clickable { onPick(if (thisTime) null else other, false) },
            ) {
                Switch(checked = thisTime, onCheckedChange = { on -> onPick(if (on) other else null, false) })
                Spacer(Modifier.width(8.dp))
                Text("${other.label} this time", style = MaterialTheme.typography.bodyMedium)
            }
            return
        }
        Text("$category has no class yet. Set it once for all its spends:", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onCategoryClass(Regularity.REGULAR) }) { Text(tr("Regular")) }
            OutlinedButton(onClick = { onCategoryClass(Regularity.EXCEPTIONAL) }) { Text(tr("Exceptional")) }
        }
        Text("Or just this spend:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = current == Regularity.REGULAR, onClick = { onPick(Regularity.REGULAR, wholeShop) }, label = { Text(tr("Regular")) })
        FilterChip(selected = current == Regularity.EXCEPTIONAL, onClick = { onPick(Regularity.EXCEPTIONAL, wholeShop) }, label = { Text(tr("Exceptional")) })
        if (current != null && current != Regularity.UNCLASSIFIED) TextButton(onClick = { onPick(null, false) }) { Text(tr("Clear")) }
    }
    if (hasShop) {
        // 1.1 (P10): turning this on after a pick applies that pick to every spend at the shop.
        val toggle = { on: Boolean ->
            wholeShop = on
            if (on && (current == Regularity.REGULAR || current == Regularity.EXCEPTIONAL)) onPick(current, true)
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = Space.minTouch).clickable { toggle(!wholeShop) }) {
            Switch(checked = wholeShop, onCheckedChange = { toggle(it) })
            Spacer(Modifier.width(8.dp))
            Text("For every spend at this shop", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

// ---- Setup checklist (sheet rows 16, 18 and 19) ----

/** One step of the setup checklist: whether it's done and the button that does it. */
data class SetupStep(
    val title: String,
    val detail: String,
    val done: Boolean,
    val action: String,
    /** S3 (1.1.1): an optional step doesn't count toward "x of y done" and never keeps the Home card up. */
    val optional: Boolean = false,
    /** S2 (1.1.1): a second answer, for a step that is a question. */
    val second: Pair<String, () -> Unit>? = null,
    val onAction: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen(
    steps: List<SetupStep>,
    smsCanRead: Boolean,
    smsReading: Boolean,
    onStartFromSms: (LocalDate) -> Unit,
    onVivoAutostart: (() -> Unit)?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    brandGuide: com.inbakumar.finance.core.device.BrandGuide.Guide? = null,
) {
    var picking by remember { mutableStateOf(false) }
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).verticalScroll(rememberScrollState()).testTag("setup")) {
        LargeTitle(stringResource(R.string.nav_setup))
        Text(
            "${steps.count { it.done && !it.optional }} of ${steps.count { !it.optional }} done. Each step keeps Aagaaru working without you opening it.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        Spacer(Modifier.height(8.dp))
        Group {
            steps.forEachIndexed { i, s ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (s.done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = if (s.done) "Done" else "Not done",
                        tint = if (s.done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.title + if (s.optional) " (optional)" else "", style = MaterialTheme.typography.titleSmall)
                        Text(s.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (!s.done) Column(horizontalAlignment = Alignment.End) {
                        TextButton(onClick = s.onAction) { Text(s.action) }
                        s.second?.let { (label, act) -> TextButton(onClick = act) { Text(label) } }
                    }
                }
                if (i < steps.lastIndex) HorizontalDivider(Modifier.padding(start = 52.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
        val guide = brandGuide
        if (guide != null) {
            SectionLabel(guide.brand + " phones")
            Group {
                Column(Modifier.padding(16.dp).testTag("brand-guide"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "This phone stops apps in the background on its own. So new bank SMS are read and the daily file " +
                            "is written even when Aagaaru is closed:",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    guide.steps.forEachIndexed { i, step ->
                        Row {
                            Text("${i + 1}.  ", color = MaterialTheme.colorScheme.primary)
                            Text(step, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (onVivoAutostart != null) {
                        OutlinedButton(onClick = onVivoAutostart) {
                            Text(if (guide.hasAutostartPage) "Open auto-start settings" else "Open app settings")
                        }
                    }
                }
            }
        }
        SectionLabel(stringResource(R.string.label_start_no_backup))
        Group {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Fill Aagaaru from your bank SMS alone: pick the day to start from, and every bank SMS since then is read on this phone. " +
                        "Spends already here are not added twice.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(onClick = { picking = true }, enabled = smsCanRead && !smsReading) {
                    Text(if (smsReading) "Reading…" else "Start from bank SMS")
                }
                if (!smsCanRead) Text("Allow SMS reading first (step above).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        TextButton(onClick = onClose, modifier = Modifier.padding(16.dp)) { Text("Hide the setup card on Home") }
        Spacer(Modifier.height(24.dp))
    }
    if (picking) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = LocalDate.now().minusMonths(3).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onStartFromSms(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    picking = false
                }) { Text("Read from this day") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text(tr("Cancel")) } },
        ) { DatePicker(state) }
    }
}

// ---- app comparison (item 26) ----

@Composable
fun CompareScreen(
    state: ComparisonState,
    zone: ZoneId,
    onMonth: (java.time.YearMonth) -> Unit,
    onOpen: (TransactionEntity) -> Unit,
    modifier: Modifier = Modifier,
    onPickFile: () -> Unit = {},
    onBackToImport: () -> Unit = {},
) {
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).verticalScroll(rememberScrollState()).testTag("compare")) {
        LargeTitle(stringResource(R.string.nav_compare))
        // F25: a compare-only check reads the other app's file and changes nothing in Aagaaru.
        Group {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (state.fromFile) "Compared with the file you picked. Nothing was imported or changed."
                    else "Pick the other app's backup file to compare it with what Aagaaru read on its own. Nothing is imported or changed.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onPickFile) { Text(if (state.fromFile) "Pick another file" else "Compare with a file") }
                    if (state.fromFile) TextButton(onClick = onBackToImport) { Text(tr("Back")) }
                }
            }
        }
        when {
            state.loading -> Note("Comparing…")
            state.error != null -> Note(state.error)
            !state.fromFile && !state.hasOtherApp -> Note("No backup file has been imported, so there is nothing else to compare here.")
            else -> {
                Text(
                    if (state.fromFile) "Each month's spending as Aagaaru read it and as the file holds it. Tap a month to see entries only one side has."
                    else "Each month's spending in Aagaaru and in your latest backup file. Tap a month to see what makes the difference.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                Spacer(Modifier.height(8.dp))
                val max = state.months.maxOfOrNull { maxOf(it.aagaaruPaise, it.otherAppPaise) }?.coerceAtLeast(1) ?: 1
                Group {
                    state.months.forEachIndexed { i, m ->
                        CompareRow(m, max, selected = m.month == state.selected, onClick = { onMonth(m.month) })
                        if (i < state.months.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
                state.months.firstOrNull { it.month == state.selected }?.let { m ->
                    if (state.fromFile) FileCompareDetail(m, zone, onOpen) else CompareDetail(m, zone, onOpen)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Note(text: String) {
    Group { GroupRow(text, "", divider = false) }
}

@Composable
private fun CompareRow(m: MonthComparison, max: Long, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.06f) else Color.Transparent)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row {
            Text(monthTitle(m.month), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            val d = m.differencePaise
            Text(
                if (d == 0L) "Same" else (if (d > 0) "+" else "−") + rupeesWhole(kotlin.math.abs(d)),
                color = if (d == 0L) MaterialTheme.colorScheme.onSurfaceVariant else aagaaru.warn,
                style = MaterialTheme.typography.labelLarge,
            )
        }
        BarLine("Aagaaru", m.aagaaruPaise, max, MaterialTheme.colorScheme.primary)
        BarLine("Other app", m.otherAppPaise, max, aagaaru.gold)
    }
}

@Composable
private fun BarLine(label: String, paise: Long, max: Long, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(64.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(Modifier.weight(1f).height(8.dp)) {
            Box(Modifier.fillMaxWidth((paise.toFloat() / max).coerceIn(0f, 1f)).height(8.dp).background(color, RoundedCornerShape(4.dp)))
        }
        Text(rupeesWhole(paise), style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(88.dp).padding(start = 8.dp))
    }
}

/** F25: entries only one side holds, after pairing equal amounts at close times. */
@Composable
private fun FileCompareDetail(m: MonthComparison, zone: ZoneId, onOpen: (TransactionEntity) -> Unit) {
    SectionLabel(monthTitle(m.month) + ": what only one side has")
    Group {
        GroupRow("Found in both", m.paired.toString())
        GroupRow("Only in Aagaaru", m.onlyInAagaaru.size.toString() + " · " + rupeesWhole(m.onlyInAagaaru.sumOf { it.amountPaise }))
        GroupRow("Only in the other app", m.onlyInOther.size.toString() + " · " + rupeesWhole(m.onlyInOther.sumOf { it.amountPaise }), divider = false)
    }
    val mine = m.onlyInAagaaru.sortedByDescending { it.amountPaise }.take(30)
    if (mine.isNotEmpty()) {
        SectionLabel("Only in Aagaaru")
        Group { mine.forEachIndexed { i, t -> TransactionRow(t, zone, divider = i < mine.lastIndex, onClick = { onOpen(t) }) } }
    }
    val other = m.onlyInOther.sortedByDescending { it.amountPaise }.take(30)
    if (other.isNotEmpty()) {
        SectionLabel("Only in the other app")
        // These live only in the file, so there is nothing in Aagaaru to open.
        Group { other.forEachIndexed { i, t -> TransactionRow(t, zone, divider = i < other.lastIndex, onClick = {}) } }
    }
}

@Composable
private fun CompareDetail(m: MonthComparison, zone: ZoneId, onOpen: (TransactionEntity) -> Unit) {
    SectionLabel(monthTitle(m.month) + ": what makes the difference")
    val unexplained = m.differencePaise - m.explainedPaise
    Group {
        GroupRow("Only in Aagaaru (bank SMS, added by you)", "+" + rupeesWhole(m.onlyInAagaaru.sumOf { it.amountPaise }))
        GroupRow("Marked as duplicates in Aagaaru", "−" + rupeesWhole(m.markedSame.sumOf { it.amountPaise }))
        GroupRow("In categories you don't count", "−" + rupeesWhole(m.notCounted.sumOf { it.amountPaise }))
        GroupRow(
            "Your edits to amounts or types",
            (if (unexplained >= 0) "+" else "−") + rupeesWhole(kotlin.math.abs(unexplained)),
            divider = false,
        )
    }
    val entries = (m.onlyInAagaaru + m.markedSame + m.notCounted).sortedByDescending { it.amountPaise }.take(30)
    if (entries.isNotEmpty()) {
        SectionLabel(stringResource(R.string.label_entries_biggest))
        Group {
            entries.forEachIndexed { i, t -> TransactionRow(t, zone, divider = i < entries.lastIndex, onClick = { onOpen(t) }) }
        }
    }
}

// ---- More tab and Plan tab (sheet row 26) ----

/** One line on the More tab. */
data class MoreItem(val label: String, val detail: String?, val icon: androidx.compose.ui.graphics.vector.ImageVector, val badge: Int, val onClick: () -> Unit)

@Composable
fun MoreScreen(items: List<MoreItem>, modifier: Modifier = Modifier, title: String = stringResource(R.string.title_more), tag: String = "more") {
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).verticalScroll(rememberScrollState()).testTag(tag)) {
        LargeTitle(title)
        Group {
            items.forEachIndexed { i, item ->
                Row(
                    Modifier.fillMaxWidth().clickable(onClick = item.onClick).heightIn(min = Space.minTouch).padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(item.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.label)
                        item.detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    if (item.badge > 0) Text(item.badge.toString(), color = aagaaru.outflow, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 6.dp))
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (i < items.lastIndex) HorizontalDivider(Modifier.padding(start = 54.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** The Plan tab: budgets and bills on one tab, switched at the top. */
@Composable
fun PlanSwitch(showBills: Boolean, onBills: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = !showBills, onClick = { onBills(false) }, label = { Text(tr("Budgets")) })
        FilterChip(selected = showBills, onClick = { onBills(true) }, label = { Text(tr("Bills")) })
    }
}

// ---- Search filters (sheet row 25) ----

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchFiltersSheet(
    current: SearchFilters,
    cards: List<String>,
    categories: List<String>,
    onApply: (SearchFilters) -> Unit,
    onDismiss: () -> Unit,
    thisMonth: YearMonth = YearMonth.now(),
    monthStartDay: Int = 1,
) {
    var f by remember { mutableStateOf(current) }
    var pickFrom by remember { mutableStateOf(false) }
    var pickTo by remember { mutableStateOf(false) }
    var cardOpen by remember { mutableStateOf(false) }
    var categoryOpen by remember { mutableStateOf(false) }
    var minText by remember { mutableStateOf(current.minRupees?.toString().orEmpty()) }
    var maxText by remember { mutableStateOf(current.maxRupees?.toString().orEmpty()) }
    val fmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Filter all transactions", style = MaterialTheme.typography.titleMedium)
            Text("Searches your whole history, not just one month.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            // A month by name fills both dates (#81); tap it again to clear them.
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (0L until MONTH_CHIPS).forEach { back ->
                    val ym = thisMonth.minusMonths(back)
                    val from = FinMonth.start(ym, monthStartDay)
                    val to = FinMonth.endExclusive(ym, monthStartDay).minusDays(1)
                    val picked = f.from == from && f.to == to
                    FilterChip(
                        selected = picked,
                        onClick = { f = if (picked) f.copy(from = null, to = null) else f.copy(from = from, to = to) },
                        label = { Text(monthChipLabel(ym, thisMonth)) },
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pickFrom = true }, modifier = Modifier.weight(1f)) { Text(f.from?.format(fmt) ?: "From date") }
                OutlinedButton(onClick = { pickTo = true }, modifier = Modifier.weight(1f)) { Text(f.to?.format(fmt) ?: "To date") }
            }
            Box {
                OutlinedButton(onClick = { cardOpen = true }, modifier = Modifier.fillMaxWidth()) { Text(f.last4?.let { "Card or account ••$it" } ?: "Any card or account") }
                DropdownMenu(expanded = cardOpen, onDismissRequest = { cardOpen = false }) {
                    DropdownMenuItem(text = { Text(tr("Any card or account")) }, onClick = { f = f.copy(last4 = null); cardOpen = false })
                    cards.forEach { c -> DropdownMenuItem(text = { Text("••$c") }, onClick = { f = f.copy(last4 = c); cardOpen = false }) }
                }
            }
            Box {
                OutlinedButton(onClick = { categoryOpen = true }, modifier = Modifier.fillMaxWidth()) { Text(f.category ?: "Any category") }
                DropdownMenu(expanded = categoryOpen, onDismissRequest = { categoryOpen = false }) {
                    DropdownMenuItem(text = { Text(tr("Any category")) }, onClick = { f = f.copy(category = null); categoryOpen = false })
                    categories.forEach { c -> DropdownMenuItem(text = { Text(c) }, onClick = { f = f.copy(category = c); categoryOpen = false }) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = minText, onValueChange = { minText = it.filter(Char::isDigit).take(9) }, label = { Text("Min ₹") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = maxText, onValueChange = { maxText = it.filter(Char::isDigit).take(9) }, label = { Text("Max ₹") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onApply(SearchFilters()) }) { Text(tr("Clear all")) }
                Spacer(Modifier.weight(1f))
                Button(onClick = { onApply(f.copy(minRupees = minText.toLongOrNull(), maxRupees = maxText.toLongOrNull())) }) { Text(tr("Show results")) }
            }
        }
    }
    if (pickFrom || pickTo) {
        val initial = (if (pickFrom) f.from else f.to)?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
        val state = rememberDatePickerState(initialSelectedDateMillis = initial)
        DatePickerDialog(
            onDismissRequest = { pickFrom = false; pickTo = false },
            confirmButton = {
                TextButton(onClick = {
                    val d = state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    f = if (pickFrom) f.copy(from = d) else f.copy(to = d)
                    pickFrom = false; pickTo = false
                }) { Text(tr("OK")) }
            },
            dismissButton = { TextButton(onClick = { pickFrom = false; pickTo = false }) { Text(tr("Cancel")) } },
        ) { DatePicker(state) }
    }
}
