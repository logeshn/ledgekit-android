package com.ledgekit.app.ui.screens

import kotlin.math.roundToLong

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SouthWest
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ledgekit.app.data.DebtEntryKind
import com.ledgekit.app.data.DebtManagerStore
import com.ledgekit.app.data.DebtPerson
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.components.formatINR
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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

private fun loadDeviceContacts(context: Context): List<PickedContactResult> {
    val results = LinkedHashMap<String, PickedContactResult>()
    runCatching {
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            null,
            null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
        )?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (cursor.moveToNext() && results.size < 250) {
                val n = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty().trim() else ""
                val p = if (numIdx >= 0) cursor.getString(numIdx).orEmpty().trim() else ""
                if (n.isNotBlank()) {
                    val key = n.lowercase(Locale.getDefault())
                    if (!results.containsKey(key)) {
                        results[key] = PickedContactResult(name = n, phone = p)
                    }
                }
            }
        }
    }
    return results.values.toList()
}

@Composable
internal fun SheetDragHandle(palette: DebtPalette) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(40.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(palette.handle)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddDebtRecordSheet(
    preselectedPerson: DebtPerson?,
    recentPeople: List<DebtPerson> = emptyList(),
    includeInExpenseTracker: Boolean,
    wallets: List<WalletEntity>,
    currencySymbol: String,
    palette: DebtPalette,
    onDismiss: () -> Unit,
    onSave: (
        personName: String,
        phone: String,
        fromContacts: Boolean,
        kind: DebtEntryKind,
        amountPaise: Long,
        note: String,
        dateMillis: Long,
        walletId: Long?
    ) -> Unit
) {
    val ctx = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var direction by remember { mutableStateOf(DebtEntryKind.GAVE) }
    var nameText by remember { mutableStateOf(preselectedPerson?.name.orEmpty()) }
    var phoneText by remember { mutableStateOf(preselectedPerson?.phone.orEmpty()) }
    var showPhoneField by remember { mutableStateOf(preselectedPerson?.phone?.isNotBlank() == true) }
    var fromContacts by remember { mutableStateOf(preselectedPerson?.fromContacts ?: false) }
    var amountText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    var selectedDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var selectedWalletId by remember { mutableStateOf(wallets.firstOrNull()?.id) }
    var hasContactsPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var deviceContacts by remember { mutableStateOf<List<PickedContactResult>>(emptyList()) }
    var showContactDropdown by remember { mutableStateOf(false) }

    LaunchedEffect(hasContactsPermission) {
        if (hasContactsPermission && deviceContacts.isEmpty()) {
            deviceContacts = withContext(Dispatchers.IO) { loadDeviceContacts(ctx) }
        }
    }

    val contactPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickContact()
    ) { uri ->
        if (uri != null) {
            val picked = runCatching { resolvePickedContact(ctx, uri) }.getOrNull()
            if (picked != null) {
                nameText = picked.name
                phoneText = picked.phone
                if (picked.phone.isNotBlank()) showPhoneField = true
                fromContacts = true
            } else {
                Toast.makeText(ctx, "Could not read contact details.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasContactsPermission = granted
        if (granted) {
            showContactDropdown = true
        } else {
            Toast.makeText(ctx, "Contacts permission denied. You can type the name manually.", Toast.LENGTH_SHORT).show()
        }
    }

    fun toggleContactDropdownOrRequest() {
        if (hasContactsPermission) {
            showContactDropdown = !showContactDropdown
        } else {
            permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
        }
    }

    val dropdownSuggestions = remember(nameText, deviceContacts, recentPeople) {
        val q = nameText.trim().lowercase(Locale.getDefault())
        val merged = LinkedHashMap<String, Triple<String, String, Boolean>>()
        deviceContacts.forEach { c ->
            merged[c.name.lowercase(Locale.getDefault())] = Triple(c.name, c.phone, true)
        }
        recentPeople.forEach { p ->
            val key = p.name.trim().lowercase(Locale.getDefault())
            if (!merged.containsKey(key)) {
                merged[key] = Triple(p.name, p.phone, false)
            }
        }
        merged.values.filter { (n, ph, _) ->
            q.isEmpty() || n.lowercase(Locale.getDefault()).contains(q) || ph.lowercase(Locale.getDefault()).contains(q)
        }.take(25)
    }

    val parsedAmount = amountText.toDoubleOrNull() ?: 0.0
    val amountPaise = (parsedAmount * 100.0).roundToLong()
    val cleanName = nameText.trim()
    val canSave = cleanName.isNotEmpty() && amountPaise > 0L
    val summaryWho = cleanName.ifEmpty { "someone" }
    val summaryAmt = if (amountPaise > 0L) {
        formatINR(Money.fromPaise(amountPaise), currencySymbol)
    } else {
        "${currencySymbol}0"
    }
    val summaryDate = shortDebtDateLabel(selectedDateMillis)
    val summaryTime = formatDebtTime12(selectedDateMillis)
    val summaryLine = if (direction == DebtEntryKind.GAVE) {
        "You gave $summaryWho $summaryAmt · $summaryDate, $summaryTime"
    } else {
        "You borrowed from $summaryWho $summaryAmt · $summaryDate, $summaryTime"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = palette.surface,
        dragHandle = { SheetDragHandle(palette) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Pinned Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 12.dp, top = 4.dp, bottom = 14.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "New record",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.ink
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (preselectedPerson != null) {
                            "For ${preselectedPerson.name}"
                        } else {
                            "Add a lend or borrow record"
                        },
                        fontSize = 13.5.sp,
                        color = palette.textSecondary
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = palette.textSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Scrollable Body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                // Direction Segmented Control
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val isGave = direction == DebtEntryKind.GAVE
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isGave) palette.okSurface else palette.surface,
                        border = BorderStroke(1.5.dp, if (isGave) palette.ok else palette.borderSubtle),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { direction = DebtEntryKind.GAVE }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Default.NorthEast,
                                contentDescription = null,
                                tint = if (isGave) palette.ok else palette.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "I gave",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isGave) palette.ok else palette.textSecondary
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (!isGave) palette.errSurface else palette.surface,
                        border = BorderStroke(1.5.dp, if (!isGave) palette.err else palette.borderSubtle),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { direction = DebtEntryKind.BORROWED }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Default.SouthWest,
                                contentDescription = null,
                                tint = if (!isGave) palette.err else palette.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "I borrowed",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (!isGave) palette.err else palette.textSecondary
                            )
                        }
                    }
                }

                // AMOUNT (above Person)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "AMOUNT",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.6.sp,
                        color = palette.textSecondary
                    )
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = palette.surface,
                        border = BorderStroke(1.5.dp, palette.borderStrong),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(68.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = currencySymbol,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.textSecondary
                            )
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (amountText.isEmpty()) {
                                    Text(
                                        text = "0",
                                        fontSize = 32.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.muted
                                    )
                                }
                                BasicTextField(
                                    value = amountText,
                                    onValueChange = { raw ->
                                        val clean = raw.filter { it.isDigit() || it == '.' }
                                        if (clean.count { it == '.' } <= 1) amountText = clean
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    textStyle = TextStyle(
                                        fontSize = 32.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.ink
                                    ),
                                    cursorBrush = SolidColor(palette.accent),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(100, 500, 1000, 2000).forEach { delta ->
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = palette.surface,
                                border = BorderStroke(1.5.dp, palette.borderSubtle),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .clickable {
                                        val cur = amountText.toDoubleOrNull() ?: 0.0
                                        val next = cur + delta
                                        amountText = if (next % 1.0 == 0.0) {
                                            next.toLong().toString()
                                        } else {
                                            String.format(Locale.US, "%.2f", next)
                                        }
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "+$delta",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = palette.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                // PERSON (with recent people chips & collapsible phone)
                if (preselectedPerson == null) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "PERSON",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.6.sp,
                            color = palette.textSecondary
                        )
                        OutlinedTextField(
                            value = nameText,
                            onValueChange = {
                                nameText = it
                                showContactDropdown = it.isNotBlank() || showContactDropdown
                            },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            placeholder = { Text("Type name or pick phone contact", color = palette.muted) },
                            trailingIcon = {
                                IconButton(onClick = { toggleContactDropdownOrRequest() }) {
                                    Icon(
                                        Icons.Default.Contacts,
                                        contentDescription = "Phone contacts dropdown",
                                        tint = palette.accent
                                    )
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = palette.surface,
                                unfocusedContainerColor = palette.surface,
                                focusedBorderColor = palette.accent,
                                unfocusedBorderColor = palette.borderStrong,
                                focusedTextColor = palette.ink,
                                unfocusedTextColor = palette.ink
                            )
                        )

                        if (showContactDropdown) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = palette.surface,
                                border = BorderStroke(1.5.dp, palette.borderStrong),
                                shadowElevation = 4.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "PHONE CONTACTS & RECENT (${dropdownSuggestions.size})",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            letterSpacing = 0.5.sp,
                                            color = palette.muted
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            if (hasContactsPermission) {
                                                Text(
                                                    text = "System picker",
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = palette.accent,
                                                    modifier = Modifier.clickable {
                                                        showContactDropdown = false
                                                        contactPickerLauncher.launch(null)
                                                    }
                                                )
                                            }
                                            Text(
                                                text = "Close",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = palette.textSecondary,
                                                modifier = Modifier.clickable { showContactDropdown = false }
                                            )
                                        }
                                    }
                                    HorizontalDivider(thickness = 1.dp, color = palette.divider)
                                    if (!hasContactsPermission) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable {
                                                    permissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                                                }
                                                .padding(horizontal = 10.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Allow Contacts access to search phone book",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = palette.accent
                                            )
                                        }
                                    }
                                    if (dropdownSuggestions.isEmpty()) {
                                        Text(
                                            text = if (nameText.isBlank()) {
                                                "No saved contacts yet."
                                            } else {
                                                "No match — keep typing to add \"${nameText.trim()}\""
                                            },
                                            fontSize = 12.5.sp,
                                            color = palette.textSecondary,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    } else {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(max = 200.dp)
                                                .verticalScroll(rememberScrollState()),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            dropdownSuggestions.forEach { (cName, cPhone, isPhoneBook) ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .clickable {
                                                            nameText = cName
                                                            phoneText = cPhone
                                                            fromContacts = isPhoneBook
                                                            if (cPhone.isNotBlank()) showPhoneField = true
                                                            showContactDropdown = false
                                                        }
                                                        .padding(horizontal = 10.dp, vertical = 9.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = cName,
                                                            fontSize = 14.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = palette.ink,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        if (cPhone.isNotBlank()) {
                                                            Text(
                                                                text = cPhone,
                                                                fontSize = 12.sp,
                                                                color = palette.textSecondary,
                                                                maxLines = 1
                                                            )
                                                        }
                                                    }
                                                    Surface(
                                                        shape = RoundedCornerShape(999.dp),
                                                        color = if (isPhoneBook) palette.tint else palette.neutral
                                                    ) {
                                                        Text(
                                                            text = if (isPhoneBook) "Phone" else "Recent",
                                                            fontSize = 10.5.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = if (isPhoneBook) palette.accentText else palette.textSecondary,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (recentPeople.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                recentPeople.take(10).forEach { person ->
                                    val active = nameText.trim().equals(person.name.trim(), ignoreCase = true)
                                    Surface(
                                        shape = RoundedCornerShape(20.dp),
                                        color = if (active) palette.tint else palette.surface,
                                        border = BorderStroke(
                                            1.5.dp,
                                            if (active) palette.accent else palette.borderSubtle
                                        ),
                                        modifier = Modifier
                                            .height(38.dp)
                                            .clip(RoundedCornerShape(20.dp))
                                            .clickable {
                                                nameText = person.name
                                                phoneText = person.phone
                                                fromContacts = person.fromContacts
                                                if (person.phone.isNotBlank()) showPhoneField = true
                                            }
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 14.dp)
                                        ) {
                                            Text(
                                                text = person.name,
                                                fontSize = 13.5.sp,
                                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                                color = if (active) palette.accentText else palette.textSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (!showPhoneField && phoneText.isBlank()) {
                            Text(
                                text = "+ Add phone number",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.accent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { showPhoneField = true }
                                    .padding(vertical = 4.dp, horizontal = 2.dp)
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "PHONE (OPTIONAL)",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.6.sp,
                                    color = palette.textSecondary
                                )
                                OutlinedTextField(
                                    value = phoneText,
                                    onValueChange = { phoneText = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    placeholder = { Text("Phone number", color = palette.muted) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = palette.surface,
                                        unfocusedContainerColor = palette.surface,
                                        focusedBorderColor = palette.accent,
                                        unfocusedBorderColor = palette.borderStrong,
                                        focusedTextColor = palette.ink,
                                        unfocusedTextColor = palette.ink
                                    )
                                )
                            }
                        }
                    }
                }

                // DATE
                DebtDatePickerField(
                    selectedDateMillis = selectedDateMillis,
                    palette = palette,
                    onDateSelected = { selectedDateMillis = it }
                )

                // NOTE OR REASON
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "NOTE OR REASON",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.6.sp,
                        color = palette.textSecondary
                    )
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        placeholder = { Text("Optional", color = palette.muted) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = palette.surface,
                            unfocusedContainerColor = palette.surface,
                            focusedBorderColor = palette.accent,
                            unfocusedBorderColor = palette.borderStrong,
                            focusedTextColor = palette.ink,
                            unfocusedTextColor = palette.ink
                        )
                    )
                }

                // WALLET (when Expense Tracker integration is enabled)
                if (includeInExpenseTracker && wallets.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "WALLET (EXPENSE TRACKER ON)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.6.sp,
                            color = palette.textSecondary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            wallets.forEach { w ->
                                val picked = selectedWalletId == w.id
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = if (picked) palette.tint else palette.surface,
                                    border = BorderStroke(
                                        1.5.dp,
                                        if (picked) palette.accent else palette.borderSubtle
                                    ),
                                    modifier = Modifier
                                        .height(40.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .clickable { selectedWalletId = w.id }
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 14.dp)) {
                                        Text(
                                            text = w.name,
                                            fontSize = 13.sp,
                                            fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (picked) palette.accentText else palette.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Info Line
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        Icons.Default.Info,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(18.dp)
                    )
                    Text(
                        text = if (includeInExpenseTracker) {
                            "This entry counts toward your monthly balance and Home."
                        } else {
                            "Kept separate: this entry will not change your monthly balance or Activity."
                        },
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        color = palette.textSecondary
                    )
                }
            }

            // Sticky Footer
            HorizontalDivider(thickness = 1.dp, color = palette.divider)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(palette.surface)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = summaryLine,
                    fontSize = 13.sp,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp),
                        shape = RoundedCornerShape(28.dp),
                        border = BorderStroke(1.5.dp, palette.borderStrong),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.ink)
                    ) {
                        Text("Cancel", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = {
                            if (canSave) {
                                onSave(
                                    cleanName,
                                    phoneText.trim(),
                                    fromContacts,
                                    direction,
                                    amountPaise,
                                    noteText.trim(),
                                    selectedDateMillis,
                                    if (includeInExpenseTracker) selectedWalletId else null
                                )
                            }
                        },
                        enabled = canSave,
                        modifier = Modifier
                            .weight(1.5f)
                            .height(56.dp)
                            .alpha(if (canSave) 1f else 0.45f),
                        shape = RoundedCornerShape(28.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.btn,
                            contentColor = palette.btnText,
                            disabledContainerColor = palette.btn,
                            disabledContentColor = palette.btnText
                        )
                    ) {
                        Text("Save record", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DebtSettlementSheet(
    person: DebtPerson,
    currencySymbol: String,
    palette: DebtPalette,
    onDismiss: () -> Unit,
    onConfirm: (amountPaise: Long, note: String, dateMillis: Long) -> Unit
) {
    val ctx = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val stats = remember(person) { DebtManagerStore.computePersonStats(person) }
    val defaultRupees = remember(stats) {
        val v = stats.remainingPaise / 100.0
        if (stats.remainingPaise % 100L == 0L) (stats.remainingPaise / 100L).toString()
        else String.format(java.util.Locale.US, "%.2f", v)
    }
    var amountText by remember { mutableStateOf(defaultRupees) }
    var noteText by remember { mutableStateOf("") }
    var selectedDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var activePct by remember { mutableStateOf(100) }
    val isOweMe = stats.netPaise > 0L

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = palette.surface,
        dragHandle = { SheetDragHandle(palette) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column {
                Text(
                    text = "Settle · ${person.name}",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.ink
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (isOweMe) "Record payment received" else "Record payment you made",
                    fontSize = 13.sp,
                    color = palette.textSecondary
                )
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (isOweMe) palette.okSurface else palette.errSurface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = if (isOweMe) "Remaining to receive" else "Remaining to pay",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isOweMe) palette.ok else palette.err
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = formatINR(Money.fromPaise(stats.remainingPaise), currencySymbol),
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.ink
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(100 to "Full", 75 to "75%", 50 to "50%", 25 to "25%").forEach { (pct, lbl) ->
                    val selected = activePct == pct
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = if (selected) palette.tint else palette.surface,
                        border = BorderStroke(1.5.dp, if (selected) palette.accent else palette.borderSubtle),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .clickable {
                                activePct = pct
                                val paise = (stats.remainingPaise * pct) / 100L
                                amountText = if (paise % 100L == 0L) {
                                    (paise / 100L).toString()
                                } else {
                                    String.format(java.util.Locale.US, "%.2f", paise / 100.0)
                                }
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = lbl,
                                fontSize = 13.5.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) palette.accentText else palette.textSecondary
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "SETTLEMENT AMOUNT",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp,
                    color = palette.textSecondary
                )
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = palette.surface,
                    border = BorderStroke(1.5.dp, palette.borderStrong),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = currencySymbol,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textSecondary
                        )
                        BasicTextField(
                            value = amountText,
                            onValueChange = { raw ->
                                val clean = raw.filter { it.isDigit() || it == '.' }
                                if (clean.count { it == '.' } <= 1) {
                                    amountText = clean
                                    activePct = -1
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            textStyle = TextStyle(
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.ink
                            ),
                            cursorBrush = SolidColor(palette.accent),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                val enteredPaise = ((amountText.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                val leftPaise = (stats.remainingPaise - enteredPaise).coerceAtLeast(0L)
                Text(
                    text = if (leftPaise == 0L) {
                        "Remaining after settlement: ${currencySymbol}0 (Fully settled)"
                    } else {
                        "Remaining after settlement: ${formatINR(Money.fromPaise(leftPaise), currencySymbol)} (Partial)"
                    },
                    fontSize = 12.5.sp,
                    color = palette.textSecondary
                )
            }

            DebtDatePickerField(
                selectedDateMillis = selectedDateMillis,
                palette = palette,
                onDateSelected = { selectedDateMillis = it }
            )

            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                placeholder = { Text("Note (e.g., GPay UPI, Cash)", color = palette.muted) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = palette.surface,
                    unfocusedContainerColor = palette.surface,
                    focusedBorderColor = palette.accent,
                    unfocusedBorderColor = palette.borderStrong,
                    focusedTextColor = palette.ink,
                    unfocusedTextColor = palette.ink
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp),
                    shape = RoundedCornerShape(28.dp),
                    border = BorderStroke(1.5.dp, palette.borderStrong),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.ink)
                ) {
                    Text("Cancel", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = {
                        val amtPaise = ((amountText.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong()
                        if (amtPaise <= 0L) {
                            Toast.makeText(ctx, "Enter a valid settlement amount", Toast.LENGTH_SHORT).show()
                        } else {
                            onConfirm(amtPaise, noteText.trim(), selectedDateMillis)
                        }
                    },
                    modifier = Modifier
                        .weight(1.5f)
                        .height(56.dp),
                    shape = RoundedCornerShape(28.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.btn,
                        contentColor = palette.btnText
                    )
                ) {
                    Text("Record settlement", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

private fun isSameLocalDay(aMillis: Long, bMillis: Long): Boolean {
    val ca = Calendar.getInstance().apply { timeInMillis = aMillis }
    val cb = Calendar.getInstance().apply { timeInMillis = bMillis }
    return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) &&
        ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
}

private fun utcDateMillisToLocalNoon(utcMillis: Long): Long {
    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMillis }
    return Calendar.getInstance().apply {
        set(Calendar.YEAR, utc.get(Calendar.YEAR))
        set(Calendar.MONTH, utc.get(Calendar.MONTH))
        set(Calendar.DAY_OF_MONTH, utc.get(Calendar.DAY_OF_MONTH))
        set(Calendar.HOUR_OF_DAY, 12)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

private fun localDateMillisToUtcMidnight(localMillis: Long): Long {
    val local = Calendar.getInstance().apply { timeInMillis = localMillis }
    return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        set(Calendar.YEAR, local.get(Calendar.YEAR))
        set(Calendar.MONTH, local.get(Calendar.MONTH))
        set(Calendar.DAY_OF_MONTH, local.get(Calendar.DAY_OF_MONTH))
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

internal fun formatDebtTime12(millis: Long): String =
    SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(millis))

private fun shortDebtDateLabel(selectedDateMillis: Long): String {
    val nowMillis = System.currentTimeMillis()
    val yesterdayMillis = Calendar.getInstance().apply {
        timeInMillis = nowMillis
        add(Calendar.DAY_OF_YEAR, -1)
    }.timeInMillis
    return when {
        isSameLocalDay(selectedDateMillis, nowMillis) -> "Today"
        isSameLocalDay(selectedDateMillis, yesterdayMillis) -> "Yesterday"
        else -> SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(selectedDateMillis))
    }
}

private fun mergeLocalDateWithTime(targetDateMillis: Long, timeSourceMillis: Long): Long {
    val dateCal = Calendar.getInstance().apply { timeInMillis = targetDateMillis }
    val timeCal = Calendar.getInstance().apply { timeInMillis = timeSourceMillis }
    dateCal.set(Calendar.HOUR_OF_DAY, timeCal.get(Calendar.HOUR_OF_DAY))
    dateCal.set(Calendar.MINUTE, timeCal.get(Calendar.MINUTE))
    dateCal.set(Calendar.SECOND, 0)
    dateCal.set(Calendar.MILLISECOND, 0)
    return dateCal.timeInMillis
}

private fun applyTimeToDateMillis(baseDateMillis: Long, hour24: Int, minute: Int): Long {
    return Calendar.getInstance().apply {
        timeInMillis = baseDateMillis
        set(Calendar.HOUR_OF_DAY, hour24)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DebtDatePickerField(
    selectedDateMillis: Long,
    palette: DebtPalette,
    onDateSelected: (Long) -> Unit
) {
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    val nowMillis = remember { System.currentTimeMillis() }
    val yesterdayMillis = remember(nowMillis) {
        Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, -1)
        }.timeInMillis
    }
    val isToday = isSameLocalDay(selectedDateMillis, nowMillis)
    val isYesterday = isSameLocalDay(selectedDateMillis, yesterdayMillis)
    val isCustom = !isToday && !isYesterday
    val formattedDate = remember(selectedDateMillis) {
        SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(selectedDateMillis))
    }
    val formattedTime = remember(selectedDateMillis) {
        formatDebtTime12(selectedDateMillis)
    }
    val displayLabel = when {
        isToday -> "Today · $formattedDate, $formattedTime"
        isYesterday -> "Yesterday · $formattedDate, $formattedTime"
        else -> "$formattedDate, $formattedTime"
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "DATE & TIME",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp,
                color = palette.textSecondary
            )
            Text(
                text = displayLabel,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = palette.segTrack,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isToday) palette.ink else Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onDateSelected(mergeLocalDateWithTime(System.currentTimeMillis(), selectedDateMillis))
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "Today",
                            fontSize = 13.5.sp,
                            fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isToday) palette.surface else palette.textSecondary,
                            maxLines = 1
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isYesterday) palette.ink else Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onDateSelected(mergeLocalDateWithTime(yesterdayMillis, selectedDateMillis))
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "Yesterday",
                            fontSize = 13.5.sp,
                            fontWeight = if (isYesterday) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isYesterday) palette.surface else palette.textSecondary,
                            maxLines = 1
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isCustom) palette.ink else Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showDatePicker = true }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarToday,
                            contentDescription = null,
                            tint = if (isCustom) palette.surface else palette.textSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "Pick date",
                            fontSize = 13.5.sp,
                            fontWeight = if (isCustom) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isCustom) palette.surface else palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Time Picker Bar
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = palette.surface,
            border = BorderStroke(1.5.dp, palette.borderSubtle),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable { showTimePicker = true }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = "Time",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textSecondary
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = formattedTime,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.ink
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = palette.tint
                    ) {
                        Text(
                            text = "Change",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.accentText,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = localDateMillisToUtcMidnight(selectedDateMillis)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { utc ->
                            val pickedLocal = utcDateMillisToLocalNoon(utc)
                            onDateSelected(mergeLocalDateWithTime(pickedLocal, selectedDateMillis))
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Set date")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showTimePicker) {
        val cal = remember(selectedDateMillis) {
            Calendar.getInstance().apply { timeInMillis = selectedDateMillis }
        }
        val timeState = rememberTimePickerState(
            initialHour = cal.get(Calendar.HOUR_OF_DAY),
            initialMinute = cal.get(Calendar.MINUTE),
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Select time", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TimePicker(state = timeState)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "Now" to (-1 to -1),
                            "9:00 AM" to (9 to 0),
                            "1:30 PM" to (13 to 30),
                            "7:00 PM" to (19 to 0)
                        ).forEach { (label, hm) ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = palette.tint,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        if (hm.first < 0) {
                                            val nowCal = Calendar.getInstance()
                                            onDateSelected(
                                                applyTimeToDateMillis(
                                                    selectedDateMillis,
                                                    nowCal.get(Calendar.HOUR_OF_DAY),
                                                    nowCal.get(Calendar.MINUTE)
                                                )
                                            )
                                        } else {
                                            onDateSelected(
                                                applyTimeToDateMillis(selectedDateMillis, hm.first, hm.second)
                                            )
                                        }
                                        showTimePicker = false
                                    }
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.accentText,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDateSelected(applyTimeToDateMillis(selectedDateMillis, timeState.hour, timeState.minute))
                        showTimePicker = false
                    }
                ) {
                    Text("Set time")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
