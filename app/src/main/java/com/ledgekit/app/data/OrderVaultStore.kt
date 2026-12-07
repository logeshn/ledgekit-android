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
    val district: String = ""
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

    fun existsInLedger(order: VaultOrder, ledgerTxs: List<TransactionEntity>): Boolean {
        val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val orderDay = dayFmt.format(Date(order.dateMillis))
        val orderAmtRounded = kotlin.math.round(order.amount).toLong()
        return ledgerTxs.any { tx ->
            tx.type == TxType.EXPENSE &&
                kotlin.math.round(tx.amount).toLong() == orderAmtRounded &&
                dayFmt.format(Date(tx.dateMillis)) == orderDay
        }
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
                        district = o.optString("district", "")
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
        sb.appendLine("Order ID,Platform,Date,District,Merchant/Restaurant,Amount,Status,Items")
        orders.forEach { o ->
            val escMerch = o.restaurant.replace("\"", "\"\"")
            val escItems = o.itemsSummary.replace("\"", "\"\"")
            sb.appendLine("\"${o.id}\",\"${o.platform}\",\"${fmt.format(Date(o.dateMillis))}\",\"${inferDistrict(o)}\",\"$escMerch\",${o.amount},\"${o.status}\",\"$escItems\"")
        }
        return sb.toString()
    }

    fun exportJson(orders: List<VaultOrder>): String {
        val arr = JSONArray()
        orders.forEach { o ->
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

        val dateMillis = parseTimestamp(
            obj.opt("ordered_time_in_seconds"),
            obj.opt("order_time"),
            obj.opt("orderDateTime"),
            obj.opt("placedTime"),
            obj.opt("deliveredTime"),
            obj.opt("order_date"),
            obj.opt("created_at"),
            obj.opt("createdAt"),
            obj.opt("orderDate"),
            obj.opt("placed_at"),
            obj.opt("timestamp")
        )

        val itemsList = mutableListOf<String>()
        val itemsArr = obj.optJSONArray("order_items")
            ?: obj.optJSONArray("items")
            ?: obj.optJSONArray("cart_items")
            ?: obj.optJSONArray("dishList")
            ?: obj.optJSONArray("products")
        if (itemsArr != null) {
            for (i in 0 until itemsArr.length()) {
                val itObj = itemsArr.optJSONObject(i) ?: continue
                val name = firstNonBlank(
                    itObj.optString("name"),
                    itObj.optString("display_name"),
                    itObj.optString("product_name"),
                    itObj.optString("title"),
                    itObj.optString("item_name"),
                    itObj.optString("productName")
                )
                val qty = itObj.optInt("quantity", itObj.optInt("qty", 1)).coerceAtLeast(1)
                if (name.isNotBlank()) itemsList.add("$name x$qty")
            }
        }
        val itemsStr = if (itemsList.isNotEmpty()) {
            itemsList.joinToString(", ")
        } else {
            firstNonBlank(obj.optString("dishString"), obj.optString("items_summary"))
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
            district = district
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

    private fun parseTimestamp(vararg raw: Any?): Long {
        for (v in raw) {
            if (v == null) continue
            when (v) {
                is Number -> {
                    val l = v.toLong()
                    if (l > 1_000_000_000_000L) return l
                    if (l > 1_000_000_000L) return l * 1000L
                }
                is String -> {
                    val s = v.trim()
                    if (s.isBlank() || s == "null") continue
                    s.toLongOrNull()?.let { l ->
                        if (l > 1_000_000_000_000L) return l
                        if (l > 1_000_000_000L) return l * 1000L
                    }
                    val formats = listOf(
                        "yyyy-MM-dd HH:mm:ss",
                        "yyyy-MM-dd'T'HH:mm:ss",
                        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                        "MMMM dd, yyyy 'at' hh:mm a",
                        "MMMM d, yyyy 'at' h:mm a",
                        "MMM dd, yyyy 'at' hh:mm a",
                        "MMM dd, yyyy hh:mm a",
                        "dd MMM yyyy, hh:mm a"
                    )
                    for (pattern in formats) {
                        runCatching {
                            val d = SimpleDateFormat(pattern, Locale.US).parse(s)
                            if (d != null) return d.time
                        }
                    }
                }
            }
        }
        return System.currentTimeMillis()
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
}
