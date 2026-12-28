package com.ledgekit.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.abs
import kotlin.math.round

enum class WeightImportMode {
    ADD,
    REPLACE
}

data class WeightImportParseResult(
    val entries: List<WeightEntry>,
    val profiles: List<WeightPersonProfile> = emptyList(),
    val skippedRows: Int = 0
)

data class WeightImportApplyStats(
    val importedCount: Int,
    val skippedDuplicates: Int,
    val replacedCount: Int
)

data class WeightSwingPoint(
    val dateMillis: Long,
    val dateLabel: String,
    val diffKg: Double
)

data class WeightMilestone(
    val dateMillis: Long,
    val diffKg: Double
)

data class WeightMonthlySummary(
    val yearMonth: YearMonth,
    val label: String,
    val count: Int,
    val avgKg: Double,
    val minKg: Double,
    val maxKg: Double,
    val netKg: Double
)

data class WeightInsightsSummary(
    val entryCount: Int,
    val weeklyPaceKg: Double?,
    val avgGapDays: Double?,
    val movingAvgAsc: List<Double>,
    val deltas: List<WeightSwingPoint>,
    val bestDrop: WeightMilestone?,
    val worstJump: WeightMilestone?,
    val longestDownStreak: Int,
    val aboveLowestKg: Double?,
    val monthlySummaries: List<WeightMonthlySummary>
)

data class WaistDeltaRow(
    val entryId: String,
    val dateMillis: Long,
    val waistCm: Double,
    val diffCm: Double?,
    val weightKg: Double,
    val note: String
)

data class WaistInsightsSummary(
    val entryCount: Int,
    val startWaistCm: Double?,
    val latestWaistCm: Double?,
    val lowestWaistCm: Double?,
    val totalChangeCm: Double?,
    val waistToHeightRatio: Double?,
    val entriesAsc: List<WeightEntry>,
    val deltaRowsDesc: List<WaistDeltaRow>
)

object WeightTransferHelper {

    private val ISO_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val ALT_DATE_FORMATTERS: List<DateTimeFormatter> = listOf(
        DateTimeFormatter.ofPattern("d/M/yyyy", Locale.US),
        DateTimeFormatter.ofPattern("M/d/yyyy", Locale.US),
        DateTimeFormatter.ofPattern("d-M-yyyy", Locale.US),
        DateTimeFormatter.ofPattern("d MMM yyyy", Locale.US),
        DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US),
        DateTimeFormatter.ofPattern("yyyy/M/d", Locale.US)
    )

    fun parseCsv(
        csvText: String,
        defaultPerson: String = "Me",
        zoneId: ZoneId = ZoneId.systemDefault()
    ): WeightImportParseResult {
        val clean = csvText.removePrefix("\uFEFF").trim()
        if (clean.isEmpty()) return WeightImportParseResult(emptyList())
        val lines = clean.split(Regex("\\r?\\n")).filter { it.isNotBlank() }
        if (lines.size < 2) return WeightImportParseResult(emptyList())

        val headers = splitCsvLine(lines.first()).map { it.trim().lowercase(Locale.US) }
        val dateIdx = headers.indexOfFirst { it.contains("date") }
        val weightIdx = headers.indexOfFirst { it.contains("weight") || it.contains("kg") }
        val noteIdx = headers.indexOfFirst { it.contains("note") || it.contains("comment") }
        val personIdx = headers.indexOfFirst {
            it.contains("person") || it.contains("profile") || it.contains("name")
        }
        val waistIdx = headers.indexOfFirst { it.contains("waist") }
        val waistHeaderIsInches = waistIdx >= 0 &&
            (headers[waistIdx].contains("inch") || headers[waistIdx].contains("(in)")) &&
            !headers[waistIdx].contains("cm")
        if (dateIdx < 0 || weightIdx < 0) {
            return WeightImportParseResult(emptyList(), skippedRows = lines.size - 1)
        }

        val entries = mutableListOf<WeightEntry>()
        var skipped = 0
        for (i in 1 until lines.size) {
            val cols = splitCsvLine(lines[i])
            val rawDate = cols.getOrNull(dateIdx)?.trim().orEmpty()
            val rawWeight = cols.getOrNull(weightIdx)?.trim().orEmpty()
            val dateMillis = parseFlexibleDateMillis(rawDate, zoneId)
            val weightKg = rawWeight.replace(",", "").toDoubleOrNull()
            if (dateMillis == null || weightKg == null || !weightKg.isFinite() || weightKg <= 0.0 || weightKg > 400.0) {
                skipped++
                continue
            }
            val person = if (personIdx >= 0) {
                cols.getOrNull(personIdx)?.trim().orEmpty().ifBlank { defaultPerson }
            } else {
                defaultPerson
            }
            val note = if (noteIdx >= 0) cols.getOrNull(noteIdx)?.trim().orEmpty() else ""
            val waistCm = if (waistIdx >= 0) {
                val rawWaist = cols.getOrNull(waistIdx)?.trim().orEmpty().replace(",", "").toDoubleOrNull()
                val converted = rawWaist?.let { if (waistHeaderIsInches) WeightTrackerStore.inchesToCm(it) else it }
                WeightTrackerStore.normalizeWaistCm(converted)?.let { round2(it) }
            } else {
                null
            }
            entries.add(
                WeightEntry(
                    id = UUID.randomUUID().toString(),
                    personName = person,
                    dateMillis = dateMillis,
                    weightKg = round2(weightKg),
                    note = note,
                    waistCm = waistCm
                )
            )
        }
        return WeightImportParseResult(entries = entries, skippedRows = skipped)
    }

    fun parseXlsx(
        bytes: ByteArray,
        defaultPerson: String = "Me",
        zoneId: ZoneId = ZoneId.systemDefault()
    ): WeightImportParseResult {
        val csv = StatementFileExtractor.parseXlsxBytesToCsv(bytes)
        if (csv.isBlank()) return WeightImportParseResult(emptyList())
        return parseCsv(csv, defaultPerson = defaultPerson, zoneId = zoneId)
    }

    fun parseJson(
        jsonText: String,
        defaultPerson: String = "Me",
        zoneId: ZoneId = ZoneId.systemDefault()
    ): WeightImportParseResult {
        val trimmed = jsonText.removePrefix("\uFEFF").trim()
        if (trimmed.isEmpty()) return WeightImportParseResult(emptyList())

        val entries = mutableListOf<WeightEntry>()
        val profiles = mutableListOf<WeightPersonProfile>()
        var skipped = 0

        if (trimmed.startsWith("[")) {
            val arr = runCatching { JSONArray(trimmed) }.getOrNull()
                ?: return WeightImportParseResult(emptyList())
            skipped += parseJsonEntryArray(arr, defaultPerson, zoneId, entries)
            return WeightImportParseResult(entries = entries, profiles = profiles, skippedRows = skipped)
        }

        val root = runCatching { JSONObject(trimmed) }.getOrNull()
            ?: return WeightImportParseResult(emptyList())
        val container = root.optJSONObject("weightTracker") ?: root

        container.optJSONArray("profiles")?.let { pArr ->
            for (i in 0 until pArr.length()) {
                val po = pArr.optJSONObject(i) ?: continue
                val name = po.optString("name").trim()
                if (name.isNotBlank() && profiles.none { it.name.equals(name, ignoreCase = true) }) {
                    profiles.add(
                        WeightPersonProfile(
                            name = name,
                            heightCm = po.optDouble("heightCm", 0.0).coerceAtLeast(0.0),
                            goalWeightKg = po.optDouble("goalWeightKg", 0.0).coerceAtLeast(0.0),
                            age = po.optInt("age", 0).coerceAtLeast(0),
                            gender = po.optString("gender", "")
                        )
                    )
                }
            }
        }

        val entriesArr = container.optJSONArray("entries")
        if (entriesArr != null) {
            skipped += parseJsonEntryArray(entriesArr, defaultPerson, zoneId, entries)
        }
        return WeightImportParseResult(entries = entries, profiles = profiles, skippedRows = skipped)
    }

    private fun parseJsonEntryArray(
        arr: JSONArray,
        defaultPerson: String,
        zoneId: ZoneId,
        out: MutableList<WeightEntry>
    ): Int {
        var skipped = 0
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i)
            if (o == null) {
                skipped++
                continue
            }
            val weight = when {
                o.has("weightKg") -> o.optDouble("weightKg", Double.NaN)
                o.has("weight") -> o.optDouble("weight", Double.NaN)
                else -> Double.NaN
            }
            val dateMillis = when {
                o.has("dateMillis") && o.optLong("dateMillis", 0L) > 0L -> o.optLong("dateMillis")
                o.has("date") -> parseFlexibleDateMillis(o.optString("date"), zoneId)
                else -> null
            }
            if (dateMillis == null || weight.isNaN() || !weight.isFinite() || weight <= 0.0 || weight > 400.0) {
                skipped++
                continue
            }
            val person = o.optString("personName")
                .ifBlank { o.optString("person") }
                .trim()
                .ifBlank { defaultPerson }
            val rawWaistCm = when {
                o.has("waistCm") && !o.isNull("waistCm") -> o.optDouble("waistCm", Double.NaN)
                o.has("waistIn") && !o.isNull("waistIn") ->
                    WeightTrackerStore.inchesToCm(o.optDouble("waistIn", Double.NaN))
                else -> Double.NaN
            }
            val validWaistCm = WeightTrackerStore.normalizeWaistCm(rawWaistCm)?.let { round2(it) }
            out.add(
                WeightEntry(
                    id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                    personName = person,
                    dateMillis = dateMillis,
                    weightKg = round2(weight),
                    note = o.optString("note", ""),
                    waistCm = validWaistCm
                )
            )
        }
        return skipped
    }

    fun applyImport(
        current: WeightTrackerSnapshot,
        incoming: WeightImportParseResult,
        mode: WeightImportMode,
        targetPerson: String = "Me",
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Pair<WeightTrackerSnapshot, WeightImportApplyStats> {
        val profileMap = linkedMapOf<String, WeightPersonProfile>()
        current.profiles.forEach { p ->
            val clean = p.name.trim()
            if (clean.isNotBlank()) profileMap[clean.lowercase(Locale.US)] = p.copy(name = clean)
        }
        incoming.profiles.forEach { p ->
            val clean = p.name.trim()
            if (clean.isNotBlank()) {
                val key = clean.lowercase(Locale.US)
                if (mode == WeightImportMode.REPLACE || !profileMap.containsKey(key)) {
                    profileMap[key] = p.copy(name = clean)
                }
            }
        }
        incoming.entries.forEach { e ->
            val clean = e.personName.trim().ifBlank { targetPerson }
            val key = clean.lowercase(Locale.US)
            if (!profileMap.containsKey(key)) {
                profileMap[key] = WeightPersonProfile(name = clean)
            }
        }

        val normalizedIncoming = incoming.entries.map { e ->
            val clean = e.personName.trim().ifBlank { targetPerson }
            val canonical = profileMap[clean.lowercase(Locale.US)]?.name ?: clean
            e.copy(personName = canonical, weightKg = round2(e.weightKg))
        }

        val finalEntries: List<WeightEntry>
        val stats: WeightImportApplyStats

        if (mode == WeightImportMode.REPLACE) {
            val targetKeys = buildSet {
                add(targetPerson.trim().lowercase(Locale.US))
                normalizedIncoming.forEach { add(it.personName.lowercase(Locale.US)) }
            }
            val preserved = current.entries.filterNot { it.personName.lowercase(Locale.US) in targetKeys }
            val replacedCount = current.entries.size - preserved.size
            finalEntries = (preserved + normalizedIncoming).sortedByDescending { it.dateMillis }
            stats = WeightImportApplyStats(
                importedCount = normalizedIncoming.size,
                skippedDuplicates = 0,
                replacedCount = replacedCount
            )
        } else {
            val existingKeys = current.entries.map { entryDedupKey(it, zoneId) }.toMutableSet()
            val added = mutableListOf<WeightEntry>()
            var skippedDups = 0
            for (item in normalizedIncoming) {
                val key = entryDedupKey(item, zoneId)
                if (existingKeys.add(key)) {
                    added.add(item)
                } else {
                    skippedDups++
                }
            }
            finalEntries = (current.entries + added).sortedByDescending { it.dateMillis }
            stats = WeightImportApplyStats(
                importedCount = added.size,
                skippedDuplicates = skippedDups,
                replacedCount = 0
            )
        }

        val profiles = profileMap.values.toList().ifEmpty { listOf(WeightPersonProfile("Me")) }
        val nextSnapshot = WeightTrackerSnapshot(
            persons = profiles.map { it.name },
            profiles = profiles,
            entries = finalEntries
        )
        return nextSnapshot to stats
    }

    fun exportCsv(
        entries: List<WeightEntry>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val sb = StringBuilder()
        sb.append("Date,Person,Weight,Note,Waist (cm)\n")
        entries.sortedBy { it.dateMillis }.forEach { e ->
            val dateStr = Instant.ofEpochMilli(e.dateMillis).atZone(zoneId).toLocalDate().format(ISO_DATE_FMT)
            val weightStr = Money.formatNumber(e.weightKg, maxDecimals = 2, grouped = false)
            val waistStr = WeightTrackerStore.normalizeWaistCm(e.waistCm)
                ?.let { Money.formatNumber(it, maxDecimals = 1, grouped = false) }
                .orEmpty()
            sb.append(csvEscape(dateStr)).append(',')
                .append(csvEscape(e.personName)).append(',')
                .append(weightStr).append(',')
                .append(csvEscape(e.note)).append(',')
                .append(waistStr).append('\n')
        }
        return sb.toString()
    }

    fun exportJson(snapshot: WeightTrackerSnapshot): String =
        WeightTrackerStore.serializeSnapshotJson(snapshot)

    /**
     * Generates a valid minimal OpenXML (.xlsx) workbook with columns Date, Person, Weight, Note.
     * Compatible with Excel, Google Sheets, and [parseXlsx].
     */
    fun exportXlsxBytes(
        entries: List<WeightEntry>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ByteArray {
        val sorted = entries.sortedBy { it.dateMillis }
        val sheetXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
            append("""<row r="1">""")
            append(inlineStrCell("A1", "Date"))
            append(inlineStrCell("B1", "Person"))
            append(inlineStrCell("C1", "Weight"))
            append(inlineStrCell("D1", "Note"))
            append(inlineStrCell("E1", "Waist (cm)"))
            append("</row>")
            sorted.forEachIndexed { idx, e ->
                val r = idx + 2
                val dateStr = Instant.ofEpochMilli(e.dateMillis).atZone(zoneId).toLocalDate().format(ISO_DATE_FMT)
                val weightStr = Money.formatNumber(e.weightKg, maxDecimals = 2, grouped = false)
                val validWaist = WeightTrackerStore.normalizeWaistCm(e.waistCm)
                append("""<row r="$r">""")
                append(inlineStrCell("A$r", dateStr))
                append(inlineStrCell("B$r", e.personName))
                append("""<c r="C$r"><v>$weightStr</v></c>""")
                append(inlineStrCell("D$r", e.note))
                if (validWaist != null) {
                    val waistStr = Money.formatNumber(validWaist, maxDecimals = 1, grouped = false)
                    append("""<c r="E$r"><v>$waistStr</v></c>""")
                }
                append("</row>")
            }
            append("</sheetData></worksheet>")
        }

        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
</Types>"""

        val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

        val workbookXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets><sheet name="MyWeight" sheetId="1" r:id="rId1"/></sheets>
</workbook>"""

        val wbRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
</Relationships>"""

        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zos ->
            writeZipEntry(zos, "[Content_Types].xml", contentTypes)
            writeZipEntry(zos, "_rels/.rels", rootRels)
            writeZipEntry(zos, "xl/workbook.xml", workbookXml)
            writeZipEntry(zos, "xl/_rels/workbook.xml.rels", wbRels)
            writeZipEntry(zos, "xl/worksheets/sheet1.xml", sheetXml)
        }
        return bos.toByteArray()
    }

    fun computeInsights(
        entriesAsc: List<WeightEntry>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): WeightInsightsSummary {
        if (entriesAsc.isEmpty()) {
            return WeightInsightsSummary(
                entryCount = 0,
                weeklyPaceKg = null,
                avgGapDays = null,
                movingAvgAsc = emptyList(),
                deltas = emptyList(),
                bestDrop = null,
                worstJump = null,
                longestDownStreak = 0,
                aboveLowestKg = null,
                monthlySummaries = emptyList()
            )
        }

        val movingAvg = entriesAsc.indices.map { i ->
            val from = (i - 2).coerceAtLeast(0)
            var sum = 0.0
            for (j in from..i) sum += entriesAsc[j].weightKg
            round2(sum / (i - from + 1))
        }

        val deltas = mutableListOf<WeightSwingPoint>()
        var totalGapDays = 0L
        var bestDrop: WeightMilestone? = null
        var worstJump: WeightMilestone? = null
        var downStreak = 0
        var longestDownStreak = 0

        for (i in 1 until entriesAsc.size) {
            val prev = entriesAsc[i - 1]
            val cur = entriesAsc[i]
            val diff = round2(cur.weightKg - prev.weightKg)
            val gapDays = ((cur.dateMillis - prev.dateMillis) / 86_400_000L).coerceAtLeast(0L)
            totalGapDays += gapDays
            deltas.add(
                WeightSwingPoint(
                    dateMillis = cur.dateMillis,
                    dateLabel = DateTimeFormatters.formatDayMonth(cur.dateMillis, zoneId),
                    diffKg = diff
                )
            )
            if (diff < 0.0) {
                downStreak++
                if (downStreak > longestDownStreak) longestDownStreak = downStreak
                if (bestDrop == null || diff < bestDrop.diffKg) {
                    bestDrop = WeightMilestone(cur.dateMillis, diff)
                }
            } else {
                downStreak = 0
                if (diff > 0.0 && (worstJump == null || diff > worstJump.diffKg)) {
                    worstJump = WeightMilestone(cur.dateMillis, diff)
                }
            }
        }

        val spanDays = ((entriesAsc.last().dateMillis - entriesAsc.first().dateMillis) / 86_400_000L)
            .coerceAtLeast(1L)
        val weeklyPaceKg = if (entriesAsc.size >= 2) {
            val net = entriesAsc.last().weightKg - entriesAsc.first().weightKg
            round2(net / (spanDays.toDouble() / 7.0))
        } else {
            null
        }
        val avgGapDays = if (entriesAsc.size >= 2) {
            round2(totalGapDays.toDouble() / (entriesAsc.size - 1))
        } else {
            null
        }

        val minWeight = entriesAsc.minOf { it.weightKg }
        val aboveLowestKg = round2(entriesAsc.last().weightKg - minWeight)

        val monthGroups = linkedMapOf<YearMonth, MutableList<WeightEntry>>()
        entriesAsc.forEach { e ->
            val ym = YearMonth.from(Instant.ofEpochMilli(e.dateMillis).atZone(zoneId).toLocalDate())
            monthGroups.getOrPut(ym) { mutableListOf() }.add(e)
        }
        val monthlySummaries = monthGroups.entries.map { (ym, list) ->
            val monthShort = ym.month.getDisplayName(TextStyle.SHORT, Locale.US)
            WeightMonthlySummary(
                yearMonth = ym,
                label = "$monthShort ${ym.year}",
                count = list.size,
                avgKg = round2(list.map { it.weightKg }.average()),
                minKg = round2(list.minOf { it.weightKg }),
                maxKg = round2(list.maxOf { it.weightKg }),
                netKg = round2(list.last().weightKg - list.first().weightKg)
            )
        }.reversed()

        return WeightInsightsSummary(
            entryCount = entriesAsc.size,
            weeklyPaceKg = weeklyPaceKg,
            avgGapDays = avgGapDays,
            movingAvgAsc = movingAvg,
            deltas = deltas,
            bestDrop = bestDrop,
            worstJump = worstJump,
            longestDownStreak = longestDownStreak,
            aboveLowestKg = aboveLowestKg,
            monthlySummaries = monthlySummaries
        )
    }

    fun computeWaistInsights(
        entriesAsc: List<WeightEntry>,
        heightCm: Double = 0.0
    ): WaistInsightsSummary {
        val waistAsc = entriesAsc
            .filter { WeightTrackerStore.normalizeWaistCm(it.waistCm) != null }
            .sortedBy { it.dateMillis }
        if (waistAsc.isEmpty()) {
            return WaistInsightsSummary(
                entryCount = 0,
                startWaistCm = null,
                latestWaistCm = null,
                lowestWaistCm = null,
                totalChangeCm = null,
                waistToHeightRatio = null,
                entriesAsc = emptyList(),
                deltaRowsDesc = emptyList()
            )
        }
        val start = waistAsc.first().waistCm!!
        val latest = waistAsc.last().waistCm!!
        val lowest = waistAsc.minOf { it.waistCm!! }
        val totalChange = if (waistAsc.size >= 2) round2(latest - start) else 0.0
        val whtr = WeightTrackerStore.computeWaistToHeightRatio(latest, heightCm)?.let { round2(it) }
        val rowsAsc = waistAsc.mapIndexed { idx, entry ->
            val cm = entry.waistCm!!
            val diff = if (idx > 0) round2(cm - waistAsc[idx - 1].waistCm!!) else null
            WaistDeltaRow(
                entryId = entry.id,
                dateMillis = entry.dateMillis,
                waistCm = cm,
                diffCm = diff,
                weightKg = entry.weightKg,
                note = entry.note
            )
        }
        return WaistInsightsSummary(
            entryCount = waistAsc.size,
            startWaistCm = round2(start),
            latestWaistCm = round2(latest),
            lowestWaistCm = round2(lowest),
            totalChangeCm = totalChange,
            waistToHeightRatio = whtr,
            entriesAsc = waistAsc,
            deltaRowsDesc = rowsAsc.reversed()
        )
    }

    internal fun parseFlexibleDateMillis(raw: String, zoneId: ZoneId = ZoneId.systemDefault()): Long? {
        val s = raw.trim()
        if (s.isEmpty()) return null
        // Excel serial date (days since 1899-12-30)
        val serial = s.toDoubleOrNull()
        if (serial != null && serial > 25_000.0 && serial < 65_000.0) {
            val days = serial.toLong()
            val localDate = LocalDate.of(1899, 12, 30).plusDays(days)
            return localDate.atTime(9, 0).atZone(zoneId).toInstant().toEpochMilli()
        }
        val datePart = if (s.length >= 10 && s[4] == '-' && s[7] == '-') s.substring(0, 10) else s
        runCatching { LocalDate.parse(datePart, ISO_DATE_FMT) }.getOrNull()?.let { ld ->
            return ld.atTime(9, 0).atZone(zoneId).toInstant().toEpochMilli()
        }
        for (fmt in ALT_DATE_FORMATTERS) {
            runCatching { LocalDate.parse(s, fmt) }.getOrNull()?.let { ld ->
                return ld.atTime(9, 0).atZone(zoneId).toInstant().toEpochMilli()
            }
        }
        return null
    }

    private fun entryDedupKey(entry: WeightEntry, zoneId: ZoneId): String {
        val date = Instant.ofEpochMilli(entry.dateMillis).atZone(zoneId).toLocalDate().format(ISO_DATE_FMT)
        val wTenths = round(entry.weightKg * 100.0).toLong()
        return "${entry.personName.trim().lowercase(Locale.US)}|$date|$wTenths"
    }

    private fun splitCsvLine(line: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                    cur.append('"')
                    i++
                }
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    out.add(cur.toString())
                    cur.setLength(0)
                }
                else -> cur.append(ch)
            }
            i++
        }
        out.add(cur.toString())
        return out
    }

    private fun csvEscape(value: String): String {
        val needsQuote = value.contains(',') || value.contains('"') || value.contains('\n')
        return if (needsQuote) "\"${value.replace("\"", "\"\"")}\"" else value
    }

    private fun inlineStrCell(ref: String, value: String): String {
        val escaped = value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
        return """<c r="$ref" t="inlineStr"><is><t>$escaped</t></is></c>"""
    }

    private fun writeZipEntry(zos: ZipOutputStream, path: String, content: String) {
        zos.putNextEntry(ZipEntry(path))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }

    private fun round2(value: Double): Double {
        val r = round(value * 100.0) / 100.0
        return if (abs(r) < 0.005) 0.0 else r
    }
}
