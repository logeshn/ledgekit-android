package com.ledgekit.app

import com.ledgekit.app.security.BiometricAuthHelper
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.activity.compose.rememberLauncherForActivityResult
import com.ledgekit.app.data.DailyReminderNotificationManager
import com.ledgekit.app.ui.navigation.LedgeKitRoute
import com.ledgekit.app.ui.screens.Hub2027Screen
import com.ledgekit.app.ui.screens.MemoriesScreen
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import android.os.SystemClock
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.ledgekit.app.data.GoogleDriveAuthManager
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.ui.screens.*
import com.ledgekit.app.ui.components.LedgeKitFloatingNavBar
import com.ledgekit.app.ui.components.LedgeKitModalDialog
import com.ledgekit.app.ui.components.LedgeKitNavItem
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitMotion
import com.ledgekit.app.ui.theme.LedgeKitTheme
import com.ledgekit.app.viewmodel.FinanceViewModel
import com.ledgekit.app.ui.components.ledgeKitPrimaryButtonColors
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape

private enum class DriveAction { SIGN_IN, BACKUP, RESTORE }

class MainActivity : FragmentActivity() {

    private val pendingWidgetAction = mutableStateOf<String?>(null)
    private val pendingSplitDeepLinkData = mutableStateOf<String?>(null)
    private val pendingSharedImageUris = mutableStateOf<List<Uri>>(emptyList())

    private fun extractIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.getStringExtra(com.ledgekit.app.widget.LedgeKitWidgetProvider.EXTRA_WIDGET_ACTION)
        if (!action.isNullOrBlank()) {
            pendingWidgetAction.value = action
            intent.removeExtra(com.ledgekit.app.widget.LedgeKitWidgetProvider.EXTRA_WIDGET_ACTION)
        }
        val data = intent.data
        if (data != null && data.scheme == "ledgekit" && data.host == "split") {
            val payload = data.getQueryParameter("d") ?: data.fragment
            if (!payload.isNullOrBlank()) {
                pendingSplitDeepLinkData.value = payload
            }
        }
        when (intent.action) {
            Intent.ACTION_SEND -> {
                if (intent.type?.startsWith("image/") == true) {
                    @Suppress("DEPRECATION")
                    val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                    if (uri != null) {
                        pendingSharedImageUris.value = listOf(uri)
                    }
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                if (intent.type?.startsWith("image/") == true) {
                    @Suppress("DEPRECATION")
                    val uris = intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
                    if (!uris.isNullOrEmpty()) {
                        pendingSharedImageUris.value = uris
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractIncomingIntent(intent)
    }

    private fun canUseBiometricAuth(): Boolean = BiometricAuthHelper.canUseBiometricAuth(this)

    private fun launchBiometricPrompt(
        title: String = "Unlock LedgeKit",
        subtitle: String = "Use your fingerprint or device screen lock to continue",
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) = BiometricAuthHelper.launchBiometricPrompt(
        activity = this,
        title = title,
        subtitle = subtitle,
        onSuccess = onSuccess,
        onError = onError
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        extractIncomingIntent(intent)
        setContent {
            var dbReady by remember { mutableStateOf(false) }
            var startupError by remember { mutableStateOf<String?>(null) }
            LaunchedEffect(Unit) {
                val errTrace = withContext(Dispatchers.IO) {
                    runCatching {
                        com.ledgekit.app.data.AppDatabase.getInstance(applicationContext)
                        null
                    }.getOrElse { err ->
                        com.ledgekit.app.data.CrashReporter.recordNonFatal(applicationContext, "STARTUP", err)
                        com.ledgekit.app.data.CrashReporter.formatThrowable(err, prefix = "STARTUP")
                    }
                }
                if (errTrace != null) {
                    startupError = errTrace
                } else {
                    dbReady = true
                }
            }
            val currentStartupError = startupError
            if (currentStartupError != null) {
                StartupCrashRecoveryScreen(errorTrace = currentStartupError)
                return@setContent
            }
            if (!dbReady) {
                val (splashDarkTheme, splashAccentHex) = remember {
                    val prefs = applicationContext.getSharedPreferences("ledgekit_prefs", Context.MODE_PRIVATE)
                    prefs.getBoolean("dark_theme", true) to prefs.getLong("accent_hex", 0xFF6366F1L)
                }
                LedgeKitTheme(darkTheme = splashDarkTheme, accentHex = splashAccentHex) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(LedgeKitDesign.colors.background),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
                return@setContent
            }
            val appContainer = remember { com.ledgekit.app.data.LedgeKitAppContainer.getInstance(applicationContext) }
            val vm: FinanceViewModel = viewModel(factory = appContainer.financeViewModelFactory(application))
            val state by vm.uiState.collectAsStateWithLifecycle()
            if (!state.ledgerHydrated || !state.authHydrated) {
                LedgeKitTheme(darkTheme = state.darkTheme, accentHex = state.accentHex) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(LedgeKitDesign.colors.background),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
                return@setContent
            }
            val context = LocalContext.current

            // Auto-log due recurring bills on app launch (crash-safe: Room commit first, then advance due dates)
            LaunchedEffect(Unit) {
                val storedBills = com.ledgekit.app.data.RecurringBillsStore.loadBillsSuspend(context)
                if (storedBills.isNotEmpty()) {
                    val autoRes = com.ledgekit.app.data.RecurringBillsStore.collectDueAutoLogBills(storedBills)
                    if (autoRes.loggedTransactions.isNotEmpty()) {
                        val insertedCount = runCatching {
                            vm.insertAutoLoggedBillTransactionsIdempotent(autoRes.loggedTransactions)
                        }.getOrDefault(-1)
                        if (insertedCount >= 0) {
                            com.ledgekit.app.data.RecurringBillsStore.saveBillsSuspend(context, autoRes.updatedBills)
                            if (insertedCount > 0) {
                                Toast.makeText(
                                    context,
                                    "Auto-logged $insertedCount due bill(s): ${autoRes.loggedBillNames.distinct().joinToString(", ")}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                }
            }

            // Daily Smart Spend + Due Bills Alerts + Home Screen Widget Snapshot Refresh (offloaded from main thread)
            val rolloverEnabled by remember(context) {
                com.ledgekit.app.data.FeatureFlagsStore.budgetRolloverFlow(context)
            }.collectAsStateWithLifecycle()
            LaunchedEffect(state.transactions, state.budgets, state.wallets, rolloverEnabled) {
                delay(250L)
                withContext(Dispatchers.Default) {
                    val bills = com.ledgekit.app.data.RecurringBillsStore.loadBillsSuspend(context)
                    val dueBillsCount = bills.count { it.isActive && com.ledgekit.app.data.RecurringBillsStore.daysUntilDue(it) <= it.remindDaysBefore }
                    val snapshot = com.ledgekit.app.data.LedgerQueries.computeWidgetSnapshot(
                        transactions = state.transactions,
                        wallets = state.wallets
                    )
                    com.ledgekit.app.widget.LedgeKitWidgetProvider.updateSnapshotAndRefresh(
                        context = context,
                        todaySpend = snapshot.todaySpend,
                        monthSpend = snapshot.monthSpend,
                        dueBillsCount = dueBillsCount,
                        currencySymbol = snapshot.currencySymbol
                    )

                    if (com.ledgekit.app.data.SpendAlertManager.isAlertsEnabled(context)) {
                        val spendAlerts = if (state.transactions.isNotEmpty()) {
                            com.ledgekit.app.data.SpendAlertManager.evaluateAlerts(
                                transactions = state.transactions,
                                budgets = state.budgets,
                                categories = state.categories,
                                wallets = state.wallets,
                                rolloverEnabled = rolloverEnabled
                            )
                        } else emptyList()
                        val billAlerts = com.ledgekit.app.data.RecurringBillsStore.evaluateDueBillAlerts(bills)
                        val combined = billAlerts + spendAlerts
                        if (combined.isNotEmpty()) {
                            com.ledgekit.app.data.SpendAlertManager.maybePostDailyNotification(context, combined, force = false)
                        }
                    }
                }
            }

            // Silent Auto-Scheduled Google Drive Backup (Daily / Weekly) when already signed in
            LaunchedEffect(state.userEmail, state.authHydrated) {
                if (!state.authHydrated) return@LaunchedEffect
                if (com.ledgekit.app.data.SpendAlertManager.isAutoBackupDue(context)) {
                    runCatching {
                        val req = com.ledgekit.app.data.GoogleDriveAuthManager.buildAuthorizationRequest()
                        com.ledgekit.app.data.GoogleDriveAuthManager.getAuthorizationClient(context)
                            .authorize(req)
                            .addOnSuccessListener { authResult ->
                                val token = authResult.accessToken
                                if (!authResult.hasResolution() && !token.isNullOrBlank()) {
                                    vm.backupToSignedInDrive(token) {}
                                }
                            }
                            .addOnFailureListener { err ->
                                com.ledgekit.app.data.AppLogger.warn("Silent Drive auto-backup auth failed: ${err.message}", tag = "DriveSync")
                            }
                            .addOnCanceledListener {
                                com.ledgekit.app.data.AppLogger.warn("Silent Drive auto-backup auth canceled", tag = "DriveSync")
                            }
                    }
                }
            }
            val lifecycleOwner = LocalLifecycleOwner.current

            val navController = rememberNavController()
            val navBackStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = navBackStackEntry?.destination?.route ?: LedgeKitRoute.Home.route
            val currentLedgeKitRoute = LedgeKitRoute.fromRoute(currentRoute)
            val focusManager = LocalFocusManager.current
            val keyboardController = LocalSoftwareKeyboardController.current
            LaunchedEffect(currentRoute) {
                focusManager.clearFocus(force = true)
                keyboardController?.hide()
            }
            val activeTabIndex = currentLedgeKitRoute.tabIndex
            val isTopLevelTab = activeTabIndex != null

            fun navigateToTab(index: Int) {
                val target = LedgeKitRoute.fromTabIndex(index).route
                if (currentRoute != target) {
                    navController.navigate(target) {
                        popUpTo(LedgeKitRoute.Home.route) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            }

            var pendingInsightsRequest by remember { mutableStateOf<InsightsLaunchRequest?>(null) }
            fun openInsights(
                range: InsightRange = InsightRange.THIS_MONTH,
                walletId: Long? = state.selectedWalletId,
                openTab: Int = 0
            ) {
                pendingInsightsRequest = InsightsLaunchRequest(
                    range = range,
                    walletId = walletId,
                    openTab = openTab
                )
                navigateToTab(3)
            }

            fun navigateToOverlay(route: LedgeKitRoute) {
                navController.navigate(route.route) {
                    launchSingleTop = true
                }
            }
            var autoOpenOdometerScanner by remember { mutableStateOf(false) }
            var showAskLedgeKit by rememberSaveable { mutableStateOf(false) }
            var deepLinkedSplitGroupId by remember { mutableStateOf<String?>(null) }
            var pendingIncomingSplitGroup by remember { mutableStateOf<com.ledgekit.app.data.SplitGroup?>(null) }
            var pendingVaultCsv by remember { mutableStateOf("") }
            var pendingVaultJson by remember { mutableStateOf("") }
            var showAddSheet by remember { mutableStateOf(false) }
            var editingTx by remember { mutableStateOf<TransactionEntity?>(null) }
            var authLoading by remember { mutableStateOf(false) }
            var authError by remember { mutableStateOf<String?>(null) }
            var pendingAction by remember { mutableStateOf(DriveAction.SIGN_IN) }

            // Biometric lock state (persists across config changes + 45s OTP grace period)
            var isUnlocked by rememberSaveable { mutableStateOf(!state.biometricLockEnabled) }
            var lockError by remember { mutableStateOf<String?>(null) }
            var suppressNextRelock by remember { mutableStateOf(false) }
            var backgroundedAtMillis by rememberSaveable { mutableLongStateOf(0L) }

            // Re-lock when app returns from background after 45s grace period (allows quick OTP switch without locking)
            DisposableEffect(lifecycleOwner, state.biometricLockEnabled, state.userEmail) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_STOP -> {
                            if (!isChangingConfigurations && state.biometricLockEnabled && !state.userEmail.isNullOrBlank()) {
                                if (!suppressNextRelock) {
                                    backgroundedAtMillis = SystemClock.elapsedRealtime()
                                }
                            }
                        }
                        Lifecycle.Event.ON_START -> {
                            vm.refreshRecurringTransactions()
                            if (suppressNextRelock) {
                                suppressNextRelock = false
                                backgroundedAtMillis = 0L
                            } else if (backgroundedAtMillis > 0L && state.biometricLockEnabled && !state.userEmail.isNullOrBlank()) {
                                val elapsed = SystemClock.elapsedRealtime() - backgroundedAtMillis
                                backgroundedAtMillis = 0L
                                if (elapsed > 45_000L) {
                                    isUnlocked = false
                                    lockError = null
                                }
                            }
                        }
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            LaunchedEffect(Unit) {
                DailyReminderNotificationManager.rescheduleAll(context)
                val notifRoute = intent?.getStringExtra(DailyReminderNotificationManager.EXTRA_REMINDER_ROUTE)
                if (!notifRoute.isNullOrBlank()) {
                    intent?.removeExtra(DailyReminderNotificationManager.EXTRA_REMINDER_ROUTE)
                    when (val dest = LedgeKitRoute.fromRoute(notifRoute)) {
                        LedgeKitRoute.Home -> navigateToTab(0)
                        else -> navigateToOverlay(dest)
                    }
                }
            }

            // Consume Home Screen Widget quick actions via typed LedgeKitRoute
            val incomingWidgetAction by pendingWidgetAction
            LaunchedEffect(incomingWidgetAction) {
                when (incomingWidgetAction) {
                    com.ledgekit.app.widget.LedgeKitWidgetProvider.ACTION_ADD_EXPENSE -> {
                        navController.popBackStack(LedgeKitRoute.Home.route, inclusive = false)
                        editingTx = null
                        showAddSheet = true
                    }
                    com.ledgekit.app.widget.LedgeKitWidgetProvider.ACTION_SCAN_ODOMETER -> {
                        autoOpenOdometerScanner = true
                        navigateToOverlay(LedgeKitRoute.Mileage)
                    }
                    com.ledgekit.app.widget.LedgeKitWidgetProvider.ACTION_OPEN_BILLS -> {
                        navigateToOverlay(LedgeKitRoute.Bills)
                    }
                    com.ledgekit.app.widget.LedgeKitWidgetProvider.ACTION_OPEN_SPLITS -> {
                        navigateToOverlay(LedgeKitRoute.Splits)
                    }
                }
                if (incomingWidgetAction != null) {
                    pendingWidgetAction.value = null
                }
            }

            // Consume incoming ledgekit://split?d=... deep links only after biometric unlock & user confirmation
            val incomingSharedImages by pendingSharedImageUris
            LaunchedEffect(incomingSharedImages, state.biometricLockEnabled, isUnlocked) {
                val canOpen = !state.biometricLockEnabled || isUnlocked
                if (incomingSharedImages.isNotEmpty() && canOpen) {
                    navigateToOverlay(LedgeKitRoute.StatementImport)
                }
            }

            val incomingSplitPayload by pendingSplitDeepLinkData
            LaunchedEffect(incomingSplitPayload, state.biometricLockEnabled, isUnlocked) {
                val payload = incomingSplitPayload
                val canProcessDeepLink = !state.biometricLockEnabled || isUnlocked
                if (!payload.isNullOrBlank() && canProcessDeepLink) {
                    val decoded = com.ledgekit.app.data.SplitBillsStore.decodeSharePayload(payload)
                    if (decoded != null) {
                        pendingIncomingSplitGroup = decoded
                    }
                    pendingSplitDeepLinkData.value = null
                }
            }

            // Schedule persistent WorkManager periodic alerts, widget refresh & auto-backup
            LaunchedEffect(Unit) {
                com.ledgekit.app.worker.LedgeKitBackgroundWorker.schedulePeriodic(context)
                if (com.ledgekit.app.data.SpendAlertManager.isScreenPrivacyEnabled(context)) {
                    window.setFlags(
                        WindowManager.LayoutParams.FLAG_SECURE,
                        WindowManager.LayoutParams.FLAG_SECURE
                    )
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            // Automatically trigger fingerprint prompt whenever locked & signed in
            LaunchedEffect(isUnlocked, state.biometricLockEnabled, state.userEmail) {
                if (state.biometricLockEnabled && !isUnlocked && !state.userEmail.isNullOrBlank()) {
                    launchBiometricPrompt(
                        onSuccess = {
                            lockError = null
                            isUnlocked = true
                        },
                        onError = { msg ->
                            lockError = msg
                        }
                    )
                }
            }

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
                    suppressNextRelock = false
                    authError = "Google sign-in was cancelled."
                }
            }

            fun requestGoogleAuth(action: DriveAction) {
                pendingAction = action
                suppressNextRelock = true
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
                    .addOnCanceledListener {
                        authLoading = false
                    }
            }

            val fileLaunchers = rememberMainActivityFileLaunchers(
                context = context,
                vm = vm,
                scope = lifecycleScope,
                getPendingVaultCsv = { pendingVaultCsv },
                getPendingVaultJson = { pendingVaultJson },
                onResultCompleted = { suppressNextRelock = false }
            )
            val cashewSqlLauncher = fileLaunchers.cashewSql
            val exportSqlLauncher = fileLaunchers.exportSql
            val exportCsvLauncher = fileLaunchers.exportCsv
            val exportVaultCsvLauncher = fileLaunchers.exportVaultCsv
            val exportVaultJsonLauncher = fileLaunchers.exportVaultJson
            val exportLocalJsonLauncher = fileLaunchers.exportLocalJson
            val importLocalJsonLauncher = fileLaunchers.importLocalJson
            val importCsvLauncher = fileLaunchers.importCsv

            LedgeKitTheme(darkTheme = state.darkTheme, accentHex = state.accentHex) {
                if (state.userEmail.isNullOrBlank()) {
                    SignInScreen(
                        isLoading = authLoading,
                        errorMessage = authError,
                        onSignInClick = { requestGoogleAuth(DriveAction.SIGN_IN) },
                        onContinueOfflineClick = { vm.continueOfflineLocal() }
                    )
                } else if (!state.onboardingCompleted) {
                    OnboardingScreen(
                        initialName = state.userName.orEmpty(),
                        onFinish = { name -> vm.completeOnboarding(name) }
                    )
                } else {
                    val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
                    val homeSnackbarHostState = remember { SnackbarHostState() }
                    val homeSnackbarScope = rememberCoroutineScope()

                    Box(modifier = Modifier.fillMaxSize().imePadding()) {
                        Scaffold(
                            snackbarHost = {
                                SnackbarHost(homeSnackbarHostState) { data ->
                                    val snackbarCs = LedgeKitDesign.colors
                                    Snackbar(
                                        snackbarData = data,
                                        shape = RoundedCornerShape(12.dp),
                                        containerColor = snackbarCs.surfaceInverted,
                                        contentColor = snackbarCs.textInverted,
                                        actionColor = if (snackbarCs.isDark) {
                                            snackbarCs.actionPrimary
                                        } else {
                                            CoreColors.Primary200
                                        }
                                    )
                                }
                            },
                            bottomBar = {
                                if (isTopLevelTab && !isImeVisible) {
                                    val navHome = stringResource(R.string.nav_home)
                                    val navActivity = stringResource(R.string.nav_activity)
                                    val navBudgets = stringResource(R.string.nav_budgets)
                                    val navInsights = stringResource(R.string.nav_insights)
                                    val navItems = remember(navHome, navActivity, navBudgets, navInsights) {
                                        listOf(
                                            LedgeKitNavItem(0, navHome, Icons.Default.Home),
                                            LedgeKitNavItem(1, navActivity, Icons.AutoMirrored.Filled.ReceiptLong),
                                            LedgeKitNavItem(2, navBudgets, Icons.Default.PieChart),
                                            LedgeKitNavItem(3, navInsights, Icons.Default.Analytics)
                                        )
                                    }
                                    LedgeKitFloatingNavBar(
                                        items = navItems,
                                        selectedIndex = activeTabIndex ?: 0,
                                        onSelect = { navigateToTab(it) },
                                        modifier = Modifier.navigationBarsPadding(),
                                        onCenterAction = {
                                            editingTx = null
                                            showAddSheet = true
                                        }
                                    )
                                }
                            }
                        ) { padding ->
                            NavHost(
                                navController = navController,
                                startDestination = LedgeKitRoute.Home.route,
                                modifier = Modifier.padding(if (isTopLevelTab) padding else PaddingValues(0.dp)),
                                enterTransition = { fadeIn(LedgeKitMotion.layoutTween()) },
                                exitTransition = { fadeOut(LedgeKitMotion.stateTween()) }
                            ) {
                                composable(LedgeKitRoute.Home.route) {
                                    HomeScreen(
                                        state = state,
                                        pagedTransactions = vm.pagedTransactions,
                                        onSelectWallet = vm::selectWallet,
                                        onMarkPaid = vm::markTransactionPaid,
                                        onEditTx = { tx ->
                                            editingTx = tx
                                            showAddSheet = true
                                        },
                                        onDeleteTx = { tx ->
                                            vm.deleteTransaction(tx)
                                            homeSnackbarScope.launch {
                                                homeSnackbarHostState.currentSnackbarData?.dismiss()
                                                val res = homeSnackbarHostState.showSnackbar(
                                                    message = "Deleted ${tx.title.ifBlank { "transaction" }}",
                                                    actionLabel = "Undo",
                                                    duration = SnackbarDuration.Short
                                                )
                                                if (res == SnackbarResult.ActionPerformed) {
                                                    vm.restoreTransaction(tx)
                                                }
                                            }
                                        },
                                        onImportCashewSql = {
                                            suppressNextRelock = true
                                            cashewSqlLauncher.launch(arrayOf("*/*"))
                                        },
                                        onViewAllTransactions = { navigateToTab(1) },
                                        onOpenMonthlyInsights = {
                                            openInsights(
                                                range = InsightRange.THIS_MONTH,
                                                walletId = state.selectedWalletId,
                                                openTab = 0
                                            )
                                        },
                                        onOpenExplore = { navigateToOverlay(LedgeKitRoute.OrderVault) },
                                        onOpenMileage = { navigateToOverlay(LedgeKitRoute.Mileage) },
                                        onOpenBills = { navigateToOverlay(LedgeKitRoute.Bills) },
                                        onOpenSplits = { navigateToOverlay(LedgeKitRoute.Splits) },
                                        onOpenWeight = { navigateToOverlay(LedgeKitRoute.WeightTracker) },
                                        onOpenDebtManager = { navigateToOverlay(LedgeKitRoute.DebtManager) },
                                        onOpenAskLedgeKit = { showAskLedgeKit = true },
                                        onOpenBusinessHub = { navigateToOverlay(LedgeKitRoute.BusinessHub) },
                                        onOpenMore = { navigateToTab(4) },
                                        onBulkCategory = vm::bulkUpdateCategoryByIds,
                                        onBulkTag = vm::bulkToggleTagByIds,
                                        onBulkWallet = vm::bulkMoveWalletByIds,
                                        onBulkBudgetExclude = vm::bulkSetBudgetExcludedByIds,
                                        onBulkDelete = vm::bulkDeleteTransactionsByIds
                                    )
                                }
                                composable(LedgeKitRoute.Calendar.route) {
                                    CalendarScreen(
                                        state = state,
                                        onEditTx = { tx ->
                                            editingTx = tx
                                            showAddSheet = true
                                        },
                                        onDeleteTx = vm::deleteTransaction,
                                        onRestoreTx = vm::restoreTransaction,
                                        onBulkDeleteTx = vm::bulkDeleteTransactions,
                                        onBulkUpdateCategory = vm::bulkUpdateCategory,
                                        onShowInsights = { range, walletId ->
                                            openInsights(range = range, walletId = walletId, openTab = 0)
                                        }
                                    )
                                }
                                composable(LedgeKitRoute.Budgets.route) {
                                    BudgetsGoalsScreen(
                                        state = state,
                                        onAddBudget = { name, limit, catId, color -> vm.addBudget(name, limit, catId, color) },
                                        onDeleteBudget = vm::deleteBudget,
                                        onAddGoal = { name, target, saved, color -> vm.addGoal(name, target, saved, color) },
                                        onContributeGoal = vm::contributeToGoal,
                                        onDeleteGoal = vm::deleteGoal,
                                        onRecordLoanSettlement = vm::recordLoanSettlement
                                    )
                                }
                                composable(LedgeKitRoute.Analytics.route) {
                                    AnalyticsScreen(
                                        state = state,
                                        loadSqlPeriodTotals = vm::loadSqlPeriodTotals,
                                        launchRequest = pendingInsightsRequest,
                                        onConsumeLaunchRequest = { pendingInsightsRequest = null }
                                    )
                                }
                                composable(LedgeKitRoute.Settings.route) {
                                    SettingsScreen(
                                        state = state,
                                        onToggleDark = vm::toggleDarkTheme,
                                        onUpdateDisplayName = vm::updateDisplayName,
                                        onReplayWalkthrough = vm::replayOnboarding,
                                        onOpenMileage = { navigateToOverlay(LedgeKitRoute.Mileage) },
                                        onOpenBills = { navigateToOverlay(LedgeKitRoute.Bills) },
                                        onOpenSplits = { navigateToOverlay(LedgeKitRoute.Splits) },
                                        onOpenWeight = { navigateToOverlay(LedgeKitRoute.WeightTracker) },
                                        onOpenDebtManager = { navigateToOverlay(LedgeKitRoute.DebtManager) },
                                        onOpenAskLedgeKit = { showAskLedgeKit = true },
                                        onOpenBusinessHub = { navigateToOverlay(LedgeKitRoute.BusinessHub) },
                                        onOpenStatementImport = { navigateToOverlay(LedgeKitRoute.StatementImport) },
                                        onOpenHub2027 = { navigateToOverlay(LedgeKitRoute.Hub2027) },
                                        onOpenMemories = { navigateToOverlay(LedgeKitRoute.Memories) },
                                        onToggleBiometricLock = { enable ->
                                            if (enable) {
                                                if (!canUseBiometricAuth()) {
                                                    Toast.makeText(
                                                        context,
                                                        "Set up a fingerprint or screen lock in Android Settings first.",
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                } else {
                                                    launchBiometricPrompt(
                                                        title = "Enable Fingerprint Lock",
                                                        subtitle = "Confirm your fingerprint to lock LedgeKit",
                                                        onSuccess = {
                                                            vm.setBiometricLockEnabled(true)
                                                            isUnlocked = true
                                                            Toast.makeText(context, "Fingerprint lock enabled", Toast.LENGTH_SHORT).show()
                                                        },
                                                        onError = { msg ->
                                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                        }
                                                    )
                                                }
                                            } else {
                                                vm.setBiometricLockEnabled(false)
                                                isUnlocked = true
                                                Toast.makeText(context, "Fingerprint lock disabled", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        onSelectAccent = vm::setAccentColor,
                                        onAddWallet = { name, bal, color -> vm.addWallet(name, bal, color) },
                                        onUpdateWallet = vm::updateWallet,
                                        onDeleteWallet = { id ->
                                            vm.deleteWalletSafe(id) { _, msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
                                        },
                                        onAddCategory = { name, parentId, isInc, colorHex, iconKey -> vm.addCategory(name, parentId, isInc, colorHex, iconKey) },
                                        onUpdateCategory = vm::updateCategory,
                                        onDeleteCategory = { id ->
                                            vm.deleteCategorySafe(id) { _, msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() }
                                        },
                                        onMergeCategories = { fromId, toId ->
                                            vm.mergeCategories(fromId, toId) { _, msg ->
                                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        onAddAssociatedTitle = vm::addAssociatedTitle,
                                        onRenameOrMergeCategoryTitles = { catId, sources, target ->
                                            vm.renameOrMergeCategoryTitles(catId, sources, target) { count ->
                                                val msg = if (count > 0) "Updated $count transactions" else "Title updated"
                                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        onMergeMultipleCategories = { fromIds, toId ->
                                            vm.mergeMultipleCategories(fromIds, toId) { _, msg ->
                                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        onBulkDeleteCategories = { catIds ->
                                            vm.bulkDeleteCategoriesSafe(catIds) { _, _, msg ->
                                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        onDeleteAssociatedTitle = vm::deleteAssociatedTitle,
                                        onAddBudget = { name, limit, catId, color -> vm.addBudget(name, limit, catId, color) },
                                        onUpdateBudget = vm::updateBudget,
                                        onDeleteBudget = vm::deleteBudget,
                                        onAddGoal = { name, target, saved, color -> vm.addGoal(name, target, saved, color) },
                                        onUpdateGoal = vm::updateGoal,
                                        onDeleteGoal = vm::deleteGoal,
                                        onMarkTxPaid = vm::markTransactionPaid,
                                        onEditTx = { tx ->
                                            editingTx = tx
                                            showAddSheet = true
                                        },
                                        onNavigateToCalendar = { navigateToTab(1) },
                                        onNavigateToBudgets = { navigateToTab(2) },
                                        onNavigateToInsights = { navigateToTab(3) },
                                        onImportCashewSql = {
                                            suppressNextRelock = true
                                            cashewSqlLauncher.launch(arrayOf("*/*"))
                                        },
                                        onExportCashewSql = {
                                            suppressNextRelock = true
                                            exportSqlLauncher.launch("ledgekit-cashew-export.sql")
                                        },
                                        onExportLocalJson = {
                                            suppressNextRelock = true
                                            exportLocalJsonLauncher.launch("ledgekit-backup.json")
                                        },
                                        onImportLocalJson = {
                                            suppressNextRelock = true
                                            importLocalJsonLauncher.launch(arrayOf("application/json", "text/*"))
                                        },
                                        onBackupDriveJson = { requestGoogleAuth(DriveAction.BACKUP) },
                                        onRestoreDriveJson = { requestGoogleAuth(DriveAction.RESTORE) },
                                        onSignOut = {
                                            if (state.userEmail == "offline@local" || state.userEmail.isNullOrBlank()) {
                                                requestGoogleAuth(DriveAction.SIGN_IN)
                                            } else {
                                                vm.signOutGoogle()
                                                Toast.makeText(context, "Disconnected Google Drive • Running in Local Mode", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        onExportCsv = {
                                            suppressNextRelock = true
                                            exportCsvLauncher.launch("ledgekit-ledger.csv")
                                        },
                                        onImportCsv = {
                                            suppressNextRelock = true
                                            importCsvLauncher.launch(arrayOf("text/*", "application/csv"))
                                        }
                                    )
                                }
                                composable(LedgeKitRoute.OrderVault.route) {
                                    OrderVaultScreen(
                                        wallets = state.wallets,
                                        categories = state.categories,
                                        existingTransactions = state.transactions,
                                        defaultWalletId = state.selectedWalletId,
                                        onBack = { navController.popBackStack() },
                                        onDownloadCsv = { csv ->
                                            pendingVaultCsv = csv
                                            suppressNextRelock = true
                                            exportVaultCsvLauncher.launch("ordervault-orders.csv")
                                        },
                                        onDownloadJson = { json ->
                                            pendingVaultJson = json
                                            suppressNextRelock = true
                                            exportVaultJsonLauncher.launch("ordervault-orders.json")
                                        },
                                        onImportToLedger = { vaultOrders, targetWalletId, targetCategoryId, isAuto ->
                                            vm.importOrderVaultOrders(
                                                vaultOrders = vaultOrders,
                                                targetWalletId = targetWalletId,
                                                targetCategoryId = targetCategoryId,
                                                isAuto = isAuto
                                            ) { inserted, skippedExisting, skippedUndated ->
                                                if (!isAuto) {
                                                    val msg = when {
                                                        inserted > 0 && skippedUndated > 0 ->
                                                            "Synced $inserted orders ($skippedUndated skipped: missing date)"
                                                        inserted > 0 ->
                                                            "Synced $inserted OrderVault orders into LedgeKit!"
                                                        skippedUndated > 0 ->
                                                            "Skipped $skippedUndated orders with unknown date."
                                                        skippedExisting > 0 ->
                                                            "Selected orders are already in LedgeKit."
                                                        else ->
                                                            "No valid orders to sync."
                                                    }
                                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                                }
                                            }
                                        },
                                        onPurgeFailedOrderIds = { failedIds ->
                                            vm.purgeFailedOrderVaultTransactions(failedIds)
                                        },
                                        onRepairSyncedData = {
                                            vm.repairAlreadySyncedOrderVaultData { s ->
                                                val msg = "Repaired! Categories: ${s.updatedCategories}, Dates: ${s.fixedDates}, Duplicates: ${s.removedDuplicates}, Failed/Cancelled removed: ${s.removedFailed}, Undated: ${s.removedInvalidDates}"
                                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                            }
                                        },
                                        onMergeOrderIntoTx = { vo, tx, onDone ->
                                            vm.mergeOrderIntoExistingTx(vo, tx, updateTitle = false, onDone = onDone)
                                        },
                                        onMergeOrdersIntoTx = { vos, tx, onDone ->
                                            vm.mergeOrdersIntoExistingTx(vos, tx, updateTitle = false, onDone = onDone)
                                        },
                                        onAutoReconcileOldRecords = { vaultOrders, onDone ->
                                            vm.autoMatchAndUpdateOldRecords(vaultOrders, onDone)
                                        },
                                        onUpdateNotesByDateAndAmount = { vaultOrders, onDone ->
                                            vm.updateOrderVaultNotesByDateAndAmount(vaultOrders, onDone)
                                        },
                                        onRemoveAllSyncedData = {
                                            vm.removeAllOrderVaultSyncedTransactions { count ->
                                                Toast.makeText(context, "Removed $count OrderVault-synced entries. Ready to re-sync cleanly!", Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    )
                                }
                                composable(LedgeKitRoute.Mileage.route) {
                                    MileageCalculatorScreen(
                                        wallets = state.wallets,
                                        categories = state.categories,
                                        defaultWalletId = state.selectedWalletId,
                                        autoOpenOdometerScanner = autoOpenOdometerScanner,
                                        onBack = {
                                            autoOpenOdometerScanner = false
                                            navController.popBackStack()
                                        },
                                        onLogFuelExpenseToLedger = { tx -> vm.addTransactions(listOf(tx)) }
                                    )
                                }
                                composable(LedgeKitRoute.Bills.route) {
                                    RecurringBillsScreen(
                                        wallets = state.wallets,
                                        categories = state.categories,
                                        defaultWalletId = state.selectedWalletId,
                                        onBack = { navController.popBackStack() },
                                        onLogBillToLedger = { tx -> vm.addTransactions(listOf(tx)) }
                                    )
                                }
                                composable(LedgeKitRoute.Splits.route) {
                                    SplitBillsScreen(
                                        wallets = state.wallets,
                                        categories = state.categories,
                                        defaultWalletId = state.selectedWalletId,
                                        initialSelectedGroupId = deepLinkedSplitGroupId,
                                        onBack = {
                                            deepLinkedSplitGroupId = null
                                            navController.popBackStack()
                                        },
                                        onLogSettlementToLedger = { tx -> vm.addTransactions(listOf(tx)) }
                                    )
                                }
                                composable(LedgeKitRoute.WeightTracker.route) {
                                    WeightTrackerScreen(
                                        isDriveConnected = !state.userEmail.isNullOrBlank() && !state.userEmail.equals("offline@local", ignoreCase = true),
                                        onBack = { navController.popBackStack() },
                                        onBackupDriveNow = { requestGoogleAuth(DriveAction.BACKUP) }
                                    )
                                }
                                composable(LedgeKitRoute.DebtManager.route) {
                                    DebtManagerScreen(
                                        wallets = state.wallets,
                                        categories = state.categories,
                                        currencySymbol = state.totalBalanceCurrencySymbol,
                                        onBack = { navController.popBackStack() },
                                        onLogToLedger = { tx -> vm.addTransactions(listOf(tx)) }
                                    )
                                }
                                composable(LedgeKitRoute.BusinessHub.route) {
                                    BusinessAndNetWorthScreen(
                                        state = state,
                                        onBack = { navController.popBackStack() },
                                        onOpenAskLedgeKit = { showAskLedgeKit = true }
                                    )
                                }
                                composable(LedgeKitRoute.StatementImport.route) {
                                    StatementImportScreen(
                                        wallets = state.wallets,
                                        categories = state.categories,
                                        existingTransactions = state.transactions,
                                        associatedTitles = state.associatedTitles,
                                        defaultWalletId = state.selectedWalletId,
                                        onBack = { navController.popBackStack() },
                                        onSuppressRelock = { suppressNextRelock = true },
                                        onRelockRestored = { suppressNextRelock = false },
                                        onSaveUpiCategoryRule = vm::saveUpiCategoryRule,
                                        onUpdateTransaction = vm::updateTransaction,
                                        onImportTransactions = vm::importStatementTransactions,
                                        initialSharedImageUris = pendingSharedImageUris.value,
                                        onConsumeSharedImages = { pendingSharedImageUris.value = emptyList() }
                                    )
                                }
                                composable(LedgeKitRoute.Hub2027.route) {
                                    Hub2027Screen(
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                                composable(LedgeKitRoute.Memories.route) {
                                    MemoriesScreen(
                                        onBack = { navController.popBackStack() }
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
                                    onUpdateSmart = vm::updateTransactionSmart,
                                    onDeleteTx = vm::deleteTransaction,
                                    onAddCategory = vm::addCategory,
                                    onUpdateCategory = vm::updateCategory
                                )
                            }
                        }

                        if (showAskLedgeKit) {
                            AskLedgeKitSheet(
                                state = state,
                                onDismiss = { showAskLedgeKit = false }
                            )
                        }

                        pendingIncomingSplitGroup?.let { incomingGroup ->
                            LedgeKitModalDialog(
                                onDismissRequest = { pendingIncomingSplitGroup = null },
                                title = { Text("Import Shared Split?") },
                                text = {
                                    Text(
                                        "Import \"${incomingGroup.name}\" (${incomingGroup.members.size} members, " +
                                            "${incomingGroup.expenses.size} expenses)? If a local group with the same ID " +
                                            "already exists, it will be updated."
                                    )
                                },
                                confirmButton = {
                                    Button(
                                        onClick = {
                                            pendingIncomingSplitGroup = null
                                            lifecycleScope.launch {
                                                com.ledgekit.app.data.SplitBillsStore.upsertGroupSuspend(context, incomingGroup)
                                                deepLinkedSplitGroupId = incomingGroup.id
                                                navigateToOverlay(LedgeKitRoute.Splits)
                                                Toast.makeText(context, "Opened shared split: ${incomingGroup.name}", Toast.LENGTH_LONG).show()
                                            }
                                        },
                                        colors = ledgeKitPrimaryButtonColors(),
                                        shape = LedgeKitButtonShape
                                    ) { Text("Import") }
                                },
                                dismissButton = {
                                    TextButton(onClick = { pendingIncomingSplitGroup = null }, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("Cancel") }
                                }
                            )
                        }

                        if (state.biometricLockEnabled && !isUnlocked) {
                            FingerprintLockScreen(
                                errorMessage = lockError,
                                onUnlockClick = {
                                    lockError = null
                                    launchBiometricPrompt(
                                        onSuccess = {
                                            lockError = null
                                            isUnlocked = true
                                        },
                                        onError = { msg -> lockError = msg }
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }

}
