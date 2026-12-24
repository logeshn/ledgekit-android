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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import com.ledgekit.app.ui.components.LedgeKitModalDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.CategoryEmojiHelper
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.ui.components.CategoryIconBadge
import com.ledgekit.app.ui.theme.D3Colors
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.viewmodel.FinanceUiState
import java.util.Locale
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun CalendarCategoryFilterDialog(
    state: FinanceUiState,
    onSelectCategory: (Long?) -> Unit,
    onDismiss: () -> Unit,
    selectedCategoryId: Long? = null
) {
    val cs = LedgeKitDesign.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }

    val groupedCategories = remember(state.categories) {
        val byParent = state.categories.groupBy { it.parentCategoryId }
        val parents = byParent[null].orEmpty().sortedBy { it.name.lowercase(Locale.US) }
        val parentIds = parents.map { it.id }.toSet()
        val orphanSubs = state.categories
            .filter { it.parentCategoryId != null && it.parentCategoryId !in parentIds }
            .sortedBy { it.name.lowercase(Locale.US) }
        val groups = parents.map { parent ->
            parent to byParent[parent.id].orEmpty().sortedBy { it.name.lowercase(Locale.US) }
        }.toMutableList()
        orphanSubs.forEach { orphan -> groups.add(orphan to emptyList()) }
        groups
    }

    val filteredGroups = remember(groupedCategories, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.US)
        if (q.isEmpty()) {
            groupedCategories
        } else {
            groupedCategories.mapNotNull { (parent, subs) ->
                val parentMatches = parent.name.lowercase(Locale.US).contains(q)
                val matchedSubs = subs.filter { it.name.lowercase(Locale.US).contains(q) }
                when {
                    parentMatches -> parent to subs
                    matchedSubs.isNotEmpty() -> parent to matchedSubs
                    else -> null
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = cs.surfacePrimary,
        contentColor = cs.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = LedgeKitDesign.colors.borderTertiary) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Filter by Category",
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Title2.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Search or pick any category or subcategory",
                        color = cs.textTertiary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize
                    )
                }
                if (selectedCategoryId != null) {
                    TextButton(
                        onClick = {
                            onSelectCategory(null)
                            onDismiss()
                        },
                        colors = ledgeKitTextButtonColors(),
                        shape = LedgeKitButtonShape
                    ) {
                        Text("Clear", color = cs.actionPrimary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        "Search categories (e.g. Food, Dinner, Rent)...",
                        color = cs.textTertiary,
                        fontSize = LedgeKitTextStyles.Body6.fontSize
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = cs.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear search",
                                tint = cs.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = cs.surfaceSecondary,
                    unfocusedContainerColor = cs.surfaceSecondary,
                    focusedBorderColor = cs.actionPrimary,
                    unfocusedBorderColor = cs.borderPrimary,
                    focusedTextColor = cs.textPrimary,
                    unfocusedTextColor = cs.textPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 390.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "cf_all") {
                    val isAllSelected = selectedCategoryId == null
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isAllSelected) cs.actionPrimary.copy(alpha = 0.14f) else cs.surfaceSecondary,
                        border = BorderStroke(
                            1.dp,
                            if (isAllSelected) cs.actionPrimary else cs.borderPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                onSelectCategory(null)
                                onDismiss()
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 13.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "All Categories",
                                color = if (isAllSelected) cs.actionPrimary else cs.textPrimary,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (isAllSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = cs.actionPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                if (filteredGroups.isEmpty()) {
                    item(key = "cf_empty") {
                        Text(
                            text = "No matching categories found.",
                            color = cs.textTertiary,
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            modifier = Modifier.padding(vertical = 18.dp, horizontal = 4.dp)
                        )
                    }
                } else {
                    items(filteredGroups, key = { "cf_grp_${it.first.id}" }) { (parent, subs) ->
                        CategoryFilterGroupItem(
                            parent = parent,
                            subcategories = subs,
                            selectedCategoryId = selectedCategoryId,
                            onSelect = { id ->
                                onSelectCategory(id)
                                onDismiss()
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryFilterGroupItem(
    parent: CategoryEntity,
    subcategories: List<CategoryEntity>,
    selectedCategoryId: Long?,
    onSelect: (Long) -> Unit
) {
    val cs = LedgeKitDesign.colors
    val isParentSelected = selectedCategoryId == parent.id
    val parentEmoji = CategoryEmojiHelper.emojiFor(parent.name, null, parent.isIncome, parent.iconKey)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (isParentSelected) cs.actionPrimary.copy(alpha = 0.14f) else cs.surfaceSecondary,
            border = BorderStroke(
                1.dp,
                if (isParentSelected) cs.actionPrimary else cs.borderPrimary
            ),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { onSelect(parent.id) }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CategoryIconBadge(
                    iconKey = parent.iconKey,
                    fallbackEmoji = parentEmoji,
                    categoryName = parent.name,
                    isIncome = parent.isIncome,
                    size = 26.dp,
                    emojiFontSize = LedgeKitTextStyles.Body6.fontSize
                )
                Text(
                    text = parent.name,
                    color = if (isParentSelected) cs.actionPrimary else cs.textPrimary,
                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isParentSelected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Selected",
                        tint = cs.actionPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                } else if (subcategories.isNotEmpty()) {
                    Text(
                        text = "${subcategories.size} sub",
                        color = cs.textTertiary,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (subcategories.isNotEmpty()) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                subcategories.forEach { sub ->
                    val isSubSelected = selectedCategoryId == sub.id
                    val subEmoji = CategoryEmojiHelper.emojiFor(sub.name, parent.name, sub.isIncome, sub.iconKey)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSubSelected) cs.actionPrimary else cs.surfacePrimary,
                        border = BorderStroke(
                            1.dp,
                            if (isSubSelected) cs.actionPrimary else cs.borderPrimary
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelect(sub.id) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            CategoryIconBadge(
                                iconKey = sub.iconKey,
                                fallbackEmoji = subEmoji,
                                categoryName = sub.name,
                                parentName = parent.name,
                                isIncome = sub.isIncome,
                                size = 16.dp,
                                emojiFontSize = LedgeKitTextStyles.Caption5.fontSize
                            )
                            Text(
                                text = sub.name,
                                color = if (isSubSelected) CoreColors.Grayscale00 else cs.textPrimary,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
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
}

@Composable
internal fun CalendarBulkCategoryDialog(
    state: FinanceUiState,
    selectedCount: Int,
    onSelectCategory: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    LedgeKitModalDialog(
        containerColor = cs.surfacePrimary,
        titleContentColor = cs.textPrimary,
        textContentColor = cs.textSecondary,
        onDismissRequest = onDismiss,
        title = { Text("Move $selectedCount Transactions", fontWeight = FontWeight.SemiBold) },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 340.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(state.categories.sortedBy { state.categoryDisplayName(it.id) }, key = { "bc_${it.id}" }) { cat ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cs.surfaceSecondary,
                        border = BorderStroke(1.dp, cs.borderPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectCategory(cat.id) }
                    ) {
                        Text(
                            text = state.categoryDisplayName(cat.id),
                            color = cs.textPrimary,
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("Cancel", color = cs.actionPrimary) }
        }
    )
}

@Composable
internal fun CalendarBulkDeleteDialog(
    selectedCount: Int,
    onConfirmDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    LedgeKitModalDialog(
        containerColor = cs.surfacePrimary,
        titleContentColor = cs.textPrimary,
        textContentColor = cs.textSecondary,
        onDismissRequest = onDismiss,
        title = { Text("Delete $selectedCount Transactions?", fontWeight = FontWeight.SemiBold) },
        text = { Text("This will permanently remove the $selectedCount selected transactions from your ledger.") },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                colors = ButtonDefaults.buttonColors(containerColor = CoreColors.Red500),
                shape = LedgeKitButtonShape
            ) {
                Text("Delete All", color = CoreColors.Grayscale00)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("Cancel", color = cs.textSecondary) }
        }
    )
}

@Composable
internal fun InlinePeriodTabItem(
    title: String,
    subtitle: String?,
    isSelected: Boolean,
    hasActivity: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = title,
                color = if (isSelected) LedgeKitDesign.colors.textPrimary else LedgeKitDesign.colors.textTertiary,
                fontSize = LedgeKitTextStyles.Body6.fontSize,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1
            )
            if (hasActivity && !isSelected) {
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(D3Colors.SignalPrimary.copy(alpha = 0.65f))
                )
            }
        }
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                color = if (isSelected) D3Colors.SignalPrimary else LedgeKitDesign.colors.textTertiary,
                fontSize = LedgeKitTextStyles.MicroXs.fontSize,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
        Spacer(Modifier.height(1.dp))
        Box(
            modifier = Modifier
                .width(if (isSelected) 32.dp else 0.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(if (isSelected) D3Colors.SignalPrimary else Color.Transparent)
        )
    }
}
