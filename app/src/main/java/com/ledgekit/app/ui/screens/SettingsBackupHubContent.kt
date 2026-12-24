package com.ledgekit.app.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.AutoBackupFrequency
import com.ledgekit.app.data.SpendAlertManager
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.viewmodel.FinanceUiState
import java.time.YearMonth
import com.ledgekit.app.ui.components.ledgeKitPrimaryButtonColors
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape

@Composable
internal fun BackupHubSheetHeader(
    onReplayWalkthrough: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Import, Export & Backup",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = LedgeKitDesign.colors.textPrimary
            )
            Text(
                text = "Cloud sync, reports & local data",
                style = MaterialTheme.typography.bodySmall,
                color = LedgeKitDesign.colors.textSecondary
            )
        }
        Surface(
            onClick = onReplayWalkthrough,
            shape = RoundedCornerShape(12.dp),
            color = LedgeKitDesign.colors.surfaceSecondary.copy(alpha = 0.65f),
            modifier = Modifier.size(36.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                    contentDescription = "Backup walkthrough",
                    tint = LedgeKitDesign.colors.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
internal fun BackupHubContent(
    ctx: Context,
    state: FinanceUiState,
    isLocalAccount: Boolean,
    lastSyncStr: String,
    hasCloudPassphrase: Boolean,
    autoBackupFreq: AutoBackupFrequency,
    onAutoBackupFreqChange: (AutoBackupFrequency) -> Unit,
    isExportingPdf: Boolean,
    onSignOut: () -> Unit,
    onBackupDriveJson: () -> Unit,
    onRequestRestoreDrive: () -> Unit,
    onOpenEditName: () -> Unit,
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
    onDismiss: () -> Unit
) {
    val primary = LedgeKitDesign.colors.actionPrimary
    val primarySoft = LedgeKitDesign.colors.surfacePrimarySubtle.copy(alpha = 0.45f)
    val outlineColor = LedgeKitDesign.colors.borderPrimary.copy(alpha = 0.6f)
    val greenColor = LedgeKitDesign.colors.textSuccess
    val errorColor = LedgeKitDesign.colors.textError

    // 1. Google Drive Cloud Backup Card
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = LedgeKitDesign.colors.surfacePrimary,
        border = BorderStroke(1.dp, outlineColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            val shownName = state.userName?.takeIf {
                it.isNotBlank() && !it.equals("Local User", ignoreCase = true)
            }
            val displayName = when {
                isLocalAccount && shownName != null -> shownName
                isLocalAccount -> "Local-First Mode"
                else -> state.userName ?: "Google Account"
            }
            val initials = displayName
                .split(" ")
                .filter { it.isNotBlank() }
                .take(2)
                .joinToString("") { it.first().uppercase() }
                .ifBlank { "LK" }

            // Account Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = primarySoft,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = initials,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                color = primary
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = displayName,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            IconButton(
                                onClick = onOpenEditName,
                                modifier = Modifier.size(22.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Edit display name",
                                    tint = LedgeKitDesign.colors.textSecondary,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                        Text(
                            text = if (isLocalAccount) {
                                "On-device only • Drive optional"
                            } else {
                                state.userEmail.orEmpty()
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = LedgeKitDesign.colors.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(12.dp),
                    color = if (isLocalAccount) primarySoft else errorColor.copy(alpha = 0.1f)
                ) {
                    Text(
                        text = if (isLocalAccount) "Connect" else "Sign out",
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isLocalAccount) primary else errorColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            // Primary Sync / Restore Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onBackupDriveJson,
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 11.dp),
                    modifier = Modifier.weight(1f),
                    colors = ledgeKitPrimaryButtonColors()
                ) {
                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Sync to Drive", fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
                FilledTonalButton(
                    onClick = onRequestRestoreDrive,
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 11.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Restore", fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }

            HorizontalDivider(color = outlineColor.copy(alpha = 0.7f))

            // Auto Drive Backup Recessed Segmented Control
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Auto Drive backup",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = greenColor.copy(alpha = 0.13f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(greenColor)
                            )
                            Text(
                                text = lastSyncStr,
                                fontSize = LedgeKitTextStyles.Micro.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                color = greenColor,
                                maxLines = 1
                            )
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = LedgeKitDesign.colors.surfaceSecondary.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        AutoBackupFrequency.entries.forEach { freq ->
                            val selected = autoBackupFreq == freq
                            Surface(
                                onClick = {
                                    onAutoBackupFreqChange(freq)
                                    SpendAlertManager.setAutoBackupFrequency(ctx, freq)
                                    Toast.makeText(ctx, "Auto Drive backup: ${freq.label}", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) LedgeKitDesign.colors.surfacePrimary else Color.Transparent,
                                shadowElevation = if (selected) 1.dp else 0.dp,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                ) {
                                    Text(
                                        text = freq.label,
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (selected) primary else LedgeKitDesign.colors.textSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Cloud Encryption Strip
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = LedgeKitDesign.colors.surfaceSecondary.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (hasCloudPassphrase) greenColor.copy(alpha = 0.14f) else LedgeKitDesign.colors.surfacePrimary,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = if (hasCloudPassphrase) greenColor else LedgeKitDesign.colors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (hasCloudPassphrase) "Cloud encryption: On" else "Cloud encryption: Off",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = if (hasCloudPassphrase) greenColor else LedgeKitDesign.colors.textPrimary
                            )
                            Text(
                                text = "Optional passphrase for Drive backups",
                                style = MaterialTheme.typography.bodySmall,
                                color = LedgeKitDesign.colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        onClick = onOpenPassphrase,
                        shape = RoundedCornerShape(12.dp),
                        color = primarySoft
                    ) {
                        Text(
                            text = if (hasCloudPassphrase) "Manage" else "Set",
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            color = primary,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }

    // 2. Spotlight Banner: Import Payment Statements
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(primary, primary.copy(alpha = 0.84f))
                )
            )
            .clickable {
                onDismiss()
                onOpenStatementImport()
            }
            .padding(horizontal = 16.dp, vertical = 15.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = CoreColors.Grayscale00.copy(alpha = 0.2f),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.UploadFile,
                        contentDescription = null,
                        tint = CoreColors.Grayscale00,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Import payment statements",
                    color = CoreColors.Grayscale00,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "PDF, CSV, Excel, Gmail alerts & UPI",
                    color = CoreColors.Grayscale00.copy(alpha = 0.86f),
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = CoreColors.Grayscale00.copy(alpha = 0.9f),
                modifier = Modifier.size(22.dp)
            )
        }
    }

    // 3. Monthly Financial Report (.pdf) Card
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = LedgeKitDesign.colors.surfacePrimary,
        border = BorderStroke(1.dp, outlineColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = errorColor.copy(alpha = 0.1f),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.PictureAsPdf,
                                contentDescription = null,
                                tint = errorColor,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Monthly PDF report",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Printable summary with charts",
                            style = MaterialTheme.typography.bodySmall,
                            color = LedgeKitDesign.colors.textSecondary
                        )
                    }
                }
                TextButton(
                    enabled = !isExportingPdf,
                    onClick = onOpenStatementExportOptions,
                    colors = ledgeKitTextButtonColors(),
                    shape = LedgeKitButtonShape
                ) {
                    Text("Options", fontWeight = FontWeight.SemiBold, fontSize = LedgeKitTextStyles.Body6.fontSize)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    enabled = !isExportingPdf,
                    onClick = { onExportMonthlyPdf(YearMonth.now(), state.transactions) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                ) {
                    Text(
                        text = if (isExportingPdf) "Exporting…" else "This month",
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
                Surface(
                    onClick = {
                        if (!isExportingPdf) onExportMonthlyPdf(YearMonth.now().minusMonths(1), state.transactions)
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = LedgeKitDesign.colors.surfaceSecondary.copy(alpha = 0.65f),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "Last month",
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            color = LedgeKitDesign.colors.textPrimary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }

    // 4. Local Files & Migration (Grouped 3-Row Card)
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = LedgeKitDesign.colors.surfacePrimary,
        border = BorderStroke(1.dp, outlineColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Local files & migration",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = LedgeKitDesign.colors.textSecondary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            )
            HorizontalDivider(color = outlineColor.copy(alpha = 0.7f))
            LocalBackupRow(
                title = "Cashew database",
                subtitle = "SQLite export (.sql)",
                leftLabel = "Import",
                leftPrimary = true,
                onLeftClick = onImportCashewSql,
                rightLabel = "Export",
                onRightClick = onExportCashewSql
            )
            HorizontalDivider(color = outlineColor.copy(alpha = 0.7f))
            LocalBackupRow(
                title = "Full snapshot",
                subtitle = "Complete LedgeKit backup (.json)",
                leftLabel = "Restore",
                leftPrimary = false,
                onLeftClick = onRequestRestoreLocalJson,
                rightLabel = "Export",
                onRightClick = onExportLocalJson
            )
            HorizontalDivider(color = outlineColor.copy(alpha = 0.7f))
            LocalBackupRow(
                title = "Spreadsheets & OrderVault",
                subtitle = "Table export & import (.csv)",
                leftLabel = "Import",
                leftPrimary = false,
                onLeftClick = onImportCsv,
                rightLabel = "Export",
                onRightClick = onExportCsv
            )
        }
    }
}

@Composable
private fun LocalBackupRow(
    title: String,
    subtitle: String,
    leftLabel: String,
    leftPrimary: Boolean,
    onLeftClick: () -> Unit,
    rightLabel: String,
    onRightClick: () -> Unit
) {
    val primary = LedgeKitDesign.colors.actionPrimary
    val primarySoft = LedgeKitDesign.colors.surfacePrimarySubtle.copy(alpha = 0.48f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = LedgeKitDesign.colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Surface(
                onClick = onLeftClick,
                shape = RoundedCornerShape(12.dp),
                color = if (leftPrimary) primary else LedgeKitDesign.colors.surfaceSecondary.copy(alpha = 0.7f)
            ) {
                Text(
                    text = leftLabel,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    color = if (leftPrimary) CoreColors.Grayscale00 else LedgeKitDesign.colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                )
            }
            Surface(
                onClick = onRightClick,
                shape = RoundedCornerShape(12.dp),
                color = primarySoft
            ) {
                Text(
                    text = rightLabel,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    fontWeight = FontWeight.SemiBold,
                    color = primary,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                )
            }
        }
    }
}
