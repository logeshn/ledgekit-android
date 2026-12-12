package com.ledgekit.app.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.Route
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
import com.ledgekit.app.data.FuelFillEntry
import com.ledgekit.app.data.MileageStore
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.components.formatDateWithYear
import com.ledgekit.app.ui.components.formatINR
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MileageCalculatorScreen(
    wallets: List<WalletEntity>,
    categories: List<CategoryEntity>,
    defaultWalletId: Long?,
    onBack: () -> Unit,
    onLogFuelExpenseToLedger: (TransactionEntity) -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var activeTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Calculator, 1 = Fuel Log

    // Stored fuel logs & vehicles
    var vehicles by remember { mutableStateOf(MileageStore.loadVehicles(context)) }
    var selectedVehicle by rememberSaveable { mutableStateOf(vehicles.firstOrNull() ?: "My Bike") }
    var entries by remember { mutableStateOf(MileageStore.loadEntries(context)) }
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
    var showAddVehicleDialog by remember { mutableStateOf(false) }
    var newVehicleInput by remember { mutableStateOf("") }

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
        containerColor = Color(0xFF0B0D12),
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
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF10131C))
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
                .background(Color(0xFF0B0D12))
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
                        color = if (isSel) Color(0xFF6366F1) else Color(0xFF181D2B),
                        border = BorderStroke(1.dp, if (isSel) Color(0xFF818CF8) else Color(0xFF262D40)),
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
                            color = Color(0xFF151922),
                            border = BorderStroke(0.9.dp, Color(0xFF23293A)),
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
                                        color = Color.White,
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
                                            label = { Text("Start Odo (km)", fontSize = 12.sp) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = endOdoInput,
                                            onValueChange = { endOdoInput = it },
                                            label = { Text("End Odo (km)", fontSize = 12.sp) },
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
                                                color = Color.White,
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
                                                color = Color(0xFF818CF8),
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                            if (computedSpend > 0.0) {
                                                Text(
                                                    text = "Total ${formatINR(computedSpend)}",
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
                            color = Color(0xFF151922),
                            border = BorderStroke(0.9.dp, Color(0xFF23293A)),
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
                                    Icon(Icons.Default.Route, contentDescription = null, tint = Color(0xFF818CF8), modifier = Modifier.size(18.dp))
                                    Text("Trip Fuel & Cost Estimator", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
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
                                                color = if (isSel) Color(0xFF6366F1) else Color(0xFF1E2436),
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
                                    border = BorderStroke(1.dp, Color(0xFF6366F1).copy(alpha = 0.5f)),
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
                                                text = if (estCost > 0.0) formatINR(estCost) else "—",
                                                color = Color.White,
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
                                                    text = formatINR(perRiderCost),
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
                    // Vehicle Selector Strip
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(vehicles) { v ->
                                FilterChip(
                                    selected = selectedVehicle.equals(v, ignoreCase = true),
                                    onClick = { selectedVehicle = v },
                                    leadingIcon = {
                                        Icon(Icons.Default.DirectionsCar, contentDescription = null, modifier = Modifier.size(15.dp))
                                    },
                                    label = { Text(v, fontSize = 12.sp) }
                                )
                            }
                            item {
                                AssistChip(
                                    onClick = { showAddVehicleDialog = true },
                                    leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp)) },
                                    label = { Text("Add Vehicle", fontSize = 12.sp) }
                                )
                            }
                        }
                    }

                    // 4-Metric KPI Summary Card
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MileageKpiCard(
                                    label = "Avg Mileage",
                                    value = summary.averageMileageKmPerL?.let { String.format(Locale.US, "%.1f km/L", it) } ?: "—",
                                    sub = summary.bestMileageKmPerL?.let { String.format(Locale.US, "Best %.1f km/L", it) } ?: "Log 2+ fill-ups",
                                    accent = Color(0xFF34D399),
                                    modifier = Modifier.weight(1f)
                                )
                                MileageKpiCard(
                                    label = "Latest Fill",
                                    value = summary.latestMileageKmPerL?.let { String.format(Locale.US, "%.1f km/L", it) } ?: "—",
                                    sub = if (summary.totalDistanceKm > 0.0) String.format(Locale.US, "%.0f km tracked", summary.totalDistanceKm) else "${summary.fillCount} fills",
                                    accent = Color(0xFF818CF8),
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
                                    value = formatINR(summary.totalSpend),
                                    sub = "${summary.fillCount} fill-ups",
                                    accent = Color(0xFFF87171),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    if (summary.entriesWithMetrics.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color(0xFF151922),
                                border = BorderStroke(0.8.dp, Color(0xFF23293A)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text("No fill-ups logged for $selectedVehicle yet", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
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
                        items(summary.entriesWithMetrics, key = { it.entry.id }) { m ->
                            val e = m.entry
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF151922),
                                border = BorderStroke(0.7.dp, Color(0xFF23293A)),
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
                                                color = Color.White,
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
                                            if (!e.isFullTank) {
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
                                                if (e.note.isNotBlank()) " • ${e.note}" else "",
                                            color = Color(0xFF64748B),
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = formatINR(e.amountPaid),
                                            color = Color(0xFFF87171),
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        IconButton(
                                            onClick = { entries = MileageStore.deleteEntry(context, e.id) },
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
        var odoStr by remember { mutableStateOf("") }
        var amtStr by remember { mutableStateOf("") }
        var priceStr by remember { mutableStateOf(String.format(Locale.US, "%.2f", MileageStore.getLastFuelPrice(context))) }
        var noteStr by remember { mutableStateOf("") }
        var fullTank by remember { mutableStateOf(true) }
        var alsoAddToLedger by remember { mutableStateOf(true) }

        val amtVal = amtStr.toDoubleOrNull() ?: 0.0
        val priceVal = priceStr.toDoubleOrNull() ?: 0.0
        val autoLiters = if (amtVal > 0.0 && priceVal > 0.0) amtVal / priceVal else 0.0

        AlertDialog(
            onDismissRequest = { showLogFillDialog = false },
            title = { Text("Log Fill-Up ($selectedVehicle)", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (lastOdo != null) {
                        Text(
                            text = String.format(Locale.US, "Previous odometer: %.0f km", lastOdo),
                            fontSize = 11.sp,
                            color = Color(0xFF94A3B8)
                        )
                    }
                    OutlinedTextField(
                        value = odoStr,
                        onValueChange = { odoStr = it },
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
                    if (autoLiters > 0.0) {
                        Text(
                            text = String.format(Locale.US, "Calculated fuel: %.2f Liters", autoLiters),
                            color = Color(0xFF34D399),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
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
                        modifier = Modifier.fillMaxWidth().clickable { fullTank = !fullTank }
                    ) {
                        Checkbox(checked = fullTank, onCheckedChange = { fullTank = it })
                        Text("Full tank (most accurate tank-to-tank mileage)", fontSize = 12.sp)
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
                        val odo = odoStr.toDoubleOrNull() ?: 0.0
                        if (odo <= 0.0 || amtVal <= 0.0 || priceVal <= 0.0) {
                            Toast.makeText(context, "Enter valid odometer, amount & fuel price", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val now = System.currentTimeMillis()
                        val entry = FuelFillEntry(
                            vehicleName = selectedVehicle,
                            dateMillis = now,
                            odometerKm = odo,
                            liters = autoLiters,
                            amountPaid = amtVal,
                            pricePerLiter = priceVal,
                            isFullTank = fullTank,
                            note = noteStr.trim()
                        )
                        entries = MileageStore.addEntry(context, entry)
                        if (alsoAddToLedger) {
                            onLogFuelExpenseToLedger(
                                TransactionEntity(
                                    walletId = activeWalletId,
                                    categoryId = defaultFuelCategoryId,
                                    title = "Petrol - $selectedVehicle",
                                    note = String.format(Locale.US, "Odo: %.0f km • %.2f L @ ₹%.2f/L", odo, autoLiters, priceVal) +
                                        if (noteStr.isNotBlank()) " • ${noteStr.trim()}" else "",
                                    amount = amtVal,
                                    type = TxType.EXPENSE,
                                    dateMillis = now,
                                    isPaid = true
                                )
                            )
                        }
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
        AlertDialog(
            onDismissRequest = { showAddVehicleDialog = false },
            title = { Text("Add Vehicle") },
            text = {
                OutlinedTextField(
                    value = newVehicleInput,
                    onValueChange = { newVehicleInput = it },
                    label = { Text("Vehicle name (e.g., Activa, Creta)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val name = newVehicleInput.trim()
                        if (name.isNotBlank()) {
                            vehicles = MileageStore.addVehicle(context, name)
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
        color = Color(0xFF151922),
        border = BorderStroke(0.8.dp, Color(0xFF23293A)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, color = Color(0xFF94A3B8), fontSize = 11.sp)
            Text(value, color = accent, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = Color(0xFF64748B), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
