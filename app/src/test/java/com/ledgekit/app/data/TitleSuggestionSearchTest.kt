package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TitleSuggestionSearchTest {

    private data class SampleSuggestion(
        val title: String,
        val categoryId: Long,
        val categoryName: String,
        val count: Int,
        val sampleNote: String = ""
    )

    private val catalog = listOf(
        SampleSuggestion("Ice Cream", 1L, "Ice Cream & Sweets", 18),
        SampleSuggestion("Ice cream - Online Order", 1L, "Ice Cream & Sweets", 9),
        SampleSuggestion("Icecream", 1L, "Ice Cream & Sweets", 6),
        SampleSuggestion("Transportation", 2L, "Transport", 15, sampleNote = "auto to ice cream shop"),
        SampleSuggestion("SunDirect Recharge", 3L, "Bills & Utilities", 9),
        SampleSuggestion("Sun Direct Recharge", 3L, "Bills & Utilities", 4),
        SampleSuggestion("Dinner - Karur", 4L, "Food & Dining", 48)
    )

    private fun search(q: String): List<String> = TitleSuggestionSearch.filterAndRank(
        query = q,
        suggestions = catalog,
        titleOf = { it.title },
        categoryNameOf = { it.categoryName },
        countOf = { it.count }
    ).map { it.title }

    @Test
    fun exactAndPartialQueries_keepExactMatchVisibleAndCaseInsensitive() {
        val partial = search("ice crea")
        assertTrue(partial.contains("Ice Cream"))
        assertTrue(partial.contains("Icecream"))
        assertTrue(partial.contains("Ice cream - Online Order"))

        val exactLower = search("ice cream")
        assertEquals("Ice Cream", exactLower.first())
        assertTrue(exactLower.contains("Icecream"))
        assertTrue(exactLower.contains("Ice cream - Online Order"))

        val exactUpper = search("ICE CREAM")
        assertEquals(exactLower, exactUpper)
    }

    @Test
    fun spaceInsensitiveMatching_matchesCompactAndSpacedVariants() {
        val compact = search("icecream")
        assertEquals("Icecream", compact.first())
        assertTrue(compact.contains("Ice Cream"))

        val sun = search("sun direct")
        assertEquals("SunDirect Recharge", sun.first())
        assertTrue(sun.contains("Sun Direct Recharge"))
    }

    @Test
    fun unrelatedNoteText_doesNotBleedIntoTitleSuggestions() {
        val results = search("ice cream")
        assertFalse(results.contains("Transportation"))
    }

    @Test
    fun emptyQuery_returnsTopFrequentTitles() {
        val results = search("   ")
        assertEquals(catalog.size, results.size)
        assertEquals("Ice Cream", results.first())
    }

    @Test
    fun findBestAutoCategoryId_handlesCaseAndSpacingVariants() {
        assertEquals(
            1L,
            TitleSuggestionSearch.findBestAutoCategoryId(
                query = "ICE CREAM",
                suggestions = catalog,
                titleOf = { it.title },
                categoryIdOf = { it.categoryId }
            )
        )
        assertEquals(
            3L,
            TitleSuggestionSearch.findBestAutoCategoryId(
                query = "sun direct recharge",
                suggestions = catalog,
                titleOf = { it.title },
                categoryIdOf = { it.categoryId }
            )
        )
        assertNull(
            TitleSuggestionSearch.findBestAutoCategoryId(
                query = "unknown merchant",
                suggestions = catalog,
                titleOf = { it.title },
                categoryIdOf = { it.categoryId }
            )
        )
    }
}
