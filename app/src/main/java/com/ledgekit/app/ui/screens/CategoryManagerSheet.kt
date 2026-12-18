package com.ledgekit.app.ui.screens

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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ledgekit.app.data.CategoryEmojiHelper
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.viewmodel.FinanceUiState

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
    onOpenMergeDialog: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    var searchQuery by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf(CategoryTypeFilter.ALL) }
    var showEditor by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var preselectedParentId by remember { mutableStateOf<Long?>(null) }
    var preselectedIsIncome by remember { mutableStateOf(false) }

    val txCountByCategory = remember(state.transactions) {
        state.transactions.groupingBy { it.categoryId }.eachCount()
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

    val filteredParents = remember(parentCategories, subCategoriesByParent, searchQuery, typeFilter) {
        val q = searchQuery.trim().lowercase()
        parentCategories.filter { parent ->
            val typeOk = when (typeFilter) {
                CategoryTypeFilter.ALL -> true
                CategoryTypeFilter.EXPENSE -> !parent.isIncome
                CategoryTypeFilter.INCOME -> parent.isIncome
            }
            if (!typeOk) return@filter false
            if (q.isEmpty()) return@filter true
            val subs = subCategoriesByParent[parent.id].orEmpty()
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
                placeholder = { Text("Search categories...", fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search", modifier = Modifier.size(16.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f)
            )
            Surface(
                shape = RoundedCornerShape(14.dp),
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
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }

        // Filter pills + Merge Duplicate Categories
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CategoryTypeFilter.entries.forEach { f ->
                    FilterChip(
                        selected = typeFilter == f,
                        onClick = { typeFilter = f },
                        label = { Text(f.label, fontSize = 12.sp) }
                    )
                }
            }
            TextButton(
                onClick = onOpenMergeDialog,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.MergeType, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Merge", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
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
                    Text("No matching categories", fontWeight = FontWeight.Bold, color = cs.textPrimary)
                    Text(
                        "Tap + to add a main category or subcategory with custom emojis.",
                        fontSize = 12.sp,
                        color = cs.textSecondary
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 430.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredParents, key = { "cat_parent_${it.id}" }) { parent ->
                    val subs = subCategoriesByParent[parent.id].orEmpty()
                    val totalTxCount = (txCountByCategory[parent.id] ?: 0) +
                        subs.sumOf { txCountByCategory[it.id] ?: 0 }
                    val parentEmoji = CategoryEmojiHelper.emojiFor(parent)
                    val badgeColor = Color(parent.colorHex)

                    Surface(
                        shape = RoundedCornerShape(18.dp),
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
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(badgeColor.copy(alpha = if (cs.isDark) 0.28f else 0.18f))
                                        .border(1.5.dp, badgeColor.copy(alpha = 0.65f), CircleShape)
                                        .clickable {
                                            editingCategory = parent
                                            preselectedParentId = null
                                            preselectedIsIncome = parent.isIncome
                                            showEditor = true
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(text = parentEmoji, fontSize = 21.sp)
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = parent.name,
                                        color = cs.textPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${if (parent.isIncome) "Income" else "Expense"} • $totalTxCount ${if (totalTxCount == 1) "transaction" else "transactions"}",
                                        color = cs.textSecondary,
                                        fontSize = 12.sp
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
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = cs.surfacePrimary,
                                        border = BorderStroke(1.dp, cs.borderPrimary),
                                        modifier = Modifier.clickable {
                                            editingCategory = sub
                                            preselectedParentId = parent.id
                                            preselectedIsIncome = sub.isIncome
                                            showEditor = true
                                        }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(text = subEmoji, fontSize = 14.sp)
                                            Text(
                                                text = sub.name,
                                                color = cs.textPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(10.dp),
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
                                                fontSize = 12.sp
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
    var customEmoji by remember(initialCategory?.id) {
        mutableStateOf(CategoryEmojiHelper.extractCustomEmoji(initialCategory?.iconKey).orEmpty())
    }
    var keyboardEmojiInput by remember(initialCategory?.id) { mutableStateOf(customEmoji) }
    var selectedEmojiGroupIdx by remember { mutableIntStateOf(0) }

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
            it != "category" &&
            it != "subdirectory_arrow_right"
    }
    val previewEmoji = CategoryEmojiHelper.emojiFor(
        name = name.ifBlank { "Category" },
        parentName = parentName,
        isIncome = isIncome,
        iconKey = CategoryEmojiHelper.encodeCustomEmoji(customEmoji) ?: preservedIconKey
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
                        text = if (initialCategory == null) "Add Category" else "Edit Category",
                        color = cs.textPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (onDelete != null) {
                            IconButton(onClick = onDelete) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Delete category",
                                    tint = Color(0xFFEF4444)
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
                    shape = RoundedCornerShape(14.dp),
                    color = cs.surfaceSecondary,
                    border = BorderStroke(1.dp, cs.borderPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(4.dp)) {
                        listOf(false to "Expense", true to "Income").forEach { (inc, label) ->
                            val selected = isIncome == inc
                            Surface(
                                shape = RoundedCornerShape(11.dp),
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
                                        tint = if (selected) Color.White else if (inc) Color(0xFF22C55E) else Color(0xFFEF4444),
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = label,
                                        color = if (selected) Color.White else cs.textSecondary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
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
                            .clip(CircleShape)
                            .background(selectedColor.copy(alpha = if (cs.isDark) 0.30f else 0.20f))
                            .border(2.dp, selectedColor, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = previewEmoji, fontSize = 28.sp)
                    }
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Category Name") },
                        placeholder = { Text("e.g. Groceries, Fruits, Salon") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                }

                // Color swatch picker
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Badge Color",
                        color = cs.textSecondary,
                        fontSize = 12.sp,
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
                    shape = RoundedCornerShape(14.dp),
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
                                fontSize = 14.sp,
                                fontWeight = if (!isSubcategory) FontWeight.Bold else FontWeight.Medium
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
                                fontSize = 14.sp,
                                fontWeight = if (isSubcategory) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }

                // Parent picker when Subcategory is selected
                if (isSubcategory && matchingParents.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Parent Category",
                            color = cs.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(matchingParents, key = { "parent_pick_${it.id}" }) { p ->
                                val isSel = effectiveParentId == p.id
                                FilterChip(
                                    selected = isSel,
                                    onClick = { selectedParentId = p.id },
                                    label = {
                                        Text(
                                            text = "${CategoryEmojiHelper.emojiFor(p)} ${p.name}",
                                            fontSize = 12.sp
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                // Emoji Picker: Custom Mobile Keyboard Input + Curated Predefined Sets
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Category Emoji",
                            color = cs.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (customEmoji.isNotEmpty()) {
                            TextButton(
                                onClick = {
                                    customEmoji = ""
                                    keyboardEmojiInput = ""
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text("Reset Auto", fontSize = 11.sp)
                            }
                        }
                    }

                    // Mobile keyboard custom emoji field
                    OutlinedTextField(
                        value = keyboardEmojiInput,
                        onValueChange = { typed ->
                            val encoded = CategoryEmojiHelper.encodeCustomEmoji(typed)
                            val decoded = CategoryEmojiHelper.extractCustomEmoji(encoded).orEmpty()
                            keyboardEmojiInput = decoded
                            customEmoji = decoded
                        },
                        label = { Text("Use any emoji from mobile keyboard") },
                        placeholder = { Text("Tap here & pick emoji 😊") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Predefined emoji category tabs
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(CategoryEmojiHelper.PREDEFINED_EMOJI_GROUPS.indices.toList()) { idx ->
                            val groupName = CategoryEmojiHelper.PREDEFINED_EMOJI_GROUPS[idx].first
                            FilterChip(
                                selected = selectedEmojiGroupIdx == idx,
                                onClick = { selectedEmojiGroupIdx = idx },
                                label = { Text(groupName, fontSize = 11.sp) }
                            )
                        }
                    }

                    // Predefined emoji grid for active group
                    val emojis = CategoryEmojiHelper.PREDEFINED_EMOJI_GROUPS
                        .getOrElse(selectedEmojiGroupIdx) { CategoryEmojiHelper.PREDEFINED_EMOJI_GROUPS.first() }
                        .second
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        emojis.forEach { em ->
                            val isSel = customEmoji == em
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSel) selectedColor.copy(alpha = if (cs.isDark) 0.35f else 0.22f)
                                        else cs.surfaceSecondary
                                    )
                                    .border(
                                        width = if (isSel) 2.dp else 1.dp,
                                        color = if (isSel) selectedColor else cs.borderPrimary,
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        customEmoji = em
                                        keyboardEmojiInput = em
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(text = em, fontSize = 20.sp)
                            }
                        }
                    }
                }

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
                                CategoryEmojiHelper.encodeCustomEmoji(customEmoji)
                            )
                        }
                    },
                    enabled = canSave,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = TactileVelocityTokens.royalBlueCta,
                        contentColor = Color.White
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
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
