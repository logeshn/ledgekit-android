package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GpsOdometerStoreTest {

    @Test
    fun haversineKm_calculatesKnownDistanceAccurately() {
        // ~1.84 km between two points in Karur, Tamil Nadu
        val dist = GpsOdometerStore.haversineKm(10.9584, 78.0812, 10.9642, 78.0958)
        assertEquals(1.72, dist, 0.15)
        assertEquals(0.0, GpsOdometerStore.haversineKm(10.95, 78.08, 10.95, 78.08), 0.0001)
    }

    @Test
    fun shouldAcceptGpsStep_filtersJitterPoorAccuracyStationaryAndSpikes() {
        assertFalse(GpsOdometerStore.shouldAcceptGpsStep(0.005, 8f)) // 5 m drift
        assertFalse(GpsOdometerStore.shouldAcceptGpsStep(0.010, 18f)) // < 0.75 * 18m = 13.5m noise floor
        assertFalse(GpsOdometerStore.shouldAcceptGpsStep(0.05, 30f)) // > 20m accuracy gate
        assertFalse(GpsOdometerStore.shouldAcceptGpsStep(0.010, 8f, reportedSpeedMps = 0.2f)) // stationary creep
        assertFalse(GpsOdometerStore.shouldAcceptGpsStep(0.20, 8f, elapsedDeltaSec = 1.0)) // 720 km/h spike
        assertFalse(GpsOdometerStore.shouldAcceptGpsStep(3.2, 6f)) // teleport spike
        assertTrue(GpsOdometerStore.shouldAcceptGpsStep(0.025, 10f, elapsedDeltaSec = 2.0, reportedSpeedMps = 12f))
        assertTrue(GpsOdometerStore.shouldAcceptGpsStep(0.005, 10f, elapsedDeltaSec = 1.0, reportedSpeedMps = 5.0f)) // 5m turn step accepted when moving
        assertTrue(GpsOdometerStore.shouldAcceptGpsStep(0.020, 24f, elapsedDeltaSec = 2.0, reportedSpeedMps = 8.0f)) // <= 25m accuracy accepted
    }

    @Test
    fun computeLiveMileage_handlesExactFuelAndAutoEfficiencyZones() {
        // Idle with no fuel returns null
        val idle = GpsOdometerStore.computeLiveMileage(
            tripKm = 0.0,
            fuelLiters = null,
            currentSpeedKmh = 0.0,
            baselineKmPerL = 46.5,
            ecoMinKmh = 38.0,
            ecoMaxKmh = 62.0,
            isTrackingActive = false
        )
        assertNull(idle.kmPerL)
        assertFalse(idle.isExactFuelBased)

        // Active ride in eco band returns boosted auto estimate
        val eco = GpsOdometerStore.computeLiveMileage(
            tripKm = 2.4,
            fuelLiters = null,
            currentSpeedKmh = 50.0,
            baselineKmPerL = 46.5,
            ecoMinKmh = 38.0,
            ecoMaxKmh = 62.0,
            isTrackingActive = true
        )
        assertNotNull(eco.kmPerL)
        assertFalse(eco.isExactFuelBased)
        assertEquals(46.5 * 1.07, eco.kmPerL ?: 0.0, 0.01)

        // Exact fuel entered calculates tripKm / fuelLiters
        val exact = GpsOdometerStore.computeLiveMileage(
            tripKm = 22.4,
            fuelLiters = 0.5,
            currentSpeedKmh = 48.0,
            baselineKmPerL = 46.5,
            ecoMinKmh = 38.0,
            ecoMaxKmh = 62.0,
            isTrackingActive = true
        )
        assertTrue(exact.isExactFuelBased)
        assertEquals(44.8, exact.kmPerL ?: 0.0, 0.001)
    }

    @Test
    fun formatOdometerDigits_defaultsToZeroAndFormatsTenths() {
        assertEquals("000000" to '0', GpsOdometerStore.formatOdometerDigits(0.0))
        assertEquals("024580" to '4', GpsOdometerStore.formatOdometerDigits(24580.47))
        assertEquals("000000" to '0', GpsOdometerStore.formatOdometerDigits(-5.0))
    }

    @Test
    fun serializeAndParseTripsJson_roundTripsFields() {
        val original = listOf(
            GpsTripRecord(
                id = "trip-1",
                vehicleName = "My Bike",
                startOdoKm = 0.0,
                endOdoKm = 12.6,
                distanceKm = 12.6,
                durationSec = 945L,
                avgSpeedKmh = 48.0,
                maxSpeedKmh = 64.0,
                startLat = 10.9584,
                startLng = 78.0812,
                endLat = 10.9896,
                endLng = 78.1492,
                fuelLiters = 0.28,
                mileageKmPerL = 45.0,
                startedAtMillis = 1_700_000_000_000L,
                endedAtMillis = 1_700_000_945_000L
            )
        )
        val json = GpsOdometerStore.serializeTripsJson(original)
        val parsed = GpsOdometerStore.parseTripsJson(json)
        assertEquals(1, parsed.size)
        assertEquals("trip-1", parsed.first().id)
        assertEquals(12.6, parsed.first().distanceKm, 0.001)
        assertEquals(45.0, parsed.first().mileageKmPerL ?: 0.0, 0.001)
        assertEquals("15:45", GpsOdometerStore.formatDuration(parsed.first().durationSec))
    }

    @Test
    fun isSpeedLimitExceeded_checksThresholdSafely() {
        assertFalse(GpsOdometerStore.isSpeedLimitExceeded(95.0, null))
        assertFalse(GpsOdometerStore.isSpeedLimitExceeded(60.0, 60))
        assertTrue(GpsOdometerStore.isSpeedLimitExceeded(60.5, 60))
        assertFalse(GpsOdometerStore.isSpeedLimitExceeded(Double.NaN, 60))
    }
}
