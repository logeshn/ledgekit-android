package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.theme.LedgeKitDesign

import com.ledgekit.app.ui.theme.D3Colors

import kotlinx.coroutines.launch
import android.app.DatePickerDialog
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.AutoBackupFrequency
import com.ledgekit.app.data.SpendAlertManager
import com.ledgekit.app.data.WeightEntry
import com.ledgekit.app.data.WeightPersonProfile
import com.ledgekit.app.data.WeightTrackerSnapshot
import com.ledgekit.app.data.WeightTrackerStore
import com.ledgekit.app.ui.components.FeatureWalkthroughDialog
import com.ledgekit.app.ui.components.WalkthroughPrefs
import com.ledgekit.app.ui.components.WalkthroughStep
import com.ledgekit.app.data.DateTimeFormatters
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Composable
internal fun PersonProfileDialog(
    title: String,
    initialProfile: WeightPersonProfile,
    canDelete: Boolean,
    onDismiss: () -> Unit,
    onSave: (WeightPersonProfile) -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    var name by remember(initialProfile) { mutableStateOf(initialProfile.name) }
    var useFeetInches by remember { mutableStateOf(false) }
    var heightCmStr by remember(initialProfile) {
        mutableStateOf(if (initialProfile.heightCm > 0.0) String.format(Locale.US, "%.0f", initialProfile.heightCm) else "")
    }
    var feetStr by remember(initialProfile) {
        mutableStateOf(
            if (initialProfile.heightCm > 0.0) {
                ((initialProfile.heightCm / 2.54) / 12.0).toInt().toString()
            } else ""
        )
    }
    var inchesStr by remember(initialProfile) {
        mutableStateOf(
            if (initialProfile.heightCm > 0.0) {
                String.format(Locale.US, "%.0f", (initialProfile.heightCm / 2.54) % 12.0)
            } else ""
        )
    }
    var goalWeightStr by remember(initialProfile) {
        mutableStateOf(if (initialProfile.goalWeightKg > 0.0) String.format(Locale.US, "%.1f", initialProfile.goalWeightKg) else "")
    }
    var ageStr by remember(initialProfile) {
        mutableStateOf(if (initialProfile.age > 0) initialProfile.age.toString() else "")
    }
    var gender by remember(initialProfile) { mutableStateOf(initialProfile.gender) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = D3Colors.DarkBgCard,
        titleContentColor = D3Colors.DarkTextPrimary,
        textContentColor = D3Colors.DarkTextSecondary,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name (e.g., Me, Spouse, Mom)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Height (for BMI)", color = LedgeKitDesign.colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("cm" to false, "ft / in" to true).forEach { (label, isFt) ->
                            val sel = useFeetInches == isFt
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (sel) D3Colors.SignalPrimary else D3Colors.DarkBgElevated,
                                modifier = Modifier.clickable { useFeetInches = isFt }
                            ) {
                                Text(
                                    text = label,
                                    color = if (sel) Color.White else LedgeKitDesign.colors.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                if (!useFeetInches) {
                    OutlinedTextField(
                        value = heightCmStr,
                        onValueChange = { heightCmStr = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Height (cm, e.g. 172)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = feetStr,
                            onValueChange = { feetStr = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Feet (e.g. 5)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = inchesStr,
                            onValueChange = { inchesStr = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("Inches (e.g. 8)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = goalWeightStr,
                        onValueChange = { goalWeightStr = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Goal kg (opt)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = ageStr,
                        onValueChange = { ageStr = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Age (opt)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Male", "Female", "Other").forEach { g ->
                        val sel = gender.equals(g, ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = if (sel) com.ledgekit.app.ui.components.TactileVelocityTokens.royalBlueCta else com.ledgekit.app.ui.theme.LedgeKitDesign.colors.surfaceSecondary,
                            modifier = Modifier.clickable { gender = if (sel) "" else g }
                        ) {
                            Text(
                                text = g,
                                color = if (sel) Color.White else LedgeKitDesign.colors.textPrimary,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = name.trim()
                    if (cleanName.isBlank()) {
                        Toast.makeText(context, "Enter a name", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    val resolvedCm = if (useFeetInches) {
                        val ft = (feetStr.toIntOrNull() ?: 0).coerceIn(0, 9)
                        val inc = (inchesStr.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0).coerceIn(0.0, 11.99)
                        if (ft > 0) WeightTrackerStore.feetInchesToCm(ft, inc) else 0.0
                    } else {
                        (heightCmStr.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0).coerceIn(0.0, 280.0)
                    }
                    onSave(
                        WeightPersonProfile(
                            name = cleanName,
                            heightCm = resolvedCm.coerceIn(0.0, 280.0),
                            goalWeightKg = (goalWeightStr.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0).coerceIn(0.0, 400.0),
                            age = (ageStr.toIntOrNull() ?: 0).coerceAtLeast(0),
                            gender = gender
                        )
                    )
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (canDelete) {
                    TextButton(onClick = onDelete) {
                        Text("Delete", color = Color(0xFFFB7185))
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
internal fun WeightStatChip(
    label: String,
    valueKg: Double?,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = D3Colors.DarkBgElevated,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, color = Color(0xFF64748B), fontSize = 10.sp)
            Spacer(Modifier.height(2.dp))
            Text(
                text = valueKg?.let { String.format(Locale.US, "%.1f", it) } ?: "—",
                color = D3Colors.DarkTextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
