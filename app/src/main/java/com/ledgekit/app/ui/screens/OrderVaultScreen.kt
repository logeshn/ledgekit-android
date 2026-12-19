package com.ledgekit.app.ui.screens

import com.ledgekit.app.BuildConfig
import com.ledgekit.app.ui.theme.D3Colors
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import com.ledgekit.app.ui.components.TactileCircularProgressRing
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.components.d3SpringPress
import com.ledgekit.app.ui.theme.D3SpringPreset
import com.ledgekit.app.ui.theme.D3Springs
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.components.D3SpringProgressBar
import android.content.Context
import android.widget.Toast
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ledgekit.app.accessibility.SwiggyCaptureController
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.OrderVaultStore
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.data.VaultOrder
import com.ledgekit.app.data.VaultPlatform
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.ui.text.style.TextAlign
import com.ledgekit.app.data.FeatureFlagsStore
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
    var fullSyncMode by remember { mutableStateOf(false) }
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
    var lastAutoMergedKey by remember { mutableStateOf("") }
    val actionRequiredKey = remember(actionRequiredOrders) {
        actionRequiredOrders.joinToString(",") { OrderVaultStore.canonicalOrderId(it.id).ifBlank { it.id } }
    }
    LaunchedEffect(actionRequiredKey) {
        if (actionRequiredOrders.isNotEmpty() && actionRequiredKey != lastAutoMergedKey) {
            lastAutoMergedKey = actionRequiredKey
            onAutoReconcileOldRecords(actionRequiredOrders) { updated, _ ->
                if (updated > 0) {
                    Toast.makeText(
                        context,
                        "Auto-merged notes into $updated existing expenses",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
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
        webViewRef?.evaluateJavascript(buildFetchAllJs(selectedPlatform, extractKnownPlatformOrderIds(selectedPlatform, orders), fullSyncMode), null)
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
                    wv.evaluateJavascript(buildFetchAllJs(platform, extractKnownPlatformOrderIds(platform, orders), fullSyncMode), null)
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
                    swiggyAccountStatementUrl(selectedPlatform)?.let { statementUrl ->
                        item {
                            SwiggyStatementChip(
                                label = "${selectedPlatform.label} Statement",
                                onClick = {
                                    desktopMode = false
                                    webViewRef?.let { wv ->
                                        wv.evaluateJavascript("window.__ovStop = true;", null)
                                        wv.settings.userAgentString = MOBILE_CHROME_UA
                                        wv.loadUrl(statementUrl)
                                    }
                                    lastCapturedMsg = "Opened ${selectedPlatform.label} Account Statement"
                                }
                            )
                        }
                    }
                    if (BuildConfig.ENABLE_SWIGGY_ACCESSIBILITY) {
                        item {
                            SwiggyAppCaptureChip(
                                active = swiggyCaptureState.isCapturing,
                                capturedThisSession = swiggyCaptureState.capturedThisSession,
                                onClick = { showSwiggyAppCaptureDialog = true }
                            )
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
                        },
                        isIncrementalFetch = !fullSyncMode
                    )
                    // Floating Fetch Action Pills: Fetch current app OR Fetch All Apps at once
                    OrderVaultFloatingFetchActions(
                        selectedPlatform = selectedPlatform,
                        isFetchingAll = isFetchingAll,
                        isFetchingAllApps = isFetchingAllApps,
                        multiAppCurrentIndex = multiAppCurrentIndex,
                        multiAppTotalCount = multiAppTotalCount,
                        onStartSingleAppFetch = { startSingleAppFetch() },
                        onStartAllAppsFetch = { startAllAppsFetch() },
                        onStopFetching = { reason -> stopAllFetching(reason) },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 12.dp, bottom = 12.dp)
                    )
                    }
                }

                // Tactile Floating Control Dock (Extracted to OrderVaultFloatingControlDock.kt)
                OrderVaultFloatingControlDock(
                    lastCapturedMsg = lastCapturedMsg,
                    autoSyncEnabled = autoSyncEnabled,
                    desktopMode = desktopMode,
                    fullSyncMode = fullSyncMode,
                    onToggleFullSyncMode = { fullSyncMode = !fullSyncMode },
                    onToggleAutoSync = {
                        autoSyncEnabled = !autoSyncEnabled
                        OrderVaultStore.setAutoSyncEnabled(context, autoSyncEnabled)
                    },
                    onGoBack = { webViewRef?.goBack() },
                    onGoForward = { webViewRef?.goForward() },
                    onReload = { webViewRef?.reload() },
                    onOpenLoginPage = {
                        webViewRef?.let { wv ->
                            val useDesktop = shouldUseDesktopUa(selectedPlatform)
                            desktopMode = useDesktop
                            wv.settings.userAgentString = if (useDesktop) DESKTOP_CHROME_UA else MOBILE_CHROME_UA
                            wv.loadUrl(selectedPlatform.loginUrl)
                        }
                        lastCapturedMsg = "Opened ${selectedPlatform.label} sign-in page"
                    },
                    onSwitchAccount = { switchAccountForCurrentPlatform() },
                    onToggleDesktopMode = {
                        desktopMode = !desktopMode
                        webViewRef?.let { wv ->
                            wv.settings.userAgentString = if (desktopMode) DESKTOP_CHROME_UA else MOBILE_CHROME_UA
                            wv.reload()
                        }
                        lastCapturedMsg = if (desktopMode) "Desktop site mode ON" else "Mobile site mode ON"
                    },
                    onOpenOrdersPage = {
                        webViewRef?.let { wv ->
                            val useDesktop = shouldUseDesktopUa(selectedPlatform)
                            desktopMode = useDesktop
                            wv.settings.userAgentString = if (useDesktop) DESKTOP_CHROME_UA else MOBILE_CHROME_UA
                            wv.loadUrl(initialVaultUrl(selectedPlatform))
                        }
                        lastCapturedMsg = "Opened ${selectedPlatform.label} orders page"
                    }
                )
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

            // ================= LAYER 2: ANALYZE & DOWNLOAD (Extracted to OrderVaultAnalyzeLayer.kt) =================
            if (subTab == 1) {
                OrderVaultAnalyzeLayer(
                    context = context,
                    orders = orders,
                    actionRequiredOrders = actionRequiredOrders,
                    existingTransactions = existingTransactions,
                    wallets = wallets,
                    expenseCategories = expenseCategories,
                    analyzeMode = analyzeMode,
                    onAnalyzeModeChange = { analyzeMode = it },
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
                    onShowActionRequired = { showActionRequiredSheet = true },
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

    OrderVaultDialogsHost(
        context = context,
        orders = orders,
        actionRequiredOrders = actionRequiredOrders,
        existingTransactions = existingTransactions,
        wallets = wallets,
        categories = categories,
        expenseCategories = expenseCategories,
        showSyncControlsDialog = showSyncControlsDialog,
        onDismissSyncControls = { showSyncControlsDialog = false },
        autoSyncEnabled = autoSyncEnabled,
        onAutoSyncChange = { autoSyncEnabled = it },
        syncStartDateMillis = syncStartDateMillis,
        onSyncStartDateChange = { syncStartDateMillis = it },
        includeAllOlder = includeAllOlder,
        onIncludeAllOlderChange = { includeAllOlder = it },
        syncWalletId = syncWalletId,
        onSyncWalletChange = { syncWalletId = it },
        smartCategoryEnabled = smartCategoryEnabled,
        onSmartCategoryChange = { smartCategoryEnabled = it },
        syncCategoryId = syncCategoryId,
        onSyncCategoryChange = { syncCategoryId = it },
        onResetSyncStatus = {
            OrderVaultStore.clearSyncedIds(context)
            syncedIds = emptySet()
            selectedOrderIds = emptySet()
            lastCapturedMsg = "Sync status reset • You can now re-sync orders"
        },
        showConfirmRemoveSynced = showConfirmRemoveSynced,
        onDismissConfirmRemoveSynced = { showConfirmRemoveSynced = false },
        onConfirmRemoveSynced = {
            onRemoveAllSyncedData()
            syncedIds = emptySet()
            selectedOrderIds = emptySet()
        },
        showConfirmClearVault = showConfirmClearVault,
        onDismissConfirmClearVault = { showConfirmClearVault = false },
        showConfirmRepairSynced = showConfirmRepairSynced,
        onDismissConfirmRepairSynced = { showConfirmRepairSynced = false },
        onRepairSyncedData = onRepairSyncedData,
        showActionRequiredSheet = showActionRequiredSheet,
        onDismissActionRequiredSheet = { showActionRequiredSheet = false },
        onAutoReconcileOldRecords = onAutoReconcileOldRecords,
        onMergeOrdersIntoTx = onMergeOrdersIntoTx,
        onMergeOrderIntoTx = onMergeOrderIntoTx,
        onImportToLedger = onImportToLedger,
        onDismissedOrderIdsChange = { dismissedOrderIds = it },
        showSwiggyAppCaptureDialog = showSwiggyAppCaptureDialog,
        onDismissSwiggyAppCaptureDialog = { showSwiggyAppCaptureDialog = false },
        vaultScope = vaultScope
    )
}
