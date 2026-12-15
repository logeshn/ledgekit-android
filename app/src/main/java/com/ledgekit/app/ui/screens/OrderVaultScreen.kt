package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.theme.D3Colors

import com.ledgekit.app.ui.components.D3SpringProgressBar

import android.annotation.SuppressLint
import android.app.DatePickerDialog
import android.app.Dialog
import android.content.Context
import android.graphics.Bitmap
import android.os.Message
import android.view.ViewGroup
import android.widget.Toast
import android.webkit.CookieManager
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    var lastCapturedMsg by remember { mutableStateOf("Ready • Sign in & tap Fetch All") }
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
    var filterPlatform by rememberSaveable { mutableStateOf("ALL") }
    var syncStatusFilter by rememberSaveable { mutableStateOf("ALL") } // ALL, UNSYNCED, SYNCED
    var sortModeName by rememberSaveable { mutableStateOf(VaultSortMode.DATE_DESC.name) }
    val sortMode = remember(sortModeName) {
        VaultSortMode.entries.firstOrNull { it.name == sortModeName } ?: VaultSortMode.DATE_DESC
    }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    // Helper: full WebView session wipe (cookies, WebStorage, IndexedDB, cache, history) for clean multi-account login
    fun switchAccountForCurrentPlatform() {
        isFetchingAll = false
        val wv = webViewRef
        wv?.stopLoading()
        wv?.evaluateJavascript(
            "window.__ovStop = true; try { localStorage.clear(); sessionStorage.clear(); if (window.caches) { caches.keys().then(ks => ks.forEach(k => caches.delete(k))); } if (indexedDB && indexedDB.databases) { indexedDB.databases().then(dbs => dbs.forEach(d => d.name && indexedDB.deleteDatabase(d.name))); } } catch(e) {}",
            null
        )
        WebStorage.getInstance().deleteAllData()
        wv?.clearCache(true)
        wv?.clearFormData()
        wv?.clearHistory()
        wv?.tag = 0L

        val cm = CookieManager.getInstance()
        cm.removeSessionCookies(null)
        cm.removeAllCookies {
            cm.flush()
            wv?.postDelayed({
                val useDesktop = shouldUseDesktopUa(selectedPlatform)
                desktopMode = useDesktop
                wv.settings.userAgentString = if (useDesktop) DESKTOP_CHROME_UA else MOBILE_CHROME_UA
                wv.settings.cacheMode = WebSettings.LOAD_NO_CACHE
                wv.loadUrl(selectedPlatform.loginUrl)
                wv.postDelayed({ wv.settings.cacheMode = WebSettings.LOAD_DEFAULT }, 3000L)
            }, 250L)
        }
        lastCapturedMsg = "Cleared session for ${selectedPlatform.label} • Sign in to next account (saved orders kept)"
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
                                    color = if (isFetchingAll) Color(0xFF34D399) else Color(0xFFA5B4FC),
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
                                tint = if (isGuideActive) Color(0xFF34D399) else Color(0xFF94A3B8),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = D3Colors.DarkBgApp,
                            border = BorderStroke(
                                width = if (highlightAnalyze) 1.4.dp else 0.8.dp,
                                color = if (highlightAnalyze) Color(0xFF34D399).copy(alpha = analyzeGlowAlpha) else D3Colors.DarkBorderStrong
                            ),
                            modifier = Modifier.padding(end = 8.dp)
                        ) {
                            Row(modifier = Modifier.padding(2.dp)) {
                                listOf("Capture" to 0, "Analyze" to 1).forEach { (lbl, idx) ->
                                    val isSel = subTab == idx
                                    val isAnalyzeSpotlight = idx == 1 && highlightAnalyze && !isSel
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = when {
                                            isSel -> D3Colors.SignalPrimary
                                            isAnalyzeSpotlight -> Color(0xFF10B981).copy(alpha = 0.25f + 0.35f * analyzeGlowAlpha)
                                            else -> Color.Transparent
                                        },
                                        border = if (isAnalyzeSpotlight) {
                                            BorderStroke(1.2.dp, Color(0xFF34D399).copy(alpha = analyzeGlowAlpha))
                                        } else null,
                                        modifier = Modifier.clickable {
                                            subTab = idx
                                            if (idx == 1) {
                                                showFetchDoneAnalyzeHint = false
                                                dismissVaultGuide()
                                            }
                                        }
                                    ) {
                                        Text(
                                            text = lbl,
                                            color = if (isSel || isAnalyzeSpotlight) Color.White else Color(0xFF94A3B8),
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
                // Sleek Platform Selector Row (all 4 platforms visible cleanly without clipping)
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(D3Colors.DarkBgWindow)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    items(VaultPlatform.entries) { platform ->
                        val isSel = selectedPlatform == platform
                        val brandColor = Color(platform.accentHex)
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = if (isSel) brandColor.copy(alpha = 0.2f) else D3Colors.DarkBgCard,
                            border = BorderStroke(1.dp, if (isSel) brandColor else D3Colors.DarkBorderSubtle),
                            modifier = Modifier.clickable {
                                isFetchingAll = false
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
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(brandColor))
                                Text(
                                    text = platform.label,
                                    color = if (isSel) Color.White else Color(0xFF94A3B8),
                                    fontSize = 12.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                    item {
                        val active = swiggyCaptureState.isCapturing
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = if (active) Color(0xFF10B981).copy(alpha = 0.22f) else Color(0xFFFC8019).copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, if (active) Color(0xFF10B981) else Color(0xFFFC8019)),
                            modifier = Modifier.clickable { showSwiggyAppCaptureDialog = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    Icons.Default.PhoneAndroid,
                                    contentDescription = "Swiggy App Capture",
                                    tint = if (active) Color(0xFF34D399) else Color(0xFFFC8019),
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (active) "Swiggy App • ${swiggyCaptureState.capturedThisSession}" else "Swiggy App",
                                    color = D3Colors.DarkTextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                if (swiggyCaptureState.isCapturing) {
                    Surface(
                        color = D3Colors.DarkBgElevated,
                        border = BorderStroke(0.8.dp, Color(0xFF10B981)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = swiggyCaptureState.statusMessage,
                                color = Color(0xFF6EE7B7),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Stop",
                                color = Color(0xFFFCA5A5),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clickable { SwiggyCaptureController.stopCapture("Stopped by user") }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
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
                            isFetchingAll = false
                            lastCapturedMsg = "$msg • ${orders.size} total"
                            if (subTab == 0 && (orders.isNotEmpty() || sessionCapturedNew > 0)) {
                                showFetchDoneAnalyzeHint = true
                            }
                        }
                    )
                    }
                }

                // Compact Bottom Control Dock (Browser nav + Login Page + Auto-Sync + Fetch All)
                Surface(
                    color = D3Colors.DarkBgWindow,
                    border = BorderStroke(0.6.dp, D3Colors.DarkBorderStrong),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = lastCapturedMsg,
                                color = Color(0xFFA5B4FC),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = if (autoSyncEnabled) Color(0xFF10B981).copy(alpha = 0.18f) else D3Colors.DarkBgElevated,
                                border = BorderStroke(0.8.dp, if (autoSyncEnabled) Color(0xFF10B981) else D3Colors.DarkBorderStrong),
                                modifier = Modifier.clickable {
                                    autoSyncEnabled = !autoSyncEnabled
                                    OrderVaultStore.setAutoSyncEnabled(context, autoSyncEnabled)
                                }
                            ) {
                                Text(
                                    text = if (autoSyncEnabled) "Auto-Sync: ON" else "Auto-Sync: OFF",
                                    color = if (autoSyncEnabled) Color(0xFF34D399) else Color(0xFF94A3B8),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { webViewRef?.goBack() }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color(0xFFCBD5E1), modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { webViewRef?.goForward() }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Forward", tint = Color(0xFFCBD5E1), modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { webViewRef?.reload() }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Default.Refresh, contentDescription = "Reload", tint = Color(0xFFCBD5E1), modifier = Modifier.size(18.dp))
                                }
                                // Quick Login Page button (opens https://www.zomato.com/login for Zomato)
                                IconButton(
                                    onClick = {
                                        webViewRef?.let { wv ->
                                            val useDesktop = shouldUseDesktopUa(selectedPlatform)
                                            desktopMode = useDesktop
                                            wv.settings.userAgentString = if (useDesktop) DESKTOP_CHROME_UA else MOBILE_CHROME_UA
                                            wv.loadUrl(selectedPlatform.loginUrl)
                                        }
                                        lastCapturedMsg = "Opened ${selectedPlatform.label} sign-in page"
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Login, contentDescription = "Login Page", tint = D3Colors.SignalBright, modifier = Modifier.size(18.dp))
                                }
                                // Switch Account button (clears session cookies & opens login while keeping saved orders)
                                IconButton(
                                    onClick = { switchAccountForCurrentPlatform() },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Default.SwapHoriz, contentDescription = "Switch Account", tint = Color(0xFFA5B4FC), modifier = Modifier.size(18.dp))
                                }
                                // Desktop / Mobile Mode toggle (fixes broken mobile web login modals)
                                IconButton(
                                    onClick = {
                                        desktopMode = !desktopMode
                                        webViewRef?.let { wv ->
                                            wv.settings.userAgentString = if (desktopMode) DESKTOP_CHROME_UA else MOBILE_CHROME_UA
                                            wv.reload()
                                        }
                                        lastCapturedMsg = if (desktopMode) "Desktop site mode ON" else "Mobile site mode ON"
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = if (desktopMode) Icons.Default.DesktopWindows else Icons.Default.PhoneAndroid,
                                        contentDescription = "Toggle Desktop Site",
                                        tint = if (desktopMode) Color(0xFF34D399) else Color(0xFFCBD5E1),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    if (isFetchingAll) {
                                        isFetchingAll = false
                                        webViewRef?.evaluateJavascript("window.__ovStop = true;", null)
                                    } else {
                                        isFetchingAll = true
                                        sessionCapturedNew = 0
                                        lastCapturedMsg = "Syncing ${selectedPlatform.label}... (Total: ${orders.size})"
                                        webViewRef?.evaluateJavascript(buildFetchAllJs(selectedPlatform), null)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isFetchingAll) Color(0xFFEF4444) else D3Colors.SignalPrimary
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(
                                    imageVector = if (isFetchingAll) Icons.Default.Stop else Icons.Default.CloudDownload,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isFetchingAll) "Stop Sync" else "Fetch All Orders",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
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
                    // Sub-switcher: Rich Insights vs Orders & Sync
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(D3Colors.DarkBgWindow)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("Rich Insights" to 1, "Orders & Sync (${orders.size})" to 0).forEach { (lbl, idx) ->
                            val isSel = analyzeMode == idx
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSel) D3Colors.SignalPrimary else D3Colors.DarkBgCard,
                                border = BorderStroke(1.dp, if (isSel) D3Colors.SignalBright else D3Colors.DarkBorderSubtle),
                                modifier = Modifier.weight(1f).clickable { analyzeMode = idx }
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                                    Text(
                                        text = lbl,
                                        color = if (isSel) Color.White else Color(0xFF94A3B8),
                                        fontSize = 12.sp,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                    )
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
                val filteredOrders = remember(orders, filterPlatform, syncStatusFilter, searchQuery, sortMode, existingTransactions, syncedIds) {
                    val q = searchQuery.trim().lowercase()
                    val filtered = orders.filter { o ->
                        val pOk = when (filterPlatform) {
                            "ALL" -> true
                            "Instamart" -> o.platform.contains("Instamart", ignoreCase = true)
                            "Swiggy" -> o.platform.equals("Swiggy", ignoreCase = true)
                            else -> o.platform.startsWith(filterPlatform, ignoreCase = true)
                        }
                        val sOk = when (syncStatusFilter) {
                            "UNSYNCED" -> isOrderMissingFromLedger(o)
                            "SYNCED" -> !isOrderMissingFromLedger(o)
                            else -> true
                        }
                        val qOk = q.isEmpty() || Money.relaxedSearchMatches(q, o.platform, o.restaurant, o.itemsSummary, o.district)
                        pOk && sOk && qOk
                    }
                    when (sortMode) {
                        VaultSortMode.DATE_DESC -> filtered.sortedByDescending { it.dateMillis }
                        VaultSortMode.DATE_ASC -> filtered.sortedBy { it.dateMillis }
                        VaultSortMode.AMOUNT_DESC -> filtered.sortedByDescending { it.amount }
                        VaultSortMode.AMOUNT_ASC -> filtered.sortedBy { it.amount }
                    }
                }
                val totalSpend = remember(filteredOrders) { Money.fromPaise(filteredOrders.sumOf { Money.toPaise(it.amount) }) }
                val avgOrder = if (filteredOrders.isNotEmpty()) totalSpend / filteredOrders.size else 0.0
                val byPlatform = remember(orders) {
                    orders.groupBy { it.platform }
                        .map { (p, list) -> Triple(p, list.size, Money.fromPaise(list.sumOf { Money.toPaise(it.amount) })) }
                        .sortedByDescending { it.third }
                }
                val pendingUnsynced = remember(orders, syncedIds) { orders.filter { it.id !in syncedIds } }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(2f)
                        .background(D3Colors.DarkBgApp),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        val activeWalletLabel = wallets.firstOrNull { it.id == syncWalletId }?.name ?: "Default Wallet"
                        val activeCatLabel = if (smartCategoryEnabled) "Smart Auto-Category" else (expenseCategories.firstOrNull { it.id == syncCategoryId }?.name ?: "Food")
                        val filteredUnsynced = filteredOrders.filter { o ->
                            !OrderVaultStore.isOrderCancelledOrFailed(o) && isOrderInSyncRange(o) && isOrderMissingFromLedger(o)
                        }
                        val chosenOrders = if (selectedOrderIds.isNotEmpty()) {
                            orders.filter { it.id in selectedOrderIds && isOrderMissingFromLedger(it) }
                        } else {
                            filteredUnsynced
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            // Sync Controls Summary Card
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = D3Colors.DarkBgCard,
                                border = BorderStroke(0.8.dp, Color(0xFF2B3245)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "Sync Target: $activeWalletLabel • $activeCatLabel",
                                            color = D3Colors.DarkTextPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = (if (includeAllOlder) "From: All older data" else "From: ${DateTimeFormatters.formatDayMonthYear(syncStartDateMillis)}") +
                                                if (autoSyncEnabled) " • Auto-Sync ON" else " • Manual",
                                            color = Color(0xFF94A3B8),
                                            fontSize = 11.sp
                                        )
                                    }
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedButton(
                                            onClick = { showOrdersSyncWalkthrough = true },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            border = BorderStroke(0.9.dp, Color(0xFF34D399).copy(alpha = 0.6f)),
                                            modifier = Modifier.height(32.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Info,
                                                contentDescription = "Button Guide",
                                                tint = Color(0xFF34D399),
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text("Guide", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF6EE7B7))
                                        }
                                        FilledTonalButton(
                                            onClick = { showSyncControlsDialog = true },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier.height(32.dp)
                                        ) {
                                            Icon(Icons.Default.Tune, contentDescription = "Sync Controls", modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Controls", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            // Primary Sync Button (syncs selected orders, or all unsynced in current filter)
                            val olderExcludedCount = filteredOrders.count { o ->
                                !OrderVaultStore.isOrderCancelledOrFailed(o) && !isOrderInSyncRange(o) && isOrderMissingFromLedger(o)
                            }
                            Button(
                                onClick = {
                                    if (chosenOrders.isNotEmpty()) {
                                        selectedOrderIds = selectedOrderIds - chosenOrders.map { it.id }.toSet()
                                        onImportToLedger(chosenOrders, syncWalletId, if (smartCategoryEnabled) null else syncCategoryId, false)
                                        syncedIds = OrderVaultStore.getSyncedOrderIds(context)
                                    }
                                },
                                enabled = chosenOrders.isNotEmpty(),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(44.dp)
                            ) {
                                Icon(
                                    imageVector = if (chosenOrders.isEmpty()) Icons.Default.CheckCircle else Icons.Default.Sync,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = when {
                                        selectedOrderIds.isNotEmpty() && chosenOrders.isNotEmpty() ->
                                            "Sync Selected (${chosenOrders.size}) to $activeWalletLabel"
                                        chosenOrders.isNotEmpty() ->
                                            "Sync ${chosenOrders.size} New to $activeWalletLabel"
                                        olderExcludedCount > 0 ->
                                            "Synced in Date Range ($olderExcludedCount older in Controls)"
                                        else -> "All Visible Orders Synced"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // One-tap Repair & Clean Re-sync buttons for already synced ledger data
                            val syncedInLedgerCount = remember(existingTransactions) {
                                existingTransactions.count { OrderVaultStore.isOrderVaultSyncedTx(it) }
                            }

                            // One-click insert for all unsynced OrderVault records from the last 2 years
                            val twoYearsCutoffMillis = remember {
                                Calendar.getInstance().apply { add(Calendar.YEAR, -2) }.timeInMillis
                            }
                            val unsyncedLast2Years = remember(filteredOrders, existingTransactions, twoYearsCutoffMillis) {
                                filteredOrders.filter { o ->
                                    !OrderVaultStore.isOrderCancelledOrFailed(o) &&
                                        o.hasValidDate &&
                                        o.dateMillis >= twoYearsCutoffMillis &&
                                        isOrderMissingFromLedger(o)
                                }
                            }
                            FilledTonalButton(
                                onClick = {
                                    if (unsyncedLast2Years.isNotEmpty()) {
                                        selectedOrderIds = selectedOrderIds - unsyncedLast2Years.map { it.id }.toSet()
                                        onImportToLedger(
                                            unsyncedLast2Years,
                                            syncWalletId,
                                            if (smartCategoryEnabled) null else syncCategoryId,
                                            false
                                        )
                                        syncedIds = OrderVaultStore.getSyncedOrderIds(context)
                                    }
                                },
                                enabled = unsyncedLast2Years.isNotEmpty(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(40.dp)
                            ) {
                                Icon(
                                    imageVector = if (unsyncedLast2Years.isEmpty()) Icons.Default.CheckCircle else Icons.Default.CloudDownload,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (unsyncedLast2Years.isNotEmpty()) {
                                        "Insert Last 2 Years (${unsyncedLast2Years.size}) to $activeWalletLabel"
                                    } else {
                                        "Last 2 Years Already Synced"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // One-click Fix & Insert for data OLDER than 2 years (< twoYearsCutoffMillis)
                            val unsyncedOlderThan2Years = remember(filteredOrders, existingTransactions, twoYearsCutoffMillis) {
                                filteredOrders.filter { o ->
                                    !OrderVaultStore.isOrderCancelledOrFailed(o) &&
                                        o.hasValidDate &&
                                        o.dateMillis < twoYearsCutoffMillis &&
                                        isOrderMissingFromLedger(o)
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(
                                    onClick = {
                                        if (unsyncedOlderThan2Years.isNotEmpty()) {
                                            onAutoReconcileOldRecords(unsyncedOlderThan2Years) { updated, remaining ->
                                                syncedIds = OrderVaultStore.getSyncedOrderIds(context)
                                                onRepairSyncedData()
                                                Toast.makeText(
                                                    context,
                                                    "Fixed & matched $updated records older than 2 years. $remaining still unmatched.",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                        }
                                    },
                                    enabled = unsyncedOlderThan2Years.isNotEmpty(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = D3Colors.DarkBgElevated,
                                        contentColor = Color(0xFF38BDF8)
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(1f).height(40.dp)
                                ) {
                                    Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = if (unsyncedOlderThan2Years.isNotEmpty()) {
                                            "Fix 2+ Yr Old (${unsyncedOlderThan2Years.size})"
                                        } else {
                                            "2+ Yr Old Matched"
                                        },
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                FilledTonalButton(
                                    onClick = {
                                        if (unsyncedOlderThan2Years.isNotEmpty()) {
                                            selectedOrderIds = selectedOrderIds - unsyncedOlderThan2Years.map { it.id }.toSet()
                                            onImportToLedger(
                                                unsyncedOlderThan2Years,
                                                syncWalletId,
                                                if (smartCategoryEnabled) null else syncCategoryId,
                                                false
                                            )
                                            syncedIds = OrderVaultStore.getSyncedOrderIds(context)
                                        }
                                    },
                                    enabled = unsyncedOlderThan2Years.isNotEmpty(),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.weight(1f).height(40.dp)
                                ) {
                                    Icon(
                                        imageVector = if (unsyncedOlderThan2Years.isEmpty()) Icons.Default.CheckCircle else Icons.Default.CloudDownload,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = if (unsyncedOlderThan2Years.isNotEmpty()) {
                                            "Insert 2+ Yr Old (${unsyncedOlderThan2Years.size})"
                                        } else {
                                            "2+ Yr Old Synced"
                                        },
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }


                            if (syncedInLedgerCount > 0) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilledTonalButton(
                                        onClick = {
                                            showConfirmRepairSynced = true
                                            syncedIds = emptySet()
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1f).height(38.dp)
                                    ) {
                                        Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("Fix Synced ($syncedInLedgerCount)", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = { showConfirmRemoveSynced = true },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.weight(1f).height(38.dp)
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFFF6B6B), modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("Undo Synced", fontSize = 11.sp, color = Color(0xFFFF6B6B), fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                }
                            }

                            // Selection helper row (Select All / Clear) when there are unsynced orders
                            if (filteredUnsynced.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (selectedOrderIds.isEmpty()) "Tap orders below to pick specific ones"
                                        else "${selectedOrderIds.size} selected",
                                        color = Color(0xFF94A3B8),
                                        fontSize = 11.sp
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TextButton(
                                            onClick = { selectedOrderIds = filteredUnsynced.map { it.id }.toSet() },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                            modifier = Modifier.height(26.dp)
                                        ) {
                                            Text("Select All (${filteredUnsynced.size})", fontSize = 11.sp)
                                        }
                                        if (selectedOrderIds.isNotEmpty()) {
                                            TextButton(
                                                onClick = { selectedOrderIds = emptySet() },
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                                modifier = Modifier.height(26.dp)
                                            ) {
                                                Text("Clear", fontSize = 11.sp, color = Color(0xFFFF6B6B))
                                            }
                                        }
                                    }
                                }
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(
                                    onClick = {
                                        val snapshot = filteredOrders.toList()
                                        vaultScope.launch {
                                            val csv = withContext(Dispatchers.IO) { OrderVaultStore.exportCsv(snapshot) }
                                            onDownloadCsv(csv)
                                        }
                                    },
                                    enabled = filteredOrders.isNotEmpty(),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("CSV", fontSize = 12.sp)
                                }
                                FilledTonalButton(
                                    onClick = {
                                        val snapshot = filteredOrders.toList()
                                        vaultScope.launch {
                                            val json = withContext(Dispatchers.IO) { OrderVaultStore.exportJson(snapshot) }
                                            onDownloadJson(json)
                                        }
                                    },
                                    enabled = filteredOrders.isNotEmpty(),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("JSON", fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = { showConfirmClearVault = true },
                                    enabled = orders.isNotEmpty(),
                                    contentPadding = PaddingValues(horizontal = 12.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = "Clear", tint = Color(0xFFFF6B6B), modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = D3Colors.DarkBgCard,
                                border = BorderStroke(0.8.dp, D3Colors.DarkBorderStrong),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text("Total Spend", color = Color(0xFF94A3B8), fontSize = 11.sp)
                                    Text(formatINR(totalSpend), color = Color(0xFFFF6B6B), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                                    Text("${filteredOrders.size} orders", color = Color(0xFF64748B), fontSize = 11.sp)
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = D3Colors.DarkBgCard,
                                border = BorderStroke(0.8.dp, D3Colors.DarkBorderStrong),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text("Avg Order", color = Color(0xFF94A3B8), fontSize = 11.sp)
                                    Text(formatINR(avgOrder), color = D3Colors.SignalBright, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                                    Text("${byPlatform.size} platforms", color = Color(0xFF64748B), fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    if (byPlatform.isNotEmpty()) {
                        item {
                            val grandTot = Money.fromPaise(orders.sumOf { Money.toPaise(it.amount) }).coerceAtLeast(1.0)
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = D3Colors.DarkBgCard,
                                border = BorderStroke(0.8.dp, D3Colors.DarkBorderStrong),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Spend by Platform", color = D3Colors.DarkTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    byPlatform.forEach { (plat, cnt, sum) ->
                                        val frac = (sum / grandTot).toFloat().coerceIn(0.03f, 1f)
                                        val pAccent = Color(
                                            when {
                                                plat.contains("Instamart", ignoreCase = true) -> 0xFFFB923C
                                                else -> VaultPlatform.entries.firstOrNull { plat.startsWith(it.label, ignoreCase = true) }?.accentHex ?: 0xFF6366F1
                                            }
                                        )
                                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("$plat ($cnt)", color = Color(0xFFCBD5E1), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                                Text(formatINR(sum), color = D3Colors.DarkTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            }
                                            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)).background(D3Colors.DarkBorderStrong)) {
                                                Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(pAccent))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Platform Filter Chips + Sort by Ordered Date Chips + Search Bar
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            // Sync Status Filter Pills: All | Unsynced | Synced
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val unsyncedTotal = orders.count { isOrderMissingFromLedger(it) }
                                val syncedTotal = orders.size - unsyncedTotal
                                val syncOpts = listOf(
                                    Triple("ALL", "All (${orders.size})", D3Colors.SignalPrimary),
                                    Triple("UNSYNCED", "Unsynced ($unsyncedTotal)", Color(0xFFF59E0B)),
                                    Triple("SYNCED", "Synced ($syncedTotal)", Color(0xFF10B981))
                                )
                                items(syncOpts) { (key, label, accent) ->
                                    val isSel = syncStatusFilter == key
                                    FilterChip(
                                        selected = isSel,
                                        onClick = { syncStatusFilter = key },
                                        label = {
                                            Text(
                                                label,
                                                fontSize = 11.sp,
                                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = accent.copy(alpha = 0.24f),
                                            selectedLabelColor = Color.White
                                        )
                                    )
                                }
                            }

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val opts = listOf("ALL", "Zomato", "Swiggy", "Instamart", "Zepto", "Blinkit", "Amazon", "Flipkart", "BigBasket")
                                items(opts) { opt ->
                                    FilterChip(
                                        selected = filterPlatform == opt,
                                        onClick = { filterPlatform = opt },
                                        label = { Text(if (opt == "ALL") "All" else opt, fontSize = 12.sp) }
                                    )
                                }
                            }

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(VaultSortMode.entries) { mode ->
                                    FilterChip(
                                        selected = sortMode == mode,
                                        onClick = { sortModeName = mode.name },
                                        label = {
                                            Text(
                                                mode.label,
                                                fontSize = 11.sp,
                                                fontWeight = if (sortMode == mode) FontWeight.Bold else FontWeight.Normal
                                            )
                                        }
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Search restaurant or dish...", fontSize = 13.sp) },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    if (filteredOrders.isEmpty()) {
                        item {
                            Surface(shape = RoundedCornerShape(16.dp), color = D3Colors.DarkBgCard, modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = if (orders.isEmpty()) "No orders captured yet. Switch to 'Capture', sign in once, and tap 'Fetch All Orders'."
                                    else "No orders match your filter.",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(filteredOrders, key = { it.id }) { o ->
                            val isSynced = !isOrderMissingFromLedger(o)
                            val isSelected = o.id in selectedOrderIds
                            val pColor = Color(
                                when {
                                    o.platform.contains("Instamart", ignoreCase = true) -> 0xFFFB923C
                                    else -> VaultPlatform.entries.firstOrNull { o.platform.startsWith(it.label, ignoreCase = true) }?.accentHex ?: 0xFF6366F1
                                }
                            )
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) D3Colors.SignalPrimary.copy(alpha = 0.16f) else D3Colors.DarkBgCard,
                                border = BorderStroke(if (isSelected) 1.2.dp else 0.7.dp, if (isSelected) D3Colors.SignalPrimary else D3Colors.DarkBorderStrong),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !isSynced) {
                                        selectedOrderIds = if (isSelected) selectedOrderIds - o.id else selectedOrderIds + o.id
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    if (!isSynced) {
                                        Checkbox(
                                            checked = isSelected,
                                            onCheckedChange = { checked ->
                                                selectedOrderIds = if (checked) selectedOrderIds + o.id else selectedOrderIds - o.id
                                            },
                                            modifier = Modifier.size(22.dp).padding(end = 8.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(pColor))
                                            Text(
                                                text = o.restaurant,
                                                color = D3Colors.DarkTextPrimary,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = "${o.platform} • " + (if (o.hasValidDate) formatDateWithYear(o.dateMillis) else "Date unknown") + if (isSynced) " • Synced" else "",
                                            color = Color(0xFF94A3B8),
                                            fontSize = 11.sp
                                        )
                                        if (o.itemsSummary.isNotBlank()) {
                                            Text(
                                                text = o.itemsSummary,
                                                color = Color(0xFF64748B),
                                                fontSize = 11.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = formatINR(o.amount),
                                        color = Color(0xFFFF6B6B),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold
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
    }

    if (showSyncControlsDialog) {
        AlertDialog(
            onDismissRequest = { showSyncControlsDialog = false },
            title = { Text("Sync Controls", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Sync New Orders", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("Automatically add newly captured orders to LedgeKit", fontSize = 11.sp, color = Color(0xFF94A3B8))
                        }
                        Switch(
                            checked = autoSyncEnabled,
                            onCheckedChange = { enabled ->
                                autoSyncEnabled = enabled
                                OrderVaultStore.setAutoSyncEnabled(context, enabled)
                            }
                        )
                    }

                    // Sync Start Date + Include All Older Checkbox
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Sync Start Date", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            OutlinedButton(
                                enabled = !includeAllOlder,
                                onClick = {
                                    val cal = Calendar.getInstance().apply { timeInMillis = syncStartDateMillis }
                                    DatePickerDialog(
                                        context,
                                        { _, y, m, d ->
                                            val picked = Calendar.getInstance().apply {
                                                set(y, m, d, 0, 0, 0)
                                                set(Calendar.MILLISECOND, 0)
                                            }.timeInMillis
                                            syncStartDateMillis = picked
                                            OrderVaultStore.setSyncStartDateMillis(context, picked)
                                        },
                                        cal.get(Calendar.YEAR),
                                        cal.get(Calendar.MONTH),
                                        cal.get(Calendar.DAY_OF_MONTH)
                                    ).show()
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text(DateTimeFormatters.formatDayMonthYear(syncStartDateMillis), fontSize = 11.sp)
                            }
                        }

                        if (!includeAllOlder) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val presets = listOf("Today" to 0, "7D" to 7, "30D" to 30, "90D" to 90)
                                items(presets) { (lbl, daysBack) ->
                                    FilterChip(
                                        selected = false,
                                        onClick = {
                                            val c = Calendar.getInstance().apply {
                                                add(Calendar.DAY_OF_YEAR, -daysBack)
                                                set(Calendar.HOUR_OF_DAY, 0)
                                                set(Calendar.MINUTE, 0)
                                                set(Calendar.SECOND, 0)
                                                set(Calendar.MILLISECOND, 0)
                                            }.timeInMillis
                                            syncStartDateMillis = c
                                            OrderVaultStore.setSyncStartDateMillis(context, c)
                                        },
                                        label = { Text(lbl, fontSize = 11.sp) }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    includeAllOlder = !includeAllOlder
                                    OrderVaultStore.setIncludeAllOlder(context, includeAllOlder)
                                },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = includeAllOlder,
                                onCheckedChange = { checked ->
                                    includeAllOlder = checked
                                    OrderVaultStore.setIncludeAllOlder(context, checked)
                                }
                            )
                            Text("Include all older orders (ignore start date)", fontSize = 12.sp)
                        }
                    }

                    if (wallets.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Target Wallet", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(wallets) { w ->
                                    FilterChip(
                                        selected = syncWalletId == w.id,
                                        onClick = {
                                            syncWalletId = w.id
                                            OrderVaultStore.setSyncWalletId(context, w.id)
                                        },
                                        label = { Text(w.name, fontSize = 12.sp) }
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Smart Auto-Category", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Maps Dinner/Lunch/Breakfast, Snacks, Tea & Groceries automatically", fontSize = 11.sp, color = Color(0xFF94A3B8))
                        }
                        Switch(
                            checked = smartCategoryEnabled,
                            onCheckedChange = { enabled ->
                                smartCategoryEnabled = enabled
                                OrderVaultStore.setSmartCategoryEnabled(context, enabled)
                            }
                        )
                    }

                    if (!smartCategoryEnabled && expenseCategories.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Fixed Override Category", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(expenseCategories) { c ->
                                    FilterChip(
                                        selected = syncCategoryId == c.id,
                                        onClick = {
                                            syncCategoryId = c.id
                                            OrderVaultStore.setSyncCategoryId(context, c.id)
                                        },
                                        label = { Text(c.name, fontSize = 12.sp) }
                                    )
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            OrderVaultStore.clearSyncedIds(context)
                            syncedIds = emptySet()
                            selectedOrderIds = emptySet()
                            lastCapturedMsg = "Sync status reset • You can now re-sync orders"
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Reset Sync Status (Allow Re-Sync)", fontSize = 12.sp, color = Color(0xFFFF6B6B))
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showSyncControlsDialog = false }) { Text("Done") }
            }
        )
    }

    if (showConfirmRemoveSynced) {
        AlertDialog(
            onDismissRequest = { showConfirmRemoveSynced = false },
            title = { Text("Remove Synced OrderVault Entries?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "This removes transactions created by OrderVault sync and unlinks manual entries merged in v3.5.15+. Note: manual entries merged in versions prior to v3.5.15 cannot be distinguished from app-created synced rows and will also be removed — back up first if you merged older manual transactions.",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                    onClick = {
                        showConfirmRemoveSynced = false
                        onRemoveAllSyncedData()
                        syncedIds = emptySet()
                        selectedOrderIds = emptySet()
                    }
                ) { Text("Remove & Reset") }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmRemoveSynced = false }) { Text("Cancel") }
            }
        )
    }

    if (showConfirmClearVault) {
        AlertDialog(
            onDismissRequest = { showConfirmClearVault = false },
            title = { Text("Clear Captured Orders?") },
            text = { Text("This clears all captured orders stored in OrderVault on this device. Already-synced transactions in your ledger will not be affected.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmClearVault = false
                        vaultScope.launch(Dispatchers.IO) {
                            OrderVaultStore.clearOrdersSuspend(context)
                        }
                    }
                ) { Text("Clear All", color = Color(0xFFFF6B6B)) }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmClearVault = false }) { Text("Cancel") }
            }
        )
    }

    if (showConfirmRepairSynced) {
        val syncedCount = existingTransactions.count { !it.sourceOrderId.isNullOrBlank() }
        AlertDialog(
            onDismissRequest = { showConfirmRepairSynced = false },
            title = { Text("Repair Synced Orders?") },
            text = {
                Text("This will check $syncedCount OrderVault-synced transactions to fix categories/dates and remove failed or duplicate synced entries. Manual entries are not affected.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmRepairSynced = false
                        onRepairSyncedData()
                    }
                ) { Text("Run Repair") }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmRepairSynced = false }) { Text("Cancel") }
            }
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
                OrderVaultStore.dismissOrder(context, orderId)
                dismissedOrderIds = OrderVaultStore.loadDismissedOrderIds(context)
            }
        )
    }

    if (showSwiggyAppCaptureDialog) {
        SwiggyAppCaptureDialog(
            onDismiss = { showSwiggyAppCaptureDialog = false }
        )
    }
}
