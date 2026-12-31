package com.ledgekit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.CategoryIconPack
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.TxType
import com.ledgekit.app.ui.components.CategoryIconBadge
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitLetterSpacing
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.viewmodel.FinanceUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AddTransactionCategoryPicker(
    state: FinanceUiState,
    isIncome: Boolean,
    parentCats: List<CategoryEntity>,
    filteredCats: List<CategoryEntity>,
    categoryById: Map<Long, CategoryEntity>,
    selectedCategoryId: Long,
    categorySearch: String,
    onCategorySearchChange: (String) -> Unit,
    onPickCategory: (Long) -> Unit,
    onBack: () -> Unit,
    onAddCategory: ((String, Long?, Boolean, Long, String?, (Long) -> Unit) -> Unit)? = null,
    onUpdateCategory: ((CategoryEntity) -> Unit)? = null
) {
    val cs = LedgeKitDesign.colors
    val canvasBg = if (cs.isDark) cs.background else EditSheetPalette.CanvasLight
    val cardBg = if (cs.isDark) cs.surfacePrimary else CoreColors.Grayscale00
    val ink = if (cs.isDark) cs.textPrimary else EditSheetPalette.InkLight
    val muted = if (cs.isDark) cs.textSecondary else EditSheetPalette.MutedLight
    val chipIdleBg = if (cs.isDark) cs.surfaceSecondary else EditSheetPalette.CobaltSoftLight
    val fieldBorder = if (cs.isDark) cs.borderPrimary else EditSheetPalette.BorderLight

    val activeParentId = categoryById[selectedCategoryId]?.parentCategoryId ?: selectedCategoryId
    var expandedParentId by remember(activeParentId) { mutableStateOf<Long?>(activeParentId) }
    var showInlineCatEditor by remember { mutableStateOf(false) }
    var editingInlineCat by remember { mutableStateOf<CategoryEntity?>(null) }
    var preselectedInlineParentId by remember { mutableStateOf<Long?>(null) }

    val searchQ = categorySearch.trim()
    val childrenByParent = remember(filteredCats) {
        filteredCats.filter { it.parentCategoryId != null }.groupBy { it.parentCategoryId }
    }

    val recentCategories = remember(state.transactions, categoryById, isIncome) {
        val seen = LinkedHashSet<Long>()
        val result = mutableListOf<CategoryEntity>()
        state.transactions.asSequence()
            .filter { (it.type == TxType.INCOME) == isIncome && it.type != TxType.TRANSFER }
            .sortedByDescending { it.dateMillis }
            .forEach { tx ->
                if (seen.size < 6 && seen.add(tx.categoryId)) {
                    categoryById[tx.categoryId]?.let { result.add(it) }
                }
            }
        result
    }

    val matchingParents = remember(parentCats, childrenByParent, searchQ) {
        if (searchQ.isBlank()) {
            parentCats
        } else {
            parentCats.filter { p ->
                Money.relaxedSearchMatches(searchQ, p.name) ||
                    childrenByParent[p.id].orEmpty().any { c ->
                        Money.relaxedSearchMatches(searchQ, p.name, c.name)
                    }
            }
        }
    }

    val matchingSubcategories = remember(filteredCats, categoryById, searchQ) {
        if (searchQ.isBlank()) {
            emptyList()
        } else {
            filteredCats.filter { sc ->
                val pName = sc.parentCategoryId?.let { categoryById[it]?.name }.orEmpty()
                sc.parentCategoryId != null && Money.relaxedSearchMatches(searchQ, pName, sc.name)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBg)
    ) {
        // Top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.size(44.dp).clip(CircleShape)
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to transaction",
                    tint = ink
                )
            }
            Text(
                text = "Pick category",
                color = ink,
                fontSize = LedgeKitTextStyles.Title1.fontSize,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = LedgeKitLetterSpacing.Snug,
                modifier = Modifier.weight(1f)
            )
            if (onUpdateCategory != null && categoryById[selectedCategoryId] != null) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = chipIdleBg,
                    modifier = Modifier.clickable {
                        editingInlineCat = categoryById[selectedCategoryId]
                        preselectedInlineParentId = editingInlineCat?.parentCategoryId
                        showInlineCatEditor = true
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit category", tint = ink, modifier = Modifier.size(14.dp))
                        Text("Edit", color = ink, fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            if (onAddCategory != null) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = EditSheetPalette.Cobalt,
                    modifier = Modifier.clickable {
                        editingInlineCat = null
                        preselectedInlineParentId = null
                        showInlineCatEditor = true
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add category", tint = CoreColors.Grayscale00, modifier = Modifier.size(15.dp))
                        Text("New", color = CoreColors.Grayscale00, fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Search bar
            OutlinedTextField(
                value = categorySearch,
                onValueChange = onCategorySearchChange,
                placeholder = { Text("Search categories", color = muted, fontSize = LedgeKitTextStyles.Body6.fontSize) },
                singleLine = true,
                leadingIcon = {
                    Icon(
                        Icons.Default.Search,
                        contentDescription = null,
                        tint = muted,
                        modifier = Modifier.size(20.dp)
                    )
                },
                trailingIcon = {
                    if (categorySearch.isNotEmpty()) {
                        IconButton(onClick = { onCategorySearchChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search", tint = muted)
                        }
                    }
                },
                textStyle = TextStyle(fontSize = LedgeKitTextStyles.Body6.fontSize, color = ink),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = cardBg,
                    unfocusedContainerColor = cardBg,
                    focusedBorderColor = EditSheetPalette.Cobalt,
                    unfocusedBorderColor = fieldBorder,
                    focusedTextColor = ink,
                    unfocusedTextColor = ink
                ),
                modifier = Modifier.fillMaxWidth()
            )

            // Inline "+ Add <typed>" quick-create card with live 3D icon preview when search has no exact match
            val exactMatchExists = remember(filteredCats, searchQ) {
                searchQ.isNotBlank() && filteredCats.any { it.name.equals(searchQ, ignoreCase = true) }
            }
            if (onAddCategory != null && searchQ.isNotBlank() && !exactMatchExists) {
                val previewIconKey = remember(searchQ, isIncome) {
                    CategoryIconPack.encodePackIcon(
                        CategoryIconPack.resolveIconForCategory(searchQ, null, isIncome).id
                    )
                }
                val activeParentForSub = expandedParentId?.let { categoryById[it] }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = chipIdleBg,
                    border = BorderStroke(1.dp, EditSheetPalette.Cobalt.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onAddCategory(searchQ, null, isIncome, 0xFF2F66E8L, previewIconKey) { newId ->
                                        onCategorySearchChange("")
                                        onPickCategory(newId)
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CategoryIconBadge(
                                iconKey = previewIconKey,
                                fallbackEmoji = "🏷️",
                                categoryName = searchQ,
                                isIncome = isIncome,
                                size = 30.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "+ Add \"$searchQ\" as new category",
                                    color = EditSheetPalette.Cobalt,
                                    fontSize = LedgeKitTextStyles.Caption3.fontSize,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Saves everywhere with 3D icon & selects it",
                                    color = muted,
                                    fontSize = LedgeKitTextStyles.Micro.fontSize
                                )
                            }
                        }
                        if (activeParentForSub != null && activeParentForSub.parentCategoryId == null) {
                            val subPreviewIconKey = CategoryIconPack.encodePackIcon(
                                CategoryIconPack.resolveIconForCategory(searchQ, activeParentForSub.name, isIncome).id
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = cardBg,
                                border = BorderStroke(1.dp, fieldBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onAddCategory(searchQ, activeParentForSub.id, isIncome, activeParentForSub.colorHex, subPreviewIconKey) { newId ->
                                            onCategorySearchChange("")
                                            onPickCategory(newId)
                                        }
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CategoryIconBadge(
                                        iconKey = subPreviewIconKey,
                                        fallbackEmoji = "🏷️",
                                        categoryName = searchQ,
                                        parentName = activeParentForSub.name,
                                        isIncome = isIncome,
                                        size = 22.dp
                                    )
                                    Text(
                                        text = "+ Add \"$searchQ\" under ${activeParentForSub.name}",
                                        color = ink,
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Recent categories
            if (searchQ.isBlank() && recentCategories.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "RECENT",
                        color = muted,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = LedgeKitLetterSpacing.Wide
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        recentCategories.forEach { cat ->
                            val isSelected = cat.id == selectedCategoryId
                            val pName = cat.parentCategoryId?.let { categoryById[it]?.name }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) EditSheetPalette.Cobalt else cardBg,
                                border = if (cs.isDark && !isSelected) BorderStroke(1.dp, cs.borderPrimary) else null,
                                shadowElevation = if (cs.isDark || isSelected) 0.dp else 1.dp,
                                modifier = Modifier
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onPickCategory(cat.id) }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(start = 10.dp, end = 14.dp)
                                ) {
                                    CategoryIconBadge(
                                        iconKey = cat.iconKey,
                                        fallbackEmoji = state.categoryEmoji(cat.id),
                                        size = 22.dp,
                                        emojiFontSize = LedgeKitTextStyles.Body6.fontSize,
                                        categoryName = cat.name,
                                        parentName = pName,
                                        isIncome = cat.isIncome
                                    )
                                    Text(
                                        text = cat.name,
                                        color = if (isSelected) CoreColors.Grayscale00 else ink,
                                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Direct subcategory search matches
            if (searchQ.isNotBlank() && matchingSubcategories.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "MATCHING SUBCATEGORIES",
                        color = muted,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = LedgeKitLetterSpacing.Wide
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        matchingSubcategories.forEach { sc ->
                            val isSelected = sc.id == selectedCategoryId
                            val pName = sc.parentCategoryId?.let { categoryById[it]?.name }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) EditSheetPalette.Cobalt else cardBg,
                                border = if (cs.isDark && !isSelected) BorderStroke(1.dp, cs.borderPrimary) else null,
                                shadowElevation = if (cs.isDark || isSelected) 0.dp else 1.dp,
                                modifier = Modifier
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable { onPickCategory(sc.id) }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(start = 10.dp, end = 14.dp)
                                ) {
                                    CategoryIconBadge(
                                        iconKey = sc.iconKey,
                                        fallbackEmoji = state.categoryEmoji(sc.id),
                                        size = 22.dp,
                                        emojiFontSize = LedgeKitTextStyles.Body6.fontSize,
                                        categoryName = sc.name,
                                        parentName = pName,
                                        isIncome = sc.isIncome
                                    )
                                    Text(
                                        text = if (pName != null) "$pName › ${sc.name}" else sc.name,
                                        color = if (isSelected) CoreColors.Grayscale00 else ink,
                                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // All categories accordion
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "ALL CATEGORIES",
                    color = muted,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = LedgeKitLetterSpacing.Wide
                )
                matchingParents.forEach { parent ->
                    val kids = childrenByParent[parent.id].orEmpty()
                    val isExpanded = if (searchQ.isNotBlank()) kids.isNotEmpty() else expandedParentId == parent.id
                    val containsSelection = selectedCategoryId == parent.id ||
                        categoryById[selectedCategoryId]?.parentCategoryId == parent.id
                    val highlightRing = isExpanded || containsSelection
                    val badgeBg = if (highlightRing) {
                        if (cs.isDark) EditSheetPalette.Cobalt.copy(alpha = 0.24f) else EditSheetPalette.CobaltBadgeLight
                    } else {
                        if (cs.isDark) cs.surfaceSecondary else EditSheetPalette.CanvasLight
                    }

                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = cardBg,
                        border = when {
                            highlightRing -> BorderStroke(2.dp, EditSheetPalette.Cobalt)
                            cs.isDark -> BorderStroke(1.dp, cs.borderPrimary)
                            else -> null
                        },
                        shadowElevation = if (cs.isDark || highlightRing) 0.dp else 1.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        if (kids.isEmpty()) {
                                            onPickCategory(parent.id)
                                        } else {
                                            expandedParentId = if (expandedParentId == parent.id) null else parent.id
                                        }
                                    },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(badgeBg)
                                ) {
                                    CategoryIconBadge(
                                        iconKey = parent.iconKey,
                                        fallbackEmoji = state.categoryEmoji(parent.id),
                                        size = 34.dp,
                                        emojiFontSize = LedgeKitTextStyles.Heading5.fontSize,
                                        categoryName = parent.name,
                                        parentName = null,
                                        isIncome = parent.isIncome
                                    )
                                }
                                Text(
                                    text = parent.name,
                                    color = ink,
                                    fontSize = LedgeKitTextStyles.Body3.fontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (kids.isNotEmpty()) {
                                    Icon(
                                        imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                        contentDescription = if (isExpanded) "Collapse" else "Expand",
                                        tint = muted,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else if (selectedCategoryId == parent.id) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = EditSheetPalette.Cobalt,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            if (isExpanded && kids.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    // Allow selecting the parent category directly
                                    val parentSelected = selectedCategoryId == parent.id
                                    CategorySubChip(
                                        label = "General",
                                        iconKey = null,
                                        fallbackEmoji = "",
                                        categoryName = parent.name,
                                        parentName = null,
                                        isIncome = parent.isIncome,
                                        selected = parentSelected,
                                        idleBg = chipIdleBg,
                                        idleFg = ink,
                                        onClick = { onPickCategory(parent.id) }
                                    )
                                    kids.forEach { child ->
                                        CategorySubChip(
                                            label = child.name,
                                            iconKey = child.iconKey,
                                            fallbackEmoji = state.categoryEmoji(child.id),
                                            categoryName = child.name,
                                            parentName = parent.name,
                                            isIncome = child.isIncome,
                                            selected = selectedCategoryId == child.id,
                                            idleBg = chipIdleBg,
                                            idleFg = ink,
                                            onClick = { onPickCategory(child.id) }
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

    if (showInlineCatEditor) {
        AddEditCategoryDialog(
            initialCategory = editingInlineCat,
            initialParentId = editingInlineCat?.parentCategoryId ?: preselectedInlineParentId,
            initialIsIncome = editingInlineCat?.isIncome ?: isIncome,
            parentCategories = parentCats.filter { it.id != editingInlineCat?.id },
            onSave = { name, parentId, isIncFlag, colorHex, iconKey ->
                val existing = editingInlineCat
                if (existing != null && onUpdateCategory != null) {
                    onUpdateCategory(
                        existing.copy(
                            name = name,
                            parentCategoryId = parentId,
                            isIncome = isIncFlag,
                            colorHex = colorHex,
                            iconKey = iconKey ?: existing.iconKey
                        )
                    )
                } else if (onAddCategory != null) {
                    onAddCategory(name, parentId, isIncFlag, colorHex, iconKey) { newId ->
                        onPickCategory(newId)
                    }
                }
                showInlineCatEditor = false
            },
            onDismiss = { showInlineCatEditor = false }
        )
    }
}

@Composable
private fun CategorySubChip(
    label: String,
    iconKey: String?,
    fallbackEmoji: String,
    categoryName: String,
    parentName: String?,
    isIncome: Boolean,
    selected: Boolean,
    idleBg: Color,
    idleFg: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) EditSheetPalette.Cobalt else idleBg,
        modifier = Modifier
            .height(40.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 12.dp)
        ) {
            if (selected) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = null,
                    tint = CoreColors.Grayscale00,
                    modifier = Modifier.size(15.dp)
                )
            } else if (iconKey != null) {
                CategoryIconBadge(
                    iconKey = iconKey,
                    fallbackEmoji = fallbackEmoji,
                    size = 20.dp,
                    emojiFontSize = LedgeKitTextStyles.Body6.fontSize,
                    categoryName = categoryName,
                    parentName = parentName,
                    isIncome = isIncome
                )
            }
            Text(
                text = label,
                color = if (selected) CoreColors.Grayscale00 else idleFg,
                fontSize = LedgeKitTextStyles.Body6.fontSize,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
