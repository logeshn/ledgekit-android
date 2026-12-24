package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.theme.CoreColors

import com.ledgekit.app.ui.theme.LedgeKitLetterSpacing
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
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import com.ledgekit.app.data.CategoryEntity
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
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.VehicleProfile
import com.ledgekit.app.data.WalletEntity
import androidx.compose.animation.animateColorAsState
import com.ledgekit.app.ui.components.d3SpringPress
import com.ledgekit.app.ui.theme.D3SpringPreset
import com.ledgekit.app.ui.theme.D3Springs
import com.ledgekit.app.ui.components.WalkthroughPrefs
import java.text.SimpleDateFormat
import java.util.Date
import com.ledgekit.app.ui.components.formatINR
import java.util.Locale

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
    var activeTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Calculator, 1 = Fuel Log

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
    var labEvents by remember { mutableStateOf<List<ReserveLabEvent>>(emptyList()) }
    var labBaselineMode by remember { mutableStateOf(ReserveBaselineMode.ROLLING_3) }
    var labCustomRateInput by rememberSaveable { mutableStateOf("") }
    var labLiveOdoInput by rememberSaveable { mutableStateOf("") }
    var labAutoSyncFuelLog by remember { mutableStateOf(true) }
    var showAddLabEventDialog by remember { mutableStateOf(false) }
    var editingLabPair by remember { mutableStateOf<Pair<ReserveLabEvent?, ReserveLabEvent?>?>(null) }
    LaunchedEffect(Unit) {
        showGuide = !WalkthroughPrefs.hasSeenSuspend(context, "mileage_calculator")
        val loadedProfiles = MileageStore.loadVehicleProfilesSuspend(context)
        val loadedEntries = MileageStore.loadEntriesSuspend(context)
        vehicleProfiles = loadedProfiles
        entries = loadedEntries
        labEvents = ReserveLabStore.loadEvents(context)
        labBaselineMode = ReserveLabStore.loadBaselineMode(context)
        labAutoSyncFuelLog = ReserveLabStore.loadAutoSyncFuelLog(context)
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
                    onClick = {
                        editingEntry = null
                        logFillOdoInput = ""
                        showLogFillDialog = true
                    },
                    shape = RoundedCornerShape(24.dp),
                    containerColor = pal.blue,
                    contentColor = CoreColors.Grayscale00
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Log Fill-Up", fontWeight = FontWeight.SemiBold)
                }
            } else if (activeTab == 2) {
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
                        Triple("Calc", Icons.Default.Calculate, 0),
                        Triple("Fuel Log (${entries.size})", Icons.Default.LocalGasStation, 1),
                        Triple("Lab (${countPairedLabEntries(labEvents)})", Icons.Default.Science, 2)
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
                            }
                        }
                    }
                }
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
                                value = mileageKmPerL?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                                sub = "km/L",
                                isHero = true,
                                modifier = Modifier.weight(1.1f)
                            )
                            MileageStatTile(
                                label = "Cost / km",
                                value = costPerKm?.let { String.format(Locale.US, "%s%.2f", currencySymbol, it) } ?: "—",
                                sub = if (computedDistanceKm > 0.0) String.format(Locale.US, "%.0f km", computedDistanceKm) else "Distance",
                                modifier = Modifier.weight(1f)
                            )
                            MileageStatTile(
                                label = "Fuel spend",
                                value = if (computedSpend > 0.0) formatINR(computedSpend, currencySymbol) else "—",
                                sub = if (computedLiters > 0.0) String.format(Locale.US, "%.2f L", computedLiters) else "Litres",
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
                // ==================== TAB 1: VEHICLE FUEL LOG & HISTORY ====================
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Vehicle Selector Strip + Compact Tank Summary Pill
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                items(vehicles) { v ->
                                    val isSel = selectedVehicle.equals(v, ignoreCase = true)
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (isSel) pal.blue else pal.s2,
                                        modifier = Modifier.combinedClickable(
                                            onClick = { selectedVehicle = v },
                                            onDoubleClick = {
                                                selectedVehicle = v
                                                showEditVehicleDialog = true
                                            },
                                            onLongClick = {
                                                selectedVehicle = v
                                                showEditVehicleDialog = true
                                            }
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DirectionsCar,
                                                contentDescription = null,
                                                tint = if (isSel) CoreColors.Grayscale00 else pal.t2,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = v,
                                                color = if (isSel) CoreColors.Grayscale00 else pal.t1,
                                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                                item {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = pal.s2,
                                        modifier = Modifier.clickable { showAddVehicleDialog = true }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Add,
                                                contentDescription = null,
                                                tint = pal.blue,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = "Add vehicle",
                                                color = pal.t1,
                                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = pal.s1,
                                border = BorderStroke(1.dp, pal.bd),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showEditVehicleDialog = true }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = String.format(
                                            Locale.US,
                                            "Tank %.1f L · Reserve %.1f L · Usable %.1f L",
                                            selectedProfile.tankCapacityLiters,
                                            selectedProfile.reserveCapacityLiters,
                                            selectedProfile.usableCapacityLiters
                                        ),
                                        color = pal.t2,
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "Edit",
                                        color = pal.blue,
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    // Expected Reserve Hero Banner (uses existing open reserve cycle & last/avg mileage)
                    item {
                        FuelLogReserveHeroBanner(
                            summary = summary,
                            profile = selectedProfile,
                            fallbackRateKmPerL = if (selectedVehicle.contains("car", ignoreCase = true)) 15.5 else 42.0
                        )
                    }

                    // 2x2 KPI Summary Grid
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Max),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = pal.s1,
                                    border = BorderStroke(1.dp, pal.blue),
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = "Common avg",
                                            color = pal.t2,
                                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                                            lineHeight = LedgeKitTextStyles.Caption5.lineHeight,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = summary.averageMileageKmPerL?.let { String.format(Locale.US, "%.1f km/L", it) } ?: "—",
                                            color = pal.blue,
                                            fontSize = LedgeKitTextStyles.Title2.fontSize,
                                            lineHeight = LedgeKitTextStyles.Body3.lineHeight,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (summary.missedGapCount > 0) {
                                                "${summary.missedGapCount} missed gap(s) adapted"
                                            } else {
                                                summary.bestMileageKmPerL?.let { String.format(Locale.US, "Best %.1f km/L", it) } ?: "Log 2+ reserve fills"
                                            },
                                            color = pal.t3,
                                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                                            lineHeight = LedgeKitTextStyles.Caption5.lineHeight,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (summary.hasOpenReserveCycle) {
                                            HorizontalDivider(
                                                color = pal.bd,
                                                modifier = Modifier.padding(top = 6.dp, bottom = 6.dp)
                                            )
                                            Text(
                                                text = "OPEN RESERVE CYCLE",
                                                color = pal.t2,
                                                fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                                lineHeight = LedgeKitTextStyles.Caption5.lineHeight,
                                                fontWeight = FontWeight.SemiBold,
                                                letterSpacing = LedgeKitLetterSpacing.Wide
                                            )
                                            Text(
                                                text = "${formatINR(summary.openReserveSpend, currencySymbol)} · ${String.format(Locale.US, "%.2f L", summary.openReserveLiters)}",
                                                color = pal.t1,
                                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                                lineHeight = LedgeKitTextStyles.Body6.lineHeight,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = summary.openReserveStartOdo?.let { "pooled since ${formatKm(it)} km" }
                                                    ?: "pooled in current cycle",
                                                color = pal.t3,
                                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                                lineHeight = LedgeKitTextStyles.Caption5.lineHeight,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                MileageKpiCard(
                                    label = "Latest fill",
                                    value = summary.latestMileageKmPerL?.let { String.format(Locale.US, "%.1f km/L", it) } ?: "—",
                                    sub = if (summary.totalDistanceKm > 0.0) {
                                        "${formatKm(summary.totalDistanceKm)} km tracked"
                                    } else {
                                        "${summary.fillCount} ${if (summary.fillCount == 1) "fill" else "fills"}"
                                    },
                                    accent = pal.t1,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                MileageKpiCard(
                                    label = "Cost per km",
                                    value = summary.avgCostPerKm?.let { String.format(Locale.US, "%s%.2f/km", currencySymbol, it) } ?: "—",
                                    sub = String.format(Locale.US, "%.2f L total", summary.totalLiters),
                                    accent = pal.blue,
                                    modifier = Modifier.weight(1f)
                                )
                                MileageKpiCard(
                                    label = "Total fuel spend",
                                    value = formatINR(summary.totalSpend, currencySymbol),
                                    sub = "${summary.fillCount} ${if (summary.fillCount == 1) "fill-up" else "fill-ups"}",
                                    accent = pal.t1,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // Multi-Trip Refill Summaries + Trip Filter Strip
                    if (summary.trips.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Trips & Refill Groups (${summary.trips.size})",
                                        color = pal.t2,
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (selectedTripFilter != null) {
                                        Text(
                                            text = "Show All",
                                            color = pal.blue,
                                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.clickable { selectedTripFilter = null }
                                        )
                                    }
                                }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(summary.trips, key = { it.tripName }) { tr ->
                                        val isTripSel = selectedTripFilter.equals(tr.tripName, ignoreCase = true)
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = if (isTripSel) pal.pbg else pal.s1,
                                            border = BorderStroke(1.dp, if (isTripSel) pal.blue else pal.bd),
                                            modifier = Modifier
                                                .widthIn(min = 165.dp)
                                                .clickable {
                                                    selectedTripFilter = if (isTripSel) null else tr.tripName
                                                }
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Text(
                                                    text = tr.tripName,
                                                    color = pal.t1,
                                                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = tr.avgMileageKmPerL?.let { String.format(Locale.US, "%.1f km/L", it) } ?: "Baseline fill",
                                                    color = pal.blue,
                                                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    text = "${tr.fillCount} refill${if (tr.fillCount == 1) "" else "s"} · ${formatINR(tr.totalSpend, currencySymbol)}",
                                                    color = pal.t2,
                                                    fontSize = LedgeKitTextStyles.Micro.fontSize
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val displayedMetrics = if (selectedTripFilter == null) {
                        summary.entriesWithMetrics
                    } else {
                        summary.entriesWithMetrics.filter { it.entry.tripName.equals(selectedTripFilter, ignoreCase = true) }
                    }

                    if (displayedMetrics.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = pal.s1,
                                border = BorderStroke(1.dp, pal.bd),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "No fill-ups logged for $selectedVehicle yet",
                                        color = pal.t1,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = LedgeKitTextStyles.Body6.fontSize
                                    )
                                    Text(
                                        text = "Tap '+ Log Fill-Up' below whenever you refuel. Mark Reserve fills when your vehicle hits reserve—partial fills in between pool automatically into the cycle.",
                                        color = pal.t2,
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        lineHeight = LedgeKitTextStyles.Body6.lineHeight
                                    )
                                }
                            }
                        }
                    } else {
                        items(displayedMetrics, key = { it.entry.id }) { m ->
                            val e = m.entry
                            fun openEdit() {
                                editingEntry = e
                                logFillOdoInput = if (e.odometerKm > 0.0) {
                                    if (kotlin.math.abs(e.odometerKm - kotlin.math.round(e.odometerKm)) < 0.005) {
                                        String.format(Locale.US, "%.0f", e.odometerKm)
                                    } else {
                                        String.format(Locale.US, "%.1f", e.odometerKm)
                                    }
                                } else ""
                                showLogFillDialog = true
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = pal.s1,
                                border = BorderStroke(1.dp, pal.bd),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { openEdit() }
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = pal.pbg,
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.LocalGasStation,
                                                contentDescription = null,
                                                tint = pal.ptx,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = if (e.odometerKm > 0.0) "${formatKm(e.odometerKm)} km" else "Odo skipped",
                                                color = if (e.odometerKm > 0.0) pal.t1 else pal.t2,
                                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                                lineHeight = LedgeKitTextStyles.Body6.lineHeight,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            if (m.mileageKmPerL != null) {
                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = pal.okBg
                                                ) {
                                                    Text(
                                                        text = String.format(Locale.US, "%.1f km/L", m.mileageKmPerL),
                                                        color = pal.ok,
                                                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                                                        lineHeight = LedgeKitTextStyles.Caption5.lineHeight,
                                                        fontWeight = FontWeight.SemiBold,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            when {
                                                m.calculationMethod == "Pooled (Reserve)" -> {
                                                    Surface(
                                                        shape = RoundedCornerShape(999.dp),
                                                        color = pal.ambBg
                                                    ) {
                                                        Text(
                                                            text = "Pooled (Reserve)",
                                                            color = pal.amb,
                                                            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                                            lineHeight = LedgeKitTextStyles.Caption5.lineHeight,
                                                            fontWeight = FontWeight.SemiBold,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                                e.isReserve -> {
                                                    Surface(
                                                        shape = RoundedCornerShape(999.dp),
                                                        color = pal.okBg
                                                    ) {
                                                        Text(
                                                            text = m.calculationMethod.ifBlank { "Reserve" },
                                                            color = pal.ok,
                                                            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                                            lineHeight = LedgeKitTextStyles.Caption5.lineHeight,
                                                            fontWeight = FontWeight.SemiBold,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                                e.isFullTank -> {
                                                    Surface(
                                                        shape = RoundedCornerShape(999.dp),
                                                        color = pal.okBg
                                                    ) {
                                                        Text(
                                                            text = m.calculationMethod.ifBlank { "Full Tank" },
                                                            color = pal.ok,
                                                            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                                            lineHeight = LedgeKitTextStyles.Caption5.lineHeight,
                                                            fontWeight = FontWeight.SemiBold,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                                else -> {
                                                    Surface(
                                                        shape = RoundedCornerShape(999.dp),
                                                        color = pal.ambBg
                                                    ) {
                                                        Text(
                                                            text = "Partial",
                                                            color = pal.amb,
                                                            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                                            lineHeight = LedgeKitTextStyles.Caption5.lineHeight,
                                                            fontWeight = FontWeight.SemiBold,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            if (e.tripName.isNotBlank()) {
                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = pal.pbg
                                                ) {
                                                    Text(
                                                        text = e.tripName,
                                                        color = pal.ptx,
                                                        fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                                        lineHeight = LedgeKitTextStyles.Caption5.lineHeight,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            if (m.isAdaptedWithMissedEstimate) {
                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = pal.s2
                                                ) {
                                                    Text(
                                                        text = "Adapted",
                                                        color = pal.t2,
                                                        fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                                        lineHeight = LedgeKitTextStyles.Caption5.lineHeight,
                                                        fontWeight = FontWeight.SemiBold,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = buildString {
                                                append(formatShortFuelDate(e.dateMillis))
                                                if (e.city.isNotBlank()) {
                                                    append(" · ${e.city}")
                                                }
                                                if (m.distanceSincePrevKm != null && m.distanceSincePrevKm > 0.0) {
                                                    append(" · Ran +${formatKm(m.distanceSincePrevKm)} km")
                                                }
                                                if (m.cycleDistanceKm != null && m.cycleDistanceKm > 0.0 && m.calculationMethod == "Reserve-to-Reserve") {
                                                    append(" · Cycle ${formatKm(m.cycleDistanceKm)} km")
                                                }
                                                if (m.costPerKm != null) {
                                                    append(String.format(Locale.US, " · %s%.2f/km", currencySymbol, m.costPerKm))
                                                }
                                            },
                                            color = pal.t2,
                                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                                            lineHeight = LedgeKitTextStyles.Caption5.lineHeight
                                        )
                                        if (m.mileageKmPerL != null && m.cycleDistanceKm != null && m.cycleLiters != null && m.cycleLiters > 0.0) {
                                            Text(
                                                text = String.format(
                                                    Locale.US,
                                                    "%s km ÷ %.2f L = %.1f km/L",
                                                    formatKm(m.cycleDistanceKm),
                                                    m.cycleLiters,
                                                    m.mileageKmPerL
                                                ),
                                                color = pal.t1,
                                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                                lineHeight = LedgeKitTextStyles.Caption5.lineHeight,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        Text(
                                            text = String.format(Locale.US, "%.2f L @ %s%.2f/L", e.liters, currencySymbol, e.pricePerLiter) +
                                                (if (e.estimatedMissedLiters > 0.0) String.format(Locale.US, " (+%.1f L missed)", e.estimatedMissedLiters) else "") +
                                                if (e.note.isNotBlank()) " · ${e.note}" else "",
                                            color = pal.t3,
                                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                                            lineHeight = LedgeKitTextStyles.Caption5.lineHeight,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (m.isMissedFillGap) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = pal.ambBg,
                                                modifier = Modifier
                                                    .padding(top = 3.dp)
                                                    .clickable { adaptingMetric = m }
                                            ) {
                                                Text(
                                                    text = if (m.autoDetectedMissedLiters != null) {
                                                        String.format(
                                                            Locale.US,
                                                            "Missed fill detected (~%.1f L) · Tap to adapt →",
                                                            m.autoDetectedMissedLiters
                                                        )
                                                    } else {
                                                        "Missed previous fill · Tap to add missed fuel →"
                                                    },
                                                    color = pal.amb,
                                                    fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                    Column(
                                        horizontalAlignment = Alignment.End,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = formatINR(e.amountPaid, currencySymbol),
                                            color = pal.t1,
                                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            IconButton(
                                                onClick = { openEdit() },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Edit,
                                                    contentDescription = "Edit",
                                                    tint = pal.t2,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { scope.launch { entries = MileageStore.deleteEntrySuspend(context, e.id); Toast.makeText(context, "Fill-up removed", Toast.LENGTH_SHORT).show() } },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Delete,
                                                    contentDescription = "Delete",
                                                    tint = pal.t3,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // ==================== TAB 2: ISOLATED RESERVE LAB ====================
                val labFallback = if (selectedVehicle.contains("car", ignoreCase = true)) 15.5 else 42.0
                val customRateParsed = labCustomRateInput.toDoubleOrNull()?.takeIf { it > 0.0 }
                val labSummary = remember(selectedVehicle, labEvents, labBaselineMode, customRateParsed, labFallback) {
                    ReserveLabStore.computeSummary(
                        vehicleName = selectedVehicle,
                        allEvents = labEvents,
                        baselineMode = labBaselineMode,
                        customMileageKmPerL = customRateParsed,
                        fallbackMileageKmPerL = labFallback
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
                    autoSyncFuelLog = labAutoSyncFuelLog,
                    existingFuelEntryIds = remember(entries) { entries.map { it.id }.toSet() },
                    onDeleteEvent = { eventId ->
                        labEvents = ReserveLabStore.deleteEvent(context, eventId)
                        Toast.makeText(context, "Reserve Lab event deleted", Toast.LENGTH_SHORT).show()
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
                                String.format(Locale.US, "Odo: %.0f km • ", newEntry.odometerKm)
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
                            Toast.makeText(
                                context,
                                if (newEntry.isReserve) "Synced to Fuel Log (Reserve) & $ledgerTitle" else "Synced to Fuel Log (Top-up) & $ledgerTitle",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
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

    val activeEditPair = editingLabPair
    if (activeEditPair != null) {
        val lastLabOdo = labEvents
            .filter { it.vehicleName.equals(selectedVehicle, ignoreCase = true) }
            .maxOfOrNull { it.odometerKm }
        AddReserveLabEventDialog(
            pal = pal,
            vehicleName = selectedVehicle,
            defaultPricePerLiter = MileageStore.getLastFuelPrice(context),
            lastKnownOdo = lastLabOdo,
            currencySymbol = currencySymbol,
            initialAutoSyncFuelLog = false,
            initialReserveEvent = activeEditPair.first,
            initialFillEvent = activeEditPair.second,
            onDismiss = { editingLabPair = null },
            onSave = { updatedEvents, _ ->
                val removeIds = setOfNotNull(activeEditPair.first?.id, activeEditPair.second?.id)
                labEvents = ReserveLabStore.replaceEvents(context, removeIds, updatedEvents)
                editingLabPair = null
                Toast.makeText(context, "Updated Reserve Lab event", Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showAddLabEventDialog) {
        val lastLabOdo = labEvents
            .filter { it.vehicleName.equals(selectedVehicle, ignoreCase = true) }
            .maxOfOrNull { it.odometerKm }
        AddReserveLabEventDialog(
            pal = pal,
            vehicleName = selectedVehicle,
            defaultPricePerLiter = MileageStore.getLastFuelPrice(context),
            lastKnownOdo = lastLabOdo,
            currencySymbol = currencySymbol,
            initialAutoSyncFuelLog = labAutoSyncFuelLog,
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
                    if (shouldSync) {
                        scope.launch {
                            val newEntry = ReserveLabStore.toFuelFillEntry(newEvent, updatedLab)
                            val cleanCity = newEntry.city
                            val resolvedCatId = resolveFuelCategoryId(categories, cleanCity, defaultFuelCategoryId)
                            val ledgerTitle = if (cleanCity.isNotBlank()) "Petrol - $cleanCity" else "Petrol - ${newEntry.vehicleName}"
                            val odoPrefix = if (newEntry.odometerKm > 0.0) {
                                String.format(Locale.US, "Odo: %.0f km • ", newEntry.odometerKm)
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
                            Toast.makeText(
                                context,
                                if (newEntry.isReserve) "Saved to Lab, Fuel Log (Reserve) & $ledgerTitle" else "Saved to Lab, Fuel Log (Top-up) & $ledgerTitle",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    } else {
                        Toast.makeText(context, "Saved to Reserve Lab only", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    Toast.makeText(context, "Reserve Hit saved (anchors next fill)", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
}

private fun formatKm(km: Double): String = String.format(Locale.US, "%,.0f", km)

private fun formatShortFuelDate(millis: Long): String = SimpleDateFormat("d MMM yyyy", Locale.US).format(Date(millis))
