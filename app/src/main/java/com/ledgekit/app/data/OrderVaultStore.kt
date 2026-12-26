package com.ledgekit.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs


object OrderVaultStore {
    private const val PREFS_NAME = "order_vault_prefs"
    private const val KEY_ORDERS = "captured_orders_json" // DEPRECATED: kept for one-time migration to Room
    private const val KEY_SYNCED_IDS = "synced_order_ids"
    private const val KEY_AUTO_SYNC = "auto_sync_enabled"
    private const val KEY_ROOM_MIGRATION_DONE = "room_migration_v1_done"
    private const val KEY_DISMISSED_ORDERS = "order_vault_dismissed_ids"
    private val ORDER_LOCK = Any()
    private val migrationMutex = Mutex()

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun db(context: Context): AppDatabase =
        AppDatabase.getInstance(context.applicationContext)

    private fun dao(context: Context): AppDao = db(context).dao()

    private suspend fun ensureMigratedToRoomSuspend(context: Context) {
        val p = prefs(context)
        if (p.getBoolean(KEY_ROOM_MIGRATION_DONE, false)) return
        migrationMutex.withLock {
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
                        dao(context).insertVaultOrders(entities)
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
                    withContext(Dispatchers.IO) { ensureMigratedToRoomSuspend(appCtx) }
                }
            }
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
        val zone = ZoneId.systemDefault()
        return LocalDate.now(zone).minusDays(30).atStartOfDay(zone).toInstant().toEpochMilli()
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
        val d = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
        return d.year * 1000L + d.dayOfYear
    }

    /** Days difference between two timestamps using calendar dates (DST-safe and year-boundary-safe). */
    internal fun calendarDayDistance(aMillis: Long, bMillis: Long): Int {
        if (aMillis <= 0L || bMillis <= 0L) return Int.MAX_VALUE
        val da = LedgerQueries.localDateOf(aMillis)
        val db = LedgerQueries.localDateOf(bMillis)
        return abs(java.time.temporal.ChronoUnit.DAYS.between(da, db)).toInt()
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
        private val expensesByEpochDay = ledgerTxs
            .asSequence()
            .filter { it.type == TxType.EXPENSE && it.dateMillis > 0L }
            .groupBy { LedgerQueries.localDateOf(it.dateMillis).toEpochDay() }

        fun findMatchingLedgerTx(order: VaultOrder, excludedTxIds: Set<Long> = emptySet()): TransactionEntity? {
            val canonId = canonicalOrderId(order.id)
            if (canonId.isNotBlank()) {
                bySourceOrderId[canonId]?.takeIf { it.id !in excludedTxIds }?.let { return it }
            }
            if (!order.hasValidDate || order.dateMillis <= 0L) return null

            val orderEpochDay = LedgerQueries.localDateOf(order.dateMillis).toEpochDay()
            val orderAmountPaise = Money.toPaise(order.amount)
            val platLow = order.platform.lowercase().trim()
            val platTokens = when {
                platLow.contains("instamart") -> listOf("instamart", "swiggy", "bundl")
                platLow.contains("zomato") -> listOf("zomato", "eternal")
                platLow.contains("swiggy") -> listOf("swiggy", "bundl")
                platLow.isNotBlank() -> listOf(platLow)
                else -> emptyList()
            }
            val restLow = order.restaurant.lowercase().trim()
            val restTokens = restLow.split(Regex("[^a-z0-9]+")).filter {
                it.length >= 4 && it !in setOf("swiggy", "zomato", "zepto", "blinkit", "instamart", "food", "restaurant", "mess", "hotel")
            }

            fun matchInDay(epochDay: Long): TransactionEntity? {
                val candidates = expensesByEpochDay[epochDay].orEmpty().filter { tx ->
                    tx.id !in excludedTxIds && abs(tx.effectiveAmountPaise - orderAmountPaise) <= 150L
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

            return matchInDay(orderEpochDay)
                ?: matchInDay(orderEpochDay - 1L)
                ?: matchInDay(orderEpochDay + 1L)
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
        ensureMigratedToRoomSuspend(context)
        val rawRows = db(context).dao().getVaultOrdersOnce()
        val rawOrders = rawRows.map { it.toVaultOrder() }.filterNot { isOrderCancelledOrFailed(it) }
        deduplicateOrders(rawOrders)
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

    /**
     * Returns true for non-OrderVault `sourceOrderId` namespaces (Statement/SMS imports,
     * Fuel Log ledger syncs, AutoFetch widget commits, and CSV imports).
     */
    fun isNonOrderVaultSourceId(id: String): Boolean {
        val t = id.trim()
        return t.startsWith("stmt:", ignoreCase = true) ||
            t.startsWith("fuel:", ignoreCase = true) ||
            t.startsWith("autofetch_", ignoreCase = true) ||
            t.startsWith("csv_", ignoreCase = true)
    }

    /**
     * Returns true only when [sourceOrderId] already contains an OrderVault order link
     * (ignoring non-OrderVault IDs like `stmt:...`, `fuel:...`, `autofetch_...`, `CSV_...`).
     */
    fun hasOrderVaultLink(sourceOrderId: String?): Boolean {
        val ids = parseSourceOrderIds(sourceOrderId)
        if (ids.isEmpty()) return false
        return ids.any { !isNonOrderVaultSourceId(it) }
    }

    /**
     * Strips OrderVault order IDs from [sourceOrderId] while preserving any underlying
     * non-OrderVault provenance ID (e.g. `stmt:ref:...`, `fuel:...`), or returns null if none remain.
     */
    fun stripOrderVaultIds(sourceOrderId: String?): String? {
        val kept = parseSourceOrderIds(sourceOrderId).filter { isNonOrderVaultSourceId(it) }
        return kept.takeIf { it.isNotEmpty() }?.joinToString(",")
    }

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
        val txPaise = tx.effectiveAmountPaise
        return remainingVault.indexOfFirst { vo ->
            vo.platform.equals(plat, ignoreCase = true) &&
                vo.restaurant.equals(merchant, ignoreCase = true) &&
                abs(Money.toPaise(vo.amount) - txPaise) <= 150L &&
                (!vo.hasValidDate || calendarDayDistance(vo.dateMillis, tx.dateMillis) <= 1)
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
                val parsed = OrderVaultJsonParser.parseTimestampDetailed(m.groupValues[1])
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
        ensureMigratedToRoomSuspend(context)
        val clean = deduplicateOrders(orders).map { it.toEntity() }
        dao(context).replaceAllVaultOrders(clean)
    }

    /**
     * Non-blocking atomic smart-merge into Room on Dispatchers.IO: inserts new orders
     * AND upgrades existing rows when incoming data has better fields.
     */
    suspend fun mergeOrdersDetailedSuspend(context: Context, incoming: List<VaultOrder>): VaultMergeResult = withContext(Dispatchers.IO) {
        ensureMigratedToRoomSuspend(context)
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

    suspend fun purgeOrdersSuspend(context: Context, canonicalIds: Collection<String>) = withContext(Dispatchers.IO) {
        if (canonicalIds.isEmpty()) return@withContext
        ensureMigratedToRoomSuspend(context)
        val normalized = canonicalIds.map { canonicalOrderId(it) }.filter { it.isNotBlank() }.distinct()
        if (normalized.isEmpty()) return@withContext
        normalized.chunked(400).forEach { chunk -> dao(context).deleteVaultOrdersByIds(chunk) }
    }

    suspend fun clearOrdersSuspend(context: Context) = withContext(Dispatchers.IO) {
        ensureMigratedToRoomSuspend(context)
        dao(context).clearVaultOrders()
    }

    fun exportCsv(orders: List<VaultOrder>): String {
        val q = 34.toChar().toString()
        val dq = q + q
        val sb = StringBuilder()
        sb.appendLine("Order ID,Platform,Date,District,Merchant/Restaurant,Amount,Status,Item Count,Items")
        orders.forEach { o ->
            val escMerch = o.restaurant.replace(q, dq)
            val itemsClean = o.itemsSummary.trim()
            val escItems = itemsClean.replace(q, dq)
            val itemCount = if (itemsClean.isBlank()) 0 else itemsClean.split(",").count { it.isNotBlank() }
            sb.appendLine(q + o.id + q + "," + q + o.platform + q + "," + q + DateTimeFormatters.formatDateTimeMinutes(o.dateMillis) + q + "," + q + inferDistrict(o) + q + "," + q + escMerch + q + "," + o.amount + "," + q + o.status + q + "," + itemCount + "," + q + escItems + q)
        }
        return sb.toString()
    }

    fun exportJson(orders: List<VaultOrder>): String {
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
                    put("dateFormatted", DateTimeFormatters.formatDateTimeMinutes(o.dateMillis))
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

    fun isSmartCategoryEnabled(context: Context): Boolean = prefs(context).getBoolean("sync_smart_category", true)
    fun setSmartCategoryEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("sync_smart_category", enabled).apply()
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

    // --- Delegated status classification (OrderVaultStatusClassifier) ---

    fun isStatusCancelledOrFailed(rawStatus: String?): Boolean =
        OrderVaultStatusClassifier.isStatusCancelledOrFailed(rawStatus)

    fun isOrderCancelledOrFailed(order: VaultOrder): Boolean =
        OrderVaultStatusClassifier.isOrderCancelledOrFailed(order)

    // --- Delegated JSON & timestamp parsing (OrderVaultJsonParser) ---

    fun extractOrdersFromJson(
        platform: VaultPlatform,
        rawJson: String,
        sourceUrl: String = "",
        failedOut: MutableSet<String>? = null
    ): List<VaultOrder> =
        OrderVaultJsonParser.extractOrdersFromJson(platform, rawJson, sourceUrl, failedOut)

    fun parseTimestampOrNull(vararg raw: Any?): Long? =
        OrderVaultJsonParser.parseTimestampOrNull(*raw)

    fun parseDateFromFreeText(text: String?): Long? =
        OrderVaultJsonParser.parseDateFromFreeText(text)

    fun normalizeDistrict(raw: String?): String =
        OrderVaultJsonParser.normalizeDistrict(raw)

    fun inferDistrict(order: VaultOrder): String =
        OrderVaultJsonParser.inferDistrict(order)

    // --- Delegated smart-category & reconciliation engine (OrderVaultReconciliation) ---

    const val SNACK_MAX_AMOUNT = OrderVaultReconciliation.SNACK_MAX_AMOUNT
    const val AFTERNOON_DINNER_CUTOFF_MINUTES = OrderVaultReconciliation.AFTERNOON_DINNER_CUTOFF_MINUTES

    fun resolveSmartCategoryId(
        order: VaultOrder,
        categories: List<CategoryEntity>,
        fallbackCategoryId: Long?
    ): Long = OrderVaultReconciliation.resolveSmartCategoryId(order, categories, fallbackCategoryId)

    fun formatCategoryPath(categoryId: Long, categories: List<CategoryEntity>): String =
        OrderVaultReconciliation.formatCategoryPath(categoryId, categories)

    fun findSameDayExpenseCandidates(
        order: VaultOrder,
        existingTransactions: List<TransactionEntity>,
        windowDays: Int = 1
    ): List<TransactionEntity> =
        OrderVaultReconciliation.findSameDayExpenseCandidates(order, existingTransactions, windowDays)

    fun buildCleanLedgerTitle(
        order: VaultOrder,
        resolvedCategoryName: String?,
        formattedCategoryPath: String? = null
    ): String = OrderVaultReconciliation.buildCleanLedgerTitle(order, resolvedCategoryName, formattedCategoryPath)

    fun buildCleanLedgerNote(order: VaultOrder): String =
        OrderVaultReconciliation.buildCleanLedgerNote(order)

    fun isSmsOrAutoImportNote(note: String): Boolean =
        OrderVaultReconciliation.isSmsOrAutoImportNote(note)

    fun buildMergedLedgerNote(existingNote: String, orders: List<VaultOrder>): String =
        OrderVaultReconciliation.buildMergedLedgerNote(existingNote, orders)

    fun planNoteUpdatesByDateAndAmount(
        vaultOrders: List<VaultOrder>,
        existingTransactions: List<TransactionEntity>,
        categories: List<CategoryEntity>
    ): List<NoteUpdateCandidate> =
        OrderVaultReconciliation.planNoteUpdatesByDateAndAmount(vaultOrders, existingTransactions, categories)

    fun findConsolidatedMatchesForOrder(
        order: VaultOrder,
        peerUnmatchedOrders: List<VaultOrder>,
        allVaultOrders: List<VaultOrder>,
        existingTransactions: List<TransactionEntity>,
        windowDays: Int = 1
    ): List<ConsolidatedMatchCandidate> =
        OrderVaultReconciliation.findConsolidatedMatchesForOrder(
            order = order,
            peerUnmatchedOrders = peerUnmatchedOrders,
            allVaultOrders = allVaultOrders,
            existingTransactions = existingTransactions,
            windowDays = windowDays
        )

    fun planAutoMatchReconciliation(
        unmatchedOrders: List<VaultOrder>,
        allVaultOrders: List<VaultOrder>,
        allTransactions: List<TransactionEntity>
    ): AutoMatchPlan =
        OrderVaultReconciliation.planAutoMatchReconciliation(
            unmatchedOrders = unmatchedOrders,
            allVaultOrders = allVaultOrders,
            allTransactions = allTransactions
        )

    fun isOrderVaultSyncedTx(tx: TransactionEntity): Boolean =
        OrderVaultReconciliation.isOrderVaultSyncedTx(tx)

    fun extractPlatformAndMerchant(tx: TransactionEntity): Pair<String, String> =
        OrderVaultReconciliation.extractPlatformAndMerchant(tx)

}
