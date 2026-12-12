package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class WeightTrackerStoreTest {

    @Test
    fun computeAnalyticsSeparatesMultiplePersonsCleanly() {
        val entries = listOf(
            WeightEntry(id = "1", personName = "Me", dateMillis = 1000L, weightKg = 76.0),
            WeightEntry(id = "2", personName = "Me", dateMillis = 2000L, weightKg = 74.5),
            WeightEntry(id = "3", personName = "Me", dateMillis = 3000L, weightKg = 73.0),
            WeightEntry(id = "4", personName = "Spouse", dateMillis = 1500L, weightKg = 58.0),
            WeightEntry(id = "5", personName = "Spouse", dateMillis = 2500L, weightKg = 57.2)
        )
        val me = WeightTrackerStore.computeAnalytics("Me", entries)
        assertEquals(3, me.entryCount)
        assertEquals(76.0, me.startWeightKg!!, 0.01)
        assertEquals(73.0, me.currentWeightKg!!, 0.01)
        assertEquals(-3.0, me.totalChangeKg!!, 0.01)
        assertEquals(74.5, me.averageWeightKg!!, 0.01)

        val spouse = WeightTrackerStore.computeAnalytics("Spouse", entries)
        assertEquals(2, spouse.entryCount)
        assertEquals(-0.8, spouse.totalChangeKg!!, 0.01)
    }

    @Test
    fun snapshotSerializationRoundTripsCleanly() {
        val snap = WeightTrackerSnapshot(
            persons = listOf("Me", "Mom"),
            entries = listOf(
                WeightEntry(id = "w1", personName = "Me", dateMillis = 1000L, weightKg = 72.5),
                WeightEntry(id = "w2", personName = "Mom", dateMillis = 2000L, weightKg = 60.0)
            )
        )
        val json = WeightTrackerStore.serializeSnapshotJson(snap)
        val parsed = WeightTrackerStore.parseSnapshotJson(json)
        assertNotNull(parsed)
        assertEquals(2, parsed!!.persons.size)
        assertEquals(2, parsed.entries.size)
        assertEquals("Mom", parsed.entries.first().personName)
    }
}
