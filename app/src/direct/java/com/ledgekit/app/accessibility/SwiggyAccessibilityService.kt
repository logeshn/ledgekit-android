package com.ledgekit.app.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.ledgekit.app.data.AppLogger
import com.ledgekit.app.data.OrderVaultStore
import com.ledgekit.app.data.VaultOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Optional, opt-in AccessibilityService scoped strictly to `in.swiggy.android`.
 *
 * - Performs zero work unless [SwiggyCaptureController.state] has `isCapturing == true`.
 * - Uses DFS preorder traversal so card headers, items, and footers stay in visual reading order.
 * - Resilient against mid-transition stale-node exceptions and Android 14+ sensitive-view flags.
 * - Uses `ACTION_SCROLL_FORWARD` first and falls back to real touch-gesture swiping
 *   (`dispatchGesture`) when Swiggy's Compose/Litho views ignore scroll actions.
 */
class SwiggyAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var stateWatchJob: Job? = null
    private var scanJob: Job? = null
    private var captureLoopJob: Job? = null
    private var lastLoggedSig: String = ""
    private var lastDiagLog: String = ""
    private var lastDiagAtMs: Long = 0L
    @Volatile private var lastEventPkg: String? = null
    @Volatile private var lastEventClass: String? = null
    @Volatile private var lastEventRoot: AccessibilityNodeInfo? = null
    @Volatile private var lastEventAtMs: Long = 0L
    private var stagnantScrolls: Int = 0
    private var scrollCount: Int = 0
    private var yearTracker: SwiggyYearTracker = SwiggyYearTracker()
    private var announcedOrdersScreen: Boolean = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        SwiggyCaptureController.setServiceConnected(true)
        AppLogger.vault("SwiggyAccessibilityService connected")

        stateWatchJob?.cancel()
        stateWatchJob = serviceScope.launch {
            SwiggyCaptureController.state
                .map { it.isCapturing }
                .distinctUntilChanged()
                .collect { capturing ->
                    if (capturing) {
                        AppLogger.vault("A11y capture session started (autoScroll=${SwiggyCaptureController.state.value.autoScrollEnabled})")
                        startCaptureLoop()
                    } else {
                        stopCaptureLoop()
                    }
                }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!SwiggyCaptureController.state.value.isCapturing) return

        val pkg = event?.packageName?.toString()
        if (pkg != null) lastEventPkg = pkg
        event?.className?.toString()?.let { cls ->
            if (cls.isNotBlank()) lastEventClass = cls
        }
        if (pkg != null && pkg != SwiggyCaptureController.SWIGGY_PACKAGE) {
            lastEventRoot = null
            return
        }

        // Capture event source root as a fallback if rootInActiveWindow is null on this Activity
        lastEventAtMs = System.currentTimeMillis()
        runCatching { event?.source }.getOrNull()?.let { src ->
            lastEventRoot = climbToRoot(src)
        }

        // Debounced immediate scan on scroll/content change
        scanJob?.cancel()
        scanJob = serviceScope.launch {
            delay(280L)
            try {
                scanActiveSwiggyWindow()
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                AppLogger.warn("A11y event scan error", t)
            }
        }
    }

    override fun onInterrupt() {
        stopCaptureLoop()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        cleanup()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        cleanup()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun cleanup() {
        stateWatchJob?.cancel()
        scanJob?.cancel()
        stopCaptureLoop()
        lastEventRoot = null
        SwiggyCaptureController.setServiceConnected(false)
    }

    private fun stopCaptureLoop() {
        captureLoopJob?.cancel()
        captureLoopJob = null
    }

    private fun climbToRoot(node: AccessibilityNodeInfo): AccessibilityNodeInfo {
        var cur = node
        var hops = 0
        while (hops < 40) {
            val parent = runCatching { cur.parent }.getOrNull() ?: break
            cur = parent
            hops++
        }
        return cur
    }

    /**
     * Returns the best active Swiggy window root by checking `rootInActiveWindow`, all
     * interactive `windows`, and the latest Swiggy `event.source` root fallback.
     */
    private fun findActiveSwiggyRoot(): AccessibilityNodeInfo? {
        val candidates = mutableListOf<AccessibilityNodeInfo>()
        val activeRoot = runCatching { rootInActiveWindow }.getOrNull()
        val activePkg = runCatching { activeRoot?.packageName?.toString() }.getOrNull()
        if (activeRoot != null && activePkg == SwiggyCaptureController.SWIGGY_PACKAGE) {
            candidates.add(activeRoot)
        }
        runCatching { windows }.getOrNull()?.forEach { w ->
            val r = runCatching { w.root }.getOrNull()
            if (r != null && r.packageName?.toString() == SwiggyCaptureController.SWIGGY_PACKAGE) {
                if (candidates.none { it == r }) candidates.add(r)
            }
        }
        val activeIsOtherApp = activePkg != null && activePkg != SwiggyCaptureController.SWIGGY_PACKAGE
        val recentEvent = (System.currentTimeMillis() - lastEventAtMs) <= 4000L
        if (!activeIsOtherApp && recentEvent) {
            lastEventRoot?.let { r ->
                runCatching { r.refresh() }
                val pkg = runCatching { r.packageName?.toString() }.getOrNull()
                if (pkg == SwiggyCaptureController.SWIGGY_PACKAGE && candidates.none { it == r }) {
                    candidates.add(r)
                }
            }
        } else if (activeIsOtherApp) {
            lastEventRoot = null
        }
        if (candidates.isEmpty()) return null
        if (candidates.size == 1) return candidates[0]
        return candidates.maxByOrNull { collectTexts(it, maxNodes = 400).size } ?: candidates[0]
    }

    private fun logDiagThrottled(msg: String) {
        val now = System.currentTimeMillis()
        if (msg != lastDiagLog || (now - lastDiagAtMs) >= 6000L) {
            lastDiagLog = msg
            lastDiagAtMs = now
            AppLogger.vault(msg)
        }
    }

    private fun startCaptureLoop() {
        if (captureLoopJob?.isActive == true) return
        stagnantScrolls = 0
        scrollCount = 0
        lastLoggedSig = ""
        lastDiagLog = ""
        lastDiagAtMs = 0L
        lastEventRoot = null
        yearTracker = SwiggyYearTracker()
        announcedOrdersScreen = false

        captureLoopJob = serviceScope.launch {
            while (isActive) {
                delay(700L)
                val st = SwiggyCaptureController.state.value
                if (!st.isCapturing) break

                try {
                    val root = findActiveSwiggyRoot()
                    if (root == null) {
                        val activePkg = runCatching { rootInActiveWindow?.packageName?.toString() }.getOrNull() ?: "null"
                        val winSummary = runCatching {
                            windows.mapNotNull { w ->
                                val p = runCatching { w.root?.packageName?.toString() }.getOrNull()
                                if (p != null) "$p(t=${w.type})" else null
                            }.distinct().take(4).joinToString(",")
                        }.getOrDefault("err")
                        logDiagThrottled("A11y waiting for Swiggy window (active=$activePkg, wins=[$winSummary], lastEvt=${lastEventPkg ?: "none"}/${lastEventClass?.substringAfterLast('.') ?: "none"})")
                        SwiggyCaptureController.updateStatus("Waiting for Swiggy window (active: $activePkg)...")
                        continue
                    }

                    val allLines = collectTexts(root, maxNodes = 2000)
                    if (allLines.isEmpty()) {
                        val diag = describeEmptyTree(root)
                        logDiagThrottled("A11y Swiggy root found but 0 texts ($diag, lastEvt=${lastEventClass?.substringAfterLast('.') ?: "none"})")
                        SwiggyCaptureController.updateStatus("Swiggy open, but 0 readable text nodes ($diag).")
                        continue
                    }

                    val sig = allLines.take(40).joinToString("|")
                    val onOrdersScreen = SwiggyOrderParser.isOrdersScreen(allLines)

                    if (sig != lastLoggedSig) {
                        lastLoggedSig = sig
                        val sample = allLines.take(12).joinToString(" | ").take(260)
                        AppLogger.vault("A11y Swiggy screen (orders=$onOrdersScreen, nodes=${allLines.size}): $sample")
                    }

                    if (!onOrdersScreen) {
                        SwiggyCaptureController.updateStatus("In Swiggy — open Account → Past Orders to start capturing...")
                        continue
                    }

                    if (!announcedOrdersScreen) {
                        announcedOrdersScreen = true
                        showToast("LedgeKit: Reading Swiggy Past Orders...")
                    }

                    // Always parse visible orders first
                    val parsedNow = extractOrdersFromTree(root, allLines)
                    if (parsedNow.isNotEmpty()) {
                        persistOrders(parsedNow)
                    } else if (scrollCount == 0) {
                        val sample = allLines.take(10).joinToString(" | ").take(180)
                        AppLogger.vault("A11y on orders screen but 0 cards parsed yet; sample=${allLines.take(18).joinToString(" | ").take(320)}")
                        SwiggyCaptureController.updateStatus("On Past Orders (0 cards matched yet): $sample")
                    }

                    if (!SwiggyCaptureController.state.value.autoScrollEnabled) {
                        continue
                    }

                    val beforeCount = SwiggyCaptureController.state.value.capturedThisSession

                    // 1. Tap "View More Orders" / "Load More" if visible
                    val loadMoreNode = findClickableLoadMore(root)
                    if (loadMoreNode != null) {
                        val clicked = loadMoreNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                        if (clicked) {
                            scrollCount++
                            stagnantScrolls = 0
                            SwiggyCaptureController.recordScrollStep(
                                scrollCount,
                                "Tapped 'View More Orders' • ${SwiggyCaptureController.state.value.capturedThisSession} seen"
                            )
                            AppLogger.vault("A11y tapped View More Orders (step $scrollCount)")
                            // Give Swiggy a few seconds to fetch & render the next batch of orders
                            delay(2400L)
                            continue
                        }
                    }

                    // 2. Small controlled swipe (~34% viewport, slow drag with no fling) so no card is ever
                    // jumped over between bottom-clipped and top-clipped frames; fall back to ACTION_SCROLL_FORWARD.
                    val scrollable = findLargestScrollable(root)
                    var moved = performSwipeUpGesture()
                    if (!moved && scrollable != null) {
                        moved = scrollable.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                    }
                    if (moved) {
                        scrollCount++
                        SwiggyCaptureController.recordScrollStep(scrollCount)
                    }

                    delay(850L)
                    val afterRoot = findActiveSwiggyRoot()
                    val afterLines = if (afterRoot != null) collectTexts(afterRoot, maxNodes = 2000) else emptyList()
                    val afterSig = afterLines.take(40).joinToString("|")

                    // If the gesture didn't advance the list, fall back to ACTION_SCROLL_FORWARD once
                    if (moved && afterSig == sig && scrollable != null) {
                        if (scrollable.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) {
                            delay(850L)
                        }
                    }

                    val finalRoot = findActiveSwiggyRoot()
                    val finalLines = if (finalRoot != null) collectTexts(finalRoot, maxNodes = 2000) else emptyList()
                    if (finalRoot != null && finalLines.isNotEmpty() && SwiggyOrderParser.isOrdersScreen(finalLines)) {
                        val parsedAfter = extractOrdersFromTree(finalRoot, finalLines)
                        if (parsedAfter.isNotEmpty()) {
                            persistOrders(parsedAfter)
                        }
                    }
                    val hasLoadMoreAfter = finalRoot != null && findClickableLoadMore(finalRoot) != null
                    val afterCount = SwiggyCaptureController.state.value.capturedThisSession

                    if (afterCount == beforeCount && !hasLoadMoreAfter) {
                        stagnantScrolls++
                        if (stagnantScrolls in 2 until MAX_STAGNANT_SCROLLS) {
                            // Extra pause in case Swiggy is still loading more orders at the bottom
                            delay(2000L)
                        }
                    } else {
                        stagnantScrolls = 0
                    }

                    if (stagnantScrolls >= MAX_STAGNANT_SCROLLS || scrollCount >= MAX_SCROLL_STEPS) {
                        val finalState = SwiggyCaptureController.state.value
                        SwiggyCaptureController.stopCapture("Swiggy App capture complete")
                        AppLogger.vault(
                            "A11y capture finished: ${finalState.capturedThisSession} seen, +${finalState.newlyAddedThisSession} new in $scrollCount scrolls"
                        )
                        showToast(
                            "LedgeKit: Captured ${finalState.capturedThisSession} Swiggy orders (+${finalState.newlyAddedThisSession} new)"
                        )
                        break
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    AppLogger.warn("A11y loop tick recovered from error", t)
                }
            }
        }
    }

    private fun performSwipeUpGesture(): Boolean {
        return try {
            val dm = resources.displayMetrics
            val x = dm.widthPixels * 0.5f
            val startY = dm.heightPixels * 0.70f
            val endY = dm.heightPixels * 0.36f
            val path = Path().apply {
                moveTo(x, startY)
                lineTo(x, endY)
            }
            val stroke = GestureDescription.StrokeDescription(path, 0L, 550L)
            val gesture = GestureDescription.Builder().addStroke(stroke).build()
            dispatchGesture(gesture, null, null)
        } catch (t: Throwable) {
            AppLogger.warn("A11y swipe gesture failed", t)
            false
        }
    }

    private suspend fun scanActiveSwiggyWindow() {
        val root = findActiveSwiggyRoot() ?: return
        val allLines = collectTexts(root, maxNodes = 2000)
        if (!SwiggyOrderParser.isOrdersScreen(allLines)) return

        val orders = extractOrdersFromTree(root, allLines)
        if (orders.isNotEmpty()) {
            persistOrders(orders)
        }
    }

    private suspend fun persistOrders(orders: List<VaultOrder>) = withContext(Dispatchers.IO) {
        try {
            val mergeRes = OrderVaultStore.mergeOrdersDetailedSuspend(applicationContext, orders)
            SwiggyCaptureController.recordBatch(
                orderIds = orders.map { it.id },
                newlyAdded = mergeRes.newlyAddedCount
            )
            if (mergeRes.newlyAddedCount > 0) {
                AppLogger.vault(
                    "A11y merged ${orders.size} Swiggy cards (+${mergeRes.newlyAddedCount} new, ${mergeRes.updatedCount} updated)"
                )
            }
        } catch (t: Throwable) {
            AppLogger.warn("A11y failed to persist Swiggy orders", t)
        }
    }

    private fun isInstamartTabSelected(root: AccessibilityNodeInfo): Boolean {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 300) {
            val node = queue.removeFirst()
            visited++
            val label = runCatching { node.text?.toString() ?: node.contentDescription?.toString() }.getOrNull()?.trim()
            if (label.equals("Instamart", ignoreCase = true) && runCatching { node.isSelected }.getOrDefault(false)) {
                return true
            }
            val childCount = runCatching { node.childCount }.getOrDefault(0)
            for (i in 0 until childCount) {
                val child = runCatching { node.getChild(i) }.getOrNull()
                if (child != null) queue.add(child)
            }
        }
        return false
    }

    private fun extractOrdersFromTree(root: AccessibilityNodeInfo, allLines: List<String>): List<VaultOrder> {
        val now = System.currentTimeMillis()
        val defaultPlatform = if (isInstamartTabSelected(root)) "Swiggy Instamart" else "Swiggy"
        val found = linkedMapOf<String, VaultOrder>()

        // Strategy A: parse each direct child of the primary scrollable container as an individual order card
        val scrollable = findLargestScrollable(root)
        if (scrollable != null) {
            for (i in 0 until scrollable.childCount) {
                val child = runCatching { scrollable.getChild(i) }.getOrNull() ?: continue
                val cardLines = collectTexts(child, maxNodes = 250)
                val order = SwiggyOrderParser.parseCardNodes(cardLines, now, defaultPlatform, yearTracker)
                if (order != null) {
                    found[order.id] = order
                }
            }
        }

        // Strategy B: flat-tree fallback (also handles 2026 "Ordered: ... • Bill Total: ₹..." footer layout)
        val flatOrders = SwiggyOrderParser.parseFlatScreenLines(allLines, now, defaultPlatform, yearTracker)
        for (o in flatOrders) {
            found.putIfAbsent(o.id, o)
        }

        return found.values.toList()
    }

    private fun collectTexts(root: AccessibilityNodeInfo, maxNodes: Int): List<String> {
        val visibleOnly = collectTextsDfs(root, maxNodes, requireVisible = true)
        if (visibleOnly.isNotEmpty()) return visibleOnly
        return collectTextsDfs(root, maxNodes, requireVisible = false)
    }

    /**
     * Iterative DFS preorder traversal so leaf texts appear in exact top-to-bottom visual reading
     * order (keeping each order card's restaurant, items, and footer grouped together).
     */
    private fun collectTextsDfs(
        root: AccessibilityNodeInfo,
        maxNodes: Int,
        requireVisible: Boolean
    ): List<String> {
        val out = mutableListOf<String>()
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.addLast(root)
        var visited = 0
        while (stack.isNotEmpty() && visited < maxNodes) {
            val node = stack.removeLast()
            visited++
            val visible = !requireVisible || runCatching { node.isVisibleToUser }.getOrDefault(true)
            if (visible) {
                val txt = runCatching { node.text?.toString()?.trim() }.getOrNull()
                if (!txt.isNullOrEmpty()) out.add(txt)
                val desc = runCatching { node.contentDescription?.toString()?.trim() }.getOrNull()
                if (!desc.isNullOrEmpty() && desc != txt) out.add(desc)
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                    val pane = runCatching { node.paneTitle?.toString()?.trim() }.getOrNull()
                    if (!pane.isNullOrEmpty() && pane != txt && pane != desc) out.add(pane)
                }
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                    val state = runCatching { node.stateDescription?.toString()?.trim() }.getOrNull()
                    if (!state.isNullOrEmpty() && state != txt && state != desc) out.add(state)
                }
            }

            // Push children in reverse so index 0 is popped first (preorder)
            val childCount = runCatching { node.childCount }.getOrDefault(0)
            for (i in childCount - 1 downTo 0) {
                val child = runCatching { node.getChild(i) }.getOrNull()
                if (child != null) stack.addLast(child)
            }
        }
        return out
    }

    private fun findLargestScrollable(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var best: AccessibilityNodeInfo? = null
        var bestScore = -1
        val rect = Rect()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 500) {
            val node = queue.removeFirst()
            visited++
            if (runCatching { node.isScrollable }.getOrDefault(false)) {
                node.getBoundsInScreen(rect)
                val height = rect.height().coerceAtLeast(0)
                val width = rect.width().coerceAtLeast(0)
                val verticalBonus = if (height >= width) 10_000 else 0
                val score = verticalBonus + height + node.childCount * 10
                if (score > bestScore) {
                    best = node
                    bestScore = score
                }
            }
            val childCount = runCatching { node.childCount }.getOrDefault(0)
            for (i in 0 until childCount) {
                val child = runCatching { node.getChild(i) }.getOrNull()
                if (child != null) queue.add(child)
            }
        }
        return best
    }

    private fun findClickableLoadMore(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 600) {
            val node = queue.removeFirst()
            visited++
            val label = runCatching { node.text?.toString() ?: node.contentDescription?.toString() }.getOrNull()
            if (SwiggyOrderParser.isLoadMoreLabel(label)) {
                var target: AccessibilityNodeInfo? = node
                var depth = 0
                while (target != null && !target.isClickable && depth < 4) {
                    target = runCatching { target.parent }.getOrNull()
                    depth++
                }
                if (target != null && target.isClickable) return target
            }
            val childCount = runCatching { node.childCount }.getOrDefault(0)
            for (i in 0 until childCount) {
                val child = runCatching { node.getChild(i) }.getOrNull()
                if (child != null) queue.add(child)
            }
        }
        return null
    }

    private fun describeEmptyTree(root: AccessibilityNodeInfo): String {
        val cls = runCatching { root.className?.toString()?.substringAfterLast('.') }.getOrNull() ?: "?"
        val cc = runCatching { root.childCount }.getOrDefault(-1)
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.addLast(root)
        var visited = 0
        var sensitiveCount = 0
        val sampleClasses = mutableListOf<String>()
        while (stack.isNotEmpty() && visited < 200) {
            val n = stack.removeLast()
            visited++
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                if (runCatching { n.isAccessibilityDataSensitive }.getOrDefault(false)) sensitiveCount++
            }
            if (sampleClasses.size < 6) {
                val c = runCatching { n.className?.toString()?.substringAfterLast('.') }.getOrNull() ?: "?"
                val k = runCatching { n.childCount }.getOrDefault(0)
                sampleClasses.add("$c($k)")
            }
            val k = runCatching { n.childCount }.getOrDefault(0)
            for (i in k - 1 downTo 0) {
                runCatching { n.getChild(i) }.getOrNull()?.let { stack.addLast(it) }
            }
        }
        return "cls=$cls, children=$cc, visited=$visited, sens=$sensitiveCount, tree=${sampleClasses.joinToString(">")}"
    }

    private fun showToast(message: String) {
        mainHandler.post {
            Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        private const val MAX_STAGNANT_SCROLLS = 5
        private const val MAX_SCROLL_STEPS = 800
    }
}
