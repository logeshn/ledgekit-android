package com.ledgekit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ledgekit.app.data.LapLoadTag
import com.ledgekit.app.data.LapRouteTag
import com.ledgekit.app.data.LapTerrainTag
import com.ledgekit.app.data.ReserveBaselineMode
import com.ledgekit.app.data.ReserveLabBreakdownItem
import com.ledgekit.app.data.ReserveLabEvent
import com.ledgekit.app.data.ReserveLabEventType
import com.ledgekit.app.data.ReserveLabLap
import com.ledgekit.app.data.ReserveLabStore
import com.ledgekit.app.data.ReserveLabSummary
import com.ledgekit.app.data.ReserveTriggerTag
import com.ledgekit.app.data.VehicleMileageSummary
import com.ledgekit.app.data.VehicleProfile
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

private val HeroGradStart = Color(0xFF4B68F5)
private val HeroGradMid = Color(0xFF3A54E5)
private val HeroGradEnd = Color(0xFF263BB2)
private val HeroMint = Color(0xFF8CF5CC)
private val HeroMintDot = Color(0xFF7BF0C4)
private val LabBadRed = Color(0xFFC23636)
private val LabBadBg = Color(0xFFFBE5E5)
private val LabHillAmber = Color(0xFFD97706)
private val LabHighwayGreen = Color(0xFF17795A)

private fun fmtInt(v: Double?): String {
    if (v == null) return "—"
    return NumberFormat.getIntegerInstance(Locale.US).format(v.roundToInt())
}

private fun fmtDec(v: Double?, decimals: Int = 1): String {
    if (v == null) return "—"
    return String.format(Locale.US, "%.${decimals}f", v)
}

@Composable
internal fun FuelLogReserveHeroBanner(
    summary: VehicleMileageSummary,
    profile: VehicleProfile,
    fallbackRateKmPerL: Double = 42.0,
    modifier: Modifier = Modifier
) {
    val activeRate = summary.latestMileageKmPerL
        ?: summary.averageMileageKmPerL
        ?: fallbackRateKmPerL
    val isEst = summary.latestMileageKmPerL == null && summary.averageMileageKmPerL == null
    val band = ReserveLabStore.computeExpectedReserveBand(
        openLiters = summary.openReserveLiters,
        anchorOdo = summary.openReserveStartOdo,
        rateKmPerL = activeRate
    )
    val expectedRangeKm = if (summary.openReserveLiters > 0.0) summary.openReserveLiters * activeRate else 0.0

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(HeroGradStart, HeroGradMid, HeroGradEnd)
                )
            )
            .padding(20.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "EXPECTED RESERVE",
                    color = Color.White.copy(alpha = 0.80f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp,
                    maxLines = 1
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.White.copy(alpha = 0.20f))
                        .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (expectedRangeKm > 0.0) "+${expectedRangeKm.roundToInt()} km" else "Log fill",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (band != null) "${fmtInt(band.first)} – ${fmtInt(band.third)}" else "—",
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "km",
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(bottom = 3.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HeroMiniStatCard(
                    label = "FUEL POOL",
                    value = String.format(Locale.US, "%.2f L", summary.openReserveLiters),
                    sub = if (summary.hasOpenReserveCycle) "open cycle" else "no pool",
                    modifier = Modifier.weight(1f)
                )
                HeroMiniStatCard(
                    label = "RATE USED",
                    value = fmtDec(activeRate, 1),
                    sub = if (isEst) "km/L est." else "km/L last",
                    modifier = Modifier.weight(1f)
                )
                HeroMiniStatCard(
                    label = "START ODO",
                    value = fmtInt(summary.openReserveStartOdo),
                    sub = "km",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun HeroMiniStatCard(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.14f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.68f),
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            maxLines = 1
        )
        Text(
            text = value,
            color = Color.White,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        Text(
            text = sub,
            color = Color.White.copy(alpha = 0.78f),
            fontSize = 10.sp,
            maxLines = 1
        )
    }
}

@Composable
internal fun ExpectedReserveHeroBanner(
    summary: ReserveLabSummary,
    currencySymbol: String,
    liveOdoInput: String,
    onLiveOdoChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val liveOdo = liveOdoInput.toDoubleOrNull()
    val kmLeftMid = if (liveOdo != null && summary.expectedReserveOdo != null) {
        (summary.expectedReserveOdo - liveOdo).roundToInt()
    } else null
    val kmLeftLow = if (liveOdo != null && summary.expectedLowOdo != null) {
        (summary.expectedLowOdo - liveOdo).roundToInt()
    } else null
    val runDone = if (liveOdo != null && summary.anchorOdo != null) {
        max(0.0, liveOdo - summary.anchorOdo)
    } else 0.0
    val progressPct = if (summary.expectedRangeKm > 0.0) {
        ((runDone / summary.expectedRangeKm) * 100.0).roundToInt().coerceIn(0, 100)
    } else 0

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(HeroGradStart, HeroGradMid, HeroGradEnd)
                )
            )
            .padding(20.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "EXPECTED RESERVE",
                        color = Color.White.copy(alpha = 0.80f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.6.sp,
                        maxLines = 1
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color.White.copy(alpha = 0.20f))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(HeroMintDot)
                        )
                        Text(
                            text = summary.baselineLabel,
                            color = Color.White,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (summary.expectedLowOdo != null && summary.expectedHighOdo != null) {
                            "${fmtInt(summary.expectedLowOdo)} – ${fmtInt(summary.expectedHighOdo)}"
                        } else "—",
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "km",
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }

                if (summary.openLiters > 0.0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HeroMiniStatCard(
                            label = "FUEL ADDED",
                            value = String.format(Locale.US, "%.2f L", summary.openLiters),
                            sub = "$currencySymbol${summary.openCostInr.roundToInt()}",
                            modifier = Modifier.weight(1f)
                        )
                        HeroMiniStatCard(
                            label = "RATE USED",
                            value = fmtDec(summary.activeMileageKmPerL, 1),
                            sub = "km/L",
                            modifier = Modifier.weight(1f)
                        )
                        HeroMiniStatCard(
                            label = "START ODO",
                            value = fmtInt(summary.anchorOdo),
                            sub = "km",
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    Text(
                        text = "Log a Fill-Up after hitting Reserve to project your next range.",
                        color = Color.White.copy(alpha = 0.82f),
                        fontSize = 12.sp
                    )
                }
            }

            // Progress Track
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.Black.copy(alpha = 0.22f))
                ) {
                    val fraction = if (summary.expectedRangeKm > 0.0) {
                        (progressPct / 100f).coerceIn(0.04f, 1f)
                    } else 0f
                    if (fraction > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(fraction)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(Color.White.copy(alpha = 0.92f), HeroMint)
                                    )
                                )
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${runDone.roundToInt()} km run",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Target ~${summary.expectedReserveOdo?.let { fmtInt(it) + " km" } ?: "—"}",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (summary.expectedRangeKm > 0.0) "$progressPct%" else "—",
                        color = Color.White.copy(alpha = 0.82f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Read-only Live Odo Check (stacked header row so input never overlaps label)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.14f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "LIVE ODO CHECK",
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.7.sp
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "NOT SAVED",
                            color = Color.White.copy(alpha = 0.80f),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.5.sp
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = when {
                                kmLeftMid == null -> "Enter current odo"
                                kmLeftMid > 0 -> "~$kmLeftMid km left"
                                else -> "Reserve due now"
                            },
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                        if (kmLeftMid != null && kmLeftMid > 0) {
                            Text(
                                text = "Safe minimum: ${max(0, kmLeftLow ?: 0)} km",
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .width(108.dp)
                            .height(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White)
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicTextField(
                            value = liveOdoInput,
                            onValueChange = { s ->
                                if (s.isEmpty() || s.all { it.isDigit() || it == '.' }) {
                                    onLiveOdoChange(s)
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = TextStyle(
                                color = Color(0xFF11142B),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.End
                            ),
                            cursorBrush = SolidColor(HeroGradMid),
                            modifier = Modifier.weight(1f),
                            decorationBox = { inner ->
                                Box(contentAlignment = Alignment.CenterEnd) {
                                    if (liveOdoInput.isEmpty()) {
                                        Text(
                                            text = "Odo",
                                            color = Color(0xFF94A3B8),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    inner()
                                }
                            }
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "km",
                            color = Color(0xFF6B7088),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReserveLabTabContent(
    pal: MileagePalette,
    vehicles: List<String>,
    selectedVehicle: String,
    onSelectVehicle: (String) -> Unit,
    summary: ReserveLabSummary,
    currencySymbol: String,
    customRateInput: String,
    onCustomRateChange: (String) -> Unit,
    onSelectBaseline: (ReserveBaselineMode) -> Unit,
    liveOdoInput: String,
    onLiveOdoChange: (String) -> Unit,
    onToggleLapExcluded: (endEventId: String, currentlyExcluded: Boolean) -> Unit,
    autoSyncFuelLog: Boolean = true,
    existingFuelEntryIds: Set<String> = emptySet(),
    onDeleteEvent: (eventId: String) -> Unit,
    onCopyFillToFuelLog: (ReserveLabEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    var subTab by remember { mutableIntStateOf(0) } // 0 = Overview, 1 = Analytics, 2 = Log
    val dateFmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.US) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Vehicle Selector + TEST ONLY Badge
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(vehicles) { v ->
                        val isSel = selectedVehicle.equals(v, ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isSel) pal.blue else pal.s2,
                            modifier = Modifier.clickable { onSelectVehicle(v) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DirectionsCar,
                                    contentDescription = null,
                                    tint = if (isSel) Color.White else pal.t2,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = v,
                                    color = if (isSel) Color.White else pal.t1,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (autoSyncFuelLog) pal.okBg else pal.ambBg)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = if (autoSyncFuelLog) "SYNC ON" else "LAB ONLY",
                        color = if (autoSyncFuelLog) pal.ok else pal.amb,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    )
                }
            }
        }

        // Sub-tab switcher: Overview | Analytics | Log (N)
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = pal.s2,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        0 to "Overview",
                        1 to "Analytics",
                        2 to "Log (${summary.eventsDesc.size})"
                    ).forEach { (idx, label) ->
                        val active = subTab == idx
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) pal.s1 else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .clickable { subTab = idx }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    color = if (active) pal.ptx else pal.t2,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }

        when (subTab) {
            0 -> {
                // ==================== OVERVIEW ====================
                item {
                    ExpectedReserveHeroBanner(
                        summary = summary,
                        currencySymbol = currencySymbol,
                        liveOdoInput = liveOdoInput,
                        onLiveOdoChange = onLiveOdoChange
                    )
                }

                // Baseline Switcher with clear heading
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = pal.s1,
                        border = BorderStroke(1.dp, pal.bd),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "ESTIMATE RESERVE USING",
                                    color = pal.t1,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp
                                )
                                Text(
                                    text = summary.baselineMode.subtitle,
                                    color = pal.t2,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ReserveBaselineMode.entries.forEach { mode ->
                                    val isSel = summary.baselineMode == mode
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isSel) pal.t1 else pal.s2,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(36.dp)
                                            .clickable { onSelectBaseline(mode) }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = mode.shortLabel,
                                                color = if (isSel) pal.s1 else pal.t2,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                                if (summary.baselineMode == ReserveBaselineMode.CUSTOM) {
                                    Box(
                                        modifier = Modifier
                                            .width(64.dp)
                                            .height(36.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .border(1.dp, pal.bd, RoundedCornerShape(12.dp))
                                            .background(pal.s1)
                                            .padding(horizontal = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        BasicTextField(
                                            value = customRateInput,
                                            onValueChange = { s ->
                                                if (s.isEmpty() || s.count { it == '.' } <= 1 && s.all { it.isDigit() || it == '.' }) {
                                                    onCustomRateChange(s)
                                                }
                                            },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            textStyle = TextStyle(
                                                color = pal.t1,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                textAlign = TextAlign.Center
                                            ),
                                            cursorBrush = SolidColor(pal.blue),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 2x2 Summary KPIs
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            LabKpiCard(
                                pal = pal,
                                title = "Weighted avg",
                                value = summary.weightedAvgMileage?.let { fmtDec(it, 1) } ?: "—",
                                unit = "km/L",
                                valueColor = pal.blue,
                                footnote = "${summary.validLapCount} valid lap${if (summary.validLapCount == 1) "" else "s"}",
                                modifier = Modifier.weight(1f)
                            )
                            LabKpiCard(
                                pal = pal,
                                title = "Last exact lap",
                                value = summary.lastExactLap?.let { fmtDec(it.mileageKmPerL, 1) } ?: "—",
                                unit = "km/L",
                                valueColor = pal.t1,
                                footnote = summary.lastExactLap?.let { "${it.loadTag.label} · ${it.terrainTag.label}" } ?: "No completed lap",
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            LabKpiCard(
                                pal = pal,
                                title = "Cost per km",
                                value = summary.avgCostPerKm?.let { "$currencySymbol${fmtDec(it, 2)}" } ?: "—",
                                unit = "",
                                valueColor = pal.t1,
                                footnote = summary.predictionAccuracyPct?.let { "$it% accuracy" } ?: "Need 2+ laps",
                                modifier = Modifier.weight(1f)
                            )
                            LabKpiCard(
                                pal = pal,
                                title = "Total spent",
                                value = "$currencySymbol${fmtInt(summary.totalSpendInr)}",
                                unit = "",
                                valueColor = pal.t1,
                                footnote = "${fmtDec(summary.totalLiters, 2)} L filled",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            1 -> {
                // ==================== ANALYTICS ====================
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LabKpiCard(
                            pal = pal,
                            title = "Best / Worst",
                            value = if (summary.bestLap != null && summary.worstLap != null) {
                                "${fmtDec(summary.bestLap.mileageKmPerL, 1)} / ${fmtDec(summary.worstLap.mileageKmPerL, 1)}"
                            } else "—",
                            unit = "km/L",
                            valueColor = pal.ok,
                            footnote = "${summary.anomalyCount} flagged gap${if (summary.anomalyCount == 1) "" else "s"}",
                            modifier = Modifier.weight(1f)
                        )
                        LabKpiCard(
                            pal = pal,
                            title = "Per ${currencySymbol}100",
                            value = summary.kmPer100Inr?.let { fmtDec(it, 1) } ?: "—",
                            unit = "km",
                            valueColor = pal.blue,
                            footnote = summary.avgFuelPricePerLiter?.let { "Avg $currencySymbol${fmtDec(it, 2)}/L" } ?: "No fills",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Mileage Trend Bar Chart
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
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
                                Text(
                                    text = "Mileage Trend",
                                    color = pal.t1,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TrendDotLegend("Flat", HeroGradMid)
                                    TrendDotLegend("Hill", LabHillAmber)
                                    TrendDotLegend("Hwy", LabHighwayGreen)
                                }
                            }
                            MileageTrendBarChart(laps = summary.lapsChrono)
                        }
                    }
                }

                // Condition Breakdowns
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = pal.s1,
                        border = BorderStroke(1.dp, pal.bd),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = "Condition Breakdown",
                                color = pal.t1,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            BreakdownSection(pal, "Load (Single vs Doubles)", summary.loadBreakdown, HeroGradMid)
                            BreakdownSection(pal, "Terrain (Flat vs Hill)", summary.terrainBreakdown, LabHillAmber)
                            BreakdownSection(pal, "Route (City vs Highway)", summary.routeBreakdown, LabHighwayGreen)
                        }
                    }
                }

                // Expected vs Actual Deltas
                val deltaLaps = summary.lapsChrono.filter { it.expectedReserveOdo != null && it.deltaKm != null }
                if (deltaLaps.isNotEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = pal.s1,
                            border = BorderStroke(1.dp, pal.bd),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Expected vs Actual Reserve",
                                    color = pal.t1,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                deltaLaps.reversed().forEach { lap ->
                                    val delta = (lap.deltaKm ?: 0.0).roundToInt()
                                    val pos = delta >= 0
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Lap #${lap.index} · ${fmtInt(lap.endOdo)} km",
                                                color = pal.t1,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = "Expected ~${fmtInt(lap.expectedReserveOdo)} km · ${lap.loadTag.label}, ${lap.terrainTag.label}",
                                                color = pal.t2,
                                                fontSize = 11.sp
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(if (pos) pal.okBg else LabBadBg)
                                                .padding(horizontal = 9.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = if (pos) "+$delta km" else "$delta km",
                                                color = if (pos) pal.ok else LabBadRed,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                // ==================== LOG TIMELINE ====================
                if (summary.eventsDesc.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = pal.s1,
                            border = BorderStroke(1.dp, pal.bd),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.LocalGasStation,
                                    contentDescription = null,
                                    tint = pal.blue,
                                    modifier = Modifier.size(32.dp)
                                )
                                Text(
                                    text = "No Reserve Lab events yet",
                                    color = pal.t1,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Tap + Add Event to log Reserve Hits and Fill-Ups. Fill-Ups sync to Fuel Log & Ledger when enabled.",
                                    color = pal.t2,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    items(summary.eventsDesc, key = { it.id }) { event ->
                        val matchingLap = summary.lapsChrono.firstOrNull { it.endEventId == event.id }
                        ReserveLabEventCard(
                            pal = pal,
                            event = event,
                            lap = matchingLap,
                            currencySymbol = currencySymbol,
                            formattedDate = dateFmt.format(Date(event.timestampMs)),
                            onToggleExclude = {
                                if (matchingLap != null) {
                                    onToggleLapExcluded(matchingLap.endEventId, matchingLap.isExcluded)
                                }
                            },
                            isCopiedToFuelLog = event.copiedToFuelLogId != null && event.copiedToFuelLogId in existingFuelEntryIds,
                            onCopyToFuelLog = { onCopyFillToFuelLog(event) },
                            onDelete = { onDeleteEvent(event.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LabKpiCard(
    pal: MileagePalette,
    title: String,
    value: String,
    unit: String,
    valueColor: Color,
    footnote: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = pal.s1,
        border = BorderStroke(1.dp, pal.bd),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                color = pal.t2,
                fontSize = 12.sp,
                maxLines = 1
            )
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = value,
                    color = valueColor,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (unit.isNotEmpty()) {
                    Text(
                        text = unit,
                        color = pal.t2,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }
            }
            Text(
                text = footnote,
                color = pal.t3,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TrendDotLegend(label: String, color: Color) {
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
            color = Color(0xFF5B6075),
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun MileageTrendBarChart(laps: List<ReserveLabLap>) {
    if (laps.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Log 2+ reserve hits to plot your mileage trend.",
                color = Color(0xFF5B6075),
                fontSize = 12.sp
            )
        }
        return
    }
    val maxVal = max(10.0, laps.maxOf { it.mileageKmPerL } * 1.15)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp)
        ) {
            val count = laps.size
            val slotW = size.width / count.toFloat()
            val barW = (slotW * 0.56f).coerceIn(18.dp.toPx(), 40.dp.toPx())
            val chartH = size.height - 6.dp.toPx()

            laps.forEachIndexed { idx, lap ->
                val ratio = (lap.mileageKmPerL / maxVal).toFloat().coerceIn(0.06f, 1f)
                val barH = chartH * ratio
                val x = idx * slotW + (slotW - barW) / 2f
                val y = chartH - barH
                val barColor = when {
                    lap.isExcluded -> Color(0xFFE4A3A3)
                    lap.terrainTag == LapTerrainTag.HILL -> LabHillAmber
                    lap.routeTag == LapRouteTag.HIGHWAY -> LabHighwayGreen
                    else -> HeroGradMid
                }
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(x, y),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                )
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            laps.forEach { lap ->
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = fmtDec(lap.mileageKmPerL, 1),
                        color = if (lap.isExcluded) LabBadRed else Color(0xFF11142B),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    Text(
                        text = "L${lap.index}",
                        color = Color(0xFF6B7088),
                        fontSize = 9.5.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun BreakdownSection(
    pal: MileagePalette,
    heading: String,
    items: List<ReserveLabBreakdownItem>,
    barColor: Color
) {
    if (items.isEmpty()) return
    val maxAvg = max(1.0, items.maxOf { it.avgMileageKmPerL })
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = heading,
            color = pal.t2,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold
        )
        items.forEach { item ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${item.label} (${item.lapCount})",
                        color = pal.t1,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "${fmtDec(item.avgMileageKmPerL, 1)} km/L",
                        color = pal.t1,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(pal.s2)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth((item.avgMileageKmPerL / maxAvg).toFloat().coerceIn(0.05f, 1f))
                            .clip(RoundedCornerShape(999.dp))
                            .background(barColor)
                    )
                }
            }
        }
    }
}

@Composable
private fun ReserveLabEventCard(
    pal: MileagePalette,
    event: ReserveLabEvent,
    lap: ReserveLabLap?,
    currencySymbol: String,
    formattedDate: String,
    isCopiedToFuelLog: Boolean,
    onToggleExclude: () -> Unit,
    onCopyToFuelLog: () -> Unit,
    onDelete: () -> Unit
) {
    val isReserve = event.type == ReserveLabEventType.RESERVE_HIT
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = pal.s1,
        border = BorderStroke(
            1.dp,
            when {
                lap?.isExcluded == true -> LabBadRed.copy(alpha = 0.45f)
                else -> pal.bd
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${fmtInt(event.odometerKm)} km",
                            color = pal.t1,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (isReserve) pal.ambBg else pal.pbg)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (isReserve) "Reserve Hit" else "Fill-Up",
                                color = if (isReserve) pal.amb else pal.ptx,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (!isReserve && event.liters < 2.5) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(pal.ambBg)
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Low-sample",
                                    color = pal.amb,
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Text(
                        text = buildString {
                            append(formattedDate)
                            if (event.city.isNotBlank()) {
                                append(" · ")
                                append(event.city)
                            }
                        },
                        color = pal.t2,
                        fontSize = 11.sp
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    if (isReserve && lap != null) {
                        Text(
                            text = "${fmtDec(lap.mileageKmPerL, 1)} km/L",
                            color = if (lap.isExcluded) LabBadRed else pal.blue,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${fmtInt(lap.distanceKm)} km · ${fmtDec(lap.liters, 2)} L",
                            color = pal.t2,
                            fontSize = 10.5.sp
                        )
                    } else if (!isReserve) {
                        Text(
                            text = "$currencySymbol${event.amountInr.roundToInt()}",
                            color = pal.t1,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${fmtDec(event.liters, 2)} L @ $currencySymbol${fmtDec(event.pricePerLiter, 2)}",
                            color = pal.t2,
                            fontSize = 10.5.sp
                        )
                    }
                }
            }

            if (isReserve) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TagPill(event.loadTag.label, pal.s2, pal.t1)
                    TagPill(
                        event.terrainTag.label,
                        if (event.terrainTag == LapTerrainTag.HILL) pal.ambBg else pal.s2,
                        if (event.terrainTag == LapTerrainTag.HILL) pal.amb else pal.t1
                    )
                    TagPill(
                        event.routeTag.label,
                        if (event.routeTag == LapRouteTag.HIGHWAY) pal.okBg else pal.s2,
                        if (event.routeTag == LapRouteTag.HIGHWAY) pal.ok else pal.t1
                    )
                    if (event.triggerTag != ReserveTriggerTag.NORMAL) {
                        TagPill(event.triggerTag.label, pal.pbg, pal.ptx)
                    }
                }
            }

            if (lap != null && lap.isAnomaly) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(LabBadBg)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = LabBadRed,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Possible missed fill (>1.35× median). Excluded from avg by default.",
                        color = LabBadRed,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            if (event.note.isNotBlank()) {
                Text(
                    text = event.note,
                    color = pal.t2,
                    fontSize = 11.5.sp
                )
            }

            // Action row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (lap != null) {
                    Text(
                        text = if (lap.isExcluded) "Include in avg" else "Exclude from avg",
                        color = if (lap.isExcluded) pal.ok else pal.t2,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { onToggleExclude() }
                    )
                } else if (!isReserve) {
                    if (isCopiedToFuelLog) {
                        Text(
                            text = "Synced to Fuel Log",
                            color = pal.ok,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.clickable { onCopyToFuelLog() }
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = null,
                                tint = pal.blue,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Copy to Fuel Log",
                                color = pal.blue,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.width(1.dp))
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Delete event",
                        tint = LabBadRed,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TagPill(label: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private enum class LabLogMode { RESERVE, FILL, BOTH }

@Composable
internal fun AddReserveLabEventDialog(
    pal: MileagePalette,
    vehicleName: String,
    defaultPricePerLiter: Double,
    lastKnownOdo: Double?,
    currencySymbol: String,
    initialAutoSyncFuelLog: Boolean,
    onDismiss: () -> Unit,
    onSave: (List<ReserveLabEvent>, Boolean) -> Unit
) {
    var mode by remember { mutableStateOf(LabLogMode.RESERVE) }
    var odoInput by remember { mutableStateOf("") }
    var fillOdoInput by remember { mutableStateOf("") }
    var fillOdoManuallyEdited by remember { mutableStateOf(false) }
    var amountInput by remember { mutableStateOf("") }
    var priceInput by remember {
        mutableStateOf(if (defaultPricePerLiter > 0.0) String.format(Locale.US, "%.2f", defaultPricePerLiter) else "108.03")
    }
    var litersInput by remember { mutableStateOf("") }
    var cityInput by remember { mutableStateOf("") }
    var noteInput by remember { mutableStateOf("") }

    var syncToFuelLog by remember { mutableStateOf(initialAutoSyncFuelLog) }
    var loadTag by remember { mutableStateOf(LapLoadTag.SINGLE) }
    var terrainTag by remember { mutableStateOf(LapTerrainTag.FLAT) }
    var routeTag by remember { mutableStateOf(LapRouteTag.CITY) }
    var triggerTag by remember { mutableStateOf(ReserveTriggerTag.NORMAL) }

    val includeReserve = mode == LabLogMode.RESERVE || mode == LabLogMode.BOTH
    val includeFill = mode == LabLogMode.FILL || mode == LabLogMode.BOTH

    fun recalcFromAmountAndPrice(amtStr: String, priceStr: String) {
        val a = amtStr.toDoubleOrNull()
        val p = priceStr.toDoubleOrNull()
        if (a != null && p != null && p > 0.0) {
            litersInput = String.format(Locale.US, "%.2f", a / p)
        }
    }

    fun recalcFromLitersAndPrice(litStr: String, priceStr: String) {
        val l = litStr.toDoubleOrNull()
        val p = priceStr.toDoubleOrNull()
        if (l != null && p != null && p > 0.0) {
            amountInput = String.format(Locale.US, "%.2f", l * p)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = pal.s1,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Add Reserve Lab Event",
                    color = pal.t1,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = when {
                        mode == LabLogMode.BOTH && syncToFuelLog -> {
                            val previewTitle = if (cityInput.isNotBlank()) "Petrol - ${cityInput.trim()}" else "Petrol - $vehicleName"
                            "Logs Reserve Hit + Fill-Up together & syncs $previewTitle."
                        }
                        mode == LabLogMode.BOTH -> "Logs Reserve Hit + Fill-Up together in one step."
                        includeFill && syncToFuelLog -> {
                            val previewTitle = if (cityInput.isNotBlank()) "Petrol - ${cityInput.trim()}" else "Petrol - $vehicleName"
                            "Saves to Reserve Lab, Fuel Log & Ledger ($previewTitle)."
                        }
                        else -> "Log for $vehicleName. Reserve Hits anchor the next Fill-Up."
                    },
                    color = pal.t2,
                    fontSize = 12.sp
                )

                // 3-Way Mode Toggle: Reserve | Fill-Up | Both
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(pal.s2)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        LabLogMode.RESERVE to "Reserve",
                        LabLogMode.FILL to "Fill-Up",
                        LabLogMode.BOTH to "Both"
                    ).forEach { (m, lbl) ->
                        val active = mode == m
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) pal.s1 else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clickable {
                                    mode = m
                                    if (m == LabLogMode.BOTH && !fillOdoManuallyEdited) {
                                        fillOdoInput = odoInput
                                    }
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = lbl,
                                    color = if (active) pal.ptx else pal.t2,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // Primary Odometer (Reserve odo when Reserve or Both, Fill odo when Fill-Up)
                OutlinedTextField(
                    value = odoInput,
                    onValueChange = {
                        odoInput = it
                        if (mode == LabLogMode.BOTH && !fillOdoManuallyEdited) {
                            fillOdoInput = it
                        }
                    },
                    label = { Text(if (mode == LabLogMode.BOTH) "Reserve Hit Odo (km)" else "Odometer (km)") },
                    placeholder = { Text(lastKnownOdo?.let { "Last: ${fmtInt(it)} km" } ?: "e.g. 74470") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (mode == LabLogMode.BOTH) {
                    OutlinedTextField(
                        value = fillOdoInput,
                        onValueChange = {
                            fillOdoManuallyEdited = true
                            fillOdoInput = it
                        },
                        label = { Text("Fill-Up Odo (km)") },
                        placeholder = { Text("Same as reserve or bunk reading") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (includeFill) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = amountInput,
                            onValueChange = {
                                amountInput = it
                                recalcFromAmountAndPrice(it, priceInput)
                            },
                            label = { Text("Amount ($currencySymbol)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = priceInput,
                            onValueChange = {
                                priceInput = it
                                recalcFromAmountAndPrice(amountInput, it)
                            },
                            label = { Text("Price / L") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = litersInput,
                        onValueChange = {
                            litersInput = it
                            recalcFromLitersAndPrice(it, priceInput)
                        },
                        label = { Text("Liters") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (includeReserve) {
                    // Lap Context Tags for Reserve Hit
                    TagSelectorRow("Load", LapLoadTag.entries.map { it to it.label }, loadTag) { loadTag = it }
                    TagSelectorRow("Terrain", LapTerrainTag.entries.map { it to it.label }, terrainTag) { terrainTag = it }
                    TagSelectorRow("Route", LapRouteTag.entries.map { it to it.label }, routeTag) { routeTag = it }
                    TagSelectorRow("Trigger", ReserveTriggerTag.entries.map { it to it.label }, triggerTag) { triggerTag = it }
                }

                OutlinedTextField(
                    value = cityInput,
                    onValueChange = { cityInput = it },
                    label = { Text("City") },
                    placeholder = { Text("e.g. Karur, Chennai") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    label = { Text("Note") },
                    placeholder = { Text("Traffic, slope, headwind...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (includeFill) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = pal.s2,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "Add to Fuel Log & Ledger",
                                    color = pal.t1,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (cityInput.isNotBlank()) "Ledger title: Petrol - ${cityInput.trim()}" else "Ledger title: Petrol - $vehicleName",
                                    color = pal.t2,
                                    fontSize = 11.sp
                                )
                            }
                            Switch(
                                checked = syncToFuelLog,
                                onCheckedChange = { syncToFuelLog = it }
                            )
                        }
                    }
                }

                val odoVal = odoInput.toDoubleOrNull()
                val fillOdoVal = if (mode == LabLogMode.BOTH) {
                    fillOdoInput.toDoubleOrNull()?.takeIf { it > 0.0 } ?: odoVal
                } else {
                    odoVal
                }
                val fillValid = if (includeFill) {
                    (amountInput.toDoubleOrNull() ?: 0.0) > 0.0 && (litersInput.toDoubleOrNull() ?: 0.0) > 0.0
                } else true
                val canSave = odoVal != null && odoVal > 0.0 && fillValid && (!includeFill || (fillOdoVal != null && fillOdoVal > 0.0))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            if (!canSave || odoVal == null) return@Button
                            val now = System.currentTimeMillis()
                            val eventsToSave = mutableListOf<ReserveLabEvent>()
                            if (includeReserve) {
                                eventsToSave.add(
                                    ReserveLabEvent(
                                        vehicleName = vehicleName,
                                        type = ReserveLabEventType.RESERVE_HIT,
                                        odometerKm = odoVal,
                                        timestampMs = now,
                                        city = cityInput.trim(),
                                        note = noteInput.trim(),
                                        loadTag = loadTag,
                                        terrainTag = terrainTag,
                                        routeTag = routeTag,
                                        triggerTag = triggerTag
                                    )
                                )
                            }
                            if (includeFill && fillOdoVal != null) {
                                eventsToSave.add(
                                    ReserveLabEvent(
                                        vehicleName = vehicleName,
                                        type = ReserveLabEventType.FILL_UP,
                                        odometerKm = fillOdoVal,
                                        timestampMs = if (includeReserve) now + 1_000L else now,
                                        amountInr = amountInput.toDoubleOrNull() ?: 0.0,
                                        pricePerLiter = priceInput.toDoubleOrNull() ?: 0.0,
                                        liters = litersInput.toDoubleOrNull() ?: 0.0,
                                        city = cityInput.trim(),
                                        note = noteInput.trim(),
                                        loadTag = loadTag,
                                        terrainTag = terrainTag,
                                        routeTag = routeTag,
                                        triggerTag = triggerTag
                                    )
                                )
                            }
                            onSave(eventsToSave, syncToFuelLog)
                        },
                        enabled = canSave,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = pal.blue),
                        modifier = Modifier.weight(1f).height(46.dp)
                    ) {
                        Text(if (mode == LabLogMode.BOTH) "Save Both" else "Save", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> TagSelectorRow(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            text = title,
            color = Color(0xFF5B6075),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { (value, label) ->
                val isSel = selected == value
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSel) HeroGradMid else Color(0xFFEEF0FA),
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clickable { onSelect(value) }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            color = if (isSel) Color.White else Color(0xFF5B6075),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
