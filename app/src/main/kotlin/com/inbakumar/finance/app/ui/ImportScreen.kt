package com.inbakumar.finance.app.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.ZoneId

@Composable
fun ImportScreen(
    importUi: ImportUi,
    existingTransactions: Int,
    zone: ZoneId,
    onPicked: (Uri) -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirmReplace by remember { mutableStateOf(false) }
    // The system file picker: no storage permission needed, and the app sees only the one file Don picks.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onPicked(uri)
    }
    val pick = { picker.launch(arrayOf("text/*", "application/octet-stream", "application/vnd.ms-excel")) }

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
                    }
                }
            }
            is ImportUi.Done -> {
                val s = importUi.summary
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
