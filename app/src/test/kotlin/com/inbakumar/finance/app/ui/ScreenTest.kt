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

import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.performClick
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

    private val noHomeTaps: @Composable (HomeState) -> Unit = { state ->
        HomeScreen(
            state, zone, onViewCharts = {}, onManageBudgets = {}, onViewTransactions = {}, onOpenTransaction = {},
            onCash = {}, onAccounts = {}, onViewBills = {}, onBillPaid = {}, onImport = {}, onReview = {},
        )
    }

    @Test fun homeWithData() = shot("02-home") { noHomeTaps(SampleData.homeState) }

    @Config(qualifiers = "+night")
    @Test fun homeDark() = shot("03-home-dark") { noHomeTaps(SampleData.homeState) }

    @Test fun homeEmpty() = shot("04-home-empty") { noHomeTaps(HomeState(loading = false)) }

    @Test fun homeLowerCards() {
        compose.setContent { FinanceTheme { Surface(color = MaterialTheme.colorScheme.background) { noHomeTaps(SampleData.homeState) } } }
        compose.onRoot().performTouchInput { swipeUp() }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/11-home-lower.png")
    }

    @Test fun expensesDonut() = shot("12-expenses") { ExpensesScreen(SampleData.expensesState, onMonth = {}, onCategory = {}) }

    @Test fun expensesBars() {
        compose.setContent {
            FinanceTheme { Surface(color = MaterialTheme.colorScheme.background) { ExpensesScreen(SampleData.expensesState, onMonth = {}, onCategory = {}) } }
        }
        compose.onNodeWithText("Bars").performClick()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/13-expenses-bars.png")
    }

    @Test fun categoryDetail() = shot("14-category") {
        CategoryDetailScreen(SampleData.categoryDetail, zone, onCategory = {}, onMonth = {}, onOpen = {})
    }

    @Test fun transactions() = shot("15-transactions") {
        TransactionsScreen(SampleData.transactionsState, zone, onMonth = {}, onQuery = {}, onOpen = {})
    }

    @Test fun categories() = shot("16-categories") { CategoriesScreen(SampleData.categoriesState, onAdd = {}, onCounted = { _, _ -> }) }

    @Test fun accounts() = shot("17-accounts") { AccountsScreen(SampleData.accountsState, zone) }

    @Test fun bankSms() = shot("19-bank-sms") {
        SmsScreen(SampleData.smsState, zone, onTurnOn = {}, onOpenSettings = {}, onReadNow = {}, onDismiss = {})
    }

    @Test fun bankSmsOff() = shot("20-bank-sms-off") {
        SmsScreen(SmsState(canRead = false), zone, onTurnOn = {}, onOpenSettings = {}, onReadNow = {}, onDismiss = {})
    }

    @Test fun homeAsksForSms() = shot("21-home-sms-card") {
        HomeScreen(
            SampleData.homeState, zone, onViewCharts = {}, onManageBudgets = {}, onViewTransactions = {}, onOpenTransaction = {},
            onCash = {}, onAccounts = {}, onViewBills = {}, onBillPaid = {}, onImport = {}, onReview = {}, smsCanRead = false,
        )
    }

    @Test fun bestCard() = shot("22-best-card") { BestCardScreen(SampleData.bestCardState, onPlace = {}, onAmount = {}, onShop = {}) }

    @Test fun subscriptions() = shot("23-subscriptions") { SubscriptionsScreen(SampleData.subscriptionsState, zone) }

    @Test fun subscriptionsEmpty() = shot("24-subscriptions-empty") { SubscriptionsScreen(SubscriptionsState(loading = false), zone) }

    @Test fun settings() = shot("25-settings") {
        SettingsScreen(SampleData.settingsState, zone, onAllowScreenshots = {}, onPickFolder = {}, onShareNow = {}, onStopSharing = {})
    }

    @Config(qualifiers = "+night")
    @Test fun homeMeterDark() = shot("26-home-meter-dark") { noHomeTaps(SampleData.homeState) }

    @Test fun screenshotSwitchTurnsOff() {
        var allowed: Boolean? = null
        compose.setContent {
            FinanceTheme {
                SettingsScreen(SampleData.settingsState, zone, onAllowScreenshots = { allowed = it }, onPickFolder = {}, onShareNow = {}, onStopSharing = {})
            }
        }
        // Hide amounts and App lock come first; Allow screenshots is the third switch.
        compose.onAllNodes(isToggleable())[2].performClick()
        assertEquals(false, allowed)
    }

    @Config(qualifiers = "+night")
    @Test fun expensesDark() = shot("18-expenses-dark") { ExpensesScreen(SampleData.expensesState, onMonth = {}, onCategory = {}) }

    // --- Taps ---

    @Test fun duesTileOpensBills() {
        // 0.18.0: bills left Home for the Dues this week tile, which opens Bills.
        var opened = false
        compose.setContent {
            FinanceTheme {
                HomeScreen(
                    SampleData.homeState, zone, onViewCharts = {}, onManageBudgets = {}, onViewTransactions = {}, onOpenTransaction = {},
                    onCash = {}, onAccounts = {}, onViewBills = { opened = true }, onBillPaid = {}, onImport = {}, onReview = {},
                )
            }
        }
        compose.onNodeWithText("Dues this week", substring = true).performClick()
        assertEquals(true, opened)
    }

    @Test fun countedSwitchTurnsInvestmentBackOn() {
        var change: Pair<String, Boolean>? = null
        compose.setContent { FinanceTheme { CategoriesScreen(SampleData.categoriesState, onAdd = {}, onCounted = { n, c -> change = n to c }) } }
        compose.onAllNodes(isToggleable())[4].performClick()
        assertEquals("Investment" to true, change)
    }

    @Test fun barTapOpensThatCategory() {
        var opened: String? = null
        compose.setContent { FinanceTheme { ExpensesScreen(SampleData.expensesState, onMonth = {}, onCategory = { opened = it }) } }
        compose.onNodeWithText("List").performClick()
        compose.onNodeWithText("Fuel").performClick()
        assertEquals("Fuel", opened)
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
        ImportScreen(ImportUi.Idle, existingTransactions = 0, zone = zone, onChoose = {})
    }

    @Config(qualifiers = "+night")
    @Test fun billsDark() = shot("10-bills-dark") {
        BillsScreen(BillsState(SampleData.bills), zone, true, {}, {}, { _, _, _, _, _ -> }, {}, {})
    }

    @Test fun paidMarksTheRightBill() {
        var paid: Long? = null
        compose.setContent {
            FinanceTheme { BillsScreen(BillsState(SampleData.bills), zone, true, { paid = it }, {}, { _, _, _, _, _ -> }, {}, {}) }
        }
        compose.onAllNodesWithText("Mark paid")[0].performClick()
        assertEquals(1L, paid)
    }

    // The add-bill form is a dialog that never lets Robolectric go idle, so it is tested
    // on the emulator instead (AppSmokeTest.addAndDeleteABill).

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

    // --- 0.6.0 (phase 1) ---

    @Test fun addTransaction() = shot("27-add-transaction") {
        AddTransactionScreen(
            SampleData.addCategories, SampleData.addAccounts, SampleData.tagNotes, zone,
            onSave = { _, _, _ -> }, onManageCategories = {}, onAddCategory = {},
        )
    }

    @OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
    @Test fun categoryPicker() {
        compose.setContent {
            FinanceTheme { CategoryPickerSheet(SampleData.addCategories, "Fuel", onPick = {}, onManage = {}, onNew = {}, onDismiss = {}) }
        }
        compose.waitForIdle()
        captureScreenRoboImage("build/outputs/roborazzi/28-category-picker.png")
    }

    @OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
    @Test fun keypadAddsAmounts() {
        var done: String? = null
        compose.setContent { FinanceTheme { AmountKeypadSheet("", onDone = { done = it }, onDismiss = {}) } }
        listOf("1", "2", "0", "+", "4", "5").forEach { compose.onNodeWithText(it).performClick() }
        compose.waitForIdle()
        captureScreenRoboImage("build/outputs/roborazzi/29-keypad.png")
        compose.onNodeWithText("OK").performClick()
        assertEquals("120+45", done)
    }

    @Test fun addTransactionWaitsForAnAmount() {
        compose.setContent {
            FinanceTheme {
                AddTransactionScreen(
                    SampleData.addCategories, SampleData.addAccounts, emptyList(), zone,
                    onSave = { _, _, _ -> }, onManageCategories = {}, onAddCategory = {},
                )
            }
        }
        compose.onNodeWithText("Save & close").assertIsNotEnabled()
        compose.onNodeWithText("Save & add more").assertIsNotEnabled()
    }

    @Test fun homeWithMonthlyBudget() = shot("30-home-budget") { noHomeTaps(SampleData.homeWithBudget) }

    @Test fun homeBudgetScrolled() {
        compose.setContent { FinanceTheme { Surface(color = MaterialTheme.colorScheme.background) { noHomeTaps(SampleData.homeWithBudget) } } }
        // 0.18.0: category budgets live on Insights > Budgets; Home's expense overview shows the monthly budget.
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Expense overview"))
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/30b-home-budget-card.png")
        compose.onNodeWithText("of the budget used", substring = true).assertExists()
    }

    @Test fun budgetsWithMonthly() = shot("31-budgets-monthly") {
        BudgetsScreen(SampleData.budgetsWithMonthly, hasTransactions = true, onSuggest = {}, onSave = { _, _ -> }, onRemove = {})
    }

    @Test fun transactionsToday() = shot("32-transactions-today") {
        TransactionsScreen(SampleData.transactionsToday, zone, onMonth = {}, onQuery = {}, onOpen = {})
    }

    @Test fun hiddenAmounts() {
        AmountDisplay.hidden = true
        try {
            shot("33-home-amounts-hidden") { noHomeTaps(SampleData.homeWithBudget) }
            compose.onAllNodesWithText("₹ ••••").fetchSemanticsNodes().let { assertEquals(true, it.isNotEmpty()) }
        } finally {
            AmountDisplay.hidden = false
        }
    }

    @Test fun meterAddsUp() {
        compose.setContent { FinanceTheme { AagaaruMeter(94_260_40, 81_823_49) } }
        compose.onNodeWithText("₹12,437").assertExists()
        compose.onNodeWithText("Spent 87% of money in").assertExists()
        // #119: the scale's ends are labelled under the arc.
        compose.onNodeWithText("100%").assertExists()
    }

    @Test fun meterOverSpendSaysHowMuchOver() {
        compose.setContent { FinanceTheme { AagaaruMeter(50_000_00, 60_000_00) } }
        compose.onNodeWithText("Over by").assertExists()
        compose.onNodeWithText("₹10,000").assertExists()
    }

    @Config(qualifiers = "+night")
    @Test fun addTransactionDark() = shot("34-add-transaction-dark") {
        AddTransactionScreen(
            SampleData.addCategories, SampleData.addAccounts, SampleData.tagNotes, zone,
            onSave = { _, _, _ -> }, onManageCategories = {}, onAddCategory = {},
        )
    }
}

internal class RegisterHostActivity : ExternalResource() {
    override fun before() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val info = ActivityInfo().apply {
            name = ComponentActivity::class.java.name
            packageName = app.packageName
        }
        Shadows.shadowOf(app.packageManager).addOrUpdateActivity(info)
    }

}
