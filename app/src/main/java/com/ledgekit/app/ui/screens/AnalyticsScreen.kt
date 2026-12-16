package com.ledgekit.app.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import com.ledgekit.app.ui.components.TactileAnimatedBreakdownBar
import com.ledgekit.app.ui.components.TactileCircularProgressRing
import com.ledgekit.app.ui.components.TactileFloatingPillBadge
import com.ledgekit.app.ui.theme.D3SpringPreset
import com.ledgekit.app.ui.theme.D3Springs
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.theme.D3Colors
import com.ledgekit.app.ui.theme.LedgeKitDesign

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.CategoryEmojiHelper
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.InsightsEngine
import com.ledgekit.app.data.LedgerQueries
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.effectiveAmountPaise
import com.ledgekit.app.ui.components.formatCompactINR
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.components.formatShortDate
import com.ledgekit.app.viewmodel.FinanceUiState
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class InsightRange(val label: String, val days: Int?) {
    THIS_MONTH("This Month", null),
    DAYS_7("Last 7 days", 7),
    DAYS_30("Last 30 days", 30),
    DAYS_90("Last 90 days", 90),
    YEAR_1("Last 365 days", 365),
    ALL("All Time", null)
}

private data class SubcategoryTreeNode(
    val id: String,
    val name: String,
    val emoji: String,
    val amount: Double,
    val pctOfCategory: Int,
    val txCount: Int,
    val txs: List<TransactionEntity>
)

private data class CategoryTreeNode(
    val id: String,
    val name: String,
    val emoji: String,
    val amount: Double,
    val pctOfOutgoing: Int,
    val ringFraction: Float,
    val txCount: Int,
    val txs: List<TransactionEntity>,
    val subcategories: List<SubcategoryTreeNode>
)

@Composable
fun AnalyticsScreen(
    state: FinanceUiState,
    loadSqlPeriodTotals: (suspend (Long, Long, Long?) -> Pair<Long, Long>)? = null
) {
    var selectedRange by remember { mutableStateOf(InsightRange.ALL) }
    var excludeFixed by remember { mutableStateOf(false) }
    var activeTab by remember { mutableIntStateOf(0) } // 0=Overview, 1=Category Tree, 2=Food & Online, 3=Habits & Sim, 4=Health & Forecast
    var expandedTileId by remember { mutableStateOf<String?>(null) }

    // What-If Simulator Sliders
    var cutOnlinePct by remember { mutableFloatStateOf(30f) }
    var cutSnacksPct by remember { mutableFloatStateOf(20f) }
    var cutShopPct by remember { mutableFloatStateOf(15f) }

    // Wallet-Scoped P&L Mode (null = primary-currency wallets, or specific wallet like Kulfi Business / Expense Tracker)
    var insightsWalletId by remember(state.selectedWalletId) { mutableStateOf(state.selectedWalletId) }
    val activeCurrencySymbol = remember(insightsWalletId, state.wallets) {
        state.wallets.firstOrNull { it.id == insightsWalletId }?.currencySymbol?.ifBlank { null }
            ?: LedgerQueries.primaryCurrencySymbol(state.wallets)
    }
    fun formatINR(amount: Double): String =
        com.ledgekit.app.ui.components.formatINR(amount, activeCurrencySymbol)
    val scopedTransactions = remember(state.transactions, state.wallets, insightsWalletId) {
        LedgerQueries.scopeTransactions(
            transactions = state.transactions,
            wallets = state.wallets,
            selectedWalletId = insightsWalletId,
            includeIncomingTransfers = false
        )
    }

    val nowMillis = System.currentTimeMillis()
    val todayKey = DateTimeFormatters.formatIsoDate(nowMillis)
    val activeRange = remember(selectedRange, todayKey) {
        when (selectedRange) {
            InsightRange.THIS_MONTH -> LedgerQueries.currentCalendarMonth(nowMillis)
            InsightRange.ALL -> LedgerQueries.allTime(nowMillis)
            else -> LedgerQueries.rollingDays(selectedRange.days ?: 30, nowMillis)
        }
    }

    val intel = remember(scopedTransactions, state.categories, selectedRange, activeRange, excludeFixed, activeCurrencySymbol, todayKey) {
        InsightsEngine.compute(
            transactions = scopedTransactions,
            categories = state.categories,
            rangeDays = selectedRange.days,
            excludeFixed = excludeFixed,
            nowMillis = nowMillis,
            rangeOverride = activeRange,
            currencySymbol = activeCurrencySymbol
        )
    }

    val catMap = remember(state.categories) { state.categories.associateBy { it.id } }

    // Direct Room SQL SUM aggregates in exact integer paise for selected period + wallet
    var sqlPeriodTotalsPaise by remember(activeRange, insightsWalletId, state.transactions, todayKey) {
        mutableStateOf<Pair<Long, Long>?>(null)
    }
    LaunchedEffect(activeRange, insightsWalletId, state.transactions, loadSqlPeriodTotals, todayKey) {
        if (loadSqlPeriodTotals != null) {
            sqlPeriodTotalsPaise = runCatching {
                loadSqlPeriodTotals(activeRange.startInclusive, activeRange.endExclusive, insightsWalletId)
            }.getOrNull()
        } else {
            sqlPeriodTotalsPaise = null
        }
    }

    // Wallet-scoped P&L metrics for selected range (exact integer paise until UI display;
    // when excludeFixed is on, expenses match the filtered category tree & InsightsEngine via LedgerQueries)
    val pnlSummary = remember(scopedTransactions, state.categories, activeRange, excludeFixed, sqlPeriodTotalsPaise, todayKey) {
        val incomePaise = sqlPeriodTotalsPaise?.first
            ?: LedgerQueries.incomePaise(scopedTransactions, activeRange, nowMillis = nowMillis)
        val expensePaise = if (excludeFixed) {
            LedgerQueries.expenseByCategoryPaise(
                transactions = scopedTransactions,
                categories = state.categories,
                range = activeRange,
                excludeFixed = true,
                nowMillis = nowMillis
            ).values.sum()
        } else {
            sqlPeriodTotalsPaise?.second
                ?: LedgerQueries.expensePaise(scopedTransactions, activeRange, nowMillis = nowMillis)
        }
        val netPaise = incomePaise - expensePaise
        val marginPct = if (incomePaise > 0L) ((netPaise.toDouble() / incomePaise.toDouble()) * 100.0).roundToInt() else null
        Triple(Money.fromPaise(incomePaise), Money.fromPaise(expensePaise), Pair(Money.fromPaise(netPaise), marginPct))
    }

    // Filtered expense transactions matching current range + excludeFixed for inline drill-downs
    val rangeExpenseTxs = remember(scopedTransactions, activeRange, excludeFixed, catMap, todayKey) {
        scopedTransactions.filter { tx ->
            if (!LedgerQueries.isCounted(tx, nowMillis = nowMillis) || tx.type != TxType.EXPENSE || tx.dateMillis !in activeRange) {
                return@filter false
            }
            if (excludeFixed) {
                val c = catMap[tx.categoryId]
                val cName = c?.name.orEmpty()
                val pName = c?.parentCategoryId?.let { catMap[it]?.name } ?: cName
                if (LedgerQueries.isFixedExpenseCategory(pName, cName)) {
                    return@filter false
                }
            }
            true
        }
    }

    // Hierarchical Category -> Subcategory Tree (exact paise)
    val categoryTree = remember(rangeExpenseTxs, catMap) {
        val totalExpPaise = rangeExpenseTxs.sumOf { it.effectiveAmountPaise }
        val groupedByParent = rangeExpenseTxs.groupBy { tx ->
            val c = catMap[tx.categoryId]
            c?.parentCategoryId ?: tx.categoryId
        }
        groupedByParent.map { (parentId, parentList) ->
            val pCat = catMap[parentId]
            val pName = pCat?.name ?: "Other"
            val pSumPaise = parentList.sumOf { it.effectiveAmountPaise }
            val pSum = Money.fromPaise(pSumPaise)
            val pFrac = if (totalExpPaise > 0L) (pSumPaise.toDouble() / totalExpPaise.toDouble()).toFloat() else 0f
            val pPct = (pFrac * 100f).roundToInt()

            val subGroups = parentList
                .filter { tx -> catMap[tx.categoryId]?.parentCategoryId != null }
                .groupBy { it.categoryId }

            val subNodes = subGroups.map { (subId, subList) ->
                val sCat = catMap[subId]
                val sName = sCat?.name ?: "Subcategory"
                val sSumPaise = subList.sumOf { it.effectiveAmountPaise }
                val sSum = Money.fromPaise(sSumPaise)
                val sPct = if (pSumPaise > 0L) ((sSumPaise.toDouble() / pSumPaise.toDouble()) * 100.0).roundToInt() else 0
                SubcategoryTreeNode(
                    id = "tree_sub_${parentId}_$subId",
                    name = sName,
                    emoji = CategoryEmojiHelper.emojiFor(sName, pName, false),
                    amount = sSum,
                    pctOfCategory = sPct,
                    txCount = subList.size,
                    txs = subList.sortedByDescending { it.dateMillis }
                )
            }.sortedByDescending { it.amount }

            CategoryTreeNode(
                id = "tree_cat_$parentId",
                name = pName,
                emoji = CategoryEmojiHelper.emojiFor(pName, null, false),
                amount = pSum,
                pctOfOutgoing = pPct,
                ringFraction = pFrac.coerceIn(0.03f, 1f),
                txCount = parentList.size,
                txs = parentList.sortedByDescending { it.dateMillis },
                subcategories = subNodes
            )
        }.sortedByDescending { it.amount }
    }

    val activeWalletName = remember(insightsWalletId, state.wallets) {
        state.wallets.firstOrNull { it.id == insightsWalletId }?.name ?: "All Wallets • Intelligence"
    }

    val cs = LedgeKitDesign.colors
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.background),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Tactile Sky-Blue Velocity Insights Hero + Range Pills + Section Tabs
        item {
            val heroInk = TactileVelocityTokens.skyHeroInk()
            val heroMuted = TactileVelocityTokens.skyHeroMutedInk()
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, TactileVelocityTokens.skyHeroBorder()),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(TactileVelocityTokens.skyHeroBrush())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = activeWalletName,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = heroInk,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${intel.txCount} expenses • ${intel.activeDays} active days",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = heroMuted
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (excludeFixed) Color.White else TactileVelocityTokens.royalFrostedPillBg(),
                                modifier = Modifier.clickable { excludeFixed = !excludeFixed }
                            ) {
                                Text(
                                    text = if (excludeFixed) "Excl. Rent/Biz ✓" else "Excl. Rent/Biz",
                                    color = if (excludeFixed) TactileVelocityTokens.limeActiveDayText() else heroInk,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                // Wallet Scope Switcher (Personal vs Business P&L Mode)
                if (state.wallets.size > 1) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = insightsWalletId == null,
                                onClick = {
                                    insightsWalletId = null
                                    expandedTileId = null
                                },
                                label = { Text("All Wallets", fontSize = 11.sp, fontWeight = if (insightsWalletId == null) FontWeight.Bold else FontWeight.Normal) }
                            )
                        }
                        items(state.wallets, key = { "iw_${it.id}" }) { w ->
                            val isSel = insightsWalletId == w.id
                            FilterChip(
                                selected = isSel,
                                onClick = {
                                    insightsWalletId = w.id
                                    expandedTileId = null
                                },
                                label = { Text(w.name, fontSize = 11.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal) }
                            )
                        }
                    }
                }

                // Date Range Filter Pills
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(InsightRange.entries) { r ->
                        FilterChip(
                            selected = selectedRange == r,
                            onClick = {
                                selectedRange = r
                                expandedTileId = null
                            },
                            label = { Text(r.label, fontSize = 12.sp) }
                        )
                    }
                }

                // 5 Clean Tactile Dark-Ink Segmented Navigation Pills
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val tabs = listOf("Overview", "Category Tree", "Food & Online", "Habits & Sim", "Health & Forecast")
                    items(tabs.indices.toList()) { idx ->
                        val isSel = activeTab == idx
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isSel) TactileVelocityTokens.royalBlueCta else cs.surfacePrimary,
                            border = BorderStroke(1.dp, if (isSel) TactileVelocityTokens.royalBlueCta else cs.borderPrimary),
                            modifier = Modifier.clickable {
                                activeTab = idx
                                expandedTileId = null
                            }
                        ) {
                            Text(
                                text = tabs[idx],
                                color = if (isSel) Color.White else cs.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        }

        when (activeTab) {
            // ================= TAB 0: OVERVIEW =================
            0 -> {
                // Wallet-Scoped P&L / Cashflow Summary Card
                item {
                    val pnlIncome = pnlSummary.first
                    val pnlExpense = pnlSummary.second
                    val pnlNet = pnlSummary.third.first
                    val pnlMargin = pnlSummary.third.second
                    val isBizWallet = activeWalletName.contains("business", ignoreCase = true) ||
                        activeWalletName.contains("kulfi", ignoreCase = true) ||
                        activeWalletName.contains("shop", ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = cs.surfacePrimary,
                        border = BorderStroke(1.dp, if (pnlNet >= 0.0) Color(0xFF10B981).copy(alpha = 0.45f) else Color(0xFFEF4444).copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = if (isBizWallet) "$activeWalletName • P&L" else "$activeWalletName • Cashflow",
                                        color = cs.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (pnlMargin != null) {
                                        Text(
                                            text = if (isBizWallet) "Net margin $pnlMargin%" else "Savings rate $pnlMargin%",
                                            color = if (pnlMargin >= 0) Color(0xFF10B981) else Color(0xFFEF4444),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                if (pnlMargin != null) {
                                    TactileCircularProgressRing(
                                        progress = (pnlMargin.toFloat() / 100f).coerceIn(0f, 1f),
                                        size = 48.dp,
                                        strokeWidth = 5.dp,
                                        activeColor = if (pnlMargin >= 0) Color(0xFF10B981) else Color(0xFFEF4444),
                                        trackColor = cs.surfaceSecondary,
                                        labelColor = cs.textPrimary,
                                        labelOverride = "${pnlMargin}%"
                                    )
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(if (isBizWallet) "Revenue" else "Income", color = LedgeKitDesign.colors.textSecondary, fontSize = 11.sp)
                                    Text(formatINR(pnlIncome), color = LedgeKitDesign.colors.textSuccess, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(if (isBizWallet) "Costs" else "Expenses", color = LedgeKitDesign.colors.textSecondary, fontSize = 11.sp)
                                    Text(formatINR(pnlExpense), color = LedgeKitDesign.colors.textError, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(if (isBizWallet) "Net Profit" else "Net", color = LedgeKitDesign.colors.textSecondary, fontSize = 11.sp)
                                    val prefix = if (pnlNet > 0.0) "+" else if (pnlNet < 0.0) "-" else ""
                                    Text(
                                        "$prefix${formatINR(abs(pnlNet))}",
                                        color = if (pnlNet >= 0.0) LedgeKitDesign.colors.textSuccess else LedgeKitDesign.colors.textError,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Staggered Category Breakdown Bars (Vesper-inspired horizontal share bars)
                if (categoryTree.isNotEmpty()) {
                    item {
                        val topCats = categoryTree.take(4)
                        val maxCatAmt = topCats.maxOfOrNull { it.amount }?.coerceAtLeast(1.0) ?: 1.0
                        val palette = listOf(
                            Color(0xFF1D63ED),
                            Color(0xFF10B981),
                            Color(0xFFF59E0B),
                            Color(0xFF8B5CF6)
                        )
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = cs.surfacePrimary,
                            border = BorderStroke(1.dp, cs.borderPrimary),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Top Categories",
                                        color = cs.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    TactileFloatingPillBadge(
                                        text = "${categoryTree.size} active",
                                        containerColor = TactileVelocityTokens.pastelBlueBg(),
                                        contentColor = TactileVelocityTokens.pastelBlueText()
                                    )
                                }
                                topCats.forEachIndexed { idx, cat ->
                                    TactileAnimatedBreakdownBar(
                                        label = "${cat.emoji} ${cat.name}",
                                        valueText = formatCompactINR(cat.amount, activeCurrencySymbol),
                                        fraction = (cat.amount / maxCatAmt).toFloat(),
                                        barColor = palette[idx % palette.size],
                                        staggerIndex = idx
                                    )
                                }
                            }
                        }
                    }
                }

                // Smart Insights Strip
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionLabel("Smart Insights")
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MiniStatCard(
                                title = "Latest MoM",
                                value = intel.momLatestLabel,
                                badge = intel.momPct?.let { "${if (it >= 0) "↑" else "↓"}${abs(it).roundToInt()}%" } ?: "—",
                                badgeColor = if ((intel.momPct ?: 0.0) > 0) Color(0xFFFF6B6B) else Color(0xFF22C55E),
                                modifier = Modifier.weight(1f)
                            )
                            MiniStatCard(
                                title = "Peak Spend Day",
                                value = intel.peakDayLabel,
                                badge = "Peak",
                                badgeColor = Color(0xFFF59E0B),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MiniStatCard(
                                title = "Weekend vs Weekday",
                                value = "${formatINR(intel.weekendAvg)} / ${formatINR(intel.weekdayAvg)}",
                                badge = "Avg/Day",
                                badgeColor = D3Colors.SignalBright,
                                modifier = Modifier.weight(1f)
                            )
                            MiniStatCard(
                                title = "Online Cadence",
                                value = intel.onlineCadenceText,
                                badge = "Delivery",
                                badgeColor = Color(0xFF38BDF8),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // KPI Cards
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionLabel("Key Totals")
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            KpiCard("Total Spend", formatINR(intel.totalSpend), "${intel.txCount} tx • ${formatINR(intel.avgTx)} avg", Color(0xFFFF6B6B), Modifier.weight(1f))
                            KpiCard("Avg Daily", formatINR(intel.avgDaily), "${intel.activeDays} active days", D3Colors.SignalBright, Modifier.weight(1f))
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            KpiCard("Online Food", formatINR(intel.onlineSpend), "${intel.onlineCount} orders", D3Colors.SignalPrimary, Modifier.weight(1f))
                            KpiCard("Normal Food", formatINR(intel.normalFoodSpend), "${intel.normalFoodCount} tx", Color(0xFF10B981), Modifier.weight(1f))
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val topCities = intel.cityTotals.entries.filter { it.key != "Other" }.take(2)
                            topCities.forEachIndexed { index, (city, spend) ->
                                KpiCard("$city Spend", formatINR(spend), "Tagged $city", if (index == 0) Color(0xFF10B981) else D3Colors.SignalBright, Modifier.weight(1f))
                            }
                            if (topCities.isEmpty()) {
                                KpiCard("City Spend", formatINR(0.0), "No location tags", Color(0xFF10B981), Modifier.weight(1f))
                                KpiCard("City Spend", formatINR(0.0), "No location tags", D3Colors.SignalBright, Modifier.weight(1f))
                            }
                        }
                    }
                }

                // Monthly Spend Trend (Normal vs Online)
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = D3Colors.DarkBgCard,
                        border = BorderStroke(0.8.dp, D3Colors.DarkBorderStrong),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Monthly Spend Trend (Normal vs Online)", color = D3Colors.DarkTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            val bars = intel.monthlyBars.takeLast(8)
                            val maxVal = bars.maxOfOrNull { it.normal + it.online }?.coerceAtLeast(1.0) ?: 1.0
                            if (bars.isEmpty()) {
                                Text("No monthly data yet.", color = LedgeKitDesign.colors.textSecondary, fontSize = 12.sp)
                            } else {
                                bars.forEach { b ->
                                    val tot = b.normal + b.online
                                    val normFrac = (b.normal / maxVal).toFloat().coerceIn(0f, 1f)
                                    val onFrac = (b.online / maxVal).toFloat().coerceIn(0f, 1f)
                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(b.monthKey, color = LedgeKitDesign.colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                            Text("${formatINR(tot)} (Online ${formatCompactINR(b.online, activeCurrencySymbol)})", color = LedgeKitDesign.colors.textSecondary, fontSize = 11.sp)
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(99.dp)).background(D3Colors.DarkBorderStrong)
                                        ) {
                                            if (normFrac > 0f) Box(Modifier.fillMaxWidth(normFrac).fillMaxHeight().background(Color(0xFF475569)))
                                            if (onFrac > 0f) Box(Modifier.fillMaxWidth(onFrac).fillMaxHeight().background(D3Colors.SignalPrimary))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Day of Week Pattern
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = D3Colors.DarkBgCard,
                        border = BorderStroke(0.8.dp, D3Colors.DarkBorderStrong),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Day of Week Pattern (Mon–Sun)", color = D3Colors.DarkTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            val labels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
                            val maxDow = intel.dowTotals.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
                            Row(
                                modifier = Modifier.fillMaxWidth().height(110.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                labels.forEachIndexed { idx, lbl ->
                                    val v = intel.dowTotals.getOrElse(idx) { 0.0 }
                                    val hFrac = (v / maxDow).toFloat().coerceIn(0.06f, 1f)
                                    val isWknd = idx >= 5
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Bottom,
                                        modifier = Modifier.weight(1f).fillMaxHeight()
                                    ) {
                                        Text(formatCompactINR(v, activeCurrencySymbol), fontSize = 9.sp, color = LedgeKitDesign.colors.textSecondary, maxLines = 1)
                                        Spacer(Modifier.height(4.dp))
                                        Box(
                                            modifier = Modifier
                                                .width(18.dp)
                                                .fillMaxHeight(hFrac * 0.72f)
                                                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                                .background(if (isWknd) D3Colors.SignalPrimary else Color(0xFF475569))
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(lbl, fontSize = 11.sp, color = if (isWknd) D3Colors.SignalBright else LedgeKitDesign.colors.textPrimary, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ================= TAB 1: CATEGORY -> SUBCATEGORY TREE =================
            1 -> {
                item { SectionLabel("Tap any category or subcategory to inspect transactions") }
                if (categoryTree.isEmpty()) {
                    item { EmptyInsightCard() }
                } else {
                    items(categoryTree, key = { it.id }) { catNode ->
                        CategoryTreeSection(
                            node = catNode,
                            expandedTileId = expandedTileId,
                            onToggleTile = { id -> expandedTileId = if (expandedTileId == id) null else id },
                            state = state,
                            currencySymbol = activeCurrencySymbol
                        )
                    }
                }
            }

            // ================= TAB 2: FOOD & ONLINE ORDERS =================
            2 -> {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionLabel("Online vs Normal Food")
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            KpiCard("Online Orders", formatINR(intel.onlineSpend), "${intel.onlineCount} orders", D3Colors.SignalPrimary, Modifier.weight(1f))
                            KpiCard("Normal Food", formatINR(intel.normalFoodSpend), "${intel.normalFoodCount} tx", Color(0xFF10B981), Modifier.weight(1f))
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            KpiCard("Swiggy", formatINR(intel.swiggySpend), "${intel.swiggyCount} orders", Color(0xFFF97316), Modifier.weight(1f))
                            KpiCard("Zomato", formatINR(intel.zomatoSpend), "${intel.zomatoCount} orders", Color(0xFFEF4444), Modifier.weight(1f))
                        }
                    }
                }

                item { SectionLabel("Top Restaurants Ordered From (tap to view orders)") }
                if (intel.topRestaurants.isEmpty()) {
                    item { EmptyInsightCard("No online restaurant orders parsed in this range.") }
                } else {
                    items(intel.topRestaurants, key = { "rest_${it.name}" }) { r ->
                        val tileKey = "rest_${r.name}"
                        val isExp = expandedTileId == tileKey
                        val matchingTxs = remember(rangeExpenseTxs, r.name) {
                            rangeExpenseTxs.filter { it.note.contains(r.name, ignoreCase = true) || it.title.contains(r.name, ignoreCase = true) }
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = D3Colors.DarkBgCard,
                            border = BorderStroke(if (isExp) 1.4.dp else 0.8.dp, if (isExp) D3Colors.SignalPrimary else D3Colors.DarkBorderStrong),
                            modifier = Modifier.fillMaxWidth().clickable { expandedTileId = if (isExp) null else tileKey }
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(r.name, color = D3Colors.DarkTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${r.platform.ifBlank { "Online" }} • ${r.orders} orders • Avg ${formatINR(r.total / r.orders.coerceAtLeast(1))}", color = LedgeKitDesign.colors.textSecondary, fontSize = 11.sp)
                                    }
                                    Text(formatINR(r.total), color = Color(0xFFFF6B6B), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                }
                                if (isExp) {
                                    InlineTxDrillDown(
                                        title = "${r.name} Orders (${matchingTxs.size})",
                                        txs = matchingTxs,
                                        state = state,
                                        currencySymbol = activeCurrencySymbol,
                                        onHide = { expandedTileId = null }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // ================= TAB 3: HABITS & WHAT-IF SIMULATOR =================
            3 -> {
                // Interactive Monthly Savings What-If Simulator
                item {
                    val saveOnline = intel.avgMonthlyOnline * (cutOnlinePct / 100f)
                    val saveSnacks = intel.avgMonthlySnacksTea * (cutSnacksPct / 100f)
                    val saveShop = intel.avgMonthlyShopEnt * (cutShopPct / 100f)
                    val monthlySave = saveOnline + saveSnacks + saveShop
                    val annualSave = monthlySave * 12.0

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = D3Colors.DarkBgCard,
                        border = BorderStroke(1.dp, D3Colors.DarkBorderStrong),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .background(D3Colors.DarkBgCard)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    Text("What-If Savings Simulator", color = D3Colors.DarkTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                    Text("Slide to test monthly habit cuts", color = LedgeKitDesign.colors.textInfo, fontSize = 11.sp)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Projected / Yr", color = LedgeKitDesign.colors.textSecondary, fontSize = 10.sp)
                                    Text(formatINR(annualSave), color = LedgeKitDesign.colors.textSuccess, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                                }
                            }

                            SimSliderRow("Cut Online Food Orders", cutOnlinePct, saveOnline, activeCurrencySymbol) { cutOnlinePct = it }
                            SimSliderRow("Cut Snacks & Tea/Coffee", cutSnacksPct, saveSnacks, activeCurrencySymbol) { cutSnacksPct = it }
                            SimSliderRow("Cut Shopping & Entertainment", cutShopPct, saveShop, activeCurrencySymbol) { cutShopPct = it }

                            Text(
                                text = "Total Monthly Savings: ${formatINR(monthlySave)} / mo",
                                color = LedgeKitDesign.colors.textSuccess,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.align(Alignment.End)
                            )
                        }
                    }
                }

                // Time of Day & Ticket Size Distribution
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = D3Colors.DarkBgCard,
                        border = BorderStroke(0.8.dp, D3Colors.DarkBorderStrong),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Spending by Time of Day", color = D3Colors.DarkTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            val slots = listOf("🌅 Morning (5–11)", "☀️ Afternoon (11–16)", "🌆 Evening (16–20)", "🌙 Night (20–05)")
                            val maxTod = slots.indices.maxOfOrNull { intel.todNormal[it] + intel.todOnline[it] }?.coerceAtLeast(1.0) ?: 1.0
                            slots.forEachIndexed { i, lbl ->
                                val tot = intel.todNormal[i] + intel.todOnline[i]
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(lbl, color = LedgeKitDesign.colors.textPrimary, fontSize = 12.sp)
                                    Text(formatINR(tot), color = D3Colors.DarkTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)).background(D3Colors.DarkBorderStrong)) {
                                    Box(Modifier.fillMaxWidth((tot / maxTod).toFloat().coerceIn(0.02f, 1f)).fillMaxHeight().background(D3Colors.SignalBright))
                                }
                            }
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = D3Colors.DarkBgCard,
                        border = BorderStroke(0.8.dp, D3Colors.DarkBorderStrong),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Transaction Size Distribution", color = D3Colors.DarkTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            val bLabels = listOf("< ${activeCurrencySymbol}50", "${activeCurrencySymbol}50–150", "${activeCurrencySymbol}150–500", "${activeCurrencySymbol}500–2K", "${activeCurrencySymbol}2K+")
                            val maxB = intel.ticketBucketSums.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
                            bLabels.forEachIndexed { i, lbl ->
                                val sum = intel.ticketBucketSums.getOrElse(i) { 0.0 }
                                val cnt = intel.ticketBucketCounts.getOrElse(i) { 0 }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("$lbl ($cnt tx)", color = LedgeKitDesign.colors.textPrimary, fontSize = 12.sp)
                                    Text(formatINR(sum), color = D3Colors.DarkTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)).background(D3Colors.DarkBorderStrong)) {
                                    Box(Modifier.fillMaxWidth((sum / maxB).toFloat().coerceIn(0.02f, 1f)).fillMaxHeight().background(Color(0xFF38BDF8)))
                                }
                            }
                        }
                    }
                }

                // Most Frequent Habits (tappable)
                item { SectionLabel("Most Frequent Spending Habits (tap to view)") }
                items(intel.topHabits.take(12), key = { "hab_${it.title}" }) { h ->
                    val tileKey = "hab_${h.title}"
                    val isExp = expandedTileId == tileKey
                    val matchingTxs = remember(rangeExpenseTxs, h.title) {
                        rangeExpenseTxs.filter { it.title.equals(h.title, ignoreCase = true) }
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = D3Colors.DarkBgCard,
                        border = BorderStroke(if (isExp) 1.4.dp else 0.7.dp, if (isExp) Color(0xFFF59E0B) else D3Colors.DarkBorderStrong),
                        modifier = Modifier.fillMaxWidth().clickable { expandedTileId = if (isExp) null else tileKey }
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(h.title, color = D3Colors.DarkTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${h.count}× • Avg ${formatINR(h.total / h.count.coerceAtLeast(1))}", color = LedgeKitDesign.colors.textSecondary, fontSize = 11.sp)
                                }
                                Text(formatINR(h.total), color = Color(0xFFF59E0B), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                            if (isExp) {
                                InlineTxDrillDown("${h.title} (${matchingTxs.size})", matchingTxs, state, activeCurrencySymbol) { expandedTileId = null }
                            }
                        }
                    }
                }

                // Largest Single Expenses
                item { SectionLabel("Largest Single Expenses") }
                items(intel.largestExpenses.take(10), key = { "big_${it.tx.id}" }) { e ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = D3Colors.DarkBgCard,
                        border = BorderStroke(0.7.dp, D3Colors.DarkBorderStrong),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(e.tx.title.ifBlank { e.parentCategory }, color = D3Colors.DarkTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${e.parentCategory} • ${e.dateKey}", color = LedgeKitDesign.colors.textSecondary, fontSize = 11.sp)
                            }
                            Text(formatINR(Money.fromPaise(e.tx.effectiveAmountPaise)), color = Color(0xFFFF5A5F), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // ================= TAB 4: HEALTH & FORECAST =================
            4 -> {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionLabel("Run-Rate & Forecast (Trailing 3 Months)")
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            KpiCard("Lifestyle Run-Rate", "${formatINR(intel.lifestyleRunRateMo)}/mo", "${formatINR(intel.lifestyleRunRateMo * 12)} / yr", D3Colors.SignalBright, Modifier.weight(1f))
                            KpiCard("Total Run-Rate", "${formatINR(intel.totalRunRateMo)}/mo", "${formatINR(intel.totalRunRateMo * 12)} / yr", Color(0xFFFF6B6B), Modifier.weight(1f))
                        }
                    }
                }

                // Spend DNA: Essential vs Discretionary
                item {
                    val dnaTot = (intel.essentialSpend + intel.discretionarySpend).coerceAtLeast(1.0)
                    val essPct = ((intel.essentialSpend / dnaTot) * 100.0).roundToInt()
                    val discPct = 100 - essPct
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = D3Colors.DarkBgCard,
                        border = BorderStroke(0.8.dp, D3Colors.DarkBorderStrong),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Spend DNA: Essential vs Discretionary", color = D3Colors.DarkTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Row(modifier = Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(99.dp))) {
                                Box(Modifier.weight(essPct.coerceAtLeast(1).toFloat()).fillMaxHeight().background(Color(0xFF10B981)))
                                Box(Modifier.weight(discPct.coerceAtLeast(1).toFloat()).fillMaxHeight().background(D3Colors.SignalPrimary))
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Essential $essPct% (${formatCompactINR(intel.essentialSpend, activeCurrencySymbol)})", color = Color(0xFF10B981), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text("Discretionary $discPct% (${formatCompactINR(intel.discretionarySpend, activeCurrencySymbol)})", color = D3Colors.SignalBright, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                // Category Momentum (Last 3m vs Prior 3m)
                item { SectionLabel("Category Momentum (Last 3m vs Prior 3m)") }
                if (intel.momentum.isEmpty()) {
                    item { EmptyInsightCard("Need at least 2 months of data to compute momentum.") }
                } else {
                    items(intel.momentum, key = { "mom_${it.category}" }) { m ->
                        val isUp = m.changePct > 0
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = D3Colors.DarkBgCard,
                            border = BorderStroke(0.7.dp, D3Colors.DarkBorderStrong),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(m.category, color = D3Colors.DarkTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    Text("Prior ${formatINR(m.priorAvg)}/mo → Recent ${formatINR(m.recentAvg)}/mo", color = LedgeKitDesign.colors.textSecondary, fontSize = 11.sp)
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isUp) Color(0xFFFF5A5F).copy(alpha = 0.18f) else Color(0xFF10B981).copy(alpha = 0.18f)
                                ) {
                                    Text(
                                        text = "${if (isUp) "↑" else "↓"} ${abs(m.changePct).roundToInt()}%",
                                        color = if (isUp) Color(0xFFFF6B6B) else LedgeKitDesign.colors.textSuccess,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(76.dp)) }
    }
}

@Composable
private fun SimSliderRow(label: String, pct: Float, monthlySave: Double, currencySymbol: String = "₹", onChange: (Float) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = LedgeKitDesign.colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text("${pct.roundToInt()}% (Saves ${formatINR(monthlySave, currencySymbol)}/mo)", color = LedgeKitDesign.colors.textInfo, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Slider(value = pct, onValueChange = onChange, valueRange = 0f..100f, steps = 19)
    }
}

@Composable
private fun MiniStatCard(title: String, value: String, badge: String, badgeColor: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = D3Colors.DarkBgCard,
        border = BorderStroke(0.7.dp, D3Colors.DarkBorderStrong),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = LedgeKitDesign.colors.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                Text(badge, color = badgeColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            Text(value, color = D3Colors.DarkTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun KpiCard(title: String, value: String, sub: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = D3Colors.DarkBgCard,
        border = BorderStroke(0.8.dp, D3Colors.DarkBorderStrong),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, color = LedgeKitDesign.colors.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            Text(value, color = accent, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = Color(0xFF64748B), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun CategoryTreeSection(
    node: CategoryTreeNode,
    expandedTileId: String?,
    onToggleTile: (String) -> Unit,
    state: FinanceUiState,
    currencySymbol: String = "₹"
) {
    val isParentExpanded = expandedTileId == node.id
    var ringRevealed by remember(node.id) { mutableStateOf(false) }
    LaunchedEffect(node.id) { ringRevealed = true }
    val animatedRing by animateFloatAsState(
        targetValue = if (ringRevealed) node.ringFraction else 0f,
        animationSpec = D3Springs.spec(D3SpringPreset.SETTLE),
        label = "catRing_${node.id}"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(D3Springs.spec(D3SpringPreset.SETTLE))
            .padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable { onToggleTile(node.id) }
                .padding(vertical = 6.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(modifier = Modifier.size(54.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeW = 3.dp.toPx()
                    val inset = strokeW / 2f
                    val arcSize = Size(size.width - strokeW, size.height - strokeW)
                    drawArc(Color(0xFF282E42), -90f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(strokeW))
                    drawArc(Color(0xFF94A3B8), -90f, 360f * animatedRing, false, Offset(inset, inset), arcSize, style = Stroke(strokeW, cap = StrokeCap.Round))
                }
                Surface(shape = CircleShape, color = Color(0xFF282E42), modifier = Modifier.size(44.dp)) {
                    Box(contentAlignment = Alignment.Center) { Text(node.emoji, fontSize = 21.sp) }
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(node.name, color = D3Colors.DarkTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${node.pctOfOutgoing}% of outgoing", color = LedgeKitDesign.colors.textSecondary, fontSize = 12.sp)
            }

            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("▾ ${formatINR(node.amount, currencySymbol)}", color = Color(0xFFFF6B6B), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("${node.txCount} transactions", color = LedgeKitDesign.colors.textSecondary, fontSize = 12.sp)
            }
        }

        if (isParentExpanded) {
            InlineTxDrillDown("${node.name} Transactions (${node.txs.size})", node.txs, state, currencySymbol) { onToggleTile(node.id) }
        }

        node.subcategories.forEachIndexed { idx, sub ->
            val isLast = idx == node.subcategories.lastIndex
            val isSubExpanded = expandedTileId == sub.id

            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min).clickable { onToggleTile(sub.id) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Canvas(modifier = Modifier.width(58.dp).fillMaxHeight()) {
                        val lineX = 27.dp.toPx()
                        val midY = size.height * 0.42f
                        val branchColor = Color(0xFF2E3446)
                        val strokeW = 2.dp.toPx()
                        drawLine(branchColor, Offset(lineX, 0f), Offset(lineX, if (isLast) midY - 6.dp.toPx() else size.height), strokeW)
                        val path = Path().apply {
                            moveTo(lineX, midY - 8.dp.toPx())
                            quadraticTo(lineX, midY, lineX + 10.dp.toPx(), midY)
                            lineTo(size.width - 4.dp.toPx(), midY)
                        }
                        drawPath(path, branchColor, style = Stroke(strokeW, cap = StrokeCap.Round))
                    }

                    Row(
                        modifier = Modifier.weight(1f).padding(vertical = 6.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFF202536)) {
                                Text(
                                    text = "${sub.emoji} ${sub.name}",
                                    color = LedgeKitDesign.colors.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                            Text("${sub.pctOfCategory}% of category", color = LedgeKitDesign.colors.textSecondary, fontSize = 12.sp)
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("▾ ${formatINR(sub.amount, currencySymbol)}", color = Color(0xFFFF6B6B), fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text("${sub.txCount} transactions", color = LedgeKitDesign.colors.textSecondary, fontSize = 12.sp)
                        }
                    }
                }

                if (isSubExpanded) {
                    Box(modifier = Modifier.padding(start = 54.dp, bottom = 6.dp)) {
                        InlineTxDrillDown("${sub.name} (${sub.txs.size})", sub.txs, state, currencySymbol) { onToggleTile(sub.id) }
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineTxDrillDown(
    title: String,
    txs: List<TransactionEntity>,
    state: FinanceUiState,
    currencySymbol: String = "₹",
    onHide: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = D3Colors.DarkBgCard,
        border = BorderStroke(0.8.dp, Color(0xFF2B3245)),
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = D3Colors.DarkTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                TextButton(onClick = onHide, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp), modifier = Modifier.height(24.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Hide", tint = LedgeKitDesign.colors.textSecondary, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Hide", fontSize = 11.sp, color = LedgeKitDesign.colors.textSecondary)
                }
            }
            txs.take(25).forEach { tx ->
                val catName = state.categoryDisplayName(tx.categoryId)
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(D3Colors.DarkBgElevated).padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(tx.title.ifBlank { catName }, color = D3Colors.DarkTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("$catName • ${formatShortDate(tx.dateMillis)}", color = LedgeKitDesign.colors.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (tx.note.isNotBlank()) Text(tx.note, color = Color(0xFF64748B), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(formatINR(Money.fromPaise(tx.effectiveAmountPaise), currencySymbol), color = if (tx.type == TxType.INCOME) Color(0xFF22C55E) else Color(0xFFFF6B6B), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (txs.size > 25) {
                Text("+ ${txs.size - 25} more transactions", fontSize = 11.sp, color = D3Colors.SignalBright, modifier = Modifier.align(Alignment.CenterHorizontally))
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text = text, color = LedgeKitDesign.colors.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 2.dp, bottom = 2.dp))
}

@Composable
private fun EmptyInsightCard(msg: String = "No expense data in this range.") {
    Surface(shape = RoundedCornerShape(16.dp), color = D3Colors.DarkBgCard, modifier = Modifier.fillMaxWidth()) {
        Text(msg, color = LedgeKitDesign.colors.textSecondary, modifier = Modifier.padding(16.dp))
    }
}
