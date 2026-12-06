package com.ledgekit.app.data

import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

data class EnrichedExpense(
    val tx: TransactionEntity,
    val parentCategory: String,
    val subCategory: String,
    val dateKey: String,   // yyyy-MM-dd
    val monthKey: String,  // yyyy-MM
    val dow: Int,          // 0=Mon..6=Sun
    val hour: Int,
    val city: String,      // Karur, Chennai, Other
    val isOnline: Boolean,
    val platform: String,  // Swiggy, Zomato, Zepto, Blinkit, Other, ""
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
    val dowTotals: List<Double>,        // Mon..Sun
    val todNormal: List<Double>,        // Morning, Afternoon, Evening, Night
    val todOnline: List<Double>,
    val ticketBucketSums: List<Double>, // <50, 50-150, 150-500, 500-2k, 2k+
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
    private val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val monthFmt = SimpleDateFormat("yyyy-MM", Locale.US)

    fun compute(
        transactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
        rangeDays: Int?, // null = All Time
        excludeFixed: Boolean
    ): ExpenseIntelligence {
        val catMap = categories.associateBy { it.id }
        val cutoffMillis = if (rangeDays != null) {
            System.currentTimeMillis() - rangeDays.toLong() * 86_400_000L
        } else 0L

        val enriched = transactions
            .filter { it.isPaid && it.type == TxType.EXPENSE && it.dateMillis >= cutoffMillis }
            .map { tx ->
                val cat = catMap[tx.categoryId]
                val parent = cat?.parentCategoryId?.let { catMap[it] }
                val parentName = parent?.name ?: cat?.name ?: "Other"
                val subName = if (parent != null) (cat?.name ?: "") else ""

                val cal = Calendar.getInstance().apply { timeInMillis = tx.dateMillis }
                val dKey = dateFmt.format(cal.time)
                val mKey = monthFmt.format(cal.time)
                val dow = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7 // Mon=0..Sun=6
                val hr = cal.get(Calendar.HOUR_OF_DAY)

                val hay = "${tx.title} ${tx.note} $parentName $subName".lowercase()
                val city = when {
                    hay.contains("karur") && !hay.contains("chennai") -> "Karur"
                    hay.contains("chennai") || hay.contains("cmrl") || hay.contains("mtc") -> "Chennai"
                    else -> "Other"
                }

                val isSwiggy = hay.contains("swiggy")
                val isZomato = hay.contains("zomato")
                val isZepto = hay.contains("zepto")
                val isBlinkit = hay.contains("blinkit")
                val isOnline = isSwiggy || isZomato || isZepto || isBlinkit || hay.contains("online order")
                val platform = when {
                    isSwiggy -> "Swiggy"
                    isZomato -> "Zomato"
                    isZepto -> "Zepto"
                    isBlinkit -> "Blinkit"
                    isOnline -> "Online"
                    else -> ""
                }

                var restaurant = ""
                if (isOnline && tx.note.contains("|")) {
                    val parts = tx.note.split("|").map { it.trim() }
                    if (parts.size >= 2) restaurant = parts[1]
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
                else !e.parentCategory.contains("rent", true) &&
                    !e.parentCategory.contains("business", true) &&
                    !e.subCategory.contains("rent", true)
            }

        val totalSpend = enriched.sumOf { it.tx.amount }
        val txCount = enriched.size
        val activeDays = enriched.map { it.dateKey }.toSet().size
        val avgDaily = if (activeDays > 0) totalSpend / activeDays else 0.0
        val avgTx = if (txCount > 0) totalSpend / txCount else 0.0

        val onlineRows = enriched.filter { it.isOnline }
        val normalFoodRows = enriched.filter { it.isFoodCategory && !it.isOnline }
        val swiggyRows = onlineRows.filter { it.platform == "Swiggy" }
        val zomatoRows = onlineRows.filter { it.platform == "Zomato" }

        val karurSpend = enriched.filter { it.city == "Karur" }.sumOf { it.tx.amount }
        val chennaiSpend = enriched.filter { it.city == "Chennai" }.sumOf { it.tx.amount }
        val otherCitySpend = enriched.filter { it.city == "Other" }.sumOf { it.tx.amount }

        // Monthly bars & MoM
        val byMonth = enriched.groupBy { it.monthKey }.toSortedMap()
        val monthlyBars = byMonth.map { (m, list) ->
            MonthlyBar(
                monthKey = m,
                normal = list.filter { !it.isOnline }.sumOf { it.tx.amount },
                online = list.filter { it.isOnline }.sumOf { it.tx.amount }
            )
        }

        val mKeys = byMonth.keys.toList()
        var momLabel = "—"
        var momPct: Double? = null
        if (mKeys.size >= 2) {
            val curM = mKeys.last()
            val prevM = mKeys[mKeys.size - 2]
            val curV = byMonth[curM]?.sumOf { it.tx.amount } ?: 0.0
            val prevV = byMonth[prevM]?.sumOf { it.tx.amount } ?: 0.0
            momLabel = curM
            momPct = if (prevV > 0) ((curV - prevV) / prevV) * 100.0 else 0.0
        } else if (mKeys.size == 1) {
            momLabel = mKeys.first()
        }

        // Peak day & Weekend vs Weekday
        val byDay = enriched.groupBy { it.dateKey }.mapValues { (_, l) -> l.sumOf { it.tx.amount } }
        val peakEntry = byDay.maxByOrNull { it.value }
        val peakDayLabel = if (peakEntry != null) "${peakEntry.key} · ₹${peakEntry.value.toInt()}" else "—"

        val wkndRows = enriched.filter { it.dow >= 5 }
        val wkdayRows = enriched.filter { it.dow < 5 }
        val wkndDays = wkndRows.map { it.dateKey }.toSet().size.coerceAtLeast(1)
        val wkdayDays = wkdayRows.map { it.dateKey }.toSet().size.coerceAtLeast(1)
        val weekendAvg = wkndRows.sumOf { it.tx.amount } / wkndDays
        val weekdayAvg = wkdayRows.sumOf { it.tx.amount } / wkdayDays

        // Online cadence
        val onlineCadenceText = if (onlineRows.size >= 2) {
            val minT = onlineRows.minOf { it.tx.dateMillis }
            val maxT = onlineRows.maxOf { it.tx.dateMillis }
            val spanDays = ((maxT - minT) / 86_400_000.0).coerceAtLeast(1.0)
            val every = spanDays / onlineRows.size
            val avgO = onlineRows.sumOf { it.tx.amount } / onlineRows.size
            "1 order / ${String.format(Locale.US, "%.1f", every)}d · ₹${avgO.toInt()} avg"
        } else if (onlineRows.size == 1) {
            "1 order · ₹${onlineRows.first().tx.amount.toInt()}"
        } else "No online orders"

        // Day of week totals
        val dowTotals = MutableList(7) { 0.0 }
        enriched.forEach { dowTotals[it.dow] += it.tx.amount }

        // Time of Day (Morning 5-11, Afternoon 11-16, Evening 16-20, Night 20-05)
        val todNorm = MutableList(4) { 0.0 }
        val todOn = MutableList(4) { 0.0 }
        enriched.forEach { e ->
            val idx = when (e.hour) {
                in 5..10 -> 0
                in 11..15 -> 1
                in 16..19 -> 2
                else -> 3
            }
            if (e.isOnline) todOn[idx] += e.tx.amount else todNorm[idx] += e.tx.amount
        }

        // Ticket size buckets
        val bSums = MutableList(5) { 0.0 }
        val bCnts = MutableList(5) { 0 }
        enriched.forEach { e ->
            val a = e.tx.amount
            val idx = when {
                a < 50 -> 0
                a < 150 -> 1
                a < 500 -> 2
                a < 2000 -> 3
                else -> 4
            }
            bSums[idx] += a
            bCnts[idx] += 1
        }

        // Top Restaurants
        val topRestaurants = onlineRows
            .filter { it.restaurant.isNotBlank() }
            .groupBy { it.restaurant }
            .map { (name, list) ->
                RestaurantStat(
                    name = name,
                    platform = list.first().platform,
                    orders = list.size,
                    total = list.sumOf { it.tx.amount }
                )
            }
            .sortedByDescending { it.total }
            .take(10)

        // Most Frequent Habits
        val topHabits = enriched
            .groupBy { it.tx.title.ifBlank { it.subCategory.ifBlank { it.parentCategory } } }
            .map { (title, list) -> HabitStat(title, list.size, list.sumOf { it.tx.amount }) }
            .sortedByDescending { it.count }
            .take(10)

        val largestExpenses = enriched.sortedByDescending { it.tx.amount }.take(10)

        // Monthly averages for What-If Simulator
        val monthCount = byMonth.size.coerceAtLeast(1)
        val avgMoOnline = onlineRows.sumOf { it.tx.amount } / monthCount
        val avgMoSnacksTea = enriched.filter {
            it.parentCategory.contains("snack", true) || it.parentCategory.contains("tea", true) || it.parentCategory.contains("coffee", true)
        }.sumOf { it.tx.amount } / monthCount
        val avgMoShopEnt = enriched.filter {
            it.parentCategory.contains("shop", true) || it.parentCategory.contains("entertain", true) || it.parentCategory.contains("trip", true)
        }.sumOf { it.tx.amount } / monthCount

        // 3-Month Run Rate & Momentum
        val last3Months = mKeys.takeLast(3)
        val prior3Months = mKeys.dropLast(3).takeLast(3)
        val last3Rows = enriched.filter { it.monthKey in last3Months }
        val prior3Rows = enriched.filter { it.monthKey in prior3Months }
        val l3Div = last3Months.size.coerceAtLeast(1)
        val p3Div = prior3Months.size.coerceAtLeast(1)

        val totalRunRateMo = last3Rows.sumOf { it.tx.amount } / l3Div
        val lifestyleRunRateMo = last3Rows.filter {
            !it.parentCategory.contains("rent", true) && !it.parentCategory.contains("business", true)
        }.sumOf { it.tx.amount } / l3Div

        val essentialSpend = enriched.filter {
            val p = it.parentCategory.lowercase()
            p.contains("rent") || p.contains("bill") || p.contains("housing") || p.contains("grocer") ||
                p.contains("home") || p.contains("medical") || p.contains("health") || p.contains("transport") || p.contains("vehicle")
        }.sumOf { it.tx.amount }
        val discretionarySpend = (totalSpend - essentialSpend).coerceAtLeast(0.0)

        val allCats = (last3Rows.map { it.parentCategory } + prior3Rows.map { it.parentCategory }).toSet()
        val momentum = if (prior3Months.isNotEmpty()) {
            allCats.map { cat ->
                val pAvg = prior3Rows.filter { it.parentCategory == cat }.sumOf { it.tx.amount } / p3Div
                val rAvg = last3Rows.filter { it.parentCategory == cat }.sumOf { it.tx.amount } / l3Div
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
            onlineSpend = onlineRows.sumOf { it.tx.amount },
            onlineCount = onlineRows.size,
            normalFoodSpend = normalFoodRows.sumOf { it.tx.amount },
            normalFoodCount = normalFoodRows.size,
            swiggySpend = swiggyRows.sumOf { it.tx.amount },
            swiggyCount = swiggyRows.size,
            zomatoSpend = zomatoRows.sumOf { it.tx.amount },
            zomatoCount = zomatoRows.size,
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
