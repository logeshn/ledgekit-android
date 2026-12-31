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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ledgekit.app.data.IndianPetroleumCatalog
import com.ledgekit.app.data.LapLoadTag
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.LapRouteTag
import com.ledgekit.app.data.LapSpeedTag
import com.ledgekit.app.data.LapTerrainTag
import com.ledgekit.app.data.MileageRidingInsights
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
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitLetterSpacing
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import com.ledgekit.app.ui.components.ledgeKitOutlinedButtonColors
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape
import com.ledgekit.app.ui.components.ledgeKitSwitchColors

private val HeroGradStart = CoreColors.Primary400
private val HeroGradMid = CoreColors.Primary500
private val HeroGradEnd = CoreColors.Primary700
private val HeroMint = CoreColors.Green300
private val HeroMintDot = CoreColors.Green400
private val LabBadRed = CoreColors.Red700
private val LabBadBg = CoreColors.Red100
private val LabHillAmber = CoreColors.Yellow700
private val LabHighwayGreen = CoreColors.Green700

private fun fmtInt(v: Double?): String {
    if (v == null) return "—"
    return Money.formatNumber(v, maxDecimals = 2, grouped = true)
}

private fun fmtDec(v: Double?, decimals: Int = 1): String {
    if (v == null) return "—"
    return Money.formatNumber(v, maxDecimals = decimals.coerceIn(1, 2), grouped = false)
}

@Composable
internal fun FuelLogReserveHeroBanner(
    summary: VehicleMileageSummary,
    @Suppress("UNUSED_PARAMETER") profile: VehicleProfile,
    fallbackRateKmPerL: Double = 42.0,
    baselineMode: ReserveBaselineMode = ReserveBaselineMode.ROLLING_3,
    onSelectBaseline: (ReserveBaselineMode) -> Unit = {},
    customRateInput: String = "",
    onCustomRateChange: (String) -> Unit = {},
    liveOdoInput: String = "",
    onLiveOdoChange: (String) -> Unit = {},
    excludedEntryIds: Set<String> = emptySet(),
    modifier: Modifier = Modifier
) {
    val validRates = remember(summary.entriesWithMetrics, excludedEntryIds) {
        summary.entriesWithMetrics
            .filter { it.mileageKmPerL != null && it.entry.id !in excludedEntryIds }
            .mapNotNull { it.mileageKmPerL }
    }
    val customParsed = customRateInput.toDoubleOrNull()?.takeIf { it > 0.0 }
    val resolvedRateAndLabel = when (baselineMode) {
        ReserveBaselineMode.CUSTOM -> {
            if (customParsed != null) customParsed to "km/L custom"
            else (validRates.firstOrNull() ?: fallbackRateKmPerL) to "km/L est."
        }
        ReserveBaselineMode.LAST_LAP -> {
            val v = validRates.firstOrNull()
            if (v != null) v to "km/L last" else fallbackRateKmPerL to "km/L est."
        }
        ReserveBaselineMode.ROLLING_3 -> {
            val v = validRates.take(3).takeIf { it.isNotEmpty() }?.average()
            if (v != null) v to "km/L rolling 3" else fallbackRateKmPerL to "km/L est."
        }
    }
    val activeRate = resolvedRateAndLabel.first
    val rateSubLabel = resolvedRateAndLabel.second
    val band = ReserveLabStore.computeExpectedReserveBand(
        openLiters = summary.openReserveLiters,
        anchorOdo = summary.openReserveStartOdo,
        rateKmPerL = activeRate
    )
    val expectedRangeKm = if (summary.openReserveLiters > 0.0) summary.openReserveLiters * activeRate else 0.0
    val liveOdo = liveOdoInput.toDoubleOrNull()?.takeIf { it > 0.0 }
    val liveCheckText = when {
        band == null -> "Log a reserve fill to track remaining km"
        liveOdo == null -> "Enter current odo to check remaining km"
        liveOdo >= band.third -> "Past expected reserve window — refuel soon"
        else -> {
            val remLow = (band.first - liveOdo).coerceAtLeast(0.0)
            val remHigh = (band.third - liveOdo).coerceAtLeast(0.0)
            "~${Money.formatNumber(remLow, maxDecimals = 1, grouped = false)} – ${Money.formatNumber(remHigh, maxDecimals = 1, grouped = false)} km left to reserve"
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(HeroGradStart, HeroGradMid, HeroGradEnd)
                )
            )
            .padding(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "EXPECTED RESERVE",
                    color = CoreColors.Grayscale00.copy(alpha = 0.82f),
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = LedgeKitLetterSpacing.Wider,
                    maxLines = 1
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(CoreColors.Grayscale00.copy(alpha = 0.20f))
                        .border(1.dp, CoreColors.Grayscale00.copy(alpha = 0.22f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (expectedRangeKm > 0.0) "+${expectedRangeKm.roundToInt()} km" else "Log fill",
                        color = CoreColors.Grayscale00,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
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
                    text = if (band != null) "${fmtInt(band.first)} – ${fmtInt(band.third)}" else "—",
                    color = CoreColors.Grayscale00,
                    fontSize = LedgeKitTextStyles.Heading5.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = LedgeKitLetterSpacing.Tight,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "km",
                    color = CoreColors.Grayscale00.copy(alpha = 0.78f),
                    fontSize = LedgeKitTextStyles.Body6.fontSize,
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
                    value = "${Money.formatNumber(summary.openReserveLiters, maxDecimals = 2, grouped = false)} L",
                    sub = if (summary.hasOpenReserveCycle) "open cycle" else "no pool",
                    modifier = Modifier.weight(1f)
                )
                HeroMiniStatCard(
                    label = "RATE USED",
                    value = fmtDec(activeRate, 1),
                    sub = rateSubLabel,
                    modifier = Modifier.weight(1f)
                )
                HeroMiniStatCard(
                    label = "START ODO",
                    value = fmtInt(summary.openReserveStartOdo),
                    sub = "km",
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(color = CoreColors.Grayscale00.copy(alpha = 0.18f))

            // Inline baseline selector pills (folded from Reserve Lab)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val modes = listOf(
                    ReserveBaselineMode.ROLLING_3 to "Rolling 3",
                    ReserveBaselineMode.LAST_LAP to "Last fill",
                    ReserveBaselineMode.CUSTOM to "Custom"
                )
                items(modes) { (mode, label) ->
                    val isSel = baselineMode == mode
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(
                                if (isSel) CoreColors.Grayscale00
                                else CoreColors.Grayscale00.copy(alpha = 0.12f)
                            )
                            .border(
                                1.dp,
                                if (isSel) CoreColors.Grayscale00 else CoreColors.Grayscale00.copy(alpha = 0.24f),
                                RoundedCornerShape(999.dp)
                            )
                            .clickable { onSelectBaseline(mode) }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = label,
                            color = if (isSel) HeroGradStart else CoreColors.Grayscale00.copy(alpha = 0.92f),
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }

            if (baselineMode == ReserveBaselineMode.CUSTOM) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CoreColors.Grayscale00.copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Custom km/L:",
                        color = CoreColors.Grayscale00.copy(alpha = 0.85f),
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    BasicTextField(
                        value = customRateInput,
                        onValueChange = onCustomRateChange,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        textStyle = TextStyle(
                            color = CoreColors.Grayscale00,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold
                        ),
                        cursorBrush = SolidColor(CoreColors.Grayscale00),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            if (customRateInput.isBlank()) {
                                Text(
                                    text = "e.g. 44.0",
                                    color = CoreColors.Grayscale00.copy(alpha = 0.55f),
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize
                                )
                            }
                            inner()
                        }
                    )
                }
            }

            // Compact Live Odometer check row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(CoreColors.Grayscale100.copy(alpha = 0.18f))
                    .border(1.dp, CoreColors.Grayscale00.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(92.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(CoreColors.Grayscale00.copy(alpha = 0.16f))
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    BasicTextField(
                        value = liveOdoInput,
                        onValueChange = onLiveOdoChange,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        textStyle = TextStyle(
                            color = CoreColors.Grayscale00,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold
                        ),
                        cursorBrush = SolidColor(CoreColors.Grayscale00),
                        modifier = Modifier.fillMaxWidth(),
                        decorationBox = { inner ->
                            if (liveOdoInput.isBlank()) {
                                Text(
                                    text = "Live odo...",
                                    color = CoreColors.Grayscale00.copy(alpha = 0.65f),
                                    fontSize = LedgeKitTextStyles.Micro.fontSize
                                )
                            }
                            inner()
                        }
                    )
                }
                Text(
                    text = liveCheckText,
                    color = CoreColors.Grayscale00.copy(alpha = 0.94f),
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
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
            .background(CoreColors.Grayscale00.copy(alpha = 0.14f))
            .border(1.dp, CoreColors.Grayscale00.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            color = CoreColors.Grayscale00.copy(alpha = 0.68f),
            fontSize = LedgeKitTextStyles.MicroXs.fontSize,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = LedgeKitLetterSpacing.Wider,
            maxLines = 1
        )
        Text(
            text = value,
            color = CoreColors.Grayscale00,
            fontSize = LedgeKitTextStyles.Body6.fontSize,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
        Text(
            text = sub,
            color = CoreColors.Grayscale00.copy(alpha = 0.78f),
            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
            maxLines = 1
        )
    }
}

@Composable
internal fun ExpectedReserveHeroBanner(
    summary: ReserveLabSummary,
    liveOdoInput: String,
    onLiveOdoChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val liveOdo = liveOdoInput.toDoubleOrNull()
    val anchorOdo = summary.anchorOdo
    val isTankDryMode = summary.isOnReserveOnly &&
        summary.expectedTankDryOdo != null &&
        summary.expectedTankDryRangeKm > 0.0
    val activeRangeKm = if (isTankDryMode) summary.expectedTankDryRangeKm else summary.expectedRangeKm
    val activeTargetOdo = if (isTankDryMode) summary.expectedTankDryOdo else summary.expectedReserveOdo
    val activeLowOdo = if (isTankDryMode) summary.expectedTankDryLowOdo else summary.expectedLowOdo
    val activeHighOdo = if (isTankDryMode) summary.expectedTankDryHighOdo else summary.expectedHighOdo
    val runDone = if (liveOdo != null && anchorOdo != null && liveOdo >= anchorOdo) {
        liveOdo - anchorOdo
    } else 0.0
    val kmLeftExact = if (activeRangeKm > 0.0) {
        max(0.0, activeRangeKm - runDone)
    } else null
    val progressPct = if (activeRangeKm > 0.0) {
        ((runDone / activeRangeKm) * 100.0).roundToInt().coerceIn(0, 100)
    } else 0
    val remainingFraction = if (activeRangeKm > 0.0) {
        (1f - (progressPct / 100f)).coerceIn(0.05f, 1f)
    } else 0f
    val barColor = when {
        progressPct >= 85 -> CoreColors.Red200
        isTankDryMode || progressPct >= 65 -> CoreColors.Yellow300
        else -> HeroMint
    }
    val chipBg = if (isTankDryMode || progressPct >= 80) {
        CoreColors.Yellow500.copy(alpha = 0.30f)
    } else {
        CoreColors.Grayscale00.copy(alpha = 0.16f)
    }
    val chipBorder = if (isTankDryMode || progressPct >= 80) {
        CoreColors.Yellow300.copy(alpha = 0.55f)
    } else {
        CoreColors.Grayscale00.copy(alpha = 0.22f)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(HeroGradMid, HeroGradEnd)
                )
            )
            .padding(16.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                val expectedOdoText = when {
                    activeLowOdo != null && activeHighOdo != null ->
                        "${fmtInt(activeLowOdo.roundToInt().toDouble())} – ${fmtInt(activeHighOdo.roundToInt().toDouble())}"
                    activeTargetOdo != null -> "~${fmtInt(activeTargetOdo.roundToInt().toDouble())}"
                    else -> "—"
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (isTankDryMode) "Expected tank dry" else "Expected reserve",
                        color = CoreColors.Grayscale00.copy(alpha = 0.84f),
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1
                    )
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = expectedOdoText,
                            color = CoreColors.Grayscale00,
                            fontSize = LedgeKitTextStyles.Heading5.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = LedgeKitLetterSpacing.Tight,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (activeTargetOdo != null) {
                            Text(
                                text = "km",
                                color = CoreColors.Grayscale00.copy(alpha = 0.86f),
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(bottom = 3.dp)
                            )
                        }
                    }
                    if (kmLeftExact != null) {
                        val subtitleText = if (isTankDryMode) {
                            "~${fmtDec(kmLeftExact, 1)} km left · ${fmtDec(summary.reserveCapacityLiters, 1)} L reserve @ ${fmtDec(summary.activeMileageKmPerL, 1)} km/L"
                        } else {
                            "~${fmtDec(kmLeftExact, 1)} km left · ${fmtDec(summary.openLiters, 2)} L @ ${fmtDec(summary.activeMileageKmPerL, 1)} km/L"
                        }
                        Text(
                            text = subtitleText,
                            color = CoreColors.Grayscale00.copy(alpha = 0.90f),
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(chipBg)
                        .border(1.dp, chipBorder, RoundedCornerShape(999.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = when {
                            activeRangeKm <= 0.0 -> "Waiting for fill"
                            isTankDryMode && progressPct >= 85 -> "Tank dry soon"
                            isTankDryMode -> "On reserve · $progressPct%"
                            progressPct >= 85 -> "Reserve soon"
                            else -> "$progressPct% used"
                        },
                        color = CoreColors.Grayscale00,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            // Remaining-fuel Progress Bar
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(CoreColors.Primary800.copy(alpha = 0.55f))
                ) {
                    if (remainingFraction > 0f) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(remainingFraction)
                                .clip(RoundedCornerShape(999.dp))
                                .background(barColor)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${fmtDec(runDone, 1)} km run",
                        color = CoreColors.Grayscale00.copy(alpha = 0.90f),
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Target ~${activeTargetOdo?.let { fmtInt(it) + " km" } ?: "—"}",
                        color = CoreColors.Grayscale00.copy(alpha = 0.92f),
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Clean Live Odo Check panel (no NOT SAVED tag)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(CoreColors.Grayscale00.copy(alpha = 0.12f))
                    .border(1.dp, CoreColors.Grayscale00.copy(alpha = 0.18f), RoundedCornerShape(16.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = "Live odo check",
                            color = CoreColors.Grayscale00,
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        Text(
                            text = "Last reserve: ${anchorOdo?.let { fmtInt(it) + " km" } ?: "—"}",
                            color = CoreColors.Grayscale00.copy(alpha = 0.80f),
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                    Row(
                        modifier = Modifier
                            .width(128.dp)
                            .height(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(CoreColors.Grayscale00)
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicTextField(
                            value = liveOdoInput,
                            onValueChange = { s ->
                                if (s.isEmpty() || (s.count { it == '.' } <= 1 && s.all { it.isDigit() || it == '.' })) {
                                    onLiveOdoChange(s)
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            textStyle = TextStyle(
                                color = CoreColors.Grayscale950,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.End
                            ),
                            cursorBrush = SolidColor(HeroGradMid),
                            modifier = Modifier.weight(1f),
                            decorationBox = { inner ->
                                Box(contentAlignment = Alignment.CenterEnd) {
                                    if (liveOdoInput.isEmpty()) {
                                        Text(
                                            text = anchorOdo?.let { Money.formatEditable(it) } ?: "Odo",
                                            color = CoreColors.Grayscale500,
                                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    }
                                    inner()
                                }
                            }
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "km",
                            color = CoreColors.Grayscale600,
                            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                if (anchorOdo != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Quick check:",
                            color = CoreColors.Grayscale00.copy(alpha = 0.78f),
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.Medium
                        )
                        listOf("+15 km" to 15.0, "+35 km" to 35.0, "Reset" to 0.0).forEach { (label, delta) ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(CoreColors.Grayscale00.copy(alpha = 0.12f))
                                    .border(1.dp, CoreColors.Grayscale00.copy(alpha = 0.24f), RoundedCornerShape(999.dp))
                                    .clickable {
                                        if (delta == 0.0) {
                                            onLiveOdoChange("")
                                        } else {
                                            onLiveOdoChange(Money.formatEditable(anchorOdo + delta))
                                        }
                                    }
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = label,
                                    color = CoreColors.Grayscale00,
                                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                                    fontWeight = FontWeight.Medium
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
    selectedProfile: VehicleProfile? = null,
    onAddVehicle: () -> Unit = {},
    onEditVehicle: () -> Unit = {},
    onAddEvent: () -> Unit = {},
    existingFuelEntryIds: Set<String> = emptySet(),
    onDeleteEvent: (eventId: String) -> Unit,
    onEditCard: (reserveEvent: ReserveLabEvent?, fillEvent: ReserveLabEvent?) -> Unit = { _, _ -> },
    onCopyFillToFuelLog: (ReserveLabEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    // 0 = Log (first & default), 1 = Overview (second), 2 = Analytics (third)
    var subTab by remember { mutableIntStateOf(0) }
    var selectedLapForMath by remember { mutableStateOf<ReserveLabLap?>(null) }
    val ridingReport = remember(summary) { MileageRidingInsights.compute(summary) }
    val lapsByEndEventId = remember(summary.lapsChrono) { summary.lapsChrono.associateBy { it.endEventId } }
    val dateFmt = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.US) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Unified compact Vehicle + Tank bar (16dp radius)
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = pal.s1,
                border = BorderStroke(1.dp, pal.bd),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(vehicles) { v ->
                            val isSel = selectedVehicle.equals(v, ignoreCase = true)
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isSel) pal.blue else pal.s2,
                                modifier = Modifier.clickable { onSelectVehicle(v) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DirectionsCar,
                                        contentDescription = null,
                                        tint = if (isSel) CoreColors.Grayscale00 else pal.t2,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = v,
                                        color = if (isSel) CoreColors.Grayscale00 else pal.t2,
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        item {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = pal.s2,
                                modifier = Modifier.clickable(onClick = onAddVehicle)
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = "Add vehicle",
                                        tint = pal.blue,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (selectedProfile != null) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onEditVehicle)
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "${fmtInt(selectedProfile.tankCapacityLiters)}L · ${fmtInt(selectedProfile.reserveCapacityLiters)}L res",
                                color = pal.t3,
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                            Text(
                                text = "Edit",
                                color = pal.blue,
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Sub-tab switcher: Log (N) | Overview | Analytics
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = pal.s2,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    listOf(
                        0 to "Log (${buildPairedLogCards(summary.eventsDesc).size})",
                        1 to "Overview",
                        2 to "Analytics"
                    ).forEach { (idx, label) ->
                        val active = subTab == idx
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) pal.s1 else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .height(34.dp)
                                .clickable { subTab = idx }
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

        when (subTab) {
            0 -> {
                // ==================== LOG TIMELINE (FIRST) ====================
                if (summary.eventsDesc.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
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
                                    text = "No fuel events yet",
                                    color = pal.t1,
                                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Tap + Add Event to log Reserve Hits and Fill-Ups. Fill-Ups sync to Expense Ledger when enabled.",
                                    color = pal.t2,
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(4.dp))
                                Button(
                                    onClick = onAddEvent,
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = pal.blue)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Add Event", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                } else {
                    // Compact Expected Reserve / Expected Tank Dry Strip (taps straight to Overview for live odo check)
                    val isTankDryStrip = summary.isOnReserveOnly &&
                        summary.expectedTankDryOdo != null &&
                        summary.expectedTankDryRangeKm > 0.0
                    val stripTargetOdo = if (isTankDryStrip) summary.expectedTankDryOdo else summary.expectedReserveOdo
                    val stripRangeKm = if (isTankDryStrip) summary.expectedTankDryRangeKm else summary.expectedRangeKm
                    val stripLowOdo = if (isTankDryStrip) summary.expectedTankDryLowOdo else summary.expectedLowOdo
                    val stripHighOdo = if (isTankDryStrip) summary.expectedTankDryHighOdo else summary.expectedHighOdo
                    if (stripTargetOdo != null && stripRangeKm > 0.0) {
                        item(key = "lab_expected_reserve_strip") {
                            val liveOdoVal = liveOdoInput.toDoubleOrNull()
                            val anchorVal = summary.anchorOdo
                            val runDoneVal = if (liveOdoVal != null && anchorVal != null && liveOdoVal >= anchorVal) {
                                liveOdoVal - anchorVal
                            } else 0.0
                            val kmLeftVal = max(0.0, stripRangeKm - runDoneVal)
                            val rangeText = if (stripLowOdo != null && stripHighOdo != null) {
                                "${fmtInt(stripLowOdo.roundToInt().toDouble())} – ${fmtInt(stripHighOdo.roundToInt().toDouble())} km"
                            } else {
                                "~${fmtInt(stripTargetOdo.roundToInt().toDouble())} km"
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(HeroGradMid, HeroGradEnd)
                                        )
                                    )
                                    .clickable { subTab = 1 }
                                    .padding(horizontal = 15.dp, vertical = 13.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f).padding(end = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isTankDryStrip) CoreColors.Yellow300 else HeroMint)
                                            )
                                            Text(
                                                text = if (isTankDryStrip) "Expected tank dry" else "Expected reserve",
                                                color = CoreColors.Grayscale00.copy(alpha = 0.84f),
                                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1
                                            )
                                        }
                                        Text(
                                            text = rangeText,
                                            color = CoreColors.Grayscale00,
                                            fontSize = LedgeKitTextStyles.Title1.fontSize,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Column(
                                        horizontalAlignment = Alignment.End,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .background(CoreColors.Grayscale00.copy(alpha = 0.18f))
                                                .border(1.dp, CoreColors.Grayscale00.copy(alpha = 0.24f), RoundedCornerShape(999.dp))
                                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = "~${fmtDec(kmLeftVal, 1)} km left",
                                                color = CoreColors.Grayscale00,
                                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                        }
                                        Text(
                                            text = "Live check ›",
                                            color = CoreColors.Grayscale00.copy(alpha = 0.82f),
                                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Compact Summary Strip (Latest odo | Fuel logged | Total spend)
                    item(key = "lab_log_summary") {
                        val fills = summary.eventsDesc.filter { it.type == ReserveLabEventType.FILL_UP }
                        val latestOdo = summary.eventsDesc.maxOfOrNull { it.odometerKm } ?: 0.0
                        val totalLit = fills.sumOf { it.liters }
                        val totalAmt = fills.sumOf { it.amountInr }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = pal.s1,
                                border = BorderStroke(1.dp, pal.bd),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp)) {
                                    Text("Latest odo", color = pal.t3, fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = FontWeight.Medium)
                                    Text(
                                        if (latestOdo > 0.0) "${fmtInt(latestOdo)} km" else "—",
                                        color = pal.t1,
                                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = pal.s1,
                                border = BorderStroke(1.dp, pal.bd),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp)) {
                                    Text("Fuel logged", color = pal.t3, fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = FontWeight.Medium)
                                    Text(
                                        "${fmtDec(totalLit, 2)} L",
                                        color = pal.t1,
                                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = pal.s1,
                                border = BorderStroke(1.dp, pal.bd),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp)) {
                                    Text("Total spend", color = pal.t3, fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = FontWeight.Medium)
                                    Text(
                                        "$currencySymbol${totalAmt.roundToInt()}",
                                        color = pal.t1,
                                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    val pairedCards = buildPairedLogCards(summary.eventsDesc)
                    item(key = "lab_unified_timeline") {
                        ReserveLabUnifiedTimelineCard(
                            pal = pal,
                            pairedCards = pairedCards,
                            lapsByEndEventId = summary.lapsChrono.associateBy { it.endEventId },
                            hasAnchorOdo = summary.anchorOdo != null,
                            openLiters = summary.openLiters,
                            expectedReserveOdo = summary.expectedReserveOdo,
                            expectedTankDryOdo = summary.expectedTankDryOdo,
                            currencySymbol = currencySymbol,
                            dateFmt = dateFmt,
                            existingFuelEntryIds = existingFuelEntryIds,
                            onEditCard = onEditCard,
                            onDeleteEvent = onDeleteEvent,
                            onCopyFillToFuelLog = onCopyFillToFuelLog,
                            onOpenLapMath = { lap -> selectedLapForMath = lap }
                        )
                    }
                }
            }

            1 -> {
                // ==================== OVERVIEW (SECOND) ====================
                item {
                    ExpectedReserveHeroBanner(
                        summary = summary,
                        liveOdoInput = liveOdoInput,
                        onLiveOdoChange = onLiveOdoChange
                    )
                }

                // Estimate reserve using card
                item {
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
                                Text(
                                    text = "Estimate reserve using",
                                    color = pal.t1,
                                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${fmtDec(summary.activeMileageKmPerL, 1)} km/L · ${fmtDec(summary.openLiters, 2)} L",
                                    color = pal.t3,
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ReserveBaselineMode.entries.forEach { mode ->
                                    val isSel = summary.baselineMode == mode
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isSel) pal.t1 else pal.s2,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(38.dp)
                                            .clickable { onSelectBaseline(mode) }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = mode.shortLabel,
                                                color = if (isSel) pal.s1 else pal.t1,
                                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                            if (summary.baselineMode == ReserveBaselineMode.CUSTOM) {
                                HorizontalDivider(color = pal.bd, thickness = 1.dp)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Custom efficiency",
                                        color = pal.t2,
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(76.dp)
                                                .height(34.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .border(1.dp, pal.bd, RoundedCornerShape(10.dp))
                                                .background(pal.s2)
                                                .padding(horizontal = 8.dp),
                                            contentAlignment = Alignment.CenterEnd
                                        ) {
                                            BasicTextField(
                                                value = customRateInput,
                                                onValueChange = { s ->
                                                    if (s.isEmpty() || (s.count { it == '.' } <= 1 && s.all { it.isDigit() || it == '.' })) {
                                                        onCustomRateChange(s)
                                                    }
                                                },
                                                singleLine = true,
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                textStyle = TextStyle(
                                                    color = pal.t1,
                                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                                    fontWeight = FontWeight.SemiBold,
                                                    textAlign = TextAlign.End
                                                ),
                                                cursorBrush = SolidColor(pal.blue),
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                        Text(
                                            text = "km/L",
                                            color = pal.t3,
                                            fontSize = LedgeKitTextStyles.Caption5.fontSize
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 2x2 Summary KPIs (Hero-tinted Weighted Avg + Delta badge on Last Exact Lap)
                item {
                    val lastLap = summary.lastExactLap
                    val avg = summary.weightedAvgMileage
                    val lastDelta = if (lastLap != null && avg != null) lastLap.mileageKmPerL - avg else null
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            LabKpiCard(
                                pal = pal,
                                title = "Weighted avg",
                                value = avg?.let { fmtDec(it, 1) } ?: "—",
                                unit = "km/L",
                                valueColor = pal.ptx,
                                footnote = "${summary.validLapCount} valid lap${if (summary.validLapCount == 1) "" else "s"}",
                                isHeroTile = true,
                                modifier = Modifier.weight(1f)
                            )
                            LabKpiCard(
                                pal = pal,
                                title = "Last exact lap",
                                value = lastLap?.let { fmtDec(it.mileageKmPerL, 1) } ?: "—",
                                unit = "km/L",
                                valueColor = pal.t1,
                                footnote = lastLap?.let { "${it.loadTag.label} · ${it.terrainTag.label}" } ?: "No completed lap",
                                deltaBadge = lastDelta?.let { d ->
                                    val prefix = if (d >= 0.0) "+" else ""
                                    Pair("$prefix${fmtDec(d, 1)}", d >= 0.0)
                                },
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
                                footnote = summary.kmPer100Inr?.let { "${fmtDec(it, 1)} km per ${currencySymbol}100" }
                                    ?: summary.predictionAccuracyPct?.let { "$it% accuracy" }
                                    ?: "Need 2+ laps",
                                modifier = Modifier.weight(1f)
                            )
                            LabKpiCard(
                                pal = pal,
                                title = "Total spent",
                                value = formatINR(summary.totalSpendInr, currencySymbol),
                                unit = "",
                                valueColor = pal.t1,
                                footnote = "${fmtDec(summary.totalLiters, 2)} L filled",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Day-by-Day Mileage & Riding Table
                item(key = "overview_riding_day_table") {
                    DayByDayRidingTableCard(
                        pal = pal,
                        report = ridingReport,
                        currencySymbol = currencySymbol,
                        onOpenLapMath = { endEventId ->
                            lapsByEndEventId[endEventId]?.let { selectedLapForMath = it }
                        }
                    )
                }
            }

            else -> {
                // ==================== ANALYTICS (THIRD) ====================
                item(key = "analytics_riding_style_dna") {
                    RidingStyleDnaCard(
                        pal = pal,
                        report = ridingReport,
                        currencySymbol = currencySymbol
                    )
                }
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
                            footnote = summary.avgFuelPricePerLiter?.let { "Avg $currencySymbol${it.roundToInt()}/L" } ?: "No fills",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Mileage Trend Bar Chart (scaled Y-axis + dashed avg line + tappable lap inspector)
                item {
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
                                Text(
                                    text = "Mileage Trend",
                                    color = pal.t1,
                                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TrendDotLegend("Flat", HeroGradMid)
                                    TrendDotLegend("Hill", LabHillAmber)
                                    TrendDotLegend("Hwy", LabHighwayGreen)
                                }
                            }
                            MileageTrendBarChart(
                                pal = pal,
                                laps = summary.lapsChrono,
                                weightedAvg = summary.weightedAvgMileage,
                                currencySymbol = currencySymbol
                            )
                        }
                    }
                }

                // Day-by-Day Mileage & Riding Table
                item(key = "analytics_riding_day_table") {
                    DayByDayRidingTableCard(
                        pal = pal,
                        report = ridingReport,
                        currencySymbol = currencySymbol,
                        onOpenLapMath = { endEventId ->
                            lapsByEndEventId[endEventId]?.let { selectedLapForMath = it }
                        }
                    )
                }

                // Riding Pattern Breakdown (Weekday vs Weekend, Fill Size, Monthly Projection)
                item(key = "analytics_riding_patterns") {
                    RidingPatternBreakdownCard(
                        pal = pal,
                        report = ridingReport,
                        currencySymbol = currencySymbol
                    )
                }

                // Riding Insights Coaching Tips
                item(key = "analytics_riding_tips") {
                    RidingCoachingInsightsCard(
                        pal = pal,
                        report = ridingReport
                    )
                }

                // Petroleum Mileage Insights (Low / Avg / Max per fuel brand)
                item(key = "analytics_petroleum_insights") {
                    PetroleumMileageInsightsCard(
                        pal = pal,
                        insights = summary.petroleumInsights,
                        cityInsights = summary.petroleumCityInsights,
                        currencySymbol = currencySymbol
                    )
                }

                // Condition Breakdowns (compact until 2+ conditions are logged)
                item {
                    val hasComparison = summary.loadBreakdown.size > 1 ||
                        summary.terrainBreakdown.size > 1 ||
                        summary.routeBreakdown.size > 1 ||
                        summary.speedBreakdown.size > 1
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
                                Text(
                                    text = "Condition Breakdown",
                                    color = pal.t1,
                                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (hasComparison) "Comparing splits" else "1 condition logged",
                                    color = pal.t3,
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize
                                )
                            }
                            if (hasComparison) {
                                BreakdownSection(pal, "Load (Single vs Doubles)", summary.loadBreakdown, HeroGradMid)
                                BreakdownSection(pal, "Terrain (Flat vs Hill)", summary.terrainBreakdown, LabHillAmber)
                                BreakdownSection(pal, "Route (City vs Highway)", summary.routeBreakdown, LabHighwayGreen)
                                BreakdownSection(pal, "Speed (Low vs Normal vs High)", summary.speedBreakdown, pal.blue)
                            } else if (summary.validLapCount > 0) {
                                val loadName = summary.loadBreakdown.firstOrNull()?.label ?: "Single"
                                val terrainName = summary.terrainBreakdown.firstOrNull()?.label ?: "Flat"
                                val routeName = summary.routeBreakdown.firstOrNull()?.label ?: "City"
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = pal.s2,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "All ${summary.validLapCount} laps are logged as $loadName · $terrainName · $routeName (${summary.weightedAvgMileage?.let { fmtDec(it, 1) } ?: "—"} km/L). Log a Hill, Doubles, or Highway lap to unlock side-by-side comparison bars.",
                                        color = pal.t2,
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            } else {
                                Text(
                                    text = "Log 2+ reserve hits to see condition splits.",
                                    color = pal.t3,
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize
                                )
                            }
                        }
                    }
                }

                // Expected vs Actual Deltas
                val deltaLaps = summary.lapsChrono.filter { it.expectedReserveOdo != null && it.deltaKm != null }
                if (deltaLaps.isNotEmpty()) {
                    item {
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
                                    text = "Expected vs Actual Reserve",
                                    color = pal.t1,
                                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                                val revDeltas = deltaLaps.reversed()
                                revDeltas.forEachIndexed { idx, lap ->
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
                                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = "Expected ~${fmtInt(lap.expectedReserveOdo)} km · ${lap.loadTag.label}, ${lap.terrainTag.label}",
                                                color = pal.t2,
                                                fontSize = LedgeKitTextStyles.Micro.fontSize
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
                                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                    if (idx < revDeltas.lastIndex) {
                                        HorizontalDivider(color = pal.bd, thickness = 1.dp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    selectedLapForMath?.let { lap ->
        HowMileageCalculatedDialog(
            lap = lap,
            currencySymbol = currencySymbol,
            onToggleExclude = {
                onToggleLapExcluded(lap.endEventId, lap.isExcluded)
                selectedLapForMath = lap.copy(isExcluded = !lap.isExcluded)
            },
            onDismiss = { selectedLapForMath = null }
        )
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
    isHeroTile: Boolean = false,
    deltaBadge: Pair<String, Boolean>? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isHeroTile) pal.pbg else pal.s1,
        border = if (isHeroTile) null else BorderStroke(1.dp, pal.bd),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                color = if (isHeroTile) pal.ptx else pal.t2,
                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = value,
                    color = valueColor,
                    fontSize = if (isHeroTile) LedgeKitTextStyles.Heading5.fontSize else LedgeKitTextStyles.Title1.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (unit.isNotEmpty()) {
                    Text(
                        text = unit,
                        color = if (isHeroTile) pal.ptx.copy(alpha = 0.80f) else pal.t3,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (deltaBadge != null) {
                    val (badgeText, positive) = deltaBadge
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (positive) pal.okBg else LabBadBg)
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = badgeText,
                            color = if (positive) pal.ok else LabBadRed,
                            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
                Text(
                    text = footnote,
                    color = if (isHeroTile) pal.ptx.copy(alpha = 0.82f) else pal.t3,
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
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
            color = LedgeKitDesign.colors.textSecondary,
            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun MileageTrendBarChart(
    pal: MileagePalette,
    laps: List<ReserveLabLap>,
    weightedAvg: Double?,
    currencySymbol: String
) {
    if (laps.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Log 2+ reserve hits to plot your mileage trend.",
                color = pal.t2,
                fontSize = LedgeKitTextStyles.Caption5.fontSize
            )
        }
        return
    }
    var selectedIdx by remember(laps.size) { mutableIntStateOf(laps.lastIndex.coerceAtLeast(0)) }
    val safeIdx = selectedIdx.coerceIn(0, laps.lastIndex)
    val selLap = laps[safeIdx]

    val minVal = max(0.0, floor(laps.minOf { it.mileageKmPerL } - 6.0))
    val maxVal = ceil(laps.maxOf { it.mileageKmPerL } + 4.0)
    val span = max(10.0, maxVal - minVal)
    val midVal = ((minVal + maxVal) / 2.0).roundToInt()

    val excludedBarColor = LedgeKitDesign.colors.borderError
    val gridColor = pal.bd
    val avgLineColor = pal.ok

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Y-axis scale labels
            Column(
                modifier = Modifier
                    .width(26.dp)
                    .height(132.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text("${maxVal.roundToInt()}", color = pal.t3, fontSize = LedgeKitTextStyles.MicroSm.fontSize)
                Text("$midVal", color = pal.t3, fontSize = LedgeKitTextStyles.MicroSm.fontSize)
                Text("${minVal.roundToInt()}", color = pal.t3, fontSize = LedgeKitTextStyles.MicroSm.fontSize)
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(132.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val chartH = size.height - 6.dp.toPx()
                        // Horizontal gridlines (top, mid, bottom)
                        listOf(6.dp.toPx(), chartH / 2f, chartH).forEach { gy ->
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, gy),
                                end = Offset(size.width, gy),
                                strokeWidth = 1.dp.toPx()
                            )
                        }
                        // Bars
                        val count = laps.size
                        val slotW = size.width / count.toFloat()
                        val barW = (slotW * 0.56f).coerceIn(18.dp.toPx(), 42.dp.toPx())
                        laps.forEachIndexed { idx, lap ->
                            val ratio = ((lap.mileageKmPerL - minVal) / span).toFloat().coerceIn(0.08f, 1f)
                            val barH = (chartH - 6.dp.toPx()) * ratio
                            val x = idx * slotW + (slotW - barW) / 2f
                            val y = chartH - barH
                            val baseColor = when {
                                lap.isExcluded -> excludedBarColor
                                lap.terrainTag == LapTerrainTag.HILL -> LabHillAmber
                                lap.routeTag == LapRouteTag.HIGHWAY -> LabHighwayGreen
                                else -> HeroGradMid
                            }
                            drawRoundRect(
                                color = baseColor.copy(alpha = if (idx == safeIdx) 1f else 0.55f),
                                topLeft = Offset(x, y),
                                size = Size(barW, barH),
                                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                            )
                        }
                        // Dashed average line
                        if (weightedAvg != null) {
                            val avgRatio = ((weightedAvg - minVal) / span).toFloat().coerceIn(0.05f, 0.95f)
                            val avgY = chartH - (chartH - 6.dp.toPx()) * avgRatio
                            drawLine(
                                color = avgLineColor,
                                start = Offset(0f, avgY),
                                end = Offset(size.width, avgY),
                                strokeWidth = 1.5.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                            )
                        }
                    }
                    if (weightedAvg != null) {
                        Text(
                            text = "Avg ${fmtDec(weightedAvg, 1)}",
                            color = avgLineColor,
                            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(end = 2.dp, top = 2.dp)
                        )
                    }
                }

                // Tappable lap value & index labels
                Row(modifier = Modifier.fillMaxWidth()) {
                    laps.forEachIndexed { idx, lap ->
                        val isSel = idx == safeIdx
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { selectedIdx = idx }
                                .padding(vertical = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = fmtDec(lap.mileageKmPerL, 1),
                                color = when {
                                    lap.isExcluded -> LedgeKitDesign.colors.textError
                                    isSel -> pal.t1
                                    else -> pal.t2
                                },
                                fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                            Text(
                                text = "L${lap.index}",
                                color = if (isSel) pal.blue else pal.t3,
                                fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        // Interactive Lap Inspector
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = pal.s2,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Lap #${selLap.index} · ${fmtDec(selLap.distanceKm, 1)} km on ${fmtDec(selLap.liters, 2)} L",
                        color = pal.t1,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${selLap.loadTag.label} · ${selLap.terrainTag.label} · ${selLap.routeTag.label}",
                        color = pal.t3,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        maxLines = 1
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${fmtDec(selLap.mileageKmPerL, 1)} km/L",
                        color = pal.t1,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "$currencySymbol${fmtDec(selLap.costPerKm, 2)}/km",
                        color = pal.t3,
                        fontSize = LedgeKitTextStyles.Micro.fontSize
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
            fontSize = LedgeKitTextStyles.Caption5.fontSize,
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
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "${fmtDec(item.avgMileageKmPerL, 1)} km/L",
                        color = pal.t1,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold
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
private fun TagPill(label: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(99.dp))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = LedgeKitTextStyles.Caption5.fontSize,
            fontWeight = FontWeight.Medium
        )
    }
}

internal data class PairedLogCard(
    val cardKey: String,
    val reserveEvent: ReserveLabEvent?,
    val fillEvent: ReserveLabEvent?
)

internal fun countPairedLabEntries(events: List<ReserveLabEvent>): Int {
    if (events.isEmpty()) return 0
    return events
        .groupBy { it.vehicleName.lowercase(Locale.US) }
        .values
        .sumOf { vehicleEvents ->
            val sortedDesc = vehicleEvents.sortedWith(
                compareByDescending<ReserveLabEvent> { it.timestampMs }
                    .thenByDescending { it.type == ReserveLabEventType.FILL_UP }
            )
            buildPairedLogCards(sortedDesc).size
        }
}

/**
 * Merges a Fill-Up and its immediately preceding Reserve Hit (logged together within 5 minutes)
 * into one connected timeline entry instead of two separate entries.
 */
internal fun buildPairedLogCards(eventsDesc: List<ReserveLabEvent>): List<PairedLogCard> {
    val result = mutableListOf<PairedLogCard>()
    var i = 0
    while (i < eventsDesc.size) {
        val current = eventsDesc[i]
        val next = eventsDesc.getOrNull(i + 1)
        if (
            current.type == ReserveLabEventType.FILL_UP &&
            next != null &&
            next.type == ReserveLabEventType.RESERVE_HIT &&
            current.vehicleName.equals(next.vehicleName, ignoreCase = true) &&
            kotlin.math.abs(current.timestampMs - next.timestampMs) <= 5 * 60 * 1000L
        ) {
            result.add(
                PairedLogCard(
                    cardKey = "pair_${next.id}_${current.id}",
                    reserveEvent = next,
                    fillEvent = current
                )
            )
            i += 2
        } else {
            result.add(
                PairedLogCard(
                    cardKey = current.id,
                    reserveEvent = if (current.type == ReserveLabEventType.RESERVE_HIT) current else null,
                    fillEvent = if (current.type == ReserveLabEventType.FILL_UP) current else null
                )
            )
            i += 1
        }
    }
    return result
}

private enum class TimelineDotKind {
    RESERVE_SOLID_AMBER,
    FILL_SOLID_BLUE,
    ADDON_HOLLOW_BLUE
}

private val TimelineAmberDot = CoreColors.Yellow700
private val TimelineBlue = CoreColors.Primary600
private val TimelineAmberPillBg = CoreColors.Yellow100
private val TimelineAmberPillFg = CoreColors.Yellow800
private val TimelineBluePillBg = CoreColors.Primary50
private val TimelineBluePillFg = CoreColors.Primary700
private val TimelineSyncedGreen = CoreColors.Green700
private val TimelineDeleteRed = CoreColors.Red700

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReserveLabUnifiedTimelineCard(
    pal: MileagePalette,
    pairedCards: List<PairedLogCard>,
    lapsByEndEventId: Map<String, ReserveLabLap>,
    hasAnchorOdo: Boolean,
    openLiters: Double,
    expectedReserveOdo: Double? = null,
    expectedTankDryOdo: Double? = null,
    currencySymbol: String,
    dateFmt: SimpleDateFormat,
    existingFuelEntryIds: Set<String>,
    onEditCard: (ReserveLabEvent?, ReserveLabEvent?) -> Unit,
    onDeleteEvent: (String) -> Unit,
    onCopyFillToFuelLog: (ReserveLabEvent) -> Unit,
    onOpenLapMath: (ReserveLabLap) -> Unit
) {
    val latestReserveIdx = pairedCards.indexOfFirst { it.reserveEvent != null }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = pal.s1,
        border = BorderStroke(1.dp, pal.bd),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            if (hasAnchorOdo) {
                TimelineOpenCycleRow(
                    pal = pal,
                    openLiters = openLiters,
                    expectedReserveOdo = expectedReserveOdo,
                    expectedTankDryOdo = expectedTankDryOdo
                )
            }

            pairedCards.forEachIndexed { idx, card ->
                val resEvent = card.reserveEvent
                val fillEvent = card.fillEvent
                val primaryEvent = resEvent ?: fillEvent ?: return@forEachIndexed
                val matchingLap = resEvent?.let { lapsByEndEventId[it.id] }
                val isLastCard = idx == pairedCards.lastIndex
                val hasLineBelow = !isLastCard || matchingLap != null
                val hasLineAbove = hasAnchorOdo || idx > 0
                val isTopLineDashed = hasAnchorOdo && idx == 0

                val isOpenCycleFillOnly = resEvent == null && fillEvent != null &&
                    (latestReserveIdx == -1 || idx < latestReserveIdx)

                val dotKind = when {
                    resEvent != null -> TimelineDotKind.RESERVE_SOLID_AMBER
                    isOpenCycleFillOnly -> TimelineDotKind.FILL_SOLID_BLUE
                    else -> TimelineDotKind.ADDON_HOLLOW_BLUE
                }

                val cityLabel = (fillEvent?.city?.takeIf { it.isNotBlank() }
                    ?: resEvent?.city?.takeIf { it.isNotBlank() }).orEmpty()
                val formattedDate = dateFmt.format(Date(primaryEvent.timestampMs))
                val dateLine = if (cityLabel.isNotBlank()) "$formattedDate · $cityLabel" else formattedDate
                val isSynced = fillEvent != null &&
                    fillEvent.copiedToFuelLogId != null &&
                    fillEvent.copiedToFuelLogId in existingFuelEntryIds

                TimelineEventRow(
                    pal = pal,
                    odometerKm = primaryEvent.odometerKm,
                    dateLine = dateLine,
                    dotKind = dotKind,
                    hasLineAbove = hasLineAbove,
                    isTopLineDashed = isTopLineDashed,
                    hasLineBelow = hasLineBelow,
                    reserveEvent = resEvent,
                    fillEvent = fillEvent,
                    isOpenCycleFillOnly = isOpenCycleFillOnly,
                    currencySymbol = currencySymbol,
                    isSynced = isSynced,
                    onEdit = { onEditCard(resEvent, fillEvent) },
                    onDelete = {
                        fillEvent?.let { onDeleteEvent(it.id) }
                        resEvent?.let { onDeleteEvent(it.id) }
                    },
                    onCopyToFuelLog = { fillEvent?.let { onCopyFillToFuelLog(it) } }
                )

                if (matchingLap != null) {
                    TimelineMileagePillRow(
                        lap = matchingLap,
                        currencySymbol = currencySymbol,
                        hasLineBelow = !isLastCard,
                        onClick = { onOpenLapMath(matchingLap) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TimelineOpenCycleRow(
    pal: MileagePalette,
    openLiters: Double,
    expectedReserveOdo: Double? = null,
    expectedTankDryOdo: Double? = null
) {
    val targetSuffix = expectedReserveOdo?.let { " (~${fmtInt(it.roundToInt().toDouble())} km)" }.orEmpty()
    val label = when {
        openLiters > 0.0 ->
            "Current cycle · ${fmtDec(openLiters, 2)} L added · waiting for next reserve$targetSuffix"
        expectedTankDryOdo != null ->
            "Current cycle · on reserve · tank dry ~${fmtInt(expectedTankDryOdo.roundToInt().toDouble())} km"
        else ->
            "Current cycle · waiting for fuel & next reserve"
    }
    val openDotColor = LedgeKitDesign.colors.textSecondary
    val openLineColor = LedgeKitDesign.colors.textTertiary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Canvas(
            modifier = Modifier
                .width(14.dp)
                .fillMaxHeight()
        ) {
            val cx = size.width / 2f
            val r = 6.dp.toPx()
            val cy = r + 2.dp.toPx()
            drawCircle(
                color = openDotColor,
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(
                    width = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f)
                )
            )
            drawLine(
                color = openLineColor,
                start = Offset(cx, cy + r + 2.dp.toPx()),
                end = Offset(cx, size.height),
                strokeWidth = 3.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
            )
        }
        Text(
            text = label,
            color = pal.t2,
            fontSize = LedgeKitTextStyles.Body6.fontSize,
            lineHeight = LedgeKitTextStyles.Body6.lineHeight,
            modifier = Modifier
                .weight(1f)
                .padding(bottom = 18.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimelineEventRow(
    pal: MileagePalette,
    odometerKm: Double,
    dateLine: String,
    dotKind: TimelineDotKind,
    hasLineAbove: Boolean,
    isTopLineDashed: Boolean,
    hasLineBelow: Boolean,
    reserveEvent: ReserveLabEvent?,
    fillEvent: ReserveLabEvent?,
    isOpenCycleFillOnly: Boolean,
    currencySymbol: String,
    isSynced: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onCopyToFuelLog: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Continuous 14dp timeline rail
        val topLineColor = if (isTopLineDashed) LedgeKitDesign.colors.textTertiary else LedgeKitDesign.colors.actionPrimary
        Canvas(
            modifier = Modifier
                .width(14.dp)
                .fillMaxHeight()
        ) {
            val cx = size.width / 2f
            val dotRadius = 7.dp.toPx()
            val dotCenterY = 14.dp.toPx()
            val lineW = 3.dp.toPx()

            if (hasLineAbove) {
                drawLine(
                    color = topLineColor,
                    start = Offset(cx, 0f),
                    end = Offset(cx, (dotCenterY - dotRadius).coerceAtLeast(0f)),
                    strokeWidth = lineW,
                    pathEffect = if (isTopLineDashed) {
                        PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                    } else {
                        null
                    }
                )
            }
            if (hasLineBelow) {
                drawLine(
                    color = TimelineBlue,
                    start = Offset(cx, dotCenterY + dotRadius),
                    end = Offset(cx, size.height),
                    strokeWidth = lineW
                )
            }
            when (dotKind) {
                TimelineDotKind.RESERVE_SOLID_AMBER -> {
                    drawCircle(
                        color = TimelineAmberDot,
                        radius = dotRadius,
                        center = Offset(cx, dotCenterY)
                    )
                }
                TimelineDotKind.FILL_SOLID_BLUE -> {
                    drawCircle(
                        color = TimelineBlue,
                        radius = dotRadius,
                        center = Offset(cx, dotCenterY)
                    )
                }
                TimelineDotKind.ADDON_HOLLOW_BLUE -> {
                    drawCircle(
                        color = pal.s1,
                        radius = dotRadius,
                        center = Offset(cx, dotCenterY)
                    )
                    drawCircle(
                        color = TimelineBlue,
                        radius = dotRadius - 1.5.dp.toPx(),
                        center = Offset(cx, dotCenterY),
                        style = Stroke(width = 3.dp.toPx())
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = if (hasLineBelow) 16.dp else 4.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            // Header row: Bold 20sp odometer + Edit & Delete buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${fmtInt(odometerKm)} km",
                    color = pal.t1,
                    fontSize = LedgeKitTextStyles.Title1.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit event",
                            tint = pal.t2,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete event",
                            tint = TimelineDeleteRed,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Timestamp + City
            Text(
                text = dateLine,
                color = pal.t2,
                fontSize = LedgeKitTextStyles.Body6.fontSize
            )

            // Pills row
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (reserveEvent != null) {
                    TagPill("Reserve hit", TimelineAmberPillBg, TimelineAmberPillFg)
                    if (fillEvent != null) {
                        TagPill("Fill-up", TimelineBluePillBg, TimelineBluePillFg)
                    } else {
                        TagPill("No fill", pal.s2, pal.t2)
                    }
                    val rideTagsText = buildList {
                        add(reserveEvent.loadTag.label)
                        add(reserveEvent.terrainTag.label)
                        add(reserveEvent.routeTag.label)
                        if (reserveEvent.speedTag != LapSpeedTag.NORMAL) {
                            add("${reserveEvent.speedTag.label} speed")
                        }
                        if (reserveEvent.triggerTag != ReserveTriggerTag.NORMAL) {
                            add(reserveEvent.triggerTag.label)
                        }
                    }.joinToString(" · ")
                    TagPill(rideTagsText, pal.s2, pal.t2)
                } else if (fillEvent != null) {
                    TagPill(
                        label = if (isOpenCycleFillOnly) "Fill only" else "Add-on fill",
                        bg = TimelineBluePillBg,
                        fg = TimelineBluePillFg
                    )
                }
                val petroleumTag = fillEvent?.petroleumName?.trim().orEmpty()
                if (petroleumTag.isNotBlank()) {
                    TagPill(petroleumTag, pal.pbg, pal.ptx)
                }
            }

            // Fuel & Spend row or No-fill note
            if (fillEvent != null) {
                val fuelDetailText = when {
                    fillEvent.liters > 0.0 && fillEvent.pricePerLiter > 0.0 ->
                        "${fmtDec(fillEvent.liters, 2)} L @ $currencySymbol${fmtDec(fillEvent.pricePerLiter, 2)}"
                    fillEvent.liters > 0.0 -> "${fmtDec(fillEvent.liters, 2)} L"
                    else -> "Fuel logged"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = fuelDetailText,
                        color = pal.t2,
                        fontSize = LedgeKitTextStyles.Body6.fontSize
                    )
                    if (fillEvent.amountInr > 0.0) {
                        Text(
                            text = "$currencySymbol${fillEvent.amountInr.roundToInt()}",
                            color = pal.t1,
                            fontSize = LedgeKitTextStyles.Body3.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                val noteText = fillEvent.note.ifBlank { reserveEvent?.note.orEmpty() }
                if (noteText.isNotBlank()) {
                    Text(
                        text = noteText,
                        color = pal.t2,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize
                    )
                }

                if (isSynced) {
                    Text(
                        text = "● Synced to Expense Ledger",
                        color = TimelineSyncedGreen,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.clickable(onClick = onCopyToFuelLog)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = null,
                            tint = TimelineBlue,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Sync to Expense Ledger",
                            color = TimelineBlue,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else {
                Text(
                    text = reserveEvent?.note?.takeIf { it.isNotBlank() } ?: "No fuel added at this stop",
                    color = pal.t2,
                    fontSize = LedgeKitTextStyles.Body6.fontSize
                )
            }
        }
    }
}

@Composable
private fun TimelineMileagePillRow(
    lap: ReserveLabLap,
    currencySymbol: String,
    hasLineBelow: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Canvas(
            modifier = Modifier
                .width(14.dp)
                .fillMaxHeight()
        ) {
            val cx = size.width / 2f
            drawLine(
                color = TimelineBlue,
                start = Offset(cx, 0f),
                end = Offset(cx, if (hasLineBelow) size.height else size.height * 0.5f),
                strokeWidth = 3.dp.toPx()
            )
        }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (lap.isExcluded) LabBadRed else TimelineBlue,
            modifier = Modifier
                .weight(1f)
                .padding(bottom = 16.dp)
                .defaultMinSize(minHeight = 56.dp)
                .clickable(onClick = onClick)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "${fmtDec(lap.mileageKmPerL, 1)} km/L",
                        color = CoreColors.Grayscale00,
                        fontSize = LedgeKitTextStyles.Heading5.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (lap.isExcluded) {
                        Text(
                            text = "Excluded from avg",
                            color = CoreColors.Grayscale00.copy(alpha = 0.85f),
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${fmtInt(lap.distanceKm)} km · ${fmtDec(lap.liters, 2)} L",
                        color = CoreColors.Grayscale00,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "$currencySymbol${fmtDec(lap.costPerKm, 2)}/km ›",
                        color = CoreColors.Grayscale00.copy(alpha = 0.92f),
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun HowMileageCalculatedDialog(
    lap: ReserveLabLap,
    currencySymbol: String,
    onToggleExclude: () -> Unit,
    onDismiss: () -> Unit
) {
    val fillsBreakdownText = if (lap.fillLitersBreakdown.size > 1) {
        val parts = lap.fillLitersBreakdown.joinToString(" + ") { fmtDec(it, 2) }
        "$parts = ${fmtDec(lap.liters, 2)} L"
    } else {
        "${fmtDec(lap.liters, 2)} L"
    }

    val cs = LedgeKitDesign.colors
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = cs.background,
            border = BorderStroke(1.dp, cs.borderPrimary)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 40.dp)
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = "← Back to log",
                        color = cs.actionPrimary,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Text(
                    text = "How it is calculated",
                    color = cs.textPrimary,
                    fontSize = LedgeKitTextStyles.Heading5.fontSize,
                    fontWeight = FontWeight.SemiBold
                )

                // Step 1
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = cs.surfacePrimary,
                    border = BorderStroke(1.dp, cs.borderPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "1. Distance between two reserve hits",
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Body6.fontSize
                        )
                        Text(
                            text = "${fmtInt(lap.endOdo)} − ${fmtInt(lap.startOdo)} = ${fmtInt(lap.distanceKm)} km",
                            color = cs.textPrimary,
                            fontSize = LedgeKitTextStyles.Title2.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Step 2
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = cs.surfacePrimary,
                    border = BorderStroke(1.dp, cs.borderPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "2. All fuel added from the first hit, before the next",
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Body6.fontSize
                        )
                        Text(
                            text = fillsBreakdownText,
                            color = cs.textPrimary,
                            fontSize = LedgeKitTextStyles.Title2.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Step 3
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = cs.surfacePrimary,
                    border = BorderStroke(1.dp, cs.borderPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "3. Mileage",
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Body6.fontSize
                        )
                        Text(
                            text = "${fmtInt(lap.distanceKm)} ÷ ${fmtDec(lap.liters, 2)} = ${fmtDec(lap.mileageKmPerL, 1)} km/L",
                            color = cs.textPrimary,
                            fontSize = LedgeKitTextStyles.Title2.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "$currencySymbol${lap.costInr.roundToInt()} total · $currencySymbol${fmtDec(lap.costPerKm, 2)}/km",
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize
                        )
                    }
                }

                // Rule callout
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cs.surfaceSecondary,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "A fill-only or add-on entry never closes a cycle. Only the next reserve hit does, with or without a fill.",
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        lineHeight = LedgeKitTextStyles.Body6.lineHeight,
                        modifier = Modifier.padding(16.dp)
                    )
                }

                if (lap.isAnomaly) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(cs.surfaceErrorSubtle)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = cs.textError,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Possible missed fill (>1.35× median). Excluded from avg by default.",
                            color = cs.textError,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onToggleExclude, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) {
                        Text(
                            text = if (lap.isExcluded) "Include in avg" else "Exclude from avg",
                            color = if (lap.isExcluded) cs.textSuccess else cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

private enum class LabLogMode { RESERVE, FILL, BOTH }

@Composable
internal fun AddReserveLabEventDialog(
    pal: MileagePalette,
    vehicleName: String,
    defaultPricePerLiter: Double,
    defaultCity: String = "",
    lastKnownOdo: Double?,
    currencySymbol: String,
    initialAutoSyncFuelLog: Boolean,
    initialReserveEvent: ReserveLabEvent? = null,
    initialFillEvent: ReserveLabEvent? = null,
    customPetroleums: List<String> = emptyList(),
    onAddCustomPetroleum: (String) -> Unit = {},
    onDismiss: () -> Unit,
    onSave: (List<ReserveLabEvent>, Boolean) -> Unit
) {
    val isEditing = initialReserveEvent != null || initialFillEvent != null
    val baseEvent = initialReserveEvent ?: initialFillEvent
    val initialMode = when {
        initialReserveEvent != null && initialFillEvent != null -> LabLogMode.BOTH
        initialReserveEvent != null -> LabLogMode.RESERVE
        initialFillEvent != null -> LabLogMode.FILL
        else -> LabLogMode.BOTH
    }
    fun fmtOdoInit(v: Double?): String = if (v == null || v <= 0.0) "" else Money.formatEditable(v)

    var mode by remember { mutableStateOf(initialMode) }
    var odoInput by remember { mutableStateOf(fmtOdoInit(baseEvent?.odometerKm)) }
    var fillOdoInput by remember { mutableStateOf(fmtOdoInit(initialFillEvent?.odometerKm ?: baseEvent?.odometerKm)) }
    var showDiffBunkOdo by remember {
        mutableStateOf(
            initialReserveEvent != null &&
                initialFillEvent != null &&
                initialReserveEvent.odometerKm != initialFillEvent.odometerKm
        )
    }
    var amountInput by remember {
        mutableStateOf(initialFillEvent?.amountInr?.takeIf { it > 0.0 }?.let { Money.formatEditable(it) } ?: "")
    }
    var priceInput by remember {
        val initPrice = initialFillEvent?.pricePerLiter?.takeIf { it > 0.0 } ?: defaultPricePerLiter
        mutableStateOf(if (initPrice > 0.0) Money.formatEditable(initPrice) else "")
    }
    var litersInput by remember {
        mutableStateOf(initialFillEvent?.liters?.takeIf { it > 0.0 }?.let { Money.formatEditable(it) } ?: "")
    }
    var cityInput by remember {
        val initCity = initialFillEvent?.city?.ifBlank { initialReserveEvent?.city }
            ?: initialReserveEvent?.city?.takeIf { it.isNotBlank() }
            ?: if (isEditing) "" else defaultCity
        mutableStateOf(initCity)
    }
    var petroleumInput by remember { mutableStateOf(initialFillEvent?.petroleumName.orEmpty()) }
    var noteInput by remember { mutableStateOf(initialFillEvent?.note?.ifBlank { initialReserveEvent?.note } ?: initialReserveEvent?.note.orEmpty()) }
    var tagsExpanded by remember { mutableStateOf(false) }

    var syncToFuelLog by remember { mutableStateOf(if (isEditing) false else initialAutoSyncFuelLog) }
    var loadTag by remember { mutableStateOf(baseEvent?.loadTag ?: LapLoadTag.SINGLE) }
    var terrainTag by remember { mutableStateOf(baseEvent?.terrainTag ?: LapTerrainTag.FLAT) }
    var routeTag by remember { mutableStateOf(baseEvent?.routeTag ?: LapRouteTag.CITY) }
    var speedTag by remember { mutableStateOf(baseEvent?.speedTag ?: LapSpeedTag.NORMAL) }
    var triggerTag by remember { mutableStateOf(baseEvent?.triggerTag ?: ReserveTriggerTag.NORMAL) }

    // Custom LedgeKit Date & Time Picker state
    val initCal = remember {
        Calendar.getInstance().apply {
            val ts = baseEvent?.timestampMs
            if (ts != null && ts > 0L) timeInMillis = ts
        }
    }
    var selYear by remember { mutableIntStateOf(initCal.get(Calendar.YEAR)) }
    var selMonth by remember { mutableIntStateOf(initCal.get(Calendar.MONTH)) }
    var selDay by remember { mutableIntStateOf(initCal.get(Calendar.DAY_OF_MONTH)) }
    var calYear by remember { mutableIntStateOf(selYear) }
    var calMonth by remember { mutableIntStateOf(selMonth) }
    var selHour12 by remember {
        val h = initCal.get(Calendar.HOUR)
        mutableIntStateOf(if (h == 0) 12 else h)
    }
    var selMinute by remember { mutableIntStateOf(initCal.get(Calendar.MINUTE)) }
    var selIsPm by remember { mutableStateOf(initCal.get(Calendar.AM_PM) == Calendar.PM) }
    var openPicker by remember { mutableStateOf<String?>(null) } // "date" | "time" | null

    val monthShort = remember { listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec") }
    val monthFull = remember {
        listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
    }

    val includeReserve = mode == LabLogMode.RESERVE || mode == LabLogMode.BOTH
    val includeFill = mode == LabLogMode.FILL || mode == LabLogMode.BOTH
    val previewTitle = if (cityInput.isNotBlank()) "Petrol - ${cityInput.trim()}" else "Petrol - $vehicleName"
    val dateDisplay = String.format(Locale.US, "%02d %s %d", selDay, monthShort[selMonth], selYear)
    val timeDisplay = String.format(Locale.US, "%02d:%02d %s", selHour12, selMinute, if (selIsPm) "PM" else "AM")

    fun recalcFromAmountAndPrice(amtStr: String, priceStr: String) {
        val a = amtStr.toDoubleOrNull()
        val p = priceStr.toDoubleOrNull()
        if (a != null && p != null && p > 0.0) {
            litersInput = Money.formatEditable(a / p)
        }
    }

    fun selectedTimestampMillis(): Long {
        val c = Calendar.getInstance()
        val hour24 = (if (selHour12 == 12) 0 else selHour12) + if (selIsPm) 12 else 0
        c.set(selYear, selMonth, selDay, hour24, selMinute, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    val cs = LedgeKitDesign.colors
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = cs.surfacePrimary,
            border = BorderStroke(1.dp, cs.borderPrimary),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (isEditing) "Edit fuel event" else "Log fuel event",
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Body3.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = when {
                            mode == LabLogMode.BOTH && syncToFuelLog -> "Saves Reserve + Fill-Up and syncs $previewTitle"
                            mode == LabLogMode.BOTH -> "Saves Reserve Hit + Fill-Up in Fuel Log"
                            includeFill && syncToFuelLog -> "Saves Fill-Up and syncs $previewTitle"
                            else -> "Anchors the next Fill-Up for $vehicleName"
                        },
                        color = cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize
                    )
                }

                // 3-Way Segmented Mode Track
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(cs.surfaceSecondary)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    listOf(
                        LabLogMode.RESERVE to "Reserve",
                        LabLogMode.FILL to "Fill-up",
                        LabLogMode.BOTH to "Both"
                    ).forEach { (m, lbl) ->
                        val active = mode == m
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) cs.surfacePrimary else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp)
                                .clickable {
                                    mode = m
                                    if (m == LabLogMode.BOTH && !showDiffBunkOdo) {
                                        fillOdoInput = odoInput
                                    }
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = lbl,
                                    color = if (active) cs.actionPrimary else cs.textSecondary,
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // Odometer (Single input by default; expands only when user taps "+ Different bunk odo")
                if (mode == LabLogMode.BOTH && showDiffBunkOdo) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompactInputBox(
                            pal = pal,
                            label = "Reserve odo (km)",
                            value = odoInput,
                            placeholder = lastKnownOdo?.let { fmtInt(it) } ?: "74322",
                            keyboardType = KeyboardType.Decimal,
                            onValueChange = { odoInput = it },
                            modifier = Modifier.weight(1f)
                        )
                        CompactInputBox(
                            pal = pal,
                            label = "Bunk odo (km)",
                            value = fillOdoInput,
                            placeholder = odoInput.ifBlank { "74324" },
                            keyboardType = KeyboardType.Decimal,
                            trailingActionLabel = "Same",
                            onTrailingAction = {
                                showDiffBunkOdo = false
                                fillOdoInput = odoInput
                            },
                            onValueChange = { fillOdoInput = it },
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    CompactInputBox(
                        pal = pal,
                        label = when (mode) {
                            LabLogMode.BOTH -> "Odometer (reserve & fill-up)"
                            LabLogMode.RESERVE -> "Reserve hit odometer (km)"
                            LabLogMode.FILL -> "Fill-up odometer (km)"
                        },
                        value = odoInput,
                        placeholder = lastKnownOdo?.let { "Last: ${fmtInt(it)} km" } ?: "e.g. 74322",
                        keyboardType = KeyboardType.Decimal,
                        trailingActionLabel = if (mode == LabLogMode.BOTH) "+ Different bunk odo" else null,
                        onTrailingAction = {
                            showDiffBunkOdo = true
                            fillOdoInput = odoInput
                        },
                        onValueChange = {
                            odoInput = it
                            if (!showDiffBunkOdo) fillOdoInput = it
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Fuel Trio: Amount | Price / L | auto Liters
                if (includeFill) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CompactInputBox(
                            pal = pal,
                            label = "Amount ($currencySymbol)",
                            value = amountInput,
                            placeholder = "200",
                            keyboardType = KeyboardType.Decimal,
                            onValueChange = {
                                amountInput = it
                                recalcFromAmountAndPrice(it, priceInput)
                            },
                            modifier = Modifier.weight(1.1f)
                        )
                        CompactInputBox(
                            pal = pal,
                            label = "Price / L",
                            value = priceInput,
                            placeholder = "Optional",
                            keyboardType = KeyboardType.Decimal,
                            onValueChange = {
                                priceInput = it
                                recalcFromAmountAndPrice(amountInput, it)
                            },
                            modifier = Modifier.weight(1f)
                        )
                        CompactInputBox(
                            pal = pal,
                            label = "Liters",
                            value = litersInput,
                            placeholder = "—",
                            keyboardType = KeyboardType.Decimal,
                            onValueChange = {
                                litersInput = it
                                val l = it.toDoubleOrNull()
                                val p = priceInput.toDoubleOrNull()
                                val a = amountInput.toDoubleOrNull()
                                if (l != null && l > 0.0) {
                                    if (p != null && p > 0.0) {
                                        amountInput = Money.formatEditable(l * p)
                                    } else if (a != null && a > 0.0) {
                                        priceInput = Money.formatEditable(a / l)
                                    }
                                }
                            },
                            modifier = Modifier.weight(0.9f)
                        )
                    }
                    PetroleumBrandDropdownField(
                        value = petroleumInput,
                        onValueChange = { petroleumInput = it },
                        customPetroleums = customPetroleums,
                        onAddCustomPetroleum = onAddCustomPetroleum
                    )
                }

                // Collapsible quiet Ride Tags (replaces 4 loud blue button rows)
                if (includeReserve) {
                    val tagSummary = buildString {
                        append(loadTag.label)
                        append(" · ")
                        append(terrainTag.label)
                        append(" · ")
                        append(routeTag.label)
                        append(" · ")
                        append("${speedTag.label} speed")
                        if (triggerTag != ReserveTriggerTag.NORMAL) {
                            append(" · ")
                            append(triggerTag.label)
                        }
                        append(if (tagsExpanded) " ▴" else " ▾")
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cs.surfacePrimary,
                        border = BorderStroke(1.dp, cs.borderPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { tagsExpanded = !tagsExpanded }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Ride tags", color = cs.textPrimary, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                                Text(tagSummary, color = cs.textSecondary, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.Medium)
                            }
                            if (tagsExpanded) {
                                HorizontalDivider(color = cs.borderPrimary.copy(alpha = 0.7f))
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    QuietTagLine(pal, "Load", LapLoadTag.entries.map { it to it.label }, loadTag) { loadTag = it }
                                    QuietTagLine(pal, "Terrain", LapTerrainTag.entries.map { it to it.label }, terrainTag) { terrainTag = it }
                                    QuietTagLine(pal, "Route", LapRouteTag.entries.map { it to it.label }, routeTag) { routeTag = it }
                                    QuietTagLine(pal, "Speed", LapSpeedTag.entries.map { it to it.label }, speedTag) { speedTag = it }
                                    QuietTagLine(pal, "Trigger", ReserveTriggerTag.entries.map { it to it.label }, triggerTag) { triggerTag = it }
                                }
                            }
                        }
                    }
                }

                // City + Note side by side
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompactInputBox(
                        pal = pal,
                        label = "City (optional)",
                        value = cityInput,
                        placeholder = "Optional",
                        keyboardType = KeyboardType.Text,
                        smallText = true,
                        onValueChange = { cityInput = it },
                        modifier = Modifier.weight(0.9f)
                    )
                    CompactInputBox(
                        pal = pal,
                        label = "Note (optional)",
                        value = noteInput,
                        placeholder = "Traffic, slope...",
                        keyboardType = KeyboardType.Text,
                        smallText = true,
                        onValueChange = { noteInput = it },
                        modifier = Modifier.weight(1.2f)
                    )
                }

                // Custom LedgeKit Date & Time Pill Triggers
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DateTimeTriggerPill(
                        pal = pal,
                        label = "Date",
                        value = dateDisplay,
                        active = openPicker == "date",
                        onClick = { openPicker = if (openPicker == "date") null else "date" },
                        modifier = Modifier.weight(1.15f)
                    )
                    DateTimeTriggerPill(
                        pal = pal,
                        label = "Time",
                        value = timeDisplay,
                        active = openPicker == "time",
                        onClick = { openPicker = if (openPicker == "time") null else "time" },
                        modifier = Modifier.weight(0.85f)
                    )
                }

                if (openPicker == "date") {
                    InlineDatePickerCard(
                        pal = pal,
                        calYear = calYear,
                        calMonth = calMonth,
                        selYear = selYear,
                        selMonth = selMonth,
                        selDay = selDay,
                        monthFullName = monthFull[calMonth],
                        onPrevMonth = {
                            if (calMonth == 0) { calMonth = 11; calYear -= 1 } else { calMonth -= 1 }
                        },
                        onNextMonth = {
                            if (calMonth == 11) { calMonth = 0; calYear += 1 } else { calMonth += 1 }
                        },
                        onSelectDay = { y, m, d ->
                            selYear = y; selMonth = m; selDay = d
                            calYear = y; calMonth = m
                        },
                        onDone = { openPicker = null }
                    )
                } else if (openPicker == "time") {
                    InlineTimePickerCard(
                        pal = pal,
                        hour12 = selHour12,
                        minute = selMinute,
                        isPm = selIsPm,
                        onSetTime = { h, m, pm ->
                            selHour12 = h; selMinute = m; selIsPm = pm
                        },
                        onDone = { openPicker = null }
                    )
                }

                // Sync Bar
                if (includeFill) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (syncToFuelLog) cs.surfaceSuccessSubtle else cs.surfaceSecondary,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "Add to Expense Ledger",
                                    color = cs.textPrimary,
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (syncToFuelLog) "Creates $previewTitle" else "Keep in Fuel Log only",
                                    color = if (syncToFuelLog) cs.textSuccess else cs.textSecondary,
                                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Switch(
                                checked = syncToFuelLog,
                                onCheckedChange = { syncToFuelLog = it },
                                colors = ledgeKitSwitchColors()
                            )
                        }
                    }
                }

                val odoVal = odoInput.toDoubleOrNull()
                val fillOdoVal = if (mode == LabLogMode.BOTH && showDiffBunkOdo) {
                    fillOdoInput.toDoubleOrNull()?.takeIf { it > 0.0 } ?: odoVal
                } else {
                    odoVal
                }
                val fillValid = if (includeFill) {
                    (amountInput.toDoubleOrNull() ?: 0.0) > 0.0 || (litersInput.toDoubleOrNull() ?: 0.0) > 0.0
                } else true
                val canSave = odoVal != null && odoVal > 0.0 && fillValid && (!includeFill || (fillOdoVal != null && fillOdoVal > 0.0))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(0.75f).height(44.dp),
                        colors = ledgeKitOutlinedButtonColors()
                    ) {
                        Text("Cancel", fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = {
                            if (!canSave || odoVal == null) return@Button
                            val chosenMs = selectedTimestampMillis()
                            val eventsToSave = mutableListOf<ReserveLabEvent>()
                            if (includeReserve) {
                                eventsToSave.add(
                                    ReserveLabEvent(
                                        id = initialReserveEvent?.id ?: java.util.UUID.randomUUID().toString(),
                                        vehicleName = vehicleName,
                                        type = ReserveLabEventType.RESERVE_HIT,
                                        odometerKm = odoVal,
                                        timestampMs = chosenMs,
                                        city = cityInput.trim(),
                                        note = noteInput.trim(),
                                        loadTag = loadTag,
                                        terrainTag = terrainTag,
                                        routeTag = routeTag,
                                        speedTag = speedTag,
                                        triggerTag = triggerTag
                                    )
                                )
                            }
                            if (includeFill && fillOdoVal != null) {
                                val cleanPetroleum = IndianPetroleumCatalog.normalizeName(petroleumInput)
                                if (cleanPetroleum.isNotBlank() &&
                                    !IndianPetroleumCatalog.hasExactMatch(cleanPetroleum, customPetroleums)
                                ) {
                                    onAddCustomPetroleum(cleanPetroleum)
                                }
                                eventsToSave.add(
                                    ReserveLabEvent(
                                        id = initialFillEvent?.id ?: java.util.UUID.randomUUID().toString(),
                                        vehicleName = vehicleName,
                                        type = ReserveLabEventType.FILL_UP,
                                        odometerKm = fillOdoVal,
                                        timestampMs = if (includeReserve) chosenMs + 1_000L else chosenMs,
                                        amountInr = amountInput.toDoubleOrNull() ?: 0.0,
                                        pricePerLiter = priceInput.toDoubleOrNull() ?: 0.0,
                                        liters = litersInput.toDoubleOrNull() ?: 0.0,
                                        city = cityInput.trim(),
                                        petroleumName = cleanPetroleum,
                                        note = noteInput.trim(),
                                        loadTag = loadTag,
                                        terrainTag = terrainTag,
                                        routeTag = routeTag,
                                        speedTag = speedTag,
                                        triggerTag = triggerTag,
                                        copiedToFuelLogId = initialFillEvent?.copiedToFuelLogId
                                    )
                                )
                            }
                            onSave(eventsToSave, syncToFuelLog)
                        },
                        enabled = canSave,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = cs.actionPrimary),
                        modifier = Modifier.weight(1.25f).height(44.dp)
                    ) {
                        Text(
                            text = if (isEditing) {
                                if (mode == LabLogMode.BOTH) "Update both" else "Update"
                            } else {
                                when (mode) {
                                    LabLogMode.BOTH -> "Save both"
                                    LabLogMode.RESERVE -> "Save reserve"
                                    LabLogMode.FILL -> "Save fill-up"
                                }
                            },
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactInputBox(
    pal: MileagePalette,
    label: String,
    value: String,
    placeholder: String,
    keyboardType: KeyboardType,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    smallText: Boolean = false,
    trailingActionLabel: String? = null,
    onTrailingAction: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = pal.s2.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, pal.bd),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, color = pal.t2, fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = FontWeight.SemiBold, maxLines = 1)
                if (trailingActionLabel != null && onTrailingAction != null) {
                    Text(
                        text = trailingActionLabel,
                        color = pal.blue,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable(onClick = onTrailingAction)
                    )
                }
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = pal.t1,
                    fontSize = if (smallText) LedgeKitTextStyles.Body6.fontSize else LedgeKitTextStyles.Body3.fontSize,
                    fontWeight = if (smallText) FontWeight.SemiBold else FontWeight.SemiBold
                ),
                cursorBrush = SolidColor(pal.blue),
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                decorationBox = { inner ->
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            color = pal.t2.copy(alpha = 0.55f),
                            fontSize = if (smallText) LedgeKitTextStyles.Body6.fontSize else LedgeKitTextStyles.Body6.fontSize
                        )
                    }
                    inner()
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun <T> QuietTagLine(
    pal: MileagePalette,
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            color = pal.t2,
            fontSize = LedgeKitTextStyles.Micro.fontSize,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(50.dp)
        )
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEach { (value, lbl) ->
                val isSel = value == selected
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSel) pal.t1 else pal.s2,
                    modifier = Modifier
                        .weight(1f)
                        .height(30.dp)
                        .clickable { onSelect(value) }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = lbl,
                            color = if (isSel) pal.s1 else pal.t2,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DateTimeTriggerPill(
    pal: MileagePalette,
    label: String,
    value: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (active) pal.pbg else pal.s2.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, if (active) pal.blue else pal.bd),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(label, color = if (active) pal.blue else pal.t2, fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = FontWeight.SemiBold)
                Text(if (active) "▴" else "▾", color = if (active) pal.blue else pal.t2, fontSize = LedgeKitTextStyles.Micro.fontSize)
            }
            Text(value, color = pal.t1, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

@Composable
private fun InlineDatePickerCard(
    pal: MileagePalette,
    calYear: Int,
    calMonth: Int,
    selYear: Int,
    selMonth: Int,
    selDay: Int,
    monthFullName: String,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDay: (Int, Int, Int) -> Unit,
    onDone: () -> Unit
) {
    val cal = remember(calYear, calMonth) {
        Calendar.getInstance().apply {
            set(calYear, calMonth, 1, 0, 0, 0)
        }
    }
    val firstDowOffset = cal.get(Calendar.DAY_OF_WEEK) - 1 // Sunday = 0
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val today = remember { Calendar.getInstance() }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = pal.s2.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, pal.bd),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Quick presets
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Today" to 0, "Yesterday" to -1, "2 days ago" to -2).forEach { (lbl, offset) ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = pal.s1,
                        border = BorderStroke(1.dp, pal.bd),
                        modifier = Modifier.clickable {
                            val t = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, offset) }
                            onSelectDay(t.get(Calendar.YEAR), t.get(Calendar.MONTH), t.get(Calendar.DAY_OF_MONTH))
                        }
                    ) {
                        Text(
                            text = lbl,
                            color = pal.t2,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            // Month navigation
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = pal.s1,
                    border = BorderStroke(1.dp, pal.bd),
                    modifier = Modifier.size(28.dp).clickable(onClick = onPrevMonth)
                ) {
                    Box(contentAlignment = Alignment.Center) { Text("‹", color = pal.t1, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold) }
                }
                Text("$monthFullName $calYear", color = pal.t1, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = pal.s1,
                    border = BorderStroke(1.dp, pal.bd),
                    modifier = Modifier.size(28.dp).clickable(onClick = onNextMonth)
                ) {
                    Box(contentAlignment = Alignment.Center) { Text("›", color = pal.t1, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold) }
                }
            }

            // Day-of-week header
            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("S", "M", "T", "W", "T", "F", "S").forEach { d ->
                    Text(
                        text = d,
                        color = pal.t2.copy(alpha = 0.7f),
                        fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Calendar grid rows
            val totalCells = firstDowOffset + daysInMonth
            val rows = (totalCells + 6) / 7
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                for (r in 0 until rows) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        for (c in 0 until 7) {
                            val idx = r * 7 + c
                            val dayNum = idx - firstDowOffset + 1
                            if (dayNum in 1..daysInMonth) {
                                val isSel = calYear == selYear && calMonth == selMonth && dayNum == selDay
                                val isToday = calYear == today.get(Calendar.YEAR) &&
                                    calMonth == today.get(Calendar.MONTH) &&
                                    dayNum == today.get(Calendar.DAY_OF_MONTH)
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(30.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSel) pal.blue else Color.Transparent)
                                        .then(
                                            if (!isSel && isToday) Modifier.border(1.dp, pal.blue, RoundedCornerShape(8.dp))
                                            else Modifier
                                        )
                                        .clickable { onSelectDay(calYear, calMonth, dayNum) }
                                ) {
                                    Text(
                                        text = dayNum.toString(),
                                        color = when {
                                            isSel -> CoreColors.Grayscale00
                                            isToday -> pal.blue
                                            else -> pal.t1
                                        },
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            } else {
                                Spacer(modifier = Modifier.weight(1f).height(30.dp))
                            }
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = pal.t1,
                    modifier = Modifier.clickable(onClick = onDone)
                ) {
                    Text("Done", color = pal.s1, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                }
            }
        }
    }
}

@Composable
private fun InlineTimePickerCard(
    pal: MileagePalette,
    hour12: Int,
    minute: Int,
    isPm: Boolean,
    onSetTime: (Int, Int, Boolean) -> Unit,
    onDone: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = pal.s2.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, pal.bd),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Now", "Morning", "Afternoon", "Evening").forEach { lbl ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = pal.s1,
                        border = BorderStroke(1.dp, pal.bd),
                        modifier = Modifier.clickable {
                            when (lbl) {
                                "Now" -> {
                                    val n = Calendar.getInstance()
                                    val h = n.get(Calendar.HOUR)
                                    onSetTime(if (h == 0) 12 else h, n.get(Calendar.MINUTE), n.get(Calendar.AM_PM) == Calendar.PM)
                                }
                                "Morning" -> onSetTime(8, 0, false)
                                "Afternoon" -> onSetTime(1, 30, true)
                                "Evening" -> onSetTime(6, 30, true)
                            }
                        }
                    ) {
                        Text(
                            text = lbl,
                            color = pal.t2,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TimeStepperBox(
                    pal = pal,
                    value = String.format(Locale.US, "%02d", hour12),
                    onMinus = { onSetTime(if (hour12 == 1) 12 else hour12 - 1, minute, isPm) },
                    onPlus = { onSetTime(if (hour12 == 12) 1 else hour12 + 1, minute, isPm) },
                    modifier = Modifier.weight(1f)
                )
                Text(":", color = pal.t2, fontSize = LedgeKitTextStyles.Title2.fontSize, fontWeight = FontWeight.SemiBold)
                TimeStepperBox(
                    pal = pal,
                    value = String.format(Locale.US, "%02d", minute),
                    onMinus = { onSetTime(hour12, (minute - 5 + 60) % 60, isPm) },
                    onPlus = { onSetTime(hour12, (minute + 5) % 60, isPm) },
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = pal.s1,
                    border = BorderStroke(1.dp, pal.bd)
                ) {
                    Column(modifier = Modifier.padding(3.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        listOf("AM" to false, "PM" to true).forEach { (lbl, pm) ->
                            val act = isPm == pm
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (act) pal.blue else Color.Transparent,
                                modifier = Modifier.clickable { onSetTime(hour12, minute, pm) }
                            ) {
                                Text(
                                    text = lbl,
                                    color = if (act) CoreColors.Grayscale00 else pal.t2,
                                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = pal.t1,
                    modifier = Modifier.clickable(onClick = onDone)
                ) {
                    Text("Done", color = pal.s1, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                }
            }
        }
    }
}

@Composable
private fun TimeStepperBox(
    pal: MileagePalette,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = pal.s1,
        border = BorderStroke(1.dp, pal.bd),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = pal.s2,
                modifier = Modifier.size(30.dp).clickable(onClick = onMinus)
            ) {
                Box(contentAlignment = Alignment.Center) { Text("−", color = pal.t1, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold) }
            }
            Text(value, color = pal.t1, fontSize = LedgeKitTextStyles.Body3.fontSize, fontWeight = FontWeight.SemiBold)
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = pal.s2,
                modifier = Modifier.size(30.dp).clickable(onClick = onPlus)
            ) {
                Box(contentAlignment = Alignment.Center) { Text("+", color = pal.t1, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold) }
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
            color = LedgeKitDesign.colors.textSecondary,
            fontSize = LedgeKitTextStyles.Micro.fontSize,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { (value, label) ->
                val isSel = selected == value
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isSel) LedgeKitDesign.colors.actionPrimary else LedgeKitDesign.colors.surfaceSecondary,
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clickable { onSelect(value) }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = label,
                            color = if (isSel) CoreColors.Grayscale00 else LedgeKitDesign.colors.textSecondary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
