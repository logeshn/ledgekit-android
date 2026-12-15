package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class RecurringScheduleTest {

    private fun millisOf(year: Int, monthZeroBased: Int, day: Int): Long {
        return Calendar.getInstance().apply {
            set(year, monthZeroBased, day, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun ymd(millis: Long): Triple<Int, Int, Int> {
        val c = Calendar.getInstance().apply { timeInMillis = millis }
        return Triple(c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun monthlyRecurring_fromJan31_preservesAnchorAcrossSeparateRuns() {
        val anchorDay = 31
        val jan31 = millisOf(2025, Calendar.JANUARY, 31)

        val feb = nextRecurringDateMillis(jan31, 30, 1, anchorDay)
        assertEquals(Triple(2025, Calendar.FEBRUARY, 28), ymd(feb))

        val mar = nextRecurringDateMillis(feb, 30, 1, anchorDay)
        assertEquals(Triple(2025, Calendar.MARCH, 31), ymd(mar))

        val apr = nextRecurringDateMillis(mar, 30, 1, anchorDay)
        assertEquals(Triple(2025, Calendar.APRIL, 30), ymd(apr))

        val may = nextRecurringDateMillis(apr, 30, 1, anchorDay)
        assertEquals(Triple(2025, Calendar.MAY, 31), ymd(may))
    }

    @Test
    fun monthlyRecurring_fromJan31LeapYear_hitsFeb29ThenMar31() {
        val anchorDay = 31
        val jan31 = millisOf(2024, Calendar.JANUARY, 31)

        val feb29 = nextRecurringDateMillis(jan31, 30, 1, anchorDay)
        assertEquals(Triple(2024, Calendar.FEBRUARY, 29), ymd(feb29))

        val mar31 = nextRecurringDateMillis(feb29, 30, 1, anchorDay)
        assertEquals(Triple(2024, Calendar.MARCH, 31), ymd(mar31))
    }

    @Test
    fun weeklyRecurring_preservesLocalHourAcrossDstTransition() {
        val originalTz = java.util.TimeZone.getDefault()
        try {
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("America/New_York"))
            val beforeDst = Calendar.getInstance().apply {
                set(2026, Calendar.MARCH, 7, 9, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val afterDst = nextRecurringDateMillis(beforeDst, 7, 1, 7)
            val c = Calendar.getInstance().apply { timeInMillis = afterDst }
            assertEquals(2026, c.get(Calendar.YEAR))
            assertEquals(Calendar.MARCH, c.get(Calendar.MONTH))
            assertEquals(14, c.get(Calendar.DAY_OF_MONTH))
            assertEquals(9, c.get(Calendar.HOUR_OF_DAY))
        } finally {
            java.util.TimeZone.setDefault(originalTz)
        }
    }
}
