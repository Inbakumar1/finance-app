package com.inbakumar.finance.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.inbakumar.finance.app.R
import com.inbakumar.finance.app.data.Dashboard
import com.inbakumar.finance.core.wealth.Asset
import com.inbakumar.finance.core.wealth.AssetKind
import com.inbakumar.finance.core.wealth.Loan
import com.inbakumar.finance.core.wealth.Owed
import com.inbakumar.finance.core.wealth.Owner
import com.inbakumar.finance.core.wealth.LoanMath
import com.inbakumar.finance.core.wealth.Policy
import com.inbakumar.finance.core.wealth.PolicyKind
import com.inbakumar.finance.core.wealth.Wealth
import com.inbakumar.finance.core.wealth.nextRenewal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 0.15.0: the Net worth screen: what Don owns and owes, typed in by him (F11, F12, F15). */
data class WealthState(
    val loading: Boolean = true, val wealth: Wealth = Wealth(), val dashboard: Dashboard? = null, val error: String? = null,
    /** 1.4.0: goals, freedom number, tax room, loan and insurance checks. */
    val plans: com.inbakumar.finance.app.data.FinanceRepository.PlansView? = null,
)

/** What the Net worth screen can ask the view model to do. */
data class WealthActions(
    val onSaveAsset: (Asset) -> Unit = {},
    val onRemoveAsset: (String) -> Unit = {},
    val onSaveLoan: (Loan) -> Unit = {},
    val onRemoveLoan: (String) -> Unit = {},
    val onSavePolicy: (Policy) -> Unit = {},
    val onRemovePolicy: (String) -> Unit = {},
    val onSavingsTarget: (target: Int, warn: Int) -> Unit = { _, _ -> },
    /** S4 (1.1.1): today's 22K gold rate per gram, typed by Don. */
    val onGoldRate: (rate22Paise: Long) -> Unit = {},
    /** P22 (1.2.0): money owed back to Don. */
    val onSaveOwed: (Owed) -> Unit = {},
    val onRemoveOwed: (String) -> Unit = {},
    val onOwedArrived: (String) -> Unit = {},
    val onOwedNotArrived: (String) -> Unit = {},
    /** P16 (1.2.0): opens the Investments screen. */
    val onInvestments: () -> Unit = {},
    /** 1.4.0 (P17, P21) */
    val onSaveGoal: (com.inbakumar.finance.core.wealth.Goal) -> Unit = {},
    val onRemoveGoal: (String) -> Unit = {},
    val onFreedomYear: (Int?) -> Unit = {},
)

private val dayFormat = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
private val typedDay = DateTimeFormatter.ofPattern("d-M-yyyy", Locale.ENGLISH)

private fun parseDay(text: String): LocalDate? = runCatching { LocalDate.parse(text.trim().replace('/', '-').replace('.', '-'), typedDay) }.getOrNull()
private fun paiseOf(text: String): Long = text.replace(",", "").trim().toBigDecimalOrNull()?.movePointRight(2)?.toLong() ?: 0L
private fun rupeesText(paise: Long): String = java.math.BigDecimal.valueOf(paise).movePointLeft(2).stripTrailingZeros().toPlainString()
private fun newId() = java.util.UUID.randomUUID().toString()

@Composable
fun WealthScreen(state: WealthState, actions: WealthActions, modifier: Modifier = Modifier) {
    var asset by remember { mutableStateOf<Asset?>(null) }
    var typingRate by remember { mutableStateOf(false) }
    var loan by remember { mutableStateOf<Loan?>(null) }
    var policy by remember { mutableStateOf<Policy?>(null) }
    var target by remember { mutableStateOf(false) }
    var owed by remember { mutableStateOf<Owed?>(null) }
    var goal by remember { mutableStateOf<com.inbakumar.finance.core.wealth.Goal?>(null) }
    var freedomYear by remember { mutableStateOf(false) }
    val today = LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"))
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).verticalScroll(rememberScrollState()).testTag("wealth")) {
        LargeTitle(stringResource(R.string.nav_wealth))
        state.error?.let { Group { GroupRow(it, "", divider = false) } }
        state.dashboard?.let { d ->
            val n = d.netWorth
            Group {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tr("Net worth"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text((if (n.totalPaise < 0) "−" else "") + rupeesWhole(kotlin.math.abs(n.totalPaise)), style = MaterialTheme.typography.headlineMedium)
                    // P3 (1.1): own against owe, then what the owning is made of, then how it moved.
                    OwnOweBars(n.bankPaise + n.assetsPaise + n.investmentsPaise + n.owedPaise, n.cardDuesPaise + n.loansPaise, Modifier.padding(top = 8.dp))
                    val palette = aagaaru.categories
                    // P16, P22 (1.2.0): investments and money owed back are part of what Don owns.
                    val parts = listOf(Segment("Bank", n.bankPaise, palette[0]), Segment("Investments", n.investmentsPaise, palette[1 % palette.size])) +
                        n.assetsByKind.entries.sortedByDescending { it.value }.mapIndexed { i, (k, v) ->
                            Segment(if (k == AssetKind.GOLD) "Gold" else k.label, v, if (k == AssetKind.GOLD) aagaaru.gold else palette[(i + 2) % palette.size])
                        } + listOf(Segment("Owed to you", n.owedPaise, MaterialTheme.colorScheme.outline))
                    if (parts.count { it.paise > 0 } > 1) {
                        ChartHeadline("What you own", Modifier.padding(top = 12.dp))
                        SegmentBar(parts, "What you own: " + parts.filter { it.paise > 0 }.joinToString { "${it.label} ${rupeesWhole(it.paise)}" })
                    }
                    val days = d.netWorthDays.takeLast(90)
                    if (days.size >= 3) {
                        val change = days.last().second - days.first().second
                        val since = dayFormat.format(LocalDate.ofEpochDay(days.first().first))
                        ChartHeadline(
                            (if (change >= 0) "Up " else "Down ") + rupeesWhole(kotlin.math.abs(change)) + " since $since",
                            Modifier.padding(top = 12.dp),
                        )
                        Sparkline(
                            days.map { it.second }, if (change >= 0) aagaaru.good else aagaaru.outflow,
                            "Net worth from $since to today, " + (if (change >= 0) "up " else "down ") + rupeesWhole(kotlin.math.abs(change)),
                        )
                    }
                }
                n.emergencyMonths(d.averageMonthSpendPaise)?.let { months ->
                    val goldShare = if (n.emergencyPaise > 0) (n.emergencyGoldPaise * 100 / n.emergencyPaise) else 0
                    GroupRow(
                        "Emergency fund",
                        String.format(Locale.ENGLISH, "%.1f months", months),
                        subtitle = "${rupeesWhole(n.emergencyPaise)} at your usual monthly spend; $goldShare% of it is gold",
                    )
                }
                GroupRow("Savings target", "${d.savingsTargetPercent}% · warn below ${d.savingsWarnPercent}%", divider = false, onClick = { target = true })
            }
            Text(
                "Bank figures are the newest balances your bank SMS gave. Gold and other assets count once, as you typed them.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        // P16 (1.2.0): funds, stocks, PF and schemes have their own screen.
        SectionLabel("Investments")
        Group {
            val inv = state.dashboard?.netWorth?.investmentsPaise ?: 0L
            GroupRow(
                "Investments", if (inv > 0) rupeesWhole(inv) else "Open",
                subtitle = if (state.wealth.holdings.isEmpty()) "Funds, stocks, PF and schemes, with your plan for each" else "${state.wealth.holdings.size} holdings · value against invested, mix and SIPs",
                divider = false, onClick = actions.onInvestments,
            )
        }

        SectionLabel("Things you own")
        Group {
            val rates = state.dashboard?.goldRates
            state.wealth.assets.forEachIndexed { i, a ->
                // P2 (1.1): gold by weight follows the day's rate from the morning file.
                val value = com.inbakumar.finance.core.wealth.GoldValue.of(a, rates)
                val sub = if (a.byWeight) {
                    val g = java.math.BigDecimal.valueOf(a.grams!!).stripTrailingZeros().toPlainString()
                    "$g g · ${a.karat}K · " + when {
                        rates == null -> "waiting for the day's rate"
                        rates.isStale(today.toEpochDay()) -> "rate of " + dayFormat.format(LocalDate.ofEpochDay(rates.epochDay)) + ", not updated since"
                        else -> "today's rate " + rupeesWhole(rates.perGram(a.karat!!)) + "/g"
                    }
                } else a.kind.label + " · as of " + dayFormat.format(LocalDate.ofEpochDay(a.asOfEpochDay))
                GroupRow(
                    a.name, rupeesWhole(value),
                    subtitle = sub + (if (a.emergency) " · emergency fund" else "") + (if (a.owner != Owner.YOU) " · " + a.owner.label.lowercase() else "") +
                        (a.costPaise?.let { " · paid " + rupeesWhole(it) } ?: ""),
                    onClick = { asset = a },
                )
            }
            // S4 (1.1.1): with gold by weight and no fresh rate from the morning file, Don can type one.
            if (state.wealth.assets.any { it.byWeight } && (rates == null || rates.isStale(today.toEpochDay()))) {
                GroupRow("Type today's gold rate", "Type", subtitle = "22K, for one gram, from your jeweller", onClick = { typingRate = true })
            }
            GroupRow("Add gold, deposit, PF or other", "+", divider = false, onClick = { asset = Asset(newId(), "", AssetKind.GOLD, 0, today.toEpochDay()) })
        }

        // P22 (1.2.0): money Don lent or paid for others; it comes off on its own when it arrives.
        SectionLabel("Money owed to you")
        Group {
            val open = state.wealth.owed.filter { it.open }.sortedBy { it.createdEpochDay }
            val arrived = state.wealth.owed.filter { !it.open && it.receivedEpochDay!! >= today.toEpochDay() - 30 }
            open.forEach { o ->
                val late = o.expectedEpochDay?.let { it < today.toEpochDay() } == true
                GroupRow(
                    o.what, rupeesWhole(o.amountPaise),
                    subtitle = listOfNotNull(o.fromWhom, "since " + dayFormat.format(LocalDate.ofEpochDay(o.createdEpochDay)),
                        o.expectedEpochDay?.let { (if (late) "was due " else "due ") + dayFormat.format(LocalDate.ofEpochDay(it)) }).joinToString(" · "),
                    onClick = { owed = o },
                )
            }
            arrived.forEach { o ->
                GroupRow(
                    o.what, "Arrived",
                    subtitle = "Came in on " + dayFormat.format(LocalDate.ofEpochDay(o.receivedEpochDay!!)) + (if (o.receivedKey != null) ". Not this money? Tap to undo." else ""),
                    onClick = { actions.onOwedNotArrived(o.id) },
                )
            }
            GroupRow("Add money someone owes you", "+", subtitle = if (open.isEmpty()) "It comes off on its own when the money arrives" else null, divider = false,
                onClick = { owed = Owed(newId(), "", 0, createdEpochDay = today.toEpochDay()) })
        }

        state.plans?.let { p -> PlanSections(p, state.wealth, onGoal = { goal = it }, onNewGoal = {
            goal = com.inbakumar.finance.core.wealth.Goal(newId(), "", 0, today.plusYears(3).toEpochDay())
        }, onFreedom = { freedomYear = true }) }

        SectionLabel("Loans")
        Group {
            state.wealth.loans.forEach { l ->
                val s = LoanMath.status(l, today)
                GroupRow(
                    l.name, rupeesWhole(s.outstandingPaise) + " left",
                    subtitle = "${s.monthsLeft} EMIs left · interest paid ${rupeesWhole(s.interestPaidPaise)} · ends ${dayFormat.format(s.payoffDate)}",
                    onClick = { loan = l },
                )
                // 1.4.0: what is left to pay, from the first EMI to the last, so the way down is seen.
                if (l.months in 2..600 && l.principalPaise > 0) {
                    val points = (0..l.months step maxOf(1, l.months / 40)).map { LoanMath.outstandingAfter(l, it) }
                    Sparkline(points, aagaaru.good, "${l.name}: left to pay from ${rupeesWhole(l.principalPaise)} down to nothing", Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
                }
            }
            // P23 (1.4.0): what prepaying saves, against the loan's rate.
            state.plans?.loans?.forEach { a ->
                GroupRow(
                    "Prepay ${rupeesWhole(a.prepayPaise)} on ${a.loan.name}", "saves " + rupeesWhole(a.savedPaise),
                    subtitle = "${a.monthsSooner} EMIs sooner. ${a.note}",
                )
            }
            GroupRow("Add a loan", "+", divider = false, onClick = { loan = Loan(newId(), "", 0, 0.0, 0, today.toEpochDay(), 12) })
        }

        SectionLabel("Insurance")
        Group {
            state.wealth.policies.forEach { p ->
                GroupRow(
                    p.name, "renews " + dayFormat.format(p.nextRenewal(today)),
                    subtitle = p.kind.label + " · cover " + rupeesWhole(p.coverPaise) + " · premium " + rupeesWhole(p.premiumPaise) +
                        (if (p.fromEmployer) " · from your employer, ends with the job" else "") +
                        (if (!p.nomineeNoted) " · nominee not noted" else "") + (if (p.decided) " · decided" else " · not decided yet"),
                    onClick = { policy = p },
                )
            }
            // G17 (1.4.0): cover against two common rules.
            state.plans?.cover?.forEach { c ->
                GroupRow(
                    (if (c.short) "Low " else "Enough ") + c.kind.label.lowercase(Locale.ENGLISH) + " cover",
                    rupeesWhole(c.havePaise) + " of " + rupeesWhole(c.suggestPaise),
                    subtitle = c.note,
                )
            }
            GroupRow("Add a policy", "+", divider = false, onClick = { policy = Policy(newId(), "", PolicyKind.HEALTH, 0, 12, today.toEpochDay(), 0) })
        }
        Spacer(Modifier.height(24.dp))
    }

    if (typingRate) {
        var text by remember { mutableStateOf("") }
        val paise = paiseOf(text)
        EditDialog("Today's 22K gold rate", paise in 100_000..10_000_000_00L, isNew = true, onSave = { actions.onGoldRate(paise); typingRate = false }, onRemove = {}, onDismiss = { typingRate = false }) {
            Field("Rupees for one gram of 22K", text, { v -> text = v.filter { it.isDigit() || it == '.' }.take(9) }, number = true)
        }
    }
    asset?.let { a -> AssetDialog(a, state.dashboard?.goldRates, isNew = state.wealth.assets.none { it.id == a.id }, onSave = { actions.onSaveAsset(it); asset = null }, onRemove = { actions.onRemoveAsset(a.id); asset = null }, onDismiss = { asset = null }) }
    loan?.let { l -> LoanDialog(l, isNew = state.wealth.loans.none { it.id == l.id }, onSave = { actions.onSaveLoan(it); loan = null }, onRemove = { actions.onRemoveLoan(l.id); loan = null }, onDismiss = { loan = null }) }
    policy?.let { p -> PolicyDialog(p, isNew = state.wealth.policies.none { it.id == p.id }, onSave = { actions.onSavePolicy(it); policy = null }, onRemove = { actions.onRemovePolicy(p.id); policy = null }, onDismiss = { policy = null }) }
    owed?.let { o -> OwedDialog(o, isNew = state.wealth.owed.none { it.id == o.id }, onSave = { actions.onSaveOwed(it); owed = null },
        onArrived = { actions.onOwedArrived(o.id); owed = null }, onRemove = { actions.onRemoveOwed(o.id); owed = null }, onDismiss = { owed = null }) }
    goal?.let { g ->
        GoalDialog(g, state.plans?.linkable.orEmpty(), isNew = state.wealth.goals.none { it.id == g.id },
            onSave = { actions.onSaveGoal(it); goal = null }, onRemove = { actions.onRemoveGoal(g.id); goal = null }, onDismiss = { goal = null })
    }
    if (freedomYear) {
        var text by remember { mutableStateOf(state.wealth.freedom.byYear?.toString() ?: "") }
        val y = text.toIntOrNull()
        EditDialog("Year to be free to stop working", y == null || y in today.year..today.year + 60, isNew = state.wealth.freedom.byYear == null,
            onSave = { actions.onFreedomYear(y); freedomYear = false }, onRemove = { actions.onFreedomYear(null); freedomYear = false }, onDismiss = { freedomYear = false }) {
            Field("Year, such as ${today.year + 10}", text, { v -> text = v.filter(Char::isDigit).take(4) }, number = true)
        }
    }
    if (target) state.dashboard?.let { d -> TargetDialog(d.savingsTargetPercent, d.savingsWarnPercent, onSave = { t, w -> actions.onSavingsTarget(t, w); target = false }, onDismiss = { target = false }) }
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit, number: Boolean = false) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true,
        keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Decimal) else KeyboardOptions.Default,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun SwitchRow(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = on, onCheckedChange = onChange)
    }
}

@Composable
private fun EditDialog(title: String, canSave: Boolean, isNew: Boolean, onSave: () -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() } },
        confirmButton = { TextButton(onClick = onSave, enabled = canSave) { Text(tr("Save")) } },
        dismissButton = {
            Row {
                if (!isNew) TextButton(onClick = onRemove) { Text(tr("Remove"), color = aagaaru.outflow) }
                TextButton(onClick = onDismiss) { Text(tr("Cancel")) }
            }
        },
    )
}

@Composable
private fun AssetDialog(
    a: Asset,
    rates: com.inbakumar.finance.core.wealth.GoldRates?,
    isNew: Boolean,
    onSave: (Asset) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(a.name) }
    var kind by remember { mutableStateOf(a.kind) }
    var value by remember { mutableStateOf(if (a.valuePaise > 0) rupeesText(a.valuePaise) else "") }
    var emergency by remember { mutableStateOf(a.emergency) }
    var owner by remember { mutableStateOf(a.owner) }
    var cost by remember { mutableStateOf(a.costPaise?.let { rupeesText(it) }.orEmpty()) }
    // P2 (1.1): gold by grams and karat; its value then follows the day's rate.
    var grams by remember { mutableStateOf(a.grams?.let { java.math.BigDecimal.valueOf(it).stripTrailingZeros().toPlainString() }.orEmpty()) }
    var karat by remember { mutableStateOf(a.karat ?: 22) }
    val g = grams.replace(",", ".").toDoubleOrNull()?.takeIf { it > 0 && it < 100_000 }
    val byWeight = kind == AssetKind.GOLD && g != null
    val weighed = if (byWeight && rates != null) Math.round(g!! * rates.perGram(karat)) else null
    val ok = name.isNotBlank() && (byWeight || paiseOf(value) > 0)
    EditDialog(if (isNew) "Add something you own" else "Change ${a.name}", ok, isNew, onSave = {
        onSave(
            a.copy(
                name = name.trim().take(40), kind = kind,
                // With grams, the value kept is the last one worked out, shown until a rate comes.
                valuePaise = weighed ?: if (byWeight) a.valuePaise else paiseOf(value),
                emergency = emergency,
                asOfEpochDay = LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")).toEpochDay(),
                grams = if (byWeight) g else null,
                karat = if (byWeight) karat else null,
                owner = owner,
                costPaise = if (kind == AssetKind.PROPERTY) paiseOf(cost).takeIf { it > 0 } else null,
            ),
        )
    }, onRemove = onRemove, onDismiss = onDismiss) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AssetKind.entries.forEach { k -> FilterChip(selected = kind == k, onClick = { kind = k; if (k == AssetKind.GOLD) emergency = true }, label = { Text(k.label) }) }
        }
        Field("Name", name, { name = it })
        if (kind == AssetKind.GOLD) {
            Field("Weight in grams", grams, { v -> grams = v.filter { it.isDigit() || it == '.' || it == ',' }.take(9) }, number = true)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(24, 22, 18).forEach { k -> FilterChip(selected = karat == k, onClick = { karat = k }, label = { Text("${k}K") }) }
            }
            Text(
                when {
                    !byWeight -> "Give the weight and the value follows the day's gold rate, or type the value below."
                    rates == null -> "The value comes once the morning file brings the day's gold rate."
                    else -> "Worth ${rupeesWhole(weighed!!)} at the rate of " + dayFormat.format(LocalDate.ofEpochDay(rates.epochDay)) + "."
                },
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!byWeight) Field("Value today in rupees", value, { v -> value = v.filter { it.isDigit() || it == '.' || it == ',' } }, number = true)
        // P19 (1.2.0): a home at cost beside its value today; whose it is.
        if (kind == AssetKind.PROPERTY) Field("What you paid, in rupees (optional)", cost, { v -> cost = v.filter { it.isDigit() || it == '.' || it == ',' } }, number = true)
        OwnerChips(owner) { owner = it }
        SwitchRow("Part of my emergency fund", emergency) { emergency = it }
    }
}

/** P19 (1.2.0): You, Partner or Joint. */
@Composable
internal fun OwnerChips(owner: Owner, onPick: (Owner) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Owner.entries.forEach { o -> FilterChip(selected = owner == o, onClick = { onPick(o) }, label = { Text(o.label) }) }
    }
}

@Composable
private fun OwedDialog(o: Owed, isNew: Boolean, onSave: (Owed) -> Unit, onArrived: () -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    var what by remember { mutableStateOf(o.what) }
    var amount by remember { mutableStateOf(if (o.amountPaise > 0) rupeesText(o.amountPaise) else "") }
    var who by remember { mutableStateOf(o.fromWhom.orEmpty()) }
    var due by remember { mutableStateOf(o.expectedEpochDay?.let { typedDay.format(LocalDate.ofEpochDay(it)) }.orEmpty()) }
    val dueDay = if (due.isBlank()) null else parseDay(due)
    val ok = what.isNotBlank() && paiseOf(amount) > 0 && (due.isBlank() || dueDay != null)
    EditDialog(if (isNew) "Money someone owes you" else "Change ${o.what}", ok, isNew, onSave = {
        onSave(o.copy(what = what.trim().take(40), amountPaise = paiseOf(amount), fromWhom = who.trim().take(40).ifBlank { null }, expectedEpochDay = dueDay?.toEpochDay()))
    }, onRemove = onRemove, onDismiss = onDismiss) {
        Field("What for", what, { what = it })
        Field("Amount in rupees", amount, { v -> amount = v.filter { it.isDigit() || it == '.' || it == ',' } }, number = true)
        Field("Who pays it back (optional)", who, { who = it })
        Field("Expected by, as 15-1-2027 (optional)", due, { due = it.take(10) })
        Text(
            "When money in of about this amount arrives after today, Aagaaru takes it off this list on its own. A name here helps it pick the right payment.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!isNew) TextButton(onClick = onArrived) { Text(tr("It has arrived")) }
    }
}

// 1.2.0: shared with the Investments screen.
@Composable
internal fun WealthEditDialog(title: String, canSave: Boolean, isNew: Boolean, onSave: () -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit, content: @Composable () -> Unit) =
    EditDialog(title, canSave, isNew, onSave, onRemove, onDismiss, content)

@Composable
internal fun WealthField(label: String, value: String, onChange: (String) -> Unit, number: Boolean = false) = Field(label, value, onChange, number)

internal fun wealthPaise(text: String): Long = paiseOf(text)
internal fun wealthRupeesText(paise: Long): String = rupeesText(paise)
internal fun wealthDay(epochDay: Long): String = dayFormat.format(LocalDate.ofEpochDay(epochDay))

@Composable
private fun LoanDialog(l: Loan, isNew: Boolean, onSave: (Loan) -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(l.name) }
    var principal by remember { mutableStateOf(if (l.principalPaise > 0) rupeesText(l.principalPaise) else "") }
    var rate by remember { mutableStateOf(if (l.annualRatePercent > 0) l.annualRatePercent.toString() else "") }
    var emi by remember { mutableStateOf(if (l.emiPaise > 0) rupeesText(l.emiPaise) else "") }
    var first by remember { mutableStateOf(typedDay.format(LocalDate.ofEpochDay(l.firstEmiEpochDay))) }
    var months by remember { mutableStateOf(l.months.toString()) }
    val firstDay = parseDay(first)
    val ok = name.isNotBlank() && paiseOf(principal) > 0 && paiseOf(emi) > 0 && firstDay != null && (months.toIntOrNull() ?: 0) in 1..480 && (rate.toDoubleOrNull() ?: -1.0) in 0.0..60.0
    EditDialog(if (isNew) "Add a loan" else "Change ${l.name}", ok, isNew, onSave = {
        onSave(l.copy(name = name.trim().take(40), principalPaise = paiseOf(principal), annualRatePercent = rate.toDouble(), emiPaise = paiseOf(emi), firstEmiEpochDay = firstDay!!.toEpochDay(), months = months.toInt()))
    }, onRemove = onRemove, onDismiss = onDismiss) {
        Field("Name", name, { name = it })
        Field("Amount borrowed in rupees", principal, { v -> principal = v.filter { it.isDigit() || it == '.' || it == ',' } }, number = true)
        Field("Interest rate a year, %", rate, { v -> rate = v.filter { it.isDigit() || it == '.' } }, number = true)
        Field("EMI in rupees", emi, { v -> emi = v.filter { it.isDigit() || it == '.' || it == ',' } }, number = true)
        Field("First EMI date (day-month-year)", first, { first = it })
        Field("Number of EMIs", months, { v -> months = v.filter { it.isDigit() } }, number = true)
    }
}

@Composable
private fun PolicyDialog(p: Policy, isNew: Boolean, onSave: (Policy) -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(p.name) }
    var kind by remember { mutableStateOf(p.kind) }
    var premium by remember { mutableStateOf(if (p.premiumPaise > 0) rupeesText(p.premiumPaise) else "") }
    var every by remember { mutableStateOf(p.everyMonths.toString()) }
    var renewal by remember { mutableStateOf(typedDay.format(LocalDate.ofEpochDay(p.renewalEpochDay))) }
    var cover by remember { mutableStateOf(if (p.coverPaise > 0) rupeesText(p.coverPaise) else "") }
    var nominee by remember { mutableStateOf(p.nomineeNoted) }
    var decided by remember { mutableStateOf(p.decided) }
    var employer by remember { mutableStateOf(p.fromEmployer) }
    val renewalDay = parseDay(renewal)
    val ok = name.isNotBlank() && renewalDay != null && (every.toIntOrNull() ?: 0) in 1..120
    EditDialog(if (isNew) "Add a policy" else "Change ${p.name}", ok, isNew, onSave = {
        onSave(p.copy(name = name.trim().take(40), kind = kind, premiumPaise = paiseOf(premium), everyMonths = every.toInt(), renewalEpochDay = renewalDay!!.toEpochDay(), coverPaise = paiseOf(cover), nomineeNoted = nominee, decided = decided, fromEmployer = employer))
    }, onRemove = onRemove, onDismiss = onDismiss) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PolicyKind.entries.forEach { k -> FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(k.label) }) }
        }
        Field("Name", name, { name = it })
        Field("Cover in rupees", cover, { v -> cover = v.filter { it.isDigit() || it == '.' || it == ',' } }, number = true)
        Field("Premium in rupees", premium, { v -> premium = v.filter { it.isDigit() || it == '.' || it == ',' } }, number = true)
        Field("Months between premiums", every, { v -> every = v.filter { it.isDigit() } }, number = true)
        Field("Next renewal date (day-month-year)", renewal, { renewal = it })
        SwitchRow("Nominee noted", nominee) { nominee = it }
        SwitchRow("From my employer (ends with the job)", employer) { employer = it }
        SwitchRow("Decided: I confirmed this cover is my choice", decided) { decided = it }
    }
}

@Composable
private fun TargetDialog(target: Int, warn: Int, onSave: (Int, Int) -> Unit, onDismiss: () -> Unit) {
    var t by remember { mutableStateOf(target.toString()) }
    var w by remember { mutableStateOf(warn.toString()) }
    val tt = t.toIntOrNull()
    val ww = w.toIntOrNull()
    EditDialog("Savings rate", tt != null && ww != null && tt in 0..90 && ww in -50..90 && ww <= tt, isNew = true, onSave = { onSave(tt!!, ww!!) }, onRemove = {}, onDismiss = onDismiss) {
        Text("The share of money in that you keep each month. Home shows this month's figure against these.", style = MaterialTheme.typography.bodySmall)
        Field("Target, %", t, { v -> t = v.filter { it.isDigit() } }, number = true)
        Field("Warn below, %", w, { v -> w = v.filter { it.isDigit() || it == '-' } }, number = true)
    }
}

/** 1.4.0: goals, the freedom number and this year's tax-saving room. */
@Composable
private fun PlanSections(
    p: com.inbakumar.finance.app.data.FinanceRepository.PlansView,
    w: Wealth,
    onGoal: (com.inbakumar.finance.core.wealth.Goal) -> Unit,
    onNewGoal: () -> Unit,
    onFreedom: () -> Unit,
) {
    SectionLabel("Goals")
    Group {
        p.goals.forEach { g ->
            GroupRow(
                g.goal.name, "${g.percent}%",
                subtitle = "${rupeesWhole(g.savedPaise)} of ${rupeesWhole(g.goal.targetPaise)} · by ${dayFormat.format(LocalDate.ofEpochDay(g.goal.byEpochDay))}" +
                    when {
                        g.monthlyNeededPaise == 0L -> " · on track"
                        g.onTrack -> " · put aside ${rupeesWhole(g.monthlyNeededPaise)} a month; you invest enough"
                        else -> " · put aside ${rupeesWhole(g.monthlyNeededPaise)} a month"
                    },
                onClick = { onGoal(g.goal) },
            )
            ProgressBar(g.percent / 100f, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        }
        GroupRow("Add a goal", "+", subtitle = if (p.goals.isEmpty()) "A house, a child's studies, a car: link what you save for it and it fills on its own" else null, divider = false, onClick = onNewGoal)
    }
    p.freedom?.let { f ->
        SectionLabel("Free to stop working")
        Group {
            GroupRow(
                "Your freedom number", rupeesWhole(f.numberPaise),
                subtitle = "${w.freedom.yearsOfSpendToHold} years of your last 12 months' spending; you have ${f.percent}% of it invested",
            )
            ProgressBar(f.percent / 100f, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            GroupRow(
                w.freedom.byYear?.let { "By $it" } ?: "Set a year", 
                when {
                    w.freedom.byYear == null -> "+"
                    f.byYearOnTrack == true -> "on track"
                    else -> f.monthlyNeededPaise?.let { rupeesWhole(it) + " a month" } ?: ""
                },
                subtitle = (f.yearsToFreedom?.let { "At today's pace: about $it years. " } ?: "At today's pace: more than 60 years. ") +
                    (if (f.coastReached) "What you have already grows to the number by then, even with nothing more put in. " else "") +
                    "Assumes 10% growth and 6% inflation a year.",
                divider = false, onClick = onFreedom,
            )
        }
    }
    if (p.tax.isNotEmpty()) {
        SectionLabel("Tax saving this year")
        Group {
            p.tax.forEachIndexed { i, t ->
                GroupRow(
                    "${t.section} · ${t.label}", rupeesWhole(t.usedPaise) + " of " + rupeesWhole(t.limitPaise),
                    subtitle = if (t.leftPaise > 0) "${rupeesWhole(t.leftPaise)} of room left before 31 March" else "Full",
                    divider = i < p.tax.lastIndex,
                )
            }
        }
        Text(
            "For the old tax regime only; the new regime gives none of these. Counted from your savings and premiums in Aagaaru, so check with your Form 16.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun ProgressBar(fraction: Float, modifier: Modifier = Modifier) {
    androidx.compose.material3.LinearProgressIndicator(
        progress = { fraction.coerceIn(0f, 1f) }, modifier = modifier.fillMaxWidth().height(6.dp),
        color = aagaaru.good, trackColor = MaterialTheme.colorScheme.surfaceVariant,
    )
}

@Composable
private fun GoalDialog(
    g: com.inbakumar.finance.core.wealth.Goal,
    linkable: List<Pair<String, String>>,
    isNew: Boolean,
    onSave: (com.inbakumar.finance.core.wealth.Goal) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(g.name) }
    var target by remember { mutableStateOf(if (g.targetPaise > 0) rupeesText(g.targetPaise) else "") }
    var by by remember { mutableStateOf(LocalDate.ofEpochDay(g.byEpochDay).let { "${it.dayOfMonth}-${it.monthValue}-${it.year}" }) }
    var saved by remember { mutableStateOf(if (g.savedPaise > 0) rupeesText(g.savedPaise) else "") }
    var links by remember { mutableStateOf((g.holdingIds + g.assetIds).toSet()) }
    val day = parseDay(by)
    EditDialog(if (isNew) "New goal" else "Goal", name.isNotBlank() && paiseOf(target) > 0 && day != null, isNew, onSave = {
        onSave(g.copy(
            name = name.trim(), targetPaise = paiseOf(target), byEpochDay = day!!.toEpochDay(), savedPaise = paiseOf(saved),
            holdingIds = links.filter { id -> linkable.any { it.first == id } }.toList(),
            assetIds = emptyList(),
        ))
    }, onRemove = onRemove, onDismiss = onDismiss) {
        Field("Name", name, { name = it.take(40) })
        Field("Amount needed", target, { v -> target = v.filter { it.isDigit() || it == '.' }.take(12) }, number = true)
        Field("By (day-month-year)", by, { by = it.take(10) })
        Field("Saved outside Aagaaru (optional)", saved, { v -> saved = v.filter { it.isDigit() || it == '.' }.take(12) }, number = true)
        if (linkable.isNotEmpty()) {
            Text("Counts toward it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            linkable.forEach { (id, label) ->
                SwitchRow(label, id in links) { on -> links = if (on) links + id else links - id }
            }
        }
    }
}
