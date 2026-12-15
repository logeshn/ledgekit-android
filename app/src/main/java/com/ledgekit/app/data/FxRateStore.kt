package com.ledgekit.app.data

import android.content.Context
import kotlin.math.roundToLong

data class FxCurrency(
    val code: String,
    val symbol: String,
    val name: String,
    val defaultRateToInr: Double
)

/**
 * Offline Multi-Currency FX table & Display Currency store.
 * Keeps a built-in default exchange-rate table (anchored to INR) with optional
 * user-editable overrides in SharedPreferences and exact integer minor-unit conversion.
 */
object FxRateStore {
    private const val PREFS_NAME = "ledgekit_fx_rates"
    private const val KEY_DISPLAY_CURRENCY = "display_currency_code"
    private const val KEY_RATE_PREFIX = "fx_rate_inr_"
    private const val KEY_RATE_DOUBLE_PREFIX = "fx_rate_inr_d_"

    val SUPPORTED_CURRENCIES: List<FxCurrency> = listOf(
        FxCurrency("INR", "₹", "Indian Rupee", 1.0),
        FxCurrency("USD", "$", "US Dollar", 84.5),
        FxCurrency("EUR", "€", "Euro", 91.0),
        FxCurrency("GBP", "£", "British Pound", 107.0),
        FxCurrency("AED", "د.إ", "UAE Dirham", 23.0),
        FxCurrency("SGD", "S$", "Singapore Dollar", 63.0),
        FxCurrency("AUD", "A$", "Australian Dollar", 55.0),
        FxCurrency("CAD", "C$", "Canadian Dollar", 60.5),
        FxCurrency("JPY", "¥", "Japanese Yen", 0.56),
        FxCurrency("MYR", "RM", "Malaysian Ringgit", 19.0),
        FxCurrency("THB", "฿", "Thai Baht", 2.45),
        FxCurrency("SAR", "﷼", "Saudi Riyal", 22.5),
        FxCurrency("CHF", "CHF", "Swiss Franc", 95.5)
    )

    val DEFAULT_RATES_TO_INR: Map<String, Double> =
        SUPPORTED_CURRENCIES.associate { it.code to it.defaultRateToInr }

    fun symbolForCode(code: String): String =
        SUPPORTED_CURRENCIES.firstOrNull { it.code.equals(code.trim(), ignoreCase = true) }?.symbol
            ?: code.ifBlank { "₹" }

    fun resolveCodeFromSymbol(symbolOrCode: String): String {
        val raw = symbolOrCode.trim()
        if (raw.isEmpty()) return "INR"
        val upper = raw.uppercase()
        SUPPORTED_CURRENCIES.firstOrNull { it.code == upper }?.let { return it.code }
        SUPPORTED_CURRENCIES.firstOrNull { it.symbol.equals(raw, ignoreCase = true) }?.let { return it.code }
        return when (raw) {
            "Rs", "Rs.", "INR", "₹" -> "INR"
            "US$", "$" -> "USD"
            "€" -> "EUR"
            "£" -> "GBP"
            else -> "INR"
        }
    }

    /**
     * Converts integer minor units (paise/cents) from [fromCode] to [toCode] via INR pivot.
     * Identical source/target codes return [amountPaise] unchanged with zero rounding drift.
     */
    fun convertPaise(
        amountPaise: Long,
        fromCode: String,
        toCode: String,
        ratesToInr: Map<String, Double> = DEFAULT_RATES_TO_INR
    ): Long {
        val src = fromCode.trim().uppercase()
        val dst = toCode.trim().uppercase()
        if (src == dst || amountPaise == 0L) return amountPaise
        val fromRate = ratesToInr[src] ?: DEFAULT_RATES_TO_INR[src] ?: 1.0
        val toRate = (ratesToInr[dst] ?: DEFAULT_RATES_TO_INR[dst] ?: 1.0).coerceAtLeast(0.0001)
        return (amountPaise.toDouble() * fromRate / toRate).roundToLong()
    }

    fun getDisplayCurrencyCode(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_DISPLAY_CURRENCY, "INR")
            ?.takeIf { it.isNotBlank() }
            ?: "INR"

    fun setDisplayCurrencyCode(context: Context, code: String) {
        val clean = code.trim().uppercase().ifBlank { "INR" }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DISPLAY_CURRENCY, clean)
            .apply()
    }

    fun getDisplayCurrencySymbol(context: Context): String =
        symbolForCode(getDisplayCurrencyCode(context))

    fun getEffectiveRatesToInr(context: Context): Map<String, Double> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val out = DEFAULT_RATES_TO_INR.toMutableMap()
        for (c in SUPPORTED_CURRENCIES) {
            if (c.code == "INR") continue
            val savedDouble = prefs.getString(KEY_RATE_DOUBLE_PREFIX + c.code, null)?.toDoubleOrNull()
            if (savedDouble != null && savedDouble > 0.0 && savedDouble.isFinite()) {
                out[c.code] = savedDouble
            } else {
                val savedLegacy = prefs.getFloat(KEY_RATE_PREFIX + c.code, -1f)
                if (savedLegacy > 0f) {
                    out[c.code] = savedLegacy.toDouble()
                }
            }
        }
        return out
    }

    fun setCustomRateToInr(context: Context, code: String, rateToInr: Double) {
        val clean = code.trim().uppercase()
        if (clean == "INR" || rateToInr <= 0.0 || !rateToInr.isFinite()) return
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_RATE_DOUBLE_PREFIX + clean, rateToInr.toString())
            .remove(KEY_RATE_PREFIX + clean)
            .apply()
    }

    fun resetCustomRates(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        for (c in SUPPORTED_CURRENCIES) {
            editor.remove(KEY_RATE_DOUBLE_PREFIX + c.code)
            editor.remove(KEY_RATE_PREFIX + c.code)
        }
        editor.apply()
    }
}
