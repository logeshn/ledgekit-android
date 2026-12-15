package com.ledgekit.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.ledgekit.app.data.LedgerQueries
import com.ledgekit.app.data.Money
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.BudgetEntity
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.BudgetRolloverEngine
import com.ledgekit.app.data.FeatureFlagsStore
import com.ledgekit.app.data.GoalEntity
import androidx.compose.material.icons.filled.Savings
import com.ledgekit.app.ui.components.LedgeKitAnimatedAmount
import com.ledgekit.app.ui.components.LedgeKitButton
import com.ledgekit.app.ui.components.LedgeKitButtonSize
import com.ledgekit.app.ui.components.LedgeKitButtonType
import com.ledgekit.app.ui.components.LedgeKitCard
import com.ledgekit.app.ui.components.LedgeKitEmptyState
import com.ledgekit.app.ui.components.LedgeKitProgressBar
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitRadius
import com.ledgekit.app.ui.theme.LedgeKitSpacing
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.viewmodel.FinanceUiState

@Composable
fun BudgetsGoalsScreen(
    state: FinanceUiState,
    onAddBudget: (String, Double, Long?, Long) -> Unit,
    onDeleteBudget: (BudgetEntity) -> Unit,
    onAddGoal: (String, Double, Double, Long) -> Unit,
    onContributeGoal: (GoalEntity, Double) -> Unit,
    onDeleteGoal: (GoalEntity) -> Unit
) {
    val ctx = LocalContext.current
    var showBudgetDialog by remember { mutableStateOf(false) }
    var showGoalDialog by remember { mutableStateOf(false) }
    val rolloverEnabled by remember(ctx) { FeatureFlagsStore.budgetRolloverFlow(ctx) }.collectAsStateWithLifecycle()
    val nowMillis = System.currentTimeMillis()
    val todayKey = DateTimeFormatters.formatIsoDate(nowMillis)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Budgets", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(
                        selected = rolloverEnabled,
                        onClick = {
                            FeatureFlagsStore.setBudgetRolloverEnabled(ctx, !rolloverEnabled)
                        },
                        label = { Text("Monthly rollover") }
                    )
                    LedgeKitButton(
                        text = "Add budget",
                        onClick = { showBudgetDialog = true },
                        type = LedgeKitButtonType.Primary,
                        size = LedgeKitButtonSize.Sm,
                        leadingIcon = Icons.Default.Add
                    )
                }
            }
        }

        val visibleBudgets = if (state.selectedWalletId == null) {
            val primaryIds = LedgerQueries.primaryCurrencyWalletIds(state.wallets)
            if (primaryIds.isEmpty()) state.budgets
            else state.budgets.filter { it.walletId == null || it.walletId in primaryIds }
        } else {
            state.budgets.filter { it.walletId == null || it.walletId == state.selectedWalletId }
        }
        items(visibleBudgets, key = { "b_${it.id}" }) { b ->
            val budgetCurrencySymbol = state.wallets.firstOrNull { it.id == (b.walletId ?: state.selectedWalletId) }
                ?.currencySymbol?.ifBlank { null }
                ?: state.totalBalanceCurrencySymbol
            val rolloverStatus = remember(b, state.categories, state.transactions, state.wallets, state.selectedWalletId, rolloverEnabled, todayKey) {
                BudgetRolloverEngine.compute(
                    budget = b,
                    categories = state.categories,
                    transactions = state.transactions,
                    rolloverEnabled = rolloverEnabled,
                    wallets = state.wallets,
                    selectedWalletId = state.selectedWalletId,
                    nowMillis = nowMillis
                )
            }
            val spent = rolloverStatus.currentMonthSpentPaise / 100.0
            val effectiveLimit = rolloverStatus.effectiveLimitPaise / 100.0
            val rolloverBonus = rolloverStatus.rolloverPaise / 100.0
            val pct = rolloverStatus.utilizationRatio
            val cs = LedgeKitDesign.colors
            LedgeKitCard(radius = LedgeKitRadius.R16) {
                Column(modifier = Modifier.padding(LedgeKitSpacing.S200), verticalArrangement = Arrangement.spacedBy(LedgeKitSpacing.S75)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(b.name, fontWeight = FontWeight.Bold)
                            val scopeLabel = if (b.categoryId == null) "All Categories (unscoped)" else state.categoryDisplayName(b.categoryId)
                            Text(
                                text = scopeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (rolloverStatus.isOverBudget) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (rolloverEnabled && rolloverBonus > 0.0) {
                                Text(
                                    text = "+${formatINR(rolloverBonus, budgetCurrencySymbol)} rolled over from last month (limit ${formatINR(effectiveLimit, budgetCurrencySymbol)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF10B981)
                                )
                            }
                        }
                        IconButton(onClick = { onDeleteBudget(b) }, modifier = Modifier.size(44.dp)) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", modifier = Modifier.size(18.dp))
                        }
                    }
                    LedgeKitProgressBar(
                        progress = pct,
                        color = if (rolloverStatus.isOverBudget) cs.textError else Color(b.colorHex)
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        LedgeKitAnimatedAmount(
                            amount = spent,
                            prefix = "Spent ",
                            formatter = { formatINR(it, budgetCurrencySymbol) },
                            color = cs.textSecondary,
                            style = LedgeKitTextStyles.Caption4
                        )
                        LedgeKitAnimatedAmount(
                            amount = rolloverStatus.remainingPaise / 100.0,
                            prefix = "Left ",
                            formatter = { formatINR(it, budgetCurrencySymbol) },
                            color = cs.textPrimary,
                            style = LedgeKitTextStyles.Caption3
                        )
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(LedgeKitSpacing.S75))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Savings goals", style = LedgeKitTextStyles.Heading6, color = LedgeKitDesign.colors.textPrimary)
                LedgeKitButton(
                    text = "Add goal",
                    onClick = { showGoalDialog = true },
                    type = LedgeKitButtonType.Secondary,
                    size = LedgeKitButtonSize.Sm,
                    leadingIcon = Icons.Default.Add
                )
            }
        }

        if (state.goals.isEmpty()) {
            item {
                LedgeKitEmptyState(
                    icon = Icons.Default.Savings,
                    title = "No savings goals yet",
                    description = "Set a target amount for an emergency fund, travel plan, or purchase and track contributions each month.",
                    actionLabel = "Create savings goal",
                    onAction = { showGoalDialog = true }
                )
            }
        }

        items(state.goals, key = { "g_${it.id}" }) { g ->
            val pct = (g.savedAmount / g.targetAmount.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
            LedgeKitCard(radius = LedgeKitRadius.R16) {
                Column(modifier = Modifier.padding(LedgeKitSpacing.S200), verticalArrangement = Arrangement.spacedBy(LedgeKitSpacing.S75)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(g.name, style = LedgeKitTextStyles.Title3, color = LedgeKitDesign.colors.textPrimary)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LedgeKitSpacing.S50)) {
                            LedgeKitButton(
                                text = "+${state.totalBalanceCurrencySymbol}500",
                                onClick = { onContributeGoal(g, 500.0) },
                                type = LedgeKitButtonType.Secondary,
                                size = LedgeKitButtonSize.Xsm
                            )
                            IconButton(onClick = { onDeleteGoal(g) }, modifier = Modifier.size(44.dp)) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    LedgeKitProgressBar(
                        progress = pct,
                        color = Color(g.colorHex)
                    )
                    Text("${formatINR(g.savedAmount, state.totalBalanceCurrencySymbol)} of ${formatINR(g.targetAmount, state.totalBalanceCurrencySymbol)} (${(pct * 100).toInt()}%)", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }

    val activeSym = state.totalBalanceCurrencySymbol.ifBlank { "₹" }
    if (showBudgetDialog) {
        var name by remember { mutableStateOf("") }
        var limit by remember { mutableStateOf("") }
        var selectedCategoryId by remember { mutableStateOf<Long?>(null) }
        val expenseCategories = remember(state.categories) { state.categories.filter { !it.isIncome } }
        AlertDialog(
            onDismissRequest = { showBudgetDialog = false },
            title = { Text("New Monthly Budget") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Budget Name") }, singleLine = true)
                    OutlinedTextField(
                        value = limit,
                        onValueChange = { limit = it },
                        label = { Text("Limit ($activeSym)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    Text("Category scope", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item(key = "cat_all") {
                            FilterChip(
                                selected = selectedCategoryId == null,
                                onClick = { selectedCategoryId = null },
                                label = { Text("All Categories") }
                            )
                        }
                        items(expenseCategories, key = { "bcat_${it.id}" }) { cat ->
                            FilterChip(
                                selected = selectedCategoryId == cat.id,
                                onClick = { selectedCategoryId = cat.id },
                                label = { Text(cat.name) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = limit.trim().toDoubleOrNull()
                    if (name.isNotBlank() && amt != null && amt > 0.0 && Money.isValidAmount(amt)) {
                        onAddBudget(name.trim(), amt, selectedCategoryId, 0xFF10B981)
                        showBudgetDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showBudgetDialog = false }) { Text("Cancel") } }
        )
    }

    if (showGoalDialog) {
        var name by remember { mutableStateOf("") }
        var target by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showGoalDialog = false },
            title = { Text("New Savings Goal") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Goal Name") }, singleLine = true)
                    OutlinedTextField(
                        value = target,
                        onValueChange = { target = it },
                        label = { Text("Target Amount ($activeSym)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = target.trim().toDoubleOrNull()
                    if (name.isNotBlank() && amt != null && amt > 0.0 && Money.isValidAmount(amt)) {
                        onAddGoal(name.trim(), amt, 0.0, 0xFF3B82F6)
                        showGoalDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showGoalDialog = false }) { Text("Cancel") } }
        )
    }
}
