package com.ledgekit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.BudgetRolloverEngine
import com.ledgekit.app.data.LedgerQueries
import com.ledgekit.app.data.effectiveAmountPaise
import com.ledgekit.app.data.effectiveLimitAmountPaise
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TransactionTagEngine
import com.ledgekit.app.data.TxType
import com.ledgekit.app.ui.components.formatCompactINR
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.components.LedgeKitAnimatedAmount
import androidx.compose.animation.animateContentSize
import com.ledgekit.app.ui.components.TactileCircularProgressRing
import com.ledgekit.app.ui.theme.D3SpringPreset
import com.ledgekit.app.ui.theme.D3Springs
import com.ledgekit.app.ui.components.TactileChunkedProgressBar
import com.ledgekit.app.ui.components.TactileFloatingPillBadge
import com.ledgekit.app.ui.components.TactileBentoMetricTile
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.components.d3SpringPress
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitSpacing
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import com.ledgekit.app.viewmodel.FinanceUiState
import kotlinx.coroutines.flow.Flow
import androidx.compose.ui.platform.LocalContext
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.FeatureFlagsStore
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.util.*

@Composable
fun HomeScreen(
    state: FinanceUiState,
    pagedTransactions: Flow<PagingData<TransactionEntity>>? = null,
    onSelectWallet: (Long?) -> Unit,
    onMarkPaid: (TransactionEntity) -> Unit,
    onEditTx: (TransactionEntity) -> Unit,
    onDeleteTx: (TransactionEntity) -> Unit,
    onImportCashewSql: () -> Unit,
    onViewAllTransactions: () -> Unit = {},
    onOpenExplore: () -> Unit = {},
    onOpenMileage: () -> Unit = {},
    onOpenBills: () -> Unit = {},
    onOpenSplits: () -> Unit = {},
    onOpenWeight: () -> Unit = {},
    onOpenAskLedgeKit: () -> Unit = {},
    onOpenBusinessHub: () -> Unit = {},
    onOpenMore: () -> Unit = {},
    onFabVisibleChange: (Boolean) -> Unit = {},
    onBulkCategory: (Set<Long>, Long) -> Unit = { _, _ -> },
    onBulkTag: (Set<Long>, String, Boolean) -> Unit = { _, _, _ -> },
    onBulkWallet: (Set<Long>, Long) -> Unit = { _, _ -> },
    onBulkBudgetExclude: (Set<Long>, Boolean) -> Unit = { _, _ -> },
    onBulkDelete: (Set<Long>) -> Unit = {}
) {
    var selectedCategoryFilterId by remember { mutableStateOf<Long?>(null) }
    var searchVisible by remember { mutableStateOf(false) }
    var quickSearch by remember { mutableStateOf("") }
    var sortNewestFirst by remember { mutableStateOf(true) }
    var selectedTagFilter by remember { mutableStateOf<String?>(null) }
    var selectedTxIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val pagedItems = pagedTransactions?.collectAsLazyPagingItems()
    // Disable unfiltered paged feed on unscoped multi-currency ledgers so foreign-currency rows
    // never appear under primary-currency day-net headers.
    val usePagedFeed = pagedItems != null &&
        selectedCategoryFilterId == null &&
        selectedTagFilter == null &&
        selectedTxIds.isEmpty() &&
        quickSearch.isBlank() &&
        sortNewestFirst &&
        !(state.selectedWalletId == null && state.isMultiCurrency)


    val greetingText = remember {
        when (LocalTime.now(ZoneId.systemDefault()).hour) {
            in 0..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            else -> "Good evening"
        }
    }
    val displayName = remember(state.userName, state.userEmail) {
        val rawName = state.userName?.trim().orEmpty()
        val isPlaceholder = rawName.isBlank() || rawName.equals("Local User", ignoreCase = true) || rawName.equals("LedgeKit User", ignoreCase = true)
        when {
            !isPlaceholder -> rawName
            !state.userEmail.isNullOrBlank() && !state.userEmail.equals("offline@local", ignoreCase = true) ->
                state.userEmail.substringBefore("@").replace(".", " ").replaceFirstChar { it.uppercase() }
            else -> ""
        }
    }

    val homeContext = LocalContext.current
    val nowMillis = System.currentTimeMillis()
    val todayKey = DateTimeFormatters.formatIsoDate(nowMillis)
    val zone = ZoneId.systemDefault()
    val todayDate = remember(todayKey) { Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate() }
    val dayOfMonth = todayDate.dayOfMonth
    val daysInMonth = todayDate.lengthOfMonth()
    // Calendar-month days remaining inclusive of today (e.g. 31 on day 1 of a 31-day month, 1 on the last day)
    val daysRemaining = (daysInMonth - dayOfMonth + 1).coerceAtLeast(1)
    val startLabel = remember(todayKey) {
        DateTimeFormatters.formatShortDayMonth(todayDate.withDayOfMonth(1).atStartOfDay(zone).toInstant().toEpochMilli())
    }
    val endLabel = remember(todayKey, daysInMonth) {
        DateTimeFormatters.formatShortDayMonth(todayDate.withDayOfMonth(daysInMonth).atStartOfDay(zone).toInstant().toEpochMilli())
    }

    val rolloverEnabled by remember(homeContext) {
        FeatureFlagsStore.budgetRolloverFlow(homeContext)
    }.collectAsStateWithLifecycle()
    val walletScopedBudgets = remember(state.budgets, state.wallets, state.selectedWalletId) {
        if (state.selectedWalletId == null) {
            val primaryIds = LedgerQueries.primaryCurrencyWalletIds(state.wallets)
            if (primaryIds.isEmpty()) state.budgets
            else state.budgets.filter { it.walletId == null || it.walletId in primaryIds }
        } else {
            state.budgets.filter { it.walletId == null || it.walletId == state.selectedWalletId }
        }
    }
    val activeSummaryBudgets = remember(walletScopedBudgets, state.categories) {
        LedgerQueries.dedupeOverlappingBudgets(walletScopedBudgets, state.categories)
    }
    val totalBudgetLimit = remember(
        activeSummaryBudgets, state.categories, state.transactions, state.wallets, state.selectedWalletId, rolloverEnabled, todayKey
    ) {
        if (activeSummaryBudgets.isEmpty()) {
            25000.0
        } else {
            val totalPaise = activeSummaryBudgets.sumOf { b ->
                if (rolloverEnabled && b.periodDays == 30) {
                    BudgetRolloverEngine.compute(
                        budget = b,
                        categories = state.categories,
                        transactions = state.transactions,
                        rolloverEnabled = true,
                        wallets = state.wallets,
                        selectedWalletId = state.selectedWalletId,
                        nowMillis = nowMillis
                    ).effectiveLimitPaise
                } else {
                    b.effectiveLimitAmountPaise
                }
            }
            Money.fromPaise(totalPaise)
        }
    }
    val totalBudgetSpent = remember(
        activeSummaryBudgets, state.transactions, state.categories, state.wallets, state.selectedWalletId, todayKey
    ) {
        if (activeSummaryBudgets.isNotEmpty()) {
            Money.fromPaise(
                LedgerQueries.combinedBudgetsSpentPaise(
                    budgets = activeSummaryBudgets,
                    transactions = state.transactions,
                    categories = state.categories,
                    wallets = state.wallets,
                    selectedWalletId = state.selectedWalletId,
                    nowMillis = nowMillis
                )
            )
        } else {
            state.monthExpense
        }
    }
    val budgetPct = ((totalBudgetSpent / totalBudgetLimit.coerceAtLeast(1.0)) * 100.0).toInt().coerceIn(0, 999)
    val remainingBudget = (totalBudgetLimit - totalBudgetSpent).coerceAtLeast(0.0)
    val dailyAllowance = remainingBudget / daysRemaining

    val debtScopedTransactions = remember(state.transactions, state.wallets, state.selectedWalletId) {
        LedgerQueries.scopeTransactions(
            transactions = state.transactions,
            wallets = state.wallets,
            selectedWalletId = state.selectedWalletId,
            includeIncomingTransfers = false
        )
    }
    val lentTotal = remember(debtScopedTransactions) {
        Money.fromPaise(LedgerQueries.lentPaise(debtScopedTransactions))
    }
    val lentCount = remember(debtScopedTransactions) {
        debtScopedTransactions.count { it.type == TxType.LENT && LedgerQueries.isCounted(it) }
    }
    val borrowedTotal = remember(debtScopedTransactions) {
        Money.fromPaise(LedgerQueries.borrowedPaise(debtScopedTransactions))
    }
    val borrowedCount = remember(debtScopedTransactions) {
        debtScopedTransactions.count { it.type == TxType.BORROWED && LedgerQueries.isCounted(it) }
    }

    val topCategories = remember(state.categories) {
        state.categories.filter { it.parentCategoryId == null && !it.isIncome }
    }

    val tagsWithCounts = remember(state.filteredTransactions) {
        TransactionTagEngine.allTags(state.filteredTransactions)
    }

    val filteredList = remember(state.filteredTransactions, state.categories, selectedCategoryFilterId, selectedTagFilter, quickSearch) {
        val catMap = state.categories.associateBy { it.id }
        val q = quickSearch.trim().lowercase()
        state.filteredTransactions.filter { tx ->
            val catMatch = if (selectedCategoryFilterId == null) true else {
                val c = catMap[tx.categoryId]
                tx.categoryId == selectedCategoryFilterId || c?.parentCategoryId == selectedCategoryFilterId
            }
            val tagMatch = if (selectedTagFilter == null) true else {
                selectedTagFilter in TransactionTagEngine.extractTags(tx.note)
            }
            val searchMatch = if (q.isEmpty()) true else {
                val c = catMap[tx.categoryId]
                Money.relaxedSearchMatches(q, tx.title, tx.note, c?.name ?: "")
            }
            catMatch && tagMatch && searchMatch
        }
    }

    val endOfTodayMillis = remember(todayKey) { LedgerQueries.endOfDayMillis(nowMillis) }

    val upcomingList = remember(filteredList, endOfTodayMillis) {
        filteredList
            .filter { !it.isPaid || it.dateMillis > endOfTodayMillis }
            .sortedBy { it.dateMillis }
    }

    val groupedByDay = remember(filteredList, sortNewestFirst, endOfTodayMillis) {
        val settled = filteredList.filter { it.isPaid && it.dateMillis <= endOfTodayMillis }
        val ordered = if (sortNewestFirst) {
            settled.sortedByDescending { it.dateMillis }
        } else {
            settled.sortedBy { it.dateMillis }
        }
        val map = linkedMapOf<String, MutableList<TransactionEntity>>()
        for (tx in ordered) {
            val k = DateTimeFormatters.formatIsoDate(tx.dateMillis)
            map.getOrPut(k) { mutableListOf() }.add(tx)
        }
        map.entries.toList()
    }

    val listState = rememberLazyListState()
    LaunchedEffect(listState) {
        var prevIndex = listState.firstVisibleItemIndex
        var prevOffset = listState.firstVisibleItemScrollOffset
        snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
            .collect { (idx, offset) ->
                val atTop = idx == 0 && offset < 24
                if (atTop) {
                    onFabVisibleChange(true)
                } else {
                    val scrollingDown = idx > prevIndex || (idx == prevIndex && offset > prevOffset + 8)
                    val scrollingUp = idx < prevIndex || (idx == prevIndex && offset < prevOffset - 8)
                    if (scrollingDown) onFabVisibleChange(false)
                    else if (scrollingUp) onFabVisibleChange(true)
                }
                prevIndex = idx
                prevOffset = offset
            }
    }

    val homeCs = LedgeKitDesign.colors
    val isLightSurface = !state.darkTheme

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Top Header + Greeting + Account Cards + Budget + Lent/Borrowed + Balance Curve
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val todayHeadingDate = remember(todayKey) { DateTimeFormatters.formatShortDayMonth(nowMillis) }
                val homeCtx = LocalContext.current
                val showMileagePill = remember(homeCtx) { FeatureFlagsStore.isMileageModuleEnabled(homeCtx) }

                // Editorial Ledger Header: orientation first, quiet monochrome tool strip second
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = LedgeKitSpacing.S50, vertical = LedgeKitSpacing.S25),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (displayName.isNotBlank()) "$greetingText, $todayHeadingDate" else todayHeadingDate,
                            style = LedgeKitTextStyles.Caption4,
                            color = homeCs.textTertiary
                        )
                        Text(
                            text = if (displayName.isNotBlank()) displayName else greetingText,
                            style = LedgeKitTextStyles.Heading4,
                            color = homeCs.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = homeCs.surfacePrimary,
                            border = BorderStroke(1.dp, homeCs.borderPrimary),
                            modifier = Modifier
                                .size(38.dp)
                                .d3SpringPress(pressedScale = 0.94f) {
                                    searchVisible = !searchVisible
                                    if (!searchVisible) quickSearch = ""
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.Search,
                                    contentDescription = "Search",
                                    tint = if (searchVisible) TactileVelocityTokens.royalBlueCta else homeCs.textPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = TactileVelocityTokens.royalBlueCta.copy(alpha = 0.14f),
                            modifier = Modifier
                                .size(38.dp)
                                .d3SpringPress(pressedScale = 0.94f, onClick = onOpenAskLedgeKit)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.AutoAwesome,
                                    contentDescription = "Ask LedgeKit",
                                    tint = TactileVelocityTokens.royalBlueCta,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = homeCs.surfacePrimary,
                            border = BorderStroke(1.dp, homeCs.borderPrimary),
                            modifier = Modifier
                                .size(38.dp)
                                .d3SpringPress(pressedScale = 0.94f, onClick = onOpenMore)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.MoreHoriz,
                                    contentDescription = "More & Settings",
                                    tint = homeCs.textPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                if (searchVisible) {
                    OutlinedTextField(
                        value = quickSearch,
                        onValueChange = { quickSearch = it },
                        placeholder = { Text("Search Tea, Petrol, Biryani...") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Quiet monochrome module strip — uniform surface and hairline border, restrained icon tint
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val quickTools = buildList {
                        add(Triple("Net Worth", Icons.Default.AccountBalance, Pair(CoreColors.Green500, onOpenBusinessHub)))
                        add(Triple("OrderVault", Icons.Default.Explore, Pair(MaterialTheme.colorScheme.primary, onOpenExplore)))
                        if (showMileagePill) {
                            add(Triple("Mileage", Icons.Default.LocalGasStation, Pair(CoreColors.Green400, onOpenMileage)))
                        }
                        add(Triple("Bills", Icons.Default.EventRepeat, Pair(CoreColors.Yellow500, onOpenBills)))
                        add(Triple("Splits", Icons.Default.Groups, Pair(CoreColors.Primary350, onOpenSplits)))
                        add(Triple("Weight", Icons.Default.MonitorWeight, Pair(homeCs.textSecondary, onOpenWeight)))
                    }
                    quickTools.forEach { (label, icon, tintAndAction) ->
                        val (iconTint, onClickAction) = tintAndAction
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = homeCs.surfacePrimary,
                            border = BorderStroke(1.dp, homeCs.borderPrimary),
                            modifier = Modifier.d3SpringPress(pressedScale = 0.95f, onClick = onClickAction)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(icon, contentDescription = label, tint = iconTint, modifier = Modifier.size(15.dp))
                                Text(
                                    text = label,
                                    color = homeCs.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // 3-Card Wallet Strip: All Wallets + individual wallets (e.g. Expense Tracker, Kulfi Business)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    item(key = "all_wallets_card") {
                        val allSelected = state.selectedWalletId == null
                        val allNeg = state.totalBalance < 0.0
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = homeCs.surfacePrimary,
                            border = BorderStroke(
                                width = if (allSelected) 1.5.dp else 1.dp,
                                color = if (allSelected) TactileVelocityTokens.royalBlueCta else homeCs.borderPrimary
                            ),
                            modifier = Modifier
                                .width(178.dp)
                                .d3SpringPress(pressedScale = 0.97f) { onSelectWallet(null) }
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "All Wallets",
                                        color = if (allSelected) TactileVelocityTokens.royalBlueCta else homeCs.textSecondary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(if (allSelected) TactileVelocityTokens.royalBlueCta else homeCs.borderPrimary)
                                    )
                                }
                                LedgeKitAnimatedAmount(
                                    amount = state.totalBalance,
                                    prefix = if (allNeg) "▾ " else "",
                                    formatter = { formatINR(it, state.totalBalanceCurrencySymbol) },
                                    color = if (allNeg) homeCs.textError else homeCs.textPrimary,
                                    style = LedgeKitTextStyles.Body1
                                )
                                Text(
                                    text = "${state.transactions.size} entries",
                                    color = homeCs.textTertiary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    items(state.wallets, key = { it.id }) { w ->
                        val isSelected = state.selectedWalletId == w.id
                        val wTxCount = state.transactions.count { it.walletId == w.id || it.toWalletId == w.id }
                        val wHasLoans = state.transactions.any {
                            it.walletId == w.id &&
                                LedgerQueries.isCounted(it) &&
                                (it.type == TxType.LENT || it.type == TxType.BORROWED)
                        }
                        val wBal = state.walletBalance(w)
                        val isNeg = wBal < 0.0
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = homeCs.surfacePrimary,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) TactileVelocityTokens.royalBlueCta else homeCs.borderPrimary
                            ),
                            modifier = Modifier
                                .width(178.dp)
                                .d3SpringPress(pressedScale = 0.97f) {
                                    onSelectWallet(if (isSelected) null else w.id)
                                }
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = w.name,
                                        color = if (isSelected) TactileVelocityTokens.royalBlueCta else homeCs.textSecondary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(if (isSelected) TactileVelocityTokens.royalBlueCta else homeCs.borderPrimary)
                                    )
                                }
                                LedgeKitAnimatedAmount(
                                    amount = wBal,
                                    prefix = if (isNeg) "▾ " else "",
                                    formatter = { formatINR(it, w.currencySymbol.ifBlank { "₹" }) },
                                    color = if (isNeg) homeCs.textError else homeCs.textPrimary,
                                    style = LedgeKitTextStyles.Body1
                                )
                                Text(
                                    text = if (wHasLoans) "$wTxCount tx • loans" else "$wTxCount entries",
                                    color = homeCs.textTertiary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Monthly Budget Instrument — responsive Canvas pace ruler with calendar ticks and hairline Today marker
                val todayFraction = (dayOfMonth.toFloat() / daysInMonth.toFloat()).coerceIn(0.02f, 0.98f)
                val spendFraction = (totalBudgetSpent / totalBudgetLimit.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
                val isOverBudget = totalBudgetSpent > totalBudgetLimit
                val isAheadOfPace = !isOverBudget && spendFraction > (todayFraction + 0.06f)
                val paceAccent = when {
                    isOverBudget -> CoreColors.Red500
                    isAheadOfPace -> CoreColors.Yellow500
                    else -> CoreColors.Green500
                }
                val paceLabel = when {
                    isOverBudget -> "Over budget"
                    isAheadOfPace -> "Spending fast"
                    else -> "On pace"
                }
                val overAmount = (totalBudgetSpent - totalBudgetLimit).coerceAtLeast(0.0)

                // Monthly Budget Hero Card (serene single-accent surfacePrimary)
                val heroInk = homeCs.textPrimary
                val heroMuted = homeCs.textSecondary
                val heroBarColor = when {
                    isOverBudget -> Color(0xFFEF4444)
                    isAheadOfPace -> Color(0xFFF59E0B)
                    else -> TactileVelocityTokens.royalBlueCta
                }
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = homeCs.surfacePrimary,
                    border = BorderStroke(1.dp, homeCs.borderPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Top row: label + floating status pill
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (rolloverEnabled && activeSummaryBudgets.any { it.periodDays == 30 }) {
                                    "Monthly pace • rollover"
                                } else {
                                    "Monthly pace"
                                },
                                color = heroMuted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            TactileFloatingPillBadge(
                                text = "$paceLabel • $daysRemaining ${if (daysRemaining == 1) "day" else "days"} left",
                                containerColor = if (isOverBudget) TactileVelocityTokens.pastelRoseBg() else TactileVelocityTokens.royalFrostedPillBg(),
                                contentColor = if (isOverBudget) TactileVelocityTokens.pastelRoseText() else TactileVelocityTokens.softIceBlueInk()
                            )
                        }

                        // Hero circular ring + spent vs limit (Vesper-inspired spring ring)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateContentSize(D3Springs.spec(D3SpringPreset.SETTLE)),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                LedgeKitAnimatedAmount(
                                    amount = totalBudgetSpent,
                                    formatter = { formatINR(it, state.totalBalanceCurrencySymbol) },
                                    color = heroInk,
                                    style = LedgeKitTextStyles.Heading4
                                )
                                Text(
                                    text = "of ${formatINR(totalBudgetLimit, state.totalBalanceCurrencySymbol)}",
                                    color = heroMuted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            TactileCircularProgressRing(
                                progress = spendFraction,
                                size = 64.dp,
                                strokeWidth = 6.dp,
                                activeColor = heroBarColor,
                                trackColor = TactileVelocityTokens.limeMeterTrack(),
                                labelColor = heroInk,
                                labelOverride = "$budgetPct%"
                            )
                        }

                        // Chunked 6-segment spring progress bar
                        TactileChunkedProgressBar(
                            progress = spendFraction,
                            segments = 6,
                            activeColor = heroBarColor,
                            trackColor = TactileVelocityTokens.limeMeterTrack(),
                            height = 8.dp
                        )

                        // Inner frosted sub-card with daily allowance + royal-blue pill CTA
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = homeCs.surfaceSecondary,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "$startLabel – $endLabel • Day $dayOfMonth of $daysInMonth",
                                        color = homeCs.textTertiary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = if (isOverBudget) {
                                            "Over by ${formatINR(overAmount, state.totalBalanceCurrencySymbol)}"
                                        } else {
                                            "${formatINR(dailyAllowance, state.totalBalanceCurrencySymbol)}/day safe spend"
                                        },
                                        color = if (isOverBudget) homeCs.textError else homeCs.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = TactileVelocityTokens.royalBlueCta,
                                    modifier = Modifier.d3SpringPress(pressedScale = 0.94f, onClick = onViewAllTransactions)
                                ) {
                                    Text(
                                        text = "Activity",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Lent & Borrowed Bento Metric Tiles Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TactileBentoMetricTile(
                        title = "Lent",
                        value = formatINR(lentTotal, state.totalBalanceCurrencySymbol),
                        icon = Icons.Default.ArrowUpward,
                        iconTint = TactileVelocityTokens.pastelGreenText(),
                        iconBg = TactileVelocityTokens.pastelGreenBg(),
                        deltaBadge = "x$lentCount • All Time",
                        deltaBg = TactileVelocityTokens.pastelGreenBg(),
                        deltaInk = TactileVelocityTokens.pastelGreenText(),
                        modifier = Modifier.weight(1f)
                    )
                    TactileBentoMetricTile(
                        title = "Borrowed",
                        value = formatINR(borrowedTotal, state.totalBalanceCurrencySymbol),
                        icon = Icons.Default.ArrowDownward,
                        iconTint = TactileVelocityTokens.pastelRoseText(),
                        iconBg = TactileVelocityTokens.pastelRoseBg(),
                        deltaBadge = "x$borrowedCount • All Time",
                        deltaBg = TactileVelocityTokens.pastelRoseBg(),
                        deltaInk = TactileVelocityTokens.pastelRoseText(),
                        modifier = Modifier.weight(1f)
                    )
                }

                // Balance / Net Trend Line Card
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = homeCs.surfaceSecondary,
                    border = BorderStroke(1.dp, homeCs.borderPrimary),
                    modifier = Modifier.fillMaxWidth().height(110.dp)
                ) {
                    val points = remember(state.filteredTransactions, state.selectedWalletId, endOfTodayMillis) {
                        val recent = state.filteredTransactions
                            .filter { it.isPaid && it.dateMillis <= endOfTodayMillis }
                            .sortedByDescending { it.dateMillis }
                            .take(16)
                            .reversed()
                        if (recent.size < 2) listOf(100.0, 80.0, 65.0, 40.0, 20.0)
                        else {
                            var runningPaise = 0L
                            recent.map { tx ->
                                val amt = tx.effectiveAmountPaise
                                runningPaise += when (tx.type) {
                                    TxType.INCOME, TxType.BORROWED -> amt
                                    TxType.EXPENSE, TxType.LENT -> -amt
                                    TxType.TRANSFER -> when {
                                        state.selectedWalletId == null -> 0L
                                        tx.walletId == state.selectedWalletId -> -amt
                                        tx.toWalletId == state.selectedWalletId -> amt
                                        else -> 0L
                                    }
                                    else -> 0L
                                }
                                Money.fromPaise(runningPaise)
                            }
                        }
                    }
                    Box(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                        val trendStrokeColor = homeCs.textSecondary
                        Text(
                            text = formatCompactINR(state.totalBalance, state.totalBalanceCurrencySymbol),
                            color = homeCs.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.align(Alignment.CenterStart)
                        )
                        Canvas(modifier = Modifier.fillMaxSize().padding(start = 52.dp, top = 8.dp, bottom = 8.dp)) {
                            val minV = points.minOrNull() ?: 0.0
                            val maxV = points.maxOrNull() ?: 1.0
                            val span = (maxV - minV).coerceAtLeast(1.0)
                            val path = Path()
                            points.forEachIndexed { idx, v ->
                                val x = if (points.size == 1) 0f else (idx.toFloat() / (points.size - 1)) * size.width
                                val y = size.height - (((v - minV) / span).toFloat() * size.height)
                                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            drawPath(
                                path = path,
                                color = trendStrokeColor,
                                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }
                }
            }
        }

        // Multi-Currency Subtotals Strip (shown only when wallets span 2+ currencies)
        if (state.selectedWalletId == null && state.isMultiCurrency) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = homeCs.surfaceSecondary,
                    border = BorderStroke(1.dp, homeCs.borderPrimary),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "BALANCES BY CURRENCY (NO FX CONVERSION)",
                            color = homeCs.textTertiary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(state.currencySubtotals, key = { it.isoCode }) { sub ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = homeCs.surfacePrimary,
                                    border = BorderStroke(0.8.dp, homeCs.borderPrimary)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = sub.isoCode,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Text(
                                            text = formatINR(sub.totalBalance, sub.symbol),
                                            color = homeCs.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Compact 3D Category Filter Pills
        if (topCategories.isNotEmpty()) {
            item(key = "home_category_pills") {
                HomeCategoryFilterRow(
                    categories = topCategories,
                    selectedCategoryId = selectedCategoryFilterId,
                    onSelectCategory = { selectedCategoryFilterId = it }
                )
            }
        }

        if (tagsWithCounts.isNotEmpty()) {
            item(key = "home_tag_filter_row") {
                HomeTagFilterRow(
                    tagsWithCounts = tagsWithCounts,
                    selectedTag = selectedTagFilter,
                    onSelectTag = { selectedTagFilter = it }
                )
            }
        }
        if (selectedTxIds.isNotEmpty()) {
            item(key = "home_bulk_edit_bar") {
                HomeBulkEditBar(
                    selectedIds = selectedTxIds,
                    allVisibleIds = filteredList.map { it.id },
                    categories = state.categories,
                    wallets = state.wallets,
                    existingTags = tagsWithCounts.map { it.first },
                    onSelectAll = { selectedTxIds = filteredList.map { it.id }.toSet() },
                    onClearSelection = { selectedTxIds = emptySet() },
                    onBulkCategory = { catId -> onBulkCategory(selectedTxIds, catId) },
                    onBulkTag = { tag, add -> onBulkTag(selectedTxIds, tag, add) },
                    onBulkWallet = { wId -> onBulkWallet(selectedTxIds, wId) },
                    onBulkBudgetExclude = { excl -> onBulkBudgetExclude(selectedTxIds, excl) },
                    onBulkDelete = { onBulkDelete(selectedTxIds) }
                )
            }
        }
        homeTransactionFeedItems(
            state = state,
            upcomingList = upcomingList,
            groupedByDay = groupedByDay,
            usePagedFeed = usePagedFeed,
            pagedItems = pagedItems,
            endOfTodayMillis = endOfTodayMillis,
            sortNewestFirst = sortNewestFirst,
            onToggleSort = { sortNewestFirst = !sortNewestFirst },
            onEditTx = onEditTx,
            onImportCashewSql = onImportCashewSql,
            selectedTxIds = selectedTxIds,
            onToggleSelectTx = { txId ->
                selectedTxIds = if (txId in selectedTxIds) selectedTxIds - txId else selectedTxIds + txId
            }
        )
    }
}
