package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class DateTimeFormattersTest {

    private val zone = ZoneOffset.UTC
    private val dec13Noon = LocalDateTime.of(2026, 12, 13, 14, 30, 5).toInstant(zone).toEpochMilli()
    private val dec12Noon = LocalDateTime.of(2026, 12, 12, 9, 0, 0).toInstant(zone).toEpochMilli()
    private val nov05Noon = LocalDateTime.of(2026, 11, 5, 9, 0, 0).toInstant(zone).toEpochMilli()
    private val prevYear = LocalDateTime.of(2025, 3, 19, 9, 0, 0).toInstant(zone).toEpochMilli()

    @Test
    fun formatsDatesDeterministicallyWithoutSimpleDateFormat() {
        assertEquals("13 Dec, 02:30 PM", DateTimeFormatters.formatShortDate(dec13Noon, zone))
        assertEquals("13 Dec 2026, 02:30 PM", DateTimeFormatters.formatDateWithYear(dec13Noon, zone))
        assertEquals("2026-12-13T14:30:05", DateTimeFormatters.formatIsoLocal(dec13Noon, zone))
        assertEquals("20261213_143005", DateTimeFormatters.formatFileTimestamp(dec13Noon, zone))
        assertEquals("2026-12-13", DateTimeFormatters.formatIsoDate(dec13Noon, zone))
        assertEquals("2026-12-13 14:30:05", DateTimeFormatters.formatSqlTimestamp(dec13Noon, zone))
        assertEquals("2026-12-13 14:30", DateTimeFormatters.formatDateTimeMinutes(dec13Noon, zone))
        assertEquals("02:30 PM", DateTimeFormatters.formatTime12Hour(dec13Noon, zone))
        assertEquals("Sunday, 13 December", DateTimeFormatters.formatFullDayHeader(dec13Noon, zone))
        assertEquals("13 Dec", DateTimeFormatters.formatShortDayMonth(dec13Noon, zone))
        assertEquals("2", DateTimeFormatters.formatHour12(dec13Noon, zone))
        assertEquals("30", DateTimeFormatters.formatMinutePadded(dec13Noon, zone))
        assertEquals("PM", DateTimeFormatters.formatAmPm(dec13Noon, zone))
        assertEquals("13 December", DateTimeFormatters.formatDayFullMonth(dec13Noon, zone))
        assertEquals("Sunday, 13 Dec 2026", DateTimeFormatters.formatFullDayMonthYear(dec13Noon, zone))
        assertEquals("December 2026", DateTimeFormatters.formatFullMonthYear(dec13Noon, zone))
        assertEquals("December", DateTimeFormatters.formatFullMonthName(dec13Noon, zone))
        assertEquals("13", DateTimeFormatters.formatDayNumber(dec13Noon, zone))
        assertEquals("20261213", DateTimeFormatters.formatCompactTimestamp(dec13Noon, false, zone))
        assertEquals("20261213_1430", DateTimeFormatters.formatCompactTimestamp(dec13Noon, true, zone))
    }

    @Test
    fun formatsRelativeDateHeadersAccurately() {
        assertEquals("Today", DateTimeFormatters.formatRelativeDateOnly(dec13Noon, dec13Noon, zone))
        assertEquals("Yesterday", DateTimeFormatters.formatRelativeDateOnly(dec12Noon, dec13Noon, zone))
        assertEquals("05 Nov", DateTimeFormatters.formatRelativeDateOnly(nov05Noon, dec13Noon, zone))
        assertEquals("19 Mar 2025", DateTimeFormatters.formatRelativeDateOnly(prevYear, dec13Noon, zone))
    }
}
