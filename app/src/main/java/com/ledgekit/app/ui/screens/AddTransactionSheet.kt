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
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.BackupAndCsvManager
import com.ledgekit.app.data.CategoryEmojiHelper
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.viewmodel.FinanceUiState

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
    var note by remember(initialTx) { mutableStateOf(initialTx?.note ?: "") }
    var isPaid by remember(initialTx) { mutableStateOf(initialTx?.isPaid ?: true) }
    var splitCount by remember { mutableStateOf("1") }
    var currentParentCategoryInput by remember { mutableStateOf("") }
    var currentSubCategoryInput by remember { mutableStateOf("") }

    // Online Order Pipe Template state (Platform | Store | City | Items: ...)
    var isOnlineOrder by remember { mutableStateOf(false) }
    var orderPlatform by remember { mutableStateOf("Zomato") }
    var orderMerchant by remember { mutableStateOf("") }
    var orderLocation by remember { mutableStateOf("Chennai") }
    var orderItems by remember { mutableStateOf("") }

    var fromWalletId by remember(initialTx) {
        mutableStateOf(initialTx?.walletId ?: state.selectedWalletId ?: state.wallets.firstOrNull()?.id ?: 1L)
    }
    var toWalletId by remember {
        mutableStateOf(state.wallets.firstOrNull { it.id != fromWalletId }?.id ?: fromWalletId)
    }

    val isInc = txType == TxType.INCOME
    val parentCategories = state.categories.filter { it.parentCategoryId == null && it.isIncome == isInc }
    var selectedParentId by remember(txType) { mutableStateOf(parentCategories.firstOrNull()?.id ?: 1L) }
    val subCategories = state.categories.filter { it.parentCategoryId == selectedParentId }
    var selectedCategoryId by remember(selectedParentId, txType) {
        mutableStateOf(subCategories.firstOrNull()?.id ?: selectedParentId)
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

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text("Amount (₹)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = title,
                onValueChange = { newTitle ->
                    title = newTitle
                    if (newTitle.contains("online order", ignoreCase = true)) {
                        isOnlineOrder = true
                    }
                    if (txType != TxType.TRANSFER) {
                        val assoc = state.associatedTitles.firstOrNull {
                            if (it.isExactMatch) it.title.equals(newTitle.trim(), ignoreCase = true)
                            else newTitle.contains(it.title, ignoreCase = true)
                        }
                        val matchedCatId = assoc?.categoryId
                            ?: BackupAndCsvManager.suggestCategoryId(newTitle, state.categories, isInc)
                        if (matchedCatId != null) {
                            val cat = state.categories.firstOrNull { it.id == matchedCatId }
                            if (cat != null) {
                                selectedParentId = cat.parentCategoryId ?: cat.id
                                selectedCategoryId = cat.id
                            }
                        }
                    }
                },
                label = { Text(if (txType == TxType.TRANSFER) "Transfer Note (optional)" else "Title (auto-matches your Cashew history)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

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
                // Typeahead Category & Subcategory Dropdowns (select existing or create typed value)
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

                LaunchedEffect(matchedParent?.id, subInput, availableSubs) {
                    val exactSub = availableSubs.firstOrNull { it.name.equals(subInput.trim(), ignoreCase = true) }
                    if (exactSub != null) {
                        selectedCategoryId = exactSub.id
                        if (exactSub.name.contains("delivery", true) || exactSub.name.contains("quick", true) || exactSub.name.contains("online", true)) {
                            isOnlineOrder = true
                        }
                    } else if (matchedParent != null) {
                        selectedParentId = matchedParent.id
                        selectedCategoryId = matchedParent.id
                    }
                }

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
                Text("Paid / Completed", fontWeight = FontWeight.Medium)
                Switch(checked = isPaid, onCheckedChange = { isPaid = it })
            }

            val amt = amountText.toDoubleOrNull() ?: 0.0
            val people = (splitCount.toIntOrNull() ?: 1).coerceAtLeast(1)
            if (txType == TxType.EXPENSE && people > 1 && amt > 0.0) {
                Text(
                    "Each person's share: ${formatINR(amt / people)} (${people} entries created)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Button(
                onClick = {
                    if (amt > 0.0) {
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
                                isPaid = isPaid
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
                                val perPerson = amt / people
                                (1..people).map { idx ->
                                    TransactionEntity(
                                        walletId = fromWalletId,
                                        categoryId = resolvedCatId,
                                        title = "${title.trim().ifBlank { "Split Expense" }} ($idx/$people)",
                                        note = note.trim(),
                                        amount = perPerson,
                                        type = TxType.EXPENSE,
                                        isPaid = isPaid
                                    )
                                }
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
                                        isPaid = isPaid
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
