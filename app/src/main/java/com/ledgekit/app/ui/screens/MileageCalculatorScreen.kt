package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.theme.D3Colors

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
    var showGuide by remember { mutableStateOf(!WalkthroughPrefs.hasSeen(context, "mileage_calculator")) }
    var entries by remember { mutableStateOf<List<FuelFillEntry>>(emptyList()) }
    LaunchedEffect(Unit) {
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

    Scaffold(
        containerColor = D3Colors.DarkBgApp,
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
                            tint = Color(0xFF34D399),
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Mileage Calculator",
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
                .background(D3Colors.DarkBgApp)
        ) {
            // Top Mode Switcher: Quick Calculator | Fuel Log & History
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF10131C))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    Triple("Quick Calculator", Icons.Default.Calculate, 0),
                    Triple("Fuel Log (${entries.size})", Icons.Default.LocalGasStation, 1)
                ).forEach { (label, icon, idx) ->
                    val isSel = activeTab == idx
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSel) D3Colors.SignalPrimary else Color(0xFF181D2B),
                        border = BorderStroke(1.dp, if (isSel) D3Colors.SignalBright else Color(0xFF262D40)),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { activeTab = idx }
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 9.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (isSel) Color.White else Color(0xFF94A3B8),
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = label,
                                color = if (isSel) Color.White else Color(0xFF94A3B8),
                                fontSize = 12.sp,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                            )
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
                                                    Icon(Icons.Default.PhotoCamera, contentDescription = "Scan Start Odo", tint = Color(0xFF34D399), modifier = Modifier.size(18.dp))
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
                                                    Icon(Icons.Default.PhotoCamera, contentDescription = "Scan End Odo", tint = Color(0xFF34D399), modifier = Modifier.size(18.dp))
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
                                        label = { Text("By ₹ Paid & Price/L", fontSize = 11.sp) }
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
                                            label = { Text("Amount Paid (₹)", fontSize = 12.sp) },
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
                                        label = { Text("Price / L (₹)", fontSize = 12.sp) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                // Result Highlight Card
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color(0xFF0E1B1A),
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
                                            Text("MILEAGE", color = Color(0xFF6EE7B7), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = mileageKmPerL?.let { String.format(Locale.US, "%.1f km/L", it) } ?: "— km/L",
                                                color = D3Colors.DarkTextPrimary,
                                                fontSize = 22.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                            if (computedLiters > 0.0) {
                                                Text(
                                                    text = String.format(Locale.US, "%.2f L • %.0f km", computedLiters, computedDistanceKm),
                                                    color = Color(0xFF94A3B8),
                                                    fontSize = 11.sp
                                                )
                                            }
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text("COST / KM", color = Color(0xFFA5B4FC), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = costPerKm?.let { String.format(Locale.US, "₹%.2f/km", it) } ?: "—",
                                                color = D3Colors.SignalBright,
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                            if (computedSpend > 0.0) {
                                                Text(
                                                    text = "Total ${formatINR(computedSpend, currencySymbol)}",
                                                    color = Color(0xFF94A3B8),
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
                                        label = { Text("₹/L", fontSize = 11.sp) },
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
                                    Text("Split fuel cost between riders:", color = Color(0xFF94A3B8), fontSize = 12.sp)
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        (1..5).forEach { cnt ->
                                            val isSel = ridersCount == cnt
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (isSel) D3Colors.SignalPrimary else Color(0xFF1E2436),
                                                modifier = Modifier.clickable { ridersCount = cnt }
                                            ) {
                                                Text(
                                                    text = "$cnt",
                                                    color = Color.White,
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
                                    color = Color(0xFF1A1E30),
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
                                            Text("ESTIMATED COST", color = Color(0xFFA5B4FC), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                            Text(
                                                text = if (estCost > 0.0) formatINR(estCost, currencySymbol) else "—",
                                                color = D3Colors.DarkTextPrimary,
                                                fontSize = 20.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                            Text(
                                                text = if (neededLiters > 0.0) String.format(Locale.US, "Fuel needed: %.2f L", neededLiters) else "Enter trip distance",
                                                color = Color(0xFF94A3B8),
                                                fontSize = 11.sp
                                            )
                                        }
                                        if (ridersCount > 1 && estCost > 0.0) {
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text("PER PERSON ($ridersCount)", color = Color(0xFF6EE7B7), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                                Text(
                                                    text = formatINR(perRiderCost, currencySymbol),
                                                    color = Color(0xFF34D399),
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
                                            if (isSel) D3Colors.SignalBright else Color(0xFF2B344D)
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
                                                tint = if (isSel) Color(0xFFC7D2FE) else Color(0xFF94A3B8),
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = v,
                                                color = if (isSel) Color.White else Color(0xFFCBD5E1),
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
                                    value = summary.avgCostPerKm?.let { String.format(Locale.US, "₹%.2f/km", it) } ?: "—",
                                    sub = String.format(Locale.US, "%.1f L total", summary.totalLiters),
                                    accent = Color(0xFF38BDF8),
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
                                        color = Color(0xFF94A3B8),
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
                                            color = if (isTripSel) Color(0xFF1E223B) else D3Colors.DarkBgCard,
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
                                                    color = Color(0xFF34D399),
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.ExtraBold
                                                )
                                                Text(
                                                    text = "${tr.fillCount} refill${if (tr.fillCount == 1) "" else "s"} • ${formatINR(tr.totalSpend, currencySymbol)}",
                                                    color = Color(0xFF94A3B8),
                                                    fontSize = 10.sp
                                                )
                                                if (tr.totalDistanceKm > 0.0) {
                                                    Text(
                                                        text = String.format(Locale.US, "%.0f km • ₹%.2f/km", tr.totalDistanceKm, tr.avgCostPerKm ?: 0.0),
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
                                        color = Color(0xFF94A3B8),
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
                                                        color = Color(0xFF6EE7B7),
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
                                                        color = Color(0xFFA5B4FC),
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
                                                    color = Color(0xFF0EA5E9).copy(alpha = 0.22f)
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
                                                        color = Color(0xFF34D399),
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
                                                    append(String.format(Locale.US, " • ₹%.2f/km", m.costPerKm))
                                                }
                                            },
                                            color = Color(0xFF94A3B8),
                                            fontSize = 11.sp
                                        )
                                        Text(
                                            text = String.format(Locale.US, "%.2f L @ ₹%.2f/L", e.liters, e.pricePerLiter) +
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
                                            color = Color(0xFFF87171),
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

    // ==================== ADD FUEL FILL-UP DIALOG ====================
    if (showLogFillDialog) {
        val lastOdo = summary.entriesWithMetrics.firstOrNull()?.entry?.odometerKm
        var amtStr by remember { mutableStateOf("") }
        var priceStr by remember { mutableStateOf(String.format(Locale.US, "%.2f", MileageStore.getLastFuelPrice(context))) }
        var tripStr by remember { mutableStateOf(selectedTripFilter.orEmpty()) }
        var noteStr by remember { mutableStateOf("") }
        var isReserveFill by remember { mutableStateOf(true) }
        var fullTank by remember { mutableStateOf(false) }
        var missedPrevFill by remember { mutableStateOf(false) }
        var missedAmtStr by remember { mutableStateOf("") }
        var alsoAddToLedger by remember { mutableStateOf(true) }

        val amtVal = amtStr.toDoubleOrNull() ?: 0.0
        val priceVal = priceStr.toDoubleOrNull() ?: 0.0
        val autoLiters = if (amtVal > 0.0 && priceVal > 0.0) amtVal / priceVal else 0.0
        val refMileage = summary.averageMileageKmPerL ?: 45.0

        AlertDialog(
            onDismissRequest = { showLogFillDialog = false },
            title = { Text("Log Fill-Up ($selectedVehicle)", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (lastOdo != null) {
                        Text(
                            text = String.format(Locale.US, "Previous odometer: %.0f km", lastOdo),
                            fontSize = 11.sp,
                            color = Color(0xFF94A3B8)
                        )
                    }
                    FilledTonalButton(
                        onClick = { requestSpeedometerScan(OdoScanTarget.LOG_FILL_ODO) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = Color(0xFF34D399), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Scan Speedometer Photo", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedTextField(
                        value = logFillOdoInput,
                        onValueChange = { logFillOdoInput = it },
                        label = { Text("Current Odometer (km)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = amtStr,
                            onValueChange = { amtStr = it },
                            label = { Text("Amount (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = priceStr,
                            onValueChange = { priceStr = it },
                            label = { Text("Price/L (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Reserve Checkbox (Best for regular two-wheeler tracking!)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable {
                            isReserveFill = !isReserveFill
                            if (isReserveFill) fullTank = false
                        }
                    ) {
                        Checkbox(
                            checked = isReserveFill,
                            onCheckedChange = {
                                isReserveFill = it
                                if (it) fullTank = false
                            }
                        )
                        Column {
                            Text("Vehicle hit Reserve? (Reserve-to-Reserve)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                String.format(Locale.US, "Tank %.1f L • Reserve %.1f L • Usable %.1f L", selectedProfile.tankCapacityLiters, selectedProfile.reserveCapacityLiters, selectedProfile.usableCapacityLiters),
                                fontSize = 10.sp,
                                color = Color(0xFF94A3B8)
                            )
                        }
                    }

                    if (isReserveFill && priceVal > 0.0 && selectedProfile.usableCapacityLiters > 0.0) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AssistChip(
                                onClick = {
                                    val fullAmt = selectedProfile.usableCapacityLiters * priceVal
                                    amtStr = String.format(Locale.US, "%.0f", fullAmt)
                                    fullTank = true
                                },
                                label = {
                                    Text(
                                        String.format(Locale.US, "Fill to Full (%.1f L)", selectedProfile.usableCapacityLiters),
                                        fontSize = 11.sp
                                    )
                                }
                            )
                            AssistChip(
                                onClick = { amtStr = "500" },
                                label = { Text("₹500", fontSize = 11.sp) }
                            )
                            AssistChip(
                                onClick = { amtStr = "300" },
                                label = { Text("₹300", fontSize = 11.sp) }
                            )
                        }
                    }

                    if (autoLiters > 0.0) {
                        val tankAfterL = if (isReserveFill) {
                            (selectedProfile.reserveCapacityLiters + autoLiters).coerceAtMost(selectedProfile.tankCapacityLiters)
                        } else {
                            autoLiters.coerceAtMost(selectedProfile.tankCapacityLiters)
                        }
                        val fillPct = ((tankAfterL / selectedProfile.tankCapacityLiters.coerceAtLeast(1.0)) * 100.0).toInt().coerceIn(0, 100)
                        val estRangeToReserve = autoLiters * refMileage
                        val estReserveBackup = selectedProfile.reserveCapacityLiters * refMileage

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF102420),
                            border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = String.format(Locale.US, "Added: %.2f L  •  Tank now ~%.2f / %.1f L (%d%%)", autoLiters, tankAfterL, selectedProfile.tankCapacityLiters, fillPct),
                                    color = Color(0xFF34D399),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (isReserveFill) {
                                    Text(
                                        text = String.format(Locale.US, "Est. ~%.0f km until next reserve (+%.0f km reserve backup)", estRangeToReserve, estReserveBackup),
                                        color = Color(0xFFA7F3D0),
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = tripStr,
                        onValueChange = { tripStr = it },
                        label = { Text("Trip Name (optional, e.g. Chennai Trip)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    val tripSuggestions = (listOf("Daily Commute") + summary.trips.map { it.tripName }).distinct().take(4)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(tripSuggestions) { sug ->
                            FilterChip(
                                selected = tripStr.equals(sug, ignoreCase = true),
                                onClick = { tripStr = if (tripStr.equals(sug, ignoreCase = true)) "" else sug },
                                label = { Text(sug, fontSize = 10.sp) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = noteStr,
                        onValueChange = { noteStr = it },
                        label = { Text("Station / Note (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { missedPrevFill = !missedPrevFill }
                    ) {
                        Checkbox(checked = missedPrevFill, onCheckedChange = { missedPrevFill = it })
                        Text("Missed logging a previous fill-up?", fontSize = 12.sp)
                    }
                    if (missedPrevFill) {
                        OutlinedTextField(
                            value = missedAmtStr,
                            onValueChange = { missedAmtStr = it },
                            label = { Text("Approx. missed fuel ₹ (leave blank to reset)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { fullTank = !fullTank }
                    ) {
                        Checkbox(checked = fullTank, onCheckedChange = { fullTank = it })
                        Text("Full tank (auto-cutoff tank-to-tank mileage)", fontSize = 12.sp)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { alsoAddToLedger = !alsoAddToLedger }
                    ) {
                        Checkbox(checked = alsoAddToLedger, onCheckedChange = { alsoAddToLedger = it })
                        Text("Also log as Petrol expense in Ledger", fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val odo = logFillOdoInput.toDoubleOrNull() ?: 0.0
                        if (odo <= 0.0 || amtVal <= 0.0 || priceVal <= 0.0) {
                            Toast.makeText(context, "Enter valid odometer, amount & fuel price", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val now = System.currentTimeMillis()
                        val missedSpendVal = if (missedPrevFill) (missedAmtStr.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0) else 0.0
                        val missedLitersVal = if (missedSpendVal > 0.0 && priceVal > 0.0) missedSpendVal / priceVal else 0.0
                        val entry = FuelFillEntry(
                            vehicleName = selectedVehicle,
                            dateMillis = now,
                            odometerKm = odo,
                            liters = autoLiters,
                            amountPaid = amtVal,
                            pricePerLiter = priceVal,
                            isFullTank = fullTank,
                            isReserve = isReserveFill,
                            note = noteStr.trim(),
                            tripName = tripStr.trim(),
                            missedPreviousFill = missedPrevFill,
                            estimatedMissedLiters = missedLitersVal,
                            estimatedMissedSpend = missedSpendVal
                        )
                        scope.launch { entries = MileageStore.addEntrySuspend(context, entry); vehicleProfiles = MileageStore.loadVehicleProfilesSuspend(context) }
                        if (alsoAddToLedger) {
                            onLogFuelExpenseToLedger(
                                TransactionEntity(
                                    walletId = activeWalletId,
                                    categoryId = defaultFuelCategoryId,
                                    title = "Petrol - $selectedVehicle",
                                    note = String.format(Locale.US, "Odo: %.0f km • %.2f L @ ₹%.2f/L", odo, autoLiters, priceVal) +
                                        (if (isReserveFill) " • Reserve" else "") +
                                        if (noteStr.isNotBlank()) " • ${noteStr.trim()}" else "",
                                    amount = amtVal,
                                    type = TxType.EXPENSE,
                                    dateMillis = now,
                                    isPaid = true
                                )
                            )
                        }
                        logFillOdoInput = ""
                        showLogFillDialog = false
                        Toast.makeText(context, "Fuel fill-up saved!", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogFillDialog = false }) { Text("Cancel") }
            }
        )
    }

    // ==================== ADD VEHICLE DIALOG ====================
    if (showAddVehicleDialog) {
        var tankCapStr by remember { mutableStateOf("12") }
        var reserveCapStr by remember { mutableStateOf("2") }
        AlertDialog(
            onDismissRequest = { showAddVehicleDialog = false },
            title = { Text("Add Vehicle", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newVehicleInput,
                        onValueChange = { newVehicleInput = it },
                        label = { Text("Vehicle name (e.g., Sport Bike, Jupiter)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = tankCapStr,
                            onValueChange = { tankCapStr = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("Tank (Liters)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = reserveCapStr,
                            onValueChange = { reserveCapStr = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("Reserve (L)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val name = newVehicleInput.trim()
                        if (name.isNotBlank()) {
                            val tank = (tankCapStr.toDoubleOrNull() ?: 12.0).coerceAtLeast(1.0)
                            val reserve = (reserveCapStr.toDoubleOrNull() ?: 2.0).coerceAtLeast(0.0)
                            scope.launch {
                                vehicleProfiles = MileageStore.addVehicleProfileSuspend(
                                    context,
                                    VehicleProfile(name = name, tankCapacityLiters = tank, reserveCapacityLiters = reserve)
                                )
                            }
                            selectedVehicle = name
                            newVehicleInput = ""
                            showAddVehicleDialog = false
                        }
                    }
                ) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showAddVehicleDialog = false }) { Text("Cancel") }
            }
        )
    }

    // ==================== EDIT / RENAME VEHICLE DIALOG ====================
    if (showEditVehicleDialog) {
        var editName by remember(selectedProfile) { mutableStateOf(selectedProfile.name) }
        var editTank by remember(selectedProfile) { mutableStateOf(String.format(Locale.US, "%.1f", selectedProfile.tankCapacityLiters)) }
        var editReserve by remember(selectedProfile) { mutableStateOf(String.format(Locale.US, "%.1f", selectedProfile.reserveCapacityLiters)) }
        AlertDialog(
            onDismissRequest = { showEditVehicleDialog = false },
            title = { Text("Edit Vehicle & Tank", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Renaming updates all past fuel logs for this vehicle automatically.",
                        fontSize = 11.sp,
                        color = Color(0xFF94A3B8)
                    )
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text("Vehicle Name (e.g., Sport Bike, Jupiter)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = editTank,
                            onValueChange = { editTank = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("Tank Capacity (L)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = editReserve,
                            onValueChange = { editReserve = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("Reserve (L)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleanName = editName.trim()
                        if (cleanName.isBlank()) {
                            Toast.makeText(context, "Enter a vehicle name", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val tank = (editTank.toDoubleOrNull() ?: selectedProfile.tankCapacityLiters).coerceAtLeast(1.0)
                        val reserve = (editReserve.toDoubleOrNull() ?: selectedProfile.reserveCapacityLiters).coerceAtLeast(0.0)
                        val oldVehicleName = selectedProfile.name
                        scope.launch {
                            val (updatedProfiles, updatedEntries) = MileageStore.updateVehicleProfileSuspend(
                                context = context,
                                oldName = oldVehicleName,
                                updatedProfile = VehicleProfile(cleanName, tank, reserve)
                            )
                            vehicleProfiles = updatedProfiles
                            entries = updatedEntries
                            selectedVehicle = cleanName
                            Toast.makeText(context, "Updated $cleanName!", Toast.LENGTH_SHORT).show()
                        }
                        showEditVehicleDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (vehicleProfiles.size > 1) {
                        TextButton(
                            onClick = {
                                val toDelete = selectedProfile.name
                                scope.launch {
                                    val updated = MileageStore.deleteVehicleProfileSuspend(context, toDelete)
                                    vehicleProfiles = updated
                                    entries = MileageStore.loadEntriesSuspend(context)
                                    selectedVehicle = updated.first().name
                                    Toast.makeText(context, "Vehicle removed", Toast.LENGTH_SHORT).show()
                                }
                                showEditVehicleDialog = false
                            }
                        ) {
                            Text("Delete", color = Color(0xFFFB7185))
                        }
                    }
                    TextButton(onClick = { showEditVehicleDialog = false }) { Text("Cancel") }
                }
            }
        )
    }

    // ==================== MILEAGE CALCULATOR WALKTHROUGH GUIDE ====================
    if (showGuide) {
        FeatureWalkthroughDialog(
            screenTitle = "Mileage & Fuel Log",
            screenPurpose = "Tracks real-world mileage (km/L) and fuel cost/km for all your bikes and cars—supporting Reserve-to-Reserve fills, speedometer photo scanning, multi-trip grouping, and missed-fill recovery.",
            steps = listOf(
                WalkthroughStep(
                    title = "Quick Calculator vs. Fuel Log",
                    badge = "Tabs",
                    whyItExists = "Quick Calculator computes one-off mileage or trip fuel budgets instantly; Fuel Log tracks your ongoing fill-up history over time.",
                    howToUse = "Switch between the two top tabs anytime—use Fuel Log for regular daily/trip tracking.",
                    icon = Icons.Default.Calculate,
                    accent = D3Colors.SignalBright
                ),
                WalkthroughStep(
                    title = "Vehicle Selector, Rename & Tank Capacity",
                    badge = "Vehicles",
                    whyItExists = "Lets you track multiple vehicles separately (e.g., Sport Bike, TVS Jupiter, Car) with each vehicle's exact tank and reserve capacity.",
                    howToUse = "Tap 'Rename / Tank' to rename default vehicles and set Tank Capacity (e.g., 12 L) & Reserve Capacity (e.g., 2 L). All past logs migrate automatically.",
                    icon = Icons.Default.Edit,
                    accent = Color(0xFF38BDF8)
                ),
                WalkthroughStep(
                    title = "Reserve-to-Reserve Fuel Tracking",
                    badge = "Bike Method",
                    whyItExists = "Most riders don't fill full tank every time—they put ₹500 when hitting Reserve and ride until the next Reserve hit.",
                    howToUse = "Keep 'Vehicle hit Reserve?' checked when logging at reserve. LedgeKit auto-calculates liters, tank level %, estimated range, and uses the previous fill's fuel on your next reserve hit for exact km/L.",
                    icon = Icons.Default.LocalGasStation,
                    accent = Color(0xFF34D399)
                ),
                WalkthroughStep(
                    title = "Scan Speedometer Photo",
                    badge = "OCR Scan",
                    whyItExists = "Reads your odometer automatically from a camera photo or gallery image on both analog and digital meters.",
                    howToUse = "Tap 'Scan Speedometer Photo' in Quick Calculator or Log Fill-Up. It automatically strips the white/red 1/10th km last digit on analog meters.",
                    icon = Icons.Default.PhotoCamera,
                    accent = Color(0xFF10B981)
                ),
                WalkthroughStep(
                    title = "Multi-Trip Refills & Common Avg",
                    badge = "Trips",
                    whyItExists = "Groups multiple refills from the same trip (e.g., Ooty Trip, Daily Commute) while keeping your vehicle's overall Common Avg accurate.",
                    howToUse = "Add a Trip Name when logging a fill-up, then tap any trip card in the horizontal strip to filter its individual fills.",
                    icon = Icons.Default.Route,
                    accent = Color(0xFFFBBF24)
                ),
                WalkthroughStep(
                    title = "Smart Missed-Fill Adaptation",
                    badge = "Self-Healing",
                    whyItExists = "If you forget to log a petrol refill once, your next entry won't ruin your Common Avg with a fake spike.",
                    howToUse = "Either check 'Missed logging a previous fill-up?' with an approx. ₹ estimate, or tap the amber 'Missed Fill Detected' banner on any flagged fill-up to adapt it in 1 tap.",
                    icon = Icons.Default.AutoFixHigh,
                    accent = Color(0xFFF59E0B)
                )
            ),
            onDismiss = {
                WalkthroughPrefs.markSeen(context, "mileage_calculator")
                showGuide = false
            }
        )
    }

    // ==================== SCAN SOURCE CHOOSER (CAMERA / GALLERY) ====================
    if (showScanSourceDialog) {
        AlertDialog(
            onDismissRequest = { showScanSourceDialog = false },
            title = { Text("Scan Speedometer", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Works on analog drum meters (auto-ignores 1/10th km last digit) and digital LCD/TFT odometers.",
                        fontSize = 12.sp,
                        color = Color(0xFF94A3B8)
                    )
                    Button(
                        onClick = {
                            showScanSourceDialog = false
                            val uri = OdometerScanner.createTempCaptureUri(context)
                            pendingCaptureUri = uri
                            cameraLauncher.launch(uri)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = Color(0xFF052E16), modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Take Photo with Camera", color = Color(0xFF052E16), fontWeight = FontWeight.ExtraBold)
                    }
                    FilledTonalButton(
                        onClick = {
                            showScanSourceDialog = false
                            galleryLauncher.launch("image/*")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Pick from Gallery", fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showScanSourceDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (isScanningOdo) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Reading Speedometer...") },
            text = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                    Text("Detecting km reading on-device...", fontSize = 13.sp)
                }
            },
            confirmButton = {}
        )
    }

    // ==================== INTERACTIVE SCAN RESULT PICKER ====================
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

    // ==================== ADAPT MISSED FILL-UP DIALOG ====================
    adaptingMetric?.let { m ->
        val e = m.entry
        val suggestedLiters = m.autoDetectedMissedLiters ?: 0.0
        val suggestedRupees = if (suggestedLiters > 0.0 && e.pricePerLiter > 0.0) suggestedLiters * e.pricePerLiter else 0.0
        var estSpendInput by remember(m) {
            mutableStateOf(if (suggestedRupees > 0.0) String.format(Locale.US, "%.0f", suggestedRupees) else "")
        }

        AlertDialog(
            onDismissRequest = { adaptingMetric = null },
            title = { Text("Adapt Missed Fill-Up", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (m.autoDetectedMissedLiters != null) {
                            String.format(
                                Locale.US,
                                "This fill covered %.0f km with %.2f L (%.1f km/L raw). Based on your average, roughly %.1f L (≈ %s) was missed in between.",
                                m.distanceSincePrevKm ?: 0.0,
                                e.liters,
                                m.rawUnadjustedMileage ?: 0.0,
                                m.autoDetectedMissedLiters,
                                formatINR(suggestedRupees, currencySymbol)
                            )
                        } else {
                            "Enter the approximate $currencySymbol spent on the missed fill-up so LedgeKit can adapt this segment's mileage & spend."
                        },
                        fontSize = 12.sp,
                        color = Color(0xFF94A3B8)
                    )
                    OutlinedTextField(
                        value = estSpendInput,
                        onValueChange = { estSpendInput = it },
                        label = { Text("Approx. Missed Fuel Spend ($currencySymbol)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val sp = (estSpendInput.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                        val price = if (e.pricePerLiter > 0.0) e.pricePerLiter else MileageStore.getLastFuelPrice(context)
                        val lit = if (sp > 0.0 && price > 0.0) sp / price else 0.0
                        scope.launch {
                            entries = MileageStore.updateEntrySuspend(
                                context,
                                e.copy(
                                    missedPreviousFill = true,
                                    estimatedMissedSpend = sp,
                                    estimatedMissedLiters = lit
                                )
                            )
                        }
                        adaptingMetric = null
                        Toast.makeText(context, "Adapted fill-up with missed fuel!", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                ) {
                    Text("Adapt & Recalculate", color = Color(0xFF052E16), fontWeight = FontWeight.ExtraBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { adaptingMetric = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun OdometerScanResultDialog(
    result: OdometerScanResult,
    onDismiss: () -> Unit,
    onPickKm: (Long) -> Unit
) {
    var selectedIdx by remember(result) { mutableIntStateOf(0) }
    var meterMode by remember(result) {
        mutableStateOf(
            if (result.detectedAnalogDial) SpeedometerMode.ANALOG else SpeedometerMode.AUTO
        )
    }
    var manualDropOverride by remember(result, selectedIdx, meterMode) { mutableStateOf<Boolean?>(null) }

    val activeCandidate: OdometerCandidate = result.candidates[selectedIdx.coerceIn(0, result.candidates.lastIndex)]
    val effectiveDrop = manualDropOverride ?: when (meterMode) {
        SpeedometerMode.AUTO -> activeCandidate.defaultDropLastDigit
        SpeedometerMode.ANALOG -> !activeCandidate.hadDecimalTenth && activeCandidate.droppedLastDigitKm != null
        SpeedometerMode.DIGITAL -> false
    }
    val resolvedKm = activeCandidate.resolvedKm(meterMode, manualDropOverride)
    var editableKmText by remember(result, selectedIdx, meterMode, manualDropOverride) {
        mutableStateOf(resolvedKm.toString())
    }
    val parsedKm = editableKmText.trim().toLongOrNull()?.takeIf { it > 0L }
    val isManuallyEdited = parsedKm != null && parsedKm != resolvedKm

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Picked Odometer Reading", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                Text(
                    text = if (result.detectedAnalogDial) "Analog speedometer dial detected" else "Digital / cluster meter detected",
                    fontSize = 11.sp,
                    color = Color(0xFF94A3B8)
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Big Detected KM preview card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF0E1B1A),
                    border = BorderStroke(1.2.dp, Color(0xFF10B981)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "${activeCandidate.label.uppercase(Locale.US)} READING",
                            color = Color(0xFF6EE7B7),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${parsedKm ?: resolvedKm} km",
                            color = D3Colors.DarkTextPrimary,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = if (isManuallyEdited) {
                                "Edited from scanned ${activeCandidate.rawToken}"
                            } else if (effectiveDrop && activeCandidate.droppedLastDigitKm != null) {
                                "Raw ${activeCandidate.rawToken} → ignored last 1/10th digit"
                            } else if (activeCandidate.hadDecimalTenth) {
                                "Raw ${activeCandidate.rawToken} → stripped decimal tenth"
                            } else {
                                "Raw ${activeCandidate.rawToken} (full km)"
                            },
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp
                        )
                    }
                }

                // Direct manual edit field so misread digits can be corrected in place
                OutlinedTextField(
                    value = editableKmText,
                    onValueChange = { raw ->
                        val digitsOnly = raw.filter { it.isDigit() }.take(7)
                        editableKmText = digitsOnly
                    },
                    label = { Text("Edit scanned reading (km)") },
                    suffix = { Text("km", color = Color(0xFF94A3B8), fontSize = 12.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Meter Type Presets: Auto | Analog (Drop Last) | Digital (Full km)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(SpeedometerMode.entries) { mode ->
                        FilterChip(
                            selected = meterMode == mode,
                            onClick = {
                                meterMode = mode
                                manualDropOverride = null
                            },
                            label = { Text(mode.label, fontSize = 11.sp) }
                        )
                    }
                }

                // Explicit toggle for ignoring last digit (1/10th km wheel)
                if (activeCandidate.droppedLastDigitKm != null && !activeCandidate.hadDecimalTenth) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { manualDropOverride = !effectiveDrop },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Ignore last digit (1/10th km)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Turn ON for analog white/red tenth digit (${activeCandidate.fullKm} → ${activeCandidate.droppedLastDigitKm} km)",
                                fontSize = 10.sp,
                                color = Color(0xFF94A3B8)
                            )
                        }
                        Switch(
                            checked = effectiveDrop,
                            onCheckedChange = { manualDropOverride = it }
                        )
                    }
                }

                // Other detected numbers from the photo
                if (result.candidates.size > 1) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Other numbers found in photo:", fontSize = 11.sp, color = Color(0xFF94A3B8))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(result.candidates.indices.toList()) { idx ->
                                val c = result.candidates[idx]
                                val preview = c.resolvedKm(meterMode, null)
                                FilterChip(
                                    selected = selectedIdx == idx,
                                    onClick = {
                                        selectedIdx = idx
                                        manualDropOverride = null
                                    },
                                    label = { Text("${c.label}: $preview km", fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { parsedKm?.let { onPickKm(it) } },
                enabled = parsedKm != null,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
            ) {
                Text(
                    text = if (parsedKm != null) "Use $parsedKm km" else "Enter valid km",
                    color = Color(0xFF052E16),
                    fontWeight = FontWeight.ExtraBold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun MileageKpiCard(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = D3Colors.DarkBgCard,
        border = BorderStroke(0.8.dp, D3Colors.DarkBorderStrong),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, color = Color(0xFF94A3B8), fontSize = 11.sp)
            Text(value, color = accent, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = Color(0xFF64748B), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
