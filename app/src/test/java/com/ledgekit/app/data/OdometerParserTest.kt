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

    @Test
    fun fiveDigitAnalogReadingWithoutTenthsWheelKeepsAllFiveDigits() {
        // Real TVS & Honda analog drums when OCR skips the white tenths wheel:
        // "74119" (5 black wheels) must stay 74119, NOT be truncated to 7411.
        val tvsGlareLines = listOf("0", "20", "40", "60", "80", "100", "120", "140", "74119", "km", "TVS")
        val tvsRes = OdometerParser.parse(tvsGlareLines)
        assertTrue(tvsRes.detectedAnalogDial)
        assertEquals(74119L, tvsRes.candidates.first().resolvedKm(SpeedometerMode.AUTO))

        // Leading-zero 5-digit reading "01380" (1,380 km) must stay 1380, NOT 138.
        val heroLines = listOf("20", "40", "60", "80", "100", "120", "140", "01380", "POWER")
        val heroRes = OdometerParser.parse(heroLines)
        assertEquals(1380L, heroRes.candidates.first().resolvedKm(SpeedometerMode.AUTO))
    }

    @Test
    fun sixDigitAnalogReadingsFromRealIndianBikeClustersDropTenthsDigit() {
        // Real sample 1: TVS 74157.9
        val s1 = OdometerParser.parse(listOf("20", "40", "60", "80", "100", "120", "140", "741579", "km", "TVS"))
        assertEquals(74157L, s1.candidates.first().resolvedKm(SpeedometerMode.AUTO))

        // Real sample 2: Bajaj Boxer 41523.8
        val s2 = OdometerParser.parse(listOf("20", "40", "60", "80", "100", "120", "140", "415238", "km/h"))
        assertEquals(41523L, s2.candidates.first().resolvedKm(SpeedometerMode.AUTO))

        // Real sample 3: Honda 3-pod cluster 24982.5 with 0000 trip meter + tachometer
        val s3 = OdometerParser.parse(listOf("0", "20", "40", "60", "80", "100", "120", "140", "160", "249825", "km", "0000", "x1000 r/min"))
        assertEquals(24982L, s3.candidates.first().resolvedKm(SpeedometerMode.AUTO))
    }

    @Test
    fun multiPassConsensusPromotesReadingConfirmedAcrossGlareAndInvertedPasses() {
        val pass1Full = listOf("20", "40", "60", "80", "100", "120", "140", "7411") // glare clipped last digit
        val pass2Enhanced = listOf("741198", "km") // glare-suppressed crop got full 6 digits -> 74119
        val pass3Inverted = listOf("74119", "km")  // inverted crop got 5 dark wheels -> 74119

        val merged = OdometerParser.parseMultiPass(listOf(pass1Full, pass2Enhanced, pass3Inverted))
        assertTrue(merged.detectedAnalogDial)
        assertEquals(74119L, merged.candidates.first().resolvedKm(SpeedometerMode.AUTO))
    }
}
