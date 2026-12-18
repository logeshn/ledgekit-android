package com.ledgekit.app.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
    isPaid: Boolean,
    onIsPaidChange: (Boolean) -> Unit,
    isRecurring: Boolean,
    onIsRecurringChange: (Boolean) -> Unit,
    recurringDaysText: String,
    onRecurringDaysChange: (String) -> Unit,
    txType: String,
    onTxTypeChange: (String) -> Unit,
    amtVal: Double,
    activeCurrencySymbol: String,
    pillAccent: Color,
    availableTags: List<String> = emptyList()
) {
    val sheetCs = LedgeKitDesign.colors
    val primary = MaterialTheme.colorScheme.primary
    val excludedFromBudget = BudgetEnhancementsStore.isExcludedFromBudget(note)
    val activeTags = TransactionTagEngine.extractTags(note).toSet()

    // Notes & Receipt Card
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = sheetCs.surfacePrimary,
        border = BorderStroke(1.dp, sheetCs.borderPrimary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            if (!isOnlineOrder) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Notes & receipt",
                        color = sheetCs.textTertiary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (attachedReceipts.isNotEmpty()) {
                            val targetReceipt = attachedReceipts.last()
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = sheetCs.surfaceSecondary,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { onViewReceiptClick(targetReceipt) }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Image,
                                        contentDescription = "View receipt",
                                        tint = sheetCs.textPrimary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text("Receipt", color = sheetCs.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = primary.copy(alpha = 0.12f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(onClick = onScanReceiptClick)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ReceiptLong,
                                    contentDescription = "Scan bill",
                                    tint = primary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (isScanningReceipt) "Scanning..." else "Scan bill",
                                    color = primary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // Smart parsed Swiggy / Zomato / Zepto order summary badge when pipe-delimited
                val pipeParts = note.trim().takeIf { it.contains("|") }
                    ?.split("|")
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    .orEmpty()
                if (pipeParts.size >= 2) {
                    val platformBadge = pipeParts[0]
                    val merchantName = pipeParts[1].takeUnless { it.startsWith("Items:", ignoreCase = true) }
                    if (merchantName != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFFF97316).copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = platformBadge,
                                    color = Color(0xFFEA580C),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = merchantName,
                                color = sheetCs.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = onNoteChange,
                    placeholder = { Text("Add notes, items, or #tags...", color = sheetCs.textTertiary) },
                    minLines = 2,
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

                HorizontalDivider(color = sheetCs.borderPrimary, thickness = 0.8.dp)

                val pillTags = (availableTags + listOf("work", "kulfi", "personal"))
                    .filterNot { it == BudgetEnhancementsStore.NO_BUDGET_TAG }
                    .distinct()
                    .take(12)
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item(key = "toggle_nobudget") {
                        FilterChip(
                            selected = excludedFromBudget,
                            onClick = { onNoteChange(BudgetEnhancementsStore.toggleBudgetExcluded(note)) },
                            label = {
                                Text(
                                    if (excludedFromBudget) "Excluded" else "Exclude budget",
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
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Online Order Template",
                            color = sheetCs.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Raw note",
                            color = primary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onToggleOnlineOrder() }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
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
        }
    }

    // Collapsible More Options Drawer (replaces bulky chip rows on the main screen)
    val statusSummary = when {
        isRecurring -> "Subscription"
        !isPaid -> "Upcoming"
        else -> "Paid"
    }
    val loanSummary = when (txType) {
        TxType.BORROWED -> "Borrowed"
        TxType.LENT -> "Lent"
        else -> "No loan"
    }
    val budgetSummary = if (excludedFromBudget) "Excluded" else "In budget"
    val people = (splitCount.toIntOrNull() ?: 1).coerceAtLeast(1)
    val splitSuffix = if (people > 1) " · Split $people ways" else ""
    val summaryText = "$statusSummary · $loanSummary · $budgetSummary$splitSuffix"

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = sheetCs.surfacePrimary,
        border = BorderStroke(1.dp, sheetCs.borderPrimary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleMoreOptions() }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "More options",
                        color = sheetCs.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = summaryText,
                        color = sheetCs.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                Icon(
                    imageVector = if (showMoreOptions) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = "Toggle more options",
                    tint = sheetCs.textSecondary
                )
            }

            if (showMoreOptions) {
                HorizontalDivider(color = sheetCs.borderPrimary, thickness = 0.8.dp)
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Status row
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Payment status", color = sheetCs.textTertiary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                CashewPillChip(
                                    label = "Paid",
                                    selected = isPaid && !isRecurring,
                                    onClick = { onIsPaidChange(true); onIsRecurringChange(false) }
                                )
                            }
                            item {
                                CashewPillChip(
                                    label = "Upcoming",
                                    selected = !isPaid,
                                    onClick = { onIsPaidChange(false); onIsRecurringChange(false) }
                                )
                            }
                            item {
                                CashewPillChip(
                                    label = "Subscription",
                                    selected = isRecurring,
                                    onClick = { onIsRecurringChange(true); onIsPaidChange(true) }
                                )
                            }
                        }
                    }

                    // Loan row (hidden for Transfer)
                    if (txType != TxType.TRANSFER) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Loan", color = sheetCs.textTertiary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    CashewPillChip(
                                        label = "No loan",
                                        selected = txType == TxType.EXPENSE || txType == TxType.INCOME,
                                        onClick = {
                                            if (txType == TxType.BORROWED || txType == TxType.LENT) {
                                                onTxTypeChange(TxType.EXPENSE)
                                            }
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

                    // Split & Repeat Days
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = splitCount,
                            onValueChange = { onSplitCountChange(it.filter { ch -> ch.isDigit() }) },
                            label = { Text("Split ways") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        if (isRecurring) {
                            OutlinedTextField(
                                value = recurringDaysText,
                                onValueChange = { onRecurringDaysChange(it.filter { ch -> ch.isDigit() }) },
                                label = { Text("Repeat days") },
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

                    // Online Order Template toggle
                    HorizontalDivider(color = sheetCs.borderPrimary, thickness = 0.8.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleOnlineOrder() }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ReceiptLong,
                                contentDescription = null,
                                tint = sheetCs.textPrimary,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                if (isOnlineOrder) "Online Order Template (Active)" else "Use Online Order Template",
                                color = sheetCs.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Icon(
                            if (isOnlineOrder) Icons.Default.Check else Icons.Default.Add,
                            contentDescription = null,
                            tint = if (isOnlineOrder) Color(0xFF10B981) else sheetCs.textSecondary
                        )
                    }
                }
            }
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
internal fun AddTransactionTransferDestinationRow(
    wallets: List<WalletEntity>,
    fromWalletId: Long,
    toWalletId: Long,
    onToWalletChange: (Long) -> Unit,
    transferInvalid: Boolean
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "To Account",
                color = cs.textTertiary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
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
                    color = Color(0xFFE11D48),
                    fontSize = 12.sp
                )
            }
        }
    }
}
