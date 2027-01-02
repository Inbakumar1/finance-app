@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.inbakumar.finance.app.ui

import android.Manifest
import com.inbakumar.finance.app.R
import androidx.compose.ui.res.stringResource
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inbakumar.finance.app.budget.BudgetNotifier
import com.inbakumar.finance.app.data.BudgetProgress

private val Amber: Color @Composable get() = aagaaru.warn
private val Red: Color @Composable get() = aagaaru.outflow

@Composable
fun BudgetsScreen(
    state: BudgetsState,
    hasTransactions: Boolean,
    onSuggest: () -> Unit,
    onSave: (category: String, rupees: Long) -> Unit,
    onRemove: (category: String) -> Unit,
    modifier: Modifier = Modifier,
    onSetMonthly: (rupees: Long) -> Unit = {},
    /** B1 (1.1.1): every category, for Add a budget with search. */
    categories: List<String> = emptyList(),
    /** B6 (1.1.1): the money month's dates, and its first day when that was in the last 3 days. */
    periodLabel: String? = null,
    newMonthFrom: String? = null,
) {
    var adding by remember { mutableStateOf(false) }
    val context = LocalContext.current
    var canNotify by remember { mutableStateOf(BudgetNotifier.canNotify(context)) }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { canNotify = it }
    var editing by remember { mutableStateOf<BudgetProgress?>(null) }
    var editingMonthly by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { LargeTitle(stringResource(R.string.nav_budgets)) }
        // B6: which days "this month" means, and a word when a new one has just begun.
        periodLabel?.let { label ->
            item {
                Text(
                    "Money month: $label" + (newMonthFrom?.let { ". A new month started on $it, so budgets start again from zero." } ?: ""),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }
        }
        item { SectionLabel(stringResource(R.string.label_monthly_budget)) }
        item {
            Group {
                val monthly = state.monthlyBudgetPaise
                if (monthly != null) {
                    MonthlyBudgetBlock(monthly, state.monthSpendPaise, java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")), Modifier.padding(16.dp))
                    TextButton(onClick = { editingMonthly = true }, modifier = Modifier.padding(start = 4.dp)) { Text(tr("Change monthly budget")) }
                } else {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("One budget for the whole month", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Set one amount for everything you spend in a month. Home then shows what's left, days left and " +
                                "what's safe to spend each day. Your category budgets below stay as they are.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                        Button(onClick = { editingMonthly = true }) { Text(tr("Set monthly budget")) }
                    }
                }
            }
        }

        if (state.rows.isEmpty()) {
            item {
                Group {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("No budgets yet", fontWeight = FontWeight.SemiBold)
                        Text(
                            if (hasTransactions) {
                                "I can set one for each category you spend on most months, at what a typical " +
                                    "month cost you over the last 6. You can change any of them."
                            } else {
                                "Start from your bank SMS or import your backup file first, so budgets can be set from your history."
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(onClick = onSuggest, enabled = hasTransactions && !state.working) {
                            Text(tr("Set budgets from history"))
                        }
                        // Feedback when no budget could be set (for example, too little history).
                        state.message?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        } else {
            val total = state.rows.sumOf { it.budgetPaise }
            val spent = state.rows.sumOf { it.spentPaise }
            item { SectionLabel(stringResource(R.string.label_this_month)) }
            item {
                Group {
                    Column(Modifier.padding(16.dp)) {
                        Text("${rupeesWhole(spent)} of ${rupeesWhole(total)}", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "across ${state.rows.size} budgets",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
            item { SectionLabel(stringResource(R.string.label_by_category_over)) }
            item {
                Group {
                    state.rows.forEachIndexed { i, row ->
                        BudgetRow(row, onClick = { editing = row })
                        if (i < state.rows.lastIndex) {
                            HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.background)
                        }
                    }
                }
            }
            item {
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 16.dp),
                ) {
                    Button(onClick = { adding = true }) { Text(tr("Add a budget")) }
                    OutlinedButton(onClick = onSuggest, enabled = !state.working) { Text(tr("Recalculate from history")) }
                }
            }
        }
        if (state.rows.isEmpty() && categories.isNotEmpty()) {
            item { TextButton(onClick = { adding = true }, modifier = Modifier.padding(horizontal = 8.dp)) { Text("Or add one budget yourself") } }
        }

        state.message?.let { msg ->
            item {
                Text(
                    msg,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 32.dp),
                )
            }
        }

        if (!canNotify && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            item {
                Group {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Alerts are off", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Allow notifications to hear when a budget reaches 70%, 90% and 100%.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(onClick = { askNotify.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                            Text(tr("Turn on alerts"))
                        }
                    }
                }
            }
        }

        item {
            Text(
                "Alerts at 70%, 90% and 100%, once each a month. Spends come from your backup import " +
                    "and your bank SMS.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                modifier = Modifier.padding(start = 32.dp, end = 32.dp, bottom = 16.dp),
            )
        }
    }

    if (editingMonthly) {
        MonthlyBudgetDialog(
            currentPaise = state.monthlyBudgetPaise,
            onDismiss = { editingMonthly = false },
            onSave = { rupees -> editingMonthly = false; onSetMonthly(rupees) },
        )
    }
    if (adding) {
        AddBudgetDialog(
            categories = categories.filter { c -> state.rows.none { it.category.equals(c, ignoreCase = true) } },
            onDismiss = { adding = false },
            onSave = { c, rupees -> adding = false; onSave(c, rupees) },
        )
    }
    editing?.let { row ->
        EditBudgetDialog(
            row = row,
            onDismiss = { editing = null },
            onSave = { rupees -> editing = null; onSave(row.category, rupees) },
            onRemove = { editing = null; onRemove(row.category) },
        )
    }
}

@Composable
private fun BudgetRow(row: BudgetProgress, onClick: () -> Unit) {
    val fraction = if (row.budgetPaise > 0) row.spentPaise.toFloat() / row.budgetPaise else 0f
    val colour = when {
        fraction >= 0.9f -> Red
        fraction >= 0.7f -> Amber
        else -> MaterialTheme.colorScheme.primary
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProgressRing(
            fraction, colour, 48.dp, label = "${(fraction * 100).toInt().coerceAtMost(999)}%",
            description = "${row.category}: ${(fraction * 100).toInt()}% of budget used",
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                CategoryBadge(row.category, 24.dp)
                Spacer(Modifier.width(8.dp))
                Text(row.category, modifier = Modifier.weight(1f), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                // B3 (1.1.1): a budget Don set himself says so; Recalculate leaves it alone.
                if (row.edited) Text(
                    "Set by you", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f), androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            Row(Modifier.fillMaxWidth()) {
                Text(
                    "${rupeesWhole(row.spentPaise)} of ${rupeesWhole(row.budgetPaise)}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f),
                )
                OverByText(row.spentPaise, row.budgetPaise)
            }
            // 1.2.0: the tick is where this budget would be today at an even pace.
            val pace = monthPace()
            PaceBar(fraction, pace, colour, "${row.category}: ${(fraction * 100).toInt()}% used, ${(pace * 100).toInt()}% of the month gone")
            if (fraction < 1f && fraction > pace + 0.1f) Text(
                "Going faster than the month: ${(fraction * 100).toInt()}% used with ${(pace * 100).toInt()}% of the month gone",
                style = MaterialTheme.typography.labelSmall, color = Amber,
            )
        }
    }
}

@Composable
private fun EditBudgetDialog(
    row: BudgetProgress,
    onDismiss: () -> Unit,
    onSave: (Long) -> Unit,
    onRemove: () -> Unit,
) {
    var text by remember { mutableStateOf((row.budgetPaise / 100).toString()) }
    val rupees = text.trim().toLongOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(row.category) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter(Char::isDigit).take(9) },
                    label = { Text(tr("Monthly budget in rupees")) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                TextButton(onClick = onRemove) { Text("Remove this budget", color = Red) }
            }
        },
        confirmButton = {
            TextButton(onClick = { rupees?.let(onSave) }, enabled = rupees != null && rupees > 0) { Text(tr("Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}

/** B1 (1.1.1): pick any category, with search, and set its monthly budget. */
@Composable
private fun AddBudgetDialog(categories: List<String>, onDismiss: () -> Unit, onSave: (String, Long) -> Unit) {
    var query by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf<String?>(null) }
    var text by remember { mutableStateOf("") }
    val rupees = text.trim().toLongOrNull()
    val shown = categories.filter { query.isBlank() || it.contains(query.trim(), ignoreCase = true) }.take(30)
    val typed = query.trim().takeIf { q -> q.isNotEmpty() && categories.none { it.equals(q, ignoreCase = true) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(picked ?: "Add a budget") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (picked == null) {
                    OutlinedTextField(
                        value = query, onValueChange = { query = it.take(40) },
                        label = { Text(tr("Search categories")) }, singleLine = true,
                    )
                    LazyColumn(Modifier.heightIn(max = 280.dp)) {
                        items(shown.size) { i ->
                            Row(
                                Modifier.fillMaxWidth().clickable { picked = shown[i] }.heightIn(min = 48.dp).padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CategoryBadge(shown[i], 24.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(shown[i])
                            }
                        }
                        if (typed != null) item {
                            TextButton(onClick = { picked = typed }) { Text("New category: $typed") }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { v -> text = v.filter(Char::isDigit).take(9) },
                        label = { Text(tr("Monthly budget in rupees")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    TextButton(onClick = { picked = null }) { Text(tr("Pick another category")) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { val c = picked; if (c != null && rupees != null) onSave(c, rupees) }, enabled = picked != null && rupees != null && rupees > 0) { Text(tr("Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}
