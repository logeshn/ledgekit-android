package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

class HolidayStoreTest {

    @Test
    fun serializeAndParseHolidaysRoundTrip() {
        val input = listOf(
            HolidayEntry(id = "h1", dateIso = "2027-01-14", name = "Pongal", type = HolidayType.OFFICIAL, createdAtMs = 100L),
            HolidayEntry(id = "h2", dateIso = "2027-05-01", name = "May Day", type = HolidayType.OPTIONAL, createdAtMs = 200L)
        )
        val json = HolidayStore.serializeHolidaysJson(input)
        val parsed = HolidayStore.parseHolidaysJson(json)
        assertEquals(2, parsed.size)
        assertEquals("Pongal", parsed[0].name)
        assertEquals(HolidayType.OFFICIAL, parsed[0].type)
        assertEquals("2027-05-01", parsed[1].dateIso)
        assertEquals(HolidayType.OPTIONAL, parsed[1].type)
    }

    @Test
    fun computeLeaveBoostsFindsThuTueAndWedBridges() {
        val holidays = listOf(
            HolidayEntry(id = "h1", dateIso = "2027-01-14", name = "Pongal", type = HolidayType.OFFICIAL),
            HolidayEntry(id = "h2", dateIso = "2027-01-26", name = "Republic Day", type = HolidayType.OFFICIAL),
            HolidayEntry(id = "h3", dateIso = "2027-04-14", name = "Tamil New Year", type = HolidayType.OFFICIAL),
            HolidayEntry(id = "h4", dateIso = "2027-03-23", name = "Holi", type = HolidayType.OPTIONAL)
        )

        val boosts = HolidayStore.computeLeaveBoosts(holidays)
        assertEquals(3, boosts.size)
        assertEquals(listOf("2027-01-15"), boosts[0].leaveDatesIso)
        assertEquals(4, boosts[0].totalDaysOff)
        assertEquals(listOf("2027-01-25"), boosts[1].leaveDatesIso)
        assertEquals(listOf("2027-04-15", "2027-04-16"), boosts[2].leaveDatesIso)
        assertEquals(5, boosts[2].totalDaysOff)
    }

    @Test
    fun computeLeaveBoostsSkipsWhenBridgeDayIsAlreadyHoliday() {
        val holidays = listOf(
            HolidayEntry(id = "h1", dateIso = "2027-01-14", name = "Pongal", type = HolidayType.OFFICIAL),
            HolidayEntry(id = "h2", dateIso = "2027-01-15", name = "Thiruvalluvar Day", type = HolidayType.OFFICIAL)
        )
        assertTrue(HolidayStore.computeLeaveBoosts(holidays).isEmpty())
    }

    @Test
    fun parseHolidayLinesFromOcrTextSupportsMultipleFormats() {
        val ocrSample = """
            1. 14 Jan 2027 Thursday Pongal
            2. 26/01/2027 - Republic Day
            3. 2027-03-26 Good Friday
            4. Mar 23, 2027 Holi (Optional)
            5. 14-01-2027 Duplicate Pongal
            6. Random header text without date
        """.trimIndent()

        val parsed = HolidayStore.parseHolidayLinesFromOcrText(ocrSample, defaultYear = 2027)
        assertEquals(4, parsed.size)
        assertEquals("2027-01-14", parsed[0].dateIso)
        assertEquals("Pongal", parsed[0].name)
        assertEquals("2027-01-26", parsed[1].dateIso)
        assertEquals("Republic Day", parsed[1].name)
        assertEquals("2027-03-23", parsed[2].dateIso)
        assertEquals(HolidayType.OPTIONAL, parsed[2].type)
        assertEquals("2027-03-26", parsed[3].dateIso)
        assertEquals("Good Friday", parsed[3].name)
    }

    @Test
    fun parseMultiColumnTiltedBankHolidayTableExtractsAllRows() {
        // Simulates Citi 2027 Tamil Nadu Bank Holidays poster where ML Kit splits columns into
        // separate blocks, month appears only on first row per group, and photo has ~2.5 deg tilt.
        val rows = listOf(
            listOf("MONTH" to 100, "DATE" to 250, "DAY" to 360, "HOLIDAY" to 480),
            listOf("Jan" to 100, "01" to 250, "Fri" to 360, "New Year's Day" to 480),
            listOf("15" to 250, "Fri" to 360, "Pongal / Makara Sankranti Festival" to 480),
            listOf("16" to 250, "Sat" to 360, "Thiruvalluvar Day" to 480),
            listOf("17" to 250, "Sun" to 360, "Uzhavar Thirunal" to 480),
            listOf("22" to 250, "Fri" to 360, "Thai Poosam" to 480),
            listOf("26" to 250, "Tue" to 360, "Republic Day (National Holiday)" to 480),
            listOf("Mar" to 100, "10" to 250, "Wed" to 360, "Ramzan Eid (Id Ul Fitr)" to 480),
            listOf("26" to 250, "Fri" to 360, "Good Friday" to 480),
            listOf("Sep" to 100, "04" to 250, "Sat" to 360, "Vinayaka Chaturthi / Samvatsari /" to 480),
            listOf("Varasiddhi Vinayaka Vrata" to 480),
            listOf("Oct" to 100, "28" to 250, "Thu" to 360, "Deepavali / Kali Puja" to 480),
            listOf("Dec" to 100, "25" to 250, "Sat" to 360, "Christmas Day" to 480)
        )

        val tiltDeg = 2.5
        val rad = Math.toRadians(tiltDeg)
        val positioned = mutableListOf<OcrPositionedLine>()
        rows.forEachIndexed { rowIdx, cells ->
            val baseY = 100 + rowIdx * 44
            cells.forEach { (text, baseX) ->
                val rx = (baseX * cos(rad) - baseY * sin(rad)).roundToInt()
                val ry = (baseX * sin(rad) + baseY * cos(rad)).roundToInt()
                positioned.add(
                    OcrPositionedLine(
                        text = text,
                        left = rx,
                        top = ry,
                        right = rx + text.length * 10,
                        bottom = ry + 26,
                        angleDeg = tiltDeg.toFloat()
                    )
                )
            }
        }
        // Shuffle into column order like ML Kit does on multi-column tables
        val columnOrdered = positioned.sortedBy { it.left }

        val parsed = HolidayStore.parseHolidayLinesFromPositionedOcr(
            lines = columnOrdered,
            rawFallbackText = columnOrdered.joinToString("\n") { it.text },
            defaultYear = 2027
        )

        assertEquals(11, parsed.size)
        assertEquals("2027-01-01", parsed[0].dateIso)
        assertEquals("New Year's Day", parsed[0].name)
        assertEquals("2027-01-15", parsed[1].dateIso)
        assertEquals("2027-01-26", parsed[5].dateIso)
        assertEquals("2027-03-10", parsed[6].dateIso)
        assertEquals("2027-03-26", parsed[7].dateIso)
        assertEquals("Good Friday", parsed[7].name)
        assertEquals("2027-09-04", parsed[8].dateIso)
        assertTrue(parsed[8].name.contains("Varasiddhi Vinayaka Vrata"))
        assertEquals("2027-10-28", parsed[9].dateIso)
        assertEquals("2027-12-25", parsed[10].dateIso)
    }
}
