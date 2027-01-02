package com.inbakumar.finance.app.ui

import java.time.format.TextStyle
import com.inbakumar.finance.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inbakumar.finance.app.budget.BudgetNotifier
import com.inbakumar.finance.app.data.BILL_MANUAL
import com.inbakumar.finance.app.data.BillEntity
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val dueFormat = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
private val BillRed: Color @Composable get() = aagaaru.outflow
private val BillAmber: Color @Composable get() = aagaaru.warn
private const val RECENT_PAID_DAYS = 7L

/** Upcoming bills with a Paid button, Don's own bills, and the switched-off ones. Reminds only; never pays. */
@Composable
fun BillsScreen(
    state: BillsState,
    zone: ZoneId,
    hasTransactions: Boolean,
    onPaid: (Long) -> Unit,
    onUndoPaid: (Long) -> Unit,
    onSave: (id: Long?, name: String, rupees: Long?, dueDay: Int, intervalMonths: Int) -> Unit,
    onStop: (Long) -> Unit,
    onResume: (Long) -> Unit,
    modifier: Modifier = Modifier,
    /** Owed from 1.1: what is in the bank by the latest balance SMS, for dues against savings; null when unknown. */
    savingsPaise: Long? = null,
) {
    val context = LocalContext.current
    var canNotify by remember { mutableStateOf(BudgetNotifier.canNotify(context)) }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { canNotify = it }
    var editing by remember { mutableStateOf<BillEntity?>(null) }
    var adding by remember { mutableStateOf(false) }

    val today = LocalDate.now(zone)
    val nowMillis = System.currentTimeMillis()
    val active = state.bills.filter { it.active }
    val recentlyPaid = active.filter {
        it.lastPaidAtMillis != null && nowMillis - it.lastPaidAtMillis < RECENT_PAID_DAYS * 86_400_000
    }
    val stopped = state.bills.filter { !it.active }

    LazyColumn(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { LargeTitle(stringResource(R.string.nav_bills)) }

        state.message?.let { msg -> item { Hint(msg, BillRed) } }

        // Signature moment: when nothing is left to pay this month, say so.
        val monthEnd = today.withDayOfMonth(today.lengthOfMonth())
        if (active.isNotEmpty() && recentlyPaid.isNotEmpty() && active.none { LocalDate.ofEpochDay(it.nextDueEpochDay) <= monthEnd }) {
            item {
                Text(
                    "All bills paid for ${today.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = aagaaru.good,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 4.dp),
                )
            }
        }

        if (active.isEmpty()) {
            item {
                Group {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("No bills yet", fontWeight = FontWeight.SemiBold)
                        Text(
                            if (hasTransactions) {
                                "Import your backup file again to pick up your card and other bills, or add one yourself."
                            } else {
                                "Add a bill yourself, or import your backup file to find your card and other bills."
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            // P4 (1.1): the next 30 days on one line, red dots for what is due within 3 days.
            val next30 = active.filter { LocalDate.ofEpochDay(it.nextDueEpochDay) <= today.plusDays(30) }
            if (next30.isNotEmpty()) {
                item {
                    Group {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            val sum = next30.sumOf { it.amountPaise ?: 0 }
                            ChartHeadline(
                                "${next30.size} bill" + (if (next30.size > 1) "s" else "") + " in the next 30 days" +
                                    (if (sum > 0) ", about ${rupeesWhole(sum)}" else ""),
                            )
                            TimelineStrip(
                                next30.map {
                                    val d = ChronoUnit.DAYS.between(today, LocalDate.ofEpochDay(it.nextDueEpochDay)).toInt().coerceAtLeast(0)
                                    TimelineMark(d, it.name, urgent = d <= 3)
                                },
                            )
                            // Owed from 1.1: can the money in the bank cover what is due? The tick is the savings.
                            val unpaid = next30.sumOf { ((it.amountPaise ?: 0) - (state.paidSoFar[it.id] ?: 0)).coerceAtLeast(0) }
                            if (savingsPaise != null && savingsPaise > 0 && unpaid > 0) {
                                Text(
                                    if (unpaid <= savingsPaise) "Dues ${rupeesWhole(unpaid)} against ${rupeesWhole(savingsPaise)} in the bank: covered"
                                    else "Dues ${rupeesWhole(unpaid)} are ${rupeesWhole(unpaid - savingsPaise)} more than the ${rupeesWhole(savingsPaise)} in the bank",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (unpaid > savingsPaise) BillRed else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                BulletBar(unpaid, savingsPaise, over = unpaid > savingsPaise, description = "Dues ${rupeesWhole(unpaid)} against savings ${rupeesWhole(savingsPaise)}")
                            }
                        }
                    }
                }
            }
            item { SectionLabel(stringResource(R.string.label_coming_up)) }
            item {
                Group {
                    active.forEachIndexed { i, b ->
                        BillRow(
                            b, today, onClick = { editing = b }, onPaid = { onPaid(b.id) }, paidSoFar = state.paidSoFar[b.id],
                            hike = b.autoKey?.let { state.history[it] }?.let { com.inbakumar.finance.core.bills.BillHistory.hikePercent(it) },
                        )
                        if (i < active.lastIndex) HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.background)
                    }
                }
            }
        }

        if (recentlyPaid.isNotEmpty()) {
            item { SectionLabel(stringResource(R.string.label_marked_paid)) }
            item {
                Group {
                    recentlyPaid.forEachIndexed { i, b ->
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(b.name, maxLines = 1)
                                // P12 (1.1): when it was paid, so a bill the payment SMS closed says so.
                                val paidOn = b.lastPaidAtMillis?.let {
                                    dueFormat.format(java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.of("Asia/Kolkata")).toLocalDate())
                                }
                                Text(
                                    (paidOn?.let { "Paid on $it" } ?: "Paid") +
                                        " · next due ${dueFormat.format(LocalDate.ofEpochDay(b.nextDueEpochDay))}",
                                    color = aagaaru.good,
                                    fontSize = 13.sp,
                                )
                            }
                            TextButton(onClick = { onUndoPaid(b.id) }) { Text(tr("Undo")) }
                        }
                        if (i < recentlyPaid.lastIndex) HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.background)
                    }
                }
            }
        }

        item {
            OutlinedButton(onClick = { adding = true }, modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                Text(tr("Add a bill"))
            }
        }

        if (stopped.isNotEmpty()) {
            item { SectionLabel(stringResource(R.string.label_reminders_off)) }
            item {
                Group {
                    stopped.forEachIndexed { i, b ->
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(b.name, maxLines = 1, modifier = Modifier.weight(1f))
                            TextButton(onClick = { onResume(b.id) }) { Text(tr("Turn on")) }
                        }
                        if (i < stopped.lastIndex) HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.background)
                    }
                }
            }
        }

        if (!canNotify && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            item {
                Group {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Reminders are off", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Allow notifications to hear about bills 3 days before and on the due day.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(onClick = { askNotify.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text(tr("Turn on reminders")) }
                    }
                }
            }
        }

        item {
            Hint(
                "Reminders come 3 days before and on the due day. Bills found in your backup file " +
                    "show the last bill's amount; the next one can differ. This app only reminds: pay in your " +
                    "bank or card app. When your bank's payment SMS arrives, the bill closes by itself; " +
                    "you can still tap Mark paid.",
            )
        }
    }

    if (adding) {
        EditBillDialog(null, onDismiss = { adding = false }, onSave = { n, r, d, m -> adding = false; onSave(null, n, r, d, m) }, onStop = {})
    }
    editing?.let { b ->
        EditBillDialog(
            bill = b,
            history = b.autoKey?.let { state.history[it] }.orEmpty(),
            onDismiss = { editing = null },
            onSave = { n, r, d, m -> editing = null; onSave(b.id, n, r, d, m) },
            onStop = { editing = null; onStop(b.id) },
        )
    }
}

@Composable
private fun BillRow(b: BillEntity, today: LocalDate, onClick: () -> Unit, onPaid: () -> Unit, paidSoFar: Long? = null, hike: Int? = null) {
    val due = LocalDate.ofEpochDay(b.nextDueEpochDay)
    val days = ChronoUnit.DAYS.between(today, due)
    val (whenText, colour) = when {
        days < 0 -> "Overdue since ${dueFormat.format(due)} · did you pay it?" to BillRed
        days == 0L -> "Due today" to BillRed
        days == 1L -> "Due tomorrow" to BillAmber
        days <= 5 -> "Due ${dueFormat.format(due)} · in $days days" to BillAmber
        else -> "Due ${dueFormat.format(due)} · in $days days" to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(billIcon(b.billType, b.name), colour)
        androidx.compose.foundation.layout.Spacer(Modifier.padding(start = 12.dp))
        Column(Modifier.weight(1f)) {
            Text(b.name, maxLines = 1)
            Text(whenText, color = colour, fontSize = 13.sp, maxLines = 1)
            b.amountPaise?.let {
                Text(
                    (if (b.source == BILL_MANUAL) "" else "Last bill ") + rupees(it),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                )
            }
            // #99: a payment smaller than the bill was found; the bill stays open until it is settled.
            paidSoFar?.let {
                Text("Part paid ${rupees(it)}", color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
            }
            // E9 (1.1.1): a bill well above its usual, so a wrong charge or a price rise is seen before paying.
            hike?.let { Text("$it% above your usual bill", color = BillRed, fontSize = 13.sp) }
        }
        val haptic = LocalHapticFeedback.current
        TextButton(onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onPaid() }) { Text(tr("Mark paid")) }
    }
}

@Composable
private fun EditBillDialog(
    bill: BillEntity?,
    /** Owed from 1.1: this bill's last amounts, shown as small bars inside it. */
    history: List<com.inbakumar.finance.core.bills.BillHistory.Point> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (name: String, rupees: Long?, dueDay: Int, intervalMonths: Int) -> Unit,
    onStop: () -> Unit,
) {
    var name by remember { mutableStateOf(bill?.name.orEmpty()) }
    var amount by remember { mutableStateOf(bill?.amountPaise?.let { (it / 100).toString() }.orEmpty()) }
    var day by remember { mutableStateOf(bill?.dueDay?.toString().orEmpty()) }
    var interval by remember { mutableStateOf(bill?.intervalMonths ?: 1) }
    val dueDay = day.toIntOrNull()?.takeIf { it in 1..31 }
    val rupees = amount.toLongOrNull()?.takeIf { it > 0 }
    val canSave = name.isNotBlank() && dueDay != null && (amount.isBlank() || rupees != null)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (bill == null) "Add a bill" else "Edit bill") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it.take(40) }, label = { Text(tr("Name")) }, singleLine = true)
                OutlinedTextField(
                    amount, { v -> amount = v.filter(Char::isDigit).take(9) },
                    label = { Text(tr("Amount in rupees (optional)")) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                OutlinedTextField(
                    day, { v -> day = v.filter(Char::isDigit).take(2) },
                    label = { Text("Due day of the month (1 to 31)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Text("Repeats every", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1 to "Month", 3 to "3 months", 12 to "Year").forEach { (m, label) ->
                        FilterChip(selected = interval == m, onClick = { interval = m }, label = { Text(label) })
                    }
                }
                if (history.size >= 2) {
                    Text("Last ${history.size} bills", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LastBillsBars(history)
                }
                if (bill != null) {
                    TextButton(onClick = onStop) {
                        Text(if (bill.source == BILL_MANUAL) "Delete this bill" else "Stop reminding me", color = BillRed)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, rupees, dueDay!!, interval) }, enabled = canSave) { Text(tr("Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

@Composable
private fun Hint(text: String, colour: Color? = null) {
    Text(
        text,
        color = colour ?: MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 13.sp,
        modifier = Modifier.padding(start = 32.dp, end = 32.dp, bottom = 8.dp),
    )
}

/** Owed from 1.1: a bill's last amounts as bars, newest on the right, each with its month and figure. */
@Composable
private fun LastBillsBars(points: List<com.inbakumar.finance.core.bills.BillHistory.Point>) {
    val max = points.maxOf { it.amountPaise }.coerceAtLeast(1)
    val month = java.time.format.DateTimeFormatter.ofPattern("MMM", java.util.Locale.ENGLISH)
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            contentDescription = points.joinToString { month.format(LocalDate.ofEpochDay(it.dueEpochDay)) + " " + rupeesWhole(it.amountPaise) }
        },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        points.forEachIndexed { i, p ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(rupeesShort(p.amountPaise), fontSize = 10.sp, maxLines = 1)
                androidx.compose.foundation.layout.Box(
                    Modifier.fillMaxWidth().height((8 + 56 * p.amountPaise / max).toInt().dp)
                        .background(if (i == points.lastIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(4.dp)),
                )
                Text(month.format(LocalDate.ofEpochDay(p.dueEpochDay)), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** ₹1.2k, ₹45k or ₹1.1L, short enough for a bar's label. */
private fun rupeesShort(paise: Long): String {
    val r = paise / 100
    return when {
        r >= 100_000 -> "₹" + String.format(java.util.Locale.ENGLISH, "%.1fL", r / 100_000.0).replace(".0L", "L")
        r >= 1_000 -> "₹" + String.format(java.util.Locale.ENGLISH, "%.1fk", r / 1_000.0).replace(".0k", "k")
        else -> "₹$r"
    }
}
