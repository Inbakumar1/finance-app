package com.inbakumar.finance.app.ui

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.inbakumar.finance.core.insights.InsightLine
import com.inbakumar.finance.core.questions.QAnswer
import com.inbakumar.finance.core.questions.Question
import com.inbakumar.finance.core.questions.QuestionFinder
import com.inbakumar.finance.core.questions.QuestionKind
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.rules.RuleChain
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.YearMonth

/** Pictures and taps for the 0.8.0 screens: Questions, Insights, monthly chart, category editor, month chips. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-hdpi", application = Application::class)
class Screen08Test {
    private val compose = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(RegisterHostActivity()).around(compose)
    private val zone = SampleData.zone
    private val thisMonth = YearMonth.of(2026, 12)

    private fun shot(name: String, content: @Composable () -> Unit) {
        compose.setContent { FinanceTheme { Surface(color = MaterialTheme.colorScheme.background) { content() } } }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    private val question = Question(
        key = "transfer:1", kind = QuestionKind.SPEND_OR_TRANSFER, entryId = 1L,
        title = "₹15,000 to a bank account: spend or transfer?",
        reason = "The bank message doesn't say whether this left your money or moved between your accounts.",
        answers = listOf(
            QAnswer(QuestionFinder.SPEND, "Spend"),
            QAnswer(QuestionFinder.TRANSFER, "Transfer"),
            QAnswer(QuestionFinder.CARD_BILL, "Card bill"),
        ),
    )

    @Test fun questionsCard() {
        var answered: String? = null
        shot("40-questions") { QuestionsCard(listOf(question)) { _, code -> answered = code } }
        compose.onNodeWithText("Transfer").performClick()
        assertEquals(QuestionFinder.TRANSFER, answered)
    }

    @Test fun insightsCard() = shot("41-insights") {
        InsightsCard(
            listOf(
                InsightLine(InsightLine.Kind.BUDGET, "₹12,400 left of this month's budget.", InsightLine.Tone.GOOD),
                InsightLine(InsightLine.Kind.PROJECTION, "At this pace the month ends near ₹61,000.", InsightLine.Tone.WARN),
                InsightLine(InsightLine.Kind.TOP_CATEGORY, "Food is the biggest share so far.", InsightLine.Tone.PLAIN),
            ),
        )
    }

    @Test fun combinationChart() {
        val splits = (11 downTo 0).map { back ->
            val m = thisMonth.minusMonths(back.toLong())
            MonthSplit(m, 40_000_00L + back * 1_000_00L, if (back % 3 == 0) 12_000_00L else 0L, 3_000_00L, 55_000_00L)
        }
        var picked: YearMonth? = null
        shot("42-combination-chart") { CombinationChart(splits, 50_000_00L, thisMonth, onMonth = { picked = it }) }
        compose.onNodeWithTag("combination-chart").performClick()
        assertEquals(true, picked != null)
    }

    @OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
    @Test fun categoryEditor() {
        var saved: CategoryEdit? = null
        compose.setContent {
            FinanceTheme {
                CategoryEditorDialog(
                    title = "Edit category", initial = CategoryEdit("Fuel", null, null), usedBy = 0,
                    onSave = { saved = it }, onDismiss = {}, onDelete = {},
                )
            }
        }
        compose.waitForIdle()
        captureScreenRoboImage("build/outputs/roborazzi/43-category-editor.png")
        compose.onNodeWithText("Delete this category").assertExists()
        compose.onNodeWithText("Save").performClick()
        assertEquals("Fuel", saved?.name)
    }

    @Test fun monthChips() {
        var month: YearMonth? = null
        shot("44-month-chips") {
            TransactionsScreen(SampleData.transactionsState, zone, onMonth = { month = it }, onQuery = {}, onOpen = {}, thisMonth = thisMonth)
        }
        compose.onNodeWithText("This month").assertExists()
        compose.onNodeWithText("Last month").performClick()
        assertEquals(thisMonth.minusMonths(1), month)
    }

    @Test fun chipLabels() {
        assertEquals("Oct", monthChipLabel(YearMonth.of(2026, 10), thisMonth))
        assertEquals("Dec 2025", monthChipLabel(YearMonth.of(2025, 12), thisMonth))
    }
}
