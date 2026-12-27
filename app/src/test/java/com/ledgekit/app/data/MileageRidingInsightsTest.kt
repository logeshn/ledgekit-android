package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class MileageRidingInsightsTest {

    private fun epochMs(year: Int, monthZeroBased: Int, day: Int, hour: Int = 9): Long =
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    @Test
    fun emptyEvents_returnsZeroScoreAndEmptyRows() {
        val summary = ReserveLabStore.computeSummary(
            vehicleName = "My Bike",
            allEvents = emptyList()
        )
        val report = MileageRidingInsights.compute(summary)
        assertTrue(report.rowsDesc.isEmpty())
        assertEquals(0, report.dna.score)
        assertEquals("Building Baseline", report.dna.headline)
        assertNull(report.patterns.bestStretch)
    }

    @Test
    fun singleLap_classifiesAsBaselineWithoutNaN() {
        val events = listOf(
            ReserveLabEvent(
                id = "r1",
                vehicleName = "My Bike",
                type = ReserveLabEventType.RESERVE_HIT,
                odometerKm = 10000.0,
                timestampMs = epochMs(2026, Calendar.DECEMBER, 18)
            ),
            ReserveLabEvent(
                id = "f1",
                vehicleName = "My Bike",
                type = ReserveLabEventType.FILL_UP,
                odometerKm = 10000.0,
                timestampMs = epochMs(2026, Calendar.DECEMBER, 18, 10),
                amountInr = 101.0,
                pricePerLiter = 101.0,
                liters = 1.0
            ),
            ReserveLabEvent(
                id = "r2",
                vehicleName = "My Bike",
                type = ReserveLabEventType.RESERVE_HIT,
                odometerKm = 10045.0,
                timestampMs = epochMs(2026, Calendar.DECEMBER, 20)
            )
        )
        val summary = ReserveLabStore.computeSummary("My Bike", events)
        val report = MileageRidingInsights.compute(summary)

        assertEquals(1, report.rowsDesc.size)
        val row = report.rowsDesc.first()
        assertEquals(RidingStyleTag.BASELINE, row.style)
        assertEquals(45.0, row.mileageKmPerL, 0.01)
        assertEquals(22.5, row.kmPerDay ?: 0.0, 0.1)
        assertEquals("Building Baseline", report.dna.headline)
    }

    @Test
    fun multiLapBikeData_computesStylesPatternsAndProjections() {
        // 4 completed laps spanning weekdays and weekends with 1L and 2L fills
        val events = listOf(
            // Anchor reserve hit: Thu 17 Dec
            ReserveLabEvent(
                id = "r0",
                vehicleName = "My Bike",
                type = ReserveLabEventType.RESERVE_HIT,
                odometerKm = 20000.0,
                timestampMs = epochMs(2026, Calendar.DECEMBER, 17)
            ),
            ReserveLabEvent(
                id = "f1",
                vehicleName = "My Bike",
                type = ReserveLabEventType.FILL_UP,
                odometerKm = 20000.0,
                timestampMs = epochMs(2026, Calendar.DECEMBER, 17, 10),
                amountInr = 101.0,
                pricePerLiter = 101.0,
                liters = 1.0
            ),
            // Lap 1 ends Fri 18 Dec (Weekday): 37 km / 1L = 37 km/L -> Heavy City
            ReserveLabEvent(
                id = "r1",
                vehicleName = "My Bike",
                type = ReserveLabEventType.RESERVE_HIT,
                odometerKm = 20037.0,
                timestampMs = epochMs(2026, Calendar.DECEMBER, 18),
                routeTag = LapRouteTag.CITY
            ),
            ReserveLabEvent(
                id = "f2",
                vehicleName = "My Bike",
                type = ReserveLabEventType.FILL_UP,
                odometerKm = 20037.0,
                timestampMs = epochMs(2026, Calendar.DECEMBER, 18, 10),
                amountInr = 202.0,
                pricePerLiter = 101.0,
                liters = 2.0
            ),
            // Lap 2 ends Sun 20 Dec (Weekend): 100 km / 2L = 50 km/L -> Smooth Eco
            ReserveLabEvent(
                id = "r2",
                vehicleName = "My Bike",
                type = ReserveLabEventType.RESERVE_HIT,
                odometerKm = 20137.0,
                timestampMs = epochMs(2026, Calendar.DECEMBER, 20),
                routeTag = LapRouteTag.HIGHWAY
            ),
            ReserveLabEvent(
                id = "f3",
                vehicleName = "My Bike",
                type = ReserveLabEventType.FILL_UP,
                odometerKm = 20137.0,
                timestampMs = epochMs(2026, Calendar.DECEMBER, 20, 10),
                amountInr = 101.0,
                pricePerLiter = 101.0,
                liters = 1.0
            ),
            // Lap 3 ends Tue 22 Dec (Weekday): 45 km / 1L = 45 km/L -> Balanced
            ReserveLabEvent(
                id = "r3",
                vehicleName = "My Bike",
                type = ReserveLabEventType.RESERVE_HIT,
                odometerKm = 20182.0,
                timestampMs = epochMs(2026, Calendar.DECEMBER, 22)
            ),
            ReserveLabEvent(
                id = "f4",
                vehicleName = "My Bike",
                type = ReserveLabEventType.FILL_UP,
                odometerKm = 20182.0,
                timestampMs = epochMs(2026, Calendar.DECEMBER, 22, 10),
                amountInr = 202.0,
                pricePerLiter = 101.0,
                liters = 2.0
            ),
            // Lap 4 ends Sat 26 Dec (Weekend): 98 km / 2L = 49 km/L -> Smooth Eco
            ReserveLabEvent(
                id = "r4",
                vehicleName = "My Bike",
                type = ReserveLabEventType.RESERVE_HIT,
                odometerKm = 20280.0,
                timestampMs = epochMs(2026, Calendar.DECEMBER, 26)
            )
        )

        val summary = ReserveLabStore.computeSummary("My Bike", events)
        val report = MileageRidingInsights.compute(summary)

        assertEquals(4, report.rowsDesc.size)
        // Newest first (r4)
        assertEquals("r4", report.rowsDesc.first().endEventId)
        assertEquals(RidingStyleTag.SMOOTH_ECO, report.rowsDesc.first().style)
        // Oldest last (r1)
        assertEquals("r1", report.rowsDesc.last().endEventId)
        assertEquals(RidingStyleTag.HEAVY_CITY, report.rowsDesc.last().style)

        // Score & percentages
        assertTrue(report.dna.score in 40..98)
        assertEquals(100, report.dna.ecoPct + report.dna.balancedPct + report.dna.heavyPct)
        assertNotNull(report.dna.avgDailyKm)
        assertNotNull(report.dna.avgRefillEveryDays)

        // Weekend vs Weekday & Small vs Larger fill
        assertEquals(2, report.patterns.weekdayCount)
        assertEquals(2, report.patterns.weekendCount)
        assertEquals(2, report.patterns.smallFillCount)
        assertEquals(2, report.patterns.largerFillCount)
        assertTrue((report.patterns.weekendAvgKmPerL ?: 0.0) > (report.patterns.weekdayAvgKmPerL ?: 0.0))
        assertTrue((report.patterns.largerFillAvgKmPerL ?: 0.0) > (report.patterns.smallFillAvgKmPerL ?: 0.0))
        assertEquals("r2", report.patterns.bestStretch?.endEventId)
        assertEquals("r1", report.patterns.worstStretch?.endEventId)
        assertNotNull(report.patterns.projectedMonthlyKm)
        assertNotNull(report.patterns.projectedMonthlySpendInr)
        assertTrue(report.tips.isNotEmpty())
    }

    @Test
    fun excludedLap_isFlaggedAndOmittedFromDnaCounts() {
        val events = listOf(
            ReserveLabEvent(
                id = "r0",
                vehicleName = "My Bike",
                type = ReserveLabEventType.RESERVE_HIT,
                odometerKm = 1000.0,
                timestampMs = epochMs(2026, Calendar.DECEMBER, 10)
            ),
            ReserveLabEvent(
                id = "f1",
                vehicleName = "My Bike",
                type = ReserveLabEventType.FILL_UP,
                odometerKm = 1000.0,
                timestampMs = epochMs(2026, Calendar.DECEMBER, 10, 10),
                amountInr = 100.0,
                pricePerLiter = 100.0,
                liters = 1.0
            ),
            ReserveLabEvent(
                id = "r1",
                vehicleName = "My Bike",
                type = ReserveLabEventType.RESERVE_HIT,
                odometerKm = 1044.0,
                timestampMs = epochMs(2026, Calendar.DECEMBER, 12)
            ),
            ReserveLabEvent(
                id = "f2",
                vehicleName = "My Bike",
                type = ReserveLabEventType.FILL_UP,
                odometerKm = 1044.0,
                timestampMs = epochMs(2026, Calendar.DECEMBER, 12, 10),
                amountInr = 100.0,
                pricePerLiter = 100.0,
                liters = 1.0
            ),
            ReserveLabEvent(
                id = "r2",
                vehicleName = "My Bike",
                type = ReserveLabEventType.RESERVE_HIT,
                odometerKm = 1090.0,
                timestampMs = epochMs(2026, Calendar.DECEMBER, 14)
            ),
            ReserveLabEvent(
                id = "f3",
                vehicleName = "My Bike",
                type = ReserveLabEventType.FILL_UP,
                odometerKm = 1090.0,
                timestampMs = epochMs(2026, Calendar.DECEMBER, 14, 10),
                amountInr = 100.0,
                pricePerLiter = 100.0,
                liters = 1.0
            ),
            // Missed fill anomaly: 120 km / 1L = 120 km/L (> 1.35x median)
            ReserveLabEvent(
                id = "r3",
                vehicleName = "My Bike",
                type = ReserveLabEventType.RESERVE_HIT,
                odometerKm = 1210.0,
                timestampMs = epochMs(2026, Calendar.DECEMBER, 18)
            )
        )

        val summary = ReserveLabStore.computeSummary("My Bike", events)
        val report = MileageRidingInsights.compute(summary)

        val flagged = report.rowsDesc.first { it.endEventId == "r3" }
        assertTrue(flagged.isExcluded)
        assertEquals(RidingStyleTag.EXCLUDED, flagged.style)
        assertEquals(2, report.dna.ecoCount + report.dna.balancedCount + report.dna.heavyCount)
    }
}
