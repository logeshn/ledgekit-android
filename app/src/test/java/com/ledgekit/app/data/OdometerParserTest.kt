package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OdometerParserTest {

    @Test
    fun analogDrumWithLeadingZeroAndDialTicksDropsLastTenthDigit() {
        val lines = listOf("20", "40", "60", "80", "100", "120", "045238", "km/h")
        val res = OdometerParser.parse(lines)
        assertTrue(res.detectedAnalogDial)
        assertTrue(res.candidates.isNotEmpty())
        val top = res.candidates.first()
        assertTrue(top.defaultDropLastDigit)
        assertEquals(4523L, top.resolvedKm(SpeedometerMode.AUTO))
        assertEquals(45238L, top.resolvedKm(SpeedometerMode.DIGITAL))
    }

    @Test
    fun digitalMeterPicksOdoAndIgnoresTripClockAndSpeed() {
        val lines = listOf("12:45 PM", "0 km/h", "ODO 14523 km", "TRIP A 124.6 km", "45.2 km/L")
        val res = OdometerParser.parse(lines)
        assertTrue(res.candidates.isNotEmpty())
        val top = res.candidates.first()
        assertEquals("ODO", top.label)
        assertFalse(top.defaultDropLastDigit)
        assertEquals(14523L, top.resolvedKm(SpeedometerMode.AUTO))
    }

    @Test
    fun digitalMeterWithDecimalTenthStripsFractionCleanly() {
        val lines = listOf("ODO 14523.8 km")
        val res = OdometerParser.parse(lines)
        val top = res.candidates.first()
        assertTrue(top.hadDecimalTenth)
        assertEquals(14523L, top.resolvedKm(SpeedometerMode.AUTO))
        assertEquals(14523L, top.resolvedKm(SpeedometerMode.ANALOG))
    }

    @Test
    fun previousOdometerProximityAutoDropsLastDigit() {
        val lines = listOf("45238 km")
        val res = OdometerParser.parse(lines, previousOdoKm = 4210.0)
        val top = res.candidates.first()
        assertTrue(top.defaultDropLastDigit)
        assertEquals(4523L, top.resolvedKm(SpeedometerMode.AUTO))
    }

    @Test
    fun fixesCommonSevenSegmentOcrLettersInDigitSequence() {
        val lines = listOf("20", "40", "60", "80", "O4523B")
        val res = OdometerParser.parse(lines)
        val top = res.candidates.first()
        assertEquals(4523L, top.resolvedKm(SpeedometerMode.AUTO))
    }
}
