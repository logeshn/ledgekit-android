package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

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
            // 2027-01-14 is Thursday -> 1 leave Fri Jan 15 -> 4-day weekend
            HolidayEntry(id = "h1", dateIso = "2027-01-14", name = "Pongal", type = HolidayType.OFFICIAL),
            // 2027-01-26 is Tuesday -> 1 leave Mon Jan 25 -> 4-day weekend
            HolidayEntry(id = "h2", dateIso = "2027-01-26", name = "Republic Day", type = HolidayType.OFFICIAL),
            // 2027-04-14 is Wednesday -> 2 leaves Thu-Fri Apr 15-16 -> 5-day break
            HolidayEntry(id = "h3", dateIso = "2027-04-14", name = "Tamil New Year", type = HolidayType.OFFICIAL),
            // Optional holidays should not generate mandatory bridge suggestions
            HolidayEntry(id = "h4", dateIso = "2027-03-23", name = "Holi", type = HolidayType.OPTIONAL)
        )

        val boosts = HolidayStore.computeLeaveBoosts(holidays)
        assertEquals(3, boosts.size)

        val pongal = boosts[0]
        assertEquals(listOf("2027-01-15"), pongal.leaveDatesIso)
        assertEquals(1, pongal.leavesNeeded)
        assertEquals(4, pongal.totalDaysOff)

        val republic = boosts[1]
        assertEquals(listOf("2027-01-25"), republic.leaveDatesIso)
        assertEquals(1, republic.leavesNeeded)
        assertEquals(4, republic.totalDaysOff)

        val tamilNewYear = boosts[2]
        assertEquals(listOf("2027-04-15", "2027-04-16"), tamilNewYear.leaveDatesIso)
        assertEquals(2, tamilNewYear.leavesNeeded)
        assertEquals(5, tamilNewYear.totalDaysOff)
    }

    @Test
    fun computeLeaveBoostsSkipsWhenBridgeDayIsAlreadyHoliday() {
        val holidays = listOf(
            HolidayEntry(id = "h1", dateIso = "2027-01-14", name = "Pongal", type = HolidayType.OFFICIAL),
            HolidayEntry(id = "h2", dateIso = "2027-01-15", name = "Thiruvalluvar Day", type = HolidayType.OFFICIAL)
        )
        val boosts = HolidayStore.computeLeaveBoosts(holidays)
        assertTrue(boosts.isEmpty())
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
        assertEquals(HolidayType.OFFICIAL, parsed[0].type)

        assertEquals("2027-01-26", parsed[1].dateIso)
        assertEquals("Republic Day", parsed[1].name)

        assertEquals("2027-03-23", parsed[2].dateIso)
        assertEquals(HolidayType.OPTIONAL, parsed[2].type)

        assertEquals("2027-03-26", parsed[3].dateIso)
        assertEquals("Good Friday", parsed[3].name)
    }
}
