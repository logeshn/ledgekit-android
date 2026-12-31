package com.ledgekit.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.DiscardedExtractEntry
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.TxType
import com.ledgekit.app.ui.components.LedgeKitButtonShape
import com.ledgekit.app.ui.components.ledgeKitPrimaryButtonColors
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.ui.components.ledgeKitCheckboxColors

internal enum class ExtractViewTab {
    REVIEW,
    DISCARDED,
    HIDDEN
}

@Composable
internal fun ExtractReviewDiscardedTabs(
    activeTab: ExtractViewTab,
    reviewCount: Int,
    discardedCount: Int,
    onSelectTab: (ExtractViewTab) -> Unit,
    modifier: Modifier = Modifier,
    hiddenCount: Int = 0
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surfaceSecondary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ExtractTabPill(
                label = "Review",
                count = reviewCount,
                selected = activeTab == ExtractViewTab.REVIEW,
                onClick = { onSelectTab(ExtractViewTab.REVIEW) },
                modifier = Modifier.weight(1f)
            )
            ExtractTabPill(
                label = "Discarded",
                count = discardedCount,
                selected = activeTab == ExtractViewTab.DISCARDED,
                onClick = { onSelectTab(ExtractViewTab.DISCARDED) },
                modifier = Modifier.weight(1f)
            )
            ExtractTabPill(
                label = "Hidden",
                count = hiddenCount,
                selected = activeTab == ExtractViewTab.HIDDEN,
                onClick = { onSelectTab(ExtractViewTab.HIDDEN) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ExtractTabPill(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = LedgeKitDesign.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) cs.surfacePrimary else cs.surfaceSecondary,
        border = if (selected) BorderStroke(1.dp, cs.borderPrimary) else null,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) cs.actionPrimary else cs.textSecondary,
                maxLines = 1,
                softWrap = false
            )
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        if (selected) cs.actionPrimary.copy(alpha = 0.14f)
                        else cs.borderPrimary.copy(alpha = 0.55f)
                    )
                    .padding(horizontal = 7.dp, vertical = 1.dp)
            ) {
                Text(
                    text = count.toString(),
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) cs.actionPrimary else cs.textSecondary
                )
            }
        }
    }
}

@Composable
internal fun DiscardedEntriesBanner(
    discardedCount: Int,
    allSelected: Boolean,
    onToggleSelectAll: () -> Unit,
    onRestoreAll: () -> Unit,
    onRescan: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.actionPrimary.copy(alpha = 0.09f),
        border = BorderStroke(1.dp, cs.actionPrimary.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.VisibilityOff,
                    contentDescription = null,
                    tint = cs.actionPrimary,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(18.dp)
                )
                Text(
                    text = "Discarded entries are skipped automatically on future scans. Select entries below or tap Restore to bring them back to Review.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.textPrimary
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (discardedCount > 0) {
                    Surface(
                        onClick = onToggleSelectAll,
                        shape = RoundedCornerShape(999.dp),
                        color = cs.surfacePrimary,
                        border = BorderStroke(1.dp, cs.borderPrimary)
                    ) {
                        Text(
                            text = if (allSelected) "Clear all" else "Select all",
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.textPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                    Surface(
                        onClick = onRestoreAll,
                        shape = RoundedCornerShape(999.dp),
                        color = cs.actionPrimary
                    ) {
                        Text(
                            text = "Restore all",
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            color = CoreColors.Grayscale00,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
                Surface(
                    onClick = onRescan,
                    shape = RoundedCornerShape(999.dp),
                    color = cs.surfacePrimary,
                    border = BorderStroke(1.dp, cs.borderPrimary)
                ) {
                    Text(
                        text = "Rescan SMS",
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.actionPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun DiscardedEntryCard(
    entry: DiscardedExtractEntry,
    isSelected: Boolean,
    currencySymbol: String,
    onToggleSelect: (Boolean) -> Unit,
    onRestore: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    val amountColor = when (entry.type) {
        TxType.INCOME -> cs.textSuccess
        TxType.TRANSFER -> cs.textInfo
        else -> cs.textError
    }
    val amountPrefix = when (entry.type) {
        TxType.INCOME -> "+"
        TxType.TRANSFER -> "⇄ "
        else -> "-"
    }
    val cardContainer by animateColorAsState(
        targetValue = if (isSelected) cs.surfacePrimary else cs.surfaceSecondary.copy(alpha = 0.55f),
        animationSpec = tween(180),
        label = "discardedRowBg"
    )
    val cardBorder by animateColorAsState(
        targetValue = if (isSelected) cs.actionPrimary.copy(alpha = 0.6f) else cs.borderPrimary.copy(alpha = 0.7f),
        animationSpec = tween(180),
        label = "discardedRowBorder"
    )

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardContainer),
        border = BorderStroke(width = if (isSelected) 1.2.dp else 0.8.dp, color = cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggleSelect(!isSelected) }
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = onToggleSelect,
                    modifier = Modifier.size(24.dp),
                    colors = ledgeKitCheckboxColors()
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.title,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        color = cs.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = DateTimeFormatters.formatDateWithYear(entry.dateMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.textSecondary
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "$amountPrefix${Money.format(Money.fromPaise(entry.amountPaise), currencySymbol)}",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        color = amountColor.copy(alpha = 0.85f)
                    )
                    Text(
                        text = entry.type.lowercase().replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.labelSmall,
                        color = amountColor.copy(alpha = 0.85f)
                    )
                }
            }

            val metaParts = buildList {
                if (!entry.referenceId.isNullOrBlank()) add("Ref: ${entry.referenceId}")
                if (!entry.accountHint.isNullOrBlank()) add(entry.accountHint)
                if (entry.sourceApp.isNotBlank()) add(entry.sourceApp)
            }
            if (metaParts.isNotEmpty()) {
                Text(
                    text = metaParts.joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.textSecondary.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = cs.surfaceSecondary
                ) {
                    Text(
                        text = "Hidden from scans",
                        fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.textSecondary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Surface(
                    onClick = onRestore,
                    shape = RoundedCornerShape(999.dp),
                    color = cs.actionPrimary.copy(alpha = 0.14f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Restore,
                            contentDescription = "Restore entry",
                            tint = cs.actionPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Restore",
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.actionPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun DiscardedEmptyCard() {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = cs.surfaceSecondary,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.VisibilityOff,
                        contentDescription = null,
                        tint = cs.textSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Text(
                text = "No discarded entries",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = cs.textPrimary
            )
            Text(
                text = "Tap the hide icon on any alert in Review to permanently skip it on future scans.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.textSecondary
            )
        }
    }
}

@Composable
internal fun DiscardedBottomBar(
    selectedCount: Int,
    selectedTotalPaise: Long,
    currencySymbol: String,
    onRestoreSelected: () -> Unit,
    onHideSelected: (() -> Unit)? = null,
    primaryActionLabel: String = "Restore"
) {
    val cs = LedgeKitDesign.colors
    Surface(
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$selectedCount selected",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = LedgeKitTextStyles.Body6.fontSize
                )
                Text(
                    text = "Total: ${Money.format(Money.fromPaise(selectedTotalPaise), currencySymbol)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.textSecondary
                )
            }
            if (onHideSelected != null && selectedCount > 0) {
                Surface(
                    onClick = onHideSelected,
                    shape = LedgeKitButtonShape,
                    color = cs.surfaceSecondary,
                    border = BorderStroke(1.dp, cs.borderPrimary)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.VisibilityOff,
                            contentDescription = "Hide selected",
                            tint = cs.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Hide ($selectedCount)",
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.textPrimary
                        )
                    }
                }
            }
            Button(
                enabled = selectedCount > 0,
                onClick = onRestoreSelected,
                colors = ledgeKitPrimaryButtonColors(),
                shape = LedgeKitButtonShape
            ) {
                Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("$primaryActionLabel ($selectedCount)")
            }
        }
    }
}

@Composable
internal fun HiddenEntriesBanner(
    hiddenCount: Int,
    allSelected: Boolean,
    onToggleSelectAll: () -> Unit,
    onUnhideAll: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "$hiddenCount hidden record${if (hiddenCount == 1) "" else "s"}",
                fontWeight = FontWeight.Bold,
                fontSize = LedgeKitTextStyles.Body5.fontSize,
                color = cs.textPrimary
            )
            Text(
                text = "Hidden records stay out of Discarded and will not reload on future scans.",
                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                color = cs.textSecondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onToggleSelectAll,
                    shape = RoundedCornerShape(999.dp),
                    color = cs.surfaceSecondary,
                    border = BorderStroke(1.dp, cs.borderPrimary)
                ) {
                    Text(
                        text = if (allSelected) "Clear all" else "Select all",
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.textPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                if (hiddenCount > 0) {
                    Surface(
                        onClick = onUnhideAll,
                        shape = RoundedCornerShape(999.dp),
                        color = cs.surfaceSecondary,
                        border = BorderStroke(1.dp, cs.borderPrimary)
                    ) {
                        Text(
                            text = "Unhide all",
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.textPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun HiddenEmptyCard() {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                Icons.Default.VisibilityOff,
                contentDescription = null,
                tint = cs.textSecondary,
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = "No hidden records",
                fontWeight = FontWeight.SemiBold,
                color = cs.textPrimary
            )
            Text(
                text = "Select items in Review or Discarded and tap Hide to keep them permanently tucked away.",
                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                color = cs.textSecondary
            )
        }
    }
}
