package com.ledgekit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.CategoryEmojiHelper
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import com.ledgekit.app.data.TransactionTagEngine
import com.ledgekit.app.data.TxType
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.components.formatShortDate
import com.ledgekit.app.ui.components.CategoryIconBadge
import com.ledgekit.app.ui.components.d3SpringPress
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DayGroupedTransactionRow(
    tx: TransactionEntity,
    emoji: String,
    iconKey: String? = null,
    pillLabel: String,
    currencySymbol: String,
    isMuted: Boolean = false,
    isSelected: Boolean = false,
    inUnifiedCard: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val palette = homePalette(LedgeKitDesign.colors.isDark)
    val isExpense = tx.type == TxType.EXPENSE || tx.type == TxType.LENT
    val baseAmountColor = if (isExpense) palette.er else palette.ok
    val amountColor = if (isMuted) baseAmountColor.copy(alpha = 0.65f) else baseAmountColor
    val amountBg = if (isExpense) palette.erBg else palette.okBg
    val prefix = if (isExpense) "-" else "+"

    val clickModifier = if (onLongClick != null) {
        Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
    } else {
        Modifier.d3SpringPress(pressedScale = 0.985f, onClick = onClick)
    }

    val rowContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (inUnifiedCard) clickModifier else Modifier)
                .background(if (inUnifiedCard && isSelected) palette.acs.copy(alpha = 0.45f) else Color.Transparent)
                .padding(
                    horizontal = if (inUnifiedCard) 0.dp else 14.dp,
                    vertical = 12.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) palette.ac else Color.Transparent,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isSelected) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = "Selected",
                            tint = CoreColors.Grayscale00,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        CategoryIconBadge(
                            iconKey = iconKey,
                            fallbackEmoji = emoji,
                            categoryName = pillLabel,
                            isIncome = tx.type == TxType.INCOME,
                            size = 40.dp,
                            emojiFontSize = LedgeKitTextStyles.Title2.fontSize
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = tx.title.ifBlank { pillLabel },
                    color = if (isMuted) palette.txSecondary else palette.txPrimary,
                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val txTags = TransactionTagEngine.extractTags(tx.note)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = palette.acs
                    ) {
                        Text(
                            text = pillLabel,
                            color = palette.act,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    txTags.take(2).forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = palette.s2
                        ) {
                            Text(
                                text = "#$tag",
                                color = palette.txSecondary,
                                fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = amountBg
            ) {
                Text(
                    text = "$prefix${formatINR(tx.amount, currencySymbol)}",
                    color = amountColor,
                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }

    if (inUnifiedCard) {
        rowContent()
    } else {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (isSelected) palette.acs.copy(alpha = 0.45f) else palette.s1,
            border = BorderStroke(
                if (isSelected) 1.5.dp else 1.dp,
                if (isSelected) palette.ac else palette.bd
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 3.dp)
                .clip(RoundedCornerShape(16.dp))
                .then(clickModifier)
        ) {
            rowContent()
        }
    }
}

@Composable
fun TransactionRow(
    tx: TransactionEntity,
    categoryLabel: String,
    categoryColor: Color,
    onEdit: () -> Unit = {},
    onDelete: () -> Unit = {},
    currencySymbol: String = "₹",
    iconKey: String? = null,
    categoryName: String? = null,
    parentName: String? = null,
    isIncome: Boolean = false,
    showDeleteButton: Boolean = false
) {
    val cs = LedgeKitDesign.colors
    val isPositive = tx.type == TxType.INCOME || tx.type == TxType.BORROWED
    val amtColor = when (tx.type) {
        TxType.INCOME -> CoreColors.Green500
        TxType.EXPENSE -> CoreColors.Red500
        TxType.TRANSFER -> CoreColors.Primary500
        else -> CoreColors.Yellow500
    }
    val prefix = if (tx.type == TxType.TRANSFER) "⇄ " else if (isPositive) "+" else "-"

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onEdit() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(categoryColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                CategoryIconBadge(
                    iconKey = iconKey,
                    fallbackEmoji = categoryLabel.take(2),
                    size = 34.dp,
                    emojiFontSize = LedgeKitTextStyles.Body3.fontSize,
                    categoryName = categoryName ?: categoryLabel,
                    parentName = parentName,
                    isIncome = isIncome || isPositive
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = tx.title,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.textPrimary,
                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$categoryLabel • ${formatShortDate(tx.dateMillis)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (tx.note.isNotBlank()) {
                    Text(
                        text = tx.note,
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(horizontalAlignment = Alignment.End) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = cs.surfaceSecondary
                ) {
                    Text(
                        text = "$prefix${formatINR(tx.amount, currencySymbol)}",
                        color = amtColor,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
                if (showDeleteButton) {
                    TextButton(
                        onClick = onDelete,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        modifier = Modifier.height(24.dp),
                        colors = ledgeKitTextButtonColors(),
                        shape = LedgeKitButtonShape
                    ) {
                        Text("Delete", fontSize = LedgeKitTextStyles.Micro.fontSize, color = cs.textSecondary)
                    }
                }
            }
        }
    }
}

@Composable
internal fun HomeCategoryFilterRow(
    categories: List<CategoryEntity>,
    selectedCategoryId: Long?,
    onSelectCategory: (Long?) -> Unit
) {
    val palette = homePalette(LedgeKitDesign.colors.isDark)
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item(key = "cat_all") {
            val isAll = selectedCategoryId == null
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (isAll) palette.acs else palette.s1,
                border = BorderStroke(1.dp, if (isAll) palette.ac else palette.bd),
                modifier = Modifier
                    .height(36.dp)
                    .clickable { onSelectCategory(null) }
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 14.dp)
                ) {
                    Text(
                        text = "All",
                        color = if (isAll) palette.act else palette.txPrimary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        items(categories, key = { it.id }) { cat ->
            val isSelected = selectedCategoryId == cat.id
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (isSelected) palette.acs else palette.s1,
                border = BorderStroke(1.dp, if (isSelected) palette.ac else palette.bd),
                modifier = Modifier
                    .height(36.dp)
                    .clickable { onSelectCategory(if (isSelected) null else cat.id) }
            ) {
                Row(
                    modifier = Modifier.padding(start = 6.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    CategoryIconBadge(
                        iconKey = cat.iconKey,
                        fallbackEmoji = CategoryEmojiHelper.emojiFor(cat),
                        categoryName = cat.name,
                        isIncome = cat.isIncome,
                        size = 24.dp,
                        emojiFontSize = LedgeKitTextStyles.Body6.fontSize
                    )
                    Text(
                        text = cat.name,
                        color = if (isSelected) palette.act else palette.txPrimary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
