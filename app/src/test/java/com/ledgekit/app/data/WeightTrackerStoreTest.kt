package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class WeightTrackerStoreTest {

    @Test
    fun computeAnalyticsSeparatesMultiplePersonsAndCalculatesBmi() {
        val entries = listOf(
            WeightEntry(id = "1", personName = "Me", dateMillis = 1000L, weightKg = 76.0),
            WeightEntry(id = "2", personName = "Me", dateMillis = 2000L, weightKg = 74.5),
            WeightEntry(id = "3", personName = "Me", dateMillis = 3000L, weightKg = 73.0),
            WeightEntry(id = "4", personName = "Spouse", dateMillis = 1500L, weightKg = 58.0),
            WeightEntry(id = "5", personName = "Spouse", dateMillis = 2500L, weightKg = 57.2)
        )
        val me = WeightTrackerStore.computeAnalytics("Me", entries, heightCm = 175.0)
        assertEquals(3, me.entryCount)
        assertEquals(73.0, me.currentWeightKg!!, 0.01)
        assertEquals(-3.0, me.totalChangeKg!!, 0.01)
        assertNotNull(me.bmiResult)
        assertEquals(23.84, me.bmiResult!!.bmi, 0.05)
        assertEquals("Normal", me.bmiResult!!.category)

        val spouse = WeightTrackerStore.computeAnalytics("Spouse", entries, heightCm = 160.0)
        assertEquals(2, spouse.entryCount)
        assertEquals("Normal", spouse.bmiResult!!.category)
    }

    @Test
    fun feetInchesConversionAndSnapshotRoundTripWorkCleanly() {
        val cm = WeightTrackerStore.feetInchesToCm(5, 8.0)
        assertEquals(172.72, cm, 0.1)

        val snap = WeightTrackerSnapshot(
            persons = listOf("Me", "Mom"),
            profiles = listOf(
                WeightPersonProfile(name = "Me", heightCm = 175.0, goalWeightKg = 70.0, age = 28, gender = "Male"),
                WeightPersonProfile(name = "Mom", heightCm = 158.0)
            ),
            entries = listOf(
                WeightEntry(id = "w1", personName = "Me", dateMillis = 1000L, weightKg = 72.5),
                WeightEntry(id = "w2", personName = "Mom", dateMillis = 2000L, weightKg = 60.0)
            )
        )
        val json = WeightTrackerStore.serializeSnapshotJson(snap)
        val parsed = WeightTrackerStore.parseSnapshotJson(json)
        assertNotNull(parsed)
        assertEquals(2, parsed!!.profiles.size)
        assertEquals(175.0, parsed.profiles.first().heightCm, 0.01)
        assertEquals(70.0, parsed.profiles.first().goalWeightKg, 0.01)
    }

    @Test
    fun waistConversionWhtrAndJsonRoundTripWorkCleanly() {
        val cm = WeightTrackerStore.inchesToCm(34.0)
        assertEquals(86.36, cm, 0.01)
        assertEquals(34.0, WeightTrackerStore.cmToInches(cm), 0.01)

        val whtr = WeightTrackerStore.computeWaistToHeightRatio(86.36, 175.0)
        assertNotNull(whtr)
        assertEquals(0.493, whtr!!, 0.005)

        val snap = WeightTrackerSnapshot(
            persons = listOf("Me"),
            profiles = listOf(WeightPersonProfile(name = "Me", heightCm = 175.0)),
            entries = listOf(
                WeightEntry(id = "w1", personName = "Me", dateMillis = 1000L, weightKg = 86.0, waistCm = 91.44),
                WeightEntry(id = "w2", personName = "Me", dateMillis = 2000L, weightKg = 84.5, waistCm = null)
            )
        )
        val json = WeightTrackerStore.serializeSnapshotJson(snap)
        val parsed = WeightTrackerStore.parseSnapshotJson(json)
        assertNotNull(parsed)
        assertEquals(2, parsed!!.entries.size)
        val withWaist = parsed.entries.first { it.id == "w1" }
        val withoutWaist = parsed.entries.first { it.id == "w2" }
        assertEquals(91.44, withWaist.waistCm!!, 0.01)
        assertEquals(null, withoutWaist.waistCm)
    }
}
