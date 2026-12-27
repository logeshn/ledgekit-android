package com.ledgekit.app.data

data class PetroleumMileageInsight(
    val petroleumName: String,
    val city: String = "",
    val lapCount: Int,
    val fillCount: Int,
    val totalDistanceKm: Double,
    val totalLiters: Double,
    val totalSpendInr: Double,
    val avgMileageKmPerL: Double?,
    val maxMileageKmPerL: Double?,
    val minMileageKmPerL: Double?,
    val avgPricePerLiter: Double?,
    val avgCostPerKm: Double?,
    val kmPer100Inr: Double? = null
)

/**
 * Curated list of retail petroleum brands and fuel grades operating across India
 * (grounded in PPAC retail outlet data), plus case-insensitive type-ahead matching
 * for the Fuel Log petroleum selector.
 */
object IndianPetroleumCatalog {

    val DEFAULT_BRANDS: List<String> = listOf(
        "IndianOil (IOCL)",
        "IndianOil XP95",
        "IndianOil XP100",
        "Bharat Petroleum (BPCL)",
        "BPCL Speed",
        "BPCL Speed 97",
        "Hindustan Petroleum (HPCL)",
        "HP Power",
        "HP Power 99",
        "Nayara Energy (Essar)",
        "Jio-bp (Reliance)",
        "Shell India",
        "Shell V-Power",
        "MRPL (HiQ)",
        "ONGC",
        "CPCL",
        "HMEL",
        "NRL",
        "AGCL"
    )

    fun normalizeName(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ")

    fun mergedOptions(customNames: List<String>): List<String> {
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<String>()
        for (item in customNames) {
            val clean = normalizeName(item)
            if (clean.isNotBlank() && seen.add(clean.lowercase())) {
                result.add(clean)
            }
        }
        for (item in DEFAULT_BRANDS) {
            val clean = normalizeName(item)
            if (clean.isNotBlank() && seen.add(clean.lowercase())) {
                result.add(clean)
            }
        }
        return result
    }

    fun filterOptions(query: String, customNames: List<String>): List<String> {
        val all = mergedOptions(customNames)
        val q = normalizeName(query).lowercase()
        if (q.isBlank()) return all

        val compactQ = q.replace(" ", "").replace("-", "")
        val prefixMatches = mutableListOf<String>()
        val wordPrefixMatches = mutableListOf<String>()
        val containsMatches = mutableListOf<String>()

        for (option in all) {
            val lower = option.lowercase()
            val compact = lower.replace(" ", "").replace("-", "")
            when {
                lower.startsWith(q) || compact.startsWith(compactQ) -> prefixMatches.add(option)
                lower.split(" ", "-", "(", ")").any { it.startsWith(q) } -> wordPrefixMatches.add(option)
                lower.contains(q) || compact.contains(compactQ) -> containsMatches.add(option)
            }
        }
        return prefixMatches + wordPrefixMatches + containsMatches
    }

    fun hasExactMatch(query: String, customNames: List<String>): Boolean {
        val clean = normalizeName(query)
        if (clean.isBlank()) return true
        return mergedOptions(customNames).any { it.equals(clean, ignoreCase = true) }
    }
}
