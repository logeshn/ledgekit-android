package com.ledgekit.app.data

import android.content.Context
import com.ledgekit.app.security.SecurePrefsHelper
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class VehicleProfile(
    val name: String,
    val tankCapacityLiters: Double = 12.0,
    val reserveCapacityLiters: Double = 2.0
) {
    val usableCapacityLiters: Double
        get() = (tankCapacityLiters - reserveCapacityLiters).coerceAtLeast(0.0)
}

data class FuelFillEntry(
    val id: String = UUID.randomUUID().toString(),
    val vehicleName: String = "My Bike",
    val dateMillis: Long = System.currentTimeMillis(),
    val odometerKm: Double,
    val liters: Double,
    val amountPaid: Double,
    val pricePerLiter: Double,
    val isFullTank: Boolean = false,
    val isReserve: Boolean = false,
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
    val rawUnadjustedMileage: Double? = null,
    val calculationMethod: String = ""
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
    private const val KEY_VEHICLE_PROFILES = "fuel_vehicle_profiles_v2"
    private const val KEY_LAST_PRICE = "last_fuel_price_v1"

    private val DEFAULT_PROFILES = listOf(
        VehicleProfile(name = "My Bike", tankCapacityLiters = 12.0, reserveCapacityLiters = 2.0),
        VehicleProfile(name = "My Car", tankCapacityLiters = 40.0, reserveCapacityLiters = 6.0)
    )

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getLastFuelPrice(context: Context): Double =
        prefs(context).getFloat(KEY_LAST_PRICE, 102.5f).toDouble()

    fun setLastFuelPrice(context: Context, price: Double) {
        if (price > 0.0) {
            prefs(context).edit().putFloat(KEY_LAST_PRICE, price.toFloat()).apply()
        }
    }

    fun loadVehicleProfiles(context: Context): List<VehicleProfile> {
        val rawProfiles = SecurePrefsHelper.getString(prefs(context), KEY_VEHICLE_PROFILES, null)
        if (!rawProfiles.isNullOrBlank()) {
            val parsed = runCatching {
                val arr = JSONArray(rawProfiles)
                buildList<VehicleProfile> {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val name = o.optString("name").trim()
                        if (name.isNotBlank() && none { it.name.equals(name, ignoreCase = true) }) {
                            add(
                                VehicleProfile(
                                    name = name,
                                    tankCapacityLiters = o.optDouble("tankCapacityLiters", 12.0).coerceAtLeast(1.0),
                                    reserveCapacityLiters = o.optDouble("reserveCapacityLiters", 2.0).coerceAtLeast(0.0)
                                )
                            )
                        }
                    }
                }
            }.getOrDefault(emptyList())
            if (parsed.isNotEmpty()) return parsed
        }

        // Migrate from legacy string list if present
        val legacyRaw = SecurePrefsHelper.getString(prefs(context), KEY_VEHICLES, null)
        if (!legacyRaw.isNullOrBlank()) {
            val migrated = runCatching {
                val arr = JSONArray(legacyRaw)
                buildList<VehicleProfile> {
                    for (i in 0 until arr.length()) {
                        val name = arr.optString(i).trim()
                        if (name.isNotBlank() && none { it.name.equals(name, ignoreCase = true) }) {
                            val isCar = name.contains("car", ignoreCase = true)
                            add(
                                VehicleProfile(
                                    name = name,
                                    tankCapacityLiters = if (isCar) 40.0 else 12.0,
                                    reserveCapacityLiters = if (isCar) 6.0 else 2.0
                                )
                            )
                        }
                    }
                }
            }.getOrDefault(emptyList())
            if (migrated.isNotEmpty()) {
                saveVehicleProfiles(context, migrated)
                return migrated
            }
        }
        return DEFAULT_PROFILES
    }

    private fun saveVehicleProfiles(context: Context, profiles: List<VehicleProfile>) {
        val arr = JSONArray()
        val legacyArr = JSONArray()
        profiles.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("name", p.name)
                    put("tankCapacityLiters", p.tankCapacityLiters)
                    put("reserveCapacityLiters", p.reserveCapacityLiters)
                }
            )
            legacyArr.put(p.name)
        }
        SecurePrefsHelper.putStrings(
            prefs(context),
            mapOf(
                KEY_VEHICLE_PROFILES to arr.toString(),
                KEY_VEHICLES to legacyArr.toString()
            )
        )
    }

    fun loadVehicles(context: Context): List<String> =
        loadVehicleProfiles(context).map { it.name }

    fun addVehicle(context: Context, rawName: String): List<String> {
        val name = rawName.trim()
        val isCar = name.contains("car", ignoreCase = true)
        return addVehicleProfile(
            context,
            VehicleProfile(
                name = name,
                tankCapacityLiters = if (isCar) 40.0 else 12.0,
                reserveCapacityLiters = if (isCar) 6.0 else 2.0
            )
        ).map { it.name }
    }

    fun addVehicleProfile(context: Context, profile: VehicleProfile): List<VehicleProfile> {
        val cleanName = profile.name.trim()
        val current = loadVehicleProfiles(context).toMutableList()
        if (cleanName.isNotBlank() && current.none { it.name.equals(cleanName, ignoreCase = true) }) {
            val safeReserve = profile.reserveCapacityLiters.coerceIn(0.0, (profile.tankCapacityLiters - 0.5).coerceAtLeast(0.0))
            current.add(
                profile.copy(
                    name = cleanName,
                    tankCapacityLiters = profile.tankCapacityLiters.coerceAtLeast(1.0),
                    reserveCapacityLiters = safeReserve
                )
            )
            saveVehicleProfiles(context, current)
        }
        return current
    }

    /**
     * Renames or updates a vehicle profile (name, tank capacity, reserve capacity) and
     * automatically migrates all existing FuelFillEntry records for that vehicle to the new name.
     */
    fun updateVehicleProfile(
        context: Context,
        oldName: String,
        updatedProfile: VehicleProfile
    ): Pair<List<VehicleProfile>, List<FuelFillEntry>> {
        val newName = updatedProfile.name.trim().ifBlank { oldName }
        val safeTank = updatedProfile.tankCapacityLiters.coerceAtLeast(1.0)
        val safeReserve = updatedProfile.reserveCapacityLiters.coerceIn(0.0, (safeTank - 0.5).coerceAtLeast(0.0))
        val cleanProfile = updatedProfile.copy(
            name = newName,
            tankCapacityLiters = safeTank,
            reserveCapacityLiters = safeReserve
        )

        val profiles = loadVehicleProfiles(context).toMutableList()
        val idx = profiles.indexOfFirst { it.name.equals(oldName, ignoreCase = true) }
        if (idx >= 0) {
            profiles[idx] = cleanProfile
        } else if (profiles.none { it.name.equals(newName, ignoreCase = true) }) {
            profiles.add(cleanProfile)
        }
        saveVehicleProfiles(context, profiles)

        var entries = loadEntries(context)
        if (!oldName.equals(newName, ignoreCase = true)) {
            entries = entries.map { e ->
                if (e.vehicleName.equals(oldName, ignoreCase = true)) e.copy(vehicleName = newName) else e
            }
            saveEntries(context, entries)
        }
        return profiles to entries
    }

    fun deleteVehicleProfile(context: Context, name: String): List<VehicleProfile> {
        val current = loadVehicleProfiles(context)
        if (current.size <= 1) return current
        val updated = current.filterNot { it.name.equals(name, ignoreCase = true) }
        if (updated.isNotEmpty()) {
            saveVehicleProfiles(context, updated)
        }
        return updated
    }

    fun loadEntries(context: Context): List<FuelFillEntry> {
        val raw = SecurePrefsHelper.getString(prefs(context), KEY_ENTRIES, null) ?: return emptyList()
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
                        isFullTank = o.optBoolean("isFullTank", false),
                        isReserve = o.optBoolean("isReserve", false),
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
                    put("isReserve", e.isReserve)
                    put("note", e.note)
                    put("tripName", e.tripName)
                    put("missedPreviousFill", e.missedPreviousFill)
                    put("estimatedMissedLiters", e.estimatedMissedLiters)
                    put("estimatedMissedSpend", e.estimatedMissedSpend)
                }
            )
        }
        SecurePrefsHelper.putString(prefs(context), KEY_ENTRIES, arr.toString())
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

        // Reserve-to-Reserve tracking window:
        // When you hit Reserve at Odo1 and put ₹500 (L1 liters), you burn L1 (+ any partial top-ups)
        // until the NEXT time you hit Reserve at Odo2! So mileage at Odo2 = (Odo2 - Odo1) / (L1 + partials).
        var lastReserveOdo: Double? = null
        var litersSinceLastReserve = 0.0
        var spendSinceLastReserve = 0.0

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
                    val adaptedDist = when {
                        cur.isReserve && lastReserveOdo != null && cur.odometerKm > lastReserveOdo ->
                            cur.odometerKm - lastReserveOdo
                        cur.isFullTank && lastFullOdo != null && cur.odometerKm > lastFullOdo ->
                            cur.odometerKm - lastFullOdo
                        else -> rawDist
                    }
                    val adaptedLiters = if (cur.isReserve && litersSinceLastReserve > 0.0) {
                        litersSinceLastReserve + cur.estimatedMissedLiters
                    } else {
                        accumulatedLitersSinceFull + cur.estimatedMissedLiters + cur.liters
                    }
                    val adaptedSpend = if (cur.isReserve && spendSinceLastReserve > 0.0) {
                        spendSinceLastReserve + cur.estimatedMissedSpend
                    } else {
                        accumulatedSpendSinceFull + cur.estimatedMissedSpend + cur.amountPaid
                    }
                    val adaptedMileage = if (adaptedLiters > 0.0) adaptedDist / adaptedLiters else null
                    val adaptedCostPerKm = if (adaptedDist > 0.0 && adaptedSpend > 0.0) adaptedSpend / adaptedDist else null

                    if (adaptedMileage != null) {
                        normalDistSum += adaptedDist
                        normalLitersSum += adaptedLiters
                        normalSpendSum += adaptedSpend
                        normalSegmentsCount++
                    }
                    if (cur.isReserve) {
                        lastReserveOdo = cur.odometerKm
                        litersSinceLastReserve = cur.liters
                        spendSinceLastReserve = cur.amountPaid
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
                            rawUnadjustedMileage = if (cur.liters > 0.0) rawDist / cur.liters else null,
                            calculationMethod = if (cur.isReserve) "Reserve Adapted" else "Adapted"
                        )
                    )
                } else {
                    missedGapCount++
                    lastFullOdo = if (cur.isFullTank) cur.odometerKm else null
                    accumulatedLitersSinceFull = 0.0
                    accumulatedSpendSinceFull = 0.0
                    lastReserveOdo = if (cur.isReserve) cur.odometerKm else null
                    litersSinceLastReserve = if (cur.isReserve) cur.liters else 0.0
                    spendSinceLastReserve = if (cur.isReserve) cur.amountPaid else 0.0
                    metricsList.add(
                        FuelEntryMetrics(
                            entry = cur,
                            distanceSincePrevKm = rawDist,
                            mileageKmPerL = null,
                            costPerKm = null,
                            isMissedFillGap = true,
                            rawUnadjustedMileage = if (rawDist != null && cur.liters > 0.0) rawDist / cur.liters else null,
                            calculationMethod = "Baseline Reset"
                        )
                    )
                }
                continue
            }

            // Case 2: Reserve-to-Reserve, Full-to-Full, or standard segment calculation
            var segDist: Double? = rawDist
            var segLiters = cur.liters
            var segSpend = cur.amountPaid
            var methodLabel = "Top-Up"

            if (cur.isReserve) {
                if (lastReserveOdo != null && cur.odometerKm > lastReserveOdo && litersSinceLastReserve > 0.0) {
                    segDist = cur.odometerKm - lastReserveOdo
                    segLiters = litersSinceLastReserve
                    segSpend = spendSinceLastReserve
                    methodLabel = "Reserve-to-Reserve"
                } else {
                    // First reserve fill establishes the starting odometer & fuel poured
                    segDist = null
                    segLiters = 0.0
                    segSpend = 0.0
                    methodLabel = "Reserve Start"
                }
                lastReserveOdo = cur.odometerKm
                litersSinceLastReserve = cur.liters
                spendSinceLastReserve = cur.amountPaid

                if (cur.isFullTank) {
                    lastFullOdo = cur.odometerKm
                    accumulatedLitersSinceFull = 0.0
                    accumulatedSpendSinceFull = 0.0
                }
            } else if (cur.isFullTank) {
                if (lastFullOdo != null && cur.odometerKm > lastFullOdo) {
                    segDist = cur.odometerKm - lastFullOdo
                    segLiters = accumulatedLitersSinceFull + cur.liters
                    segSpend = accumulatedSpendSinceFull + cur.amountPaid
                    methodLabel = "Full-to-Full"
                } else {
                    methodLabel = "Full Tank"
                }
                lastFullOdo = cur.odometerKm
                accumulatedLitersSinceFull = 0.0
                accumulatedSpendSinceFull = 0.0
                if (lastReserveOdo != null) {
                    litersSinceLastReserve += cur.liters
                    spendSinceLastReserve += cur.amountPaid
                }
            } else {
                accumulatedLitersSinceFull += cur.liters
                accumulatedSpendSinceFull += cur.amountPaid
                if (lastReserveOdo != null) {
                    litersSinceLastReserve += cur.liters
                    spendSinceLastReserve += cur.amountPaid
                }
                methodLabel = "Partial Top-Up"
            }

            val rawSegMileage = if (segDist != null && segDist > 0.0 && segLiters > 0.0) segDist / segLiters else null
            val rawCostPerKm = if (segDist != null && segDist > 0.0 && segSpend > 0.0) segSpend / segDist else null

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
                        mileageKmPerL = null,
                        costPerKm = null,
                        isMissedFillGap = true,
                        autoDetectedMissedLiters = estMissed,
                        rawUnadjustedMileage = rawSegMileage,
                        calculationMethod = methodLabel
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
                        costPerKm = rawCostPerKm,
                        calculationMethod = methodLabel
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

        val avgMileage = if (normalDistSum > 0.0 && normalLitersSum > 0.0) normalDistSum / normalLitersSum else null
        val avgCostKm = if (normalDistSum > 0.0 && normalSpendSum > 0.0) normalSpendSum / normalDistSum else null

        val validMileages = metricsList.mapNotNull { it.mileageKmPerL }
        val latestMileage = validMileages.lastOrNull()
        val bestMileage = validMileages.maxOrNull()

        val tripSummaries = metricsList
            .filter { it.entry.tripName.isNotBlank() }
            .groupBy { it.entry.tripName.trim() }
            .map { (trip, mList) ->
                val tripSpend = mList.sumOf { it.entry.amountPaid + it.entry.estimatedMissedSpend }
                val tripLiters = mList.sumOf { it.entry.liters + it.entry.estimatedMissedLiters }
                val validSegs = mList.filter { it.mileageKmPerL != null && it.distanceSincePrevKm != null && it.distanceSincePrevKm > 0.0 }
                val tripDist = validSegs.sumOf { it.distanceSincePrevKm ?: 0.0 }
                val tripAvg = if (validSegs.isNotEmpty()) {
                    validSegs.mapNotNull { it.mileageKmPerL }.average()
                } else null
                val tripCostKm = if (validSegs.isNotEmpty()) {
                    validSegs.mapNotNull { it.costPerKm }.average()
                } else null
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
