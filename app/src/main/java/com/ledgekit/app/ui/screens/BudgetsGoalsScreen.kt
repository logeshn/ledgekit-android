package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.components.LedgeKitInputShape
import com.ledgekit.app.ui.components.ledgeKitOutlinedTextFieldColors

import androidx.compose.ui.res.stringResource
import com.ledgekit.app.R

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.BudgetEnhancementsStore
import com.ledgekit.app.data.BudgetEntity
import com.ledgekit.app.data.TransactionEntity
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
import androidx.compose.animation.animateContentSize
import com.ledgekit.app.ui.components.TactileChunkedProgressBar
import com.ledgekit.app.ui.components.TactileCircularProgressRing
import com.ledgekit.app.ui.components.TactileSegmentedDotRow
import com.ledgekit.app.ui.components.TactileSemiCircularArcGauge
import com.ledgekit.app.ui.theme.D3SpringPreset
import com.ledgekit.app.ui.theme.D3Springs
import com.ledgekit.app.ui.components.TactileFloatingPillBadge
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.components.d3SpringPress
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.components.LedgeKitModalDialog
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitSpacing
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.viewmodel.FinanceUiState
import com.ledgekit.app.ui.components.ledgeKitPrimaryButtonColors
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape

@Composable
fun BudgetsGoalsScreen(
    state: FinanceUiState,
    onAddBudget: (String, Double, Long?, Long) -> Unit,
    onDeleteBudget: (BudgetEntity) -> Unit,
    onAddGoal: (String, Double, Double, Long) -> Unit,
    onContributeGoal: (GoalEntity, Double) -> Unit,
    onDeleteGoal: (GoalEntity) -> Unit,
    onRecordLoanSettlement: (TransactionEntity) -> Unit = {}
) {
    val ctx = LocalContext.current
    var showBudgetDialog by remember { mutableStateOf(false) }
    var showGoalDialog by remember { mutableStateOf(false) }
    var subLimitBudgetTarget by remember { mutableStateOf<BudgetEntity?>(null) }
    val allSubLimits by remember(ctx) { BudgetEnhancementsStore.subLimitsFlow(ctx) }.collectAsStateWithLifecycle()
    val rolloverEnabled by remember(ctx) { FeatureFlagsStore.budgetRolloverFlow(ctx) }.collectAsStateWithLifecycle()
    val debtInTrackerEnabled by remember(ctx) { FeatureFlagsStore.debtInExpenseTrackerFlow(ctx) }.collectAsStateWithLifecycle()
    var historyBudget by remember { mutableStateOf<BudgetEntity?>(null) }
    val nowMillis = System.currentTimeMillis()
    val todayKey = DateTimeFormatters.formatIsoDate(nowMillis)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        val rawVisibleBudgets = if (state.selectedWalletId == null) {
            val primaryIds = LedgerQueries.primaryCurrencyWalletIds(state.wallets)
            if (primaryIds.isEmpty()) state.budgets
            else state.budgets.filter { it.walletId == null || it.walletId in primaryIds }
        } else {
            state.budgets.filter { it.walletId == null || it.walletId == state.selectedWalletId }
        }
        val visibleBudgets = LedgerQueries.dedupeOverlappingBudgets(rawVisibleBudgets, state.categories)

        item {
            val heroStatuses = remember(visibleBudgets, state.categories, state.transactions, state.wallets, state.selectedWalletId, rolloverEnabled, todayKey) {
                visibleBudgets.map { b ->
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
            }
            val totalSpent = heroStatuses.sumOf { it.currentMonthSpentPaise } / 100.0
            val totalLimit = heroStatuses.sumOf { it.effectiveLimitPaise } / 100.0
            val overallPct = if (totalLimit > 0.0) (totalSpent / totalLimit).toFloat().coerceIn(0f, 1f) else 0f
            val overCount = heroStatuses.count { it.isOverBudget }
            val heroInk = TactileVelocityTokens.skyHeroInk()
            val heroMuted = TactileVelocityTokens.skyHeroMutedInk()

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.Transparent,
                border = BorderStroke(1.dp, TactileVelocityTokens.skyHeroBorder()),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(TactileVelocityTokens.skyHeroBrush())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "MONTHLY BUDGETS",
                                color = heroMuted,
                                fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = androidx.compose.ui.unit.TextUnit(0.08f, androidx.compose.ui.unit.TextUnitType.Em)
                            )
                            Text(stringResource(R.string.screen_budgets_goals), color = heroInk, fontSize = LedgeKitTextStyles.Heading5.fontSize, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = if (visibleBudgets.isEmpty()) "No monthly limits yet"
                                else "${formatINR(totalSpent, state.totalBalanceCurrencySymbol)} of ${formatINR(totalLimit, state.totalBalanceCurrencySymbol)}",
                                color = heroMuted,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.Medium
                            )
                            if (heroStatuses.isNotEmpty()) {
                                val onTrackCount = (heroStatuses.size - overCount).coerceAtLeast(0)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(top = 2.dp)
                                ) {
                                    TactileSegmentedDotRow(
                                        filledCount = onTrackCount,
                                        totalCount = heroStatuses.size,
                                        filledColor = if (overCount > 0) CoreColors.Red500 else TactileVelocityTokens.royalBlueCta,
                                        emptyBorderColor = heroMuted.copy(alpha = 0.45f),
                                        dotSize = 9.dp
                                    )
                                    Text(
                                        text = "$onTrackCount/${heroStatuses.size} on track",
                                        color = heroMuted,
                                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        TactileCircularProgressRing(
                            progress = overallPct,
                            size = 64.dp,
                            strokeWidth = 6.dp,
                            activeColor = if (overCount > 0) CoreColors.Red500 else TactileVelocityTokens.royalBlueCta,
                            trackColor = TactileVelocityTokens.limeMeterTrack(),
                            labelColor = heroInk
                        )
                    }

                    if (visibleBudgets.isNotEmpty()) {
                        val pctInt = (overallPct * 100f).toInt()
                        TactileSemiCircularArcGauge(
                            progress = overallPct,
                            centerValue = "$pctInt%",
                            centerLabel = "of monthly budget",
                            targetPillText = "Target ${formatINR(totalLimit, state.totalBalanceCurrencySymbol)}",
                            arcColor = if (overCount > 0) CoreColors.Red500 else TactileVelocityTokens.royalBlueCta
                        )
                    }

                    TactileChunkedProgressBar(
                        progress = overallPct,
                        segments = 6,
                        activeColor = if (overCount > 0) CoreColors.Red500 else TactileVelocityTokens.royalBlueCta,
                        trackColor = TactileVelocityTokens.limeMeterTrack(),
                        height = 9.dp
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (rolloverEnabled) LedgeKitDesign.colors.surfaceInverted else LedgeKitDesign.colors.surfaceSecondary,
                            modifier = Modifier.clickable {
                                FeatureFlagsStore.setBudgetRolloverEnabled(ctx, !rolloverEnabled)
                            }
                        ) {
                            Text(
                                text = if (rolloverEnabled) "Rollover: ON" else "Rollover: OFF",
                                color = if (rolloverEnabled) LedgeKitDesign.colors.textInverted else LedgeKitDesign.colors.textSecondary,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = TactileVelocityTokens.royalBlueCta,
                            modifier = Modifier.d3SpringPress(pressedScale = 0.96f) { showBudgetDialog = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, tint = CoreColors.Grayscale00, modifier = Modifier.size(16.dp))
                                Text("Add budget", color = CoreColors.Grayscale00, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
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
            LedgeKitCard(radius = 20.dp, modifier = Modifier.animateContentSize(D3Springs.spec(D3SpringPreset.SETTLE))) {
                Column(modifier = Modifier.padding(LedgeKitSpacing.S200), verticalArrangement = Arrangement.spacedBy(LedgeKitSpacing.S75)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(b.name, fontWeight = FontWeight.SemiBold)
                            val scopeLabel = if (b.categoryId == null) "All Categories" else state.categoryDisplayName(b.categoryId)
                            Text(
                                text = scopeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (rolloverStatus.isOverBudget) CoreColors.Yellow500 else LedgeKitDesign.colors.textSecondary
                            )
                            if (rolloverEnabled && rolloverBonus > 0.0) {
                                Text(
                                    text = "+${formatINR(rolloverBonus, budgetCurrencySymbol)} rolled over from last month (limit ${formatINR(effectiveLimit, budgetCurrencySymbol)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CoreColors.Green500
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { historyBudget = b }, modifier = Modifier.size(40.dp)) {
                                Icon(
                                    Icons.Default.History,
                                    contentDescription = "Budget history",
                                    tint = TactileVelocityTokens.royalBlueCta,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            IconButton(onClick = { onDeleteBudget(b) }, modifier = Modifier.size(40.dp)) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    TactileChunkedProgressBar(
                        progress = pct,
                        segments = 6,
                        activeColor = if (rolloverStatus.isOverBudget) cs.textError else Color(b.colorHex),
                        trackColor = cs.surfaceSecondary,
                        height = 8.dp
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
                    val subProgress = remember(b, allSubLimits, state.categories, state.transactions, state.wallets, state.selectedWalletId, todayKey) {
                        BudgetEnhancementsStore.computeSubLimitProgress(
                            budget = b,
                            subLimits = allSubLimits,
                            categories = state.categories,
                            transactions = state.transactions,
                            wallets = state.wallets,
                            selectedWalletId = state.selectedWalletId,
                            nowMillis = nowMillis
                        )
                    }
                    BudgetSubLimitsSection(
                        subLimitProgress = subProgress,
                        currencySymbol = budgetCurrencySymbol,
                        onAddSubLimitClick = { subLimitBudgetTarget = b },
                        onRemoveSubLimit = { catId -> BudgetEnhancementsStore.removeSubLimit(ctx, b.id, catId) }
                    )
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
            LedgeKitCard(radius = 20.dp, modifier = Modifier.animateContentSize(D3Springs.spec(D3SpringPreset.SETTLE))) {
                Column(modifier = Modifier.padding(LedgeKitSpacing.S200), verticalArrangement = Arrangement.spacedBy(LedgeKitSpacing.S75)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(g.name, style = LedgeKitTextStyles.Title3, color = LedgeKitDesign.colors.textPrimary)
                            TactileFloatingPillBadge(
                                text = "${(pct * 100).toInt()}%",
                                containerColor = TactileVelocityTokens.pastelBlueBg(),
                                contentColor = TactileVelocityTokens.pastelBlueText()
                            )
                        }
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
                    TactileChunkedProgressBar(
                        progress = pct,
                        segments = 6,
                        activeColor = Color(g.colorHex),
                        trackColor = LedgeKitDesign.colors.surfaceSecondary,
                        height = 8.dp
                    )
                    Text("${formatINR(g.savedAmount, state.totalBalanceCurrencySymbol)} of ${formatINR(g.targetAmount, state.totalBalanceCurrencySymbol)} (${(pct * 100).toInt()}%)", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (debtInTrackerEnabled) {
            item(key = "loans_debts_section") {
                Spacer(Modifier.height(LedgeKitSpacing.S75))
                LoansDebtsOverviewSection(
                    state = state,
                    onRecordSettlement = onRecordLoanSettlement
                )
            }
        }
    }

    subLimitBudgetTarget?.let { targetBudget ->
        val sym = state.wallets.firstOrNull { it.id == (targetBudget.walletId ?: state.selectedWalletId) }
            ?.currencySymbol?.ifBlank { null }
            ?: state.totalBalanceCurrencySymbol
        AddBudgetSubLimitDialog(
            budget = targetBudget,
            categories = state.categories,
            currencySymbol = sym,
            onDismiss = { subLimitBudgetTarget = null },
            onSave = { catId, limitPaise ->
                BudgetEnhancementsStore.setSubLimit(ctx, targetBudget.id, catId, limitPaise)
                subLimitBudgetTarget = null
            }
        )
    }

    val activeSym = state.totalBalanceCurrencySymbol.ifBlank { "₹" }
    if (showBudgetDialog) {
        var name by remember { mutableStateOf("") }
        var limit by remember { mutableStateOf("") }
        var selectedCategoryId by remember { mutableStateOf<Long?>(null) }
        val expenseCategories = remember(state.categories) { state.categories.filter { !it.isIncome } }
        LedgeKitModalDialog(
            containerColor = LedgeKitDesign.colors.surfacePrimary,
            titleContentColor = LedgeKitDesign.colors.textPrimary,
            textContentColor = LedgeKitDesign.colors.textSecondary,
            onDismissRequest = { showBudgetDialog = false },
            title = { Text("New Monthly Budget") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Budget Name") }, singleLine = true,
        shape = LedgeKitInputShape,
        colors = ledgeKitOutlinedTextFieldColors()
    )
                    OutlinedTextField(
                        value = limit,
                        onValueChange = { limit = it },
                        label = { Text("Limit ($activeSym)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = LedgeKitInputShape,
                        colors = ledgeKitOutlinedTextFieldColors()
                    )
                    Text("Category scope", style = MaterialTheme.typography.labelSmall, color = LedgeKitDesign.colors.textSecondary)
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
                }, colors = ledgeKitPrimaryButtonColors(), shape = LedgeKitButtonShape) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showBudgetDialog = false }, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("Cancel") } }
        )
    }

    if (showGoalDialog) {
        var name by remember { mutableStateOf("") }
        var target by remember { mutableStateOf("") }
        LedgeKitModalDialog(
            containerColor = LedgeKitDesign.colors.surfacePrimary,
            titleContentColor = LedgeKitDesign.colors.textPrimary,
            textContentColor = LedgeKitDesign.colors.textSecondary,
            onDismissRequest = { showGoalDialog = false },
            title = { Text("New Savings Goal") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Goal Name") }, singleLine = true,
        shape = LedgeKitInputShape,
        colors = ledgeKitOutlinedTextFieldColors()
    )
                    OutlinedTextField(
                        value = target,
                        onValueChange = { target = it },
                        label = { Text("Target Amount ($activeSym)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = LedgeKitInputShape,
                        colors = ledgeKitOutlinedTextFieldColors()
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
                }, colors = ledgeKitPrimaryButtonColors(), shape = LedgeKitButtonShape) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showGoalDialog = false }, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("Cancel") } }
        )
    }

    historyBudget?.let { targetBudget ->
        val histSym = targetBudget.walletId?.let { wid ->
            state.wallets.firstOrNull { it.id == wid }?.currencySymbol?.ifBlank { null }
        } ?: state.totalBalanceCurrencySymbol
        BudgetHistorySheet(
            budget = targetBudget,
            state = state,
            currencySymbol = histSym,
            onDismiss = { historyBudget = null }
        )
    }
}
