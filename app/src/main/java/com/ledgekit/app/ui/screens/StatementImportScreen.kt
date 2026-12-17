package com.ledgekit.app.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.AssociatedTitleEntity
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.ReviewableStatementItem
import com.ledgekit.app.data.StatementExtractionResult
import com.ledgekit.app.data.StatementFileExtractor
import com.ledgekit.app.data.StatementImportParser
import com.ledgekit.app.data.StatementImportReconciler
import com.ledgekit.app.data.StatementMatchStatus
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.ParsedStatementEntry
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.UpiNotificationCaptureStore
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.theme.LedgeKitDesign
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class StatementFilter(val label: String) {
    ALL("All"),
    NEW("Ready to Add"),
    EXPENSE("Expenses"),
    INCOME("Income"),
    TRANSFER("Transfers"),
    DUPLICATES("Duplicates")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatementImportScreen(
    wallets: List<WalletEntity>,
    categories: List<CategoryEntity>,
    existingTransactions: List<TransactionEntity>,
    associatedTitles: List<AssociatedTitleEntity>,
    defaultWalletId: Long?,
    onBack: () -> Unit,
    onSuppressRelock: () -> Unit = {},
    onRelockRestored: () -> Unit = {},
    onSaveUpiCategoryRule: (String, Long) -> Unit = { _, _ -> },
    onImportTransactions: (List<TransactionEntity>, (Result<Int>) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isParsing by remember { mutableStateOf(false) }
    var isImporting by remember { mutableStateOf(false) }
    var sourceLabel by remember { mutableStateOf<String?>(null) }
    var loadedFileName by remember { mutableStateOf<String?>(null) }
    var warnings by remember { mutableStateOf<List<String>>(emptyList()) }
    var items by remember { mutableStateOf<List<ReviewableStatementItem>>(emptyList()) }
    var activeFilter by remember { mutableStateOf(StatementFilter.ALL) }
    var ignoreIncome by remember { mutableStateOf(false) }
    var ignoreExpense by remember { mutableStateOf(false) }
    var globalWalletId by remember(defaultWalletId, wallets) {
        mutableStateOf(
            defaultWalletId?.takeIf { id -> wallets.any { it.id == id } }
                ?: wallets.firstOrNull()?.id
                ?: 1L
        )
    }

    var showPasteDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<ReviewableStatementItem?>(null) }
    var pendingPasswordUri by remember { mutableStateOf<Uri?>(null) }
    var pendingPasswordFileName by remember { mutableStateOf("") }
    var pendingWrongPassword by remember { mutableStateOf(false) }
    var loadedLiveIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    val walletMap = remember(wallets) { wallets.associateBy { it.id } }
    val categoryMap = remember(categories) { categories.associateBy { it.id } }

    fun processParsedText(rawText: String, fileName: String?, ocrFallback: Boolean = false) {
        scope.launch {
            isParsing = true
            val (parsed, reconciled) = withContext(Dispatchers.Default) {
                val parseRes = StatementImportParser.parseStatementText(rawText, fileName)
                val reviewItems = StatementImportReconciler.reconcile(
                    entries = parseRes.entries,
                    existingTransactions = existingTransactions,
                    wallets = wallets,
                    categories = categories,
                    associatedTitles = associatedTitles,
                    defaultWalletId = globalWalletId
                )
                parseRes to reviewItems
            }
            sourceLabel = parsed.sourceLabel
            loadedFileName = fileName
            warnings = buildList {
                addAll(parsed.warnings)
                if (ocrFallback) {
                    add("Scanned PDF detected — text was extracted via on-device OCR. Please review amounts & dates.")
                }
            }
            items = reconciled
            activeFilter = StatementFilter.ALL
            ignoreIncome = false
            ignoreExpense = false
            isParsing = false
        }
    }

    fun loadLiveCapturedEntries(entries: List<ParsedStatementEntry>, ids: Set<String>) {
        scope.launch {
            isParsing = true
            val reconciled = withContext(Dispatchers.Default) {
                StatementImportReconciler.reconcile(
                    entries = entries,
                    existingTransactions = existingTransactions,
                    wallets = wallets,
                    categories = categories,
                    associatedTitles = associatedTitles,
                    defaultWalletId = globalWalletId
                )
            }
            sourceLabel = "Live UPI / Bank Capture"
            loadedFileName = "${entries.size} captured notification(s)"
            warnings = emptyList()
            items = reconciled
            loadedLiveIds = ids
            activeFilter = StatementFilter.ALL
            ignoreIncome = false
            ignoreExpense = false
            isParsing = false
        }
    }

    fun loadStatementUri(uri: Uri, password: String? = null) {
        scope.launch {
            isParsing = true
            val extraction = withContext(Dispatchers.IO) {
                StatementFileExtractor.extractFromUri(context, uri, password)
            }
            when (extraction) {
                is StatementExtractionResult.Success -> {
                    pendingPasswordUri = null
                    pendingWrongPassword = false
                    processParsedText(extraction.text, extraction.fileName, extraction.usedOcrFallback)
                }
                is StatementExtractionResult.PasswordRequired -> {
                    isParsing = false
                    pendingPasswordUri = uri
                    pendingPasswordFileName = extraction.fileName
                    pendingWrongPassword = extraction.wrongPassword
                }
                is StatementExtractionResult.Failure -> {
                    isParsing = false
                    Toast.makeText(context, extraction.message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        onRelockRestored()
        if (uri != null) {
            loadStatementUri(uri)
        }
    }

    fun launchFilePicker() {
        onSuppressRelock()
        filePickerLauncher.launch(
            arrayOf(
                "application/pdf",
                "text/*",
                "application/csv",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "application/octet-stream",
                "*/*"
            )
        )
    }

    val filteredItems = remember(items, activeFilter, ignoreIncome, ignoreExpense) {
        items.filter { item ->
            val excludedByIgnore = (ignoreIncome && item.selectedType == TxType.INCOME) ||
                (ignoreExpense && item.selectedType == TxType.EXPENSE)
            if (excludedByIgnore) return@filter false
            when (activeFilter) {
                StatementFilter.ALL -> true
                StatementFilter.NEW -> item.matchStatus == StatementMatchStatus.NEW
                StatementFilter.EXPENSE -> item.selectedType == TxType.EXPENSE
                StatementFilter.INCOME -> item.selectedType == TxType.INCOME
                StatementFilter.TRANSFER -> item.selectedType == TxType.TRANSFER
                StatementFilter.DUPLICATES -> item.matchStatus == StatementMatchStatus.DUPLICATE_REFERENCE ||
                    item.matchStatus == StatementMatchStatus.POSSIBLE_DUPLICATE
            }
        }
    }

    val selectedItems = remember(items) { items.filter { it.isSelected } }
    val newCount = remember(items) { items.count { it.matchStatus == StatementMatchStatus.NEW } }
    val visibleNewCount = remember(items, ignoreIncome, ignoreExpense) {
        items.count { item ->
            item.matchStatus == StatementMatchStatus.NEW &&
                item.entry.isSuccessfulStatus &&
                !(ignoreIncome && item.selectedType == TxType.INCOME) &&
                !(ignoreExpense && item.selectedType == TxType.EXPENSE)
        }
    }
    val incomeCount = remember(items) { items.count { it.selectedType == TxType.INCOME } }
    val expenseCount = remember(items) { items.count { it.selectedType == TxType.EXPENSE } }
    val dupCount = remember(items) {
        items.count {
            it.matchStatus == StatementMatchStatus.DUPLICATE_REFERENCE ||
                it.matchStatus == StatementMatchStatus.POSSIBLE_DUPLICATE
        }
    }
    val skippedCount = remember(items) { items.count { it.matchStatus == StatementMatchStatus.SKIPPED_STATUS } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Import Statements",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (loadedFileName != null) {
                            Text(
                                text = loadedFileName.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showPasteDialog = true }) {
                        Icon(Icons.Default.ContentPaste, contentDescription = "Paste statement text")
                    }
                    IconButton(onClick = { launchFilePicker() }) {
                        Icon(Icons.Default.UploadFile, contentDescription = "Choose statement file")
                    }
                }
            )
        },
        bottomBar = {
            if (items.isNotEmpty()) {
                val selectedTotalPaise = selectedItems.sumOf { it.entry.amountPaise }
                val currencySym = walletMap[globalWalletId]?.currencySymbol ?: "₹"
                Surface(
                    tonalElevation = 6.dp,
                    shadowElevation = 8.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${selectedItems.size} selected",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = "Total: ${Money.format(Money.fromPaise(selectedTotalPaise), currencySym)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            enabled = selectedItems.isNotEmpty() && !isImporting,
                            onClick = {
                                isImporting = true
                                val toInsert = selectedItems.map { StatementImportReconciler.buildTransactionEntity(it) }
                                onImportTransactions(toInsert) { result ->
                                    isImporting = false
                                    result.onSuccess { inserted ->
                                        val importedIds = selectedItems.map { it.entry.id }.toSet()
                                        items = items.map { item ->
                                            if (item.entry.id in importedIds) {
                                                item.copy(
                                                    isSelected = false,
                                                    matchStatus = StatementMatchStatus.DUPLICATE_REFERENCE,
                                                    matchReason = "Added to LedgeKit"
                                                )
                                            } else {
                                                item
                                            }
                                        }
                                        if (loadedLiveIds.isNotEmpty()) {
                                            UpiNotificationCaptureStore.removeByIds(context, loadedLiveIds)
                                            loadedLiveIds = emptySet()
                                        }
                                        val msg = if (inserted > 0) {
                                            "Added $inserted transaction(s) to LedgeKit!"
                                        } else {
                                            "Selected transactions were already in LedgeKit."
                                        }
                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    }.onFailure { err ->
                                        Toast.makeText(
                                            context,
                                            "Import failed: ${err.message}",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            }
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isImporting) "Adding…" else "Add (${selectedItems.size})")
                        }
                    }
                }
            }
        }
    ) { padding ->
        when {
            isParsing -> {
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator()
                        Text("Reading statement on-device…", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Nothing is added automatically — you'll review every entry first.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            items.isEmpty() -> {
                StatementImportEmptyView(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    warnings = warnings,
                    onPickFile = { launchFilePicker() },
                    onPasteText = { showPasteDialog = true },
                    onLoadLiveCaptured = ::loadLiveCapturedEntries
                )
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Summary & Source Card
                    item {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${sourceLabel ?: "Statement"} • ${items.size} found",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp
                                    )
                                    TextButton(onClick = { launchFilePicker() }) {
                                        Text("Change File", fontSize = 12.sp)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SummaryStatPill("$newCount New", LedgeKitDesign.colors.textSuccess)
                                    if (dupCount > 0) {
                                        SummaryStatPill("$dupCount Existing", LedgeKitDesign.colors.textWarning)
                                    }
                                    if (skippedCount > 0) {
                                        SummaryStatPill("$skippedCount Skipped", LedgeKitDesign.colors.textError)
                                    }
                                }
                                warnings.forEach { warn ->
                                    Text(
                                        text = warn,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LedgeKitDesign.colors.textWarning
                                    )
                                }
                            }
                        }
                    }

                    // Default Account Selector (quick apply to all)
                    if (wallets.size > 1) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    "Apply account to all selected (or tap any row to edit)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    wallets.forEach { w ->
                                        FilterChip(
                                            selected = globalWalletId == w.id,
                                            onClick = {
                                                globalWalletId = w.id
                                                items = items.map { it.copy(selectedWalletId = w.id) }
                                            },
                                            label = { Text(w.name, fontSize = 12.sp) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Ignore Income / Ignore Expense + Filter Chips + Bulk Select Actions
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = ignoreIncome,
                                    onClick = {
                                        val next = !ignoreIncome
                                        ignoreIncome = next
                                        if (next) {
                                            items = items.map {
                                                if (it.selectedType == TxType.INCOME) it.copy(isSelected = false) else it
                                            }
                                        }
                                    },
                                    leadingIcon = if (ignoreIncome) {
                                        {
                                            Icon(
                                                Icons.Default.VisibilityOff,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = LedgeKitDesign.colors.textWarning.copy(alpha = 0.16f),
                                        selectedLabelColor = LedgeKitDesign.colors.textWarning,
                                        selectedLeadingIconColor = LedgeKitDesign.colors.textWarning
                                    ),
                                    label = {
                                        Text(
                                            text = "Ignore Income ($incomeCount)",
                                            fontSize = 12.sp,
                                            fontWeight = if (ignoreIncome) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                FilterChip(
                                    selected = ignoreExpense,
                                    onClick = {
                                        val next = !ignoreExpense
                                        ignoreExpense = next
                                        if (next) {
                                            items = items.map {
                                                if (it.selectedType == TxType.EXPENSE) it.copy(isSelected = false) else it
                                            }
                                        }
                                    },
                                    leadingIcon = if (ignoreExpense) {
                                        {
                                            Icon(
                                                Icons.Default.VisibilityOff,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = LedgeKitDesign.colors.textError.copy(alpha = 0.16f),
                                        selectedLabelColor = LedgeKitDesign.colors.textError,
                                        selectedLeadingIconColor = LedgeKitDesign.colors.textError
                                    ),
                                    label = {
                                        Text(
                                            text = "Ignore Expense ($expenseCount)",
                                            fontSize = 12.sp,
                                            fontWeight = if (ignoreExpense) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                StatementFilter.entries.forEach { f ->
                                    FilterChip(
                                        selected = activeFilter == f,
                                        onClick = { activeFilter = f },
                                        label = { Text(f.label, fontSize = 12.sp) }
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        items = items.map {
                                            val ignored = (ignoreIncome && it.selectedType == TxType.INCOME) ||
                                                (ignoreExpense && it.selectedType == TxType.EXPENSE)
                                            it.copy(
                                                isSelected = !ignored &&
                                                    it.matchStatus == StatementMatchStatus.NEW &&
                                                    it.entry.isSuccessfulStatus
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Select New ($visibleNewCount)", fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = { items = items.map { it.copy(isSelected = false) } },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Clear All", fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    // Reviewable Transaction Rows
                    items(filteredItems, key = { it.entry.id }) { item ->
                        StatementCandidateRow(
                            item = item,
                            walletName = walletMap[item.selectedWalletId]?.name ?: "Account",
                            currencySymbol = walletMap[item.selectedWalletId]?.currencySymbol ?: "₹",
                            categoryDisplay = StatementImportReconciler.formatCategoryDisplayName(
                                item.selectedCategoryId,
                                categoryMap
                            ),
                            onToggleSelect = { checked ->
                                items = items.map {
                                    if (it.entry.id == item.entry.id) it.copy(isSelected = checked) else it
                                }
                            },
                            onEdit = { editingItem = item }
                        )
                    }
                }
            }
        }
    }

    if (showPasteDialog) {
        PasteStatementTextDialog(
            onDismiss = { showPasteDialog = false },
            onParse = { pasted ->
                showPasteDialog = false
                processParsedText(pasted, "Pasted Statement")
            }
        )
    }

    pendingPasswordUri?.let { lockedUri ->
        PdfPasswordPromptDialog(
            fileName = pendingPasswordFileName,
            wrongPassword = pendingWrongPassword,
            onDismiss = {
                pendingPasswordUri = null
                pendingWrongPassword = false
            },
            onSubmit = { pwd ->
                loadStatementUri(lockedUri, password = pwd)
            }
        )
    }

    editingItem?.let { current ->
        val peerCount = remember(items, current) {
            val targetUpi = current.upiId?.lowercase()
            if (targetUpi.isNullOrBlank()) {
                0
            } else {
                val isInc = current.selectedType == TxType.INCOME
                items.count { other ->
                    other.entry.id != current.entry.id &&
                        other.upiId?.equals(targetUpi, ignoreCase = true) == true &&
                        (other.selectedType == TxType.INCOME) == isInc
                }
            }
        }
        EditStatementItemDialog(
            item = current,
            wallets = wallets,
            categories = categories,
            existingTransactions = existingTransactions,
            associatedTitles = associatedTitles,
            sameUpiPeerCount = peerCount,
            onDismiss = { editingItem = null },
            onSave = { updated, applyToSameUpi ->
                val (nextItems, autoUpdatedPeers) = StatementImportReconciler.applyCategoryEdit(
                    items = items,
                    updatedItem = updated,
                    applyToSameUpiId = applyToSameUpi
                )
                items = nextItems
                if (applyToSameUpi && !updated.upiId.isNullOrBlank()) {
                    onSaveUpiCategoryRule(updated.upiId, updated.selectedCategoryId)
                }
                if (autoUpdatedPeers > 0 && !updated.upiId.isNullOrBlank()) {
                    val catName = StatementImportReconciler.formatCategoryDisplayName(
                        updated.selectedCategoryId,
                        categoryMap
                    )
                    Toast.makeText(
                        context,
                        "Auto-tagged ${autoUpdatedPeers + 1} transactions (${updated.upiId}) as $catName",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                editingItem = null
            }
        )
    }
}

@Composable
private fun StatementImportEmptyView(
    modifier: Modifier = Modifier,
    warnings: List<String>,
    onPickFile: () -> Unit,
    onPasteText: () -> Unit,
    onLoadLiveCaptured: (List<ParsedStatementEntry>, Set<String>) -> Unit
) {
    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        UpiNotificationCaptureBanner(onLoadPendingEntries = onLoadLiveCaptured)
        Spacer(Modifier.height(16.dp))
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
            modifier = Modifier.size(64.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.Description,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Import Any Payment Statement",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.ExtraBold
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Supports PDF, CSV, Excel (.xlsx), TSV, HTML & text exports from Google Pay, BHIM, PhonePe, CRED, Paytm, Amazon Pay & bank statements.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "100% on-device. Nothing is added automatically — duplicates are flagged and you choose exactly which transactions to add.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primary
        )
        if (warnings.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            warnings.forEach { warn ->
                Text(
                    text = warn,
                    style = MaterialTheme.typography.bodySmall,
                    color = LedgeKitDesign.colors.textError
                )
            }
        }
        Spacer(Modifier.height(22.dp))
        Button(
            onClick = onPickFile,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Choose Statement File (PDF / CSV / XLSX)")
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onPasteText,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Paste Statement Text")
        }
    }
}

@Composable
private fun SummaryStatPill(label: String, tint: Color) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(0.8.dp, tint.copy(alpha = 0.45f))
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = tint,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun StatementCandidateRow(
    item: ReviewableStatementItem,
    walletName: String,
    currencySymbol: String,
    categoryDisplay: String,
    onToggleSelect: (Boolean) -> Unit,
    onEdit: () -> Unit
) {
    val amountColor = when (item.selectedType) {
        TxType.INCOME -> LedgeKitDesign.colors.textSuccess
        TxType.TRANSFER -> LedgeKitDesign.colors.textInfo
        else -> LedgeKitDesign.colors.textError
    }
    val amountPrefix = when (item.selectedType) {
        TxType.INCOME -> "+"
        TxType.TRANSFER -> "⇄ "
        else -> "-"
    }
    val statusColor = when (item.matchStatus) {
        StatementMatchStatus.NEW -> LedgeKitDesign.colors.textSuccess
        StatementMatchStatus.DUPLICATE_REFERENCE -> LedgeKitDesign.colors.textWarning
        StatementMatchStatus.POSSIBLE_DUPLICATE -> LedgeKitDesign.colors.textWarning
        StatementMatchStatus.SKIPPED_STATUS -> LedgeKitDesign.colors.textError
    }
    val cardContainer by animateColorAsState(
        targetValue = if (item.isSelected) {
            MaterialTheme.colorScheme.surface
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        },
        animationSpec = tween(180),
        label = "rowBg"
    )
    val cardBorder by animateColorAsState(
        targetValue = if (item.isSelected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        },
        animationSpec = tween(180),
        label = "rowBorder"
    )

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardContainer),
        border = BorderStroke(width = if (item.isSelected) 1.2.dp else 0.7.dp, color = cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggleSelect(!item.isSelected) }
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Checkbox(
                    checked = item.isSelected,
                    onCheckedChange = onToggleSelect,
                    modifier = Modifier.size(24.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.editedTitle,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = DateTimeFormatters.formatDateWithYear(item.entry.dateMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "$amountPrefix${Money.format(Money.fromPaise(item.entry.amountPaise), currencySymbol)}",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        color = amountColor
                    )
                    Text(
                        text = item.selectedType.lowercase().replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.labelSmall,
                        color = amountColor
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onEdit() },
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AnimatedContent(
                        targetState = "$walletName • $categoryDisplay",
                        transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) },
                        label = "rowCategoryAnim"
                    ) { labelText ->
                        Text(
                            text = labelText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .background(statusColor.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = item.matchStatus.label,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = statusColor
                        )
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.size(28.dp)) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = "Edit entry",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            val metaParts = buildList {
                if (!item.upiId.isNullOrBlank()) add("UPI: ${item.upiId}")
                if (!item.entry.referenceId.isNullOrBlank()) add("Ref: ${item.entry.referenceId}")
                if (!item.entry.accountHint.isNullOrBlank()) add(item.entry.accountHint)
                if (!item.matchReason.isNullOrBlank()) add(item.matchReason)
            }
            if (metaParts.isNotEmpty()) {
                Text(
                    text = metaParts.joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
