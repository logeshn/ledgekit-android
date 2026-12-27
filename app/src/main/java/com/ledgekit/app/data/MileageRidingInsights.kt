package com.ledgekit.app.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class RidingStyleTag(val label: String, val shortLabel: String) {
    SMOOTH_ECO("Smooth Eco", "Eco"),
    BALANCED("Balanced", "Balanced"),
    HEAVY_CITY("Heavy City", "Heavy"),
    BASELINE("Baseline", "Baseline"),
    EXCLUDED("Flagged", "Flagged")
}

data class RidingDayRow(
    val lapIndex: Int,
    val endEventId: String,
    val endTimestampMs: Long,
    val startTimestampMs: Long?,
    val dateShort: String,
    val weekdayShort: String,
    val isWeekend: Boolean,
    val startOdo: Double,
    val endOdo: Double,
    val distanceKm: Double,
    val daysElapsed: Double?,
    val kmPerDay: Double?,
    val liters: Double,
    val costInr: Double,
    val pricePerLiter: Double,
    val mileageKmPerL: Double,
    val costPerKm: Double,
    val deltaVsAvgKmPerL: Double?,
    val deltaVsAvgPct: Double?,
    val style: RidingStyleTag,
    val loadTag: LapLoadTag,
    val terrainTag: LapTerrainTag,
    val routeTag: LapRouteTag,
    val city: String,
    val note: String,
    val isExcluded: Boolean,
    val isAnomaly: Boolean,
    val ridingNote: String
)

data class RidingStyleDna(
    val score: Int,
    val headline: String,
    val ecoCount: Int,
    val balancedCount: Int,
    val heavyCount: Int,
    val ecoPct: Int,
    val balancedPct: Int,
    val heavyPct: Int,
    val consistencySpreadKmPerL: Double,
    val avgDailyKm: Double?,
    val avgRefillEveryDays: Double?,
    val avgCostPerKm: Double?,
    val weightedAvgKmPerL: Double?
)

data class RidingPatternBreakdown(
    val weekdayAvgKmPerL: Double?,
    val weekdayCount: Int,
    val weekendAvgKmPerL: Double?,
    val weekendCount: Int,
    val smallFillAvgKmPerL: Double?,
    val smallFillCount: Int,
    val largerFillAvgKmPerL: Double?,
    val largerFillCount: Int,
    val bestStretch: RidingDayRow?,
    val worstStretch: RidingDayRow?,
    val projectedMonthlyKm: Double?,
    val projectedMonthlySpendInr: Double?
)

data class RidingInsightTip(
    val title: String,
    val detail: String,
    val isPositive: Boolean
)

data class MileageRidingReport(
    val rowsDesc: List<RidingDayRow>,
    val dna: RidingStyleDna,
    val patterns: RidingPatternBreakdown,
    val tips: List<RidingInsightTip>
)

/**
 * Pure-JVM analytics engine that turns completed Reserve Lab laps into
 * a day-by-day riding table, Riding Style DNA score, pattern comparisons,
 * and coaching insights.
 */
object MileageRidingInsights {
    private const val MILLIS_PER_DAY = 86_400_000.0
    private const val ECO_DELTA_PCT = 5.0
    private const val HEAVY_DELTA_PCT = -8.0
    private const val SMALL_FILL_THRESHOLD_L = 1.25
    private const val DAYS_PER_MONTH = 30.0

    fun compute(summary: ReserveLabSummary): MileageRidingReport {
        val sortedEvents = ReserveLabStore.sortChronological(summary.eventsDesc)
        val startTimestampByEndId = mapLapStartTimestamps(sortedEvents)
        val eventsById = sortedEvents.associateBy { it.id }
        val weightedAvg = summary.weightedAvgMileage
        val validLapCount = summary.validLapCount

        val dateFmt = SimpleDateFormat("dd MMM", Locale.US)
        val weekdayFmt = SimpleDateFormat("EEE", Locale.US)

        val rowsChrono = summary.lapsChrono.map { lap ->
            val endEvent = eventsById[lap.endEventId]
            val endTs = endEvent?.timestampMs ?: 0L
            val startTs = startTimestampByEndId[lap.endEventId]
            val daysElapsed = computeDaysElapsed(startTs, endTs)
            val kmPerDay = if (daysElapsed != null && daysElapsed > 0.0) {
                lap.distanceKm / daysElapsed
            } else {
                null
            }

            val deltaKmPerL = if (weightedAvg != null && weightedAvg > 0.0 && validLapCount >= 2) {
                lap.mileageKmPerL - weightedAvg
            } else {
                null
            }
            val deltaPct = if (deltaKmPerL != null && weightedAvg != null && weightedAvg > 0.0) {
                (deltaKmPerL / weightedAvg) * 100.0
            } else {
                null
            }

            val style = classifyStyle(
                isExcluded = lap.isExcluded,
                validLapCount = validLapCount,
                deltaPct = deltaPct
            )

            val cal = Calendar.getInstance().apply { timeInMillis = endTs }
            val dayOfWeek = cal.get(Calendar.DAY_OF_WEEK)
            val isWeekend = dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY
            val dateShort = if (endTs > 0L) dateFmt.format(Date(endTs)) else "Lap #${lap.index}"
            val weekdayShort = if (endTs > 0L) weekdayFmt.format(Date(endTs)) else "—"

            val ridingNote = buildRidingNote(
                style = style,
                lap = lap,
                kmPerDay = kmPerDay,
                deltaKmPerL = deltaKmPerL,
                userNote = endEvent?.note.orEmpty()
            )

            RidingDayRow(
                lapIndex = lap.index,
                endEventId = lap.endEventId,
                endTimestampMs = endTs,
                startTimestampMs = startTs,
                dateShort = dateShort,
                weekdayShort = weekdayShort,
                isWeekend = isWeekend,
                startOdo = lap.startOdo,
                endOdo = lap.endOdo,
                distanceKm = lap.distanceKm,
                daysElapsed = daysElapsed,
                kmPerDay = kmPerDay,
                liters = lap.liters,
                costInr = lap.costInr,
                pricePerLiter = lap.avgPricePerLiter,
                mileageKmPerL = lap.mileageKmPerL,
                costPerKm = lap.costPerKm,
                deltaVsAvgKmPerL = deltaKmPerL,
                deltaVsAvgPct = deltaPct,
                style = style,
                loadTag = lap.loadTag,
                terrainTag = lap.terrainTag,
                routeTag = lap.routeTag,
                city = lap.city,
                note = endEvent?.note.orEmpty(),
                isExcluded = lap.isExcluded,
                isAnomaly = lap.isAnomaly,
                ridingNote = ridingNote
            )
        }

        val validRows = rowsChrono.filterNot { it.isExcluded }
        val dna = computeDna(validRows, weightedAvg, summary.avgCostPerKm)
        val patterns = computePatterns(validRows, dna.avgDailyKm, summary.avgCostPerKm)
        val tips = computeTips(validRows, dna, patterns)

        return MileageRidingReport(
            rowsDesc = rowsChrono.reversed(),
            dna = dna,
            patterns = patterns,
            tips = tips
        )
    }

    private fun mapLapStartTimestamps(sortedEvents: List<ReserveLabEvent>): Map<String, Long> {
        val result = mutableMapOf<String, Long>()
        var lastReserveTs: Long? = null
        var lastReserveOdo: Double? = null
        var openLiters = 0.0

        for (event in sortedEvents) {
            if (event.type == ReserveLabEventType.FILL_UP) {
                if (lastReserveOdo != null) {
                    openLiters += event.liters
                }
            } else {
                val prevOdo = lastReserveOdo
                val prevTs = lastReserveTs
                if (prevOdo != null && prevTs != null && openLiters > 0.0 && event.odometerKm > prevOdo) {
                    result[event.id] = prevTs
                }
                lastReserveOdo = event.odometerKm
                lastReserveTs = event.timestampMs
                openLiters = 0.0
            }
        }
        return result
    }

    private fun computeDaysElapsed(startTs: Long?, endTs: Long): Double? {
        if (startTs == null || startTs <= 0L || endTs <= startTs) return null
        val rawDays = (endTs - startTs) / MILLIS_PER_DAY
        return max(0.25, rawDays)
    }

    private fun classifyStyle(
        isExcluded: Boolean,
        validLapCount: Int,
        deltaPct: Double?
    ): RidingStyleTag = when {
        isExcluded -> RidingStyleTag.EXCLUDED
        validLapCount < 2 || deltaPct == null -> RidingStyleTag.BASELINE
        deltaPct >= ECO_DELTA_PCT -> RidingStyleTag.SMOOTH_ECO
        deltaPct <= HEAVY_DELTA_PCT -> RidingStyleTag.HEAVY_CITY
        else -> RidingStyleTag.BALANCED
    }

    private fun computeDna(
        validRows: List<RidingDayRow>,
        weightedAvg: Double?,
        avgCostPerKm: Double?
    ): RidingStyleDna {
        if (validRows.isEmpty()) {
            return RidingStyleDna(
                score = 0,
                headline = "Building Baseline",
                ecoCount = 0,
                balancedCount = 0,
                heavyCount = 0,
                ecoPct = 0,
                balancedPct = 0,
                heavyPct = 0,
                consistencySpreadKmPerL = 0.0,
                avgDailyKm = null,
                avgRefillEveryDays = null,
                avgCostPerKm = avgCostPerKm,
                weightedAvgKmPerL = weightedAvg
            )
        }

        val ecoCount = validRows.count { it.style == RidingStyleTag.SMOOTH_ECO }
        val heavyCount = validRows.count { it.style == RidingStyleTag.HEAVY_CITY }
        val balancedCount = validRows.size - ecoCount - heavyCount

        val total = validRows.size.toDouble()
        val ecoPct = ((ecoCount / total) * 100.0).roundToInt()
        val heavyPct = ((heavyCount / total) * 100.0).roundToInt()
        val balancedPct = (100 - ecoPct - heavyPct).coerceIn(0, 100)

        val spread = if (validRows.size >= 2) {
            val mean = validRows.map { it.mileageKmPerL }.average()
            val variance = validRows.map { (it.mileageKmPerL - mean) * (it.mileageKmPerL - mean) }.average()
            sqrt(variance)
        } else {
            0.0
        }

        val timedRows = validRows.filter { it.daysElapsed != null && it.daysElapsed > 0.0 }
        val totalDays = timedRows.sumOf { it.daysElapsed ?: 0.0 }
        val totalTimedDist = timedRows.sumOf { it.distanceKm }
        val avgDailyKm = if (totalDays > 0.0) totalTimedDist / totalDays else null
        val avgRefillDays = if (timedRows.isNotEmpty() && totalDays > 0.0) {
            totalDays / timedRows.size.toDouble()
        } else {
            null
        }

        val rawScore = 76.0 +
            (ecoCount / total) * 20.0 +
            (balancedCount / total) * 6.0 -
            (heavyCount / total) * 18.0 -
            (spread * 1.2).coerceAtMost(12.0)
        val score = rawScore.roundToInt().coerceIn(40, 98)
        val headline = when {
            validRows.size < 2 -> "Building Baseline"
            score >= 84 -> "Smooth Commuter"
            score >= 70 -> "Balanced Rider"
            else -> "Spirited City Rider"
        }

        return RidingStyleDna(
            score = score,
            headline = headline,
            ecoCount = ecoCount,
            balancedCount = balancedCount,
            heavyCount = heavyCount,
            ecoPct = ecoPct,
            balancedPct = balancedPct,
            heavyPct = heavyPct,
            consistencySpreadKmPerL = spread,
            avgDailyKm = avgDailyKm,
            avgRefillEveryDays = avgRefillDays,
            avgCostPerKm = avgCostPerKm,
            weightedAvgKmPerL = weightedAvg
        )
    }

    private fun computePatterns(
        validRows: List<RidingDayRow>,
        avgDailyKm: Double?,
        avgCostPerKm: Double?
    ): RidingPatternBreakdown {
        val weekdayRows = validRows.filter { !it.isWeekend && it.endTimestampMs > 0L }
        val weekendRows = validRows.filter { it.isWeekend && it.endTimestampMs > 0L }
        val smallFillRows = validRows.filter { it.liters <= SMALL_FILL_THRESHOLD_L }
        val largerFillRows = validRows.filter { it.liters > SMALL_FILL_THRESHOLD_L }

        val projectedMonthlyKm = avgDailyKm?.let { it * DAYS_PER_MONTH }
        val projectedMonthlySpend = if (projectedMonthlyKm != null && avgCostPerKm != null) {
            projectedMonthlyKm * avgCostPerKm
        } else {
            null
        }

        return RidingPatternBreakdown(
            weekdayAvgKmPerL = weightedAverage(weekdayRows),
            weekdayCount = weekdayRows.size,
            weekendAvgKmPerL = weightedAverage(weekendRows),
            weekendCount = weekendRows.size,
            smallFillAvgKmPerL = weightedAverage(smallFillRows),
            smallFillCount = smallFillRows.size,
            largerFillAvgKmPerL = weightedAverage(largerFillRows),
            largerFillCount = largerFillRows.size,
            bestStretch = validRows.maxByOrNull { it.mileageKmPerL },
            worstStretch = validRows.minByOrNull { it.mileageKmPerL },
            projectedMonthlyKm = projectedMonthlyKm,
            projectedMonthlySpendInr = projectedMonthlySpend
        )
    }

    private fun weightedAverage(rows: List<RidingDayRow>): Double? {
        if (rows.isEmpty()) return null
        val liters = rows.sumOf { it.liters }
        if (liters <= 0.0) return null
        return rows.sumOf { it.distanceKm } / liters
    }

    private fun computeTips(
        validRows: List<RidingDayRow>,
        dna: RidingStyleDna,
        patterns: RidingPatternBreakdown
    ): List<RidingInsightTip> {
        if (validRows.size < 2) {
            return listOf(
                RidingInsightTip(
                    title = "Log 2+ reserve hits to unlock patterns",
                    detail = "Once you have two completed laps, LedgeKit classifies your Smooth Eco vs Heavy City stretches and computes riding pace.",
                    isPositive = true
                )
            )
        }

        val tips = mutableListOf<RidingInsightTip>()

        val ecoRows = validRows.filter { it.style == RidingStyleTag.SMOOTH_ECO }
        val heavyRows = validRows.filter { it.style == RidingStyleTag.HEAVY_CITY }
        if (ecoRows.isNotEmpty() && heavyRows.isNotEmpty()) {
            val ecoAvg = weightedAverage(ecoRows)
            val heavyAvg = weightedAverage(heavyRows)
            if (ecoAvg != null && heavyAvg != null && ecoAvg > heavyAvg) {
                val gain = ecoAvg - heavyAvg
                tips += RidingInsightTip(
                    title = "Smooth stretches gain +${fmt1(gain)} km/L",
                    detail = "Your Smooth Eco laps average ${fmt1(ecoAvg)} km/L vs ${fmt1(heavyAvg)} km/L on Heavy City runs. Steady throttle keeps running cost noticeably lower.",
                    isPositive = true
                )
            }
        }

        val wd = patterns.weekdayAvgKmPerL
        val we = patterns.weekendAvgKmPerL
        if (wd != null && we != null && abs(we - wd) >= 1.5) {
            val better = if (we > wd) "Weekend" else "Weekday"
            val diff = abs(we - wd)
            tips += RidingInsightTip(
                title = "$better rides are +${fmt1(diff)} km/L cleaner",
                detail = "Weekdays average ${fmt1(wd)} km/L (${patterns.weekdayCount} laps) compared to ${fmt1(we)} km/L on weekends (${patterns.weekendCount} laps).",
                isPositive = true
            )
        }

        val sm = patterns.smallFillAvgKmPerL
        val lg = patterns.largerFillAvgKmPerL
        if (sm != null && lg != null && abs(lg - sm) >= 1.5) {
            val betterLabel = if (lg > sm) "Larger fills (>1.25L)" else "Small top-ups (≤1.25L)"
            tips += RidingInsightTip(
                title = "$betterLabel track steadier",
                detail = "Larger fills average ${fmt1(lg)} km/L vs ${fmt1(sm)} km/L on small top-ups, which are more sensitive to reserve tap timing.",
                isPositive = lg >= sm
            )
        }

        if (dna.consistencySpreadKmPerL > 0.0) {
            val steady = dna.consistencySpreadKmPerL <= 3.5
            tips += RidingInsightTip(
                title = if (steady) {
                    "Consistent riding (±${fmt1(dna.consistencySpreadKmPerL)} km/L)"
                } else {
                    "Wide mileage swing (±${fmt1(dna.consistencySpreadKmPerL)} km/L)"
                },
                detail = if (steady) {
                    "Your throttle and route habits stay predictable across laps, making reserve estimates reliable."
                } else {
                    "Traffic, pillion load, or reserve-tap timing is causing noticeable lap-to-lap swings."
                },
                isPositive = steady
            )
        }

        return tips.take(3)
    }

    private fun buildRidingNote(
        style: RidingStyleTag,
        lap: ReserveLabLap,
        kmPerDay: Double?,
        deltaKmPerL: Double?,
        userNote: String
    ): String {
        val paceSnippet = kmPerDay?.let { "${it.roundToInt()} km/day" }
        val deltaSnippet = deltaKmPerL?.let { d ->
            val sign = if (d >= 0.0) "+" else ""
            "$sign${fmt1(d)} km/L vs avg"
        }
        val base = when (style) {
            RidingStyleTag.SMOOTH_ECO -> "Smooth, efficient stretch"
            RidingStyleTag.BALANCED -> "Steady everyday commute"
            RidingStyleTag.HEAVY_CITY -> "Stop-go traffic or brisk throttle"
            RidingStyleTag.EXCLUDED -> "Flagged gap — excluded from averages"
            RidingStyleTag.BASELINE -> "Baseline lap recorded"
        }
        val parts = buildList {
            add(base)
            if (deltaSnippet != null && style != RidingStyleTag.EXCLUDED) add(deltaSnippet)
            if (paceSnippet != null) add(paceSnippet)
            if (lap.terrainTag != LapTerrainTag.FLAT || lap.loadTag != LapLoadTag.SINGLE) {
                add("${lap.loadTag.label} · ${lap.terrainTag.label}")
            }
            if (userNote.isNotBlank()) add(userNote.trim())
        }
        return parts.joinToString(" · ")
    }

    private fun fmt1(value: Double): String =
        Money.formatNumber(value, maxDecimals = 1, grouped = false)
}
