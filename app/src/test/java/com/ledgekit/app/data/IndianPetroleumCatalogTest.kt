package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IndianPetroleumCatalogTest {

    @Test
    fun defaultCatalogContainsAllMajorIndianPetroleumBrands() {
        assertEquals(19, IndianPetroleumCatalog.DEFAULT_BRANDS.size)
        assertTrue(IndianPetroleumCatalog.DEFAULT_BRANDS.contains("IndianOil (IOCL)"))
        assertTrue(IndianPetroleumCatalog.DEFAULT_BRANDS.contains("Bharat Petroleum (BPCL)"))
        assertTrue(IndianPetroleumCatalog.DEFAULT_BRANDS.contains("Hindustan Petroleum (HPCL)"))
        assertTrue(IndianPetroleumCatalog.DEFAULT_BRANDS.contains("Nayara Energy (Essar)"))
        assertTrue(IndianPetroleumCatalog.DEFAULT_BRANDS.contains("Jio-bp (Reliance)"))
        assertTrue(IndianPetroleumCatalog.DEFAULT_BRANDS.contains("Shell V-Power"))
        assertTrue(IndianPetroleumCatalog.DEFAULT_BRANDS.contains("MRPL (HiQ)"))
    }

    @Test
    fun typeAheadFilterIsCaseInsensitiveAndMergesCustomBunks() {
        val custom = listOf("Karur Bypass Bunk", "indianoil (iocl)")
        val merged = IndianPetroleumCatalog.mergedOptions(custom)
        assertEquals("Karur Bypass Bunk", merged.first())
        assertEquals(20, merged.size)

        val jioMatches = IndianPetroleumCatalog.filterOptions("jiobp", custom)
        assertEquals(listOf("Jio-bp (Reliance)"), jioMatches)

        val shellMatches = IndianPetroleumCatalog.filterOptions("SHELL", custom)
        assertEquals(listOf("Shell India", "Shell V-Power"), shellMatches)

        val customMatches = IndianPetroleumCatalog.filterOptions("bypass", custom)
        assertEquals(listOf("Karur Bypass Bunk"), customMatches)

        assertTrue(IndianPetroleumCatalog.hasExactMatch("shell india", custom))
        assertTrue(IndianPetroleumCatalog.hasExactMatch("karur bypass bunk", custom))
        assertFalse(IndianPetroleumCatalog.hasExactMatch("Local Highway Bunk", custom))
    }

    @Test
    fun computeSummaryAggregatesLowAverageMaxCostEfficiencyCityAndSpeed() {
        val events = listOf(
            // Lap 1: IndianOil (IOCL) in Karur @ ₹108/L -> 235 km / 5.0 L = 47.0 km/L, ₹2.30/km (Normal speed)
            ReserveLabEvent(
                id = "r0",
                vehicleName = "My Bike",
                type = ReserveLabEventType.RESERVE_HIT,
                odometerKm = 1000.0,
                timestampMs = 1_000L,
                city = "Karur",
                speedTag = LapSpeedTag.NORMAL
            ),
            ReserveLabEvent(
                id = "f1",
                vehicleName = "My Bike",
                type = ReserveLabEventType.FILL_UP,
                odometerKm = 1000.0,
                timestampMs = 2_000L,
                amountInr = 540.0,
                pricePerLiter = 108.0,
                liters = 5.0,
                city = "Karur",
                petroleumName = "IndianOil (IOCL)"
            ),
            // Lap 2: IndianOil XP95 in Karur @ ₹116/L -> 250 km / 5.0 L = 50.0 km/L, ₹2.32/km (High speed)
            ReserveLabEvent(
                id = "r1",
                vehicleName = "My Bike",
                type = ReserveLabEventType.RESERVE_HIT,
                odometerKm = 1235.0,
                timestampMs = 3_000L,
                city = "Karur",
                speedTag = LapSpeedTag.NORMAL
            ),
            ReserveLabEvent(
                id = "f2",
                vehicleName = "My Bike",
                type = ReserveLabEventType.FILL_UP,
                odometerKm = 1235.0,
                timestampMs = 4_000L,
                amountInr = 580.0,
                pricePerLiter = 116.0,
                liters = 5.0,
                city = "Karur",
                petroleumName = "IndianOil XP95"
            ),
            // Lap 3: IndianOil (IOCL) in Trichy @ ₹106/L -> 245 km / 5.0 L = 49.0 km/L, ₹2.16/km (Low speed)
            ReserveLabEvent(
                id = "r2",
                vehicleName = "My Bike",
                type = ReserveLabEventType.RESERVE_HIT,
                odometerKm = 1485.0,
                timestampMs = 5_000L,
                city = "Karur",
                speedTag = LapSpeedTag.HIGH
            ),
            ReserveLabEvent(
                id = "f3",
                vehicleName = "My Bike",
                type = ReserveLabEventType.FILL_UP,
                odometerKm = 1485.0,
                timestampMs = 6_000L,
                amountInr = 530.0,
                pricePerLiter = 106.0,
                liters = 5.0,
                city = "Trichy",
                petroleumName = "IndianOil (IOCL)"
            ),
            // End of Lap 3 + Open cycle fill with Shell V-Power (no completed lap yet)
            ReserveLabEvent(
                id = "r3",
                vehicleName = "My Bike",
                type = ReserveLabEventType.RESERVE_HIT,
                odometerKm = 1730.0,
                timestampMs = 7_000L,
                city = "Trichy",
                speedTag = LapSpeedTag.LOW
            ),
            ReserveLabEvent(
                id = "f4",
                vehicleName = "My Bike",
                type = ReserveLabEventType.FILL_UP,
                odometerKm = 1730.0,
                timestampMs = 8_000L,
                amountInr = 220.0,
                pricePerLiter = 110.0,
                liters = 2.0,
                city = "Karur",
                petroleumName = "Shell V-Power"
            )
        )

        val summary = ReserveLabStore.computeSummary("My Bike", events)

        // By Petroleum: IndianOil (IOCL) is #1 most cost-efficient (avg ₹2.23/km) even though XP95 has higher km/L (50.0 vs 48.0)
        assertEquals(3, summary.petroleumInsights.size)
        val iocl = summary.petroleumInsights[0]
        assertEquals("IndianOil (IOCL)", iocl.petroleumName)
        assertEquals(2, iocl.lapCount)
        assertEquals(2, iocl.fillCount)
        assertEquals(48.0, iocl.avgMileageKmPerL ?: 0.0, 0.01)
        assertEquals(49.0, iocl.maxMileageKmPerL ?: 0.0, 0.01)
        assertEquals(47.0, iocl.minMileageKmPerL ?: 0.0, 0.01)
        assertEquals(1070.0 / 480.0, iocl.avgCostPerKm ?: 0.0, 0.01)
        assertEquals((480.0 / 1070.0) * 100.0, iocl.kmPer100Inr ?: 0.0, 0.05)

        val xp95 = summary.petroleumInsights[1]
        assertEquals("IndianOil XP95", xp95.petroleumName)
        assertEquals(50.0, xp95.avgMileageKmPerL ?: 0.0, 0.01)
        assertEquals(2.32, xp95.avgCostPerKm ?: 0.0, 0.01)

        val shell = summary.petroleumInsights[2]
        assertEquals("Shell V-Power", shell.petroleumName)
        assertNull(shell.avgMileageKmPerL)
        assertNotNull(shell.avgPricePerLiter)

        // Petroleum x City: separates IndianOil (IOCL) in Trichy (₹2.16/km) vs Karur (₹2.30/km)
        assertEquals(4, summary.petroleumCityInsights.size)
        val bestCombo = summary.petroleumCityInsights[0]
        assertEquals("IndianOil (IOCL)", bestCombo.petroleumName)
        assertEquals("Trichy", bestCombo.city)
        assertEquals(530.0 / 245.0, bestCombo.avgCostPerKm ?: 0.0, 0.01)

        // Speed breakdown: High (50.0), Low (49.0), Normal (47.0)
        assertEquals(3, summary.speedBreakdown.size)
        assertEquals("High", summary.speedBreakdown[0].label)
        assertEquals("Low", summary.speedBreakdown[1].label)
        assertEquals("Normal", summary.speedBreakdown[2].label)
    }

    @Test
    fun toFuelFillEntryPreservesPetroleumName() {
        val fill = ReserveLabEvent(
            id = "f1",
            vehicleName = "My Bike",
            type = ReserveLabEventType.FILL_UP,
            odometerKm = 5000.0,
            amountInr = 500.0,
            pricePerLiter = 102.0,
            liters = 4.9,
            city = "Karur",
            petroleumName = "  Nayara   Energy (Essar)  "
        )
        val entry = ReserveLabStore.toFuelFillEntry(fill, listOf(fill))
        assertEquals("Nayara Energy (Essar)", entry.petroleumName)
    }
}
