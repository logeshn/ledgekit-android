package com.ledgekit.app.data

import java.util.Calendar

fun nextRecurringDateMillis(
    anchorMillis: Long,
    recurringDays: Int,
    step: Int,
    anchorDayOfMonth: Int
): Long {
    return when (recurringDays) {
        30 -> Calendar.getInstance().apply {
            timeInMillis = anchorMillis
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, step)
            val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
            set(Calendar.DAY_OF_MONTH, anchorDayOfMonth.coerceIn(1, maxDay))
        }.timeInMillis
        365 -> Calendar.getInstance().apply {
            timeInMillis = anchorMillis
            add(Calendar.YEAR, step)
        }.timeInMillis
        else -> Calendar.getInstance().apply {
            timeInMillis = anchorMillis
            add(Calendar.DAY_OF_YEAR, recurringDays * step)
        }.timeInMillis
    }
}
