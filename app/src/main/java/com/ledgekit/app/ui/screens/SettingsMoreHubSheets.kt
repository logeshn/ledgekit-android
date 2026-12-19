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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.AppDatabase
import com.ledgekit.app.data.AutoBackupFrequency
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.FxRateStore
import com.ledgekit.app.data.SpendAlertItem
import com.ledgekit.app.data.SpendAlertManager
import com.ledgekit.app.data.SpendAlertSeverity
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.viewmodel.FinanceUiState
import java.time.YearMonth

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
        containerColor = LedgeKitDesign.colors.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = sheet.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = LedgeKitDesign.colors.textPrimary
            )

            when (sheet) {
                MoreHubSheet.BACKUP -> {
                    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    val shownName = state.userName?.takeIf {
                                        it.isNotBlank() && !it.equals("Local User", ignoreCase = true)
                                    }
                                    Text(
                                        text = when {
                                            isLocalAccount && shownName != null -> "$shownName • Local-First Mode"
                                            isLocalAccount -> "Local-First Mode (On-Device)"
                                            else -> state.userName ?: "Google Account"
                                        },
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (isLocalAccount) {
                                            "All data stays on your phone • Google Drive optional"
                                        } else {
                                            state.userEmail.orEmpty()
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                TextButton(onClick = onSignOut) {
                                    Text(if (isLocalAccount) "Connect" else "Disconnect")
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = onBackupDriveJson, modifier = Modifier.weight(1f)) { Text("Sync to Drive", fontSize = 12.sp) }
                                FilledTonalButton(onClick = onRequestRestoreDrive, modifier = Modifier.weight(1f)) { Text("Restore Drive", fontSize = 12.sp) }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = onOpenEditName, modifier = Modifier.weight(1f)) { Text("Edit Name", fontSize = 12.sp) }
                                OutlinedButton(onClick = onReplayWalkthrough, modifier = Modifier.weight(1f)) { Text("Walkthrough", fontSize = 12.sp) }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (hasCloudPassphrase) "Cloud Backup Encryption: Active" else "Cloud Backup Encryption: Off",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (hasCloudPassphrase) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Optional passphrase to end-to-end encrypt Drive backups.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(onClick = onOpenPassphrase) {
                                    Text(if (hasCloudPassphrase) "Manage" else "Set")
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Auto Drive Backup", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                Text("Last: $lastSyncStr", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AutoBackupFrequency.entries.forEach { freq ->
                                    FilterChip(
                                        selected = autoBackupFreq == freq,
                                        onClick = {
                                            onAutoBackupFreqChange(freq)
                                            SpendAlertManager.setAutoBackupFrequency(ctx, freq)
                                            Toast.makeText(ctx, "Auto Drive backup: ${freq.label}", Toast.LENGTH_SHORT).show()
                                        },
                                        label = { Text(freq.label, fontSize = 12.sp) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Payment & Bank Statements (PDF / CSV / Excel)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Button(
                                onClick = {
                                    onDismiss()
                                    onOpenStatementImport()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Import Payment Statement (Review & Select)", fontSize = 12.sp)
                            }

                            Text("Monthly Financial Report (.pdf)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(enabled = !isExportingPdf, onClick = { onExportMonthlyPdf(YearMonth.now(), state.transactions) }, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isExportingPdf) "Exporting…" else "This Month", fontSize = 11.sp)
                                }
                                OutlinedButton(enabled = !isExportingPdf, onClick = { onExportMonthlyPdf(YearMonth.now().minusMonths(1), state.transactions) }, modifier = Modifier.weight(1f)) {
                                    Text("Last Month", fontSize = 11.sp)
                                }
                                OutlinedButton(enabled = !isExportingPdf, onClick = onOpenStatementExportOptions) {
                                    Text("Options", fontSize = 11.sp)
                                }
                            }

                            Text("Cashew Database (.sql)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = onImportCashewSql, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Import .sql", fontSize = 12.sp)
                                }
                                FilledTonalButton(onClick = onExportCashewSql, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Export .sql", fontSize = 12.sp)
                                }
                            }

                            Text("LedgeKit Full Snapshot (.json)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(onClick = onExportLocalJson, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Export JSON", fontSize = 12.sp)
                                }
                                OutlinedButton(onClick = onRequestRestoreLocalJson, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Restore JSON", fontSize = 12.sp)
                                }
                            }

                            Text("Spreadsheets & OrderVault (.csv)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(onClick = onExportCsv, modifier = Modifier.weight(1f)) { Text("Export CSV", fontSize = 12.sp) }
                                OutlinedButton(onClick = onImportCsv, modifier = Modifier.weight(1f)) { Text("Import CSV", fontSize = 12.sp) }
                            }
                        }
                    }
                }

                MoreHubSheet.SECURITY -> {
                    val lastBgRun = remember { SpendAlertManager.getLastBackgroundRunMillis(ctx) }
                    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = if (dbEncrypted) "Database Encryption: SQLCipher AES-256 Active" else "Database Encryption: Unencrypted Fallback",
                                    fontWeight = FontWeight.Bold,
                                    color = if (dbEncrypted) Color(0xFF10B981) else MaterialTheme.colorScheme.error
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
                                    color = if (dbEncrypted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Biometric / Fingerprint Lock", fontWeight = FontWeight.Bold)
                                    Text("Require fingerprint or screen lock when opening LedgeKit.", style = MaterialTheme.typography.bodySmall)
                                }
                                Switch(checked = state.biometricLockEnabled, onCheckedChange = onToggleBiometricLock)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Block Screenshots (FLAG_SECURE)", fontWeight = FontWeight.Bold)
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
                                    }
                                )
                            }
                            if (lastBgRun > 0L) {
                                Text(
                                    text = "Last background check (WorkManager): ${DateTimeFormatters.formatShortDate(lastBgRun)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Budget & Delivery Spend Alerts", fontWeight = FontWeight.Bold)
                                    Text(
                                        "Notify at 80%/100% of monthly budgets or weekly delivery spend spikes.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                    }
                                )
                            }
                            if (activeAlerts.isEmpty()) {
                                Text(
                                    "All monthly budgets & weekly delivery spend look healthy ✓",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF10B981),
                                    fontWeight = FontWeight.SemiBold
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    activeAlerts.forEach { alert ->
                                        val tint = when (alert.severity) {
                                            SpendAlertSeverity.CRITICAL -> Color(0xFFEF4444)
                                            SpendAlertSeverity.WARNING -> Color(0xFFF59E0B)
                                            SpendAlertSeverity.INFO -> Color(0xFF38BDF8)
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = tint.copy(alpha = 0.14f),
                                            border = BorderStroke(0.8.dp, tint.copy(alpha = 0.45f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(alert.title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = tint)
                                                Text(alert.message, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface)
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
                                        Text("Send Alert Notification Now", fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                MoreHubSheet.CURRENCY -> {
                    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Display Currency & FX Rates", fontWeight = FontWeight.Bold)
                            Text(
                                text = "Roll up multi-currency wallets into $displayCurrencyCode (${FxRateStore.symbolForCode(displayCurrencyCode)}) using local offline rates.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilledTonalButton(
                                    onClick = onOpenCurrencyPicker,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Currency: $displayCurrencyCode", fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = onOpenFxTable,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Edit FX Rates", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                MoreHubSheet.APPEARANCE -> {
                    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Dark Mode", fontWeight = FontWeight.SemiBold)
                                Switch(checked = state.darkTheme, onCheckedChange = { onToggleDark() })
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
                                                tint = Color.White,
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
