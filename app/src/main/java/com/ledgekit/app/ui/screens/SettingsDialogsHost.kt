package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.theme.LedgeKitDesign

import android.content.Context
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import com.ledgekit.app.data.BudgetEntity
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.GoalEntity
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.theme.D3Radii
import com.ledgekit.app.viewmodel.FinanceUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsDialogsHost(
    ctx: Context,
    state: FinanceUiState,
    showEditDataSheet: Boolean,
    onDismissEditDataSheet: () -> Unit,
    onSelectEditSection: (EditDataSection) -> Unit,
    activeEditSection: EditDataSection,
    onDismissActiveEditSection: () -> Unit,
    quickDrawerTitle: String?,
    quickDrawerTransactions: List<TransactionEntity>,
    onDismissQuickDrawer: () -> Unit,
    showEditNameDialog: Boolean,
    onDismissEditNameDialog: () -> Unit,
    showDevTerminal: Boolean,
    onDismissDevTerminal: () -> Unit,
    showMergeDialog: Boolean,
    onOpenMergeDialog: () -> Unit,
    onDismissMergeDialog: () -> Unit,
    showCurrencyPickerDialog: Boolean,
    displayCurrencyCode: String,
    onCurrencySelected: (String) -> Unit,
    onDismissCurrencyPickerDialog: () -> Unit,
    showFxTableDialog: Boolean,
    fxRatesVersion: Int,
    onRatesUpdated: () -> Unit,
    onDismissFxTableDialog: () -> Unit,
    showPassphraseDialog: Boolean,
    hasCloudPassphrase: Boolean,
    onPassphraseChanged: (Boolean) -> Unit,
    onDismissPassphraseDialog: () -> Unit,
    showConfirmRestoreDrive: Boolean,
    onDismissConfirmRestoreDrive: () -> Unit,
    showConfirmRestoreLocalJson: Boolean,
    onDismissConfirmRestoreLocalJson: () -> Unit,
    onUpdateDisplayName: (String) -> Unit,
    onAddWallet: (String, Double, Long) -> Unit,
    onUpdateWallet: (WalletEntity) -> Unit,
    onDeleteWallet: (Long) -> Unit,
    onAddCategory: (String, Long?, Boolean, Long, String?) -> Unit,
    onUpdateCategory: (CategoryEntity) -> Unit,
    onDeleteCategory: (Long) -> Unit,
    onMergeCategories: (Long, Long) -> Unit,
    onAddAssociatedTitle: (String, Long, Boolean) -> Unit,
    onRenameOrMergeCategoryTitles: (Long, Set<String>, String) -> Unit = { _, _, _ -> },
    onMergeMultipleCategories: (Set<Long>, Long) -> Unit = { _, _ -> },
    onBulkDeleteCategories: (Set<Long>) -> Unit = {},
    onDeleteAssociatedTitle: (Long) -> Unit,
    onAddBudget: (String, Double, Long?, Long) -> Unit,
    onUpdateBudget: (BudgetEntity) -> Unit,
    onDeleteBudget: (BudgetEntity) -> Unit,
    onAddGoal: (String, Double, Double, Long) -> Unit,
    onUpdateGoal: (GoalEntity) -> Unit,
    onDeleteGoal: (GoalEntity) -> Unit,
    onEditTx: (TransactionEntity) -> Unit,
    onMarkTxPaid: (TransactionEntity) -> Unit,
    onRestoreDriveJson: () -> Unit,
    onImportLocalJson: () -> Unit
) {
    if (showEditDataSheet) {
        SettingsEditDataSheet(
            onSelectSection = onSelectEditSection,
            onDismiss = onDismissEditDataSheet
        )
    }

    if (activeEditSection != EditDataSection.NONE) {
        val editSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onDismissActiveEditSection,
            sheetState = editSheetState,
            shape = RoundedCornerShape(topStart = D3Radii.Sheet, topEnd = D3Radii.Sheet),
            containerColor = LedgeKitDesign.colors.surfacePrimary,
            dragHandle = { BottomSheetDefaults.DragHandle(color = LedgeKitDesign.colors.borderTertiary) }
        ) {
            EditDataDetailContent(
                section = activeEditSection,
                state = state,
                onAddWallet = onAddWallet,
                onUpdateWallet = onUpdateWallet,
                onDeleteWallet = onDeleteWallet,
                onAddCategory = onAddCategory,
                onUpdateCategory = onUpdateCategory,
                onDeleteCategory = onDeleteCategory,
                onOpenMergeDialog = onOpenMergeDialog,
                onAddAssociatedTitle = onAddAssociatedTitle,
                onRenameOrMergeCategoryTitles = onRenameOrMergeCategoryTitles,
                onMergeMultipleCategories = onMergeMultipleCategories,
                onBulkDeleteCategories = onBulkDeleteCategories,
                onDeleteAssociatedTitle = onDeleteAssociatedTitle,
                onAddBudget = onAddBudget,
                onUpdateBudget = onUpdateBudget,
                onDeleteBudget = onDeleteBudget,
                onAddGoal = onAddGoal,
                onUpdateGoal = onUpdateGoal,
                onDeleteGoal = onDeleteGoal,
                onEditTx = { tx ->
                    onDismissActiveEditSection()
                    onEditTx(tx)
                }
            )
        }
    }

    if (quickDrawerTitle != null) {
        SettingsQuickDrawerSheet(
            title = quickDrawerTitle,
            transactions = quickDrawerTransactions,
            state = state,
            onEditTx = onEditTx,
            onMarkTxPaid = onMarkTxPaid,
            onDismiss = onDismissQuickDrawer
        )
    }

    if (showEditNameDialog) {
        SettingsEditNameDialog(
            currentName = state.userName,
            onSave = { name ->
                onUpdateDisplayName(name)
                onDismissEditNameDialog()
            },
            onDismiss = onDismissEditNameDialog
        )
    }

    if (showDevTerminal) {
        DeveloperTerminalDialog(onDismiss = onDismissDevTerminal)
    }

    if (showMergeDialog) {
        SettingsMergeCategoriesDialog(
            state = state,
            onMerge = onMergeCategories,
            onDismiss = onDismissMergeDialog
        )
    }

    if (showCurrencyPickerDialog) {
        SettingsCurrencyPickerDialog(
            ctx = ctx,
            displayCurrencyCode = displayCurrencyCode,
            onCurrencySelected = onCurrencySelected,
            onDismiss = onDismissCurrencyPickerDialog
        )
    }

    if (showFxTableDialog) {
        SettingsFxTableDialog(
            ctx = ctx,
            fxRatesVersion = fxRatesVersion,
            onRatesUpdated = onRatesUpdated,
            onDismiss = onDismissFxTableDialog
        )
    }

    if (showPassphraseDialog) {
        SettingsBackupPassphraseDialog(
            ctx = ctx,
            hasCloudPassphrase = hasCloudPassphrase,
            onPassphraseChanged = onPassphraseChanged,
            onDismiss = onDismissPassphraseDialog
        )
    }

    if (showConfirmRestoreDrive) {
        SettingsConfirmRestoreDialog(
            title = "Restore Backup from Google Drive?",
            body = "This will replace all current local wallets, categories, transactions, budgets, and goals with the backup stored in your Google Drive.",
            confirmLabel = "Replace & Restore",
            onConfirm = onRestoreDriveJson,
            onDismiss = onDismissConfirmRestoreDrive
        )
    }

    if (showConfirmRestoreLocalJson) {
        SettingsConfirmRestoreDialog(
            title = "Restore Backup from Local JSON?",
            body = "This will replace all current local data with the selected LedgeKit JSON backup file.",
            confirmLabel = "Select JSON & Restore",
            onConfirm = onImportLocalJson,
            onDismiss = onDismissConfirmRestoreLocalJson
        )
    }
}
