package com.ledgekit.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.BackupAndCsvManager
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.viewmodel.FinanceUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTransactionSheet(
    state: FinanceUiState,
    initialTx: TransactionEntity? = null,
    onDismiss: () -> Unit,
    onSaveBatch: (List<TransactionEntity>) -> Unit,
    onUpdateTx: (TransactionEntity) -> Unit = {}
) {
    var txType by remember(initialTx) { mutableStateOf(initialTx?.type ?: TxType.EXPENSE) }
    var amountText by remember(initialTx) {
        mutableStateOf(initialTx?.amount?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() } ?: "")
    }
    var title by remember(initialTx) { mutableStateOf(initialTx?.title ?: "") }
    var note by remember(initialTx) { mutableStateOf(initialTx?.note ?: "") }
    var isPaid by remember(initialTx) { mutableStateOf(initialTx?.isPaid ?: true) }
    var splitCount by remember { mutableStateOf("1") }

    // Online Order Pipe Template state
    var isOnlineOrder by remember { mutableStateOf(false) }
    var orderPlatform by remember { mutableStateOf("Zomato") }
    var orderMerchant by remember { mutableStateOf("") }
    var orderLocation by remember { mutableStateOf("Chennai") }
    var orderItems by remember { mutableStateOf("") }

    var fromWalletId by remember(initialTx) { mutableStateOf(initialTx?.walletId ?: state.selectedWalletId ?: state.wallets.firstOrNull()?.id ?: 1L) }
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
            Text(if (initialTx != null) "Edit Transaction" else "Add Transaction", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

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
                Text("Category", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(parentCategories) { p ->
                        FilterChip(selected = selectedParentId == p.id, onClick = { selectedParentId = p.id }, label = { Text(p.name) })
                    }
                }

                if (subCategories.isNotEmpty()) {
                    Text("Subcategory", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(subCategories) { s ->
                            FilterChip(
                                selected = selectedCategoryId == s.id,
                                onClick = {
                                    selectedCategoryId = s.id
                                    if (s.name.contains("delivery", true) || s.name.contains("quick", true) || s.name.contains("online", true)) {
                                        isOnlineOrder = true
                                    }
                                },
                                label = { Text(s.name) }
                            )
                        }
                    }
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

            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("Paid / Completed", modifier = Modifier.padding(top = 12.dp))
                Switch(checked = isPaid, onCheckedChange = { isPaid = it })
            }

            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (amt > 0) {
                        val now = System.currentTimeMillis()
                        val batch = mutableListOf<TransactionEntity>()
                        val people = (splitCount.toIntOrNull() ?: 1).coerceAtLeast(1)

                        if (initialTx != null) {
                            onUpdateTx(
                                initialTx.copy(
                                    walletId = fromWalletId,
                                    toWalletId = if (txType == TxType.TRANSFER) toWalletId else null,
                                    categoryId = selectedCategoryId,
                                    title = title.trim().ifBlank {
                                        if (txType == TxType.TRANSFER) "Wallet Transfer"
                                        else state.categories.firstOrNull { it.id == selectedCategoryId }?.name ?: "Transaction"
                                    },
                                    note = note.trim(),
                                    amount = amt,
                                    type = txType,
                                    isPaid = isPaid
                                )
                            )
                            onDismiss()
                            return@Button
                        }

                        if (txType == TxType.EXPENSE && people > 1) {
                            val myShare = amt / people
                            val lentShare = amt - myShare
                            val baseTitle = title.trim().ifBlank { "Shared Expense" }
                            batch.add(
                                TransactionEntity(
                                    walletId = fromWalletId, categoryId = selectedCategoryId,
                                    title = "$baseTitle (My 1/$people share)", note = note.trim(),
                                    amount = myShare, type = TxType.EXPENSE, dateMillis = now, isPaid = isPaid
                                )
                            )
                            batch.add(
                                TransactionEntity(
                                    walletId = fromWalletId, categoryId = selectedCategoryId,
                                    title = "$baseTitle (Owed by ${people - 1} friends)", note = note.trim(),
                                    amount = lentShare, type = TxType.LENT, dateMillis = now, isPaid = false
                                )
                            )
                        } else {
                            batch.add(
                                TransactionEntity(
                                    walletId = fromWalletId,
                                    toWalletId = if (txType == TxType.TRANSFER) toWalletId else null,
                                    categoryId = selectedCategoryId,
                                    title = title.trim().ifBlank {
                                        if (txType == TxType.TRANSFER) "Wallet Transfer"
                                        else state.categories.firstOrNull { it.id == selectedCategoryId }?.name ?: "Transaction"
                                    },
                                    note = note.trim(),
                                    amount = amt,
                                    type = txType,
                                    dateMillis = now,
                                    isPaid = isPaid
                                )
                            )
                        }
                        onSaveBatch(batch)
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
