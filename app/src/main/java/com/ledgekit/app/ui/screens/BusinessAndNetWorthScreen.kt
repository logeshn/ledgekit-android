package com.ledgekit.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.AskLedgeKitEngine
import com.ledgekit.app.data.BusinessFinanceEngine
import androidx.compose.ui.platform.LocalContext
import com.ledgekit.app.data.FxRateStore
import com.ledgekit.app.data.NetWorthEngine
import com.ledgekit.app.viewmodel.FinanceUiState
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BusinessAndNetWorthScreen(
    state: FinanceUiState,
    onBack: () -> Unit,
    onOpenAskLedgeKit: () -> Unit
) {
    val ctx = LocalContext.current
    val displayCode = remember(ctx) { FxRateStore.getDisplayCurrencyCode(ctx) }
    val fxRates = remember(ctx) { FxRateStore.getEffectiveRatesToInr(ctx) }
    val netWorth = remember(state.wallets, state.transactions, displayCode, fxRates) {
        NetWorthEngine.compute(
            wallets = state.wallets,
            transactions = state.transactions,
            displayCurrencyCode = displayCode,
            ratesToInr = fxRates
        )
    }
    val dailyClosing = remember(state.wallets, state.categories, state.transactions) {
        BusinessFinanceEngine.computeDailyClosing(state.wallets, state.categories, state.transactions)
    }
    val monthlyPnL = remember(state.wallets, state.categories, state.transactions) {
        BusinessFinanceEngine.computeMonthlyPnL(state.wallets, state.categories, state.transactions)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Net Worth & Business P&L", fontWeight = FontWeight.Bold) },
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
                            tint = Color(0xFF818CF8)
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

            // 1. Net Worth Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "NET WORTH (ASSETS − LIABILITIES)",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF818CF8),
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = AskLedgeKitEngine.formatMoney(netWorth.netWorthPaise, netWorth.currencySymbol),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (netWorth.netWorthPaise >= 0L) Color(0xFF34D399) else Color(0xFFFB7185)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Total Assets", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                AskLedgeKitEngine.formatMoney(netWorth.totalAssetsPaise, netWorth.currencySymbol),
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF34D399)
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Total Liabilities", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                AskLedgeKitEngine.formatMoney(netWorth.totalLiabilitiesPaise, netWorth.currencySymbol),
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFB7185)
                            )
                        }
                    }
                    if (netWorth.lentReceivablesPaise > 0L || netWorth.borrowedPayablesPaise > 0L) {
                        HorizontalDivider()
                        MetricRow(
                            "Lent (Receivables)",
                            AskLedgeKitEngine.formatMoney(netWorth.lentReceivablesPaise, netWorth.currencySymbol),
                            Color(0xFF34D399)
                        )
                        MetricRow(
                            "Borrowed (Payables)",
                            AskLedgeKitEngine.formatMoney(netWorth.borrowedPayablesPaise, netWorth.currencySymbol),
                            Color(0xFFFB7185)
                        )
                    }
                    if (netWorth.walletRows.isNotEmpty()) {
                        HorizontalDivider()
                        netWorth.walletRows.forEach { row ->
                            MetricRow(
                                label = if (row.isLiability) "${row.wallet.name} (Liability)" else row.wallet.name,
                                value = AskLedgeKitEngine.formatMoney(row.balancePaise, row.wallet.currencySymbol),
                                valueColor = if (row.isLiability) Color(0xFFFB7185) else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // 2. Daily Business Closing Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "DAILY BUSINESS CLOSING • ${dailyClosing.dateLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFF38BDF8),
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = AskLedgeKitEngine.formatMoney(dailyClosing.netProfitPaise, dailyClosing.currencySymbol),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (dailyClosing.netProfitPaise >= 0L) Color(0xFF34D399) else Color(0xFFFB7185)
                    )
                    MetricRow(
                        "Today's Sales",
                        AskLedgeKitEngine.formatMoney(dailyClosing.salesPaise, dailyClosing.currencySymbol),
                        Color(0xFF34D399)
                    )
                    MetricRow(
                        "Today's Business Expenses",
                        AskLedgeKitEngine.formatMoney(dailyClosing.expensesPaise, dailyClosing.currencySymbol),
                        Color(0xFFFB7185)
                    )
                    if (dailyClosing.channelBreakdown.isNotEmpty()) {
                        HorizontalDivider()
                        dailyClosing.channelBreakdown.forEach { ch ->
                            MetricRow(
                                label = ch.walletName,
                                value = "Sales ${AskLedgeKitEngine.formatMoney(ch.salesPaise, dailyClosing.currencySymbol)} • Net ${AskLedgeKitEngine.formatMoney(ch.netPaise, dailyClosing.currencySymbol)}",
                                valueColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Text(
                            text = "No business wallet/category entries logged today yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 3. Monthly Business P&L Statement Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "MONTHLY BUSINESS P&L • ${monthlyPnL.monthLabel.uppercase(Locale.US)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFF59E0B),
                        fontWeight = FontWeight.SemiBold
                    )
                    MetricRow(
                        "Revenue",
                        AskLedgeKitEngine.formatMoney(monthlyPnL.revenuePaise, monthlyPnL.currencySymbol),
                        Color(0xFF34D399)
                    )
                    MetricRow(
                        "COGS / Wholesale Stock",
                        AskLedgeKitEngine.formatMoney(monthlyPnL.cogsPaise, monthlyPnL.currencySymbol),
                        Color(0xFFFB7185)
                    )
                    MetricRow(
                        "Gross Profit",
                        AskLedgeKitEngine.formatMoney(monthlyPnL.grossProfitPaise, monthlyPnL.currencySymbol),
                        MaterialTheme.colorScheme.onSurface
                    )
                    MetricRow(
                        "Operating Expenses",
                        AskLedgeKitEngine.formatMoney(monthlyPnL.operatingExpensePaise, monthlyPnL.currencySymbol),
                        Color(0xFFFB7185)
                    )
                    HorizontalDivider()
                    MetricRow(
                        "Net Profit (${String.format(Locale.US, "%.1f%%", monthlyPnL.marginPercent)} margin)",
                        AskLedgeKitEngine.formatMoney(monthlyPnL.netProfitPaise, monthlyPnL.currencySymbol),
                        if (monthlyPnL.netProfitPaise >= 0L) Color(0xFF34D399) else Color(0xFFFB7185)
                    )
                    MetricRow(
                        "Previous Month Net Profit",
                        AskLedgeKitEngine.formatMoney(monthlyPnL.prevMonthNetProfitPaise, monthlyPnL.currencySymbol),
                        MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
        }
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
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = valueColor
        )
    }
}
