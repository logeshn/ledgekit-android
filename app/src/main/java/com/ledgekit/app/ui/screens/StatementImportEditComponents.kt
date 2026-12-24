package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.components.ledgeKitOutlinedTextFieldColors

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.CategoryEmojiHelper
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.ui.components.CategoryIconBadge
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles

internal const val MAX_STATEMENT_NOTE_LENGTH = 200
private val QUICK_NOTE_TAGS = listOf("Reimbursable", "Shared bill", "Gift")

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StatementCategoryPickerSection(
    selectedCategory: CategoryEntity?,
    activeParent: CategoryEntity?,
    activeParentName: String,
    activeSubLabel: String,
    autoMatchedFromTitle: Boolean,
    categoryPickerOpen: Boolean,
    categorySearch: String,
    searchResults: List<CategoryEntity>,
    parentCategories: List<CategoryEntity>,
    subCategoriesForParent: List<CategoryEntity>,
    matchingCategories: List<CategoryEntity>,
    categoryById: Map<Long, CategoryEntity>,
    onToggleOpen: () -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectCategory: (Long, Boolean) -> Unit
) {
    val cs = LedgeKitDesign.colors
    val chevronRotation by animateFloatAsState(
        targetValue = if (categoryPickerOpen) 180f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "catChevron"
    )
    val searchQ = categorySearch.trim()
    val heroCat = selectedCategory ?: activeParent

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Category",
                color = cs.textSecondary,
                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                fontWeight = FontWeight.SemiBold
            )
            if (autoMatchedFromTitle) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = cs.actionPrimary.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = "Loaded from title",
                        color = cs.textInfo,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }

        // Collapsible Category Summary Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = cs.surfacePrimary,
            border = BorderStroke(
                width = 1.5.dp,
                color = if (categoryPickerOpen) cs.actionPrimary else cs.borderPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleOpen)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = cs.surfaceSecondary,
                    border = BorderStroke(1.dp, cs.borderPrimary),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (heroCat != null) {
                            CategoryIconBadge(
                                iconKey = heroCat.iconKey,
                                fallbackEmoji = CategoryEmojiHelper.emojiFor(heroCat),
                                size = 32.dp,
                                emojiFontSize = LedgeKitTextStyles.Title1.fontSize,
                                categoryName = heroCat.name,
                                parentName = activeParentName.takeIf { heroCat.parentCategoryId != null },
                                isIncome = heroCat.isIncome
                            )
                        }
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeParentName.ifBlank { heroCat?.name ?: "Select category" },
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = activeSubLabel,
                        color = cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (categoryPickerOpen) "Done" else "Change",
                        color = cs.textInfo,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Icon(
                        Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = cs.textInfo,
                        modifier = Modifier
                            .size(18.dp)
                            .rotate(chevronRotation)
                    )
                }
            }
        }

        // Expandable Inline Category Picker Drawer
        AnimatedVisibility(
            visible = categoryPickerOpen,
            enter = expandVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(160)) + fadeOut(tween(140))
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = cs.surfaceSecondary,
                border = BorderStroke(1.dp, cs.borderPrimary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = categorySearch,
                        onValueChange = onSearchChange,
                        placeholder = { Text("Search category or subcategory…", fontSize = LedgeKitTextStyles.Body6.fontSize) },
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
                                    onClick = { onSearchChange("") },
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
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                        colors = ledgeKitOutlinedTextFieldColors()
                    )

                    if (searchQ.isNotBlank()) {
                        if (searchResults.isEmpty()) {
                            Text(
                                text = "No category matches \"$searchQ\".",
                                color = cs.textSecondary,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                searchResults.forEach { hit ->
                                    val pName = hit.parentCategoryId?.let { categoryById[it]?.name }
                                    StatementCategorySearchResultRow(
                                        category = hit,
                                        parentName = pName,
                                        selected = selectedCategory?.id == hit.id,
                                        onClick = { onSelectCategory(hit.id, true) }
                                    )
                                }
                            }
                        }
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            parentCategories.forEach { parent ->
                                val isSelParent = selectedCategory?.id == parent.id ||
                                    selectedCategory?.parentCategoryId == parent.id
                                val hasChildren = matchingCategories.any { it.parentCategoryId == parent.id }
                                StatementCategoryIconChip(
                                    category = parent,
                                    parentName = null,
                                    label = parent.name,
                                    selected = isSelParent,
                                    onClick = { onSelectCategory(parent.id, !hasChildren) }
                                )
                            }
                        }

                        if (subCategoriesForParent.isNotEmpty() && activeParent != null) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = "Subcategory of $activeParentName",
                                    color = cs.textSecondary,
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    StatementCategoryIconChip(
                                        category = activeParent,
                                        parentName = null,
                                        label = "General ($activeParentName)",
                                        selected = selectedCategory?.id == activeParent.id,
                                        onClick = { onSelectCategory(activeParent.id, true) }
                                    )
                                    subCategoriesForParent.forEach { sub ->
                                        StatementCategoryIconChip(
                                            category = sub,
                                            parentName = activeParentName,
                                            label = sub.name,
                                            selected = selectedCategory?.id == sub.id,
                                            onClick = { onSelectCategory(sub.id, true) }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StatementNotesSection(
    note: String,
    provenanceText: String,
    onNoteChange: (String) -> Unit
) {
    val cs = LedgeKitDesign.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Notes",
                color = cs.textSecondary,
                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "${note.length} / $MAX_STATEMENT_NOTE_LENGTH",
                color = cs.textTertiary,
                fontSize = LedgeKitTextStyles.Caption5.fontSize
            )
        }
        OutlinedTextField(
            value = note,
            onValueChange = { onNoteChange(it.take(MAX_STATEMENT_NOTE_LENGTH)) },
            placeholder = { Text("Add a note, such as what this was for", fontSize = LedgeKitTextStyles.Body6.fontSize) },
            minLines = 3,
            maxLines = 5,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
            colors = ledgeKitOutlinedTextFieldColors()
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            StatementQuickNoteChip(
                label = "Use statement text",
                isDocument = true,
                onClick = { onNoteChange(provenanceText.take(MAX_STATEMENT_NOTE_LENGTH)) }
            )
            QUICK_NOTE_TAGS.forEach { tag ->
                StatementQuickNoteChip(
                    label = tag,
                    isDocument = false,
                    onClick = {
                        val cur = note.trim()
                        if (!cur.contains(tag, ignoreCase = true)) {
                            val next = if (cur.isEmpty()) tag else "$cur, $tag"
                            onNoteChange(next.take(MAX_STATEMENT_NOTE_LENGTH))
                        }
                    }
                )
            }
        }
    }
}

@Composable
internal fun StatementAccountChip(
    name: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) cs.actionPrimary.copy(alpha = 0.14f) else cs.surfacePrimary,
        border = BorderStroke(
            width = 1.5.dp,
            color = if (selected) cs.actionPrimary else cs.borderPrimary
        ),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(start = 7.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (selected) cs.surfacePrimary else cs.surfaceSecondary,
                modifier = Modifier.size(26.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    CategoryIconBadge(
                        iconKey = null,
                        fallbackEmoji = "💼",
                        size = 20.dp,
                        emojiFontSize = LedgeKitTextStyles.Body6.fontSize,
                        categoryName = name,
                        isIncome = false
                    )
                }
            }
            Text(
                text = name,
                color = if (selected) cs.textInfo else cs.textPrimary,
                fontSize = LedgeKitTextStyles.Body6.fontSize,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun StatementCategoryIconChip(
    category: CategoryEntity,
    parentName: String?,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) cs.actionPrimary.copy(alpha = 0.14f) else cs.surfacePrimary,
        border = BorderStroke(
            width = 1.5.dp,
            color = if (selected) cs.actionPrimary else cs.borderPrimary
        ),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(start = 7.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (selected) cs.surfacePrimary else cs.surfaceSecondary,
                modifier = Modifier.size(26.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    CategoryIconBadge(
                        iconKey = category.iconKey,
                        fallbackEmoji = CategoryEmojiHelper.emojiFor(category),
                        size = 20.dp,
                        emojiFontSize = LedgeKitTextStyles.Body6.fontSize,
                        categoryName = category.name,
                        parentName = parentName,
                        isIncome = category.isIncome
                    )
                }
            }
            Text(
                text = label,
                color = if (selected) cs.textInfo else cs.textPrimary,
                fontSize = LedgeKitTextStyles.Body6.fontSize,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StatementCategorySearchResultRow(
    category: CategoryEntity,
    parentName: String?,
    selected: Boolean,
    onClick: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) cs.actionPrimary.copy(alpha = 0.14f) else Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = cs.surfacePrimary,
                border = BorderStroke(1.dp, cs.borderPrimary),
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    CategoryIconBadge(
                        iconKey = category.iconKey,
                        fallbackEmoji = CategoryEmojiHelper.emojiFor(category),
                        size = 26.dp,
                        emojiFontSize = LedgeKitTextStyles.Body3.fontSize,
                        categoryName = category.name,
                        parentName = parentName,
                        isIncome = category.isIncome
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = category.name,
                    color = cs.textPrimary,
                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!parentName.isNullOrBlank()) {
                    Text(
                        text = "in $parentName",
                        color = cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun StatementQuickNoteChip(
    label: String,
    isDocument: Boolean,
    onClick: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.2.dp, cs.borderPrimary),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = if (isDocument) Icons.Default.Description else Icons.Default.Add,
                contentDescription = null,
                tint = cs.textSecondary,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                color = cs.textSecondary,
                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
