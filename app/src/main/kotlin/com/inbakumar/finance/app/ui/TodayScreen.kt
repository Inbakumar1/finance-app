package com.inbakumar.finance.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inbakumar.finance.core.rewards.RewardRuleLoader
import java.time.ZoneId

@Composable
fun TodayScreen(
    state: TodayState,
    zone: ZoneId,
    onImport: () -> Unit,
    onReview: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cards = remember { RewardRuleLoader.bundledDraft().cards }
    LazyColumn(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { LargeTitle("Today") }

        when {
            state.error != null -> item { Group { GroupRow(state.error, "", divider = false) } }
            state.loading -> item { Group { GroupRow("Opening your data…", "", divider = false) } }
            state.transactionCount == 0 -> item {
                Group {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("No transactions yet", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Import your backup file to see your spending here. It stays on this phone, encrypted.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(onClick = onImport) { Text("Import backup file") }
                    }
                }
            }
            else -> {
                item { SectionLabel("This month") }
                item {
                    Group {
                        Column(Modifier.padding(16.dp)) {
                            Text(rupees(state.monthSpendPaise), fontSize = 28.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "${state.monthSpendCount} spends",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
                if (state.pendingDuplicates > 0) {
                    item {
                        Group {
                            Text(
                                "${state.pendingDuplicates} possible duplicates to review",
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.fillMaxWidth().clickable(onClick = onReview).padding(16.dp),
                            )
                        }
                    }
                }
                item { SectionLabel("Recent spends") }
                item {
                    Group {
                        state.recentSpends.forEachIndexed { i, t ->
                            GroupRow(
                                title = t.merchant ?: t.category ?: t.rawType,
                                subtitle = listOfNotNull(shortDate(t.timeMillis, zone), t.category, t.bank).joinToString(" · "),
                                value = rupees(t.amountPaise),
                                divider = i < state.recentSpends.lastIndex,
                            )
                        }
                    }
                }
                state.lastImport?.let { last ->
                    item {
                        Text(
                            "${state.transactionCount} transactions · imported ${longDate(last.importedAtMillis, zone)}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(start = 32.dp, end = 32.dp),
                        )
                    }
                }
            }
        }

        item { SectionLabel("Your cards (draft rules)") }
        item {
            Group {
                cards.forEachIndexed { i, c ->
                    GroupRow(c.name, c.confidence.name.lowercase(), c.unitName, divider = i < cards.lastIndex)
                }
            }
        }
        item { Text("", modifier = Modifier.padding(bottom = 16.dp)) }
    }
}
