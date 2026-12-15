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
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.ui.components.formatCompactINR
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.viewmodel.FinanceUiState
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.LedgerQueries
import java.time.DayOfWeek
import java.time.temporal.TemporalAdjusters
import java.util.*

private enum class LedgerRangeMode(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    YEARLY("Yearly"),
    ALL("All")
}

private data class MonthSlot(
    val year: Int,
    val month: Int, // 0..11
    val label: String,
    val yearLabel: String?
)

private data class WeekSlot(
    val startMillis: Long,
    val endMillis: Long,
    val label: String,
    val subLabel: String?
)

private data class DayTxGroup(
    val dayKey: Long, // start-of-day millis
    val headerTitle: String,
    val netTotal: Double,
    val txs: List<TransactionEntity>
)

private fun startOfDayMillis(millis: Long): Long {
    return Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

private fun startOfWeekMondayMillis(millis: Long): Long {
    return Calendar.getInstance().apply {
        timeInMillis = startOfDayMillis(millis)
        val diffFromMon = (get(Calendar.DAY_OF_WEEK) + 5) % 7
        add(Calendar.DAY_OF_MONTH, -diffFromMon)
    }.timeInMillis
}

private fun formatDayGroupHeader(dayStartMillis: Long, todayStartMillis: Long, currentYear: Int): String {
    val dayDate = LedgerQueries.localDateOf(dayStartMillis)
    val todayDate = LedgerQueries.localDateOf(todayStartMillis)
    val diffDays = java.time.temporal.ChronoUnit.DAYS.between(dayDate, todayDate).toInt()
    val yr = dayDate.year
    return when (diffDays) {
        0 -> "Today, ${DateTimeFormatters.formatDayFullMonth(dayStartMillis)}"
        1 -> "Yesterday, ${DateTimeFormatters.formatDayFullMonth(dayStartMillis)}"
        else -> if (yr == currentYear) {
            DateTimeFormatters.formatFullDayHeader(dayStartMillis)
        } else {
            DateTimeFormatters.formatFullDayMonthYear(dayStartMillis)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    state: FinanceUiState,
    onEditTx: (TransactionEntity) -> Unit = {},
    onDeleteTx: (TransactionEntity) -> Unit,
    onRestoreTx: (TransactionEntity) -> Unit = {},
    onBulkDeleteTx: (List<TransactionEntity>) -> Unit = {},
    onBulkUpdateCategory: (List<TransactionEntity>, Long) -> Unit = { _, _ -> }
) {
    val nowMillis = System.currentTimeMillis()
    val todayKey = DateTimeFormatters.formatIsoDate(nowMillis)
    val nowCal = remember(todayKey) { Calendar.getInstance().apply { timeInMillis = nowMillis } }
    val currentYear = remember(todayKey) { nowCal.get(Calendar.YEAR) }
    val currentMonth = remember(todayKey) { nowCal.get(Calendar.MONTH) }
    val todayStartMillis = remember(todayKey) { startOfDayMillis(nowMillis) }
    val currentWeekStart = remember(todayKey) { startOfWeekMondayMillis(nowMillis) }

    var rangeModeName by rememberSaveable { mutableStateOf(LedgerRangeMode.MONTHLY.name) }
    val rangeMode = remember(rangeModeName) {
        LedgerRangeMode.entries.firstOrNull { it.name == rangeModeName } ?: LedgerRangeMode.MONTHLY
    }
    var year by rememberSaveable { mutableIntStateOf(currentYear) }
    var month by rememberSaveable { mutableIntStateOf(currentMonth) }
    var selectedDay by rememberSaveable { mutableIntStateOf(nowCal.get(Calendar.DAY_OF_MONTH)) }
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
    val walletScopedTxs = remember(state.transactions, state.wallets, filterWalletId) {
        LedgerQueries.scopeTransactions(
            transactions = state.transactions,
            wallets = state.wallets,
            selectedWalletId = filterWalletId,
            includeIncomingTransfers = true
        )
    }
    var filterCategoryId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showCategoryFilterDialog by remember { mutableStateOf(false) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedTxIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showBulkCategoryDialog by remember { mutableStateOf(false) }
    var showBulkDeleteConfirm by remember { mutableStateOf(false) }
    var recentlyDeletedTx by remember { mutableStateOf<TransactionEntity?>(null) }
    val catMap = remember(state.categories) { state.categories.associateBy { it.id } }

    val cal = remember(year, month) {
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
        }
    }
    val monthTitle = remember(year, month) { DateTimeFormatters.formatFullMonthYear(cal.timeInMillis) }
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstDayOfWeek = cal.get(Calendar.DAY_OF_WEEK) - 1 // 0 = Sun

    // Build continuous horizontal month strip (earliest tx or 18 months back -> +2 months ahead)
    val monthSlots = remember(walletScopedTxs, currentYear, currentMonth) {
        val minTxMillis = walletScopedTxs.minOfOrNull { it.dateMillis }
        val startCal = Calendar.getInstance().apply {
            if (minTxMillis != null && minTxMillis > 0L) {
                timeInMillis = minTxMillis
                add(Calendar.MONTH, -1)
            } else {
                set(Calendar.YEAR, currentYear)
                set(Calendar.MONTH, currentMonth)
                add(Calendar.MONTH, -18)
            }
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val defaultStart = Calendar.getInstance().apply {
            set(Calendar.YEAR, currentYear)
            set(Calendar.MONTH, currentMonth)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, -12)
        }
        if (startCal.after(defaultStart)) {
            startCal.timeInMillis = defaultStart.timeInMillis
        }

        val endCal = Calendar.getInstance().apply {
            set(Calendar.YEAR, currentYear)
            set(Calendar.MONTH, currentMonth)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, 2)
        }

        val out = mutableListOf<MonthSlot>()
        val iter = startCal.clone() as Calendar
        while (!iter.after(endCal)) {
            val y = iter.get(Calendar.YEAR)
            val m = iter.get(Calendar.MONTH)
            out.add(
                MonthSlot(
                    year = y,
                    month = m,
                    label = DateTimeFormatters.formatFullMonthName(iter.timeInMillis),
                    yearLabel = if (y != currentYear) "$y" else null
                )
            )
            iter.add(Calendar.MONTH, 1)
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
                else Calendar.getInstance().apply { timeInMillis = tx.dateMillis }.get(Calendar.YEAR)
            }
            .minOrNull()
            ?.coerceAtMost(currentYear - 2)
            ?: (currentYear - 2)
        (minYr..(currentYear + 1)).toList()
    }

    // Set of months/weeks that contain at least one transaction (for subtle activity dot)
    val activeMonthKeys = remember(walletScopedTxs) {
        walletScopedTxs.map { tx ->
            val c = Calendar.getInstance().apply { timeInMillis = tx.dateMillis }
            c.get(Calendar.YEAR) * 100 + c.get(Calendar.MONTH)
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
            Calendar.getInstance().apply { timeInMillis = tx.dateMillis }.get(Calendar.YEAR) == year
        }
    }
    val txsInMonth = remember(txsInYear, month) {
        txsInYear.filter { tx ->
            Calendar.getInstance().apply { timeInMillis = tx.dateMillis }.get(Calendar.MONTH) == month
        }
    }
    // Daily calendar grid reflects active wallet, category, and search filters so cells match the list
    val byDay = remember(txsInMonth) {
        txsInMonth.groupBy { tx ->
            Calendar.getInstance().apply { timeInMillis = tx.dateMillis }.get(Calendar.DAY_OF_MONTH)
        }
    }

    val displayedTxs = remember(
        filteredScopedTxs, rangeMode, year, month, selectedDay, selectedWeekStart,
        txsInMonth, txsInYear
    ) {
        val base = when (rangeMode) {
            LedgerRangeMode.DAILY -> {
                txsInMonth.filter { tx ->
                    Calendar.getInstance().apply { timeInMillis = tx.dateMillis }.get(Calendar.DAY_OF_MONTH) == selectedDay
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
        LedgerRangeMode.DAILY -> year == currentYear && month == currentMonth && selectedDay == nowCal.get(Calendar.DAY_OF_MONTH)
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
            .background(D3Colors.DarkBgApp)
    ) {
        // Top Header + View Switcher
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (selectionMode) "${selectedTxIds.size} Selected" else "Activity",
                    color = D3Colors.DarkTextPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isViewingCurrent && !selectionMode) {
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = D3Colors.SignalPrimary.copy(alpha = 0.2f),
                            border = BorderStroke(0.9.dp, D3Colors.SignalBright),
                            modifier = Modifier.clickable {
                                year = currentYear
                                month = currentMonth
                                selectedDay = nowCal.get(Calendar.DAY_OF_MONTH)
                                selectedWeekStart = currentWeekStart
                            }
                        ) {
                            Text(
                                text = "Today",
                                color = Color(0xFFA5B4FC),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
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
                            tint = if (showSearchBar || searchQuery.isNotBlank()) D3Colors.SignalBright else Color(0xFF94A3B8),
                            modifier = Modifier.size(20.dp)
                        )
                    }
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
                            tint = if (selectionMode) Color(0xFF34D399) else Color(0xFF94A3B8),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            if (showSearchBar) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search title, notes, category, wallet...", fontSize = 13.sp, color = Color(0xFF64748B)) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear", tint = Color(0xFF94A3B8), modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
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
                        label = { Text(catLabel, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
                if (state.wallets.size > 1) {
                    item {
                        FilterChip(
                            selected = filterWalletId == null,
                            onClick = { filterWalletId = null },
                            label = { Text("All Wallets", fontSize = 11.sp) }
                        )
                    }
                    items(state.wallets, key = { "wf_${it.id}" }) { w ->
                        FilterChip(
                            selected = filterWalletId == w.id,
                            onClick = { filterWalletId = if (filterWalletId == w.id) null else w.id },
                            label = { Text(w.name, fontSize = 11.sp, maxLines = 1) }
                        )
                    }
                }
            }

            // Range Mode Switcher: Daily | Weekly | Monthly | Yearly | All
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(LedgerRangeMode.entries) { mode ->
                    val isSel = rangeMode == mode
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSel) D3Colors.SignalPrimary else D3Colors.DarkBgCard,
                        border = BorderStroke(1.dp, if (isSel) D3Colors.SignalBright else D3Colors.DarkBorderStrong),
                        modifier = Modifier.clickable { rangeModeName = mode.name }
                    ) {
                        Text(
                            text = mode.label,
                            color = if (isSel) Color.White else Color(0xFF94A3B8),
                            fontSize = 12.sp,
                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                        )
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
                    HorizontalDivider(color = D3Colors.DarkBorderSubtle, thickness = 1.dp)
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
                    HorizontalDivider(color = D3Colors.DarkBorderSubtle, thickness = 1.dp)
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
                    HorizontalDivider(color = D3Colors.DarkBorderSubtle, thickness = 1.dp)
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
                        }) { Icon(Icons.Default.ChevronLeft, contentDescription = "Previous", tint = D3Colors.DarkTextSecondary) }

                        Text(
                            text = monthTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = D3Colors.DarkTextPrimary
                        )

                        IconButton(onClick = {
                            if (month == 11) { month = 0; year += 1 } else month += 1
                            selectedDay = 1
                        }) { Icon(Icons.Default.ChevronRight, contentDescription = "Next", tint = D3Colors.DarkTextSecondary) }
                    }

                    Row(modifier = Modifier.fillMaxWidth()) {
                        listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach { d ->
                            Text(
                                d,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF94A3B8)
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
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (isSel) D3Colors.SignalPrimary.copy(alpha = 0.24f) else D3Colors.DarkBgCard)
                                                .border(
                                                    width = if (isSel) 1.5.dp else 0.5.dp,
                                                    color = if (isSel) D3Colors.SignalBright else D3Colors.DarkBorderStrong,
                                                    shape = RoundedCornerShape(10.dp)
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
                                                    fontSize = 11.sp,
                                                    color = D3Colors.DarkTextPrimary,
                                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                                )
                                                if (inc > 0) Text("+${formatCompactINR(inc, activeCurrencySymbol)}", fontSize = 8.sp, color = Color(0xFF10B981), maxLines = 1)
                                                if (exp > 0) Text("-${formatCompactINR(exp, activeCurrencySymbol)}", fontSize = 8.sp, color = Color(0xFFEF4444), maxLines = 1)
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
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = D3Colors.DarkBgCard,
            border = BorderStroke(0.8.dp, D3Colors.DarkBorderStrong),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("▾ ", color = Color(0xFFEF4444), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = formatINR(periodExpense, activeCurrencySymbol),
                        color = Color(0xFFF87171),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(Modifier.width(1.dp).height(16.dp).background(D3Colors.DarkBorderStrong))
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("▴ ", color = Color(0xFF10B981), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = formatINR(periodIncome, activeCurrencySymbol),
                        color = Color(0xFF34D399),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(Modifier.width(1.dp).height(16.dp).background(D3Colors.DarkBorderStrong))
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val netPrefix = when {
                        periodNet > 0.0 -> "= +"
                        periodNet < 0.0 -> "= -"
                        else -> "= "
                    }
                    val netColor = when {
                        periodNet > 0.0 -> Color(0xFF34D399)
                        periodNet < 0.0 -> Color(0xFFE2E8F0)
                        else -> Color(0xFF94A3B8)
                    }
                    Text(
                        text = "$netPrefix${formatINR(kotlin.math.abs(periodNet), activeCurrencySymbol)}",
                        color = netColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // ================= DATE-GROUPED TRANSACTIONS LIST =================
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (groupedByDay.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = D3Colors.DarkBgCard,
                        border = BorderStroke(0.7.dp, D3Colors.DarkBorderStrong),
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "No transactions here",
                                color = D3Colors.DarkTextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Swipe the ${rangeMode.label.lowercase()} strip above or tap + to add one.",
                                color = Color(0xFF94A3B8),
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                groupedByDay.forEach { group ->
                    item(key = "hdr_${group.dayKey}") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp, bottom = 2.dp, start = 2.dp, end = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = group.headerTitle,
                                color = Color(0xFF94A3B8),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            val daySign = when {
                                group.netTotal > 0.0 -> "+"
                                group.netTotal < 0.0 -> "-"
                                else -> ""
                            }
                            val dayColor = when {
                                group.netTotal > 0.0 -> Color(0xFF34D399)
                                group.netTotal < 0.0 -> Color(0xFF94A3B8)
                                else -> Color(0xFF64748B)
                            }
                            Text(
                                text = "$daySign${formatINR(kotlin.math.abs(group.netTotal), activeCurrencySymbol)}",
                                color = dayColor,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    items(group.txs, key = { it.id }) { tx ->
                        val catLabel = if (tx.type == TxType.TRANSFER) {
                            "${walletMap[tx.walletId]?.name ?: "Wallet"} → ${walletMap[tx.toWalletId]?.name ?: "Wallet"}"
                        } else state.categoryDisplayName(tx.categoryId)
                        val catColor = Color(state.categories.firstOrNull { it.id == tx.categoryId }?.colorHex ?: 0xFF3B82F6)

                        if (selectionMode) {
                            val isSel = tx.id in selectedTxIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedTxIds = if (isSel) selectedTxIds - tx.id else selectedTxIds + tx.id
                                    },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isSel,
                                    onCheckedChange = { checked ->
                                        selectedTxIds = if (checked) selectedTxIds + tx.id else selectedTxIds - tx.id
                                    }
                                )
                                Box(modifier = Modifier.weight(1f)) {
                                    TransactionRow(
                                        tx = tx,
                                        categoryLabel = catLabel,
                                        categoryColor = catColor,
                                        onEdit = {
                                            selectedTxIds = if (isSel) selectedTxIds - tx.id else selectedTxIds + tx.id
                                        },
                                        onDelete = {
                                            recentlyDeletedTx = tx
                                            onDeleteTx(tx)
                                        }
                                    )
                                }
                            }
                        } else {
                            val dismissState = rememberSwipeToDismissBoxState(
                                confirmValueChange = { value ->
                                    when (value) {
                                        SwipeToDismissBoxValue.StartToEnd -> {
                                            onEditTx(tx)
                                            false
                                        }
                                        SwipeToDismissBoxValue.EndToStart -> {
                                            recentlyDeletedTx = tx
                                            onDeleteTx(tx)
                                            true
                                        }
                                        SwipeToDismissBoxValue.Settled -> false
                                    }
                                }
                            )
                            SwipeToDismissBox(
                                state = dismissState,
                                backgroundContent = {
                                    val dir = dismissState.dismissDirection
                                    val bg = when (dir) {
                                        SwipeToDismissBoxValue.StartToEnd -> Color(0xFF4F46E5).copy(alpha = 0.35f)
                                        SwipeToDismissBoxValue.EndToStart -> Color(0xFFDC2626).copy(alpha = 0.35f)
                                        else -> Color.Transparent
                                    }
                                    val align = if (dir == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(bg)
                                            .padding(horizontal = 18.dp),
                                        contentAlignment = align
                                    ) {
                                        if (dir == SwipeToDismissBoxValue.StartToEnd) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Icon(Icons.Default.Edit, contentDescription = "Edit", tint = Color(0xFFA5B4FC), modifier = Modifier.size(18.dp))
                                                Text("Edit", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            }
                                        } else if (dir == SwipeToDismissBoxValue.EndToStart) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text("Delete", color = Color(0xFFFCA5A5), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFF87171), modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                },
                                content = {
                                    TransactionRow(
                                        tx = tx,
                                        categoryLabel = catLabel,
                                        categoryColor = catColor,
                                        onEdit = { onEditTx(tx) },
                                        onDelete = {
                                            recentlyDeletedTx = tx
                                            onDeleteTx(tx)
                                        }
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }

        // Bulk Multi-Select Action Bar
        if (selectionMode) {
            val selectedList = remember(displayedTxs, selectedTxIds) {
                displayedTxs.filter { it.id in selectedTxIds }
            }
            Surface(
                color = D3Colors.DarkBgElevated,
                border = BorderStroke(1.dp, D3Colors.DarkBorderStrong),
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
                        contentPadding = PaddingValues(horizontal = 6.dp)
                    ) {
                        Text(
                            if (selectedTxIds.size == displayedTxs.size && displayedTxs.isNotEmpty()) "Clear" else "All (${displayedTxs.size})",
                            fontSize = 12.sp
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
                            Text("Category", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { showBulkDeleteConfirm = true },
                            enabled = selectedList.isNotEmpty(),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.6f)),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFF87171), modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Delete", fontSize = 11.sp, color = Color(0xFFF87171), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Swipe-Delete Undo Bar
        recentlyDeletedTx?.let { deleted ->
            Surface(
                color = D3Colors.DarkBgElevated,
                border = BorderStroke(1.dp, D3Colors.DarkBorderStrong),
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
                        color = D3Colors.DarkTextPrimary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            onRestoreTx(deleted)
                            recentlyDeletedTx = null
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text("UNDO", color = Color(0xFF34D399), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                    }
                    IconButton(onClick = { recentlyDeletedTx = null }, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = Color(0xFF94A3B8), modifier = Modifier.size(15.dp))
                    }
                }
            }
        }
    }

    // Category Filter Picker Dialog
    if (showCategoryFilterDialog) {
        AlertDialog(
            onDismissRequest = { showCategoryFilterDialog = false },
            title = { Text("Filter by Category") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 340.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    item {
                        ListItem(
                            headlineContent = { Text("All Categories", fontWeight = FontWeight.Bold) },
                            modifier = Modifier.clickable {
                                filterCategoryId = null
                                showCategoryFilterDialog = false
                            }
                        )
                    }
                    items(state.categories.sortedBy { state.categoryDisplayName(it.id) }, key = { "cf_${it.id}" }) { cat ->
                        ListItem(
                            headlineContent = { Text(state.categoryDisplayName(cat.id), fontSize = 13.sp) },
                            modifier = Modifier.clickable {
                                filterCategoryId = cat.id
                                showCategoryFilterDialog = false
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCategoryFilterDialog = false }) { Text("Close") }
            }
        )
    }

    // Bulk Move Category Dialog
    if (showBulkCategoryDialog) {
        val chosen = displayedTxs.filter { it.id in selectedTxIds }
        AlertDialog(
            onDismissRequest = { showBulkCategoryDialog = false },
            title = { Text("Move ${chosen.size} Transactions") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 340.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(state.categories.sortedBy { state.categoryDisplayName(it.id) }, key = { "bc_${it.id}" }) { cat ->
                        ListItem(
                            headlineContent = { Text(state.categoryDisplayName(cat.id), fontSize = 13.sp) },
                            modifier = Modifier.clickable {
                                onBulkUpdateCategory(chosen, cat.id)
                                showBulkCategoryDialog = false
                                selectionMode = false
                                selectedTxIds = emptySet()
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showBulkCategoryDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Bulk Delete Confirm Dialog
    if (showBulkDeleteConfirm) {
        val chosen = displayedTxs.filter { it.id in selectedTxIds }
        AlertDialog(
            onDismissRequest = { showBulkDeleteConfirm = false },
            title = { Text("Delete ${chosen.size} Transactions?") },
            text = { Text("This will permanently remove the ${chosen.size} selected transactions from your ledger.") },
            confirmButton = {
                Button(
                    onClick = {
                        onBulkDeleteTx(chosen)
                        showBulkDeleteConfirm = false
                        selectionMode = false
                        selectedTxIds = emptySet()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text("Delete All")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBulkDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun InlinePeriodTabItem(
    title: String,
    subtitle: String?,
    isSelected: Boolean,
    hasActivity: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                color = if (isSelected) D3Colors.DarkTextPrimary else Color(0xFF64748B),
                fontSize = 15.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
            if (hasActivity && !isSelected) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(D3Colors.SignalPrimary.copy(alpha = 0.7f))
                )
            }
        }
        if (subtitle != null) {
            Text(
                text = subtitle,
                color = if (isSelected) Color(0xFFA5B4FC) else Color(0xFF475569),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        } else {
            Spacer(Modifier.height(13.dp))
        }
        Box(
            modifier = Modifier
                .width(if (isSelected) 54.dp else 0.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(if (isSelected) D3Colors.DarkTextPrimary else Color.Transparent)
        )
    }
}
