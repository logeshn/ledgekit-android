package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MileageStoreTest {

    @Test
    fun normalMultiFillComputesIndividualAndCommonAverage() {
        val entries = listOf(
            FuelFillEntry(id = "1", vehicleName = "My Bike", dateMillis = 1000L, odometerKm = 10000.0, liters = 5.0, amountPaid = 500.0, pricePerLiter = 100.0, tripName = "Daily"),
            FuelFillEntry(id = "2", vehicleName = "My Bike", dateMillis = 2000L, odometerKm = 10200.0, liters = 4.0, amountPaid = 400.0, pricePerLiter = 100.0, tripName = "Daily"),
            FuelFillEntry(id = "3", vehicleName = "My Bike", dateMillis = 3000L, odometerKm = 10450.0, liters = 5.0, amountPaid = 500.0, pricePerLiter = 100.0, tripName = "Chennai Trip")
        )
        val summary = MileageStore.computeVehicleSummary("My Bike", entries)
        // Total dist = 450 km, consumed liters = 4 + 5 = 9 L -> common avg = 50.0 km/L
        assertNotNull(summary.averageMileageKmPerL)
        assertEquals(50.0, summary.averageMileageKmPerL!!, 0.01)
        assertEquals(2, summary.trips.size)
        val chennai = summary.trips.first { it.tripName == "Chennai Trip" }
        assertEquals(250.0, chennai.totalDistanceKm, 0.01)
        assertEquals(50.0, chennai.avgMileageKmPerL!!, 0.01)
    }

    @Test
    fun missedFillWithEstimateAdaptsMileageAndCommonAverage() {
        val entries = listOf(
            FuelFillEntry(id = "1", vehicleName = "My Bike", dateMillis = 1000L, odometerKm = 10000.0, liters = 5.0, amountPaid = 500.0, pricePerLiter = 100.0),
            // User missed a 5L refill at ~10250 km and logged 5L at 10500 km with estimatedMissedLiters = 5.0
            FuelFillEntry(
                id = "2", vehicleName = "My Bike", dateMillis = 2000L, odometerKm = 10500.0,
                liters = 5.0, amountPaid = 500.0, pricePerLiter = 100.0,
                missedPreviousFill = true, estimatedMissedLiters = 5.0, estimatedMissedSpend = 500.0
            )
        )
        val summary = MileageStore.computeVehicleSummary("My Bike", entries)
        val latest = summary.entriesWithMetrics.first()
        assertTrue(latest.isAdaptedWithMissedEstimate)
        // 500 km / (5 + 5 L) = 50.0 km/L
        assertEquals(50.0, latest.mileageKmPerL!!, 0.01)
        assertEquals(50.0, summary.averageMileageKmPerL!!, 0.01)
        assertEquals(2.0, latest.costPerKm!!, 0.01)
    }

    @Test
    fun autoDetectsUnloggedMissedFillAndProtectsCommonAverage() {
        val entries = listOf(
            FuelFillEntry(id = "1", vehicleName = "My Bike", dateMillis = 1000L, odometerKm = 10000.0, liters = 5.0, amountPaid = 500.0, pricePerLiter = 100.0),
            FuelFillEntry(id = "2", vehicleName = "My Bike", dateMillis = 2000L, odometerKm = 10200.0, liters = 4.0, amountPaid = 400.0, pricePerLiter = 100.0), // 50 km/L
            // Forgot to log a fill in between -> 500 km on only 4 L = 125 km/L spike!
            FuelFillEntry(id = "3", vehicleName = "My Bike", dateMillis = 3000L, odometerKm = 10700.0, liters = 4.0, amountPaid = 400.0, pricePerLiter = 100.0)
        )
        val summary = MileageStore.computeVehicleSummary("My Bike", entries)
        val latest = summary.entriesWithMetrics.first()
        assertTrue(latest.isMissedFillGap)
        assertNull(latest.mileageKmPerL)
        assertNotNull(latest.autoDetectedMissedLiters)
        // Common average stays protected at 50.0 km/L instead of jumping to 87.5 km/L!
        assertEquals(50.0, summary.averageMileageKmPerL!!, 0.01)
        assertEquals(1, summary.missedGapCount)
    }
}
