package com.ledgekit.app.ui.screens

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.graphics.Bitmap
import android.os.Message
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.ledgekit.app.data.AppLogger
import com.ledgekit.app.data.OrderVaultStore
import com.ledgekit.app.data.VaultMergeResult
import com.ledgekit.app.data.VaultOrder
import com.ledgekit.app.data.VaultPlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

internal const val MAX_ORDER_VAULT_BRIDGE_PAYLOAD_CHARS = 10_000_000

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun OrderVaultWebView(
    platform: VaultPlatform,
    onWebViewCreated: (WebView) -> Unit,
    onProgressChanged: (Int) -> Unit,
    onOrdersCaptured: (List<VaultOrder>, VaultMergeResult) -> Unit,
    onPurgeFailedOrderIds: (Set<String>) -> Unit = {},
    onSyncStatus: (String) -> Unit,
    onSyncFinished: (String) -> Unit,
    onPageLoaded: (String) -> Unit = {},
    isIncrementalFetch: Boolean = true
) {
    val currentPlatform by rememberUpdatedState(platform)
    val currentIncremental by rememberUpdatedState(isIncrementalFetch)
    val currentCallback by rememberUpdatedState(onOrdersCaptured)
    val currentPurgeFailed by rememberUpdatedState(onPurgeFailedOrderIds)
    val currentStatus by rememberUpdatedState(onSyncStatus)
    val currentFinished by rememberUpdatedState(onSyncFinished)
    val currentProgress by rememberUpdatedState(onProgressChanged)
    val currentPageLoaded by rememberUpdatedState(onPageLoaded)

    val webViewCleanupRef = remember { java.util.concurrent.atomic.AtomicReference<(() -> Unit)?>(null) }
    val bridgeScope = remember { CoroutineScope(SupervisorJob() + Dispatchers.IO) }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                cm.setAcceptThirdPartyCookies(this, true)
                settings.javaScriptEnabled = true
                settings.javaScriptCanOpenWindowsAutomatically = true
                settings.setSupportMultipleWindows(true)
                settings.domStorageEnabled = true
                settings.databaseEnabled = true
                // Hardened: no geolocation, no file/content access, no mixed content.
                settings.setGeolocationEnabled(false)
                settings.allowContentAccess = false
                settings.allowFileAccess = false
                settings.allowFileAccessFromFileURLs = false
                settings.allowUniversalAccessFromFileURLs = false
                settings.safeBrowsingEnabled = true
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.textZoom = 100
                settings.setSupportZoom(true)
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                settings.userAgentString = if (shouldUseDesktopUa(platform)) DESKTOP_CHROME_UA else MOBILE_CHROME_UA

                val activeMainFrameUrl = java.util.concurrent.atomic.AtomicReference(platform.ordersUrl)
                val isReleased = java.util.concurrent.atomic.AtomicBoolean(false)
                val lastZomatoOrdersNavMs = java.util.concurrent.atomic.AtomicLong(0L)
                val lastInstamartNavMs = java.util.concurrent.atomic.AtomicLong(0L)
                val pendingCallbacks = java.util.Collections.synchronizedList(mutableListOf<Runnable>())
                fun scheduleDelayed(target: WebView?, delayMs: Long, block: (WebView) -> Unit) {
                    if (target == null || isReleased.get()) return
                    val r = object : Runnable {
                        override fun run() {
                            pendingCallbacks.remove(this)
                            if (!isReleased.get()) block(target)
                        }
                    }
                    pendingCallbacks.add(r)
                    target.postDelayed(r, delayMs)
                }
                addJavascriptInterface(
                    OrderVaultJsBridge(
                        appContext = ctx.applicationContext,
                        bridgeScope = bridgeScope,
                        activeMainFrameUrl = activeMainFrameUrl,
                        getPlatform = { currentPlatform },
                        postToUi = { block -> post(block) },
                        onOrdersCaptured = { parsed, mergeRes -> currentCallback(parsed, mergeRes) },
                        onPurgeFailed = { ids -> currentPurgeFailed(ids) },
                        onStatus = { msg -> currentStatus(msg) },
                        onFinished = { msg -> currentFinished(msg) },
                        isIncrementalFetch = { currentIncremental },
                        onCaughtUp = {
                            if (!isReleased.get()) {
                                evaluateJavascript("window.__ovCaughtUp = true; window.__ovStop = true;", null)
                            }
                        }
                    ),
                    "OrderVaultBridge"
                )

                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        super.onProgressChanged(view, newProgress)
                        currentProgress(newProgress)
                    }

                    override fun onGeolocationPermissionsShowPrompt(
                        origin: String?,
                        callback: GeolocationPermissions.Callback?
                    ) {
                        // Never auto-grant location to web content.
                        callback?.invoke(origin, false, false)
                    }

                    override fun onCreateWindow(
                        view: WebView?,
                        isDialog: Boolean,
                        isUserGesture: Boolean,
                        resultMsg: Message?
                    ): Boolean {
                        val parentCtx = view?.context ?: return false
                        val dialog = Dialog(parentCtx, android.R.style.Theme_DeviceDefault_Light_NoActionBar)
                        val popupWebView = WebView(parentCtx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            val pcm = CookieManager.getInstance()
                            pcm.setAcceptCookie(true)
                            pcm.setAcceptThirdPartyCookies(this, true)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.setGeolocationEnabled(false)
                            settings.javaScriptCanOpenWindowsAutomatically = false
                            settings.setSupportMultipleWindows(false)
                            settings.allowContentAccess = false
                            settings.allowFileAccess = false
                            settings.allowFileAccessFromFileURLs = false
                            settings.allowUniversalAccessFromFileURLs = false
                            settings.safeBrowsingEnabled = true
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.textZoom = 100
                            settings.userAgentString = view.settings.userAgentString

                            webChromeClient = object : WebChromeClient() {
                                override fun onGeolocationPermissionsShowPrompt(
                                    origin: String?,
                                    callback: GeolocationPermissions.Callback?
                                ) {
                                    callback?.invoke(origin, false, false)
                                }

                                override fun onCloseWindow(window: WebView?) {
                                    CookieManager.getInstance().flush()
                                    if (dialog.isShowing) dialog.dismiss()
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    v: WebView?,
                                    req: WebResourceRequest?
                                ): Boolean {
                                    val u = req?.url?.toString() ?: return false
                                    // HTTPS only; block intent://, tel:, file:, etc.
                                    if (!u.startsWith("https://")) {
                                        return true
                                    }
                                    return false
                                }

                                override fun onPageFinished(v: WebView?, url: String?) {
                                    super.onPageFinished(v, url)
                                    CookieManager.getInstance().flush()
                                }
                            }
                        }
                        dialog.setContentView(popupWebView)
                        dialog.setOnDismissListener {
                            CookieManager.getInstance().flush()
                            popupWebView.destroy()
                        }
                        dialog.show()
                        val transport = resultMsg?.obj as? WebView.WebViewTransport
                        transport?.webView = popupWebView
                        resultMsg?.sendToTarget()
                        return true
                    }
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean {
                        val url = request?.url?.toString() ?: return false
                        // HTTPS only; block intent://, tel:, file: and http downgrades.
                        if (!url.startsWith("https://")) {
                            return true
                        }
                        return false
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                        super.onPageStarted(view, url, favicon)
                        if (!url.isNullOrBlank()) activeMainFrameUrl.set(url)
                        if (url != null && isTrustedVaultOrigin(url)) {
                            view?.evaluateJavascript(INTERCEPTOR_JS, null)
                        }
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        if (!url.isNullOrBlank()) {
                            activeMainFrameUrl.set(url)
                            AppLogger.vault("PAGE [${currentPlatform.label}]: $url")
                        }
                        CookieManager.getInstance().flush()
                        if (url != null && isTrustedVaultOrigin(url)) {
                            view?.evaluateJavascript(INTERCEPTOR_JS, null)
                        }
                        var deferredPageLoaded = false
                        if (url != null && url.contains("swiggy.com/my-account", ignoreCase = true) &&
                            currentPlatform == VaultPlatform.INSTAMART
                        ) {
                            scheduleDelayed(view, 900L) { wv ->
                                wv.evaluateJavascript(
                                    "(function(){ const els=Array.from(document.querySelectorAll('div,button,span,a')); for(const el of els){ const t=(el.innerText||'').trim().toLowerCase(); if(t==='instamart & more'||t.startsWith('instamart &')){ el.click(); break; } } })();",
                                    null
                                )
                            }
                        }
                        // Instamart: bypass "Share location" store picker when signed in and route straight to orders
                        if (url != null &&
                            currentPlatform == VaultPlatform.INSTAMART &&
                            (url.contains("instamart.in", ignoreCase = true) || url.contains("instamart.com", ignoreCase = true))
                        ) {
                            val now = System.currentTimeMillis()
                            val path = runCatching { android.net.Uri.parse(url).path.orEmpty() }.getOrDefault("")
                            if (path.isBlank() || path == "/") {
                                if (now - lastInstamartNavMs.get() > 10_000L) {
                                    deferredPageLoaded = true
                                    scheduleDelayed(view, 800L) { wv ->
                                        wv.evaluateJavascript(
                                            "(function(){ try { const t=(document.body && document.body.innerText || '').toLowerCase(); if (t.includes('share location') || t.includes('select from saved address')) return 'LOC_GATE'; return 'OK'; } catch(e) { return 'OK'; } })();"
                                        ) { res ->
                                            if (isReleased.get()) return@evaluateJavascript
                                            if (res?.trim('"') == "LOC_GATE") {
                                                lastInstamartNavMs.set(System.currentTimeMillis())
                                                post { currentStatus("Opening Instamart Orders…") }
                                                wv.loadUrl("https://instamart.in/orders")
                                            } else {
                                                post { currentPageLoaded(url) }
                                            }
                                        }
                                    }
                                }
                            } else if (path.contains("orders", ignoreCase = true)) {
                                deferredPageLoaded = true
                                scheduleDelayed(view, 900L) { wv ->
                                    wv.evaluateJavascript(
                                        "(function(){ try { const t=(document.body && document.body.innerText || '').toLowerCase(); if (t.includes('404') || t.includes('page not found')) return 'NOT_FOUND'; return 'OK'; } catch(e) { return 'OK'; } })();"
                                    ) { res ->
                                        if (isReleased.get()) return@evaluateJavascript
                                        if (res?.trim('"') == "NOT_FOUND" && System.currentTimeMillis() - lastInstamartNavMs.get() > 10_000L) {
                                            lastInstamartNavMs.set(System.currentTimeMillis())
                                            wv.settings.userAgentString = DESKTOP_CHROME_UA
                                            post { currentStatus("Opening Swiggy Instamart Orders…") }
                                            wv.loadUrl("https://www.swiggy.com/my-account")
                                        } else {
                                            post { currentPageLoaded(url) }
                                        }
                                    }
                                }
                            }
                        }
                        // Zomato: avoid dead /users/orders & /login 404s, leave "Order on app" splash when signed in, and auto-open Sign-In modal when logged out
                        if (url != null && url.contains("zomato.com", ignoreCase = true)) {
                            val cookies = CookieManager.getInstance().getCookie(url).orEmpty()
                            val isZomatoLoggedIn = cookies.contains("zat=") || cookies.contains("zhli=")
                            if (url.contains("/users/orders", ignoreCase = true) || url.contains("/login", ignoreCase = true)) {
                                val lastRedirect = (view?.tag as? Long) ?: 0L
                                val now = System.currentTimeMillis()
                                if (now - lastRedirect > 6000L) {
                                    deferredPageLoaded = true
                                    view?.tag = now
                                    view?.post { view.loadUrl("https://www.zomato.com/") }
                                }
                            } else if (isZomatoLoggedIn) {
                                post { currentStatus("Zomato signed in! Tap 'Fetch Zomato' or 'Fetch All Apps'.") }
                                val path = runCatching { android.net.Uri.parse(url).path.orEmpty() }.getOrDefault("")
                                val onOrdersPage = path.contains("/ordering", ignoreCase = true) || path.contains("/users/", ignoreCase = true)
                                val now = System.currentTimeMillis()
                                if (!onOrdersPage && now - lastZomatoOrdersNavMs.get() > 12_000L) {
                                    deferredPageLoaded = true
                                    lastZomatoOrdersNavMs.set(now)
                                    scheduleDelayed(view, 700L) { wv ->
                                        wv.evaluateJavascript(
                                            """(function(){ try {
                                                const st = window.__PRELOADED_STATE__;
                                                const rawProf = (st && st.pages && st.pages.current && st.pages.current.user && (st.pages.current.user.profileUrl || st.pages.current.user.profile_url))
                                                    || (st && st.user && (st.user.profileUrl || st.user.profile_url))
                                                    || '';
                                                if (rawProf && rawProf.includes('/users/')) {
                                                    const clean = rawProf.replace(/\/+$/, '');
                                                    location.href = clean.endsWith('/ordering') ? clean : (clean + '/ordering');
                                                    return 'REDIRECTING';
                                                }
                                                const link = document.querySelector('a[href*="/ordering"], a[href*="/users/"]');
                                                if (link && link.href) {
                                                    const clean = link.href.replace(/\/+$/, '');
                                                    location.href = clean.endsWith('/ordering') ? clean : (clean + '/ordering');
                                                    return 'REDIRECTING';
                                                }
                                                fetch('https://www.zomato.com/webroutes/auth/user', { credentials: 'include' })
                                                    .then(r => r.ok ? r.json() : null)
                                                    .then(d => {
                                                        const u = (d && (d.profile_url || d.profileUrl || (d.user && (d.user.profile_url || d.user.profileUrl)))) || '';
                                                        if (u && u.includes('/users/')) {
                                                            const clean = u.replace(/\/+$/, '');
                                                            location.href = clean.endsWith('/ordering') ? clean : (clean + '/ordering');
                                                        }
                                                    })
                                                    .catch(() => {});
                                                return 'ASYNC_CHECK';
                                            } catch(e) { return 'ERR'; } })();"""
                                        ) { res ->
                                            if (isReleased.get()) return@evaluateJavascript
                                            if (res?.trim('"') != "REDIRECTING") {
                                                scheduleDelayed(wv, 1_500L) { _ ->
                                                    if (!isReleased.get() && activeMainFrameUrl.get() == url) {
                                                        post { currentPageLoaded(url) }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                post { currentStatus("Opening Zomato Sign-In…") }
                                scheduleDelayed(view, 950L) { wv ->
                                    wv.evaluateJavascript(
                                        """(function(){ try { const body = (document.body && document.body.innerText || '').toLowerCase(); if (body.includes('this is a 404 page')) { location.href = 'https://www.zomato.com/'; return; } if (document.querySelector('input[type="tel"], input[placeholder*="Phone" i], input[placeholder*="Email" i]')) return; const els = Array.from(document.querySelectorAll('a,button,span,li')); for (const el of els) { const t = (el.innerText || '').trim().toLowerCase(); if (t === 'log in' || t === 'login' || t === 'sign in') { el.click(); break; } } } catch(e) {} })();""",
                                        null
                                    )
                                }
                            }
                        }

                        if (!deferredPageLoaded && !url.isNullOrBlank()) {
                            post { currentPageLoaded(url) }
                        }

                        // Swiggy: recover automatically from mobile-web "We'll be back shortly / temporary glitch" screen
                        if (url != null && url.contains("swiggy.com", ignoreCase = true)) {
                            val cookies = CookieManager.getInstance().getCookie(url).orEmpty()
                            val isSwiggyLoggedIn = cookies.contains("_is_logged_in=1") || cookies.contains("user_id=")
                            scheduleDelayed(view, 1000L) { wv ->
                                wv.evaluateJavascript(
                                    "(function(){ try { const t = (document.body && document.body.innerText || '').toLowerCase(); if (t.includes('temporary glitch') || t.includes('be back shortly')) return 'GLITCH'; return 'OK'; } catch(e) { return 'OK'; } })();"
                                ) { res ->
                                    if (isReleased.get()) return@evaluateJavascript
                                    val clean = res?.trim('"') ?: "OK"
                                    if (clean == "GLITCH") {
                                        val lastRetry = (wv.tag as? Long) ?: 0L
                                        val now = System.currentTimeMillis()
                                        if (now - lastRetry > 8000L) {
                                            wv.tag = now
                                            wv.settings.userAgentString = DESKTOP_CHROME_UA
                                            post { currentStatus("Bypassing Swiggy web glitch… (or tap Swiggy App above)") }
                                            wv.loadUrl("https://www.swiggy.com/")
                                        } else {
                                            post { currentStatus("Swiggy web glitched • Tap 'Swiggy App' above for reliable capture") }
                                        }
                                    } else if (!isSwiggyLoggedIn && (url.equals("https://www.swiggy.com/", ignoreCase = true) || url.equals("https://www.swiggy.com", ignoreCase = true))) {
                                        wv.evaluateJavascript(
                                            "(function(){ try { const els = Array.from(document.querySelectorAll('a,button,span,div')); for (const el of els) { const t = (el.innerText || '').trim().toLowerCase(); if (t === 'sign in' || t === 'login') { el.click(); break; } } } catch(e) {} })();",
                                            null
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                webViewCleanupRef.set {
                    isReleased.set(true)
                    synchronized(pendingCallbacks) {
                        pendingCallbacks.forEach { removeCallbacks(it) }
                        pendingCallbacks.clear()
                    }
                }
                loadUrl(initialVaultUrl(platform))
                onWebViewCreated(this)
            }
        },
        onRelease = { webView ->
            runCatching {
                bridgeScope.cancel()
                webViewCleanupRef.getAndSet(null)?.invoke()
                webView.removeJavascriptInterface("OrderVaultBridge")
                webView.stopLoading()
                webView.destroy()
            }
        }
    )
}


/**
 * Named WebView JavaScript bridge so R8/ProGuard keeps all @JavascriptInterface
 * entry points cleanly without relying on anonymous inner class naming.
 */
internal class OrderVaultJsBridge(
    private val appContext: Context,
    private val bridgeScope: CoroutineScope,
    private val activeMainFrameUrl: java.util.concurrent.atomic.AtomicReference<String>,
    private val getPlatform: () -> VaultPlatform,
    private val postToUi: (() -> Unit) -> Unit,
    private val onOrdersCaptured: (List<VaultOrder>, VaultMergeResult) -> Unit,
    private val onPurgeFailed: (Set<String>) -> Unit,
    private val onStatus: (String) -> Unit,
    private val onFinished: (String) -> Unit,
    private val isIncrementalFetch: () -> Boolean = { true },
    private val onCaughtUp: () -> Unit = {}
) {
    @JavascriptInterface
    fun onApiResponse(url: String, body: String) {
        val currentPlatform = getPlatform()
        val mainUrl = activeMainFrameUrl.get().orEmpty()
        if (!isTrustedVaultOrigin(mainUrl)) {
            AppLogger.vault("DROP untrusted mainFrame=$mainUrl for api=$url")
            return
        }
        if (!isTrustedVaultOrigin(url)) {
            AppLogger.vault("DROP untrusted apiUrl=$url")
            return
        }
        if (body.length > MAX_ORDER_VAULT_BRIDGE_PAYLOAD_CHARS) {
            AppLogger.vault("DROP oversized (${body.length}B) api=$url")
            return
        }
        bridgeScope.launch {
            val failedIds = mutableSetOf<String>()
            val parsed = OrderVaultStore.extractOrdersFromJson(currentPlatform, body, url, failedIds)
            if (failedIds.isNotEmpty()) {
                val failedSnapshot = failedIds.toSet()
                OrderVaultStore.purgeOrdersSuspend(appContext, failedSnapshot)
                postToUi { onPurgeFailed(failedSnapshot) }
            }
            if (parsed.isNotEmpty()) {
                val platformLabel = currentPlatform.label
                val bodyLen = body.length
                val rejCount = failedIds.size
                val mergeRes = OrderVaultStore.mergeOrdersDetailedSuspend(appContext, parsed)
                AppLogger.vault("[$platformLabel] OK ${bodyLen}B -> parsed=${parsed.size}, new=${mergeRes.newlyAddedCount}, upd=${mergeRes.updatedCount}, rej=$rejCount | $url")
                val caughtUp = isIncrementalFetch() && parsed.size >= 2 && mergeRes.newlyAddedCount == 0
                postToUi {
                    onOrdersCaptured(parsed, mergeRes)
                    if (caughtUp) onCaughtUp()
                }
            } else {
                val isOrderEndpoint = url.contains("/order", ignoreCase = true) ||
                    url.contains("order_history", ignoreCase = true) ||
                    url.contains("instamart", ignoreCase = true)
                if (isOrderEndpoint) {
                    val diag = runCatching {
                        val trimmed = body.trim()
                        if (trimmed.startsWith("{")) {
                            val root = org.json.JSONObject(trimmed)
                            val d = root.optJSONObject("data") ?: root.optJSONObject("response") ?: root
                            val arr = d.optJSONArray("orders")
                                ?: d.optJSONArray("order_details")
                                ?: d.optJSONArray("dash_orders")
                                ?: d.optJSONArray("items")
                                ?: d.optJSONArray("snippets")
                            val first = arr?.optJSONObject(0) ?: d
                            val ks = mutableListOf<String>()
                            val it = first.keys()
                            while (it.hasNext() && ks.size < 12) ks.add(it.next())
                            val snippet = first.toString().take(320)
                            "keys=${ks.joinToString(",")} sample=$snippet"
                        } else {
                            "non-json=${trimmed.take(160)}"
                        }
                    }.getOrDefault("parse-err")
                    AppLogger.vault("[${currentPlatform.label}] 0 PARSED (${body.length}B, rej=${failedIds.size}) | $url | $diag")
                    if (url.contains("instamart", ignoreCase = true) && url.contains("/orders", ignoreCase = true)) {
                        postToUi { onStatus("Instamart 0 parsed (rej=${failedIds.size}) - check Terminal in Settings") }
                    }
                }
            }
        }
    }

    @JavascriptInterface
    fun onSyncStatus(msg: String) {
        val mainUrl = activeMainFrameUrl.get().orEmpty()
        if (!isTrustedVaultOrigin(mainUrl)) {
            AppLogger.vault("DROP untrusted onSyncStatus mainFrame=$mainUrl")
            return
        }
        val safeMsg = msg.take(200)
        AppLogger.vault("STATUS [${getPlatform().label}]: $safeMsg")
        postToUi { onStatus(safeMsg) }
    }

    @JavascriptInterface
    fun onSyncFinished(msg: String) {
        val mainUrl = activeMainFrameUrl.get().orEmpty()
        if (!isTrustedVaultOrigin(mainUrl)) {
            AppLogger.vault("DROP untrusted onSyncFinished mainFrame=$mainUrl")
            return
        }
        val safeMsg = msg.take(200)
        AppLogger.vault("FINISHED [${getPlatform().label}]: $safeMsg")
        postToUi { onFinished(safeMsg) }
    }
}
