package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.components.ledgeKitOutlinedTextFieldColors

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SubdirectoryArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ledgekit.app.data.CategoryEmojiHelper
import com.ledgekit.app.data.CategoryIconPack
import com.ledgekit.app.ui.components.CategoryIconBadge
import com.ledgekit.app.ui.components.CategoryIconPickerSection
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.CategoryTitleAnalytics
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.viewmodel.FinanceUiState
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape

private enum class CategoryTypeFilter(val label: String) {
    ALL("All"),
    EXPENSE("Expense"),
    INCOME("Income")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategoryManagerContent(
    state: FinanceUiState,
    onAddCategory: (String, Long?, Boolean, Long, String?) -> Unit,
    onUpdateCategory: (CategoryEntity) -> Unit,
    onDeleteCategory: (Long) -> Unit,
    onOpenMergeDialog: () -> Unit,
    onAddAssociatedTitle: (String, Long, Boolean) -> Unit = { _, _, _ -> },
    onRenameOrMergeCategoryTitles: (Long, Set<String>, String) -> Unit = { _, _, _ -> },
    onMergeMultipleCategories: (Set<Long>, Long) -> Unit = { _, _ -> },
    onBulkDeleteCategories: (Set<Long>) -> Unit = {}
) {
    val cs = LedgeKitDesign.colors
    var searchQuery by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf(CategoryTypeFilter.ALL) }
    var zeroTxOnly by remember { mutableStateOf(false) }
    var multiSelectMode by remember { mutableStateOf(false) }
    var selectedCatIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showMultiMergeDialog by remember { mutableStateOf(false) }
    var showEditor by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var preselectedParentId by remember { mutableStateOf<Long?>(null) }
    var preselectedIsIncome by remember { mutableStateOf(false) }
    var titlesDialogCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var titlesDialogParentName by remember { mutableStateOf<String?>(null) }

    val txCountByCategory = remember(state.transactions) {
        state.transactions.groupingBy { it.categoryId }.eachCount()
    }
    val titleCountByCategory = remember(state.transactions, state.associatedTitles) {
        CategoryTitleAnalytics.countDistinctTitlesByCategory(state.transactions, state.associatedTitles)
    }
    val subCategoriesByParent = remember(state.categories) {
        state.categories
            .filter { it.parentCategoryId != null }
            .groupBy { it.parentCategoryId }
            .mapValues { (_, list) -> list.sortedBy { it.name.lowercase() } }
    }
    val parentCategories = remember(state.categories) {
        state.categories
            .filter { it.parentCategoryId == null }
            .sortedBy { it.name.lowercase() }
    }

    val zeroTxSubIds = remember(state.categories, txCountByCategory) {
        state.categories
            .filter { it.parentCategoryId != null && (txCountByCategory[it.id] ?: 0) == 0 }
            .mapTo(HashSet()) { it.id }
    }
    val zeroTxTotalCount = remember(parentCategories, subCategoriesByParent, txCountByCategory) {
        val emptyParents = parentCategories.count { p ->
            val subs = subCategoriesByParent[p.id].orEmpty()
            (txCountByCategory[p.id] ?: 0) + subs.sumOf { txCountByCategory[it.id] ?: 0 } == 0
        }
        emptyParents + zeroTxSubIds.size
    }

    val filteredParents = remember(parentCategories, subCategoriesByParent, searchQuery, typeFilter, zeroTxOnly, txCountByCategory) {
        val q = searchQuery.trim().lowercase()
        parentCategories.filter { parent ->
            val typeOk = when (typeFilter) {
                CategoryTypeFilter.ALL -> true
                CategoryTypeFilter.EXPENSE -> !parent.isIncome
                CategoryTypeFilter.INCOME -> parent.isIncome
            }
            if (!typeOk) return@filter false
            val subs = subCategoriesByParent[parent.id].orEmpty()
            if (zeroTxOnly) {
                val parentOwnTx = txCountByCategory[parent.id] ?: 0
                val hasZeroSub = subs.any { (txCountByCategory[it.id] ?: 0) == 0 }
                val totalTx = parentOwnTx + subs.sumOf { txCountByCategory[it.id] ?: 0 }
                if (totalTx != 0 && !hasZeroSub) return@filter false
            }
            if (q.isEmpty()) return@filter true
            parent.name.lowercase().contains(q) || subs.any { it.name.lowercase().contains(q) }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Search bar + Quick "+" Add Category button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search categories...", fontSize = LedgeKitTextStyles.Body6.fontSize) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search", modifier = Modifier.size(16.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f),
                colors = ledgeKitOutlinedTextFieldColors()
            )
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = TactileVelocityTokens.royalBlueCta,
                modifier = Modifier
                    .size(52.dp)
                    .clickable {
                        editingCategory = null
                        preselectedParentId = null
                        preselectedIsIncome = (typeFilter == CategoryTypeFilter.INCOME)
                        showEditor = true
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Add Category",
                        tint = CoreColors.Grayscale00,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        // Filter pills + 0-Tx Filter + Multi-Select + Merge
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            CategoryTypeFilter.entries.forEach { f ->
                FilterChip(
                    selected = typeFilter == f,
                    onClick = { typeFilter = f },
                    label = { Text(f.label, fontSize = LedgeKitTextStyles.Caption5.fontSize) }
                )
            }
            FilterChip(
                selected = zeroTxOnly,
                onClick = { zeroTxOnly = !zeroTxOnly },
                label = { Text("0 Tx ($zeroTxTotalCount)", fontSize = LedgeKitTextStyles.Caption5.fontSize) }
            )
            FilterChip(
                selected = multiSelectMode,
                onClick = {
                    multiSelectMode = !multiSelectMode
                    if (!multiSelectMode) selectedCatIds = emptySet()
                },
                label = { Text(if (multiSelectMode) "Done" else "Select", fontSize = LedgeKitTextStyles.Caption5.fontSize) }
            )
            TextButton(
                onClick = onOpenMergeDialog,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                colors = ledgeKitTextButtonColors(),
                shape = LedgeKitButtonShape
            ) {
                Icon(Icons.AutoMirrored.Filled.MergeType, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Merge", fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
            }
        }

        if (zeroTxOnly && zeroTxSubIds.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Showing 0-transaction categories & subcategories",
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    color = cs.textSecondary
                )
                Text(
                    text = "Select 0-tx subs",
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    fontWeight = FontWeight.Bold,
                    color = TactileVelocityTokens.royalBlueCta,
                    modifier = Modifier.clickable {
                        multiSelectMode = true
                        selectedCatIds = selectedCatIds + zeroTxSubIds
                    }
                )
            }
        }

        if (multiSelectMode && selectedCatIds.isNotEmpty()) {
            CategoryBulkActionBar(
                selectedCount = selectedCatIds.size,
                onMergeClick = { showMultiMergeDialog = true },
                onDeleteClick = {
                    onBulkDeleteCategories(selectedCatIds)
                    selectedCatIds = emptySet()
                },
                onClearSelection = { selectedCatIds = emptySet() }
            )
        }

        if (filteredParents.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = cs.surfaceSecondary,
                border = BorderStroke(1.dp, cs.borderPrimary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("No matching categories", fontWeight = FontWeight.SemiBold, color = cs.textPrimary)
                    Text(
                        "Tap + to add a main category or subcategory with custom emojis.",
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        color = cs.textSecondary
                    )
                }
            }
        } else {
            val absorbSheetDrag = remember {
                object : NestedScrollConnection {
                    override fun onPostScroll(
                        consumed: Offset,
                        available: Offset,
                        source: NestedScrollSource
                    ): Offset = available

                    override suspend fun onPostFling(
                        consumed: Velocity,
                        available: Velocity
                    ): Velocity = available
                }
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .nestedScroll(absorbSheetDrag)
            ) {
                items(filteredParents, key = { "cat_parent_${it.id}" }) { parent ->
                    val allSubs = subCategoriesByParent[parent.id].orEmpty()
                    val subs = if (zeroTxOnly) allSubs.filter { (txCountByCategory[it.id] ?: 0) == 0 } else allSubs
                    val totalTxCount = (txCountByCategory[parent.id] ?: 0) +
                        allSubs.sumOf { txCountByCategory[it.id] ?: 0 }
                    val isParentSelected = parent.id in selectedCatIds
                    val parentEmoji = CategoryEmojiHelper.emojiFor(parent)
                    val badgeColor = Color(parent.colorHex)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                    ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cs.surfaceSecondary,
                        border = BorderStroke(1.dp, cs.borderPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (multiSelectMode) {
                                    Checkbox(
                                        checked = isParentSelected,
                                        onCheckedChange = { checked ->
                                            selectedCatIds = if (checked) selectedCatIds + parent.id else selectedCatIds - parent.id
                                        }
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(badgeColor.copy(alpha = if (cs.isDark) 0.28f else 0.18f))
                                        .border(1.5.dp, badgeColor.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                                        .clickable {
                                            editingCategory = parent
                                            preselectedParentId = null
                                            preselectedIsIncome = parent.isIncome
                                            showEditor = true
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    CategoryIconBadge(
                                        iconKey = parent.iconKey,
                                        fallbackEmoji = parentEmoji,
                                        categoryName = parent.name,
                                        isIncome = parent.isIncome,
                                        size = 40.dp,
                                        emojiFontSize = LedgeKitTextStyles.Title1.fontSize
                                    )
                                }

                                val parentTitleCount = titleCountByCategory[parent.id] ?: 0
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            titlesDialogCategory = parent
                                            titlesDialogParentName = null
                                        }
                                        .padding(vertical = 2.dp)
                                ) {
                                    Text(
                                        text = parent.name,
                                        color = cs.textPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${if (parent.isIncome) "Income" else "Expense"} • $totalTxCount txns • $parentTitleCount ${if (parentTitleCount == 1) "title" else "titles"}",
                                        color = cs.textSecondary,
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        editingCategory = null
                                        preselectedParentId = parent.id
                                        preselectedIsIncome = parent.isIncome
                                        showEditor = true
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = "Add subcategory under ${parent.name}",
                                        tint = TactileVelocityTokens.royalBlueCta,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        editingCategory = parent
                                        preselectedParentId = null
                                        preselectedIsIncome = parent.isIncome
                                        showEditor = true
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Edit ${parent.name}",
                                        tint = cs.textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteCategory(parent.id) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Delete ${parent.name}",
                                        tint = cs.textSecondary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }

                            // Subcategories chips + "+" quick-add subcategory chip
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                subs.forEach { sub ->
                                    val subEmoji = CategoryEmojiHelper.emojiFor(sub, parent.name)
                                    val isSubSelected = sub.id in selectedCatIds
                                    val subTxCount = txCountByCategory[sub.id] ?: 0
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isSubSelected) TactileVelocityTokens.royalBlueCta.copy(alpha = 0.14f) else cs.surfacePrimary,
                                        border = BorderStroke(
                                            1.dp,
                                            if (isSubSelected) TactileVelocityTokens.royalBlueCta else cs.borderPrimary
                                        ),
                                        modifier = Modifier.clickable {
                                            if (multiSelectMode) {
                                                selectedCatIds = if (isSubSelected) selectedCatIds - sub.id else selectedCatIds + sub.id
                                            } else {
                                                titlesDialogCategory = sub
                                                titlesDialogParentName = parent.name
                                            }
                                        }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            if (multiSelectMode) {
                                                Checkbox(
                                                    checked = isSubSelected,
                                                    onCheckedChange = { checked ->
                                                        selectedCatIds = if (checked) selectedCatIds + sub.id else selectedCatIds - sub.id
                                                    },
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            CategoryIconBadge(
                                                iconKey = sub.iconKey,
                                                fallbackEmoji = subEmoji,
                                                categoryName = sub.name,
                                                parentName = parent.name,
                                                isIncome = sub.isIncome,
                                                size = 18.dp,
                                                emojiFontSize = LedgeKitTextStyles.Body6.fontSize
                                            )
                                            Text(
                                                text = if (zeroTxOnly) "${sub.name} ($subTxCount)" else sub.name,
                                                color = cs.textPrimary,
                                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = cs.surfacePrimary,
                                    border = BorderStroke(1.dp, cs.borderPrimary),
                                    modifier = Modifier.clickable {
                                        editingCategory = null
                                        preselectedParentId = parent.id
                                        preselectedIsIncome = parent.isIncome
                                        showEditor = true
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Add,
                                            contentDescription = "Add subcategory under ${parent.name}",
                                            tint = TactileVelocityTokens.royalBlueCta,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        if (subs.isEmpty()) {
                                            Text(
                                                text = "Subcategory",
                                                color = cs.textSecondary,
                                                fontSize = LedgeKitTextStyles.Caption5.fontSize
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    }
                }
            }
        }
    }

    titlesDialogCategory?.let { selectedCat ->
        val catTitles = remember(selectedCat.id, state.transactions, state.associatedTitles) {
            CategoryTitleAnalytics.buildTitlesForCategory(
                categoryId = selectedCat.id,
                transactions = state.transactions,
                associatedTitles = state.associatedTitles
            )
        }
        CategoryTitlesDialog(
            category = selectedCat,
            parentName = titlesDialogParentName,
            titles = catTitles,
            currencySymbol = state.totalBalanceCurrencySymbol,
            onRenameOrMergeTitles = { sources, target ->
                onRenameOrMergeCategoryTitles(selectedCat.id, sources, target)
            },
            onAddTitle = { newTitle ->
                onAddAssociatedTitle(newTitle, selectedCat.id, false)
            },
            onEditCategoryDetails = {
                editingCategory = selectedCat
                preselectedParentId = selectedCat.parentCategoryId
                preselectedIsIncome = selectedCat.isIncome
                titlesDialogCategory = null
                showEditor = true
            },
            onDismiss = { titlesDialogCategory = null }
        )
    }

    if (showEditor) {
        AddEditCategoryDialog(
            initialCategory = editingCategory,
            initialParentId = editingCategory?.parentCategoryId ?: preselectedParentId,
            initialIsIncome = editingCategory?.isIncome ?: preselectedIsIncome,
            parentCategories = parentCategories.filter { it.id != editingCategory?.id },
            onSave = { name, parentId, isIncome, colorHex, iconKey ->
                val existing = editingCategory
                if (existing != null) {
                    onUpdateCategory(
                        existing.copy(
                            name = name,
                            parentCategoryId = parentId,
                            isIncome = isIncome,
                            colorHex = colorHex,
                            iconKey = iconKey
                                ?: existing.iconKey.takeIf {
                                    it.isNotBlank() && !it.startsWith(CategoryEmojiHelper.CUSTOM_EMOJI_PREFIX)
                                }
                                ?: if (parentId != null) "subdirectory_arrow_right" else "category"
                        )
                    )
                } else {
                    onAddCategory(name, parentId, isIncome, colorHex, iconKey)
                }
                showEditor = false
            },
            onDelete = editingCategory?.let { cat ->
                {
                    onDeleteCategory(cat.id)
                    showEditor = false
                }
            },
            onDismiss = { showEditor = false }
        )
    }

    if (showMultiMergeDialog && selectedCatIds.isNotEmpty()) {
        MultiCategoryMergeDialog(
            selectedIds = selectedCatIds,
            allCategories = state.categories,
            onConfirmMerge = { targetId ->
                onMergeMultipleCategories(selectedCatIds, targetId)
                selectedCatIds = emptySet()
                showMultiMergeDialog = false
            },
            onDismiss = { showMultiMergeDialog = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AddEditCategoryDialog(
    initialCategory: CategoryEntity?,
    initialParentId: Long?,
    initialIsIncome: Boolean,
    parentCategories: List<CategoryEntity>,
    onSave: (name: String, parentId: Long?, isIncome: Boolean, colorHex: Long, iconKey: String?) -> Unit,
    onDelete: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    var name by remember(initialCategory?.id) { mutableStateOf(initialCategory?.name.orEmpty()) }
    var isIncome by remember(initialCategory?.id, initialIsIncome) { mutableStateOf(initialIsIncome) }
    var isSubcategory by remember(initialCategory?.id, initialParentId) { mutableStateOf(initialParentId != null) }
    var selectedParentId by remember(initialCategory?.id, initialParentId) { mutableStateOf(initialParentId) }
    var selectedColorHex by remember(initialCategory?.id) {
        mutableLongStateOf(initialCategory?.colorHex ?: CategoryEmojiHelper.CURATED_CATEGORY_COLORS.first())
    }
    var selectedPackIconId by remember(initialCategory?.id) {
        mutableStateOf(CategoryIconPack.extractPackIconId(initialCategory?.iconKey))
    }
    var customEmoji by remember(initialCategory?.id) {
        mutableStateOf(CategoryEmojiHelper.extractCustomEmoji(initialCategory?.iconKey).orEmpty())
    }
    var keyboardEmojiInput by remember(initialCategory?.id) { mutableStateOf(customEmoji) }

    val matchingParents = remember(parentCategories, isIncome) {
        parentCategories.filter { it.isIncome == isIncome }
    }
    val effectiveParentId = if (isSubcategory) {
        selectedParentId?.takeIf { id -> matchingParents.any { it.id == id } }
            ?: matchingParents.firstOrNull()?.id
    } else {
        null
    }
    val parentName = matchingParents.firstOrNull { it.id == effectiveParentId }?.name
    val preservedIconKey = initialCategory?.iconKey?.takeIf {
        it.isNotBlank() &&
            !it.startsWith(CategoryEmojiHelper.CUSTOM_EMOJI_PREFIX) &&
            !it.startsWith(CategoryIconPack.PACK_PREFIX) &&
            it != "category" &&
            it != "subdirectory_arrow_right"
    }
    val resolvedEditorIconKey = selectedPackIconId?.let { CategoryIconPack.encodePackIcon(it) }
        ?: CategoryEmojiHelper.encodeCustomEmoji(customEmoji)
        ?: preservedIconKey
    val previewEmoji = CategoryEmojiHelper.emojiFor(
        name = name.ifBlank { "Category" },
        parentName = parentName,
        isIncome = isIncome,
        iconKey = resolvedEditorIconKey
    )
    val selectedColor = Color(selectedColorHex)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = cs.surfacePrimary,
            border = BorderStroke(1.dp, cs.borderPrimary),
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 720.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = when {
                            initialCategory != null -> "Edit Category"
                            isSubcategory -> "Add Subcategory"
                            else -> "Add Category"
                        },
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Title1.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (onDelete != null) {
                            IconButton(onClick = onDelete) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Delete category",
                                    tint = CoreColors.Red500
                                )
                            }
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = cs.textSecondary)
                        }
                    }
                }

                // Expense / Income segmented toggle
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = cs.surfaceSecondary,
                    border = BorderStroke(1.dp, cs.borderPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(4.dp)) {
                        listOf(false to "Expense", true to "Income").forEach { (inc, label) ->
                            val selected = isIncome == inc
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) TactileVelocityTokens.royalBlueCta else Color.Transparent,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { isIncome = inc }
                            ) {
                                Row(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (inc) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                                        contentDescription = null,
                                        tint = if (selected) CoreColors.Grayscale00 else if (inc) CoreColors.Green500 else CoreColors.Red500,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = label,
                                        color = if (selected) CoreColors.Grayscale00 else cs.textSecondary,
                                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                // Emoji preview circle + Name input
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(selectedColor.copy(alpha = if (cs.isDark) 0.30f else 0.20f))
                            .border(2.dp, selectedColor, RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        CategoryIconBadge(
                            iconKey = resolvedEditorIconKey,
                            fallbackEmoji = previewEmoji,
                            categoryName = name.trim().ifBlank { null },
                            isIncome = isIncome,
                            size = 52.dp,
                            emojiFontSize = LedgeKitTextStyles.Heading4.fontSize
                        )
                    }
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Category Name") },
                        placeholder = { Text("e.g. Groceries, Fruits, Salon") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                        colors = ledgeKitOutlinedTextFieldColors()
                    )
                }

                // Color swatch picker
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Badge Color",
                        color = cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(CategoryEmojiHelper.CURATED_CATEGORY_COLORS) { hex ->
                            val isSel = selectedColorHex == hex
                            val swatch = Color(hex)
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(swatch)
                                    .border(
                                        width = if (isSel) 3.dp else 1.dp,
                                        color = if (isSel) cs.textPrimary else swatch.copy(alpha = 0.4f),
                                        shape = CircleShape
                                    )
                                    .clickable { selectedColorHex = hex }
                            )
                        }
                    }
                }

                // Main Category vs Subcategory selector
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = cs.surfaceSecondary,
                    border = BorderStroke(1.dp, cs.borderPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (!isSubcategory) TactileVelocityTokens.royalBlueCta.copy(alpha = if (cs.isDark) 0.22f else 0.12f)
                                    else Color.Transparent
                                )
                                .clickable { isSubcategory = false }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Category,
                                contentDescription = null,
                                tint = if (!isSubcategory) TactileVelocityTokens.royalBlueCta else cs.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Main Category",
                                color = cs.textPrimary,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                fontWeight = if (!isSubcategory) FontWeight.SemiBold else FontWeight.Medium
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (isSubcategory) TactileVelocityTokens.royalBlueCta.copy(alpha = if (cs.isDark) 0.22f else 0.12f)
                                    else Color.Transparent
                                )
                                .clickable {
                                    if (matchingParents.isNotEmpty()) {
                                        isSubcategory = true
                                        if (selectedParentId == null) selectedParentId = matchingParents.first().id
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.SubdirectoryArrowRight,
                                contentDescription = null,
                                tint = if (isSubcategory) TactileVelocityTokens.royalBlueCta else cs.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (matchingParents.isEmpty()) "Subcategory (add a main category first)" else "Subcategory",
                                color = if (matchingParents.isEmpty()) cs.textTertiary else cs.textPrimary,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                fontWeight = if (isSubcategory) FontWeight.SemiBold else FontWeight.Medium
                            )
                        }
                    }
                }

                // Searchable 3D-icon Parent Category picker when Subcategory is selected
                if (isSubcategory && matchingParents.isNotEmpty()) {
                    var parentQuery by remember(initialCategory?.id, initialParentId) { mutableStateOf("") }
                    val selectedParent = matchingParents.firstOrNull { it.id == effectiveParentId }
                    val filteredParentChoices = remember(matchingParents, parentQuery, effectiveParentId) {
                        val q = parentQuery.trim().lowercase()
                        val matches = if (q.isEmpty()) {
                            matchingParents
                        } else {
                            matchingParents.filter { it.name.lowercase().contains(q) }
                        }
                        // Pin the currently selected parent first so preselection is always visible
                        matches.sortedWith(
                            compareByDescending<CategoryEntity> { it.id == effectiveParentId }
                                .thenBy { it.name.lowercase() }
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Parent Category",
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (selectedParent != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = TactileVelocityTokens.royalBlueCta.copy(alpha = if (cs.isDark) 0.22f else 0.10f),
                                border = BorderStroke(1.2.dp, TactileVelocityTokens.royalBlueCta.copy(alpha = 0.65f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CategoryIconBadge(
                                        iconKey = selectedParent.iconKey,
                                        fallbackEmoji = CategoryEmojiHelper.emojiFor(selectedParent),
                                        categoryName = selectedParent.name,
                                        isIncome = selectedParent.isIncome,
                                        size = 26.dp,
                                        emojiFontSize = LedgeKitTextStyles.Body3.fontSize
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Selected parent",
                                            color = cs.textSecondary,
                                            fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = selectedParent.name,
                                            color = cs.textPrimary,
                                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                        if (matchingParents.size >= 5) {
                            OutlinedTextField(
                                value = parentQuery,
                                onValueChange = { parentQuery = it },
                                placeholder = { Text("Search parent category...", fontSize = LedgeKitTextStyles.Caption5.fontSize) },
                                leadingIcon = {
                                    Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                trailingIcon = {
                                    if (parentQuery.isNotEmpty()) {
                                        IconButton(onClick = { parentQuery = "" }) {
                                            Icon(Icons.Default.Close, contentDescription = "Clear", modifier = Modifier.size(15.dp))
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth(),
                                colors = ledgeKitOutlinedTextFieldColors()
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = cs.surfaceSecondary,
                            border = BorderStroke(1.dp, cs.borderPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 176.dp)
                        ) {
                            if (filteredParentChoices.isEmpty()) {
                                Text(
                                    text = "No parent category matches \"$parentQuery\"",
                                    color = cs.textSecondary,
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    modifier = Modifier.padding(12.dp)
                                )
                            } else {
                                FlowRow(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .verticalScroll(rememberScrollState())
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    filteredParentChoices.forEach { p ->
                                        val isSel = effectiveParentId == p.id
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (isSel) TactileVelocityTokens.royalBlueCta else cs.surfacePrimary,
                                            border = BorderStroke(
                                                1.dp,
                                                if (isSel) TactileVelocityTokens.royalBlueCta else cs.borderPrimary
                                            ),
                                            modifier = Modifier.clickable {
                                                selectedParentId = p.id
                                                parentQuery = ""
                                            }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                CategoryIconBadge(
                                                    iconKey = p.iconKey,
                                                    fallbackEmoji = CategoryEmojiHelper.emojiFor(p),
                                                    categoryName = p.name,
                                                    isIncome = p.isIncome,
                                                    size = 18.dp,
                                                    emojiFontSize = LedgeKitTextStyles.Body6.fontSize
                                                )
                                                Text(
                                                    text = p.name,
                                                    color = if (isSel) CoreColors.Grayscale00 else cs.textPrimary,
                                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                                    fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                CategoryIconPickerSection(
                    categoryName = name,
                    parentName = parentName,
                    isIncome = isIncome,
                    selectedColor = selectedColor,
                    selectedPackIconId = selectedPackIconId,
                    customEmoji = customEmoji,
                    keyboardEmojiInput = keyboardEmojiInput,
                    onSelectPackIcon = { packId ->
                        selectedPackIconId = packId
                        customEmoji = ""
                        keyboardEmojiInput = ""
                    },
                    onSelectEmoji = { em ->
                        selectedPackIconId = null
                        customEmoji = em
                        keyboardEmojiInput = em
                    },
                    onResetAuto = {
                        selectedPackIconId = null
                        customEmoji = ""
                        keyboardEmojiInput = ""
                    }
                )

                Spacer(Modifier.height(2.dp))

                // Primary CTA
                val canSave = name.isNotBlank()
                Button(
                    onClick = {
                        if (canSave) {
                            onSave(
                                name.trim(),
                                effectiveParentId,
                                isIncome,
                                selectedColorHex,
                                resolvedEditorIconKey
                            )
                        }
                    },
                    enabled = canSave,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TactileVelocityTokens.royalBlueCta,
                        contentColor = CoreColors.Grayscale00
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text(
                        text = when {
                            !canSave -> "Set Name"
                            initialCategory == null -> "Add Category"
                            else -> "Save Changes"
                        },
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
