package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.ledgekit.app.BuildConfig
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.OrderVaultStore
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.VaultOrder
import com.ledgekit.app.data.WalletEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun OrderVaultAnalyzeLayer(
    context: Context,
    orders: List<VaultOrder>,
    actionRequiredOrders: List<VaultOrder>,
    existingTransactions: List<TransactionEntity>,
    wallets: List<WalletEntity>,
    expenseCategories: List<CategoryEntity>,
    analyzeMode: Int,
    syncWalletId: Long?,
    syncCategoryId: Long?,
    smartCategoryEnabled: Boolean,
    syncStartDateMillis: Long,
    includeAllOlder: Boolean,
    autoSyncEnabled: Boolean,
    syncedIds: Set<String>,
    onSyncedIdsChange: (Set<String>) -> Unit,
    selectedOrderIds: Set<String>,
    onSelectedOrderIdsChange: (Set<String>) -> Unit,
    isOrderMissingFromLedger: (VaultOrder) -> Boolean,
    isOrderInSyncRange: (VaultOrder) -> Boolean,
    onImportToLedger: (List<VaultOrder>, Long?, Long?, Boolean) -> Unit,
    onAutoReconcileOldRecords: (List<VaultOrder>, (Int, Int) -> Unit) -> Unit,
    onUpdateNotesByDateAndAmount: (List<VaultOrder>, (Int) -> Unit) -> Unit = { _, _ -> },
    onRepairSyncedData: () -> Unit,
    onShowActionRequired: () -> Unit,
    onShowSyncControls: () -> Unit,
    onShowOrdersSyncWalkthrough: () -> Unit,
    onShowConfirmRepairSynced: () -> Unit,
    onShowConfirmRemoveSynced: () -> Unit,
    onShowConfirmClearVault: () -> Unit,
    onDownloadCsv: (String) -> Unit,
    onDownloadJson: (String) -> Unit,
    vaultScope: CoroutineScope
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(2f)
            .background(LedgeKitDesign.colors.background)
    ) {

        if (actionRequiredOrders.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = LedgeKitDesign.colors.surfaceErrorSubtle,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onShowActionRequired() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Action Required: ${actionRequiredOrders.size} unmatched orders",
                        fontWeight = FontWeight.SemiBold,
                        color = LedgeKitDesign.colors.textError,
                        fontSize = LedgeKitTextStyles.Body6.fontSize
                    )
                    Text(
                        "Review →",
                        fontWeight = FontWeight.SemiBold,
                        color = LedgeKitDesign.colors.textError,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize
                    )
                }
            }
        }

        if (analyzeMode == 1) {
            OrderVaultInsightsView(
                orders = orders,
                modifier = Modifier.weight(1f),
                onExportCsv = onDownloadCsv,
                onExportJson = onDownloadJson
            )
        } else {
            OrderVaultOrdersAndSyncPanel(
                context = context,
                orders = orders,
                existingTransactions = existingTransactions,
                wallets = wallets,
                expenseCategories = expenseCategories,
                syncWalletId = syncWalletId,
                syncCategoryId = syncCategoryId,
                smartCategoryEnabled = smartCategoryEnabled,
                syncStartDateMillis = syncStartDateMillis,
                includeAllOlder = includeAllOlder,
                autoSyncEnabled = autoSyncEnabled,
                syncedIds = syncedIds,
                onSyncedIdsChange = onSyncedIdsChange,
                selectedOrderIds = selectedOrderIds,
                onSelectedOrderIdsChange = onSelectedOrderIdsChange,
                isOrderMissingFromLedger = isOrderMissingFromLedger,
                isOrderInSyncRange = isOrderInSyncRange,
                onImportToLedger = onImportToLedger,
                onAutoReconcileOldRecords = onAutoReconcileOldRecords,
                onUpdateNotesByDateAndAmount = onUpdateNotesByDateAndAmount,
                onRepairSyncedData = onRepairSyncedData,
                onShowSyncControls = onShowSyncControls,
                onShowOrdersSyncWalkthrough = onShowOrdersSyncWalkthrough,
                onShowConfirmRepairSynced = onShowConfirmRepairSynced,
                onShowConfirmRemoveSynced = onShowConfirmRemoveSynced,
                onShowConfirmClearVault = onShowConfirmClearVault,
                onDownloadCsv = onDownloadCsv,
                onDownloadJson = onDownloadJson,
                vaultScope = vaultScope
            )
        }
    }
}

@Composable
internal fun OrderVaultDialogsHost(
    context: Context,
    orders: List<VaultOrder>,
    actionRequiredOrders: List<VaultOrder>,
    existingTransactions: List<TransactionEntity>,
    wallets: List<WalletEntity>,
    categories: List<CategoryEntity>,
    expenseCategories: List<CategoryEntity>,
    showSyncControlsDialog: Boolean,
    onDismissSyncControls: () -> Unit,
    autoSyncEnabled: Boolean,
    onAutoSyncChange: (Boolean) -> Unit,
    syncStartDateMillis: Long,
    onSyncStartDateChange: (Long) -> Unit,
    includeAllOlder: Boolean,
    onIncludeAllOlderChange: (Boolean) -> Unit,
    syncWalletId: Long?,
    onSyncWalletChange: (Long) -> Unit,
    smartCategoryEnabled: Boolean,
    onSmartCategoryChange: (Boolean) -> Unit,
    syncCategoryId: Long?,
    onSyncCategoryChange: (Long) -> Unit,
    onResetSyncStatus: () -> Unit,
    showConfirmRemoveSynced: Boolean,
    onDismissConfirmRemoveSynced: () -> Unit,
    onConfirmRemoveSynced: () -> Unit,
    showConfirmClearVault: Boolean,
    onDismissConfirmClearVault: () -> Unit,
    showConfirmRepairSynced: Boolean,
    onDismissConfirmRepairSynced: () -> Unit,
    onRepairSyncedData: () -> Unit,
    showActionRequiredSheet: Boolean,
    onDismissActionRequiredSheet: () -> Unit,
    onAutoReconcileOldRecords: (List<VaultOrder>, (Int, Int) -> Unit) -> Unit,
    onMergeOrdersIntoTx: (List<VaultOrder>, TransactionEntity, (String) -> Unit) -> Unit,
    onMergeOrderIntoTx: (VaultOrder, TransactionEntity, (String) -> Unit) -> Unit,
    onImportToLedger: (List<VaultOrder>, Long?, Long?, Boolean) -> Unit,
    onDismissedOrderIdsChange: (Set<String>) -> Unit,
    showSwiggyAppCaptureDialog: Boolean,
    onDismissSwiggyAppCaptureDialog: () -> Unit,
    vaultScope: CoroutineScope
) {
    if (showSyncControlsDialog) {
        OrderVaultSyncControlsDialog(
            context = context,
            autoSyncEnabled = autoSyncEnabled,
            onAutoSyncChange = onAutoSyncChange,
            syncStartDateMillis = syncStartDateMillis,
            onSyncStartDateChange = onSyncStartDateChange,
            includeAllOlder = includeAllOlder,
            onIncludeAllOlderChange = onIncludeAllOlderChange,
            wallets = wallets,
            syncWalletId = syncWalletId,
            onSyncWalletChange = onSyncWalletChange,
            smartCategoryEnabled = smartCategoryEnabled,
            onSmartCategoryChange = onSmartCategoryChange,
            expenseCategories = expenseCategories,
            syncCategoryId = syncCategoryId,
            onSyncCategoryChange = onSyncCategoryChange,
            onResetSyncStatus = onResetSyncStatus,
            onDismiss = onDismissSyncControls
        )
    }

    if (showConfirmRemoveSynced) {
        OrderVaultConfirmRemoveSyncedDialog(
            onConfirm = onConfirmRemoveSynced,
            onDismiss = onDismissConfirmRemoveSynced
        )
    }

    if (showConfirmClearVault) {
        OrderVaultConfirmClearVaultDialog(
            onConfirm = {
                vaultScope.launch(Dispatchers.IO) {
                    OrderVaultStore.clearOrdersSuspend(context)
                }
            },
            onDismiss = onDismissConfirmClearVault
        )
    }

    if (showConfirmRepairSynced) {
        val syncedCount = existingTransactions.count { OrderVaultStore.hasOrderVaultLink(it.sourceOrderId) }
        OrderVaultConfirmRepairSyncedDialog(
            syncedCount = syncedCount,
            onConfirm = onRepairSyncedData,
            onDismiss = onDismissConfirmRepairSynced
        )
    }

    if (showActionRequiredSheet) {
        OrderVaultActionRequiredSheet(
            actionRequiredOrders = actionRequiredOrders,
            orders = orders,
            existingTransactions = existingTransactions,
            categories = categories,
            syncWalletId = syncWalletId,
            syncCategoryId = syncCategoryId,
            smartCategoryEnabled = smartCategoryEnabled,
            onDismiss = onDismissActionRequiredSheet,
            onAutoReconcileOldRecords = onAutoReconcileOldRecords,
            onMergeOrdersIntoTx = onMergeOrdersIntoTx,
            onMergeOrderIntoTx = onMergeOrderIntoTx,
            onImportToLedger = onImportToLedger,
            onDismissOrder = { orderId ->
                vaultScope.launch {
                    val updated = withContext(Dispatchers.IO) {
                        OrderVaultStore.dismissOrder(context, orderId)
                        OrderVaultStore.loadDismissedOrderIds(context)
                    }
                    onDismissedOrderIdsChange(updated)
                }
            }
        )
    }

    if (BuildConfig.ENABLE_SWIGGY_ACCESSIBILITY && showSwiggyAppCaptureDialog) {
        SwiggyAppCaptureDialog(onDismiss = onDismissSwiggyAppCaptureDialog)
    }
}
