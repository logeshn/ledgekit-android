package com.ledgekit.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class FuelFillEntry(
    val id: String = UUID.randomUUID().toString(),
    val vehicleName: String = "My Bike",
    val dateMillis: Long = System.currentTimeMillis(),
    val odometerKm: Double,
    val liters: Double,
    val amountPaid: Double,
    val pricePerLiter: Double,
    val isFullTank: Boolean = true,
    val note: String = "",
    val tripName: String = "",
    val missedPreviousFill: Boolean = false,
    val estimatedMissedLiters: Double = 0.0,
    val estimatedMissedSpend: Double = 0.0
)

data class FuelEntryMetrics(
    val entry: FuelFillEntry,
    val distanceSincePrevKm: Double?,
    val mileageKmPerL: Double?,
    val costPerKm: Double?,
    val isMissedFillGap: Boolean = false,
    val isAdaptedWithMissedEstimate: Boolean = false,
    val autoDetectedMissedLiters: Double? = null,
    val rawUnadjustedMileage: Double? = null
)

data class TripMileageSummary(
    val tripName: String,
    val fillCount: Int,
    val totalDistanceKm: Double,
    val totalLiters: Double,
    val totalSpend: Double,
    val avgMileageKmPerL: Double?,
    val avgCostPerKm: Double?
)

data class VehicleMileageSummary(
    val vehicleName: String,
    val fillCount: Int,
    val totalDistanceKm: Double,
    val totalLiters: Double,
    val totalSpend: Double,
    val averageMileageKmPerL: Double?,
    val latestMileageKmPerL: Double?,
    val bestMileageKmPerL: Double?,
    val avgCostPerKm: Double?,
    val entriesWithMetrics: List<FuelEntryMetrics>,
    val trips: List<TripMileageSummary> = emptyList(),
    val missedGapCount: Int = 0
)

object MileageStore {
    private const val PREFS_NAME = "ledgekit_mileage_store"
    private const val KEY_ENTRIES = "fuel_fill_entries_v1"
    private const val KEY_VEHICLES = "fuel_vehicles_v1"
    private const val KEY_LAST_PRICE = "last_fuel_price_v1"

    private val DEFAULT_VEHICLES = listOf("My Bike", "My Car")

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getLastFuelPrice(context: Context): Double =
        prefs(context).getFloat(KEY_LAST_PRICE, 102.5f).toDouble()

    fun setLastFuelPrice(context: Context, price: Double) {
        if (price > 0.0) {
            prefs(context).edit().putFloat(KEY_LAST_PRICE, price.toFloat()).apply()
        }
    }

    fun loadVehicles(context: Context): List<String> {
        val raw = prefs(context).getString(KEY_VEHICLES, null) ?: return DEFAULT_VEHICLES
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val v = arr.optString(i).trim()
                if (v.isNotBlank() && v !in list) list.add(v)
            }
            if (list.isEmpty()) DEFAULT_VEHICLES else list
        }.getOrDefault(DEFAULT_VEHICLES)
    }

    fun addVehicle(context: Context, rawName: String): List<String> {
        val name = rawName.trim()
        val current = loadVehicles(context).toMutableList()
        if (name.isNotBlank() && current.none { it.equals(name, ignoreCase = true) }) {
            current.add(name)
            val arr = JSONArray()
            current.forEach { arr.put(it) }
            prefs(context).edit().putString(KEY_VEHICLES, arr.toString()).apply()
        }
        return current
    }

    fun loadEntries(context: Context): List<FuelFillEntry> {
        val raw = prefs(context).getString(KEY_ENTRIES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val out = mutableListOf<FuelFillEntry>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(
                    FuelFillEntry(
                        id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                        vehicleName = o.optString("vehicleName").ifBlank { "My Bike" },
                        dateMillis = o.optLong("dateMillis", System.currentTimeMillis()),
                        odometerKm = o.optDouble("odometerKm", 0.0),
                        liters = o.optDouble("liters", 0.0),
                        amountPaid = o.optDouble("amountPaid", 0.0),
                        pricePerLiter = o.optDouble("pricePerLiter", 0.0),
                        isFullTank = o.optBoolean("isFullTank", true),
                        note = o.optString("note", ""),
                        tripName = o.optString("tripName", ""),
                        missedPreviousFill = o.optBoolean("missedPreviousFill", false),
                        estimatedMissedLiters = o.optDouble("estimatedMissedLiters", 0.0),
                        estimatedMissedSpend = o.optDouble("estimatedMissedSpend", 0.0)
                    )
                )
            }
            out.sortedByDescending { it.dateMillis }
        }.getOrDefault(emptyList())
    }

    private fun saveEntries(context: Context, entries: List<FuelFillEntry>) {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("vehicleName", e.vehicleName)
                    put("dateMillis", e.dateMillis)
                    put("odometerKm", e.odometerKm)
                    put("liters", e.liters)
                    put("amountPaid", e.amountPaid)
                    put("pricePerLiter", e.pricePerLiter)
                    put("isFullTank", e.isFullTank)
                    put("note", e.note)
                    put("tripName", e.tripName)
                    put("missedPreviousFill", e.missedPreviousFill)
                    put("estimatedMissedLiters", e.estimatedMissedLiters)
                    put("estimatedMissedSpend", e.estimatedMissedSpend)
                }
            )
        }
        prefs(context).edit().putString(KEY_ENTRIES, arr.toString()).apply()
    }

    fun addEntry(context: Context, entry: FuelFillEntry): List<FuelFillEntry> {
        val updated = (loadEntries(context) + entry).sortedByDescending { it.dateMillis }
        saveEntries(context, updated)
        if (entry.pricePerLiter > 0.0) setLastFuelPrice(context, entry.pricePerLiter)
        addVehicle(context, entry.vehicleName)
        return updated
    }

    fun updateEntry(context: Context, updatedEntry: FuelFillEntry): List<FuelFillEntry> {
        val updated = loadEntries(context)
            .map { if (it.id == updatedEntry.id) updatedEntry else it }
            .sortedByDescending { it.dateMillis }
        saveEntries(context, updated)
        return updated
    }

    fun deleteEntry(context: Context, id: String): List<FuelFillEntry> {
        val updated = loadEntries(context).filterNot { it.id == id }
        saveEntries(context, updated)
        return updated
    }

    fun computeVehicleSummary(vehicleName: String, allEntries: List<FuelFillEntry>): VehicleMileageSummary {
        val sortedAsc = allEntries
            .filter { it.vehicleName.equals(vehicleName, ignoreCase = true) }
            .sortedWith(compareBy<FuelFillEntry> { it.odometerKm }.thenBy { it.dateMillis })

        if (sortedAsc.isEmpty()) {
            return VehicleMileageSummary(
                vehicleName = vehicleName,
                fillCount = 0,
                totalDistanceKm = 0.0,
                totalLiters = 0.0,
                totalSpend = 0.0,
                averageMileageKmPerL = null,
                latestMileageKmPerL = null,
                bestMileageKmPerL = null,
                avgCostPerKm = null,
                entriesWithMetrics = emptyList(),
                trips = emptyList(),
                missedGapCount = 0
            )
        }

        val metricsList = mutableListOf<FuelEntryMetrics>()
        var lastFullOdo: Double? = null
        var accumulatedLitersSinceFull = 0.0
        var accumulatedSpendSinceFull = 0.0

        // Running baseline of normal segments for automatic missed-fill anomaly detection
        var normalDistSum = 0.0
        var normalLitersSum = 0.0
        var normalSpendSum = 0.0
        var normalSegmentsCount = 0
        var missedGapCount = 0

        for (idx in sortedAsc.indices) {
            val cur = sortedAsc[idx]
            val prev = if (idx > 0) sortedAsc[idx - 1] else null
            val rawDist = if (prev != null && cur.odometerKm > prev.odometerKm) {
                cur.odometerKm - prev.odometerKm
            } else {
                null
            }

            // Case 1: User explicitly marked that a previous fill-up was missed
            if (cur.missedPreviousFill) {
                if (cur.estimatedMissedLiters > 0.0 && rawDist != null && rawDist > 0.0) {
                    // Adapt the segment by combining the missed fuel + this fill-up (plus any partial fills since last full)
                    val adaptedDist = if (cur.isFullTank && lastFullOdo != null && cur.odometerKm > lastFullOdo) {
                        cur.odometerKm - lastFullOdo
                    } else {
                        rawDist
                    }
                    val adaptedLiters = accumulatedLitersSinceFull + cur.estimatedMissedLiters + cur.liters
                    val adaptedSpend = accumulatedSpendSinceFull + cur.estimatedMissedSpend + cur.amountPaid
                    val adaptedMileage = if (adaptedLiters > 0.0) adaptedDist / adaptedLiters else null
                    val adaptedCostPerKm = if (adaptedDist > 0.0 && adaptedSpend > 0.0) adaptedSpend / adaptedDist else null

                    if (adaptedMileage != null) {
                        normalDistSum += adaptedDist
                        normalLitersSum += adaptedLiters
                        normalSpendSum += adaptedSpend
                        normalSegmentsCount++
                    }
                    if (cur.isFullTank) {
                        lastFullOdo = cur.odometerKm
                        accumulatedLitersSinceFull = 0.0
                        accumulatedSpendSinceFull = 0.0
                    } else {
                        accumulatedLitersSinceFull += cur.liters
                        accumulatedSpendSinceFull += cur.amountPaid
                    }
                    metricsList.add(
                        FuelEntryMetrics(
                            entry = cur,
                            distanceSincePrevKm = rawDist,
                            mileageKmPerL = adaptedMileage,
                            costPerKm = adaptedCostPerKm,
                            isMissedFillGap = false,
                            isAdaptedWithMissedEstimate = true,
                            rawUnadjustedMileage = if (cur.liters > 0.0) rawDist / cur.liters else null
                        )
                    )
                } else {
                    // Reset baseline cleanly so unlogged gap doesn't corrupt common average
                    missedGapCount++
                    lastFullOdo = if (cur.isFullTank) cur.odometerKm else null
                    accumulatedLitersSinceFull = 0.0
                    accumulatedSpendSinceFull = 0.0
                    metricsList.add(
                        FuelEntryMetrics(
                            entry = cur,
                            distanceSincePrevKm = rawDist,
                            mileageKmPerL = null,
                            costPerKm = null,
                            isMissedFillGap = true,
                            rawUnadjustedMileage = if (rawDist != null && cur.liters > 0.0) rawDist / cur.liters else null
                        )
                    )
                }
                continue
            }

            // Case 2: Standard calculation (tank-to-tank for full tank, segment for partial)
            var segDist: Double? = rawDist
            var segLiters = cur.liters
            var segSpend = cur.amountPaid

            if (cur.isFullTank) {
                if (lastFullOdo != null && cur.odometerKm > lastFullOdo) {
                    segDist = cur.odometerKm - lastFullOdo
                    segLiters = accumulatedLitersSinceFull + cur.liters
                    segSpend = accumulatedSpendSinceFull + cur.amountPaid
                }
                lastFullOdo = cur.odometerKm
                accumulatedLitersSinceFull = 0.0
                accumulatedSpendSinceFull = 0.0
            } else {
                accumulatedLitersSinceFull += cur.liters
                accumulatedSpendSinceFull += cur.amountPaid
            }

            val rawSegMileage = if (segDist != null && segDist > 0.0 && segLiters > 0.0) segDist / segLiters else null
            val rawCostPerKm = if (segDist != null && segDist > 0.0 && segSpend > 0.0) segSpend / segDist else null

            // Auto-detect unlogged missed fill-up:
            // If we have an established baseline average and this segment spikes > 1.65x baseline (with > 150 km covered),
            // OR exceeds 120 km/L (physically implausible for petrol vehicles), flag it and estimate missed liters
            // so the common average stays rock-solid!
            val runningBaseline = if (normalSegmentsCount >= 1 && normalLitersSum > 0.0) {
                normalDistSum / normalLitersSum
            } else null

            val isAutoMissedSpike = rawSegMileage != null && segDist != null && (
                (runningBaseline != null && rawSegMileage > runningBaseline * 1.65 && segDist > 120.0) ||
                    (runningBaseline == null && rawSegMileage > 120.0 && segDist > 150.0)
                )

            if (isAutoMissedSpike && segDist != null) {
                missedGapCount++
                val refAvg = runningBaseline ?: 45.0
                val expectedLiters = segDist / refAvg
                val estMissed = (expectedLiters - segLiters).coerceAtLeast(0.5)
                metricsList.add(
                    FuelEntryMetrics(
                        entry = cur,
                        distanceSincePrevKm = rawDist,
                        mileageKmPerL = null, // Protected: don't show bogus 100 km/L as valid mileage
                        costPerKm = null,
                        isMissedFillGap = true,
                        autoDetectedMissedLiters = estMissed,
                        rawUnadjustedMileage = rawSegMileage
                    )
                )
            } else {
                if (rawSegMileage != null && segDist != null && segDist > 0.0 && segLiters > 0.0) {
                    normalDistSum += segDist
                    normalLitersSum += segLiters
                    normalSpendSum += segSpend
                    normalSegmentsCount++
                }
                metricsList.add(
                    FuelEntryMetrics(
                        entry = cur,
                        distanceSincePrevKm = rawDist,
                        mileageKmPerL = rawSegMileage,
                        costPerKm = rawCostPerKm
                    )
                )
            }
        }

        val totalSpend = sortedAsc.sumOf { it.amountPaid + it.estimatedMissedSpend }
        val totalLiters = sortedAsc.sumOf { it.liters + it.estimatedMissedLiters }
        val totalDist = if (sortedAsc.size >= 2) {
            (sortedAsc.last().odometerKm - sortedAsc.first().odometerKm).coerceAtLeast(0.0)
        } else {
            0.0
        }

        // Common overall average uses only valid + adapted segments (automatically excluding unlogged gaps!)
        val avgMileage = if (normalDistSum > 0.0 && normalLitersSum > 0.0) normalDistSum / normalLitersSum else null
        val avgCostKm = if (normalDistSum > 0.0 && normalSpendSum > 0.0) normalSpendSum / normalDistSum else null

        val validMileages = metricsList.mapNotNull { it.mileageKmPerL }
        val latestMileage = validMileages.lastOrNull()
        val bestMileage = validMileages.maxOrNull()

        // Compute multi-refill Trip Summaries grouped by tripName
        val tripSummaries = metricsList
            .filter { it.entry.tripName.isNotBlank() }
            .groupBy { it.entry.tripName.trim() }
            .map { (trip, mList) ->
                val tripSpend = mList.sumOf { it.entry.amountPaid + it.entry.estimatedMissedSpend }
                val tripLiters = mList.sumOf { it.entry.liters + it.entry.estimatedMissedLiters }
                val validSegs = mList.filter { it.mileageKmPerL != null && it.distanceSincePrevKm != null && it.distanceSincePrevKm > 0.0 }
                val tripDist = validSegs.sumOf { it.distanceSincePrevKm ?: 0.0 }
                val tripValidLiters = validSegs.sumOf { it.entry.liters + it.entry.estimatedMissedLiters }
                val tripValidSpend = validSegs.sumOf { it.entry.amountPaid + it.entry.estimatedMissedSpend }
                val tripAvg = if (tripDist > 0.0 && tripValidLiters > 0.0) tripDist / tripValidLiters else null
                val tripCostKm = if (tripDist > 0.0 && tripValidSpend > 0.0) tripValidSpend / tripDist else null
                TripMileageSummary(
                    tripName = trip,
                    fillCount = mList.size,
                    totalDistanceKm = tripDist,
                    totalLiters = tripLiters,
                    totalSpend = tripSpend,
                    avgMileageKmPerL = tripAvg,
                    avgCostPerKm = tripCostKm
                )
            }
            .sortedByDescending { it.fillCount }

        return VehicleMileageSummary(
            vehicleName = vehicleName,
            fillCount = sortedAsc.size,
            totalDistanceKm = totalDist,
            totalLiters = totalLiters,
            totalSpend = totalSpend,
            averageMileageKmPerL = avgMileage,
            latestMileageKmPerL = latestMileage,
            bestMileageKmPerL = bestMileage,
            avgCostPerKm = avgCostKm,
            entriesWithMetrics = metricsList.reversed(),
            trips = tripSummaries,
            missedGapCount = missedGapCount
        )
    }
}
