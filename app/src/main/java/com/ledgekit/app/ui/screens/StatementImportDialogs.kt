package com.ledgekit.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.AssociatedTitleEntity
import com.ledgekit.app.data.CategoryEmojiHelper
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.ReviewableStatementItem
import com.ledgekit.app.data.StatementImportReconciler
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.theme.LedgeKitDesign

@Composable
internal fun PasteStatementTextDialog(
    onDismiss: () -> Unit,
    onParse: (String) -> Unit
) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Paste Statement Text", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Paste copied rows from any UPI app, bank statement, CSV, or SMS alert.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Statement text") },
                    minLines = 5,
                    maxLines = 10,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = text.isNotBlank(),
                onClick = { onParse(text) }
            ) {
                Text("Parse")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun PdfPasswordPromptDialog(
    fileName: String,
    wrongPassword: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit
) {
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Password-Protected PDF", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Enter the password to unlock \"$fileName\" locally on your device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (wrongPassword) {
                    Text(
                        "Incorrect password. Please try again.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("PDF Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = password.isNotEmpty(),
                onClick = { onSubmit(password) }
            ) {
                Text("Unlock")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun EditStatementItemDialog(
    item: ReviewableStatementItem,
    wallets: List<WalletEntity>,
    categories: List<CategoryEntity>,
    existingTransactions: List<TransactionEntity> = emptyList(),
    associatedTitles: List<AssociatedTitleEntity> = emptyList(),
    sameUpiPeerCount: Int = 0,
    onDismiss: () -> Unit,
    onSave: (ReviewableStatementItem, Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember(item) { mutableStateOf(item.editedTitle) }
    var selectedType by remember(item) { mutableStateOf(item.selectedType) }
    var selectedWalletId by remember(item) { mutableStateOf(item.selectedWalletId) }
    var selectedToWalletId by remember(item) { mutableStateOf(item.selectedToWalletId) }
    var selectedCategoryId by remember(item) { mutableStateOf(item.selectedCategoryId) }
    var categorySearch by remember(item) { mutableStateOf("") }
    var applyToSameUpiId by remember(item) { mutableStateOf(true) }
    var autoMatchedFromTitle by remember(item) { mutableStateOf(false) }

    val walletMap = remember(wallets) { wallets.associateBy { it.id } }
    val categoryById = remember(categories) { categories.associateBy { it.id } }
    val matchingCategories = remember(categories, selectedType) {
        val isInc = selectedType == TxType.INCOME
        categories.filter { it.isIncome == isInc }.ifEmpty { categories }
    }
    val parentCategories = remember(matchingCategories) {
        matchingCategories.filter { it.parentCategoryId == null }
            .ifEmpty { matchingCategories }
    }
    val searchQ = categorySearch.trim()
    val filteredParents = remember(parentCategories, matchingCategories, searchQ) {
        if (searchQ.isBlank()) {
            parentCategories
        } else {
            parentCategories.filter { parent ->
                Money.relaxedSearchMatches(searchQ, parent.name) ||
                    matchingCategories.any { child ->
                        child.parentCategoryId == parent.id &&
                            Money.relaxedSearchMatches(searchQ, parent.name, child.name)
                    }
            }
        }
    }
    val matchingSubcategories = remember(matchingCategories, categoryById, searchQ) {
        if (searchQ.isBlank()) {
            emptyList()
        } else {
            matchingCategories.filter { sub ->
                val pName = sub.parentCategoryId?.let { categoryById[it]?.name }.orEmpty()
                sub.parentCategoryId != null && Money.relaxedSearchMatches(searchQ, pName, sub.name)
            }
        }
    }
    val activeParentId = categoryById[selectedCategoryId]?.parentCategoryId ?: selectedCategoryId
    val activeParentName = categoryById[activeParentId]?.name.orEmpty()
    val subCategoriesForParent = remember(matchingCategories, activeParentId) {
        matchingCategories.filter { it.parentCategoryId == activeParentId }
    }
    val allTitleSuggestions = remember(existingTransactions, associatedTitles, categories, selectedType) {
        StatementImportReconciler.buildTitleSuggestions(
            isIncome = selectedType == TxType.INCOME,
            categories = categories,
            associatedTitles = associatedTitles,
            existingTransactions = existingTransactions
        )
    }
    val filteredTitleSuggestions = remember(title, allTitleSuggestions, categoryById) {
        val q = title.trim()
        if (q.isBlank()) {
            allTitleSuggestions.take(6)
        } else {
            allTitleSuggestions
                .filter { sug ->
                    !sug.title.equals(q, ignoreCase = true) &&
                        Money.relaxedSearchMatches(
                            q,
                            sug.title,
                            StatementImportReconciler.formatCategoryDisplayName(sug.categoryId, categoryById)
                        )
                }
                .take(6)
        }
    }

    val targetAmountColor = when (selectedType) {
        TxType.INCOME -> LedgeKitDesign.colors.textSuccess
        TxType.TRANSFER -> LedgeKitDesign.colors.textInfo
        else -> LedgeKitDesign.colors.textError
    }
    val animatedAmountColor by animateColorAsState(
        targetValue = targetAmountColor,
        animationSpec = tween(durationMillis = 220),
        label = "editAmountColor"
    )
    val amountPrefix = when (selectedType) {
        TxType.INCOME -> "+"
        TxType.TRANSFER -> "⇄ "
        else -> "-"
    }
    val currencySymbol = walletMap[selectedWalletId]?.currencySymbol ?: "₹"

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
        ) {
            // Hero Header with Transaction Amount & Date
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Edit Transaction",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = DateTimeFormatters.formatDateWithYear(item.entry.dateMillis),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = animatedAmountColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, animatedAmountColor.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = "$amountPrefix${Money.format(Money.fromPaise(item.entry.amountPaise), currencySymbol)}",
                        color = animatedAmountColor,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Scrollable Form Body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 470.dp)
                    .verticalScroll(rememberScrollState())
                    .animateContentSize(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Title / Merchant Input (auto-loads matching category & subcategory)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { newTitle ->
                            title = newTitle
                            val matchedCatId = StatementImportReconciler.suggestCategoryIdForTitle(
                                title = newTitle,
                                isIncome = selectedType == TxType.INCOME,
                                categories = categories,
                                associatedTitles = associatedTitles,
                                existingTransactions = existingTransactions
                            )
                            if (matchedCatId != null && matchedCatId != selectedCategoryId) {
                                selectedCategoryId = matchedCatId
                                autoMatchedFromTitle = true
                            }
                        },
                        label = { Text("Title / Merchant") },
                        singleLine = true,
                        trailingIcon = {
                            if (title.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        title = ""
                                        autoMatchedFromTitle = false
                                    },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Clear title",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    AnimatedVisibility(
                        visible = filteredTitleSuggestions.isNotEmpty(),
                        enter = expandVertically(tween(180)) + fadeIn(tween(180)),
                        exit = shrinkVertically(tween(140)) + fadeOut(tween(140))
                    ) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            filteredTitleSuggestions.forEach { sug ->
                                val catLabel = StatementImportReconciler.formatCategoryDisplayName(
                                    sug.categoryId,
                                    categoryById
                                )
                                FilterChip(
                                    selected = title.trim().equals(sug.title, ignoreCase = true),
                                    onClick = {
                                        title = sug.title
                                        selectedCategoryId = sug.categoryId
                                        autoMatchedFromTitle = true
                                    },
                                    label = {
                                        Text(
                                            text = "${sug.title} • $catLabel",
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                // Segmented Type Selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Transaction Type",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(
                                Triple(TxType.EXPENSE, "Expense", LedgeKitDesign.colors.textError),
                                Triple(TxType.INCOME, "Income", LedgeKitDesign.colors.textSuccess),
                                Triple(TxType.TRANSFER, "Transfer", LedgeKitDesign.colors.textInfo)
                            ).forEach { (typeKey, label, accent) ->
                                val isSel = selectedType == typeKey
                                val chipBg by animateColorAsState(
                                    targetValue = if (isSel) MaterialTheme.colorScheme.surface else Color.Transparent,
                                    animationSpec = tween(180),
                                    label = "typeBg_$typeKey"
                                )
                                val chipText by animateColorAsState(
                                    targetValue = if (isSel) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    animationSpec = tween(180),
                                    label = "typeTxt_$typeKey"
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(chipBg)
                                        .clickable {
                                            selectedType = typeKey
                                            val pool = categories.filter { it.isIncome == (typeKey == TxType.INCOME) }
                                            if (pool.isNotEmpty() && pool.none { it.id == selectedCategoryId }) {
                                                selectedCategoryId = pool.firstOrNull { it.parentCategoryId == null }?.id
                                                    ?: pool.first().id
                                            }
                                        }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 13.sp,
                                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium,
                                        color = chipText
                                    )
                                }
                            }
                        }
                    }
                }

                // Account Selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (selectedType == TxType.TRANSFER) "From Account" else "Account",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        wallets.forEach { w ->
                            FilterChip(
                                selected = selectedWalletId == w.id,
                                onClick = { selectedWalletId = w.id },
                                leadingIcon = if (selectedWalletId == w.id) {
                                    { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(15.dp)) }
                                } else {
                                    null
                                },
                                label = { Text(w.name, fontSize = 12.sp) }
                            )
                        }
                    }
                }

                // Animated To Account Selector for Transfers
                AnimatedVisibility(
                    visible = selectedType == TxType.TRANSFER && wallets.size > 1,
                    enter = expandVertically(tween(200)) + fadeIn(tween(200)),
                    exit = shrinkVertically(tween(160)) + fadeOut(tween(160))
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "To Account",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            wallets.filter { it.id != selectedWalletId }.forEach { w ->
                                FilterChip(
                                    selected = selectedToWalletId == w.id,
                                    onClick = { selectedToWalletId = w.id },
                                    leadingIcon = if (selectedToWalletId == w.id) {
                                        { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(15.dp)) }
                                    } else {
                                        null
                                    },
                                    label = { Text(w.name, fontSize = 12.sp) }
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                // Category & Subcategory Search Picker
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Category",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (autoMatchedFromTitle) {
                                Text(
                                    text = "Loaded from title",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 10.sp
                                )
                            }
                        }
                        AnimatedContent(
                            targetState = StatementImportReconciler.formatCategoryDisplayName(
                                selectedCategoryId,
                                categoryById
                            ),
                            transitionSpec = {
                                fadeIn(tween(180)) togetherWith fadeOut(tween(120))
                            },
                            label = "selectedCatBadge"
                        ) { displayLabel ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            ) {
                                Text(
                                    text = displayLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = categorySearch,
                        onValueChange = { categorySearch = it },
                        placeholder = { Text("Search category or subcategory…", fontSize = 13.sp) },
                        singleLine = true,
                        leadingIcon = {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        trailingIcon = {
                            if (categorySearch.isNotEmpty()) {
                                IconButton(
                                    onClick = { categorySearch = "" },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = "Clear search",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Direct Subcategory Search Hits
                    AnimatedVisibility(
                        visible = searchQ.isNotBlank() && matchingSubcategories.isNotEmpty(),
                        enter = expandVertically(tween(180)) + fadeIn(tween(180)),
                        exit = shrinkVertically(tween(140)) + fadeOut(tween(140))
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Matching Subcategories",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                matchingSubcategories.forEach { sub ->
                                    val pName = sub.parentCategoryId?.let { categoryById[it]?.name }.orEmpty()
                                    val chipLabel = if (pName.isNotBlank()) {
                                        "${CategoryEmojiHelper.emojiFor(sub)} $pName › ${sub.name}"
                                    } else {
                                        "${CategoryEmojiHelper.emojiFor(sub)} ${sub.name}"
                                    }
                                    FilterChip(
                                        selected = selectedCategoryId == sub.id,
                                        onClick = { selectedCategoryId = sub.id; autoMatchedFromTitle = false },
                                        label = { Text(chipLabel, fontSize = 12.sp) }
                                    )
                                }
                            }
                        }
                    }

                    // Parent Categories
                    if (filteredParents.isEmpty() && matchingSubcategories.isEmpty()) {
                        Text(
                            text = "No categories matching \"$searchQ\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (filteredParents.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            filteredParents.forEach { parent ->
                                val isSelectedParent = selectedCategoryId == parent.id ||
                                    categoryById[selectedCategoryId]?.parentCategoryId == parent.id
                                FilterChip(
                                    selected = isSelectedParent,
                                    onClick = { selectedCategoryId = parent.id; autoMatchedFromTitle = false },
                                    label = {
                                        Text(
                                            "${CategoryEmojiHelper.emojiFor(parent)} ${parent.name}",
                                            fontSize = 12.sp,
                                            fontWeight = if (isSelectedParent) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                )
                            }
                        }
                    }

                    // Animated Subcategory Drawer right after selecting a Parent Category
                    AnimatedVisibility(
                        visible = subCategoriesForParent.isNotEmpty(),
                        enter = expandVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            )
                        ) + fadeIn(tween(200)),
                        exit = shrinkVertically(tween(160)) + fadeOut(tween(140))
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(
                                0.8.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (activeParentName.isNotBlank()) {
                                        "Subcategory of $activeParentName"
                                    } else {
                                        "Select Subcategory"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    FilterChip(
                                        selected = selectedCategoryId == activeParentId,
                                        onClick = { selectedCategoryId = activeParentId; autoMatchedFromTitle = false },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                                        ),
                                        label = { Text("General ($activeParentName)", fontSize = 12.sp) }
                                    )
                                    subCategoriesForParent.forEach { sub ->
                                        FilterChip(
                                            selected = selectedCategoryId == sub.id,
                                            onClick = { selectedCategoryId = sub.id; autoMatchedFromTitle = false },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                                            ),
                                            label = {
                                                Text(
                                                    "${CategoryEmojiHelper.emojiFor(sub)} ${sub.name}",
                                                    fontSize = 12.sp
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // UPI ID Auto-Tag & Remember Banner
                if (!item.upiId.isNullOrBlank()) {
                    val bannerBorder by animateColorAsState(
                        targetValue = if (applyToSameUpiId) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        },
                        animationSpec = tween(180),
                        label = "upiBannerBorder"
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (applyToSameUpiId) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.30f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        },
                        border = BorderStroke(1.dp, bannerBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { applyToSameUpiId = !applyToSameUpiId }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Checkbox(
                                checked = applyToSameUpiId,
                                onCheckedChange = { applyToSameUpiId = it },
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (sameUpiPeerCount > 0) {
                                            "Auto-tag $sameUpiPeerCount other transaction(s) with same UPI ID"
                                        } else {
                                            "Remember category for this UPI ID"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "UPI: ${item.upiId} • Still editable individually anytime",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
            }

            // Pinned Footer Actions
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 10.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Text("Cancel", fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = {
                        onSave(
                            item.copy(
                                editedTitle = title.trim().ifBlank { item.entry.title },
                                selectedType = selectedType,
                                selectedWalletId = selectedWalletId,
                                selectedToWalletId = if (selectedType == TxType.TRANSFER) selectedToWalletId else null,
                                selectedCategoryId = selectedCategoryId,
                                isSelected = true
                            ),
                            applyToSameUpiId
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save Changes", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
