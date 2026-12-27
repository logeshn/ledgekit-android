package com.ledgekit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.viewmodel.FinanceUiState
import kotlin.math.abs
import com.ledgekit.app.ui.components.ledgeKitCheckboxColors

@Composable
internal fun CalendarSummaryPillBar(
    periodExpense: Double,
    periodIncome: Double,
    periodNet: Double,
    activeCurrencySymbol: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = LedgeKitDesign.colors.surfacePrimary,
        border = BorderStroke(0.8.dp, LedgeKitDesign.colors.borderPrimary),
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
                Text("▾ ", color = CoreColors.Red500, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                Text(
                    text = formatINR(periodExpense, activeCurrencySymbol),
                    color = LedgeKitDesign.colors.textError,
                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(Modifier.width(1.dp).height(16.dp).background(LedgeKitDesign.colors.borderPrimary))
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("▴ ", color = CoreColors.Green500, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                Text(
                    text = formatINR(periodIncome, activeCurrencySymbol),
                    color = LedgeKitDesign.colors.textSuccess,
                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(Modifier.width(1.dp).height(16.dp).background(LedgeKitDesign.colors.borderPrimary))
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
                    periodNet > 0.0 -> LedgeKitDesign.colors.textSuccess
                    periodNet < 0.0 -> LedgeKitDesign.colors.textError
                    else -> LedgeKitDesign.colors.textSecondary
                }
                Text(
                    text = "$netPrefix${formatINR(abs(periodNet), activeCurrencySymbol)}",
                    color = netColor,
                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
internal fun LazyListScope.calendarDateGroupedTransactions(
    groupedByDay: List<DayTxGroup>,
    rangeModeLabel: String,
    activeCurrencySymbol: String,
    state: FinanceUiState,
    walletMap: Map<Long, WalletEntity>,
    selectionMode: Boolean,
    selectedTxIds: Set<Long>,
    onToggleSelectTx: (Long, Boolean) -> Unit,
    onEditTx: (TransactionEntity) -> Unit,
    onDeleteWithUndo: (TransactionEntity) -> Unit
) {
    if (groupedByDay.isEmpty()) {
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = LedgeKitDesign.colors.surfacePrimary,
                border = BorderStroke(0.7.dp, LedgeKitDesign.colors.borderPrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "No transactions here",
                        color = LedgeKitDesign.colors.textPrimary,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Swipe the ${rangeModeLabel.lowercase()} strip above or tap + to add one.",
                        color = LedgeKitDesign.colors.textSecondary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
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
                        .padding(top = 8.dp, bottom = 2.dp, start = 18.dp, end = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = group.headerTitle,
                        color = LedgeKitDesign.colors.textSecondary,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    val daySign = when {
                        group.netTotal > 0.0 -> "+"
                        group.netTotal < 0.0 -> "-"
                        else -> ""
                    }
                    val dayColor = when {
                        group.netTotal > 0.0 -> CoreColors.Green400
                        group.netTotal < 0.0 -> CoreColors.Grayscale400
                        else -> CoreColors.Grayscale500
                    }
                    Text(
                        text = "$daySign${formatINR(abs(group.netTotal), activeCurrencySymbol)}",
                        color = dayColor,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            items(group.txs, key = { it.id }) { tx ->
                val catObj = state.categories.firstOrNull { it.id == tx.categoryId }
                val parentObj = catObj?.parentCategoryId?.let { pid -> state.categories.firstOrNull { it.id == pid } }
                val catLabel = if (tx.type == TxType.TRANSFER) {
                    "${walletMap[tx.walletId]?.name ?: "Wallet"} → ${walletMap[tx.toWalletId]?.name ?: "Wallet"}"
                } else if (parentObj != null) {
                    "${parentObj.name} › ${catObj.name}"
                } else {
                    catObj?.name ?: "Other"
                }
                val catColor = Color(catObj?.colorHex ?: 0xFF3B82F6)

                Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    if (selectionMode) {
                        val isSel = tx.id in selectedTxIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleSelectTx(tx.id, !isSel) },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isSel,
                                onCheckedChange = { checked -> onToggleSelectTx(tx.id, checked) },
                                colors = ledgeKitCheckboxColors()
                            )
                            Box(modifier = Modifier.weight(1f)) {
                                TransactionRow(
                                    tx = tx,
                                    categoryLabel = catLabel,
                                    categoryColor = catColor,
                                    onEdit = { onToggleSelectTx(tx.id, !isSel) },
                                    onDelete = { onDeleteWithUndo(tx) },
                                    iconKey = catObj?.iconKey,
                                    categoryName = catObj?.name,
                                    parentName = parentObj?.name,
                                    isIncome = tx.type == TxType.INCOME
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
                                        onDeleteWithUndo(tx)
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
                                    SwipeToDismissBoxValue.StartToEnd -> CoreColors.Primary600.copy(alpha = 0.35f)
                                    SwipeToDismissBoxValue.EndToStart -> CoreColors.Red700.copy(alpha = 0.35f)
                                    else -> Color.Transparent
                                }
                                val align = if (dir == SwipeToDismissBoxValue.StartToEnd) {
                                    Alignment.CenterStart
                                } else {
                                    Alignment.CenterEnd
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(bg)
                                        .padding(horizontal = 18.dp),
                                    contentAlignment = align
                                ) {
                                    if (dir == SwipeToDismissBoxValue.StartToEnd) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Edit,
                                                contentDescription = "Edit",
                                                tint = LedgeKitDesign.colors.textInfo,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text("Edit", color = CoreColors.Grayscale00, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                                        }
                                    } else if (dir == SwipeToDismissBoxValue.EndToStart) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                "Delete",
                                                color = LedgeKitDesign.colors.textError,
                                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = "Delete",
                                                tint = LedgeKitDesign.colors.textError,
                                                modifier = Modifier.size(18.dp)
                                            )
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
                                    onDelete = { onDeleteWithUndo(tx) },
                                    iconKey = catObj?.iconKey,
                                    categoryName = catObj?.name,
                                    parentName = parentObj?.name,
                                    isIncome = tx.type == TxType.INCOME
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}
