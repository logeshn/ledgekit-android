package com.ledgekit.app.ui.screens

import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.LedgerQueries
import com.ledgekit.app.data.TransactionEntity
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

internal enum class LedgerRangeMode(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    YEARLY("Yearly"),
    ALL("All")
}

internal data class MonthSlot(
    val year: Int,
    val month: Int, // 0..11
    val label: String,
    val yearLabel: String?
)

internal data class WeekSlot(
    val startMillis: Long,
    val endMillis: Long,
    val label: String,
    val subLabel: String?
)

internal data class DayTxGroup(
    val dayKey: Long, // start-of-day millis
    val headerTitle: String,
    val netTotal: Double,
    val txs: List<TransactionEntity>
)

internal fun startOfDayMillis(millis: Long): Long {
    val zone = ZoneId.systemDefault()
    return Instant.ofEpochMilli(millis).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
}

internal fun startOfWeekMondayMillis(millis: Long): Long {
    val zone = ZoneId.systemDefault()
    return Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
        .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        .atStartOfDay(zone)
        .toInstant()
        .toEpochMilli()
}

internal fun formatDayGroupHeader(dayStartMillis: Long, todayStartMillis: Long, currentYear: Int): String {
    val dayDate = LedgerQueries.localDateOf(dayStartMillis)
    val todayDate = LedgerQueries.localDateOf(todayStartMillis)
    val diffDays = java.time.temporal.ChronoUnit.DAYS.between(dayDate, todayDate).toInt()
    val yr = dayDate.year
    return when (diffDays) {
        0 -> "Today, ${DateTimeFormatters.formatDayFullMonth(dayStartMillis)}"
        1 -> "Yesterday, ${DateTimeFormatters.formatDayFullMonth(dayStartMillis)}"
        else -> if (yr == currentYear) {
            DateTimeFormatters.formatFullDayHeader(dayStartMillis)
        } else {
            DateTimeFormatters.formatFullDayMonthYear(dayStartMillis)
        }
    }
}

