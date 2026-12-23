package com.inbakumar.finance.app.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.wrapContentHeight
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.inbakumar.finance.app.R
import com.inbakumar.finance.app.data.TransactionEntity
import com.inbakumar.finance.core.ai.AiShare
import com.inbakumar.finance.core.insights.PeriodSummary
import java.time.YearMonth
import java.time.ZoneId

/**
 * Summary (#84): last month, this month, this year and last year, one at a time. Worked out on the
 * phone; "Ask my AI" hands the written part to the user's own AI app once My AI is on.
 */
@Composable
fun SummaryScreen(
    summaries: List<PeriodSummary.Summary>?,
    aiOn: Boolean,
    onAskAi: () -> Unit,
    onTurnOnAi: () -> Unit,
    modifier: Modifier = Modifier,
    onPdf: (() -> Unit)? = null,
) {
    var picked by rememberSaveable { mutableStateOf(PeriodSummary.Kind.THIS_MONTH) }
    LazyColumn(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("summary"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { LargeTitle(stringResource(R.string.summary_title)) }
        item {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PeriodSummary.Kind.entries.forEach { k ->
                    FilterChip(selected = picked == k, onClick = { picked = k }, label = { Text(k.label) })
                }
            }
        }
        val s = summaries?.firstOrNull { it.kind == picked }
        when {
            summaries == null -> item { Group { GroupRow(stringResource(R.string.summary_loading), "", divider = false) } }
            s == null || (s.count == 0 && s.moneyInPaise == 0L) -> item {
                Group { GroupRow(stringResource(R.string.summary_empty), "", divider = false) }
            }
            else -> {
                item { SummaryHeadline(s) }
                item { SectionLabel(stringResource(R.string.summary_where)) }
                item { SummaryShares(s) }
                item { SectionLabel(stringResource(R.string.summary_reading)) }
                item {
                    Group {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            s.lines.forEach { line ->
                                Row {
                                    Text("•  ", color = MaterialTheme.colorScheme.primary)
                                    Text(line)
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(onClick = if (aiOn) onAskAi else onTurnOnAi, enabled = !summaries.isNullOrEmpty(), modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(if (aiOn) R.string.summary_ask_ai else R.string.summary_set_up_ai))
                }
                if (onPdf != null) {
                    OutlinedButton(onClick = onPdf, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.summary_pdf))
                    }
                }
            }
        }
        item {
            Text(
                stringResource(R.string.summary_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 32.dp, vertical = 4.dp),
            )
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun SummaryHeadline(s: PeriodSummary.Summary) {
    val regular = MaterialTheme.colorScheme.primary
    val exceptional = aagaaru.outflow
    val unclassified = MaterialTheme.colorScheme.outlineVariant
    val intro = rememberIntro(s.kind to s.spendPaise)
    Group {
        Column(Modifier.padding(16.dp).animateContentSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("${s.kind.label} · ${s.title}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                rupeesWhole(s.spendPaise),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics(mergeDescendants = true) { heading() },
            )
            Text(
                listOfNotNull(
                    "${s.count} spends",
                    if (s.months > 1) "${rupeesWhole(s.perMonthPaise)} a month" else null,
                    s.changePercent?.let { c -> (if (c > 0) "$c% more" else if (c < 0) "${-c}% less" else "Same") + " than ${s.compareLabel}" },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = when {
                    (s.changePercent ?: 0) > 10 -> aagaaru.outflow
                    (s.changePercent ?: 0) < -5 -> aagaaru.good
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            // Regular, exceptional and not yet sorted, as one split bar.
            val total = (s.regularPaise + s.exceptionalPaise + s.unclassifiedPaise).coerceAtLeast(1)
            Row(
                Modifier.fillMaxWidth().height(12.dp).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(6.dp))
                    .semantics {
                        contentDescription = "Regular ${rupeesWhole(s.regularPaise)}, exceptional ${rupeesWhole(s.exceptionalPaise)}, " +
                            "not sorted ${rupeesWhole(s.unclassifiedPaise)}"
                    },
            ) {
                listOf(s.regularPaise to regular, s.exceptionalPaise to exceptional, s.unclassifiedPaise to unclassified).forEach { (v, c) ->
                    val w = v.toFloat() / total * intro
                    if (w > 0f) Box(Modifier.weight(w).height(12.dp).background(c, RoundedCornerShape(6.dp)))
                }
                val rest = 1f - intro
                if (rest > 0.001f) Spacer(Modifier.weight(rest))
            }
            val legend: @Composable () -> Unit = {
                Legend(regular, "Regular", s.regularPaise)
                Legend(exceptional, "Exceptional", s.exceptionalPaise)
                if (s.unclassifiedPaise > 0) Legend(unclassified, "Review", s.unclassifiedPaise)
            }
            // Wraps to the next line on a narrow screen or with large text (A14), so no word breaks.
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) { legend() }
            Row(Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("Money in", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(rupeesWhole(s.moneyInPaise), color = aagaaru.good)
                }
                Column(Modifier.weight(1f)) {
                    Text("Left over", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(rupeesWhole(s.netPaise), color = if (s.netPaise >= 0) aagaaru.good else aagaaru.outflow)
                }
            }
        }
    }
}

@Composable
private fun Legend(color: androidx.compose.ui.graphics.Color, label: String, paise: Long) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(10.dp).height(10.dp).background(color, RoundedCornerShape(3.dp)))
        Spacer(Modifier.width(4.dp))
        Text("$label ${rupeesWhole(paise)}", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun SummaryShares(s: PeriodSummary.Summary) {
    Group {
        if (s.top.isEmpty()) {
            GroupRow("No spends yet", "", divider = false)
        } else {
            val top = s.top.maxOf { it.paise }.coerceAtLeast(1)
            s.top.forEach { share ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    CategoryBadge(share.name, 32.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row {
                            Text(share.name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${rupeesWhole(share.paise)} · ${share.percent}%", style = MaterialTheme.typography.bodySmall)
                        }
                        ShareBar(share.paise.toFloat() / top, categoryColor(share.name))
                    }
                }
            }
        }
    }
}

/** Money in (S35): salary, refunds and cashback for a month, with six months beside it. */
@Composable
fun MoneyInScreen(
    state: MoneyInState,
    zone: ZoneId,
    onMonth: (YearMonth) -> Unit,
    onOpen: (TransactionEntity) -> Unit,
    modifier: Modifier = Modifier,
    /** #110: the day Don's month starts, shown here with a link to change it. */
    monthStartDay: Int = 1,
    onChangeMonthStart: () -> Unit = {},
) {
    LazyColumn(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("money-in")) {
        item { LargeTitle(stringResource(R.string.money_in_title)) }
        item { MonthSwitcher(state.month, onMonth) }
        item {
            val range = com.inbakumar.finance.core.period.FinMonth.rangeLabel(state.month, monthStartDay)
            Text(
                (if (range != null) "Your month: $range" else "Your month runs 1st to last day") + " · Change",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth().clickable(onClick = onChangeMonthStart).heightIn(min = Space.minTouch)
                    .padding(horizontal = 20.dp).wrapContentHeight(),
            )
        }
        item {
            Group {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconTile(Icons.Rounded.Savings, aagaaru.good, 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(rupeesWhole(state.totalPaise), style = MaterialTheme.typography.headlineSmall, color = aagaaru.good)
                        Text("${state.rows.size} credits this month", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (state.groups.isNotEmpty()) {
                    val top = state.groups.maxOf { it.second }.coerceAtLeast(1)
                    state.groups.forEachIndexed { i, (name, paise) ->
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row {
                                Text(name, modifier = Modifier.weight(1f))
                                Text(rupeesWhole(paise), style = MaterialTheme.typography.bodySmall)
                            }
                            ShareBar(paise.toFloat() / top, if (i == 0) aagaaru.good else aagaaru.good.copy(alpha = 0.55f))
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
        if (state.trend.any { it.totalPaise > 0 }) {
            item { SectionLabel(stringResource(R.string.money_in_six_months)) }
            item {
                Group {
                    TrendChart(
                        totals = state.trend.map { it.totalPaise },
                        labels = trendLabels(state.trend.map { it.month }),
                        averagePaise = state.trend.map { it.totalPaise }.average().toLong(),
                        color = aagaaru.good,
                        modifier = Modifier.padding(8.dp),
                        onOpen = { i -> onMonth(state.trend[i].month) },
                        openLabel = "Show month",
                        months = state.trend.map { it.month },
                    )
                }
            }
        }
        // #125: the list's heading names its month, so a month picked on the chart can't be mistaken for it.
        item { SectionLabel(stringResource(R.string.money_in_entries_of, monthTitle(state.month))) }
        item {
            Text(
                stringResource(R.string.money_in_rule),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }
        if (state.leftOutCount > 0) {
            item {
                // #120: what was left out, so a credit never disappears without a word.
                Text(
                    "Left out as your own transfers: ${state.leftOutCount} " + (if (state.leftOutCount == 1) "entry" else "entries") +
                        ", ${rupeesWhole(state.leftOutPaise)}. Open one in Spends and set it back to Income if it was money in.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp).testTag("money-in-left-out"),
                )
            }
        }
        when {
            state.loading -> item { Group { GroupRow(stringResource(R.string.summary_loading), "", divider = false) } }
            state.rows.isEmpty() -> item { Group { GroupRow(stringResource(R.string.money_in_none), "", divider = false) } }
            else -> item {
                Group {
                    state.rows.forEachIndexed { i, t ->
                        TransactionRow(t, zone, divider = i < state.rows.lastIndex, onClick = { onOpen(t) })
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

/**
 * My AI (#85, #94, A9): the user's own assistant, ChatGPT or Claude for now, any app later. Off by
 * default. Nothing is sent by Aagaaru itself (it has no internet permission): the user reads the
 * text, then Android hands it to the AI app they picked.
 */
@Composable
fun MyAiScreen(
    state: MyAiState,
    figures: String?,
    onOn: (Boolean) -> Unit,
    onApp: (AiShare.App) -> Unit,
    onAutomation: (Boolean) -> Unit,
    onNeedText: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var question by rememberSaveable { mutableStateOf(AiShare.DEFAULT_QUESTION) }
    LaunchedEffect(state.on) { if (state.on) onNeedText() }
    Column(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).verticalScroll(rememberScrollState()).testTag("my-ai"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LargeTitle(stringResource(R.string.my_ai_title))
        Group {
            Row(
                Modifier.fillMaxWidth().heightIn(min = Space.minTouch).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconTile(Icons.Rounded.AutoAwesome, MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.my_ai_switch))
                    Text(
                        stringResource(R.string.my_ai_switch_detail),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = state.on, onCheckedChange = onOn, modifier = Modifier.testTag("my-ai-switch"))
            }
        }
        if (state.on) {
            SectionLabel(stringResource(R.string.my_ai_which))
            Group {
                AiShare.App.entries.forEach { app ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = Space.minTouch)
                            .selectable(selected = state.app == app, onClick = { onApp(app) }, role = Role.RadioButton)
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = state.app == app, onClick = null)
                        Spacer(Modifier.width(8.dp))
                        Text(app.label)
                    }
                }
            }
            SectionLabel(stringResource(R.string.my_ai_preview))
            Group {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = question,
                        onValueChange = { question = it },
                        label = { Text(stringResource(R.string.my_ai_question)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val text = figures?.let { AiShare.prompt(question, it) }
                    Text(
                        text ?: stringResource(R.string.summary_loading),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
                            .padding(12.dp)
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState())
                            .testTag("ai-preview"),
                    )
                    Text(
                        stringResource(R.string.my_ai_preview_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = { text?.let { sendToAi(context, state.app, it) } },
                        enabled = text != null,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.my_ai_send, state.app.label)) }
                }
            }
            SectionLabel(stringResource(R.string.my_ai_automation))
            Group {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = Space.minTouch).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.my_ai_automation_switch))
                        Text(
                            stringResource(R.string.my_ai_automation_detail),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = state.automation, onCheckedChange = onAutomation)
                }
            }
        }
        Text(
            stringResource(R.string.my_ai_privacy),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 32.dp, vertical = 4.dp),
        )
        Spacer(Modifier.height(24.dp))
    }
}

/**
 * Hands [text] to the picked AI app, or to Android's share sheet for "another app" or when that
 * app isn't installed. The user still presses Send inside the AI app.
 */
fun sendToAi(context: Context, app: AiShare.App, text: String) {
    val base = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    val direct = app.packageName?.let { Intent(base).setPackage(it) }
    try {
        context.startActivity(direct ?: Intent.createChooser(base, null))
    } catch (_: ActivityNotFoundException) {
        context.startActivity(Intent.createChooser(base, null))
    }
}

private data class Faq(val question: Int, val answer: Int)

private val FAQS = listOf(
    Faq(R.string.faq_sms_q, R.string.faq_sms_a),
    Faq(R.string.faq_missed_q, R.string.faq_missed_a),
    Faq(R.string.faq_internet_q, R.string.faq_internet_a),
    Faq(R.string.faq_backup_q, R.string.faq_backup_a),
    Faq(R.string.faq_ai_q, R.string.faq_ai_a),
    Faq(R.string.faq_regular_q, R.string.faq_regular_a),
    Faq(R.string.faq_screenshot_q, R.string.faq_screenshot_a),
    Faq(R.string.faq_pay_q, R.string.faq_pay_a),
    Faq(R.string.faq_worth_q, R.string.faq_worth_a),
    Faq(R.string.faq_teach_q, R.string.faq_teach_a),
    Faq(R.string.faq_compare_q, R.string.faq_compare_a),
    Faq(R.string.faq_refunds_q, R.string.faq_refunds_a),
    Faq(R.string.faq_health_q, R.string.faq_health_a),
)

/** Help (A10): short answers, the last problem report to copy, and a way to send feedback. */
@Composable
fun HelpScreen(version: String, problemReport: String?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var open by rememberSaveable { mutableStateOf(-1) }
    var copied by remember { mutableStateOf(false) }
    LazyColumn(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("help")) {
        item { LargeTitle(stringResource(R.string.help_title)) }
        item { SectionLabel(stringResource(R.string.help_questions)) }
        item {
            Group {
                FAQS.forEachIndexed { i, f ->
                    val isOpen = open == i
                    Column(
                        Modifier.fillMaxWidth().clickable { open = if (isOpen) -1 else i }
                            .heightIn(min = Space.minTouch).padding(horizontal = 16.dp, vertical = 12.dp)
                            .animateContentSize(),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.AutoMirrored.Rounded.HelpOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(f.question), modifier = Modifier.weight(1f))
                            Icon(if (isOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null)
                        }
                        if (isOpen) {
                            Text(
                                stringResource(f.answer),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 34.dp, top = 6.dp),
                            )
                        }
                    }
                }
            }
        }
        item { SectionLabel(stringResource(R.string.help_problem)) }
        item {
            Group {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconTile(Icons.Rounded.BugReport, aagaaru.warn)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            stringResource(if (problemReport == null) R.string.help_no_problem else R.string.help_has_problem),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (problemReport != null) {
                        OutlinedButton(onClick = {
                            val cm = context.getSystemService(ClipboardManager::class.java)
                            cm?.setPrimaryClip(ClipData.newPlainText("Aagaaru report", problemReport))
                            copied = true
                        }) { Text(stringResource(if (copied) R.string.help_copied else R.string.help_copy)) }
                    }
                }
            }
        }
        item { SectionLabel(stringResource(R.string.help_feedback)) }
        item {
            Group {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.help_feedback_detail),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(onClick = {
                        val body = "Aagaaru $version on ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}, " +
                            "Android ${android.os.Build.VERSION.RELEASE}\n\nMy feedback:\n"
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Aagaaru feedback")
                            putExtra(Intent.EXTRA_TEXT, body)
                        }
                        context.startActivity(Intent.createChooser(send, null))
                    }) { Text(stringResource(R.string.help_send_feedback)) }
                }
            }
        }
        item {
            Text(
                "Aagaaru $version",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 32.dp, vertical = 16.dp),
            )
        }
    }
}
