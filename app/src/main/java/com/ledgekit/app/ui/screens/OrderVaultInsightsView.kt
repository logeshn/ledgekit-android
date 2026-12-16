package com.ledgekit.app.ui.screens

import com.ledgekit.app.data.LedgerQueries
import com.ledgekit.app.data.Money

import androidx.compose.animation.animateContentSize
import com.ledgekit.app.ui.components.TactileAnimatedBreakdownBar
import com.ledgekit.app.ui.components.TactileSegmentedDotRow
import com.ledgekit.app.ui.theme.D3SpringPreset
import com.ledgekit.app.ui.theme.D3Springs
import com.ledgekit.app.ui.components.TactileFloatingPillBadge
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.theme.D3Colors
import com.ledgekit.app.ui.theme.LedgeKitDesign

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
                        color = LedgeKitDesign.colors.textSecondary,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
            return@LazyColumn
        }

        // Top Clickable Sky-Blue Velocity Spending Hero
        item {
            val isAllExpanded = expandedKey == "hero_all"
            val heroInk = TactileVelocityTokens.skyHeroInk()
            val heroMuted = TactileVelocityTokens.skyHeroMutedInk()
            val ovCs = LedgeKitDesign.colors
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color.Transparent,
                    border = BorderStroke(if (isAllExpanded) 1.5.dp else 1.dp, TactileVelocityTokens.skyHeroBorder()),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(TactileVelocityTokens.skyHeroBrush())
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateContentSize(D3Springs.spec(D3SpringPreset.SETTLE)),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("OrderVault Insights", color = heroInk, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
                                TactileSegmentedDotRow(
                                    filledCount = orders.map { it.platform }.distinct().size,
                                    totalCount = 4,
                                    filledColor = TactileVelocityTokens.royalBlueCta,
                                    emptyBorderColor = heroMuted.copy(alpha = 0.45f),
                                    dotSize = 7.dp
                                )
                            }
                            TactileFloatingPillBadge(
                                text = "${orders.size} orders • ${yearlyAll.size} yrs",
                                containerColor = TactileVelocityTokens.royalFrostedPillBg(),
                                contentColor = TactileVelocityTokens.softIceBlueInk(),
                                contentColor = heroInk
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = TactileVelocityTokens.skyInnerCardBg(),
                                modifier = Modifier.weight(1f).clickable {
                                    expandedKey = if (isAllExpanded) null else "hero_all"
                                }
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Total Spend (Tap)", color = ovCs.textTertiary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                    Text(formatINR(totalSpend), color = Color(0xFFEF4444), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = TactileVelocityTokens.skyInnerCardBg(),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Avg • ${districtStats.firstOrNull()?.name ?: "—"}", color = ovCs.textTertiary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(formatINR(avgOrder), color = TactileVelocityTokens.royalBlueCta, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }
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

        // Sub-Tab Switcher: Dark-Ink Tactile Segmented Pills
        item {
            val tabCs = LedgeKitDesign.colors
            LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                items(VaultInsightTab.entries) { tab ->
                    val isSel = activeTab == tab
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isSel) TactileVelocityTokens.royalBlueCta else tabCs.surfacePrimary,
                        border = BorderStroke(1.dp, if (isSel) TactileVelocityTokens.royalBlueCta else tabCs.borderPrimary),
                        modifier = Modifier.clickable {
                            activeTabName = tab.name
                            expandedKey = null
                        }
                    ) {
                        Text(
                            text = tab.label,
                            color = if (isSel) Color.White else tabCs.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        when (activeTab) {
            // ================= TAB 1: YEARLY & PLATFORMS =================
            VaultInsightTab.OVERVIEW -> {
                item {
                    Text("Yearly Spend & Count (tap any year)", color = LedgeKitDesign.colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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
                                    Text("${yb.count} orders • Avg ${formatINR(yb.avg)}", color = LedgeKitDesign.colors.textSecondary, fontSize = 11.sp)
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
                    Text("Spend by Platform (tap for yearly stats)", color = LedgeKitDesign.colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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
                                        Text("${list.size} orders • $pct% share", color = LedgeKitDesign.colors.textSecondary, fontSize = 11.sp)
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
                    Text("District Breakdown (tap any district for yearly count & orders)", color = LedgeKitDesign.colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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
                                        color = LedgeKitDesign.colors.textSecondary,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(formatINR(d.total), color = LedgeKitDesign.colors.textSuccess, fontSize = 15.sp, fontWeight = FontWeight.Bold)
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
                            color = LedgeKitDesign.colors.textSecondary,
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
                                            color = if (idx < 3 && shopSearchQuery.isBlank()) LedgeKitDesign.colors.textWarning else LedgeKitDesign.colors.textSecondary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(s.name, color = D3Colors.DarkTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${s.platforms.joinToString("/")} • ${s.orders.size} orders • Avg ${formatCompactINR(avg)}",
                                            color = LedgeKitDesign.colors.textSecondary,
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
            VaultInsightTab.ITEMS -> itemsTreeTab(
                dishGroupStats = dishGroupStats,
                itemSearchQuery = itemSearchQuery,
                onItemSearchQueryChange = { itemSearchQuery = it },
                expandedDishGroupId = expandedDishGroupId,
                onExpandedDishGroupIdChange = { expandedDishGroupId = it },
                expandedAllVarietiesGroupId = expandedAllVarietiesGroupId,
                onExpandedAllVarietiesGroupIdChange = { expandedAllVarietiesGroupId = it },
                expandedKey = expandedKey,
                onExpandedKeyChange = { expandedKey = it },
                onExportCsv = onExportCsv,
                onExportJson = onExportJson
            )

            // ================= TAB 5: DISH PRICE INFLATION TRACKER =================
            VaultInsightTab.PRICES -> dishInflationTab(
                inflationStats = inflationStats,
                priceSearchQuery = priceSearchQuery,
                onPriceSearchQueryChange = { priceSearchQuery = it },
                expandedKey = expandedKey,
                onExpandedKeyChange = { expandedKey = it }
            )

            // ================= TAB 6: ORDERVAULT WRAPPED =================
            VaultInsightTab.WRAPPED -> orderVaultWrappedTab(
                context = context,
                insightsScope = insightsScope,
                availableWrappedYears = availableWrappedYears,
                wrappedYear = wrappedYear,
                onWrappedYearChange = { wrappedYear = it },
                wrappedOrders = wrappedOrders,
                wrappedTotal = wrappedTotal,
                wrappedAvg = wrappedAvg,
                topShopEntry = topShopEntry,
                topDishPair = topDishPair,
                peakHour = peakHour,
                topCity = topCity,
                topPlatform = topPlatform,
                biggestOrder = biggestOrder,
                isSavingWrappedPng = isSavingWrappedPng,
                onSavingWrappedPngChange = { isSavingWrappedPng = it }
            )
        }

        item { Spacer(Modifier.height(36.dp)) }
    }
}

