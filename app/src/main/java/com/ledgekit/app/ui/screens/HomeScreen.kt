package com.ledgekit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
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
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.PendingUpiCapture
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.ui.components.formatCompactINR
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.components.formatDateOnly
import com.ledgekit.app.ui.components.formatShortDate
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import com.ledgekit.app.viewmodel.FinanceUiState
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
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
    pendingUpiCaptures: List<PendingUpiCapture> = emptyList(),
    onApproveUpiCapture: (PendingUpiCapture) -> Unit = {},
    onDismissUpiCapture: (PendingUpiCapture) -> Unit = {},
    onFabVisibleChange: (Boolean) -> Unit = {}
) {
    var dialPage by remember { mutableIntStateOf(0) }
    var selectedCategoryFilterId by remember { mutableStateOf<Long?>(null) }
    var searchVisible by remember { mutableStateOf(false) }
    var quickSearch by remember { mutableStateOf("") }
    var sortNewestFirst by remember { mutableStateOf(true) }
    val pagedItems = pagedTransactions?.collectAsLazyPagingItems()
    val usePagedFeed = pagedItems != null && selectedCategoryFilterId == null && quickSearch.isBlank() && sortNewestFirst

    val dayHeaderFmt = remember { SimpleDateFormat("EEEE, d MMMM", Locale.US) }
    val dayKeyFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }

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

    val calNow = remember { Calendar.getInstance() }
    val dayOfMonth = calNow.get(Calendar.DAY_OF_MONTH)
    val daysInMonth = calNow.getActualMaximum(Calendar.DAY_OF_MONTH)
    val daysRemaining = (daysInMonth - dayOfMonth).coerceAtLeast(1)
    val monthStartFmt = remember { SimpleDateFormat("d MMM", Locale.US) }
    val startLabel = remember {
        val c = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1) }
        monthStartFmt.format(c.time)
    }
    val endLabel = remember {
        val c = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, daysInMonth) }
        monthStartFmt.format(c.time)
    }

    val overallBudgets = remember(state.budgets) { state.budgets.filter { it.categoryId == null } }
    val activeSummaryBudgets = remember(state.budgets, overallBudgets) {
        if (overallBudgets.isNotEmpty()) overallBudgets else state.budgets
    }
    val totalBudgetLimit = remember(activeSummaryBudgets) {
        if (activeSummaryBudgets.isNotEmpty()) activeSummaryBudgets.sumOf { it.limitAmount } else 25000.0
    }
    val totalBudgetSpent = remember(activeSummaryBudgets, state.filteredTransactions) {
        if (activeSummaryBudgets.isNotEmpty()) activeSummaryBudgets.sumOf { state.budgetSpent(it) }
        else state.monthExpense
    }
    val budgetPct = ((totalBudgetSpent / totalBudgetLimit.coerceAtLeast(1.0)) * 100.0).toInt().coerceIn(0, 999)
    val remainingBudget = (totalBudgetLimit - totalBudgetSpent).coerceAtLeast(0.0)
    val dailyAllowance = remainingBudget / daysRemaining

    val lentTotal = remember(state.filteredTransactions) {
        state.filteredTransactions.filter { it.type == TxType.LENT }.sumOf { it.amount }
    }
    val lentCount = remember(state.filteredTransactions) {
        state.filteredTransactions.count { it.type == TxType.LENT }
    }
    val borrowedTotal = remember(state.filteredTransactions) {
        state.filteredTransactions.filter { it.type == TxType.BORROWED }.sumOf { it.amount }
    }
    val borrowedCount = remember(state.filteredTransactions) {
        state.filteredTransactions.count { it.type == TxType.BORROWED }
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

    val endOfTodayMillis = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
    }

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
            val k = dayKeyFmt.format(Date(tx.dateMillis))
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

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0D12)),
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = Color(0xFF171830),
                            border = BorderStroke(1.dp, Color(0xFF818CF8).copy(alpha = 0.8f)),
                            modifier = Modifier.clickable { onOpenAskLedgeKit() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = "Ask LedgeKit", tint = Color(0xFFA5B4FC), modifier = Modifier.size(15.dp))
                                Text("Ask AI", color = Color(0xFFE0E7FF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = Color(0xFF122320),
                            border = BorderStroke(1.dp, Color(0xFF34D399).copy(alpha = 0.75f)),
                            modifier = Modifier.clickable { onOpenBusinessHub() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Default.AccountBalance, contentDescription = "Net Worth and Business P&L", tint = Color(0xFF34D399), modifier = Modifier.size(15.dp))
                                Text("Net Worth", color = Color(0xFFA7F3D0), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = Color(0xFF1E2235),
                            border = BorderStroke(1.dp, Color(0xFF6366F1)),
                            modifier = Modifier.clickable { onOpenExplore() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Default.Explore, contentDescription = "Explore", tint = Color(0xFF818CF8), modifier = Modifier.size(15.dp))
                                Text("OrderVault", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = Color(0xFF102420),
                            border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.75f)),
                            modifier = Modifier.clickable { onOpenMileage() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Default.LocalGasStation, contentDescription = "Mileage", tint = Color(0xFF34D399), modifier = Modifier.size(15.dp))
                                Text("Mileage", color = Color(0xFF6EE7B7), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = Color(0xFF231D10),
                            border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.7f)),
                            modifier = Modifier.clickable { onOpenBills() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Default.EventRepeat, contentDescription = "Bills", tint = Color(0xFFFBBF24), modifier = Modifier.size(15.dp))
                                Text("Bills", color = Color(0xFFFDE68A), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = Color(0xFF0F212E),
                            border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.7f)),
                            modifier = Modifier.clickable { onOpenSplits() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Default.Groups, contentDescription = "Splits", tint = Color(0xFF38BDF8), modifier = Modifier.size(15.dp))
                                Text("Splits", color = Color(0xFFBAE6FD), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = Color(0xFF1E1630),
                            border = BorderStroke(1.dp, Color(0xFFA78BFA).copy(alpha = 0.7f)),
                            modifier = Modifier.clickable { onOpenWeight() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Default.MonitorWeight, contentDescription = "Weight", tint = Color(0xFFA78BFA), modifier = Modifier.size(15.dp))
                                Text("Weight", color = Color(0xFFDDD6FE), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    IconButton(onClick = onViewAllTransactions) {
                        Icon(Icons.Default.MoreVert, contentDescription = "More options", tint = Color(0xFFCBD5E1))
                    }
                }

                Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                    if (displayName.isNotBlank()) {
                        Text(
                            text = greetingText,
                            color = Color(0xFFF1F5F9),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = displayName,
                            color = Color.White,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Text(
                            text = greetingText,
                            color = Color.White,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Your financial overview",
                            color = Color(0xFF94A3B8),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                if (pendingUpiCaptures.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFF131B2E),
                        border = BorderStroke(1.dp, Color(0xFF6366F1).copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Pending UPI Captures (${pendingUpiCaptures.size})",
                                    color = Color(0xFFE0E7FF),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "1-tap log",
                                    color = Color(0xFFA5B4FC),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            pendingUpiCaptures.take(3).forEach { cap ->
                                val isCredit = cap.type == TxType.INCOME
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = cap.merchant,
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${cap.sourceApp} • ${if (isCredit) "Credit" else "Debit"} • ${formatINR(Money.fromPaise(cap.amountPaise))}",
                                            color = if (isCredit) Color(0xFF34D399) else Color(0xFFFCA5A5),
                                            fontSize = 12.sp
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        TextButton(
                                            onClick = { onDismissUpiCapture(cap) },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text("Skip", fontSize = 12.sp, color = Color(0xFF94A3B8))
                                        }
                                        Button(
                                            onClick = { onApproveUpiCapture(cap) },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                            shape = RoundedCornerShape(99.dp)
                                        ) {
                                            Text("Add", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Wallet / Account Cards Row (e.g. Expense Tracker, Kulfi Business)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(state.wallets, key = { it.id }) { w ->
                        val isSelected = state.selectedWalletId == w.id
                        val wTxCount = state.transactions.count { it.walletId == w.id || it.toWalletId == w.id }
                        val wBal = state.walletBalance(w)
                        val isNeg = wBal < 0.0
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color(0xFF151922),
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) Color(0xFF818CF8) else Color(0xFF23293A)
                            ),
                            modifier = Modifier
                                .width(196.dp)
                                .clickable {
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
                                        color = Color.White,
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
                                                .background(Color(0xFF94A3B8))
                                        )
                                    }
                                }
                                Text(
                                    text = "${if (isNeg) "▾ " else ""}${formatINR(wBal)}",
                                    color = if (isNeg) Color(0xFFFF6B6B) else Color(0xFF34D399),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "$wTxCount transactions",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                // Monthly Budget Progress Card with "Today" marker & Daily Allowance
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF151922),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(Color(0xFF6366F1), Color(0xFF8B9CF6))
                                    )
                                )
                                .padding(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Budget",
                                        color = Color.White,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Row(verticalAlignment = Alignment.Bottom) {
                                        Text(
                                            text = formatINR(totalBudgetSpent),
                                            color = Color.White,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "spent of ${formatINR(totalBudgetLimit)}",
                                            color = Color.White.copy(alpha = 0.85f),
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.22f),
                                    modifier = Modifier.size(36.dp).clickable { onViewAllTransactions() }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Default.History, contentDescription = "History", tint = Color.White, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val todayFraction = (dayOfMonth.toFloat() / daysInMonth.toFloat()).coerceIn(0.08f, 0.92f)
                            Box(modifier = Modifier.fillMaxWidth()) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFFE2E8F0),
                                    modifier = Modifier.align(Alignment.TopStart).padding(start = (todayFraction * 220f).dp)
                                ) {
                                    Text(
                                        text = "Today",
                                        color = Color(0xFF0F172A),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(22.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(Color(0xFF202534))
                            ) {
                                val fillFrac = (budgetPct / 100f).coerceIn(0.04f, 1f)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(fillFrac)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(Color(0xFF4F46E5))
                                )
                                Text(
                                    text = "$budgetPct%",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.align(Alignment.Center)
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .padding(start = (todayFraction * 240f).dp)
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFE2E8F0))
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(startLabel, color = Color(0xFF94A3B8), fontSize = 11.sp)
                                Text(endLabel, color = Color(0xFF94A3B8), fontSize = 11.sp)
                            }

                            Text(
                                text = "You can spend ${formatINR(dailyAllowance)}/day for $daysRemaining more days",
                                color = Color(0xFF94A3B8),
                                fontSize = 12.sp,
                                modifier = Modifier.align(Alignment.CenterHorizontally)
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
                        color = Color(0xFF151922),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    modifier = Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF334155)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.ArrowUpward, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                }
                                Text("Lent", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(
                                text = formatINR(lentTotal),
                                color = Color(0xFF60A5FA),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.align(Alignment.End)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("x$lentCount", color = Color(0xFF64748B), fontSize = 11.sp)
                                Text("All Time", color = Color(0xFF64748B), fontSize = 11.sp)
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFF151922),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(
                                    modifier = Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF334155)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.ArrowDownward, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                }
                                Text("Borrowed", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(
                                text = formatINR(borrowedTotal),
                                color = Color(0xFF60A5FA),
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.align(Alignment.End)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("x$borrowedCount", color = Color(0xFF64748B), fontSize = 11.sp)
                                Text("All Time", color = Color(0xFF64748B), fontSize = 11.sp)
                            }
                        }
                    }
                }

                // Balance / Net Trend Line Card
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF151922),
                    modifier = Modifier.fillMaxWidth().height(110.dp)
                ) {
                    val points = remember(state.filteredTransactions, state.selectedWalletId) {
                        val recent = state.filteredTransactions.filter { it.isPaid }.take(16).reversed()
                        if (recent.size < 2) listOf(100.0, 80.0, 65.0, 40.0, 20.0)
                        else {
                            var running = 0.0
                            recent.map { tx ->
                                running += when (tx.type) {
                                    TxType.INCOME, TxType.BORROWED -> tx.amount
                                    TxType.EXPENSE, TxType.LENT -> -tx.amount
                                    TxType.TRANSFER -> when {
                                        state.selectedWalletId == null -> 0.0
                                        tx.walletId == state.selectedWalletId -> -tx.amount
                                        tx.toWalletId == state.selectedWalletId -> tx.amount
                                        else -> 0.0
                                    }
                                    else -> 0.0
                                }
                                running
                            }
                        }
                    }
                    Box(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                        Text(
                            text = formatCompactINR(state.totalBalance, state.totalBalanceCurrencySymbol),
                            color = Color(0xFF94A3B8),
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
                                color = Color(0xFF94A3B8),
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
                    color = Color(0xFF151922),
                    border = BorderStroke(1.dp, Color(0xFF262D40)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "BALANCES BY CURRENCY (NO FX CONVERSION)",
                            color = Color(0xFF94A3B8),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(state.currencySubtotals, key = { it.isoCode }) { sub ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFF1E2433),
                                    border = BorderStroke(0.8.dp, Color(0xFF334155))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = sub.isoCode,
                                            color = Color(0xFF818CF8),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        Text(
                                            text = formatINR(sub.totalBalance, sub.symbol),
                                            color = Color.White,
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
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF161922))
                    .height(196.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width * 0.56f, size.height * 0.14f)
                    val radii = listOf(190.dp.toPx(), 145.dp.toPx(), 102.dp.toPx(), 62.dp.toPx())
                    val ringColors = listOf(
                        Color(0xFF232838),
                        Color(0xFF2D2542),
                        Color(0xFF25324B),
                        Color(0xFF1A1E2B)
                    )
                    radii.forEachIndexed { i, r ->
                        drawCircle(
                            color = ringColors[i],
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
                        color = if (isSelected) Color(0xFF6366F1) else Color(0xFF1F2433),
                        shadowElevation = 4.dp,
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
                    Icon(Icons.Default.Search, contentDescription = "Search", tint = Color(0xFF94A3B8))
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF22283A),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 10.dp)
                        .clickable { dialPage = (dialPage + 1) % 4 }
                ) {
                    Text(
                        text = "›‹",
                        color = Color(0xFFCBD5E1),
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
                                .background(if (dialPage % 2 == p) Color(0xFF818CF8) else Color(0xFF475569))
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
            val upcomingNet = upcomingList.sumOf { tx ->
                when (tx.type) {
                    TxType.INCOME, TxType.BORROWED -> tx.amount
                    TxType.EXPENSE, TxType.LENT -> -tx.amount
                    else -> 0.0
                }
            }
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
                        color = Color(0xFF151922),
                        border = BorderStroke(0.8.dp, Color(0xFF23293A)),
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
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF161922)),
                    modifier = Modifier.padding(16.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "No transactions in this view. Import your Cashew .sql backup or tap + to add an entry.",
                            color = Color(0xFFE2E8F0),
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
                k to txs.sumOf { tx ->
                    when (tx.type) {
                        TxType.INCOME, TxType.BORROWED -> tx.amount
                        TxType.EXPENSE, TxType.LENT -> -tx.amount
                        else -> 0.0
                    }
                }
            }
            items(
                count = pagedItems.itemCount,
                key = { idx -> pagedItems.peek(idx)?.let { "ptx_${it.id}" } ?: "ptx_ph_$idx" }
            ) { idx ->
                val tx = pagedItems[idx] ?: return@items
                if (!tx.isPaid || tx.dateMillis > endOfTodayMillis) return@items
                val curDayKey = dayKeyFmt.format(Date(tx.dateMillis))
                var prevDayKey: String? = null
                var p = idx - 1
                while (p >= 0) {
                    val prevTx = pagedItems.peek(p)
                    if (prevTx != null && prevTx.isPaid && prevTx.dateMillis <= endOfTodayMillis) {
                        prevDayKey = dayKeyFmt.format(Date(prevTx.dateMillis))
                        break
                    }
                    p--
                }
                if (prevDayKey != curDayKey) {
                    val headerDate = dayHeaderFmt.format(Date(tx.dateMillis))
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
                val headerDate = dayHeaderFmt.format(Date(sampleMillis))
                val dayNet = dayTxs.sumOf { tx ->
                    when (tx.type) {
                        TxType.INCOME, TxType.BORROWED -> tx.amount
                        TxType.EXPENSE, TxType.LENT -> -tx.amount
                        else -> 0.0
                    }
                }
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
    onDelete: () -> Unit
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
        colors = CardDefaults.cardColors(containerColor = Color(0xFF161922)),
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
                Text(tx.title, fontWeight = FontWeight.SemiBold, color = Color(0xFFF1F5F9), maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                    "${if (tx.type == TxType.TRANSFER) "⇄ " else if (isPositive) "+" else "-"}${formatINR(tx.amount)}",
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
