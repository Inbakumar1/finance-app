package com.inbakumar.finance.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.inbakumar.finance.app.R
import com.inbakumar.finance.app.data.DataHealth
import com.inbakumar.finance.core.sms.MoneyFixes.Action as FixAction
import java.time.ZoneId

/** Data health (F26): can Don trust what Aagaaru shows, and how much of his time does it take? */
data class DataHealthState(val loading: Boolean = true, val health: DataHealth? = null, val error: String? = null)

@Composable
fun DataHealthScreen(
    state: DataHealthState,
    zone: ZoneId,
    modifier: Modifier = Modifier,
    onUndoFixes: () -> Unit = {},
    /** T5 (1.1.1): entries Don removed, newest first, each with Bring back. */
    removed: List<com.inbakumar.finance.core.entries.RemovedEntries.Entry> = emptyList(),
    onRestore: (String) -> Unit = {},
    /** P6 (1.2.0): undoes the AI's changes from the last 7 days. */
    onUndoAi: () -> Unit = {},
) {
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).verticalScroll(rememberScrollState()).testTag("data-health")) {
        LargeTitle(stringResource(R.string.nav_data_health))
        val h = state.health
        when {
            state.loading && h == null -> Group { GroupRow("Checking…", "", divider = false) }
            state.error != null -> Group { GroupRow(state.error, "", divider = false) }
            h != null -> {
                Text(
                    "Checks that what Aagaaru shows matches your banks. They only read; nothing is changed.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
                SectionLabel("When each job last ran")
                val now = System.currentTimeMillis()
                Group {
                    JobRow("Bank SMS read", h.smsLastReadMillis, zone, now, staleHours = 26)
                    JobRow("Email file read", h.emailImportMillis, zone, now, staleHours = 26)
                    JobRow("Daily summary written", h.summaryMillis, zone, now, staleHours = 26)
                    JobRow("Backup written", h.backupMillis, zone, now, staleHours = 8 * 24)
                    GroupRow(
                        "Backup checked",
                        h.backupCheck?.let { "${longDate(it.atMillis, zone)} · ${it.transactions} entries" } ?: "Never: use Settings > Check a backup file",
                        divider = false,
                    )
                }
                SectionLabel("Bank balances against Aagaaru")
                Group {
                    if (h.balanceAccounts == 0) {
                        GroupRow("No bank SMS with a balance yet", "", divider = false)
                    } else if (h.balanceGaps.isEmpty()) {
                        GroupRow("${h.balanceAccounts} accounts and cards checked", "All match", divider = false)
                    } else {
                        val shown = h.balanceGaps.take(10)
                        shown.forEachIndexed { i, g ->
                            val diff = g.gap.unexplainedPaise
                            // D1 (1.1.1): the dates go under the name, so a long line never squeezes the amount.
                            GroupRow(
                                (if (g.card) "Card" else "Account") + " ••${g.last4}",
                                (if (diff < 0) "out " else "in ") + rupeesWhole(kotlin.math.abs(diff)),
                                subtitle = shortDate(g.gap.fromMillis, zone) + " to " + shortDate(g.gap.toMillis, zone),
                                divider = i < shown.lastIndex,
                            )
                        }
                    }
                }
                if (h.balanceGaps.isNotEmpty()) {
                    Text(
                        "The bank's balance moved by a different amount than your entries for that account explain: \"out\" means more left the account " +
                            "than Aagaaru shows, \"in\" means more came in. Usually an entry is missing, " +
                            "counted twice, or filed on another card. Transfers count as money out.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
                h.moneyFixes?.takeIf { it.fixes.isNotEmpty() }?.let { log -> MoneyFixesGroup(log, onUndoFixes) }
                if (h.aiBridgeOn || h.aiChanges.isNotEmpty()) AiChangesGroup(h.aiChanges, zone, onUndoAi)
                SectionLabel("Banks that went quiet")
                Group {
                    if (h.smsGaps.isEmpty()) GroupRow("No bank has been unusually quiet in the last 60 days", "", divider = false)
                    // D3 (1.1.1): one row per bank, each quiet stretch as a date range under it.
                    else h.smsGaps.groupBy { it.bank }.entries.take(8).toList().let { banks ->
                        banks.forEachIndexed { i, (bank, gaps) ->
                            GroupRow(
                                bank,
                                if (gaps.size == 1) "${gaps.first().days} days" else "${gaps.size} quiet spells",
                                subtitle = gaps.sortedBy { it.fromMillis }.joinToString(", ") { g ->
                                    shortDate(g.fromMillis, zone) + " to " + shortDate(g.toMillis, zone)
                                },
                                divider = i < banks.lastIndex,
                            )
                        }
                    }
                }
                if (removed.isNotEmpty()) {
                    SectionLabel("Entries you removed")
                    Group {
                        removed.take(20).forEachIndexed { i, e ->
                            GroupRow(
                                (e.merchant?.takeIf { it.isNotBlank() } ?: e.bank ?: "Entry") + " · " + rupeesWhole(e.amountPaise),
                                "Bring back",
                                subtitle = shortDate(e.timeMillis, zone) + if (e.skipWords != null) " · messages like it are skipped" else "",
                                divider = i < minOf(removed.size, 20) - 1,
                                onClick = { onRestore(e.key) },
                            )
                        }
                    }
                }
                SectionLabel("Recent changes")
                Group {
                    if (h.changes.isEmpty()) GroupRow("No changes noted yet", "", divider = false)
                    else h.changes.forEachIndexed { i, c ->
                        GroupRow(
                            c.what + if (c.count > 1) " (${c.count})" else "",
                            if (c.by == com.inbakumar.finance.core.health.ChangeLog.YOU) "You" else "Aagaaru",
                            subtitle = longDate(c.atMillis, zone),
                            divider = i < h.changes.lastIndex,
                        )
                    }
                }
                SectionLabel("Your time in Aagaaru")
                Group {
                    GroupRow("Today", minutes(h.screenSecondsToday))
                    GroupRow("Last 7 days", minutes(h.screenSecondsWeek), divider = false)
                }
                SectionLabel("Start-up on this phone")
                Group {
                    val last = h.startupsMillis.lastOrNull()
                    if (last == null) {
                        GroupRow("Not measured yet", "Shows after the next fresh start", divider = false)
                    } else {
                        GroupRow("Last start", seconds(last))
                        GroupRow("Slowest of the last ${h.startupsMillis.size}", seconds(h.startupsMillis.max()), divider = false)
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** 1.1.1: entries put right from their own bank SMS, with one undo for all of them. */
@Composable
private fun MoneyFixesGroup(log: com.inbakumar.finance.core.sms.MoneyFixes.Log, onUndo: () -> Unit) {
    val counts = log.fixes.groupingBy { it.action }.eachCount()
    fun n(action: FixAction) = counts[action] ?: 0
    SectionLabel("Fixed by 1.1.1")
    Group {
        val lines = listOfNotNull(
            n(FixAction.HOLD_FOREIGN).takeIf { it > 0 }?.let { "Foreign spends waiting for their rupee value" to it },
            n(FixAction.SET_AMOUNT).takeIf { it > 0 }?.let { "Card limit read as the amount, now the real amount" to it },
            n(FixAction.HOLD).takeIf { it > 0 }?.let { "Card limit read as a spend, now in Not understood" to it },
            log.fixes.count { it.action == FixAction.SET_KIND && it.toKind in setOf("REFUND", "CASHBACK") }.takeIf { it > 0 }?.let { "Refunds and cashback no longer card bill payments" to it },
            log.fixes.count { it.action == FixAction.SET_KIND && it.toKind !in setOf("REFUND", "CASHBACK") }.takeIf { it > 0 }?.let { "CRED, SIP, deposit or EMI no longer counted as spending" to it },
            n(FixAction.ADD_BACK).takeIf { it > 0 }?.let { "Second payments of the same amount, back for you to check" to it },
        )
        lines.forEach { (what, count) -> GroupRow(what, count.toString()) }
        if (log.undone) GroupRow("You undid these fixes", "", divider = false)
        else GroupRow("Undo these fixes", "", subtitle = "Puts each entry back as it was, unless you changed it since", divider = false, onClick = onUndo)
    }
}

/** P6 (1.2.0): what Don's AI sorted this week, with one Undo for all of it. */
@Composable
private fun AiChangesGroup(all: List<com.inbakumar.finance.core.ilakya.AiBridge.Change>, zone: ZoneId, onUndo: () -> Unit) {
    val week = System.currentTimeMillis() - 7L * 86_400_000L
    val recent = all.filter { it.atMillis >= week }
    SectionLabel("Changed by your AI this week")
    Group {
        if (recent.isEmpty()) {
            GroupRow("Nothing yet", "", subtitle = "Your AI answers the questions in the daily summary; its sure answers show here", divider = false)
            return@Group
        }
        val live = recent.filter { !it.undone }
        listOf(
            "category" to "Shops given a category",
            "name" to "Shops given a readable name",
            "pair" to "Possible doubles decided",
        ).forEach { (kind, label) ->
            val n = live.count { it.kind == kind }
            if (n > 0) GroupRow(label, n.toString(), subtitle = live.filter { it.kind == kind }.takeLast(3).joinToString { it.after })
        }
        if (live.isEmpty()) GroupRow("You undid this week's changes", "", divider = false)
        else GroupRow(
            "Undo this week's AI changes", "",
            subtitle = "Puts each entry back as it was. Last change " + longDate(live.maxOf { it.atMillis }, zone),
            divider = false, onClick = onUndo,
        )
    }
}

@Composable
private fun JobRow(label: String, atMillis: Long?, zone: ZoneId, now: Long, staleHours: Long) {
    val late = atMillis == null || now - atMillis > staleHours * 3_600_000L
    // R14: a job that never ran isn't late, it isn't set up yet.
    GroupRow(label, atMillis?.let { longDate(it, zone) + if (late) " · late" else "" } ?: "Not set up yet")
}

private fun minutes(seconds: Long): String = when {
    seconds < 60 -> "under a minute"
    else -> "${seconds / 60} min"
}

/** "1.4 s": a start-up time for Data health (T11). */
private fun seconds(millis: Long): String = String.format(java.util.Locale.ENGLISH, "%.1f s", millis / 1000.0)
