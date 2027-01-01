package com.ledgekit.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.Year
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID

enum class MemoryCategory(
    val id: String,
    val label: String,
    val pluralLabel: String,
    val emoji: String
) {
    MOVIE("movie", "Movie", "Movies", "🎬"),
    PLACE("place", "Place", "Places", "📍"),
    BIRTHDAY("birthday", "Birthday", "Birthdays", "🎂"),
    MOMENT("moment", "Moment", "Moments", "✨");

    companion object {
        fun fromId(raw: String?): MemoryCategory =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: MOMENT
    }
}

data class MemoryEntry(
    val id: String = UUID.randomUUID().toString(),
    val category: MemoryCategory = MemoryCategory.MOMENT,
    val title: String,
    val dateIso: String,
    val subtitle: String = "",
    val rating: Int = 0,
    val repeatYearly: Boolean = false,
    val costInr: Int? = null,
    val notes: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
)

data class UpcomingBirthday(
    val entry: MemoryEntry,
    val daysUntil: Int,
    val nextDate: LocalDate
)

object MemoriesStore {
    const val PREFS_NAME = "ledgekit_memories_v1"
    private const val KEY_MEMORIES_JSON = "memories_json"
    private const val MAX_RATING = 5

    private val ISO_FORMATTER: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val MONTH_YEAR_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)
    private val SHORT_DATE_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MMM d", Locale.US)
    private val FULL_DATE_FORMATTER: DateTimeFormatter =
        DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.US)

    fun loadMemories(context: Context): List<MemoryEntry> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_MEMORIES_JSON, null)
        return sortMemories(parseMemories(raw))
    }

    fun saveMemory(context: Context, entry: MemoryEntry): List<MemoryEntry> {
        val cleaned = entry.copy(
            title = entry.title.trim(),
            subtitle = entry.subtitle.trim(),
            notes = entry.notes.trim(),
            rating = entry.rating.coerceIn(0, MAX_RATING),
            costInr = entry.costInr?.takeIf { it > 0 }
        )
        val current = loadMemories(context).toMutableList()
        val idx = current.indexOfFirst { it.id == cleaned.id }
        if (idx >= 0) {
            current[idx] = cleaned
        } else {
            current.add(cleaned)
        }
        val sorted = sortMemories(current)
        persistMemories(context, sorted)
        return sorted
    }

    fun deleteMemory(context: Context, id: String): List<MemoryEntry> {
        val updated = sortMemories(loadMemories(context).filterNot { it.id == id })
        persistMemories(context, updated)
        return updated
    }

    private fun persistMemories(context: Context, items: List<MemoryEntry>) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MEMORIES_JSON, serializeMemories(items))
            .apply()
    }

    fun sortMemories(items: List<MemoryEntry>): List<MemoryEntry> =
        items.sortedWith(
            compareByDescending<MemoryEntry> { it.dateIso }
                .thenByDescending { it.createdAtMs }
        )

    fun serializeMemories(items: List<MemoryEntry>): String {
        val arr = JSONArray()
        items.forEach { item ->
            val obj = JSONObject()
            obj.put("id", item.id)
            obj.put("category", item.category.id)
            obj.put("title", item.title)
            obj.put("dateIso", item.dateIso)
            obj.put("subtitle", item.subtitle)
            obj.put("rating", item.rating)
            obj.put("repeatYearly", item.repeatYearly)
            if (item.costInr != null && item.costInr > 0) {
                obj.put("costInr", item.costInr)
            }
            obj.put("notes", item.notes)
            obj.put("createdAtMs", item.createdAtMs)
            arr.put(obj)
        }
        return arr.toString()
    }

    fun parseMemories(raw: String?): List<MemoryEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val result = mutableListOf<MemoryEntry>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val title = obj.optString("title").trim()
            val dateIso = obj.optString("dateIso").trim()
            if (title.isEmpty() || parseLocalDate(dateIso) == null) continue
            val id = obj.optString("id").trim().ifEmpty { UUID.randomUUID().toString() }
            val cost = if (obj.has("costInr") && !obj.isNull("costInr")) {
                obj.optInt("costInr", 0).takeIf { it > 0 }
            } else {
                null
            }
            result.add(
                MemoryEntry(
                    id = id,
                    category = MemoryCategory.fromId(obj.optString("category")),
                    title = title,
                    dateIso = dateIso,
                    subtitle = obj.optString("subtitle").trim(),
                    rating = obj.optInt("rating", 0).coerceIn(0, MAX_RATING),
                    repeatYearly = obj.optBoolean("repeatYearly", false),
                    costInr = cost,
                    notes = obj.optString("notes").trim(),
                    createdAtMs = obj.optLong("createdAtMs", 0L)
                )
            )
        }
        return result
    }

    fun parseLocalDate(dateIso: String?): LocalDate? {
        if (dateIso.isNullOrBlank()) return null
        return runCatching { LocalDate.parse(dateIso.trim(), ISO_FORMATTER) }.getOrNull()
    }

    fun formatIsoDate(date: LocalDate): String = date.format(ISO_FORMATTER)

    fun formatMonthYear(date: LocalDate): String = date.format(MONTH_YEAR_FORMATTER)

    fun formatShortDate(dateIso: String): String =
        parseLocalDate(dateIso)?.format(SHORT_DATE_FORMATTER) ?: dateIso

    fun formatFullDate(dateIso: String): String =
        parseLocalDate(dateIso)?.format(FULL_DATE_FORMATTER) ?: dateIso

    fun nextOccurrenceDate(dateIso: String, today: LocalDate = LocalDate.now()): LocalDate? {
        val base = parseLocalDate(dateIso) ?: return null
        val thisYearDate = safeDateInYear(today.year, base.monthValue, base.dayOfMonth)
        return if (!thisYearDate.isBefore(today)) {
            thisYearDate
        } else {
            safeDateInYear(today.year + 1, base.monthValue, base.dayOfMonth)
        }
    }

    fun daysUntilNextOccurrence(dateIso: String, today: LocalDate = LocalDate.now()): Int? {
        val next = nextOccurrenceDate(dateIso, today) ?: return null
        return ChronoUnit.DAYS.between(today, next).toInt()
    }

    fun upcomingBirthdays(
        items: List<MemoryEntry>,
        today: LocalDate = LocalDate.now(),
        withinDays: Int = 60
    ): List<UpcomingBirthday> {
        return items
            .filter { it.category == MemoryCategory.BIRTHDAY }
            .mapNotNull { entry ->
                val next = nextOccurrenceDate(entry.dateIso, today) ?: return@mapNotNull null
                val days = ChronoUnit.DAYS.between(today, next).toInt()
                if (days in 0..withinDays) {
                    UpcomingBirthday(entry = entry, daysUntil = days, nextDate = next)
                } else {
                    null
                }
            }
            .sortedBy { it.daysUntil }
    }

    fun entriesForDate(items: List<MemoryEntry>, date: LocalDate): List<MemoryEntry> {
        val iso = formatIsoDate(date)
        return items.filter { entry ->
            if (entry.dateIso == iso) {
                true
            } else if (entry.repeatYearly || entry.category == MemoryCategory.BIRTHDAY) {
                val base = parseLocalDate(entry.dateIso)
                if (base == null) {
                    false
                } else {
                    val mapped = safeDateInYear(date.year, base.monthValue, base.dayOfMonth)
                    mapped == date
                }
            } else {
                false
            }
        }
    }

    fun entriesForMonth(
        items: List<MemoryEntry>,
        year: Int,
        month1Based: Int
    ): Map<Int, List<MemoryEntry>> {
        val byDay = mutableMapOf<Int, MutableList<MemoryEntry>>()
        items.forEach { entry ->
            val base = parseLocalDate(entry.dateIso) ?: return@forEach
            val isRecurring = entry.repeatYearly || entry.category == MemoryCategory.BIRTHDAY
            if (base.year == year && base.monthValue == month1Based) {
                byDay.getOrPut(base.dayOfMonth) { mutableListOf() }.add(entry)
            } else if (isRecurring && base.monthValue == month1Based) {
                val mapped = safeDateInYear(year, base.monthValue, base.dayOfMonth)
                if (mapped.monthValue == month1Based) {
                    byDay.getOrPut(mapped.dayOfMonth) { mutableListOf() }.add(entry)
                }
            }
        }
        return byDay
    }

    fun filterMemories(
        items: List<MemoryEntry>,
        category: MemoryCategory?,
        query: String
    ): List<MemoryEntry> {
        val trimmed = query.trim().lowercase(Locale.US)
        return items.filter { entry ->
            val catMatch = category == null || entry.category == category
            val queryMatch = trimmed.isEmpty() ||
                entry.title.lowercase(Locale.US).contains(trimmed) ||
                entry.subtitle.lowercase(Locale.US).contains(trimmed) ||
                entry.notes.lowercase(Locale.US).contains(trimmed) ||
                entry.dateIso.contains(trimmed) ||
                entry.category.label.lowercase(Locale.US).contains(trimmed)
            catMatch && queryMatch
        }
    }

    private fun safeDateInYear(year: Int, month: Int, dayOfMonth: Int): LocalDate {
        val maxDay = when (month) {
            2 -> if (Year.isLeap(year.toLong())) 29 else 28
            4, 6, 9, 11 -> 30
            else -> 31
        }
        return LocalDate.of(year, month, dayOfMonth.coerceAtMost(maxDay))
    }
}
