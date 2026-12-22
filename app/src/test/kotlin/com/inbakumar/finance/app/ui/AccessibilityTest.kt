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
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Second audit Y24: an automatic check that everything you can tap says what it is, so TalkBack
 * reads a name for each button and row. Runs on the main screens with made-up data.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-hdpi", application = Application::class)
class AccessibilityTest {
    private val compose = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(RegisterHostActivity()).around(compose)

    private fun everyTapHasAName(content: @Composable () -> Unit) {
        compose.setContent { FinanceTheme { Surface(color = MaterialTheme.colorScheme.background) { content() } } }
        compose.waitForIdle()
        val tappable = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)).fetchSemanticsNodes()
        val unnamed = tappable.filter { node ->
            val c = node.config
            val text = c.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }.orEmpty()
            val desc = c.getOrNull(SemanticsProperties.ContentDescription)?.joinToString("").orEmpty()
            val label = c.getOrNull(SemanticsActions.OnClick)?.label.orEmpty()
            val state = c.getOrNull(SemanticsProperties.StateDescription).orEmpty()
            text.isBlank() && desc.isBlank() && label.isBlank() && state.isBlank()
        }
        assertTrue(
            "Tappable items with no name: " + unnamed.joinToString { it.boundsInRoot.toString() + " " + it.config.toString().take(120) },
            unnamed.isEmpty(),
        )
    }

    @Test fun homeTapsHaveNames() = everyTapHasAName {
        HomeScreen(
            SampleData.homeState, SampleData.zone, onViewCharts = {}, onManageBudgets = {}, onViewTransactions = {}, onOpenTransaction = {},
            onCash = {}, onAccounts = {}, onViewBills = {}, onBillPaid = {}, onImport = {}, onReview = {},
        )
    }

    @Test fun settingsTapsHaveNames() = everyTapHasAName {
        SettingsScreen(SampleData.settingsState, SampleData.zone, onAllowScreenshots = {}, onPickFolder = {}, onShareNow = {}, onStopSharing = {})
    }

    @Test fun spendsTapsHaveNames() = everyTapHasAName {
        TransactionsScreen(SampleData.transactionsToday, SampleData.zone, onMonth = {}, onQuery = {}, onOpen = {})
    }
}
