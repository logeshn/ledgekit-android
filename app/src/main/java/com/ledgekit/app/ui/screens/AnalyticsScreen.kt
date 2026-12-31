package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.components.TactileCircularProgressRing
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.theme.D3Colors
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitBrandColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.CategoryEmojiHelper
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.InsightsEngine
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import com.ledgekit.app.data.FeatureFlagsStore
import com.ledgekit.app.data.LedgerQueries
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.effectiveAmountPaise
import com.ledgekit.app.ui.components.formatCompactINR
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.viewmodel.FinanceUiState
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun AnalyticsScreen(
    state: FinanceUiState,
    loadSqlPeriodTotals: (suspend (Long, Long, Long?) -> Pair<Long, Long>)? = null,
    launchRequest: InsightsLaunchRequest? = null,
    onConsumeLaunchRequest: () -> Unit = {}
) {
    var selectedRange by remember { mutableStateOf(launchRequest?.range ?: InsightRange.ALL) }
    var excludeFixed by remember { mutableStateOf(false) }
    var activeTab by remember { mutableIntStateOf(launchRequest?.openTab ?: 0) } // 0=Overview, 1=Category Tree, 2=Food & Online, 3=Habits & Sim, 4=Health & Forecast
    var expandedTileId by remember { mutableStateOf<String?>(null) }
    var expandedOverviewCatIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var userTouchedOverviewTree by remember { mutableStateOf(false) }

    // What-If Simulator Sliders
    var cutOnlinePct by remember { mutableFloatStateOf(30f) }
    var cutSnacksPct by remember { mutableFloatStateOf(20f) }
    var cutShopPct by remember { mutableFloatStateOf(15f) }

    // Wallet-Scoped P&L Mode (null = primary-currency wallets, or specific wallet like Kulfi Business / Expense Tracker)
    var insightsWalletId by remember(state.selectedWalletId) { mutableStateOf(launchRequest?.walletId ?: state.selectedWalletId) }

    LaunchedEffect(launchRequest?.requestId) {
        val req = launchRequest ?: return@LaunchedEffect
        selectedRange = req.range
        insightsWalletId = req.walletId
        activeTab = req.openTab
        expandedTileId = null
        userTouchedOverviewTree = false
        onConsumeLaunchRequest()
    }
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
                    emoji = CategoryEmojiHelper.emojiFor(sName, pName, false, sCat?.iconKey),
                    iconKey = sCat?.iconKey,
                    amount = sSum,
                    pctOfCategory = sPct,
                    txCount = subList.size,
                    txs = subList.sortedByDescending { it.dateMillis }
                )
            }.sortedByDescending { it.amount }

            CategoryTreeNode(
                id = "tree_cat_$parentId",
                name = pName,
                emoji = CategoryEmojiHelper.emojiFor(pName, null, false, catMap[parentId]?.iconKey),
                iconKey = catMap[parentId]?.iconKey,
                amount = pSum,
                pctOfOutgoing = pPct,
                ringFraction = pFrac.coerceIn(0.03f, 1f),
                txCount = parentList.size,
                txs = parentList.sortedByDescending { it.dateMillis },
                subcategories = subNodes
            )
        }.sortedByDescending { it.amount }
    }

    LaunchedEffect(categoryTree, userTouchedOverviewTree) {
        if (!userTouchedOverviewTree && categoryTree.isNotEmpty()) {
            val defaultNode = categoryTree.firstOrNull { it.subcategories.isNotEmpty() } ?: categoryTree.first()
            expandedOverviewCatIds = setOf(defaultNode.id)
        }
    }

    val activeWalletName = remember(insightsWalletId, state.wallets) {
        state.wallets.firstOrNull { it.id == insightsWalletId }?.name ?: "All Wallets"
    }

    val cs = LedgeKitDesign.colors
    val incomeTrackingEnabled by FeatureFlagsStore.incomeTrackingFlow(LocalContext.current).collectAsState()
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
                                    fontSize = LedgeKitTextStyles.Title1.fontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    color = heroInk,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${intel.txCount} expenses • ${intel.activeDays} active days",
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    fontWeight = FontWeight.Medium,
                                    color = heroMuted
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (excludeFixed) TactileVelocityTokens.royalBlueCta else TactileVelocityTokens.royalFrostedPillBg(),
                                modifier = Modifier.clickable { excludeFixed = !excludeFixed }
                            ) {
                                Text(
                                    text = if (excludeFixed) "Excl. Rent/Biz ✓" else "Excl. Rent/Biz",
                                    color = if (excludeFixed) CoreColors.Grayscale00 else heroInk,
                                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                                    fontWeight = FontWeight.SemiBold,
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
                                label = { Text("All Wallets", fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = if (insightsWalletId == null) FontWeight.SemiBold else FontWeight.Normal) }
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
                                label = { Text(w.name, fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal) }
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
                            label = { Text(r.label, fontSize = LedgeKitTextStyles.Caption5.fontSize) }
                        )
                    }
                }

                // 5 Clean Tactile Dark-Ink Segmented Navigation Pills
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val tabs = listOf("Overview", "Category Tree", "Food & Online", "Habits & Sim", "Health & Forecast", "Compare")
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
                                color = if (isSel) CoreColors.Grayscale00 else cs.textSecondary,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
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
                // Wallet-Scoped P&L / Cashflow Summary Card (hidden in Pure Expense Mode)
                if (incomeTrackingEnabled) {
                item {
                    val pnlIncome = pnlSummary.first
                    val pnlExpense = pnlSummary.second
                    val pnlNet = pnlSummary.third.first
                    val pnlMargin = pnlSummary.third.second
                    val isBizWallet = activeWalletName.contains("business", ignoreCase = true) ||
                        activeWalletName.contains("kulfi", ignoreCase = true) ||
                        activeWalletName.contains("shop", ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cs.surfacePrimary,
                        border = BorderStroke(1.dp, if (pnlNet >= 0.0) LedgeKitDesign.colors.borderSuccess else LedgeKitDesign.colors.borderError),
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
                                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (pnlMargin != null) {
                                        val marginSubtitle = when {
                                            pnlMargin < -99 -> if (isBizWallet) "Net deficit" else "Expenses exceed income"
                                            isBizWallet -> "Net margin $pnlMargin%"
                                            else -> "Savings rate $pnlMargin%"
                                        }
                                        Text(
                                            text = marginSubtitle,
                                            color = if (pnlMargin >= 0) LedgeKitDesign.colors.textSuccess else LedgeKitDesign.colors.textError,
                                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                if (pnlMargin != null) {
                                    val clampedRingLabel = when {
                                        pnlMargin < -99 -> "-99%+"
                                        pnlMargin > 999 -> "999%+"
                                        else -> "${pnlMargin}%"
                                    }
                                    TactileCircularProgressRing(
                                        progress = (pnlMargin.toFloat() / 100f).coerceIn(0f, 1f),
                                        size = 52.dp,
                                        strokeWidth = 5.dp,
                                        activeColor = if (pnlMargin >= 0) LedgeKitDesign.colors.textSuccess else LedgeKitDesign.colors.textError,
                                        trackColor = cs.surfaceSecondary,
                                        labelColor = cs.textPrimary,
                                        labelOverride = clampedRingLabel
                                    )
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(if (isBizWallet) "Revenue" else "Income", color = LedgeKitDesign.colors.textSecondary, fontSize = LedgeKitTextStyles.Micro.fontSize)
                                    Text(formatINR(kotlin.math.round(pnlIncome)).removeSuffix(".00"), color = LedgeKitDesign.colors.textSuccess, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(if (isBizWallet) "Costs" else "Expenses", color = LedgeKitDesign.colors.textSecondary, fontSize = LedgeKitTextStyles.Micro.fontSize)
                                    Text(formatINR(kotlin.math.round(pnlExpense)).removeSuffix(".00"), color = LedgeKitDesign.colors.textError, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(if (isBizWallet) "Net Profit" else "Net", color = LedgeKitDesign.colors.textSecondary, fontSize = LedgeKitTextStyles.Micro.fontSize)
                                    val prefix = if (pnlNet > 0.0) "+" else if (pnlNet < 0.0) "-" else ""
                                    Text(
                                        "$prefix${formatINR(kotlin.math.round(abs(pnlNet))).removeSuffix(".00")}",
                                        color = if (pnlNet >= 0.0) LedgeKitDesign.colors.textSuccess else LedgeKitDesign.colors.textError,
                                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
                }

                // Spend Composition Hero + Inline Expandable Category Tree
                if (categoryTree.isNotEmpty()) {
                    item(key = "overview_spend_composition") {
                        OverviewSpendCompositionCard(
                            rangeLabel = selectedRange.label,
                            totalSpend = intel.totalSpend,
                            txCount = intel.txCount,
                            categories = categoryTree,
                            expandedCategoryIds = expandedOverviewCatIds,
                            currencySymbol = activeCurrencySymbol,
                            onToggleCategory = { catId ->
                                userTouchedOverviewTree = true
                                expandedOverviewCatIds = if (catId in expandedOverviewCatIds) {
                                    expandedOverviewCatIds - catId
                                } else {
                                    expandedOverviewCatIds + catId
                                }
                            }
                        )
                    }

                    item(key = "overview_tree_toolbar") {
                        val openCount = categoryTree.count { it.id in expandedOverviewCatIds }
                        val allOpen = openCount == categoryTree.size
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Category Tree",
                                    color = cs.textPrimary,
                                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = cs.surfacePrimary,
                                    border = BorderStroke(1.dp, cs.borderPrimary)
                                ) {
                                    Text(
                                        text = "$openCount of ${categoryTree.size} open",
                                        color = cs.textTertiary,
                                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = cs.surfacePrimary,
                                border = BorderStroke(1.dp, cs.borderPrimary),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable {
                                        userTouchedOverviewTree = true
                                        expandedOverviewCatIds = if (allOpen) {
                                            emptySet()
                                        } else {
                                            categoryTree.map { it.id }.toSet()
                                        }
                                    }
                            ) {
                                Text(
                                    text = if (allOpen) "Collapse all" else "Expand all",
                                    color = cs.textPrimary,
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    itemsIndexed(categoryTree, key = { _, it -> "ov_${it.id}" }) { idx, catNode ->
                        OverviewExpandableCategoryCard(
                            node = catNode,
                            accentColor = OVERVIEW_CATEGORY_PALETTE[idx % OVERVIEW_CATEGORY_PALETTE.size],
                            isExpanded = catNode.id in expandedOverviewCatIds,
                            expandedDrillDownId = expandedTileId,
                            onToggleExpand = {
                                userTouchedOverviewTree = true
                                expandedOverviewCatIds = if (catNode.id in expandedOverviewCatIds) {
                                    expandedOverviewCatIds - catNode.id
                                } else {
                                    expandedOverviewCatIds + catNode.id
                                }
                            },
                            onToggleDrillDown = { id ->
                                expandedTileId = if (expandedTileId == id) null else id
                            },
                            state = state,
                            currencySymbol = activeCurrencySymbol
                        )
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
                                badgeColor = if ((intel.momPct ?: 0.0) > 0) LedgeKitDesign.colors.textError else LedgeKitDesign.colors.textSuccess,
                                modifier = Modifier.weight(1f)
                            )
                            MiniStatCard(
                                title = "Peak Spend Day",
                                value = intel.peakDayLabel,
                                badge = "Peak",
                                badgeColor = LedgeKitDesign.colors.textWarning,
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
                                badgeColor = LedgeKitDesign.colors.textInfo,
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
                            KpiCard("Total Spend", formatINR(intel.totalSpend), "${intel.txCount} tx • ${formatINR(intel.avgTx)} avg", LedgeKitDesign.colors.textError, Modifier.weight(1f))
                            KpiCard("Avg Daily", formatINR(intel.avgDaily), "${intel.activeDays} active days", D3Colors.SignalBright, Modifier.weight(1f))
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            KpiCard("Online Food", formatINR(intel.onlineSpend), "${intel.onlineCount} orders", D3Colors.SignalPrimary, Modifier.weight(1f))
                            KpiCard("Normal Food", formatINR(intel.normalFoodSpend), "${intel.normalFoodCount} tx", LedgeKitDesign.colors.textSuccess, Modifier.weight(1f))
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val topCities = intel.cityTotals.entries.filter { it.key != "Other" }.take(2)
                            topCities.forEachIndexed { index, (city, spend) ->
                                KpiCard("$city Spend", formatINR(spend), "Tagged $city", if (index == 0) LedgeKitDesign.colors.textSuccess else D3Colors.SignalBright, Modifier.weight(1f))
                            }
                            if (topCities.isEmpty()) {
                                KpiCard("City Spend", formatINR(0.0), "No location tags", LedgeKitDesign.colors.textSuccess, Modifier.weight(1f))
                                KpiCard("City Spend", formatINR(0.0), "No location tags", D3Colors.SignalBright, Modifier.weight(1f))
                            }
                        }
                    }
                }

                // Monthly Spend Trend (Normal vs Online)
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = LedgeKitDesign.colors.surfacePrimary,
                        border = BorderStroke(0.8.dp, LedgeKitDesign.colors.borderPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Monthly Spend Trend (Normal vs Online)", color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                            val bars = intel.monthlyBars.takeLast(8)
                            val maxVal = bars.maxOfOrNull { it.normal + it.online }?.coerceAtLeast(1.0) ?: 1.0
                            if (bars.isEmpty()) {
                                Text("No monthly data yet.", color = LedgeKitDesign.colors.textSecondary, fontSize = LedgeKitTextStyles.Caption5.fontSize)
                            } else {
                                bars.forEach { b ->
                                    val tot = b.normal + b.online
                                    val normFrac = (b.normal / maxVal).toFloat().coerceIn(0f, 1f)
                                    val onFrac = (b.online / maxVal).toFloat().coerceIn(0f, 1f)
                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(b.monthKey, color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.Medium)
                                            Text("${formatINR(tot)} (Online ${formatCompactINR(b.online, activeCurrencySymbol)})", color = LedgeKitDesign.colors.textSecondary, fontSize = LedgeKitTextStyles.Micro.fontSize)
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(99.dp)).background(LedgeKitDesign.colors.borderPrimary)
                                        ) {
                                            if (normFrac > 0f) Box(Modifier.fillMaxWidth(normFrac).fillMaxHeight().background(LedgeKitDesign.colors.textTertiary))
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
                        shape = RoundedCornerShape(16.dp),
                        color = LedgeKitDesign.colors.surfacePrimary,
                        border = BorderStroke(0.8.dp, LedgeKitDesign.colors.borderPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Day of Week Pattern (Mon–Sun)", color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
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
                                        Text(formatCompactINR(v, activeCurrencySymbol), fontSize = LedgeKitTextStyles.MicroXs.fontSize, color = LedgeKitDesign.colors.textSecondary, maxLines = 1)
                                        Spacer(Modifier.height(4.dp))
                                        Box(
                                            modifier = Modifier
                                                .width(18.dp)
                                                .fillMaxHeight(hFrac * 0.72f)
                                                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                                .background(if (isWknd) D3Colors.SignalPrimary else LedgeKitDesign.colors.textTertiary)
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(lbl, fontSize = LedgeKitTextStyles.Micro.fontSize, color = if (isWknd) D3Colors.SignalBright else LedgeKitDesign.colors.textPrimary, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "analytics_heatmap") {
                    SpendingHeatmapCard(
                        transactions = scopedTransactions,
                        month = java.time.YearMonth.now(),
                        currencySymbol = activeCurrencySymbol
                    )
                }
                item(key = "analytics_mom") {
                    MonthOverMonthComparisonCard(
                        transactions = scopedTransactions,
                        categories = state.categories,
                        currentMonth = java.time.YearMonth.now(),
                        currencySymbol = activeCurrencySymbol
                    )
                }
                item(key = "analytics_tags") {
                    TagSpendBreakdownCard(
                        transactions = scopedTransactions,
                        currencySymbol = activeCurrencySymbol
                    )
                }
            }

            // ================= TAB 1: CATEGORY -> SUBCATEGORY TREE =================
            1 -> {
                item { SectionLabel("Tap any category or subcategory to inspect transactions") }
                if (categoryTree.isEmpty()) {
                    item { EmptyInsightCard() }
                } else {
                    itemsIndexed(categoryTree, key = { _, it -> it.id }) { idx, catNode ->
                        CategoryTreeSection(
                            node = catNode,
                            expandedTileId = expandedTileId,
                            onToggleTile = { id -> expandedTileId = if (expandedTileId == id) null else id },
                            state = state,
                            currencySymbol = activeCurrencySymbol,
                            accentColor = OVERVIEW_CATEGORY_PALETTE[idx % OVERVIEW_CATEGORY_PALETTE.size]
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
                            KpiCard("Normal Food", formatINR(intel.normalFoodSpend), "${intel.normalFoodCount} tx", LedgeKitDesign.colors.textSuccess, Modifier.weight(1f))
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            KpiCard("Swiggy", formatINR(intel.swiggySpend), "${intel.swiggyCount} orders", LedgeKitBrandColors.SwiggyOrangeAlt, Modifier.weight(1f))
                            KpiCard("Zomato", formatINR(intel.zomatoSpend), "${intel.zomatoCount} orders", LedgeKitDesign.colors.textError, Modifier.weight(1f))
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
                            color = LedgeKitDesign.colors.surfacePrimary,
                            border = BorderStroke(if (isExp) 1.4.dp else 0.8.dp, if (isExp) D3Colors.SignalPrimary else LedgeKitDesign.colors.borderPrimary),
                            modifier = Modifier.fillMaxWidth().clickable { expandedTileId = if (isExp) null else tileKey }
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(r.name, color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${r.platform.ifBlank { "Online" }} • ${r.orders} orders • Avg ${formatINR(r.total / r.orders.coerceAtLeast(1))}", color = LedgeKitDesign.colors.textSecondary, fontSize = LedgeKitTextStyles.Micro.fontSize)
                                    }
                                    Text(formatINR(r.total), color = LedgeKitDesign.colors.textError, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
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
                        shape = RoundedCornerShape(16.dp),
                        color = LedgeKitDesign.colors.surfacePrimary,
                        border = BorderStroke(1.dp, LedgeKitDesign.colors.borderPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .background(LedgeKitDesign.colors.surfacePrimary)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column {
                                    Text("What-If Savings Simulator", color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Body3.fontSize, fontWeight = FontWeight.SemiBold)
                                    Text("Slide to test monthly habit cuts", color = LedgeKitDesign.colors.textInfo, fontSize = LedgeKitTextStyles.Micro.fontSize)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Projected / Yr", color = LedgeKitDesign.colors.textSecondary, fontSize = LedgeKitTextStyles.MicroSm.fontSize)
                                    Text(formatINR(annualSave), color = LedgeKitDesign.colors.textSuccess, fontSize = LedgeKitTextStyles.Title2.fontSize, fontWeight = FontWeight.SemiBold)
                                }
                            }

                            SimSliderRow("Cut Online Food Orders", cutOnlinePct, saveOnline, activeCurrencySymbol) { cutOnlinePct = it }
                            SimSliderRow("Cut Snacks & Tea/Coffee", cutSnacksPct, saveSnacks, activeCurrencySymbol) { cutSnacksPct = it }
                            SimSliderRow("Cut Shopping & Entertainment", cutShopPct, saveShop, activeCurrencySymbol) { cutShopPct = it }

                            Text(
                                text = "Total Monthly Savings: ${formatINR(monthlySave)} / mo",
                                color = LedgeKitDesign.colors.textSuccess,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.align(Alignment.End)
                            )
                        }
                    }
                }

                // Time of Day & Ticket Size Distribution
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = LedgeKitDesign.colors.surfacePrimary,
                        border = BorderStroke(0.8.dp, LedgeKitDesign.colors.borderPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Spending by Time of Day", color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                            val slots = listOf("🌅 Morning (5–11)", "☀️ Afternoon (11–16)", "🌆 Evening (16–20)", "🌙 Night (20–05)")
                            val maxTod = slots.indices.maxOfOrNull { intel.todNormal[it] + intel.todOnline[it] }?.coerceAtLeast(1.0) ?: 1.0
                            slots.forEachIndexed { i, lbl ->
                                val tot = intel.todNormal[i] + intel.todOnline[i]
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(lbl, color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Caption5.fontSize)
                                    Text(formatINR(tot), color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                                }
                                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)).background(LedgeKitDesign.colors.borderPrimary)) {
                                    Box(Modifier.fillMaxWidth((tot / maxTod).toFloat().coerceIn(0.02f, 1f)).fillMaxHeight().background(D3Colors.SignalBright))
                                }
                            }
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = LedgeKitDesign.colors.surfacePrimary,
                        border = BorderStroke(0.8.dp, LedgeKitDesign.colors.borderPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Transaction Size Distribution", color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                            val bLabels = listOf("< ${activeCurrencySymbol}50", "${activeCurrencySymbol}50–150", "${activeCurrencySymbol}150–500", "${activeCurrencySymbol}500–2K", "${activeCurrencySymbol}2K+")
                            val maxB = intel.ticketBucketSums.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
                            bLabels.forEachIndexed { i, lbl ->
                                val sum = intel.ticketBucketSums.getOrElse(i) { 0.0 }
                                val cnt = intel.ticketBucketCounts.getOrElse(i) { 0 }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("$lbl ($cnt tx)", color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Caption5.fontSize)
                                    Text(formatINR(sum), color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                                }
                                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)).background(LedgeKitDesign.colors.borderPrimary)) {
                                    Box(Modifier.fillMaxWidth((sum / maxB).toFloat().coerceIn(0.02f, 1f)).fillMaxHeight().background(LedgeKitDesign.colors.textInfo))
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
                        shape = RoundedCornerShape(12.dp),
                        color = LedgeKitDesign.colors.surfacePrimary,
                        border = BorderStroke(if (isExp) 1.4.dp else 0.7.dp, if (isExp) LedgeKitDesign.colors.textWarning else LedgeKitDesign.colors.borderPrimary),
                        modifier = Modifier.fillMaxWidth().clickable { expandedTileId = if (isExp) null else tileKey }
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(h.title, color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${h.count}× • Avg ${formatINR(h.total / h.count.coerceAtLeast(1))}", color = LedgeKitDesign.colors.textSecondary, fontSize = LedgeKitTextStyles.Micro.fontSize)
                                }
                                Text(formatINR(h.total), color = LedgeKitDesign.colors.textWarning, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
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
                        shape = RoundedCornerShape(12.dp),
                        color = LedgeKitDesign.colors.surfacePrimary,
                        border = BorderStroke(0.7.dp, LedgeKitDesign.colors.borderPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(e.tx.title.ifBlank { e.parentCategory }, color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${e.parentCategory} • ${e.dateKey}", color = LedgeKitDesign.colors.textSecondary, fontSize = LedgeKitTextStyles.Micro.fontSize)
                            }
                            Text(formatINR(Money.fromPaise(e.tx.effectiveAmountPaise)), color = LedgeKitDesign.colors.textError, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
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
                            KpiCard("Total Run-Rate", "${formatINR(intel.totalRunRateMo)}/mo", "${formatINR(intel.totalRunRateMo * 12)} / yr", LedgeKitDesign.colors.textError, Modifier.weight(1f))
                        }
                    }
                }

                // Spend DNA: Essential vs Discretionary
                item {
                    val dnaTot = (intel.essentialSpend + intel.discretionarySpend).coerceAtLeast(1.0)
                    val essPct = ((intel.essentialSpend / dnaTot) * 100.0).roundToInt()
                    val discPct = 100 - essPct
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = LedgeKitDesign.colors.surfacePrimary,
                        border = BorderStroke(0.8.dp, LedgeKitDesign.colors.borderPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Spend DNA: Essential vs Discretionary", color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                            Row(modifier = Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(99.dp))) {
                                Box(Modifier.weight(essPct.coerceAtLeast(1).toFloat()).fillMaxHeight().background(LedgeKitDesign.colors.textSuccess))
                                Box(Modifier.weight(discPct.coerceAtLeast(1).toFloat()).fillMaxHeight().background(D3Colors.SignalPrimary))
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Essential $essPct% (${formatCompactINR(intel.essentialSpend, activeCurrencySymbol)})", color = LedgeKitDesign.colors.textSuccess, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                                Text("Discretionary $discPct% (${formatCompactINR(intel.discretionarySpend, activeCurrencySymbol)})", color = D3Colors.SignalBright, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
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
                            shape = RoundedCornerShape(12.dp),
                            color = LedgeKitDesign.colors.surfacePrimary,
                            border = BorderStroke(0.7.dp, LedgeKitDesign.colors.borderPrimary),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(m.category, color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                                    Text("Prior ${formatINR(m.priorAvg)}/mo → Recent ${formatINR(m.recentAvg)}/mo", color = LedgeKitDesign.colors.textSecondary, fontSize = LedgeKitTextStyles.Micro.fontSize)
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isUp) LedgeKitDesign.colors.surfaceErrorSubtle else LedgeKitDesign.colors.surfaceSuccessSubtle
                                ) {
                                    Text(
                                        text = "${if (isUp) "↑" else "↓"} ${abs(m.changePct).roundToInt()}%",
                                        color = if (isUp) LedgeKitDesign.colors.textError else LedgeKitDesign.colors.textSuccess,
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
            // ================= TAB 5: COMPARE ANY TWO MONTHS =================
            5 -> {
                item {
                    InsightsMonthCompareSection(
                        transactions = scopedTransactions,
                        categories = state.categories,
                        currencySymbol = activeCurrencySymbol
                    )
                }
            }
        }

        item { Spacer(Modifier.height(76.dp)) }
    }
}
