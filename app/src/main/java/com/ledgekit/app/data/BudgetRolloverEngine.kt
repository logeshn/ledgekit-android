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
        currentMonth: YearMonth = YearMonth.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): BudgetRolloverStatus {
        val baseLimitPaise = budget.effectiveLimitAmountPaise.coerceAtLeast(0L)
        val prevMonth = currentMonth.minusMonths(1)

        val curStart = currentMonth.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val curEnd = currentMonth.plusMonths(1).atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val prevStart = prevMonth.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()

        val allowedCategoryIds: Set<Long>? = budget.categoryId?.let { rootId ->
            buildSet {
                add(rootId)
                categories.filter { it.parentCategoryId == rootId }.forEach { add(it.id) }
            }
        }

        var curSpent = 0L
        var prevSpent = 0L

        for (tx in transactions) {
            if (!tx.isPaid || tx.type != TxType.EXPENSE) continue
            if (budget.walletId != null && tx.walletId != budget.walletId) continue
            if (allowedCategoryIds != null && tx.categoryId !in allowedCategoryIds) continue

            if (tx.dateMillis in curStart until curEnd) {
                curSpent += tx.effectiveAmountPaise
            } else if (tx.dateMillis in prevStart until curStart) {
                prevSpent += tx.effectiveAmountPaise
            }
        }

        val rolloverPaise = if (rolloverEnabled && prevSpent > 0L) {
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
