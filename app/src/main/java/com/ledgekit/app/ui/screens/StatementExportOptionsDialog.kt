package com.ledgekit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TransactionTagEngine
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import com.ledgekit.app.ui.components.ledgeKitOutlinedButtonColors
import com.ledgekit.app.ui.components.ledgeKitSwitchColors

data class StatementExportOptions(
    val yearMonth: YearMonth,
    val walletId: Long?,
    val tagFilter: String?,
    val includeTransfers: Boolean
)

internal fun filterTransactionsForStatementExport(
    transactions: List<TransactionEntity>,
    options: StatementExportOptions
): List<TransactionEntity> {
    return transactions.filter { tx ->
        val walletOk = options.walletId == null ||
            tx.walletId == options.walletId ||
            tx.toWalletId == options.walletId
        val transferOk = options.includeTransfers || tx.type != TxType.TRANSFER
        val tagOk = options.tagFilter.isNullOrBlank() ||
            options.tagFilter in TransactionTagEngine.extractTags(tx.note)
        walletOk && transferOk && tagOk
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun StatementExportOptionsDialog(
    wallets: List<WalletEntity>,
    transactions: List<TransactionEntity>,
    isExporting: Boolean,
    onDismiss: () -> Unit,
    onExport: (StatementExportOptions) -> Unit
) {
    val cs = LedgeKitDesign.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val currentYm = remember { YearMonth.now() }
    var selectedYm by remember { mutableStateOf(currentYm) }
    var selectedWalletId by remember { mutableStateOf<Long?>(null) }
    var selectedTag by remember { mutableStateOf<String?>(null) }
    var includeTransfers by remember { mutableStateOf(true) }

    val availableTags = remember(transactions) {
        TransactionTagEngine.allTags(transactions).take(12).map { it.first }
    }
    val ymLabel = remember(selectedYm) {
        "${selectedYm.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} ${selectedYm.year}"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = cs.surfacePrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = cs.borderTertiary) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Statement Export Options",
                color = cs.textPrimary,
                fontSize = LedgeKitTextStyles.Title1.fontSize,
                fontWeight = FontWeight.SemiBold
            )

            // Month & Year Picker
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Statement month",
                    color = cs.textSecondary,
                    fontSize = LedgeKitTextStyles.Caption5.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = cs.surfaceSecondary,
                    border = BorderStroke(1.dp, cs.borderPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { selectedYm = selectedYm.minusMonths(1) }) {
                            Icon(Icons.Default.ChevronLeft, contentDescription = "Previous month")
                        }
                        Text(
                            text = ymLabel,
                            color = cs.textPrimary,
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                        IconButton(
                            enabled = selectedYm.isBefore(currentYm),
                            onClick = { selectedYm = selectedYm.plusMonths(1) }
                        ) {
                            Icon(Icons.Default.ChevronRight, contentDescription = "Next month")
                        }
                    }
                }
            }

            // Account Filter
            if (wallets.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Account",
                        color = cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExportOptionPill(
                            label = "All Accounts",
                            selected = selectedWalletId == null,
                            onClick = { selectedWalletId = null }
                        )
                        wallets.forEach { w ->
                            ExportOptionPill(
                                label = w.name,
                                selected = selectedWalletId == w.id,
                                onClick = { selectedWalletId = w.id }
                            )
                        }
                    }
                }
            }

            // Tag Filter
            if (availableTags.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Filter by #tag (optional)",
                        color = cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ExportOptionPill(
                            label = "All Tags",
                            selected = selectedTag == null,
                            onClick = { selectedTag = null }
                        )
                        availableTags.forEach { tag ->
                            ExportOptionPill(
                                label = "#$tag",
                                selected = selectedTag == tag,
                                onClick = { selectedTag = if (selectedTag == tag) null else tag }
                            )
                        }
                    }
                }
            }

            // Include Transfers Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Include transfers",
                        color = cs.textPrimary,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Turn off for a pure income & expense statement",
                        color = cs.textSecondary,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize
                    )
                }
                Switch(
                    checked = includeTransfers,
                    onCheckedChange = { includeTransfers = it },
                    colors = ledgeKitSwitchColors()
                )
            }

            HorizontalDivider(color = cs.borderPrimary)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.weight(1f).height(48.dp),
                    colors = ledgeKitOutlinedButtonColors()
                ) {
                    Text("Cancel", fontWeight = FontWeight.SemiBold)
                }
                Button(
                    enabled = !isExporting,
                    onClick = {
                        onExport(
                            StatementExportOptions(
                                yearMonth = selectedYm,
                                walletId = selectedWalletId,
                                tagFilter = selectedTag,
                                includeTransfers = includeTransfers
                            )
                        )
                    },
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cs.actionPrimary,
                        contentColor = CoreColors.Grayscale00
                    ),
                    modifier = Modifier.weight(1.45f).height(48.dp)
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isExporting) "Exporting…" else "Export PDF", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ExportOptionPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (selected) cs.actionPrimary.copy(alpha = 0.16f) else cs.surfaceSecondary,
        border = BorderStroke(1.dp, if (selected) cs.actionPrimary else cs.borderPrimary),
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            color = if (selected) cs.textInfo else cs.textSecondary,
            fontSize = LedgeKitTextStyles.Caption5.fontSize,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}
