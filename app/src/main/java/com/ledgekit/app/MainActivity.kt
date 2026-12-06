package com.ledgekit.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ledgekit.app.ui.screens.*
import com.ledgekit.app.ui.theme.LedgeKitTheme
import com.ledgekit.app.viewmodel.FinanceViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: FinanceViewModel = viewModel()
            val state by vm.uiState.collectAsState()
            val context = LocalContext.current

            var tab by remember { mutableIntStateOf(0) }
            var showAddSheet by remember { mutableStateOf(false) }

            val cashewSqlLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    Toast.makeText(context, "Importing Cashew database...", Toast.LENGTH_SHORT).show()
                    vm.importCashewSql(uri) { res ->
                        res.onSuccess { s ->
                            Toast.makeText(
                                context,
                                "Imported ${s.transactions} txns, ${s.categories} categories, ${s.wallets} wallets!",
                                Toast.LENGTH_LONG
                            ).show()
                        }.onFailure { err ->
                            Toast.makeText(context, "Import failed: ${err.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }

            val exportCsvLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("text/csv")
            ) { uri ->
                if (uri != null) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(vm.buildExportCsv().toByteArray(Charsets.UTF_8))
                    }
                    Toast.makeText(context, "Exported CSV", Toast.LENGTH_SHORT).show()
                }
            }

            val importCsvLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText().orEmpty()
                    vm.importCsv(text) { count ->
                        Toast.makeText(context, "Imported $count transactions", Toast.LENGTH_SHORT).show()
                    }
                }
            }

            val backupDriveJsonLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("application/json")
            ) { uri ->
                if (uri != null) {
                    vm.exportDriveJson { jsonStr ->
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(jsonStr.toByteArray(Charsets.UTF_8))
                        }
                        Toast.makeText(context, "Saved full backup to Drive / Storage", Toast.LENGTH_SHORT).show()
                    }
                }
            }

            val restoreDriveJsonLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    val jsonStr = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText().orEmpty()
                    vm.restoreDriveJson(jsonStr) { count ->
                        Toast.makeText(context, "Restored backup ($count transactions)", Toast.LENGTH_SHORT).show()
                    }
                }
            }

            LedgeKitTheme(darkTheme = state.darkTheme, accentHex = state.accentHex) {
                Scaffold(
                    floatingActionButton = {
                        FloatingActionButton(onClick = { showAddSheet = true }) {
                            Icon(Icons.Default.Add, contentDescription = "Add Transaction")
                        }
                    },
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(selected = tab == 0, onClick = { tab = 0 }, icon = { Icon(Icons.Default.Home, null) }, label = { Text("Home") })
                            NavigationBarItem(selected = tab == 1, onClick = { tab = 1 }, icon = { Icon(Icons.Default.CalendarMonth, null) }, label = { Text("Calendar") })
                            NavigationBarItem(selected = tab == 2, onClick = { tab = 2 }, icon = { Icon(Icons.Default.AccountBalanceWallet, null) }, label = { Text("Budgets") })
                            NavigationBarItem(selected = tab == 3, onClick = { tab = 3 }, icon = { Icon(Icons.Default.PieChart, null) }, label = { Text("Stats") })
                            NavigationBarItem(selected = tab == 4, onClick = { tab = 4 }, icon = { Icon(Icons.Default.Settings, null) }, label = { Text("More") })
                        }
                    }
                ) { padding ->
                    Box(modifier = Modifier.padding(padding)) {
                        when (tab) {
                            0 -> HomeScreen(
                                state = state,
                                onSelectWallet = vm::selectWallet,
                                onMarkPaid = vm::markTransactionPaid,
                                onDeleteTx = vm::deleteTransaction,
                                onImportCashewSql = { cashewSqlLauncher.launch(arrayOf("*/*")) }
                            )
                            1 -> CalendarScreen(
                                state = state,
                                onDeleteTx = vm::deleteTransaction
                            )
                            2 -> BudgetsGoalsScreen(
                                state = state,
                                onAddBudget = vm::addBudget,
                                onDeleteBudget = vm::deleteBudget,
                                onAddGoal = vm::addGoal,
                                onContributeGoal = vm::contributeToGoal,
                                onDeleteGoal = vm::deleteGoal
                            )
                            3 -> AnalyticsScreen(state = state)
                            4 -> SettingsScreen(
                                state = state,
                                onToggleDark = vm::toggleDarkTheme,
                                onSelectAccent = vm::setAccentColor,
                                onAddWallet = vm::addWallet,
                                onAddCategory = vm::addCategory,
                                onMergeCategories = { fromId, toId ->
                                    vm.mergeCategories(fromId, toId) {
                                        Toast.makeText(context, "Categories merged", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onImportCashewSql = { cashewSqlLauncher.launch(arrayOf("*/*")) },
                                onBackupDriveJson = { backupDriveJsonLauncher.launch("ledgekit-backup.json") },
                                onRestoreDriveJson = { restoreDriveJsonLauncher.launch(arrayOf("application/json", "text/*")) },
                                onExportCsv = { exportCsvLauncher.launch("ledgekit-ledger.csv") },
                                onImportCsv = { importCsvLauncher.launch(arrayOf("text/*", "application/csv")) }
                            )
                        }
                    }

                    if (showAddSheet) {
                        AddTransactionSheet(
                            state = state,
                            onDismiss = { showAddSheet = false },
                            onSaveBatch = vm::addTransactions
                        )
                    }
                }
            }
        }
    }
}
