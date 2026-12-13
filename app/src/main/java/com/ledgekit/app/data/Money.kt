package com.ledgekit.app.data

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.round

/**
 * Central money helpers.
 *
 * The ledger still stores [TransactionEntity.amount] as Double for
 * backward compatibility with existing backups, but every write path
 * must go through [sanitize] so NaN / Infinity / sub-paise dust can
 * never reach the database, and every read path formats through
 * [format] so display rounding is consistent.
 *
 * Source of truth: [MoneyPaise] (and the Room `*_paise` integer minor-unit
 * columns) is the authoritative persistence and arithmetic representation for
 * balances and aggregates. [Money] is the UI input-sanitization, conversion,
 * and display-formatting helper (see ROADMAP.md).
 */
object Money {
    /** Largest single entry we accept. Guards against overflow / abuse. */
    const val MAX_AMOUNT = 999_999_999.99

    /** Largest text field we accept for titles / notes. */
    const val MAX_TEXT_LENGTH = 500

    fun sanitize(raw: Double): Double {
        if (raw.isNaN() || raw.isInfinite()) return 0.0
        val clamped = raw.coerceIn(-MAX_AMOUNT, MAX_AMOUNT)
        // Use BigDecimal.valueOf to avoid binary-float representation bias (e.g., 1.005 -> 1.01).
        return BigDecimal.valueOf(clamped).setScale(2, RoundingMode.HALF_UP).toDouble()
    }

    fun isValidAmount(raw: Double): Boolean =
        !raw.isNaN() && !raw.isInfinite() && raw > 0.0 && raw <= MAX_AMOUNT

    fun toPaise(amount: Double): Long = round(sanitize(amount) * 100.0).toLong()

    fun fromPaise(paise: Long): Double = paise / 100.0

    /** Exact minor-unit (paise) summation to eliminate binary floating-point drift across ledger totals. */
    fun sumExact(values: Iterable<Double>): Double {
        var totalPaise = 0L
        for (v in values) {
            totalPaise += toPaise(v)
        }
        return fromPaise(totalPaise)
    }

    fun sanitizeText(raw: String): String =
        raw.trim().take(MAX_TEXT_LENGTH)

    fun format(amount: Double, symbol: String = "₹"): String {
        val clean = sanitize(amount)
        val absVal = kotlin.math.abs(clean)
        val hasDecimals = kotlin.math.abs(absVal - kotlin.math.round(absVal)) > 0.004
        val formatLocale = if (symbol == "₹") Locale.Builder().setLanguage("en").setRegion("IN").build() else Locale.US
        val nf = NumberFormat.getNumberInstance(formatLocale).apply {
            if (hasDecimals) {
                maximumFractionDigits = 2
                minimumFractionDigits = 2
            } else {
                maximumFractionDigits = 0
                minimumFractionDigits = 0
            }
        }
        val sign = if (clean < -0.004) "-" else ""
        return "$sign$symbol${nf.format(absVal)}"
    }

    fun formatCompact(amount: Double, symbol: String = "₹"): String {
        val a = kotlin.math.abs(sanitize(amount))
        return when {
            a >= 100000 -> "$symbol${String.format(Locale.US, "%.1f", a / 100000)}L"
            a >= 1000 -> "$symbol${String.format(Locale.US, "%.1f", a / 1000)}k"
            else -> format(amount, symbol)
        }
    }

    private val NON_ALNUM_REGEX = Regex("[^a-z0-9]+")

    /**
     * Relaxed, punctuation-insensitive, order-independent token search.
     * E.g. "lunch chennai" or "chennai lunch" matches "Lunch - Chennai Online Order".
     */
    fun relaxedSearchMatches(query: String, vararg fields: String): Boolean {
        val normQuery = query.lowercase().replace(NON_ALNUM_REGEX, " ").trim()
        if (normQuery.isBlank()) return true
        val normTarget = fields.joinToString(" ").lowercase().replace(NON_ALNUM_REGEX, " ").trim()
        if (normTarget.contains(normQuery)) return true
        val compactQuery = normQuery.replace(" ", "")
        val compactTarget = normTarget.replace(" ", "")
        if (compactQuery.isNotEmpty() && compactTarget.contains(compactQuery)) return true
        val tokens = normQuery.split(" ").filter { it.isNotBlank() }
        return tokens.isNotEmpty() && tokens.all { tok -> normTarget.contains(tok) }
    }
}
