package com.ledgekit.app.data

import android.content.Context
import com.ledgekit.app.security.SecurePrefsHelper
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class WeightPersonProfile(
    val name: String,
    val heightCm: Double = 0.0,
    val goalWeightKg: Double = 0.0,
    val age: Int = 0,
    val gender: String = ""
)

data class BmiResult(
    val bmi: Double,
    val category: String,
    val healthyMinKg: Double,
    val healthyMaxKg: Double,
    val deltaToHealthyKg: Double // 0 if already in healthy range; negative = lose X kg, positive = gain X kg
)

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
    val bmiResult: BmiResult?,
    val entriesAsc: List<WeightEntry>
)

data class WeightTrackerSnapshot(
    val persons: List<String>,
    val profiles: List<WeightPersonProfile> = persons.map { WeightPersonProfile(it) },
    val entries: List<WeightEntry>
)

object WeightTrackerStore {
    private const val PREFS_NAME = "ledgekit_weight_tracker_v1"
    private const val KEY_ENTRIES = "weight_entries_json"
    private const val KEY_PERSONS = "weight_persons_json"
    private const val KEY_PROFILES = "weight_profiles_json"
    private const val SHADOW_KEY = "weight_tracker"

    private val DEFAULT_PROFILES = listOf(WeightPersonProfile(name = "Me"))

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun computeBmi(weightKg: Double?, heightCm: Double): BmiResult? {
        if (weightKg == null || weightKg <= 0.0 || heightCm < 50.0 || heightCm > 260.0) return null
        val hMeters = heightCm / 100.0
        val hSq = hMeters * hMeters
        val bmi = weightKg / hSq
        val category = when {
            bmi < 18.5 -> "Underweight"
            bmi < 25.0 -> "Normal"
            bmi < 30.0 -> "Overweight"
            else -> "Obese"
        }
        val minKg = 18.5 * hSq
        val maxKg = 24.9 * hSq
        val delta = when {
            weightKg < minKg -> minKg - weightKg
            weightKg > maxKg -> maxKg - weightKg
            else -> 0.0
        }
        return BmiResult(
            bmi = bmi,
            category = category,
            healthyMinKg = minKg,
            healthyMaxKg = maxKg,
            deltaToHealthyKg = delta
        )
    }

    fun feetInchesToCm(feet: Int, inches: Double): Double {
        val totalInches = (feet.coerceAtLeast(0) * 12.0) + inches.coerceIn(0.0, 11.9)
        return totalInches * 2.54
    }

    fun loadSnapshot(context: Context): WeightTrackerSnapshot {
        val p = prefs(context)
        val rawEntries = SecurePrefsHelper.getString(p, KEY_ENTRIES, null)
        val rawPersons = SecurePrefsHelper.getString(p, KEY_PERSONS, null)
        val rawProfiles = SecurePrefsHelper.getString(p, KEY_PROFILES, null)

        val parsedEntries = rawEntries?.let { parseEntriesJson(it) }
        val parsedProfiles = rawProfiles?.let { parseProfilesJson(it) }
        val parsedPersons = rawPersons?.let { parsePersonsJson(it) }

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
        val profileMap = linkedMapOf<String, WeightPersonProfile>()
        (parsedProfiles ?: emptyList()).forEach { p ->
            if (p.name.isNotBlank()) profileMap[p.name.lowercase()] = p
        }
        (parsedPersons ?: listOf("Me")).forEach { name ->
            if (name.isNotBlank() && !profileMap.containsKey(name.lowercase())) {
                profileMap[name.lowercase()] = WeightPersonProfile(name = name)
            }
        }
        entries.forEach { e ->
            if (e.personName.isNotBlank() && !profileMap.containsKey(e.personName.lowercase())) {
                profileMap[e.personName.lowercase()] = WeightPersonProfile(name = e.personName)
            }
        }
        val profiles = profileMap.values.toList().ifEmpty { DEFAULT_PROFILES }
        return WeightTrackerSnapshot(
            persons = profiles.map { it.name },
            profiles = profiles,
            entries = entries.sortedByDescending { it.dateMillis }
        )
    }

    private fun persistPrimaryOnly(context: Context, snapshot: WeightTrackerSnapshot) {
        SecurePrefsHelper.putStrings(
            prefs(context),
            mapOf(
                KEY_PERSONS to JSONArray(snapshot.persons).toString(),
                KEY_PROFILES to serializeProfilesJson(snapshot.profiles),
                KEY_ENTRIES to serializeEntriesJson(snapshot.entries)
            )
        )
    }

    private fun saveAndMirror(context: Context, snapshot: WeightTrackerSnapshot): WeightTrackerSnapshot {
        val cleanProfiles = snapshot.profiles.ifEmpty { DEFAULT_PROFILES }
        val clean = WeightTrackerSnapshot(
            persons = cleanProfiles.map { it.name },
            profiles = cleanProfiles,
            entries = snapshot.entries.sortedByDescending { it.dateMillis }
        )
        persistPrimaryOnly(context, clean)
        AtomicShadowBackup.writeAtomic(context, SHADOW_KEY, serializeSnapshotJson(clean))
        return clean
    }

    fun upsertEntry(context: Context, entry: WeightEntry): WeightTrackerSnapshot {
        val cur = loadSnapshot(context)
        val updatedEntries = cur.entries.toMutableList()
        val idx = updatedEntries.indexOfFirst { it.id == entry.id }
        if (idx >= 0) updatedEntries[idx] = entry else updatedEntries.add(entry)
        val updatedProfiles = if (cur.profiles.none { it.name.equals(entry.personName, ignoreCase = true) }) {
            cur.profiles + WeightPersonProfile(name = entry.personName)
        } else cur.profiles
        return saveAndMirror(
            context,
            WeightTrackerSnapshot(
                persons = updatedProfiles.map { it.name },
                profiles = updatedProfiles,
                entries = updatedEntries
            )
        )
    }

    fun deleteEntry(context: Context, id: String): WeightTrackerSnapshot {
        val cur = loadSnapshot(context)
        return saveAndMirror(context, cur.copy(entries = cur.entries.filterNot { it.id == id }))
    }

    fun addPersonProfile(context: Context, profile: WeightPersonProfile): WeightTrackerSnapshot {
        val name = profile.name.trim()
        val cur = loadSnapshot(context)
        if (name.isBlank() || cur.profiles.any { it.name.equals(name, ignoreCase = true) }) return cur
        val updatedProfiles = cur.profiles + profile.copy(name = name)
        return saveAndMirror(
            context,
            cur.copy(persons = updatedProfiles.map { it.name }, profiles = updatedProfiles)
        )
    }

    fun updatePersonProfile(
        context: Context,
        oldName: String,
        updated: WeightPersonProfile
    ): WeightTrackerSnapshot {
        val newName = updated.name.trim().ifBlank { oldName }
        val cur = loadSnapshot(context)
        val cleanProfile = updated.copy(name = newName)
        val updatedProfiles = cur.profiles.map { p ->
            if (p.name.equals(oldName, ignoreCase = true)) cleanProfile else p
        }
        val updatedEntries = if (!oldName.equals(newName, ignoreCase = true)) {
            cur.entries.map { e ->
                if (e.personName.equals(oldName, ignoreCase = true)) e.copy(personName = newName) else e
            }
        } else cur.entries
        return saveAndMirror(
            context,
            WeightTrackerSnapshot(
                persons = updatedProfiles.map { it.name },
                profiles = updatedProfiles,
                entries = updatedEntries
            )
        )
    }

    fun deletePerson(context: Context, name: String): WeightTrackerSnapshot {
        val cur = loadSnapshot(context)
        if (cur.profiles.size <= 1) return cur
        val updatedProfiles = cur.profiles.filterNot { it.name.equals(name, ignoreCase = true) }
        val updatedEntries = cur.entries.filterNot { it.personName.equals(name, ignoreCase = true) }
        return saveAndMirror(
            context,
            WeightTrackerSnapshot(
                persons = updatedProfiles.map { it.name },
                profiles = updatedProfiles,
                entries = updatedEntries
            )
        )
    }

    fun exportSnapshotJson(context: Context): String =
        serializeSnapshotJson(loadSnapshot(context))

    fun importSnapshotJson(context: Context, jsonStr: String): WeightTrackerSnapshot? {
        val parsed = parseSnapshotJson(jsonStr) ?: return null
        return saveAndMirror(context, parsed)
    }

    fun lastShadowBackupMillis(context: Context): Long =
        AtomicShadowBackup.lastBackupMillis(context, SHADOW_KEY)

    fun computeAnalytics(
        personName: String,
        entries: List<WeightEntry>,
        heightCm: Double = 0.0
    ): WeightAnalytics {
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
                bmiResult = null,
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
            bmiResult = computeBmi(latest, heightCm),
            entriesAsc = asc
        )
    }

    internal fun serializeSnapshotJson(snapshot: WeightTrackerSnapshot): String {
        return JSONObject().apply {
            put("version", 2)
            put("updatedAt", System.currentTimeMillis())
            put("persons", JSONArray(snapshot.persons))
            put("profiles", JSONArray(serializeProfilesJson(snapshot.profiles)))
            put("entries", JSONArray(serializeEntriesJson(snapshot.entries)))
        }.toString()
    }

    internal fun parseSnapshotJson(raw: String): WeightTrackerSnapshot? {
        return runCatching {
            val root = JSONObject(raw)
            val profiles = root.optJSONArray("profiles")?.let { parseProfilesJson(it.toString()) }
            val persons = root.optJSONArray("persons")?.let { parsePersonsJson(it.toString()) } ?: listOf("Me")
            val entries = root.optJSONArray("entries")?.let { parseEntriesJson(it.toString()) } ?: emptyList()

            val resolvedProfiles = if (!profiles.isNullOrEmpty()) {
                profiles
            } else {
                persons.ifEmpty { listOf("Me") }.map { WeightPersonProfile(name = it) }
            }
            WeightTrackerSnapshot(
                persons = resolvedProfiles.map { it.name },
                profiles = resolvedProfiles,
                entries = entries.sortedByDescending { it.dateMillis }
            )
        }.getOrNull()
    }

    private fun serializeProfilesJson(profiles: List<WeightPersonProfile>): String {
        val arr = JSONArray()
        profiles.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("name", p.name)
                    put("heightCm", p.heightCm)
                    put("goalWeightKg", p.goalWeightKg)
                    put("age", p.age)
                    put("gender", p.gender)
                }
            )
        }
        return arr.toString()
    }

    private fun parseProfilesJson(raw: String): List<WeightPersonProfile>? {
        return runCatching {
            val arr = JSONArray(raw)
            buildList<WeightPersonProfile> {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val name = o.optString("name").trim()
                    if (name.isNotBlank() && none { it.name.equals(name, ignoreCase = true) }) {
                        add(
                            WeightPersonProfile(
                                name = name,
                                heightCm = o.optDouble("heightCm", 0.0).coerceAtLeast(0.0),
                                goalWeightKg = o.optDouble("goalWeightKg", 0.0).coerceAtLeast(0.0),
                                age = o.optInt("age", 0).coerceAtLeast(0),
                                gender = o.optString("gender", "")
                            )
                        )
                    }
                }
            }
        }.getOrNull()
    }

    private fun parsePersonsJson(raw: String): List<String>? {
        return runCatching {
            val arr = JSONArray(raw)
            buildList<String> {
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
