package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.components.ledgeKitOutlinedTextFieldColors

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.AssociatedTitleEntity
import com.ledgekit.app.data.CategoryEmojiHelper
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.ReviewableStatementItem
import com.ledgekit.app.data.StatementImportReconciler
import com.ledgekit.app.data.StatementSplitPart
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TransactionTagEngine
import com.ledgekit.app.data.TxType
import com.ledgekit.app.ui.components.CategoryIconBadge
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import java.util.Locale
import com.ledgekit.app.ui.components.ledgeKitOutlinedButtonColors
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape

private val DEFAULT_SUGGESTED_TAGS = listOf("shared", "reimbursable", "friends", "family", "work", "trip")

private data class EditableSplitLeg(
    val key: Int,
    val title: String,
    val amountText: String,
    val categoryId: Long,
    val note: String
)

private fun parseAmountToPaise(raw: String): Long {
    val clean = raw.trim().replace(",", "")
    val d = clean.toDoubleOrNull() ?: return 0L
    return if (d > 0.0) Money.toPaise(d) else 0L
}

private fun formatPaiseInput(paise: Long): String {
    if (paise <= 0L) return ""
    return if (paise % 100L == 0L) {
        (paise / 100L).toString()
    } else {
        String.format(Locale.US, "%.2f", Money.fromPaise(paise))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StatementMultiTagSection(
    note: String,
    existingTagNames: List<String>,
    onNoteChange: (String) -> Unit
) {
    val cs = LedgeKitDesign.colors
    var tagInput by remember { mutableStateOf("") }
    val activeTags = remember(note) { TransactionTagEngine.extractTags(note) }
    val suggestedTags = remember(existingTagNames, activeTags) {
        (existingTagNames + DEFAULT_SUGGESTED_TAGS)
            .map { TransactionTagEngine.normalizeTag(it) }
            .filter { it.isNotEmpty() && it !in activeTags }
            .distinct()
            .take(10)
    }

    fun commitTagInput() {
        val rawTokens = tagInput.split(',', ' ', ';').map { it.trim() }.filter { it.isNotEmpty() }
        if (rawTokens.isEmpty()) return
        var updated = note
        for (tok in rawTokens) {
            updated = TransactionTagEngine.appendTag(updated, tok)
        }
        onNoteChange(updated.take(MAX_STATEMENT_NOTE_LENGTH))
        tagInput = ""
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Tags (multi-tag)",
                color = cs.textSecondary,
                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                fontWeight = FontWeight.SemiBold
            )
            if (activeTags.isNotEmpty()) {
                Text(
                    text = "${activeTags.size} tag(s)",
                    color = cs.textInfo,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (activeTags.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                activeTags.forEach { tag ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = cs.actionPrimary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, cs.actionPrimary.copy(alpha = 0.45f)),
                        modifier = Modifier.clickable {
                            onNoteChange(TransactionTagEngine.removeTag(note, tag))
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "#$tag",
                                color = cs.textInfo,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Remove #$tag",
                                tint = cs.textInfo,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = tagInput,
                onValueChange = { tagInput = it },
                placeholder = { Text("Add tags (e.g. karur, friends)", fontSize = LedgeKitTextStyles.Body6.fontSize) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f),
                colors = ledgeKitOutlinedTextFieldColors()
            )
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (tagInput.isNotBlank()) cs.actionPrimary else cs.surfaceSecondary,
                modifier = Modifier
                    .size(48.dp)
                    .clickable(enabled = tagInput.isNotBlank()) { commitTagInput() }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = "Add tag",
                        tint = if (tagInput.isNotBlank()) CoreColors.Grayscale00 else cs.textTertiary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        if (suggestedTags.isNotEmpty()) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                suggestedTags.forEach { tag ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = cs.surfaceSecondary,
                        border = BorderStroke(1.dp, cs.borderPrimary),
                        modifier = Modifier.clickable {
                            onNoteChange(
                                TransactionTagEngine.appendTag(note, tag).take(MAX_STATEMENT_NOTE_LENGTH)
                            )
                        }
                    ) {
                        Text(
                            text = "+ #$tag",
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun SplitStatementItemDialog(
    item: ReviewableStatementItem,
    categories: List<CategoryEntity>,
    currencySymbol: String,
    existingTagNames: List<String>,
    existingTransactions: List<TransactionEntity> = emptyList(),
    associatedTitles: List<AssociatedTitleEntity> = emptyList(),
    onDismiss: () -> Unit,
    onApplySplit: (List<StatementSplitPart>) -> Unit
) {
    val cs = LedgeKitDesign.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val totalPaise = item.entry.amountPaise
    val isIncome = item.selectedType == TxType.INCOME
    val matchingCategories = remember(categories, isIncome) {
        categories.filter { it.isIncome == isIncome }.ifEmpty { categories }
    }
    val categoryById = remember(categories) { categories.associateBy { it.id } }

    var nextKey by remember(item) { mutableStateOf(3) }
    var legs by remember(item) {
        val half1 = totalPaise / 2L
        val half2 = totalPaise - half1
        mutableStateOf(
            listOf(
                EditableSplitLeg(
                    key = 1,
                    title = "${item.editedTitle} (Part 1)",
                    amountText = formatPaiseInput(half1),
                    categoryId = item.selectedCategoryId,
                    note = item.editedNote
                ),
                EditableSplitLeg(
                    key = 2,
                    title = "${item.editedTitle} (Part 2)",
                    amountText = formatPaiseInput(half2),
                    categoryId = item.selectedCategoryId,
                    note = item.editedNote
                )
            )
        )
    }
    var expandedCatKey by remember(item) { mutableStateOf<Int?>(null) }
    var activeTitleKey by remember(item) { mutableStateOf<Int?>(null) }
    var categorySearch by remember(item, expandedCatKey) { mutableStateOf("") }
    val allTitleSuggestions = remember(existingTransactions, associatedTitles, categories, isIncome) {
        StatementImportReconciler.buildTitleSuggestions(
            isIncome = isIncome,
            categories = categories,
            associatedTitles = associatedTitles,
            existingTransactions = existingTransactions
        )
    }

    val allocatedPaise = legs.sumOf { parseAmountToPaise(it.amountText) }
    val remainingPaise = totalPaise - allocatedPaise
    val allPositive = legs.size >= 2 && legs.all { parseAmountToPaise(it.amountText) > 0L }
    val canApply = allPositive && remainingPaise == 0L

    fun splitEqually() {
        val count = legs.size.coerceAtLeast(2)
        val base = totalPaise / count
        val rem = totalPaise - (base * count)
        legs = legs.mapIndexed { idx, leg ->
            val share = base + if (idx == 0) rem else 0L
            leg.copy(amountText = formatPaiseInput(share))
        }
    }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Split transaction",
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Title1.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = item.editedTitle,
                        color = cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cs.actionPrimary.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = Money.format(Money.fromPaise(totalPaise), currencySymbol),
                        color = cs.textInfo,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Allocation Status & Quick Split Controls
            val statusColor = when {
                remainingPaise == 0L && allPositive -> cs.textSuccess
                remainingPaise < 0L -> cs.textError
                else -> cs.textWarning
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = statusColor.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when {
                            remainingPaise == 0L && allPositive -> "Balanced • Ready to split into ${legs.size} entries"
                            remainingPaise > 0L -> "Remaining: ${Money.format(Money.fromPaise(remainingPaise), currencySymbol)}"
                            else -> "Over by: ${Money.format(Money.fromPaise(-remainingPaise), currencySymbol)}"
                        },
                        color = statusColor,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = ::splitEqually, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) {
                        Text("Split Equally", fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                legs.forEachIndexed { idx, leg ->
                    val cat = categoryById[leg.categoryId]
                    val parentName = cat?.parentCategoryId?.let { categoryById[it]?.name }
                    val isCatOpen = expandedCatKey == leg.key
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cs.surfaceSecondary,
                        border = BorderStroke(1.dp, cs.borderPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Split #${idx + 1}",
                                    color = cs.textInfo,
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (legs.size > 2) {
                                    IconButton(
                                        onClick = { legs = legs.filterNot { it.key == leg.key } },
                                        modifier = Modifier.size(26.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.DeleteOutline,
                                            contentDescription = "Remove split",
                                            tint = cs.textError,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = leg.title,
                                    onValueChange = { v ->
                                        activeTitleKey = leg.key
                                        legs = legs.map { if (it.key == leg.key) it.copy(title = v) else it }
                                    },
                                    label = { Text("Title", fontSize = LedgeKitTextStyles.Micro.fontSize) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1.45f),
                                    colors = ledgeKitOutlinedTextFieldColors()
                                )
                                OutlinedTextField(
                                    value = leg.amountText,
                                    onValueChange = { v ->
                                        val filtered = v.filter { it.isDigit() || it == '.' }
                                        legs = legs.map { if (it.key == leg.key) it.copy(amountText = filtered) else it }
                                    },
                                    label = { Text("Amount ($currencySymbol)", fontSize = LedgeKitTextStyles.Micro.fontSize) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f),
                                    colors = ledgeKitOutlinedTextFieldColors()
                                )
                            }

                            val titleQuery = leg.title.trim()
                            val legSuggestions = remember(titleQuery, allTitleSuggestions, categoryById, activeTitleKey, leg.key) {
                                if (activeTitleKey != leg.key || titleQuery.isBlank()) {
                                    emptyList()
                                } else {
                                    allTitleSuggestions.filter { sug ->
                                        !sug.title.equals(titleQuery, ignoreCase = true) &&
                                            Money.relaxedSearchMatches(
                                                titleQuery,
                                                sug.title,
                                                StatementImportReconciler.formatCategoryDisplayName(sug.categoryId, categoryById)
                                            )
                                    }.take(6)
                                }
                            }
                            if (legSuggestions.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    legSuggestions.forEach { sug ->
                                        val sugCat = categoryById[sug.categoryId]
                                        val sugParent = sugCat?.parentCategoryId?.let { categoryById[it]?.name }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = cs.actionPrimary.copy(alpha = 0.10f),
                                            border = BorderStroke(1.dp, cs.actionPrimary.copy(alpha = 0.35f)),
                                            modifier = Modifier.clickable {
                                                legs = legs.map {
                                                    if (it.key == leg.key) {
                                                        it.copy(title = sug.title, categoryId = sug.categoryId)
                                                    } else {
                                                        it
                                                    }
                                                }
                                                activeTitleKey = null
                                            }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                if (sugCat != null) {
                                                    CategoryIconBadge(
                                                        iconKey = sugCat.iconKey,
                                                        fallbackEmoji = CategoryEmojiHelper.emojiFor(sugCat),
                                                        size = 15.dp,
                                                        emojiFontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                                        categoryName = sugCat.name,
                                                        parentName = sugParent,
                                                        isIncome = sugCat.isIncome
                                                    )
                                                }
                                                Text(
                                                    text = sug.title,
                                                    color = cs.textInfo,
                                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Category selector pill for this split leg
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = cs.surfacePrimary,
                                border = BorderStroke(
                                    1.dp,
                                    if (isCatOpen) cs.actionPrimary else cs.borderPrimary
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { expandedCatKey = if (isCatOpen) null else leg.key }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (cat != null) {
                                        CategoryIconBadge(
                                            iconKey = cat.iconKey,
                                            fallbackEmoji = CategoryEmojiHelper.emojiFor(cat),
                                            size = 22.dp,
                                            emojiFontSize = LedgeKitTextStyles.Body6.fontSize,
                                            categoryName = cat.name,
                                            parentName = parentName,
                                            isIncome = cat.isIncome
                                        )
                                    }
                                    Text(
                                        text = if (!parentName.isNullOrBlank()) "$parentName › ${cat.name}" else cat?.name ?: "Category",
                                        color = cs.textPrimary,
                                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (isCatOpen) "Done" else "Change",
                                        color = cs.textInfo,
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            AnimatedVisibility(visible = isCatOpen) {
                                val catQ = categorySearch.trim()
                                val filteredCategories = remember(matchingCategories, categoryById, catQ) {
                                    if (catQ.isBlank()) {
                                        matchingCategories
                                    } else {
                                        matchingCategories.filter { c ->
                                            val pName = c.parentCategoryId?.let { categoryById[it]?.name }.orEmpty()
                                            Money.relaxedSearchMatches(catQ, pName, c.name)
                                        }
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = categorySearch,
                                        onValueChange = { categorySearch = it },
                                        placeholder = { Text("Search categories…", fontSize = LedgeKitTextStyles.Caption5.fontSize) },
                                        leadingIcon = {
                                            Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        trailingIcon = {
                                            if (categorySearch.isNotEmpty()) {
                                                IconButton(onClick = { categorySearch = "" }, modifier = Modifier.size(28.dp)) {
                                                    Icon(Icons.Default.Close, contentDescription = "Clear", modifier = Modifier.size(15.dp))
                                                }
                                            }
                                        },
                                        singleLine = true,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = ledgeKitOutlinedTextFieldColors()
                                    )
                                    if (filteredCategories.isEmpty()) {
                                        Text(
                                            text = "No matching categories",
                                            color = cs.textSecondary,
                                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                            modifier = Modifier.padding(vertical = 6.dp)
                                        )
                                    } else {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(max = 180.dp)
                                                .verticalScroll(rememberScrollState())
                                        ) {
                                            filteredCategories.forEach { candidate ->
                                        val isSel = candidate.id == leg.categoryId
                                        val candParent = candidate.parentCategoryId?.let { categoryById[it]?.name }
                                        val label = if (!candParent.isNullOrBlank()) "$candParent › ${candidate.name}" else candidate.name
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (isSel) cs.actionPrimary.copy(alpha = 0.16f) else cs.surfacePrimary,
                                            border = BorderStroke(
                                                1.dp,
                                                if (isSel) cs.actionPrimary else cs.borderPrimary
                                            ),
                                            modifier = Modifier.clickable {
                                                legs = legs.map {
                                                    if (it.key == leg.key) it.copy(categoryId = candidate.id) else it
                                                }
                                                expandedCatKey = null
                                            }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                CategoryIconBadge(
                                                    iconKey = candidate.iconKey,
                                                    fallbackEmoji = CategoryEmojiHelper.emojiFor(candidate),
                                                    size = 16.dp,
                                                    emojiFontSize = LedgeKitTextStyles.Micro.fontSize,
                                                    categoryName = candidate.name,
                                                    parentName = candParent,
                                                    isIncome = candidate.isIncome
                                                )
                                                Text(
                                                    text = label,
                                                    color = if (isSel) cs.textInfo else cs.textPrimary,
                                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                                    fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                                                    maxLines = 1
                                                )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Quick tag row for this split leg
                            val legTags = TransactionTagEngine.extractTags(leg.note)
                            val quickPool = (existingTagNames + DEFAULT_SUGGESTED_TAGS)
                                .map { TransactionTagEngine.normalizeTag(it) }
                                .filter { it.isNotEmpty() }
                                .distinct()
                                .take(8)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                quickPool.forEach { tag ->
                                    val active = tag in legTags
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (active) cs.actionPrimary.copy(alpha = 0.16f) else cs.surfacePrimary,
                                        border = BorderStroke(
                                            1.dp,
                                            if (active) cs.actionPrimary else cs.borderPrimary
                                        ),
                                        modifier = Modifier.clickable {
                                            val updatedNote = if (active) {
                                                TransactionTagEngine.removeTag(leg.note, tag)
                                            } else {
                                                TransactionTagEngine.appendTag(leg.note, tag)
                                            }
                                            legs = legs.map {
                                                if (it.key == leg.key) it.copy(note = updatedNote) else it
                                            }
                                        }
                                    ) {
                                        Text(
                                            text = "#$tag",
                                            color = if (active) cs.textInfo else cs.textSecondary,
                                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        val k = nextKey
                        nextKey += 1
                        val remText = if (remainingPaise > 0L) formatPaiseInput(remainingPaise) else ""
                        legs = legs + EditableSplitLeg(
                            key = k,
                            title = "${item.editedTitle} (Part ${legs.size + 1})",
                            amountText = remText,
                            categoryId = item.selectedCategoryId,
                            note = item.editedNote
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = ledgeKitOutlinedButtonColors()
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add another split part", fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = cs.borderPrimary)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.weight(1f).height(48.dp),
                    colors = ledgeKitOutlinedButtonColors()
                ) {
                    Text("Cancel", fontWeight = FontWeight.SemiBold)
                }
                Button(
                    enabled = canApply,
                    onClick = {
                        val parts = legs.map { leg ->
                            StatementSplitPart(
                                title = leg.title.trim().ifBlank { item.editedTitle },
                                amountPaise = parseAmountToPaise(leg.amountText),
                                categoryId = leg.categoryId,
                                note = leg.note.trim()
                            )
                        }
                        onApplySplit(parts)
                    },
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cs.actionPrimary,
                        contentColor = CoreColors.Grayscale00
                    ),
                    modifier = Modifier.weight(1.45f).height(48.dp)
                ) {
                    Icon(Icons.Default.CallSplit, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Apply Split (${legs.size})", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun BulkTagStatementItemsDialog(
    selectedCount: Int,
    existingTagNames: List<String>,
    onDismiss: () -> Unit,
    onApplyTags: (List<String>) -> Unit
) {
    val cs = LedgeKitDesign.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var chosenTags by remember { mutableStateOf<List<String>>(emptyList()) }
    var customInput by remember { mutableStateOf("") }

    val suggestionPool = remember(existingTagNames) {
        (existingTagNames + DEFAULT_SUGGESTED_TAGS)
            .map { TransactionTagEngine.normalizeTag(it) }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(16)
    }

    fun addCustomTags() {
        val parsed = customInput.split(',', ' ', ';')
            .map { TransactionTagEngine.normalizeTag(it) }
            .filter { it.isNotEmpty() }
        if (parsed.isNotEmpty()) {
            chosenTags = (chosenTags + parsed).distinct()
            customInput = ""
        }
    }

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
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Tag $selectedCount selected transaction(s)",
                color = cs.textPrimary,
                fontSize = LedgeKitTextStyles.Title2.fontSize,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Pick one or more #tags to attach to all selected rows before importing.",
                color = cs.textSecondary,
                fontSize = LedgeKitTextStyles.Caption5.fontSize
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = customInput,
                    onValueChange = { customInput = it },
                    placeholder = { Text("New tag(s), e.g. karur, trip", fontSize = LedgeKitTextStyles.Body6.fontSize) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                    colors = ledgeKitOutlinedTextFieldColors()
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (customInput.isNotBlank()) cs.actionPrimary else cs.surfaceSecondary,
                    modifier = Modifier
                        .size(48.dp)
                        .clickable(enabled = customInput.isNotBlank()) { addCustomTags() }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = "Add tag",
                            tint = if (customInput.isNotBlank()) CoreColors.Grayscale00 else cs.textTertiary
                        )
                    }
                }
            }

            if (chosenTags.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    chosenTags.forEach { tag ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = cs.actionPrimary.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, cs.actionPrimary),
                            modifier = Modifier.clickable { chosenTags = chosenTags - tag }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("#$tag", color = cs.textInfo, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                                Icon(Icons.Default.Close, contentDescription = null, tint = cs.textInfo, modifier = Modifier.size(13.dp))
                            }
                        }
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                suggestionPool.forEach { tag ->
                    val isSel = tag in chosenTags
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isSel) cs.actionPrimary.copy(alpha = 0.14f) else cs.surfaceSecondary,
                        border = BorderStroke(1.dp, if (isSel) cs.actionPrimary else cs.borderPrimary),
                        modifier = Modifier.clickable {
                            chosenTags = if (isSel) chosenTags - tag else chosenTags + tag
                        }
                    ) {
                        Text(
                            text = if (isSel) "✓ #$tag" else "+ #$tag",
                            color = if (isSel) cs.textInfo else cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = cs.borderPrimary)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.weight(1f).height(48.dp),
                    colors = ledgeKitOutlinedButtonColors()
                ) {
                    Text("Cancel", fontWeight = FontWeight.SemiBold)
                }
                Button(
                    enabled = chosenTags.isNotEmpty() || customInput.isNotBlank(),
                    onClick = {
                        val extra = customInput.split(',', ' ', ';')
                            .map { TransactionTagEngine.normalizeTag(it) }
                            .filter { it.isNotEmpty() }
                        val all = (chosenTags + extra).distinct()
                        if (all.isNotEmpty()) onApplyTags(all)
                    },
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cs.actionPrimary,
                        contentColor = CoreColors.Grayscale00
                    ),
                    modifier = Modifier.weight(1.4f).height(48.dp)
                ) {
                    Icon(Icons.Default.Tag, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Apply Tags", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
