package com.ledgekit.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class ReserveLabEventType {
    RESERVE_HIT,
    FILL_UP
}

enum class ReserveBaselineMode(val shortLabel: String, val badgeLabel: String, val subtitle: String) {
    ROLLING_3("Rolling 3-lap", "Rolling 3-lap avg", "Avg of last 3 laps"),
    LAST_LAP("Last lap", "Last lap rate", "Most recent lap"),
    CUSTOM("Custom", "Custom rate", "Manual km/L")
}

enum class LapLoadTag(val label: String) {
    SINGLE("Single"),
    DOUBLES("Doubles"),
    MIXED("Mixed")
}

enum class LapTerrainTag(val label: String) {
    FLAT("Flat"),
    HILL("Hill"),
    MIXED("Mixed")
}

enum class LapRouteTag(val label: String) {
    CITY("City"),
    HIGHWAY("Highway"),
    MIXED("Mixed")
}

enum class LapSpeedTag(val label: String) {
    LOW("Low"),
    NORMAL("Normal"),
    HIGH("High")
}

enum class ReserveTriggerTag(val label: String) {
    NORMAL("Normal"),
    SLOPE("Slope"),
    DELAYED("Delayed")
}

data class ReserveLabEvent(
    val id: String = UUID.randomUUID().toString(),
    val vehicleName: String,
    val type: ReserveLabEventType,
    val odometerKm: Double,
    val timestampMs: Long = System.currentTimeMillis(),
    val amountInr: Double = 0.0,
    val pricePerLiter: Double = 0.0,
    val liters: Double = 0.0,
    val city: String = "",
    val petroleumName: String = "",
    val note: String = "",
    val loadTag: LapLoadTag = LapLoadTag.SINGLE,
    val terrainTag: LapTerrainTag = LapTerrainTag.FLAT,
    val routeTag: LapRouteTag = LapRouteTag.CITY,
    val speedTag: LapSpeedTag = LapSpeedTag.NORMAL,
    val triggerTag: ReserveTriggerTag = ReserveTriggerTag.NORMAL,
    val excludedOverride: Boolean? = null,
    val copiedToFuelLogId: String? = null
)

data class ReserveLabLap(
    val index: Int,
    val endEventId: String,
    val startOdo: Double,
    val endOdo: Double,
    val distanceKm: Double,
    val liters: Double,
    val costInr: Double,
    val mileageKmPerL: Double,
    val costPerKm: Double,
    val avgPricePerLiter: Double,
    val loadTag: LapLoadTag,
    val terrainTag: LapTerrainTag,
    val routeTag: LapRouteTag,
    val speedTag: LapSpeedTag = LapSpeedTag.NORMAL,
    val triggerTag: ReserveTriggerTag,
    val city: String,
    val petroleumName: String = "",
    val isLowSample: Boolean,
    val isAnomaly: Boolean,
    val isExcluded: Boolean,
    val expectedReserveOdo: Double? = null,
    val deltaKm: Double? = null,
    val fillLitersBreakdown: List<Double> = emptyList()
)

data class ReserveLabBreakdownItem(
    val label: String,
    val lapCount: Int,
    val avgMileageKmPerL: Double,
    val totalDistanceKm: Double,
    val totalLiters: Double
)

data class ReserveLabSummary(
    val vehicleName: String,
    val baselineMode: ReserveBaselineMode,
    val baselineLabel: String,
    val activeMileageKmPerL: Double,
    val isFallbackMileage: Boolean,
    val openLiters: Double,
    val openCostInr: Double,
    val openFillCount: Int,
    val anchorOdo: Double?,
    val expectedRangeKm: Double,
    val expectedReserveOdo: Double?,
    val expectedLowOdo: Double?,
    val expectedHighOdo: Double?,
    val reserveCapacityLiters: Double = 0.0,
    val isOnReserveOnly: Boolean = false,
    val expectedTankDryRangeKm: Double = 0.0,
    val expectedTankDryOdo: Double? = null,
    val expectedTankDryLowOdo: Double? = null,
    val expectedTankDryHighOdo: Double? = null,
    val weightedAvgMileage: Double?,
    val lastExactLap: ReserveLabLap?,
    val bestLap: ReserveLabLap?,
    val worstLap: ReserveLabLap?,
    val avgCostPerKm: Double?,
    val kmPer100Inr: Double?,
    val avgFuelPricePerLiter: Double?,
    val totalSpendInr: Double,
    val totalLiters: Double,
    val predictionAccuracyPct: Int?,
    val validLapCount: Int,
    val anomalyCount: Int,
    val eventsDesc: List<ReserveLabEvent>,
    val lapsChrono: List<ReserveLabLap>,
    val loadBreakdown: List<ReserveLabBreakdownItem>,
    val terrainBreakdown: List<ReserveLabBreakdownItem>,
    val routeBreakdown: List<ReserveLabBreakdownItem>,
    val speedBreakdown: List<ReserveLabBreakdownItem> = emptyList(),
    val petroleumInsights: List<PetroleumMileageInsight> = emptyList(),
    val petroleumCityInsights: List<PetroleumMileageInsight> = emptyList()
)

/**
 * Fully isolated Reserve Lab persistence & calculation engine.
 * Stored in its own SharedPreferences file so it never modifies Room tables,
 * Fuel Log records, Ledger transactions, or Drive sync payloads.
 */
object ReserveLabStore {
    private const val PREFS_NAME = "ledgekit_reserve_lab_v1"
    private const val KEY_EVENTS = "reserve_lab_events_v1"
    private const val KEY_BASELINE_MODE = "reserve_lab_baseline_mode"
    private const val KEY_CUSTOM_RATE = "reserve_lab_custom_rate"
    private const val KEY_AUTO_SYNC_FUEL_LOG = "reserve_lab_auto_sync_fuel_log"
    private const val KEY_IMPORTED_FUEL_IDS = "reserve_lab_imported_fuel_ids_v1"
    private const val KEY_CUSTOM_PETROLEUMS = "reserve_lab_custom_petroleums_v1"
    private const val LOW_SAMPLE_LITERS_THRESHOLD = 2.5
    private const val ANOMALY_MEDIAN_MULTIPLIER = 1.35

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadCustomPetroleums(context: Context): List<String> {
        val raw = prefs(context).getString(KEY_CUSTOM_PETROLEUMS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList<String> {
                for (i in 0 until arr.length()) {
                    val v = IndianPetroleumCatalog.normalizeName(arr.optString(i, ""))
                    if (v.isNotBlank() && none { it.equals(v, ignoreCase = true) }) {
                        add(v)
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun addCustomPetroleum(context: Context, name: String): List<String> {
        val clean = IndianPetroleumCatalog.normalizeName(name)
        val existing = loadCustomPetroleums(context)
        if (clean.isBlank()) return existing
        if (IndianPetroleumCatalog.hasExactMatch(clean, existing)) return existing
        val next = listOf(clean) + existing
        val arr = JSONArray()
        next.forEach { arr.put(it) }
        prefs(context).edit().putString(KEY_CUSTOM_PETROLEUMS, arr.toString()).apply()
        return next
    }

    fun loadAutoSyncFuelLog(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_SYNC_FUEL_LOG, true)

    fun saveAutoSyncFuelLog(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_SYNC_FUEL_LOG, enabled).apply()
    }

    fun loadBaselineMode(context: Context): ReserveBaselineMode {
        val raw = prefs(context).getString(KEY_BASELINE_MODE, ReserveBaselineMode.ROLLING_3.name)
        return ReserveBaselineMode.entries.firstOrNull { it.name == raw } ?: ReserveBaselineMode.ROLLING_3
    }

    fun saveBaselineMode(context: Context, mode: ReserveBaselineMode) {
        prefs(context).edit().putString(KEY_BASELINE_MODE, mode.name).apply()
    }

    fun loadCustomMileage(context: Context): Double? {
        val raw = prefs(context).getString(KEY_CUSTOM_RATE, null) ?: return null
        return raw.toDoubleOrNull()?.takeIf { it > 0.0 }
    }

    fun saveCustomMileage(context: Context, rate: Double?) {
        val editor = prefs(context).edit()
        if (rate != null && rate > 0.0) {
            editor.putString(KEY_CUSTOM_RATE, rate.toString())
        } else {
            editor.remove(KEY_CUSTOM_RATE)
        }
        editor.apply()
    }

    fun loadEvents(context: Context): List<ReserveLabEvent> {
        val raw = prefs(context).getString(KEY_EVENTS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(parseEvent(o))
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveEvents(context: Context, events: List<ReserveLabEvent>) {
        val arr = JSONArray()
        events.forEach { arr.put(serializeEvent(it)) }
        prefs(context).edit().putString(KEY_EVENTS, arr.toString()).apply()
    }

    fun addEvent(context: Context, event: ReserveLabEvent): List<ReserveLabEvent> {
        val next = loadEvents(context) + event
        saveEvents(context, next)
        return next
    }

    fun deleteEvent(context: Context, eventId: String): List<ReserveLabEvent> {
        val next = loadEvents(context).filterNot { it.id == eventId }
        saveEvents(context, next)
        return next
    }

    fun replaceEvents(
        context: Context,
        removeIds: Set<String>,
        additions: List<ReserveLabEvent>
    ): List<ReserveLabEvent> {
        val next = loadEvents(context).filterNot { it.id in removeIds } + additions
        saveEvents(context, next)
        return next
    }

    fun toggleLapExcluded(context: Context, endEventId: String, currentlyExcluded: Boolean): List<ReserveLabEvent> {
        val next = loadEvents(context).map { e ->
            if (e.id == endEventId) e.copy(excludedOverride = !currentlyExcluded) else e
        }
        saveEvents(context, next)
        return next
    }

    fun markFillCopiedToFuelLog(context: Context, eventId: String, fuelLogEntryId: String): List<ReserveLabEvent> {
        val next = loadEvents(context).map { e ->
            if (e.id == eventId) e.copy(copiedToFuelLogId = fuelLogEntryId) else e
        }
        saveEvents(context, next)
        return next
    }

    /**
     * One-time idempotent migration of legacy MileageStore FuelFillEntry rows into
     * the unified Fuel Log timeline so existing user fuel history is never lost.
     */
    fun importMissingFromFuelEntries(
        context: Context,
        fuelEntries: List<FuelFillEntry>
    ): List<ReserveLabEvent> {
        val existing = loadEvents(context)
        if (fuelEntries.isEmpty()) return existing

        val importedIds = prefs(context)
            .getStringSet(KEY_IMPORTED_FUEL_IDS, emptySet())
            ?.toMutableSet()
            ?: mutableSetOf()

        val additions = mutableListOf<ReserveLabEvent>()
        var importedSetChanged = false

        for (entry in fuelEntries) {
            if (entry.id in importedIds) continue
            val alreadyPresent = existing.any { ev ->
                ev.copiedToFuelLogId == entry.id || (
                    ev.vehicleName.equals(entry.vehicleName, ignoreCase = true) &&
                        abs(ev.odometerKm - entry.odometerKm) < 0.25 &&
                        abs(ev.timestampMs - entry.dateMillis) < 120_000L
                    )
            }
            importedIds.add(entry.id)
            importedSetChanged = true
            if (alreadyPresent) continue

            if (entry.isReserve && entry.liters > 0.0) {
                additions.add(
                    ReserveLabEvent(
                        vehicleName = entry.vehicleName,
                        type = ReserveLabEventType.RESERVE_HIT,
                        odometerKm = entry.odometerKm,
                        timestampMs = entry.dateMillis,
                        city = entry.city,
                        note = entry.note,
                        copiedToFuelLogId = entry.id
                    )
                )
                additions.add(
                    ReserveLabEvent(
                        vehicleName = entry.vehicleName,
                        type = ReserveLabEventType.FILL_UP,
                        odometerKm = entry.odometerKm,
                        timestampMs = entry.dateMillis + 1_000L,
                        amountInr = entry.amountPaid,
                        pricePerLiter = entry.pricePerLiter,
                        liters = entry.liters,
                        city = entry.city,
                        petroleumName = entry.petroleumName,
                        note = entry.note,
                        copiedToFuelLogId = entry.id
                    )
                )
            } else if (entry.isReserve) {
                additions.add(
                    ReserveLabEvent(
                        vehicleName = entry.vehicleName,
                        type = ReserveLabEventType.RESERVE_HIT,
                        odometerKm = entry.odometerKm,
                        timestampMs = entry.dateMillis,
                        city = entry.city,
                        note = entry.note,
                        copiedToFuelLogId = entry.id
                    )
                )
            } else {
                additions.add(
                    ReserveLabEvent(
                        vehicleName = entry.vehicleName,
                        type = ReserveLabEventType.FILL_UP,
                        odometerKm = entry.odometerKm,
                        timestampMs = entry.dateMillis,
                        amountInr = entry.amountPaid,
                        pricePerLiter = entry.pricePerLiter,
                        liters = entry.liters,
                        city = entry.city,
                        petroleumName = entry.petroleumName,
                        note = entry.note,
                        copiedToFuelLogId = entry.id
                    )
                )
            }
        }

        if (importedSetChanged) {
            prefs(context).edit().putStringSet(KEY_IMPORTED_FUEL_IDS, importedIds).apply()
        }
        if (additions.isEmpty()) return existing

        val merged = existing + additions
        saveEvents(context, merged)
        return merged
    }

    private fun serializeEvent(e: ReserveLabEvent): JSONObject = JSONObject().apply {
        put("id", e.id)
        put("vehicleName", e.vehicleName)
        put("type", e.type.name)
        put("odometerKm", e.odometerKm)
        put("timestampMs", e.timestampMs)
        put("amountInr", e.amountInr)
        put("pricePerLiter", e.pricePerLiter)
        put("liters", e.liters)
        put("city", e.city)
        put("petroleumName", e.petroleumName)
        put("note", e.note)
        put("loadTag", e.loadTag.name)
        put("terrainTag", e.terrainTag.name)
        put("routeTag", e.routeTag.name)
        put("speedTag", e.speedTag.name)
        put("triggerTag", e.triggerTag.name)
        if (e.excludedOverride != null) put("excludedOverride", e.excludedOverride)
        if (!e.copiedToFuelLogId.isNullOrBlank()) put("copiedToFuelLogId", e.copiedToFuelLogId)
    }

    private fun parseEvent(o: JSONObject): ReserveLabEvent = ReserveLabEvent(
        id = o.optString("id", UUID.randomUUID().toString()),
        vehicleName = o.optString("vehicleName", "My Bike"),
        type = ReserveLabEventType.entries.firstOrNull { it.name == o.optString("type") }
            ?: ReserveLabEventType.FILL_UP,
        odometerKm = o.optDouble("odometerKm", 0.0),
        timestampMs = o.optLong("timestampMs", System.currentTimeMillis()),
        amountInr = o.optDouble("amountInr", 0.0),
        pricePerLiter = o.optDouble("pricePerLiter", 0.0),
        liters = o.optDouble("liters", 0.0),
        city = o.optString("city", ""),
        petroleumName = o.optString("petroleumName", ""),
        note = o.optString("note", ""),
        loadTag = LapLoadTag.entries.firstOrNull { it.name == o.optString("loadTag") } ?: LapLoadTag.SINGLE,
        terrainTag = LapTerrainTag.entries.firstOrNull { it.name == o.optString("terrainTag") } ?: LapTerrainTag.FLAT,
        routeTag = LapRouteTag.entries.firstOrNull { it.name == o.optString("routeTag") } ?: LapRouteTag.CITY,
        speedTag = LapSpeedTag.entries.firstOrNull { it.name == o.optString("speedTag") } ?: LapSpeedTag.NORMAL,
        triggerTag = ReserveTriggerTag.entries.firstOrNull { it.name == o.optString("triggerTag") } ?: ReserveTriggerTag.NORMAL,
        excludedOverride = if (o.has("excludedOverride")) o.optBoolean("excludedOverride") else null,
        copiedToFuelLogId = o.optString("copiedToFuelLogId").takeIf { it.isNotBlank() }
    )

    /**
     * Safe same-odometer sort:
     * 1) odometerKm ascending
     * 2) RESERVE_HIT before FILL_UP (when both logged at the exact same reading)
     * 3) timestampMs ascending
     */
    fun sortChronological(events: List<ReserveLabEvent>): List<ReserveLabEvent> =
        events.sortedWith(
            compareBy<ReserveLabEvent>(
                { it.odometerKm },
                { if (it.type == ReserveLabEventType.RESERVE_HIT) 0 else 1 },
                { it.timestampMs }
            )
        )

    fun computeSummary(
        vehicleName: String,
        allEvents: List<ReserveLabEvent>,
        baselineMode: ReserveBaselineMode = ReserveBaselineMode.ROLLING_3,
        customMileageKmPerL: Double? = null,
        fallbackMileageKmPerL: Double = 42.0,
        reserveCapacityLiters: Double = 0.0
    ): ReserveLabSummary {
        val vehicleEvents = allEvents.filter { it.vehicleName.equals(vehicleName, ignoreCase = true) }
        val sorted = sortChronological(vehicleEvents)
        val eventsDesc = sorted.reversed()

        var totalSpend = 0.0
        var totalLiters = 0.0
        var openLiters = 0.0
        var openCost = 0.0
        var openFills = 0
        val openFillLiters = mutableListOf<Double>()
        val openFillPetroleums = mutableListOf<Triple<String, String, Double>>()
        var anchorOdo: Double? = null

        data class RawLap(
            val index: Int,
            val endEvent: ReserveLabEvent,
            val startOdo: Double,
            val endOdo: Double,
            val distanceKm: Double,
            val liters: Double,
            val costInr: Double,
            val fillLitersBreakdown: List<Double>,
            val petroleumName: String,
            val fillCity: String
        )

        val rawLaps = mutableListOf<RawLap>()

        for (e in sorted) {
            if (e.type == ReserveLabEventType.FILL_UP) {
                totalSpend += e.amountInr
                totalLiters += e.liters
                if (anchorOdo != null) {
                    openLiters += e.liters
                    openCost += e.amountInr
                    openFills += 1
                    openFillLiters += e.liters
                    val pName = IndianPetroleumCatalog.normalizeName(e.petroleumName)
                    val fCity = IndianPetroleumCatalog.normalizeName(e.city)
                    if (pName.isNotBlank()) {
                        openFillPetroleums += Triple(pName, fCity, e.liters)
                    }
                }
            } else {
                // RESERVE_HIT
                val prevAnchor = anchorOdo
                if (prevAnchor != null && openLiters > 0.0 && e.odometerKm > prevAnchor) {
                    val dist = e.odometerKm - prevAnchor
                    val dominantTriple = openFillPetroleums
                        .groupBy { it.first.lowercase() }
                        .values
                        .maxByOrNull { grp -> grp.sumOf { it.third } }
                        ?.firstOrNull()
                    val dominantPetroleum = dominantTriple?.first.orEmpty()
                    val dominantFillCity = dominantTriple?.second?.ifBlank {
                        IndianPetroleumCatalog.normalizeName(e.city)
                    } ?: IndianPetroleumCatalog.normalizeName(e.city)
                    rawLaps += RawLap(
                        index = rawLaps.size + 1,
                        endEvent = e,
                        startOdo = prevAnchor,
                        endOdo = e.odometerKm,
                        distanceKm = dist,
                        liters = openLiters,
                        costInr = openCost,
                        fillLitersBreakdown = openFillLiters.toList(),
                        petroleumName = dominantPetroleum,
                        fillCity = dominantFillCity
                    )
                }
                anchorOdo = e.odometerKm
                openLiters = 0.0
                openCost = 0.0
                openFills = 0
                openFillLiters.clear()
                openFillPetroleums.clear()
            }
        }

        // Compute median mileage for anomaly guard (> 1.35x median => possible missed fill)
        val mileages = rawLaps.map { it.distanceKm / it.liters }.sorted()
        val medianMileage = if (mileages.isNotEmpty()) {
            val mid = mileages.size / 2
            if (mileages.size % 2 == 1) mileages[mid] else (mileages[mid - 1] + mileages[mid]) / 2.0
        } else 0.0

        val lapsChrono = mutableListOf<ReserveLabLap>()
        val runningValidMileages = mutableListOf<Double>()

        for (rl in rawLaps) {
            val mileage = rl.distanceKm / rl.liters
            val isLowSample = rl.liters < LOW_SAMPLE_LITERS_THRESHOLD
            val isAnomaly = rawLaps.size >= 3 && medianMileage > 0.0 && mileage > medianMileage * ANOMALY_MEDIAN_MULTIPLIER
            val isExcluded = rl.endEvent.excludedOverride ?: isAnomaly

            // Historical expected reserve prediction using prior valid laps (for accuracy tracking)
            val expectedOdo: Double? = if (runningValidMileages.isNotEmpty()) {
                val recent = runningValidMileages.takeLast(3)
                val priorRate = recent.average()
                rl.startOdo + (rl.liters * priorRate)
            } else null
            val deltaKm = expectedOdo?.let { rl.endOdo - it }

            lapsChrono += ReserveLabLap(
                index = rl.index,
                endEventId = rl.endEvent.id,
                startOdo = rl.startOdo,
                endOdo = rl.endOdo,
                distanceKm = rl.distanceKm,
                liters = rl.liters,
                costInr = rl.costInr,
                mileageKmPerL = mileage,
                costPerKm = if (rl.distanceKm > 0.0) rl.costInr / rl.distanceKm else 0.0,
                avgPricePerLiter = if (rl.liters > 0.0) rl.costInr / rl.liters else 0.0,
                loadTag = rl.endEvent.loadTag,
                terrainTag = rl.endEvent.terrainTag,
                routeTag = rl.endEvent.routeTag,
                speedTag = rl.endEvent.speedTag,
                triggerTag = rl.endEvent.triggerTag,
                city = rl.fillCity.ifBlank { rl.endEvent.city },
                petroleumName = rl.petroleumName,
                isLowSample = isLowSample,
                isAnomaly = isAnomaly,
                isExcluded = isExcluded,
                expectedReserveOdo = expectedOdo,
                deltaKm = deltaKm,
                fillLitersBreakdown = rl.fillLitersBreakdown
            )

            if (!isExcluded) {
                runningValidMileages += mileage
            }
        }

        val validLaps = lapsChrono.filterNot { it.isExcluded }
        val validDist = validLaps.sumOf { it.distanceKm }
        val validLiters = validLaps.sumOf { it.liters }
        val validSpend = validLaps.sumOf { it.costInr }

        val weightedAvg = if (validLiters > 0.0) validDist / validLiters else null
        val avgCostPerKm = if (validDist > 0.0) validSpend / validDist else null
        val kmPer100 = if (validSpend > 0.0) (validDist / validSpend) * 100.0 else null
        val avgPrice = if (totalLiters > 0.0) totalSpend / totalLiters else null

        val lastValidLap = validLaps.lastOrNull()
        val bestLap = validLaps.maxByOrNull { it.mileageKmPerL }
        val worstLap = validLaps.minByOrNull { it.mileageKmPerL }

        // Prediction accuracy (%) across laps that had a prior prediction
        val scoredDeltas = validLaps.mapNotNull { lap ->
            val expDist = lap.expectedReserveOdo?.let { it - lap.startOdo } ?: return@mapNotNull null
            if (expDist <= 0.0) return@mapNotNull null
            val errRatio = abs(lap.distanceKm - expDist) / expDist
            (1.0 - min(1.0, errRatio)) * 100.0
        }
        val accuracyPct = if (scoredDeltas.isNotEmpty()) scoredDeltas.average().roundToInt() else null

        // Determine active mileage rate from baseline switcher
        val (activeRate, isFallback) = when (baselineMode) {
            ReserveBaselineMode.CUSTOM -> {
                val c = customMileageKmPerL?.takeIf { it > 0.0 }
                if (c != null) c to false else (weightedAvg ?: fallbackMileageKmPerL) to (weightedAvg == null)
            }
            ReserveBaselineMode.LAST_LAP -> {
                if (lastValidLap != null) lastValidLap.mileageKmPerL to false
                else (weightedAvg ?: fallbackMileageKmPerL) to (weightedAvg == null)
            }
            ReserveBaselineMode.ROLLING_3 -> {
                val recent = validLaps.takeLast(3)
                if (recent.isNotEmpty()) {
                    val rL = recent.sumOf { it.liters }
                    val rD = recent.sumOf { it.distanceKm }
                    if (rL > 0.0) (rD / rL) to false else fallbackMileageKmPerL to true
                } else {
                    fallbackMileageKmPerL to true
                }
            }
        }

        // Confidence spread (based on stdDev of valid laps, clamped cleanly to 8%..18%)
        val spreadRatio = if (validLaps.size >= 2) {
            val mean = validLaps.map { it.mileageKmPerL }.average()
            val variance = validLaps.map { (it.mileageKmPerL - mean) * (it.mileageKmPerL - mean) }.average()
            val sd = sqrt(variance)
            val cv = if (mean > 0.0) sd / mean else 0.12
            cv.coerceIn(0.08, 0.18)
        } else {
            0.12
        }

        val expectedRangeKm = if (openLiters > 0.0) openLiters * activeRate else 0.0
        val finalAnchor = anchorOdo
        val expectedReserveOdo = if (finalAnchor != null && openLiters > 0.0) finalAnchor + expectedRangeKm else null
        val expectedLowOdo = if (finalAnchor != null && expectedReserveOdo != null) finalAnchor + expectedRangeKm * (1.0 - spreadRatio) else null
        val expectedHighOdo = if (finalAnchor != null && expectedReserveOdo != null) finalAnchor + expectedRangeKm * (1.0 + spreadRatio) else null
        val isOnReserveOnly = finalAnchor != null && openLiters <= 0.0 && reserveCapacityLiters > 0.0
        val expectedTankDryRangeKm = if (isOnReserveOnly) reserveCapacityLiters * activeRate else 0.0
        val expectedTankDryOdo = if (isOnReserveOnly) finalAnchor!! + expectedTankDryRangeKm else null
        val expectedTankDryLowOdo = if (isOnReserveOnly) {
            finalAnchor!! + expectedTankDryRangeKm * (1.0 - spreadRatio)
        } else {
            null
        }
        val expectedTankDryHighOdo = if (isOnReserveOnly) {
            finalAnchor!! + expectedTankDryRangeKm * (1.0 + spreadRatio)
        } else {
            null
        }

        fun buildBreakdown(keySelector: (ReserveLabLap) -> String): List<ReserveLabBreakdownItem> =
            validLaps
                .groupBy(keySelector)
                .map { (label, group) ->
                    val d = group.sumOf { it.distanceKm }
                    val l = group.sumOf { it.liters }
                    ReserveLabBreakdownItem(
                        label = label,
                        lapCount = group.size,
                        avgMileageKmPerL = if (l > 0.0) d / l else 0.0,
                        totalDistanceKm = d,
                        totalLiters = l
                    )
                }
                .sortedByDescending { it.avgMileageKmPerL }

        val petroleumInsights = computePetroleumInsights(sorted, validLaps, includeCity = false)
        val petroleumCityInsights = computePetroleumInsights(sorted, validLaps, includeCity = true)

        return ReserveLabSummary(
            vehicleName = vehicleName,
            baselineMode = baselineMode,
            baselineLabel = if (isFallback) "Est. fallback" else baselineMode.badgeLabel,
            activeMileageKmPerL = activeRate,
            isFallbackMileage = isFallback,
            openLiters = openLiters,
            openCostInr = openCost,
            openFillCount = openFills,
            anchorOdo = anchorOdo,
            expectedRangeKm = expectedRangeKm,
            expectedReserveOdo = expectedReserveOdo,
            expectedLowOdo = expectedLowOdo,
            expectedHighOdo = expectedHighOdo,
            reserveCapacityLiters = reserveCapacityLiters,
            isOnReserveOnly = isOnReserveOnly,
            expectedTankDryRangeKm = expectedTankDryRangeKm,
            expectedTankDryOdo = expectedTankDryOdo,
            expectedTankDryLowOdo = expectedTankDryLowOdo,
            expectedTankDryHighOdo = expectedTankDryHighOdo,
            weightedAvgMileage = weightedAvg,
            lastExactLap = lastValidLap,
            bestLap = bestLap,
            worstLap = worstLap,
            avgCostPerKm = avgCostPerKm,
            kmPer100Inr = kmPer100,
            avgFuelPricePerLiter = avgPrice,
            totalSpendInr = totalSpend,
            totalLiters = totalLiters,
            predictionAccuracyPct = accuracyPct,
            validLapCount = validLaps.size,
            anomalyCount = lapsChrono.count { it.isAnomaly },
            eventsDesc = eventsDesc,
            lapsChrono = lapsChrono,
            loadBreakdown = buildBreakdown { it.loadTag.label },
            terrainBreakdown = buildBreakdown { it.terrainTag.label },
            routeBreakdown = buildBreakdown { it.routeTag.label },
            speedBreakdown = buildBreakdown { it.speedTag.label },
            petroleumInsights = petroleumInsights,
            petroleumCityInsights = petroleumCityInsights
        )
    }

    private fun computePetroleumInsights(
        sortedEvents: List<ReserveLabEvent>,
        validLaps: List<ReserveLabLap>,
        includeCity: Boolean
    ): List<PetroleumMileageInsight> {
        val fillsByKey = linkedMapOf<String, MutableList<ReserveLabEvent>>()
        val displayByKey = linkedMapOf<String, Pair<String, String>>()
        for (ev in sortedEvents) {
            if (ev.type != ReserveLabEventType.FILL_UP) continue
            val cleanBrand = IndianPetroleumCatalog.normalizeName(ev.petroleumName)
            if (cleanBrand.isBlank()) continue
            val cleanCity = if (includeCity) IndianPetroleumCatalog.normalizeName(ev.city) else ""
            val key = if (includeCity) "${cleanBrand.lowercase()}|${cleanCity.lowercase()}" else cleanBrand.lowercase()
            displayByKey.putIfAbsent(key, cleanBrand to cleanCity)
            fillsByKey.getOrPut(key) { mutableListOf() }.add(ev)
        }

        val lapsByKey = linkedMapOf<String, MutableList<ReserveLabLap>>()
        for (lap in validLaps) {
            val cleanBrand = IndianPetroleumCatalog.normalizeName(lap.petroleumName)
            if (cleanBrand.isBlank()) continue
            val cleanCity = if (includeCity) IndianPetroleumCatalog.normalizeName(lap.city) else ""
            val key = if (includeCity) "${cleanBrand.lowercase()}|${cleanCity.lowercase()}" else cleanBrand.lowercase()
            displayByKey.putIfAbsent(key, cleanBrand to cleanCity)
            lapsByKey.getOrPut(key) { mutableListOf() }.add(lap)
        }

        return displayByKey.entries.map { (key, brandAndCity) ->
            val (displayName, displayCity) = brandAndCity
            val fills = fillsByKey[key].orEmpty()
            val laps = lapsByKey[key].orEmpty()
            val fillLiters = fills.sumOf { it.liters }
            val fillSpend = fills.sumOf { it.amountInr }
            val lapDist = laps.sumOf { it.distanceKm }
            val lapLiters = laps.sumOf { it.liters }
            val lapSpend = laps.sumOf { it.costInr }
            val avgMileage = if (lapLiters > 0.0) lapDist / lapLiters else null
            val maxMileage = laps.maxOfOrNull { it.mileageKmPerL }
            val minMileage = laps.minOfOrNull { it.mileageKmPerL }
            val avgPrice = if (fillLiters > 0.0 && fillSpend > 0.0) fillSpend / fillLiters else null
            val avgCostPerKm = if (lapDist > 0.0 && lapSpend > 0.0) lapSpend / lapDist else null
            val kmPer100 = if (lapSpend > 0.0 && lapDist > 0.0) (lapDist / lapSpend) * 100.0 else null

            PetroleumMileageInsight(
                petroleumName = displayName,
                city = displayCity,
                lapCount = laps.size,
                fillCount = fills.size,
                totalDistanceKm = lapDist,
                totalLiters = if (fillLiters > 0.0) fillLiters else lapLiters,
                totalSpendInr = if (fillSpend > 0.0) fillSpend else lapSpend,
                avgMileageKmPerL = avgMileage,
                maxMileageKmPerL = maxMileage,
                minMileageKmPerL = minMileage,
                avgPricePerLiter = avgPrice,
                avgCostPerKm = avgCostPerKm,
                kmPer100Inr = kmPer100
            )
        }.sortedWith(
            compareByDescending<PetroleumMileageInsight> { it.avgMileageKmPerL != null }
                .thenBy { it.avgCostPerKm ?: Double.MAX_VALUE }
                .thenByDescending { it.avgMileageKmPerL ?: 0.0 }
                .thenByDescending { it.fillCount }
                .thenBy { it.petroleumName.lowercase() }
        )
    }

    /**
     * Returns the immediately preceding RESERVE_HIT event in chronological order for the same vehicle
     * if this FILL_UP is the first fill after hitting reserve; returns null for mid-cycle top-ups
     * or fills with no prior reserve hit.
     */
    fun findPrecedingReserveHit(
        fillEvent: ReserveLabEvent,
        allEvents: List<ReserveLabEvent>
    ): ReserveLabEvent? {
        if (fillEvent.type != ReserveLabEventType.FILL_UP) return null
        val sorted = sortChronological(
            allEvents.filter { it.vehicleName.equals(fillEvent.vehicleName, ignoreCase = true) }
        )
        val idx = sorted.indexOfFirst { it.id == fillEvent.id }
        if (idx <= 0) return null
        val prev = sorted[idx - 1]
        return if (prev.type == ReserveLabEventType.RESERVE_HIT) prev else null
    }

    /**
     * Builds an anchor-aligned FuelFillEntry from a Reserve Lab FILL_UP event:
     * - If immediately preceded by a RESERVE_HIT, marks isReserve = true and anchors odometerKm
     *   to the Reserve Hit odometer so Fuel Log mileage matches Reserve Lab exactly, while
     *   preserving the bunk odometer in the note when they differ.
     * - Otherwise marks isReserve = false (mid-cycle top-up) at the fill-up's own odometer.
     */
    fun toFuelFillEntry(
        fillEvent: ReserveLabEvent,
        allEvents: List<ReserveLabEvent>
    ): FuelFillEntry {
        val prevReserve = findPrecedingReserveHit(fillEvent, allEvents)
        val isReserve = prevReserve != null
        val anchoredOdo = prevReserve?.odometerKm ?: fillEvent.odometerKm
        val userNote = fillEvent.note.trim()
        val combinedNote = if (prevReserve != null && fillEvent.odometerKm != prevReserve.odometerKm) {
            val bunkNote = "Filled at ${fillEvent.odometerKm.roundToInt()} km"
            if (userNote.isNotBlank()) "$bunkNote · $userNote" else bunkNote
        } else {
            userNote
        }
        return FuelFillEntry(
            vehicleName = fillEvent.vehicleName,
            dateMillis = fillEvent.timestampMs,
            odometerKm = anchoredOdo,
            liters = fillEvent.liters,
            amountPaid = fillEvent.amountInr,
            pricePerLiter = fillEvent.pricePerLiter,
            isFullTank = false,
            isReserve = isReserve,
            note = combinedNote,
            city = fillEvent.city.trim(),
            petroleumName = IndianPetroleumCatalog.normalizeName(fillEvent.petroleumName)
        )
    }

    /** Convenience helper for Fuel Log's read-only Expected Reserve banner. */
    fun computeExpectedReserveBand(
        openLiters: Double,
        anchorOdo: Double?,
        rateKmPerL: Double,
        spreadRatio: Double = 0.12
    ): Triple<Double, Double, Double>? {
        if (openLiters <= 0.0 || anchorOdo == null || rateKmPerL <= 0.0) return null
        val range = openLiters * rateKmPerL
        val mid = anchorOdo + range
        val low = anchorOdo + range * max(0.0, 1.0 - spreadRatio)
        val high = anchorOdo + range * (1.0 + spreadRatio)
        return Triple(low, mid, high)
    }
}
