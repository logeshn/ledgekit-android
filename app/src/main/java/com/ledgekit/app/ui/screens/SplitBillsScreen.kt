package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.theme.D3Colors

import kotlinx.coroutines.launch
import android.app.DatePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
import androidx.core.content.FileProvider
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.SplitBillsStore
import com.ledgekit.app.data.SplitExpenseItem
import com.ledgekit.app.data.SplitGroup
import com.ledgekit.app.data.SplitSettlementRecord
import com.ledgekit.app.data.SuggestedTransfer
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.components.FeatureWalkthroughDialog
import com.ledgekit.app.ui.components.WalkthroughPrefs
import com.ledgekit.app.ui.components.WalkthroughStep
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import com.ledgekit.app.data.DateTimeFormatters
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SplitBillsScreen(
    wallets: List<WalletEntity>,
    categories: List<CategoryEntity>,
    defaultWalletId: Long?,
    initialSelectedGroupId: String? = null,
    onBack: () -> Unit,
    onLogSettlementToLedger: (TransactionEntity) -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var groups by remember { mutableStateOf<List<SplitGroup>>(emptyList()) }
    var selectedGroupId by remember(initialSelectedGroupId) {
        mutableStateOf(initialSelectedGroupId)
    }
    LaunchedEffect(Unit) {
        val loaded = SplitBillsStore.loadGroupsSuspend(context)
        groups = loaded
        if (selectedGroupId == null) {
            selectedGroupId = loaded.firstOrNull()?.id
        }
    }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var showAddExpenseDialog by remember { mutableStateOf(false) }
    var showAddPersonDialog by remember { mutableStateOf(false) }
    var showShareDialog by remember { mutableStateOf(false) }
    var settlingTransfer by remember { mutableStateOf<SuggestedTransfer?>(null) }
    var showImportLinkDialog by remember { mutableStateOf(false) }
    var showGuide by remember { mutableStateOf(!WalkthroughPrefs.hasSeen(context, "split_bills")) }

    val selectedGroup = remember(groups, selectedGroupId) {
        groups.firstOrNull { it.id == selectedGroupId } ?: groups.firstOrNull()
    }
    val summary = remember(selectedGroup) {
        selectedGroup?.let { SplitBillsStore.computeSummary(it) }
    }

    val defaultExpenseCatId = remember(categories) {
        categories.firstOrNull { !it.isIncome }?.id ?: 1L
    }
    val defaultIncomeCatId = remember(categories) {
        categories.firstOrNull { it.isIncome }?.id ?: defaultExpenseCatId
    }
    val resolvedWalletId = defaultWalletId ?: wallets.firstOrNull()?.id ?: 1L

    Scaffold(
        containerColor = D3Colors.DarkBgApp,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Groups,
                            contentDescription = null,
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Split Bills & IOUs",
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
                    IconButton(onClick = { showImportLinkDialog = true }) {
                        Icon(Icons.Default.Download, contentDescription = "Import Link", tint = Color(0xFF94A3B8))
                    }
                    if (selectedGroup != null) {
                        IconButton(onClick = { showShareDialog = true }) {
                            Icon(Icons.Default.Share, contentDescription = "Share Split Link", tint = Color(0xFF38BDF8))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF10131C))
            )
        },
        floatingActionButton = {
            if (selectedGroup != null) {
                ExtendedFloatingActionButton(
                    onClick = { showAddExpenseDialog = true },
                    containerColor = Color(0xFF38BDF8),
                    contentColor = Color(0xFF082F49)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Add Split", fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .background(D3Colors.DarkBgApp),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Group Switcher Row
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = D3Colors.DarkBgElevated,
                        border = BorderStroke(1.dp, Color(0xFF38BDF8)),
                        modifier = Modifier.clickable { showCreateGroupDialog = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(15.dp))
                            Text("New Group", color = Color(0xFF38BDF8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    groups.forEach { g ->
                        val sel = g.id == selectedGroup?.id
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = if (sel) D3Colors.SignalPrimary else D3Colors.DarkBgCard,
                            border = BorderStroke(1.dp, if (sel) D3Colors.SignalBright else Color(0xFF262D40)),
                            modifier = Modifier.clickable { selectedGroupId = g.id }
                        ) {
                            Text(
                                text = g.name,
                                color = if (sel) Color.White else Color(0xFFCBD5E1),
                                fontSize = 12.sp,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            if (selectedGroup == null || summary == null) {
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
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.Groups, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(40.dp))
                            Text("Split Trips, Dinners & Shared Bills", color = D3Colors.DarkTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "Create a group, add who paid what, share a live link with friends, and settle balances directly into your LedgeKit wallet.",
                                color = Color(0xFF94A3B8),
                                fontSize = 13.sp
                            )
                            Button(onClick = { showCreateGroupDialog = true }) {
                                Text("Create First Group")
                            }
                        }
                    }
                }
            } else {
                // Group Summary Header Card
                item {
                    val yourNet = summary.yourNetBalance
                    val netLabel = when {
                        yourNet > 0.5 -> "Friends owe you ₹${"%.0f".format(yourNet)}"
                        yourNet < -0.5 -> "You owe ₹${"%.0f".format(abs(yourNet))}"
                        else -> "You are all settled!"
                    }
                    val netColor = when {
                        yourNet > 0.5 -> Color(0xFF34D399)
                        yourNet < -0.5 -> Color(0xFFFB7185)
                        else -> Color(0xFF94A3B8)
                    }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = D3Colors.DarkBgCard,
                        border = BorderStroke(1.dp, Color(0xFF262D40)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(selectedGroup.name, color = D3Colors.DarkTextPrimary, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                                    Text(
                                        "${selectedGroup.members.size} people",
                                        color = Color(0xFF94A3B8),
                                        fontSize = 12.sp
                                    )
                                }
                                Text(
                                    text = "₹${"%.0f".format(summary.totalSpend)}",
                                    color = Color(0xFF34D399),
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            // Members chips + Add Person button
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                selectedGroup.members.forEach { member ->
                                    Surface(
                                        shape = RoundedCornerShape(99.dp),
                                        color = Color(0xFF1E2436),
                                        border = BorderStroke(0.8.dp, Color(0xFF2F3852))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(Icons.Default.Person, contentDescription = null, tint = Color(0xFF94A3B8), modifier = Modifier.size(13.dp))
                                            Text(member, color = Color(0xFFE2E8F0), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(99.dp),
                                    color = D3Colors.SignalPrimary.copy(alpha = 0.2f),
                                    border = BorderStroke(1.dp, D3Colors.SignalBright),
                                    modifier = Modifier.clickable { showAddPersonDialog = true }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Default.PersonAdd, contentDescription = null, tint = Color(0xFFC7D2FE), modifier = Modifier.size(13.dp))
                                        Text("Add Person", color = Color(0xFFC7D2FE), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(netLabel, color = netColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { showShareDialog = true },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Share Link", fontSize = 11.sp)
                                    }
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                val updated = SplitBillsStore.deleteGroupSuspend(context, selectedGroup.id)
                                                groups = updated
                                                selectedGroupId = updated.firstOrNull()?.id
                                                Toast.makeText(context, "Deleted group", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Group", tint = Color(0xFFFB7185), modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // Suggested Minimal Settlements ("Who Owes Whom")
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = D3Colors.DarkBgCard,
                        border = BorderStroke(1.dp, D3Colors.DarkBorderStrong),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("WHO OWES WHOM", color = D3Colors.SignalBright, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                            if (summary.suggestedTransfers.isEmpty()) {
                                Text("✅ Everyone is settled up!", color = Color(0xFF34D399), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            } else {
                                summary.suggestedTransfers.forEach { t ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${t.from} → ${t.to}",
                                                color = D3Colors.DarkTextPrimary,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "₹${"%.0f".format(t.amount)}",
                                                color = Color(0xFFFBBF24),
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        Button(
                                            onClick = { settlingTransfer = t },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.height(32.dp)
                                        ) {
                                            Text("Settle", color = Color(0xFF052E16), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Shared Expenses List
                item {
                    Text(
                        text = "EXPENSES (${selectedGroup.expenses.size})",
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }

                if (selectedGroup.expenses.isEmpty()) {
                    item {
                        Text(
                            text = "Tap '+ Add Split' below to record your first shared expense.",
                            color = Color(0xFF64748B),
                            fontSize = 13.sp,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                } else {
                    items(selectedGroup.expenses.sortedByDescending { it.dateMillis }, key = { it.id }) { exp ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = D3Colors.DarkBgCard,
                            border = BorderStroke(1.dp, D3Colors.DarkBorderStrong),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(exp.title, color = D3Colors.DarkTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    val splitInfo = if (exp.customShares.isNotEmpty()) {
                                        "Custom split"
                                    } else {
                                        "Split among ${exp.splitAmong.size}"
                                    }
                                    Text(
                                        "Paid by ${exp.paidBy} • $splitInfo • ${DateTimeFormatters.formatDayMonth(exp.dateMillis)}",
                                        color = Color(0xFF94A3B8),
                                        fontSize = 11.sp
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        "₹${"%.0f".format(exp.amount)}",
                                        color = D3Colors.DarkTextPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    IconButton(
                                        onClick = {
                                            val updated = selectedGroup.copy(
                                                expenses = selectedGroup.expenses.filterNot { it.id == exp.id }
                                            )
                                            scope.launch { groups = SplitBillsStore.upsertGroupSuspend(context, updated) }
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Remove", tint = Color(0xFF64748B), modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Create Group Dialog
    if (showCreateGroupDialog) {
        CreateSplitGroupDialog(
            onDismiss = { showCreateGroupDialog = false },
            onCreate = { newGroup ->
                scope.launch { groups = SplitBillsStore.upsertGroupSuspend(context, newGroup) }
                selectedGroupId = newGroup.id
                showCreateGroupDialog = false
            }
        )
    }

    // Add Expense Dialog
    if (showAddExpenseDialog && selectedGroup != null) {
        AddSplitExpenseDialog(
            group = selectedGroup,
            onDismiss = { showAddExpenseDialog = false },
            onSave = { item ->
                val updated = selectedGroup.copy(expenses = selectedGroup.expenses + item)
                scope.launch { groups = SplitBillsStore.upsertGroupSuspend(context, updated) }
                showAddExpenseDialog = false
            }
        )
    }

    // Settle Transfer Dialog (with optional sync to LedgeKit main wallet)
    val activeTransfer = settlingTransfer
    if (activeTransfer != null && selectedGroup != null) {
        val transfer = activeTransfer
        SettleTransferDialog(
            groupName = selectedGroup.name,
            transfer = transfer,
            wallets = wallets,
            defaultWalletId = resolvedWalletId,
            onDismiss = { settlingTransfer = null },
            onConfirm = { syncToWallet, chosenWalletId ->
                val record = SplitSettlementRecord(
                    fromMember = transfer.from,
                    toMember = transfer.to,
                    amount = transfer.amount,
                    loggedToWallet = syncToWallet
                )
                val updated = selectedGroup.copy(settlements = selectedGroup.settlements + record)
                scope.launch { groups = SplitBillsStore.upsertGroupSuspend(context, updated) }
                if (syncToWallet) {
                    val isIncoming = transfer.to.equals("You", ignoreCase = true)
                    val tx = TransactionEntity(
                        title = if (isIncoming) "${transfer.from} settled (${selectedGroup.name})" else "Paid ${transfer.to} (${selectedGroup.name})",
                        amount = transfer.amount,
                        type = if (isIncoming) TxType.INCOME else TxType.EXPENSE,
                        categoryId = if (isIncoming) defaultIncomeCatId else defaultExpenseCatId,
                        walletId = chosenWalletId,
                        dateMillis = System.currentTimeMillis(),
                        note = "Split settlement: ${transfer.from} -> ${transfer.to}",
                        isPaid = true
                    )
                    onLogSettlementToLedger(tx)
                }
                settlingTransfer = null
                Toast.makeText(
                    context,
                    if (syncToWallet) "Settled & updated your wallet balance!" else "Marked as settled!",
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    // Shareable Link & Offline HTML Sheet
    if (showShareDialog && selectedGroup != null) {
        ShareSplitDialog(
            group = selectedGroup,
            onDismiss = { showShareDialog = false }
        )
    }

    // Add Person to Current Group Dialog
    if (showAddPersonDialog && selectedGroup != null) {
        AddPersonToGroupDialog(
            existingMembers = selectedGroup.members,
            onDismiss = { showAddPersonDialog = false },
            onAddPerson = { personName ->
                val updated = selectedGroup.copy(
                    members = (selectedGroup.members + personName).distinctBy { it.lowercase() }
                )
                scope.launch { groups = SplitBillsStore.upsertGroupSuspend(context, updated) }
                showAddPersonDialog = false
                Toast.makeText(context, "Added $personName to ${selectedGroup.name}", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // Import from Share Link Dialog
    if (showImportLinkDialog) {
        ImportSplitLinkDialog(
            onDismiss = { showImportLinkDialog = false },
            onImport = { imported ->
                scope.launch { groups = SplitBillsStore.upsertGroupSuspend(context, imported) }
                selectedGroupId = imported.id
                showImportLinkDialog = false
                Toast.makeText(context, "Imported '${imported.name}'!", Toast.LENGTH_SHORT).show()
            }
        )
    }
    if (showGuide) {
        FeatureWalkthroughDialog(
            screenTitle = "Split Bills & IOUs",
            screenPurpose = "Tracks shared trip, dinner, or roommate expenses, calculates the fewest transfers needed to settle up, lets friends view the split via a private link, and syncs settlements straight into your LedgeKit wallet.",
            steps = listOf(
                WalkthroughStep(
                    title = "+ New Group & UPI ID",
                    badge = "Setup",
                    whyItExists = "Organizes shared expenses by trip or occasion (e.g., Ooty Trip, Dinner) and optionally attaches your UPI ID so friends get a 1-tap Pay button.",
                    howToUse = "Tap '+ New Group', enter the group name, add each person one by one with the '+ Add' button, and optionally add your UPI ID. You can also tap '+ Add Person' anytime inside a group.",
                    icon = Icons.Default.Groups,
                    accent = Color(0xFF38BDF8)
                ),
                WalkthroughStep(
                    title = "+ Add Split",
                    badge = "Log",
                    whyItExists = "Records who paid for an item and who shared it (all members or a chosen subset).",
                    howToUse = "Tap '+ Add Split', enter the item & ₹ amount, pick who paid, then choose Equal (select/skip people), Exact ₹ (manual amounts), or Percent % to split it any way you like.",
                    icon = Icons.Default.Add,
                    accent = D3Colors.SignalPrimary
                ),
                WalkthroughStep(
                    title = "Who Owes Whom",
                    badge = "Auto Math",
                    whyItExists = "Simplifies all group expenses into the minimum number of transfers so nobody has to do manual math.",
                    howToUse = "Check the 'WHO OWES WHOM' card anytime to see exact transfer amounts between friends.",
                    icon = Icons.Default.SwapHoriz,
                    accent = Color(0xFFFBBF24)
                ),
                WalkthroughStep(
                    title = "Settle & Sync to Wallet",
                    badge = "Ledger Sync",
                    whyItExists = "Marks a debt as paid and optionally logs the incoming or outgoing amount straight into your main LedgeKit wallet balance.",
                    howToUse = "Tap 'Settle' next to any transfer, keep 'Sync to Main Wallet' ON, pick your wallet, and confirm.",
                    icon = Icons.Default.AccountBalanceWallet,
                    accent = Color(0xFF34D399)
                ),
                WalkthroughStep(
                    title = "Share Link & Offline HTML Card",
                    badge = "Share",
                    whyItExists = "Lets friends view the full split breakdown and UPI pay button in their browser with zero server or login required.",
                    howToUse = "Tap the Share icon or 'Share Link' button to send a WhatsApp summary + GitHub Pages link, or share an Offline HTML Card that opens directly in any browser.",
                    icon = Icons.Default.Share,
                    accent = Color(0xFF38BDF8)
                ),
                WalkthroughStep(
                    title = "Import Shared Link",
                    badge = "Import",
                    whyItExists = "Lets you import a split group that a friend shared with you.",
                    howToUse = "Tap the Download icon in the top bar and paste any LedgeKit split link.",
                    icon = Icons.Default.Download,
                    accent = D3Colors.SignalBright
                )
            ),
            onDismiss = {
                WalkthroughPrefs.markSeen(context, "split_bills")
                showGuide = false
            }
        )
    }
}

@Composable
private fun CreateSplitGroupDialog(
    onDismiss: () -> Unit,
    onCreate: (SplitGroup) -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var members by remember { mutableStateOf(listOf("You")) }
    var newPersonName by remember { mutableStateOf("") }
    var upiId by remember { mutableStateOf("") }

    fun addPersonNow() {
        val clean = newPersonName.trim()
        if (clean.isBlank()) return
        if (members.any { it.equals(clean, ignoreCase = true) }) {
            Toast.makeText(context, "$clean is already added", Toast.LENGTH_SHORT).show()
            return
        }
        members = members + clean
        newPersonName = ""
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = D3Colors.DarkBgCard,
        titleContentColor = D3Colors.DarkTextPrimary,
        textContentColor = D3Colors.DarkTextSecondary,
        title = { Text("Create Split Group", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Group / Trip Name (e.g., Ooty Trip)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("People in Group (${members.size})", color = Color(0xFF94A3B8), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)

                // Added people chips with remove button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    members.forEach { person ->
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = Color(0xFF1E2436),
                            border = BorderStroke(1.dp, D3Colors.DarkBorderStrong)
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(person, color = D3Colors.DarkTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                if (members.size > 1) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove $person",
                                        tint = Color(0xFF94A3B8),
                                        modifier = Modifier
                                            .size(15.dp)
                                            .clickable { members = members.filterNot { it == person } }
                                    )
                                }
                            }
                        }
                    }
                }

                // Add Person input + button (no comma-separated typing needed)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newPersonName,
                        onValueChange = { newPersonName = it },
                        label = { Text("Person name") },
                        placeholder = { Text("e.g., Dhileep") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { addPersonNow() },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = D3Colors.SignalPrimary)
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add", fontWeight = FontWeight.Bold)
                    }
                }

                OutlinedTextField(
                    value = upiId,
                    onValueChange = { upiId = it },
                    label = { Text("Your UPI ID (optional, for pay button)") },
                    placeholder = { Text("name@upi") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalMembers = if (newPersonName.trim().isNotBlank() && members.none { it.equals(newPersonName.trim(), ignoreCase = true) }) {
                        members + newPersonName.trim()
                    } else {
                        members
                    }
                    if (name.isBlank() || finalMembers.size < 2) {
                        Toast.makeText(context, "Enter a group name and add at least 2 people", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    onCreate(
                        SplitGroup(
                            name = name.trim(),
                            members = finalMembers,
                            upiId = upiId.trim()
                        )
                    )
                }
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AddPersonToGroupDialog(
    existingMembers: List<String>,
    onDismiss: () -> Unit,
    onAddPerson: (String) -> Unit
) {
    val context = LocalContext.current
    var personName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = D3Colors.DarkBgCard,
        titleContentColor = D3Colors.DarkTextPrimary,
        textContentColor = D3Colors.DarkTextSecondary,
        title = { Text("Add Person", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Add someone new to split expenses with in this group.", color = Color(0xFF94A3B8), fontSize = 12.sp)
                OutlinedTextField(
                    value = personName,
                    onValueChange = { personName = it },
                    label = { Text("Name") },
                    placeholder = { Text("e.g., Karthik") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clean = personName.trim()
                    when {
                        clean.isBlank() -> Toast.makeText(context, "Enter a person's name", Toast.LENGTH_SHORT).show()
                        existingMembers.any { it.equals(clean, ignoreCase = true) } ->
                            Toast.makeText(context, "$clean is already in this group", Toast.LENGTH_SHORT).show()
                        else -> onAddPerson(clean)
                    }
                }
            ) {
                Text("Add Person")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private enum class SplitMode(val label: String) {
    EQUAL("Equal"),
    EXACT("Exact ₹"),
    PERCENT("Percent %")
}

@Composable
private fun AddSplitExpenseDialog(
    group: SplitGroup,
    onDismiss: () -> Unit,
    onSave: (SplitExpenseItem) -> Unit
) {
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var selectedDateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var paidBy by remember { mutableStateOf(group.members.firstOrNull() ?: "You") }
    var splitMode by remember { mutableStateOf(SplitMode.EQUAL) }
    var selectedMembers by remember { mutableStateOf(group.members.toSet()) }
    var exactInputs by remember(group.members) {
        mutableStateOf(group.members.associateWith { "" })
    }
    var percentInputs by remember(group.members) {
        val equalPct = if (group.members.isNotEmpty()) 100.0 / group.members.size else 100.0
        mutableStateOf(group.members.associateWith { String.format(Locale.US, "%.1f", equalPct) })
    }

    val totalAmount = amountText.toDoubleOrNull() ?: 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = D3Colors.DarkBgCard,
        titleContentColor = D3Colors.DarkTextPrimary,
        textContentColor = D3Colors.DarkTextSecondary,
        title = { Text("Add Shared Expense", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("What was it for? (e.g., Hotel, Fuel, Dinner)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Total Amount (₹)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )

                // Calendar Date Picker row
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF1A1F2E),
                    border = BorderStroke(1.dp, Color(0xFF2B344D)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val cal = Calendar.getInstance().apply { timeInMillis = selectedDateMillis }
                            DatePickerDialog(
                                context,
                                { _, y, m, d ->
                                    val picked = Calendar.getInstance().apply {
                                        set(y, m, d, 12, 0, 0)
                                        set(Calendar.MILLISECOND, 0)
                                    }
                                    selectedDateMillis = picked.timeInMillis
                                },
                                cal.get(Calendar.YEAR),
                                cal.get(Calendar.MONTH),
                                cal.get(Calendar.DAY_OF_MONTH)
                            ).show()
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = null,
                                tint = D3Colors.SignalBright,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = DateTimeFormatters.formatDayMonthYear(selectedDateMillis),
                                color = D3Colors.DarkTextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "Change Date",
                            color = D3Colors.SignalBright,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Text("Paid By", color = Color(0xFF94A3B8), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    group.members.forEach { m ->
                        val sel = paidBy == m
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = if (sel) D3Colors.SignalPrimary else Color(0xFF1E2433),
                            modifier = Modifier.clickable { paidBy = m }
                        ) {
                            Text(
                                text = m,
                                color = if (sel) Color.White else Color(0xFFCBD5E1),
                                fontSize = 12.sp,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                // Split Method Tabs: Equal | Exact ₹ | Percent %
                Text("How to Split", color = Color(0xFF94A3B8), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SplitMode.entries.forEach { mode ->
                        val sel = splitMode == mode
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (sel) Color(0xFF10B981) else Color(0xFF1E2433),
                            border = BorderStroke(1.dp, if (sel) Color(0xFF34D399) else Color(0xFF2B344D)),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { splitMode = mode }
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.label,
                                    color = if (sel) Color(0xFF052E16) else Color(0xFFCBD5E1),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                when (splitMode) {
                    SplitMode.EQUAL -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (totalAmount > 0.0 && selectedMembers.isNotEmpty()) {
                                    "₹${String.format(Locale.US, "%.2f", totalAmount / selectedMembers.size)} / person"
                                } else {
                                    "Select people to include"
                                },
                                color = Color(0xFF34D399),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (selectedMembers.size == group.members.size) "All selected" else "Select All",
                                color = D3Colors.SignalBright,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable { selectedMembers = group.members.toSet() }
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            group.members.forEach { m ->
                                val sel = m in selectedMembers
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (sel) Color(0xFF10B981).copy(alpha = 0.14f) else Color(0xFF1A1F2E),
                                    border = BorderStroke(1.dp, if (sel) Color(0xFF10B981) else Color(0xFF262D40)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedMembers = if (sel && selectedMembers.size > 1) {
                                                selectedMembers - m
                                            } else {
                                                selectedMembers + m
                                            }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (sel) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                                contentDescription = null,
                                                tint = if (sel) Color(0xFF34D399) else Color(0xFF64748B),
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(m, color = D3Colors.DarkTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                        }
                                        val share = if (sel && totalAmount > 0.0 && selectedMembers.isNotEmpty()) {
                                            totalAmount / selectedMembers.size
                                        } else 0.0
                                        Text(
                                            text = if (sel) "₹${String.format(Locale.US, "%.0f", share)}" else "Skipped",
                                            color = if (sel) Color(0xFF34D399) else Color(0xFF64748B),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    SplitMode.EXACT -> {
                        val assigned = group.members.sumOf { (exactInputs[it]?.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0) }
                        val remaining = totalAmount - assigned
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Assigned ₹${String.format(Locale.US, "%.0f", assigned)} / ₹${String.format(Locale.US, "%.0f", totalAmount)}",
                                color = if (abs(remaining) <= 0.5 && totalAmount > 0.0) Color(0xFF34D399) else Color(0xFFFBBF24),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (abs(remaining) <= 0.5) "✓ Balanced" else "Left: ₹${String.format(Locale.US, "%.0f", remaining)}",
                                color = if (abs(remaining) <= 0.5) Color(0xFF34D399) else Color(0xFFFB7185),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            group.members.forEach { m ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(m, color = D3Colors.DarkTextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                    OutlinedTextField(
                                        value = exactInputs[m] ?: "",
                                        onValueChange = { v ->
                                            exactInputs = exactInputs + (m to v.filter { ch -> ch.isDigit() || ch == '.' })
                                        },
                                        placeholder = { Text("0") },
                                        prefix = { Text("₹") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.width(120.dp)
                                    )
                                }
                            }
                        }
                    }

                    SplitMode.PERCENT -> {
                        val totalPct = group.members.sumOf { (percentInputs[it]?.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0) }
                        val remPct = 100.0 - totalPct
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Total: ${String.format(Locale.US, "%.1f", totalPct)}%",
                                color = if (abs(remPct) <= 0.5) Color(0xFF34D399) else Color(0xFFFBBF24),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (abs(remPct) <= 0.5) "✓ 100% matched" else "${String.format(Locale.US, "%.1f", remPct)}% left",
                                color = if (abs(remPct) <= 0.5) Color(0xFF34D399) else Color(0xFFFB7185),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            group.members.forEach { m ->
                                val pct = (percentInputs[m]?.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                                val rupeePreview = totalAmount * pct / 100.0
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(m, color = D3Colors.DarkTextPrimary, fontSize = 13.sp)
                                        if (totalAmount > 0.0) {
                                            Text(
                                                text = "₹${String.format(Locale.US, "%.0f", rupeePreview)}",
                                                color = Color(0xFF94A3B8),
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                    OutlinedTextField(
                                        value = percentInputs[m] ?: "",
                                        onValueChange = { v ->
                                            percentInputs = percentInputs + (m to v.filter { ch -> ch.isDigit() || ch == '.' })
                                        },
                                        placeholder = { Text("0") },
                                        suffix = { Text("%") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.width(110.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (title.isBlank() || amt <= 0.0) {
                        Toast.makeText(context, "Enter description and valid amount", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    when (splitMode) {
                        SplitMode.EQUAL -> {
                            if (selectedMembers.isEmpty()) {
                                Toast.makeText(context, "Select at least 1 person", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            onSave(
                                SplitExpenseItem(
                                    title = title.trim(),
                                    amount = amt,
                                    paidBy = paidBy,
                                    dateMillis = selectedDateMillis,
                                    splitAmong = selectedMembers.toList()
                                )
                            )
                        }
                        SplitMode.EXACT -> {
                            val shares = group.members.associateWith {
                                (exactInputs[it]?.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                            }.filterValues { it > 0.0 }
                            val sum = shares.values.sum()
                            if (shares.isEmpty() || abs(sum - amt) > 1.0) {
                                Toast.makeText(
                                    context,
                                    "Exact amounts (₹${String.format(Locale.US, "%.0f", sum)}) must match total (₹${String.format(Locale.US, "%.0f", amt)})",
                                    Toast.LENGTH_SHORT
                                ).show()
                                return@Button
                            }
                            onSave(
                                SplitExpenseItem(
                                    title = title.trim(),
                                    amount = amt,
                                    paidBy = paidBy,
                                    dateMillis = selectedDateMillis,
                                    splitAmong = shares.keys.toList(),
                                    customShares = shares
                                )
                            )
                        }
                        SplitMode.PERCENT -> {
                            val pcts = group.members.associateWith {
                                (percentInputs[it]?.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                            }.filterValues { it > 0.0 }
                            val pctSum = pcts.values.sum()
                            if (pcts.isEmpty() || abs(pctSum - 100.0) > 0.5) {
                                Toast.makeText(
                                    context,
                                    "Percentages (${String.format(Locale.US, "%.1f", pctSum)}%) must add up to 100%",
                                    Toast.LENGTH_SHORT
                                ).show()
                                return@Button
                            }
                            val shares = pcts.mapValues { (_, p) -> amt * (p / 100.0) }
                            onSave(
                                SplitExpenseItem(
                                    title = title.trim(),
                                    amount = amt,
                                    paidBy = paidBy,
                                    dateMillis = selectedDateMillis,
                                    splitAmong = shares.keys.toList(),
                                    customShares = shares
                                )
                            )
                        }
                    }
                }
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun SettleTransferDialog(
    groupName: String,
    transfer: SuggestedTransfer,
    wallets: List<WalletEntity>,
    defaultWalletId: Long,
    onDismiss: () -> Unit,
    onConfirm: (syncToWallet: Boolean, walletId: Long) -> Unit
) {
    val involvesYou = transfer.from.equals("You", ignoreCase = true) || transfer.to.equals("You", ignoreCase = true)
    var syncToWallet by remember { mutableStateOf(involvesYou) }
    var chosenWalletId by remember { mutableLongStateOf(defaultWalletId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = D3Colors.DarkBgCard,
        titleContentColor = D3Colors.DarkTextPrimary,
        textContentColor = D3Colors.DarkTextSecondary,
        title = { Text("Settle ₹${"%.0f".format(transfer.amount)}", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("${transfer.from} pays ${transfer.to} for $groupName.", color = Color(0xFFCBD5E1), fontSize = 13.sp)
                if (involvesYou) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Sync to Main Wallet", color = D3Colors.DarkTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (transfer.to.equals("You", ignoreCase = true)) "Logs ₹${"%.0f".format(transfer.amount)} as Income" else "Logs ₹${"%.0f".format(transfer.amount)} as Expense",
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp
                            )
                        }
                        Switch(checked = syncToWallet, onCheckedChange = { syncToWallet = it })
                    }
                    if (syncToWallet && wallets.isNotEmpty()) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            wallets.forEach { w ->
                                val sel = chosenWalletId == w.id
                                Surface(
                                    shape = RoundedCornerShape(99.dp),
                                    color = if (sel) Color(0xFF10B981) else Color(0xFF1E2433),
                                    modifier = Modifier.clickable { chosenWalletId = w.id }
                                ) {
                                    Text(
                                        text = w.name,
                                        color = if (sel) Color(0xFF052E16) else Color(0xFFCBD5E1),
                                        fontSize = 11.sp,
                                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(syncToWallet && involvesYou, chosenWalletId) }) {
                Text("Confirm Settlement")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ShareSplitDialog(
    group: SplitGroup,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val shareScope = rememberCoroutineScope()
    var viewerBaseUrl by remember { mutableStateOf(SplitBillsStore.getViewerBaseUrl(context)) }
    val webShareUrl = remember(group, viewerBaseUrl) {
        SplitBillsStore.buildWebShareUrl(group, viewerBaseUrl)
    }
    val whatsAppText = remember(group, webShareUrl) {
        SplitBillsStore.buildWhatsAppShareText(group, webShareUrl)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = D3Colors.DarkBgCard,
        titleContentColor = D3Colors.DarkTextPrimary,
        textContentColor = D3Colors.DarkTextSecondary,
        title = { Text("Share '${group.name}'", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Friends can view this split privately in any browser (zero server — all data is compressed inside the link) or open the offline HTML summary card.",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp
                )

                OutlinedTextField(
                    value = viewerBaseUrl,
                    onValueChange = {
                        viewerBaseUrl = it
                        SplitBillsStore.setViewerBaseUrl(context, it)
                    },
                    label = { Text("Web Viewer URL (GitHub Pages split.html)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "${group.name} — Split Bill Summary")
                            putExtra(Intent.EXTRA_TEXT, whatsAppText)
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Share Split Summary & Link"))
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = Color(0xFF052E16), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share WhatsApp Summary + Link", color = Color(0xFF052E16), fontWeight = FontWeight.ExtraBold)
                }

                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("LedgeKit Split Link", webShareUrl))
                        Toast.makeText(context, "Shareable link copied!", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copy Web Link Only")
                }

                OutlinedButton(
                    onClick = {
                        shareScope.launch {
                            runCatching {
                                val htmlFile = withContext(Dispatchers.IO) {
                                    val dir = File(context.cacheDir, "split_shares").apply { mkdirs() }
                                    val safeName = group.name.replace(Regex("[^A-Za-z0-9_-]"), "_").take(30).ifBlank { "split" }
                                    val f = File(dir, "${safeName}_summary.html")
                                    f.writeText(SplitBillsStore.buildStandaloneHtmlReport(group))
                                    f
                                }
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", htmlFile)
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/html"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    putExtra(Intent.EXTRA_SUBJECT, "${group.name} — Split Summary")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share Offline HTML Card"))
                            }.onFailure { err ->
                                Toast.makeText(context, "Export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share Offline HTML Card (No Hosting Needed)")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
private fun ImportSplitLinkDialog(
    onDismiss: () -> Unit,
    onImport: (SplitGroup) -> Unit
) {
    val context = LocalContext.current
    var linkText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = D3Colors.DarkBgCard,
        titleContentColor = D3Colors.DarkTextPrimary,
        textContentColor = D3Colors.DarkTextSecondary,
        title = { Text("Import Split Link", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Paste a shared LedgeKit split link (https://.../split.html#... or ledgekit://split?d=...) to import the group.",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = linkText,
                    onValueChange = { linkText = it },
                    label = { Text("Paste link here") },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val decoded = SplitBillsStore.decodeSharePayload(linkText)
                    if (decoded == null) {
                        Toast.makeText(context, "Invalid split link", Toast.LENGTH_SHORT).show()
                    } else {
                        onImport(decoded)
                    }
                }
            ) {
                Text("Import")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
