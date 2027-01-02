package com.ledgekit.app.ui.screens

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.AppDatabase
import com.ledgekit.app.data.BudgetEntity
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.FeatureFlagsStore
import com.ledgekit.app.data.FxRateStore
import com.ledgekit.app.data.GoalEntity
import com.ledgekit.app.data.GoogleDriveAuthManager
import com.ledgekit.app.data.MonthlyReportPdfGenerator
import com.ledgekit.app.data.GmailBillMonitorStore
import com.ledgekit.app.data.SpendAlertManager
import com.ledgekit.app.data.WatchedBillStatus
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitCategoryColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.viewmodel.FinanceUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.YearMonth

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

internal enum class MoreHubSheet(val title: String) {
    NONE(""),
    BACKUP("Import, Export & Backup"),
    SECURITY("Vault, Security & Alerts"),
    CURRENCY("Currency & Offline FX"),
    APPEARANCE("Appearance & Modules")
}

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
    onRenameOrMergeCategoryTitles: (Long, Set<String>, String) -> Unit = { _, _, _ -> },
    onMergeMultipleCategories: (Set<Long>, Long) -> Unit = { _, _ -> },
    onBulkDeleteCategories: (Set<Long>) -> Unit = {},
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
    onOpenDebtManager: () -> Unit = {},
    onOpenAskLedgeKit: () -> Unit = {},
    onOpenBusinessHub: () -> Unit = {},
    onOpenStatementImport: () -> Unit = {},
    onOpenHub2027: () -> Unit = {},
    onOpenMemories: () -> Unit = {}
) {
    var searchQuery by remember { mutableStateOf("") }
    var activeHubSheet by remember { mutableStateOf(MoreHubSheet.NONE) }
    var showGmailBillMonitorSheet by remember { mutableStateOf(false) }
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
    var showStatementExportOptions by remember { mutableStateOf(false) }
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
    var screenPrivacyEnabled by remember { mutableStateOf(SpendAlertManager.isScreenPrivacyEnabled(ctx)) }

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
            "LedgeKit v${pInfo.versionName ?: "6.0.58"}"
        }.getOrDefault("LedgeKit v6.0.58")
    }
    val accents = listOf(0xFF2563EBL, 0xFF6366F1L, 0xFF10B981L, 0xFFEF4444L, 0xFFF59E0BL, 0xFFEC4899L, 0xFF0EA5E9L)

    val recurringTxs = remember(state.transactions) { state.transactions.filter { it.isRecurring } }
    val upcomingTxs = remember(state.transactions) { state.transactions.filter { !it.isPaid } }
    val loanTxs = remember(state.transactions) {
        state.transactions.filter { it.type == TxType.BORROWED || it.type == TxType.LENT }
    }
    val isLocalAccount = state.userEmail == "offline@local" || state.userEmail.isNullOrBlank()
    val lastSyncMs = remember(ctx, state.lastDriveSyncMillis) {
        maxOf(state.lastDriveSyncMillis, GoogleDriveAuthManager.getLastSyncTime(ctx))
    }
    val lastSyncStr = remember(lastSyncMs) {
        if (lastSyncMs > 0L) DateTimeFormatters.formatShortDate(lastSyncMs) else "Never"
    }
    val dbEncrypted = AppDatabase.isEncryptionActive
    val securityScore = (if (dbEncrypted) 1 else 0) +
        (if (state.biometricLockEnabled) 1 else 0) +
        (if (!isLocalAccount) 1 else 0)
    val activeModuleCount = listOf(
        orderVaultWebCaptureEnabled,
        budgetRolloverEnabled,
        mileageEnabled,
        weightEnabled
    ).count { it }

    val exportMonthlyPdf: (YearMonth, List<TransactionEntity>) -> Unit = { ym, filteredTxs ->
        isExportingPdf = true
        val walletsSnap = state.wallets
        val categoriesSnap = state.categories
        settingsScope.launch {
            val res = runCatching {
                withContext(Dispatchers.IO) {
                    MonthlyReportPdfGenerator.generatePdfFile(ctx, walletsSnap, categoriesSnap, filteredTxs, ym)
                }
            }
            isExportingPdf = false
            res.onSuccess { file ->
                runCatching {
                    val label = "${ym.month.name.lowercase().replaceFirstChar { it.uppercase() }} ${ym.year}"
                    MonthlyReportPdfGenerator.sharePdfFile(ctx, file, label)
                }.onFailure { Toast.makeText(ctx, "PDF share failed: ${it.message}", Toast.LENGTH_LONG).show() }
            }.onFailure { Toast.makeText(ctx, "PDF export failed: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }

    val allShortcuts = listOf(
        MoreShortcutItem("cal", Icons.Default.CalendarMonth, "Calendar", null) { onNavigateToCalendar() },
        MoreShortcutItem("act", Icons.Default.History, "Activity", "${state.transactions.size}") { quickDrawer = QuickDrawerMode.ACTIVITY_LOG },
        MoreShortcutItem("acc", Icons.Default.AccountBalanceWallet, "Accounts", "${state.wallets.size}") { activeEditSection = EditDataSection.ACCOUNTS },
        MoreShortcutItem("bud", Icons.Default.PieChart, "Budgets", "${state.budgets.size}") { onNavigateToBudgets() },
        MoreShortcutItem("sub", Icons.Default.Autorenew, "Subscriptions", "${recurringTxs.size}") { quickDrawer = QuickDrawerMode.SUBSCRIPTIONS },
        MoreShortcutItem("sch", Icons.Default.EventRepeat, "Scheduled", "${upcomingTxs.size}") { quickDrawer = QuickDrawerMode.SCHEDULED },
        MoreShortcutItem("goal", Icons.Default.Savings, "Goals", "${state.goals.size}") { onNavigateToBudgets() },
        MoreShortcutItem("loan", Icons.Default.AccountBalance, "Loans", "${loanTxs.size}") { quickDrawer = QuickDrawerMode.LOANS }
    )

    val allTools = buildList {
        add(
            MoreListRowItem(
                id = "hub_2027",
                icon = Icons.Default.EmojiEvents,
                accentColor = CoreColors.Primary600,
                title = "2027 Hub (Vault, Goals & Reminders)",
                subtitle = "Blind daily investment vault, 2027 resolutions scorecard & daily alerts",
                searchKeywords = "2027 hub vault blind investment upi resolutions goals scorecard reminders notifications",
                onClick = onOpenHub2027
            )
        )
        add(
            MoreListRowItem(
                id = "memories",
                icon = Icons.Default.AutoStories,
                accentColor = LedgeKitCategoryColors.Violet,
                title = "Memories & Holiday Planner",
                subtitle = "Movies, places, birthdays, PNG holiday lists & smart leave boost",
                searchKeywords = "memories movies places birthdays moments diary journal timeline calendar holiday holidays leave boost png planner",
                onClick = onOpenMemories
            )
        )
        add(
            MoreListRowItem(
                id = "ask",
                icon = Icons.Default.AutoAwesome,
                accentColor = CoreColors.Primary600,
                title = "Ask LedgeKit",
                subtitle = "Offline natural-language answers on spend, net worth & P&L",
                searchKeywords = "ai offline natural language query ask",
                onClick = onOpenAskLedgeKit
            )
        )
        add(
            MoreListRowItem(
                id = "debt_manager",
                icon = Icons.Default.SwapHoriz,
                accentColor = CoreColors.Green700,
                title = "Debt Manager (Lend & Borrow)",
                subtitle = "Track money given & borrowed, pick Contacts, partial or full settle",
                searchKeywords = "debt lend borrow loan settle contacts iou",
                onClick = onOpenDebtManager
            )
        )
        add(
            MoreListRowItem(
                id = "splits",
                icon = Icons.Default.Group,
                accentColor = CoreColors.Primary500,
                title = "Split Bills & IOU Tracker",
                subtitle = "Group trips, shareable links, UPI pay & settle into wallet",
                searchKeywords = "split bills iou group trips settle",
                onClick = onOpenSplits
            )
        )
        add(
            MoreListRowItem(
                id = "pnl",
                icon = Icons.Default.AccountBalance,
                accentColor = CoreColors.Green600,
                title = "Net Worth & Business P&L",
                subtitle = "Assets vs liabilities, daily closing & monthly business profit",
                searchKeywords = "net worth business profit loss closing",
                onClick = onOpenBusinessHub
            )
        )
        add(
            MoreListRowItem(
                id = "bills",
                icon = Icons.Default.Autorenew,
                accentColor = CoreColors.Red700,
                title = "Recurring Bills & Subscriptions",
                subtitle = "EMIs, rent, broadband & OTT renewals with alerts",
                searchKeywords = "emi rent broadband ott recurring bills subscriptions",
                onClick = onOpenBills
            )
        )
        if (mileageEnabled) {
            add(
                MoreListRowItem(
                    id = "mileage",
                    icon = Icons.Default.LocalGasStation,
                    accentColor = CoreColors.Yellow700,
                    title = "Mileage Calculator & Fuel Log",
                    subtitle = "Calculate km/L, trip fuel cost & track vehicle fill-ups",
                    searchKeywords = "mileage fuel petrol diesel car bike km",
                    onClick = onOpenMileage
                )
            )
        }
        if (weightEnabled) {
            add(
                MoreListRowItem(
                    id = "weight",
                    icon = Icons.Default.MonitorWeight,
                    accentColor = CoreColors.Green600,
                    title = "Weight Tracker",
                    subtitle = "Multi-person weight log, calendar & progress chart",
                    searchKeywords = "weight bmi health tracker",
                    onClick = onOpenWeight
                )
            )
        }
        add(
            MoreListRowItem(
                id = "manage",
                icon = Icons.Default.EditNote,
                accentColor = CoreColors.Grayscale600,
                title = "Edit, Delete & Manage Data",
                subtitle = "Accounts, Categories, Auto-Titles, Budgets, Goals & Loans",
                searchKeywords = "edit delete manage categories accounts titles budgets goals loans",
                onClick = { showEditDataSheet = true }
            )
        )
    }

    val preferenceRows = listOf(
        MoreListRowItem(
            id = "backup",
            icon = Icons.Default.CloudSync,
            accentColor = CoreColors.Primary500,
            title = "Import, Export & Cloud Backup",
            subtitle = if (isLocalAccount) {
                "Local-first • PDF, Cashew .sql, JSON & CSV"
            } else {
                "Drive ${autoBackupFreq.label} • Last $lastSyncStr • PDF, SQL, JSON, CSV"
            },
            searchKeywords = "import export pdf sql cashew json csv google drive backup restore statement walkthrough name",
            onClick = { activeHubSheet = MoreHubSheet.BACKUP }
        ),
        MoreListRowItem(
            id = "security",
            icon = Icons.Default.Shield,
            accentColor = CoreColors.Green600,
            title = "Vault, Security & Alerts",
            subtitle = "${if (dbEncrypted) "AES-256 active" else "Fallback"} • Biometrics ${if (state.biometricLockEnabled) "on" else "off"} • Alerts ${if (spendAlertsEnabled) "on" else "off"}",
            searchKeywords = "vault security sqlcipher biometric fingerprint screenshot flag_secure alerts budget",
            onClick = { activeHubSheet = MoreHubSheet.SECURITY }
        ),
        MoreListRowItem(
            id = "gmail_bill_monitor",
            icon = Icons.Default.MailOutline,
            accentColor = CoreColors.Primary600,
            title = "Gmail Bill Monitor & Card Audit",
            subtitle = run {
                val cfg = GmailBillMonitorStore.loadConfig(ctx)
                val activeCount = GmailBillMonitorStore.loadWatchedBills(ctx).count { it.status == WatchedBillStatus.ACTIVE }
                val modeStr = if (cfg.enabled) "Auto ${cfg.intervalHours}h" else "Manual"
                "$modeStr • EB/Utility triggers & CC hidden-charge audit" + if (activeCount > 0) " • $activeCount active" else ""
            },
            searchKeywords = "gmail bill monitor tneb tangedco tnpdcl eb electricity credit card hidden charges audit pdf",
            onClick = { showGmailBillMonitorSheet = true }
        ),
        MoreListRowItem(
            id = "currency",
            icon = Icons.Default.CurrencyExchange,
            accentColor = CoreColors.Yellow700,
            title = "Currency & Offline FX Rates",
            subtitle = "Display in $displayCurrencyCode (${FxRateStore.symbolForCode(displayCurrencyCode)}) • Multi-currency rollup",
            searchKeywords = "currency fx rates exchange inr usd eur",
            onClick = { activeHubSheet = MoreHubSheet.CURRENCY }
        ),
        MoreListRowItem(
            id = "appearance",
            icon = Icons.Default.Palette,
            accentColor = CoreColors.Primary600,
            title = "Appearance & Feature Modules",
            subtitle = "${if (state.darkTheme) "Dark" else "Light"} theme • $activeModuleCount of 4 modules active",
            searchKeywords = "theme dark light accent colour ordervault rollover mileage weight kill switch",
            onClick = { activeHubSheet = MoreHubSheet.APPEARANCE }
        )
    )

    val q = searchQuery.trim().lowercase()
    val filteredShortcuts = allShortcuts.filter { q.isEmpty() || it.label.lowercase().contains(q) }
    val filteredTools = allTools.filter {
        q.isEmpty() || it.title.lowercase().contains(q) || it.subtitle.lowercase().contains(q) || it.searchKeywords.contains(q)
    }
    val filteredPrefs = preferenceRows.filter {
        q.isEmpty() || it.title.lowercase().contains(q) || it.subtitle.lowercase().contains(q) || it.searchKeywords.contains(q)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            MoreHubTopBar(
                securityScore = securityScore,
                isDark = state.darkTheme,
                onOpenSecurity = { activeHubSheet = MoreHubSheet.SECURITY },
                onToggleTheme = onToggleDark
            )
        }

        item {
            MoreHubSearchBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it }
            )
        }

        if (q.isEmpty()) {
            item {
                MoreSpendingHeroCard(
                    isEncrypted = dbEncrypted,
                    driveStatusText = if (isLocalAccount) "Local-first mode" else "Drive: $lastSyncStr",
                    isExportingPdf = isExportingPdf,
                    onOpenSummary = onNavigateToInsights,
                    onImportStatement = onOpenStatementImport,
                    onExportMonthlyPdf = { showStatementExportOptions = true }
                )
            }
        }

        if (filteredShortcuts.isNotEmpty()) {
            item {
                MoreSectionHeader("Shortcuts", "${filteredShortcuts.size} views")
            }
            item {
                MoreShortcutDock(filteredShortcuts)
            }
        }

        if (filteredTools.isNotEmpty()) {
            item {
                MoreSectionHeader("Tools & trackers", "${filteredTools.size} active")
            }
            item {
                MoreGroupedListCard(filteredTools)
            }
        }

        if (filteredPrefs.isNotEmpty()) {
            item {
                MoreSectionHeader("Preferences & vault")
            }
            item {
                MoreGroupedListCard(filteredPrefs)
            }
        }

        if (filteredShortcuts.isEmpty() && filteredTools.isEmpty() && filteredPrefs.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No matching tools or settings for \"$searchQuery\".",
                        color = LedgeKitDesign.colors.textSecondary,
                        fontSize = LedgeKitTextStyles.Body6.fontSize
                    )
                }
            }
        }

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
                    text = "$appVersionLabel • Offline-first",
                    style = MaterialTheme.typography.labelSmall,
                    color = LedgeKitDesign.colors.textSecondary.copy(alpha = 0.55f)
                )
            }
        }
    }

    if (showGmailBillMonitorSheet) {
        GmailBillMonitorSheet(
            ctx = ctx,
            transactions = state.transactions,
            onRequestNotifPermission = { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
            onDismiss = { showGmailBillMonitorSheet = false }
        )
    }

    if (activeHubSheet != MoreHubSheet.NONE) {
        MoreHubModalSheet(
            sheet = activeHubSheet,
            ctx = ctx,
            state = state,
            isLocalAccount = isLocalAccount,
            lastSyncStr = lastSyncStr,
            dbEncrypted = dbEncrypted,
            hasCloudPassphrase = hasCloudPassphrase,
            autoBackupFreq = autoBackupFreq,
            onAutoBackupFreqChange = { autoBackupFreq = it },
            isExportingPdf = isExportingPdf,
            spendAlertsEnabled = spendAlertsEnabled,
            onSpendAlertsEnabledChange = { spendAlertsEnabled = it },
            activeAlerts = activeAlerts,
            onRequestNotifPermission = { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
            screenPrivacyEnabled = screenPrivacyEnabled,
            onScreenPrivacyChange = { screenPrivacyEnabled = it },
            displayCurrencyCode = displayCurrencyCode,
            accents = accents,
            orderVaultWebCaptureEnabled = orderVaultWebCaptureEnabled,
            onOrderVaultWebCaptureChange = { orderVaultWebCaptureEnabled = it },
            budgetRolloverEnabled = budgetRolloverEnabled,
            onBudgetRolloverChange = { budgetRolloverEnabled = it },
            mileageEnabled = mileageEnabled,
            onMileageEnabledChange = { mileageEnabled = it },
            weightEnabled = weightEnabled,
            onWeightEnabledChange = { weightEnabled = it },
            onToggleDark = onToggleDark,
            onToggleBiometricLock = onToggleBiometricLock,
            onSelectAccent = onSelectAccent,
            onSignOut = onSignOut,
            onBackupDriveJson = onBackupDriveJson,
            onRequestRestoreDrive = { showConfirmRestoreDrive = true },
            onOpenEditName = { showEditNameDialog = true },
            onReplayWalkthrough = onReplayWalkthrough,
            onOpenPassphrase = { showPassphraseDialog = true },
            onOpenStatementImport = onOpenStatementImport,
            onExportMonthlyPdf = exportMonthlyPdf,
            onOpenStatementExportOptions = { showStatementExportOptions = true },
            onImportCashewSql = onImportCashewSql,
            onExportCashewSql = onExportCashewSql,
            onExportLocalJson = onExportLocalJson,
            onRequestRestoreLocalJson = { showConfirmRestoreLocalJson = true },
            onExportCsv = onExportCsv,
            onImportCsv = onImportCsv,
            onOpenCurrencyPicker = { showCurrencyPickerDialog = true },
            onOpenFxTable = { showFxTableDialog = true },
            onDismiss = { activeHubSheet = MoreHubSheet.NONE }
        )
    }

    if (showStatementExportOptions) {
        StatementExportOptionsDialog(
            wallets = state.wallets,
            transactions = state.transactions,
            isExporting = isExportingPdf,
            onDismiss = { showStatementExportOptions = false },
            onExport = { opts ->
                showStatementExportOptions = false
                exportMonthlyPdf(opts.yearMonth, filterTransactionsForStatementExport(state.transactions, opts))
            }
        )
    }

    val quickDrawerTransactions = when (quickDrawer) {
        QuickDrawerMode.ACTIVITY_LOG -> state.transactions.take(100)
        QuickDrawerMode.SUBSCRIPTIONS -> recurringTxs
        QuickDrawerMode.SCHEDULED -> upcomingTxs
        QuickDrawerMode.LOANS -> loanTxs
        QuickDrawerMode.NONE -> emptyList()
    }
    SettingsDialogsHost(
        ctx = ctx,
        state = state,
        showEditDataSheet = showEditDataSheet,
        onDismissEditDataSheet = { showEditDataSheet = false },
        onSelectEditSection = { section ->
            showEditDataSheet = false
            activeEditSection = section
        },
        activeEditSection = activeEditSection,
        onDismissActiveEditSection = { activeEditSection = EditDataSection.NONE },
        quickDrawerTitle = if (quickDrawer == QuickDrawerMode.NONE) null else quickDrawer.title,
        quickDrawerTransactions = quickDrawerTransactions,
        onDismissQuickDrawer = { quickDrawer = QuickDrawerMode.NONE },
        showEditNameDialog = showEditNameDialog,
        onDismissEditNameDialog = { showEditNameDialog = false },
        showDevTerminal = showDevTerminal,
        onDismissDevTerminal = { showDevTerminal = false },
        showMergeDialog = showMergeDialog,
        onOpenMergeDialog = { showMergeDialog = true },
        onDismissMergeDialog = { showMergeDialog = false },
        showCurrencyPickerDialog = showCurrencyPickerDialog,
        displayCurrencyCode = displayCurrencyCode,
        onCurrencySelected = { code ->
            displayCurrencyCode = code
            showCurrencyPickerDialog = false
        },
        onDismissCurrencyPickerDialog = { showCurrencyPickerDialog = false },
        showFxTableDialog = showFxTableDialog,
        fxRatesVersion = fxRatesVersion,
        onRatesUpdated = { fxRatesVersion++ },
        onDismissFxTableDialog = { showFxTableDialog = false },
        showPassphraseDialog = showPassphraseDialog,
        hasCloudPassphrase = hasCloudPassphrase,
        onPassphraseChanged = { hasCloudPassphrase = it },
        onDismissPassphraseDialog = { showPassphraseDialog = false },
        showConfirmRestoreDrive = showConfirmRestoreDrive,
        onDismissConfirmRestoreDrive = { showConfirmRestoreDrive = false },
        showConfirmRestoreLocalJson = showConfirmRestoreLocalJson,
        onDismissConfirmRestoreLocalJson = { showConfirmRestoreLocalJson = false },
        onUpdateDisplayName = onUpdateDisplayName,
        onAddWallet = onAddWallet,
        onUpdateWallet = onUpdateWallet,
        onDeleteWallet = onDeleteWallet,
        onAddCategory = onAddCategory,
        onUpdateCategory = onUpdateCategory,
        onDeleteCategory = onDeleteCategory,
        onMergeCategories = onMergeCategories,
        onAddAssociatedTitle = onAddAssociatedTitle,
        onRenameOrMergeCategoryTitles = onRenameOrMergeCategoryTitles,
        onMergeMultipleCategories = onMergeMultipleCategories,
        onBulkDeleteCategories = onBulkDeleteCategories,
        onDeleteAssociatedTitle = onDeleteAssociatedTitle,
        onAddBudget = onAddBudget,
        onUpdateBudget = onUpdateBudget,
        onDeleteBudget = onDeleteBudget,
        onAddGoal = onAddGoal,
        onUpdateGoal = onUpdateGoal,
        onDeleteGoal = onDeleteGoal,
        onEditTx = onEditTx,
        onMarkTxPaid = onMarkTxPaid,
        onRestoreDriveJson = onRestoreDriveJson,
        onImportLocalJson = onImportLocalJson
    )
}
