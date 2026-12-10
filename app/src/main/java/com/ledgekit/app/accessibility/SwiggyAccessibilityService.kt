package com.ledgekit.app.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.ledgekit.app.data.AppLogger
import com.ledgekit.app.data.OrderVaultStore
import com.ledgekit.app.data.VaultOrder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Optional, opt-in AccessibilityService scoped strictly to `in.swiggy.android`.
 *
 * - Performs zero work unless [SwiggyCaptureController.state] has `isCapturing == true`.
 * - Extracts past Swiggy & Swiggy Instamart order cards on-device and merges them into
 *   [OrderVaultStore] (Room), where deduplication and failed/cancelled filtering apply.
 * - Optionally auto-scrolls the Past Orders list and taps "View More Orders" until the end.
 */
class SwiggyAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var scanJob: Job? = null
    private var autoScrollJob: Job? = null
    private var lastScreenSignature: String = ""
    private var stagnantScrolls: Int = 0
    private var scrollCount: Int = 0

    override fun onServiceConnected() {
        super.onServiceConnected()
        SwiggyCaptureController.setServiceConnected(true)
        AppLogger.vault("SwiggyAccessibilityService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val state = SwiggyCaptureController.state.value
        if (!state.isCapturing) {
            stopAutoScrollLoop()
            return
        }

        val pkg = event?.packageName?.toString()
        if (pkg != SwiggyCaptureController.SWIGGY_PACKAGE) {
            // User switched away from Swiggy: pause auto-scroll without touching other apps
            stopAutoScrollLoop()
            return
        }

        // Debounce rapid content/scroll events so we never saturate CPU
        scanJob?.cancel()
        scanJob = serviceScope.launch {
            delay(320L)
            scanActiveSwiggyWindow()
            if (SwiggyCaptureController.state.value.isCapturing &&
                SwiggyCaptureController.state.value.autoScrollEnabled
            ) {
                ensureAutoScrollLoop()
            } else {
                stopAutoScrollLoop()
            }
        }
    }

    override fun onInterrupt() {
        stopAutoScrollLoop()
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
        scanJob?.cancel()
        stopAutoScrollLoop()
        SwiggyCaptureController.setServiceConnected(false)
    }

    private fun stopAutoScrollLoop() {
        autoScrollJob?.cancel()
        autoScrollJob = null
    }

    private fun ensureAutoScrollLoop() {
        if (autoScrollJob?.isActive == true) return
        stagnantScrolls = 0
        scrollCount = 0
        lastScreenSignature = ""

        autoScrollJob = serviceScope.launch {
            while (isActive) {
                delay(1450L)
                val st = SwiggyCaptureController.state.value
                if (!st.isCapturing || !st.autoScrollEnabled) break

                val root = rootInActiveWindow ?: continue
                if (root.packageName?.toString() != SwiggyCaptureController.SWIGGY_PACKAGE) {
                    continue
                }

                val allLines = collectTexts(root, maxNodes = 400)
                if (!SwiggyOrderParser.isOrdersScreen(allLines)) {
                    SwiggyCaptureController.updateStatus("Navigate to Swiggy → Account → Past Orders...")
                    continue
                }

                // Parse visible orders before advancing
                val parsedNow = extractOrdersFromTree(root, allLines)
                if (parsedNow.isNotEmpty()) {
                    persistOrders(parsedNow)
                }

                val sig = allLines.take(40).joinToString("|")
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
                        delay(1100L)
                        continue
                    }
                }

                // 2. Otherwise scroll the primary scrollable container forward
                val scrollable = findLargestScrollable(root)
                val scrolled = scrollable?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD) == true
                if (scrolled) {
                    scrollCount++
                    SwiggyCaptureController.recordScrollStep(scrollCount)
                }

                delay(450L)
                val afterRoot = rootInActiveWindow
                val afterLines = if (afterRoot != null && afterRoot.packageName?.toString() == SwiggyCaptureController.SWIGGY_PACKAGE) {
                    collectTexts(afterRoot, maxNodes = 400)
                } else emptyList()
                val afterSig = afterLines.take(40).joinToString("|")
                val afterCount = SwiggyCaptureController.state.value.capturedThisSession

                if (!scrolled || (afterSig == sig && afterCount == beforeCount)) {
                    stagnantScrolls++
                } else {
                    stagnantScrolls = 0
                }
                lastScreenSignature = afterSig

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
            }
        }
    }

    private suspend fun scanActiveSwiggyWindow() {
        val root = rootInActiveWindow ?: return
        if (root.packageName?.toString() != SwiggyCaptureController.SWIGGY_PACKAGE) return

        val allLines = collectTexts(root, maxNodes = 450)
        if (!SwiggyOrderParser.isOrdersScreen(allLines)) return

        val orders = extractOrdersFromTree(root, allLines)
        if (orders.isNotEmpty()) {
            persistOrders(orders)
        }
    }

    private suspend fun persistOrders(orders: List<VaultOrder>) = withContext(Dispatchers.IO) {
        try {
            val mergeRes = OrderVaultStore.mergeOrdersDetailed(applicationContext, orders)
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

    private fun extractOrdersFromTree(root: AccessibilityNodeInfo, allLines: List<String>): List<VaultOrder> {
        val now = System.currentTimeMillis()
        val found = linkedMapOf<String, VaultOrder>()

        // Strategy A: parse each direct child of the primary scrollable container as an individual order card
        val scrollable = findLargestScrollable(root)
        if (scrollable != null) {
            for (i in 0 until scrollable.childCount) {
                val child = scrollable.getChild(i) ?: continue
                val cardLines = collectTexts(child, maxNodes = 80)
                val order = SwiggyOrderParser.parseCardNodes(cardLines, now)
                if (order != null) {
                    found[order.id] = order
                }
            }
        }

        // Strategy B: flat-tree fallback if Compose semantics flattened cards
        if (found.isEmpty()) {
            val flatOrders = SwiggyOrderParser.parseFlatScreenLines(allLines, now)
            for (o in flatOrders) {
                found[o.id] = o
            }
        }

        return found.values.toList()
    }

    private fun collectTexts(root: AccessibilityNodeInfo, maxNodes: Int): List<String> {
        val out = mutableListOf<String>()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < maxNodes) {
            val node = queue.removeFirst()
            visited++
            val txt = node.text?.toString()?.trim()
            if (!txt.isNullOrEmpty()) out.add(txt)
            val desc = node.contentDescription?.toString()?.trim()
            if (!desc.isNullOrEmpty() && desc != txt) out.add(desc)
            for (i in 0 until node.childCount) {
                val child = node.getChild(i)
                if (child != null) queue.add(child)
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
        while (queue.isNotEmpty() && visited < 300) {
            val node = queue.removeFirst()
            visited++
            if (node.isScrollable) {
                node.getBoundsInScreen(rect)
                val height = rect.height().coerceAtLeast(0)
                val width = rect.width().coerceAtLeast(0)
                // Strongly prefer vertical full-screen lists over horizontal carousels
                val verticalBonus = if (height >= width) 10_000 else 0
                val score = verticalBonus + height + node.childCount * 10
                if (score > bestScore) {
                    best = node
                    bestScore = score
                }
            }
            for (i in 0 until node.childCount) {
                val child = node.getChild(i)
                if (child != null) queue.add(child)
            }
        }
        return best
    }

    private fun findClickableLoadMore(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < 350) {
            val node = queue.removeFirst()
            visited++
            val label = node.text?.toString() ?: node.contentDescription?.toString()
            if (SwiggyOrderParser.isLoadMoreLabel(label)) {
                var target: AccessibilityNodeInfo? = node
                var depth = 0
                while (target != null && !target.isClickable && depth < 4) {
                    target = target.parent
                    depth++
                }
                if (target != null && target.isClickable) return target
            }
            for (i in 0 until node.childCount) {
                val child = node.getChild(i)
                if (child != null) queue.add(child)
            }
        }
        return null
    }

    private fun showToast(message: String) {
        mainHandler.post {
            Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        private const val MAX_STAGNANT_SCROLLS = 6
        private const val MAX_SCROLL_STEPS = 160
    }
}
