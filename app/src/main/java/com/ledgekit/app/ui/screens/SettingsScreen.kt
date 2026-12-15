package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.theme.D3Colors

import com.ledgekit.app.ui.theme.D3Radii

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.ClipData
import android.content.ClipboardManager
import android.app.Activity
import android.content.Context
import android.view.WindowManager
import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.MonthlyReportPdfGenerator
import java.time.YearMonth
import java.util.Date
import java.util.Locale
import com.ledgekit.app.data.*
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.components.formatShortDate
import com.ledgekit.app.viewmodel.FinanceUiState

private enum class EditDataSection(val label: String) {
    NONE(""),
    ACCOUNTS("Accounts"),
    CATEGORIES("Categories"),
    TITLES("Auto Titles"),
    BUDGETS("Budgets"),
    GOALS("Goals"),
    LOANS("Long Term Loans")
}

private enum class QuickDrawerMode(val title: String) {
    NONE(""),
    ACTIVITY_LOG("Activity Log"),
    SUBSCRIPTIONS("Subscriptions & Recurring"),
    SCHEDULED("Scheduled & Upcoming"),
    LOANS("Loans (Borrowed & Lent)")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: FinanceUiState,
    onToggleDark: () -> Unit,
    onToggleBiometricLock: (Boolean) -> Unit = {},
    onSelectAccent: (Long) -> Unit,
    onAddWallet: (String, Double, Long) -> Unit,
    onUpdateWallet: (WalletEntity) -> Unit = {},
    onDeleteWallet: (Long) -> Unit = {},
    onAddCategory: (String, Long?, Boolean, Long) -> Unit,
    onUpdateCategory: (CategoryEntity) -> Unit = {},
    onDeleteCategory: (Long) -> Unit = {},
    onMergeCategories: (Long, Long) -> Unit,
    onAddAssociatedTitle: (String, Long, Boolean) -> Unit = { _, _, _ -> },
    onDeleteAssociatedTitle: (Long) -> Unit = {},
    onAddBudget: (String, Double, Long?, Long) -> Unit = { _, _, _, _ -> },
    onUpdateBudget: (BudgetEntity) -> Unit = {},
    onDeleteBudget: (BudgetEntity) -> Unit = {},
    onAddGoal: (String, Double, Double, Long) -> Unit = { _, _, _, _ -> },
    onUpdateGoal: (GoalEntity) -> Unit = {},
    onDeleteGoal: (GoalEntity) -> Unit = {},
    onMarkTxPaid: (TransactionEntity) -> Unit = {},
    onEditTx: (TransactionEntity) -> Unit = {},
    onNavigateToCalendar: () -> Unit = {},
    onNavigateToBudgets: () -> Unit = {},
    onNavigateToInsights: () -> Unit = {},
    onImportCashewSql: () -> Unit,
    onExportCashewSql: () -> Unit,
    onExportLocalJson: () -> Unit = {},
    onImportLocalJson: () -> Unit = {},
    onBackupDriveJson: () -> Unit,
    onRestoreDriveJson: () -> Unit,
    onSignOut: () -> Unit,
    onExportCsv: () -> Unit,
    onImportCsv: () -> Unit,
    onUpdateDisplayName: (String) -> Unit = {},
    onReplayWalkthrough: () -> Unit = {},
    onOpenMileage: () -> Unit = {},
    onOpenBills: () -> Unit = {},
    onOpenSplits: () -> Unit = {},
    onOpenWeight: () -> Unit = {},
    onOpenAskLedgeKit: () -> Unit = {},
    onOpenBusinessHub: () -> Unit = {}
) {
    var showEditDataSheet by remember { mutableStateOf(false) }
    var activeEditSection by remember { mutableStateOf(EditDataSection.NONE) }
    var quickDrawer by remember { mutableStateOf(QuickDrawerMode.NONE) }
    var showMergeDialog by remember { mutableStateOf(false) }
    var showConfirmRestoreDrive by remember { mutableStateOf(false) }
    var showConfirmRestoreLocalJson by remember { mutableStateOf(false) }
    var versionTapCount by remember { mutableIntStateOf(0) }
    var showDevTerminal by remember { mutableStateOf(false) }
    var showEditNameDialog by remember { mutableStateOf(false) }
    var showPassphraseDialog by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    var hasCloudPassphrase by remember(ctx) { mutableStateOf(GoogleDriveAuthManager.hasBackupPassphrase(ctx)) }
    var orderVaultWebCaptureEnabled by remember(ctx) { mutableStateOf(FeatureFlagsStore.isOrderVaultWebCaptureEnabled(ctx)) }
    var mileageEnabled by remember(ctx) { mutableStateOf(FeatureFlagsStore.isMileageModuleEnabled(ctx)) }
    var weightEnabled by remember(ctx) { mutableStateOf(FeatureFlagsStore.isWeightTrackerEnabled(ctx)) }
    var budgetRolloverEnabled by remember(ctx) { mutableStateOf(FeatureFlagsStore.isBudgetRolloverEnabled(ctx)) }
    var displayCurrencyCode by remember(ctx) { mutableStateOf(FxRateStore.getDisplayCurrencyCode(ctx)) }
    var fxRatesVersion by remember { mutableIntStateOf(0) }
    var showCurrencyPickerDialog by remember { mutableStateOf(false) }
    var showFxTableDialog by remember { mutableStateOf(false) }
    var autoBackupFreq by remember { mutableStateOf(SpendAlertManager.getAutoBackupFrequency(ctx)) }
    var spendAlertsEnabled by remember { mutableStateOf(SpendAlertManager.isAlertsEnabled(ctx)) }
    val activeAlerts = remember(state.transactions, state.budgets, state.categories) {
        SpendAlertManager.evaluateAlerts(state.transactions, state.budgets, state.categories, state.wallets)
    }
    val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            SpendAlertManager.maybePostDailyNotification(ctx, activeAlerts, force = true)
            Toast.makeText(ctx, "Spend alert notifications enabled", Toast.LENGTH_SHORT).show()
        }
    }
    val appVersionLabel = remember(ctx) {
        runCatching {
            val pInfo = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            "LedgeKit v${pInfo.versionName ?: "3.5.9"}"
        }.getOrDefault("LedgeKit v3.5.9")
    }
    val accents = listOf(0xFF2563EBL, 0xFF6366F1L, 0xFF10B981L, 0xFFEF4444L, 0xFFF59E0BL, 0xFFEC4899L, 0xFF0EA5E9L)

    val recurringTxs = remember(state.transactions) { state.transactions.filter { it.isRecurring } }
    val upcomingTxs = remember(state.transactions) { state.transactions.filter { !it.isPaid } }
    val loanTxs = remember(state.transactions) {
        state.transactions.filter { it.type == TxType.BORROWED || it.type == TxType.LENT }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("More", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
        }

        // Top Banner: All Spending Summary (Cashew-style)
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().clickable { onNavigateToInsights() }
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(Icons.Default.BarChart, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("All Spending Summary", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("Your spending statistics all in one place", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
            }
        }

        // 2-Column Cashew-Style Quick Hub Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MoreHubTile(Icons.Default.CalendarMonth, "Calendar", null, Modifier.weight(1f)) { onNavigateToCalendar() }
                    MoreHubTile(Icons.Default.History, "Activity Log", "${state.transactions.size}", Modifier.weight(1f)) { quickDrawer = QuickDrawerMode.ACTIVITY_LOG }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MoreHubTile(Icons.Default.Autorenew, "Subscriptions", "${recurringTxs.size}", Modifier.weight(1f)) { quickDrawer = QuickDrawerMode.SUBSCRIPTIONS }
                    MoreHubTile(Icons.Default.EventRepeat, "Scheduled", "${upcomingTxs.size}", Modifier.weight(1f)) { quickDrawer = QuickDrawerMode.SCHEDULED }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MoreHubTile(Icons.Default.Savings, "Goals", "${state.goals.size}", Modifier.weight(1f)) { onNavigateToBudgets() }
                    MoreHubTile(Icons.Default.AccountBalance, "Loans", "${loanTxs.size}", Modifier.weight(1f)) { quickDrawer = QuickDrawerMode.LOANS }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MoreHubTile(Icons.Default.AccountBalanceWallet, "Accounts", "${state.wallets.size}", Modifier.weight(1f)) { activeEditSection = EditDataSection.ACCOUNTS }
                    MoreHubTile(Icons.Default.PieChart, "Budgets", "${state.budgets.size}", Modifier.weight(1f)) { onNavigateToBudgets() }
                }
            }
        }

        // Mileage Calculator & Fuel Log Card (optional module toggle)
        if (mileageEnabled) {
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth().clickable { onOpenMileage() }
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(Icons.Default.LocalGasStation, contentDescription = null, tint = Color(0xFF34D399), modifier = Modifier.size(28.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Mileage Calculator & Fuel Log", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text("Calculate km/L, trip fuel cost & track vehicle fill-ups", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
            }
        }

        }
        // Recurring Bills & Subscriptions Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth().clickable { onOpenBills() }
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(Icons.Default.EventRepeat, contentDescription = null, tint = Color(0xFFFBBF24), modifier = Modifier.size(28.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Recurring Bills & Subscriptions", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text("EMIs, rent, broadband & OTT renewals with alerts & auto-logging", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
            }
        }

        // Split Bills & IOU Tracker Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth().clickable { onOpenSplits() }
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(Icons.Default.Groups, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(28.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Split Bills & IOU Tracker", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text("Group trips, shareable links, UPI pay & settle into your wallet", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
            }
        }

        // Ask LedgeKit AI Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, D3Colors.SignalBright.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth().clickable { onOpenAskLedgeKit() }
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = "Ask LedgeKit", tint = D3Colors.SignalBright, modifier = Modifier.size(28.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Ask LedgeKit", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text("100% offline natural-language answers on spend, net worth & P&L", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
            }
        }

        // Net Worth & Business P&L Card
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth().clickable { onOpenBusinessHub() }
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(Icons.Default.AccountBalance, contentDescription = "Net Worth and Business P&L", tint = Color(0xFF34D399), modifier = Modifier.size(28.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Net Worth & Business P&L", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text("Assets vs liabilities, daily closing & monthly business profit", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
            }
        }

        // Weight Tracker Card (optional module toggle)
        if (weightEnabled) {
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, Color(0xFFA78BFA).copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth().clickable { onOpenWeight() }
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(Icons.Default.MonitorWeight, contentDescription = null, tint = Color(0xFFA78BFA), modifier = Modifier.size(28.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Weight Tracker", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text("Multi-person weight log, calendar entries, progress chart & auto backup", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
            }
        }

        }
        // Edit, Delete, and Reorder Data Card (opens 6-tile Cashew Edit Data Sheet)
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth().clickable { showEditDataSheet = true }
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(Icons.Default.EditNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Edit, Delete & Manage Data", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text("Accounts, Categories, Auto-Titles, Budgets, Goals & Loans", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
            }
        }

        // Import & Export Data Hub (Cashew .sql Import + Export, JSON Backup + Restore, CSV Import + Export)
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.ImportExport, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Import & Export Data", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                    Text(
                        "Full two-way compatibility with Cashew (.sql), LedgeKit JSON snapshots, and CSV spreadsheets.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Row 1: Cashew SQLite (.sql) Import & Export
                    Text("Cashew Database (.sql)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onImportCashewSql, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import .sql", fontSize = 12.sp)
                        }
                        FilledTonalButton(onClick = onExportCashewSql, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export .sql", fontSize = 12.sp)
                        }
                    }

                    // Row 2: Full JSON Backup & Restore (Local File)
                    Text("LedgeKit Full Snapshot (.json)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = onExportLocalJson, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export JSON", fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = { showConfirmRestoreLocalJson = true }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Restore JSON", fontSize = 12.sp)
                        }
                    }

                    // Row 3: CSV Export & Import (Ledger + OrderVault CSV)
                    Text("Spreadsheets & OrderVault (.csv)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = onExportCsv, modifier = Modifier.weight(1f)) {
                            Text("Export CSV", fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = onImportCsv, modifier = Modifier.weight(1f)) {
                            Text("Import CSV", fontSize = 12.sp)
                        }
                    }

                    // Row 4: Monthly Financial Statement PDF Export (100% On-Device)
                    Text("Monthly Financial Report (.pdf)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = {
                                runCatching {
                                    val ym = YearMonth.now()
                                    val file = MonthlyReportPdfGenerator.generatePdfFile(
                                        context = ctx,
                                        wallets = state.wallets,
                                        categories = state.categories,
                                        transactions = state.transactions,
                                        yearMonth = ym
                                    )
                                    MonthlyReportPdfGenerator.sharePdfFile(ctx, file, "${ym.month.name.lowercase().replaceFirstChar { it.uppercase() }} ${ym.year}")
                                }.onFailure {
                                    Toast.makeText(ctx, "PDF export failed: ${it.message}", Toast.LENGTH_LONG).show()
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("This Month PDF", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    val ym = YearMonth.now().minusMonths(1)
                                    val file = MonthlyReportPdfGenerator.generatePdfFile(
                                        context = ctx,
                                        wallets = state.wallets,
                                        categories = state.categories,
                                        transactions = state.transactions,
                                        yearMonth = ym
                                    )
                                    MonthlyReportPdfGenerator.sharePdfFile(ctx, file, "${ym.month.name.lowercase().replaceFirstChar { it.uppercase() }} ${ym.year}")
                                }.onFailure {
                                    Toast.makeText(ctx, "PDF export failed: ${it.message}", Toast.LENGTH_LONG).show()
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Last Month PDF", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Google Drive Cloud Backup
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            val isLocal = state.userEmail == "offline@local" || state.userEmail.isNullOrBlank()
                            val shownName = state.userName?.takeIf { it.isNotBlank() && !it.equals("Local User", ignoreCase = true) }
                            Text(
                                text = when {
                                    isLocal && shownName != null -> "$shownName • Local-First Mode"
                                    isLocal -> "Local-First Mode (On-Device)"
                                    else -> state.userName ?: "Google Account"
                                },
                                fontWeight = FontWeight.Bold
                            )
                            Text(if (isLocal) "All data stays on your phone • Google Drive optional" else state.userEmail.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                        TextButton(onClick = onSignOut) {
                            Text(if (state.userEmail == "offline@local" || state.userEmail.isNullOrBlank()) "Connect Google" else "Disconnect")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = onBackupDriveJson, modifier = Modifier.weight(1f)) { Text("Sync to Drive") }
                        FilledTonalButton(onClick = { showConfirmRestoreDrive = true }, modifier = Modifier.weight(1f)) { Text("Restore Drive") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { showEditNameDialog = true }, modifier = Modifier.weight(1f)) {
                            Text("Edit Name", fontSize = 12.sp)
                        }
                        OutlinedButton(onClick = onReplayWalkthrough, modifier = Modifier.weight(1f)) {
                            Text("App Walkthrough", fontSize = 12.sp)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (hasCloudPassphrase) "Cloud Backup Encryption: Active" else "Cloud Backup Encryption: Off",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (hasCloudPassphrase) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (hasCloudPassphrase) {
                                    "AES-256-GCM passphrase active for manual & auto Drive syncs."
                                } else {
                                    "Optional passphrase to end-to-end encrypt Drive backups across devices."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = { showPassphraseDialog = true }) {
                            Text(if (hasCloudPassphrase) "Manage" else "Set Passphrase")
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    val lastSyncMs = remember(ctx, state.lastDriveSyncMillis) {
                        maxOf(state.lastDriveSyncMillis, GoogleDriveAuthManager.getLastSyncTime(ctx))
                    }
                    val lastSyncStr = remember(lastSyncMs) {
                        if (lastSyncMs > 0L) DateTimeFormatters.formatShortDate(lastSyncMs)
                        else "Never"
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Auto Drive Backup", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text("Last: $lastSyncStr", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AutoBackupFrequency.entries.forEach { freq ->
                                FilterChip(
                                    selected = autoBackupFreq == freq,
                                    onClick = {
                                        autoBackupFreq = freq
                                        SpendAlertManager.setAutoBackupFrequency(ctx, freq)
                                        Toast.makeText(ctx, "Auto Drive backup: ${freq.label}", Toast.LENGTH_SHORT).show()
                                    },
                                    label = { Text(freq.label, fontSize = 12.sp) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Smart Budget & Delivery Spend Alerts
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Budget & Delivery Spend Alerts", fontWeight = FontWeight.Bold)
                            Text(
                                "Notify at 80%/100% of monthly budgets or weekly delivery spend spikes.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = spendAlertsEnabled,
                            onCheckedChange = { enabled ->
                                spendAlertsEnabled = enabled
                                SpendAlertManager.setAlertsEnabled(ctx, enabled)
                                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !SpendAlertManager.hasNotificationPermission(ctx)) {
                                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }
                        )
                    }
                    if (activeAlerts.isEmpty()) {
                        Text(
                            "All monthly budgets & weekly delivery spend look healthy ✓",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF10B981),
                            fontWeight = FontWeight.SemiBold
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            activeAlerts.forEach { alert ->
                                val tint = when (alert.severity) {
                                    SpendAlertSeverity.CRITICAL -> Color(0xFFEF4444)
                                    SpendAlertSeverity.WARNING -> Color(0xFFF59E0B)
                                    SpendAlertSeverity.INFO -> Color(0xFF38BDF8)
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = tint.copy(alpha = 0.14f),
                                    border = BorderStroke(0.8.dp, tint.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(alert.title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = tint)
                                        Text(alert.message, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
                                    }
                                }
                            }
                            FilledTonalButton(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !SpendAlertManager.hasNotificationPermission(ctx)) {
                                        notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        val posted = SpendAlertManager.maybePostDailyNotification(ctx, activeAlerts, force = true)
                                        Toast.makeText(
                                            ctx,
                                            if (posted) "Alert notification sent!" else "Enable notifications in Android Settings",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Send Alert Notification Now", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        // Security, Fingerprint Lock & Optional FLAG_SECURE Screen Privacy
        item {
            var screenPrivacyEnabled by remember { mutableStateOf(SpendAlertManager.isScreenPrivacyEnabled(ctx)) }
            val lastBgRun = remember { SpendAlertManager.getLastBackgroundRunMillis(ctx) }
            val dbEncrypted = remember { com.ledgekit.app.data.AppDatabase.isEncryptionActive }
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (dbEncrypted) "Database Encryption: SQLCipher AES-256 Active" else "Database Encryption: Unencrypted Fallback",
                            fontWeight = FontWeight.Bold,
                            color = if (dbEncrypted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = if (dbEncrypted) {
                                "Your local ledger and shadow backups are encrypted at rest with Android Keystore."
                            } else {
                                "Warning: SQLCipher or Android Keystore could not initialize. Your local ledger is currently stored unencrypted on this device."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (dbEncrypted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Biometric / Fingerprint Lock", fontWeight = FontWeight.Bold)
                            Text("Require fingerprint or screen lock when opening LedgeKit.", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(checked = state.biometricLockEnabled, onCheckedChange = onToggleBiometricLock)
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Block Screenshots (FLAG_SECURE)", fontWeight = FontWeight.Bold)
                            Text("Hide LedgeKit from screenshots and the recent-apps switcher.", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(
                            checked = screenPrivacyEnabled,
                            onCheckedChange = { enabled ->
                                screenPrivacyEnabled = enabled
                                SpendAlertManager.setScreenPrivacyEnabled(ctx, enabled)
                                val act = ctx as? Activity
                                if (enabled) {
                                    act?.window?.setFlags(
                                        WindowManager.LayoutParams.FLAG_SECURE,
                                        WindowManager.LayoutParams.FLAG_SECURE
                                    )
                                } else {
                                    act?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                                }
                            }
                        )
                    }
                    if (lastBgRun > 0L) {
                        Text(
                            text = "Last background check (WorkManager): ${DateTimeFormatters.formatShortDate(lastBgRun)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Display Currency & Multi-Currency FX Rates
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Display Currency & FX Rates", fontWeight = FontWeight.Bold)
                            Text(
                                text = "Roll up multi-currency wallets into $displayCurrencyCode (${FxRateStore.symbolForCode(displayCurrencyCode)}) using local offline rates.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { showCurrencyPickerDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Currency: $displayCurrencyCode", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { showFxTableDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Edit FX Rates", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // Feature Modules & Privacy Controls
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Feature Modules & Kill Switches", fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("OrderVault Live WebView Capture", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Turn off to run OrderVault in offline archive & import-only mode.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = orderVaultWebCaptureEnabled,
                            onCheckedChange = {
                                orderVaultWebCaptureEnabled = it
                                FeatureFlagsStore.setOrderVaultWebCaptureEnabled(ctx, it)
                            }
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Monthly Budget Rollover", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Carry unused budget surplus from last month into this month.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = budgetRolloverEnabled,
                            onCheckedChange = {
                                budgetRolloverEnabled = it
                                FeatureFlagsStore.setBudgetRolloverEnabled(ctx, it)
                            }
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Mileage Calculator Module", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Show Mileage shortcut on Home and More.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = mileageEnabled,
                            onCheckedChange = {
                                mileageEnabled = it
                                FeatureFlagsStore.setMileageModuleEnabled(ctx, it)
                            }
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Weight Tracker Module", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Show Weight Tracker card in More.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = weightEnabled,
                            onCheckedChange = {
                                weightEnabled = it
                                FeatureFlagsStore.setWeightTrackerEnabled(ctx, it)
                            }
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            FeatureFlagsStore.clearOrderVaultWebSession {
                                Toast.makeText(ctx, "OrderVault WebView cookies & storage cleared", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Clear OrderVault WebView Cookies & Cache", fontSize = 12.sp)
                    }
                }
            }
        }

        // Theme & Style
        item {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Dark Mode", fontWeight = FontWeight.SemiBold)
                        Switch(checked = state.darkTheme, onCheckedChange = { onToggleDark() })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        accents.forEach { hex ->
                            Box(modifier = Modifier.size(32.dp).clip(CircleShape).background(Color(hex)).clickable { onSelectAccent(hex) })
                        }
                    }
                }
            }
        }

        // Subtle version footer (tap 5 times to open hidden Developer Terminal)
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                    .clickable {
                        versionTapCount++
                        if (versionTapCount >= 5) {
                            versionTapCount = 0
                            showDevTerminal = true
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = appVersionLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
            }
        }
    }

    // Cashew-style 6-Tile "Edit Data" Bottom Sheet
    if (showEditDataSheet) {
        ModalBottomSheet(
            onDismissRequest = { showEditDataSheet = false },
            shape = RoundedCornerShape(topStart = D3Radii.Sheet, topEnd = D3Radii.Sheet),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Edit Data", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    EditDataGridTile(Icons.Default.AccountBalanceWallet, "Accounts", Modifier.weight(1f)) {
                        showEditDataSheet = false; activeEditSection = EditDataSection.ACCOUNTS
                    }
                    EditDataGridTile(Icons.Default.Category, "Categories", Modifier.weight(1f)) {
                        showEditDataSheet = false; activeEditSection = EditDataSection.CATEGORIES
                    }
                    EditDataGridTile(Icons.Default.Title, "Titles", Modifier.weight(1f)) {
                        showEditDataSheet = false; activeEditSection = EditDataSection.TITLES
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    EditDataGridTile(Icons.Default.PieChart, "Budgets", Modifier.weight(1f)) {
                        showEditDataSheet = false; activeEditSection = EditDataSection.BUDGETS
                    }
                    EditDataGridTile(Icons.Default.Savings, "Goals", Modifier.weight(1f)) {
                        showEditDataSheet = false; activeEditSection = EditDataSection.GOALS
                    }
                    EditDataGridTile(Icons.Default.AccountBalance, "Long Term\nLoans", Modifier.weight(1f)) {
                        showEditDataSheet = false; activeEditSection = EditDataSection.LOANS
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // Full Editor Sheet for Selected EditDataSection
    if (activeEditSection != EditDataSection.NONE) {
        ModalBottomSheet(
            onDismissRequest = { activeEditSection = EditDataSection.NONE },
            shape = RoundedCornerShape(topStart = D3Radii.Sheet, topEnd = D3Radii.Sheet),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            EditDataDetailContent(
                section = activeEditSection,
                state = state,
                onAddWallet = onAddWallet,
                onUpdateWallet = onUpdateWallet,
                onDeleteWallet = onDeleteWallet,
                onAddCategory = onAddCategory,
                onUpdateCategory = onUpdateCategory,
                onDeleteCategory = onDeleteCategory,
                onOpenMergeDialog = { showMergeDialog = true },
                onAddAssociatedTitle = onAddAssociatedTitle,
                onDeleteAssociatedTitle = onDeleteAssociatedTitle,
                onAddBudget = onAddBudget,
                onUpdateBudget = onUpdateBudget,
                onDeleteBudget = onDeleteBudget,
                onAddGoal = onAddGoal,
                onUpdateGoal = onUpdateGoal,
                onDeleteGoal = onDeleteGoal,
                onEditTx = { tx -> activeEditSection = EditDataSection.NONE; onEditTx(tx) }
            )
        }
    }

    // Quick Drawer Sheet for Activity Log, Subscriptions, Scheduled & Loans
    if (quickDrawer != QuickDrawerMode.NONE) {
        ModalBottomSheet(
            onDismissRequest = { quickDrawer = QuickDrawerMode.NONE },
            shape = RoundedCornerShape(topStart = D3Radii.Sheet, topEnd = D3Radii.Sheet),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            val list = when (quickDrawer) {
                QuickDrawerMode.ACTIVITY_LOG -> state.transactions.take(100)
                QuickDrawerMode.SUBSCRIPTIONS -> recurringTxs
                QuickDrawerMode.SCHEDULED -> upcomingTxs
                QuickDrawerMode.LOANS -> loanTxs
                QuickDrawerMode.NONE -> emptyList()
            }
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(quickDrawer.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (list.isEmpty()) {
                    Text("No entries found here yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(list, key = { "qd_${it.id}" }) { tx ->
                            Card(shape = RoundedCornerShape(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable {
                                        quickDrawer = QuickDrawerMode.NONE
                                        onEditTx(tx)
                                    }.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(tx.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${state.categoryDisplayName(tx.categoryId)} • ${formatShortDate(tx.dateMillis)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (!tx.isPaid) {
                                            TextButton(onClick = { onMarkTxPaid(tx) }) { Text("Pay", fontSize = 11.sp) }
                                        }
                                        Text(formatINR(tx.amount), fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }



    if (showEditNameDialog) {
        var draftName by remember {
            mutableStateOf(
                state.userName?.takeIf { !it.equals("Local User", ignoreCase = true) }.orEmpty()
            )
        }
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            title = { Text("Your Display Name", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { if (it.length <= 40) draftName = it },
                    singleLine = true,
                    placeholder = { Text("Enter your name") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = draftName.trim().isNotEmpty(),
                    onClick = {
                        onUpdateDisplayName(draftName.trim())
                        showEditNameDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditNameDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDevTerminal) {
        DeveloperTerminalDialog(onDismiss = { showDevTerminal = false })
    }

    if (showMergeDialog) {
        var fromId by remember { mutableStateOf(state.categories.firstOrNull()?.id ?: 0L) }
        var toId by remember { mutableStateOf(state.categories.lastOrNull()?.id ?: 0L) }
        AlertDialog(
            onDismissRequest = { showMergeDialog = false },
            title = { Text("Merge Overlapping Categories") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Move all transactions from:", style = MaterialTheme.typography.labelSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(state.categories) { c ->
                            FilterChip(selected = fromId == c.id, onClick = { fromId = c.id }, label = { Text(c.name) })
                        }
                    }
                    Text("Into target category:", style = MaterialTheme.typography.labelSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(state.categories) { c ->
                            FilterChip(selected = toId == c.id, onClick = { toId = c.id }, label = { Text(c.name) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (fromId != toId) {
                        onMergeCategories(fromId, toId)
                        showMergeDialog = false
                    }
                }) { Text("Merge") }
            },
            dismissButton = { TextButton(onClick = { showMergeDialog = false }) { Text("Cancel") } }
        )
    }

    if (showCurrencyPickerDialog) {
        AlertDialog(
            onDismissRequest = { showCurrencyPickerDialog = false },
            title = { Text("Display Currency") },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(FxRateStore.SUPPORTED_CURRENCIES, key = { it.code }) { cur ->
                        val selected = cur.code == displayCurrencyCode
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    FxRateStore.setDisplayCurrencyCode(ctx, cur.code)
                                    displayCurrencyCode = cur.code
                                    showCurrencyPickerDialog = false
                                    Toast.makeText(ctx, "Display currency: ${cur.code} (${cur.symbol})", Toast.LENGTH_SHORT).show()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${cur.code} (${cur.symbol}) • ${cur.name}", fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, fontSize = 13.sp)
                                if (selected) {
                                    Text("Active", color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCurrencyPickerDialog = false }) { Text("Close") }
            }
        )
    }

    if (showFxTableDialog) {
        val currentRates = remember(ctx, fxRatesVersion) { FxRateStore.getEffectiveRatesToInr(ctx) }
        val nonInrCurrencies = remember { FxRateStore.SUPPORTED_CURRENCIES.filter { it.code != "INR" } }
        val draftInputs = remember(fxRatesVersion) {
            mutableStateMapOf<String, String>().apply {
                nonInrCurrencies.forEach { c ->
                    put(c.code, String.format(Locale.US, "%.2f", currentRates[c.code] ?: c.defaultRateToInr))
                }
            }
        }
        AlertDialog(
            onDismissRequest = { showFxTableDialog = false },
            title = { Text("Offline FX Rates (1 Unit → ₹)") },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(nonInrCurrencies, key = { it.code }) { cur ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("1 ${cur.code} (${cur.symbol})", modifier = Modifier.width(86.dp), fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            OutlinedTextField(
                                value = draftInputs[cur.code] ?: "",
                                onValueChange = { draftInputs[cur.code] = it },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                prefix = { Text("₹") }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        nonInrCurrencies.forEach { cur ->
                            val parsed = draftInputs[cur.code]?.trim()?.toDoubleOrNull()
                            if (parsed != null && parsed > 0.0) {
                                FxRateStore.setCustomRateToInr(ctx, cur.code, parsed)
                            }
                        }
                        fxRatesVersion++
                        showFxTableDialog = false
                        Toast.makeText(ctx, "Offline FX rates saved ✓", Toast.LENGTH_SHORT).show()
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            FxRateStore.resetCustomRates(ctx)
                            fxRatesVersion++
                            Toast.makeText(ctx, "FX rates reset to defaults", Toast.LENGTH_SHORT).show()
                        }
                    ) { Text("Reset") }
                    TextButton(onClick = { showFxTableDialog = false }) { Text("Cancel") }
                }
            }
        )
    }

    if (showPassphraseDialog) {
        var pass1 by remember { mutableStateOf("") }
        var pass2 by remember { mutableStateOf("") }
        var errMsg by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showPassphraseDialog = false },
            title = { Text("Drive Backup Passphrase") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Encrypts Google Drive backups with AES-256-GCM so you can safely restore on another phone. Keep this passphrase safe — it cannot be recovered.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = pass1,
                        onValueChange = { pass1 = it; errMsg = null },
                        label = { Text("Passphrase (min 6 chars)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pass2,
                        onValueChange = { pass2 = it; errMsg = null },
                        label = { Text("Confirm Passphrase") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    errMsg?.let { msg ->
                        Text(msg, color = Color(0xFFEF4444), style = MaterialTheme.typography.bodySmall)
                    }
                    if (hasCloudPassphrase) {
                        TextButton(
                            onClick = {
                                GoogleDriveAuthManager.saveBackupPassphrase(ctx, "")
                                hasCloudPassphrase = false
                                showPassphraseDialog = false
                                Toast.makeText(ctx, "Cloud backup passphrase cleared", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Text("Disable & Clear Saved Passphrase", color = Color(0xFFEF4444))
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = pass1.trim()
                        when {
                            trimmed.length < 6 -> errMsg = "Passphrase must be at least 6 characters."
                            trimmed != pass2.trim() -> errMsg = "Passphrases do not match."
                            else -> {
                                GoogleDriveAuthManager.saveBackupPassphrase(ctx, trimmed)
                                hasCloudPassphrase = true
                                showPassphraseDialog = false
                                Toast.makeText(ctx, "Drive backup encryption enabled ✓", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showPassphraseDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showConfirmRestoreDrive) {
        AlertDialog(
            onDismissRequest = { showConfirmRestoreDrive = false },
            title = { Text("Restore Backup from Google Drive?") },
            text = {
                Text("This will replace all current local wallets, categories, transactions, budgets, and goals with the backup stored in your Google Drive.")
            },
            confirmButton = {
                Button(onClick = {
                    showConfirmRestoreDrive = false
                    onRestoreDriveJson()
                }) { Text("Replace & Restore") }
            },
            dismissButton = { TextButton(onClick = { showConfirmRestoreDrive = false }) { Text("Cancel") } }
        )
    }

    if (showConfirmRestoreLocalJson) {
        AlertDialog(
            onDismissRequest = { showConfirmRestoreLocalJson = false },
            title = { Text("Restore Backup from Local JSON?") },
            text = {
                Text("This will replace all current local data with the selected LedgeKit JSON backup file.")
            },
            confirmButton = {
                Button(onClick = {
                    showConfirmRestoreLocalJson = false
                    onImportLocalJson()
                }) { Text("Select JSON & Restore") }
            },
            dismissButton = { TextButton(onClick = { showConfirmRestoreLocalJson = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun MoreHubTile(
    icon: ImageVector,
    label: String,
    badge: String?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.height(58.dp).clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Text(label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (!badge.isNullOrBlank() && badge != "0") {
                Text(badge, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun EditDataGridTile(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.height(104.dp).clickable { onClick() }
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
            Spacer(Modifier.height(8.dp))
            Text(label, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 2)
        }
    }
}

@Composable
private fun EditDataDetailContent(
    section: EditDataSection,
    state: FinanceUiState,
    onAddWallet: (String, Double, Long) -> Unit,
    onUpdateWallet: (WalletEntity) -> Unit,
    onDeleteWallet: (Long) -> Unit,
    onAddCategory: (String, Long?, Boolean, Long) -> Unit,
    onUpdateCategory: (CategoryEntity) -> Unit,
    onDeleteCategory: (Long) -> Unit,
    onOpenMergeDialog: () -> Unit,
    onAddAssociatedTitle: (String, Long, Boolean) -> Unit,
    onDeleteAssociatedTitle: (Long) -> Unit,
    onAddBudget: (String, Double, Long?, Long) -> Unit,
    onUpdateBudget: (BudgetEntity) -> Unit,
    onDeleteBudget: (BudgetEntity) -> Unit,
    onAddGoal: (String, Double, Double, Long) -> Unit,
    onUpdateGoal: (GoalEntity) -> Unit,
    onDeleteGoal: (GoalEntity) -> Unit,
    onEditTx: (TransactionEntity) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Manage ${section.label}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

        when (section) {
            EditDataSection.ACCOUNTS -> {
                var newName by remember { mutableStateOf("") }
                var newBal by remember { mutableStateOf("0") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("Account Name") }, singleLine = true, modifier = Modifier.weight(1.4f))
                    OutlinedTextField(value = newBal, onValueChange = { newBal = it }, label = { Text("Init ₹") }, singleLine = true, modifier = Modifier.weight(0.8f))
                    Button(onClick = {
                        if (newName.isNotBlank()) {
                            onAddWallet(newName.trim(), newBal.toDoubleOrNull() ?: 0.0, 0xFF6366F1L)
                            newName = ""; newBal = "0"
                        }
                    }) { Text("Add") }
                }
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.wallets, key = { "w_${it.id}" }) { w ->
                        var editName by remember(w.id) { mutableStateOf(w.name) }
                        Card(shape = RoundedCornerShape(12.dp)) {
                            Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = editName, onValueChange = { editName = it }, singleLine = true, modifier = Modifier.weight(1f))
                                TextButton(onClick = { if (editName.isNotBlank()) onUpdateWallet(w.copy(name = editName.trim())) }) { Text("Save") }
                                IconButton(onClick = { onDeleteWallet(w.id) }) { Icon(Icons.Default.DeleteOutline, contentDescription = "Delete") }
                            }
                        }
                    }
                }
            }
            EditDataSection.CATEGORIES -> {
                var newCat by remember { mutableStateOf("") }
                var isInc by remember { mutableStateOf(false) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = newCat, onValueChange = { newCat = it }, label = { Text("New Category") }, singleLine = true, modifier = Modifier.weight(1f))
                    FilterChip(selected = isInc, onClick = { isInc = !isInc }, label = { Text(if (isInc) "Income" else "Expense") })
                    Button(onClick = {
                        if (newCat.isNotBlank()) {
                            onAddCategory(newCat.trim(), null, isInc, 0xFF6366F1L)
                            newCat = ""
                        }
                    }) { Text("Add") }
                }
                OutlinedButton(onClick = onOpenMergeDialog, modifier = Modifier.fillMaxWidth()) { Text("Merge Duplicate Categories") }
                LazyColumn(modifier = Modifier.heightIn(max = 340.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(state.categories, key = { "c_${it.id}" }) { c ->
                        Card(shape = RoundedCornerShape(12.dp)) {
                            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(state.categoryDisplayName(c.id), modifier = Modifier.weight(1f))
                                IconButton(onClick = { onDeleteCategory(c.id) }) { Icon(Icons.Default.DeleteOutline, contentDescription = "Delete") }
                            }
                        }
                    }
                }
            }
            EditDataSection.TITLES -> {
                var newTitle by remember { mutableStateOf("") }
                var selectedCatId by remember { mutableStateOf(state.categories.firstOrNull()?.id ?: 1L) }
                OutlinedTextField(value = newTitle, onValueChange = { newTitle = it }, label = { Text("Title keyword (e.g. Mani's Dum Biryani)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(state.categories.take(15)) { c ->
                        FilterChip(selected = selectedCatId == c.id, onClick = { selectedCatId = c.id }, label = { Text(c.name, fontSize = 11.sp) })
                    }
                }
                Button(onClick = {
                    if (newTitle.isNotBlank()) {
                        onAddAssociatedTitle(newTitle.trim(), selectedCatId, false)
                        newTitle = ""
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("Save Auto-Title Rule") }
                LazyColumn(modifier = Modifier.heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(state.associatedTitles, key = { "at_${it.id}" }) { a ->
                        Card(shape = RoundedCornerShape(12.dp)) {
                            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(a.title, fontWeight = FontWeight.SemiBold)
                                    Text(state.categoryDisplayName(a.categoryId), style = MaterialTheme.typography.labelSmall)
                                }
                                IconButton(onClick = { onDeleteAssociatedTitle(a.id) }) { Icon(Icons.Default.DeleteOutline, contentDescription = "Delete") }
                            }
                        }
                    }
                }
            }
            EditDataSection.BUDGETS -> {
                var bName by remember { mutableStateOf("") }
                var bLimit by remember { mutableStateOf("") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = bName, onValueChange = { bName = it }, label = { Text("Budget Name") }, singleLine = true, modifier = Modifier.weight(1.2f))
                    OutlinedTextField(value = bLimit, onValueChange = { bLimit = it }, label = { Text("Limit ₹") }, singleLine = true, modifier = Modifier.weight(0.9f))
                    Button(onClick = {
                        val amt = bLimit.toDoubleOrNull() ?: 0.0
                        if (bName.isNotBlank() && amt > 0) {
                            onAddBudget(bName.trim(), amt, null, 0xFF10B981L)
                            bName = ""; bLimit = ""
                        }
                    }) { Text("Add") }
                }
                LazyColumn(modifier = Modifier.heightIn(max = 340.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.budgets, key = { "eb_${it.id}" }) { b ->
                        Card(shape = RoundedCornerShape(12.dp)) {
                            Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    Text(b.name, fontWeight = FontWeight.Bold)
                                    Text("Limit: ${formatINR(b.limitAmount)}", style = MaterialTheme.typography.bodySmall)
                                }
                                IconButton(onClick = { onDeleteBudget(b) }) { Icon(Icons.Default.DeleteOutline, contentDescription = "Delete") }
                            }
                        }
                    }
                }
            }
            EditDataSection.GOALS -> {
                var gName by remember { mutableStateOf("") }
                var gTarget by remember { mutableStateOf("") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = gName, onValueChange = { gName = it }, label = { Text("Goal Name") }, singleLine = true, modifier = Modifier.weight(1.2f))
                    OutlinedTextField(value = gTarget, onValueChange = { gTarget = it }, label = { Text("Target ₹") }, singleLine = true, modifier = Modifier.weight(0.9f))
                    Button(onClick = {
                        val amt = gTarget.toDoubleOrNull() ?: 0.0
                        if (gName.isNotBlank() && amt > 0) {
                            onAddGoal(gName.trim(), amt, 0.0, 0xFF3B82F6L)
                            gName = ""; gTarget = ""
                        }
                    }) { Text("Add") }
                }
                LazyColumn(modifier = Modifier.heightIn(max = 340.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.goals, key = { "eg_${it.id}" }) { g ->
                        Card(shape = RoundedCornerShape(12.dp)) {
                            Row(modifier = Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    Text(g.name, fontWeight = FontWeight.Bold)
                                    Text("${formatINR(g.savedAmount)} / ${formatINR(g.targetAmount)}", style = MaterialTheme.typography.bodySmall)
                                }
                                IconButton(onClick = { onDeleteGoal(g) }) { Icon(Icons.Default.DeleteOutline, contentDescription = "Delete") }
                            }
                        }
                    }
                }
            }
            EditDataSection.LOANS -> {
                val loans = state.transactions.filter { it.type == TxType.BORROWED || it.type == TxType.LENT }
                if (loans.isEmpty()) {
                    Text("No Borrowed or Lent transactions recorded yet.", style = MaterialTheme.typography.bodySmall)
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(loans, key = { "el_${it.id}" }) { tx ->
                            Card(shape = RoundedCornerShape(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable { onEditTx(tx) }.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(tx.title, fontWeight = FontWeight.SemiBold)
                                        Text("${tx.type} • ${formatShortDate(tx.dateMillis)}", style = MaterialTheme.typography.labelSmall)
                                    }
                                    Text(formatINR(tx.amount), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
            EditDataSection.NONE -> Unit
        }
        Spacer(Modifier.height(14.dp))
    }
}


@Composable
private fun DeveloperTerminalDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val allLogs by AppLogger.logs.collectAsStateWithLifecycle()
    var lastCrash by remember { mutableStateOf(CrashReporter.readLastCrash(ctx)) }
    var levelFilter by remember { mutableStateOf(if (!lastCrash.isNullOrBlank()) "CRASH" else "ALL") }
    var search by remember { mutableStateOf("") }

    val filtered = remember(allLogs, levelFilter, search) {
        val q = search.trim().lowercase()
        allLogs.asReversed().filter { e ->
            val lvlOk = when (levelFilter) {
                "VAULT" -> e.tag == "VAULT" || e.level == "VLT"
                "WARN/ERR" -> e.level == "WRN" || e.level == "ERR"
                "INFO" -> e.level == "INF" || e.level == "DBG"
                else -> true
            }
            val qOk = q.isEmpty() || e.message.lowercase().contains(q) || e.tag.lowercase().contains(q)
            lvlOk && qOk
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF0A0D12)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = ">_ LedgeKit Terminal",
                            color = Color(0xFF22C55E),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        Text(
                            text = "${filtered.size} / ${allLogs.size} log entries (newest first)",
                            color = Color(0xFF94A3B8),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = {
                            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            if (levelFilter == "CRASH") {
                                val crashText = lastCrash?.ifBlank { null } ?: "(no saved crash)"
                                cm?.setPrimaryClip(ClipData.newPlainText("LedgeKit Last Crash", crashText))
                                Toast.makeText(ctx, "Copied last crash trace", Toast.LENGTH_SHORT).show()
                            } else {
                                val text = AppLogger.exportText().ifBlank { "(no logs yet)" }
                                cm?.setPrimaryClip(ClipData.newPlainText("LedgeKit Logs", text))
                                Toast.makeText(ctx, "Copied ${allLogs.size} log lines", Toast.LENGTH_SHORT).show()
                            }
                        }) {
                            Text("Copy", color = Color(0xFF38BDF8), fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                        }
                        TextButton(onClick = {
                            if (levelFilter == "CRASH") {
                                CrashReporter.clearLastCrash(ctx)
                                lastCrash = null
                                Toast.makeText(ctx, "Cleared saved crash", Toast.LENGTH_SHORT).show()
                            } else {
                                AppLogger.clear()
                            }
                        }) {
                            Text("Clear", color = Color(0xFFF59E0B), fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close Terminal", tint = Color(0xFFE2E8F0))
                        }
                    }
                }

                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = {
                        Text(
                            "Filter logs (e.g. instamart, zepto, swiggy, keys)...",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = Color(0xFF64748B)
                        )
                    },
                    singleLine = true,
                    textStyle = LocalTextStyle.current.copy(
                        color = Color(0xFFE2E8F0),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("ALL", "CRASH", "VAULT", "WARN/ERR", "INFO")) { f ->
                        val chipLabel = if (f == "CRASH" && !lastCrash.isNullOrBlank()) "CRASH •" else f
                        FilterChip(
                            selected = levelFilter == f,
                            onClick = {
                                if (f == "CRASH") lastCrash = CrashReporter.readLastCrash(ctx)
                                levelFilter = f
                            },
                            label = {
                                Text(
                                    chipLabel,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    color = if (f == "CRASH" && !lastCrash.isNullOrBlank()) Color(0xFFEF4444) else Color.Unspecified
                                )
                            }
                        )
                    }
                }

                HorizontalDivider(color = D3Colors.DarkBgElevated)

                if (levelFilter == "CRASH") {
                    val crashBody = lastCrash
                    if (crashBody.isNullOrBlank()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                "No unhandled crash recorded since last clear.",
                                color = Color(0xFF64748B),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(24.dp)
                            )
                        }
                    } else {
                        SelectionContainer(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                item {
                                    Text(
                                        text = crashBody,
                                        color = Color(0xFFFCA5A5),
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        lineHeight = 16.sp,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Color(0xFF1A1116), RoundedCornerShape(8.dp))
                                            .padding(10.dp)
                                    )
                                }
                            }
                        }
                    }
                } else if (filtered.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "No logs captured yet. Run OrderVault Fetch All or browse to see live logs here.",
                            color = Color(0xFF64748B),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(24.dp)
                        )
                    }
                } else {
                    SelectionContainer(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(filtered, key = { it.id }) { entry ->
                                val lvlColor = when (entry.level) {
                                    "ERR" -> Color(0xFFEF4444)
                                    "WRN" -> Color(0xFFF59E0B)
                                    "VLT" -> Color(0xFF22C55E)
                                    "INF" -> Color(0xFF38BDF8)
                                    else -> Color(0xFF94A3B8)
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(D3Colors.DarkBgWindow, RoundedCornerShape(8.dp))
                                        .padding(8.dp)
                                ) {
                                    Text(
                                        text = "[${DateTimeFormatters.formatLogTime(entry.timestampMillis)}] [${entry.level}/${entry.tag}]",
                                        color = lvlColor,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp
                                    )
                                    Text(
                                        text = entry.message,
                                        color = Color(0xFFE2E8F0),
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
