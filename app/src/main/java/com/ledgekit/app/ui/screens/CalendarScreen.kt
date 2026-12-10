package com.ledgekit.app.ui.screens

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
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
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
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.ui.components.formatCompactINR
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.viewmodel.FinanceUiState
import java.text.SimpleDateFormat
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
    val diffDays = ((todayStartMillis - dayStartMillis) / 86_400_000L).toInt()
    val cal = Calendar.getInstance().apply { timeInMillis = dayStartMillis }
    val yr = cal.get(Calendar.YEAR)
    val dayMonthFmt = SimpleDateFormat("d MMMM", Locale.US)
    val fullFmt = SimpleDateFormat(if (yr == currentYear) "EEEE, d MMMM" else "EEEE, d MMM yyyy", Locale.US)
    return when (diffDays) {
        0 -> "Today, ${dayMonthFmt.format(Date(dayStartMillis))}"
        1 -> "Yesterday, ${dayMonthFmt.format(Date(dayStartMillis))}"
        else -> fullFmt.format(Date(dayStartMillis))
    }
}

@Composable
fun CalendarScreen(
    state: FinanceUiState,
    onEditTx: (TransactionEntity) -> Unit = {},
    onDeleteTx: (TransactionEntity) -> Unit
) {
    val nowCal = remember { Calendar.getInstance() }
    val currentYear = remember { nowCal.get(Calendar.YEAR) }
    val currentMonth = remember { nowCal.get(Calendar.MONTH) }
    val todayStartMillis = remember { startOfDayMillis(System.currentTimeMillis()) }
    val currentWeekStart = remember { startOfWeekMondayMillis(System.currentTimeMillis()) }

    var rangeModeName by rememberSaveable { mutableStateOf(LedgerRangeMode.MONTHLY.name) }
    val rangeMode = remember(rangeModeName) {
        LedgerRangeMode.entries.firstOrNull { it.name == rangeModeName } ?: LedgerRangeMode.MONTHLY
    }
    var year by rememberSaveable { mutableIntStateOf(currentYear) }
    var month by rememberSaveable { mutableIntStateOf(currentMonth) }
    var selectedDay by rememberSaveable { mutableIntStateOf(nowCal.get(Calendar.DAY_OF_MONTH)) }
    var selectedWeekStart by rememberSaveable { mutableLongStateOf(currentWeekStart) }

    val cal = remember(year, month) {
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
        }
    }
    val monthTitle = remember(year, month) { SimpleDateFormat("MMMM yyyy", Locale.US).format(cal.time) }
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstDayOfWeek = cal.get(Calendar.DAY_OF_WEEK) - 1 // 0 = Sun

    // Build continuous horizontal month strip (earliest tx or 18 months back -> +2 months ahead)
    val monthSlots = remember(state.filteredTransactions, currentYear, currentMonth) {
        val minTxMillis = state.filteredTransactions.minOfOrNull { it.dateMillis }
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

        val monthFullFmt = SimpleDateFormat("MMMM", Locale.US)
        val out = mutableListOf<MonthSlot>()
        val iter = startCal.clone() as Calendar
        while (!iter.after(endCal)) {
            val y = iter.get(Calendar.YEAR)
            val m = iter.get(Calendar.MONTH)
            out.add(
                MonthSlot(
                    year = y,
                    month = m,
                    label = monthFullFmt.format(iter.time),
                    yearLabel = if (y != currentYear) "$y" else null
                )
            )
            iter.add(Calendar.MONTH, 1)
        }
        out
    }

    // Build continuous horizontal week strip (Mon..Sun)
    val weekSlots = remember(state.filteredTransactions, currentWeekStart, currentYear) {
        val minTxMillis = state.filteredTransactions.minOfOrNull { it.dateMillis }
        val defaultStart = currentWeekStart - 20L * 7L * 86_400_000L
        val earliestWeek = if (minTxMillis != null && minTxMillis > 0L) {
            minOf(startOfWeekMondayMillis(minTxMillis), defaultStart)
        } else {
            defaultStart
        }
        val latestWeek = currentWeekStart + 2L * 7L * 86_400_000L
        val dayFmt = SimpleDateFormat("d", Locale.US)
        val dayMonFmt = SimpleDateFormat("d MMM", Locale.US)

        val out = mutableListOf<WeekSlot>()
        var cur = earliestWeek
        while (cur <= latestWeek) {
            val endExclusive = cur + 7L * 86_400_000L
            val endInclusive = cur + 6L * 86_400_000L
            val sCal = Calendar.getInstance().apply { timeInMillis = cur }
            val eCal = Calendar.getInstance().apply { timeInMillis = endInclusive }
            val sameMonth = sCal.get(Calendar.MONTH) == eCal.get(Calendar.MONTH) &&
                sCal.get(Calendar.YEAR) == eCal.get(Calendar.YEAR)
            val label = if (sameMonth) {
                "${dayFmt.format(sCal.time)}–${dayMonFmt.format(eCal.time)}"
            } else {
                "${dayMonFmt.format(sCal.time)}–${dayMonFmt.format(eCal.time)}"
            }
            val subLabel = when {
                cur == currentWeekStart -> "This week"
                cur == currentWeekStart - 7L * 86_400_000L -> "Last week"
                sCal.get(Calendar.YEAR) != currentYear -> "${sCal.get(Calendar.YEAR)}"
                else -> null
            }
            out.add(WeekSlot(cur, endExclusive, label, subLabel))
            cur += 7L * 86_400_000L
        }
        out
    }

    // Build horizontal year strip
    val yearSlots = remember(state.filteredTransactions, currentYear) {
        val minYr = state.filteredTransactions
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
    val activeMonthKeys = remember(state.filteredTransactions) {
        state.filteredTransactions.map { tx ->
            val c = Calendar.getInstance().apply { timeInMillis = tx.dateMillis }
            c.get(Calendar.YEAR) * 100 + c.get(Calendar.MONTH)
        }.toSet()
    }
    val activeWeekKeys = remember(state.filteredTransactions) {
        state.filteredTransactions.map { tx -> startOfWeekMondayMillis(tx.dateMillis) }.toSet()
    }

    val txsInYear = remember(state.filteredTransactions, year) {
        state.filteredTransactions.filter { tx ->
            Calendar.getInstance().apply { timeInMillis = tx.dateMillis }.get(Calendar.YEAR) == year
        }
    }
    val txsInMonth = remember(txsInYear, month) {
        txsInYear.filter { tx ->
            Calendar.getInstance().apply { timeInMillis = tx.dateMillis }.get(Calendar.MONTH) == month
        }
    }
    val byDay = remember(txsInMonth) {
        txsInMonth.groupBy { tx ->
            Calendar.getInstance().apply { timeInMillis = tx.dateMillis }.get(Calendar.DAY_OF_MONTH)
        }
    }

    val displayedTxs = remember(state.filteredTransactions, rangeMode, year, month, selectedDay, selectedWeekStart, txsInMonth, txsInYear) {
        val raw = when (rangeMode) {
            LedgerRangeMode.DAILY -> {
                txsInMonth.filter { tx ->
                    Calendar.getInstance().apply { timeInMillis = tx.dateMillis }.get(Calendar.DAY_OF_MONTH) == selectedDay
                }
            }
            LedgerRangeMode.WEEKLY -> {
                val weekEnd = selectedWeekStart + 7L * 86_400_000L
                state.filteredTransactions.filter { it.dateMillis in selectedWeekStart until weekEnd }
            }
            LedgerRangeMode.MONTHLY -> txsInMonth
            LedgerRangeMode.YEARLY -> txsInYear
            LedgerRangeMode.ALL -> state.filteredTransactions
        }
        raw.sortedByDescending { it.dateMillis }
    }

    // Group displayed transactions by calendar day (just like Cashew!)
    val groupedByDay = remember(displayedTxs, todayStartMillis, currentYear) {
        displayedTxs
            .groupBy { startOfDayMillis(it.dateMillis) }
            .entries
            .sortedByDescending { it.key }
            .map { (dayStart, dayTxs) ->
                val dayInc = dayTxs.filter { it.isPaid && it.type == TxType.INCOME }.sumOf { it.amount }
                val dayExp = dayTxs.filter { it.isPaid && it.type == TxType.EXPENSE }.sumOf { it.amount }
                DayTxGroup(
                    dayKey = dayStart,
                    headerTitle = formatDayGroupHeader(dayStart, todayStartMillis, currentYear),
                    netTotal = dayInc - dayExp,
                    txs = dayTxs.sortedByDescending { it.dateMillis }
                )
            }
    }

    val periodExpense = remember(displayedTxs) {
        displayedTxs.filter { it.isPaid && it.type == TxType.EXPENSE }.sumOf { it.amount }
    }
    val periodIncome = remember(displayedTxs) {
        displayedTxs.filter { it.isPaid && it.type == TxType.INCOME }.sumOf { it.amount }
    }
    val periodNet = periodIncome - periodExpense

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
            .background(Color(0xFF0B0D12))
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
                    text = "Activity",
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                if (!isViewingCurrent) {
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = Color(0xFF6366F1).copy(alpha = 0.2f),
                        border = BorderStroke(0.9.dp, Color(0xFF818CF8)),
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
            }

            // Range Mode Switcher: Daily | Weekly | Monthly | Yearly | All
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(LedgerRangeMode.entries) { mode ->
                    val isSel = rangeMode == mode
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSel) Color(0xFF6366F1) else Color(0xFF151922),
                        border = BorderStroke(1.dp, if (isSel) Color(0xFF818CF8) else Color(0xFF23293A)),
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
                    HorizontalDivider(color = Color(0xFF1F2433), thickness = 1.dp)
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
                    HorizontalDivider(color = Color(0xFF1F2433), thickness = 1.dp)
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
                    HorizontalDivider(color = Color(0xFF1F2433), thickness = 1.dp)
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
                        }) { Icon(Icons.Default.ChevronLeft, contentDescription = "Previous", tint = Color(0xFFE2E8F0)) }

                        Text(
                            text = monthTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )

                        IconButton(onClick = {
                            if (month == 11) { month = 0; year += 1 } else month += 1
                            selectedDay = 1
                        }) { Icon(Icons.Default.ChevronRight, contentDescription = "Next", tint = Color(0xFFE2E8F0)) }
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
                                        val exp = dayList.filter { it.isPaid && it.type == TxType.EXPENSE }.sumOf { it.amount }
                                        val inc = dayList.filter { it.isPaid && it.type == TxType.INCOME }.sumOf { it.amount }
                                        val isSel = dayNum == selectedDay

                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(46.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (isSel) Color(0xFF6366F1).copy(alpha = 0.24f) else Color(0xFF151922))
                                                .border(
                                                    width = if (isSel) 1.5.dp else 0.5.dp,
                                                    color = if (isSel) Color(0xFF818CF8) else Color(0xFF23293A),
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
                                                    color = Color.White,
                                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                                )
                                                if (inc > 0) Text("+${formatCompactINR(inc)}", fontSize = 8.sp, color = Color(0xFF10B981), maxLines = 1)
                                                if (exp > 0) Text("-${formatCompactINR(exp)}", fontSize = 8.sp, color = Color(0xFFEF4444), maxLines = 1)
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
            color = Color(0xFF151922),
            border = BorderStroke(0.8.dp, Color(0xFF23293A)),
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
                        text = formatINR(periodExpense),
                        color = Color(0xFFF87171),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(Modifier.width(1.dp).height(16.dp).background(Color(0xFF23293A)))
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("▴ ", color = Color(0xFF10B981), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = formatINR(periodIncome),
                        color = Color(0xFF34D399),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(Modifier.width(1.dp).height(16.dp).background(Color(0xFF23293A)))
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
                        text = "$netPrefix${formatINR(kotlin.math.abs(periodNet))}",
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
                        color = Color(0xFF151922),
                        border = BorderStroke(0.7.dp, Color(0xFF23293A)),
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "No transactions here",
                                color = Color.White,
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
                                text = "$daySign${formatINR(kotlin.math.abs(group.netTotal))}",
                                color = dayColor,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    items(group.txs, key = { it.id }) { tx ->
                        TransactionRow(
                            tx = tx,
                            categoryLabel = if (tx.type == TxType.TRANSFER) {
                                "${walletMap[tx.walletId]?.name ?: "Wallet"} → ${walletMap[tx.toWalletId]?.name ?: "Wallet"}"
                            } else state.categoryDisplayName(tx.categoryId),
                            categoryColor = Color(state.categories.firstOrNull { it.id == tx.categoryId }?.colorHex ?: 0xFF3B82F6),
                            onEdit = { onEditTx(tx) },
                            onDelete = { onDeleteTx(tx) }
                        )
                    }
                }
            }
        }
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
                color = if (isSelected) Color.White else Color(0xFF64748B),
                fontSize = 15.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
            if (hasActivity && !isSelected) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF6366F1).copy(alpha = 0.7f))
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
                .background(if (isSelected) Color.White else Color.Transparent)
        )
    }
}
