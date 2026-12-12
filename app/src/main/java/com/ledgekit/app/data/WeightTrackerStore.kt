package com.ledgekit.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class WeightEntry(
    val id: String = UUID.randomUUID().toString(),
    val personName: String = "Me",
    val dateMillis: Long = System.currentTimeMillis(),
    val weightKg: Double,
    val note: String = ""
)

data class WeightAnalytics(
    val personName: String,
    val entryCount: Int,
    val currentWeightKg: Double?,
    val startWeightKg: Double?,
    val lowestWeightKg: Double?,
    val highestWeightKg: Double?,
    val averageWeightKg: Double?,
    val totalChangeKg: Double?,
    val entriesAsc: List<WeightEntry>
)

data class WeightTrackerSnapshot(
    val persons: List<String>,
    val entries: List<WeightEntry>
)

object WeightTrackerStore {
    private const val PREFS_NAME = "ledgekit_weight_tracker_v1"
    private const val KEY_ENTRIES = "weight_entries_json"
    private const val KEY_PERSONS = "weight_persons_json"
    private const val SHADOW_KEY = "weight_tracker"

    private val DEFAULT_PERSONS = listOf("Me")

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSnapshot(context: Context): WeightTrackerSnapshot {
        val rawEntries = prefs(context).getString(KEY_ENTRIES, null)
        val rawPersons = prefs(context).getString(KEY_PERSONS, null)

        val parsedEntries = rawEntries?.let { parseEntriesJson(it) }
        val parsedPersons = rawPersons?.let { parsePersonsJson(it) }

        // Auto-recover from AtomicShadowBackup if primary SharedPreferences is missing or corrupted
        if (parsedEntries == null || (parsedEntries.isEmpty() && rawEntries != null && rawEntries.length > 4)) {
            val shadow = AtomicShadowBackup.readHealthyJson(context, SHADOW_KEY)
            if (shadow != null) {
                val recovered = parseSnapshotJson(shadow)
                if (recovered != null) {
                    persistPrimaryOnly(context, recovered)
                    return recovered
                }
            }
        }

        val entries = parsedEntries ?: emptyList()
        val persons = buildList {
            (parsedPersons ?: DEFAULT_PERSONS).forEach { p ->
                if (p.isNotBlank() && none { it.equals(p, ignoreCase = true) }) add(p)
            }
            entries.forEach { e ->
                if (e.personName.isNotBlank() && none { it.equals(e.personName, ignoreCase = true) }) {
                    add(e.personName)
                }
            }
            if (isEmpty()) add("Me")
        }
        return WeightTrackerSnapshot(persons = persons, entries = entries.sortedByDescending { it.dateMillis })
    }

    fun loadPersons(context: Context): List<String> = loadSnapshot(context).persons

    fun loadEntries(context: Context): List<WeightEntry> = loadSnapshot(context).entries

    private fun persistPrimaryOnly(context: Context, snapshot: WeightTrackerSnapshot) {
        prefs(context).edit()
            .putString(KEY_PERSONS, JSONArray(snapshot.persons).toString())
            .putString(KEY_ENTRIES, serializeEntriesJson(snapshot.entries))
            .apply()
    }

    private fun saveAndMirror(context: Context, snapshot: WeightTrackerSnapshot): WeightTrackerSnapshot {
        val clean = snapshot.copy(
            persons = snapshot.persons.ifEmpty { DEFAULT_PERSONS },
            entries = snapshot.entries.sortedByDescending { it.dateMillis }
        )
        persistPrimaryOnly(context, clean)
        // Atomic shadow mirror on every save (auto-rotates latest -> prev & cleans up old files)
        AtomicShadowBackup.writeAtomic(context, SHADOW_KEY, serializeSnapshotJson(clean))
        return clean
    }

    fun upsertEntry(context: Context, entry: WeightEntry): WeightTrackerSnapshot {
        val cur = loadSnapshot(context)
        val updatedEntries = cur.entries.toMutableList()
        val idx = updatedEntries.indexOfFirst { it.id == entry.id }
        if (idx >= 0) updatedEntries[idx] = entry else updatedEntries.add(entry)
        val updatedPersons = if (cur.persons.none { it.equals(entry.personName, ignoreCase = true) }) {
            cur.persons + entry.personName
        } else cur.persons
        return saveAndMirror(context, WeightTrackerSnapshot(updatedPersons, updatedEntries))
    }

    fun deleteEntry(context: Context, id: String): WeightTrackerSnapshot {
        val cur = loadSnapshot(context)
        return saveAndMirror(context, cur.copy(entries = cur.entries.filterNot { it.id == id }))
    }

    fun addPerson(context: Context, rawName: String): WeightTrackerSnapshot {
        val name = rawName.trim()
        val cur = loadSnapshot(context)
        if (name.isBlank() || cur.persons.any { it.equals(name, ignoreCase = true) }) return cur
        return saveAndMirror(context, cur.copy(persons = cur.persons + name))
    }

    fun renamePerson(context: Context, oldName: String, rawNewName: String): WeightTrackerSnapshot {
        val newName = rawNewName.trim()
        val cur = loadSnapshot(context)
        if (newName.isBlank()) return cur
        val updatedPersons = cur.persons.map { if (it.equals(oldName, ignoreCase = true)) newName else it }.distinct()
        val updatedEntries = cur.entries.map { e ->
            if (e.personName.equals(oldName, ignoreCase = true)) e.copy(personName = newName) else e
        }
        return saveAndMirror(context, WeightTrackerSnapshot(updatedPersons, updatedEntries))
    }

    fun deletePerson(context: Context, name: String): WeightTrackerSnapshot {
        val cur = loadSnapshot(context)
        if (cur.persons.size <= 1) return cur
        val updatedPersons = cur.persons.filterNot { it.equals(name, ignoreCase = true) }
        val updatedEntries = cur.entries.filterNot { it.personName.equals(name, ignoreCase = true) }
        return saveAndMirror(context, WeightTrackerSnapshot(updatedPersons, updatedEntries))
    }

    fun exportSnapshotJson(context: Context): String =
        serializeSnapshotJson(loadSnapshot(context))

    fun importSnapshotJson(context: Context, jsonStr: String): WeightTrackerSnapshot? {
        val parsed = parseSnapshotJson(jsonStr) ?: return null
        return saveAndMirror(context, parsed)
    }

    fun lastShadowBackupMillis(context: Context): Long =
        AtomicShadowBackup.lastBackupMillis(context, SHADOW_KEY)

    fun computeAnalytics(personName: String, entries: List<WeightEntry>): WeightAnalytics {
        val asc = entries
            .filter { it.weightKg > 0.0 && it.personName.equals(personName, ignoreCase = true) }
            .sortedBy { it.dateMillis }
        if (asc.isEmpty()) {
            return WeightAnalytics(
                personName = personName,
                entryCount = 0,
                currentWeightKg = null,
                startWeightKg = null,
                lowestWeightKg = null,
                highestWeightKg = null,
                averageWeightKg = null,
                totalChangeKg = null,
                entriesAsc = emptyList()
            )
        }
        val first = asc.first().weightKg
        val latest = asc.last().weightKg
        val minW = asc.minOf { it.weightKg }
        val maxW = asc.maxOf { it.weightKg }
        val avgW = asc.map { it.weightKg }.average()
        val change = if (asc.size >= 2) latest - first else 0.0

        return WeightAnalytics(
            personName = personName,
            entryCount = asc.size,
            currentWeightKg = latest,
            startWeightKg = first,
            lowestWeightKg = minW,
            highestWeightKg = maxW,
            averageWeightKg = avgW,
            totalChangeKg = change,
            entriesAsc = asc
        )
    }

    internal fun serializeSnapshotJson(snapshot: WeightTrackerSnapshot): String {
        return JSONObject().apply {
            put("version", 1)
            put("updatedAt", System.currentTimeMillis())
            put("persons", JSONArray(snapshot.persons))
            put("entries", JSONArray(serializeEntriesJson(snapshot.entries)))
        }.toString()
    }

    internal fun parseSnapshotJson(raw: String): WeightTrackerSnapshot? {
        return runCatching {
            val root = JSONObject(raw)
            val persons = parsePersonsJson(root.optJSONArray("persons")?.toString() ?: "[]") ?: DEFAULT_PERSONS
            val entries = parseEntriesJson(root.optJSONArray("entries")?.toString() ?: "[]") ?: emptyList()
            WeightTrackerSnapshot(
                persons = persons.ifEmpty { DEFAULT_PERSONS },
                entries = entries.sortedByDescending { it.dateMillis }
            )
        }.getOrNull()
    }

    private fun parsePersonsJson(raw: String): List<String>? {
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val p = arr.optString(i).trim()
                    if (p.isNotBlank() && none { it.equals(p, ignoreCase = true) }) add(p)
                }
            }
        }.getOrNull()
    }

    private fun serializeEntriesJson(entries: List<WeightEntry>): String {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("personName", e.personName)
                    put("dateMillis", e.dateMillis)
                    put("weightKg", e.weightKg)
                    put("note", e.note)
                }
            )
        }
        return arr.toString()
    }

    private fun parseEntriesJson(raw: String): List<WeightEntry>? {
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val w = o.optDouble("weightKg", 0.0)
                    if (w > 0.0) {
                        add(
                            WeightEntry(
                                id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                                personName = o.optString("personName").ifBlank { "Me" },
                                dateMillis = o.optLong("dateMillis", System.currentTimeMillis()),
                                weightKg = w,
                                note = o.optString("note", "")
                            )
                        )
                    }
                }
            }
        }.getOrNull()
    }
}
