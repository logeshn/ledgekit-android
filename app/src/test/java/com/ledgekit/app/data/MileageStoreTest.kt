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

    @Test
    fun reserveToReservePoolsPartialFillsAndHandlesSkippedOdometer() {
        val entries = listOf(
            // 1. Reserve Start @ 1,000 km: ₹200 (2.0 L)
            FuelFillEntry(
                id = "p1",
                vehicleName = "My Bike",
                dateMillis = 1000L,
                odometerKm = 1000.0,
                liters = 2.0,
                amountPaid = 200.0,
                pricePerLiter = 100.0,
                isReserve = true
            ),
            // 2. Partial fill @ 1,100 km: ₹300 (3.0 L) -> Pooled into Reserve cycle (no fake mileage)
            FuelFillEntry(
                id = "p2",
                vehicleName = "My Bike",
                dateMillis = 2000L,
                odometerKm = 1100.0,
                liters = 3.0,
                amountPaid = 300.0,
                pricePerLiter = 100.0,
                isReserve = false
            ),
            // 3. Reserve Hit @ 1,225 km: ₹200 (2.0 L) -> Closes cycle: 225 km / 5.0 L = 45.0 km/L, starts next cycle
            FuelFillEntry(
                id = "p3",
                vehicleName = "My Bike",
                dateMillis = 3000L,
                odometerKm = 1225.0,
                liters = 2.0,
                amountPaid = 200.0,
                pricePerLiter = 100.0,
                isReserve = true
            ),
            // 4. Partial fill with skipped odometer (0.0): ₹200 (2.0 L) -> Pooled into open cycle
            FuelFillEntry(
                id = "p4",
                vehicleName = "My Bike",
                dateMillis = 4000L,
                odometerKm = 0.0,
                liters = 2.0,
                amountPaid = 200.0,
                pricePerLiter = 100.0,
                isReserve = false
            ),
            // 5. Partial fill @ 1,310 km: ₹150 (1.5 L) -> Pooled, Ran +85 km since 1,225 km
            FuelFillEntry(
                id = "p5",
                vehicleName = "My Bike",
                dateMillis = 5000L,
                odometerKm = 1310.0,
                liters = 1.5,
                amountPaid = 150.0,
                pricePerLiter = 100.0,
                isReserve = false
            )
        )

        val summary = MileageStore.computeVehicleSummary("My Bike", entries)
        assertEquals(45.0, summary.averageMileageKmPerL!!, 0.01)
        assertEquals(45.0, summary.latestMileageKmPerL!!, 0.01)
        assertEquals(310.0, summary.totalDistanceKm, 0.01)
        assertTrue(summary.hasOpenReserveCycle)
        assertEquals(550.0, summary.openReserveSpend, 0.01)
        assertEquals(5.5, summary.openReserveLiters, 0.01)
        assertEquals(1225.0, summary.openReserveStartOdo!!, 0.01)
        assertEquals(3, summary.openReserveFillCount)

        val byId = summary.entriesWithMetrics.associateBy { it.entry.id }
        assertEquals("Reserve Start", byId["p1"]!!.calculationMethod)
        assertNull(byId["p1"]!!.mileageKmPerL)

        assertEquals("Pooled (Reserve)", byId["p2"]!!.calculationMethod)
        assertNull(byId["p2"]!!.mileageKmPerL)
        assertEquals(100.0, byId["p2"]!!.distanceSincePrevKm!!, 0.01)

        assertEquals("Reserve-to-Reserve", byId["p3"]!!.calculationMethod)
        assertEquals(45.0, byId["p3"]!!.mileageKmPerL!!, 0.01)
        assertEquals(225.0, byId["p3"]!!.cycleDistanceKm!!, 0.01)
        assertEquals(5.0, byId["p3"]!!.cycleLiters!!, 0.01)
        assertEquals(125.0, byId["p3"]!!.distanceSincePrevKm!!, 0.01)

        assertEquals("Pooled (Reserve)", byId["p4"]!!.calculationMethod)
        assertNull(byId["p4"]!!.mileageKmPerL)
        assertNull(byId["p4"]!!.distanceSincePrevKm)

        assertEquals("Pooled (Reserve)", byId["p5"]!!.calculationMethod)
        assertNull(byId["p5"]!!.mileageKmPerL)
        assertEquals(85.0, byId["p5"]!!.distanceSincePrevKm!!, 0.01)
    }
}
