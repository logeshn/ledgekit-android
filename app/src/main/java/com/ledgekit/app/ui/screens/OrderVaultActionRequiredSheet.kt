package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles

import com.ledgekit.app.ui.theme.D3Radii

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.OrderVaultStore
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.VaultOrder
import com.ledgekit.app.data.DateTimeFormatters
import java.util.Locale
import com.ledgekit.app.ui.components.ledgeKitOutlinedButtonColors
import com.ledgekit.app.ui.components.ledgeKitPrimaryButtonColors
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OrderVaultActionRequiredSheet(
    actionRequiredOrders: List<VaultOrder>,
    orders: List<VaultOrder>,
    existingTransactions: List<TransactionEntity>,
    categories: List<CategoryEntity>,
    syncWalletId: Long?,
    syncCategoryId: Long?,
    smartCategoryEnabled: Boolean,
    onDismiss: () -> Unit,
    onAutoReconcileOldRecords: (List<VaultOrder>, (Int, Int) -> Unit) -> Unit,
    onMergeOrdersIntoTx: (List<VaultOrder>, TransactionEntity, (String) -> Unit) -> Unit,
    onMergeOrderIntoTx: (VaultOrder, TransactionEntity, (String) -> Unit) -> Unit,
    onImportToLedger: (List<VaultOrder>, Long?, Long?, Boolean) -> Unit,
    onDismissOrder: (String) -> Unit
) {
    val context = LocalContext.current
    ModalBottomSheet(
        onDismissRequest = { onDismiss() },
        shape = RoundedCornerShape(topStart = D3Radii.Sheet, topEnd = D3Radii.Sheet),
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = LedgeKitDesign.colors.borderTertiary) }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Action Required (${actionRequiredOrders.size})", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Match old ledger expenses to update notes, add as new, or dismiss.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LedgeKitDesign.colors.textSecondary
                    )
                }
                FilledTonalButton(onClick = {
                    onAutoReconcileOldRecords(actionRequiredOrders) { updated, remaining ->
                        Toast.makeText(
                            context,
                            "Auto-updated $updated old records. $remaining still need review.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }) {
                    Text("Auto-Match", fontSize = LedgeKitTextStyles.Caption5.fontSize)
                }
            }

            var showAllSameDayOrderIds by remember { mutableStateOf(setOf<String>()) }

            if (actionRequiredOrders.isEmpty()) {
                Text(
                    "All orders are matched or resolved!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LedgeKitDesign.colors.actionPrimary
                )
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 460.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(actionRequiredOrders, key = { "ar_${it.id}" }) { o ->
                        val consolidatedMatches = remember(o.id, actionRequiredOrders, orders, existingTransactions) {
                            OrderVaultStore.findConsolidatedMatchesForOrder(
                                order = o,
                                peerUnmatchedOrders = actionRequiredOrders,
                                allVaultOrders = orders,
                                existingTransactions = existingTransactions,
                                windowDays = 1
                            ).take(2)
                        }
                        val consolidatedTxIds = remember(consolidatedMatches) {
                            consolidatedMatches.map { it.transaction.id }.toSet()
                        }
                        val similarCandidates = remember(o.id, existingTransactions, consolidatedTxIds) {
                            OrderVaultStore.findSameDayExpenseCandidates(o, existingTransactions, windowDays = 1)
                                .filter { it.id !in consolidatedTxIds }
                                .take(4)
                        }
                        val sameDayAllCandidates = remember(o.id, existingTransactions) {
                            OrderVaultStore.findSameDayExpenseCandidates(o, existingTransactions, windowDays = 0)
                                .sortedByDescending { it.dateMillis }
                        }
                        val showAllForDay = o.id in showAllSameDayOrderIds
                        val displayedCandidates = if (showAllForDay) sameDayAllCandidates else similarCandidates
                        val targetCatId = OrderVaultStore.resolveSmartCategoryId(o, categories, syncCategoryId)
                        val targetCatName = categories.firstOrNull { it.id == targetCatId }?.name
                        val previewTitle = OrderVaultStore.buildCleanLedgerTitle(o, targetCatName)
                        val previewNote = OrderVaultStore.buildCleanLedgerNote(o)

                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = LedgeKitDesign.colors.surfaceSecondary)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${o.platform} • ${o.restaurant}", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            (if (o.hasValidDate) DateTimeFormatters.formatDateWithYear(o.dateMillis) else "Date unknown") + " • $previewTitle",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LedgeKitDesign.colors.textSecondary
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        "₹${String.format(Locale.US, "%.2f", o.amount)}",
                                        fontWeight = FontWeight.SemiBold,
                                        color = LedgeKitDesign.colors.actionPrimary
                                    )
                                }
                                Text(
                                    previewNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )

                                if (consolidatedMatches.isNotEmpty()) {
                                    Text(
                                        "Consolidated match (2+ orders in 1 expense):",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = LedgeKitDesign.colors.actionWarning
                                    )
                                    consolidatedMatches.forEach { cm ->
                                        val tx = cm.transaction
                                        val peerSummary = if (cm.alreadyLinkedCount > 0) {
                                            "Matches remaining ₹${String.format(Locale.US, "%.2f", cm.remainingAmount)} (${cm.alreadyLinkedCount} already linked)"
                                        } else {
                                            val peers = cm.orders.drop(1).joinToString(" + ") { p ->
                                                "₹${String.format(Locale.US, "%.2f", p.amount)} (${p.platform})"
                                            }
                                            "Combines with $peers = ₹${String.format(Locale.US, "%.2f", tx.amount)}"
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = LedgeKitDesign.colors.surfaceWarningSubtle.copy(alpha = 0.45f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(tx.title.ifBlank { "Untitled Expense" }, fontWeight = FontWeight.SemiBold, fontSize = LedgeKitTextStyles.Caption5.fontSize, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text(
                                                        "${DateTimeFormatters.formatDateWithYear(tx.dateMillis)} • ₹${String.format(Locale.US, "%.2f", tx.amount)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = LedgeKitDesign.colors.textSecondary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        peerSummary,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = LedgeKitDesign.colors.actionWarning,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                TextButton(onClick = {
                                                    onMergeOrdersIntoTx(cm.orders, tx) { msg ->
                                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                    }
                                                }, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) {
                                                    Text(
                                                        if (cm.orders.size > 1) "Merge ${cm.orders.size}" else "Merge Note",
                                                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                if (displayedCandidates.isNotEmpty() || sameDayAllCandidates.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            if (showAllForDay) {
                                                "All expenses on ${DateTimeFormatters.formatDayMonth(o.dateMillis)} (${sameDayAllCandidates.size}):"
                                            } else {
                                                "Existing expenses on same/adjacent day:"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = LedgeKitDesign.colors.actionPrimary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (sameDayAllCandidates.isNotEmpty()) {
                                            TextButton(
                                                onClick = {
                                                    showAllSameDayOrderIds = if (showAllForDay) {
                                                        showAllSameDayOrderIds - o.id
                                                    } else {
                                                        showAllSameDayOrderIds + o.id
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                                modifier = Modifier.height(26.dp),
                                                colors = ledgeKitTextButtonColors(),
                                                shape = LedgeKitButtonShape
                                            ) {
                                                Text(
                                                    if (showAllForDay) {
                                                        "Show similar"
                                                    } else {
                                                        "Show all on ${DateTimeFormatters.formatDayMonth(o.dateMillis)} (${sameDayAllCandidates.size})"
                                                    },
                                                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                    displayedCandidates.forEach { tx ->
                                        val linkedCount = OrderVaultStore.parseSourceOrderIds(tx.sourceOrderId).size
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = LedgeKitDesign.colors.surfacePrimary,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(tx.title.ifBlank { "Untitled Expense" }, fontWeight = FontWeight.SemiBold, fontSize = LedgeKitTextStyles.Caption5.fontSize, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text(
                                                        "${DateTimeFormatters.formatDateWithYear(tx.dateMillis)} • ₹${String.format(Locale.US, "%.2f", tx.amount)}" +
                                                            (if (linkedCount > 0) " • $linkedCount linked" else ""),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = LedgeKitDesign.colors.textSecondary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    if (tx.note.isNotBlank()) {
                                                        Text(
                                                            tx.note,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                                TextButton(onClick = {
                                                    onMergeOrderIntoTx(o, tx) { msg ->
                                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                    }
                                                }, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) {
                                                    Text(if (linkedCount > 0) "Append" else "Merge Note", fontSize = LedgeKitTextStyles.Micro.fontSize)
                                                }
                                            }
                                        }
                                    }
                                } else if (consolidatedMatches.isEmpty()) {
                                    Text(
                                        "No existing expense found within ±1 day.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LedgeKitDesign.colors.textSecondary
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            onImportToLedger(listOf(o), syncWalletId, if (smartCategoryEnabled) null else syncCategoryId, false)
                                        },
                                        modifier = Modifier.weight(1f),
                                        colors = ledgeKitPrimaryButtonColors(),
                                        shape = LedgeKitButtonShape
                                    ) {
                                        Text("Add New", fontSize = LedgeKitTextStyles.Caption5.fontSize)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            onDismissOrder(o.id)
                                        },
                                        modifier = Modifier.weight(1f),
                                        colors = ledgeKitOutlinedButtonColors(),
                                        shape = LedgeKitButtonShape
                                    ) {
                                        Text("Dismiss", fontSize = LedgeKitTextStyles.Caption5.fontSize)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}
