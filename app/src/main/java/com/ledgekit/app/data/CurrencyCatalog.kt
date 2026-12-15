package com.ledgekit.app.data

data class CurrencySubtotal(
    val isoCode: String,
    val symbol: String,
    val totalBalance: Double,
    val walletCount: Int
)

/**
 * Normalizes wallet currency symbols/codes to ISO 4217 codes and computes
 * per-currency subtotals so multi-currency wallets are never silently summed
 * into a single misleading figure without FX conversion.
 */
object CurrencyCatalog {

    fun resolveIsoCode(symbolOrCode: String): String {
        val raw = symbolOrCode.trim()
        return when (raw.uppercase()) {
            "₹", "RS", "RS.", "INR" -> "INR"
            "$", "US$", "USD" -> "USD"
            "€", "EUR" -> "EUR"
            "£", "GBP" -> "GBP"
            "AED", "د.إ", "DHS" -> "AED"
            "S$", "SGD" -> "SGD"
            "A$", "AUD" -> "AUD"
            "C$", "CAD" -> "CAD"
            "¥", "JPY" -> "JPY"
            "RM", "MYR" -> "MYR"
            else -> raw.uppercase().ifBlank { "INR" }
        }
    }

    fun computeSubtotals(
        wallets: List<WalletEntity>,
        balanceByWalletId: Map<Long, Double>
    ): List<CurrencySubtotal> {
        if (wallets.isEmpty()) return emptyList()
        val grouped = LinkedHashMap<String, MutableList<WalletEntity>>()
        for (w in wallets) {
            val iso = resolveIsoCode(w.currencySymbol)
            grouped.getOrPut(iso) { mutableListOf() }.add(w)
        }
        return grouped.map { (iso, list) ->
            val symbol = list.first().currencySymbol.ifBlank { iso }
            val sum = list.sumOf { w -> balanceByWalletId[w.id] ?: Money.fromPaise(w.effectiveInitialBalancePaise) }
            CurrencySubtotal(
                isoCode = iso,
                symbol = symbol,
                totalBalance = sum,
                walletCount = list.size
            )
        }
    }
}
