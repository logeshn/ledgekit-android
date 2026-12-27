package com.ledgekit.app.data

import kotlin.math.abs

data class CategoryTitleItem(
    val title: String,
    val txCount: Int,
    val totalPaise: Long,
    val lastDateMillis: Long?,
    val associatedRuleIds: List<Long> = emptyList()
)

data class CategoryTitleHint(
    val isMerge: Boolean,
    val sourceTitles: List<String>,
    val suggestedTitle: String,
    val label: String
)

/**
 * Pure-JVM analytics helper that aggregates transaction titles and saved auto-title rules
 * per category, and detects duplicate or formatting cleanup hints.
 */
object CategoryTitleAnalytics {
    private val NON_ALNUM_REGEX = Regex("[^a-z0-9]")

    fun normalizeCompact(title: String): String =
        title.trim().lowercase().replace(NON_ALNUM_REGEX, "")

    fun buildTitlesForCategory(
        categoryId: Long,
        transactions: List<TransactionEntity>,
        associatedTitles: List<AssociatedTitleEntity>
    ): List<CategoryTitleItem> {
        val rulesByLower = associatedTitles
            .filter { it.categoryId == categoryId && it.title.isNotBlank() }
            .groupBy { it.title.trim().lowercase() }

        val txGroups = transactions
            .filter { it.categoryId == categoryId && it.title.isNotBlank() }
            .groupBy { it.title.trim() }

        val items = mutableListOf<CategoryTitleItem>()
        val seenLower = mutableSetOf<String>()

        txGroups.forEach { (cleanTitle, txs) ->
            val lower = cleanTitle.lowercase()
            seenLower += lower
            val matchedRules = rulesByLower[lower].orEmpty().map { it.id }
            items += CategoryTitleItem(
                title = cleanTitle,
                txCount = txs.size,
                totalPaise = txs.sumOf { abs(it.amountPaise) },
                lastDateMillis = txs.maxOfOrNull { it.dateMillis },
                associatedRuleIds = matchedRules
            )
        }

        // Include saved auto-title rules that don't have any transactions yet
        rulesByLower.forEach { (lower, rules) ->
            if (lower !in seenLower) {
                val displayTitle = rules.first().title.trim()
                items += CategoryTitleItem(
                    title = displayTitle,
                    txCount = 0,
                    totalPaise = 0L,
                    lastDateMillis = null,
                    associatedRuleIds = rules.map { it.id }
                )
            }
        }

        return items.sortedWith(
            compareByDescending<CategoryTitleItem> { it.txCount }
                .thenByDescending { it.totalPaise }
                .thenBy { it.title.lowercase() }
        )
    }

    fun countDistinctTitlesByCategory(
        transactions: List<TransactionEntity>,
        associatedTitles: List<AssociatedTitleEntity>
    ): Map<Long, Int> {
        val byCat = mutableMapOf<Long, MutableSet<String>>()
        transactions.forEach { tx ->
            val clean = tx.title.trim()
            if (clean.isNotEmpty()) {
                byCat.getOrPut(tx.categoryId) { mutableSetOf() }.add(clean)
            }
        }
        associatedTitles.forEach { rule ->
            val clean = rule.title.trim()
            if (clean.isNotEmpty()) {
                val existing = byCat.getOrPut(rule.categoryId) { mutableSetOf() }
                if (existing.none { it.equals(clean, ignoreCase = true) }) {
                    existing.add(clean)
                }
            }
        }
        return byCat.mapValues { it.value.size }
    }

    fun detectCleanupHints(items: List<CategoryTitleItem>): List<CategoryTitleHint> {
        val hints = mutableListOf<CategoryTitleHint>()

        // 1. Detect near-duplicate titles that differ only by spacing/case/punctuation
        val byCompact = items
            .filter { normalizeCompact(it.title).length >= 3 }
            .groupBy { normalizeCompact(it.title) }

        byCompact.values.forEach { group ->
            if (group.size >= 2) {
                val sorted = group.sortedByDescending { it.txCount }
                val primary = sorted.first()
                val second = sorted[1]
                hints += CategoryTitleHint(
                    isMerge = true,
                    sourceTitles = sorted.map { it.title },
                    suggestedTitle = primary.title,
                    label = "\"${primary.title}\" & \"${second.title}\" look like duplicates"
                )
            }
        }

        // 2. Detect lowercase-starting titles if no merge hint is ahead of it
        if (hints.isEmpty()) {
            val lowerItem = items.firstOrNull { item ->
                val ch = item.title.firstOrNull()
                ch != null && ch.isLowerCase() && item.txCount > 0
            }
            if (lowerItem != null) {
                val suggested = lowerItem.title.replaceFirstChar { it.uppercaseChar() }
                hints += CategoryTitleHint(
                    isMerge = false,
                    sourceTitles = listOf(lowerItem.title),
                    suggestedTitle = suggested,
                    label = "\"${lowerItem.title}\" starts with lowercase (${lowerItem.txCount} txns)"
                )
            }
        }

        return hints
    }
}
