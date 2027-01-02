package com.inbakumar.finance.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** What Don chose in the category editor. */
data class CategoryEdit(val name: String, val iconKey: String?, val colorIndex: Int?)

/**
 * Add or edit a category (#79, #80): its name, an icon and a colour, with a preview. [usedBy] is how
 * many spends use it; Delete shows only when nothing uses it. [title] is "New category" or "Edit category".
 */
@Composable
fun CategoryEditorDialog(
    title: String,
    initial: CategoryEdit,
    usedBy: Int?,
    onSave: (CategoryEdit) -> Unit,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    var name by remember { mutableStateOf(initial.name) }
    var iconKey by remember { mutableStateOf(initial.iconKey) }
    var colorIndex by remember { mutableStateOf(initial.colorIndex) }
    val colors = aagaaru.categories
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()).testTag("category-editor"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // The preview uses the picks, whatever the name says.
                    val previewName = name.trim().ifEmpty { "New" }
                    CompositionLocalProvider(LocalCategoryLooks provides mapOf(previewName to CategoryLook(iconKey, colorIndex))) {
                        CategoryBadge(previewName, 48.dp)
                    }
                    Spacer(Modifier.width(12.dp))
                    OutlinedTextField(
                        value = name, onValueChange = { name = it.take(40) }, singleLine = true,
                        label = { Text(tr("Name")) }, modifier = Modifier.weight(1f),
                    )
                }
                if (usedBy != null) {
                    Text(
                        if (usedBy == 0) "No spends use it." else "$usedBy spends use it. Renaming moves them, their budget and shop rules.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text("Colour", style = MaterialTheme.typography.labelLarge)
                colors.indices.chunked(6).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { i ->
                            val picked = colorIndex == i
                            Box(
                                Modifier.size(32.dp)
                                    .background(colors[i], CircleShape)
                                    .border(if (picked) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    .clickable { colorIndex = if (picked) null else i }
                                    .semantics { contentDescription = "Colour ${i + 1}"; selected = picked },
                            )
                        }
                    }
                }
                Text("Icon", style = MaterialTheme.typography.labelLarge)
                val tint = colorIndex?.let { colors[it] } ?: MaterialTheme.colorScheme.primary
                categoryIconChoices.chunked(6).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { (key, icon) ->
                            val picked = iconKey == key
                            Box(
                                Modifier.size(40.dp)
                                    .background(
                                        if (picked) tint.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceVariant,
                                        RoundedCornerShape(12.dp),
                                    )
                                    .clickable { iconKey = if (picked) null else key }
                                    .semantics { contentDescription = "Icon $key"; selected = picked },
                                contentAlignment = Alignment.Center,
                            ) { Icon(icon, contentDescription = null, tint = if (picked) tint else MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                }
                Text(
                    "Leave the icon or colour unpicked and Aagaaru chooses one from the name.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (onDelete != null && usedBy == 0) {
                    TextButton(onClick = onDelete, modifier = Modifier.heightIn(min = Space.minTouch)) {
                        Text("Delete this category", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(CategoryEdit(name.trim(), iconKey, colorIndex)) }, enabled = name.isNotBlank()) { Text(tr("Save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
    )
}
