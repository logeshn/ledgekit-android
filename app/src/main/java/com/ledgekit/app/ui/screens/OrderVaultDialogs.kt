package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.components.LedgeKitDatePickerDialog
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import com.ledgekit.app.ui.components.LedgeKitModalDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.OrderVaultStore
import com.ledgekit.app.data.WalletEntity
import java.time.LocalDate
import java.time.ZoneId
import com.ledgekit.app.ui.components.ledgeKitOutlinedButtonColors
import com.ledgekit.app.ui.components.ledgeKitPrimaryButtonColors
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape
import com.ledgekit.app.ui.components.ledgeKitCheckboxColors
import com.ledgekit.app.ui.components.ledgeKitSwitchColors

@Composable
internal fun OrderVaultSyncControlsDialog(
    context: Context,
    autoSyncEnabled: Boolean,
    onAutoSyncChange: (Boolean) -> Unit,
    syncStartDateMillis: Long,
    onSyncStartDateChange: (Long) -> Unit,
    includeAllOlder: Boolean,
    onIncludeAllOlderChange: (Boolean) -> Unit,
    wallets: List<WalletEntity>,
    syncWalletId: Long?,
    onSyncWalletChange: (Long) -> Unit,
    smartCategoryEnabled: Boolean,
    onSmartCategoryChange: (Boolean) -> Unit,
    expenseCategories: List<CategoryEntity>,
    syncCategoryId: Long?,
    onSyncCategoryChange: (Long) -> Unit,
    onResetSyncStatus: () -> Unit,
    onDismiss: () -> Unit
) {
    var showSyncStartDatePicker by remember { mutableStateOf(false) }
    LedgeKitModalDialog(
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        onDismissRequest = onDismiss,
        title = { Text("Sync Controls", fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-Sync New Orders", fontWeight = FontWeight.SemiBold, fontSize = LedgeKitTextStyles.Body6.fontSize)
                        Text("Automatically add newly captured orders to LedgeKit", fontSize = LedgeKitTextStyles.Micro.fontSize, color = LedgeKitDesign.colors.textSecondary)
                    }
                    Switch(
                        checked = autoSyncEnabled,
                        onCheckedChange = { enabled ->
                            onAutoSyncChange(enabled)
                            OrderVaultStore.setAutoSyncEnabled(context, enabled)
                        },
                        colors = ledgeKitSwitchColors()
                    )
                }

                // Sync Start Date + Include All Older Checkbox
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (showSyncStartDatePicker) {
                            LedgeKitDatePickerDialog(
                                initialMillis = syncStartDateMillis,
                                title = "Select Sync Start Date",
                                onSelectDate = { y, m1, d ->
                                    val zone = ZoneId.systemDefault()
                                    val picked = LocalDate.of(y, m1, d)
                                        .atStartOfDay(zone)
                                        .toInstant()
                                        .toEpochMilli()
                                    onSyncStartDateChange(picked)
                                    OrderVaultStore.setSyncStartDateMillis(context, picked)
                                    showSyncStartDatePicker = false
                                },
                                onDismiss = { showSyncStartDatePicker = false }
                            )
                        }
                        Text("Sync Start Date", fontWeight = FontWeight.SemiBold, fontSize = LedgeKitTextStyles.Body6.fontSize)
                        OutlinedButton(
                            enabled = !includeAllOlder,
                            onClick = { showSyncStartDatePicker = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(30.dp),
                            colors = ledgeKitOutlinedButtonColors(),
                            shape = LedgeKitButtonShape
                        ) {
                            Text(DateTimeFormatters.formatDayMonthYear(syncStartDateMillis), fontSize = LedgeKitTextStyles.Micro.fontSize)
                        }
                    }

                    if (!includeAllOlder) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val presets = listOf("Today" to 0, "7D" to 7, "30D" to 30, "90D" to 90)
                            items(presets) { (lbl, daysBack) ->
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        val zone = ZoneId.systemDefault()
                                        val c = LocalDate.now(zone)
                                            .minusDays(daysBack.toLong())
                                            .atStartOfDay(zone)
                                            .toInstant()
                                            .toEpochMilli()
                                        onSyncStartDateChange(c)
                                        OrderVaultStore.setSyncStartDateMillis(context, c)
                                    },
                                    label = { Text(lbl, fontSize = LedgeKitTextStyles.Micro.fontSize) }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val next = !includeAllOlder
                                onIncludeAllOlderChange(next)
                                OrderVaultStore.setIncludeAllOlder(context, next)
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = includeAllOlder,
                            onCheckedChange = { checked ->
                                onIncludeAllOlderChange(checked)
                                OrderVaultStore.setIncludeAllOlder(context, checked)
                            },
                            colors = ledgeKitCheckboxColors()
                        )
                        Text("Include all older orders (ignore start date)", fontSize = LedgeKitTextStyles.Caption5.fontSize)
                    }
                }

                if (wallets.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Target Wallet", fontWeight = FontWeight.SemiBold, fontSize = LedgeKitTextStyles.Body6.fontSize)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(wallets) { w ->
                                FilterChip(
                                    selected = syncWalletId == w.id,
                                    onClick = {
                                        onSyncWalletChange(w.id)
                                        OrderVaultStore.setSyncWalletId(context, w.id)
                                    },
                                    label = { Text(w.name, fontSize = LedgeKitTextStyles.Caption5.fontSize) }
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Smart Auto-Category", fontWeight = FontWeight.SemiBold, fontSize = LedgeKitTextStyles.Body6.fontSize)
                        Text("Maps Dinner/Lunch/Breakfast, Snacks, Tea & Groceries automatically", fontSize = LedgeKitTextStyles.Micro.fontSize, color = LedgeKitDesign.colors.textSecondary)
                    }
                    Switch(
                        checked = smartCategoryEnabled,
                        onCheckedChange = { enabled ->
                            onSmartCategoryChange(enabled)
                            OrderVaultStore.setSmartCategoryEnabled(context, enabled)
                        },
                        colors = ledgeKitSwitchColors()
                    )
                }

                if (!smartCategoryEnabled && expenseCategories.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Fixed Override Category", fontWeight = FontWeight.SemiBold, fontSize = LedgeKitTextStyles.Body6.fontSize)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(expenseCategories) { c ->
                                FilterChip(
                                    selected = syncCategoryId == c.id,
                                    onClick = {
                                        onSyncCategoryChange(c.id)
                                        OrderVaultStore.setSyncCategoryId(context, c.id)
                                    },
                                    label = { Text(c.name, fontSize = LedgeKitTextStyles.Caption5.fontSize) }
                                )
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = onResetSyncStatus,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ledgeKitOutlinedButtonColors(),
                    shape = LedgeKitButtonShape
                ) {
                    Text("Reset Sync Status (Allow Re-Sync)", fontSize = LedgeKitTextStyles.Caption5.fontSize, color = CoreColors.Red400)
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, colors = ledgeKitPrimaryButtonColors(), shape = LedgeKitButtonShape) { Text("Done") }
        }
    )
}

@Composable
internal fun OrderVaultConfirmRemoveSyncedDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    LedgeKitModalDialog(
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        onDismissRequest = onDismiss,
        title = { Text("Remove Synced OrderVault Entries?", fontWeight = FontWeight.SemiBold) },
        text = {
            Text(
                "This removes transactions created by OrderVault sync and unlinks manual entries merged in v3.5.15+. Note: manual entries merged in versions prior to v3.5.15 cannot be distinguished from app-created synced rows and will also be removed — back up first if you merged older manual transactions.",
                fontSize = LedgeKitTextStyles.Body6.fontSize
            )
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = CoreColors.Red500),
                onClick = {
                    onDismiss()
                    onConfirm()
                },
                shape = LedgeKitButtonShape
            ) { Text("Remove & Reset") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("Cancel") }
        }
    )
}

@Composable
internal fun OrderVaultConfirmClearVaultDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    LedgeKitModalDialog(
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        onDismissRequest = onDismiss,
        title = { Text("Clear Captured Orders?") },
        text = { Text("This clears all captured orders stored in OrderVault on this device. Already-synced transactions in your ledger will not be affected.") },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    onConfirm()
                },
                colors = ledgeKitTextButtonColors(),
                shape = LedgeKitButtonShape
            ) { Text("Clear All", color = CoreColors.Red400) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("Cancel") }
        }
    )
}

@Composable
internal fun OrderVaultConfirmRepairSyncedDialog(
    syncedCount: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    LedgeKitModalDialog(
        containerColor = LedgeKitDesign.colors.surfacePrimary,
        titleContentColor = LedgeKitDesign.colors.textPrimary,
        textContentColor = LedgeKitDesign.colors.textSecondary,
        onDismissRequest = onDismiss,
        title = { Text("Repair Synced Orders?") },
        text = {
            Text("This will check $syncedCount OrderVault-synced transactions to fix categories/dates and remove failed or duplicate synced entries. Manual entries are not affected.")
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    onConfirm()
                },
                colors = ledgeKitTextButtonColors(),
                shape = LedgeKitButtonShape
            ) { Text("Run Repair") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("Cancel") }
        }
    )
}
