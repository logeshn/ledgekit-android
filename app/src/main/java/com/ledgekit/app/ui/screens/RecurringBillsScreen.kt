package com.ledgekit.app.ui.screens

import androidx.compose.ui.res.stringResource
import com.ledgekit.app.R

import com.ledgekit.app.ui.theme.D3Colors

import kotlinx.coroutines.launch
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.RecurringBill
import com.ledgekit.app.data.RecurringBillsStore
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.components.FeatureWalkthroughDialog
import com.ledgekit.app.ui.components.TactileChunkedSquareMeter
import com.ledgekit.app.ui.components.TactileSegmentedDotRow
import com.ledgekit.app.ui.components.TactileFloatingPillBadge
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.components.WalkthroughPrefs
import com.ledgekit.app.ui.components.WalkthroughStep
import com.ledgekit.app.data.DateTimeFormatters
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringBillsScreen(
    wallets: List<WalletEntity>,
    categories: List<CategoryEntity>,
    defaultWalletId: Long?,
    onBack: () -> Unit,
    onLogBillToLedger: (TransactionEntity) -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bills by remember { mutableStateOf<List<RecurringBill>>(emptyList()) }
    var showGuide by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        showGuide = !WalkthroughPrefs.hasSeenSuspend(context, "recurring_bills")
        bills = RecurringBillsStore.loadBillsSuspend(context)
    }
    var filterMode by remember { mutableIntStateOf(0) } // 0=All, 1=Due Soon, 2=Auto-Log, 3=Paused
    var showEditDialog by remember { mutableStateOf(false) }
    var editingBill by remember { mutableStateOf<RecurringBill?>(null) }
    var showEmiCalculator by remember { mutableStateOf(false) }

    val monthlyTotal = remember(bills) { RecurringBillsStore.monthlyEquivalentTotal(bills) }
    val dueSoonCount = remember(bills) {
        bills.count { it.isActive && RecurringBillsStore.daysUntilDue(it) <= it.remindDaysBefore }
    }
    val autoLogCount = remember(bills) { bills.count { it.isActive && it.autoLogToLedger } }

    val filteredBills = remember(bills, filterMode) {
        when (filterMode) {
            1 -> bills.filter { it.isActive && RecurringBillsStore.daysUntilDue(it) <= it.remindDaysBefore }
            2 -> bills.filter { it.isActive && it.autoLogToLedger }
            3 -> bills.filter { !it.isActive }
            else -> bills
        }.sortedWith(compareBy<RecurringBill> { !it.isActive }.thenBy { it.nextDueMillis })
    }

    val defaultCurrencySymbol = remember(wallets, defaultWalletId) {
        val w = wallets.firstOrNull { it.id == defaultWalletId } ?: wallets.firstOrNull()
        w?.currencySymbol?.ifBlank { null } ?: "₹"
    }
    val walletSymbolMap = remember(wallets, defaultCurrencySymbol) {
        wallets.associate { it.id to (it.currencySymbol.ifBlank { null } ?: defaultCurrencySymbol) }
    }

    val defaultExpenseCatId = remember(categories) {
        categories.firstOrNull {
            !it.isIncome && (
                it.name.contains("bill", ignoreCase = true) ||
                    it.name.contains("util", ignoreCase = true) ||
                    it.name.contains("sub", ignoreCase = true) ||
                    it.name.contains("rent", ignoreCase = true)
                )
        }?.id ?: categories.firstOrNull { !it.isIncome }?.id ?: 1L
    }
    val resolvedWalletId = defaultWalletId ?: wallets.firstOrNull()?.id ?: 1L

    if (showEmiCalculator) {
        EmiCalculatorScreen(
            defaultWalletId = resolvedWalletId,
            defaultCategoryId = defaultExpenseCatId,
            currencySymbol = defaultCurrencySymbol,
            onBack = { showEmiCalculator = false },
            onAddRecurringBill = { bill ->
                scope.launch {
                    bills = RecurringBillsStore.upsertBillSuspend(context, bill)
                }
                showEmiCalculator = false
                Toast.makeText(context, "Added ${bill.name}", Toast.LENGTH_SHORT).show()
            }
        )
        return
    }

    val cs = LedgeKitDesign.colors
    Scaffold(
        containerColor = cs.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.EventRepeat,
                            contentDescription = null,
                            tint = D3Colors.SignalBright,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.screen_recurring_bills),
                            color = LedgeKitDesign.colors.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = LedgeKitDesign.colors.textPrimary)
                    }
                },
                actions = {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = D3Colors.SignalPrimary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, D3Colors.SignalPrimary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .clickable { showEmiCalculator = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Calculate,
                                contentDescription = "EMI Calculator",
                                tint = D3Colors.SignalBright,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "EMI Calc",
                                color = D3Colors.SignalBright,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    IconButton(onClick = { showGuide = true }) {
                        Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = "Guide", tint = D3Colors.SignalBright)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = LedgeKitDesign.colors.surfacePrimary)
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    editingBill = null
                    showEditDialog = true
                },
                containerColor = D3Colors.SignalPrimary,
                contentColor = Color.White
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Add Bill", fontWeight = FontWeight.Bold)
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .background(cs.background),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Lime-Green Tactile Bills Hero Card + 14-block Auto-Log Coverage Meter
            item {
                val activeCount = bills.count { it.isActive }.coerceAtLeast(1)
                val autoRatio = (autoLogCount.toFloat() / activeCount.toFloat()).coerceIn(0f, 1f)
                val limeInk = TactileVelocityTokens.limeHeroInk()
                val limeSub = TactileVelocityTokens.limeHeroSubInk()
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, TactileVelocityTokens.limeHeroBorder()),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(TactileVelocityTokens.limeHeroBrush())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("MONTHLY FIXED", color = limeSub, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "$defaultCurrencySymbol${String.format(Locale.US, "%.0f", monthlyTotal)}",
                                    color = limeInk,
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TactileFloatingPillBadge(
                                    text = "$dueSoonCount due soon",
                                    containerColor = if (dueSoonCount > 0) TactileVelocityTokens.pastelAmberBg() else TactileVelocityTokens.royalFrostedPillBg(),
                                    contentColor = if (dueSoonCount > 0) TactileVelocityTokens.pastelAmberText() else limeInk
                                )
                                TactileFloatingPillBadge(
                                    text = "$autoLogCount auto",
                                    containerColor = TactileVelocityTokens.limeActiveDayBg(),
                                    contentColor = TactileVelocityTokens.limeActiveDayText()
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Auto-Log", color = limeSub, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                TactileSegmentedDotRow(
                                    filledCount = autoLogCount,
                                    totalCount = activeCount,
                                    filledColor = TactileVelocityTokens.limeMeterFilled(),
                                    emptyBorderColor = limeSub.copy(alpha = 0.45f),
                                    dotSize = 8.dp
                                )
                            }
                            TactileChunkedSquareMeter(fillFraction = autoRatio)
                        }
                    }
                }
            }

            // EMI Calculator Quick-Launch Banner
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cs.surfacePrimary,
                    border = BorderStroke(1.dp, cs.borderPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showEmiCalculator = true }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = D3Colors.SignalPrimary.copy(alpha = 0.14f),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Calculate,
                                    contentDescription = null,
                                    tint = D3Colors.SignalBright,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "EMI Calculator",
                                color = cs.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Standard, App Charge & No-Cost breakdown",
                                color = cs.textSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = "Open EMI Calculator",
                            tint = cs.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Dark-Ink Segmented Filter Pills
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "All (${bills.size})" to 0,
                        "Due Soon ($dueSoonCount)" to 1,
                        "Auto-Log ($autoLogCount)" to 2,
                        "Paused (${bills.count { !it.isActive }})" to 3
                    ).forEach { (label, idx) ->
                        val selected = filterMode == idx
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) TactileVelocityTokens.royalBlueCta else cs.surfacePrimary,
                            border = BorderStroke(1.dp, if (selected) TactileVelocityTokens.royalBlueCta else cs.borderPrimary),
                            modifier = Modifier.clickable { filterMode = idx }
                        ) {
                            Text(
                                text = label,
                                color = if (selected) Color.White else cs.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            if (filteredBills.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = LedgeKitDesign.colors.surfacePrimary,
                        border = BorderStroke(1.dp, LedgeKitDesign.colors.borderPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.EventRepeat,
                                contentDescription = null,
                                tint = D3Colors.SignalPrimary,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = if (bills.isEmpty()) "No recurring bills yet" else "No bills match this filter",
                                color = LedgeKitDesign.colors.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Add EMIs, rent, broadband, mobile recharge, or OTT subscriptions with due alerts and optional auto-logging.",
                                color = LedgeKitDesign.colors.textSecondary,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            } else {
                items(filteredBills, key = { it.id }) { bill ->
                    val days = RecurringBillsStore.daysUntilDue(bill)
                    val dueBadgeText = when {
                        !bill.isActive -> "Paused"
                        days < 0 -> "Overdue ${-days}d"
                        days == 0 -> "Due Today"
                        days == 1 -> "Due Tomorrow"
                        else -> "In ${days}d"
                    }
                    val dueBadgeColor = when {
                        !bill.isActive -> Color(0xFF64748B)
                        days < 0 -> Color(0xFFFB7185)
                        days <= bill.remindDaysBefore -> Color(0xFFFBBF24)
                        else -> Color(0xFF34D399)
                    }
                    val walletName = wallets.firstOrNull { it.id == bill.walletId }?.name ?: "Wallet"

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = cs.surfacePrimary,
                        border = BorderStroke(
                            1.dp,
                            if (bill.isActive && days <= 0) Color(0xFFFB7185).copy(alpha = 0.55f) else cs.borderPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                editingBill = bill
                                showEditDialog = true
                            }
                    ) {
                        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                            Box(
                                modifier = Modifier
                                    .width(3.5.dp)
                                    .fillMaxHeight()
                                    .background(dueBadgeColor)
                            )
                            Column(
                                modifier = Modifier.weight(1f).padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                    Text(bill.tag.emoji, fontSize = 22.sp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = bill.name,
                                            color = if (bill.isActive) LedgeKitDesign.colors.textPrimary else LedgeKitDesign.colors.textSecondary,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${bill.cycle.label} • Due ${DateTimeFormatters.formatDayMonthYear(bill.nextDueMillis)} • $walletName",
                                            color = LedgeKitDesign.colors.textSecondary,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                val billSym = walletSymbolMap[bill.walletId] ?: defaultCurrencySymbol
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "$billSym${String.format(Locale.US, "%.0f", bill.amount)}",
                                        color = LedgeKitDesign.colors.textPrimary,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = dueBadgeColor.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = dueBadgeText,
                                            color = dueBadgeColor,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (bill.autoLogToLedger) {
                                        Surface(
                                            shape = RoundedCornerShape(99.dp),
                                            color = Color(0xFF10B981).copy(alpha = 0.15f)
                                        ) {
                                            Text(
                                                text = "⚡ Auto-Log",
                                                color = LedgeKitDesign.colors.textSuccess,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(99.dp),
                                        color = LedgeKitDesign.colors.surfaceSecondary
                                    ) {
                                        Text(
                                            text = "Alert ${bill.remindDaysBefore}d before",
                                            color = LedgeKitDesign.colors.textSecondary,
                                            fontSize = 11.sp,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                if (bill.isActive) {
                                    Button(
                                        onClick = {
                                            val (updatedBill, tx) = RecurringBillsStore.markBillPaid(bill)
                                            scope.launch {
                                                bills = RecurringBillsStore.upsertBillSuspend(context, updatedBill)
                                            }
                                            onLogBillToLedger(tx)
                                            val paidSym = walletSymbolMap[bill.walletId] ?: defaultCurrencySymbol
                                            Toast.makeText(
                                                context,
                                                "Logged $paidSym${String.format(Locale.US, "%.0f", bill.amount)} & moved next due to ${DateTimeFormatters.formatDayMonthYear(updatedBill.nextDueMillis)}",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Text(
                                            text = "Mark Paid & Log",
                                            color = Color(0xFF052E16),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditDialog) {
        AddOrEditBillSheet(
            initialBill = editingBill,
            wallets = wallets,
            defaultWalletId = resolvedWalletId,
            defaultCategoryId = defaultExpenseCatId,
            onDismiss = {
                showEditDialog = false
                editingBill = null
            },
            onSave = { bill ->
                scope.launch {
                    bills = RecurringBillsStore.upsertBillSuspend(context, bill)
                }
                showEditDialog = false
                editingBill = null
                Toast.makeText(context, "Saved ${bill.name}", Toast.LENGTH_SHORT).show()
            },
            onDelete = { id ->
                scope.launch {
                    bills = RecurringBillsStore.deleteBillSuspend(context, id)
                }
                showEditDialog = false
                editingBill = null
                Toast.makeText(context, "Deleted bill", Toast.LENGTH_SHORT).show()
            }
        )
    }
    if (showGuide) {
        FeatureWalkthroughDialog(
            screenTitle = "Recurring Bills",
            screenPurpose = "Tracks all your fixed monthly/yearly bills (EMIs, rent, broadband, mobile recharge, OTT) in one place so you never miss a due date and always know your fixed monthly burn.",
            steps = listOf(
                WalkthroughStep(
                    title = "Monthly Fixed & Due KPIs",
                    badge = "Overview",
                    whyItExists = "Converts weekly, monthly, quarterly, and yearly bills into one clear Monthly Fixed Cost figure, while counting how many bills are due soon.",
                    howToUse = "Check the top 3 cards anytime to see your fixed monthly commitment and active Auto-Log bills.",
                    icon = Icons.Default.Analytics,
                    accent = D3Colors.SignalBright
                ),
                WalkthroughStep(
                    title = "Filter Pills (All / Due Soon / Auto-Log / Paused)",
                    badge = "Filter",
                    whyItExists = "Quickly narrows your list to bills needing attention right now.",
                    howToUse = "Tap 'Due Soon' to focus on upcoming or overdue bills, or 'Paused' to review inactive subscriptions.",
                    icon = Icons.Default.FilterList,
                    accent = Color(0xFFFBBF24)
                ),
                WalkthroughStep(
                    title = "+ Add Bill & Presets",
                    badge = "Create",
                    whyItExists = "Lets you add EMIs, rent, broadband, OTT, electricity, or insurance with custom due dates and billing cycles.",
                    howToUse = "Tap '+ Add Bill', pick a quick tag chip, enter amount, cycle, wallet, and Next Due Date.",
                    icon = Icons.Default.Add,
                    accent = D3Colors.SignalPrimary
                ),
                WalkthroughStep(
                    title = "Due Alert Lead Time",
                    badge = "Alerts",
                    whyItExists = "Sends you an Android notification before a bill is due so you can keep balance ready.",
                    howToUse = "Inside Add/Edit Bill, pick 0 (Same day), 1d, 2d, 3d, or 5d before the due date.",
                    icon = Icons.Default.NotificationsActive,
                    accent = Color(0xFFF59E0B)
                ),
                WalkthroughStep(
                    title = "Auto-Log on Due Date",
                    badge = "Automation",
                    whyItExists = "Automatically creates an expense entry in your chosen LedgeKit wallet when the due date arrives and advances the bill to the next cycle.",
                    howToUse = "Toggle 'Auto-Log on Due Date' ON for fixed auto-debit bills like EMIs or OTT plans.",
                    icon = Icons.Default.Bolt,
                    accent = Color(0xFF34D399)
                ),
                WalkthroughStep(
                    title = "Mark Paid & Log",
                    badge = "1-Tap Action",
                    whyItExists = "For manual bills, logs the expense directly to your wallet and moves the due date forward by one billing cycle in a single tap.",
                    howToUse = "Tap the green 'Mark Paid & Log' button on any bill card right after paying it.",
                    icon = Icons.Default.CheckCircle,
                    accent = Color(0xFF10B981)
                )
            ),
            onDismiss = {
                scope.launch { WalkthroughPrefs.markSeenSuspend(context, "recurring_bills") }
                showGuide = false
            }
        )
    }
}

@Composable
private fun BillKpiCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = LedgeKitDesign.colors.surfacePrimary,
        border = BorderStroke(1.dp, LedgeKitDesign.colors.borderPrimary),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, color = LedgeKitDesign.colors.textSecondary, fontSize = 11.sp)
            Spacer(Modifier.height(4.dp))
            Text(value, color = accent, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}
