package com.inbakumar.finance.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.inbakumar.finance.app.data.CategoryEntity

/**
 * Categories: add one, and switch "Counted in reports" off for investments or
 * one-offs so they stay in lists but leave charts, reports and budgets.
 */
@Composable
fun CategoriesScreen(
    state: CategoriesState,
    onAdd: (String) -> Unit,
    onCounted: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onRegularity: (String, com.inbakumar.finance.core.classify.Regularity?) -> Unit = { _, _ -> },
) {
    var name by rememberSaveable { mutableStateOf("") }
    val counted = state.rows.filter { it.counted }
    val notCounted = state.rows.filter { !it.counted }
    LazyColumn(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { LargeTitle("Categories") }
        item {
            Text(
                "Switch off \"Counted in reports\" for investments or one-off spends. They stay in your " +
                    "transactions but leave charts, reports and budgets. Tap the tag under a name to mark the whole " +
                    "category Regular or Exceptional; a shop rule or your choice on one spend still wins.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
        item {
            Group {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(40) },
                        label = { Text("New category") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { onAdd(name); name = "" }, enabled = name.isNotBlank()) { Text("Add") }
                }
            }
        }
        if (state.rows.isEmpty()) {
            item { Group { GroupRow("Categories appear here once bank SMS are read or your backup file is imported.", "", divider = false) } }
        }
        if (counted.isNotEmpty()) {
            item { SectionLabel("Counted in reports") }
            item { CategoryGroup(counted, onCounted, onRegularity) }
        }
        if (notCounted.isNotEmpty()) {
            item { SectionLabel("Not counted") }
            item { CategoryGroup(notCounted, onCounted, onRegularity) }
        }
        item { Spacer(Modifier.height(32.dp)) }
    }
}

@Composable
private fun CategoryGroup(
    rows: List<CategoryEntity>,
    onCounted: (String, Boolean) -> Unit,
    onRegularity: (String, com.inbakumar.finance.core.classify.Regularity?) -> Unit,
) {
    Group {
        rows.forEachIndexed { i, c ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CategoryBadge(c.name)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (c.counted) "Counted in reports" else "Shown in lists only",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val cls = com.inbakumar.finance.core.classify.Regularity.from(c.regularity)
                    // Tapping steps through: no class, Regular, Exceptional.
                    Text(
                        cls?.label ?: "No class set",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable {
                            onRegularity(
                                c.name,
                                when (cls) {
                                    null, com.inbakumar.finance.core.classify.Regularity.UNCLASSIFIED -> com.inbakumar.finance.core.classify.Regularity.REGULAR
                                    com.inbakumar.finance.core.classify.Regularity.REGULAR -> com.inbakumar.finance.core.classify.Regularity.EXCEPTIONAL
                                    com.inbakumar.finance.core.classify.Regularity.EXCEPTIONAL -> null
                                },
                            )
                        }.padding(vertical = 4.dp),
                    )
                }
                Switch(checked = c.counted, onCheckedChange = { onCounted(c.name, it) })
            }
            if (i < rows.lastIndex) HorizontalDivider(Modifier.padding(start = 64.dp), color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}
