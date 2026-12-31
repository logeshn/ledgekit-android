package com.ledgekit.app.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.SplitDaySpend
import com.ledgekit.app.data.SplitExpenseItem
import com.ledgekit.app.data.SplitGroupInsights
import com.ledgekit.app.data.SplitMemberInsight
import com.ledgekit.app.data.SplitPatternStat
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.D3Colors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.ui.components.TactileVelocityTokens
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun SplitGroupInsightsCard(
    groupId: String,
    insights: SplitGroupInsights,
    currencySymbol: String,
    onEditExpense: (SplitExpenseItem) -> Unit
) {
    if (insights.expenseCount == 0) return

    var expanded by rememberSaveable(groupId) { mutableStateOf(true) }
    val cs = LedgeKitDesign.colors

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header row (tap to expand/collapse)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(TactileVelocityTokens.royalBlueCta.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Insights,
                            contentDescription = null,
                            tint = TactileVelocityTokens.royalBlueCta,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "GROUP INSIGHTS",
                            color = TactileVelocityTokens.royalBlueCta,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        val topPayerText = insights.topPayer?.let {
                            "Top payer: ${it.name} (${it.paidPct.roundToInt()}%)"
                        } ?: "${insights.expenseCount} expenses"
                        Text(
                            text = "Avg ${formatINR(insights.avgPerExpense, currencySymbol)}/bill • $topPayerText",
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse insights" else "Expand insights",
                    tint = cs.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }

            if (expanded) {
                SplitInsightsKpiGrid(insights = insights, currencySymbol = currencySymbol)

                if (insights.memberInsights.isNotEmpty()) {
                    HorizontalDivider(color = cs.borderPrimary.copy(alpha = 0.6f))
                    SplitMemberContributionSection(
                        members = insights.memberInsights,
                        currencySymbol = currencySymbol
                    )
                }

                if (insights.splitPatterns.isNotEmpty()) {
                    HorizontalDivider(color = cs.borderPrimary.copy(alpha = 0.6f))
                    SplitPatternBreakdownSection(
                        patterns = insights.splitPatterns,
                        totalSpend = insights.totalSpend,
                        currencySymbol = currencySymbol
                    )
                }

                if (insights.dailySpend.isNotEmpty()) {
                    HorizontalDivider(color = cs.borderPrimary.copy(alpha = 0.6f))
                    SplitDailySpendSection(
                        days = insights.dailySpend,
                        currencySymbol = currencySymbol
                    )
                }

                if (insights.topExpenses.isNotEmpty()) {
                    HorizontalDivider(color = cs.borderPrimary.copy(alpha = 0.6f))
                    SplitTopExpensesSection(
                        expenses = insights.topExpenses,
                        totalSpend = insights.totalSpend,
                        currencySymbol = currencySymbol,
                        onEditExpense = onEditExpense
                    )
                }

                SplitQuickHighlightsSection(
                    insights = insights,
                    currencySymbol = currencySymbol
                )
            }
        }
    }
}

@Composable
private fun SplitInsightsKpiGrid(
    insights: SplitGroupInsights,
    currencySymbol: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SplitKpiTile(
                label = "Avg / Expense",
                value = formatINR(insights.avgPerExpense, currencySymbol),
                sub = "${insights.expenseCount} bills total",
                accent = TactileVelocityTokens.royalBlueCta,
                modifier = Modifier.weight(1f)
            )
            SplitKpiTile(
                label = "Avg / Person",
                value = formatINR(insights.avgPerMember, currencySymbol),
                sub = "${insights.memberInsights.size} members",
                accent = CoreColors.Primary400,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val maxExp = insights.largestExpense
            SplitKpiTile(
                label = "Biggest Bill",
                value = maxExp?.let { formatINR(it.amount, currencySymbol) } ?: "—",
                sub = maxExp?.title ?: "No bills",
                accent = CoreColors.Yellow700,
                modifier = Modifier.weight(1f)
            )
            val settledLabel = if (insights.settlementProgressPct >= 100) "All settled" else "${insights.settlementProgressPct}% settled"
            val settledSub = if (insights.settlementCount > 0) {
                "${insights.settlementCount} settled (${formatINR(insights.settledAmount, currencySymbol)})"
            } else if (insights.remainingDebt > 0.5) {
                "${formatINR(insights.remainingDebt, currencySymbol)} pending"
            } else {
                "Nothing owed"
            }
            SplitKpiTile(
                label = "Settlement",
                value = settledLabel,
                sub = settledSub,
                accent = if (insights.settlementProgressPct >= 100) CoreColors.Green600 else CoreColors.Green500,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SplitKpiTile(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = cs.surfaceSecondary.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, cs.borderPrimary.copy(alpha = 0.8f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                color = cs.textSecondary,
                fontSize = LedgeKitTextStyles.Micro.fontSize,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
            Text(
                text = value,
                color = accent,
                fontSize = LedgeKitTextStyles.Body3.fontSize,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sub,
                color = cs.textSecondary,
                fontSize = LedgeKitTextStyles.Micro.fontSize,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SplitMemberContributionSection(
    members: List<SplitMemberInsight>,
    currencySymbol: String
) {
    val cs = LedgeKitDesign.colors
    val maxVal = members.maxOfOrNull { maxOf(it.totalPaid, it.totalShare) }?.coerceAtLeast(1.0) ?: 1.0

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "PAID VS FAIR SHARE",
                color = cs.textSecondary,
                fontSize = LedgeKitTextStyles.Micro.fontSize,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegendDot(color = TactileVelocityTokens.royalBlueCta, label = "Paid")
                LegendDot(color = CoreColors.Yellow500, label = "Share")
            }
        }

        members.forEach { m ->
            val paidFrac = (m.totalPaid / maxVal).toFloat().coerceIn(0f, 1f)
            val shareFrac = (m.totalShare / maxVal).toFloat().coerceIn(0f, 1f)
            val netColor = when {
                m.netBalance > 0.5 -> cs.textSuccess
                m.netBalance < -0.5 -> cs.textError
                else -> cs.textSecondary
            }
            val netText = when {
                m.netBalance > 0.5 -> "+${formatINR(m.netBalance, currencySymbol)}"
                m.netBalance < -0.5 -> "-${formatINR(abs(m.netBalance), currencySymbol)}"
                else -> "Settled"
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${m.name} (${m.paidCount} ${if (m.paidCount == 1) "bill" else "bills"})",
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = netText,
                        color = netColor,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Paid bar
                InsightMetricBar(
                    fraction = paidFrac,
                    barColor = TactileVelocityTokens.royalBlueCta,
                    valueText = "Paid ${formatINR(m.totalPaid, currencySymbol)} (${m.paidPct.roundToInt()}%)"
                )
                // Fair share bar
                InsightMetricBar(
                    fraction = shareFrac,
                    barColor = CoreColors.Yellow500,
                    valueText = "Share ${formatINR(m.totalShare, currencySymbol)} (${m.sharePct.roundToInt()}%)"
                )
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            color = LedgeKitDesign.colors.textSecondary,
            fontSize = LedgeKitTextStyles.Micro.fontSize
        )
    }
}

@Composable
private fun InsightMetricBar(
    fraction: Float,
    barColor: Color,
    valueText: String
) {
    val cs = LedgeKitDesign.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(cs.surfaceSecondary)
        ) {
            if (fraction > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(fraction.coerceAtLeast(0.03f))
                        .clip(RoundedCornerShape(999.dp))
                        .background(barColor)
                )
            }
        }
        Text(
            text = valueText,
            color = cs.textSecondary,
            fontSize = LedgeKitTextStyles.Micro.fontSize,
            maxLines = 1
        )
    }
}

@Composable
private fun SplitPatternBreakdownSection(
    patterns: List<SplitPatternStat>,
    totalSpend: Double,
    currencySymbol: String
) {
    val cs = LedgeKitDesign.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "SPLIT PATTERNS",
            color = cs.textSecondary,
            fontSize = LedgeKitTextStyles.Micro.fontSize,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            patterns.forEach { stat ->
                val pct = if (totalSpend > 0.0) ((stat.amount / totalSpend) * 100.0).roundToInt() else 0
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = cs.surfaceSecondary.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, cs.borderPrimary.copy(alpha = 0.7f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stat.label,
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = formatINR(stat.amount, currencySymbol),
                            color = cs.textPrimary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        Text(
                            text = "${stat.count} • $pct%",
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SplitDailySpendSection(
    days: List<SplitDaySpend>,
    currencySymbol: String
) {
    val cs = LedgeKitDesign.colors
    val maxDayAmt = days.maxOfOrNull { it.amount }?.coerceAtLeast(1.0) ?: 1.0
    val peakKey = if (days.size >= 2) days.maxByOrNull { it.amount }?.dayKey else null

    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Default.BarChart,
                contentDescription = null,
                tint = cs.textSecondary,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = "DAILY SPEND (${days.size} ${if (days.size == 1) "DAY" else "DAYS"})",
                color = cs.textSecondary,
                fontSize = LedgeKitTextStyles.Micro.fontSize,
                fontWeight = FontWeight.SemiBold
            )
        }

        days.take(6).forEach { day ->
            val frac = (day.amount / maxDayAmt).toFloat().coerceIn(0.05f, 1f)
            val isPeak = day.dayKey == peakKey
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = day.label,
                    color = if (isPeak) cs.textPrimary else cs.textSecondary,
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    fontWeight = if (isPeak) FontWeight.SemiBold else FontWeight.Medium,
                    modifier = Modifier.width(48.dp)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(cs.surfaceSecondary)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(frac)
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (isPeak) D3Colors.SignalBright else TactileVelocityTokens.royalBlueCta.copy(alpha = 0.72f))
                    )
                }
                Text(
                    text = "${formatINR(day.amount, currencySymbol)} (${day.count})",
                    color = cs.textPrimary,
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun SplitTopExpensesSection(
    expenses: List<SplitExpenseItem>,
    totalSpend: Double,
    currencySymbol: String,
    onEditExpense: (SplitExpenseItem) -> Unit
) {
    val cs = LedgeKitDesign.colors
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(
            text = "TOP EXPENSES",
            color = cs.textSecondary,
            fontSize = LedgeKitTextStyles.Micro.fontSize,
            fontWeight = FontWeight.SemiBold
        )
        expenses.forEachIndexed { index, exp ->
            val pct = if (totalSpend > 0.0) ((exp.amount / totalSpend) * 100.0).roundToInt() else 0
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onEditExpense(exp) }
                    .padding(vertical = 3.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(TactileVelocityTokens.royalBlueCta.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${index + 1}",
                            color = TactileVelocityTokens.royalBlueCta,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = exp.title,
                            color = cs.textPrimary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Paid by ${exp.paidBy} • ${DateTimeFormatters.formatDayMonth(exp.dateMillis)}",
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            maxLines = 1
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatINR(exp.amount, currencySymbol),
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "$pct% of total",
                        color = cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Micro.fontSize
                    )
                }
            }
        }
    }
}

@Composable
private fun SplitQuickHighlightsSection(
    insights: SplitGroupInsights,
    currencySymbol: String
) {
    val cs = LedgeKitDesign.colors
    val highlights = buildList {
        insights.topPayer?.let { p ->
            add("${p.name} fronted ${p.paidPct.roundToInt()}% of spend (${p.paidCount} ${if (p.paidCount == 1) "bill" else "bills"})")
        }
        insights.highestShareMember?.let { s ->
            if (s.name != insights.topPayer?.name || insights.memberInsights.size > 1) {
                add("Highest share: ${s.name} (${formatINR(s.totalShare, currencySymbol)}, ${s.sharePct.roundToInt()}%)")
            }
        }
        val minExp = insights.smallestExpense
        val maxExp = insights.largestExpense
        if (minExp != null && maxExp != null && minExp.id != maxExp.id) {
            add("Bill range: ${formatINR(minExp.amount, currencySymbol)} (${minExp.title}) – ${formatINR(maxExp.amount, currencySymbol)} (${maxExp.title})")
        }
    }
    if (highlights.isEmpty()) return

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = cs.surfaceSecondary.copy(alpha = 0.65f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            highlights.forEach { line ->
                Text(
                    text = "• $line",
                    color = cs.textSecondary,
                    fontSize = LedgeKitTextStyles.Micro.fontSize
                )
            }
        }
    }
}
