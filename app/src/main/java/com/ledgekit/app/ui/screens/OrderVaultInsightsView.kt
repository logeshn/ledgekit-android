package com.ledgekit.app.ui.screens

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
import java.text.SimpleDateFormat
import java.util.*
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

private enum class VaultInsightTab(val label: String) {
    OVERVIEW("Yearly & Platforms"),
    DISTRICTS("Districts"),
    SHOPS("Shops"),
    ITEMS("Items Tree"),
    PRICES("Price Inflation"),
    WRAPPED("Wrapped")
}

private data class DishPricePoint(
    val dateMillis: Long,
    val unitPrice: Double,
    val qty: Int
)

private data class DishInflationStat(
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

private val ITEM_WITH_PRICE_REGEX = Regex(
    """^(.+?)(?:\s*[xX×]\s*(\d+))?\s*\(\s*(?:₹|Rs\.?|INR)\s*([\d,]+(?:\.\d+)?)\s*\)\s*$"""
)


private data class YearlyBucket(
    val year: Int,
    val count: Int,
    val total: Double,
    val avg: Double
)

private data class DistrictStat(
    val name: String,
    val orders: List<VaultOrder>,
    val total: Double,
    val topShop: String
)

private data class ShopStat(
    val name: String,
    val platforms: Set<String>,
    val district: String,
    val orders: List<VaultOrder>,
    val total: Double
)

private data class DishSubItemStat(
    val id: String,
    val name: String,
    val qty: Int,
    val estimatedSpend: Double,
    val orders: List<VaultOrder>
)

private data class DishGroupStat(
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

private val TRAILING_QTY_PRICE_REGEX = Regex(
    """^(.+?)\s*[xX×]\s*(\d+)\s*\(\s*(?:₹|Rs\.?|INR)[^)]*\)\s*$"""
)
private val TRAILING_PRICE_ONLY_REGEX = Regex(
    """\s*\(\s*(?:₹|Rs\.?|INR)[^)]*\)\s*$"""
)
private val TRAILING_QTY_REGEX = Regex("""^(.+?)\s+[xX×]\s*(\d+)$""")
private val LEADING_QTY_REGEX = Regex("""^(\d+)\s*[xX×]\s+(.+)$""")
private val BARE_TIME_REGEX = Regex("""^\d{1,2}:\d{2}\s*(?:am|pm)?$""", RegexOption.IGNORE_CASE)

private val BRACKETED_PORTION_REGEX = Regex(
    """\s*[\[(]\s*(?:serves?\s*\d+|[\d./]+\s*(?:ml|l|g|gm|gms|grms|grams?|kg|kgs|pc|pcs|pieces?|nos?|stick|sticks?|pack|packs?|bowl|cup|cups?|bottle|can|glass|slice|slices?)|regular|medium|large|mini|small|quarter|half|full|single|double|boneless\s*-\s*\d+\s*pcs?)\s*[\])]""",
    RegexOption.IGNORE_CASE
)
private val TRAILING_DASH_WEIGHT_REGEX = Regex(
    """\s*[-–]\s*[\d./]+\s*(?:ml|g|gm|gms|grms|grams?|kg|pcs?|pieces?)\s*$""",
    RegexOption.IGNORE_CASE
)
private val TRAILING_SPACE_WEIGHT_REGEX = Regex(
    """\s+[\d./]+\s*(?:ml|gm|gms|grms|grams?|kg|pcs?|pieces?|nos?)\b\s*$""",
    RegexOption.IGNORE_CASE
)
private val TRAILING_SIZE_WORD_REGEX = Regex(
    """\s+(?:regular|medium|mini|quarter|half|full)\s*$""",
    RegexOption.IGNORE_CASE
)

private val DISH_SPELLING_RULES: List<Pair<Regex, String>> = listOf(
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

private val DISH_CANONICAL_ALIASES: Map<String, String> = mapOf(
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

private val JUNK_DISH_EXACT = setOf(
    "food tab", "selected", "instamart tab", "food", "instamart", "swiggy", "zomato"
)

private fun isJunkDishSegment(raw: String): Boolean {
    val l = raw.trim().lowercase(Locale.US)
    if (l.length <= 1) return true
    if (l in JUNK_DISH_EXACT) return true
    if (l.startsWith("arrived in ") || l.startsWith("delivered in ")) return true
    if (l.contains("double tap to select") || l.contains("double tap to open")) return true
    if (BARE_TIME_REGEX.matches(l)) return true
    return false
}

private fun toCleanTitleCase(lower: String): String {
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

private fun normalizeDishName(raw: String): String {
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

private fun normalizeShopKey(rawShop: String): String {
    var low = rawShop.trim().lowercase(Locale.US)
    if (low.isBlank()) return ""
    low = low.replace(Regex("""\b(?:biriyani|briyani|biryaani)\b"""), "biryani")
    low = low.replace(Regex("""\bparota\b"""), "parotta")
    low = low.replace(Regex("""['’"&\-,.()]+"""), " ")
    return low.replace(Regex("""\s+"""), " ").trim()
}

private fun hasWholeWord(text: String, words: List<String>): Boolean =
    words.any { w -> Regex("""\b${Regex.escape(w)}\b""").containsMatchIn(text) }

private fun classifyDishGroup(itemName: String): Triple<String, String, Color> {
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

private fun parseOrderItems(order: VaultOrder): List<Pair<String, Int>> {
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

private fun buildYearlyStats(orders: List<VaultOrder>): List<YearlyBucket> {
    if (orders.isEmpty()) return emptyList()
    return orders.groupBy { o ->
        Calendar.getInstance().apply { timeInMillis = o.dateMillis }.get(Calendar.YEAR)
    }.filterKeys { it >= 2015 }
        .map { (yr, list) ->
            val tot = list.sumOf { it.amount }
            YearlyBucket(yr, list.size, tot, tot / list.size.coerceAtLeast(1))
        }.sortedByDescending { it.year }
}

private fun csvEscape(value: String): String {
    val needsQuotes = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
    return if (needsQuotes) "\"${value.replace("\"", "\"\"")}\"" else value
}

private fun buildItemsTreeCsv(groups: List<DishGroupStat>): String {
    val grand = groups.sumOf { it.estimatedSpend }.coerceAtLeast(1.0)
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

private fun buildItemsTreeJson(groups: List<DishGroupStat>): String {
    val grand = groups.sumOf { it.estimatedSpend }.coerceAtLeast(1.0)
    val root = JSONObject()
    root.put("exportedAt", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date()))
    root.put("totalGroups", groups.size)
    root.put("totalEstimatedSpend", String.format(Locale.US, "%.2f", groups.sumOf { it.estimatedSpend }).toDouble())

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

@Composable
fun OrderVaultInsightsView(
    orders: List<VaultOrder>,
    modifier: Modifier = Modifier,
    onExportCsv: (String) -> Unit = {},
    onExportJson: (String) -> Unit = {}
) {
    var activeTabName by rememberSaveable { mutableStateOf(VaultInsightTab.OVERVIEW.name) }
    val activeTab = remember(activeTabName) {
        VaultInsightTab.entries.firstOrNull { it.name == activeTabName } ?: VaultInsightTab.OVERVIEW
    }
    var expandedKey by remember { mutableStateOf<String?>(null) }
    var expandedDishGroupId by remember { mutableStateOf<String?>(null) }
    var expandedAllVarietiesGroupId by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    var shopSearchQuery by rememberSaveable { mutableStateOf("") }
    var priceSearchQuery by rememberSaveable { mutableStateOf("") }
    var wrappedYear by rememberSaveable { mutableIntStateOf(0) } // 0 = All Time
    var itemSearchQuery by rememberSaveable { mutableStateOf("") }
    var showAllShops by remember { mutableStateOf(false) }

    val totalSpend = remember(orders) { orders.sumOf { it.amount } }
    val avgOrder = if (orders.isNotEmpty()) totalSpend / orders.size else 0.0
    val yearlyAll = remember(orders) { buildYearlyStats(orders) }

    val byPlatform = remember(orders) {
        orders.groupBy { it.platform }
            .map { (p, list) -> Triple(p, list, list.sumOf { it.amount }) }
            .sortedByDescending { it.third }
    }

    val districtStats = remember(orders) {
        orders.groupBy { OrderVaultStore.inferDistrict(it) }
            .map { (dist, list) ->
                val topShop = list.groupBy { it.restaurant }
                    .maxByOrNull { it.value.sumOf { o -> o.amount } }?.key ?: "—"
                DistrictStat(dist, list.sortedByDescending { it.dateMillis }, list.sumOf { it.amount }, topShop)
            }
            .sortedByDescending { it.total }
    }

    val shopStats = remember(orders) {
        orders.groupBy { o ->
            val raw = o.restaurant.ifBlank { o.platform }
            normalizeShopKey(raw).ifBlank { raw.lowercase(Locale.US) }
        }.map { (_, list) ->
            // Pick the most frequent display spelling for this restaurant
            val displayName = list.groupingBy { it.restaurant.ifBlank { it.platform } }
                .eachCount()
                .maxByOrNull { it.value }?.key
                ?: list.first().restaurant.ifBlank { list.first().platform }
            val dist = list.map { OrderVaultStore.inferDistrict(it) }
                .firstOrNull { it != "Other / Unspecified" } ?: "Other / Unspecified"
            ShopStat(
                name = displayName,
                platforms = list.map { it.platform }.toSet(),
                district = dist,
                orders = list.sortedByDescending { it.dateMillis },
                total = list.sumOf { it.amount }
            )
        }.sortedByDescending { it.total }
    }

    val dishGroupStats = remember(orders) {
        // Group -> SubItemKey -> (displayName, qty, spend, ordersSet)
        val groupMeta = mutableMapOf<String, Pair<String, Color>>()
        val groupOrders = mutableMapOf<String, LinkedHashMap<String, VaultOrder>>()
        val groupSpend = mutableMapOf<String, Double>()
        val groupQty = mutableMapOf<String, Int>()
        val subMap = mutableMapOf<String, MutableMap<String, Triple<Int, Double, LinkedHashMap<String, VaultOrder>>>>()

        orders.forEach { o ->
            val parsedItems = parseOrderItems(o)
            if (parsedItems.isEmpty()) {
                val (gName, emoji, color) = classifyDishGroup(o.restaurant)
                groupMeta[gName] = emoji to color
                groupOrders.getOrPut(gName) { linkedMapOf() }[o.id] = o
                groupSpend[gName] = (groupSpend[gName] ?: 0.0) + o.amount
                groupQty[gName] = (groupQty[gName] ?: 0) + 1
            } else {
                val totalQtyInOrder = parsedItems.sumOf { it.second }.coerceAtLeast(1)
                parsedItems.forEach { (itemName, qty) ->
                    val (gName, emoji, color) = classifyDishGroup(itemName)
                    val estSpend = o.amount * (qty.toDouble() / totalQtyInOrder.toDouble())
                    groupMeta[gName] = emoji to color
                    groupOrders.getOrPut(gName) { linkedMapOf() }[o.id] = o
                    groupSpend[gName] = (groupSpend[gName] ?: 0.0) + estSpend
                    groupQty[gName] = (groupQty[gName] ?: 0) + qty

                    val normItem = itemName.trim()
                    val gSubs = subMap.getOrPut(gName) { mutableMapOf() }
                    val cur = gSubs[normItem]
                    if (cur == null) {
                        val om = linkedMapOf<String, VaultOrder>()
                        om[o.id] = o
                        gSubs[normItem] = Triple(qty, estSpend, om)
                    } else {
                        cur.third[o.id] = o
                        gSubs[normItem] = Triple(cur.first + qty, cur.second + estSpend, cur.third)
                    }
                }
            }
        }

        groupMeta.map { (gName, meta) ->
            val subs = subMap[gName].orEmpty().map { (subName, triple) ->
                DishSubItemStat(
                    id = "sub_${gName}_$subName",
                    name = subName,
                    qty = triple.first,
                    estimatedSpend = triple.second,
                    orders = triple.third.values.sortedByDescending { it.dateMillis }
                )
            }.sortedByDescending { it.estimatedSpend }

            DishGroupStat(
                id = "grp_$gName",
                groupName = gName,
                emoji = meta.first,
                accent = meta.second,
                totalQty = groupQty[gName] ?: 0,
                estimatedSpend = groupSpend[gName] ?: 0.0,
                orders = groupOrders[gName]?.values?.sortedByDescending { it.dateMillis } ?: emptyList(),
                subItems = subs
            )
        }.sortedByDescending { it.estimatedSpend }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0B0D12)),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (orders.isEmpty()) {
            item {
                Surface(shape = RoundedCornerShape(16.dp), color = Color(0xFF151922), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Capture orders first to unlock District, Shop, Item Tree, and Yearly insights.",
                        color = Color(0xFF94A3B8),
                        fontSize = 13.sp,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
            return@LazyColumn
        }

        // Top Clickable Spending Hero Cards
        item {
            val isAllExpanded = expandedKey == "hero_all"
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF151922),
                        border = BorderStroke(if (isAllExpanded) 1.4.dp else 0.8.dp, if (isAllExpanded) Color(0xFF6366F1) else Color(0xFF23293A)),
                        modifier = Modifier.weight(1f).clickable {
                            expandedKey = if (isAllExpanded) null else "hero_all"
                        }
                    ) {
                        Column(modifier = Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("Total Spend (Tap for Yearly)", color = Color(0xFFA5B4FC), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                            Text(formatINR(totalSpend), color = Color(0xFFFF6B6B), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                            Text("${orders.size} orders • ${yearlyAll.size} yrs", color = Color(0xFF64748B), fontSize = 11.sp)
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF151922),
                        border = BorderStroke(0.8.dp, Color(0xFF23293A)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("Avg Order • Top District", color = Color(0xFF94A3B8), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                            Text(formatINR(avgOrder), color = Color(0xFF818CF8), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                            Text(
                                text = districtStats.firstOrNull()?.name ?: "—",
                                color = Color(0xFF34D399),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (isAllExpanded) {
                    YearlyStatsDrillDownCard(
                        title = "All Orders • Yearly Breakdown & Stats",
                        orders = orders,
                        onClose = { expandedKey = null }
                    )
                }
            }
        }

        // Sub-Tab Switcher: Yearly & Platforms | Districts | Shops | Items Tree
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                items(VaultInsightTab.entries) { tab ->
                    val isSel = activeTab == tab
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSel) Color(0xFF6366F1) else Color(0xFF151922),
                        border = BorderStroke(1.dp, if (isSel) Color(0xFF818CF8) else Color(0xFF23293A)),
                        modifier = Modifier.clickable {
                            activeTabName = tab.name
                            expandedKey = null
                        }
                    ) {
                        Text(
                            text = tab.label,
                            color = if (isSel) Color.White else Color(0xFF94A3B8),
                            fontSize = 12.sp,
                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        when (activeTab) {
            // ================= TAB 1: YEARLY & PLATFORMS =================
            VaultInsightTab.OVERVIEW -> {
                item {
                    Text("Yearly Spend & Count (tap any year)", color = Color(0xFF94A3B8), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                val maxYr = yearlyAll.maxOfOrNull { it.total }?.coerceAtLeast(1.0) ?: 1.0
                items(yearlyAll, key = { "yr_${it.year}" }) { yb ->
                    val key = "yr_${yb.year}"
                    val isExp = expandedKey == key
                    val yrOrders = remember(orders, yb.year) {
                        orders.filter {
                            Calendar.getInstance().apply { timeInMillis = it.dateMillis }.get(Calendar.YEAR) == yb.year
                        }.sortedByDescending { it.dateMillis }
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF151922),
                        border = BorderStroke(if (isExp) 1.3.dp else 0.7.dp, if (isExp) Color(0xFF6366F1) else Color(0xFF23293A)),
                        modifier = Modifier.fillMaxWidth().clickable { expandedKey = if (isExp) null else key }
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    Text("${yb.year}", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                    Text("${yb.count} orders • Avg ${formatINR(yb.avg)}", color = Color(0xFF94A3B8), fontSize = 11.sp)
                                }
                                Text(formatINR(yb.total), color = Color(0xFFFF6B6B), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                            }
                            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)).background(Color(0xFF23293A))) {
                                Box(Modifier.fillMaxWidth((yb.total / maxYr).toFloat().coerceIn(0.03f, 1f)).fillMaxHeight().background(Color(0xFF818CF8)))
                            }
                            if (isExp) {
                                YearlyStatsDrillDownCard("${yb.year} Stats & Orders", yrOrders) { expandedKey = null }
                            }
                        }
                    }
                }

                item {
                    Text("Spend by Platform (tap for yearly stats)", color = Color(0xFF94A3B8), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                val grand = totalSpend.coerceAtLeast(1.0)
                items(byPlatform, key = { "plat_${it.first}" }) { (plat, list, sum) ->
                    val key = "plat_$plat"
                    val isExp = expandedKey == key
                    val pct = ((sum / grand) * 100.0).roundToInt()
                    val pAccent = Color(
                        when {
                            plat.contains("Instamart", ignoreCase = true) -> 0xFFFB923C
                            else -> VaultPlatform.entries.firstOrNull { plat.startsWith(it.label, ignoreCase = true) }?.accentHex ?: 0xFF6366F1
                        }
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF151922),
                        border = BorderStroke(if (isExp) 1.3.dp else 0.7.dp, if (isExp) pAccent else Color(0xFF23293A)),
                        modifier = Modifier.fillMaxWidth().clickable { expandedKey = if (isExp) null else key }
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(Modifier.size(10.dp).clip(CircleShape).background(pAccent))
                                    Column {
                                        Text(plat, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                        Text("${list.size} orders • $pct% share", color = Color(0xFF94A3B8), fontSize = 11.sp)
                                    }
                                }
                                Text(formatINR(sum), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            }
                            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)).background(Color(0xFF23293A))) {
                                Box(Modifier.fillMaxWidth((sum / grand).toFloat().coerceIn(0.03f, 1f)).fillMaxHeight().background(pAccent))
                            }
                            if (isExp) {
                                YearlyStatsDrillDownCard("$plat • Yearly Count & Stats", list.sortedByDescending { it.dateMillis }) { expandedKey = null }
                            }
                        }
                    }
                }
            }

            // ================= TAB 2: DISTRICTS =================
            VaultInsightTab.DISTRICTS -> {
                item {
                    Text("District Breakdown (tap any district for yearly count & orders)", color = Color(0xFF94A3B8), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                val grand = totalSpend.coerceAtLeast(1.0)
                items(districtStats, key = { "dist_${it.name}" }) { d ->
                    val key = "dist_${d.name}"
                    val isExp = expandedKey == key
                    val pct = ((d.total / grand) * 100.0).roundToInt()
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF151922),
                        border = BorderStroke(if (isExp) 1.3.dp else 0.7.dp, if (isExp) Color(0xFF10B981) else Color(0xFF23293A)),
                        modifier = Modifier.fillMaxWidth().clickable { expandedKey = if (isExp) null else key }
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("📍 ${d.name}", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${d.orders.size} orders ($pct%) • Top: ${d.topShop}",
                                        color = Color(0xFF94A3B8),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(formatINR(d.total), color = Color(0xFF34D399), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            }
                            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)).background(Color(0xFF23293A))) {
                                Box(Modifier.fillMaxWidth((d.total / grand).toFloat().coerceIn(0.03f, 1f)).fillMaxHeight().background(Color(0xFF10B981)))
                            }
                            if (isExp) {
                                YearlyStatsDrillDownCard("${d.name} • Yearly Count & Stats", d.orders) { expandedKey = null }
                            }
                        }
                    }
                }
            }

            // ================= TAB 3: SHOPS / RESTAURANTS =================
            VaultInsightTab.SHOPS -> {
                val filteredShops = if (shopSearchQuery.isBlank()) {
                    shopStats
                } else {
                    val q = shopSearchQuery.trim().lowercase(Locale.US)
                    shopStats.filter {
                        it.name.lowercase(Locale.US).contains(q) ||
                            it.district.lowercase(Locale.US).contains(q)
                    }
                }
                val visibleShops = if (showAllShops || shopSearchQuery.isNotBlank()) filteredShops else filteredShops.take(30)

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Top Shops (${shopStats.size} total) • Tap a shop, year, or '+ more' to inspect orders",
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        InsightsSearchBar(
                            query = shopSearchQuery,
                            placeholder = "Search shops or city…",
                            onQueryChange = { shopSearchQuery = it }
                        )
                    }
                }

                val maxShop = shopStats.firstOrNull()?.total?.coerceAtLeast(1.0) ?: 1.0
                itemsIndexed(visibleShops, key = { _, s -> "shop_${s.name}" }) { idx, s ->
                    val key = "shop_${s.name}"
                    val isExp = expandedKey == key
                    val avg = s.total / s.orders.size.coerceAtLeast(1)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF151922),
                        border = BorderStroke(if (isExp) 1.3.dp else 0.7.dp, if (isExp) Color(0xFFF59E0B) else Color(0xFF23293A)),
                        modifier = Modifier.fillMaxWidth().clickable { expandedKey = if (isExp) null else key }
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (idx < 3 && shopSearchQuery.isBlank()) Color(0xFFF59E0B).copy(alpha = 0.2f) else Color(0xFF1E2433)
                                    ) {
                                        Text(
                                            text = "#${idx + 1}",
                                            color = if (idx < 3 && shopSearchQuery.isBlank()) Color(0xFFFBBF24) else Color(0xFF94A3B8),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(s.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${s.platforms.joinToString("/")} • ${s.orders.size} orders • Avg ${formatCompactINR(avg)}",
                                            color = Color(0xFF94A3B8),
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(formatINR(s.total), color = Color(0xFFFF6B6B), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            }
                            Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(99.dp)).background(Color(0xFF23293A))) {
                                Box(Modifier.fillMaxWidth((s.total / maxShop).toFloat().coerceIn(0.03f, 1f)).fillMaxHeight().background(Color(0xFFF59E0B)))
                            }
                            if (isExp) {
                                YearlyStatsDrillDownCard("${s.name} • Yearly Breakdown", s.orders) { expandedKey = null }
                            }
                        }
                    }
                }

                if (filteredShops.size > 30 && shopSearchQuery.isBlank()) {
                    item {
                        FilledTonalButton(
                            onClick = { showAllShops = !showAllShops },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                if (showAllShops) "Show top 30 shops" else "Show all ${filteredShops.size} shops",
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            // ================= TAB 4: ITEMS TREE (BIRYANI -> SUBCATEGORIES) =================
            VaultInsightTab.ITEMS -> {
                val query = itemSearchQuery.trim().lowercase(Locale.US)
                val filteredGroups = if (query.isBlank()) {
                    dishGroupStats
                } else {
                    dishGroupStats.mapNotNull { grp ->
                        val groupMatch = grp.groupName.lowercase(Locale.US).contains(query)
                        val matchingSubs = if (groupMatch) {
                            grp.subItems
                        } else {
                            grp.subItems.filter { it.name.lowercase(Locale.US).contains(query) }
                        }
                        if (groupMatch || matchingSubs.isNotEmpty()) {
                            grp.copy(subItems = matchingSubs)
                        } else {
                            null
                        }
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Smart Dish Groups (spelling, case & portion variants merged). Tap a group, dish, or year.",
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        InsightsSearchBar(
                            query = itemSearchQuery,
                            placeholder = "Search dishes (e.g. biryani, kaju, shawarma)…",
                            onQueryChange = { itemSearchQuery = it }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = { onExportCsv(buildItemsTreeCsv(dishGroupStats)) },
                                enabled = dishGroupStats.isNotEmpty(),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Export CSV", fontSize = 12.sp)
                            }
                            FilledTonalButton(
                                onClick = { onExportJson(buildItemsTreeJson(dishGroupStats)) },
                                enabled = dishGroupStats.isNotEmpty(),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Export JSON", fontSize = 12.sp)
                            }
                        }
                    }
                }
                val grand = dishGroupStats.sumOf { it.estimatedSpend }.coerceAtLeast(1.0)
                items(filteredGroups, key = { it.id }) { grp ->
                    val isTreeOpen = expandedDishGroupId == grp.id || query.isNotBlank()
                    val isGrpStatsOpen = expandedKey == grp.id
                    val showAllSubs = expandedAllVarietiesGroupId == grp.id || query.isNotBlank()
                    val pct = ((grp.estimatedSpend / grand) * 100.0).roundToInt()

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF151922),
                        border = BorderStroke(if (isTreeOpen || isGrpStatsOpen) 1.3.dp else 0.8.dp, if (isTreeOpen || isGrpStatsOpen) grp.accent else Color(0xFF23293A)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            // Parent Dish Group Row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        expandedDishGroupId = if (expandedDishGroupId == grp.id) null else grp.id
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = grp.accent.copy(alpha = 0.2f),
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(grp.emoji, fontSize = 19.sp)
                                        }
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            grp.groupName,
                                            color = Color.White,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            CompactMetricBadge("${grp.orders.size} orders")
                                            CompactMetricBadge("${grp.subItems.size} dishes")
                                            CompactMetricBadge("$pct%", accent = grp.accent)
                                        }
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(formatINR(grp.estimatedSpend), color = grp.accent, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                    Icon(
                                        imageVector = if (isTreeOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                        contentDescription = null,
                                        tint = Color(0xFF94A3B8),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            // Progress bar + Yearly Stats toggle
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(99.dp)).background(Color(0xFF23293A))) {
                                    Box(Modifier.fillMaxWidth((grp.estimatedSpend / grand).toFloat().coerceIn(0.03f, 1f)).fillMaxHeight().background(grp.accent))
                                }
                                Spacer(Modifier.width(10.dp))
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isGrpStatsOpen) grp.accent.copy(alpha = 0.2f) else Color(0xFF1D2333),
                                    modifier = Modifier.clickable {
                                        expandedKey = if (isGrpStatsOpen) null else grp.id
                                    }
                                ) {
                                    Text(
                                        text = if (isGrpStatsOpen) "Hide Yearly" else "Yearly Stats",
                                        color = if (isGrpStatsOpen) grp.accent else Color(0xFFA5B4FC),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            if (isGrpStatsOpen) {
                                YearlyStatsDrillDownCard("${grp.groupName} • Yearly Breakdown", grp.orders) { expandedKey = null }
                            }

                            // Subcategory Items Tree underneath parent group
                            if (isTreeOpen && grp.subItems.isNotEmpty()) {
                                val displayedSubs = if (showAllSubs) grp.subItems else grp.subItems.take(15)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 6.dp, top = 2.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    displayedSubs.forEach { sub ->
                                        val subOpen = expandedKey == sub.id
                                        val subPct = if (grp.estimatedSpend > 0) ((sub.estimatedSpend / grp.estimatedSpend) * 100.0).roundToInt() else 0
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = Color(0xFF1B2030),
                                            border = BorderStroke(if (subOpen) 1.dp else 0.5.dp, if (subOpen) grp.accent else Color(0xFF2B3245)),
                                            modifier = Modifier.fillMaxWidth().clickable {
                                                expandedKey = if (subOpen) null else sub.id
                                            }
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = sub.name,
                                                            color = Color(0xFFE2E8F0),
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = "${sub.qty}× ordered • ${sub.orders.size} orders • $subPct% of group",
                                                            color = Color(0xFF94A3B8),
                                                            fontSize = 11.sp
                                                        )
                                                    }
                                                    Spacer(Modifier.width(8.dp))
                                                    Text(formatINR(sub.estimatedSpend), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                                }
                                                if (subOpen) {
                                                    YearlyStatsDrillDownCard("${sub.name} • Yearly Breakdown", sub.orders) { expandedKey = null }
                                                }
                                            }
                                        }
                                    }

                                    if (grp.subItems.size > 15 && query.isBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = Color(0xFF1F2638),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    expandedAllVarietiesGroupId = if (showAllSubs) null else grp.id
                                                }
                                        ) {
                                            Text(
                                                text = if (showAllSubs) {
                                                    "Show top 15 dishes"
                                                } else {
                                                    "Show all ${grp.subItems.size} dishes (+${grp.subItems.size - 15} more)"
                                                },
                                                color = Color(0xFFA5B4FC),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier
                                                    .padding(vertical = 8.dp)
                                                    .wrapContentWidth(Alignment.CenterHorizontally)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ================= TAB 5: DISH PRICE INFLATION TRACKER =================
            VaultInsightTab.PRICES -> {
                val inflationStats = remember(orders) {
                    val grouped = linkedMapOf<String, MutableList<Triple<String, String, DishPricePoint>>>()
                    for (o in orders) {
                        if (!o.hasValidDate || o.dateMillis <= 0L) continue
                        val shopKey = normalizeShopKey(o.restaurant)
                        if (shopKey.isBlank()) continue
                        val rawItems = o.itemsSummary.split(",", ";", "|", "\n").map { it.trim() }.filter { it.isNotBlank() }
                        for (seg in rawItems) {
                            val m = ITEM_WITH_PRICE_REGEX.matchEntire(seg) ?: continue
                            val rawDish = m.groupValues[1].trim()
                            if (isJunkDishSegment(rawDish)) continue
                            val qty = m.groupValues[2].toIntOrNull()?.coerceAtLeast(1) ?: 1
                            val totalP = m.groupValues[3].replace(",", "").toDoubleOrNull() ?: continue
                            if (totalP <= 0.0) continue
                            val unitPrice = totalP / qty.toDouble()
                            val cleanDish = normalizeDishName(rawDish)
                            if (cleanDish.length < 3) continue
                            val k = "${cleanDish.lowercase(Locale.US)}||$shopKey"
                            grouped.getOrPut(k) { mutableListOf() }.add(
                                Triple(cleanDish, o.restaurant.trim(), DishPricePoint(o.dateMillis, unitPrice, qty))
                            )
                        }
                    }
                    grouped.mapNotNull { (k, list) ->
                        val sorted = list.sortedBy { it.third.dateMillis }
                        // Deduplicate same-day points to avoid multi-row noise
                        val byDay = sorted.groupBy { it.third.dateMillis / 86_400_000L }
                            .values.map { dayEntries -> dayEntries.last().third }
                            .sortedBy { it.dateMillis }
                        if (byDay.size < 2) return@mapNotNull null
                        val first = byDay.first()
                        val latest = byDay.last()
                        if (first.unitPrice <= 0.0) return@mapNotNull null
                        val delta = latest.unitPrice - first.unitPrice
                        val pct = (delta / first.unitPrice) * 100.0
                        DishInflationStat(
                            key = "inf_$k",
                            dishName = sorted.last().first,
                            shopName = sorted.last().second,
                            firstPrice = first.unitPrice,
                            latestPrice = latest.unitPrice,
                            firstDateMillis = first.dateMillis,
                            latestDateMillis = latest.dateMillis,
                            pctChange = pct,
                            deltaRupees = delta,
                            points = byDay
                        )
                    }.sortedWith(
                        compareByDescending<DishInflationStat> { kotlin.math.abs(it.pctChange) }
                            .thenByDescending { it.points.size }
                    )
                }

                val qPrice = priceSearchQuery.trim().lowercase(Locale.US)
                val filteredInf = if (qPrice.isBlank()) inflationStats else inflationStats.filter {
                    it.dishName.lowercase(Locale.US).contains(qPrice) || it.shopName.lowercase(Locale.US).contains(qPrice)
                }
                val avgPct = if (inflationStats.isNotEmpty()) inflationStats.map { it.pctChange }.average() else 0.0
                val topHike = inflationStats.maxByOrNull { it.pctChange }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Dish Price Inflation Tracker (earliest vs latest unit price at the same restaurant)",
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF151922),
                                border = BorderStroke(0.8.dp, Color(0xFF23293A)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(Modifier.padding(11.dp)) {
                                    Text("Tracked Dishes", color = Color(0xFF94A3B8), fontSize = 10.sp)
                                    Text("${inflationStats.size}", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF151922),
                                border = BorderStroke(0.8.dp, Color(0xFF23293A)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(Modifier.padding(11.dp)) {
                                    Text("Avg Change", color = Color(0xFF94A3B8), fontSize = 10.sp)
                                    val sign = if (avgPct > 0.1) "+" else ""
                                    Text(
                                        "$sign${avgPct.roundToInt()}%",
                                        color = if (avgPct > 1.0) Color(0xFFF87171) else if (avgPct < -1.0) Color(0xFF34D399) else Color(0xFFE2E8F0),
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                            if (topHike != null && topHike.pctChange > 0.5) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFF151922),
                                    border = BorderStroke(0.8.dp, Color(0xFFEF4444).copy(alpha = 0.45f)),
                                    modifier = Modifier.weight(1.2f)
                                ) {
                                    Column(Modifier.padding(11.dp)) {
                                        Text("Biggest Hike", color = Color(0xFFFCA5A5), fontSize = 10.sp)
                                        Text(
                                            "+${topHike.pctChange.roundToInt()}%",
                                            color = Color(0xFFF87171),
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Text(
                                            topHike.dishName,
                                            color = Color(0xFFCBD5E1),
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                        InsightsSearchBar(
                            query = priceSearchQuery,
                            placeholder = "Search dish or restaurant price history...",
                            onQueryChange = { priceSearchQuery = it }
                        )
                    }
                }

                if (filteredInf.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF151922),
                            border = BorderStroke(0.8.dp, Color(0xFF23293A)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (inflationStats.isEmpty()) {
                                    "Need at least 2 dated orders with itemized prices (e.g., Dish x1 (₹120)) from the same restaurant to track price changes."
                                } else {
                                    "No tracked dishes match '$priceSearchQuery'."
                                },
                                color = Color(0xFF94A3B8),
                                fontSize = 12.sp,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                } else {
                    items(filteredInf, key = { it.key }) { stat ->
                        val isOpen = expandedKey == stat.key
                        val badgeColor = when {
                            stat.pctChange >= 1.0 -> Color(0xFFEF4444)
                            stat.pctChange <= -1.0 -> Color(0xFF10B981)
                            else -> Color(0xFF64748B)
                        }
                        val pctText = when {
                            stat.pctChange >= 1.0 -> "+${stat.pctChange.roundToInt()}%"
                            stat.pctChange <= -1.0 -> "${stat.pctChange.roundToInt()}%"
                            else -> "0%"
                        }
                        val monthYrFmt = remember { SimpleDateFormat("MMM yyyy", Locale.US) }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF151922),
                            border = BorderStroke(if (isOpen) 1.dp else 0.7.dp, if (isOpen) badgeColor else Color(0xFF23293A)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { expandedKey = if (isOpen) null else stat.key }
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stat.dishName,
                                            color = Color.White,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${stat.shopName} • ${stat.points.size} orders",
                                            color = Color(0xFF94A3B8),
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Surface(
                                        shape = RoundedCornerShape(99.dp),
                                        color = badgeColor.copy(alpha = 0.2f),
                                        border = BorderStroke(0.8.dp, badgeColor.copy(alpha = 0.6f))
                                    ) {
                                        Text(
                                            text = pctText,
                                            color = if (stat.pctChange >= 1.0) Color(0xFFFCA5A5) else if (stat.pctChange <= -1.0) Color(0xFF6EE7B7) else Color(0xFFCBD5E1),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${formatINR(stat.firstPrice)} (${monthYrFmt.format(Date(stat.firstDateMillis))})  →  ${formatINR(stat.latestPrice)} (${monthYrFmt.format(Date(stat.latestDateMillis))})",
                                        color = Color(0xFFE2E8F0),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    val deltaSign = if (stat.deltaRupees > 0.5) "+" else if (stat.deltaRupees < -0.5) "-" else ""
                                    Text(
                                        text = "$deltaSign${formatINR(kotlin.math.abs(stat.deltaRupees))}",
                                        color = badgeColor,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (isOpen) {
                                    HorizontalDivider(color = Color(0xFF23293A), thickness = 0.7.dp)
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        stat.points.reversed().forEach { pt ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = formatDateWithYear(pt.dateMillis),
                                                    color = Color(0xFF94A3B8),
                                                    fontSize = 11.sp
                                                )
                                                Text(
                                                    text = "${formatINR(pt.unitPrice)} / unit",
                                                    color = Color.White,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ================= TAB 6: ORDERVAULT WRAPPED =================
            VaultInsightTab.WRAPPED -> {
                val availableYears = remember(yearlyAll) { yearlyAll.map { it.year } }
                val wrappedOrders = remember(orders, wrappedYear) {
                    if (wrappedYear == 0) orders
                    else orders.filter { o ->
                        o.hasValidDate && o.dateMillis > 0L &&
                            Calendar.getInstance().apply { timeInMillis = o.dateMillis }.get(Calendar.YEAR) == wrappedYear
                    }
                }
                val wrappedTotal = remember(wrappedOrders) { wrappedOrders.sumOf { it.amount } }
                val wrappedAvg = if (wrappedOrders.isNotEmpty()) wrappedTotal / wrappedOrders.size else 0.0
                val topShopEntry = remember(wrappedOrders) {
                    wrappedOrders.filter { it.restaurant.isNotBlank() }
                        .groupBy { normalizeShopKey(it.restaurant) }
                        .values
                        .maxByOrNull { it.size }
                }
                val topShopName = topShopEntry?.firstOrNull()?.restaurant ?: "—"
                val topShopCount = topShopEntry?.size ?: 0
                val topShopSpend = topShopEntry?.sumOf { it.amount } ?: 0.0

                val topDishPair = remember(wrappedOrders) {
                    val counts = linkedMapOf<String, Int>()
                    for (o in wrappedOrders) {
                        o.itemsSummary.split(",", ";", "|", "\n").forEach { raw ->
                            val clean = normalizeDishName(
                                TRAILING_QTY_PRICE_REGEX.replace(raw.trim(), "$1")
                                    .let { TRAILING_QTY_REGEX.replace(it, "$1") }
                                    .let { LEADING_QTY_REGEX.replace(it, "$2") }
                            )
                            if (clean.length >= 3 && !isJunkDishSegment(clean)) {
                                counts[clean] = (counts[clean] ?: 0) + 1
                            }
                        }
                    }
                    counts.maxByOrNull { it.value }
                }
                val topDishName = topDishPair?.key ?: "—"
                val topDishCount = topDishPair?.value ?: 0

                val peakHour = remember(wrappedOrders) {
                    wrappedOrders.filter { it.hasValidDate && it.hasTimeComponent && it.dateMillis > 0L }
                        .groupBy { Calendar.getInstance().apply { timeInMillis = it.dateMillis }.get(Calendar.HOUR_OF_DAY) }
                        .maxByOrNull { it.value.size }?.key
                }
                val peakHourLabel = when {
                    peakHour == null -> "Anytime Foodie"
                    peakHour == 0 -> "12 AM – 1 AM"
                    peakHour < 12 -> "$peakHour AM – ${peakHour + 1} AM"
                    peakHour == 12 -> "12 PM – 1 PM"
                    else -> "${peakHour - 12} PM – ${peakHour - 11} PM"
                }
                val foodiePersona = when {
                    peakHour == null -> "All-Day Explorer"
                    peakHour >= 22 || peakHour <= 3 -> "Late-Night Owl"
                    peakHour in 18..21 -> "Dinner Devotee"
                    peakHour in 12..15 -> "Lunch Regular"
                    peakHour in 6..11 -> "Breakfast Champ"
                    else -> "Evening Snacker"
                }
                val topCity = remember(wrappedOrders) {
                    wrappedOrders.mapNotNull { it.district.trim().takeIf { d -> d.isNotBlank() && !BARE_TIME_REGEX.matches(d) } }
                        .groupingBy { it }
                        .eachCount()
                        .maxByOrNull { it.value }?.key ?: "—"
                }
                val topPlatform = remember(wrappedOrders) {
                    wrappedOrders.groupingBy { it.platform }.eachCount().maxByOrNull { it.value }
                }
                val biggestOrder = remember(wrappedOrders) { wrappedOrders.maxByOrNull { it.amount } }
                val periodLabel = if (wrappedYear == 0) "All-Time Wrapped" else "$wrappedYear Wrapped"

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                FilterChip(
                                    selected = wrappedYear == 0,
                                    onClick = { wrappedYear = 0 },
                                    label = { Text("All Time", fontSize = 12.sp) }
                                )
                            }
                            items(availableYears) { yr ->
                                FilterChip(
                                    selected = wrappedYear == yr,
                                    onClick = { wrappedYear = yr },
                                    label = { Text("$yr", fontSize = 12.sp) }
                                )
                            }
                        }

                        // Visual Shareable Wrapped Card
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(Color(0xFF1E1B4B), Color(0xFF0F172A), Color(0xFF064E3B))
                                    )
                                )
                                .padding(18.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "LEDGEKIT ORDERVAULT",
                                            color = Color(0xFF6EE7B7),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 1.4.sp
                                        )
                                        Text(
                                            text = periodLabel,
                                            color = Color.White,
                                            fontSize = 22.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(99.dp),
                                        color = Color(0xFF10B981).copy(alpha = 0.22f),
                                        border = BorderStroke(1.dp, Color(0xFF34D399))
                                    ) {
                                        Text(
                                            text = foodiePersona,
                                            color = Color(0xFF6EE7B7),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                // Hero spend + orders row
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = Color.White.copy(alpha = 0.08f),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(Modifier.padding(12.dp)) {
                                            Text("TOTAL SPENT", color = Color(0xFFA5B4FC), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            Text(formatINR(wrappedTotal), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                                            Text("Avg ${formatINR(wrappedAvg)} / order", color = Color(0xFFCBD5E1), fontSize = 11.sp)
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = Color.White.copy(alpha = 0.08f),
                                        modifier = Modifier.weight(0.75f)
                                    ) {
                                        Column(Modifier.padding(12.dp)) {
                                            Text("ORDERS", color = Color(0xFF6EE7B7), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            Text("${wrappedOrders.size}", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                                            Text(topPlatform?.let { "${it.key} #1" } ?: "—", color = Color(0xFFCBD5E1), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }

                                WrappedStatRow("🏆 #1 Restaurant", topShopName, if (topShopCount > 0) "$topShopCount orders • ${formatINR(topShopSpend)}" else "")
                                WrappedStatRow("🍽️ Most Ordered Dish", topDishName, if (topDishCount > 0) "Ordered $topDishCount times" else "")
                                WrappedStatRow("⏰ Peak Ordering Hour", peakHourLabel, foodiePersona)
                                WrappedStatRow("📍 Top City", topCity, biggestOrder?.let { "Biggest order: ${formatINR(it.amount)} at ${it.restaurant}" } ?: "")

                                Button(
                                    onClick = {
                                        val ok = saveWrappedCardPng(
                                            context = context,
                                            periodLabel = periodLabel,
                                            persona = foodiePersona,
                                            totalSpend = formatINR(wrappedTotal),
                                            orderCount = wrappedOrders.size,
                                            avgOrder = formatINR(wrappedAvg),
                                            topShop = topShopName,
                                            topShopSub = if (topShopCount > 0) "$topShopCount orders • ${formatINR(topShopSpend)}" else "",
                                            topDish = topDishName,
                                            topDishSub = if (topDishCount > 0) "Ordered $topDishCount times" else "",
                                            peakHour = peakHourLabel,
                                            topCity = topCity,
                                            topPlatform = topPlatform?.let { "${it.key} (${it.value} orders)" } ?: "—"
                                        )
                                        Toast.makeText(
                                            context,
                                            if (ok) "Saved $periodLabel PNG to Pictures/LedgeKit!" else "Could not save Wrapped PNG",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().height(44.dp)
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, tint = Color(0xFF052E16), modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Save Wrapped PNG to Gallery", color = Color(0xFF052E16), fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(36.dp)) }
    }
}

@Composable
private fun InsightsSearchBar(
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        placeholder = { Text(placeholder, color = Color(0xFF64748B), fontSize = 13.sp) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(18.dp)) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Default.Close, contentDescription = "Clear", tint = Color(0xFF94A3B8), modifier = Modifier.size(16.dp))
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedContainerColor = Color(0xFF151922),
            unfocusedContainerColor = Color(0xFF151922),
            focusedBorderColor = Color(0xFF6366F1),
            unfocusedBorderColor = Color(0xFF23293A),
            cursorColor = Color(0xFF818CF8)
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun CompactMetricBadge(label: String, accent: Color? = null) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = accent?.copy(alpha = 0.16f) ?: Color(0xFF1F2536)
    ) {
        Text(
            text = label,
            color = accent ?: Color(0xFF94A3B8),
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun YearlyStatsDrillDownCard(
    title: String,
    orders: List<VaultOrder>,
    onClose: () -> Unit
) {
    var selectedYear by remember(orders) { mutableStateOf<Int?>(null) }
    var showAllOrders by remember(orders, selectedYear) { mutableStateOf(false) }

    val yearly = remember(orders) { buildYearlyStats(orders) }
    val filteredOrders = remember(orders, selectedYear) {
        val sorted = orders.sortedByDescending { it.dateMillis }
        if (selectedYear == null) {
            sorted
        } else {
            sorted.filter { o ->
                Calendar.getInstance().apply { timeInMillis = o.dateMillis }.get(Calendar.YEAR) == selectedYear
            }
        }
    }

    val total = remember(filteredOrders) { filteredOrders.sumOf { it.amount } }
    val avg = if (filteredOrders.isNotEmpty()) total / filteredOrders.size else 0.0
    val maxAmt = remember(filteredOrders) { filteredOrders.maxOfOrNull { it.amount } ?: 0.0 }
    val minAmt = remember(filteredOrders) { filteredOrders.minOfOrNull { it.amount } ?: 0.0 }
    val peakMonth = remember(filteredOrders) {
        val mFmt = SimpleDateFormat("MMM yyyy", Locale.US)
        filteredOrders
            .filter { it.dateMillis > 0L }
            .groupBy { mFmt.format(Date(it.dateMillis)) }
            .maxByOrNull { it.value.sumOf { o -> o.amount } }
            ?.let { "${it.key} (${formatCompactINR(it.value.sumOf { o -> o.amount })})" } ?: "—"
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF10131C),
        border = BorderStroke(0.9.dp, Color(0xFF334155)),
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = Color(0xFFA5B4FC), fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = onClose, modifier = Modifier.size(22.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF94A3B8), modifier = Modifier.size(14.dp))
                }
            }

            // Quick Stats Strip (updates live when a year is selected)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatMiniPill("Orders", "${filteredOrders.size}", Modifier.weight(1f))
                StatMiniPill("Avg", formatCompactINR(avg), Modifier.weight(1f))
                StatMiniPill("Max", formatCompactINR(maxAmt), Modifier.weight(1f))
                StatMiniPill("Min", formatCompactINR(minAmt), Modifier.weight(1f))
            }
            Text("Peak Month: $peakMonth", color = Color(0xFF94A3B8), fontSize = 11.sp)

            // Interactive Yearly Count + Spend Bars (tap any year to filter records!)
            if (yearly.isNotEmpty()) {
                if (yearly.size > 1) {
                    Text("Tap a year to filter orders:", color = Color(0xFF64748B), fontSize = 10.sp)
                }
                val maxYr = yearly.maxOfOrNull { it.total }?.coerceAtLeast(1.0) ?: 1.0
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    yearly.forEach { yb ->
                        val isSelectedYr = selectedYear == yb.year
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = if (isSelectedYr) Color(0xFF1E2642) else Color.Transparent,
                            border = if (isSelectedYr) BorderStroke(1.dp, Color(0xFF6366F1)) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(9.dp))
                                .clickable {
                                    selectedYear = if (isSelectedYr) null else yb.year
                                }
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(
                                        "${yb.year} • ${yb.count} orders",
                                        color = if (isSelectedYr) Color.White else Color(0xFFE2E8F0),
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelectedYr) FontWeight.Bold else FontWeight.SemiBold
                                    )
                                    Text(
                                        "${formatINR(yb.total)} (avg ${formatCompactINR(yb.avg)})",
                                        color = Color(0xFF34D399),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(99.dp)).background(Color(0xFF23293A))) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth((yb.total / maxYr).toFloat().coerceIn(0.04f, 1f))
                                            .fillMaxHeight()
                                            .background(if (isSelectedYr) Color(0xFF818CF8) else Color(0xFF6366F1))
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Active Year Filter Indicator
            if (selectedYear != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Showing $selectedYear (${filteredOrders.size} orders)",
                        color = Color(0xFFA5B4FC),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF1F263B),
                        modifier = Modifier.clickable { selectedYear = null }
                    ) {
                        Text(
                            "Show All",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Matching Order Records (expandable instead of capped at 6!)
            val displayedOrders = if (showAllOrders) filteredOrders else filteredOrders.take(6)
            displayedOrders.forEach { o ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF181D2B))
                        .padding(horizontal = 9.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            o.restaurant.ifBlank { o.platform },
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${o.platform} • " + if (o.hasValidDate) formatDateWithYear(o.dateMillis) else "Date unknown",
                            color = Color(0xFF94A3B8),
                            fontSize = 10.sp
                        )
                        if (o.itemsSummary.isNotBlank()) {
                            Text(
                                o.itemsSummary,
                                color = Color(0xFF64748B),
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(formatINR(o.amount), color = Color(0xFFFF6B6B), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (filteredOrders.size > 6) {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = Color(0xFF1E2538),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAllOrders = !showAllOrders }
                ) {
                    Text(
                        text = if (showAllOrders) {
                            "Show fewer orders"
                        } else {
                            "Show +${filteredOrders.size - 6} more orders (all ${filteredOrders.size})"
                        },
                        color = Color(0xFFA5B4FC),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .padding(vertical = 7.dp)
                            .wrapContentWidth(Alignment.CenterHorizontally)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatMiniPill(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFF181D2B), modifier = modifier) {
        Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, color = Color(0xFF94A3B8), fontSize = 9.sp)
            Text(value, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}


@Composable
private fun WrappedStatRow(label: String, value: String, subtitle: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color.White.copy(alpha = 0.06f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, color = Color(0xFF94A3B8), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Text(value, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) {
                Text(subtitle, color = Color(0xFFCBD5E1), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

private fun saveWrappedCardPng(
    context: Context,
    periodLabel: String,
    persona: String,
    totalSpend: String,
    orderCount: Int,
    avgOrder: String,
    topShop: String,
    topShopSub: String,
    topDish: String,
    topDishSub: String,
    peakHour: String,
    topCity: String,
    topPlatform: String
): Boolean {
    return runCatching {
        val w = 1080
        val h = 1350
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = AndroidCanvas(bmp)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(0xFF1E1B4B.toInt(), 0xFF0F172A.toInt(), 0xFF064E3B.toInt()),
                null,
                Shader.TileMode.CLAMP
            )
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)

        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x1AFFFFFF
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 64f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF6EE7B7.toInt()
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF94A3B8.toInt()
            textSize = 28f
        }
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 42f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFCBD5E1.toInt()
            textSize = 28f
        }

        c.drawText("LEDGEKIT ORDERVAULT", 72f, 110f, tagPaint)
        c.drawText(periodLabel, 72f, 185f, titlePaint)
        c.drawText("Persona: $persona", 72f, 238f, subPaint)

        // Total Spend & Orders side-by-side cards
        c.drawRoundRect(RectF(72f, 285f, 610f, 475f), 28f, 28f, cardPaint)
        c.drawText("TOTAL SPENT", 104f, 340f, labelPaint)
        c.drawText(totalSpend, 104f, 405f, valPaint)
        c.drawText("Avg $avgOrder / order", 104f, 448f, subPaint)

        c.drawRoundRect(RectF(640f, 285f, 1008f, 475f), 28f, 28f, cardPaint)
        c.drawText("ORDERS", 672f, 340f, labelPaint)
        c.drawText("$orderCount", 672f, 405f, valPaint)
        c.drawText(topPlatform.take(20), 672f, 448f, subPaint)

        fun drawStatCard(topY: Float, label: String, value: String, sub: String) {
            c.drawRoundRect(RectF(72f, topY, 1008f, topY + 155f), 26f, 26f, cardPaint)
            c.drawText(label, 104f, topY + 48f, labelPaint)
            c.drawText(value.take(32), 104f, topY + 100f, valPaint)
            if (sub.isNotBlank()) c.drawText(sub.take(44), 104f, topY + 136f, subPaint)
        }

        drawStatCard(515f, "#1 RESTAURANT", topShop, topShopSub)
        drawStatCard(695f, "MOST ORDERED DISH", topDish, topDishSub)
        drawStatCard(875f, "PEAK ORDERING HOUR", peakHour, persona)
        drawStatCard(1055f, "TOP CITY", topCity, "Generated privately on-device by LedgeKit")

        val fileName = "LedgeKit_${periodLabel.replace(" ", "_")}_${System.currentTimeMillis()}.png"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/LedgeKit")
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@runCatching false
            context.contentResolver.openOutputStream(uri)?.use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        } else {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "LedgeKit")
            dir.mkdirs()
            FileOutputStream(File(dir, fileName)).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        }
        bmp.recycle()
        true
    }.getOrDefault(false)
}
