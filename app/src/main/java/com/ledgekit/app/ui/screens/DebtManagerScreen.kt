package com.ledgekit.app.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import java.io.File
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.DebtEntryKind
import com.ledgekit.app.data.DebtManagerStore
import com.ledgekit.app.data.DebtPerson
import com.ledgekit.app.data.FeatureFlagsStore
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.theme.LedgeKitDesign

private enum class DebtFilter(val label: String) {
    ALL("All"),
    OWE_ME("Owe me"),
    I_OWE("I owe"),
    SETTLED("Settled")
}

private fun initialsFor(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    val first = parts.firstOrNull()?.firstOrNull()?.uppercaseChar()?.toString().orEmpty()
    val second = parts.getOrNull(1)?.firstOrNull()?.uppercaseChar()?.toString()
        ?: parts.firstOrNull()?.getOrNull(1)?.uppercaseChar()?.toString().orEmpty()
    return (first + second).ifBlank { "?" }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtManagerScreen(
    wallets: List<WalletEntity>,
    categories: List<CategoryEntity>,
    currencySymbol: String,
    onBack: () -> Unit,
    onLogToLedger: (TransactionEntity) -> Unit
) {
    val ctx = LocalContext.current
    val cs = LedgeKitDesign.colors
    val includeInExpenseTracker by FeatureFlagsStore.debtInExpenseTrackerFlow(ctx).collectAsState()

    var people by remember { mutableStateOf(DebtManagerStore.loadPeople(ctx)) }
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(DebtFilter.ALL) }

    var showAddDialog by remember { mutableStateOf(false) }
    var addTargetPerson by remember { mutableStateOf<DebtPerson?>(null) }
    var settleTargetPerson by remember { mutableStateOf<DebtPerson?>(null) }
    var historyTargetPerson by remember { mutableStateOf<DebtPerson?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
                val isSqlite = bytes.size >= 16 &&
                    String(bytes.copyOfRange(0, 15), Charsets.US_ASCII) == "SQLite format 3"
                val (updated, count) = if (isSqlite) {
                    val tmp = File(ctx.cacheDir, "dm_import_temp.db")
                    tmp.writeBytes(bytes)
                    try {
                        DebtManagerStore.importFromDmV8Sqlite(ctx, tmp)
                    } finally {
                        tmp.delete()
                    }
                } else {
                    DebtManagerStore.importJsonString(ctx, String(bytes, Charsets.UTF_8))
                }
                people = updated
                Toast.makeText(ctx, "Imported $count debt records", Toast.LENGTH_LONG).show()
            }.onFailure { err ->
                Toast.makeText(ctx, "Import failed: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val jsonOut = DebtManagerStore.exportJsonString(ctx)
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(jsonOut.toByteArray(Charsets.UTF_8)) }
                Toast.makeText(ctx, "Exported Debt Manager backup", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(ctx, "Export failed: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val totals = remember(people) { DebtManagerStore.computeGlobalTotals(people) }
    val filteredPeople = remember(people, searchQuery, activeFilter) {
        val q = searchQuery.trim().lowercase()
        people
            .map { it to DebtManagerStore.computePersonStats(it) }
            .filter { (p, stats) ->
                val filterOk = when (activeFilter) {
                    DebtFilter.ALL -> true
                    DebtFilter.OWE_ME -> stats.netPaise > 0L
                    DebtFilter.I_OWE -> stats.netPaise < 0L
                    DebtFilter.SETTLED -> stats.netPaise == 0L
                }
                val searchOk = q.isEmpty() ||
                    p.name.lowercase().contains(q) ||
                    p.phone.lowercase().contains(q)
                filterOk && searchOk
            }
            .sortedByDescending { (_, stats) -> kotlin.math.abs(stats.netPaise) }
    }

    val gaveColor = if (cs.isDark) Color(0xFF34D399) else Color(0xFF15803D)
    val borrowedColor = if (cs.isDark) Color(0xFFF87171) else Color(0xFFDC2626)

    Scaffold(
        containerColor = cs.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Debt Manager",
                        fontWeight = FontWeight.Bold,
                        color = cs.textPrimary
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = cs.textPrimary
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { importLauncher.launch(arrayOf("*/*")) }) {
                        Icon(
                            Icons.Default.FileUpload,
                            contentDescription = "Import Debt Manager (.json or DM-v8 .db)",
                            tint = cs.textPrimary
                        )
                    }
                    IconButton(onClick = { exportLauncher.launch("ledgekit-debt-manager.json") }) {
                        Icon(
                            Icons.Default.FileDownload,
                            contentDescription = "Export Debt Manager JSON",
                            tint = cs.textPrimary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = cs.background)
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    addTargetPerson = null
                    showAddDialog = true
                },
                icon = { Icon(Icons.Default.Add, contentDescription = "Add Record") },
                text = { Text("Add Record", fontWeight = FontWeight.SemiBold) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = Color.White
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Isolation / Expense Tracker sync config banner
            item(key = "debt_mode_banner") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cs.surfacePrimary,
                    border = BorderStroke(1.dp, cs.borderSecondary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                text = "Include in Expense Tracker",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = cs.textPrimary
                            )
                            Text(
                                text = if (includeInExpenseTracker) {
                                    "ON · Counted in monthly balance & shown in Activity"
                                } else {
                                    "OFF · Isolated here, excluded from monthly balance & Home"
                                },
                                fontSize = 11.5.sp,
                                color = cs.textSecondary
                            )
                        }
                        Switch(
                            checked = includeInExpenseTracker,
                            onCheckedChange = { enabled ->
                                FeatureFlagsStore.setDebtInExpenseTrackerEnabled(ctx, enabled)
                                Toast.makeText(
                                    ctx,
                                    if (enabled) "Debt included in Expense Tracker" else "Debt isolated in Debt Manager",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        )
                    }
                }
            }

            // Hero Summary Card
            item(key = "debt_hero_card") {
                val netPrefix = when {
                    totals.netPaise > 0L -> "+"
                    totals.netPaise < 0L -> "-"
                    else -> ""
                }
                val netColor = when {
                    totals.netPaise > 0L -> gaveColor
                    totals.netPaise < 0L -> borrowedColor
                    else -> cs.textPrimary
                }
                val totalVol = (totals.toReceivePaise + totals.toPayPaise).coerceAtLeast(1L)
                val gaveFraction = if (totals.toReceivePaise + totals.toPayPaise == 0L) {
                    0.5f
                } else {
                    (totals.toReceivePaise.toFloat() / totalVol.toFloat()).coerceIn(0.05f, 0.95f)
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = cs.surfacePrimary,
                    border = BorderStroke(1.dp, cs.borderSecondary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column {
                                Text(
                                    text = "Net Debt Position",
                                    fontSize = 12.5.sp,
                                    color = cs.textSecondary
                                )
                                Text(
                                    text = "$netPrefix${formatINR(Money.fromPaise(kotlin.math.abs(totals.netPaise)), currencySymbol)}",
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = netColor
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = cs.surfaceSecondary
                            ) {
                                Text(
                                    text = "${totals.oweMeCount + totals.iOweCount} active",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = cs.textSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = gaveColor.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, gaveColor.copy(alpha = 0.28f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("↗ I Gave (To Receive)", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = gaveColor)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = formatINR(Money.fromPaise(totals.toReceivePaise), currencySymbol),
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = cs.textPrimary
                                    )
                                    Text(
                                        text = "${totals.oweMeCount} ${if (totals.oweMeCount == 1) "person owes" else "people owe"} you",
                                        fontSize = 11.sp,
                                        color = cs.textSecondary
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = borrowedColor.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, borrowedColor.copy(alpha = 0.28f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("↙ I Borrowed (To Pay)", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = borrowedColor)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = formatINR(Money.fromPaise(totals.toPayPaise), currencySymbol),
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = cs.textPrimary
                                    )
                                    Text(
                                        text = "You owe ${totals.iOweCount} ${if (totals.iOweCount == 1) "person" else "people"}",
                                        fontSize = 11.sp,
                                        color = cs.textSecondary
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(cs.surfaceSecondary),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(gaveFraction)
                                    .fillMaxSize()
                                    .background(gaveColor)
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f - gaveFraction)
                                    .fillMaxSize()
                                    .background(borrowedColor)
                            )
                        }
                    }
                }
            }

            // Search & Filter Bar
            item(key = "debt_search_filters") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search person or phone…") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(DebtFilter.entries) { filter ->
                            val count = when (filter) {
                                DebtFilter.ALL -> people.size
                                DebtFilter.OWE_ME -> totals.oweMeCount
                                DebtFilter.I_OWE -> totals.iOweCount
                                DebtFilter.SETTLED -> totals.settledCount
                            }
                            FilterChip(
                                selected = activeFilter == filter,
                                onClick = { activeFilter = filter },
                                label = { Text("${filter.label} ($count)") }
                            )
                        }
                    }
                }
            }

            if (filteredPeople.isEmpty()) {
                item(key = "debt_empty_state") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cs.surfacePrimary,
                        border = BorderStroke(1.dp, cs.borderSecondary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "No lend or borrow records yet",
                                fontWeight = FontWeight.Bold,
                                color = cs.textPrimary
                            )
                            Text(
                                text = "Tap + Add Record to pick a person from Contacts or type a name manually.",
                                fontSize = 12.5.sp,
                                color = cs.textSecondary
                            )
                        }
                    }
                }
            } else {
                items(filteredPeople, key = { it.first.id }) { (person, stats) ->
                    val isSettled = stats.netPaise == 0L
                    val isOweMe = stats.netPaise > 0L
                    val amtColor = when {
                        isSettled -> cs.textSecondary
                        isOweMe -> gaveColor
                        else -> borrowedColor
                    }
                    val dirLabel = when {
                        isSettled -> "All settled"
                        isOweMe -> "Owes you"
                        else -> "You owe"
                    }

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = cs.surfacePrimary,
                        border = BorderStroke(1.dp, cs.borderSecondary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { historyTargetPerson = person },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(Color(person.colorHex)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = initialsFor(person.name),
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = person.name,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            color = cs.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (person.fromContacts) {
                                            Icon(
                                                Icons.Default.Phone,
                                                contentDescription = "From Contacts",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${person.phone.ifBlank { "Manual entry" }} · ${person.entries.size} ${if (person.entries.size == 1) "record" else "records"}",
                                        fontSize = 12.sp,
                                        color = cs.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = if (isSettled) {
                                            formatINR(0.0, currencySymbol)
                                        } else {
                                            formatINR(Money.fromPaise(stats.remainingPaise), currencySymbol)
                                        },
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 15.5.sp,
                                        color = amtColor
                                    )
                                    Text(dirLabel, fontSize = 11.5.sp, color = cs.textSecondary)
                                }
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Settled ${formatINR(Money.fromPaise(stats.settledPaise), currencySymbol)} of ${formatINR(Money.fromPaise(stats.principalPaise), currencySymbol)}",
                                        fontSize = 11.5.sp,
                                        color = cs.textSecondary
                                    )
                                    Text(
                                        text = "${stats.progressPct}%",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = cs.textSecondary
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { stats.progressPct / 100f },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(999.dp)),
                                    color = if (isSettled) gaveColor else MaterialTheme.colorScheme.primary,
                                    trackColor = cs.surfaceSecondary
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!isSettled) {
                                    Button(
                                        onClick = { settleTargetPerson = person },
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                    ) {
                                        Text("Settle", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        addTargetPerson = person
                                        showAddDialog = true
                                    },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Text("+ Entry", fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = { historyTargetPerson = person },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Text("History", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddDebtRecordDialog(
            preselectedPerson = addTargetPerson,
            includeInExpenseTracker = includeInExpenseTracker,
            wallets = wallets,
            currencySymbol = currencySymbol,
            onDismiss = {
                showAddDialog = false
                addTargetPerson = null
            },
            onSave = { name, phone, fromContacts, kind, amountPaise, note, walletId ->
                val now = System.currentTimeMillis()
                people = DebtManagerStore.addRecord(
                    context = ctx,
                    personName = name,
                    phone = phone,
                    fromContacts = fromContacts,
                    kind = kind,
                    amountPaise = amountPaise,
                    note = note,
                    dateMillis = now,
                    linkedWalletId = walletId,
                    existingPersonId = addTargetPerson?.id
                )
                if (includeInExpenseTracker && walletId != null) {
                    val defaultCatId = categories.firstOrNull { !it.isIncome }?.id ?: categories.firstOrNull()?.id ?: 1L
                    val txType = if (kind == DebtEntryKind.GAVE) TxType.LENT else TxType.BORROWED
                    val titlePrefix = if (kind == DebtEntryKind.GAVE) "Lent to" else "Borrowed from"
                    onLogToLedger(
                        TransactionEntity(
                            walletId = walletId,
                            categoryId = defaultCatId,
                            title = "$titlePrefix $name",
                            note = note.ifBlank { "[Loan: $name]" },
                            amount = Money.fromPaise(amountPaise),
                            amountPaise = amountPaise,
                            type = txType,
                            dateMillis = now,
                            isPaid = true
                        )
                    )
                }
                showAddDialog = false
                addTargetPerson = null
                Toast.makeText(
                    ctx,
                    "Saved ${if (kind == DebtEntryKind.GAVE) "Gave" else "Borrowed"} ${formatINR(Money.fromPaise(amountPaise), currencySymbol)}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    settleTargetPerson?.let { target ->
        DebtSettlementDialog(
            person = target,
            currencySymbol = currencySymbol,
            onDismiss = { settleTargetPerson = null },
            onConfirm = { amountPaise, note ->
                people = DebtManagerStore.recordSettlement(
                    context = ctx,
                    personId = target.id,
                    amountPaise = amountPaise,
                    note = note
                )
                settleTargetPerson = null
                Toast.makeText(
                    ctx,
                    "Settled ${formatINR(Money.fromPaise(amountPaise), currencySymbol)} with ${target.name}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    historyTargetPerson?.let { target ->
        val fresh = people.firstOrNull { it.id == target.id }
        if (fresh == null) {
            historyTargetPerson = null
        } else {
            DebtPersonHistoryDialog(
                person = fresh,
                currencySymbol = currencySymbol,
                onDismiss = { historyTargetPerson = null },
                onSettle = {
                    historyTargetPerson = null
                    settleTargetPerson = fresh
                },
                onAddMore = {
                    historyTargetPerson = null
                    addTargetPerson = fresh
                    showAddDialog = true
                },
                onDeleteEntry = { entryId ->
                    people = DebtManagerStore.deleteEntry(ctx, fresh.id, entryId)
                    Toast.makeText(ctx, "Entry deleted", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }
}
