package com.ledgekit.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.WaistDeltaRow
import com.ledgekit.app.data.WaistInsightsSummary
import com.ledgekit.app.data.WeightTrackerStore
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.WeightAnalytics
import com.ledgekit.app.data.WeightEntry
import com.ledgekit.app.data.WeightPersonProfile
import com.ledgekit.app.data.WeightSwingPoint
import com.ledgekit.app.data.WeightTransferHelper
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import kotlin.math.abs
import kotlin.math.max

private fun fmtKg(v: Double): String = "${Money.formatNumber(v, maxDecimals = 2, grouped = false)} kg"

private fun fmtSignedKg(v: Double): String {
    val clean = Money.formatNumber(abs(v), maxDecimals = 2, grouped = false)
    return when {
        abs(v) < 0.005 -> "0 kg"
        v > 0.0 -> "+$clean kg"
        else -> "-$clean kg"
    }
}

@Composable
internal fun WeightInsightsContent(
    analytics: WeightAnalytics,
    selectedProfile: WeightPersonProfile,
    rangeDays: Int,
    onSelectRange: (Int) -> Unit,
    accent: Color,
    accentSoft: Color
) {
    val cs = LedgeKitDesign.colors
    val context = LocalContext.current
    val insights = remember(analytics.entriesAsc) {
        WeightTransferHelper.computeInsights(analytics.entriesAsc)
    }
    val waistInsights = remember(analytics.entriesAsc, selectedProfile.heightCm) {
        WeightTransferHelper.computeWaistInsights(analytics.entriesAsc, selectedProfile.heightCm)
    }
    var showWaistDetails by rememberSaveable { mutableStateOf(false) }
    var useInches by remember { mutableStateOf(WeightTrackerStore.isWaistUnitInches(context)) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Range Filter Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("All" to 0, "30D" to 30, "90D" to 90, "1Y" to 365).forEach { (label, days) ->
                val sel = rangeDays == days
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (sel) accentSoft else cs.surfaceSecondary,
                    modifier = Modifier
                        .weight(1f)
                        .height(30.dp)
                        .clickable { onSelectRange(days) }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            color = if (sel) accent else cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        if (analytics.entryCount == 0) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = cs.surfacePrimary,
                border = BorderStroke(1.dp, cs.borderPrimary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Log or import weight entries to unlock trend, swing, and monthly insights.",
                    color = cs.textSecondary,
                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                    modifier = Modifier.padding(20.dp)
                )
            }
            return
        }

        // 1. Trend & Pace Card (Actual vs 3-Log Moving Trend + Goal)
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = cs.surfacePrimary,
            border = BorderStroke(1.dp, cs.borderPrimary),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Trend & pace",
                            color = cs.textPrimary,
                            fontSize = LedgeKitTextStyles.Body3.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        val spanLabel = if (analytics.entriesAsc.size >= 2) {
                            "${DateTimeFormatters.formatDayMonth(analytics.entriesAsc.first().dateMillis)} – " +
                                DateTimeFormatters.formatDayMonth(analytics.entriesAsc.last().dateMillis)
                        } else {
                            "Add 2+ weigh-ins for pace"
                        }
                        Text(
                            text = spanLabel,
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize
                        )
                    }
                    analytics.totalChangeKg?.let { chg ->
                        if (analytics.entryCount >= 2) {
                            val isLoss = chg <= 0.0
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isLoss) cs.surfaceSuccessSubtle else cs.surfaceWarningSubtle
                            ) {
                                Text(
                                    text = fmtSignedKg(chg),
                                    color = if (isLoss) cs.textSuccess else cs.textWarning,
                                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                // 3 Compact Pace Tiles
                val toGoalText = if (selectedProfile.goalWeightKg > 0.0 && analytics.currentWeightKg != null) {
                    val diff = abs(analytics.currentWeightKg - selectedProfile.goalWeightKg)
                    fmtKg(diff)
                } else {
                    "—"
                }
                val paceText = insights.weeklyPaceKg?.let { p ->
                    val prefix = if (p > 0.0) "+" else ""
                    "$prefix${Money.formatNumber(p, maxDecimals = 2, grouped = false)}/wk"
                } ?: "—"
                val cadenceText = insights.avgGapDays?.let {
                    "${Money.formatNumber(it, maxDecimals = 1, grouped = false)} d"
                } ?: "—"

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InsightMiniMetric("Weekly pace", paceText, Modifier.weight(1f))
                    InsightMiniMetric("To goal", toGoalText, Modifier.weight(1f))
                    InsightMiniMetric("Avg cadence", cadenceText, Modifier.weight(1f))
                }

                WeightMovingTrendCanvas(
                    entriesAsc = analytics.entriesAsc,
                    movingAvgAsc = insights.movingAvgAsc,
                    goalWeightKg = selectedProfile.goalWeightKg,
                    accent = accent
                )
            }
        }

        // 2. Weigh-in Swings Bar Chart Card
        if (insights.deltas.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = cs.surfacePrimary,
                border = BorderStroke(1.dp, cs.borderPrimary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Weigh-in swings",
                                color = cs.textPrimary,
                                fontSize = LedgeKitTextStyles.Body3.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Change between consecutive weigh-ins",
                                color = cs.textSecondary,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = cs.surfaceSecondary
                        ) {
                            Text(
                                text = "kg delta",
                                color = cs.textSecondary,
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    WeightSwingsBarCanvas(deltas = insights.deltas)
                }
            }
        }

        // 3. Weight Spread Card (Lowest -> Average -> Current -> Highest)
        if (analytics.lowestWeightKg != null && analytics.highestWeightKg != null &&
            analytics.averageWeightKg != null && analytics.currentWeightKg != null
        ) {
            val low = analytics.lowestWeightKg
            val high = analytics.highestWeightKg
            val avg = analytics.averageWeightKg
            val cur = analytics.currentWeightKg
            val swing = high - low
            val span = max(0.1, swing)
            val avgFrac = ((avg - low) / span).toFloat().coerceIn(0.04f, 0.96f)
            val curFrac = ((cur - low) / span).toFloat().coerceIn(0.04f, 0.96f)

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = cs.surfacePrimary,
                border = BorderStroke(1.dp, cs.borderPrimary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Weight spread",
                                color = cs.textPrimary,
                                fontSize = LedgeKitTextStyles.Body3.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Where you sit between lowest & highest",
                                color = cs.textSecondary,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize
                            )
                        }
                        Surface(shape = RoundedCornerShape(999.dp), color = cs.surfaceSecondary) {
                            Text(
                                text = "${Money.formatNumber(swing, maxDecimals = 2, grouped = false)} kg swing",
                                color = cs.textSecondary,
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(22.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        val trackW = maxWidth
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(cs.surfaceSecondarySubtle)
                        )
                        Box(
                            modifier = Modifier
                                .offset(x = (trackW * avgFrac - 5.dp).coerceAtLeast(0.dp))
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(cs.textTertiary)
                        )
                        Box(
                            modifier = Modifier
                                .offset(x = (trackW * curFrac - 8.dp).coerceAtLeast(0.dp))
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(accent)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Lowest", color = cs.textTertiary, fontSize = LedgeKitTextStyles.Micro.fontSize)
                            Text(fmtKg(low), color = cs.textSuccess, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Average", color = cs.textTertiary, fontSize = LedgeKitTextStyles.Micro.fontSize)
                            Text(fmtKg(avg), color = cs.textPrimary, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Highest", color = cs.textTertiary, fontSize = LedgeKitTextStyles.Micro.fontSize)
                            Text(fmtKg(high), color = cs.textWarning, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // 4. Monthly Summary Card
        if (insights.monthlySummaries.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = cs.surfacePrimary,
                border = BorderStroke(1.dp, cs.borderPrimary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Monthly summary",
                            color = cs.textPrimary,
                            fontSize = LedgeKitTextStyles.Body3.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Avg • Min–Max",
                            color = cs.textTertiary,
                            fontSize = LedgeKitTextStyles.Micro.fontSize
                        )
                    }
                    insights.monthlySummaries.forEachIndexed { idx, m ->
                        if (idx > 0) {
                            HorizontalDivider(
                                color = cs.borderPrimary,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = m.label,
                                    color = cs.textPrimary,
                                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${m.count} ${if (m.count == 1) "log" else "logs"} • " +
                                        "${Money.formatNumber(m.minKg, 2, false)}–${Money.formatNumber(m.maxKg, 2, false)} kg",
                                    color = cs.textTertiary,
                                    fontSize = LedgeKitTextStyles.Micro.fontSize
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "${fmtKg(m.avgKg)} avg",
                                    color = cs.textPrimary,
                                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (m.count >= 2) {
                                    Text(
                                        text = fmtSignedKg(m.netKg),
                                        color = if (m.netKg <= 0.0) cs.textSuccess else cs.textWarning,
                                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                } else {
                                    Text(
                                        text = "Single log",
                                        color = cs.textTertiary,
                                        fontSize = LedgeKitTextStyles.Micro.fontSize
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Milestones & Cadence Card
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = cs.surfacePrimary,
            border = BorderStroke(1.dp, cs.borderPrimary),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Milestones & cadence",
                    color = cs.textPrimary,
                    fontSize = LedgeKitTextStyles.Body3.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MilestoneTile(
                        label = "Best drop",
                        value = insights.bestDrop?.let { fmtSignedKg(it.diffKg) } ?: "—",
                        sub = insights.bestDrop?.let { DateTimeFormatters.formatDayMonthYear(it.dateMillis) } ?: "None yet",
                        valueColor = cs.textSuccess,
                        modifier = Modifier.weight(1f)
                    )
                    MilestoneTile(
                        label = "Biggest jump",
                        value = insights.worstJump?.let { fmtSignedKg(it.diffKg) } ?: "—",
                        sub = insights.worstJump?.let { DateTimeFormatters.formatDayMonthYear(it.dateMillis) } ?: "None yet",
                        valueColor = cs.textError,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MilestoneTile(
                        label = "Downward streak",
                        value = "${insights.longestDownStreak} ${if (insights.longestDownStreak == 1) "drop" else "drops"}",
                        sub = "Consecutive logs",
                        valueColor = accent,
                        modifier = Modifier.weight(1f)
                    )
                    MilestoneTile(
                        label = "Above lowest",
                        value = insights.aboveLowestKg?.let { fmtKg(it) } ?: "—",
                        sub = analytics.lowestWeightKg?.let { "Floor ${fmtKg(it)}" } ?: "—",
                        valueColor = cs.textWarning,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 6. Private Waist Measurements Card (Hidden by default)
        WaistInsightsDrawerCard(
            waistInsights = waistInsights,
            expanded = showWaistDetails,
            useInches = useInches,
            accent = accent,
            onToggleExpanded = { showWaistDetails = !showWaistDetails },
            onSwitchUnit = { nextInches ->
                useInches = nextInches
                WeightTrackerStore.setWaistUnitInches(context, nextInches)
            }
        )
    }
}

@Composable
private fun InsightMiniMetric(label: String, value: String, modifier: Modifier = Modifier) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cs.surfacePrimarySubtle,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                color = cs.textTertiary,
                fontSize = LedgeKitTextStyles.Micro.fontSize,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                color = cs.textPrimary,
                fontSize = LedgeKitTextStyles.Body6.fontSize,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MilestoneTile(
    label: String,
    value: String,
    sub: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surfacePrimarySubtle,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(label, color = cs.textTertiary, fontSize = LedgeKitTextStyles.Micro.fontSize)
            Text(value, color = valueColor, fontSize = LedgeKitTextStyles.Body3.fontSize, fontWeight = FontWeight.SemiBold)
            Text(sub, color = cs.textTertiary, fontSize = LedgeKitTextStyles.Micro.fontSize, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun WeightMovingTrendCanvas(
    entriesAsc: List<WeightEntry>,
    movingAvgAsc: List<Double>,
    goalWeightKg: Double,
    accent: Color
) {
    val cs = LedgeKitDesign.colors
    if (entriesAsc.size < 2) {
        Text(
            text = "Log at least 2 entries to see actual vs 3-log moving trend.",
            color = cs.textSecondary,
            fontSize = LedgeKitTextStyles.Caption5.fontSize
        )
        return
    }
    val gridColor = cs.borderPrimary
    val trendColor = cs.textSuccess
    val goalColor = cs.textWarning
    val dotCenter = cs.surfacePrimary

    val allVals = entriesAsc.map { it.weightKg } +
        movingAvgAsc +
        if (goalWeightKg > 0.0) listOf(goalWeightKg) else emptyList()
    val minVal = (allVals.minOrNull()?.minus(1.0) ?: 0.0).coerceAtLeast(0.0)
    val maxVal = allVals.maxOrNull()?.plus(1.0) ?: 100.0
    val span = (maxVal - minVal).coerceAtLeast(1.0)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
        ) {
            val w = size.width
            val h = size.height
            val padX = 10f
            val padY = 12f
            val usableW = (w - padX * 2).coerceAtLeast(1f)
            val usableH = (h - padY * 2).coerceAtLeast(1f)

            for (i in 0..2) {
                val gy = padY + usableH * (i / 2f)
                drawLine(color = gridColor, start = Offset(padX, gy), end = Offset(w - padX, gy), strokeWidth = 1.5f)
            }

            if (goalWeightKg > 0.0) {
                val gNorm = ((goalWeightKg - minVal) / span).toFloat().coerceIn(0f, 1f)
                val gy = padY + (1f - gNorm) * usableH
                drawLine(
                    color = goalColor.copy(alpha = 0.65f),
                    start = Offset(padX, gy),
                    end = Offset(w - padX, gy),
                    strokeWidth = 2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                )
            }

            val coords = entriesAsc.mapIndexed { idx, e ->
                val x = padX + (idx.toFloat() / (entriesAsc.size - 1).coerceAtLeast(1)) * usableW
                val norm = ((e.weightKg - minVal) / span).toFloat().coerceIn(0f, 1f)
                Offset(x, padY + (1f - norm) * usableH)
            }

            val fillPath = Path().apply {
                moveTo(coords.first().x, h - padY)
                coords.forEach { lineTo(it.x, it.y) }
                lineTo(coords.last().x, h - padY)
                close()
            }
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(listOf(accent.copy(alpha = 0.16f), accent.copy(alpha = 0.0f)))
            )

            val actualPath = Path().apply {
                moveTo(coords.first().x, coords.first().y)
                for (i in 1 until coords.size) lineTo(coords[i].x, coords[i].y)
            }
            drawPath(path = actualPath, color = accent, style = Stroke(width = 4.5f, cap = StrokeCap.Round))

            if (movingAvgAsc.size == entriesAsc.size) {
                val avgPath = Path().apply {
                    movingAvgAsc.forEachIndexed { idx, avgW ->
                        val x = padX + (idx.toFloat() / (movingAvgAsc.size - 1).coerceAtLeast(1)) * usableW
                        val norm = ((avgW - minVal) / span).toFloat().coerceIn(0f, 1f)
                        val y = padY + (1f - norm) * usableH
                        if (idx == 0) moveTo(x, y) else lineTo(x, y)
                    }
                }
                drawPath(
                    path = avgPath,
                    color = trendColor,
                    style = Stroke(
                        width = 3.5f,
                        cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                    )
                )
            }

            coords.forEachIndexed { idx, pt ->
                drawCircle(color = dotCenter, radius = if (idx == coords.lastIndex) 8f else 5.5f, center = pt)
                drawCircle(color = accent, radius = if (idx == coords.lastIndex) 5.5f else 3.5f, center = pt)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Blue: Actual", color = accent, fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = FontWeight.SemiBold)
            Text("Green: 3-log trend", color = cs.textSuccess, fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = FontWeight.SemiBold)
            if (goalWeightKg > 0.0) {
                Text("Goal ${fmtKg(goalWeightKg)}", color = cs.textWarning, fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun WeightSwingsBarCanvas(deltas: List<WeightSwingPoint>) {
    val cs = LedgeKitDesign.colors
    val recent = deltas.takeLast(12)
    val maxAbs = recent.maxOfOrNull { abs(it.diffKg) }?.coerceAtLeast(0.5) ?: 1.0
    val lossColor = cs.textSuccess
    val gainColor = cs.textError
    val neutralColor = cs.textTertiary
    val axisColor = cs.borderPrimary

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
        ) {
            val w = size.width
            val h = size.height
            val midY = h / 2f
            val maxBarH = (h / 2f) - 10f

            drawLine(
                color = axisColor,
                start = Offset(0f, midY),
                end = Offset(w, midY),
                strokeWidth = 2f
            )

            val slotW = w / recent.size.coerceAtLeast(1)
            val barW = (slotW * 0.56f).coerceIn(10f, 36f)
            recent.forEachIndexed { idx, pt ->
                val cx = slotW * idx + slotW / 2f
                val left = cx - barW / 2f
                val ratio = (abs(pt.diffKg) / maxAbs).toFloat().coerceIn(0.06f, 1f)
                val barH = if (abs(pt.diffKg) < 0.005) 4f else (ratio * maxBarH).coerceAtLeast(6f)
                val top = if (pt.diffKg >= 0.0) midY - barH else midY
                val color = when {
                    pt.diffKg < 0.0 -> lossColor
                    pt.diffKg > 0.0 -> gainColor
                    else -> neutralColor
                }
                drawRoundRect(
                    color = color,
                    topLeft = Offset(left, top),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(6f, 6f)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(recent.first().dateLabel, color = cs.textTertiary, fontSize = LedgeKitTextStyles.Micro.fontSize)
            Text("Green: drop • Red: gain", color = cs.textTertiary, fontSize = LedgeKitTextStyles.Micro.fontSize)
            Text(recent.last().dateLabel, color = cs.textTertiary, fontSize = LedgeKitTextStyles.Micro.fontSize)
        }
    }
}

private fun fmtWaist(cm: Double, useInches: Boolean): String {
    val value = if (useInches) WeightTrackerStore.cmToInches(cm) else cm
    val unit = if (useInches) "in" else "cm"
    return "${Money.formatNumber(value, maxDecimals = 1, grouped = false)} $unit"
}

private fun fmtSignedWaist(diffCm: Double, useInches: Boolean): String {
    val value = if (useInches) WeightTrackerStore.cmToInches(diffCm) else diffCm
    val unit = if (useInches) "in" else "cm"
    val clean = Money.formatNumber(abs(value), maxDecimals = 1, grouped = false)
    return when {
        abs(value) < 0.05 -> "0 $unit"
        value > 0.0 -> "+$clean $unit"
        else -> "-$clean $unit"
    }
}

@Composable
private fun WaistInsightsDrawerCard(
    waistInsights: WaistInsightsSummary,
    expanded: Boolean,
    useInches: Boolean,
    accent: Color,
    onToggleExpanded: () -> Unit,
    onSwitchUnit: (Boolean) -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleExpanded() },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Waist measurements",
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Body3.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    val sub = if (waistInsights.entryCount > 0) {
                        val unitLabel = if (waistInsights.entryCount == 1) "entry" else "entries"
                        "Private • ${waistInsights.entryCount} $unitLabel saved • Tap to view differences"
                    } else {
                        "Private • Optional • Log via + Log Weight"
                    }
                    Text(
                        text = sub,
                        color = cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = cs.surfaceSecondary,
                    border = BorderStroke(1.dp, cs.borderPrimary)
                ) {
                    Text(
                        text = if (expanded) "Hide ▴" else "Show ▾",
                        color = if (expanded) accent else cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                WaistInsightsExpandedBody(
                    waistInsights = waistInsights,
                    useInches = useInches,
                    accent = accent,
                    onSwitchUnit = onSwitchUnit
                )
            }
        }
    }
}

@Composable
private fun WaistInsightsExpandedBody(
    waistInsights: WaistInsightsSummary,
    useInches: Boolean,
    accent: Color,
    onSwitchUnit: (Boolean) -> Unit
) {
    val cs = LedgeKitDesign.colors
    if (waistInsights.entryCount == 0) {
        Text(
            text = "No waist measurements in this range yet. Open + Log Weight and tap 'Add waist measurement' to track discreetly.",
            color = cs.textSecondary,
            fontSize = LedgeKitTextStyles.Caption5.fontSize
        )
        return
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HorizontalDivider(color = cs.borderPrimary)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val totalChg = waistInsights.totalChangeCm
            if (totalChg != null && waistInsights.entryCount >= 2) {
                val isLoss = totalChg <= 0.0
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isLoss) cs.surfaceSuccessSubtle else cs.surfaceWarningSubtle
                ) {
                    Text(
                        text = "Total ${fmtSignedWaist(totalChg, useInches)}",
                        color = if (isLoss) cs.textSuccess else cs.textWarning,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            } else {
                Text(
                    text = "Add 2+ entries to track difference",
                    color = cs.textTertiary,
                    fontSize = LedgeKitTextStyles.Micro.fontSize
                )
            }
            WaistUnitPillSwitch(
                useInches = useInches,
                accent = accent,
                onSwitchUnit = onSwitchUnit
            )
        }

        val startText = waistInsights.startWaistCm?.let { fmtWaist(it, useInches) } ?: "—"
        val latestText = waistInsights.latestWaistCm?.let { fmtWaist(it, useInches) } ?: "—"
        val thirdLabel = if (waistInsights.waistToHeightRatio != null) "WHtR" else "Lowest"
        val thirdText = waistInsights.waistToHeightRatio?.let {
            Money.formatNumber(it, maxDecimals = 2, grouped = false)
        } ?: waistInsights.lowestWaistCm?.let { fmtWaist(it, useInches) } ?: "—"

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            InsightMiniMetric("Start", startText, Modifier.weight(1f))
            InsightMiniMetric("Latest", latestText, Modifier.weight(1f))
            InsightMiniMetric(thirdLabel, thirdText, Modifier.weight(1f))
        }

        if (waistInsights.entriesAsc.size >= 2) {
            WaistTrendSparkline(
                entriesAsc = waistInsights.entriesAsc,
                useInches = useInches,
                accent = accent
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Differences over time",
                color = cs.textSecondary,
                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            waistInsights.deltaRowsDesc.forEachIndexed { idx, row ->
                if (idx > 0) {
                    HorizontalDivider(
                        color = cs.borderPrimary,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
                WaistDeltaRowItem(row = row, useInches = useInches)
            }
        }
    }
}

@Composable
private fun WaistTrendSparkline(
    entriesAsc: List<WeightEntry>,
    useInches: Boolean,
    accent: Color
) {
    val cs = LedgeKitDesign.colors
    val values = entriesAsc.mapNotNull { it.waistCm }
    if (values.size < 2) return
    val minVal = (values.minOrNull() ?: 0.0) - 1.0
    val maxVal = (values.maxOrNull() ?: 100.0) + 1.0
    val span = (maxVal - minVal).coerceAtLeast(1.0)
    val gridColor = cs.borderPrimary
    val dotCenter = cs.surfacePrimary

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
        ) {
            val w = size.width
            val h = size.height
            val padX = 10f
            val padY = 10f
            val usableW = (w - padX * 2).coerceAtLeast(1f)
            val usableH = (h - padY * 2).coerceAtLeast(1f)

            drawLine(
                color = gridColor,
                start = Offset(padX, padY + usableH / 2f),
                end = Offset(w - padX, padY + usableH / 2f),
                strokeWidth = 1.5f
            )

            val coords = values.mapIndexed { idx, cm ->
                val x = padX + (idx.toFloat() / (values.size - 1).coerceAtLeast(1)) * usableW
                val norm = ((cm - minVal) / span).toFloat().coerceIn(0f, 1f)
                Offset(x, padY + (1f - norm) * usableH)
            }

            val linePath = Path().apply {
                moveTo(coords.first().x, coords.first().y)
                for (i in 1 until coords.size) lineTo(coords[i].x, coords[i].y)
            }
            drawPath(
                path = linePath,
                color = accent,
                style = Stroke(width = 4f, cap = StrokeCap.Round)
            )
            coords.forEachIndexed { idx, pt ->
                drawCircle(color = dotCenter, radius = if (idx == coords.lastIndex) 7f else 5f, center = pt)
                drawCircle(color = accent, radius = if (idx == coords.lastIndex) 4.5f else 3f, center = pt)
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = DateTimeFormatters.formatDayMonth(entriesAsc.first().dateMillis),
                color = cs.textTertiary,
                fontSize = LedgeKitTextStyles.Micro.fontSize
            )
            Text(
                text = "Waist trend (${if (useInches) "in" else "cm"})",
                color = cs.textTertiary,
                fontSize = LedgeKitTextStyles.Micro.fontSize
            )
            Text(
                text = DateTimeFormatters.formatDayMonth(entriesAsc.last().dateMillis),
                color = cs.textTertiary,
                fontSize = LedgeKitTextStyles.Micro.fontSize
            )
        }
    }
}

@Composable
private fun WaistDeltaRowItem(row: WaistDeltaRow, useInches: Boolean) {
    val cs = LedgeKitDesign.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = DateTimeFormatters.formatDayMonthYear(row.dateMillis),
                color = cs.textPrimary,
                fontSize = LedgeKitTextStyles.Body6.fontSize,
                fontWeight = FontWeight.SemiBold
            )
            val detail = if (row.note.isNotBlank()) {
                "${fmtKg(row.weightKg)} • ${row.note}"
            } else {
                "Weight ${fmtKg(row.weightKg)}"
            }
            Text(
                text = detail,
                color = cs.textTertiary,
                fontSize = LedgeKitTextStyles.Micro.fontSize,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = fmtWaist(row.waistCm, useInches),
                color = cs.textPrimary,
                fontSize = LedgeKitTextStyles.Body6.fontSize,
                fontWeight = FontWeight.SemiBold
            )
            if (row.diffCm != null) {
                val deltaColor = when {
                    row.diffCm < -0.05 -> cs.textSuccess
                    row.diffCm > 0.05 -> cs.textWarning
                    else -> cs.textTertiary
                }
                Text(
                    text = fmtSignedWaist(row.diffCm, useInches),
                    color = deltaColor,
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
            } else {
                Text(
                    text = "Baseline",
                    color = cs.textTertiary,
                    fontSize = LedgeKitTextStyles.Micro.fontSize
                )
            }
        }
    }
}
