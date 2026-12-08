package com.ledgekit.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.BackupAndCsvManager
import com.ledgekit.app.data.CategoryEmojiHelper
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.ui.platform.LocalContext
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.components.formatShortDate
import java.util.Calendar
import com.ledgekit.app.viewmodel.FinanceUiState

private data class TitleSuggestion(
    val title: String,
    val categoryId: Long,
    val count: Int,
    val sampleNote: String
)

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
    var txType by remember(initialTx) { mutableStateOf(initialTx?.type ?: TxType.EXPENSE) }
    var amountText by remember(initialTx) {
        mutableStateOf(initialTx?.amount?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() } ?: "")
    }
    var title by remember(initialTx) { mutableStateOf(initialTx?.title ?: "") }
    var titleDropdownOpen by remember { mutableStateOf(false) }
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
        parsedNoteParts.getOrNull(0)?.takeIf { it.isNotBlank() } ?: run {
            val t = initialTx?.title.orEmpty().lowercase()
            when {
                t.contains("blinkit") -> "Blinkit"
                t.contains("zepto") -> "Zepto"
                t.contains("instamart") -> "Instamart"
                t.contains("swiggy") -> "Swiggy"
                else -> "Zomato"
            }
        }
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

    var fromWalletId by remember(initialTx) {
        mutableStateOf(initialTx?.walletId ?: state.selectedWalletId ?: state.wallets.firstOrNull()?.id ?: 1L)
    }
    var toWalletId by remember(initialTx) {
        mutableStateOf(
            initialTx?.toWalletId?.takeIf { it != fromWalletId }
                ?: state.wallets.firstOrNull { it.id != fromWalletId }?.id
                ?: fromWalletId
        )
    }
    LaunchedEffect(fromWalletId, state.wallets) {
        if (toWalletId == fromWalletId) {
            state.wallets.firstOrNull { it.id != fromWalletId }?.let { toWalletId = it.id }
        }
    }

    val isInc = txType == TxType.INCOME
    val allParents = remember(state.categories, isInc) {
        state.categories.filter { it.parentCategoryId == null && it.isIncome == isInc }
    }
    val initCat = remember(initialTx, state.categories) {
        initialTx?.let { t -> state.categories.firstOrNull { it.id == t.categoryId } }
    }
    val initParent = remember(initCat, allParents) {
        if (initCat?.parentCategoryId != null) {
            allParents.firstOrNull { it.id == initCat.parentCategoryId }
        } else {
            initCat ?: allParents.firstOrNull()
        }
    }
    val initSubName = remember(initCat) {
        if (initCat?.parentCategoryId != null) initCat.name else ""
    }

    var selectedParentId by remember(txType, initialTx) {
        mutableStateOf(initParent?.id ?: allParents.firstOrNull()?.id ?: 1L)
    }
    var selectedCategoryId by remember(selectedParentId, txType, initialTx) {
        mutableStateOf(initialTx?.categoryId ?: selectedParentId)
    }

    var categoryInput by remember(initialTx, txType) { mutableStateOf(initParent?.name ?: "") }
    var categoryDropdownOpen by remember { mutableStateOf(false) }

    val matchedParent = remember(categoryInput, allParents) {
        allParents.firstOrNull { it.name.equals(categoryInput.trim(), ignoreCase = true) }
    }
    val categorySuggestions = remember(categoryInput, allParents) {
        val q = categoryInput.trim()
        if (q.isEmpty()) allParents
        else allParents.filter { it.name.contains(q, ignoreCase = true) }
    }

    val availableSubs = remember(matchedParent, state.categories) {
        if (matchedParent == null) emptyList()
        else state.categories.filter { it.parentCategoryId == matchedParent.id }
    }
    var subInput by remember(initialTx, matchedParent?.id) { mutableStateOf(initSubName) }
    var subDropdownOpen by remember { mutableStateOf(false) }

    val subSuggestions = remember(subInput, availableSubs) {
        val q = subInput.trim()
        if (q.isEmpty()) availableSubs
        else availableSubs.filter { it.name.contains(q, ignoreCase = true) }
    }

    // Build title history suggestions combining Cashew associated_titles + past transactions
    val titleHistory = remember(state.associatedTitles, state.transactions, txType) {
        val map = linkedMapOf<String, TitleSuggestion>()
        for (a in state.associatedTitles) {
            val k = a.title.trim()
            if (k.isNotBlank() && !map.containsKey(k.lowercase())) {
                map[k.lowercase()] = TitleSuggestion(title = k, categoryId = a.categoryId, count = 10, sampleNote = "")
            }
        }
        val txGroups = state.transactions
            .filter { txType == TxType.TRANSFER || (it.type == TxType.INCOME) == isInc }
            .groupBy { it.title.trim().lowercase() }
        for ((_, list) in txGroups) {
            val sample = list.firstOrNull { it.title.isNotBlank() } ?: continue
            val cleanTitle = sample.title.trim()
            val key = cleanTitle.lowercase()
            val existing = map[key]
            if (existing != null) {
                map[key] = existing.copy(
                    count = existing.count + list.size,
                    sampleNote = existing.sampleNote.ifBlank { sample.note }
                )
            } else {
                map[key] = TitleSuggestion(
                    title = cleanTitle,
                    categoryId = sample.categoryId,
                    count = list.size,
                    sampleNote = sample.note
                )
            }
        }
        map.values.sortedByDescending { it.count }.toList()
    }

    val matchingTitles = remember(title, titleHistory) {
        val q = title.trim()
        if (q.isEmpty()) titleHistory.take(8)
        else titleHistory.filter { it.title.contains(q, ignoreCase = true) }.take(8)
    }

    fun applyCategoryById(targetCatId: Long) {
        val cat = state.categories.firstOrNull { it.id == targetCatId } ?: return
        val parent = if (cat.parentCategoryId != null) {
            state.categories.firstOrNull { it.id == cat.parentCategoryId }
        } else cat
        if (parent != null) {
            selectedParentId = parent.id
            categoryInput = parent.name
        }
        if (cat.parentCategoryId != null) {
            subInput = cat.name
            selectedCategoryId = cat.id
            if (cat.name.contains("delivery", true) || cat.name.contains("quick", true) || cat.name.contains("online", true)) {
                isOnlineOrder = true
            }
        } else {
            subInput = ""
            selectedCategoryId = cat.id
        }
    }

    fun buildPipeNote(): String {
        val parts = mutableListOf(orderPlatform.trim())
        if (orderMerchant.isNotBlank()) parts.add(orderMerchant.trim())
        if (orderLocation.isNotBlank()) parts.add(orderLocation.trim())
        if (orderItems.isNotBlank()) parts.add("Items: ${orderItems.trim()}")
        return parts.joinToString(" | ")
    }

    LaunchedEffect(isOnlineOrder, orderPlatform, orderMerchant, orderLocation, orderItems) {
        if (isOnlineOrder) {
            note = buildPipeNote()
            if (title.isBlank() || title.endsWith("Online Order")) {
                val mealHint = when (java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)) {
                    in 5..11 -> "Breakfast"
                    in 12..16 -> "Lunch"
                    in 17..18 -> "Snacks"
                    else -> "Dinner"
                }
                title = "$mealHint - ${orderLocation.ifBlank { "Online" }} Online Order"
            }
        }
    }

    LaunchedEffect(matchedParent?.id, subInput, availableSubs) {
        val exactSub = availableSubs.firstOrNull { it.name.equals(subInput.trim(), ignoreCase = true) }
        if (exactSub != null) {
            selectedCategoryId = exactSub.id
        } else if (matchedParent != null) {
            selectedParentId = matchedParent.id
            selectedCategoryId = matchedParent.id
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                if (initialTx != null) "Edit Transaction" else "Add Transaction",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val types = listOf(
                    TxType.EXPENSE to "Expense",
                    TxType.INCOME to "Income",
                    TxType.TRANSFER to "Transfer",
                    TxType.BORROWED to "Borrowed",
                    TxType.LENT to "Lent"
                )
                items(types) { (key, label) ->
                    FilterChip(selected = txType == key, onClick = { txType = key }, label = { Text(label) })
                }
            }

            val activeCurrencySymbol = state.wallets.firstOrNull { it.id == fromWalletId }?.currencySymbol ?: "₹"
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text("Amount ($activeCurrencySymbol)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Title Typeahead Field — loads matching existing titles & prefills Category + Subcategory on selection
            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { newTitle ->
                        title = newTitle
                        titleDropdownOpen = true
                        if (newTitle.contains("online order", ignoreCase = true)) {
                            isOnlineOrder = true
                        }
                        if (txType != TxType.TRANSFER) {
                            val exact = titleHistory.firstOrNull { it.title.equals(newTitle.trim(), ignoreCase = true) }
                            val fallbackCatId = exact?.categoryId
                                ?: BackupAndCsvManager.suggestCategoryId(newTitle, state.categories, isInc)
                            if (fallbackCatId != null) {
                                applyCategoryById(fallbackCatId)
                            }
                        }
                    },
                    label = {
                        Text(
                            if (txType == TxType.TRANSFER) "Transfer Note (optional)"
                            else "Title (type to search & prefill category)"
                        )
                    },
                    singleLine = true,
                    trailingIcon = {
                        if (matchingTitles.isNotEmpty()) {
                            IconButton(onClick = { titleDropdownOpen = !titleDropdownOpen }) {
                                Icon(
                                    if (titleDropdownOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = "Saved titles"
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                DropdownMenu(
                    expanded = titleDropdownOpen && matchingTitles.isNotEmpty(),
                    onDismissRequest = { titleDropdownOpen = false },
                    modifier = Modifier.fillMaxWidth(0.88f)
                ) {
                    matchingTitles.forEach { sug ->
                        val cat = state.categories.firstOrNull { it.id == sug.categoryId }
                        val parent = cat?.parentCategoryId?.let { pid -> state.categories.firstOrNull { it.id == pid } }
                        val em = CategoryEmojiHelper.emojiFor(cat?.name ?: sug.title, parent?.name, cat?.isIncome == true)
                        val catSummary = if (parent != null) "${parent.name} › ${cat.name}" else (cat?.name ?: "Other")
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(sug.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("$em $catSummary (${sug.count}×)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            },
                            onClick = {
                                title = sug.title
                                applyCategoryById(sug.categoryId)
                                titleDropdownOpen = false
                            }
                        )
                    }
                }
            }

            if (txType == TxType.EXPENSE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Online Order Template", fontWeight = FontWeight.SemiBold)
                        Text("Auto-fills: Platform | Store | City | Items: ...", style = MaterialTheme.typography.labelSmall)
                    }
                    Switch(checked = isOnlineOrder, onCheckedChange = { isOnlineOrder = it })
                }

                if (isOnlineOrder) {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Platform", style = MaterialTheme.typography.labelSmall)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("Zomato", "Swiggy", "Zepto", "Blinkit", "Instamart", "Flipkart Min", "Amazon Now").forEach { p ->
                                    item {
                                        FilterChip(selected = orderPlatform == p, onClick = { orderPlatform = p }, label = { Text(p) })
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = orderMerchant,
                                onValueChange = { orderMerchant = it },
                                label = { Text("Restaurant / Store (e.g. Mani's Dum Biryani)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                listOf("Chennai", "Karur").forEach { city ->
                                    FilterChip(selected = orderLocation == city, onClick = { orderLocation = city }, label = { Text(city) })
                                }
                                OutlinedTextField(
                                    value = orderLocation,
                                    onValueChange = { orderLocation = it },
                                    label = { Text("Location") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            OutlinedTextField(
                                value = orderItems,
                                onValueChange = { orderItems = it },
                                label = { Text("Items (e.g. Chicken Biryani x1, Chicken 65 x1)") },
                                modifier = Modifier.fillMaxWidth()
                            )

                            Text(
                                "Preview: ${buildPipeNote()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            Text(if (txType == TxType.TRANSFER) "From Wallet" else "Wallet", style = MaterialTheme.typography.labelMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.wallets) { w ->
                    FilterChip(selected = fromWalletId == w.id, onClick = { fromWalletId = w.id }, label = { Text(w.name) })
                }
            }

            if (txType == TxType.TRANSFER) {
                Text("To Wallet", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.wallets.filter { it.id != fromWalletId }) { w ->
                        FilterChip(selected = toWalletId == w.id, onClick = { toWalletId = w.id }, label = { Text(w.name) })
                    }
                }
            } else {
                // Typeahead Category Dropdown (select existing or create typed value)
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = categoryInput,
                        onValueChange = {
                            categoryInput = it
                            categoryDropdownOpen = true
                        },
                        label = { Text("Category (type or select)") },
                        singleLine = true,
                        leadingIcon = {
                            val em = CategoryEmojiHelper.emojiFor(categoryInput.ifBlank { "other" }, null, isInc)
                            Text(em, style = MaterialTheme.typography.titleMedium)
                        },
                        trailingIcon = {
                            IconButton(onClick = { categoryDropdownOpen = !categoryDropdownOpen }) {
                                Icon(
                                    if (categoryDropdownOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = "Select category"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    DropdownMenu(
                        expanded = categoryDropdownOpen && (categorySuggestions.isNotEmpty() || categoryInput.isNotBlank()),
                        onDismissRequest = { categoryDropdownOpen = false },
                        modifier = Modifier.fillMaxWidth(0.88f)
                    ) {
                        categorySuggestions.take(8).forEach { cat ->
                            val em = CategoryEmojiHelper.emojiFor(cat.name, null, cat.isIncome)
                            DropdownMenuItem(
                                text = { Text("$em  ${cat.name}") },
                                onClick = {
                                    categoryInput = cat.name
                                    selectedParentId = cat.id
                                    selectedCategoryId = cat.id
                                    subInput = ""
                                    categoryDropdownOpen = false
                                }
                            )
                        }
                        if (categoryInput.isNotBlank() && matchedParent == null) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "➕ Use new category \"${categoryInput.trim()}\"",
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                },
                                onClick = { categoryDropdownOpen = false }
                            )
                        }
                    }
                }

                // Typeahead Subcategory Dropdown (select existing or create typed value)
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = subInput,
                        onValueChange = {
                            subInput = it
                            subDropdownOpen = true
                        },
                        label = { Text("Subcategory (select or type new)") },
                        singleLine = true,
                        leadingIcon = {
                            val em = CategoryEmojiHelper.emojiFor(subInput.ifBlank { "sub" }, matchedParent?.name, isInc)
                            Text(if (subInput.isBlank()) "↳" else em, style = MaterialTheme.typography.titleMedium)
                        },
                        trailingIcon = {
                            IconButton(onClick = { subDropdownOpen = !subDropdownOpen }) {
                                Icon(
                                    if (subDropdownOpen) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                    contentDescription = "Select subcategory"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    DropdownMenu(
                        expanded = subDropdownOpen && (subSuggestions.isNotEmpty() || subInput.isNotBlank()),
                        onDismissRequest = { subDropdownOpen = false },
                        modifier = Modifier.fillMaxWidth(0.88f)
                    ) {
                        subSuggestions.take(8).forEach { sub ->
                            val em = CategoryEmojiHelper.emojiFor(sub.name, matchedParent?.name, sub.isIncome)
                            DropdownMenuItem(
                                text = { Text("$em  ${sub.name}") },
                                onClick = {
                                    subInput = sub.name
                                    selectedCategoryId = sub.id
                                    if (sub.name.contains("delivery", true) || sub.name.contains("quick", true) || sub.name.contains("online", true)) {
                                        isOnlineOrder = true
                                    }
                                    subDropdownOpen = false
                                }
                            )
                        }
                        val subExists = availableSubs.any { it.name.equals(subInput.trim(), ignoreCase = true) }
                        if (subInput.isNotBlank() && !subExists) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "➕ Create subcategory \"${subInput.trim()}\"",
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                },
                                onClick = { subDropdownOpen = false }
                            )
                        }
                    }
                }

                SideEffect {
                    currentParentCategoryInput = categoryInput
                    currentSubCategoryInput = subInput
                }
            }

            if (txType == TxType.EXPENSE) {
                OutlinedTextField(
                    value = splitCount,
                    onValueChange = { splitCount = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Split among people (1 = no split)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Note (Pipe template auto-populates here)") },
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Date & Time", fontWeight = FontWeight.Medium)
                OutlinedButton(onClick = {
                    val cal = Calendar.getInstance().apply { timeInMillis = txDateMillis }
                    DatePickerDialog(
                        context,
                        { _, y, m, d ->
                            val updatedCal = Calendar.getInstance().apply {
                                timeInMillis = txDateMillis
                                set(Calendar.YEAR, y)
                                set(Calendar.MONTH, m)
                                set(Calendar.DAY_OF_MONTH, d)
                            }
                            txDateMillis = updatedCal.timeInMillis
                            TimePickerDialog(
                                context,
                                { _, hr, min ->
                                    updatedCal.set(Calendar.HOUR_OF_DAY, hr)
                                    updatedCal.set(Calendar.MINUTE, min)
                                    txDateMillis = updatedCal.timeInMillis
                                },
                                updatedCal.get(Calendar.HOUR_OF_DAY),
                                updatedCal.get(Calendar.MINUTE),
                                false
                            ).show()
                        },
                        cal.get(Calendar.YEAR),
                        cal.get(Calendar.MONTH),
                        cal.get(Calendar.DAY_OF_MONTH)
                    ).show()
                }) {
                    Text(formatShortDate(txDateMillis))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Paid / Completed", fontWeight = FontWeight.Medium)
                Switch(checked = isPaid, onCheckedChange = { isPaid = it })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Recurring Transaction", fontWeight = FontWeight.Medium)
                    if (isRecurring) {
                        Text("Repeats every ${(recurringDaysText.toIntOrNull() ?: 30).coerceAtLeast(1)} days", style = MaterialTheme.typography.labelSmall)
                    }
                }
                Switch(checked = isRecurring, onCheckedChange = { isRecurring = it })
            }
            if (isRecurring) {
                OutlinedTextField(
                    value = recurringDaysText,
                    onValueChange = { recurringDaysText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Repeat interval (days, e.g. 30)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            val amt = amountText.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0
            val people = (splitCount.toIntOrNull() ?: 1).coerceAtLeast(1)
            if (txType == TxType.EXPENSE && people > 1 && amt > 0.0) {
                Text(
                    "Your 1/$people share: ${formatINR(amt / people)} (1 entry created)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            val transferInvalid = txType == TxType.TRANSFER && (state.wallets.size < 2 || fromWalletId == toWalletId)
            if (transferInvalid) {
                Text(
                    "Select two different wallets for a transfer.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                enabled = amt > 0.0 && !transferInvalid,
                onClick = {
                    val recDays = (recurringDaysText.toIntOrNull() ?: 30).coerceAtLeast(1)
                    if (amt > 0.0 && !transferInvalid) {
                        if (initialTx != null) {
                            val updated = initialTx.copy(
                                walletId = fromWalletId,
                                toWalletId = if (txType == TxType.TRANSFER) toWalletId else null,
                                categoryId = selectedCategoryId,
                                title = title.trim().ifBlank {
                                    if (txType == TxType.TRANSFER) "Wallet Transfer"
                                    else currentParentCategoryInput.trim().ifBlank {
                                        state.categories.firstOrNull { it.id == selectedCategoryId }?.name ?: "Transaction"
                                    }
                                },
                                note = note.trim(),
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
                            return@Button
                        }

                        val buildTxBatch: (Long) -> List<TransactionEntity> = { resolvedCatId ->
                            if (txType == TxType.EXPENSE && people > 1) {
                                val myShare = amt / people
                                val baseTitle = title.trim().ifBlank { "Split Expense" }
                                val splitNote = if (note.isBlank()) {
                                    "Split $people ways (Total: ${formatINR(amt)})"
                                } else {
                                    "${note.trim()} | Split $people ways (Total: ${formatINR(amt)})"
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
                                        note = note.trim(),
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
                },
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Text(if (initialTx != null) "Update Transaction" else "Save Transaction")
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
