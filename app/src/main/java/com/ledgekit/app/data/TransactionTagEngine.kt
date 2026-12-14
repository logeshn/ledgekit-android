package com.ledgekit.app.data

import java.util.Locale

/**
 * Portable `#tag` engine stored directly inside `TransactionEntity.note`
 * (zero Room schema changes, 100% preserved across JSON/CSV/Cashew exports).
 */
object TransactionTagEngine {

    private val TAG_REGEX = Regex("""(?:^|\s)#([A-Za-z][A-Za-z0-9_-]{1,29})\b""")

    fun normalizeTag(raw: String): String {
        val cleaned = raw.trim().removePrefix("#").lowercase(Locale.US)
            .replace(Regex("""[^a-z0-9_-]"""), "")
            .take(30)
        return if (cleaned.length >= 2 && cleaned.first().isLetter()) cleaned else ""
    }

    fun extractTags(note: String): List<String> {
        if (note.isBlank()) return emptyList()
        return TAG_REGEX.findAll(note)
            .map { it.groupValues[1].lowercase(Locale.US) }
            .distinct()
            .toList()
    }

    fun allTags(transactions: List<TransactionEntity>): List<Pair<String, Int>> {
        val counts = mutableMapOf<String, Int>()
        for (tx in transactions) {
            for (tag in extractTags(tx.note)) {
                counts[tag] = (counts[tag] ?: 0) + 1
            }
        }
        return counts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key to it.value }
    }

    fun filterByTag(transactions: List<TransactionEntity>, tag: String): List<TransactionEntity> {
        val norm = normalizeTag(tag)
        if (norm.isEmpty()) return transactions
        return transactions.filter { norm in extractTags(it.note) }
    }

    fun appendTag(note: String, rawTag: String): String {
        val norm = normalizeTag(rawTag)
        if (norm.isEmpty()) return note
        if (norm in extractTags(note)) return note
        val base = note.trim()
        return if (base.isEmpty()) "#$norm" else "$base #$norm"
    }

    fun removeTag(note: String, rawTag: String): String {
        val norm = normalizeTag(rawTag)
        if (norm.isEmpty()) return note
        return note
            .replace(Regex("""(?i)(?:^|\s)#${Regex.escape(norm)}\b"""), " ")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
    }
}
