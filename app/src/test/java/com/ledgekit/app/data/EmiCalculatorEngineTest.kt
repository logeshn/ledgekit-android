package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmiCalculatorEngineTest {

    @Test
    fun `invalid amount returns null`() {
        assertNull(
            EmiCalculatorEngine.calculate(
                mode = EmiMode.STANDARD,
                amount = 0.0,
                annualRatePercent = 16.0,
                tenureMonths = 6,
                includeFeeAndGst = false,
                processingFee = 0.0,
                gstPercent = 18.0
            )
        )
    }

    @Test
    fun `standard 60000 at 16 percent for 6 months matches reducing balance schedule`() {
        val res = EmiCalculatorEngine.calculate(
            mode = EmiMode.STANDARD,
            amount = 60000.0,
            annualRatePercent = 16.0,
            tenureMonths = 6,
            includeFeeAndGst = false,
            processingFee = 0.0,
            gstPercent = 18.0
        )
        assertNotNull(res)
        res!!
        assertEquals(6000000L, res.principalPaise)
        assertEquals(6, res.rows.size)
        assertEquals(0L, res.totalGstOnInterestPaise)
        assertEquals(0L, res.feePaise)
        assertEquals(6000000L, res.rows.sumOf { it.principalPaise })
        assertEquals(res.grandTotalPaise, res.rows.sumOf { it.totalPaise })
        assertTrue(res.extraOverEnteredPaise > 0L)
    }

    @Test
    fun `no-cost mode solves implied upfront discount and adds gst on interest`() {
        val res = EmiCalculatorEngine.calculate(
            mode = EmiMode.NO_COST,
            amount = 52600.0,
            annualRatePercent = 16.0,
            tenureMonths = 6,
            includeFeeAndGst = true,
            processingFee = 199.0,
            gstPercent = 18.0
        )
        assertNotNull(res)
        res!!
        assertTrue(res.principalPaise < res.enteredPaise)
        assertTrue(res.impliedUpfrontDiscountPaise > 0L)
        assertEquals(19900L, res.feePaise)
        assertEquals(3582L, res.gstOnFeePaise)
        assertEquals(19900L + 3582L, res.rows.first().feePlusGstPaise)
        assertEquals(0L, res.rows.last().feePlusGstPaise)
        assertEquals(res.grandTotalPaise, res.rows.sumOf { it.totalPaise })
    }

    @Test
    fun `zero rate splits principal evenly with final month adjustment`() {
        val res = EmiCalculatorEngine.calculate(
            mode = EmiMode.APP_CHARGE,
            amount = 1000.0,
            annualRatePercent = 0.0,
            tenureMonths = 3,
            includeFeeAndGst = false,
            processingFee = 0.0,
            gstPercent = 18.0
        )
        assertNotNull(res)
        res!!
        assertEquals(100000L, res.rows.sumOf { it.principalPaise })
        assertEquals(0L, res.totalInterestPaise)
        assertEquals(100000L, res.grandTotalPaise)
    }
}
