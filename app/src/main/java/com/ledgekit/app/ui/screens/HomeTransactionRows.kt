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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TransactionTagEngine
import com.ledgekit.app.data.TxType
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.components.formatShortDate
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.components.CategoryIconBadge
import com.ledgekit.app.ui.components.d3SpringPress
import com.ledgekit.app.ui.theme.D3Colors
import com.ledgekit.app.ui.theme.LedgeKitDesign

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
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    val isExpense = tx.type == TxType.EXPENSE || tx.type == TxType.LENT
    val isTransferOrDebt = tx.type == TxType.TRANSFER || tx.type == TxType.LENT || tx.type == TxType.BORROWED
    val baseAmountColor = if (isExpense) Color(0xFFEF4444) else Color(0xFF16A34A)
    val amountColor = if (isMuted) baseAmountColor.copy(alpha = 0.55f) else baseAmountColor
    val prefix = if (isExpense) "-" else "+"
    val leftAccent = when {
        isTransferOrDebt -> Color(0xFFF59E0B)
        isExpense -> TactileVelocityTokens.royalBlueCta
        else -> Color(0xFF16A34A)
    }
    val tagBg = when {
        isTransferOrDebt -> TactileVelocityTokens.pastelAmberBg()
        isExpense -> TactileVelocityTokens.pastelBlueBg()
        else -> TactileVelocityTokens.pastelGreenBg()
    }
    val tagFg = when {
        isTransferOrDebt -> TactileVelocityTokens.pastelAmberText()
        isExpense -> TactileVelocityTokens.pastelBlueText()
        else -> TactileVelocityTokens.pastelGreenText()
    }

    val rowModifier = if (onLongClick != null) {
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    } else {
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp)
            .d3SpringPress(pressedScale = 0.985f, onClick = onClick)
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) TactileVelocityTokens.royalBlueCta.copy(alpha = 0.12f) else cs.surfacePrimary,
        border = BorderStroke(
            if (isSelected) 1.5.dp else 1.dp,
            if (isSelected) TactileVelocityTokens.royalBlueCta else cs.borderPrimary
        ),
        modifier = rowModifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Signature 3.5dp vertical left accent bar
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .height(38.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (isMuted) leftAccent.copy(alpha = 0.4f) else leftAccent)
            )

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isSelected) TactileVelocityTokens.royalBlueCta else Color.Transparent,
                modifier = Modifier.size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (isSelected) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = "Selected",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    } else {
                        CategoryIconBadge(
                            iconKey = iconKey,
                            fallbackEmoji = emoji,
                            categoryName = pillLabel,
                            isIncome = tx.type == TxType.INCOME,
                            size = 42.dp,
                            emojiFontSize = 20.sp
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
                    color = if (isMuted) cs.textTertiary else cs.textPrimary,
                    fontSize = 14.sp,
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
                        color = tagBg
                    ) {
                        Text(
                            text = pillLabel,
                            color = tagFg,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    txTags.take(2).forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = cs.surfaceSecondary
                        ) {
                            Text(
                                text = "#$tag",
                                color = cs.textSecondary,
                                fontSize = 9.sp,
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
                color = cs.surfaceSecondary
            ) {
                Text(
                    text = "$prefix${formatINR(tx.amount, currencySymbol)}",
                    color = amountColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
fun TransactionRow(
    tx: TransactionEntity,
    categoryLabel: String,
    categoryColor: Color,
    onEdit: () -> Unit = {},
    onDelete: () -> Unit,
    currencySymbol: String = "₹"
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
        colors = CardDefaults.cardColors(containerColor = D3Colors.DarkBgCard),
        border = BorderStroke(1.dp, D3Colors.DarkBorderSubtle),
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
                Text(tx.title, fontWeight = FontWeight.SemiBold, color = D3Colors.DarkTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "$categoryLabel • ${formatShortDate(tx.dateMillis)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = LedgeKitDesign.colors.textSecondary,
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
                    "${if (tx.type == TxType.TRANSFER) "⇄ " else if (isPositive) "+" else "-"}${formatINR(tx.amount, currencySymbol)}",
                    fontWeight = FontWeight.Bold,
                    color = amtColor
                )
                TextButton(
                    onClick = onDelete,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    modifier = Modifier.height(24.dp)
                ) {
                    Text("Delete", fontSize = 11.sp, color = LedgeKitDesign.colors.textSecondary)
                }
            }
        }
    }
}
