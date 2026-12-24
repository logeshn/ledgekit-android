package com.ledgekit.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterAltOff
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.ledgekit.app.data.SmsTimeRange
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.ui.components.ledgeKitOutlinedButtonColors
import com.ledgekit.app.ui.components.ledgeKitPrimaryButtonColors

/**
 * Compact scanner card shown on the empty Extract view.
 */
@Composable
internal fun SmsInboxScannerCard(
    selectedRange: SmsTimeRange,
    onSelectRange: (SmsTimeRange) -> Unit,
    onScanSms: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = cs.actionPrimary.copy(alpha = 0.12f),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Sms,
                            contentDescription = null,
                            tint = cs.actionPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Scan SMS inbox",
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "ICICI, Pluxee, SBI, HDFC, Axis & UPI alerts",
                        color = cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            SmsTimeRangeSegmentedBar(
                selectedRange = selectedRange,
                isSmsMode = false,
                onSelectRange = onSelectRange,
                onRescanRange = {}
            )

            Button(
                onClick = onScanSms,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                shape = RoundedCornerShape(999.dp),
                colors = ledgeKitPrimaryButtonColors()
            ) {
                Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Scan ${selectedRange.displayLabel} SMS",
                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

/**
 * Unified hero summary card combining source title, Change button,
 * tappable Ready / Review / Duplicate counters, and inline Skip action.
 */
@Composable
internal fun ExtractSummaryCard(
    title: String,
    subtitle: String,
    readyCount: Int,
    reviewCount: Int,
    dupCount: Int,
    skippedCount: Int,
    warnings: List<String>,
    onChangeSource: () -> Unit,
    onTapReady: () -> Unit,
    onTapReview: () -> Unit,
    onTapDuplicates: () -> Unit,
    onSkipDuplicates: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = title,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        color = cs.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        color = cs.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    onClick = onChangeSource,
                    shape = RoundedCornerShape(999.dp),
                    color = cs.surfaceSecondary,
                    border = BorderStroke(1.dp, cs.borderPrimary)
                ) {
                    Text(
                        text = "Change",
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.actionPrimary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TappableStatPill("$readyCount Ready", cs.textSuccess, onTapReady)
                    if (reviewCount > 0) {
                        TappableStatPill("$reviewCount Review", cs.textWarning, onTapReview)
                    }
                    if (dupCount > 0) {
                        TappableStatPill("$dupCount Dup", cs.textWarning, onTapDuplicates)
                    }
                    if (skippedCount > 0) {
                        TappableStatPill("$skippedCount Skip", cs.textError, {})
                    }
                }
                if (dupCount > 0) {
                    Text(
                        text = "Skip dups",
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.textWarning,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onSkipDuplicates)
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
            }

            warnings.forEach { warn ->
                Text(
                    text = warn,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.textWarning
                )
            }
        }
    }
}

@Composable
private fun TappableStatPill(
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = tint.copy(alpha = 0.12f),
        border = BorderStroke(0.9.dp, tint.copy(alpha = 0.34f))
    ) {
        Text(
            text = label,
            fontSize = LedgeKitTextStyles.Caption5.fontSize,
            fontWeight = FontWeight.SemiBold,
            color = tint,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

/**
 * Clean 5-segment time window selector: 1M · 3M · 6M · 1Y · All
 */
@Composable
internal fun SmsTimeRangeSegmentedBar(
    selectedRange: SmsTimeRange,
    isSmsMode: Boolean,
    onSelectRange: (SmsTimeRange) -> Unit,
    onRescanRange: (SmsTimeRange) -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = cs.surfaceSecondary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            SmsTimeRange.entries.forEach { range ->
                val active = selectedRange == range
                Surface(
                    onClick = {
                        onSelectRange(range)
                        if (isSmsMode) onRescanRange(range)
                    },
                    shape = RoundedCornerShape(8.dp),
                    color = if (active) cs.surfacePrimary else Color.Transparent,
                    shadowElevation = if (active) 1.dp else 0.dp,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(vertical = 7.dp)
                    ) {
                        Text(
                            text = range.shortLabel,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.SemiBold,
                            color = if (active) cs.actionPrimary else cs.textSecondary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact scrollable Bank / App filter chip strip.
 */
@Composable
internal fun SourceAppFilterRow(
    appCounts: List<Pair<String, Int>>,
    selectedApp: String?,
    onSelectApp: (String?) -> Unit
) {
    if (appCounts.size <= 1) return
    val cs = LedgeKitDesign.colors
    val total = appCounts.sumOf { it.second }
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        CompactPillChip(
            label = "All apps $total",
            selected = selectedApp == null,
            accent = cs.actionPrimary,
            onClick = { onSelectApp(null) }
        )
        appCounts.forEach { (appName, count) ->
            CompactPillChip(
                label = "$appName $count",
                selected = selectedApp == appName,
                accent = cs.actionPrimary,
                onClick = { onSelectApp(if (selectedApp == appName) null else appName) }
            )
        }
    }
}

@Composable
internal fun CompactPillChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) accent.copy(alpha = 0.13f) else cs.surfacePrimary,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) accent.copy(alpha = 0.7f) else cs.borderPrimary
        )
    ) {
        Text(
            text = label,
            fontSize = LedgeKitTextStyles.Caption5.fontSize,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) accent else cs.textSecondary,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
        )
    }
}

/**
 * Single-line compact bulk action row with collapsible Filters toggle.
 */
@Composable
internal fun ExtractBulkActionRow(
    visibleNewCount: Int,
    selectedCount: Int,
    extraFilterCount: Int,
    filtersExpanded: Boolean,
    onSelectNew: () -> Unit,
    onBulkTag: () -> Unit,
    onClear: () -> Unit,
    onToggleFilters: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            onClick = onSelectNew,
            shape = RoundedCornerShape(999.dp),
            color = cs.actionPrimary.copy(alpha = 0.13f)
        ) {
            Text(
                text = "New ($visibleNewCount)",
                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                fontWeight = FontWeight.SemiBold,
                color = cs.actionPrimary,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
            )
        }
        Surface(
            onClick = { if (selectedCount > 0) onBulkTag() },
            shape = RoundedCornerShape(999.dp),
            color = cs.surfacePrimary,
            border = BorderStroke(1.dp, cs.borderPrimary)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Icon(
                    Icons.Default.Tag,
                    contentDescription = null,
                    tint = if (selectedCount > 0) cs.textPrimary else cs.textSecondary.copy(alpha = 0.5f),
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = if (selectedCount > 0) "Tag ($selectedCount)" else "Tag",
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selectedCount > 0) cs.textPrimary else cs.textSecondary.copy(alpha = 0.5f),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
        Surface(
            onClick = onClear,
            shape = RoundedCornerShape(999.dp),
            color = cs.surfacePrimary,
            border = BorderStroke(1.dp, cs.borderPrimary)
        ) {
            Text(
                text = "Clear",
                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                fontWeight = FontWeight.SemiBold,
                color = cs.textSecondary,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
            )
        }
        Spacer(Modifier.weight(1f))
        val activeFilters = filtersExpanded || extraFilterCount > 0
        Surface(
            onClick = onToggleFilters,
            shape = RoundedCornerShape(999.dp),
            color = if (activeFilters) cs.actionPrimary.copy(alpha = 0.13f) else cs.surfacePrimary,
            border = BorderStroke(1.dp, if (activeFilters) cs.actionPrimary.copy(alpha = 0.6f) else cs.borderPrimary)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Icon(
                    Icons.Default.FilterList,
                    contentDescription = null,
                    tint = if (activeFilters) cs.actionPrimary else cs.textSecondary,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = if (extraFilterCount > 0) "Filters ($extraFilterCount)" else "Filters",
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    color = if (activeFilters) cs.actionPrimary else cs.textSecondary,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

/**
 * Collapsible drawer holding Apply Account and Ignore Income / Ignore Expense controls.
 */
@Composable
internal fun MoreFiltersDrawer(
    expanded: Boolean,
    wallets: List<WalletEntity>,
    globalWalletId: Long,
    ignoreIncome: Boolean,
    ignoreExpense: Boolean,
    incomeCount: Int,
    expenseCount: Int,
    onSelectWallet: (Long) -> Unit,
    onToggleIgnoreIncome: () -> Unit,
    onToggleIgnoreExpense: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    AnimatedVisibility(
        visible = expanded,
        enter = expandVertically(),
        exit = shrinkVertically()
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = cs.surfacePrimary,
            border = BorderStroke(1.dp, cs.borderPrimary),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (wallets.size > 1) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Apply account to all selected",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.textSecondary
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            wallets.forEach { w ->
                                CompactPillChip(
                                    label = w.name,
                                    selected = globalWalletId == w.id,
                                    accent = cs.actionPrimary,
                                    onClick = { onSelectWallet(w.id) }
                                )
                            }
                        }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Hide transaction types",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.textSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = ignoreIncome,
                            onClick = onToggleIgnoreIncome,
                            leadingIcon = if (ignoreIncome) {
                                { Icon(Icons.Default.VisibilityOff, contentDescription = null, modifier = Modifier.size(15.dp)) }
                            } else {
                                null
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = cs.textWarning.copy(alpha = 0.16f),
                                selectedLabelColor = cs.textWarning,
                                selectedLeadingIconColor = cs.textWarning
                            ),
                            label = {
                                Text(
                                    text = "Ignore Income ($incomeCount)",
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = ignoreExpense,
                            onClick = onToggleIgnoreExpense,
                            leadingIcon = if (ignoreExpense) {
                                { Icon(Icons.Default.VisibilityOff, contentDescription = null, modifier = Modifier.size(15.dp)) }
                            } else {
                                null
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = cs.textError.copy(alpha = 0.16f),
                                selectedLabelColor = cs.textError,
                                selectedLeadingIconColor = cs.textError
                            ),
                            label = {
                                Text(
                                    text = "Ignore Expense ($expenseCount)",
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun FilteredEmptyCard(onResetFilters: () -> Unit) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                Icons.Default.FilterAltOff,
                contentDescription = null,
                tint = cs.textSecondary,
                modifier = Modifier.size(26.dp)
            )
            Text(
                text = "No matching alerts",
                fontWeight = FontWeight.SemiBold,
                fontSize = LedgeKitTextStyles.Body6.fontSize,
                color = cs.textPrimary
            )
            Text(
                text = "Try another time range, bank/app chip, or status filter.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.textSecondary
            )
            OutlinedButton(
                onClick = onResetFilters,
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                colors = ledgeKitOutlinedButtonColors()
            ) {
                Text("Reset filters", fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
