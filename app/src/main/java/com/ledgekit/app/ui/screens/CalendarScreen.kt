package com.ledgekit.app.ui.screens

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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.ui.components.formatCompactINR
import androidx.compose.animation.animateContentSize
import com.ledgekit.app.ui.components.TactileSegmentedDotRow
import com.ledgekit.app.ui.theme.D3SpringPreset
import com.ledgekit.app.ui.theme.D3Springs
import com.ledgekit.app.ui.components.TactileChunkedSquareMeter
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.components.d3SpringPress
import com.ledgekit.app.ui.components.LedgeKitInputShape
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.components.ledgeKitOutlinedTextFieldColors
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitLetterSpacing
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.viewmodel.FinanceUiState
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.FeatureFlagsStore
import com.ledgekit.app.data.LedgerQueries
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.*
import com.ledgekit.app.ui.components.ledgeKitOutlinedButtonColors
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    state: FinanceUiState,
    onEditTx: (TransactionEntity) -> Unit = {},
    onDeleteTx: (TransactionEntity) -> Unit,
    onRestoreTx: (TransactionEntity) -> Unit = {},
    onBulkDeleteTx: (List<TransactionEntity>) -> Unit = {},
    onBulkUpdateCategory: (List<TransactionEntity>, Long) -> Unit = { _, _ -> },
    onShowInsights: (InsightRange, Long?) -> Unit = { _, _ -> }
) {
    val nowMillis = System.currentTimeMillis()
    val todayKey = DateTimeFormatters.formatIsoDate(nowMillis)
    val nowDate = remember(todayKey) { LedgerQueries.localDateOf(nowMillis) }
    val currentYear = remember(todayKey) { nowDate.year }
    val currentMonth = remember(todayKey) { nowDate.monthValue - 1 }
    val todayStartMillis = remember(todayKey) { startOfDayMillis(nowMillis) }
    val currentWeekStart = remember(todayKey) { startOfWeekMondayMillis(nowMillis) }

    var rangeModeName by rememberSaveable { mutableStateOf(LedgerRangeMode.MONTHLY.name) }
    val rangeMode = remember(rangeModeName) {
        LedgerRangeMode.entries.firstOrNull { it.name == rangeModeName } ?: LedgerRangeMode.MONTHLY
    }
    var year by rememberSaveable { mutableIntStateOf(currentYear) }
    var month by rememberSaveable { mutableIntStateOf(currentMonth) }
    var selectedDay by rememberSaveable { mutableIntStateOf(nowDate.dayOfMonth) }
    var selectedWeekStart by rememberSaveable { mutableLongStateOf(currentWeekStart) }

    // Global Search, Wallet & Category Filters, Bulk Multi-Select, and Swipe-Delete Undo
    var showSearchBar by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var filterWalletId by rememberSaveable { mutableStateOf(state.selectedWalletId) }
    LaunchedEffect(state.selectedWalletId) {
        filterWalletId = state.selectedWalletId
    }
    val activeCurrencySymbol = remember(filterWalletId, state.wallets) {
        state.wallets.firstOrNull { it.id == filterWalletId }?.currencySymbol?.ifBlank { null }
            ?: LedgerQueries.primaryCurrencySymbol(state.wallets)
    }
    // Scope directly from state.transactions so switching wallets in Activity never double-filters
    // against Home's selectedWalletId or primary-currency subset.
    val debtInTracker by FeatureFlagsStore.debtInExpenseTrackerFlow(LocalContext.current).collectAsState()
    val walletScopedTxs = remember(state.transactions, state.wallets, filterWalletId, debtInTracker) {
        LedgerQueries.scopeTransactions(
            transactions = state.transactions,
            wallets = state.wallets,
            selectedWalletId = filterWalletId,
            includeIncomingTransfers = true
        ).filter { debtInTracker || (it.type != TxType.LENT && it.type != TxType.BORROWED) }
    }
    var filterCategoryId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showCategoryFilterDialog by remember { mutableStateOf(false) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedTxIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showBulkCategoryDialog by remember { mutableStateOf(false) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }
    var recentlyDeletedTx by remember { mutableStateOf<TransactionEntity?>(null) }
    val catMap = remember(state.categories) { state.categories.associateBy { it.id } }

    val firstOfMonth = remember(year, month) { LocalDate.of(year, month + 1, 1) }
    val monthTitle = remember(year, month) {
        DateTimeFormatters.formatFullMonthYear(firstOfMonth.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())
    }
    val daysInMonth = firstOfMonth.lengthOfMonth()
    val firstDayOfWeek = firstOfMonth.dayOfWeek.value % 7 // 0 = Sun

    // Build continuous horizontal month strip (earliest tx or 18 months back -> +2 months ahead)
    val monthSlots = remember(walletScopedTxs, currentYear, currentMonth) {
        val zone = ZoneId.systemDefault()
        val currentYm = YearMonth.of(currentYear, currentMonth + 1)
        val minTxMillis = walletScopedTxs.minOfOrNull { it.dateMillis }
        var startYm = if (minTxMillis != null && minTxMillis > 0L) {
            YearMonth.from(LedgerQueries.localDateOf(minTxMillis)).minusMonths(1)
        } else {
            currentYm.minusMonths(18)
        }
        val defaultStart = currentYm.minusMonths(12)
        if (startYm.isAfter(defaultStart)) {
            startYm = defaultStart
        }
        val endYm = currentYm.plusMonths(2)

        val out = mutableListOf<MonthSlot>()
        var iter = startYm
        while (!iter.isAfter(endYm)) {
            val y = iter.year
            val m = iter.monthValue - 1
            val millis = iter.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
            out.add(
                MonthSlot(
                    year = y,
                    month = m,
                    label = DateTimeFormatters.formatFullMonthName(millis),
                    yearLabel = if (y != currentYear) "$y" else null
                )
            )
            iter = iter.plusMonths(1)
        }
        out
    }

    // Build continuous horizontal week strip (Mon..Sun) using DST-safe LedgerQueries.week(LocalDate)
    val weekSlots = remember(walletScopedTxs, currentWeekStart, currentYear) {
        val currentMonday = LedgerQueries.localDateOf(currentWeekStart)
            .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val minTxMillis = walletScopedTxs.minOfOrNull { it.dateMillis }
        val defaultStartDate = currentMonday.minusWeeks(20)
        val earliestMonday = if (minTxMillis != null && minTxMillis > 0L) {
            val minMonday = LedgerQueries.localDateOf(minTxMillis)
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            if (minMonday.isBefore(defaultStartDate)) minMonday else defaultStartDate
        } else {
            defaultStartDate
        }
        val latestMonday = currentMonday.plusWeeks(2)
        val lastWeekMonday = currentMonday.minusWeeks(1)

        val out = mutableListOf<WeekSlot>()
        var curDate = earliestMonday
        while (!curDate.isAfter(latestMonday)) {
            val weekRange = LedgerQueries.week(curDate)
            val endDate = curDate.plusDays(6)
            val endDayMillis = LedgerQueries.day(endDate).startInclusive
            val sameMonth = curDate.month == endDate.month && curDate.year == endDate.year
            val label = if (sameMonth) {
                "${DateTimeFormatters.formatDayNumber(weekRange.startInclusive)}–${DateTimeFormatters.formatShortDayMonth(endDayMillis)}"
            } else {
                "${DateTimeFormatters.formatShortDayMonth(weekRange.startInclusive)}–${DateTimeFormatters.formatShortDayMonth(endDayMillis)}"
            }
            val subLabel = when {
                curDate == currentMonday -> "This week"
                curDate == lastWeekMonday -> "Last week"
                curDate.year != currentYear -> "${curDate.year}"
                else -> null
            }
            out.add(WeekSlot(weekRange.startInclusive, weekRange.endExclusive, label, subLabel))
            curDate = curDate.plusWeeks(1)
        }
        out
    }

    // Build horizontal year strip
    val yearSlots = remember(walletScopedTxs, currentYear) {
        val minYr = walletScopedTxs
            .mapNotNull { tx ->
                if (tx.dateMillis <= 0L) null
                else LedgerQueries.localDateOf(tx.dateMillis).year
            }
            .minOrNull()
            ?.coerceAtMost(currentYear - 2)
            ?: (currentYear - 2)
        (minYr..(currentYear + 1)).toList()
    }

    // Set of months/weeks that contain at least one transaction (for subtle activity dot)
    val activeMonthKeys = remember(walletScopedTxs) {
        walletScopedTxs.map { tx ->
            val d = LedgerQueries.localDateOf(tx.dateMillis)
            d.year * 100 + (d.monthValue - 1)
        }.toSet()
    }
    val activeWeekKeys = remember(walletScopedTxs) {
        walletScopedTxs.map { tx -> startOfWeekMondayMillis(tx.dateMillis) }.toSet()
    }

    val walletMapForFilter = remember(state.wallets) { state.wallets.associateBy { it.id } }
    val filteredScopedTxs = remember(walletScopedTxs, searchQuery, filterCategoryId, catMap, walletMapForFilter) {
        val q = searchQuery.trim().lowercase(Locale.US)
        walletScopedTxs.filter { tx ->
            val cOk = filterCategoryId == null || tx.categoryId == filterCategoryId ||
                catMap[tx.categoryId]?.parentCategoryId == filterCategoryId
            val qOk = q.isEmpty() || Money.relaxedSearchMatches(
                q,
                tx.title,
                tx.note,
                state.categoryDisplayName(tx.categoryId),
                walletMapForFilter[tx.walletId]?.name.orEmpty()
            )
            cOk && qOk
        }
    }

    val txsInYear = remember(filteredScopedTxs, year) {
        filteredScopedTxs.filter { tx ->
            LedgerQueries.localDateOf(tx.dateMillis).year == year
        }
    }
    val txsInMonth = remember(txsInYear, month) {
        txsInYear.filter { tx ->
            (LedgerQueries.localDateOf(tx.dateMillis).monthValue - 1) == month
        }
    }
    // Daily calendar grid reflects active wallet, category, and search filters so cells match the list
    val byDay = remember(txsInMonth) {
        txsInMonth.groupBy { tx ->
            LedgerQueries.localDateOf(tx.dateMillis).dayOfMonth
        }
    }

    val displayedTxs = remember(
        filteredScopedTxs, rangeMode, year, month, selectedDay, selectedWeekStart,
        txsInMonth, txsInYear
    ) {
        val base = when (rangeMode) {
            LedgerRangeMode.DAILY -> {
                txsInMonth.filter { tx ->
                    LedgerQueries.localDateOf(tx.dateMillis).dayOfMonth == selectedDay
                }
            }
            LedgerRangeMode.WEEKLY -> {
                val weekRange = LedgerQueries.week(LedgerQueries.localDateOf(selectedWeekStart))
                filteredScopedTxs.filter { it.dateMillis in weekRange }
            }
            LedgerRangeMode.MONTHLY -> txsInMonth
            LedgerRangeMode.YEARLY -> txsInYear
            LedgerRangeMode.ALL -> filteredScopedTxs
        }
        base.sortedByDescending { it.dateMillis }
    }

    // Group displayed transactions by calendar day using canonical LedgerQueries
    val groupedByDay = remember(displayedTxs, todayStartMillis, currentYear) {
        displayedTxs
            .groupBy { startOfDayMillis(it.dateMillis) }
            .entries
            .sortedByDescending { it.key }
            .map { (dayStart, dayTxs) ->
                DayTxGroup(
                    dayKey = dayStart,
                    headerTitle = formatDayGroupHeader(dayStart, todayStartMillis, currentYear),
                    netTotal = Money.fromPaise(LedgerQueries.dayNetPaise(dayTxs)),
                    txs = dayTxs.sortedByDescending { it.dateMillis }
                )
            }
    }

    val periodExpense = remember(displayedTxs, todayStartMillis) {
        Money.fromPaise(LedgerQueries.expensePaise(displayedTxs))
    }
    val periodIncome = remember(displayedTxs, todayStartMillis) {
        Money.fromPaise(LedgerQueries.incomePaise(displayedTxs))
    }
    val periodNet = remember(displayedTxs, todayStartMillis) {
        Money.fromPaise(LedgerQueries.netPaise(displayedTxs))
    }

    val isViewingCurrent = when (rangeMode) {
        LedgerRangeMode.MONTHLY -> year == currentYear && month == currentMonth
        LedgerRangeMode.WEEKLY -> selectedWeekStart == currentWeekStart
        LedgerRangeMode.YEARLY -> year == currentYear
        LedgerRangeMode.DAILY -> year == currentYear && month == currentMonth && selectedDay == nowDate.dayOfMonth
        LedgerRangeMode.ALL -> true
    }

    // Auto-scroll horizontal strips so the selected period is cleanly visible
    val monthListState = rememberLazyListState()
    LaunchedEffect(rangeMode, year, month, monthSlots.size) {
        if (rangeMode == LedgerRangeMode.MONTHLY && monthSlots.isNotEmpty()) {
            val idx = monthSlots.indexOfFirst { it.year == year && it.month == month }
            if (idx >= 0) {
                monthListState.animateScrollToItem((idx - 1).coerceAtLeast(0))
            }
        }
    }

    val weekListState = rememberLazyListState()
    LaunchedEffect(rangeMode, selectedWeekStart, weekSlots.size) {
        if (rangeMode == LedgerRangeMode.WEEKLY && weekSlots.isNotEmpty()) {
            val idx = weekSlots.indexOfFirst { it.startMillis == selectedWeekStart }
            if (idx >= 0) {
                weekListState.animateScrollToItem((idx - 1).coerceAtLeast(0))
            }
        }
    }

    val yearListState = rememberLazyListState()
    LaunchedEffect(rangeMode, year, yearSlots.size) {
        if (rangeMode == LedgerRangeMode.YEARLY && yearSlots.isNotEmpty()) {
            val idx = yearSlots.indexOf(year)
            if (idx >= 0) {
                yearListState.animateScrollToItem((idx - 1).coerceAtLeast(0))
            }
        }
    }

    val walletMap = remember(state.wallets) { state.wallets.associateBy { it.id } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LedgeKitDesign.colors.background)
    ) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(top = 2.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "calendar_top_controls") {
                Column(modifier = Modifier.fillMaxWidth()) {
        // Lime-Green Tactile Schedule Hero Card + View Switcher
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val limeInk = TactileVelocityTokens.limeHeroInk()
            val limeSubInk = TactileVelocityTokens.limeHeroSubInk()
            val weekStartLocalDate = remember(selectedWeekStart) {
                LedgerQueries.localDateOf(selectedWeekStart).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            }
            val weekDays = remember(weekStartLocalDate) { (0L..6L).map { weekStartLocalDate.plusDays(it) } }
            val activeDaySet = remember(filteredScopedTxs) {
                filteredScopedTxs.map { LedgerQueries.localDateOf(it.dateMillis) }.toSet()
            }
            val meterFill = remember(displayedTxs.size) {
                (displayedTxs.size / 14f).coerceIn(if (displayedTxs.isEmpty()) 0f else 0.08f, 1f)
            }

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.Transparent,
                border = BorderStroke(1.dp, TactileVelocityTokens.limeHeroBorder()),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(TactileVelocityTokens.limeHeroBrush())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val activeWeekDays = remember(weekDays, activeDaySet) {
                            weekDays.count { it in activeDaySet }
                        }
                        Column(
                            modifier = Modifier.animateContentSize(D3Springs.spec(D3SpringPreset.SETTLE)),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = monthTitle,
                                color = limeSubInk,
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (selectionMode) "${selectedTxIds.size} Selected" else "Activity",
                                color = limeInk,
                                fontSize = LedgeKitTextStyles.Heading5.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = LedgeKitLetterSpacing.Tight
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                TactileSegmentedDotRow(
                                    filledCount = activeWeekDays,
                                    totalCount = 7,
                                    filledColor = TactileVelocityTokens.limeMeterFilled(),
                                    emptyBorderColor = limeSubInk.copy(alpha = 0.45f),
                                    dotSize = 7.dp
                                )
                                Text(
                                    text = "$activeWeekDays/7 active",
                                    color = limeSubInk,
                                    fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!selectionMode) {
                                val mappedInsightRange = when (rangeMode) {
                                    LedgerRangeMode.ALL -> InsightRange.ALL
                                    LedgerRangeMode.YEARLY -> InsightRange.YEAR_1
                                    LedgerRangeMode.WEEKLY -> InsightRange.DAYS_7
                                    LedgerRangeMode.MONTHLY, LedgerRangeMode.DAILY -> InsightRange.THIS_MONTH
                                }
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = TactileVelocityTokens.royalBlueCta,
                                    modifier = Modifier.d3SpringPress(pressedScale = 0.94f) {
                                        onShowInsights(mappedInsightRange, filterWalletId)
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.BarChart,
                                            contentDescription = "Show Insights",
                                            tint = CoreColors.Grayscale00,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = if (isViewingCurrent) "Show Insights" else "Insights",
                                            color = CoreColors.Grayscale00,
                                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            if (!isViewingCurrent && !selectionMode) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = TactileVelocityTokens.limeActiveDayBg(),
                                    modifier = Modifier.d3SpringPress(pressedScale = 0.94f) {
                                        year = currentYear
                                        month = currentMonth
                                        selectedDay = nowDate.dayOfMonth
                                        selectedWeekStart = currentWeekStart
                                    }
                                ) {
                                    Text(
                                        text = "Today",
                                        color = TactileVelocityTokens.limeActiveDayText(),
                                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = TactileVelocityTokens.royalFrostedPillBg(),
                                modifier = Modifier.size(34.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        showSearchBar = !showSearchBar
                                        if (!showSearchBar) searchQuery = ""
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = if (showSearchBar) Icons.Default.Close else Icons.Default.Search,
                                        contentDescription = "Search Activity",
                                        tint = if (showSearchBar || searchQuery.isNotBlank()) TactileVelocityTokens.royalBlueCta else limeInk,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = TactileVelocityTokens.royalFrostedPillBg(),
                                modifier = Modifier.size(34.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        selectionMode = !selectionMode
                                        if (!selectionMode) selectedTxIds = emptySet()
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Checklist,
                                        contentDescription = "Bulk Select",
                                        tint = if (selectionMode) TactileVelocityTokens.royalBlueCta else limeInk,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Floating 7-day tactile week strip inside the Lime Hero
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = TactileVelocityTokens.limeFloatingStripBg(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val dayAbbrs = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
                            weekDays.forEachIndexed { idx, d ->
                                val isSelDay = rangeMode == LedgerRangeMode.DAILY &&
                                    d.year == year && (d.monthValue - 1) == month && d.dayOfMonth == selectedDay
                                val isTodayTile = d == nowDate
                                val hasDot = d in activeDaySet
                                val tileBg = when {
                                    isSelDay -> TactileVelocityTokens.limeActiveDayBg()
                                    isTodayTile -> TactileVelocityTokens.limeActiveDayBg().copy(alpha = 0.16f)
                                    else -> Color.Transparent
                                }
                                val tileFg = if (isSelDay) TactileVelocityTokens.limeActiveDayText() else LedgeKitDesign.colors.textPrimary
                                val subFg = if (isSelDay) TactileVelocityTokens.limeActiveDayText().copy(alpha = 0.8f) else LedgeKitDesign.colors.textTertiary
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(tileBg)
                                        .d3SpringPress(pressedScale = 0.93f) {
                                            rangeModeName = LedgerRangeMode.DAILY.name
                                            year = d.year
                                            month = d.monthValue - 1
                                            selectedDay = d.dayOfMonth
                                        }
                                        .padding(vertical = 6.dp)
                                ) {
                                    Text(dayAbbrs[idx], color = subFg, fontSize = LedgeKitTextStyles.MicroSm.fontSize, fontWeight = FontWeight.Medium)
                                    Text(
                                        text = d.dayOfMonth.toString().padStart(2, '0'),
                                        color = tileFg,
                                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(4.dp)
                                            .clip(CircleShape)
                                            .background(if (hasDot) tileFg else Color.Transparent)
                                    )
                                }
                            }
                        }
                    }

                    // Bottom chunked square activity meter + entry count
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TactileChunkedSquareMeter(fillFraction = meterFill, blocks = 14)
                        Text(
                            text = "${displayedTxs.size} ${if (displayedTxs.size == 1) "entry" else "entries"}",
                            color = limeInk,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (showSearchBar) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search title, notes, category, wallet...", fontSize = LedgeKitTextStyles.Body6.fontSize, color = LedgeKitDesign.colors.textTertiary) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = LedgeKitDesign.colors.textSecondary, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear", tint = LedgeKitDesign.colors.textSecondary, modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = LedgeKitInputShape,
                    colors = ledgeKitOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Wallet & Category Quick Filter Chips
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    val catLabel = filterCategoryId?.let { state.categoryDisplayName(it) } ?: "Category"
                    FilterChip(
                        selected = filterCategoryId != null,
                        onClick = { showCategoryFilterDialog = true },
                        leadingIcon = { Icon(Icons.Default.FilterList, contentDescription = null, modifier = Modifier.size(14.dp)) },
                        label = { Text(catLabel, fontSize = LedgeKitTextStyles.Micro.fontSize, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
                if (state.wallets.size > 1) {
                    item {
                        FilterChip(
                            selected = filterWalletId == null,
                            onClick = { filterWalletId = null },
                            label = { Text("All Wallets", fontSize = LedgeKitTextStyles.Micro.fontSize) }
                        )
                    }
                    items(state.wallets, key = { "wf_${it.id}" }) { w ->
                        FilterChip(
                            selected = filterWalletId == w.id,
                            onClick = { filterWalletId = if (filterWalletId == w.id) null else w.id },
                            label = { Text(w.name, fontSize = LedgeKitTextStyles.Micro.fontSize, maxLines = 1) }
                        )
                    }
                }
            }

            // Tactile Dark-Ink Segmented Pill Switcher: Daily | Weekly | Monthly | Yearly | All
            val cs = LedgeKitDesign.colors
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = cs.surfacePrimary,
                border = BorderStroke(1.dp, cs.borderPrimary),
                modifier = Modifier.fillMaxWidth()
            ) {
                LazyRow(
                    contentPadding = PaddingValues(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(LedgerRangeMode.entries) { mode ->
                        val isSel = rangeMode == mode
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isSel) cs.surfaceInverted else Color.Transparent,
                            modifier = Modifier.d3SpringPress(pressedScale = 0.95f) { rangeModeName = mode.name }
                        ) {
                            Text(
                                text = mode.label,
                                color = if (isSel) cs.textInverted else cs.textSecondary,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }
        }

        // ================= CASHEW-STYLE INLINE SCROLLABLE STRIPS =================
        when (rangeMode) {
            LedgerRangeMode.MONTHLY -> {
                Column(modifier = Modifier.fillMaxWidth()) {
                    LazyRow(
                        state = monthListState,
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        itemsIndexed(monthSlots, key = { _, s -> s.year * 100 + s.month }) { _, slot ->
                            val isSel = slot.year == year && slot.month == month
                            val hasTx = (slot.year * 100 + slot.month) in activeMonthKeys
                            InlinePeriodTabItem(
                                title = slot.label,
                                subtitle = slot.yearLabel,
                                isSelected = isSel,
                                hasActivity = hasTx,
                                onClick = {
                                    year = slot.year
                                    month = slot.month
                                }
                            )
                        }
                    }
                    HorizontalDivider(color = LedgeKitDesign.colors.borderPrimary, thickness = 1.dp)
                }
            }

            LedgerRangeMode.WEEKLY -> {
                Column(modifier = Modifier.fillMaxWidth()) {
                    LazyRow(
                        state = weekListState,
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        itemsIndexed(weekSlots, key = { _, w -> w.startMillis }) { _, wk ->
                            val isSel = wk.startMillis == selectedWeekStart
                            val hasTx = wk.startMillis in activeWeekKeys
                            InlinePeriodTabItem(
                                title = wk.label,
                                subtitle = wk.subLabel,
                                isSelected = isSel,
                                hasActivity = hasTx,
                                onClick = { selectedWeekStart = wk.startMillis }
                            )
                        }
                    }
                    HorizontalDivider(color = LedgeKitDesign.colors.borderPrimary, thickness = 1.dp)
                }
            }

            LedgerRangeMode.YEARLY -> {
                Column(modifier = Modifier.fillMaxWidth()) {
                    LazyRow(
                        state = yearListState,
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(yearSlots, key = { it }) { yr ->
                            val isSel = yr == year
                            InlinePeriodTabItem(
                                title = "$yr",
                                subtitle = null,
                                isSelected = isSel,
                                hasActivity = false,
                                onClick = { year = yr }
                            )
                        }
                    }
                    HorizontalDivider(color = LedgeKitDesign.colors.borderPrimary, thickness = 1.dp)
                }
            }

            LedgerRangeMode.DAILY -> {
                // Full interactive Month Calendar Grid for Daily date picking
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = {
                            if (month == 0) { month = 11; year -= 1 } else month -= 1
                            selectedDay = 1
                        }) { Icon(Icons.Default.ChevronLeft, contentDescription = "Previous", tint = LedgeKitDesign.colors.textSecondary) }

                        Text(
                            text = monthTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = LedgeKitDesign.colors.textPrimary
                        )

                        IconButton(onClick = {
                            if (month == 11) { month = 0; year += 1 } else month += 1
                            selectedDay = 1
                        }) { Icon(Icons.Default.ChevronRight, contentDescription = "Next", tint = LedgeKitDesign.colors.textSecondary) }
                    }

                    Row(modifier = Modifier.fillMaxWidth()) {
                        listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach { d ->
                            Text(
                                d,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelSmall,
                                color = LedgeKitDesign.colors.textSecondary
                            )
                        }
                    }

                    val totalCells = firstDayOfWeek + daysInMonth
                    val rows = (totalCells + 6) / 7
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (r in 0 until rows) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                for (c in 0 until 7) {
                                    val dayNum = r * 7 + c - firstDayOfWeek + 1
                                    if (dayNum in 1..daysInMonth) {
                                        val dayList = byDay[dayNum].orEmpty()
                                        val exp = Money.fromPaise(LedgerQueries.expensePaise(dayList))
                                        val inc = Money.fromPaise(LedgerQueries.incomePaise(dayList))
                                        val isSel = dayNum == selectedDay

                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(46.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isSel) D3Colors.SignalPrimary.copy(alpha = 0.24f) else LedgeKitDesign.colors.surfacePrimary)
                                                .border(
                                                    width = if (isSel) 1.5.dp else 0.5.dp,
                                                    color = if (isSel) D3Colors.SignalBright else LedgeKitDesign.colors.borderPrimary,
                                                    shape = RoundedCornerShape(8.dp)
                                                )
                                                .clickable { selectedDay = dayNum }
                                                .padding(3.dp)
                                        ) {
                                            Column(
                                                modifier = Modifier.fillMaxSize(),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    "$dayNum",
                                                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                                                    color = LedgeKitDesign.colors.textPrimary,
                                                    fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium
                                                )
                                                if (inc > 0) Text("+${formatCompactINR(inc, activeCurrencySymbol)}", fontSize = LedgeKitTextStyles.MicroXs.fontSize, color = CoreColors.Green500, maxLines = 1)
                                                if (exp > 0) Text("-${formatCompactINR(exp, activeCurrencySymbol)}", fontSize = LedgeKitTextStyles.MicroXs.fontSize, color = CoreColors.Red500, maxLines = 1)
                                            }
                                        }
                                    } else {
                                        Spacer(modifier = Modifier.weight(1f).height(46.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            LedgerRangeMode.ALL -> Unit
        }

        // ================= CASHEW-STYLE 3-COLUMN SUMMARY PILL BAR =================
        CalendarSummaryPillBar(
            periodExpense = periodExpense,
            periodIncome = periodIncome,
            periodNet = periodNet,
            activeCurrencySymbol = activeCurrencySymbol
        )
                }
            }

        // ================= DATE-GROUPED TRANSACTIONS LIST =================
            calendarDateGroupedTransactions(
                groupedByDay = groupedByDay,
                rangeModeLabel = rangeMode.label,
                activeCurrencySymbol = activeCurrencySymbol,
                state = state,
                walletMap = walletMap,
                selectionMode = selectionMode,
                selectedTxIds = selectedTxIds,
                onToggleSelectTx = { txId, checked ->
                    selectedTxIds = if (checked) selectedTxIds + txId else selectedTxIds - txId
                },
                onEditTx = onEditTx,
                onDeleteWithUndo = { tx ->
                    recentlyDeletedTx = tx
                    onDeleteTx(tx)
                }
            )
        }

        // Bulk Multi-Select Action Bar
        if (selectionMode) {
            val selectedList = remember(displayedTxs, selectedTxIds) {
                displayedTxs.filter { it.id in selectedTxIds }
            }
            Surface(
                color = LedgeKitDesign.colors.surfaceSecondary,
                border = BorderStroke(1.dp, LedgeKitDesign.colors.borderPrimary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            selectedTxIds = if (selectedTxIds.size == displayedTxs.size) emptySet()
                            else displayedTxs.map { it.id }.toSet()
                        },
                        contentPadding = PaddingValues(horizontal = 6.dp),
                        colors = ledgeKitTextButtonColors(),
                        shape = LedgeKitButtonShape
                    ) {
                        Text(
                            if (selectedTxIds.size == displayedTxs.size && displayedTxs.isNotEmpty()) "Clear" else "All (${displayedTxs.size})",
                            fontSize = LedgeKitTextStyles.Caption5.fontSize
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { showBulkCategoryDialog = true },
                            enabled = selectedList.isNotEmpty(),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Category", fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = { showBulkDeleteConfirm = true },
                            enabled = selectedList.isNotEmpty(),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            border = BorderStroke(1.dp, CoreColors.Red500.copy(alpha = 0.6f)),
                            modifier = Modifier.height(34.dp),
                            colors = ledgeKitOutlinedButtonColors(),
                            shape = LedgeKitButtonShape
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, tint = LedgeKitDesign.colors.textError, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Delete", fontSize = LedgeKitTextStyles.Micro.fontSize, color = LedgeKitDesign.colors.textError, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Swipe-Delete Undo Bar
        recentlyDeletedTx?.let { deleted ->
            Surface(
                color = LedgeKitDesign.colors.surfaceSecondary,
                border = BorderStroke(1.dp, LedgeKitDesign.colors.borderPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val deletedSymbol = state.wallets.firstOrNull { it.id == deleted.walletId }
                        ?.currencySymbol?.ifBlank { null } ?: activeCurrencySymbol
                    Text(
                        text = "Deleted '${deleted.title.ifBlank { "Transaction" }}' (${formatINR(deleted.amount, deletedSymbol)})",
                        color = LedgeKitDesign.colors.textPrimary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            onRestoreTx(deleted)
                            recentlyDeletedTx = null
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        colors = ledgeKitTextButtonColors(),
                        shape = LedgeKitButtonShape
                    ) {
                        Text("UNDO", color = LedgeKitDesign.colors.textSuccess, fontWeight = FontWeight.SemiBold, fontSize = LedgeKitTextStyles.Caption5.fontSize)
                    }
                    IconButton(onClick = { recentlyDeletedTx = null }, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = LedgeKitDesign.colors.textSecondary, modifier = Modifier.size(15.dp))
                    }
                }
            }
        }
    }

    // Dialogs (Extracted to CalendarDialogs.kt)
    if (showCategoryFilterDialog) {
        CalendarCategoryFilterDialog(
            state = state,
            onSelectCategory = { filterCategoryId = it },
            onDismiss = { showCategoryFilterDialog = false },
            selectedCategoryId = filterCategoryId
        )
    }

    if (showBulkCategoryDialog) {
        val chosen = displayedTxs.filter { it.id in selectedTxIds }
        CalendarBulkCategoryDialog(
            state = state,
            selectedCount = chosen.size,
            onSelectCategory = { catId ->
                onBulkUpdateCategory(chosen, catId)
                showBulkCategoryDialog = false
                selectionMode = false
                selectedTxIds = emptySet()
            },
            onDismiss = { showBulkCategoryDialog = false }
        )
    }

    if (showBulkDeleteConfirm) {
        val chosen = displayedTxs.filter { it.id in selectedTxIds }
        CalendarBulkDeleteDialog(
            selectedCount = chosen.size,
            onConfirmDelete = {
                onBulkDeleteTx(chosen)
                showBulkDeleteConfirm = false
                selectionMode = false
                selectedTxIds = emptySet()
            },
            onDismiss = { showBulkDeleteConfirm = false }
        )
    }
}
