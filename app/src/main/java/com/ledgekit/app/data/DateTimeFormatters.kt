package com.ledgekit.app.data

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Thread-safe, immutable java.time formatters (API 26+ compatible via Instant.atZone).
 * Replaces non-thread-safe java.text.SimpleDateFormat across core data & UI utilities.
 */
object DateTimeFormatters {
    private val SHORT_DATE_TIME: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd MMM, hh:mm a", Locale.US)
    private val FULL_DATE_TIME: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a", Locale.US)
    private val DAY_MONTH_YEAR: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.US)
    private val DAY_MONTH: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd MMM", Locale.US)
    private val MONTH_YEAR: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MMM yyyy", Locale.US)
    private val ISO_LOCAL_DATE_TIME: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
    private val FILE_TIMESTAMP: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.US)
    private val LOG_TIME: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm:ss.SSS", Locale.US)
    private val ISO_DATE: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)
    private val SQL_TIMESTAMP: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US)
    private val DATE_TIME_MINUTES: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.US)
    private val TIME_12_HOUR: DateTimeFormatter =
        DateTimeFormatter.ofPattern("hh:mm a", Locale.US)
    private val FULL_DAY_HEADER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.US)
    private val SHORT_DAY_MONTH: DateTimeFormatter =
        DateTimeFormatter.ofPattern("d MMM", Locale.US)
    private val HOUR_12: DateTimeFormatter =
        DateTimeFormatter.ofPattern("h", Locale.US)
    private val MINUTE_PADDED: DateTimeFormatter =
        DateTimeFormatter.ofPattern("mm", Locale.US)
    private val AM_PM: DateTimeFormatter =
        DateTimeFormatter.ofPattern("a", Locale.US)
    private val DAY_FULL_MONTH: DateTimeFormatter =
        DateTimeFormatter.ofPattern("d MMMM", Locale.US)
    private val FULL_DAY_MONTH_YEAR: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEEE, d MMM yyyy", Locale.US)
    private val FULL_MONTH_YEAR: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)
    private val FULL_MONTH_NAME: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MMMM", Locale.US)
    private val DAY_NUMBER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("d", Locale.US)
    private val COMPACT_DATE: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd", Locale.US)
    private val COMPACT_DATE_TIME: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd_HHmm", Locale.US)

    fun formatShortDate(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zoneId).format(SHORT_DATE_TIME)

    fun formatDateWithYear(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zoneId).format(FULL_DATE_TIME)

    fun formatDayMonthYear(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zoneId).format(DAY_MONTH_YEAR)

    fun formatDayMonth(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zoneId).format(DAY_MONTH)

    fun formatMonthYear(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zoneId).format(MONTH_YEAR)

    fun formatIsoLocal(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zoneId).format(ISO_LOCAL_DATE_TIME)

    fun formatFileTimestamp(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zoneId).format(FILE_TIMESTAMP)

    fun formatLogTime(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zoneId).format(LOG_TIME)

    fun formatIsoDate(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zoneId).format(ISO_DATE)

    fun formatSqlTimestamp(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zoneId).format(SQL_TIMESTAMP)

    fun formatDateTimeMinutes(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zoneId).format(DATE_TIME_MINUTES)

    fun formatTime12Hour(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zoneId).format(TIME_12_HOUR)

    fun formatFullDayHeader(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zoneId).format(FULL_DAY_HEADER)

    fun formatShortDayMonth(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zoneId).format(SHORT_DAY_MONTH)

    fun formatHour12(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zoneId).format(HOUR_12)

    fun formatMinutePadded(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zoneId).format(MINUTE_PADDED)

    fun formatAmPm(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zoneId).format(AM_PM)

    fun formatDayFullMonth(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zoneId).format(DAY_FULL_MONTH)

    fun formatFullDayMonthYear(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zoneId).format(FULL_DAY_MONTH_YEAR)

    fun formatFullMonthYear(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zoneId).format(FULL_MONTH_YEAR)

    fun formatFullMonthName(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zoneId).format(FULL_MONTH_NAME)

    fun formatDayNumber(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zoneId).format(DAY_NUMBER)

    fun formatCompactTimestamp(millis: Long, hasTime: Boolean, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zoneId).format(if (hasTime) COMPACT_DATE_TIME else COMPACT_DATE)

    fun formatRelativeDateOnly(
        millis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val targetDate = Instant.ofEpochMilli(millis).atZone(zoneId).toLocalDate()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        return when {
            targetDate == today -> "Today"
            targetDate == today.minusDays(1) -> "Yesterday"
            targetDate.year == today.year -> targetDate.format(DAY_MONTH)
            else -> targetDate.format(DAY_MONTH_YEAR)
        }
    }
}
