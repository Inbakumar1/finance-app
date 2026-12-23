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
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.inbakumar.finance.app.data.Dashboard
import com.inbakumar.finance.core.bills.PaidCheck
import com.inbakumar.finance.core.wealth.Asset
import com.inbakumar.finance.core.wealth.AssetKind
import com.inbakumar.finance.core.wealth.Loan
import com.inbakumar.finance.core.wealth.NetWorth
import com.inbakumar.finance.core.wealth.Policy
import com.inbakumar.finance.core.wealth.PolicyKind
import com.inbakumar.finance.core.wealth.Wealth
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * T11 (0.16.0): pictures, TalkBack labels and large text for the 0.15.0 screens (Net worth and the
 * Home dashboard). Every figure here is made up.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-hdpi", application = Application::class)
class Screen15Test {
    private val compose = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(RegisterHostActivity()).around(compose)
    private val zone = SampleData.zone
    private val today = LocalDate.of(2026, 12, 23)

    private fun shot(name: String, content: @Composable () -> Unit) {
        compose.setContent { FinanceTheme { Surface(color = MaterialTheme.colorScheme.background) { content() } } }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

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

    private val wealth = Wealth(
        assets = listOf(
            Asset("a1", "Gold coins", AssetKind.GOLD, 100_000_00, today.toEpochDay()),
            Asset("a2", "Fixed deposit", AssetKind.DEPOSIT, 50_000_00, today.toEpochDay()),
        ),
        loans = listOf(Loan("l1", "Sample loan", 200_000_00, 9.0, 10_000_00, today.minusMonths(6).toEpochDay(), 24)),
        policies = listOf(Policy("p1", "Sample health cover", PolicyKind.HEALTH, 12_000_00, 12, today.plusDays(20).toEpochDay(), 500_000_00)),
    )

    private val dashboard = Dashboard(
        netWorth = NetWorth.of(listOf(40_000_00), listOf(8_000_00), wealth, today),
        hasWealth = true,
        averageMonthSpendPaise = 30_000_00,
        billFlags = listOf(PaidCheck.Flag(1, "Sample card bill", PaidCheck.Kind.SHORT, 0, 2_000_00)),
        renewalsSoon = listOf("Sample health cover" to today.plusDays(20)),
        savingsTargetPercent = 30,
        savingsWarnPercent = 10,
        policiesNotDecided = 1,
    )

    private val wealthState = WealthState(loading = false, wealth = wealth, dashboard = dashboard)

    @Test fun netWorth() {
        shot("70-net-worth") { WealthScreen(wealthState, WealthActions()) }
        assertClickablesLabelled()
    }

    @Config(fontScale = 2.0f)
    @Test fun netWorthLargeText() {
        shot("71-net-worth-large-text") { WealthScreen(wealthState, WealthActions()) }
        assertClickablesLabelled()
    }

    private val home = SampleData.homeState.copy(refundsPaise = 1_500_00, netOfRefunds = true)

    @Test fun homeDashboard() {
        shot("72-home-dashboard") {
            HomeScreen(
                home, zone, onViewCharts = {}, onManageBudgets = {}, onViewTransactions = {}, onOpenTransaction = {},
                onCash = {}, onAccounts = {}, onViewBills = {}, onBillPaid = {}, onImport = {}, onReview = {},
                dashboard = dashboard, onWealth = {},
            )
        }
        assertClickablesLabelled()
    }

    @Config(fontScale = 2.0f)
    @Test fun homeDashboardLargeText() {
        shot("73-home-dashboard-large-text") {
            HomeScreen(
                home, zone, onViewCharts = {}, onManageBudgets = {}, onViewTransactions = {}, onOpenTransaction = {},
                onCash = {}, onAccounts = {}, onViewBills = {}, onBillPaid = {}, onImport = {}, onReview = {},
                dashboard = dashboard, onWealth = {},
            )
        }
        assertClickablesLabelled()
    }
}
