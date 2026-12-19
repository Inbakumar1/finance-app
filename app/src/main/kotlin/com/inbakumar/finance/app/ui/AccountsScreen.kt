package com.inbakumar.finance.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
 * spend. Balances and card limits come later, from SMS.
 */
@Composable
fun AccountsScreen(state: AccountsState, zone: ZoneId, modifier: Modifier = Modifier) {
    LazyColumn(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { LargeTitle("Accounts") }
        if (state.rows.isEmpty()) {
            item { Group { GroupRow("Accounts appear here after you import your backup file.", "", divider = false) } }
        } else {
            item { SectionLabel("Used in the last 90 days") }
            item {
                Group {
                    state.rows.forEachIndexed { i, a ->
                        GroupRow(
                            title = listOfNotNull(a.bank?.trim()?.ifEmpty { null } ?: "Unknown bank", a.accountLast4?.let { "••$it" })
                                .joinToString(" "),
                            subtitle = "${a.count} transactions · last ${shortDate(a.lastMillis, zone)}",
                            value = rupeesWhole(a.monthSpendPaise),
                            divider = i < state.rows.lastIndex,
                        )
                    }
                }
            }
            item {
                Text(
                    "Balances and card limits will show here once Aagaaru reads your bank SMS.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 32.dp),
                )
            }
        }
        item { Spacer(Modifier.height(32.dp)) }
    }
}
