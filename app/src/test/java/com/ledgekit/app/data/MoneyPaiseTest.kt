package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyPaiseTest {

    @Test
    fun `eliminates classic IEEE 754 floating point drift`() {
        val a = MoneyPaise.fromMajor(0.1)
        val b = MoneyPaise.fromMajor(0.2)
        val sum = a + b
        assertEquals(30L, sum.minorUnits)
        assertEquals(0.3, sum.toMajor(), 0.0)
    }

    @Test
    fun `parses major string with commas and HALF_UP rounding`() {
        assertEquals(MoneyPaise(125075L), MoneyPaise.fromMajorString("1,250.75"))
        assertEquals(MoneyPaise(101L), MoneyPaise.fromMajorString("1.005"))
        assertNull(MoneyPaise.fromMajorString(""))
        assertNull(MoneyPaise.fromMajorString("abc"))
    }

    @Test
    fun `supports zero-decimal currencies like JPY and 3-decimal currencies like KWD`() {
        assertEquals(0, MoneyPaise.minorDigitsForSymbol("¥"))
        assertEquals(0, MoneyPaise.minorDigitsForSymbol("JPY"))
        assertEquals(3, MoneyPaise.minorDigitsForSymbol("KWD"))
        assertEquals(2, MoneyPaise.minorDigitsForSymbol("₹"))

        val yen = MoneyPaise.fromMajor(1500.0, minorDigits = 0)
        assertEquals(1500L, yen.minorUnits)
        assertEquals(1500.0, yen.toMajor(minorDigits = 0), 0.0)
    }

    @Test
    fun `splitEqually conserves total down to the last paise`() {
        val total = MoneyPaise(10000L) // ₹100.00
        val shares = total.splitEqually(3)
        assertEquals(listOf(MoneyPaise(3334L), MoneyPaise(3333L), MoneyPaise(3333L)), shares)
        assertEquals(total, MoneyPaise.sum(shares))
    }

    @Test
    fun `handles negative splits and exact summation across 10000 items`() {
        val items = List(10_000) { MoneyPaise(1L) }
        val total = MoneyPaise.sum(items)
        assertEquals(10_000L, total.minorUnits)
        assertEquals(100.0, total.toMajor(), 0.0)

        val negShares = MoneyPaise(-10L).splitEqually(3)
        assertEquals(MoneyPaise(-10L), MoneyPaise.sum(negShares))
        assertTrue(negShares.all { it.isNegative })
    }
}
