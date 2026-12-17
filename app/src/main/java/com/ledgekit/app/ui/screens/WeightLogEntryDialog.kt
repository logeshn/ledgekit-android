package com.ledgekit.app.ui.screens

import android.app.DatePickerDialog
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.WeightEntry
import com.ledgekit.app.data.WeightPersonProfile
import com.ledgekit.app.data.WeightTrackerStore
import com.ledgekit.app.ui.theme.D3Colors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

@Composable
internal fun WeightLogEntryDialog(
    selectedPerson: String,
    selectedProfile: WeightPersonProfile,
    editingEntry: WeightEntry?,
    onSave: (WeightEntry) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var weightText by remember(editingEntry) {
        mutableStateOf(editingEntry?.weightKg?.let { String.format(Locale.US, "%.1f", it) } ?: "")
    }
    var pickedDateMillis by remember(editingEntry) {
        mutableLongStateOf(editingEntry?.dateMillis ?: System.currentTimeMillis())
    }
    var noteText by remember(editingEntry) { mutableStateOf(editingEntry?.note ?: "") }
    val liveW = weightText.toDoubleOrNull()
    val liveBmi = WeightTrackerStore.computeBmi(liveW, selectedProfile.heightCm)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = D3Colors.DarkBgCard,
        titleContentColor = D3Colors.DarkTextPrimary,
        textContentColor = D3Colors.DarkTextSecondary,
        title = {
            Text(
                text = if (editingEntry == null) "Log Weight ($selectedPerson)" else "Edit Entry ($selectedPerson)",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = weightText,
                    onValueChange = { weightText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Weight (kg)") },
                    placeholder = { Text("e.g., 72.5") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )

                if (liveBmi != null) {
                    Text(
                        text = String.format(Locale.US, "BMI: %.1f (%s)", liveBmi.bmi, liveBmi.category),
                        color = LedgeKitDesign.colors.textSuccess,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = D3Colors.DarkBgElevated,
                    border = BorderStroke(1.dp, D3Colors.DarkBorderStrong),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val zone = ZoneId.systemDefault()
                            val current = Instant.ofEpochMilli(pickedDateMillis).atZone(zone).toLocalDate()
                            DatePickerDialog(
                                context,
                                { _, y, m, d ->
                                    pickedDateMillis = LocalDate.of(y, m + 1, d)
                                        .atTime(8, 0)
                                        .atZone(zone)
                                        .toInstant()
                                        .toEpochMilli()
                                },
                                current.year,
                                current.monthValue - 1,
                                current.dayOfMonth
                            ).show()
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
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
                                tint = LedgeKitDesign.colors.textInfo,
                                modifier = Modifier.size(18.dp)
                            )
                            Text("Date", color = LedgeKitDesign.colors.textSecondary, fontSize = 13.sp)
                        }
                        Text(
                            DateTimeFormatters.formatDayMonthYear(pickedDateMillis),
                            color = D3Colors.DarkTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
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
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
