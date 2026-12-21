package com.inbakumar.finance.app

import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
    /** The on-phone welcome (#101) is skipped here; WalkThroughTest pictures it. */
    @get:Rule(order = 0) val skipWelcome = SkipWelcome()
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String) {
        try {
            compose.waitUntil(10_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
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
        compose.waitUntil(10_000) { has("Aagaaru is locked") || has("Welcome to Aagaaru") }
        if (has("Aagaaru is locked")) compose.onNodeWithText("Continue without a lock").performClick()
        waitFor("Welcome to Aagaaru")
    }

    /** Opens the side menu and taps [name] in it (Home's cards use some of the same words). */
    private fun menu(name: String) {
        compose.onNodeWithContentDescription("Open menu").performClick()
        compose.onNode(hasText(name) and hasAnyAncestor(hasTestTag("drawer")) and hasClickAction()).performScrollTo().performClick()
        compose.waitForIdle()
    }

    @Test
    fun opensEveryScreenFromTheMenu() {
        openApp()

        menu("Bills")
        waitFor("No bills yet")
        menu("Budgets")
        waitFor("No budgets yet")
        menu("Monthly report")
        waitFor("What went wrong")
        menu("Review duplicates")
        waitFor("Nothing to review.")
        menu("Expenses")
        waitFor("No counted spends")
        menu("Spends")
        waitFor("No transactions this month.")
        menu("Categories")
        waitFor("Categories appear here")
        menu("Accounts")
        waitFor("Accounts appear here")
        menu("Bank SMS")
        waitFor("Add spends from bank SMS")
        menu("Best card to use")
        waitFor("Shop name")
        // No card rules on a fresh install: the page asks for the rules file, below the fold on a small screen.
        val page = hasTestTag("best-card")
        try {
            compose.waitUntil(15_000) { runCatching { compose.onNode(page).performScrollToNode(hasText("Choose card rules file")) }.isSuccess }
        } catch (e: ComposeTimeoutException) {
            throw AssertionError("\"Choose card rules file\" never showed. Screen was:\n" + compose.onRoot().printToString(), e)
        }
        menu("Subscriptions")
        waitFor("No subscriptions found yet")
        menu("Settings")
        waitFor("Allow screenshots")
        menu("Home")
        // Home now opens with the setup and SMS cards, so on a small screen the import button is below the fold.
        compose.waitUntil(15_000) {
            runCatching { compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Import backup file")) }.isSuccess
        }
        compose.onNodeWithText("Import backup file").performClick()
        waitFor("Choose backup file")
        compose.onAllNodesWithText("Aagaaru is locked").assertCountEquals(0)
    }

    /** Types into the add-bill form on a real device, saves, then deletes it again. */
    @Test
    fun addAndDeleteABill() {
        openApp()
        menu("Bills")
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

    /** The category editor on a real device (#79, #80): add with an icon and colour, rename, then delete. */
    @Test
    fun addRenameAndDeleteACategory() {
        openApp()
        menu("Categories")
        waitFor("New category")
        compose.onNodeWithText("New category").performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(hasTestTag("category-editor")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Name").performTextInput("Pets")
        compose.onNodeWithContentDescription("Colour 3").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Icon pets").performScrollTo().performClick()
        compose.onNodeWithText("Save").performClick()
        waitFor("tap to edit")
        compose.onNode(hasText("Pets") and hasClickAction()).performClick()
        compose.onNode(hasSetTextAction() and hasText("Pets")).performTextReplacement("Pet care")
        compose.onNodeWithText("Save").performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("Pet care") and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(hasText("Pet care") and hasClickAction()).performClick()
        compose.onNodeWithText("Delete this category").performScrollTo().performClick()
        compose.waitUntil(10_000) { compose.onAllNodes(hasText("Pet care") and hasClickAction()).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun backgroundCheckRunsWithAnEmptyDatabase() = runBlocking {
        val worker = TestListenableWorkerBuilder<BudgetCheckWorker>(compose.activity.application).build()
        assertEquals(ListenableWorker.Result.success(), worker.doWork())
    }
}
