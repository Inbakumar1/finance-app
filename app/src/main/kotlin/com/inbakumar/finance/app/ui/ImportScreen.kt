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
) {
    var confirmReplace by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    val pick = onChoose

    LazyColumn(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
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
                    ) { Text("Choose backup file") }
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
        // After the backup results, so a finished import shows its figures first.
        item {
            Group {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Bank statement or app export (CSV)", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Any CSV with a date, an amount and a description. You check which column is which before anything is added. " +
                            "Entries already here are skipped.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    androidx.compose.material3.OutlinedButton(onClick = onPickStatement, enabled = statement?.working != true) {
                        Text("Choose CSV file")
                    }
                }
            }
        }
        if (statement != null) item { StatementMapper(statement, onMapping, onImportStatement, onCancelStatement) }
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
                TextButton(onClick = { confirmReplace = false; pick() }) { Text("Replace") }
            },
            dismissButton = { TextButton(onClick = { confirmReplace = false }) { Text("Cancel") } },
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
                TextButton(onClick = onCancel, enabled = !s.working) { Text("Cancel") }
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
                androidx.compose.material3.DropdownMenuItem(text = { Text("None") }, onClick = { onPick(null); open = false })
                header.forEachIndexed { i, h ->
                    androidx.compose.material3.DropdownMenuItem(text = { Text(h.ifBlank { "Column ${i + 1}" }) }, onClick = { onPick(i); open = false })
                }
            }
        }
    }
}
