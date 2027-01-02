@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.inbakumar.finance.app.ui

import androidx.compose.runtime.LaunchedEffect
import com.inbakumar.finance.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.ZoneId

@Composable
fun ImportScreen(
    importUi: ImportUi,
    existingTransactions: Int,
    zone: ZoneId,
    /** Opens the system file picker. It is owned by the activity so the result survives the lock screen. */
    onChoose: () -> Unit,
    modifier: Modifier = Modifier,
    statement: FinanceViewModel.StatementImport? = null,
    onPickStatement: () -> Unit = {},
    onMapping: (com.inbakumar.finance.core.importer.StatementCsv.Mapping) -> Unit = {},
    onImportStatement: () -> Unit = {},
    onCancelStatement: () -> Unit = {},
    /** 1.3.0 (I3) */
    onPickScreenshots: () -> Unit = {},
    lastImport: com.inbakumar.finance.app.data.FinanceRepository.ImportBatch? = null,
    onUndoImport: (String) -> Unit = {},
    onAddAnyway: (String, Int) -> Unit = { _, _ -> },
    screenshots: FinanceViewModel.ScreenshotCheck? = null,
    onTickScreenshot: (Int, Boolean) -> Unit = { _, _ -> },
    onAddScreenshots: () -> Unit = {},
    onCancelScreenshots: () -> Unit = {},
    /** 1.4.0 (C2 to C5) */
    cardPassword: FinanceViewModel.CardPasswordAsk? = null,
    onCardPassword: (String) -> Unit = {},
    onCancelCardPassword: () -> Unit = {},
    lastCardStatement: com.inbakumar.finance.app.data.FinanceRepository.SavedCardStatement? = null,
    statementsWaiting: Int = 0,
    onTypeWaitingPassword: () -> Unit = {},
) {
    var confirmReplace by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    val pick = onChoose

    LazyColumn(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("import-screen"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { LargeTitle(stringResource(R.string.nav_import)) }
        item {
            Group {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("backup file", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Pick the backup file you exported from your other money app. It is read on this phone and saved in an " +
                            "encrypted database. Long card and account numbers are cut to their last 4 digits. " +
                            "Nothing is sent anywhere.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = { if (existingTransactions > 0) confirmReplace = true else pick() },
                        enabled = importUi != ImportUi.Running,
                    ) { Text(tr("Choose backup file")) }
                }
            }
        }


        when (importUi) {
            ImportUi.Idle -> Unit
            ImportUi.Running -> item {
                Group {
                    Row(
                        Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("Reading and encrypting your backup…")
                    }
                }
            }
            is ImportUi.Failed -> item {
                Group {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Import stopped", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error)
                        Text(importUi.message)
                        Text("Nothing was changed.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        importUi.details?.let { details ->
                            TextButton(onClick = { clipboard.setText(AnnotatedString(details)); copied = true }) {
                                Text(if (copied) "Copied" else "Copy details")
                            }
                        }
                    }
                }
            }
            is ImportUi.Done -> {
                val s = importUi.summary
                item { ImportedReveal(s.transactions) }
                item { SectionLabel("Imported ${longDate(s.importedAtMillis, zone)}") }
                item {
                    Group {
                        GroupRow("Transactions", "%,d".format(s.transactions))
                        GroupRow("Category rules", "%,d".format(s.categoryRules))
                        GroupRow("Budget history rows", "%,d".format(s.billReminders))
                        GroupRow("Categories", "%,d".format(s.categories))
                        GroupRow("Possible duplicates to review", "%,d".format(s.duplicatePairs))
                        GroupRow("Rows skipped", "%,d".format(s.skipped), divider = false)
                    }
                }
            }
        }
        // 1.3.0 (I1, I3): payments an SMS or email missed. After the backup results, so a finished backup
        // import shows its figures first.
        item {
            Group {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(tr("Spends from a statement or screenshot"), fontWeight = FontWeight.SemiBold)
                    Text(
                        "For payments no SMS or email told Aagaaru about. A UPI app's statement (Excel or CSV) or a credit card " +
                            "statement (PDF) is read on its own; " +
                            "screenshots are read on this phone and shown to you before anything is added. Payments already here " +
                            "are left out, and ones that may be repeats wait on Review.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Button(onClick = onPickStatement, enabled = statement?.working != true) { Text(tr("Choose statement")) }
                        androidx.compose.material3.OutlinedButton(onClick = onPickScreenshots, enabled = screenshots?.working != true) { Text(tr("Choose screenshots")) }
                    }
                    Text(
                        "No work way: put the statement in your Aagaaru Drive folder, and it is read the next time Aagaaru reads that folder.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (statement != null) item { StatementMapper(statement, onMapping, onImportStatement, onCancelStatement) }
        if (screenshots?.working == true && screenshots.results.isEmpty()) item {
            Group { GroupRow("Reading ${screenshots.pictures} screenshots on this phone…", "", divider = false) }
        }
        if (statementsWaiting > 0) item {
            Group {
                GroupRow(
                    "$statementsWaiting card statement${if (statementsWaiting == 1) "" else "s"} in your Drive folder need a password",
                    "", subtitle = "Type it once; Aagaaru keeps it locked on this phone only", divider = false, onClick = onTypeWaitingPassword,
                )
            }
        }
        lastImport?.let { b -> item { ImportResultCard(b, onUndoImport, onAddAnyway) } }
        lastCardStatement?.takeIf { it.batchId == lastImport?.id }?.let { cs -> item { CardStatementCard(cs) } }
    }

    cardPassword?.let { ask -> CardPasswordDialog(ask, onCardPassword, onCancelCardPassword) }

    screenshots?.takeIf { !it.working || it.results.isNotEmpty() }?.let { s ->
        ScreenshotCheckDialog(s, onTickScreenshot, onAddScreenshots, onCancelScreenshots)
    }

    if (confirmReplace) {
        AlertDialog(
            onDismissRequest = { confirmReplace = false },
            title = { Text("Replace your imported data?") },
            text = {
                Text(
                    "This replaces the ${"%,d".format(existingTransactions)} transactions from your last backup " +
                        "import with the new file. Your duplicate calls, budgets and bills are kept.",
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmReplace = false; pick() }) { Text(tr("Replace")) }
            },
            dismissButton = { TextButton(onClick = { confirmReplace = false }) { Text(tr("Cancel")) } },
        )
    }
}

/**
 * Signature moment: the count of spends rises once to the total, then the line that matters:
 * all of it is now encrypted on this phone. Follows the phone's animation setting.
 */
@Composable
private fun ImportedReveal(transactions: Int) {
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { started = true }
    val shown by animateIntAsState(if (started) transactions else 0, tween(durationMillis = 900), label = "count")
    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("%,d spends".format(shown), style = MaterialTheme.typography.headlineMedium, color = aagaaru.good)
        Text("Encrypted on this phone. Nothing was sent anywhere.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Column mapping for a CSV export (A16): each field picks a column, with a preview of what it reads. */
@Composable
private fun StatementMapper(
    s: FinanceViewModel.StatementImport,
    onMapping: (com.inbakumar.finance.core.importer.StatementCsv.Mapping) -> Unit,
    onImport: () -> Unit,
    onCancel: () -> Unit,
) {
    val m = s.mapping
    val header = s.table.header
    val (rows, skipped) = remember(s.table, m) { com.inbakumar.finance.core.importer.StatementCsv.read(s.table, m) }
    Group {
        Column(Modifier.padding(16.dp).testTag("csv-mapping"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Check the columns", fontWeight = FontWeight.SemiBold)
            ColumnPick("Date", header, m.date) { onMapping(m.copy(date = it ?: 0)) }
            ColumnPick("Description", header, m.description) { onMapping(m.copy(description = it)) }
            ColumnPick("Amount (one column)", header, m.amount) { onMapping(m.copy(amount = it, debit = if (it != null) null else m.debit, credit = if (it != null) null else m.credit)) }
            if (m.amount == null) {
                ColumnPick("Money out (debit)", header, m.debit) { onMapping(m.copy(debit = it)) }
                ColumnPick("Money in (credit)", header, m.credit) { onMapping(m.copy(credit = it)) }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Switch(checked = m.spendsNegative, onCheckedChange = { onMapping(m.copy(spendsNegative = it)) })
                    Text("  Spends are negative numbers")
                }
            }
            Text(
                "${"%,d".format(rows.size)} entries found" + if (skipped > 0) ", ${"%,d".format(skipped)} rows without a date or amount" else "",
                style = MaterialTheme.typography.bodySmall,
            )
            rows.take(3).forEach { r ->
                Text(
                    "${r.date}  ${if (r.moneyIn) "+" else "−"}${rupees(r.amountPaise)}  ${r.description}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            s.result?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onImport, enabled = m.usable && rows.isNotEmpty() && !s.working) {
                    Text(if (s.working) "Adding…" else "Add ${"%,d".format(rows.size)} entries")
                }
                TextButton(onClick = onCancel, enabled = !s.working) { Text(tr("Cancel")) }
            }
        }
    }
}

@Composable
private fun ColumnPick(label: String, header: List<String>, picked: Int?, onPick: (Int?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Box {
            TextButton(onClick = { open = true }) { Text(picked?.let { i -> header.getOrNull(i)?.ifBlank { "Column ${i + 1}" } } ?: "None") }
            androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                androidx.compose.material3.DropdownMenuItem(text = { Text(tr("None")) }, onClick = { onPick(null); open = false })
                header.forEachIndexed { i, h ->
                    androidx.compose.material3.DropdownMenuItem(text = { Text(h.ifBlank { "Column ${i + 1}" }) }, onClick = { onPick(i); open = false })
                }
            }
        }
    }
}

private val rowDay = java.time.format.DateTimeFormatter.ofPattern("d MMM", java.util.Locale.ENGLISH)
private val rowTime = java.time.format.DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.ENGLISH)

/** 1.3.0 (I4): what an import did, with one Undo and Add anyway for each row left out as a repeat. */
@Composable
private fun ImportResultCard(
    b: com.inbakumar.finance.app.data.FinanceRepository.ImportBatch,
    onUndo: (String) -> Unit,
    onAddAnyway: (String, Int) -> Unit,
) {
    var showSkipped by remember(b.id) { mutableStateOf(false) }
    SectionLabel(
        when (b.source) {
            com.inbakumar.finance.app.data.ORIGIN_SCREENSHOT -> "From your screenshots"
            com.inbakumar.finance.app.data.ORIGIN_CARD_STATEMENT -> "From your card statement"
            else -> "From your statement"
        },
    )
    Group {
        if (b.undone) { GroupRow("You undid this import", "", divider = false); return@Group }
        GroupRow("Added", b.addedCount.toString(), subtitle = b.fileName)
        if (b.maybeCount > 0) GroupRow("To check on Review", b.maybeCount.toString(), subtitle = "Same amount as a spend already here; kept out of totals until you answer")
        if (b.skipped.isNotEmpty()) GroupRow(
            "Already in Aagaaru", b.skipped.size.toString(),
            subtitle = if (showSkipped) "Tap Add on any that is a separate payment" else "Not added again. Tap to see them",
            onClick = { showSkipped = !showSkipped },
        )
        if (showSkipped) b.skipped.forEachIndexed { i, r ->
            val at = java.time.Instant.ofEpochMilli(r.atMillis).atZone(java.time.ZoneId.of("Asia/Kolkata"))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(r.name ?: "Payment", maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text("${rowDay.format(at)} · ${rupees(r.amountPaise)} · ${r.why}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (r.added) Text(tr("Added"), style = MaterialTheme.typography.labelMedium, color = aagaaru.good)
                else TextButton(onClick = { onAddAnyway(b.id, i) }) { Text(tr("Add")) }
            }
        }
        if (b.unreadable > 0) GroupRow("Not read", b.unreadable.toString(), subtitle = "Rows without a date or amount, or entries you removed before")
        if (b.addedIds.isNotEmpty()) GroupRow("Undo this import", "", subtitle = "Takes out everything it added", divider = false, onClick = { onUndo(b.id) })
    }
}

/**
 * 1.3.0 (I3): what the screenshots showed, each payment with what the repeat check found, ticked when
 * new or doubtful. Nothing is added until Don presses Add.
 */
@Composable
private fun ScreenshotCheckDialog(
    s: FinanceViewModel.ScreenshotCheck,
    onTick: (Int, Boolean) -> Unit,
    onAdd: () -> Unit,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(if (s.results.isEmpty()) "No payments found" else "Check before adding") },
        text = {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (s.results.isEmpty()) {
                    Text("Aagaaru couldn't find payments with an amount and a date in ${if (s.pictures == 1) "that screenshot" else "those screenshots"}. A payment app's history screen works best.")
                    // 1.3.1 (I7): what the phone saw, so a miss can be told apart without sharing the picture.
                    Text(
                        "The phone read ${s.seenLines} lines: ${s.seenAmounts} looked like amounts and ${s.seenDates} like dates.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else Text(
                    "Read on this phone from ${s.pictures} screenshot${if (s.pictures == 1) "" else "s"}. Payments already in Aagaaru are unticked. " +
                        "Screenshots show no reference number, so check the ticked ones.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                s.results.forEachIndexed { i, r ->
                    val f = r.found
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(checked = i in s.ticked, onCheckedChange = { onTick(i, it) })
                        Column(Modifier.weight(1f)) {
                            Text(f.name ?: "Payment", maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            val whenText = rowDay.format(f.date) + (f.time?.let { " · " + (if (f.timeGuessed) "about " else "") + rowTime.format(it) } ?: "")
                            val state = when (r.verdict) {
                                com.inbakumar.finance.core.importer.ImportMatch.Verdict.SURE -> "already in Aagaaru"
                                com.inbakumar.finance.core.importer.ImportMatch.Verdict.MAYBE -> "may be a repeat; will wait on Review"
                                com.inbakumar.finance.core.importer.ImportMatch.Verdict.NEW -> "new"
                            }
                            val doubt = if (f.amountDoubt) " · check amount" else ""
                            Text("$whenText · $state$doubt", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text((if (f.moneyIn) "+" else "") + rupees(f.amountPaise), style = MaterialTheme.typography.titleSmall)
                    }
                }
                if (s.unreadPictures > 0) Text("${s.unreadPictures} screenshot${if (s.unreadPictures == 1) "" else "s"} had no payments Aagaaru could read.", style = MaterialTheme.typography.bodySmall, color = aagaaru.warn)
            }
        },
        confirmButton = {
            if (s.results.isNotEmpty()) Button(onClick = onAdd, enabled = !s.working && s.ticked.isNotEmpty()) { Text("Add ${s.ticked.size}") }
            else TextButton(onClick = onCancel) { Text(tr("OK")) }
        },
        dismissButton = { if (s.results.isNotEmpty()) TextButton(onClick = onCancel) { Text(tr("Cancel")) } },
    )
}

/** 1.4.0 (C2): the statement's password, kept locked on this phone and never shown again. */
@Composable
private fun CardPasswordDialog(ask: FinanceViewModel.CardPasswordAsk, onOpen: (String) -> Unit, onCancel: () -> Unit) {
    var pw by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(tr("Statement password")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    (if (ask.waiting > 0) "For the card statements in your Drive folder. " else "") +
                        "Banks lock statements with a password, often part of your name and date of birth; the bank's email says which. " +
                        "Aagaaru keeps it locked on this phone only, not in backups, and tries it first next time.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                androidx.compose.material3.OutlinedTextField(
                    value = pw, onValueChange = { pw = it.take(40) }, singleLine = true, label = { Text(tr("Password")) },
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                    isError = ask.wrong,
                    supportingText = if (ask.wrong) { { Text(tr("That password didn't open it.")) } } else null,
                    modifier = Modifier.fillMaxWidth().testTag("statement-password"),
                )
            }
        },
        confirmButton = { Button(onClick = { onOpen(pw) }, enabled = pw.isNotEmpty()) { Text(tr("Open")) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(tr("Cancel")) } },
    )
}

/** 1.4.0 (C4, C5, C6): what the card statement showed and what looks wrong on it. */
@Composable
internal fun CardStatementCard(cs: com.inbakumar.finance.app.data.FinanceRepository.SavedCardStatement) {
    val clipboard = LocalClipboardManager.current
    SectionLabel("Card statement check")
    Group {
        val day = java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy")
        GroupRow(
            cs.cardName ?: (cs.last4?.let { "Card ending $it" } ?: "Card"),
            cs.totalDuePaise?.let { rupees(it) } ?: "",
            subtitle = listOfNotNull(cs.statementDate?.let { "Statement " + day.format(it) }, cs.dueDate?.let { "due " + day.format(it) }).joinToString(", ").ifBlank { null },
        )
        if (cs.chargesPaise > 0) GroupRow("Fees, interest and GST", rupees(cs.chargesPaise))
        cs.points?.closing?.let { c ->
            GroupRow(
                "Points now", "%,d".format(c) + (cs.pointValuePaise?.let { " · " + rupees(it) } ?: ""),
                subtitle = cs.points.expiring?.takeIf { it > 0 }?.let { e -> "%,d expire".format(e) + (cs.points.expiringOn?.let { " on " + day.format(it) } ?: "") },
            )
        }
        if (cs.findings.isEmpty()) GroupRow("Nothing looks wrong", "", subtitle = "Charges and rewards checked", divider = false)
        cs.findings.forEachIndexed { i, f ->
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val color = when (f.level) {
                    com.inbakumar.finance.core.cards.CardChecks.Level.ACT -> aagaaru.warn
                    else -> MaterialTheme.colorScheme.onSurface
                }
                Text(f.title, color = color, fontWeight = FontWeight.SemiBold)
                Text(f.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                f.wordsToBank?.let { w ->
                    TextButton(onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(w)) }) { Text(tr("Copy message for the bank")) }
                }
            }
            if (i < cs.findings.lastIndex) androidx.compose.material3.HorizontalDivider()
        }
    }
}
