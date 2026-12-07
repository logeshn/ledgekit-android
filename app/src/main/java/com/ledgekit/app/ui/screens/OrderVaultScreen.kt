package com.ledgekit.app.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.ledgekit.app.data.OrderVaultStore
import com.ledgekit.app.data.VaultOrder
import com.ledgekit.app.data.VaultPlatform
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.components.formatShortDate

private const val INTERCEPTOR_JS = """
(function() {
  if (window.__orderVaultHooked) return;
  window.__orderVaultHooked = true;
  const origFetch = window.fetch;
  window.fetch = async function(...args) {
    const resp = await origFetch.apply(this, args);
    try {
      const url = typeof args[0] === 'string' ? args[0] : (args[0] && args[0].url) || '';
      if (/order|history|dapi|webroutes|checkout/i.test(url)) {
        const clone = resp.clone();
        clone.text().then(txt => {
          if (txt && txt.length > 40 && window.OrderVaultBridge) {
            window.OrderVaultBridge.onApiResponse(url, txt);
          }
        }).catch(() => {});
      }
    } catch (e) {}
    return resp;
  };
  const origOpen = XMLHttpRequest.prototype.open;
  const origSend = XMLHttpRequest.prototype.send;
  XMLHttpRequest.prototype.open = function(method, url) {
    this.__ovUrl = url;
    return origOpen.apply(this, arguments);
  };
  XMLHttpRequest.prototype.send = function() {
    this.addEventListener('load', function() {
      try {
        const url = this.__ovUrl || '';
        if (/order|history|dapi|webroutes|checkout/i.test(url) && this.responseText && window.OrderVaultBridge) {
          window.OrderVaultBridge.onApiResponse(url, this.responseText);
        }
      } catch (e) {}
    });
    return origSend.apply(this, arguments);
  };
})();
"""

private fun buildFetchAllJs(platform: VaultPlatform): String = """
(async function() {
  window.__ovStop = false;
  const sleep = ms => new Promise(r => setTimeout(r, ms));
  const report = msg => {
    if (window.OrderVaultBridge) window.OrderVaultBridge.onSyncStatus(msg);
  };
  const sendBody = (url, txt) => {
    if (txt && txt.length > 40 && window.OrderVaultBridge) {
      window.OrderVaultBridge.onApiResponse(url, txt);
    }
  };
  const host = (location.hostname || '').toLowerCase();
  let apiSucceeded = false;

  try {
    if (host.includes('swiggy.com')) {
      report('Fetching all Swiggy orders via API...');
      let lastOrderId = '';
      let page = 1;
      while (!window.__ovStop && page <= 120) {
        const url = lastOrderId
          ? 'https://www.swiggy.com/dapi/order/all?order_id=' + encodeURIComponent(lastOrderId)
          : 'https://www.swiggy.com/dapi/order/all';
        const resp = await fetch(url, { credentials: 'include' });
        if (!resp.ok) break;
        const txt = await resp.text();
        sendBody(url, txt);
        const data = JSON.parse(txt);
        const orders = (data && data.data && data.data.orders) ? data.data.orders : [];
        if (!orders.length) break;
        apiSucceeded = true;
        const nextId = String(orders[orders.length - 1].order_id || '');
        if (!nextId || nextId === lastOrderId) break;
        lastOrderId = nextId;
        report('Swiggy: fetched page ' + page + ' (' + orders.length + ' orders)...');
        page++;
        await sleep(600);
      }
    } else if (host.includes('zomato.com')) {
      report('Fetching all Zomato orders via API...');
      let page = 1;
      while (!window.__ovStop && page <= 120) {
        const url = 'https://www.zomato.com/webroutes/user/orders?page=' + page;
        const resp = await fetch(url, { credentials: 'include' });
        if (!resp.ok) break;
        const txt = await resp.text();
        sendBody(url, txt);
        const data = JSON.parse(txt);
        const entities = (data && data.entities && data.entities.ORDER) ? Object.keys(data.entities.ORDER) : [];
        if (!entities.length) break;
        apiSucceeded = true;
        report('Zomato: fetched page ' + page + ' (' + entities.length + ' orders)...');
        const sections = data && data.sections && data.sections.SECTION_USER_ORDER_HISTORY;
        if (sections && sections.hasMore === false) break;
        page++;
        await sleep(650);
      }
    }
  } catch (e) {
    report('API pagination paused, switching to auto-scroll...');
  }

  // Fallback / Universal Auto-Scroll + Auto-Click "Load More" for Zepto, Blinkit, or if API was blocked
  if (!apiSucceeded && !window.__ovStop) {
    report('Auto-scrolling & clicking Load More for ${platform.label}...');
    let idleRounds = 0;
    let lastHeight = 0;
    for (let step = 1; step <= 80 && !window.__ovStop; step++) {
      const btns = Array.from(document.querySelectorAll('button, a, div[role="button"]'));
      let clicked = false;
      for (const b of btns) {
        const t = (b.innerText || '').trim().toLowerCase();
        if (/^(load more|show more|view more|see more|more orders|older orders)$/.test(t)) {
          b.click();
          clicked = true;
          break;
        }
      }
      window.scrollTo(0, document.body.scrollHeight);
      await sleep(1200);
      const newHeight = document.body.scrollHeight;
      if (newHeight === lastHeight && !clicked) {
        idleRounds++;
        if (idleRounds >= 3) break;
      } else {
        idleRounds = 0;
        lastHeight = newHeight;
      }
      report('${platform.label}: loading older orders (step ' + step + ')...');
    }
  }

  if (window.OrderVaultBridge) {
    window.OrderVaultBridge.onSyncFinished(window.__ovStop ? 'Stopped by user.' : 'Finished loading all available orders.');
  }
})();
"""

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OrderVaultScreen(
    onBack: () -> Unit,
    onDownloadCsv: (String) -> Unit,
    onDownloadJson: (String) -> Unit,
    onImportToLedger: (List<VaultOrder>, Boolean) -> Unit
) {
    val context = LocalContext.current
    var selectedPlatform by remember { mutableStateOf(VaultPlatform.ZOMATO) }
    var subTab by remember { mutableIntStateOf(0) } // 0 = Capture (WebView), 1 = Analyze & Download
    var orders by remember { mutableStateOf(OrderVaultStore.loadOrders(context)) }
    var isFetchingAll by remember { mutableStateOf(false) }
    var autoSyncEnabled by remember { mutableStateOf(OrderVaultStore.isAutoSyncEnabled(context)) }
    var syncedIds by remember { mutableStateOf(OrderVaultStore.getSyncedOrderIds(context)) }
    var lastCapturedMsg by remember { mutableStateOf("Sign in once below, then tap 'Fetch All' to pull your full history.") }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    Scaffold(
        containerColor = Color(0xFF0B0D12),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF141821)),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                title = {
                    Column {
                        Text("Explore • OrderVault", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("${orders.size} captured orders", color = Color(0xFF94A3B8), fontSize = 11.sp)
                    }
                },
                actions = {
                    if (subTab == 0) {
                        IconButton(onClick = { webViewRef?.reload() }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Reload", tint = Color.White)
                        }
                    } else if (orders.isNotEmpty()) {
                        IconButton(onClick = {
                            OrderVaultStore.clearOrders(context)
                            orders = emptyList()
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "Clear", tint = Color(0xFFFF6B6B))
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color(0xFF0B0D12))
        ) {
            // Mode Switcher: Live Capture vs Analyze & Download
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Capture Orders" to 0, "Analyze & Download (${orders.size})" to 1).forEach { (label, idx) ->
                    val isSel = subTab == idx
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSel) Color(0xFF6366F1) else Color(0xFF151922),
                        border = BorderStroke(1.dp, if (isSel) Color(0xFF818CF8) else Color(0xFF23293A)),
                        modifier = Modifier.weight(1f).clickable { subTab = idx }
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 10.dp)) {
                            Text(
                                text = label,
                                color = if (isSel) Color.White else Color(0xFF94A3B8),
                                fontSize = 12.sp,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            if (subTab == 0) {
                // Platform Selector Chips + Fetch All Button
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(VaultPlatform.entries) { platform ->
                            val isSel = selectedPlatform == platform
                            FilterChip(
                                selected = isSel,
                                onClick = {
                                    isFetchingAll = false
                                    selectedPlatform = platform
                                    webViewRef?.evaluateJavascript("window.__ovStop = true;", null)
                                    webViewRef?.loadUrl(platform.ordersUrl)
                                },
                                label = {
                                    Text(
                                        platform.label,
                                        fontSize = 12.sp,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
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
                                lastCapturedMsg = "Starting full history sync for ${selectedPlatform.label}..."
                                webViewRef?.evaluateJavascript(buildFetchAllJs(selectedPlatform), null)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isFetchingAll) Color(0xFFEF4444) else Color(0xFF10B981)
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(
                            imageVector = if (isFetchingAll) Icons.Default.Stop else Icons.Default.CloudDownload,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (isFetchingAll) "Stop" else "Fetch All", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // Live Capture Status Banner + Auto-Sync Toggle
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF151922),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = lastCapturedMsg,
                            color = Color(0xFFA5B4FC),
                            fontSize = 11.sp,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Auto-Sync", color = Color(0xFFCBD5E1), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                            Switch(
                                checked = autoSyncEnabled,
                                onCheckedChange = { enabled ->
                                    autoSyncEnabled = enabled
                                    OrderVaultStore.setAutoSyncEnabled(context, enabled)
                                }
                            )
                        }
                    }
                }

                // Embedded WebView with Persistent Cookies & JS Fetch/XHR Interceptor
                Box(modifier = Modifier.fillMaxSize().padding(top = 4.dp)) {
                    OrderVaultWebView(
                        platform = selectedPlatform,
                        onWebViewCreated = { webViewRef = it },
                        onOrdersCaptured = { incoming ->
                            if (incoming.isNotEmpty()) {
                                val merged = OrderVaultStore.mergeOrders(context, incoming)
                                orders = merged
                                val unsynced = OrderVaultStore.filterUnsynced(context, incoming)
                                if (autoSyncEnabled && unsynced.isNotEmpty()) {
                                    OrderVaultStore.markOrdersSynced(context, unsynced.map { it.id })
                                    syncedIds = OrderVaultStore.getSyncedOrderIds(context)
                                    onImportToLedger(unsynced, true)
                                    lastCapturedMsg = "Auto-synced ${unsynced.size} new ${selectedPlatform.label} orders to ledger (Total: ${merged.size})"
                                } else {
                                    lastCapturedMsg = "Captured ${incoming.size} from ${selectedPlatform.label} (${unsynced.size} new • Total: ${merged.size})"
                                }
                            }
                        },
                        onSyncStatus = { status ->
                            lastCapturedMsg = status
                        },
                        onSyncFinished = { msg ->
                            isFetchingAll = false
                            lastCapturedMsg = "$msg (Total saved: ${orders.size})"
                        }
                    )
                }
            } else {
                // Analyze & Download Tab
                val totalSpend = remember(orders) { orders.sumOf { it.amount } }
                val avgOrder = if (orders.isNotEmpty()) totalSpend / orders.size else 0.0
                val byPlatform = remember(orders) {
                    orders.groupBy { it.platform }
                        .map { (p, list) -> Triple(p, list.size, list.sumOf { it.amount }) }
                        .sortedByDescending { it.third }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onDownloadCsv(OrderVaultStore.exportCsv(orders)) },
                                    enabled = orders.isNotEmpty(),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("CSV", fontSize = 12.sp)
                                }
                                FilledTonalButton(
                                    onClick = { onDownloadJson(OrderVaultStore.exportJson(orders)) },
                                    enabled = orders.isNotEmpty(),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("JSON", fontSize = 12.sp)
                                }
                            }
                            val pendingUnsynced = orders.filter { it.id !in syncedIds }
                            Button(
                                onClick = {
                                    if (pendingUnsynced.isNotEmpty()) {
                                        OrderVaultStore.markOrdersSynced(context, pendingUnsynced.map { it.id })
                                        syncedIds = OrderVaultStore.getSyncedOrderIds(context)
                                        onImportToLedger(pendingUnsynced, false)
                                    }
                                },
                                enabled = pendingUnsynced.isNotEmpty(),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (pendingUnsynced.isEmpty()) "All ${orders.size} Orders Synced to Ledger"
                                    else "Sync ${pendingUnsynced.size} New Orders to LedgeKit Ledger"
                                )
                            }
                        }
                    }

                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color(0xFF151922),
                                border = BorderStroke(0.8.dp, Color(0xFF23293A)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text("Total Captured", color = Color(0xFF94A3B8), fontSize = 11.sp)
                                    Text(formatINR(totalSpend), color = Color(0xFFFF6B6B), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                                    Text("${orders.size} orders", color = Color(0xFF64748B), fontSize = 11.sp)
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color(0xFF151922),
                                border = BorderStroke(0.8.dp, Color(0xFF23293A)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text("Average Order", color = Color(0xFF94A3B8), fontSize = 11.sp)
                                    Text(formatINR(avgOrder), color = Color(0xFF818CF8), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                                    Text("${byPlatform.size} platforms", color = Color(0xFF64748B), fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    if (byPlatform.isNotEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color(0xFF151922),
                                border = BorderStroke(0.8.dp, Color(0xFF23293A)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Spend by Platform", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    byPlatform.forEach { (plat, cnt, sum) ->
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("$plat ($cnt orders)", color = Color(0xFFCBD5E1), fontSize = 13.sp)
                                            Text(formatINR(sum), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (orders.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color(0xFF151922),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    "No orders captured yet. Switch to 'Capture Orders', pick Zomato/Swiggy/Zepto/Blinkit, sign in once, and tap 'Fetch All'.",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                    } else {
                        items(orders, key = { it.id }) { o ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF151922),
                                border = BorderStroke(0.7.dp, Color(0xFF23293A)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            text = o.restaurant,
                                            color = Color.White,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${o.platform} • ${formatShortDate(o.dateMillis)}",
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

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun OrderVaultWebView(
    platform: VaultPlatform,
    onWebViewCreated: (WebView) -> Unit,
    onOrdersCaptured: (List<VaultOrder>) -> Unit,
    onSyncStatus: (String) -> Unit,
    onSyncFinished: (String) -> Unit
) {
    val currentPlatform by rememberUpdatedState(platform)
    val currentCallback by rememberUpdatedState(onOrdersCaptured)
    val currentStatus by rememberUpdatedState(onSyncStatus)
    val currentFinished by rememberUpdatedState(onSyncFinished)

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            WebView(ctx).apply {
                cm.setAcceptThirdPartyCookies(this, true)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.databaseEnabled = true
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                settings.userAgentString = settings.userAgentString.replace("; wv", "")

                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun onApiResponse(url: String, body: String) {
                            val parsed = OrderVaultStore.extractOrdersFromJson(currentPlatform, body)
                            if (parsed.isNotEmpty()) {
                                post { currentCallback(parsed) }
                            }
                        }

                        @JavascriptInterface
                        fun onSyncStatus(msg: String) {
                            post { currentStatus(msg) }
                        }

                        @JavascriptInterface
                        fun onSyncFinished(msg: String) {
                            post { currentFinished(msg) }
                        }
                    },
                    "OrderVaultBridge"
                )

                webChromeClient = WebChromeClient()
                webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        CookieManager.getInstance().flush()
                        view?.evaluateJavascript(INTERCEPTOR_JS, null)
                    }
                }

                loadUrl(platform.ordersUrl)
                onWebViewCreated(this)
            }
        }
    )
}
