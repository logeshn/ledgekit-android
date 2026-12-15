package com.ledgekit.app.ui.screens

import com.ledgekit.app.data.Money

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import java.io.File
import java.io.FileOutputStream
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.OrderVaultStore
import com.ledgekit.app.data.VaultOrder
import com.ledgekit.app.data.VaultPlatform
import com.ledgekit.app.ui.components.formatCompactINR
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.components.formatDateWithYear
import com.ledgekit.app.data.DateTimeFormatters
import java.time.Instant
import java.time.ZoneId
import java.util.*
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt


internal enum class VaultInsightTab(val label: String) {
    OVERVIEW("Yearly & Platforms"),
    DISTRICTS("Districts"),
    SHOPS("Shops"),
    ITEMS("Items Tree"),
    PRICES("Price Inflation"),
    WRAPPED("Wrapped")
}

internal data class DishPricePoint(
    val dateMillis: Long,
    val unitPrice: Double,
    val qty: Int
)

internal data class DishInflationStat(
    val key: String,
    val dishName: String,
    val shopName: String,
    val firstPrice: Double,
    val latestPrice: Double,
    val firstDateMillis: Long,
    val latestDateMillis: Long,
    val pctChange: Double,
    val deltaRupees: Double,
    val points: List<DishPricePoint>
)

internal val ITEM_WITH_PRICE_REGEX = Regex(
    """^(.+?)(?:\s*[xX×]\s*(\d+))?\s*\(\s*(?:₹|Rs\.?|INR)\s*([\d,]+(?:\.\d+)?)\s*\)\s*$"""
)


internal data class YearlyBucket(
    val year: Int,
    val count: Int,
    val total: Double,
    val avg: Double
)

internal data class DistrictStat(
    val name: String,
    val orders: List<VaultOrder>,
    val total: Double,
    val topShop: String
)

internal data class ShopStat(
    val name: String,
    val platforms: Set<String>,
    val district: String,
    val orders: List<VaultOrder>,
    val total: Double
)

internal data class DishSubItemStat(
    val id: String,
    val name: String,
    val qty: Int,
    val estimatedSpend: Double,
    val orders: List<VaultOrder>
)

internal data class DishGroupStat(
    val id: String,
    val groupName: String,
    val emoji: String,
    val accent: Color,
    val totalQty: Int,
    val estimatedSpend: Double,
    val orders: List<VaultOrder>,
    val subItems: List<DishSubItemStat>
)

// ==================== ITEM & SHOP NORMALIZATION ====================

internal val TRAILING_QTY_PRICE_REGEX = Regex(
    """^(.+?)\s*[xX×]\s*(\d+)\s*\(\s*(?:₹|Rs\.?|INR)[^)]*\)\s*$"""
)
internal val TRAILING_PRICE_ONLY_REGEX = Regex(
    """\s*\(\s*(?:₹|Rs\.?|INR)[^)]*\)\s*$"""
)
internal val TRAILING_QTY_REGEX = Regex("""^(.+?)\s+[xX×]\s*(\d+)$""")
internal val LEADING_QTY_REGEX = Regex("""^(\d+)\s*[xX×]\s+(.+)$""")
internal val BARE_TIME_REGEX = Regex("""^\d{1,2}:\d{2}\s*(?:am|pm)?$""", RegexOption.IGNORE_CASE)

internal val BRACKETED_PORTION_REGEX = Regex(
    """\s*[\[(]\s*(?:serves?\s*\d+|[\d./]+\s*(?:ml|l|g|gm|gms|grms|grams?|kg|kgs|pc|pcs|pieces?|nos?|stick|sticks?|pack|packs?|bowl|cup|cups?|bottle|can|glass|slice|slices?)|regular|medium|large|mini|small|quarter|half|full|single|double|boneless\s*-\s*\d+\s*pcs?)\s*[\])]""",
    RegexOption.IGNORE_CASE
)
internal val TRAILING_DASH_WEIGHT_REGEX = Regex(
    """\s*[-–]\s*[\d./]+\s*(?:ml|g|gm|gms|grms|grams?|kg|pcs?|pieces?)\s*$""",
    RegexOption.IGNORE_CASE
)
internal val TRAILING_SPACE_WEIGHT_REGEX = Regex(
    """\s+[\d./]+\s*(?:ml|gm|gms|grms|grams?|kg|pcs?|pieces?|nos?)\b\s*$""",
    RegexOption.IGNORE_CASE
)
internal val TRAILING_SIZE_WORD_REGEX = Regex(
    """\s+(?:regular|medium|mini|quarter|half|full)\s*$""",
    RegexOption.IGNORE_CASE
)

internal val DISH_SPELLING_RULES: List<Pair<Regex, String>> = listOf(
    Regex("""\b(?:biriyani|briyani|biryaani|biriyanis|biriya)\b""") to "biryani",
    Regex("""\b(?:parota|parotta|paratha|porotta)\b""") to "parotta",
    Regex("""\bkhothu\b""") to "kothu",
    Regex("""\bdosai\b""") to "dosa",
    Regex("""\b(?:chappathi|chappati|chapathi)\b""") to "chapati",
    Regex("""\bchilly\b""") to "chilli",
    Regex("""\blolly\s*pop\b""") to "lollipop",
    Regex("""\b(?:pop\s*corn|popcron)\b""") to "popcorn",
    Regex("""\bkathli\b""") to "katli",
    Regex("""\bboild\b""") to "boiled",
    Regex("""\btiffen\b""") to "tiffin",
    Regex("""\bsukka\b""") to "chukka",
    Regex("""\bcinthamani\b""") to "chinthamani",
    Regex("""\bavacado\b""") to "avocado",
    Regex("""\btandoor\b""") to "tandoori",
    Regex("""\bnoodlles\b""") to "noodles",
    Regex("""\btometo\b""") to "tomato",
    Regex("""\bbuttter\b""") to "butter",
    Regex("""\bkushka\b""") to "kuska",
    Regex("""\bputting cake\b""") to "pudding cake"
)

internal val DISH_CANONICAL_ALIASES: Map<String, String> = mapOf(
    "empty biryani" to "plain biryani",
    "plain biryani" to "plain biryani",
    "kuska" to "plain biryani",
    "empty chicken biryani" to "chicken empty biryani",
    "chicken empty biryani" to "chicken empty biryani",
    "65 biryani" to "chicken 65 biryani",
    "chicken 65 boneless" to "boneless chicken 65",
    "chicken boneless 65" to "boneless chicken 65",
    "chicken 65 (boneless)" to "boneless chicken 65",
    "boneless chicken 65" to "boneless chicken 65",
    "plate shawarma" to "shawarma plate",
    "shawarma plate" to "shawarma plate",
    "chicken chilli boneless" to "chilli chicken boneless"
)

internal val JUNK_DISH_EXACT = setOf(
    "food tab", "selected", "instamart tab", "food", "instamart", "swiggy", "zomato"
)

internal fun isJunkDishSegment(raw: String): Boolean {
    val l = raw.trim().lowercase(Locale.US)
    if (l.length <= 1) return true
    if (l in JUNK_DISH_EXACT) return true
    if (l.startsWith("arrived in ") || l.startsWith("delivered in ")) return true
    if (l.contains("double tap to select") || l.contains("double tap to open")) return true
    if (BARE_TIME_REGEX.matches(l)) return true
    return false
}

internal fun toCleanTitleCase(lower: String): String {
    return lower.split(" ")
        .filter { it.isNotBlank() }
        .joinToString(" ") { word ->
            when (word) {
                "kfc", "bbq", "peri" -> if (word == "peri") "Peri" else word.uppercase(Locale.US)
                else -> word.replaceFirstChar { ch ->
                    if (ch.isLowerCase()) ch.titlecase(Locale.US) else ch.toString()
                }
            }
        }
}

internal fun normalizeDishName(raw: String): String {
    var s = raw.trim()
    s = TRAILING_PRICE_ONLY_REGEX.replace(s, "")
    s = BRACKETED_PORTION_REGEX.replace(s, "")
    s = TRAILING_DASH_WEIGHT_REGEX.replace(s, "")
    s = TRAILING_SPACE_WEIGHT_REGEX.replace(s, "")
    s = TRAILING_SIZE_WORD_REGEX.replace(s, "")
    s = s.replace("'", "")
        .replace("’", "")
        .replace("\"", "")
        .replace("`", "")
        .replace(Regex("""\s*[-–|]+\s*$"""), "")
        .replace(Regex("""\s+"""), " ")
        .trim()
    if (s.isBlank()) return ""

    var low = s.lowercase(Locale.US)
    for ((pattern, replacement) in DISH_SPELLING_RULES) {
        low = pattern.replace(low, replacement)
    }
    low = low.replace(Regex("""\s+"""), " ").trim()
    low = DISH_CANONICAL_ALIASES[low] ?: low
    return toCleanTitleCase(low)
}

internal fun normalizeShopKey(rawShop: String): String {
    var low = rawShop.trim().lowercase(Locale.US)
    if (low.isBlank()) return ""
    low = low.replace(Regex("""\b(?:biriyani|briyani|biryaani)\b"""), "biryani")
    low = low.replace(Regex("""\bparota\b"""), "parotta")
    low = low.replace(Regex("""['’"&\-,.()]+"""), " ")
    return low.replace(Regex("""\s+"""), " ").trim()
}

internal fun hasWholeWord(text: String, words: List<String>): Boolean =
    words.any { w -> Regex("""\b${Regex.escape(w)}\b""").containsMatchIn(text) }

internal fun classifyDishGroup(itemName: String): Triple<String, String, Color> {
    val l = itemName.lowercase(Locale.US)

    return when {
        // 1. Biryani & Mandhi (includes Karur/Kongu kuska/kushka & mandhi)
        listOf("biryani", "biriyani", "briyani", "kuska", "kushka", "mandhi", "kabsa").any { l.contains(it) } ||
            hasWholeWord(l, listOf("mandi")) ->
            Triple("Biryani & Mandhi", "🍛", Color(0xFFF59E0B))

        // 2. Drinks & Shakes (whole-word for short tokens so "classic" != "lassi" and "tea cake" != "tea")
        !l.contains("tea cake") && (
            listOf(
                "juice", "milkshake", "thickshake", "smoothie", "smoodie", "coffee",
                "cappuccino", "latte", "espresso", "sulaimani", "falooda", "mojito",
                "lemonade", "cooler", "badam milk", "rose milk", "jigarthanda",
                "nannari", "sarbath", "buttermilk", "neer mor", "elaneer", "tender coconut"
            ).any { l.contains(it) } ||
                hasWholeWord(l, listOf("shake", "soda", "tea", "chai", "coke", "pepsi", "sprite", "7up", "fanta", "limca", "lassi", "lime", "water"))
            ) ->
            Triple("Drinks & Shakes", "🥤", Color(0xFF38BDF8))

        // 3. Sweets & Desserts (Karur bakeries/ice cream chains + traditional sweets)
        listOf(
            "kulfi", "ice cream", "ibaco", "cornetto", "sundae", "gelato", "katli", "kathli",
            "cake", "pastry", "brownie", "tiramisu", "kunafa", "tres leches", "cheesecake",
            "churro", "waffle", "pancake", "donut", "doughnut", "mousse", "pudding",
            "cupcake", "muffin", "halwa", "jamun", "rasgulla", "rasmalai", "payasam",
            "palkova", "mysore pak", "laddu", "ladoo", "jangiri", "jalebi", "badusha",
            "barfi", "burfi", "peda", "soan papdi", "sweet", "dessert",
            "kaju biscuit", "cookie", "mango duet"
        ).any { l.contains(it) } ->
            Triple("Sweets & Desserts", "🍨", Color(0xFFA855F7))

        // 4. Fried Chicken & Buckets (KFC, Meat & Eat, Al Habibi, Mingles, Popcorn, Wings, Strips, Nuggets)
        listOf("burger", "atho", "shawarma", "parotta").none { l.contains(it) } &&
            listOf(
                "mingles", "bucket", "popcorn", "fried chicken", "crispy chicken", "broasted",
                "nuggets", "wings", "strips", "chicken pops", "crave box", "kfc",
                "hot & crispy", "hot and crispy", "chicken tenders", "poppers", "drumstick", "chizza"
            ).any { l.contains(it) } ->
            Triple("Fried Chicken & Buckets", "🍗", Color(0xFFEF4444))

        // 5. Shawarma & Rolls (Zwarma, Arabic/Peri Peri Shawarma, Kathi/Wraps)
        listOf("shawarma", "zwarma", "kathi", "frankie", "wrap").any { l.contains(it) } ||
            hasWholeWord(l, listOf("roll", "rolls")) ->
            Triple("Shawarma & Rolls", "🌯", Color(0xFFEC4899))

        // 6. Rice, Noodles & Breads (checked before Snacks/Starters so Bun Parotta, Tandoori Roti, Egg Fried Rice land here)
        listOf(
            "fried rice", "noodles", "hakka", "chowmein", "parotta", "parota", "veechu",
            "kothu", "nasi goreng", "atho", "bejo", "mohinga", "pasta", "maggi",
            "naan", "roti", "chapati", "pulka", "phulka", "kulcha", "rumali",
            "white rice", "schezwan rice", "paneer rice", "chicken rice", "egg rice"
        ).any { l.contains(it) } ->
            Triple("Rice, Noodles & Breads", "🍜", Color(0xFF0EA5E9))

        // 7. Burgers, Pizza & Snacks (Karur chaat, bakery snacks, burgers, pizza, momos)
        listOf(
            "burger", "zinger", "sandwich", "fries", "french fries", "pizza", "garlic bread",
            "calzone", "pav bhaji", "pani puri", "bhel", "chaat", "samosa", "puff",
            "pakoda", "pakora", "bajji", "bonda", "murukku", "mixture", "boondhi",
            "bun butter", "milk bread", "momos", "momo", "cutlet", "vada pav", "dabeli",
            "nachos", "taco"
        ).any { l.contains(it) } ||
            hasWholeWord(l, listOf("bun", "sub", "chat")) ->
            Triple("Burgers, Pizza & Snacks", "🍔", Color(0xFFEAB308))

        // 8. South Indian & Tiffin (checked before Starters so Egg Dosa, Egg Paniyaram, Meals & Satti Soru land here)
        listOf(
            "dosa", "roast", "idli", "idly", "pongal", "vada", "vadai", "uttapam", "uthappam",
            "meals", "thali", "virunthu", "curd rice", "ghee rice", "sambar rice", "lemon rice",
            "tamarind rice", "tomato rice", "arisi paruppu", "pazhayasoru", "pulao", "pulav",
            "khichdi", "poori", "puri", "tiffin", "sambar", "chutney", "upma", "kichadi",
            "appam", "idiyappam", "puttu", "sevai", "adai", "pesarattu", "paniyaram",
            "rasam", "rava", "satti soru"
        ).any { l.contains(it) } ||
            hasWholeWord(l, listOf("meal")) ->
            Triple("South Indian & Tiffin", "🥞", Color(0xFF10B981))

        // 9. Starters, Grill & Curries (ALL non-veg, veg & egg starters + Kongu/Chettinad dry, grill/tandoori/BBQ & curries)
        listOf(
            "chicken", "mutton", "fish", "prawn", "prawns", "crab", "squid", "nattu kozhi",
            "katla", "paarai", "65", "lollipop", "varuval", "chukka", "sukka", "pepper fry",
            "pallipalayam", "chinthamani", "monica", "dragon", "manchurian", "uppu kari",
            "kola urundai", "kudal", "brain", "nalli", "pichipotta", "japan chicken",
            "dynamite", "karuvadu", "boneless", "leg piece",
            "grilled", "grill", "tandoori", "alfaham", "al faham", "shawai", "bbq", "barbeque",
            "tikka", "kebab", "kabab", "tangdi", "kalmi", "seekh",
            "paneer", "gobi", "mushroom", "baby corn", "cauliflower", "kalan", "masala kadalai",
            "egg", "muttai", "omelette", "omlette", "kalaki", "kalakki", "half boil", "full boil",
            "gravy", "masala", "chettinad", "kadai", "kurma", "salna", "kosha",
            "dal", "chana", "rajma", "paya", "soup"
        ).any { l.contains(it) } ->
            Triple("Starters, Grill & Curries", "🔥", Color(0xFFF97316))

        else ->
            Triple("Other Items", "🍽️", Color(0xFF6366F1))
    }
}

internal fun parseOrderItems(order: VaultOrder): List<Pair<String, Int>> {
    val raw = order.itemsSummary.trim()
    if (raw.isBlank()) return emptyList()
    return raw.split(",").mapNotNull { seg ->
        val t = seg.trim()
        if (t.isBlank() || isJunkDishSegment(t)) return@mapNotNull null
        // Extract quantity from "Item x1 (₹299.05)", "Item x2", or "2x Item"
        val qtyPrice = TRAILING_QTY_PRICE_REGEX.find(t)
        val trailingQty = if (qtyPrice == null) TRAILING_QTY_REGEX.find(t) else null
        val leadingQty = if (qtyPrice == null && trailingQty == null) LEADING_QTY_REGEX.find(t) else null

        val (rawName, qty) = when {
            qtyPrice != null -> qtyPrice.groupValues[1].trim() to (qtyPrice.groupValues[2].toIntOrNull() ?: 1)
            trailingQty != null -> trailingQty.groupValues[1].trim() to (trailingQty.groupValues[2].toIntOrNull() ?: 1)
            leadingQty != null -> leadingQty.groupValues[2].trim() to (leadingQty.groupValues[1].toIntOrNull() ?: 1)
            else -> t to 1
        }
        if (isJunkDishSegment(rawName)) return@mapNotNull null
        val normalized = normalizeDishName(rawName)
        if (normalized.isBlank() || isJunkDishSegment(normalized)) return@mapNotNull null
        normalized to qty.coerceAtLeast(1)
    }
}

internal fun buildYearlyStats(orders: List<VaultOrder>): List<YearlyBucket> {
    if (orders.isEmpty()) return emptyList()
    return orders.groupBy { o ->
        Instant.ofEpochMilli(o.dateMillis).atZone(ZoneId.systemDefault()).year
    }.filterKeys { it >= 2015 }
        .map { (yr, list) ->
            val tot = Money.fromPaise(list.sumOf { Money.toPaise(it.amount) })
            YearlyBucket(yr, list.size, tot, tot / list.size.coerceAtLeast(1))
        }.sortedByDescending { it.year }
}

internal fun csvEscape(value: String): String {
    val needsQuotes = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
    return if (needsQuotes) "\"${value.replace("\"", "\"\"")}\"" else value
}

internal fun buildItemsTreeCsv(groups: List<DishGroupStat>): String {
    val grand = Money.fromPaise(groups.sumOf { Money.toPaise(it.estimatedSpend) }).coerceAtLeast(1.0)
    val sb = StringBuilder()
    sb.appendLine("Dish Group,Item Name,Quantity Ordered,Orders Count,Estimated Spend (INR),Group Share %,Overall Share %,Yearly Breakdown")
    groups.forEach { grp ->
        val grpSpend = grp.estimatedSpend.coerceAtLeast(1.0)
        if (grp.subItems.isEmpty()) {
            val overallPct = (grp.estimatedSpend / grand) * 100.0
            val yearly = buildYearlyStats(grp.orders).joinToString(" | ") { b ->
                "${b.year}: ${b.count} orders (${String.format(Locale.US, "%.2f", b.total)})"
            }
            sb.appendLine(
                listOf(
                    csvEscape(grp.groupName),
                    csvEscape("(Uncategorized)"),
                    grp.totalQty.toString(),
                    grp.orders.size.toString(),
                    String.format(Locale.US, "%.2f", grp.estimatedSpend),
                    "100.0",
                    String.format(Locale.US, "%.1f", overallPct),
                    csvEscape(yearly)
                ).joinToString(",")
            )
        } else {
            grp.subItems.forEach { sub ->
                val grpPct = (sub.estimatedSpend / grpSpend) * 100.0
                val overallPct = (sub.estimatedSpend / grand) * 100.0
                val yearly = buildYearlyStats(sub.orders).joinToString(" | ") { b ->
                    "${b.year}: ${b.count} orders (${String.format(Locale.US, "%.2f", b.total)})"
                }
                sb.appendLine(
                    listOf(
                        csvEscape(grp.groupName),
                        csvEscape(sub.name),
                        sub.qty.toString(),
                        sub.orders.size.toString(),
                        String.format(Locale.US, "%.2f", sub.estimatedSpend),
                        String.format(Locale.US, "%.1f", grpPct),
                        String.format(Locale.US, "%.1f", overallPct),
                        csvEscape(yearly)
                    ).joinToString(",")
                )
            }
        }
    }
    return sb.toString()
}

internal fun buildItemsTreeJson(groups: List<DishGroupStat>): String {
    val totalEst = Money.fromPaise(groups.sumOf { Money.toPaise(it.estimatedSpend) })
    val grand = totalEst.coerceAtLeast(1.0)
    val root = JSONObject()
    root.put("exportedAt", DateTimeFormatters.formatIsoLocal(System.currentTimeMillis()))
    root.put("totalGroups", groups.size)
    root.put("totalEstimatedSpend", totalEst)

    val groupsArr = JSONArray()
    groups.forEach { grp ->
        val grpSpend = grp.estimatedSpend.coerceAtLeast(1.0)
        val gObj = JSONObject()
        gObj.put("groupName", grp.groupName)
        gObj.put("totalQty", grp.totalQty)
        gObj.put("orderCount", grp.orders.size)
        gObj.put("estimatedSpend", String.format(Locale.US, "%.2f", grp.estimatedSpend).toDouble())
        gObj.put("overallSharePct", String.format(Locale.US, "%.1f", (grp.estimatedSpend / grand) * 100.0).toDouble())

        val subsArr = JSONArray()
        grp.subItems.forEach { sub ->
            val sObj = JSONObject()
            sObj.put("name", sub.name)
            sObj.put("qty", sub.qty)
            sObj.put("orderCount", sub.orders.size)
            sObj.put("estimatedSpend", String.format(Locale.US, "%.2f", sub.estimatedSpend).toDouble())
            sObj.put("groupSharePct", String.format(Locale.US, "%.1f", (sub.estimatedSpend / grpSpend) * 100.0).toDouble())
            val yArr = JSONArray()
            buildYearlyStats(sub.orders).forEach { b ->
                val yObj = JSONObject()
                yObj.put("year", b.year)
                yObj.put("orders", b.count)
                yObj.put("totalSpend", String.format(Locale.US, "%.2f", b.total).toDouble())
                yArr.put(yObj)
            }
            sObj.put("yearly", yArr)
            subsArr.put(sObj)
        }
        gObj.put("subItems", subsArr)
        groupsArr.put(gObj)
    }
    root.put("itemsTree", groupsArr)
    return root.toString(2)
}
