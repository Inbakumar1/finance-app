package com.inbakumar.finance.app

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import androidx.test.services.storage.TestStorage
import com.inbakumar.finance.app.settings.AppSettings
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/**
 * The walk-through (#95): made-up data in, then every screen opened the way a person would, with a
 * picture of each. Gradle pulls the pictures off the test phone and CI attaches them to the release,
 * so each version's screens can be looked at without installing it.
 */
@RunWith(AndroidJUnit4::class)
class WalkThroughTest {
    @get:Rule(order = 0) val sms: GrantPermissionRule =
        GrantPermissionRule.grant(android.Manifest.permission.READ_SMS, android.Manifest.permission.RECEIVE_SMS)
    @get:Rule(order = 1) val compose = createEmptyComposeRule()

    private var scenario: ActivityScenario<MainActivity>? = null
    private var shotNo = 0

    @Before fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        AppSettings(context).apply { allowScreenshots = true; appLockOn = false; welcomeDone = false; ownerName = "" }
        val backup = File(context.cacheDir, "walkthrough.csv")
        SyntheticCsvBackup.write(backup, LocalDate.now(ZoneId.of("Asia/Kolkata")))
        runBlocking { (context.applicationContext as FinanceApp).repository.importBackupCsv(Uri.fromFile(backup)) }
        backup.delete()
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @After fun tearDown() { scenario?.close() }

    private fun has(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    private fun shot(name: String) {
        compose.waitForIdle()
        Thread.sleep(900) // let charts finish their opening animation
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        shotNo++
        TestStorage().openOutputFile("walkthrough/%02d-%s.png".format(shotNo, name)).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    private fun menu(name: String) {
        compose.onNodeWithContentDescription("Open menu").performClick()
        compose.onNode(hasText(name) and hasAnyAncestor(hasTestTag("drawer")) and hasClickAction()).performScrollTo().performClick()
        compose.waitForIdle()
    }

    @Test
    fun picturesOfEveryScreen() {
        compose.waitUntil(30_000) { has("Set up Aagaaru") }
        shot("welcome")
        compose.onNode(hasSetTextAction()).performTextInput("Don")
        compose.onNodeWithText("Start using Aagaaru").performScrollTo().performClick()
        compose.waitUntil(120_000) { has("Hello, Don") && !has("Opening your data") && !has("Welcome to Aagaaru") }
        shot("home")
        listOf(
            "Expenses", "Transactions", "Money in", "Budgets", "Bills", "Accounts", "Best card to use", "Subscriptions",
            "Summary", "Monthly report", "Categories", "Review duplicates", "Compare with another app", "Bank SMS",
            "My AI", "Import backup", "Setup checklist", "Settings", "Help", "Data health", "Net worth",
        ).forEach { name ->
            menu(name)
            Thread.sleep(600)
            shot(name.lowercase().replace(' ', '-'))
        }
        menu("Home")
        // UI3 (0.17.0): Insights, Cards and Profile tabs, found by tag (the Home screen also says "Insights").
        listOf("plan" to "insights", "cards" to "cards", "more" to "profile").forEach { (tag, name) ->
            compose.onNodeWithTag("tab-$tag").performClick()
            shot("tab-$name")
        }
    }
}
