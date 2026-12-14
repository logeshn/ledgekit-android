package com.ledgekit.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.BudgetEntity
import com.ledgekit.app.data.BudgetRolloverEngine
import com.ledgekit.app.data.FeatureFlagsStore
import com.ledgekit.app.data.GoalEntity
import com.ledgekit.app.ui.components.D3AnimatedMoneyText
import com.ledgekit.app.ui.components.D3SectionTag
import com.ledgekit.app.ui.components.D3SpringProgressBar
import com.ledgekit.app.ui.components.D3SurfaceCard
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.theme.D3Colors
import com.ledgekit.app.ui.theme.D3Radii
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
    var rolloverEnabled by remember(ctx) { mutableStateOf(FeatureFlagsStore.isBudgetRolloverEnabled(ctx)) }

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
                            rolloverEnabled = !rolloverEnabled
                            FeatureFlagsStore.setBudgetRolloverEnabled(ctx, rolloverEnabled)
                        },
                        label = { Text("Rollover") }
                    )
                    FilledTonalButton(onClick = { showBudgetDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Budget")
                    }
                }
            }
        }

        items(state.budgets, key = { "b_${it.id}" }) { b ->
            val rolloverStatus = remember(b, state.categories, state.transactions, rolloverEnabled) {
                BudgetRolloverEngine.compute(
                    budget = b,
                    categories = state.categories,
                    transactions = state.transactions,
                    rolloverEnabled = rolloverEnabled
                )
            }
            val spent = rolloverStatus.currentMonthSpentPaise / 100.0
            val effectiveLimit = rolloverStatus.effectiveLimitPaise / 100.0
            val rolloverBonus = rolloverStatus.rolloverPaise / 100.0
            val pct = rolloverStatus.utilizationRatio
            D3SurfaceCard(cornerRadius = D3Radii.Panel) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                    text = "+${formatINR(rolloverBonus)} rolled over from last month (limit ${formatINR(effectiveLimit)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF10B981)
                                )
                            }
                        }
                        IconButton(onClick = { onDeleteBudget(b) }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", modifier = Modifier.size(18.dp))
                        }
                    }
                    D3SpringProgressBar(
                        progress = pct,
                        color = if (rolloverStatus.isOverBudget) D3Colors.Error else Color(b.colorHex)
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        D3AnimatedMoneyText(
                            amount = spent,
                            prefix = "Spent: ",
                            style = MaterialTheme.typography.bodySmall
                        )
                        D3AnimatedMoneyText(
                            amount = rolloverStatus.remainingPaise / 100.0,
                            prefix = "Left: ",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(8.dp))
            D3SectionTag(text = "Savings Goals")
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Savings Goals", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                FilledTonalButton(onClick = { showGoalDialog = true }) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Goal")
                }
            }
        }

        if (state.goals.isEmpty()) {
            item { Text("No goals yet. Tap + Goal to track a savings target.", style = MaterialTheme.typography.bodySmall) }
        }

        items(state.goals, key = { "g_${it.id}" }) { g ->
            val pct = (g.savedAmount / g.targetAmount.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
            D3SurfaceCard(cornerRadius = D3Radii.Panel) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(g.name, fontWeight = FontWeight.Bold)
                        Row {
                            TextButton(onClick = { onContributeGoal(g, 500.0) }) { Text("+₹500") }
                            IconButton(onClick = { onDeleteGoal(g) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    D3SpringProgressBar(
                        progress = pct,
                        color = Color(g.colorHex)
                    )
                    Text("${formatINR(g.savedAmount)} of ${formatINR(g.targetAmount)} (${(pct * 100).toInt()}%)", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }

    if (showBudgetDialog) {
        var name by remember { mutableStateOf("") }
        var limit by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showBudgetDialog = false },
            title = { Text("New Monthly Budget") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Budget Name") })
                    OutlinedTextField(value = limit, onValueChange = { limit = it }, label = { Text("Limit (₹)") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = limit.toDoubleOrNull() ?: 0.0
                    if (name.isNotBlank() && amt > 0) {
                        onAddBudget(name.trim(), amt, null, 0xFF10B981)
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
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Goal Name") })
                    OutlinedTextField(value = target, onValueChange = { target = it }, label = { Text("Target Amount (₹)") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = target.toDoubleOrNull() ?: 0.0
                    if (name.isNotBlank() && amt > 0) {
                        onAddGoal(name.trim(), amt, 0.0, 0xFF3B82F6)
                        showGoalDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showGoalDialog = false }) { Text("Cancel") } }
        )
    }
}
