package com.ledgekit.app.ui.screens

import android.app.Activity
import android.Manifest
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.AssociatedTitleEntity
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.GmailTransactionReader
import com.ledgekit.app.data.GmailUnauthorizedException
import com.ledgekit.app.data.GoogleDriveAuthManager
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.FeatureFlagsStore
import com.ledgekit.app.data.ReviewableStatementItem
import com.ledgekit.app.data.SmsInboxExtractor
import com.ledgekit.app.data.SmsTimeRange
import com.ledgekit.app.data.StatementExtractionResult
import com.ledgekit.app.data.StatementFileExtractor
import com.ledgekit.app.data.StatementImportParser
import com.ledgekit.app.data.StatementImportReconciler
import com.ledgekit.app.data.StatementMatchStatus
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TransactionTagEngine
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
    onUpdateTransaction: (TransactionEntity) -> Unit = {},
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
    val incomeTrackingEnabled = remember(context) { FeatureFlagsStore.isIncomeTrackingEnabled(context) }
    var ignoreIncome by remember { mutableStateOf(!incomeTrackingEnabled) }
    var ignoreExpense by remember { mutableStateOf(false) }
    var globalWalletId by remember(defaultWalletId, wallets) {
        mutableStateOf(
            defaultWalletId?.takeIf { id -> wallets.any { it.id == id } }
                ?: wallets.firstOrNull()?.id
                ?: 1L
        )
    }

    var showPasteDialog by remember { mutableStateOf(false) }
    var showGmailDialog by remember { mutableStateOf(false) }
    var pendingGmailLookbackDays by remember { mutableStateOf(30) }
    var parsingStatusMessage by remember { mutableStateOf("Reading statement on-device…") }
    var editingItem by remember { mutableStateOf<ReviewableStatementItem?>(null) }
    var splittingItem by remember { mutableStateOf<ReviewableStatementItem?>(null) }
    var reviewingMatchItem by remember { mutableStateOf<ReviewableStatementItem?>(null) }
    var showBulkTagDialog by remember { mutableStateOf(false) }
    var pendingPasswordUri by remember { mutableStateOf<Uri?>(null) }
    var pendingPasswordFileName by remember { mutableStateOf("") }
    var pendingWrongPassword by remember { mutableStateOf(false) }
    var loadedLiveIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isSmsMode by remember { mutableStateOf(false) }
    var selectedSmsRange by remember { mutableStateOf(SmsTimeRange.THREE_MONTHS) }
    var selectedSourceApp by remember { mutableStateOf<String?>(null) }

    val walletMap = remember(wallets) { wallets.associateBy { it.id } }
    val categoryMap = remember(categories) { categories.associateBy { it.id } }
    val existingTagNames = remember(existingTransactions) { TransactionTagEngine.allTags(existingTransactions).map { it.first } }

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
            isSmsMode = false
            selectedSourceApp = null
            items = reconciled
            activeFilter = StatementFilter.ALL
            ignoreIncome = false
            ignoreExpense = false
            isParsing = false
        }
    }

    fun scanSmsInbox(range: SmsTimeRange) {
        scope.launch {
            isParsing = true
            parsingStatusMessage = "Scanning ${range.displayLabel.lowercase()} SMS on-device…"
            val (scanRes, reconciled) = withContext(Dispatchers.IO) {
                val scan = SmsInboxExtractor.readSmsEntries(context, range)
                val reviewItems = StatementImportReconciler.reconcile(
                    entries = scan.entries,
                    existingTransactions = existingTransactions,
                    wallets = wallets,
                    categories = categories,
                    associatedTitles = associatedTitles,
                    defaultWalletId = globalWalletId
                )
                scan to reviewItems
            }
            isSmsMode = true
            selectedSmsRange = range
            selectedSourceApp = null
            loadedLiveIds = emptySet()
            sourceLabel = "SMS Inbox (${range.displayLabel})"
            loadedFileName = "${scanRes.totalMessagesScanned} SMS scanned • ${scanRes.entries.size} alerts"
            warnings = if (scanRes.entries.isEmpty()) {
                listOf("No bank, card, Pluxee, or UPI transaction SMS found in ${range.displayLabel.lowercase()}. Try a wider range.")
            } else {
                emptyList()
            }
            items = reconciled
            activeFilter = StatementFilter.ALL
            ignoreIncome = false
            ignoreExpense = false
            parsingStatusMessage = "Reading statement on-device…"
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
            isSmsMode = false
            selectedSourceApp = null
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

    fun runGmailScanWithToken(accessToken: String, lookbackDays: Int) {
        scope.launch {
            parsingStatusMessage = "Scanning Gmail (last $lookbackDays days)…"
            isParsing = true
            try {
                val result = GmailTransactionReader.fetchTransactions(
                    accessToken = accessToken,
                    lookbackDays = lookbackDays
                )
                val reconciled = withContext(Dispatchers.Default) {
                    StatementImportReconciler.reconcile(
                        entries = result.entries,
                        existingTransactions = existingTransactions,
                        wallets = wallets,
                        categories = categories,
                        associatedTitles = associatedTitles,
                        defaultWalletId = globalWalletId
                    )
                }
                sourceLabel = "Gmail Scan (Last ${lookbackDays}d)"
                loadedFileName = "${result.entries.size} found from ${result.scannedMessages} email(s)"
                warnings = result.warnings
                items = reconciled
                loadedLiveIds = emptySet()
                activeFilter = StatementFilter.ALL
                ignoreIncome = false
                ignoreExpense = false
                if (result.entries.isEmpty()) {
                    Toast.makeText(
                        context,
                        result.warnings.firstOrNull() ?: "No transaction emails found.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } catch (e: GmailUnauthorizedException) {
                Toast.makeText(context, e.message ?: "Gmail permission required.", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(
                    context,
                    "Gmail scan failed: ${e.message ?: "Check internet connection"}",
                    Toast.LENGTH_LONG
                ).show()
            } finally {
                isParsing = false
                parsingStatusMessage = "Reading statement on-device…"
            }
        }
    }

    val gmailAuthLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        onRelockRestored()
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            try {
                val authResult = GoogleDriveAuthManager
                    .getAuthorizationClient(context)
                    .getAuthorizationResultFromIntent(result.data)
                val token = authResult.accessToken
                if (!token.isNullOrBlank()) {
                    runGmailScanWithToken(token, pendingGmailLookbackDays)
                } else {
                    Toast.makeText(context, "Could not obtain Gmail access token.", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                Toast.makeText(
                    context,
                    e.message ?: "Gmail authorization failed.",
                    Toast.LENGTH_LONG
                ).show()
            }
        } else {
            Toast.makeText(context, "Gmail authorization was cancelled.", Toast.LENGTH_SHORT).show()
        }
    }

    fun startGmailScan(lookbackDays: Int) {
        pendingGmailLookbackDays = lookbackDays
        showGmailDialog = false
        onSuppressRelock()
        val req = GoogleDriveAuthManager.buildGmailAuthorizationRequest()
        GoogleDriveAuthManager.getAuthorizationClient(context)
            .authorize(req)
            .addOnSuccessListener { authResult ->
                if (authResult.hasResolution()) {
                    val pi = authResult.pendingIntent
                    if (pi != null) {
                        gmailAuthLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                    } else {
                        onRelockRestored()
                        Toast.makeText(context, "Missing Gmail authorization prompt.", Toast.LENGTH_LONG).show()
                    }
                } else {
                    onRelockRestored()
                    val token = authResult.accessToken
                    if (!token.isNullOrBlank()) {
                        runGmailScanWithToken(token, lookbackDays)
                    } else {
                        Toast.makeText(context, "Could not obtain Gmail access token.", Toast.LENGTH_LONG).show()
                    }
                }
            }
            .addOnFailureListener { err ->
                onRelockRestored()
                Toast.makeText(
                    context,
                    err.message ?: "Google Play Services authorization failed.",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    val smsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        onRelockRestored()
        if (granted) {
            scanSmsInbox(selectedSmsRange)
        } else {
            Toast.makeText(
                context,
                "SMS permission denied. You can still paste SMS text or import a statement file.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    fun requestSmsScan(range: SmsTimeRange = selectedSmsRange) {
        selectedSmsRange = range
        if (SmsInboxExtractor.hasReadSmsPermission(context)) {
            scanSmsInbox(range)
        } else {
            onSuppressRelock()
            smsPermissionLauncher.launch(Manifest.permission.READ_SMS)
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

    val rangeFilteredItems = remember(items, selectedSmsRange, isSmsMode) {
        val cutoff = if (!isSmsMode) selectedSmsRange.cutoffMillis() else null
        if (cutoff == null) items else items.filter { it.entry.dateMillis >= cutoff }
    }

    val sourceAppCounts = remember(rangeFilteredItems) {
        rangeFilteredItems
            .groupingBy { SmsInboxExtractor.normalizeFilterChipApp(it.entry) }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key to it.value }
    }

    val filteredItems = remember(rangeFilteredItems, activeFilter, ignoreIncome, ignoreExpense, selectedSourceApp) {
        rangeFilteredItems.filter { item ->
            val excludedByIgnore = (ignoreIncome && item.selectedType == TxType.INCOME) ||
                (ignoreExpense && item.selectedType == TxType.EXPENSE)
            if (excludedByIgnore) return@filter false
            if (selectedSourceApp != null &&
                SmsInboxExtractor.normalizeFilterChipApp(item.entry) != selectedSourceApp
            ) {
                return@filter false
            }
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
        containerColor = LedgeKitDesign.colors.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = LedgeKitDesign.colors.background,
                    titleContentColor = LedgeKitDesign.colors.textPrimary,
                    navigationIconContentColor = LedgeKitDesign.colors.textPrimary,
                    actionIconContentColor = LedgeKitDesign.colors.textSecondary
                ),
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
                    if (items.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = LedgeKitDesign.colors.surfacePrimary,
                            border = BorderStroke(1.dp, LedgeKitDesign.colors.borderPrimary),
                            modifier = Modifier.padding(end = 12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Shield,
                                    contentDescription = null,
                                    tint = LedgeKitDesign.colors.textSuccess,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "On-device",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = LedgeKitDesign.colors.textSecondary
                                )
                            }
                        }
                    } else {
                        IconButton(onClick = { requestSmsScan(selectedSmsRange) }) {
                            Icon(Icons.Default.Sms, contentDescription = "Scan SMS inbox")
                        }
                        IconButton(onClick = { showGmailDialog = true }) {
                            Icon(Icons.Default.Email, contentDescription = "Scan Gmail transactions")
                        }
                        IconButton(onClick = { showPasteDialog = true }) {
                            Icon(Icons.Default.ContentPaste, contentDescription = "Paste statement text")
                        }
                        IconButton(onClick = { launchFilePicker() }) {
                            Icon(Icons.Default.UploadFile, contentDescription = "Choose statement file")
                        }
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
                        Text(parsingStatusMessage, fontWeight = FontWeight.SemiBold)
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
                    loadedFileName = loadedFileName,
                    onDismissWarnings = {
                        warnings = emptyList()
                        loadedFileName = null
                    },
                    selectedSmsRange = selectedSmsRange,
                    onSelectSmsRange = { selectedSmsRange = it },
                    onScanSms = { requestSmsScan(selectedSmsRange) },
                    onPickFile = { launchFilePicker() },
                    onPasteText = { showPasteDialog = true },
                    onScanGmail = { showGmailDialog = true },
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

                    item {
                        DuplicateNoticeBanner(
                            duplicateCount = dupCount,
                            onReviewDuplicates = { activeFilter = StatementFilter.DUPLICATES },
                            onSkipDuplicates = {
                                items = items.map {
                                    val isDup = it.matchStatus == StatementMatchStatus.DUPLICATE_REFERENCE ||
                                        it.matchStatus == StatementMatchStatus.POSSIBLE_DUPLICATE
                                    if (isDup) it.copy(isSelected = false) else it
                                }
                            }
                        )
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SmsTimeRangeFilterRow(
                                selectedRange = selectedSmsRange,
                                isSmsMode = isSmsMode,
                                onSelectRange = { selectedSmsRange = it },
                                onRescanRange = { requestSmsScan(it) }
                            )
                            SourceAppFilterRow(
                                appCounts = sourceAppCounts,
                                selectedApp = selectedSourceApp,
                                onSelectApp = { selectedSourceApp = it }
                            )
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
                                StatementFilter.entries.filter { incomeTrackingEnabled || it != StatementFilter.INCOME }.forEach { f ->
                                    FilterChip(
                                        selected = activeFilter == f,
                                        onClick = { activeFilter = f },
                                        label = {
                                            val text = if (f == StatementFilter.DUPLICATES && dupCount > 0) {
                                                "${f.label} ($dupCount)"
                                            } else {
                                                f.label
                                            }
                                            Text(text, fontSize = 12.sp)
                                        }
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
                                    enabled = selectedItems.isNotEmpty(),
                                    onClick = { showBulkTagDialog = true },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.Tag, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Tag (${selectedItems.size})", fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = { items = items.map { it.copy(isSelected = false) } }
                                ) {
                                    Text("Clear", fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    // Reviewable Transaction Rows
                    if (filteredItems.isEmpty()) {
                        item {
                            FilteredEmptyCard(
                                onResetFilters = {
                                    activeFilter = StatementFilter.ALL
                                    selectedSourceApp = null
                                    ignoreIncome = false
                                    ignoreExpense = false
                                    if (!isSmsMode) selectedSmsRange = SmsTimeRange.ALL_TIME
                                }
                            )
                        }
                    }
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
                            onEdit = { editingItem = item },
                            onSplit = { splittingItem = item },
                            onReviewMatch = { reviewingMatchItem = item }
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
            onSplitRequest = {
                editingItem = null
                splittingItem = current
            },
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

    splittingItem?.let { target ->
        SplitStatementItemDialog(
            item = target,
            categories = categories,
            currencySymbol = walletMap[target.selectedWalletId]?.currencySymbol ?: "₹",
            existingTagNames = existingTagNames,
            existingTransactions = existingTransactions,
            associatedTitles = associatedTitles,
            onDismiss = { splittingItem = null },
            onApplySplit = { parts ->
                items = StatementImportReconciler.splitStatementItem(items, target.entry.id, parts)
                splittingItem = null
                Toast.makeText(context, "Split into ${parts.size} transactions", Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showGmailDialog) {
        GmailScanDialog(
            onDismiss = { showGmailDialog = false },
            onStartScan = { days -> startGmailScan(days) }
        )
    }

    if (showBulkTagDialog && selectedItems.isNotEmpty()) {
        BulkTagStatementItemsDialog(
            selectedCount = selectedItems.size,
            existingTagNames = existingTagNames,
            onDismiss = { showBulkTagDialog = false },
            onApplyTags = { tags ->
                val ids = selectedItems.map { it.entry.id }.toSet()
                items = StatementImportReconciler.applyTagsToItems(items, ids, tags)
                showBulkTagDialog = false
                Toast.makeText(context, "Tagged ${ids.size} transaction(s)", Toast.LENGTH_SHORT).show()
            }
        )
    }

    reviewingMatchItem?.let { current ->
        val matchedTx = current.matchedExistingTransaction
        if (matchedTx != null) {
            StatementImportMatchReviewSheet(
                item = current,
                existing = matchedTx,
                incomingWalletName = walletMap[current.selectedWalletId]?.name ?: "Account",
                existingWalletName = walletMap[matchedTx.walletId]?.name ?: "Account",
                existingCategoryDisplay = StatementImportReconciler.formatCategoryDisplayName(
                    matchedTx.categoryId,
                    categoryMap
                ),
                currencySymbol = walletMap[matchedTx.walletId]?.currencySymbol
                    ?: walletMap[current.selectedWalletId]?.currencySymbol
                    ?: "₹",
                onDismiss = { reviewingMatchItem = null },
                onMerge = { useIncomingAmount ->
                    val merged = StatementImportReconciler.buildMergedTransaction(
                        existing = matchedTx,
                        incoming = current,
                        useIncomingAmount = useIncomingAmount
                    )
                    onUpdateTransaction(merged)
                    items = items.map { row ->
                        if (row.entry.id == current.entry.id) {
                            row.copy(
                                isSelected = false,
                                matchStatus = StatementMatchStatus.DUPLICATE_REFERENCE,
                                matchReason = "Merged into ${matchedTx.title}",
                                matchedExistingTransaction = merged
                            )
                        } else {
                            row
                        }
                    }
                    if (current.entry.id in loadedLiveIds) {
                        UpiNotificationCaptureStore.removeByIds(context, setOf(current.entry.id))
                        loadedLiveIds = loadedLiveIds - current.entry.id
                    }
                    reviewingMatchItem = null
                    Toast.makeText(context, "Merged into ${matchedTx.title}", Toast.LENGTH_SHORT).show()
                },
                onAddNew = {
                    items = items.map { row ->
                        if (row.entry.id == current.entry.id) {
                            row.copy(
                                isSelected = true,
                                matchStatus = StatementMatchStatus.NEW,
                                matchReason = "Marked as new",
                                matchedExistingTransaction = null
                            )
                        } else {
                            row
                        }
                    }
                    reviewingMatchItem = null
                    Toast.makeText(context, "Marked as new — ready to add", Toast.LENGTH_SHORT).show()
                },
                onIgnoreNew = {
                    items = items.filterNot { it.entry.id == current.entry.id }
                    if (current.entry.id in loadedLiveIds) {
                        UpiNotificationCaptureStore.removeByIds(context, setOf(current.entry.id))
                        loadedLiveIds = loadedLiveIds - current.entry.id
                    }
                    reviewingMatchItem = null
                    Toast.makeText(context, "Ignored incoming transaction", Toast.LENGTH_SHORT).show()
                }
            )
        } else {
            reviewingMatchItem = null
        }
    }
}

