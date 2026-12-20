package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.theme.LedgeKitDesign

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.FuelEntryMetrics
import com.ledgekit.app.data.FuelFillEntry
import com.ledgekit.app.data.MileageStore
import com.ledgekit.app.data.VehicleMileageSummary
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.OdometerCandidate
import com.ledgekit.app.data.OdometerScanResult
import com.ledgekit.app.data.SpeedometerMode
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.VehicleProfile
import com.ledgekit.app.ui.components.FeatureWalkthroughDialog
import com.ledgekit.app.ui.components.WalkthroughStep
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.theme.D3Colors
import java.util.Locale

@Composable
internal fun LogFuelFillDialog(
    context: Context,
    selectedVehicle: String,
    selectedProfile: VehicleProfile,
    summary: VehicleMileageSummary,
    selectedTripFilter: String?,
    logFillOdoInput: String,
    onLogFillOdoChange: (String) -> Unit,
    activeCurrencySymbol: String,
    activeWalletId: Long,
    defaultFuelCategoryId: Long,
    onRequestSpeedometerScan: () -> Unit,
    onSaveEntry: (FuelFillEntry, TransactionEntity?) -> Unit,
    onDismiss: () -> Unit
) {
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
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        onDismissRequest = onDismiss,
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
                        color = LedgeKitDesign.colors.textSecondary
                    )
                }
                FilledTonalButton(
                    onClick = onRequestSpeedometerScan,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = LedgeKitDesign.colors.textSuccess, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Scan Speedometer Photo", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedTextField(
                    value = logFillOdoInput,
                    onValueChange = onLogFillOdoChange,
                    label = { Text("Current Odometer (km)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = amtStr,
                        onValueChange = { amtStr = it },
                        label = { Text("Amount ($activeCurrencySymbol)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = priceStr,
                        onValueChange = { priceStr = it },
                        label = { Text("Price/L ($activeCurrencySymbol)") },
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
                            color = LedgeKitDesign.colors.textSecondary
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
                            label = { Text("${activeCurrencySymbol}500", fontSize = 11.sp) }
                        )
                        AssistChip(
                            onClick = { amtStr = "300" },
                            label = { Text("${activeCurrencySymbol}300", fontSize = 11.sp) }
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
                        color = Color(0xFF10B981).copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = String.format(Locale.US, "Added: %.2f L  •  Tank now ~%.2f / %.1f L (%d%%)", autoLiters, tankAfterL, selectedProfile.tankCapacityLiters, fillPct),
                                color = LedgeKitDesign.colors.textSuccess,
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
                        label = { Text("Approx. missed fuel $activeCurrencySymbol (leave blank to reset)") },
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
                    if (!odo.isFinite() || odo <= 0.0 || !Money.isValidAmount(amtVal) || !priceVal.isFinite() || priceVal <= 0.0) {
                        Toast.makeText(context, "Enter valid odometer, amount & fuel price", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    val now = System.currentTimeMillis()
                    val missedSpendVal = if (missedPrevFill) (missedAmtStr.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0).coerceAtLeast(0.0) else 0.0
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
                    val ledgerTx = if (alsoAddToLedger) {
                        TransactionEntity(
                            walletId = activeWalletId,
                            categoryId = defaultFuelCategoryId,
                            title = "Petrol - $selectedVehicle",
                            note = String.format(Locale.US, "Odo: %.0f km • %.2f L @ %s%.2f/L", odo, autoLiters, activeCurrencySymbol, priceVal) +
                                (if (isReserveFill) " • Reserve" else "") +
                                if (noteStr.isNotBlank()) " • ${noteStr.trim()}" else "",
                            amount = amtVal,
                            type = TxType.EXPENSE,
                            dateMillis = now,
                            isPaid = true
                        )
                    } else null
                    onSaveEntry(entry, ledgerTx)
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun AddVehicleDialog(
    newVehicleInput: String,
    onNewVehicleInputChange: (String) -> Unit,
    onAdd: (VehicleProfile) -> Unit,
    onDismiss: () -> Unit
) {
    var tankCapStr by remember { mutableStateOf("12") }
    var reserveCapStr by remember { mutableStateOf("2") }
    AlertDialog(
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        onDismissRequest = onDismiss,
        title = { Text("Add Vehicle", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = newVehicleInput,
                    onValueChange = onNewVehicleInputChange,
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
                        val tank = (tankCapStr.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 12.0).coerceIn(1.0, 500.0)
                        val reserve = (reserveCapStr.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 2.0).coerceIn(0.0, tank)
                        onAdd(VehicleProfile(name = name, tankCapacityLiters = tank, reserveCapacityLiters = reserve))
                    }
                }
            ) { Text("Add") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun EditVehicleDialog(
    context: Context,
    selectedProfile: VehicleProfile,
    canDelete: Boolean,
    onSave: (oldName: String, updated: VehicleProfile) -> Unit,
    onDelete: (name: String) -> Unit,
    onDismiss: () -> Unit
) {
    var editName by remember(selectedProfile) { mutableStateOf(selectedProfile.name) }
    var editTank by remember(selectedProfile) { mutableStateOf(String.format(Locale.US, "%.1f", selectedProfile.tankCapacityLiters)) }
    var editReserve by remember(selectedProfile) { mutableStateOf(String.format(Locale.US, "%.1f", selectedProfile.reserveCapacityLiters)) }
    AlertDialog(
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        onDismissRequest = onDismiss,
        title = { Text("Edit Vehicle & Tank", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Renaming updates all past fuel logs for this vehicle automatically.",
                    fontSize = 11.sp,
                    color = LedgeKitDesign.colors.textSecondary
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
                    val tank = (editTank.toDoubleOrNull()?.takeIf { it.isFinite() } ?: selectedProfile.tankCapacityLiters).coerceIn(1.0, 500.0)
                    val reserve = (editReserve.toDoubleOrNull()?.takeIf { it.isFinite() } ?: selectedProfile.reserveCapacityLiters).coerceIn(0.0, tank)
                    onSave(selectedProfile.name, VehicleProfile(cleanName, tank, reserve))
                }
            ) { Text("Save") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (canDelete) {
                    TextButton(onClick = { onDelete(selectedProfile.name) }) {
                        Text("Delete", color = Color(0xFFFB7185))
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
internal fun MileageWalkthroughDialog(onDismiss: () -> Unit) {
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
        onDismiss = onDismiss
    )
}

@Composable
internal fun OdometerScanSourceDialog(
    onTakeCameraPhoto: () -> Unit,
    onPickFromGallery: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        onDismissRequest = onDismiss,
        title = { Text("Scan Speedometer", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Works on analog drum meters (auto-ignores 1/10th km last digit) and digital LCD/TFT odometers.",
                    fontSize = 12.sp,
                    color = LedgeKitDesign.colors.textSecondary
                )
                Button(
                    onClick = onTakeCameraPhoto,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = Color(0xFF052E16), modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Take Photo with Camera", color = Color(0xFF052E16), fontWeight = FontWeight.ExtraBold)
                }
                FilledTonalButton(
                    onClick = onPickFromGallery,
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
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun OdometerScanningDialog() {
    AlertDialog(
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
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

@Composable
internal fun AdaptMissedFillDialog(
    context: Context,
    metric: FuelEntryMetrics,
    currencySymbol: String,
    onAdapt: (FuelFillEntry) -> Unit,
    onDismiss: () -> Unit
) {
    val e = metric.entry
    val suggestedLiters = metric.autoDetectedMissedLiters ?: 0.0
    val suggestedRupees = if (suggestedLiters > 0.0 && e.pricePerLiter > 0.0) suggestedLiters * e.pricePerLiter else 0.0
    var estSpendInput by remember(metric) {
        mutableStateOf(if (suggestedRupees > 0.0) String.format(Locale.US, "%.0f", suggestedRupees) else "")
    }

    AlertDialog(
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        onDismissRequest = onDismiss,
        title = { Text("Adapt Missed Fill-Up", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (metric.autoDetectedMissedLiters != null) {
                        String.format(
                            Locale.US,
                            "This fill covered %.0f km with %.2f L (%.1f km/L raw). Based on your average, roughly %.1f L (≈ %s) was missed in between.",
                            metric.distanceSincePrevKm ?: 0.0,
                            e.liters,
                            metric.rawUnadjustedMileage ?: 0.0,
                            metric.autoDetectedMissedLiters,
                            formatINR(suggestedRupees, currencySymbol)
                        )
                    } else {
                        "Enter the approximate $currencySymbol spent on the missed fill-up so LedgeKit can adapt this segment's mileage & spend."
                    },
                    fontSize = 12.sp,
                    color = LedgeKitDesign.colors.textSecondary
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
                    val sp = (estSpendInput.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0).coerceAtLeast(0.0)
                    val price = if (e.pricePerLiter > 0.0) e.pricePerLiter else MileageStore.getLastFuelPrice(context)
                    val lit = if (sp > 0.0 && price > 0.0) sp / price else 0.0
                    onAdapt(
                        e.copy(
                            missedPreviousFill = true,
                            estimatedMissedSpend = sp,
                            estimatedMissedLiters = lit
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
            ) {
                Text("Adapt & Recalculate", color = Color(0xFF052E16), fontWeight = FontWeight.ExtraBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun OdometerScanResultDialog(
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
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Picked Odometer Reading", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                Text(
                    text = if (result.detectedAnalogDial) "Analog speedometer dial detected" else "Digital / cluster meter detected",
                    fontSize = 11.sp,
                    color = LedgeKitDesign.colors.textSecondary
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Big Detected KM preview card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = LedgeKitDesign.colors.surfaceSecondary,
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
                            color = LedgeKitDesign.colors.textSuccess,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${parsedKm ?: resolvedKm} km",
                            color = LedgeKitDesign.colors.textPrimary,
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
                            color = LedgeKitDesign.colors.textSecondary,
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
                    suffix = { Text("km", color = LedgeKitDesign.colors.textSecondary, fontSize = 12.sp) },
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
                                color = LedgeKitDesign.colors.textSecondary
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
                        Text("Other numbers found in photo:", fontSize = 11.sp, color = LedgeKitDesign.colors.textSecondary)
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
internal fun MileageKpiCard(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier,
    isHero: Boolean = false
) {
    val cs = LedgeKitDesign.colors
    val container = if (isHero) TactileVelocityTokens.pastelBlueBg() else cs.surfacePrimary
    val border = if (isHero) Color.Transparent else cs.borderPrimary
    val labelColor = if (isHero) TactileVelocityTokens.pastelBlueText() else cs.textSecondary
    val valueColor = if (isHero) TactileVelocityTokens.pastelBlueText() else accent
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = container,
        border = BorderStroke(1.dp, border),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = label,
                color = labelColor,
                fontSize = 12.sp,
                fontWeight = if (isHero) FontWeight.SemiBold else FontWeight.Medium
            )
            Text(
                text = value,
                color = valueColor,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sub,
                color = if (isHero) labelColor.copy(alpha = 0.85f) else cs.textSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
