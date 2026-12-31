package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.components.ledgeKitOutlinedTextFieldColors

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.BudgetRolloverEngine
import com.ledgekit.app.data.LedgerQueries
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.effectiveAmountPaise
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.data.effectiveLimitAmountPaise
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TransactionTagEngine
import com.ledgekit.app.data.TxType
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.components.LedgeKitAnimatedAmount
import androidx.compose.animation.animateContentSize
import com.ledgekit.app.ui.components.TactileCircularProgressRing
import com.ledgekit.app.ui.theme.D3SpringPreset
import com.ledgekit.app.ui.theme.D3Springs
import com.ledgekit.app.ui.components.TactileChunkedProgressBar
import com.ledgekit.app.ui.components.d3SpringPress
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitLetterSpacing
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import com.ledgekit.app.viewmodel.FinanceUiState
import kotlinx.coroutines.flow.Flow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.FeatureFlagsStore
import java.time.Instant
import java.time.LocalTime
import java.time.YearMonth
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
    onOpenMonthlyInsights: () -> Unit = {},
    onOpenExplore: () -> Unit = {},
    onOpenMileage: () -> Unit = {},
    onOpenBills: () -> Unit = {},
    onOpenSplits: () -> Unit = {},
    onOpenWeight: () -> Unit = {},
    onOpenDebtManager: () -> Unit = {},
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
    var selectedBudgetMonth by remember { mutableStateOf(YearMonth.now()) }
    var isMonthFilterActive by remember { mutableStateOf(false) }
    val pagedItems = pagedTransactions?.collectAsLazyPagingItems()
    // Disable unfiltered paged feed on unscoped multi-currency ledgers so foreign-currency rows
    // never appear under primary-currency day-net headers.
    val usePagedFeed = pagedItems != null &&
        !isMonthFilterActive &&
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
    val currentYearMonth = remember(todayKey) { YearMonth.of(todayDate.year, todayDate.monthValue) }
    val selectedMonthRangeMillis = remember(selectedBudgetMonth, zone) {
        val start = selectedBudgetMonth.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val endExclusive = selectedBudgetMonth.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        start..(endExclusive - 1L)
    }
    val selectedBudgetAnchorMillis = remember(selectedBudgetMonth, currentYearMonth, selectedMonthRangeMillis, nowMillis) {
        if (selectedBudgetMonth == currentYearMonth) nowMillis else selectedMonthRangeMillis.last
    }
    val selectedMonthShortLabel = remember(selectedBudgetMonth) {
        com.ledgekit.app.data.MonthComparisonEngine.formatShortMonth(selectedBudgetMonth)
    }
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
        activeSummaryBudgets, state.categories, state.transactions, state.wallets, state.selectedWalletId, rolloverEnabled, selectedBudgetAnchorMillis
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
                        nowMillis = selectedBudgetAnchorMillis
                    ).effectiveLimitPaise
                } else {
                    b.effectiveLimitAmountPaise
                }
            }
            Money.fromPaise(totalPaise)
        }
    }
    val totalBudgetSpent = remember(
        activeSummaryBudgets, state.transactions, state.categories, state.wallets, state.selectedWalletId, selectedBudgetAnchorMillis, selectedMonthRangeMillis
    ) {
        if (activeSummaryBudgets.isNotEmpty()) {
            Money.fromPaise(
                LedgerQueries.combinedBudgetsSpentPaise(
                    budgets = activeSummaryBudgets,
                    transactions = state.transactions,
                    categories = state.categories,
                    wallets = state.wallets,
                    selectedWalletId = state.selectedWalletId,
                    nowMillis = selectedBudgetAnchorMillis
                )
            )
        } else if (selectedBudgetMonth == currentYearMonth) {
            state.monthExpense
        } else {
            val scoped = LedgerQueries.scopeTransactions(
                transactions = state.transactions,
                wallets = state.wallets,
                selectedWalletId = state.selectedWalletId,
                includeIncomingTransfers = false
            )
            Money.fromPaise(
                scoped.filter { it.type == TxType.EXPENSE && it.dateMillis in selectedMonthRangeMillis }
                    .sumOf { it.effectiveAmountPaise }
            )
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

    val debtInExpenseTrackerEnabled by FeatureFlagsStore.debtInExpenseTrackerFlow(homeContext).collectAsState()
    val filteredList = remember(state.filteredTransactions, state.categories, selectedCategoryFilterId, selectedTagFilter, quickSearch, debtInExpenseTrackerEnabled, isMonthFilterActive, selectedMonthRangeMillis) {
        val catMap = state.categories.associateBy { it.id }
        val q = quickSearch.trim().lowercase()
        state.filteredTransactions.filter { tx ->
            if (isMonthFilterActive && tx.dateMillis !in selectedMonthRangeMillis) {
                return@filter false
            }
            if (!debtInExpenseTrackerEnabled && (tx.type == TxType.LENT || tx.type == TxType.BORROWED)) {
                return@filter false
            }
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
    val homeFocusManager = LocalFocusManager.current
    val homeKeyboardController = LocalSoftwareKeyboardController.current
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            homeFocusManager.clearFocus(force = true)
            homeKeyboardController?.hide()
        }
    }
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

    val palette = homePalette(homeCs.isDark)

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgCanvas),
        contentPadding = PaddingValues(bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Top Header + Quiet Module Strip + 3-Card Wallets + Monthly Budget + Lent/Borrowed + Net Balance Curve
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp)
            ) {
                val todayHeadingDate = remember(todayKey) { DateTimeFormatters.formatShortDayMonth(nowMillis) }
                val homeCtx = LocalContext.current
                val showMileagePill = remember(homeCtx) { FeatureFlagsStore.isMileageModuleEnabled(homeCtx) }

                // Editorial Header (exact prototype proportions: 11sp subtitle + 21sp bold title + 3x 36dp buttons)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Text(
                            text = if (displayName.isNotBlank()) "$todayHeadingDate · $greetingText" else todayHeadingDate,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.Medium,
                            color = palette.txSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (displayName.isNotBlank()) displayName else "LedgeKit",
                            fontSize = LedgeKitTextStyles.Title1.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = LedgeKitLetterSpacing.Snug,
                            lineHeight = LedgeKitTextStyles.Body3.lineHeight,
                            color = palette.txPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = palette.s1,
                            border = BorderStroke(1.dp, palette.bd),
                            modifier = Modifier
                                .size(36.dp)
                                .d3SpringPress(pressedScale = 0.94f) {
                                    searchVisible = !searchVisible
                                    if (!searchVisible) quickSearch = ""
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.Search,
                                    contentDescription = "Search",
                                    tint = if (searchVisible) palette.act else palette.txPrimary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = palette.acs,
                            modifier = Modifier
                                .size(36.dp)
                                .d3SpringPress(pressedScale = 0.94f, onClick = onOpenAskLedgeKit)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.AutoAwesome,
                                    contentDescription = "Ask LedgeKit",
                                    tint = palette.act,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = palette.s1,
                            border = BorderStroke(1.dp, palette.bd),
                            modifier = Modifier
                                .size(36.dp)
                                .d3SpringPress(pressedScale = 0.94f, onClick = onOpenMore)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.MoreHoriz,
                                    contentDescription = "More & Settings",
                                    tint = palette.txPrimary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }

                if (searchVisible) {
                    OutlinedTextField(
                        value = quickSearch,
                        onValueChange = { quickSearch = it },
                        placeholder = { Text("Search Tea, Petrol, Biryani...", fontSize = LedgeKitTextStyles.Body6.fontSize) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = ledgeKitOutlinedTextFieldColors()
                    )
                }

                // Quiet Module Strip (sleek 32dp height pills matching prototype)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val quickTools = buildList {
                        add(Triple("Net Worth", Icons.Default.AccountBalance, onOpenBusinessHub))
                        add(Triple("OrderVault", Icons.Default.Explore, onOpenExplore))
                        add(Triple("Recurring", Icons.Default.EventRepeat, onOpenBills))
                        if (showMileagePill) {
                            add(Triple("Mileage", Icons.Default.LocalGasStation, onOpenMileage))
                        }
                        add(Triple("Debt Manager", Icons.Default.SwapHoriz, onOpenDebtManager))
                        add(Triple("Weight", Icons.Default.MonitorWeight, onOpenWeight))
                        add(Triple("Split", Icons.Default.Groups, onOpenSplits))
                    }
                    quickTools.forEach { (label, icon, onClickAction) ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = palette.s1,
                            border = BorderStroke(1.dp, palette.bd),
                            modifier = Modifier
                                .height(32.dp)
                                .d3SpringPress(pressedScale = 0.95f, onClick = onClickAction)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(icon, contentDescription = label, tint = palette.txSecondary, modifier = Modifier.size(14.dp))
                                Text(
                                    text = label,
                                    color = palette.txSecondary,
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                HomeWalletStrip(
                    state = state,
                    palette = palette,
                    onSelectWallet = onSelectWallet
                )

                // Monthly Budget Hero Card (exact prototype serenity & proportions)
                val todayFraction = (dayOfMonth.toFloat() / daysInMonth.toFloat()).coerceIn(0.02f, 0.98f)
                val spendFraction = (totalBudgetSpent / totalBudgetLimit.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
                val isOverBudget = totalBudgetSpent > totalBudgetLimit
                val isAheadOfPace = !isOverBudget && spendFraction > (todayFraction + 0.06f)
                val paceLabel = when {
                    isOverBudget -> "Over budget"
                    isAheadOfPace -> "Spending fast"
                    else -> "On track"
                }
                val pacePillBg = when {
                    isOverBudget -> palette.erBg
                    isAheadOfPace -> palette.warnBg
                    else -> palette.okBg
                }
                val pacePillFg = when {
                    isOverBudget -> palette.er
                    isAheadOfPace -> palette.warn
                    else -> palette.ok
                }
                val overAmount = (totalBudgetSpent - totalBudgetLimit).coerceAtLeast(0.0)
                val leftAmount = (totalBudgetLimit - totalBudgetSpent).coerceAtLeast(0.0)
                val heroBarColor = when {
                    isOverBudget -> palette.er
                    isAheadOfPace -> palette.warn
                    else -> palette.ac
                }

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = palette.s1,
                    border = BorderStroke(1.dp, palette.bd),
                    modifier = Modifier
                        .fillMaxWidth()
                        .d3SpringPress(pressedScale = 0.985f, onClick = onOpenMonthlyInsights)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 15.dp),
                        verticalArrangement = Arrangement.spacedBy(11.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (rolloverEnabled && activeSummaryBudgets.any { it.periodDays == 30 }) {
                                    "Monthly budget • rollover"
                                } else {
                                    "Monthly budget"
                                },
                                color = palette.txSecondary,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = pacePillBg
                            ) {
                                Text(
                                    text = paceLabel,
                                    color = pacePillFg,
                                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }

                        // Month switcher — updates Monthly Budget card & filters transactions below
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = palette.s2,
                                border = BorderStroke(1.dp, palette.bd)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                ) {
                                    IconButton(
                                        onClick = {
                                            selectedBudgetMonth = selectedBudgetMonth.minusMonths(1)
                                            isMonthFilterActive = true
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.ChevronLeft,
                                            contentDescription = "Previous month",
                                            tint = palette.txPrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Text(
                                        text = selectedMonthShortLabel,
                                        color = palette.txPrimary,
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp)
                                    )
                                    val canGoNext = selectedBudgetMonth.isBefore(currentYearMonth)
                                    IconButton(
                                        onClick = {
                                            if (canGoNext) {
                                                selectedBudgetMonth = selectedBudgetMonth.plusMonths(1)
                                                isMonthFilterActive = true
                                            }
                                        },
                                        enabled = canGoNext,
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.ChevronRight,
                                            contentDescription = "Next month",
                                            tint = if (canGoNext) palette.txPrimary else palette.txSecondary.copy(alpha = 0.35f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                            if (isMonthFilterActive) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = TactileVelocityTokens.royalBlueCta.copy(alpha = 0.14f),
                                    modifier = Modifier.clickable {
                                        selectedBudgetMonth = currentYearMonth
                                        isMonthFilterActive = false
                                    }
                                ) {
                                    Text(
                                        text = "Filtering $selectedMonthShortLabel ×",
                                        color = TactileVelocityTokens.royalBlueCta,
                                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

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
                                    color = palette.txPrimary,
                                    style = LedgeKitTextStyles.Heading4.copy(
                                        fontSize = LedgeKitTextStyles.Heading4.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = LedgeKitLetterSpacing.Tight
                                    )
                                )
                                Text(
                                    text = if (isOverBudget) {
                                        "of ${formatINR(totalBudgetLimit, state.totalBalanceCurrencySymbol)} · Over ${formatINR(overAmount, state.totalBalanceCurrencySymbol)}"
                                    } else {
                                        "of ${formatINR(totalBudgetLimit, state.totalBalanceCurrencySymbol)} · Left ${formatINR(leftAmount, state.totalBalanceCurrencySymbol)}"
                                    },
                                    color = palette.txSecondary,
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            TactileCircularProgressRing(
                                progress = spendFraction,
                                size = 54.dp,
                                strokeWidth = 5.dp,
                                activeColor = heroBarColor,
                                trackColor = palette.trk,
                                labelColor = palette.txPrimary,
                                labelOverride = "$budgetPct%"
                            )
                        }

                        TactileChunkedProgressBar(
                            progress = spendFraction,
                            segments = 6,
                            activeColor = heroBarColor,
                            trackColor = palette.trk,
                            height = 7.dp
                        )

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = palette.s2,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(1.dp)
                                ) {
                                    Text(
                                        text = "$daysRemaining ${if (daysRemaining == 1) "day" else "days"} left",
                                        color = palette.txSecondary,
                                        fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (isOverBudget) {
                                            "Over by ${formatINR(overAmount, state.totalBalanceCurrencySymbol)}"
                                        } else {
                                            "${formatINR(dailyAllowance, state.totalBalanceCurrencySymbol)}/day safe"
                                        },
                                        color = if (isOverBudget) palette.er else palette.txPrimary,
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = palette.ac,
                                    modifier = Modifier
                                        .height(30.dp)
                                        .d3SpringPress(pressedScale = 0.94f, onClick = onOpenMonthlyInsights)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 10.dp)
                                    ) {
                                        Text(
                                            text = "Month Insights",
                                            color = CoreColors.Grayscale00,
                                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (debtInExpenseTrackerEnabled) {
                    HomeLentBorrowedRow(
                        lentTotal = lentTotal,
                        lentCount = lentCount,
                        borrowedTotal = borrowedTotal,
                        borrowedCount = borrowedCount,
                        currencySymbol = state.totalBalanceCurrencySymbol,
                        palette = palette
                    )
                }

                HomeNetTrendCard(
                    state = state,
                    endOfTodayMillis = endOfTodayMillis,
                    palette = palette
                )
            }
        }

        // Multi-Currency Subtotals Strip (shown only when wallets span 2+ currencies)
        if (state.selectedWalletId == null && state.isMultiCurrency) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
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
                            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(state.currencySubtotals, key = { it.isoCode }) { sub ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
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
                                            color = LedgeKitDesign.colors.actionPrimary,
                                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = formatINR(sub.totalBalance, sub.symbol),
                                            color = homeCs.textPrimary,
                                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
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
