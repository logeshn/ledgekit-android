package com.ledgekit.app.ui.screens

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
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.OrderVaultStore
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.VaultOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OrderVaultActionRequiredSheet(
    actionRequiredOrders: List<VaultOrder>,
    orders: List<VaultOrder>,
    existingTransactions: List<TransactionEntity>,
    categories: List<CategoryEntity>,
    syncWalletId: Long,
    syncCategoryId: Long,
    smartCategoryEnabled: Boolean,
    onDismiss: () -> Unit,
    onAutoReconcileOldRecords: (List<VaultOrder>, (Int, Int) -> Unit) -> Unit,
    onMergeOrdersIntoTx: (List<VaultOrder>, TransactionEntity, (String) -> Unit) -> Unit,
    onMergeOrderIntoTx: (VaultOrder, TransactionEntity, (String) -> Unit) -> Unit,
    onImportToLedger: (List<VaultOrder>, Long, Long?, Boolean) -> Unit,
    onDismissOrder: (String) -> Unit
) {
    val context = LocalContext.current
    ModalBottomSheet(onDismissRequest = { onDismiss() }) {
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
                    Text("Action Required (${actionRequiredOrders.size})", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        "Match old ledger expenses to update notes, add as new, or dismiss.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                    Text("Auto-Match", fontSize = 12.sp)
                }
            }

            var showAllSameDayOrderIds by remember { mutableStateOf(setOf<String>()) }
            val txDateTimeFmt = remember { SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US) }
            val shortDayFmt = remember { SimpleDateFormat("dd MMM", Locale.US) }

            if (actionRequiredOrders.isEmpty()) {
                Text(
                    "All orders are matched or resolved!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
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
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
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
                                        Text("${o.platform} • ${o.restaurant}", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            (if (o.hasValidDate) SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(Date(o.dateMillis)) else "Date unknown") + " • $previewTitle",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        "₹${String.format(Locale.US, "%.2f", o.amount)}",
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary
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
                                        color = MaterialTheme.colorScheme.tertiary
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
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(tx.title.ifBlank { "Untitled Expense" }, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text(
                                                        "${txDateTimeFmt.format(Date(tx.dateMillis))} • ₹${String.format(Locale.US, "%.2f", tx.amount)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        peerSummary,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.tertiary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                TextButton(onClick = {
                                                    onMergeOrdersIntoTx(cm.orders, tx) { msg ->
                                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                    }
                                                }) {
                                                    Text(
                                                        if (cm.orders.size > 1) "Merge ${cm.orders.size}" else "Merge Note",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold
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
                                                "All expenses on ${shortDayFmt.format(Date(o.dateMillis))} (${sameDayAllCandidates.size}):"
                                            } else {
                                                "Existing expenses on same/adjacent day:"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.primary,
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
                                                modifier = Modifier.height(26.dp)
                                            ) {
                                                Text(
                                                    if (showAllForDay) {
                                                        "Show similar"
                                                    } else {
                                                        "Show all on ${shortDayFmt.format(Date(o.dateMillis))} (${sameDayAllCandidates.size})"
                                                    },
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                    displayedCandidates.forEach { tx ->
                                        val linkedCount = OrderVaultStore.parseSourceOrderIds(tx.sourceOrderId).size
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surface,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(tx.title.ifBlank { "Untitled Expense" }, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text(
                                                        "${txDateTimeFmt.format(Date(tx.dateMillis))} • ₹${String.format(Locale.US, "%.2f", tx.amount)}" +
                                                            (if (linkedCount > 0) " • $linkedCount linked" else ""),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                                }) {
                                                    Text(if (linkedCount > 0) "Append" else "Merge Note", fontSize = 11.sp)
                                                }
                                            }
                                        }
                                    }
                                } else if (consolidatedMatches.isEmpty()) {
                                    Text(
                                        "No existing expense found within ±1 day.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            onImportToLedger(listOf(o), syncWalletId, if (smartCategoryEnabled) null else syncCategoryId, false)
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Add New", fontSize = 12.sp)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            OrderVaultStore.dismissOrder(context, o.id)
                                            dismissedOrderIds = OrderVaultStore.loadDismissedOrderIds(context)
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Dismiss", fontSize = 12.sp)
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
