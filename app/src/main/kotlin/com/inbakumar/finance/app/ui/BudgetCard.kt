package com.inbakumar.finance.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.inbakumar.finance.core.budget.MonthlyBudget
import com.inbakumar.finance.core.insights.Insights
import java.time.LocalDate

/**
 * The fixed monthly budget, as in the concept: the budget, spent and left, a bar with the % used,
 * then days left and what is safe to spend per day. Shows only Don's real figures.
 */
@Composable
fun MonthlyBudgetBlock(budgetPaise: Long, spentPaise: Long, today: LocalDate, modifier: Modifier = Modifier) {
    val left = budgetPaise - spentPaise
    val pct = Insights.percentOf(spentPaise, budgetPaise) ?: 0
    val over = left < 0
    val barColor = when {
        pct >= 100 -> aagaaru.outflow
        pct >= 90 -> aagaaru.warn
        else -> aagaaru.good
    }
    val daysLeft = MonthlyBudget.daysLeft(today, com.inbakumar.finance.app.data.Period.startDay)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1.2f)) {
                Text(tr("Monthly budget"), style = MaterialTheme.typography.labelLarge)
                Text(rupeesWhole(budgetPaise), style = MaterialTheme.typography.headlineSmall)
            }
            Figure("Spent", rupeesWhole(spentPaise), aagaaru.outflow, Modifier.weight(1f))
            Figure(if (over) "Over by" else "Remaining", rupeesWhole(if (over) -left else left), if (over) aagaaru.outflow else aagaaru.good, Modifier.weight(1f))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            LinearProgressIndicator(
                progress = { (pct / 100f).coerceIn(0f, 1f) },
                color = barColor,
                trackColor = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.weight(1f).height(10.dp),
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
            Spacer(Modifier.width(8.dp))
            Box(Modifier.background(barColor.copy(alpha = 0.16f), RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 2.dp)) {
                Text("$pct%", style = MaterialTheme.typography.labelMedium, color = barColor)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                (if (daysLeft == 1) "1 day left" else "$daysLeft days left") + " · " +
                    if (over) "Budget used up" else "Safe to spend ${rupeesWhole(Insights.safePerDay(budgetPaise, spentPaise, today))} / day",
                style = MaterialTheme.typography.bodySmall,
                color = if (over) aagaaru.outflow else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Figure(label: String, value: String, color: Color, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.End) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, color = color)
    }
}

/** "Over by ₹1,427" in red, or nothing when within budget. */
@Composable
fun OverByText(spentPaise: Long, budgetPaise: Long, modifier: Modifier = Modifier) {
    if (spentPaise > budgetPaise && budgetPaise > 0) {
        Text(
            "Over by ${rupeesWhole(spentPaise - budgetPaise)}",
            style = MaterialTheme.typography.bodySmall,
            color = aagaaru.outflow,
            modifier = modifier,
        )
    }
}

/** Sets or changes the fixed monthly budget, from this month on. Blank or 0 removes it. */
@Composable
fun MonthlyBudgetDialog(currentPaise: Long?, onDismiss: () -> Unit, onSave: (rupees: Long) -> Unit) {
    var text by remember { mutableStateOf(currentPaise?.let { (it / 100).toString() } ?: "") }
    val rupees = text.trim().toLongOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Monthly budget")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter(Char::isDigit).take(8) },
                    label = { Text(tr("Budget in rupees")) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Text(
                    "Applies from this month on. Past months keep the budget they had, and nothing carries over.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (currentPaise != null) {
                    TextButton(onClick = { onSave(0) }) { Text("Remove the monthly budget", color = aagaaru.outflow) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { rupees?.let(onSave) }, enabled = rupees != null && rupees > 0) { Text(tr("Save")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}
