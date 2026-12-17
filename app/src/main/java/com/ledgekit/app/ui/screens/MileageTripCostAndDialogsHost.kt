package com.ledgekit.app.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.FuelFillEntry
import com.ledgekit.app.data.FuelEntryMetrics
import com.ledgekit.app.data.MileageStore
import com.ledgekit.app.data.VehicleMileageSummary
import com.ledgekit.app.data.OdometerScanResult
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.VehicleProfile
import com.ledgekit.app.ui.components.WalkthroughPrefs
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.theme.D3Colors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
internal fun MileageTripCostEstimatorCard(
    tripDistInput: String,
    onTripDistChange: (String) -> Unit,
    tripMileageInput: String,
    onTripMileageChange: (String) -> Unit,
    tripFuelPriceInput: String,
    onTripFuelPriceChange: (String) -> Unit,
    ridersCount: Int,
    onRidersCountChange: (Int) -> Unit,
    currencySymbol: String
) {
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
                    onValueChange = onTripDistChange,
                    label = { Text("Trip (km)", fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = tripMileageInput,
                    onValueChange = onTripMileageChange,
                    label = { Text("km/L", fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(0.9f)
                )
                OutlinedTextField(
                    value = tripFuelPriceInput,
                    onValueChange = onTripFuelPriceChange,
                    label = { Text("$currencySymbol/L", fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(0.9f)
                )
            }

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
                            modifier = Modifier.clickable { onRidersCountChange(cnt) }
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

@Composable
internal fun MileageCalculatorDialogsHost(
    context: Context,
    scope: CoroutineScope,
    selectedVehicle: String,
    selectedProfile: VehicleProfile,
    vehicleProfiles: List<VehicleProfile>,
    summary: VehicleMileageSummary,
    selectedTripFilter: String?,
    currencySymbol: String,
    activeWalletId: Long,
    defaultFuelCategoryId: Long,
    showLogFillDialog: Boolean,
    logFillOdoInput: String,
    onLogFillOdoChange: (String) -> Unit,
    onRequestLogFillScan: () -> Unit,
    onLogFuelExpenseToLedger: (TransactionEntity) -> Unit,
    onEntriesUpdated: (List<FuelFillEntry>) -> Unit,
    onProfilesUpdated: (List<VehicleProfile>) -> Unit,
    onSelectedVehicleChange: (String) -> Unit,
    onDismissLogFillDialog: () -> Unit,
    showAddVehicleDialog: Boolean,
    newVehicleInput: String,
    onNewVehicleInputChange: (String) -> Unit,
    onDismissAddVehicleDialog: () -> Unit,
    showEditVehicleDialog: Boolean,
    onDismissEditVehicleDialog: () -> Unit,
    showGuide: Boolean,
    onDismissGuide: () -> Unit,
    showScanSourceDialog: Boolean,
    onTakeCameraPhoto: () -> Unit,
    onPickFromGallery: () -> Unit,
    onDismissScanSourceDialog: () -> Unit,
    isScanningOdo: Boolean,
    scanResult: OdometerScanResult?,
    onDismissScanResult: () -> Unit,
    onPickScannedKm: (Long) -> Unit,
    adaptingMetric: FuelEntryMetrics?,
    onDismissAdaptingMetric: () -> Unit
) {
    if (showLogFillDialog) {
        LogFuelFillDialog(
            context = context,
            selectedVehicle = selectedVehicle,
            selectedProfile = selectedProfile,
            summary = summary,
            selectedTripFilter = selectedTripFilter,
            logFillOdoInput = logFillOdoInput,
            onLogFillOdoChange = onLogFillOdoChange,
            activeCurrencySymbol = currencySymbol,
            activeWalletId = activeWalletId,
            defaultFuelCategoryId = defaultFuelCategoryId,
            onRequestSpeedometerScan = onRequestLogFillScan,
            onSaveEntry = { entry, ledgerTx ->
                scope.launch {
                    onEntriesUpdated(MileageStore.addEntrySuspend(context, entry))
                    onProfilesUpdated(MileageStore.loadVehicleProfilesSuspend(context))
                }
                if (ledgerTx != null) {
                    onLogFuelExpenseToLedger(ledgerTx)
                }
                onLogFillOdoChange("")
                onDismissLogFillDialog()
                Toast.makeText(context, "Fuel fill-up saved!", Toast.LENGTH_SHORT).show()
            },
            onDismiss = onDismissLogFillDialog
        )
    }

    if (showAddVehicleDialog) {
        AddVehicleDialog(
            newVehicleInput = newVehicleInput,
            onNewVehicleInputChange = onNewVehicleInputChange,
            onAdd = { profile ->
                scope.launch {
                    onProfilesUpdated(MileageStore.addVehicleProfileSuspend(context, profile))
                }
                onSelectedVehicleChange(profile.name)
                onNewVehicleInputChange("")
                onDismissAddVehicleDialog()
            },
            onDismiss = onDismissAddVehicleDialog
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
                    onProfilesUpdated(updatedProfiles)
                    onEntriesUpdated(updatedEntries)
                    onSelectedVehicleChange(updatedProfile.name)
                    Toast.makeText(context, "Updated ${updatedProfile.name}!", Toast.LENGTH_SHORT).show()
                }
                onDismissEditVehicleDialog()
            },
            onDelete = { toDelete ->
                scope.launch {
                    val updated = MileageStore.deleteVehicleProfileSuspend(context, toDelete)
                    onProfilesUpdated(updated)
                    onEntriesUpdated(MileageStore.loadEntriesSuspend(context))
                    onSelectedVehicleChange(updated.first().name)
                    Toast.makeText(context, "Vehicle removed", Toast.LENGTH_SHORT).show()
                }
                onDismissEditVehicleDialog()
            },
            onDismiss = onDismissEditVehicleDialog
        )
    }

    if (showGuide) {
        MileageWalkthroughDialog(
            onDismiss = {
                scope.launch { WalkthroughPrefs.markSeenSuspend(context, "mileage_calculator") }
                onDismissGuide()
            }
        )
    }

    if (showScanSourceDialog) {
        OdometerScanSourceDialog(
            onTakeCameraPhoto = onTakeCameraPhoto,
            onPickFromGallery = onPickFromGallery,
            onDismiss = onDismissScanSourceDialog
        )
    }

    if (isScanningOdo) {
        OdometerScanningDialog()
    }

    scanResult?.let { result ->
        OdometerScanResultDialog(
            result = result,
            onDismiss = onDismissScanResult,
            onPickKm = onPickScannedKm
        )
    }

    adaptingMetric?.let { m ->
        AdaptMissedFillDialog(
            context = context,
            metric = m,
            currencySymbol = currencySymbol,
            onAdapt = { updatedEntry ->
                scope.launch {
                    onEntriesUpdated(MileageStore.updateEntrySuspend(context, updatedEntry))
                }
                onDismissAdaptingMetric()
                Toast.makeText(context, "Adapted fill-up with missed fuel!", Toast.LENGTH_SHORT).show()
            },
            onDismiss = onDismissAdaptingMetric
        )
    }
}
