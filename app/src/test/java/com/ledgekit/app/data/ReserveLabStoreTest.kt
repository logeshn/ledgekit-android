package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReserveLabStoreTest {

    @Test
    fun sameOdometerSortPlacesReserveHitBeforeFillUp() {
        val fill = ReserveLabEvent(
            id = "f1",
            vehicleName = "My Bike",
            type = ReserveLabEventType.FILL_UP,
            odometerKm = 73700.0,
            timestampMs = 1000L,
            amountInr = 200.0,
            pricePerLiter = 100.0,
            liters = 2.0
        )
        val hit = ReserveLabEvent(
            id = "r1",
            vehicleName = "My Bike",
            type = ReserveLabEventType.RESERVE_HIT,
            odometerKm = 73700.0,
            timestampMs = 2000L
        )
        val sorted = ReserveLabStore.sortChronological(listOf(fill, hit))
        assertEquals(ReserveLabEventType.RESERVE_HIT, sorted[0].type)
        assertEquals(ReserveLabEventType.FILL_UP, sorted[1].type)
    }

    @Test
    fun computesExactLapsLowSampleAndConfidenceBand() {
        val events = listOf(
            ReserveLabEvent(
                id = "r0", vehicleName = "My Bike", type = ReserveLabEventType.RESERVE_HIT,
                odometerKm = 1000.0, timestampMs = 1L
            ),
            ReserveLabEvent(
                id = "f1", vehicleName = "My Bike", type = ReserveLabEventType.FILL_UP,
                odometerKm = 1000.0, timestampMs = 2L, amountInr = 200.0, pricePerLiter = 100.0, liters = 2.0
            ),
            ReserveLabEvent(
                id = "r1", vehicleName = "My Bike", type = ReserveLabEventType.RESERVE_HIT,
                odometerKm = 1084.0, timestampMs = 3L,
                loadTag = LapLoadTag.SINGLE, terrainTag = LapTerrainTag.FLAT, routeTag = LapRouteTag.CITY
            ),
            ReserveLabEvent(
                id = "f2", vehicleName = "My Bike", type = ReserveLabEventType.FILL_UP,
                odometerKm = 1085.0, timestampMs = 4L, amountInr = 400.0, pricePerLiter = 100.0, liters = 4.0
            ),
            ReserveLabEvent(
                id = "r2", vehicleName = "My Bike", type = ReserveLabEventType.RESERVE_HIT,
                odometerKm = 1236.0, timestampMs = 5L,
                loadTag = LapLoadTag.DOUBLES, terrainTag = LapTerrainTag.HILL, routeTag = LapRouteTag.CITY
            ),
            ReserveLabEvent(
                id = "f3", vehicleName = "My Bike", type = ReserveLabEventType.FILL_UP,
                odometerKm = 1236.0, timestampMs = 6L, amountInr = 200.0, pricePerLiter = 100.0, liters = 2.0
            )
        )

        val summary = ReserveLabStore.computeSummary(
            vehicleName = "My Bike",
            allEvents = events,
            baselineMode = ReserveBaselineMode.ROLLING_3
        )

        assertEquals(2, summary.lapsChrono.size)
        assertTrue(summary.lapsChrono[0].isLowSample)
        assertFalse(summary.lapsChrono[1].isLowSample)
        assertEquals(42.0, summary.lapsChrono[0].mileageKmPerL, 0.01)
        assertEquals(38.0, summary.lapsChrono[1].mileageKmPerL, 0.01)
        val low = requireNotNull(summary.expectedLowOdo)
        val mid = requireNotNull(summary.expectedReserveOdo)
        val high = requireNotNull(summary.expectedHighOdo)
        assertTrue(low < mid)
        assertTrue(mid < high)
        assertEquals(2, summary.loadBreakdown.size)
        assertEquals(2, summary.terrainBreakdown.size)
    }

    @Test
    fun anomalyGuardAutoExcludesSuspiciousMissedFillLap() {
        val events = listOf(
            ReserveLabEvent(id = "r0", vehicleName = "My Bike", type = ReserveLabEventType.RESERVE_HIT, odometerKm = 0.0, timestampMs = 1L),
            ReserveLabEvent(id = "f1", vehicleName = "My Bike", type = ReserveLabEventType.FILL_UP, odometerKm = 0.0, timestampMs = 2L, amountInr = 200.0, pricePerLiter = 100.0, liters = 2.0),
            ReserveLabEvent(id = "r1", vehicleName = "My Bike", type = ReserveLabEventType.RESERVE_HIT, odometerKm = 80.0, timestampMs = 3L),
            ReserveLabEvent(id = "f2", vehicleName = "My Bike", type = ReserveLabEventType.FILL_UP, odometerKm = 80.0, timestampMs = 4L, amountInr = 200.0, pricePerLiter = 100.0, liters = 2.0),
            ReserveLabEvent(id = "r2", vehicleName = "My Bike", type = ReserveLabEventType.RESERVE_HIT, odometerKm = 162.0, timestampMs = 5L),
            ReserveLabEvent(id = "f3", vehicleName = "My Bike", type = ReserveLabEventType.FILL_UP, odometerKm = 162.0, timestampMs = 6L, amountInr = 200.0, pricePerLiter = 100.0, liters = 2.0),
            // Suspicious 75 km/L lap (> 1.35x median ~41)
            ReserveLabEvent(id = "r3", vehicleName = "My Bike", type = ReserveLabEventType.RESERVE_HIT, odometerKm = 312.0, timestampMs = 7L)
        )

        val summary = ReserveLabStore.computeSummary("My Bike", events)
        assertEquals(1, summary.anomalyCount)
        assertTrue(summary.lapsChrono[2].isAnomaly)
        assertTrue(summary.lapsChrono[2].isExcluded)
        assertEquals(2, summary.validLapCount)
        assertEquals(40.5, requireNotNull(summary.weightedAvgMileage), 0.01)
    }

    @Test
    fun customBaselineOverridesActiveMileage() {
        val events = listOf(
            ReserveLabEvent(id = "r0", vehicleName = "My Bike", type = ReserveLabEventType.RESERVE_HIT, odometerKm = 1000.0, timestampMs = 1L),
            ReserveLabEvent(id = "f1", vehicleName = "My Bike", type = ReserveLabEventType.FILL_UP, odometerKm = 1000.0, timestampMs = 2L, amountInr = 200.0, pricePerLiter = 100.0, liters = 2.0)
        )
        val summary = ReserveLabStore.computeSummary(
            vehicleName = "My Bike",
            allEvents = events,
            baselineMode = ReserveBaselineMode.CUSTOM,
            customMileageKmPerL = 35.0
        )
        assertEquals(35.0, summary.activeMileageKmPerL, 0.001)
        assertEquals(70.0, summary.expectedRangeKm, 0.001)
        assertEquals(1070.0, requireNotNull(summary.expectedReserveOdo), 0.001)
    }

    @Test
    fun fuelLogBandHelperComputesLowMidHigh() {
        val band = ReserveLabStore.computeExpectedReserveBand(
            openLiters = 2.0,
            anchorOdo = 74000.0,
            rateKmPerL = 40.0,
            spreadRatio = 0.10
        )
        val nonNullBand = requireNotNull(band)
        assertEquals(74072.0, nonNullBand.first, 0.01)
        assertEquals(74080.0, nonNullBand.second, 0.01)
        assertEquals(74088.0, nonNullBand.third, 0.01)
    }

    @Test
    fun toFuelFillEntryAnchorsReserveFillToPrecedingReserveHitAndKeepsTopUpsUnanchored() {
        val r0 = ReserveLabEvent(
            id = "r0", vehicleName = "My Bike", type = ReserveLabEventType.RESERVE_HIT,
            odometerKm = 74390.0, timestampMs = 1000L
        )
        val f1 = ReserveLabEvent(
            id = "f1", vehicleName = "My Bike", type = ReserveLabEventType.FILL_UP,
            odometerKm = 74395.0, timestampMs = 2000L,
            amountInr = 200.0, pricePerLiter = 108.03, liters = 1.85,
            city = "Karur", note = "Shell pump"
        )
        val f2 = ReserveLabEvent(
            id = "f2", vehicleName = "My Bike", type = ReserveLabEventType.FILL_UP,
            odometerKm = 74420.0, timestampMs = 3000L,
            amountInr = 300.0, pricePerLiter = 108.03, liters = 2.78,
            city = "Chennai"
        )
        val all = listOf(r0, f1, f2)

        val firstEntry = ReserveLabStore.toFuelFillEntry(f1, all)
        assertTrue(firstEntry.isReserve)
        assertEquals(74390.0, firstEntry.odometerKm, 0.01)
        assertEquals("Karur", firstEntry.city)
        assertEquals("Filled at 74395 km · Shell pump", firstEntry.note)
        assertEquals(200.0, firstEntry.amountPaid, 0.01)

        val secondEntry = ReserveLabStore.toFuelFillEntry(f2, all)
        assertFalse(secondEntry.isReserve)
        assertEquals(74420.0, secondEntry.odometerKm, 0.01)
        assertEquals("Chennai", secondEntry.city)
        assertEquals("", secondEntry.note)
    }

    @Test
    fun lapTracksIndividualFillLitersBreakdownAcrossAddonFills() {
        val events = listOf(
            ReserveLabEvent(
                id = "r0", vehicleName = "My Bike", type = ReserveLabEventType.RESERVE_HIT,
                odometerKm = 74410.0, timestampMs = 1L
            ),
            ReserveLabEvent(
                id = "f1", vehicleName = "My Bike", type = ReserveLabEventType.FILL_UP,
                odometerKm = 74410.0, timestampMs = 2L, amountInr = 200.0, pricePerLiter = 108.03, liters = 1.85
            ),
            ReserveLabEvent(
                id = "f2", vehicleName = "My Bike", type = ReserveLabEventType.FILL_UP,
                odometerKm = 74450.0, timestampMs = 3L, amountInr = 100.0, pricePerLiter = 108.03, liters = 0.93
            ),
            ReserveLabEvent(
                id = "r1", vehicleName = "My Bike", type = ReserveLabEventType.RESERVE_HIT,
                odometerKm = 74540.0, timestampMs = 4L
            )
        )
        val summary = ReserveLabStore.computeSummary("My Bike", events)
        assertEquals(1, summary.lapsChrono.size)
        val lap = summary.lapsChrono[0]
        assertEquals(130.0, lap.distanceKm, 0.01)
        assertEquals(2.78, lap.liters, 0.01)
        assertEquals(listOf(1.85, 0.93), lap.fillLitersBreakdown)
        assertEquals(46.76, lap.mileageKmPerL, 0.05)
    }

    @Test
    fun computesExpectedTankDryWhenOnlyReserveHitIsLogged() {
        val reserveOnly = listOf(
            ReserveLabEvent(
                id = "r0",
                vehicleName = "My Bike",
                type = ReserveLabEventType.RESERVE_HIT,
                odometerKm = 74500.0,
                timestampMs = 1L
            )
        )
        val drySummary = ReserveLabStore.computeSummary(
            vehicleName = "My Bike",
            allEvents = reserveOnly,
            fallbackMileageKmPerL = 42.0,
            reserveCapacityLiters = 2.0
        )
        assertTrue(drySummary.isOnReserveOnly)
        assertNull(drySummary.expectedReserveOdo)
        assertEquals(84.0, drySummary.expectedTankDryRangeKm, 0.01)
        val midDry = requireNotNull(drySummary.expectedTankDryOdo)
        val lowDry = requireNotNull(drySummary.expectedTankDryLowOdo)
        val highDry = requireNotNull(drySummary.expectedTankDryHighOdo)
        assertEquals(74584.0, midDry, 0.01)
        assertTrue(lowDry < midDry)
        assertTrue(midDry < highDry)

        val withFill = reserveOnly + ReserveLabEvent(
            id = "f1",
            vehicleName = "My Bike",
            type = ReserveLabEventType.FILL_UP,
            odometerKm = 74502.0,
            timestampMs = 2L,
            amountInr = 200.0,
            pricePerLiter = 100.0,
            liters = 2.0
        )
        val fillSummary = ReserveLabStore.computeSummary(
            vehicleName = "My Bike",
            allEvents = withFill,
            fallbackMileageKmPerL = 42.0,
            reserveCapacityLiters = 2.0
        )
        assertFalse(fillSummary.isOnReserveOnly)
        assertNull(fillSummary.expectedTankDryOdo)
        assertEquals(74584.0, requireNotNull(fillSummary.expectedReserveOdo), 0.01)
    }
}
