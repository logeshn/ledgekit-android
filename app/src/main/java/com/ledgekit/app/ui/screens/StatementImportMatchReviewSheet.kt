package com.ledgekit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.ReviewableStatementItem
import com.ledgekit.app.data.StatementMatchStatus
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.effectiveAmountPaise
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import kotlin.math.abs
import com.ledgekit.app.ui.components.ledgeKitOutlinedButtonColors
import com.ledgekit.app.ui.components.ledgeKitPrimaryButtonColors
import com.ledgekit.app.ui.components.ledgeKitCheckboxColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StatementImportMatchReviewSheet(
    item: ReviewableStatementItem,
    existing: TransactionEntity,
    incomingWalletName: String,
    existingWalletName: String,
    existingCategoryDisplay: String,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onMerge: (useIncomingAmount: Boolean) -> Unit,
    onAddNew: () -> Unit,
    onIgnoreNew: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val diffPaise = item.entry.amountPaise - existing.effectiveAmountPaise
    var useIncomingAmount by remember(item.entry.id, existing.id) { mutableStateOf(false) }

    val amountPrefix = when (item.selectedType) {
        TxType.INCOME -> "+"
        TxType.TRANSFER -> "⇄ "
        else -> "-"
    }
    val amountColor = when (item.selectedType) {
        TxType.INCOME -> cs.textSuccess
        TxType.TRANSFER -> cs.textInfo
        else -> cs.textError
    }
    val deltaLabel = when {
        item.matchStatus == StatementMatchStatus.DUPLICATE_REFERENCE -> "Matching reference"
        diffPaise == 0L -> "Exact amount • Same day"
        diffPaise > 0L -> "Diff: +${Money.format(Money.fromPaise(diffPaise), currencySymbol)} • Same day"
        else -> "Diff: -${Money.format(Money.fromPaise(abs(diffPaise)), currencySymbol)} • Same day"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = cs.surfacePrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = cs.borderTertiary) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cs.textWarning.copy(alpha = 0.14f),
                        modifier = Modifier.size(38.dp)
                    ) {
                        androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.CompareArrows,
                                contentDescription = null,
                                tint = cs.textWarning,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = if (item.matchStatus == StatementMatchStatus.DUPLICATE_REFERENCE) {
                                "Review Matched Transaction"
                            } else {
                                "Review Possible Match"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.textPrimary
                        )
                        Text(
                            text = deltaLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.textWarning
                        )
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = cs.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Incoming Transaction Card
            MatchComparisonCard(
                badgeText = "INCOMING (${item.entry.sourceApp.uppercase()})",
                badgeTint = LedgeKitDesign.colors.actionPrimary,
                title = item.editedTitle,
                amountText = "$amountPrefix${Money.format(Money.fromPaise(item.entry.amountPaise), currencySymbol)}",
                amountColor = amountColor,
                dateText = DateTimeFormatters.formatDateWithYear(item.entry.dateMillis),
                subtitle = incomingWalletName,
                details = buildList {
                    if (!item.upiId.isNullOrBlank()) add("UPI: ${item.upiId}")
                    if (!item.entry.referenceId.isNullOrBlank()) add("Ref: ${item.entry.referenceId}")
                    if (!item.entry.accountHint.isNullOrBlank()) add(item.entry.accountHint)
                }.joinToString(" • ")
            )

            // Existing Impacted Transaction Card
            MatchComparisonCard(
                badgeText = "EXISTING IN LEDGEKIT",
                badgeTint = cs.textWarning,
                title = existing.title,
                amountText = "$amountPrefix${Money.format(Money.fromPaise(existing.effectiveAmountPaise), currencySymbol)}",
                amountColor = amountColor,
                dateText = DateTimeFormatters.formatDateWithYear(existing.dateMillis),
                subtitle = "$existingWalletName • $existingCategoryDisplay",
                details = existing.note.trim()
            )

            // Optional amount update toggle when near-match (±₹10)
            if (diffPaise != 0L) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = cs.surfaceSecondary,
                    border = BorderStroke(0.8.dp, cs.borderTertiary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { useIncomingAmount = !useIncomingAmount }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Checkbox(
                            checked = useIncomingAmount,
                            onCheckedChange = { useIncomingAmount = it },
                            modifier = Modifier.size(22.dp),
                            colors = ledgeKitCheckboxColors()
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Update amount to ${Money.format(Money.fromPaise(item.entry.amountPaise), currencySymbol)} on merge",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.textPrimary
                            )
                            Text(
                                text = "Leave unchecked to keep ${Money.format(Money.fromPaise(existing.effectiveAmountPaise), currencySymbol)} and only attach ref details",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.textSecondary
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(2.dp))

            // Primary Action: Merge
            Button(
                onClick = { onMerge(useIncomingAmount) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                colors = ledgeKitPrimaryButtonColors()
            ) {
                Icon(Icons.Default.MergeType, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Merge into Existing", fontWeight = FontWeight.SemiBold)
            }

            // Secondary Actions: Add New & Ignore New
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onAddNew,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, LedgeKitDesign.colors.actionPrimary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                    colors = ledgeKitOutlinedButtonColors()
                ) {
                    Icon(Icons.Default.AddCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Add New", fontWeight = FontWeight.SemiBold, fontSize = LedgeKitTextStyles.Body6.fontSize)
                }
                OutlinedButton(
                    onClick = onIgnoreNew,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, cs.textError.copy(alpha = 0.45f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = cs.textError),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Ignore New", fontWeight = FontWeight.SemiBold, fontSize = LedgeKitTextStyles.Body6.fontSize)
                }
            }
        }
    }
}

@Composable
private fun MatchComparisonCard(
    badgeText: String,
    badgeTint: Color,
    title: String,
    amountText: String,
    amountColor: Color,
    dateText: String,
    subtitle: String,
    details: String
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surfaceSecondary,
        border = BorderStroke(1.dp, badgeTint.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = badgeTint.copy(alpha = 0.14f)
            ) {
                Text(
                    text = badgeText,
                    fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    color = badgeTint,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title.ifBlank { "Untitled" },
                        fontWeight = FontWeight.SemiBold,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        color = cs.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = dateText,
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.textSecondary
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = amountText,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                    color = amountColor
                )
            }
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = LedgeKitDesign.colors.actionPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (details.isNotBlank()) {
                Text(
                    text = details,
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.textSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
