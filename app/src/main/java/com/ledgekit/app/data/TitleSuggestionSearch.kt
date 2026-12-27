package com.ledgekit.app.data

import java.util.Locale

/**
 * Pure-JVM title suggestion matcher for Add Transaction.
 *
 * Fixes:
 * - Case-insensitive and space/punctuation-insensitive matching ("ice cream" <-> "Icecream").
 * - Keeps exact matches visible and ranked #1 (instead of disappearing when the last letter is typed).
 * - Matches only against suggestion titles and category names (never unrelated historical notes).
 */
internal object TitleSuggestionSearch {

    private val NON_ALNUM = Regex("[^a-z0-9]+")

    private const val SCORE_EXACT_SPACED = 5
    private const val SCORE_EXACT_COMPACT = 4
    private const val SCORE_PREFIX = 3
    private const val SCORE_CONTAINS_OR_TOKENS = 2
    private const val SCORE_CATEGORY = 1

    fun normalizeSpaced(raw: String): String =
        raw.lowercase(Locale.ROOT).replace(NON_ALNUM, " ").trim()

    fun normalizeCompact(raw: String): String =
        raw.lowercase(Locale.ROOT).replace(NON_ALNUM, "")

    fun <T> filterAndRank(
        query: String,
        suggestions: List<T>,
        titleOf: (T) -> String,
        categoryNameOf: (T) -> String,
        countOf: (T) -> Int,
        limit: Int = 8
    ): List<T> {
        val normQ = normalizeSpaced(query)
        val compactQ = normalizeCompact(query)
        if (normQ.isEmpty() || compactQ.isEmpty()) {
            return suggestions.take(limit)
        }
        val queryTokens = normQ.split(" ").filter { it.isNotEmpty() }

        return suggestions
            .mapNotNull { item ->
                val score = scoreMatch(
                    normQ = normQ,
                    compactQ = compactQ,
                    queryTokens = queryTokens,
                    title = titleOf(item),
                    categoryName = categoryNameOf(item)
                )
                if (score > 0) item to score else null
            }
            .sortedWith(
                compareByDescending<Pair<T, Int>> { it.second }
                    .thenByDescending { countOf(it.first) }
                    .thenBy { titleOf(it.first).length }
            )
            .take(limit)
            .map { it.first }
    }

    fun <T> findBestAutoCategoryId(
        query: String,
        suggestions: List<T>,
        titleOf: (T) -> String,
        categoryIdOf: (T) -> Long
    ): Long? {
        val normQ = normalizeSpaced(query)
        val compactQ = normalizeCompact(query)
        if (normQ.isEmpty() || compactQ.isEmpty()) return null

        val exactSpaced = suggestions.firstOrNull { normalizeSpaced(titleOf(it)) == normQ }
        if (exactSpaced != null) return categoryIdOf(exactSpaced)

        val exactCompact = suggestions.firstOrNull { normalizeCompact(titleOf(it)) == compactQ }
        return exactCompact?.let(categoryIdOf)
    }

    private fun scoreMatch(
        normQ: String,
        compactQ: String,
        queryTokens: List<String>,
        title: String,
        categoryName: String
    ): Int {
        val normTitle = normalizeSpaced(title)
        val compactTitle = normalizeCompact(title)
        val normCat = normalizeSpaced(categoryName)
        val compactCat = normalizeCompact(categoryName)

        return when {
            normTitle == normQ -> SCORE_EXACT_SPACED
            compactTitle == compactQ -> SCORE_EXACT_COMPACT
            normTitle.startsWith(normQ) || compactTitle.startsWith(compactQ) -> SCORE_PREFIX
            normTitle.contains(normQ) || compactTitle.contains(compactQ) -> SCORE_CONTAINS_OR_TOKENS
            queryTokens.size > 1 && queryTokens.all { tok -> normTitle.contains(tok) } -> SCORE_CONTAINS_OR_TOKENS
            normCat.contains(normQ) || compactCat.contains(compactQ) -> SCORE_CATEGORY
            else -> 0
        }
    }
}
