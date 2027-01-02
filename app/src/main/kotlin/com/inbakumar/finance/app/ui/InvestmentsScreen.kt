package com.inbakumar.finance.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.inbakumar.finance.app.data.FinanceRepository
import com.inbakumar.finance.core.wealth.AssetClass
import com.inbakumar.finance.core.wealth.Holding
import com.inbakumar.finance.core.wealth.HoldingKind
import com.inbakumar.finance.core.wealth.Investments
import com.inbakumar.finance.core.wealth.Owner
import com.inbakumar.finance.core.wealth.Targets
import com.inbakumar.finance.core.wealth.Zone
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** P16 (1.2.0): what the Investments screen shows. */
data class InvestState(val loading: Boolean = true, val view: FinanceRepository.InvestView? = null, val error: String? = null)

/** What the Investments screen can ask the view model to do. */
data class InvestActions(
    val onSaveHolding: (Holding) -> Unit = {},
    val onRemoveHolding: (String) -> Unit = {},
    val onSaveTargets: (Targets?) -> Unit = {},
)

private val monthShort = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)

/**
 * P16, P19, P20 (1.2.0): investments in one place. First what needs Don (a missed SIP, a stock past a
 * line, a mix off target, an old price), then how the money is doing, then the detail.
 */
@Composable
fun InvestmentsScreen(state: InvestState, actions: InvestActions, modifier: Modifier = Modifier) {
    var holding by remember { mutableStateOf<Holding?>(null) }
    var targets by remember { mutableStateOf(false) }
    val today = LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")).toEpochDay()
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).verticalScroll(rememberScrollState()).testTag("investments")) {
        LargeTitle("Investments")
        state.error?.let { Group { GroupRow(it, "", divider = false) } }
        val v = state.view
        if (v == null) {
            if (state.loading) Text("Working it out…", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }

        // What needs Don, nearest first; nothing here means nothing to do.
        val needs = buildList {
            v.sips.filter { it.missed }.forEach { add("${it.name}: this month's ${rupeesWhole(it.amountPaise)} didn't go (usually the ${it.day})") }
            v.holdings.filter { it.zone == Zone.BUY }.forEach { add("${it.h.name} is below your buy line") }
            v.holdings.filter { it.zone == Zone.PAUSE }.forEach { add("${it.h.name} is above your pause line: hold off adding") }
            v.holdings.filter { it.overweight }.forEach { add("${it.h.name} is over its share of your stocks") }
            v.drift.filter { kotlin.math.abs(it.value) >= 5 }.forEach { (c, d) -> add("${c.label} is ${kotlin.math.abs(d)} points ${if (d > 0) "above" else "below"} your target") }
            val stale = v.holdings.count { it.h.kind.priced && it.h.units > 0 && (it.price == null || today - it.price.epochDay > Investments.STALE_DAYS) }
            if (stale > 0) add("$stale holdings have no price from the last ${Investments.STALE_DAYS} days, so they show their last known value")
        }
        if (needs.isNotEmpty()) {
            SectionLabel("Needs you")
            Group { needs.forEachIndexed { i, n -> GroupRow(n, "", divider = i < needs.lastIndex) } }
        }

        SectionLabel("How it's doing")
        Group {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Worth today", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(rupeesWhole(v.valuePaise), style = MaterialTheme.typography.headlineMedium)
                if (v.costPaise > 0) {
                    val gain = v.valuePaise - v.costPaise
                    val pct = gain * 1000 / v.costPaise
                    Text(
                        "Put in ${rupeesWhole(v.costPaise)} · " + (if (gain >= 0) "up " else "down ") + rupeesWhole(kotlin.math.abs(gain)) +
                            String.format(Locale.ENGLISH, " (%.1f%%)", kotlin.math.abs(pct) / 10.0),
                        color = if (gain >= 0) aagaaru.good else aagaaru.outflow, style = MaterialTheme.typography.bodyMedium,
                    )
                }
                val days = v.days.takeLast(180)
                if (days.size >= 3) {
                    ChartHeadline("Worth against put in, since " + wealthDay(days.first().epochDay), Modifier.padding(top = 12.dp))
                    ValueVsInvested(
                        days.map { it.valuePaise }, days.map { it.costPaise },
                        "Worth ${rupeesWhole(days.last().valuePaise)} against ${rupeesWhole(days.last().costPaise)} put in",
                    )
                    Text("Solid line: worth. Dashed line: put in.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                // 1.4.0: drawdown, how far the worth fell from its highest point, after a few weeks of prices.
                if (days.size >= 20) {
                    val dd = com.inbakumar.finance.core.insights.Drawdown.of(days.map { it.valuePaise })
                    val worst = dd.minOrNull() ?: 0
                    val now = dd.last()
                    ChartHeadline(
                        if (worst == 0) "Never below its high since " + wealthDay(days.first().epochDay)
                        else "At worst ${-worst}% below its high; now " + (if (now == 0) "at a new high" else "${-now}% below"),
                        Modifier.padding(top = 12.dp),
                    )
                    Sparkline(dd.map { it.toLong() }, aagaaru.outflow, "Fall from the high, lowest ${-worst}%")
                }
            }
        }

        // C4 (P19): the mix against Don's targets.
        SectionLabel("Your mix")
        Group {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (v.percents.values.sum() > 0) AllocationBar(v.percents, v.targets)
                Text(
                    if (v.targets?.valid == true) "Ticks show where your targets end. Bank balances count as cash; a home is left out of the mix."
                    else "Set a target mix to see how far you are from it. Bank balances count as cash; a home is left out.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            GroupRow(if (v.targets?.valid == true) "Change target mix" else "Set a target mix", "›", divider = v.owners.size > 1, onClick = { targets = true })
            if (v.owners.values.count { it > 0 } > 1) {
                Column(Modifier.padding(16.dp)) {
                    ChartHeadline("Whose it is")
                    val colors = listOf(MaterialTheme.colorScheme.primary, aagaaru.categories[2 % aagaaru.categories.size], aagaaru.categories[4 % aagaaru.categories.size])
                    val parts = Owner.entries.mapIndexed { i, o -> Segment(o.label, v.owners[o] ?: 0L, colors[i]) }
                    SegmentBar(parts, "Whose it is: " + parts.filter { it.paise > 0 }.joinToString { "${it.label} ${rupeesWhole(it.paise)}" })
                }
            }
        }

        // P16: monthly investments: when the next ones go, and how much went each month.
        if (v.sips.isNotEmpty() || v.byMonth.any { it.second > 0 }) {
            SectionLabel("Monthly investments")
            Group {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (v.sips.isNotEmpty()) {
                        ChartHeadline("Next 30 days")
                        TimelineStrip(v.sips.map { TimelineMark((it.nextEpochDay - today).toInt(), it.name, it.missed) })
                    }
                    if (v.byMonth.any { it.second > 0 }) {
                        ChartHeadline("This month ${rupeesWhole(v.investedThisMonthPaise)}", Modifier.padding(top = 4.dp))
                        MonthBars(v.byMonth.map { monthShort.format(it.first) to it.second }, "Invested by month: " + v.byMonth.joinToString { monthShort.format(it.first) + " " + rupeesWhole(it.second) })
                    }
                }
                v.sips.forEachIndexed { i, s ->
                    GroupRow(
                        s.name, rupeesWhole(s.amountPaise),
                        subtitle = (if (s.missed) "Didn't go this month · " else "") + "usually the ${s.day} · next " + wealthDay(s.nextEpochDay),
                        divider = i < v.sips.lastIndex,
                    )
                }
            }
        }

        SectionLabel("Holdings")
        Group {
            v.holdings.forEach { r ->
                val h = r.h
                val priceText = when {
                    !h.kind.priced -> if (h.valuePaise != null) "value as of " + wealthDay(h.asOfEpochDay) else "at what you put in"
                    r.price == null -> "no price yet"
                    today - r.price.epochDay > Investments.STALE_DAYS -> "price of " + wealthDay(r.price.epochDay) + ", not updated since"
                    else -> "price " + rupees(r.price.pricePaise)
                }
                GroupRow(
                    h.name, rupeesWhole(r.valuePaise),
                    subtitle = listOfNotNull(
                        h.kind.label,
                        if (h.units > 0) String.format(Locale.ENGLISH, "%.3f units", h.units).replace(Regex("""\.?0+ units"""), " units") else null,
                        priceText,
                        r.zone?.label,
                        if (h.owner != Owner.YOU) h.owner.label.lowercase() else null,
                    ).joinToString(" · "),
                    onClick = { holding = h },
                )
                // C8 (P20): the price against the plan's lines.
                if (r.price != null && (h.buyBelowPaise != null || h.pauseAbovePaise != null)) {
                    PriceBand(
                        r.price.pricePaise, h.buyBelowPaise, h.pauseAbovePaise,
                        "${h.name}: price ${rupees(r.price.pricePaise)}" + (h.buyBelowPaise?.let { ", buy below ${rupees(it)}" } ?: "") + (h.pauseAbovePaise?.let { ", pause above ${rupees(it)}" } ?: ""),
                        Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                    )
                }
            }
            GroupRow(
                "Add a fund, stock or scheme", "+",
                subtitle = if (v.holdings.isEmpty()) "Units from allotment emails are added on their own once your morning file brings them" else null,
                divider = false,
                onClick = { holding = Holding(java.util.UUID.randomUUID().toString(), "", HoldingKind.EQUITY_FUND, asOfEpochDay = today) },
            )
        }

        // P19: a home at what was paid beside its value today.
        if (v.homes.isNotEmpty()) {
            SectionLabel("Homes")
            Group {
                v.homes.forEachIndexed { i, a ->
                    GroupRow(
                        a.name, rupeesWhole(a.valuePaise),
                        subtitle = (a.costPaise?.let { c -> "paid ${rupeesWhole(c)} · " + (if (a.valuePaise >= c) "up " else "down ") + rupeesWhole(kotlin.math.abs(a.valuePaise - c)) } ?: "what you paid isn't noted") +
                            " · value as of " + wealthDay(a.asOfEpochDay),
                        divider = i < v.homes.lastIndex,
                    )
                }
            }
        }
        Text(
            "Units and prices come from your morning file; Aagaaru never goes online. It gives advice only and never buys or sells.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        Spacer(Modifier.height(24.dp))
    }

    holding?.let { h ->
        HoldingDialog(h, isNew = state.view?.holdings?.none { it.h.id == h.id } ?: true,
            onSave = { actions.onSaveHolding(it); holding = null }, onRemove = { actions.onRemoveHolding(h.id); holding = null }, onDismiss = { holding = null })
    }
    if (targets) TargetsDialog(state.view?.targets, onSave = { actions.onSaveTargets(it); targets = false }, onDismiss = { targets = false })
}

@Composable
private fun HoldingDialog(h: Holding, isNew: Boolean, onSave: (Holding) -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(h.name) }
    var kind by remember { mutableStateOf(h.kind) }
    var code by remember { mutableStateOf(h.code.orEmpty()) }
    var units by remember { mutableStateOf(if (h.units > 0) java.math.BigDecimal.valueOf(h.units).stripTrailingZeros().toPlainString() else "") }
    var cost by remember { mutableStateOf(if (h.costPaise > 0) wealthRupeesText(h.costPaise) else "") }
    var value by remember { mutableStateOf(h.valuePaise?.let { wealthRupeesText(it) }.orEmpty()) }
    var buy by remember { mutableStateOf(h.buyBelowPaise?.let { wealthRupeesText(it) }.orEmpty()) }
    var pause by remember { mutableStateOf(h.pauseAbovePaise?.let { wealthRupeesText(it) }.orEmpty()) }
    var share by remember { mutableStateOf(h.targetPercent?.toString().orEmpty()) }
    var owner by remember { mutableStateOf(h.owner) }
    val u = units.replace(",", "").toDoubleOrNull()?.takeIf { it >= 0 && it < 1e9 } ?: 0.0
    val stock = kind == HoldingKind.STOCK || kind == HoldingKind.ETF
    val buyP = wealthPaise(buy).takeIf { it > 0 }
    val pauseP = wealthPaise(pause).takeIf { it > 0 }
    val linesOk = buyP == null || pauseP == null || buyP < pauseP
    val ok = name.isNotBlank() && (u > 0 || wealthPaise(cost) > 0 || wealthPaise(value) > 0) && linesOk
    WealthEditDialog(if (isNew) "Add an investment" else "Change ${h.name}", ok, isNew, onSave = {
        onSave(
            h.copy(
                name = name.trim().take(40), kind = kind,
                code = code.trim().take(20).ifBlank { null }?.takeIf { kind.priced },
                units = u, costPaise = wealthPaise(cost), owner = owner,
                valuePaise = if (kind.priced) null else wealthPaise(value).takeIf { it > 0 },
                asOfEpochDay = if (!kind.priced && wealthPaise(value) != (h.valuePaise ?: 0L)) LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")).toEpochDay() else h.asOfEpochDay,
                buyBelowPaise = if (stock) buyP else null, pauseAbovePaise = if (stock) pauseP else null,
                targetPercent = if (stock) share.toIntOrNull()?.takeIf { it in 1..100 } else null,
            ),
        )
    }, onRemove = onRemove, onDismiss = onDismiss) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            HoldingKind.entries.forEach { k -> FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(k.label) }) }
        }
        WealthField("Name", name, { name = it })
        if (kind.priced) {
            WealthField(if (stock) "Stock symbol, as NSE shows it" else "Scheme code (optional)", code, { code = it.take(20) })
            WealthField("Units you hold", units, { v -> units = v.filter { it.isDigit() || it == '.' || it == ',' }.take(14) }, number = true)
        }
        WealthField("What you put in, in rupees", cost, { v -> cost = v.filter { it.isDigit() || it == '.' || it == ',' } }, number = true)
        if (!kind.priced) WealthField("Value today, from its statement", value, { v -> value = v.filter { it.isDigit() || it == '.' || it == ',' } }, number = true)
        if (stock) {
            // P20: Don's plan for the stock. Aagaaru only says where the price is; it never trades.
            WealthField("Buy below, per share (optional)", buy, { v -> buy = v.filter { it.isDigit() || it == '.' || it == ',' } }, number = true)
            WealthField("Pause above, per share (optional)", pause, { v -> pause = v.filter { it.isDigit() || it == '.' || it == ',' } }, number = true)
            if (!linesOk) Text("The buy line has to be below the pause line.", color = aagaaru.outflow, style = MaterialTheme.typography.bodySmall)
            WealthField("Its share of your stocks, in % (optional)", share, { v -> share = v.filter { it.isDigit() }.take(3) }, number = true)
        }
        OwnerChips(owner) { owner = it }
        Text(
            if (kind.priced) "The symbol or code lets the morning file's prices find this. Units from allotment emails are added on their own."
            else "This has no daily price; update the value from its statement now and then.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TargetsDialog(t: Targets?, onSave: (Targets?) -> Unit, onDismiss: () -> Unit) {
    var equity by remember { mutableStateOf(t?.equity?.toString() ?: "60") }
    var debt by remember { mutableStateOf(t?.debt?.toString() ?: "25") }
    var gold by remember { mutableStateOf(t?.gold?.toString() ?: "10") }
    var cash by remember { mutableStateOf(t?.cash?.toString() ?: "5") }
    val next = Targets(equity.toIntOrNull() ?: -1, debt.toIntOrNull() ?: -1, gold.toIntOrNull() ?: -1, cash.toIntOrNull() ?: -1)
    WealthEditDialog("Target mix", next.valid, isNew = t == null, onSave = { onSave(next) }, onRemove = { onSave(null) }, onDismiss = onDismiss) {
        listOf(
            Triple(AssetClass.EQUITY, equity) { s: String -> equity = s },
            Triple(AssetClass.DEBT, debt) { s: String -> debt = s },
            Triple(AssetClass.GOLD, gold) { s: String -> gold = s },
            Triple(AssetClass.CASH, cash) { s: String -> cash = s },
        ).forEach { (c, text, set) -> WealthField("${c.label}, in %", text, { v -> set(v.filter { it.isDigit() }.take(3)) }, number = true) }
        val sum = listOf(equity, debt, gold, cash).sumOf { it.toIntOrNull() ?: 0 }
        Text(
            if (sum == 100) "Adds up to 100%." else "Adds up to $sum%; it has to be 100%.",
            color = if (sum == 100) aagaaru.good else aagaaru.outflow, style = MaterialTheme.typography.bodySmall,
        )
        Text("The starting numbers are only an example; pick what fits your plan.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
