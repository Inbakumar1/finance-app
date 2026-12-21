package com.inbakumar.finance.app.ui

import androidx.compose.foundation.background
import com.inbakumar.finance.app.R
import androidx.compose.ui.res.stringResource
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
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.ZoneId

/** Charges that come back every month, with the next date and a flag when the price went up. */
@Composable
fun SubscriptionsScreen(state: SubscriptionsState, zone: ZoneId, modifier: Modifier = Modifier) {
    LazyColumn(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { LargeTitle(stringResource(R.string.nav_subscriptions)) }
        when {
            state.error != null -> item { Group { GroupRow(state.error, "", divider = false) } }
            state.loading -> item { Group { GroupRow("Looking through your spends…", "", divider = false) } }
            state.rows.isEmpty() -> item {
                Group {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconTile(Icons.Rounded.Autorenew, MaterialTheme.colorScheme.primary)
                        Text("No subscriptions found yet", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "A subscription shows here once the same shop charges about the same amount every month " +
                                "for 3 months, with the last charge in the past 45 days.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            else -> {
                item {
                    val monthly = state.rows.sumOf { it.lastAmountPaise }
                    val up = state.rows.count { it.priceUp }
                    Group {
                        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconTile(Icons.Rounded.Autorenew, MaterialTheme.colorScheme.primary, 44.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("${rupeesWhole(monthly)} a month", style = MaterialTheme.typography.headlineSmall)
                                Text(
                                    "${state.rows.size} subscriptions" + if (up > 0) " · $up went up" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (up > 0) aagaaru.outflow else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                item { SectionLabel(stringResource(R.string.label_next_charge)) }
                item {
                    val top = state.rows.maxOf { it.lastAmountPaise }.coerceAtLeast(1)
                    Group {
                        state.rows.forEachIndexed { i, s ->
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                CategoryBadge(s.merchant, 36.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(s.merchant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                        Text(rupeesWhole(s.lastAmountPaise), style = MaterialTheme.typography.titleMedium)
                                    }
                                    ShareBar(s.lastAmountPaise.toFloat() / top, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
                                    Text(
                                        "Next around ${shortDate(s.nextMillis, zone)} · ${s.months} months in a row",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (s.priceUp) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            androidx.compose.material3.Icon(
                                                Icons.AutoMirrored.Rounded.TrendingUp, contentDescription = null, tint = aagaaru.outflow,
                                                modifier = Modifier.padding(end = 4.dp),
                                            )
                                            Text(
                                                "Up from ${rupeesWhole(s.previousAmountPaise)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = aagaaru.outflow,
                                            )
                                        }
                                    }
                                }
                            }
                            if (i < state.rows.lastIndex) HorizontalDivider(Modifier.padding(start = 64.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
        item {
            Text(
                "Found on this phone from your spends. Aagaaru can't cancel a subscription; that's done in the shop's app or with your bank.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp),
            )
        }
        item { Spacer(Modifier.height(32.dp)) }
    }
}
