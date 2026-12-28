package com.ledgekit.app.data

import android.content.Context
import androidx.room.withTransaction
import com.ledgekit.app.security.SecurePrefsHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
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
    val note: String = "",
    val waistCm: Double? = null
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
    private const val KEY_ROOM_MIGRATED = "room_migrated_v11"
    private const val SHADOW_KEY = "weight_tracker"
    private const val KEY_INCLUDE_IN_BACKUP = "include_in_full_backup"
    private const val KEY_WAIST_UNIT_INCHES = "waist_unit_inches"
    const val CM_PER_INCH = 2.54
    const val MIN_WAIST_CM = 30.0
    const val MAX_WAIST_CM = 250.0

    private val migrationMutex = Mutex()
    @Volatile
    private var migratedInProcess = false

    private val DEFAULT_PROFILES = listOf(WeightPersonProfile(name = "Me"))

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun WeightPersonProfile.toEntity(): WeightPersonProfileEntity = WeightPersonProfileEntity(
        name = name,
        heightCm = heightCm,
        goalWeightKg = goalWeightKg,
        age = age,
        gender = gender
    )

    private fun WeightPersonProfileEntity.toDomain(): WeightPersonProfile = WeightPersonProfile(
        name = name,
        heightCm = heightCm,
        goalWeightKg = goalWeightKg,
        age = age,
        gender = gender
    )

    private fun WeightEntry.toEntity(): WeightEntryEntity = WeightEntryEntity(
        id = id,
        personName = personName,
        dateMillis = dateMillis,
        weightKg = weightKg,
        note = note,
        waistCm = waistCm
    )

    private fun WeightEntryEntity.toDomain(): WeightEntry = WeightEntry(
        id = id,
        personName = personName,
        dateMillis = dateMillis,
        weightKg = weightKg,
        note = note,
        waistCm = waistCm
    )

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
        return totalInches * CM_PER_INCH
    }

    fun inchesToCm(inches: Double): Double = inches * CM_PER_INCH

    fun cmToInches(cm: Double): Double = cm / CM_PER_INCH

    fun normalizeWaistCm(value: Double?): Double? =
        value?.takeIf { it.isFinite() && it in MIN_WAIST_CM..MAX_WAIST_CM }

    fun computeWaistToHeightRatio(waistCm: Double?, heightCm: Double): Double? {
        val validWaist = normalizeWaistCm(waistCm) ?: return null
        if (heightCm < 50.0 || heightCm > 260.0) return null
        return validWaist / heightCm
    }

    fun isWaistUnitInches(context: Context): Boolean =
        prefs(context).getBoolean(KEY_WAIST_UNIT_INCHES, true)

    fun setWaistUnitInches(context: Context, useInches: Boolean) {
        prefs(context).edit().putBoolean(KEY_WAIST_UNIT_INCHES, useInches).apply()
    }

    private fun loadLegacySnapshot(context: Context): WeightTrackerSnapshot? {
        val p = prefs(context)
        val rawEntries = SecurePrefsHelper.getString(p, KEY_ENTRIES, null)
        val rawPersons = SecurePrefsHelper.getString(p, KEY_PERSONS, null)
        val rawProfiles = SecurePrefsHelper.getString(p, KEY_PROFILES, null)

        val parsedEntries = rawEntries?.let { parseEntriesJson(it) }
        val parsedProfiles = rawProfiles?.let { parseProfilesJson(it) }
        val parsedPersons = rawPersons?.let { parsePersonsJson(it) }

        if (parsedEntries == null && parsedProfiles == null && parsedPersons == null) {
            val shadow = AtomicShadowBackup.readHealthyJson(context, SHADOW_KEY)
            if (shadow != null) {
                return parseSnapshotJson(shadow)
            }
            return null
        }

        val entries = parsedEntries ?: emptyList()
        val profileMap = linkedMapOf<String, WeightPersonProfile>()
        (parsedProfiles ?: emptyList()).forEach { pr ->
            if (pr.name.isNotBlank()) profileMap[pr.name.lowercase()] = pr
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

    private suspend fun writeSnapshotToRoom(db: AppDatabase, snapshot: WeightTrackerSnapshot): WeightTrackerSnapshot {
        val dao = db.secondaryDao()
        val profileMap = linkedMapOf<String, WeightPersonProfile>()
        snapshot.profiles.forEach { pr ->
            val n = pr.name.trim()
            if (n.isNotBlank() && !profileMap.containsKey(n.lowercase())) {
                profileMap[n.lowercase()] = pr.copy(name = n)
            }
        }
        val normalizedEntries = snapshot.entries.map { e ->
            val n = e.personName.trim().ifBlank { "Me" }
            val existing = profileMap[n.lowercase()]
            if (existing != null) {
                e.copy(personName = existing.name)
            } else {
                profileMap[n.lowercase()] = WeightPersonProfile(name = n)
                e.copy(personName = n)
            }
        }.sortedByDescending { it.dateMillis }
        val cleanProfiles = profileMap.values.toList().ifEmpty { DEFAULT_PROFILES }
        db.withTransaction {
            dao.clearWeightEntries()
            dao.clearWeightPersonProfiles()
            dao.upsertWeightPersonProfiles(cleanProfiles.map { it.toEntity() })
            if (normalizedEntries.isNotEmpty()) {
                dao.upsertWeightEntries(normalizedEntries.map { it.toEntity() })
            }
        }
        return WeightTrackerSnapshot(
            persons = cleanProfiles.map { it.name },
            profiles = cleanProfiles,
            entries = normalizedEntries
        )
    }

    private suspend fun readSnapshotFromRoom(dao: SecondaryDao): WeightTrackerSnapshot {
        var profiles = dao.getWeightPersonProfiles().map { it.toDomain() }
        if (profiles.isEmpty()) {
            dao.upsertWeightPersonProfiles(DEFAULT_PROFILES.map { it.toEntity() })
            profiles = DEFAULT_PROFILES
        }
        val entries = dao.getWeightEntries().map { it.toDomain() }
        return WeightTrackerSnapshot(
            persons = profiles.map { it.name },
            profiles = profiles,
            entries = entries
        )
    }

    suspend fun ensureMigratedToRoomSuspend(context: Context) {
        if (migratedInProcess) return
        val appCtx = context.applicationContext
        migrationMutex.withLock {
            if (migratedInProcess) return
            withContext(Dispatchers.IO) {
                val p = prefs(appCtx)
                val db = AppDatabase.getInstance(appCtx)
                val dao = db.secondaryDao()
                if (!p.getBoolean(KEY_ROOM_MIGRATED, false)) {
                    if (dao.countWeightPersonProfiles() == 0 && dao.countWeightEntries() == 0) {
                        val legacy = loadLegacySnapshot(appCtx)
                        if (legacy != null) {
                            writeSnapshotToRoom(db, legacy)
                        } else {
                            dao.upsertWeightPersonProfiles(DEFAULT_PROFILES.map { it.toEntity() })
                        }
                    }
                    p.edit()
                        .putBoolean(KEY_ROOM_MIGRATED, true)
                        .remove(KEY_ENTRIES)
                        .remove(KEY_PERSONS)
                        .remove(KEY_PROFILES)
                        .apply()
                } else if (dao.countWeightPersonProfiles() == 0) {
                    dao.upsertWeightPersonProfiles(DEFAULT_PROFILES.map { it.toEntity() })
                }
                migratedInProcess = true
            }
        }
    }

    suspend fun loadSnapshotSuspend(context: Context): WeightTrackerSnapshot {
        val appCtx = context.applicationContext
        ensureMigratedToRoomSuspend(appCtx)
        return withContext(Dispatchers.IO) {
            readSnapshotFromRoom(AppDatabase.getInstance(appCtx).secondaryDao())
        }
    }

    private fun mirrorShadow(context: Context, snapshot: WeightTrackerSnapshot) {
        AtomicShadowBackup.writeAtomic(context.applicationContext, SHADOW_KEY, serializeSnapshotJson(snapshot))
    }

    suspend fun upsertEntrySuspend(context: Context, entry: WeightEntry): WeightTrackerSnapshot {
        val appCtx = context.applicationContext
        ensureMigratedToRoomSuspend(appCtx)
        return withContext(Dispatchers.IO) {
            val db = AppDatabase.getInstance(appCtx)
            val dao = db.secondaryDao()
            db.withTransaction {
                val cleanName = entry.personName.trim().ifBlank { "Me" }
                val existing = dao.getWeightPersonProfiles().firstOrNull { it.name.equals(cleanName, ignoreCase = true) }
                val canonicalName = existing?.name ?: cleanName.also {
                    dao.upsertWeightPersonProfile(WeightPersonProfile(name = it).toEntity())
                }
                dao.upsertWeightEntry(entry.copy(personName = canonicalName).toEntity())
            }
            val snap = readSnapshotFromRoom(dao)
            mirrorShadow(appCtx, snap)
            snap
        }
    }

    suspend fun deleteEntrySuspend(context: Context, id: String): WeightTrackerSnapshot {
        val appCtx = context.applicationContext
        ensureMigratedToRoomSuspend(appCtx)
        return withContext(Dispatchers.IO) {
            val dao = AppDatabase.getInstance(appCtx).secondaryDao()
            dao.deleteWeightEntryById(id)
            val snap = readSnapshotFromRoom(dao)
            mirrorShadow(appCtx, snap)
            snap
        }
    }

    suspend fun addPersonProfileSuspend(context: Context, profile: WeightPersonProfile): WeightTrackerSnapshot {
        val appCtx = context.applicationContext
        ensureMigratedToRoomSuspend(appCtx)
        return withContext(Dispatchers.IO) {
            val dao = AppDatabase.getInstance(appCtx).secondaryDao()
            val cleanName = profile.name.trim()
            val existing = dao.getWeightPersonProfiles()
            if (cleanName.isNotBlank() && existing.none { it.name.equals(cleanName, ignoreCase = true) }) {
                dao.upsertWeightPersonProfile(profile.copy(name = cleanName).toEntity())
            }
            val snap = readSnapshotFromRoom(dao)
            mirrorShadow(appCtx, snap)
            snap
        }
    }

    suspend fun updatePersonProfileSuspend(
        context: Context,
        oldName: String,
        updated: WeightPersonProfile
    ): WeightTrackerSnapshot {
        val appCtx = context.applicationContext
        ensureMigratedToRoomSuspend(appCtx)
        return withContext(Dispatchers.IO) {
            val db = AppDatabase.getInstance(appCtx)
            val dao = db.secondaryDao()
            val newName = updated.name.trim().ifBlank { oldName }
            val cleanProfile = updated.copy(name = newName)
            db.withTransaction {
                val existing = dao.getWeightPersonProfiles().firstOrNull { it.name.equals(oldName, ignoreCase = true) }
                if (existing != null && existing.name != newName) {
                    dao.upsertWeightPersonProfile(cleanProfile.toEntity())
                    dao.renameWeightEntriesPerson(existing.name, newName)
                    dao.deleteWeightPersonProfileByName(existing.name)
                } else {
                    dao.upsertWeightPersonProfile(cleanProfile.toEntity())
                }
            }
            val snap = readSnapshotFromRoom(dao)
            mirrorShadow(appCtx, snap)
            snap
        }
    }

    suspend fun deletePersonSuspend(context: Context, name: String): WeightTrackerSnapshot {
        val appCtx = context.applicationContext
        ensureMigratedToRoomSuspend(appCtx)
        return withContext(Dispatchers.IO) {
            val dao = AppDatabase.getInstance(appCtx).secondaryDao()
            val current = dao.getWeightPersonProfiles()
            if (current.size <= 1) return@withContext readSnapshotFromRoom(dao)
            val target = current.firstOrNull { it.name.equals(name, ignoreCase = true) }
            if (target != null) {
                dao.deleteWeightPersonProfileByName(target.name)
            }
            val snap = readSnapshotFromRoom(dao)
            mirrorShadow(appCtx, snap)
            snap
        }
    }

    suspend fun exportSnapshotJsonSuspend(context: Context): String =
        serializeSnapshotJson(loadSnapshotSuspend(context))

    suspend fun importSnapshotJsonSuspend(context: Context, jsonStr: String): WeightTrackerSnapshot? {
        val parsed = parseSnapshotJson(jsonStr) ?: return null
        val appCtx = context.applicationContext
        ensureMigratedToRoomSuspend(appCtx)
        return withContext(Dispatchers.IO) {
            val snap = writeSnapshotToRoom(AppDatabase.getInstance(appCtx), parsed)
            mirrorShadow(appCtx, snap)
            snap
        }
    }

    fun isIncludedInBackup(context: Context): Boolean =
        prefs(context).getBoolean(KEY_INCLUDE_IN_BACKUP, true)

    fun setIncludedInBackup(context: Context, included: Boolean) {
        prefs(context).edit().putBoolean(KEY_INCLUDE_IN_BACKUP, included).apply()
    }

    suspend fun importEntriesSuspend(
        context: Context,
        parsed: WeightImportParseResult,
        mode: WeightImportMode,
        targetPerson: String = "Me"
    ): Pair<WeightTrackerSnapshot, WeightImportApplyStats> {
        val appCtx = context.applicationContext
        ensureMigratedToRoomSuspend(appCtx)
        return withContext(Dispatchers.IO) {
            val db = AppDatabase.getInstance(appCtx)
            val current = readSnapshotFromRoom(db.secondaryDao())
            val (merged, stats) = WeightTransferHelper.applyImport(
                current = current,
                incoming = parsed,
                mode = mode,
                targetPerson = targetPerson
            )
            val persisted = writeSnapshotToRoom(db, merged)
            mirrorShadow(appCtx, persisted)
            persisted to stats
        }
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
                    normalizeWaistCm(e.waistCm)?.let { put("waistCm", it) }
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
                        val rawWaist = if (o.has("waistCm") && !o.isNull("waistCm")) {
                            o.optDouble("waistCm", Double.NaN)
                        } else {
                            Double.NaN
                        }
                        add(
                            WeightEntry(
                                id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                                personName = o.optString("personName").ifBlank { "Me" },
                                dateMillis = o.optLong("dateMillis", System.currentTimeMillis()),
                                weightKg = w,
                                note = o.optString("note", ""),
                                waistCm = normalizeWaistCm(rawWaist)
                            )
                        )
                    }
                }
            }
        }.getOrNull()
    }
}
