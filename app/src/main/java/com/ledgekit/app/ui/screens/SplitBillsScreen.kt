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
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.data.SplitBillsStore
import com.ledgekit.app.data.SplitExpenseItem
import com.ledgekit.app.data.SplitGroup
import com.ledgekit.app.data.SplitLiveSyncClient
import com.ledgekit.app.data.SplitPendingClaim
import com.ledgekit.app.data.SplitSettlementRecord
import com.ledgekit.app.data.SuggestedTransfer
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.components.FeatureWalkthroughDialog
import androidx.compose.animation.animateContentSize
import com.ledgekit.app.ui.components.TactileCircularProgressRing
import com.ledgekit.app.ui.components.TactileSegmentedDotRow
import com.ledgekit.app.ui.theme.D3SpringPreset
import com.ledgekit.app.ui.theme.D3Springs
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitContrastColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import com.ledgekit.app.ui.components.WalkthroughPrefs
import com.ledgekit.app.ui.components.WalkthroughStep
import com.ledgekit.app.data.DateTimeFormatters
import kotlin.math.abs
import com.ledgekit.app.ui.components.ledgeKitOutlinedButtonColors
import com.ledgekit.app.ui.components.ledgeKitPrimaryButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape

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
    var showGuide by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        showGuide = !WalkthroughPrefs.hasSeenSuspend(context, "split_bills")
        val loaded = SplitBillsStore.loadGroupsSuspend(context)
        groups = loaded
        if (selectedGroupId == null) {
            selectedGroupId = loaded.firstOrNull()?.id
        }
    }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var showAddExpenseDialog by remember { mutableStateOf(false) }
    var editingExpense by remember { mutableStateOf<SplitExpenseItem?>(null) }
    var showAddPersonDialog by remember { mutableStateOf(false) }
    var showShareDialog by remember { mutableStateOf(false) }
    var settlingTransfer by remember { mutableStateOf<SuggestedTransfer?>(null) }
    var resolvingClaimId by remember { mutableStateOf<String?>(null) }
    var pendingClaims by remember { mutableStateOf<List<SplitPendingClaim>>(emptyList()) }
    var showImportLinkDialog by remember { mutableStateOf(false) }

    val selectedGroup = remember(groups, selectedGroupId) {
        groups.firstOrNull { it.id == selectedGroupId } ?: groups.firstOrNull()
    }
    val summary = remember(selectedGroup) {
        selectedGroup?.let { SplitBillsStore.computeSummary(it) }
    }
    val groupInsights = remember(selectedGroup, summary) {
        if (selectedGroup != null && summary != null) {
            SplitBillsStore.computeInsights(selectedGroup, summary)
        } else {
            null
        }
    }
    LaunchedEffect(selectedGroup?.id) {
        val gId = selectedGroup?.id
        pendingClaims = if (gId != null) {
            SplitLiveSyncClient.fetchPendingClaimsSuspend(context, gId)
        } else {
            emptyList()
        }
    }

    val defaultExpenseCatId = remember(categories) {
        categories.firstOrNull { !it.isIncome }?.id ?: 1L
    }
    val defaultIncomeCatId = remember(categories) {
        categories.firstOrNull { it.isIncome }?.id ?: defaultExpenseCatId
    }
    val resolvedWalletId = defaultWalletId ?: wallets.firstOrNull()?.id ?: 1L
    val activeCurrencySymbol = remember(wallets, resolvedWalletId) {
        wallets.firstOrNull { it.id == resolvedWalletId }?.currencySymbol?.ifBlank { null }
            ?: wallets.firstOrNull()?.currencySymbol?.ifBlank { null }
            ?: "₹"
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
                            imageVector = Icons.Default.Groups,
                            contentDescription = null,
                            tint = TactileVelocityTokens.royalBlueCta,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = stringResource(R.string.screen_split_bills),
                            color = LedgeKitDesign.colors.textPrimary,
                            fontSize = LedgeKitTextStyles.Title2.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = LedgeKitDesign.colors.textPrimary)
                    }
                },
                actions = {
                    IconButton(onClick = { showGuide = true }) {
                        Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = "Guide", tint = D3Colors.SignalBright)
                    }
                    IconButton(onClick = { showImportLinkDialog = true }) {
                        Icon(Icons.Default.Download, contentDescription = "Import Link", tint = LedgeKitDesign.colors.textSecondary)
                    }
                    if (selectedGroup != null) {
                        IconButton(onClick = { showShareDialog = true }) {
                            Icon(Icons.Default.Share, contentDescription = "Share Split Link", tint = TactileVelocityTokens.royalBlueCta)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = LedgeKitDesign.colors.surfacePrimary)
            )
        },
        floatingActionButton = {
            if (selectedGroup != null) {
                ExtendedFloatingActionButton(
                    onClick = { showAddExpenseDialog = true },
                    containerColor = TactileVelocityTokens.royalBlueCta,
                    contentColor = LedgeKitContrastColors.OnBrightSky
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Add Split", fontWeight = FontWeight.SemiBold)
                }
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
                        color = LedgeKitDesign.colors.surfaceSecondary,
                        border = BorderStroke(1.dp, TactileVelocityTokens.royalBlueCta),
                        modifier = Modifier.clickable { showCreateGroupDialog = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = TactileVelocityTokens.royalBlueCta, modifier = Modifier.size(15.dp))
                            Text("New Group", color = TactileVelocityTokens.royalBlueCta, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    groups.forEach { g ->
                        val sel = g.id == selectedGroup?.id
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (sel) TactileVelocityTokens.royalBlueCta else cs.surfacePrimary,
                            border = BorderStroke(1.dp, if (sel) TactileVelocityTokens.royalBlueCta else cs.borderPrimary),
                            modifier = Modifier.clickable { selectedGroupId = g.id }
                        ) {
                            Text(
                                text = g.name,
                                color = if (sel) CoreColors.Grayscale00 else cs.textSecondary,
                                fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            if (selectedGroup == null || summary == null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = LedgeKitDesign.colors.surfacePrimary,
                        border = BorderStroke(1.dp, LedgeKitDesign.colors.borderPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.Groups, contentDescription = null, tint = CoreColors.Primary400, modifier = Modifier.size(40.dp))
                            Text("Split Trips, Dinners & Shared Bills", color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Body3.fontSize, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Create a group, add who paid what, share a live link with friends, and settle balances directly into your LedgeKit wallet.",
                                color = LedgeKitDesign.colors.textSecondary,
                                fontSize = LedgeKitTextStyles.Body6.fontSize
                            )
                            Button(onClick = { showCreateGroupDialog = true }, colors = ledgeKitPrimaryButtonColors(), shape = LedgeKitButtonShape) {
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
                        yourNet > 0.005 -> "Friends owe you ${formatINR(yourNet, activeCurrencySymbol)}"
                        yourNet < -0.005 -> "You owe ${formatINR(abs(yourNet), activeCurrencySymbol)}"
                        else -> "You are all settled!"
                    }
                    val netColor = when {
                        yourNet > 0.5 -> LedgeKitDesign.colors.textSuccess
                        yourNet < -0.5 -> LedgeKitDesign.colors.textError
                        else -> LedgeKitDesign.colors.textSecondary
                    }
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
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val settledRatio = if (summary.totalSpend > 0.0) {
                                (1.0 - (abs(yourNet) / summary.totalSpend).coerceIn(0.0, 1.0)).toFloat()
                            } else 1f
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateContentSize(D3Springs.spec(D3SpringPreset.SETTLE)),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(selectedGroup.name, color = heroInk, fontSize = LedgeKitTextStyles.Title1.fontSize, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${formatINR(summary.totalSpend, activeCurrencySymbol)} total • $netLabel",
                                        color = heroMuted,
                                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(top = 2.dp)
                                    ) {
                                        TactileSegmentedDotRow(
                                            filledCount = selectedGroup.members.size,
                                            totalCount = selectedGroup.members.size.coerceAtLeast(2),
                                            filledColor = CoreColors.Grayscale00,
                                            emptyBorderColor = heroMuted.copy(alpha = 0.45f),
                                            dotSize = 8.dp
                                        )
                                        Text(
                                            "${selectedGroup.members.size} members",
                                            color = heroMuted,
                                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                                TactileCircularProgressRing(
                                    progress = settledRatio,
                                    size = 58.dp,
                                    strokeWidth = 5.5.dp,
                                    activeColor = if (abs(yourNet) <= 0.5) CoreColors.Green500 else TactileVelocityTokens.royalBlueCta,
                                    trackColor = TactileVelocityTokens.limeMeterTrack(),
                                    labelColor = heroInk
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
                                        color = TactileVelocityTokens.skyInnerCardBg(),
                                        border = BorderStroke(0.8.dp, CoreColors.Grayscale00.copy(alpha = 0.35f))
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(Icons.Default.Person, contentDescription = null, tint = TactileVelocityTokens.softIceBlueInk(), modifier = Modifier.size(13.dp))
                                            Text(member, color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(99.dp),
                                    color = TactileVelocityTokens.royalFrostedPillBg(),
                                    border = BorderStroke(1.dp, TactileVelocityTokens.royalFrostedPillBorder()),
                                    modifier = Modifier.clickable { showAddPersonDialog = true }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Default.PersonAdd, contentDescription = null, tint = TactileVelocityTokens.softIceBlueInk(), modifier = Modifier.size(13.dp))
                                        Text("Add Person", color = TactileVelocityTokens.softIceBlueInk(), fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(netLabel, color = if (abs(yourNet) <= 0.5) LedgeKitDesign.colors.textSuccess else heroInk, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = TactileVelocityTokens.royalFrostedPillBg(),
                                        border = BorderStroke(1.dp, TactileVelocityTokens.royalFrostedPillBorder()),
                                        modifier = Modifier.clickable { showShareDialog = true }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(Icons.Default.Link, contentDescription = null, tint = TactileVelocityTokens.softIceBlueInk(), modifier = Modifier.size(14.dp))
                                            Text("Share Link", color = TactileVelocityTokens.softIceBlueInk(), fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = FontWeight.SemiBold)
                                        }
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
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Group", tint = LedgeKitDesign.colors.textError, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // Pending Web Settlement Claims (Option 1: Friend marks paid -> You confirm)
                if (pendingClaims.isNotEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = LedgeKitDesign.colors.surfaceWarningSubtle,
                            border = BorderStroke(1.dp, LedgeKitDesign.colors.borderWarning),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    "PENDING WEB CONFIRMATIONS (${pendingClaims.size})",
                                    color = LedgeKitDesign.colors.textWarning,
                                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                                pendingClaims.forEach { claim ->
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    "${claim.fromMember} marked paid to ${claim.toMember}",
                                                    color = LedgeKitDesign.colors.textPrimary,
                                                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                if (claim.note.isNotBlank()) {
                                                    Text(
                                                        claim.note,
                                                        color = LedgeKitDesign.colors.textSecondary,
                                                        fontSize = LedgeKitTextStyles.Micro.fontSize
                                                    )
                                                }
                                            }
                                            Text(
                                                formatINR(claim.amount, activeCurrencySymbol),
                                                color = LedgeKitDesign.colors.textWarning,
                                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Button(
                                                onClick = {
                                                    resolvingClaimId = claim.id
                                                    settlingTransfer = SuggestedTransfer(
                                                        from = claim.fromMember,
                                                        to = claim.toMember,
                                                        amount = claim.amount
                                                    )
                                                },
                                                modifier = Modifier.weight(1f),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = CoreColors.Green700
                                                ),
                                                contentPadding = PaddingValues(vertical = 6.dp),
                                                shape = LedgeKitButtonShape
                                            ) {
                                                Text("Confirm", fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    scope.launch {
                                                        val ok = SplitLiveSyncClient.deleteClaimSuspend(
                                                            context,
                                                            selectedGroup.id,
                                                            claim.id
                                                        )
                                                        if (ok) {
                                                            pendingClaims = pendingClaims.filterNot { it.id == claim.id }
                                                            Toast.makeText(context, "Dismissed claim", Toast.LENGTH_SHORT).show()
                                                        } else {
                                                            Toast.makeText(context, "Could not dismiss claim", Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                                },
                                                modifier = Modifier.weight(1f),
                                                contentPadding = PaddingValues(vertical = 6.dp),
                                                colors = ledgeKitOutlinedButtonColors(),
                                                shape = LedgeKitButtonShape
                                            ) {
                                                Text("Dismiss", color = LedgeKitDesign.colors.textSecondary, fontSize = LedgeKitTextStyles.Caption5.fontSize)
                                            }
                                        }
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
                        color = LedgeKitDesign.colors.surfacePrimary,
                        border = BorderStroke(1.dp, LedgeKitDesign.colors.borderPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("WHO OWES WHOM", color = D3Colors.SignalBright, fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = FontWeight.SemiBold)
                            if (summary.suggestedTransfers.isEmpty()) {
                                Text("✅ Everyone is settled up!", color = LedgeKitDesign.colors.textSuccess, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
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
                                                color = LedgeKitDesign.colors.textPrimary,
                                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = formatINR(t.amount, activeCurrencySymbol),
                                                color = LedgeKitDesign.colors.textWarning,
                                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        Button(
                                            onClick = { settlingTransfer = t },
                                            colors = ButtonDefaults.buttonColors(containerColor = CoreColors.Green500),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.height(32.dp)
                                        ) {
                                            Text("Settle", color = LedgeKitContrastColors.OnBrightGreen, fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Group Insights Section
                if (groupInsights != null && groupInsights.expenseCount > 0) {
                    item(key = "insights_${selectedGroup.id}") {
                        SplitGroupInsightsCard(
                            groupId = selectedGroup.id,
                            insights = groupInsights,
                            currencySymbol = activeCurrencySymbol,
                            onEditExpense = { exp -> editingExpense = exp }
                        )
                    }
                }

                // Shared Expenses List
                item {
                    Text(
                        text = "EXPENSES (${selectedGroup.expenses.size})",
                        color = LedgeKitDesign.colors.textSecondary,
                        fontSize = LedgeKitTextStyles.Micro.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }

                if (selectedGroup.expenses.isEmpty()) {
                    item {
                        Text(
                            text = "Tap '+ Add Split' below to record your first shared expense.",
                            color = LedgeKitDesign.colors.textSecondary,
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                } else {
                    items(selectedGroup.expenses.sortedByDescending { it.dateMillis }, key = { it.id }) { exp ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = LedgeKitDesign.colors.surfacePrimary,
                            border = BorderStroke(1.dp, LedgeKitDesign.colors.borderPrimary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { editingExpense = exp }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(exp.title, color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                                    val splitInfo = if (exp.customShares.isNotEmpty()) {
                                        "Custom split"
                                    } else {
                                        "Split among ${exp.splitAmong.size}"
                                    }
                                    Text(
                                        "Paid by ${exp.paidBy} • $splitInfo • ${DateTimeFormatters.formatDayMonth(exp.dateMillis)}",
                                        color = LedgeKitDesign.colors.textSecondary,
                                        fontSize = LedgeKitTextStyles.Micro.fontSize
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        formatINR(exp.amount, activeCurrencySymbol),
                                        color = LedgeKitDesign.colors.textPrimary,
                                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    IconButton(
                                        onClick = { editingExpense = exp },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit", tint = LedgeKitDesign.colors.textSecondary, modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(
                                        onClick = {
                                            val updated = selectedGroup.copy(
                                                expenses = selectedGroup.expenses.filterNot { it.id == exp.id }
                                            )
                                            scope.launch { groups = SplitBillsStore.upsertGroupSuspend(context, updated) }
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Remove", tint = LedgeKitDesign.colors.textSecondary, modifier = Modifier.size(16.dp))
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
            currencySymbol = activeCurrencySymbol,
            onDismiss = { showAddExpenseDialog = false },
            onSave = { item ->
                val updated = selectedGroup.copy(expenses = selectedGroup.expenses + item)
                scope.launch { groups = SplitBillsStore.upsertGroupSuspend(context, updated) }
                showAddExpenseDialog = false
            }
        )
    }

    // Edit Expense Dialog
    val activeEditExpense = editingExpense
    if (activeEditExpense != null && selectedGroup != null) {
        AddSplitExpenseDialog(
            group = selectedGroup,
            currencySymbol = activeCurrencySymbol,
            editingExpense = activeEditExpense,
            onDismiss = { editingExpense = null },
            onSave = { updatedItem ->
                val updated = selectedGroup.copy(
                    expenses = selectedGroup.expenses.map {
                        if (it.id == updatedItem.id) updatedItem else it
                    }
                )
                scope.launch { groups = SplitBillsStore.upsertGroupSuspend(context, updated) }
                editingExpense = null
                Toast.makeText(context, "Updated expense", Toast.LENGTH_SHORT).show()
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
            currencySymbol = activeCurrencySymbol,
            wallets = wallets,
            defaultWalletId = resolvedWalletId,
            onDismiss = { settlingTransfer = null; resolvingClaimId = null },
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
                val claimIdToClear = resolvingClaimId
                if (claimIdToClear != null) {
                    val gId = selectedGroup.id
                    scope.launch {
                        SplitLiveSyncClient.deleteClaimSuspend(context, gId, claimIdToClear)
                        pendingClaims = pendingClaims.filterNot { it.id == claimIdToClear }
                    }
                    resolvingClaimId = null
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
            currencySymbol = activeCurrencySymbol,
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
                    accent = CoreColors.Primary400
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
                    accent = CoreColors.Yellow300
                ),
                WalkthroughStep(
                    title = "Settle & Sync to Wallet",
                    badge = "Ledger Sync",
                    whyItExists = "Marks a debt as paid and optionally logs the incoming or outgoing amount straight into your main LedgeKit wallet balance.",
                    howToUse = "Tap 'Settle' next to any transfer, keep 'Sync to Main Wallet' ON, pick your wallet, and confirm.",
                    icon = Icons.Default.AccountBalanceWallet,
                    accent = CoreColors.Green400
                ),
                WalkthroughStep(
                    title = "Share Link & Offline HTML Card",
                    badge = "Share",
                    whyItExists = "Lets friends view the full split breakdown and UPI pay button in their browser with zero server or login required.",
                    howToUse = "Tap the Share icon or 'Share Link' button to send a WhatsApp summary + GitHub Pages link, or share an Offline HTML Card that opens directly in any browser.",
                    icon = Icons.Default.Share,
                    accent = CoreColors.Primary400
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
                scope.launch { WalkthroughPrefs.markSeenSuspend(context, "split_bills") }
                showGuide = false
            }
        )
    }
}
