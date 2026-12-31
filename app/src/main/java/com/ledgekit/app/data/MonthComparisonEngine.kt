package com.ledgekit.app.data

import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

data class SubcategoryMonthDiff(
    val name: String,
    val amountAPaise: Long,
    val amountBPaise: Long
)

data class CategoryMonthDiff(
    val categoryId: Long,
    val name: String,
    val iconKey: String,
    val amountAPaise: Long,
    val amountBPaise: Long,
    val subcategoryDiffs: List<SubcategoryMonthDiff>
) {
    val deltaPaise: Long
        get() = amountAPaise - amountBPaise

    val deltaPercent: Int
        get() = when {
            amountBPaise > 0L -> ((deltaPaise.toDouble() / amountBPaise.toDouble()) * PERCENT_SCALE).toInt()
            amountAPaise > 0L -> FULL_PERCENT
            else -> 0
        }

    companion object {
        private const val PERCENT_SCALE = 100.0
        private const val FULL_PERCENT = 100
    }
}

data class MonthComparisonResult(
    val monthA: YearMonth,
    val monthB: YearMonth,
    val labelA: String,
    val labelB: String,
    val shortA: String,
    val shortB: String,
    val totalAPaise: Long,
    val totalBPaise: Long,
    val txCountA: Int,
    val txCountB: Int,
    val dailyAvgAPaise: Long,
    val dailyAvgBPaise: Long,
    val categoryDiffs: List<CategoryMonthDiff>
) {
    val deltaPaise: Long
        get() = totalAPaise - totalBPaise

    val deltaPercent: Int
        get() = when {
            totalBPaise > 0L -> ((deltaPaise.toDouble() / totalBPaise.toDouble()) * PERCENT_SCALE).toInt()
            totalAPaise > 0L -> FULL_PERCENT
            else -> 0
        }

    companion object {
        private const val PERCENT_SCALE = 100.0
        private const val FULL_PERCENT = 100
    }
}

/**
 * Pure computation engine for comparing expenses between any two user-selected [YearMonth]s.
 */
object MonthComparisonEngine {

    fun availableExpenseMonths(
        transactions: List<TransactionEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<YearMonth> {
        val currentYm = Instant.ofEpochMilli(nowMillis).atZone(zoneId).let { YearMonth.of(it.year, it.monthValue) }
        val months = LinkedHashSet<YearMonth>()
        months.add(currentYm)
        months.add(currentYm.minusMonths(1))
        for (tx in transactions) {
            if (tx.type != TxType.EXPENSE) continue
            if (!LedgerQueries.isCounted(tx, nowMillis, zoneId)) continue
            val ym = Instant.ofEpochMilli(tx.dateMillis).atZone(zoneId).let { YearMonth.of(it.year, it.monthValue) }
            if (!ym.isAfter(currentYm)) {
                months.add(ym)
            }
        }
        return months.sortedDescending()
    }

    fun formatMonthLabel(ym: YearMonth): String {
        val monthFull = ym.month.getDisplayName(TextStyle.FULL, Locale.US)
        return "$monthFull ${ym.year}"
    }

    fun formatShortMonth(ym: YearMonth): String {
        val monthShort = ym.month.getDisplayName(TextStyle.SHORT, Locale.US)
        return "$monthShort ${ym.year}"
    }

    fun compareMonths(
        transactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
        monthA: YearMonth,
        monthB: YearMonth,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): MonthComparisonResult {
        val catById = categories.associateBy { it.id }
        val rangeA = monthRangeMillis(monthA, zoneId)
        val rangeB = monthRangeMillis(monthB, zoneId)

        var totalA = 0L
        var totalB = 0L
        var countA = 0
        var countB = 0

        val catA = hashMapOf<Long, Long>()
        val catB = hashMapOf<Long, Long>()
        val subA = hashMapOf<Long, MutableMap<String, Long>>()
        val subB = hashMapOf<Long, MutableMap<String, Long>>()

        for (tx in transactions) {
            if (tx.type != TxType.EXPENSE) continue
            if (!LedgerQueries.isCounted(tx, nowMillis, zoneId)) continue

            val inA = tx.dateMillis in rangeA
            val inB = tx.dateMillis in rangeB
            if (!inA && !inB) continue

            val cat = catById[tx.categoryId]
            val rootId = cat?.parentCategoryId ?: tx.categoryId
            val subName = if (cat?.parentCategoryId != null) cat.name else "General"
            val paise = tx.effectiveAmountPaise

            if (inA) {
                totalA += paise
                countA++
                catA[rootId] = (catA[rootId] ?: 0L) + paise
                val map = subA.getOrPut(rootId) { hashMapOf() }
                map[subName] = (map[subName] ?: 0L) + paise
            }
            if (inB) {
                totalB += paise
                countB++
                catB[rootId] = (catB[rootId] ?: 0L) + paise
                val map = subB.getOrPut(rootId) { hashMapOf() }
                map[subName] = (map[subName] ?: 0L) + paise
            }
        }

        val allRootIds = LinkedHashSet<Long>().apply {
            addAll(catA.keys)
            addAll(catB.keys)
        }

        val diffs = allRootIds.map { rootId ->
            val rootCat = catById[rootId]
            val sA = subA[rootId].orEmpty()
            val sB = subB[rootId].orEmpty()
            val allSubNames = LinkedHashSet<String>().apply {
                addAll(sA.keys)
                addAll(sB.keys)
            }
            val subDiffs = allSubNames.map { sn ->
                SubcategoryMonthDiff(
                    name = sn,
                    amountAPaise = sA[sn] ?: 0L,
                    amountBPaise = sB[sn] ?: 0L
                )
            }.sortedByDescending { kotlin.math.max(it.amountAPaise, it.amountBPaise) }

            CategoryMonthDiff(
                categoryId = rootId,
                name = rootCat?.name ?: "Uncategorized",
                iconKey = rootCat?.iconKey ?: "category",
                amountAPaise = catA[rootId] ?: 0L,
                amountBPaise = catB[rootId] ?: 0L,
                subcategoryDiffs = subDiffs
            )
        }

        val daysA = effectiveDaysForMonth(monthA, nowMillis, zoneId)
        val daysB = effectiveDaysForMonth(monthB, nowMillis, zoneId)

        return MonthComparisonResult(
            monthA = monthA,
            monthB = monthB,
            labelA = formatMonthLabel(monthA),
            labelB = formatMonthLabel(monthB),
            shortA = formatShortMonth(monthA),
            shortB = formatShortMonth(monthB),
            totalAPaise = totalA,
            totalBPaise = totalB,
            txCountA = countA,
            txCountB = countB,
            dailyAvgAPaise = if (daysA > 0) totalA / daysA else 0L,
            dailyAvgBPaise = if (daysB > 0) totalB / daysB else 0L,
            categoryDiffs = diffs
        )
    }

    private fun monthRangeMillis(ym: YearMonth, zoneId: ZoneId): LongRange {
        val start = ym.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endExclusive = ym.plusMonths(1).atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        return start..(endExclusive - 1L)
    }

    private fun effectiveDaysForMonth(ym: YearMonth, nowMillis: Long, zoneId: ZoneId): Int {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val currentYm = YearMonth.of(today.year, today.monthValue)
        return if (ym == currentYm) today.dayOfMonth.coerceAtLeast(1) else ym.lengthOfMonth()
    }
}
