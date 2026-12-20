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
}
