package com.inbakumar.finance.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.ZoneId

/**
 * Each bank account, card and cash, from the transactions that name them, with this month's
 * spend, and the newest balance or card limit a bank SMS gave (sheet row 23).
 */
@Composable
fun AccountsScreen(state: AccountsState, zone: ZoneId, modifier: Modifier = Modifier) {
    LazyColumn(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { LargeTitle("Accounts") }
        if (state.rows.isEmpty()) {
            item { Group { GroupRow("Accounts appear here once bank SMS are read or your backup file is imported.", "", divider = false) } }
        } else {
            item { SectionLabel("Used in the last 90 days") }
            item {
                val top = state.rows.maxOf { it.monthSpendPaise }.coerceAtLeast(1)
                Group {
                    state.rows.forEachIndexed { i, a ->
                        androidx.compose.foundation.layout.Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        ) {
                            IconTile(accountIcon(a.bank, a.accountLast4), MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(12.dp))
                            androidx.compose.foundation.layout.Column(
                                Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                androidx.compose.foundation.layout.Row {
                                    Text(
                                        listOfNotNull(a.bank?.trim()?.ifEmpty { null } ?: "Unknown bank", a.accountLast4?.let { "••$it" })
                                            .joinToString(" "),
                                        maxLines = 1,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(rupeesWhole(a.monthSpendPaise), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                ShareBar(a.monthSpendPaise.toFloat() / top, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                                Text(
                                    "${a.count} transactions · last ${shortDate(a.lastMillis, zone)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                a.accountLast4?.takeLast(4)?.let { state.balances[it] }?.let { b ->
                                    val parts = listOfNotNull(
                                        b.balancePaise?.let { "Balance " + rupeesWhole(it) },
                                        b.availableLimitPaise?.let { "Card limit left " + rupeesWhole(it) },
                                    )
                                    if (parts.isNotEmpty()) {
                                        Text(
                                            parts.joinToString(" · ") + " · from SMS " + shortDate(b.atMillis, zone),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        }
                        if (i < state.rows.lastIndex) {
                            androidx.compose.material3.HorizontalDivider(Modifier.padding(start = 64.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
            item {
                Text(
                    "Balances and card limits come from your bank SMS. Each shows the newest one Aagaaru read, with its date.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 32.dp),
                )
            }
        }
        item { Spacer(Modifier.height(32.dp)) }
    }
}
