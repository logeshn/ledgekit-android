package com.ledgekit.app.ui.screens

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
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgekit.app.data.DailyReminderNotificationManager
import com.ledgekit.app.data.Hub2027Store
import com.ledgekit.app.data.PreferredUpiApp
import com.ledgekit.app.data.VaultDepositRecord
import com.ledgekit.app.ui.components.LedgeKitButton
import com.ledgekit.app.ui.components.LedgeKitButtonShape
import com.ledgekit.app.ui.components.LedgeKitButtonSize
import com.ledgekit.app.ui.components.LedgeKitButtonType
import com.ledgekit.app.ui.components.LedgeKitCard
import com.ledgekit.app.ui.components.LedgeKitHeroTitle
import com.ledgekit.app.ui.components.LedgeKitInputShape
import com.ledgekit.app.ui.components.LedgeKitModalDialog
import com.ledgekit.app.ui.components.LedgeKitNestedTile
import com.ledgekit.app.ui.components.LedgeKitProgressBar
import com.ledgekit.app.ui.components.ledgeKitOutlinedTextFieldColors
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitRadius
import com.ledgekit.app.ui.theme.LedgeKitSpacing
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

private const val DAYS_PER_WEEK = 7
private const val TARGET_DAYS_2027 = 365
private const val MAX_QUICK_SUGGESTIONS = 4
private val QUICK_SEED_AMOUNTS = listOf(185, 240, 310, 425, 195, 275, 360, 520)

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
    var preferredUpiApp by remember { mutableStateOf(Hub2027Store.getPreferredUpiApp(ctx)) }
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


    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.background)
            .navigationBarsPadding()
    ) {
        // Pinned flat LedgeKit header surface with crisp 1dp divider so scrolled cards never clip abruptly
        Surface(
            color = cs.surfacePrimary,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.statusBarsPadding()) {
                Hub2027TopBar(
                    hasUpiConfigured = targetUpiId.isNotBlank(),
                    onBack = onBack,
                    onOpenUpiSetup = { showUpiSetupDialog = true }
                )
                Hub2027TabRow(
                    selectedTab = selectedTab,
                    onSelectTab = { selectedTab = it }
                )
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(thickness = 1.dp, color = cs.borderPrimary)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                            preferredUpiApp = preferredUpiApp,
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
                                    launchExternalUpiApp(
                                        context = ctx,
                                        preferredApp = preferredUpiApp,
                                        upiId = targetUpiId,
                                        payeeName = targetPayeeName,
                                        amountInr = validAmount,
                                        note = "2027 Vault $todayKey"
                                    )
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
            initialPreferredApp = preferredUpiApp,
            onDismiss = { showUpiSetupDialog = false },
            onSave = { vpa, name, app ->
                Hub2027Store.saveTargetUpi(ctx, vpa, name)
                Hub2027Store.savePreferredUpiApp(ctx, app)
                targetUpiId = Hub2027Store.getTargetUpiId(ctx)
                targetPayeeName = Hub2027Store.getTargetPayeeName(ctx)
                preferredUpiApp = Hub2027Store.getPreferredUpiApp(ctx)
                showUpiSetupDialog = false
                Toast.makeText(ctx, "UPI settings saved (${app.shortLabel})", Toast.LENGTH_SHORT).show()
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
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Surface(
                shape = RoundedCornerShape(LedgeKitRadius.R12),
                color = cs.surfaceSecondary,
                border = BorderStroke(1.dp, cs.borderPrimary),
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(LedgeKitRadius.R12))
                    .clickable(onClick = onBack)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = cs.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Column {
                LedgeKitHeroTitle(
                    text = "2027 Hub",
                    style = LedgeKitTextStyles.Title2
                )
                Text(
                    text = "Blind Vault · Resolutions · Reminders",
                    style = LedgeKitTextStyles.Micro,
                    color = cs.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Surface(
            shape = CircleShape,
            color = if (hasUpiConfigured) cs.surfaceSuccessSubtle else cs.surfaceWarningSubtle,
            border = BorderStroke(
                1.dp,
                if (hasUpiConfigured) cs.borderSuccess.copy(alpha = 0.35f) else cs.borderWarning.copy(alpha = 0.35f)
            ),
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onOpenUpiSetup)
        ) {
            Text(
                text = if (hasUpiConfigured) "UPI Ready" else "Set UPI",
                style = LedgeKitTextStyles.ButtonXsm,
                color = if (hasUpiConfigured) cs.textSuccess else cs.textWarning,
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
        shape = RoundedCornerShape(LedgeKitRadius.R12),
        color = cs.surfaceSecondary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            tabs.forEachIndexed { idx, label ->
                val active = selectedTab == idx
                Surface(
                    shape = RoundedCornerShape(LedgeKitRadius.R8),
                    color = if (active) cs.surfacePrimary else cs.surfaceSecondary,
                    border = if (active) BorderStroke(1.dp, cs.borderPrimary) else null,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(LedgeKitRadius.R8))
                        .clickable { onSelectTab(idx) }
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            style = LedgeKitTextStyles.Caption3,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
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
    val cs = LedgeKitDesign.colors
    val daysDone = remember(deposits) { Hub2027Store.computeDaysDoneInYear(deposits) }
    val streak = remember(deposits, today) { Hub2027Store.computeCurrentStreak(deposits, today) }
    val progress = remember(deposits) { Hub2027Store.yearProgressFraction(deposits) }
    val unlockedTotal = remember(deposits, unlockMillis) {
        Hub2027Store.getUnlockedTotalInrOrNull(deposits, System.currentTimeMillis(), unlockMillis)
    }

    // Flat 1dp-bordered LedgeKit hero card (zero background gradients)
    LedgeKitCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = cs.textSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Blind Savings Vault",
                        style = LedgeKitTextStyles.Caption3,
                        fontWeight = FontWeight.Medium,
                        color = cs.textSecondary
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = cs.surfaceSecondary,
                    border = BorderStroke(1.dp, cs.borderPrimary)
                ) {
                    Text(
                        text = if (unlockedTotal == null) "Unlocks Jan 1, 2028" else "Vault Unlocked",
                        style = LedgeKitTextStyles.Micro,
                        color = cs.textSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (unlockedTotal == null) "₹ ••••••" else "₹$unlockedTotal",
                        style = LedgeKitTextStyles.Heading4,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.textPrimary
                    )
                    Text(
                        text = if (unlockedTotal == null) {
                            "Hidden all year — zero peeking allowed"
                        } else {
                            "2027 discipline unlocked"
                        },
                        style = LedgeKitTextStyles.Micro,
                        color = cs.textTertiary
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = if (depositedToday) cs.surfaceSuccessSubtle else cs.surfaceWarningSubtle,
                    border = BorderStroke(
                        1.dp,
                        if (depositedToday) cs.borderSuccess.copy(alpha = 0.35f) else cs.borderWarning.copy(alpha = 0.35f)
                    )
                ) {
                    Text(
                        text = if (depositedToday) "Sealed Today" else "Today Pending",
                        style = LedgeKitTextStyles.Micro,
                        fontWeight = FontWeight.SemiBold,
                        color = if (depositedToday) cs.textSuccess else cs.textWarning,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VaultHeroMiniStat(
                    label = "Days done",
                    value = "$daysDone / $TARGET_DAYS_2027",
                    sub = "${String.format(Locale.US, "%.1f", progress * 100f)}% of year",
                    modifier = Modifier.weight(1f)
                )
                VaultHeroMiniStat(
                    label = "Streak",
                    value = "$streak days",
                    sub = if (streak > 0) "Active run" else "Start today",
                    modifier = Modifier.weight(1f)
                )
                VaultHeroMiniStat(
                    label = "Unique rule",
                    value = "${deposits.size} locked",
                    sub = "No repeats",
                    modifier = Modifier.weight(1f)
                )
            }

            LedgeKitProgressBar(
                progress = if (daysDone > 0) progress.coerceAtLeast(0.03f) else 0f,
                color = cs.actionPrimary,
                trackColor = cs.surfaceSecondary,
                height = 6.dp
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
    val cs = LedgeKitDesign.colors
    LedgeKitNestedTile(
        parentRadius = LedgeKitRadius.R16,
        parentGap = LedgeKitSpacing.S75,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
            Text(
                text = label,
                style = LedgeKitTextStyles.MicroSm,
                color = cs.textTertiary
            )
            Text(
                text = value,
                style = LedgeKitTextStyles.Body4,
                fontWeight = FontWeight.SemiBold,
                color = cs.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sub,
                style = LedgeKitTextStyles.MicroSm,
                color = cs.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun VaultDailyDepositCard(
    today: LocalDate,
    targetUpiId: String,
    preferredUpiApp: PreferredUpiApp,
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
    val quickIdeas = remember(deposits) {
        val used = deposits.mapTo(HashSet()) { it.amountInr }
        QUICK_SEED_AMOUNTS.filter { it !in used }.take(MAX_QUICK_SUGGESTIONS)
    }

    LedgeKitCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp)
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
                        color = cs.textSecondary
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = if (depositedToday) cs.surfaceSuccessSubtle else cs.surfaceWarningSubtle,
                    border = BorderStroke(
                        1.dp,
                        if (depositedToday) cs.borderSuccess.copy(alpha = 0.35f) else cs.borderWarning.copy(alpha = 0.35f)
                    )
                ) {
                    Text(
                        text = if (depositedToday) "Done" else "Mandatory",
                        style = LedgeKitTextStyles.Micro,
                        fontWeight = FontWeight.SemiBold,
                        color = if (depositedToday) cs.textSuccess else cs.textWarning,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            LedgeKitNestedTile(
                parentRadius = LedgeKitRadius.R16,
                parentGap = LedgeKitSpacing.S75,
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
                            text = "Target UPI · via ${preferredUpiApp.shortLabel}",
                            style = LedgeKitTextStyles.MicroSm,
                            color = cs.textTertiary
                        )
                        Text(
                            text = targetUpiId.ifBlank { "Not configured yet" },
                            style = LedgeKitTextStyles.Caption3,
                            fontWeight = FontWeight.Medium,
                            color = cs.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(
                        onClick = onOpenUpiSetup,
                        shape = LedgeKitButtonShape,
                        colors = ledgeKitTextButtonColors()
                    ) {
                        Text(
                            text = if (targetUpiId.isBlank()) "Set UPI" else "Edit",
                            style = LedgeKitTextStyles.ButtonXsm
                        )
                    }
                }
            }

            OutlinedTextField(
                value = amountInput,
                onValueChange = onAmountChange,
                enabled = !depositedToday,
                isError = duplicateRecord != null,
                label = {
                    Text(
                        text = "Today's unique amount (₹)",
                        style = LedgeKitTextStyles.Caption4
                    )
                },
                placeholder = {
                    Text(
                        text = "e.g., 185, 240, 310",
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
                shape = LedgeKitInputShape,
                colors = ledgeKitOutlinedTextFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )

            VaultDepositFeedbackSection(
                depositedToday = depositedToday,
                parsedAmount = parsedAmount,
                duplicateRecord = duplicateRecord,
                suggestions = suggestions,
                quickIdeas = quickIdeas,
                onSelectAmount = { onAmountChange(it.toString()) }
            )

            val canPay = !depositedToday && parsedAmount != null && parsedAmount > 0 && duplicateRecord == null
            LedgeKitButton(
                text = when {
                    depositedToday -> "Today's Vault Deposit Sealed ✓"
                    duplicateRecord != null -> "Amount already used — pick another"
                    canPay && preferredUpiApp.usesCopyAndOpenLauncher -> "Copy UPI & Open ${preferredUpiApp.shortLabel} (₹$parsedAmount)"
                    canPay -> "Pay ₹$parsedAmount via ${preferredUpiApp.shortLabel} & Seal Day"
                    else -> "Enter a unique amount to pay via UPI"
                },
                onClick = { if (parsedAmount != null) onStartUpiTransfer(parsedAmount) },
                enabled = canPay,
                type = LedgeKitButtonType.Primary,
                size = LedgeKitButtonSize.Md,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun VaultDepositFeedbackSection(
    depositedToday: Boolean,
    parsedAmount: Int?,
    duplicateRecord: VaultDepositRecord?,
    suggestions: List<Int>,
    quickIdeas: List<Int>,
    onSelectAmount: (Int) -> Unit
) {
    val cs = LedgeKitDesign.colors
    if (duplicateRecord != null && parsedAmount != null) {
        Surface(
            shape = RoundedCornerShape(LedgeKitRadius.R12),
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
                        text = "₹$parsedAmount was already deposited on ${Hub2027Store.formatDayKeyForDisplay(duplicateRecord.dayKey)}",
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
                                .clickable { onSelectAmount(suggested) }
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
            shape = RoundedCornerShape(LedgeKitRadius.R12),
            color = cs.surfaceSuccessSubtle,
            border = BorderStroke(1.dp, cs.borderSuccess.copy(alpha = 0.35f)),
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
                    text = "₹$parsedAmount is unused and ready to seal",
                    style = LedgeKitTextStyles.Caption3,
                    color = cs.textSuccess
                )
            }
        }
    } else if (!depositedToday && quickIdeas.isNotEmpty()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Unused:",
                style = LedgeKitTextStyles.MicroSm,
                color = cs.textTertiary
            )
            quickIdeas.forEach { amt ->
                Surface(
                    shape = CircleShape,
                    color = cs.surfaceSecondary,
                    border = BorderStroke(1.dp, cs.borderPrimary),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onSelectAmount(amt) }
                ) {
                    Text(
                        text = "₹$amt",
                        style = LedgeKitTextStyles.Micro,
                        fontWeight = FontWeight.Medium,
                        color = cs.textPrimary,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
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
    var ym by remember(today) { mutableStateOf(YearMonth.from(today)) }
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

    LedgeKitCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = cs.surfaceSuccessSubtle,
                        border = BorderStroke(1.dp, cs.borderSuccess.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = "$monthDoneCount done",
                            style = LedgeKitTextStyles.MicroSm,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.textSuccess,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    CalendarMonthNavButton(
                        icon = Icons.Default.ChevronLeft,
                        contentDescription = "Previous month",
                        onClick = { ym = ym.minusMonths(1) }
                    )
                    CalendarMonthNavButton(
                        icon = Icons.Default.ChevronRight,
                        contentDescription = "Next month",
                        onClick = { ym = ym.plusMonths(1) }
                    )
                }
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
                                    shape = RoundedCornerShape(LedgeKitRadius.R8),
                                    color = when {
                                        isDone -> cs.surfaceSuccessSubtle
                                        isToday -> cs.surfacePrimarySubtle
                                        else -> cs.surfaceSecondary
                                    },
                                    border = when {
                                        isToday -> BorderStroke(1.5.dp, cs.actionPrimary)
                                        isDone -> BorderStroke(1.dp, cs.borderSuccess.copy(alpha = 0.35f))
                                        else -> BorderStroke(1.dp, cs.borderPrimary)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(32.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = if (isDone) "✓" else "$dayNum",
                                            style = LedgeKitTextStyles.Caption3,
                                            fontWeight = if (isDone || isToday) FontWeight.SemiBold else FontWeight.Normal,
                                            color = when {
                                                isDone -> cs.textSuccess
                                                isToday -> cs.actionPrimary
                                                else -> cs.textSecondary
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
private fun CalendarMonthNavButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    val cs = LedgeKitDesign.colors
    Surface(
        shape = RoundedCornerShape(LedgeKitRadius.R8),
        color = cs.surfaceSecondary,
        border = BorderStroke(1.dp, cs.borderPrimary),
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(LedgeKitRadius.R8))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = cs.textPrimary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun TargetUpiSetupDialog(
    initialUpiId: String,
    initialPayeeName: String,
    initialPreferredApp: PreferredUpiApp,
    onDismiss: () -> Unit,
    onSave: (String, String, PreferredUpiApp) -> Unit
) {
    val cs = LedgeKitDesign.colors
    var vpa by remember { mutableStateOf(initialUpiId) }
    var name by remember { mutableStateOf(initialPayeeName) }
    var selectedApp by remember { mutableStateOf(initialPreferredApp) }

    LedgeKitModalDialog(
        onDismissRequest = onDismiss,
        title = { Text("Target Investment UPI ID") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Stored locally on your phone. Paytm is set as default to push payments directly to the Paytm app.",
                    style = LedgeKitTextStyles.Caption5
                )
                OutlinedTextField(
                    value = vpa,
                    onValueChange = { vpa = it },
                    label = { Text("Target UPI ID (VPA)") },
                    placeholder = { Text("yourname@okicici") },
                    singleLine = true,
                    shape = LedgeKitInputShape,
                    colors = ledgeKitOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Account / Payee Label") },
                    singleLine = true,
                    shape = LedgeKitInputShape,
                    colors = ledgeKitOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Preferred UPI App",
                    style = LedgeKitTextStyles.Micro,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.textSecondary
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PreferredUpiApp.entries.forEach { app ->
                        val active = selectedApp == app
                        Surface(
                            shape = RoundedCornerShape(LedgeKitRadius.R12),
                            color = if (active) cs.surfacePrimarySubtle else cs.surfaceSecondary,
                            border = BorderStroke(
                                1.dp,
                                if (active) cs.actionPrimary else cs.borderPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(LedgeKitRadius.R12))
                                .clickable { selectedApp = app }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = app.displayName,
                                    style = LedgeKitTextStyles.Caption3,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (active) cs.actionPrimary else cs.textPrimary
                                )
                                if (active) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = cs.actionPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            LedgeKitButton(
                text = "Save UPI Settings",
                onClick = { onSave(vpa, name, selectedApp) },
                enabled = vpa.trim().contains("@"),
                type = LedgeKitButtonType.Primary,
                size = LedgeKitButtonSize.Sm
            )
        },
        dismissButton = {
            LedgeKitButton(
                text = "Cancel",
                onClick = onDismiss,
                type = LedgeKitButtonType.Tertiary,
                size = LedgeKitButtonSize.Sm
            )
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
    LedgeKitModalDialog(
        onDismissRequest = onDismiss,
        title = { Text("Confirm ₹$amountInr Transfer") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Once your self-transfer of ₹$amountInr to $targetUpiId succeeds in GPay / PhonePe / Paytm, tap Seal Today to lock it into your 2027 Vault.",
                    style = LedgeKitTextStyles.Caption5
                )
                LedgeKitButton(
                    text = "Copy $targetUpiId",
                    onClick = onCopyUpi,
                    type = LedgeKitButtonType.Secondary,
                    size = LedgeKitButtonSize.Sm,
                    leadingIcon = Icons.Default.ContentCopy,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmSealed,
                shape = LedgeKitButtonShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CoreColors.Green700,
                    contentColor = CoreColors.Grayscale00
                )
            ) {
                Text("Seal Today", style = LedgeKitTextStyles.ButtonSm)
            }
        },
        dismissButton = {
            LedgeKitButton(
                text = "Not Yet",
                onClick = onDismiss,
                type = LedgeKitButtonType.Tertiary,
                size = LedgeKitButtonSize.Sm
            )
        }
    )
}

private fun launchExternalUpiApp(
    context: Context,
    preferredApp: PreferredUpiApp,
    upiId: String,
    payeeName: String,
    amountInr: Int,
    note: String
) {
    if (preferredApp.usesCopyAndOpenLauncher) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("Target UPI ID", upiId))
        val launchIntent = preferredApp.packageName?.let {
            context.packageManager.getLaunchIntentForPackage(it)
        }
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            Toast.makeText(
                context,
                "Copied $upiId · Pay ₹$amountInr in ${preferredApp.shortLabel}",
                Toast.LENGTH_LONG
            ).show()
            context.startActivity(launchIntent)
        } else {
            Toast.makeText(
                context,
                "${preferredApp.shortLabel} not installed. $upiId copied to clipboard.",
                Toast.LENGTH_LONG
            ).show()
        }
        return
    }

    val uri = Uri.parse(
        Hub2027Store.buildUpiPaymentUri(
            vpa = upiId,
            payeeName = payeeName,
            amountInr = amountInr,
            note = note
        )
    )
    val baseIntent = Intent(Intent.ACTION_VIEW, uri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    val targetPkg = preferredApp.packageName
    if (targetPkg != null) {
        val targeted = Intent(baseIntent).setPackage(targetPkg)
        if (targeted.resolveActivity(context.packageManager) != null) {
            context.startActivity(targeted)
            return
        }
        val fallbackApp = if (preferredApp == PreferredUpiApp.PAYTM) {
            PreferredUpiApp.BHIM
        } else {
            PreferredUpiApp.PAYTM
        }
        val fallbackTargeted = fallbackApp.packageName?.let { Intent(baseIntent).setPackage(it) }
        if (fallbackTargeted != null && fallbackTargeted.resolveActivity(context.packageManager) != null) {
            Toast.makeText(
                context,
                "${preferredApp.shortLabel} not found — opening ${fallbackApp.shortLabel}.",
                Toast.LENGTH_SHORT
            ).show()
            context.startActivity(fallbackTargeted)
            return
        }
    }

    val chooser = Intent.createChooser(baseIntent, "Pay ₹$amountInr via UPI").apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching {
        context.startActivity(chooser)
    }.onFailure {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("Target UPI ID", upiId))
        Toast.makeText(
            context,
            "No UPI app found. Copied $upiId to clipboard.",
            Toast.LENGTH_LONG
        ).show()
    }
}
