package com.inbakumar.finance.app.ui

import androidx.compose.foundation.background
import com.inbakumar.finance.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.input.KeyboardType
import com.inbakumar.finance.app.data.AccountSummary
import com.inbakumar.finance.core.accounts.AccountKind
import com.inbakumar.finance.core.accounts.MyAccount
import com.inbakumar.finance.core.accounts.MyAccounts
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

/** One line on Accounts: an account seen in SMS or entries, one Don set up, or the cash wallet. */
private data class AccountLine(
    val key: String,
    val name: String,
    val kind: AccountKind,
    val bank: String?,
    val last4: String?,
    val mine: MyAccount?,
    val summary: AccountSummary?,
)

private fun accountLines(state: AccountsState): List<AccountLine> {
    val lines = ArrayList<AccountLine>()
    val used = HashSet<String>()
    for (a in state.rows) {
        val l4 = a.accountLast4?.takeLast(4)
        val mine = state.mine.find(a.bank, l4)
        mine?.let { used += it.id }
        val bank = a.bank?.trim()?.ifEmpty { null }
        lines += AccountLine(
            key = "r:" + (bank ?: "") + ":" + (l4 ?: ""),
            name = mine?.name ?: listOfNotNull(bank ?: "Unknown bank", l4?.let { "••$it" }).joinToString(" "),
            kind = mine?.accountKind ?: guessKind(bank, l4, state.cards),
            bank = mine?.bank ?: bank, last4 = l4, mine = mine, summary = a,
        )
    }
    for (m in state.mine.accounts) {
        if (m.id in used) continue
        lines += AccountLine("m:" + m.id, m.name, m.accountKind, m.bank, m.last4?.takeLast(4), m, null)
    }
    if (lines.none { it.kind == AccountKind.CASH }) {
        lines += AccountLine("cash", "Cash", AccountKind.CASH, "Cash", null, null, null)
    }
    return lines
}

/**
 * Accounts (#108, #112 to #117): every bank account, card, cash and wallet, each with its own colour
 * and badge, what is available, what a card owes and when, a Check balance button where Don set
 * up the bank's balance SMS, and Add account. Figures come from bank SMS and his own entries.
 */
@Composable
fun AccountsScreen(
    state: AccountsState,
    zone: ZoneId,
    modifier: Modifier = Modifier,
    /** Opens this account's or card's spends (#89), by its last 4 digits. */
    onOpenAccount: (String) -> Unit = {},
    onSaveAccount: (MyAccount) -> Unit = {},
    onRemoveAccount: (String) -> Unit = {},
    /** Opens the SMS app with the bank's number and words typed in; Don presses Send (#113). */
    onCheckBalance: (to: String, text: String) -> Unit = { _, _ -> },
) {
    var editing by remember { mutableStateOf<MyAccount?>(null) }
    val lines = remember(state) { accountLines(state) }
    LazyColumn(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { LargeTitle(stringResource(R.string.nav_accounts)) }
        state.pocket?.let { p -> item { PocketCreditCard(p) } }
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Your accounts", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = { editing = MyAccount(id = "a" + System.currentTimeMillis(), name = "") }) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(tr("Add account"))
                }
            }
        }
        item {
            val top = (state.rows.maxOfOrNull { it.monthSpendPaise } ?: 0L).coerceAtLeast(1)
            Group {
                lines.forEachIndexed { i, line ->
                    AccountRow(line, state, zone, top, onOpenAccount, onCheckBalance) {
                        editing = line.mine ?: MyAccount(
                            id = if (line.kind == AccountKind.CASH) MyAccounts.CASH_ID else "a" + System.currentTimeMillis(),
                            name = line.name, kind = line.kind.name, bank = line.bank, last4 = line.last4,
                        )
                    }
                    if (i < lines.lastIndex) {
                        HorizontalDivider(Modifier.padding(start = 64.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
        item {
            Text(
                "Balances, card limits and dues come from your bank SMS, each with its date. Figures more than 3 days old are marked. " +
                    "Check balance opens your phone app with your bank's balance number (from the bank's own website), or your SMS app if you typed a number. Call from the phone number the bank has; the balance SMS that comes back is read here.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 32.dp),
            )
        }
        item { Spacer(Modifier.height(32.dp)) }
    }
    editing?.let { a ->
        AccountEditor(
            initial = a,
            canRemove = state.mine.accounts.any { it.id == a.id },
            onSave = { onSaveAccount(it); editing = null },
            onRemove = { onRemoveAccount(a.id); editing = null },
            onDismiss = { editing = null },
        )
    }
}

private val dayMonth = java.time.format.DateTimeFormatter.ofPattern("d MMM", java.util.Locale.ENGLISH)

@Composable
private fun AccountRow(
    line: AccountLine,
    state: AccountsState,
    zone: ZoneId,
    top: Long,
    onOpenAccount: (String) -> Unit,
    onCheckBalance: (String, String) -> Unit,
    onEdit: () -> Unit,
) {
    val now = System.currentTimeMillis()
    fun asOf(millis: Long): String = "SMS " + shortDate(millis, zone) + if (now - millis > 3 * 86_400_000L) " · may be old" else ""
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BankBadge(line.bank, line.kind)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(line.name, maxLines = 1)
                Text(
                    line.kind.label + (line.mine?.owner?.takeIf { it != com.inbakumar.finance.core.wealth.Owner.YOU }?.let { " · " + it.label.lowercase() } ?: ""),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // V8 (1.1): the main number is what is there (balance, or a card's available credit), not
            // what was spent; spending gets its own labelled line below.
            val main = line.last4?.let { state.balances[it] }?.let { if (line.kind == AccountKind.CARD) it.availableLimitPaise else it.balancePaise }
            main?.let { Text(rupeesWhole(it), style = MaterialTheme.typography.titleSmall) }
        }
        Column(Modifier.padding(start = 48.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            line.summary?.let { s ->
                if (s.monthSpendPaise > 0) {
                    Fact("Spent this month " + rupeesWhole(s.monthSpendPaise), muted = true)
                    ShareBar(s.monthSpendPaise.toFloat() / top, bankColor(line.bank).copy(alpha = 0.7f))
                }
            }
            val b = line.last4?.let { state.balances[it] }
            when (line.kind) {
                AccountKind.CARD -> {
                    if (b?.availableLimitPaise != null) Fact("Available credit " + rupeesWhole(b.availableLimitPaise) + " · " + asOf(b.atMillis))
                    line.mine?.limitPaise?.let { Fact("Card limit " + rupeesWhole(it)) }
                    // 1.2.0 card bullet: how much of the limit is used, the tick at 30%, the level lenders like.
                    val limit = line.mine?.limitPaise
                    val avail = b?.availableLimitPaise
                    if (limit != null && limit > 0 && avail != null && avail <= limit) {
                        val used = limit - avail
                        val pct = (used * 100 / limit).toInt()
                        BulletBar(
                            used, limit * 30 / 100, over = pct > 30,
                            description = "Used $pct% of the card limit; the tick is 30%",
                            modifier = Modifier.padding(top = 2.dp),
                        )
                        Fact("Used $pct% of the limit" + if (pct > 30) ", above the 30% lenders like" else "", muted = pct <= 30)
                    }
                    line.last4?.let { state.cardBills[it] }?.let { bill ->
                        val due = java.time.LocalDate.ofEpochDay(bill.nextDueEpochDay)
                        val today = java.time.LocalDate.now(zone).toEpochDay()
                        val paid = bill.lastPaidAtMillis != null && bill.nextDueEpochDay - today > 5
                        Fact(
                            if (paid) "Paid · next due " + dayMonth.format(due)
                            else "Due " + (bill.amountPaise?.let { rupeesWhole(it) + " " } ?: "") + "by " + dayMonth.format(due),
                            strong = !paid,
                        )
                    }
                }
                AccountKind.CASH, AccountKind.WALLET -> {
                    val held = line.mine?.let { state.inHand[it.id] }
                    if (held != null) {
                        Fact(
                            rupeesWhole(held) + " in hand" + (line.mine?.openingAtMillis?.let { " · counted " + shortDate(it, zone) } ?: "") +
                                if (line.kind == AccountKind.CASH) ", then ATM and cash spends" else "",
                        )
                    } else Fact("Tap Set up to count your " + if (line.kind == AccountKind.CASH) "cash" else "wallet")
                }
                else -> if (b?.balancePaise != null) Fact("Available " + rupeesWhole(b.balancePaise) + " · " + asOf(b.atMillis))
            }
            line.summary?.let { s -> Fact("${s.count} transactions · last ${shortDate(s.lastMillis, zone)}", muted = true) }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val to = line.mine?.balanceSmsTo
                // P1 (1.1): the bank's own balance line when Don typed none; a missed call opens the dialer.
                val known = if (line.kind == AccountKind.SAVINGS || line.kind == AccountKind.CURRENT) {
                    com.inbakumar.finance.core.accounts.BalanceLines.forBank(line.bank)
                } else null
                if (!to.isNullOrBlank()) {
                    TextButton(onClick = { onCheckBalance(to, line.mine?.balanceSmsText.orEmpty()) }) { Text(tr("Check balance")) }
                } else if (known != null) {
                    TextButton(onClick = { onCheckBalance("tel:" + known.missedCall, "") }) { Text(tr("Check balance")) }
                }
                TextButton(onClick = onEdit) { Text(if (line.mine == null) "Set up" else "Edit") }
                line.last4?.let { l4 -> TextButton(onClick = { onOpenAccount(l4) }) { Text(tr("Spends")) } }
            }
        }
    }
}

@Composable
private fun Fact(text: String, strong: Boolean = false, muted: Boolean = false) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = when {
            strong -> aagaaru.outflow
            muted -> MaterialTheme.colorScheme.onSurfaceVariant
            else -> MaterialTheme.colorScheme.primary
        },
    )
}

/** ₹ text to paise, or null when empty or not a number. */
private fun paiseOf(text: String): Long? =
    text.trim().replace(",", "").ifEmpty { null }?.toBigDecimalOrNull()?.movePointRight(2)?.toLong()

private fun rupeesText(paise: Long?): String =
    paise?.let { java.math.BigDecimal.valueOf(it).movePointLeft(2).stripTrailingZeros().toPlainString() }.orEmpty()

/** #115 to #117: add or change an account. Only Don's own words and figures; nothing leaves the phone. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountEditor(
    initial: MyAccount,
    canRemove: Boolean,
    onSave: (MyAccount) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(initial.name) }
    var kind by remember { mutableStateOf(initial.accountKind) }
    var bank by remember { mutableStateOf(initial.bank.orEmpty()) }
    var last4 by remember { mutableStateOf(initial.last4.orEmpty()) }
    var limit by remember { mutableStateOf(rupeesText(initial.limitPaise)) }
    var dueDay by remember { mutableStateOf(initial.dueDay?.toString().orEmpty()) }
    var opening by remember { mutableStateOf(rupeesText(initial.openingPaise)) }
    var smsTo by remember { mutableStateOf(initial.balanceSmsTo.orEmpty()) }
    var smsText by remember { mutableStateOf(initial.balanceSmsText.orEmpty()) }
    var owner by remember { mutableStateOf(initial.owner) }
    // 1.1 (P8): a loan's SMS shows 3 digits (XX817), so 3 or 4 digits both save.
    val ok = name.isNotBlank() && (last4.isEmpty() || last4.length in 3..4)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (canRemove) "Edit account" else "Add account") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it.take(30) }, label = { Text(tr("Name")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Type", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AccountKind.entries.forEach { k ->
                        FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(k.label) })
                    }
                }
                if (kind != AccountKind.CASH) {
                    OutlinedTextField(bank, { bank = it.take(30) }, label = { Text(tr("Bank or company")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        last4, { last4 = it.filter(Char::isDigit).take(4) }, label = { Text("Last 3 or 4 digits (optional)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (kind == AccountKind.CARD) {
                    OutlinedTextField(
                        limit, { limit = it.take(12) }, label = { Text("Card limit, ₹ (optional)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        dueDay, { dueDay = it.filter(Char::isDigit).take(2) }, label = { Text("Due day of the month (optional)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (kind == AccountKind.CASH || kind == AccountKind.WALLET) {
                    OutlinedTextField(
                        opening, { opening = it.take(12) }, label = { Text("Amount you have now, ₹") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(),
                    )
                    if (kind == AccountKind.CASH) {
                        Text(
                            "From now, ATM withdrawals add to it and spends paid in cash take from it.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (kind != AccountKind.CASH && kind != AccountKind.WALLET) {
                    Text("Balance SMS (optional)", style = MaterialTheme.typography.labelLarge)
                    Text(
                        "Copy the number and words from your bank's own website. Aagaaru only types them into your SMS app; you press Send.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        smsTo, { smsTo = it.filter { c -> c.isDigit() || c == '+' }.take(15) }, label = { Text("Send to number") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(smsText, { smsText = it.take(40) }, label = { Text("Message words") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                if (kind != AccountKind.CASH) {
                    // P19 (1.2.0): whose account, for net worth by owner.
                    Text("Whose account", style = MaterialTheme.typography.labelLarge)
                    OwnerChips(owner) { owner = it }
                }
                if (canRemove) {
                    TextButton(onClick = onRemove) { Text("Remove this account", color = aagaaru.outflow) }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = ok, onClick = {
                val isCash = kind == AccountKind.CASH || kind == AccountKind.WALLET
                val newOpening = if (isCash) paiseOf(opening) else null
                onSave(
                    initial.copy(
                        name = name.trim(),
                        kind = kind.name,
                        bank = if (kind == AccountKind.CASH) "Cash" else bank.trim().ifEmpty { null },
                        last4 = last4.ifEmpty { null },
                        limitPaise = if (kind == AccountKind.CARD) paiseOf(limit) else null,
                        dueDay = if (kind == AccountKind.CARD) dueDay.toIntOrNull()?.takeIf { it in 1..31 } else null,
                        openingPaise = newOpening,
                        openingAtMillis = if (newOpening == null) null
                        else if (newOpening == initial.openingPaise) initial.openingAtMillis ?: System.currentTimeMillis()
                        else System.currentTimeMillis(),
                        balanceSmsTo = smsTo.ifEmpty { null },
                        balanceSmsText = smsText.trim().ifEmpty { null },
                        owner = if (kind == AccountKind.CASH) com.inbakumar.finance.core.wealth.Owner.YOU else owner,
                    ),
                )
            }) { Text(tr("Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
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
            // #112: the score is plain rules; Don can read every one of them.
            var how by remember { mutableStateOf(false) }
            TextButton(onClick = { how = !how }) { Text(if (how) "Hide how the score works" else "How the score works") }
            if (how) {
                com.inbakumar.finance.core.accounts.PocketCredit.RULES.forEach {
                    Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
