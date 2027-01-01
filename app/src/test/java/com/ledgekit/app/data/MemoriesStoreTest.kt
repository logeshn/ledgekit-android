package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MemoriesStoreTest {

    @Test
    fun serializeAndParseRoundTripPreservesAllFields() {
        val original = listOf(
            MemoryEntry(
                id = "m1",
                category = MemoryCategory.MOVIE,
                title = "Coolie",
                dateIso = "2027-01-01",
                subtitle = "Theatre · Karur",
                rating = 4,
                repeatYearly = false,
                costInr = 420,
                notes = "New Year night show",
                createdAtMs = 1700000000000L
            ),
            MemoryEntry(
                id = "m2",
                category = MemoryCategory.BIRTHDAY,
                title = "Karthik's Birthday",
                dateIso = "1998-01-08",
                subtitle = "College friend",
                rating = 0,
                repeatYearly = true,
                costInr = null,
                notes = "Likes filter coffee",
                createdAtMs = 1700000001000L
            )
        )

        val json = MemoriesStore.serializeMemories(original)
        val parsed = MemoriesStore.parseMemories(json)

        assertEquals(2, parsed.size)
        assertEquals(original[0], parsed[0])
        assertEquals(original[1], parsed[1])
    }

    @Test
    fun parseMalformedJsonReturnsEmptyListSafely() {
        assertTrue(MemoriesStore.parseMemories("not-json").isEmpty())
        assertTrue(MemoriesStore.parseMemories("").isEmpty())
        assertTrue(MemoriesStore.parseMemories(null).isEmpty())
    }

    @Test
    fun daysUntilNextOccurrenceHandlesTodayUpcomingWrappedAndLeapYear() {
        val today = LocalDate.of(2027, 1, 2)

        assertEquals(0, MemoriesStore.daysUntilNextOccurrence("2000-01-02", today))
        assertEquals(6, MemoriesStore.daysUntilNextOccurrence("1998-01-08", today))
        // Jan 1 already passed on Jan 2, 2027 -> next is Jan 1, 2028 (364 days away)
        assertEquals(364, MemoriesStore.daysUntilNextOccurrence("1999-01-01", today))
        // Leap-year birthday Feb 29 maps to Feb 28 in non-leap year 2027 (57 days from Jan 2)
        assertEquals(57, MemoriesStore.daysUntilNextOccurrence("2000-02-29", today))
    }

    @Test
    fun upcomingBirthdaysFiltersAndSortsAscending() {
        val today = LocalDate.of(2027, 1, 2)
        val entries = listOf(
            MemoryEntry(id = "1", category = MemoryCategory.BIRTHDAY, title = "Arun", dateIso = "1997-01-19", repeatYearly = true),
            MemoryEntry(id = "2", category = MemoryCategory.BIRTHDAY, title = "Karthik", dateIso = "1998-01-08", repeatYearly = true),
            MemoryEntry(id = "3", category = MemoryCategory.BIRTHDAY, title = "Far Away", dateIso = "1995-08-15", repeatYearly = true),
            MemoryEntry(id = "4", category = MemoryCategory.MOVIE, title = "Coolie", dateIso = "2027-01-05")
        )

        val upcoming = MemoriesStore.upcomingBirthdays(entries, today = today, withinDays = 60)
        assertEquals(2, upcoming.size)
        assertEquals("Karthik", upcoming[0].entry.title)
        assertEquals(6, upcoming[0].daysUntil)
        assertEquals("Arun", upcoming[1].entry.title)
        assertEquals(17, upcoming[1].daysUntil)
    }

    @Test
    fun entriesForDateAndMonthIncludeYearlyBirthdaysAcrossYears() {
        val entries = listOf(
            MemoryEntry(id = "b1", category = MemoryCategory.BIRTHDAY, title = "Karthik", dateIso = "1998-01-08", repeatYearly = true),
            MemoryEntry(id = "mv1", category = MemoryCategory.MOVIE, title = "Coolie", dateIso = "2027-01-01"),
            MemoryEntry(id = "pl1", category = MemoryCategory.PLACE, title = "Kolli Hills", dateIso = "2026-12-20")
        )

        val onJan8 = MemoriesStore.entriesForDate(entries, LocalDate.of(2027, 1, 8))
        assertEquals(1, onJan8.size)
        assertEquals("Karthik", onJan8[0].title)

        val jan2027 = MemoriesStore.entriesForMonth(entries, 2027, 1)
        assertEquals(setOf(1, 8), jan2027.keys)
    }

    @Test
    fun filterMemoriesMatchesCategoryAndSearchQuery() {
        val entries = listOf(
            MemoryEntry(id = "1", category = MemoryCategory.MOVIE, title = "Coolie", dateIso = "2027-01-01", subtitle = "Theatre · Karur"),
            MemoryEntry(id = "2", category = MemoryCategory.PLACE, title = "Kolli Hills", dateIso = "2026-12-20", notes = "Hairpin drive")
        )

        assertEquals(1, MemoriesStore.filterMemories(entries, MemoryCategory.MOVIE, "").size)
        assertEquals(1, MemoriesStore.filterMemories(entries, null, "hairpin").size)
        assertEquals(1, MemoriesStore.filterMemories(entries, MemoryCategory.MOVIE, "karur").size)
        assertEquals(0, MemoriesStore.filterMemories(entries, MemoryCategory.BIRTHDAY, "coolie").size)
    }
}
