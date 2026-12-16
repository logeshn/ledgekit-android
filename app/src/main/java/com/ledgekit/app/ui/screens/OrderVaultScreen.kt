package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.theme.D3Colors
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import com.ledgekit.app.ui.components.TactileCircularProgressRing
import com.ledgekit.app.ui.components.TactileFloatingPillBadge
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.components.d3SpringPress
import com.ledgekit.app.ui.theme.D3SpringPreset
import com.ledgekit.app.ui.theme.D3Springs
import com.ledgekit.app.ui.theme.LedgeKitDesign

import com.ledgekit.app.ui.components.D3SpringProgressBar

import android.annotation.SuppressLint
import android.app.DatePickerDialog
import android.app.Dialog
import android.content.Context
import android.graphics.Bitmap
import android.os.Message
import android.view.ViewGroup
import android.widget.Toast
import android.webkit.GeolocationPermissions
import android.webkit.WebResourceRequest
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.ledgekit.app.accessibility.SwiggyCaptureController
import com.ledgekit.app.data.AppLogger
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.OrderVaultStore
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.data.VaultMergeResult
import com.ledgekit.app.data.VaultOrder
import com.ledgekit.app.data.VaultPlatform
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.components.formatDateWithYear
import com.ledgekit.app.ui.components.formatShortDate
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.ui.text.style.TextAlign
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.FeatureFlagsStore
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Date
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderVaultScreen(
    wallets: List<WalletEntity> = emptyList(),
    categories: List<CategoryEntity> = emptyList(),
    existingTransactions: List<TransactionEntity> = emptyList(),
    defaultWalletId: Long? = null,
    onBack: () -> Unit,
    onDownloadCsv: (String) -> Unit,
    onDownloadJson: (String) -> Unit,
    onImportToLedger: (List<VaultOrder>, Long?, Long?, Boolean) -> Unit,
    onRepairSyncedData: () -> Unit = {},
    onRemoveAllSyncedData: () -> Unit = {},
    onMergeOrderIntoTx: (VaultOrder, TransactionEntity, (String) -> Unit) -> Unit = { _, _, _ -> },
    onMergeOrdersIntoTx: (List<VaultOrder>, TransactionEntity, (String) -> Unit) -> Unit = { vos, tx, onDone ->
        vos.firstOrNull()?.let { onMergeOrderIntoTx(it, tx, onDone) }
    },
    onAutoReconcileOldRecords: (List<VaultOrder>, (Int, Int) -> Unit) -> Unit = { _, _ -> },
    onPurgeFailedOrderIds: (Set<String>) -> Unit = {}
) {
    val context = LocalContext.current
    var selectedPlatformName by rememberSaveable { mutableStateOf(VaultPlatform.ZOMATO.name) }
    val selectedPlatform = remember(selectedPlatformName) {
        VaultPlatform.entries.firstOrNull { it.name == selectedPlatformName } ?: VaultPlatform.ZOMATO
    }
    var subTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Capture, 1 = Analyze
    // Orders now come from Room via a cold Flow (P0-3). Replace any direct
    // mutations of `orders` with writes through OrderVaultStore; the Flow
    // emits the new list automatically.
    val orders by OrderVaultStore.observeOrders(context)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    var sessionCapturedNew by remember { mutableIntStateOf(0) }
    var isFetchingAll by remember { mutableStateOf(false) }
    var isFetchingAllApps by remember { mutableStateOf(false) }
    var multiAppCurrentIndex by remember { mutableIntStateOf(0) }
    var multiAppTotalCount by remember { mutableIntStateOf(VaultPlatform.entries.size) }
    var multiAppJob by remember { mutableStateOf<Job?>(null) }
    val pendingPageLoadRef = remember { java.util.concurrent.atomic.AtomicReference<CompletableDeferred<String>?>(null) }
    val pendingSyncDoneRef = remember { java.util.concurrent.atomic.AtomicReference<CompletableDeferred<String>?>(null) }
    var autoSyncEnabled by remember { mutableStateOf(OrderVaultStore.isAutoSyncEnabled(context)) }
    var syncedIds by remember { mutableStateOf(OrderVaultStore.getSyncedOrderIds(context)) }
    val expenseCategories = remember(categories) { categories.filter { !it.isIncome } }
    var syncWalletId by remember(wallets, defaultWalletId) {
        val validIds = wallets.map { it.id }.toSet()
        val stored = OrderVaultStore.getSyncWalletId(context)?.takeIf { it in validIds }
        mutableStateOf(
            stored
                ?: defaultWalletId?.takeIf { it in validIds }
                ?: wallets.firstOrNull()?.id
        )
    }
    var syncCategoryId by remember(expenseCategories) {
        val validCatIds = expenseCategories.map { it.id }.toSet()
        val stored = OrderVaultStore.getSyncCategoryId(context)?.takeIf { it in validCatIds }
        mutableStateOf(
            stored
                ?: expenseCategories.firstOrNull { it.name.equals("Food", ignoreCase = true) }?.id
                ?: expenseCategories.firstOrNull()?.id
        )
    }
    LaunchedEffect(wallets, expenseCategories, existingTransactions) {
        syncedIds = OrderVaultStore.getSyncedOrderIds(context)
        val validWalletIds = wallets.map { it.id }.toSet()
        if (syncWalletId !in validWalletIds) {
            syncWalletId = OrderVaultStore.getSyncWalletId(context)?.takeIf { it in validWalletIds }
                ?: defaultWalletId?.takeIf { it in validWalletIds }
                ?: wallets.firstOrNull()?.id
        }
        val validCatIds = expenseCategories.map { it.id }.toSet()
        if (syncCategoryId !in validCatIds) {
            syncCategoryId = OrderVaultStore.getSyncCategoryId(context)?.takeIf { it in validCatIds }
                ?: expenseCategories.firstOrNull { it.name.equals("Food", ignoreCase = true) }?.id
                ?: expenseCategories.firstOrNull()?.id
        }
    }
    var smartCategoryEnabled by remember { mutableStateOf(OrderVaultStore.isSmartCategoryEnabled(context)) }
    var syncStartDateMillis by remember { mutableLongStateOf(OrderVaultStore.getSyncStartDateMillis(context)) }
    var includeAllOlder by remember { mutableStateOf(OrderVaultStore.isIncludeAllOlder(context)) }
    var showSyncControlsDialog by remember { mutableStateOf(false) }
    var showConfirmRemoveSynced by remember { mutableStateOf(false) }
    var showConfirmClearVault by remember { mutableStateOf(false) }
    var showConfirmRepairSynced by remember { mutableStateOf(false) }
    val vaultScope = rememberCoroutineScope()
    var selectedOrderIds by remember { mutableStateOf(setOf<String>()) }

    fun isOrderInSyncRange(o: VaultOrder): Boolean = o.hasValidDate && (includeAllOlder || o.dateMillis >= syncStartDateMillis)
    val ledgerSourceIdSet = remember(existingTransactions) {
        existingTransactions.flatMap { OrderVaultStore.parseSourceOrderIds(it.sourceOrderId) }.toSet()
    }
    val ledgerMatcher = remember(existingTransactions) { OrderVaultStore.LedgerMatcher(existingTransactions) }
    fun isOrderMissingFromLedger(o: VaultOrder): Boolean {
        val canonId = OrderVaultStore.canonicalOrderId(o.id)
        if (canonId.isNotBlank() && canonId in ledgerSourceIdSet) return false
        return !ledgerMatcher.existsInLedger(o)
    }
    var dismissedOrderIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    LaunchedEffect(context) {
        dismissedOrderIds = withContext(Dispatchers.IO) {
            OrderVaultStore.loadDismissedOrderIds(context)
        }
    }
    var showActionRequiredSheet by remember { mutableStateOf(false) }
    val actionRequiredOrders = remember(orders, existingTransactions, dismissedOrderIds) {
        orders.filter { o ->
            !OrderVaultStore.isOrderCancelledOrFailed(o) &&
                OrderVaultStore.canonicalOrderId(o.id) !in dismissedOrderIds &&
                isOrderMissingFromLedger(o)
        }
    }
    var pageProgress by remember { mutableIntStateOf(100) }
    var desktopMode by rememberSaveable { mutableStateOf(true) }
    var lastCapturedMsg by remember { mutableStateOf("Ready • Tap Fetch App or Fetch All Apps") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var showSwiggyAppCaptureDialog by remember { mutableStateOf(false) }
    val swiggyCaptureState by SwiggyCaptureController.state.collectAsStateWithLifecycle()
    var showVaultGuideOverlay by remember { mutableStateOf(false) }
    LaunchedEffect(context) {
        showVaultGuideOverlay = withContext(Dispatchers.IO) {
            !context.getSharedPreferences("order_vault_prefs", Context.MODE_PRIVATE)
                .getBoolean("seen_vault_guide", false)
        }
    }
    var showFetchDoneAnalyzeHint by remember { mutableStateOf(false) }
    var wasSwiggyCapturing by remember { mutableStateOf(false) }
    LaunchedEffect(swiggyCaptureState.isCapturing, swiggyCaptureState.capturedThisSession) {
        if (wasSwiggyCapturing && !swiggyCaptureState.isCapturing && swiggyCaptureState.capturedThisSession > 0 && subTab == 0) {
            showFetchDoneAnalyzeHint = true
        }
        wasSwiggyCapturing = swiggyCaptureState.isCapturing
    }
    val highlightAnalyze = showVaultGuideOverlay || (showFetchDoneAnalyzeHint && subTab == 0)
    val guidePulseTransition = rememberInfiniteTransition(label = "analyzeGuidePulse")
    val analyzeGlowAlpha by guidePulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750),
            repeatMode = RepeatMode.Reverse
        ),
        label = "analyzeGlowAlpha"
    )
    fun dismissVaultGuide() {
        showVaultGuideOverlay = false
        vaultScope.launch(Dispatchers.IO) {
            context.getSharedPreferences("order_vault_prefs", Context.MODE_PRIVATE)
                .edit().putBoolean("seen_vault_guide", true).apply()
        }
    }

    // Analyze tab filters + sort
    var analyzeMode by rememberSaveable { mutableIntStateOf(1) } // 0 = Orders & Sync, 1 = Rich Insights
    var showOrdersSyncWalkthrough by remember { mutableStateOf(false) }
    fun dismissOrdersSyncWalkthrough() {
        showOrdersSyncWalkthrough = false
        vaultScope.launch(Dispatchers.IO) {
            context.getSharedPreferences("order_vault_prefs", Context.MODE_PRIVATE)
                .edit().putBoolean("seen_orders_sync_walkthrough", true).apply()
        }
    }
    LaunchedEffect(subTab, analyzeMode) {
        if (subTab == 1 && analyzeMode == 0) {
            val seen = withContext(Dispatchers.IO) {
                context.getSharedPreferences("order_vault_prefs", Context.MODE_PRIVATE)
                    .getBoolean("seen_orders_sync_walkthrough", false)
            }
            if (!seen) showOrdersSyncWalkthrough = true
        }
    }

    fun stopAllFetching(reason: String = "Sync stopped") {
        multiAppJob?.cancel()
        multiAppJob = null
        isFetchingAll = false
        isFetchingAllApps = false
        pendingPageLoadRef.getAndSet(null)?.complete("stopped")
        pendingSyncDoneRef.getAndSet(null)?.complete("stopped")
        webViewRef?.evaluateJavascript("window.__ovStop = true;", null)
        lastCapturedMsg = "$reason • ${orders.size} total"
    }

    fun startSingleAppFetch() {
        multiAppJob?.cancel()
        multiAppJob = null
        isFetchingAllApps = false
        isFetchingAll = true
        sessionCapturedNew = 0
        lastCapturedMsg = "Fetching ${selectedPlatform.label}... (Total: ${orders.size})"
        webViewRef?.evaluateJavascript(buildFetchAllJs(selectedPlatform), null)
    }

    DisposableEffect(Unit) {
        onDispose {
            multiAppJob?.cancel()
            multiAppJob = null
            pendingPageLoadRef.getAndSet(null)?.complete("disposed")
            pendingSyncDoneRef.getAndSet(null)?.complete("disposed")
            webViewRef?.evaluateJavascript("window.__ovStop = true;", null)
        }
    }

    fun startAllAppsFetch() {
        val wv = webViewRef ?: return
        multiAppJob?.cancel()
        isFetchingAll = true
        isFetchingAllApps = true
        sessionCapturedNew = 0
        val queue = listOf(selectedPlatform) + VaultPlatform.entries.filter { it != selectedPlatform }
        multiAppTotalCount = queue.size
        multiAppCurrentIndex = 1
        multiAppJob = vaultScope.launch {
            var completedNormally = false
            try {
                for ((idx, platform) in queue.withIndex()) {
                    if (!isFetchingAllApps) break
                    multiAppCurrentIndex = idx + 1
                    val needNavigate = idx > 0 || selectedPlatform != platform
                    if (needNavigate) {
                        selectedPlatformName = platform.name
                        val useDesktop = shouldUseDesktopUa(platform)
                        desktopMode = useDesktop
                        val pageDeferred = CompletableDeferred<String>()
                        pendingPageLoadRef.set(pageDeferred)
                        lastCapturedMsg = "Opening ${platform.label} (${idx + 1}/${queue.size})..."
                        wv.evaluateJavascript("window.__ovStop = true;", null)
                        wv.settings.userAgentString = if (useDesktop) DESKTOP_CHROME_UA else MOBILE_CHROME_UA
                        wv.loadUrl(initialVaultUrl(platform))
                        withTimeoutOrNull(12_000L) { pageDeferred.await() }
                        pendingPageLoadRef.set(null)
                        if (!isFetchingAllApps) break
                        delay(800L)
                    } else if (pageProgress < 100) {
                        val pageDeferred = CompletableDeferred<String>()
                        pendingPageLoadRef.set(pageDeferred)
                        lastCapturedMsg = "Waiting for ${platform.label} to finish loading..."
                        withTimeoutOrNull(6_000L) { pageDeferred.await() }
                        pendingPageLoadRef.set(null)
                        if (!isFetchingAllApps) break
                    }
                    if (!isFetchingAllApps) break
                    lastCapturedMsg = "Fetching ${platform.label} (${idx + 1}/${queue.size})..."
                    val syncDeferred = CompletableDeferred<String>()
                    pendingSyncDoneRef.set(syncDeferred)
                    wv.evaluateJavascript(buildFetchAllJs(platform), null)
                    withTimeoutOrNull(25_000L) { syncDeferred.await() }
                    pendingSyncDoneRef.set(null)
                    if (!isFetchingAllApps) break
                    delay(400L)
                }
                completedNormally = isFetchingAllApps
            } finally {
                val wasRunning = isFetchingAllApps
                isFetchingAllApps = false
                isFetchingAll = false
                if (wasRunning && completedNormally) {
                    lastCapturedMsg = "All ${queue.size} apps checked (+$sessionCapturedNew new) • ${orders.size} total"
                    if (subTab == 0 && (orders.isNotEmpty() || sessionCapturedNew > 0)) {
                        showFetchDoneAnalyzeHint = true
                    }
                }
                pendingPageLoadRef.set(null)
                pendingSyncDoneRef.set(null)
                multiAppJob = null
            }
        }
    }

    // Helper: per-platform WebView session wipe (cookies, WebStorage, IndexedDB for current platform only)
    fun switchAccountForCurrentPlatform() {
        multiAppJob?.cancel()
        multiAppJob = null
        isFetchingAll = false
        isFetchingAllApps = false
        val targetPlatform = selectedPlatform
        val wv = webViewRef
        wv?.stopLoading()
        wv?.evaluateJavascript(
            "window.__ovStop = true; try { localStorage.clear(); sessionStorage.clear(); if (window.caches) { caches.keys().then(ks => ks.forEach(k => caches.delete(k))); } if (indexedDB && indexedDB.databases) { indexedDB.databases().then(dbs => dbs.forEach(d => d.name && indexedDB.deleteDatabase(d.name))); } } catch(e) {}",
            null
        )
        wv?.clearCache(true)
        wv?.clearFormData()
        wv?.clearHistory()
        wv?.tag = 0L

        clearPlatformWebSession(targetPlatform) {
            wv?.postDelayed({
                val useDesktop = shouldUseDesktopUa(targetPlatform)
                desktopMode = useDesktop
                wv.settings.userAgentString = if (useDesktop) DESKTOP_CHROME_UA else MOBILE_CHROME_UA
                wv.settings.cacheMode = WebSettings.LOAD_NO_CACHE
                wv.loadUrl(targetPlatform.loginUrl)
                wv.postDelayed({ wv.settings.cacheMode = WebSettings.LOAD_DEFAULT }, 3000L)
            }, 250L)
        }
        lastCapturedMsg = "Cleared session for ${targetPlatform.label} only • Sign in to next account (other apps kept)"
    }

    // Smart Back button: navigate back inside WebView before exiting OrderVault
    BackHandler {
        if (subTab == 1) {
            subTab = 0
        } else if (webViewRef?.canGoBack() == true) {
            webViewRef?.goBack()
        } else {
            onBack()
        }
    }

    Scaffold(
        containerColor = D3Colors.DarkBgApp,
        topBar = {
            Column(modifier = Modifier.background(D3Colors.DarkBgWindow)) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = D3Colors.DarkBgWindow),
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = D3Colors.DarkTextPrimary)
                        }
                    },
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "OrderVault",
                                color = D3Colors.DarkTextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = if (isFetchingAll) Color(0xFF10B981).copy(alpha = 0.25f) else D3Colors.SignalPrimary.copy(alpha = 0.22f)
                            ) {
                                Text(
                                    text = if (sessionCapturedNew > 0 && isFetchingAll) "${orders.size} (+$sessionCapturedNew)" else "${orders.size}",
                                    color = if (isFetchingAll) LedgeKitDesign.colors.textSuccess else LedgeKitDesign.colors.textInfo,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                if (subTab == 1 && analyzeMode == 0) {
                                    showOrdersSyncWalkthrough = !showOrdersSyncWalkthrough
                                } else {
                                    showVaultGuideOverlay = !showVaultGuideOverlay
                                }
                            },
                            modifier = Modifier.size(30.dp)
                        ) {
                            val isGuideActive = if (subTab == 1 && analyzeMode == 0) showOrdersSyncWalkthrough else showVaultGuideOverlay
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = if (subTab == 1 && analyzeMode == 0) "Orders & Sync walkthrough" else "How OrderVault works",
                                tint = if (isGuideActive) LedgeKitDesign.colors.textSuccess else LedgeKitDesign.colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        val ovCs = LedgeKitDesign.colors
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = ovCs.surfacePrimary,
                            border = BorderStroke(
                                width = if (highlightAnalyze) 1.4.dp else 1.dp,
                                color = if (highlightAnalyze) LedgeKitDesign.colors.textSuccess.copy(alpha = analyzeGlowAlpha) else ovCs.borderPrimary
                            ),
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            Row(modifier = Modifier.padding(3.dp)) {
                                listOf("Capture" to 0, "Analyze" to 1).forEach { (lbl, idx) ->
                                    val isSel = subTab == idx
                                    val isAnalyzeSpotlight = idx == 1 && highlightAnalyze && !isSel
                                    val activePillBg = if (ovCs.isDark) Color(0xFF1E3A5F) else Color(0xFFDCEBFF)
                                    val activePillText = if (ovCs.isDark) Color(0xFF93C5FD) else Color(0xFF1D4ED8)
                                    val tabBg by animateColorAsState(
                                        targetValue = when {
                                            isSel -> activePillBg
                                            isAnalyzeSpotlight -> Color(0xFF10B981).copy(alpha = 0.25f + 0.35f * analyzeGlowAlpha)
                                            else -> Color.Transparent
                                        },
                                        animationSpec = D3Springs.spec(D3SpringPreset.FADE),
                                        label = "ovSubTabBg_$idx"
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = tabBg,
                                        border = if (isAnalyzeSpotlight) {
                                            BorderStroke(1.2.dp, Color(0xFF34D399).copy(alpha = analyzeGlowAlpha))
                                        } else null,
                                        modifier = Modifier.d3SpringPress(pressedScale = 0.95f) {
                                            subTab = idx
                                            if (idx == 1) {
                                                showFetchDoneAnalyzeHint = false
                                                dismissVaultGuide()
                                            }
                                        }
                                    ) {
                                        Text(
                                            text = lbl,
                                            color = when {
                                                isSel -> activePillText
                                                isAnalyzeSpotlight -> Color(0xFF10B981)
                                                else -> ovCs.textSecondary
                                            },
                                            fontSize = 11.sp,
                                            fontWeight = if (isSel || isAnalyzeSpotlight) FontWeight.Bold else FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                )
                if (subTab == 0 && pageProgress in 1..99) {
                    D3SpringProgressBar(
                        progress = pageProgress / 100f,
                        color = Color(selectedPlatform.accentHex),
                        trackColor = D3Colors.DarkBgElevated,
                        height = 3.dp
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(D3Colors.DarkBgApp)
        ) {
            // ================= LAYER 1: CAPTURE (WEBVIEW STAYS MOUNTED SO IT NEVER REFRESHES!) =================
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(if (subTab == 0) 1f else 0f)
                    .alpha(if (subTab == 0) 1f else 0f)
            ) {
                // Tactile Platform Selector Row (Light/Dark aware floating pills with live platform counts)
                val fetchCs = LedgeKitDesign.colors
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(fetchCs.surfacePrimary)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(VaultPlatform.entries) { platform ->
                        val isSel = selectedPlatform == platform
                        val brandColor = Color(platform.accentHex)
                        val platformCount = remember(orders, platform) {
                            orders.count { o ->
                                when (platform) {
                                    VaultPlatform.INSTAMART -> o.platform.contains("Instamart", ignoreCase = true)
                                    VaultPlatform.SWIGGY -> o.platform.equals("Swiggy", ignoreCase = true)
                                    else -> o.platform.startsWith(platform.label, ignoreCase = true)
                                }
                            }
                        }
                        val chipBg by animateColorAsState(
                            targetValue = if (isSel) brandColor.copy(alpha = if (fetchCs.isDark) 0.24f else 0.14f) else fetchCs.surfaceSecondary,
                            animationSpec = D3Springs.spec(D3SpringPreset.FADE),
                            label = "platBg_${platform.name}"
                        )
                        val chipBorder by animateColorAsState(
                            targetValue = if (isSel) brandColor else fetchCs.borderPrimary,
                            animationSpec = D3Springs.spec(D3SpringPreset.FADE),
                            label = "platBorder_${platform.name}"
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = chipBg,
                            border = BorderStroke(if (isSel) 1.3.dp else 1.dp, chipBorder),
                            modifier = Modifier.d3SpringPress(pressedScale = 0.95f) {
                                multiAppJob?.cancel()
                                multiAppJob = null
                                isFetchingAll = false
                                isFetchingAllApps = false
                                selectedPlatformName = platform.name
                                val useDesktop = shouldUseDesktopUa(platform)
                                desktopMode = useDesktop
                                webViewRef?.let { wv ->
                                    wv.evaluateJavascript("window.__ovStop = true;", null)
                                    wv.settings.userAgentString = if (useDesktop) DESKTOP_CHROME_UA else MOBILE_CHROME_UA
                                    wv.loadUrl(initialVaultUrl(platform))
                                }
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(brandColor))
                                Text(
                                    text = platform.label,
                                    color = if (isSel) fetchCs.textPrimary else fetchCs.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                )
                                if (platformCount > 0) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (isSel) brandColor.copy(alpha = 0.22f) else fetchCs.surfacePrimary
                                    ) {
                                        Text(
                                            text = "$platformCount",
                                            color = if (isSel) fetchCs.textPrimary else fetchCs.textTertiary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item {
                        val active = swiggyCaptureState.isCapturing
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) Color(0xFF10B981).copy(alpha = 0.18f) else Color(0xFFFC8019).copy(alpha = 0.12f),
                            border = BorderStroke(1.2.dp, if (active) Color(0xFF10B981) else Color(0xFFFC8019)),
                            modifier = Modifier.d3SpringPress(pressedScale = 0.95f) { showSwiggyAppCaptureDialog = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    Icons.Default.PhoneAndroid,
                                    contentDescription = "Swiggy App Capture",
                                    tint = if (active) Color(0xFF10B981) else Color(0xFFFC8019),
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (active) "Swiggy App • ${swiggyCaptureState.capturedThisSession}" else "Swiggy App",
                                    color = fetchCs.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Live Capture Telemetry HUD (smooth spring reveal during WebView fetch or Swiggy App capture)
                AnimatedVisibility(
                    visible = isFetchingAll || swiggyCaptureState.isCapturing,
                    enter = expandVertically(D3Springs.spec(D3SpringPreset.SETTLE)) + fadeIn(D3Springs.spec(D3SpringPreset.FADE)),
                    exit = shrinkVertically(D3Springs.spec(D3SpringPreset.FOLLOW)) + fadeOut(D3Springs.spec(D3SpringPreset.FADE))
                ) {
                    val isAppCap = swiggyCaptureState.isCapturing
                    val hudInk = TactileVelocityTokens.skyHeroInk()
                    val hudMuted = TactileVelocityTokens.skyHeroMutedInk()
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, TactileVelocityTokens.skyHeroBorder()),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(TactileVelocityTokens.skyHeroBrush())
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            TactileCircularProgressRing(
                                progress = when {
                                    isAppCap -> (swiggyCaptureState.capturedThisSession.coerceAtLeast(1) % 20) / 20f
                                    isFetchingAllApps -> (multiAppCurrentIndex.toFloat() / multiAppTotalCount.coerceAtLeast(1).toFloat()).coerceIn(0.12f, 1f)
                                    else -> (pageProgress / 100f).coerceIn(0.15f, 1f)
                                },
                                size = 42.dp,
                                strokeWidth = 4.dp,
                                activeColor = if (isAppCap) Color(0xFF10B981) else TactileVelocityTokens.royalBlueCta,
                                trackColor = TactileVelocityTokens.limeMeterTrack(),
                                labelColor = hudInk,
                                labelOverride = if (isAppCap) "+${swiggyCaptureState.newlyAddedThisSession}" else "+$sessionCapturedNew"
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF10B981).copy(alpha = analyzeGlowAlpha))
                                    )
                                    Text(
                                        text = when {
                                            isAppCap -> "LIVE SWIGGY APP CAPTURE"
                                            isFetchingAllApps -> "ALL APPS ($multiAppCurrentIndex/$multiAppTotalCount) • ${selectedPlatform.label.uppercase()}"
                                            else -> "FETCHING ${selectedPlatform.label.uppercase()}"
                                        },
                                        color = hudMuted,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = if (isAppCap) swiggyCaptureState.statusMessage else lastCapturedMsg,
                                    color = hudInk,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color(0xFFEF4444),
                                modifier = Modifier.d3SpringPress(pressedScale = 0.94f) {
                                    if (isAppCap) {
                                        SwiggyCaptureController.stopCapture("Stopped by user")
                                    } else {
                                        stopAllFetching("Sync stopped")
                                    }
                                }
                            ) {
                                Text(
                                    text = "Stop",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                // Full-height WebView (guarded by OrderVault Live Capture Kill Switch)
                val webCaptureEnabled = remember(context) { FeatureFlagsStore.isOrderVaultWebCaptureEnabled(context) }
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    if (!webCaptureEnabled) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudOff,
                                contentDescription = "Live capture paused",
                                tint = Color(0xFFF59E0B),
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = "Live WebView Capture Paused",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "OrderVault is running in Offline Archive Mode. Your saved orders, insights, and CSV/JSON imports remain fully available. Re-enable Live WebView Capture anytime in More → Feature Modules.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                    OrderVaultWebView(
                        platform = selectedPlatform,
                        onWebViewCreated = { webViewRef = it },
                        onProgressChanged = { pageProgress = it },
                        onOrdersCaptured = { incoming, mergeRes ->
                            if (mergeRes.newlyAddedCount > 0) sessionCapturedNew += mergeRes.newlyAddedCount
                            val newTotal = mergeRes.allOrders.size
                            val eligibleForLedger = incoming.filter { o ->
                                !OrderVaultStore.isOrderCancelledOrFailed(o) && isOrderInSyncRange(o) && isOrderMissingFromLedger(o)
                            }
                            if (autoSyncEnabled && eligibleForLedger.isNotEmpty()) {
                                onImportToLedger(
                                    eligibleForLedger,
                                    syncWalletId,
                                    if (smartCategoryEnabled) null else syncCategoryId,
                                    true
                                )
                                syncedIds = OrderVaultStore.getSyncedOrderIds(context)
                                lastCapturedMsg = "Captured +${mergeRes.newlyAddedCount} new • Syncing ${eligibleForLedger.size} to ledger • Total: $newTotal"
                            } else {
                                lastCapturedMsg = "Captured ${incoming.size} (+${mergeRes.newlyAddedCount} new, ${mergeRes.updatedCount} updated) • Total: $newTotal"
                            }
                        },
                        onPurgeFailedOrderIds = onPurgeFailedOrderIds,
                        onSyncStatus = { status ->
                            lastCapturedMsg = "$status • Total: ${orders.size}"
                        },
                        onSyncFinished = { msg ->
                            if (isFetchingAllApps) {
                                pendingSyncDoneRef.getAndSet(null)?.complete(msg)
                            } else {
                                isFetchingAll = false
                                lastCapturedMsg = "$msg • ${orders.size} total"
                                if (subTab == 0 && (orders.isNotEmpty() || sessionCapturedNew > 0)) {
                                    showFetchDoneAnalyzeHint = true
                                }
                            }
                        },
                        onPageLoaded = { loadedUrl ->
                            if (isFetchingAllApps && isPlatformUrlMatch(selectedPlatform, loadedUrl)) {
                                pendingPageLoadRef.getAndSet(null)?.complete(loadedUrl)
                            }
                        }
                    )
                    // Floating Fetch Action Pills: Fetch current app OR Fetch All Apps at once
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 12.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!isFetchingAllApps) {
                            val isSingleRunning = isFetchingAll
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isSingleRunning) Color(0xFFEF4444) else fetchCs.surfacePrimary,
                                border = BorderStroke(
                                    1.2.dp,
                                    if (isSingleRunning) Color(0xFFEF4444) else Color(selectedPlatform.accentHex)
                                ),
                                shadowElevation = 6.dp,
                                modifier = Modifier.d3SpringPress(pressedScale = 0.94f) {
                                    if (isSingleRunning) stopAllFetching("Stopped ${selectedPlatform.label}") else startSingleAppFetch()
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (isSingleRunning) {
                                        Icon(
                                            imageVector = Icons.Default.Stop,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(Color(selectedPlatform.accentHex))
                                        )
                                    }
                                    Text(
                                        text = if (isSingleRunning) "Stop" else "Fetch ${selectedPlatform.label}",
                                        color = if (isSingleRunning) Color.White else fetchCs.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isFetchingAllApps) Color(0xFFEF4444) else TactileVelocityTokens.royalBlueCta,
                            shadowElevation = 8.dp,
                            modifier = Modifier.d3SpringPress(pressedScale = 0.94f) {
                                if (isFetchingAllApps) stopAllFetching("Stopped All Apps sync") else startAllAppsFetch()
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (isFetchingAllApps) Icons.Default.Stop else Icons.Default.CloudDownload,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (isFetchingAllApps) "Stop ($multiAppCurrentIndex/$multiAppTotalCount)" else "Fetch All Apps",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                    }
                }

                // Tactile Floating Control Dock (Browser nav + Login Page + Auto-Sync + Fetch All)
                Surface(
                    shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                    color = fetchCs.surfacePrimary,
                    border = BorderStroke(1.dp, fetchCs.borderPrimary),
                    shadowElevation = 6.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize(D3Springs.spec(D3SpringPreset.SETTLE))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = lastCapturedMsg,
                                color = fetchCs.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (autoSyncEnabled) TactileVelocityTokens.pastelGreenBg() else fetchCs.surfaceSecondary,
                                border = BorderStroke(1.dp, if (autoSyncEnabled) Color(0xFF10B981).copy(alpha = 0.5f) else fetchCs.borderPrimary),
                                modifier = Modifier.d3SpringPress(pressedScale = 0.94f) {
                                    autoSyncEnabled = !autoSyncEnabled
                                    OrderVaultStore.setAutoSyncEnabled(context, autoSyncEnabled)
                                }
                            ) {
                                Text(
                                    text = if (autoSyncEnabled) "Auto-Sync ON" else "Auto-Sync OFF",
                                    color = if (autoSyncEnabled) TactileVelocityTokens.pastelGreenText() else fetchCs.textSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = CircleShape,
                                    color = fetchCs.surfaceSecondary,
                                    modifier = Modifier.size(34.dp).d3SpringPress(pressedScale = 0.92f) { webViewRef?.goBack() }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = fetchCs.textPrimary, modifier = Modifier.size(16.dp))
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = fetchCs.surfaceSecondary,
                                    modifier = Modifier.size(34.dp).d3SpringPress(pressedScale = 0.92f) { webViewRef?.goForward() }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Forward", tint = fetchCs.textPrimary, modifier = Modifier.size(16.dp))
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = fetchCs.surfaceSecondary,
                                    modifier = Modifier.size(34.dp).d3SpringPress(pressedScale = 0.92f) { webViewRef?.reload() }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.Refresh, contentDescription = "Reload", tint = fetchCs.textPrimary, modifier = Modifier.size(16.dp))
                                    }
                                }
                                // Quick Login Page button
                                Surface(
                                    shape = CircleShape,
                                    color = TactileVelocityTokens.pastelBlueBg(),
                                    modifier = Modifier.size(34.dp).d3SpringPress(pressedScale = 0.92f) {
                                        webViewRef?.let { wv ->
                                            val useDesktop = shouldUseDesktopUa(selectedPlatform)
                                            desktopMode = useDesktop
                                            wv.settings.userAgentString = if (useDesktop) DESKTOP_CHROME_UA else MOBILE_CHROME_UA
                                            wv.loadUrl(selectedPlatform.loginUrl)
                                        }
                                        lastCapturedMsg = "Opened ${selectedPlatform.label} sign-in page"
                                    }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.AutoMirrored.Filled.Login, contentDescription = "Login Page", tint = TactileVelocityTokens.pastelBlueText(), modifier = Modifier.size(16.dp))
                                    }
                                }
                                // Switch Account button
                                Surface(
                                    shape = CircleShape,
                                    color = fetchCs.surfaceSecondary,
                                    modifier = Modifier.size(34.dp).d3SpringPress(pressedScale = 0.92f) { switchAccountForCurrentPlatform() }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.SwapHoriz, contentDescription = "Switch Account", tint = fetchCs.textPrimary, modifier = Modifier.size(16.dp))
                                    }
                                }
                                // Desktop / Mobile Mode toggle
                                Surface(
                                    shape = CircleShape,
                                    color = if (desktopMode) TactileVelocityTokens.pastelGreenBg() else fetchCs.surfaceSecondary,
                                    modifier = Modifier.size(34.dp).d3SpringPress(pressedScale = 0.92f) {
                                        desktopMode = !desktopMode
                                        webViewRef?.let { wv ->
                                            wv.settings.userAgentString = if (desktopMode) DESKTOP_CHROME_UA else MOBILE_CHROME_UA
                                            wv.reload()
                                        }
                                        lastCapturedMsg = if (desktopMode) "Desktop site mode ON" else "Mobile site mode ON"
                                    }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (desktopMode) Icons.Default.DesktopWindows else Icons.Default.PhoneAndroid,
                                            contentDescription = "Toggle Desktop Site",
                                            tint = if (desktopMode) TactileVelocityTokens.pastelGreenText() else fetchCs.textSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = fetchCs.surfaceSecondary,
                                border = BorderStroke(1.dp, fetchCs.borderPrimary),
                                modifier = Modifier.d3SpringPress(pressedScale = 0.94f) {
                                    webViewRef?.let { wv ->
                                        val useDesktop = shouldUseDesktopUa(selectedPlatform)
                                        desktopMode = useDesktop
                                        wv.settings.userAgentString = if (useDesktop) DESKTOP_CHROME_UA else MOBILE_CHROME_UA
                                        wv.loadUrl(initialVaultUrl(selectedPlatform))
                                    }
                                    lastCapturedMsg = "Opened ${selectedPlatform.label} orders page"
                                }
                            ) {
                                Text(
                                    text = "Orders Page",
                                    color = fetchCs.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }
            }

            // ================= GUIDED OVERLAY & ANALYZE POINTER COACHMARK =================
            if (showVaultGuideOverlay) {
                OrderVaultGuideOverlay(
                    orderCount = orders.size,
                    onDismiss = { dismissVaultGuide() },
                    onOpenAnalyze = {
                        dismissVaultGuide()
                        showFetchDoneAnalyzeHint = false
                        subTab = 1
                    }
                )
            } else if (showFetchDoneAnalyzeHint && subTab == 0) {
                AnalyzeReadyCoachmark(
                    orderCount = orders.size,
                    newCount = sessionCapturedNew.coerceAtLeast(swiggyCaptureState.capturedThisSession),
                    onDismiss = { showFetchDoneAnalyzeHint = false },
                    onOpenAnalyze = {
                        showFetchDoneAnalyzeHint = false
                        subTab = 1
                    }
                )
            }
            if (showOrdersSyncWalkthrough && subTab == 1 && analyzeMode == 0) {
                OrdersSyncWalkthroughOverlay(
                    onDismiss = { dismissOrdersSyncWalkthrough() }
                )
            }

            // ================= LAYER 2: ANALYZE & DOWNLOAD =================
            if (subTab == 1) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(2f)
                        .background(D3Colors.DarkBgApp)
                ) {
                    // Sub-switcher: Tactile Dark-Ink Segmented Pill Bar
                    val ovSubCs = LedgeKitDesign.colors
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = ovSubCs.surfacePrimary,
                        border = BorderStroke(1.dp, ovSubCs.borderPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val activeSubBg = if (ovSubCs.isDark) Color(0xFF1E3A5F) else Color(0xFFDCEBFF)
                            val activeSubText = if (ovSubCs.isDark) Color(0xFF93C5FD) else Color(0xFF1D4ED8)
                            listOf("Rich Insights" to 1, "Orders & Sync (${orders.size})" to 0).forEach { (lbl, idx) ->
                                val isSel = analyzeMode == idx
                                val pillBg by animateColorAsState(
                                    targetValue = if (isSel) activeSubBg else Color.Transparent,
                                    animationSpec = D3Springs.spec(D3SpringPreset.FADE),
                                    label = "ovAnalyzeModeBg_$idx"
                                )
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = pillBg,
                                    modifier = Modifier.weight(1f).d3SpringPress(pressedScale = 0.96f) { analyzeMode = idx }
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                                        Text(
                                            text = lbl,
                                            color = if (isSel) activeSubText else ovSubCs.textSecondary,
                                            fontSize = 12.sp,
                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }


                    if (actionRequiredOrders.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth().clickable { showActionRequiredSheet = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Action Required: ${actionRequiredOrders.size} unmatched orders",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    fontSize = 13.sp
                                )
                                Text(
                                    "Review →",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }

                    if (analyzeMode == 1) {
                        OrderVaultInsightsView(
                            orders = orders,
                            modifier = Modifier.weight(1f),
                            onExportCsv = onDownloadCsv,
                            onExportJson = onDownloadJson
                        )
                    } else {
                        OrderVaultOrdersAndSyncPanel(
                            context = context,
                            orders = orders,
                            existingTransactions = existingTransactions,
                            wallets = wallets,
                            expenseCategories = expenseCategories,
                            syncWalletId = syncWalletId,
                            syncCategoryId = syncCategoryId,
                            smartCategoryEnabled = smartCategoryEnabled,
                            syncStartDateMillis = syncStartDateMillis,
                            includeAllOlder = includeAllOlder,
                            autoSyncEnabled = autoSyncEnabled,
                            syncedIds = syncedIds,
                            onSyncedIdsChange = { syncedIds = it },
                            selectedOrderIds = selectedOrderIds,
                            onSelectedOrderIdsChange = { selectedOrderIds = it },
                            isOrderMissingFromLedger = { isOrderMissingFromLedger(it) },
                            isOrderInSyncRange = { isOrderInSyncRange(it) },
                            onImportToLedger = onImportToLedger,
                            onAutoReconcileOldRecords = onAutoReconcileOldRecords,
                            onRepairSyncedData = onRepairSyncedData,
                            onShowSyncControls = { showSyncControlsDialog = true },
                            onShowOrdersSyncWalkthrough = { showOrdersSyncWalkthrough = true },
                            onShowConfirmRepairSynced = { showConfirmRepairSynced = true },
                            onShowConfirmRemoveSynced = { showConfirmRemoveSynced = true },
                            onShowConfirmClearVault = { showConfirmClearVault = true },
                            onDownloadCsv = onDownloadCsv,
                            onDownloadJson = onDownloadJson,
                            vaultScope = vaultScope
                        )
                    }
                }
            }
        }
    }

    if (showSyncControlsDialog) {
        OrderVaultSyncControlsDialog(
            context = context,
            autoSyncEnabled = autoSyncEnabled,
            onAutoSyncChange = { autoSyncEnabled = it },
            syncStartDateMillis = syncStartDateMillis,
            onSyncStartDateChange = { syncStartDateMillis = it },
            includeAllOlder = includeAllOlder,
            onIncludeAllOlderChange = { includeAllOlder = it },
            wallets = wallets,
            syncWalletId = syncWalletId,
            onSyncWalletChange = { syncWalletId = it },
            smartCategoryEnabled = smartCategoryEnabled,
            onSmartCategoryChange = { smartCategoryEnabled = it },
            expenseCategories = expenseCategories,
            syncCategoryId = syncCategoryId,
            onSyncCategoryChange = { syncCategoryId = it },
            onResetSyncStatus = {
                OrderVaultStore.clearSyncedIds(context)
                syncedIds = emptySet()
                selectedOrderIds = emptySet()
                lastCapturedMsg = "Sync status reset • You can now re-sync orders"
            },
            onDismiss = { showSyncControlsDialog = false }
        )
    }

    if (showConfirmRemoveSynced) {
        OrderVaultConfirmRemoveSyncedDialog(
            onConfirm = {
                onRemoveAllSyncedData()
                syncedIds = emptySet()
                selectedOrderIds = emptySet()
            },
            onDismiss = { showConfirmRemoveSynced = false }
        )
    }

    if (showConfirmClearVault) {
        OrderVaultConfirmClearVaultDialog(
            onConfirm = {
                vaultScope.launch(Dispatchers.IO) {
                    OrderVaultStore.clearOrdersSuspend(context)
                }
            },
            onDismiss = { showConfirmClearVault = false }
        )
    }

    if (showConfirmRepairSynced) {
        val syncedCount = existingTransactions.count { !it.sourceOrderId.isNullOrBlank() }
        OrderVaultConfirmRepairSyncedDialog(
            syncedCount = syncedCount,
            onConfirm = onRepairSyncedData,
            onDismiss = { showConfirmRepairSynced = false }
        )
    }

    if (showActionRequiredSheet) {
        OrderVaultActionRequiredSheet(
            actionRequiredOrders = actionRequiredOrders,
            orders = orders,
            existingTransactions = existingTransactions,
            categories = categories,
            syncWalletId = syncWalletId,
            syncCategoryId = syncCategoryId,
            smartCategoryEnabled = smartCategoryEnabled,
            onDismiss = { showActionRequiredSheet = false },
            onAutoReconcileOldRecords = onAutoReconcileOldRecords,
            onMergeOrdersIntoTx = onMergeOrdersIntoTx,
            onMergeOrderIntoTx = onMergeOrderIntoTx,
            onImportToLedger = onImportToLedger,
            onDismissOrder = { orderId ->
                vaultScope.launch {
                    val updated = withContext(Dispatchers.IO) {
                        OrderVaultStore.dismissOrder(context, orderId)
                        OrderVaultStore.loadDismissedOrderIds(context)
                    }
                    dismissedOrderIds = updated
                }
            }
        )
    }

    if (showSwiggyAppCaptureDialog) {
        SwiggyAppCaptureDialog(
            onDismiss = { showSwiggyAppCaptureDialog = false }
        )
    }
}
