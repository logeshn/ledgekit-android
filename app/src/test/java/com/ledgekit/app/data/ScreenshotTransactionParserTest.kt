package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class ScreenshotTransactionParserTest {

    private val zone: ZoneId = ZoneId.of("UTC")

    @Test
    fun parsesMultiLineMerchantsSkipsClippedRowsAndDetectsCardHint() {
        val lines = listOf(
            // Header
            OcrLineBox("Digital card number", 70, 50, 420, 90),
            OcrLineBox("Visa •••• 3916", 740, 50, 990, 90),
            OcrLineBox("Recent transactions", 80, 260, 480, 310),
            // Row 1: single line merchant
            OcrLineBox("ALPHA MART 18", 80, 380, 420, 425),
            OcrLineBox("₹100.00", 810, 380, 995, 425),
            OcrLineBox("30/12/26 16:01:46", 80, 445, 390, 480),
            // Row 2: 2-line wrapped merchant
            OcrLineBox("BETA TEXTILES", 80, 620, 460, 665),
            OcrLineBox("EMPORIUM", 80, 672, 340, 712),
            OcrLineBox("₹1,148.00", 790, 620, 995, 665),
            OcrLineBox("25/12/26 16:32:08", 80, 730, 390, 765),
            // Row 3: clipped amount behind floating Pay button -> must be skipped
            OcrLineBox("GAMMA STORE", 80, 920, 360, 965),
            OcrLineBox(".550.00", 850, 920, 995, 965),
            OcrLineBox("03/12/26 20:27:04", 80, 985, 390, 1020),
            OcrLineBox("Pay", 470, 2120, 610, 2180)
        )

        val result = ScreenshotTransactionParser.parseOcrLines(
            lines = lines,
            imageWidth = 1080,
            imageHeight = 2400,
            zoneId = zone
        )

        assertEquals("Visa 3916", result.detectedAccountHint)
        assertEquals(2, result.entries.size)

        val first = result.entries[0]
        assertEquals("ALPHA MART 18", first.title)
        assertEquals(10_000L, first.amountPaise)
        assertEquals(TxType.EXPENSE, first.type)
        assertEquals("Visa 3916", first.accountHint)

        val second = result.entries[1]
        assertEquals("BETA TEXTILES EMPORIUM", second.title)
        assertEquals(114_800L, second.amountPaise)
    }

    @Test
    fun skipsClippedDateAtTopAndDeduplicatesAcrossOverlappingScreenshots() {
        val shot1 = listOf(
            OcrLineBox("Visa •••• 3916", 740, 50, 990, 90),
            OcrLineBox("DELTA CAFE", 80, 380, 380, 425),
            OcrLineBox("₹90.00", 830, 380, 995, 425),
            OcrLineBox("29/12/26 17:09:43", 80, 445, 390, 480),
            OcrLineBox("EPSILON MESS", 80, 620, 410, 665),
            OcrLineBox("₹180.00", 815, 620, 995, 665),
            OcrLineBox("27/12/26 18:18:38", 80, 685, 390, 720)
        )
        val shot2 = listOf(
            // Top clipped date behind back button -> must be ignored
            OcrLineBox("DELTA CAFE", 80, 120, 380, 165),
            OcrLineBox("₹90.00", 830, 120, 995, 165),
            OcrLineBox("/26 17:09:43", 160, 185, 390, 220),
            // Overlapping row from shot1
            OcrLineBox("EPSILON MESS", 80, 360, 410, 405),
            OcrLineBox("₹180.00", 815, 360, 995, 405),
            OcrLineBox("27/12/26 18:18:38", 80, 425, 390, 460),
            // New row only in shot2
            OcrLineBox("ZETA FOODS", 80, 620, 390, 665),
            OcrLineBox("₹295.00", 815, 620, 995, 665),
            OcrLineBox("03/12/26 13:38:42", 80, 685, 390, 720)
        )

        val r1 = ScreenshotTransactionParser.parseOcrLines(shot1, 1080, 2400, zoneId = zone)
        val r2 = ScreenshotTransactionParser.parseOcrLines(shot2, 1080, 2400, fallbackAccountHint = r1.detectedAccountHint, zoneId = zone)

        val seen = HashSet<String>()
        val combined = (r1.entries + r2.entries).filter { seen.add(ExtractDiscardedStore.fingerprintFor(it)) }

        assertEquals(3, combined.size)
        assertTrue(combined.all { it.accountHint == "Visa 3916" })
        assertEquals(setOf("DELTA CAFE", "EPSILON MESS", "ZETA FOODS"), combined.map { it.title }.toSet())
    }
}
