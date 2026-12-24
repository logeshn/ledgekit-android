package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.components.LedgeKitInputShape
import com.ledgekit.app.ui.components.ledgeKitOutlinedTextFieldColors

import android.content.Context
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Title
import com.ledgekit.app.ui.components.LedgeKitModalDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.FxRateStore
import com.ledgekit.app.data.GoogleDriveAuthManager
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.ui.theme.D3Radii
import com.ledgekit.app.viewmodel.FinanceUiState
import java.util.Locale
import com.ledgekit.app.ui.components.CategoryIconBadge
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.ui.components.formatShortDate
import com.ledgekit.app.ui.components.ledgeKitPrimaryButtonColors
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsEditDataSheet(
    onSelectSection: (EditDataSection) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = D3Radii.Sheet, topEnd = D3Radii.Sheet),
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = LedgeKitDesign.colors.borderTertiary) }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Edit Data", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                EditDataGridTile(Icons.Default.AccountBalanceWallet, "Accounts", Modifier.weight(1f)) {
                    onSelectSection(EditDataSection.ACCOUNTS)
                }
                EditDataGridTile(Icons.Default.Category, "Categories", Modifier.weight(1f)) {
                    onSelectSection(EditDataSection.CATEGORIES)
                }
                EditDataGridTile(Icons.Default.Title, "Titles", Modifier.weight(1f)) {
                    onSelectSection(EditDataSection.TITLES)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                EditDataGridTile(Icons.Default.PieChart, "Budgets", Modifier.weight(1f)) {
                    onSelectSection(EditDataSection.BUDGETS)
                }
                EditDataGridTile(Icons.Default.Savings, "Goals", Modifier.weight(1f)) {
                    onSelectSection(EditDataSection.GOALS)
                }
                EditDataGridTile(Icons.Default.AccountBalance, "Long Term\nLoans", Modifier.weight(1f)) {
                    onSelectSection(EditDataSection.LOANS)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsQuickDrawerSheet(
    title: String,
    transactions: List<TransactionEntity>,
    state: FinanceUiState,
    onEditTx: (TransactionEntity) -> Unit,
    onMarkTxPaid: (TransactionEntity) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(topStart = D3Radii.Sheet, topEnd = D3Radii.Sheet),
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = LedgeKitDesign.colors.borderTertiary) }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            if (transactions.isEmpty()) {
                Text("No entries found here yet.", style = MaterialTheme.typography.bodySmall, color = LedgeKitDesign.colors.textSecondary)
            } else {
                val cs = LedgeKitDesign.colors
                LazyColumn(modifier = Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(transactions, key = { "qd_${it.id}" }) { tx ->
                        val catObj = state.categories.firstOrNull { it.id == tx.categoryId }
                        val parentObj = catObj?.parentCategoryId?.let { pid -> state.categories.firstOrNull { it.id == pid } }
                        val catLabel = if (parentObj != null) "${parentObj.name} › ${catObj.name}" else catObj?.name ?: "Other"
                        val catColor = Color(catObj?.colorHex ?: 0xFF2F66E8)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = cs.surfacePrimary,
                            border = BorderStroke(1.dp, cs.borderPrimary),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    onDismiss()
                                    onEditTx(tx)
                                }.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(catColor.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CategoryIconBadge(
                                        iconKey = catObj?.iconKey,
                                        fallbackEmoji = catLabel.take(2),
                                        size = 30.dp,
                                        emojiFontSize = 15.sp,
                                        categoryName = catObj?.name ?: catLabel,
                                        parentName = parentObj?.name,
                                        isIncome = tx.type == TxType.INCOME
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tx.title, fontWeight = FontWeight.SemiBold, color = cs.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "$catLabel • ${formatShortDate(tx.dateMillis)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (!tx.isPaid) {
                                        TextButton(onClick = { onMarkTxPaid(tx) }, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("Pay", fontSize = LedgeKitTextStyles.Micro.fontSize) }
                                    }
                                    Text(formatINR(tx.amount), fontWeight = FontWeight.SemiBold, color = cs.textPrimary)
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

@Composable
internal fun SettingsEditNameDialog(
    currentName: String?,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var draftName by remember {
        mutableStateOf(
            currentName?.takeIf { !it.equals("Local User", ignoreCase = true) }.orEmpty()
        )
    }
    LedgeKitModalDialog(
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        onDismissRequest = onDismiss,
        title = { Text("Your Display Name", fontWeight = FontWeight.SemiBold) },
        text = {
            OutlinedTextField(
                value = draftName,
                onValueChange = { if (it.length <= 40) draftName = it },
                singleLine = true,
                placeholder = { Text("Enter your name") },
                modifier = Modifier.fillMaxWidth(),
                shape = LedgeKitInputShape,
                colors = ledgeKitOutlinedTextFieldColors()
            )
        },
        confirmButton = {
            Button(
                enabled = draftName.trim().isNotEmpty(),
                onClick = { onSave(draftName.trim()) },
                colors = ledgeKitPrimaryButtonColors(),
                shape = LedgeKitButtonShape
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("Cancel") }
        }
    )
}

@Composable
internal fun SettingsMergeCategoriesDialog(
    state: FinanceUiState,
    onMerge: (Long, Long) -> Unit,
    onDismiss: () -> Unit
) {
    var fromId by remember { mutableStateOf(state.categories.firstOrNull()?.id ?: 0L) }
    var toId by remember { mutableStateOf(state.categories.lastOrNull()?.id ?: 0L) }
    LedgeKitModalDialog(
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        onDismissRequest = onDismiss,
        title = { Text("Merge Overlapping Categories") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Move all transactions from:", style = MaterialTheme.typography.labelSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(state.categories) { c ->
                        FilterChip(selected = fromId == c.id, onClick = { fromId = c.id }, label = { Text(c.name) })
                    }
                }
                Text("Into target category:", style = MaterialTheme.typography.labelSmall)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(state.categories) { c ->
                        FilterChip(selected = toId == c.id, onClick = { toId = c.id }, label = { Text(c.name) })
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (fromId != toId) {
                    onMerge(fromId, toId)
                    onDismiss()
                }
            }, colors = ledgeKitPrimaryButtonColors(), shape = LedgeKitButtonShape) { Text("Merge") }
        },
        dismissButton = { TextButton(onClick = onDismiss, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("Cancel") } }
    )
}

@Composable
internal fun SettingsCurrencyPickerDialog(
    ctx: Context,
    displayCurrencyCode: String,
    onCurrencySelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    LedgeKitModalDialog(
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        onDismissRequest = onDismiss,
        title = { Text("Display Currency") },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(FxRateStore.SUPPORTED_CURRENCIES, key = { it.code }) { cur ->
                    val selected = cur.code == displayCurrencyCode
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) LedgeKitDesign.colors.surfacePrimarySubtle else Color.Transparent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                FxRateStore.setDisplayCurrencyCode(ctx, cur.code)
                                onCurrencySelected(cur.code)
                                Toast.makeText(ctx, "Display currency: ${cur.code} (${cur.symbol})", Toast.LENGTH_SHORT).show()
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${cur.code} (${cur.symbol}) • ${cur.name}", fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, fontSize = LedgeKitTextStyles.Body6.fontSize)
                            if (selected) {
                                Text("Active", color = LedgeKitDesign.colors.actionPrimary, fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("Close") }
        }
    )
}

@Composable
internal fun SettingsFxTableDialog(
    ctx: Context,
    fxRatesVersion: Int,
    onRatesUpdated: () -> Unit,
    onDismiss: () -> Unit
) {
    val currentRates = remember(ctx, fxRatesVersion) { FxRateStore.getEffectiveRatesToInr(ctx) }
    val nonInrCurrencies = remember { FxRateStore.SUPPORTED_CURRENCIES.filter { it.code != "INR" } }
    val draftInputs = remember(fxRatesVersion) {
        mutableStateMapOf<String, String>().apply {
            nonInrCurrencies.forEach { c ->
                put(c.code, String.format(Locale.US, "%.2f", currentRates[c.code] ?: c.defaultRateToInr))
            }
        }
    }
    LedgeKitModalDialog(
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        onDismissRequest = onDismiss,
        title = { Text("Offline FX Rates (1 Unit → ₹)") },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 340.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(nonInrCurrencies, key = { it.code }) { cur ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("1 ${cur.code} (${cur.symbol})", modifier = Modifier.width(86.dp), fontWeight = FontWeight.SemiBold, fontSize = LedgeKitTextStyles.Caption5.fontSize)
                        OutlinedTextField(
                            value = draftInputs[cur.code] ?: "",
                            onValueChange = { draftInputs[cur.code] = it },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            prefix = { Text("₹") },
                            shape = LedgeKitInputShape,
                            colors = ledgeKitOutlinedTextFieldColors()
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    nonInrCurrencies.forEach { cur ->
                        val parsed = draftInputs[cur.code]?.trim()?.toDoubleOrNull()
                        if (parsed != null && parsed.isFinite() && parsed > 0.0) {
                            FxRateStore.setCustomRateToInr(ctx, cur.code, parsed)
                        }
                    }
                    onRatesUpdated()
                    onDismiss()
                    Toast.makeText(ctx, "Offline FX rates saved ✓", Toast.LENGTH_SHORT).show()
                },
                colors = ledgeKitPrimaryButtonColors(),
                shape = LedgeKitButtonShape
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                TextButton(
                    onClick = {
                        FxRateStore.resetCustomRates(ctx)
                        onRatesUpdated()
                        Toast.makeText(ctx, "FX rates reset to defaults", Toast.LENGTH_SHORT).show()
                    },
                    colors = ledgeKitTextButtonColors(),
                    shape = LedgeKitButtonShape
                ) { Text("Reset") }
                TextButton(onClick = onDismiss, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("Cancel") }
            }
        }
    )
}

@Composable
internal fun SettingsBackupPassphraseDialog(
    ctx: Context,
    hasCloudPassphrase: Boolean,
    onPassphraseChanged: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var pass1 by remember { mutableStateOf("") }
    var pass2 by remember { mutableStateOf("") }
    var errMsg by remember { mutableStateOf<String?>(null) }
    LedgeKitModalDialog(
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        onDismissRequest = onDismiss,
        title = { Text("Drive Backup Passphrase") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Encrypts Google Drive backups with AES-256-GCM so you can safely restore on another phone. Keep this passphrase safe — it cannot be recovered.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LedgeKitDesign.colors.textSecondary
                )
                OutlinedTextField(
                    value = pass1,
                    onValueChange = { pass1 = it; errMsg = null },
                    label = { Text("Passphrase (min 6 chars)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    shape = LedgeKitInputShape,
                    colors = ledgeKitOutlinedTextFieldColors()
                )
                OutlinedTextField(
                    value = pass2,
                    onValueChange = { pass2 = it; errMsg = null },
                    label = { Text("Confirm Passphrase") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    shape = LedgeKitInputShape,
                    colors = ledgeKitOutlinedTextFieldColors()
                )
                errMsg?.let { msg ->
                    Text(msg, color = CoreColors.Red500, style = MaterialTheme.typography.bodySmall)
                }
                if (hasCloudPassphrase) {
                    TextButton(
                        onClick = {
                            GoogleDriveAuthManager.saveBackupPassphrase(ctx, "")
                            onPassphraseChanged(false)
                            onDismiss()
                            Toast.makeText(ctx, "Cloud backup passphrase cleared", Toast.LENGTH_SHORT).show()
                        },
                        colors = ledgeKitTextButtonColors(),
                        shape = LedgeKitButtonShape
                    ) {
                        Text("Disable & Clear Saved Passphrase", color = CoreColors.Red500)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = pass1.trim()
                    when {
                        trimmed.length < 6 -> errMsg = "Passphrase must be at least 6 characters."
                        trimmed != pass2.trim() -> errMsg = "Passphrases do not match."
                        else -> {
                            runCatching {
                                GoogleDriveAuthManager.saveBackupPassphrase(ctx, trimmed)
                            }.onSuccess {
                                onPassphraseChanged(true)
                                onDismiss()
                                Toast.makeText(ctx, "Drive backup encryption enabled ✓", Toast.LENGTH_SHORT).show()
                            }.onFailure { err ->
                                errMsg = err.message ?: "Unable to encrypt passphrase with Android Keystore."
                            }
                        }
                    }
                },
                colors = ledgeKitPrimaryButtonColors(),
                shape = LedgeKitButtonShape
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("Cancel") }
        }
    )
}

@Composable
internal fun SettingsConfirmRestoreDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    LedgeKitModalDialog(
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            Button(onClick = {
                onDismiss()
                onConfirm()
            }, colors = ledgeKitPrimaryButtonColors(), shape = LedgeKitButtonShape) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("Cancel") } }
    )
}
