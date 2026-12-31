package com.inbakumar.finance.app.ui

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.inbakumar.finance.core.ai.AiShare
import com.inbakumar.finance.core.insights.MonthTotal
import com.inbakumar.finance.core.insights.PeriodSummary
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.YearMonth

/** Pictures, taps and accessibility checks for the 0.9.0 screens. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-hdpi", application = Application::class)
class Screen09Test {
    private val compose = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(RegisterHostActivity()).around(compose)
    private val zone = SampleData.zone

    private fun shot(name: String, content: @Composable () -> Unit) {
        compose.setContent { FinanceTheme { Surface(color = MaterialTheme.colorScheme.background) { content() } } }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    /** Every control that can be pressed says what it is, for TalkBack (A14). */
    private fun assertClickablesLabelled() {
        val nodes = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick), useUnmergedTree = false)
            .fetchSemanticsNodes()
        nodes.forEach { n ->
            val c = n.config
            val labelled = !c.getOrNull(SemanticsProperties.Text).isNullOrEmpty() ||
                !c.getOrNull(SemanticsProperties.ContentDescription).isNullOrEmpty() ||
                !c.getOrNull(SemanticsProperties.EditableText)?.text.isNullOrEmpty() ||
                c.getOrNull(SemanticsProperties.Role) != null
            assertTrue("A control has no label: $c", labelled)
        }
    }

    private val today = LocalDate.of(2026, 12, 21)
    private val summaries = PeriodSummary.build(
        (0 until 400).map { i ->
            val d = today.minusDays(i.toLong())
            PeriodSummary.Entry(
                timeMillis = d.atTime(12, 0).atZone(zone).toInstant().toEpochMilli(),
                amountPaise = (200 + (i * 37) % 900) * 100L,
                spend = i % 9 != 0, moneyIn = i % 9 == 0,
                category = listOf("Food", "Groceries", "Fuel", "Shopping", "Travel")[i % 5],
                regularity = if (i % 4 == 0) "EXCEPTIONAL" else "REGULAR",
                merchant = "Shop ${i % 7}",
            )
        },
        today, zone,
    )

    @Test fun summary() {
        shot("50-summary") { SummaryScreen(summaries, aiOn = false, onAskAi = {}, onTurnOnAi = {}, onPdf = {}) }
        compose.onNodeWithText("Last year").performClick()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/51-summary-last-year.png")
        assertClickablesLabelled()
    }

    @Test fun moneyIn() {
        val month = YearMonth.of(2026, 12)
        val rows = SampleData.transactionsState.rows.take(3).map { it.copy(kind = "INCOME") }
        shot("52-money-in") {
            MoneyInScreen(
                MoneyInState(
                    loading = false, month = month, rows = rows,
                    groups = listOf("Salary" to 85_000_00L, "Refunds" to 2_400_00L, "Cashback" to 310_00L),
                    totalPaise = 87_710_00,
                    trend = (5 downTo 0).map { MonthTotal(month.minusMonths(it.toLong()), (80_000L + it * 3_000) * 100) },
                ),
                zone, onMonth = {}, onOpen = {},
            )
        }
        assertClickablesLabelled()
    }

    @Test fun myAi() {
        shot("53-my-ai") {
            MyAiScreen(
                MyAiState(on = true, app = AiShare.App.CLAUDE),
                figures = PeriodSummary.asText(summaries),
                onOn = {}, onApp = {}, onAutomation = {}, onNeedText = {},
            )
        }
        assertClickablesLabelled()
    }

    @Test fun help() {
        shot("54-help") { HelpScreen("0.9.0", problemReport = null) }
        compose.onNodeWithText("Does my data go online?").performClick()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/55-help-open.png")
        assertClickablesLabelled()
    }

    // Large text (A14): the screens still lay out at twice the font size.
    @Config(fontScale = 2.0f)
    @Test fun homeLargeText() {
        shot("56-home-large-text") {
            HomeScreen(
                SampleData.homeState, zone, onViewCharts = {}, onManageBudgets = {}, onViewTransactions = {}, onOpenTransaction = {},
                onCash = {}, onAccounts = {}, onViewBills = {}, onBillPaid = {}, onImport = {}, onReview = {},
            )
        }
        assertClickablesLabelled()
    }

    // E11 (1.1.1): Tamil at twice the font size, the hardest case for long words; every tap still has a name.
    @Config(fontScale = 2.0f, qualifiers = "ta-w393dp-h852dp-hdpi")
    @Test fun homeTamilLargeText() {
        shot("58-home-tamil-large-text") {
            HomeScreen(
                SampleData.homeState, zone, onViewCharts = {}, onManageBudgets = {}, onViewTransactions = {}, onOpenTransaction = {},
                onCash = {}, onAccounts = {}, onViewBills = {}, onBillPaid = {}, onImport = {}, onReview = {},
            )
        }
        assertClickablesLabelled()
    }

    @Config(fontScale = 2.0f, qualifiers = "ta-w393dp-h852dp-hdpi")
    @Test fun summaryTamilLargeText() = shot("59-summary-tamil-large-text") {
        SummaryScreen(summaries, aiOn = true, onAskAi = {}, onTurnOnAi = {}, onPdf = {})
    }

    @Config(fontScale = 2.0f)
    @Test fun summaryLargeText() = shot("57-summary-large-text") {
        SummaryScreen(summaries, aiOn = true, onAskAi = {}, onTurnOnAi = {}, onPdf = {})
    }
}
