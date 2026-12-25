package com.inbakumar.finance.app

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.swipeDown
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Don's phone condition: a full-size backup file (made-up data, real shape) picked through the
 * system file picker, imported into the encrypted database, then every screen opened and
 * scrolled. Each test starts with a cleared app (test orchestrator), like a first install.
 */
@RunWith(AndroidJUnit4::class)
class BigImportTest {
    // SMS reading on, as on Don's phone once he allows it; the emulator's inbox has no bank SMS.
    @get:Rule(order = 0) val sms: GrantPermissionRule =
        GrantPermissionRule.grant(android.Manifest.permission.READ_SMS, android.Manifest.permission.RECEIVE_SMS)
    @get:Rule(order = 1) val skipWelcome = SkipWelcome()
    @get:Rule(order = 2) val compose = createAndroidComposeRule<MainActivity>()
    private lateinit var backup: File
    private var transactions = 0

    @Before fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        backup = File(context.cacheDir, "Backup(test).csv")
        transactions = SyntheticCsvBackup.write(backup, LocalDate.now(ZoneId.of("Asia/Kolkata")))
        Log.i(TAG, "synthetic backup: ${backup.length()} bytes, $transactions transactions")
        Intents.init()
        // The system picker hands back the made-up backup, as if Don picked it.
        intending(hasAction(Intent.ACTION_OPEN_DOCUMENT))
            .respondWith(Instrumentation.ActivityResult(Activity.RESULT_OK, Intent().setData(Uri.fromFile(backup))))
    }

    @After fun tearDown() {
        Intents.release()
        backup.delete()
    }

    private fun has(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    private fun waitFor(text: String, millis: Long = 15_000) {
        try {
            compose.waitUntil(millis) { has(text) }
        } catch (e: ComposeTimeoutException) {
            throw AssertionError("\"$text\" never showed. Screen was:\n" + compose.onRoot().printToString(), e)
        }
    }

    /** Opens the side menu and taps [name] in it; a category can have the same name as a menu item. */
    private fun menu(name: String) {
        compose.onNodeWithContentDescription("Open menu").performClick()
        compose.onNode(hasText(name) and hasAnyAncestor(hasTestTag("drawer")) and hasClickAction()).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun scrollAll() = repeat(6) {
        compose.onRoot().performTouchInput { swipeUp() }
        compose.waitForIdle()
    }

    @Test
    fun importsAFullSizeBackupThroughThePickerAndOpensEveryScreen() {
        compose.waitUntil(15_000) { has("Aagaaru is locked") || has("Welcome to Aagaaru") }
        if (has("Aagaaru is locked")) compose.onNodeWithText("Continue without a lock").performClick()
        waitFor("Welcome to Aagaaru")
        // On a small screen the import button sits below the setup card, so scroll to it before tapping.
        // A slow emulator can still be settling Home's cards when the tap lands, so tap again if the
        // import page hasn't opened (up to three tries) before failing.
        for (attempt in 1..3) {
            if (has("Choose backup file")) break
            compose.waitUntil(15_000) {
                runCatching { compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Import backup file")) }.isSuccess
            }
            compose.waitForIdle()
            compose.onNodeWithText("Import backup file").performClick()
            val opened = runCatching {
                compose.waitUntil(8_000) { has("Choose backup file") }
            }.isSuccess
            if (opened || attempt == 3) break
        }
        waitFor("Choose backup file")

        val started = System.currentTimeMillis()
        compose.onNodeWithText("Choose backup file").performClick()
        waitFor("Possible duplicates to review", millis = 240_000)
        // Checked from the recorded intents, not Intents.intended(): that waits for window focus,
        // which the emulator sometimes gives late after the picker returns (a test-only stall).
        assertTrue("file picker not opened", Intents.getIntents().any { it.action == Intent.ACTION_OPEN_DOCUMENT })
        Log.i(TAG, "import took ${System.currentTimeMillis() - started} ms")
        assertTrue("import summary missing", has("%,d".format(transactions)))
        assertTrue("import failed", !has("Import stopped"))

        // Home's Expenses card opens the charts, in all three views.
        menu("Home")
        // The health banner and setup card sit above the Expenses card, so scroll down to it first.
        // 1.1.0: Home's month-by-month card moved to Insights; the expense overview stays on Home.
        compose.waitUntil(30_000) {
            runCatching { compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Expense overview")) }.isSuccess
        }
        waitFor("Expense overview")
        compose.onNodeWithText("Expense overview").performClick()
        waitFor(" spends", millis = 30_000)
        compose.onNodeWithText("Bars").performClick(); compose.waitForIdle()
        compose.onNodeWithText("List").performClick(); compose.waitForIdle(); scrollAll()

        menu("Transactions")
        waitFor("transactions ·", millis = 30_000)
        // Search sits at the top of the list, so type before scrolling.
        compose.onNode(hasSetTextAction()).performTextInput("zzq")
        waitFor("found", millis = 30_000); scrollAll()

        // The + button hides while the list scrolls down; scrolling up brings it back.
        // Start the swipe inside the list, below the top bar.
        compose.onRoot().performTouchInput { swipeDown(startY = height * 0.35f, endY = height * 0.8f) }
        compose.waitForIdle()
        compose.waitUntil(5_000) { compose.onAllNodesWithContentDescription("Add a spend").fetchSemanticsNodes().isNotEmpty() }
        // The + button opens Add transaction: pick a type that needs no category, type 250 on the keypad, save.
        compose.onNodeWithContentDescription("Add a spend").performClick()
        waitFor("Add transaction")
        compose.onNodeWithText("Expense").performClick()
        compose.onNodeWithText("Cash received").performClick()
        compose.onNodeWithText("₹ Amount").performClick()
        listOf("2", "5", "0").forEach { k -> compose.onNode(hasText(k) and hasAnyAncestor(hasTestTag("keypad"))).performClick() }
        compose.onNodeWithText("OK").performClick()
        compose.onNodeWithText("Save & close").performClick()
        waitFor("Cash received saved")

        menu("Bills")
        // With found bills, "Add a bill" sits below them; the list's first section shows at once.
        waitFor("COMING UP"); scrollAll()
        menu("Budgets")
        waitFor("Set budgets from history")
        // The button turns on once the screen has counted the imported spends; wait for that.
        compose.waitUntil(20_000) {
            compose.onAllNodesWithText("Set budgets from history").fetchSemanticsNodes()
                .any { !it.config.contains(SemanticsProperties.Disabled) }
        }
        compose.onNodeWithText("Set budgets from history").assertIsEnabled().performClick()
        // The monthly budget card sits on top, so the category total can be below the screen: scroll to it.
        fun budgetTotalShown(): Boolean = runCatching {
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("of ₹", substring = true)); true
        }.getOrDefault(false)
        try {
            compose.waitUntil(20_000) { budgetTotalShown() || has("Not enough history") }
        } catch (e: ComposeTimeoutException) {
            // A tap that lands while the list is still settling can be lost on a slow emulator; tap once more.
            compose.onNodeWithText("Set budgets from history").performClick()
        }
        compose.waitUntil(60_000) { budgetTotalShown() }; scrollAll()
        menu("Monthly report")
        waitFor("Spent", millis = 60_000); scrollAll()
        menu("Review duplicates")
        compose.waitForIdle(); scrollAll()
        menu("Categories")
        waitFor("Counted in reports"); scrollAll()
        menu("Accounts")
        waitFor("transactions · last"); scrollAll()
        menu("Bank SMS")
        waitFor("Read new SMS now")
        compose.onNodeWithText("Read new SMS now").performClick()
        waitFor("Every bank SMS with an amount was read.")

        menu("Home")
        // 1.1.0: Home's month-by-month card moved to Insights; the expense overview stays on Home.
        compose.waitUntil(30_000) {
            runCatching { compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Expense overview")) }.isSuccess
        }
        waitFor("Expense overview")
        // Budgets were set above, so Home's expense overview shows how much of the budget is used (0.18.0).
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Expense overview"))
        compose.waitUntil(10_000) { has("of the budget used") }
        scrollAll()
        assertTrue("no crash note expected", !has("closed unexpectedly"))
        Log.i(TAG, "all screens opened after a full-size import")
    }

    private companion object { const val TAG = "BigImportTest" }
}
