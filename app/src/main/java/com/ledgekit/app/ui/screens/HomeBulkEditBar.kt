package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.components.LedgeKitInputShape
import com.ledgekit.app.ui.components.ledgeKitOutlinedTextFieldColors

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.SelectAll
import com.ledgekit.app.ui.components.LedgeKitModalDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.CategoryEmojiHelper
import com.ledgekit.app.ui.components.CategoryIconBadge
import com.ledgekit.app.data.TransactionTagEngine
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.ui.components.ledgeKitPrimaryButtonColors
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape

@Composable
internal fun HomeTagFilterRow(
    tagsWithCounts: List<Pair<String, Int>>,
    selectedTag: String?,
    onSelectTag: (String?) -> Unit
) {
    if (tagsWithCounts.isEmpty()) return
    val palette = homePalette(LedgeKitDesign.colors.isDark)
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "tag_all") {
            val active = selectedTag == null
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (active) palette.inv else palette.s1,
                border = if (active) null else BorderStroke(1.dp, palette.bd),
                modifier = Modifier.clickable { onSelectTag(null) }
            ) {
                Text(
                    text = "All Tags",
                    color = if (active) palette.onInv else palette.txSecondary,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                )
            }
        }
        items(tagsWithCounts.take(20), key = { "tag_${it.first}" }) { (tag, count) ->
            val active = selectedTag == tag
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = if (active) palette.inv else palette.s1,
                border = if (active) null else BorderStroke(1.dp, palette.bd),
                modifier = Modifier.clickable { onSelectTag(if (active) null else tag) }
            ) {
                Text(
                    text = "#$tag ($count)",
                    color = if (active) palette.onInv else palette.txSecondary,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Composable
internal fun HomeBulkEditBar(
    selectedIds: Set<Long>,
    allVisibleIds: List<Long>,
    categories: List<CategoryEntity>,
    wallets: List<WalletEntity>,
    existingTags: List<String>,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onBulkCategory: (Long) -> Unit,
    onBulkTag: (String, Boolean) -> Unit,
    onBulkWallet: (Long) -> Unit,
    onBulkBudgetExclude: (Boolean) -> Unit,
    onBulkDelete: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    var showCategoryDialog by remember { mutableStateOf(false) }
    var showTagDialog by remember { mutableStateOf(false) }
    var showWalletDialog by remember { mutableStateOf(false) }
    var showBudgetDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    AnimatedVisibility(
        visible = selectedIds.isNotEmpty(),
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = cs.surfaceInverted,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(onClick = onClearSelection, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Clear selection", tint = cs.textInverted)
                        }
                        Text(
                            text = "${selectedIds.size} selected",
                            color = cs.textInverted,
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = cs.textInverted.copy(alpha = 0.14f),
                        modifier = Modifier.clickable {
                            if (selectedIds.size >= allVisibleIds.size) onClearSelection() else onSelectAll()
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.SelectAll, contentDescription = null, tint = cs.textInverted, modifier = Modifier.size(14.dp))
                            Text(
                                if (selectedIds.size >= allVisibleIds.size) "Deselect" else "Select All",
                                color = cs.textInverted,
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        BulkActionPill(Icons.Default.Category, "Category") { showCategoryDialog = true }
                    }
                    item {
                        BulkActionPill(Icons.Default.LocalOffer, "Tag") { showTagDialog = true }
                    }
                    item {
                        BulkActionPill(Icons.Default.AccountBalanceWallet, "Wallet") { showWalletDialog = true }
                    }
                    item {
                        BulkActionPill(Icons.Default.DoNotDisturbOn, "Budget") { showBudgetDialog = true }
                    }
                    item {
                        BulkActionPill(Icons.Default.DeleteOutline, "Delete", isDanger = true) { showDeleteDialog = true }
                    }
                }
            }
        }
    }

    if (showCategoryDialog) {
        BulkCategoryPickerDialog(
            categories = categories,
            count = selectedIds.size,
            onDismiss = { showCategoryDialog = false },
            onPick = { catId ->
                onBulkCategory(catId)
                showCategoryDialog = false
                onClearSelection()
            }
        )
    }

    if (showTagDialog) {
        BulkTagDialog(
            existingTags = existingTags,
            count = selectedIds.size,
            onDismiss = { showTagDialog = false },
            onApply = { tag, add ->
                onBulkTag(tag, add)
                showTagDialog = false
                onClearSelection()
            }
        )
    }

    if (showWalletDialog) {
        BulkWalletDialog(
            wallets = wallets,
            count = selectedIds.size,
            onDismiss = { showWalletDialog = false },
            onPick = { walletId ->
                onBulkWallet(walletId)
                showWalletDialog = false
                onClearSelection()
            }
        )
    }

    if (showBudgetDialog) {
        LedgeKitModalDialog(
            containerColor = LedgeKitDesign.colors.surfacePrimary,
            titleContentColor = LedgeKitDesign.colors.textPrimary,
            textContentColor = LedgeKitDesign.colors.textSecondary,
            onDismissRequest = { showBudgetDialog = false },
            title = { Text("Budget Inclusion (${selectedIds.size})") },
            text = { Text("Exclude or include these ${selectedIds.size} transactions in monthly budget calculations using #nobudget.") },
            confirmButton = {
                Button(onClick = {
                    onBulkBudgetExclude(true)
                    showBudgetDialog = false
                    onClearSelection()
                }, colors = ledgeKitPrimaryButtonColors(), shape = LedgeKitButtonShape) { Text("Exclude (#nobudget)") }
            },
            dismissButton = {
                TextButton(onClick = {
                    onBulkBudgetExclude(false)
                    showBudgetDialog = false
                    onClearSelection()
                }, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("Include in Budget") }
            }
        )
    }

    if (showDeleteDialog) {
        LedgeKitModalDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete ${selectedIds.size} Transactions?") },
            text = { Text("This will permanently remove the selected ${selectedIds.size} transactions.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = CoreColors.Red500),
                    onClick = {
                        onBulkDelete()
                        showDeleteDialog = false
                        onClearSelection()
                    },
                    shape = LedgeKitButtonShape
                ) { Text("Delete", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun BulkActionPill(
    icon: ImageVector,
    label: String,
    isDanger: Boolean = false,
    onClick: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (isDanger) CoreColors.Red500 else cs.textInverted.copy(alpha = 0.14f),
        modifier = Modifier.clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (isDanger) Color.White else cs.textInverted,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                color = if (isDanger) Color.White else cs.textInverted,
                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun BulkCategoryPickerDialog(
    categories: List<CategoryEntity>,
    count: Int,
    onDismiss: () -> Unit,
    onPick: (Long) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val catById = remember(categories) { categories.associateBy { it.id } }
    val filtered = remember(categories, query) {
        val q = query.trim().lowercase()
        categories
            .filter { q.isEmpty() || it.name.lowercase().contains(q) || (catById[it.parentCategoryId]?.name?.lowercase()?.contains(q) == true) }
            .sortedBy { cat ->
                val p = cat.parentCategoryId?.let { catById[it]?.name } ?: cat.name
                "${p.lowercase()}_${if (cat.parentCategoryId == null) "0" else "1"}_${cat.name.lowercase()}"
            }
    }

    LedgeKitModalDialog(
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        onDismissRequest = onDismiss,
        title = { Text("Change Category ($count)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search category or subcategory") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = LedgeKitInputShape,
                    colors = ledgeKitOutlinedTextFieldColors()
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { "bcat_${it.id}" }) { cat ->
                        val parent = cat.parentCategoryId?.let { catById[it]?.name }
                        val emoji = CategoryEmojiHelper.emojiFor(cat, parent)
                        val label = if (parent != null) "$parent › ${cat.name}" else cat.name
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = LedgeKitDesign.colors.surfaceSecondary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPick(cat.id) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CategoryIconBadge(
                                    iconKey = cat.iconKey,
                                    fallbackEmoji = emoji,
                                    categoryName = cat.name,
                                    parentName = parent,
                                    isIncome = cat.isIncome,
                                    size = 22.dp,
                                    emojiFontSize = 15.sp
                                )
                                Text(
                                    text = label,
                                    color = LedgeKitDesign.colors.textPrimary,
                                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("Cancel") } }
    )
}

@Composable
private fun BulkTagDialog(
    existingTags: List<String>,
    count: Int,
    onDismiss: () -> Unit,
    onApply: (String, Boolean) -> Unit
) {
    var tagInput by remember { mutableStateOf("") }
    LedgeKitModalDialog(
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        onDismissRequest = onDismiss,
        title = { Text("Bulk Tag ($count)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = tagInput,
                    onValueChange = { tagInput = it },
                    label = { Text("Tag name (e.g. swiggy)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = LedgeKitInputShape,
                    colors = ledgeKitOutlinedTextFieldColors()
                )
                if (existingTags.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(existingTags.take(15), key = { "btag_$it" }) { t ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = LedgeKitDesign.colors.surfaceSecondary,
                                modifier = Modifier.clickable { tagInput = t }
                            ) {
                                Text(
                                    text = "#$t",
                                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                                    color = LedgeKitDesign.colors.textPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val norm = TransactionTagEngine.normalizeTag(tagInput)
                if (norm.isNotEmpty()) onApply(norm, true)
            }, colors = ledgeKitPrimaryButtonColors(), shape = LedgeKitButtonShape) { Text("Add Tag") }
        },
        dismissButton = {
            TextButton(onClick = {
                val norm = TransactionTagEngine.normalizeTag(tagInput)
                if (norm.isNotEmpty()) onApply(norm, false) else onDismiss()
            }, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text(if (tagInput.isBlank()) "Cancel" else "Remove Tag") }
        }
    )
}

@Composable
private fun BulkWalletDialog(
    wallets: List<WalletEntity>,
    count: Int,
    onDismiss: () -> Unit,
    onPick: (Long) -> Unit
) {
    LedgeKitModalDialog(
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        onDismissRequest = onDismiss,
        title = { Text("Move $count to Wallet") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                wallets.forEach { w ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = LedgeKitDesign.colors.surfaceSecondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(w.id) }
                    ) {
                        Text(
                            text = "${w.name} (${w.currencySymbol})",
                            color = LedgeKitDesign.colors.textPrimary,
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("Cancel") } }
    )
}
