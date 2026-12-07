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
    private val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val monthFmt = SimpleDateFormat("yyyy-MM", Locale.US)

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

    fun compute(
        transactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
        rangeDays: Int?,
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
                val dow = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
                val hr = cal.get(Calendar.HOUR_OF_DAY)

                val hay = "${tx.title} ${tx.note} $parentName $subName".lowercase()
                val pipeParts = if (tx.note.contains("|")) tx.note.split("|").map { it.trim() } else emptyList()
                val pipeCity = pipeParts.firstOrNull { seg ->
                    seg.isNotBlank() &&
                        !seg.startsWith("Items:", ignoreCase = true) &&
                        OrderVaultStore.normalizeDistrict(seg).isNotBlank() &&
                        !seg.equals("Swiggy", true) && !seg.equals("Zomato", true) &&
                        !seg.equals("Zepto", true) && !seg.equals("Blinkit", true)
                }?.let { OrderVaultStore.normalizeDistrict(it) }

                val city = pipeCity ?: when {
                    hay.contains("karur") && !hay.contains("chennai") -> "Karur"
                    hay.contains("chennai") || hay.contains("cmrl") || hay.contains("mtc") -> "Chennai"
                    hay.contains("coimbatore") -> "Coimbatore"
                    hay.contains("trichy") || hay.contains("tiruchirappalli") -> "Tiruchirappalli"
                    hay.contains("madurai") -> "Madurai"
                    hay.contains("bengaluru") || hay.contains("bangalore") -> "Bengaluru"
                    else -> "Other"
                }

                val isSwiggy = hay.contains("swiggy")
                val isZomato = hay.contains("zomato")
                val isZepto = hay.contains("zepto")
                val isBlinkit = hay.contains("blinkit")
                val isOnline = isSwiggy || isZomato || isZepto || isBlinkit || hay.contains("online order") || !tx.sourceOrderId.isNullOrBlank()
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

        val cityTotals = enriched.groupBy { it.city }
            .mapValues { (_, list) -> list.sumOf { it.tx.amount } }
            .toList()
            .sortedByDescending { it.second }
            .toMap()

        val karurSpend = cityTotals["Karur"] ?: 0.0
        val chennaiSpend = cityTotals["Chennai"] ?: 0.0
        val otherCitySpend = enriched.filter { it.city != "Karur" && it.city != "Chennai" }.sumOf { it.tx.amount }

        val currentMonthKey = monthFmt.format(Date())
        val rawByMonth = enriched.groupBy { it.monthKey }.toSortedMap()
        val contiguousKeys = buildContiguousMonths(rawByMonth.keys.toList(), currentMonthKey)

        val monthlyBars = contiguousKeys.map { m ->
            val list = rawByMonth[m].orEmpty()
            MonthlyBar(
                monthKey = m,
                normal = list.filter { !it.isOnline }.sumOf { it.tx.amount },
                online = list.filter { it.isOnline }.sumOf { it.tx.amount }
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
            val curV = rawByMonth[curM]?.sumOf { it.tx.amount } ?: 0.0
            val prevV = rawByMonth[prevM]?.sumOf { it.tx.amount } ?: 0.0
            momLabel = curM
            momPct = if (prevV > 0) ((curV - prevV) / prevV) * 100.0 else 0.0
        } else if (momKeys.size == 1) {
            momLabel = momKeys.first()
        }

        val byDay = enriched.groupBy { it.dateKey }.mapValues { (_, l) -> l.sumOf { it.tx.amount } }
        val peakEntry = byDay.maxByOrNull { it.value }
        val peakDayLabel = if (peakEntry != null) "${peakEntry.key} · ₹${peakEntry.value.toInt()}" else "—"

        val wkndRows = enriched.filter { it.dow >= 5 }
        val wkdayRows = enriched.filter { it.dow < 5 }
        val wkndDays = wkndRows.map { it.dateKey }.toSet().size.coerceAtLeast(1)
        val wkdayDays = wkdayRows.map { it.dateKey }.toSet().size.coerceAtLeast(1)
        val weekendAvg = wkndRows.sumOf { it.tx.amount } / wkndDays
        val weekdayAvg = wkdayRows.sumOf { it.tx.amount } / wkdayDays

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

        val dowTotals = MutableList(7) { 0.0 }
        enriched.forEach { dowTotals[it.dow] += it.tx.amount }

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

        val topHabits = enriched
            .groupBy { it.tx.title.ifBlank { it.subCategory.ifBlank { it.parentCategory } } }
            .map { (title, list) -> HabitStat(title, list.size, list.sumOf { it.tx.amount }) }
            .sortedByDescending { it.count }
            .take(10)

        val largestExpenses = enriched.sortedByDescending { it.tx.amount }.take(10)

        val monthCount = contiguousKeys.size.coerceAtLeast(1)
        val avgMoOnline = onlineRows.sumOf { it.tx.amount } / monthCount
        val avgMoSnacksTea = enriched.filter {
            it.parentCategory.contains("snack", true) || it.parentCategory.contains("tea", true) || it.parentCategory.contains("coffee", true)
        }.sumOf { it.tx.amount } / monthCount
        val avgMoShopEnt = enriched.filter {
            it.parentCategory.contains("shop", true) || it.parentCategory.contains("entertain", true) || it.parentCategory.contains("trip", true)
        }.sumOf { it.tx.amount } / monthCount

        // Use contiguous completed months (if available) for 3-Month Run Rate & Momentum
        val runRatePoolKeys = if (completedKeys.isNotEmpty()) completedKeys else contiguousKeys
        val last3Months = runRatePoolKeys.takeLast(3)
        val prior3Months = runRatePoolKeys.dropLast(3).takeLast(3)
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
