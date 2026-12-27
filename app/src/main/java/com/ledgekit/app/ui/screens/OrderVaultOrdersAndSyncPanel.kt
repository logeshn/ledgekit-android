package com.ledgekit.app.ui.screens

import com.ledgekit.app.ui.components.ledgeKitOutlinedTextFieldColors

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.OrderVaultStore
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.VaultOrder
import com.ledgekit.app.data.VaultPlatform
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.ui.components.formatDateWithYear
import com.ledgekit.app.ui.components.formatINR
import com.ledgekit.app.ui.theme.D3Colors
import androidx.compose.animation.animateContentSize
import com.ledgekit.app.ui.components.TactileAnimatedBreakdownBar
import com.ledgekit.app.ui.components.TactileCircularProgressRing
import com.ledgekit.app.ui.components.TactileDotMatrixProgressBar
import com.ledgekit.app.ui.components.TactileSegmentedDotRow
import com.ledgekit.app.ui.components.TactileTimelineStep
import com.ledgekit.app.ui.components.TactileTimelineStepState
import com.ledgekit.app.ui.components.TactileVelocityTokens
import com.ledgekit.app.ui.components.TactileVerticalStatusTimeline
import com.ledgekit.app.ui.components.d3SpringPress
import com.ledgekit.app.ui.theme.D3SpringPreset
import com.ledgekit.app.ui.theme.D3Springs
import com.ledgekit.app.ui.theme.CoreColors
import com.ledgekit.app.ui.theme.LedgeKitContrastColors
import com.ledgekit.app.ui.theme.LedgeKitBrandColors
import com.ledgekit.app.ui.theme.LedgeKitDesign
import com.ledgekit.app.ui.theme.LedgeKitTextStyles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId
import java.time.ZonedDateTime
import com.ledgekit.app.ui.components.ledgeKitOutlinedButtonColors
import com.ledgekit.app.ui.components.ledgeKitTextButtonColors
import com.ledgekit.app.ui.components.LedgeKitButtonShape
import com.ledgekit.app.ui.components.ledgeKitCheckboxColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OrderVaultOrdersAndSyncPanel(
    context: Context,
    orders: List<VaultOrder>,
    existingTransactions: List<TransactionEntity>,
    wallets: List<WalletEntity>,
    expenseCategories: List<CategoryEntity>,
    syncWalletId: Long?,
    syncCategoryId: Long?,
    smartCategoryEnabled: Boolean,
    syncStartDateMillis: Long,
    includeAllOlder: Boolean,
    autoSyncEnabled: Boolean,
    syncedIds: Set<String>,
    onSyncedIdsChange: (Set<String>) -> Unit,
    selectedOrderIds: Set<String>,
    onSelectedOrderIdsChange: (Set<String>) -> Unit,
    isOrderMissingFromLedger: (VaultOrder) -> Boolean,
    isOrderInSyncRange: (VaultOrder) -> Boolean,
    onImportToLedger: (orders: List<VaultOrder>, walletId: Long?, categoryId: Long?, autoTriggered: Boolean) -> Unit,
    onAutoReconcileOldRecords: (orders: List<VaultOrder>, onDone: (Int, Int) -> Unit) -> Unit,
    onUpdateNotesByDateAndAmount: (orders: List<VaultOrder>, onDone: (Int) -> Unit) -> Unit = { _, _ -> },
    onRepairSyncedData: () -> Unit,
    onShowSyncControls: () -> Unit,
    onShowOrdersSyncWalkthrough: () -> Unit,
    onShowConfirmRepairSynced: () -> Unit,
    onShowConfirmRemoveSynced: () -> Unit,
    onShowConfirmClearVault: () -> Unit,
    onDownloadCsv: (String) -> Unit,
    onDownloadJson: (String) -> Unit,
    vaultScope: CoroutineScope
) {
    var filterPlatform by rememberSaveable { mutableStateOf("ALL") }
    var syncStatusFilter by rememberSaveable { mutableStateOf("ALL") } // ALL, UNSYNCED, SYNCED
    var sortModeName by rememberSaveable { mutableStateOf(VaultSortMode.DATE_DESC.name) }
    val sortMode = remember(sortModeName) {
        VaultSortMode.entries.firstOrNull { it.name == sortModeName } ?: VaultSortMode.DATE_DESC
    }
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val filteredOrders = remember(orders, filterPlatform, syncStatusFilter, searchQuery, sortMode, existingTransactions, syncedIds) {
        val q = searchQuery.trim().lowercase()
        val filtered = orders.filter { o ->
            val pOk = when (filterPlatform) {
                "ALL" -> true
                "Instamart" -> o.platform.contains("Instamart", ignoreCase = true)
                "Swiggy" -> o.platform.equals("Swiggy", ignoreCase = true)
                else -> o.platform.startsWith(filterPlatform, ignoreCase = true)
            }
            val sOk = when (syncStatusFilter) {
                "UNSYNCED" -> isOrderMissingFromLedger(o)
                "SYNCED" -> !isOrderMissingFromLedger(o)
                else -> true
            }
            val qOk = q.isEmpty() || Money.relaxedSearchMatches(q, o.platform, o.restaurant, o.itemsSummary, o.district)
            pOk && sOk && qOk
        }
        when (sortMode) {
            VaultSortMode.DATE_DESC -> filtered.sortedByDescending { it.dateMillis }
            VaultSortMode.DATE_ASC -> filtered.sortedBy { it.dateMillis }
            VaultSortMode.AMOUNT_DESC -> filtered.sortedByDescending { it.amount }
            VaultSortMode.AMOUNT_ASC -> filtered.sortedBy { it.amount }
        }
    }
    val totalSpend = remember(filteredOrders) { Money.fromPaise(filteredOrders.sumOf { Money.toPaise(it.amount) }) }
    val avgOrder = if (filteredOrders.isNotEmpty()) totalSpend / filteredOrders.size else 0.0
    val byPlatform = remember(orders) {
        orders.groupBy { it.platform }
            .map { (p, list) -> Triple(p, list.size, Money.fromPaise(list.sumOf { Money.toPaise(it.amount) })) }
            .sortedByDescending { it.third }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(2f)
            .background(LedgeKitDesign.colors.background),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            val activeWalletLabel = wallets.firstOrNull { it.id == syncWalletId }?.name ?: "Default Wallet"
            val activeCatLabel = if (smartCategoryEnabled) "Smart Auto-Category" else (expenseCategories.firstOrNull { it.id == syncCategoryId }?.name ?: "Food")
            val filteredUnsynced = filteredOrders.filter { o ->
                !OrderVaultStore.isOrderCancelledOrFailed(o) && isOrderInSyncRange(o) && isOrderMissingFromLedger(o)
            }
            val chosenOrders = if (selectedOrderIds.isNotEmpty()) {
                orders.filter { it.id in selectedOrderIds && isOrderMissingFromLedger(it) }
            } else {
                filteredUnsynced
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Tactile Sky-Blue OrderVault Sync Hero Card with live Circular Progress Ring
                val eligibleOrders = remember(orders, existingTransactions, syncStartDateMillis, includeAllOlder) {
                    orders.filter { !OrderVaultStore.isOrderCancelledOrFailed(it) && isOrderInSyncRange(it) }
                }
                val syncedEligibleCount = remember(eligibleOrders, existingTransactions, syncedIds) {
                    eligibleOrders.count { !isOrderMissingFromLedger(it) }
                }
                val syncRatio = if (eligibleOrders.isNotEmpty()) {
                    (syncedEligibleCount.toFloat() / eligibleOrders.size.toFloat()).coerceIn(0f, 1f)
                } else 1f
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
                            .animateContentSize(D3Springs.spec(D3SpringPreset.SETTLE))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = "LEDGER SYNC STATUS",
                                    color = heroMuted,
                                    fontSize = LedgeKitTextStyles.MicroSm.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "$syncedEligibleCount of ${eligibleOrders.size} synced",
                                    color = heroInk,
                                    fontSize = LedgeKitTextStyles.Title2.fontSize,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "$activeWalletLabel • $activeCatLabel",
                                    color = heroMuted,
                                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (byPlatform.isNotEmpty()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(top = 2.dp)
                                    ) {
                                        TactileSegmentedDotRow(
                                            filledCount = byPlatform.size,
                                            totalCount = 4,
                                            filledColor = TactileVelocityTokens.royalBlueCta,
                                            emptyBorderColor = heroMuted.copy(alpha = 0.45f),
                                            dotSize = 8.dp
                                        )
                                        Text(
                                            text = "${byPlatform.size} ${if (byPlatform.size == 1) "platform" else "platforms"}",
                                            color = heroMuted,
                                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                            TactileCircularProgressRing(
                                progress = syncRatio,
                                size = 60.dp,
                                strokeWidth = 5.5.dp,
                                activeColor = if (syncRatio >= 0.99f) CoreColors.Green500 else TactileVelocityTokens.royalBlueCta,
                                trackColor = TactileVelocityTokens.limeMeterTrack(),
                                labelColor = heroInk
                            )
                        }

                        TactileDotMatrixProgressBar(
                            progress = syncRatio,
                            activeColor = if (syncRatio >= 0.99f) CoreColors.Green500 else TactileVelocityTokens.royalBlueCta
                        )

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = TactileVelocityTokens.skyInnerCardBg(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = (if (includeAllOlder) "All older data" else "From ${DateTimeFormatters.formatDayMonthYear(syncStartDateMillis)}") +
                                        if (autoSyncEnabled) " • Auto ON" else " • Manual",
                                    color = LedgeKitDesign.colors.textSecondary,
                                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = TactileVelocityTokens.pastelGreenBg(),
                                        modifier = Modifier.d3SpringPress(pressedScale = 0.94f) { onShowOrdersSyncWalkthrough() }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(Icons.Default.Info, contentDescription = "Guide", tint = TactileVelocityTokens.pastelGreenText(), modifier = Modifier.size(13.dp))
                                            Text("Guide", fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = FontWeight.SemiBold, color = TactileVelocityTokens.pastelGreenText())
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = TactileVelocityTokens.pastelBlueBg(),
                                        modifier = Modifier.d3SpringPress(pressedScale = 0.94f) { onShowSyncControls() }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(Icons.Default.Tune, contentDescription = "Controls", tint = TactileVelocityTokens.pastelBlueText(), modifier = Modifier.size(13.dp))
                                            Text("Controls", fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = FontWeight.SemiBold, color = TactileVelocityTokens.pastelBlueText())
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Live Animated Sync Pipeline Timeline
                val pendingSyncCount = (eligibleOrders.size - syncedEligibleCount).coerceAtLeast(0)
                TactileVerticalStatusTimeline(
                    steps = listOf(
                        TactileTimelineStep(
                            title = "Orders captured",
                            subtitle = "${orders.size} orders across ${byPlatform.size.coerceAtLeast(1)} ${if (byPlatform.size == 1) "platform" else "platforms"}",
                            state = if (orders.isNotEmpty()) TactileTimelineStepState.COMPLETED else TactileTimelineStepState.ACTIVE
                        ),
                        TactileTimelineStep(
                            title = "Duplicates & cancelled filtered",
                            subtitle = "${eligibleOrders.size} eligible orders ready for ledger",
                            state = if (eligibleOrders.isNotEmpty()) TactileTimelineStepState.COMPLETED else TactileTimelineStepState.PENDING
                        ),
                        TactileTimelineStep(
                            title = "Ledger sync status",
                            subtitle = if (pendingSyncCount == 0 && eligibleOrders.isNotEmpty()) {
                                "All $syncedEligibleCount eligible orders synced"
                            } else {
                                "$syncedEligibleCount synced • $pendingSyncCount awaiting review"
                            },
                            state = if (pendingSyncCount == 0 && eligibleOrders.isNotEmpty()) {
                                TactileTimelineStepState.COMPLETED
                            } else {
                                TactileTimelineStepState.ACTIVE
                            }
                        )
                    )
                )

                // Staggered Platform Share Breakdown Bars
                if (byPlatform.size > 1) {
                    val maxPlatSpend = byPlatform.maxOfOrNull { it.third }?.coerceAtLeast(1.0) ?: 1.0
                    val platPalette = listOf(LedgeKitBrandColors.SwiggyOrange, LedgeKitBrandColors.ZomatoRed, CoreColors.Green500, CoreColors.Yellow500)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = LedgeKitDesign.colors.surfacePrimary,
                        border = BorderStroke(1.dp, LedgeKitDesign.colors.borderPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Spend by Platform",
                                color = LedgeKitDesign.colors.textPrimary,
                                fontSize = LedgeKitTextStyles.Body6.fontSize,
                                fontWeight = FontWeight.SemiBold
                            )
                            byPlatform.take(4).forEachIndexed { idx, (plat, cnt, spend) ->
                                TactileAnimatedBreakdownBar(
                                    label = "$plat ($cnt)",
                                    valueText = formatINR(spend),
                                    fraction = (spend / maxPlatSpend).toFloat(),
                                    barColor = platPalette[idx % platPalette.size],
                                    staggerIndex = idx
                                )
                            }
                        }
                    }
                }

                // Primary Sync Button (syncs selected orders, or all unsynced in current filter)
                val olderExcludedCount = filteredOrders.count { o ->
                    !OrderVaultStore.isOrderCancelledOrFailed(o) && !isOrderInSyncRange(o) && isOrderMissingFromLedger(o)
                }
                Button(
                    onClick = {
                        if (chosenOrders.isNotEmpty()) {
                            onSelectedOrderIdsChange(selectedOrderIds - chosenOrders.map { it.id }.toSet())
                            onImportToLedger(chosenOrders, syncWalletId, if (smartCategoryEnabled) null else syncCategoryId, false)
                            onSyncedIdsChange(OrderVaultStore.getSyncedOrderIds(context))
                        }
                    },
                    enabled = chosenOrders.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = CoreColors.Green500, contentColor = LedgeKitContrastColors.OnBrightGreen),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(44.dp)
                ) {
                    Icon(
                        imageVector = if (chosenOrders.isEmpty()) Icons.Default.CheckCircle else Icons.Default.Sync,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = when {
                            selectedOrderIds.isNotEmpty() && chosenOrders.isNotEmpty() ->
                                "Sync Selected (${chosenOrders.size}) to $activeWalletLabel"
                            chosenOrders.isNotEmpty() ->
                                "Sync ${chosenOrders.size} New to $activeWalletLabel"
                            olderExcludedCount > 0 ->
                                "Synced in Date Range ($olderExcludedCount older in Controls)"
                            else -> "All Visible Orders Synced"
                        },
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // One-tap Repair & Clean Re-sync buttons for already synced ledger data
                val syncedInLedgerCount = remember(existingTransactions) {
                    existingTransactions.count { OrderVaultStore.isOrderVaultSyncedTx(it) }
                }

                // One-click insert for all unsynced OrderVault records from the last 2 years
                val twoYearsCutoffMillis = remember {
                    ZonedDateTime.now(ZoneId.systemDefault()).minusYears(2).toInstant().toEpochMilli()
                }
                val unsyncedLast2Years = remember(filteredOrders, existingTransactions, twoYearsCutoffMillis) {
                    filteredOrders.filter { o ->
                        !OrderVaultStore.isOrderCancelledOrFailed(o) &&
                            o.hasValidDate &&
                            o.dateMillis >= twoYearsCutoffMillis &&
                            isOrderMissingFromLedger(o)
                    }
                }
                FilledTonalButton(
                    onClick = {
                        if (unsyncedLast2Years.isNotEmpty()) {
                            onSelectedOrderIdsChange(selectedOrderIds - unsyncedLast2Years.map { it.id }.toSet())
                            onImportToLedger(
                                unsyncedLast2Years,
                                syncWalletId,
                                if (smartCategoryEnabled) null else syncCategoryId,
                                false
                            )
                            onSyncedIdsChange(OrderVaultStore.getSyncedOrderIds(context))
                        }
                    },
                    enabled = unsyncedLast2Years.isNotEmpty(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(40.dp)
                ) {
                    Icon(
                        imageVector = if (unsyncedLast2Years.isEmpty()) Icons.Default.CheckCircle else Icons.Default.CloudDownload,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (unsyncedLast2Years.isNotEmpty()) {
                            "Insert Last 2 Years (${unsyncedLast2Years.size}) to $activeWalletLabel"
                        } else {
                            "Last 2 Years Already Synced"
                        },
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // One-click Fix & Insert for data OLDER than 2 years (< twoYearsCutoffMillis)
                val unsyncedOlderThan2Years = remember(filteredOrders, existingTransactions, twoYearsCutoffMillis) {
                    filteredOrders.filter { o ->
                        !OrderVaultStore.isOrderCancelledOrFailed(o) &&
                            o.hasValidDate &&
                            o.dateMillis < twoYearsCutoffMillis &&
                            isOrderMissingFromLedger(o)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = {
                            if (unsyncedOlderThan2Years.isNotEmpty()) {
                                onAutoReconcileOldRecords(unsyncedOlderThan2Years) { updated, remaining ->
                                    onSyncedIdsChange(OrderVaultStore.getSyncedOrderIds(context))
                                    onRepairSyncedData()
                                    Toast.makeText(
                                        context,
                                        "Fixed & matched $updated records older than 2 years. $remaining still unmatched.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        },
                        enabled = unsyncedOlderThan2Years.isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = LedgeKitDesign.colors.surfaceSecondary,
                            contentColor = CoreColors.Primary400
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f).height(40.dp)
                    ) {
                        Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (unsyncedOlderThan2Years.isNotEmpty()) {
                                "Fix 2+ Yr Old (${unsyncedOlderThan2Years.size})"
                            } else {
                                "2+ Yr Old Matched"
                            },
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            if (unsyncedOlderThan2Years.isNotEmpty()) {
                                onSelectedOrderIdsChange(selectedOrderIds - unsyncedOlderThan2Years.map { it.id }.toSet())
                                onImportToLedger(
                                    unsyncedOlderThan2Years,
                                    syncWalletId,
                                    if (smartCategoryEnabled) null else syncCategoryId,
                                    false
                                )
                                onSyncedIdsChange(OrderVaultStore.getSyncedOrderIds(context))
                            }
                        },
                        enabled = unsyncedOlderThan2Years.isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f).height(40.dp)
                    ) {
                        Icon(
                            imageVector = if (unsyncedOlderThan2Years.isEmpty()) Icons.Default.CheckCircle else Icons.Default.CloudDownload,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (unsyncedOlderThan2Years.isNotEmpty()) {
                                "Insert 2+ Yr Old (${unsyncedOlderThan2Years.size})"
                            } else {
                                "2+ Yr Old Synced"
                            },
                            fontSize = LedgeKitTextStyles.Micro.fontSize,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }


                val noteUpdateCandidatesCount = remember(orders, existingTransactions, expenseCategories) {
                    OrderVaultStore.planNoteUpdatesByDateAndAmount(
                        vaultOrders = orders,
                        existingTransactions = existingTransactions,
                        categories = expenseCategories
                    ).size
                }
                FilledTonalButton(
                    onClick = {
                        onUpdateNotesByDateAndAmount(orders) { updatedCount ->
                            onSyncedIdsChange(OrderVaultStore.getSyncedOrderIds(context))
                            val msg = if (updatedCount > 0) {
                                "Updated notes on $updatedCount matching transaction(s)"
                            } else {
                                "All date + amount matched transactions already have OrderVault notes"
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                        }
                    },
                    enabled = noteUpdateCandidatesCount > 0,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = LedgeKitDesign.colors.surfaceSecondary,
                        contentColor = LedgeKitDesign.colors.actionPrimary
                    ),
                    modifier = Modifier.fillMaxWidth().height(40.dp)
                ) {
                    Icon(
                        imageVector = if (noteUpdateCandidatesCount > 0) Icons.Default.EditNote else Icons.Default.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (noteUpdateCandidatesCount > 0) {
                            "Update Notes by Date + Amount ($noteUpdateCandidatesCount)"
                        } else {
                            "Matched Notes Up to Date"
                        },
                        fontSize = LedgeKitTextStyles.Caption5.fontSize,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (syncedInLedgerCount > 0) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = {
                                onShowConfirmRepairSynced()
                                onSyncedIdsChange(emptySet())
                            },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f).height(38.dp)
                        ) {
                            Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Fix Synced ($syncedInLedgerCount)", fontSize = LedgeKitTextStyles.Micro.fontSize, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onShowConfirmRemoveSynced() },
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f).height(38.dp),
                            colors = ledgeKitOutlinedButtonColors()
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, tint = LedgeKitDesign.colors.textError, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Undo Synced", fontSize = LedgeKitTextStyles.Micro.fontSize, color = LedgeKitDesign.colors.textError, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }

                // Selection helper row (Select All / Clear) when there are unsynced orders
                if (filteredUnsynced.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (selectedOrderIds.isEmpty()) "Tap orders below to pick specific ones"
                            else "${selectedOrderIds.size} selected",
                            color = LedgeKitDesign.colors.textSecondary,
                            fontSize = LedgeKitTextStyles.Micro.fontSize
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(
                                onClick = { onSelectedOrderIdsChange(filteredUnsynced.map { it.id }.toSet()) },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier.height(26.dp),
                                colors = ledgeKitTextButtonColors(),
                                shape = LedgeKitButtonShape
                            ) {
                                Text("Select All (${filteredUnsynced.size})", fontSize = LedgeKitTextStyles.Micro.fontSize)
                            }
                            if (selectedOrderIds.isNotEmpty()) {
                                TextButton(
                                    onClick = { onSelectedOrderIdsChange(emptySet()) },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    modifier = Modifier.height(26.dp),
                                    colors = ledgeKitTextButtonColors(),
                                    shape = LedgeKitButtonShape
                                ) {
                                    Text("Clear", fontSize = LedgeKitTextStyles.Micro.fontSize, color = LedgeKitDesign.colors.textError)
                                }
                            }
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = {
                            val snapshot = filteredOrders.toList()
                            vaultScope.launch {
                                val csv = withContext(Dispatchers.IO) { OrderVaultStore.exportCsv(snapshot) }
                                onDownloadCsv(csv)
                            }
                        },
                        enabled = filteredOrders.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("CSV", fontSize = LedgeKitTextStyles.Caption5.fontSize)
                    }
                    FilledTonalButton(
                        onClick = {
                            val snapshot = filteredOrders.toList()
                            vaultScope.launch {
                                val json = withContext(Dispatchers.IO) { OrderVaultStore.exportJson(snapshot) }
                                onDownloadJson(json)
                            }
                        },
                        enabled = filteredOrders.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("JSON", fontSize = LedgeKitTextStyles.Caption5.fontSize)
                    }
                    OutlinedButton(
                        onClick = { onShowConfirmClearVault() },
                        enabled = orders.isNotEmpty(),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        colors = ledgeKitOutlinedButtonColors(),
                        shape = LedgeKitButtonShape
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Clear", tint = LedgeKitDesign.colors.textError, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = LedgeKitDesign.colors.surfacePrimary,
                    border = BorderStroke(0.8.dp, LedgeKitDesign.colors.borderPrimary),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Total Spend", color = LedgeKitDesign.colors.textSecondary, fontSize = LedgeKitTextStyles.Micro.fontSize)
                        Text(formatINR(totalSpend), color = LedgeKitDesign.colors.textError, fontSize = LedgeKitTextStyles.Title2.fontSize, fontWeight = FontWeight.SemiBold)
                        Text("${filteredOrders.size} orders", color = LedgeKitDesign.colors.textSecondary, fontSize = LedgeKitTextStyles.Micro.fontSize)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = LedgeKitDesign.colors.surfacePrimary,
                    border = BorderStroke(0.8.dp, LedgeKitDesign.colors.borderPrimary),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Avg Order", color = LedgeKitDesign.colors.textSecondary, fontSize = LedgeKitTextStyles.Micro.fontSize)
                        Text(formatINR(avgOrder), color = D3Colors.SignalBright, fontSize = LedgeKitTextStyles.Title2.fontSize, fontWeight = FontWeight.SemiBold)
                        Text("${byPlatform.size} platforms", color = LedgeKitDesign.colors.textSecondary, fontSize = LedgeKitTextStyles.Micro.fontSize)
                    }
                }
            }
        }

        if (byPlatform.isNotEmpty()) {
            item {
                val grandTot = Money.fromPaise(orders.sumOf { Money.toPaise(it.amount) }).coerceAtLeast(1.0)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = LedgeKitDesign.colors.surfacePrimary,
                    border = BorderStroke(0.8.dp, LedgeKitDesign.colors.borderPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Spend by Platform", color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Body6.fontSize, fontWeight = FontWeight.SemiBold)
                        byPlatform.forEach { (plat, cnt, sum) ->
                            val frac = (sum / grandTot).toFloat().coerceIn(0.03f, 1f)
                            val pAccent = Color(
                                when {
                                    plat.contains("Instamart", ignoreCase = true) -> 0xFFFB923C
                                    else -> VaultPlatform.entries.firstOrNull { plat.startsWith(it.label, ignoreCase = true) }?.accentHex ?: 0xFF6366F1
                                }
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("$plat ($cnt)", color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.Medium)
                                    Text(formatINR(sum), color = LedgeKitDesign.colors.textPrimary, fontSize = LedgeKitTextStyles.Caption5.fontSize, fontWeight = FontWeight.SemiBold)
                                }
                                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)).background(LedgeKitDesign.colors.borderPrimary)) {
                                    Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(pAccent))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Platform Filter Chips + Sort by Ordered Date Chips + Search Bar
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Sync Status Filter Pills: All | Unsynced | Synced
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val unsyncedTotal = orders.count { isOrderMissingFromLedger(it) }
                    val syncedTotal = orders.size - unsyncedTotal
                    val syncOpts = listOf(
                        Triple("ALL", "All (${orders.size})", D3Colors.SignalPrimary),
                        Triple("UNSYNCED", "Unsynced ($unsyncedTotal)", CoreColors.Yellow500),
                        Triple("SYNCED", "Synced ($syncedTotal)", CoreColors.Green500)
                    )
                    items(syncOpts) { (key, label, accent) ->
                        val isSel = syncStatusFilter == key
                        FilterChip(
                            selected = isSel,
                            onClick = { syncStatusFilter = key },
                            label = {
                                Text(
                                    label,
                                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                                    fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accent.copy(alpha = 0.24f),
                                selectedLabelColor = CoreColors.Grayscale00
                            )
                        )
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val opts = listOf("ALL", "Zomato", "Swiggy", "Instamart", "Zepto", "Blinkit", "Amazon", "Flipkart", "BigBasket")
                    items(opts) { opt ->
                        FilterChip(
                            selected = filterPlatform == opt,
                            onClick = { filterPlatform = opt },
                            label = { Text(if (opt == "ALL") "All" else opt, fontSize = LedgeKitTextStyles.Caption5.fontSize) }
                        )
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(VaultSortMode.entries) { mode ->
                        FilterChip(
                            selected = sortMode == mode,
                            onClick = { sortModeName = mode.name },
                            label = {
                                Text(
                                    mode.label,
                                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                                    fontWeight = if (sortMode == mode) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                        )
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search restaurant or dish...", fontSize = LedgeKitTextStyles.Body6.fontSize) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = ledgeKitOutlinedTextFieldColors()
                )
            }
        }

        if (filteredOrders.isEmpty()) {
            item {
                Surface(shape = RoundedCornerShape(16.dp), color = LedgeKitDesign.colors.surfacePrimary, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = if (orders.isEmpty()) "No orders captured yet. Switch to 'Capture', sign in once, and tap 'Fetch All Orders'."
                        else "No orders match your filter.",
                        color = LedgeKitDesign.colors.textSecondary,
                        fontSize = LedgeKitTextStyles.Body6.fontSize,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(filteredOrders, key = { it.id }) { o ->
                val isSynced = !isOrderMissingFromLedger(o)
                val isSelected = o.id in selectedOrderIds
                val pColor = Color(
                    when {
                        o.platform.contains("Instamart", ignoreCase = true) -> 0xFFFB923C
                        else -> VaultPlatform.entries.firstOrNull { o.platform.startsWith(it.label, ignoreCase = true) }?.accentHex ?: 0xFF6366F1
                    }
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) D3Colors.SignalPrimary.copy(alpha = 0.16f) else LedgeKitDesign.colors.surfacePrimary,
                    border = BorderStroke(if (isSelected) 1.2.dp else 0.7.dp, if (isSelected) D3Colors.SignalPrimary else LedgeKitDesign.colors.borderPrimary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !isSynced) {
                            onSelectedOrderIdsChange(if (isSelected) selectedOrderIds - o.id else selectedOrderIds + o.id)
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        if (!isSynced) {
                            Checkbox(
                                checked = isSelected,
                                onCheckedChange = { checked ->
                                    onSelectedOrderIdsChange(if (checked) selectedOrderIds + o.id else selectedOrderIds - o.id)
                                },
                                modifier = Modifier.size(22.dp).padding(end = 8.dp),
                                colors = ledgeKitCheckboxColors()
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(pColor))
                                Text(
                                    text = o.restaurant,
                                    color = LedgeKitDesign.colors.textPrimary,
                                    fontSize = LedgeKitTextStyles.Body6.fontSize,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "${o.platform} • " + (if (o.hasValidDate) formatDateWithYear(o.dateMillis) else "Date unknown") + if (isSynced) " • Synced" else "",
                                color = LedgeKitDesign.colors.textSecondary,
                                fontSize = LedgeKitTextStyles.Micro.fontSize
                            )
                            if (o.itemsSummary.isNotBlank()) {
                                Text(
                                    text = o.itemsSummary,
                                    color = LedgeKitDesign.colors.textSecondary,
                                    fontSize = LedgeKitTextStyles.Micro.fontSize,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = formatINR(o.amount),
                            color = LedgeKitDesign.colors.textError,
                            fontSize = LedgeKitTextStyles.Body6.fontSize,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
            }
}
