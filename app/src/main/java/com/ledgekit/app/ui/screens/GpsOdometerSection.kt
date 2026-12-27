package com.ledgekit.app.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.GpsOdometerStore
import com.ledgekit.app.data.GpsTripRecord
import com.ledgekit.app.data.Money
import com.ledgekit.app.ui.components.LedgeKitButtonShape
import com.ledgekit.app.ui.components.ledgeKitOutlinedButtonColors
import com.ledgekit.app.ui.components.ledgeKitPrimaryButtonColors
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import com.ledgekit.app.ui.components.ledgeKitOutlinedTextFieldColors

internal enum class GpsTrackingStatus {
    IDLE,
    RUNNING,
    PAUSED
}

internal data class GpsLiveUiState(
    val status: GpsTrackingStatus = GpsTrackingStatus.IDLE,
    val currentSpeedKmh: Double = 0.0,
    val maxSpeedKmh: Double = 0.0,
    val tripKm: Double = 0.0,
    val elapsedSec: Long = 0L,
    val accuracyMeters: Float? = null,
    val satellitesInUse: Int = 0,
    val satellitesTotal: Int = 0,
    val hasLocationPermission: Boolean = false,
    val startOdoKm: Double? = null,
    val startTimeMillis: Long? = null,
    val startLat: Double? = null,
    val startLng: Double? = null,
    val endLat: Double? = null,
    val endLng: Double? = null,
    val speedHistory: List<Double> = listOf(0.0, 0.0, 0.0, 0.0, 0.0),
    val mileageHistory: List<Double> = listOf(45.0, 45.0, 45.0, 45.0, 45.0)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GpsOdometerTabContent(
    pal: MileagePalette,
    vehicles: List<String>,
    selectedVehicle: String,
    onSelectVehicle: (String) -> Unit,
    baseOdometerKm: Double,
    fuelLogLatestOdoKm: Double?,
    baselineKmPerL: Double,
    remainingReserveKm: Double?,
    currencySymbol: String,
    gpsState: GpsLiveUiState,
    speedLimitKmh: Int? = null,
    onSpeedLimitChange: (Int?) -> Unit = {},
    fuelUsedInput: String,
    onFuelUsedChange: (String) -> Unit,
    fuelPriceInput: String,
    onFuelPriceChange: (String) -> Unit,
    savedTrips: List<GpsTripRecord>,
    onStartOrPause: () -> Unit,
    onEndAndSave: () -> Unit,
    onStopWithoutSaving: () -> Unit,
    onStartNewTrip: () -> Unit,
    onSetOdometer: (Double) -> Unit,
    onLoadTripToCalc: (GpsTripRecord) -> Unit
) {
    val cs = LedgeKitDesign.colors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isDigitalHud by remember { mutableStateOf(false) }
    var showSetOdoSheet by remember { mutableStateOf(false) }
    var isBatteryUnrestricted by remember { mutableStateOf(isIgnoringBatteryOptimizationsSafe(context)) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isBatteryUnrestricted = isIgnoringBatteryOptimizationsSafe(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val isCar = selectedVehicle.contains("car", ignoreCase = true)
    val maxDialSpeed = if (isCar) 180.0 else 140.0
    val ecoMin = if (isCar) 55.0 else 38.0
    val ecoMax = if (isCar) 85.0 else 62.0

    val currentOdo = baseOdometerKm + gpsState.tripKm
    val isOverSpeedLimit = gpsState.status == GpsTrackingStatus.RUNNING &&
        GpsOdometerStore.isSpeedLimitExceeded(gpsState.currentSpeedKmh, speedLimitKmh)
    val parsedFuel = fuelUsedInput.toDoubleOrNull()?.takeIf { it > 0.0 }
    val parsedPrice = fuelPriceInput.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 101.5
    val liveMileage = GpsOdometerStore.computeLiveMileage(
        tripKm = gpsState.tripKm,
        fuelLiters = parsedFuel,
        currentSpeedKmh = gpsState.currentSpeedKmh,
        baselineKmPerL = baselineKmPerL,
        ecoMinKmh = ecoMin,
        ecoMaxKmh = ecoMax,
        isTrackingActive = gpsState.status == GpsTrackingStatus.RUNNING
    )
    val vehicleTrips = remember(savedTrips, selectedVehicle) {
        savedTrips.filter { it.vehicleName.equals(selectedVehicle, ignoreCase = true) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Vehicle Selector + Analog/Digital Pill Switch
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(vehicles) { v ->
                        val sel = v.equals(selectedVehicle, ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (sel) pal.blue else pal.s2,
                            modifier = Modifier.clickable { onSelectVehicle(v) }
                        ) {
                            Text(
                                text = v,
                                color = if (sel) CoreColors.Grayscale00 else pal.t2,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = pal.s2
                ) {
                    Row(modifier = Modifier.padding(3.dp)) {
                        listOf("Analog" to false, "Digital" to true).forEach { (label, digital) ->
                            val sel = isDigitalHud == digital
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (sel) pal.s1 else Color.Transparent,
                                modifier = Modifier.clickable { isDigitalHud = digital }
                            ) {
                                Text(
                                    text = label,
                                    color = if (sel) pal.t1 else pal.t2,
                                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Battery Optimization Guidance Banner (Play-safe: opens App Battery Settings)
        if (!isBatteryUnrestricted) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = pal.ambBg,
                    border = BorderStroke(1.dp, pal.amb.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Allow unrestricted battery for GPS",
                                color = pal.t1,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Prevents Android from throttling GPS when screen locks.",
                                color = pal.t2,
                                fontSize = LedgeKitTextStyles.Micro.fontSize
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = pal.blue,
                            modifier = Modifier.clickable { openAppBatterySettings(context) }
                        ) {
                            Text(
                                text = "Fix",
                                color = CoreColors.Grayscale00,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        // Main Instrument Cluster Card
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = pal.s1,
                border = BorderStroke(
                    width = if (isOverSpeedLimit) 1.5.dp else 1.dp,
                    color = if (isOverSpeedLimit) cs.textError else pal.bd
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Status Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val statusText = when (gpsState.status) {
                            GpsTrackingStatus.RUNNING -> "Tracking live GPS"
                            GpsTrackingStatus.PAUSED -> "Trip paused"
                            GpsTrackingStatus.IDLE -> if (gpsState.hasLocationPermission) "GPS ready" else "Tap Start to enable GPS"
                        }
                        val statusColor = when (gpsState.status) {
                            GpsTrackingStatus.RUNNING -> pal.ok
                            GpsTrackingStatus.PAUSED -> pal.amb
                            GpsTrackingStatus.IDLE -> pal.t2
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(statusColor)
                            )
                            Text(
                                text = statusText,
                                color = statusColor,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                            val signalPill = when {
                                gpsState.satellitesInUse > 0 && gpsState.accuracyMeters != null ->
                                    "${gpsState.satellitesInUse} sats • ±${gpsState.accuracyMeters.roundToInt()}m"
                                gpsState.satellitesInUse > 0 ->
                                    "${gpsState.satellitesInUse} sats"
                                gpsState.accuracyMeters != null ->
                                    "±${gpsState.accuracyMeters.roundToInt()}m"
                                gpsState.status == GpsTrackingStatus.RUNNING ->
                                    "Searching GPS..."
                                else -> null
                            }
                            if (signalPill != null) {
                                Text(
                                    text = signalPill,
                                    color = pal.t3,
                                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        val (zoneLabel, zoneFg, zoneBg) = when {
                            isOverSpeedLimit -> Triple("Over ${speedLimitKmh} km/h", cs.textError, cs.surfaceErrorSubtle)
                            gpsState.currentSpeedKmh < 2.0 -> Triple("Idle", pal.t3, pal.s2)
                            gpsState.currentSpeedKmh in ecoMin..ecoMax -> Triple("Eco zone", pal.ok, pal.okBg)
                            gpsState.currentSpeedKmh > ecoMax -> Triple("High burn", pal.amb, pal.ambBg)
                            else -> Triple("City pace", pal.blue, pal.pbg)
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = zoneBg,
                            border = BorderStroke(1.dp, zoneFg.copy(alpha = 0.3f))
                        ) {
                            Text(
                                text = zoneLabel,
                                color = zoneFg,
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }

                    // Analog Speedometer OR Digital HUD
                    if (!isDigitalHud) {
                        AnalogSpeedometerDial(
                            speedKmh = gpsState.currentSpeedKmh,
                            maxSpeedKmh = maxDialSpeed,
                            ecoMinKmh = ecoMin,
                            ecoMaxKmh = ecoMax,
                            liveMileageKmPerL = liveMileage.kmPerL,
                            isRunning = gpsState.status == GpsTrackingStatus.RUNNING,
                            isOverSpeedLimit = isOverSpeedLimit,
                            pal = pal
                        )
                    } else {
                        DigitalSpeedometerHud(
                            speedKmh = gpsState.currentSpeedKmh,
                            maxSpeedKmh = gpsState.maxSpeedKmh,
                            dialMaxSpeedKmh = maxDialSpeed,
                            liveMileageKmPerL = liveMileage.kmPerL,
                            isExact = liveMileage.isExactFuelBased,
                            fuelPrice = parsedPrice,
                            currencySymbol = currencySymbol,
                            remainingReserveKm = remainingReserveKm,
                            isOverSpeedLimit = isOverSpeedLimit,
                            pal = pal
                        )
                    }

                    // Live Telemetry Sparkline
                    LiveTelemetrySparkline(
                        speedHistory = gpsState.speedHistory,
                        mileageHistory = gpsState.mileageHistory,
                        maxDialSpeed = maxDialSpeed,
                        baselineKmPerL = baselineKmPerL,
                        pal = pal
                    )

                    // Mechanical Rolling Odometer Strip (Default 000000.0 km + Set odometer button)
                    MechanicalOdometerCard(
                        odometerKm = currentOdo,
                        tripKm = gpsState.tripKm,
                        pal = pal,
                        onSetOdometerClick = {
                            if (gpsState.status == GpsTrackingStatus.RUNNING) {
                                // Only allow editing when idle or paused
                            } else {
                                showSetOdoSheet = true
                            }
                        },
                        canEdit = gpsState.status != GpsTrackingStatus.RUNNING
                    )

                    // 3-Cell Live Telemetry Row (Trip distance | Run cost | Time (Avg))
                    val avgSpeed = if (gpsState.elapsedSec > 2L) {
                        gpsState.tripKm / (gpsState.elapsedSec / 3600.0)
                    } else 0.0
                    val runCostText = if (gpsState.tripKm > 0.0 && liveMileage.kmPerL != null && liveMileage.kmPerL > 0.0) {
                        "$currencySymbol${Money.formatNumber((gpsState.tripKm / liveMileage.kmPerL) * parsedPrice, maxDecimals = 2, grouped = false)}"
                    } else "--"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GpsTeleCell(
                            label = "Trip distance",
                            value = "${Money.formatNumber(gpsState.tripKm, maxDecimals = 2, grouped = false)} km",
                            valueColor = pal.blue,
                            pal = pal,
                            modifier = Modifier.weight(1f)
                        )
                        GpsTeleCell(
                            label = "Run cost",
                            value = runCostText,
                            valueColor = pal.t1,
                            pal = pal,
                            modifier = Modifier.weight(1f)
                        )
                        GpsTeleCell(
                            label = "Time (Avg)",
                            value = "${GpsOdometerStore.formatDuration(gpsState.elapsedSec)} (${avgSpeed.roundToInt()})",
                            valueColor = pal.t1,
                            pal = pal,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Primary Trip Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isRunning = gpsState.status == GpsTrackingStatus.RUNNING
                        val btnBg = if (isRunning) cs.textWarning else pal.blue
                        val btnFg = if (isRunning) CoreColors.Grayscale950 else CoreColors.Grayscale00
                        Button(
                            onClick = onStartOrPause,
                            shape = LedgeKitButtonShape,
                            colors = ButtonDefaults.buttonColors(containerColor = btnBg, contentColor = btnFg),
                            modifier = Modifier
                                .weight(1.25f)
                                .height(46.dp)
                        ) {
                            Icon(
                                imageVector = if (isRunning) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = when (gpsState.status) {
                                    GpsTrackingStatus.IDLE -> "Start GPS trip"
                                    GpsTrackingStatus.RUNNING -> "Pause trip"
                                    GpsTrackingStatus.PAUSED -> "Resume trip"
                                },
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }

                        val canEnd = gpsState.status != GpsTrackingStatus.IDLE
                        OutlinedButton(
                            onClick = onEndAndSave,
                            enabled = canEnd,
                            shape = LedgeKitButtonShape,
                            border = BorderStroke(1.dp, if (canEnd) cs.textError.copy(alpha = 0.45f) else pal.bd),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = if (canEnd) cs.surfaceErrorSubtle else pal.s1,
                                contentColor = if (canEnd) cs.textError else pal.t2
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "End & save",
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }

                    if (gpsState.status != GpsTrackingStatus.IDLE) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onStopWithoutSaving,
                                shape = LedgeKitButtonShape,
                                colors = ledgeKitOutlinedButtonColors(),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                            ) {
                                Text(
                                    text = "Stop (don't save)",
                                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            OutlinedButton(
                                onClick = onStartNewTrip,
                                shape = LedgeKitButtonShape,
                                colors = ledgeKitOutlinedButtonColors(),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                            ) {
                                Text(
                                    text = "Start new trip",
                                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    // Wrapped Speed Alert Chips (no horizontal clipping)
                    HorizontalDivider(color = pal.bd, thickness = 1.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Speed alert",
                            color = if (isOverSpeedLimit) cs.textError else pal.t2,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.Medium
                        )
                        val limits: List<Pair<String, Int?>> = listOf(
                            "Off" to null,
                            "50" to 50,
                            "60" to 60,
                            "80" to 80,
                            "100" to 100
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            limits.forEach { (label, value) ->
                                val sel = speedLimitKmh == value
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = when {
                                        sel && value != null && isOverSpeedLimit -> cs.surfaceErrorSubtle
                                        sel -> pal.pbg
                                        else -> pal.s2
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        when {
                                            sel && value != null && isOverSpeedLimit -> cs.textError
                                            sel -> pal.blue
                                            else -> pal.bd
                                        }
                                    ),
                                    modifier = Modifier.clickable { onSpeedLimitChange(value) }
                                ) {
                                    Text(
                                        text = if (value == null) label else "$label km/h",
                                        color = when {
                                            sel && value != null && isOverSpeedLimit -> cs.textError
                                            sel -> pal.ptx
                                            else -> pal.t2
                                        },
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Start -> End GPS Point Card
        item {
            GpsStartEndCard(
                gpsState = gpsState,
                baseOdometerKm = baseOdometerKm,
                currentOdoKm = currentOdo,
                pal = pal
            )
        }

        // Real-Time Mileage Calculation Card
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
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
                            text = "Real-time mileage",
                            color = pal.t1,
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (liveMileage.isExactFuelBased) "Exact fuel" else "Auto estimate",
                            color = pal.t2,
                            fontSize = LedgeKitTextStyles.Micro.fontSize
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = fuelUsedInput,
                            onValueChange = onFuelUsedChange,
                            label = { Text("Fuel used (L)", fontSize = LedgeKitTextStyles.Micro.fontSize) },
                            placeholder = { Text("Auto", fontSize = LedgeKitTextStyles.Caption5.fontSize) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                            colors = ledgeKitOutlinedTextFieldColors()
                        )
                        OutlinedTextField(
                            value = fuelPriceInput,
                            onValueChange = onFuelPriceChange,
                            label = { Text("Price ($currencySymbol/L)", fontSize = LedgeKitTextStyles.Micro.fontSize) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                            colors = ledgeKitOutlinedTextFieldColors()
                        )
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val presets = listOf("Auto live" to "", "0.2 L" to "0.2", "0.5 L" to "0.5", "1 L" to "1", "2 L" to "2")
                        items(presets) { (label, presetVal) ->
                            val sel = fuelUsedInput.trim() == presetVal
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (sel) pal.pbg else pal.s2,
                                border = BorderStroke(1.dp, if (sel) pal.blue else pal.bd),
                                modifier = Modifier.clickable { onFuelUsedChange(presetVal) }
                            ) {
                                Text(
                                    text = label,
                                    color = if (sel) pal.ptx else pal.t2,
                                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = pal.s2,
                        border = BorderStroke(1.dp, pal.bd),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = if (liveMileage.isExactFuelBased) "Trip km ÷ Fuel" else "Live efficiency",
                                    color = pal.t2,
                                    fontSize = LedgeKitTextStyles.Micro.fontSize
                                )
                                Text(
                                    text = liveMileage.kmPerL?.let {
                                        "${Money.formatNumber(it, maxDecimals = 2, grouped = false)} km/L"
                                    } ?: "Start trip to calculate",
                                    color = pal.ok,
                                    fontSize = LedgeKitTextStyles.Body3.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Running cost",
                                    color = pal.t2,
                                    fontSize = LedgeKitTextStyles.Micro.fontSize
                                )
                                Text(
                                    text = liveMileage.kmPerL?.let { kmpl ->
                                        "$currencySymbol${Money.formatNumber(parsedPrice / kmpl, maxDecimals = 2, grouped = false)} / km"
                                    } ?: "--",
                                    color = pal.t1,
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recent GPS Trips
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = pal.s1,
                border = BorderStroke(1.dp, pal.bd),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Recent GPS trips",
                            color = pal.t1,
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${vehicleTrips.size} saved",
                            color = pal.t2,
                            fontSize = LedgeKitTextStyles.Micro.fontSize
                        )
                    }
                    if (vehicleTrips.isEmpty()) {
                        Text(
                            text = "No GPS trips saved for $selectedVehicle yet. Start a trip to track distance from start to end.",
                            color = pal.t3,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize
                        )
                    } else {
                        vehicleTrips.take(8).forEach { trip ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = pal.s2,
                                border = BorderStroke(1.dp, pal.bd),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onLoadTripToCalc(trip) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(11.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = DateTimeFormatters.formatDayMonthYear(trip.endedAtMillis),
                                            color = pal.t1,
                                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "${Money.formatNumber(trip.startOdoKm)} → ${Money.formatNumber(trip.endOdoKm)} km • ${GpsOdometerStore.formatDuration(trip.durationSec)}",
                                            color = pal.t2,
                                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "${Money.formatNumber(trip.distanceKm, maxDecimals = 2, grouped = false)} km",
                                            color = pal.t1,
                                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = trip.mileageKmPerL?.let {
                                                "${Money.formatNumber(it, maxDecimals = 1, grouped = false)} km/L"
                                            } ?: "Tap for Calc",
                                            color = pal.ok,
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
    }

    if (showSetOdoSheet) {
        SetOdometerBottomSheet(
            vehicleName = selectedVehicle,
            currentOdoKm = baseOdometerKm,
            fuelLogLatestOdoKm = fuelLogLatestOdoKm,
            pal = pal,
            onSave = { newKm ->
                onSetOdometer(newKm)
                showSetOdoSheet = false
            },
            onDismiss = { showSetOdoSheet = false }
        )
    }
}

@Composable
private fun AnalogSpeedometerDial(
    speedKmh: Double,
    maxSpeedKmh: Double,
    ecoMinKmh: Double,
    ecoMaxKmh: Double,
    liveMileageKmPerL: Double?,
    isRunning: Boolean,
    isOverSpeedLimit: Boolean = false,
    pal: MileagePalette
) {
    val cs = LedgeKitDesign.colors
    val animatedSpeed by animateFloatAsState(
        targetValue = speedKmh.toFloat().coerceIn(0f, maxSpeedKmh.toFloat()),
        animationSpec = tween(durationMillis = 320),
        label = "analogSpeedNeedle"
    )
    val trackColor = pal.s2
    val borderRing = pal.bd
    val ecoBandColor = pal.ok.copy(alpha = 0.25f)
    val redBandColor = cs.textError.copy(alpha = 0.25f)
    val activeArcColor = when {
        isOverSpeedLimit || animatedSpeed > maxSpeedKmh * 0.82 -> cs.textError
        animatedSpeed in ecoMinKmh.toFloat()..ecoMaxKmh.toFloat() -> pal.ok
        else -> pal.blue
    }
    val needleColor = cs.textError
    val tickMajorColor = pal.t2
    val tickMinorColor = pal.t3.copy(alpha = 0.5f)
    val bezelFill = pal.s1
    val bezelStroke = when {
        isOverSpeedLimit -> cs.textError
        isRunning -> activeArcColor.copy(alpha = 0.55f)
        else -> pal.bd
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(232.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(228.dp)) {
            val radius = size.minDimension * 0.44f
            val center = Offset(size.width / 2f, size.height * 0.52f)
            val startDeg = 140f
            val sweepDeg = 260f
            val arcTopLeft = Offset(center.x - radius, center.y - radius)
            val arcSize = Size(radius * 2f, radius * 2f)

            // Outer ring
            drawArc(
                color = borderRing,
                startAngle = startDeg - 6f,
                sweepAngle = sweepDeg + 12f,
                useCenter = false,
                topLeft = Offset(center.x - radius - 10f, center.y - radius - 10f),
                size = Size((radius + 10f) * 2f, (radius + 10f) * 2f),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )

            // Base track
            drawArc(
                color = trackColor,
                startAngle = startDeg,
                sweepAngle = sweepDeg,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round)
            )

            // Eco band
            val ecoStartDeg = startDeg + sweepDeg * (ecoMinKmh / maxSpeedKmh).toFloat()
            val ecoSweepDeg = sweepDeg * ((ecoMaxKmh - ecoMinKmh) / maxSpeedKmh).toFloat()
            drawArc(
                color = ecoBandColor,
                startAngle = ecoStartDeg,
                sweepAngle = ecoSweepDeg,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Butt)
            )

            // Redline band
            drawArc(
                color = redBandColor,
                startAngle = startDeg + sweepDeg * 0.82f,
                sweepAngle = sweepDeg * 0.18f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round)
            )

            // Active speed arc
            val frac = (animatedSpeed / maxSpeedKmh.toFloat()).coerceIn(0f, 1f)
            if (frac > 0.005f) {
                drawArc(
                    color = activeArcColor,
                    startAngle = startDeg,
                    sweepAngle = sweepDeg * frac,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // Major & minor ticks
            val totalTicks = (maxSpeedKmh / 5.0).roundToInt()
            for (i in 0..totalTicks) {
                val valKmh = i * 5
                val deg = startDeg + sweepDeg * (valKmh / maxSpeedKmh.toFloat())
                val rad = deg * (PI / 180.0)
                val isMajor = valKmh % 20 == 0
                val outerR = radius - 14.dp.toPx()
                val innerR = outerR - if (isMajor) 10.dp.toPx() else 5.dp.toPx()
                drawLine(
                    color = if (valKmh >= maxSpeedKmh * 0.82) needleColor else if (isMajor) tickMajorColor else tickMinorColor,
                    start = Offset(center.x + (cos(rad) * innerR).toFloat(), center.y + (sin(rad) * innerR).toFloat()),
                    end = Offset(center.x + (cos(rad) * outerR).toFloat(), center.y + (sin(rad) * outerR).toFloat()),
                    strokeWidth = if (isMajor) 2.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Precision tapered needle emerging from center bezel
            val needleRad = (startDeg + sweepDeg * frac) * (PI / 180.0)
            val innerNeedleR = 44.dp.toPx()
            val outerNeedleR = radius - 12.dp.toPx()
            drawLine(
                color = needleColor,
                start = Offset(
                    center.x + (cos(needleRad) * innerNeedleR).toFloat(),
                    center.y + (sin(needleRad) * innerNeedleR).toFloat()
                ),
                end = Offset(
                    center.x + (cos(needleRad) * outerNeedleR).toFloat(),
                    center.y + (sin(needleRad) * outerNeedleR).toFloat()
                ),
                strokeWidth = 3.5.dp.toPx(),
                cap = StrokeCap.Round
            )

            // Center bezel disc
            drawCircle(color = bezelFill, radius = 45.dp.toPx(), center = center)
            drawCircle(
                color = bezelStroke,
                radius = 45.dp.toPx(),
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
        }

        // Center crisp digital speed readout
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = animatedSpeed.roundToInt().toString(),
                color = if (isOverSpeedLimit) cs.textError else pal.t1,
                fontSize = LedgeKitTextStyles.Heading3.fontSize,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "km/h",
                color = pal.t3,
                fontSize = LedgeKitTextStyles.Micro.fontSize,
                fontWeight = FontWeight.Medium
            )
        }

        // Bottom live mileage pill inside dial aperture
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (liveMileageKmPerL != null) pal.okBg else pal.s2,
            border = BorderStroke(1.dp, if (liveMileageKmPerL != null) pal.ok.copy(alpha = 0.45f) else pal.bd),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp)
        ) {
            Text(
                text = liveMileageKmPerL?.let {
                    "${Money.formatNumber(it, maxDecimals = 1, grouped = false)} km/L"
                } ?: "Mileage --",
                color = if (liveMileageKmPerL != null) pal.ok else pal.t3,
                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
private fun DigitalSpeedometerHud(
    speedKmh: Double,
    maxSpeedKmh: Double,
    dialMaxSpeedKmh: Double,
    liveMileageKmPerL: Double?,
    isExact: Boolean,
    fuelPrice: Double,
    currencySymbol: String,
    remainingReserveKm: Double?,
    isOverSpeedLimit: Boolean = false,
    pal: MileagePalette
) {
    val cs = LedgeKitDesign.colors
    val segmentCount = 24
    val activeSegments = ((speedKmh / dialMaxSpeedKmh) * segmentCount).roundToInt().coerceIn(0, segmentCount)

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Segmented velocity bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            for (i in 0 until segmentCount) {
                val ratio = i.toFloat() / (segmentCount - 1)
                val barColor = when {
                    i >= activeSegments -> pal.s2
                    ratio > 0.8f -> cs.textError
                    ratio in 0.25f..0.55f -> pal.ok
                    else -> pal.blue
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height((8 + (ratio * 16)).dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(barColor)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (isOverSpeedLimit) cs.surfaceErrorSubtle else pal.s2,
                border = BorderStroke(1.dp, if (isOverSpeedLimit) cs.textError else pal.bd),
                modifier = Modifier.weight(1.1f)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = speedKmh.roundToInt().toString(),
                        color = if (isOverSpeedLimit) cs.textError else pal.t1,
                        fontSize = LedgeKitTextStyles.Heading2.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("km/h", color = pal.t2, fontSize = LedgeKitTextStyles.Micro.fontSize)
                        Text("Max ${maxSpeedKmh.roundToInt()}", color = pal.t3, fontSize = LedgeKitTextStyles.Micro.fontSize)
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = pal.s2,
                border = BorderStroke(1.dp, pal.bd),
                modifier = Modifier.weight(1f)
            ) {
                Column(
                    modifier = Modifier.padding(13.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("Live mileage", color = pal.t2, fontSize = LedgeKitTextStyles.Micro.fontSize)
                    Text(
                        text = liveMileageKmPerL?.let {
                            "${Money.formatNumber(it, maxDecimals = 1, grouped = false)} km/L"
                        } ?: "--",
                        color = if (liveMileageKmPerL != null) pal.ok else pal.t3,
                        fontSize = LedgeKitTextStyles.Heading6.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = liveMileageKmPerL?.let { kmpl ->
                            "$currencySymbol${Money.formatNumber(fuelPrice / kmpl, maxDecimals = 2, grouped = false)}/km • ${if (isExact) "Exact" else "Auto"}"
                        } ?: "Start ride",
                        color = pal.t3,
                        fontSize = LedgeKitTextStyles.MicroSm.fontSize
                    )
                    remainingReserveKm?.let { rem ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = pal.ambBg
                        ) {
                            Text(
                                text = "~${rem.roundToInt()} km to reserve",
                                color = pal.amb,
                                fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveTelemetrySparkline(
    speedHistory: List<Double>,
    mileageHistory: List<Double>,
    maxDialSpeed: Double,
    baselineKmPerL: Double,
    pal: MileagePalette
) {
    val speedColor = pal.blue
    val mileageColor = pal.ok
    val gridColor = pal.bd.copy(alpha = 0.6f)

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = pal.s2,
        border = BorderStroke(1.dp, pal.bd),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Live telemetry", color = pal.t2, fontSize = LedgeKitTextStyles.Micro.fontSize)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Speed", color = speedColor, fontSize = LedgeKitTextStyles.MicroSm.fontSize, fontWeight = FontWeight.SemiBold)
                    Text("km/L", color = mileageColor, fontSize = LedgeKitTextStyles.MicroSm.fontSize, fontWeight = FontWeight.SemiBold)
                }
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
            ) {
                drawLine(
                    color = gridColor,
                    start = Offset(0f, size.height / 2f),
                    end = Offset(size.width, size.height / 2f),
                    strokeWidth = 1.dp.toPx()
                )
                if (speedHistory.size >= 2) {
                    val speedPath = Path()
                    speedHistory.forEachIndexed { idx, v ->
                        val x = (idx.toFloat() / (speedHistory.size - 1)) * size.width
                        val y = size.height - 4f - (v / maxDialSpeed).toFloat().coerceIn(0f, 1f) * (size.height - 8f)
                        if (idx == 0) speedPath.moveTo(x, y) else speedPath.lineTo(x, y)
                    }
                    drawPath(speedPath, color = speedColor, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
                }
                if (mileageHistory.size >= 2) {
                    val maxMl = (baselineKmPerL * 1.4).coerceAtLeast(10.0)
                    val mlPath = Path()
                    mileageHistory.forEachIndexed { idx, v ->
                        val x = (idx.toFloat() / (mileageHistory.size - 1)) * size.width
                        val y = size.height - 4f - (v / maxMl).toFloat().coerceIn(0f, 1f) * (size.height - 8f)
                        if (idx == 0) mlPath.moveTo(x, y) else mlPath.lineTo(x, y)
                    }
                    drawPath(
                        mlPath,
                        color = mileageColor,
                        style = Stroke(
                            width = 1.8.dp.toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun MechanicalOdometerCard(
    odometerKm: Double,
    tripKm: Double,
    pal: MileagePalette,
    onSetOdometerClick: () -> Unit,
    canEdit: Boolean
) {
    val (wholeDigits, tenthDigit) = GpsOdometerStore.formatOdometerDigits(odometerKm)
    val drumBrush = Brush.verticalGradient(
        listOf(CoreColors.Grayscale950, CoreColors.Grayscale850, CoreColors.Grayscale950)
    )
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = pal.s2,
        border = BorderStroke(1.dp, pal.bd),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Odometer",
                        color = pal.t2,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = pal.s1,
                        border = BorderStroke(1.dp, if (canEdit) pal.blue.copy(alpha = 0.45f) else pal.bd),
                        modifier = Modifier.clickable(enabled = canEdit, onClick = onSetOdometerClick)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = "Set odometer",
                                tint = if (canEdit) pal.blue else pal.t3,
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = "Set odometer",
                                color = if (canEdit) pal.blue else pal.t3,
                                fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                Text(
                    text = "Trip +${Money.formatNumber(tripKm, maxDecimals = 2, grouped = false)} km",
                    color = pal.blue,
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                wholeDigits.forEach { ch ->
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 2.dp)
                            .width(26.dp)
                            .height(34.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(drumBrush),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = ch.toString(),
                            color = CoreColors.Grayscale00,
                            fontSize = LedgeKitTextStyles.Body3.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Text(
                    text = ".",
                    color = pal.t3,
                    fontSize = LedgeKitTextStyles.Body3.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 2.dp)
                )
                Box(
                    modifier = Modifier
                        .width(26.dp)
                        .height(34.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(CoreColors.Grayscale800),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tenthDigit.toString(),
                        color = CoreColors.Yellow300,
                        fontSize = LedgeKitTextStyles.Body3.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "km",
                    color = pal.t2,
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun GpsTeleCell(
    label: String,
    value: String,
    valueColor: Color,
    pal: MileagePalette,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = pal.s2,
        border = BorderStroke(1.dp, pal.bd),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 9.dp),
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
                color = valueColor,
                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun GpsStartEndCard(
    gpsState: GpsLiveUiState,
    baseOdometerKm: Double,
    currentOdoKm: Double,
    pal: MileagePalette
) {
    val startOdo = gpsState.startOdoKm ?: baseOdometerKm
    val isLive = gpsState.status == GpsTrackingStatus.RUNNING
    Surface(
        shape = RoundedCornerShape(24.dp),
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
                    text = "Start & end points",
                    color = pal.t1,
                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (gpsState.status == GpsTrackingStatus.IDLE) {
                        "Waiting for start"
                    } else {
                        "${Money.formatNumber(gpsState.tripKm, maxDecimals = 2, grouped = false)} km tracked"
                    },
                    color = pal.t2,
                    fontSize = LedgeKitTextStyles.Micro.fontSize
                )
            }

            // Start node
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(11.dp)
                        .clip(CircleShape)
                        .background(pal.ok)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("Start point", color = pal.t3, fontSize = LedgeKitTextStyles.MicroSm.fontSize)
                    Text(
                        text = if (gpsState.startLat != null && gpsState.startLng != null) {
                            String.format(Locale.US, "%.4f°, %.4f°", gpsState.startLat, gpsState.startLng)
                        } else {
                            "Tap Start GPS trip to lock origin"
                        },
                        color = pal.t1,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${Money.formatNumber(startOdo)} km",
                        color = pal.t1,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = gpsState.startTimeMillis?.let { DateTimeFormatters.formatTime12Hour(it) } ?: "--",
                        color = pal.t3,
                        fontSize = LedgeKitTextStyles.MicroSm.fontSize
                    )
                }
            }

            // End / Current node
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(11.dp)
                        .clip(CircleShape)
                        .background(pal.blue)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isLive) "Current point (live)" else "End point",
                        color = pal.t3,
                        fontSize = LedgeKitTextStyles.MicroSm.fontSize
                    )
                    Text(
                        text = if (gpsState.endLat != null && gpsState.endLng != null) {
                            String.format(Locale.US, "%.4f°, %.4f°", gpsState.endLat, gpsState.endLng)
                        } else {
                            "Updates automatically as you move"
                        },
                        color = pal.t1,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (gpsState.status == GpsTrackingStatus.IDLE) "--" else "${Money.formatNumber(currentOdoKm)} km",
                        color = pal.t1,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (isLive) "Live" else "--",
                        color = pal.t3,
                        fontSize = LedgeKitTextStyles.MicroSm.fontSize
                    )
                }
            }
        }
    }
}

@Composable
internal fun LiveGpsActiveBanner(
    gpsState: GpsLiveUiState,
    pal: MileagePalette,
    onOpenGpsTab: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = pal.okBg,
        border = BorderStroke(1.dp, pal.ok.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clickable(onClick = onOpenGpsTab)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = null, tint = pal.ok, modifier = Modifier.size(16.dp))
                Text(
                    text = "GPS live • ${gpsState.currentSpeedKmh.roundToInt()} km/h • +${Money.formatNumber(gpsState.tripKm, maxDecimals = 2, grouped = false)} km",
                    color = pal.ok,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = "Open gauge",
                color = pal.t1,
                fontSize = LedgeKitTextStyles.Micro.fontSize,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SetOdometerBottomSheet(
    vehicleName: String,
    currentOdoKm: Double,
    fuelLogLatestOdoKm: Double?,
    pal: MileagePalette,
    onSave: (Double) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var odoText by remember(currentOdoKm) {
        mutableStateOf(Money.formatNumber(currentOdoKm, maxDecimals = 1, grouped = false))
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = cs.surfacePrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = cs.borderTertiary) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Set $vehicleName odometer",
                color = cs.textPrimary,
                fontSize = LedgeKitTextStyles.Title1.fontSize,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Starts from 0 km by default, or enter your vehicle dashboard reading.",
                color = cs.textSecondary,
                fontSize = LedgeKitTextStyles.Caption5.fontSize
            )
            OutlinedTextField(
                value = odoText,
                onValueChange = { odoText = it },
                label = { Text("Odometer reading (km)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
                colors = ledgeKitOutlinedTextFieldColors()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { odoText = "0" },
                    shape = LedgeKitButtonShape,
                    colors = ledgeKitOutlinedButtonColors()
                ) {
                    Text("Reset to 0 km", fontSize = LedgeKitTextStyles.Caption5.fontSize)
                }
                if (fuelLogLatestOdoKm != null && fuelLogLatestOdoKm > 0.0) {
                    OutlinedButton(
                        onClick = { odoText = Money.formatNumber(fuelLogLatestOdoKm, maxDecimals = 1, grouped = false) },
                        shape = LedgeKitButtonShape,
                        colors = ledgeKitOutlinedButtonColors()
                    ) {
                        Text(
                            "Use Fuel Log (${Money.formatNumber(fuelLogLatestOdoKm)})",
                            fontSize = LedgeKitTextStyles.Caption5.fontSize
                        )
                    }
                }
            }
            Button(
                onClick = {
                    val parsed = odoText.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                    onSave(parsed)
                },
                shape = LedgeKitButtonShape,
                colors = ledgeKitPrimaryButtonColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
            ) {
                Text("Save odometer", fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GpsTripSummarySheet(
    trip: GpsTripRecord,
    pal: MileagePalette,
    onDone: () -> Unit,
    onOpenInCalculator: () -> Unit,
    onLogFillUp: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDone,
        sheetState = sheetState,
        containerColor = cs.surfacePrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = cs.borderTertiary) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Outlined.Speed, contentDescription = null, tint = pal.ok)
                Text(
                    text = "Trip completed",
                    color = cs.textPrimary,
                    fontSize = LedgeKitTextStyles.Title1.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = pal.okBg,
                border = BorderStroke(1.dp, pal.ok.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Distance tracked", color = pal.t2, fontSize = LedgeKitTextStyles.Micro.fontSize)
                        Text(
                            text = "${Money.formatNumber(trip.distanceKm, maxDecimals = 2, grouped = false)} km",
                            color = pal.ok,
                            fontSize = LedgeKitTextStyles.Heading5.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Efficiency", color = pal.t2, fontSize = LedgeKitTextStyles.Micro.fontSize)
                        Text(
                            text = trip.mileageKmPerL?.let {
                                "${Money.formatNumber(it, maxDecimals = 1, grouped = false)} km/L"
                            } ?: "--",
                            color = pal.t1,
                            fontSize = LedgeKitTextStyles.Body3.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GpsTeleCell(
                    label = "Odometer",
                    value = "${Money.formatNumber(trip.startOdoKm)} → ${Money.formatNumber(trip.endOdoKm)}",
                    valueColor = pal.t1,
                    pal = pal,
                    modifier = Modifier.weight(1f)
                )
                GpsTeleCell(
                    label = "Time & Avg",
                    value = "${GpsOdometerStore.formatDuration(trip.durationSec)} • ${trip.avgSpeedKmh.roundToInt()} km/h",
                    valueColor = pal.t1,
                    pal = pal,
                    modifier = Modifier.weight(1f)
                )
            }

            Button(
                onClick = onDone,
                shape = LedgeKitButtonShape,
                colors = ledgeKitPrimaryButtonColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
            ) {
                Text("Done — keep saved", fontWeight = FontWeight.SemiBold)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenInCalculator,
                    shape = LedgeKitButtonShape,
                    colors = ledgeKitOutlinedButtonColors(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Open in Calc", fontSize = LedgeKitTextStyles.Caption5.fontSize)
                }
                OutlinedButton(
                    onClick = onLogFillUp,
                    shape = LedgeKitButtonShape,
                    colors = ledgeKitOutlinedButtonColors(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("+ Log Fill-Up", fontSize = LedgeKitTextStyles.Caption5.fontSize)
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}


private fun isIgnoringBatteryOptimizationsSafe(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
    return runCatching { pm.isIgnoringBatteryOptimizations(context.packageName) }.getOrDefault(true)
}

private fun openAppBatterySettings(context: Context) {
    val appDetails = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val started = runCatching { context.startActivity(appDetails); true }.getOrDefault(false)
    if (!started && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        }
    }
}
