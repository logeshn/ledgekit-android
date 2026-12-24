package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.theme.LedgeKitDesign

import com.ledgekit.app.ui.theme.LedgeKitLetterSpacing
import com.ledgekit.app.ui.theme.LedgeKitTextStyles

import com.ledgekit.app.ui.theme.CoreColors

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.outlined.Percent
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.BillCycle
import com.ledgekit.app.data.BillTag
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.RecurringBill
import com.ledgekit.app.data.RecurringBillsStore
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.components.WalkthroughPrefs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private data class GuideStepSpec(
    val badge: String,
    val title: String,
    val whatItDoes: String,
    val howToUse: String
)

private val RECURRING_GUIDE_STEPS = listOf(
    GuideStepSpec(
        badge = "Overview",
        title = "Monthly Fixed & Due KPIs",
        whatItDoes = "Converts weekly, monthly, quarterly, and yearly bills into one clear Monthly Fixed Cost figure, while counting how many bills are due soon.",
        howToUse = "Check the top 3 cards anytime to see your fixed monthly commitment and active Auto-Log bills."
    ),
    GuideStepSpec(
        badge = "Filter",
        title = "Filter Pills (All / Due Soon / Auto-Log / Paused)",
        whatItDoes = "Quickly narrows your list to bills needing attention right now.",
        howToUse = "Tap Due Soon to focus on upcoming or overdue bills, or Paused to review inactive subscriptions."
    ),
    GuideStepSpec(
        badge = "Create",
        title = "+ Add Bill & Presets",
        whatItDoes = "Lets you add EMIs, rent, broadband, OTT, electricity, or insurance with custom due dates and billing cycles.",
        howToUse = "Tap + Add Bill, pick a quick tag chip, enter amount, cycle, wallet, and Next Due Date."
    ),
    GuideStepSpec(
        badge = "Alerts",
        title = "Due Alert Lead Time",
        whatItDoes = "Sends you an Android notification before a bill is due so you can keep balance ready.",
        howToUse = "Inside Add/Edit Bill, pick 0 (Same day), 1d, 2d, 3d, or 5d before the due date."
    ),
    GuideStepSpec(
        badge = "Automation",
        title = "Auto-Log on Due Date",
        whatItDoes = "Automatically creates an expense entry in your chosen LedgeKit wallet when the due date arrives and advances the bill to the next cycle.",
        howToUse = "Toggle Auto-Log on Due Date ON for fixed auto-debit bills like EMIs or OTT plans."
    ),
    GuideStepSpec(
        badge = "1-Tap Action",
        title = "Mark Paid & Log",
        whatItDoes = "For manual bills, logs the expense directly to your wallet and moves the due date forward by one billing cycle in a single tap.",
        howToUse = "Tap the Mark Paid & Log button on any bill card right after paying it."
    )
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecurringBillsScreen(
    wallets: List<WalletEntity>,
    categories: List<CategoryEntity>,
    defaultWalletId: Long?,
    onBack: () -> Unit,
    onLogBillToLedger: (TransactionEntity) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val p = rememberRecurringBillsPalette()

    var bills by remember { mutableStateOf<List<RecurringBill>>(emptyList()) }
    var showGuide by remember { mutableStateOf(false) }
    var showEmiCalculator by remember { mutableStateOf(false) }
    var filterMode by remember { mutableIntStateOf(0) } // 0=All, 1=Due Soon, 2=Auto-Log, 3=Paused
    var showEditDialog by remember { mutableStateOf(false) }
    var editingBill by remember { mutableStateOf<RecurringBill?>(null) }
    var inlineToast by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        showGuide = !WalkthroughPrefs.hasSeenSuspend(context, "recurring_bills")
        bills = RecurringBillsStore.loadBillsSuspend(context)
    }

    LaunchedEffect(inlineToast) {
        if (inlineToast.isNotBlank()) {
            delay(3000L)
            inlineToast = ""
        }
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
            currencySymbol = defaultCurrencySymbol,
            onBack = { showEmiCalculator = false },
            onAddToBills = { name, monthlyAmount, note ->
                val newBill = RecurringBill(
                    name = name,
                    amount = monthlyAmount,
                    cycle = BillCycle.MONTHLY,
                    tag = BillTag.EMI,
                    nextDueMillis = System.currentTimeMillis(),
                    remindDaysBefore = 2,
                    autoLogToLedger = false,
                    walletId = resolvedWalletId,
                    categoryId = defaultExpenseCatId,
                    note = note,
                    isActive = true
                )
                scope.launch {
                    bills = RecurringBillsStore.upsertBillSuspend(context, newBill)
                }
                Toast.makeText(context, "Added $name to Recurring Bills", Toast.LENGTH_SHORT).show()
            }
        )
        return
    }

    BackHandler { onBack() }

    val monthlyTotal = remember(bills) { RecurringBillsStore.monthlyEquivalentTotal(bills) }
    val activeBills = remember(bills) { bills.filter { it.isActive } }
    val activeCount = activeBills.size
    val dueSoonCount = remember(bills) {
        bills.count { it.isActive && RecurringBillsStore.daysUntilDue(it) <= it.remindDaysBefore }
    }
    val autoLogCount = remember(activeBills) { activeBills.count { it.autoLogToLedger } }
    val pausedCount = remember(bills, activeCount) { bills.size - activeCount }
    val coverageFraction = remember(autoLogCount, activeCount) {
        if (activeCount > 0) (autoLogCount.toFloat() / activeCount.toFloat()).coerceIn(0f, 1f) else 0f
    }

    val filteredBills = remember(bills, filterMode) {
        when (filterMode) {
            1 -> bills.filter { it.isActive && RecurringBillsStore.daysUntilDue(it) <= it.remindDaysBefore }
            2 -> bills.filter { it.isActive && it.autoLogToLedger }
            3 -> bills.filter { !it.isActive }
            else -> bills
        }.sortedWith(compareBy<RecurringBill> { !it.isActive }.thenBy { it.nextDueMillis })
    }

    fun groupLabelOf(bill: RecurringBill): String = when {
        !bill.isActive -> "PAUSED"
        RecurringBillsStore.daysUntilDue(bill) <= bill.remindDaysBefore -> "NEEDS ATTENTION"
        else -> "UPCOMING"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(p.bgPage)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Header Row
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = p.bgCard,
                        modifier = Modifier
                            .size(44.dp)
                            .clickable { onBack() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = p.inkPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Text(
                        text = "Recurring Bills",
                        color = p.inkPrimary,
                        fontSize = LedgeKitTextStyles.Title1.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = LedgeKitLetterSpacing.Snug,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = p.royalBlueTint,
                        modifier = Modifier
                            .height(44.dp)
                            .clickable { showEmiCalculator = true }
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "EMI Calc",
                                color = p.royalBlueDark,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = p.bgCard,
                        modifier = Modifier
                            .size(44.dp)
                            .clickable { showGuide = true }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "?",
                                color = p.royalBlueDark,
                                fontSize = LedgeKitTextStyles.Body3.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Blue Hero Card
            item(key = "hero") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = p.royalBlue,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "MONTHLY FIXED",
                            color = CoreColors.Grayscale00,
                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = LedgeKitLetterSpacing.Wide
                        )
                        Text(
                            text = "$defaultCurrencySymbol${String.format(Locale.US, "%.0f", monthlyTotal)}",
                            color = CoreColors.Grayscale00,
                            fontSize = LedgeKitTextStyles.Heading2.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = LedgeKitLetterSpacing.Tighter,
                            style = TextStyle(fontFeatureSettings = "tnum")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (dueSoonCount > 0) p.warnBg else p.pillBg
                            ) {
                                Text(
                                    text = "$dueSoonCount due soon",
                                    color = if (dueSoonCount > 0) p.warnFg else p.inkMuted,
                                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = CoreColors.Grayscale00
                            ) {
                                Text(
                                    text = "$autoLogCount auto",
                                    color = CoreColors.Primary700,
                                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Auto-Log",
                                color = CoreColors.Grayscale00,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(p.heroTrack)
                            ) {
                                if (coverageFraction > 0f) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(coverageFraction)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(CoreColors.Grayscale00)
                                    )
                                }
                            }
                            Text(
                                text = "$autoLogCount of $activeCount",
                                color = CoreColors.Grayscale00,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize
                            )
                        }
                    }
                }
            }

            // EMI Calculator Entry Card
            item(key = "emi_banner") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = p.bgCard,
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(
                            elevation = 2.dp,
                            shape = RoundedCornerShape(24.dp),
                            ambientColor = p.inkPrimary.copy(alpha = 0.08f),
                            spotColor = p.inkPrimary.copy(alpha = 0.08f)
                        )
                        .clickable { showEmiCalculator = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(p.royalBlueTint),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Percent,
                                contentDescription = null,
                                tint = p.royalBlueDark,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "EMI Calculator",
                                color = p.inkPrimary,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Standard, App Charge & No-Cost breakdown",
                                color = p.inkMuted,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = p.inkSubtle,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Wrapping Filter Pills
            item(key = "filters") {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "All (${bills.size})" to 0,
                        "Due Soon ($dueSoonCount)" to 1,
                        "Auto-Log ($autoLogCount)" to 2,
                        "Paused ($pausedCount)" to 3
                    ).forEach { (label, idx) ->
                        val selected = filterMode == idx
                        Box(
                            modifier = Modifier
                                .height(44.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .background(if (selected) p.selectedDarkPillBg else p.trackBg)
                                .clickable { filterMode = idx }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (selected) p.selectedDarkPillFg else p.inkMuted,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Empty State or Grouped Bill Cards
            if (filteredBills.isEmpty()) {
                item(key = "empty") {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = p.bgCard,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(p.royalBlueTint),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Repeat,
                                    contentDescription = null,
                                    tint = p.royalBlueDark,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Text(
                                text = if (bills.isEmpty()) "No recurring bills yet" else "No bills match this filter",
                                color = p.inkPrimary,
                                fontSize = LedgeKitTextStyles.Body3.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Add EMIs, rent, broadband, mobile recharge, or OTT subscriptions with due alerts and optional auto-logging.",
                                color = p.inkMuted,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                lineHeight = LedgeKitTextStyles.Body6.lineHeight,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(filteredBills, key = { _, b -> b.id }) { index, bill ->
                    val currentGroup = groupLabelOf(bill)
                    val showSectionHeader = index == 0 || groupLabelOf(filteredBills[index - 1]) != currentGroup

                    val days = RecurringBillsStore.daysUntilDue(bill)
                    val dueBadgeText = when {
                        !bill.isActive -> "Paused"
                        days < 0 -> "Overdue ${-days}d"
                        days == 0 -> "Due Today"
                        days == 1 -> "Due Tomorrow"
                        else -> "In ${days}d"
                    }
                    val (badgeBg, badgeFg) = when {
                        !bill.isActive -> p.pillBg to p.inkMuted
                        days < 0 -> p.dangerBg to p.dangerFg
                        days <= bill.remindDaysBefore -> p.warnBg to p.warnFg
                        else -> p.okBg to p.okFg
                    }
                    val cardBorderColor = if (bill.isActive && days <= 0) p.dangerBorder else p.bgCard
                    val walletName = wallets.firstOrNull { it.id == bill.walletId }?.name ?: "Wallet"
                    val billSym = walletSymbolMap[bill.walletId] ?: defaultCurrencySymbol

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (showSectionHeader) {
                            Text(
                                text = currentGroup,
                                color = p.inkMuted,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = LedgeKitLetterSpacing.Wide,
                                modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = p.bgCard,
                            border = BorderStroke(1.5.dp, cardBorderColor),
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(
                                    elevation = 2.dp,
                                    shape = RoundedCornerShape(24.dp),
                                    ambientColor = p.inkPrimary.copy(alpha = 0.08f),
                                    spotColor = p.inkPrimary.copy(alpha = 0.08f)
                                )
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // Main clickable info row -> opens Edit Recurring Bill
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            editingBill = bill
                                            showEditDialog = true
                                        },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(p.royalBlueTint),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = billTagVectorIcon(bill.tag),
                                            contentDescription = bill.tag.label,
                                            tint = p.royalBlueDark,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }

                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = bill.name,
                                            color = p.inkPrimary,
                                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${bill.cycle.label} • Due ${DateTimeFormatters.formatDayMonthYear(bill.nextDueMillis)} • $walletName",
                                            color = p.inkMuted,
                                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                            lineHeight = LedgeKitTextStyles.Caption5.lineHeight,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Column(
                                        horizontalAlignment = Alignment.End,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "$billSym${String.format(Locale.US, "%.0f", bill.amount)}",
                                            color = p.dangerFg,
                                            fontSize = LedgeKitTextStyles.Body3.fontSize,
                                            fontWeight = FontWeight.SemiBold,
                                            style = TextStyle(fontFeatureSettings = "tnum")
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = badgeBg
                                        ) {
                                            Text(
                                                text = dueBadgeText,
                                                color = badgeFg,
                                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }

                                // Action & Tag Pills Row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (bill.autoLogToLedger) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = p.okBg
                                        ) {
                                            Text(
                                                text = "Auto-Log",
                                                color = p.okFg,
                                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = p.pillBg
                                    ) {
                                        Text(
                                            text = "Alert ${bill.remindDaysBefore}d before",
                                            color = p.inkMuted,
                                            fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }

                                    Spacer(Modifier.weight(1f))

                                    if (bill.isActive) {
                                        Box(
                                            modifier = Modifier
                                                .height(44.dp)
                                                .clip(RoundedCornerShape(24.dp))
                                                .background(p.pillBg)
                                                .clickable {
                                                    val (updatedBill, tx) = RecurringBillsStore.markBillPaid(bill)
                                                    scope.launch {
                                                        bills = RecurringBillsStore.upsertBillSuspend(context, updatedBill)
                                                    }
                                                    onLogBillToLedger(tx)
                                                    val msg = "Logged $billSym${String.format(Locale.US, "%.0f", bill.amount)} & moved next due to ${DateTimeFormatters.formatDayMonthYear(updatedBill.nextDueMillis)}"
                                                    inlineToast = msg
                                                }
                                                .padding(horizontal = 14.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "Mark Paid & Log",
                                                color = p.royalBlueDark,
                                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                                fontWeight = FontWeight.SemiBold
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

        // Prototype Inline Dark Toast Banner
        AnimatedVisibility(
            visible = inlineToast.isNotBlank(),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, bottom = 88.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = p.toastBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = inlineToast,
                    color = p.toastFg,
                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
        }

        // Prototype Floating Pill FAB ("+ Add Bill")
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = p.royalBlue,
            shadowElevation = 4.dp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 20.dp)
                .height(56.dp)
                .clickable {
                    editingBill = null
                    showEditDialog = true
                }
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    tint = CoreColors.Grayscale00,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Add Bill",
                    color = CoreColors.Grayscale00,
                    fontSize = LedgeKitTextStyles.Body3.fontSize,
                    fontWeight = FontWeight.SemiBold
                )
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
                inlineToast = "Saved ${bill.name}"
            },
            onDelete = { id ->
                scope.launch {
                    bills = RecurringBillsStore.deleteBillSuspend(context, id)
                }
                showEditDialog = false
                editingBill = null
                inlineToast = "Deleted bill"
            }
        )
    }

    if (showGuide) {
        RecurringBillsGuideSheet(
            onDismiss = {
                scope.launch { WalkthroughPrefs.markSeenSuspend(context, "recurring_bills") }
                showGuide = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecurringBillsGuideSheet(
    onDismiss: () -> Unit
) {
    val p = rememberRecurringBillsPalette()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var stepIndex by remember { mutableIntStateOf(0) }
    var viewAll by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = p.bgPage,
        dragHandle = { BottomSheetDefaults.DragHandle(color = LedgeKitDesign.colors.borderTertiary) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Guide Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Recurring Bills Guide",
                        color = p.inkPrimary,
                        fontSize = LedgeKitTextStyles.Title1.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Swipe cards or tap Next to explore",
                        color = p.inkMuted,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = p.pillBg,
                    modifier = Modifier
                        .size(44.dp)
                        .clickable { onDismiss() }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close Guide",
                            tint = p.inkMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Why This Screen Exists Callout
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = p.royalBlueTint,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "WHY THIS SCREEN EXISTS",
                        color = p.royalBlueDark,
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Tracks all your fixed monthly/yearly bills (EMIs, rent, broadband, mobile recharge, OTT) in one place so you never miss a due date and always know your fixed monthly burn.",
                        color = p.inkPrimary,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        lineHeight = LedgeKitTextStyles.Body6.lineHeight
                    )
                }
            }

            // 2-Column Segmented Tabs
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = p.guideTrackBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Step-by-Step Tour" to false, "View All (${RECURRING_GUIDE_STEPS.size})" to true).forEach { (label, allMode) ->
                        val selected = viewAll == allMode
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) p.bgCard else Color.Transparent,
                            shadowElevation = if (selected) 2.dp else 0.dp,
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clickable { viewAll = allMode }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    color = if (selected) p.royalBlueDark else p.inkMuted,
                                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            // Step Card(s)
            val displayedSteps = if (viewAll) {
                RECURRING_GUIDE_STEPS.mapIndexed { idx, step -> idx to step }
            } else {
                listOf(stepIndex to RECURRING_GUIDE_STEPS[stepIndex])
            }

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                displayedSteps.forEach { (idx, step) ->
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = p.bgCard,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "STEP ${idx + 1} OF ${RECURRING_GUIDE_STEPS.size} • ${step.badge.uppercase(Locale.US)}",
                                color = p.royalBlueDark,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = step.title,
                                color = p.inkPrimary,
                                fontSize = LedgeKitTextStyles.Body3.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "What it does",
                                color = p.inkMuted,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = step.whatItDoes,
                                color = p.inkPrimary,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                lineHeight = LedgeKitTextStyles.Body6.lineHeight
                            )
                            Text(
                                text = "How to use it",
                                color = p.inkMuted,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = step.howToUse,
                                color = p.inkPrimary,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                lineHeight = LedgeKitTextStyles.Body6.lineHeight
                            )
                        }
                    }
                }
            }

            // Footer controls for Step-by-Step Tour
            if (!viewAll) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = p.pillBg,
                        modifier = Modifier
                            .height(56.dp)
                            .clickable { stepIndex = (stepIndex - 1).coerceAtLeast(0) }
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 22.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Previous",
                                color = p.inkMuted,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Button(
                        onClick = {
                            if (stepIndex < RECURRING_GUIDE_STEPS.lastIndex) {
                                stepIndex += 1
                            } else {
                                onDismiss()
                            }
                        },
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = p.royalBlue,
                            contentColor = CoreColors.Grayscale00
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                    ) {
                        Text(
                            text = if (stepIndex < RECURRING_GUIDE_STEPS.lastIndex) "Next →" else "Got It!",
                            fontSize = LedgeKitTextStyles.Body3.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
