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
        Text("Set up Aagaaru", style = MaterialTheme.typography.headlineSmall)
        Text(
            "No account and no sign-in. Aagaaru has no internet permission, so everything below stays on this phone.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        WelcomeStep(1, "What should Aagaaru call you?", "Shown on Home. Leave it empty if you like.") {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(30) },
                label = { Text("Your name") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        WelcomeStep(2, "Lock the app", "Fingerprint or phone PIN each time Aagaaru opens, so someone holding your phone can't read your money.") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (state.appLockOn) "On" else "Off", modifier = Modifier.weight(1f))
                Switch(checked = state.appLockOn, onCheckedChange = onAppLock)
            }
        }

        WelcomeStep(
            3, "Backup password",
            "Locks your backups. Without it a backup can't be opened, by you or anyone, so keep it in your password manager.",
        ) {
            if (state.backupPasswordSet) {
                Text("Saved on this phone.", color = MaterialTheme.colorScheme.primary)
            } else {
                OutlinedButton(onClick = { askPassword = true }) { Text("Set a backup password") }
            }
        }

        Spacer(Modifier.height(4.dp))
        Button(onClick = { onDone(name) }, modifier = Modifier.fillMaxWidth()) { Text("Start using Aagaaru") }
        TextButton(onClick = { onDone(state.ownerName) }, modifier = Modifier.fillMaxWidth()) { Text("Skip for now") }
        Text(
            "You can change all of this later in Settings.",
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
