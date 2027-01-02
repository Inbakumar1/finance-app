package com.inbakumar.finance.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.inbakumar.finance.app.data.TransactionEntity
import com.inbakumar.finance.core.model.Money
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The types a transaction can be corrected to, by the kind it is saved as. */
val EDIT_KINDS: List<Pair<String, String>> = listOf(
    "EXPENSE" to "Expense",
    "INCOME" to "Income",
    "TRANSFER" to "Transfer",
    "ATM" to "ATM withdrawal",
    "CARD_PAYMENT" to "Card bill payment",
    "LOAN_EMI" to "Loan EMI",
    "INVESTED" to "Invested (SIP, fund, PPF)",
    "CASHBACK" to "Cashback",
    "REFUND" to "Refund",
    "OTHER" to "Other",
)

private val editWhen = DateTimeFormatter.ofPattern("EEE, d MMM yyyy · h:mm a", Locale.ENGLISH)

/**
 * Corrects a transaction: amount, shop, date and time, and type. Saved on the row at once and
 * kept across backup imports; the original stays on record and shows under the title.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditTransactionSheet(
    t: TransactionEntity,
    zone: ZoneId,
    original: String?,
    onSave: (amountPaise: Long, merchant: String, timeMillis: Long, kind: String, renameAll: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var amount by remember { mutableStateOf(Money.format(t.amountPaise).removePrefix("₹").replace(",", "").removeSuffix(".00")) }
    var merchant by remember { mutableStateOf(com.inbakumar.finance.core.names.ShopName.clean(t.merchant) ?: t.merchant.orEmpty()) }
    var renameAll by remember { mutableStateOf(true) }
    var kind by remember { mutableStateOf(t.kind) }
    var atMillis by remember { mutableLongStateOf(t.timeMillis) }
    var kindOpen by remember { mutableStateOf(false) }
    var pickingDate by remember { mutableStateOf(false) }
    var pickingTime by remember { mutableStateOf(false) }
    val paise = Money.parsePaise(amount)?.takeIf { it > 0 && amount.matches(Regex("""\d{1,8}(\.\d{1,2})?""")) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDismiss) { Text(tr("Cancel")) }
                Text("Edit transaction", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                TextButton(enabled = paise != null, onClick = { paise?.let { onSave(it, merchant, atMillis, kind, renameAll && merchant.trim() != t.merchant?.trim()) } }) { Text(tr("Save")) }
            }
            if (original != null) {
                Text(
                    "Original: $original",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedTextField(
                value = amount,
                onValueChange = { v -> amount = v.filter { it.isDigit() || it == '.' }.take(11) },
                label = { Text(tr("Amount in rupees")) },
                singleLine = true,
                isError = paise == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = merchant,
                onValueChange = { merchant = it.take(60) },
                label = { Text("Shop, brand or product") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            // #97: a new name can go on every entry from this shop, and on new ones as they arrive.
            if (!t.merchant.isNullOrBlank() && merchant.isNotBlank() && merchant.trim() != t.merchant?.trim()) {
                Row(
                    Modifier.fillMaxWidth().clickable { renameAll = !renameAll }.heightIn(min = Space.minTouch),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.Checkbox(checked = renameAll, onCheckedChange = { renameAll = it })
                    Text("Use this name for every spend at this shop")
                }
            }
            Text("Type", style = MaterialTheme.typography.labelLarge)
            Box {
                Row(
                    Modifier.fillMaxWidth().clickable { kindOpen = true }.heightIn(min = Space.minTouch),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(EDIT_KINDS.firstOrNull { it.first == kind }?.second ?: kind.lowercase().replaceFirstChar { it.uppercase() }, modifier = Modifier.weight(1f))
                    Icon(Icons.Rounded.ExpandMore, contentDescription = "Pick type")
                }
                DropdownMenu(expanded = kindOpen, onDismissRequest = { kindOpen = false }) {
                    EDIT_KINDS.forEach { (k, label) ->
                        DropdownMenuItem(text = { Text(label) }, onClick = { kind = k; kindOpen = false })
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().clickable { pickingDate = true }.heightIn(min = Space.minTouch),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(editWhen.format(Instant.ofEpochMilli(atMillis).atZone(zone)))
            }
            Text(
                "Your change stays after the next backup import and SMS read.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (pickingDate) {
        val local = Instant.ofEpochMilli(atMillis).atZone(zone)
        val state = rememberDatePickerState(initialSelectedDateMillis = local.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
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
