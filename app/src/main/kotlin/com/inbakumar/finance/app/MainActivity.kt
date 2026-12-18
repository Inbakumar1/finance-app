package com.inbakumar.finance.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.inbakumar.finance.app.ui.FinanceTheme
import com.inbakumar.finance.app.ui.FinanceViewModel
import com.inbakumar.finance.app.ui.ImportScreen
import com.inbakumar.finance.app.ui.TodayScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Money screens stay out of screenshots and the recent-apps preview.
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        val zone = (application as FinanceApp).repository.zone
        setContent {
            FinanceTheme {
                val vm: FinanceViewModel = viewModel()
                val today by vm.today.collectAsStateWithLifecycle()
                val importUi by vm.importUi.collectAsStateWithLifecycle()
                var tab by rememberSaveable { mutableIntStateOf(0) }

                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    bottomBar = {
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                            NavigationBarItem(
                                selected = tab == 0,
                                onClick = { tab = 0 },
                                icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                                label = { Text("Today") },
                            )
                            NavigationBarItem(
                                selected = tab == 1,
                                onClick = { tab = 1 },
                                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                                label = { Text("Import") },
                            )
                        }
                    },
                ) { padding ->
                    when (tab) {
                        0 -> TodayScreen(today, zone, onImport = { tab = 1 }, modifier = Modifier.padding(padding))
                        else -> ImportScreen(
                            importUi = importUi,
                            existingTransactions = today.transactionCount,
                            zone = zone,
                            onPicked = vm::importBackupCsv,
                            modifier = Modifier.padding(padding),
                        )
                    }
                }
            }
        }
    }
}
