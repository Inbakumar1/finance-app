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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.ZoneId

/**
 * Bank SMS: whether reading is on, what it added, and the money SMS it couldn't read, so none
 * is silently missed.
 */
@Composable
fun SmsScreen(
    state: SmsState,
    zone: ZoneId,
    onTurnOn: () -> Unit,
    onOpenSettings: () -> Unit,
    onReadNow: () -> Unit,
    onDismiss: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { LargeTitle("Bank SMS") }
        if (!state.canRead) {
            item { SmsTurnOnCard(onTurnOn, onOpenSettings) }
        } else {
            item {
                Group {
                    GroupRow("Reading bank SMS", "On")
                    GroupRow("Last read", state.lastReadMillis?.let { longDate(it, zone) } ?: "Not yet")
                    GroupRow("Spends added from SMS", state.added.toString())
                    GroupRow("Already in your backup import", state.duplicates.toString(), divider = false)
                }
            }
            val total = state.added + state.duplicates + state.ignored + state.notUnderstood.size
            if (total > 0) item {
                val values = listOf(state.added.toLong(), state.duplicates.toLong(), state.notUnderstood.size.toLong(), state.ignored.toLong())
                val colors = listOf(aagaaru.good, aagaaru.categories[2], aagaaru.warn, MaterialTheme.colorScheme.outline)
                Group {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        DonutChart(
                            values = values,
                            colors = colors,
                            thickness = 16.dp,
                            description = "Bank SMS read: ${state.added} added, ${state.duplicates} already held, " +
                                "${state.notUnderstood.size} not understood, ${state.ignored} not money",
                            modifier = Modifier.width(112.dp),
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(total.toString(), style = MaterialTheme.typography.titleLarge)
                                Text("bank SMS", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Spacer(Modifier.width(16.dp))
                        Column(Modifier.weight(1f)) {
                            LegendRow(colors[0], "Added", state.added.toString())
                            LegendRow(colors[1], "Already held", state.duplicates.toString())
                            LegendRow(colors[2], "Not understood", state.notUnderstood.size.toString())
                            LegendRow(colors[3], "Not money (offers, alerts)", state.ignored.toString())
                        }
                    }
                }
            }
            item {
                OutlinedButton(
                    onClick = onReadNow,
                    enabled = !state.reading,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                ) { Text(if (state.reading) "Reading…" else "Read new SMS now") }
            }
            item { SectionLabel("Not understood") }
            if (state.notUnderstood.isEmpty()) {
                item { Group { GroupRow("Every bank SMS with an amount was read.", "", divider = false) } }
            } else {
                item {
                    Text(
                        "These bank SMS mention money but Aagaaru couldn't read them, so nothing was added. " +
                            "Send Claude a copy with the numbers masked and they'll be read from the next version.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 32.dp),
                    )
                }
                item {
                    Group {
                        state.notUnderstood.forEachIndexed { i, s ->
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(s.bank ?: "Bank", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                                    Text(longDate(s.receivedMillis, zone), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(s.maskedText.orEmpty(), style = MaterialTheme.typography.bodySmall)
                                TextButton(onClick = { onDismiss(s.smsId) }) { Text("Dismiss") }
                            }
                            if (i < state.notUnderstood.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
        item {
            Text(
                "SMS are read on this phone only, and their text never leaves it: Aagaaru has no internet permission. " +
                    "Only bank money messages are used; everything else, including personal messages, is skipped and not kept.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp),
            )
        }
        item { Spacer(Modifier.height(32.dp)) }
    }
}

/** The card that asks to read bank SMS, on Home and on the Bank SMS screen. */
@Composable
fun SmsTurnOnCard(onTurnOn: () -> Unit, onOpenSettings: () -> Unit) {
    Group {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Sms, contentDescription = null, tint = aagaaru.gold, modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(10.dp))
                Text("Add spends from bank SMS", style = MaterialTheme.typography.titleSmall)
            }
            Text(
                "Aagaaru reads your bank and card SMS on this phone and adds each spend, including ones made " +
                    "after your backup file. Nothing leaves the phone.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onTurnOn) { Text("Turn on") }
                TextButton(onClick = onOpenSettings) { Text("Phone settings") }
            }
        }
    }
}
