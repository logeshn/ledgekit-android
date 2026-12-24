package com.ledgekit.app.ui.screens

import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.NorthEast
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SouthWest
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.DebtEntry
import com.ledgekit.app.data.DebtEntryKind
import com.ledgekit.app.data.DebtGlobalTotals
import com.ledgekit.app.data.DebtManagerStore
import com.ledgekit.app.data.DebtPerson
import com.ledgekit.app.data.DebtPersonStats
import com.ledgekit.app.data.FeatureFlagsStore
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.theme.ColorSystem
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitCategoryColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitLetterSpacing
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal data class DebtPalette(
    val canvas: Color,
    val surface: Color,
    val ink: Color,
    val textSecondary: Color,
    val muted: Color,
    val accent: Color,
    val accentText: Color,
    val tint: Color,
    val neutral: Color,
    val segTrack: Color,
    val borderSubtle: Color,
    val borderStrong: Color,
    val divider: Color,
    val err: Color,
    val ok: Color,
    val errSurface: Color,
    val okSurface: Color,
    val btn: Color,
    val btnText: Color,
    val handle: Color
)

internal fun debtPaletteFor(cs: ColorSystem): DebtPalette = DebtPalette(
    canvas = cs.background,
    surface = cs.surfacePrimary,
    ink = cs.textPrimary,
    textSecondary = cs.textSecondary,
    muted = cs.textTertiary,
    accent = cs.actionPrimary,
    accentText = if (cs.isDark) CoreColors.Primary200 else CoreColors.Primary700,
    tint = cs.actionPrimary.copy(alpha = if (cs.isDark) 0.24f else 0.14f),
    neutral = cs.surfaceSecondary,
    segTrack = cs.surfaceSecondarySubtle,
    borderSubtle = cs.borderPrimary,
    borderStrong = cs.borderSecondary,
    divider = cs.borderSecondary,
    err = cs.textError,
    ok = cs.textSuccess,
    errSurface = cs.surfaceErrorSubtle,
    okSurface = cs.surfaceSuccessSubtle,
    btn = cs.actionPrimary,
    btnText = CoreColors.Grayscale00,
    handle = cs.borderPrimary
)

private enum class DebtFilter(val label: String) {
    ALL("All"),
    OWE_ME("Owe me"),
    I_OWE("I owe"),
    SETTLED("Settled")
}

private enum class DebtViewMode { PEOPLE, TRANSACTIONS }

private enum class DebtTxFilter(val label: String) {
    ALL("All"),
    GAVE("I gave"),
    BORROWED("I borrowed"),
    SETTLED("Settled")
}

private val DEBT_AVATAR_COLORS = listOf(
    CoreColors.Primary500,
    CoreColors.Green700,
    CoreColors.Yellow800,
    LedgeKitCategoryColors.IndigoDeep,
    LedgeKitCategoryColors.TealDeep,
    CoreColors.Yellow700,
    LedgeKitCategoryColors.RoseDeep,
    CoreColors.Primary700
)

internal fun debtInitialsFor(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    val first = parts.firstOrNull()?.firstOrNull()?.uppercaseChar()?.toString().orEmpty()
    val second = parts.getOrNull(1)?.firstOrNull()?.uppercaseChar()?.toString()
        ?: parts.firstOrNull()?.getOrNull(1)?.uppercaseChar()?.toString().orEmpty()
    return (first + second).ifBlank { "?" }
}

internal fun debtAvatarColorFor(person: DebtPerson): Color {
    val idx = (person.name.hashCode() and 0x7FFFFFFF) % DEBT_AVATAR_COLORS.size
    return DEBT_AVATAR_COLORS[idx]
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
    val palette = remember(cs) { debtPaletteFor(cs) }
    val includeInExpenseTracker by FeatureFlagsStore.debtInExpenseTrackerFlow(ctx).collectAsState()

    var people by remember { mutableStateOf(DebtManagerStore.loadPeople(ctx)) }
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(DebtFilter.ALL) }
    var viewMode by remember { mutableStateOf(DebtViewMode.PEOPLE) }
    var txFilter by remember { mutableStateOf(DebtTxFilter.ALL) }
    var txSortDesc by remember { mutableStateOf(true) }

    var showSettingsSheet by remember { mutableStateOf(false) }
    var pendingReplaceImport by remember { mutableStateOf(false) }
    var showAddSheet by remember { mutableStateOf(false) }
    var addTargetPerson by remember { mutableStateOf<DebtPerson?>(null) }
    var settleTargetPerson by remember { mutableStateOf<DebtPerson?>(null) }
    var historyTargetPerson by remember { mutableStateOf<DebtPerson?>(null) }

    val ioScope = rememberCoroutineScope()

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val replaceFlag = pendingReplaceImport
            ioScope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
                        val isSqlite = bytes.size >= 16 &&
                            String(bytes.copyOfRange(0, 15), Charsets.US_ASCII) == "SQLite format 3"
                        if (isSqlite) {
                            val tmp = File(ctx.cacheDir, "dm_import_temp.db")
                            tmp.writeBytes(bytes)
                            try {
                                DebtManagerStore.importFromDmV8Sqlite(ctx, tmp, replaceExisting = replaceFlag)
                            } finally {
                                tmp.delete()
                            }
                        } else {
                            DebtManagerStore.importJsonString(
                                ctx,
                                String(bytes, Charsets.UTF_8),
                                replaceExisting = replaceFlag
                            )
                        }
                    }
                }.onSuccess { (updated, count) ->
                    people = updated
                    showSettingsSheet = false
                    val verb = if (replaceFlag) "Replaced with" else "Imported"
                    Toast.makeText(ctx, "$verb $count debt records", Toast.LENGTH_LONG).show()
                }.onFailure { err ->
                    Toast.makeText(ctx, "Import failed: ${err.message}", Toast.LENGTH_LONG).show()
                }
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
                Toast.makeText(ctx, "Exported all debts", Toast.LENGTH_SHORT).show()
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

    val totalEntryCount = remember(people) { people.sumOf { it.entries.size } }
    val flatTransactions = remember(people, searchQuery, txFilter, txSortDesc) {
        val q = searchQuery.trim().lowercase(Locale.getDefault())
        val all = people.flatMap { person ->
            person.entries.map { entry -> person to entry }
        }.filter { (person, entry) ->
            val kindOk = when (txFilter) {
                DebtTxFilter.ALL -> true
                DebtTxFilter.GAVE -> entry.kind == DebtEntryKind.GAVE
                DebtTxFilter.BORROWED -> entry.kind == DebtEntryKind.BORROWED
                DebtTxFilter.SETTLED -> entry.kind == DebtEntryKind.SETTLE_RECEIVED || entry.kind == DebtEntryKind.SETTLE_PAID
            }
            val searchOk = q.isEmpty() ||
                person.name.lowercase(Locale.getDefault()).contains(q) ||
                person.phone.lowercase(Locale.getDefault()).contains(q) ||
                entry.note.lowercase(Locale.getDefault()).contains(q)
            kindOk && searchOk
        }
        if (txSortDesc) all.sortedByDescending { (_, entry) -> entry.dateMillis }
        else all.sortedBy { (_, entry) -> entry.dateMillis }
    }

    Scaffold(
        containerColor = palette.canvas,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Debt manager",
                        fontSize = LedgeKitTextStyles.Heading5.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = palette.ink
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showSettingsSheet = true }) {
                        Icon(
                            Icons.Default.Tune,
                            contentDescription = "Debt settings",
                            tint = palette.ink
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = palette.canvas)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    addTargetPerson = null
                    showAddSheet = true
                },
                shape = RoundedCornerShape(16.dp),
                containerColor = palette.btn,
                contentColor = palette.btnText
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add record")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "debt_hero_card") {
                DebtHeroSummaryCard(
                    totals = totals,
                    currencySymbol = currencySymbol,
                    palette = palette
                )
            }

            item(key = "debt_view_switch") {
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
                        listOf(
                            Triple(DebtViewMode.PEOPLE, "People", people.size),
                            Triple(DebtViewMode.TRANSACTIONS, "Transactions", totalEntryCount)
                        ).forEach { (mode, label, count) ->
                            val selected = viewMode == mode
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) palette.surface else Color.Transparent,
                                shadowElevation = if (selected) 2.dp else 0.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { viewMode = mode }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) palette.ink else palette.textSecondary
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (selected) palette.tint else palette.neutral
                                    ) {
                                        Text(
                                            text = count.toString(),
                                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (selected) palette.accentText else palette.textSecondary,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (viewMode == DebtViewMode.TRANSACTIONS) {
                item(key = "debt_tx_stats") {
                    val sumGave = flatTransactions.filter { it.second.kind == DebtEntryKind.GAVE }.sumOf { it.second.amountPaise }
                    val sumBorrowed = flatTransactions.filter { it.second.kind == DebtEntryKind.BORROWED }.sumOf { it.second.amountPaise }
                    val sumSettled = flatTransactions.filter {
                        it.second.kind == DebtEntryKind.SETTLE_RECEIVED || it.second.kind == DebtEntryKind.SETTLE_PAID
                    }.sumOf { it.second.amountPaise }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            Triple("Gave", formatINR(Money.fromPaise(sumGave), currencySymbol), palette.ok),
                            Triple("Borrowed", formatINR(Money.fromPaise(sumBorrowed), currencySymbol), palette.err),
                            Triple("Settled", formatINR(Money.fromPaise(sumSettled), currencySymbol), palette.ink)
                        ).forEach { (title, amount, color) ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = palette.surface,
                                border = BorderStroke(1.dp, palette.borderSubtle),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = title,
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.textSecondary
                                    )
                                    Text(
                                        text = amount,
                                        fontSize = LedgeKitTextStyles.Body3.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        color = color,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "debt_tx_search_sort") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Search,
                                    contentDescription = null,
                                    tint = palette.muted,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            placeholder = {
                                Text(
                                    text = "Search person or note",
                                    color = palette.muted,
                                    fontSize = LedgeKitTextStyles.Body6.fontSize
                                )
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
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = palette.surface,
                            border = BorderStroke(1.5.dp, palette.borderSubtle),
                            modifier = Modifier
                                .height(54.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { txSortDesc = !txSortDesc }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    Icons.Default.SwapVert,
                                    contentDescription = "Sort order",
                                    tint = palette.ink,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (txSortDesc) "Newest" else "Oldest",
                                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.ink
                                )
                            }
                        }
                    }
                }

                item(key = "debt_tx_filters") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(DebtTxFilter.entries) { filter ->
                            val selected = txFilter == filter
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = if (selected) palette.tint else palette.surface,
                                border = BorderStroke(
                                    1.5.dp,
                                    if (selected) palette.accent else palette.borderSubtle
                                ),
                                modifier = Modifier
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .clickable { txFilter = filter }
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                ) {
                                    Text(
                                        text = filter.label,
                                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (selected) palette.accentText else palette.textSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "debt_tx_meta") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${flatTransactions.size} ${if (flatTransactions.size == 1) "entry" else "entries"} · Flat list",
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            color = palette.textSecondary
                        )
                        Text(
                            text = if (txSortDesc) "Date & time ↓" else "Date & time ↑",
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            color = palette.textSecondary
                        )
                    }
                }

                if (flatTransactions.isEmpty()) {
                    item(key = "debt_tx_empty") {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = palette.surface,
                            border = BorderStroke(1.dp, palette.borderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No matching transactions.",
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                color = palette.textSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 32.dp)
                            )
                        }
                    }
                } else {
                    item(key = "debt_tx_flat_list") {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = palette.surface,
                            border = BorderStroke(1.dp, palette.borderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                flatTransactions.forEachIndexed { idx, (person, entry) ->
                                    DebtFlatTransactionRow(
                                        person = person,
                                        entry = entry,
                                        currencySymbol = currencySymbol,
                                        palette = palette,
                                        onClick = { historyTargetPerson = person }
                                    )
                                    if (idx < flatTransactions.lastIndex) {
                                        HorizontalDivider(thickness = 1.dp, color = palette.divider)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
            item(key = "debt_search") {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    leadingIcon = {
                        Icon(
                            Icons.Default.Search,
                            contentDescription = null,
                            tint = palette.muted,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    placeholder = {
                        Text(
                            text = "Search person or phone",
                            color = palette.muted,
                            fontSize = LedgeKitTextStyles.Body6.fontSize
                        )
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
            }

            item(key = "debt_filters") {
                val filterCounts = mapOf(
                    DebtFilter.ALL to people.size,
                    DebtFilter.OWE_ME to totals.oweMeCount,
                    DebtFilter.I_OWE to totals.iOweCount,
                    DebtFilter.SETTLED to totals.settledCount
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(DebtFilter.entries) { filter ->
                        val selected = activeFilter == filter
                        val count = filterCounts[filter] ?: 0
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = if (selected) palette.tint else palette.surface,
                            border = BorderStroke(
                                1.5.dp,
                                if (selected) palette.accent else palette.borderSubtle
                            ),
                            modifier = Modifier
                                .height(44.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .clickable { activeFilter = filter }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = filter.label,
                                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) palette.accentText else palette.textSecondary
                                )
                                if (filter != DebtFilter.SETTLED || count > 0) {
                                    Text(
                                        text = count.toString(),
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        color = (if (selected) palette.accentText else palette.textSecondary)
                                            .copy(alpha = 0.85f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (filteredPeople.isEmpty()) {
                item(key = "debt_empty") {
                    val emptyMsg = when {
                        activeFilter == DebtFilter.I_OWE -> "You do not owe anyone right now."
                        activeFilter == DebtFilter.SETTLED -> "No settled records yet."
                        searchQuery.isNotBlank() -> "No one matches that search."
                        else -> "No lend or borrow records yet. Tap Add record or open Debt settings to import."
                    }
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = palette.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = emptyMsg,
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            color = palette.textSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 32.dp)
                        )
                    }
                }
            } else {
                items(filteredPeople, key = { (person, _) -> person.id }) { (person, stats) ->
                    DebtPersonCard(
                        person = person,
                        stats = stats,
                        currencySymbol = currencySymbol,
                        palette = palette,
                        onOpenDetail = { historyTargetPerson = person },
                        onOpenSettle = { settleTargetPerson = person },
                        onOpenAdd = {
                            addTargetPerson = person
                            showAddSheet = true
                        }
                    )
                }
            }
            }
        }
    }

    if (showSettingsSheet) {
        DebtSettingsSheet(
            includeInExpenseTracker = includeInExpenseTracker,
            palette = palette,
            onToggleInclude = { enabled ->
                FeatureFlagsStore.setDebtInExpenseTrackerEnabled(ctx, enabled)
            },
            onExportAll = {
                exportLauncher.launch("ledgekit-debt-manager.json")
            },
            onImport = { replaceAll ->
                pendingReplaceImport = replaceAll
                importLauncher.launch(arrayOf("*/*"))
            },
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (showAddSheet) {
        AddDebtRecordSheet(
            preselectedPerson = addTargetPerson,
            recentPeople = people,
            includeInExpenseTracker = includeInExpenseTracker,
            wallets = wallets,
            currencySymbol = currencySymbol,
            palette = palette,
            onDismiss = {
                showAddSheet = false
                addTargetPerson = null
            },
            onSave = { name, phone, fromContacts, kind, amountPaise, note, dateMillis, walletId ->
                people = DebtManagerStore.addRecord(
                    context = ctx,
                    personName = name,
                    phone = phone,
                    fromContacts = fromContacts,
                    kind = kind,
                    amountPaise = amountPaise,
                    note = note,
                    dateMillis = dateMillis,
                    linkedWalletId = walletId,
                    existingPersonId = addTargetPerson?.id
                )
                if (includeInExpenseTracker && walletId != null) {
                    val defaultCatId = categories.firstOrNull { !it.isIncome }?.id
                        ?: categories.firstOrNull()?.id ?: 1L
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
                            dateMillis = dateMillis,
                            isPaid = true
                        )
                    )
                }
                showAddSheet = false
                addTargetPerson = null
                Toast.makeText(
                    ctx,
                    "Saved ${if (kind == DebtEntryKind.GAVE) "I gave" else "I borrowed"} ${formatINR(Money.fromPaise(amountPaise), currencySymbol)}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    settleTargetPerson?.let { target ->
        DebtSettlementSheet(
            person = target,
            currencySymbol = currencySymbol,
            palette = palette,
            onDismiss = { settleTargetPerson = null },
            onConfirm = { amountPaise, note, dateMillis ->
                people = DebtManagerStore.recordSettlement(
                    context = ctx,
                    personId = target.id,
                    amountPaise = amountPaise,
                    note = note,
                    dateMillis = dateMillis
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
            DebtPersonHistorySheet(
                person = fresh,
                currencySymbol = currencySymbol,
                palette = palette,
                onDismiss = { historyTargetPerson = null },
                onSettle = {
                    historyTargetPerson = null
                    settleTargetPerson = fresh
                },
                onAddMore = {
                    historyTargetPerson = null
                    addTargetPerson = fresh
                    showAddSheet = true
                },
                onDeleteEntry = { entryId ->
                    people = DebtManagerStore.deleteEntry(ctx, fresh.id, entryId)
                    Toast.makeText(ctx, "Entry deleted", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }
}

@Composable
private fun DebtHeroSummaryCard(
    totals: DebtGlobalTotals,
    currencySymbol: String,
    palette: DebtPalette
) {
    val activeCount = totals.oweMeCount + totals.iOweCount
    val netSign = when {
        totals.netPaise > 0L -> "+"
        totals.netPaise < 0L -> "-"
        else -> ""
    }
    val netColor = when {
        totals.netPaise > 0L -> palette.ok
        totals.netPaise < 0L -> palette.err
        else -> palette.ink
    }
    val oweMeSub = if (totals.oweMeCount == 1) "1 owes you" else "${totals.oweMeCount} owe you"
    val iOweSub = "You owe ${totals.iOweCount}"

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = palette.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "NET DEBT POSITION",
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = LedgeKitLetterSpacing.Wider,
                    color = palette.textSecondary
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = palette.neutral
                ) {
                    Text(
                        text = "$activeCount active",
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }

            Text(
                text = "$netSign${formatINR(Money.fromPaise(kotlin.math.abs(totals.netPaise)), currencySymbol)}",
                fontSize = LedgeKitTextStyles.Heading3.fontSize,
                fontWeight = FontWeight.SemiBold,
                color = netColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = palette.okSurface,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Default.NorthEast,
                                contentDescription = null,
                                tint = palette.ok,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "I gave",
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.ok
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = formatINR(Money.fromPaise(totals.toReceivePaise), currencySymbol),
                            fontSize = LedgeKitTextStyles.Title1.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = oweMeSub,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = palette.errSurface,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Default.SouthWest,
                                contentDescription = null,
                                tint = palette.err,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "I borrowed",
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.err
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = formatINR(Money.fromPaise(totals.toPayPaise), currencySymbol),
                            fontSize = LedgeKitTextStyles.Title1.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = iOweSub,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            color = palette.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DebtPersonCard(
    person: DebtPerson,
    stats: DebtPersonStats,
    currencySymbol: String,
    palette: DebtPalette,
    onOpenDetail: () -> Unit,
    onOpenSettle: () -> Unit,
    onOpenAdd: () -> Unit
) {
    val isSettled = stats.netPaise == 0L
    val isOweMe = stats.netPaise > 0L
    val amountColor = when {
        isSettled -> palette.textSecondary
        isOweMe -> palette.ok
        else -> palette.err
    }
    val dirLabel = when {
        isSettled -> "All settled"
        isOweMe -> "Owes you"
        else -> "You owe"
    }
    val recCount = person.entries.size
    val recText = if (recCount == 1) "1 record" else "$recCount records"
    val subtitle = "${person.phone.ifBlank { "Manual entry" }} · $recText"

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = palette.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenDetail),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(debtAvatarColorFor(person)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = debtInitialsFor(person.name),
                        fontSize = LedgeKitTextStyles.Body3.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = CoreColors.Grayscale00
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = person.name,
                        fontSize = LedgeKitTextStyles.Body3.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        color = palette.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (isSettled) "${currencySymbol}0" else formatINR(Money.fromPaise(stats.remainingPaise), currencySymbol),
                        fontSize = LedgeKitTextStyles.Title2.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = amountColor
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = dirLabel,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        color = palette.textSecondary
                    )
                }
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Settled ${formatINR(Money.fromPaise(stats.settledPaise), currencySymbol)} of ${formatINR(Money.fromPaise(stats.principalPaise), currencySymbol)}",
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        color = palette.textSecondary
                    )
                    Text(
                        text = "${stats.progressPct}%",
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { stats.progressPct / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = if (isSettled) palette.ok else palette.accent,
                    trackColor = palette.segTrack
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!isSettled) {
                    Button(
                        onClick = onOpenSettle,
                        modifier = Modifier
                            .weight(1.2f)
                            .height(44.dp),
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.btn,
                            contentColor = palette.btnText
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Settle", fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
                OutlinedButton(
                    onClick = onOpenAdd,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.5.dp, palette.borderStrong),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.ink),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Entry", fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenDetail,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.5.dp, palette.borderStrong),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.ink),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("History", fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }
}


private fun formatFlatTxDateShort(millis: Long): String {
    val target = Calendar.getInstance().apply { timeInMillis = millis }
    val today = Calendar.getInstance()
    val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
    val sameToday = target.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
        target.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)
    val sameYest = target.get(Calendar.YEAR) == yesterday.get(Calendar.YEAR) &&
        target.get(Calendar.DAY_OF_YEAR) == yesterday.get(Calendar.DAY_OF_YEAR)
    return when {
        sameToday -> "Today"
        sameYest -> "Yesterday"
        else -> SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(millis))
    }
}

@Composable
private fun DebtFlatTransactionRow(
    person: DebtPerson,
    entry: DebtEntry,
    currencySymbol: String,
    palette: DebtPalette,
    onClick: () -> Unit
) {
    val isGave = entry.kind == DebtEntryKind.GAVE
    val isBorrowed = entry.kind == DebtEntryKind.BORROWED
    val badgeBg = when {
        isGave -> palette.okSurface
        isBorrowed -> palette.errSurface
        else -> palette.tint
    }
    val badgeFg = when {
        isGave -> palette.ok
        isBorrowed -> palette.err
        else -> palette.accentText
    }
    val icon = when {
        isGave -> Icons.Default.NorthEast
        isBorrowed -> Icons.Default.SouthWest
        else -> Icons.Default.Check
    }
    val pillLabel = when {
        isGave -> "Gave"
        isBorrowed -> "Borrowed"
        else -> "Settled"
    }
    val amtColor = when {
        isGave -> palette.ok
        isBorrowed -> palette.err
        else -> palette.ink
    }
    val sign = when {
        isGave -> "+"
        isBorrowed -> "−"
        else -> ""
    }
    val dateShort = formatFlatTxDateShort(entry.dateMillis)
    val timeText = formatDebtTime12(entry.dateMillis)
    val subText = if (entry.note.isNotBlank()) "$dateShort · ${entry.note}" else dateShort

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = badgeBg,
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = pillLabel,
                    tint = badgeFg,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Text(
                    text = person.name,
                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = badgeBg
                ) {
                    Text(
                        text = pillLabel,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = subText,
                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "$sign${formatINR(Money.fromPaise(entry.amountPaise), currencySymbol)}",
                fontSize = LedgeKitTextStyles.Body3.fontSize,
                fontWeight = FontWeight.SemiBold,
                color = amtColor,
                maxLines = 1
            )
            Text(
                text = timeText,
                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                color = palette.muted,
                maxLines = 1
            )
        }
    }
}
