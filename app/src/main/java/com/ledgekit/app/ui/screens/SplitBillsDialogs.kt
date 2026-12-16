package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.theme.LedgeKitDesign

import com.ledgekit.app.data.Money
import com.ledgekit.app.ui.theme.D3Colors

import kotlinx.coroutines.launch
import android.app.DatePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.SplitBillsStore
import com.ledgekit.app.data.SplitExpenseItem
import com.ledgekit.app.data.SplitGroup
import com.ledgekit.app.data.SplitSettlementRecord
import com.ledgekit.app.data.SuggestedTransfer
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.components.FeatureWalkthroughDialog
import com.ledgekit.app.ui.components.WalkthroughPrefs
import com.ledgekit.app.ui.components.WalkthroughStep
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import com.ledgekit.app.data.DateTimeFormatters
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@Composable
internal fun CreateSplitGroupDialog(
    onDismiss: () -> Unit,
    onCreate: (SplitGroup) -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var members by remember { mutableStateOf(listOf("You")) }
    var newPersonName by remember { mutableStateOf("") }
    var upiId by remember { mutableStateOf("") }

    fun addPersonNow() {
        val clean = newPersonName.trim()
        if (clean.isBlank()) return
        if (members.any { it.equals(clean, ignoreCase = true) }) {
            Toast.makeText(context, "$clean is already added", Toast.LENGTH_SHORT).show()
            return
        }
        members = members + clean
        newPersonName = ""
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = D3Colors.DarkBgCard,
        titleContentColor = D3Colors.DarkTextPrimary,
        textContentColor = D3Colors.DarkTextSecondary,
        title = { Text("Create Split Group", fontWeight = FontWeight.Bold) },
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
                    label = { Text("Group / Trip Name (e.g., Ooty Trip)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("People in Group (${members.size})", color = LedgeKitDesign.colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)

                // Added people chips with remove button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    members.forEach { person ->
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = D3Colors.DarkBgElevated,
                            border = BorderStroke(1.dp, D3Colors.DarkBorderStrong)
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(person, color = D3Colors.DarkTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                if (members.size > 1) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove $person",
                                        tint = LedgeKitDesign.colors.textSecondary,
                                        modifier = Modifier
                                            .size(15.dp)
                                            .clickable { members = members.filterNot { it == person } }
                                    )
                                }
                            }
                        }
                    }
                }

                // Add Person input + button (no comma-separated typing needed)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newPersonName,
                        onValueChange = { newPersonName = it },
                        label = { Text("Person name") },
                        placeholder = { Text("e.g., Dhileep") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { addPersonNow() },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = D3Colors.SignalPrimary)
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add", fontWeight = FontWeight.Bold)
                    }
                }

                OutlinedTextField(
                    value = upiId,
                    onValueChange = { upiId = it },
                    label = { Text("Your UPI ID (optional, for pay button)") },
                    placeholder = { Text("name@upi") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalMembers = if (newPersonName.trim().isNotBlank() && members.none { it.equals(newPersonName.trim(), ignoreCase = true) }) {
                        members + newPersonName.trim()
                    } else {
                        members
                    }
                    if (name.isBlank() || finalMembers.size < 2) {
                        Toast.makeText(context, "Enter a group name and add at least 2 people", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    onCreate(
                        SplitGroup(
                            name = name.trim(),
                            members = finalMembers,
                            upiId = upiId.trim()
                        )
                    )
                }
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun AddPersonToGroupDialog(
    existingMembers: List<String>,
    onDismiss: () -> Unit,
    onAddPerson: (String) -> Unit
) {
    val context = LocalContext.current
    var personName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = D3Colors.DarkBgCard,
        titleContentColor = D3Colors.DarkTextPrimary,
        textContentColor = D3Colors.DarkTextSecondary,
        title = { Text("Add Person", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Add someone new to split expenses with in this group.", color = LedgeKitDesign.colors.textSecondary, fontSize = 12.sp)
                OutlinedTextField(
                    value = personName,
                    onValueChange = { personName = it },
                    label = { Text("Name") },
                    placeholder = { Text("e.g., Karthik") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clean = personName.trim()
                    when {
                        clean.isBlank() -> Toast.makeText(context, "Enter a person's name", Toast.LENGTH_SHORT).show()
                        existingMembers.any { it.equals(clean, ignoreCase = true) } ->
                            Toast.makeText(context, "$clean is already in this group", Toast.LENGTH_SHORT).show()
                        else -> onAddPerson(clean)
                    }
                }
            ) {
                Text("Add Person")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

internal enum class SplitMode(val label: String) {
    EQUAL("Equal"),
    EXACT("Exact"),
    PERCENT("Percent %")
}

@Composable
internal fun AddSplitExpenseDialog(
    group: SplitGroup,
    currencySymbol: String = "₹",
    onDismiss: () -> Unit,
    onSave: (SplitExpenseItem) -> Unit
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var selectedDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var paidBy by remember { mutableStateOf(group.members.firstOrNull() ?: "You") }
    var splitMode by remember { mutableStateOf(SplitMode.EQUAL) }
    var selectedMembers by remember { mutableStateOf(group.members.toSet()) }
    var exactInputs by remember(group.members) {
        mutableStateOf(group.members.associateWith { "" })
    }
    var percentInputs by remember(group.members) {
        val equalPct = if (group.members.isNotEmpty()) 100.0 / group.members.size else 100.0
        mutableStateOf(group.members.associateWith { String.format(Locale.US, "%.1f", equalPct) })
    }

    val totalAmount = amountText.toDoubleOrNull() ?: 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = D3Colors.DarkBgCard,
        titleContentColor = D3Colors.DarkTextPrimary,
        textContentColor = D3Colors.DarkTextSecondary,
        title = { Text("Add Shared Expense", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("What was it for? (e.g., Hotel, Fuel, Dinner)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Total Amount ($currencySymbol)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )

                // Calendar Date Picker row
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = D3Colors.DarkBgElevated,
                    border = BorderStroke(1.dp, D3Colors.DarkBorderSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val zone = ZoneId.systemDefault()
                            val current = Instant.ofEpochMilli(selectedDateMillis).atZone(zone).toLocalDate()
                            DatePickerDialog(
                                context,
                                { _, y, m, d ->
                                    selectedDateMillis = LocalDate.of(y, m + 1, d)
                                        .atTime(12, 0)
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
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = null,
                                tint = D3Colors.SignalBright,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = DateTimeFormatters.formatDayMonthYear(selectedDateMillis),
                                color = D3Colors.DarkTextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "Change Date",
                            color = D3Colors.SignalBright,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Text("Paid By", color = LedgeKitDesign.colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    group.members.forEach { m ->
                        val sel = paidBy == m
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = if (sel) D3Colors.SignalPrimary else D3Colors.DarkBgElevated,
                            modifier = Modifier.clickable { paidBy = m }
                        ) {
                            Text(
                                text = m,
                                color = if (sel) Color.White else D3Colors.DarkTextSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Split Method Tabs: Equal | Exact ₹ | Percent %
                Text("How to Split", color = LedgeKitDesign.colors.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SplitMode.entries.forEach { mode ->
                        val sel = splitMode == mode
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (sel) Color(0xFF10B981) else D3Colors.DarkBgElevated,
                            border = BorderStroke(1.dp, if (sel) Color(0xFF34D399) else D3Colors.DarkBorderSubtle),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { splitMode = mode }
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.label,
                                    color = if (sel) Color(0xFF052E16) else D3Colors.DarkTextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                when (splitMode) {
                    SplitMode.EQUAL -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (totalAmount > 0.0 && selectedMembers.isNotEmpty()) {
                                    "$currencySymbol${String.format(Locale.US, "%.2f", totalAmount / selectedMembers.size)} / person"
                                } else {
                                    "Select people to include"
                                },
                                color = LedgeKitDesign.colors.textSuccess,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (selectedMembers.size == group.members.size) "All selected" else "Select All",
                                color = D3Colors.SignalBright,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable { selectedMembers = group.members.toSet() }
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            group.members.forEach { m ->
                                val sel = m in selectedMembers
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (sel) Color(0xFF10B981).copy(alpha = 0.14f) else D3Colors.DarkBgElevated,
                                    border = BorderStroke(1.dp, if (sel) Color(0xFF10B981) else D3Colors.DarkBorderSubtle),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedMembers = if (sel && selectedMembers.size > 1) {
                                                selectedMembers - m
                                            } else {
                                                selectedMembers + m
                                            }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (sel) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                                contentDescription = null,
                                                tint = if (sel) LedgeKitDesign.colors.textSuccess else Color(0xFF64748B),
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(m, color = D3Colors.DarkTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                        }
                                        val share = if (sel && totalAmount > 0.0 && selectedMembers.isNotEmpty()) {
                                            totalAmount / selectedMembers.size
                                        } else 0.0
                                        Text(
                                            text = if (sel) "$currencySymbol${String.format(Locale.US, "%.0f", share)}" else "Skipped",
                                            color = if (sel) LedgeKitDesign.colors.textSuccess else Color(0xFF64748B),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    SplitMode.EXACT -> {
                        val assigned = group.members.sumOf { (exactInputs[it]?.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0) }
                        val remaining = totalAmount - assigned
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Assigned $currencySymbol${String.format(Locale.US, "%.0f", assigned)} / $currencySymbol${String.format(Locale.US, "%.0f", totalAmount)}",
                                color = if (abs(remaining) <= 0.5 && totalAmount > 0.0) LedgeKitDesign.colors.textSuccess else LedgeKitDesign.colors.textWarning,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (abs(remaining) <= 0.5) "✓ Balanced" else "Left: $currencySymbol${String.format(Locale.US, "%.0f", remaining)}",
                                color = if (abs(remaining) <= 0.5) LedgeKitDesign.colors.textSuccess else Color(0xFFFB7185),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            group.members.forEach { m ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(m, color = D3Colors.DarkTextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                    OutlinedTextField(
                                        value = exactInputs[m] ?: "",
                                        onValueChange = { v ->
                                            exactInputs = exactInputs + (m to v.filter { ch -> ch.isDigit() || ch == '.' })
                                        },
                                        placeholder = { Text("0") },
                                        prefix = { Text(currencySymbol) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.width(120.dp)
                                    )
                                }
                            }
                        }
                    }

                    SplitMode.PERCENT -> {
                        val totalPct = group.members.sumOf { (percentInputs[it]?.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0) }
                        val remPct = 100.0 - totalPct
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Total: ${String.format(Locale.US, "%.1f", totalPct)}%",
                                color = if (abs(remPct) <= 0.5) LedgeKitDesign.colors.textSuccess else LedgeKitDesign.colors.textWarning,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (abs(remPct) <= 0.5) "✓ 100% matched" else "${String.format(Locale.US, "%.1f", remPct)}% left",
                                color = if (abs(remPct) <= 0.5) LedgeKitDesign.colors.textSuccess else Color(0xFFFB7185),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            group.members.forEach { m ->
                                val pct = (percentInputs[m]?.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                                val rupeePreview = totalAmount * pct / 100.0
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(m, color = D3Colors.DarkTextPrimary, fontSize = 13.sp)
                                        if (totalAmount > 0.0) {
                                            Text(
                                                text = "$currencySymbol${String.format(Locale.US, "%.0f", rupeePreview)}",
                                                color = LedgeKitDesign.colors.textSecondary,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                    OutlinedTextField(
                                        value = percentInputs[m] ?: "",
                                        onValueChange = { v ->
                                            percentInputs = percentInputs + (m to v.filter { ch -> ch.isDigit() || ch == '.' })
                                        },
                                        placeholder = { Text("0") },
                                        suffix = { Text("%") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.width(110.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (title.isBlank() || !Money.isValidAmount(amt)) {
                        Toast.makeText(context, "Enter description and valid amount", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    when (splitMode) {
                        SplitMode.EQUAL -> {
                            if (selectedMembers.isEmpty()) {
                                Toast.makeText(context, "Select at least 1 person", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            onSave(
                                SplitExpenseItem(
                                    title = title.trim(),
                                    amount = amt,
                                    paidBy = paidBy,
                                    dateMillis = selectedDateMillis,
                                    splitAmong = selectedMembers.toList()
                                )
                            )
                        }
                        SplitMode.EXACT -> {
                            val shares = group.members.associateWith {
                                (exactInputs[it]?.toDoubleOrNull()?.takeIf { v -> v.isFinite() } ?: 0.0).coerceAtLeast(0.0)
                            }.filterValues { it > 0.0 }
                            val sum = shares.values.sum()
                            if (shares.isEmpty() || abs(sum - amt) > 1.0) {
                                Toast.makeText(
                                    context,
                                    "Exact amounts ($currencySymbol${String.format(Locale.US, "%.0f", sum)}) must match total ($currencySymbol${String.format(Locale.US, "%.0f", amt)})",
                                    Toast.LENGTH_SHORT
                                ).show()
                                return@Button
                            }
                            onSave(
                                SplitExpenseItem(
                                    title = title.trim(),
                                    amount = amt,
                                    paidBy = paidBy,
                                    dateMillis = selectedDateMillis,
                                    splitAmong = shares.keys.toList(),
                                    customShares = shares
                                )
                            )
                        }
                        SplitMode.PERCENT -> {
                            val pcts = group.members.associateWith {
                                (percentInputs[it]?.toDoubleOrNull()?.takeIf { v -> v.isFinite() } ?: 0.0).coerceAtLeast(0.0)
                            }.filterValues { it > 0.0 }
                            val pctSum = pcts.values.sum()
                            if (pcts.isEmpty() || abs(pctSum - 100.0) > 0.5) {
                                Toast.makeText(
                                    context,
                                    "Percentages (${String.format(Locale.US, "%.1f", pctSum)}%) must add up to 100%",
                                    Toast.LENGTH_SHORT
                                ).show()
                                return@Button
                            }
                            val shares = pcts.mapValues { (_, p) -> amt * (p / 100.0) }
                            onSave(
                                SplitExpenseItem(
                                    title = title.trim(),
                                    amount = amt,
                                    paidBy = paidBy,
                                    dateMillis = selectedDateMillis,
                                    splitAmong = shares.keys.toList(),
                                    customShares = shares
                                )
                            )
                        }
                    }
                }
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun SettleTransferDialog(
    groupName: String,
    transfer: SuggestedTransfer,
    currencySymbol: String = "₹",
    wallets: List<WalletEntity>,
    defaultWalletId: Long,
    onDismiss: () -> Unit,
    onConfirm: (syncToWallet: Boolean, walletId: Long) -> Unit
) {
    val involvesYou = transfer.from.equals("You", ignoreCase = true) || transfer.to.equals("You", ignoreCase = true)
    var syncToWallet by remember { mutableStateOf(involvesYou) }
    var chosenWalletId by remember { mutableLongStateOf(defaultWalletId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = D3Colors.DarkBgCard,
        titleContentColor = D3Colors.DarkTextPrimary,
        textContentColor = D3Colors.DarkTextSecondary,
        title = { Text("Settle $currencySymbol${String.format(Locale.US, "%.0f", transfer.amount)}", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("${transfer.from} pays ${transfer.to} for $groupName.", color = D3Colors.DarkTextSecondary, fontSize = 13.sp)
                if (involvesYou) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Sync to Main Wallet", color = D3Colors.DarkTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (transfer.to.equals("You", ignoreCase = true)) "Logs $currencySymbol${String.format(Locale.US, "%.0f", transfer.amount)} as Income" else "Logs $currencySymbol${String.format(Locale.US, "%.0f", transfer.amount)} as Expense",
                                color = LedgeKitDesign.colors.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                        Switch(checked = syncToWallet, onCheckedChange = { syncToWallet = it })
                    }
                    if (syncToWallet && wallets.isNotEmpty()) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            wallets.forEach { w ->
                                val sel = chosenWalletId == w.id
                                Surface(
                                    shape = RoundedCornerShape(99.dp),
                                    color = if (sel) Color(0xFF10B981) else D3Colors.DarkBgElevated,
                                    modifier = Modifier.clickable { chosenWalletId = w.id }
                                ) {
                                    Text(
                                        text = w.name,
                                        color = if (sel) Color(0xFF052E16) else D3Colors.DarkTextSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(syncToWallet && involvesYou, chosenWalletId) }) {
                Text("Confirm Settlement")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun ShareSplitDialog(
    group: SplitGroup,
    currencySymbol: String = "₹",
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val shareScope = rememberCoroutineScope()
    var viewerBaseUrl by remember { mutableStateOf(SplitBillsStore.getViewerBaseUrl(context)) }
    val webShareUrl = remember(group, viewerBaseUrl) {
        SplitBillsStore.buildWebShareUrl(group, viewerBaseUrl)
    }
    val whatsAppText = remember(group, webShareUrl) {
        SplitBillsStore.buildWhatsAppShareText(group, webShareUrl, currencySymbol)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = D3Colors.DarkBgCard,
        titleContentColor = D3Colors.DarkTextPrimary,
        textContentColor = D3Colors.DarkTextSecondary,
        title = { Text("Share '${group.name}'", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Friends can view this split privately in any browser (zero server — all data is compressed inside the link) or open the offline HTML summary card.",
                    color = LedgeKitDesign.colors.textSecondary,
                    fontSize = 12.sp
                )

                OutlinedTextField(
                    value = viewerBaseUrl,
                    onValueChange = {
                        viewerBaseUrl = it
                        SplitBillsStore.setViewerBaseUrl(context, it)
                    },
                    label = { Text("Web Viewer URL (GitHub Pages split.html)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "${group.name} — Split Bill Summary")
                            putExtra(Intent.EXTRA_TEXT, whatsAppText)
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Share Split Summary & Link"))
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = Color(0xFF052E16), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share WhatsApp Summary + Link", color = Color(0xFF052E16), fontWeight = FontWeight.ExtraBold)
                }

                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("LedgeKit Split Link", webShareUrl))
                        Toast.makeText(context, "Shareable link copied!", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copy Web Link Only")
                }

                OutlinedButton(
                    onClick = {
                        shareScope.launch {
                            runCatching {
                                val htmlFile = withContext(Dispatchers.IO) {
                                    val dir = File(context.cacheDir, "split_shares").apply { mkdirs() }
                                    val safeName = group.name.replace(Regex("[^A-Za-z0-9_-]"), "_").take(30).ifBlank { "split" }
                                    val f = File(dir, "${safeName}_summary.html")
                                    f.writeText(SplitBillsStore.buildStandaloneHtmlReport(group, currencySymbol))
                                    f
                                }
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", htmlFile)
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/html"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    putExtra(Intent.EXTRA_SUBJECT, "${group.name} — Split Summary")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share Offline HTML Card"))
                            }.onFailure { err ->
                                Toast.makeText(context, "Export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share Offline HTML Card (No Hosting Needed)")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
internal fun ImportSplitLinkDialog(
    onDismiss: () -> Unit,
    onImport: (SplitGroup) -> Unit
) {
    val context = LocalContext.current
    var linkText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = D3Colors.DarkBgCard,
        titleContentColor = D3Colors.DarkTextPrimary,
        textContentColor = D3Colors.DarkTextSecondary,
        title = { Text("Import Split Link", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Paste a shared LedgeKit split link (https://.../split.html#... or ledgekit://split?d=...) to import the group.",
                    color = LedgeKitDesign.colors.textSecondary,
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = linkText,
                    onValueChange = { linkText = it },
                    label = { Text("Paste link here") },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val decoded = SplitBillsStore.decodeSharePayload(linkText)
                    if (decoded == null) {
                        Toast.makeText(context, "Invalid split link", Toast.LENGTH_SHORT).show()
                    } else {
                        onImport(decoded)
                    }
                }
            ) {
                Text("Import")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
