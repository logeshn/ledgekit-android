package com.ledgekit.app.ui.screens

import android.app.Activity
import android.content.Context
import android.os.Build
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.AppDatabase
import com.ledgekit.app.data.AutoBackupFrequency
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.FxRateStore
import com.ledgekit.app.data.SpendAlertItem
import com.ledgekit.app.data.SpendAlertManager
import com.ledgekit.app.data.SpendAlertSeverity
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.viewmodel.FinanceUiState
import java.time.YearMonth
import com.ledgekit.app.ui.components.ledgeKitOutlinedButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape
import com.ledgekit.app.ui.components.ledgeKitSwitchColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MoreHubModalSheet(
    sheet: MoreHubSheet,
    ctx: Context,
    state: FinanceUiState,
    isLocalAccount: Boolean,
    lastSyncStr: String,
    dbEncrypted: Boolean,
    hasCloudPassphrase: Boolean,
    autoBackupFreq: AutoBackupFrequency,
    onAutoBackupFreqChange: (AutoBackupFrequency) -> Unit,
    isExportingPdf: Boolean,
    spendAlertsEnabled: Boolean,
    onSpendAlertsEnabledChange: (Boolean) -> Unit,
    activeAlerts: List<SpendAlertItem>,
    onRequestNotifPermission: () -> Unit,
    screenPrivacyEnabled: Boolean,
    onScreenPrivacyChange: (Boolean) -> Unit,
    displayCurrencyCode: String,
    accents: List<Long>,
    orderVaultWebCaptureEnabled: Boolean,
    onOrderVaultWebCaptureChange: (Boolean) -> Unit,
    budgetRolloverEnabled: Boolean,
    onBudgetRolloverChange: (Boolean) -> Unit,
    mileageEnabled: Boolean,
    onMileageEnabledChange: (Boolean) -> Unit,
    weightEnabled: Boolean,
    onWeightEnabledChange: (Boolean) -> Unit,
    onToggleDark: () -> Unit,
    onToggleBiometricLock: (Boolean) -> Unit,
    onSelectAccent: (Long) -> Unit,
    onSignOut: () -> Unit,
    onBackupDriveJson: () -> Unit,
    onRequestRestoreDrive: () -> Unit,
    onOpenEditName: () -> Unit,
    onReplayWalkthrough: () -> Unit,
    onOpenPassphrase: () -> Unit,
    onOpenStatementImport: () -> Unit,
    onExportMonthlyPdf: (YearMonth, List<TransactionEntity>) -> Unit,
    onOpenStatementExportOptions: () -> Unit,
    onImportCashewSql: () -> Unit,
    onExportCashewSql: () -> Unit,
    onExportLocalJson: () -> Unit,
    onRequestRestoreLocalJson: () -> Unit,
    onExportCsv: () -> Unit,
    onImportCsv: () -> Unit,
    onOpenCurrencyPicker: () -> Unit,
    onOpenFxTable: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = LedgeKitDesign.colors.background,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = LedgeKitDesign.colors.borderTertiary) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (sheet == MoreHubSheet.BACKUP) {
                BackupHubSheetHeader(onReplayWalkthrough = onReplayWalkthrough)
            } else {
                Text(
                    text = sheet.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = LedgeKitDesign.colors.textPrimary
                )
            }

            when (sheet) {
                MoreHubSheet.BACKUP -> {
                    BackupHubContent(
                        ctx = ctx,
                        state = state,
                        isLocalAccount = isLocalAccount,
                        lastSyncStr = lastSyncStr,
                        hasCloudPassphrase = hasCloudPassphrase,
                        autoBackupFreq = autoBackupFreq,
                        onAutoBackupFreqChange = onAutoBackupFreqChange,
                        isExportingPdf = isExportingPdf,
                        onSignOut = onSignOut,
                        onBackupDriveJson = onBackupDriveJson,
                        onRequestRestoreDrive = onRequestRestoreDrive,
                        onOpenEditName = onOpenEditName,
                        onOpenPassphrase = onOpenPassphrase,
                        onOpenStatementImport = onOpenStatementImport,
                        onExportMonthlyPdf = onExportMonthlyPdf,
                        onOpenStatementExportOptions = onOpenStatementExportOptions,
                        onImportCashewSql = onImportCashewSql,
                        onExportCashewSql = onExportCashewSql,
                        onExportLocalJson = onExportLocalJson,
                        onRequestRestoreLocalJson = onRequestRestoreLocalJson,
                        onExportCsv = onExportCsv,
                        onImportCsv = onImportCsv,
                        onDismiss = onDismiss
                    )
                }

                MoreHubSheet.SECURITY -> {
                    val lastBgRun = remember { SpendAlertManager.getLastBackgroundRunMillis(ctx) }
                    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = LedgeKitDesign.colors.surfacePrimary)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = if (dbEncrypted) "Database Encryption: SQLCipher AES-256 Active" else "Database Encryption: Unencrypted Fallback",
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (dbEncrypted) CoreColors.Green500 else LedgeKitDesign.colors.actionError
                                )
                                Text(
                                    text = if (dbEncrypted) {
                                        "Your local ledger and shadow backups are encrypted at rest with Android Keystore."
                                    } else {
                                        val reason = AppDatabase.lastEncryptionError
                                        if (reason.isNullOrBlank()) {
                                            "Warning: SQLCipher could not initialize. Local ledger is unencrypted."
                                        } else {
                                            "Warning: SQLCipher could not initialize ($reason)."
                                        }
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (dbEncrypted) LedgeKitDesign.colors.textSecondary else LedgeKitDesign.colors.actionError
                                )
                            }
                            HorizontalDivider(color = LedgeKitDesign.colors.borderPrimary.copy(alpha = 0.4f))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Biometric / Fingerprint Lock", fontWeight = FontWeight.SemiBold)
                                    Text("Require fingerprint or screen lock when opening LedgeKit.", style = MaterialTheme.typography.bodySmall)
                                }
                                Switch(checked = state.biometricLockEnabled, onCheckedChange = onToggleBiometricLock, colors = ledgeKitSwitchColors())
                            }
                            HorizontalDivider(color = LedgeKitDesign.colors.borderPrimary.copy(alpha = 0.4f))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Block Screenshots (FLAG_SECURE)", fontWeight = FontWeight.SemiBold)
                                    Text("Hide LedgeKit from screenshots and recent apps.", style = MaterialTheme.typography.bodySmall)
                                }
                                Switch(
                                    checked = screenPrivacyEnabled,
                                    onCheckedChange = { enabled ->
                                        onScreenPrivacyChange(enabled)
                                        SpendAlertManager.setScreenPrivacyEnabled(ctx, enabled)
                                        val act = ctx as? Activity
                                        if (enabled) {
                                            act?.window?.setFlags(
                                                WindowManager.LayoutParams.FLAG_SECURE,
                                                WindowManager.LayoutParams.FLAG_SECURE
                                            )
                                        } else {
                                            act?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                                        }
                                    },
                                    colors = ledgeKitSwitchColors()
                                )
                            }
                            if (lastBgRun > 0L) {
                                Text(
                                    text = "Last background check (WorkManager): ${DateTimeFormatters.formatShortDate(lastBgRun)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LedgeKitDesign.colors.textSecondary
                                )
                            }
                        }
                    }

                    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = LedgeKitDesign.colors.surfacePrimary)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Budget & Delivery Spend Alerts", fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "Notify at 80%/100% of monthly budgets or weekly delivery spend spikes.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LedgeKitDesign.colors.textSecondary
                                    )
                                }
                                Switch(
                                    checked = spendAlertsEnabled,
                                    onCheckedChange = { enabled ->
                                        onSpendAlertsEnabledChange(enabled)
                                        SpendAlertManager.setAlertsEnabled(ctx, enabled)
                                        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !SpendAlertManager.hasNotificationPermission(ctx)) {
                                            onRequestNotifPermission()
                                        }
                                    },
                                    colors = ledgeKitSwitchColors()
                                )
                            }
                            if (activeAlerts.isEmpty()) {
                                Text(
                                    "All monthly budgets & weekly delivery spend look healthy ✓",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = CoreColors.Green500,
                                    fontWeight = FontWeight.SemiBold
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    activeAlerts.forEach { alert ->
                                        val tint = when (alert.severity) {
                                            SpendAlertSeverity.CRITICAL -> CoreColors.Red500
                                            SpendAlertSeverity.WARNING -> CoreColors.Yellow500
                                            SpendAlertSeverity.INFO -> CoreColors.Primary400
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = tint.copy(alpha = 0.14f),
                                            border = BorderStroke(0.8.dp, tint.copy(alpha = 0.45f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(alert.title, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold, color = tint)
                                                Text(alert.message, fontSize = LedgeKitTextStyles.Micro.fontSize, color = LedgeKitDesign.colors.textPrimary)
                                            }
                                        }
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !SpendAlertManager.hasNotificationPermission(ctx)) {
                                                onRequestNotifPermission()
                                            } else {
                                                val posted = SpendAlertManager.maybePostDailyNotification(ctx, activeAlerts, force = true)
                                                Toast.makeText(
                                                    ctx,
                                                    if (posted) "Alert notification sent!" else "Enable notifications in Android Settings",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Send Alert Notification Now", fontSize = LedgeKitTextStyles.Caption5.fontSize)
                                    }
                                }
                            }
                        }
                    }
                }

                MoreHubSheet.CURRENCY -> {
                    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = LedgeKitDesign.colors.surfacePrimary)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Display Currency & FX Rates", fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "Roll up multi-currency wallets into $displayCurrencyCode (${FxRateStore.symbolForCode(displayCurrencyCode)}) using local offline rates.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LedgeKitDesign.colors.textSecondary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(
                                    onClick = onOpenCurrencyPicker,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Currency: $displayCurrencyCode", fontSize = LedgeKitTextStyles.Caption5.fontSize)
                                }
                                OutlinedButton(
                                    onClick = onOpenFxTable,
                                    modifier = Modifier.weight(1f),
                                    colors = ledgeKitOutlinedButtonColors(),
                                    shape = LedgeKitButtonShape
                                ) {
                                    Text("Edit FX Rates", fontSize = LedgeKitTextStyles.Caption5.fontSize)
                                }
                            }
                        }
                    }
                }

                MoreHubSheet.APPEARANCE -> {
                    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = LedgeKitDesign.colors.surfacePrimary)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Dark Mode", fontWeight = FontWeight.SemiBold)
                                Switch(checked = state.darkTheme, onCheckedChange = { onToggleDark() }, colors = ledgeKitSwitchColors())
                            }
                            Text("Accent colour", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                accents.forEach { hex ->
                                    val isSelected = state.accentHex == hex
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(Color(hex))
                                            .clickable { onSelectAccent(hex) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = "Selected accent",
                                                tint = CoreColors.Grayscale00,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SettingsFeatureModulesCard(
                        ctx = ctx,
                        orderVaultWebCaptureEnabled = orderVaultWebCaptureEnabled,
                        onOrderVaultWebCaptureChange = onOrderVaultWebCaptureChange,
                        budgetRolloverEnabled = budgetRolloverEnabled,
                        onBudgetRolloverChange = onBudgetRolloverChange,
                        mileageEnabled = mileageEnabled,
                        onMileageEnabledChange = onMileageEnabledChange,
                        weightEnabled = weightEnabled,
                        onWeightEnabledChange = onWeightEnabledChange
                    )
                }

                MoreHubSheet.NONE -> Unit
            }
        }
    }
}
