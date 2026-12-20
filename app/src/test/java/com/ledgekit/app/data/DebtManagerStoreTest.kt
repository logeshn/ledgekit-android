package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class DebtManagerStoreTest {

    @Test
    fun parsePeopleJsonHandlesValidAndMalformedInputSafely() {
        val valid = """[{"id":"p1","name":"Vimal","entries":[{"id":"e1","kind":"GAVE","amountPaise":100000,"dateMillis":1000}]}]"""
        val parsed = DebtManagerStore.parsePeopleJson(valid)
        assertEquals(1, parsed.size)
        assertEquals("Vimal", parsed.first().name)
        assertEquals(100000L, parsed.first().entries.first().amountPaise)
        assertEquals(0, DebtManagerStore.parsePeopleJson("not-json").size)
    }

    @Test
    fun mergePeopleUpsertsDuplicateEntryIdsInsteadOfDuplicating() {
        val existing = listOf(
            DebtPerson(
                id = "p1",
                name = "Vimal",
                entries = listOf(
                    DebtEntry(id = "dm8_1_close", kind = DebtEntryKind.SETTLE_RECEIVED, amountPaise = 50000L, note = "Old", dateMillis = 1000L)
                )
            )
        )
        val incoming = listOf(
            DebtPerson(
                id = "p1",
                name = "vimal",
                entries = listOf(
                    DebtEntry(id = "dm8_1_close", kind = DebtEntryKind.SETTLE_RECEIVED, amountPaise = 50000L, note = "Updated", dateMillis = 1000L)
                )
            )
        )
        val merged = DebtManagerStore.mergePeople(existing, incoming)
        assertEquals(1, merged.size)
        assertEquals(1, merged.first().entries.size)
        assertEquals("Updated", merged.first().entries.first().note)
    }

    @Test
    fun computePersonStatsMixedDirectionZeroSettlementsIsZeroPercent() {
        val person = DebtPerson(
            id = "p1",
            name = "Vimal",
            entries = listOf(
                DebtEntry(id = "e1", kind = DebtEntryKind.GAVE, amountPaise = 100000L, note = "", dateMillis = 1000L),
                DebtEntry(id = "e2", kind = DebtEntryKind.BORROWED, amountPaise = 500000L, note = "", dateMillis = 2000L)
            )
        )
        val stats = DebtManagerStore.computePersonStats(person)
        assertEquals(-400000L, stats.netPaise)
        assertEquals(400000L, stats.remainingPaise)
        assertEquals(0L, stats.settledPaise)
        assertEquals(0, stats.settledPercent)
    }
}
