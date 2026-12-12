package com.ledgekit.app.data

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

/**
 * Exact integer minor-unit monetary value (paise / cents / yen).
 *
 * Source of truth for ledger persistence (`*_paise` Room columns) and exact
 * arithmetic across wallet balances, SQL period totals, and split allocations.
 * Eliminates IEEE-754 floating-point drift (e.g. 0.1 + 0.2 != 0.3); use [Money]
 * only for UI display formatting and input sanitization.
 */
@JvmInline
value class MoneyPaise(val minorUnits: Long) : Comparable<MoneyPaise> {

    val isZero: Boolean get() = minorUnits == 0L
    val isPositive: Boolean get() = minorUnits > 0L
    val isNegative: Boolean get() = minorUnits < 0L

    operator fun plus(other: MoneyPaise): MoneyPaise =
        MoneyPaise(Math.addExact(minorUnits, other.minorUnits))

    operator fun minus(other: MoneyPaise): MoneyPaise =
        MoneyPaise(Math.subtractExact(minorUnits, other.minorUnits))

    operator fun times(multiplier: Long): MoneyPaise =
        MoneyPaise(Math.multiplyExact(minorUnits, multiplier))

    operator fun unaryMinus(): MoneyPaise =
        MoneyPaise(Math.negateExact(minorUnits))

    fun absValue(): MoneyPaise = MoneyPaise(abs(minorUnits))

    override fun compareTo(other: MoneyPaise): Int = minorUnits.compareTo(other.minorUnits)

    fun toMajor(minorDigits: Int = 2): Double {
        val scale = minorDigits.coerceIn(0, 4)
        return BigDecimal.valueOf(minorUnits, scale).toDouble()
    }

    fun format(symbol: String = "₹", minorDigits: Int = minorDigitsForSymbol(symbol)): String =
        Money.format(toMajor(minorDigits), symbol)

    /**
     * Losslessly splits this amount across [parts] shares so that the sum of
     * returned shares ALWAYS equals [this] down to the last minor unit.
     * Remainder minor units are distributed 1 per share from index 0 upward.
     */
    fun splitEqually(parts: Int): List<MoneyPaise> {
        require(parts > 0) { "Split parts must be positive, was $parts" }
        val base = minorUnits / parts
        val rem = minorUnits % parts
        val step = if (rem >= 0L) 1L else -1L
        val absRem = abs(rem).toInt()
        return List(parts) { idx ->
            MoneyPaise(base + if (idx < absRem) step else 0L)
        }
    }

    companion object {
        val ZERO = MoneyPaise(0L)
        const val MAX_MINOR_UNITS: Long = 99_999_999_999L

        fun ofMinor(minorUnits: Long): MoneyPaise = MoneyPaise(minorUnits)

        fun fromMajor(amount: Double, minorDigits: Int = 2): MoneyPaise {
            if (amount.isNaN() || amount.isInfinite()) return ZERO
            val scale = minorDigits.coerceIn(0, 4)
            val bd = BigDecimal.valueOf(amount)
                .setScale(scale, RoundingMode.HALF_UP)
                .movePointRight(scale)
            val clamped = bd.toLong().coerceIn(-MAX_MINOR_UNITS, MAX_MINOR_UNITS)
            return MoneyPaise(clamped)
        }

        fun fromMajorString(raw: String, minorDigits: Int = 2): MoneyPaise? {
            val cleaned = raw.trim().replace(",", "")
            if (cleaned.isEmpty()) return null
            val scale = minorDigits.coerceIn(0, 4)
            return runCatching {
                val bd = BigDecimal(cleaned)
                    .setScale(scale, RoundingMode.HALF_UP)
                    .movePointRight(scale)
                val v = bd.longValueExact()
                if (abs(v) > MAX_MINOR_UNITS) null else MoneyPaise(v)
            }.getOrNull()
        }

        fun sum(values: Iterable<MoneyPaise>): MoneyPaise {
            var acc = 0L
            for (v in values) {
                acc = Math.addExact(acc, v.minorUnits)
            }
            return MoneyPaise(acc)
        }

        fun minorDigitsForSymbol(symbol: String): Int = when (symbol.trim().uppercase()) {
            "¥", "JPY", "₩", "KRW", "₫", "VND" -> 0
            "KWD", "BHD", "OMR", "JOD" -> 3
            else -> 2
        }
    }
}
