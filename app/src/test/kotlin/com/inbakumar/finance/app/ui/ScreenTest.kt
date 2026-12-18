package com.inbakumar.finance.app.ui

import android.app.Application
import android.content.pm.ActivityInfo
import androidx.activity.ComponentActivity
import androidx.test.core.app.ApplicationProvider
import org.junit.rules.ExternalResource
import org.robolectric.Shadows
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.rules.RuleChain
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Draws every screen with made-up data and checks the main taps. Pictures go to
 * build/outputs/roborazzi so they can be compared with the iOS-style design goal.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-hdpi", application = Application::class)
class ScreenTest {
    private val compose = createComposeRule()

    // The test screen host is registered here, so no test-only screen ships in the app Don installs.
    @get:Rule val rules: RuleChain = RuleChain.outerRule(RegisterHostActivity()).around(compose)
    private val zone = SampleData.zone

    private fun shot(name: String, content: @Composable () -> Unit) {
        compose.setContent {
            FinanceTheme { Surface(color = MaterialTheme.colorScheme.background) { content() } }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test fun lockScreen() = shot("01-lock") {
        LockScreen(lockAvailable = true, message = null, onUnlock = {}, onContinueUnlocked = {})
    }

    @Test fun todayWithData() = shot("02-today") {
        TodayScreen(SampleData.todayState, zone, onImport = {}, onReview = {}, onBills = {})
    }

    @Config(qualifiers = "+night")
    @Test fun todayDark() = shot("03-today-dark") {
        TodayScreen(SampleData.todayState, zone, onImport = {}, onReview = {}, onBills = {})
    }

    @Test fun todayEmpty() = shot("04-today-empty") {
        TodayScreen(TodayState(loading = false), zone, onImport = {}, onReview = {}, onBills = {})
    }

    @Test fun bills() = shot("05-bills") {
        BillsScreen(BillsState(SampleData.bills), zone, true, {}, {}, { _, _, _, _, _ -> }, {}, {})
    }

    @Test fun budgets() = shot("06-budgets") {
        BudgetsScreen(SampleData.budgets, hasTransactions = true, onSuggest = {}, onSave = { _, _ -> }, onRemove = {})
    }

    @Test fun report() = shot("07-report") {
        ReportScreen(SampleData.report, hasTransactions = true, onOpen = {}, onMonth = {})
    }

    @Test fun review() = shot("08-review") {
        ReviewScreen(SampleData.review, zone, onDecide = { _, _ -> }, onUndo = {})
    }

    @Test fun import() = shot("09-import") {
        ImportScreen(ImportUi.Idle, existingTransactions = 0, zone = zone, onPicked = {})
    }

    @Config(qualifiers = "+night")
    @Test fun billsDark() = shot("10-bills-dark") {
        BillsScreen(BillsState(SampleData.bills), zone, true, {}, {}, { _, _, _, _, _ -> }, {}, {})
    }

    // --- Taps ---

    @Test fun paidMarksTheRightBill() {
        var paid: Long? = null
        compose.setContent {
            FinanceTheme { BillsScreen(BillsState(SampleData.bills), zone, true, { paid = it }, {}, { _, _, _, _, _ -> }, {}, {}) }
        }
        compose.onAllNodesWithText("Paid")[0].performClick()
        assertEquals(1L, paid)
    }

    // The text field's blinking cursor never lets Compose go idle under Robolectric,
    // so these two tests drive the clock by hand.
    private fun step() = compose.mainClock.advanceTimeBy(600)

    @Test fun addBillNeedsAValidDueDay() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            FinanceTheme {
                BillsScreen(BillsState(emptyList()), zone, true, {}, {}, { _, _, _, _, _ -> }, {}, {})
            }
        }
        step()
        compose.onNodeWithText("Add a bill").performClick(); step()
        compose.onNodeWithText("Name").performTextInput("Water bill"); step()
        compose.onNodeWithText("Due day of the month (1 to 31)").performTextInput("35"); step()
        compose.onNodeWithText("Save").assertIsNotEnabled()
        captureScreenRoboImage("build/outputs/roborazzi/11-add-bill-dialog.png")
    }

    @Test fun addBillSaves() {
        compose.mainClock.autoAdvance = false
        var saved: List<Any?>? = null
        compose.setContent {
            FinanceTheme {
                BillsScreen(BillsState(emptyList()), zone, true, {}, {}, { id, n, r, d, m -> saved = listOf(id, n, r, d, m) }, {}, {})
            }
        }
        step()
        compose.onNodeWithText("Add a bill").performClick(); step()
        compose.onNodeWithText("Name").performTextInput("Water bill"); step()
        compose.onNodeWithText("Amount in rupees (optional)").performTextInput("450"); step()
        compose.onNodeWithText("Due day of the month (1 to 31)").performTextInput("7"); step()
        compose.onNodeWithText("3 months").performClick(); step()
        compose.onNodeWithText("Save").assertIsEnabled().performClick(); step()
        assertEquals(listOf(null, "Water bill", 450L, 7, 3), saved)
    }

    @Test fun sameSpendDecidesTheTopPair() {
        var decided: Pair<Long, Boolean>? = null
        compose.setContent {
            FinanceTheme { ReviewScreen(SampleData.review, zone, onDecide = { id, same -> decided = id to same }, onUndo = {}) }
        }
        compose.onAllNodesWithText("Same spend")[0].performClick()
        assertEquals(11L to true, decided)
    }

    @Test fun lockWithoutScreenLockOffersContinue() {
        var continued = false
        compose.setContent {
            FinanceTheme { LockScreen(lockAvailable = false, message = null, onUnlock = {}, onContinueUnlocked = { continued = true }) }
        }
        compose.onNodeWithText("Continue without a lock").performClick()
        assertEquals(true, continued)
    }
}

private class RegisterHostActivity : ExternalResource() {
    override fun before() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val info = ActivityInfo().apply {
            name = ComponentActivity::class.java.name
            packageName = app.packageName
        }
        Shadows.shadowOf(app.packageManager).addOrUpdateActivity(info)
    }
}
