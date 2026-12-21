package com.inbakumar.finance.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.inbakumar.finance.app.R
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp

/**
 * The on-phone welcome (#101). Aagaaru has no internet permission, so there is no account and no
 * sign-in: the name, the lock and the backup password all stay on this phone. Three short steps,
 * each one skippable, shown once (Settings can show it again).
 */
@Composable
fun WelcomeScreen(
    state: SettingsState,
    onAppLock: (Boolean) -> Unit,
    onSetBackupPassword: (CharArray) -> Unit,
    onDone: (String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(state.ownerName) }
    var askPassword by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        BrandTile(56.dp)
        Text(stringResource(R.string.welcome_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(R.string.welcome_intro),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        WelcomeStep(1, stringResource(R.string.welcome_name_title), stringResource(R.string.welcome_name_note)) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(30) },
                label = { Text(stringResource(R.string.welcome_name_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        WelcomeStep(2, stringResource(R.string.welcome_lock_title), stringResource(R.string.welcome_lock_note)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(if (state.appLockOn) R.string.on else R.string.off), modifier = Modifier.weight(1f))
                Switch(checked = state.appLockOn, onCheckedChange = onAppLock)
            }
        }

        WelcomeStep(
            3, stringResource(R.string.welcome_backup_title), stringResource(R.string.welcome_backup_note),
        ) {
            if (state.backupPasswordSet) {
                Text(stringResource(R.string.welcome_backup_saved), color = MaterialTheme.colorScheme.primary)
            } else {
                OutlinedButton(onClick = { askPassword = true }) { Text(stringResource(R.string.welcome_backup_set)) }
            }
        }

        Spacer(Modifier.height(4.dp))
        Button(onClick = { onDone(name) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.welcome_start)) }
        TextButton(onClick = { onDone(state.ownerName) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.welcome_skip)) }
        Text(
            stringResource(R.string.welcome_later),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (askPassword) {
        PasswordDialog(
            title = "Backup password",
            note = "At least 8 characters. Keep it in your password manager: without it, a backup can't be opened, by you or anyone.",
            confirm = true,
            onDone = { askPassword = false; onSetBackupPassword(it) },
            onDismiss = { askPassword = false },
        )
    }
}

@Composable
private fun WelcomeStep(number: Int, title: String, note: String, content: @Composable () -> Unit) {
    Group {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("$number. $title", style = MaterialTheme.typography.titleMedium)
            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}
