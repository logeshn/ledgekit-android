package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitContrastColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitLetterSpacing
import com.ledgekit.app.ui.theme.LedgeKitTextStyles

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.VaultOrder
import com.ledgekit.app.ui.components.formatDateWithYear
import com.ledgekit.app.ui.components.formatINR
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

internal fun LazyListScope.itemsTreeTab(
    dishGroupStats: List<DishGroupStat>,
    itemSearchQuery: String,
    onItemSearchQueryChange: (String) -> Unit,
    expandedDishGroupId: String?,
    onExpandedDishGroupIdChange: (String?) -> Unit,
    expandedAllVarietiesGroupId: String?,
    onExpandedAllVarietiesGroupIdChange: (String?) -> Unit,
    expandedKey: String?,
    onExpandedKeyChange: (String?) -> Unit,
    onExportCsv: (String) -> Unit,
    onExportJson: (String) -> Unit
) {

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
                color = LedgeKitDesign.colors.textSecondary,
                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                fontWeight = FontWeight.SemiBold
            )
            InsightsSearchBar(
                query = itemSearchQuery,
                placeholder = "Search dishes (e.g. biryani, kaju, shawarma)…",
                onQueryChange = onItemSearchQueryChange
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
                    Text("Export CSV", fontSize = LedgeKitTextStyles.Caption5.fontSize)
                }
                FilledTonalButton(
                    onClick = { onExportJson(buildItemsTreeJson(dishGroupStats)) },
                    enabled = dishGroupStats.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export JSON", fontSize = LedgeKitTextStyles.Caption5.fontSize)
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
            color = LedgeKitDesign.colors.surfacePrimary,
            border = BorderStroke(if (isTreeOpen || isGrpStatsOpen) 1.3.dp else 0.8.dp, if (isTreeOpen || isGrpStatsOpen) grp.accent else LedgeKitDesign.colors.borderPrimary),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Parent Dish Group Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onExpandedDishGroupIdChange(if (expandedDishGroupId == grp.id) null else grp.id)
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
                                Text(grp.emoji, fontSize = LedgeKitTextStyles.Title2.fontSize)
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                grp.groupName,
                                color = LedgeKitDesign.colors.textPrimary,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                fontWeight = FontWeight.SemiBold,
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
                        Text(formatINR(grp.estimatedSpend), color = grp.accent, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                        Icon(
                            imageVector = if (isTreeOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = LedgeKitDesign.colors.textSecondary,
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
                    Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(99.dp)).background(LedgeKitDesign.colors.borderPrimary)) {
                        Box(Modifier.fillMaxWidth((grp.estimatedSpend / grand).toFloat().coerceIn(0.03f, 1f)).fillMaxHeight().background(grp.accent))
                    }
                    Spacer(Modifier.width(10.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isGrpStatsOpen) grp.accent.copy(alpha = 0.2f) else LedgeKitDesign.colors.surfaceSecondary,
                        modifier = Modifier.clickable {
                            onExpandedKeyChange(if (isGrpStatsOpen) null else grp.id)
                        }
                    ) {
                        Text(
                            text = if (isGrpStatsOpen) "Hide Yearly" else "Yearly Stats",
                            color = if (isGrpStatsOpen) grp.accent else LedgeKitDesign.colors.textInfo,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                if (isGrpStatsOpen) {
                    YearlyStatsDrillDownCard("${grp.groupName} • Yearly Breakdown", grp.orders) { onExpandedKeyChange(null) }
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
                                shape = RoundedCornerShape(8.dp),
                                color = LedgeKitDesign.colors.surfacePrimary,
                                border = BorderStroke(if (subOpen) 1.dp else 0.5.dp, if (subOpen) grp.accent else LedgeKitDesign.colors.borderPrimary),
                                modifier = Modifier.fillMaxWidth().clickable {
                                    onExpandedKeyChange(if (subOpen) null else sub.id)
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
                                                color = LedgeKitDesign.colors.textPrimary,
                                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${sub.qty}× ordered • ${sub.orders.size} orders • $subPct% of group",
                                                color = LedgeKitDesign.colors.textSecondary,
                                                fontSize = LedgeKitTextStyles.Micro.fontSize
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Text(formatINR(sub.estimatedSpend), color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                                    }
                                    if (subOpen) {
                                        YearlyStatsDrillDownCard("${sub.name} • Yearly Breakdown", sub.orders) { onExpandedKeyChange(null) }
                                    }
                                }
                            }
                        }

                        if (grp.subItems.size > 15 && query.isBlank()) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = LedgeKitDesign.colors.surfaceSecondary,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onExpandedAllVarietiesGroupIdChange(if (showAllSubs) null else grp.id)
                                    }
                            ) {
                                Text(
                                    text = if (showAllSubs) {
                                        "Show top 15 dishes"
                                    } else {
                                        "Show all ${grp.subItems.size} dishes (+${grp.subItems.size - 15} more)"
                                    },
                                    color = LedgeKitDesign.colors.textInfo,
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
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

internal fun LazyListScope.dishInflationTab(
    inflationStats: List<DishInflationStat>,
    priceSearchQuery: String,
    onPriceSearchQueryChange: (String) -> Unit,
    expandedKey: String?,
    onExpandedKeyChange: (String?) -> Unit
) {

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
                color = LedgeKitDesign.colors.textSecondary,
                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                fontWeight = FontWeight.SemiBold
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = LedgeKitDesign.colors.surfacePrimary,
                    border = BorderStroke(0.8.dp, LedgeKitDesign.colors.borderPrimary),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(Modifier.padding(11.dp)) {
                        Text("Tracked Dishes", color = LedgeKitDesign.colors.textSecondary, fontSize = LedgeKitTextStyles.MicroSm.fontSize)
                        Text("${inflationStats.size}", color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Body3.fontSize, fontWeight = FontWeight.SemiBold)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = LedgeKitDesign.colors.surfacePrimary,
                    border = BorderStroke(0.8.dp, LedgeKitDesign.colors.borderPrimary),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(Modifier.padding(11.dp)) {
                        Text("Avg Change", color = LedgeKitDesign.colors.textSecondary, fontSize = LedgeKitTextStyles.MicroSm.fontSize)
                        val sign = if (avgPct > 0.1) "+" else ""
                        Text(
                            "$sign${avgPct.roundToInt()}%",
                            color = if (avgPct > 1.0) LedgeKitDesign.colors.textError else if (avgPct < -1.0) LedgeKitDesign.colors.textSuccess else LedgeKitDesign.colors.textPrimary,
                            fontSize = LedgeKitTextStyles.Body3.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                if (topHike != null && topHike.pctChange > 0.5) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = LedgeKitDesign.colors.surfacePrimary,
                        border = BorderStroke(0.8.dp, CoreColors.Red500.copy(alpha = 0.45f)),
                        modifier = Modifier.weight(1.2f)
                    ) {
                        Column(Modifier.padding(11.dp)) {
                            Text("Biggest Hike", color = LedgeKitDesign.colors.textError, fontSize = LedgeKitTextStyles.MicroSm.fontSize)
                            Text(
                                "+${topHike.pctChange.roundToInt()}%",
                                color = LedgeKitDesign.colors.textError,
                                fontSize = LedgeKitTextStyles.Body3.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                topHike.dishName,
                                color = LedgeKitDesign.colors.textPrimary,
                                fontSize = LedgeKitTextStyles.MicroSm.fontSize,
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
                onQueryChange = onPriceSearchQueryChange
            )
        }
    }

    if (filteredInf.isEmpty()) {
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = LedgeKitDesign.colors.surfacePrimary,
                border = BorderStroke(0.8.dp, LedgeKitDesign.colors.borderPrimary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (inflationStats.isEmpty()) {
                        "Need at least 2 dated orders with itemized prices (e.g., Dish x1 (₹120)) from the same restaurant to track price changes."
                    } else {
                        "No tracked dishes match '$priceSearchQuery'."
                    },
                    color = LedgeKitDesign.colors.textSecondary,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    } else {
        items(filteredInf, key = { it.key }) { stat ->
            val isOpen = expandedKey == stat.key
            val badgeColor = when {
                stat.pctChange >= 1.0 -> CoreColors.Red500
                stat.pctChange <= -1.0 -> CoreColors.Green500
                else -> CoreColors.Grayscale500
            }
            val pctText = when {
                stat.pctChange >= 1.0 -> "+${stat.pctChange.roundToInt()}%"
                stat.pctChange <= -1.0 -> "${stat.pctChange.roundToInt()}%"
                else -> "0%"
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = LedgeKitDesign.colors.surfacePrimary,
                border = BorderStroke(if (isOpen) 1.dp else 0.7.dp, if (isOpen) badgeColor else LedgeKitDesign.colors.borderPrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onExpandedKeyChange(if (isOpen) null else stat.key) }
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
                                color = LedgeKitDesign.colors.textPrimary,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${stat.shopName} • ${stat.points.size} orders",
                                color = LedgeKitDesign.colors.textSecondary,
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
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
                                color = if (stat.pctChange >= 1.0) LedgeKitDesign.colors.textError else if (stat.pctChange <= -1.0) LedgeKitDesign.colors.textSuccess else LedgeKitDesign.colors.textPrimary,
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                fontWeight = FontWeight.SemiBold,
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
                            color = LedgeKitDesign.colors.textPrimary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        val deltaSign = if (stat.deltaRupees > 0.5) "+" else if (stat.deltaRupees < -0.5) "-" else ""
                        Text(
                            text = "$deltaSign${formatINR(kotlin.math.abs(stat.deltaRupees))}",
                            color = badgeColor,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (isOpen) {
                        HorizontalDivider(color = LedgeKitDesign.colors.borderPrimary, thickness = 0.7.dp)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            stat.points.reversed().forEach { pt ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = formatDateWithYear(pt.dateMillis),
                                        color = LedgeKitDesign.colors.textSecondary,
                                        fontSize = LedgeKitTextStyles.Micro.fontSize
                                    )
                                    Text(
                                        text = "${formatINR(pt.unitPrice)} / unit",
                                        color = LedgeKitDesign.colors.textPrimary,
                                        fontSize = LedgeKitTextStyles.Micro.fontSize,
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

internal fun LazyListScope.orderVaultWrappedTab(
    context: Context,
    insightsScope: CoroutineScope,
    availableWrappedYears: List<Int>,
    wrappedYear: Int,
    onWrappedYearChange: (Int) -> Unit,
    wrappedOrders: List<VaultOrder>,
    wrappedTotal: Double,
    wrappedAvg: Double,
    topShopEntry: List<VaultOrder>?,
    topDishPair: Map.Entry<String, Int>?,
    peakHour: Int?,
    topCity: String,
    topPlatform: Map.Entry<String, Int>?,
    biggestOrder: VaultOrder?,
    isSavingWrappedPng: Boolean,
    onSavingWrappedPngChange: (Boolean) -> Unit
) {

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
                        onClick = { onWrappedYearChange(0) },
                        label = { Text("All Time", fontSize = LedgeKitTextStyles.Caption5.fontSize) }
                    )
                }
                items(availableYears) { yr ->
                    FilterChip(
                        selected = wrappedYear == yr,
                        onClick = { onWrappedYearChange(yr) },
                        label = { Text("$yr", fontSize = LedgeKitTextStyles.Caption5.fontSize) }
                    )
                }
            }

            // Visual Shareable Wrapped Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(LedgeKitDesign.colors.surfacePrimary)
                    .border(1.dp, LedgeKitDesign.colors.borderPrimary, RoundedCornerShape(16.dp))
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
                                color = LedgeKitDesign.colors.textSuccess,
                                fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = LedgeKitLetterSpacing.Widest
                            )
                            Text(
                                text = periodLabel,
                                color = LedgeKitDesign.colors.textPrimary,
                                fontSize = LedgeKitTextStyles.Heading5.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = CoreColors.Green500.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, CoreColors.Green400)
                        ) {
                            Text(
                                text = foodiePersona,
                                color = LedgeKitDesign.colors.textSuccess,
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Hero spend + orders row
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = LedgeKitDesign.colors.surfaceSecondary,
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Text("TOTAL SPENT", color = LedgeKitDesign.colors.textInfo, fontSize = LedgeKitTextStyles.MicroSm.fontSize, fontWeight = FontWeight.SemiBold)
                                Text(formatINR(wrappedTotal), color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Title1.fontSize, fontWeight = FontWeight.SemiBold)
                                Text("Avg ${formatINR(wrappedAvg)} / order", color = LedgeKitDesign.colors.textSecondary, fontSize = LedgeKitTextStyles.Micro.fontSize)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = LedgeKitDesign.colors.surfaceSecondary,
                            modifier = Modifier.weight(0.75f)
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Text("ORDERS", color = LedgeKitDesign.colors.textSuccess, fontSize = LedgeKitTextStyles.MicroSm.fontSize, fontWeight = FontWeight.SemiBold)
                                Text("${wrappedOrders.size}", color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Title1.fontSize, fontWeight = FontWeight.SemiBold)
                                Text(topPlatform?.let { "${it.key} #1" } ?: "—", color = LedgeKitDesign.colors.textSecondary, fontSize = LedgeKitTextStyles.Micro.fontSize, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                            onSavingWrappedPngChange(true)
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
                                onSavingWrappedPngChange(false)
                                Toast.makeText(
                                    context,
                                    if (ok) "Saved $periodLabel PNG to Pictures/LedgeKit!" else "Could not save Wrapped PNG",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CoreColors.Green500),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(44.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, tint = LedgeKitContrastColors.OnBrightGreen, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Save Wrapped PNG to Gallery", color = LedgeKitContrastColors.OnBrightGreen, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
