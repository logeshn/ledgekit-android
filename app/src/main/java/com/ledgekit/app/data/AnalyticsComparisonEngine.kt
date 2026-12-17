package com.ledgekit.app.data

import java.time.DayOfWeek
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.abs

data class DailySpendCell(
    val dayOfMonth: Int,
    val dayOfWeek: DayOfWeek,
    val spentPaise: Long,
    val txCount: Int,
    val intensity: Float
)

data class MonthlyHeatmapData(
    val month: YearMonth,
    val firstDayOffset: Int, // 0 = Monday .. 6 = Sunday
    val cells: List<DailySpendCell>,
    val totalSpentPaise: Long,
    val maxDaySpentPaise: Long,
    val activeDays: Int,
    val averageActiveDayPaise: Long
)

data class CategoryMoMDelta(
    val categoryId: Long,
    val name: String,
    val emoji: String,
    val isSubcategory: Boolean,
    val parentName: String?,
    val currentPaise: Long,
    val previousPaise: Long,
    val deltaPaise: Long,
    val deltaPercent: Double?
)

data class TagSpendItem(
    val tag: String,
    val totalPaise: Long,
    val txCount: Int,
    val sharePercent: Double
)

/**
 * Pure-JVM analytics computations for:
 * 1. Monthly Spending Intensity Heatmap
 * 2. Month-over-Month Category & Subcategory Comparison
 * 3. First-Class Tag Spend Breakdown
 */
object AnalyticsComparisonEngine {

    fun computeMonthlyHeatmap(
        transactions: List<TransactionEntity>,
        month: YearMonth,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): MonthlyHeatmapData {
        val daysInMonth = month.lengthOfMonth()
        val startMillis = month.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endMillis = month.plusMonths(1).atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()

        val spendByDay = LongArray(daysInMonth + 1)
        val countByDay = IntArray(daysInMonth + 1)

        for (tx in transactions) {
            if (!tx.isPaid || tx.type != TxType.EXPENSE) continue
            if (tx.dateMillis !in startMillis until endMillis) continue
            val day = LedgerQueries.localDateOf(tx.dateMillis, zoneId).dayOfMonth
            if (day in 1..daysInMonth) {
                spendByDay[day] += tx.effectiveAmountPaise.coerceAtLeast(0L)
                countByDay[day] += 1
            }
        }

        var maxDay = 0L
        var total = 0L
        var activeDays = 0
        for (d in 1..daysInMonth) {
            val s = spendByDay[d]
            total += s
            if (s > maxDay) maxDay = s
            if (s > 0L) activeDays++
        }

        val cells = (1..daysInMonth).map { day ->
            val spent = spendByDay[day]
            val intensity = if (maxDay <= 0L || spent <= 0L) {
                0f
            } else {
                (spent.toDouble() / maxDay.toDouble()).toFloat().coerceIn(0.12f, 1f)
            }
            DailySpendCell(
                dayOfMonth = day,
                dayOfWeek = month.atDay(day).dayOfWeek,
                spentPaise = spent,
                txCount = countByDay[day],
                intensity = intensity
            )
        }

        val firstOffset = (month.atDay(1).dayOfWeek.value - 1).coerceIn(0, 6)
        val avgActive = if (activeDays > 0) total / activeDays else 0L

        return MonthlyHeatmapData(
            month = month,
            firstDayOffset = firstOffset,
            cells = cells,
            totalSpentPaise = total,
            maxDaySpentPaise = maxDay,
            activeDays = activeDays,
            averageActiveDayPaise = avgActive
        )
    }

    fun computeMonthOverMonthDeltas(
        transactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
        currentMonth: YearMonth,
        includeSubcategories: Boolean = false,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<CategoryMoMDelta> {
        val catById = categories.associateBy { it.id }
        val prevMonth = currentMonth.minusMonths(1)

        val curStart = currentMonth.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val curEnd = currentMonth.plusMonths(1).atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val prevStart = prevMonth.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()

        val curTotals = mutableMapOf<Long, Long>()
        val prevTotals = mutableMapOf<Long, Long>()

        for (tx in transactions) {
            if (!tx.isPaid || tx.type != TxType.EXPENSE) continue
            val isCur = tx.dateMillis in curStart until curEnd
            val isPrev = tx.dateMillis in prevStart until curStart
            if (!isCur && !isPrev) continue

            val cat = catById[tx.categoryId] ?: continue
            val bucketId = if (includeSubcategories) {
                cat.id
            } else {
                cat.parentCategoryId ?: cat.id
            }
            val amt = tx.effectiveAmountPaise.coerceAtLeast(0L)
            if (isCur) {
                curTotals[bucketId] = (curTotals[bucketId] ?: 0L) + amt
            } else {
                prevTotals[bucketId] = (prevTotals[bucketId] ?: 0L) + amt
            }
        }

        val allIds = curTotals.keys + prevTotals.keys
        return allIds.mapNotNull { id ->
            val cat = catById[id] ?: return@mapNotNull null
            val cur = curTotals[id] ?: 0L
            val prev = prevTotals[id] ?: 0L
            if (cur == 0L && prev == 0L) return@mapNotNull null
            val delta = cur - prev
            val pct = if (prev > 0L) (delta.toDouble() / prev.toDouble()) * 100.0 else null
            val parent = cat.parentCategoryId?.let { catById[it]?.name }
            CategoryMoMDelta(
                categoryId = cat.id,
                name = cat.name,
                emoji = CategoryEmojiHelper.resolveEmoji(cat.name, cat.iconKey),
                isSubcategory = cat.parentCategoryId != null,
                parentName = parent,
                currentPaise = cur,
                previousPaise = prev,
                deltaPaise = delta,
                deltaPercent = pct
            )
        }.sortedWith(
            compareByDescending<CategoryMoMDelta> { abs(it.deltaPaise) }
                .thenByDescending { it.currentPaise }
        )
    }

    fun computeTagSpendBreakdown(
        transactions: List<TransactionEntity>
    ): List<TagSpendItem> {
        val spendByTag = mutableMapOf<String, Long>()
        val countByTag = mutableMapOf<String, Int>()
        var totalTaggedSpend = 0L

        for (tx in transactions) {
            if (!tx.isPaid || tx.type != TxType.EXPENSE) continue
            val tags = TransactionTagEngine.extractTags(tx.note)
                .filterNot { it == BudgetEnhancementsStore.NO_BUDGET_TAG }
            if (tags.isEmpty()) continue
            val amt = tx.effectiveAmountPaise.coerceAtLeast(0L)
            totalTaggedSpend += amt
            for (tag in tags) {
                spendByTag[tag] = (spendByTag[tag] ?: 0L) + amt
                countByTag[tag] = (countByTag[tag] ?: 0) + 1
            }
        }

        return spendByTag.entries.map { (tag, total) ->
            val share = if (totalTaggedSpend > 0L) {
                (total.toDouble() / totalTaggedSpend.toDouble()) * 100.0
            } else {
                0.0
            }
            TagSpendItem(
                tag = tag,
                totalPaise = total,
                txCount = countByTag[tag] ?: 0,
                sharePercent = share
            )
        }.sortedByDescending { it.totalPaise }
    }
}
