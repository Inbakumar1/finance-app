package com.inbakumar.finance.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.CreditCard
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.ZoneId

/**
 * Each bank account, card and cash, from the transactions that name them, with this month's
 * spend, and the newest balance or card limit a bank SMS gave (sheet row 23).
 */
@Composable
fun AccountsScreen(
    state: AccountsState,
    zone: ZoneId,
    modifier: Modifier = Modifier,
    /** Opens this account's or card's spends (#89), by its last 4 digits. */
    onOpenAccount: (String) -> Unit = {},
) {
    LazyColumn(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { LargeTitle("Accounts") }
        if (state.rows.isEmpty()) {
            item { Group { GroupRow("Accounts appear here once bank SMS are read or your backup file is imported.", "", divider = false) } }
        } else {
            state.pocket?.let { p -> item { PocketCreditCard(p) } }
            item { SectionLabel("Used in the last 90 days") }
            item {
                val top = state.rows.maxOf { it.monthSpendPaise }.coerceAtLeast(1)
                Group {
                    state.rows.forEachIndexed { i, a ->
                        val last4 = a.accountLast4?.takeLast(4)
                        androidx.compose.foundation.layout.Row(
                            Modifier.fillMaxWidth()
                                .clickable(enabled = last4 != null) { last4?.let(onOpenAccount) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        ) {
                            IconTile(
                                if (last4 != null && last4 in state.cards) androidx.compose.material.icons.Icons.Rounded.CreditCard
                                else accountIcon(a.bank, a.accountLast4),
                                if (last4 != null && last4 in state.cards) aagaaru.outflow else MaterialTheme.colorScheme.primary,
                            )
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

/**
 * Pocket vs credit (#87): this month's spending split between your own money and credit cards, as
 * one bar, with savings and card room from bank SMS and a Balanced, Watch or Stretched score.
 */
@Composable
fun PocketCreditCard(p: com.inbakumar.finance.core.accounts.PocketCredit.Result) {
    val pocketColor = aagaaru.good
    val creditColor = aagaaru.outflow
    val levelColor = when (p.level) {
        com.inbakumar.finance.core.accounts.PocketCredit.Level.BALANCED -> aagaaru.good
        com.inbakumar.finance.core.accounts.PocketCredit.Level.WATCH -> aagaaru.gold
        com.inbakumar.finance.core.accounts.PocketCredit.Level.STRETCHED -> aagaaru.outflow
    }
    val intro = rememberIntro(p.creditPaise to p.pocketPaise)
    Group {
        androidx.compose.foundation.layout.Column(
            Modifier.padding(16.dp).semantics {
                contentDescription = "Pocket ${rupeesWhole(p.pocketPaise)}, credit ${rupeesWhole(p.creditPaise)}, ${p.level.label}"
            }.testTag("pocket-credit"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("Pocket vs credit this month", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(
                    "${p.level.label} · ${p.score}",
                    style = MaterialTheme.typography.labelLarge,
                    color = levelColor,
                    modifier = Modifier.background(levelColor.copy(alpha = 0.12f), androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(14.dp)) {
                val r = androidx.compose.ui.geometry.CornerRadius(size.height / 2)
                drawRoundRect(pocketColor.copy(alpha = 0.25f), cornerRadius = r)
                val split = size.width * (1f - p.creditShare) * intro
                if (p.totalPaise > 0) {
                    drawRoundRect(pocketColor, size = androidx.compose.ui.geometry.Size(split, size.height), cornerRadius = r)
                    drawRoundRect(
                        creditColor, topLeft = androidx.compose.ui.geometry.Offset(size.width - size.width * p.creditShare * intro, 0f),
                        size = androidx.compose.ui.geometry.Size(size.width * p.creditShare * intro, size.height), cornerRadius = r,
                    )
                }
            }
            androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth()) {
                androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                    Text("From your pocket", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(rupeesWhole(p.pocketPaise), style = MaterialTheme.typography.titleMedium, color = pocketColor)
                }
                androidx.compose.foundation.layout.Column(Modifier.weight(1f), horizontalAlignment = androidx.compose.ui.Alignment.End) {
                    Text("On credit cards", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(rupeesWhole(p.creditPaise), style = MaterialTheme.typography.titleMedium, color = creditColor)
                }
            }
            val facts = listOfNotNull(
                p.savingsPaise?.let { "Savings balance ${rupeesWhole(it)}" },
                p.cardRoomPaise?.let { "Card limit left ${rupeesWhole(it)}" },
                p.cardUsePercent?.let { "About $it% of card limits used" },
            )
            if (facts.isNotEmpty()) {
                Text(facts.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
            } else {
                Text(
                    "Savings and card limits show here once a bank SMS mentions them.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            p.reasons.forEach { line ->
                Text("• $line", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
