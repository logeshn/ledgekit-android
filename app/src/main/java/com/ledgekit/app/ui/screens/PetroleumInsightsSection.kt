package com.ledgekit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.IndianPetroleumCatalog
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.PetroleumMileageInsight
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import kotlin.math.roundToInt

private fun fmtInsightNum(value: Double?, decimals: Int = 1): String {
    if (value == null) return "—"
    return Money.formatNumber(value, maxDecimals = decimals.coerceIn(0, 2), grouped = false)
}

@Composable
internal fun PetroleumBrandDropdownField(
    value: String,
    onValueChange: (String) -> Unit,
    customPetroleums: List<String>,
    onAddCustomPetroleum: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = LedgeKitDesign.colors
    var expanded by remember { mutableStateOf(false) }

    val filtered = remember(value, customPetroleums) {
        IndianPetroleumCatalog.filterOptions(value, customPetroleums)
    }
    val cleanQuery = remember(value) { IndianPetroleumCatalog.normalizeName(value) }
    val showAddCustom = remember(cleanQuery, customPetroleums) {
        cleanQuery.isNotBlank() && !IndianPetroleumCatalog.hasExactMatch(cleanQuery, customPetroleums)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, if (expanded) cs.actionPrimary else cs.borderPrimary),
        modifier = modifier.fillMaxWidth()
    ) {
        Column {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Petroleum / Fuel bunk (optional)",
                        color = cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (expanded) "Hide" else "Browse",
                        color = cs.actionPrimary,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.LocalGasStation,
                        contentDescription = null,
                        tint = if (cleanQuery.isNotBlank()) cs.actionPrimary else cs.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        BasicTextField(
                            value = value,
                            onValueChange = { next ->
                                onValueChange(next)
                                if (!expanded) expanded = true
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                            textStyle = TextStyle(
                                color = cs.textPrimary,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                fontWeight = FontWeight.SemiBold
                            ),
                            cursorBrush = SolidColor(cs.actionPrimary),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { inner ->
                                if (value.isEmpty()) {
                                    Text(
                                        text = "IndianOil, BPCL, HPCL, Jio-bp, Shell...",
                                        color = cs.textSecondary.copy(alpha = 0.65f),
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                inner()
                            }
                        )
                    }
                    if (value.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear petroleum",
                            tint = cs.textSecondary,
                            modifier = Modifier
                                .size(18.dp)
                                .clickable { onValueChange("") }
                        )
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = if (expanded) "Collapse list" else "Expand list",
                        tint = cs.textSecondary,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { expanded = !expanded }
                    )
                }
            }

            if (expanded) {
                HorizontalDivider(color = cs.borderPrimary.copy(alpha = 0.7f))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 184.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 4.dp)
                ) {
                    if (showAddCustom) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onAddCustomPetroleum(cleanQuery)
                                    onValueChange(cleanQuery)
                                    expanded = false
                                }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                tint = cs.actionPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Add \"$cleanQuery\"",
                                color = cs.actionPrimary,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "New",
                                color = cs.actionPrimary,
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        if (filtered.isNotEmpty()) {
                            HorizontalDivider(color = cs.borderPrimary.copy(alpha = 0.5f))
                        }
                    }

                    filtered.forEach { option ->
                        val selected = option.equals(cleanQuery, ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (selected) cs.surfaceSecondary else Color.Transparent)
                                .clickable {
                                    onValueChange(option)
                                    expanded = false
                                }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = option,
                                color = if (selected) cs.actionPrimary else cs.textPrimary,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (selected) {
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = cs.actionPrimary,
                                    modifier = Modifier.size(15.dp)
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
internal fun PetroleumMileageInsightsCard(
    pal: MileagePalette,
    insights: List<PetroleumMileageInsight>,
    cityInsights: List<PetroleumMileageInsight>,
    currencySymbol: String,
    modifier: Modifier = Modifier
) {
    // 0 = By Petroleum, 1 = Petroleum × City
    var viewTab by remember { mutableIntStateOf(0) }
    val activeList = if (viewTab == 1) cityInsights else insights
    val scored = remember(activeList) { activeList.filter { it.avgMileageKmPerL != null } }
    val bestValue = remember(scored) { scored.minByOrNull { it.avgCostPerKm ?: Double.MAX_VALUE } }
    val bestMileage = remember(scored) { scored.maxByOrNull { it.avgMileageKmPerL ?: 0.0 } }
    val topKmPer100 = remember(scored) { scored.mapNotNull { it.kmPer100Inr }.maxOrNull() ?: 0.0 }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = pal.s1,
        border = BorderStroke(1.dp, pal.bd),
        modifier = modifier.fillMaxWidth()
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
                        text = "Petroleum & Cost-Efficiency",
                        color = pal.t1,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Low, Avg, Max km/L + real $currencySymbol/km (normal vs power)",
                        color = pal.t3,
                        fontSize = LedgeKitTextStyles.Micro.fontSize
                    )
                }
                Text(
                    text = if (activeList.isNotEmpty()) {
                        val unit = if (viewTab == 1) "combo" else "brand"
                        "${activeList.size} $unit${if (activeList.size == 1) "" else "s"}"
                    } else {
                        "No tags yet"
                    },
                    color = pal.t3,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    fontWeight = FontWeight.Medium
                )
            }

            if (bestValue != null && bestMileage != null) {
                PetroleumVerdictStrip(
                    pal = pal,
                    bestValue = bestValue,
                    bestMileage = bestMileage,
                    showCity = viewTab == 1,
                    currencySymbol = currencySymbol
                )
            }

            if (insights.isNotEmpty()) {
                PetroleumInsightViewToggle(
                    pal = pal,
                    selectedTab = viewTab,
                    onSelectTab = { viewTab = it }
                )
            }

            if (activeList.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = pal.s2,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Pick a petroleum brand when adding or editing fill-ups to compare Low, Average, Max km/L, and real cost-efficiency ($currencySymbol/km) across bunks and cities.",
                        color = pal.t2,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                activeList.forEachIndexed { idx, item ->
                    val isBestVal = bestValue != null && scored.size >= 2 &&
                        item.petroleumName == bestValue.petroleumName &&
                        item.city == bestValue.city
                    val isBestMil = bestMileage != null && scored.size >= 2 &&
                        item.petroleumName == bestMileage.petroleumName &&
                        item.city == bestMileage.city
                    PetroleumInsightRow(
                        pal = pal,
                        item = item,
                        showCity = viewTab == 1,
                        topKmPer100 = topKmPer100,
                        isBestValue = isBestVal,
                        isBestMileage = isBestMil,
                        currencySymbol = currencySymbol
                    )
                    if (idx < activeList.lastIndex) {
                        HorizontalDivider(color = pal.bd, thickness = 1.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun PetroleumVerdictStrip(
    pal: MileagePalette,
    bestValue: PetroleumMileageInsight,
    bestMileage: PetroleumMileageInsight,
    showCity: Boolean,
    currencySymbol: String
) {
    val valLabel = if (showCity && bestValue.city.isNotBlank()) {
        "${bestValue.petroleumName} · ${bestValue.city}"
    } else {
        bestValue.petroleumName
    }
    val milLabel = if (showCity && bestMileage.city.isNotBlank()) {
        "${bestMileage.petroleumName} · ${bestMileage.city}"
    } else {
        bestMileage.petroleumName
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = pal.okBg,
            modifier = Modifier.weight(1f)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "MOST COST-EFFICIENT",
                    color = pal.ok,
                    fontSize = LedgeKitTextStyles.MicroXs.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                Text(
                    text = valLabel,
                    color = pal.t1,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$currencySymbol${fmtInsightNum(bestValue.avgCostPerKm, 2)}/km · ${fmtInsightNum(bestValue.kmPer100Inr, 1)} km/${currencySymbol}100",
                    color = pal.ok,
                    fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = pal.pbg,
            modifier = Modifier.weight(1f)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "HIGHEST MILEAGE",
                    color = pal.ptx,
                    fontSize = LedgeKitTextStyles.MicroXs.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                Text(
                    text = milLabel,
                    color = pal.t1,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${fmtInsightNum(bestMileage.avgMileageKmPerL, 1)} km/L · $currencySymbol${fmtInsightNum(bestMileage.avgCostPerKm, 2)}/km",
                    color = pal.ptx,
                    fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun PetroleumInsightViewToggle(
    pal: MileagePalette,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = pal.s2,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            listOf(0 to "By Petroleum", 1 to "Petroleum × City").forEach { (idx, label) ->
                val active = selectedTab == idx
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = if (active) pal.s1 else Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .height(32.dp)
                        .clickable { onSelectTab(idx) }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            color = if (active) pal.ptx else pal.t2,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PetroleumInsightRow(
    pal: MileagePalette,
    item: PetroleumMileageInsight,
    showCity: Boolean,
    topKmPer100: Double,
    isBestValue: Boolean,
    isBestMileage: Boolean,
    currencySymbol: String
) {
    val displayTitle = if (showCity && item.city.isNotBlank()) {
        "${item.petroleumName} · ${item.city}"
    } else {
        item.petroleumName
    }
    val subParts = buildList {
        add("${item.fillCount} fill${if (item.fillCount == 1) "" else "s"}")
        if (item.totalLiters > 0.0) {
            add("${fmtInsightNum(item.totalLiters, 2)} L")
        }
        item.avgPricePerLiter?.let {
            add("Avg $currencySymbol${it.roundToInt()}/L")
        }
        item.kmPer100Inr?.let {
            add("${fmtInsightNum(it, 1)} km/${currencySymbol}100")
        }
    }.joinToString(" · ")

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = displayTitle,
                        color = pal.t1,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isBestValue) {
                        InsightBadgePill("Most cost-efficient", pal.okBg, pal.ok)
                    } else if (isBestMileage) {
                        InsightBadgePill("Best km/L", pal.pbg, pal.ptx)
                    }
                }
                Text(
                    text = subParts,
                    color = pal.t3,
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (item.lapCount > 0) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "${item.lapCount} lap${if (item.lapCount == 1) "" else "s"}",
                    color = pal.t2,
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PetroleumStatChip(
                pal = pal,
                label = "Low",
                value = fmtInsightNum(item.minMileageKmPerL, 1),
                valueColor = if (item.minMileageKmPerL != null) pal.amb else pal.t3,
                bgColor = pal.s2,
                modifier = Modifier.weight(1f)
            )
            PetroleumStatChip(
                pal = pal,
                label = "Avg",
                value = fmtInsightNum(item.avgMileageKmPerL, 1),
                valueColor = if (item.avgMileageKmPerL != null) pal.blue else pal.t3,
                bgColor = pal.s2,
                modifier = Modifier.weight(1f)
            )
            PetroleumStatChip(
                pal = pal,
                label = "Max",
                value = fmtInsightNum(item.maxMileageKmPerL, 1),
                valueColor = if (item.maxMileageKmPerL != null) pal.ok else pal.t3,
                bgColor = pal.s2,
                modifier = Modifier.weight(1f)
            )
            PetroleumStatChip(
                pal = pal,
                label = "$currencySymbol/km",
                value = item.avgCostPerKm?.let { "$currencySymbol${fmtInsightNum(it, 2)}" } ?: "—",
                valueColor = if (isBestValue) pal.ok else pal.t1,
                bgColor = if (isBestValue) pal.okBg else pal.s2,
                modifier = Modifier.weight(1.05f)
            )
        }

        val ratio = if (topKmPer100 > 0.0 && item.kmPer100Inr != null) {
            (item.kmPer100Inr / topKmPer100).toFloat().coerceIn(0.10f, 1f)
        } else 0f

        if (ratio > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(pal.s2)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(ratio)
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (isBestValue) pal.ok else pal.blue)
                )
            }
        } else {
            Text(
                text = "Complete next reserve hit to compute km/L & $currencySymbol/km",
                color = pal.t3,
                fontSize = LedgeKitTextStyles.MicroSm.fontSize
            )
        }
    }
}

@Composable
private fun InsightBadgePill(text: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun PetroleumStatChip(
    pal: MileagePalette,
    label: String,
    value: String,
    valueColor: Color,
    bgColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                color = pal.t3,
                fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                maxLines = 1
            )
            Text(
                text = value,
                color = valueColor,
                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
