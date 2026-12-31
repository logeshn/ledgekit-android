package com.ledgekit.app.ui.screens

import android.app.Activity
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.GmailBillAuditEngine
import com.ledgekit.app.data.GmailBillMonitorConfig
import com.ledgekit.app.data.GmailBillMonitorStore
import com.ledgekit.app.data.GmailBillNotificationManager
import com.ledgekit.app.data.GoogleDriveAuthManager
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.PdfUnlockRule
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.WatchedBillItem
import com.ledgekit.app.data.WatchedBillKind
import com.ledgekit.app.data.WatchedBillStatus
import com.ledgekit.app.ui.components.LedgeKitButtonShape
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.components.ledgeKitSwitchColors
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import androidx.compose.material3.MaterialTheme
import kotlinx.coroutines.launch

private enum class BillMonitorTab(val label: String) {
    SETTINGS("Settings"),
    BILL_WATCH("Bill Watch"),
    CARD_AUDIT("Card Audit")
}

private enum class BillWatchFilter(val label: String) {
    ALL("All"),
    UTILITY("Utilities & EB"),
    CREDIT_CARD("Credit Cards")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GmailBillMonitorSheet(
    ctx: Context,
    transactions: List<TransactionEntity>,
    onRequestNotifPermission: () -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableStateOf(BillMonitorTab.SETTINGS) }
    var config by remember { mutableStateOf(GmailBillMonitorStore.loadConfig(ctx)) }
    var pdfRules by remember { mutableStateOf(GmailBillMonitorStore.loadPdfRules(ctx)) }
    var watchedBills by remember { mutableStateOf(GmailBillMonitorStore.loadWatchedBills(ctx)) }
    var billFilter by remember { mutableStateOf(BillWatchFilter.ALL) }
    var selectedAuditCardId by remember { mutableStateOf<String?>(null) }
    var isScanning by remember { mutableStateOf(false) }
    var showAddRuleDialog by remember { mutableStateOf(false) }

    fun executeScanWithToken(token: String) {
        scope.launch {
            isScanning = true
            runCatching {
                val summary = GmailBillAuditEngine.runMonitorScan(ctx, token, transactions)
                watchedBills = summary.allBills
                config = GmailBillMonitorStore.loadConfig(ctx)
                GmailBillNotificationManager.notifyNewAndEscalatedBills(ctx, summary.allBills, config)
                val msg = if (summary.detectedCount > 0) {
                    "Found ${summary.detectedCount} bill(s) (${summary.flaggedCardCount} card audit flag(s))"
                } else {
                    "Checked Gmail: no new utility bills or card statements"
                }
                Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                if (summary.detectedCount > 0) activeTab = BillMonitorTab.BILL_WATCH
            }.onFailure { err ->
                Toast.makeText(ctx, "Gmail check failed: ${err.message}", Toast.LENGTH_LONG).show()
            }
            isScanning = false
        }
    }

    val gmailAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            runCatching {
                val authResult = GoogleDriveAuthManager.getAuthorizationClient(ctx)
                    .getAuthorizationResultFromIntent(result.data)
                val token = authResult.accessToken
                if (!token.isNullOrBlank()) {
                    executeScanWithToken(token)
                } else {
                    Toast.makeText(ctx, "Could not obtain Gmail token.", Toast.LENGTH_SHORT).show()
                }
            }.onFailure {
                Toast.makeText(ctx, "Gmail authorization failed.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun triggerManualGmailCheck() {
        val req = GoogleDriveAuthManager.buildGmailAuthorizationRequest()
        GoogleDriveAuthManager.getAuthorizationClient(ctx)
            .authorize(req)
            .addOnSuccessListener { authResult ->
                if (authResult.hasResolution()) {
                    val pi = authResult.pendingIntent
                    if (pi != null) {
                        gmailAuthLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                    }
                } else if (!authResult.accessToken.isNullOrBlank()) {
                    executeScanWithToken(authResult.accessToken!!)
                }
            }
            .addOnFailureListener {
                Toast.makeText(ctx, "Sign in with Google to monitor Gmail.", Toast.LENGTH_SHORT).show()
            }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = LedgeKitDesign.colors.background,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = LedgeKitDesign.colors.borderTertiary) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            BillMonitorHeader(
                lastCheckedMillis = config.lastCheckedMillis,
                isScanning = isScanning,
                onCheckNow = { triggerManualGmailCheck() }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BillMonitorTab.entries.forEach { tab ->
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        label = {
                            val badge = if (tab == BillMonitorTab.BILL_WATCH) {
                                val c = watchedBills.count { it.status == WatchedBillStatus.ACTIVE }
                                if (c > 0) " ($c)" else ""
                            } else {
                                ""
                            }
                            Text("${tab.label}$badge", fontSize = 12.sp)
                        }
                    )
                }
            }

            when (activeTab) {
                BillMonitorTab.SETTINGS -> BillMonitorSettingsContent(
                    config = config,
                    pdfRules = pdfRules,
                    onUpdateConfig = { next ->
                        config = next
                        GmailBillMonitorStore.saveConfig(ctx, next)
                        if (next.enabled) onRequestNotifPermission()
                    },
                    onAddRuleClick = { showAddRuleDialog = true },
                    onDeleteRule = { id ->
                        pdfRules = GmailBillMonitorStore.deletePdfRule(ctx, id)
                    }
                )
                BillMonitorTab.BILL_WATCH -> BillWatchInboxContent(
                    bills = watchedBills,
                    filter = billFilter,
                    onFilterChange = { billFilter = it },
                    onOpenAudit = { cardId ->
                        selectedAuditCardId = cardId
                        activeTab = BillMonitorTab.CARD_AUDIT
                    },
                    onMarkLogged = { billId ->
                        watchedBills = GmailBillMonitorStore.updateBillStatus(ctx, billId, WatchedBillStatus.LOGGED)
                        Toast.makeText(ctx, "Marked bill as handled", Toast.LENGTH_SHORT).show()
                    },
                    onDismissBill = { billId ->
                        watchedBills = GmailBillMonitorStore.updateBillStatus(ctx, billId, WatchedBillStatus.DISMISSED)
                    }
                )
                BillMonitorTab.CARD_AUDIT -> CardHiddenChargesAuditContent(
                    cards = watchedBills.filter { it.kind == WatchedBillKind.CREDIT_CARD },
                    selectedCardId = selectedAuditCardId,
                    onSelectCard = { selectedAuditCardId = it },
                    onOpenPdfRules = { activeTab = BillMonitorTab.SETTINGS }
                )
            }
        }
    }

    if (showAddRuleDialog) {
        AddPdfUnlockRuleDialog(
            onDismiss = { showAddRuleDialog = false },
            onSave = { bank, domain, password ->
                runCatching {
                    pdfRules = GmailBillMonitorStore.upsertPdfRule(ctx, bank, domain, password)
                    showAddRuleDialog = false
                    Toast.makeText(ctx, "Saved PDF unlock rule locally", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    Toast.makeText(ctx, "Could not save rule: ${err.message}", Toast.LENGTH_LONG).show()
                }
            }
        )
    }
}

@Composable
private fun BillMonitorHeader(
    lastCheckedMillis: Long,
    isScanning: Boolean,
    onCheckNow: () -> Unit
) {
    val lastText = if (lastCheckedMillis > 0L) {
        "Last checked ${DateTimeFormatters.formatDateTimeMinutes(lastCheckedMillis)}"
    } else {
        "Not checked yet • 100% on-device"
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text("Gmail Bill Monitor", style = MaterialTheme.typography.titleLarge)
            Text(lastText, style = MaterialTheme.typography.bodySmall, color = LedgeKitDesign.colors.textSecondary)
        }
        Button(
            onClick = onCheckNow,
            enabled = !isScanning,
            shape = LedgeKitButtonShape,
            colors = ButtonDefaults.buttonColors(containerColor = CoreColors.Primary500)
        ) {
            if (isScanning) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = Color.White
                )
            } else {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(6.dp))
                Text("Check Now", fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun BillMonitorSettingsContent(
    config: GmailBillMonitorConfig,
    pdfRules: List<PdfUnlockRule>,
    onUpdateConfig: (GmailBillMonitorConfig) -> Unit,
    onAddRuleClick: () -> Unit,
    onDeleteRule: (String) -> Unit
) {
    val intervals = listOf(6, 12, 24)
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = LedgeKitDesign.colors.surfacePrimary),
        border = BorderStroke(1.dp, LedgeKitDesign.colors.borderPrimary)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CoreColors.Primary50
                    ) {
                        Icon(
                            Icons.Default.MailOutline,
                            contentDescription = null,
                            tint = CoreColors.Primary500,
                            modifier = Modifier.padding(8.dp).size(20.dp)
                        )
                    }
                    Column {
                        Text("Auto-Monitor Gmail", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Background check for bills & statements",
                            style = MaterialTheme.typography.bodySmall,
                            color = LedgeKitDesign.colors.textSecondary
                        )
                    }
                }
                Switch(
                    checked = config.enabled,
                    onCheckedChange = { onUpdateConfig(config.copy(enabled = it)) },
                    colors = ledgeKitSwitchColors()
                )
            }

            HorizontalDivider(color = LedgeKitDesign.colors.borderPrimary)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Check frequency", style = MaterialTheme.typography.bodyMedium, color = LedgeKitDesign.colors.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    intervals.forEach { hrs ->
                        FilterChip(
                            selected = config.intervalHours == hrs,
                            onClick = { onUpdateConfig(config.copy(intervalHours = hrs)) },
                            label = { Text("${hrs}h", fontSize = 12.sp) }
                        )
                    }
                }
            }

            ToggleSettingRow(
                title = "Only check on Wi-Fi",
                subtitle = "Skip background Gmail scans on mobile data",
                checked = config.wifiOnly,
                onCheckedChange = { onUpdateConfig(config.copy(wifiOnly = it)) }
            )
        }
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = LedgeKitDesign.colors.surfacePrimary),
        border = BorderStroke(1.dp, LedgeKitDesign.colors.borderPrimary)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Push Notification Triggers",
                style = MaterialTheme.typography.labelMedium,
                color = LedgeKitDesign.colors.textSecondary
            )
            ToggleSettingRow(
                title = "Utility & EB Bill Reminders",
                subtitle = "Google Pay (TNPDCL/TNEB), TANGEDCO, Amazon Pay — alerts even if not added to LedgeKit",
                checked = config.utilityBillsEnabled,
                onCheckedChange = { onUpdateConfig(config.copy(utilityBillsEnabled = it)) }
            )
            HorizontalDivider(color = LedgeKitDesign.colors.borderPrimary)
            ToggleSettingRow(
                title = "Credit Card Bill & Hidden Charges",
                subtitle = "Audits statements for interest, late fees, GST, forex & surcharges",
                checked = config.ccAuditEnabled,
                onCheckedChange = { onUpdateConfig(config.copy(ccAuditEnabled = it)) }
            )
            HorizontalDivider(color = LedgeKitDesign.colors.borderPrimary)
            ToggleSettingRow(
                title = "Due-Date Escalation",
                subtitle = "Second reminder 3 days before due date",
                checked = config.dueEscalationEnabled,
                onCheckedChange = { onUpdateConfig(config.copy(dueEscalationEnabled = it)) }
            )
        }
    }

    PdfUnlockVaultCard(
        rules = pdfRules,
        onAddRuleClick = onAddRuleClick,
        onDeleteRule = onDeleteRule
    )
}

@Composable
private fun ToggleSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = LedgeKitDesign.colors.textSecondary)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, colors = ledgeKitSwitchColors())
    }
}

@Composable
private fun PdfUnlockVaultCard(
    rules: List<PdfUnlockRule>,
    onAddRuleClick: () -> Unit,
    onDeleteRule: (String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = LedgeKitDesign.colors.surfacePrimary),
        border = BorderStroke(1.dp, LedgeKitDesign.colors.borderPrimary)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = CoreColors.Primary500, modifier = Modifier.size(18.dp))
                    Column {
                        Text("Statement PDF Unlock Rules", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Encrypted in Android Keystore • 100% local",
                            style = MaterialTheme.typography.bodySmall,
                            color = LedgeKitDesign.colors.textSecondary
                        )
                    }
                }
                OutlinedButton(
                    onClick = onAddRuleClick,
                    shape = LedgeKitButtonShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text("+ Add", fontSize = 12.sp, maxLines = 1, softWrap = false)
                }
            }
            rules.forEach { rule ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = LedgeKitDesign.colors.background
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rule.bankName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${rule.senderDomain} • ${rule.passwordHint}",
                                style = MaterialTheme.typography.bodySmall,
                                color = LedgeKitDesign.colors.textSecondary
                            )
                        }
                        val noPwdNeeded = rule.passwordHint.contains("No password", ignoreCase = true)
                        val badgeReady = rule.hasPassword || noPwdNeeded
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = if (badgeReady) CoreColors.Green100 else CoreColors.Yellow100
                        ) {
                            Text(
                                text = when {
                                    rule.hasPassword -> "Saved"
                                    noPwdNeeded -> "No Pwd"
                                    else -> "Needs Pwd"
                                },
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (badgeReady) CoreColors.Green700 else CoreColors.Yellow700,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        IconButton(onClick = { onDeleteRule(rule.id) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete rule", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BillWatchInboxContent(
    bills: List<WatchedBillItem>,
    filter: BillWatchFilter,
    onFilterChange: (BillWatchFilter) -> Unit,
    onOpenAudit: (String) -> Unit,
    onMarkLogged: (String) -> Unit,
    onDismissBill: (String) -> Unit
) {
    val visible = bills.filter {
        it.status != WatchedBillStatus.DISMISSED && when (filter) {
            BillWatchFilter.ALL -> true
            BillWatchFilter.UTILITY -> it.kind == WatchedBillKind.UTILITY
            BillWatchFilter.CREDIT_CARD -> it.kind == WatchedBillKind.CREDIT_CARD
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BillWatchFilter.entries.forEach { f ->
            FilterChip(
                selected = filter == f,
                onClick = { onFilterChange(f) },
                label = { Text(f.label, fontSize = 12.sp) }
            )
        }
    }

    if (visible.isEmpty()) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = LedgeKitDesign.colors.surfacePrimary),
            border = BorderStroke(1.dp, LedgeKitDesign.colors.borderPrimary)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("No watched bills yet", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Tap Check Now to scan Gmail for Google Pay EB bills, TANGEDCO bills, and credit card statements.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LedgeKitDesign.colors.textSecondary
                )
            }
        }
        return
    }

    visible.forEach { bill ->
        WatchedBillCard(
            bill = bill,
            onOpenAudit = { onOpenAudit(bill.id) },
            onMarkLogged = { onMarkLogged(bill.id) },
            onDismissBill = { onDismissBill(bill.id) }
        )
    }
}

@Composable
private fun WatchedBillCard(
    bill: WatchedBillItem,
    onOpenAudit: () -> Unit,
    onMarkLogged: () -> Unit,
    onDismissBill: () -> Unit
) {
    val badgeBg = when {
        bill.status == WatchedBillStatus.LOGGED -> CoreColors.Green100
        bill.hiddenCharges.isNotEmpty() -> CoreColors.Red100
        bill.kind == WatchedBillKind.CREDIT_CARD && bill.pdfUnlocked -> CoreColors.Green100
        else -> CoreColors.Yellow100
    }
    val badgeFg = when {
        bill.status == WatchedBillStatus.LOGGED -> CoreColors.Green700
        bill.hiddenCharges.isNotEmpty() -> CoreColors.Red700
        bill.kind == WatchedBillKind.CREDIT_CARD && bill.pdfUnlocked -> CoreColors.Green700
        else -> CoreColors.Yellow700
    }
    val badgeText = when {
        bill.status == WatchedBillStatus.LOGGED -> "Handled"
        bill.hiddenCharges.isNotEmpty() -> "${bill.hiddenCharges.size} Hidden Charge(s)"
        bill.kind == WatchedBillKind.CREDIT_CARD && bill.pdfLockedNeedsPassword -> "PDF Locked"
        bill.kind == WatchedBillKind.CREDIT_CARD -> "Clean Bill"
        else -> "Not in LedgeKit"
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = LedgeKitDesign.colors.surfacePrimary),
        border = BorderStroke(1.dp, LedgeKitDesign.colors.borderPrimary)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(bill.title, style = MaterialTheme.typography.titleSmall)
                    Text(bill.subtitle, style = MaterialTheme.typography.bodySmall, color = LedgeKitDesign.colors.textSecondary)
                }
                Column(horizontalAlignment = Alignment.End) {
                    if (bill.amountPaise > 0L) {
                        Text(
                            formatINR(Money.fromPaise(bill.amountPaise)),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(bill.dueDateLabel, style = MaterialTheme.typography.bodySmall, color = CoreColors.Red700)
                }
            }
            HorizontalDivider(color = LedgeKitDesign.colors.borderPrimary)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = RoundedCornerShape(99.dp), color = badgeBg) {
                    Text(
                        badgeText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (bill.kind == WatchedBillKind.CREDIT_CARD) {
                        TextButton(onClick = onOpenAudit) { Text("Audit", fontSize = 12.sp) }
                    }
                    if (bill.status == WatchedBillStatus.ACTIVE) {
                        Button(
                            onClick = onMarkLogged,
                            shape = LedgeKitButtonShape,
                            colors = ButtonDefaults.buttonColors(containerColor = CoreColors.Primary500)
                        ) {
                            Text("Mark Paid", fontSize = 11.sp)
                        }
                    }
                    IconButton(onClick = onDismissBill, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Dismiss bill", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CardHiddenChargesAuditContent(
    cards: List<WatchedBillItem>,
    selectedCardId: String?,
    onSelectCard: (String) -> Unit,
    onOpenPdfRules: () -> Unit
) {
    if (cards.isEmpty()) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = LedgeKitDesign.colors.surfacePrimary),
            border = BorderStroke(1.dp, LedgeKitDesign.colors.borderPrimary)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("No credit card statements audited yet", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Save your bank PDF password in Settings and tap Check Now to audit your statements for hidden charges.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LedgeKitDesign.colors.textSecondary
                )
            }
        }
        return
    }

    val selected = cards.firstOrNull { it.id == selectedCardId } ?: cards.first()
    if (cards.size > 1) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            cards.take(4).forEach { card ->
                FilterChip(
                    selected = card.id == selected.id,
                    onClick = { onSelectCard(card.id) },
                    label = { Text(card.cardLast4?.let { "XX$it" } ?: card.title.take(12), fontSize = 12.sp) }
                )
            }
        }
    }

    val hasCharges = selected.hiddenCharges.isNotEmpty()
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = LedgeKitDesign.colors.surfacePrimary),
        border = BorderStroke(1.dp, LedgeKitDesign.colors.borderPrimary)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(selected.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        selected.billingPeriod ?: selected.dueDateLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = LedgeKitDesign.colors.textSecondary
                    )
                }
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = if (hasCharges) CoreColors.Red100 else CoreColors.Green100
                ) {
                    Text(
                        text = if (hasCharges) "${selected.hiddenCharges.size} Flagged" else "0 Hidden Fees",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (hasCharges) CoreColors.Red700 else CoreColors.Green700,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            if (selected.amountPaise > 0L) {
                Text(
                    formatINR(Money.fromPaise(selected.amountPaise)),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            if (selected.pdfLockedNeedsPassword) {
                OutlinedButton(onClick = onOpenPdfRules, shape = LedgeKitButtonShape) {
                    Text("Add PDF Password to Unlock Line-Item Audit", fontSize = 12.sp)
                }
            }
            if (selected.trackedSpendPaise != null && selected.amountPaise > 0L) {
                HorizontalDivider(color = LedgeKitDesign.colors.borderPrimary)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Tracked in LedgeKit (30d)", style = MaterialTheme.typography.bodySmall, color = LedgeKitDesign.colors.textSecondary)
                    Text(formatINR(Money.fromPaise(selected.trackedSpendPaise)), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    val allCategories = listOf(
        "FINANCE" to "Interest / Finance Charges",
        "GST" to "GST / IGST on Bank Fees",
        "LATE_FEE" to "Late Payment Fee",
        "ANNUAL_FEE" to "Annual / Renewal Fee",
        "FOREX" to "Forex Markup Fee",
        "FUEL_SURCHARGE" to "Fuel Surcharge",
        "EMI_OTHER" to "EMI / Overlimit / Cash Advance Fee"
    )
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = LedgeKitDesign.colors.surfacePrimary),
        border = BorderStroke(1.dp, LedgeKitDesign.colors.borderPrimary)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("7-Point Hidden Charge Scan", style = MaterialTheme.typography.labelMedium, color = LedgeKitDesign.colors.textSecondary)
            allCategories.forEach { (cat, label) ->
                val hit = selected.hiddenCharges.firstOrNull { it.category == cat }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            color = if (hit != null) CoreColors.Red100 else LedgeKitDesign.colors.background,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                label,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (hit != null) CoreColors.Red700 else LedgeKitDesign.colors.textPrimary
                            )
                            Text(
                                hit?.detail ?: "None detected",
                                fontSize = 11.sp,
                                color = LedgeKitDesign.colors.textSecondary
                            )
                        }
                        Text(
                            text = if (hit != null) formatINR(Money.fromPaise(hit.amountPaise)) else "₹0.00",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = if (hit != null) CoreColors.Red700 else CoreColors.Green700
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AddPdfUnlockRuleDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit
) {
    var bankName by remember { mutableStateOf("") }
    var domain by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Statement PDF Rule") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = bankName,
                    onValueChange = { bankName = it },
                    label = { Text("Bank / Card Issuer") },
                    placeholder = { Text("e.g. ICICI Bank Credit Card") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = domain,
                    onValueChange = { domain = it },
                    label = { Text("Sender Domain") },
                    placeholder = { Text("e.g. icici.bank.in") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("PDF Password (Keystore-encrypted)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (bankName.isNotBlank() && domain.isNotBlank()) {
                        onSave(bankName, domain, password)
                    }
                },
                shape = LedgeKitButtonShape
            ) {
                Text("Save Rule")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
