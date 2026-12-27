package com.ledgekit.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.MileageRidingReport
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.RidingDayRow
import com.ledgekit.app.data.RidingStyleTag
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import kotlin.math.roundToInt

private enum class RidingTableFilter(val label: String) {
    ALL("All"),
    ECO("Eco"),
    BALANCED("Balanced"),
    HEAVY("Heavy")
}

private enum class RidingTableSort(val label: String) {
    NEWEST("Newest"),
    BEST("Best km/L"),
    LOWEST("Lowest"),
    LONGEST("Longest km")
}

private fun formatNum(value: Double?, decimals: Int = 1, grouped: Boolean = false): String {
    if (value == null) return "—"
    return Money.formatNumber(value, maxDecimals = decimals.coerceIn(0, 2), grouped = grouped)
}

private fun styleColors(style: RidingStyleTag, pal: MileagePalette): Pair<Color, Color> = when (style) {
    RidingStyleTag.SMOOTH_ECO -> pal.ok to pal.okBg
    RidingStyleTag.BALANCED -> pal.blue to pal.pbg
    RidingStyleTag.HEAVY_CITY -> pal.amb to pal.ambBg
    RidingStyleTag.EXCLUDED -> CoreColors.Red700 to CoreColors.Red100
    RidingStyleTag.BASELINE -> pal.t2 to pal.s2
}

@Composable
internal fun RidingStyleDnaCard(
    pal: MileagePalette,
    report: MileageRidingReport,
    currencySymbol: String
) {
    val dna = report.dna
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = pal.s1,
        border = BorderStroke(1.dp, pal.bd),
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
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "Riding Style DNA",
                        color = pal.t3,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = dna.headline,
                        color = pal.t1,
                        fontSize = LedgeKitTextStyles.Title1.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val spreadText = if (dna.consistencySpreadKmPerL > 0.0) {
                        "±${formatNum(dna.consistencySpreadKmPerL, 1)} km/L spread"
                    } else {
                        "Log 2+ reserve hits to score"
                    }
                    Text(
                        text = spreadText,
                        color = pal.t2,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize
                    )
                }
                RidingScoreRing(
                    score = dna.score,
                    ringColor = when {
                        dna.score >= 84 -> pal.ok
                        dna.score >= 70 -> pal.blue
                        dna.score > 0 -> pal.amb
                        else -> pal.bd
                    },
                    trackColor = pal.s2,
                    textColor = pal.t1,
                    subTextColor = pal.t3
                )
            }

            if (dna.ecoCount + dna.balancedCount + dna.heavyCount > 0) {
                RidingSplitBar(
                    ecoPct = dna.ecoPct,
                    balancedPct = dna.balancedPct,
                    heavyPct = dna.heavyPct,
                    pal = pal
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DnaMiniMetric(
                    pal = pal,
                    label = "Daily pace",
                    value = dna.avgDailyKm?.let { "${it.roundToInt()} km/d" } ?: "—",
                    modifier = Modifier.weight(1f)
                )
                DnaMiniMetric(
                    pal = pal,
                    label = "Refill cycle",
                    value = dna.avgRefillEveryDays?.let { "${formatNum(it, 1)}d" } ?: "—",
                    modifier = Modifier.weight(1f)
                )
                DnaMiniMetric(
                    pal = pal,
                    label = "Avg cost/km",
                    value = dna.avgCostPerKm?.let { "$currencySymbol${formatNum(it, 2)}" } ?: "—",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun RidingScoreRing(
    score: Int,
    ringColor: Color,
    trackColor: Color,
    textColor: Color,
    subTextColor: Color
) {
    val sweep = ((score.coerceIn(0, 100)) / 100f) * 360f
    Box(
        modifier = Modifier.size(68.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(64.dp)) {
            val stroke = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = stroke
            )
            if (sweep > 0f) {
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    style = stroke
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (score > 0) "$score" else "—",
                color = textColor,
                fontSize = LedgeKitTextStyles.Title1.fontSize,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            Text(
                text = "/100",
                color = subTextColor,
                fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun RidingSplitBar(
    ecoPct: Int,
    balancedPct: Int,
    heavyPct: Int,
    pal: MileagePalette
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(pal.s2),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (ecoPct > 0) {
                Box(
                    modifier = Modifier
                        .weight(ecoPct.toFloat())
                        .fillMaxHeight()
                        .background(pal.ok)
                )
            }
            if (balancedPct > 0) {
                Box(
                    modifier = Modifier
                        .weight(balancedPct.toFloat())
                        .fillMaxHeight()
                        .background(pal.blue)
                )
            }
            if (heavyPct > 0) {
                Box(
                    modifier = Modifier
                        .weight(heavyPct.toFloat())
                        .fillMaxHeight()
                        .background(pal.amb)
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SplitLegendDot(label = "Eco $ecoPct%", color = pal.ok, textColor = pal.t2)
            SplitLegendDot(label = "Balanced $balancedPct%", color = pal.blue, textColor = pal.t2)
            SplitLegendDot(label = "Heavy $heavyPct%", color = pal.amb, textColor = pal.t2)
        }
    }
}

@Composable
private fun SplitLegendDot(label: String, color: Color, textColor: Color) {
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
            color = textColor,
            fontSize = LedgeKitTextStyles.Micro.fontSize,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun DnaMiniMetric(
    pal: MileagePalette,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = pal.s2,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                color = pal.t3,
                fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                color = pal.t1,
                fontSize = LedgeKitTextStyles.Body6.fontSize,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun DayByDayRidingTableCard(
    pal: MileagePalette,
    report: MileageRidingReport,
    currencySymbol: String,
    onOpenLapMath: ((String) -> Unit)? = null
) {
    var activeFilter by remember { mutableStateOf(RidingTableFilter.ALL) }
    var activeSort by remember { mutableStateOf(RidingTableSort.NEWEST) }
    var expandedRowId by remember { mutableStateOf<String?>(null) }

    val filteredRows = remember(report.rowsDesc, activeFilter, activeSort) {
        val base = when (activeFilter) {
            RidingTableFilter.ALL -> report.rowsDesc
            RidingTableFilter.ECO -> report.rowsDesc.filter { it.style == RidingStyleTag.SMOOTH_ECO }
            RidingTableFilter.BALANCED -> report.rowsDesc.filter { it.style == RidingStyleTag.BALANCED }
            RidingTableFilter.HEAVY -> report.rowsDesc.filter { it.style == RidingStyleTag.HEAVY_CITY }
        }
        when (activeSort) {
            RidingTableSort.NEWEST -> base
            RidingTableSort.BEST -> base.sortedByDescending { it.mileageKmPerL }
            RidingTableSort.LOWEST -> base.sortedBy { it.mileageKmPerL }
            RidingTableSort.LONGEST -> base.sortedByDescending { it.distanceKm }
        }
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = pal.s1,
        border = BorderStroke(1.dp, pal.bd),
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Day-by-Day Mileage & Riding",
                        color = pal.t1,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Tap any row for odometer stretch & riding pace",
                        color = pal.t3,
                        fontSize = LedgeKitTextStyles.Micro.fontSize
                    )
                }
                val nextSort = RidingTableSort.entries[
                    (activeSort.ordinal + 1) % RidingTableSort.entries.size
                ]
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = pal.s2,
                    border = BorderStroke(1.dp, pal.bd),
                    modifier = Modifier.clickable { activeSort = nextSort }
                ) {
                    Text(
                        text = "Sort: ${activeSort.label}",
                        color = pal.t2,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            if (report.rowsDesc.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = pal.s2,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Log 2+ reserve hits with fill-ups in between to see your day-by-day petrol, mileage, and riding style table.",
                        color = pal.t2,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(RidingTableFilter.entries) { filter ->
                        val selected = activeFilter == filter
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) pal.blue else pal.s2,
                            modifier = Modifier.clickable { activeFilter = filter }
                        ) {
                            Text(
                                text = filter.label,
                                color = if (selected) CoreColors.Grayscale00 else pal.t2,
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                            )
                        }
                    }
                }

                RidingTableHeaderRow(pal = pal)
                HorizontalDivider(color = pal.bd, thickness = 1.dp)

                if (filteredRows.isEmpty()) {
                    Text(
                        text = "No laps match the ${activeFilter.label} filter.",
                        color = pal.t3,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    filteredRows.forEachIndexed { idx, row ->
                        val isExpanded = expandedRowId == row.endEventId
                        RidingTableDataRow(
                            pal = pal,
                            row = row,
                            currencySymbol = currencySymbol,
                            isExpanded = isExpanded,
                            onToggle = {
                                expandedRowId = if (isExpanded) null else row.endEventId
                            },
                            onOpenLapMath = onOpenLapMath
                        )
                        if (idx < filteredRows.lastIndex) {
                            HorizontalDivider(color = pal.bd.copy(alpha = 0.65f), thickness = 1.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RidingTableHeaderRow(pal: MileagePalette) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Day",
            color = pal.t3,
            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1.15f)
        )
        Text(
            text = "Petrol",
            color = pal.t3,
            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.95f)
        )
        Text(
            text = "Mileage",
            color = pal.t3,
            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.05f)
        )
        Text(
            text = "Riding",
            color = pal.t3,
            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.05f)
        )
    }
}

@Composable
private fun RidingTableDataRow(
    pal: MileagePalette,
    row: RidingDayRow,
    currencySymbol: String,
    isExpanded: Boolean,
    onToggle: () -> Unit,
    onOpenLapMath: ((String) -> Unit)?
) {
    val (badgeFg, badgeBg) = styleColors(row.style, pal)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onToggle)
                .padding(vertical = 8.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1.15f)) {
                Text(
                    text = row.dateShort,
                    color = pal.t1,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                Text(
                    text = "${row.weekdayShort} · ${formatNum(row.distanceKm, 0)} km",
                    color = pal.t3,
                    fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(
                modifier = Modifier.weight(0.95f),
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = "${formatNum(row.liters, 2)} L",
                    color = pal.t1,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
                Text(
                    text = "$currencySymbol${row.costInr.roundToInt()}",
                    color = pal.t3,
                    fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                    maxLines = 1
                )
            }
            Column(
                modifier = Modifier.weight(1.05f),
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = "${formatNum(row.mileageKmPerL, 1)}",
                    color = if (row.isExcluded) CoreColors.Red700 else pal.t1,
                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                val deltaText = row.deltaVsAvgKmPerL?.let { d ->
                    val prefix = if (d >= 0.0) "+" else ""
                    "$prefix${formatNum(d, 1)} km/L"
                } ?: "km/L"
                Text(
                    text = deltaText,
                    color = when {
                        row.deltaVsAvgKmPerL == null -> pal.t3
                        row.deltaVsAvgKmPerL >= 0.0 -> pal.ok
                        else -> pal.amb
                    },
                    fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                    maxLines = 1
                )
            }
            Row(
                modifier = Modifier.weight(1.05f),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(badgeBg)
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = row.style.shortLabel,
                        color = badgeFg,
                        fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
                Spacer(Modifier.width(2.dp))
                Icon(
                    imageVector = if (isExpanded) {
                        Icons.Default.KeyboardArrowUp
                    } else {
                        Icons.Default.KeyboardArrowDown
                    },
                    contentDescription = null,
                    tint = pal.t3,
                    modifier = Modifier.size(15.dp)
                )
            }
        }

        AnimatedVisibility(visible = isExpanded) {
            RidingRowDetailDrawer(
                pal = pal,
                row = row,
                currencySymbol = currencySymbol,
                onOpenLapMath = onOpenLapMath
            )
        }
    }
}

@Composable
private fun RidingRowDetailDrawer(
    pal: MileagePalette,
    row: RidingDayRow,
    currencySymbol: String,
    onOpenLapMath: ((String) -> Unit)?
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = pal.s2,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DrawerCell(
                    pal = pal,
                    label = "Odometer stretch",
                    value = "${formatNum(row.startOdo, 0, true)} → ${formatNum(row.endOdo, 0, true)} km",
                    modifier = Modifier.weight(1f)
                )
                DrawerCell(
                    pal = pal,
                    label = "Riding pace",
                    value = if (row.kmPerDay != null && row.daysElapsed != null) {
                        "${row.kmPerDay.roundToInt()} km/day (${formatNum(row.daysElapsed, 1)}d)"
                    } else {
                        "${formatNum(row.distanceKm, 1)} km run"
                    },
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DrawerCell(
                    pal = pal,
                    label = "Fuel rate & cost/km",
                    value = "$currencySymbol${formatNum(row.pricePerLiter, 1)}/L · $currencySymbol${formatNum(row.costPerKm, 2)}/km",
                    modifier = Modifier.weight(1f)
                )
                DrawerCell(
                    pal = pal,
                    label = "Ride profile",
                    value = "${row.loadTag.label} · ${row.terrainTag.label} · ${row.routeTag.label}",
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = row.ridingNote,
                color = pal.t2,
                fontSize = LedgeKitTextStyles.Micro.fontSize
            )
            if (onOpenLapMath != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        text = "Inspect lap math ›",
                        color = pal.blue,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onOpenLapMath(row.endEventId) }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawerCell(
    pal: MileagePalette,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = label,
            color = pal.t3,
            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
            maxLines = 1
        )
        Text(
            text = value,
            color = pal.t1,
            fontSize = LedgeKitTextStyles.Micro.fontSize,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun RidingPatternBreakdownCard(
    pal: MileagePalette,
    report: MileageRidingReport,
    currencySymbol: String
) {
    val p = report.patterns
    if (report.rowsDesc.isEmpty()) return

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = pal.s1,
        border = BorderStroke(1.dp, pal.bd),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Riding Pattern Breakdown",
                color = pal.t1,
                fontSize = LedgeKitTextStyles.Body6.fontSize,
                fontWeight = FontWeight.SemiBold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PatternTile(
                    pal = pal,
                    title = "Weekday vs Weekend",
                    primary = "${formatNum(p.weekdayAvgKmPerL, 1)} vs ${formatNum(p.weekendAvgKmPerL, 1)}",
                    sub = "${p.weekdayCount} wd · ${p.weekendCount} we km/L",
                    modifier = Modifier.weight(1f)
                )
                PatternTile(
                    pal = pal,
                    title = "Small vs Larger Fill",
                    primary = "${formatNum(p.smallFillAvgKmPerL, 1)} vs ${formatNum(p.largerFillAvgKmPerL, 1)}",
                    sub = "≤1.25L (${p.smallFillCount}) · >1.25L (${p.largerFillCount})",
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PatternTile(
                    pal = pal,
                    title = "Best Stretch",
                    primary = p.bestStretch?.let { "${formatNum(it.mileageKmPerL, 1)} km/L" } ?: "—",
                    sub = p.bestStretch?.let { "${it.dateShort} (${it.weekdayShort}) · ${formatNum(it.distanceKm, 0)} km" }
                        ?: "No valid laps",
                    modifier = Modifier.weight(1f)
                )
                PatternTile(
                    pal = pal,
                    title = "Projected Monthly",
                    primary = p.projectedMonthlySpendInr?.let { formatINR(it, currencySymbol) } ?: "—",
                    sub = p.projectedMonthlyKm?.let { "~${it.roundToInt()} km / 30d" } ?: "Need dated laps",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun PatternTile(
    pal: MileagePalette,
    title: String,
    primary: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = pal.s2,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = title,
                color = pal.t3,
                fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = primary,
                color = pal.t1,
                fontSize = LedgeKitTextStyles.Body6.fontSize,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sub,
                color = pal.t2,
                fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun RidingCoachingInsightsCard(
    pal: MileagePalette,
    report: MileageRidingReport
) {
    if (report.tips.isEmpty()) return

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = pal.s1,
        border = BorderStroke(1.dp, pal.bd),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = pal.blue,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Riding Insights",
                    color = pal.t1,
                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
            }

            report.tips.forEachIndexed { idx, tip ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = if (tip.isPositive) {
                            Icons.Default.CheckCircle
                        } else {
                            Icons.Default.Warning
                        },
                        contentDescription = null,
                        tint = if (tip.isPositive) pal.ok else pal.amb,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(16.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = tip.title,
                            color = pal.t1,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = tip.detail,
                            color = pal.t2,
                            fontSize = LedgeKitTextStyles.Micro.fontSize
                        )
                    }
                }
                if (idx < report.tips.lastIndex) {
                    HorizontalDivider(color = pal.bd.copy(alpha = 0.65f), thickness = 1.dp)
                }
            }
        }
    }
}
