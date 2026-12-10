package com.ledgekit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.OrderVaultStore
import com.ledgekit.app.data.VaultOrder
import com.ledgekit.app.data.VaultPlatform
import com.ledgekit.app.ui.components.formatCompactINR
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.components.formatShortDate
import java.text.SimpleDateFormat
import java.util.*
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

private enum class VaultInsightTab(val label: String) {
    OVERVIEW("Yearly & Platforms"),
    DISTRICTS("Districts"),
    SHOPS("Shops"),
    ITEMS("Items Tree")
}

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

private fun classifyDishGroup(itemName: String): Triple<String, String, Color> {
    val l = itemName.lowercase()
    return when {
        l.contains("biryani") || l.contains("biriyani") || l.contains("briyani") ->
            Triple("Biryani", "🍛", Color(0xFFF59E0B))
        l.contains("shawarma") || l.contains("roll") || l.contains("wrap") || l.contains("kathi") ->
            Triple("Shawarma & Rolls", "🌯", Color(0xFFEC4899))
        l.contains("chicken 65") || l.contains("popcorn") || l.contains("wings") || l.contains("kfc") ||
            l.contains("nuggets") || l.contains("lollipop") || l.contains("varuval") || l.contains("chukka") ||
            l.contains("grilled") || l.contains("tandoori") || l.contains("fried chicken") || l.contains("pepper chicken") ||
            l.contains("chilli chicken") || l.contains("dragon chicken") ->
            Triple("Chicken & Fried", "🍗", Color(0xFFEF4444))
        l.contains("fried rice") || l.contains("noodles") || l.contains("parotta") || l.contains("parota") ||
            l.contains("kothu") || l.contains("nasi goreng") || l.contains("atho") || l.contains("pasta") || l.contains("maggi") ->
            Triple("Rice, Noodles & Parotta", "🍜", Color(0xFF0EA5E9))
        l.contains("dosa") || l.contains("roast") || l.contains("idli") || l.contains("pongal") ||
            l.contains("vada") || l.contains("uttapam") || l.contains("meals") || l.contains("curd rice") ||
            l.contains("ghee rice") || l.contains("poori") || l.contains("paratha") || l.contains("tiffin") ->
            Triple("South Indian & Tiffin", "🥞", Color(0xFF10B981))
        l.contains("katli") || l.contains("sweet") || l.contains("cake") || l.contains("brownie") ||
            l.contains("ice cream") || l.contains("kulfi") || l.contains("tiramisu") || l.contains("rasgulla") ||
            l.contains("churro") || l.contains("halwa") || l.contains("jamun") || l.contains("pastry") || l.contains("dessert") ->
            Triple("Sweets & Desserts", "🍨", Color(0xFFA855F7))
        l.contains("juice") || l.contains("shake") || l.contains("milkshake") || l.contains("soda") ||
            l.contains("coffee") || l.contains("tea") || l.contains("coke") || l.contains("pepsi") ||
            l.contains("lassi") || l.contains("falooda") || l.contains("mojito") ->
            Triple("Drinks & Shakes", "🥤", Color(0xFF38BDF8))
        else ->
            Triple("Other Items", "🍽️", Color(0xFF6366F1))
    }
}

private fun parseOrderItems(order: VaultOrder): List<Pair<String, Int>> {
    val raw = order.itemsSummary.trim()
    if (raw.isBlank()) return emptyList()
    return raw.split(",").mapNotNull { seg ->
        val t = seg.trim()
        if (t.isBlank()) return@mapNotNull null
        // Match "Item Name x2" or "2 x Item Name"
        val trailingQty = Regex("""^(.+?)\s+[xX](\d+)$""").find(t)
        val leadingQty = Regex("""^(\d+)\s*[xX]\s+(.+)$""").find(t)
        when {
            trailingQty != null -> trailingQty.groupValues[1].trim() to (trailingQty.groupValues[2].toIntOrNull() ?: 1)
            leadingQty != null -> leadingQty.groupValues[2].trim() to (leadingQty.groupValues[1].toIntOrNull() ?: 1)
            else -> t to 1
        }
    }.filter { it.first.isNotBlank() }
}

private fun buildYearlyStats(orders: List<VaultOrder>): List<YearlyBucket> {
    if (orders.isEmpty()) return emptyList()
    return orders.groupBy { o ->
        Calendar.getInstance().apply { timeInMillis = o.dateMillis }.get(Calendar.YEAR)
    }.map { (yr, list) ->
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
        orders.groupBy { it.restaurant.ifBlank { it.platform } }
            .map { (shop, list) ->
                val dist = list.map { OrderVaultStore.inferDistrict(it) }
                    .firstOrNull { it != "Other / Unspecified" } ?: "Other / Unspecified"
                ShopStat(
                    name = shop,
                    platforms = list.map { it.platform }.toSet(),
                    district = dist,
                    orders = list.sortedByDescending { it.dateMillis },
                    total = list.sumOf { it.amount }
                )
            }
            .sortedByDescending { it.total }
    }

    val dishGroupStats = remember(orders) {
        // Group -> SubItemName -> (qty, spend, ordersSet)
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

        // Top Clickable Spending Hero Cards (tap Total Spend to toggle full Yearly Count + Stats!)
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
                        }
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
                                YearlyStatsDrillDownCard("${yb.year} Stats & Top Orders", yrOrders) { expandedKey = null }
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
                                YearlyStatsDrillDownCard("$plat • Yearly Count & Stats", list) { expandedKey = null }
                            }
                        }
                    }
                }
            }

            // ================= TAB 2: DISTRICTS =================
            VaultInsightTab.DISTRICTS -> {
                item {
                    Text("District Breakdown (tap any district for yearly count & stats)", color = Color(0xFF94A3B8), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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
                item {
                    Text("Top Shops & Restaurants (tap any shop for yearly stats)", color = Color(0xFF94A3B8), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                val maxShop = shopStats.firstOrNull()?.total?.coerceAtLeast(1.0) ?: 1.0
                items(shopStats.take(40), key = { "shop_${it.name}" }) { s ->
                    val key = "shop_${s.name}"
                    val isExp = expandedKey == key
                    val avg = s.total / s.orders.size.coerceAtLeast(1)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF151922),
                        border = BorderStroke(if (isExp) 1.3.dp else 0.7.dp, if (isExp) Color(0xFFF59E0B) else Color(0xFF23293A)),
                        modifier = Modifier.fillMaxWidth().clickable { expandedKey = if (isExp) null else key }
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(s.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${s.platforms.joinToString("/")} • ${s.orders.size} orders • Avg ${formatINR(avg)}",
                                        color = Color(0xFF94A3B8),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(formatINR(s.total), color = Color(0xFFFF6B6B), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            }
                            Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(99.dp)).background(Color(0xFF23293A))) {
                                Box(Modifier.fillMaxWidth((s.total / maxShop).toFloat().coerceIn(0.03f, 1f)).fillMaxHeight().background(Color(0xFFF59E0B)))
                            }
                            if (isExp) {
                                YearlyStatsDrillDownCard("${s.name} • Yearly Count & Stats", s.orders) { expandedKey = null }
                            }
                        }
                    }
                }
            }

            // ================= TAB 4: ITEMS TREE (BIRYANI -> SUBCATEGORIES) =================
            VaultInsightTab.ITEMS -> {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Dish Groups → Subcategories (e.g. Biryani grouped together). Tap any group or item for yearly stats.",
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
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
                items(dishGroupStats, key = { it.id }) { grp ->
                    val isTreeOpen = expandedDishGroupId == grp.id
                    val isGrpStatsOpen = expandedKey == grp.id
                    val pct = ((grp.estimatedSpend / grand) * 100.0).roundToInt()

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF151922),
                        border = BorderStroke(if (isTreeOpen || isGrpStatsOpen) 1.3.dp else 0.8.dp, if (isTreeOpen || isGrpStatsOpen) grp.accent else Color(0xFF23293A)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            // Parent Dish Group Row (e.g. Biryani)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        expandedDishGroupId = if (isTreeOpen) null else grp.id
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
                                    Column {
                                        Text(grp.groupName, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                        Text(
                                            "${grp.totalQty} items • ${grp.orders.size} orders • $pct% • ${grp.subItems.size} varieties",
                                            color = Color(0xFF94A3B8),
                                            fontSize = 11.sp
                                        )
                                    }
                                }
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

                            // Quick button to view Yearly Stats for the entire Dish Group (e.g. All Biryani yearly count)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(99.dp)).background(Color(0xFF23293A))) {
                                    Box(Modifier.fillMaxWidth((grp.estimatedSpend / grand).toFloat().coerceIn(0.03f, 1f)).fillMaxHeight().background(grp.accent))
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = if (isGrpStatsOpen) "Hide Yearly" else "Yearly Stats",
                                    color = Color(0xFFA5B4FC),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clickable {
                                        expandedKey = if (isGrpStatsOpen) null else grp.id
                                    }
                                )
                            }

                            if (isGrpStatsOpen) {
                                YearlyStatsDrillDownCard("${grp.groupName} • Yearly Count & Stats", grp.orders) { expandedKey = null }
                            }

                            // Subcategory Items Tree underneath parent group
                            if (isTreeOpen && grp.subItems.isNotEmpty()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 10.dp, top = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    grp.subItems.take(25).forEach { sub ->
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
                                                            text = "↳ ${sub.name}",
                                                            color = Color(0xFFE2E8F0),
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = "${sub.qty}× ordered • $subPct% of ${grp.groupName}",
                                                            color = Color(0xFF94A3B8),
                                                            fontSize = 11.sp
                                                        )
                                                    }
                                                    Spacer(Modifier.width(8.dp))
                                                    Text(formatINR(sub.estimatedSpend), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                                }
                                                if (subOpen) {
                                                    YearlyStatsDrillDownCard("${sub.name} • Yearly Count & Stats", sub.orders) { expandedKey = null }
                                                }
                                            }
                                        }
                                    }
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
private fun YearlyStatsDrillDownCard(
    title: String,
    orders: List<VaultOrder>,
    onClose: () -> Unit
) {
    val yearly = remember(orders) { buildYearlyStats(orders) }
    val total = remember(orders) { orders.sumOf { it.amount } }
    val avg = if (orders.isNotEmpty()) total / orders.size else 0.0
    val maxAmt = remember(orders) { orders.maxOfOrNull { it.amount } ?: 0.0 }
    val minAmt = remember(orders) { orders.minOfOrNull { it.amount } ?: 0.0 }
    val peakMonth = remember(orders) {
        val mFmt = SimpleDateFormat("MMM yyyy", Locale.US)
        orders.groupBy { mFmt.format(Date(it.dateMillis)) }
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

            // Quick Stats Strip
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatMiniPill("Orders", "${orders.size}", Modifier.weight(1f))
                StatMiniPill("Avg", formatCompactINR(avg), Modifier.weight(1f))
                StatMiniPill("Max", formatCompactINR(maxAmt), Modifier.weight(1f))
                StatMiniPill("Min", formatCompactINR(minAmt), Modifier.weight(1f))
            }
            Text("Peak Month: $peakMonth", color = Color(0xFF94A3B8), fontSize = 11.sp)

            // Yearly Count + Spend Bars
            if (yearly.isNotEmpty()) {
                val maxYr = yearly.maxOfOrNull { it.total }?.coerceAtLeast(1.0) ?: 1.0
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    yearly.forEach { yb ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${yb.year} • ${yb.count} orders", color = Color(0xFFE2E8F0), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text("${formatINR(yb.total)} (avg ${formatCompactINR(yb.avg)})", color = Color(0xFF34D399), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(99.dp)).background(Color(0xFF23293A))) {
                                Box(Modifier.fillMaxWidth((yb.total / maxYr).toFloat().coerceIn(0.04f, 1f)).fillMaxHeight().background(Color(0xFF6366F1)))
                            }
                        }
                    }
                }
            }

            // Recent Matching Orders (top 6)
            orders.take(6).forEach { o ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF181D2B))
                        .padding(horizontal = 9.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(o.restaurant, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${o.platform} • ${formatShortDate(o.dateMillis)}", color = Color(0xFF94A3B8), fontSize = 10.sp)
                    }
                    Text(formatINR(o.amount), color = Color(0xFFFF6B6B), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (orders.size > 6) {
                Text("+ ${orders.size - 6} more orders", color = Color(0xFF818CF8), fontSize = 10.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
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
