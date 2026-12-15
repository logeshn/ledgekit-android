package com.ledgekit.app.ui.screens

import com.ledgekit.app.data.LedgerQueries
import com.ledgekit.app.data.Money

import com.ledgekit.app.ui.theme.D3Colors

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
    val insightsScope = rememberCoroutineScope()
    var isSavingWrappedPng by remember { mutableStateOf(false) }
    var shopSearchQuery by rememberSaveable { mutableStateOf("") }
    var priceSearchQuery by rememberSaveable { mutableStateOf("") }
    var wrappedYear by rememberSaveable { mutableIntStateOf(0) } // 0 = All Time
    var itemSearchQuery by rememberSaveable { mutableStateOf("") }
    var showAllShops by remember { mutableStateOf(false) }

    val totalSpend = remember(orders) { Money.fromPaise(orders.sumOf { Money.toPaise(it.amount) }) }
    val avgOrder = if (orders.isNotEmpty()) totalSpend / orders.size else 0.0
    val yearlyAll = remember(orders) { buildYearlyStats(orders) }

    val byPlatform = remember(orders) {
        orders.groupBy { it.platform }
            .map { (p, list) -> Triple(p, list, Money.fromPaise(list.sumOf { Money.toPaise(it.amount) })) }
            .sortedByDescending { it.third }
    }

    val districtStats = remember(orders) {
        orders.groupBy { OrderVaultStore.inferDistrict(it) }
            .map { (dist, list) ->
                val topShop = list.groupBy { it.restaurant }
                    .maxByOrNull { it.value.sumOf { o -> Money.toPaise(o.amount) } }?.key ?: "—"
                DistrictStat(dist, list.sortedByDescending { it.dateMillis }, Money.fromPaise(list.sumOf { Money.toPaise(it.amount) }), topShop)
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
                total = Money.fromPaise(list.sumOf { Money.toPaise(it.amount) })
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
            val byDay = sorted.groupBy { LedgerQueries.localDateOf(it.third.dateMillis).toEpochDay() }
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

    val availableWrappedYears = remember(yearlyAll) { yearlyAll.map { it.year } }
    val wrappedOrders = remember(orders, wrappedYear) {
        if (wrappedYear == 0) orders
        else orders.filter { o ->
            o.hasValidDate && o.dateMillis > 0L &&
                Instant.ofEpochMilli(o.dateMillis).atZone(ZoneId.systemDefault()).year == wrappedYear
        }
    }
    val wrappedTotal = remember(wrappedOrders) { Money.fromPaise(wrappedOrders.sumOf { Money.toPaise(it.amount) }) }
    val wrappedAvg = if (wrappedOrders.isNotEmpty()) wrappedTotal / wrappedOrders.size else 0.0
    val topShopEntry = remember(wrappedOrders) {
        wrappedOrders.filter { it.restaurant.isNotBlank() }
            .groupBy { normalizeShopKey(it.restaurant) }
            .values
            .maxByOrNull { it.size }
    }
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
    val peakHour = remember(wrappedOrders) {
        wrappedOrders.filter { it.hasValidDate && it.hasTimeComponent && it.dateMillis > 0L }
            .groupBy { Instant.ofEpochMilli(it.dateMillis).atZone(ZoneId.systemDefault()).hour }
            .maxByOrNull { it.value.size }?.key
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

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(D3Colors.DarkBgApp),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (orders.isEmpty()) {
            item {
                Surface(shape = RoundedCornerShape(16.dp), color = D3Colors.DarkBgCard, modifier = Modifier.fillMaxWidth()) {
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
                        color = D3Colors.DarkBgCard,
                        border = BorderStroke(if (isAllExpanded) 1.4.dp else 0.8.dp, if (isAllExpanded) D3Colors.SignalPrimary else D3Colors.DarkBorderStrong),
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
                        color = D3Colors.DarkBgCard,
                        border = BorderStroke(0.8.dp, D3Colors.DarkBorderStrong),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("Avg Order • Top District", color = Color(0xFF94A3B8), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                            Text(formatINR(avgOrder), color = D3Colors.SignalBright, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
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
                        color = if (isSel) D3Colors.SignalPrimary else D3Colors.DarkBgCard,
                        border = BorderStroke(1.dp, if (isSel) D3Colors.SignalBright else D3Colors.DarkBorderStrong),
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
                            Instant.ofEpochMilli(it.dateMillis).atZone(ZoneId.systemDefault()).year == yb.year
                        }.sortedByDescending { it.dateMillis }
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = D3Colors.DarkBgCard,
                        border = BorderStroke(if (isExp) 1.3.dp else 0.7.dp, if (isExp) D3Colors.SignalPrimary else D3Colors.DarkBorderStrong),
                        modifier = Modifier.fillMaxWidth().clickable { expandedKey = if (isExp) null else key }
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    Text("${yb.year}", color = D3Colors.DarkTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                    Text("${yb.count} orders • Avg ${formatINR(yb.avg)}", color = Color(0xFF94A3B8), fontSize = 11.sp)
                                }
                                Text(formatINR(yb.total), color = Color(0xFFFF6B6B), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                            }
                            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)).background(D3Colors.DarkBorderStrong)) {
                                Box(Modifier.fillMaxWidth((yb.total / maxYr).toFloat().coerceIn(0.03f, 1f)).fillMaxHeight().background(D3Colors.SignalBright))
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
                        color = D3Colors.DarkBgCard,
                        border = BorderStroke(if (isExp) 1.3.dp else 0.7.dp, if (isExp) pAccent else D3Colors.DarkBorderStrong),
                        modifier = Modifier.fillMaxWidth().clickable { expandedKey = if (isExp) null else key }
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(Modifier.size(10.dp).clip(CircleShape).background(pAccent))
                                    Column {
                                        Text(plat, color = D3Colors.DarkTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                        Text("${list.size} orders • $pct% share", color = Color(0xFF94A3B8), fontSize = 11.sp)
                                    }
                                }
                                Text(formatINR(sum), color = D3Colors.DarkTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            }
                            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)).background(D3Colors.DarkBorderStrong)) {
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
                        color = D3Colors.DarkBgCard,
                        border = BorderStroke(if (isExp) 1.3.dp else 0.7.dp, if (isExp) Color(0xFF10B981) else D3Colors.DarkBorderStrong),
                        modifier = Modifier.fillMaxWidth().clickable { expandedKey = if (isExp) null else key }
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("📍 ${d.name}", color = D3Colors.DarkTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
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
                            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)).background(D3Colors.DarkBorderStrong)) {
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
                        color = D3Colors.DarkBgCard,
                        border = BorderStroke(if (isExp) 1.3.dp else 0.7.dp, if (isExp) Color(0xFFF59E0B) else D3Colors.DarkBorderStrong),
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
                                        color = if (idx < 3 && shopSearchQuery.isBlank()) Color(0xFFF59E0B).copy(alpha = 0.2f) else D3Colors.DarkBgElevated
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
                                        Text(s.name, color = D3Colors.DarkTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                            Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(99.dp)).background(D3Colors.DarkBorderStrong)) {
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
                val grand = Money.fromPaise(dishGroupStats.sumOf { Money.toPaise(it.estimatedSpend) }).coerceAtLeast(1.0)
                items(filteredGroups, key = { it.id }) { grp ->
                    val isTreeOpen = expandedDishGroupId == grp.id || query.isNotBlank()
                    val isGrpStatsOpen = expandedKey == grp.id
                    val showAllSubs = expandedAllVarietiesGroupId == grp.id || query.isNotBlank()
                    val pct = ((grp.estimatedSpend / grand) * 100.0).roundToInt()

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = D3Colors.DarkBgCard,
                        border = BorderStroke(if (isTreeOpen || isGrpStatsOpen) 1.3.dp else 0.8.dp, if (isTreeOpen || isGrpStatsOpen) grp.accent else D3Colors.DarkBorderStrong),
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
                                            color = D3Colors.DarkTextPrimary,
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
                                Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(99.dp)).background(D3Colors.DarkBorderStrong)) {
                                    Box(Modifier.fillMaxWidth((grp.estimatedSpend / grand).toFloat().coerceIn(0.03f, 1f)).fillMaxHeight().background(grp.accent))
                                }
                                Spacer(Modifier.width(10.dp))
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isGrpStatsOpen) grp.accent.copy(alpha = 0.2f) else D3Colors.DarkBgElevated,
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
                                            color = D3Colors.DarkBgCard,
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
                                                    Text(formatINR(sub.estimatedSpend), color = D3Colors.DarkTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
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
                                            color = D3Colors.DarkBgElevated,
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
                                color = D3Colors.DarkBgCard,
                                border = BorderStroke(0.8.dp, D3Colors.DarkBorderStrong),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(Modifier.padding(11.dp)) {
                                    Text("Tracked Dishes", color = Color(0xFF94A3B8), fontSize = 10.sp)
                                    Text("${inflationStats.size}", color = D3Colors.DarkTextPrimary, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = D3Colors.DarkBgCard,
                                border = BorderStroke(0.8.dp, D3Colors.DarkBorderStrong),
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
                                    color = D3Colors.DarkBgCard,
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
                            color = D3Colors.DarkBgCard,
                            border = BorderStroke(0.8.dp, D3Colors.DarkBorderStrong),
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
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = D3Colors.DarkBgCard,
                            border = BorderStroke(if (isOpen) 1.dp else 0.7.dp, if (isOpen) badgeColor else D3Colors.DarkBorderStrong),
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
                                            color = D3Colors.DarkTextPrimary,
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
                                        text = "${formatINR(stat.firstPrice)} (${DateTimeFormatters.formatMonthYear(stat.firstDateMillis)})  →  ${formatINR(stat.latestPrice)} (${DateTimeFormatters.formatMonthYear(stat.latestDateMillis)})",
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
                                    HorizontalDivider(color = D3Colors.DarkBorderStrong, thickness = 0.7.dp)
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
                                                    color = D3Colors.DarkTextPrimary,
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
                val availableYears = availableWrappedYears
                val topShopName = topShopEntry?.firstOrNull()?.restaurant ?: "—"
                val topShopCount = topShopEntry?.size ?: 0
                val topShopSpend = topShopEntry?.let { Money.fromPaise(it.sumOf { o -> Money.toPaise(o.amount) }) } ?: 0.0
                val topDishName = topDishPair?.key ?: "—"
                val topDishCount = topDishPair?.value ?: 0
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
                                .clip(RoundedCornerShape(16.dp))
                                .background(D3Colors.DarkBgCard)
                                .border(1.dp, D3Colors.DarkBorderStrong, RoundedCornerShape(16.dp))
                                .padding(16.dp)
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
                                            color = D3Colors.DarkTextPrimary,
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
                                        color = D3Colors.DarkBgElevated,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(Modifier.padding(12.dp)) {
                                            Text("TOTAL SPENT", color = Color(0xFFA5B4FC), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            Text(formatINR(wrappedTotal), color = D3Colors.DarkTextPrimary, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                                            Text("Avg ${formatINR(wrappedAvg)} / order", color = D3Colors.DarkTextSecondary, fontSize = 11.sp)
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = D3Colors.DarkBgElevated,
                                        modifier = Modifier.weight(0.75f)
                                    ) {
                                        Column(Modifier.padding(12.dp)) {
                                            Text("ORDERS", color = Color(0xFF6EE7B7), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            Text("${wrappedOrders.size}", color = D3Colors.DarkTextPrimary, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                                            Text(topPlatform?.let { "${it.key} #1" } ?: "—", color = D3Colors.DarkTextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }

                                WrappedStatRow("🏆 #1 Restaurant", topShopName, if (topShopCount > 0) "$topShopCount orders • ${formatINR(topShopSpend)}" else "")
                                WrappedStatRow("🍽️ Most Ordered Dish", topDishName, if (topDishCount > 0) "Ordered $topDishCount times" else "")
                                WrappedStatRow("⏰ Peak Ordering Hour", peakHourLabel, foodiePersona)
                                WrappedStatRow("📍 Top City", topCity, biggestOrder?.let { "Biggest order: ${formatINR(it.amount)} at ${it.restaurant}" } ?: "")

                                Button(
                                    enabled = !isSavingWrappedPng,
                                    onClick = {
                                        if (isSavingWrappedPng) return@Button
                                        isSavingWrappedPng = true
                                        val totalSpendStr = formatINR(wrappedTotal)
                                        val orderCnt = wrappedOrders.size
                                        val avgOrderStr = formatINR(wrappedAvg)
                                        val topShopSubStr = if (topShopCount > 0) "$topShopCount orders • ${formatINR(topShopSpend)}" else ""
                                        val topDishSubStr = if (topDishCount > 0) "Ordered $topDishCount times" else ""
                                        val topPlatformStr = topPlatform?.let { "${it.key} (${it.value} orders)" } ?: "—"
                                        insightsScope.launch {
                                            val ok = withContext(Dispatchers.IO) {
                                                saveWrappedCardPng(
                                                    context = context,
                                                    periodLabel = periodLabel,
                                                    persona = foodiePersona,
                                                    totalSpend = totalSpendStr,
                                                    orderCount = orderCnt,
                                                    avgOrder = avgOrderStr,
                                                    topShop = topShopName,
                                                    topShopSub = topShopSubStr,
                                                    topDish = topDishName,
                                                    topDishSub = topDishSubStr,
                                                    peakHour = peakHourLabel,
                                                    topCity = topCity,
                                                    topPlatform = topPlatformStr
                                                )
                                            }
                                            isSavingWrappedPng = false
                                            Toast.makeText(
                                                context,
                                                if (ok) "Saved $periodLabel PNG to Pictures/LedgeKit!" else "Could not save Wrapped PNG",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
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

