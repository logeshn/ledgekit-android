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

    private val IN_LOCALE: Locale = Locale.Builder().setLanguage("en").setRegion("IN").build()

    /**
     * Formats an exact integer minor-unit amount (paise / cents) with:
     * - No whole-number rounding (exact paise preserved)
     * - Max 2 decimal places, dropping trailing zeros (38.00 -> ₹38, 26.10 -> ₹26.1, 26.12 -> ₹26.12, 25.02 -> ₹25.02)
     * - Indian grouping for ₹ / INR, US grouping for other currencies.
     */
    fun formatPaise(paise: Long, symbol: String = "₹"): String {
        val isInr = symbol.isEmpty() || symbol == "₹" || symbol.equals("INR", ignoreCase = true)
        val formatLocale = if (isInr) IN_LOCALE else Locale.US
        val nf = NumberFormat.getNumberInstance(formatLocale).apply {
            maximumFractionDigits = 2
            minimumFractionDigits = 0
            isGroupingUsed = true
            roundingMode = RoundingMode.HALF_UP
        }
        val sign = if (paise < 0L) "-" else ""
        val absDecimal = BigDecimal.valueOf(paise, 2).abs()
        return "$sign$symbol${nf.format(absDecimal)}"
    }

    fun format(amount: Double, symbol: String = "₹"): String =
        formatPaise(toPaise(amount), symbol)

    /** Plain ungrouped decimal string for text-field editing (max 2 decimals, trims trailing zeros). */
    fun formatEditablePaise(paise: Long): String {
        val bd = BigDecimal.valueOf(paise, 2).stripTrailingZeros()
        return if (bd.scale() < 0) bd.setScale(0).toPlainString() else bd.toPlainString()
    }

    /** Plain ungrouped decimal string for text-field editing (max 2 decimals, trims trailing zeros). */
    fun formatEditable(amount: Double): String =
        formatEditablePaise(toPaise(amount))

    /**
     * Formats any real numeric value (mileage, odometer, distance, fuel liters) with:
     * - No whole-number rounding (e.g. 0.2 -> "0.2", 74322.45 -> "74,322.45")
     * - Maximum [maxDecimals] decimal places (capped at 2), dropping trailing zeros.
     */
    fun formatNumber(value: Double, maxDecimals: Int = 2, grouped: Boolean = true): String {
        if (value.isNaN() || value.isInfinite()) return "0"
        val scale = maxDecimals.coerceIn(0, 2)
        val bd = BigDecimal.valueOf(value).setScale(scale, RoundingMode.HALF_UP)
        val nf = NumberFormat.getNumberInstance(Locale.US).apply {
            maximumFractionDigits = scale
            minimumFractionDigits = 0
            isGroupingUsed = grouped
            roundingMode = RoundingMode.HALF_UP
        }
        return nf.format(bd)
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
