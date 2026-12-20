package com.ledgekit.app.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.DebtEntryKind
import com.ledgekit.app.data.DebtManagerStore
import com.ledgekit.app.data.DebtPerson
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.theme.LedgeKitDesign

internal data class PickedContactResult(
    val name: String,
    val phone: String
)

private fun resolvePickedContact(context: Context, contactUri: Uri): PickedContactResult? {
    var contactId: String? = null
    var displayName = ""
    context.contentResolver.query(
        contactUri,
        arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME),
        null,
        null,
        null
    )?.use { cursor ->
        if (cursor.moveToFirst()) {
            val idIdx = cursor.getColumnIndex(ContactsContract.Contacts._ID)
            val nameIdx = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME)
            if (idIdx >= 0) contactId = cursor.getString(idIdx)
            if (nameIdx >= 0) displayName = cursor.getString(nameIdx).orEmpty()
        }
    }
    if (displayName.isBlank()) return null

    var phone = ""
    if (!contactId.isNullOrBlank()) {
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
            arrayOf(contactId),
            null
        )?.use { pCursor ->
            if (pCursor.moveToFirst()) {
                val pIdx = pCursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                if (pIdx >= 0) phone = pCursor.getString(pIdx).orEmpty().trim()
            }
        }
    }
    return PickedContactResult(name = displayName.trim(), phone = phone)
}

@Composable
internal fun AddDebtRecordDialog(
    preselectedPerson: DebtPerson?,
    includeInExpenseTracker: Boolean,
    wallets: List<WalletEntity>,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (
        personName: String,
        phone: String,
        fromContacts: Boolean,
        kind: DebtEntryKind,
        amountPaise: Long,
        note: String,
        walletId: Long?
    ) -> Unit
) {
    val ctx = LocalContext.current
    val cs = LedgeKitDesign.colors
    var direction by remember { mutableStateOf(DebtEntryKind.GAVE) }
    var nameText by remember { mutableStateOf(preselectedPerson?.name.orEmpty()) }
    var phoneText by remember { mutableStateOf(preselectedPerson?.phone.orEmpty()) }
    var fromContacts by remember { mutableStateOf(preselectedPerson?.fromContacts ?: false) }
    var amountText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    var selectedWalletId by remember { mutableStateOf(wallets.firstOrNull()?.id) }

    val contactPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickContact()
    ) { uri ->
        if (uri != null) {
            val picked = runCatching { resolvePickedContact(ctx, uri) }.getOrNull()
            if (picked != null) {
                nameText = picked.name
                phoneText = picked.phone
                fromContacts = true
            } else {
                Toast.makeText(ctx, "Could not read contact details.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            contactPickerLauncher.launch(null)
        } else {
            Toast.makeText(ctx, "Contacts permission denied. You can type the name manually.", Toast.LENGTH_SHORT).show()
        }
    }

    fun launchContactPicker() {
        val granted = ContextCompat.checkSelfPermission(
            ctx,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            contactPickerLauncher.launch(null)
        } else {
            permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (preselectedPerson != null) {
                    "Add Entry · ${preselectedPerson.name}"
                } else {
                    "Add Lend / Borrow Record"
                },
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = direction == DebtEntryKind.GAVE,
                        onClick = { direction = DebtEntryKind.GAVE },
                        label = { Text("↗ I Gave") },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = direction == DebtEntryKind.BORROWED,
                        onClick = { direction = DebtEntryKind.BORROWED },
                        label = { Text("↙ I Borrowed") },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (preselectedPerson == null) {
                    OutlinedButton(
                        onClick = { launchContactPicker() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            Icons.Default.Contacts,
                            contentDescription = "Pick from Contacts",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.size(6.dp))
                        Text("Pick from Contacts", fontWeight = FontWeight.SemiBold)
                    }

                    OutlinedTextField(
                        value = nameText,
                        onValueChange = {
                            nameText = it
                            if (it.isBlank()) fromContacts = false
                        },
                        label = { Text("Person name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = phoneText,
                        onValueChange = { phoneText = it },
                        label = { Text("Phone (optional)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount ($currencySymbol)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(100, 500, 1000, 2000).forEach { delta ->
                        OutlinedButton(
                            onClick = {
                                val cur = amountText.toDoubleOrNull() ?: 0.0
                                val next = cur + delta
                                amountText = if (next % 1.0 == 0.0) next.toLong().toString() else next.toString()
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 4.dp)
                        ) {
                            Text("+$delta", fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Note / Reason (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (includeInExpenseTracker && wallets.isNotEmpty()) {
                    Text(
                        text = "Wallet (counted in Expense Tracker)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.textSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        wallets.take(3).forEach { w ->
                            FilterChip(
                                selected = selectedWalletId == w.id,
                                onClick = { selectedWalletId = w.id },
                                label = { Text(w.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 11.sp) }
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Isolated mode: this entry will not affect your monthly balance or Activity.",
                        fontSize = 11.5.sp,
                        color = cs.textSecondary
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = nameText.trim()
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (cleanName.isBlank()) {
                        Toast.makeText(ctx, "Enter or pick a person name.", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    if (amt <= 0.0) {
                        Toast.makeText(ctx, "Enter an amount greater than 0.", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    onSave(
                        cleanName,
                        phoneText.trim(),
                        fromContacts,
                        direction,
                        Money.toPaise(amt),
                        noteText.trim(),
                        if (includeInExpenseTracker) selectedWalletId else null
                    )
                }
            ) {
                Text("Save Record")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
internal fun DebtSettlementDialog(
    person: DebtPerson,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onConfirm: (amountPaise: Long, note: String) -> Unit
) {
    val ctx = LocalContext.current
    val cs = LedgeKitDesign.colors
    val stats = remember(person) { DebtManagerStore.computePersonStats(person) }
    val remaining = Money.fromPaise(stats.remainingPaise)
    val isOweMe = stats.netPaise > 0L

    var fullSettlement by remember { mutableStateOf(true) }
    var amountText by remember {
        mutableStateOf(
            if (remaining % 1.0 == 0.0) remaining.toLong().toString() else String.format("%.2f", remaining)
        )
    }
    var noteText by remember { mutableStateOf("") }

    val parsedAmount = (amountText.toDoubleOrNull() ?: 0.0).coerceIn(0.0, remaining)
    val afterRemaining = (remaining - parsedAmount).coerceAtLeast(0.0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Settle with ${person.name}", fontWeight = FontWeight.Bold, fontSize = 17.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isOweMe) {
                        "${person.name} owes you ${formatINR(remaining, currencySymbol)}"
                    } else {
                        "You owe ${person.name} ${formatINR(remaining, currencySymbol)}"
                    },
                    fontWeight = FontWeight.SemiBold,
                    color = if (isOweMe) Color(0xFF15803D) else Color(0xFFDC2626),
                    fontSize = 13.5.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = fullSettlement,
                        onClick = {
                            fullSettlement = true
                            amountText = if (remaining % 1.0 == 0.0) {
                                remaining.toLong().toString()
                            } else {
                                String.format("%.2f", remaining)
                            }
                        },
                        label = { Text("Full") },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = !fullSettlement,
                        onClick = {
                            fullSettlement = false
                            val half = (remaining / 2.0)
                            amountText = if (half % 1.0 == 0.0) {
                                half.toLong().toString()
                            } else {
                                String.format("%.2f", half)
                            }
                        },
                        label = { Text("Partial") },
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { if (!fullSettlement) amountText = it },
                    enabled = !fullSettlement,
                    label = { Text("Settlement Amount ($currencySymbol)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )

                if (!fullSettlement) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(25, 50, 75).forEach { pct ->
                            OutlinedButton(
                                onClick = {
                                    val calc = (remaining * pct / 100.0)
                                    amountText = if (calc % 1.0 == 0.0) {
                                        calc.toLong().toString()
                                    } else {
                                        String.format("%.2f", calc)
                                    }
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("$pct%", fontSize = 12.sp)
                            }
                        }
                    }
                }

                Text(
                    text = "Remaining after settlement: ${formatINR(afterRemaining, currencySymbol)}",
                    fontSize = 12.5.sp,
                    color = cs.textSecondary
                )

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Note (e.g. GPay / Cash)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    val paise = Money.toPaise(amt)
                    if (paise <= 0L || paise > stats.remainingPaise) {
                        Toast.makeText(
                            ctx,
                            "Enter an amount up to ${formatINR(remaining, currencySymbol)}",
                            Toast.LENGTH_SHORT
                        ).show()
                        return@Button
                    }
                    onConfirm(paise, noteText.trim())
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text(if (fullSettlement) "Mark Fully Settled" else "Record Partial Settlement")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
internal fun DebtPersonHistoryDialog(
    person: DebtPerson,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSettle: () -> Unit,
    onAddMore: () -> Unit,
    onDeleteEntry: (entryId: String) -> Unit
) {
    val cs = LedgeKitDesign.colors
    val stats = remember(person) { DebtManagerStore.computePersonStats(person) }
    val isSettled = stats.netPaise == 0L
    val isOweMe = stats.netPaise > 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(person.name, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                if (person.phone.isNotBlank()) {
                    Text(person.phone, fontSize = 12.sp, color = cs.textSecondary)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = when {
                        isSettled -> "All settled (${formatINR(0.0, currencySymbol)})"
                        isOweMe -> "Remaining to receive: ${formatINR(Money.fromPaise(stats.remainingPaise), currencySymbol)}"
                        else -> "Remaining to pay: ${formatINR(Money.fromPaise(stats.remainingPaise), currencySymbol)}"
                    },
                    fontWeight = FontWeight.SemiBold,
                    color = when {
                        isSettled -> cs.textSecondary
                        isOweMe -> Color(0xFF15803D)
                        else -> Color(0xFFDC2626)
                    },
                    fontSize = 13.5.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!isSettled) {
                        Button(onClick = onSettle, modifier = Modifier.weight(1f)) {
                            Text("Settle", fontSize = 12.5.sp)
                        }
                    }
                    OutlinedButton(onClick = onAddMore, modifier = Modifier.weight(1f)) {
                        Text("+ Entry", fontSize = 12.5.sp)
                    }
                }

                Spacer(Modifier.height(2.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(person.entries, key = { it.id }) { entry ->
                        val (label, tint) = when (entry.kind) {
                            DebtEntryKind.GAVE -> "You gave" to Color(0xFF15803D)
                            DebtEntryKind.BORROWED -> "You borrowed" to Color(0xFFDC2626)
                            DebtEntryKind.SETTLE_RECEIVED -> "Received settlement" to MaterialTheme.colorScheme.primary
                            DebtEntryKind.SETTLE_PAID -> "Paid settlement" to MaterialTheme.colorScheme.primary
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = cs.surfaceSecondary,
                            border = BorderStroke(1.dp, cs.borderSecondary),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = tint)
                                    Text(
                                        text = buildString {
                                            if (entry.note.isNotBlank()) {
                                                append(entry.note)
                                                append(" · ")
                                            }
                                            append(DateTimeFormatters.formatDayMonthYear(entry.dateMillis))
                                        },
                                        fontSize = 11.5.sp,
                                        color = cs.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = formatINR(Money.fromPaise(entry.amountPaise), currencySymbol),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = cs.textPrimary
                                    )
                                    IconButton(
                                        onClick = { onDeleteEntry(entry.id) },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Delete entry",
                                            tint = cs.textSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
