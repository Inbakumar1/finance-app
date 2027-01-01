package com.inbakumar.finance.app.ui

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.inbakumar.finance.app.data.FinanceRepository
import com.inbakumar.finance.core.wealth.AssetClass
import com.inbakumar.finance.core.wealth.Holding
import com.inbakumar.finance.core.wealth.HoldingKind
import com.inbakumar.finance.core.wealth.Investments
import com.inbakumar.finance.core.wealth.Owed
import com.inbakumar.finance.core.wealth.Owner
import com.inbakumar.finance.core.wealth.Price
import com.inbakumar.finance.core.wealth.Sip
import com.inbakumar.finance.core.wealth.Targets
import com.inbakumar.finance.core.wealth.Wealth
import com.inbakumar.finance.core.wealth.Zone
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** 1.2.0: the Investments screen and money owed back. Every figure and name here is made up. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-hdpi", application = Application::class)
class Screen12Test {
    private val compose = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(RegisterHostActivity()).around(compose)
    private val today = LocalDate.now(SampleData.zone)
    private val day = today.toEpochDay()

    private fun shot(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent {
            FinanceTheme(theme = if (dark) "dark" else "light") { Surface(color = MaterialTheme.colorScheme.background) { content() } }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    private val fund = Holding("f", "Sample index fund", HoldingKind.EQUITY_FUND, "TEST1", units = 100.0, costPaise = 20_000_00)
    private val stock = Holding("s", "Sample stock", HoldingKind.STOCK, "TEST2", units = 10.0, costPaise = 10_000_00, buyBelowPaise = 900_00, pauseAbovePaise = 1_400_00, owner = Owner.JOINT)
    private val view = FinanceRepository.InvestView(
        holdings = listOf(
            FinanceRepository.HoldingRow(fund, 25_000_00, Price("TEST1", 250_00, day), null, false),
            FinanceRepository.HoldingRow(stock, 8_500_00, Price("TEST2", 850_00, day - 6), Zone.BUY, false),
        ),
        valuePaise = 33_500_00, costPaise = 30_000_00, investedThisMonthPaise = 5_000_00,
        sips = listOf(Sip("Sample index fund", 5, 5_000_00, day - 20, day + 10, missed = true)),
        days = (0L..30L).map { Investments.Day(day - 30 + it, 30_000_00 + it * 10_000, 29_000_00 + it * 3_000) },
        classes = mapOf(AssetClass.EQUITY to 33_500_00, AssetClass.CASH to 20_000_00),
        percents = mapOf(AssetClass.EQUITY to 63, AssetClass.CASH to 37),
        drift = mapOf(AssetClass.EQUITY to 3, AssetClass.CASH to 32),
        targets = Targets(60, 25, 10, 5),
        owners = mapOf(Owner.YOU to 45_000_00, Owner.JOINT to 8_500_00),
        homes = emptyList(),
        byMonth = (5 downTo 0).map { today.withDayOfMonth(1).minusMonths(it.toLong()) to 5_000_00L },
    )

    @Test fun investmentsPutWhatNeedsDonFirst() {
        shot("120-investments") { InvestmentsScreen(InvestState(loading = false, view = view), InvestActions()) }
        compose.onNodeWithText("didn't go", substring = true).assertExists()
        compose.onNodeWithText("below your buy line", substring = true).assertExists()
        compose.onNodeWithText("Cash is 32 points above", substring = true).assertExists()
        compose.onNodeWithText("Worth today").assertExists()
    }

    @Test fun investmentsInDarkMode() {
        shot("120-investments-dark", dark = true) { InvestmentsScreen(InvestState(loading = false, view = view), InvestActions()) }
        compose.onNodeWithText("YOUR MIX").assertExists()
    }

    @Test fun moneyOwedShowsOnNetWorth() {
        val w = Wealth(owed = listOf(Owed("o", "Dinner split", 1_200_00, "A friend", createdEpochDay = day - 3)))
        shot("121-money-owed") { WealthScreen(WealthState(loading = false, wealth = w), WealthActions()) }
        compose.onNodeWithText("MONEY OWED TO YOU").assertExists()
        compose.onNodeWithText("Dinner split").assertExists()
    }
}
