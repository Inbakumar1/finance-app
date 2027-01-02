@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.inbakumar.finance.app.ui

import androidx.compose.foundation.layout.size

import androidx.compose.foundation.layout.Box

import androidx.compose.foundation.rememberScrollState

import androidx.compose.foundation.horizontalScroll

import androidx.compose.runtime.remember
import com.inbakumar.finance.app.R
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign

import androidx.compose.runtime.mutableStateOf

import androidx.compose.runtime.setValue

import androidx.compose.runtime.getValue

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.ZoneId

/** A setting with an icon, a title, a line under it and a switch. */
@Composable
private fun SwitchRow(icon: ImageVector, tint: Color, title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    // Second audit Y24: the whole row is the switch, so TalkBack reads its name with its state.
    Row(
        Modifier.fillMaxWidth()
            .toggleable(value = checked, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = onChange)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon, tint)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** Month start day, average length and cash: how every total in the app is counted. */
@Composable
private fun CountingSection(
    state: SettingsState,
    onMonthStart: (Int) -> Unit,
    onAverage: (Int) -> Unit,
    onCash: (Boolean) -> Unit,
    onSalaryEarly: (Int) -> Unit = {},
) {
    var dayOpen by remember { mutableStateOf(false) }
    Group {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(Icons.Rounded.CalendarMonth, MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(tr("Month start day"))
                Text(
                    if (state.monthStartDay == 1) "Months run 1st to last day." else "Months run from the ${ordinal(state.monthStartDay)}, for example your salary day.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            androidx.compose.foundation.layout.Box {
                OutlinedButton(onClick = { dayOpen = true }) { Text(ordinal(state.monthStartDay)) }
                androidx.compose.material3.DropdownMenu(expanded = dayOpen, onDismissRequest = { dayOpen = false }) {
                    (1..28).forEach { d ->
                        androidx.compose.material3.DropdownMenuItem(text = { Text(ordinal(d)) }, onClick = { onMonthStart(d); dayOpen = false })
                    }
                }
            }
        }
        // #110: a salary paid a day or two early still pays for the coming month.
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(Icons.Rounded.CalendarMonth, aagaaru.good)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Salary can come early")
                Text(
                    if (state.salaryEarlyDays == 0) "Off. A salary counts in the month its date falls in."
                    else "A salary up to ${state.salaryEarlyDays} day${if (state.salaryEarlyDays > 1) "s" else ""} before your month starts counts in that month. Other money in doesn't move.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { // R15: wraps instead of squashing
                    com.inbakumar.finance.core.period.FinMonth.EARLY_CHOICES.forEach { n ->
                        FilterChip(
                            selected = state.salaryEarlyDays == n, onClick = { onSalaryEarly(n) },
                            label = { Text(if (n == 0) "Off" else "$n day${if (n > 1) "s" else ""}") },
                        )
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(Icons.Rounded.Functions, aagaaru.gold)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(tr("Average over"))
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { // R15: wraps instead of squashing
                    com.inbakumar.finance.app.settings.AppSettings.AVERAGE_CHOICES.forEach { n ->
                        FilterChip(selected = state.averageMonths == n, onClick = { onAverage(n) }, label = { Text("$n months") })
                    }
                }
            }
        }
        SwitchRow(
            Icons.Rounded.Payments, aagaaru.warn, "Treat cash withdrawn as an expense",
            if (state.cashIsSpend) "On. ATM withdrawals count as spending." else "Off. ATM withdrawals don't count; cash spends you add do.",
            state.cashIsSpend, onCash,
        )
    }
}

/** Settings: privacy, look, and sharing with Ilakya through a folder Don picks. */
@Composable
fun SettingsScreen(
    state: SettingsState,
    zone: ZoneId,
    onAllowScreenshots: (Boolean) -> Unit,
    onPickFolder: () -> Unit,
    onShareNow: () -> Unit,
    onStopSharing: () -> Unit,
    modifier: Modifier = Modifier,
    onHideAmounts: (Boolean) -> Unit = {},
    onAppLock: (Boolean) -> Unit = {},
    onWidgetShowsAmounts: (Boolean) -> Unit = {},
    onUndoEmailImport: () -> Unit = {},
    onSalaryEarly: (Int) -> Unit = {},
    onTheme: (String) -> Unit = {},
    onPalette: (String) -> Unit = {},
    onDecoration: (String) -> Unit = {},
    onFade: (Boolean) -> Unit = {},
    onNetOfRefunds: (Boolean) -> Unit = {},
    backup: BackupActions = BackupActions(),
    onMonthStart: (Int) -> Unit = {},
    onAverage: (Int) -> Unit = {},
    onCash: (Boolean) -> Unit = {},
    onRemoveOwnPayee: (String) -> Unit = {},
    onRemoveShopRule: (String) -> Unit = {},
    onRemoveShopCategory: (String) -> Unit = {},
    onSetup: () -> Unit = {},
    onDeleteAll: () -> Unit = {},
    /** Shows the on-phone welcome (#101) again. */
    onWelcome: () -> Unit = {},
    /** P6 (1.2.0) */
    onAiBridge: (Boolean) -> Unit = {},
) {
    var confirmDelete by remember { mutableStateOf(false) }
    if (confirmDelete) DeleteAllDialog(onConfirm = { confirmDelete = false; onDeleteAll() }, onDismiss = { confirmDelete = false })
    LazyColumn(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { LargeTitle(stringResource(R.string.nav_settings)) }
        item { SectionLabel(stringResource(R.string.label_privacy)) }
        item {
            Group {
                SwitchRow(
                    Icons.Rounded.VisibilityOff, MaterialTheme.colorScheme.primary, "Hide amounts",
                    if (state.hideAmounts) "On. Every amount shows as ₹ ••••, for showing the app to others." else "Show ₹ •••• in place of amounts while you show the app to others.",
                    state.hideAmounts, onHideAmounts,
                )
                SwitchRow(
                    Icons.Rounded.Fingerprint, aagaaru.good, "App lock",
                    if (state.appLockOn) "Fingerprint or phone PIN each time Aagaaru opens." else "Off. Aagaaru opens without asking.",
                    state.appLockOn, onAppLock,
                )
                SwitchRow(
                    Icons.Rounded.Screenshot, MaterialTheme.colorScheme.primary, "Allow screenshots",
                    if (state.allowScreenshots) "On, so you can share screens while testing. Recent apps also show Aagaaru's figures."
                    else "Off. Aagaaru is hidden from screenshots and the recent-apps preview.",
                    state.allowScreenshots, onAllowScreenshots,
                )
                // X5: after the other switches, so their order stays the same.
                if (state.appLockOn) {
                    SwitchRow(
                        Icons.Rounded.VisibilityOff, MaterialTheme.colorScheme.primary, "Show amounts on widget",
                        if (state.widgetShowsAmounts) "On. The Home screen widget shows amounts even though the app is locked."
                        else "Off. With the app lock on, the Home screen widget shows ₹ ••••.",
                        state.widgetShowsAmounts, onWidgetShowsAmounts,
                    )
                }
                // Second audit Y13: where the key that locks the data is kept.
                state.keyStorage?.let { where ->
                    GroupRow(
                        "Data lock key", where,
                        subtitle = when (where) {
                            "StrongBox", "Secure hardware" -> "Kept in the phone's security hardware; it can't be copied off the phone."
                            else -> "This phone keeps it in software only, which is less protected."
                        },
                        divider = false,
                    )
                }
            }
        }
        item { SectionLabel(stringResource(R.string.label_counting)) }
        item { CountingSection(state, onMonthStart, onAverage, onCash, onSalaryEarly) }
        if (state.ownPayees.isNotEmpty()) {
            item { SectionLabel(stringResource(R.string.label_family_accounts)) }
            item {
                Group {
                    state.ownPayees.forEachIndexed { i, p ->
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(p.label)
                                Text("Money sent here counts as a transfer", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { onRemoveOwnPayee(p.payeeKey) }) { Text(tr("Remove")) }
                        }
                        if (i < state.ownPayees.lastIndex) androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
        // E4 (1.1.1): shops Don set a category for, each removable.
        if (state.shopCategories.isNotEmpty()) {
            item { SectionLabel("Shop categories you set") }
            item {
                Group {
                    state.shopCategories.forEachIndexed { i, r ->
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(r.merchantKey)
                                Text(r.category, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { onRemoveShopCategory(r.merchantKey) }) { Text(tr("Remove")) }
                        }
                        if (i < state.shopCategories.lastIndex) androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
        if (state.shopRules.isNotEmpty()) {
            item { SectionLabel(stringResource(R.string.label_shop_rules)) }
            item {
                Group {
                    state.shopRules.forEachIndexed { i, r ->
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(r.merchantKey)
                                Text(
                                    com.inbakumar.finance.core.classify.Regularity.from(r.regularity)?.label ?: r.regularity,
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = { onRemoveShopRule(r.merchantKey) }) { Text(tr("Remove")) }
                        }
                        if (i < state.shopRules.lastIndex) androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
        item {
            Group { GroupRow("Setup checklist", "Open", subtitle = "Background running, SMS, notifications, backup", divider = false, onClick = onSetup) }
        }
        item { SectionLabel(stringResource(R.string.label_backup_export)) }
        item { BackupSection(state, zone, backup) }
        item { SectionLabel(stringResource(R.string.label_look)) }
        item {
            Group {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconTile(Icons.Rounded.DarkMode, aagaaru.gold)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(tr("Appearance"))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("system" to "Like phone", "light" to "Light", "dark" to "Dark").forEach { (key, label) ->
                                FilterChip(selected = state.theme == key, onClick = { onTheme(key) }, label = { Text(label) })
                            }
                        }
                        Text(tr("Colour theme"))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppPalette.entries.forEach { p ->
                                FilterChip(
                                    selected = state.palette == p.key, onClick = { onPalette(p.key) }, label = { Text(p.label) },
                                    leadingIcon = {
                                        Box(Modifier.size(14.dp).background(androidx.compose.ui.graphics.Color(p.light.primary), androidx.compose.foundation.shape.CircleShape))
                                    },
                                )
                            }
                        }
                        Text(tr("Tamil decoration"))
                        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { // R15: wraps instead of squashing
                            listOf(DECORATION_SUBTLE to "Subtle", DECORATION_MINIMAL to "Minimal").forEach { (key, label) ->
                                FilterChip(selected = state.decoration == key, onClick = { onDecoration(key) }, label = { Text(label) })
                            }
                        }
                    }
                }
                SwitchRow(
                    Icons.Rounded.Opacity, MaterialTheme.colorScheme.onSurfaceVariant, "Fade out non expense or income",
                    "Dims transfers, card bill payments and other moves in lists, so spends and money in stand out.",
                    state.fadeNonSpend, onFade,
                )
                SwitchRow(
                    Icons.Rounded.Savings, aagaaru.good, "I've retired my old app",
                    "Takes refunds off the month's spend and money in, and hides the comparison with your old app. Leave off while you still use both, so the totals match.",
                    state.netOfRefunds, onNetOfRefunds,
                )
            }
        }
        item { SectionLabel(stringResource(R.string.label_daily_summary)) }
        item {
            Group {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconTile(Icons.Rounded.CloudSync, aagaaru.gold)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(tr("Shared folder"))
                            Text(
                                state.folderName ?: "Not chosen",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        "Pick a folder in Google Drive. Each morning around 4:15 AM Aagaaru writes a summary file there that your own AI assistant can read: " +
                            "this month's money in and out, budgets, bills and subscriptions due this week, and bank reminders " +
                            "like points expiring. It never writes card or account numbers, balances or security codes. Google Drive uploads " +
                            "this file to Google's cloud, where your assistant reads it. Aagaaru also reads the email file your daily " +
                            "email task leaves there and adds what each email says to the matching spend.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (state.lastSharedMillis > 0 && state.folderName != null) {
                        Text("Last shared ${longDate(state.lastSharedMillis, zone)}", style = MaterialTheme.typography.bodySmall)
                        // N19: what the last email file read did.
                        state.emailImport?.let { e ->
                            Text(
                                "Last email import ${longDate(e.atMillis, zone)}: ${e.matched} matched, ${e.added} new, ${e.skipped} skipped",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            // X6: new spends from email carry a "From email" mark; one tap removes them.
                            if (e.added > 0 || e.matched > 0) TextButton(onClick = onUndoEmailImport) { Text("Undo everything the last email read changed") }
                        }
                    }
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { // R15: wraps instead of squashing
                        if (state.folderName == null) {
                            Button(onClick = onPickFolder) { Text(tr("Choose folder")) }
                        } else {
                            OutlinedButton(onClick = onShareNow, enabled = !state.sharing) { Text(if (state.sharing) "Sharing…" else "Share now") }
                            TextButton(onClick = onPickFolder) { Text(tr("Change")) }
                            TextButton(onClick = onStopSharing) { Text(tr("Stop")) }
                        }
                    }
                    // P6 (1.2.0): the AI sorts categories, shop names and possible doubles through the same two files.
                    if (state.folderName != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Let my AI sort things", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "Shops without a category or name, and possible doubles, go in the summary as questions. Only your AI's sure answers are used, and Data health can undo them.",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(checked = state.aiBridgeOn, onCheckedChange = onAiBridge)
                        }
                    }
                }
            }
        }
        item {
            Text(
                "Aagaaru has no internet permission. Google Drive's own app uploads the summary from the folder.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp),
            )
        }
        item {
            // Which version this is (#77), so a phone test can say which build it was.
            val context = LocalContext.current
            val version = remember {
                runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
            }
            Text(
                "Aagaaru " + (version ?: ""),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("app-version"),
            )
        }
        // A15: Android 13 and later keep a language per app; Aagaaru offers English and Tamil.
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            item {
                val context = androidx.compose.ui.platform.LocalContext.current
                val tamil = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "ta"
                Group {
                    GroupRow(
                        androidx.compose.ui.res.stringResource(com.inbakumar.finance.app.R.string.settings_language),
                        if (tamil) "தமிழ்" else "English",
                        subtitle = androidx.compose.ui.res.stringResource(com.inbakumar.finance.app.R.string.settings_language_detail),
                        divider = false,
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    android.content.Intent("android.settings.APP_LOCALE_SETTINGS")
                                        .setData(android.net.Uri.fromParts("package", context.packageName, null)),
                                )
                            }
                        },
                    )
                }
            }
        }
        // E17: everything Aagaaru keeps, and how to remove it all.
        item { SectionLabel(stringResource(R.string.label_your_data)) }
        item {
            Text(
                "Aagaaru keeps your entries on this phone until you delete them, and keeps no copy anywhere else. " +
                    "Backups keep your newest five in the folder you picked. The daily summary and the email file " +
                    "live in your own Google Drive folder.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
        item {
            Group {
                GroupRow("Name and first steps", state.ownerName.ifEmpty { "Not set" }, onClick = onWelcome)
                Row(
                    Modifier.fillMaxWidth().clickable { confirmDelete = true }.heightIn(min = 52.dp).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = aagaaru.outflow)
                    Spacer(Modifier.width(12.dp))
                    Text("Delete all my data", color = aagaaru.outflow)
                }
            }
        }
        item { Spacer(Modifier.height(32.dp)) }
    }
}

/** Asks Don to type DELETE, so all his data is never removed by a slip of the thumb. */
@Composable
private fun DeleteAllDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    var typed by remember { mutableStateOf("") }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Delete all your data?")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "This removes every entry, budget, bill, rule and setting from this phone, and the key that locks them. " +
                        "It can't be undone. Your backup files and the files in your Drive folder stay; delete those yourself if you want. " +
                        "Aagaaru closes and opens again empty.",
                )
                androidx.compose.material3.OutlinedTextField(
                    value = typed, onValueChange = { typed = it.take(10) }, singleLine = true,
                    label = { Text("Type DELETE to confirm") },
                )
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = onConfirm, enabled = typed.trim() == "DELETE") {
                Text("Delete everything", color = aagaaru.outflow)
            }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}
