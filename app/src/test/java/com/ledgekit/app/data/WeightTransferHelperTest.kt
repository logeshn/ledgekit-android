package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class WeightTransferHelperTest {

    private val utc = ZoneOffset.UTC

    private val sampleSwtCsv = """
        ${"\uFEFF"}Date,Weight,Note
        2024-10-09,85.2,
        2025-09-01,90.0,
        2025-09-07,85.8,
        2025-09-08,85.7,
        2025-09-28,84.8,
        2025-09-29,83.8,
        2025-10-16,83.8,
        2025-12-10,85.8,
    """.trimIndent()

    @Test
    fun parseCsv_handlesSwtExportWithBomAndExactWeights() {
        val parsed = WeightTransferHelper.parseCsv(sampleSwtCsv, defaultPerson = "Me", zoneId = utc)
        assertEquals(8, parsed.entries.size)
        assertEquals(0, parsed.skippedRows)
        assertEquals(85.2, parsed.entries.first().weightKg, 0.001)
        assertEquals(85.8, parsed.entries.last().weightKg, 0.001)
        assertTrue(parsed.entries.all { it.personName == "Me" })
    }

    @Test
    fun exportAndParseXlsx_roundTripsEntriesAccurately() {
        val parsed = WeightTransferHelper.parseCsv(sampleSwtCsv, defaultPerson = "Me", zoneId = utc)
        val xlsxBytes = WeightTransferHelper.exportXlsxBytes(parsed.entries, zoneId = utc)
        assertTrue(xlsxBytes.size > 100)

        val reparsed = WeightTransferHelper.parseXlsx(xlsxBytes, defaultPerson = "Me", zoneId = utc)
        assertEquals(8, reparsed.entries.size)
        assertEquals(90.0, reparsed.entries[1].weightKg, 0.001)
        assertEquals(83.8, reparsed.entries[5].weightKg, 0.001)
    }

    @Test
    fun exportAndParseJson_handlesSnapshotAndFullBackupContainer() {
        val parsed = WeightTransferHelper.parseCsv(sampleSwtCsv, defaultPerson = "Me", zoneId = utc)
        val snap = WeightTrackerSnapshot(
            persons = listOf("Me"),
            profiles = listOf(WeightPersonProfile("Me", heightCm = 172.0, goalWeightKg = 78.0)),
            entries = parsed.entries
        )
        val json = WeightTransferHelper.exportJson(snap)
        val wrapped = """{"backupVersion":13,"weightTracker":$json}"""

        val fromWrapped = WeightTransferHelper.parseJson(wrapped, defaultPerson = "Me", zoneId = utc)
        assertEquals(8, fromWrapped.entries.size)
        assertEquals(1, fromWrapped.profiles.size)
        assertEquals(172.0, fromWrapped.profiles.first().heightCm, 0.001)
    }

    @Test
    fun applyImport_addSkipsDuplicatesAndReplaceOverwritesTargetPerson() {
        val parsed = WeightTransferHelper.parseCsv(sampleSwtCsv, defaultPerson = "Me", zoneId = utc)
        val initial = WeightTrackerSnapshot(
            persons = listOf("Me", "Mom"),
            profiles = listOf(WeightPersonProfile("Me"), WeightPersonProfile("Mom")),
            entries = listOf(
                parsed.entries.first(),
                WeightEntry(
                    id = "mom-1",
                    personName = "Mom",
                    dateMillis = parsed.entries.first().dateMillis,
                    weightKg = 62.5
                )
            )
        )

        // ADD mode merges 7 new entries and skips the 1 duplicate
        val (addedSnap, addStats) = WeightTransferHelper.applyImport(
            current = initial,
            incoming = parsed,
            mode = WeightImportMode.ADD,
            targetPerson = "Me",
            zoneId = utc
        )
        assertEquals(7, addStats.importedCount)
        assertEquals(1, addStats.skippedDuplicates)
        assertEquals(9, addedSnap.entries.size) // 8 Me + 1 Mom

        // REPLACE mode wipes all 8 Me entries and replaces with 2 new ones, preserving Mom
        val replacementCsv = "Date,Weight,Note\n2026-01-01,82.4,Fresh start\n2026-01-10,81.9,"
        val replacementParsed = WeightTransferHelper.parseCsv(replacementCsv, defaultPerson = "Me", zoneId = utc)
        val (replacedSnap, replaceStats) = WeightTransferHelper.applyImport(
            current = addedSnap,
            incoming = replacementParsed,
            mode = WeightImportMode.REPLACE,
            targetPerson = "Me",
            zoneId = utc
        )
        assertEquals(8, replaceStats.replacedCount)
        assertEquals(2, replaceStats.importedCount)
        assertEquals(3, replacedSnap.entries.size) // 2 Me + 1 Mom
        assertEquals(1, replacedSnap.entries.count { it.personName == "Mom" })
        assertEquals(2, replacedSnap.entries.count { it.personName == "Me" })
    }

    @Test
    fun computeInsights_calculatesSwingsStreaksAndMonthlySummaries() {
        val parsed = WeightTransferHelper.parseCsv(sampleSwtCsv, defaultPerson = "Me", zoneId = utc)
        val asc = parsed.entries.sortedBy { it.dateMillis }
        val insights = WeightTransferHelper.computeInsights(asc, zoneId = utc)

        assertEquals(8, insights.entryCount)
        assertEquals(7, insights.deltas.size)
        assertEquals(8, insights.movingAvgAsc.size)
        assertNotNull(insights.bestDrop)
        assertEquals(-4.2, insights.bestDrop?.diffKg ?: 0.0, 0.001)
        assertNotNull(insights.worstJump)
        assertEquals(4.8, insights.worstJump?.diffKg ?: 0.0, 0.001)
        assertEquals(4, insights.longestDownStreak) // 90->85.8->85.7->84.8->83.8
        assertEquals(2.0, insights.aboveLowestKg ?: 0.0, 0.001) // 85.8 - 83.8
        assertEquals(4, insights.monthlySummaries.size) // Dec 2025, Oct 2025, Sep 2025, Oct 2024
    }

    @Test
    fun waistCsvXlsxRoundTripAndInsightsComputeDeltasCorrectly() {
        val entries = listOf(
            WeightEntry(id = "a", personName = "Me", dateMillis = 1_700_000_000_000L, weightKg = 88.0, waistCm = 94.0),
            WeightEntry(id = "b", personName = "Me", dateMillis = 1_701_000_000_000L, weightKg = 87.2, waistCm = null),
            WeightEntry(id = "c", personName = "Me", dateMillis = 1_702_000_000_000L, weightKg = 86.4, waistCm = 91.5)
        )
        val csv = WeightTransferHelper.exportCsv(entries, zoneId = utc)
        val parsedCsv = WeightTransferHelper.parseCsv(csv, defaultPerson = "Me", zoneId = utc)
        assertEquals(3, parsedCsv.entries.size)
        assertEquals(94.0, parsedCsv.entries[0].waistCm!!, 0.05)
        assertEquals(null, parsedCsv.entries[1].waistCm)
        assertEquals(91.5, parsedCsv.entries[2].waistCm!!, 0.05)

        val xlsx = WeightTransferHelper.exportXlsxBytes(entries, zoneId = utc)
        val parsedXlsx = WeightTransferHelper.parseXlsx(xlsx, defaultPerson = "Me", zoneId = utc)
        assertEquals(3, parsedXlsx.entries.size)
        assertEquals(94.0, parsedXlsx.entries[0].waistCm!!, 0.05)
        assertEquals(null, parsedXlsx.entries[1].waistCm)
        assertEquals(91.5, parsedXlsx.entries[2].waistCm!!, 0.05)

        val waistInsights = WeightTransferHelper.computeWaistInsights(entries, heightCm = 175.0)
        assertEquals(2, waistInsights.entryCount)
        assertEquals(94.0, waistInsights.startWaistCm!!, 0.01)
        assertEquals(91.5, waistInsights.latestWaistCm!!, 0.01)
        assertEquals(-2.5, waistInsights.totalChangeCm!!, 0.01)
        assertEquals(0.52, waistInsights.waistToHeightRatio!!, 0.01)
        assertEquals(2, waistInsights.deltaRowsDesc.size)
        assertEquals(-2.5, waistInsights.deltaRowsDesc[0].diffCm!!, 0.01)
        assertEquals(null, waistInsights.deltaRowsDesc[1].diffCm)
    }
}
