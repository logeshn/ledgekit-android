package com.ledgekit.app.ui.screens

import androidx.compose.ui.res.stringResource
import com.ledgekit.app.R

import com.ledgekit.app.ui.components.TactileVelocityTokens

import com.ledgekit.app.ui.theme.D3Colors

import com.ledgekit.app.data.Money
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.LedgerQueries
import com.ledgekit.app.data.FuelEntryMetrics
import com.ledgekit.app.data.FuelFillEntry
import com.ledgekit.app.data.MileageStore
import com.ledgekit.app.data.OdometerCandidate
import com.ledgekit.app.data.OdometerScanResult
import com.ledgekit.app.data.OdometerScanner
import com.ledgekit.app.data.SpeedometerMode
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.VehicleProfile
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.components.FeatureWalkthroughDialog
import androidx.compose.animation.animateColorAsState
import com.ledgekit.app.ui.components.d3SpringPress
import com.ledgekit.app.ui.theme.D3SpringPreset
import com.ledgekit.app.ui.theme.D3Springs
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.components.WalkthroughPrefs
import com.ledgekit.app.ui.components.WalkthroughStep
import com.ledgekit.app.ui.components.formatDateWithYear
import com.ledgekit.app.ui.components.formatINR
import java.util.Locale

private enum class OdoScanTarget {
    START_ODO,
    END_ODO,
    LOG_FILL_ODO
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MileageCalculatorScreen(
    wallets: List<WalletEntity>,
    categories: List<CategoryEntity>,
    defaultWalletId: Long?,
    autoOpenOdometerScanner: Boolean = false,
    onBack: () -> Unit,
    onLogFuelExpenseToLedger: (TransactionEntity) -> Unit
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
    LaunchedEffect(Unit) {
        showGuide = !WalkthroughPrefs.hasSeenSuspend(context, "mileage_calculator")
        val loadedProfiles = MileageStore.loadVehicleProfilesSuspend(context)
        val loadedEntries = MileageStore.loadEntriesSuspend(context)
        vehicleProfiles = loadedProfiles
        entries = loadedEntries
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
        val prevHint = when (scanTarget) {
            OdoScanTarget.END_ODO -> startOdoInput.toDoubleOrNull() ?: summary.entriesWithMetrics.firstOrNull()?.entry?.odometerKm
            OdoScanTarget.LOG_FILL_ODO -> summary.entriesWithMetrics.firstOrNull()?.entry?.odometerKm
            else -> summary.entriesWithMetrics.firstOrNull()?.entry?.odometerKm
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

    val cs = LedgeKitDesign.colors
    Scaffold(
        containerColor = cs.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.LocalGasStation,
                            contentDescription = null,
                            tint = LedgeKitDesign.colors.textSuccess,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.screen_mileage_calculator),
                            color = D3Colors.DarkTextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = D3Colors.DarkTextPrimary)
                    }
                },
                actions = {
                    IconButton(onClick = { showGuide = true }) {
                        Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = "Guide", tint = D3Colors.SignalBright)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = D3Colors.DarkBgWindow)
            )
        },
        floatingActionButton = {
            if (activeTab == 1) {
                ExtendedFloatingActionButton(
                    onClick = { showLogFillDialog = true },
                    containerColor = Color(0xFF10B981),
                    contentColor = Color(0xFF052E16)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Log Fill-Up", fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .background(cs.background)
        ) {
            // Top Mode Switcher: Tactile Dark-Ink Segmented Pill Bar
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = cs.surfacePrimary,
                border = BorderStroke(1.dp, cs.borderPrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val activePillBg = if (cs.isDark) Color(0xFF1E3A5F) else Color(0xFFDCEBFF)
                    val activePillText = if (cs.isDark) Color(0xFF93C5FD) else Color(0xFF1D4ED8)
                    listOf(
                        Triple("Quick Calculator", Icons.Default.Calculate, 0),
                        Triple("Fuel Log (${entries.size})", Icons.Default.LocalGasStation, 1)
                    ).forEach { (label, icon, idx) ->
                        val isSel = activeTab == idx
                        val pillBg by animateColorAsState(
                            targetValue = if (isSel) activePillBg else Color.Transparent,
                            animationSpec = D3Springs.spec(D3SpringPreset.FADE),
                            label = "mileageTabBg_$idx"
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = pillBg,
                            modifier = Modifier
                                .weight(1f)
                                .d3SpringPress(pressedScale = 0.96f) { activeTab = idx }
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 9.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (isSel) activePillText else cs.textSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = label,
                                    color = if (isSel) activePillText else cs.textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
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
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Card 1: Instant Mileage Calculator
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = D3Colors.DarkBgCard,
                            border = BorderStroke(0.9.dp, D3Colors.DarkBorderStrong),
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
                                        text = "Mileage & Cost / km",
                                        color = D3Colors.DarkTextPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        FilterChip(
                                            selected = !useOdometerMode,
                                            onClick = { useOdometerMode = false },
                                            label = { Text("Distance", fontSize = 11.sp) }
                                        )
                                        FilterChip(
                                            selected = useOdometerMode,
                                            onClick = { useOdometerMode = true },
                                            label = { Text("Odometer", fontSize = 11.sp) }
                                        )
                                    }
                                }

                                if (!useOdometerMode) {
                                    OutlinedTextField(
                                        value = distanceInput,
                                        onValueChange = { distanceInput = it },
                                        label = { Text("Distance Driven (km)", fontSize = 12.sp) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = startOdoInput,
                                            onValueChange = { startOdoInput = it },
                                            label = { Text("Start Odo (km)", fontSize = 11.sp) },
                                            trailingIcon = {
                                                IconButton(onClick = { requestSpeedometerScan(OdoScanTarget.START_ODO) }) {
                                                    Icon(Icons.Default.PhotoCamera, contentDescription = "Scan Start Odo", tint = LedgeKitDesign.colors.textSuccess, modifier = Modifier.size(18.dp))
                                                }
                                            },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = endOdoInput,
                                            onValueChange = { endOdoInput = it },
                                            label = { Text("End Odo (km)", fontSize = 11.sp) },
                                            trailingIcon = {
                                                IconButton(onClick = { requestSpeedometerScan(OdoScanTarget.END_ODO) }) {
                                                    Icon(Icons.Default.PhotoCamera, contentDescription = "Scan End Odo", tint = LedgeKitDesign.colors.textSuccess, modifier = Modifier.size(18.dp))
                                                }
                                            },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }

                                // Fuel input mode chips
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = fuelInputMode == 0,
                                        onClick = { fuelInputMode = 0 },
                                        label = { Text("By $currencySymbol Paid & Price/L", fontSize = 11.sp) }
                                    )
                                    FilterChip(
                                        selected = fuelInputMode == 1,
                                        onClick = { fuelInputMode = 1 },
                                        label = { Text("By Liters (L)", fontSize = 11.sp) }
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (fuelInputMode == 0) {
                                        OutlinedTextField(
                                            value = amountInput,
                                            onValueChange = { amountInput = it },
                                            label = { Text("Amount Paid ($currencySymbol)", fontSize = 12.sp) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        )
                                    } else {
                                        OutlinedTextField(
                                            value = litersInput,
                                            onValueChange = { litersInput = it },
                                            label = { Text("Fuel Used (L)", fontSize = 12.sp) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    OutlinedTextField(
                                        value = pricePerLiterInput,
                                        onValueChange = { pricePerLiterInput = it },
                                        label = { Text("Price / L ($currencySymbol)", fontSize = 12.sp) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                // Result Highlight Card
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = D3Colors.DarkBgElevated,
                                    border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.55f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("MILEAGE", color = LedgeKitDesign.colors.textSuccess, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = mileageKmPerL?.let { String.format(Locale.US, "%.1f km/L", it) } ?: "— km/L",
                                                color = D3Colors.DarkTextPrimary,
                                                fontSize = 22.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                            if (computedLiters > 0.0) {
                                                Text(
                                                    text = String.format(Locale.US, "%.2f L • %.0f km", computedLiters, computedDistanceKm),
                                                    color = LedgeKitDesign.colors.textSecondary,
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text("COST / KM", color = LedgeKitDesign.colors.textInfo, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = costPerKm?.let { String.format(Locale.US, "%s%.2f/km", currencySymbol, it) } ?: "—",
                                                color = D3Colors.SignalBright,
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                            if (computedSpend > 0.0) {
                                                Text(
                                                    text = "Total ${formatINR(computedSpend, currencySymbol)}",
                                                    color = LedgeKitDesign.colors.textSecondary,
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Card 2: Trip Fuel & Cost Estimator (with Rider Split)
                    item {
                        val tripDist = (tripDistInput.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                        val tripMil = (tripMileageInput.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                        val tripPrice = (tripFuelPriceInput.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                        val neededLiters = if (tripDist > 0.0 && tripMil > 0.0) tripDist / tripMil else 0.0
                        val estCost = neededLiters * tripPrice
                        val perRiderCost = if (ridersCount > 0) estCost / ridersCount else estCost

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = D3Colors.DarkBgCard,
                            border = BorderStroke(0.9.dp, D3Colors.DarkBorderStrong),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.Route, contentDescription = null, tint = D3Colors.SignalBright, modifier = Modifier.size(18.dp))
                                    Text("Trip Fuel & Cost Estimator", color = D3Colors.DarkTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = tripDistInput,
                                        onValueChange = { tripDistInput = it },
                                        label = { Text("Trip (km)", fontSize = 11.sp) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = tripMileageInput,
                                        onValueChange = { tripMileageInput = it },
                                        label = { Text("km/L", fontSize = 11.sp) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(0.9f)
                                    )
                                    OutlinedTextField(
                                        value = tripFuelPriceInput,
                                        onValueChange = { tripFuelPriceInput = it },
                                        label = { Text("$currencySymbol/L", fontSize = 11.sp) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(0.9f)
                                    )
                                }

                                // Split by riders
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Split fuel cost between riders:", color = LedgeKitDesign.colors.textSecondary, fontSize = 12.sp)
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        (1..5).forEach { cnt ->
                                            val isSel = ridersCount == cnt
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (isSel) D3Colors.SignalPrimary else D3Colors.DarkBgElevated,
                                                modifier = Modifier.clickable { ridersCount = cnt }
                                            ) {
                                                Text(
                                                    text = "$cnt",
                                                    color = if (isSel) Color.White else D3Colors.DarkTextPrimary,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = D3Colors.SignalPrimary.copy(alpha = 0.10f),
                                    border = BorderStroke(1.dp, D3Colors.SignalPrimary.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text("ESTIMATED COST", color = LedgeKitDesign.colors.textInfo, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = if (estCost > 0.0) formatINR(estCost, currencySymbol) else "—",
                                                color = D3Colors.DarkTextPrimary,
                                                fontSize = 20.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                            Text(
                                                text = if (neededLiters > 0.0) String.format(Locale.US, "Fuel needed: %.2f L", neededLiters) else "Enter trip distance",
                                                color = LedgeKitDesign.colors.textSecondary,
                                                fontSize = 11.sp
                                            )
                                        }
                                        if (ridersCount > 1 && estCost > 0.0) {
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text("PER PERSON ($ridersCount)", color = LedgeKitDesign.colors.textSuccess, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                                Text(
                                                    text = formatINR(perRiderCost, currencySymbol),
                                                    color = LedgeKitDesign.colors.textSuccess,
                                                    fontSize = 18.sp,
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item { Spacer(Modifier.height(28.dp)) }
                }
            } else {
                // ==================== TAB 1: VEHICLE FUEL LOG & HISTORY ====================
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Vehicle Selector Strip (single-tap to select, double-tap to rename / edit tank)
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                items(vehicles) { v ->
                                    val isSel = selectedVehicle.equals(v, ignoreCase = true)
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isSel) Color(0xFF312E59) else D3Colors.DarkBgCard,
                                        border = BorderStroke(
                                            1.dp,
                                            if (isSel) D3Colors.SignalBright else D3Colors.DarkBorderSubtle
                                        ),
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
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DirectionsCar,
                                                contentDescription = null,
                                                tint = if (isSel) LedgeKitDesign.colors.textInfo else LedgeKitDesign.colors.textSecondary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = v,
                                                color = if (isSel) Color.White else LedgeKitDesign.colors.textPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                                item {
                                    AssistChip(
                                        onClick = { showAddVehicleDialog = true },
                                        leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp)) },
                                        label = { Text("Add Vehicle", fontSize = 12.sp) }
                                    )
                                }
                            }
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "Tank %.1f L (Reserve %.1f L • Usable %.1f L) • Double-tap vehicle name to edit",
                                    selectedProfile.tankCapacityLiters,
                                    selectedProfile.reserveCapacityLiters,
                                    selectedProfile.usableCapacityLiters
                                ),
                                color = Color(0xFF64748B),
                                fontSize = 11.sp,
                                modifier = Modifier
                                    .padding(horizontal = 2.dp)
                                    .combinedClickable(
                                        onClick = {},
                                        onDoubleClick = { showEditVehicleDialog = true }
                                    )
                            )
                        }
                    }

                    // 4-Metric KPI Summary Card
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MileageKpiCard(
                                    label = "Common Avg",
                                    value = summary.averageMileageKmPerL?.let { String.format(Locale.US, "%.1f km/L", it) } ?: "—",
                                    sub = if (summary.missedGapCount > 0) {
                                        "${summary.missedGapCount} missed gap(s) adapted"
                                    } else {
                                        summary.bestMileageKmPerL?.let { String.format(Locale.US, "Best %.1f km/L", it) } ?: "Log 2+ fill-ups"
                                    },
                                    accent = Color(0xFF34D399),
                                    modifier = Modifier.weight(1f)
                                )
                                MileageKpiCard(
                                    label = "Latest Fill",
                                    value = summary.latestMileageKmPerL?.let { String.format(Locale.US, "%.1f km/L", it) } ?: "—",
                                    sub = if (summary.totalDistanceKm > 0.0) String.format(Locale.US, "%.0f km tracked", summary.totalDistanceKm) else "${summary.fillCount} fills",
                                    accent = D3Colors.SignalBright,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MileageKpiCard(
                                    label = "Cost per km",
                                    value = summary.avgCostPerKm?.let { String.format(Locale.US, "%s%.2f/km", currencySymbol, it) } ?: "—",
                                    sub = String.format(Locale.US, "%.1f L total", summary.totalLiters),
                                    accent = TactileVelocityTokens.royalBlueCta,
                                    modifier = Modifier.weight(1f)
                                )
                                MileageKpiCard(
                                    label = "Total Fuel Spend",
                                    value = formatINR(summary.totalSpend, currencySymbol),
                                    sub = "${summary.fillCount} fill-ups",
                                    accent = Color(0xFFF87171),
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
                                        color = LedgeKitDesign.colors.textSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (selectedTripFilter != null) {
                                        Text(
                                            text = "Show All",
                                            color = D3Colors.SignalBright,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.clickable { selectedTripFilter = null }
                                        )
                                    }
                                }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(summary.trips, key = { it.tripName }) { tr ->
                                        val isTripSel = selectedTripFilter.equals(tr.tripName, ignoreCase = true)
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (isTripSel) D3Colors.SignalPrimary.copy(alpha = 0.18f) else D3Colors.DarkBgCard,
                                            border = BorderStroke(if (isTripSel) 1.2.dp else 0.8.dp, if (isTripSel) D3Colors.SignalBright else D3Colors.DarkBorderStrong),
                                            modifier = Modifier
                                                .widthIn(min = 165.dp)
                                                .clickable {
                                                    selectedTripFilter = if (isTripSel) null else tr.tripName
                                                }
                                        ) {
                                            Column(modifier = Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Text(
                                                    text = tr.tripName,
                                                    color = D3Colors.DarkTextPrimary,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = tr.avgMileageKmPerL?.let { String.format(Locale.US, "%.1f km/L", it) } ?: "Baseline fill",
                                                    color = LedgeKitDesign.colors.textSuccess,
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                                Text(
                                                    text = "${tr.fillCount} refill${if (tr.fillCount == 1) "" else "s"} • ${formatINR(tr.totalSpend, currencySymbol)}",
                                                    color = LedgeKitDesign.colors.textSecondary,
                                                    fontSize = 10.sp
                                                )
                                                if (tr.totalDistanceKm > 0.0) {
                                                    Text(
                                                        text = String.format(Locale.US, "%.0f km • %s%.2f/km", tr.totalDistanceKm, currencySymbol, tr.avgCostPerKm ?: 0.0),
                                                        color = Color(0xFF64748B),
                                                        fontSize = 10.sp
                                                    )
                                                }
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
                                color = D3Colors.DarkBgCard,
                                border = BorderStroke(0.8.dp, D3Colors.DarkBorderStrong),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text("No fill-ups logged for $selectedVehicle yet", color = D3Colors.DarkTextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text(
                                        "Tap '+ Log Fill-Up' below whenever you refuel. Log at least 2 odometer readings to track tank-to-tank mileage & cost/km automatically.",
                                        color = LedgeKitDesign.colors.textSecondary,
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp
                                    )
                                }
                            }
                        }
                    } else {
                        items(displayedMetrics, key = { it.entry.id }) { m ->
                            val e = m.entry
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = D3Colors.DarkBgCard,
                                border = BorderStroke(0.7.dp, D3Colors.DarkBorderStrong),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = String.format(Locale.US, "Odo: %.0f km", e.odometerKm),
                                                color = D3Colors.DarkTextPrimary,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (m.mileageKmPerL != null) {
                                                Surface(
                                                    shape = RoundedCornerShape(99.dp),
                                                    color = Color(0xFF10B981).copy(alpha = 0.2f),
                                                    border = BorderStroke(0.7.dp, Color(0xFF34D399).copy(alpha = 0.6f))
                                                ) {
                                                    Text(
                                                        text = String.format(Locale.US, "%.1f km/L", m.mileageKmPerL),
                                                        color = LedgeKitDesign.colors.textSuccess,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            if (e.tripName.isNotBlank()) {
                                                Surface(
                                                    shape = RoundedCornerShape(99.dp),
                                                    color = D3Colors.SignalPrimary.copy(alpha = 0.22f)
                                                ) {
                                                    Text(
                                                        text = e.tripName,
                                                        color = LedgeKitDesign.colors.textInfo,
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            if (m.isAdaptedWithMissedEstimate) {
                                                Surface(
                                                    shape = RoundedCornerShape(99.dp),
                                                    color = TactileVelocityTokens.softIceBlueBg()
                                                ) {
                                                    Text(
                                                        text = "Adapted",
                                                        color = Color(0xFF7DD3FC),
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            if (e.isReserve) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = Color(0xFF10B981).copy(alpha = 0.16f)
                                                ) {
                                                    Text(
                                                        text = if (m.calculationMethod.isNotBlank()) m.calculationMethod else "Reserve",
                                                        color = LedgeKitDesign.colors.textSuccess,
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            } else if (!e.isFullTank) {
                                                Text("Partial", color = Color(0xFFF59E0B), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                        Text(
                                            text = buildString {
                                                append(formatDateWithYear(e.dateMillis))
                                                if (m.distanceSincePrevKm != null) {
                                                    append(String.format(Locale.US, " • +%.0f km", m.distanceSincePrevKm))
                                                }
                                                if (m.costPerKm != null) {
                                                    append(String.format(Locale.US, " • %s%.2f/km", currencySymbol, m.costPerKm))
                                                }
                                            },
                                            color = LedgeKitDesign.colors.textSecondary,
                                            fontSize = 11.sp
                                        )
                                        Text(
                                            text = String.format(Locale.US, "%.2f L @ %s%.2f/L", e.liters, currencySymbol, e.pricePerLiter) +
                                                (if (e.estimatedMissedLiters > 0.0) String.format(Locale.US, " (+%.1f L missed)", e.estimatedMissedLiters) else "") +
                                                if (e.note.isNotBlank()) " • ${e.note}" else "",
                                            color = Color(0xFF64748B),
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (m.isMissedFillGap) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = Color(0xFFF59E0B).copy(alpha = 0.16f),
                                                border = BorderStroke(0.7.dp, Color(0xFFF59E0B).copy(alpha = 0.5f)),
                                                modifier = Modifier
                                                    .padding(top = 3.dp)
                                                    .clickable { adaptingMetric = m }
                                            ) {
                                                Text(
                                                    text = if (m.autoDetectedMissedLiters != null) {
                                                        String.format(
                                                            Locale.US,
                                                            "Missed fill detected (~%.1f L) • Excluded from avg • Tap to adapt →",
                                                            m.autoDetectedMissedLiters
                                                        )
                                                    } else {
                                                        "Missed previous fill • Baseline reset • Tap to add missed fuel →"
                                                    },
                                                    color = Color(0xFFFCD34D),
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = formatINR(e.amountPaid, currencySymbol),
                                            color = LedgeKitDesign.colors.textError,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        IconButton(
                                            onClick = { scope.launch { entries = MileageStore.deleteEntrySuspend(context, e.id) } },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Delete,
                                                contentDescription = "Delete",
                                                tint = Color(0xFF64748B),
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
        }
    }

    // ==================== DIALOGS (EXTRACTED TO MileageCalculatorDialogs.kt) ====================
    if (showLogFillDialog) {
        LogFuelFillDialog(
            context = context,
            selectedVehicle = selectedVehicle,
            selectedProfile = selectedProfile,
            summary = summary,
            selectedTripFilter = selectedTripFilter,
            logFillOdoInput = logFillOdoInput,
            onLogFillOdoChange = { logFillOdoInput = it },
            activeCurrencySymbol = currencySymbol,
            activeWalletId = activeWalletId,
            defaultFuelCategoryId = defaultFuelCategoryId,
            onRequestSpeedometerScan = { requestSpeedometerScan(OdoScanTarget.LOG_FILL_ODO) },
            onSaveEntry = { entry, ledgerTx ->
                scope.launch {
                    entries = MileageStore.addEntrySuspend(context, entry)
                    vehicleProfiles = MileageStore.loadVehicleProfilesSuspend(context)
                }
                if (ledgerTx != null) {
                    onLogFuelExpenseToLedger(ledgerTx)
                }
                logFillOdoInput = ""
                showLogFillDialog = false
                Toast.makeText(context, "Fuel fill-up saved!", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showLogFillDialog = false }
        )
    }

    if (showAddVehicleDialog) {
        AddVehicleDialog(
            newVehicleInput = newVehicleInput,
            onNewVehicleInputChange = { newVehicleInput = it },
            onAdd = { profile ->
                scope.launch {
                    vehicleProfiles = MileageStore.addVehicleProfileSuspend(context, profile)
                }
                selectedVehicle = profile.name
                newVehicleInput = ""
                showAddVehicleDialog = false
            },
            onDismiss = { showAddVehicleDialog = false }
        )
    }

    if (showEditVehicleDialog) {
        EditVehicleDialog(
            context = context,
            selectedProfile = selectedProfile,
            canDelete = vehicleProfiles.size > 1,
            onSave = { oldVehicleName, updatedProfile ->
                scope.launch {
                    val (updatedProfiles, updatedEntries) = MileageStore.updateVehicleProfileSuspend(
                        context = context,
                        oldName = oldVehicleName,
                        updatedProfile = updatedProfile
                    )
                    vehicleProfiles = updatedProfiles
                    entries = updatedEntries
                    selectedVehicle = updatedProfile.name
                    Toast.makeText(context, "Updated ${updatedProfile.name}!", Toast.LENGTH_SHORT).show()
                }
                showEditVehicleDialog = false
            },
            onDelete = { toDelete ->
                scope.launch {
                    val updated = MileageStore.deleteVehicleProfileSuspend(context, toDelete)
                    vehicleProfiles = updated
                    entries = MileageStore.loadEntriesSuspend(context)
                    selectedVehicle = updated.first().name
                    Toast.makeText(context, "Vehicle removed", Toast.LENGTH_SHORT).show()
                }
                showEditVehicleDialog = false
            },
            onDismiss = { showEditVehicleDialog = false }
        )
    }

    if (showGuide) {
        MileageWalkthroughDialog(
            onDismiss = {
                scope.launch { WalkthroughPrefs.markSeenSuspend(context, "mileage_calculator") }
                showGuide = false
            }
        )
    }

    if (showScanSourceDialog) {
        OdometerScanSourceDialog(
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
            onDismiss = { showScanSourceDialog = false }
        )
    }

    if (isScanningOdo) {
        OdometerScanningDialog()
    }

    scanResult?.let { result ->
        OdometerScanResultDialog(
            result = result,
            onDismiss = { scanResult = null },
            onPickKm = { chosenKm ->
                when (scanTarget) {
                    OdoScanTarget.START_ODO -> startOdoInput = chosenKm.toString()
                    OdoScanTarget.END_ODO -> endOdoInput = chosenKm.toString()
                    OdoScanTarget.LOG_FILL_ODO -> logFillOdoInput = chosenKm.toString()
                    null -> Unit
                }
                scanResult = null
                Toast.makeText(context, "Odometer set to $chosenKm km", Toast.LENGTH_SHORT).show()
            }
        )
    }

    adaptingMetric?.let { m ->
        AdaptMissedFillDialog(
            context = context,
            metric = m,
            currencySymbol = currencySymbol,
            onAdapt = { updatedEntry ->
                scope.launch {
                    entries = MileageStore.updateEntrySuspend(context, updatedEntry)
                }
                adaptingMetric = null
                Toast.makeText(context, "Adapted fill-up with missed fuel!", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { adaptingMetric = null }
        )
    }
}
