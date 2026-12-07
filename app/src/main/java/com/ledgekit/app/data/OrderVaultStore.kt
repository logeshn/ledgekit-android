package com.ledgekit.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs
import kotlin.math.round

enum class VaultPlatform(
    val label: String,
    val ordersUrl: String,
    val loginUrl: String,
    val accentHex: Long
) {
    ZOMATO(
        label = "Zomato",
        ordersUrl = "https://www.zomato.com/users/orders",
        loginUrl = "https://www.zomato.com/login",
        accentHex = 0xFFE23744
    ),
    SWIGGY(
        label = "Swiggy",
        ordersUrl = "https://www.swiggy.com/my-account/orders",
        loginUrl = "https://www.swiggy.com/my-account",
        accentHex = 0xFFFC8019
    ),
    INSTAMART(
        label = "Instamart",
        ordersUrl = "https://www.swiggy.com/my-account/orders",
        loginUrl = "https://www.swiggy.com/my-account",
        accentHex = 0xFFFB923C
    ),
    ZEPTO(
        label = "Zepto",
        ordersUrl = "https://www.zeptonow.com/account/orders",
        loginUrl = "https://www.zeptonow.com/account",
        accentHex = 0xFF8B5CF6
    ),
    BLINKIT(
        label = "Blinkit",
        ordersUrl = "https://blinkit.com/account/orders",
        loginUrl = "https://blinkit.com/account",
        accentHex = 0xFFF8CB46
    )
}

data class VaultOrder(
    val id: String,
    val platform: String,
    val restaurant: String,
    val amount: Double,
    val dateMillis: Long,
    val itemsSummary: String,
    val status: String = "Delivered",
    val district: String = "",
    val hasValidDate: Boolean = true,
    val hasTimeComponent: Boolean = true
)

private data class ParsedTimestampResult(
    val millis: Long,
    val hasTime: Boolean
)

object OrderVaultStore {
    private const val PREFS_NAME = "order_vault_prefs"
    private const val KEY_ORDERS = "captured_orders_json" // DEPRECATED: kept for one-time migration to Room
    private const val KEY_SYNCED_IDS = "synced_order_ids"
    private const val KEY_AUTO_SYNC = "auto_sync_enabled"
    private const val KEY_ROOM_MIGRATION_DONE = "room_migration_v1_done"
    private val ORDER_LOCK = Any()

    // ---- Room-backed order storage (P0-3) ----
    // Small scalar preferences (auto_sync, wallet/category IDs, synced ids)
    // stay in SharedPreferences — that is what SharedPreferences is for.
    // The order list itself lives in Room via vault_orders so we don't
    // serialize 10k orders as a single JSON blob.

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun dao(context: Context): AppDao =
        AppDatabase.getInstance(context.applicationContext).dao()

    /**
     * One-time migration from the legacy SharedPreferences JSON blob into
     * the Room `vault_orders` table. Runs once per install, guarded by
     * [KEY_ROOM_MIGRATION_DONE]. After migration the old key is cleared so
     * prefs stays tiny.
     */
    private fun ensureMigratedToRoom(context: Context) {
        val p = prefs(context)
        if (p.getBoolean(KEY_ROOM_MIGRATION_DONE, false)) return
        synchronized(ORDER_LOCK) {
            if (p.getBoolean(KEY_ROOM_MIGRATION_DONE, false)) return
            try {
                val raw = p.getString(KEY_ORDERS, null)
                if (!raw.isNullOrBlank() && raw != "[]") {
                    val arr = JSONArray(raw)
                    val now = System.currentTimeMillis()
                    val entities = ArrayList<VaultOrderEntity>(arr.length())
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val legacy = VaultOrder(
                            id = o.optString("id"),
                            platform = o.optString("platform"),
                            restaurant = o.optString("restaurant"),
                            amount = o.optDouble("amount", 0.0),
                            dateMillis = o.optLong("dateMillis", 0L),
                            itemsSummary = o.optString("itemsSummary"),
                            status = o.optString("status", "Delivered"),
                            district = o.optString("district", ""),
                            hasValidDate = o.optBoolean("hasValidDate", o.optLong("dateMillis", 0L) > 0L),
                            hasTimeComponent = o.optBoolean("hasTimeComponent", true)
                        )
                        if (canonicalOrderId(legacy.id).isNotBlank()) {
                            entities.add(legacy.toEntity(capturedAt = now))
                        }
                    }
                    if (entities.isNotEmpty()) {
                        // Must block here since callers (e.g. initial load in
                        // Composables) expect orders to be present on return.
                        runBlocking {
                            dao(context).insertVaultOrders(entities)
                        }
                    }
                }
            } catch (t: Throwable) {
                AppLogger.warn("OrderVault migration failed; continuing with empty vault", t)
            } finally {
                // Wipe the legacy blob regardless: it was redundant once Room
                // has the data, and if migration failed we don't want a
                // multi-megabyte orphaned string in prefs forever.
                p.edit().remove(KEY_ORDERS).putBoolean(KEY_ROOM_MIGRATION_DONE, true).apply()
            }
        }
    }

    /**
     * Observe the full order list as a Room Flow. Preferred entry point
     * for new code; returns entities mapped to the public [VaultOrder]
     * model so the UI doesn't have to change.
     *
     * The one-time SharedPreferences → Room migration runs on
     * [Dispatchers.IO] on first collection so composition (main thread)
     * is never blocked parsing legacy JSON.
     */
    fun observeOrders(context: Context): Flow<List<VaultOrder>> {
        val appCtx = context.applicationContext
        return dao(appCtx).observeVaultOrders()
            .map { list -> list.map { it.toVaultOrder() }.filterNot { isOrderCancelledOrFailed(it) } }
            .onStart {
                if (!prefs(appCtx).getBoolean(KEY_ROOM_MIGRATION_DONE, false)) {
                    withContext(Dispatchers.IO) { ensureMigratedToRoom(appCtx) }
                }
            }
    }

    fun isStatusCancelledOrFailed(rawStatus: String?): Boolean {
        if (rawStatus.isNullOrBlank()) return false
        val st = rawStatus.lowercase().trim()
        return st.contains("cancel") ||
            st.contains("fail") ||
            st.contains("reject") ||
            st.contains("refund") ||
            st.contains("abort") ||
            st.contains("declin") ||
            st.contains("unpaid") ||
            st.contains("not delivered") ||
            st.contains("undelivered") ||
            st.contains("payment pending") ||
            st.contains("expired") ||
            st.contains("void")
    }

    fun isOrderCancelledOrFailed(order: VaultOrder): Boolean {
        return isStatusCancelledOrFailed(order.status) || isStatusCancelledOrFailed(order.itemsSummary)
    }

    private fun objectHasFailedOrCancelledStatus(obj: JSONObject): Boolean {
        val statusObj = obj.optJSONObject("status")
        val stateObj = obj.optJSONObject("order_state") ?: obj.optJSONObject("state")
        val payObj = obj.optJSONObject("payment") ?: obj.optJSONObject("payment_details")
        val statusCandidates = listOf(
            obj.optString("order_status"),
            obj.optString("orderStatus"),
            obj.optString("delivery_status"),
            obj.optString("deliveryStatus"),
            obj.optString("payment_status"),
            obj.optString("paymentStatus"),
            obj.optString("status_text"),
            obj.optString("statusText"),
            obj.optString("status_message"),
            obj.optString("statusMessage"),
            obj.optString("status"),
            obj.optString("order_state"),
            obj.optString("state"),
            statusObj?.optString("statusMessage"),
            statusObj?.optString("message"),
            statusObj?.optString("title"),
            statusObj?.optString("text"),
            statusObj?.optString("label"),
            statusObj?.optString("status"),
            stateObj?.optString("title"),
            stateObj?.optString("text"),
            stateObj?.optString("status"),
            payObj?.optString("status"),
            payObj?.optString("message")
        )
        if (statusCandidates.any { isStatusCancelledOrFailed(it) }) return true

        for (target in listOfNotNull(obj, statusObj, stateObj, payObj)) {
            val keys = target.keys()
            while (keys.hasNext()) {
                val k = keys.next().lowercase()
                if (k.contains("status") || k.contains("state") || k.contains("payment") || k.contains("message") || k.contains("title") || k.contains("text") || k.contains("label")) {
                    val v = target.opt(k)
                    if (v is String && isStatusCancelledOrFailed(v)) return true
                }
            }
        }
        return deepHasFailedSignal(obj, 0)
    }

    /** Keys whose values are free text (dish names, addresses...) and must not be scanned for status words. */
    private val NON_STATUS_KEY_HINTS = listOf(
        "item", "dish", "product", "menu", "name", "address", "instruction", "note",
        "image", "img", "url", "link", "tag", "review", "rating", "feedback", "coupon", "offer"
    )

    private val FAILED_PHRASE_REGEX = Regex(
        "\\b(payment\\s*(has\\s*)?(failed|unsuccessful|declined|pending)|order\\s*(was\\s*|is\\s*|has\\s*been\\s*)?(cancel+ed|failed|rejected)|" +
            "cancel+ed|failed|failure|rejected|not\\s*delivered|undelivered|aborted|declined)\\b",
        RegexOption.IGNORE_CASE
    )

    /**
     * Zomato/Swiggy/Blinkit put "Payment failed" / "Cancelled" in all sorts of nested
     * label fields (deliveryDetails.deliveryLabel, actionInfo, header text...). Scan every
     * short string in the order object (except free-text keys) plus boolean flags.
     */
    private fun deepHasFailedSignal(node: Any?, depth: Int): Boolean {
        if (depth > 5) return false
        when (node) {
            is JSONObject -> {
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val kl = k.lowercase()
                    val v = node.opt(k)
                    if (v is Boolean) {
                        if (v && (kl.contains("cancel") || kl.contains("fail") || kl.contains("reject")) &&
                            !kl.contains("cancellable") && !kl.contains("can_cancel") && !kl.contains("cancelable") &&
                            !kl.startsWith("is_cancel_") && !kl.startsWith("show") && !kl.startsWith("allow")
                        ) return true
                        continue
                    }
                    if (NON_STATUS_KEY_HINTS.any { kl.contains(it) } &&
                        !kl.contains("status") && !kl.contains("state") && !kl.contains("label") && !kl.contains("message")
                    ) continue
                    when (v) {
                        is String -> if (v.length in 4..90 && FAILED_PHRASE_REGEX.containsMatchIn(v)) return true
                        is JSONObject, is JSONArray -> if (deepHasFailedSignal(v, depth + 1)) return true
                    }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val v = node.opt(i)
                    when (v) {
                        is String -> if (v.length in 4..90 && FAILED_PHRASE_REGEX.containsMatchIn(v)) return true
                        is JSONObject, is JSONArray -> if (deepHasFailedSignal(v, depth + 1)) return true
                    }
                }
            }
        }
        return false
    }

    fun isAutoSyncEnabled(context: Context): Boolean {
        return prefs(context)
            .getBoolean(KEY_AUTO_SYNC, true)
    }

    fun setAutoSyncEnabled(context: Context, enabled: Boolean) {
        prefs(context)
            .edit().putBoolean(KEY_AUTO_SYNC, enabled).apply()
    }

    fun getSyncWalletId(context: Context): Long? {
        val v = prefs(context)
            .getLong("sync_wallet_id", -1L)
        return if (v > 0L) v else null
    }

    fun setSyncWalletId(context: Context, walletId: Long) {
        prefs(context)
            .edit().putLong("sync_wallet_id", walletId).apply()
    }

    fun getSyncCategoryId(context: Context): Long? {
        val v = prefs(context)
            .getLong("sync_category_id", -1L)
        return if (v > 0L) v else null
    }

    fun setSyncCategoryId(context: Context, categoryId: Long) {
        prefs(context)
            .edit().putLong("sync_category_id", categoryId).apply()
    }

    fun clearSyncedIds(context: Context) {
        prefs(context)
            .edit().remove(KEY_SYNCED_IDS).apply()
    }

    fun getSyncStartDateMillis(context: Context): Long {
        val prefs = prefs(context)
        val saved = prefs.getLong("sync_start_date_millis", -1L)
        if (saved > 0L) return saved
        val cal = Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -30)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun setSyncStartDateMillis(context: Context, millis: Long) {
        prefs(context)
            .edit().putLong("sync_start_date_millis", millis).apply()
    }

    fun isIncludeAllOlder(context: Context): Boolean {
        return prefs(context)
            .getBoolean("sync_include_all_older", false)
    }

    fun setIncludeAllOlder(context: Context, includeAll: Boolean) {
        prefs(context)
            .edit().putBoolean("sync_include_all_older", includeAll).apply()
    }

    private fun dayIndex(millis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis / 86_400_000L
    }

    /**
     * Matches a captured VaultOrder against an existing ledger transaction ONLY when:
     * 1) `tx.sourceOrderId` matches `canonicalOrderId(order.id)`, OR
     * 2) Same calendar day + amount within ₹1.50 + corroborating merchant/platform/order-note match
     *    (never deleting unrelated same-day expenses like a ₹100 tea on a ₹100 Zepto order, and
     *     never letting one manual record absorb multiple orders).
     */
    fun findMatchingLedgerTx(
        order: VaultOrder,
        ledgerTxs: List<TransactionEntity>,
        categories: List<CategoryEntity> = emptyList(),
        excludedTxIds: Set<Long> = emptySet()
    ): TransactionEntity? = LedgerMatcher(ledgerTxs).findMatchingLedgerTx(order, excludedTxIds)

    class LedgerMatcher(ledgerTxs: List<TransactionEntity>) {
        private val bySourceOrderId = ledgerTxs
            .filter { !it.sourceOrderId.isNullOrBlank() }
            .associateBy { OrderVaultStore.canonicalOrderId(it.sourceOrderId.orEmpty()) }
        private val expensesByDay = ledgerTxs
            .asSequence()
            .filter { it.type == TxType.EXPENSE }
            .groupBy { OrderVaultStore.dayIndex(it.dateMillis) }

        fun findMatchingLedgerTx(order: VaultOrder, excludedTxIds: Set<Long> = emptySet()): TransactionEntity? {
            val canonId = OrderVaultStore.canonicalOrderId(order.id)
            if (canonId.isNotBlank()) {
                bySourceOrderId[canonId]?.takeIf { it.id !in excludedTxIds }?.let {
                    return it
                }
            }

            val orderDayIdx = OrderVaultStore.dayIndex(order.dateMillis)
            val platLow = order.platform.lowercase().trim()
            val restLow = order.restaurant.lowercase().trim()
            val restTokens = restLow.split(Regex("[^a-z0-9]+")).filter { it.length >= 4 && it !in setOf("swiggy", "zomato", "zepto", "blinkit", "instamart", "food", "restaurant", "mess", "hotel") }

            val candidates = expensesByDay[orderDayIdx].orEmpty().filter { tx ->
                tx.id !in excludedTxIds && abs(tx.amount - order.amount) <= 1.50
            }
            if (candidates.isEmpty()) return null

            return candidates.firstOrNull { tx ->
                val hay = "${tx.title} ${tx.note}".lowercase()
                val hasPlat = platLow.isNotBlank() && hay.contains(platLow)
                val hasRest = restTokens.any { tok -> hay.contains(tok) }
                val hasPipeNote = tx.note.contains("|") && (hasPlat || hasRest)
                hasPlat || hasRest || hasPipeNote
            }
        }

        fun existsInLedger(order: VaultOrder): Boolean = findMatchingLedgerTx(order) != null
    }

    fun existsInLedger(
        order: VaultOrder,
        ledgerTxs: List<TransactionEntity>,
        categories: List<CategoryEntity> = emptyList(),
        excludedTxIds: Set<Long> = emptySet()
    ): Boolean {
        return LedgerMatcher(ledgerTxs).findMatchingLedgerTx(order, excludedTxIds) != null
    }

    fun getSyncedOrderIds(context: Context): Set<String> {
        return prefs(context)
            .getStringSet(KEY_SYNCED_IDS, emptySet())
            ?.toSet() ?: emptySet()
    }

    fun markOrdersSynced(context: Context, ids: Collection<String>) {
        if (ids.isEmpty()) return
        synchronized(ORDER_LOCK) {
            val prefs = prefs(context)
            val updated = (prefs.getStringSet(KEY_SYNCED_IDS, emptySet()) ?: emptySet()).toMutableSet()
            updated.addAll(ids.map { canonicalOrderId(it) })
            prefs.edit().putStringSet(KEY_SYNCED_IDS, updated).apply()
        }
    }

    fun filterUnsynced(context: Context, orders: List<VaultOrder>): List<VaultOrder> {
        val synced = getSyncedOrderIds(context)
        return orders.filter { canonicalOrderId(it.id) !in synced }
    }

    fun loadOrders(context: Context): List<VaultOrder> {
        ensureMigratedToRoom(context)
        // Note: this is a blocking DB read. Pre-caller must ensure it is
        // not on the main thread in hot paths; OrderVaultScreen migrates
        // to observeOrders() (Flow) in P1-1.
        return runBlocking {
            dao(context).getVaultOrdersOnce().map { it.toVaultOrder() }.filterNot { isOrderCancelledOrFailed(it) }
        }
    }

    fun canonicalOrderId(rawId: String): String {
        val trimmed = rawId.trim()
        return when {
            trimmed.startsWith("SWIGGY_IM_", ignoreCase = true) -> "SWIGGY_" + trimmed.substring(10)
            trimmed.startsWith("INSTAMART_", ignoreCase = true) -> "SWIGGY_" + trimmed.substring(10)
            else -> trimmed
        }
    }

    fun deduplicateOrders(orders: List<VaultOrder>): List<VaultOrder> {
        val byKey = linkedMapOf<String, VaultOrder>()
        for (o in orders) {
            if (isOrderCancelledOrFailed(o)) continue
            val canonId = canonicalOrderId(o.id)
            if (canonId.isBlank()) continue
            val normalized = o.copy(id = canonId)
            val existing = byKey[canonId]
            if (existing == null) {
                byKey[canonId] = normalized
            } else {
                val existingIsIm = existing.platform.equals("Swiggy Instamart", ignoreCase = true)
                val newIsIm = normalized.platform.equals("Swiggy Instamart", ignoreCase = true)
                if (existingIsIm && !newIsIm) {
                    byKey[canonId] = normalized
                } else if (normalized.itemsSummary.length > existing.itemsSummary.length) {
                    byKey[canonId] = normalized
                }
            }
        }
        return byKey.values.sortedByDescending { it.dateMillis }
    }

    fun saveOrders(context: Context, orders: List<VaultOrder>) {
        ensureMigratedToRoom(context)
        val clean = deduplicateOrders(orders).map { it.toEntity() }
        // REPLACE semantics: write everything in one transaction and prune
        // rows the caller no longer wants. Cheap because Room inserts are
        // batched and we're keyed on canonicalId. @Transaction ensures the
        // Flow only emits once (no empty flash).
        runBlocking {
            dao(context).replaceAllVaultOrders(clean)
        }
    }

    fun mergeOrders(context: Context, incoming: List<VaultOrder>): List<VaultOrder> {
        ensureMigratedToRoom(context)
        val now = System.currentTimeMillis()
        val incomingEntities = deduplicateOrders(incoming).map { it.toEntity(capturedAt = now) }
        return runBlocking {
            // IGNORE: keep existing (earlier capturedAt / richer itemsSummary)
            // for rows we already know about, only net-new orders insert.
            if (incomingEntities.isNotEmpty()) dao(context).insertVaultOrders(incomingEntities)
            dao(context).getVaultOrdersOnce().map { it.toVaultOrder() }
        }
    }

    /** Remove previously stored orders that turned out to be failed/cancelled. */
    fun purgeOrders(context: Context, canonicalIds: Collection<String>) {
        if (canonicalIds.isEmpty()) return
        ensureMigratedToRoom(context)
        runBlocking { dao(context).deleteVaultOrdersByIds(canonicalIds.map { canonicalOrderId(it) }.distinct()) }
    }

    fun clearOrders(context: Context) {
        ensureMigratedToRoom(context)
        runBlocking { dao(context).clearVaultOrders() }
    }

    fun exportCsv(orders: List<VaultOrder>): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val q = 34.toChar().toString()
        val dq = q + q
        val sb = StringBuilder()
        sb.appendLine("Order ID,Platform,Date,District,Merchant/Restaurant,Amount,Status,Item Count,Items")
        orders.forEach { o ->
            val escMerch = o.restaurant.replace(q, dq)
            val itemsClean = o.itemsSummary.trim()
            val escItems = itemsClean.replace(q, dq)
            val itemCount = if (itemsClean.isBlank()) 0 else itemsClean.split(",").count { it.isNotBlank() }
            sb.appendLine(q + o.id + q + "," + q + o.platform + q + "," + q + fmt.format(Date(o.dateMillis)) + q + "," + q + inferDistrict(o) + q + "," + q + escMerch + q + "," + o.amount + "," + q + o.status + q + "," + itemCount + "," + q + escItems + q)
        }
        return sb.toString()
    }

    fun exportJson(orders: List<VaultOrder>): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val arr = JSONArray()
        orders.forEach { o ->
            val itemsArr = JSONArray()
            o.itemsSummary.split(",").map { it.trim() }.filter { it.isNotBlank() }.forEach { itemsArr.put(it) }
            arr.put(
                JSONObject().apply {
                    put("id", o.id)
                    put("platform", o.platform)
                    put("restaurant", o.restaurant)
                    put("amount", o.amount)
                    put("dateMillis", o.dateMillis)
                    put("dateFormatted", fmt.format(Date(o.dateMillis)))
                    put("district", inferDistrict(o))
                    put("itemsSummary", o.itemsSummary)
                    put("items", itemsArr)
                    put("status", o.status)
                    put("hasValidDate", o.hasValidDate)
                }
            )
        }
        return arr.toString(2)
    }

    fun extractOrdersFromJson(
        platform: VaultPlatform,
        rawJson: String,
        sourceUrl: String = "",
        failedOut: MutableSet<String>? = null
    ): List<VaultOrder> {
        val results = mutableListOf<VaultOrder>()
        val trimmed = rawJson.trim()
        if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) return emptyList()

        val urlHintInstamart = sourceUrl.contains("instamart", ignoreCase = true) ||
            sourceUrl.contains("order_type=DASH", ignoreCase = true) ||
            sourceUrl.contains("/dash/", ignoreCase = true)

        runCatching {
            val root: Any = if (trimmed.startsWith("{")) JSONObject(trimmed) else JSONArray(trimmed)
            walkJson(platform, root, urlHintInstamart, results, failedOut)
        }
        return results.distinctBy { canonicalOrderId(it.id) }
    }

    private fun walkJson(
        platform: VaultPlatform,
        node: Any?,
        urlHintInstamart: Boolean,
        out: MutableList<VaultOrder>,
        failedOut: MutableSet<String>?
    ) {
        when (node) {
            is JSONObject -> {
                parseCandidateOrder(platform, node, urlHintInstamart, failedOut)?.let { out.add(it) }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = node.opt(k)
                    if (v is JSONObject || v is JSONArray) {
                        walkJson(platform, v, urlHintInstamart, out, failedOut)
                    }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val v = node.opt(i)
                    if (v is JSONObject || v is JSONArray) {
                        walkJson(platform, v, urlHintInstamart, out, failedOut)
                    }
                }
            }
        }
    }

    private fun parseCandidateOrder(
        platform: VaultPlatform,
        obj: JSONObject,
        urlHintInstamart: Boolean,
        failedOut: MutableSet<String>? = null
    ): VaultOrder? {
        // Reject coupon/discount/promo objects that merely have "code" + "amount"
        val hasExplicitOrderKey = obj.has("order_id") || obj.has("orderId") ||
            obj.has("order_job_id") || obj.has("job_id") ||
            obj.has("orderNumber") || obj.has("order_number") ||
            obj.has("orderCode") || obj.has("dom_order_id") || obj.has("hashId")
        val hasOrderPayloadSignals = (obj.has("grandTotalAmount") || obj.has("order_total") || obj.has("bill_total") || obj.has("total_amount")) &&
            (obj.has("order_items") || obj.has("orderItems") || obj.has("items") || obj.has("cart_items") ||
                obj.has("line_items") || obj.has("restaurant_name") || obj.has("restaurantName") ||
                obj.has("placedTime") || obj.has("order_time") || obj.has("orderTime"))

        if (!hasExplicitOrderKey && !hasOrderPayloadSignals) return null

        val id = firstNonBlank(
            obj.optString("order_id"),
            obj.optString("orderId"),
            obj.optString("order_job_id"),
            obj.optString("job_id"),
            obj.optString("orderNumber"),
            obj.optString("order_number"),
            obj.optString("orderCode"),
            obj.optString("dom_order_id"),
            obj.optString("hashId"),
            if (hasOrderPayloadSignals) firstNonBlank(obj.optString("cart_id"), obj.optString("id")) else ""
        )
        if (id.isBlank()) return null

        val paymentObj = obj.optJSONObject("payment_info")
            ?: obj.optJSONObject("paymentInfo")
            ?: obj.optJSONObject("bill_details")
            ?: obj.optJSONObject("order_payment_details")

        val currencyUnit = firstNonBlank(
            obj.optString("currencyUnit"),
            obj.optString("currency_unit"),
            paymentObj?.optString("currencyUnit")
        ).uppercase()

        val zeptoGrandRaw = obj.optDouble("grandTotalAmount", -1.0)
        val zeptoAmt = if (zeptoGrandRaw > 0.0) {
            val isPaise = currencyUnit == "PAISE"
            if (isPaise) zeptoGrandRaw / 100.0 else zeptoGrandRaw
        } else -1.0

        val amount = firstPositiveDouble(
            obj.optDouble("order_total", -1.0),
            obj.optDouble("order_total_with_tip", -1.0),
            obj.optDouble("net_total", -1.0),
            obj.optDouble("grandTotal", -1.0),
            obj.optDouble("grand_total", -1.0),
            zeptoAmt,
            obj.optDouble("totalAmount", -1.0),
            obj.optDouble("total_amount", -1.0),
            obj.optDouble("payable_amount", -1.0),
            obj.optDouble("paidAmount", -1.0),
            obj.optDouble("finalAmount", -1.0),
            obj.optDouble("order_payment_amount", -1.0),
            obj.optDouble("bill_amount", -1.0),
            obj.optDouble("bill_total", -1.0),
            obj.optDouble("total_bill", -1.0),
            obj.optDouble("order_amount", -1.0),
            obj.optDouble("cart_total", -1.0),
            obj.optDouble("amount", -1.0),
            paymentObj?.optDouble("total", -1.0) ?: -1.0,
            paymentObj?.optDouble("order_total", -1.0) ?: -1.0,
            paymentObj?.optDouble("amount_paid", -1.0) ?: -1.0,
            parseMoneyString(obj.optString("totalCost")),
            parseMoneyString(obj.optString("displayTotal")),
            parseMoneyString(obj.optString("display_amount")),
            parseMoneyString(obj.optString("formatted_amount")),
            parseMoneyString(obj.optString("formatted_total"))
        )
        if (amount <= 0.0) return null

        val orderTypeRaw = firstNonBlank(
            obj.optString("order_type"),
            obj.optString("orderType"),
            obj.optString("business_line"),
            obj.optString("businessLine"),
            obj.optString("vertical")
        ).lowercase()

        val restNameRaw = firstNonBlank(
            obj.optString("restaurant_name"),
            obj.optString("restaurantName")
        )
        val looksInstamartType = orderTypeRaw.contains("dash") || orderTypeRaw.contains("instamart") ||
            orderTypeRaw.contains("grocery") || urlHintInstamart
        val explicitlyFood = orderTypeRaw == "regular" || orderTypeRaw == "food" ||
            (!looksInstamartType && restNameRaw.isNotBlank() && !restNameRaw.contains("instamart", ignoreCase = true))

        val isInstamart = (platform == VaultPlatform.INSTAMART && !explicitlyFood) ||
            (platform == VaultPlatform.SWIGGY && !explicitlyFood && (
                orderTypeRaw.contains("instamart") ||
                    orderTypeRaw.contains("dash") ||
                    orderTypeRaw.contains("grocery") ||
                    obj.optString("order_title").contains("instamart", ignoreCase = true) ||
                    obj.optString("store_name").contains("instamart", ignoreCase = true) ||
                    (urlHintInstamart && restNameRaw.isBlank())
                ))

        val merchant = firstNonBlank(
            obj.optString("restaurant_name"),
            obj.optString("restaurantName"),
            obj.optJSONObject("resInfo")?.optString("name"),
            obj.optJSONObject("restaurant")?.optString("name"),
            obj.optJSONObject("storeInfo")?.optString("name"),
            obj.optJSONObject("store_info")?.optString("name"),
            obj.optString("store_name"),
            obj.optString("storeName"),
            obj.optString("merchant_name"),
            obj.optString("orderTitle"),
            obj.optString("order_title"),
            if (isInstamart) "Swiggy Instamart" else platform.label
        )

        val tsResult = parseTimestampDetailed(
            obj.opt("ordered_time_in_seconds"),
            obj.opt("order_time"),
            obj.opt("orderTime"),
            obj.opt("orderDateTime"),
            obj.opt("placedTime"),
            obj.opt("deliveredTime"),
            obj.opt("order_date"),
            obj.opt("ordered_on"),
            obj.opt("created_at"),
            obj.opt("createdAt"),
            obj.opt("orderDate"),
            obj.opt("placed_at"),
            obj.opt("placedAt"),
            obj.opt("display_date"),
            obj.opt("formatted_date"),
            obj.opt("date"),
            obj.opt("timestamp")
        )
        val hasValidDate = tsResult != null
        val hasTimeComponent = tsResult?.hasTime ?: true
        val dateMillis = tsResult?.millis ?: 0L

        val itemsList = mutableListOf<String>()
        val itemsArr = obj.optJSONArray("order_items")
            ?: obj.optJSONArray("orderItems")
            ?: obj.optJSONArray("items")
            ?: obj.optJSONArray("cart_items")
            ?: obj.optJSONArray("line_items")
            ?: obj.optJSONArray("dishList")
            ?: obj.optJSONArray("products")
        if (itemsArr != null) {
            for (i in 0 until itemsArr.length()) {
                val rawEl = itemsArr.opt(i)
                if (rawEl is String && rawEl.isNotBlank()) {
                    itemsList.add(rawEl.trim())
                    continue
                }
                val itObj = rawEl as? JSONObject ?: continue
                val name = firstNonBlank(
                    itObj.optString("name"),
                    itObj.optString("display_name"),
                    itObj.optString("product_name"),
                    itObj.optString("dish_name"),
                    itObj.optString("menu_item_name"),
                    itObj.optString("itemName"),
                    itObj.optString("title"),
                    itObj.optString("item_name"),
                    itObj.optString("productName"),
                    itObj.optJSONObject("product")?.optString("name"),
                    itObj.optJSONObject("productVariant")?.optString("name"),
                    itObj.optJSONObject("product_variant")?.optString("name")
                )
                val qty = itObj.optInt("quantity", itObj.optInt("qty", itObj.optInt("count", 1))).coerceAtLeast(1)
                val itemPrice = firstPositiveDouble(
                    itObj.optDouble("final_price", -1.0),
                    itObj.optDouble("total", -1.0),
                    itObj.optDouble("price", -1.0),
                    itObj.optDouble("sellingPrice", -1.0)
                )
                if (name.isNotBlank()) {
                    if (itemPrice > 0.0) {
                        val pStr = if (itemPrice % 1.0 == 0.0) itemPrice.toLong().toString() else String.format(Locale.US, "%.2f", itemPrice)
                        itemsList.add("$name x$qty (₹$pStr)")
                    } else {
                        itemsList.add("$name x$qty")
                    }
                }
            }
        }
        val itemsStr = if (itemsList.isNotEmpty()) {
            itemsList.joinToString(", ")
        } else {
            firstNonBlank(
                obj.optString("dishString"),
                obj.optString("items_summary"),
                obj.optString("item_names"),
                obj.optString("itemsText")
            )
        }
        if (objectHasFailedOrCancelledStatus(obj)) {
            failedOut?.add(canonicalOrderId("${platform.name}_$id"))
            return null
        }
        val status = firstNonBlank(
            obj.optString("order_status"),
            obj.optString("orderStatus"),
            obj.optString("delivery_status"),
            obj.optString("deliveryStatus"),
            obj.optString("status_text"),
            obj.optString("statusText"),
            obj.optString("status"),
            obj.optJSONObject("status")?.optString("statusMessage"),
            obj.optJSONObject("status")?.optString("title"),
            obj.optJSONObject("status")?.optString("text"),
            "Delivered"
        )
        if (isStatusCancelledOrFailed(status)) {
            failedOut?.add(canonicalOrderId("${platform.name}_$id"))
            return null
        }

        val rawLocation = firstNonBlank(
            obj.optString("restaurant_city_name"),
            obj.optString("city_name"),
            obj.optString("cityName"),
            obj.optString("city"),
            obj.optJSONObject("delivery_address")?.optString("city"),
            obj.optJSONObject("delivery_address")?.optString("area"),
            obj.optJSONObject("delivery_address")?.optString("address"),
            obj.optJSONObject("resInfo")?.optJSONObject("locality")?.optString("cityName"),
            obj.optJSONObject("resInfo")?.optJSONObject("locality")?.optString("localityName"),
            obj.optJSONObject("restaurant")?.optString("city"),
            obj.optString("restaurant_area_name"),
            obj.optString("area_name"),
            obj.optString("locality")
        )
        val district = normalizeDistrict(rawLocation)
        val platformLabel = if (isInstamart) "Swiggy Instamart" else platform.label

        return VaultOrder(
            id = canonicalOrderId("${platform.name}_$id"),
            platform = platformLabel,
            restaurant = merchant,
            amount = amount,
            dateMillis = dateMillis,
            itemsSummary = itemsStr,
            status = status,
            district = district,
            hasValidDate = hasValidDate,
            hasTimeComponent = hasTimeComponent
        )
    }

    private fun firstNonBlank(vararg values: String?): String {
        for (v in values) {
            if (!v.isNullOrBlank() && v != "null") return v.trim()
        }
        return ""
    }

    private fun firstPositiveDouble(vararg values: Double): Double {
        for (v in values) {
            if (!v.isNaN() && v > 0.0) return v
        }
        return 0.0
    }

    private fun parseMoneyString(s: String?): Double {
        if (s.isNullOrBlank()) return -1.0
        val cleaned = s.replace(Regex("[^0-9.]"), "")
        return cleaned.toDoubleOrNull() ?: -1.0
    }

    private fun parseTimestampDetailed(vararg raw: Any?): ParsedTimestampResult? {
        for (v in raw) {
            if (v == null) continue
            when (v) {
                is Number -> {
                    val l = v.toLong()
                    if (l > 1_000_000_000_000L) return ParsedTimestampResult(l, true)
                    if (l > 1_000_000_000L) return ParsedTimestampResult(l * 1000L, true)
                }
                is String -> {
                    val s = v.trim().replace(Regex("\\s+"), " ")
                    if (s.isBlank() || s.equals("null", ignoreCase = true)) continue
                    if (Regex("^\\d{1,2}:\\d{2}(?::\\d{2})?\\s*(?:AM|PM|am|pm)?$").matches(s)) continue
                    s.toLongOrNull()?.let { l ->
                        if (l > 1_000_000_000_000L) return ParsedTimestampResult(l, true)
                        if (l > 1_000_000_000L) return ParsedTimestampResult(l * 1000L, true)
                    }
                    val cleanedIso = s.replace(Regex("\\.\\d+(Z|[+-]\\d\\d:?\\d\\d)$"), "$1")
                    val timedPatterns = listOf(
                        "yyyy-MM-dd HH:mm:ss",
                        "yyyy-MM-dd HH:mm",
                        "yyyy-MM-dd'T'HH:mm:ss'Z'",
                        "yyyy-MM-dd'T'HH:mm:ssXXX",
                        "yyyy-MM-dd'T'HH:mm:ss",
                        "MMMM dd, yyyy 'at' hh:mm a",
                        "MMMM d, yyyy 'at' h:mm a",
                        "MMM dd, yyyy 'at' hh:mm a",
                        "MMM d, yyyy 'at' h:mm a",
                        "MMM dd, yyyy, hh:mm a",
                        "MMM d, yyyy, h:mm a",
                        "MMM dd, yyyy hh:mm a",
                        "dd MMM yyyy, hh:mm a",
                        "d MMM yyyy, h:mm a",
                        "dd MMM yyyy hh:mm a",
                        "dd MMM ''yy, hh:mm a",
                        "dd/MM/yyyy HH:mm"
                    )
                    for (pattern in timedPatterns) {
                        val candidate = if (pattern.contains("'T'")) cleanedIso else s
                        val parsed = runCatching {
                            val sdf = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
                            if (pattern.endsWith("'Z'")) sdf.timeZone = TimeZone.getTimeZone("UTC")
                            sdf.parse(candidate)
                        }.getOrNull()
                        if (parsed != null) return ParsedTimestampResult(parsed.time, true)
                    }

                    val dateOnlyPatterns = listOf("yyyy-MM-dd", "dd MMM ''yy", "dd MMM yyyy", "d MMM yyyy", "MMM dd, yyyy", "dd/MM/yyyy")
                    for (pattern in dateOnlyPatterns) {
                        val parsed = runCatching {
                            SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }.parse(s)
                        }.getOrNull()
                        if (parsed != null) return ParsedTimestampResult(parsed.time, false)
                    }

                    val currentYear = Calendar.getInstance().get(Calendar.YEAR)
                    val yearlessTimed = listOf("dd MMM, hh:mm a yyyy", "d MMM, h:mm a yyyy", "dd MMM hh:mm a yyyy", "MMM dd, hh:mm a yyyy")
                    for (pattern in yearlessTimed) {
                        val parsed = runCatching {
                            SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }.parse("$s $currentYear")
                        }.getOrNull()
                        if (parsed != null) {
                            val cal = Calendar.getInstance().apply { time = parsed }
                            if (cal.timeInMillis > System.currentTimeMillis() + 86_400_000L) {
                                cal.add(Calendar.YEAR, -1)
                            }
                            return ParsedTimestampResult(cal.timeInMillis, true)
                        }
                    }

                    val yearlessDateOnly = runCatching {
                        SimpleDateFormat("dd MMM yyyy", Locale.US).apply { isLenient = false }.parse("$s $currentYear")
                    }.getOrNull()
                    if (yearlessDateOnly != null) {
                        val cal = Calendar.getInstance().apply { time = yearlessDateOnly }
                        if (cal.timeInMillis > System.currentTimeMillis() + 86_400_000L) {
                            cal.add(Calendar.YEAR, -1)
                        }
                        return ParsedTimestampResult(cal.timeInMillis, false)
                    }
                }
            }
        }
        return null
    }

    fun parseTimestampOrNull(vararg raw: Any?): Long? = parseTimestampDetailed(*raw)?.millis

    fun normalizeDistrict(raw: String?): String {
        val s = raw?.trim().orEmpty()
        if (s.isBlank() || s.equals("null", ignoreCase = true)) return ""
        val low = s.lowercase()
        val mapping = listOf(
            "chennai" to "Chennai",
            "ramapuram" to "Chennai",
            "porur" to "Chennai",
            "guindy" to "Chennai",
            "ashok nagar" to "Chennai",
            "tambaram" to "Chennai",
            "velachery" to "Chennai",
            "adyar" to "Chennai",
            "karur" to "Karur",
            "gandhigramam" to "Karur",
            "tiruchirappalli" to "Tiruchirappalli",
            "trichy" to "Tiruchirappalli",
            "thanjavur" to "Thanjavur",
            "kumbakonam" to "Thanjavur",
            "coimbatore" to "Coimbatore",
            "madurai" to "Madurai",
            "salem" to "Salem",
            "erode" to "Erode",
            "vellore" to "Vellore",
            "bengaluru" to "Bengaluru",
            "bangalore" to "Bengaluru",
            "puducherry" to "Puducherry",
            "pondicherry" to "Puducherry",
            "ooty" to "Nilgiris",
            "nilgiris" to "Nilgiris"
        )
        for ((k, v) in mapping) {
            if (low.contains(k)) return v
        }
        val part = if (s.contains(",")) s.substringAfterLast(",").trim() else s
        return part.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
    }

    fun inferDistrict(order: VaultOrder): String {
        val direct = normalizeDistrict(order.district)
        if (direct.isNotBlank()) return direct
        val fromText = normalizeDistrict("${order.restaurant} ${order.itemsSummary}")
        if (fromText.isNotBlank() && fromText != "${order.restaurant} ${order.itemsSummary}".trim()) {
            return fromText
        }
        return "Other / Unspecified"
    }

    fun isSmartCategoryEnabled(context: Context): Boolean {
        return prefs(context)
            .getBoolean("sync_smart_category", true)
    }

    fun setSmartCategoryEnabled(context: Context, enabled: Boolean) {
        prefs(context)
            .edit().putBoolean("sync_smart_category", enabled).apply()
    }

    fun resolveSmartCategoryId(
        order: VaultOrder,
        categories: List<CategoryEntity>,
        fallbackCategoryId: Long?
    ): Long {
        val expenseCats = categories.filter { !it.isIncome }
        if (expenseCats.isEmpty()) return fallbackCategoryId ?: 1L

        val catMap = expenseCats.associateBy { it.id }
        fun findByName(vararg keywords: String, parentName: String? = null): Long? {
            for (kw in keywords) {
                val match = expenseCats.firstOrNull { c ->
                    val nameOk = c.name.equals(kw, ignoreCase = true) || c.name.contains(kw, ignoreCase = true)
                    val parentOk = if (parentName == null) true else {
                        val p = c.parentCategoryId?.let { catMap[it] }
                        p != null && p.name.contains(parentName, ignoreCase = true)
                    }
                    nameOk && parentOk
                }
                if (match != null) return match.id
            }
            return null
        }

        val hay = "${order.restaurant} ${order.itemsSummary}".lowercase()
        val plat = order.platform.lowercase()

        if (plat.contains("zepto") || plat.contains("blinkit") || plat.contains("instamart")) {
            if (hay.contains("medicine") || hay.contains("tablet") || hay.contains("pharmacy") || hay.contains("syrup") || hay.contains("bandage")) {
                findByName("Medical Expense", "Medical")?.let { return it }
            }
            if (hay.contains("shampoo") || hay.contains("toothpaste") || hay.contains("toothbrush") || hay.contains("sunscreen") || hay.contains("face wash") || hay.contains("soap") || hay.contains("deodorant")) {
                findByName("Personal Care")?.let { return it }
            }
            if (hay.contains("chips") || hay.contains("lays") || hay.contains("kurkure") || hay.contains("biscuit") ||
                hay.contains("chocolate") || hay.contains("ice cream") || hay.contains("kulfi") || hay.contains("cake") ||
                hay.contains("cookie") || hay.contains("namkeen") || hay.contains("mixture") || hay.contains("cola") ||
                hay.contains("coke") || hay.contains("pepsi") || hay.contains("sprite") || hay.contains("juice")
            ) {
                findByName("Snacks")?.let { return it }
            }
            if (hay.contains("tea") || hay.contains("coffee") || hay.contains("bru") || hay.contains("nescafe")) {
                findByName("Tea & Coffee", "Coffee", "Tea")?.let { return it }
            }
            findByName("Groceries", "Home & Groceries")?.let { return it }
        }

        if (hay.contains("teabon") || hay.contains("chai") || hay.contains("coffee") ||
            Regex("\\btea\\b").containsMatchIn(hay)
        ) {
            findByName("Tea & Coffee", "Coffee", "Tea")?.let { return it }
        }

        if (hay.contains("sweet") || hay.contains("mithai") || hay.contains("anandhaas") ||
            hay.contains("ice cream") || hay.contains("baskin") || hay.contains("ibaco") ||
            hay.contains("kulfi") || hay.contains("waffle") || hay.contains("cake") ||
            hay.contains("pastry") || hay.contains("brownie") || hay.contains("milkshake") ||
            hay.contains("frozen bottle") || hay.contains("juice") || hay.contains("katli")
        ) {
            findByName("Snacks")?.let { return it }
        }

        // Date-only (00:00 without a real time) should not be guessed as Dinner/Night
        if (!order.hasTimeComponent) {
            return findByName("Food Delivery", "Food") ?: fallbackCategoryId ?: expenseCats.first().id
        }

        val hour = Calendar.getInstance().apply { timeInMillis = order.dateMillis }.get(Calendar.HOUR_OF_DAY)
        val mealSub = when (hour) {
            in 5..10 -> findByName("Breakfast", parentName = "Food") ?: findByName("Breakfast")
            in 11..15 -> findByName("Lunch", parentName = "Food") ?: findByName("Lunch")
            in 16..17 -> findByName("Snacks") ?: findByName("Lunch", parentName = "Food")
            else -> findByName("Dinner", parentName = "Food") ?: findByName("Dinner")
        }
        if (mealSub != null) return mealSub

        return findByName("Food") ?: fallbackCategoryId ?: expenseCats.first().id
    }

    fun formatCategoryPath(categoryId: Long, categories: List<CategoryEntity>): String {
        val catMap = categories.associateBy { it.id }
        val c = catMap[categoryId] ?: return "Food"
        val p = c.parentCategoryId?.let { catMap[it] }
        return if (p != null) "${p.name} - ${c.name}" else c.name
    }

    private const val KEY_DISMISSED_ORDERS = "order_vault_dismissed_ids"

    fun loadDismissedOrderIds(context: Context): Set<String> {
        val prefs = prefs(context)
        return prefs.getStringSet(KEY_DISMISSED_ORDERS, emptySet())?.toSet() ?: emptySet()
    }

    fun dismissOrder(context: Context, orderId: String) {
        val canon = canonicalOrderId(orderId)
        if (canon.isBlank()) return
        val prefs = prefs(context)
        val cur = prefs.getStringSet(KEY_DISMISSED_ORDERS, emptySet())?.toMutableSet() ?: mutableSetOf()
        cur.add(canon)
        prefs.edit().putStringSet(KEY_DISMISSED_ORDERS, cur).apply()
    }

    fun findSameDayExpenseCandidates(
        order: VaultOrder,
        existingTransactions: List<TransactionEntity>,
        windowDays: Int = 1
    ): List<TransactionEntity> {
        val windowMs = windowDays * 86_400_000L
        return existingTransactions
            .filter { tx ->
                tx.type == TxType.EXPENSE &&
                    kotlin.math.abs(tx.dateMillis - order.dateMillis) <= windowMs
            }
            .sortedBy { tx -> kotlin.math.abs(tx.amount - order.amount) }
    }

    fun buildCleanLedgerTitle(
        order: VaultOrder,
        resolvedCategoryName: String?,
        formattedCategoryPath: String? = null
    ): String {
        val dist = inferDistrict(order).takeIf { it != "Other / Unspecified" }
        val rawSub = resolvedCategoryName?.trim()?.takeIf { it.isNotBlank() }
            ?: formattedCategoryPath?.substringAfterLast(" - ")?.trim()?.takeIf { it.isNotBlank() }
            ?: "Dinner"
        val lower = rawSub.lowercase()
        val isMealWithCity = lower in setOf("breakfast", "lunch", "dinner", "snacks")
        return when {
            isMealWithCity && dist != null -> "$rawSub - $dist Online Order"
            else -> "$rawSub - Online Order"
        }
    }

    fun buildCleanLedgerNote(order: VaultOrder): String {
        val dist = inferDistrict(order)
        val parts = mutableListOf(order.platform)
        if (order.restaurant.isNotBlank() && !order.restaurant.equals(order.platform, ignoreCase = true)) {
            parts.add(order.restaurant)
        }
        if (dist != "Other / Unspecified") {
            parts.add(dist)
        }
        if (order.itemsSummary.isNotBlank()) {
            parts.add("Items: ${order.itemsSummary}")
        }
        return parts.joinToString(" | ")
    }

    fun isOrderVaultSyncedTx(tx: TransactionEntity): Boolean {
        if (!tx.sourceOrderId.isNullOrBlank()) return true
        val t = tx.title.trim()
        val n = tx.note.trim()
        val suffixes = listOf("(Zomato)", "(Swiggy)", "(Swiggy Instamart)", "(Instamart)", "(Zepto)", "(Blinkit)")
        if (suffixes.any { t.endsWith(it, ignoreCase = true) }) return true
        val notePrefixes = listOf("Zomato |", "Swiggy |", "Swiggy Instamart |", "Instamart |", "Zepto |", "Blinkit |")
        return notePrefixes.any { n.startsWith(it, ignoreCase = true) }
    }

    fun extractPlatformAndMerchant(tx: TransactionEntity): Pair<String, String> {
        val t = tx.title.trim()
        val m = Regex("^(.+?)\\s*\\((Zomato|Swiggy Instamart|Swiggy|Instamart|Zepto|Blinkit)\\)$", RegexOption.IGNORE_CASE).find(t)
        if (m != null) {
            return m.groupValues[2].trim() to m.groupValues[1].trim()
        }
        val n = tx.note.trim()
        if (n.contains("|")) {
            val parts = n.split("|").map { it.trim() }
            val plat = parts.getOrNull(0).orEmpty()
            val candidateMerch = parts.getOrNull(1)?.takeIf { seg ->
                seg.isNotBlank() &&
                    !seg.startsWith("Items:", ignoreCase = true) &&
                    !Regex("^\\d{1,2}:\\d{2}\\s*(?:AM|PM|am|pm)$").matches(seg) &&
                    !seg.startsWith("Arrived in", ignoreCase = true) &&
                    normalizeDistrict(seg).isBlank()
            }
            val merch = candidateMerch ?: plat
            return plat to merch
        }
        return "" to t
    }

    fun parseDateFromFreeText(text: String?): Long? {
        if (text.isNullOrBlank()) return null
        val iso = Regex("\\b(20\\d{2}-\\d{2}-\\d{2}(?:[T ]\\d{2}:\\d{2}(?::\\d{2})?)?)\\b").find(text)
        if (iso != null) {
            parseTimestampOrNull(iso.groupValues[1])?.let { return it }
        }
        val m = Regex("\\b(\\d{1,2}\\s+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*(?:[,\\s]+\\d{2,4})?(?:[,\\s]+\\d{1,2}:\\d{2}\\s*(?:AM|PM|am|pm)?)?)\\b", RegexOption.IGNORE_CASE).find(text)
        if (m != null) {
            parseTimestampOrNull(m.groupValues[1])?.let { return it }
        }
        val slash = Regex("\\b(\\d{1,2}/\\d{1,2}/20\\d{2})\\b").find(text)
        return if (slash != null) parseTimestampOrNull(slash.groupValues[1]) else null
    }

    fun collectCandidateObjectsDeep(node: Any?, out: MutableList<JSONObject>, depth: Int = 0) {
        if (node == null || depth > 8) return
        when (node) {
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectCandidateObjectsDeep(node.opt(i), out, depth + 1)
                }
            }
            is JSONObject -> {
                val hasOrderKey = node.has("order_id") || node.has("orderId") || node.has("order_job_id") ||
                    node.has("orderNumber") || node.has("order_number") || node.has("orderCode") ||
                    node.has("cart_id") || node.has("dom_order_id") ||
                    ((node.has("grandTotalAmount") || node.has("order_total") || node.has("bill_total") || node.has("total_amount")) &&
                        (node.has("order_items") || node.has("items") || node.has("cart_items") || node.has("line_items") || node.has("restaurant_name") || node.has("placedTime") || node.has("order_time")))
                if (hasOrderKey) {
                    out.add(node)
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val child = node.opt(k)
                    if (child is JSONObject || child is JSONArray) {
                        collectCandidateObjectsDeep(child, out, depth + 1)
                    }
                }
            }
        }
    }
}
