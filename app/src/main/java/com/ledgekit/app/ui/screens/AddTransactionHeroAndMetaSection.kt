package com.ledgekit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.components.CategoryIconBadge
import com.ledgekit.app.ui.components.formatDateOnly
import com.ledgekit.app.ui.theme.LedgeKitDesign

@Composable
internal fun AddTransactionTopBar(
    isEditing: Boolean,
    showQuickFlow: Boolean,
    canDelete: Boolean,
    onBack: () -> Unit,
    onQuickFlow: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(onClick = onBack) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = cs.textPrimary
            )
        }
        Text(
            text = if (isEditing) "Edit Transaction" else "Add Transaction",
            color = cs.textPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
        when {
            isEditing && canDelete -> {
                IconButton(onClick = onRequestDelete) {
                    Icon(
                        Icons.Default.DeleteOutline,
                        contentDescription = "Delete transaction",
                        tint = Color(0xFFE11D48)
                    )
                }
            }
            showQuickFlow -> {
                TextButton(onClick = onQuickFlow) {
                    Text(
                        "Quick",
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            else -> Spacer(Modifier.size(48.dp))
        }
    }
}

@Composable
internal fun AddTransactionHeroCard(
    txType: String,
    bannerAmountText: String,
    categorySelected: Boolean,
    selCat: CategoryEntity?,
    selParentName: String?,
    fallbackEmoji: String,
    onTapAmount: () -> Unit,
    onTapCategory: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    val amountSize = when {
        bannerAmountText.length <= 7 -> 40.sp
        bannerAmountText.length <= 10 -> 34.sp
        else -> 28.sp
    }
    val categoryLabel = when {
        txType == TxType.TRANSFER -> "Wallet Transfer"
        categorySelected && selCat != null -> {
            if (selParentName != null) "$selParentName › ${selCat.name}" else selCat.name
        }
        else -> "Select category"
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = bannerAmountText,
                color = cs.textPrimary,
                fontSize = amountSize,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                style = TextStyle(fontFeatureSettings = "tnum"),
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onTapAmount)
                    .padding(horizontal = 12.dp, vertical = 2.dp)
            )
            Text(
                text = "Tap amount to edit",
                color = cs.textTertiary,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 2.dp)
            )

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = cs.surfaceSecondary,
                border = BorderStroke(1.dp, cs.borderPrimary),
                modifier = Modifier
                    .padding(top = 14.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(enabled = txType != TxType.TRANSFER, onClick = onTapCategory)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(start = 8.dp, end = 14.dp, top = 6.dp, bottom = 6.dp)
                ) {
                    if (txType == TxType.TRANSFER) {
                        Text(text = "🔁", fontSize = 20.sp)
                    } else if (categorySelected && selCat != null) {
                        CategoryIconBadge(
                            iconKey = selCat.iconKey,
                            fallbackEmoji = fallbackEmoji,
                            size = 28.dp,
                            emojiFontSize = 18.sp,
                            categoryName = selCat.name,
                            parentName = selParentName,
                            isIncome = selCat.isIncome
                        )
                    } else {
                        Text(text = "🏷️", fontSize = 18.sp)
                    }
                    Text(
                        text = categoryLabel,
                        color = cs.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (txType != TxType.TRANSFER) {
                        Icon(
                            Icons.Default.KeyboardArrowDown,
                            contentDescription = "Pick category",
                            tint = cs.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun AddTransactionMetaGrid(
    txDateMillis: Long,
    activeWalletName: String,
    wallets: List<WalletEntity>,
    fromWalletId: Long,
    showWalletPicker: Boolean,
    onToggleWalletPicker: () -> Unit,
    onSelectWallet: (Long) -> Unit,
    onOpenDatePicker: () -> Unit,
    onOpenTimePicker: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    val primary = MaterialTheme.colorScheme.primary
    val dateLabel = formatDateOnly(txDateMillis)
    val timeLabel = "${DateTimeFormatters.formatHour12(txDateMillis)}:${DateTimeFormatters.formatMinutePadded(txDateMillis)} ${DateTimeFormatters.formatAmPm(txDateMillis)}"

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Date & Time Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = cs.surfacePrimary,
                border = BorderStroke(1.dp, cs.borderPrimary),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onOpenDatePicker)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(primary.copy(alpha = 0.12f))
                    ) {
                        Icon(
                            Icons.Default.CalendarMonth,
                            contentDescription = "Pick Date",
                            tint = primary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Date & time", color = cs.textTertiary, fontSize = 11.sp)
                        Text(
                            text = dateLabel,
                            color = cs.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onOpenTimePicker)
                        ) {
                            Icon(
                                Icons.Default.Schedule,
                                contentDescription = "Pick Time",
                                tint = primary,
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = timeLabel,
                                color = primary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                }
            }

            // Account / Wallet Card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = cs.surfacePrimary,
                border = BorderStroke(
                    1.dp,
                    if (showWalletPicker) primary else cs.borderPrimary
                ),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onToggleWalletPicker)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(cs.surfaceSecondary)
                    ) {
                        Icon(
                            Icons.Default.AccountBalanceWallet,
                            contentDescription = "Account",
                            tint = cs.textPrimary,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Account", color = cs.textTertiary, fontSize = 11.sp)
                        Text(
                            text = activeWalletName,
                            color = cs.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (wallets.size > 1) "Tap to switch" else "Primary wallet",
                            color = cs.textTertiary,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
            }
        }

        if (showWalletPicker && wallets.size > 1) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(wallets, key = { "fw_${it.id}" }) { w ->
                    CashewPillChip(
                        label = w.name,
                        selected = fromWalletId == w.id,
                        onClick = { onSelectWallet(w.id) }
                    )
                }
            }
        }
    }
}

@Composable
internal fun AddTransactionTitleCard(
    title: String,
    onTitleChange: (String) -> Unit,
    suggestions: List<Pair<String, Long>>,
    onPickSuggestion: (String, Long) -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(
                text = "Title",
                color = cs.textTertiary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
            OutlinedTextField(
                value = title,
                onValueChange = onTitleChange,
                placeholder = { Text("Add a title...", color = cs.textTertiary) },
                singleLine = true,
                textStyle = TextStyle(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.textPrimary
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = cs.textPrimary,
                    unfocusedTextColor = cs.textPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )
            if (suggestions.isNotEmpty()) {
                HorizontalDivider(color = cs.borderPrimary, thickness = 0.8.dp)
                LazyRow(
                    modifier = Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item(key = "sug_lbl") {
                        Text("Recent:", color = cs.textTertiary, fontSize = 11.sp)
                    }
                    items(suggestions, key = { "ff_${it.first}" }) { (sugTitle, sugCatId) ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = cs.surfaceSecondary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable { onPickSuggestion(sugTitle, sugCatId) }
                        ) {
                            Text(
                                text = sugTitle,
                                color = cs.textPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
