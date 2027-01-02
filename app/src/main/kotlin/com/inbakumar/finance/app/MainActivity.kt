package com.inbakumar.finance.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.inbakumar.finance.app.ui.WelcomeScreen
import com.inbakumar.finance.app.ui.AddTransactionScreen
import com.inbakumar.finance.app.ui.EditTransactionSheet
import com.inbakumar.finance.app.ui.LocalFadeNonSpend
import com.inbakumar.finance.app.ui.pickAccounts
import com.inbakumar.finance.app.ui.DataHealthScreen
import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.runtime.mutableIntStateOf
import com.inbakumar.finance.app.ui.CompareScreen
import com.inbakumar.finance.app.ui.DeviceSetup
import com.inbakumar.finance.app.ui.Group
import com.inbakumar.finance.app.ui.GroupRow
import com.inbakumar.finance.app.ui.MoreItem
import com.inbakumar.finance.app.ui.MoreScreen
import com.inbakumar.finance.app.ui.QuickFilter
import com.inbakumar.finance.app.ui.SummaryScreen
import com.inbakumar.finance.app.ui.MoneyInScreen
import com.inbakumar.finance.app.ui.MyAiScreen
import com.inbakumar.finance.app.ui.HelpScreen
import com.inbakumar.finance.app.ui.SearchFilters
import com.inbakumar.finance.app.ui.SearchFiltersSheet
import com.inbakumar.finance.app.ui.SetupScreen
import com.inbakumar.finance.app.ui.SetupStep
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.inbakumar.finance.app.data.TransactionEntity
import com.inbakumar.finance.app.settings.AppSettings
import com.inbakumar.finance.app.ui.BestCardScreen
import com.inbakumar.finance.app.ui.SettingsScreen
import com.inbakumar.finance.app.ui.SubscriptionsScreen
import com.inbakumar.finance.app.lock.AppLock
import com.inbakumar.finance.app.ui.AccountsScreen
import com.inbakumar.finance.app.ui.AddSpendSheet
import com.inbakumar.finance.app.ui.BillsScreen
import com.inbakumar.finance.app.ui.BrandTile
import com.inbakumar.finance.app.ui.BudgetsScreen
import com.inbakumar.finance.app.ui.CategoriesScreen
import com.inbakumar.finance.app.ui.CategoryDetailScreen
import com.inbakumar.finance.app.ui.ExpensesScreen
import com.inbakumar.finance.app.ui.FinanceTheme
import com.inbakumar.finance.app.ui.FinanceViewModel
import com.inbakumar.finance.app.ui.HomeScreen
import com.inbakumar.finance.app.ui.ImportScreen
import com.inbakumar.finance.app.ui.LocalCategoryOrder
import com.inbakumar.finance.app.ui.LocalCategoryLooks
import com.inbakumar.finance.app.ui.CategoryLook
import com.inbakumar.finance.app.ui.LockScreen
import com.inbakumar.finance.app.ui.ReportScreen
import com.inbakumar.finance.app.ui.ReviewScreen
import com.inbakumar.finance.app.ui.SmsScreen
import com.inbakumar.finance.app.ui.TransactionSheet
import com.inbakumar.finance.app.ui.TransactionsScreen
import java.time.ZoneId
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    private val lockState get() = (application as FinanceApp).lock
    private val crashLog get() = (application as FinanceApp).crashLog
    private val lockMessage = mutableStateOf<String?>(null)
    private lateinit var appLock: AppLock
    private val vm: FinanceViewModel by lazy { ViewModelProvider(this)[FinanceViewModel::class.java] }

    /** Why the app closed last time, if it closed unexpectedly. Shown once after unlocking. */
    private val crashReport = mutableStateOf<String?>(null)

    /** A line another app shared (#86), waiting to open Add spend. */
    private val incoming = mutableStateOf<com.inbakumar.finance.core.input.QuickEntry.Draft?>(null)

    /** 1.3.0: a screenshot or statement was shared to Aagaaru; Import opens to show what was read. */
    private val openImport = mutableStateOf(false)

    @Suppress("DEPRECATION")
    private fun takeSharedFiles(intent: Intent?): Boolean {
        val type = intent?.type ?: return false
        if (intent.action != Intent.ACTION_SEND && intent.action != Intent.ACTION_SEND_MULTIPLE) return false
        val uris: List<android.net.Uri> = when (intent.action) {
            Intent.ACTION_SEND_MULTIPLE -> intent.getParcelableArrayListExtra<android.net.Uri>(Intent.EXTRA_STREAM).orEmpty()
            else -> listOfNotNull(intent.getParcelableExtra(Intent.EXTRA_STREAM))
        }
        when {
            type.startsWith("image/") && uris.isNotEmpty() -> vm.screenshotsPicked(uris)
            type.contains("spreadsheetml") && uris.isNotEmpty() -> vm.statementPicked(uris.first())
            else -> return false
        }
        intent.action = null
        openImport.value = true
        return true
    }

    private fun takeShared(intent: Intent?) {
        if (takeSharedFiles(intent)) return
        if (intent?.action != Intent.ACTION_SEND || intent.type != "text/plain") return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
        intent.action = null
        if (!AppSettings(this).automationOn) {
            Toast.makeText(this, "Turn on Let other apps start a spend in My AI first.", Toast.LENGTH_LONG).show()
            return
        }
        // E2 (1.1.1): a spend is one short line; a long paste (a whole chat or page) is cut, never read whole.
        val draft = com.inbakumar.finance.core.input.QuickEntry.parse(text.take(SHARED_TEXT_MAX))
        if (draft == null) Toast.makeText(this, "No amount found in that text.", Toast.LENGTH_LONG).show() else incoming.value = draft
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeShared(intent)
    }

    // The system file picker, registered here and not inside a screen, so a picked file still
    // arrives when the lock screen is showing or the activity was recreated. No storage
    // permission is needed and the app sees only the one file Don picks.
    private val openDocument = registerForActivityResult(ActivityResultContracts.OpenDocument()) { onFilePicked(it) }
    private val getContent = registerForActivityResult(ActivityResultContracts.GetContent()) { onFilePicked(it) }

    // SMS permission, asked here so the answer arrives even if the screen was rebuilt meanwhile.
    private val askSms = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        lockState.onPickerClosed()
        vm.smsPermissionChanged()
    }

    // The folder shared with Ilakya, picked with Android's folder picker (Google Drive shows there).
    private val pickFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        lockState.onPickerClosed()
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(
                    uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }.onSuccess { vm.setIlakyaFolder(uri) }
                .onFailure { Toast.makeText(this, "That folder can't be kept. Try a folder in Google Drive.", Toast.LENGTH_LONG).show() }
        }
    }

    // Backup folder, restore file and CSV export: each picker counts as staying in the app.
    private val pickBackupFolder = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        lockState.onPickerClosed()
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }.onSuccess { vm.setBackupFolder(uri) }
                .onFailure { Toast.makeText(this, "That folder can't be kept. Pick another.", Toast.LENGTH_LONG).show() }
        }
    }
    private val pickRestoreFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        lockState.onPickerClosed()
        if (uri != null) vm.restoreFilePicked(uri)
    }
    private val pickCheckFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        lockState.onPickerClosed()
        if (uri != null) vm.restoreFilePicked(uri, checkOnly = true)
    }
    private val pickCardRules = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        lockState.onPickerClosed()
        if (uri != null) vm.cardRulesPicked(uri)
    }
    private var csvAllMonths = false
    private val createCsv = registerForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        lockState.onPickerClosed()
        if (uri != null) vm.exportCsv(uri, if (csvAllMonths) null else java.time.YearMonth.now(java.time.ZoneId.of("Asia/Kolkata")))
    }

    private val pickStatement = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        lockState.onPickerClosed()
        if (uri != null) vm.statementPicked(uri)
    }
    /** 1.3.0 (I3): payment screenshots from the gallery; no storage permission is needed. */
    private val pickScreenshots = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris ->
        lockState.onPickerClosed()
        vm.screenshotsPicked(uris)
    }
    /** F25: another app's backup file, read for a compare-only check and never imported. */
    private val pickCompareFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        lockState.onPickerClosed()
        if (uri != null) vm.compareWithFile(uri)
    }
    /** G7 (1.4.0): Excel export, written on the phone. */
    private val createXlsx = registerForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { uri ->
        lockState.onPickerClosed()
        if (uri != null) vm.exportCsv(uri, if (csvAllMonths) null else java.time.YearMonth.now(java.time.ZoneId.of("Asia/Kolkata")), excel = true)
    }
    private val createPdf = registerForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        lockState.onPickerClosed()
        if (uri != null) vm.writePdfReport(uri)
    }

    private fun launchPicker(block: () -> Unit) {
        lockState.onPickerOpened(System.currentTimeMillis())
        try {
            block()
        } catch (e: ActivityNotFoundException) {
            lockState.onPickerClosed()
            Toast.makeText(this, "This phone has no file picker the app can open.", Toast.LENGTH_LONG).show()
        }
    }

    private fun backupActions() = com.inbakumar.finance.app.ui.BackupActions(
        onSetPassword = vm::setBackupPassword,
        onPickFolder = { launchPicker { pickBackupFolder.launch(null) } },
        onBackupNow = vm::backupNow,
        onPickRestoreFile = { launchPicker { pickRestoreFile.launch(arrayOf("*/*")) } },
        onPickCheckFile = { launchPicker { pickCheckFile.launch(arrayOf("*/*")) } },
        onRestorePassword = vm::openRestore,
        onConfirmRestore = vm::confirmRestore,
        onCancelRestore = vm::cancelRestore,
        onExportCsv = { all ->
            csvAllMonths = all
            val name = if (all) "Aagaaru-transactions-all.csv" else "Aagaaru-transactions-" + java.time.YearMonth.now(java.time.ZoneId.of("Asia/Kolkata")) + ".csv"
            launchPicker { createCsv.launch(name) }
        },
        onExportExcel = { all ->
            csvAllMonths = all
            val name = if (all) "Aagaaru-transactions-all.xlsx" else "Aagaaru-transactions-" + java.time.YearMonth.now(java.time.ZoneId.of("Asia/Kolkata")) + ".xlsx"
            launchPicker { createXlsx.launch(name) }
        },
    )

    private fun chooseIlakyaFolder() {
        lockState.onPickerOpened(System.currentTimeMillis())
        try {
            pickFolder.launch(null)
        } catch (e: ActivityNotFoundException) {
            lockState.onPickerClosed()
            Toast.makeText(this, "This phone has no folder picker the app can open.", Toast.LENGTH_LONG).show()
        }
    }

    private fun stopSharingWithIlakya() {
        vm.stopSharing()?.let { old ->
            runCatching {
                contentResolver.releasePersistableUriPermission(
                    old, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
        }
    }

    /** Screenshots follow Don's choice in Settings; off also hides the recent-apps preview. */
    private fun applyScreenshots(allow: Boolean) {
        if (allow) window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
    }

    private fun askSmsPermission() {
        lockState.onPickerOpened(System.currentTimeMillis())
        askSms.launch(arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS))
    }

    /** Android's page for this app, where a permission refused twice can still be turned on. */
    private fun openAppSettings() {
        lockState.onPickerOpened(System.currentTimeMillis())
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
    }

    private fun onFilePicked(uri: Uri?) {
        lockState.onPickerClosed()
        if (uri != null) vm.importBackupCsv(uri)
    }

    /** Some phones replace the system picker; fall back to the older "get content" picker if needed. */
    private fun chooseBackupFile() {
        lockState.onPickerOpened(System.currentTimeMillis())
        // Any type: phone pickers label CSV files differently and would grey out the backup.
        try {
            openDocument.launch(arrayOf("*/*"))
        } catch (e: ActivityNotFoundException) {
            try {
                getContent.launch("*/*")
            } catch (e2: ActivityNotFoundException) {
                lockState.onPickerClosed()
                vm.importFailed(IllegalStateException("This phone has no file picker the app can open."))
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        crashReport.value = runCatching { crashLog.pendingReport() }.getOrNull()
        if (savedInstanceState == null) takeShared(intent)
        appLock = AppLock(
            this,
            onSuccess = { lockMessage.value = null; lockState.onUnlocked() },
            onError = { lockMessage.value = it },
        )
        // Screenshots are allowed while Don tests (his choice, in Settings); off keeps money
        // screens out of screenshots and the recent-apps preview.
        applyScreenshots(AppSettings(this).allowScreenshots)
        enableEdgeToEdge()
        val zone = (application as FinanceApp).repository.zone
        val coldStart = savedInstanceState == null && !startMeasured
        setContent {
            // T11: time from the process start to the first frame drawn, on a cold start only.
            if (coldStart) LaunchedEffect(Unit) {
                androidx.compose.runtime.withFrameNanos { }
                startMeasured = true
                val took = android.os.SystemClock.uptimeMillis() - android.os.Process.getStartUptimeMillis()
                if (took in 1..60_000) runCatching { AppSettings(this@MainActivity).let { it.startups = it.startups + took } }
            }
            val settingsState by vm.settings.collectAsStateWithLifecycle()
            LaunchedEffect(settingsState.allowScreenshots) { applyScreenshots(settingsState.allowScreenshots) }
            FinanceTheme(settingsState.theme, settingsState.palette, settingsState.decoration) {
                if (!lockState.unlocked && settingsState.appLockOn) {
                    val available = appLock.isAvailable()
                    // Show the unlock sheet straight away each time the lock screen appears.
                    LaunchedEffect(Unit) { if (available) appLock.show() }
                    LockScreen(
                        lockAvailable = available,
                        message = lockMessage.value,
                        onUnlock = { appLock.show() },
                        onContinueUnlocked = { lockState.onUnlocked() },
                    )
                } else {
                    LaunchedEffect(Unit) { vm.start() }
                    if (!settingsState.welcomeDone) {
                        WelcomeScreen(
                            state = settingsState,
                            onAppLock = vm::setAppLock,
                            onSetBackupPassword = vm::setBackupPassword,
                            onDone = vm::finishWelcome,
                        )
                    } else MainContent(
                        zone, onChooseFile = ::chooseBackupFile, onAskSms = ::askSmsPermission, onSmsSettings = ::openAppSettings,
                        onPickFolder = ::chooseIlakyaFolder, onStopSharing = ::stopSharingWithIlakya,
                        backup = backupActions(),
                        onPickCardRules = { launchPicker { pickCardRules.launch(arrayOf("application/json", "text/plain", "*/*")) } },
                        beforeLeaving = { lockState.onPickerOpened(System.currentTimeMillis()) },
                        incoming = incoming.value,
                        onIncomingUsed = { incoming.value = null },
                        onPickStatement = {
                            launchPicker {
                                pickStatement.launch(
                                    arrayOf(
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        "application/pdf",
                                        "text/csv", "text/comma-separated-values", "text/plain", "*/*",
                                    ),
                                )
                            }
                        },
                        onPickScreenshots = {
                            launchPicker {
                                pickScreenshots.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                        },
                        openImport = openImport.value,
                        onOpenImportUsed = { openImport.value = false },
                        onPickCompareFile = { launchPicker { pickCompareFile.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*")) } },
                        onPdf = {
                            val name = "Aagaaru-report-" + java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")) + ".pdf"
                            launchPicker { createPdf.launch(name) }
                        },
                    )
                    crashReport.value?.let { report ->
                        CrashReportDialog(
                            report = report,
                            onCopy = {
                                val clipboard = getSystemService(ClipboardManager::class.java)
                                clipboard?.setPrimaryClip(ClipData.newPlainText("Aagaaru report", report))
                                Toast.makeText(this, "Report copied. Paste it where you report problems.", Toast.LENGTH_LONG).show()
                                crashLog.dismiss()
                                crashReport.value = null
                            },
                            onLater = { crashReport.value = null },
                        )
                    }
                }
            }
        }
    }

    companion object {
        /** T11: the start-up time is taken once per process, not again after a rotation or a new window. */
        @Volatile private var startMeasured = false
    }

    /** F26: when Aagaaru came on screen, to add up the time it takes (time only, nothing else). */
    private var shownSince = 0L

    override fun onStart() {
        super.onStart()
        lockState.onReturned(System.currentTimeMillis())
        shownSince = System.currentTimeMillis()
    }

    override fun onResume() {
        super.onResume()
        // Back from Settings: SMS reading may have been turned on or off there.
        lockState.onPickerClosed()
        vm.smsPermissionChanged()
        // #118: catch up on bank SMS each time Aagaaru comes back, in case the phone held back
        // the background read. Only once the data is open (after the lock).
        vm.readSmsOnReturn()
    }

    override fun onStop() {
        super.onStop()
        // A screen rotation is not leaving the app.
        if (!isChangingConfigurations) lockState.onLeft(System.currentTimeMillis())
        if (shownSince > 0) {
            val seconds = (System.currentTimeMillis() - shownSince) / 1000
            runCatching { AppSettings(this).addScreenTime(java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")), seconds) }
            shownSince = 0L
        }
    }
}

@Composable
private fun CrashReportDialog(report: String, onCopy: () -> Unit, onLater: () -> Unit) {
    AlertDialog(
        onDismissRequest = onLater,
        title = { Text("Aagaaru closed unexpectedly") },
        text = {
            Text(
                "A short report says where it stopped. It has no amounts, names or account numbers. " +
                    "Copy it and send it with Help > Send feedback so it can be fixed.\n\n" + report.lineSequence().take(3).joinToString("\n"),
            )
        },
        confirmButton = { TextButton(onClick = onCopy) { Text("Copy report") } },
        dismissButton = { TextButton(onClick = onLater) { Text("Not now") } },
    )
}

/** Where the app can go. Home is always at the bottom of the back stack. */
private enum class Route(val menuLabel: String?, @androidx.annotation.StringRes val labelRes: Int = 0) {
    HOME("Home", R.string.nav_home), EXPENSES("Expenses", R.string.nav_expenses), TRANSACTIONS("Transactions", R.string.nav_spends),
    MONEY_IN("Money in", R.string.nav_money_in), BUDGETS("Budgets", R.string.nav_budgets), BILLS("Bills", R.string.nav_bills),
    ACCOUNTS("Accounts", R.string.nav_accounts), BEST_CARD("Best card to use", R.string.nav_best_card),
    SUBSCRIPTIONS("Subscriptions", R.string.nav_subscriptions), SUMMARY("Summary", R.string.nav_summary),
    REPORT("Monthly report", R.string.nav_report), CATEGORIES("Categories", R.string.nav_categories),
    REVIEW("Review duplicates", R.string.nav_review), COMPARE("Compare with another app", R.string.nav_compare),
    SMS("Bank SMS", R.string.nav_sms), MY_AI("My AI", R.string.nav_my_ai), IMPORT("Import backup", R.string.nav_import),
    SETUP("Setup checklist", R.string.nav_setup), SETTINGS("Settings", R.string.nav_settings), HELP("Help", R.string.nav_help),
    DATA_HEALTH("Data health", R.string.nav_data_health), WEALTH("Net worth", R.string.nav_wealth),
    QUESTIONS("Questions", R.string.nav_questions), INVESTMENTS("Investments", R.string.nav_investments),
    CATEGORY(null), ADD(null), PLAN(null), CARDS(null), MORE(null),
}

/** The five tabs at the bottom (UI3, 0.17.0): Home, Transactions, Insights, Cards, Profile. */
private val TABS = listOf(
    Route.HOME to R.string.nav_home, Route.TRANSACTIONS to R.string.nav_spends, Route.PLAN to R.string.tab_plan,
    Route.CARDS to R.string.tab_cards, Route.MORE to R.string.tab_more,
)

private val defaultCategories = listOf("Food", "Groceries", "Fuel", "Health", "Shopping", "Travel", "Bills", "Misc")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainContent(
    zone: ZoneId,
    onChooseFile: () -> Unit,
    onAskSms: () -> Unit,
    onSmsSettings: () -> Unit,
    onPickFolder: () -> Unit,
    onStopSharing: () -> Unit,
    backup: com.inbakumar.finance.app.ui.BackupActions = com.inbakumar.finance.app.ui.BackupActions(),
    onPickCardRules: () -> Unit = {},
    beforeLeaving: () -> Unit = {},
    onPdf: () -> Unit = {},
    onPickStatement: () -> Unit = {},
    onPickScreenshots: () -> Unit = {},
    openImport: Boolean = false,
    onOpenImportUsed: () -> Unit = {},
    onPickCompareFile: () -> Unit = {},
    incoming: com.inbakumar.finance.core.input.QuickEntry.Draft? = null,
    onIncomingUsed: () -> Unit = {},
) {
    val vm: FinanceViewModel = viewModel()
    val context = androidx.compose.ui.platform.LocalContext.current
    val today by vm.today.collectAsStateWithLifecycle()
    val home by vm.home.collectAsStateWithLifecycle()
    val importUi by vm.importUi.collectAsStateWithLifecycle()
    val review by vm.review.collectAsStateWithLifecycle()
    val budgets by vm.budgets.collectAsStateWithLifecycle()
    val report by vm.report.collectAsStateWithLifecycle()
    val bills by vm.bills.collectAsStateWithLifecycle()
    val expenses by vm.expenses.collectAsStateWithLifecycle()
    val categoryDetail by vm.categoryDetail.collectAsStateWithLifecycle()
    val transactions by vm.transactions.collectAsStateWithLifecycle()
    val queryText by vm.queryText.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    // R12: rows call a spend a card spend only for Don's credit cards.
    com.inbakumar.finance.app.ui.knownCardDigits = accounts.cards.takeIf { accounts.rows.isNotEmpty() || it.isNotEmpty() }
    val notice by vm.notice.collectAsStateWithLifecycle()
    val sms by vm.sms.collectAsStateWithLifecycle()
    val bestCard by vm.bestCard.collectAsStateWithLifecycle()
    val subscriptions by vm.subscriptions.collectAsStateWithLifecycle()
    val settings by vm.settingsWithRules.collectAsStateWithLifecycle()
    val pastTagNotes by vm.pastTagNotes.collectAsStateWithLifecycle()
    val pastEntries by vm.pastEntries.collectAsStateWithLifecycle()
    val namesGiven by vm.namesGiven.collectAsStateWithLifecycle()
    val shopPictures by vm.shopPictures.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.loadShopPictures() }
    // UI2 (0.17.0): Don's own shop picture comes from the phone's photo picker, which shares only the one picture.
    var pictureFor by rememberSaveable { mutableStateOf<String?>(null) }
    val pickShopPicture = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri -> pictureFor?.let { shop -> if (uri != null) vm.setShopPicture(shop, uri) }; pictureFor = null }
    val categoryUses by vm.categoryUses.collectAsStateWithLifecycle()
    val comparison by vm.comparison.collectAsStateWithLifecycle()
    val dataHealth by vm.dataHealth.collectAsStateWithLifecycle()
    val wealth by vm.wealth.collectAsStateWithLifecycle()
    val invest by vm.invest.collectAsStateWithLifecycle()
    val smsReadingNow by vm.smsReadingNow.collectAsStateWithLifecycle()
    val statement by vm.statement.collectAsStateWithLifecycle()
    val lastImport by vm.lastImport.collectAsStateWithLifecycle()
    val screenshots by vm.screenshots.collectAsStateWithLifecycle()
    val cardPassword by vm.cardPassword.collectAsStateWithLifecycle()
    val lastCardStatement by vm.lastCardStatement.collectAsStateWithLifecycle()
    val cardInsights by vm.cardInsights.collectAsStateWithLifecycle()
    val reports14 by vm.reports14.collectAsStateWithLifecycle()
    val summaries by vm.summaries.collectAsStateWithLifecycle()
    val moneyIn by vm.moneyIn.collectAsStateWithLifecycle()
    val myAi by vm.myAi.collectAsStateWithLifecycle()
    val aiFigures by vm.aiFigures.collectAsStateWithLifecycle()
    var showFilters by remember { mutableStateOf(false) }
    // Phone settings can change while Aagaaru is in the background: look again on every return.
    var resumed by remember { mutableIntStateOf(0) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        resumed++
        onPauseOrDispose { }
    }
    val askNotify = androidx.activity.compose.rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { resumed++ }

    // The back stack, saved as names so it survives rotation: "HOME,EXPENSES,CATEGORY".
    var stackText by rememberSaveable { mutableStateOf(Route.HOME.name) }
    val stack = stackText.split(',').mapNotNull { n -> Route.entries.firstOrNull { it.name == n } }.ifEmpty { listOf(Route.HOME) }
    val route = stack.last()
    fun go(to: Route) { stackText = (stack + to).joinToString(",") { it.name } }
    fun goFromMenu(to: Route) {
        // #103: Expenses opened from the menu or a tab always starts on this month.
        if (to == Route.EXPENSES) vm.expensesThisMonth()
        stackText = if (to == Route.HOME) Route.HOME.name else "HOME," + to.name
    }
    fun back() { if (stack.size > 1) stackText = stack.dropLast(1).joinToString(",") { it.name } }
    /** Opens one month's spends on Spends, with any search or filter cleared (#89). */
    fun openMonthSpends(month: java.time.YearMonth) {
        vm.setQuery("")
        vm.setSearchFilters(SearchFilters())
        vm.setQuickFilter(QuickFilter.ALL)
        vm.setTransactionsMonth(month)
        go(Route.TRANSACTIONS)
    }

    // #113: opens the SMS app with the bank's balance request typed in; Don presses Send himself.
    val checkBalance: (String, String) -> Unit = { to, text ->
        runCatching {
            // P1 (1.1): "tel:" opens the dialer with the bank's missed-call number; Don presses Call. The app never calls.
            val intent = if (to.startsWith("tel:")) {
                android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + android.net.Uri.encode(to.removePrefix("tel:"))))
            } else {
                android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:" + android.net.Uri.encode(to)))
                    .putExtra("sms_body", text)
            }
            context.startActivity(intent)
        }.onFailure { vm.notice("No phone or SMS app could open the balance request.") }
    }

    // X1: setting data aside or bringing it back restarts Aagaaru in a fresh process.
    val restartApp: () -> Unit = {
        val restart = android.content.Intent(context, MainActivity::class.java)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
        context.startActivity(restart)
        Runtime.getRuntime().exit(0)
    }
    var dataAsk by remember { mutableStateOf<String?>(null) } // "empty" or "bring_back"
    dataAsk?.let { ask ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { dataAsk = null },
            title = { Text(if (ask == "empty") "Start empty?" else "Bring back your earlier data?") },
            text = {
                Text(
                    if (ask == "empty") {
                        "Your data that can't be opened is kept aside on this phone, not deleted. Aagaaru starts empty, " +
                            "and you can restore your latest backup. If the data can be opened later, Home offers to bring it back."
                    } else {
                        "Your earlier data opens again, and today's data is kept aside on this phone, not deleted. Aagaaru restarts."
                    },
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    dataAsk = null
                    if (ask == "empty") vm.startEmptyKeepingData(restartApp) else vm.bringBackSetAside(restartApp)
                }) { Text(if (ask == "empty") "Start empty" else "Bring it back") }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { dataAsk = null }) { Text("Cancel") } },
        )
    }

    // Before Android asks for SMS access, say plainly what is read and what isn't (A7).
    var smsNote by remember { mutableStateOf(false) }
    val askSms: () -> Unit = { smsNote = true }
    if (smsNote) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { smsNote = false },
            // L2: the prominent disclosure Google Play asks for before a sensitive permission.
            title = { Text(androidx.compose.ui.res.stringResource(R.string.sms_disclosure_title)) },
            text = {
                androidx.compose.foundation.layout.Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        R.string.sms_disclosure_read, R.string.sms_disclosure_use, R.string.sms_disclosure_keep,
                        R.string.sms_disclosure_share, R.string.sms_disclosure_control,
                    ).forEach { Text(androidx.compose.ui.res.stringResource(it)) }
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { smsNote = false; onAskSms() }) {
                    Text(androidx.compose.ui.res.stringResource(R.string.sms_disclosure_allow))
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { smsNote = false }) {
                    Text(androidx.compose.ui.res.stringResource(R.string.sms_disclosure_not_now))
                }
            },
        )
    }
    var prefill by remember { mutableStateOf<com.inbakumar.finance.core.input.QuickEntry.Draft?>(null) }
    LaunchedEffect(openImport) {
        if (openImport) { onOpenImportUsed(); go(Route.IMPORT) }
    }
    LaunchedEffect(incoming) {
        if (incoming != null) {
            prefill = incoming
            onIncomingUsed()
            go(Route.ADD)
        }
    }

    val setupSteps = remember(resumed, settings, sms.canRead) {
        listOf(
            SetupStep("App lock", "Fingerprint or phone PIN when Aagaaru opens", settings.appLockOn, "Turn on") { vm.setAppLock(true) },
            SetupStep("Bank SMS", "Spends are added from bank SMS on this phone", sms.canRead, "Allow", onAction = askSms),
            SetupStep("Notifications", "Budget alerts and bill reminders", DeviceSetup.notificationsAllowed(context), "Allow") {
                if (android.os.Build.VERSION.SDK_INT >= 33) {
                    beforeLeaving()
                    askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            SetupStep("Run in the background", "No battery limits, so SMS and the daily summary aren't late", DeviceSetup.batteryUnrestricted(context), "Allow") {
                beforeLeaving()
                DeviceSetup.askBatteryUnrestricted(context)
            },
            SetupStep(
                "Backup", "A password and a folder for the weekly backup",
                settings.backupFolderName != null && settings.backupPasswordSet, "Set up",
            ) { stackText = "HOME," + Route.SETTINGS.name },
            // S3 (1.1.1): only for someone with an AI assistant and a shared folder, so it never holds setup open.
            SetupStep("Daily summary for your AI", "A folder where the morning summary file is written", settings.folderName != null, "Choose", optional = true, onAction = onPickFolder),
            // S2 (1.1.1): asked once. With no other expense app, totals come after refunds and the comparison is hidden.
            SetupStep(
                "Another expense app", "Do you still use another expense app beside Aagaaru?", settings.oldAppAnswered,
                "No, only Aagaaru", second = "Yes, still using it" to { vm.setNetOfRefunds(false) },
            ) { vm.setNetOfRefunds(true) },
        )
    }

    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var openTransaction by remember { mutableStateOf<TransactionEntity?>(null) }
    var editingTransaction by remember { mutableStateOf<TransactionEntity?>(null) }
    var pickingCategoryFor by remember { mutableStateOf<TransactionEntity?>(null) }
    var pickingForQuestion by remember { mutableStateOf<com.inbakumar.finance.core.questions.Question?>(null) }
    val questions by vm.questions.collectAsStateWithLifecycle()
    // The + button hides while a list scrolls down and comes back on scrolling up, so it never
    // sits over a chart or the last row.
    val fabVisible = remember { mutableStateOf(true) }
    val fabScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -4f) fabVisible.value = false else if (available.y > 4f) fabVisible.value = true
                return Offset.Zero
            }
        }
    }
    // The category picker lists the most used first (#72), then A to Z.
    val categoryNames = categories.rows.map { it.name }
        .sortedWith(compareByDescending<String> { categoryUses[it] ?: 0 }.thenBy { it.lowercase() })
        // R8: the 8 starter categories stay offered after the first one is used.
        .let { used -> used + defaultCategories.filter { d -> used.none { it.equals(d, ignoreCase = true) } } }

    LaunchedEffect(notice) {
        notice?.let { snackbar.showSnackbar(it); vm.noticeShown() }
    }
    // 1.1.1: a removal the snackbar offers to undo.
    val undoable by vm.undoable.collectAsStateWithLifecycle()
    LaunchedEffect(undoable) {
        undoable?.let { u ->
            val result = snackbar.showSnackbar(u.message, actionLabel = "Undo", duration = androidx.compose.material3.SnackbarDuration.Long)
            if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) u.undo()
            vm.undoableShown()
        }
    }
    // F23: the dashboard's figures, once Home's data is open (after the lock), and again when it changes.
    LaunchedEffect(home.loading, home.error, home.transactionCount, home.monthSpendPaise) {
        if (!home.loading && home.error == null) vm.loadWealth()
    }
    LaunchedEffect(route) {
        when (route) {
            Route.BEST_CARD -> vm.openBestCard()
            Route.SUBSCRIPTIONS -> vm.loadSubscriptions()
            Route.ADD -> { vm.loadTagNotes(); vm.loadHistory() }
            Route.ACCOUNTS, Route.CARDS -> vm.loadMyAccounts()
            Route.COMPARE -> vm.loadComparison()
            Route.DATA_HEALTH -> vm.loadDataHealth()
            Route.WEALTH -> vm.loadWealth()
            Route.INVESTMENTS -> vm.loadInvestments()
            Route.SUMMARY, Route.MY_AI -> vm.loadSummaries()
            else -> {}
        }
        fabVisible.value = true
    }
    BackHandler(enabled = drawer.isOpen) { scope.launch { drawer.close() } }
    BackHandler(enabled = !drawer.isOpen && stack.size > 1) { back() }

    val categoryOrder = remember(categories.rows) { categories.rows.mapIndexed { i, c -> c.name to i }.toMap() }
    val categoryLooks = remember(categories.rows) {
        categories.rows.filter { it.iconKey != null || it.colorIndex != null }.associate { it.name to CategoryLook(it.iconKey, it.colorIndex) }
    }
    CompositionLocalProvider(
        LocalCategoryOrder provides categoryOrder,
        LocalCategoryLooks provides categoryLooks,
        LocalFadeNonSpend provides settings.fadeNonSpend,
        com.inbakumar.finance.app.ui.LocalShopPictures provides shopPictures,
    ) {
    ModalNavigationDrawer(
        drawerState = drawer,
        // The category strip scrolls sideways, so the menu opens from its button there.
        gesturesEnabled = drawer.isOpen || route != Route.CATEGORY,
        drawerContent = {
            ModalDrawerSheet(drawerContainerColor = MaterialTheme.colorScheme.surface) {
              // Scrolls, so every item can be reached on a short screen or with large text.
              Column(Modifier.testTag("drawer").verticalScroll(rememberScrollState())) {
                Row(Modifier.padding(start = 24.dp, top = 24.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    BrandTile(40.dp)
                    Column(Modifier.padding(start = 12.dp)) {
                        Text("Aagaaru", style = MaterialTheme.typography.titleLarge)
                        Text(androidx.compose.ui.res.stringResource(R.string.nav_all_accounts), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                // UI3: the comparison with the old app goes once Don says he has retired it.
                Route.entries.filter { it.menuLabel != null && !(it == Route.COMPARE && settings.netOfRefunds) }.forEach { r ->
                    val badge = when (r) {
                        Route.REVIEW -> home.pendingDuplicates
                        Route.SMS -> sms.notUnderstood.size
                        Route.BILLS -> home.billsDueSoon
                        else -> 0
                    }
                    NavigationDrawerItem(
                        label = { Text(androidx.compose.ui.res.stringResource(r.labelRes)) },
                        icon = { Icon(menuIcon(r), contentDescription = null) },
                        badge = { if (badge > 0) Text(badge.toString()) },
                        selected = route == r || (r == Route.EXPENSES && route == Route.CATEGORY),
                        onClick = { goFromMenu(r); scope.launch { drawer.close() } },
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                    if (r == Route.HOME || r == Route.ACCOUNTS || r == Route.SUBSCRIPTIONS || r == Route.SMS) {
                        HorizontalDivider(Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
              }
            }
        },
    ) {
        Scaffold(
            modifier = Modifier.nestedScroll(fabScroll),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbar) },
            topBar = {
                TopAppBar(
                    title = {
                        if (route == Route.HOME) {
                            // N23: on a narrow screen the logo steps aside, so the name never wraps.
                            val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 360
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (wide) BrandTile(28.dp)
                                Text(
                                    "Aagaaru", style = MaterialTheme.typography.titleLarge, maxLines = 1, softWrap = false,
                                    modifier = Modifier.padding(start = if (wide) 10.dp else 0.dp),
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        // E10: every bottom tab opens the menu from the same top-left place as Home.
                        if (TABS.any { it.first == route }) {
                            IconButton(onClick = { scope.launch { drawer.open() } }) {
                                Icon(Icons.Rounded.Menu, contentDescription = "Open menu")
                            }
                        } else {
                            IconButton(onClick = ::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                        }
                    },
                    actions = {
                        if (route == Route.HOME) {
                            IconButton(onClick = { go(Route.BILLS) }) {
                                BadgedBox(badge = { if (home.billsDueSoon > 0) Badge { Text(home.billsDueSoon.toString()) } }) {
                                    Icon(Icons.Rounded.Notifications, contentDescription = "Bills due soon: ${home.billsDueSoon}")
                                }
                            }
                        }
                        if (route == Route.HOME || route == Route.EXPENSES) {
                            IconButton(onClick = { go(Route.TRANSACTIONS) }) { Icon(Icons.Rounded.Search, contentDescription = "Search transactions") }
                        }
                        // E7: the + sits up here on every screen that adds a spend, so it never covers a
                        // row's amount or a question's buttons, as in iPhone apps.
                        // R18 (1.1.1): Transactions too, where the round + covered the last row.
                        if (route in setOf(Route.EXPENSES, Route.CATEGORY, Route.TRANSACTIONS) && home.transactionCount > 0) {
                            IconButton(onClick = { go(Route.ADD) }) { Icon(Icons.Rounded.Add, contentDescription = "Add a spend") }
                        }
                        if (TABS.none { it.first == route }) {
                            IconButton(onClick = { scope.launch { drawer.open() } }) {
                                Icon(Icons.Rounded.Menu, contentDescription = "Open menu")
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                )
            },
            // UI1 question 4 (0.18.0): a round + on Home and Transactions; each list ends with space below its
            // last card, so the button never covers an amount. It hides while scrolling down.
            floatingActionButton = {
                if (route == Route.HOME && home.transactionCount > 0 && fabVisible.value) {
                    FloatingActionButton(
                        onClick = { go(Route.ADD) },
                        shape = androidx.compose.foundation.shape.CircleShape,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ) { Icon(Icons.Rounded.Add, contentDescription = "Add a spend") }
                }
            },
            bottomBar = {
                if (TABS.any { it.first == route }) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        TABS.forEach { (r, label) ->
                            NavigationBarItem(
                                selected = route == r,
                                onClick = { goFromMenu(r) },
                                modifier = Modifier.testTag("tab-" + r.name.lowercase()),
                                icon = { Icon(tabIcon(r), contentDescription = null) },
                                // P1 (Don, 24 Dec): one line, shrinking a little to fit, so "Transactions" never breaks.
                                label = {
                                    com.inbakumar.finance.app.ui.OneLineText(
                                        androidx.compose.ui.res.stringResource(label), MaterialTheme.typography.labelMedium,
                                        minSize = 9.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    )
                                },
                            )
                        }
                    }
                }
            },
        ) { padding ->
            val m = Modifier.padding(padding)
            when (route) {
                Route.HOME -> HomeScreen(
                    cardActs = cardInsights?.toAct?.map { it.second.title }.orEmpty(),
                    onCards = { go(Route.BEST_CARD) },
                    onLoadCards = vm::loadCardInsights,
                    emailFileMillis = settings.emailImport?.fileMillis?.takeIf { settings.folderName != null && it > 0 },
                    onEmailFile = { go(Route.SETTINGS) },
                    state = home,
                    ownerName = settings.ownerName,
                    dashboard = wealth.dashboard,
                    onWealth = { go(Route.WEALTH) },
                    zone = zone,
                    onViewCharts = { vm.expensesThisMonth(); go(Route.EXPENSES) },
                    onManageBudgets = { go(Route.BUDGETS) },
                    onViewTransactions = { go(Route.TRANSACTIONS) },
                    onOpenTransaction = { id -> openTransaction = home.latest.firstOrNull { it.id == id } },
                    onCash = { vm.setQuery("Cash"); go(Route.TRANSACTIONS) },
                    onAccounts = { go(Route.ACCOUNTS) },
                    onViewBills = { go(Route.BILLS) },
                    onBillPaid = vm::markBillPaid,
                    onImport = { go(Route.IMPORT) },
                    onReview = { go(Route.REVIEW) },
                    onQuestions = { go(Route.QUESTIONS) },
                    onDataHealth = { go(Route.DATA_HEALTH) },
                    modifier = m,
                    smsCanRead = sms.canRead,
                    onTurnOnSms = askSms,
                    onSmsSettings = onSmsSettings,
                    smsNotUnderstood = sms.notUnderstood.size,
                    smsLastRead = sms.lastReadMillis,
                    smsReading = sms.reading,
                    onReadSmsNow = { vm.readSms() },
                    onOpenSms = { go(Route.SMS) },
                    onFixHealth = { where ->
                        if (where == "bring_back") dataAsk = "bring_back" else go(if (where == "setup") Route.SETUP else Route.SETTINGS)
                    },
                    onRetryOpen = vm::retryOpen,
                    onStartEmpty = { dataAsk = "empty" },
                    setupDone = setupSteps.count { it.done && !it.optional },
                    setupTotal = setupSteps.count { !it.optional },
                    showSetup = !settings.setupDismissed,
                    onSetup = { go(Route.SETUP) },
                    onClassify = { go(Route.CATEGORIES) },
                    onExpensesMonth = { month -> vm.setExpensesMonth(month); go(Route.EXPENSES) },
                    onInsight = { line ->
                        when (line.kind) {
                            com.inbakumar.finance.core.insights.InsightLine.Kind.BUDGET -> go(Route.BUDGETS)
                            com.inbakumar.finance.core.insights.InsightLine.Kind.TOP_CATEGORY ->
                                home.insightCategory?.let { vm.openCategory(it); go(Route.CATEGORY) } ?: go(Route.EXPENSES)
                            com.inbakumar.finance.core.insights.InsightLine.Kind.LAST_MONTH -> {
                                vm.setExpensesMonth(vm.currentMonth().minusMonths(1)); go(Route.EXPENSES)
                            }
                            else -> go(Route.EXPENSES)
                        }
                    },
                    onMoneyIn = { go(Route.MONEY_IN) },
                    questions = questions,
                    onAnswer = { q, code ->
                        when (code) {
                            com.inbakumar.finance.core.questions.QuestionFinder.EDIT ->
                                scope.launch { editingTransaction = vm.transactionById(q.entryId) }
                            com.inbakumar.finance.core.questions.QuestionFinder.PICK -> pickingForQuestion = q
                            else -> vm.answerQuestion(q, code)
                        }
                    },
                )
                Route.EXPENSES -> ExpensesScreen(
                    state = expenses,
                    onMonth = vm::setExpensesMonth,
                    onCategory = { vm.openCategory(it); go(Route.CATEGORY) },
                    modifier = m,
                    onOpenMonth = { month -> openMonthSpends(month) },
                )
                Route.CATEGORY -> CategoryDetailScreen(
                    state = categoryDetail,
                    zone = zone,
                    onCategory = vm::openCategory,
                    onMonth = vm::setExpensesMonth,
                    onOpen = { openTransaction = it },
                    modifier = m,
                )
                Route.TRANSACTIONS -> TransactionsScreen(
                    state = transactions,
                    zone = zone,
                    onMonth = vm::setTransactionsMonth,
                    onQuery = vm::setQuery,
                    onOpen = { openTransaction = it },
                    modifier = m,
                    onQuick = vm::setQuickFilter,
                    onKinds = vm::setKindFilter,
                    onFilters = { showFilters = true },
                    onClearFilters = { vm.setSearchFilters(SearchFilters()) },
                    thisMonth = vm.currentMonth(),
                    queryText = queryText,
                )
                Route.BUDGETS -> BudgetsScreen(
                    state = budgets,
                    hasTransactions = today.transactionCount > 0,
                    onSuggest = vm::suggestBudgets,
                    onSave = vm::setBudget,
                    onRemove = vm::removeBudget,
                    modifier = m,
                    onSetMonthly = vm::setMonthlyBudget,
                    categories = categoryNames,
                    periodLabel = home.periodLabel,
                    newMonthFrom = run {
                        val now = java.time.LocalDate.now(zone)
                        val start = com.inbakumar.finance.core.period.FinMonth.start(
                            com.inbakumar.finance.core.period.FinMonth.of(now, com.inbakumar.finance.app.data.Period.startDay),
                            com.inbakumar.finance.app.data.Period.startDay,
                        )
                        start.takeIf { java.time.temporal.ChronoUnit.DAYS.between(it, now) in 0..2 }
                            ?.format(java.time.format.DateTimeFormatter.ofPattern("d MMM", java.util.Locale.ENGLISH))
                    },
                )
                Route.BILLS -> BillsScreen(
                    savingsPaise = wealth.dashboard?.netWorth?.bankPaise,
                    state = bills,
                    zone = zone,
                    hasTransactions = today.transactionCount > 0,
                    onPaid = vm::markBillPaid,
                    onUndoPaid = vm::undoBillPaid,
                    onSave = vm::saveBill,
                    onStop = vm::stopBill,
                    onResume = vm::resumeBill,
                    modifier = m,
                )
                Route.ACCOUNTS -> AccountsScreen(
                    accounts, zone, modifier = m,
                    onSaveAccount = vm::saveMyAccount, onRemoveAccount = vm::removeMyAccount, onCheckBalance = checkBalance,
                    onOpenAccount = { last4 ->
                        vm.setQuery("")
                        vm.setSearchFilters(SearchFilters(last4 = last4))
                        go(Route.TRANSACTIONS)
                    },
                )
                Route.CATEGORIES -> CategoriesScreen(
                    state = categories,
                    onAdd = vm::addCategory,
                    onCounted = vm::setCategoryCounted,
                    modifier = m,
                    onRegularity = vm::setCategoryRegularity,
                    uses = categoryUses,
                    onAddWithLook = vm::addCategoryWithLook,
                    onEdit = vm::editCategory,
                    onDelete = vm::deleteCategory,
                )
                Route.REPORT -> ReportScreen(
                    state = report,
                    hasTransactions = today.transactionCount > 0,
                    onOpen = { vm.loadReport() },
                    onMonth = vm::loadReport,
                    modifier = m,
                    extra = reports14,
                    onLoadExtra = vm::loadReports14,
                )
                Route.REVIEW -> ReviewScreen(
                    state = review,
                    zone = zone,
                    onDecide = vm::decide,
                    onUndo = vm::undo,
                    modifier = m,
                )
                Route.SMS -> SmsScreen(
                    state = sms,
                    zone = zone,
                    onTurnOn = askSms,
                    onOpenSettings = onSmsSettings,
                    onReadNow = { vm.readSms() },
                    onDismiss = vm::dismissSms,
                    modifier = m,
                    onTeach = vm::teachSms,
                )
                Route.BEST_CARD -> BestCardScreen(
                    state = bestCard,
                    onPlace = vm::setBestCardPlace,
                    onAmount = vm::setBestCardAmount,
                    onShop = vm::setBestCardShop,
                    modifier = m,
                    onPickRules = onPickCardRules,
                    onLink = vm::linkCard,
                    onSearchCards = vm::searchCards,
                    onAddCatalogueCard = vm::addCatalogueCard,
                    onAddOwnCard = vm::addOwnCard,
                    onRemoveCard = vm::removeMyCard,
                    catalogueNames = remember { vm.catalogueNames() },
                    insights = cardInsights,
                    onLoadInsights = vm::loadCardInsights,
                )
                Route.SUBSCRIPTIONS -> SubscriptionsScreen(subscriptions, zone, modifier = m)
                Route.SETTINGS -> SettingsScreen(
                    state = settings,
                    zone = zone,
                    onAllowScreenshots = vm::setAllowScreenshots,
                    onPickFolder = onPickFolder,
                    onShareNow = vm::shareWithIlakya,
                    onStopSharing = onStopSharing,
                    modifier = m,
                    onHideAmounts = vm::setHideAmounts,
                    onAppLock = vm::setAppLock,
                    onWidgetShowsAmounts = vm::setWidgetShowsAmounts,
                    onUndoEmailImport = vm::undoLastEmailImport,
                    onSalaryEarly = vm::setSalaryEarlyDays,
                    onTheme = vm::setTheme,
                    onPalette = vm::setPalette,
                    onDecoration = vm::setDecoration,
                    onFade = vm::setFadeNonSpend,
                    onNetOfRefunds = vm::setNetOfRefunds,
                    onAiBridge = vm::setAiBridge,
                    backup = backup,
                    onMonthStart = vm::setMonthStartDay,
                    onAverage = vm::setAverageMonths,
                    onCash = vm::setCashIsSpend,
                    onRemoveOwnPayee = vm::removeOwnPayee,
                    onRemoveShopRule = vm::removeShopRule,
                    onRemoveShopCategory = vm::removeShopCategoryRule,
                    onSetup = { go(Route.SETUP) },
                    onWelcome = vm::showWelcomeAgain,
                    onDeleteAll = {
                        // Opens Aagaaru again, empty, in a fresh process.
                        vm.deleteAllData(restartApp)
                    },
                )
                Route.ADD -> androidx.compose.runtime.key(prefill) { AddTransactionScreen(
                    prefill = prefill,
                    categories = categoryNames,
                    accounts = pickAccounts(accounts.rows),
                    pastTagNotes = pastTagNotes,
                    zone = zone,
                    onSave = { entry, addMore, done ->
                        vm.addTransaction(entry) { saved -> done(saved); if (saved) prefill = null; if (saved && !addMore) back() }
                    },
                    onManageCategories = { go(Route.CATEGORIES) },
                    onAddCategory = vm::addCategoryWithLook,
                    modifier = m,
                    pastEntries = pastEntries,
                    suggest = vm::categorySuggestions,
                ) }
                // UI3 (0.17.0): the Insights tab gathers the analysis screens; budgets and bills open from it.
                Route.PLAN -> MoreScreen(
                    title = androidx.compose.ui.res.stringResource(R.string.tab_plan),
                    tag = "insights",
                    items = listOf(
                        MoreItem("Summary", "This month, last month and both years", Icons.Rounded.Summarize, 0) { go(Route.SUMMARY) },
                        MoreItem("Spending analysis", "Charts by category and month", Icons.Rounded.PieChart, 0) { go(Route.EXPENSES) },
                        MoreItem("Money in", "Salary, refunds and cashback", Icons.Rounded.Savings, 0) { go(Route.MONEY_IN) },
                        MoreItem("Budgets", "Monthly and category budgets", Icons.Rounded.AccountBalanceWallet, 0) { go(Route.BUDGETS) },
                        MoreItem("Bills", "Due dates and reminders", Icons.Rounded.Event, home.billsDueSoon) { go(Route.BILLS) },
                        MoreItem("Net worth", "What you own and owe, loans, insurance", Icons.Rounded.AccountBalance, 0) { go(Route.WEALTH) },
                        MoreItem("Investments", "Funds, stocks, PF, SIPs and your mix", Icons.Rounded.PieChart, 0) { go(Route.INVESTMENTS) },
                        MoreItem("Monthly report", "What went wrong this month", Icons.Rounded.Insights, 0) { go(Route.REPORT) },
                        MoreItem("Subscriptions", null, Icons.Rounded.Autorenew, 0) { go(Route.SUBSCRIPTIONS) },
                    ),
                    modifier = m,
                )
                Route.CARDS -> Column(m.fillMaxSize()) {
                    Group {
                        GroupRow("Best card to use", "Open", subtitle = "Which card earns most where you pay", divider = false, onClick = { go(Route.BEST_CARD) })
                    }
                    AccountsScreen(
                        accounts, zone, modifier = Modifier.weight(1f),
                        onSaveAccount = vm::saveMyAccount, onRemoveAccount = vm::removeMyAccount, onCheckBalance = checkBalance,
                        onOpenAccount = { last4 ->
                            vm.setQuery("")
                            vm.setSearchFilters(SearchFilters(last4 = last4))
                            go(Route.TRANSACTIONS)
                        },
                    )
                }
                // UI3 (0.17.0): Profile holds settings, data care and help.
                Route.MORE -> MoreScreen(
                    title = androidx.compose.ui.res.stringResource(R.string.title_more),
                    items = listOfNotNull(
                        MoreItem("Settings", "Theme, lock, privacy, backup", Icons.Rounded.Settings, 0) { go(Route.SETTINGS) },
                        MoreItem("Data health", "Balances, quiet banks, job times", Icons.Rounded.HealthAndSafety, 0) { go(Route.DATA_HEALTH) },
                        MoreItem("Bank SMS", null, Icons.Rounded.Sms, sms.notUnderstood.size) { go(Route.SMS) },
                        MoreItem("Review duplicates", null, Icons.Rounded.ContentCopy, home.pendingDuplicates) { go(Route.REVIEW) },
                        MoreItem("Import backup", null, Icons.Rounded.FileOpen, 0) { go(Route.IMPORT) },
                        if (settings.netOfRefunds) null
                        else MoreItem("Compare with another app", "Each month in both apps", Icons.AutoMirrored.Rounded.CompareArrows, 0) { go(Route.COMPARE) },
                        MoreItem("Categories", "Counted in reports, Regular or Exceptional", Icons.Rounded.Category, 0) { go(Route.CATEGORIES) },
                        MoreItem("My AI", if (myAi.on) myAi.app.label else "Off", Icons.Rounded.AutoAwesome, 0) { go(Route.MY_AI) },
                        MoreItem("Setup checklist", "${setupSteps.count { it.done }} of ${setupSteps.size} done", Icons.Rounded.TaskAlt, 0) { go(Route.SETUP) },
                        MoreItem("Help", null, Icons.AutoMirrored.Rounded.HelpOutline, 0) { go(Route.HELP) },
                    ),
                    modifier = m,
                )
                Route.DATA_HEALTH -> {
                    // T5: refreshed with Data health itself, and after a Bring back.
                    val removed = remember(dataHealth) { vm.removedEntries() }
                    DataHealthScreen(
                        state = dataHealth, zone = zone, modifier = m, onUndoFixes = vm::undoMoneyFixes,
                        removed = removed, onRestore = { key -> vm.restoreEntry(key) }, onUndoAi = vm::undoAiChanges,
                    )
                }
                Route.WEALTH -> com.inbakumar.finance.app.ui.WealthScreen(state = wealth, actions = vm.wealthActions.copy(onInvestments = { go(Route.INVESTMENTS) }), modifier = m)
                // P16 (1.2.0)
                Route.INVESTMENTS -> com.inbakumar.finance.app.ui.InvestmentsScreen(state = invest, actions = vm.investActions, modifier = m)
                // UI3 (0.18.0): one inbox for everything that waits on Don.
                Route.QUESTIONS -> com.inbakumar.finance.app.ui.QuestionsInboxScreen(
                    questions = questions,
                    duplicates = home.pendingDuplicates,
                    notUnderstood = sms.notUnderstood.size,
                    billsDue = home.billsDueSoon,
                    smsStale = sms.canRead && sms.lastReadMillis?.let { System.currentTimeMillis() - it > 26L * 3_600_000 } == true,
                    onAnswer = { q, code ->
                        when (code) {
                            com.inbakumar.finance.core.questions.QuestionFinder.EDIT ->
                                scope.launch { editingTransaction = vm.transactionById(q.entryId) }
                            com.inbakumar.finance.core.questions.QuestionFinder.PICK -> pickingForQuestion = q
                            else -> vm.answerQuestion(q, code)
                        }
                    },
                    onDuplicates = { go(Route.REVIEW) },
                    onSms = { go(Route.SMS) },
                    onBills = { go(Route.BILLS) },
                    onReadSms = { vm.readSms() },
                    modifier = m,
                )
                Route.COMPARE -> CompareScreen(
                    state = comparison, zone = zone, onMonth = vm::selectComparisonMonth, onOpen = { openTransaction = it }, modifier = m,
                    onPickFile = onPickCompareFile, onBackToImport = { vm.loadComparison(null) },
                )
                Route.SETUP -> SetupScreen(
                    steps = setupSteps,
                    smsCanRead = sms.canRead,
                    smsReading = smsReadingNow,
                    onStartFromSms = vm::startFromSms,
                    onVivoAutostart = DeviceSetup.guide?.let { { beforeLeaving(); DeviceSetup.openBrandAutostart(context) } },
                    brandGuide = DeviceSetup.guide,
                    onClose = { vm.dismissSetup(); back() },
                    modifier = m,
                )
                Route.SUMMARY -> SummaryScreen(
                    summaries = summaries,
                    aiOn = myAi.on,
                    onAskAi = { go(Route.MY_AI) },
                    onTurnOnAi = { go(Route.MY_AI) },
                    modifier = m,
                    onPdf = onPdf,
                )
                Route.MONEY_IN -> MoneyInScreen(
                    state = moneyIn, zone = zone, onMonth = vm::setMoneyInMonth, onOpen = { openTransaction = it }, modifier = m,
                    monthStartDay = settings.monthStartDay, onChangeMonthStart = { go(Route.SETTINGS) },
                )
                Route.MY_AI -> MyAiScreen(
                    state = myAi,
                    figures = aiFigures,
                    onOn = vm::setMyAiOn,
                    onApp = vm::setMyAiApp,
                    onAutomation = vm::setAutomation,
                    onNeedText = { vm.loadSummaries() },
                    modifier = m,
                )
                Route.HELP -> HelpScreen(
                    version = remember {
                        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
                    },
                    problemReport = remember { runCatching { (context.applicationContext as FinanceApp).crashLog.pendingReport() }.getOrNull() },
                    modifier = m,
                )
                Route.IMPORT -> ImportScreen(
                    importUi = importUi,
                    existingTransactions = today.transactionCount,
                    zone = zone,
                    onChoose = onChooseFile,
                    modifier = m,
                    statement = statement,
                    onPickStatement = onPickStatement,
                    onMapping = vm::setStatementMapping,
                    onImportStatement = vm::importStatement,
                    onCancelStatement = vm::cancelStatement,
                    onPickScreenshots = onPickScreenshots,
                    lastImport = lastImport,
                    onUndoImport = vm::undoImport,
                    onAddAnyway = vm::addSkippedAnyway,
                    screenshots = screenshots,
                    onTickScreenshot = vm::tickScreenshotRow,
                    onAddScreenshots = vm::addScreenshotRows,
                    onCancelScreenshots = vm::cancelScreenshots,
                    cardPassword = cardPassword,
                    onCardPassword = vm::submitCardPassword,
                    onCancelCardPassword = vm::cancelCardPassword,
                    lastCardStatement = lastCardStatement,
                    statementsWaiting = remember(lastImport, cardPassword) { vm.statementsWaiting() },
                    onTypeWaitingPassword = vm::askWaitingStatementPassword,
                )
            }
        }
    }


    openTransaction?.let { t ->
        LaunchedEffect(t.id) { vm.loadHistory() }
        var likelyPurchase by remember(t.id) { mutableStateOf<com.inbakumar.finance.app.data.TransactionEntity?>(null) }
        LaunchedEffect(t.id) { likelyPurchase = vm.likelyPurchaseFor(t) }
        val suggestions = remember(t.id, pastEntries) { vm.categorySuggestions(t.merchant, t.amountPaise, t.timeMillis) }
        var picked by remember(t.id) { mutableStateOf<com.inbakumar.finance.core.classify.Regularity?>(null) }
        TransactionSheet(
            t = t,
            zone = zone,
            categories = categoryNames,
            suggestions = suggestions,
            namedByYou = t.merchant?.trim()?.lowercase()?.let { it in namesGiven } == true,
            onMoreCategories = { pickingCategoryFor = t; openTransaction = null },
            // T2: the sheet stays open after a category pick and ticks the new one; Done or a swipe closes it.
            onCategory = { c -> vm.setCategory(t.id, c); openTransaction = t.copy(category = c) },
            // T5: any entry can be removed, with Undo; T4: one an SMS added can also skip messages like it.
            onDelete = { vm.removeEntry(t); openTransaction = null },
            onAlwaysForShop = t.merchant?.takeIf { it.isNotBlank() && t.kind in com.inbakumar.finance.app.data.SPEND_KINDS }
                ?.let { shop -> { vm.alwaysCategoryForShop(shop, com.inbakumar.finance.app.ui.categoryName(t.category)) } },
            onNotTransaction = if (t.origin == "sms") ({ vm.removeEntry(t, notTransaction = true); openTransaction = null }) else null,
            categoryClass = transactions.categoryClass[com.inbakumar.finance.app.ui.categoryName(t.category)],
            onCategoryClass = { r -> vm.setCategoryRegularity(com.inbakumar.finance.app.ui.categoryName(t.category), r) },
            onDismiss = { openTransaction = null },
            onEdit = { editingTransaction = t; openTransaction = null },
            // 1.1 (P10): the sheet stays open after a pick and shows it at once; Don closes it himself.
            regularity = picked ?: transactions.regularity[t.id] ?: com.inbakumar.finance.core.classify.Regularity.from(t.regularityOwn),
            onRegularity = { r, wholeShop ->
                vm.setRegularity(t, r, wholeShop)
                picked = r ?: com.inbakumar.finance.core.classify.Regularity.UNCLASSIFIED
            },
            onOwnPayee = { vm.markOwnPayee(t); openTransaction = null },
            onShopPicture = {
                pictureFor = com.inbakumar.finance.app.ui.shopTitle(t)
                openTransaction = null
                beforeLeaving()
                pickShopPicture.launch(
                    androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            },
            likelyPurchase = likelyPurchase,
            onRemoveShopPicture = com.inbakumar.finance.app.ui.shopPictureKey(t)?.takeIf { it in shopPictures }?.let { key ->
                { vm.removeShopPicture(key); openTransaction = null }
            },
        )
    }
    // #104, #105: the full picker for one spend, with search, New and suggestions first.
    pickingCategoryFor?.let { t ->
        com.inbakumar.finance.app.ui.CategoryPickerSheet(
            categories = categoryNames,
            current = com.inbakumar.finance.app.ui.categoryName(t.category),
            onPick = { c -> vm.setCategory(t.id, c); pickingCategoryFor = null; openTransaction = t.copy(category = c) },
            onManage = { pickingCategoryFor = null; go(Route.CATEGORIES) },
            onNew = { edit ->
                vm.addCategoryWithLook(edit)
                vm.setCategory(t.id, edit.name.trim())
                pickingCategoryFor = null
            },
            onDismiss = { pickingCategoryFor = null },
            suggested = remember(t.id, pastEntries) { vm.categorySuggestions(t.merchant, t.amountPaise, t.timeMillis) },
        )
    }
    pickingForQuestion?.let { q ->
        com.inbakumar.finance.app.ui.CategoryPickerSheet(
            categories = categoryNames,
            current = "",
            onPick = { c ->
                vm.answerQuestion(q, com.inbakumar.finance.core.questions.QuestionFinder.CATEGORY_PREFIX + c)
                pickingForQuestion = null
            },
            onManage = { pickingForQuestion = null; go(Route.CATEGORIES) },
            onNew = { edit ->
                vm.addCategoryWithLook(edit)
                vm.answerQuestion(q, com.inbakumar.finance.core.questions.QuestionFinder.CATEGORY_PREFIX + edit.name.trim())
                pickingForQuestion = null
            },
            onDismiss = { pickingForQuestion = null },
        )
    }
    if (showFilters) {
        SearchFiltersSheet(
            current = transactions.filters,
            cards = accounts.rows.mapNotNull { it.accountLast4 }.distinct(),
            categories = categoryNames,
            onApply = { vm.setSearchFilters(it); showFilters = false },
            onDismiss = { showFilters = false },
            thisMonth = vm.currentMonth(),
            monthStartDay = settings.monthStartDay,
        )
    }
    editingTransaction?.let { t ->
        var original by remember(t) { mutableStateOf<String?>(null) }
        LaunchedEffect(t) { original = vm.originalOf(t) }
        EditTransactionSheet(
            t = t,
            zone = zone,
            original = original,
            onSave = { amount, merchant, time, kind, renameAll -> vm.editTransaction(t, amount, merchant, time, kind, renameAll); editingTransaction = null },
            onDismiss = { editingTransaction = null },
        )
    }
    }
}

private fun menuIcon(r: Route): ImageVector = when (r) {
    Route.HOME -> Icons.Rounded.Home
    Route.EXPENSES -> Icons.Rounded.PieChart
    Route.TRANSACTIONS -> Icons.Rounded.SwapVert
    Route.BUDGETS -> Icons.Rounded.Savings
    Route.BILLS -> Icons.Rounded.Event
    Route.ACCOUNTS -> Icons.Rounded.AccountBalance
    Route.CATEGORIES -> Icons.Rounded.Category
    Route.REPORT -> Icons.Rounded.Insights
    Route.REVIEW -> Icons.Rounded.ContentCopy
    Route.SMS -> Icons.Rounded.Sms
    Route.IMPORT -> Icons.Rounded.FileOpen
    Route.BEST_CARD -> Icons.Rounded.CreditCard
    Route.SUBSCRIPTIONS -> Icons.Rounded.Autorenew
    Route.SETTINGS -> Icons.Rounded.Settings
    Route.CATEGORY -> Icons.Rounded.Category
    Route.ADD -> Icons.Rounded.Add
    Route.COMPARE -> Icons.AutoMirrored.Rounded.CompareArrows
    Route.SETUP -> Icons.Rounded.TaskAlt
    Route.PLAN -> Icons.Rounded.Insights
    Route.CARDS -> Icons.Rounded.CreditCard
    Route.MORE -> Icons.Rounded.AccountCircle
    Route.SUMMARY -> Icons.Rounded.Summarize
    Route.MONEY_IN -> Icons.Rounded.Savings
    Route.MY_AI -> Icons.Rounded.AutoAwesome
    Route.HELP -> Icons.AutoMirrored.Rounded.HelpOutline
    Route.DATA_HEALTH -> Icons.Rounded.HealthAndSafety
    Route.WEALTH -> Icons.Rounded.AccountBalance
    Route.INVESTMENTS -> Icons.Rounded.PieChart
    Route.QUESTIONS -> Icons.Rounded.NotificationsActive
}

private fun tabIcon(r: Route): ImageVector = when (r) {
    Route.HOME -> Icons.Rounded.Home
    Route.TRANSACTIONS -> Icons.AutoMirrored.Rounded.ReceiptLong
    Route.PLAN -> Icons.Rounded.Insights
    Route.CARDS -> Icons.Rounded.CreditCard
    else -> Icons.Rounded.AccountCircle
}

/** E2 (1.1.1): the most of a shared text that is read for a spend. */
private const val SHARED_TEXT_MAX = 500
