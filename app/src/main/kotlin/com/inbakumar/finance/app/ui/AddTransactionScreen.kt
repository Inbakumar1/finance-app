package com.inbakumar.finance.app.ui

import androidx.compose.foundation.background
import com.inbakumar.finance.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inbakumar.finance.app.data.AccountSummary
import com.inbakumar.finance.app.data.ENTRY_TYPES
import com.inbakumar.finance.core.input.AmountExpression
import com.inbakumar.finance.core.input.Tags
import com.inbakumar.finance.core.model.Money
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val whenFormat = DateTimeFormatter.ofPattern("EEE, d MMM yyyy · h:mm a", Locale.ENGLISH)

/** An account Don can pick: "Cash", or a bank with its last 4 digits. */
data class PickAccount(val bank: String, val last4: String?) {
    val label: String get() = if (last4 != null) "$bank ••$last4" else bank
}

/** Cash first, then the accounts used lately. */
fun pickAccounts(rows: List<AccountSummary>): List<PickAccount> =
    (listOf(PickAccount("Cash", null)) + rows.mapNotNull { r -> r.bank?.trim()?.ifEmpty { null }?.let { PickAccount(it, r.accountLast4) } })
        .distinctBy { it.label.lowercase() }

/**
 * Add transaction: type, account, description, category, date and time,
 * an amount keypad with + to add amounts together, notes with #tags, and Save & add more.
 * Aagaaru's own look and words.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTransactionScreen(
    categories: List<String>,
    accounts: List<PickAccount>,
    pastTagNotes: List<String>,
    zone: ZoneId,
    onSave: (entry: NewEntry, addMore: Boolean, done: (saved: Boolean) -> Unit) -> Unit,
    onManageCategories: () -> Unit,
    onAddCategory: (CategoryEdit) -> Unit,
    modifier: Modifier = Modifier,
    /** Filled from a line another app shared (#86); the user still checks it and saves. */
    prefill: com.inbakumar.finance.core.input.QuickEntry.Draft? = null,
    /** #107: earlier entries, so a matching description fills in the rest. */
    pastEntries: List<com.inbakumar.finance.core.suggest.PastEntries.Entry> = emptyList(),
    /** #106: categories to offer first for a description, amount and time. */
    suggest: (String, Long, Long) -> List<com.inbakumar.finance.core.suggest.CategorySuggester.Suggestion> = { _, _, _ -> emptyList() },
) {
    var typeIndex by rememberSaveable { mutableStateOf(if (prefill?.moneyIn == true) 1 else 0) }
    var accountIndex by rememberSaveable { mutableStateOf(0) }
    var merchant by rememberSaveable { mutableStateOf(prefill?.merchant.orEmpty()) }
    var category by rememberSaveable {
        mutableStateOf(prefill?.category?.let { c -> categories.firstOrNull { it.equals(c, ignoreCase = true) } }.orEmpty())
    }
    var amountText by rememberSaveable {
        mutableStateOf(prefill?.let { java.math.BigDecimal.valueOf(it.amountPaise).movePointLeft(2).stripTrailingZeros().toPlainString() }.orEmpty())
    }
    var note by rememberSaveable { mutableStateOf("") }
    var atMillis by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }
    var typeOpen by remember { mutableStateOf(false) }
    var accountOpen by remember { mutableStateOf(false) }
    var pickingCategory by remember { mutableStateOf(false) }
    var keypad by remember { mutableStateOf(false) }
    /** #107: the amount came from an earlier entry and waits for Don to check it. */
    var filledAmount by remember { mutableStateOf(false) }
    var pickingDate by remember { mutableStateOf(false) }
    var pickingTime by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    val type = ENTRY_TYPES[typeIndex.coerceIn(0, ENTRY_TYPES.lastIndex)]
    val account = accounts.getOrElse(accountIndex) { PickAccount("Cash", null) }
    val total = AmountExpression.totalPaise(amountText)
    val needsCategory = type.kind == "EXPENSE"
    val canSave = total != null && (!needsCategory || category.isNotBlank()) && !saving
    val accountLabel = when (type.kind) {
        "EXPENSE", "ATM" -> "Paid from"
        "TRANSFER" -> "From account"
        else -> "Received in"
    }

    fun save(addMore: Boolean) {
        val paise = total ?: return
        saving = true
        onSave(
            NewEntry(
                typeLabel = type.label, kind = type.kind, amountPaise = paise, merchant = merchant,
                category = category, bank = account.bank, last4 = account.last4, note = note, timeMillis = atMillis,
            ),
            addMore,
        ) { saved ->
            saving = false
            if (saved && addMore) {
                // Keep the type, account and date; clear what changes from one entry to the next.
                merchant = ""; amountText = ""; note = ""; category = ""
            }
        }
    }

    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding().testTag("add-transaction")) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            LargeTitle(stringResource(R.string.title_add_transaction))
            Group {
                // Type
                FieldRow("Type") {
                    Box {
                        DropdownField(type.label) { typeOpen = true }
                        DropdownMenu(expanded = typeOpen, onDismissRequest = { typeOpen = false }) {
                            ENTRY_TYPES.forEachIndexed { i, t ->
                                DropdownMenuItem(text = { Text(t.label) }, onClick = { typeIndex = i; typeOpen = false })
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                // Account
                FieldRow(accountLabel) {
                    Box {
                        Row(
                            Modifier.fillMaxWidth().clickable { accountOpen = true }.heightIn(min = Space.minTouch),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BankBadge(account.bank, guessKind(account.bank, account.last4), 28.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(account.label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Icon(Icons.Rounded.ExpandMore, contentDescription = "Pick account")
                        }
                        DropdownMenu(expanded = accountOpen, onDismissRequest = { accountOpen = false }) {
                            accounts.forEachIndexed { i, a ->
                                DropdownMenuItem(
                                    text = { Text(a.label) },
                                    leadingIcon = { BankBadge(a.bank, guessKind(a.bank, a.last4), 28.dp) },
                                    onClick = { accountIndex = i; accountOpen = false },
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                // Description
                FieldRow("Description") {
                    OutlinedTextField(
                        value = merchant,
                        onValueChange = { merchant = it.take(60); filledAmount = false },
                        placeholder = { Text("Shop, brand or product") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                // #107: earlier entries that match; a tap fills category, account and the last amount.
                val matches = remember(merchant, pastEntries) { com.inbakumar.finance.core.suggest.PastEntries.matching(pastEntries, merchant) }
                if (matches.isNotEmpty()) {
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        matches.forEach { e ->
                            androidx.compose.material3.SuggestionChip(
                                onClick = {
                                    merchant = e.name
                                    e.category?.let { c -> categories.firstOrNull { it.equals(c, ignoreCase = true) }?.let { category = it } }
                                    val at = accounts.indexOfFirst { a ->
                                        a.bank.equals(e.bank?.trim(), ignoreCase = true) && a.last4 == e.last4
                                    }
                                    if (at >= 0) accountIndex = at
                                    if (amountText.isBlank() && e.amountPaise > 0) {
                                        amountText = java.math.BigDecimal.valueOf(e.amountPaise).movePointLeft(2).stripTrailingZeros().toPlainString()
                                        filledAmount = true
                                    }
                                },
                                label = { Text(listOfNotNull(e.name, e.category).joinToString(" · "), maxLines = 1) },
                                modifier = Modifier.heightIn(min = Space.minTouch),
                            )
                        }
                    }
                }
                if (filledAmount) {
                    Text(
                        "Amount filled from last time. Check it before you save.",
                        style = MaterialTheme.typography.bodySmall,
                        color = aagaaru.outflow,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                // Category
                FieldRow(if (needsCategory) "Category" else "Category (optional)") {
                    Row(
                        Modifier.fillMaxWidth().clickable { pickingCategory = true }.heightIn(min = Space.minTouch),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (category.isNotBlank()) {
                            CategoryBadge(category, 28.dp)
                            Spacer(Modifier.width(10.dp))
                            Text(category, modifier = Modifier.weight(1f))
                        } else {
                            Text("Pick a category", color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                        }
                        Icon(Icons.Rounded.ExpandMore, contentDescription = "Pick category")
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                // Date and time | amount
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.weight(1f).clickable { pickingDate = true }.heightIn(min = Space.minTouch),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            whenFormat.format(Instant.ofEpochMilli(atMillis).atZone(zone)),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Column(
                        Modifier.weight(1f).clickable { keypad = true }
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.End,
                    ) {
                        Text(
                            if (total != null) Money.format(total).removeSuffix(".00") else "₹ Amount",
                            style = MaterialTheme.typography.titleLarge,
                            color = if (total != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (amountText.contains('+')) {
                            Text(amountText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            SectionLabel(stringResource(R.string.label_notes))
            Group {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it.take(500) },
                        placeholder = { Text("Notes, #tags") },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                    )
                    val typing = Tags.typing(note)
                    val suggestions = remember(note, pastTagNotes) {
                        if (typing != null) Tags.suggest(pastTagNotes, typing, note) else emptyList()
                    }
                    if (typing != null) {
                        Text(
                            if (suggestions.isEmpty()) "Type a word after # to make a new tag" else "Your tags",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            suggestions.forEach { tag ->
                                AssistChip(onClick = { note = Tags.complete(note, tag) }, label = { Text("#$tag") })
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { save(addMore = true) }, enabled = canSave, modifier = Modifier.weight(1f)) { Text(tr("Save & add more")) }
            Button(onClick = { save(addMore = false) }, enabled = canSave, modifier = Modifier.weight(1f)) { Text(tr("Save & close")) }
        }
    }

    if (pickingCategory) {
        CategoryPickerSheet(
            categories = categories,
            current = category,
            onPick = { category = it; pickingCategory = false },
            onManage = { pickingCategory = false; onManageCategories() },
            onNew = { edit -> onAddCategory(edit); category = edit.name.trim(); pickingCategory = false },
            onDismiss = { pickingCategory = false },
            suggested = remember(merchant, total, atMillis) { suggest(merchant, total ?: 0L, atMillis) },
        )
    }
    if (keypad) {
        AmountKeypadSheet(
            initial = amountText,
            onDone = { amountText = it; keypad = false; filledAmount = false },
            onDismiss = { keypad = false },
        )
    }
    if (pickingDate) {
        val local = Instant.ofEpochMilli(atMillis).atZone(zone)
        val state = rememberDatePickerState(
            initialSelectedDateMillis = local.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : androidx.compose.material3.SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= System.currentTimeMillis() + 86_400_000
            },
        )
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { picked ->
                        val day = Instant.ofEpochMilli(picked).atZone(ZoneOffset.UTC).toLocalDate()
                        atMillis = LocalDateTime.of(day, local.toLocalTime()).atZone(zone).toInstant().toEpochMilli()
                    }
                    pickingDate = false
                    pickingTime = true
                }) { Text(tr("Next")) }
            },
            dismissButton = { TextButton(onClick = { pickingDate = false }) { Text(tr("Cancel")) } },
        ) { DatePicker(state) }
    }
    if (pickingTime) {
        val local = Instant.ofEpochMilli(atMillis).atZone(zone)
        val state = rememberTimePickerState(local.hour, local.minute, is24Hour = false)
        AlertDialog(
            onDismissRequest = { pickingTime = false },
            title = { Text(tr("Time")) },
            text = { TimePicker(state) },
            confirmButton = {
                TextButton(onClick = {
                    atMillis = local.toLocalDate().atTime(state.hour, state.minute).atZone(zone).toInstant().toEpochMilli()
                    pickingTime = false
                }) { Text(tr("OK")) }
            },
            dismissButton = { TextButton(onClick = { pickingTime = false }) { Text("Keep time") } },
        )
    }
}

@Composable
private fun FieldRow(label: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}

@Composable
private fun DropdownField(text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = Space.minTouch),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, modifier = Modifier.weight(1f))
        Icon(Icons.Rounded.ExpandMore, contentDescription = null)
    }
}

/**
 * Pick category: a search box, a settings button that opens Categories, a grid of
 * category tiles and a New tile to add one on the spot.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryPickerSheet(
    categories: List<String>,
    current: String,
    onPick: (String) -> Unit,
    onManage: () -> Unit,
    onNew: (CategoryEdit) -> Unit,
    onDismiss: () -> Unit,
    /** #106: categories that fit this spend, shown first with the reason for the first one. */
    suggested: List<com.inbakumar.finance.core.suggest.CategorySuggester.Suggestion> = emptyList(),
) {
    var query by remember { mutableStateOf("") }
    var naming by remember { mutableStateOf(false) }
    val ordered = if (suggested.isEmpty()) categories
    else com.inbakumar.finance.core.suggest.CategorySuggester.ordered(categories, suggested)
    val shown = ordered.filter { it.contains(query.trim(), ignoreCase = true) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            Text("Pick category", style = MaterialTheme.typography.titleMedium, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(40) },
                    placeholder = { Text(tr("Search categories")) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                )
                IconButton(onClick = onManage) { Icon(Icons.Rounded.Settings, contentDescription = "Edit categories") }
            }
            if (suggested.isNotEmpty() && query.isBlank()) {
                Text(
                    "Suggested first: " + suggested.first().reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
            LazyVerticalGrid(GridCells.Fixed(4), Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                items(shown) { c ->
                    CategoryTile(c, selected = c == current) { onPick(c) }
                }
                item {
                    Column(
                        Modifier.heightIn(min = Space.minTouch).clickable { naming = true }.padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.size(44.dp).background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(13.dp)),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Add, contentDescription = null) }
                        Text("New", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
    }
    if (naming) {
        CategoryEditorDialog(
            title = "New category",
            initial = CategoryEdit(query.trim(), null, null),
            usedBy = null,
            onSave = { naming = false; onNew(it) },
            onDismiss = { naming = false },
        )
    }
}

@Composable
private fun CategoryTile(name: String, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.clickable(onClick = onClick)
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
            .padding(vertical = 10.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CategoryBadge(name, 44.dp)
        Text(
            name, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, maxLines = 2,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp), fontSize = 12.sp,
        )
    }
}

/**
 * The amount keypad: digits, a dot, + to add one amount to another, and delete. The total is
 * shown as it is built, and only text that adds up can be typed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AmountKeypadSheet(initial: String, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    val total = AmountExpression.totalPaise(text)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp).testTag("keypad")) {
            Text("Amount", style = MaterialTheme.typography.titleMedium, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("₹ " + text.ifEmpty { "0" }, style = MaterialTheme.typography.headlineSmall)
                    if (text.contains('+') && total != null) {
                        Text("= " + Money.format(total), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
                IconButton(onClick = { text = AmountExpression.press(text, "⌫") }) {
                    Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = "Delete")
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf(".", "0", "+")).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { key ->
                        Box(
                            Modifier.weight(1f).height(60.dp).clickable { text = AmountExpression.press(text, key) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                key,
                                fontSize = 26.sp,
                                color = if (key == "+") aagaaru.gold else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text(tr("Cancel")) }
                Button(onClick = { onDone(text) }, enabled = total != null || text.isEmpty(), modifier = Modifier.weight(1f)) { Text(tr("OK")) }
            }
        }
    }
}
