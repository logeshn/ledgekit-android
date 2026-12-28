package com.ledgekit.app.data

import java.util.Locale
import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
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
        assertEquals(0, stats.progressPct)
    }

    @Test
    fun dmV8PersonIdIsDeterministicAndIdempotentAcrossReimport() {
        val byContactA = DebtManagerStore.dmV8PersonId(name = "Vimal", contactUuid = "contact-123")
        val byContactB = DebtManagerStore.dmV8PersonId(name = "  vimal kumar ", contactUuid = " contact-123 ")
        assertTrue(byContactA.startsWith("dm8_person_"))
        assertEquals(byContactA, byContactB)

        val byNameA = DebtManagerStore.dmV8PersonId(name = "Vimal")
        val byNameB = DebtManagerStore.dmV8PersonId(name = "  vimal  ")
        assertTrue(byNameA.startsWith("dm8_person_"))
        assertEquals(byNameA, byNameB)
        assertNotEquals(byNameA, DebtManagerStore.dmV8PersonId(name = "Arun"))
        assertNotEquals(byContactA, DebtManagerStore.dmV8PersonId(name = "Vimal", contactUuid = "contact-456"))

        val entry = DebtEntry(
            id = "dm8_d1_pay_0_1000_50000",
            kind = DebtEntryKind.SETTLE_RECEIVED,
            amountPaise = 50000L,
            note = "Settlement",
            dateMillis = 1000L
        )
        val firstImport = listOf(DebtPerson(id = byContactA, name = "Vimal", entries = listOf(entry)))
        val secondImport = listOf(DebtPerson(id = byContactB, name = "Vimal", entries = listOf(entry)))
        val merged = DebtManagerStore.mergePeople(firstImport, secondImport)
        assertEquals(1, merged.size)
        assertEquals(byContactA, merged.first().id)
        assertEquals(1, merged.first().entries.size)
    }

    @Test
    fun mergePeopleUsesTrimmedLocaleRootNormalization() {
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            val existing = listOf(
                DebtPerson(
                    id = DebtManagerStore.dmV8PersonId("  ISMAIL  "),
                    name = "  ISMAIL  ",
                    entries = listOf(
                        DebtEntry(id = "dm8_1", kind = DebtEntryKind.GAVE, amountPaise = 20000L, note = "Old", dateMillis = 1000L)
                    )
                )
            )
            val incoming = listOf(
                DebtPerson(
                    id = DebtManagerStore.dmV8PersonId("ismail"),
                    name = "ismail",
                    entries = listOf(
                        DebtEntry(id = "dm8_1", kind = DebtEntryKind.GAVE, amountPaise = 20000L, note = "Updated", dateMillis = 1000L)
                    )
                )
            )
            assertEquals(existing.first().id, incoming.first().id)
            val merged = DebtManagerStore.mergePeople(existing, incoming)
            assertEquals(1, merged.size)
            assertEquals(1, merged.first().entries.size)
            assertEquals("Updated", merged.first().entries.first().note)
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    @Test
    fun parseDmV8DebtorIsGaveHandlesKnownAndUnexpectedValues() {
        assertTrue(DebtManagerStore.parseDmV8DebtorIsGave("0", "d1"))
        assertTrue(DebtManagerStore.parseDmV8DebtorIsGave(" 0 ", "d1"))
        assertFalse(DebtManagerStore.parseDmV8DebtorIsGave("1", "d2"))
        assertFalse(DebtManagerStore.parseDmV8DebtorIsGave(" 1 ", "d2"))
        assertFalse(DebtManagerStore.parseDmV8DebtorIsGave(null, "d3"))
        assertFalse(DebtManagerStore.parseDmV8DebtorIsGave("", "d4"))
        assertFalse(DebtManagerStore.parseDmV8DebtorIsGave("2", "d5"))
    }

    @Test
    fun parseImportPayloadRefusesMalformedJsonAndInvalidReplacePayload() {
        assertThrows(JSONException::class.java) {
            DebtManagerStore.parseImportPayload("""[{"name":"Vimal",""", replaceExisting = true)
        }
        assertThrows(JSONException::class.java) {
            DebtManagerStore.parseImportPayload("not-json", replaceExisting = true)
        }
        assertThrows(IllegalArgumentException::class.java) {
            DebtManagerStore.parseImportPayload("   ", replaceExisting = true)
        }
        assertThrows(IllegalArgumentException::class.java) {
            DebtManagerStore.parseImportPayload("""{"other":[]}""", replaceExisting = true)
        }
        assertThrows(IllegalArgumentException::class.java) {
            DebtManagerStore.parseImportPayload("""[{"id":"p1","name":""}]""", replaceExisting = true)
        }

        val valid = DebtManagerStore.parseImportPayload(
            """[{"id":"p1","name":"Vimal","entries":[{"id":"e1","kind":"GAVE","amountPaise":1000,"dateMillis":1000}]}]""",
            replaceExisting = true
        )
        assertEquals(1, valid.size)
        assertEquals("Vimal", valid.first().name)
    }
}
