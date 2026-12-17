package com.ledgekit.app.data

import java.time.YearMonth
import java.time.ZoneId

data class BudgetRolloverStatus(
    val baseLimitPaise: Long,
    val rolloverPaise: Long,
    val effectiveLimitPaise: Long,
    val currentMonthSpentPaise: Long,
    val lastMonthSpentPaise: Long,
    val remainingPaise: Long
) {
    val utilizationRatio: Float
        get() = if (effectiveLimitPaise <= 0L) 0f
        else (currentMonthSpentPaise.toDouble() / effectiveLimitPaise.toDouble()).toFloat().coerceIn(0f, 1f)

    val isOverBudget: Boolean get() = currentMonthSpentPaise > effectiveLimitPaise
}

/**
 * Pure-JVM, integer-paise Monthly Budget Rollover calculator.
 * When rollover is enabled, any unused surplus from the immediately preceding
 * calendar month rolls into the current month's effective budget limit.
 */
object BudgetRolloverEngine {

    fun compute(
        budget: BudgetEntity,
        categories: List<CategoryEntity>,
        transactions: List<TransactionEntity>,
        rolloverEnabled: Boolean,
        currentMonth: YearMonth? = null,
        zoneId: ZoneId = ZoneId.systemDefault(),
        wallets: List<WalletEntity> = emptyList(),
        selectedWalletId: Long? = null,
        nowMillis: Long? = null
    ): BudgetRolloverStatus {
        val effectiveMonth = currentMonth ?: YearMonth.from(
            LedgerQueries.localDateOf(nowMillis ?: System.currentTimeMillis(), zoneId)
        )
        val baseLimitPaise = budget.effectiveLimitAmountPaise.coerceAtLeast(0L)
        val prevMonth = effectiveMonth.minusMonths(1)

        val curStart = effectiveMonth.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val rawCurEnd = effectiveMonth.plusMonths(1).atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val curEnd = if (nowMillis != null) {
            minOf(rawCurEnd, LedgerQueries.endOfDayExclusiveMillis(nowMillis, zoneId))
        } else {
            rawCurEnd
        }
        val prevStart = prevMonth.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()

        // Full BFS over descendant categories (matching LedgerQueries.budgetSpentPaise)
        val allowedCategoryIds: Set<Long>? = budget.categoryId?.let { rootId ->
            val result = mutableSetOf(rootId)
            val queue = ArrayDeque<Long>()
            queue.add(rootId)
            while (queue.isNotEmpty()) {
                val curr = queue.removeFirst()
                for (cat in categories) {
                    if (cat.parentCategoryId == curr && result.add(cat.id)) {
                        queue.add(cat.id)
                    }
                }
            }
            result
        }

        // Canonical wallet & primary-currency scoping
        val effectiveWalletId = budget.walletId ?: selectedWalletId
        val scopedTxs = LedgerQueries.scopeTransactions(
            transactions = transactions,
            wallets = wallets,
            selectedWalletId = effectiveWalletId,
            includeIncomingTransfers = false
        )

        var curSpent = 0L
        var prevSpent = 0L

        if (budget.periodDays != 30 && nowMillis != null) {
            curSpent = LedgerQueries.budgetSpentPaise(
                budget = budget,
                transactions = transactions,
                categories = categories,
                wallets = wallets,
                selectedWalletId = selectedWalletId,
                nowMillis = nowMillis,
                zoneId = zoneId
            )
        } else {
            for (tx in scopedTxs) {
                if (!tx.isPaid || tx.type != TxType.EXPENSE) continue
                if (BudgetEnhancementsStore.isExcludedFromBudget(tx)) continue
                if (nowMillis != null && !LedgerQueries.isCounted(tx, nowMillis, zoneId)) continue
                if (allowedCategoryIds != null && tx.categoryId !in allowedCategoryIds) continue

                if (tx.dateMillis in curStart until curEnd) {
                    curSpent += tx.effectiveAmountPaise
                } else if (tx.dateMillis in prevStart until curStart) {
                    prevSpent += tx.effectiveAmountPaise
                }
            }
        }

        val rolloverPaise = if (rolloverEnabled && budget.periodDays == 30 && prevSpent > 0L) {
            (baseLimitPaise - prevSpent).coerceAtLeast(0L)
        } else {
            0L
        }
        val effectiveLimit = baseLimitPaise + rolloverPaise
        val remaining = (effectiveLimit - curSpent).coerceAtLeast(0L)

        return BudgetRolloverStatus(
            baseLimitPaise = baseLimitPaise,
            rolloverPaise = rolloverPaise,
            effectiveLimitPaise = effectiveLimit,
            currentMonthSpentPaise = curSpent,
            lastMonthSpentPaise = prevSpent,
            remainingPaise = remaining
        )
    }
}
