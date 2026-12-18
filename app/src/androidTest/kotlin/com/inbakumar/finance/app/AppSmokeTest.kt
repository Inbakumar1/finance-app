package com.inbakumar.finance.app

import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import com.inbakumar.finance.app.budget.BudgetCheckWorker
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Starts the real app on an emulator with no screen lock, opens every tab, and runs the
 * background check once. Catches crashes that unit tests can't.
 */
@RunWith(AndroidJUnit4::class)
class AppSmokeTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String) {
        try {
            compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        } catch (e: ComposeTimeoutException) {
            throw AssertionError("\"$text\" never showed. Screen was:\n" + compose.onRoot().printToString(), e)
        }
    }

    private fun has(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    /**
     * The lock stays open for 60 seconds after leaving the app (by design), so a test that
     * starts soon after another may find it already open.
     */
    private fun openApp() {
        compose.waitUntil(10_000) { has("Aagaaru is locked") || has("No transactions yet") }
        if (has("Aagaaru is locked")) compose.onNodeWithText("Continue without a lock").performClick()
        waitFor("No transactions yet")
    }

    @Test
    fun opensEveryTab() {
        openApp()

        compose.onAllNodesWithText("Bills").onFirst().performClick()
        waitFor("No bills yet")
        compose.onAllNodesWithText("Budgets").onFirst().performClick()
        waitFor("No budgets yet")
        compose.onAllNodesWithText("Report").onFirst().performClick()
        waitFor("What went wrong")
        compose.onAllNodesWithText("Review").onFirst().performClick()
        waitFor("Nothing to review.")
        compose.onAllNodesWithText("Today").onFirst().performClick()
        compose.onNodeWithText("Import backup file").performClick()
        waitFor("Choose backup file")
        compose.onAllNodesWithText("Aagaaru is locked").assertCountEquals(0)
    }

    /** Types into the add-bill form on a real device, saves, then deletes it again. */
    @Test
    fun addAndDeleteABill() {
        openApp()
        compose.onAllNodesWithText("Bills").onFirst().performClick()
        waitFor("Add a bill")
        compose.onNodeWithText("Add a bill").performClick()
        compose.onNodeWithText("Name").performTextInput("Water bill")
        compose.onNodeWithText("Amount in rupees (optional)").performTextInput("450")
        compose.onNodeWithText("Due day of the month (1 to 31)").performTextInput("35")
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNodeWithText("35").performTextReplacement("7")
        compose.onNodeWithText("Save").assertIsEnabled().performClick()
        waitFor("Water bill")
        compose.onNodeWithText("Water bill").performClick()
        compose.onNodeWithText("Delete this bill").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Water bill").fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun backgroundCheckRunsWithAnEmptyDatabase() = runBlocking {
        val worker = TestListenableWorkerBuilder<BudgetCheckWorker>(compose.activity.application).build()
        assertEquals(ListenableWorker.Result.success(), worker.doWork())
    }
}
