package com.ledgekit.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

enum class VaultPlatform(val label: String, val ordersUrl: String, val accentHex: Long) {
    ZOMATO("Zomato", "https://www.zomato.com/users/orders", 0xFFE23744),
    SWIGGY("Swiggy", "https://www.swiggy.com/my-account/orders", 0xFFFC8019),
    ZEPTO("Zepto", "https://www.zeptonow.com/account/orders", 0xFF8B5CF6),
    BLINKIT("Blinkit", "https://blinkit.com/account/orders", 0xFFF8CB46)
}

data class VaultOrder(
    val id: String,
    val platform: String,
    val restaurant: String,
    val amount: Double,
    val dateMillis: Long,
    val itemsSummary: String,
    val status: String = "Delivered"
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
                        status = o.optString("status", "Delivered")
                    )
                )
            }
            list.sortedByDescending { it.dateMillis }
        }.getOrDefault(emptyList())
    }

    fun saveOrders(context: Context, orders: List<VaultOrder>) {
        val arr = JSONArray()
        orders.distinctBy { it.id }.sortedByDescending { it.dateMillis }.forEach { o ->
            arr.put(
                JSONObject().apply {
                    put("id", o.id)
                    put("platform", o.platform)
                    put("restaurant", o.restaurant)
                    put("amount", o.amount)
                    put("dateMillis", o.dateMillis)
                    put("itemsSummary", o.itemsSummary)
                    put("status", o.status)
                }
            )
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ORDERS, arr.toString())
            .apply()
    }

    fun mergeOrders(context: Context, incoming: List<VaultOrder>): List<VaultOrder> {
        val existing = loadOrders(context).associateBy { it.id }.toMutableMap()
        incoming.forEach { existing[it.id] = it }
        val merged = existing.values.sortedByDescending { it.dateMillis }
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
        sb.appendLine("Order ID,Platform,Date,Merchant/Restaurant,Amount,Status,Items")
        orders.forEach { o ->
            val escMerch = o.restaurant.replace("\"", "\"\"")
            val escItems = o.itemsSummary.replace("\"", "\"\"")
            sb.appendLine("\"${o.id}\",\"${o.platform}\",\"${fmt.format(Date(o.dateMillis))}\",\"$escMerch\",${o.amount},\"${o.status}\",\"$escItems\"")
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
                }
            )
        }
        return arr.toString(2)
    }

    /**
     * Generic recursive JSON order extractor supporting Swiggy, Zomato, Zepto, and Blinkit API responses.
     */
    fun extractOrdersFromJson(platform: VaultPlatform, rawJson: String): List<VaultOrder> {
        val results = mutableListOf<VaultOrder>()
        val trimmed = rawJson.trim()
        if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) return emptyList()

        runCatching {
            val root: Any = if (trimmed.startsWith("{")) JSONObject(trimmed) else JSONArray(trimmed)
            walkJson(platform, root, results)
        }
        return results.distinctBy { it.id }
    }

    private fun walkJson(platform: VaultPlatform, node: Any?, out: MutableList<VaultOrder>) {
        when (node) {
            is JSONObject -> {
                parseCandidateOrder(platform, node)?.let { out.add(it) }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = node.opt(k)
                    if (v is JSONObject || v is JSONArray) {
                        walkJson(platform, v, out)
                    }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val v = node.opt(i)
                    if (v is JSONObject || v is JSONArray) {
                        walkJson(platform, v, out)
                    }
                }
            }
        }
    }

    private fun parseCandidateOrder(platform: VaultPlatform, obj: JSONObject): VaultOrder? {
        val id = firstNonBlank(
            obj.optString("order_id"),
            obj.optString("orderId"),
            obj.optString("orderNumber"),
            obj.optString("order_number"),
            obj.optString("hashId")
        )
        if (id.isBlank()) return null

        val amount = firstPositiveDouble(
            obj.optDouble("order_total", -1.0),
            obj.optDouble("net_total", -1.0),
            obj.optDouble("grandTotal", -1.0),
            obj.optDouble("grand_total", -1.0),
            obj.optDouble("totalAmount", -1.0),
            obj.optDouble("total_amount", -1.0),
            obj.optDouble("payable_amount", -1.0),
            parseMoneyString(obj.optString("totalCost")),
            parseMoneyString(obj.optString("displayTotal"))
        )
        if (amount <= 0.0) return null

        val merchant = firstNonBlank(
            obj.optString("restaurant_name"),
            obj.optString("restaurantName"),
            obj.optJSONObject("resInfo")?.optString("name"),
            obj.optJSONObject("restaurant")?.optString("name"),
            obj.optString("store_name"),
            obj.optString("storeName"),
            platform.label
        )

        val dateMillis = parseTimestamp(
            obj.opt("order_time"),
            obj.opt("created_at"),
            obj.opt("createdAt"),
            obj.opt("orderDate"),
            obj.opt("placed_at")
        )

        val itemsList = mutableListOf<String>()
        val itemsArr = obj.optJSONArray("order_items")
            ?: obj.optJSONArray("items")
            ?: obj.optJSONArray("dishList")
            ?: obj.optJSONArray("products")
        if (itemsArr != null) {
            for (i in 0 until itemsArr.length()) {
                val itObj = itemsArr.optJSONObject(i) ?: continue
                val name = firstNonBlank(
                    itObj.optString("name"),
                    itObj.optString("title"),
                    itObj.optString("item_name"),
                    itObj.optString("productName")
                )
                val qty = itObj.optInt("quantity", itObj.optInt("qty", 1)).coerceAtLeast(1)
                if (name.isNotBlank()) itemsList.add("$name x$qty")
            }
        }
        val itemsStr = if (itemsList.isNotEmpty()) itemsList.joinToString(", ") else obj.optString("dishString", "")
        val status = firstNonBlank(
            obj.optString("order_status"),
            obj.optString("status"),
            "Delivered"
        )

        return VaultOrder(
            id = "${platform.name}_$id",
            platform = platform.label,
            restaurant = merchant,
            amount = amount,
            dateMillis = dateMillis,
            itemsSummary = itemsStr,
            status = status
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
}
