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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.text.TextStyle
import com.ledgekit.app.ui.components.TactileVelocityTokens
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.FuelFillEntry
import com.ledgekit.app.data.FuelEntryMetrics
import com.ledgekit.app.data.MileageStore
import com.ledgekit.app.data.VehicleMileageSummary
import com.ledgekit.app.data.OdometerScanResult
import com.ledgekit.app.data.VehicleProfile
import com.ledgekit.app.ui.components.WalkthroughPrefs
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
internal fun MileageSoftField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    keyboardType: KeyboardType = KeyboardType.Decimal,
    trailingIcon: (@Composable () -> Unit)? = null
) {
    val cs = LedgeKitDesign.colors
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            text = label,
            color = cs.textSecondary,
            fontSize = LedgeKitTextStyles.Caption5.fontSize,
            fontWeight = FontWeight.Medium
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = if (placeholder.isNotEmpty()) {
                { Text(placeholder, color = cs.textTertiary, fontSize = LedgeKitTextStyles.Body6.fontSize) }
            } else null,
            trailingIcon = trailingIcon,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            textStyle = TextStyle(
                color = cs.textPrimary,
                fontSize = LedgeKitTextStyles.Body6.fontSize,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            ),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = cs.surfacePrimary,
                unfocusedContainerColor = cs.surfaceSecondary,
                focusedBorderColor = TactileVelocityTokens.royalBlueCta,
                unfocusedBorderColor = Color.Transparent,
                cursorColor = TactileVelocityTokens.royalBlueCta
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
internal fun MileageStatTile(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier,
    isHero: Boolean = false
) {
    val cs = LedgeKitDesign.colors
    val container = if (isHero) TactileVelocityTokens.pastelBlueBg() else cs.surfacePrimary
    val border = if (isHero) Color.Transparent else cs.borderPrimary
    val titleColor = if (isHero) TactileVelocityTokens.pastelBlueText() else cs.textSecondary
    val valueColor = if (isHero) TactileVelocityTokens.pastelBlueText() else cs.textPrimary
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = container,
        border = BorderStroke(1.dp, border),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = label,
                color = titleColor,
                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                fontWeight = if (isHero) FontWeight.SemiBold else FontWeight.Medium
            )
            Text(
                text = value,
                color = valueColor,
                fontSize = if (isHero) LedgeKitTextStyles.Heading5.fontSize else LedgeKitTextStyles.Title2.fontSize,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            Text(
                text = sub,
                color = if (isHero) titleColor.copy(alpha = 0.85f) else cs.textSecondary,
                fontSize = LedgeKitTextStyles.Micro.fontSize,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun MileageQuickCalculatorCard(
    useOdometerMode: Boolean,
    onUseOdometerModeChange: (Boolean) -> Unit,
    distanceInput: String,
    onDistanceChange: (String) -> Unit,
    startOdoInput: String,
    onStartOdoChange: (String) -> Unit,
    endOdoInput: String,
    onEndOdoChange: (String) -> Unit,
    fuelInputMode: Int,
    onFuelInputModeChange: (Int) -> Unit,
    amountInput: String,
    onAmountChange: (String) -> Unit,
    litersInput: String,
    onLitersChange: (String) -> Unit,
    pricePerLiterInput: String,
    onPricePerLiterChange: (String) -> Unit,
    currencySymbol: String,
    onScanStartOdo: () -> Unit,
    onScanEndOdo: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Mileage & Cost / km",
                    color = cs.textPrimary,
                    fontSize = LedgeKitTextStyles.Body3.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = cs.surfaceSecondary
                ) {
                    Row(
                        modifier = Modifier.padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        listOf("Distance" to false, "Odometer" to true).forEach { (lbl, isOdo) ->
                            val sel = useOdometerMode == isOdo
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (sel) cs.surfacePrimary else Color.Transparent,
                                modifier = Modifier.clickable { onUseOdometerModeChange(isOdo) }
                            ) {
                                Text(
                                    text = lbl,
                                    color = if (sel) TactileVelocityTokens.pastelBlueText() else cs.textSecondary,
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (!useOdometerMode) {
                MileageSoftField(
                    label = "Distance driven (km)",
                    value = distanceInput,
                    onValueChange = onDistanceChange,
                    placeholder = "e.g. 220"
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MileageSoftField(
                        label = "Start odometer",
                        value = startOdoInput,
                        onValueChange = onStartOdoChange,
                        placeholder = "14600",
                        trailingIcon = {
                            IconButton(onClick = onScanStartOdo) {
                                Icon(
                                    imageVector = Icons.Default.PhotoCamera,
                                    contentDescription = "Scan Start Odo",
                                    tint = TactileVelocityTokens.royalBlueCta,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    MileageSoftField(
                        label = "End odometer",
                        value = endOdoInput,
                        onValueChange = onEndOdoChange,
                        placeholder = "14820",
                        trailingIcon = {
                            IconButton(onClick = onScanEndOdo) {
                                Icon(
                                    imageVector = Icons.Default.PhotoCamera,
                                    contentDescription = "Scan End Odo",
                                    tint = TactileVelocityTokens.royalBlueCta,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("By $currencySymbol paid & price/L" to 0, "By litres (L)" to 1).forEach { (lbl, mode) ->
                    val sel = fuelInputMode == mode
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (sel) TactileVelocityTokens.pastelBlueBg() else cs.surfaceSecondary,
                        modifier = Modifier.clickable { onFuelInputModeChange(mode) }
                    ) {
                        Text(
                            text = lbl,
                            color = if (sel) TactileVelocityTokens.pastelBlueText() else cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (fuelInputMode == 0) {
                    MileageSoftField(
                        label = "Amount paid ($currencySymbol)",
                        value = amountInput,
                        onValueChange = onAmountChange,
                        placeholder = "500",
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    MileageSoftField(
                        label = "Fuel used (L)",
                        value = litersInput,
                        onValueChange = onLitersChange,
                        placeholder = "4.88",
                        modifier = Modifier.weight(1f)
                    )
                }
                MileageSoftField(
                    label = "Price / L ($currencySymbol)",
                    value = pricePerLiterInput,
                    onValueChange = onPricePerLiterChange,
                    placeholder = "102.50",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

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
    val cs = LedgeKitDesign.colors
    val tripDist = (tripDistInput.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
    val tripMil = (tripMileageInput.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
    val tripPrice = (tripFuelPriceInput.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
    val neededLiters = if (tripDist > 0.0 && tripMil > 0.0) tripDist / tripMil else 0.0
    val estCost = neededLiters * tripPrice
    val perRiderCost = if (ridersCount > 0) estCost / ridersCount else estCost

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Trip Cost Estimator",
                    color = cs.textPrimary,
                    fontSize = LedgeKitTextStyles.Body3.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Split with riders",
                    color = cs.textSecondary,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MileageSoftField(
                    label = "Trip (km)",
                    value = tripDistInput,
                    onValueChange = onTripDistChange,
                    placeholder = "380",
                    modifier = Modifier.weight(1f)
                )
                MileageSoftField(
                    label = "km/L",
                    value = tripMileageInput,
                    onValueChange = onTripMileageChange,
                    placeholder = "45.0",
                    modifier = Modifier.weight(0.9f)
                )
                MileageSoftField(
                    label = "$currencySymbol / L",
                    value = tripFuelPriceInput,
                    onValueChange = onTripFuelPriceChange,
                    placeholder = "102.5",
                    modifier = Modifier.weight(0.95f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Split fuel between riders",
                    color = cs.textSecondary,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..5).forEach { cnt ->
                        val isSel = ridersCount == cnt
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSel) TactileVelocityTokens.royalBlueCta else cs.surfaceSecondary,
                            modifier = Modifier.clickable { onRidersCountChange(cnt) }
                        ) {
                            Text(
                                text = "$cnt",
                                color = if (isSel) CoreColors.Grayscale00 else cs.textSecondary,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = cs.surfaceSecondary,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (ridersCount > 1) "Per rider ($ridersCount riders)" else "Estimated trip cost",
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize
                        )
                        Text(
                            text = if (estCost > 0.0) formatINR(perRiderCost, currencySymbol) else "—",
                            color = TactileVelocityTokens.royalBlueCta,
                            fontSize = LedgeKitTextStyles.Heading5.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (estCost > 0.0) "Total ${formatINR(estCost, currencySymbol)}" else "Enter distance",
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize
                        )
                        if (neededLiters > 0.0) {
                            Text(
                                text = String.format(Locale.US, "%.1f L needed", neededLiters),
                                color = cs.textSecondary,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize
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
    categories: List<CategoryEntity>,
    currencySymbol: String,
    activeWalletId: Long,
    defaultFuelCategoryId: Long,
    showLogFillDialog: Boolean,
    editingEntry: FuelFillEntry?,
    gpsCurrentOdoKm: Double = 0.0,
    logFillOdoInput: String,
    onLogFillOdoChange: (String) -> Unit,
    onRequestLogFillScan: () -> Unit,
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
            categories = categories,
            activeWalletId = activeWalletId,
            defaultFuelCategoryId = defaultFuelCategoryId,
            editingEntry = editingEntry,
            gpsCurrentOdoKm = gpsCurrentOdoKm,
            onRequestSpeedometerScan = onRequestLogFillScan,
            onDeleteEntry = { entryId ->
                scope.launch {
                    onEntriesUpdated(MileageStore.deleteEntrySuspend(context, entryId))
                }
                onLogFillOdoChange("")
                onDismissLogFillDialog()
                Toast.makeText(context, "Fill-up removed", Toast.LENGTH_SHORT).show()
            },
            onSaveEntry = { entry, ledgerTx ->
                val wasEditing = editingEntry != null
                scope.launch {
                    val updated = if (wasEditing) {
                        MileageStore.updateEntryWithLedgerSyncSuspend(context, entry, ledgerTx)
                    } else {
                        MileageStore.addEntryWithLedgerSyncSuspend(context, entry, ledgerTx)
                    }
                    onEntriesUpdated(updated)
                    onProfilesUpdated(MileageStore.loadVehicleProfilesSuspend(context))
                }
                onLogFillOdoChange("")
                onDismissLogFillDialog()
                Toast.makeText(
                    context,
                    if (wasEditing) "Fuel fill-up updated!" else "Fuel fill-up saved!",
                    Toast.LENGTH_SHORT
                ).show()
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
