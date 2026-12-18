package com.ledgekit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.compose.LazyPagingItems
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.LedgerQueries
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.ui.components.formatDateOnly
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.theme.D3Colors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.viewmodel.FinanceUiState
import kotlin.math.abs

internal fun LazyListScope.homeTransactionFeedItems(
    state: FinanceUiState,
    upcomingList: List<TransactionEntity>,
    groupedByDay: List<Map.Entry<String, List<TransactionEntity>>>,
    usePagedFeed: Boolean,
    pagedItems: LazyPagingItems<TransactionEntity>?,
    endOfTodayMillis: Long,
    sortNewestFirst: Boolean,
    onToggleSort: () -> Unit,
    onEditTx: (TransactionEntity) -> Unit,
    onImportCashewSql: () -> Unit,
    selectedTxIds: Set<Long> = emptySet(),
    onToggleSelectTx: (Long) -> Unit = {}
) {
    if (upcomingList.isNotEmpty()) {
        val upcomingNet = Money.fromPaise(LedgerQueries.upcomingNetPaise(upcomingList))
        val upcomingNetFmt = if (upcomingNet < 0) {
            "-${formatINR(abs(upcomingNet), state.totalBalanceCurrencySymbol)}"
        } else {
            formatINR(upcomingNet, state.totalBalanceCurrencySymbol)
        }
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
                    color = LedgeKitDesign.colors.textSecondary,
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
                iconKey = cat?.iconKey,
                pillLabel = "$pillName • ${formatDateOnly(tx.dateMillis)}",
                currencySymbol = sym,
                isMuted = true,
                isSelected = tx.id in selectedTxIds,
                onLongClick = { onToggleSelectTx(tx.id) },
                onClick = {
                    if (selectedTxIds.isNotEmpty()) onToggleSelectTx(tx.id) else onEditTx(tx)
                }
            )
        }
    }

    if (groupedByDay.isNotEmpty()) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Recent Activity",
                    color = LedgeKitDesign.colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = D3Colors.DarkBgCard,
                    border = BorderStroke(0.8.dp, D3Colors.DarkBorderStrong),
                    modifier = Modifier.clickable { onToggleSort() }
                ) {
                    Text(
                        text = if (sortNewestFirst) "Date: Newest ↓" else "Date: Oldest ↑",
                        color = LedgeKitDesign.colors.textInfo,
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
                val netFormatted = if (dayNet < 0) {
                    "-${formatINR(abs(dayNet), state.totalBalanceCurrencySymbol)}"
                } else {
                    formatINR(dayNet, state.totalBalanceCurrencySymbol)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = headerDate,
                        color = LedgeKitDesign.colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = netFormatted,
                        color = LedgeKitDesign.colors.textSecondary,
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
                iconKey = cat?.iconKey,
                pillLabel = pillName,
                currencySymbol = state.wallets.firstOrNull { it.id == tx.walletId }?.currencySymbol ?: "₹",
                isSelected = tx.id in selectedTxIds,
                onLongClick = { onToggleSelectTx(tx.id) },
                onClick = {
                    if (selectedTxIds.isNotEmpty()) onToggleSelectTx(tx.id) else onEditTx(tx)
                }
            )
        }
    } else {
        groupedByDay.forEach { (dayKey, dayTxs) ->
            val sampleMillis = dayTxs.first().dateMillis
            val headerDate = DateTimeFormatters.formatFullDayHeader(sampleMillis)
            val dayNet = Money.fromPaise(LedgerQueries.dayNetPaise(dayTxs))
            val netFormatted = if (dayNet < 0) {
                "-${formatINR(abs(dayNet), state.totalBalanceCurrencySymbol)}"
            } else {
                formatINR(dayNet, state.totalBalanceCurrencySymbol)
            }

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
                        color = LedgeKitDesign.colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = netFormatted,
                        color = LedgeKitDesign.colors.textSecondary,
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
                iconKey = cat?.iconKey,
                    pillLabel = pillName,
                    currencySymbol = state.wallets.firstOrNull { it.id == tx.walletId }?.currencySymbol ?: "₹",
                    isSelected = tx.id in selectedTxIds,
                onLongClick = { onToggleSelectTx(tx.id) },
                onClick = {
                    if (selectedTxIds.isNotEmpty()) onToggleSelectTx(tx.id) else onEditTx(tx)
                }
                )
            }
        }
    }
}
