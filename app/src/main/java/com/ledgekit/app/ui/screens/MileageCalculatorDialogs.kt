package com.ledgekit.app.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.FuelEntryMetrics
import com.ledgekit.app.data.FuelFillEntry
import com.ledgekit.app.data.MileageStore
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.OdometerCandidate
import com.ledgekit.app.data.OdometerScanResult
import com.ledgekit.app.data.SpeedometerMode
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.VehicleMileageSummary
import com.ledgekit.app.data.VehicleProfile
import com.ledgekit.app.ui.components.FeatureWalkthroughDialog
import com.ledgekit.app.ui.components.WalkthroughStep
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.theme.D3Colors
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import java.util.Locale
import com.ledgekit.app.ui.components.ledgeKitPrimaryButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape
import com.ledgekit.app.data.DateTimeFormatters
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material.icons.filled.Delete
import com.ledgekit.app.ui.components.ledgeKitSwitchColors

internal data class MileagePalette(
    val bg: Color,
    val s1: Color,
    val s2: Color,
    val bd: Color,
    val t1: Color,
    val t2: Color,
    val t3: Color,
    val ok: Color,
    val okBg: Color,
    val blue: Color,
    val pbg: Color,
    val ptx: Color,
    val amb: Color,
    val ambBg: Color
)

@Composable
internal fun mileagePalette(): MileagePalette {
    val cs = LedgeKitDesign.colors
    return MileagePalette(
        bg = cs.background,
        s1 = cs.surfacePrimary,
        s2 = cs.surfaceSecondary,
        bd = cs.borderPrimary,
        t1 = cs.textPrimary,
        t2 = cs.textSecondary,
        t3 = cs.textTertiary,
        ok = cs.textSuccess,
        okBg = cs.surfaceSuccessSubtle,
        blue = cs.actionPrimary,
        pbg = cs.actionPrimary.copy(alpha = if (cs.isDark) 0.24f else 0.14f),
        ptx = if (cs.isDark) CoreColors.Primary200 else CoreColors.Primary700,
        amb = cs.textWarning,
        ambBg = cs.surfaceWarningSubtle
    )
}

private fun formatCleanNumber(v: Double): String =
    if (v <= 0.0) "" else Money.formatEditable(v)

internal fun resolveFuelCategoryId(
    categories: List<CategoryEntity>,
    city: String,
    fallbackId: Long
): Long {
    val expenseCats = categories.filter { !it.isIncome }
    if (city.isNotBlank()) {
        val exact = expenseCats.firstOrNull { it.name.equals("Petrol - $city", ignoreCase = true) }
        if (exact != null) return exact.id
        val cityFuel = expenseCats.firstOrNull {
            it.name.contains(city, ignoreCase = true) && (
                it.name.contains("petrol", ignoreCase = true) ||
                    it.name.contains("fuel", ignoreCase = true) ||
                    it.name.contains("diesel", ignoreCase = true)
                )
        }
        if (cityFuel != null) return cityFuel.id
    }
    return expenseCats.firstOrNull { it.name.contains("petrol", ignoreCase = true) }?.id
        ?: expenseCats.firstOrNull {
            it.name.contains("fuel", ignoreCase = true) || it.name.contains("diesel", ignoreCase = true)
        }?.id
        ?: expenseCats.firstOrNull {
            it.name.contains("vehicle", ignoreCase = true) || it.name.contains("transport", ignoreCase = true)
        }?.id
        ?: fallbackId
}

@OptIn(ExperimentalMaterial3Api::class)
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
    categories: List<CategoryEntity>,
    activeWalletId: Long,
    defaultFuelCategoryId: Long,
    editingEntry: FuelFillEntry? = null,
    gpsCurrentOdoKm: Double = 0.0,
    onRequestSpeedometerScan: () -> Unit,
    onSaveEntry: (FuelFillEntry, TransactionEntity?) -> Unit,
    onDeleteEntry: ((String) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val pal = mileagePalette()
    val cs = LedgeKitDesign.colors
    val isEditing = editingEntry != null
    val isExistingReserveHit = editingEntry != null && editingEntry.isReserve && editingEntry.liters <= 0.0 && editingEntry.amountPaid <= 0.0
    val lastOdo = summary.entriesWithMetrics.firstOrNull {
        it.entry.odometerKm > 0.0 && it.entry.id != editingEntry?.id
    }?.entry?.odometerKm

    var isReserveHitOnly by remember(editingEntry?.id) { mutableStateOf(isExistingReserveHit) }
    var amtStr by remember(editingEntry?.id) {
        mutableStateOf(editingEntry?.let { formatCleanNumber(it.amountPaid) } ?: "")
    }
    var priceStr by remember(editingEntry?.id) {
        mutableStateOf(
            editingEntry?.takeIf { it.pricePerLiter > 0.0 }?.let { String.format(Locale.US, "%.2f", it.pricePerLiter) }
                ?: String.format(Locale.US, "%.2f", MileageStore.getLastFuelPrice(context))
        )
    }
    var litersStr by remember(editingEntry?.id) {
        mutableStateOf(editingEntry?.takeIf { it.liters > 0.0 }?.let { String.format(Locale.US, "%.2f", it.liters) } ?: "")
    }
    var editedOrder by remember(editingEntry?.id) {
        mutableStateOf(if (editingEntry != null) listOf("amount", "price") else listOf("price"))
    }
    var autoField by remember(editingEntry?.id) {
        mutableStateOf<String?>(if (editingEntry != null) "liters" else null)
    }
    var manualLitersExpanded by remember(editingEntry?.id) { mutableStateOf(false) }

    var tripStr by remember(editingEntry?.id) {
        mutableStateOf(editingEntry?.tripName ?: selectedTripFilter.orEmpty())
    }
    var cityStr by remember(editingEntry?.id) { mutableStateOf(editingEntry?.city.orEmpty()) }
    var noteStr by remember(editingEntry?.id) { mutableStateOf(editingEntry?.note.orEmpty()) }
    val citySuggestions = remember(categories, summary.entriesWithMetrics) {
        val fromLogs = summary.entriesWithMetrics.mapNotNull { it.entry.city.trim().takeIf { c -> c.isNotBlank() } }
        val fromCats = categories
            .filter { !it.isIncome }
            .mapNotNull { cat ->
                val name = cat.name.trim()
                val idx = name.indexOf("-")
                if (idx > 0 && (name.substring(0, idx).contains("petrol", ignoreCase = true) ||
                        name.substring(0, idx).contains("fuel", ignoreCase = true))
                ) {
                    name.substring(idx + 1).trim().takeIf { it.isNotBlank() }
                } else null
            }
        (fromLogs + fromCats).distinctBy { it.lowercase(Locale.US) }.take(5)
    }
    var isReserveFill by remember(editingEntry?.id) { mutableStateOf(editingEntry?.isReserve ?: true) }
    var fullTank by remember(editingEntry?.id) { mutableStateOf(editingEntry?.isFullTank ?: false) }
    var missedPrevFill by remember(editingEntry?.id) { mutableStateOf(editingEntry?.missedPreviousFill ?: false) }
    var missedAmtStr by remember(editingEntry?.id) {
        mutableStateOf(editingEntry?.estimatedMissedSpend?.takeIf { it > 0.0 }?.let { formatCleanNumber(it) } ?: "")
    }
    var alsoAddToLedger by remember(editingEntry?.id) { mutableStateOf(!isEditing) }
    var showMoreOptions by remember(editingEntry?.id) {
        mutableStateOf(
            editingEntry != null && (
                editingEntry.tripName.isNotBlank() ||
                    editingEntry.note.isNotBlank() ||
                    editingEntry.missedPreviousFill
                )
        )
    }

    fun sanitizeDecimal(raw: String): String {
        var dotSeen = false
        return buildString {
            for (ch in raw) {
                if (ch.isDigit()) append(ch)
                else if (ch == '.' && !dotSeen) {
                    dotSeen = true
                    append(ch)
                }
            }
        }
    }

    fun recomputeThird(
        editedKey: String,
        nextAmt: String,
        nextPrice: String,
        nextLiters: String
    ) {
        val nextVal = when (editedKey) {
            "amount" -> nextAmt
            "price" -> nextPrice
            else -> nextLiters
        }
        val baseOrder = editedOrder.filterNot { it == editedKey }
        val updatedOrder = if (nextVal.isNotBlank()) (baseOrder + editedKey).takeLast(2) else baseOrder
        editedOrder = updatedOrder

        var a = nextAmt
        var p = nextPrice
        var l = nextLiters

        if (updatedOrder.size < 2) {
            if (autoField == "amount" && editedKey != "amount") a = ""
            if (autoField == "price" && editedKey != "price") p = ""
            if (autoField == "liters" && editedKey != "liters") l = ""
            autoField = null
            amtStr = a
            priceStr = p
            litersStr = l
            return
        }

        val target = listOf("amount", "price", "liters").first { it !in updatedOrder }
        val aVal = a.toDoubleOrNull() ?: 0.0
        val pVal = p.toDoubleOrNull() ?: 0.0
        val lVal = l.toDoubleOrNull() ?: 0.0

        when (target) {
            "liters" -> {
                if (aVal > 0.0 && pVal > 0.0) {
                    l = String.format(Locale.US, "%.2f", aVal / pVal)
                    autoField = "liters"
                } else {
                    l = ""
                    autoField = null
                }
            }
            "amount" -> {
                if (pVal > 0.0 && lVal > 0.0) {
                    a = formatCleanNumber(pVal * lVal)
                    autoField = "amount"
                } else {
                    a = ""
                    autoField = null
                }
            }
            "price" -> {
                if (aVal > 0.0 && lVal > 0.0) {
                    p = String.format(Locale.US, "%.2f", aVal / lVal)
                    autoField = "price"
                } else {
                    p = ""
                    autoField = null
                }
            }
        }
        amtStr = a
        priceStr = p
        litersStr = l
    }

    val amtVal = amtStr.toDoubleOrNull() ?: 0.0
    val priceVal = priceStr.toDoubleOrNull() ?: 0.0
    val litersVal = litersStr.toDoubleOrNull() ?: 0.0
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val entryMillis = editingEntry?.dateMillis ?: System.currentTimeMillis()
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = pal.s1,
        unfocusedContainerColor = pal.s1,
        focusedBorderColor = pal.blue,
        unfocusedBorderColor = pal.bd,
        focusedTextColor = pal.t1,
        unfocusedTextColor = pal.t1,
        cursorColor = pal.blue
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.statusBarsPadding(),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = cs.surfacePrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = cs.borderTertiary) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            isEditing && isReserveHitOnly -> "Edit Reserve Hit"
                            isEditing -> "Edit Fill-Up"
                            isReserveHitOnly -> "Log Reserve Hit"
                            else -> "Log Fill-Up"
                        },
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Title1.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = String.format(
                            Locale.US,
                            "%s · Tank %.1f L · Reserve %.1f L",
                            selectedVehicle,
                            selectedProfile.tankCapacityLiters,
                            selectedProfile.reserveCapacityLiters
                        ),
                        color = cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Micro.fontSize
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = pal.s2,
                    border = BorderStroke(1.dp, pal.bd)
                ) {
                    Text(
                        text = DateTimeFormatters.formatDayMonthYear(entryMillis),
                        color = pal.t1,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Entry Mode Switcher (unifies Fuel Fill-Up + Reserve Hit Only in 1 sheet)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = pal.s2,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("Fuel Fill-Up" to false, "Reserve Hit Only" to true).forEach { (label, hitMode) ->
                            val sel = isReserveHitOnly == hitMode
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = if (sel) pal.s1 else Color.Transparent,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        isReserveHitOnly = hitMode
                                        if (hitMode) {
                                            isReserveFill = true
                                            fullTank = false
                                        }
                                    }
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        color = if (sel) pal.t1 else pal.t2,
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                // Compact Grouped Fuel Math Card
                if (!isReserveHitOnly) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = pal.s2,
                        border = BorderStroke(1.dp, pal.bd),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Amount ($activeCurrencySymbol)", color = pal.t2, fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = FontWeight.SemiBold)
                                    OutlinedTextField(
                                        value = amtStr,
                                        onValueChange = { recomputeThird("amount", sanitizeDecimal(it), priceStr, litersStr) },
                                        placeholder = { Text("200", color = pal.t3) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        textStyle = TextStyle(color = pal.t1, fontSize = LedgeKitTextStyles.Body3.fontSize, fontWeight = FontWeight.SemiBold),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = fieldColors,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Price / L ($activeCurrencySymbol)", color = pal.t2, fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = FontWeight.SemiBold)
                                    OutlinedTextField(
                                        value = priceStr,
                                        onValueChange = { recomputeThird("price", amtStr, sanitizeDecimal(it), litersStr) },
                                        placeholder = { Text("102.50", color = pal.t3) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        textStyle = TextStyle(color = pal.t1, fontSize = LedgeKitTextStyles.Body3.fontSize, fontWeight = FontWeight.SemiBold),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = fieldColors,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }

                            if (!manualLitersExpanded) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = pal.s1,
                                    border = BorderStroke(1.dp, pal.blue.copy(alpha = 0.3f)),
                                    modifier = Modifier.fillMaxWidth()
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
                                            Text(
                                                text = if (litersVal > 0.0) "${Money.formatNumber(litersVal, maxDecimals = 2, grouped = false)} L" else "0.00 L",
                                                color = pal.blue,
                                                fontSize = LedgeKitTextStyles.Body3.fontSize,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Surface(shape = RoundedCornerShape(999.dp), color = pal.pbg) {
                                                Text(
                                                    text = if (autoField == "liters" || litersVal > 0.0) "Auto" else "Enter 2 values",
                                                    color = pal.blue,
                                                    fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = "Edit liters",
                                            color = pal.blue,
                                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.clickable { manualLitersExpanded = true }
                                        )
                                    }
                                }
                            } else {
                                OutlinedTextField(
                                    value = litersStr,
                                    onValueChange = { recomputeThird("liters", amtStr, priceStr, sanitizeDecimal(it)) },
                                    label = { Text("Liters (manual)") },
                                    trailingIcon = {
                                        Text(
                                            text = "Auto",
                                            color = pal.blue,
                                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier
                                                .padding(end = 10.dp)
                                                .clickable {
                                                    manualLitersExpanded = false
                                                    recomputeThird("price", amtStr, priceStr, litersStr)
                                                }
                                        )
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = fieldColors,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                // Odometer input with GPS quick-fill + OCR Camera
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Odometer (km)", color = pal.t2, fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = logFillOdoInput,
                        onValueChange = { onLogFillOdoChange(sanitizeDecimal(it)) },
                        placeholder = {
                            Text(
                                text = if (lastOdo != null && lastOdo > 0.0) "Last: ${Money.formatNumber(lastOdo)} km" else "e.g. 12500",
                                color = pal.t3
                            )
                        },
                        trailingIcon = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(end = 4.dp)
                            ) {
                                if (gpsCurrentOdoKm > 0.0) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = pal.s2,
                                        border = BorderStroke(1.dp, pal.bd),
                                        modifier = Modifier.clickable {
                                            onLogFillOdoChange(Money.formatNumber(gpsCurrentOdoKm, maxDecimals = 1, grouped = false))
                                        }
                                    ) {
                                        Text(
                                            text = "GPS",
                                            color = pal.blue,
                                            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                IconButton(onClick = onRequestSpeedometerScan, modifier = Modifier.size(36.dp)) {
                                    Icon(
                                        imageVector = Icons.Default.PhotoCamera,
                                        contentDescription = "Scan Speedometer Photo",
                                        tint = pal.blue,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        },
                        textStyle = TextStyle(color = pal.t1, fontSize = LedgeKitTextStyles.Body3.fontSize, fontWeight = FontWeight.SemiBold),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // 3-Pill Fill Condition Selector
                if (!isReserveHitOnly) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Fill type", color = pal.t2, fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = FontWeight.SemiBold)
                        val selectedFillMode = when {
                            isReserveFill -> 0
                            fullTank -> 2
                            else -> 1
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = pal.s2,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                listOf("Reserve fill" to 0, "Top-up" to 1, "Full tank" to 2).forEach { (label, mode) ->
                                    val sel = selectedFillMode == mode
                                    Surface(
                                        shape = RoundedCornerShape(9.dp),
                                        color = if (sel) pal.s1 else Color.Transparent,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable {
                                                isReserveFill = mode == 0
                                                fullTank = mode == 2
                                            }
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(vertical = 8.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = label,
                                                color = if (sel) pal.t1 else pal.t2,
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

                // City chips + compact input
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("City", color = pal.t2, fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = FontWeight.SemiBold)
                    if (citySuggestions.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(citySuggestions) { sug ->
                                FilterChip(
                                    selected = cityStr.trim().equals(sug, ignoreCase = true),
                                    onClick = { cityStr = if (cityStr.trim().equals(sug, ignoreCase = true)) "" else sug },
                                    label = { Text(sug, fontSize = LedgeKitTextStyles.Micro.fontSize) }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = cityStr,
                        onValueChange = { cityStr = it },
                        placeholder = { Text("e.g. Karur, Chennai", color = pal.t3) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Collapsible More Details Card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = pal.s1,
                    border = BorderStroke(1.dp, pal.bd),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showMoreOptions = !showMoreOptions },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "More details · Trip, note, switches",
                                color = pal.t1,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (showMoreOptions) "Hide" else "Show",
                                color = pal.blue,
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (showMoreOptions) {
                            val tripSuggestions = (listOf("Daily Commute") + summary.trips.map { it.tripName }).distinct().take(4)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(tripSuggestions) { sug ->
                                    FilterChip(
                                        selected = tripStr.equals(sug, ignoreCase = true),
                                        onClick = { tripStr = if (tripStr.equals(sug, ignoreCase = true)) "" else sug },
                                        label = { Text(sug, fontSize = LedgeKitTextStyles.Micro.fontSize) }
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = tripStr,
                                onValueChange = { tripStr = it },
                                label = { Text("Trip tag (e.g. Chennai Trip)") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = noteStr,
                                onValueChange = { noteStr = it },
                                label = { Text("Station / Note") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = fieldColors,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (!isReserveHitOnly) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Missed a previous fill-up", color = pal.t1, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                                        Text("Prevents skewed mileage on this lap", color = pal.t3, fontSize = LedgeKitTextStyles.MicroSm.fontSize)
                                    }
                                    Switch(checked = missedPrevFill, onCheckedChange = { missedPrevFill = it }, colors = ledgeKitSwitchColors())
                                }
                                if (missedPrevFill) {
                                    OutlinedTextField(
                                        value = missedAmtStr,
                                        onValueChange = { missedAmtStr = sanitizeDecimal(it) },
                                        label = { Text("Approx. missed fuel $activeCurrencySymbol (optional)") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = fieldColors,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                if (!isEditing) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Sync expense to Ledger", color = pal.t1, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                                            Text("Logs Petrol transaction automatically", color = pal.t3, fontSize = LedgeKitTextStyles.MicroSm.fontSize)
                                        }
                                        Switch(checked = alsoAddToLedger, onCheckedChange = { alsoAddToLedger = it }, colors = ledgeKitSwitchColors())
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Sticky Bottom Action Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isEditing && onDeleteEntry != null && editingEntry != null) {
                    Surface(
                        shape = LedgeKitButtonShape,
                        color = cs.surfaceErrorSubtle,
                        border = BorderStroke(1.dp, cs.textError.copy(alpha = 0.25f)),
                        modifier = Modifier
                            .size(46.dp)
                            .clickable { onDeleteEntry(editingEntry.id) }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete entry",
                                tint = cs.textError,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                Button(
                    onClick = {
                        val odo = logFillOdoInput.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
                        if (isReserveHitOnly) {
                            if (odo <= 0.0) {
                                Toast.makeText(context, "Enter a valid odometer reading for the Reserve Hit", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            val hitEntry = if (editingEntry != null) {
                                editingEntry.copy(
                                    vehicleName = selectedVehicle,
                                    odometerKm = odo,
                                    liters = 0.0,
                                    amountPaid = 0.0,
                                    pricePerLiter = 0.0,
                                    isFullTank = false,
                                    isReserve = true,
                                    note = noteStr.trim().ifBlank { "Reserve hit anchor" },
                                    tripName = tripStr.trim(),
                                    city = cityStr.trim()
                                )
                            } else {
                                FuelFillEntry(
                                    vehicleName = selectedVehicle,
                                    dateMillis = entryMillis,
                                    odometerKm = odo,
                                    liters = 0.0,
                                    amountPaid = 0.0,
                                    pricePerLiter = 0.0,
                                    isFullTank = false,
                                    isReserve = true,
                                    note = noteStr.trim().ifBlank { "Reserve hit anchor" },
                                    tripName = tripStr.trim(),
                                    city = cityStr.trim()
                                )
                            }
                            onSaveEntry(hitEntry, null)
                            return@Button
                        }

                        if (!Money.isValidAmount(amtVal) || !priceVal.isFinite() || priceVal <= 0.0 || !litersVal.isFinite() || litersVal <= 0.0) {
                            Toast.makeText(context, "Enter any two valid values among amount, price & liters", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val missedSpendVal = if (missedPrevFill) (missedAmtStr.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0).coerceAtLeast(0.0) else 0.0
                        val missedLitersVal = if (missedSpendVal > 0.0 && priceVal > 0.0) missedSpendVal / priceVal else 0.0
                        val cleanCity = cityStr.trim()
                        val entry = if (editingEntry != null) {
                            editingEntry.copy(
                                vehicleName = selectedVehicle,
                                odometerKm = odo,
                                liters = litersVal,
                                amountPaid = amtVal,
                                pricePerLiter = priceVal,
                                isFullTank = fullTank,
                                isReserve = isReserveFill,
                                note = noteStr.trim(),
                                tripName = tripStr.trim(),
                                missedPreviousFill = missedPrevFill,
                                estimatedMissedLiters = missedLitersVal,
                                estimatedMissedSpend = missedSpendVal,
                                city = cleanCity
                            )
                        } else {
                            FuelFillEntry(
                                vehicleName = selectedVehicle,
                                dateMillis = entryMillis,
                                odometerKm = odo,
                                liters = litersVal,
                                amountPaid = amtVal,
                                pricePerLiter = priceVal,
                                isFullTank = fullTank,
                                isReserve = isReserveFill,
                                note = noteStr.trim(),
                                tripName = tripStr.trim(),
                                missedPreviousFill = missedPrevFill,
                                estimatedMissedLiters = missedLitersVal,
                                estimatedMissedSpend = missedSpendVal,
                                city = cleanCity
                            )
                        }
                        val resolvedCatId = resolveFuelCategoryId(categories, cleanCity, defaultFuelCategoryId)
                        val ledgerTitle = if (cleanCity.isNotBlank()) "Petrol - $cleanCity" else "Petrol - $selectedVehicle"
                        val ledgerTx = if (isEditing || alsoAddToLedger) {
                            val odoPrefix = if (odo > 0.0) "Odo: ${Money.formatNumber(odo)} km • " else ""
                            TransactionEntity(
                                walletId = activeWalletId,
                                categoryId = resolvedCatId,
                                title = ledgerTitle,
                                note = odoPrefix + String.format(Locale.US, "%.2f L @ %s%.2f/L", litersVal, activeCurrencySymbol, priceVal) +
                                    (if (isReserveFill) " • Reserve" else "") +
                                    (if (cleanCity.isNotBlank()) " • $selectedVehicle" else "") +
                                    if (noteStr.isNotBlank()) " • ${noteStr.trim()}" else "",
                                amount = amtVal,
                                type = TxType.EXPENSE,
                                dateMillis = entryMillis,
                                isPaid = true
                            )
                        } else null
                        onSaveEntry(entry, ledgerTx)
                    },
                    shape = LedgeKitButtonShape,
                    colors = ledgeKitPrimaryButtonColors(),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                ) {
                    Text(
                        text = when {
                            isEditing -> "Save changes"
                            isReserveHitOnly -> "Save Reserve Hit"
                            else -> "Save Fill-Up"
                        },
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun MileageModalDialog(
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    dismissOnClickOutside: Boolean = true,
    content: @Composable () -> Unit,
    actions: @Composable (() -> Unit)? = null
) {
    val cs = LedgeKitDesign.colors
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = dismissOnClickOutside,
            dismissOnClickOutside = dismissOnClickOutside
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 24.dp),
            shape = RoundedCornerShape(24.dp),
            color = cs.surfacePrimary,
            border = BorderStroke(1.dp, cs.borderPrimary)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = title,
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Title2.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            lineHeight = LedgeKitTextStyles.Caption5.lineHeight
                        )
                    }
                }

                content()

                if (actions != null) {
                    Spacer(Modifier.height(2.dp))
                    actions()
                }
            }
        }
    }
}

@Composable
private fun mileageModalFieldColors(pal: MileagePalette) = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = pal.blue,
    unfocusedBorderColor = pal.bd,
    focusedContainerColor = pal.s2,
    unfocusedContainerColor = pal.s2,
    focusedTextColor = pal.t1,
    unfocusedTextColor = pal.t1,
    focusedLabelColor = pal.blue,
    unfocusedLabelColor = pal.t2,
    cursorColor = pal.blue
)

@Composable
internal fun AddVehicleDialog(
    newVehicleInput: String,
    onNewVehicleInputChange: (String) -> Unit,
    onAdd: (VehicleProfile) -> Unit,
    onDismiss: () -> Unit
) {
    val pal = mileagePalette()
    var tankCapStr by remember { mutableStateOf("12") }
    var reserveCapStr by remember { mutableStateOf("2") }

    MileageModalDialog(
        title = "Add Vehicle",
        subtitle = "Set tank and reserve capacity for accurate range tracking.",
        onDismiss = onDismiss,
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = newVehicleInput,
                    onValueChange = onNewVehicleInputChange,
                    label = { Text("Vehicle name (e.g., Sport Bike, Jupiter)") },
                    shape = RoundedCornerShape(12.dp),
                    colors = mileageModalFieldColors(pal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = tankCapStr,
                        onValueChange = { tankCapStr = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Tank (L)") },
                        shape = RoundedCornerShape(12.dp),
                        colors = mileageModalFieldColors(pal),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = reserveCapStr,
                        onValueChange = { reserveCapStr = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Reserve (L)") },
                        shape = RoundedCornerShape(12.dp),
                        colors = mileageModalFieldColors(pal),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        actions = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = pal.s2,
                    border = BorderStroke(1.dp, pal.bd),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .clickable(onClick = onDismiss)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("Cancel", color = pal.t2, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                    }
                }
                Button(
                    onClick = {
                        val name = newVehicleInput.trim()
                        if (name.isNotBlank()) {
                            val tank = (tankCapStr.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 12.0).coerceIn(1.0, 500.0)
                            val reserve = (reserveCapStr.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 2.0).coerceIn(0.0, tank)
                            onAdd(VehicleProfile(name = name, tankCapacityLiters = tank, reserveCapacityLiters = reserve))
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = pal.blue),
                    modifier = Modifier
                        .weight(1.2f)
                        .height(46.dp)
                ) {
                    Text("Add Vehicle", color = CoreColors.Grayscale00, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                }
            }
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
    val pal = mileagePalette()
    var editName by remember(selectedProfile) { mutableStateOf(selectedProfile.name) }
    var editTank by remember(selectedProfile) { mutableStateOf(String.format(Locale.US, "%.1f", selectedProfile.tankCapacityLiters)) }
    var editReserve by remember(selectedProfile) { mutableStateOf(String.format(Locale.US, "%.1f", selectedProfile.reserveCapacityLiters)) }

    MileageModalDialog(
        title = "Edit Vehicle & Tank",
        subtitle = "Renaming updates all past fuel logs for this vehicle automatically.",
        onDismiss = onDismiss,
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = editName,
                    onValueChange = { editName = it },
                    label = { Text("Vehicle name (e.g., Sport Bike, Jupiter)") },
                    shape = RoundedCornerShape(12.dp),
                    colors = mileageModalFieldColors(pal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editTank,
                        onValueChange = { editTank = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Tank (L)") },
                        shape = RoundedCornerShape(12.dp),
                        colors = mileageModalFieldColors(pal),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = editReserve,
                        onValueChange = { editReserve = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Reserve (L)") },
                        shape = RoundedCornerShape(12.dp),
                        colors = mileageModalFieldColors(pal),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        actions = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = pal.s2,
                        border = BorderStroke(1.dp, pal.bd),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clickable(onClick = onDismiss)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("Cancel", color = pal.t2, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                        }
                    }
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
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = pal.blue),
                        modifier = Modifier
                            .weight(1.2f)
                            .height(46.dp)
                    ) {
                        Text("Save Changes", color = CoreColors.Grayscale00, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (canDelete) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = LedgeKitDesign.colors.surfaceErrorSubtle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .clickable { onDelete(selectedProfile.name) }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text("Delete Vehicle", color = LedgeKitDesign.colors.textError, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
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
                accent = CoreColors.Primary400
            ),
            WalkthroughStep(
                title = "Reserve-to-Reserve Fuel Tracking",
                badge = "Bike Method",
                whyItExists = "Most riders don't fill full tank every time—they put ₹500 when hitting Reserve and ride until the next Reserve hit.",
                howToUse = "Keep 'Vehicle hit Reserve?' checked when logging at reserve. LedgeKit auto-calculates liters, tank level %, estimated range, and uses the previous fill's fuel on your next reserve hit for exact km/L.",
                icon = Icons.Default.LocalGasStation,
                accent = CoreColors.Green400
            ),
            WalkthroughStep(
                title = "Scan Speedometer Photo",
                badge = "OCR Scan",
                whyItExists = "Reads your odometer automatically from a camera photo or gallery image on both analog and digital meters.",
                howToUse = "Tap 'Scan Speedometer Photo' in Quick Calculator or Log Fill-Up. It automatically strips the white/red 1/10th km last digit on analog meters.",
                icon = Icons.Default.PhotoCamera,
                accent = CoreColors.Green500
            ),
            WalkthroughStep(
                title = "Multi-Trip Refills & Common Avg",
                badge = "Trips",
                whyItExists = "Groups multiple refills from the same trip (e.g., Ooty Trip, Daily Commute) while keeping your vehicle's overall Common Avg accurate.",
                howToUse = "Add a Trip Name when logging a fill-up, then tap any trip card in the horizontal strip to filter its individual fills.",
                icon = Icons.Default.Route,
                accent = CoreColors.Yellow300
            ),
            WalkthroughStep(
                title = "Smart Missed-Fill Adaptation",
                badge = "Self-Healing",
                whyItExists = "If you forget to log a petrol refill once, your next entry won't ruin your Common Avg with a fake spike.",
                howToUse = "Either check 'Missed logging a previous fill-up?' with an approx. ₹ estimate, or tap the amber 'Missed Fill Detected' banner on any flagged fill-up to adapt it in 1 tap.",
                icon = Icons.Default.AutoFixHigh,
                accent = CoreColors.Yellow500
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
    val pal = mileagePalette()

    MileageModalDialog(
        title = "Scan Speedometer",
        subtitle = "Works on analog drum meters (auto-ignores 1/10th km last digit) and digital LCD/TFT odometers.",
        onDismiss = onDismiss,
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onTakeCameraPhoto,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = pal.blue),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = CoreColors.Grayscale00, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Take Photo with Camera", color = CoreColors.Grayscale00, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = pal.s2,
                    border = BorderStroke(1.dp, pal.bd),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clickable(onClick = onPickFromGallery)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = pal.t1, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Pick from Gallery", color = pal.t1, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
        actions = {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = pal.s2,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clickable(onClick = onDismiss)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("Cancel", color = pal.t2, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    )
}

@Composable
internal fun OdometerScanningDialog() {
    val pal = mileagePalette()

    MileageModalDialog(
        title = "Reading Speedometer…",
        subtitle = "Detecting km reading on-device.",
        onDismiss = {},
        dismissOnClickOutside = false,
        content = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                CircularProgressIndicator(
                    color = pal.blue,
                    modifier = Modifier.size(26.dp),
                    strokeWidth = 3.dp
                )
                Text(
                    text = "Scanning digits from photo…",
                    color = pal.t2,
                    fontSize = LedgeKitTextStyles.Body6.fontSize
                )
            }
        }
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
    val pal = mileagePalette()
    val e = metric.entry
    val suggestedLiters = metric.autoDetectedMissedLiters ?: 0.0
    val suggestedRupees = if (suggestedLiters > 0.0 && e.pricePerLiter > 0.0) suggestedLiters * e.pricePerLiter else 0.0
    var estSpendInput by remember(metric) {
        mutableStateOf(if (suggestedRupees > 0.0) Money.formatEditable(suggestedRupees) else "")
    }

    val subtitleText = if (metric.autoDetectedMissedLiters != null) {
        String.format(
            Locale.US,
            "Covered %.0f km on %.2f L (%.1f km/L raw). Based on your avg, ~%.1f L (≈ %s) was missed in between.",
            metric.distanceSincePrevKm ?: 0.0,
            e.liters,
            metric.rawUnadjustedMileage ?: 0.0,
            metric.autoDetectedMissedLiters,
            formatINR(suggestedRupees, currencySymbol)
        )
    } else {
        "Enter the approximate $currencySymbol spent on the missed fill-up so LedgeKit can adapt this segment's mileage & spend."
    }

    MileageModalDialog(
        title = "Adapt Missed Fill-Up",
        subtitle = subtitleText,
        onDismiss = onDismiss,
        content = {
            OutlinedTextField(
                value = estSpendInput,
                onValueChange = { estSpendInput = it.filter { ch -> ch.isDigit() || ch == '.' } },
                label = { Text("Approx. Missed Fuel Spend ($currencySymbol)") },
                shape = RoundedCornerShape(12.dp),
                colors = mileageModalFieldColors(pal),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        actions = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = pal.s2,
                    border = BorderStroke(1.dp, pal.bd),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .clickable(onClick = onDismiss)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("Cancel", color = pal.t2, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                    }
                }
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
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = pal.blue),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(46.dp)
                ) {
                    Text("Adapt & Recalc", color = CoreColors.Grayscale00, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    )
}

@Composable
internal fun OdometerScanResultDialog(
    result: OdometerScanResult,
    onDismiss: () -> Unit,
    onPickKm: (Long) -> Unit
) {
    val pal = mileagePalette()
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

    MileageModalDialog(
        title = "Picked Odometer Reading",
        subtitle = if (result.detectedAnalogDial) "Analog speedometer dial detected" else "Digital / cluster meter detected",
        onDismiss = onDismiss,
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Big Detected KM preview card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = pal.pbg,
                    border = BorderStroke(1.dp, pal.blue.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "${activeCandidate.label.uppercase(Locale.US)} READING",
                            color = pal.ptx,
                            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${parsedKm ?: resolvedKm} km",
                            color = pal.t1,
                            fontSize = LedgeKitTextStyles.Heading4.fontSize,
                            fontWeight = FontWeight.SemiBold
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
                            color = pal.t2,
                            fontSize = LedgeKitTextStyles.Micro.fontSize
                        )
                    }
                }

                // Direct manual edit field so misread digits can be corrected in place
                OutlinedTextField(
                    value = editableKmText,
                    onValueChange = { raw ->
                        editableKmText = raw.filter { it.isDigit() }.take(7)
                    },
                    label = { Text("Edit scanned reading (km)") },
                    suffix = { Text("km", color = pal.t2, fontSize = LedgeKitTextStyles.Caption5.fontSize) },
                    shape = RoundedCornerShape(12.dp),
                    colors = mileageModalFieldColors(pal),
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
                            label = { Text(mode.label, fontSize = LedgeKitTextStyles.Micro.fontSize) }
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
                            Text("Ignore last digit (1/10th km)", color = pal.t1, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Turn ON for analog white/red tenth digit (${activeCandidate.fullKm} → ${activeCandidate.droppedLastDigitKm} km)",
                                fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                color = pal.t2
                            )
                        }
                        Switch(
                            checked = effectiveDrop,
                            onCheckedChange = { manualDropOverride = it },
                            colors = ledgeKitSwitchColors()
                        )
                    }
                }

                // Other detected numbers from the photo
                if (result.candidates.size > 1) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Other numbers found in photo:", fontSize = LedgeKitTextStyles.Micro.fontSize, color = pal.t2)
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
                                    label = { Text("${c.label}: $preview km", fontSize = LedgeKitTextStyles.Micro.fontSize) }
                                )
                            }
                        }
                    }
                }
            }
        },
        actions = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = pal.s2,
                    border = BorderStroke(1.dp, pal.bd),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .clickable(onClick = onDismiss)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("Cancel", color = pal.t2, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                    }
                }
                Button(
                    onClick = { parsedKm?.let { onPickKm(it) } },
                    enabled = parsedKm != null,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = pal.blue),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(46.dp)
                ) {
                    Text(
                        text = if (parsedKm != null) "Use $parsedKm km" else "Enter valid km",
                        color = CoreColors.Grayscale00,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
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
    val pal = mileagePalette()
    val border = if (isHero) pal.blue else pal.bd
    val valueColor = if (isHero) pal.blue else accent
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = pal.s1,
        border = BorderStroke(1.dp, border),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label,
                color = pal.t2,
                fontSize = LedgeKitTextStyles.Micro.fontSize,
                lineHeight = LedgeKitTextStyles.Caption5.lineHeight,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = value,
                color = valueColor,
                fontSize = LedgeKitTextStyles.Title2.fontSize,
                lineHeight = LedgeKitTextStyles.Body3.lineHeight,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sub,
                color = pal.t3,
                fontSize = LedgeKitTextStyles.Micro.fontSize,
                lineHeight = LedgeKitTextStyles.Caption5.lineHeight,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
