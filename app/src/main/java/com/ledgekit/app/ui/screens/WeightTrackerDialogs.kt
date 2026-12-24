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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.ledgekit.app.data.WeightPersonProfile
import com.ledgekit.app.data.WeightTrackerStore
import com.ledgekit.app.ui.components.CategoryIconBadge
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import java.util.Locale
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape

@OptIn(ExperimentalMaterial3Api::class)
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
    val cs = LedgeKitDesign.colors
    val accent = TactileVelocityTokens.royalBlueCta
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember(initialProfile) { mutableStateOf(initialProfile.name) }
    var useFeetInches by remember { mutableStateOf(false) }
    var heightCmStr by remember(initialProfile) {
        mutableStateOf(
            if (initialProfile.heightCm > 0.0) String.format(Locale.US, "%.0f", initialProfile.heightCm) else ""
        )
    }
    var feetStr by remember(initialProfile) {
        mutableStateOf(
            if (initialProfile.heightCm > 0.0) {
                ((initialProfile.heightCm / 2.54) / 12.0).toInt().toString()
            } else {
                ""
            }
        )
    }
    var inchesStr by remember(initialProfile) {
        mutableStateOf(
            if (initialProfile.heightCm > 0.0) {
                String.format(Locale.US, "%.0f", (initialProfile.heightCm / 2.54) % 12.0)
            } else {
                ""
            }
        )
    }
    var goalWeightStr by remember(initialProfile) {
        mutableStateOf(
            if (initialProfile.goalWeightKg > 0.0) String.format(Locale.US, "%.1f", initialProfile.goalWeightKg) else ""
        )
    }
    var ageStr by remember(initialProfile) {
        mutableStateOf(if (initialProfile.age > 0) initialProfile.age.toString() else "")
    }
    var gender by remember(initialProfile) { mutableStateOf(initialProfile.gender) }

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
                        iconKey = "pack:heart_pulse",
                        fallbackEmoji = "❤️",
                        size = 34.dp
                    )
                    Text(
                        text = title,
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Title2.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = cs.textSecondary)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Name", color = cs.textSecondary, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text("e.g. Me, Spouse, Mom", color = cs.textTertiary) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Height (for BMI)", color = cs.textSecondary, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("cm" to false, "ft / in" to true).forEach { (label, isFt) ->
                        val sel = useFeetInches == isFt
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (sel) accent else cs.surfaceSecondary,
                            modifier = Modifier.clickable { useFeetInches = isFt }
                        ) {
                            Text(
                                text = label,
                                color = if (sel) CoreColors.Grayscale00 else cs.textSecondary,
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            if (!useFeetInches) {
                OutlinedTextField(
                    value = heightCmStr,
                    onValueChange = { heightCmStr = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    placeholder = { Text("Height in cm (e.g. 172)", color = cs.textTertiary) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = feetStr,
                        onValueChange = { feetStr = it.filter { ch -> ch.isDigit() } },
                        placeholder = { Text("Feet (e.g. 5)", color = cs.textTertiary) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = inchesStr,
                        onValueChange = { inchesStr = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        placeholder = { Text("Inches (e.g. 8)", color = cs.textTertiary) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Goal weight (kg)", color = cs.textSecondary, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = goalWeightStr,
                        onValueChange = { goalWeightStr = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        placeholder = { Text("Optional", color = cs.textTertiary) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Column(
                    modifier = Modifier.weight(0.8f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Age", color = cs.textSecondary, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = ageStr,
                        onValueChange = { ageStr = it.filter { ch -> ch.isDigit() } },
                        placeholder = { Text("Opt", color = cs.textTertiary) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Gender (optional)", color = cs.textSecondary, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Male", "Female", "Other").forEach { g ->
                        val sel = gender.equals(g, ignoreCase = true)
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (sel) accent else cs.surfaceSecondary,
                            modifier = Modifier.clickable { gender = if (sel) "" else g }
                        ) {
                            Text(
                                text = g,
                                color = if (sel) CoreColors.Grayscale00 else cs.textSecondary,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(2.dp))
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
                Text("Save profile", fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
            }

            if (canDelete) {
                TextButton(
                    onClick = onDelete,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                    colors = ledgeKitTextButtonColors(),
                    shape = LedgeKitButtonShape
                ) {
                    Text(
                        text = "Delete profile",
                        color = cs.textError,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
internal fun WeightStatTile(
    label: String,
    valueText: String,
    modifier: Modifier = Modifier
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = label,
                color = cs.textSecondary,
                fontSize = LedgeKitTextStyles.Micro.fontSize,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = valueText,
                color = cs.textPrimary,
                fontSize = LedgeKitTextStyles.Title2.fontSize,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}
