package com.ledgekit.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ledgekit.app.viewmodel.FinanceUiState

@Composable
fun SettingsScreen(
    state: FinanceUiState,
    onToggleDark: () -> Unit,
    onToggleBiometricLock: (Boolean) -> Unit = {},
    onSelectAccent: (Long) -> Unit,
    onAddWallet: (String, Double, Long) -> Unit,
    onAddCategory: (String, Long?, Boolean, Long) -> Unit,
    onMergeCategories: (Long, Long) -> Unit,
    onImportCashewSql: () -> Unit,
    onBackupDriveJson: () -> Unit,
    onRestoreDriveJson: () -> Unit,
    onSignOut: () -> Unit,
    onExportCashewSql: () -> Unit,
    onExportCsv: () -> Unit,
    onImportCsv: () -> Unit
) {
    var showWalletDialog by remember { mutableStateOf(false) }
    var showCatDialog by remember { mutableStateOf(false) }
    var showMergeDialog by remember { mutableStateOf(false) }
    var showConfirmRestoreDrive by remember { mutableStateOf(false) }
    val accents = listOf(0xFF6366F1L, 0xFF10B981L, 0xFFEF4444L, 0xFFF59E0BL, 0xFFEC4899L, 0xFF0EA5E9L)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { Text("More & Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }

        // Direct Cashew .sql Database Import
        item {
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Import Official Cashew (.sql) Backup", fontWeight = FontWeight.Bold)
                    Text(
                        "Directly imports all wallets, categories, subcategories, transactions, budgets, goals, and auto-title rules from your Cashew SQLite export file.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Button(onClick = onImportCashewSql, modifier = Modifier.fillMaxWidth()) {
                        Text("Select Cashew .sql File")
                    }
                }
            }
        }

        // Signed-In Google Account & Dedicated Drive Sync
        item {
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(state.userName ?: "Google Account", fontWeight = FontWeight.Bold)
                            Text(state.userEmail ?: "Not signed in", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                        TextButton(onClick = onSignOut) { Text("Sign Out") }
                    }
                    Text(
                        "Backups are saved exclusively to this Google account's private Drive App Data folder.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = onBackupDriveJson, modifier = Modifier.weight(1f)) { Text("Sync to Drive") }
                        FilledTonalButton(onClick = { showConfirmRestoreDrive = true }, modifier = Modifier.weight(1f)) { Text("Restore Drive") }
                    }
                }
            }
        }

        // CSV Export & OrderVault Import
        item {
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("CSV & OrderVault Import", fontWeight = FontWeight.Bold)
                    Text(
                        "Import CSVs from the OrderVault Chrome Extension (Zomato, Swiggy, Zepto, Blinkit, Flipkart Min, Amazon Now) directly into your active wallet.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onExportCashewSql, modifier = Modifier.weight(1f)) { Text("Export .sql") }
                        FilledTonalButton(onClick = onExportCsv, modifier = Modifier.weight(1f)) { Text("Export CSV") }
                        OutlinedButton(onClick = onImportCsv, modifier = Modifier.weight(1f)) { Text("Import CSV") }
                    }
                }
            }
        }

        // Categories & Subcategories Manager + Merge Utility
        item {
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Categories & Subcategories (${state.categories.size})", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { showCatDialog = true }, modifier = Modifier.weight(1f)) { Text("+ Add Category") }
                        OutlinedButton(onClick = { showMergeDialog = true }, modifier = Modifier.weight(1f)) { Text("Merge Duplicates") }
                    }
                }
            }
        }

        // Wallets
        item {
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Wallets (${state.wallets.size})", fontWeight = FontWeight.Bold)
                        TextButton(onClick = { showWalletDialog = true }) { Text("+ Add Wallet") }
                    }
                    state.wallets.forEach { w -> Text("• ${w.name}", style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }

        // Security & Fingerprint Lock
        item {
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Fingerprint / App Lock", fontWeight = FontWeight.Bold)
                            Text(
                                "Require fingerprint, face, or device PIN when opening LedgeKit.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Switch(
                            checked = state.biometricLockEnabled,
                            onCheckedChange = { onToggleBiometricLock(it) }
                        )
                    }
                }
            }
        }

        // Appearance
        item {
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Dark Mode", fontWeight = FontWeight.SemiBold)
                        Switch(checked = state.darkTheme, onCheckedChange = { onToggleDark() })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        accents.forEach { hex ->
                            Box(modifier = Modifier.size(32.dp).clip(CircleShape).background(Color(hex)).clickable { onSelectAccent(hex) })
                        }
                    }
                }
            }
        }
    }

    if (showWalletDialog) {
        var name by remember { mutableStateOf("") }
        var bal by remember { mutableStateOf("0") }
        AlertDialog(
            onDismissRequest = { showWalletDialog = false },
            title = { Text("New Wallet") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Wallet Name") })
                    OutlinedTextField(value = bal, onValueChange = { bal = it }, label = { Text("Opening Balance (₹)") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        onAddWallet(name.trim(), bal.toDoubleOrNull() ?: 0.0, 0xFF0EA5E9)
                        showWalletDialog = false
                    }
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showWalletDialog = false }) { Text("Cancel") } }
        )
    }

    if (showCatDialog) {
        var name by remember { mutableStateOf("") }
        var isIncome by remember { mutableStateOf(false) }
        var selectedParentId by remember { mutableStateOf<Long?>(null) }
        val parents = state.categories.filter { it.parentCategoryId == null && it.isIncome == isIncome }

        AlertDialog(
            onDismissRequest = { showCatDialog = false },
            title = { Text("Add Category / Subcategory") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") })
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Income Category")
                        Switch(checked = isIncome, onCheckedChange = { isIncome = it; selectedParentId = null })
                    }
                    Text("Nest under Parent (optional):", style = MaterialTheme.typography.labelSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(selected = selectedParentId == null, onClick = { selectedParentId = null }, label = { Text("Top-Level") })
                        }
                        items(parents) { p ->
                            FilterChip(selected = selectedParentId == p.id, onClick = { selectedParentId = p.id }, label = { Text(p.name) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        val color = parents.firstOrNull { it.id == selectedParentId }?.colorHex ?: 0xFF6366F1
                        onAddCategory(name.trim(), selectedParentId, isIncome, color)
                        showCatDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showCatDialog = false }) { Text("Cancel") } }
        )
    }

    if (showMergeDialog) {
        var fromId by remember { mutableStateOf(state.categories.firstOrNull()?.id ?: 0L) }
        var toId by remember { mutableStateOf(state.categories.lastOrNull()?.id ?: 0L) }
        AlertDialog(
            onDismissRequest = { showMergeDialog = false },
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
                        onMergeCategories(fromId, toId)
                        showMergeDialog = false
                    }
                }) { Text("Merge") }
            },
            dismissButton = { TextButton(onClick = { showMergeDialog = false }) { Text("Cancel") } }
        )
    }

    if (showConfirmRestoreDrive) {
        AlertDialog(
            onDismissRequest = { showConfirmRestoreDrive = false },
            title = { Text("Restore Backup from Google Drive?") },
            text = {
                Text("This will replace all current local wallets, categories, transactions, budgets, and goals with the backup stored in your Google Drive.")
            },
            confirmButton = {
                Button(onClick = {
                    showConfirmRestoreDrive = false
                    onRestoreDriveJson()
                }) { Text("Replace & Restore") }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmRestoreDrive = false }) { Text("Cancel") }
            }
        )
    }
}
