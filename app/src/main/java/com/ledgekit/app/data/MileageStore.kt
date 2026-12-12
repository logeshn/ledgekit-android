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
    val note: String = ""
)

data class FuelEntryMetrics(
    val entry: FuelFillEntry,
    val distanceSincePrevKm: Double?,
    val mileageKmPerL: Double?,
    val costPerKm: Double?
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
    val entriesWithMetrics: List<FuelEntryMetrics>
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
                        note = o.optString("note", "")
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
                entriesWithMetrics = emptyList()
            )
        }

        val metricsList = mutableListOf<FuelEntryMetrics>()
        var lastFullOdo: Double? = null
        var accumulatedLitersSinceFull = 0.0
        var accumulatedSpendSinceFull = 0.0

        for (idx in sortedAsc.indices) {
            val cur = sortedAsc[idx]
            val prev = if (idx > 0) sortedAsc[idx - 1] else null
            val rawDist = if (prev != null && cur.odometerKm > prev.odometerKm) {
                cur.odometerKm - prev.odometerKm
            } else {
                null
            }

            var segMileage: Double? = null
            var segCostPerKm: Double? = null

            if (cur.isFullTank) {
                if (lastFullOdo != null && cur.odometerKm > lastFullOdo) {
                    val fullDist = cur.odometerKm - lastFullOdo
                    val fullLiters = accumulatedLitersSinceFull + cur.liters
                    val fullSpend = accumulatedSpendSinceFull + cur.amountPaid
                    if (fullLiters > 0.0) segMileage = fullDist / fullLiters
                    if (fullDist > 0.0 && fullSpend > 0.0) segCostPerKm = fullSpend / fullDist
                } else if (rawDist != null && cur.liters > 0.0) {
                    segMileage = rawDist / cur.liters
                    if (cur.amountPaid > 0.0) segCostPerKm = cur.amountPaid / rawDist
                }
                lastFullOdo = cur.odometerKm
                accumulatedLitersSinceFull = 0.0
                accumulatedSpendSinceFull = 0.0
            } else {
                accumulatedLitersSinceFull += cur.liters
                accumulatedSpendSinceFull += cur.amountPaid
                if (rawDist != null && cur.liters > 0.0) {
                    segMileage = rawDist / cur.liters
                    if (cur.amountPaid > 0.0) segCostPerKm = cur.amountPaid / rawDist
                }
            }

            metricsList.add(
                FuelEntryMetrics(
                    entry = cur,
                    distanceSincePrevKm = rawDist,
                    mileageKmPerL = segMileage,
                    costPerKm = segCostPerKm
                )
            )
        }

        val totalSpend = sortedAsc.sumOf { it.amountPaid }
        val totalLiters = sortedAsc.sumOf { it.liters }
        val totalDist = if (sortedAsc.size >= 2) {
            (sortedAsc.last().odometerKm - sortedAsc.first().odometerKm).coerceAtLeast(0.0)
        } else {
            0.0
        }

        // Fuel consumed across the covered distance excludes the very first fill-up baseline
        val consumedLiters = if (sortedAsc.size >= 2) sortedAsc.drop(1).sumOf { it.liters } else 0.0
        val consumedSpend = if (sortedAsc.size >= 2) sortedAsc.drop(1).sumOf { it.amountPaid } else 0.0

        val avgMileage = if (totalDist > 0.0 && consumedLiters > 0.0) totalDist / consumedLiters else null
        val avgCostKm = if (totalDist > 0.0 && consumedSpend > 0.0) consumedSpend / totalDist else null
        val validMileages = metricsList.mapNotNull { it.mileageKmPerL }
        val latestMileage = validMileages.lastOrNull()
        val bestMileage = validMileages.maxOrNull()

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
            entriesWithMetrics = metricsList.reversed()
        )
    }
}
