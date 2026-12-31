package com.ledgekit.app.data

import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

data class BudgetSubcategorySpend(
    val categoryId: Long,
    val name: String,
    val iconName: String,
    val spentPaise: Long,
    val txCount: Int
)

data class BudgetCategoryTreeNode(
    val categoryId: Long?,
    val name: String,
    val iconName: String,
    val spentPaise: Long,
    val txCount: Int,
    val subcategories: List<BudgetSubcategorySpend>
)

data class BudgetMonthHistoryPoint(
    val yearMonth: YearMonth,
    val label: String,
    val yearLabel: String,
    val shortMonth: String,
    val isCurrentPeriod: Boolean,
    val spentPaise: Long,
    val targetPaise: Long,
    val topCategories: List<Pair<String, Long>>,
    val categoryTree: List<BudgetCategoryTreeNode> = emptyList()
) {
    val utilizationRatio: Float
        get() = if (targetPaise > 0L) (spentPaise.toDouble() / targetPaise.toDouble()).toFloat() else 0f

    val utilizationPercent: Int
        get() = if (targetPaise > 0L) ((spentPaise.toDouble() / targetPaise.toDouble()) * PERCENT_SCALE).toInt() else 0

    val isOverBudget: Boolean
        get() = targetPaise > 0L && spentPaise > targetPaise

    companion object {
        private const val PERCENT_SCALE = 100.0
    }
}

private class MutableParentBucket(
    val categoryId: Long?,
    val name: String,
    val iconName: String
) {
    var spentPaise: Long = 0L
    var txCount: Int = 0
    val subBuckets: MutableMap<Long, MutableSubBucket> = linkedMapOf()
}

private class MutableSubBucket(
    val categoryId: Long,
    val name: String,
    val iconName: String
) {
    var spentPaise: Long = 0L
    var txCount: Int = 0
}

/**
 * Pure computation engine for month-by-month historical spending against a [BudgetEntity].
 * Loads all older calendar months back to the earliest relevant expense transaction
 * (capped at [MAX_HISTORY_MONTHS] to keep UI rendering snappy) with complete parent-to-subcategory
 * breakdown trees for each month.
 */
object BudgetHistoryEngine {

    private const val MAX_HISTORY_MONTHS = 36
    private const val TOP_CATEGORIES_LIMIT = 3

    fun computeMonthlyHistory(
        budget: BudgetEntity,
        categories: List<CategoryEntity>,
        transactions: List<TransactionEntity>,
        wallets: List<WalletEntity> = emptyList(),
        selectedWalletId: Long? = null,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<BudgetMonthHistoryPoint> {
        val effectiveWalletId = budget.walletId ?: selectedWalletId
        val scoped = LedgerQueries.scopeTransactions(
            transactions = transactions,
            wallets = wallets,
            selectedWalletId = effectiveWalletId,
            includeIncomingTransfers = false
        )
        val catById = categories.associateBy { it.id }
        val allowedCategoryIds = buildAllowedCategoryIds(budget.categoryId, categories)

        val currentYm = Instant.ofEpochMilli(nowMillis).atZone(zoneId).let { YearMonth.of(it.year, it.monthValue) }
        val monthTotals = linkedMapOf<YearMonth, Long>()
        val monthTrees = hashMapOf<YearMonth, MutableMap<String, MutableParentBucket>>()
        var earliestYm = currentYm

        for (tx in scoped) {
            if (tx.type != TxType.EXPENSE) continue
            if (BudgetEnhancementsStore.isExcludedFromBudget(tx)) continue
            if (!LedgerQueries.isCounted(tx, nowMillis, zoneId)) continue
            if (allowedCategoryIds != null && tx.categoryId !in allowedCategoryIds) continue

            val ym = Instant.ofEpochMilli(tx.dateMillis).atZone(zoneId).let { YearMonth.of(it.year, it.monthValue) }
            if (ym.isAfter(currentYm)) continue
            if (ym.isBefore(earliestYm)) earliestYm = ym

            val paise = tx.effectiveAmountPaise
            monthTotals[ym] = (monthTotals[ym] ?: 0L) + paise

            accumulateCategoryTree(
                perMonth = monthTrees.getOrPut(ym) { linkedMapOf() },
                categoryId = tx.categoryId,
                paise = paise,
                catById = catById
            )
        }

        val oldestAllowed = currentYm.minusMonths((MAX_HISTORY_MONTHS - 1).toLong())
        val startYm = if (earliestYm.isBefore(oldestAllowed)) oldestAllowed else earliestYm

        val targetPaise = budget.effectiveLimitAmountPaise.coerceAtLeast(0L)
        val points = mutableListOf<BudgetMonthHistoryPoint>()
        var cursor = currentYm
        while (!cursor.isBefore(startYm)) {
            val isCurrent = cursor == currentYm
            val monthFull = cursor.month.getDisplayName(TextStyle.FULL, Locale.US)
            val monthShort = cursor.month.getDisplayName(TextStyle.SHORT, Locale.US)
            val tree = buildCategoryTree(monthTrees[cursor])
            val topCats = tree.take(TOP_CATEGORIES_LIMIT).map { it.name to it.spentPaise }

            points.add(
                BudgetMonthHistoryPoint(
                    yearMonth = cursor,
                    label = if (isCurrent) "Current Period" else "1 $monthFull",
                    yearLabel = if (isCurrent) "$monthFull ${cursor.year}" else cursor.year.toString(),
                    shortMonth = monthShort,
                    isCurrentPeriod = isCurrent,
                    spentPaise = monthTotals[cursor] ?: 0L,
                    targetPaise = targetPaise,
                    topCategories = topCats,
                    categoryTree = tree
                )
            )
            cursor = cursor.minusMonths(1)
        }
        return points
    }

    private fun accumulateCategoryTree(
        perMonth: MutableMap<String, MutableParentBucket>,
        categoryId: Long,
        paise: Long,
        catById: Map<Long, CategoryEntity>
    ) {
        val cat = catById[categoryId]
        val parent = cat?.parentCategoryId?.let { catById[it] }
        val rootCat = parent ?: cat
        val parentKey = rootCat?.id?.toString() ?: "uncategorized"
        val bucket = perMonth.getOrPut(parentKey) {
            MutableParentBucket(
                categoryId = rootCat?.id,
                name = rootCat?.name ?: "Uncategorized",
                iconName = rootCat?.iconKey ?: "category"
            )
        }
        bucket.spentPaise += paise
        bucket.txCount += 1

        if (parent != null && cat != null) {
            val sub = bucket.subBuckets.getOrPut(cat.id) {
                MutableSubBucket(
                    categoryId = cat.id,
                    name = cat.name,
                    iconName = cat.iconKey
                )
            }
            sub.spentPaise += paise
            sub.txCount += 1
        }
    }

    private fun buildCategoryTree(
        buckets: Map<String, MutableParentBucket>?
    ): List<BudgetCategoryTreeNode> {
        if (buckets.isNullOrEmpty()) return emptyList()
        return buckets.values
            .sortedByDescending { it.spentPaise }
            .map { parent ->
                val subs = parent.subBuckets.values
                    .sortedByDescending { it.spentPaise }
                    .map { sub ->
                        BudgetSubcategorySpend(
                            categoryId = sub.categoryId,
                            name = sub.name,
                            iconName = sub.iconName,
                            spentPaise = sub.spentPaise,
                            txCount = sub.txCount
                        )
                    }
                BudgetCategoryTreeNode(
                    categoryId = parent.categoryId,
                    name = parent.name,
                    iconName = parent.iconName,
                    spentPaise = parent.spentPaise,
                    txCount = parent.txCount,
                    subcategories = subs
                )
            }
    }

    private fun buildAllowedCategoryIds(
        rootCategoryId: Long?,
        categories: List<CategoryEntity>
    ): Set<Long>? {
        if (rootCategoryId == null) return null
        val ids = mutableSetOf(rootCategoryId)
        val queue = ArrayDeque<Long>()
        queue.add(rootCategoryId)
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            for (c in categories) {
                if (c.parentCategoryId == cur && ids.add(c.id)) {
                    queue.add(c.id)
                }
            }
        }
        return ids
    }
}
