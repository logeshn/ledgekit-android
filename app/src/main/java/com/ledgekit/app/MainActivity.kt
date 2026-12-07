package com.ledgekit.app

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ledgekit.app.data.GoogleDriveAuthManager
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.ui.screens.*
import com.ledgekit.app.ui.theme.LedgeKitTheme
import com.ledgekit.app.viewmodel.FinanceViewModel

private enum class DriveAction { SIGN_IN, BACKUP, RESTORE }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: FinanceViewModel = viewModel()
            val state by vm.uiState.collectAsState()
            val context = LocalContext.current

            var tab by remember { mutableIntStateOf(0) }
            var showAddSheet by remember { mutableStateOf(false) }
            var editingTx by remember { mutableStateOf<TransactionEntity?>(null) }
            var authLoading by remember { mutableStateOf(false) }
            var authError by remember { mutableStateOf<String?>(null) }
            var pendingAction by remember { mutableStateOf(DriveAction.SIGN_IN) }

            fun executeAuthorizedAction(action: DriveAction, accessToken: String) {
                when (action) {
                    DriveAction.SIGN_IN -> {
                        vm.completeGoogleSignIn(accessToken) { res ->
                            authLoading = false
                            res.onSuccess { email ->
                                authError = null
                                Toast.makeText(context, "Signed in as $email", Toast.LENGTH_SHORT).show()
                            }.onFailure { err ->
                                authError = err.message ?: "Sign-in failed."
                            }
                        }
                    }
                    DriveAction.BACKUP -> {
                        Toast.makeText(context, "Syncing to Google Drive...", Toast.LENGTH_SHORT).show()
                        vm.backupToSignedInDrive(accessToken) { res ->
                            res.onSuccess {
                                Toast.makeText(context, "Backed up to ${state.userEmail}'s Google Drive!", Toast.LENGTH_LONG).show()
                            }.onFailure { err ->
                                Toast.makeText(context, "Drive backup failed: ${err.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                    DriveAction.RESTORE -> {
                        Toast.makeText(context, "Restoring from Google Drive...", Toast.LENGTH_SHORT).show()
                        vm.restoreFromSignedInDrive(accessToken) { res ->
                            res.onSuccess { count ->
                                Toast.makeText(context, "Restored $count transactions from Google Drive!", Toast.LENGTH_LONG).show()
                            }.onFailure { err ->
                                Toast.makeText(context, "Drive restore failed: ${err.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }
            }

            val authResolutionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartIntentSenderForResult()
            ) { result ->
                if (result.resultCode == Activity.RESULT_OK && result.data != null) {
                    try {
                        val authResult = GoogleDriveAuthManager
                            .getAuthorizationClient(context)
                            .getAuthorizationResultFromIntent(result.data)
                        val token = authResult.accessToken
                        if (!token.isNullOrBlank()) {
                            executeAuthorizedAction(pendingAction, token)
                        } else {
                            authLoading = false
                            authError = "Could not obtain Google access token."
                        }
                    } catch (e: Exception) {
                        authLoading = false
                        authError = e.message ?: "Google authorization failed."
                    }
                } else {
                    authLoading = false
                    authError = "Google sign-in was cancelled."
                }
            }

            fun requestGoogleAuth(action: DriveAction) {
                pendingAction = action
                if (action == DriveAction.SIGN_IN) {
                    authLoading = true
                    authError = null
                }
                val req = GoogleDriveAuthManager.buildAuthorizationRequest()
                GoogleDriveAuthManager.getAuthorizationClient(context)
                    .authorize(req)
                    .addOnSuccessListener { authResult ->
                        if (authResult.hasResolution()) {
                            val pi = authResult.pendingIntent
                            if (pi != null) {
                                authResolutionLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                            } else {
                                authLoading = false
                                authError = "Missing authorization prompt."
                            }
                        } else {
                            val token = authResult.accessToken
                            if (!token.isNullOrBlank()) {
                                executeAuthorizedAction(action, token)
                            } else {
                                authLoading = false
                                authError = "No access token returned. Check Google Cloud OAuth Android Client ID."
                            }
                        }
                    }
                    .addOnFailureListener { e ->
                        authLoading = false
                        authError = "Auth error: ${e.message}. Ensure Android OAuth Client ID (SHA-1 + package com.ledgekit.app) is configured in Google Cloud Console."
                    }
            }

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

            val exportSqlLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("application/x-sqlite3")
            ) { uri ->
                if (uri != null) {
                    vm.exportCashewSqlBytes { bytes ->
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(bytes)
                        }
                        Toast.makeText(context, "Exported Cashew-compatible .sql file!", Toast.LENGTH_SHORT).show()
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

            LedgeKitTheme(darkTheme = state.darkTheme, accentHex = state.accentHex) {
                if (state.userEmail.isNullOrBlank()) {
                    SignInScreen(
                        isLoading = authLoading,
                        errorMessage = authError,
                        onSignInClick = { requestGoogleAuth(DriveAction.SIGN_IN) }
                    )
                } else {
                    Scaffold(
                        floatingActionButton = {
                            FloatingActionButton(onClick = {
                                editingTx = null
                                showAddSheet = true
                            }) {
                                Icon(Icons.Default.Add, contentDescription = "Add Transaction")
                            }
                        },
                        bottomBar = {
                            NavigationBar(containerColor = Color(0xFF141821)) {
                                NavigationBarItem(selected = tab == 0, onClick = { tab = 0 }, icon = { Icon(Icons.Default.Home, null) }, label = { Text("Home") })
                                NavigationBarItem(selected = tab == 1, onClick = { tab = 1 }, icon = { Icon(Icons.Default.ReceiptLong, null) }, label = { Text("Transactions") })
                                NavigationBarItem(selected = tab == 2, onClick = { tab = 2 }, icon = { Icon(Icons.Default.PieChart, null) }, label = { Text("Budgets") })
                                NavigationBarItem(selected = tab == 3, onClick = { tab = 3 }, icon = { Icon(Icons.Default.Analytics, null) }, label = { Text("Insights") })
                                NavigationBarItem(selected = tab == 4, onClick = { tab = 4 }, icon = { Icon(Icons.Default.MoreHoriz, null) }, label = { Text("More") })
                            }
                        }
                    ) { padding ->
                        Box(modifier = Modifier.padding(padding)) {
                            when (tab) {
                                0 -> HomeScreen(
                                    state = state,
                                    onSelectWallet = vm::selectWallet,
                                    onMarkPaid = vm::markTransactionPaid,
                                    onEditTx = { tx ->
                                        editingTx = tx
                                        showAddSheet = true
                                    },
                                    onDeleteTx = vm::deleteTransaction,
                                    onImportCashewSql = { cashewSqlLauncher.launch(arrayOf("*/*")) },
                                    onViewAllTransactions = { tab = 1 }
                                )
                                1 -> CalendarScreen(
                                    state = state,
                                    onEditTx = { tx ->
                                        editingTx = tx
                                        showAddSheet = true
                                    },
                                    onDeleteTx = vm::deleteTransaction
                                )
                                2 -> BudgetsGoalsScreen(
                                    state = state,
                                    onAddBudget = { name, limit, catId, color -> vm.addBudget(name, limit, catId, color) },
                                    onDeleteBudget = vm::deleteBudget,
                                    onAddGoal = { name, target, saved, color -> vm.addGoal(name, target, saved, color) },
                                    onContributeGoal = vm::contributeToGoal,
                                    onDeleteGoal = vm::deleteGoal
                                )
                                3 -> AnalyticsScreen(state = state)
                                4 -> SettingsScreen(
                                    state = state,
                                    onToggleDark = vm::toggleDarkTheme,
                                    onSelectAccent = vm::setAccentColor,
                                    onAddWallet = { name, bal, color -> vm.addWallet(name, bal, color) },
                                    onAddCategory = vm::addCategory,
                                    onMergeCategories = { fromId, toId ->
                                        vm.mergeCategories(fromId, toId) {
                                            Toast.makeText(context, "Categories merged", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    onImportCashewSql = { cashewSqlLauncher.launch(arrayOf("*/*")) },
                                    onBackupDriveJson = { requestGoogleAuth(DriveAction.BACKUP) },
                                    onRestoreDriveJson = { requestGoogleAuth(DriveAction.RESTORE) },
                                    onSignOut = {
                                        vm.signOutGoogle()
                                        Toast.makeText(context, "Signed out", Toast.LENGTH_SHORT).show()
                                    },
                                    onExportCashewSql = { exportSqlLauncher.launch("ledgekit-cashew-export.sql") },
                                    onExportCsv = { exportCsvLauncher.launch("ledgekit-ledger.csv") },
                                    onImportCsv = { importCsvLauncher.launch(arrayOf("text/*", "application/csv")) }
                                )
                            }
                        }

                        if (showAddSheet) {
                            AddTransactionSheet(
                                state = state,
                                initialTx = editingTx,
                                onDismiss = {
                                    showAddSheet = false
                                    editingTx = null
                                },
                                onSaveBatch = vm::addTransactions,
                                onUpdateTx = vm::updateTransaction,
                                onSaveSmart = vm::saveTransactionsSmart,
                                onUpdateSmart = vm::updateTransactionSmart
                            )
                        }
                    }
                }
            }
        }
    }
}
