package com.ledgekit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.MonitorWeight
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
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
import com.ledgekit.app.data.BudgetRolloverEngine
import com.ledgekit.app.data.CategoryEmojiHelper
import com.ledgekit.app.data.LedgerQueries
import com.ledgekit.app.data.effectiveAmountPaise
import com.ledgekit.app.data.effectiveLimitAmountPaise
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.ui.components.formatCompactINR
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.components.formatDateOnly
import com.ledgekit.app.ui.components.LedgeKitAnimatedAmount
import com.ledgekit.app.ui.components.LedgeKitCard
import com.ledgekit.app.ui.components.LedgeKitHeroTitle
import com.ledgekit.app.ui.components.d3HairlineBorderColor
import com.ledgekit.app.ui.components.d3SpringPress
import com.ledgekit.app.ui.components.formatShortDate
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.D3Colors
import com.ledgekit.app.ui.theme.D3Radii
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitRadius
import com.ledgekit.app.ui.theme.LedgeKitSpacing
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import com.ledgekit.app.viewmodel.FinanceUiState
import kotlinx.coroutines.flow.Flow
import androidx.compose.ui.platform.LocalContext
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.FeatureFlagsStore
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
    onFabVisibleChange: (Boolean) -> Unit = {}
) {
    var dialPage by remember { mutableIntStateOf(0) }
    var selectedCategoryFilterId by remember { mutableStateOf<Long?>(null) }
    var searchVisible by remember { mutableStateOf(false) }
    var quickSearch by remember { mutableStateOf("") }
    var sortNewestFirst by remember { mutableStateOf(true) }
    val pagedItems = pagedTransactions?.collectAsLazyPagingItems()
    // Disable unfiltered paged feed on unscoped multi-currency ledgers so foreign-currency rows
    // never appear under primary-currency day-net headers.
    val usePagedFeed = pagedItems != null &&
        selectedCategoryFilterId == null &&
        quickSearch.isBlank() &&
        sortNewestFirst &&
        !(state.selectedWalletId == null && state.isMultiCurrency)


    val greetingText = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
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
    val calNow = remember(todayKey) { Calendar.getInstance().apply { timeInMillis = nowMillis } }
    val dayOfMonth = calNow.get(Calendar.DAY_OF_MONTH)
    val daysInMonth = calNow.getActualMaximum(Calendar.DAY_OF_MONTH)
    // Calendar-month days remaining inclusive of today (e.g. 31 on day 1 of a 31-day month, 1 on the last day)
    val daysRemaining = (daysInMonth - dayOfMonth + 1).coerceAtLeast(1)
    val startLabel = remember(todayKey) {
        val c = Calendar.getInstance().apply { timeInMillis = nowMillis; set(Calendar.DAY_OF_MONTH, 1) }
        DateTimeFormatters.formatShortDayMonth(c.timeInMillis)
    }
    val endLabel = remember(todayKey, daysInMonth) {
        val c = Calendar.getInstance().apply { timeInMillis = nowMillis; set(Calendar.DAY_OF_MONTH, daysInMonth) }
        DateTimeFormatters.formatShortDayMonth(c.timeInMillis)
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
    val pagedCategories = remember(topCategories, dialPage) {
        if (topCategories.isEmpty()) emptyList()
        else {
            val start = (dialPage * 4) % topCategories.size
            (0 until minOf(4, topCategories.size)).map { idx ->
                topCategories[(start + idx) % topCategories.size]
            }
        }
    }

    val filteredList = remember(state.filteredTransactions, state.categories, selectedCategoryFilterId, quickSearch) {
        val catMap = state.categories.associateBy { it.id }
        val q = quickSearch.trim().lowercase()
        state.filteredTransactions.filter { tx ->
            val catMatch = if (selectedCategoryFilterId == null) true else {
                val c = catMap[tx.categoryId]
                tx.categoryId == selectedCategoryFilterId || c?.parentCategoryId == selectedCategoryFilterId
            }
            val searchMatch = if (q.isEmpty()) true else {
                val c = catMap[tx.categoryId]
                Money.relaxedSearchMatches(q, tx.title, tx.note, c?.name ?: "")
            }
            catMatch && searchMatch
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
                    Surface(
                        shape = RoundedCornerShape(LedgeKitRadius.R12),
                        color = homeCs.surfaceSecondary,
                        border = BorderStroke(1.dp, homeCs.borderPrimary),
                        modifier = Modifier
                            .size(44.dp)
                            .d3SpringPress(pressedScale = 0.96f, onClick = onViewAllTransactions)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.History,
                                contentDescription = "View all transactions",
                                tint = homeCs.iconDefault,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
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
                            shape = RoundedCornerShape(LedgeKitRadius.R12),
                            color = homeCs.surfaceSecondary,
                            border = BorderStroke(1.dp, homeCs.borderPrimary),
                            modifier = Modifier.d3SpringPress(pressedScale = 0.97f, onClick = onClickAction)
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

                // Wallet / Account Cards Row (e.g. Expense Tracker, Kulfi Business)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
                            shape = RoundedCornerShape(D3Radii.Panel),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else d3HairlineBorderColor()
                            ),
                            modifier = Modifier
                                .width(196.dp)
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
                                        color = homeCs.textPrimary,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .background(homeCs.textSecondary)
                                        )
                                    }
                                }
                                LedgeKitAnimatedAmount(
                                    amount = wBal,
                                    prefix = if (isNeg) "▾ " else "",
                                    formatter = { formatINR(it, w.currencySymbol.ifBlank { "₹" }) },
                                    color = if (isNeg) homeCs.textError else homeCs.textSuccess,
                                    style = LedgeKitTextStyles.Body1
                                )
                                Text(
                                    text = if (wHasLoans) "$wTxCount tx • includes loans" else "$wTxCount transactions",
                                    color = homeCs.textTertiary,
                                    fontSize = 12.sp,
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

                LedgeKitCard(
                    modifier = Modifier.fillMaxWidth(),
                    radius = LedgeKitRadius.R16
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(homeCs.surfaceSecondary)
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Top row: title + pace status dot (no ALL-CAPS eyebrow)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (rolloverEnabled && activeSummaryBudgets.any { it.periodDays == 30 }) {
                                    "Monthly budget (with rollover)"
                                } else {
                                    "Monthly budget"
                                },
                                style = LedgeKitTextStyles.Title3,
                                color = homeCs.textSecondary
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(paceAccent)
                                )
                                Text(
                                    text = "$paceLabel, $budgetPct%",
                                    style = LedgeKitTextStyles.Caption4,
                                    color = if (isOverBudget) homeCs.textError else homeCs.textSecondary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        // Primary figure: spent vs. limit in tabular numerals
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                LedgeKitAnimatedAmount(
                                    amount = totalBudgetSpent,
                                    formatter = { formatINR(it, state.totalBalanceCurrencySymbol) },
                                    color = homeCs.textPrimary,
                                    style = LedgeKitTextStyles.Heading4
                                )
                                Text(
                                    text = "of ${formatINR(totalBudgetLimit, state.totalBalanceCurrencySymbol)}",
                                    style = LedgeKitTextStyles.Body6,
                                    color = homeCs.textTertiary,
                                    modifier = Modifier.padding(bottom = 3.dp)
                                )
                            }
                        }

                        // Signature Precision Pace Ruler (responsive width, day ticks, crisp Today hairline)
                        val trackColor = homeCs.surfacePrimary
                        val tickColor = homeCs.borderPrimary
                        val markerColor = homeCs.textPrimary
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(30.dp)
                        ) {
                            val barTop = 8.dp.toPx()
                            val barHeight = 10.dp.toPx()
                            val corner = CornerRadius(barHeight / 2f, barHeight / 2f)

                            // Track
                            drawRoundRect(
                                color = trackColor,
                                topLeft = Offset(0f, barTop),
                                size = Size(size.width, barHeight),
                                cornerRadius = corner
                            )

                            // Filled spend bar
                            val fillWidth = (size.width * spendFraction).coerceAtLeast(if (totalBudgetSpent > 0.0) barHeight else 0f)
                            if (fillWidth > 0f) {
                                drawRoundRect(
                                    color = paceAccent,
                                    topLeft = Offset(0f, barTop),
                                    size = Size(fillWidth.coerceAtMost(size.width), barHeight),
                                    cornerRadius = corner
                                )
                            }

                            // Calendar day ticks along the bottom rail (taller weekly ticks)
                            val tickTop = barTop + barHeight + 4.dp.toPx()
                            for (d in 1..daysInMonth) {
                                val frac = (d - 1).toFloat() / (daysInMonth - 1).coerceAtLeast(1).toFloat()
                                val x = frac * size.width
                                val isWeekMark = d == 1 || d == daysInMonth || d % 7 == 0
                                val tickLen = if (isWeekMark) 6.dp.toPx() else 3.dp.toPx()
                                drawLine(
                                    color = if (isWeekMark) markerColor.copy(alpha = 0.45f) else tickColor,
                                    start = Offset(x, tickTop),
                                    end = Offset(x, tickTop + tickLen),
                                    strokeWidth = if (isWeekMark) 1.25.dp.toPx() else 1.dp.toPx()
                                )
                            }

                            // Vertical Today hairline marker + top pointer notch
                            val todayX = (todayFraction * size.width).coerceIn(2.dp.toPx(), size.width - 2.dp.toPx())
                            drawLine(
                                color = markerColor,
                                start = Offset(todayX, 2.dp.toPx()),
                                end = Offset(todayX, barTop + barHeight + 2.dp.toPx()),
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                            val notch = Path().apply {
                                moveTo(todayX, 5.dp.toPx())
                                lineTo(todayX - 3.5.dp.toPx(), 0f)
                                lineTo(todayX + 3.5.dp.toPx(), 0f)
                                close()
                            }
                            drawPath(path = notch, color = markerColor)
                        }

                        // Axis dates & daily allowance footer
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(startLabel, style = LedgeKitTextStyles.Caption4, color = homeCs.textTertiary)
                            Text(
                                text = "Day $dayOfMonth of $daysInMonth",
                                style = LedgeKitTextStyles.Caption4,
                                color = homeCs.textSecondary
                            )
                            Text(endLabel, style = LedgeKitTextStyles.Caption4, color = homeCs.textTertiary)
                        }

                        HorizontalDivider(thickness = 1.dp, color = homeCs.borderPrimary)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isOverBudget) {
                                    "Over by ${formatINR(overAmount, state.totalBalanceCurrencySymbol)}"
                                } else {
                                    "${formatINR(dailyAllowance, state.totalBalanceCurrencySymbol)}/day left"
                                },
                                style = LedgeKitTextStyles.Body5,
                                color = if (isOverBudget) homeCs.textError else homeCs.textPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "$daysRemaining ${if (daysRemaining == 1) "day" else "days"} remaining",
                                style = LedgeKitTextStyles.Caption4,
                                color = homeCs.textTertiary
                            )
                        }
                    }
                }

                // Lent & Borrowed Cards Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = homeCs.surfaceSecondary,
                        border = BorderStroke(1.dp, homeCs.borderPrimary),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    modifier = Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)).background(homeCs.borderPrimary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.ArrowUpward, contentDescription = null, tint = homeCs.textPrimary, modifier = Modifier.size(14.dp))
                                }
                                Text("Lent", color = homeCs.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(
                                text = formatINR(lentTotal, state.totalBalanceCurrencySymbol),
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.align(Alignment.End)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("x$lentCount", color = homeCs.textTertiary, fontSize = 11.sp)
                                Text("All Time", color = homeCs.textTertiary, fontSize = 11.sp)
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = homeCs.surfaceSecondary,
                        border = BorderStroke(1.dp, homeCs.borderPrimary),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    modifier = Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)).background(homeCs.borderPrimary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.ArrowDownward, contentDescription = null, tint = homeCs.textPrimary, modifier = Modifier.size(14.dp))
                                }
                                Text("Borrowed", color = homeCs.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(
                                text = formatINR(borrowedTotal, state.totalBalanceCurrencySymbol),
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.align(Alignment.End)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("x$borrowedCount", color = homeCs.textTertiary, fontSize = 11.sp)
                                Text("All Time", color = homeCs.textTertiary, fontSize = 11.sp)
                            }
                        }
                    }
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

        // Radial Category Dial Header
        item {
            val dialRingColors = if (isLightSurface) {
                listOf(
                    Color(0xFFE6EAF2),
                    Color(0xFFEBE7F5),
                    Color(0xFFE2EBF4),
                    Color(0xFFEEF1F6)
                )
            } else {
                listOf(
                    Color(0xFF232838),
                    Color(0xFF2D2542),
                    Color(0xFF25324B),
                    Color(0xFF1A1E2B)
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(homeCs.surfaceSecondary)
                    .border(1.dp, homeCs.borderPrimary, RoundedCornerShape(24.dp))
                    .height(196.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width * 0.56f, size.height * 0.14f)
                    val radii = listOf(190.dp.toPx(), 145.dp.toPx(), 102.dp.toPx(), 62.dp.toPx())
                    radii.forEachIndexed { i, r ->
                        drawCircle(
                            color = dialRingColors[i],
                            radius = r,
                            center = center,
                            style = Stroke(width = 24.dp.toPx())
                        )
                    }
                }

                val positions = listOf(
                    Alignment.TopCenter to PaddingValues(start = 18.dp, top = 22.dp),
                    Alignment.TopEnd to PaddingValues(end = 92.dp, top = 74.dp),
                    Alignment.BottomStart to PaddingValues(start = 112.dp, bottom = 30.dp),
                    Alignment.CenterEnd to PaddingValues(end = 26.dp, top = 12.dp)
                )

                pagedCategories.forEachIndexed { idx, cat ->
                    val (align, pad) = positions[idx % positions.size]
                    val isSelected = selectedCategoryFilterId == cat.id
                    val em = CategoryEmojiHelper.emojiFor(cat.name, null, cat.isIncome)
                    Surface(
                        shape = CircleShape,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else homeCs.surfacePrimary,
                        border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else homeCs.borderPrimary),
                        shadowElevation = 3.dp,
                        modifier = Modifier
                            .align(align)
                            .padding(pad)
                            .size(46.dp)
                            .clickable {
                                selectedCategoryFilterId = if (isSelected) null else cat.id
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(em, fontSize = 20.sp)
                        }
                    }
                }

                IconButton(
                    onClick = {
                        searchVisible = !searchVisible
                        if (!searchVisible) quickSearch = ""
                    },
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                ) {
                    Icon(Icons.Default.Search, contentDescription = "Search", tint = homeCs.textSecondary)
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = homeCs.surfacePrimary,
                    border = BorderStroke(1.dp, homeCs.borderPrimary),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 10.dp)
                        .clickable { dialPage = (dialPage + 1) % 4 }
                ) {
                    Text(
                        text = "›‹",
                        color = homeCs.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }

                Row(
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(0, 1).forEach { p ->
                        Box(
                            modifier = Modifier
                                .size(if (dialPage % 2 == p) 7.dp else 5.dp)
                                .clip(CircleShape)
                                .background(if (dialPage % 2 == p) MaterialTheme.colorScheme.primary else homeCs.borderPrimary)
                        )
                    }
                }
            }

            if (searchVisible || selectedCategoryFilterId != null) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (selectedCategoryFilterId != null) {
                        val activeCat = state.categories.firstOrNull { it.id == selectedCategoryFilterId }
                        FilterChip(
                            selected = true,
                            onClick = { selectedCategoryFilterId = null },
                            label = { Text("Category: ${activeCat?.name ?: ""}  ✕") }
                        )
                    }
                    if (searchVisible) {
                        OutlinedTextField(
                            value = quickSearch,
                            onValueChange = { quickSearch = it },
                            placeholder = { Text("Search Tea, Petrol, Biryani...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        if (upcomingList.isNotEmpty()) {
            val upcomingNet = Money.fromPaise(LedgerQueries.upcomingNetPaise(upcomingList))
            val upcomingNetFmt = if (upcomingNet < 0) "-${formatINR(kotlin.math.abs(upcomingNet), state.totalBalanceCurrencySymbol)}" else formatINR(upcomingNet, state.totalBalanceCurrencySymbol)
            item(key = "hdr_upcoming") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Upcoming (${upcomingList.size})",
                        color = Color(0xFF94A3B8),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = upcomingNetFmt,
                        color = Color(0xFF64748B),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            items(upcomingList.size, key = { idx -> "up_${upcomingList[idx].id}" }) { idx ->
                val tx = upcomingList[idx]
                val cat = state.categories.firstOrNull { it.id == tx.categoryId }
                val pillName = cat?.name ?: "Other"
                val pillEmoji = state.categoryEmoji(tx.categoryId)
                val sym = state.wallets.firstOrNull { it.id == tx.walletId }?.currencySymbol ?: "₹"
                DayGroupedTransactionRow(
                    tx = tx,
                    emoji = pillEmoji,
                    pillLabel = "$pillName • ${formatDateOnly(tx.dateMillis)}",
                    currencySymbol = sym,
                    isMuted = true,
                    onClick = { onEditTx(tx) }
                )
            }
        }

        if (groupedByDay.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Recent Activity", color = Color(0xFFCBD5E1), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = D3Colors.DarkBgCard,
                        border = BorderStroke(0.8.dp, D3Colors.DarkBorderStrong),
                        modifier = Modifier.clickable { sortNewestFirst = !sortNewestFirst }
                    ) {
                        Text(
                            text = if (sortNewestFirst) "Date: Newest ↓" else "Date: Oldest ↑",
                            color = Color(0xFFA5B4FC),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        if (groupedByDay.isEmpty() && upcomingList.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = D3Colors.DarkBgCard),
                    border = BorderStroke(1.dp, D3Colors.DarkBorderSubtle),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "No transactions in this view. Import your Cashew .sql backup or tap + to add an entry.",
                            color = D3Colors.DarkTextPrimary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(onClick = onImportCashewSql, modifier = Modifier.fillMaxWidth()) {
                            Text("Import Cashew .sql Backup")
                        }
                    }
                }
            }
        } else if (usePagedFeed && pagedItems != null && pagedItems.itemCount > 0) {
            val dayTotalsByKey = groupedByDay.associate { (k, txs) ->
                k to Money.fromPaise(LedgerQueries.dayNetPaise(txs))
            }
            items(
                count = pagedItems.itemCount,
                key = { idx -> pagedItems.peek(idx)?.let { "ptx_${it.id}" } ?: "ptx_ph_$idx" }
            ) { idx ->
                val tx = pagedItems[idx] ?: return@items
                if (!tx.isPaid || tx.dateMillis > endOfTodayMillis) return@items
                val curDayKey = DateTimeFormatters.formatIsoDate(tx.dateMillis)
                var prevDayKey: String? = null
                var p = idx - 1
                while (p >= 0) {
                    val prevTx = pagedItems.peek(p)
                    if (prevTx != null && prevTx.isPaid && prevTx.dateMillis <= endOfTodayMillis) {
                        prevDayKey = DateTimeFormatters.formatIsoDate(prevTx.dateMillis)
                        break
                    }
                    p--
                }
                if (prevDayKey != curDayKey) {
                    val headerDate = DateTimeFormatters.formatFullDayHeader(tx.dateMillis)
                    val dayNet = dayTotalsByKey[curDayKey] ?: 0.0
                    val netFormatted = if (dayNet < 0) "-${formatINR(kotlin.math.abs(dayNet), state.totalBalanceCurrencySymbol)}" else formatINR(dayNet, state.totalBalanceCurrencySymbol)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = headerDate,
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = netFormatted,
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                val cat = state.categories.firstOrNull { it.id == tx.categoryId }
                val pillName = cat?.name ?: "Other"
                val pillEmoji = state.categoryEmoji(tx.categoryId)
                DayGroupedTransactionRow(
                    tx = tx,
                    emoji = pillEmoji,
                    pillLabel = pillName,
                    currencySymbol = state.wallets.firstOrNull { it.id == tx.walletId }?.currencySymbol ?: "₹",
                    onClick = { onEditTx(tx) }
                )
            }
        } else {
            groupedByDay.forEach { (dayKey, dayTxs) ->
                val sampleMillis = dayTxs.first().dateMillis
                val headerDate = DateTimeFormatters.formatFullDayHeader(sampleMillis)
                val dayNet = Money.fromPaise(LedgerQueries.dayNetPaise(dayTxs))
                val netFormatted = if (dayNet < 0) "-${formatINR(kotlin.math.abs(dayNet), state.totalBalanceCurrencySymbol)}" else formatINR(dayNet, state.totalBalanceCurrencySymbol)

                item(key = "hdr_$dayKey") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = headerDate,
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = netFormatted,
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                items(dayTxs.size, key = { idx -> "tx_${dayTxs[idx].id}" }) { idx ->
                    val tx = dayTxs[idx]
                    val cat = state.categories.firstOrNull { it.id == tx.categoryId }
                    val pillName = cat?.name ?: "Other"
                    val pillEmoji = state.categoryEmoji(tx.categoryId)

                    DayGroupedTransactionRow(
                        tx = tx,
                        emoji = pillEmoji,
                        pillLabel = pillName,
                        currencySymbol = state.wallets.firstOrNull { it.id == tx.walletId }?.currencySymbol ?: "₹",
                        onClick = { onEditTx(tx) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DayGroupedTransactionRow(
    tx: TransactionEntity,
    emoji: String,
    pillLabel: String,
    currencySymbol: String,
    isMuted: Boolean = false,
    onClick: () -> Unit
) {
    val isExpense = tx.type == TxType.EXPENSE || tx.type == TxType.LENT
    val baseAmountColor = if (isExpense) Color(0xFFFF5A5F) else Color(0xFF22C55E)
    val amountColor = if (isMuted) baseAmountColor.copy(alpha = 0.55f) else baseAmountColor
    val prefix = if (isExpense) "▾ " else "▴ "

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = Color(0xFF282E42),
            modifier = Modifier.size(44.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(text = emoji, fontSize = 20.sp)
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = tx.title.ifBlank { pillLabel },
                color = if (isMuted) Color(0xFF94A3B8) else Color(0xFFF1F5F9),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color(0xFF202536)
            ) {
                Text(
                    text = "$emoji $pillLabel",
                    color = Color(0xFFCBD5E1),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }

        Text(
            text = "$prefix${formatINR(tx.amount, currencySymbol)}",
            color = amountColor,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun TransactionRow(
    tx: TransactionEntity,
    categoryLabel: String,
    categoryColor: Color,
    onEdit: () -> Unit = {},
    onDelete: () -> Unit,
    currencySymbol: String = "₹"
) {
    val isPositive = tx.type == TxType.INCOME || tx.type == TxType.BORROWED
    val amtColor = when (tx.type) {
        TxType.INCOME -> Color(0xFF10B981)
        TxType.EXPENSE -> Color(0xFFEF4444)
        TxType.TRANSFER -> Color(0xFF3B82F6)
        else -> Color(0xFFF59E0B)
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = D3Colors.DarkBgCard),
        border = BorderStroke(1.dp, D3Colors.DarkBorderSubtle),
        modifier = Modifier.clickable { onEdit() }
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).background(categoryColor.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Text(categoryLabel.take(2), fontWeight = FontWeight.Bold, color = categoryColor)
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(tx.title, fontWeight = FontWeight.SemiBold, color = D3Colors.DarkTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "$categoryLabel • ${formatShortDate(tx.dateMillis)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF94A3B8),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (tx.note.isNotBlank()) {
                    Text(tx.note, style = MaterialTheme.typography.labelSmall, color = Color(0xFF64748B), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    "${if (tx.type == TxType.TRANSFER) "⇄ " else if (isPositive) "+" else "-"}${formatINR(tx.amount, currencySymbol)}",
                    fontWeight = FontWeight.Bold,
                    color = amtColor
                )
                TextButton(
                    onClick = onDelete,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    modifier = Modifier.height(24.dp)
                ) {
                    Text("Delete", fontSize = 11.sp, color = Color(0xFF94A3B8))
                }
            }
        }
    }
}
