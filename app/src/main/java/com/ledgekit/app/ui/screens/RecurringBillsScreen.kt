package com.ledgekit.app.ui.screens

import androidx.compose.ui.res.stringResource
import com.ledgekit.app.R

import com.ledgekit.app.data.Money
import com.ledgekit.app.ui.theme.D3Colors

import kotlinx.coroutines.launch
import android.app.DatePickerDialog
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.BillCycle
import com.ledgekit.app.data.BillTag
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
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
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
                            color = D3Colors.DarkTextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = D3Colors.DarkTextPrimary)
                    }
                },
                actions = {
                    IconButton(onClick = { showGuide = true }) {
                        Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = "Guide", tint = D3Colors.SignalBright)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = D3Colors.DarkBgWindow)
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
                        color = D3Colors.DarkBgCard,
                        border = BorderStroke(1.dp, D3Colors.DarkBorderStrong),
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
                                color = D3Colors.DarkTextPrimary,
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
                                            color = if (bill.isActive) D3Colors.DarkTextPrimary else LedgeKitDesign.colors.textSecondary,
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
                                        color = D3Colors.DarkTextPrimary,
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
                                        color = D3Colors.DarkBgElevated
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
        AddOrEditBillDialog(
            initialBill = editingBill,
            wallets = wallets,
            categories = categories,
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
        color = D3Colors.DarkBgCard,
        border = BorderStroke(1.dp, D3Colors.DarkBorderStrong),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, color = LedgeKitDesign.colors.textSecondary, fontSize = 11.sp)
            Spacer(Modifier.height(4.dp))
            Text(value, color = accent, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}

@Composable
private fun AddOrEditBillDialog(
    initialBill: RecurringBill?,
    wallets: List<WalletEntity>,
    categories: List<CategoryEntity>,
    defaultWalletId: Long,
    defaultCategoryId: Long,
    onDismiss: () -> Unit,
    onSave: (RecurringBill) -> Unit,
    onDelete: (String) -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(initialBill?.name ?: "") }
    var amountText by remember { mutableStateOf(initialBill?.amount?.let { if (it > 0) String.format(Locale.US, "%.0f", it) else "" } ?: "") }
    var cycle by remember { mutableStateOf(initialBill?.cycle ?: BillCycle.MONTHLY) }
    var tag by remember { mutableStateOf(initialBill?.tag ?: BillTag.EMI) }
    var nextDueMillis by remember { mutableLongStateOf(initialBill?.nextDueMillis ?: System.currentTimeMillis()) }
    var remindDays by remember { mutableIntStateOf(initialBill?.remindDaysBefore ?: 2) }
    var autoLog by remember { mutableStateOf(initialBill?.autoLogToLedger ?: false) }
    var isActive by remember { mutableStateOf(initialBill?.isActive ?: true) }
    var walletId by remember { mutableLongStateOf(initialBill?.walletId ?: defaultWalletId) }
    var note by remember { mutableStateOf(initialBill?.note ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = D3Colors.DarkBgCard,
        titleContentColor = D3Colors.DarkTextPrimary,
        textContentColor = LedgeKitDesign.colors.textPrimary,
        title = {
            Text(
                text = if (initialBill == null) "Add Recurring Bill" else "Edit Recurring Bill",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Quick Presets
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BillTag.entries.forEach { t ->
                        val sel = tag == t
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = if (sel) D3Colors.SignalPrimary else D3Colors.DarkBgElevated,
                            modifier = Modifier.clickable {
                                tag = t
                                if (name.isBlank()) name = t.label
                            }
                        ) {
                            Text(
                                text = "${t.emoji} ${t.label}",
                                color = if (sel) Color.White else LedgeKitDesign.colors.textPrimary,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Bill Name (e.g., Home Rent, Netflix)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                val dialogSym = wallets.firstOrNull { it.id == walletId }?.currencySymbol?.ifBlank { null } ?: "₹"
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Amount ($dialogSym)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )

                // Cycle selector
                Text("Billing Cycle", color = LedgeKitDesign.colors.textSecondary, fontSize = 12.sp)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BillCycle.entries.forEach { c ->
                        val sel = cycle == c
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (sel) D3Colors.SignalPrimary else D3Colors.DarkBgElevated,
                            modifier = Modifier.clickable { cycle = c }
                        ) {
                            Text(
                                text = c.label,
                                color = if (sel) Color.White else LedgeKitDesign.colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                // Due date picker button
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = D3Colors.DarkBgElevated,
                    border = BorderStroke(1.dp, D3Colors.DarkBorderStrong),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val zone = ZoneId.systemDefault()
                            val current = Instant.ofEpochMilli(nextDueMillis).atZone(zone).toLocalDate()
                            DatePickerDialog(
                                context,
                                { _, y, m, d ->
                                    nextDueMillis = LocalDate.of(y, m + 1, d)
                                        .atTime(9, 0)
                                        .atZone(zone)
                                        .toInstant()
                                        .toEpochMilli()
                                },
                                current.year,
                                current.monthValue - 1,
                                current.dayOfMonth
                            ).show()
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Next Due Date", color = LedgeKitDesign.colors.textSecondary, fontSize = 12.sp)
                        Text(DateTimeFormatters.formatDayMonthYear(nextDueMillis), color = D3Colors.DarkTextPrimary, fontWeight = FontWeight.Bold)
                    }
                }

                // Wallet picker
                if (wallets.isNotEmpty()) {
                    Text("Pay From Wallet", color = LedgeKitDesign.colors.textSecondary, fontSize = 12.sp)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        wallets.forEach { w ->
                            val sel = walletId == w.id
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = if (sel) Color(0xFF10B981) else D3Colors.DarkBgElevated,
                                modifier = Modifier.clickable { walletId = w.id }
                            ) {
                                Text(
                                    text = w.name,
                                    color = if (sel) Color(0xFF052E16) else LedgeKitDesign.colors.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                // Remind days selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Due Alert Lead Time", color = LedgeKitDesign.colors.textPrimary, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0, 1, 2, 3, 5).forEach { d ->
                            val sel = remindDays == d
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (sel) D3Colors.SignalPrimary else D3Colors.DarkBgElevated,
                                modifier = Modifier.clickable { remindDays = d }
                            ) {
                                Text(
                                    text = if (d == 0) "Same day" else "${d}d",
                                    color = if (sel) Color.White else LedgeKitDesign.colors.textPrimary,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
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
                        Text("Auto-Log on Due Date", color = D3Colors.DarkTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("Automatically adds expense to ledger when due", color = LedgeKitDesign.colors.textSecondary, fontSize = 11.sp)
                    }
                    Switch(checked = autoLog, onCheckedChange = { autoLog = it })
                }

                if (initialBill != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Active", color = D3Colors.DarkTextPrimary, fontSize = 13.sp)
                        Switch(checked = isActive, onCheckedChange = { isActive = it })
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (name.isBlank() || !Money.isValidAmount(amt)) {
                        Toast.makeText(context, "Enter a bill name and valid amount", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    onSave(
                        (initialBill ?: RecurringBill(
                            name = name.trim(),
                            amount = amt,
                            nextDueMillis = nextDueMillis
                        )).copy(
                            name = name.trim(),
                            amount = amt,
                            cycle = cycle,
                            tag = tag,
                            nextDueMillis = nextDueMillis,
                            remindDaysBefore = remindDays,
                            autoLogToLedger = autoLog,
                            walletId = walletId,
                            categoryId = initialBill?.categoryId ?: defaultCategoryId,
                            note = note.trim(),
                            isActive = isActive
                        )
                    )
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (initialBill != null) {
                    TextButton(onClick = { onDelete(initialBill.id) }) {
                        Text("Delete", color = Color(0xFFFB7185))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    )
}
