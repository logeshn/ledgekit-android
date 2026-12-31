package com.ledgekit.app.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.BudgetCategoryTreeNode
import com.ledgekit.app.data.CategoryEmojiHelper
import com.ledgekit.app.data.BudgetEntity
import com.ledgekit.app.data.BudgetHistoryEngine
import com.ledgekit.app.data.BudgetMonthHistoryPoint
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.effectiveLimitAmountPaise
import com.ledgekit.app.ui.components.CategoryIconBadge
import com.ledgekit.app.ui.components.LedgeKitCard
import com.ledgekit.app.ui.components.TactileCircularProgressRing
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.components.formatCompactINR
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.viewmodel.FinanceUiState

private const val INITIAL_HISTORY_MONTHS = 5
private const val LOAD_MORE_STEP = 6
private const val CHART_HEADROOM_FACTOR = 1.24f
private const val PERCENT_SCALE = 100

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BudgetHistorySheet(
    budget: BudgetEntity,
    state: FinanceUiState,
    currencySymbol: String,
    onDismiss: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val historyPoints = remember(budget, state.categories, state.transactions, state.wallets, state.selectedWalletId) {
        BudgetHistoryEngine.computeMonthlyHistory(
            budget = budget,
            categories = state.categories,
            transactions = state.transactions,
            wallets = state.wallets,
            selectedWalletId = state.selectedWalletId
        )
    }

    var visibleCount by remember(budget.id) { mutableIntStateOf(INITIAL_HISTORY_MONTHS) }
    var expandedYmKey by remember(budget.id) { mutableStateOf<String?>(null) }

    val visiblePoints = remember(historyPoints, visibleCount) {
        historyPoints.take(visibleCount)
    }
    val hasMore = visibleCount < historyPoints.size
    val scopeLabel = if (budget.categoryId == null) "All Categories" else state.categoryDisplayName(budget.categoryId)
    val targetText = formatINR(Money.fromPaise(budget.effectiveLimitAmountPaise), currencySymbol)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = cs.background
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Budget History",
                            fontSize = LedgeKitTextStyles.Heading5.fontSize,
                            fontWeight = FontWeight.Bold,
                            color = cs.textPrimary
                        )
                        Text(
                            text = "${budget.name} • $scopeLabel • Target $targetText",
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            color = cs.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = cs.textSecondary)
                    }
                }
            }

            if (visiblePoints.isNotEmpty()) {
                item {
                    BudgetHistoryTrendCard(
                        pointsChronological = visiblePoints.asReversed(),
                        currencySymbol = currencySymbol
                    )
                }
            }

            items(visiblePoints, key = { it.yearMonth.toString() }) { point ->
                val ymKey = point.yearMonth.toString()
                BudgetHistoryMonthCard(
                    point = point,
                    currencySymbol = currencySymbol,
                    isExpanded = expandedYmKey == ymKey,
                    onToggleExpand = {
                        expandedYmKey = if (expandedYmKey == ymKey) null else ymKey
                    }
                )
            }

            if (hasMore) {
                item {
                    val remaining = historyPoints.size - visibleCount
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cs.surfacePrimary,
                        border = BorderStroke(1.dp, cs.borderPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { visibleCount += LOAD_MORE_STEP }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 13.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.History,
                                contentDescription = null,
                                tint = TactileVelocityTokens.royalBlueCta,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "  View More ($remaining older month${if (remaining == 1) "" else "s"})",
                                color = TactileVelocityTokens.royalBlueCta,
                                fontSize = LedgeKitTextStyles.Caption4.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BudgetHistoryTrendCard(
    pointsChronological: List<BudgetMonthHistoryPoint>,
    currencySymbol: String
) {
    val cs = LedgeKitDesign.colors
    val primaryColor = TactileVelocityTokens.royalBlueCta
    val overColor = cs.textError
    val targetLineColor = cs.textSecondary.copy(alpha = 0.55f)
    val gridColor = cs.borderPrimary.copy(alpha = 0.45f)

    val maxSpent = pointsChronological.maxOfOrNull { it.spentPaise } ?: 0L
    val targetPaise = pointsChronological.firstOrNull()?.targetPaise ?: 0L
    val maxScale = maxOf(maxSpent, targetPaise, 100L).toFloat() * CHART_HEADROOM_FACTOR

    LedgeKitCard(radius = 20.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Monthly Spend Trend",
                    fontSize = LedgeKitTextStyles.Caption4.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.textPrimary
                )
                Text(
                    text = "Peak ${formatCompactINR(Money.fromPaise(maxSpent), currencySymbol)}",
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    color = cs.textSecondary
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(156.dp)
                    .clipToBounds()
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(156.dp)
                ) {
                    val padH = 14.dp.toPx()
                    val padTop = 18.dp.toPx()
                    val padBottom = 10.dp.toPx()
                    val chartW = (size.width - padH * 2f).coerceAtLeast(1f)
                    val chartH = (size.height - padTop - padBottom).coerceAtLeast(1f)

                    // Subtle horizontal grid lines
                    for (step in 0..3) {
                        val y = padTop + chartH * (step / 3f)
                        drawLine(
                            color = gridColor,
                            start = Offset(padH, y),
                            end = Offset(padH + chartW, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    // Dashed target reference line
                    if (targetPaise > 0L) {
                        val targetY = (padTop + chartH * (1f - (targetPaise / maxScale)))
                            .coerceIn(padTop, padTop + chartH)
                        drawLine(
                            color = targetLineColor,
                            start = Offset(padH, targetY),
                            end = Offset(padH + chartW, targetY),
                            strokeWidth = 1.4.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                        )
                    }

                    val count = pointsChronological.size
                    val offsets = pointsChronological.mapIndexed { idx, pt ->
                        val x = if (count <= 1) padH + chartW / 2f else padH + (idx.toFloat() / (count - 1)) * chartW
                        val y = (padTop + chartH * (1f - (pt.spentPaise / maxScale)))
                            .coerceIn(padTop, padTop + chartH)
                        Offset(x, y)
                    }

                    if (offsets.size >= 2) {
                        val linePath = Path().apply {
                            moveTo(offsets.first().x, offsets.first().y)
                            for (i in 1 until offsets.size) {
                                val prev = offsets[i - 1]
                                val cur = offsets[i]
                                val midX = (prev.x + cur.x) / 2f
                                cubicTo(midX, prev.y, midX, cur.y, cur.x, cur.y)
                            }
                        }
                        val fillPath = Path().apply {
                            addPath(linePath)
                            lineTo(offsets.last().x, padTop + chartH)
                            lineTo(offsets.first().x, padTop + chartH)
                            close()
                        }
                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(primaryColor.copy(alpha = 0.22f), Color.Transparent),
                                startY = padTop,
                                endY = padTop + chartH
                            )
                        )
                        drawPath(
                            path = linePath,
                            color = primaryColor,
                            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }

                    offsets.forEachIndexed { idx, pt ->
                        val dotColor = if (pointsChronological[idx].isOverBudget) overColor else primaryColor
                        drawCircle(color = cs.surfacePrimary, radius = 5.5.dp.toPx(), center = pt)
                        drawCircle(color = dotColor, radius = 3.8.dp.toPx(), center = pt)
                    }
                }
            }

            // Month axis labels
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val labelStep = if (pointsChronological.size > 7) 2 else 1
                pointsChronological.forEachIndexed { idx, pt ->
                    if (idx % labelStep == 0 || idx == pointsChronological.lastIndex) {
                        Text(
                            text = pt.shortMonth,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            color = cs.textSecondary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BudgetHistoryMonthCard(
    point: BudgetMonthHistoryPoint,
    currencySymbol: String,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    val spentFormatted = formatINR(Money.fromPaise(point.spentPaise), currencySymbol)
    val targetFormatted = formatINR(Money.fromPaise(point.targetPaise), currencySymbol)
    val ringColor = when {
        point.isOverBudget -> cs.textError
        point.utilizationRatio >= 0.85f -> CoreColors.Yellow500
        else -> TactileVelocityTokens.royalBlueCta
    }
    val hasBreakdown = point.categoryTree.isNotEmpty()

    LedgeKitCard(
        radius = 20.dp,
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .clickable(enabled = hasBreakdown, onClick = onToggleExpand)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = point.label,
                            fontSize = LedgeKitTextStyles.Body3.fontSize,
                            fontWeight = FontWeight.Bold,
                            color = cs.textPrimary
                        )
                        Text(
                            text = point.yearLabel,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            color = cs.textSecondary
                        )
                        if (hasBreakdown) {
                            Icon(
                                imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = if (isExpanded) "Collapse breakdown" else "Expand breakdown",
                                tint = cs.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = spentFormatted,
                            fontSize = LedgeKitTextStyles.Caption4.fontSize,
                            fontWeight = FontWeight.Bold,
                            color = if (point.isOverBudget) cs.textError else cs.textPrimary
                        )
                        Text(
                            text = " spent of $targetFormatted",
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            color = cs.textSecondary
                        )
                    }
                }

                // Single centered percentage inside TactileCircularProgressRing via labelOverride (no double text)
                TactileCircularProgressRing(
                    progress = point.utilizationRatio.coerceIn(0f, 1f),
                    size = 56.dp,
                    strokeWidth = 5.dp,
                    activeColor = ringColor,
                    trackColor = cs.surfaceSecondary,
                    labelColor = if (point.isOverBudget) cs.textError else cs.textPrimary,
                    labelOverride = "${point.utilizationPercent}%"
                )
            }

            if (isExpanded && point.categoryTree.isNotEmpty()) {
                HorizontalDivider(color = cs.borderPrimary.copy(alpha = 0.6f))
                BudgetHistoryCategoryTreeSection(
                    shortMonth = point.shortMonth,
                    totalSpentPaise = point.spentPaise,
                    nodes = point.categoryTree,
                    currencySymbol = currencySymbol
                )
            }
        }
    }
}

@Composable
private fun BudgetHistoryCategoryTreeSection(
    shortMonth: String,
    totalSpentPaise: Long,
    nodes: List<BudgetCategoryTreeNode>,
    currencySymbol: String
) {
    val cs = LedgeKitDesign.colors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Category Breakdown in $shortMonth",
                fontSize = LedgeKitTextStyles.Micro.fontSize,
                fontWeight = FontWeight.SemiBold,
                color = cs.textSecondary
            )
            Text(
                text = "${nodes.size} ${if (nodes.size == 1) "category" else "categories"}",
                fontSize = LedgeKitTextStyles.Micro.fontSize,
                color = cs.textTertiary
            )
        }

        nodes.forEach { node ->
            val sharePct = if (totalSpentPaise > 0L) {
                ((node.spentPaise * PERCENT_SCALE) / totalSpentPaise).toInt()
            } else {
                0
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // Parent category row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CategoryIconBadge(
                        iconKey = node.iconName,
                        fallbackEmoji = CategoryEmojiHelper.emojiFor(node.name, node.iconName),
                        size = 24.dp,
                        categoryName = node.name
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = node.name,
                            fontSize = LedgeKitTextStyles.Caption4.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${node.txCount} ${if (node.txCount == 1) "tx" else "txs"} • $sharePct%",
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            color = cs.textTertiary
                        )
                    }
                    Text(
                        text = formatINR(Money.fromPaise(node.spentPaise), currencySymbol),
                        fontSize = LedgeKitTextStyles.Caption4.fontSize,
                        fontWeight = FontWeight.Bold,
                        color = cs.textPrimary
                    )
                }

                // Indented subcategory rows
                if (node.subcategories.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        node.subcategories.forEach { sub ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(2.dp)
                                        .height(20.dp)
                                        .background(cs.borderPrimary, RoundedCornerShape(2.dp))
                                )
                                CategoryIconBadge(
                                    iconKey = sub.iconName,
                                    fallbackEmoji = CategoryEmojiHelper.emojiFor(sub.name, sub.iconName),
                                    size = 18.dp,
                                    categoryName = sub.name,
                                    parentName = node.name
                                )
                                Text(
                                    text = sub.name,
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    color = cs.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${sub.txCount}",
                                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                                    color = cs.textTertiary
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Text(
                                    text = formatINR(Money.fromPaise(sub.spentPaise), currencySymbol),
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    fontWeight = FontWeight.Medium,
                                    color = cs.textPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
