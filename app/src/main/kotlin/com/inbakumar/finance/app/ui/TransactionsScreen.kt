package com.inbakumar.finance.app.ui

import androidx.compose.ui.unit.sp

import androidx.compose.ui.semantics.semantics

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import com.inbakumar.finance.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.inbakumar.finance.app.data.MONEY_IN_KINDS
import com.inbakumar.finance.app.data.ORIGIN_MANUAL
import com.inbakumar.finance.app.data.SPEND_KINDS
import com.inbakumar.finance.app.data.TransactionEntity
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val timeOnly = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
private val dayAndDate = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)
private val dayHeader = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)

/** "Today, 6:04 PM", "Yesterday, 5:01 PM" or "Thu, 17 Dec". */
fun whenText(millis: Long, zone: ZoneId): String {
    val at = Instant.ofEpochMilli(millis).atZone(zone)
    val days = LocalDate.now(zone).toEpochDay() - at.toLocalDate().toEpochDay()
    return when (days) {
        0L -> "Today, " + timeOnly.format(at)
        1L -> "Yesterday, " + timeOnly.format(at)
        else -> dayAndDate.format(at)
    }
}

fun monthTitle(month: YearMonth): String = shownMonth(month).let { it.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + it.year }

/** #121: the name a spending month shows under, the calendar month holding most of its days. */
fun shownMonth(month: YearMonth): YearMonth =
    com.inbakumar.finance.core.period.FinMonth.nameMonth(month, com.inbakumar.finance.app.data.Period.startDay)

/** Money in (income, refund, cashback) shows with a plus; transfers and card payments in grey. */
@Composable
private fun amountText(t: TransactionEntity): Pair<String, Color> = when {
    // 1.1.1 (R1): a spend in another currency, waiting for its rupee value: shown in its own currency.
    t.currency != "INR" -> foreignAmount(t) to MaterialTheme.colorScheme.onSurfaceVariant
    t.kind in SPEND_KINDS -> listAmount(t.amountPaise) to MaterialTheme.colorScheme.onSurface
    // #122: money in always shows as a plus, even if an older backup saved it with a minus sign.
    t.kind in setOf("INCOME", "REFUND", "CASHBACK", "WALLET_IN") -> "+" + listAmount(kotlin.math.abs(t.amountPaise)) to aagaaru.good
    else -> listAmount(t.amountPaise) to MaterialTheme.colorScheme.onSurfaceVariant
}

/** 1.1.1 (R1): "USD 20" or "USD 20.50", never with a rupee sign. */
fun foreignAmount(t: TransactionEntity): String =
    t.currency + " " + com.inbakumar.finance.core.model.Money.format(t.amountPaise).removePrefix("₹").removeSuffix(".00")

/** V3 (1.1): lists show paise only when there are some: ₹450, but ₹449.50. The sheet keeps the exact figure. */
private fun listAmount(paise: Long): String = rupees(paise).removeSuffix(".00")

private fun accountText(t: TransactionEntity): String =
    listOfNotNull(t.bank?.trim()?.ifEmpty { null }, t.accountLast4?.let { "••$it" }).joinToString(" ")

/**
 * R12 (1.1.1): last 4 digits of Don's credit cards, set from Accounts. Null until they load, when the old
 * guess stands; once known, digits that aren't a card's are a bank account, so a UPI or account debit
 * is never called a card spend.
 */
@Volatile var knownCardDigits: Set<String>? = null

/**
 * How it was paid, from what the row already says: Cash, UPI (a UPI id or "UPI" in its text),
 * ATM, Card when a card's last 4 digits are known, Account for a bank account's digits, or nothing.
 */
fun paymentMethod(t: TransactionEntity): String? {
    val cards = knownCardDigits
    val text = listOfNotNull(t.merchant, t.note, t.rawType, t.bank).joinToString(" ").lowercase()
    return when {
        t.bank.equals("Cash", ignoreCase = true) -> "Cash"
        t.kind == "ATM" -> "ATM"
        t.bank.equals("UPI", ignoreCase = true) || "upi" in text || Regex("""\S@[a-z]""").containsMatchIn(text) -> "UPI"
        t.bank.equals("Card", ignoreCase = true) -> "Card"
        t.accountLast4 != null && t.kind in SPEND_KINDS && cards == null -> "Card"
        t.accountLast4 != null && t.kind in SPEND_KINDS && (t.accountLast4.takeLast(4) in cards.orEmpty() || "card" in text) -> "Card"
        t.accountLast4 != null && t.kind in SPEND_KINDS -> "Account"
        else -> null
    }
}

/**
 * The name a row shows (#97): the shop when there is a readable one, otherwise plain words for
 * what the entry is, never bank wording, a UPI handle or the category.
 */
fun shopTitle(t: TransactionEntity): String {
    com.inbakumar.finance.core.names.ShopName.clean(t.merchant)?.let { return it }
    val bank = t.bank?.trim()?.takeIf { it.isNotEmpty() && !it.equals("UPI", true) && !it.equals("Card", true) && !it.equals("Cash", true) }
    return when (t.kind) {
        "TRANSFER" -> if (bank != null) "Transfer, $bank" else "Transfer between your accounts"
        "INCOME" -> if (bank != null) "Money into $bank" else "Money in"
        "REFUND" -> "Refund"
        "CASHBACK" -> "Cashback"
        "CARD_PAYMENT" -> "Card bill payment"
        "ATM" -> "Cash withdrawal"
        "LOAN_EMI" -> if (bank != null) "Loan EMI, $bank" else "Loan EMI"
        "INVESTED" -> "Investment"
        else -> when (paymentMethod(t)) {
            "UPI" -> "UPI payment"
            "Card" -> "Card spend"
            "Account" -> "Bank account spend"
            "Cash" -> "Cash spend"
            else -> "Spend"
        }
    }
}

/** Settings > Fade out: transfers, card payments and other moves are dimmed in lists. */
val LocalFadeNonSpend = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * One transaction, as in the concept: category tile; shop; category, payment method and account;
 * time; amount on the right.
 */
@Composable
fun TransactionRow(
    t: TransactionEntity,
    zone: ZoneId,
    divider: Boolean,
    onClick: () -> Unit,
    regularity: com.inbakumar.finance.core.classify.Regularity? = null,
) {
    val category = categoryName(t.category)
    val (amount, color) = amountText(t)
    val faded = LocalFadeNonSpend.current && t.kind !in SPEND_KINDS && t.kind !in MONEY_IN_KINDS
    val account = listOfNotNull(t.bank?.trim()?.ifEmpty { null }?.takeUnless { it.equals(paymentMethod(t), true) }, t.accountLast4?.let { "••$it" })
        .joinToString(" ")
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 64.dp)
            .alpha(if (faded) 0.45f else 1f)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ShopBadge(t, 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            // E9: the shop name gets the whole line; the Regular or Review tag sits on the line below.
            Text(shopTitle(t), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                // #108: the account's own colour, the same as in Add and Accounts.
                if (account.isNotEmpty() || t.bank != null) {
                    BankBadge(t.bank, guessKind(t.bank, t.accountLast4), 14.dp)
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    listOfNotNull(
                        category, paymentMethod(t), account.ifEmpty { null },
                        // X6: a spend only the email file reported, with no bank SMS behind it.
                        "From email".takeIf { t.origin == com.inbakumar.finance.app.data.ORIGIN_EMAIL },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                whenText(t.timeMillis, zone),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        // UI2 (0.18.0): the tag sits under the amount: Regular, Exceptional or Review for spends, Income or
        // Refund for money in, Transfer for money moved between Don's own accounts.
        Column(Modifier.padding(start = 8.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(amount, color = color, style = MaterialTheme.typography.titleSmall)
            when {
                regularity != null -> RegularityTag(regularity)
                t.kind == "INCOME" || t.kind == "CASHBACK" -> KindTag(if (t.kind == "CASHBACK") "Cashback" else "Income", aagaaru.good)
                t.kind == "REFUND" -> KindTag("Refund", aagaaru.good)
                t.kind == "TRANSFER" -> KindTag("Transfer", MaterialTheme.colorScheme.onSurfaceVariant)
                // 1.1 (P8, P16a): a loan repayment and money invested are money out, never a spend.
                t.kind == "LOAN_EMI" -> KindTag("Loan EMI", MaterialTheme.colorScheme.onSurfaceVariant)
                t.kind == "INVESTED" -> KindTag("Invested", aagaaru.good)
            }
        }
    }
    if (divider) HorizontalDivider(Modifier.padding(start = 64.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

/** ‹ December 2026 › */
@Composable
fun MonthSwitcher(month: YearMonth, onMonth: (YearMonth) -> Unit, modifier: Modifier = Modifier, label: String = monthTitle(month)) {
    val canGoOn = month.isBefore(com.inbakumar.finance.app.data.currentMonth(ZoneId.of("Asia/Kolkata")))
    Row(modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onMonth(month.minusMonths(1)) }) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Month before")
        }
        Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        IconButton(onClick = { onMonth(month.plusMonths(1)) }, enabled = canGoOn) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Month after")
        }
    }
}

@Composable
fun TransactionsScreen(
    state: TransactionsState,
    zone: ZoneId,
    onMonth: (YearMonth) -> Unit,
    onQuery: (String) -> Unit,
    onOpen: (TransactionEntity) -> Unit,
    modifier: Modifier = Modifier,
    onQuick: (QuickFilter) -> Unit = {},
    onKinds: (KindFilter) -> Unit = {},
    onFilters: () -> Unit = {},
    onClearFilters: () -> Unit = {},
    thisMonth: YearMonth = YearMonth.now(zone),
    queryText: String = state.query,
) {
    val searching = state.query.trim().length >= 2 || state.filters.active
    var kindsOpen by remember { mutableStateOf(false) }
    val byDay = remember(state.rows) {
        state.rows.groupBy { Instant.ofEpochMilli(it.timeMillis).atZone(zone).toLocalDate() }.toList()
    }
    // R25 (1.1.1): on a short screen (a phone turned sideways) the title and the three tiles step aside,
    // so the first rows show without scrolling.
    val short = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 480
    LazyColumn(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("transactions")) {
        if (!short) item { LargeTitle(stringResource(R.string.nav_spends)) }
        item {
            OutlinedTextField(
                value = queryText,
                onValueChange = onQuery,
                placeholder = { Text(tr("Search transactions")) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (queryText.isNotEmpty()) {
                        IconButton(onClick = { onQuery("") }) { Icon(Icons.Rounded.Close, contentDescription = "Clear search") }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        if (!searching) {
            item {
                // Quick filters, then the filter button for kinds of entry.
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    QuickFilter.entries.forEach { f ->
                        FilterChip(selected = state.quick == f, onClick = { onQuick(f) }, label = { Text(f.label) })
                    }
                    FilterChip(
                        selected = false,
                        onClick = onFilters,
                        label = { Text("Dates, card, amount") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    )
                    Box {
                        FilterChip(
                            selected = state.kinds != KindFilter.ALL,
                            onClick = { kindsOpen = true },
                            label = { Text(if (state.kinds == KindFilter.ALL) "Filter" else state.kinds.label) },
                            leadingIcon = { Icon(Icons.Rounded.FilterList, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        )
                        DropdownMenu(expanded = kindsOpen, onDismissRequest = { kindsOpen = false }) {
                            KindFilter.entries.forEach { k ->
                                DropdownMenuItem(text = { Text(k.label) }, onClick = { onKinds(k); kindsOpen = false })
                            }
                        }
                    }
                }
            }
        }
        item {
            if (searching) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${state.rows.size} found in all your history" + (if (state.hitLimit) " (newest ${state.rows.size}; narrow the search for older ones)" else "") +
                            " · ${rupeesWhole(state.spendPaise)} spent",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (state.filters.active) {
                        FilterChip(selected = true, onClick = onFilters, label = { Text("Filters (${state.filters.count})") })
                        IconButton(onClick = onClearFilters) { Icon(Icons.Rounded.Close, contentDescription = "Clear filters") }
                    }
                }
            } else if (state.quick != QuickFilter.ALL) {
                Text(
                    "${state.quick.label}: ${state.rows.size} transactions · ${rupeesWhole(state.spendPaise)} spent",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            } else {
                // UI2 (0.18.0): one period button in place of the row of month chips.
                PeriodButton(state.month, thisMonth, onMonth, onPickDates = onFilters)
                Text(
                    "${state.rows.size} transactions · ${monthTitle(state.month)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
        // UI2: Spent, Money in and Count for what is listed; transfers and card bill payments are in neither total.
        if (state.rows.isNotEmpty() && !short) item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SummaryTile("Spent", rupeesWhole(state.spendPaise), aagaaru.outflow, Modifier.weight(1f))
                SummaryTile("Money in", rupeesWhole(state.moneyInPaise), aagaaru.good, Modifier.weight(1f))
                // V9 (1.1): the count is already in the line above; this tile says whether spending is up or down.
                val last = state.lastMonthSpendPaise
                if (last != null && last > 0) {
                    val diff = state.spendPaise - last
                    SummaryTile(
                        "vs last month",
                        (if (diff > 0) "+" else if (diff < 0) "−" else "") + rupeesWhole(kotlin.math.abs(diff)),
                        if (diff > 0) aagaaru.warn else aagaaru.good,
                        Modifier.weight(1f),
                    )
                } else {
                    SummaryTile("Count", state.rows.size.toString(), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
                }
            }
        }
        // C10 (1.2.0): the month's days as squares, darker for more spent, so heavy days stand out at a glance.
        if (!searching && !short && state.countedSpendIds.isNotEmpty()) item {
            val startDay = com.inbakumar.finance.app.data.Period.startDay
            val from = com.inbakumar.finance.core.period.FinMonth.start(state.month, startDay)
            val to = com.inbakumar.finance.core.period.FinMonth.endExclusive(state.month, startDay)
            val days = remember(state.rows, state.countedSpendIds) {
                state.rows.filter { it.id in state.countedSpendIds }
                    .groupBy { Instant.ofEpochMilli(it.timeMillis).atZone(zone).toLocalDate() }
                    .mapValues { (_, list) -> list.sumOf { it.amountPaise } }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                days.maxByOrNull { it.value }?.let { (d, v) ->
                    ChartHeadline("Heaviest day: ${d.dayOfMonth} ${d.month.name.lowercase().replaceFirstChar { it.uppercase() }.take(3)}, ${rupeesWhole(v)}")
                }
                CalendarHeatmap(from, to, days, Modifier.padding(top = 6.dp))
            }
        }
        if (!state.loading && state.rows.isEmpty()) {
            item {
                Group {
                    GroupRow(
                        when {
                            searching -> "Nothing matches."
                            state.quick != QuickFilter.ALL -> "No transactions ${state.quick.label.lowercase()}."
                            else -> "No transactions this month."
                        },
                        "", divider = false,
                    )
                }
            }
        }
        byDay.forEach { (day, rows) ->
            item(key = "h$day") {
                // UI2 question 2: the day's spend only, with any money in as a second small figure.
                val spent = rows.filter { it.id in state.countedSpendIds }.sumOf { it.amountPaise }
                val came = rows.filter { it.kind in com.inbakumar.finance.app.data.MONEY_IN_KINDS }.sumOf { it.amountPaise }
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(
                        dayHeader.format(day).uppercase() + " · " + rows.size,
                        style = MaterialTheme.typography.bodySmall, letterSpacing = 0.4.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f),
                    )
                    if (came > 0) Text("+" + rupeesWhole(came) + "  ", style = MaterialTheme.typography.bodySmall, color = aagaaru.good)
                    if (spent > 0) Text("−" + rupeesWhole(spent), style = MaterialTheme.typography.labelLarge, color = aagaaru.outflow)
                }
            }
            item(key = "g$day") {
                Group {
                    rows.forEachIndexed { i, t ->
                        TransactionRow(t, zone, divider = i < rows.lastIndex, onClick = { onOpen(t) }, regularity = state.regularity[t.id])
                    }
                }
            }
        }
        // Room under the last row, so nothing at the bottom of the screen ever covers its amount.
        item { Spacer(Modifier.height(120.dp)) }
    }
}

/** The sheet that opens on a transaction: change its category, or delete one Don added himself. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionSheet(
    t: TransactionEntity,
    zone: ZoneId,
    categories: List<String>,
    onCategory: (String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    onEdit: () -> Unit = {},
    regularity: com.inbakumar.finance.core.classify.Regularity? = null,
    onRegularity: ((com.inbakumar.finance.core.classify.Regularity?, Boolean) -> Unit)? = null,
    onOwnPayee: (() -> Unit)? = null,
    /** #106: the categories that fit this spend best, each with its reason. */
    suggestions: List<com.inbakumar.finance.core.suggest.CategorySuggester.Suggestion> = emptyList(),
    /** #109: the shop name is one Don gave; it is used for later SMS from the same shop too. */
    namedByYou: Boolean = false,
    /** #104 and #105: opens the full picker with search and New. */
    onMoreCategories: (() -> Unit)? = null,
    /** UI2 (0.17.0): pick or remove Don's own picture for this shop. */
    onShopPicture: (() -> Unit)? = null,
    onRemoveShopPicture: (() -> Unit)? = null,
    /** UI2 question 4 (0.18.0): the one earlier purchase this refund most likely belongs to; shown only, never linked. */
    likelyPurchase: TransactionEntity? = null,
    /** T4 (1.1.1): for an entry an SMS added: remove it and skip messages worded like it from now on. */
    onNotTransaction: (() -> Unit)? = null,
    /** E4 (1.1.1): use this spend's category for every spend at its shop. */
    onAlwaysForShop: (() -> Unit)? = null,
    /** T3 (1.1.1): the category's own Regular or Exceptional class, and setting it right here. */
    categoryClass: com.inbakumar.finance.core.classify.Regularity? = null,
    onCategoryClass: ((com.inbakumar.finance.core.classify.Regularity?) -> Unit)? = null,
) {
    val current = categoryName(t.category)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // T1 (1.1.1): the shop, amount, date and account are where the eye goes to fix something,
            // so a tap there opens the edit form.
            Row(
                Modifier.fillMaxWidth().clickable(onClickLabel = "Edit this entry", onClick = onEdit).heightIn(min = Space.minTouch),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(shopTitle(t), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Icon(Icons.Rounded.Edit, contentDescription = "Edit", tint = MaterialTheme.colorScheme.primary)
            }
            if (namedByYou) {
                Text(
                    "Named by you · later SMS from this shop get this name too",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                )
            }
            // #97: a UPI handle is not a name, so it shows here as a detail.
            com.inbakumar.finance.core.names.ShopName.upiHandle(t.merchant)?.let {
                Text("UPI id $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                listOf(if (t.currency != "INR") foreignAmount(t) else rupees(t.amountPaise), longDate(t.timeMillis, zone), accountText(t))
                    .filter { it.isNotEmpty() }.joinToString(" · "),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.clickable(onClickLabel = "Edit this entry", onClick = onEdit),
            )
            likelyPurchase?.let { p ->
                Text(
                    "Likely for your ${longDate(p.timeMillis, zone)} purchase of ${rupees(p.amountPaise)} at ${shopTitle(p)}",
                    style = MaterialTheme.typography.bodySmall, color = aagaaru.good,
                )
            }
            Text("Category", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
            // 1.1 (P11): search right here, so a category is one type and one tap away.
            var query by remember(t.id) { mutableStateOf("") }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it.take(30) },
                placeholder = { Text(tr("Search categories")) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            val q = query.trim()
            if (q.isNotEmpty()) {
                val found = categories.filter { it.contains(q, ignoreCase = true) }
                    .sortedBy { if (it.startsWith(q, ignoreCase = true)) 0 else 1 }.take(8)
                found.forEach { c ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onCategory(c) }.heightIn(min = Space.minTouch).padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CategoryBadge(c, 30.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(c, modifier = Modifier.weight(1f))
                        if (c == current) Icon(Icons.Rounded.Check, contentDescription = "Current category", tint = MaterialTheme.colorScheme.primary)
                    }
                }
                if (found.none { it.equals(q, ignoreCase = true) }) {
                    TextButton(onClick = { onCategory(q) }, modifier = Modifier.heightIn(min = Space.minTouch)) { Text("Add \"$q\" as a new category") }
                }
            } else if (onMoreCategories != null) {
                // The current category, the best suggestions with their reasons, then the full picker.
                val shown = (listOf(current to null as String?) + suggestions.filter { it.category != current }.take(3).map { it.category to it.reason })
                shown.forEach { (c, reason) ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onCategory(c) }.heightIn(min = Space.minTouch).padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CategoryBadge(c, 30.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c)
                            if (reason != null) {
                                Text(reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (c == current) Icon(Icons.Rounded.Check, contentDescription = "Current category", tint = MaterialTheme.colorScheme.primary)
                    }
                }
                TextButton(onClick = onMoreCategories, modifier = Modifier.heightIn(min = Space.minTouch)) {
                    Text(tr("See all categories"))
                }
            } else LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                items((listOf(current) + categories.filter { it != current }).distinct()) { c ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onCategory(c) }.heightIn(min = Space.minTouch).padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CategoryBadge(c, 30.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(c, modifier = Modifier.weight(1f))
                        if (c == current) Icon(Icons.Rounded.Check, contentDescription = "Current category", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            if (onAlwaysForShop != null && current != "Uncategorised") {
                TextButton(onClick = onAlwaysForShop) { Text("Always use $current for ${shopTitle(t)}") }
            }
            if (onRegularity != null && t.kind in SPEND_KINDS) {
                RegularityPicker(
                    regularity, hasShop = !t.merchant.isNullOrBlank(), onPick = onRegularity,
                    own = regularity, category = current,
                    categoryClass = categoryClass, onCategoryClass = onCategoryClass,
                )
            }
            TextButton(onClick = onEdit, modifier = Modifier.padding(top = 4.dp)) { Text("Edit amount, shop, date or type") }
            if (onShopPicture != null && shopPictureKey(t) != null) {
                androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                    ShopBadge(t, 32.dp)
                    TextButton(onClick = onShopPicture) {
                        Text(if (onRemoveShopPicture != null) "Change shop picture" else "Add your own picture for this shop")
                    }
                    if (onRemoveShopPicture != null) TextButton(onClick = onRemoveShopPicture) { Text(tr("Remove")) }
                }
            }
            if (onOwnPayee != null && t.kind in SPEND_KINDS && !t.merchant.isNullOrBlank()) {
                // 1.1 (P11): kept low, so it isn't tapped by mistake while picking a category.
                HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
                TextButton(onClick = onOwnPayee) { Text("This is my own or family account: count as a transfer") }
            }
            if (t.origin != ORIGIN_MANUAL) {
                Text(
                    "Your change stays after the next backup import.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // T4, T5 (1.1.1): any entry can be removed, with Undo, and it never comes back.
            if (onNotTransaction != null) {
                TextButton(onClick = onNotTransaction) { Text("Not a transaction: skip messages like this", color = aagaaru.outflow) }
            }
            TextButton(onClick = onDelete) { Text(if (t.origin == ORIGIN_MANUAL) "Delete this spend" else "Delete this entry", color = aagaaru.outflow) }
        }
    }
}

/** The + button's sheet: a spend Don types in himself, such as cash. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSpendSheet(
    categories: List<String>,
    zone: ZoneId,
    onSave: (rupees: Long, merchant: String, category: String, paidWith: String, date: LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    var amount by rememberSaveable { mutableStateOf("") }
    var merchant by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf(categories.firstOrNull() ?: "") }
    var paidWith by rememberSaveable { mutableStateOf("Cash") }
    var daysAgo by rememberSaveable { mutableIntStateOf(0) }
    val rupeesValue = amount.toLongOrNull()?.takeIf { it in 1..99_99_999 }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Cancel and Save sit at the top, as on iPhone sheets, so Save is never below the fold.
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDismiss) { Text(tr("Cancel")) }
                Text(
                    "Add a spend", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                TextButton(
                    enabled = rupeesValue != null && category.isNotBlank(),
                    onClick = {
                        onSave(rupeesValue ?: 0, merchant, category, paidWith, LocalDate.now(zone).minusDays(daysAgo.toLong()))
                    },
                ) { Text(tr("Save")) }
            }
            OutlinedTextField(
                value = amount,
                onValueChange = { amount = it.filter(Char::isDigit).take(8) },
                label = { Text(tr("Amount in rupees")) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = merchant,
                onValueChange = { merchant = it.take(40) },
                label = { Text("Where (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text("Paid with", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Cash", "UPI", "Card").forEach { p ->
                    FilterChip(selected = paidWith == p, onClick = { paidWith = p }, label = { Text(p) })
                }
            }
            Text("When", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "Today", 1 to "Yesterday", 2 to "2 days ago").forEach { (d, label) ->
                    FilterChip(selected = daysAgo == d, onClick = { daysAgo = d }, label = { Text(label) })
                }
            }
            Text("Category", style = MaterialTheme.typography.labelLarge)
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 240.dp)) {
                items(categories) { c ->
                    Row(
                        Modifier.fillMaxWidth().clickable { category = c }.heightIn(min = Space.minTouch).padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CategoryBadge(c, 28.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(c, modifier = Modifier.weight(1f))
                        if (c == category) Icon(Icons.Rounded.Check, contentDescription = "Picked", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

/** How many month chips the month row and the filter sheet show: this month and 11 before it. */
internal const val MONTH_CHIPS = 12L

/** "This month", "Last month", then "Oct", or "Oct 2025" for another year. */
internal fun monthChipLabel(month: YearMonth, thisMonth: YearMonth): String = when (month) {
    thisMonth -> "This month"
    thisMonth.minusMonths(1) -> "Last month"
    else -> shownMonth(month).let { n ->
        n.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH) + if (n.year == shownMonth(thisMonth).year) "" else " " + n.year
    }
}

@Composable
private fun SummaryTile(label: String, value: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    Column(
        modifier.background(MaterialTheme.colorScheme.surface, androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * UI2 (0.18.0): the period as one button. The arrows step a month; the button lists this month and
 * the eleven before it, and "Pick dates" opens the filter sheet for any dates.
 */
@Composable
fun PeriodButton(month: YearMonth, thisMonth: YearMonth, onMonth: (YearMonth) -> Unit, onPickDates: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onMonth(month.minusMonths(1)) }) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Month before")
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            androidx.compose.material3.OutlinedButton(onClick = { open = true }) {
                Text(monthChipLabel(month, thisMonth) + (if (month == thisMonth || month == thisMonth.minusMonths(1)) " · " + monthTitle(month) else ""), maxLines = 1)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                (0L until MONTH_CHIPS).forEach { back ->
                    val ym = thisMonth.minusMonths(back)
                    DropdownMenuItem(text = { Text(monthChipLabel(ym, thisMonth) + if (back < 2) " · " + monthTitle(ym) else "") }, onClick = { onMonth(ym); open = false })
                }
                DropdownMenuItem(text = { Text("Pick dates…") }, onClick = { open = false; onPickDates() })
            }
        }
        IconButton(onClick = { onMonth(month.plusMonths(1)) }, enabled = month.isBefore(thisMonth)) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Month after")
        }
    }
}

@Composable
private fun KindTag(text: String, color: androidx.compose.ui.graphics.Color) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = Modifier.background(color.copy(alpha = 0.12f), androidx.compose.foundation.shape.RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
    )
}
