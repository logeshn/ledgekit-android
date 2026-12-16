package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.theme.LedgeKitDesign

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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.YearMonth
import java.util.Date
import java.util.Locale
import com.ledgekit.app.data.*
import com.ledgekit.app.ui.components.TactileTimelineStep
import com.ledgekit.app.ui.components.TactileTimelineStepState
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.components.TactileVerticalStatusTimeline
import com.ledgekit.app.ui.components.d3SpringPress
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.components.formatShortDate
import com.ledgekit.app.viewmodel.FinanceUiState

internal enum class EditDataSection(val label: String) {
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
    onAddCategory: (String, Long?, Boolean, Long, String?) -> Unit,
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
    val settingsScope = rememberCoroutineScope()
    var isExportingPdf by remember { mutableStateOf(false) }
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

        // Top Banner: Lime-Green Tactile Spending Summary Hero
        item {
            val limeInk = TactileVelocityTokens.limeHeroInk()
            val limeSub = TactileVelocityTokens.limeHeroSubInk()
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.Transparent,
                border = BorderStroke(1.dp, TactileVelocityTokens.limeHeroBorder()),
                modifier = Modifier
                    .fillMaxWidth()
                    .d3SpringPress(pressedScale = 0.98f) { onNavigateToInsights() }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(TactileVelocityTokens.limeHeroBrush())
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = TactileVelocityTokens.royalFrostedPillBg(),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.BarChart, contentDescription = null, tint = limeInk, modifier = Modifier.size(24.dp))
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("All Spending Summary", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = limeInk)
                        Text("Your spending statistics all in one place", fontSize = 12.sp, color = limeSub)
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = TactileVelocityTokens.limeActiveDayBg()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text("Open", color = TactileVelocityTokens.limeActiveDayText(), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = TactileVelocityTokens.limeActiveDayText(), modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // Live Encrypted Vault & Sync Status Timeline
        item {
            val isBiometricOn = state.biometricLockEnabled
            val isSignedIn = !state.userEmail.isNullOrBlank()
            TactileVerticalStatusTimeline(
                steps = listOf(
                    TactileTimelineStep(
                        title = "SQLCipher AES-256 Encryption",
                        subtitle = if (com.ledgekit.app.data.AppDatabase.isEncryptionActive) {
                            "Local database encrypted at rest via Android Keystore"
                        } else {
                            "Unencrypted fallback — restart app to retry encryption"
                        },
                        state = if (com.ledgekit.app.data.AppDatabase.isEncryptionActive) {
                            TactileTimelineStepState.COMPLETED
                        } else {
                            TactileTimelineStepState.ACTIVE
                        }
                    ),
                    TactileTimelineStep(
                        title = "Biometric Vault Lock",
                        subtitle = if (isBiometricOn) "Fingerprint / device lock active" else "Optional — enable in Security below",
                        state = if (isBiometricOn) TactileTimelineStepState.COMPLETED else TactileTimelineStepState.ACTIVE
                    ),
                    TactileTimelineStep(
                        title = "Google Drive Backup",
                        subtitle = if (isSignedIn) "Connected as ${state.userEmail}" else "Sign in below for encrypted cloud backups",
                        state = if (isSignedIn) TactileTimelineStepState.COMPLETED else TactileTimelineStepState.PENDING
                    )
                )
            )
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
                    Icon(Icons.Default.LocalGasStation, contentDescription = null, tint = LedgeKitDesign.colors.textSuccess, modifier = Modifier.size(28.dp))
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
                    Icon(Icons.Default.EventRepeat, contentDescription = null, tint = LedgeKitDesign.colors.textWarning, modifier = Modifier.size(28.dp))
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
                    Icon(Icons.Default.AccountBalance, contentDescription = "Net Worth and Business P&L", tint = LedgeKitDesign.colors.textSuccess, modifier = Modifier.size(28.dp))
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
                    Icon(Icons.Default.MonitorWeight, contentDescription = null, tint = LedgeKitDesign.colors.textInfo, modifier = Modifier.size(28.dp))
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
                            enabled = !isExportingPdf,
                            onClick = {
                                isExportingPdf = true
                                val ym = YearMonth.now()
                                val walletsSnap = state.wallets
                                val categoriesSnap = state.categories
                                val txsSnap = state.transactions
                                settingsScope.launch {
                                    val res = runCatching {
                                        withContext(Dispatchers.IO) {
                                            MonthlyReportPdfGenerator.generatePdfFile(
                                                context = ctx,
                                                wallets = walletsSnap,
                                                categories = categoriesSnap,
                                                transactions = txsSnap,
                                                yearMonth = ym
                                            )
                                        }
                                    }
                                    isExportingPdf = false
                                    res.onSuccess { file ->
                                        runCatching {
                                            MonthlyReportPdfGenerator.sharePdfFile(ctx, file, "${ym.month.name.lowercase().replaceFirstChar { it.uppercase() }} ${ym.year}")
                                        }.onFailure {
                                            Toast.makeText(ctx, "PDF share failed: ${it.message}", Toast.LENGTH_LONG).show()
                                        }
                                    }.onFailure {
                                        Toast.makeText(ctx, "PDF export failed: ${it.message}", Toast.LENGTH_LONG).show()
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isExportingPdf) "Exporting…" else "This Month PDF", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            enabled = !isExportingPdf,
                            onClick = {
                                isExportingPdf = true
                                val ym = YearMonth.now().minusMonths(1)
                                val walletsSnap = state.wallets
                                val categoriesSnap = state.categories
                                val txsSnap = state.transactions
                                settingsScope.launch {
                                    val res = runCatching {
                                        withContext(Dispatchers.IO) {
                                            MonthlyReportPdfGenerator.generatePdfFile(
                                                context = ctx,
                                                wallets = walletsSnap,
                                                categories = categoriesSnap,
                                                transactions = txsSnap,
                                                yearMonth = ym
                                            )
                                        }
                                    }
                                    isExportingPdf = false
                                    res.onSuccess { file ->
                                        runCatching {
                                            MonthlyReportPdfGenerator.sharePdfFile(ctx, file, "${ym.month.name.lowercase().replaceFirstChar { it.uppercase() }} ${ym.year}")
                                        }.onFailure {
                                            Toast.makeText(ctx, "PDF share failed: ${it.message}", Toast.LENGTH_LONG).show()
                                        }
                                    }.onFailure {
                                        Toast.makeText(ctx, "PDF export failed: ${it.message}", Toast.LENGTH_LONG).show()
                                    }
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
                                val reason = com.ledgekit.app.data.AppDatabase.lastEncryptionError
                                if (reason.isNullOrBlank()) {
                                    "Warning: SQLCipher or Android Keystore could not initialize. Your local ledger is currently stored unencrypted on this device."
                                } else {
                                    "Warning: SQLCipher or Android Keystore could not initialize ($reason). Your local ledger is currently stored unencrypted on this device."
                                }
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

    // Dialogs & Bottom Sheets (Extracted to SettingsDialogs.kt)
    if (showEditDataSheet) {
        SettingsEditDataSheet(
            onSelectSection = { section ->
                showEditDataSheet = false
                activeEditSection = section
            },
            onDismiss = { showEditDataSheet = false }
        )
    }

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

    if (quickDrawer != QuickDrawerMode.NONE) {
        val list = when (quickDrawer) {
            QuickDrawerMode.ACTIVITY_LOG -> state.transactions.take(100)
            QuickDrawerMode.SUBSCRIPTIONS -> recurringTxs
            QuickDrawerMode.SCHEDULED -> upcomingTxs
            QuickDrawerMode.LOANS -> loanTxs
            QuickDrawerMode.NONE -> emptyList()
        }
        SettingsQuickDrawerSheet(
            title = quickDrawer.title,
            transactions = list,
            state = state,
            onEditTx = onEditTx,
            onMarkTxPaid = onMarkTxPaid,
            onDismiss = { quickDrawer = QuickDrawerMode.NONE }
        )
    }

    if (showEditNameDialog) {
        SettingsEditNameDialog(
            currentName = state.userName,
            onSave = { name ->
                onUpdateDisplayName(name)
                showEditNameDialog = false
            },
            onDismiss = { showEditNameDialog = false }
        )
    }

    if (showDevTerminal) {
        DeveloperTerminalDialog(onDismiss = { showDevTerminal = false })
    }

    if (showMergeDialog) {
        SettingsMergeCategoriesDialog(
            state = state,
            onMerge = onMergeCategories,
            onDismiss = { showMergeDialog = false }
        )
    }

    if (showCurrencyPickerDialog) {
        SettingsCurrencyPickerDialog(
            ctx = ctx,
            displayCurrencyCode = displayCurrencyCode,
            onCurrencySelected = { code ->
                displayCurrencyCode = code
                showCurrencyPickerDialog = false
            },
            onDismiss = { showCurrencyPickerDialog = false }
        )
    }

    if (showFxTableDialog) {
        SettingsFxTableDialog(
            ctx = ctx,
            fxRatesVersion = fxRatesVersion,
            onRatesUpdated = { fxRatesVersion++ },
            onDismiss = { showFxTableDialog = false }
        )
    }

    if (showPassphraseDialog) {
        SettingsBackupPassphraseDialog(
            ctx = ctx,
            hasCloudPassphrase = hasCloudPassphrase,
            onPassphraseChanged = { hasCloudPassphrase = it },
            onDismiss = { showPassphraseDialog = false }
        )
    }

    if (showConfirmRestoreDrive) {
        SettingsConfirmRestoreDialog(
            title = "Restore Backup from Google Drive?",
            body = "This will replace all current local wallets, categories, transactions, budgets, and goals with the backup stored in your Google Drive.",
            confirmLabel = "Replace & Restore",
            onConfirm = onRestoreDriveJson,
            onDismiss = { showConfirmRestoreDrive = false }
        )
    }

    if (showConfirmRestoreLocalJson) {
        SettingsConfirmRestoreDialog(
            title = "Restore Backup from Local JSON?",
            body = "This will replace all current local data with the selected LedgeKit JSON backup file.",
            confirmLabel = "Select JSON & Restore",
            onConfirm = onImportLocalJson,
            onDismiss = { showConfirmRestoreLocalJson = false }
        )
    }
}
