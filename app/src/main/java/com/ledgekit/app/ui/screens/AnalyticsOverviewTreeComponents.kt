package com.ledgekit.app.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.ui.components.CategoryIconBadge
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.theme.D3SpringPreset
import com.ledgekit.app.ui.theme.D3Springs
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitCategoryColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitLetterSpacing
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.viewmodel.FinanceUiState

data class InsightsLaunchRequest(
    val range: InsightRange = InsightRange.THIS_MONTH,
    val walletId: Long? = null,
    val openTab: Int = 0,
    val requestId: Long = System.nanoTime()
)

internal val OVERVIEW_CATEGORY_PALETTE = listOf(
    CoreColors.Primary500,
    CoreColors.Yellow500,
    CoreColors.Green500,
    LedgeKitCategoryColors.Violet,
    LedgeKitCategoryColors.Pink,
    LedgeKitCategoryColors.Cyan
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OverviewSpendCompositionCard(
    rangeLabel: String,
    totalSpend: Double,
    txCount: Int,
    categories: List<CategoryTreeNode>,
    expandedCategoryIds: Set<String>,
    currencySymbol: String,
    onToggleCategory: (String) -> Unit
) {
    val cs = LedgeKitDesign.colors
    val avgPerTx = if (txCount > 0) totalSpend / txCount.toDouble() else 0.0
    val topSegments = categories.take(6)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "$rangeLabel outgoing",
                        color = cs.textTertiary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = formatINR(totalSpend, currencySymbol),
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Heading5.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = LedgeKitLetterSpacing.Tight
                    )
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "$txCount transactions",
                        color = cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Avg ${formatINR(avgPerTx, currencySymbol)} / tx",
                        color = cs.textTertiary,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            if (topSegments.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(cs.surfaceSecondary),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    topSegments.forEachIndexed { idx, cat ->
                        val weight = cat.ringFraction.coerceAtLeast(0.04f)
                        val segColor = OVERVIEW_CATEGORY_PALETTE[idx % OVERVIEW_CATEGORY_PALETTE.size]
                        Box(
                            modifier = Modifier
                                .weight(weight)
                                .fillMaxHeight()
                                .background(segColor)
                                .clickable { onToggleCategory(cat.id) }
                        )
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    topSegments.forEachIndexed { idx, cat ->
                        val segColor = OVERVIEW_CATEGORY_PALETTE[idx % OVERVIEW_CATEGORY_PALETTE.size]
                        val isExpanded = cat.id in expandedCategoryIds
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isExpanded) cs.actionPrimary.copy(alpha = 0.14f) else cs.surfaceSecondary,
                            border = BorderStroke(
                                1.dp,
                                if (isExpanded) cs.actionPrimary.copy(alpha = 0.45f) else cs.borderPrimary
                            ),
                            modifier = Modifier.clickable { onToggleCategory(cat.id) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(segColor)
                                )
                                Text(
                                    text = cat.name,
                                    color = if (isExpanded) cs.actionPrimary else cs.textPrimary,
                                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${cat.pctOfOutgoing}%",
                                    color = if (isExpanded) cs.actionPrimary else cs.textSecondary,
                                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun OverviewExpandableCategoryCard(
    node: CategoryTreeNode,
    accentColor: Color,
    isExpanded: Boolean,
    expandedDrillDownId: String?,
    onToggleExpand: () -> Unit,
    onToggleDrillDown: (String) -> Unit,
    state: FinanceUiState,
    currencySymbol: String
) {
    val cs = LedgeKitDesign.colors
    val treeLineColor = cs.borderPrimary
    val openBorderColor = cs.borderPrimary
    val chevronRotation by animateFloatAsState(
        targetValue = if (isExpanded) 180f else 0f,
        animationSpec = D3Springs.spec(D3SpringPreset.SETTLE),
        label = "overviewChev_${node.id}"
    )
    val subCountLabel = when (node.subcategories.size) {
        0 -> "Direct category"
        1 -> "1 subcategory"
        else -> "${node.subcategories.size} subcategories"
    }
    val avgPerTx = if (node.txCount > 0) node.amount / node.txCount.toDouble() else 0.0

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, if (isExpanded) openBorderColor else cs.borderPrimary),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(D3Springs.spec(D3SpringPreset.SETTLE))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onToggleExpand() },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = cs.surfaceSecondary,
                    border = BorderStroke(1.8.dp, accentColor),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        CategoryIconBadge(
                            iconKey = node.iconKey,
                            fallbackEmoji = node.emoji,
                            categoryName = node.name,
                            size = 24.dp,
                            emojiFontSize = LedgeKitTextStyles.Body3.fontSize
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = node.name,
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${node.pctOfOutgoing}% of spend · $subCountLabel",
                        color = cs.textTertiary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = formatINR(node.amount, currencySymbol),
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${node.txCount} tx",
                        color = cs.textTertiary,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = if (isExpanded) cs.actionPrimary.copy(alpha = 0.14f) else cs.surfaceSecondary,
                    border = BorderStroke(
                        1.dp,
                        if (isExpanded) cs.actionPrimary.copy(alpha = 0.4f) else cs.borderPrimary
                    ),
                    modifier = Modifier.size(26.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = if (isExpanded) "Collapse" else "Expand",
                            tint = if (isExpanded) cs.actionPrimary else cs.textSecondary,
                            modifier = Modifier
                                .size(16.dp)
                                .rotate(chevronRotation)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(cs.surfaceSecondary)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(node.ringFraction.coerceIn(0.03f, 1f))
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(999.dp))
                        .background(accentColor)
                )
            }

            if (isExpanded) {
                if (node.subcategories.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    node.subcategories.forEachIndexed { idx, sub ->
                        val isLast = idx == node.subcategories.lastIndex
                        val isSubOpen = expandedDrillDownId == sub.id
                        OverviewSubcategoryBranchRow(
                            parentName = node.name,
                            sub = sub,
                            accentColor = accentColor,
                            treeLineColor = treeLineColor,
                            isLast = isLast,
                            currencySymbol = currencySymbol,
                            onClick = { onToggleDrillDown(sub.id) }
                        )
                        if (isSubOpen) {
                            Box(modifier = Modifier.padding(start = 26.dp, top = 4.dp, bottom = 4.dp)) {
                                InlineTxDrillDown(
                                    title = "${sub.name} (${sub.txs.size})",
                                    txs = sub.txs,
                                    state = state,
                                    currencySymbol = currencySymbol,
                                    onHide = { onToggleDrillDown(sub.id) }
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = cs.borderPrimary, thickness = 0.8.dp)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Avg ${formatINR(avgPerTx, currencySymbol)} / tx",
                            color = cs.textTertiary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        val isAllOpen = expandedDrillDownId == node.id
                        Text(
                            text = if (isAllOpen) "Hide ${node.name} tx" else "Inspect all ${node.txCount} ${node.name} tx ›",
                            color = cs.actionPrimary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onToggleDrillDown(node.id) }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                    }
                    if (expandedDrillDownId == node.id) {
                        Spacer(Modifier.height(6.dp))
                        InlineTxDrillDown(
                            title = "All ${node.name} (${node.txs.size})",
                            txs = node.txs,
                            state = state,
                            currencySymbol = currencySymbol,
                            onHide = { onToggleDrillDown(node.id) }
                        )
                    }
                } else {
                    Spacer(Modifier.height(8.dp))
                    InlineTxDrillDown(
                        title = "${node.name} (${node.txs.size})",
                        txs = node.txs,
                        state = state,
                        currencySymbol = currencySymbol,
                        onHide = onToggleExpand
                    )
                }
            }
        }
    }
}

@Composable
private fun OverviewSubcategoryBranchRow(
    parentName: String,
    sub: SubcategoryTreeNode,
    accentColor: Color,
    treeLineColor: Color,
    isLast: Boolean,
    currencySymbol: String,
    onClick: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Canvas(
            modifier = Modifier
                .width(26.dp)
                .fillMaxHeight()
        ) {
            val lineX = 11.dp.toPx()
            val midY = size.height * 0.5f
            val strokeW = 1.8.dp.toPx()
            val curveR = 9.dp.toPx()
            drawLine(
                color = treeLineColor,
                start = Offset(lineX, 0f),
                end = Offset(lineX, if (isLast) (midY - curveR).coerceAtLeast(0f) else size.height),
                strokeWidth = strokeW
            )
            val elbow = Path().apply {
                moveTo(lineX, (midY - curveR).coerceAtLeast(0f))
                quadraticTo(lineX, midY, lineX + curveR, midY)
                lineTo(size.width - 2.dp.toPx(), midY)
            }
            drawPath(
                path = elbow,
                color = treeLineColor,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = cs.surfaceSecondary,
            border = BorderStroke(1.dp, cs.borderPrimary),
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 3.5.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = cs.surfacePrimary,
                    border = BorderStroke(1.dp, cs.borderPrimary),
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        CategoryIconBadge(
                            iconKey = sub.iconKey,
                            fallbackEmoji = sub.emoji,
                            categoryName = sub.name,
                            parentName = parentName,
                            size = 20.dp,
                            emojiFontSize = LedgeKitTextStyles.Body6.fontSize
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = sub.name,
                            color = cs.textPrimary,
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = cs.surfacePrimary,
                            border = BorderStroke(0.8.dp, cs.borderPrimary)
                        ) {
                            Text(
                                text = "${sub.pctOfCategory}%",
                                color = cs.textSecondary,
                                fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.5.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(cs.borderPrimary)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((sub.pctOfCategory / 100f).coerceIn(0.04f, 1f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(999.dp))
                                .background(accentColor)
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = formatINR(sub.amount, currencySymbol),
                        color = cs.textError,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${sub.txCount} tx ›",
                        color = cs.textTertiary,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
