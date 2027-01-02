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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.inbakumar.finance.app.data.SmsSeenEntity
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
    onTeach: (SmsSeenEntity, Int, Long, Boolean, String?, String) -> Unit = { _, _, _, _, _, _ -> },
) {
    var teaching by remember { mutableStateOf<SmsSeenEntity?>(null) }
    teaching?.let { row ->
        TeachSmsSheet(row, onSave = { i, paise, moneyIn, shop, kind -> onTeach(row, i, paise, moneyIn, shop, kind); teaching = null }, onDismiss = { teaching = null })
    }
    LazyColumn(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { LargeTitle(stringResource(R.string.nav_sms)) }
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
            state.reread?.let { r ->
                item {
                    Group {
                        GroupRow("Read again with newer rules", longDate(r.atMillis, zone))
                        GroupRow("Brought back as spends or money", r.added.toString())
                        GroupRow("Brought back to check below", r.toCheck.toString(), divider = false)
                    }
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
            item { SectionLabel(stringResource(R.string.label_not_understood)) }
            if (state.notUnderstood.isEmpty()) {
                item { Group { GroupRow("Every bank SMS with an amount was read.", "", divider = false) } }
            } else {
                item {
                    Text(
                        "These bank SMS mention money but Aagaaru couldn't read them, so nothing was added. " +
                            "Use Teach me on a message to show Aagaaru how to read it.",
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
                                Row {
                                    TextButton(onClick = { teaching = s }) { Text(tr("Teach me")) }
                                    TextButton(onClick = { onDismiss(s.smsId) }) { Text(tr("Dismiss")) }
                                }
                            }
                            if (i < state.notUnderstood.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
        // E3 (1.1.1): what was skipped on purpose, and why, so nothing vanishes without a word.
        if (state.canRead && state.skipped.isNotEmpty()) {
            item { SectionLabel("Skipped on purpose") }
            item {
                Group {
                    state.skipped.take(15).forEachIndexed { i, s ->
                        GroupRow(
                            s.bank ?: "Bank", longDate(s.receivedMillis, zone),
                            subtitle = skipReason(s.maskedText), divider = i < minOf(state.skipped.size, 15) - 1,
                        )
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
                Button(onClick = onTurnOn) { Text(tr("Turn on")) }
                TextButton(onClick = onOpenSettings) { Text(tr("Phone settings")) }
            }
        }
    }
}

/**
 * Teach me this SMS (A5): pick which amount is the money, which way it went and, if you like, the
 * shop. Aagaaru adds this one and reads the next message worded the same way.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TeachSmsSheet(
    row: SmsSeenEntity,
    onSave: (amountIndex: Int, amountPaise: Long, moneyIn: Boolean, shop: String?, kind: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val text = row.maskedText.orEmpty()
    val amounts = remember(text) { com.inbakumar.finance.core.sms.TaughtSms.amounts(text) }
    var picked by remember { mutableStateOf(0) }
    var amount by remember { mutableStateOf(amounts.firstOrNull()?.let { rupeesPlain(it.paise) } ?: "") }
    val taught = com.inbakumar.finance.core.sms.TaughtSms
    // What the message is (#127, #128): a spend, money in, a card bill due, or not money at all.
    var what by remember { mutableStateOf(if (looksLikeBill(text)) "bill" else "spent") }
    val moneyIn = what == "in"
    val kind = when (what) { "bill" -> taught.BILL; "not" -> taught.NOT_MONEY; else -> taught.MONEY }
    var shop by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 32.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Teach me this SMS", style = MaterialTheme.typography.titleLarge)
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("What is this message?", style = MaterialTheme.typography.titleSmall)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = what == "spent", onClick = { what = "spent" }, label = { Text(tr("I spent it")) })
                FilterChip(selected = what == "in", onClick = { what = "in" }, label = { Text(tr("Money came in")) })
                FilterChip(selected = what == "bill", onClick = { what = "bill" }, label = { Text(tr("Bill due")) })
                FilterChip(selected = what == "not", onClick = { what = "not" }, label = { Text(tr("Not money")) })
            }
            if (amounts.isNotEmpty() && kind != taught.NOT_MONEY) {
                Text(if (kind == taught.BILL) "Which amount is the total due?" else "Which amount is the money?", style = MaterialTheme.typography.titleSmall)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    amounts.forEachIndexed { i, a ->
                        FilterChip(
                            selected = picked == i,
                            onClick = { picked = i; amount = rupeesPlain(a.paise) },
                            label = { Text(a.text) },
                        )
                    }
                }
            }
            if (kind != taught.NOT_MONEY) OutlinedTextField(
                value = amount,
                onValueChange = { v -> amount = v.filter { it.isDigit() || it == '.' } },
                label = { Text(tr("Amount in rupees")) },
                singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            if (kind == taught.MONEY) OutlinedTextField(
                value = shop,
                onValueChange = { shop = it.take(40) },
                label = { Text("Shop or person (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            val paise = amount.toBigDecimalOrNull()?.movePointRight(2)?.toLong() ?: 0L
            Button(
                onClick = { onSave(picked, paise, moneyIn, shop, kind) },
                enabled = paise > 0 || kind == taught.NOT_MONEY,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    when (kind) {
                        taught.BILL -> "Save as card bill and remember"
                        taught.NOT_MONEY -> "Skip messages like this"
                        else -> "Add and remember"
                    },
                )
            }
            Text(
                when (kind) {
                    taught.BILL -> "Becomes this card's bill reminder with its due date. It is never counted as a spend."
                    taught.NOT_MONEY -> "Nothing is added. Messages worded like this are skipped from now on."
                    else -> "The wording is kept on this phone, without the numbers, so the next message like this is read too."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A message that reads like a card bill due: Teach me starts on "Bill due" for it. */
private fun looksLikeBill(text: String): Boolean {
    val t = text.lowercase()
    return Regex("""\bdue\b""").containsMatchIn(t) && Regex("""\bcard\b""").containsMatchIn(t) &&
        !Regex("""\b(spent|debited|paid|received|credited)\b""").containsMatchIn(t)
}

private fun rupeesPlain(paise: Long): String =
    java.math.BigDecimal.valueOf(paise).movePointLeft(2).stripTrailingZeros().toPlainString()

/** E3: a skipped SMS's reason in plain words. */
private fun skipReason(code: String?): String = when (code) {
    null -> "Not a money message"
    "bill" -> "A bill, kept on Bills"
    "no amount" -> "No amount in it"
    "no transaction words" -> "An amount, but no money moved (an alert or limit)"
    "zero amount" -> "An amount of zero"
    else -> code.replaceFirstChar { it.uppercase() }
}
