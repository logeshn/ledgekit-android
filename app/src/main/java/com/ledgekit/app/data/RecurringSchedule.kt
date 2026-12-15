package com.ledgekit.app.data

import java.time.Instant
import java.time.ZoneId

fun nextRecurringDateMillis(
    anchorMillis: Long,
    recurringDays: Int,
    step: Int,
    anchorDayOfMonth: Int
): Long {
    val zone = ZoneId.systemDefault()
    val zdt = Instant.ofEpochMilli(anchorMillis).atZone(zone)
    val next = when (recurringDays) {
        30 -> {
            val targetMonth = zdt.withDayOfMonth(1).plusMonths(step.toLong())
            val maxDay = targetMonth.toLocalDate().lengthOfMonth()
            targetMonth.withDayOfMonth(anchorDayOfMonth.coerceIn(1, maxDay))
        }
        365 -> zdt.plusYears(step.toLong())
        else -> zdt.plusDays(recurringDays.toLong() * step.toLong())
    }
    return next.toInstant().toEpochMilli()
}
