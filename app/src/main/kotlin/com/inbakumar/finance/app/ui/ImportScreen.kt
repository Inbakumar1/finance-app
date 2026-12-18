package com.inbakumar.finance.app.ui

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
) {
    var confirmReplace by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    val pick = onChoose

    LazyColumn(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { LargeTitle("Import") }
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
                                Text(if (copied) "Copied. Paste it to Claude" else "Copy details for Claude")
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
