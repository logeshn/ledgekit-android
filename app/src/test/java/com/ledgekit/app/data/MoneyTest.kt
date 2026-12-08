package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyTest {

    @Test
    fun sanitize_rejectsNaNAndInfinity() {
        assertEquals(0.0, Money.sanitize(Double.NaN), 0.0)
        assertEquals(0.0, Money.sanitize(Double.POSITIVE_INFINITY), 0.0)
        assertEquals(0.0, Money.sanitize(Double.NEGATIVE_INFINITY), 0.0)
    }

    @Test
    fun sanitize_roundsToPaise() {
        assertEquals(10.13, Money.sanitize(10.125), 0.0001)
        assertEquals(10.12, Money.sanitize(10.124), 0.0001)
        assertEquals(0.1 + 0.2, Money.sanitize(0.1 + 0.2), 0.0001)
    }

    @Test
    fun sanitize_capsAtMaxAmount() {
        assertEquals(Money.MAX_AMOUNT, Money.sanitize(1e15), 0.0)
    }

    @Test
    fun isValidAmount_requiresPositiveFinite() {
        assertTrue(Money.isValidAmount(1.0))
        assertTrue(Money.isValidAmount(0.01))
        assertFalse(Money.isValidAmount(0.0))
        assertFalse(Money.isValidAmount(-5.0))
        assertFalse(Money.isValidAmount(Double.NaN))
        assertFalse(Money.isValidAmount(Double.POSITIVE_INFINITY))
        assertFalse(Money.isValidAmount(Money.MAX_AMOUNT + 1))
    }

    @Test
    fun paiseRoundTrip_isExact() {
        assertEquals(1013L, Money.toPaise(10.13))
        assertEquals(10.13, Money.fromPaise(1013L), 0.0001)
        assertEquals(0L, Money.toPaise(0.0))
    }

    @Test
    fun sanitizeText_trimsAndCapsLength() {
        assertEquals("hello", Money.sanitizeText("  hello  "))
        assertEquals(Money.MAX_TEXT_LENGTH, Money.sanitizeText("x".repeat(10_000)).length)
    }

    @Test
    fun format_includesSymbolAndGrouping() {
        assertEquals("₹1,000", Money.format(1000.0, "₹"))
        assertEquals("₹10.50", Money.format(10.5, "₹"))
        assertEquals("-₹500", Money.format(-500.0, "₹"))
    }

    @Test
    fun sanitize_preservesNegativeSignAndRoundsHalfUp() {
        assertEquals(-Money.MAX_AMOUNT, Money.sanitize(-9_000_000_000_000.0), 0.0)
        assertEquals(Money.MAX_AMOUNT, Money.sanitize(9_000_000_000_000.0), 0.0)
        assertEquals(1.01, Money.sanitize(1.005), 0.0)
        assertEquals(0.0, Money.sanitize(Double.POSITIVE_INFINITY), 0.0)
        assertEquals(0.0, Money.sanitize(Double.NaN), 0.0)
    }
}
