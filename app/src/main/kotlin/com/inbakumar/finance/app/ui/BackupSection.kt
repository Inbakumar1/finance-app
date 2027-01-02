package com.inbakumar.finance.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import java.time.ZoneId

/** What the backup part of Settings can ask the activity and the view model to do. */
data class BackupActions(
    val onSetPassword: (CharArray) -> Unit = {},
    val onPickFolder: () -> Unit = {},
    val onBackupNow: () -> Unit = {},
    val onPickRestoreFile: () -> Unit = {},
    /** F24: pick a backup file to open and count, without restoring it. */
    val onPickCheckFile: () -> Unit = {},
    val onRestorePassword: (CharArray) -> Unit = {},
    val onConfirmRestore: () -> Unit = {},
    val onCancelRestore: () -> Unit = {},
    val onExportCsv: (allMonths: Boolean) -> Unit = {},
    /** G7 (1.4.0): the same rows as an Excel file, amounts as numbers. */
    val onExportExcel: (allMonths: Boolean) -> Unit = {},
)

private fun sizeText(bytes: Long): String = when {
    bytes >= 1_048_576 -> String.format(java.util.Locale.ENGLISH, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1024 -> "${bytes / 1024} KB"
    else -> "$bytes bytes"
}

/** Backup, restore and CSV export, in Settings. */
@Composable
fun BackupSection(state: SettingsState, zone: ZoneId, actions: BackupActions) {
    var settingPassword by remember { mutableStateOf(false) }
    Group {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(Icons.Rounded.Backup, aagaaru.good)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr("Backup"))
                    Text(
                        if (state.lastBackupMillis > 0) "Last backup ${longDate(state.lastBackupMillis, zone)} · ${sizeText(state.lastBackupBytes)}"
                        else "No backup yet",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (state.lastBackupMillis > 0) MaterialTheme.colorScheme.onSurfaceVariant else aagaaru.outflow,
                    )
                }
            }
            Text(
                "Your data is locked to this phone. A backup locked with your own password can be opened on a new phone. " +
                    "Aagaaru writes one each week to the folder you pick, such as a Google Drive folder, and keeps the newest five.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Folder: " + (state.backupFolderName ?: "not chosen") + " · Password: " + if (state.backupPasswordSet) "set" else "not set",
                style = MaterialTheme.typography.bodySmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { settingPassword = true }) { Text(if (state.backupPasswordSet) "Change password" else "Set password") }
                OutlinedButton(onClick = actions.onPickFolder) { Text(if (state.backupFolderName == null) "Choose folder" else "Change folder") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = actions.onBackupNow,
                    enabled = state.backupPasswordSet && state.backupFolderName != null && !state.backupWorking,
                ) { Text(if (state.backupWorking) "Working…" else "Back up now") }
                TextButton(onClick = actions.onPickRestoreFile, enabled = !state.backupWorking) { Text(tr("Restore a backup")) }
            }
            // F24: proves a backup can be opened with the password, without touching the data here.
            OutlinedButton(onClick = actions.onPickCheckFile, enabled = !state.backupWorking) { Text(tr("Check a backup file")) }
            state.backupMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(Icons.Rounded.TableChart, MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr("Export to CSV or Excel"))
                    Text(
                        "A plain file Excel, your AI or any other app can read. Excel files keep amounts as numbers, ready to add up.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { actions.onExportCsv(false) }) { Text(tr("This month")) }
                OutlinedButton(onClick = { actions.onExportCsv(true) }) { Text(tr("Everything")) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { actions.onExportExcel(false) }) { Text(tr("Excel, this month")) }
                OutlinedButton(onClick = { actions.onExportExcel(true) }) { Text(tr("Excel, everything")) }
            }
        }
    }

    if (settingPassword) {
        PasswordDialog(
            title = "Backup password",
            note = "At least 8 characters. Keep it in your password manager: without it, a backup can't be opened, by you or anyone.",
            confirm = true,
            onDone = { settingPassword = false; actions.onSetPassword(it) },
            onDismiss = { settingPassword = false },
        )
    }
    if (state.restoreAsksPassword && state.restoreReady == null) {
        PasswordDialog(
            title = if (state.restoreCheckOnly) "Check backup" else "Open backup",
            note = "Type the password this backup was made with.",
            confirm = false,
            working = state.backupWorking,
            error = state.backupMessage,
            onDone = actions.onRestorePassword,
            onDismiss = actions.onCancelRestore,
        )
    }
    state.restoreReady?.takeIf { state.restoreCheckOnly }?.let { s ->
        AlertDialog(
            onDismissRequest = actions.onCancelRestore,
            title = { Text("This backup opens") },
            text = {
                Text(
                    "Made ${longDate(s.createdAtMillis, zone)}, it holds ${s.transactions} transactions and opens with your password. " +
                        "Nothing on this phone was changed.",
                )
            },
            confirmButton = { TextButton(onClick = actions.onCancelRestore) { Text(tr("Close")) } },
        )
    }
    state.restoreReady?.takeIf { !state.restoreCheckOnly }?.let { s ->
        AlertDialog(
            onDismissRequest = actions.onCancelRestore,
            title = { Text("Replace everything on this phone?") },
            text = {
                Text(
                    "This backup is from ${longDate(s.createdAtMillis, zone)} and holds ${s.transactions} transactions. " +
                        "Restoring replaces all of Aagaaru's data on this phone with it. If anything goes wrong, nothing changes.",
                )
            },
            confirmButton = { TextButton(onClick = actions.onConfirmRestore) { Text("Replace and restore", color = aagaaru.outflow) } },
            dismissButton = { TextButton(onClick = actions.onCancelRestore) { Text(tr("Cancel")) } },
        )
    }
}

@Composable
internal fun PasswordDialog(
    title: String,
    note: String,
    confirm: Boolean,
    onDone: (CharArray) -> Unit,
    onDismiss: () -> Unit,
    working: Boolean = false,
    error: String? = null,
) {
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var suggested by remember { mutableStateOf<String?>(null) }
    val ok = first.length >= 8 && (!confirm || first == second) && !working
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = first,
                    onValueChange = { first = it.take(64) },
                    label = { Text(tr("Password")) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (confirm) {
                    OutlinedTextField(
                        value = second,
                        onValueChange = { second = it.take(64) },
                        label = { Text("Type it again") },
                        singleLine = true,
                        isError = second.isNotEmpty() && second != first,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (confirm) {
                    // Second audit Y12: how strong it is, and a strong passphrase on one tap.
                    if (first.isNotEmpty()) {
                        val strength = com.inbakumar.finance.core.datasafety.Passphrase.rate(first)
                        Text(
                            when (strength) {
                                com.inbakumar.finance.core.datasafety.Passphrase.Strength.WEAK -> "Strength: weak. Longer is better; four words are easy to remember."
                                com.inbakumar.finance.core.datasafety.Passphrase.Strength.FAIR -> "Strength: fair."
                                com.inbakumar.finance.core.datasafety.Passphrase.Strength.STRONG -> "Strength: strong."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (strength == com.inbakumar.finance.core.datasafety.Passphrase.Strength.WEAK) aagaaru.outflow else aagaaru.good,
                        )
                    }
                    TextButton(onClick = {
                        val p = com.inbakumar.finance.core.datasafety.Passphrase.suggest()
                        first = p; second = p; suggested = p
                    }) { Text("Suggest a passphrase") }
                    suggested?.takeIf { it == first }?.let {
                        Text(
                            "Suggested: $it\nSave it in your password manager before you press OK.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.testTag("suggested-passphrase"),
                        )
                    }
                }
                Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (error != null) Text(error, style = MaterialTheme.typography.bodySmall, color = aagaaru.outflow)
            }
        },
        confirmButton = {
            TextButton(onClick = { onDone(first.toCharArray()); first = ""; second = ""; suggested = null }, enabled = ok) {
                Text(if (working) "Opening…" else "OK")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}
