package com.ledgekit.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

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
    val hasValidDate: Boolean = true
)

object OrderVaultStore {
    private const val PREFS_NAME = "order_vault_prefs"
    private const val KEY_ORDERS = "captured_orders_json"
    private const val KEY_SYNCED_IDS = "synced_order_ids"
    private const val KEY_AUTO_SYNC = "auto_sync_enabled"

    fun isAutoSyncEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_SYNC, true)
    }

    fun setAutoSyncEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_AUTO_SYNC, enabled).apply()
    }

    fun getSyncWalletId(context: Context): Long? {
        val v = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong("sync_wallet_id", -1L)
        return if (v > 0L) v else null
    }

    fun setSyncWalletId(context: Context, walletId: Long) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putLong("sync_wallet_id", walletId).apply()
    }

    fun getSyncCategoryId(context: Context): Long? {
        val v = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getLong("sync_category_id", -1L)
        return if (v > 0L) v else null
    }

    fun setSyncCategoryId(context: Context, categoryId: Long) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putLong("sync_category_id", categoryId).apply()
    }

    fun clearSyncedIds(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().remove(KEY_SYNCED_IDS).apply()
    }

    fun getSyncStartDateMillis(context: Context): Long {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getLong("sync_start_date_millis", -1L)
        if (saved > 0L) return saved
        // Default: 30 days ago at 00:00:00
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
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putLong("sync_start_date_millis", millis).apply()
    }

    fun isIncludeAllOlder(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean("sync_include_all_older", false)
    }

    fun setIncludeAllOlder(context: Context, includeAll: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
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
     * Matches a captured VaultOrder against ANY existing ledger transaction (including older Cashew/manual records
     * that have different titles or ₹1 rounding differences like ₹374 vs ₹374.51 or midnight ±1 day logging).
     */
    fun findMatchingLedgerTx(
        order: VaultOrder,
        ledgerTxs: List<TransactionEntity>,
        categories: List<CategoryEntity> = emptyList()
    ): TransactionEntity? {
        val orderDayIdx = dayIndex(order.dateMillis)
        val platLow = order.platform.lowercase()
        val restLow = order.restaurant.lowercase().trim()
        val restToken = restLow.split(" ").firstOrNull { it.length >= 4 } ?: restLow
        val catMap = categories.associateBy { it.id }

        fun isOrderCompatibleCategory(catId: Long): Boolean {
            if (catMap.isEmpty()) return true
            val c = catMap[catId] ?: return true
            val p = c.parentCategoryId?.let { catMap[it] }
            val names = "${c.name} ${p?.name ?: ""}".lowercase()
            return names.contains("food") || names.contains("dinner") || names.contains("lunch") ||
                names.contains("breakfast") || names.contains("snack") || names.contains("tea") ||
                names.contains("coffee") || names.contains("grocer") || names.contains("home") ||
                names.contains("medical") || names.contains("personal") || names.contains("shop")
        }

        // Pass 1: Same calendar day + amount within ₹1.50 (prefer platform/restaurant/compatible category match)
        val sameDayCandidates = ledgerTxs.filter { tx ->
            tx.type == TxType.EXPENSE &&
                kotlin.math.abs(tx.amount - order.amount) <= 1.50 &&
                dayIndex(tx.dateMillis) == orderDayIdx
        }
        if (sameDayCandidates.isNotEmpty()) {
            val strong = sameDayCandidates.firstOrNull { tx ->
                val hay = "${tx.title} ${tx.note}".lowercase()
                hay.contains(platLow) ||
                    (restToken.length >= 4 && hay.contains(restToken)) ||
                    hay.contains("online order") ||
                    isOrderCompatibleCategory(tx.categoryId)
            }
            if (strong != null) return strong
            // Even if category is unrecognized, an exact/near-exact amount on the exact same day is likely the same spend
            return sameDayCandidates.first()
        }

        // Pass 2: ±1 calendar day (e.g. ordered late night, logged in Cashew after midnight)
        // Require amount within ₹1.50 AND either text match (platform/restaurant/online order) or compatible category
        val adjacentCandidates = ledgerTxs.filter { tx ->
            tx.type == TxType.EXPENSE &&
                kotlin.math.abs(tx.amount - order.amount) <= 1.50 &&
                kotlin.math.abs(dayIndex(tx.dateMillis) - orderDayIdx) == 1L
        }
        return adjacentCandidates.firstOrNull { tx ->
            val hay = "${tx.title} ${tx.note}".lowercase()
            hay.contains(platLow) ||
                (restToken.length >= 4 && hay.contains(restToken)) ||
                hay.contains("online order") ||
                (kotlin.math.abs(tx.dateMillis - order.dateMillis) <= 18L * 3_600_000L && isOrderCompatibleCategory(tx.categoryId))
        }
    }

    fun existsInLedger(
        order: VaultOrder,
        ledgerTxs: List<TransactionEntity>,
        categories: List<CategoryEntity> = emptyList()
    ): Boolean {
        return findMatchingLedgerTx(order, ledgerTxs, categories) != null
    }

    fun getSyncedOrderIds(context: Context): Set<String> {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_SYNCED_IDS, emptySet())
            ?.toSet() ?: emptySet()
    }

    fun markOrdersSynced(context: Context, ids: Collection<String>) {
        if (ids.isEmpty()) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val updated = (prefs.getStringSet(KEY_SYNCED_IDS, emptySet()) ?: emptySet()).toMutableSet()
        updated.addAll(ids)
        prefs.edit().putStringSet(KEY_SYNCED_IDS, updated).apply()
    }

    fun filterUnsynced(context: Context, orders: List<VaultOrder>): List<VaultOrder> {
        val synced = getSyncedOrderIds(context)
        return orders.filter { it.id !in synced }
    }

    fun loadOrders(context: Context): List<VaultOrder> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ORDERS, "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<VaultOrder>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    VaultOrder(
                        id = o.optString("id"),
                        platform = o.optString("platform"),
                        restaurant = o.optString("restaurant"),
                        amount = o.optDouble("amount", 0.0),
                        dateMillis = o.optLong("dateMillis", System.currentTimeMillis()),
                        itemsSummary = o.optString("itemsSummary"),
                        status = o.optString("status", "Delivered"),
                        district = o.optString("district", ""),
                        hasValidDate = o.optBoolean("hasValidDate", true)
                    )
                )
            }
            deduplicateOrders(list)
        }.getOrDefault(emptyList())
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
            val canonId = canonicalOrderId(o.id)
            val normalized = o.copy(id = canonId)
            val existing = byKey[canonId]
            if (existing == null) {
                byKey[canonId] = normalized
            } else {
                // Prefer Swiggy (Food) over mislabeled Swiggy Instamart, or prefer richer itemsSummary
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
        val arr = JSONArray()
        deduplicateOrders(orders).forEach { o ->
            arr.put(
                JSONObject().apply {
                    put("id", o.id)
                    put("platform", o.platform)
                    put("restaurant", o.restaurant)
                    put("amount", o.amount)
                    put("dateMillis", o.dateMillis)
                    put("itemsSummary", o.itemsSummary)
                    put("status", o.status)
                    put("district", o.district)
                    put("hasValidDate", o.hasValidDate)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ORDERS, arr.toString())
            .apply()
    }

    fun mergeOrders(context: Context, incoming: List<VaultOrder>): List<VaultOrder> {
        val merged = deduplicateOrders(loadOrders(context) + incoming)
        saveOrders(context, merged)
        return merged
    }

    fun clearOrders(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().remove(KEY_ORDERS).apply()
    }

    fun exportCsv(orders: List<VaultOrder>): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val sb = StringBuilder()
        sb.appendLine("Order ID,Platform,Date,District,Merchant/Restaurant,Amount,Status,Item Count,Items")
        orders.forEach { o ->
            val escMerch = o.restaurant.replace("\"", "\"\"")
            val itemsClean = o.itemsSummary.trim()
            val escItems = itemsClean.replace("\"", "\"\"")
            val itemCount = if (itemsClean.isBlank()) 0 else itemsClean.split(",").count { it.isNotBlank() }
            sb.appendLine("\"${o.id}\",\"${o.platform}\",\"${fmt.format(Date(o.dateMillis))}\",\"${inferDistrict(o)}\",\"$escMerch\",${o.amount},\"${o.status}\",$itemCount,\"$escItems\"")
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

    /**
     * Generic recursive JSON order extractor supporting Swiggy (Food + Instamart/Dash),
     * Zomato, Zepto, and Blinkit API responses.
     */
    fun extractOrdersFromJson(
        platform: VaultPlatform,
        rawJson: String,
        sourceUrl: String = ""
    ): List<VaultOrder> {
        val results = mutableListOf<VaultOrder>()
        val trimmed = rawJson.trim()
        if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) return emptyList()

        val urlHintInstamart = sourceUrl.contains("instamart", ignoreCase = true) ||
            sourceUrl.contains("order_type=DASH", ignoreCase = true) ||
            sourceUrl.contains("/dash/", ignoreCase = true)

        runCatching {
            val root: Any = if (trimmed.startsWith("{")) JSONObject(trimmed) else JSONArray(trimmed)
            walkJson(platform, root, urlHintInstamart, results)
        }
        return results.distinctBy { it.id }
    }

    private fun walkJson(
        platform: VaultPlatform,
        node: Any?,
        urlHintInstamart: Boolean,
        out: MutableList<VaultOrder>
    ) {
        when (node) {
            is JSONObject -> {
                parseCandidateOrder(platform, node, urlHintInstamart)?.let { out.add(it) }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = node.opt(k)
                    if (v is JSONObject || v is JSONArray) {
                        walkJson(platform, v, urlHintInstamart, out)
                    }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val v = node.opt(i)
                    if (v is JSONObject || v is JSONArray) {
                        walkJson(platform, v, urlHintInstamart, out)
                    }
                }
            }
        }
    }

    private fun parseCandidateOrder(
        platform: VaultPlatform,
        obj: JSONObject,
        urlHintInstamart: Boolean
    ): VaultOrder? {
        val id = firstNonBlank(
            obj.optString("order_id"),
            obj.optString("orderId"),
            obj.optString("order_job_id"),
            obj.optString("job_id"),
            obj.optString("orderNumber"),
            obj.optString("order_number"),
            obj.optString("orderCode"),
            obj.optString("code"),
            obj.optString("cart_id"),
            obj.optString("hashId"),
            if (obj.has("grandTotalAmount") || obj.has("placedTime") || obj.has("bill_total") || obj.has("dom_order_id")) {
                firstNonBlank(obj.optString("dom_order_id"), obj.optString("id"))
            } else ""
        )
        if (id.isBlank()) return null

        val paymentObj = obj.optJSONObject("payment_info")
            ?: obj.optJSONObject("paymentInfo")
            ?: obj.optJSONObject("bill_details")
            ?: obj.optJSONObject("order_payment_details")

        val zeptoPaiseAmt = obj.optDouble("grandTotalAmount", -1.0).let { raw ->
            if (raw > 0.0) {
                // Zepto APIs commonly return grandTotalAmount in paise (e.g., 45900 = ₹459.00)
                if (platform == VaultPlatform.ZEPTO && raw >= 1000.0 && raw % 1.0 == 0.0) raw / 100.0 else raw
            } else -1.0
        }

        val amount = firstPositiveDouble(
            obj.optDouble("order_total", -1.0),
            obj.optDouble("order_total_with_tip", -1.0),
            obj.optDouble("net_total", -1.0),
            obj.optDouble("grandTotal", -1.0),
            obj.optDouble("grand_total", -1.0),
            zeptoPaiseAmt,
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
        val explicitlyFood = orderTypeRaw == "regular" || orderTypeRaw == "food" ||
            (restNameRaw.isNotBlank() && !restNameRaw.contains("instamart", ignoreCase = true))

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

        val parsedMillis = parseTimestampOrNull(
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
        val hasValidDate = parsedMillis != null
        val dateMillis = parsedMillis ?: System.currentTimeMillis()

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
                    itObj.optDouble("sellingPrice", -1.0).let { p ->
                        if (platform == VaultPlatform.ZEPTO && p >= 1000.0 && p % 1.0 == 0.0) p / 100.0 else p
                    }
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
        val status = firstNonBlank(
            obj.optString("order_status"),
            obj.optString("status"),
            obj.optJSONObject("status")?.optString("statusMessage"),
            "Delivered"
        )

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
            id = "${platform.name}_$id",
            platform = platformLabel,
            restaurant = merchant,
            amount = amount,
            dateMillis = dateMillis,
            itemsSummary = itemsStr,
            status = status,
            district = district,
            hasValidDate = hasValidDate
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

    fun parseTimestampOrNull(vararg raw: Any?): Long? {
        for (v in raw) {
            if (v == null) continue
            when (v) {
                is Number -> {
                    val l = v.toLong()
                    if (l > 1_000_000_000_000L) return l
                    if (l > 1_000_000_000L) return l * 1000L
                }
                is String -> {
                    val s = v.trim().replace(Regex("\\s+"), " ")
                    if (s.isBlank() || s.equals("null", ignoreCase = true)) continue
                    // Reject standalone time-of-day strings like "11:05 pm" or "08:21 PM" without a calendar date
                    if (Regex("^\\d{1,2}:\\d{2}(?::\\d{2})?\\s*(?:AM|PM|am|pm)?$").matches(s)) continue
                    s.toLongOrNull()?.let { l ->
                        if (l > 1_000_000_000_000L) return l
                        if (l > 1_000_000_000L) return l * 1000L
                    }
                    val cleanedIso = s.replace(Regex("\\.\\d+(Z|[+-]\\d\\d:?\\d\\d)$"), "$1")
                    val formatsWithYear = listOf(
                        "yyyy-MM-dd HH:mm:ss",
                        "yyyy-MM-dd HH:mm",
                        "yyyy-MM-dd'T'HH:mm:ss'Z'",
                        "yyyy-MM-dd'T'HH:mm:ssXXX",
                        "yyyy-MM-dd'T'HH:mm:ss",
                        "yyyy-MM-dd",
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
                        "dd MMM ''yy",
                        "dd MMM yyyy",
                        "d MMM yyyy",
                        "MMM dd, yyyy",
                        "dd/MM/yyyy HH:mm",
                        "dd/MM/yyyy"
                    )
                    for (pattern in formatsWithYear) {
                        val candidate = if (pattern.contains("'T'")) cleanedIso else s
                        val parsed = runCatching {
                            val sdf = SimpleDateFormat(pattern, Locale.US)
                            if (pattern.endsWith("'Z'")) sdf.timeZone = TimeZone.getTimeZone("UTC")
                            sdf.parse(candidate)
                        }.getOrNull()
                        if (parsed != null) return parsed.time
                    }
                    // Handle yearless formats like "02 Dec, 09:58 PM" or "15 Nov, 10:30 AM"
                    val currentYear = Calendar.getInstance().get(Calendar.YEAR)
                    val yearlessFormats = listOf(
                        "dd MMM, hh:mm a yyyy",
                        "d MMM, h:mm a yyyy",
                        "dd MMM hh:mm a yyyy",
                        "MMM dd, hh:mm a yyyy",
                        "dd MMM yyyy"
                    )
                    for (pattern in yearlessFormats) {
                        val parsed = runCatching {
                            SimpleDateFormat(pattern, Locale.US).parse("$s $currentYear")
                        }.getOrNull()
                        if (parsed != null) {
                            val cal = Calendar.getInstance().apply { time = parsed }
                            if (cal.timeInMillis > System.currentTimeMillis() + 86_400_000L) {
                                cal.add(Calendar.YEAR, -1)
                            }
                            return cal.timeInMillis
                        }
                    }
                }
            }
        }
        return null
    }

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
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean("sync_smart_category", true)
    }

    fun setSmartCategoryEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean("sync_smart_category", enabled).apply()
    }

    /**
     * Maps an OrderVault order to the user's actual LedgeKit category & subcategory hierarchy:
     * - Zepto / Blinkit / Swiggy Instamart -> Home & Groceries (or Medical / Personal Care if matched)
     * - Tea / Coffee / Teabon -> Tea & Coffee
     * - Sweets / Ice cream / Bakery / Juice / Milkshake -> Snacks
     * - Zomato / Swiggy Food -> Food > Breakfast (5-11), Lunch (11-16), Dinner (18-5), or Snacks (16-18)
     */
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

        // 1. Quick-commerce platforms (Zepto, Blinkit, Swiggy Instamart):
        // Never use platform name as category — classify by actual items first, then fall back to Groceries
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

        // 2. Tea & Coffee
        if (hay.contains("teabon") || hay.contains("chai") || hay.contains("coffee") ||
            Regex("\\btea\\b").containsMatchIn(hay)
        ) {
            findByName("Tea & Coffee", "Coffee", "Tea")?.let { return it }
        }

        // 3. Sweets, Ice Cream, Bakery, Juices, Milkshakes -> Snacks
        if (hay.contains("sweet") || hay.contains("mithai") || hay.contains("anandhaas") ||
            hay.contains("ice cream") || hay.contains("baskin") || hay.contains("ibaco") ||
            hay.contains("kulfi") || hay.contains("waffle") || hay.contains("cake") ||
            hay.contains("pastry") || hay.contains("brownie") || hay.contains("milkshake") ||
            hay.contains("frozen bottle") || hay.contains("juice") || hay.contains("katli")
        ) {
            findByName("Snacks")?.let { return it }
        }

        // 4. Food orders -> match user's Food subcategory (Breakfast / Lunch / Dinner) by order hour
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

    fun buildCleanLedgerTitle(
        order: VaultOrder,
        resolvedCategoryName: String?,
        formattedCategoryPath: String? = null
    ): String {
        val dist = inferDistrict(order).takeIf { it != "Other / Unspecified" }
        val base = formattedCategoryPath?.takeIf { it.isNotBlank() }
            ?: resolvedCategoryName?.takeIf { it.isNotBlank() }
            ?: "Food"
        return if (dist != null) "$base - $dist" else base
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
        val t = tx.title.trim()
        val n = tx.note.trim()
        val suffixes = listOf(
            "(Zomato)",
            "(Swiggy)",
            "(Swiggy Instamart)",
            "(Instamart)",
            "(Zepto)",
            "(Blinkit)"
        )
        if (suffixes.any { t.endsWith(it, ignoreCase = true) }) return true
        val notePrefixes = listOf(
            "Zomato |",
            "Swiggy |",
            "Swiggy Instamart |",
            "Instamart |",
            "Zepto |",
            "Blinkit |"
        )
        return notePrefixes.any { n.startsWith(it, ignoreCase = true) } && n.contains("Items:", ignoreCase = true)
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
                    !seg.startsWith("Arrived in", ignoreCase = true)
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
