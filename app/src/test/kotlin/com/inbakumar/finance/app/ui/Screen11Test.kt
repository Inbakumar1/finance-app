package com.inbakumar.finance.app.ui

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.inbakumar.finance.app.data.Dashboard
import com.inbakumar.finance.core.wealth.Asset
import com.inbakumar.finance.core.wealth.AssetKind
import com.inbakumar.finance.core.wealth.GoldRates
import com.inbakumar.finance.core.wealth.NetWorth
import com.inbakumar.finance.core.wealth.Wealth
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** 1.1.0: pictures and checks for the new parts. Every figure here is made up. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-hdpi", application = Application::class)
class Screen11Test {
    private val compose = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(RegisterHostActivity()).around(compose)
    private val zone = SampleData.zone
    private val today = LocalDate.now(zone)

    private fun shot(name: String, dark: Boolean = false, palette: String = AppPalette.EMERALD.key, content: @Composable () -> Unit) {
        compose.setContent {
            FinanceTheme(theme = if (dark) "dark" else "light", palette = palette) { Surface(color = MaterialTheme.colorScheme.background) { content() } }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test fun billsShowTheNext30Days() {
        shot("110-bills-timeline") {
            BillsScreen(BillsState(SampleData.bills), zone, true, {}, {}, { _, _, _, _, _ -> }, {}, {})
        }
        compose.onNodeWithText("in the next 30 days", substring = true).assertExists()
    }

    private val wealth = Wealth(
        assets = listOf(
            Asset("g", "Gold chain", AssetKind.GOLD, 50_000_00, today.toEpochDay(), grams = 10.0, karat = 22),
            Asset("d", "Fixed deposit", AssetKind.DEPOSIT, 80_000_00, today.toEpochDay()),
        ),
    )
    private val rates = GoldRates(today.toEpochDay(), 7_800_00, 7_150_00)

    private val dashboard = Dashboard(
        netWorth = NetWorth.of(listOf(40_000_00), listOf(8_000_00), wealth, today, gold = rates),
        hasWealth = true, averageMonthSpendPaise = 30_000_00, billFlags = emptyList(), renewalsSoon = emptyList(),
        savingsTargetPercent = 30, savingsWarnPercent = 10, policiesNotDecided = 0,
        goldRates = rates,
        netWorthDays = (0L..20L).map { d -> today.toEpochDay() - 20 + d to 150_000_00L + d * 1_000_00 },
    )

    @Test fun netWorthShowsGoldByWeightAndTheTrend() {
        shot("111-net-worth-1-1") { WealthScreen(WealthState(loading = false, wealth = wealth, dashboard = dashboard), WealthActions()) }
        compose.onNodeWithText("10 g · 22K", substring = true).assertExists()
        compose.onNodeWithText("What you own").assertExists()
        compose.onNodeWithText("since", substring = true).assertExists()
    }

    /** The new charts in all 4 themes, light and dark, in one picture. */
    @Test fun newChartsInEveryTheme() {
        compose.setContent {
            androidx.compose.foundation.layout.Column(
                androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()),
            ) {
                for (p in AppPalette.entries) for (dark in listOf(false, true)) {
                    FinanceTheme(theme = if (dark) "dark" else "light", palette = p.key) {
                        Surface(color = MaterialTheme.colorScheme.background) {
                            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(8.dp)) {
                                OwnOweBars(150_000_00, 40_000_00)
                                RibbonChart((1..6).map { RibbonMonth("M$it", 30_000_00L + it * 500_00, if (it == 6) 25_000_00L else 4_000_00L) })
                                TimelineStrip(listOf(TimelineMark(2, "Card bill", true), TimelineMark(15, "Rent", false)))
                                BulletBar(30_000_00, 40_000_00, over = false, description = "made up")
                                Sparkline((1..10).map { it * 1_000L }, aagaaru.good, "made up")
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/112-new-charts-all-themes.png")
    }

    @Test fun categorySearchInTheSpendSheet() {
        var picked: String? = null
        compose.setContent {
            FinanceTheme {
                TransactionSheet(
                    t = SampleData.spend(9, 0, 450, "Corner Bakery", "Food"), zone = zone,
                    categories = listOf("Food", "Fuel", "Travel", "Groceries"),
                    onCategory = { picked = it }, onDelete = {}, onDismiss = {}, onMoreCategories = {},
                )
            }
        }
        compose.waitForIdle()
        compose.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextInput("trav")
        compose.waitForIdle()
        compose.onNodeWithText("Travel").performClick()
        assertEquals("Travel", picked)
    }
}
