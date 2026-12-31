package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.theme.CoreColors

import com.ledgekit.app.ui.theme.LedgeKitTextStyles

import androidx.compose.ui.res.stringResource
import com.ledgekit.app.R
import kotlinx.coroutines.launch
import android.widget.Toast
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.LedgerQueries
import com.ledgekit.app.data.FuelEntryMetrics
import com.ledgekit.app.data.FuelFillEntry
import com.ledgekit.app.data.MileageStore
import com.ledgekit.app.data.ReserveBaselineMode
import com.ledgekit.app.data.ReserveLabEvent
import com.ledgekit.app.data.ReserveLabEventType
import com.ledgekit.app.data.ReserveLabStore
import com.ledgekit.app.data.OdometerScanResult
import com.ledgekit.app.data.OdometerScanner
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.VehicleProfile
import com.ledgekit.app.data.WalletEntity
import androidx.compose.animation.animateColorAsState
import com.ledgekit.app.ui.components.d3SpringPress
import com.ledgekit.app.ui.theme.D3SpringPreset
import com.ledgekit.app.ui.theme.D3Springs
import com.ledgekit.app.ui.components.WalkthroughPrefs
import com.ledgekit.app.ui.components.formatINR
import java.util.Locale
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.ui.draw.clip
import androidx.core.content.ContextCompat
import com.ledgekit.app.data.GpsOdometerStore
import com.ledgekit.app.data.GpsTripRecord
import com.ledgekit.app.service.GpsServiceStatus
import com.ledgekit.app.service.GpsTrackingService

private enum class OdoScanTarget {
    START_ODO,
    END_ODO,
    LOG_FILL_ODO
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun MileageCalculatorScreen(
    wallets: List<WalletEntity>,
    categories: List<CategoryEntity>,
    defaultWalletId: Long?,
    autoOpenOdometerScanner: Boolean = false,
    onBack: () -> Unit,
    @Suppress("UNUSED_PARAMETER") onLogFuelExpenseToLedger: (TransactionEntity) -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currencySymbol = remember(wallets, defaultWalletId) {
        wallets.firstOrNull { it.id == defaultWalletId }?.currencySymbol?.ifBlank { null }
            ?: LedgerQueries.primaryCurrencySymbol(wallets)
    }
    var activeTab by rememberSaveable { mutableIntStateOf(1) } // 1 = Fuel Log (default), 2 = GPS Trip, 0 = Calc
    var labEvents by remember { mutableStateOf<List<ReserveLabEvent>>(emptyList()) }
    var customPetroleums by remember { mutableStateOf<List<String>>(emptyList()) }
    var labAutoSyncFuelLog by remember { mutableStateOf(true) }
    var showAddLabEventDialog by remember { mutableStateOf(false) }
    var editingLabPair by remember { mutableStateOf<Pair<ReserveLabEvent?, ReserveLabEvent?>?>(null) }

    // Stored fuel logs & vehicle profiles (name, tank capacity, reserve capacity)
    var vehicleProfiles by remember { mutableStateOf(listOf(VehicleProfile("My Bike", 12.0, 2.0), VehicleProfile("My Car", 40.0, 6.0))) }
    val vehicles = remember(vehicleProfiles) { vehicleProfiles.map { it.name } }
    var selectedVehicle by rememberSaveable { mutableStateOf("My Bike") }
    val selectedProfile = remember(vehicleProfiles, selectedVehicle) {
        vehicleProfiles.firstOrNull { it.name.equals(selectedVehicle, ignoreCase = true) }
            ?: VehicleProfile(selectedVehicle)
    }
    var showEditVehicleDialog by remember { mutableStateOf(false) }
    var showGuide by remember { mutableStateOf(false) }
    var entries by remember { mutableStateOf<List<FuelFillEntry>>(emptyList()) }
    var labBaselineMode by remember { mutableStateOf(ReserveBaselineMode.ROLLING_3) }
    var labCustomRateInput by rememberSaveable { mutableStateOf("") }
    var labLiveOdoInput by rememberSaveable { mutableStateOf("") }

    // GPS Odometer & Speedometer state (defaults to 0.0 km per vehicle)
    var savedGpsTrips by remember { mutableStateOf<List<GpsTripRecord>>(emptyList()) }
    var gpsBaseOdometerKm by remember { mutableDoubleStateOf(0.0) }
    var gpsFuelUsedInput by rememberSaveable { mutableStateOf("") }
    var gpsFuelPriceInput by rememberSaveable {
        mutableStateOf(String.format(Locale.US, "%.2f", MileageStore.getLastFuelPrice(context)))
    }
    var completedGpsTrip by remember { mutableStateOf<GpsTripRecord?>(null) }
    var hasGpsPermission by remember { mutableStateOf(hasGpsLocationPermission(context)) }
    var gpsSpeedLimitKmh by remember { mutableStateOf<Int?>(null) }
    val serviceSnap by GpsTrackingService.snapshot.collectAsState()
    val gpsState = remember(serviceSnap, hasGpsPermission) {
        GpsLiveUiState(
            status = when (serviceSnap.status) {
                GpsServiceStatus.IDLE -> GpsTrackingStatus.IDLE
                GpsServiceStatus.RUNNING -> GpsTrackingStatus.RUNNING
                GpsServiceStatus.PAUSED -> GpsTrackingStatus.PAUSED
            },
            currentSpeedKmh = serviceSnap.currentSpeedKmh,
            maxSpeedKmh = serviceSnap.maxSpeedKmh,
            tripKm = serviceSnap.tripKm,
            elapsedSec = serviceSnap.elapsedSec,
            accuracyMeters = serviceSnap.accuracyMeters,
            satellitesInUse = serviceSnap.satellitesInUse,
            satellitesTotal = serviceSnap.satellitesTotal,
            hasLocationPermission = hasGpsPermission,
            startOdoKm = serviceSnap.startOdoKm,
            startTimeMillis = serviceSnap.startTimeMillis,
            startLat = serviceSnap.startLat,
            startLng = serviceSnap.startLng,
            endLat = serviceSnap.endLat,
            endLng = serviceSnap.endLng,
            speedHistory = serviceSnap.speedHistory,
            mileageHistory = serviceSnap.mileageHistory
        )
    }
    LaunchedEffect(Unit) {
        showGuide = !WalkthroughPrefs.hasSeenSuspend(context, "mileage_calculator")
        val loadedProfiles = MileageStore.loadVehicleProfilesSuspend(context)
        val loadedEntries = MileageStore.loadEntriesSuspend(context)
        vehicleProfiles = loadedProfiles
        entries = loadedEntries
        savedGpsTrips = GpsOdometerStore.loadTrips(context)
        labEvents = ReserveLabStore.importMissingFromFuelEntries(context, loadedEntries)
        customPetroleums = ReserveLabStore.loadCustomPetroleums(context)
        labAutoSyncFuelLog = ReserveLabStore.loadAutoSyncFuelLog(context)
        labBaselineMode = ReserveLabStore.loadBaselineMode(context)
        val savedCustom = ReserveLabStore.loadCustomMileage(context)
        if (savedCustom != null) {
            labCustomRateInput = String.format(Locale.US, "%.1f", savedCustom)
        }
        if (loadedProfiles.none { it.name.equals(selectedVehicle, ignoreCase = true) }) {
            selectedVehicle = loadedProfiles.firstOrNull()?.name ?: "My Bike"
        }
    }
    val summary = remember(entries, selectedVehicle) {
        MileageStore.computeVehicleSummary(selectedVehicle, entries)
    }

    val fuelLogLatestOdoKm = remember(summary, labEvents, selectedVehicle) {
        val labMax = labEvents
            .filter { it.vehicleName.equals(selectedVehicle, ignoreCase = true) && it.odometerKm > 0.0 }
            .maxOfOrNull { it.odometerKm }
        val legacyMax = summary.entriesWithMetrics.firstOrNull { it.entry.odometerKm > 0.0 }?.entry?.odometerKm
        listOfNotNull(labMax, legacyMax).maxOrNull()
    }

    LaunchedEffect(selectedVehicle, fuelLogLatestOdoKm) {
        val storedOdo = GpsOdometerStore.getOdometerKm(context, selectedVehicle)
        gpsBaseOdometerKm = if (storedOdo <= 0.0 && fuelLogLatestOdoKm != null && fuelLogLatestOdoKm > 0.0) {
            fuelLogLatestOdoKm
        } else {
            storedOdo
        }
        gpsSpeedLimitKmh = GpsOdometerStore.getSpeedLimitKmh(context, selectedVehicle)
    }

    val gpsBaselineKmPerL = remember(summary, selectedVehicle) {
        summary.averageMileageKmPerL
            ?: if (selectedVehicle.contains("car", ignoreCase = true)) 15.5 else 45.0
    }
    val gpsRemainingReserveKm = remember(summary, selectedProfile, gpsBaselineKmPerL) {
        val usableKm = selectedProfile.usableCapacityLiters * gpsBaselineKmPerL
        val openDist = summary.entriesWithMetrics.firstOrNull()?.distanceSincePrevKm ?: 0.0
        (usableKm - openDist).takeIf { it > 0.0 }
    }

    fun startGpsTripNow(forceNew: Boolean = false) {
        GpsTrackingService.startOrResume(
            context = context,
            vehicleName = selectedVehicle,
            baseOdoKm = gpsBaseOdometerKm,
            baselineKmPerL = gpsBaselineKmPerL,
            fuelUsedLiters = gpsFuelUsedInput.toDoubleOrNull()?.takeIf { it > 0.0 },
            forceNew = forceNew
        )
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true
        hasGpsPermission = granted
        if (granted) {
            startGpsTripNow(forceNew = false)
        } else {
            Toast.makeText(context, "Precise location permission is required for accurate GPS tracking", Toast.LENGTH_LONG).show()
        }
    }

    fun toggleGpsStartOrPause() {
        when (gpsState.status) {
            GpsTrackingStatus.RUNNING -> GpsTrackingService.pause(context)
            GpsTrackingStatus.PAUSED, GpsTrackingStatus.IDLE -> {
                if (hasGpsLocationPermission(context)) {
                    hasGpsPermission = true
                    startGpsTripNow(forceNew = false)
                } else {
                    locationPermissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                }
            }
        }
    }

    fun stopGpsWithoutSaving() {
        GpsTrackingService.stopAndReset(context)
        Toast.makeText(context, "Trip stopped (not saved)", Toast.LENGTH_SHORT).show()
    }

    fun startNewGpsTrip() {
        if (hasGpsLocationPermission(context)) {
            hasGpsPermission = true
            startGpsTripNow(forceNew = true)
            Toast.makeText(context, "Started new GPS trip", Toast.LENGTH_SHORT).show()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    fun finishAndSaveGpsTrip() {
        val st = gpsState
        if (st.status == GpsTrackingStatus.IDLE) return
        val startOdo = st.startOdoKm ?: gpsBaseOdometerKm
        val endOdo = startOdo + st.tripKm
        val duration = st.elapsedSec.coerceAtLeast(1L)
        val avgSpeed = if (st.tripKm > 0.0) (st.tripKm / (duration / 3600.0)).coerceIn(0.0, 220.0) else 0.0
        val parsedFuel = gpsFuelUsedInput.toDoubleOrNull()?.takeIf { it > 0.0 }
        val isCar = selectedVehicle.contains("car", ignoreCase = true)
        val ecoMin = if (isCar) 55.0 else 38.0
        val ecoMax = if (isCar) 85.0 else 62.0
        val reading = GpsOdometerStore.computeLiveMileage(
            tripKm = st.tripKm,
            fuelLiters = parsedFuel,
            currentSpeedKmh = avgSpeed.takeIf { it > 0.0 } ?: st.currentSpeedKmh,
            baselineKmPerL = gpsBaselineKmPerL,
            ecoMinKmh = ecoMin,
            ecoMaxKmh = ecoMax,
            isTrackingActive = true
        )
        val record = GpsTripRecord(
            vehicleName = selectedVehicle,
            startOdoKm = startOdo,
            endOdoKm = endOdo,
            distanceKm = st.tripKm,
            durationSec = duration,
            avgSpeedKmh = avgSpeed,
            maxSpeedKmh = st.maxSpeedKmh,
            startLat = st.startLat,
            startLng = st.startLng,
            endLat = st.endLat,
            endLng = st.endLng,
            fuelLiters = parsedFuel,
            mileageKmPerL = reading.kmPerL,
            startedAtMillis = st.startTimeMillis ?: System.currentTimeMillis(),
            endedAtMillis = System.currentTimeMillis()
        )
        savedGpsTrips = GpsOdometerStore.saveTrip(context, record)
        GpsOdometerStore.setOdometerKm(context, selectedVehicle, endOdo)
        gpsBaseOdometerKm = endOdo
        completedGpsTrip = record
        GpsTrackingService.stopAndReset(context)
    }

    // Quick Calculator state
    var useOdometerMode by rememberSaveable { mutableStateOf(false) }
    var distanceInput by rememberSaveable { mutableStateOf("") }
    var startOdoInput by rememberSaveable { mutableStateOf("") }
    var endOdoInput by rememberSaveable { mutableStateOf("") }
    var fuelInputMode by rememberSaveable { mutableIntStateOf(0) } // 0 = By Amount & Price/L, 1 = Direct Liters
    var amountInput by rememberSaveable { mutableStateOf("") }
    var pricePerLiterInput by rememberSaveable {
        mutableStateOf(String.format(Locale.US, "%.2f", MileageStore.getLastFuelPrice(context)))
    }
    var litersInput by rememberSaveable { mutableStateOf("") }

    // Trip Cost Estimator state
    var tripDistInput by rememberSaveable { mutableStateOf("") }
    var tripMileageInput by rememberSaveable {
        mutableStateOf(
            summary.averageMileageKmPerL?.let { String.format(Locale.US, "%.1f", it) } ?: "45.0"
        )
    }
    var tripFuelPriceInput by rememberSaveable {
        mutableStateOf(String.format(Locale.US, "%.2f", MileageStore.getLastFuelPrice(context)))
    }
    var ridersCount by rememberSaveable { mutableIntStateOf(1) }

    // Dialogs for Fuel Log
    var showLogFillDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<FuelFillEntry?>(null) }
    var logFillOdoInput by remember { mutableStateOf("") }
    var showAddVehicleDialog by remember { mutableStateOf(false) }
    var selectedTripFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var adaptingMetric by remember { mutableStateOf<FuelEntryMetrics?>(null) }
    var newVehicleInput by remember { mutableStateOf("") }

    // Speedometer OCR Scan state
    var scanTarget by remember { mutableStateOf<OdoScanTarget?>(null) }
    var showScanSourceDialog by remember { mutableStateOf(false) }
    var pendingCaptureUri by remember { mutableStateOf<Uri?>(null) }
    var isScanningOdo by remember { mutableStateOf(false) }
    var scanResult by remember { mutableStateOf<OdometerScanResult?>(null) }

    LaunchedEffect(autoOpenOdometerScanner) {
        if (autoOpenOdometerScanner) {
            activeTab = 1
            showLogFillDialog = true
            scanTarget = OdoScanTarget.LOG_FILL_ODO
            showScanSourceDialog = true
        }
    }

    fun runOdoScan(uri: Uri) {
        isScanningOdo = true
        val latestPositiveOdo = summary.entriesWithMetrics.firstOrNull { it.entry.odometerKm > 0.0 }?.entry?.odometerKm
        val prevHint = when (scanTarget) {
            OdoScanTarget.END_ODO -> startOdoInput.toDoubleOrNull() ?: latestPositiveOdo
            OdoScanTarget.LOG_FILL_ODO -> latestPositiveOdo
            else -> latestPositiveOdo
        }
        OdometerScanner.scanImageUri(context, uri, prevHint) { res ->
            isScanningOdo = false
            if (res.error != null) {
                Toast.makeText(context, res.error, Toast.LENGTH_LONG).show()
            } else if (res.candidates.isEmpty()) {
                Toast.makeText(context, "No odometer number found. Try a clearer close-up of the meter.", Toast.LENGTH_LONG).show()
            } else {
                scanResult = res
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pendingCaptureUri
        if (ok && uri != null) {
            runOdoScan(uri)
        }
    }
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            runOdoScan(uri)
        }
    }

    fun requestSpeedometerScan(target: OdoScanTarget) {
        scanTarget = target
        showScanSourceDialog = true
    }

    val activeWalletId = defaultWalletId ?: wallets.firstOrNull()?.id ?: 1L
    val defaultFuelCategoryId = remember(categories) {
        categories.firstOrNull {
            !it.isIncome && (
                it.name.contains("petrol", ignoreCase = true) ||
                    it.name.contains("fuel", ignoreCase = true) ||
                    it.name.contains("diesel", ignoreCase = true) ||
                    it.name.contains("transport", ignoreCase = true)
                )
        }?.id ?: categories.firstOrNull { !it.isIncome }?.id ?: 1L
    }

    val pal = mileagePalette()
    Scaffold(
        containerColor = pal.bg,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.screen_mileage_calculator),
                        color = pal.t1,
                        fontSize = LedgeKitTextStyles.Title1.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = pal.t1
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showGuide = true }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = "Guide",
                            tint = pal.blue
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = pal.bg)
            )
        },
        floatingActionButton = {
            if (activeTab == 1) {
                ExtendedFloatingActionButton(
                    onClick = { showAddLabEventDialog = true },
                    shape = RoundedCornerShape(24.dp),
                    containerColor = pal.blue,
                    contentColor = CoreColors.Grayscale00
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Add Event", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .background(pal.bg)
        ) {
            // Segmented Mode Switcher
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = pal.s2,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val activePillBg = pal.s1
                    val activePillText = pal.ptx
                    listOf(
                        Triple("Fuel Log", Icons.Default.LocalGasStation, 1),
                        Triple("GPS Trip", Icons.Outlined.Speed, 2),
                        Triple("Calc", Icons.Default.Calculate, 0)
                    ).forEach { (label, icon, idx) ->
                        val isSel = activeTab == idx
                        val pillBg by animateColorAsState(
                            targetValue = if (isSel) activePillBg else Color.Transparent,
                            animationSpec = D3Springs.spec(D3SpringPreset.FADE),
                            label = "mileageTabBg_$idx"
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = pillBg,
                            modifier = Modifier
                                .weight(1f)
                                .d3SpringPress(pressedScale = 0.97f) { activeTab = idx }
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (isSel) activePillText else pal.t2,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = label,
                                    color = if (isSel) activePillText else pal.t2,
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (idx == 2 && gpsState.status == GpsTrackingStatus.RUNNING) {
                                    Spacer(Modifier.width(5.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(pal.ok)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (gpsState.status == GpsTrackingStatus.RUNNING && activeTab != 2) {
                LiveGpsActiveBanner(
                    gpsState = gpsState,
                    pal = pal,
                    onOpenGpsTab = { activeTab = 2 }
                )
            }

            if (activeTab == 0) {
                // ==================== TAB 0: QUICK CALCULATOR + TRIP COST ESTIMATOR ====================
                val computedDistanceKm = if (useOdometerMode) {
                    val s = startOdoInput.toDoubleOrNull() ?: 0.0
                    val e = endOdoInput.toDoubleOrNull() ?: 0.0
                    (e - s).coerceAtLeast(0.0)
                } else {
                    (distanceInput.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                }
                val fuelPrice = (pricePerLiterInput.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                val computedLiters = if (fuelInputMode == 0) {
                    val amt = (amountInput.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                    if (fuelPrice > 0.0) amt / fuelPrice else 0.0
                } else {
                    (litersInput.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                }
                val computedSpend = if (fuelInputMode == 0) {
                    (amountInput.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                } else {
                    computedLiters * fuelPrice
                }
                val mileageKmPerL = if (computedDistanceKm > 0.0 && computedLiters > 0.0) {
                    computedDistanceKm / computedLiters
                } else null
                val costPerKm = if (computedDistanceKm > 0.0 && computedSpend > 0.0) {
                    computedSpend / computedDistanceKm
                } else null

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Quick bridge from latest saved GPS trip
                    val latestGpsForVehicle = savedGpsTrips.firstOrNull {
                        it.vehicleName.equals(selectedVehicle, ignoreCase = true)
                    }
                    if (latestGpsForVehicle != null) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = pal.s1,
                                border = BorderStroke(1.dp, pal.bd),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        startOdoInput = Money.formatNumber(latestGpsForVehicle.startOdoKm, maxDecimals = 1, grouped = false)
                                        endOdoInput = Money.formatNumber(latestGpsForVehicle.endOdoKm, maxDecimals = 1, grouped = false)
                                        useOdometerMode = true
                                        Toast.makeText(
                                            context,
                                            "Loaded GPS trip (+${Money.formatNumber(latestGpsForVehicle.distanceKm, maxDecimals = 2, grouped = false)} km)",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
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
                                        Icon(Icons.Outlined.Speed, contentDescription = null, tint = pal.ok, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = "Pull latest GPS trip (+${Money.formatNumber(latestGpsForVehicle.distanceKm, maxDecimals = 2, grouped = false)} km)",
                                            color = pal.t1,
                                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Text(
                                        text = "Use",
                                        color = pal.blue,
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    // Card 1: Instant Mileage Calculator (Extracted to MileageTripCostAndDialogsHost.kt)
                    item {
                        MileageQuickCalculatorCard(
                            useOdometerMode = useOdometerMode,
                            onUseOdometerModeChange = { useOdometerMode = it },
                            distanceInput = distanceInput,
                            onDistanceChange = { distanceInput = it },
                            startOdoInput = startOdoInput,
                            onStartOdoChange = { startOdoInput = it },
                            endOdoInput = endOdoInput,
                            onEndOdoChange = { endOdoInput = it },
                            fuelInputMode = fuelInputMode,
                            onFuelInputModeChange = { fuelInputMode = it },
                            amountInput = amountInput,
                            onAmountChange = { amountInput = it },
                            litersInput = litersInput,
                            onLitersChange = { litersInput = it },
                            pricePerLiterInput = pricePerLiterInput,
                            onPricePerLiterChange = { pricePerLiterInput = it },
                            currencySymbol = currencySymbol,
                            onScanStartOdo = { requestSpeedometerScan(OdoScanTarget.START_ODO) },
                            onScanEndOdo = { requestSpeedometerScan(OdoScanTarget.END_ODO) }
                        )
                    }

                    // 3-Tile Readout Strip (Prototype Mileage / Cost per km / Fuel spend)
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MileageStatTile(
                                label = "Mileage",
                                value = mileageKmPerL?.let { Money.formatNumber(it, maxDecimals = 2, grouped = false) } ?: "—",
                                sub = "km/L",
                                isHero = true,
                                modifier = Modifier.weight(1.1f)
                            )
                            MileageStatTile(
                                label = "Cost / km",
                                value = costPerKm?.let { formatINR(it, currencySymbol) } ?: "—",
                                sub = if (computedDistanceKm > 0.0) "${Money.formatNumber(computedDistanceKm)} km" else "Distance",
                                modifier = Modifier.weight(1f)
                            )
                            MileageStatTile(
                                label = "Fuel spend",
                                value = if (computedSpend > 0.0) formatINR(computedSpend, currencySymbol) else "—",
                                sub = if (computedLiters > 0.0) "${Money.formatNumber(computedLiters, maxDecimals = 2, grouped = false)} L" else "Litres",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Card 2: Trip Fuel & Cost Estimator
                    item {
                        MileageTripCostEstimatorCard(
                            tripDistInput = tripDistInput,
                            onTripDistChange = { tripDistInput = it },
                            tripMileageInput = tripMileageInput,
                            onTripMileageChange = { tripMileageInput = it },
                            tripFuelPriceInput = tripFuelPriceInput,
                            onTripFuelPriceChange = { tripFuelPriceInput = it },
                            ridersCount = ridersCount,
                            onRidersCountChange = { ridersCount = it },
                            currencySymbol = currencySymbol
                        )
                    }
                    item { Spacer(Modifier.height(28.dp)) }
                }
            } else if (activeTab == 1) {
                // ==================== TAB 1: UNIFIED FUEL LOG (RESERVE LAB VIEW) ====================
                val labFallback = if (selectedVehicle.contains("car", ignoreCase = true)) 15.5 else 42.0
                val customRateParsed = labCustomRateInput.toDoubleOrNull()?.takeIf { it > 0.0 }
                val labSummary = remember(
                    selectedVehicle,
                    labEvents,
                    labBaselineMode,
                    customRateParsed,
                    labFallback,
                    selectedProfile.reserveCapacityLiters
                ) {
                    ReserveLabStore.computeSummary(
                        vehicleName = selectedVehicle,
                        allEvents = labEvents,
                        baselineMode = labBaselineMode,
                        customMileageKmPerL = customRateParsed,
                        fallbackMileageKmPerL = labFallback,
                        reserveCapacityLiters = selectedProfile.reserveCapacityLiters
                    )
                }
                ReserveLabTabContent(
                    pal = pal,
                    vehicles = vehicles,
                    selectedVehicle = selectedVehicle,
                    onSelectVehicle = { selectedVehicle = it },
                    summary = labSummary,
                    currencySymbol = currencySymbol,
                    customRateInput = labCustomRateInput,
                    onCustomRateChange = { next ->
                        labCustomRateInput = next
                        ReserveLabStore.saveCustomMileage(context, next.toDoubleOrNull())
                    },
                    onSelectBaseline = { mode ->
                        labBaselineMode = mode
                        ReserveLabStore.saveBaselineMode(context, mode)
                    },
                    liveOdoInput = labLiveOdoInput,
                    onLiveOdoChange = { labLiveOdoInput = it },
                    onToggleLapExcluded = { endEventId, currentlyExcluded ->
                        labEvents = ReserveLabStore.toggleLapExcluded(context, endEventId, currentlyExcluded)
                    },
                    selectedProfile = selectedProfile,
                    onAddVehicle = { showAddVehicleDialog = true },
                    onEditVehicle = { showEditVehicleDialog = true },
                    onAddEvent = { showAddLabEventDialog = true },
                    existingFuelEntryIds = remember(entries) { entries.map { it.id }.toSet() },
                    onDeleteEvent = { eventId ->
                        val linkedId = labEvents.firstOrNull { it.id == eventId }?.copiedToFuelLogId
                        labEvents = ReserveLabStore.deleteEvent(context, eventId)
                        if (!linkedId.isNullOrBlank() && labEvents.none { it.copiedToFuelLogId == linkedId }) {
                            scope.launch {
                                entries = MileageStore.deleteEntrySuspend(context, linkedId)
                            }
                        }
                        Toast.makeText(context, "Fuel event deleted", Toast.LENGTH_SHORT).show()
                    },
                    onEditCard = { resEv, fillEv ->
                        editingLabPair = resEv to fillEv
                    },
                    onCopyFillToFuelLog = { fillEvent ->
                        scope.launch {
                            val newEntry = ReserveLabStore.toFuelFillEntry(fillEvent, labEvents)
                            val cleanCity = newEntry.city
                            val resolvedCatId = resolveFuelCategoryId(categories, cleanCity, defaultFuelCategoryId)
                            val ledgerTitle = if (cleanCity.isNotBlank()) "Petrol - $cleanCity" else "Petrol - ${newEntry.vehicleName}"
                            val odoPrefix = if (newEntry.odometerKm > 0.0) {
                                "Odo: ${Money.formatNumber(newEntry.odometerKm)} km • "
                            } else ""
                            val ledgerTx = TransactionEntity(
                                walletId = activeWalletId,
                                categoryId = resolvedCatId,
                                title = ledgerTitle,
                                note = odoPrefix + String.format(
                                    Locale.US,
                                    "%.2f L @ %s%.2f/L",
                                    newEntry.liters,
                                    currencySymbol,
                                    newEntry.pricePerLiter
                                ) +
                                    (if (newEntry.isReserve) " • Reserve" else "") +
                                    (if (newEntry.petroleumName.isNotBlank()) " • ${newEntry.petroleumName}" else "") +
                                    (if (cleanCity.isNotBlank()) " • ${newEntry.vehicleName}" else "") +
                                    if (newEntry.note.isNotBlank()) " • ${newEntry.note}" else "",
                                amount = newEntry.amountPaid,
                                type = TxType.EXPENSE,
                                dateMillis = newEntry.dateMillis,
                                isPaid = true
                            )
                            val updatedEntries = MileageStore.addEntryWithLedgerSyncSuspend(context, newEntry, ledgerTx)
                            entries = updatedEntries
                            vehicleProfiles = MileageStore.loadVehicleProfilesSuspend(context)
                            labEvents = ReserveLabStore.markFillCopiedToFuelLog(context, fillEvent.id, newEntry.id)
                            Toast.makeText(context, "Synced to $ledgerTitle", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            } else {
                // ==================== TAB 2: GPS ODOMETER & SPEEDOMETER ====================
                GpsOdometerTabContent(
                    pal = pal,
                    vehicles = vehicles,
                    selectedVehicle = selectedVehicle,
                    onSelectVehicle = { selectedVehicle = it },
                    baseOdometerKm = gpsBaseOdometerKm,
                    fuelLogLatestOdoKm = fuelLogLatestOdoKm,
                    baselineKmPerL = gpsBaselineKmPerL,
                    remainingReserveKm = gpsRemainingReserveKm,
                    currencySymbol = currencySymbol,
                    gpsState = gpsState,
                    speedLimitKmh = gpsSpeedLimitKmh,
                    onSpeedLimitChange = { limit ->
                        gpsSpeedLimitKmh = limit
                        GpsOdometerStore.setSpeedLimitKmh(context, selectedVehicle, limit)
                    },
                    fuelUsedInput = gpsFuelUsedInput,
                    onFuelUsedChange = { gpsFuelUsedInput = it },
                    fuelPriceInput = gpsFuelPriceInput,
                    onFuelPriceChange = { gpsFuelPriceInput = it },
                    savedTrips = savedGpsTrips,
                    onStartOrPause = { toggleGpsStartOrPause() },
                    onEndAndSave = { finishAndSaveGpsTrip() },
                    onStopWithoutSaving = { stopGpsWithoutSaving() },
                    onStartNewTrip = { startNewGpsTrip() },
                    onSetOdometer = { newOdo ->
                        GpsOdometerStore.setOdometerKm(context, selectedVehicle, newOdo)
                        gpsBaseOdometerKm = newOdo
                        GpsTrackingService.updateStartOdoIfActive(newOdo)
                        Toast.makeText(
                            context,
                            "Odometer set to ${Money.formatNumber(newOdo)} km",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    onLoadTripToCalc = { trip ->
                        startOdoInput = Money.formatNumber(trip.startOdoKm, maxDecimals = 1, grouped = false)
                        endOdoInput = Money.formatNumber(trip.endOdoKm, maxDecimals = 1, grouped = false)
                        useOdometerMode = true
                        activeTab = 0
                        Toast.makeText(context, "Loaded GPS trip into Calculator", Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }
    }

    // ==================== DIALOGS (EXTRACTED TO MileageTripCostAndDialogsHost.kt) ====================
    MileageCalculatorDialogsHost(
        context = context,
        scope = scope,
        selectedVehicle = selectedVehicle,
        selectedProfile = selectedProfile,
        vehicleProfiles = vehicleProfiles,
        summary = summary,
        selectedTripFilter = selectedTripFilter,
        categories = categories,
        currencySymbol = currencySymbol,
        activeWalletId = activeWalletId,
        defaultFuelCategoryId = defaultFuelCategoryId,
        showLogFillDialog = showLogFillDialog,
        editingEntry = editingEntry,
        gpsCurrentOdoKm = gpsBaseOdometerKm + gpsState.tripKm,
        logFillOdoInput = logFillOdoInput,
        onLogFillOdoChange = { logFillOdoInput = it },
        onRequestLogFillScan = { requestSpeedometerScan(OdoScanTarget.LOG_FILL_ODO) },
        onEntriesUpdated = { entries = it },
        onProfilesUpdated = { vehicleProfiles = it },
        onSelectedVehicleChange = { selectedVehicle = it },
        onDismissLogFillDialog = { showLogFillDialog = false; editingEntry = null }, showAddVehicleDialog = showAddVehicleDialog,
        newVehicleInput = newVehicleInput,
        onNewVehicleInputChange = { newVehicleInput = it },
        onDismissAddVehicleDialog = { showAddVehicleDialog = false }, showEditVehicleDialog = showEditVehicleDialog, onDismissEditVehicleDialog = { showEditVehicleDialog = false },
        showGuide = showGuide,
        onDismissGuide = { showGuide = false },
        showScanSourceDialog = showScanSourceDialog,
        onTakeCameraPhoto = {
            showScanSourceDialog = false
            val uri = OdometerScanner.createTempCaptureUri(context)
            pendingCaptureUri = uri
            cameraLauncher.launch(uri)
        },
        onPickFromGallery = {
            showScanSourceDialog = false
            galleryLauncher.launch("image/*")
        },
        onDismissScanSourceDialog = { showScanSourceDialog = false },
        isScanningOdo = isScanningOdo,
        scanResult = scanResult,
        onDismissScanResult = { scanResult = null },
        onPickScannedKm = { chosenKm ->
            when (scanTarget) {
                OdoScanTarget.START_ODO -> startOdoInput = chosenKm.toString()
                OdoScanTarget.END_ODO -> endOdoInput = chosenKm.toString()
                OdoScanTarget.LOG_FILL_ODO -> logFillOdoInput = chosenKm.toString()
                null -> Unit
            }
            scanResult = null
            Toast.makeText(context, "Odometer set to $chosenKm km", Toast.LENGTH_SHORT).show()
        },
        adaptingMetric = adaptingMetric,
        onDismissAdaptingMetric = { adaptingMetric = null }
    )

    val vehicleLabEvents = remember(labEvents, selectedVehicle) {
        labEvents
            .filter { it.vehicleName.equals(selectedVehicle, ignoreCase = true) }
            .sortedByDescending { it.timestampMs }
    }
    val recentLabPrice = remember(vehicleLabEvents) {
        vehicleLabEvents.firstOrNull { it.pricePerLiter > 0.0 }?.pricePerLiter ?: 0.0
    }
    val recentLabCity = remember(vehicleLabEvents) {
        vehicleLabEvents.firstOrNull { it.city.isNotBlank() }?.city.orEmpty()
    }
    val lastLabOdo = remember(vehicleLabEvents) {
        vehicleLabEvents.maxOfOrNull { it.odometerKm }
    }

    val activeEditPair = editingLabPair
    if (activeEditPair != null) {
        AddReserveLabEventDialog(
            pal = pal,
            vehicleName = selectedVehicle,
            defaultPricePerLiter = recentLabPrice,
            defaultCity = recentLabCity,
            lastKnownOdo = lastLabOdo,
            currencySymbol = currencySymbol,
            initialAutoSyncFuelLog = false,
            initialReserveEvent = activeEditPair.first,
            initialFillEvent = activeEditPair.second,
            customPetroleums = customPetroleums,
            onAddCustomPetroleum = { name ->
                customPetroleums = ReserveLabStore.addCustomPetroleum(context, name)
            },
            onDismiss = { editingLabPair = null },
            onSave = { updatedEvents, _ ->
                val removeIds = setOfNotNull(activeEditPair.first?.id, activeEditPair.second?.id)
                labEvents = ReserveLabStore.replaceEvents(context, removeIds, updatedEvents)
                editingLabPair = null
                Toast.makeText(context, "Updated fuel event", Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showAddLabEventDialog) {
        AddReserveLabEventDialog(
            pal = pal,
            vehicleName = selectedVehicle,
            defaultPricePerLiter = recentLabPrice,
            defaultCity = recentLabCity,
            lastKnownOdo = lastLabOdo,
            currencySymbol = currencySymbol,
            initialAutoSyncFuelLog = labAutoSyncFuelLog,
            customPetroleums = customPetroleums,
            onAddCustomPetroleum = { name ->
                customPetroleums = ReserveLabStore.addCustomPetroleum(context, name)
            },
            onDismiss = { showAddLabEventDialog = false },
            onSave = { newEvents, shouldSync ->
                var updatedLab = labEvents
                newEvents.forEach { ev ->
                    updatedLab = ReserveLabStore.addEvent(context, ev)
                }
                labEvents = updatedLab
                showAddLabEventDialog = false
                val newEvent = newEvents.firstOrNull { it.type == ReserveLabEventType.FILL_UP }
                if (newEvent != null) {
                    labAutoSyncFuelLog = shouldSync
                    ReserveLabStore.saveAutoSyncFuelLog(context, shouldSync)
                    if (shouldSync && newEvent.amountInr > 0.0) {
                        scope.launch {
                            val newEntry = ReserveLabStore.toFuelFillEntry(newEvent, updatedLab)
                            val cleanCity = newEntry.city
                            val resolvedCatId = resolveFuelCategoryId(categories, cleanCity, defaultFuelCategoryId)
                            val ledgerTitle = if (cleanCity.isNotBlank()) "Petrol - $cleanCity" else "Petrol - ${newEntry.vehicleName}"
                            val odoPrefix = if (newEntry.odometerKm > 0.0) {
                                "Odo: ${Money.formatNumber(newEntry.odometerKm)} km • "
                            } else ""
                            val ledgerTx = TransactionEntity(
                                walletId = activeWalletId,
                                categoryId = resolvedCatId,
                                title = ledgerTitle,
                                note = odoPrefix + String.format(
                                    Locale.US,
                                    "%.2f L @ %s%.2f/L",
                                    newEntry.liters,
                                    currencySymbol,
                                    newEntry.pricePerLiter
                                ) +
                                    (if (newEntry.isReserve) " • Reserve" else "") +
                                    (if (newEntry.petroleumName.isNotBlank()) " • ${newEntry.petroleumName}" else "") +
                                    (if (cleanCity.isNotBlank()) " • ${newEntry.vehicleName}" else "") +
                                    if (newEntry.note.isNotBlank()) " • ${newEntry.note}" else "",
                                amount = newEntry.amountPaid,
                                type = TxType.EXPENSE,
                                dateMillis = newEntry.dateMillis,
                                isPaid = true
                            )
                            val updatedEntries = MileageStore.addEntryWithLedgerSyncSuspend(context, newEntry, ledgerTx)
                            entries = updatedEntries
                            vehicleProfiles = MileageStore.loadVehicleProfilesSuspend(context)
                            labEvents = ReserveLabStore.markFillCopiedToFuelLog(context, newEvent.id, newEntry.id)
                            Toast.makeText(context, "Saved & synced to $ledgerTitle", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        Toast.makeText(context, "Saved fuel event", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    Toast.makeText(context, "Saved reserve hit", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    val finishedTrip = completedGpsTrip
    if (finishedTrip != null) {
        GpsTripSummarySheet(
            trip = finishedTrip,
            pal = pal,
            onDone = { completedGpsTrip = null },
            onOpenInCalculator = {
                startOdoInput = Money.formatNumber(finishedTrip.startOdoKm, maxDecimals = 1, grouped = false)
                endOdoInput = Money.formatNumber(finishedTrip.endOdoKm, maxDecimals = 1, grouped = false)
                useOdometerMode = true
                activeTab = 0
                completedGpsTrip = null
            },
            onLogFillUp = {
                editingEntry = null
                logFillOdoInput = Money.formatNumber(finishedTrip.endOdoKm, maxDecimals = 1, grouped = false)
                activeTab = 1
                    showLogFillDialog = true
                completedGpsTrip = null
            }
        )
    }
}

private fun hasGpsLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

private fun formatKm(km: Double): String = Money.formatNumber(km, maxDecimals = 2, grouped = true)

