package com.ledgekit.app.ui.screens

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ledgekit.app.data.AmountInputHelper
import com.ledgekit.app.data.BackupAndCsvManager
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.StatementImportReconciler
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.components.d3SpringPress
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.viewmodel.FinanceUiState
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.ledgekit.app.data.ReceiptAttachmentStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/** Strict calculator expression evaluator delegated to [AmountInputHelper]. */
internal fun evaluateCalcExpression(expr: String): Double? =
    AmountInputHelper.evaluateCalcExpression(expr)

private fun isSameDay(aMillis: Long, bMillis: Long): Boolean {
    val zone = ZoneId.systemDefault()
    val da = Instant.ofEpochMilli(aMillis).atZone(zone).toLocalDate()
    val db = Instant.ofEpochMilli(bMillis).atZone(zone).toLocalDate()
    return da == db
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun AddTransactionSheet(
    state: FinanceUiState,
    initialTx: TransactionEntity? = null,
    onDismiss: () -> Unit,
    onSaveBatch: (List<TransactionEntity>) -> Unit,
    onUpdateTx: (TransactionEntity) -> Unit = {},
    onSaveSmart: ((String, String, Long, Boolean, (Long) -> List<TransactionEntity>) -> Unit)? = null,
    onUpdateSmart: ((TransactionEntity, String, String) -> Unit)? = null,
    onDeleteTx: ((TransactionEntity) -> Unit)? = null
) {
    // Cashew flow: new transactions start on Enter Title sheet; edits open Full Form directly
    var step by remember(initialTx?.id) {
        mutableStateOf(if (initialTx != null) CashewAddStep.FULL_FORM else CashewAddStep.ENTER_TITLE)
    }

    var txType by remember(initialTx) { mutableStateOf(initialTx?.type ?: TxType.EXPENSE) }
    var amountText by remember(initialTx) {
        mutableStateOf(
            initialTx?.amount?.let {
                if (it % 1.0 == 0.0) it.toLong().toString() else String.format(Locale.US, "%.2f", it)
            } ?: ""
        )
    }
    var title by remember(initialTx) { mutableStateOf(initialTx?.title ?: "") }
    var note by remember(initialTx) { mutableStateOf(initialTx?.note ?: "") }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var isScanningReceipt by remember { mutableStateOf(false) }
    var txDateMillis by remember(initialTx) { mutableLongStateOf(initialTx?.dateMillis ?: System.currentTimeMillis()) }
    var isPaid by remember(initialTx) { mutableStateOf(initialTx?.isPaid ?: true) }
    var isRecurring by remember(initialTx) { mutableStateOf(initialTx?.isRecurring ?: false) }
    var recurringDaysText by remember(initialTx) { mutableStateOf((initialTx?.recurringDays ?: 30).toString()) }
    var splitCount by remember { mutableStateOf("1") }
    var currentParentCategoryInput by remember { mutableStateOf("") }
    var currentSubCategoryInput by remember { mutableStateOf("") }
    var categorySearch by remember { mutableStateOf("") }

    // Online Order Pipe Template state (Platform | Store | City | Items: ...)
    val parsedNoteParts = remember(initialTx?.id) {
        val raw = initialTx?.note?.trim().orEmpty()
        if (raw.contains("|")) raw.split("|").map { it.trim() } else emptyList()
    }
    val initialPlatform = remember(initialTx?.id) {
        parsedNoteParts.getOrNull(0)?.takeIf { it.isNotBlank() } ?: "Swiggy"
    }
    val initialMerchant = remember(initialTx?.id) {
        parsedNoteParts.getOrNull(1)?.takeIf { it.isNotBlank() && !it.startsWith("Items:", ignoreCase = true) } ?: ""
    }
    val initialLocation = remember(initialTx?.id) {
        parsedNoteParts.getOrNull(2)?.takeIf { it.isNotBlank() && !it.startsWith("Items:", ignoreCase = true) } ?: "Chennai"
    }
    val initialItems = remember(initialTx?.id) {
        parsedNoteParts.firstOrNull { it.startsWith("Items:", ignoreCase = true) }
            ?.substringAfter(":")?.trim().orEmpty()
    }

    var isOnlineOrder by remember { mutableStateOf(false) }
    var orderPlatform by remember { mutableStateOf(initialPlatform) }
    var orderMerchant by remember { mutableStateOf(initialMerchant) }
    var orderLocation by remember { mutableStateOf(initialLocation) }
    var orderItems by remember { mutableStateOf(initialItems) }
    var showMoreOptions by remember { mutableStateOf(false) }
    var showWalletPicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val defaultWalletId = initialTx?.walletId ?: state.selectedWalletId ?: state.wallets.firstOrNull()?.id ?: 1L
    var fromWalletId by remember(initialTx) { mutableLongStateOf(defaultWalletId) }
    var toWalletId by remember(initialTx) {
        mutableLongStateOf(
            initialTx?.toWalletId ?: state.wallets.firstOrNull { it.id != defaultWalletId }?.id ?: defaultWalletId
        )
    }

    val activeWallet = state.wallets.firstOrNull { it.id == fromWalletId }
    val activeCurrencySymbol = activeWallet?.currencySymbol ?: "₹"
    val attachedReceipts = remember(note) { ReceiptAttachmentStore.extractReceiptFileNames(note) }
    var viewingReceiptName by remember { mutableStateOf<String?>(null) }
    var viewingReceiptBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isLoadingReceiptPreview by remember { mutableStateOf(false) }

    val receiptPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            isScanningReceipt = true
            val alreadyHasReceipt = note.contains("[receipt:")
            coroutineScope.launch {
                val savedFile = if (!alreadyHasReceipt) {
                    withContext(Dispatchers.IO) {
                        ReceiptAttachmentStore.saveReceiptCopy(context, uri)
                    }
                } else {
                    null
                }
                if (savedFile != null && !note.contains("[receipt:")) {
                    note = (note.trim() + " [receipt:${savedFile.name}]").trim()
                }
                ReceiptAttachmentStore.scanReceiptUri(context, uri) { res ->
                    isScanningReceipt = false
                    res.onSuccess { parsed ->
                        if (parsed.totalAmountPaise != null && parsed.totalAmountPaise > 0L) {
                            val major = parsed.totalAmountPaise / 100.0
                            amountText = if (parsed.totalAmountPaise % 100L == 0L) {
                                (parsed.totalAmountPaise / 100L).toString()
                            } else {
                                String.format(Locale.US, "%.2f", major)
                            }
                        }
                        if (title.isBlank() && !parsed.merchantName.isNullOrBlank()) {
                            title = parsed.merchantName
                        }
                        val msg = buildString {
                            append(if (alreadyHasReceipt) "Receipt scanned" else "Receipt attached")
                            parsed.totalAmountPaise?.let { append(" • Total $activeCurrencySymbol${String.format(Locale.US, "%.2f", it / 100.0)}") }
                            parsed.merchantName?.let { append(" • $it") }
                        }
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    }.onFailure {
                        Toast.makeText(context, "Receipt attached (OCR unavailable)", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    val isInc = txType == TxType.INCOME
    val filteredCats = remember(state.categories, isInc) {
        state.categories.filter { it.isIncome == isInc }
    }
    val parentCats = remember(filteredCats) {
        filteredCats.filter { it.parentCategoryId == null }
    }
    val categoryById = remember(state.categories) { state.categories.associateBy { it.id } }

    var categoryManuallyChosen by remember(initialTx?.id) {
        mutableStateOf(initialTx != null)
    }

    // Preserve the chosen category when toggling Borrowed/Lent/No loan (all share isInc=false,
    // txType != TRANSFER). Only reset if the existing selection is invalid for the new type.
    val isTransfer = txType == TxType.TRANSFER
    var selectedCategoryId by remember(initialTx?.id) {
        val initialCat = initialTx?.categoryId
        val defaultForType = filteredCats.firstOrNull()?.id ?: 1L
        mutableLongStateOf(
            if (initialCat != null && categoryById[initialCat]?.isIncome == isInc) initialCat
            else defaultForType
        )
    }
    var categorySelected by remember(initialTx?.id) {
        mutableStateOf(initialTx != null || isTransfer)
    }
    LaunchedEffect(initialTx?.id, isInc, isTransfer) {
        if (isTransfer) {
            categorySelected = true
        } else {
            val currentValid = filteredCats.any { it.id == selectedCategoryId }
            if (!currentValid) {
                selectedCategoryId = filteredCats.firstOrNull()?.id ?: 1L
                if (initialTx == null) categorySelected = false
            }
        }
    }

    LaunchedEffect(selectedCategoryId, state.categories) {
        val sel = categoryById[selectedCategoryId]
        if (sel != null) {
            val parent = sel.parentCategoryId?.let { categoryById[it] }
            if (parent != null) {
                currentParentCategoryInput = parent.name
                currentSubCategoryInput = sel.name
            } else {
                currentParentCategoryInput = sel.name
                currentSubCategoryInput = ""
            }
        }
    }

    // History + associated_titles suggestions (inline chips, never steals keyboard focus)
    val allTitleSuggestions = remember(state.transactions, state.associatedTitles, state.categories, isInc) {
        val sampleNotes = state.transactions
            .filter { (it.type == TxType.INCOME) == isInc && it.title.isNotBlank() && it.note.isNotBlank() }
            .associate { it.title.trim().lowercase() to it.note }
        StatementImportReconciler.buildTitleSuggestions(
            isIncome = isInc,
            categories = state.categories,
            associatedTitles = state.associatedTitles,
            existingTransactions = state.transactions
        ).map { s ->
            TitleSuggestion(s.title, s.categoryId, s.count, sampleNotes[s.title.lowercase()].orEmpty())
        }
    }

    val filteredTitleSuggestions = remember(title, allTitleSuggestions, categoryById) {
        val q = title.trim()
        if (q.isBlank()) {
            allTitleSuggestions.take(8)
        } else {
            val normQ = q.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()
            allTitleSuggestions
                .filter { sug ->
                    !sug.title.equals(q, ignoreCase = true) &&
                        Money.relaxedSearchMatches(q, sug.title, categoryById[sug.categoryId]?.name.orEmpty(), sug.sampleNote)
                }
                .sortedWith(
                    compareByDescending<TitleSuggestion> { sug ->
                        val normTitle = sug.title.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()
                        when {
                            normTitle == normQ -> 3
                            normTitle.startsWith(normQ) -> 2
                            normTitle.contains(normQ) -> 1
                            else -> 0
                        }
                    }.thenByDescending { it.count }
                )
                .take(8)
        }
    }

    fun applyTitleAutoCategory(newTitle: String) {
        if (txType == TxType.TRANSFER || initialTx != null || categoryManuallyChosen) return
        val exact = allTitleSuggestions.firstOrNull { it.title.equals(newTitle.trim(), ignoreCase = true) }
        if (exact != null) {
            selectedCategoryId = exact.categoryId
            categorySelected = true
            return
        }
        val suggested = BackupAndCsvManager.suggestCategoryId(newTitle, state.categories, isInc)
        if (suggested != null) {
            selectedCategoryId = suggested
            categorySelected = true
        }
    }

    fun openDatePicker() {
        val zone = ZoneId.systemDefault()
        val zdt = Instant.ofEpochMilli(txDateMillis).atZone(zone)
        DatePickerDialog(
            context,
            { _, y, m, d ->
                txDateMillis = zdt.withYear(y).withMonth(m + 1).withDayOfMonth(d).toInstant().toEpochMilli()
            },
            zdt.year,
            zdt.monthValue - 1,
            zdt.dayOfMonth
        ).show()
    }

    fun openTimePicker() {
        val zone = ZoneId.systemDefault()
        val zdt = Instant.ofEpochMilli(txDateMillis).atZone(zone)
        TimePickerDialog(
            context,
            { _, h, min ->
                txDateMillis = zdt.withHour(h).withMinute(min).toInstant().toEpochMilli()
            },
            zdt.hour,
            zdt.minute,
            false
        ).show()
    }

    fun buildPipeNote(): String {
        val parts = mutableListOf(orderPlatform.trim())
        if (orderMerchant.isNotBlank()) parts.add(orderMerchant.trim())
        if (orderLocation.isNotBlank()) parts.add(orderLocation.trim())
        if (orderItems.isNotBlank()) parts.add("Items: ${orderItems.trim()}")
        return parts.joinToString(" | ")
    }

    val amtVal = remember(amountText) {
        val raw = evaluateCalcExpression(amountText) ?: amountText.toDoubleOrNull() ?: 0.0
        if (Money.isValidAmount(raw)) Money.sanitize(raw) else 0.0
    }
    val transferInvalid = txType == TxType.TRANSFER && (state.wallets.size < 2 || fromWalletId == toWalletId)

    fun commitTransaction() {
        if (!Money.isValidAmount(amtVal) || transferInvalid) return
        val recDays = recurringDaysText.toIntOrNull()?.coerceAtLeast(1) ?: 30
        val people = splitCount.toIntOrNull()?.coerceAtLeast(1) ?: 1
        val finalNote = if (isOnlineOrder) buildPipeNote() else note.trim()

        if (initialTx != null) {
            val resetAnchor = !isRecurring ||
                txDateMillis != initialTx.dateMillis ||
                recDays != initialTx.recurringDays
            val updated = initialTx.copy(
                walletId = fromWalletId,
                toWalletId = if (txType == TxType.TRANSFER) toWalletId else null,
                categoryId = selectedCategoryId,
                title = title.trim().ifBlank { initialTx.title },
                note = finalNote,
                amount = amtVal,
                type = txType,
                dateMillis = txDateMillis,
                isPaid = isPaid,
                isRecurring = isRecurring,
                recurringDays = recDays,
                recurringAnchorDay = if (resetAnchor) null else initialTx.recurringAnchorDay
            )
            val hasExistingCat = categoryById.containsKey(selectedCategoryId)
            if (txType != TxType.TRANSFER && !hasExistingCat && onUpdateSmart != null) {
                onUpdateSmart(updated, currentParentCategoryInput, currentSubCategoryInput)
            } else {
                onUpdateTx(updated)
            }
            onDismiss()
            return
        }

        val buildTxBatch: (Long) -> List<TransactionEntity> = { resolvedCatId ->
            if (txType == TxType.EXPENSE && people > 1) {
                val myShare = Money.sanitize(amtVal / people)
                val baseTitle = title.trim().ifBlank { "Split Expense" }
                val splitNote = if (finalNote.isBlank()) {
                    "Split $people ways (Total: ${formatINR(amtVal, activeCurrencySymbol)})"
                } else {
                    "$finalNote | Split $people ways (Total: ${formatINR(amtVal, activeCurrencySymbol)})"
                }
                listOf(
                    TransactionEntity(
                        walletId = fromWalletId,
                        categoryId = resolvedCatId,
                        title = "$baseTitle (My 1/$people share)",
                        note = splitNote,
                        amount = myShare,
                        type = TxType.EXPENSE,
                        dateMillis = txDateMillis,
                        isPaid = isPaid,
                        isRecurring = isRecurring,
                        recurringDays = recDays
                    )
                )
            } else {
                listOf(
                    TransactionEntity(
                        walletId = fromWalletId,
                        toWalletId = if (txType == TxType.TRANSFER) toWalletId else null,
                        categoryId = resolvedCatId,
                        title = title.trim().ifBlank {
                            if (txType == TxType.TRANSFER) "Wallet Transfer"
                            else currentParentCategoryInput.trim().ifBlank {
                                state.categories.firstOrNull { it.id == resolvedCatId }?.name ?: "Transaction"
                            }
                        },
                        note = finalNote,
                        amount = amtVal,
                        type = txType,
                        dateMillis = txDateMillis,
                        isPaid = isPaid,
                        isRecurring = isRecurring,
                        recurringDays = recDays
                    )
                )
            }
        }
        val hasExistingCat = categoryById.containsKey(selectedCategoryId)
        if (txType != TxType.TRANSFER && !hasExistingCat && onSaveSmart != null) {
            onSaveSmart(currentParentCategoryInput, currentSubCategoryInput, selectedCategoryId, isInc, buildTxBatch)
        } else {
            onSaveBatch(buildTxBatch(selectedCategoryId))
        }
        onDismiss()
    }

    // Theme-aware Structured Ledger palette
    val sheetCs = LedgeKitDesign.colors
    val bgDark = sheetCs.background
    val sheetDark = sheetCs.surfacePrimary
    val cardDark = sheetCs.surfaceSecondary
    val pillAccent = MaterialTheme.colorScheme.primary
    val pillAccentText = MaterialTheme.colorScheme.onPrimary
    val selCat = categoryById[selectedCategoryId]
    val selParentName = selCat?.parentCategoryId?.let { categoryById[it]?.name }
    val activeWalletName = state.wallets.firstOrNull { it.id == fromWalletId }?.name ?: "Account"

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgDark)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                AddTransactionTopBar(
                    isEditing = initialTx != null,
                    showQuickFlow = step == CashewAddStep.FULL_FORM && initialTx == null,
                    canDelete = initialTx != null && onDeleteTx != null,
                    onBack = onDismiss,
                    onQuickFlow = { step = CashewAddStep.ENTER_TITLE },
                    onRequestDelete = { showDeleteConfirm = true }
                )

                // Segmented Type Pills: Expense | Income | Transfer
                val primaryType = when (txType) {
                    TxType.INCOME -> TxType.INCOME
                    TxType.TRANSFER -> TxType.TRANSFER
                    else -> TxType.EXPENSE
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = sheetCs.surfacePrimary,
                    border = BorderStroke(1.dp, sheetCs.borderPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val tabs = listOf(
                            Triple(TxType.EXPENSE, "Expense", Color(0xFFEF4444)),
                            Triple(TxType.INCOME, "Income", Color(0xFF10B981)),
                            Triple(TxType.TRANSFER, "Transfer", Color(0xFF60A5FA))
                        )
                        tabs.forEach { (typeKey, label, dotColor) ->
                            val selected = primaryType == typeKey
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (selected) sheetCs.surfaceInverted else Color.Transparent)
                                    .clickable {
                                        txType = typeKey
                                        if (typeKey == TxType.TRANSFER) categorySelected = true
                                    }
                                    .padding(vertical = 9.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = when (typeKey) {
                                            TxType.EXPENSE -> Icons.Default.ArrowDropDown
                                            TxType.INCOME -> Icons.Default.ArrowDropUp
                                            else -> Icons.Default.SwapHoriz
                                        },
                                        contentDescription = null,
                                        tint = if (selected) dotColor else sheetCs.textTertiary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Text(
                                        label,
                                        color = if (selected) sheetCs.textInverted else sheetCs.textSecondary,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                    }
                }

                // Scrollable Structured Body
                val bannerAmountText = if (amtVal > 0.0) formatINR(amtVal, activeCurrencySymbol) else "${activeCurrencySymbol}0"
                val fullFormSuggestions = remember(filteredTitleSuggestions, title) {
                    val trimmed = title.trim()
                    filteredTitleSuggestions
                        .filterNot { it.title.equals(trimmed, ignoreCase = true) }
                        .take(5)
                        .map { it.title to it.categoryId }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. Centered Amount + 3D Category Hero Card
                    AddTransactionHeroCard(
                        txType = txType,
                        bannerAmountText = bannerAmountText,
                        categorySelected = categorySelected,
                        selCat = selCat,
                        selParentName = selParentName,
                        fallbackEmoji = state.categoryEmoji(selectedCategoryId),
                        onTapAmount = { step = CashewAddStep.ENTER_AMOUNT },
                        onTapCategory = { step = CashewAddStep.SELECT_CATEGORY }
                    )

                    // 2. 2-Column Metadata Grid (Date & Time | Account)
                    AddTransactionMetaGrid(
                        txDateMillis = txDateMillis,
                        activeWalletName = activeWalletName,
                        wallets = state.wallets,
                        fromWalletId = fromWalletId,
                        showWalletPicker = showWalletPicker,
                        onToggleWalletPicker = { showWalletPicker = !showWalletPicker },
                        onSelectWallet = {
                            fromWalletId = it
                            showWalletPicker = false
                        },
                        onOpenDatePicker = { openDatePicker() },
                        onOpenTimePicker = { openTimePicker() }
                    )

                    if (txType == TxType.TRANSFER) {
                        AddTransactionTransferDestinationRow(
                            wallets = state.wallets,
                            fromWalletId = fromWalletId,
                            toWalletId = toWalletId,
                            onToWalletChange = { toWalletId = it },
                            transferInvalid = transferInvalid
                        )
                    }

                    // 3. Clean Title Card + Inline Recent Suggestions
                    AddTransactionTitleCard(
                        title = title,
                        onTitleChange = { newVal ->
                            title = newVal
                            applyTitleAutoCategory(newVal)
                        },
                        suggestions = if (title.isNotBlank() && step == CashewAddStep.FULL_FORM) fullFormSuggestions else emptyList(),
                        onPickSuggestion = { sugTitle, sugCatId ->
                            title = sugTitle
                            selectedCategoryId = sugCatId
                            categorySelected = true
                            categoryManuallyChosen = true
                        }
                    )

                    // 4. Notes, Parsed Order Badge, Tags & Collapsible More Options
                    AddTransactionNotesAndOptionsCard(
                        isOnlineOrder = isOnlineOrder,
                        onToggleOnlineOrder = { isOnlineOrder = !isOnlineOrder },
                        note = note,
                        onNoteChange = { note = it },
                        isScanningReceipt = isScanningReceipt,
                        onScanReceiptClick = { if (!isScanningReceipt) receiptPickerLauncher.launch("image/*") },
                        attachedReceipts = attachedReceipts,
                        onViewReceiptClick = { targetReceipt ->
                            viewingReceiptName = targetReceipt
                            viewingReceiptBitmap = null
                            isLoadingReceiptPreview = true
                            coroutineScope.launch {
                                val decoded = withContext(Dispatchers.IO) {
                                    decodeReceiptPreviewBitmap(context, targetReceipt)
                                }
                                viewingReceiptBitmap = decoded
                                isLoadingReceiptPreview = false
                                if (decoded == null) {
                                    viewingReceiptName = null
                                    Toast.makeText(context, "Receipt file unavailable", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        orderPlatform = orderPlatform,
                        onOrderPlatformChange = { orderPlatform = it },
                        orderMerchant = orderMerchant,
                        onOrderMerchantChange = { orderMerchant = it },
                        orderLocation = orderLocation,
                        onOrderLocationChange = { orderLocation = it },
                        orderItems = orderItems,
                        onOrderItemsChange = { orderItems = it },
                        showMoreOptions = showMoreOptions,
                        onToggleMoreOptions = { showMoreOptions = !showMoreOptions },
                        splitCount = splitCount,
                        onSplitCountChange = { splitCount = it },
                        isPaid = isPaid,
                        onIsPaidChange = { isPaid = it },
                        isRecurring = isRecurring,
                        onIsRecurringChange = { isRecurring = it },
                        recurringDaysText = recurringDaysText,
                        onRecurringDaysChange = { recurringDaysText = it },
                        txType = txType,
                        onTxTypeChange = { txType = it },
                        amtVal = amtVal,
                        activeCurrencySymbol = activeCurrencySymbol,
                        pillAccent = pillAccent,
                        availableTags = remember(state.transactions) {
                            com.ledgekit.app.data.TransactionTagEngine.allTags(state.transactions).map { it.first }
                        }
                    )
                    Spacer(Modifier.height(12.dp))
                }

                // Bottom Tactile Royal-Blue Pill CTA
                val bottomCtaLabel = when {
                    txType != TxType.TRANSFER && !categorySelected -> "Select Category"
                    amtVal <= 0.0 -> "Enter Amount"
                    initialTx != null -> "Update Transaction"
                    else -> "Add Transaction"
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (transferInvalid) sheetCs.surfaceSecondary else TactileVelocityTokens.royalBlueCta,
                        modifier = Modifier
                            .fillMaxWidth()
                            .d3SpringPress(pressedScale = 0.98f) {
                                if (!transferInvalid) {
                                    when {
                                        txType != TxType.TRANSFER && !categorySelected -> step = CashewAddStep.SELECT_CATEGORY
                                        amtVal <= 0.0 -> step = CashewAddStep.ENTER_AMOUNT
                                        else -> commitTransaction()
                                    }
                                }
                            }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(vertical = 15.dp)
                        ) {
                            Text(
                                bottomCtaLabel,
                                color = if (transferInvalid) sheetCs.textDisabled else Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
            }

            if (showDeleteConfirm && initialTx != null && onDeleteTx != null) {
                AlertDialog(
                    onDismissRequest = { showDeleteConfirm = false },
                    title = { Text("Delete Transaction?") },
                    text = {
                        Text("Remove "${initialTx.title}" (${formatINR(initialTx.amount, activeCurrencySymbol)})? This cannot be undone.")
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                showDeleteConfirm = false
                                onDeleteTx(initialTx)
                                onDismiss()
                            }
                        ) {
                            Text("Delete", color = Color(0xFFE11D48), fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showDeleteConfirm = false }) {
                            Text("Cancel")
                        }
                    }
                )
            }

            if (viewingReceiptName != null) {
                AddTransactionReceiptPreviewDialog(
                    isLoading = isLoadingReceiptPreview,
                    bitmap = viewingReceiptBitmap,
                    onDismiss = {
                        viewingReceiptName = null
                        viewingReceiptBitmap = null
                    }
                )
            }

            if (step != CashewAddStep.FULL_FORM) {
                AddTransactionStepSheetsOverlay(
                    step = step,
                    onStepChange = { step = it },
                    state = state,
                    txType = txType,
                    title = title,
                    onTitleChange = { newVal ->
                        title = newVal
                        applyTitleAutoCategory(newVal)
                    },
                    filteredTitleSuggestions = filteredTitleSuggestions,
                    categoryById = categoryById,
                    parentCats = parentCats,
                    filteredCats = filteredCats,
                    selectedCategoryId = selectedCategoryId,
                    categorySelected = categorySelected,
                    onPickCategory = { catId, manual ->
                        selectedCategoryId = catId
                        categorySelected = true
                        if (manual) categoryManuallyChosen = true
                    },
                    onConfirmCategorySelected = { categorySelected = true },
                    categorySearch = categorySearch,
                    onCategorySearchChange = { categorySearch = it },
                    amountText = amountText,
                    onAmountTextChange = { amountText = it },
                    amtVal = amtVal,
                    activeCurrencySymbol = activeCurrencySymbol,
                    fromWalletId = fromWalletId,
                    onFromWalletChange = { fromWalletId = it },
                    onOpenDatePicker = { openDatePicker() }
                )
            }
        }
    }
}
