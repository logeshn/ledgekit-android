package com.ledgekit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.ui.components.CategoryIconBadge
import com.ledgekit.app.ui.components.LedgeKitButtonShape
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.components.ledgeKitPrimaryButtonColors
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles

@Composable
internal fun CategoryBulkActionBar(
    selectedCount: Int,
    onMergeClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onClearSelection: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, TactileVelocityTokens.royalBlueCta.copy(alpha = 0.45f)),
        tonalElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$selectedCount selected",
                    fontSize = LedgeKitTextStyles.Caption3.fontSize,
                    fontWeight = FontWeight.Bold,
                    color = cs.textPrimary
                )
                Text(
                    text = "Clear",
                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    color = TactileVelocityTokens.royalBlueCta,
                    modifier = Modifier.clickable(onClick = onClearSelection)
                )
            }
            Button(
                onClick = onMergeClick,
                enabled = selectedCount >= 1,
                colors = ledgeKitPrimaryButtonColors(),
                shape = LedgeKitButtonShape,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.MergeType, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Merge", fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
            }
            Button(
                onClick = onDeleteClick,
                enabled = selectedCount >= 1,
                colors = ButtonDefaults.buttonColors(
                    containerColor = cs.textError.copy(alpha = 0.14f),
                    contentColor = cs.textError
                ),
                shape = LedgeKitButtonShape,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Delete", fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
internal fun MultiCategoryMergeDialog(
    selectedIds: Set<Long>,
    allCategories: List<CategoryEntity>,
    onConfirmMerge: (targetCategoryId: Long) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    val selectedCats = allCategories.filter { it.id in selectedIds }
    val selectedIncomeFlags = selectedCats.map { it.isIncome }.toSet()
    val mixedTypes = selectedIncomeFlags.size > 1
    val targetIsIncome = selectedIncomeFlags.firstOrNull() ?: false

    val targetCandidates = allCategories
        .filter { it.parentCategoryId == null && it.id !in selectedIds && it.isIncome == targetIsIncome }
        .sortedBy { it.name.lowercase() }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cs.surfacePrimary,
        titleContentColor = cs.textPrimary,
        textContentColor = cs.textSecondary,
        title = { Text("Merge ${selectedIds.size} Into Single Category", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (mixedTypes) {
                    Text(
                        text = "Select only expense categories or only income categories to merge together.",
                        fontSize = LedgeKitTextStyles.Caption4.fontSize,
                        color = cs.textError
                    )
                } else if (targetCandidates.isEmpty()) {
                    Text(
                        text = "No remaining target category available. Deselect at least one main category to merge into.",
                        fontSize = LedgeKitTextStyles.Caption4.fontSize,
                        color = cs.textSecondary
                    )
                } else {
                    Text(
                        text = "Tap the target category below. All transactions and subcategories from the ${selectedIds.size} selected item(s) will move into it.",
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        color = cs.textSecondary
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(targetCandidates, key = { "merge_target_${it.id}" }) { target ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = cs.surfaceSecondary,
                                border = BorderStroke(1.dp, cs.borderPrimary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onConfirmMerge(target.id) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CategoryIconBadge(
                                        iconKey = target.iconKey,
                                        fallbackEmoji = "🏷️",
                                        categoryName = target.name,
                                        isIncome = target.isIncome,
                                        size = 28.dp
                                    )
                                    Text(
                                        text = target.name,
                                        fontSize = LedgeKitTextStyles.Caption3.fontSize,
                                        fontWeight = FontWeight.SemiBold,
                                        color = cs.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "Merge →",
                                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                                        fontWeight = FontWeight.Bold,
                                        color = TactileVelocityTokens.royalBlueCta
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                colors = ledgeKitTextButtonColors(),
                shape = LedgeKitButtonShape
            ) {
                Text("Cancel")
            }
        }
    )
}
