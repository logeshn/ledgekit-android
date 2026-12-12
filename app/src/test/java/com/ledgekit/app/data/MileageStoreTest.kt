package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MileageStoreTest {

    @Test
    fun multiTripRefillsComputeIndividualAndCommonAverage() {
        val entries = listOf(
            FuelFillEntry(
                id = "1",
                vehicleName = "Sport Bike",
                dateMillis = 1000L,
                odometerKm = 10000.0,
                liters = 5.0,
                amountPaid = 500.0,
                pricePerLiter = 100.0,
                isFullTank = true,
                tripName = "Ooty Trip"
            ),
            FuelFillEntry(
                id = "2",
                vehicleName = "Sport Bike",
                dateMillis = 2000L,
                odometerKm = 10200.0,
                liters = 5.0,
                amountPaid = 500.0,
                pricePerLiter = 100.0,
                isFullTank = true,
                tripName = "Ooty Trip"
            ),
            FuelFillEntry(
                id = "3",
                vehicleName = "Sport Bike",
                dateMillis = 3000L,
                odometerKm = 10450.0,
                liters = 5.0,
                amountPaid = 500.0,
                pricePerLiter = 100.0,
                isFullTank = true,
                tripName = "Daily Commute"
            )
        )

        val summary = MileageStore.computeVehicleSummary("Sport Bike", entries)
        assertEquals(45.0, summary.averageMileageKmPerL!!, 0.01)
        assertEquals(50.0, summary.latestMileageKmPerL!!, 0.01)
        assertEquals(2, summary.trips.size)
    }

    @Test
    fun reserveToReserveUsesPreviousFillFuelForMileage() {
        // Fill #1 at Reserve (10,000 km): puts ₹500 (5.0 L at ₹100/L)
        // Fill #2 at Reserve (10,225 km): hits reserve again and puts ₹300 (3.0 L)
        // Mileage for 225 km MUST use Fill #1's 5.0 L => 225 / 5.0 = 45.0 km/L (NOT 225 / 3.0 = 75 km/L!)
        val entries = listOf(
            FuelFillEntry(
                id = "r1",
                vehicleName = "TVS Jupiter",
                dateMillis = 1000L,
                odometerKm = 10000.0,
                liters = 5.0,
                amountPaid = 500.0,
                pricePerLiter = 100.0,
                isFullTank = false,
                isReserve = true
            ),
            FuelFillEntry(
                id = "r2",
                vehicleName = "TVS Jupiter",
                dateMillis = 2000L,
                odometerKm = 10225.0,
                liters = 3.0,
                amountPaid = 300.0,
                pricePerLiter = 100.0,
                isFullTank = false,
                isReserve = true
            )
        )

        val summary = MileageStore.computeVehicleSummary("TVS Jupiter", entries)
        assertNotNull(summary.averageMileageKmPerL)
        assertEquals(45.0, summary.averageMileageKmPerL!!, 0.01)
        val latestMetric = summary.entriesWithMetrics.first()
        assertEquals("Reserve-to-Reserve", latestMetric.calculationMethod)
        assertEquals(45.0, latestMetric.mileageKmPerL!!, 0.01)
        assertEquals(500.0 / 225.0, latestMetric.costPerKm!!, 0.01)
    }

    @Test
    fun missedFillWithEstimateAdaptsMileageCleanly() {
        val entries = listOf(
            FuelFillEntry(
                id = "1",
                vehicleName = "My Bike",
                dateMillis = 1000L,
                odometerKm = 10000.0,
                liters = 5.0,
                amountPaid = 500.0,
                pricePerLiter = 100.0,
                isFullTank = true
            ),
            FuelFillEntry(
                id = "2",
                vehicleName = "My Bike",
                dateMillis = 2000L,
                odometerKm = 10450.0,
                liters = 5.0,
                amountPaid = 500.0,
                pricePerLiter = 100.0,
                isFullTank = true,
                missedPreviousFill = true,
                estimatedMissedLiters = 5.0,
                estimatedMissedSpend = 500.0
            )
        )

        val summary = MileageStore.computeVehicleSummary("My Bike", entries)
        assertEquals(45.0, summary.averageMileageKmPerL!!, 0.01)
        assertTrue(summary.entriesWithMetrics.first().isAdaptedWithMissedEstimate)
    }

    @Test
    fun autoDetectsUnloggedMissedFillSpikeAndProtectsCommonAverage() {
        val entries = listOf(
            FuelFillEntry(
                id = "1",
                vehicleName = "My Bike",
                dateMillis = 1000L,
                odometerKm = 10000.0,
                liters = 5.0,
                amountPaid = 500.0,
                pricePerLiter = 100.0,
                isFullTank = true
            ),
            FuelFillEntry(
                id = "2",
                vehicleName = "My Bike",
                dateMillis = 2000L,
                odometerKm = 10200.0,
                liters = 5.0,
                amountPaid = 500.0,
                pricePerLiter = 100.0,
                isFullTank = true
            ),
            FuelFillEntry(
                id = "3",
                vehicleName = "My Bike",
                dateMillis = 3000L,
                odometerKm = 10600.0,
                liters = 5.0,
                amountPaid = 500.0,
                pricePerLiter = 100.0,
                isFullTank = true
            )
        )

        val summary = MileageStore.computeVehicleSummary("My Bike", entries)
        assertEquals(40.0, summary.averageMileageKmPerL!!, 0.01)
        assertEquals(1, summary.missedGapCount)
        val flagged = summary.entriesWithMetrics.first()
        assertTrue(flagged.isMissedFillGap)
        assertNull(flagged.mileageKmPerL)
        assertNotNull(flagged.autoDetectedMissedLiters)
    }
}
