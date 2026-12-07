package com.ledgekit.app.ui.screens

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.BackupAndCsvManager
import com.ledgekit.app.data.CategoryEmojiHelper
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.components.formatShortDate
import com.ledgekit.app.viewmodel.FinanceUiState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private data class TitleSuggestion(
    val title: String,
    val categoryId: Long,
    val count: Int,
    val sampleNote: String
)

private enum class AddTxStep {
    ENTER_TITLE,
    ENTER_AMOUNT,
    FULL_FORM
}

/** Evaluates simple calculator expressions like "150+45", "300/2", "120*3". */
private fun evaluateCalcExpression(expr: String): Double? {
    val clean = expr.replace("×", "*").replace("÷", "/").replace(" ", "")
    if (clean.isBlank()) return null
    clean.toDoubleOrNull()?.let { return it }
    return try {
        val tokens = mutableListOf<String>()
        val num = StringBuilder()
        for (i in clean.indices) {
            val c = clean[i]
            if (c.isDigit() || c == '.' || (c == '-' && (i == 0 || clean[i - 1] in "+-*/"))) {
                num.append(c)
            } else if (c in "+-*/") {
                if (num.isNotEmpty()) {
                    tokens.add(num.toString())
                    num.clear()
                }
                tokens.add(c.toString())
            }
        }
        if (num.isNotEmpty()) tokens.add(num.toString())
        if (tokens.isEmpty()) return null

        // First pass: * and /
        val pass1 = mutableListOf<String>()
        var idx = 0
        while (idx < tokens.size) {
            val t = tokens[idx]
            if ((t == "*" || t == "/") && pass1.isNotEmpty() && idx + 1 < tokens.size) {
                val left = pass1.removeAt(pass1.lastIndex).toDoubleOrNull() ?: return null
                val right = tokens[idx + 1].toDoubleOrNull() ?: return null
                val res = if (t == "*") left * right else if (right != 0.0) left / right else return null
                pass1.add(res.toString())
                idx += 2
            } else {
                pass1.add(t)
                idx++
            }
        }
        // Second pass: + and -
        var acc = pass1.firstOrNull()?.toDoubleOrNull() ?: return null
        idx = 1
        while (idx + 1 < pass1.size) {
            val op = pass1[idx]
            val rhs = pass1[idx + 1].toDoubleOrNull() ?: return null
            acc = when (op) {
                "+" -> acc + rhs
                "-" -> acc - rhs
                else -> acc
            }
            idx += 2
        }
        acc
    } catch (_: Exception) {
        null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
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
    // Cashew-style 3-step quick flow for new transactions; direct full form when editing
    var step by remember(initialTx?.id) {
        mutableStateOf(if (initialTx != null) AddTxStep.FULL_FORM else AddTxStep.ENTER_TITLE)
    }

    var txType by remember(initialTx) { mutableStateOf(initialTx?.type ?: TxType.EXPENSE) }
    var amountText by remember(initialTx) {
        mutableStateOf(initialTx?.amount?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() } ?: "")
    }
    var title by remember(initialTx) { mutableStateOf(initialTx?.title ?: "") }
    var note by remember(initialTx) { mutableStateOf(initialTx?.note ?: "") }
    val context = LocalContext.current
    var txDateMillis by remember(initialTx) { mutableLongStateOf(initialTx?.dateMillis ?: System.currentTimeMillis()) }
    var isPaid by remember(initialTx) { mutableStateOf(initialTx?.isPaid ?: true) }
    var isRecurring by remember(initialTx) { mutableStateOf(initialTx?.isRecurring ?: false) }
    var recurringDaysText by remember(initialTx) { mutableStateOf((initialTx?.recurringDays ?: 30).toString()) }
    var splitCount by remember { mutableStateOf("1") }
    var currentParentCategoryInput by remember { mutableStateOf("") }
    var currentSubCategoryInput by remember { mutableStateOf("") }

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
    var showCategoryPickerInForm by remember { mutableStateOf(false) }
    var showMoreOptions by remember { mutableStateOf(false) }

    val defaultWalletId = initialTx?.walletId ?: state.selectedWalletId ?: state.wallets.firstOrNull()?.id ?: 1L
    var fromWalletId by remember(initialTx) { mutableLongStateOf(defaultWalletId) }
    var toWalletId by remember(initialTx) {
        mutableLongStateOf(
            initialTx?.toWalletId ?: state.wallets.firstOrNull { it.id != defaultWalletId }?.id ?: defaultWalletId
        )
    }

    val isInc = txType == TxType.INCOME
    val filteredCats = remember(state.categories, isInc) {
        state.categories.filter { it.isIncome == isInc }
    }
    val parentCats = remember(filteredCats) {
        filteredCats.filter { it.parentCategoryId == null }
    }
    val categoryById = remember(state.categories) { state.categories.associateBy { it.id } }

    var selectedCategoryId by remember(initialTx, isInc) {
        mutableLongStateOf(initialTx?.categoryId ?: filteredCats.firstOrNull()?.id ?: 1L)
    }

    // Sync parent/sub input labels when selectedCategoryId changes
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

    // Build title suggestions from past transactions + Cashew associated_titles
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

    val filteredTitleSuggestions = remember(title, allTitleSuggestions) {
        val q = title.trim().lowercase()
        if (q.isBlank()) allTitleSuggestions.take(6)
        else allTitleSuggestions.filter { it.title.lowercase().contains(q) }.take(6)
    }

    fun applyTitleAutoCategory(newTitle: String) {
        val exact = allTitleSuggestions.firstOrNull { it.title.equals(newTitle.trim(), ignoreCase = true) }
        if (exact != null) {
            selectedCategoryId = exact.categoryId
            return
        }
        val suggested = BackupAndCsvManager.suggestCategoryId(newTitle, state.categories, isInc)
        if (suggested != null) {
            selectedCategoryId = suggested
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

    fun commitTransaction() {
        val amt = evaluateCalcExpression(amountText) ?: amountText.toDoubleOrNull() ?: 0.0
        if (amt <= 0.0) return
        val recDays = recurringDaysText.toIntOrNull()?.coerceAtLeast(1) ?: 30
        val people = splitCount.toIntOrNull()?.coerceAtLeast(1) ?: 1
        val finalNote = if (isOnlineOrder) buildPipeNote() else note.trim()

        if (initialTx != null) {
            val updated = initialTx.copy(
                walletId = fromWalletId,
                toWalletId = if (txType == TxType.TRANSFER) toWalletId else null,
                categoryId = selectedCategoryId,
                title = title.trim().ifBlank { initialTx.title },
                note = finalNote,
                amount = amt,
                type = txType,
                dateMillis = txDateMillis,
                isPaid = isPaid,
                isRecurring = isRecurring,
                recurringDays = recDays
            )
            if (txType != TxType.TRANSFER && onUpdateSmart != null) {
                onUpdateSmart(updated, currentParentCategoryInput, currentSubCategoryInput)
            } else {
                onUpdateTx(updated)
            }
            onDismiss()
            return
        }

        val buildTxBatch: (Long) -> List<TransactionEntity> = { resolvedCatId ->
            if (txType == TxType.EXPENSE && people > 1) {
                val myShare = amt / people
                val baseTitle = title.trim().ifBlank { "Split Expense" }
                val splitNote = if (finalNote.isBlank()) {
                    "Split $people ways (Total: ${formatINR(amt)})"
                } else {
                    "$finalNote | Split $people ways (Total: ${formatINR(amt)})"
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
                        amount = amt,
                        type = txType,
                        dateMillis = txDateMillis,
                        isPaid = isPaid,
                        isRecurring = isRecurring,
                        recurringDays = recDays
                    )
                )
            }
        }
        if (txType != TxType.TRANSFER && onSaveSmart != null) {
            onSaveSmart(currentParentCategoryInput, currentSubCategoryInput, selectedCategoryId, isInc, buildTxBatch)
        } else {
            onSaveBatch(buildTxBatch(selectedCategoryId))
        }
        onDismiss()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top bar: Back/Title + Transaction Type Tabs (Expense / Income / Transfer / Loans)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (initialTx != null) "Edit Transaction" else "Add Transaction",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold
                )
                if (step != AddTxStep.FULL_FORM) {
                    TextButton(onClick = { step = AddTxStep.FULL_FORM }) {
                        Text("Full Form", fontSize = 12.sp)
                    }
                }
            }

            // Type Selector Row
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val types = listOf(
                    TxType.EXPENSE to "Expense",
                    TxType.INCOME to "Income",
                    TxType.TRANSFER to "Transfer",
                    TxType.BORROWED to "Borrowed",
                    TxType.LENT to "Lent"
                )
                items(types) { (tKey, tLabel) ->
                    FilterChip(
                        selected = txType == tKey,
                        onClick = { txType = tKey },
                        label = { Text(tLabel, fontWeight = FontWeight.SemiBold) }
                    )
                }
            }

            when (step) {
                // =========================================================================
                // STEP 1: CASHEW-STYLE "ENTER TITLE" (Zero focus loss — inline suggestions!)
                // =========================================================================
                AddTxStep.ENTER_TITLE -> {
                    val focusRequester = remember { FocusRequester() }
                    LaunchedEffect(Unit) {
                        try { focusRequester.requestFocus() } catch (_: Exception) {}
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Enter Title", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                                IconButton(onClick = { openDatePicker() }) {
                                    Icon(Icons.Default.CalendarMonth, contentDescription = "Pick Date")
                                }
                            }

                            OutlinedTextField(
                                value = title,
                                onValueChange = { newVal ->
                                    title = newVal
                                    applyTitleAutoCategory(newVal)
                                },
                                placeholder = { Text("Title (e.g. Tea - Karur, Lunch - Chennai)") },
                                singleLine = true,
                                trailingIcon = {
                                    if (title.isNotEmpty()) {
                                        IconButton(onClick = { title = "" }) {
                                            Icon(Icons.Default.Close, contentDescription = "Clear")
                                        }
                                    } else {
                                        Icon(Icons.Default.Title, contentDescription = null)
                                    }
                                },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                keyboardActions = KeyboardActions(onNext = { step = AddTxStep.ENTER_AMOUNT }),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester)
                            )

                            // Inline Title Suggestions (NEVER steals keyboard focus!)
                            if (filteredTitleSuggestions.isNotEmpty()) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(filteredTitleSuggestions, key = { "ts_${it.title}" }) { sug ->
                                        val catName = categoryById[sug.categoryId]?.name.orEmpty()
                                        AssistChip(
                                            onClick = {
                                                title = sug.title
                                                selectedCategoryId = sug.categoryId
                                                step = AddTxStep.ENTER_AMOUNT
                                            },
                                            label = {
                                                Text(
                                                    if (catName.isNotBlank()) "${sug.title} • $catName" else sug.title,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    fontSize = 12.sp
                                                )
                                            }
                                        )
                                    }
                                }
                            }

                            val selCatLabel = state.categoryDisplayName(selectedCategoryId)
                            Button(
                                onClick = { step = AddTxStep.ENTER_AMOUNT },
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier.fillMaxWidth().height(50.dp)
                            ) {
                                Text("Next • Enter Amount ($selCatLabel)", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // =========================================================================
                // STEP 2: CASHEW-STYLE "ENTER AMOUNT" WITH BUILT-IN CALCULATOR KEYPAD
                // =========================================================================
                AddTxStep.ENTER_AMOUNT -> {
                    val evaluated = remember(amountText) { evaluateCalcExpression(amountText) }
                    val displayAmount = when {
                        amountText.isBlank() -> "₹0"
                        evaluated != null && amountText.any { it in "+-×÷*/" } ->
                            "₹$amountText = ${formatINR(evaluated)}"
                        else -> "₹$amountText"
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Enter Amount", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                                TextButton(onClick = { step = AddTxStep.ENTER_TITLE }) {
                                    Text(title.ifBlank { "Edit Title" }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }

                            Text(
                                displayAmount,
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.End,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                            )

                            // Wallet chips right above keypad (Cashew style)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(state.wallets, key = { "kw_${it.id}" }) { w ->
                                    FilterChip(
                                        selected = fromWalletId == w.id,
                                        onClick = { fromWalletId = w.id },
                                        label = { Text(w.name) }
                                    )
                                }
                            }

                            // 4x4 Calculator Keypad
                            val rows = listOf(
                                listOf("1", "2", "3", "÷"),
                                listOf("4", "5", "6", "×"),
                                listOf("7", "8", "9", "-"),
                                listOf(".", "0", "⌫", "+")
                            )
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    rows.forEach { rowKeys ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            rowKeys.forEach { key ->
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(52.dp)
                                                        .background(
                                                            color = if (key in listOf("÷", "×", "-", "+", "⌫"))
                                                                MaterialTheme.colorScheme.surfaceVariant
                                                            else Color.Transparent,
                                                            shape = RoundedCornerShape(12.dp)
                                                        )
                                                        .clickable {
                                                            when (key) {
                                                                "⌫" -> if (amountText.isNotEmpty()) amountText = amountText.dropLast(1)
                                                                else -> amountText += key
                                                            }
                                                        }
                                                ) {
                                                    Text(
                                                        key,
                                                        fontSize = 20.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            Button(
                                onClick = {
                                    val res = evaluateCalcExpression(amountText)
                                    if (res != null && res > 0) {
                                        amountText = if (res % 1.0 == 0.0) res.toInt().toString()
                                        else String.format(Locale.US, "%.2f", res)
                                    }
                                    step = AddTxStep.FULL_FORM
                                },
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier.fillMaxWidth().height(50.dp)
                            ) {
                                Text("Set Amount", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // =========================================================================
                // STEP 3: CASHEW-STYLE FULL REVIEW & EDIT FORM (Zero focus-stealing menus!)
                // =========================================================================
                AddTxStep.FULL_FORM -> {
                    val amtVal = evaluateCalcExpression(amountText) ?: amountText.toDoubleOrNull() ?: 0.0
                    val selCat = categoryById[selectedCategoryId]
                    val timeFmt = remember { SimpleDateFormat("h : mm a", Locale.US) }

                    // Top Summary Banner (Category icon + tappable Amount)
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.clickable { showCategoryPickerInForm = !showCategoryPickerInForm }
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .background(
                                            Color(selCat?.colorHex ?: 0xFF6366F1L).copy(alpha = 0.2f),
                                            RoundedCornerShape(14.dp)
                                        )
                                ) {
                                    Text(
                                        CategoryEmojiHelper.emojiFor(selCat?.name ?: "Food"),
                                        fontSize = 22.sp
                                    )
                                }
                                Column {
                                    Text(
                                        state.categoryDisplayName(selectedCategoryId),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp
                                    )
                                    Text(
                                        "Tap to change category",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                formatINR(amtVal),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.clickable { step = AddTxStep.ENTER_AMOUNT }
                            )
                        }
                    }

                    // Inline Category Picker (toggled by tapping the category badge above)
                    if (showCategoryPickerInForm && txType != TxType.TRANSFER) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Select Category", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(parentCats, key = { "pc_${it.id}" }) { p ->
                                        val isSelectedParent = selectedCategoryId == p.id || categoryById[selectedCategoryId]?.parentCategoryId == p.id
                                        FilterChip(
                                            selected = isSelectedParent,
                                            onClick = { selectedCategoryId = p.id },
                                            label = { Text("${CategoryEmojiHelper.emojiFor(p.name)} ${p.name}", fontSize = 12.sp) }
                                        )
                                    }
                                }
                                val activeParentId = categoryById[selectedCategoryId]?.parentCategoryId ?: selectedCategoryId
                                val subCats = filteredCats.filter { it.parentCategoryId == activeParentId }
                                if (subCats.isNotEmpty()) {
                                    Text("Subcategory", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(subCats, key = { "sc_${it.id}" }) { sc ->
                                            FilterChip(
                                                selected = selectedCategoryId == sc.id,
                                                onClick = {
                                                    selectedCategoryId = sc.id
                                                    showCategoryPickerInForm = false
                                                },
                                                label = { Text(sc.name, fontSize = 12.sp) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Date & Time Row (Cashew style: Today | 3 : 55)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(onClick = { openDatePicker() }) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(formatShortDate(txDateMillis))
                        }
                        FilledTonalButton(onClick = { openTimePicker() }) {
                            Text(timeFmt.format(Date(txDateMillis)))
                        }
                    }

                    // Default / Upcoming / Subscription Chips (Cashew style)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = isPaid && !isRecurring,
                            onClick = { isPaid = true; isRecurring = false },
                            label = { Text("Default") }
                        )
                        FilterChip(
                            selected = !isPaid,
                            onClick = { isPaid = false; isRecurring = false },
                            label = { Text("Upcoming") }
                        )
                        FilterChip(
                            selected = isRecurring,
                            onClick = { isRecurring = true; isPaid = true },
                            label = { Text("Subscription") }
                        )
                    }

                    // Wallet Chips
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.wallets, key = { "fw_${it.id}" }) { w ->
                            FilterChip(
                                selected = fromWalletId == w.id,
                                onClick = { fromWalletId = w.id },
                                label = { Text(w.name) }
                            )
                        }
                    }

                    if (txType == TxType.TRANSFER) {
                        Text("To Account", style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(state.wallets.filter { it.id != fromWalletId }, key = { "tw_${it.id}" }) { w ->
                                FilterChip(
                                    selected = toWalletId == w.id,
                                    onClick = { toWalletId = w.id },
                                    label = { Text(w.name) }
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
                        label = { Text("Title") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Online Order Template Toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Online Order Template", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("Auto-fills: Platform | Store | City | Items: ...", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = isOnlineOrder, onCheckedChange = { isOnlineOrder = it })
                    }

                    if (isOnlineOrder) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(listOf("Swiggy", "Zomato", "Zepto", "Blinkit", "Instamart")) { p ->
                                FilterChip(selected = orderPlatform == p, onClick = { orderPlatform = p }, label = { Text(p, fontSize = 11.sp) })
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = orderMerchant, onValueChange = { orderMerchant = it }, label = { Text("Restaurant / Store") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = orderLocation, onValueChange = { orderLocation = it }, label = { Text("City / Area") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                        OutlinedTextField(value = orderItems, onValueChange = { orderItems = it }, label = { Text("Items (e.g. Chicken Biryani x1)") }, modifier = Modifier.fillMaxWidth())
                    } else {
                        OutlinedTextField(
                            value = note,
                            onValueChange = { note = it },
                            label = { Text("Notes") },
                            minLines = 2,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // More Options (Split Expense / Recurring Days)
                    TextButton(onClick = { showMoreOptions = !showMoreOptions }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text(if (showMoreOptions) "Hide More Options" else "More Options")
                    }
                    if (showMoreOptions) {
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
                                    label = { Text("Repeat Every (Days)") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // Save Button
                    Button(
                        onClick = { commitTransaction() },
                        enabled = amtVal > 0.0,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) {
                        Text(
                            if (initialTx != null) "Update Transaction" else "Save Transaction",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
