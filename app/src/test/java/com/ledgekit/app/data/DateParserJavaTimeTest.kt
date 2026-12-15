package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class DateParserJavaTimeTest {

    @Test
    fun parseStrictDateOrNull_parsesIsoAndRegionalFormats() {
        val isoDate = BackupAndCsvManager.parseStrictDateOrNull("2026-03-15")
        assertNotNull(isoDate)
        val ld = Instant.ofEpochMilli(isoDate!!).atZone(ZoneId.systemDefault()).toLocalDate()
        assertEquals(2026, ld.year)
        assertEquals(3, ld.monthValue)
        assertEquals(15, ld.dayOfMonth)

        val isoDateTime = BackupAndCsvManager.parseStrictDateOrNull("2026-03-15 14:30:45")
        assertNotNull(isoDateTime)
        val ldt = Instant.ofEpochMilli(isoDateTime!!).atZone(ZoneId.systemDefault()).toLocalDateTime()
        assertEquals(14, ldt.hour)
        assertEquals(30, ldt.minute)
        assertEquals(45, ldt.second)

        assertNotNull(BackupAndCsvManager.parseStrictDateOrNull("15/03/2026"))
        assertNotNull(BackupAndCsvManager.parseStrictDateOrNull("15 Mar 2026, 08:45 PM"))
        assertNotNull(BackupAndCsvManager.parseStrictDateOrNull("5 Mar 2026, 8:45 AM"))
        assertNotNull(BackupAndCsvManager.parseStrictDateOrNull("15 Mar 2026"))
    }

    @Test
    fun parseStrictDateOrNull_rejectsInvalidDatesAndBlankInput() {
        assertNull(BackupAndCsvManager.parseStrictDateOrNull(null))
        assertNull(BackupAndCsvManager.parseStrictDateOrNull(""))
        assertNull(BackupAndCsvManager.parseStrictDateOrNull("   "))
        assertNull(BackupAndCsvManager.parseStrictDateOrNull("2026-02-30"))
        assertNull(BackupAndCsvManager.parseStrictDateOrNull("not-a-date"))
    }
}
