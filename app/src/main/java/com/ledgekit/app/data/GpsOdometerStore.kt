package com.ledgekit.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

data class GpsTripRecord(
    val id: String = UUID.randomUUID().toString(),
    val vehicleName: String,
    val startOdoKm: Double,
    val endOdoKm: Double,
    val distanceKm: Double,
    val durationSec: Long,
    val avgSpeedKmh: Double,
    val maxSpeedKmh: Double,
    val startLat: Double?,
    val startLng: Double?,
    val endLat: Double?,
    val endLng: Double?,
    val fuelLiters: Double? = null,
    val mileageKmPerL: Double? = null,
    val startedAtMillis: Long = System.currentTimeMillis(),
    val endedAtMillis: Long = System.currentTimeMillis()
)

data class LiveMileageReading(
    val kmPerL: Double?,
    val isExactFuelBased: Boolean
)

/**
 * Persistence and pure telemetry math for the Mileage GPS Odometer.
 * Vehicle GPS odometers default to 0.0 km until calibrated or updated by completed GPS trips.
 */
object GpsOdometerStore {

    private const val PREFS_NAME = "ledgekit_gps_odometer"
    private const val KEY_ODO_PREFIX = "odo_km_"
    private const val KEY_SPEED_LIMIT_PREFIX = "speed_limit_kmh_"
    private const val KEY_TRIPS_JSON = "gps_trips_json"
    private const val MAX_SAVED_TRIPS = 60

    private const val EARTH_RADIUS_KM = 6371.0
    private const val MIN_STEP_KM = 0.008
    private const val MOVING_MIN_STEP_KM = 0.004
    private const val MAX_STEP_KM = 1.5
    internal const val MAX_ACCEPTABLE_ACCURACY_M = 25f
    private const val MAX_PLAUSIBLE_SPEED_KMH = 180.0
    private const val MIN_MOVING_SPEED_MPS = 0.8f
    private const val CONFIRMED_MOTION_SPEED_MPS = 1.2f
    private const val STATIONARY_OVERRIDE_STEP_KM = 0.012

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun vehicleKey(vehicleName: String): String =
        KEY_ODO_PREFIX + vehicleName.trim().lowercase(Locale.US)

    /** Returns the saved GPS odometer for [vehicleName], defaulting to 0.0 km. */
    fun getOdometerKm(context: Context, vehicleName: String): Double {
        val raw = prefs(context).getString(vehicleKey(vehicleName), null) ?: return 0.0
        return raw.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    }

    fun setOdometerKm(context: Context, vehicleName: String, odometerKm: Double) {
        val clean = odometerKm.coerceAtLeast(0.0)
        prefs(context).edit().putString(vehicleKey(vehicleName), clean.toString()).apply()
    }

    private fun speedLimitKey(vehicleName: String): String =
        KEY_SPEED_LIMIT_PREFIX + vehicleName.trim().lowercase(Locale.US)

    /** Returns the optional per-vehicle overspeed warning threshold in km/h (null = disabled). */
    fun getSpeedLimitKmh(context: Context, vehicleName: String): Int? {
        val raw = prefs(context).getInt(speedLimitKey(vehicleName), 0)
        return raw.takeIf { it > 0 }
    }

    fun setSpeedLimitKmh(context: Context, vehicleName: String, limitKmh: Int?) {
        val editor = prefs(context).edit()
        if (limitKmh == null || limitKmh <= 0) {
            editor.remove(speedLimitKey(vehicleName))
        } else {
            editor.putInt(speedLimitKey(vehicleName), limitKmh.coerceIn(20, 200))
        }
        editor.apply()
    }

    fun isSpeedLimitExceeded(currentSpeedKmh: Double, speedLimitKmh: Int?): Boolean =
        speedLimitKmh != null && speedLimitKmh > 0 && currentSpeedKmh.isFinite() && currentSpeedKmh > speedLimitKmh.toDouble()

    fun loadTrips(context: Context): List<GpsTripRecord> {
        val raw = prefs(context).getString(KEY_TRIPS_JSON, null).orEmpty()
        return parseTripsJson(raw)
    }

    fun saveTrip(context: Context, trip: GpsTripRecord): List<GpsTripRecord> {
        val updated = (listOf(trip) + loadTrips(context).filterNot { it.id == trip.id })
            .take(MAX_SAVED_TRIPS)
        prefs(context).edit().putString(KEY_TRIPS_JSON, serializeTripsJson(updated)).apply()
        return updated
    }

    fun deleteTrip(context: Context, tripId: String): List<GpsTripRecord> {
        val updated = loadTrips(context).filterNot { it.id == tripId }
        prefs(context).edit().putString(KEY_TRIPS_JSON, serializeTripsJson(updated)).apply()
        return updated
    }

    internal fun serializeTripsJson(trips: List<GpsTripRecord>): String {
        val arr = JSONArray()
        for (t in trips) {
            val obj = JSONObject()
                .put("id", t.id)
                .put("vehicleName", t.vehicleName)
                .put("startOdoKm", t.startOdoKm)
                .put("endOdoKm", t.endOdoKm)
                .put("distanceKm", t.distanceKm)
                .put("durationSec", t.durationSec)
                .put("avgSpeedKmh", t.avgSpeedKmh)
                .put("maxSpeedKmh", t.maxSpeedKmh)
                .put("startedAtMillis", t.startedAtMillis)
                .put("endedAtMillis", t.endedAtMillis)
            t.startLat?.let { obj.put("startLat", it) }
            t.startLng?.let { obj.put("startLng", it) }
            t.endLat?.let { obj.put("endLat", it) }
            t.endLng?.let { obj.put("endLng", it) }
            t.fuelLiters?.let { obj.put("fuelLiters", it) }
            t.mileageKmPerL?.let { obj.put("mileageKmPerL", it) }
            arr.put(obj)
        }
        return arr.toString()
    }

    internal fun parseTripsJson(raw: String): List<GpsTripRecord> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<GpsTripRecord>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                list.add(
                    GpsTripRecord(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        vehicleName = o.optString("vehicleName", "My Bike"),
                        startOdoKm = o.optDouble("startOdoKm", 0.0),
                        endOdoKm = o.optDouble("endOdoKm", 0.0),
                        distanceKm = o.optDouble("distanceKm", 0.0),
                        durationSec = o.optLong("durationSec", 0L),
                        avgSpeedKmh = o.optDouble("avgSpeedKmh", 0.0),
                        maxSpeedKmh = o.optDouble("maxSpeedKmh", 0.0),
                        startLat = if (o.has("startLat")) o.optDouble("startLat") else null,
                        startLng = if (o.has("startLng")) o.optDouble("startLng") else null,
                        endLat = if (o.has("endLat")) o.optDouble("endLat") else null,
                        endLng = if (o.has("endLng")) o.optDouble("endLng") else null,
                        fuelLiters = if (o.has("fuelLiters")) o.optDouble("fuelLiters") else null,
                        mileageKmPerL = if (o.has("mileageKmPerL")) o.optDouble("mileageKmPerL") else null,
                        startedAtMillis = o.optLong("startedAtMillis", 0L),
                        endedAtMillis = o.optLong("endedAtMillis", 0L)
                    )
                )
            }
            list
        }.getOrElse { emptyList() }
    }

    /** Haversine distance in kilometers between two WGS84 coordinates. */
    fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2.0) * sin(dLat / 2.0) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2.0) * sin(dLon / 2.0)
        val c = 2.0 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
        return EARTH_RADIUS_KM * c
    }

    /**
     * Filters GPS drift, noisy fixes (> 20 m accuracy), stationary creep, and teleport spikes.
     * Requires step >= max(8 m, 0.75 * accuracy) so scatter inside the error circle is never summed.
     */
    fun shouldAcceptGpsStep(
        stepKm: Double,
        accuracyMeters: Float,
        elapsedDeltaSec: Double? = null,
        reportedSpeedMps: Float? = null
    ): Boolean {
        if (!stepKm.isFinite() || !accuracyMeters.isFinite()) return false
        if (accuracyMeters <= 0f || accuracyMeters > MAX_ACCEPTABLE_ACCURACY_M) return false
        val confirmedMoving = reportedSpeedMps != null && reportedSpeedMps >= CONFIRMED_MOTION_SPEED_MPS
        val dynamicMinKm = if (confirmedMoving) {
            kotlin.math.max(MOVING_MIN_STEP_KM, (accuracyMeters * 0.35) / 1000.0)
        } else {
            kotlin.math.max(MIN_STEP_KM, (accuracyMeters * 0.75) / 1000.0)
        }
        if (stepKm < dynamicMinKm || stepKm > MAX_STEP_KM) return false
        if (reportedSpeedMps != null && reportedSpeedMps < MIN_MOVING_SPEED_MPS && stepKm < STATIONARY_OVERRIDE_STEP_KM) {
            return false
        }
        if (elapsedDeltaSec != null) {
            if (elapsedDeltaSec <= 0.0) return false
            val impliedKmh = (stepKm / elapsedDeltaSec) * 3600.0
            if (impliedKmh > MAX_PLAUSIBLE_SPEED_KMH) return false
        }
        return true
    }

    /**
     * Computes live mileage in km/L.
     * - When [fuelLiters] > 0 is provided, calculates exact `tripKm / fuelLiters` once >= 0.05 km is tracked.
     * - Otherwise returns an auto live efficiency estimate scaled by speed zone while tracking is active.
     */
    fun computeLiveMileage(
        tripKm: Double,
        fuelLiters: Double?,
        currentSpeedKmh: Double,
        baselineKmPerL: Double,
        ecoMinKmh: Double,
        ecoMaxKmh: Double,
        isTrackingActive: Boolean
    ): LiveMileageReading {
        if (fuelLiters != null && fuelLiters > 0.0) {
            val exact = if (tripKm >= 0.05) tripKm / fuelLiters else null
            return LiveMileageReading(kmPerL = exact, isExactFuelBased = true)
        }
        if (!isTrackingActive && tripKm <= 0.0) {
            return LiveMileageReading(kmPerL = null, isExactFuelBased = false)
        }
        val factor = when {
            currentSpeedKmh < 15.0 -> 0.78
            currentSpeedKmh in ecoMinKmh..ecoMaxKmh -> 1.07
            currentSpeedKmh > ecoMaxKmh + 20.0 -> 0.84
            else -> 0.96
        }
        return LiveMileageReading(
            kmPerL = (baselineKmPerL * factor).coerceAtLeast(1.0),
            isExactFuelBased = false
        )
    }

    /** Formats a vehicle odometer value into 6 zero-padded integer digits + 1 tenths digit for mechanical drums. */
    fun formatOdometerDigits(km: Double): Pair<String, Char> {
        val safe = km.coerceAtLeast(0.0)
        val whole = floor(safe).toLong().coerceAtMost(999_999L)
        val tenth = (floor(safe * 10.0).toLong() % 10L).toInt().coerceIn(0, 9)
        return whole.toString().padStart(6, '0') to ('0' + tenth)
    }

    fun formatDuration(seconds: Long): String {
        val s = seconds.coerceAtLeast(0L)
        val h = s / 3600L
        val m = (s % 3600L) / 60L
        val r = s % 60L
        return if (h > 0L) {
            String.format(Locale.US, "%02d:%02d:%02d", h, m, r)
        } else {
            String.format(Locale.US, "%02d:%02d", m, r)
        }
    }
}
