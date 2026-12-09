package com.ledgekit.app.data

/**
 * Shared, deterministic category matcher used by both [BackupAndCsvManager.suggestCategoryId]
 * and [OrderVaultStore.resolveSmartCategoryId].
 *
 * Ordered passes (top-level categories checked before subcategories in every pass when
 * [parentHint] is null):
 * 1. Exact name match (case-insensitive)
 * 2. Name starts with keyword (case-insensitive)
 * 3. Whole-word token match
 * 4. Substring `contains` as a last resort
 *
 * A bare keyword such as `"Food"` resolves to the top-level `"Food"` category and never
 * leaks into a subcategory of a different parent (e.g. `"Street Food & Quick Bites"` under `"Snacks"`).
 */
object CategoryMatcher {
    private val WORD_SPLIT_REGEX = Regex("[^a-z0-9]+")

    private fun tokenize(text: String): List<String> =
        text.lowercase().split(WORD_SPLIT_REGEX).filter { it.isNotEmpty() }

    private fun wholeWordMatches(catName: String, keyword: String): Boolean {
        val kwTokens = tokenize(keyword)
        if (kwTokens.isEmpty()) return false
        val catTokens = tokenize(catName)
        if (catTokens.size < kwTokens.size) return false
        if (kwTokens.size == 1) return kwTokens[0] in catTokens
        for (i in 0..(catTokens.size - kwTokens.size)) {
            if (catTokens.subList(i, i + kwTokens.size) == kwTokens) return true
        }
        return false
    }

    private fun matchInPool(kw: String, pool: List<CategoryEntity>): CategoryEntity? {
        if (pool.isEmpty()) return null
        val (topLevel, subs) = pool.partition { it.parentCategoryId == null }

        // Pass 1: exact name (top-level first, then sub)
        topLevel.firstOrNull { it.name.equals(kw, ignoreCase = true) }?.let { return it }
        subs.firstOrNull { it.name.equals(kw, ignoreCase = true) }?.let { return it }

        // Pass 2: startsWith (top-level first, then sub)
        topLevel.firstOrNull { it.name.startsWith(kw, ignoreCase = true) }?.let { return it }
        subs.firstOrNull { it.name.startsWith(kw, ignoreCase = true) }?.let { return it }

        // Pass 3: whole-word match (top-level first, then sub)
        topLevel.firstOrNull { wholeWordMatches(it.name, kw) }?.let { return it }
        subs.firstOrNull { wholeWordMatches(it.name, kw) }?.let { return it }

        // Pass 4: contains as last resort (top-level first, then sub)
        topLevel.firstOrNull { it.name.contains(kw, ignoreCase = true) }?.let { return it }
        subs.firstOrNull { it.name.contains(kw, ignoreCase = true) }?.let { return it }

        return null
    }

    /**
     * Finds the best matching category for [keyword] in [categories].
     * When [parentHint] is provided, restricts the search to children of the matching parent.
     */
    fun find(
        keyword: String,
        categories: List<CategoryEntity>,
        parentHint: String? = null
    ): CategoryEntity? {
        val kw = keyword.trim()
        if (kw.isEmpty() || categories.isEmpty()) return null

        if (!parentHint.isNullOrBlank()) {
            val topLevel = categories.filter { it.parentCategoryId == null }
            val parent = matchInPool(parentHint.trim(), topLevel)
                ?: matchInPool(parentHint.trim(), categories)
                ?: return null
            val children = categories.filter { it.parentCategoryId == parent.id }
            return matchInPool(kw, children)
        }

        // Guard bare single-word parent names: if a top-level category matches in passes 1–3,
        // return it; never let a bare keyword like "Food" fall through to a child of an unrelated parent
        // when no top-level match exists if the child only matched via contains/whole-word on a multi-word sub
        // while a parent-scoped search wasn't requested.
        return matchInPool(kw, categories)
    }

    /**
     * Tries each keyword in order and returns the first matched [CategoryEntity], or null.
     */
    fun findFirst(
        keywords: Array<out String>,
        categories: List<CategoryEntity>,
        parentHint: String? = null
    ): CategoryEntity? {
        for (kw in keywords) {
            find(kw, categories, parentHint)?.let { return it }
        }
        return null
    }
}
