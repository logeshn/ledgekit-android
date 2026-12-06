package com.ledgekit.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import com.ledgekit.app.viewmodel.FinanceUiState
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun CalendarScreen(
    state: FinanceUiState,
    onEditTx: (TransactionEntity) -> Unit = {},
    onDeleteTx: (TransactionEntity) -> Unit
) {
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

    // Group transactions by day of month
    val txsInMonth = remember(state.filteredTransactions, year, month) {
        state.filteredTransactions.filter { tx ->
            val c = Calendar.getInstance().apply { timeInMillis = tx.dateMillis }
            c.get(Calendar.YEAR) == year && c.get(Calendar.MONTH) == month
        }
    }
    val byDay = remember(txsInMonth) {
        txsInMonth.groupBy { tx ->
            Calendar.getInstance().apply { timeInMillis = tx.dateMillis }.get(Calendar.DAY_OF_MONTH)
        }
    }

    val selectedTxs = byDay[selectedDay].orEmpty()
    val walletMap = state.wallets.associateBy { it.id }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Month Navigator
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = {
                if (month == 0) { month = 11; year -= 1 } else month -= 1
                selectedDay = 1
            }) { Icon(Icons.Default.ChevronLeft, contentDescription = "Previous Month") }

            Text(monthTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

            IconButton(onClick = {
                if (month == 11) { month = 0; year += 1 } else month += 1
                selectedDay = 1
            }) { Icon(Icons.Default.ChevronRight, contentDescription = "Next Month") }
        }

        // Weekday headers
        Row(modifier = Modifier.fillMaxWidth()) {
            listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach { d ->
                Text(
                    d,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        }

        // 7-Column Calendar Grid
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
                                    .height(54.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSel) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface)
                                    .border(
                                        width = if (isSel) 1.5.dp else 0.5.dp,
                                        color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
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
                                    Text("$dayNum", fontSize = 11.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium)
                                    if (inc > 0) Text("+${formatCompactINR(inc)}", fontSize = 8.sp, color = Color(0xFF10B981), maxLines = 1)
                                    if (exp > 0) Text("-${formatCompactINR(exp)}", fontSize = 8.sp, color = Color(0xFFEF4444), maxLines = 1)
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f).height(54.dp))
                        }
                    }
                }
            }
        }

        Text(
            "Day $selectedDay (${selectedTxs.size} transactions)",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
            if (selectedTxs.isEmpty()) {
                item { Text("No transactions on this day.", style = MaterialTheme.typography.bodySmall) }
            } else {
                items(selectedTxs, key = { it.id }) { tx ->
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
