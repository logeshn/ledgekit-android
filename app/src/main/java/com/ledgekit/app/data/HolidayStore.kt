package com.ledgekit.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

enum class HolidayType(val id: String, val label: String) {
    OFFICIAL("official", "Official"),
    OPTIONAL("optional", "Optional");

    companion object {
        fun fromId(raw: String?): HolidayType =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: OFFICIAL
    }
}

data class HolidayEntry(
    val id: String = UUID.randomUUID().toString(),
    val dateIso: String,
    val name: String,
    val type: HolidayType = HolidayType.OFFICIAL,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class LeaveBoostSuggestion(
    val id: String,
    val holiday: HolidayEntry,
    val leaveDatesIso: List<String>,
    val leavesNeeded: Int,
    val totalDaysOff: Int,
    val startDateIso: String,
    val endDateIso: String,
    val tip: String
)

data class HolidayPlannerState(
    val holidays: List<HolidayEntry> = emptyList(),
    val leaveBalance: Int = DEFAULT_LEAVE_BALANCE,
    val appliedBoostIds: Set<String> = emptySet()
) {
    companion object {
        const val DEFAULT_LEAVE_BALANCE = 18
    }
}

object HolidayStore {
    const val PREFS_NAME = "ledgekit_holiday_planner_v1"
    private const val KEY_HOLIDAYS_JSON = "holidays_json"
    private const val KEY_LEAVE_BALANCE = "leave_balance"
    private const val KEY_APPLIED_BOOSTS_JSON = "applied_boosts_json"
    private const val MIN_LEAVE_BALANCE = 1
    private const val MAX_LEAVE_BALANCE = 60
    private const val FOUR_DAY_BREAK = 4
    private const val FIVE_DAY_BREAK = 5
    private const val BRIDGE_TWO_LEAVES = 2
    private const val DAYS_TO_SUNDAY_FROM_THU = 3L
    private const val DAYS_BACK_TO_SATURDAY_FROM_TUE = 3L
    private const val DAYS_TO_SUNDAY_FROM_WED = 4L

    private val ISO_FMT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val SHORT_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.US)
    private val FULL_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.US)
    private val MONTH_YEAR_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)

    private val ISO_REGEX = Regex("""\b(20\d{2})-(\d{1,2})-(\d{1,2})\b""")
    private val DMY_REGEX = Regex("""\b(\d{1,2})[/.-](\d{1,2})[/.-](20\d{2})\b""")
    private val DAY_MONTH_REGEX = Regex(
        """\b(\d{1,2})(?:st|nd|rd|th)?\s+(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)(?:[,\s]+(20\d{2}))?\b""",
        RegexOption.IGNORE_CASE
    )
    private val MONTH_DAY_REGEX = Regex(
        """\b(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\.?\s+(\d{1,2})(?:st|nd|rd|th)?(?:[,\s]+(20\d{2}))?\b""",
        RegexOption.IGNORE_CASE
    )
    private val WEEKDAY_CLEANUP_REGEX = Regex(
        """(?<!good\s)(?<!palm\s)(?<!easter\s)(?<!ash\s)(?<!maundy\s)\b(monday|tuesday|wednesday|thursday|friday|saturday|sunday|mon|tue|tues|wed|thu|thur|thurs|fri|sat|sun)\b""",
        RegexOption.IGNORE_CASE
    )
    private val LEADING_SERIAL_REGEX = Regex("""^\s*\d{1,2}[.)]\s*""")
    private val OPTIONAL_HINT_REGEX = Regex("""\b(optional|restricted|rh|floating)\b""", RegexOption.IGNORE_CASE)

    fun loadState(context: Context): HolidayPlannerState {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val holidays = sortHolidays(parseHolidaysJson(prefs.getString(KEY_HOLIDAYS_JSON, null)))
        val balance = prefs.getInt(KEY_LEAVE_BALANCE, HolidayPlannerState.DEFAULT_LEAVE_BALANCE)
            .coerceIn(MIN_LEAVE_BALANCE, MAX_LEAVE_BALANCE)
        val applied = parseStringSetJson(prefs.getString(KEY_APPLIED_BOOSTS_JSON, null))
        return HolidayPlannerState(
            holidays = holidays,
            leaveBalance = balance,
            appliedBoostIds = applied
        )
    }

    fun addOrUpdateHoliday(context: Context, entry: HolidayEntry): HolidayPlannerState {
        val current = loadState(context)
        val cleaned = entry.copy(
            dateIso = normalizeIsoDate(entry.dateIso),
            name = entry.name.trim()
        )
        if (cleaned.name.isEmpty()) return current
        val updated = sortHolidays(
            current.holidays.filterNot { it.id == cleaned.id || it.dateIso == cleaned.dateIso } + cleaned
        )
        saveHolidays(context, updated)
        return current.copy(holidays = updated)
    }

    fun importHolidays(context: Context, entries: List<HolidayEntry>): HolidayPlannerState {
        val current = loadState(context)
        val existingDates = current.holidays.map { it.dateIso }.toMutableSet()
        val additions = mutableListOf<HolidayEntry>()
        for (item in entries) {
            val dateIso = normalizeIsoDate(item.dateIso)
            val name = item.name.trim()
            if (name.isNotEmpty() && existingDates.add(dateIso)) {
                additions.add(item.copy(dateIso = dateIso, name = name))
            }
        }
        if (additions.isEmpty()) return current
        val updated = sortHolidays(current.holidays + additions)
        saveHolidays(context, updated)
        return current.copy(holidays = updated)
    }

    fun deleteHoliday(context: Context, holidayId: String): HolidayPlannerState {
        val current = loadState(context)
        val updated = current.holidays.filterNot { it.id == holidayId }
        saveHolidays(context, updated)
        return current.copy(holidays = updated)
    }

    fun setLeaveBalance(context: Context, balance: Int): HolidayPlannerState {
        val clamped = balance.coerceIn(MIN_LEAVE_BALANCE, MAX_LEAVE_BALANCE)
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_LEAVE_BALANCE, clamped)
            .apply()
        return loadState(context)
    }

    fun toggleAppliedBoost(context: Context, boostId: String): HolidayPlannerState {
        val current = loadState(context)
        val next = current.appliedBoostIds.toMutableSet()
        if (!next.add(boostId)) {
            next.remove(boostId)
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_APPLIED_BOOSTS_JSON, serializeStringSetJson(next))
            .apply()
        return current.copy(appliedBoostIds = next)
    }

    fun computeLeaveBoosts(holidays: List<HolidayEntry>): List<LeaveBoostSuggestion> {
        val allDates = holidays.map { it.dateIso }.toSet()
        val seenLeaveDates = mutableSetOf<String>()
        val results = mutableListOf<LeaveBoostSuggestion>()

        holidays
            .filter { it.type == HolidayType.OFFICIAL }
            .sortedBy { it.dateIso }
            .forEach { holiday ->
                val date = parseLocalDate(holiday.dateIso) ?: return@forEach
                val suggestion = buildBoostForHoliday(holiday, date, allDates, seenLeaveDates)
                if (suggestion != null) {
                    results.add(suggestion)
                }
            }
        return results
    }

    fun appliedLeaveDateMap(
        holidays: List<HolidayEntry>,
        appliedBoostIds: Set<String>
    ): Map<String, LeaveBoostSuggestion> {
        val map = mutableMapOf<String, LeaveBoostSuggestion>()
        computeLeaveBoosts(holidays)
            .filter { it.id in appliedBoostIds }
            .forEach { boost ->
                boost.leaveDatesIso.forEach { leaveIso -> map[leaveIso] = boost }
            }
        return map
    }

    fun parseHolidayLinesFromOcrText(
        rawText: String,
        defaultYear: Int = LocalDate.now().year
    ): List<HolidayEntry> {
        val seenDates = mutableSetOf<String>()
        val results = mutableListOf<HolidayEntry>()
        rawText
            .lineSequence()
            .map { it.trim() }
            .filter { it.length >= 4 }
            .forEach { line ->
                val parsed = parseSingleOcrLine(line, defaultYear) ?: return@forEach
                if (seenDates.add(parsed.dateIso)) {
                    results.add(parsed)
                }
            }
        return sortHolidays(results)
    }

    fun sample2027Holidays(): List<HolidayEntry> = listOf(
        HolidayEntry(dateIso = "2027-01-01", name = "New Year's Day", type = HolidayType.OFFICIAL),
        HolidayEntry(dateIso = "2027-01-14", name = "Pongal", type = HolidayType.OFFICIAL),
        HolidayEntry(dateIso = "2027-01-26", name = "Republic Day", type = HolidayType.OFFICIAL),
        HolidayEntry(dateIso = "2027-03-26", name = "Good Friday", type = HolidayType.OFFICIAL),
        HolidayEntry(dateIso = "2027-04-14", name = "Tamil New Year", type = HolidayType.OFFICIAL),
        HolidayEntry(dateIso = "2027-05-01", name = "May Day", type = HolidayType.OPTIONAL),
        HolidayEntry(dateIso = "2027-08-15", name = "Independence Day", type = HolidayType.OFFICIAL),
        HolidayEntry(dateIso = "2027-09-02", name = "Vinayaka Chaturthi", type = HolidayType.OFFICIAL),
        HolidayEntry(dateIso = "2027-10-02", name = "Gandhi Jayanti", type = HolidayType.OFFICIAL),
        HolidayEntry(dateIso = "2027-10-19", name = "Ayudha Pooja", type = HolidayType.OFFICIAL),
        HolidayEntry(dateIso = "2027-10-28", name = "Diwali", type = HolidayType.OFFICIAL),
        HolidayEntry(dateIso = "2027-12-25", name = "Christmas", type = HolidayType.OFFICIAL)
    )

    fun formatShortDate(dateIso: String): String =
        parseLocalDate(dateIso)?.format(SHORT_DATE_FMT) ?: dateIso

    fun formatFullDate(dateIso: String): String =
        parseLocalDate(dateIso)?.format(FULL_DATE_FMT) ?: dateIso

    fun formatMonthYear(year: Int, monthZeroBased: Int): String =
        LocalDate.of(year, monthZeroBased + 1, 1).format(MONTH_YEAR_FMT)

    fun parseHolidaysJson(raw: String?): List<HolidayEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val dateIso = obj.optString("dateIso").trim()
                    val name = obj.optString("name").trim()
                    if (dateIso.isEmpty() || name.isEmpty()) continue
                    add(
                        HolidayEntry(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            dateIso = dateIso,
                            name = name,
                            type = HolidayType.fromId(obj.optString("type")),
                            createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun serializeHolidaysJson(entries: List<HolidayEntry>): String {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("dateIso", e.dateIso)
                    put("name", e.name)
                    put("type", e.type.id)
                    put("createdAtMs", e.createdAtMs)
                }
            )
        }
        return arr.toString()
    }

    private fun buildBoostForHoliday(
        holiday: HolidayEntry,
        date: LocalDate,
        allDates: Set<String>,
        seenLeaveDates: MutableSet<String>
    ): LeaveBoostSuggestion? {
        return when (date.dayOfWeek) {
            DayOfWeek.THURSDAY -> {
                val fri = date.plusDays(1)
                val friIso = fri.format(ISO_FMT)
                if (friIso in allDates || !seenLeaveDates.add(friIso)) return null
                val sun = date.plusDays(DAYS_TO_SUNDAY_FROM_THU)
                LeaveBoostSuggestion(
                    id = "boost_${holiday.dateIso}",
                    holiday = holiday,
                    leaveDatesIso = listOf(friIso),
                    leavesNeeded = 1,
                    totalDaysOff = FOUR_DAY_BREAK,
                    startDateIso = holiday.dateIso,
                    endDateIso = sun.format(ISO_FMT),
                    tip = "Take Fri (${fri.format(SHORT_DATE_FMT)}) off after ${holiday.name}"
                )
            }
            DayOfWeek.TUESDAY -> {
                val mon = date.minusDays(1)
                val monIso = mon.format(ISO_FMT)
                if (monIso in allDates || !seenLeaveDates.add(monIso)) return null
                val sat = date.minusDays(DAYS_BACK_TO_SATURDAY_FROM_TUE)
                LeaveBoostSuggestion(
                    id = "boost_${holiday.dateIso}",
                    holiday = holiday,
                    leaveDatesIso = listOf(monIso),
                    leavesNeeded = 1,
                    totalDaysOff = FOUR_DAY_BREAK,
                    startDateIso = sat.format(ISO_FMT),
                    endDateIso = holiday.dateIso,
                    tip = "Take Mon (${mon.format(SHORT_DATE_FMT)}) off before ${holiday.name}"
                )
            }
            DayOfWeek.WEDNESDAY -> {
                val thu = date.plusDays(1)
                val fri = date.plusDays(2)
                val thuIso = thu.format(ISO_FMT)
                val friIso = fri.format(ISO_FMT)
                if (thuIso in allDates || friIso in allDates) return null
                if (!seenLeaveDates.add(thuIso)) return null
                seenLeaveDates.add(friIso)
                val sun = date.plusDays(DAYS_TO_SUNDAY_FROM_WED)
                LeaveBoostSuggestion(
                    id = "boost_${holiday.dateIso}",
                    holiday = holiday,
                    leaveDatesIso = listOf(thuIso, friIso),
                    leavesNeeded = BRIDGE_TWO_LEAVES,
                    totalDaysOff = FIVE_DAY_BREAK,
                    startDateIso = holiday.dateIso,
                    endDateIso = sun.format(ISO_FMT),
                    tip = "Take Thu–Fri (${thu.format(SHORT_DATE_FMT)}–${fri.dayOfMonth}) off after ${holiday.name}"
                )
            }
            else -> null
        }
    }

    private fun parseSingleOcrLine(line: String, defaultYear: Int): HolidayEntry? {
        val cleanedLine = LEADING_SERIAL_REGEX.replace(line, "").trim()
        val matchResult = extractDateFromLine(cleanedLine, defaultYear) ?: return null
        val (date, matchedRange) = matchResult
        val rawRemainder = cleanedLine.removeRange(matchedRange)
        val isOptional = OPTIONAL_HINT_REGEX.containsMatchIn(cleanedLine)
        val cleanName = WEEKDAY_CLEANUP_REGEX.replace(rawRemainder, " ")
            .replace(Regex("""[|•·:\-–—]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', ',', '.', '-', '(', ')')
        if (cleanName.length < 2) return null
        return HolidayEntry(
            dateIso = date.format(ISO_FMT),
            name = cleanName,
            type = if (isOptional) HolidayType.OPTIONAL else HolidayType.OFFICIAL
        )
    }

    private fun extractDateFromLine(line: String, defaultYear: Int): Pair<LocalDate, IntRange>? {
        ISO_REGEX.find(line)?.let { m ->
            val dt = safeLocalDate(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
            if (dt != null) return dt to m.range
        }
        DMY_REGEX.find(line)?.let { m ->
            val dt = safeLocalDate(m.groupValues[3].toInt(), m.groupValues[2].toInt(), m.groupValues[1].toInt())
            if (dt != null) return dt to m.range
        }
        DAY_MONTH_REGEX.find(line)?.let { m ->
            val day = m.groupValues[1].toIntOrNull() ?: return@let
            val month = parseMonthToken(m.groupValues[2]) ?: return@let
            val year = m.groupValues[3].toIntOrNull() ?: defaultYear
            val dt = safeLocalDate(year, month.value, day)
            if (dt != null) return dt to m.range
        }
        MONTH_DAY_REGEX.find(line)?.let { m ->
            val month = parseMonthToken(m.groupValues[1]) ?: return@let
            val day = m.groupValues[2].toIntOrNull() ?: return@let
            val year = m.groupValues[3].toIntOrNull() ?: defaultYear
            val dt = safeLocalDate(year, month.value, day)
            if (dt != null) return dt to m.range
        }
        return null
    }

    private fun parseMonthToken(token: String): Month? = when (token.lowercase(Locale.US).take(3)) {
        "jan" -> Month.JANUARY
        "feb" -> Month.FEBRUARY
        "mar" -> Month.MARCH
        "apr" -> Month.APRIL
        "may" -> Month.MAY
        "jun" -> Month.JUNE
        "jul" -> Month.JULY
        "aug" -> Month.AUGUST
        "sep" -> Month.SEPTEMBER
        "oct" -> Month.OCTOBER
        "nov" -> Month.NOVEMBER
        "dec" -> Month.DECEMBER
        else -> null
    }

    private fun safeLocalDate(year: Int, month: Int, day: Int): LocalDate? =
        runCatching { LocalDate.of(year, month, day) }.getOrNull()

    private fun parseLocalDate(iso: String): LocalDate? =
        runCatching { LocalDate.parse(iso.trim(), ISO_FMT) }.getOrNull()

    private fun normalizeIsoDate(raw: String): String =
        parseLocalDate(raw)?.format(ISO_FMT) ?: LocalDate.now().format(ISO_FMT)

    private fun sortHolidays(entries: List<HolidayEntry>): List<HolidayEntry> =
        entries.sortedBy { it.dateIso }

    private fun saveHolidays(context: Context, entries: List<HolidayEntry>) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_HOLIDAYS_JSON, serializeHolidaysJson(entries))
            .apply()
    }

    private fun parseStringSetJson(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        return runCatching {
            val arr = JSONArray(raw)
            buildSet(arr.length()) {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i).trim()
                    if (v.isNotEmpty()) add(v)
                }
            }
        }.getOrDefault(emptySet())
    }

    private fun serializeStringSetJson(values: Set<String>): String {
        val arr = JSONArray()
        values.sorted().forEach { arr.put(it) }
        return arr.toString()
    }
}
