package com.ledgekit.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.AnalyticsComparisonEngine
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.DailySpendCell
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.ui.components.CategoryIconBadge
import com.ledgekit.app.ui.components.LedgeKitCard
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

@Composable
internal fun SpendingHeatmapCard(
    transactions: List<TransactionEntity>,
    month: YearMonth,
    currencySymbol: String
) {
    val cs = LedgeKitDesign.colors
    val heatmap = remember(transactions, month) {
        AnalyticsComparisonEngine.computeMonthlyHeatmap(transactions, month)
    }
    var selectedCell by remember(month) { mutableStateOf<DailySpendCell?>(null) }
    val monthLabel = remember(month) {
        "${month.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())} ${month.year}"
    }

    LedgeKitCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Spending Heatmap",
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Body3.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "$monthLabel • ${heatmap.activeDays} active days • Avg ${formatINR(Money.fromPaise(heatmap.averageActiveDayPaise), currencySymbol)}/day",
                        color = cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Micro.fontSize
                    )
                }
            }

            // Mon..Sun header
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("M", "T", "W", "T", "F", "S", "S").forEach { d ->
                    Text(
                        text = d,
                        color = cs.textTertiary,
                        fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Calendar grid
            val totalSlots = heatmap.firstDayOffset + heatmap.cells.size
            val weeks = (totalSlots + 6) / 7
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (w in 0 until weeks) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (dow in 0 until 7) {
                            val idx = w * 7 + dow - heatmap.firstDayOffset
                            if (idx !in heatmap.cells.indices) {
                                Box(modifier = Modifier.weight(1f).aspectRatio(1f))
                            } else {
                                val cell = heatmap.cells[idx]
                                val isSel = selectedCell?.dayOfMonth == cell.dayOfMonth
                                val bgColor = when {
                                    cell.spentPaise <= 0L -> cs.surfaceSecondary
                                    cell.intensity >= 0.75f -> CoreColors.Red500.copy(alpha = 0.85f)
                                    cell.intensity >= 0.45f -> CoreColors.Yellow500.copy(alpha = 0.75f)
                                    else -> TactileVelocityTokens.royalBlueCta.copy(alpha = 0.35f + cell.intensity * 0.45f)
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = bgColor,
                                    border = if (isSel) BorderStroke(1.5.dp, cs.textPrimary) else null,
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .clickable { selectedCell = if (isSel) null else cell }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = cell.dayOfMonth.toString(),
                                            color = if (cell.spentPaise > 0L && cell.intensity >= 0.45f) Color.White else cs.textPrimary,
                                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                                            fontWeight = if (cell.spentPaise > 0L) FontWeight.SemiBold else FontWeight.Normal
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = selectedCell != null) {
                selectedCell?.let { cell ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cs.surfaceSecondary,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$monthLabel ${cell.dayOfMonth} • ${cell.txCount} txns",
                                color = cs.textPrimary,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = formatINR(Money.fromPaise(cell.spentPaise), currencySymbol),
                                color = if (cell.spentPaise > 0L) CoreColors.Red500 else cs.textSecondary,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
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
internal fun MonthOverMonthComparisonCard(
    transactions: List<TransactionEntity>,
    categories: List<CategoryEntity>,
    currentMonth: YearMonth,
    currencySymbol: String
) {
    val cs = LedgeKitDesign.colors
    var showSubcategories by remember { mutableStateOf(false) }
    val deltas = remember(transactions, categories, currentMonth, showSubcategories) {
        AnalyticsComparisonEngine.computeMonthOverMonthDeltas(
            transactions = transactions,
            categories = categories,
            currentMonth = currentMonth,
            includeSubcategories = showSubcategories
        )
    }
    if (deltas.isEmpty()) return

    val curLabel = currentMonth.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())
    val prevLabel = currentMonth.minusMonths(1).month.getDisplayName(TextStyle.SHORT, Locale.getDefault())
    val catById = remember(categories) { categories.associateBy { it.id } }

    LedgeKitCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$curLabel vs $prevLabel",
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Body3.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Biggest month-over-month shifts",
                        color = cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Micro.fontSize
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = cs.surfaceSecondary,
                    modifier = Modifier.clickable { showSubcategories = !showSubcategories }
                ) {
                    Text(
                        text = if (showSubcategories) "Subcategories" else "Categories",
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            deltas.take(8).forEach { row ->
                val isIncrease = row.deltaPaise > 0L
                val deltaColor = if (isIncrease) CoreColors.Red500 else CoreColors.Green600
                val sign = if (isIncrease) "+" else "-"
                val pctStr = row.deltaPercent?.let {
                    val rounded = abs(it).toInt()
                    " ($sign$rounded%)"
                } ?: " (New)"

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CategoryIconBadge(
                        iconKey = catById[row.categoryId]?.iconKey,
                        fallbackEmoji = row.emoji,
                        size = 28.dp,
                        emojiFontSize = 16.sp,
                        categoryName = row.name,
                        parentName = row.parentName,
                        isIncome = false
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = row.name,
                            color = cs.textPrimary,
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$prevLabel: ${formatINR(Money.fromPaise(row.previousPaise), currencySymbol)} → $curLabel: ${formatINR(Money.fromPaise(row.currentPaise), currencySymbol)}",
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Micro.fontSize
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = deltaColor.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = "$sign${formatINR(Money.fromPaise(abs(row.deltaPaise)), currencySymbol)}$pctStr",
                            color = deltaColor,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun TagSpendBreakdownCard(
    transactions: List<TransactionEntity>,
    currencySymbol: String
) {
    val cs = LedgeKitDesign.colors
    val items = remember(transactions) {
        AnalyticsComparisonEngine.computeTagSpendBreakdown(transactions)
    }
    if (items.isEmpty()) return
    val maxPaise = items.first().totalPaise.coerceAtLeast(1L)

    LedgeKitCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Column {
                Text(
                    text = "Spend by Tag",
                    color = cs.textPrimary,
                    fontSize = LedgeKitTextStyles.Body3.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${items.size} active #tags in this period",
                    color = cs.textSecondary,
                    fontSize = LedgeKitTextStyles.Micro.fontSize
                )
            }

            items.take(10).forEach { item ->
                val ratio = (item.totalPaise.toDouble() / maxPaise.toDouble()).toFloat().coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "#${item.tag} (${item.txCount})",
                            color = cs.textPrimary,
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${formatINR(Money.fromPaise(item.totalPaise), currencySymbol)} • ${item.sharePercent.toInt()}%",
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    LinearProgressIndicator(
                        progress = { ratio },
                        color = TactileVelocityTokens.royalBlueCta,
                        trackColor = cs.surfaceSecondary,
                        drawStopIndicator = {},
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )
                }
            }
        }
    }
}
