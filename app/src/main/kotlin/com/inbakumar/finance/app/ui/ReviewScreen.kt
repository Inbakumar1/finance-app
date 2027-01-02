@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.inbakumar.finance.app.ui

import androidx.compose.foundation.background
import com.inbakumar.finance.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inbakumar.finance.app.data.DECISION_SAME
import com.inbakumar.finance.app.data.DuplicatePairWithSpends
import com.inbakumar.finance.app.data.TransactionEntity
import java.time.ZoneId

/**
 * Possible duplicates, one pair at a time. "Same spend" hides the later row from totals;
 * "Different" keeps both. Every call can be undone.
 */
@Composable
fun ReviewScreen(
    state: ReviewState,
    zone: ZoneId,
    onDecide: (pairId: Long, sameSpend: Boolean) -> Unit,
    onUndo: (pairId: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { LargeTitle(stringResource(R.string.nav_review)) }
        // Signature moment: once every pair is decided, say so plainly.
        if (state.pending.isEmpty() && state.decided.isNotEmpty()) {
            item {
                Text(
                    "All clear",
                    style = MaterialTheme.typography.titleLarge,
                    color = aagaaru.good,
                    modifier = Modifier.padding(start = 20.dp),
                )
            }
        }
        item {
            Text(
                if (state.pending.isEmpty()) "Nothing to review." else "${state.pending.size} possible duplicates left",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp),
            )
        }
        items(state.pending, key = { it.pair.id }) { item ->
            Group {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        when {
                            item.pair.certain -> "Same bank reference: almost surely counted twice"
                            item.pair.origin == com.inbakumar.finance.app.data.ORIGIN_SMS_IMPORT ->
                                "Bank SMS and backup file: same amount within 10 minutes, card digits missing. The SMS one is left out of totals until you answer."
                            else -> "Same card and amount within 10 minutes"
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    SpendLine(item.first, zone)
                    HorizontalDivider(color = MaterialTheme.colorScheme.background)
                    SpendLine(item.second, zone)
                    // E8 and N14: the buttons share the width and never break a word; on a very
                    // narrow screen or with large text they stack instead.
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(onClick = { onDecide(item.pair.id, true) }) { Text("Same spend", maxLines = 1, softWrap = false) }
                        OutlinedButton(onClick = { onDecide(item.pair.id, false) }) { Text("Different", maxLines = 1, softWrap = false) }
                    }
                }
            }
        }
        if (state.decided.isNotEmpty()) {
            item { SectionLabel(stringResource(R.string.label_recently_decided)) }
            item {
                Group {
                    state.decided.forEachIndexed { i, item ->
                        Row(
                            Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(spendTitle(item.second), maxLines = 1)
                                Text(
                                    if (item.pair.decision == DECISION_SAME) "Same spend: counted once" else "Different: both kept",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 13.sp,
                                )
                            }
                            TextButton(onClick = { onUndo(item.pair.id) }) { Text(tr("Undo")) }
                        }
                        if (i < state.decided.lastIndex) {
                            HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.background)
                        }
                    }
                }
            }
        }
        item { Text("", modifier = Modifier.padding(bottom = 16.dp)) }
    }
}

@Composable
private fun SpendLine(t: TransactionEntity?, zone: ZoneId) {
    if (t == null) {
        Text("This spend is no longer in your data.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(spendTitle(t), maxLines = 1)
            Text(
                listOfNotNull(
                    longDate(t.timeMillis, zone),
                    t.bank,
                    t.accountLast4?.let { "••$it" },
                    t.referenceNo?.let { "Ref $it" },
                ).joinToString(" · "),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                maxLines = 2,
            )
        }
        Text(rupees(t.amountPaise), fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 12.dp))
    }
}

private fun spendTitle(t: TransactionEntity?): String = t?.let(::shopTitle) ?: "Spend"
