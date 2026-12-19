package com.inbakumar.finance.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.ZoneId

/** Settings: screenshots, and sharing with Ilakya through a folder Don picks. */
@Composable
fun SettingsScreen(
    state: SettingsState,
    zone: ZoneId,
    onAllowScreenshots: (Boolean) -> Unit,
    onPickFolder: () -> Unit,
    onShareNow: () -> Unit,
    onStopSharing: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { LargeTitle("Settings") }
        item { SectionLabel("Privacy") }
        item {
            Group {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconTile(Icons.Rounded.Screenshot, MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Allow screenshots")
                        Text(
                            if (state.allowScreenshots) "On, so you can share screens while testing. Recent apps also show Aagaaru's figures."
                            else "Off. Aagaaru is hidden from screenshots and the recent-apps preview.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = state.allowScreenshots, onCheckedChange = onAllowScreenshots)
                }
            }
        }
        item { SectionLabel("Ilakya") }
        item {
            Group {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconTile(Icons.Rounded.CloudSync, aagaaru.gold)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Shared folder")
                            Text(
                                state.folderName ?: "Not chosen",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        "Pick a folder in Google Drive. Each morning around 4:15 AM Aagaaru writes a summary there for Ilakya: " +
                            "this month's money in and out, budgets, bills and subscriptions due this week, and bank reminders " +
                            "like points expiring. It never writes card or account numbers, balances or OTPs. Aagaaru also reads " +
                            "the bank email file Ilakya leaves there and adds what each email says to the matching spend.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (state.lastSharedMillis > 0 && state.folderName != null) {
                        Text("Last shared ${longDate(state.lastSharedMillis, zone)}", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (state.folderName == null) {
                            Button(onClick = onPickFolder) { Text("Choose folder") }
                        } else {
                            OutlinedButton(onClick = onShareNow, enabled = !state.sharing) { Text(if (state.sharing) "Sharing…" else "Share now") }
                            TextButton(onClick = onPickFolder) { Text("Change") }
                            TextButton(onClick = onStopSharing) { Text("Stop") }
                        }
                    }
                }
            }
        }
        item {
            Text(
                "Aagaaru has no internet permission. Google Drive's own app uploads the summary from the folder.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp),
            )
        }
        item { Spacer(Modifier.height(32.dp)) }
    }
}
