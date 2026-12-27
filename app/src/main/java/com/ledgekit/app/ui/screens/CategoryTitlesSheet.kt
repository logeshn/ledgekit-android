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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ledgekit.app.data.CategoryEmojiHelper
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.CategoryTitleAnalytics
import com.ledgekit.app.data.CategoryTitleItem
import com.ledgekit.app.data.Money
import com.ledgekit.app.ui.components.CategoryIconBadge
import com.ledgekit.app.ui.components.LedgeKitButtonShape
import com.ledgekit.app.ui.components.LedgeKitInputShape
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.components.ledgeKitOutlinedButtonColors
import com.ledgekit.app.ui.components.ledgeKitOutlinedTextFieldColors
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class CategoryTitleSort(val label: String) {
    MOST_USED("Most used"),
    HIGHEST_SPEND("Highest spend"),
    ALPHABETICAL("A–Z"),
    RECENT("Latest")
}

@Composable
internal fun CategoryTitlesDialog(
    category: CategoryEntity,
    parentName: String?,
    titles: List<CategoryTitleItem>,
    currencySymbol: String,
    onRenameOrMergeTitles: (sourceTitles: Set<String>, targetTitle: String) -> Unit,
    onAddTitle: (String) -> Unit,
    onEditCategoryDetails: () -> Unit,
    onDismiss: () -> Unit,
    wrapInDialog: Boolean = true
) {
    val cs = LedgeKitDesign.colors
    var searchQuery by remember { mutableStateOf("") }
    var activeSort by remember { mutableStateOf(CategoryTitleSort.MOST_USED) }
    var selectMode by remember { mutableStateOf(false) }
    var selectedTitles by remember { mutableStateOf(emptySet<String>()) }
    var editingItem by remember { mutableStateOf<CategoryTitleItem?>(null) }
    var editPrefill by remember { mutableStateOf<String?>(null) }
    var mergeInitialSelection by remember { mutableStateOf<Set<String>?>(null) }
    var showAddTitleDialog by remember { mutableStateOf(false) }

    val dateFmt = remember { SimpleDateFormat("dd MMM yy", Locale.US) }
    val hints = remember(titles) { CategoryTitleAnalytics.detectCleanupHints(titles) }
    val filteredTitles = remember(titles, searchQuery, activeSort) {
        val q = searchQuery.trim().lowercase()
        val matching = if (q.isEmpty()) titles else titles.filter { it.title.lowercase().contains(q) }
        when (activeSort) {
            CategoryTitleSort.MOST_USED -> matching.sortedWith(
                compareByDescending<CategoryTitleItem> { it.txCount }.thenByDescending { it.totalPaise }
            )
            CategoryTitleSort.HIGHEST_SPEND -> matching.sortedByDescending { it.totalPaise }
            CategoryTitleSort.ALPHABETICAL -> matching.sortedBy { it.title.lowercase() }
            CategoryTitleSort.RECENT -> matching.sortedByDescending { it.lastDateMillis ?: 0L }
        }
    }

    val totalTx = remember(titles) { titles.sumOf { it.txCount } }
    val totalPaise = remember(titles) { titles.sumOf { it.totalPaise } }
    val badgeColor = Color(category.colorHex)
    val fallbackEmoji = CategoryEmojiHelper.emojiFor(category, parentName)

    val sheetContent: @Composable () -> Unit = {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = cs.surfacePrimary,
            border = BorderStroke(1.dp, cs.borderPrimary),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header with 3D CategoryIconBadge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(badgeColor.copy(alpha = if (cs.isDark) 0.28f else 0.16f))
                            .border(1.5.dp, badgeColor.copy(alpha = 0.6f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        CategoryIconBadge(
                            iconKey = category.iconKey,
                            fallbackEmoji = fallbackEmoji,
                            categoryName = category.name,
                            parentName = parentName,
                            isIncome = category.isIncome,
                            size = 38.dp,
                            emojiFontSize = LedgeKitTextStyles.Title1.fontSize
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = category.name,
                            color = cs.textPrimary,
                            fontSize = LedgeKitTextStyles.Title2.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${titles.size} titles · $totalTx txns · ${formatINR(Money.fromPaise(totalPaise), currencySymbol)}",
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onEditCategoryDetails, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit category details",
                            tint = cs.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = cs.textSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                // Smart cleanup suggestion banner
                val topHint = hints.firstOrNull()
                if (topHint != null && !selectMode) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = CoreColors.Yellow100.copy(alpha = if (cs.isDark) 0.16f else 1f),
                        border = BorderStroke(1.dp, CoreColors.Yellow700.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = topHint.label,
                                color = if (cs.isDark) CoreColors.Yellow300 else CoreColors.Yellow700,
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            TextButton(
                                onClick = {
                                    if (topHint.isMerge) {
                                        mergeInitialSelection = topHint.sourceTitles.toSet()
                                    } else {
                                        val match = titles.firstOrNull { it.title == topHint.sourceTitles.firstOrNull() }
                                        if (match != null) {
                                            editingItem = match
                                            editPrefill = topHint.suggestedTitle
                                        }
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                colors = ledgeKitTextButtonColors(),
                                shape = LedgeKitButtonShape
                            ) {
                                Text(
                                    text = if (topHint.isMerge) "Merge pair" else "Quick fix",
                                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // Search bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = "Search titles in ${category.name}...",
                            fontSize = LedgeKitTextStyles.Caption5.fontSize
                        )
                    },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(17.dp))
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = LedgeKitInputShape,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ledgeKitOutlinedTextFieldColors()
                )

                // Sort + Add Title + Merge Mode toolbar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val nextSort = CategoryTitleSort.entries[
                        (activeSort.ordinal + 1) % CategoryTitleSort.entries.size
                    ]
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = cs.surfaceSecondary,
                        border = BorderStroke(1.dp, cs.borderPrimary),
                        modifier = Modifier.clickable { activeSort = nextSort }
                    ) {
                        Text(
                            text = "Sort: ${activeSort.label}",
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (titles.size >= 2) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (selectMode) TactileVelocityTokens.royalBlueCta else cs.surfaceSecondary,
                                border = BorderStroke(1.dp, if (selectMode) TactileVelocityTokens.royalBlueCta else cs.borderPrimary),
                                modifier = Modifier.clickable {
                                    selectMode = !selectMode
                                    if (!selectMode) selectedTitles = emptySet()
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.MergeType,
                                        contentDescription = null,
                                        tint = if (selectMode) CoreColors.Grayscale00 else cs.textPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (selectMode) "Done" else "Merge",
                                        color = if (selectMode) CoreColors.Grayscale00 else cs.textPrimary,
                                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = TactileVelocityTokens.royalBlueCta,
                            modifier = Modifier.clickable { showAddTitleDialog = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    tint = CoreColors.Grayscale00,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Add title",
                                    color = CoreColors.Grayscale00,
                                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = cs.borderPrimary, thickness = 1.dp)

                // Associated Titles List
                if (filteredTitles.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = cs.surfaceSecondary,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (titles.isEmpty()) {
                                "No titles under ${category.name} yet. Tap + Add title to save a reusable title."
                            } else {
                                "No titles match \"$searchQuery\"."
                            },
                            color = cs.textSecondary,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredTitles, key = { "cat_title_${it.title}" }) { item ->
                            val isSelected = item.title in selectedTitles
                            CategoryTitleRowCard(
                                item = item,
                                currencySymbol = currencySymbol,
                                dateFmt = dateFmt,
                                selectMode = selectMode,
                                isSelected = isSelected,
                                onToggleSelect = {
                                    selectedTitles = if (isSelected) {
                                        selectedTitles - item.title
                                    } else {
                                        selectedTitles + item.title
                                    }
                                },
                                onEdit = {
                                    editingItem = item
                                    editPrefill = null
                                },
                                onMerge = { mergeInitialSelection = setOf(item.title) }
                            )
                        }
                    }
                }

                // Sticky multi-select merge action bar
                if (selectMode && selectedTitles.size >= 2) {
                    val chosenTx = titles.filter { it.title in selectedTitles }.sumOf { it.txCount }
                    Button(
                        onClick = { mergeInitialSelection = selectedTitles },
                        shape = LedgeKitButtonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TactileVelocityTokens.royalBlueCta,
                            contentColor = CoreColors.Grayscale00
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.MergeType, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Merge ${selectedTitles.size} titles ($chosenTx txns)",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize
                        )
                    }
                }
            }
        }
    }

    ModalHost(
        wrapInDialog = wrapInDialog,
        usePlatformDefaultWidth = false,
        onDismiss = onDismiss,
        content = sheetContent
    )

    // Rename / Edit single title modal
    editingItem?.let { item ->
        EditCategoryTitleDialog(
            categoryName = category.name,
            item = item,
            allTitles = titles,
            currencySymbol = currencySymbol,
            prefill = editPrefill,
            onConfirm = { nextName ->
                onRenameOrMergeTitles(setOf(item.title), nextName)
                editingItem = null
                editPrefill = null
            },
            onDismiss = {
                editingItem = null
                editPrefill = null
            },
            wrapInDialog = wrapInDialog
        )
    }

    // Merge 2+ titles modal
    mergeInitialSelection?.let { initial ->
        MergeCategoryTitlesDialog(
            categoryName = category.name,
            allTitles = titles,
            initialSelected = initial,
            currencySymbol = currencySymbol,
            onConfirm = { sourceSet, target ->
                onRenameOrMergeTitles(sourceSet, target)
                mergeInitialSelection = null
                selectMode = false
                selectedTitles = emptySet()
            },
            onDismiss = { mergeInitialSelection = null },
            wrapInDialog = wrapInDialog
        )
    }

    // Add saved title modal
    if (showAddTitleDialog) {
        AddCategoryTitleDialog(
            categoryName = category.name,
            onConfirm = { title ->
                onAddTitle(title)
                showAddTitleDialog = false
            },
            onDismiss = { showAddTitleDialog = false },
            wrapInDialog = wrapInDialog
        )
    }
}

@Composable
private fun CategoryTitleRowCard(
    item: CategoryTitleItem,
    currencySymbol: String,
    dateFmt: SimpleDateFormat,
    selectMode: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onEdit: () -> Unit,
    onMerge: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) TactileVelocityTokens.royalBlueCta.copy(alpha = 0.12f) else cs.surfaceSecondary,
        border = BorderStroke(
            1.dp,
            if (isSelected) TactileVelocityTokens.royalBlueCta else cs.borderPrimary
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = selectMode, onClick = onToggleSelect)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (selectMode) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isSelected) TactileVelocityTokens.royalBlueCta else cs.surfacePrimary)
                        .border(
                            1.5.dp,
                            if (isSelected) TactileVelocityTokens.royalBlueCta else cs.borderPrimary,
                            RoundedCornerShape(6.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = CoreColors.Grayscale00,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = item.title,
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (item.txCount == 0) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(CoreColors.Green100)
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "Saved",
                                color = CoreColors.Green700,
                                fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                val datePart = item.lastDateMillis?.let { dateFmt.format(Date(it)) } ?: "Auto-title rule"
                val txWord = if (item.txCount == 1) "txn" else "txns"
                Text(
                    text = "${item.txCount} $txWord · ${formatINR(Money.fromPaise(item.totalPaise), currencySymbol)} · $datePart",
                    color = cs.textSecondary,
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (!selectMode) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = cs.surfacePrimary,
                        border = BorderStroke(1.dp, cs.borderPrimary),
                        modifier = Modifier.clickable(onClick = onEdit)
                    ) {
                        Text(
                            text = "Edit",
                            color = cs.textPrimary,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = cs.surfacePrimary,
                        border = BorderStroke(1.dp, cs.borderPrimary),
                        modifier = Modifier.clickable(onClick = onMerge)
                    ) {
                        Text(
                            text = "Merge",
                            color = TactileVelocityTokens.royalBlueCta,
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditCategoryTitleDialog(
    categoryName: String,
    item: CategoryTitleItem,
    allTitles: List<CategoryTitleItem>,
    currencySymbol: String,
    prefill: String?,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    wrapInDialog: Boolean = true
) {
    val cs = LedgeKitDesign.colors
    var text by remember(item.title, prefill) { mutableStateOf(prefill ?: item.title) }
    val trimmed = text.trim()
    val collision = remember(trimmed, allTitles, item.title) {
        if (trimmed.isEmpty()) null
        else allTitles.firstOrNull {
            !it.title.equals(item.title, ignoreCase = true) && it.title.equals(trimmed, ignoreCase = true)
        }
    }

    ModalHost(wrapInDialog = wrapInDialog, onDismiss = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = cs.surfacePrimary,
            border = BorderStroke(1.dp, cs.borderPrimary),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Edit title",
                    color = cs.textPrimary,
                    fontSize = LedgeKitTextStyles.Title2.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Title in $categoryName") },
                    singleLine = true,
                    shape = LedgeKitInputShape,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ledgeKitOutlinedTextFieldColors()
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (collision != null) {
                        TactileVelocityTokens.royalBlueCta.copy(alpha = 0.12f)
                    } else {
                        cs.surfaceSecondary
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val info = when {
                        trimmed.isEmpty() -> "Enter a non-empty title."
                        collision != null -> {
                            val combinedTx = item.txCount + collision.txCount
                            val combinedAmt = formatINR(
                                Money.fromPaise(item.totalPaise + collision.totalPaise),
                                currencySymbol
                            )
                            "Matches existing title \"${collision.title}\" — saving will merge into $combinedTx txns ($combinedAmt)."
                        }
                        else -> "Updates ${item.txCount} ${if (item.txCount == 1) "transaction" else "transactions"} in $categoryName."
                    }
                    Text(
                        text = info,
                        color = if (collision != null) TactileVelocityTokens.royalBlueCta else cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        modifier = Modifier.padding(11.dp)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        colors = ledgeKitOutlinedButtonColors(),
                        shape = LedgeKitButtonShape
                    ) {
                        Text("Cancel")
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onConfirm(trimmed) },
                        enabled = trimmed.isNotEmpty() && !trimmed.equals(item.title, ignoreCase = false),
                        shape = LedgeKitButtonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TactileVelocityTokens.royalBlueCta,
                            contentColor = CoreColors.Grayscale00
                        )
                    ) {
                        Text(
                            text = if (collision != null) "Merge & save" else "Save title",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MergeCategoryTitlesDialog(
    categoryName: String,
    allTitles: List<CategoryTitleItem>,
    initialSelected: Set<String>,
    currencySymbol: String,
    onConfirm: (sourceTitles: Set<String>, targetTitle: String) -> Unit,
    onDismiss: () -> Unit,
    wrapInDialog: Boolean = true
) {
    val cs = LedgeKitDesign.colors
    var selected by remember(initialSelected) { mutableStateOf(initialSelected) }
    var targetTitle by remember(initialSelected) {
        mutableStateOf(allTitles.firstOrNull { it.title in initialSelected }?.title.orEmpty())
    }
    val selectedItems = remember(selected, allTitles) { allTitles.filter { it.title in selected } }
    val totalTx = selectedItems.sumOf { it.txCount }
    val totalPaise = selectedItems.sumOf { it.totalPaise }

    ModalHost(wrapInDialog = wrapInDialog, onDismiss = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = cs.surfacePrimary,
            border = BorderStroke(1.dp, cs.borderPrimary),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Merge titles in $categoryName",
                    color = cs.textPrimary,
                    fontSize = LedgeKitTextStyles.Title2.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "1. Pick 2+ titles to combine (${selectedItems.size} selected)",
                    color = cs.textSecondary,
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    fontWeight = FontWeight.Medium
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 170.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(allTitles, key = { "merge_src_${it.title}" }) { item ->
                        val isSel = item.title in selected
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSel) TactileVelocityTokens.royalBlueCta.copy(alpha = 0.12f) else cs.surfaceSecondary,
                            border = BorderStroke(
                                1.dp,
                                if (isSel) TactileVelocityTokens.royalBlueCta else cs.borderPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selected = if (isSel) selected - item.title else selected + item.title
                                    if (targetTitle.isBlank()) {
                                        targetTitle = allTitles.firstOrNull { it.title in selected }?.title.orEmpty()
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = item.title,
                                    color = cs.textPrimary,
                                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${item.txCount} txns",
                                    color = cs.textSecondary,
                                    fontSize = LedgeKitTextStyles.MicroSm.fontSize
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "2. Target title to keep",
                    color = cs.textSecondary,
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    fontWeight = FontWeight.Medium
                )
                if (selectedItems.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        selectedItems.forEach { item ->
                            FilterChip(
                                selected = targetTitle == item.title,
                                onClick = { targetTitle = item.title },
                                label = {
                                    Text(
                                        text = item.title,
                                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = targetTitle,
                    onValueChange = { targetTitle = it },
                    placeholder = { Text("Or type a custom merged title...") },
                    singleLine = true,
                    shape = LedgeKitInputShape,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ledgeKitOutlinedTextFieldColors()
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = TactileVelocityTokens.royalBlueCta.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (selectedItems.size >= 2 && targetTitle.isNotBlank()) {
                            "Combines ${selectedItems.size} titles into \"${targetTitle.trim()}\" · Updates $totalTx txns (${formatINR(Money.fromPaise(totalPaise), currencySymbol)})."
                        } else {
                            "Select at least 2 titles and enter a target title."
                        },
                        color = TactileVelocityTokens.royalBlueCta,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        colors = ledgeKitOutlinedButtonColors(),
                        shape = LedgeKitButtonShape
                    ) {
                        Text("Cancel")
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onConfirm(selected, targetTitle.trim()) },
                        enabled = selectedItems.size >= 2 && targetTitle.isNotBlank(),
                        shape = LedgeKitButtonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TactileVelocityTokens.royalBlueCta,
                            contentColor = CoreColors.Grayscale00
                        )
                    ) {
                        Text("Merge ${selectedItems.size} titles", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun AddCategoryTitleDialog(
    categoryName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    wrapInDialog: Boolean = true
) {
    val cs = LedgeKitDesign.colors
    var title by remember { mutableStateOf("") }

    ModalHost(wrapInDialog = wrapInDialog, onDismiss = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = cs.surfacePrimary,
            border = BorderStroke(1.dp, cs.borderPrimary),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Add title for $categoryName",
                    color = cs.textPrimary,
                    fontSize = LedgeKitTextStyles.Title2.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    placeholder = { Text("e.g., Dinner - Karur Shawarma") },
                    singleLine = true,
                    shape = LedgeKitInputShape,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ledgeKitOutlinedTextFieldColors()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        colors = ledgeKitOutlinedButtonColors(),
                        shape = LedgeKitButtonShape
                    ) {
                        Text("Cancel")
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onConfirm(title.trim()) },
                        enabled = title.isNotBlank(),
                        shape = LedgeKitButtonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TactileVelocityTokens.royalBlueCta,
                            contentColor = CoreColors.Grayscale00
                        )
                    ) {
                        Text("Add title", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ModalHost(
    wrapInDialog: Boolean,
    onDismiss: () -> Unit,
    usePlatformDefaultWidth: Boolean = true,
    content: @Composable () -> Unit
) {
    if (wrapInDialog) {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = usePlatformDefaultWidth)
        ) {
            content()
        }
    } else {
        content()
    }
}
