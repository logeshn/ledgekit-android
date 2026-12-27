package com.ledgekit.app.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.DailyReminderNotificationManager
import com.ledgekit.app.data.Hub2027Store
import com.ledgekit.app.data.VaultDepositRecord
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

private const val DAYS_PER_WEEK = 7
private const val TARGET_DAYS_2027 = 365

@Composable
fun Hub2027Screen(
    onBack: () -> Unit
) {
    val ctx = LocalContext.current
    val cs = LedgeKitDesign.colors

    var selectedTab by remember { mutableIntStateOf(0) } // 0=Vault, 1=Resolutions, 2=Reminders
    var deposits by remember { mutableStateOf(Hub2027Store.loadDeposits(ctx)) }
    var targetUpiId by remember { mutableStateOf(Hub2027Store.getTargetUpiId(ctx)) }
    var targetPayeeName by remember { mutableStateOf(Hub2027Store.getTargetPayeeName(ctx)) }
    val unlockMillis = remember { Hub2027Store.getUnlockDateMillis(ctx) }

    var motto by remember { mutableStateOf(Hub2027Store.loadMotto(ctx)) }
    var personalRules by remember { mutableStateOf(Hub2027Store.loadPersonalRules(ctx)) }
    var resolutions by remember { mutableStateOf(Hub2027Store.loadResolutions(ctx)) }
    var scorecard by remember { mutableStateOf(Hub2027Store.loadScorecard(ctx)) }
    var reminderSettings by remember { mutableStateOf(Hub2027Store.loadReminderSettings(ctx)) }

    val refreshPlanState: () -> Unit = {
        motto = Hub2027Store.loadMotto(ctx)
        personalRules = Hub2027Store.loadPersonalRules(ctx)
        resolutions = Hub2027Store.loadResolutions(ctx)
        scorecard = Hub2027Store.loadScorecard(ctx)
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val raw = runCatching {
                ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (raw.isNullOrBlank()) {
                Toast.makeText(ctx, "Could not read selected JSON file", Toast.LENGTH_LONG).show()
            } else {
                val (ok, msg) = Hub2027Store.importPlanJson(ctx, raw)
                if (ok) refreshPlanState()
                Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            val exported = runCatching {
                ctx.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use {
                    it.write(Hub2027Store.exportPlanJson(ctx))
                }
            }
            val msg = if (exported.isSuccess) "Exported 2027 plan JSON" else "Export failed"
            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
        }
    }

    var amountInput by remember { mutableStateOf("") }
    var showUpiSetupDialog by remember { mutableStateOf(false) }
    var pendingTransferAmount by remember { mutableStateOf<Int?>(null) }

    val today = remember { LocalDate.now() }
    val todayKey = remember(today) { Hub2027Store.todayKey(today) }
    val depositedToday = remember(deposits, todayKey) {
        Hub2027Store.hasDepositedOnDay(deposits, todayKey)
    }

    val upiLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val rawResp = result.data?.getStringExtra("response")
        val pendingAmt = pendingTransferAmount
        if (result.resultCode == Activity.RESULT_OK &&
            pendingAmt != null &&
            Hub2027Store.isUpiResponseSuccess(rawResp)
        ) {
            val (ok, msg) = Hub2027Store.recordTodayDeposit(ctx, pendingAmt, todayKey)
            if (ok) {
                deposits = Hub2027Store.loadDeposits(ctx)
                amountInput = ""
                pendingTransferAmount = null
            }
            Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
        } else if (pendingAmt != null) {
            Toast.makeText(
                ctx,
                "Finished in your UPI app? Tap \"I Completed the Transfer\" to seal today.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Hub2027TopBar(
            hasUpiConfigured = targetUpiId.isNotBlank(),
            onBack = onBack,
            onOpenUpiSetup = { showUpiSetupDialog = true }
        )

        Hub2027TabRow(
            selectedTab = selectedTab,
            onSelectTab = { selectedTab = it }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (selectedTab) {
                0 -> {
                    item {
                        BlindVaultHeroCard(
                            deposits = deposits,
                            depositedToday = depositedToday,
                            today = today,
                            unlockMillis = unlockMillis
                        )
                    }
                    item {
                        VaultDailyDepositCard(
                            today = today,
                            targetUpiId = targetUpiId,
                            amountInput = amountInput,
                            depositedToday = depositedToday,
                            deposits = deposits,
                            onAmountChange = { raw ->
                                amountInput = raw.filter { it.isDigit() }.take(7)
                            },
                            onOpenUpiSetup = { showUpiSetupDialog = true },
                            onStartUpiTransfer = { validAmount ->
                                if (targetUpiId.isBlank()) {
                                    showUpiSetupDialog = true
                                    Toast.makeText(ctx, "Set your Target UPI ID first.", Toast.LENGTH_SHORT).show()
                                } else {
                                    pendingTransferAmount = validAmount
                                    val uri = Hub2027Store.buildUpiPaymentUri(
                                        vpa = targetUpiId,
                                        payeeName = targetPayeeName,
                                        amountInr = validAmount,
                                        note = "2027 Vault $todayKey"
                                    )
                                    val payIntent = Intent(Intent.ACTION_VIEW, Uri.parse(uri))
                                    val chooser = Intent.createChooser(payIntent, "Pay ₹$validAmount via UPI")
                                    runCatching {
                                        upiLauncher.launch(chooser)
                                    }.onFailure {
                                        Toast.makeText(
                                            ctx,
                                            "No UPI app found. Copy UPI ID and confirm manually.",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            }
                        )
                    }
                    item {
                        BlindConsistencyCalendarCard(
                            today = today,
                            deposits = deposits
                        )
                    }
                }

                1 -> {
                    item {
                        Hub2027ResolutionsSection(
                            motto = motto,
                            personalRules = personalRules,
                            resolutions = resolutions,
                            scorecard = scorecard,
                            onImportJsonFile = {
                                importJsonLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                            onImportPastedJson = { raw ->
                                val (ok, msg) = Hub2027Store.importPlanJson(ctx, raw)
                                if (ok) refreshPlanState()
                                Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                            },
                            onExportJsonFile = {
                                exportJsonLauncher.launch("my_2027_resolutions.json")
                            },
                            onToggleScorecard = { id ->
                                scorecard = Hub2027Store.toggleScorecardItem(ctx, id)
                            },
                            onToggleResolutionAction = { resId, actId ->
                                resolutions = Hub2027Store.toggleResolutionAction(ctx, resId, actId)
                            },
                            onAddCustomGoal = { title, category ->
                                scorecard = Hub2027Store.addCustomScorecardGoal(ctx, title, category)
                                Toast.makeText(ctx, "Added to 2027 Scorecard", Toast.LENGTH_SHORT).show()
                            },
                            onResetCheckmarks = {
                                val (r, sc) = Hub2027Store.resetCheckmarksOnly(ctx)
                                resolutions = r
                                scorecard = sc
                                Toast.makeText(ctx, "Checkmarks reset to 0", Toast.LENGTH_SHORT).show()
                            },
                            onClearPlan = {
                                Hub2027Store.clearPlan(ctx)
                                refreshPlanState()
                                Toast.makeText(ctx, "2027 plan cleared", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                }

                else -> {
                    item {
                        Hub2027RemindersSection(
                            settings = reminderSettings,
                            depositedToday = depositedToday,
                            onUpdateSettings = { updated ->
                                reminderSettings = updated
                                Hub2027Store.saveReminderSettings(ctx, updated)
                                DailyReminderNotificationManager.rescheduleAll(ctx)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showUpiSetupDialog) {
        TargetUpiSetupDialog(
            initialUpiId = targetUpiId,
            initialPayeeName = targetPayeeName,
            onDismiss = { showUpiSetupDialog = false },
            onSave = { vpa, name ->
                Hub2027Store.saveTargetUpi(ctx, vpa, name)
                targetUpiId = Hub2027Store.getTargetUpiId(ctx)
                targetPayeeName = Hub2027Store.getTargetPayeeName(ctx)
                showUpiSetupDialog = false
                Toast.makeText(ctx, "Target UPI ID saved", Toast.LENGTH_SHORT).show()
            }
        )
    }

    val confirmAmt = pendingTransferAmount
    if (confirmAmt != null) {
        UpiTransferConfirmDialog(
            amountInr = confirmAmt,
            targetUpiId = targetUpiId,
            onCopyUpi = {
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("Target UPI ID", targetUpiId))
                Toast.makeText(ctx, "Copied $targetUpiId", Toast.LENGTH_SHORT).show()
            },
            onConfirmSealed = {
                val (ok, msg) = Hub2027Store.recordTodayDeposit(ctx, confirmAmt, todayKey)
                if (ok) {
                    deposits = Hub2027Store.loadDeposits(ctx)
                    amountInput = ""
                    pendingTransferAmount = null
                }
                Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
            },
            onDismiss = { pendingTransferAmount = null }
        )
    }
}

@Composable
private fun Hub2027TopBar(
    hasUpiConfigured: Boolean,
    onBack: () -> Unit,
    onOpenUpiSetup: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = cs.textPrimary
                )
            }
            Column {
                Text(
                    text = "2027 Hub",
                    style = LedgeKitTextStyles.Title2,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.textPrimary
                )
                Text(
                    text = "Blind Vault · Resolutions · Reminders",
                    style = LedgeKitTextStyles.Micro,
                    color = cs.textTertiary
                )
            }
        }
        Surface(
            shape = CircleShape,
            color = if (hasUpiConfigured) cs.surfacePrimarySubtle else cs.surfaceWarningSubtle,
            modifier = Modifier
                .padding(end = 8.dp)
                .clip(CircleShape)
                .clickable(onClick = onOpenUpiSetup)
        ) {
            Text(
                text = if (hasUpiConfigured) "UPI ID" else "Set UPI",
                style = LedgeKitTextStyles.ButtonXsm,
                color = if (hasUpiConfigured) cs.actionPrimary else cs.textWarning,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun Hub2027TabRow(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit
) {
    val cs = LedgeKitDesign.colors
    val tabs = listOf("Blind Vault", "2027 Goals", "Reminders")
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surfaceSecondary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            tabs.forEachIndexed { idx, label ->
                val active = selectedTab == idx
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (active) cs.surfacePrimary else cs.surfaceSecondary,
                    border = if (active) BorderStroke(1.dp, cs.borderPrimary) else null,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectTab(idx) }
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = LedgeKitTextStyles.Caption3,
                            fontWeight = FontWeight.SemiBold,
                            color = if (active) cs.actionPrimary else cs.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BlindVaultHeroCard(
    deposits: List<VaultDepositRecord>,
    depositedToday: Boolean,
    today: LocalDate,
    unlockMillis: Long
) {
    val daysDone = remember(deposits) { Hub2027Store.computeDaysDoneInYear(deposits) }
    val streak = remember(deposits, today) { Hub2027Store.computeCurrentStreak(deposits, today) }
    val progress = remember(deposits) { Hub2027Store.yearProgressFraction(deposits) }
    val unlockedTotal = remember(deposits, unlockMillis) {
        Hub2027Store.getUnlockedTotalInrOrNull(deposits, System.currentTimeMillis(), unlockMillis)
    }

    val heroBrush = Brush.linearGradient(
        colors = listOf(CoreColors.Primary600, CoreColors.Primary800)
    )

    Surface(
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .background(heroBrush)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "BLIND SAVINGS VAULT",
                    style = LedgeKitTextStyles.Micro,
                    fontWeight = FontWeight.SemiBold,
                    color = CoreColors.Grayscale00.copy(alpha = 0.8f)
                )
                Surface(
                    shape = CircleShape,
                    color = CoreColors.Grayscale00.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, CoreColors.Grayscale00.copy(alpha = 0.24f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = CoreColors.Grayscale00,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = if (unlockedTotal == null) "Unlocks Jan 1, 2028" else "Vault Unlocked",
                            style = LedgeKitTextStyles.Micro,
                            color = CoreColors.Grayscale00
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    Text(
                        text = "Total collected",
                        style = LedgeKitTextStyles.Caption5,
                        color = CoreColors.Grayscale00.copy(alpha = 0.8f)
                    )
                    Text(
                        text = if (unlockedTotal == null) "₹ ••••••" else "₹$unlockedTotal",
                        style = LedgeKitTextStyles.Heading4,
                        fontWeight = FontWeight.SemiBold,
                        color = CoreColors.Grayscale00
                    )
                    Text(
                        text = if (unlockedTotal == null) {
                            "Hidden all year — zero peeking allowed"
                        } else {
                            "2027 discipline unlocked!"
                        },
                        style = LedgeKitTextStyles.Micro,
                        color = CoreColors.Grayscale00.copy(alpha = 0.78f)
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = if (depositedToday) {
                        CoreColors.Green400.copy(alpha = 0.25f)
                    } else {
                        CoreColors.Yellow300.copy(alpha = 0.25f)
                    },
                    border = BorderStroke(
                        1.dp,
                        if (depositedToday) CoreColors.Green300 else CoreColors.Yellow300
                    )
                ) {
                    Text(
                        text = if (depositedToday) "Sealed Today" else "Today Pending",
                        style = LedgeKitTextStyles.Caption3,
                        color = CoreColors.Grayscale00,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VaultHeroMiniStat(
                    label = "DAYS DONE",
                    value = "$daysDone / $TARGET_DAYS_2027",
                    sub = "${String.format(Locale.US, "%.1f", progress * 100f)}% of 2027",
                    modifier = Modifier.weight(1f)
                )
                VaultHeroMiniStat(
                    label = "STREAK",
                    value = "$streak days",
                    sub = if (streak > 0) "Active run" else "Start today",
                    modifier = Modifier.weight(1f)
                )
                VaultHeroMiniStat(
                    label = "UNIQUE RULE",
                    value = "${deposits.size} locked",
                    sub = "No repeats",
                    modifier = Modifier.weight(1f)
                )
            }

            LinearProgressIndicator(
                progress = { progress.coerceAtLeast(0.02f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                color = CoreColors.Green300,
                trackColor = CoreColors.Grayscale00.copy(alpha = 0.2f)
            )
        }
    }
}

@Composable
private fun VaultHeroMiniStat(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CoreColors.Grayscale00.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, CoreColors.Grayscale00.copy(alpha = 0.16f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = LedgeKitTextStyles.MicroSm,
                color = CoreColors.Grayscale00.copy(alpha = 0.78f)
            )
            Text(
                text = value,
                style = LedgeKitTextStyles.Body4,
                fontWeight = FontWeight.SemiBold,
                color = CoreColors.Grayscale00
            )
            Text(
                text = sub,
                style = LedgeKitTextStyles.MicroSm,
                color = CoreColors.Grayscale00.copy(alpha = 0.78f)
            )
        }
    }
}

@Composable
private fun VaultDailyDepositCard(
    today: LocalDate,
    targetUpiId: String,
    amountInput: String,
    depositedToday: Boolean,
    deposits: List<VaultDepositRecord>,
    onAmountChange: (String) -> Unit,
    onOpenUpiSetup: () -> Unit,
    onStartUpiTransfer: (Int) -> Unit
) {
    val cs = LedgeKitDesign.colors
    val parsedAmount = amountInput.toIntOrNull()
    val duplicateRecord = remember(parsedAmount, deposits) {
        parsedAmount?.takeIf { it > 0 }?.let { Hub2027Store.findDuplicateAmount(deposits, it) }
    }
    val suggestions = remember(duplicateRecord, parsedAmount, deposits) {
        if (duplicateRecord != null && parsedAmount != null) {
            Hub2027Store.suggestNearbyUnused(deposits, parsedAmount)
        } else {
            emptyList()
        }
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Today's Deposit · ${Hub2027Store.formatDayKeyForDisplay(Hub2027Store.todayKey(today))}",
                        style = LedgeKitTextStyles.Body4,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.textPrimary
                    )
                    Text(
                        text = "Enter a fresh amount not deposited on any prior day",
                        style = LedgeKitTextStyles.Micro,
                        color = cs.textTertiary
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = if (depositedToday) cs.surfaceSuccessSubtle else cs.surfaceWarningSubtle
                ) {
                    Text(
                        text = if (depositedToday) "Completed" else "Mandatory",
                        style = LedgeKitTextStyles.Micro,
                        fontWeight = FontWeight.SemiBold,
                        color = if (depositedToday) cs.textSuccess else cs.textWarning,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = cs.surfaceSecondary,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Target Self-Transfer UPI ID",
                            style = LedgeKitTextStyles.MicroSm,
                            color = cs.textTertiary
                        )
                        Text(
                            text = targetUpiId.ifBlank { "Not configured yet" },
                            style = LedgeKitTextStyles.Caption3,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(onClick = onOpenUpiSetup) {
                        Text(
                            text = if (targetUpiId.isBlank()) "Set UPI" else "Change",
                            style = LedgeKitTextStyles.ButtonXsm,
                            color = cs.actionPrimary
                        )
                    }
                }
            }

            OutlinedTextField(
                value = amountInput,
                onValueChange = onAmountChange,
                enabled = !depositedToday,
                label = {
                    Text(
                        text = "Today's unique amount (₹)",
                        style = LedgeKitTextStyles.Caption4
                    )
                },
                placeholder = {
                    Text(
                        text = "e.g., 35, 72, 115",
                        style = LedgeKitTextStyles.Body6,
                        color = cs.textTertiary
                    )
                },
                leadingIcon = {
                    Text(
                        text = "₹",
                        style = LedgeKitTextStyles.Title2,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.textSecondary
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = if (duplicateRecord != null) cs.borderError else cs.actionPrimary,
                    unfocusedBorderColor = if (duplicateRecord != null) cs.borderError else cs.borderPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            if (duplicateRecord != null && parsedAmount != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cs.surfaceErrorSubtle,
                    border = BorderStroke(1.dp, cs.borderError.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = cs.textError,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "₹$parsedAmount was already deposited on ${Hub2027Store.formatDayKeyForDisplay(duplicateRecord.dayKey)}!",
                                style = LedgeKitTextStyles.Caption3,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.textError
                            )
                        }
                        Text(
                            text = "Every day must be a different number. Try one of these unused amounts:",
                            style = LedgeKitTextStyles.Micro,
                            color = cs.textPrimary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            suggestions.forEach { suggested ->
                                Surface(
                                    shape = CircleShape,
                                    color = cs.surfacePrimary,
                                    border = BorderStroke(1.dp, cs.borderPrimary),
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { onAmountChange(suggested.toString()) }
                                ) {
                                    Text(
                                        text = "Use ₹$suggested",
                                        style = LedgeKitTextStyles.ButtonXsm,
                                        color = cs.actionPrimary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (!depositedToday && parsedAmount != null && parsedAmount > 0) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cs.surfaceSuccessSubtle,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = cs.textSuccess,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "₹$parsedAmount is unique & ready to transfer",
                            style = LedgeKitTextStyles.Caption3,
                            color = cs.textSuccess
                        )
                    }
                }
            }

            val canPay = !depositedToday && parsedAmount != null && parsedAmount > 0 && duplicateRecord == null
            Button(
                onClick = { if (parsedAmount != null) onStartUpiTransfer(parsedAmount) },
                enabled = canPay,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = cs.actionPrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = when {
                        depositedToday -> "Today's deposit is sealed ✓"
                        duplicateRecord != null -> "Amount already used — try another"
                        canPay -> "Pay ₹$parsedAmount via UPI →"
                        else -> "Enter a unique amount to pay via UPI"
                    },
                    style = LedgeKitTextStyles.ButtonSm
                )
            }
        }
    }
}

@Composable
private fun BlindConsistencyCalendarCard(
    today: LocalDate,
    deposits: List<VaultDepositRecord>
) {
    val cs = LedgeKitDesign.colors
    val ym = remember(today) { YearMonth.from(today) }
    val doneKeys = remember(deposits) { deposits.mapTo(HashSet()) { it.dayKey } }
    val monthDoneCount = remember(ym, doneKeys) {
        (1..ym.lengthOfMonth()).count { d ->
            Hub2027Store.todayKey(ym.atDay(d)) in doneKeys
        }
    }
    val firstDayOffset = remember(ym) { ym.atDay(1).dayOfWeek.value % DAYS_PER_WEEK }
    val monthTitle = remember(ym) {
        "${ym.month.getDisplayName(TextStyle.FULL, Locale.US)} ${ym.year} Consistency"
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = cs.surfacePrimary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = monthTitle,
                        style = LedgeKitTextStyles.Body4,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.textPrimary
                    )
                    Text(
                        text = "Completed days only — ₹ amounts stay hidden",
                        style = LedgeKitTextStyles.Micro,
                        color = cs.textTertiary
                    )
                }
                Text(
                    text = "$monthDoneCount done",
                    style = LedgeKitTextStyles.Caption3,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.textSuccess
                )
            }

            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("S", "M", "T", "W", "T", "F", "S").forEach { dayLetter ->
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(
                            text = dayLetter,
                            style = LedgeKitTextStyles.MicroSm,
                            color = cs.textTertiary
                        )
                    }
                }
            }

            val totalCells = firstDayOffset + ym.lengthOfMonth()
            val rows = (totalCells + DAYS_PER_WEEK - 1) / DAYS_PER_WEEK
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (r in 0 until rows) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (c in 0 until DAYS_PER_WEEK) {
                            val cellIndex = r * DAYS_PER_WEEK + c
                            val dayNum = cellIndex - firstDayOffset + 1
                            if (dayNum in 1..ym.lengthOfMonth()) {
                                val cellDate = ym.atDay(dayNum)
                                val isDone = Hub2027Store.todayKey(cellDate) in doneKeys
                                val isToday = cellDate == today
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = when {
                                        isDone -> cs.surfaceSuccessSubtle
                                        isToday -> cs.surfacePrimarySubtle
                                        else -> cs.surfaceSecondary
                                    },
                                    border = if (isToday) BorderStroke(1.5.dp, cs.actionPrimary) else null,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(32.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = if (isDone) "✓" else "$dayNum",
                                            style = LedgeKitTextStyles.Caption3,
                                            color = when {
                                                isDone -> cs.textSuccess
                                                isToday -> cs.actionPrimary
                                                else -> cs.textTertiary
                                            }
                                        )
                                    }
                                }
                            } else {
                                Spacer(modifier = Modifier.weight(1f).height(32.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TargetUpiSetupDialog(
    initialUpiId: String,
    initialPayeeName: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var vpa by remember { mutableStateOf(initialUpiId) }
    var name by remember { mutableStateOf(initialPayeeName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Target Investment UPI ID",
                style = LedgeKitTextStyles.Title3,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Stored locally on your phone for 1-tap daily self-transfer.",
                    style = LedgeKitTextStyles.Caption5
                )
                OutlinedTextField(
                    value = vpa,
                    onValueChange = { vpa = it },
                    label = { Text("Target UPI ID (VPA)") },
                    placeholder = { Text("yourname@okicici") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Account / Payee Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(vpa, name) },
                enabled = vpa.trim().contains("@")
            ) {
                Text("Save UPI ID")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun UpiTransferConfirmDialog(
    amountInr: Int,
    targetUpiId: String,
    onCopyUpi: () -> Unit,
    onConfirmSealed: () -> Unit,
    onDismiss: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Confirm ₹$amountInr Transfer",
                style = LedgeKitTextStyles.Title3,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Once your self-transfer of ₹$amountInr to $targetUpiId succeeds in GPay / PhonePe / Paytm, tap below to seal today in your 2027 Vault.",
                    style = LedgeKitTextStyles.Caption5,
                    color = cs.textSecondary
                )
                OutlinedButton(
                    onClick = onCopyUpi,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Copy $targetUpiId")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmSealed,
                colors = ButtonDefaults.buttonColors(containerColor = CoreColors.Green700)
            ) {
                Text("I Completed the Transfer — Seal Day")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Not Yet")
            }
        }
    )
}
