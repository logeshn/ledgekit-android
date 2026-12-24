package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.components.ledgeKitOutlinedTextFieldColors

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
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import com.ledgekit.app.ui.components.LedgeKitModalDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.ledgekit.app.data.TransactionTagEngine
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.components.CategoryIconBadge
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.ui.components.ledgeKitOutlinedButtonColors
import com.ledgekit.app.ui.components.ledgeKitPrimaryButtonColors
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape

@Composable
internal fun PasteStatementTextDialog(
    onDismiss: () -> Unit,
    onParse: (String) -> Unit
) {
    var text by remember { mutableStateOf("") }
    LedgeKitModalDialog(
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        onDismissRequest = onDismiss,
        title = { Text("Paste Statement Text", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Paste copied rows from any UPI app, bank statement, CSV, or SMS alert.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LedgeKitDesign.colors.textSecondary
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Statement text") },
                    minLines = 5,
                    maxLines = 10,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = ledgeKitOutlinedTextFieldColors()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = text.isNotBlank(),
                onClick = { onParse(text) },
                colors = ledgeKitPrimaryButtonColors(),
                shape = LedgeKitButtonShape
            ) {
                Text("Parse")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("Cancel") }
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
    LedgeKitModalDialog(
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        onDismissRequest = onDismiss,
        title = { Text("Password-Protected PDF", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Enter the password to unlock \"$fileName\" locally on your device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LedgeKitDesign.colors.textSecondary
                )
                if (wrongPassword) {
                    Text(
                        "Incorrect password. Please try again.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LedgeKitDesign.colors.actionError
                    )
                }
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("PDF Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = ledgeKitOutlinedTextFieldColors()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = password.isNotEmpty(),
                onClick = { onSubmit(password) },
                colors = ledgeKitPrimaryButtonColors(),
                shape = LedgeKitButtonShape
            ) {
                Text("Unlock")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("Cancel") }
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
    onSplitRequest: (() -> Unit)? = null,
    onSave: (ReviewableStatementItem, Boolean) -> Unit
) {
    val cs = LedgeKitDesign.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember(item) { mutableStateOf(item.editedTitle) }
    var note by remember(item) { mutableStateOf(item.editedNote.take(MAX_STATEMENT_NOTE_LENGTH)) }
    var selectedType by remember(item) { mutableStateOf(item.selectedType) }
    var selectedWalletId by remember(item) { mutableStateOf(item.selectedWalletId) }
    var selectedToWalletId by remember(item) { mutableStateOf(item.selectedToWalletId) }
    var selectedCategoryId by remember(item) { mutableStateOf(item.selectedCategoryId) }
    var categoryPickerOpen by remember(item) { mutableStateOf(false) }
    var categorySearch by remember(item) { mutableStateOf("") }
    var applyToSameUpiId by remember(item) { mutableStateOf(true) }
    var autoMatchedFromTitle by remember(item) { mutableStateOf(false) }

    val walletMap = remember(wallets) { wallets.associateBy { it.id } }
    val categoryById = remember(categories) { categories.associateBy { it.id } }
    val provenanceText = remember(item) { StatementImportReconciler.buildStatementProvenanceLine(item) }
    val existingTagNames = remember(existingTransactions) { TransactionTagEngine.allTags(existingTransactions).map { it.first } }

    val matchingCategories = remember(categories, selectedType) {
        val isInc = selectedType == TxType.INCOME
        categories.filter { it.isIncome == isInc }.ifEmpty { categories }
    }
    val parentCategories = remember(matchingCategories) {
        matchingCategories.filter { it.parentCategoryId == null }.ifEmpty { matchingCategories }
    }
    val searchQ = categorySearch.trim()
    val searchResults = remember(matchingCategories, categoryById, searchQ) {
        if (searchQ.isBlank()) {
            emptyList()
        } else {
            matchingCategories.filter { cat ->
                val pName = cat.parentCategoryId?.let { categoryById[it]?.name }.orEmpty()
                Money.relaxedSearchMatches(searchQ, pName, cat.name)
            }.take(8)
        }
    }

    val selectedCategory = categoryById[selectedCategoryId]
    val activeParentId = selectedCategory?.parentCategoryId ?: selectedCategoryId
    val activeParent = categoryById[activeParentId]
    val activeParentName = activeParent?.name.orEmpty()
    val activeSubLabel = when {
        selectedCategory?.parentCategoryId != null -> selectedCategory.name
        activeParentName.isNotBlank() -> "General ($activeParentName)"
        else -> "General"
    }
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
        TxType.INCOME -> cs.textSuccess
        TxType.TRANSFER -> cs.textInfo
        else -> cs.textError
    }
    val targetAmountBg = when (selectedType) {
        TxType.INCOME -> cs.surfaceSuccessSubtle
        TxType.TRANSFER -> cs.actionPrimary.copy(alpha = 0.14f)
        else -> cs.surfaceErrorSubtle
    }
    val animatedAmountColor by animateColorAsState(
        targetValue = targetAmountColor,
        animationSpec = tween(durationMillis = 200),
        label = "editAmountColor"
    )
    val animatedAmountBg by animateColorAsState(
        targetValue = targetAmountBg,
        animationSpec = tween(durationMillis = 200),
        label = "editAmountBg"
    )
    val amountPrefix = when (selectedType) {
        TxType.INCOME -> "+"
        TxType.TRANSFER -> "⇄ "
        else -> "−"
    }
    val currencySymbol = walletMap[selectedWalletId]?.currencySymbol ?: "₹"

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = cs.surfacePrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = cs.borderTertiary) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
        ) {
            // Hero Header: Edit transaction + date + semantic amount pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Edit transaction",
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Title1.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(3.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            Icons.Default.CalendarMonth,
                            contentDescription = null,
                            tint = cs.textSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = DateTimeFormatters.formatDateWithYear(item.entry.dateMillis),
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = animatedAmountBg
                ) {
                    Text(
                        text = "$amountPrefix${Money.format(Money.fromPaise(item.entry.amountPaise), currencySymbol)}",
                        color = animatedAmountColor,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = LedgeKitTextStyles.Body3.fontSize,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // Scrollable Form Body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState())
                    .animateContentSize(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Statement Provenance Banner
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = cs.surfaceSecondary,
                    border = BorderStroke(1.dp, cs.borderPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            Icons.Default.Description,
                            contentDescription = null,
                            tint = cs.textInfo,
                            modifier = Modifier
                                .padding(top = 1.dp)
                                .size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "From statement · ${item.matchStatus.label}",
                                color = cs.textInfo,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = provenanceText,
                                color = cs.textSecondary,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                lineHeight = LedgeKitTextStyles.Caption5.lineHeight
                            )
                        }
                    }
                }

                if (onSplitRequest != null && item.entry.amountPaise >= 2L) {
                    OutlinedButton(
                        onClick = onSplitRequest,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.2.dp, cs.actionPrimary.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth(),
                        colors = ledgeKitOutlinedButtonColors()
                    ) {
                        Icon(
                            Icons.Default.CallSplit,
                            contentDescription = null,
                            tint = cs.textInfo,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Split this bill into multiple categories / parts",
                            color = cs.textInfo,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Title / Merchant Input + Past Merchant Suggestions with 3D Clay Icons
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Title or merchant",
                        color = cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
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
                        placeholder = { Text("Who was this paid to?", fontSize = LedgeKitTextStyles.Body6.fontSize) },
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
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = ledgeKitOutlinedTextFieldColors()
                    )

                    AnimatedVisibility(
                        visible = filteredTitleSuggestions.isNotEmpty() && selectedType != TxType.TRANSFER,
                        enter = expandVertically(tween(180)) + fadeIn(tween(180)),
                        exit = shrinkVertically(tween(140)) + fadeOut(tween(140))
                    ) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            filteredTitleSuggestions.forEach { sug ->
                                val sugCat = categoryById[sug.categoryId]
                                val sugParentName = sugCat?.parentCategoryId?.let { categoryById[it]?.name }
                                val catLabel = sugParentName ?: sugCat?.name.orEmpty()
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = cs.surfaceSecondary,
                                    border = BorderStroke(1.dp, cs.borderPrimary),
                                    modifier = Modifier.clickable {
                                        title = sug.title
                                        selectedCategoryId = sug.categoryId
                                        autoMatchedFromTitle = true
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 7.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (sugCat != null) {
                                            CategoryIconBadge(
                                                iconKey = sugCat.iconKey,
                                                fallbackEmoji = CategoryEmojiHelper.emojiFor(sugCat),
                                                size = 18.dp,
                                                emojiFontSize = 13.sp,
                                                categoryName = sugCat.name,
                                                parentName = sugParentName,
                                                isIncome = sugCat.isIncome
                                            )
                                        }
                                        Text(
                                            text = if (catLabel.isNotBlank()) "${sug.title} · $catLabel" else sug.title,
                                            color = cs.textPrimary,
                                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Segmented Transaction Type Selector
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Transaction type",
                        color = cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cs.surfaceSecondary,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(
                                Triple(TxType.EXPENSE, "Expense", cs.textError),
                                Triple(TxType.INCOME, "Income", cs.textSuccess),
                                Triple(TxType.TRANSFER, "Transfer", cs.textInfo)
                            ).forEach { (typeKey, label, accent) ->
                                val isSel = selectedType == typeKey
                                val chipBg by animateColorAsState(
                                    targetValue = if (isSel) cs.surfacePrimary else Color.Transparent,
                                    animationSpec = tween(160),
                                    label = "typeBg_$typeKey"
                                )
                                val chipText by animateColorAsState(
                                    targetValue = if (isSel) accent else cs.textSecondary,
                                    animationSpec = tween(160),
                                    label = "typeTxt_$typeKey"
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(chipBg)
                                        .clickable {
                                            selectedType = typeKey
                                            if (typeKey == TxType.TRANSFER) {
                                                categoryPickerOpen = false
                                                if (selectedToWalletId == null || selectedToWalletId == selectedWalletId) {
                                                    selectedToWalletId = wallets.firstOrNull { it.id != selectedWalletId }?.id
                                                }
                                            } else {
                                                val pool = categories.filter { it.isIncome == (typeKey == TxType.INCOME) }
                                                if (pool.isNotEmpty() && pool.none { it.id == selectedCategoryId }) {
                                                    selectedCategoryId = pool.firstOrNull { it.parentCategoryId == null }?.id
                                                        ?: pool.first().id
                                                }
                                            }
                                            autoMatchedFromTitle = false
                                        }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                                        fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.SemiBold,
                                        color = chipText
                                    )
                                }
                            }
                        }
                    }
                }

                // Account / From Account Selector
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (selectedType == TxType.TRANSFER) "From account" else "Account",
                        color = cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        wallets.forEach { w ->
                            StatementAccountChip(
                                name = w.name,
                                selected = selectedWalletId == w.id,
                                onClick = {
                                    selectedWalletId = w.id
                                    if (selectedToWalletId == w.id) {
                                        selectedToWalletId = wallets.firstOrNull { it.id != w.id }?.id
                                    }
                                }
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
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "To account",
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            wallets.filter { it.id != selectedWalletId }.forEach { w ->
                                StatementAccountChip(
                                    name = w.name,
                                    selected = selectedToWalletId == w.id,
                                    onClick = { selectedToWalletId = w.id }
                                )
                            }
                        }
                    }
                }

                // Collapsible Category Card & Inline 3D Icon Picker
                AnimatedVisibility(
                    visible = selectedType != TxType.TRANSFER,
                    enter = expandVertically(tween(200)) + fadeIn(tween(200)),
                    exit = shrinkVertically(tween(160)) + fadeOut(tween(160))
                ) {
                    StatementCategoryPickerSection(
                        selectedCategory = selectedCategory,
                        activeParent = activeParent,
                        activeParentName = activeParentName,
                        activeSubLabel = activeSubLabel,
                        autoMatchedFromTitle = autoMatchedFromTitle,
                        categoryPickerOpen = categoryPickerOpen,
                        categorySearch = categorySearch,
                        searchResults = searchResults,
                        parentCategories = parentCategories,
                        subCategoriesForParent = subCategoriesForParent,
                        matchingCategories = matchingCategories,
                        categoryById = categoryById,
                        onToggleOpen = {
                            categoryPickerOpen = !categoryPickerOpen
                            if (!categoryPickerOpen) categorySearch = ""
                        },
                        onSearchChange = { categorySearch = it },
                        onSelectCategory = { catId, closePicker ->
                            selectedCategoryId = catId
                            autoMatchedFromTitle = false
                            if (closePicker) {
                                categoryPickerOpen = false
                                categorySearch = ""
                            }
                        }
                    )
                }

                // Multi-Tag Section (#tags)
                StatementMultiTagSection(
                    note = note,
                    existingTagNames = existingTagNames,
                    onNoteChange = { note = it }
                )

                // Notes Section + Statement Text & Quick Chips
                StatementNotesSection(
                    note = note,
                    provenanceText = provenanceText,
                    onNoteChange = { note = it }
                )

                // UPI ID Auto-Tag & Remember Card
                if (!item.upiId.isNullOrBlank()) {
                    val bannerBorder by animateColorAsState(
                        targetValue = if (applyToSameUpiId) cs.actionPrimary else cs.borderPrimary,
                        animationSpec = tween(160),
                        label = "upiBannerBorder"
                    )
                    val bannerBg by animateColorAsState(
                        targetValue = if (applyToSameUpiId) {
                            cs.actionPrimary.copy(alpha = 0.12f)
                        } else {
                            cs.surfaceSecondary
                        },
                        animationSpec = tween(160),
                        label = "upiBannerBg"
                    )
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = bannerBg,
                        border = BorderStroke(1.5.dp, bannerBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { applyToSameUpiId = !applyToSameUpiId }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (applyToSameUpiId) cs.actionPrimary else cs.surfacePrimary,
                                border = BorderStroke(
                                    width = 1.5.dp,
                                    color = if (applyToSameUpiId) cs.actionPrimary else cs.borderTertiary
                                ),
                                modifier = Modifier
                                    .padding(top = 1.dp)
                                    .size(22.dp)
                            ) {
                                if (applyToSameUpiId) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Default.Check,
                                            contentDescription = null,
                                            tint = CoreColors.Grayscale00,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (sameUpiPeerCount > 0) {
                                        "Auto-tag $sameUpiPeerCount other transaction(s) with the same UPI ID"
                                    } else {
                                        "Remember category for this UPI ID"
                                    },
                                    color = cs.textPrimary,
                                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    lineHeight = LedgeKitTextStyles.Body6.lineHeight
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = "UPI: ${item.upiId}",
                                    color = cs.textSecondary,
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Still editable individually any time",
                                    color = cs.textTertiary,
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize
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
                color = cs.borderPrimary
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.5.dp, cs.borderTertiary),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp),
                    colors = ledgeKitOutlinedButtonColors()
                ) {
                    Text("Cancel", fontWeight = FontWeight.SemiBold, fontSize = LedgeKitTextStyles.Body6.fontSize)
                }
                Button(
                    onClick = {
                        onSave(
                            item.copy(
                                editedTitle = title.trim().ifBlank { item.entry.title },
                                editedNote = note.trim(),
                                selectedType = selectedType,
                                selectedWalletId = selectedWalletId,
                                selectedToWalletId = if (selectedType == TxType.TRANSFER) selectedToWalletId else null,
                                selectedCategoryId = selectedCategoryId,
                                isSelected = true
                            ),
                            applyToSameUpiId
                        )
                    },
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cs.actionPrimary,
                        contentColor = CoreColors.Grayscale00
                    ),
                    modifier = Modifier
                        .weight(1.45f)
                        .height(50.dp)
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save changes", fontWeight = FontWeight.SemiBold, fontSize = LedgeKitTextStyles.Body6.fontSize)
                }
            }
        }
    }
}
