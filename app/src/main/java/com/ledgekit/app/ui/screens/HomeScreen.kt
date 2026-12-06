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
import androidx.compose.material.icons.filled.FileUpload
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
import com.ledgekit.app.data.CategoryEmojiHelper
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.ui.components.*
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
    val walletMap = remember(state.wallets) { state.wallets.associateBy { it.id } }

    val displayedTx = remember(state.filteredTransactions, quickSearch) {
        val q = quickSearch.trim().lowercase()
        if (q.isEmpty()) state.filteredTransactions.take(25)
        else state.filteredTransactions.filter {
            it.title.lowercase().contains(q) ||
                it.note.lowercase().contains(q) ||
                state.categoryDisplayName(it.categoryId).lowercase().contains(q)
        }.take(40)
    }

    val upcomingUnpaid = remember(state.filteredTransactions) {
        state.filteredTransactions.filter { !it.isPaid }
    }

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

        // Wallet Switcher Strip
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = state.selectedWalletId == null,
                        onClick = { onSelectWallet(null) },
                        label = { Text("All Wallets") }
                    )
                }
                items(state.wallets) { w ->
                    FilterChip(
                        selected = state.selectedWalletId == w.id,
                        onClick = { onSelectWallet(w.id) },
                        label = { Text("${w.name} (${formatCompactINR(state.walletBalance(w))})") }
                    )
                }
            }
        }

        // Monthly Income & Expense Summary
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Monthly Income", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        Text(formatINR(state.monthIncome), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color(0xFF10B981))
                    }
                }
                Card(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Monthly Expense", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        Text(formatINR(state.monthExpense), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = Color(0xFFEF4444))
                    }
                }
            }
        }

        // One-Tap Cashew .sql Migration Banner (shown if fewer than 20 transactions exist)
        if (state.transactions.size < 20) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Default.FileUpload, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Import Existing Cashew Data", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text("Load your .sql backup file in one tap.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                        Button(onClick = onImportCashewSql) {
                            Text("Import .sql")
                        }
                    }
                }
            }
        }

        // Upcoming / Unpaid Transactions
        if (upcomingUnpaid.isNotEmpty()) {
            item {
                Text("Upcoming / Unpaid (${upcomingUnpaid.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            items(upcomingUnpaid, key = { "unpaid_${it.id}" }) { tx ->
                Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tx.title, fontWeight = FontWeight.SemiBold)
                            Text("${state.categoryDisplayName(tx.categoryId)} · ${formatShortDate(tx.dateMillis)}", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { onMarkPaid(tx) }) {
                            Text("Mark Paid")
                        }
                        Text(formatINR(tx.amount), fontWeight = FontWeight.Bold, color = Color(0xFFF59E0B))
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

        items(displayedTx, key = { it.id }) { tx ->
            val txCat = state.categories.firstOrNull { it.id == tx.categoryId }
            val txEmoji = if (tx.type == TxType.TRANSFER) "🔄" else (txCat?.emoji?.takeIf { it.isNotBlank() } ?: "🏷️")
            TransactionRow(
                tx = tx,
                categoryLabel = if (tx.type == TxType.TRANSFER) {
                    "$txEmoji ${walletMap[tx.walletId]?.name ?: "Wallet"} → ${walletMap[tx.toWalletId]?.name ?: "Wallet"}"
                } else state.categoryDisplayName(tx.categoryId),
                categoryColor = Color(txCat?.colorHex ?: 0xFF3B82F6),
                onEdit = { onEditTx(tx) },
                onDelete = { onDeleteTx(tx) }
            )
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
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier.size(12.dp).clip(CircleShape).background(categoryColor)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(tx.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (tx.note.isNotBlank()) {
                    Text(tx.note, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("$categoryLabel · ${formatShortDate(tx.dateMillis)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                text = (if (isPositive) "+" else if (tx.type == TxType.TRANSFER) "" else "-") + formatINR(tx.amount),
                fontWeight = FontWeight.Bold,
                color = amtColor
            )
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
