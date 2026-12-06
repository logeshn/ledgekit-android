package com.ledgekit.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.*
import com.ledgekit.app.ui.components.formatCompactINR
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.components.formatShortDate
import com.ledgekit.app.viewmodel.FinanceUiState
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun HomeScreen(
    state: FinanceUiState,
    onSelectWallet: (Long?) -> Unit,
    onMarkPaid: (TransactionEntity) -> Unit,
    onEditTx: (TransactionEntity) -> Unit,
    onDeleteTx: (TransactionEntity) -> Unit,
    onImportCashewSql: () -> Unit,
    onViewAllTransactions: () -> Unit = {}
) {
    var quickSearch by remember { mutableStateOf("") }
    val walletMap = state.wallets.associateBy { it.id }
    val pendingDebts = state.filteredTransactions.filter { !it.isPaid || it.type == TxType.BORROWED || it.type == TxType.LENT }.take(3)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.72f),
                                Color(0xFF0F172A)
                            )
                        )
                    )
                    .padding(20.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("LedgeKit", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.85f), fontWeight = FontWeight.Bold)
                        Text(state.userName ?: "", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.75f))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("TOTAL BALANCE", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                    Text(
                        formatINR(state.totalBalance),
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    WalletChip(
                        name = "All Wallets",
                        balance = state.wallets.sumOf { state.walletBalance(it) },
                        color = MaterialTheme.colorScheme.primary,
                        selected = state.selectedWalletId == null,
                        onClick = { onSelectWallet(null) }
                    )
                }
                items(state.wallets) { w ->
                    WalletChip(
                        name = w.name,
                        balance = state.walletBalance(w),
                        color = Color(w.colorHex),
                        selected = state.selectedWalletId == w.id,
                        onClick = { onSelectWallet(w.id) }
                    )
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SummaryCard("This Month Income", formatINR(state.monthIncome), Color(0xFF10B981), Modifier.weight(1f))
                SummaryCard("This Month Expense", formatINR(state.monthExpense), Color(0xFFEF4444), Modifier.weight(1f))
            }
        }

        if (state.budgets.isNotEmpty()) {
            item { Text("Budgets", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            items(state.budgets.take(2)) { b ->
                val spent = state.budgetSpent(b)
                val progress = (spent / b.limitAmount.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(b.name, fontWeight = FontWeight.SemiBold)
                            Text("${formatINR(spent)} / ${formatINR(b.limitAmount)}", style = MaterialTheme.typography.bodySmall)
                        }
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(99.dp)),
                            color = if (spent > b.limitAmount) Color(0xFFEF4444) else Color(b.colorHex)
                        )
                    }
                }
            }
        }

        if (pendingDebts.isNotEmpty()) {
            item { Text("Upcoming & Debts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            items(pendingDebts) { tx ->
                Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tx.title, fontWeight = FontWeight.SemiBold)
                            Text("${tx.type} • ${formatINR(tx.amount)}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (!tx.isPaid) {
                            FilledTonalButton(onClick = { onMarkPaid(tx) }) { Text("Mark Paid") }
                        }
                    }
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Recent Transactions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("${state.filteredTransactions.size} total", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FilledTonalButton(onClick = onViewAllTransactions, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                    Text("All Transactions", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = quickSearch,
                onValueChange = { quickSearch = it },
                placeholder = { Text("Search Zomato, Biryani, Petrol, Karur...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        item {
            val monthFmt = remember { SimpleDateFormat("MMM yyyy", Locale.US) }
            val monthKeyFmt = remember { SimpleDateFormat("yyyy-MM", Locale.US) }
            val byMonth = remember(state.filteredTransactions) {
                state.filteredTransactions
                    .groupBy { monthKeyFmt.format(Date(it.dateMillis)) }
                    .toSortedMap(compareByDescending { it })
            }
            var expandedMonth by remember { mutableStateOf<String?>(byMonth.keys.firstOrNull()) }

            if (byMonth.isNotEmpty()) {
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Monthly Transactions", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        byMonth.forEach { (mKey, mList) ->
                            val expSum = mList.filter { it.type == TxType.EXPENSE }.sumOf { it.amount }
                            val incSum = mList.filter { it.type == TxType.INCOME }.sumOf { it.amount }
                            val sampleDate = mList.firstOrNull()?.dateMillis ?: 0L
                            val mLabel = if (sampleDate > 0L) monthFmt.format(Date(sampleDate)) else mKey
                            val isOpen = expandedMonth == mKey

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isOpen) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth().clickable {
                                    expandedMonth = if (isOpen) null else mKey
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(mLabel, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                        Text("${mList.size} txns · Tap to ${if (isOpen) "hide" else "view"}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("-${formatCompactINR(expSum)}", fontWeight = FontWeight.ExtraBold, color = Color(0xFFEF4444), style = MaterialTheme.typography.bodyMedium)
                                        if (incSum > 0.0) {
                                            Text("+${formatCompactINR(incSum)}", fontWeight = FontWeight.SemiBold, color = Color(0xFF10B981), style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }

                            if (isOpen) {
                                mList.take(8).forEach { mtx ->
                                    val mCat = state.categories.firstOrNull { it.id == mtx.categoryId }
                                    val mParent = mCat?.parentCategoryId?.let { pid -> state.categories.firstOrNull { it.id == pid } }
                                    val mEmoji = CategoryEmojiHelper.emojiFor(mCat?.name ?: mtx.title, mParent?.name, mtx.type == TxType.INCOME)
                                    Row(
                                        modifier = Modifier.fillMaxWidth().clickable { onEditTx(mtx) }.padding(horizontal = 8.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("$mEmoji ${mtx.title.ifBlank { mCat?.name ?: "Item" }}", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                        Spacer(Modifier.width(8.dp))
                                        Text(formatINR(mtx.amount), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (state.filteredTransactions.isEmpty()) {
            item {
                Card(shape = RoundedCornerShape(16.dp)) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "No transactions yet. Import your Cashew .sql backup in one tap, or tap + to add an entry.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(onClick = onImportCashewSql, modifier = Modifier.fillMaxWidth()) {
                            Text("Import Cashew .sql Backup")
                        }
                    }
                }
            }
        } else {
            val shown = state.filteredTransactions.filter { tx ->
                quickSearch.isBlank() ||
                    tx.title.contains(quickSearch, true) ||
                    tx.note.contains(quickSearch, true) ||
                    state.categoryDisplayName(tx.categoryId).contains(quickSearch, true)
            }.take(30)
            items(shown, key = { it.id }) { tx ->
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

@Composable
private fun WalletChip(name: String, balance: Double, color: Color, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) color else MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.clickable { onClick() }
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(name, style = MaterialTheme.typography.labelMedium, color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
            Text(formatINR(balance), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun SummaryCard(title: String, amount: String, accent: Color, modifier: Modifier = Modifier) {
    Card(modifier = modifier, shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
            Spacer(Modifier.height(4.dp))
            Text(amount, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = accent)
        }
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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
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
                Text(tx.title, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(
                    "$categoryLabel • ${formatShortDate(tx.dateMillis)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                    maxLines = 1
                )
                if (tx.note.isNotBlank()) {
                    Text(tx.note, style = MaterialTheme.typography.labelSmall, maxLines = 1, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    "${if (tx.type == TxType.TRANSFER) "⇄ " else if (isPositive) "+" else "-"}${formatINR(tx.amount)}",
                    fontWeight = FontWeight.Bold,
                    color = amtColor
                )
                IconButton(onClick = onDelete, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}
