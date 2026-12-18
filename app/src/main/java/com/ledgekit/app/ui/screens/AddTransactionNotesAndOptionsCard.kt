package com.ledgekit.app.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.BudgetEnhancementsStore
import com.ledgekit.app.data.ReceiptAttachmentStore
import com.ledgekit.app.data.TransactionTagEngine
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.theme.LedgeKitDesign

@Composable
internal fun AddTransactionNotesAndOptionsCard(
    isOnlineOrder: Boolean,
    onToggleOnlineOrder: () -> Unit,
    note: String,
    onNoteChange: (String) -> Unit,
    isScanningReceipt: Boolean,
    onScanReceiptClick: () -> Unit,
    attachedReceipts: List<String>,
    onViewReceiptClick: (String) -> Unit,
    orderPlatform: String,
    onOrderPlatformChange: (String) -> Unit,
    orderMerchant: String,
    onOrderMerchantChange: (String) -> Unit,
    orderLocation: String,
    onOrderLocationChange: (String) -> Unit,
    orderItems: String,
    onOrderItemsChange: (String) -> Unit,
    showMoreOptions: Boolean,
    onToggleMoreOptions: () -> Unit,
    splitCount: String,
    onSplitCountChange: (String) -> Unit,
    isRecurring: Boolean,
    recurringDaysText: String,
    onRecurringDaysChange: (String) -> Unit,
    txType: String,
    amtVal: Double,
    activeCurrencySymbol: String,
    fieldDark: Color,
    pillAccent: Color,
    availableTags: List<String> = emptyList()
) {
    val sheetCs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = fieldDark,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            if (!isOnlineOrder) {
                OutlinedTextField(
                    value = note,
                    onValueChange = onNoteChange,
                    placeholder = { Text("Notes", color = LedgeKitDesign.colors.textSecondary) },
                    minLines = 2,
                    trailingIcon = {
                        Icon(Icons.Default.Description, contentDescription = null, tint = LedgeKitDesign.colors.textPrimary)
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedTextColor = sheetCs.textPrimary,
                        unfocusedTextColor = sheetCs.textPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AssistChip(
                        onClick = onScanReceiptClick,
                        label = {
                            Text(
                                if (isScanningReceipt) "Scanning bill..." else "Scan Bill / Receipt",
                                fontSize = 11.sp
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.AutoMirrored.Filled.ReceiptLong,
                                contentDescription = "Scan bill receipt",
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    )
                    if (attachedReceipts.isNotEmpty()) {
                        val targetReceipt = attachedReceipts.last()
                        AssistChip(
                            onClick = { onViewReceiptClick(targetReceipt) },
                            label = { Text("View Receipt", fontSize = 11.sp) },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Image,
                                    contentDescription = "View attached receipt",
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        )
                    }
                }
                val activeTags = TransactionTagEngine.extractTags(note).toSet()
                val excludedFromBudget = BudgetEnhancementsStore.isExcludedFromBudget(note)
                val pillTags = (availableTags + listOf("work", "kulfi", "personal"))
                    .filterNot { it == BudgetEnhancementsStore.NO_BUDGET_TAG }
                    .distinct()
                    .take(12)
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item(key = "toggle_nobudget") {
                        FilterChip(
                            selected = excludedFromBudget,
                            onClick = { onNoteChange(BudgetEnhancementsStore.toggleBudgetExcluded(note)) },
                            label = {
                                Text(
                                    if (excludedFromBudget) "Excluded (#nobudget)" else "Exclude Budget",
                                    fontSize = 11.sp
                                )
                            }
                        )
                    }
                    items(pillTags, key = { "tx_pill_$it" }) { tag ->
                        val isSelected = tag in activeTags
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                val updated = if (isSelected) {
                                    TransactionTagEngine.removeTag(note, tag)
                                } else {
                                    TransactionTagEngine.appendTag(note, tag)
                                }
                                onNoteChange(updated)
                            },
                            label = { Text("#$tag", fontSize = 11.sp) }
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("Swiggy", "Zomato", "Zepto", "Blinkit", "Instamart")) { p ->
                            CashewPillChip(
                                label = p,
                                selected = orderPlatform == p,
                                onClick = { onOrderPlatformChange(p) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = orderMerchant,
                            onValueChange = onOrderMerchantChange,
                            label = { Text("Store") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = orderLocation,
                            onValueChange = onOrderLocationChange,
                            label = { Text("City") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = orderItems,
                        onValueChange = onOrderItemsChange,
                        label = { Text("Items (e.g. Chicken Biryani x1)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            HorizontalDivider(color = sheetCs.borderPrimary, thickness = 0.8.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleOnlineOrder() }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ReceiptLong,
                        contentDescription = null,
                        tint = LedgeKitDesign.colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        if (isOnlineOrder) "Online Order Template (Active)" else "Online Order Template",
                        color = sheetCs.textPrimary,
                        fontSize = 14.sp
                    )
                }
                Icon(
                    if (isOnlineOrder) Icons.Default.Check else Icons.Default.Add,
                    contentDescription = null,
                    tint = if (isOnlineOrder) Color(0xFF10B981) else LedgeKitDesign.colors.textPrimary
                )
            }
        }
    }

    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = sheetCs.surfaceSecondary,
            modifier = Modifier.clickable { onToggleMoreOptions() }
        ) {
            Text(
                if (showMoreOptions) "Hide More Options" else "More Options",
                color = LedgeKitDesign.colors.textSecondary,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
            )
        }
    }

    if (showMoreOptions) {
        val people = (splitCount.toIntOrNull() ?: 1).coerceAtLeast(1)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = splitCount,
                onValueChange = { onSplitCountChange(it.filter { ch -> ch.isDigit() }) },
                label = { Text("Split Ways") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            if (isRecurring) {
                OutlinedTextField(
                    value = recurringDaysText,
                    onValueChange = { onRecurringDaysChange(it.filter { ch -> ch.isDigit() }) },
                    label = { Text("Repeat Days") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        if (txType == TxType.EXPENSE && people > 1 && amtVal > 0.0) {
            Text(
                "Your 1/$people share: ${formatINR(amtVal / people, activeCurrencySymbol)} (1 entry created)",
                color = pillAccent,
                fontSize = 12.sp
            )
        }
    }
}

internal fun decodeReceiptPreviewBitmap(context: Context, receiptName: String): Bitmap? {
    val bytes = ReceiptAttachmentStore.readReceiptBytes(context, receiptName) ?: return null
    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
    var sample = 1
    val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
    while (maxDim / sample > 2048) {
        sample *= 2
    }
    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
}

@Composable
internal fun AddTransactionTransferOrLoanRow(
    txType: String,
    onTxTypeChange: (String) -> Unit,
    wallets: List<WalletEntity>,
    fromWalletId: Long,
    toWalletId: Long,
    onToWalletChange: (Long) -> Unit,
    transferInvalid: Boolean
) {
    if (txType == TxType.TRANSFER) {
        Text(
            "To Account",
            color = LedgeKitDesign.colors.textSecondary,
            fontSize = 12.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(wallets.filter { it.id != fromWalletId }, key = { "tw_${it.id}" }) { w ->
                CashewPillChip(
                    label = w.name,
                    selected = toWalletId == w.id,
                    onClick = { onToWalletChange(w.id) }
                )
            }
        }
        if (transferInvalid) {
            Text(
                "Select two different accounts for a transfer.",
                color = Color(0xFFFF6B6B),
                fontSize = 12.sp
            )
        }
    } else {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                CashewPillChip(
                    label = "No loan",
                    selected = txType == TxType.EXPENSE || txType == TxType.INCOME,
                    onClick = {
                        if (txType == TxType.BORROWED || txType == TxType.LENT) onTxTypeChange(TxType.EXPENSE)
                    }
                )
            }
            item {
                CashewPillChip(
                    label = "Borrowed",
                    selected = txType == TxType.BORROWED,
                    onClick = { onTxTypeChange(TxType.BORROWED) }
                )
            }
            item {
                CashewPillChip(
                    label = "Lent",
                    selected = txType == TxType.LENT,
                    onClick = { onTxTypeChange(TxType.LENT) }
                )
            }
        }
    }
}
