package com.ledgekit.app.ui.screens

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.ledgekit.app.BuildConfig
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.OrderVaultStore
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.VaultOrder
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.components.d3SpringPress
import com.ledgekit.app.ui.theme.D3Colors
import com.ledgekit.app.ui.theme.D3SpringPreset
import com.ledgekit.app.ui.theme.D3Springs
import com.ledgekit.app.ui.theme.LedgeKitDesign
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
    onAnalyzeModeChange: (Int) -> Unit,
    syncWalletId: String,
    syncCategoryId: String,
    smartCategoryEnabled: Boolean,
    syncStartDateMillis: Long?,
    includeAllOlder: Boolean,
    autoSyncEnabled: Boolean,
    syncedIds: Set<String>,
    onSyncedIdsChange: (Set<String>) -> Unit,
    selectedOrderIds: Set<String>,
    onSelectedOrderIdsChange: (Set<String>) -> Unit,
    isOrderMissingFromLedger: (VaultOrder) -> Boolean,
    isOrderInSyncRange: (VaultOrder) -> Boolean,
    onImportToLedger: (List<VaultOrder>, String, String?, Boolean) -> Unit,
    onAutoReconcileOldRecords: (List<VaultOrder>, (String) -> Unit) -> Unit,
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
            .background(D3Colors.DarkBgApp)
    ) {
        val ovSubCs = LedgeKitDesign.colors
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = ovSubCs.surfacePrimary,
            border = BorderStroke(1.dp, ovSubCs.borderPrimary),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val activeSubBg = if (ovSubCs.isDark) Color(0xFF1E3A5F) else Color(0xFFDCEBFF)
                val activeSubText = if (ovSubCs.isDark) Color(0xFF93C5FD) else Color(0xFF1D4ED8)
                listOf("Rich Insights" to 1, "Orders & Sync (${orders.size})" to 0).forEach { (lbl, idx) ->
                    val isSel = analyzeMode == idx
                    val pillBg by animateColorAsState(
                        targetValue = if (isSel) activeSubBg else Color.Transparent,
                        animationSpec = D3Springs.spec(D3SpringPreset.FADE),
                        label = "ovAnalyzeModeBg_$idx"
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = pillBg,
                        modifier = Modifier
                            .weight(1f)
                            .d3SpringPress(pressedScale = 0.96f) { onAnalyzeModeChange(idx) }
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                            Text(
                                text = lbl,
                                color = if (isSel) activeSubText else ovSubCs.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        if (actionRequiredOrders.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer,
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
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontSize = 13.sp
                    )
                    Text(
                        "Review →",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontSize = 12.sp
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
    syncStartDateMillis: Long?,
    onSyncStartDateChange: (Long?) -> Unit,
    includeAllOlder: Boolean,
    onIncludeAllOlderChange: (Boolean) -> Unit,
    syncWalletId: String,
    onSyncWalletChange: (String) -> Unit,
    smartCategoryEnabled: Boolean,
    onSmartCategoryChange: (Boolean) -> Unit,
    syncCategoryId: String,
    onSyncCategoryChange: (String) -> Unit,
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
    onAutoReconcileOldRecords: (List<VaultOrder>, (String) -> Unit) -> Unit,
    onMergeOrdersIntoTx: (List<VaultOrder>, TransactionEntity, (Boolean) -> Unit) -> Unit,
    onMergeOrderIntoTx: (VaultOrder, TransactionEntity, (Boolean) -> Unit) -> Unit,
    onImportToLedger: (List<VaultOrder>, String, String?, Boolean) -> Unit,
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
        val syncedCount = existingTransactions.count { !it.sourceOrderId.isNullOrBlank() }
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
