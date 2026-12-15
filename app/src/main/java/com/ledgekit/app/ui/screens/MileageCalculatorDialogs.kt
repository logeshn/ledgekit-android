package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.theme.D3Colors

import kotlinx.coroutines.launch
import android.widget.Toast
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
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
import com.ledgekit.app.data.LedgerQueries
import com.ledgekit.app.data.FuelEntryMetrics
import com.ledgekit.app.data.FuelFillEntry
import com.ledgekit.app.data.MileageStore
import com.ledgekit.app.data.OdometerCandidate
import com.ledgekit.app.data.OdometerScanResult
import com.ledgekit.app.data.OdometerScanner
import com.ledgekit.app.data.SpeedometerMode
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.VehicleProfile
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.components.FeatureWalkthroughDialog
import com.ledgekit.app.ui.components.WalkthroughPrefs
import com.ledgekit.app.ui.components.WalkthroughStep
import com.ledgekit.app.ui.components.formatDateWithYear
import com.ledgekit.app.ui.components.formatINR
import java.util.Locale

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
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Picked Odometer Reading", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                Text(
                    text = if (result.detectedAnalogDial) "Analog speedometer dial detected" else "Digital / cluster meter detected",
                    fontSize = 11.sp,
                    color = Color(0xFF94A3B8)
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Big Detected KM preview card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = D3Colors.DarkBgElevated,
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
                            color = Color(0xFF6EE7B7),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${parsedKm ?: resolvedKm} km",
                            color = D3Colors.DarkTextPrimary,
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
                            color = Color(0xFF94A3B8),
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
                    suffix = { Text("km", color = Color(0xFF94A3B8), fontSize = 12.sp) },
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
                                color = Color(0xFF94A3B8)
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
                        Text("Other numbers found in photo:", fontSize = 11.sp, color = Color(0xFF94A3B8))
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
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = D3Colors.DarkBgCard,
        border = BorderStroke(0.8.dp, D3Colors.DarkBorderStrong),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, color = Color(0xFF94A3B8), fontSize = 11.sp)
            Text(value, color = accent, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = Color(0xFF64748B), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
