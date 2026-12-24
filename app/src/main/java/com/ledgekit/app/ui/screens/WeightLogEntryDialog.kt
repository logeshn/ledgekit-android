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
                    val item = (editingEntry ?: WeightEntry(
                        personName = selectedPerson,
                        dateMillis = pickedDateMillis,
                        weightKg = w
                    )).copy(
                        personName = selectedPerson,
                        dateMillis = pickedDateMillis,
                        weightKg = w,
                        note = noteText.trim()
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
