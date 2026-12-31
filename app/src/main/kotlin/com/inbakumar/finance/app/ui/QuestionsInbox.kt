package com.inbakumar.finance.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.inbakumar.finance.core.questions.Question
import com.inbakumar.finance.core.questions.QuestionKind

/**
 * UI3 (0.18.0): one Questions inbox for everything that waits on Don: questions about entries
 * (doubtful email entries, unknown shops, double charges, fees and the rest), possible duplicates,
 * bank SMS not understood, bills due soon and SMS reading that has stopped. Each opens where it is
 * answered; nothing changes until he answers, and an answer is remembered.
 */
@Composable
fun QuestionsInboxScreen(
    questions: List<Question>,
    duplicates: Int,
    notUnderstood: Int,
    billsDue: Int,
    smsStale: Boolean,
    onAnswer: (Question, String) -> Unit,
    onDuplicates: () -> Unit,
    onSms: () -> Unit,
    onBills: () -> Unit,
    onReadSms: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val others = buildList {
        if (duplicates > 0) add(Triple(if (duplicates == 1) "1 possible duplicate" else "$duplicates possible duplicates", "Check which entries are the same money", onDuplicates))
        if (notUnderstood > 0) add(Triple(if (notUnderstood == 1) "1 bank SMS not understood" else "$notUnderstood bank SMS not understood", "Teach Aagaaru what they are", onSms))
        if (billsDue > 0) add(Triple(if (billsDue == 1) "1 bill due soon or late" else "$billsDue bills due soon or late", "Open bills", onBills))
        if (smsStale) add(Triple("Bank SMS not read for over a day", "Read them now", onReadSms))
    }
    val total = questions.size + others.size
    LazyColumn(
        modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("questions-inbox"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { LargeTitle("Questions") }
        item {
            Text(
                if (total == 0) "Nothing needs you. New questions show here as entries come in." else if (total == 1) "1 thing needs you" else "$total things need you",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
        if (others.isNotEmpty()) item {
            Group {
                others.forEachIndexed { i, (title, sub, open) -> GroupRow(title, "Open", subtitle = sub, divider = i < others.lastIndex, onClick = open) }
            }
        }
        if (questions.isNotEmpty()) {
            item { SectionLabel("About your entries") }
            items(questions, key = { it.key }) { q ->
                Group {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(kindLabel(q.kind), style = MaterialTheme.typography.labelMedium, color = aagaaru.gold)
                        Text(q.title, style = MaterialTheme.typography.titleSmall)
                        Text(q.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            q.answers.forEach { a -> OutlinedButton(onClick = { onAnswer(q, a.code) }) { Text(a.label) } }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(88.dp)) }
    }
}

private fun kindLabel(k: QuestionKind): String = when (k) {
    QuestionKind.FUTURE_DATE -> "Date"
    QuestionKind.SAME_SPEND_TWICE -> "Entered twice?"
    QuestionKind.SPEND_OR_TRANSFER -> "Spend or transfer"
    QuestionKind.UNUSUAL_CATEGORY -> "Category"
    QuestionKind.BIG_SPEND -> "Big spend"
    QuestionKind.SHOP_CATEGORY -> "New shop"
    QuestionKind.DOUBLE_CHARGE -> "Charged twice?"
    QuestionKind.FEE -> "Fee"
    QuestionKind.SALARY -> "Money in"
    QuestionKind.EMAIL_REVIEW -> "From email"
    QuestionKind.UNKNOWN_SHOP -> "Unknown shop"
    QuestionKind.FOREIGN -> "Foreign spend"
    QuestionKind.DEBIT_CARD -> "Debit card"
}
