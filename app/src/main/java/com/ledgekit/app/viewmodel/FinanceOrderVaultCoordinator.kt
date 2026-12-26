package com.ledgekit.app.viewmodel

import android.content.Context
import androidx.room.withTransaction
import com.ledgekit.app.data.AppDao
import com.ledgekit.app.data.AppDatabase
import com.ledgekit.app.data.AppLogger
import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.OrderVaultStore
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.VaultOrder
import com.ledgekit.app.data.effectiveAmountPaise
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Coordinates OrderVault → Room ledger imports, reconciliation, merging, repair, and cleanup.
 * Extracted from [FinanceViewModel] for modularity and constructor-injected testability.
 */
class FinanceOrderVaultCoordinator(
    private val appContext: Context,
    private val db: AppDatabase,
    private val dao: AppDao
) {
    private val syncMutex = Mutex()

    suspend fun importOrders(
        vaultOrders: List<VaultOrder>,
        targetWalletId: Long?,
        selectedWalletId: Long?,
        targetCategoryId: Long?,
        isAuto: Boolean
    ): Triple<Int, Int, Int> = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val wallets = dao.getWalletsOnce()
            val categories = dao.getCategoriesOnce()
            val datedOrders = vaultOrders.filter { it.hasValidDate && it.dateMillis > 0L }
            val existingTxs = if (datedOrders.isNotEmpty()) {
                val padMs = 3L * 24L * 60L * 60L * 1000L
                val minMs = (datedOrders.minOf { it.dateMillis } - padMs).coerceAtLeast(0L)
                val maxMs = datedOrders.maxOf { it.dateMillis } + padMs
                dao.getTransactionsInRangeOnce(minMs, maxMs)
            } else {
                dao.getTransactionsOnce()
            }
            val walletId = targetWalletId
                ?: selectedWalletId
                ?: wallets.firstOrNull()?.id
                ?: 1L

            val existingSourceIds = existingTxs
                .flatMap { OrderVaultStore.parseSourceOrderIds(it.sourceOrderId) }
                .toMutableSet()
            val claimedManualIds = mutableSetOf<Long>()
            val ledgerMatcher = OrderVaultStore.LedgerMatcher(existingTxs)

            val toInsert = mutableListOf<TransactionEntity>()
            val mergedSyncedIds = mutableListOf<String>()
            var existingCount = 0
            var undatedCount = 0

            for (o in vaultOrders) {
                if (OrderVaultStore.isOrderCancelledOrFailed(o)) continue
                val cleanAmount = Money.sanitize(o.amount)
                if (!Money.isValidAmount(cleanAmount)) continue
                if (!o.hasValidDate && isAuto) {
                    undatedCount++
                    continue
                }

                val canonId = OrderVaultStore.canonicalOrderId(o.id)
                if (canonId.isNotBlank() && canonId in existingSourceIds) {
                    existingCount++
                    continue
                }
                if (o.hasValidDate) {
                    val directMatch = ledgerMatcher.findMatchingLedgerTx(o, claimedManualIds)
                    val exactSameDayMatch = if (directMatch != null) {
                        directMatch
                    } else {
                        val sameDayUnlinked = OrderVaultStore.findSameDayExpenseCandidates(
                            order = o,
                            existingTransactions = existingTxs,
                            windowDays = 0
                        ).filter { tx ->
                            tx.id !in claimedManualIds &&
                                !OrderVaultStore.hasOrderVaultLink(tx.sourceOrderId) &&
                                kotlin.math.abs(tx.effectiveAmountPaise - Money.toPaise(cleanAmount)) <= 150L
                        }
                        if (sameDayUnlinked.size == 1) sameDayUnlinked.first() else null
                    }
                    if (exactSameDayMatch != null) {
                        claimedManualIds.add(exactSameDayMatch.id)
                        val mergedNote = OrderVaultStore.buildMergedLedgerNote(exactSameDayMatch.note, listOf(o))
                        val isManualOrigin = !OrderVaultStore.hasOrderVaultLink(exactSameDayMatch.sourceOrderId) ||
                            OrderVaultStore.isMergedManualTransaction(exactSameDayMatch.sourceOrderId)
                        val newIds = if (canonId.isNotBlank()) listOf(canonId) else emptyList()
                        val combinedSourceId = OrderVaultStore.combineSourceOrderIds(
                            existing = exactSameDayMatch.sourceOrderId,
                            newIds = newIds,
                            markAsMergedManual = isManualOrigin
                        )
                        if (mergedNote != exactSameDayMatch.note || combinedSourceId != exactSameDayMatch.sourceOrderId) {
                            dao.updateTransaction(
                                exactSameDayMatch.copy(
                                    note = Money.sanitizeText(mergedNote),
                                    sourceOrderId = combinedSourceId
                                )
                            )
                        }
                        if (canonId.isNotBlank()) {
                            existingSourceIds.add(canonId)
                            mergedSyncedIds.add(canonId)
                        }
                        existingCount++
                        continue
                    }
                }

                if (canonId.isNotBlank()) existingSourceIds.add(canonId)
                val effectiveDate = if (o.hasValidDate && o.dateMillis > 0L) o.dateMillis else System.currentTimeMillis()
                val orderForMeta = o.copy(dateMillis = effectiveDate)
                val resolvedCatId = targetCategoryId
                    ?: OrderVaultStore.resolveSmartCategoryId(
                        order = orderForMeta,
                        categories = categories,
                        fallbackCategoryId = null
                    )
                val resolvedCatName = categories.firstOrNull { it.id == resolvedCatId }?.name
                val catPath = OrderVaultStore.formatCategoryPath(resolvedCatId, categories)

                toInsert.add(
                    TransactionEntity(
                        walletId = walletId,
                        categoryId = resolvedCatId,
                        type = TxType.EXPENSE,
                        amount = cleanAmount,
                        amountPaise = Money.toPaise(cleanAmount),
                        title = Money.sanitizeText(OrderVaultStore.buildCleanLedgerTitle(orderForMeta, resolvedCatName, catPath)),
                        note = Money.sanitizeText(OrderVaultStore.buildCleanLedgerNote(orderForMeta)),
                        dateMillis = effectiveDate,
                        isPaid = true,
                        sourceOrderId = canonId.ifBlank { null }
                    )
                )
            }

            if (toInsert.isNotEmpty()) {
                toInsert.chunked(400).forEach { batch ->
                    dao.insertTransactionsIgnoreConflicts(batch)
                }
            }
            val allSyncedIds = (toInsert.mapNotNull { it.sourceOrderId } + mergedSyncedIds).distinct()
            if (allSyncedIds.isNotEmpty()) {
                OrderVaultStore.markOrdersSynced(appContext, allSyncedIds)
            }
            Triple(toInsert.size, existingCount, undatedCount)
        }
    }

    suspend fun purgeFailedTransactions(failedCanonicalIds: Collection<String>) = withContext(Dispatchers.IO) {
        if (failedCanonicalIds.isEmpty()) return@withContext
        val variants = failedCanonicalIds
            .flatMap { raw ->
                val c = OrderVaultStore.canonicalOrderId(raw)
                buildList {
                    if (raw.isNotBlank()) add(raw.trim())
                    if (c.isNotBlank()) add(c)
                    if (c.startsWith("SWIGGY_", ignoreCase = true)) {
                        val suffix = c.substring(7)
                        add("INSTAMART_$suffix")
                        add("SWIGGY_IM_$suffix")
                    }
                }
            }
            .distinct()
        if (variants.isNotEmpty()) {
            variants.chunked(400).forEach { chunk ->
                dao.deleteTransactionsBySourceOrderIds(chunk)
            }
        }
    }

    suspend fun mergeOrdersIntoExistingTx(
        orders: List<VaultOrder>,
        existingTx: TransactionEntity,
        updateTitle: Boolean = false
    ): String = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val cats = dao.getCategoriesOnce()
            val currentTx = dao.getTransactionByIdOnce(existingTx.id) ?: existingTx
            val linkedTxs = dao.getOrderVaultLinkedTransactionsOnce()
            val catName = cats.firstOrNull { it.id == currentTx.categoryId }?.name

            val mergedNote = OrderVaultStore.buildMergedLedgerNote(currentTx.note, orders)
            val otherLinkedIds = linkedTxs
                .asSequence()
                .filter { it.id != currentTx.id }
                .flatMap { OrderVaultStore.parseSourceOrderIds(it.sourceOrderId).asSequence() }
                .toSet()

            val safeCanonIds = orders
                .map { OrderVaultStore.canonicalOrderId(it.id) }
                .filter { it.isNotBlank() && it !in otherLinkedIds }
                .distinct()
            val isManualOrigin = !OrderVaultStore.hasOrderVaultLink(currentTx.sourceOrderId) ||
                OrderVaultStore.isMergedManualTransaction(currentTx.sourceOrderId)
            val safeSourceId = OrderVaultStore.combineSourceOrderIds(
                existing = currentTx.sourceOrderId,
                newIds = safeCanonIds,
                markAsMergedManual = isManualOrigin
            )
            val isConsolidated = OrderVaultStore.parseSourceOrderIds(safeSourceId).size > 1 || orders.size > 1

            val newTitle = if (updateTitle && !isConsolidated) {
                OrderVaultStore.buildCleanLedgerTitle(orders.first(), catName)
            } else {
                currentTx.title
            }

            dao.updateTransaction(
                currentTx.copy(
                    title = Money.sanitizeText(newTitle),
                    note = Money.sanitizeText(mergedNote),
                    sourceOrderId = safeSourceId
                )
            )
            if (safeCanonIds.isNotEmpty()) {
                OrderVaultStore.markOrdersSynced(appContext, safeCanonIds)
            }
            if (orders.size > 1) {
                "Merged ${orders.size} orders into '${currentTx.title}'"
            } else if (OrderVaultStore.parseSourceOrderIds(currentTx.sourceOrderId).isNotEmpty()) {
                "Appended order note into '${currentTx.title}'"
            } else {
                "Merged note into '${currentTx.title}'"
            }
        }
    }

    suspend fun autoMatchAndUpdateOldRecords(orders: List<VaultOrder>): Pair<Int, Int> = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val validDates = orders.filter { it.hasValidDate }.map { it.dateMillis }
            val candidateTxs = if (validDates.isNotEmpty()) {
                val windowPadMs = 45L * 86_400_000L
                val rangeTxs = dao.getTransactionsInRangeOnce(
                    (validDates.min() - windowPadMs).coerceAtLeast(0L),
                    validDates.max() + windowPadMs
                )
                val linkedTxs = dao.getOrderVaultLinkedTransactionsOnce()
                (rangeTxs + linkedTxs).distinctBy { it.id }
            } else {
                dao.getTransactionsOnce()
            }
            val cats = dao.getCategoriesOnce()
            val allVaultOrders = OrderVaultStore.loadOrdersSuspend(appContext)
            val plan = OrderVaultStore.planAutoMatchReconciliation(
                unmatchedOrders = orders,
                allVaultOrders = allVaultOrders,
                allTransactions = candidateTxs
            )

            var updatedCount = 0
            val syncedCanonIds = mutableListOf<String>()
            for (action in plan.actions) {
                val target = action.transaction
                val newCanonIds = action.orders
                    .map { OrderVaultStore.canonicalOrderId(it.id) }
                    .filter { it.isNotBlank() }
                    .distinct()
                val isManualOrigin = !OrderVaultStore.hasOrderVaultLink(target.sourceOrderId) ||
                    OrderVaultStore.isMergedManualTransaction(target.sourceOrderId)
                val combinedSourceId = OrderVaultStore.combineSourceOrderIds(
                    existing = target.sourceOrderId,
                    newIds = newCanonIds,
                    markAsMergedManual = isManualOrigin
                )
                val mergedNote = OrderVaultStore.buildMergedLedgerNote(target.note, action.orders)
                val catName = cats.firstOrNull { it.id == target.categoryId }?.name
                val cleanTitle = if (target.title.isNotBlank()) {
                    target.title
                } else {
                    OrderVaultStore.buildCleanLedgerTitle(action.orders.first(), catName)
                }

                dao.updateTransaction(
                    target.copy(
                        title = Money.sanitizeText(cleanTitle),
                        note = Money.sanitizeText(mergedNote),
                        sourceOrderId = combinedSourceId
                    )
                )
                syncedCanonIds.addAll(newCanonIds)
                updatedCount += action.orders.size
            }
            if (syncedCanonIds.isNotEmpty()) {
                OrderVaultStore.markOrdersSynced(appContext, syncedCanonIds)
            }
            updatedCount to plan.unmatchedCount
        }
    }

    suspend fun updateMatchingNotesByDateAndAmount(vaultOrders: List<VaultOrder>): Int = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val allTxs = dao.getTransactionsOnce()
            val allCats = dao.getCategoriesOnce()
            val candidates = OrderVaultStore.planNoteUpdatesByDateAndAmount(
                vaultOrders = vaultOrders,
                existingTransactions = allTxs,
                categories = allCats
            )
            if (candidates.isEmpty()) return@withContext 0

            val otherLinkedByTx = allTxs.associate { it.id to OrderVaultStore.parseSourceOrderIds(it.sourceOrderId) }
            val allLinkedIds = otherLinkedByTx.values.flatten().toMutableSet()
            val syncedCanonIds = mutableListOf<String>()

            for (cand in candidates) {
                val tx = cand.transaction
                val canonId = OrderVaultStore.canonicalOrderId(cand.order.id)
                val safeNewIds = if (canonId.isNotBlank() && (canonId !in allLinkedIds || canonId in otherLinkedByTx[tx.id].orEmpty())) {
                    allLinkedIds.add(canonId)
                    syncedCanonIds.add(canonId)
                    listOf(canonId)
                } else {
                    emptyList()
                }
                val isManualOrigin = !OrderVaultStore.hasOrderVaultLink(tx.sourceOrderId) ||
                    OrderVaultStore.isMergedManualTransaction(tx.sourceOrderId)
                val combinedSourceId = if (safeNewIds.isNotEmpty()) {
                    OrderVaultStore.combineSourceOrderIds(
                        existing = tx.sourceOrderId,
                        newIds = safeNewIds,
                        markAsMergedManual = isManualOrigin
                    )
                } else {
                    tx.sourceOrderId
                }
                dao.updateTransaction(
                    tx.copy(
                        title = Money.sanitizeText(cand.proposedTitle),
                        note = Money.sanitizeText(cand.proposedNote),
                        sourceOrderId = combinedSourceId
                    )
                )
            }
            if (syncedCanonIds.isNotEmpty()) {
                OrderVaultStore.markOrdersSynced(appContext, syncedCanonIds.distinct())
            }
            candidates.size
        }
    }

    suspend fun repairAlreadySyncedData(): SyncedRepairSummary = withContext(Dispatchers.IO) {
        syncMutex.withLock {
        val allTxs = dao.getTransactionsOnce()
        val allCats = dao.getCategoriesOnce()
        val vaultOrders = OrderVaultStore.loadOrdersSuspend(appContext)

        val (ovTxs, manualTxs) = allTxs.partition { OrderVaultStore.hasOrderVaultLink(it.sourceOrderId) }

        val seenOvKeys = mutableSetOf<String>()
        val toDelete = mutableListOf<Long>()
        val toUpdate = mutableListOf<TransactionEntity>()
        val enrichedManualIds = mutableSetOf<Long>()
        var updatedCats = 0
        var fixedDates = 0
        var removedDups = 0
        val removedInvalid = 0
        var removedFailed = 0

        val remainingVault = vaultOrders.toMutableList()
        val claimedManualIds = mutableSetOf<Long>()

        for (tx in ovTxs) {
            val linkedSourceIds = OrderVaultStore.parseSourceOrderIds(tx.sourceOrderId)
            if (OrderVaultStore.isMergedManualTransaction(tx.sourceOrderId) || linkedSourceIds.size > 1) {
                remainingVault.removeAll { OrderVaultStore.canonicalOrderId(it.id) in linkedSourceIds }
                continue
            }
            if (OrderVaultStore.isStatusCancelledOrFailed(tx.title) || OrderVaultStore.isStatusCancelledOrFailed(tx.note)) {
                toDelete.add(tx.id)
                removedFailed++
                continue
            }
            val (plat, merchant) = OrderVaultStore.extractPlatformAndMerchant(tx)
            val txAmtRounded = (tx.effectiveAmountPaise + 50L) / 100L
            val matchedIdx = OrderVaultStore.findRepairVaultOrderIndex(tx, plat, merchant, remainingVault)
            val matchedVo = if (matchedIdx >= 0) remainingVault.removeAt(matchedIdx) else null
            if (matchedVo != null && OrderVaultStore.isOrderCancelledOrFailed(matchedVo)) {
                toDelete.add(tx.id)
                removedFailed++
                continue
            }

            var targetDate = tx.dateMillis
            val freeTextDate = OrderVaultStore.parseDateFromFreeText(tx.note)
                ?: OrderVaultStore.parseDateFromFreeText(matchedVo?.itemsSummary)

            if (freeTextDate != null && DateTimeFormatters.formatIsoDate(freeTextDate) != DateTimeFormatters.formatIsoDate(tx.dateMillis)) {
                targetDate = freeTextDate
                fixedDates++
            } else if (matchedVo != null && matchedVo.hasValidDate &&
                DateTimeFormatters.formatIsoDate(matchedVo.dateMillis) != DateTimeFormatters.formatIsoDate(tx.dateMillis)
            ) {
                targetDate = matchedVo.dateMillis
                fixedDates++
            }

            val probeForMatch = (matchedVo ?: VaultOrder(
                id = "TX_${tx.id}",
                platform = plat,
                restaurant = merchant,
                amount = Money.fromPaise(tx.effectiveAmountPaise),
                dateMillis = targetDate,
                itemsSummary = tx.note,
                hasValidDate = true
            )).copy(dateMillis = targetDate)

            val existingManual = OrderVaultStore.findMatchingLedgerTx(probeForMatch, manualTxs, allCats, claimedManualIds)
            val ovKey = OrderVaultStore.repairDedupKey(tx, DateTimeFormatters.formatIsoDate(targetDate), txAmtRounded)

            if (existingManual != null) claimedManualIds.add(existingManual.id)
            if (existingManual != null || ovKey in seenOvKeys) {
                if (existingManual != null && (existingManual.note.isBlank() || OrderVaultStore.isSmsOrAutoImportNote(existingManual.note)) && existingManual.id !in enrichedManualIds) {
                    val itemsNote = matchedVo?.itemsSummary?.takeIf { it.isNotBlank() }
                    if (itemsNote != null) {
                        val dist = OrderVaultStore.inferDistrict(matchedVo)
                        toUpdate.add(existingManual.copy(note = "${matchedVo.platform} | ${matchedVo.restaurant} | $dist | Items: $itemsNote"))
                        enrichedManualIds.add(existingManual.id)
                    }
                }
                toDelete.add(tx.id)
                removedDups++
                continue
            }
            seenOvKeys.add(ovKey)

            val probeOrder = matchedVo ?: VaultOrder(
                id = "TX_${tx.id}",
                platform = plat,
                restaurant = merchant,
                amount = Money.fromPaise(tx.effectiveAmountPaise),
                dateMillis = targetDate,
                itemsSummary = tx.note,
                hasValidDate = true
            )
            val smartCatId = OrderVaultStore.resolveSmartCategoryId(
                order = probeOrder.copy(dateMillis = targetDate),
                categories = allCats,
                fallbackCategoryId = tx.categoryId
            )

            val resolvedCatName = allCats.firstOrNull { it.id == smartCatId }?.name
            val catPath = OrderVaultStore.formatCategoryPath(smartCatId, allCats)
            val cleanTitle = OrderVaultStore.buildCleanLedgerTitle(probeOrder, resolvedCatName, catPath)
            val sanitizedFallbackNote = tx.note
                .split("|")
                .map { it.trim() }
                .filter { seg ->
                    seg.isNotEmpty() &&
                        !Regex("^\\d{1,2}:\\d{2}(?::\\d{2})?\\s*(?:AM|PM|am|pm)?$").matches(seg) &&
                        !seg.startsWith("Arrived in", ignoreCase = true)
                }
                .joinToString(" | ")
            val cleanNote = if (matchedVo != null) {
                OrderVaultStore.buildCleanLedgerNote(matchedVo)
            } else {
                sanitizedFallbackNote.ifBlank { tx.note }
            }

            val catChanged = smartCatId != tx.categoryId
            val dateChanged = targetDate != tx.dateMillis
            val titleChanged = cleanTitle != tx.title
            val noteChanged = cleanNote != tx.note
            if (catChanged) {
                updatedCats++
                val oldCatPath = OrderVaultStore.formatCategoryPath(tx.categoryId, allCats)
                AppLogger.vault("Re-categorized tx #${tx.id} '${tx.title}': '$oldCatPath' -> '$catPath'")
            }
            if (catChanged || dateChanged || titleChanged || noteChanged) {
                toUpdate.add(
                    tx.copy(
                        categoryId = smartCatId,
                        dateMillis = targetDate,
                        title = cleanTitle,
                        note = cleanNote
                    )
                )
            }
        }

        db.withTransaction {
            if (toDelete.isNotEmpty()) {
                toDelete.chunked(400).forEach { chunk -> dao.deleteTransactionsByIds(chunk) }
            }
            if (toUpdate.isNotEmpty()) {
                dao.updateTransactions(toUpdate)
            }
        }
        OrderVaultStore.clearSyncedIds(appContext)

        SyncedRepairSummary(
            updatedCategories = updatedCats,
            fixedDates = fixedDates,
            removedDuplicates = removedDups,
            removedInvalidDates = removedInvalid,
            removedFailed = removedFailed
        )
        }
    }

    suspend fun removeAllSyncedTransactions(): Int = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val linkedTxs = dao.getOrderVaultLinkedTransactionsOnce()
                .filter { OrderVaultStore.hasOrderVaultLink(it.sourceOrderId) }
            val (mergedManualTxs, appCreatedOvTxs) = linkedTxs.partition { tx ->
                OrderVaultStore.isMergedManualTransaction(tx.sourceOrderId) ||
                    OrderVaultStore.parseSourceOrderIds(tx.sourceOrderId).size > 1
            }
            db.withTransaction {
                if (mergedManualTxs.isNotEmpty()) {
                    dao.updateTransactions(
                        mergedManualTxs.map { it.copy(sourceOrderId = OrderVaultStore.stripOrderVaultIds(it.sourceOrderId)) }
                    )
                }
                val ovIds = appCreatedOvTxs.map { it.id }
                if (ovIds.isNotEmpty()) {
                    ovIds.chunked(400).forEach { chunk -> dao.deleteTransactionsByIds(chunk) }
                }
            }
            OrderVaultStore.clearSyncedIds(appContext)
            appCreatedOvTxs.size
        }
    }
}
