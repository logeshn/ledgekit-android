package com.ledgekit.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.WeightEntry
import com.ledgekit.app.data.WeightPersonProfile
import com.ledgekit.app.data.WeightTrackerStore
import com.ledgekit.app.ui.components.CategoryIconBadge
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.components.LedgeKitDatePickerDialog
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WeightLogEntryDialog(
    selectedPerson: String,
    selectedProfile: WeightPersonProfile,
    editingEntry: WeightEntry?,
    onSave: (WeightEntry) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val cs = LedgeKitDesign.colors
    val accent = TactileVelocityTokens.royalBlueCta
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var weightText by remember(editingEntry) {
        mutableStateOf(editingEntry?.weightKg?.let { String.format(Locale.US, "%.1f", it) } ?: "")
    }
    var pickedDateMillis by remember(editingEntry) {
        mutableLongStateOf(editingEntry?.dateMillis ?: System.currentTimeMillis())
    }
    var showWeightDatePicker by remember { mutableStateOf(false) }
    var noteText by remember(editingEntry) { mutableStateOf(editingEntry?.note ?: "") }
    var useInches by remember { mutableStateOf(WeightTrackerStore.isWaistUnitInches(context)) }
    var showWaistField by remember(editingEntry) { mutableStateOf(editingEntry?.waistCm != null) }
    var waistText by remember(editingEntry) {
        val initialCm = editingEntry?.waistCm
        val formatted = if (initialCm != null) {
            val displayVal = if (WeightTrackerStore.isWaistUnitInches(context)) {
                WeightTrackerStore.cmToInches(initialCm)
            } else {
                initialCm
            }
            String.format(Locale.US, "%.1f", displayVal)
        } else {
            ""
        }
        mutableStateOf(formatted)
    }
    val liveW = weightText.toDoubleOrNull()
    val liveBmi = WeightTrackerStore.computeBmi(liveW, selectedProfile.heightCm)

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = cs.surfacePrimary,
        unfocusedContainerColor = cs.surfaceSecondary,
        focusedBorderColor = accent,
        unfocusedBorderColor = Color.Transparent,
        focusedTextColor = cs.textPrimary,
        unfocusedTextColor = cs.textPrimary,
        cursorColor = accent
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = cs.surfacePrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = LedgeKitDesign.colors.borderTertiary) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CategoryIconBadge(
                        iconKey = "pack:scale_weight",
                        fallbackEmoji = "⚖️",
                        size = 34.dp
                    )
                    Column {
                        Text(
                            text = if (editingEntry == null) "Log Weight" else "Edit Entry",
                            color = cs.textPrimary,
                            fontSize = LedgeKitTextStyles.Title2.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = selectedPerson,
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = cs.textSecondary)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Weight (kg)",
                    color = cs.textSecondary,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedTextField(
                    value = weightText,
                    onValueChange = { weightText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    placeholder = { Text("e.g. 72.5", color = cs.textTertiary) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (liveBmi != null) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = cs.surfaceSuccessSubtle
                ) {
                    Text(
                        text = String.format(Locale.US, "Live BMI: %.1f • %s", liveBmi.bmi, liveBmi.category),
                        color = cs.textSuccess,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            WaistOptionalInputSection(
                expanded = showWaistField,
                waistText = waistText,
                useInches = useInches,
                heightCm = selectedProfile.heightCm,
                accent = accent,
                fieldColors = fieldColors,
                onToggleExpanded = { showWaistField = it },
                onWaistTextChange = { waistText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                onSwitchUnit = { nextInches ->
                    if (nextInches != useInches) {
                        val currentNum = waistText.toDoubleOrNull()
                        if (currentNum != null && currentNum.isFinite() && currentNum > 0.0) {
                            val converted = if (nextInches) {
                                WeightTrackerStore.cmToInches(currentNum)
                            } else {
                                WeightTrackerStore.inchesToCm(currentNum)
                            }
                            waistText = String.format(Locale.US, "%.1f", converted)
                        }
                        useInches = nextInches
                        WeightTrackerStore.setWaistUnitInches(context, nextInches)
                    }
                }
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Date",
                    color = cs.textSecondary,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
                if (showWeightDatePicker) {
                    LedgeKitDatePickerDialog(
                        initialMillis = pickedDateMillis,
                        title = "Select Weigh-In Date",
                        onSelectDate = { y, m1, d ->
                            val zone = ZoneId.systemDefault()
                            pickedDateMillis = LocalDate.of(y, m1, d)
                                .atTime(8, 0)
                                .atZone(zone)
                                .toInstant()
                                .toEpochMilli()
                            showWeightDatePicker = false
                        },
                        onDismiss = { showWeightDatePicker = false }
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = cs.surfaceSecondary,
                    border = BorderStroke(1.dp, cs.borderPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showWeightDatePicker = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.CalendarMonth,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text("Entry date", color = cs.textSecondary, fontSize = LedgeKitTextStyles.Body6.fontSize)
                        }
                        Text(
                            text = DateTimeFormatters.formatDayMonthYear(pickedDateMillis),
                            color = cs.textPrimary,
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Note (optional)",
                    color = cs.textSecondary,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    placeholder = { Text("Morning weigh-in, post-workout…", color = cs.textTertiary) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(Modifier.height(2.dp))
            Button(
                onClick = {
                    val w = weightText.toDoubleOrNull() ?: 0.0
                    if (!w.isFinite() || w <= 0.0 || w > 400.0) {
                        Toast.makeText(context, "Enter a valid weight in kg", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    val trimmedWaist = waistText.trim()
                    val parsedWaistCm: Double? = if (trimmedWaist.isEmpty()) {
                        null
                    } else {
                        val rawVal = trimmedWaist.toDoubleOrNull()
                        val asCm = rawVal?.let {
                            if (useInches) WeightTrackerStore.inchesToCm(it) else it
                        }
                        val validCm = WeightTrackerStore.normalizeWaistCm(asCm)
                        if (validCm == null) {
                            val rangeHint = if (useInches) "12–98 in" else "30–250 cm"
                            Toast.makeText(
                                context,
                                "Enter a valid waist ($rangeHint) or leave blank",
                                Toast.LENGTH_SHORT
                            ).show()
                            return@Button
                        }
                        kotlin.math.round(validCm * 100.0) / 100.0
                    }
                    val item = (editingEntry ?: WeightEntry(
                        personName = selectedPerson,
                        dateMillis = pickedDateMillis,
                        weightKg = w
                    )).copy(
                        personName = selectedPerson,
                        dateMillis = pickedDateMillis,
                        weightKg = w,
                        note = noteText.trim(),
                        waistCm = parsedWaistCm
                    )
                    onSave(item)
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = CoreColors.Grayscale00
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = if (editingEntry == null) "Save weight" else "Update weight",
                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun WaistOptionalInputSection(
    expanded: Boolean,
    waistText: String,
    useInches: Boolean,
    heightCm: Double,
    accent: Color,
    fieldColors: androidx.compose.material3.TextFieldColors,
    onToggleExpanded: (Boolean) -> Unit,
    onWaistTextChange: (String) -> Unit,
    onSwitchUnit: (Boolean) -> Unit
) {
    val cs = LedgeKitDesign.colors
    if (!expanded) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = cs.surfaceSecondary,
            border = BorderStroke(1.dp, cs.borderPrimary),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggleExpanded(true) }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Add waist measurement (optional)",
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Hidden on main screen • Visible in Insights",
                        color = cs.textTertiary,
                        fontSize = LedgeKitTextStyles.Micro.fontSize
                    )
                }
            }
        }
    }

    AnimatedVisibility(visible = expanded) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = cs.surfacePrimarySubtle,
            border = BorderStroke(1.dp, cs.borderPrimary),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (useInches) "Waist (in) • optional" else "Waist (cm) • optional",
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Private • Shown only in Insights",
                            color = cs.textTertiary,
                            fontSize = LedgeKitTextStyles.Micro.fontSize
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        WaistUnitPillSwitch(
                            useInches = useInches,
                            accent = accent,
                            onSwitchUnit = onSwitchUnit
                        )
                        Text(
                            text = "Hide",
                            color = cs.textTertiary,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clickable { onToggleExpanded(false) }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = waistText,
                    onValueChange = onWaistTextChange,
                    placeholder = {
                        Text(
                            text = if (useInches) "e.g. 34.5" else "e.g. 88.0",
                            color = cs.textTertiary
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )

                val liveCm = waistText.toDoubleOrNull()?.let {
                    if (useInches) WeightTrackerStore.inchesToCm(it) else it
                }
                val liveWhtr = WeightTrackerStore.computeWaistToHeightRatio(liveCm, heightCm)
                if (liveWhtr != null) {
                    val isHealthy = liveWhtr < 0.50
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isHealthy) cs.surfaceSuccessSubtle else cs.surfaceWarningSubtle
                    ) {
                        Text(
                            text = String.format(
                                Locale.US,
                                "Waist-to-Height: %.2f • %s",
                                liveWhtr,
                                if (isHealthy) "Healthy (< 0.50)" else "Target < 0.50"
                            ),
                            color = if (isHealthy) cs.textSuccess else cs.textWarning,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun WaistUnitPillSwitch(
    useInches: Boolean,
    accent: Color,
    onSwitchUnit: (Boolean) -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = cs.surfaceSecondary,
        border = BorderStroke(1.dp, cs.borderPrimary)
    ) {
        Row(modifier = Modifier.padding(2.dp)) {
            listOf("in" to true, "cm" to false).forEach { (label, inchesFlag) ->
                val selected = useInches == inchesFlag
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (selected) accent else Color.Transparent,
                    modifier = Modifier.clickable { onSwitchUnit(inchesFlag) }
                ) {
                    Text(
                        text = label,
                        color = if (selected) CoreColors.Grayscale00 else cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}
