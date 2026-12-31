package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.components.LedgeKitInputShape
import com.ledgekit.app.ui.components.ledgeKitOutlinedTextFieldColors

import androidx.compose.ui.res.stringResource
import com.ledgekit.app.R

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import com.ledgekit.app.ui.components.formatINR
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.ledgekit.app.ui.components.LedgeKitModalDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import com.ledgekit.app.data.Money
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.AskLedgeKitEngine
import com.ledgekit.app.data.BusinessFinanceEngine
import com.ledgekit.app.data.DateTimeFormatters
import androidx.compose.ui.platform.LocalContext
import com.ledgekit.app.data.FxRateStore
import com.ledgekit.app.data.BusinessKhataAndInventoryStore
import com.ledgekit.app.data.BusinessKhataInventorySnapshot
import com.ledgekit.app.data.InventoryItem
import com.ledgekit.app.data.KhataEntry
import com.ledgekit.app.data.KhataPartyType
import com.ledgekit.app.data.NetWorthEngine
import com.ledgekit.app.ui.components.LedgeKitAnimatedAmount
import androidx.compose.animation.animateContentSize
import com.ledgekit.app.ui.components.TactileCircularProgressRing
import com.ledgekit.app.ui.theme.D3SpringPreset
import com.ledgekit.app.ui.theme.D3Springs
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.theme.D3Colors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitSpacing
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.viewmodel.FinanceUiState
import java.util.Locale
import com.ledgekit.app.ui.components.ledgeKitPrimaryButtonColors
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BusinessAndNetWorthScreen(
    state: FinanceUiState,
    onBack: () -> Unit,
    onOpenAskLedgeKit: () -> Unit
) {
    val ctx = LocalContext.current
    val nowMillis = System.currentTimeMillis()
    val todayKey = DateTimeFormatters.formatIsoDate(nowMillis)
    val displayCode = remember(ctx) { FxRateStore.getDisplayCurrencyCode(ctx) }
    val fxRates = remember(ctx) { FxRateStore.getEffectiveRatesToInr(ctx) }
    val netWorth = remember(state.wallets, state.transactions, displayCode, fxRates, todayKey) {
        NetWorthEngine.compute(
            wallets = state.wallets,
            transactions = state.transactions,
            nowMillis = nowMillis,
            displayCurrencyCode = displayCode,
            ratesToInr = fxRates
        )
    }
    val dailyClosing = remember(state.wallets, state.categories, state.transactions, todayKey) {
        BusinessFinanceEngine.computeDailyClosing(state.wallets, state.categories, state.transactions, nowMillis = nowMillis)
    }
    val monthlyPnL = remember(state.wallets, state.categories, state.transactions, todayKey) {
        BusinessFinanceEngine.computeMonthlyPnL(state.wallets, state.categories, state.transactions, nowMillis = nowMillis)
    }
    val scope = rememberCoroutineScope()
    var khataSnap by remember { mutableStateOf(BusinessKhataInventorySnapshot()) }
    LaunchedEffect(ctx) {
        khataSnap = withContext(Dispatchers.IO) { BusinessKhataAndInventoryStore.load(ctx) }
    }
    var showAllKhata by remember { mutableStateOf(false) }
    var showAllInventory by remember { mutableStateOf(false) }
    var showAddKhataDialog by remember { mutableStateOf(false) }
    var showAddInventoryDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.screen_business_net_worth), fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onOpenAskLedgeKit) {
                        Icon(
                            Icons.Default.AutoAwesome,
                            contentDescription = "Ask LedgeKit",
                            tint = D3Colors.SignalBright
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(Modifier.height(4.dp))

            // 1. Net Worth Card — Tactile Sky-Blue Velocity Hero with frosted inner asset/liability tiles
            val bnCs = LedgeKitDesign.colors
            val heroInk = TactileVelocityTokens.skyHeroInk()
            val heroMuted = TactileVelocityTokens.skyHeroMutedInk()
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = Color.Transparent,
                border = BorderStroke(1.dp, TactileVelocityTokens.skyHeroBorder())
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(TactileVelocityTokens.skyHeroBrush())
                        .padding(LedgeKitSpacing.S200),
                    verticalArrangement = Arrangement.spacedBy(LedgeKitSpacing.S100)
                ) {
                    val totalGrossPaise = (netWorth.totalAssetsPaise + kotlin.math.abs(netWorth.totalLiabilitiesPaise)).coerceAtLeast(1L)
                    val assetShareRatio = (netWorth.totalAssetsPaise.toFloat() / totalGrossPaise.toFloat()).coerceIn(0f, 1f)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize(D3Springs.spec(D3SpringPreset.SETTLE)),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "NET WORTH • ${netWorth.walletRows.size} ACCOUNTS",
                                fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                color = heroMuted
                            )
                            LedgeKitAnimatedAmount(
                                amount = netWorth.netWorthPaise / 100.0,
                                formatter = { formatINR(it, netWorth.currencySymbol) },
                                style = LedgeKitTextStyles.Heading4,
                                color = heroInk
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        TactileCircularProgressRing(
                            progress = assetShareRatio,
                            size = 60.dp,
                            strokeWidth = 5.5.dp,
                            activeColor = TactileVelocityTokens.royalBlueCta,
                            trackColor = TactileVelocityTokens.limeMeterTrack(),
                            labelColor = heroInk
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(LedgeKitSpacing.S75)
                    ) {
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            color = TactileVelocityTokens.skyInnerCardBg()
                        ) {
                            Column(
                                modifier = Modifier.padding(LedgeKitSpacing.S100),
                                verticalArrangement = Arrangement.spacedBy(LedgeKitSpacing.S25)
                            ) {
                                Text("Total assets", style = LedgeKitTextStyles.Caption4, color = bnCs.textTertiary)
                                LedgeKitAnimatedAmount(
                                    amount = netWorth.totalAssetsPaise / 100.0,
                                    formatter = { formatINR(kotlin.math.round(it), netWorth.currencySymbol).removeSuffix(".00") },
                                    style = LedgeKitTextStyles.Body3,
                                    color = bnCs.textSuccess
                                )
                            }
                        }
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            color = TactileVelocityTokens.skyInnerCardBg()
                        ) {
                            Column(
                                modifier = Modifier.padding(LedgeKitSpacing.S100),
                                verticalArrangement = Arrangement.spacedBy(LedgeKitSpacing.S25)
                            ) {
                                Text("Total liabilities", style = LedgeKitTextStyles.Caption4, color = bnCs.textTertiary)
                                LedgeKitAnimatedAmount(
                                    amount = netWorth.totalLiabilitiesPaise / 100.0,
                                    formatter = { formatINR(kotlin.math.round(it), netWorth.currencySymbol).removeSuffix(".00") },
                                    style = LedgeKitTextStyles.Body3,
                                    color = bnCs.textError
                                )
                            }
                        }
                    }
                    if (netWorth.lentReceivablesPaise > 0L || netWorth.borrowedPayablesPaise > 0L) {
                        HorizontalDivider(color = TactileVelocityTokens.skyHeroBorder())
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Lent (Receivables)", color = heroMuted, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.Medium)
                            Text(AskLedgeKitEngine.formatMoney(netWorth.lentReceivablesPaise, netWorth.currencySymbol), color = bnCs.textSuccess, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Borrowed (Payables)", color = heroMuted, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.Medium)
                            Text(AskLedgeKitEngine.formatMoney(netWorth.borrowedPayablesPaise, netWorth.currencySymbol), color = bnCs.textError, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (netWorth.walletRows.isNotEmpty()) {
                        HorizontalDivider(color = TactileVelocityTokens.skyHeroBorder())
                        netWorth.walletRows.forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    text = if (row.isLiability) "${row.wallet.name} (Liability)" else row.wallet.name,
                                    color = heroMuted,
                                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = AskLedgeKitEngine.formatMoney(row.balancePaise, row.wallet.currencySymbol),
                                    color = if (row.isLiability) bnCs.textError else heroInk,
                                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            // 2. Daily Business Closing Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = LedgeKitDesign.colors.surfaceSecondary.copy(alpha = 0.55f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "DAILY BUSINESS CLOSING • ${dailyClosing.dateLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        color = LedgeKitDesign.colors.textInfo,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = AskLedgeKitEngine.formatMoney(dailyClosing.netProfitPaise, dailyClosing.currencySymbol),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (dailyClosing.netProfitPaise >= 0L) LedgeKitDesign.colors.textSuccess else LedgeKitDesign.colors.textError
                    )
                    MetricRow(
                        "Today's Sales",
                        AskLedgeKitEngine.formatMoney(dailyClosing.salesPaise, dailyClosing.currencySymbol),
                        LedgeKitDesign.colors.textSuccess
                    )
                    MetricRow(
                        "Today's Business Expenses",
                        AskLedgeKitEngine.formatMoney(dailyClosing.expensesPaise, dailyClosing.currencySymbol),
                        LedgeKitDesign.colors.textError
                    )
                    if (dailyClosing.channelBreakdown.isNotEmpty()) {
                        HorizontalDivider()
                        dailyClosing.channelBreakdown.forEach { ch ->
                            MetricRow(
                                label = ch.walletName,
                                value = "Sales ${AskLedgeKitEngine.formatMoney(ch.salesPaise, dailyClosing.currencySymbol)} • Net ${AskLedgeKitEngine.formatMoney(ch.netPaise, dailyClosing.currencySymbol)}",
                                valueColor = LedgeKitDesign.colors.textSecondary
                            )
                        }
                    } else {
                        Text(
                            text = "No business wallet/category entries logged today yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LedgeKitDesign.colors.textSecondary
                        )
                    }
                }
            }

            // 3. Monthly Business P&L Statement Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = LedgeKitDesign.colors.surfaceSecondary.copy(alpha = 0.55f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "MONTHLY BUSINESS P&L • ${monthlyPnL.monthLabel.uppercase(Locale.US)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = LedgeKitDesign.colors.textWarning,
                        fontWeight = FontWeight.SemiBold
                    )
                    MetricRow(
                        "Revenue",
                        AskLedgeKitEngine.formatMoney(monthlyPnL.revenuePaise, monthlyPnL.currencySymbol),
                        LedgeKitDesign.colors.textSuccess
                    )
                    MetricRow(
                        "COGS / Wholesale Stock",
                        AskLedgeKitEngine.formatMoney(monthlyPnL.cogsPaise, monthlyPnL.currencySymbol),
                        LedgeKitDesign.colors.textError
                    )
                    MetricRow(
                        "Gross Profit",
                        AskLedgeKitEngine.formatMoney(monthlyPnL.grossProfitPaise, monthlyPnL.currencySymbol),
                        LedgeKitDesign.colors.textPrimary
                    )
                    MetricRow(
                        "Operating Expenses",
                        AskLedgeKitEngine.formatMoney(monthlyPnL.operatingExpensePaise, monthlyPnL.currencySymbol),
                        LedgeKitDesign.colors.textError
                    )
                    HorizontalDivider()
                    MetricRow(
                        "Net Profit (${String.format(Locale.US, "%.1f%%", monthlyPnL.marginPercent)} margin)",
                        AskLedgeKitEngine.formatMoney(monthlyPnL.netProfitPaise, monthlyPnL.currencySymbol),
                        if (monthlyPnL.netProfitPaise >= 0L) LedgeKitDesign.colors.textSuccess else LedgeKitDesign.colors.textError
                    )
                    MetricRow(
                        "Previous Month Net Profit",
                        AskLedgeKitEngine.formatMoney(monthlyPnL.prevMonthNetProfitPaise, monthlyPnL.currencySymbol),
                        LedgeKitDesign.colors.textSecondary
                    )
                }
            }

            // Customer / Supplier Khata Ledger
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = LedgeKitDesign.colors.surfaceSecondary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Customer & Supplier Khata",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        TextButton(onClick = { showAddKhataDialog = true }, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("+ Entry") }
                    }
                    MetricRow(
                        "Receivables (Customers owe you)",
                        AskLedgeKitEngine.formatMoney(khataSnap.totalReceivablesPaise, monthlyPnL.currencySymbol),
                        LedgeKitDesign.colors.textSuccess
                    )
                    MetricRow(
                        "Payables (You owe suppliers)",
                        AskLedgeKitEngine.formatMoney(khataSnap.totalPayablesPaise, monthlyPnL.currencySymbol),
                        LedgeKitDesign.colors.textError
                    )
                    if (khataSnap.khataEntries.isEmpty()) {
                        Text(
                            text = "No khata entries yet. Tap + Entry to track customer credit or supplier dues.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LedgeKitDesign.colors.textSecondary
                        )
                    } else {
                        HorizontalDivider()
                        val visibleKhata = if (showAllKhata) khataSnap.khataEntries else khataSnap.khataEntries.take(8)
                        visibleKhata.forEach { entry ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${entry.partyName} (${if (entry.partyType == KhataPartyType.CUSTOMER) "Customer" else "Supplier"})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = LedgeKitDesign.colors.textSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = AskLedgeKitEngine.formatMoney(entry.balancePaise, monthlyPnL.currencySymbol),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (entry.balancePaise >= 0L) LedgeKitDesign.colors.textSuccess else LedgeKitDesign.colors.textError
                                )
                                IconButton(
                                    onClick = {
                                        val updated = khataSnap.copy(
                                            khataEntries = khataSnap.khataEntries.filterNot { it.id == entry.id }
                                        )
                                        khataSnap = updated
                                        scope.launch(Dispatchers.IO) { BusinessKhataAndInventoryStore.save(ctx, updated) }
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Khata entry", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                        if (khataSnap.khataEntries.size > 8) {
                            TextButton(onClick = { showAllKhata = !showAllKhata }, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) {
                                Text(if (showAllKhata) "Show less" else "View all (${khataSnap.khataEntries.size})")
                            }
                        }
                    }
                }
            }

            // Business Inventory Stock Tracker
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = LedgeKitDesign.colors.surfaceSecondary),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Inventory Stock Tracker",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        TextButton(onClick = { showAddInventoryDialog = true }, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("+ Item") }
                    }
                    MetricRow(
                        "Total Stock Value (${khataSnap.inventoryItems.size} items)",
                        AskLedgeKitEngine.formatMoney(khataSnap.totalStockValuePaise, monthlyPnL.currencySymbol),
                        LedgeKitDesign.colors.actionPrimary
                    )
                    if (khataSnap.lowStockItems.isNotEmpty()) {
                        Text(
                            text = "Low stock alert: ${khataSnap.lowStockItems.joinToString(", ") { "${it.name} (${it.quantity} ${it.unit})" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = LedgeKitDesign.colors.textWarning,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (khataSnap.inventoryItems.isEmpty()) {
                        Text(
                            text = "No inventory items yet. Tap + Item to track stock quantities and reorder levels.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LedgeKitDesign.colors.textSecondary
                        )
                    } else {
                        HorizontalDivider()
                        val visibleInventory = if (showAllInventory) khataSnap.inventoryItems else khataSnap.inventoryItems.take(10)
                        visibleInventory.forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${item.name} • ${item.quantity} ${item.unit}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = LedgeKitDesign.colors.textSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = AskLedgeKitEngine.formatMoney(item.stockValuePaise, monthlyPnL.currencySymbol),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (item.isLowStock) LedgeKitDesign.colors.textWarning else LedgeKitDesign.colors.textPrimary
                                )
                                IconButton(
                                    onClick = {
                                        val updated = khataSnap.copy(
                                            inventoryItems = khataSnap.inventoryItems.filterNot { it.id == item.id }
                                        )
                                        khataSnap = updated
                                        scope.launch(Dispatchers.IO) { BusinessKhataAndInventoryStore.save(ctx, updated) }
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete inventory item", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                        if (khataSnap.inventoryItems.size > 10) {
                            TextButton(onClick = { showAllInventory = !showAllInventory }, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) {
                                Text(if (showAllInventory) "Show less" else "View all (${khataSnap.inventoryItems.size})")
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
        }
    }

    if (showAddKhataDialog) {
        var partyName by remember { mutableStateOf("") }
        var amountStr by remember { mutableStateOf("") }
        var partyType by remember { mutableStateOf(KhataPartyType.CUSTOMER) }
        LedgeKitModalDialog(
            containerColor = LedgeKitDesign.colors.surfacePrimary,
            titleContentColor = LedgeKitDesign.colors.textPrimary,
            textContentColor = LedgeKitDesign.colors.textSecondary,
            onDismissRequest = { showAddKhataDialog = false },
            title = { Text("Add Khata Entry") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val isCustomer = partyType == KhataPartyType.CUSTOMER
                        Surface(
                            onClick = { partyType = KhataPartyType.CUSTOMER },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            color = if (isCustomer) LedgeKitDesign.colors.actionPrimary.copy(alpha = 0.12f)
                            else LedgeKitDesign.colors.surfaceSecondary,
                            border = BorderStroke(
                                1.dp,
                                if (isCustomer) LedgeKitDesign.colors.actionPrimary else LedgeKitDesign.colors.borderPrimary
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Customer",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isCustomer) LedgeKitDesign.colors.actionPrimary else LedgeKitDesign.colors.textPrimary,
                                    maxLines = 1
                                )
                                Text(
                                    text = "Receivable",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LedgeKitDesign.colors.textSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                        Surface(
                            onClick = { partyType = KhataPartyType.SUPPLIER },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            color = if (!isCustomer) LedgeKitDesign.colors.actionPrimary.copy(alpha = 0.12f)
                            else LedgeKitDesign.colors.surfaceSecondary,
                            border = BorderStroke(
                                1.dp,
                                if (!isCustomer) LedgeKitDesign.colors.actionPrimary else LedgeKitDesign.colors.borderPrimary
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Supplier",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (!isCustomer) LedgeKitDesign.colors.actionPrimary else LedgeKitDesign.colors.textPrimary,
                                    maxLines = 1
                                )
                                Text(
                                    text = "Payable",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LedgeKitDesign.colors.textSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    OutlinedTextField(value = partyName, onValueChange = { partyName = it }, label = { Text("Party Name") }, singleLine = true,
        shape = LedgeKitInputShape,
        colors = ledgeKitOutlinedTextFieldColors()
    )
                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it },
                        label = { Text("Amount (${monthlyPnL.currencySymbol})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = LedgeKitInputShape,
                        colors = ledgeKitOutlinedTextFieldColors()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = amountStr.trim().toDoubleOrNull()
                    if (partyName.isNotBlank() && amt != null && amt > 0.0 && Money.isValidAmount(amt)) {
                        val paise = Money.toPaise(amt)
                        val signed = if (partyType == KhataPartyType.CUSTOMER) paise else -paise
                        val nextId = (khataSnap.khataEntries.maxOfOrNull { it.id } ?: 0L) + 1L
                        val updated = khataSnap.copy(
                            khataEntries = listOf(KhataEntry(nextId, partyName.trim(), partyType, signed)) + khataSnap.khataEntries
                        )
                        khataSnap = updated
                        scope.launch(Dispatchers.IO) { BusinessKhataAndInventoryStore.save(ctx, updated) }
                        showAddKhataDialog = false
                    }
                }, colors = ledgeKitPrimaryButtonColors(), shape = LedgeKitButtonShape) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddKhataDialog = false }, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("Cancel") } }
        )
    }

    if (showAddInventoryDialog) {
        var itemName by remember { mutableStateOf("") }
        var qtyStr by remember { mutableStateOf("10") }
        var costStr by remember { mutableStateOf("") }
        LedgeKitModalDialog(
            containerColor = LedgeKitDesign.colors.surfacePrimary,
            titleContentColor = LedgeKitDesign.colors.textPrimary,
            textContentColor = LedgeKitDesign.colors.textSecondary,
            onDismissRequest = { showAddInventoryDialog = false },
            title = { Text("Add Stock Item") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = itemName, onValueChange = { itemName = it }, label = { Text("Item Name") }, singleLine = true,
        shape = LedgeKitInputShape,
        colors = ledgeKitOutlinedTextFieldColors()
    )
                    OutlinedTextField(
                        value = qtyStr,
                        onValueChange = { qtyStr = it },
                        label = { Text("Quantity") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = LedgeKitInputShape,
                        colors = ledgeKitOutlinedTextFieldColors()
                    )
                    OutlinedTextField(
                        value = costStr,
                        onValueChange = { costStr = it },
                        label = { Text("Unit Cost (${monthlyPnL.currencySymbol})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = LedgeKitInputShape,
                        colors = ledgeKitOutlinedTextFieldColors()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val qty = qtyStr.trim().toIntOrNull() ?: -1
                    val cost = costStr.trim().toDoubleOrNull()
                    if (itemName.isNotBlank() && qty >= 0 && cost != null && cost > 0.0 && Money.isValidAmount(cost)) {
                        val nextId = (khataSnap.inventoryItems.maxOfOrNull { it.id } ?: 0L) + 1L
                        val updated = khataSnap.copy(
                            inventoryItems = listOf(
                                InventoryItem(nextId, itemName.trim(), "pcs", qty, 5, Money.toPaise(cost))
                            ) + khataSnap.inventoryItems
                        )
                        khataSnap = updated
                        scope.launch(Dispatchers.IO) { BusinessKhataAndInventoryStore.save(ctx, updated) }
                        showAddInventoryDialog = false
                    }
                }, colors = ledgeKitPrimaryButtonColors(), shape = LedgeKitButtonShape) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddInventoryDialog = false }, colors = ledgeKitTextButtonColors(), shape = LedgeKitButtonShape) { Text("Cancel") } }
        )
    }
}

@Composable
private fun MetricRow(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = LedgeKitDesign.colors.textSecondary
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = valueColor
        )
    }
}
