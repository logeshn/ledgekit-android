package com.ledgekit.app.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.CategoryMonthDiff
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.MonthComparisonEngine
import com.ledgekit.app.data.MonthComparisonResult
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.ui.components.CategoryIconBadge
import com.ledgekit.app.ui.components.LedgeKitCard
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.components.formatCompactINR
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import java.time.YearMonth
import kotlin.math.abs

private enum class MonthCompareSort(val label: String) {
    BIGGEST_CHANGE("Biggest Change"),
    HIGHEST_SPEND("Highest Spend")
}

@Composable
internal fun InsightsMonthCompareSection(
    transactions: List<TransactionEntity>,
    categories: List<CategoryEntity>,
    currencySymbol: String
) {
    val cs = LedgeKitDesign.colors
    val availableMonths = remember(transactions) {
        MonthComparisonEngine.availableExpenseMonths(transactions)
    }

    var monthA by remember(availableMonths) {
        mutableStateOf(availableMonths.firstOrNull() ?: YearMonth.now())
    }
    var monthB by remember(availableMonths) {
        mutableStateOf(availableMonths.getOrNull(1) ?: monthA.minusMonths(1))
    }
    var sortMode by remember { mutableStateOf(MonthCompareSort.BIGGEST_CHANGE) }
    var expandedCatId by remember { mutableStateOf<Long?>(null) }

    val comparison = remember(transactions, categories, monthA, monthB) {
        MonthComparisonEngine.compareMonths(
            transactions = transactions,
            categories = categories,
            monthA = monthA,
            monthB = monthB
        )
    }

    val sortedDiffs = remember(comparison.categoryDiffs, sortMode) {
        when (sortMode) {
            MonthCompareSort.BIGGEST_CHANGE -> comparison.categoryDiffs.sortedByDescending { abs(it.deltaPaise) }
            MonthCompareSort.HIGHEST_SPEND -> comparison.categoryDiffs.sortedByDescending { maxOf(it.amountAPaise, it.amountBPaise) }
        }
    }
    val maxCatPaise = remember(sortedDiffs) {
        sortedDiffs.maxOfOrNull { maxOf(it.amountAPaise, it.amountBPaise) }?.coerceAtLeast(1L) ?: 1L
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MonthPairSelectorCard(
            availableMonths = availableMonths,
            monthA = monthA,
            monthB = monthB,
            onSelectA = { monthA = it },
            onSelectB = { monthB = it },
            onSwap = {
                val tmp = monthA
                monthA = monthB
                monthB = tmp
            }
        )

        MonthCompareHeroCard(
            result = comparison,
            currencySymbol = currencySymbol
        )

        if (sortedDiffs.isNotEmpty()) {
            MonthCompareBarChartCard(
                diffs = sortedDiffs.take(6),
                shortA = comparison.shortA.substringBefore(" "),
                shortB = comparison.shortB.substringBefore(" "),
                currencySymbol = currencySymbol
            )
        }

        // Category breakdown header + sort pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "By Category (${sortedDiffs.size})",
                fontSize = LedgeKitTextStyles.Caption3.fontSize,
                fontWeight = FontWeight.Bold,
                color = cs.textPrimary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MonthCompareSort.entries.forEach { mode ->
                    val selected = sortMode == mode
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) TactileVelocityTokens.royalBlueCta else cs.surfacePrimary,
                        border = BorderStroke(1.dp, if (selected) TactileVelocityTokens.royalBlueCta else cs.borderPrimary),
                        modifier = Modifier.clickable { sortMode = mode }
                    ) {
                        Text(
                            text = mode.label,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            color = if (selected) Color.White else cs.textSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        if (sortedDiffs.isEmpty()) {
            LedgeKitCard(radius = 18.dp) {
                Text(
                    text = "No expenses recorded in ${comparison.shortA} or ${comparison.shortB}.",
                    fontSize = LedgeKitTextStyles.Caption4.fontSize,
                    color = cs.textSecondary,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            sortedDiffs.forEach { diff ->
                CategoryMonthDiffCard(
                    diff = diff,
                    shortA = comparison.shortA.substringBefore(" "),
                    shortB = comparison.shortB.substringBefore(" "),
                    maxCatPaise = maxCatPaise,
                    currencySymbol = currencySymbol,
                    isExpanded = expandedCatId == diff.categoryId,
                    onToggleExpand = {
                        expandedCatId = if (expandedCatId == diff.categoryId) null else diff.categoryId
                    }
                )
            }
        }
    }
}

@Composable
private fun MonthPairSelectorCard(
    availableMonths: List<YearMonth>,
    monthA: YearMonth,
    monthB: YearMonth,
    onSelectA: (YearMonth) -> Unit,
    onSelectB: (YearMonth) -> Unit,
    onSwap: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    var openA by remember { mutableStateOf(false) }
    var openB by remember { mutableStateOf(false) }

    LedgeKitCard(radius = 20.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MonthDropdownButton(
                    label = "Month A",
                    dotColor = TactileVelocityTokens.royalBlueCta,
                    selected = monthA,
                    options = availableMonths,
                    expanded = openA,
                    onExpandedChange = { openA = it },
                    onSelect = onSelectA,
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = onSwap,
                    modifier = Modifier
                        .padding(top = 14.dp)
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(cs.surfaceSecondary)
                ) {
                    Icon(
                        Icons.Default.SwapHoriz,
                        contentDescription = "Swap months",
                        tint = cs.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                MonthDropdownButton(
                    label = "Month B",
                    dotColor = CoreColors.Grayscale50,
                    selected = monthB,
                    options = availableMonths,
                    expanded = openB,
                    onExpandedChange = { openB = it },
                    onSelect = onSelectB,
                    modifier = Modifier.weight(1f)
                )
            }

            if (availableMonths.size >= 2) {
                val quickPairs = buildList {
                    add(availableMonths[0] to availableMonths[1])
                    if (availableMonths.size >= 3) add(availableMonths[1] to availableMonths[2])
                    if (availableMonths.size >= 4) add(availableMonths[2] to availableMonths[3])
                    if (availableMonths.size >= 4) add(availableMonths[0] to availableMonths[3])
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(quickPairs.size) { idx ->
                        val (a, b) = quickPairs[idx]
                        val active = monthA == a && monthB == b
                        val shortA = MonthComparisonEngine.formatShortMonth(a).substringBefore(" ")
                        val shortB = MonthComparisonEngine.formatShortMonth(b).substringBefore(" ")
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) TactileVelocityTokens.royalBlueCta.copy(alpha = 0.14f) else cs.surfaceSecondary,
                            border = BorderStroke(
                                1.dp,
                                if (active) TactileVelocityTokens.royalBlueCta else cs.borderPrimary
                            ),
                            modifier = Modifier.clickable {
                                onSelectA(a)
                                onSelectB(b)
                            }
                        ) {
                            Text(
                                text = "$shortA vs $shortB",
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) TactileVelocityTokens.royalBlueCta else cs.textSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthDropdownButton(
    label: String,
    dotColor: Color,
    selected: YearMonth,
    options: List<YearMonth>,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelect: (YearMonth) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = LedgeKitDesign.colors
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                fontSize = LedgeKitTextStyles.Micro.fontSize,
                fontWeight = FontWeight.SemiBold,
                color = cs.textSecondary
            )
        }
        Box {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = cs.surfaceSecondary,
                border = BorderStroke(1.dp, cs.borderPrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onExpandedChange(true) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = MonthComparisonEngine.formatShortMonth(selected),
                        fontSize = LedgeKitTextStyles.Caption4.fontSize,
                        fontWeight = FontWeight.Bold,
                        color = cs.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        Icons.Default.ArrowDropDown,
                        contentDescription = "Choose month",
                        tint = cs.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { onExpandedChange(false) }
            ) {
                options.forEach { ym ->
                    DropdownMenuItem(
                        text = { Text(MonthComparisonEngine.formatMonthLabel(ym)) },
                        onClick = {
                            onSelect(ym)
                            onExpandedChange(false)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun MonthCompareHeroCard(
    result: MonthComparisonResult,
    currencySymbol: String
) {
    val cs = LedgeKitDesign.colors
    val isSame = result.monthA == result.monthB
    val isHigher = result.deltaPaise > 0L
    val deltaColor = when {
        isSame || result.deltaPaise == 0L -> cs.textPrimary
        isHigher -> cs.textError
        else -> CoreColors.Green500
    }
    val deltaText = when {
        isSame -> "Same month"
        result.deltaPaise == 0L -> formatINR(0.0, currencySymbol)
        isHigher -> "+${formatINR(Money.fromPaise(abs(result.deltaPaise)), currencySymbol)}"
        else -> "-${formatINR(Money.fromPaise(abs(result.deltaPaise)), currencySymbol)}"
    }

    LedgeKitCard(radius = 20.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Net Difference (${result.shortA} vs ${result.shortB})",
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        color = cs.textSecondary,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = deltaText,
                        fontSize = LedgeKitTextStyles.Heading5.fontSize,
                        fontWeight = FontWeight.ExtraBold,
                        color = deltaColor
                    )
                }
                if (!isSame && result.deltaPaise != 0L) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = deltaColor.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "${if (isHigher) "↑" else "↓"} ${abs(result.deltaPercent)}%",
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.Bold,
                            color = deltaColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MonthSummarySubCard(
                    title = result.shortA,
                    dotColor = TactileVelocityTokens.royalBlueCta,
                    total = formatINR(Money.fromPaise(result.totalAPaise), currencySymbol),
                    subline = "${formatCompactINR(Money.fromPaise(result.dailyAvgAPaise), currencySymbol)}/day • ${result.txCountA} tx",
                    modifier = Modifier.weight(1f)
                )
                MonthSummarySubCard(
                    title = result.shortB,
                    dotColor = CoreColors.Grayscale50,
                    total = formatINR(Money.fromPaise(result.totalBPaise), currencySymbol),
                    subline = "${formatCompactINR(Money.fromPaise(result.dailyAvgBPaise), currencySymbol)}/day • ${result.txCountB} tx",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun MonthSummarySubCard(
    title: String,
    dotColor: Color,
    total: String,
    subline: String,
    modifier: Modifier = Modifier
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cs.surfaceSecondary,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(dotColor))
                Text(
                    text = title,
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.textSecondary
                )
            }
            Text(
                text = total,
                fontSize = LedgeKitTextStyles.Body3.fontSize,
                fontWeight = FontWeight.ExtraBold,
                color = cs.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subline,
                fontSize = LedgeKitTextStyles.Micro.fontSize,
                color = cs.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MonthCompareBarChartCard(
    diffs: List<CategoryMonthDiff>,
    shortA: String,
    shortB: String,
    currencySymbol: String
) {
    val cs = LedgeKitDesign.colors
    val colorA = TactileVelocityTokens.royalBlueCta
    val colorB = cs.textSecondary.copy(alpha = 0.4f)
    val gridColor = cs.borderPrimary.copy(alpha = 0.45f)
    val maxVal = diffs.maxOfOrNull { maxOf(it.amountAPaise, it.amountBPaise) }?.coerceAtLeast(100L)?.toFloat() ?: 100f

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
                    text = "Top Categories",
                    fontSize = LedgeKitTextStyles.Caption4.fontSize,
                    fontWeight = FontWeight.Bold,
                    color = cs.textPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "● $shortA",
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        color = colorA,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "● $shortB",
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        color = cs.textSecondary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(136.dp)
                    .clipToBounds()
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(136.dp)
                ) {
                    val padTop = 8.dp.toPx()
                    val padBottom = 6.dp.toPx()
                    val chartH = (size.height - padTop - padBottom).coerceAtLeast(1f)
                    for (step in 0..3) {
                        val y = padTop + chartH * (step / 3f)
                        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
                    }
                    val groupW = size.width / diffs.size.coerceAtLeast(1)
                    val barW = (groupW * 0.28f).coerceIn(8.dp.toPx(), 18.dp.toPx())
                    val gap = 4.dp.toPx()
                    val radius = CornerRadius(5.dp.toPx(), 5.dp.toPx())

                    diffs.forEachIndexed { idx, d ->
                        val cx = groupW * idx + groupW / 2f
                        val hA = ((d.amountAPaise / maxVal) * chartH).coerceIn(2.dp.toPx(), chartH)
                        val hB = ((d.amountBPaise / maxVal) * chartH).coerceIn(2.dp.toPx(), chartH)
                        drawRoundRect(
                            color = colorA,
                            topLeft = Offset(cx - barW - gap / 2f, padTop + chartH - hA),
                            size = Size(barW, hA),
                            cornerRadius = radius
                        )
                        drawRoundRect(
                            color = colorB,
                            topLeft = Offset(cx + gap / 2f, padTop + chartH - hB),
                            size = Size(barW, hB),
                            cornerRadius = radius
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                diffs.forEach { d ->
                    Text(
                        text = d.name.substringBefore(" ").take(8),
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        color = cs.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Text(
                text = "Peak category: ${formatCompactINR(Money.fromPaise(maxVal.toLong()), currencySymbol)}",
                fontSize = LedgeKitTextStyles.Micro.fontSize,
                color = cs.textSecondary
            )
        }
    }
}

@Composable
private fun CategoryMonthDiffCard(
    diff: CategoryMonthDiff,
    shortA: String,
    shortB: String,
    maxCatPaise: Long,
    currencySymbol: String,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    val isUp = diff.deltaPaise > 0L
    val isZero = diff.deltaPaise == 0L
    val badgeColor = when {
        isZero -> cs.textSecondary
        isUp -> cs.textError
        else -> CoreColors.Green500
    }
    val fracA = (diff.amountAPaise.toFloat() / maxCatPaise.toFloat()).coerceIn(0f, 1f)
    val fracB = (diff.amountBPaise.toFloat() / maxCatPaise.toFloat()).coerceIn(0f, 1f)

    LedgeKitCard(
        radius = 18.dp,
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .clickable(onClick = onToggleExpand)
    ) {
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
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CategoryIconBadge(
                        iconKey = diff.iconKey,
                        fallbackEmoji = "🏷️",
                        categoryName = diff.name,
                        size = 30.dp
                    )
                    Text(
                        text = diff.name,
                        fontSize = LedgeKitTextStyles.Caption3.fontSize,
                        fontWeight = FontWeight.Bold,
                        color = cs.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = badgeColor.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = if (isZero) {
                            "No change"
                        } else {
                            "${if (isUp) "+" else "-"}${formatCompactINR(Money.fromPaise(abs(diff.deltaPaise)), currencySymbol)} (${if (isUp) "+" else ""}${diff.deltaPercent}%)"
                        },
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            DualMonthBarRow(
                monthLabel = shortA,
                fraction = fracA,
                barColor = TactileVelocityTokens.royalBlueCta,
                amountText = formatINR(Money.fromPaise(diff.amountAPaise), currencySymbol),
                boldAmount = true
            )
            DualMonthBarRow(
                monthLabel = shortB,
                fraction = fracB,
                barColor = cs.textSecondary.copy(alpha = 0.45f),
                amountText = formatINR(Money.fromPaise(diff.amountBPaise), currencySymbol),
                boldAmount = false
            )

            if (isExpanded && diff.subcategoryDiffs.isNotEmpty()) {
                HorizontalDivider(color = cs.borderPrimary.copy(alpha = 0.55f))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    diff.subcategoryDiffs.forEach { sub ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = sub.name,
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                color = cs.textSecondary,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$shortA ${formatCompactINR(Money.fromPaise(sub.amountAPaise), currencySymbol)} · $shortB ${formatCompactINR(Money.fromPaise(sub.amountBPaise), currencySymbol)}",
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.textPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DualMonthBarRow(
    monthLabel: String,
    fraction: Float,
    barColor: Color,
    amountText: String,
    boldAmount: Boolean
) {
    val cs = LedgeKitDesign.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = monthLabel,
            fontSize = LedgeKitTextStyles.Micro.fontSize,
            color = cs.textSecondary,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(34.dp)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(7.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(cs.surfaceSecondary)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceAtLeast(if (fraction > 0f) 0.03f else 0f))
                    .height(7.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(barColor)
            )
        }
        Text(
            text = amountText,
            fontSize = LedgeKitTextStyles.Micro.fontSize,
            fontWeight = if (boldAmount) FontWeight.Bold else FontWeight.Medium,
            color = if (boldAmount) cs.textPrimary else cs.textSecondary
        )
    }
}
