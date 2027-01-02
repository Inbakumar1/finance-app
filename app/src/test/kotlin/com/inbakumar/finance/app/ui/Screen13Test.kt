package com.inbakumar.finance.app.ui

import android.app.Application
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.inbakumar.finance.app.data.FinanceRepository
import com.inbakumar.finance.app.data.ORIGIN_STATEMENT
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 1.3.0: the Import screen after a statement import. Every name and amount here is made up. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-hdpi", application = Application::class)
class Screen13Test {
    private val compose = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(RegisterHostActivity()).around(compose)

    private val batch = FinanceRepository.ImportBatch(
        id = "b1", atMillis = 0, source = ORIGIN_STATEMENT, fileName = "sample-statement.xlsx",
        addedIds = listOf(1, 2, 3), maybeCount = 1, unreadable = 0,
        skipped = listOf(
            FinanceRepository.SkippedRow(1_900_000_000_000, 2500, false, "Sample Tea Stall", "100000000001", "1111", false, "same UPI reference"),
        ),
    )

    @Test fun anImportShowsWhatWasAddedLeftOutAndAsked() {
        var added: Pair<String, Int>? = null
        compose.setContent {
            FinanceTheme { Surface(color = MaterialTheme.colorScheme.background) {
                ImportScreen(ImportUi.Idle, 0, SampleData.zone, {}, lastImport = batch, onAddAnyway = { b, i -> added = b to i })
            } }
        }
        compose.onNodeWithTag("import-screen").performScrollToNode(hasText("Spends from a statement or screenshot"))
        compose.onNodeWithTag("import-screen").performScrollToNode(hasText("To check on Review"))
        compose.onNodeWithText("To check on Review").assertExists()
        compose.onNodeWithTag("import-screen").performScrollToNode(hasText("Already in Aagaaru"))
        compose.onNodeWithText("Already in Aagaaru").performClick()
        compose.onNodeWithTag("import-screen").performScrollToNode(hasText("Sample Tea Stall"))
        compose.onNodeWithText("Sample Tea Stall").assertExists()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/130-import-result.png")
        compose.onNodeWithText("Add").performClick()
        assert(added == ("b1" to 0))
    }

    @Test fun aScreenshotWithNoPaymentSaysWhatThePhoneRead() {
        compose.setContent {
            FinanceTheme { Surface(color = MaterialTheme.colorScheme.background) {
                ImportScreen(
                    ImportUi.Idle, 0, SampleData.zone, {},
                    screenshots = FinanceViewModel.ScreenshotCheck(working = false, pictures = 1, unreadPictures = 1, seenLines = 40, seenAmounts = 0, seenDates = 12),
                )
            } }
        }
        compose.onNodeWithText("No payments found").assertExists()
        compose.onNodeWithText("The phone read 40 lines: 0 looked like amounts and 12 like dates.").assertExists()
    }

    @Test fun anAmountWithoutARupeeSignWaitsUntickedWithCheckAmount() {
        val f = com.inbakumar.finance.core.importer.Found(
            java.time.LocalDate.of(2030, 3, 14), java.time.LocalTime.of(15, 10), 32100, false, "Sample Chemist",
            ref = null, last4 = null, amountDoubt = true,
        )
        val r = com.inbakumar.finance.core.importer.ImportMatch.Result(f, com.inbakumar.finance.core.importer.ImportMatch.Verdict.NEW, null, "new")
        compose.setContent {
            FinanceTheme { Surface(color = MaterialTheme.colorScheme.background) {
                ImportScreen(
                    ImportUi.Idle, 0, SampleData.zone, {},
                    screenshots = FinanceViewModel.ScreenshotCheck(working = false, results = listOf(r), ticked = emptySet(), pictures = 1),
                )
            } }
        }
        compose.onNodeWithText("Check before adding").assertExists()
        compose.onNodeWithText("check amount", substring = true).assertExists()
    }
}
