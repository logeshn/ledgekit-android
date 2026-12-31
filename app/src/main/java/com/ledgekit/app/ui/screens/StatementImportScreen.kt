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
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.ledgekit.app.data.AssociatedTitleEntity
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.DiscardedExtractEntry
import com.ledgekit.app.data.ExtractDiscardedStore
import com.ledgekit.app.data.ScreenshotTransactionParser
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
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.ledgekit.app.ui.components.ledgeKitPrimaryButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape

private enum class StatementFilter(val label: String) {
    ALL("All"),
    NEW("Ready to add"),
    REVIEW_REQUIRED("Review required"),
    DUPLICATES("Duplicates"),
    EXPENSE("Expenses"),
    INCOME("Income"),
    TRANSFER("Transfers")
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
    onImportTransactions: (List<TransactionEntity>, (Result<Int>) -> Unit) -> Unit,
    initialSharedImageUris: List<Uri> = emptyList(),
    onConsumeSharedImages: () -> Unit = {}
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
    var discardedEntries by remember(context) { mutableStateOf(ExtractDiscardedStore.loadAll(context)) }
    var hiddenEntries by remember(context) { mutableStateOf(ExtractDiscardedStore.loadHidden(context)) }
    var activeTab by remember { mutableStateOf(ExtractViewTab.REVIEW) }
    var selectedDiscardedFingerprints by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedHiddenFingerprints by remember { mutableStateOf<Set<String>>(emptySet()) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(context, discardedEntries) {
        val discardedFps = discardedEntries.mapTo(HashSet()) { it.fingerprint }
        if (discardedFps.isNotEmpty()) {
            val queued = UpiNotificationCaptureStore.queueFlow(context).value
            if (queued.isNotEmpty()) {
                val staleIds = UpiNotificationCaptureStore.toParsedStatementEntries(queued)
                    .filter { ExtractDiscardedStore.fingerprintFor(it) in discardedFps }
                    .mapTo(HashSet()) { it.id.removePrefix("live_") }
                if (staleIds.isNotEmpty()) {
                    UpiNotificationCaptureStore.removeByIds(context, staleIds)
                    loadedLiveIds = loadedLiveIds - staleIds
                }
            }
        }
    }

    val walletMap = remember(wallets) { wallets.associateBy { it.id } }
    val categoryMap = remember(categories) { categories.associateBy { it.id } }
    val existingTagNames = remember(existingTransactions) { TransactionTagEngine.allTags(existingTransactions).map { it.first } }

    fun restoreDiscardedItems(targets: List<DiscardedExtractEntry>, showUndo: Boolean = true) {
        if (targets.isEmpty()) return
        val fps = targets.map { it.fingerprint }.toSet()
        discardedEntries = ExtractDiscardedStore.restoreByFingerprints(context, fps)
        selectedDiscardedFingerprints = selectedDiscardedFingerprints - fps
        scope.launch {
            val restoredParsed = targets.map { ExtractDiscardedStore.toParsedStatementEntry(it) }
            val reconciledRestored = withContext(Dispatchers.Default) {
                StatementImportReconciler.reconcile(
                    entries = restoredParsed,
                    existingTransactions = existingTransactions,
                    wallets = wallets,
                    categories = categories,
                    associatedTitles = associatedTitles,
                    defaultWalletId = globalWalletId
                )
            }
            val existingIds = items.mapTo(HashSet()) { it.entry.id }
            val existingFps = items.mapTo(HashSet()) { ExtractDiscardedStore.fingerprintFor(it.entry) }
            val uniqueRestored = reconciledRestored.filter {
                it.entry.id !in existingIds && ExtractDiscardedStore.fingerprintFor(it.entry) !in existingFps
            }
            if (uniqueRestored.isNotEmpty()) {
                items = (uniqueRestored + items).sortedByDescending { it.entry.dateMillis }
            }
            if (showUndo) {
                val msg = if (targets.size == 1) {
                    "Restored \"${targets.first().title}\" to Review"
                } else {
                    "Restored ${targets.size} entries to Review"
                }
                snackbarHostState.currentSnackbarData?.dismiss()
                val res = snackbarHostState.showSnackbar(
                    message = msg,
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Short
                )
                if (res == SnackbarResult.ActionPerformed) {
                    discardedEntries = ExtractDiscardedStore.discardItems(context, targets)
                    val restoredIds = uniqueRestored.mapTo(HashSet()) { it.entry.id }
                    items = items.filterNot { it.entry.id in restoredIds }
                }
            }
        }
    }

    fun discardReviewItems(targets: List<ReviewableStatementItem>) {
        if (targets.isEmpty()) return
        val now = System.currentTimeMillis()
        val snapshots = targets.map { item ->
            ExtractDiscardedStore.fromParsedEntry(
                entry = item.entry,
                displayTitle = item.editedTitle,
                displayType = item.selectedType,
                discardedAtMillis = now
            )
        }
        val targetIds = targets.mapTo(HashSet()) { it.entry.id }
        discardedEntries = ExtractDiscardedStore.discardItems(context, snapshots)
        items = items.filterNot { it.entry.id in targetIds }
        if (items.isEmpty()) {
            loadedFileName = null
        }
        val rawLiveTargets = targets.mapNotNullTo(HashSet()) { item ->
            item.entry.id.takeIf { it.startsWith("live_") }?.removePrefix("live_")
        }
        val liveToRemove = rawLiveTargets.intersect(loadedLiveIds).ifEmpty { rawLiveTargets }
        if (liveToRemove.isNotEmpty()) {
            UpiNotificationCaptureStore.removeByIds(context, liveToRemove)
            loadedLiveIds = loadedLiveIds - liveToRemove
        }
        scope.launch {
            val msg = if (targets.size == 1) {
                "Discarded \"${targets.first().editedTitle}\" • Skipped on future scans"
            } else {
                "Discarded ${targets.size} entries • Skipped on future scans"
            }
            snackbarHostState.currentSnackbarData?.dismiss()
            val res = snackbarHostState.showSnackbar(
                message = msg,
                actionLabel = "Undo",
                duration = SnackbarDuration.Short
            )
            if (res == SnackbarResult.ActionPerformed) {
                restoreDiscardedItems(snapshots, showUndo = false)
            }
        }
    }

    fun unhideItems(targets: List<DiscardedExtractEntry>, showUndo: Boolean = true) {
        if (targets.isEmpty()) return
        val fps = targets.mapTo(HashSet()) { it.fingerprint }
        hiddenEntries = ExtractDiscardedStore.unhideByFingerprints(context, fps)
        selectedHiddenFingerprints = selectedHiddenFingerprints - fps
        scope.launch {
            val restoredParsed = targets.map { ExtractDiscardedStore.toParsedStatementEntry(it) }
            val reconciled = withContext(Dispatchers.Default) {
                StatementImportReconciler.reconcile(
                    entries = restoredParsed,
                    existingTransactions = existingTransactions,
                    categories = categories,
                    associatedTitles = associatedTitles,
                    wallets = wallets,
                    defaultWalletId = globalWalletId
                )
            }
            val existingIds = items.mapTo(HashSet()) { it.entry.id }
            val existingFps = items.mapTo(HashSet()) { ExtractDiscardedStore.fingerprintFor(it.entry) }
            val fresh = reconciled.filter {
                it.entry.id !in existingIds && ExtractDiscardedStore.fingerprintFor(it.entry) !in existingFps
            }
            if (fresh.isNotEmpty()) {
                items = (fresh + items).sortedByDescending { it.entry.dateMillis }
            }
            if (hiddenEntries.isEmpty() && activeTab == ExtractViewTab.HIDDEN) {
                activeTab = ExtractViewTab.REVIEW
            }
            if (showUndo) {
                snackbarHostState.showSnackbar(
                    message = if (targets.size == 1) {
                        "Unhid \"${targets.first().title}\""
                    } else {
                        "Unhid ${targets.size} records"
                    },
                    duration = SnackbarDuration.Short
                )
            }
        }
    }

    fun hideReviewItems(targets: List<ReviewableStatementItem>) {
        if (targets.isEmpty()) return
        val now = System.currentTimeMillis()
        val snapshots = targets.map { item ->
            ExtractDiscardedStore.fromParsedEntry(
                entry = item.entry,
                displayTitle = item.editedTitle,
                displayType = item.selectedType,
                discardedAtMillis = now
            )
        }
        val targetIds = targets.mapTo(HashSet()) { it.entry.id }
        hiddenEntries = ExtractDiscardedStore.hideItems(context, snapshots)
        discardedEntries = ExtractDiscardedStore.loadAll(context)
        items = items.filterNot { it.entry.id in targetIds }
        val liveIdsToClear = targets.mapNotNull { item ->
            item.entry.id.takeIf { it.startsWith("live_") }?.removePrefix("live_")
        }.toSet()
        if (liveIdsToClear.isNotEmpty()) {
            UpiNotificationCaptureStore.removeByIds(context, liveIdsToClear)
            loadedLiveIds = loadedLiveIds - liveIdsToClear
        }
        scope.launch {
            snackbarHostState.showSnackbar(
                message = if (targets.size == 1) {
                    "Moved \"${targets.first().editedTitle}\" to Hidden"
                } else {
                    "Moved ${targets.size} records to Hidden"
                },
                duration = SnackbarDuration.Short
            )
        }
    }

    fun hideDiscardedItems(targets: List<DiscardedExtractEntry>) {
        if (targets.isEmpty()) return
        val fps = targets.mapTo(HashSet()) { it.fingerprint }
        hiddenEntries = ExtractDiscardedStore.hideItems(context, targets)
        discardedEntries = ExtractDiscardedStore.loadAll(context)
        selectedDiscardedFingerprints = selectedDiscardedFingerprints - fps
        scope.launch {
            snackbarHostState.showSnackbar(
                message = if (targets.size == 1) {
                    "Moved \"${targets.first().title}\" to Hidden"
                } else {
                    "Moved ${targets.size} discarded records to Hidden"
                },
                duration = SnackbarDuration.Short
            )
        }
    }

    fun processParsedText(rawText: String, fileName: String?, ocrFallback: Boolean = false) {
        scope.launch {
            isParsing = true
            val discardedFps = ExtractDiscardedStore.loadSuppressedFingerprints(context)
            val (parsed, reconciled) = withContext(Dispatchers.Default) {
                val parseRes = StatementImportParser.parseStatementText(rawText, fileName)
                val activeEntries = ExtractDiscardedStore.filterOutDiscarded(parseRes.entries, discardedFps)
                val reviewItems = StatementImportReconciler.reconcile(
                    entries = activeEntries,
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
            val discardedFps = ExtractDiscardedStore.loadSuppressedFingerprints(context)
            val (scanRes, reconciled) = withContext(Dispatchers.IO) {
                val scan = SmsInboxExtractor.readSmsEntries(context, range)
                val activeEntries = ExtractDiscardedStore.filterOutDiscarded(scan.entries, discardedFps)
                val reviewItems = StatementImportReconciler.reconcile(
                    entries = activeEntries,
                    existingTransactions = existingTransactions,
                    wallets = wallets,
                    categories = categories,
                    associatedTitles = associatedTitles,
                    defaultWalletId = globalWalletId
                )
                scan to reviewItems
            }
            val skippedDiscarded = (scanRes.entries.size - reconciled.size).coerceAtLeast(0)
            isSmsMode = true
            selectedSmsRange = range
            selectedSourceApp = null
            loadedLiveIds = emptySet()
            activeTab = ExtractViewTab.REVIEW
            sourceLabel = "SMS Inbox (${range.displayLabel})"
            loadedFileName = buildString {
                append("${scanRes.totalMessagesScanned} SMS scanned • ${reconciled.size} alerts")
                if (skippedDiscarded > 0) append(" • $skippedDiscarded discarded")
            }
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
            val discardedFps = ExtractDiscardedStore.loadSuppressedFingerprints(context)
            val (discardedLiveEntries, activeEntries) = entries.partition {
                ExtractDiscardedStore.fingerprintFor(it) in discardedFps
            }
            val discardedRawIds = discardedLiveEntries.mapNotNullTo(HashSet()) { entry ->
                entry.id.takeIf { it.startsWith("live_") }?.removePrefix("live_")
            }
            if (discardedRawIds.isNotEmpty()) {
                UpiNotificationCaptureStore.removeByIds(context, discardedRawIds)
            }
            val reconciled = withContext(Dispatchers.Default) {
                StatementImportReconciler.reconcile(
                    entries = activeEntries,
                    existingTransactions = existingTransactions,
                    wallets = wallets,
                    categories = categories,
                    associatedTitles = associatedTitles,
                    defaultWalletId = globalWalletId
                )
            }
            sourceLabel = "Live UPI / Bank Capture"
            loadedFileName = if (activeEntries.isEmpty()) null else "${activeEntries.size} captured notification(s)"
            warnings = emptyList()
            items = reconciled
            isSmsMode = false
            selectedSourceApp = null
            loadedLiveIds = ids - discardedRawIds
            activeFilter = StatementFilter.ALL
            ignoreIncome = false
            ignoreExpense = false
            isParsing = false
        }
    }

    fun loadScreenshotUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            parsingStatusMessage = if (uris.size == 1) {
                "Scanning screenshot on-device…"
            } else {
                "Scanning ${uris.size} screenshots on-device…"
            }
            isParsing = true
            try {
                val parsed = withContext(Dispatchers.IO) {
                    ScreenshotTransactionParser.extractFromUris(context, uris)
                }
                val suppressedFps = ExtractDiscardedStore.loadSuppressedFingerprints(context)
                val activeEntries = ExtractDiscardedStore.filterOutDiscarded(parsed.entries, suppressedFps)
                val reconciled = withContext(Dispatchers.Default) {
                    StatementImportReconciler.reconcile(
                        entries = activeEntries,
                        existingTransactions = existingTransactions,
                        wallets = wallets,
                        categories = categories,
                        associatedTitles = associatedTitles,
                        defaultWalletId = globalWalletId
                    )
                }
                sourceLabel = if (uris.size == 1) "Screenshot (PNG/JPG)" else "Screenshots (${uris.size} images)"
                loadedFileName = "${reconciled.size} found from ${uris.size} screenshot(s)"
                warnings = parsed.warnings
                items = reconciled
                isSmsMode = false
                selectedSourceApp = null
                loadedLiveIds = emptySet()
                activeFilter = StatementFilter.ALL
                activeTab = ExtractViewTab.REVIEW
                ignoreIncome = false
                ignoreExpense = false
                if (reconciled.isEmpty()) {
                    Toast.makeText(
                        context,
                        parsed.warnings.firstOrNull() ?: "No transactions found in screenshot(s).",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } finally {
                isParsing = false
                parsingStatusMessage = "Reading statement on-device…"
            }
        }
    }

    fun loadStatementUri(uri: Uri, password: String? = null) {
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty().lowercase()
        val uriLower = uri.toString().lowercase()
        if (mime.startsWith("image/") || uriLower.endsWith(".png") || uriLower.endsWith(".jpg") || uriLower.endsWith(".jpeg") || uriLower.endsWith(".webp")) {
            loadScreenshotUris(listOf(uri))
            return
        }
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

    val screenshotPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        onRelockRestored()
        if (uris.isNotEmpty()) {
            loadScreenshotUris(uris)
        }
    }

    LaunchedEffect(initialSharedImageUris) {
        if (initialSharedImageUris.isNotEmpty()) {
            loadScreenshotUris(initialSharedImageUris)
            onConsumeSharedImages()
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
                val discardedFps = ExtractDiscardedStore.loadSuppressedFingerprints(context)
                val activeEntries = ExtractDiscardedStore.filterOutDiscarded(result.entries, discardedFps)
                val reconciled = withContext(Dispatchers.Default) {
                    StatementImportReconciler.reconcile(
                        entries = activeEntries,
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

    fun launchScreenshotPicker() {
        onSuppressRelock()
        screenshotPickerLauncher.launch(arrayOf("image/*"))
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
                StatementFilter.REVIEW_REQUIRED -> item.matchStatus == StatementMatchStatus.POSSIBLE_DUPLICATE
                StatementFilter.DUPLICATES -> item.matchStatus == StatementMatchStatus.DUPLICATE_REFERENCE ||
                    item.matchStatus == StatementMatchStatus.POSSIBLE_DUPLICATE
                StatementFilter.EXPENSE -> item.selectedType == TxType.EXPENSE
                StatementFilter.INCOME -> item.selectedType == TxType.INCOME
                StatementFilter.TRANSFER -> item.selectedType == TxType.TRANSFER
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
    val reviewCount = remember(items) {
        items.count { it.matchStatus == StatementMatchStatus.POSSIBLE_DUPLICATE }
    }
    val dupCount = remember(items) {
        items.count {
            it.matchStatus == StatementMatchStatus.DUPLICATE_REFERENCE ||
                it.matchStatus == StatementMatchStatus.POSSIBLE_DUPLICATE
        }
    }
    val transferCount = remember(items) { items.count { it.selectedType == TxType.TRANSFER } }
    val skippedCount = remember(items) { items.count { it.matchStatus == StatementMatchStatus.SKIPPED_STATUS } }
    var showMoreFilters by remember { mutableStateOf(false) }
    var showTopOverflow by remember { mutableStateOf(false) }
    val extraFilterCount = (if (ignoreIncome) 1 else 0) + (if (ignoreExpense) 1 else 0)

    Scaffold(
        containerColor = LedgeKitDesign.colors.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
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
                            text = "Extract",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = LedgeKitTextStyles.Title2.fontSize,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (loadedFileName != null) {
                            Text(
                                text = loadedFileName.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = LedgeKitDesign.colors.textSecondary,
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
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    color = LedgeKitDesign.colors.textSecondary
                                )
                            }
                        }
                    } else {
                        IconButton(onClick = { requestSmsScan(selectedSmsRange) }) {
                            Icon(Icons.Default.Sms, contentDescription = "Scan SMS inbox")
                        }
                        Box {
                            IconButton(onClick = { showTopOverflow = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "More import sources")
                            }
                            DropdownMenu(
                                expanded = showTopOverflow,
                                onDismissRequest = { showTopOverflow = false },
                                containerColor = LedgeKitDesign.colors.surfacePrimary,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, LedgeKitDesign.colors.borderPrimary)
                            ) {
                                DropdownMenuItem(
                                text = { Text("Import screenshots (PNG/JPG)") },
                                leadingIcon = { Icon(Icons.Default.Image, contentDescription = null) },
                                onClick = {
                                    showTopOverflow = false
                                    launchScreenshotPicker()
                                }
                            )
                            DropdownMenuItem(
                                    text = { Text("Scan Gmail") },
                                    leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                                    onClick = {
                                        showTopOverflow = false
                                        showGmailDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Paste text") },
                                    leadingIcon = { Icon(Icons.Default.ContentPaste, contentDescription = null) },
                                    onClick = {
                                        showTopOverflow = false
                                        showPasteDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Choose file") },
                                    leadingIcon = { Icon(Icons.Default.UploadFile, contentDescription = null) },
                                    onClick = {
                                        showTopOverflow = false
                                        launchFilePicker()
                                    }
                                )
                            }
                        }
                    }
                }
            )
        },
        bottomBar = {
            val currencySym = walletMap[globalWalletId]?.currencySymbol ?: "₹"
            if (activeTab == ExtractViewTab.HIDDEN && hiddenEntries.isNotEmpty()) {
                val selectedHidden = hiddenEntries.filter { it.fingerprint in selectedHiddenFingerprints }
                DiscardedBottomBar(
                    selectedCount = selectedHidden.size,
                    selectedTotalPaise = selectedHidden.sumOf { it.amountPaise },
                    currencySymbol = currencySym,
                    onRestoreSelected = { unhideItems(selectedHidden) },
                    primaryActionLabel = "Unhide"
                )
            } else if (activeTab == ExtractViewTab.DISCARDED && discardedEntries.isNotEmpty()) {
                val selectedDiscarded = discardedEntries.filter { it.fingerprint in selectedDiscardedFingerprints }
                DiscardedBottomBar(
                    selectedCount = selectedDiscarded.size,
                    selectedTotalPaise = selectedDiscarded.sumOf { it.amountPaise },
                    currencySymbol = currencySym,
                    onRestoreSelected = { restoreDiscardedItems(selectedDiscarded) },
                    onHideSelected = { hideDiscardedItems(selectedDiscarded) }
                )
            } else if (activeTab == ExtractViewTab.REVIEW && items.isNotEmpty()) {
                val selectedTotalPaise = selectedItems.sumOf { it.entry.amountPaise }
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${selectedItems.size} selected",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = LedgeKitTextStyles.Body6.fontSize
                            )
                            Text(
                                text = "Total: ${Money.format(Money.fromPaise(selectedTotalPaise), currencySym)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = LedgeKitDesign.colors.textSecondary
                            )
                        }
                        if (selectedItems.isNotEmpty()) {
                            Surface(
                                onClick = { hideReviewItems(selectedItems) },
                                shape = LedgeKitButtonShape,
                                color = LedgeKitDesign.colors.surfaceSecondary,
                                border = BorderStroke(1.dp, LedgeKitDesign.colors.borderPrimary)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.VisibilityOff,
                                        contentDescription = "Hide selected",
                                        tint = LedgeKitDesign.colors.textPrimary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "Hide",
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        color = LedgeKitDesign.colors.textPrimary
                                    )
                                }
                            }
                            Surface(
                                onClick = { discardReviewItems(selectedItems) },
                                shape = LedgeKitButtonShape,
                                color = LedgeKitDesign.colors.textError.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, LedgeKitDesign.colors.textError.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.VisibilityOff,
                                        contentDescription = "Discard selected",
                                        tint = LedgeKitDesign.colors.textError,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Discard (${selectedItems.size})",
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        color = LedgeKitDesign.colors.textError
                                    )
                                }
                            }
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
                                        val importedRawLiveIds = importedIds.mapNotNullTo(HashSet()) { id ->
                                            id.takeIf { it.startsWith("live_") }?.removePrefix("live_")
                                        }
                                        val liveToRemove = importedRawLiveIds.intersect(loadedLiveIds)
                                        if (liveToRemove.isNotEmpty()) {
                                            UpiNotificationCaptureStore.removeByIds(context, liveToRemove)
                                            loadedLiveIds = loadedLiveIds - liveToRemove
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
                            },
                            colors = ledgeKitPrimaryButtonColors(),
                            shape = LedgeKitButtonShape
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
                            color = LedgeKitDesign.colors.textSecondary
                        )
                    }
                }
            }

            activeTab == ExtractViewTab.HIDDEN -> {
                val currencySym = walletMap[globalWalletId]?.currencySymbol ?: "₹"
                val allHiddenSelected = hiddenEntries.isNotEmpty() &&
                    hiddenEntries.all { it.fingerprint in selectedHiddenFingerprints }
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        ExtractReviewDiscardedTabs(
                            activeTab = activeTab,
                            reviewCount = items.size,
                            discardedCount = discardedEntries.size,
                            hiddenCount = hiddenEntries.size,
                            onSelectTab = { activeTab = it }
                        )
                    }
                    item {
                        HiddenEntriesBanner(
                            hiddenCount = hiddenEntries.size,
                            allSelected = allHiddenSelected,
                            onToggleSelectAll = {
                                selectedHiddenFingerprints = if (allHiddenSelected) {
                                    emptySet()
                                } else {
                                    hiddenEntries.mapTo(HashSet()) { it.fingerprint }
                                }
                            },
                            onUnhideAll = { unhideItems(hiddenEntries) }
                        )
                    }
                    if (hiddenEntries.isEmpty()) {
                        item { HiddenEmptyCard() }
                    } else {
                        items(hiddenEntries, key = { it.fingerprint }) { entry ->
                            val isSelected = entry.fingerprint in selectedHiddenFingerprints
                            DiscardedEntryCard(
                                entry = entry,
                                isSelected = isSelected,
                                currencySymbol = currencySym,
                                onToggleSelect = { checked ->
                                    selectedHiddenFingerprints = if (checked) {
                                        selectedHiddenFingerprints + entry.fingerprint
                                    } else {
                                        selectedHiddenFingerprints - entry.fingerprint
                                    }
                                },
                                onRestore = { unhideItems(listOf(entry)) }
                            )
                        }
                    }
                }
            }

            activeTab == ExtractViewTab.DISCARDED -> {
                val currencySym = walletMap[globalWalletId]?.currencySymbol ?: "₹"
                val allDiscardedSelected = discardedEntries.isNotEmpty() &&
                    discardedEntries.all { it.fingerprint in selectedDiscardedFingerprints }
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        ExtractReviewDiscardedTabs(
                            activeTab = activeTab,
                            reviewCount = items.size,
                            discardedCount = discardedEntries.size,
                            hiddenCount = hiddenEntries.size,
                            onSelectTab = { activeTab = it }
                        )
                    }
                    item {
                        DiscardedEntriesBanner(
                            discardedCount = discardedEntries.size,
                            allSelected = allDiscardedSelected,
                            onToggleSelectAll = {
                                selectedDiscardedFingerprints = if (allDiscardedSelected) {
                                    emptySet()
                                } else {
                                    discardedEntries.mapTo(HashSet()) { it.fingerprint }
                                }
                            },
                            onRestoreAll = { restoreDiscardedItems(discardedEntries) },
                            onRescan = { requestSmsScan(selectedSmsRange) }
                        )
                    }
                    if (discardedEntries.isEmpty()) {
                        item { DiscardedEmptyCard() }
                    } else {
                        items(discardedEntries, key = { it.fingerprint }) { entry ->
                            val isSelected = entry.fingerprint in selectedDiscardedFingerprints
                            DiscardedEntryCard(
                                entry = entry,
                                isSelected = isSelected,
                                currencySymbol = currencySym,
                                onToggleSelect = { checked ->
                                    selectedDiscardedFingerprints = if (checked) {
                                        selectedDiscardedFingerprints + entry.fingerprint
                                    } else {
                                        selectedDiscardedFingerprints - entry.fingerprint
                                    }
                                },
                                onRestore = { restoreDiscardedItems(listOf(entry)) }
                            )
                        }
                    }
                }
            }

            items.isEmpty() -> {
                Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                    if (discardedEntries.isNotEmpty() || hiddenEntries.isNotEmpty()) {
                        ExtractReviewDiscardedTabs(
                            activeTab = activeTab,
                            reviewCount = 0,
                            discardedCount = discardedEntries.size,
                            hiddenCount = hiddenEntries.size,
                            onSelectTab = { activeTab = it },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                    StatementImportEmptyView(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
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
                        onPickScreenshots = { launchScreenshotPicker() },
                        onPasteText = { showPasteDialog = true },
                        onScanGmail = { showGmailDialog = true },
                        onLoadLiveCaptured = ::loadLiveCapturedEntries
                    )
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        ExtractReviewDiscardedTabs(
                            activeTab = activeTab,
                            reviewCount = items.size,
                            discardedCount = discardedEntries.size,
                            hiddenCount = hiddenEntries.size,
                            onSelectTab = { activeTab = it }
                        )
                    }

                    // Unified Summary Card
                    item {
                        ExtractSummaryCard(
                            title = sourceLabel ?: "Statement",
                            subtitle = "${items.size} found",
                            readyCount = newCount,
                            reviewCount = reviewCount,
                            dupCount = dupCount,
                            skippedCount = skippedCount,
                            warnings = warnings,
                            onChangeSource = { launchFilePicker() },
                            onTapReady = { activeFilter = StatementFilter.NEW },
                            onTapReview = { activeFilter = StatementFilter.REVIEW_REQUIRED },
                            onTapDuplicates = { activeFilter = StatementFilter.DUPLICATES },
                            onSkipDuplicates = {
                                items = items.map {
                                    val isDup = it.matchStatus == StatementMatchStatus.DUPLICATE_REFERENCE ||
                                        it.matchStatus == StatementMatchStatus.POSSIBLE_DUPLICATE
                                    if (isDup) it.copy(isSelected = false) else it
                                }
                            }
                        )
                    }

                    // Compact Time Range Segmented Bar
                    item {
                        SmsTimeRangeSegmentedBar(
                            selectedRange = selectedSmsRange,
                            isSmsMode = isSmsMode,
                            onSelectRange = { selectedSmsRange = it },
                            onRescanRange = { requestSmsScan(it) }
                        )
                    }

                    // Status Filter Pills (All, Ready to add, Review required, Duplicates, Expenses, Income, Transfers)
                    item {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StatementFilter.entries
                                .filter { incomeTrackingEnabled || it != StatementFilter.INCOME }
                                .forEach { filter ->
                                    val count = when (filter) {
                                        StatementFilter.ALL -> items.size
                                        StatementFilter.NEW -> newCount
                                        StatementFilter.REVIEW_REQUIRED -> reviewCount
                                        StatementFilter.DUPLICATES -> dupCount
                                        StatementFilter.EXPENSE -> expenseCount
                                        StatementFilter.INCOME -> incomeCount
                                        StatementFilter.TRANSFER -> transferCount
                                    }
                                    val accent = when (filter) {
                                        StatementFilter.NEW -> LedgeKitDesign.colors.textSuccess
                                        StatementFilter.REVIEW_REQUIRED,
                                        StatementFilter.DUPLICATES -> LedgeKitDesign.colors.textWarning
                                        StatementFilter.EXPENSE -> LedgeKitDesign.colors.textError
                                        StatementFilter.INCOME -> LedgeKitDesign.colors.textSuccess
                                        else -> LedgeKitDesign.colors.actionPrimary
                                    }
                                    CompactPillChip(
                                        label = "${filter.label} ($count)",
                                        selected = activeFilter == filter,
                                        accent = accent,
                                        onClick = { activeFilter = filter }
                                    )
                                }
                        }
                    }

                    // Bank / App Source Filter Pills
                    if (sourceAppCounts.isNotEmpty()) {
                        item {
                            SourceAppFilterRow(
                                appCounts = sourceAppCounts,
                                selectedApp = selectedSourceApp,
                                onSelectApp = { selectedSourceApp = it }
                            )
                        }
                    }

                    // Single-line Bulk Actions + Collapsible More Filters Toggle
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExtractBulkActionRow(
                                visibleNewCount = visibleNewCount,
                                selectedCount = selectedItems.size,
                                extraFilterCount = extraFilterCount,
                                filtersExpanded = showMoreFilters,
                                onSelectNew = {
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
                                onBulkTag = { showBulkTagDialog = true },
                                onClear = { items = items.map { it.copy(isSelected = false) } },
                                onToggleFilters = { showMoreFilters = !showMoreFilters }
                            )
                            MoreFiltersDrawer(
                                expanded = showMoreFilters,
                                wallets = wallets,
                                globalWalletId = globalWalletId,
                                ignoreIncome = ignoreIncome,
                                ignoreExpense = ignoreExpense,
                                incomeCount = incomeCount,
                                expenseCount = expenseCount,
                                onSelectWallet = { wId ->
                                    globalWalletId = wId
                                    items = items.map { it.copy(selectedWalletId = wId) }
                                },
                                onToggleIgnoreIncome = {
                                    val next = !ignoreIncome
                                    ignoreIncome = next
                                    if (next) {
                                        items = items.map {
                                            if (it.selectedType == TxType.INCOME) it.copy(isSelected = false) else it
                                        }
                                    }
                                },
                                onToggleIgnoreExpense = {
                                    val next = !ignoreExpense
                                    ignoreExpense = next
                                    if (next) {
                                        items = items.map {
                                            if (it.selectedType == TxType.EXPENSE) it.copy(isSelected = false) else it
                                        }
                                    }
                                }
                            )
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
                            onReviewMatch = { if (item.matchedExistingTransaction != null) reviewingMatchItem = item else editingItem = item },
                            onDiscard = { discardReviewItems(listOf(item)) }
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
                    val rawLiveId = current.entry.id.removePrefix("live_")
                    if (rawLiveId in loadedLiveIds) {
                        UpiNotificationCaptureStore.removeByIds(context, setOf(rawLiveId))
                        loadedLiveIds = loadedLiveIds - rawLiveId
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
                    val rawLiveId = current.entry.id.removePrefix("live_")
                    if (rawLiveId in loadedLiveIds) {
                        UpiNotificationCaptureStore.removeByIds(context, setOf(rawLiveId))
                        loadedLiveIds = loadedLiveIds - rawLiveId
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

