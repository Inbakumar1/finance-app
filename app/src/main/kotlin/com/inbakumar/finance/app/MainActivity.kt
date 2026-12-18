package com.inbakumar.finance.app

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.lifecycle.ViewModelProvider
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.inbakumar.finance.app.ui.BillsScreen
import com.inbakumar.finance.app.ui.BudgetsScreen
import com.inbakumar.finance.app.ui.FinanceTheme
import com.inbakumar.finance.app.ui.FinanceViewModel
import com.inbakumar.finance.app.lock.AppLock
import com.inbakumar.finance.app.ui.ImportScreen
import com.inbakumar.finance.app.ui.LockScreen
import com.inbakumar.finance.app.ui.ReportScreen
import com.inbakumar.finance.app.ui.ReviewScreen
import com.inbakumar.finance.app.ui.TodayScreen
import java.time.ZoneId

class MainActivity : FragmentActivity() {
    private val lockState get() = (application as FinanceApp).lock
    private val crashLog get() = (application as FinanceApp).crashLog
    private val lockMessage = mutableStateOf<String?>(null)
    private lateinit var appLock: AppLock
    private val vm: FinanceViewModel by lazy { ViewModelProvider(this)[FinanceViewModel::class.java] }

    /** Why the app closed last time, if it closed unexpectedly. Shown once after unlocking. */
    private val crashReport = mutableStateOf<String?>(null)

    // The system file picker, registered here and not inside a screen, so a picked file still
    // arrives when the lock screen is showing or the activity was recreated. No storage
    // permission is needed and the app sees only the one file Don picks.
    private val openDocument = registerForActivityResult(ActivityResultContracts.OpenDocument()) { onFilePicked(it) }
    private val getContent = registerForActivityResult(ActivityResultContracts.GetContent()) { onFilePicked(it) }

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
        appLock = AppLock(
            this,
            onSuccess = { lockMessage.value = null; lockState.onUnlocked() },
            onError = { lockMessage.value = it },
        )
        // Money screens stay out of screenshots and the recent-apps preview.
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        val zone = (application as FinanceApp).repository.zone
        setContent {
            FinanceTheme {
                if (!lockState.unlocked) {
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
                    MainContent(zone, onChooseFile = ::chooseBackupFile)
                    crashReport.value?.let { report ->
                        CrashReportDialog(
                            report = report,
                            onCopy = {
                                val clipboard = getSystemService(ClipboardManager::class.java)
                                clipboard?.setPrimaryClip(ClipData.newPlainText("Aagaaru report", report))
                                Toast.makeText(this, "Report copied. Paste it to Claude.", Toast.LENGTH_LONG).show()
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

    override fun onStart() {
        super.onStart()
        lockState.onReturned(System.currentTimeMillis())
    }

    override fun onStop() {
        super.onStop()
        // A screen rotation is not leaving the app.
        if (!isChangingConfigurations) lockState.onLeft(System.currentTimeMillis())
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
                    "Copy it and paste it to Claude so it can be fixed.\n\n" + report.lineSequence().take(3).joinToString("\n"),
            )
        },
        confirmButton = { TextButton(onClick = onCopy) { Text("Copy report") } },
        dismissButton = { TextButton(onClick = onLater) { Text("Not now") } },
    )
}

@Composable
private fun MainContent(zone: ZoneId, onChooseFile: () -> Unit) {
    val vm: FinanceViewModel = viewModel()
    val today by vm.today.collectAsStateWithLifecycle()
    val importUi by vm.importUi.collectAsStateWithLifecycle()
    val review by vm.review.collectAsStateWithLifecycle()
    val budgets by vm.budgets.collectAsStateWithLifecycle()
    val report by vm.report.collectAsStateWithLifecycle()
    val bills by vm.bills.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface, modifier = Modifier.testTag("tabs")) {
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                    label = { Text("Today") },
                )
                NavigationBarItem(
                    selected = tab == 5,
                    onClick = { tab = 5 },
                    icon = { Icon(Icons.Filled.DateRange, contentDescription = null) },
                    label = { Text("Bills") },
                )
                NavigationBarItem(
                    selected = tab == 3,
                    onClick = { tab = 3 },
                    icon = { Icon(Icons.Filled.ShoppingCart, contentDescription = null) },
                    label = { Text("Budgets") },
                )
                NavigationBarItem(
                    selected = tab == 4,
                    onClick = { tab = 4 },
                    icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = null) },
                    label = { Text("Report") },
                )
                NavigationBarItem(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    icon = { Icon(Icons.Filled.Check, contentDescription = null) },
                    label = { Text("Review") },
                )
            }
        },
    ) { padding ->
        when (tab) {
            0 -> TodayScreen(
                today,
                zone,
                onImport = { tab = 1 },
                onReview = { tab = 2 },
                onBills = { tab = 5 },
                modifier = Modifier.padding(padding),
            )
            3 -> BudgetsScreen(
                state = budgets,
                hasTransactions = today.transactionCount > 0,
                onSuggest = vm::suggestBudgets,
                onSave = vm::setBudget,
                onRemove = vm::removeBudget,
                modifier = Modifier.padding(padding),
            )
            5 -> BillsScreen(
                state = bills,
                zone = zone,
                hasTransactions = today.transactionCount > 0,
                onPaid = vm::markBillPaid,
                onUndoPaid = vm::undoBillPaid,
                onSave = vm::saveBill,
                onStop = vm::stopBill,
                onResume = vm::resumeBill,
                modifier = Modifier.padding(padding),
            )
            4 -> ReportScreen(
                state = report,
                hasTransactions = today.transactionCount > 0,
                onOpen = { vm.loadReport() },
                onMonth = vm::loadReport,
                modifier = Modifier.padding(padding),
            )
            2 -> ReviewScreen(
                state = review,
                zone = zone,
                onDecide = vm::decide,
                onUndo = vm::undo,
                modifier = Modifier.padding(padding),
            )
            else -> ImportScreen(
                importUi = importUi,
                existingTransactions = today.transactionCount,
                zone = zone,
                onChoose = onChooseFile,
                modifier = Modifier.padding(padding),
            )
        }
    }
}
