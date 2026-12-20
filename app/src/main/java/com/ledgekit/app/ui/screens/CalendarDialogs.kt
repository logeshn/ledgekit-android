package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.theme.LedgeKitDesign

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.ui.theme.D3Colors
import com.ledgekit.app.viewmodel.FinanceUiState

@Composable
internal fun CalendarCategoryFilterDialog(
    state: FinanceUiState,
    onSelectCategory: (Long?) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        onDismissRequest = onDismiss,
        title = { Text("Filter by Category") },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 340.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                item {
                    ListItem(
                        headlineContent = { Text("All Categories", fontWeight = FontWeight.Bold) },
                        modifier = Modifier.clickable {
                            onSelectCategory(null)
                            onDismiss()
                        }
                    )
                }
                items(state.categories.sortedBy { state.categoryDisplayName(it.id) }, key = { "cf_${it.id}" }) { cat ->
                    ListItem(
                        headlineContent = { Text(state.categoryDisplayName(cat.id), fontSize = 13.sp) },
                        modifier = Modifier.clickable {
                            onSelectCategory(cat.id)
                            onDismiss()
                        }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
internal fun CalendarBulkCategoryDialog(
    state: FinanceUiState,
    selectedCount: Int,
    onSelectCategory: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        onDismissRequest = onDismiss,
        title = { Text("Move $selectedCount Transactions") },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 340.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(state.categories.sortedBy { state.categoryDisplayName(it.id) }, key = { "bc_${it.id}" }) { cat ->
                    ListItem(
                        headlineContent = { Text(state.categoryDisplayName(cat.id), fontSize = 13.sp) },
                        modifier = Modifier.clickable { onSelectCategory(cat.id) }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun CalendarBulkDeleteDialog(
    selectedCount: Int,
    onConfirmDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete $selectedCount Transactions?") },
        text = { Text("This will permanently remove the $selectedCount selected transactions from your ledger.") },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
            ) {
                Text("Delete All")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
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
            .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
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
                color = if (isSelected) LedgeKitDesign.colors.textPrimary else Color(0xFF64748B),
                fontSize = 15.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
            if (hasActivity && !isSelected) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(D3Colors.SignalPrimary.copy(alpha = 0.7f))
                )
            }
        }
        if (subtitle != null) {
            Text(
                text = subtitle,
                color = if (isSelected) LedgeKitDesign.colors.textInfo else Color(0xFF475569),
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        } else {
            Spacer(Modifier.height(13.dp))
        }
        Box(
            modifier = Modifier
                .width(if (isSelected) 54.dp else 0.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(if (isSelected) LedgeKitDesign.colors.textPrimary else Color.Transparent)
        )
    }
}
