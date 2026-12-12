package com.ledgekit.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

enum class VaultPlatform(
    val label: String,
    val ordersUrl: String,
    val loginUrl: String,
    val accentHex: Long
) {
    ZOMATO(
        label = "Zomato",
        ordersUrl = "https://www.zomato.com/",
        loginUrl = "https://www.zomato.com/",
        accentHex = 0xFFE23744
    ),
    SWIGGY(
        label = "Swiggy",
        ordersUrl = "https://www.swiggy.com/my-account",
        loginUrl = "https://www.swiggy.com/",
        accentHex = 0xFFFC8019
    ),
    INSTAMART(
        label = "Instamart",
        ordersUrl = "https://instamart.in/",
        loginUrl = "https://instamart.in/",
        accentHex = 0xFFFB923C
    ),
    ZEPTO(
        label = "Zepto",
        ordersUrl = "https://www.zepto.com/account/orders",
        loginUrl = "https://www.zepto.com/account",
        accentHex = 0xFF8B5CF6
    ),
    BLINKIT(
        label = "Blinkit",
        ordersUrl = "https://blinkit.com/account/orders",
        loginUrl = "https://blinkit.com/account",
        accentHex = 0xFFF8CB46
    ),
    AMAZON(
        label = "Amazon",
        ordersUrl = "https://www.amazon.in/gp/css/order-history",
        loginUrl = "https://www.amazon.in/ap/signin",
        accentHex = 0xFFFF9900
    ),
    FLIPKART(
        label = "Flipkart",
        ordersUrl = "https://www.flipkart.com/account/orders",
        loginUrl = "https://www.flipkart.com/account/login",
        accentHex = 0xFF2874F0
    ),
    BIGBASKET(
        label = "BigBasket",
        ordersUrl = "https://www.bigbasket.com/member/order/",
        loginUrl = "https://www.bigbasket.com/auth/login/",
        accentHex = 0xFF84C225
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

data class VaultMergeResult(
    val allOrders: List<VaultOrder>,
    val newlyAddedCount: Int,
    val updatedCount: Int
)

data class ConsolidatedMatchCandidate(
    val transaction: TransactionEntity,
    val orders: List<VaultOrder>,
    val remainingAmount: Double = 0.0,
    val alreadyLinkedCount: Int = 0
)

data class AutoMatchAction(
    val transaction: TransactionEntity,
    val orders: List<VaultOrder>,
    val isConsolidated: Boolean
)

data class AutoMatchPlan(
    val actions: List<AutoMatchAction>,
    val unmatchedCount: Int
)

private data class ParsedTimestampResult(
    val millis: Long,
    val hasTime: Boolean
)

private sealed class CandidateParseResult {
    data object NotAnOrder : CandidateParseResult()
    data class Rejected(val canonicalId: String) : CandidateParseResult()
    data class Accepted(val order: VaultOrder) : CandidateParseResult()
}

object OrderVaultStore {
    private const val PREFS_NAME = "order_vault_prefs"
    private const val KEY_ORDERS = "captured_orders_json" // DEPRECATED: kept for one-time migration to Room
    private const val KEY_SYNCED_IDS = "synced_order_ids"
    private const val KEY_AUTO_SYNC = "auto_sync_enabled"
    private const val KEY_ROOM_MIGRATION_DONE = "room_migration_v1_done"
    private const val KEY_DISMISSED_ORDERS = "order_vault_dismissed_ids"
    private val ORDER_LOCK = Any()

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun db(context: Context): AppDatabase =
        AppDatabase.getInstance(context.applicationContext)

    private fun dao(context: Context): AppDao = db(context).dao()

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
                        if (canonicalOrderId(legacy.id).isNotBlank() && !isOrderCancelledOrFailed(legacy)) {
                            entities.add(legacy.toEntity(capturedAt = now))
                        }
                    }
                    if (entities.isNotEmpty()) {
                        runBlocking { dao(context).insertVaultOrders(entities) }
                    }
                }
                p.edit().remove(KEY_ORDERS).putBoolean(KEY_ROOM_MIGRATION_DONE, true).apply()
            } catch (t: Throwable) {
                AppLogger.warn("OrderVault migration failed; preserving legacy data for next retry", t)
            }
        }
    }

    fun observeOrders(context: Context): Flow<List<VaultOrder>> {
        val appCtx = context.applicationContext
        return dao(appCtx).observeVaultOrders()
            .map { list -> deduplicateOrders(list.map { it.toVaultOrder() }.filterNot { isOrderCancelledOrFailed(it) }) }
            .onStart {
                if (!prefs(appCtx).getBoolean(KEY_ROOM_MIGRATION_DONE, false)) {
                    withContext(Dispatchers.IO) { ensureMigratedToRoom(appCtx) }
                }
            }
    }

    private fun normalizeStatusText(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw
            .replace(Regex("([a-z0-9])([A-Z])"), "$1 $2")
            .replace(Regex("([A-Z]+)([A-Z][a-z])"), "$1 $2")
            .replace('_', ' ')
            .replace('-', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
            .lowercase()
    }

    private val CANCELLED_OR_FAILED_REGEX = Regex(
        "\\b(?:(?:order|payment|txn|tx)?(?:cancel\\w*|fail\\w*|reject\\w*|refund\\w*|abort\\w*|declin\\w*)|unpaid|unsuccessful|incomplete|not delivered|undelivered|not placed|not completed|payment pending|awaiting payment|user dropped|dropped|expired|reversed|chargeback|timed out|timeout|abandoned|void|voided)\\b"
    )

    fun isStatusCancelledOrFailed(rawStatus: String?): Boolean {
        val st = normalizeStatusText(rawStatus)
        if (st.isBlank() || st == "null") return false
        return CANCELLED_OR_FAILED_REGEX.containsMatchIn(st)
    }

    private fun isPaymentStatusUnsuccessful(rawStatus: String?): Boolean {
        val st = normalizeStatusText(rawStatus)
        if (st.isBlank() || st == "null") return false
        if (isStatusCancelledOrFailed(st)) return true
        return st == "pending" ||
            st == "initiated" ||
            st == "created" ||
            st == "error" ||
            st == "new" ||
            st == "attempted" ||
            st == "processing" ||
            st == "not paid"
    }

    fun isOrderCancelledOrFailed(order: VaultOrder): Boolean {
        return isStatusCancelledOrFailed(order.status) || isStatusCancelledOrFailed(order.itemsSummary)
    }

    private val CANCEL_REASON_KEYS = listOf(
        "cancel_reason", "cancellation_reason", "cancellation_message",
        "cancelled_by", "canceled_by", "failure_reason", "fail_reason",
        "payment_failure_reason", "rejection_reason", "reject_reason"
    )

    private val NEGATIVE_BOOL_KEYS = listOf(
        "is_cancelled", "isCancelled", "is_canceled", "isCanceled",
        "is_failed", "isFailed", "is_payment_failed", "isPaymentFailed",
        "payment_failed", "is_refund_initiated", "refund_initiated",
        "is_refunded", "isRefunded", "isOrderCancelled", "order_cancelled"
    )

    private val PAYMENT_STATUS_KEYS = listOf(
        "payment_status", "paymentStatus", "payment_txn_status", "paymentTxnStatus",
        "pg_status", "pgStatus", "txn_status", "txnStatus", "payment_state", "paymentState"
    )

    private val NON_STATUS_KEY_HINTS = listOf(
        "item", "dish", "product", "menu", "name", "address", "instruction", "note",
        "image", "img", "url", "link", "review", "rating", "feedback", "coupon", "offer",
        "policy", "disclaimer", "faq", "help", "terms", "tooltip", "tnc", "banner",
        "promo", "description", "desc", "cancellable", "cancelable", "can_cancel",
        "support", "chat", "template", "config", "analytics", "experiment", "retry",
        "placeholder", "hint"
    )

    private val STATUS_KEY_HINTS = listOf(
        "status", "state", "payment", "delivery", "label", "message", "title",
        "subtitle", "text", "header", "badge", "pill", "reason", "cancel", "fail", "refund"
    )

    private val FAILED_PHRASE_REGEX = Regex(
        "\\b(payment\\s*(has\\s*)?(failed|failure|unsuccessful|declined|pending|aborted|expired|dropped|incomplete|cancel+ed|reversed)|" +
            "txn\\s*(failed|failure|aborted|declined|pending)|" +
            "transaction\\s*(failed|failure|declined|aborted|reversed)|" +
            "order\\s*(was\\s*|is\\s*|has\\s*been\\s*)?(cancel+ed|failed|rejected|aborted|declined|refunded|unsuccessful|incomplete)|" +
            "auto\\s*cancel+ed|user\\s*cancel+ed|user\\s*dropped|" +
            "cancel+ed|failed|failure|rejected|unsuccessful|not\\s*delivered|undelivered|aborted|declined|" +
            "refunded|refund\\s*initiated|payment\\s*pending|awaiting\\s*payment|chargeback|timed\\s*out)\\b",
        RegexOption.IGNORE_CASE
    )

    private fun isMeaningfulReason(raw: String?): Boolean {
        val s = raw?.trim().orEmpty()
        if (s.isBlank()) return false
        val low = s.lowercase()
        return low != "null" && low != "none" && low != "n/a" && low != "0" && low != "false" && low != "-"
    }

    private fun objectHasFailedOrCancelledStatus(obj: JSONObject): Boolean {
        val statusObj = obj.optJSONObject("status")
        val stateObj = obj.optJSONObject("order_state") ?: obj.optJSONObject("state")
        val payObj = obj.optJSONObject("payment")
            ?: obj.optJSONObject("payment_details")
            ?: obj.optJSONObject("payment_info")
            ?: obj.optJSONObject("paymentInfo")
            ?: obj.optJSONObject("order_payment_details")
        val deliveryObj = obj.optJSONObject("deliveryDetails")
            ?: obj.optJSONObject("delivery_details")
            ?: obj.optJSONObject("delivery_info")

        val targets = listOfNotNull(obj, statusObj, stateObj, payObj, deliveryObj)

        // 1. Explicit boolean / numeric failure/cancellation flags
        for (target in targets) {
            for (flagKey in NEGATIVE_BOOL_KEYS) {
                val v = target.opt(flagKey)
                if (v is Boolean && v) return true
                if (v is Number && v.toInt() == 1) return true
                if (v is String && v.equals("true", ignoreCase = true)) return true
            }
            // 2. Explicit cancellation / failure reason strings
            for (reasonKey in CANCEL_REASON_KEYS) {
                if (isMeaningfulReason(target.optString(reasonKey))) return true
            }
            // 3. Explicit payment status keys (also rejects "pending", "initiated", "created", "error")
            for (payKey in PAYMENT_STATUS_KEYS) {
                val v = target.opt(payKey)
                if (v is String && isPaymentStatusUnsuccessful(v)) return true
            }
        }

        // 4. General status/state/label scan using ORIGINAL key casing (fixes camelCase opt() bug!)
        for (target in targets) {
            val keys = target.keys()
            while (keys.hasNext()) {
                val origKey = keys.next()
                val kl = origKey.lowercase()
                if (NON_STATUS_KEY_HINTS.any { kl.contains(it) }) continue
                if (STATUS_KEY_HINTS.any { kl.contains(it) }) {
                    val v = target.opt(origKey)
                    if (v is String) {
                        if (kl.contains("payment") && kl.contains("status") && isPaymentStatusUnsuccessful(v)) return true
                        if (isStatusCancelledOrFailed(v)) return true
                        val norm = normalizeStatusText(v)
                        if (kl == "order_status" || kl == "orderstatus" || kl == "status" || kl == "state") {
                            if (norm == "pending" || norm == "initiated" || norm == "created" || norm == "error") return true
                        }
                    }
                }
            }
        }

        // If top-level order/delivery status is explicitly Delivered/Completed (and steps 1-4 passed
        // with no payment failure or cancel reason), do not let nested item-level partial refunds
        // or doorstep delivery notes false-reject the whole order.
        val topStatus = normalizeStatusText(
            firstNonBlank(
                obj.optString("order_status"),
                obj.optString("orderStatus"),
                obj.optString("order_delivery_status"),
                obj.optString("delivery_status"),
                obj.optString("deliveryStatus"),
                obj.optString("status")
            )
        )
        if (topStatus == "delivered" || topStatus == "completed" || topStatus == "order delivered") {
            return false
        }

        // 5. Deep scan for nested Zomato/Swiggy/Blinkit/Zepto status labels
        return deepHasFailedSignal(obj, 0, parentKeyIsStatus = false)
    }

    private fun deepHasFailedSignal(node: Any?, depth: Int, parentKeyIsStatus: Boolean): Boolean {
        if (depth > 8) return false
        when (node) {
            is JSONObject -> {
                val keys = node.keys()
                while (keys.hasNext()) {
                    val origKey = keys.next()
                    val kl = origKey.lowercase()
                    val v = node.opt(origKey)
                    if (v is Boolean) {
                        if (v && (kl.contains("cancel") || kl.contains("fail") || kl.contains("reject") || kl.contains("refund")) &&
                            !kl.contains("cancellable") && !kl.contains("can_cancel") && !kl.contains("cancelable") &&
                            !kl.startsWith("is_cancel_") && !kl.startsWith("show") && !kl.startsWith("allow") &&
                            !kl.contains("policy")
                        ) return true
                        continue
                    }
                    if (NON_STATUS_KEY_HINTS.any { kl.contains(it) }) continue
                    val keyIsStatus = parentKeyIsStatus || STATUS_KEY_HINTS.any { kl.contains(it) }
                    when (v) {
                        is String -> {
                            if (keyIsStatus && v.length in 3..110) {
                                val norm = normalizeStatusText(v)
                                if (FAILED_PHRASE_REGEX.containsMatchIn(norm)) return true
                                if (kl.contains("payment") && kl.contains("status") && isPaymentStatusUnsuccessful(norm)) return true
                            }
                        }
                        is JSONObject, is JSONArray -> {
                            if (deepHasFailedSignal(v, depth + 1, keyIsStatus)) return true
                        }
                    }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val v = node.opt(i)
                    when (v) {
                        is String -> {
                            if (parentKeyIsStatus && v.length in 3..110) {
                                val norm = normalizeStatusText(v)
                                if (FAILED_PHRASE_REGEX.containsMatchIn(norm)) return true
                            }
                        }
                        is JSONObject, is JSONArray -> {
                            if (deepHasFailedSignal(v, depth + 1, parentKeyIsStatus)) return true
                        }
                    }
                }
            }
        }
        return false
    }

    fun isAutoSyncEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_AUTO_SYNC, true)
    fun setAutoSyncEnabled(context: Context, enabled: Boolean) { prefs(context).edit().putBoolean(KEY_AUTO_SYNC, enabled).apply() }

    fun getSyncWalletId(context: Context): Long? = prefs(context).getLong("sync_wallet_id", -1L).takeIf { it > 0L }
    fun setSyncWalletId(context: Context, walletId: Long) { prefs(context).edit().putLong("sync_wallet_id", walletId).apply() }
    fun clearSyncWalletId(context: Context) { prefs(context).edit().remove("sync_wallet_id").apply() }

    fun getSyncCategoryId(context: Context): Long? = prefs(context).getLong("sync_category_id", -1L).takeIf { it > 0L }
    fun setSyncCategoryId(context: Context, categoryId: Long) { prefs(context).edit().putLong("sync_category_id", categoryId).apply() }
    fun clearSyncCategoryId(context: Context) { prefs(context).edit().remove("sync_category_id").apply() }

    fun clearSyncedIds(context: Context) { prefs(context).edit().remove(KEY_SYNCED_IDS).apply() }

    fun getSyncStartDateMillis(context: Context): Long {
        val saved = prefs(context).getLong("sync_start_date_millis", -1L)
        if (saved > 0L) return saved
        return Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, -30)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun setSyncStartDateMillis(context: Context, millis: Long) {
        prefs(context).edit().putLong("sync_start_date_millis", millis).apply()
    }

    fun isIncludeAllOlder(context: Context): Boolean = prefs(context).getBoolean("sync_include_all_older", false)
    fun setIncludeAllOlder(context: Context, includeAll: Boolean) {
        prefs(context).edit().putBoolean("sync_include_all_older", includeAll).apply()
    }

    /** Timezone-safe calendar day key (YYYY * 1000 + dayOfYear). */
    internal fun dayIndex(millis: Long): Long {
        if (millis <= 0L) return Long.MIN_VALUE
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return cal.get(Calendar.YEAR) * 1000L + cal.get(Calendar.DAY_OF_YEAR)
    }

    /** Days difference between two timestamps using calendar dates (handles year boundaries cleanly). */
    private fun calendarDayDistance(aMillis: Long, bMillis: Long): Int {
        if (aMillis <= 0L || bMillis <= 0L) return Int.MAX_VALUE
        val ca = Calendar.getInstance().apply {
            timeInMillis = aMillis
            set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val cb = Calendar.getInstance().apply {
            timeInMillis = bMillis
            set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        return kotlin.math.round(abs(ca.timeInMillis - cb.timeInMillis) / 86_400_000.0).toInt()
    }

    fun findMatchingLedgerTx(
        order: VaultOrder,
        ledgerTxs: List<TransactionEntity>,
        categories: List<CategoryEntity> = emptyList(),
        excludedTxIds: Set<Long> = emptySet()
    ): TransactionEntity? = LedgerMatcher(ledgerTxs).findMatchingLedgerTx(order, excludedTxIds)

    class LedgerMatcher(ledgerTxs: List<TransactionEntity>) {
        private val bySourceOrderId: Map<String, TransactionEntity> = buildMap {
            for (tx in ledgerTxs) {
                for (id in parseSourceOrderIds(tx.sourceOrderId)) {
                    putIfAbsent(id, tx)
                }
            }
        }
        private val expensesByDay = ledgerTxs
            .asSequence()
            .filter { it.type == TxType.EXPENSE && it.dateMillis > 0L }
            .groupBy { dayIndex(it.dateMillis) }

        fun findMatchingLedgerTx(order: VaultOrder, excludedTxIds: Set<Long> = emptySet()): TransactionEntity? {
            val canonId = canonicalOrderId(order.id)
            if (canonId.isNotBlank()) {
                bySourceOrderId[canonId]?.takeIf { it.id !in excludedTxIds }?.let { return it }
            }
            if (!order.hasValidDate || order.dateMillis <= 0L) return null

            val orderDayIdx = dayIndex(order.dateMillis)
            val platLow = order.platform.lowercase().trim()
            val platTokens = when {
                platLow.contains("instamart") -> listOf("instamart", "swiggy")
                platLow.isNotBlank() -> listOf(platLow)
                else -> emptyList()
            }
            val restLow = order.restaurant.lowercase().trim()
            val restTokens = restLow.split(Regex("[^a-z0-9]+")).filter {
                it.length >= 4 && it !in setOf("swiggy", "zomato", "zepto", "blinkit", "instamart", "food", "restaurant", "mess", "hotel")
            }

            fun matchInDay(dayKey: Long): TransactionEntity? {
                val candidates = expensesByDay[dayKey].orEmpty().filter { tx ->
                    tx.id !in excludedTxIds && abs(tx.amount - order.amount) <= 1.50
                }
                if (candidates.isEmpty()) return null
                return candidates.firstOrNull { tx ->
                    val hay = "${tx.title} ${tx.note}".lowercase()
                    val hasPlat = platTokens.any { hay.contains(it) }
                    val hasRest = restTokens.any { tok -> hay.contains(tok) }
                    val hasPipeNote = tx.note.contains("|") && (hasPlat || hasRest)
                    hasPlat || hasRest || hasPipeNote
                }
            }

            return matchInDay(orderDayIdx)
                ?: matchInDay(dayIndex(order.dateMillis - 86_400_000L))
                ?: matchInDay(dayIndex(order.dateMillis + 86_400_000L))
        }

        fun existsInLedger(order: VaultOrder): Boolean = findMatchingLedgerTx(order) != null
    }

    fun existsInLedger(
        order: VaultOrder,
        ledgerTxs: List<TransactionEntity>,
        categories: List<CategoryEntity> = emptyList(),
        excludedTxIds: Set<Long> = emptySet()
    ): Boolean = LedgerMatcher(ledgerTxs).findMatchingLedgerTx(order, excludedTxIds) != null

    fun getSyncedOrderIds(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_SYNCED_IDS, emptySet())?.toSet() ?: emptySet()

    fun markOrdersSynced(context: Context, ids: Collection<String>) {
        if (ids.isEmpty()) return
        synchronized(ORDER_LOCK) {
            val p = prefs(context)
            val updated = (p.getStringSet(KEY_SYNCED_IDS, emptySet()) ?: emptySet()).toMutableSet()
            updated.addAll(ids.map { canonicalOrderId(it) }.filter { it.isNotBlank() })
            p.edit().putStringSet(KEY_SYNCED_IDS, updated).apply()
        }
    }

    fun filterUnsynced(context: Context, orders: List<VaultOrder>): List<VaultOrder> {
        val synced = getSyncedOrderIds(context)
        return orders.filter { canonicalOrderId(it.id) !in synced }
    }

    suspend fun loadOrdersSuspend(context: Context): List<VaultOrder> = withContext(Dispatchers.IO) {
        ensureMigratedToRoom(context)
        val database = db(context)
        val appDao = database.dao()
        val rawRows = appDao.getVaultOrdersOnce()
        val rawOrders = rawRows.map { it.toVaultOrder() }.filterNot { isOrderCancelledOrFailed(it) }
        val deduped = deduplicateOrders(rawOrders)
        if (deduped.size < rawRows.size) {
            val now = System.currentTimeMillis()
            val keepIds = deduped.map { it.id }.toSet()
            val dropIds = rawRows.map { it.canonicalId }.filter { it !in keepIds }
            val capturedById = rawRows.associate { it.canonicalId to it.capturedAtMillis }
            database.withTransaction {
                if (dropIds.isNotEmpty()) {
                    dropIds.chunked(400).forEach { chunk -> appDao.deleteVaultOrdersByIds(chunk) }
                }
                val healed = deduped.map { it.toEntity(capturedAt = capturedById[it.id] ?: now) }
                healed.chunked(400).forEach { chunk -> appDao.upsertVaultOrders(chunk) }
            }
        }
        deduped
    }

    fun loadOrders(context: Context): List<VaultOrder> = runBlocking {
        loadOrdersSuspend(context)
    }

    fun canonicalOrderId(rawId: String): String {
        val trimmed = rawId.trim()
        return when {
            trimmed.startsWith("SWIGGY_IM_", ignoreCase = true) -> "SWIGGY_" + trimmed.substring(10)
            trimmed.startsWith("INSTAMART_", ignoreCase = true) -> "SWIGGY_" + trimmed.substring(10)
            else -> trimmed
        }
    }

    /**
     * Parses a transaction's [TransactionEntity.sourceOrderId], supporting both single order IDs
     * and comma-separated consolidated IDs (e.g. "SWIGGY_101,ZOMATO_202").
     */
    const val MERGED_MANUAL_PREFIX = "MERGED:"

    fun isMergedManualTransaction(sourceOrderId: String?): Boolean {
        return sourceOrderId?.startsWith(MERGED_MANUAL_PREFIX) == true
    }

    /**
     * Two-pass OrderVault repair matching:
     * 1. Exact canonical sourceOrderId always wins.
     * 2. Fuzzy fallback only matches same platform + merchant + amount within ₹1.50 AND date within ±1 day.
     */
    fun findRepairVaultOrderIndex(
        tx: TransactionEntity,
        plat: String,
        merchant: String,
        remainingVault: List<VaultOrder>
    ): Int {
        val txCanonId = parseSourceOrderIds(tx.sourceOrderId).firstOrNull().orEmpty()
        if (txCanonId.isNotBlank()) {
            val exactIdx = remainingVault.indexOfFirst { vo ->
                canonicalOrderId(vo.id) == txCanonId
            }
            if (exactIdx >= 0) return exactIdx
        }
        return remainingVault.indexOfFirst { vo ->
            vo.platform.equals(plat, ignoreCase = true) &&
                vo.restaurant.equals(merchant, ignoreCase = true) &&
                kotlin.math.abs(vo.amount - tx.amount) <= 1.50 &&
                (!vo.hasValidDate || kotlin.math.abs(vo.dateMillis - tx.dateMillis) <= 86_400_000L)
        }
    }

    /**
     * Duplicate key for OrderVault repair: keys on canonical sourceOrderId when present
     * so two distinct same-day, same-amount orders from the same merchant are never collapsed.
     */
    fun repairDedupKey(tx: TransactionEntity, dayStr: String, txAmtRounded: Long): String {
        val txCanonId = parseSourceOrderIds(tx.sourceOrderId).firstOrNull().orEmpty()
        return if (txCanonId.isNotBlank()) {
            "ID:$txCanonId"
        } else {
            "$dayStr|$txAmtRounded|${tx.title.trim().lowercase()}"
        }
    }

    fun parseSourceOrderIds(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.removePrefix(MERGED_MANUAL_PREFIX)
            .split(',', ';')
            .map { canonicalOrderId(it) }
            .filter { it.isNotBlank() }
            .distinct()
    }

    /**
     * Combines an existing [TransactionEntity.sourceOrderId] with one or more newly merged order IDs
     * without dropping previously linked orders.
     */
    fun combineSourceOrderIds(
        existing: String?,
        newIds: Collection<String>,
        markAsMergedManual: Boolean = false
    ): String? {
        val combined = mutableListOf<String>()
        for (id in parseSourceOrderIds(existing)) {
            if (id !in combined) combined.add(id)
        }
        for (id in newIds) {
            val canon = canonicalOrderId(id)
            if (canon.isNotBlank() && canon !in combined) combined.add(canon)
        }
        val joined = combined.takeIf { it.isNotEmpty() }?.joinToString(",") ?: return null
        return if (markAsMergedManual || isMergedManualTransaction(existing)) {
            "$MERGED_MANUAL_PREFIX$joined"
        } else {
            joined
        }
    }

    private fun isGenericMerchant(restaurant: String, platform: String): Boolean {
        val r = restaurant.trim().lowercase()
        val p = platform.trim().lowercase()
        return r.isBlank() || r == p || r in setOf("swiggy", "zomato", "zepto", "blinkit", "instamart", "swiggy instamart")
    }

    private fun mergeTwoOrders(existing: VaultOrder, incoming: VaultOrder): VaultOrder {
        val bestPlatform = when {
            existing.platform.equals("Swiggy Instamart", ignoreCase = true) ||
                incoming.platform.equals("Swiggy Instamart", ignoreCase = true) -> "Swiggy Instamart"
            incoming.platform.isNotBlank() && existing.platform.isBlank() -> incoming.platform
            else -> existing.platform
        }
        val useIncomingDate = when {
            !existing.hasValidDate && incoming.hasValidDate -> true
            existing.hasValidDate && !incoming.hasValidDate -> false
            !existing.hasTimeComponent && incoming.hasTimeComponent && incoming.hasValidDate -> true
            else -> false
        }
        val bestRestaurant = when {
            isGenericMerchant(existing.restaurant, existing.platform) &&
                !isGenericMerchant(incoming.restaurant, incoming.platform) -> incoming.restaurant
            existing.restaurant.isBlank() -> incoming.restaurant
            else -> existing.restaurant
        }
        val bestItems = if (incoming.itemsSummary.length > existing.itemsSummary.length) {
            incoming.itemsSummary
        } else existing.itemsSummary
        val bestDistrict = if (existing.district.isBlank() && incoming.district.isNotBlank()) {
            incoming.district
        } else existing.district
        val isPaiseHeal = incoming.amount > 0.0 && existing.amount > 0.0 &&
            abs((existing.amount / 100.0) - incoming.amount) <= 0.05 &&
            existing.platform.equals("Zepto", ignoreCase = true)
        val bestAmount = when {
            existing.amount <= 0.0 && incoming.amount > 0.0 -> incoming.amount
            isPaiseHeal -> incoming.amount
            else -> existing.amount
        }
        return existing.copy(
            platform = bestPlatform,
            restaurant = bestRestaurant,
            amount = bestAmount,
            dateMillis = if (useIncomingDate) incoming.dateMillis else existing.dateMillis,
            hasValidDate = if (useIncomingDate) incoming.hasValidDate else existing.hasValidDate,
            hasTimeComponent = if (useIncomingDate) incoming.hasTimeComponent else existing.hasTimeComponent,
            itemsSummary = bestItems,
            district = bestDistrict
        )
    }


    private val BARE_TIME_ONLY_REGEX = Regex("""^\d{1,2}:\d{2}\s*(?:am|pm)?$""", RegexOption.IGNORE_CASE)
    private val EMBEDDED_BLINKIT_DATE_REGEX = Regex(
        """(\d{1,2}(?:st|nd|rd|th)?\s+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*(?:[,'\s]+(?:20\d{2}|'\d{2})(?!:))?(?:[,\s]+(?:at\s+)?\d{1,2}:\d{2}\s*(?:AM|PM|am|pm)?)?)""",
        RegexOption.IGNORE_CASE
    )
    private val DELIVERY_BANNER_JUNK_REGEX = Regex(
        """^(?:arrived|delivered)\s+in\s+\d+\s+(?:min|mins|minute|minutes|hr|hrs|hour|hours).*$""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Auto-heals legacy Blinkit/Zepto DOM orders saved with dateMillis=0 (01 Jan 1970),
     * time-only fake districts ("11:05 pm"), or raw "Arrived in 16 minutes ₹124 • ..." banners.
     */
    private fun healLegacyOrder(o: VaultOrder): VaultOrder {
        var dateMillis = o.dateMillis
        var hasValidDate = o.hasValidDate
        var hasTime = o.hasTimeComponent
        var platform = o.platform
        var district = o.district
        var itemsSummary = o.itemsSummary

        // Heal Food orders that were misclassified as "Swiggy Instamart" due to Swiggy's tab bar ("Food tab, selected" / "Instamart tab")
        val rawItemsLower = itemsSummary.lowercase()
        val hadFoodTabNoise = rawItemsLower.contains("food tab") || rawItemsLower.contains("instamart tab")
        if (hadFoodTabNoise) {
            itemsSummary = itemsSummary.split(",")
                .map { it.trim() }
                .filterNot { seg ->
                    val low = seg.lowercase()
                    low == "food tab" || low == "selected" || low == "instamart tab" ||
                        low.contains("double tap to select") || low.contains("double tap to open")
                }
                .joinToString(", ")
        }
        if (platform.equals("Swiggy Instamart", ignoreCase = true)) {
            val restLow = o.restaurant.lowercase()
            val looksLikeFoodRestaurant = restLow.isNotBlank() &&
                !restLow.contains("instamart") &&
                !restLow.contains("genie") &&
                !restLow.contains("swiggy")
            if (hadFoodTabNoise || (o.id.contains("_A11Y_", ignoreCase = true) && looksLikeFoodRestaurant)) {
                platform = "Swiggy"
            }
        }

        if (!hasValidDate || dateMillis < 1_420_070_400_000L) {
            val m = EMBEDDED_BLINKIT_DATE_REGEX.find(itemsSummary)
            if (m != null) {
                val parsed = parseTimestampDetailed(m.groupValues[1])
                if (parsed != null && parsed.millis >= 1_420_070_400_000L) {
                    dateMillis = parsed.millis
                    hasValidDate = true
                    hasTime = parsed.hasTime
                }
            }
        }

        if (BARE_TIME_ONLY_REGEX.matches(district.trim())) {
            district = ""
        }

        if (DELIVERY_BANNER_JUNK_REGEX.matches(itemsSummary.trim())) {
            itemsSummary = ""
        }

        if (platform == o.platform && dateMillis == o.dateMillis && hasValidDate == o.hasValidDate &&
            hasTime == o.hasTimeComponent && district == o.district && itemsSummary == o.itemsSummary
        ) {
            return o
        }
        return o.copy(
            platform = platform,
            dateMillis = dateMillis,
            hasValidDate = hasValidDate,
            hasTimeComponent = hasTime,
            district = district,
            itemsSummary = itemsSummary
        )
    }

    fun deduplicateOrders(orders: List<VaultOrder>): List<VaultOrder> {
        val byKey = linkedMapOf<String, VaultOrder>()
        for (rawOrder in orders) {
            val o = healLegacyOrder(rawOrder)
            if (isOrderCancelledOrFailed(o)) continue
            val canonId = canonicalOrderId(o.id)
            if (canonId.isBlank()) continue
            val normalized = o.copy(id = canonId)
            val existing = byKey[canonId]
            byKey[canonId] = if (existing == null) normalized else mergeTwoOrders(existing, normalized)
        }
        fun isSyntheticId(id: String): Boolean =
            id.contains("_DOM_", ignoreCase = true) || id.contains("_A11Y_", ignoreCase = true)

        fun normMerchantKey(name: String): String =
            name.lowercase().replace(Regex("[^a-z0-9]+"), "")

        fun merchantsMatchLoosely(a: String, b: String): Boolean {
            val na = normMerchantKey(a)
            val nb = normMerchantKey(b)
            if (na.isEmpty() || nb.isEmpty()) return true
            if (na == nb) return true
            val minLen = minOf(na.length, nb.length)
            if (minLen >= 6 && (na.startsWith(nb) || nb.startsWith(na))) return true
            return na.contains(nb) || nb.contains(na)
        }

        fun isSameSemanticOrder(a: VaultOrder, b: VaultOrder): Boolean {
            val samePlat = a.platform.equals(b.platform, ignoreCase = true) ||
                (a.platform.startsWith("Swiggy", ignoreCase = true) && b.platform.startsWith("Swiggy", ignoreCase = true) && (isSyntheticId(a.id) || isSyntheticId(b.id)))
            if (!samePlat) return false
            if (!a.hasValidDate || !b.hasValidDate || a.dateMillis <= 0L || b.dateMillis <= 0L) return false
            val aSyn = isSyntheticId(a.id)
            val bSyn = isSyntheticId(b.id)
            val isSyntheticPair = aSyn != bSyn
            val isBothA11y = a.id.contains("_A11Y_", ignoreCase = true) && b.id.contains("_A11Y_", ignoreCase = true)
            val isZepto = a.platform.equals("Zepto", ignoreCase = true)
            if (!isSyntheticPair && !isBothA11y && !isZepto) return false

            val sameDay = calendarDayDistance(a.dateMillis, b.dateMillis) == 0
            if (!sameDay) return false

            val sameAmt = abs(a.amount - b.amount) <= 1.50
            val paiseRatio = isZepto && (
                abs((a.amount / 100.0) - b.amount) <= 1.50 ||
                    abs((b.amount / 100.0) - a.amount) <= 1.50
                )
            if (!sameAmt && !paiseRatio) return false

            val timeDiffMs = abs(a.dateMillis - b.dateMillis)
            if (isSyntheticPair) {
                // WebView API order vs Accessibility/DOM order: match within ±10 min (or same day if one lacks time)
                val timeOk = if (a.hasTimeComponent && b.hasTimeComponent) timeDiffMs <= 600_000L else true
                return timeOk && (merchantsMatchLoosely(a.restaurant, b.restaurant) || timeDiffMs <= 180_000L)
            }
            if (isBothA11y) {
                // Two A11y captures of the same order (e.g. truncated vs full restaurant name)
                return timeDiffMs <= 180_000L && abs(a.amount - b.amount) <= 0.05 &&
                    merchantsMatchLoosely(a.restaurant, b.restaurant)
            }
            return timeDiffMs <= 180_000L
        }

        fun pickBetterId(a: VaultOrder, b: VaultOrder): VaultOrder {
            val aSyn = isSyntheticId(a.id)
            val bSyn = isSyntheticId(b.id)
            val primary = when {
                aSyn && !bSyn -> b
                !aSyn && bSyn -> a
                b.restaurant.length > a.restaurant.length -> b
                else -> a
            }
            val secondary = if (primary === a) b else a
            val merged = mergeTwoOrders(primary, secondary)
            // Always prefer the smaller (non-100x) rupee amount if one is 100x the other on Zepto
            val fixedAmt = if (primary.platform.equals("Zepto", ignoreCase = true) &&
                primary.amount > 0.0 && secondary.amount > 0.0
            ) {
                when {
                    abs((primary.amount / 100.0) - secondary.amount) <= 1.50 -> secondary.amount
                    abs((secondary.amount / 100.0) - primary.amount) <= 1.50 -> primary.amount
                    else -> merged.amount
                }
            } else merged.amount
            return merged.copy(id = primary.id, amount = fixedAmt)
        }

        val collapsed = mutableListOf<VaultOrder>()
        // Indexed bucket lookup by (platformGroup, roundedRupees) avoids O(n^2) scans at 10k+ orders
        val bucketIndex = HashMap<String, MutableList<Int>>()
        fun bucketKey(p: String, rupees: Long): String {
            val group = if (p.startsWith("Swiggy", ignoreCase = true)) "swiggy" else p.lowercase()
            return "$group|$rupees"
        }
        // Process real API IDs first so WebView numeric IDs always win over DOM/A11Y synthetic IDs
        val ordered = byKey.values.sortedBy { if (isSyntheticId(it.id)) 1 else 0 }
        for (o in ordered) {
            val r = kotlin.math.round(o.amount).toLong()
            val candidateRupees = buildList<Long> {
                add(r); add(r - 1); add(r + 1)
                if (r >= 100L) {
                    val div = r / 100L
                    add(div); add(div - 1); add(div + 1)
                }
                if (r in 1L..999_999L) {
                    val mul = r * 100L
                    add(mul); add(mul - 1); add(mul + 1)
                }
            }
            var dupIdx = -1
            for (cr in candidateRupees) {
                val idxs = bucketIndex[bucketKey(o.platform, cr)] ?: continue
                for (idx in idxs) {
                    if (isSameSemanticOrder(collapsed[idx], o)) {
                        dupIdx = idx
                        break
                    }
                }
                if (dupIdx >= 0) break
            }
            if (dupIdx >= 0) {
                collapsed[dupIdx] = pickBetterId(collapsed[dupIdx], o)
                val updatedR = kotlin.math.round(collapsed[dupIdx].amount).toLong()
                bucketIndex.getOrPut(bucketKey(collapsed[dupIdx].platform, updatedR)) { mutableListOf() }.add(dupIdx)
            } else {
                val newIdx = collapsed.size
                collapsed.add(o)
                bucketIndex.getOrPut(bucketKey(o.platform, r)) { mutableListOf() }.add(newIdx)
            }
        }
        return collapsed.sortedByDescending { it.dateMillis }
    }

    suspend fun saveOrdersSuspend(context: Context, orders: List<VaultOrder>) = withContext(Dispatchers.IO) {
        ensureMigratedToRoom(context)
        val clean = deduplicateOrders(orders).map { it.toEntity() }
        dao(context).replaceAllVaultOrders(clean)
    }

    fun saveOrders(context: Context, orders: List<VaultOrder>) = runBlocking {
        saveOrdersSuspend(context, orders)
    }

    /**
     * Non-blocking atomic smart-merge into Room on Dispatchers.IO: inserts new orders
     * AND upgrades existing rows when incoming data has better fields.
     */
    suspend fun mergeOrdersDetailedSuspend(context: Context, incoming: List<VaultOrder>): VaultMergeResult = withContext(Dispatchers.IO) {
        ensureMigratedToRoom(context)
        val cleanIncoming = deduplicateOrders(incoming)
        val now = System.currentTimeMillis()
        val database = db(context)
        val appDao = database.dao()

        var newCount = 0
        var updatedCount = 0
        if (cleanIncoming.isNotEmpty()) {
            database.withTransaction {
                val beforeRowCount = appDao.getVaultOrdersOnce().size
                val ids = cleanIncoming.map { it.id }
                val existingMap = ids.chunked(400)
                    .flatMap { chunk -> appDao.getVaultOrdersByIds(chunk) }
                    .associateBy { it.canonicalId }

                val toUpsert = ArrayList<VaultOrderEntity>(cleanIncoming.size)
                for (inc in cleanIncoming) {
                    val existingEntity = existingMap[inc.id]
                    if (existingEntity == null) {
                        newCount++
                        toUpsert.add(inc.toEntity(capturedAt = now))
                    } else {
                        val existingOrder = existingEntity.toVaultOrder()
                        val merged = mergeTwoOrders(existingOrder, inc)
                        if (merged != existingOrder) {
                            updatedCount++
                            toUpsert.add(merged.toEntity(capturedAt = existingEntity.capturedAtMillis))
                        }
                    }
                }
                if (toUpsert.isNotEmpty()) {
                    toUpsert.chunked(400).forEach { chunk -> appDao.upsertVaultOrders(chunk) }
                }
                // Full semantic dedup pass across Room so Zepto/DOM duplicates with different IDs never persist
                val allRows = appDao.getVaultOrdersOnce()
                val allOrdersNow = allRows.map { it.toVaultOrder() }
                val dedupedNow = deduplicateOrders(allOrdersNow)
                if (dedupedNow.size < allOrdersNow.size) {
                    val keepIds = dedupedNow.map { it.id }.toSet()
                    val dropIds = allOrdersNow.map { it.id }.filter { it !in keepIds }
                    if (dropIds.isNotEmpty()) {
                        dropIds.chunked(400).forEach { chunk -> appDao.deleteVaultOrdersByIds(chunk) }
                    }
                    val capturedById = allRows.associate { it.canonicalId to it.capturedAtMillis }
                    val healed = dedupedNow.map { it.toEntity(capturedAt = capturedById[it.id] ?: now) }
                    healed.chunked(400).forEach { chunk -> appDao.upsertVaultOrders(chunk) }
                }
                newCount = (dedupedNow.size - beforeRowCount).coerceAtLeast(0)
            }
        }
        val allAfter = appDao.getVaultOrdersOnce().map { it.toVaultOrder() }.filterNot { isOrderCancelledOrFailed(it) }
        VaultMergeResult(allOrders = allAfter, newlyAddedCount = newCount, updatedCount = updatedCount)
    }

    fun mergeOrdersDetailed(context: Context, incoming: List<VaultOrder>): VaultMergeResult = runBlocking {
        mergeOrdersDetailedSuspend(context, incoming)
    }

    fun mergeOrders(context: Context, incoming: List<VaultOrder>): List<VaultOrder> =
        mergeOrdersDetailed(context, incoming).allOrders

    suspend fun purgeOrdersSuspend(context: Context, canonicalIds: Collection<String>) = withContext(Dispatchers.IO) {
        if (canonicalIds.isEmpty()) return@withContext
        ensureMigratedToRoom(context)
        val normalized = canonicalIds.map { canonicalOrderId(it) }.filter { it.isNotBlank() }.distinct()
        if (normalized.isEmpty()) return@withContext
        normalized.chunked(400).forEach { chunk -> dao(context).deleteVaultOrdersByIds(chunk) }
    }

    fun purgeOrders(context: Context, canonicalIds: Collection<String>) = runBlocking {
        purgeOrdersSuspend(context, canonicalIds)
    }

    suspend fun clearOrdersSuspend(context: Context) = withContext(Dispatchers.IO) {
        ensureMigratedToRoom(context)
        dao(context).clearVaultOrders()
    }

    fun clearOrders(context: Context) = runBlocking {
        clearOrdersSuspend(context)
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

        val isDedicatedInstamartApi = sourceUrl.contains("instamart.in", ignoreCase = true) ||
            sourceUrl.contains("/api/instamart/", ignoreCase = true)
        val urlHintInstamart = isDedicatedInstamartApi ||
            sourceUrl.contains("instamart", ignoreCase = true) ||
            sourceUrl.contains("order_type=DASH", ignoreCase = true) ||
            sourceUrl.contains("order_type=INSTAMART", ignoreCase = true) ||
            sourceUrl.contains("/dash/", ignoreCase = true) ||
            sourceUrl.contains("ov=instamart", ignoreCase = true)

        runCatching {
            val root: Any = if (trimmed.startsWith("{")) JSONObject(trimmed) else JSONArray(trimmed)
            walkJson(platform, root, urlHintInstamart, isDedicatedInstamartApi, results, failedOut)
        }
        return deduplicateOrders(results)
    }

    private fun walkJson(
        platform: VaultPlatform,
        node: Any?,
        urlHintInstamart: Boolean,
        isDedicatedInstamartApi: Boolean,
        out: MutableList<VaultOrder>,
        failedOut: MutableSet<String>?
    ) {
        when (node) {
            is JSONObject -> {
                when (val res = parseCandidateOrder(platform, node, urlHintInstamart, isDedicatedInstamartApi)) {
                    is CandidateParseResult.Accepted -> {
                        out.add(res.order)
                        // CRITICAL: Do NOT descend into children of an order object
                        return
                    }
                    is CandidateParseResult.Rejected -> {
                        if (res.canonicalId.isNotBlank()) failedOut?.add(res.canonicalId)
                        // CRITICAL: Stop here so nested payment/bill objects inside a failed order are NEVER extracted!
                        return
                    }
                    CandidateParseResult.NotAnOrder -> {
                        val keys = node.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val v = node.opt(k)
                            if (v is JSONObject || v is JSONArray) {
                                walkJson(platform, v, urlHintInstamart, isDedicatedInstamartApi, out, failedOut)
                            }
                        }
                    }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val v = node.opt(i)
                    if (v is JSONObject || v is JSONArray) {
                        walkJson(platform, v, urlHintInstamart, isDedicatedInstamartApi, out, failedOut)
                    }
                }
            }
        }
    }

    private fun extractDoubleField(obj: JSONObject?, key: String): Double {
        if (obj == null || !obj.has(key) || obj.isNull(key)) return -1.0
        val v = obj.opt(key)
        return when (v) {
            is Number -> v.toDouble()
            is String -> parseMoneyString(v)
            is JSONObject -> {
                val units = extractDoubleField(v, "units")
                if (units > 0.0) {
                    val nanos = extractDoubleField(v, "nanos").coerceAtLeast(0.0)
                    units + (nanos / 1_000_000_000.0)
                } else {
                    firstPositiveDouble(
                        extractDoubleField(v, "value"),
                        extractDoubleField(v, "amount"),
                        extractDoubleField(v, "total"),
                        extractDoubleField(v, "final_price")
                    ).takeIf { it > 0.0 } ?: -1.0
                }
            }
            else -> -1.0
        }
    }

    private fun extractNestedOrderAmount(obj: JSONObject): Double {
        // 1. Check payment_info_v2.payment_transactions[*].amount (Swiggy/Instamart v2 schema)
        val payV2 = obj.optJSONObject("payment_info_v2") ?: obj.optJSONObject("paymentInfoV2")
        val payTxns = payV2?.optJSONArray("payment_transactions")
            ?: obj.optJSONObject("payment_info")?.optJSONArray("payment_transactions")
            ?: obj.optJSONArray("payment_transactions")
        if (payTxns != null) {
            for (i in 0 until payTxns.length()) {
                val tx = payTxns.optJSONObject(i) ?: continue
                val txAmt = firstPositiveDouble(
                    extractDoubleField(tx, "amount"),
                    extractDoubleField(tx, "total"),
                    extractDoubleField(tx, "amount_paid")
                )
                if (txAmt > 0.0) return txAmt
            }
        }

        // 2. Check rendering_details array (Swiggy/Instamart bill rows)
        val renderArr = obj.optJSONArray("rendering_details")
            ?: obj.optJSONObject("bill_details")?.optJSONArray("rendering_details")
            ?: obj.optJSONObject("bill")?.optJSONArray("rendering_details")
        if (renderArr != null) {
            for (i in renderArr.length() - 1 downTo 0) {
                val row = renderArr.optJSONObject(i) ?: continue
                val k = "${row.optString("key")} ${row.optString("type")} ${row.optString("display_text")} ${row.optString("title")}".lowercase()
                if (k.contains("order_total") || k.contains("grand_total") || k.contains("net_total") ||
                    k.contains("bill_total") || k.contains("to_pay") || k.contains("paid") || k.contains("total")
                ) {
                    val v = firstPositiveDouble(
                        extractDoubleField(row, "value"),
                        extractDoubleField(row, "amount"),
                        parseMoneyString(row.optString("value")),
                        parseMoneyString(row.optString("display_value"))
                    )
                    if (v > 0.0) return v
                }
            }
        }

        // 3. Check order_details / order_jobs / meta nested objects
        val nestedCandidates = listOfNotNull(
            obj.optJSONObject("order_details"),
            obj.optJSONObject("orderDetails"),
            obj.optJSONObject("order_summary"),
            obj.optJSONObject("orderSummary"),
            obj.optJSONObject("meta"),
            obj.optJSONObject("meta_info"),
            obj.optJSONArray("order_jobs")?.optJSONObject(0)
        )
        val amountKeys = listOf(
            "order_total", "order_total_with_tip", "net_total", "grand_total", "grandTotal",
            "final_bill", "final_bill_amount", "total_bill", "total_bill_amount", "bill_total",
            "bill_amount", "to_pay", "payable_amount", "paid_amount", "amount_paid",
            "amount_collected", "total_amount", "totalAmount", "order_amount", "amount", "total"
        )
        for (nested in nestedCandidates) {
            for (k in amountKeys) {
                val v = extractDoubleField(nested, k)
                if (v > 0.0) return v
            }
        }

        // 4. Bounded deep scan (depth <= 4) for explicit total keys (skipping line-item arrays)
        fun deepFindAmount(node: Any?, depth: Int): Double {
            if (depth > 4 || node == null) return 0.0
            if (node is JSONObject) {
                for (k in listOf(
                    "order_total", "order_total_with_tip", "net_total", "grand_total", "grandTotal",
                    "final_bill", "final_bill_amount", "total_bill", "total_bill_amount", "bill_total",
                    "to_pay", "payable_amount", "paid_amount", "amount_paid", "amount_collected",
                    "total_amount", "totalAmount", "order_payment_amount"
                )) {
                    val v = extractDoubleField(node, k)
                    if (v > 0.0) return v
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val kl = k.lowercase()
                    if (kl.contains("item") || kl.contains("product") || kl.contains("sku") || kl.contains("dish") || kl.contains("coupon") || kl.contains("offer") || kl.contains("discount") || kl.contains("tip") || kl.contains("fee")) continue
                    val child = node.opt(k)
                    if (child is JSONObject || child is JSONArray) {
                        val found = deepFindAmount(child, depth + 1)
                        if (found > 0.0) return found
                    }
                }
            } else if (node is JSONArray) {
                for (i in 0 until minOf(node.length(), 10)) {
                    val found = deepFindAmount(node.opt(i), depth + 1)
                    if (found > 0.0) return found
                }
            }
            return 0.0
        }
        return deepFindAmount(obj, 0)
    }

    private fun parseCandidateOrder(
        platform: VaultPlatform,
        obj: JSONObject,
        urlHintInstamart: Boolean,
        isDedicatedInstamartApi: Boolean = false
    ): CandidateParseResult {
        val hasExplicitOrderKey = obj.has("order_id") || obj.has("orderId") ||
            obj.has("order_job_id") || obj.has("orderJobId") || obj.has("job_id") ||
            obj.has("dash_order_id") || obj.has("dashOrderId") ||
            obj.has("super_order_id") || obj.has("parent_order_id") ||
            obj.has("orderNumber") || obj.has("order_number") ||
            obj.has("orderCode") || obj.has("dom_order_id") || obj.has("hashId")
        val hasInstamartIdSignal = isDedicatedInstamartApi && obj.has("id") && (
            obj.has("order_status") || obj.has("orderStatus") || obj.has("status") || obj.has("delivery_status") ||
                obj.has("order_items") || obj.has("items") || obj.has("order_lines") || obj.has("products") ||
                obj.has("bill") || obj.has("bill_details") || obj.has("payment_info") || obj.has("payment_info_v2") ||
                obj.has("rendering_details") || obj.has("order_details") || obj.has("store_info") || obj.has("order_type")
            )
        val hasOrderPayloadSignals = hasInstamartIdSignal || ((
            obj.has("grandTotalAmount") || obj.has("grandTotal") || obj.has("grand_total") ||
                obj.has("order_total") || obj.has("net_total") ||
                obj.has("bill_total") || obj.has("total_amount") || obj.has("totalAmount") ||
                obj.has("paid_amount") || obj.has("to_pay") || obj.has("bill") || obj.has("payment_info_v2")
            ) && (
            obj.has("order_items") || obj.has("orderItems") || obj.has("items") || obj.has("cart_items") ||
                obj.has("line_items") || obj.has("order_lines") || obj.has("order_items_v2") || obj.has("item_list") || obj.has("products") ||
                obj.has("restaurant_name") || obj.has("restaurantName") || obj.has("store_name") || obj.has("storeName") ||
                obj.has("placedTime") || obj.has("placedAt") || obj.has("placed_at") ||
                obj.has("createdAt") || obj.has("created_at") || obj.has("orderDate") || obj.has("order_date") ||
                obj.has("order_time") || obj.has("orderTime") || obj.has("ordered_time_in_seconds")
            ))

        if (!hasExplicitOrderKey && !hasOrderPayloadSignals) return CandidateParseResult.NotAnOrder

        val id = firstNonBlank(
            obj.optString("order_id"),
            obj.optString("orderId"),
            obj.optString("order_job_id"),
            obj.optString("orderJobId"),
            obj.optString("job_id"),
            obj.optString("dash_order_id"),
            obj.optString("dashOrderId"),
            obj.optString("super_order_id"),
            obj.optString("parent_order_id"),
            obj.optString("orderNumber"),
            obj.optString("order_number"),
            obj.optString("orderCode"),
            obj.optString("dom_order_id"),
            obj.optString("hashId"),
            if (hasOrderPayloadSignals) firstNonBlank(obj.optString("cart_id"), obj.optString("id")) else ""
        )
        if (id.isBlank()) return CandidateParseResult.NotAnOrder

        val canonicalId = canonicalOrderId("${platform.name}_$id")

        // Check cancelled / payment-failed status BEFORE amount check so ₹0 failed orders
        // are still recorded in failedOut and block child traversal!
        if (objectHasFailedOrCancelledStatus(obj)) {
            return CandidateParseResult.Rejected(canonicalId)
        }

        val status = firstNonBlank(
            obj.optString("order_status"),
            obj.optString("orderStatus"),
            obj.optString("order_delivery_status"),
            obj.optString("delivery_status"),
            obj.optString("deliveryStatus"),
            obj.optString("status_text"),
            obj.optString("statusText"),
            obj.optString("status"),
            obj.optJSONObject("status")?.optString("statusMessage"),
            obj.optJSONObject("status")?.optString("title"),
            obj.optJSONObject("status")?.optString("text"),
            obj.optJSONObject("deliveryDetails")?.optString("deliveryLabel"),
            obj.optJSONObject("delivery_details")?.optString("delivery_label"),
            "Delivered"
        )
        if (isStatusCancelledOrFailed(status)) {
            return CandidateParseResult.Rejected(canonicalId)
        }

        val paymentObj = obj.optJSONObject("payment_info")
            ?: obj.optJSONObject("paymentInfo")
            ?: obj.optJSONObject("payment_info_v2")
            ?: obj.optJSONObject("paymentInfoV2")
            ?: obj.optJSONObject("payment_details")
            ?: obj.optJSONObject("order_payment_details")
            ?: obj.optJSONObject("order_payment_info")
            ?: obj.optJSONObject("payment")
        val billObj = obj.optJSONObject("bill_details")
            ?: obj.optJSONObject("bill")
            ?: obj.optJSONObject("order_bill")
            ?: obj.optJSONObject("pricing_details")
            ?: obj.optJSONObject("fare_details")
        val amountCollectedObj = paymentObj?.optJSONObject("amount_collected")
            ?: obj.optJSONObject("amount_collected")
            ?: billObj?.optJSONObject("amount_collected")
        val amountCollectedUnits = if (amountCollectedObj != null) {
            val units = extractDoubleField(amountCollectedObj, "units")
            val nanos = extractDoubleField(amountCollectedObj, "nanos").coerceAtLeast(0.0)
            if (units > 0.0) units + (nanos / 1_000_000_000.0) else -1.0
        } else -1.0

        val currencyUnit = firstNonBlank(
            obj.optString("currencyUnit"),
            obj.optString("currency_unit"),
            paymentObj?.optString("currencyUnit"),
            billObj?.optString("currencyUnit")
        ).uppercase()
        val isZeptoApiOrder = platform == VaultPlatform.ZEPTO && !id.startsWith("DOM_", ignoreCase = true)
        val isPaiseUnit = currencyUnit == "PAISE" || isZeptoApiOrder

        val zeptoGrandRaw = extractDoubleField(obj, "grandTotalAmount")
        val zeptoAmt = if (zeptoGrandRaw > 0.0) {
            if (isPaiseUnit && zeptoGrandRaw >= 100.0 && zeptoGrandRaw % 1.0 == 0.0) zeptoGrandRaw / 100.0 else zeptoGrandRaw
        } else -1.0

        val rawAmount = firstPositiveDouble(
            extractDoubleField(obj, "order_total"),
            extractDoubleField(obj, "order_total_with_tip"),
            extractDoubleField(obj, "net_total"),
            extractDoubleField(obj, "grandTotal"),
            extractDoubleField(obj, "grand_total"),
            zeptoAmt,
            extractDoubleField(obj, "totalAmount"),
            extractDoubleField(obj, "total_amount"),
            extractDoubleField(obj, "payable_amount"),
            extractDoubleField(obj, "paidAmount"),
            extractDoubleField(obj, "finalAmount"),
            extractDoubleField(obj, "final_bill_amount"),
            extractDoubleField(obj, "total_bill_amount"),
            extractDoubleField(obj, "order_payment_amount"),
            extractDoubleField(obj, "bill_amount"),
            extractDoubleField(obj, "bill_total"),
            extractDoubleField(obj, "total_bill"),
            extractDoubleField(obj, "order_amount"),
            extractDoubleField(obj, "cart_total"),
            extractDoubleField(obj, "amount"),
            extractDoubleField(billObj, "grand_total"),
            extractDoubleField(billObj, "final_bill"),
            extractDoubleField(billObj, "total_bill"),
            extractDoubleField(billObj, "to_pay"),
            extractDoubleField(billObj, "total"),
            extractDoubleField(billObj, "net_total"),
            extractDoubleField(billObj, "payable_amount"),
            extractDoubleField(billObj, "amount_paid"),
            amountCollectedUnits,
            extractDoubleField(paymentObj, "total"),
            extractDoubleField(paymentObj, "order_total"),
            extractDoubleField(paymentObj, "amount_paid"),
            extractDoubleField(paymentObj, "amount_collected"),
            extractDoubleField(paymentObj, "amount"),
            extractDoubleField(obj, "to_pay"),
            extractDoubleField(obj, "amount_paid"),
            extractDoubleField(obj, "final_price"),
            parseMoneyString(obj.optString("totalCost")),
            parseMoneyString(obj.optString("displayTotal")),
            parseMoneyString(obj.optString("display_amount")),
            parseMoneyString(obj.optString("formatted_amount")),
            parseMoneyString(obj.optString("formatted_total"))
        )
        val nestedFallbackAmount = if (rawAmount > 0.0) rawAmount else extractNestedOrderAmount(obj)

        // If Zepto/other platform uses currencyUnit=PAISE on non-grandTotalAmount fallback fields
        val amount = if (nestedFallbackAmount > 0.0 && isPaiseUnit && zeptoAmt <= 0.0 && nestedFallbackAmount >= 100.0 && nestedFallbackAmount % 1.0 == 0.0) {
            nestedFallbackAmount / 100.0
        } else nestedFallbackAmount

        if (amount <= 0.0) return CandidateParseResult.NotAnOrder

        // Accurate Instamart vs Swiggy Food classification
        val typeSignals = listOf(
            obj.optString("order_type"),
            obj.optString("orderType"),
            obj.optString("order_sub_type"),
            obj.optString("orderSubType"),
            obj.optString("business_line"),
            obj.optString("businessLine"),
            obj.optString("order_business_line"),
            obj.optString("vertical"),
            obj.optString("service_line"),
            obj.optString("serviceLine"),
            obj.optJSONArray("order_tags")?.toString().orEmpty(),
            obj.optJSONArray("tags")?.toString().orEmpty()
        ).joinToString(" ").lowercase()

        val restNameRaw = firstNonBlank(
            obj.optString("restaurant_name"),
            obj.optString("restaurantName"),
            obj.optJSONObject("resInfo")?.optString("name"),
            obj.optJSONObject("restaurant")?.optString("name")
        )
        val storeNameRaw = firstNonBlank(
            obj.optString("store_name"),
            obj.optString("storeName"),
            obj.optJSONObject("storeInfo")?.optString("name"),
            obj.optJSONObject("store_info")?.optString("name"),
            obj.optString("order_title"),
            obj.optString("orderTitle")
        )

        val hasNonNullStoreInfo = (obj.optJSONObject("store_info")?.length() ?: 0) > 0 ||
            (obj.optJSONObject("storeInfo")?.length() ?: 0) > 0
        val hasInstamartSignal = typeSignals.contains("instamart") ||
            Regex("\\bdash\\b").containsMatchIn(typeSignals) ||
            typeSignals.contains("grocery") ||
            typeSignals.contains("quick_commerce") ||
            restNameRaw.contains("instamart", ignoreCase = true) ||
            storeNameRaw.contains("instamart", ignoreCase = true) ||
            (!obj.isNull("order_job_id") && obj.optString("order_job_id").isNotBlank()) ||
            (!obj.isNull("dash_order_id") && obj.optString("dash_order_id").isNotBlank()) ||
            hasNonNullStoreInfo

        val hasExplicitFoodSignal = (
            (typeSignals.contains("regular") || typeSignals.contains("food")) &&
                !hasInstamartSignal
            ) || (
            !hasInstamartSignal &&
                restNameRaw.isNotBlank() &&
                !restNameRaw.contains("instamart", ignoreCase = true) &&
                storeNameRaw.isBlank()
            )

        val isSwiggyFamily = platform == VaultPlatform.SWIGGY || platform == VaultPlatform.INSTAMART
        val isInstamart = isSwiggyFamily && (
            isDedicatedInstamartApi ||
                hasInstamartSignal ||
                (urlHintInstamart && !hasExplicitFoodSignal) ||
                (platform == VaultPlatform.INSTAMART && !hasExplicitFoodSignal)
            )

        val platformLabel = when {
            isInstamart -> "Swiggy Instamart"
            platform == VaultPlatform.INSTAMART -> "Swiggy"
            else -> platform.label
        }

        val merchant = if (isInstamart) {
            firstNonBlank(storeNameRaw, restNameRaw, obj.optString("merchant_name"), "Swiggy Instamart")
        } else {
            firstNonBlank(restNameRaw, storeNameRaw, obj.optString("merchant_name"), platformLabel)
        }

        val deliveryObj = obj.optJSONObject("deliveryDetails") ?: obj.optJSONObject("delivery_details")
        val tsObj = obj.optJSONObject("timestamps") ?: obj.optJSONObject("order_details")

        val tsResult = parseTimestampDetailed(
            obj.opt("ordered_time_in_seconds"),
            obj.opt("delivered_time_in_seconds"),
            obj.opt("delivery_time_in_seconds"),
            obj.opt("order_time"),
            obj.opt("orderTime"),
            obj.opt("orderDateTime"),
            obj.opt("order_date_time"),
            obj.opt("order_creation_time"),
            obj.opt("order_placed_time"),
            obj.opt("order_created_at"),
            obj.opt("placedTime"),
            obj.opt("deliveredTime"),
            obj.opt("order_date"),
            obj.opt("order_date_str"),
            obj.opt("ordered_on"),
            obj.opt("created_at"),
            obj.opt("createdAt"),
            obj.opt("created_time"),
            obj.opt("orderDate"),
            obj.opt("placed_at"),
            obj.opt("placedAt"),
            obj.opt("pg_response_time"),
            obj.opt("display_date"),
            obj.opt("formatted_date"),
            obj.opt("date_text"),
            obj.opt("date"),
            obj.opt("timestamp"),
            obj.opt("updated_at"),
            deliveryObj?.opt("deliveryTime"),
            deliveryObj?.opt("deliveryMessage"),
            tsObj?.opt("ordered_time_in_seconds"),
            tsObj?.opt("created_at"),
            tsObj?.opt("order_time")
        )
        val hasValidDate = tsResult != null
        val hasTimeComponent = tsResult?.hasTime ?: true
        val dateMillis = tsResult?.millis ?: 0L

        val itemsList = mutableListOf<String>()
        val itemsArr = obj.optJSONArray("order_items")
            ?: obj.optJSONArray("orderItems")
            ?: obj.optJSONArray("order_items_v2")
            ?: obj.optJSONArray("order_lines")
            ?: obj.optJSONArray("ordered_items")
            ?: obj.optJSONArray("item_details")
            ?: obj.optJSONArray("items")
            ?: obj.optJSONArray("item_list")
            ?: obj.optJSONArray("cart_items")
            ?: obj.optJSONArray("line_items")
            ?: obj.optJSONArray("dishList")
            ?: obj.optJSONArray("products")
            ?: obj.optJSONArray("sku_list")
            ?: obj.optJSONArray("dash_items")
            ?: obj.optJSONObject("cart")?.optJSONArray("items")
            ?: obj.optJSONObject("order_details")?.optJSONArray("items")
            ?: obj.optJSONObject("order_details")?.optJSONArray("order_items")
            ?: obj.optJSONArray("order_jobs")?.optJSONObject(0)?.optJSONArray("items")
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
                    itObj.optString("sku_name"),
                    itObj.optString("variant_name"),
                    itObj.optJSONObject("product")?.optString("name"),
                    itObj.optJSONObject("productVariant")?.optString("name"),
                    itObj.optJSONObject("product_variant")?.optString("name")
                )
                val qty = itObj.optInt("quantity", itObj.optInt("qty", itObj.optInt("count", 1))).coerceAtLeast(1)
                val itemPrice = firstPositiveDouble(
                    extractDoubleField(itObj, "final_price"),
                    extractDoubleField(itObj, "total"),
                    extractDoubleField(itObj, "price"),
                    extractDoubleField(itObj, "sellingPrice")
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

        if (isStatusCancelledOrFailed(itemsStr)) {
            return CandidateParseResult.Rejected(canonicalId)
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

        return CandidateParseResult.Accepted(
            VaultOrder(
                id = canonicalId,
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
            if (!v.isNaN() && !v.isInfinite() && v > 0.0) return v
        }
        return 0.0
    }

    private fun parseMoneyString(s: String?): Double {
        if (s.isNullOrBlank()) return -1.0
        val cleaned = s.replace(Regex("[^0-9.]"), "")
        return cleaned.toDoubleOrNull() ?: -1.0
    }

    private fun normalizeDateString(raw: String): String {
        var s = raw.trim().replace(Regex("\\s+"), " ")
        // Strip leading phrases like "Ordered on ", "Delivered on ", "Placed on "
        s = s.replace(Regex("^(?:ordered|delivered|placed)\\s+(?:on|at)\\s+", RegexOption.IGNORE_CASE), "")
        // Strip leading weekday names like "Thu, " or "Monday, "
        s = s.replace(Regex("^(?:mon|tue|tues|wed|thu|thur|thurs|fri|sat|sun)[a-z]*,?\\s+", RegexOption.IGNORE_CASE), "")
        // Strip ordinal suffixes: "12th Oct" -> "12 Oct"
        s = s.replace(Regex("\\b(\\d{1,2})(?:st|nd|rd|th)\\b", RegexOption.IGNORE_CASE), "$1")
        // Normalize Blinkit's "12 Oct'24" -> "12 Oct '24"
        s = s.replace(Regex("([A-Za-z])'(\\d{2})\\b"), "$1 '$2")
        // Normalize lowercase am/pm -> AM/PM
        s = s.replace(Regex("\\b(am|pm)\\b", RegexOption.IGNORE_CASE)) { it.value.uppercase(Locale.US) }
        return s.trim()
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
                    val original = v.trim()
                    if (original.isBlank() || original.equals("null", ignoreCase = true)) continue
                    if (Regex("^\\d{1,2}:\\d{2}(?::\\d{2})?\\s*(?:AM|PM|am|pm)?$").matches(original)) continue

                    // Numeric epoch string (including float seconds like "1705312345.0")
                    original.toDoubleOrNull()?.toLong()?.let { l ->
                        if (l > 1_000_000_000_000L) return ParsedTimestampResult(l, true)
                        if (l > 1_000_000_000L) return ParsedTimestampResult(l * 1000L, true)
                    }

                    val s = normalizeDateString(original)

                    // Handle "Today, 8:15 PM" / "Yesterday, 8:15 PM"
                    val relMatch = Regex("^(today|yesterday)(?:[,\\s]+(?:at\\s+)?(\\d{1,2}:\\d{2}\\s*(?:AM|PM)?))?$", RegexOption.IGNORE_CASE).find(s)
                    if (relMatch != null) {
                        val cal = Calendar.getInstance()
                        if (relMatch.groupValues[1].equals("yesterday", ignoreCase = true)) {
                            cal.add(Calendar.DAY_OF_YEAR, -1)
                        }
                        val timePart = relMatch.groupValues[2].trim()
                        if (timePart.isNotBlank()) {
                            val parsedTime = listOf("hh:mm a", "h:mm a", "HH:mm").firstNotNullOfOrNull { pat ->
                                runCatching { SimpleDateFormat(pat, Locale.US).apply { isLenient = false }.parse(timePart) }.getOrNull()
                            }
                            if (parsedTime != null) {
                                val tCal = Calendar.getInstance().apply { time = parsedTime }
                                cal.set(Calendar.HOUR_OF_DAY, tCal.get(Calendar.HOUR_OF_DAY))
                                cal.set(Calendar.MINUTE, tCal.get(Calendar.MINUTE))
                                cal.set(Calendar.SECOND, 0)
                                return ParsedTimestampResult(cal.timeInMillis, true)
                            }
                        }
                        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0)
                        return ParsedTimestampResult(cal.timeInMillis, false)
                    }

                    // Normalize fractional seconds on ISO strings (with or without TZ)
                    val cleanedIso = s
                        .replace(Regex("\\.\\d+(Z|[+-]\\d\\d:?\\d\\d)$"), "$1")
                        .replace(Regex("\\.\\d+$"), "")
                        .replace(Regex("([+-]\\d\\d)(\\d\\d)$"), "$1:$2")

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
                        "MMMM dd, yyyy, hh:mm a",
                        "MMMM d, yyyy, h:mm a",
                        "MMM dd, yyyy, hh:mm a",
                        "MMM d, yyyy, h:mm a",
                        "MMM dd, yyyy hh:mm a",
                        "MMM d, yyyy h:mm a",
                        "dd MMM yyyy, hh:mm a",
                        "d MMM yyyy, h:mm a",
                        "dd MMM yyyy 'at' hh:mm a",
                        "d MMM yyyy 'at' h:mm a",
                        "dd MMM yyyy hh:mm a",
                        "d MMM yyyy h:mm a",
                        "dd MMM ''yy, hh:mm a",
                        "d MMM ''yy, h:mm a",
                        "dd MMM ''yy hh:mm a",
                        "dd/MM/yyyy HH:mm:ss",
                        "dd/MM/yyyy HH:mm",
                        "dd-MM-yyyy HH:mm:ss",
                        "dd-MM-yyyy HH:mm"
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

                    val dateOnlyPatterns = listOf(
                        "yyyy-MM-dd", "dd MMM ''yy", "d MMM ''yy", "dd MMM yyyy", "d MMM yyyy",
                        "MMMM dd, yyyy", "MMMM d, yyyy", "MMM dd, yyyy", "MMM d, yyyy",
                        "dd/MM/yyyy", "dd-MM-yyyy"
                    )
                    for (pattern in dateOnlyPatterns) {
                        val parsed = runCatching {
                            SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }.parse(s)
                        }.getOrNull()
                        if (parsed != null) return ParsedTimestampResult(parsed.time, false)
                    }

                    val currentYear = Calendar.getInstance().get(Calendar.YEAR)
                    val yearlessTimed = listOf(
                        "dd MMM, hh:mm a yyyy", "d MMM, h:mm a yyyy", "dd MMM hh:mm a yyyy",
                        "dd MMM 'at' hh:mm a yyyy", "MMM dd, hh:mm a yyyy", "MMM d, h:mm a yyyy"
                    )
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

                    val yearlessDateOnly = listOf("dd MMM yyyy", "MMM dd yyyy").firstNotNullOfOrNull { pat ->
                        runCatching {
                            SimpleDateFormat(pat, Locale.US).apply { isLenient = false }.parse("$s $currentYear")
                        }.getOrNull()
                    }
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
        if (Regex("""^\d{1,2}:\d{2}\s*(?:am|pm)?$""", RegexOption.IGNORE_CASE).matches(s)) return ""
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
            "st. thomas mount" to "Chennai",
            "thomas mount" to "Chennai",
            "vadapalani" to "Chennai",
            "anna nagar" to "Chennai",
            "t nagar" to "Chennai",
            "pallavaram" to "Chennai",
            "chromepet" to "Chennai",
            "sholinganallur" to "Chennai",
            "perungudi" to "Chennai",
            "medavakkam" to "Chennai",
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

    fun isSmartCategoryEnabled(context: Context): Boolean = prefs(context).getBoolean("sync_smart_category", true)
    fun setSmartCategoryEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("sync_smart_category", enabled).apply()
    }

    const val SNACK_MAX_AMOUNT = 250.0
    const val AFTERNOON_DINNER_CUTOFF_MINUTES = 16 * 60 + 30

    private fun isMainMealText(hay: String): Boolean =
        hay.contains("biryani") || hay.contains("briyani") || hay.contains("meals") ||
            hay.contains("parotta") || hay.contains("dosa") || hay.contains("idli") ||
            hay.contains("fried rice") || hay.contains("noodles") || hay.contains("thali") ||
            hay.contains("chapati") || hay.contains("naan")

    fun resolveSmartCategoryId(
        order: VaultOrder,
        categories: List<CategoryEntity>,
        fallbackCategoryId: Long?
    ): Long {
        val expenseCats = categories.filter { !it.isIncome }
        if (expenseCats.isEmpty()) return fallbackCategoryId ?: 1L

        fun findByName(vararg keywords: String, parentName: String? = null): Long? =
            CategoryMatcher.findFirst(keywords, expenseCats, parentHint = parentName)?.id

        val hay = "${order.restaurant} ${order.itemsSummary}".lowercase()
        val plat = order.platform.lowercase()

        fun findSubOrParent(subKeywords: Array<String>, parentName: String, vararg fallbackNames: String): Long? {
            findByName(*subKeywords, parentName = parentName)?.let { return it }
            findByName(*subKeywords)?.let { return it }
            findByName(parentName)?.let { return it }
            if (fallbackNames.isNotEmpty()) findByName(*fallbackNames)?.let { return it }
            return null
        }

        fun resolveMealByTime(): Long? {
            if (!order.hasTimeComponent || !order.hasValidDate) {
                return findByName("Food Delivery", "Food")
            }
            val cal = Calendar.getInstance().apply { timeInMillis = order.dateMillis }
            val hour = cal.get(Calendar.HOUR_OF_DAY)
            val totalMinutes = hour * 60 + cal.get(Calendar.MINUTE)
            return when (hour) {
                in 5..10 -> findByName("Breakfast", parentName = "Food") ?: findByName("Breakfast")
                in 11..15 -> findByName("Lunch", parentName = "Food") ?: findByName("Lunch")
                in 16..17 -> if (totalMinutes < AFTERNOON_DINNER_CUTOFF_MINUTES) {
                    findByName("Lunch", parentName = "Food") ?: findByName("Lunch")
                } else {
                    findByName("Dinner", parentName = "Food") ?: findByName("Dinner")
                }
                else -> findByName("Dinner", parentName = "Food") ?: findByName("Dinner")
            } ?: findByName("Food Delivery", "Food")
        }

        if (plat.contains("zepto") || plat.contains("blinkit") || plat.contains("instamart")) {
            if (hay.contains("medicine") || hay.contains("tablet") || hay.contains("pharmacy") || hay.contains("syrup") || hay.contains("bandage")) {
                findSubOrParent(arrayOf("Medicine"), "Medical Expense", "Medical", "Pharmacy")?.let { return it }
            }
            if (hay.contains("shampoo") || hay.contains("toothpaste") || hay.contains("toothbrush") || hay.contains("sunscreen") || hay.contains("face wash") || hay.contains("soap") || hay.contains("deodorant")) {
                findSubOrParent(arrayOf("Self Care"), "Personal Care")?.let { return it }
            }
            if (hay.contains("water bottle") || hay.contains("drinking water") || hay.contains("bisleri") || hay.contains("aquafina") || hay.contains("kinley")) {
                findSubOrParent(arrayOf("Drinking Water"), "Snacks")?.let { return it }
            }
            if (hay.contains("chocolate") || hay.contains("dairy milk") || hay.contains("kitkat") || hay.contains("ferrero") || hay.contains("snickers")) {
                findSubOrParent(arrayOf("Chocolates"), "Shopping", "Ice Cream & Sweets", "Snacks")?.let { return it }
            }
            if (hay.contains("ice cream") || hay.contains("kulfi") || hay.contains("cake") || hay.contains("sweet") || hay.contains("mithai") || hay.contains("brownie")) {
                findSubOrParent(arrayOf("Ice Cream & Sweets", "Sweets"), "Snacks")?.let { return it }
            }
            if (hay.contains("cola") || hay.contains("coke") || hay.contains("pepsi") || hay.contains("sprite") || hay.contains("juice") || hay.contains("frooti") || hay.contains("maaza") || hay.contains("soda") || hay.contains("cool drink")) {
                findSubOrParent(arrayOf("Juices & Beverages"), "Snacks")?.let { return it }
            }
            if (hay.contains("chips") || hay.contains("lays") || hay.contains("kurkure") || hay.contains("biscuit") ||
                hay.contains("cookie") || hay.contains("namkeen") || hay.contains("mixture")
            ) {
                findSubOrParent(arrayOf("Street Food & Quick Bites"), "Snacks")?.let { return it }
            }
            if (hay.contains("coffee") || hay.contains("bru") || hay.contains("nescafe")) {
                findSubOrParent(arrayOf("Coffee"), "Tea & Coffee")?.let { return it }
            }
            if (hay.contains("chai") || Regex("\\btea\\b").containsMatchIn(hay)) {
                findSubOrParent(arrayOf("Tea"), "Tea & Coffee")?.let { return it }
            }
            if (hay.contains("fruit") || hay.contains("vegetable") || hay.contains("tomato") || hay.contains("onion") || hay.contains("banana") || hay.contains("apple") || hay.contains("coriander") || hay.contains("potato")) {
                findSubOrParent(arrayOf("Fruits & Vegetables"), "Home & Groceries")?.let { return it }
            }
            findSubOrParent(arrayOf("Daily Essentials"), "Home & Groceries", "Quick Commerce", "Groceries")?.let { return it }
        }

        // Meal detection comes FIRST so main meals are never misfiled under Snacks or sub-items.
        val isMainMealItem = isMainMealText(hay)
        if (isMainMealItem) {
            resolveMealByTime()?.let { return it }
            return findByName("Food Delivery", "Food") ?: fallbackCategoryId ?: expenseCats.first().id
        }

        if (hay.contains("coffee") || hay.contains("starbucks") || hay.contains("cafe coffee")) {
            findSubOrParent(arrayOf("Coffee"), "Tea & Coffee")?.let { return it }
        }
        if (hay.contains("teabon") || hay.contains("chai") || Regex("\\btea\\b").containsMatchIn(hay)) {
            findSubOrParent(arrayOf("Tea"), "Tea & Coffee")?.let { return it }
        }

        if (hay.contains("sweet") || hay.contains("mithai") || hay.contains("anandhaas") ||
            hay.contains("ice cream") || hay.contains("baskin") || hay.contains("ibaco") ||
            hay.contains("kulfi") || hay.contains("waffle") || hay.contains("cake") ||
            hay.contains("pastry") || hay.contains("brownie") || hay.contains("katli") ||
            hay.contains("gulab jamun") || hay.contains("rasmalai")
        ) {
            findSubOrParent(arrayOf("Ice Cream & Sweets", "Sweets"), "Snacks")?.let { return it }
        }

        if (hay.contains("milkshake") || hay.contains("frozen bottle") || hay.contains("juice") ||
            hay.contains("lassi") || hay.contains("cool drink") || hay.contains("coke") ||
            hay.contains("pepsi") || hay.contains("sprite") || hay.contains("mojito")
        ) {
            findSubOrParent(arrayOf("Juices & Beverages"), "Snacks")?.let { return it }
        }

        if (hay.contains("kfc") || hay.contains("fried chicken") || hay.contains("popcorn chicken") ||
            hay.contains("chicken wings") || hay.contains("hot wings") || hay.contains("nuggets") ||
            hay.contains("chicken strips") || hay.contains("shawarma")
        ) {
            findSubOrParent(arrayOf("Chicken & Non-Veg"), "Snacks")?.let { return it }
        }

        if (!order.hasTimeComponent || !order.hasValidDate) {
            return findByName("Food Delivery", "Food") ?: fallbackCategoryId ?: expenseCats.first().id
        }

        val cal = Calendar.getInstance().apply { timeInMillis = order.dateMillis }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val mealSub = when (hour) {
            in 5..10 -> findByName("Breakfast", parentName = "Food") ?: findByName("Breakfast")
            in 11..15 -> findByName("Lunch", parentName = "Food") ?: findByName("Lunch")
            in 16..17 -> if (order.amount < SNACK_MAX_AMOUNT) {
                findSubOrParent(arrayOf("Street Food & Quick Bites"), "Snacks") ?: resolveMealByTime()
            } else {
                resolveMealByTime()
            }
            else -> findByName("Dinner", parentName = "Food") ?: findByName("Dinner")
        }
        if (mealSub != null) return mealSub

        return findByName("Food Delivery", "Food") ?: fallbackCategoryId ?: expenseCats.first().id
    }

    fun formatCategoryPath(categoryId: Long, categories: List<CategoryEntity>): String {
        val catMap = categories.associateBy { it.id }
        val c = catMap[categoryId] ?: return "Food"
        val p = c.parentCategoryId?.let { catMap[it] }
        return if (p != null) "${p.name} - ${c.name}" else c.name
    }

    fun loadDismissedOrderIds(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_DISMISSED_ORDERS, emptySet())?.toSet() ?: emptySet()

    fun dismissOrder(context: Context, orderId: String) {
        val canon = canonicalOrderId(orderId)
        if (canon.isBlank()) return
        val p = prefs(context)
        val cur = p.getStringSet(KEY_DISMISSED_ORDERS, emptySet())?.toMutableSet() ?: mutableSetOf()
        cur.add(canon)
        p.edit().putStringSet(KEY_DISMISSED_ORDERS, cur).apply()
    }

    /**
     * Finds existing expense transactions within [windowDays] calendar days of [order.dateMillis].
     * windowDays = 0 means same calendar day (previously broken by 0 * 86_400_000L = 0ms!).
     */
    fun findSameDayExpenseCandidates(
        order: VaultOrder,
        existingTransactions: List<TransactionEntity>,
        windowDays: Int = 1
    ): List<TransactionEntity> {
        if (!order.hasValidDate || order.dateMillis <= 0L) return emptyList()
        val maxDayDist = windowDays.coerceAtLeast(0)
        return existingTransactions
            .filter { tx ->
                tx.type == TxType.EXPENSE &&
                    tx.dateMillis > 0L &&
                    calendarDayDistance(tx.dateMillis, order.dateMillis) <= maxDayDist
            }
            .sortedBy { tx -> abs(tx.amount - order.amount) }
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
        val hay = "${order.restaurant} ${order.itemsSummary}".lowercase()

        // Derive prefix from the resolved category; if only parent "Food" / "Food Delivery" was passed,
        // infer Breakfast/Lunch/Dinner using the meal cutoff (never "Snacks" for Food).
        val effectiveLabel = if (lower == "food" || lower == "food delivery") {
            if (order.hasTimeComponent && order.hasValidDate) {
                val cal = Calendar.getInstance().apply { timeInMillis = order.dateMillis }
                val hour = cal.get(Calendar.HOUR_OF_DAY)
                val totalMin = hour * 60 + cal.get(Calendar.MINUTE)
                when (hour) {
                    in 5..10 -> "Breakfast"
                    in 11..15 -> "Lunch"
                    in 16..17 -> if (totalMin < AFTERNOON_DINNER_CUTOFF_MINUTES) "Lunch" else "Dinner"
                    else -> "Dinner"
                }
            } else "Dinner"
        } else rawSub
        val effLower = effectiveLabel.lowercase()

        return when {
            effLower in setOf("breakfast", "lunch", "dinner", "tea", "coffee") -> {
                if (dist != null) "$effectiveLabel - $dist Online Order" else "$effectiveLabel - Online Order"
            }
            effLower == "snacks" || effLower.contains("street food") || effLower.contains("quick bites") -> {
                if (dist != null) "Snacks - $dist Online Order" else "Snacks - Online Order"
            }
            effLower.contains("ice cream") || effLower.contains("sweets") -> {
                when {
                    hay.contains("kulfi") -> "Snacks - Kulfi Online Order"
                    hay.contains("ice cream") || hay.contains("baskin") || hay.contains("ibaco") -> "Ice cream - Online Order"
                    else -> "Sweets - Online Order"
                }
            }
            effLower.contains("chicken") || effLower.contains("non-veg") -> {
                when {
                    hay.contains("kfc") -> "KFC - Online Order"
                    hay.contains("fried chicken") -> "Fried chicken - Online Order"
                    dist != null -> "Snacks - $dist Online Order"
                    else -> "Snacks - Online Order"
                }
            }
            effLower.contains("juice") || effLower.contains("beverage") -> {
                when {
                    hay.contains("coke") || hay.contains("pepsi") || hay.contains("sprite") || hay.contains("cola") || hay.contains("cool drink") ->
                        "Cool Drinks - Online Order"
                    dist != null -> "Juice - $dist Online Order"
                    else -> "Juice - Online Order"
                }
            }
            effLower.contains("daily essentials") || effLower.contains("groceries") || effLower.contains("quick commerce") -> {
                if (dist != null) "Groceries - $dist Online Order" else "Groceries - Online Order"
            }
            else -> "$effectiveLabel - Online Order"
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

    /**
     * Merges one or more [VaultOrder] rich notes into an existing transaction note.
     * Preserves any manual (non-pipe) note and appends additional order notes with " ; "
     * instead of overwriting previously merged orders on a consolidated transaction.
     */
    fun buildMergedLedgerNote(existingNote: String, orders: List<VaultOrder>): String {
        val newNotes = orders
            .map { buildCleanLedgerNote(it).trim() }
            .filter { it.isNotBlank() }
            .distinct()
        if (newNotes.isEmpty()) return existingNote.trim()

        val trimmedExisting = existingNote.trim()
        if (trimmedExisting.isBlank()) {
            return newNotes.joinToString(" ; ")
        }
        if (!trimmedExisting.contains("|")) {
            return "${newNotes.joinToString(" ; ")} ($trimmedExisting)"
        }

        val existingParts = trimmedExisting
            .split(" ; ")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toMutableList()
        for (note in newNotes) {
            val alreadyPresent = existingParts.any { part ->
                part.equals(note, ignoreCase = true) || part.startsWith("$note (", ignoreCase = true)
            }
            if (!alreadyPresent) {
                existingParts.add(note)
            }
        }
        return existingParts.joinToString(" ; ")
    }

    /**
     * Finds consolidated-transaction match suggestions for [order] in the Action Required UI:
     * 1) Partially-merged transactions whose remaining unmatched balance equals [order.amount].
     * 2) Unmerged transactions whose amount equals [order.amount] + another unmatched peer order
     *    on the same/adjacent day.
     */
    fun findConsolidatedMatchesForOrder(
        order: VaultOrder,
        peerUnmatchedOrders: List<VaultOrder>,
        allVaultOrders: List<VaultOrder>,
        existingTransactions: List<TransactionEntity>,
        windowDays: Int = 1
    ): List<ConsolidatedMatchCandidate> {
        if (!order.hasValidDate || order.dateMillis <= 0L) return emptyList()
        val maxDayDist = windowDays.coerceAtLeast(0)
        val orderCanon = canonicalOrderId(order.id)
        val vaultByCanon = allVaultOrders.associateBy { canonicalOrderId(it.id) }
        val results = mutableListOf<ConsolidatedMatchCandidate>()
        val seenTxIds = mutableSetOf<Long>()

        val nearbyExpenses = existingTransactions.filter { tx ->
            tx.type == TxType.EXPENSE &&
                tx.dateMillis > 0L &&
                calendarDayDistance(tx.dateMillis, order.dateMillis) <= maxDayDist
        }

        // 1. Check partially-merged transactions whose remaining amount matches this order
        for (tx in nearbyExpenses) {
            val linkedIds = parseSourceOrderIds(tx.sourceOrderId)
            if (linkedIds.isEmpty() || (orderCanon.isNotBlank() && orderCanon in linkedIds)) continue
            val linkedOrders = linkedIds.mapNotNull { vaultByCanon[it] }
            if (linkedOrders.size != linkedIds.size) continue
            val linkedSum = linkedOrders.sumOf { it.amount }
            val remaining = tx.amount - linkedSum
            val tol = 1.50 * (linkedIds.size + 1)
            if (remaining > 1.50 && abs(order.amount - remaining) <= tol) {
                seenTxIds.add(tx.id)
                results.add(
                    ConsolidatedMatchCandidate(
                        transaction = tx,
                        orders = listOf(order),
                        remainingAmount = remaining,
                        alreadyLinkedCount = linkedIds.size
                    )
                )
            }
        }

        // 2. Check unmerged transactions whose amount matches order + a peer unmatched order
        val validPeers = peerUnmatchedOrders.filter { peer ->
            peer.hasValidDate &&
                peer.dateMillis > 0L &&
                !isOrderCancelledOrFailed(peer) &&
                canonicalOrderId(peer.id) != orderCanon &&
                calendarDayDistance(peer.dateMillis, order.dateMillis) <= maxDayDist
        }
        if (validPeers.isNotEmpty()) {
            for (tx in nearbyExpenses) {
                if (tx.id in seenTxIds || !tx.sourceOrderId.isNullOrBlank()) continue
                if (tx.amount <= order.amount + 1.50) continue
                val bestPeer = validPeers
                    .filter { peer ->
                        calendarDayDistance(tx.dateMillis, peer.dateMillis) <= maxDayDist &&
                            abs((order.amount + peer.amount) - tx.amount) <= 3.00
                    }
                    .minByOrNull { peer -> abs((order.amount + peer.amount) - tx.amount) }
                if (bestPeer != null) {
                    seenTxIds.add(tx.id)
                    results.add(
                        ConsolidatedMatchCandidate(
                            transaction = tx,
                            orders = listOf(order, bestPeer),
                            remainingAmount = 0.0,
                            alreadyLinkedCount = 0
                        )
                    )
                }
            }
        }

        return results.sortedBy { cand ->
            val targetAmt = if (cand.alreadyLinkedCount > 0) cand.remainingAmount else cand.transaction.amount
            abs(cand.orders.sumOf { it.amount } - targetAmt)
        }
    }

    /**
     * Pure planner for Auto-Match reconciliation:
     * - Pass 1: Exact 1-to-1 same-day match (within ₹1.50).
     * - Pass 2: Complete partially-merged consolidated transactions whose remaining balance matches a same-day order.
     * - Pass 3: Match unambiguous pairs (2 orders) or triples (3 orders) on the same calendar day whose sum
     *           matches an unmerged same-day expense transaction.
     */
    fun planAutoMatchReconciliation(
        unmatchedOrders: List<VaultOrder>,
        allVaultOrders: List<VaultOrder>,
        allTransactions: List<TransactionEntity>
    ): AutoMatchPlan {
        val existingSourceIds = allTransactions
            .flatMap { parseSourceOrderIds(it.sourceOrderId) }
            .toMutableSet()
        val claimedTxIds = mutableSetOf<Long>()
        val matchedOrderCanons = mutableSetOf<String>()
        val actions = mutableListOf<AutoMatchAction>()

        var invalidDateCount = 0
        val candidates = mutableListOf<VaultOrder>()
        val seenInputCanons = mutableSetOf<String>()
        for (o in unmatchedOrders) {
            if (isOrderCancelledOrFailed(o)) continue
            val canonId = canonicalOrderId(o.id)
            if (canonId.isNotBlank() && (canonId in existingSourceIds || !seenInputCanons.add(canonId))) continue
            if (!o.hasValidDate || o.dateMillis <= 0L) {
                invalidDateCount++
                continue
            }
            candidates.add(o)
        }

        fun txMatchesOrderHint(tx: TransactionEntity, o: VaultOrder): Boolean {
            val hay = "${tx.title} ${tx.note}".lowercase()
            val platLow = o.platform.lowercase().trim()
            val platTokens = when {
                platLow.contains("instamart") -> listOf("instamart", "swiggy")
                platLow.isNotBlank() -> listOf(platLow)
                else -> emptyList()
            }
            if (platTokens.any { hay.contains(it) }) return true
            val restTokens = o.restaurant.lowercase().trim().split(Regex("[^a-z0-9]+")).filter {
                it.length >= 4 && it !in setOf("swiggy", "zomato", "zepto", "blinkit", "instamart", "food", "restaurant", "mess", "hotel")
            }
            if (restTokens.any { hay.contains(it) }) return true
            return hay.contains("online order") || hay.contains("food") || hay.contains("dinner") ||
                hay.contains("lunch") || hay.contains("breakfast") || hay.contains("snacks")
        }

        // Pass 1a: Exact 1-to-1 same-day match (with platform/food tie-breaker if multiple same-amount txs exist)
        for (o in candidates) {
            val canonId = canonicalOrderId(o.id)
            val exactMatches = findSameDayExpenseCandidates(o, allTransactions, windowDays = 0)
                .filter { tx ->
                    tx.id !in claimedTxIds &&
                        tx.sourceOrderId.isNullOrBlank() &&
                        abs(tx.amount - o.amount) <= 1.50
                }
            val chosen = when {
                exactMatches.size == 1 -> exactMatches.first()
                exactMatches.size > 1 -> {
                    val hinted = exactMatches.filter { txMatchesOrderHint(it, o) }
                    if (hinted.size == 1) hinted.first() else null
                }
                else -> null
            }
            if (chosen != null) {
                claimedTxIds.add(chosen.id)
                if (canonId.isNotBlank()) {
                    existingSourceIds.add(canonId)
                    matchedOrderCanons.add(canonId)
                }
                actions.add(AutoMatchAction(transaction = chosen, orders = listOf(o), isConsolidated = false))
            }
        }

        // Pass 1b: Adjacent-day (+/- 1 day) 1-to-1 match for late-night / next-day logged orders
        for (o in candidates) {
            val canonId = canonicalOrderId(o.id)
            if (canonId.isNotBlank() && canonId in matchedOrderCanons) continue
            val adjMatches = findSameDayExpenseCandidates(o, allTransactions, windowDays = 1)
                .filter { tx ->
                    tx.id !in claimedTxIds &&
                        tx.sourceOrderId.isNullOrBlank() &&
                        abs(tx.amount - o.amount) <= 1.50
                }
            val chosen = when {
                adjMatches.size == 1 -> {
                    val onlyTx = adjMatches.first()
                    val competingOrders = candidates.count { other ->
                        val oc = canonicalOrderId(other.id)
                        oc !in matchedOrderCanons && abs(other.amount - onlyTx.amount) <= 1.50 &&
                            calendarDayDistance(other.dateMillis, onlyTx.dateMillis) <= 1
                    }
                    if (competingOrders == 1 || txMatchesOrderHint(onlyTx, o)) onlyTx else null
                }
                adjMatches.size > 1 -> {
                    val hinted = adjMatches.filter { txMatchesOrderHint(it, o) }
                    if (hinted.size == 1) hinted.first() else null
                }
                else -> null
            }
            if (chosen != null) {
                claimedTxIds.add(chosen.id)
                if (canonId.isNotBlank()) {
                    existingSourceIds.add(canonId)
                    matchedOrderCanons.add(canonId)
                }
                actions.add(AutoMatchAction(transaction = chosen, orders = listOf(o), isConsolidated = false))
            }
        }

        // Pass 2: Complete partially-merged consolidated transactions on the same day
        val vaultByCanon = (allVaultOrders + candidates).associateBy { canonicalOrderId(it.id) }
        val remainingAfterPass1 = candidates.filter { canonicalOrderId(it.id) !in matchedOrderCanons }
        for (o in remainingAfterPass1) {
            val canonId = canonicalOrderId(o.id)
            val partialMatches = findSameDayExpenseCandidates(o, allTransactions, windowDays = 0)
                .filter { tx ->
                    if (tx.id in claimedTxIds) return@filter false
                    val linkedIds = parseSourceOrderIds(tx.sourceOrderId)
                    if (linkedIds.isEmpty() || (canonId.isNotBlank() && canonId in linkedIds)) return@filter false
                    val linkedOrders = linkedIds.mapNotNull { vaultByCanon[it] }
                    if (linkedOrders.size != linkedIds.size) return@filter false
                    val remaining = tx.amount - linkedOrders.sumOf { it.amount }
                    val tol = 1.50 * (linkedIds.size + 1)
                    remaining > 1.50 && abs(o.amount - remaining) <= tol
                }
            if (partialMatches.size == 1) {
                val target = partialMatches.first()
                claimedTxIds.add(target.id)
                if (canonId.isNotBlank()) {
                    existingSourceIds.add(canonId)
                    matchedOrderCanons.add(canonId)
                }
                actions.add(AutoMatchAction(transaction = target, orders = listOf(o), isConsolidated = true))
            }
        }

        // Pass 3: Match unambiguous 2-order or 3-order same-day sums into an unmerged consolidated expense
        val remainingByDay = candidates
            .filter { canonicalOrderId(it.id) !in matchedOrderCanons }
            .groupBy { dayIndex(it.dateMillis) }

        val expensesByDay = allTransactions
            .filter { it.type == TxType.EXPENSE && it.dateMillis > 0L && it.sourceOrderId.isNullOrBlank() }
            .groupBy { dayIndex(it.dateMillis) }

        for ((dayIdx, dayOrders) in remainingByDay) {
            if (dayOrders.size < 2) continue
            val dayTxs = expensesByDay[dayIdx].orEmpty().filter { it.id !in claimedTxIds }
            if (dayTxs.isEmpty()) continue

            val pool = dayOrders.toMutableList()
            for (tx in dayTxs) {
                if (tx.id in claimedTxIds || pool.size < 2) continue

                // Try pairs first (2 orders -> 1 tx)
                val pairTol = 3.00
                val matchingPairs = mutableListOf<List<VaultOrder>>()
                for (i in 0 until pool.size) {
                    for (j in i + 1 until pool.size) {
                        val a = pool[i]
                        val b = pool[j]
                        if (abs((a.amount + b.amount) - tx.amount) <= pairTol) {
                            matchingPairs.add(listOf(a, b))
                        }
                    }
                }
                if (matchingPairs.size == 1) {
                    val competingTxs = dayTxs.count { other ->
                        other.id !in claimedTxIds && abs(other.amount - tx.amount) <= pairTol
                    }
                    if (competingTxs == 1) {
                        val chosen = matchingPairs.first()
                        claimedTxIds.add(tx.id)
                        pool.removeAll(chosen)
                        chosen.forEach { ord ->
                            val c = canonicalOrderId(ord.id)
                            if (c.isNotBlank()) {
                                existingSourceIds.add(c)
                                matchedOrderCanons.add(c)
                            }
                        }
                        actions.add(AutoMatchAction(transaction = tx, orders = chosen, isConsolidated = true))
                        continue
                    }
                }

                // Fallback: try triples (3 orders -> 1 tx) if no pair matched
                if (matchingPairs.isEmpty() && pool.size >= 3) {
                    val tripleTol = 4.50
                    val matchingTriples = mutableListOf<List<VaultOrder>>()
                    for (i in 0 until pool.size) {
                        for (j in i + 1 until pool.size) {
                            for (k in j + 1 until pool.size) {
                                val a = pool[i]
                                val b = pool[j]
                                val c = pool[k]
                                if (abs((a.amount + b.amount + c.amount) - tx.amount) <= tripleTol) {
                                    matchingTriples.add(listOf(a, b, c))
                                }
                            }
                        }
                    }
                    if (matchingTriples.size == 1) {
                        val competingTxs = dayTxs.count { other ->
                            other.id !in claimedTxIds && abs(other.amount - tx.amount) <= tripleTol
                        }
                        if (competingTxs == 1) {
                            val chosen = matchingTriples.first()
                            claimedTxIds.add(tx.id)
                            pool.removeAll(chosen)
                            chosen.forEach { ord ->
                                val c = canonicalOrderId(ord.id)
                                if (c.isNotBlank()) {
                                    existingSourceIds.add(c)
                                    matchedOrderCanons.add(c)
                                }
                            }
                            actions.add(AutoMatchAction(transaction = tx, orders = chosen, isConsolidated = true))
                        }
                    }
                }
            }
        }

        val remainingUnmatched = candidates.count { canonicalOrderId(it.id) !in matchedOrderCanons }
        return AutoMatchPlan(actions = actions, unmatchedCount = invalidDateCount + remainingUnmatched)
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
        val m = Regex("\\b(\\d{1,2}(?:st|nd|rd|th)?\\s+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*(?:[,'\\s]+\\d{2,4})?(?:[,\\s]+(?:at\\s+)?\\d{1,2}:\\d{2}\\s*(?:AM|PM|am|pm)?)?)\\b", RegexOption.IGNORE_CASE).find(text)
        if (m != null) {
            parseTimestampOrNull(m.groupValues[1])?.let { return it }
        }
        val slash = Regex("\\b(\\d{1,2}/\\d{1,2}/20\\d{2})\\b").find(text)
        return if (slash != null) parseTimestampOrNull(slash.groupValues[1]) else null
    }
}
