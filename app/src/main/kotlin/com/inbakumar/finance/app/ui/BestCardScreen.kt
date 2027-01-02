package com.inbakumar.finance.app.ui

import androidx.compose.foundation.background
import com.inbakumar.finance.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.inbakumar.finance.core.rewards.BestCard
import com.inbakumar.finance.core.rewards.CardPick
import com.inbakumar.finance.core.rewards.Place
import java.util.Locale

/**
 * Best card to use: pick where you're paying (or type the shop) and the amount, and see your
 * cards ranked by what the rewards are worth. Advice only; Aagaaru never pays.
 */
@Composable
fun BestCardScreen(
    state: BestCardState,
    onPlace: (Place) -> Unit,
    onAmount: (Long) -> Unit,
    onShop: (String) -> Unit,
    modifier: Modifier = Modifier,
    onPickRules: () -> Unit = {},
    onLink: (cardId: String, last4: String?, statementDay: Int?) -> Unit = { _, _, _ -> },
    onSearchCards: (String) -> List<com.inbakumar.finance.core.rewards.CardRules> = { emptyList() },
    onAddCatalogueCard: (String) -> Unit = {},
    onAddOwnCard: (String, Double) -> Unit = { _, _ -> },
    onRemoveCard: (String) -> Unit = {},
    catalogueNames: Map<String, String> = emptyMap(),
    /** 1.4.0: points, card value, last month's better card and the cheat sheet (C6, C7, G6, G10 to G13). */
    insights: com.inbakumar.finance.app.data.FinanceRepository.CardInsights? = null,
    onLoadInsights: () -> Unit = {},
) {
    androidx.compose.runtime.LaunchedEffect(Unit) { onLoadInsights() }
    var amountText by rememberSaveable { mutableStateOf(state.amountRupees.toString()) }
    var linking by rememberSaveable { mutableStateOf<String?>(null) }
    LazyColumn(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("best-card"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { LargeTitle(stringResource(R.string.nav_best_card)) }
        item {
            Group {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = state.shop,
                        onValueChange = { onShop(it.take(40)) },
                        label = { Text("Shop name (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { v ->
                            amountText = v.filter(Char::isDigit).take(8)
                            amountText.toLongOrNull()?.takeIf { it > 0 }?.let(onAmount)
                        },
                        label = { Text(tr("Amount in rupees")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        item { SectionLabel(stringResource(R.string.label_where_paying)) }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(BestCard.places, key = { it.id }) { p ->
                    FilterChip(selected = p == state.place, onClick = { onPlace(p) }, label = { Text(p.label) })
                }
            }
        }
        item { SectionLabel(stringResource(R.string.label_my_cards)) }
        item { MyCardsGroup(state.myCards, catalogueNames, onSearchCards, onAddCatalogueCard, onAddOwnCard, onRemoveCard) }
        item { SectionLabel("Your cards for ${state.place.label.lowercase(Locale.ENGLISH)}") }
        when {
            state.needsRules -> item {
                Group {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Add your cards", style = MaterialTheme.typography.titleSmall)
                        Text(
                            state.error ?: "Type your card's name under My cards, or pick a card rules file. Both stay only on this phone.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        androidx.compose.material3.OutlinedButton(onClick = onPickRules) { Text(tr("Choose card rules file")) }
                    }
                }
            }
            state.error != null -> item { Group { GroupRow(state.error, "", divider = false) } }
            state.picks.isEmpty() -> item { Group { GroupRow("Working out your cards…", "", divider = false) } }
            else -> item {
                val top = state.picks.maxOf { it.valuePaise }.coerceAtLeast(1)
                Group {
                    state.picks.forEachIndexed { i, pick ->
                        PickRow(i, pick, state.amountRupees, top)
                        if (i < state.picks.lastIndex) HorizontalDivider(Modifier.padding(start = 64.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
        if (state.picks.isNotEmpty()) {
            item { SectionLabel(stringResource(R.string.label_cards_this_cycle)) }
            item {
                val cards = state.picks.map { it.card }.sortedBy { it.name }
                Group {
                    cards.forEachIndexed { i, card ->
                        CardCycleRow(card, state.links[card.id], state.progress[card.id]) { linking = card.id }
                        if (i < cards.lastIndex) HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
        item {
            Text(
                "Estimates from each bank's public reward pages, read ${state.rulesDate.ifEmpty { "18 Dec 2026" }}. " +
                    "Linked cards count this cycle's spends, so caps and milestones are in; unlinked cards assume no cap is used. " +
                    "Cards marked \"not confirmed\" wait on your exact card variant. Check your statement for the real figure.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp),
            )
        }
        insights?.let { ins -> cardInsightItems(ins) }
        item { Spacer(Modifier.height(32.dp)) }
    }
    linking?.let { id ->
        val card = state.picks.firstOrNull { it.card.id == id }?.card
        if (card != null) {
            LinkCardDialog(
                cardName = card.name,
                current = state.links[id],
                digits = state.accountDigits,
                onSave = { last4, day -> linking = null; onLink(id, last4, day) },
                onDismiss = { linking = null },
            )
        }
    }
}

@Composable
private fun PickRow(index: Int, pick: CardPick, amountRupees: Long, topPaise: Long) {
    val best = index == 0 && pick.valuePaise > 0
    val tint = if (best) aagaaru.gold else MaterialTheme.colorScheme.primary
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        IconTile(if (best) Icons.Rounded.EmojiEvents else Icons.Rounded.CreditCard, tint)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(pick.card.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(
                    if (pick.valuePaise > 0) rupees(pick.valuePaise) else "₹0",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (best) aagaaru.good else MaterialTheme.colorScheme.onSurface,
                )
            }
            ShareBar(pick.valuePaise.toFloat() / topPaise, if (best) aagaaru.good else MaterialTheme.colorScheme.primary.copy(alpha = 0.6f))
            Text(
                pickNote(pick, amountRupees),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (pick.capped) {
                Text("This cycle's cap is used up, so this payment earns less", style = MaterialTheme.typography.bodySmall, color = aagaaru.warn)
            }
            if (pick.milestoneUnits > 0) {
                Text("This payment reaches a milestone bonus", style = MaterialTheme.typography.bodySmall, color = aagaaru.good)
            }
            if (!pick.card.variantConfirmed) {
                Text("Rules not confirmed: not recommended until you confirm this card's variant", style = MaterialTheme.typography.bodySmall, color = aagaaru.warn)
            } else if (pick.unsure) {
                Text("Point value not confirmed", style = MaterialTheme.typography.bodySmall, color = aagaaru.warn)
            }
        }
    }
}

/** One plain line on what the figure means for this card. */
fun pickNote(pick: CardPick, amountRupees: Long): String = when {
    pick.milestoneOnly -> pick.card.milestones.firstOrNull()?.let { "Earns on monthly spend: ${it.description} at ₹%,d".format(Locale.ENGLISH, it.spendRupees) }
        ?: "Earns on monthly spend totals"
    pick.excluded -> "This kind of payment earns nothing on this card"
    pick.valuePaise <= 0 -> "No reward for this payment"
    else -> {
        val pct = pick.valuePaise / (amountRupees.coerceAtLeast(1) * 100.0) * 100
        String.format(Locale.ENGLISH, "About %.1f%% back, as %s", pct, pick.card.unitName)
    }
}

/**
 * My cards (#90, A8): type a card's name and pick it from the list, or add it by hand under Other
 * with a simple % back. Rewards for listed cards come from the bank's public page, with its date.
 */
@Composable
private fun MyCardsGroup(
    mine: com.inbakumar.finance.core.rewards.MyCards,
    names: Map<String, String>,
    onSearch: (String) -> List<com.inbakumar.finance.core.rewards.CardRules>,
    onAdd: (String) -> Unit,
    onAddOwn: (String, Double) -> Unit,
    onRemove: (String) -> Unit,
) {
    var typed by rememberSaveable { mutableStateOf("") }
    var percent by rememberSaveable { mutableStateOf("") }
    var other by rememberSaveable { mutableStateOf(false) }
    Group {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            mine.catalogue.forEach { id ->
                MyCardRow(names[id] ?: id, "From the bank's public page") { onRemove(id) }
            }
            mine.own.forEach { c ->
                MyCardRow(c.name, "${c.percentBack}% back, typed by you") { onRemove(c.name) }
            }
            OutlinedTextField(
                value = typed,
                onValueChange = { typed = it.take(40); other = false },
                label = { Text(tr("Add a card: type its name")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("card-search"),
            )
            if (typed.isNotBlank() && !other) {
                val hits = onSearch(typed).filter { it.id !in mine.catalogue }
                hits.forEach { c ->
                    Row(
                        Modifier.heightIn(min = Space.minTouch).fillMaxWidth().clickable { onAdd(c.id); typed = "" }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.Icon(Icons.Rounded.CreditCard, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(c.issuer, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Row(
                    Modifier.heightIn(min = Space.minTouch).fillMaxWidth().clickable { other = true }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Other: add \"${typed.trim()}\" by hand", color = MaterialTheme.colorScheme.primary)
                }
            }
            if (other) {
                OutlinedTextField(
                    value = percent,
                    onValueChange = { v -> percent = v.filter { it.isDigit() || it == '.' }.take(5) },
                    label = { Text(tr("% back on most spends")) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                val p = percent.toDoubleOrNull()
                androidx.compose.material3.Button(
                    onClick = { onAddOwn(typed, p ?: 0.0); typed = ""; percent = ""; other = false },
                    enabled = typed.isNotBlank() && p != null && p in 0.0..50.0,
                ) { Text(tr("Add card")) }
            }
            Text(
                "Listed cards use the bank's public page on the date shown in each card's details. Your variant may differ: check its terms.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MyCardRow(name: String, detail: String, onRemove: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        androidx.compose.material3.TextButton(onClick = onRemove) { Text(tr("Remove")) }
    }
}

/** 1.4.0: what the statements and the rules say about Don's cards, most urgent first. */
private fun androidx.compose.foundation.lazy.LazyListScope.cardInsightItems(ins: com.inbakumar.finance.app.data.FinanceRepository.CardInsights) {
    val day = java.time.format.DateTimeFormatter.ofPattern("d MMM")
    if (ins.toAct.isNotEmpty()) {
        item { SectionLabel("To raise with the bank") }
        item {
            Group {
                ins.toAct.forEachIndexed { i, (s, f) ->
                    GroupRow(f.title, rupees(f.amountPaise), subtitle = (s.cardName ?: "Card ending ${s.last4}") + ". Import shows the message to send.", divider = i < ins.toAct.lastIndex)
                }
            }
        }
    }
    val withPoints = ins.points.filter { it.points?.closing != null }
    if (withPoints.isNotEmpty()) {
        item { SectionLabel("Points") }
        item {
            Group {
                withPoints.forEachIndexed { i, s ->
                    val p = s.points!!
                    GroupRow(
                        s.cardName ?: "Card ending ${s.last4}",
                        "%,d".format(p.closing) + (s.pointValuePaise?.let { " · " + rupees(it) } ?: ""),
                        subtitle = listOfNotNull(
                            s.statementDate?.let { "From the statement of " + day.format(it) },
                            p.expiring?.takeIf { it > 0 }?.let { e -> "%,d expire".format(e) + (p.expiringOn?.let { " on " + day.format(it) } ?: "") },
                        ).joinToString(" · "),
                        divider = i < withPoints.lastIndex,
                    )
                }
            }
        }
    }
    ins.lookBack?.takeIf { it.missedPaise > 0 }?.let { lb ->
        item { SectionLabel("Last month: a better card") }
        item {
            Group {
                GroupRow("Rewards you could have had", rupees(lb.missedPaise), subtitle = "Using the best of your cards for each spend")
                lb.byPlace.take(5).forEachIndexed { i, m ->
                    GroupRow(m.label, rupees(m.missedPaise), subtitle = "Use ${m.bestCard} · ${m.count} spend${if (m.count == 1) "" else "s"}", divider = i < minOf(4, lb.byPlace.lastIndex))
                }
            }
        }
    }
    if (ins.values.isNotEmpty()) {
        item { SectionLabel("Is each card worth it?") }
        item {
            Group {
                ins.values.forEachIndexed { i, v ->
                    val verdict = when (v.verdict) {
                        com.inbakumar.finance.core.cards.CardChecks.Verdict.KEEP -> "Keep"
                        com.inbakumar.finance.core.cards.CardChecks.Verdict.REVIEW -> "Review"
                        com.inbakumar.finance.core.cards.CardChecks.Verdict.CLOSE -> "Close"
                    }
                    GroupRow(v.card.name, verdict, subtitle = v.why, divider = i < ins.values.lastIndex)
                }
            }
        }
    }
    if (ins.cheatSheet.isNotEmpty()) {
        item { SectionLabel("Which card where") }
        item {
            Group {
                ins.cheatSheet.forEachIndexed { i, (place, card) -> GroupRow(place, "", subtitle = card, divider = i < ins.cheatSheet.lastIndex) }
            }
        }
    }
    ins.lookBack?.noCardEarns?.takeIf { it.isNotEmpty() }?.let { none ->
        item { SectionLabel("Earns on no card") }
        item { Group { GroupRow(none.joinToString(", "), "", subtitle = "Pay these the cheapest way; no card gives rewards on them", divider = false) } }
    }
}
