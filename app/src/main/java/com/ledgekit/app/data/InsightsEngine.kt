package com.ledgekit.app.data

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

data class EnrichedExpense(
    val tx: TransactionEntity,
    val parentCategory: String,
    val subCategory: String,
    val dateKey: String,   // yyyy-MM-dd
    val monthKey: String,  // yyyy-MM
    val dow: Int,          // 0=Mon..6=Sun
    val hour: Int,
    val city: String,
    val isOnline: Boolean,
    val platform: String,
    val restaurant: String,
    val isFoodCategory: Boolean
)

data class RestaurantStat(val name: String, val platform: String, val orders: Int, val total: Double)
data class HabitStat(val title: String, val count: Int, val total: Double)
data class MonthlyBar(val monthKey: String, val normal: Double, val online: Double)
data class MomentumRow(val category: String, val priorAvg: Double, val recentAvg: Double, val changePct: Double)

data class ExpenseIntelligence(
    val totalSpend: Double,
    val txCount: Int,
    val activeDays: Int,
    val avgDaily: Double,
    val avgTx: Double,
    val onlineSpend: Double,
    val onlineCount: Int,
    val normalFoodSpend: Double,
    val normalFoodCount: Int,
    val swiggySpend: Double,
    val swiggyCount: Int,
    val zomatoSpend: Double,
    val zomatoCount: Int,
    val cityTotals: Map<String, Double>,
    val karurSpend: Double,
    val chennaiSpend: Double,
    val otherCitySpend: Double,
    val momLatestLabel: String,
    val momPct: Double?,
    val peakDayLabel: String,
    val weekendAvg: Double,
    val weekdayAvg: Double,
    val onlineCadenceText: String,
    val monthlyBars: List<MonthlyBar>,
    val dowTotals: List<Double>,
    val todNormal: List<Double>,
    val todOnline: List<Double>,
    val ticketBucketSums: List<Double>,
    val ticketBucketCounts: List<Int>,
    val topRestaurants: List<RestaurantStat>,
    val topHabits: List<HabitStat>,
    val largestExpenses: List<EnrichedExpense>,
    val avgMonthlyOnline: Double,
    val avgMonthlySnacksTea: Double,
    val avgMonthlyShopEnt: Double,
    val lifestyleRunRateMo: Double,
    val totalRunRateMo: Double,
    val essentialSpend: Double,
    val discretionarySpend: Double,
    val momentum: List<MomentumRow>
)

object InsightsEngine {
    private val dateFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)
    private val monthFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM", Locale.US)

    private fun buildContiguousMonths(sortedKeys: List<String>, currentMonthKey: String): List<String> {
        if (sortedKeys.isEmpty()) return emptyList()
        val firstParts = sortedKeys.first().split("-")
        val lastKey = maxOf(sortedKeys.last(), currentMonthKey)
        val lastParts = lastKey.split("-")
        if (firstParts.size != 2 || lastParts.size != 2) return sortedKeys
        var y = firstParts[0].toIntOrNull() ?: return sortedKeys
        var m = firstParts[1].toIntOrNull() ?: return sortedKeys
        val endY = lastParts[0].toIntOrNull() ?: return sortedKeys
        val endM = lastParts[1].toIntOrNull() ?: return sortedKeys

        val out = mutableListOf<String>()
        var guard = 0
        while ((y < endY || (y == endY && m <= endM)) && guard < 120) {
            out.add(String.format(Locale.US, "%04d-%02d", y, m))
            m++
            if (m > 12) {
                m = 1
                y++
            }
            guard++
        }
        return out
    }

    private fun sumMajor(rows: List<EnrichedExpense>): Double =
        Money.fromPaise(rows.sumOf { it.tx.effectiveAmountPaise })

    fun compute(
        transactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
        rangeDays: Int?,
        excludeFixed: Boolean,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        rangeOverride: TimeRange? = null,
        currencySymbol: String = "₹"
    ): ExpenseIntelligence {
        val catMap = categories.associateBy { it.id }
        val range = rangeOverride ?: if (rangeDays != null) {
            LedgerQueries.rollingDays(rangeDays, nowMillis, zoneId)
        } else {
            LedgerQueries.allTime(nowMillis, zoneId)
        }

        val enriched = transactions
            .filter { tx ->
                LedgerQueries.isCounted(tx, nowMillis, zoneId) &&
                    tx.type == TxType.EXPENSE &&
                    tx.dateMillis in range
            }
            .map { tx ->
                val cat = catMap[tx.categoryId]
                val parent = cat?.parentCategoryId?.let { catMap[it] }
                val parentName = parent?.name ?: cat?.name ?: "Other"
                val subName = if (parent != null) (cat?.name ?: "") else ""

                val zdt = Instant.ofEpochMilli(tx.dateMillis).atZone(zoneId)
                val dKey = dateFmt.format(zdt)
                val mKey = monthFmt.format(zdt)
                val dow = zdt.dayOfWeek.value - 1
                val hr = zdt.hour

                val hay = "${tx.title} ${tx.note} $parentName $subName".lowercase()
                val pipeParts = if (tx.note.contains("|")) tx.note.split("|").map { it.trim() } else emptyList()
                val pipeCity = pipeParts.firstOrNull { seg ->
                    seg.isNotBlank() &&
                        !seg.startsWith("Items:", ignoreCase = true) &&
                        OrderVaultStore.normalizeDistrict(seg).isNotBlank() &&
                        !seg.equals("Swiggy", true) && !seg.equals("Zomato", true) &&
                        !seg.equals("Zepto", true) && !seg.equals("Blinkit", true)
                }?.let { OrderVaultStore.normalizeDistrict(it) }

                val city = pipeCity ?: OrderVaultStore.normalizeDistrict(hay).ifBlank { "Other" }

                val isSwiggy = hay.contains("swiggy")
                val isZomato = hay.contains("zomato")
                val isZepto = hay.contains("zepto")
                val isBlinkit = hay.contains("blinkit")
                val isOnline = isSwiggy || isZomato || isZepto || isBlinkit || hay.contains("online order") || OrderVaultStore.hasOrderVaultLink(tx.sourceOrderId)
                val platform = when {
                    isSwiggy -> "Swiggy"
                    isZomato -> "Zomato"
                    isZepto -> "Zepto"
                    isBlinkit -> "Blinkit"
                    isOnline -> "Online"
                    else -> ""
                }

                var restaurant = ""
                if (isOnline && pipeParts.size >= 2) {
                    val seg1 = pipeParts[1]
                    val isInvalidMerch = seg1.isBlank() ||
                        seg1.startsWith("Items:", ignoreCase = true) ||
                        seg1.equals(platform, ignoreCase = true) ||
                        OrderVaultStore.normalizeDistrict(seg1).equals(seg1, ignoreCase = true)
                    if (!isInvalidMerch) restaurant = seg1
                }

                val isFood = parentName.contains("food", true) ||
                    parentName.contains("snack", true) ||
                    parentName.contains("tea", true) ||
                    parentName.contains("coffee", true) ||
                    subName.contains("delivery", true)

                EnrichedExpense(
                    tx = tx,
                    parentCategory = parentName,
                    subCategory = subName,
                    dateKey = dKey,
                    monthKey = mKey,
                    dow = dow,
                    hour = hr,
                    city = city,
                    isOnline = isOnline,
                    platform = platform,
                    restaurant = restaurant,
                    isFoodCategory = isFood
                )
            }
            .filter { e ->
                if (!excludeFixed) true
                else !LedgerQueries.isFixedExpenseCategory(e.parentCategory, e.subCategory)
            }

        val totalSpendPaise = enriched.sumOf { it.tx.effectiveAmountPaise }
        val totalSpend = Money.fromPaise(totalSpendPaise)
        val txCount = enriched.size
        val activeDays = enriched.map { it.dateKey }.toSet().size
        val avgDaily = if (activeDays > 0) totalSpend / activeDays else 0.0
        val avgTx = if (txCount > 0) totalSpend / txCount else 0.0

        val onlineRows = enriched.filter { it.isOnline }
        val normalFoodRows = enriched.filter { it.isFoodCategory && !it.isOnline }
        val swiggyRows = onlineRows.filter { it.platform == "Swiggy" }
        val zomatoRows = onlineRows.filter { it.platform == "Zomato" }

        val cityTotals = enriched.groupBy { it.city }
            .mapValues { (_, list) -> sumMajor(list) }
            .toList()
            .sortedByDescending { it.second }
            .toMap()

        val karurSpend = cityTotals["Karur"] ?: 0.0
        val chennaiSpend = cityTotals["Chennai"] ?: 0.0
        val otherCitySpend = sumMajor(enriched.filter { it.city != "Karur" && it.city != "Chennai" })

        val currentMonthKey = monthFmt.format(Instant.ofEpochMilli(nowMillis).atZone(zoneId))
        val rawByMonth = enriched.groupBy { it.monthKey }.toSortedMap()
        val contiguousKeys = buildContiguousMonths(rawByMonth.keys.toList(), currentMonthKey)

        val monthlyBars = contiguousKeys.map { m ->
            val list = rawByMonth[m].orEmpty()
            MonthlyBar(
                monthKey = m,
                normal = sumMajor(list.filter { !it.isOnline }),
                online = sumMajor(list.filter { it.isOnline })
            )
        }

        // Compare the two most recent COMPLETED months so a partial current month doesn't skew MoM
        val completedKeys = contiguousKeys.filter { it < currentMonthKey }
        val momKeys = if (completedKeys.size >= 2) completedKeys else contiguousKeys
        var momLabel = "—"
        var momPct: Double? = null
        if (momKeys.size >= 2) {
            val curM = momKeys.last()
            val prevM = momKeys[momKeys.size - 2]
            val curV = rawByMonth[curM]?.let { sumMajor(it) } ?: 0.0
            val prevV = rawByMonth[prevM]?.let { sumMajor(it) } ?: 0.0
            momLabel = curM
            momPct = if (prevV > 0.0) ((curV - prevV) / prevV) * 100.0 else null
        } else if (momKeys.size == 1) {
            momLabel = momKeys.first()
        }

        val byDay = enriched.groupBy { it.dateKey }.mapValues { (_, l) -> sumMajor(l) }
        val peakEntry = byDay.maxByOrNull { it.value }
        val peakDayLabel = if (peakEntry != null) "${peakEntry.key} · $currencySymbol${peakEntry.value.toInt()}" else "—"

        val wkndRows = enriched.filter { it.dow >= 5 }
        val wkdayRows = enriched.filter { it.dow < 5 }
        val wkndDays = wkndRows.map { it.dateKey }.toSet().size.coerceAtLeast(1)
        val wkdayDays = wkdayRows.map { it.dateKey }.toSet().size.coerceAtLeast(1)
        val weekendAvg = sumMajor(wkndRows) / wkndDays
        val weekdayAvg = sumMajor(wkdayRows) / wkdayDays

        val onlineCadenceText = if (onlineRows.size >= 2) {
            val minT = onlineRows.minOf { it.tx.dateMillis }
            val maxT = onlineRows.maxOf { it.tx.dateMillis }
            val spanDays = ((maxT - minT) / 86_400_000.0).coerceAtLeast(1.0)
            val every = spanDays / (onlineRows.size - 1).coerceAtLeast(1)
            val avgO = sumMajor(onlineRows) / onlineRows.size
            "1 order / ${String.format(Locale.US, "%.1f", every)}d · $currencySymbol${avgO.toInt()} avg"
        } else if (onlineRows.size == 1) {
            "1 order · $currencySymbol${Money.fromPaise(onlineRows.first().tx.effectiveAmountPaise).toInt()}"
        } else "No online orders"

        val dowTotalsPaise = LongArray(7)
        enriched.forEach { dowTotalsPaise[it.dow] += it.tx.effectiveAmountPaise }
        val dowTotals = dowTotalsPaise.map { Money.fromPaise(it) }

        val todNormPaise = LongArray(4)
        val todOnPaise = LongArray(4)
        enriched.forEach { e ->
            val idx = when (e.hour) {
                in 5..10 -> 0
                in 11..15 -> 1
                in 16..19 -> 2
                else -> 3
            }
            if (e.isOnline) todOnPaise[idx] += e.tx.effectiveAmountPaise else todNormPaise[idx] += e.tx.effectiveAmountPaise
        }
        val todNorm = todNormPaise.map { Money.fromPaise(it) }
        val todOn = todOnPaise.map { Money.fromPaise(it) }

        val bSumsPaise = LongArray(5)
        val bCnts = MutableList(5) { 0 }
        enriched.forEach { e ->
            val p = e.tx.effectiveAmountPaise
            val idx = when {
                p < 5_000L -> 0
                p < 15_000L -> 1
                p < 50_000L -> 2
                p < 200_000L -> 3
                else -> 4
            }
            bSumsPaise[idx] += p
            bCnts[idx] += 1
        }
        val bSums = bSumsPaise.map { Money.fromPaise(it) }

        val topRestaurants = onlineRows
            .filter { it.restaurant.isNotBlank() }
            .groupBy { it.restaurant }
            .map { (name, list) ->
                RestaurantStat(
                    name = name,
                    platform = list.first().platform,
                    orders = list.size,
                    total = sumMajor(list)
                )
            }
            .sortedByDescending { it.total }
            .take(10)

        val topHabits = enriched
            .groupBy { it.tx.title.ifBlank { it.subCategory.ifBlank { it.parentCategory } } }
            .map { (title, list) -> HabitStat(title, list.size, sumMajor(list)) }
            .sortedByDescending { it.count }
            .take(10)

        val largestExpenses = enriched.sortedByDescending { it.tx.effectiveAmountPaise }.take(10)

        val monthCount = contiguousKeys.size.coerceAtLeast(1)
        val avgMoOnline = sumMajor(onlineRows) / monthCount
        val avgMoSnacksTea = sumMajor(enriched.filter {
            it.parentCategory.contains("snack", true) || it.parentCategory.contains("tea", true) || it.parentCategory.contains("coffee", true)
        }) / monthCount
        val avgMoShopEnt = sumMajor(enriched.filter {
            it.parentCategory.contains("shop", true) || it.parentCategory.contains("entertain", true) || it.parentCategory.contains("trip", true)
        }) / monthCount

        // Use contiguous completed months (if available) for 3-Month Run Rate & Momentum
        val runRatePoolKeys = if (completedKeys.isNotEmpty()) completedKeys else contiguousKeys
        val last3Months = runRatePoolKeys.takeLast(3)
        val prior3Months = runRatePoolKeys.dropLast(3).takeLast(3)
        val last3Rows = enriched.filter { it.monthKey in last3Months }
        val prior3Rows = enriched.filter { it.monthKey in prior3Months }
        val l3Div = last3Months.size.coerceAtLeast(1)
        val p3Div = prior3Months.size.coerceAtLeast(1)

        val totalRunRateMo = sumMajor(last3Rows) / l3Div
        val lifestyleRunRateMo = sumMajor(last3Rows.filter {
            !LedgerQueries.isFixedExpenseCategory(it.parentCategory, it.subCategory)
        }) / l3Div

        val essentialSpendPaise = enriched.filter {
            val p = it.parentCategory.lowercase()
            p.contains("rent") || p.contains("bill") || p.contains("housing") || p.contains("grocer") ||
                p.contains("home") || p.contains("medical") || p.contains("health") || p.contains("transport") || p.contains("vehicle")
        }.sumOf { it.tx.effectiveAmountPaise }
        val essentialSpend = Money.fromPaise(essentialSpendPaise)
        val discretionarySpend = Money.fromPaise((totalSpendPaise - essentialSpendPaise).coerceAtLeast(0L))

        val allCats = (last3Rows.map { it.parentCategory } + prior3Rows.map { it.parentCategory }).toSet()
        val momentum = if (prior3Months.isNotEmpty()) {
            allCats.map { cat ->
                val pAvg = sumMajor(prior3Rows.filter { it.parentCategory == cat }) / p3Div
                val rAvg = sumMajor(last3Rows.filter { it.parentCategory == cat }) / l3Div
                val pct = if (pAvg > 0) ((rAvg - pAvg) / pAvg) * 100.0 else if (rAvg > 0) 100.0 else 0.0
                MomentumRow(cat, pAvg, rAvg, pct)
            }.filter { it.recentAvg > 200 || it.priorAvg > 200 }
                .sortedByDescending { abs(it.changePct) }
                .take(8)
        } else emptyList()

        return ExpenseIntelligence(
            totalSpend = totalSpend,
            txCount = txCount,
            activeDays = activeDays,
            avgDaily = avgDaily,
            avgTx = avgTx,
            onlineSpend = sumMajor(onlineRows),
            onlineCount = onlineRows.size,
            normalFoodSpend = sumMajor(normalFoodRows),
            normalFoodCount = normalFoodRows.size,
            swiggySpend = sumMajor(swiggyRows),
            swiggyCount = swiggyRows.size,
            zomatoSpend = sumMajor(zomatoRows),
            zomatoCount = zomatoRows.size,
            cityTotals = cityTotals,
            karurSpend = karurSpend,
            chennaiSpend = chennaiSpend,
            otherCitySpend = otherCitySpend,
            momLatestLabel = momLabel,
            momPct = momPct,
            peakDayLabel = peakDayLabel,
            weekendAvg = weekendAvg,
            weekdayAvg = weekdayAvg,
            onlineCadenceText = onlineCadenceText,
            monthlyBars = monthlyBars,
            dowTotals = dowTotals,
            todNormal = todNorm,
            todOnline = todOn,
            ticketBucketSums = bSums,
            ticketBucketCounts = bCnts,
            topRestaurants = topRestaurants,
            topHabits = topHabits,
            largestExpenses = largestExpenses,
            avgMonthlyOnline = avgMoOnline,
            avgMonthlySnacksTea = avgMoSnacksTea,
            avgMonthlyShopEnt = avgMoShopEnt,
            lifestyleRunRateMo = lifestyleRunRateMo,
            totalRunRateMo = totalRunRateMo,
            essentialSpend = essentialSpend,
            discretionarySpend = discretionarySpend,
            momentum = momentum
        )
    }
}
