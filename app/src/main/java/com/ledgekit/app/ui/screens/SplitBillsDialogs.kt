package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.components.LedgeKitInputShape
import com.ledgekit.app.ui.components.ledgeKitOutlinedTextFieldColors

import com.ledgekit.app.ui.components.LedgeKitDatePickerDialog
import com.ledgekit.app.ui.components.LedgeKitModalDialog
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitCategoryColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles

import com.ledgekit.app.data.Money
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.theme.D3Colors

import kotlinx.coroutines.launch
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.ledgekit.app.data.SplitBillsStore
import com.ledgekit.app.data.SplitLiveSyncClient
import com.ledgekit.app.data.SplitExpenseItem
import com.ledgekit.app.data.SplitGroup
import com.ledgekit.app.data.SuggestedTransfer
import com.ledgekit.app.data.WalletEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import com.ledgekit.app.data.DateTimeFormatters
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import com.ledgekit.app.ui.components.ledgeKitOutlinedButtonColors
import com.ledgekit.app.ui.components.ledgeKitPrimaryButtonColors
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape
import com.ledgekit.app.ui.components.ledgeKitSwitchColors

private data class SplitGroupPreset(
    val icon: String,
    val label: String,
    val placeholder: String
)

private val SPLIT_GROUP_PRESETS = listOf(
    SplitGroupPreset("🧳", "Trip", "e.g., Ooty Trip"),
    SplitGroupPreset("🍛", "Food", "e.g., Friday Dinner"),
    SplitGroupPreset("🏠", "Home", "e.g., Flat Expenses"),
    SplitGroupPreset("💼", "Office", "e.g., Team Lunch"),
    SplitGroupPreset("🎉", "Event", "e.g., Birthday Plan")
)

private val UPI_HANDLE_SUGGESTIONS = listOf("@okicici", "@okaxis", "@oksbi", "@ybl")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CreateSplitGroupDialog(
    onDismiss: () -> Unit,
    onCreate: (SplitGroup) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedPreset by remember { mutableStateOf(SPLIT_GROUP_PRESETS.first()) }
    var name by remember { mutableStateOf("") }
    var members by remember { mutableStateOf(listOf("You")) }
    var newPersonName by remember { mutableStateOf("") }
    var upiId by remember { mutableStateOf("") }

    val primary = LedgeKitDesign.colors.actionPrimary
    val avatarColors = remember {
        listOf(
            CoreColors.Green500,
            CoreColors.Yellow500,
            CoreColors.Primary400,
            LedgeKitCategoryColors.Pink
        )
    }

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

    fun appendUpiHandle(handle: String) {
        val raw = upiId.trim()
        upiId = when {
            raw.isEmpty() -> "name$handle"
            raw.contains("@") -> raw.substringBefore("@") + handle
            else -> raw + handle
        }
    }

    val pendingPerson = newPersonName.trim()
    val effectiveMemberCount = if (pendingPerson.isNotBlank() &&
        members.none { it.equals(pendingPerson, ignoreCase = true) }
    ) {
        members.size + 1
    } else {
        members.size
    }
    val canCreate = name.isNotBlank() && effectiveMemberCount >= 2

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        contentColor = LedgeKitDesign.colors.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = LedgeKitDesign.colors.borderTertiary) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(selectedPreset.icon, fontSize = LedgeKitTextStyles.Title1.fontSize)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Create Split Group",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = LedgeKitTextStyles.Title2.fontSize,
                        color = LedgeKitDesign.colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Track shared expenses & settle via UPI",
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        color = LedgeKitDesign.colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(LedgeKitDesign.colors.surfaceSecondary)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = LedgeKitDesign.colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Preset Type Pills
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Type",
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = LedgeKitDesign.colors.textSecondary
                    )
                    Text(
                        text = "Optional preset",
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        color = LedgeKitDesign.colors.textSecondary.copy(alpha = 0.75f)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SPLIT_GROUP_PRESETS.forEach { preset ->
                        val active = selectedPreset == preset
                        Surface(
                            onClick = { selectedPreset = preset },
                            shape = RoundedCornerShape(999.dp),
                            color = if (active) primary.copy(alpha = 0.14f) else LedgeKitDesign.colors.surfaceSecondary,
                            border = BorderStroke(
                                1.dp,
                                if (active) primary else LedgeKitDesign.colors.borderPrimary
                            )
                        ) {
                            Text(
                                text = "${preset.icon} ${preset.label}",
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                color = if (active) primary else LedgeKitDesign.colors.textPrimary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            // Group Name
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Group Name",
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    color = LedgeKitDesign.colors.textSecondary
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text(selectedPreset.placeholder) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    trailingIcon = {
                        if (name.isNotEmpty()) {
                            IconButton(onClick = { name = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear name", modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ledgeKitOutlinedTextFieldColors()
                )
            }

            // People in Group
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "People in Group (${members.size})",
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = LedgeKitDesign.colors.textSecondary
                    )
                    Text(
                        text = "Add at least 1 other person",
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        color = LedgeKitDesign.colors.textSecondary.copy(alpha = 0.75f)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    members.forEachIndexed { idx, person ->
                        val isSelf = idx == 0 && person.equals("You", ignoreCase = true)
                        val avColor = if (isSelf) primary else avatarColors[idx % avatarColors.size]
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isSelf) primary.copy(alpha = 0.12f) else LedgeKitDesign.colors.surfaceSecondary,
                            border = BorderStroke(
                                1.dp,
                                if (isSelf) primary.copy(alpha = 0.35f) else LedgeKitDesign.colors.borderPrimary
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 5.dp, end = if (members.size > 1 && !isSelf) 6.dp else 10.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(avColor),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = person.trim().firstOrNull()?.uppercase() ?: "?",
                                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        color = CoreColors.Grayscale00
                                    )
                                }
                                Text(
                                    text = person,
                                    color = if (isSelf) primary else LedgeKitDesign.colors.textPrimary,
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                if (members.size > 1 && !isSelf) {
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newPersonName,
                        onValueChange = { newPersonName = it },
                        placeholder = { Text("Add person name") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { addPersonNow() }),
                        modifier = Modifier.weight(1f),
                        colors = ledgeKitOutlinedTextFieldColors()
                    )
                    FilledTonalButton(
                        onClick = { addPersonNow() },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = primary.copy(alpha = 0.14f),
                            contentColor = primary
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp)
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Add", fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                    }
                }
            }

            // Your UPI ID (Optional)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Your UPI ID",
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = LedgeKitDesign.colors.textSecondary
                    )
                    Text(
                        text = "Optional",
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        color = LedgeKitDesign.colors.textSecondary.copy(alpha = 0.75f)
                    )
                }
                OutlinedTextField(
                    value = upiId,
                    onValueChange = { upiId = it },
                    placeholder = { Text("name@okicici") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = ledgeKitOutlinedTextFieldColors()
                )
                Text(
                    text = "Adds a one-tap Pay button when friends settle up with you.",
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    color = LedgeKitDesign.colors.textSecondary.copy(alpha = 0.8f)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    UPI_HANDLE_SUGGESTIONS.forEach { handle ->
                        Surface(
                            onClick = { appendUpiHandle(handle) },
                            shape = RoundedCornerShape(8.dp),
                            color = Color.Transparent,
                            border = BorderStroke(1.dp, LedgeKitDesign.colors.borderPrimary)
                        ) {
                            Text(
                                text = handle,
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                color = LedgeKitDesign.colors.textSecondary,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Footer Actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, LedgeKitDesign.colors.borderPrimary),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    colors = ledgeKitOutlinedButtonColors()
                ) {
                    Text("Cancel", fontWeight = FontWeight.SemiBold, color = LedgeKitDesign.colors.textSecondary)
                }
                Button(
                    onClick = {
                        val finalMembers = if (pendingPerson.isNotBlank() &&
                            members.none { it.equals(pendingPerson, ignoreCase = true) }
                        ) {
                            members + pendingPerson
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
                    },
                    enabled = canCreate,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1.7f)
                        .height(48.dp),
                    colors = ledgeKitPrimaryButtonColors()
                ) {
                    val label = if (canCreate) {
                        "Create · $effectiveMemberCount people"
                    } else {
                        "Create Group"
                    }
                    Text(label, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
internal fun AddPersonToGroupDialog(
    existingMembers: List<String>,
    onDismiss: () -> Unit,
    onAddPerson: (String) -> Unit
) {
    val context = LocalContext.current
    var personName by remember { mutableStateOf("") }

    LedgeKitModalDialog(
        onDismissRequest = onDismiss,
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        title = { Text("Add Person", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Add someone new to split expenses with in this group.", color = LedgeKitDesign.colors.textSecondary, fontSize = LedgeKitTextStyles.Caption5.fontSize)
                OutlinedTextField(
                    value = personName,
                    onValueChange = { personName = it },
                    label = { Text("Name") },
                    placeholder = { Text("e.g., Karthik") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = LedgeKitInputShape,
                    colors = ledgeKitOutlinedTextFieldColors()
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
                },
                colors = ledgeKitPrimaryButtonColors(),
                shape = LedgeKitButtonShape
            ) {
                Text("Add Person")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("Cancel") }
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
    editingExpense: SplitExpenseItem? = null,
    onDismiss: () -> Unit,
    onSave: (SplitExpenseItem) -> Unit
) {
    val context = LocalContext.current
    val isEditing = editingExpense != null
    var title by remember(editingExpense?.id) { mutableStateOf(editingExpense?.title.orEmpty()) }
    var amountText by remember(editingExpense?.id) {
        mutableStateOf(editingExpense?.amount?.takeIf { it > 0.0 }?.let { Money.formatEditable(it) }.orEmpty())
    }
    var selectedDateMillis by remember(editingExpense?.id) {
        mutableLongStateOf(editingExpense?.dateMillis ?: System.currentTimeMillis())
    }
    var showExpenseDatePicker by remember { mutableStateOf(false) }
    var paidBy by remember(editingExpense?.id, group.members) {
        val initialPayer = editingExpense?.paidBy?.takeIf { it in group.members }
            ?: group.members.firstOrNull()
            ?: "You"
        mutableStateOf(initialPayer)
    }
    var splitMode by remember(editingExpense?.id) {
        mutableStateOf(if (editingExpense?.customShares?.isNotEmpty() == true) SplitMode.EXACT else SplitMode.EQUAL)
    }
    var selectedMembers by remember(editingExpense?.id, group.members) {
        val initialMembers = editingExpense?.splitAmong
            ?.filter { it in group.members }
            ?.toSet()
            ?.takeIf { it.isNotEmpty() }
            ?: group.members.toSet()
        mutableStateOf(initialMembers)
    }
    var exactInputs by remember(editingExpense?.id, group.members) {
        mutableStateOf(
            group.members.associateWith { m ->
                editingExpense?.customShares?.get(m)?.takeIf { it > 0.0 }?.let { Money.formatEditable(it) }.orEmpty()
            }
        )
    }
    var percentInputs by remember(editingExpense?.id, group.members) {
        val initPcts = if (
            editingExpense != null &&
            editingExpense.amount > 0.0 &&
            editingExpense.customShares.isNotEmpty()
        ) {
            group.members.associateWith { m ->
                val share = editingExpense.customShares[m] ?: 0.0
                String.format(Locale.US, "%.1f", (share / editingExpense.amount) * 100.0)
            }
        } else {
            val equalPct = if (group.members.isNotEmpty()) 100.0 / group.members.size else 100.0
            group.members.associateWith { String.format(Locale.US, "%.1f", equalPct) }
        }
        mutableStateOf(initPcts)
    }

    val totalAmount = amountText.toDoubleOrNull() ?: 0.0

    LedgeKitModalDialog(
        onDismissRequest = onDismiss,
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        title = { Text(if (isEditing) "Edit Shared Expense" else "Add Shared Expense", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("What was it for? (e.g., Hotel, Fuel, Dinner)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = LedgeKitInputShape,
                    colors = ledgeKitOutlinedTextFieldColors()
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Total Amount ($currencySymbol)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                    shape = LedgeKitInputShape,
                    colors = ledgeKitOutlinedTextFieldColors()
                )

                if (showExpenseDatePicker) {
                    LedgeKitDatePickerDialog(
                        initialMillis = selectedDateMillis,
                        onSelectDate = { y, m1, d ->
                            val zone = ZoneId.systemDefault()
                            selectedDateMillis = LocalDate.of(y, m1, d)
                                .atTime(12, 0)
                                .atZone(zone)
                                .toInstant()
                                .toEpochMilli()
                            showExpenseDatePicker = false
                        },
                        onDismiss = { showExpenseDatePicker = false }
                    )
                }
                // Calendar Date Picker row
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = LedgeKitDesign.colors.surfaceSecondary,
                    border = BorderStroke(1.dp, LedgeKitDesign.colors.borderPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showExpenseDatePicker = true }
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
                                color = LedgeKitDesign.colors.textPrimary,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "Change Date",
                            color = D3Colors.SignalBright,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Text("Paid By", color = LedgeKitDesign.colors.textSecondary, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    group.members.forEach { m ->
                        val sel = paidBy == m
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = if (sel) D3Colors.SignalPrimary else LedgeKitDesign.colors.surfaceSecondary,
                            modifier = Modifier.clickable { paidBy = m }
                        ) {
                            Text(
                                text = m,
                                color = if (sel) CoreColors.Grayscale00 else LedgeKitDesign.colors.textSecondary,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Split Method Tabs: Equal | Exact ₹ | Percent %
                Text("How to Split", color = LedgeKitDesign.colors.textSecondary, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SplitMode.entries.forEach { mode ->
                        val sel = splitMode == mode
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (sel) LedgeKitDesign.colors.textSuccess else LedgeKitDesign.colors.surfaceSecondary,
                            border = BorderStroke(1.dp, if (sel) LedgeKitDesign.colors.borderSuccess else LedgeKitDesign.colors.borderPrimary),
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
                                    color = if (sel) CoreColors.Grayscale00 else LedgeKitDesign.colors.textSecondary,
                                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                                    fontWeight = FontWeight.SemiBold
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
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (selectedMembers.size == group.members.size) "All selected" else "Select All",
                                color = D3Colors.SignalBright,
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable { selectedMembers = group.members.toSet() }
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            group.members.forEach { m ->
                                val sel = m in selectedMembers
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (sel) LedgeKitDesign.colors.surfaceSuccessSubtle else LedgeKitDesign.colors.surfaceSecondary,
                                    border = BorderStroke(1.dp, if (sel) LedgeKitDesign.colors.borderSuccess else LedgeKitDesign.colors.borderPrimary),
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
                                                tint = if (sel) LedgeKitDesign.colors.textSuccess else LedgeKitDesign.colors.textSecondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(m, color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.Medium)
                                        }
                                        val share = if (sel && totalAmount > 0.0 && selectedMembers.isNotEmpty()) {
                                            totalAmount / selectedMembers.size
                                        } else 0.0
                                        Text(
                                            text = if (sel) formatINR(share, currencySymbol) else "Skipped",
                                            color = if (sel) LedgeKitDesign.colors.textSuccess else LedgeKitDesign.colors.textSecondary,
                                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                            fontWeight = FontWeight.SemiBold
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
                                text = "Assigned ${formatINR(assigned, currencySymbol)} / ${formatINR(totalAmount, currencySymbol)}",
                                color = if (abs(remaining) <= 0.5 && totalAmount > 0.0) LedgeKitDesign.colors.textSuccess else LedgeKitDesign.colors.textWarning,
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (abs(remaining) <= 0.005) "✓ Balanced" else "Left: ${formatINR(remaining, currencySymbol)}",
                                color = if (abs(remaining) <= 0.5) LedgeKitDesign.colors.textSuccess else LedgeKitDesign.colors.textError,
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            group.members.forEach { m ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(m, color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Body6.fontSize, modifier = Modifier.weight(1f))
                                    OutlinedTextField(
                                        value = exactInputs[m] ?: "",
                                        onValueChange = { v ->
                                            exactInputs = exactInputs + (m to v.filter { ch -> ch.isDigit() || ch == '.' })
                                        },
                                        placeholder = { Text("0") },
                                        prefix = { Text(currencySymbol) },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.width(120.dp),
                                        shape = LedgeKitInputShape,
                                        colors = ledgeKitOutlinedTextFieldColors()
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
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (abs(remPct) <= 0.5) "✓ 100% matched" else "${String.format(Locale.US, "%.1f", remPct)}% left",
                                color = if (abs(remPct) <= 0.5) LedgeKitDesign.colors.textSuccess else LedgeKitDesign.colors.textError,
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                fontWeight = FontWeight.SemiBold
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
                                        Text(m, color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Body6.fontSize)
                                        if (totalAmount > 0.0) {
                                            Text(
                                                text = formatINR(rupeePreview, currencySymbol),
                                                color = LedgeKitDesign.colors.textSecondary,
                                                fontSize = LedgeKitTextStyles.Micro.fontSize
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
                                        modifier = Modifier.width(110.dp),
                                        shape = LedgeKitInputShape,
                                        colors = ledgeKitOutlinedTextFieldColors()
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
                                    id = editingExpense?.id ?: UUID.randomUUID().toString(),
                                    title = title.trim(),
                                    amount = amt,
                                    paidBy = paidBy,
                                    dateMillis = selectedDateMillis,
                                    splitAmong = selectedMembers.toList(),
                                    note = editingExpense?.note.orEmpty()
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
                                    "Exact amounts (${formatINR(sum, currencySymbol)}) must match total (${formatINR(amt, currencySymbol)})",
                                    Toast.LENGTH_SHORT
                                ).show()
                                return@Button
                            }
                            onSave(
                                SplitExpenseItem(
                                    id = editingExpense?.id ?: UUID.randomUUID().toString(),
                                    title = title.trim(),
                                    amount = amt,
                                    paidBy = paidBy,
                                    dateMillis = selectedDateMillis,
                                    splitAmong = shares.keys.toList(),
                                    customShares = shares,
                                    note = editingExpense?.note.orEmpty()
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
                                    id = editingExpense?.id ?: UUID.randomUUID().toString(),
                                    title = title.trim(),
                                    amount = amt,
                                    paidBy = paidBy,
                                    dateMillis = selectedDateMillis,
                                    splitAmong = shares.keys.toList(),
                                    customShares = shares,
                                    note = editingExpense?.note.orEmpty()
                                )
                            )
                        }
                    }
                },
                colors = ledgeKitPrimaryButtonColors(),
                shape = LedgeKitButtonShape
            ) {
                Text(if (isEditing) "Save" else "Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("Cancel") }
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

    LedgeKitModalDialog(
        onDismissRequest = onDismiss,
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        title = { Text("Settle ${formatINR(transfer.amount, currencySymbol)}", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("${transfer.from} pays ${transfer.to} for $groupName.", color = LedgeKitDesign.colors.textSecondary, fontSize = LedgeKitTextStyles.Body6.fontSize)
                if (involvesYou) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Sync to Main Wallet", color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (transfer.to.equals("You", ignoreCase = true)) "Logs ${formatINR(transfer.amount, currencySymbol)} as Income" else "Logs ${formatINR(transfer.amount, currencySymbol)} as Expense",
                                color = LedgeKitDesign.colors.textSecondary,
                                fontSize = LedgeKitTextStyles.Micro.fontSize
                            )
                        }
                        Switch(checked = syncToWallet, onCheckedChange = { syncToWallet = it }, colors = ledgeKitSwitchColors())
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
                                    color = if (sel) LedgeKitDesign.colors.textSuccess else LedgeKitDesign.colors.surfaceSecondary,
                                    modifier = Modifier.clickable { chosenWalletId = w.id }
                                ) {
                                    Text(
                                        text = w.name,
                                        color = if (sel) CoreColors.Grayscale00 else LedgeKitDesign.colors.textSecondary,
                                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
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
            Button(onClick = { onConfirm(syncToWallet && involvesYou, chosenWalletId) }, colors = ledgeKitPrimaryButtonColors(), shape = LedgeKitButtonShape) {
                Text("Confirm Settlement")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("Cancel") }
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
    var workerBaseUrl by remember { mutableStateOf(SplitLiveSyncClient.getWorkerBaseUrl(context)) }
    var liveShareUrl by remember(group.id, viewerBaseUrl) {
        mutableStateOf(SplitLiveSyncClient.getLiveShareUrl(context, group.id, viewerBaseUrl))
    }
    var isPublishingLive by remember { mutableStateOf(false) }
    val snapshotShareUrl = remember(group, viewerBaseUrl) {
        SplitBillsStore.buildWebShareUrl(group, viewerBaseUrl)
    }
    val activeShareUrl = liveShareUrl ?: snapshotShareUrl
    val whatsAppText = remember(group, activeShareUrl) {
        SplitBillsStore.buildWhatsAppShareText(group, activeShareUrl, currencySymbol)
    }

    LedgeKitModalDialog(
        onDismissRequest = onDismiss,
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        title = { Text("Share '${group.name}'", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (liveShareUrl != null) {
                        "Live Auto-Sync is active for this split. Any edits you make in LedgeKit automatically update the same encrypted link."
                    } else {
                        "Paste your Cloudflare Worker URL once for auto-updating encrypted links, or share an offline zero-server snapshot link."
                    },
                    color = LedgeKitDesign.colors.textSecondary,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize
                )

                OutlinedTextField(
                    value = workerBaseUrl,
                    onValueChange = {
                        workerBaseUrl = it
                        SplitLiveSyncClient.setWorkerBaseUrl(context, it)
                    },
                    label = { Text("Live Sync Worker URL (Cloudflare)") },
                    placeholder = { Text("https://ledgekit-split-live.xxx.workers.dev") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = LedgeKitInputShape,
                    colors = ledgeKitOutlinedTextFieldColors()
                )

                Button(
                    onClick = {
                        if (isPublishingLive) return@Button
                        if (!workerBaseUrl.trim().startsWith("https://", ignoreCase = true)) {
                            Toast.makeText(context, "Enter your https:// Cloudflare Worker URL first", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        isPublishingLive = true
                        shareScope.launch {
                            val res = SplitLiveSyncClient.publishOrUpdateLiveLinkSuspend(
                                context = context,
                                group = group,
                                viewerBaseUrl = viewerBaseUrl,
                                workerBaseUrlInput = workerBaseUrl
                            )
                            isPublishingLive = false
                            res.onSuccess { url ->
                                liveShareUrl = url
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("LedgeKit Live Split Link", url))
                                Toast.makeText(context, "Live link synced & copied!", Toast.LENGTH_SHORT).show()
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Live sync failed", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    enabled = !isPublishingLive,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = LedgeKitDesign.colors.actionPrimary, contentColor = CoreColors.Grayscale00),
                    shape = LedgeKitButtonShape
                ) {
                    Icon(Icons.Default.CloudDone, contentDescription = null, tint = CoreColors.Grayscale00, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = when {
                            isPublishingLive -> "Syncing Live Link..."
                            liveShareUrl != null -> "Sync & Copy Live Link"
                            else -> "Enable & Copy Live Auto-Update Link"
                        },
                        color = CoreColors.Grayscale00,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                OutlinedTextField(
                    value = viewerBaseUrl,
                    onValueChange = {
                        viewerBaseUrl = it
                        SplitBillsStore.setViewerBaseUrl(context, it)
                    },
                    label = { Text("Web Viewer URL (GitHub Pages split.html)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = LedgeKitInputShape,
                    colors = ledgeKitOutlinedTextFieldColors()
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
                    colors = ButtonDefaults.buttonColors(containerColor = CoreColors.Green700, contentColor = CoreColors.Grayscale00),
                    shape = LedgeKitButtonShape
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = CoreColors.Grayscale00, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (liveShareUrl != null) "Share WhatsApp Summary + Live Link" else "Share WhatsApp Summary + Link",
                        color = CoreColors.Grayscale00,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("LedgeKit Split Link", snapshotShareUrl))
                        Toast.makeText(context, "Offline snapshot link copied!", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ledgeKitOutlinedButtonColors(),
                    shape = LedgeKitButtonShape
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copy Offline Snapshot Link")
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
                    modifier = Modifier.fillMaxWidth(),
                    colors = ledgeKitOutlinedButtonColors(),
                    shape = LedgeKitButtonShape
                ) {
                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share Offline HTML Card (No Hosting Needed)")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("Done") }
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

    LedgeKitModalDialog(
        onDismissRequest = onDismiss,
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        title = { Text("Import Split Link", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Paste a shared LedgeKit split link (https://.../split.html#... or ledgekit://split?d=...) to import the group.",
                    color = LedgeKitDesign.colors.textSecondary,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize
                )
                OutlinedTextField(
                    value = linkText,
                    onValueChange = { linkText = it },
                    label = { Text("Paste link here") },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                    shape = LedgeKitInputShape,
                    colors = ledgeKitOutlinedTextFieldColors()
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
                },
                colors = ledgeKitPrimaryButtonColors(),
                shape = LedgeKitButtonShape
            ) {
                Text("Import")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("Cancel") }
        }
    )
}
