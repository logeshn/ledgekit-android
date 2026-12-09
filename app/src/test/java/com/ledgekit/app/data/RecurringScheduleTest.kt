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
}
