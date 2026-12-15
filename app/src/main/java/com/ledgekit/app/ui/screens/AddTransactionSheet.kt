package com.ledgekit.app.ui.screens

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ledgekit.app.data.AmountInputHelper
import com.ledgekit.app.data.BackupAndCsvManager
import com.ledgekit.app.data.CategoryEmojiHelper
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.components.formatDateOnly
import com.ledgekit.app.ui.theme.D3Colors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.viewmodel.FinanceUiState
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.ledgekit.app.data.ReceiptAttachmentStore
import com.ledgekit.app.data.TransactionTagEngine
import com.ledgekit.app.data.DateTimeFormatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Date
import java.util.Locale

private data class TitleSuggestion(
    val title: String,
    val categoryId: Long,
    val count: Int,
    val sampleNote: String
)

private enum class CashewAddStep {
    ENTER_TITLE,
    SELECT_CATEGORY,
    ENTER_AMOUNT,
    FULL_FORM
}

/** Strict calculator expression evaluator delegated to [AmountInputHelper]. */
internal fun evaluateCalcExpression(expr: String): Double? =
    AmountInputHelper.evaluateCalcExpression(expr)

private fun isSameDay(aMillis: Long, bMillis: Long): Boolean {
    val ca = Calendar.getInstance().apply { timeInMillis = aMillis }
    val cb = Calendar.getInstance().apply { timeInMillis = bMillis }
    return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) &&
        ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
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
    onUpdateSmart: ((TransactionEntity, String, String) -> Unit)? = null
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
    val allTitleSuggestions = remember(state.transactions, state.associatedTitles, isInc) {
        val map = LinkedHashMap<String, TitleSuggestion>()
        state.associatedTitles.forEach { a ->
            val cat = categoryById[a.categoryId]
            if (cat != null && cat.isIncome == isInc) {
                val key = a.title.trim().lowercase()
                if (key.isNotBlank() && key !in map) {
                    map[key] = TitleSuggestion(a.title.trim(), a.categoryId, 10, "")
                }
            }
        }
        state.transactions.filter { (it.type == TxType.INCOME) == isInc }.forEach { tx ->
            val clean = tx.title.trim()
            val key = clean.lowercase()
            if (clean.isNotBlank()) {
                val existing = map[key]
                if (existing == null) {
                    map[key] = TitleSuggestion(clean, tx.categoryId, 1, tx.note)
                } else {
                    map[key] = existing.copy(count = existing.count + 1)
                }
            }
        }
        map.values.sortedByDescending { it.count }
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
        val cal = Calendar.getInstance().apply { timeInMillis = txDateMillis }
        DatePickerDialog(
            context,
            { _, y, m, d ->
                cal.set(Calendar.YEAR, y)
                cal.set(Calendar.MONTH, m)
                cal.set(Calendar.DAY_OF_MONTH, d)
                txDateMillis = cal.timeInMillis
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    fun openTimePicker() {
        val cal = Calendar.getInstance().apply { timeInMillis = txDateMillis }
        TimePickerDialog(
            context,
            { _, h, min ->
                cal.set(Calendar.HOUR_OF_DAY, h)
                cal.set(Calendar.MINUTE, min)
                txDateMillis = cal.timeInMillis
            },
            cal.get(Calendar.HOUR_OF_DAY),
            cal.get(Calendar.MINUTE),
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

    // Cashew-inspired dark palette
    val sheetCs = LedgeKitDesign.colors
    val bgDark = sheetCs.background
    val sheetDark = sheetCs.surfacePrimary
    val cardDark = sheetCs.surfaceSecondary
    val fieldDark = Color(0xFF393D4E)
    val pillAccent = Color(0xFFADB6E6)
    val pillAccentText = Color(0xFF1A1E33)
    val selCat = categoryById[selectedCategoryId]
    val headerBannerColor = if (categorySelected && txType != TxType.TRANSFER) {
        Color(selCat?.colorHex ?: 0xFF353B4E).copy(alpha = 0.28f)
    } else {
        Color(0xFF2B3040)
    }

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
            // =========================================================================
            // BASE LAYER: CASHEW FULL-SCREEN ADD TRANSACTION PAGE
            // =========================================================================
            Column(modifier = Modifier.fillMaxSize()) {
                // Top App Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(headerBannerColor)
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = sheetCs.textPrimary
                            )
                        }
                        Text(
                            if (initialTx != null) "Edit Transaction" else "Add Transaction",
                            color = sheetCs.textPrimary,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (step == CashewAddStep.FULL_FORM && initialTx == null) {
                        TextButton(onClick = { step = CashewAddStep.ENTER_TITLE }) {
                            Text("Quick Flow", color = pillAccent, fontSize = 12.sp)
                        }
                    }
                }

                // Segmented Type Tabs: Expense | Income | Transfer (Cashew style)
                val primaryType = when (txType) {
                    TxType.INCOME -> TxType.INCOME
                    TxType.TRANSFER -> TxType.TRANSFER
                    else -> TxType.EXPENSE
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(sheetCs.surfacePrimary)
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
                                .background(if (selected) sheetCs.surfaceSecondary else Color.Transparent)
                                .clickable {
                                    txType = typeKey
                                    if (typeKey == TxType.TRANSFER) categorySelected = true
                                }
                                .padding(vertical = 13.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = when (typeKey) {
                                        TxType.EXPENSE -> Icons.Default.ArrowDropDown
                                        TxType.INCOME -> Icons.Default.ArrowDropUp
                                        else -> Icons.Default.SwapHoriz
                                    },
                                    contentDescription = null,
                                    tint = if (selected) dotColor else Color(0xFF64748B),
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    label,
                                    color = if (selected) sheetCs.textPrimary else Color(0xFF7B8499),
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }

                // Category Icon + Large Amount Banner (tappable!)
                val bannerAmountText = if (amtVal > 0.0) formatINR(amtVal, activeCurrencySymbol) else "${activeCurrencySymbol}0"
                val bannerAmountFontSize = when {
                    bannerAmountText.length <= 7 -> 30.sp
                    bannerAmountText.length <= 10 -> 26.sp
                    else -> 22.sp
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(headerBannerColor)
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clickable {
                                if (txType != TxType.TRANSFER) step = CashewAddStep.SELECT_CATEGORY
                            }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (categorySelected) Color(selCat?.colorHex ?: 0xFF6366F1L).copy(alpha = 0.25f)
                                    else sheetCs.surfaceSecondary
                                )
                        ) {
                            Text(
                                text = when {
                                    txType == TxType.TRANSFER -> "🔁"
                                    categorySelected -> state.categoryEmoji(selectedCategoryId)
                                    else -> "🏷️"
                                },
                                fontSize = 24.sp
                            )
                        }
                        Column(modifier = Modifier.weight(1f, fill = false)) {
                            Text(
                                text = when {
                                    txType == TxType.TRANSFER -> "Wallet Transfer"
                                    categorySelected -> state.categoryDisplayName(selectedCategoryId)
                                    else -> "Tap to pick"
                                },
                                color = sheetCs.textPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (txType == TxType.TRANSFER) "Between accounts" else "Tap to pick category",
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(Modifier.weight(0.001f))

                    Text(
                        text = bannerAmountText,
                        color = sheetCs.textPrimary,
                        fontSize = bannerAmountFontSize,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        softWrap = false,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { step = CashewAddStep.ENTER_AMOUNT }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                // Scrollable Body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Date & Time Row (Cashew style: Calendar icon + Today | 3 : 55)
                    val dateLabel = formatDateOnly(txDateMillis)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { openDatePicker() }
                                .padding(end = 8.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(cardDark)
                            ) {
                                Icon(Icons.Default.CalendarMonth, contentDescription = "Pick Date", tint = pillAccent, modifier = Modifier.size(20.dp))
                            }
                            Text(dateLabel, color = sheetCs.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(sheetCs.surfaceSecondary)
                                .clickable { openTimePicker() }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(DateTimeFormatters.formatHour12(txDateMillis), color = sheetCs.textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(":", color = Color(0xFF94A3B8), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(DateTimeFormatters.formatMinutePadded(txDateMillis), color = sheetCs.textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Spacer(Modifier.width(2.dp))
                            Text(DateTimeFormatters.formatAmPm(txDateMillis), color = pillAccent, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                        }
                    }

                    // Inline Category & Subcategory Rows (hidden for Transfer)
                    if (txType != TxType.TRANSFER && parentCats.isNotEmpty()) {
                        val activeParentId = categoryById[selectedCategoryId]?.parentCategoryId ?: selectedCategoryId
                        val subCatsForParent = remember(filteredCats, activeParentId) {
                            filteredCats.filter { it.parentCategoryId == activeParentId }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Category", color = Color(0xFF94A3B8), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(parentCats, key = { "fp_${it.id}" }) { p ->
                                    CashewPillChip(
                                        label = "${CategoryEmojiHelper.emojiFor(p.name, isIncome = p.isIncome)} ${p.name}",
                                        selected = activeParentId == p.id && categorySelected,
                                        onClick = {
                                            selectedCategoryId = p.id
                                            categorySelected = true
                                            categoryManuallyChosen = true
                                        }
                                    )
                                }
                            }
                            if (subCatsForParent.isNotEmpty()) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    item(key = "fs_parent_only_$activeParentId") {
                                        CashewPillChip(
                                            label = "Parent only",
                                            selected = selectedCategoryId == activeParentId && categorySelected,
                                            onClick = {
                                                selectedCategoryId = activeParentId
                                                categorySelected = true
                                                categoryManuallyChosen = true
                                            }
                                        )
                                    }
                                    items(subCatsForParent, key = { "fs_${it.id}" }) { sc ->
                                        CashewPillChip(
                                            label = "${state.categoryEmoji(sc.id)} ${sc.name}",
                                            selected = selectedCategoryId == sc.id && categorySelected,
                                            onClick = {
                                                selectedCategoryId = sc.id
                                                categorySelected = true
                                                categoryManuallyChosen = true
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Mode Chips: Default | Upcoming | Subscription
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            CashewPillChip(
                                label = "Default",
                                selected = isPaid && !isRecurring,
                                onClick = { isPaid = true; isRecurring = false }
                            )
                        }
                        item {
                            CashewPillChip(
                                label = "Upcoming",
                                selected = !isPaid,
                                onClick = { isPaid = false; isRecurring = false }
                            )
                        }
                        item {
                            CashewPillChip(
                                label = "Subscription",
                                selected = isRecurring,
                                onClick = { isRecurring = true; isPaid = true }
                            )
                        }
                    }

                    // Wallet Chips
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.wallets, key = { "fw_${it.id}" }) { w ->
                            CashewPillChip(
                                label = w.name,
                                selected = fromWalletId == w.id,
                                onClick = { fromWalletId = w.id }
                            )
                        }
                    }

                    if (txType == TxType.TRANSFER) {
                        Text("To Account", color = Color(0xFF94A3B8), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(state.wallets.filter { it.id != fromWalletId }, key = { "tw_${it.id}" }) { w ->
                                CashewPillChip(
                                    label = w.name,
                                    selected = toWalletId == w.id,
                                    onClick = { toWalletId = w.id }
                                )
                            }
                        }
                        if (transferInvalid) {
                            Text(
                                "Select two different accounts for a transfer.",
                                color = Color(0xFFFF6B6B),
                                fontSize = 12.sp
                            )
                        }
                    } else {
                        // Loan chips (No loan / Borrowed / Lent)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                CashewPillChip(
                                    label = "No loan",
                                    selected = txType == TxType.EXPENSE || txType == TxType.INCOME,
                                    onClick = {
                                        if (txType == TxType.BORROWED || txType == TxType.LENT) txType = TxType.EXPENSE
                                    }
                                )
                            }
                            item {
                                CashewPillChip(
                                    label = "Borrowed",
                                    selected = txType == TxType.BORROWED,
                                    onClick = { txType = TxType.BORROWED }
                                )
                            }
                            item {
                                CashewPillChip(
                                    label = "Lent",
                                    selected = txType == TxType.LENT,
                                    onClick = { txType = TxType.LENT }
                                )
                            }
                        }
                    }

                    // Title Field (NO DropdownMenu -> zero focus loss!)
                    OutlinedTextField(
                        value = title,
                        onValueChange = { newVal ->
                            title = newVal
                            applyTitleAutoCategory(newVal)
                        },
                        placeholder = { Text("Title", color = Color(0xFF94A3B8)) },
                        singleLine = true,
                        trailingIcon = {
                            Text("T", color = Color(0xFFCBD5E1), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = fieldDark,
                            unfocusedContainerColor = fieldDark,
                            focusedBorderColor = pillAccent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedTextColor = sheetCs.textPrimary,
                            unfocusedTextColor = sheetCs.textPrimary
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Inline title suggestions when editing Title in Full Form
                    val fullFormSuggestions = remember(filteredTitleSuggestions, title) {
                        val trimmed = title.trim()
                        filteredTitleSuggestions.filterNot { it.title.equals(trimmed, ignoreCase = true) }.take(5)
                    }
                    if (title.isNotBlank() && fullFormSuggestions.isNotEmpty() && step == CashewAddStep.FULL_FORM) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(fullFormSuggestions, key = { "ff_${it.title}" }) { sug ->
                                AssistChip(
                                    onClick = {
                                        title = sug.title
                                        selectedCategoryId = sug.categoryId
                                        categorySelected = true
                                        categoryManuallyChosen = true
                                    },
                                    label = { Text(sug.title, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                )
                            }
                        }
                    }

                    // Notes + Online Order Template Card (Cashew style)
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = fieldDark,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            if (!isOnlineOrder) {
                                OutlinedTextField(
                                    value = note,
                                    onValueChange = { note = it },
                                    placeholder = { Text("Notes", color = Color(0xFF94A3B8)) },
                                    minLines = 2,
                                    trailingIcon = {
                                        Icon(Icons.Default.Description, contentDescription = null, tint = Color(0xFFCBD5E1))
                                    },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = Color.Transparent,
                                        unfocusedContainerColor = Color.Transparent,
                                        focusedBorderColor = Color.Transparent,
                                        unfocusedBorderColor = Color.Transparent,
                                        focusedTextColor = sheetCs.textPrimary,
                                        unfocusedTextColor = sheetCs.textPrimary
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AssistChip(
                                        onClick = { if (!isScanningReceipt) receiptPickerLauncher.launch("image/*") },
                                        label = {
                                            Text(
                                                if (isScanningReceipt) "Scanning bill..." else "Scan Bill / Receipt",
                                                fontSize = 11.sp
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.AutoMirrored.Filled.ReceiptLong,
                                                contentDescription = "Scan bill receipt",
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    )
                                    if (attachedReceipts.isNotEmpty()) {
                                        val targetReceipt = attachedReceipts.last()
                                        AssistChip(
                                            onClick = {
                                                viewingReceiptName = targetReceipt
                                                viewingReceiptBitmap = null
                                                isLoadingReceiptPreview = true
                                                coroutineScope.launch {
                                                    val decoded = withContext(Dispatchers.IO) {
                                                        val bytes = ReceiptAttachmentStore.readReceiptBytes(context, targetReceipt)
                                                            ?: return@withContext null
                                                        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
                                                        var sample = 1
                                                        val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
                                                        while (maxDim / sample > 2048) { sample *= 2 }
                                                        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                                                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                                                    }
                                                    viewingReceiptBitmap = decoded
                                                    isLoadingReceiptPreview = false
                                                    if (decoded == null) {
                                                        viewingReceiptName = null
                                                        Toast.makeText(context, "Receipt file unavailable", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            },
                                            label = { Text("View Receipt", fontSize = 11.sp) },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Default.Image,
                                                    contentDescription = "View attached receipt",
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                        )
                                    }
                                    listOf("work", "kulfi", "personal").forEach { quickTag ->
                                        AssistChip(
                                            onClick = { note = TransactionTagEngine.appendTag(note, quickTag) },
                                            label = { Text("#$quickTag", fontSize = 11.sp) }
                                        )
                                    }
                                }
                            } else {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(listOf("Swiggy", "Zomato", "Zepto", "Blinkit", "Instamart")) { p ->
                                            CashewPillChip(
                                                label = p,
                                                selected = orderPlatform == p,
                                                onClick = { orderPlatform = p }
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = orderMerchant,
                                            onValueChange = { orderMerchant = it },
                                            label = { Text("Store") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = orderLocation,
                                            onValueChange = { orderLocation = it },
                                            label = { Text("City") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    OutlinedTextField(
                                        value = orderItems,
                                        onValueChange = { orderItems = it },
                                        label = { Text("Items (e.g. Chicken Biryani x1)") },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                            HorizontalDivider(color = Color(0xFF4B5063), thickness = 0.8.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { isOnlineOrder = !isOnlineOrder }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, tint = Color(0xFFCBD5E1), modifier = Modifier.size(18.dp))
                                    Text(
                                        if (isOnlineOrder) "Online Order Template (Active)" else "Online Order Template",
                                        color = sheetCs.textPrimary,
                                        fontSize = 14.sp
                                    )
                                }
                                Icon(
                                    if (isOnlineOrder) Icons.Default.Check else Icons.Default.Add,
                                    contentDescription = null,
                                    tint = if (isOnlineOrder) Color(0xFF10B981) else Color(0xFFCBD5E1)
                                )
                            }
                        }
                    }

                    // More Options Pill (Split Ways & Recurring interval)
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = sheetCs.surfaceSecondary,
                            modifier = Modifier.clickable { showMoreOptions = !showMoreOptions }
                        ) {
                            Text(
                                if (showMoreOptions) "Hide More Options" else "More Options",
                                color = Color(0xFF94A3B8),
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                            )
                        }
                    }

                    if (showMoreOptions) {
                        val people = (splitCount.toIntOrNull() ?: 1).coerceAtLeast(1)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = splitCount,
                                onValueChange = { splitCount = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Split Ways") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            if (isRecurring) {
                                OutlinedTextField(
                                    value = recurringDaysText,
                                    onValueChange = { recurringDaysText = it.filter { ch -> ch.isDigit() } },
                                    label = { Text("Repeat Days") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        if (txType == TxType.EXPENSE && people > 1 && amtVal > 0.0) {
                            Text(
                                "Your 1/$people share: ${formatINR(amtVal / people, activeCurrencySymbol)} (1 entry created)",
                                color = pillAccent,
                                fontSize = 12.sp
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                }

                // Bottom Full-Width CTA Bar (Cashew style)
                val bottomCtaLabel = when {
                    txType != TxType.TRANSFER && !categorySelected -> "Select Category"
                    amtVal <= 0.0 -> "Enter Amount"
                    initialTx != null -> "Update Transaction"
                    else -> "Add Transaction"
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (transferInvalid) Color(0xFF333745) else Color(0xFFD5B7D6),
                            RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
                        )
                        .clickable(enabled = !transferInvalid) {
                            when {
                                txType != TxType.TRANSFER && !categorySelected -> step = CashewAddStep.SELECT_CATEGORY
                                amtVal <= 0.0 -> step = CashewAddStep.ENTER_AMOUNT
                                else -> commitTransaction()
                            }
                        }
                        .padding(vertical = 18.dp)
                ) {
                    Text(
                        bottomCtaLabel,
                        color = if (transferInvalid) Color(0xFF94A3B8) else Color(0xFF231829),
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                }
            }

            if (viewingReceiptName != null) {
                Dialog(onDismissRequest = { viewingReceiptName = null; viewingReceiptBitmap = null }) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = sheetCs.surfacePrimary,
                        border = BorderStroke(1.dp, sheetCs.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Receipt Preview",
                                    color = sheetCs.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                                IconButton(onClick = { viewingReceiptName = null; viewingReceiptBitmap = null }) {
                                    Icon(Icons.Default.Close, contentDescription = "Close", tint = sheetCs.textSecondary)
                                }
                            }
                            if (isLoadingReceiptPreview) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().height(220.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator()
                                }
                            } else {
                                viewingReceiptBitmap?.let { bmp ->
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Attached receipt photo",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 420.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // =========================================================================
            // CASHEW STEP SHEETS OVERLAY (Enter Title -> Select Category -> Enter Amount)
            // =========================================================================
            if (step != CashewAddStep.FULL_FORM) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.58f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { step = CashewAddStep.FULL_FORM },
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Surface(
                        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
                        color = sheetDark,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {}
                    ) {
                        when (step) {
                            // ---------------------------------------------------------
                            // STEP 1: ENTER TITLE (Screenshot 1)
                            // ---------------------------------------------------------
                            CashewAddStep.ENTER_TITLE -> {
                                val focusRequester = remember { FocusRequester() }
                                LaunchedEffect(Unit) {
                                    runCatching { focusRequester.requestFocus() }
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 20.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "Enter Title",
                                            color = sheetCs.textPrimary,
                                            fontSize = 24.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        IconButton(onClick = { openDatePicker() }) {
                                            Icon(
                                                Icons.Default.CalendarMonth,
                                                contentDescription = "Pick Date",
                                                tint = Color(0xFFCBD5E1)
                                            )
                                        }
                                    }

                                    OutlinedTextField(
                                        value = title,
                                        onValueChange = { newVal ->
                                            title = newVal
                                            applyTitleAutoCategory(newVal)
                                        },
                                        placeholder = { Text("Title", color = Color(0xFF94A3B8)) },
                                        singleLine = true,
                                        trailingIcon = {
                                            if (title.isNotEmpty()) {
                                                IconButton(onClick = { title = "" }) {
                                                    Icon(Icons.Default.Close, contentDescription = "Clear", tint = Color(0xFFCBD5E1))
                                                }
                                            } else {
                                                Text("T", color = Color(0xFFCBD5E1), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                            }
                                        },
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                        keyboardActions = KeyboardActions(
                                            onNext = {
                                                step = if (txType == TxType.TRANSFER || categorySelected) {
                                                    CashewAddStep.ENTER_AMOUNT
                                                } else {
                                                    CashewAddStep.SELECT_CATEGORY
                                                }
                                            }
                                        ),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = fieldDark,
                                            unfocusedContainerColor = fieldDark,
                                            focusedBorderColor = pillAccent,
                                            unfocusedBorderColor = Color.Transparent,
                                            focusedTextColor = sheetCs.textPrimary,
                                            unfocusedTextColor = sheetCs.textPrimary
                                        ),
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(focusRequester)
                                    )

                                    // Inline suggestion chips (never steals keyboard focus)
                                    if (filteredTitleSuggestions.isNotEmpty()) {
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            items(filteredTitleSuggestions, key = { "s1_${it.title}" }) { sug ->
                                                val catName = categoryById[sug.categoryId]?.name.orEmpty()
                                                Surface(
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = cardDark,
                                                    border = BorderStroke(1.dp, Color(0xFF454A60)),
                                                    modifier = Modifier.clickable {
                                                        title = sug.title
                                                        selectedCategoryId = sug.categoryId
                                                        categorySelected = true
                                                        categoryManuallyChosen = true
                                                        step = CashewAddStep.ENTER_AMOUNT
                                                    }
                                                ) {
                                                    Text(
                                                        text = if (catName.isNotBlank()) "${sug.title} • $catName" else sug.title,
                                                        color = Color(0xFFE2E8F0),
                                                        fontSize = 12.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Primary CTA button (Cashew style pill)
                                    val nextLabel = when {
                                        txType == TxType.TRANSFER -> "Enter Amount"
                                        categorySelected -> "Next • ${state.categoryDisplayName(selectedCategoryId)}"
                                        else -> "Select Category"
                                    }
                                    Button(
                                        onClick = {
                                            step = if (txType == TxType.TRANSFER || categorySelected) {
                                                CashewAddStep.ENTER_AMOUNT
                                            } else {
                                                CashewAddStep.SELECT_CATEGORY
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = pillAccent,
                                            contentColor = pillAccentText
                                        ),
                                        shape = RoundedCornerShape(26.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(52.dp)
                                    ) {
                                        Text(
                                            nextLabel,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 15.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }

                            // ---------------------------------------------------------
                            // STEP 1B: SELECT CATEGORY SHEET
                            // ---------------------------------------------------------
                            CashewAddStep.SELECT_CATEGORY -> {
                                val searchQ = categorySearch.trim()
                                val matchingParents = remember(parentCats, filteredCats, searchQ) {
                                    if (searchQ.isBlank()) parentCats
                                    else parentCats.filter { p ->
                                        Money.relaxedSearchMatches(searchQ, p.name) ||
                                            filteredCats.any { it.parentCategoryId == p.id && Money.relaxedSearchMatches(searchQ, p.name, it.name) }
                                    }
                                }
                                val matchingSubs = remember(filteredCats, categoryById, searchQ) {
                                    if (searchQ.isBlank()) emptyList()
                                    else filteredCats.filter { sc ->
                                        val pName = sc.parentCategoryId?.let { categoryById[it]?.name }.orEmpty()
                                        sc.parentCategoryId != null && Money.relaxedSearchMatches(searchQ, pName, sc.name)
                                    }
                                }
                                val activeParentId = categoryById[selectedCategoryId]?.parentCategoryId ?: selectedCategoryId
                                val activeParentName = categoryById[activeParentId]?.name.orEmpty()
                                val subCats = remember(filteredCats, activeParentId) {
                                    filteredCats.filter { it.parentCategoryId == activeParentId }
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 520.dp)
                                        .verticalScroll(rememberScrollState())
                                        .padding(horizontal = 20.dp, vertical = 18.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Select Category", color = sheetCs.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                                        TextButton(onClick = {
                                            step = if (amtVal <= 0.0) CashewAddStep.ENTER_AMOUNT else CashewAddStep.FULL_FORM
                                        }) {
                                            Text("Done", color = pillAccent, fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    OutlinedTextField(
                                        value = categorySearch,
                                        onValueChange = { categorySearch = it },
                                        placeholder = { Text("Search category or subcategory", color = Color(0xFF94A3B8)) },
                                        singleLine = true,
                                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFF94A3B8)) },
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = fieldDark,
                                            unfocusedContainerColor = fieldDark,
                                            focusedBorderColor = pillAccent,
                                            unfocusedBorderColor = Color.Transparent,
                                            focusedTextColor = sheetCs.textPrimary,
                                            unfocusedTextColor = sheetCs.textPrimary
                                        ),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    if (searchQ.isNotBlank() && matchingSubs.isNotEmpty()) {
                                        Text("Matching Subcategories", color = Color(0xFF94A3B8), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            matchingSubs.forEach { sc ->
                                                val pName = sc.parentCategoryId?.let { categoryById[it]?.name }.orEmpty()
                                                val label = if (pName.isNotBlank()) "${state.categoryEmoji(sc.id)} $pName › ${sc.name}" else "${state.categoryEmoji(sc.id)} ${sc.name}"
                                                CashewPillChip(
                                                    label = label,
                                                    selected = selectedCategoryId == sc.id,
                                                    onClick = {
                                                        selectedCategoryId = sc.id
                                                        categorySelected = true
                                                        categoryManuallyChosen = true
                                                        step = if (amtVal <= 0.0) CashewAddStep.ENTER_AMOUNT else CashewAddStep.FULL_FORM
                                                    }
                                                )
                                            }
                                        }
                                    }

                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        matchingParents.forEach { p ->
                                            val isSel = selectedCategoryId == p.id || categoryById[selectedCategoryId]?.parentCategoryId == p.id
                                            val hasKids = filteredCats.any { it.parentCategoryId == p.id }
                                            CashewPillChip(
                                                label = "${CategoryEmojiHelper.emojiFor(p.name, isIncome = p.isIncome)} ${p.name}",
                                                selected = isSel,
                                                onClick = {
                                                    selectedCategoryId = p.id
                                                    categorySelected = true
                                                    categoryManuallyChosen = true
                                                    if (!hasKids) {
                                                        step = if (amtVal <= 0.0) CashewAddStep.ENTER_AMOUNT else CashewAddStep.FULL_FORM
                                                    }
                                                }
                                            )
                                        }
                                    }

                                    if (subCats.isNotEmpty()) {
                                        HorizontalDivider(color = Color(0xFF3A3F52))
                                        Text(
                                            text = if (activeParentName.isNotBlank()) "Subcategory of $activeParentName" else "Subcategory",
                                            color = Color(0xFF94A3B8),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            CashewPillChip(
                                                label = "Parent only",
                                                selected = selectedCategoryId == activeParentId,
                                                onClick = {
                                                    selectedCategoryId = activeParentId
                                                    categorySelected = true
                                                    categoryManuallyChosen = true
                                                    step = if (amtVal <= 0.0) CashewAddStep.ENTER_AMOUNT else CashewAddStep.FULL_FORM
                                                }
                                            )
                                            subCats.forEach { sc ->
                                                CashewPillChip(
                                                    label = "${state.categoryEmoji(sc.id)} ${sc.name}",
                                                    selected = selectedCategoryId == sc.id,
                                                    onClick = {
                                                        selectedCategoryId = sc.id
                                                        categorySelected = true
                                                        categoryManuallyChosen = true
                                                        step = if (amtVal <= 0.0) CashewAddStep.ENTER_AMOUNT else CashewAddStep.FULL_FORM
                                                    }
                                                )
                                            }
                                        }
                                    }

                                    Button(
                                        onClick = {
                                            categorySelected = true
                                            step = if (amtVal <= 0.0) CashewAddStep.ENTER_AMOUNT else CashewAddStep.FULL_FORM
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = pillAccent,
                                            contentColor = pillAccentText
                                        ),
                                        shape = RoundedCornerShape(26.dp),
                                        modifier = Modifier.fillMaxWidth().height(50.dp)
                                    ) {
                                        Text(
                                            if (amtVal <= 0.0) "Next • Enter Amount" else "Confirm Category",
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            // ---------------------------------------------------------
                            // STEP 2: ENTER AMOUNT WITH CALCULATOR KEYPAD (Screenshot 2)
                            // ---------------------------------------------------------
                            CashewAddStep.ENTER_AMOUNT -> {
                                var amountError by remember { mutableStateOf<String?>(null) }
                                val groupedExpr = remember(amountText, activeCurrencySymbol) {
                                    AmountInputHelper.formatGroupedExpression(amountText, activeCurrencySymbol)
                                }
                                val evaluated = remember(amountText) {
                                    val stripped = AmountInputHelper.stripTrailingOperator(amountText)
                                    if (stripped.isBlank()) null else evaluateCalcExpression(stripped)
                                }
                                val liveResultText = when {
                                    amountText.isBlank() -> "${activeCurrencySymbol}0"
                                    evaluated != null && evaluated.isFinite() -> formatINR(evaluated, activeCurrencySymbol)
                                    else -> "—"
                                }
                                val resultFontSize = when {
                                    liveResultText.length <= 7 -> 34.sp
                                    liveResultText.length <= 10 -> 28.sp
                                    else -> 24.sp
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 20.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            "Enter Amount",
                                            color = sheetCs.textPrimary,
                                            fontSize = 24.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                        TextButton(onClick = { step = CashewAddStep.ENTER_TITLE }) {
                                            Text(
                                                title.ifBlank { "Edit Title" },
                                                color = pillAccent,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    // Two right-aligned lines: grouped expression (top) + live result (bottom)
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = Alignment.End,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = groupedExpr.ifBlank { " " },
                                            color = Color(0xFF94A3B8),
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Medium,
                                            textAlign = TextAlign.End,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                            style = TextStyle(fontFeatureSettings = "tnum"),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Text(
                                            text = liveResultText,
                                            color = if (liveResultText == "—") Color(0xFFF87171) else sheetCs.textPrimary,
                                            fontSize = resultFontSize,
                                            fontWeight = FontWeight.ExtraBold,
                                            textAlign = TextAlign.End,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                            style = TextStyle(fontFeatureSettings = "tnum"),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        amountError?.let { errText ->
                                            Text(
                                                text = errText,
                                                color = Color(0xFFFF6B6B),
                                                fontSize = 12.sp,
                                                textAlign = TextAlign.End,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }

                                    // Wallet selector chips directly above keypad
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(state.wallets, key = { "kw_${it.id}" }) { w ->
                                            CashewPillChip(
                                                label = w.name,
                                                selected = fromWalletId == w.id,
                                                onClick = { fromWalletId = w.id }
                                            )
                                        }
                                    }

                                    // 4x4 Calculator Keypad (Cashew layout)
                                    val rows = listOf(
                                        listOf("1", "2", "3", "÷"),
                                        listOf("4", "5", "6", "×"),
                                        listOf("7", "8", "9", "-"),
                                        listOf(".", "0", "⌫", "+")
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(20.dp),
                                        color = Color(0xFF333747),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            rows.forEach { rowKeys ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    rowKeys.forEach { key ->
                                                        Box(
                                                            contentAlignment = Alignment.Center,
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .height(54.dp)
                                                                .clip(RoundedCornerShape(14.dp))
                                                                .combinedClickable(
                                                                    onClick = {
                                                                        amountError = null
                                                                        amountText = AmountInputHelper.appendKey(amountText, key)
                                                                    },
                                                                    onLongClick = if (key == "⌫") {
                                                                        {
                                                                            amountError = null
                                                                            amountText = ""
                                                                        }
                                                                    } else null
                                                                )
                                                        ) {
                                                            if (key == "⌫") {
                                                                Icon(
                                                                    Icons.AutoMirrored.Filled.Backspace,
                                                                    contentDescription = "Backspace (hold to clear)",
                                                                    tint = sheetCs.textPrimary,
                                                                    modifier = Modifier.size(22.dp)
                                                                )
                                                            } else {
                                                                Text(
                                                                    key,
                                                                    color = sheetCs.textPrimary,
                                                                    fontSize = 22.sp,
                                                                    fontWeight = FontWeight.Medium
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    Button(
                                        onClick = {
                                            val cleaned = AmountInputHelper.stripTrailingOperator(amountText)
                                            val res = evaluateCalcExpression(cleaned)
                                            if (res != null && Money.isValidAmount(res)) {
                                                val clean = Money.sanitize(res)
                                                amountText = if (clean % 1.0 == 0.0) clean.toLong().toString()
                                                else String.format(Locale.US, "%.2f", clean)
                                                amountError = null
                                                step = CashewAddStep.FULL_FORM
                                            } else {
                                                amountError = if (cleaned.contains("/") || cleaned.contains("÷")) {
                                                    "Invalid expression or division by zero"
                                                } else {
                                                    "Enter a valid amount greater than 0"
                                                }
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = pillAccent,
                                            contentColor = pillAccentText
                                        ),
                                        shape = RoundedCornerShape(26.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(52.dp)
                                    ) {
                                        Text("Set Amount", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    }
                                }
                            }

                            CashewAddStep.FULL_FORM -> Unit
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CashewPillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) D3Colors.SignalPrimary.copy(alpha = 0.20f) else D3Colors.DarkBgElevated,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) D3Colors.SignalPrimary else D3Colors.DarkBorderStrong
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = if (selected) D3Colors.DarkTextPrimary else D3Colors.DarkTextSecondary,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
        )
    }
}
