package com.ledgekit.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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

@Composable
fun CalendarScreen(
    state: FinanceUiState,
    onEditTx: (TransactionEntity) -> Unit = {},
    onDeleteTx: (TransactionEntity) -> Unit
) {
    var rangeMode by remember { mutableStateOf(LedgerRangeMode.DAILY) }
    var year by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.YEAR)) }
    var month by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.MONTH)) }
    var selectedDay by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.DAY_OF_MONTH)) }

    val cal = remember(year, month) {
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, 1)
        }
    }
    val monthTitle = SimpleDateFormat("MMMM yyyy", Locale.US).format(cal.time)
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstDayOfWeek = cal.get(Calendar.DAY_OF_WEEK) - 1 // 0 = Sun

    val selectedCal = remember(year, month, selectedDay, daysInMonth) {
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, selectedDay.coerceIn(1, daysInMonth))
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    val txsInYear = remember(state.filteredTransactions, year) {
        state.filteredTransactions.filter { tx ->
            val c = Calendar.getInstance().apply { timeInMillis = tx.dateMillis }
            c.get(Calendar.YEAR) == year
        }
    }
    val byMonthInYear = remember(txsInYear) {
        txsInYear.groupBy { tx ->
            Calendar.getInstance().apply { timeInMillis = tx.dateMillis }.get(Calendar.MONTH)
        }
    }

    val txsInMonth = remember(txsInYear, month) {
        byMonthInYear[month].orEmpty()
    }
    val byDay = remember(txsInMonth) {
        txsInMonth.groupBy { tx ->
            Calendar.getInstance().apply { timeInMillis = tx.dateMillis }.get(Calendar.DAY_OF_MONTH)
        }
    }

    val displayedTxs = remember(state.filteredTransactions, rangeMode, year, month, selectedDay, selectedCal, txsInMonth, txsInYear) {
        when (rangeMode) {
            LedgerRangeMode.DAILY -> {
                txsInMonth.filter { tx ->
                    val c = Calendar.getInstance().apply { timeInMillis = tx.dateMillis }
                    c.get(Calendar.DAY_OF_MONTH) == selectedDay
                }
            }
            LedgerRangeMode.WEEKLY -> {
                val wkCal = selectedCal.clone() as Calendar
                val diffFromMon = (wkCal.get(Calendar.DAY_OF_WEEK) + 5) % 7
                wkCal.add(Calendar.DAY_OF_MONTH, -diffFromMon)
                val weekStart = wkCal.timeInMillis
                val weekEnd = weekStart + 7L * 86_400_000L
                state.filteredTransactions.filter { it.dateMillis in weekStart until weekEnd }
            }
            LedgerRangeMode.MONTHLY -> txsInMonth
            LedgerRangeMode.YEARLY -> txsInYear
            LedgerRangeMode.ALL -> state.filteredTransactions
        }
    }

    val periodExpense = remember(displayedTxs) {
        displayedTxs.filter { it.isPaid && it.type == TxType.EXPENSE }.sumOf { it.amount }
    }
    val periodIncome = remember(displayedTxs) {
        displayedTxs.filter { it.isPaid && it.type == TxType.INCOME }.sumOf { it.amount }
    }

    val headerSummaryText = remember(rangeMode, year, month, selectedDay, displayedTxs, monthTitle) {
        when (rangeMode) {
            LedgerRangeMode.DAILY -> "Day $selectedDay (${displayedTxs.size} transactions)"
            LedgerRangeMode.WEEKLY -> "Week of ${SimpleDateFormat("d MMM", Locale.US).format(selectedCal.time)} (${displayedTxs.size} transactions)"
            LedgerRangeMode.MONTHLY -> "$monthTitle (${displayedTxs.size} transactions)"
            LedgerRangeMode.YEARLY -> "Year $year (${displayedTxs.size} transactions)"
            LedgerRangeMode.ALL -> "All Time (${displayedTxs.size} transactions)"
        }
    }

    val walletMap = state.wallets.associateBy { it.id }
    val monthNames = remember { listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0D12))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // View Switcher: Daily | Weekly | Monthly | Yearly | All
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(LedgerRangeMode.entries) { mode ->
                FilterChip(
                    selected = rangeMode == mode,
                    onClick = { rangeMode = mode },
                    label = {
                        Text(
                            mode.label,
                            fontSize = 12.sp,
                            fontWeight = if (rangeMode == mode) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                )
            }
        }

        // Period Navigator (hidden in All mode)
        if (rangeMode != LedgerRangeMode.ALL) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    if (rangeMode == LedgerRangeMode.YEARLY || rangeMode == LedgerRangeMode.MONTHLY) {
                        year -= 1
                    } else {
                        if (month == 0) { month = 11; year -= 1 } else month -= 1
                        selectedDay = 1
                    }
                }) { Icon(Icons.Default.ChevronLeft, contentDescription = "Previous", tint = Color(0xFFE2E8F0)) }

                Text(
                    text = if (rangeMode == LedgerRangeMode.YEARLY || rangeMode == LedgerRangeMode.MONTHLY) "$year" else monthTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )

                IconButton(onClick = {
                    if (rangeMode == LedgerRangeMode.YEARLY || rangeMode == LedgerRangeMode.MONTHLY) {
                        year += 1
                    } else {
                        if (month == 11) { month = 0; year += 1 } else month += 1
                        selectedDay = 1
                    }
                }) { Icon(Icons.Default.ChevronRight, contentDescription = "Next", tint = Color(0xFFE2E8F0)) }
            }
        }

        // Monthly Mode -> 3x4 Month Calendar Grid (Jan..Dec) instead of day grid
        if (rangeMode == LedgerRangeMode.MONTHLY) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (rowIdx in 0 until 3) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (colIdx in 0 until 4) {
                            val mIdx = rowIdx * 4 + colIdx
                            val mList = byMonthInYear[mIdx].orEmpty()
                            val mExp = mList.filter { it.isPaid && it.type == TxType.EXPENSE }.sumOf { it.amount }
                            val mInc = mList.filter { it.isPaid && it.type == TxType.INCOME }.sumOf { it.amount }
                            val isSel = mIdx == month

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(64.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isSel) Color(0xFF6366F1).copy(alpha = 0.25f) else Color(0xFF151922))
                                    .border(
                                        width = if (isSel) 1.5.dp else 0.6.dp,
                                        color = if (isSel) Color(0xFF818CF8) else Color(0xFF23293A),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable { month = mIdx }
                                    .padding(6.dp)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = monthNames[mIdx],
                                        fontSize = 13.sp,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.SemiBold,
                                        color = Color.White
                                    )
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        if (mInc > 0) Text("+${formatCompactINR(mInc)}", fontSize = 9.sp, color = Color(0xFF10B981), maxLines = 1)
                                        if (mExp > 0) Text("-${formatCompactINR(mExp)}", fontSize = 9.sp, color = Color(0xFFEF4444), maxLines = 1)
                                        if (mInc == 0.0 && mExp == 0.0) Text("—", fontSize = 9.sp, color = Color(0xFF475569))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else if (rangeMode == LedgerRangeMode.DAILY || rangeMode == LedgerRangeMode.WEEKLY) {
            // Day Calendar Grid (Daily / Weekly modes)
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
                                        .height(50.dp)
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
                                Spacer(modifier = Modifier.weight(1f).height(50.dp))
                            }
                        }
                    }
                }
            }
        }

        // Period Summary & Transaction Count
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = headerSummaryText,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Text(
                text = "-${formatINR(periodExpense)}" + if (periodIncome > 0) "  +${formatINR(periodIncome)}" else "",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFFF6B6B)
            )
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            if (displayedTxs.isEmpty()) {
                item {
                    Text(
                        "No transactions for this ${rangeMode.label.lowercase()} view.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF94A3B8)
                    )
                }
            } else {
                items(displayedTxs, key = { it.id }) { tx ->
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
