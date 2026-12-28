package com.ledgekit.app.data

import android.content.Context
import com.ledgekit.app.security.LedgeKitKeystoreManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToLong

/**
 * Silent Per-Field LWW-Map CRDT 3-Way Backup Merger for Google Drive sync (mirrors Web sync-merge.js).
 * - Zero conflict dialogs:
 *   - Different fields changed on local vs remote -> both changes merge into the record.
 *   - Same field changed on both -> exact per-field millisecond timestamp wins (deterministic
 *     deviceId tie-breaker on exact-ms ties), while all other changed fields still merge.
 *   - Additions on both devices -> both kept (colliding offline transaction IDs re-indexed).
 *   - Deletions relative to lastSyncedBase -> respected without resurrecting deleted items.
 */
object BackupSyncMerger {

    private const val BASE_SNAPSHOT_FILENAME = "ledgekit_drive_base_snapshot.json"
    private const val OBSERVED_SNAPSHOT_FILENAME = "ledgekit_drive_observed_snapshot.json"
    private const val FIELD_CLOCKS_FILENAME = "ledgekit_drive_field_clocks.json"
    private const val DEVICE_ID_FILENAME = "ledgekit_sync_device_id.txt"
    private const val MAX_FUTURE_CLOCK_SKEW_MS = 86_400_000L

    private data class ClockContext(
        val remoteClocks: JSONObject,
        val localClocks: JSONObject,
        val mergedClocks: JSONObject,
        val remoteDeviceId: String,
        val localDeviceId: String,
        val nowMs: Long
    )

    private fun clampClockTs(ts: Long, nowMs: Long): Long {
        if (ts <= 0L) return 0L
        return if (ts > nowMs + MAX_FUTURE_CLOCK_SKEW_MS) nowMs else ts
    }

    private data class PickedValue(val value: Any?, val ts: Long)

    fun getOrCreateDeviceId(context: Context): String {
        return runCatching {
            val file = File(context.filesDir, DEVICE_ID_FILENAME)
            if (file.exists()) {
                val existing = file.readText(Charsets.UTF_8).trim()
                if (existing.isNotEmpty()) return@runCatching existing
            }
            val created = "android_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            file.writeText(created, Charsets.UTF_8)
            created
        }.getOrDefault("android_device")
    }

    fun loadBaseSnapshot(context: Context): String? {
        return runCatching {
            val file = File(context.filesDir, BASE_SNAPSHOT_FILENAME)
            if (file.exists()) {
                val raw = file.readText(Charsets.UTF_8).takeIf { it.isNotBlank() } ?: return@runCatching null
                LedgeKitKeystoreManager.decryptBackupEnvelopeIfEncrypted(raw)
            } else null
        }.getOrNull()
    }

    fun loadFieldClocks(context: Context): JSONObject {
        return runCatching {
            val file = File(context.filesDir, FIELD_CLOCKS_FILENAME)
            if (file.exists()) JSONObject(file.readText(Charsets.UTF_8)) else JSONObject()
        }.getOrDefault(JSONObject())
    }

    fun saveFieldClocks(context: Context, clocks: JSONObject) {
        runCatching {
            File(context.filesDir, FIELD_CLOCKS_FILENAME).writeText(clocks.toString(), Charsets.UTF_8)
        }
    }

    fun saveBaseSnapshot(context: Context, snapshotJson: String) {
        runCatching {
            val encrypted = runCatching { LedgeKitKeystoreManager.encryptBackupEnvelope(snapshotJson) }.getOrDefault(snapshotJson)
            File(context.filesDir, BASE_SNAPSHOT_FILENAME).writeText(encrypted, Charsets.UTF_8)
            File(context.filesDir, OBSERVED_SNAPSHOT_FILENAME).writeText(encrypted, Charsets.UTF_8)
            val parsed = JSONObject(snapshotJson)
            val clocks = parsed.optJSONObject("syncFieldClocks")
            if (clocks != null) saveFieldClocks(context, clocks)
        }
    }

    fun recordLocalFieldChanges(
        context: Context,
        currentSnapshotJson: String,
        nowMs: Long = System.currentTimeMillis()
    ): JSONObject {
        val currentObj = runCatching { JSONObject(currentSnapshotJson) }.getOrNull()
            ?: return loadFieldClocks(context)
        val prevObj = runCatching {
            val obs = File(context.filesDir, OBSERVED_SNAPSHOT_FILENAME)
            val base = File(context.filesDir, BASE_SNAPSHOT_FILENAME)
            val raw = when {
                obs.exists() -> obs.readText(Charsets.UTF_8)
                base.exists() -> base.readText(Charsets.UTF_8)
                else -> null
            }
            raw?.takeIf { it.isNotBlank() }?.let { JSONObject(LedgeKitKeystoreManager.decryptBackupEnvelopeIfEncrypted(it)) }
        }.getOrNull()

        val updated = computeUpdatedFieldClocks(prevObj, currentObj, loadFieldClocks(context), nowMs)
        saveFieldClocks(context, updated)
        runCatching {
            val enc = runCatching { LedgeKitKeystoreManager.encryptBackupEnvelope(currentSnapshotJson) }.getOrDefault(currentSnapshotJson)
            File(context.filesDir, OBSERVED_SNAPSHOT_FILENAME).writeText(enc, Charsets.UTF_8)
        }
        return updated
    }

    fun attachSyncMetadata(
        context: Context,
        snapshotJson: String,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        val obj = runCatching { JSONObject(snapshotJson) }.getOrNull() ?: return snapshotJson
        val clocks = recordLocalFieldChanges(context, snapshotJson, nowMs)
        if (obj.optString("syncDeviceId").isBlank()) {
            obj.put("syncDeviceId", getOrCreateDeviceId(context))
        }
        obj.put("syncFieldClocks", clocks)
        return obj.toString()
    }

    fun computeUpdatedFieldClocks(
        prevSnapshot: JSONObject?,
        nextSnapshot: JSONObject,
        existingClocks: JSONObject = JSONObject(),
        nowMs: Long = System.currentTimeMillis()
    ): JSONObject {
        val clocks = JSONObject()
        val existingIter = existingClocks.keys()
        while (existingIter.hasNext()) {
            val rk = existingIter.next()
            existingClocks.optJSONObject(rk)?.let { clocks.put(rk, JSONObject(it.toString())) }
        }

        val prevMap = if (prevSnapshot != null) extractRecordMap(prevSnapshot) else emptyMap()
        val nextMap = extractRecordMap(nextSnapshot)

        for ((rk, nextObj) in nextMap) {
            val prevObj = prevMap[rk]
            if (prevObj == null) {
                if (prevSnapshot != null) {
                    val fc = clocks.optJSONObject(rk) ?: JSONObject()
                    val kIter = nextObj.keys()
                    while (kIter.hasNext()) fc.put(kIter.next(), nowMs)
                    clocks.put(rk, fc)
                }
                continue
            }
            val keys = linkedSetOf<String>()
            prevObj.keys().forEachRemaining { keys.add(it) }
            nextObj.keys().forEachRemaining { keys.add(it) }
            for (field in keys) {
                if (!jsonValuesEqual(prevObj.opt(field), nextObj.opt(field))) {
                    val fc = clocks.optJSONObject(rk) ?: JSONObject()
                    fc.put(field, nowMs)
                    clocks.put(rk, fc)
                }
            }
        }

        val toRemove = mutableListOf<String>()
        clocks.keys().forEachRemaining { rk -> if (!nextMap.containsKey(rk)) toRemove.add(rk) }
        toRemove.forEach { clocks.remove(it) }
        return clocks
    }

    /**
     * Performs a silent Per-Field LWW-CRDT pull-merge-upload with optimistic concurrency
     * retry (up to 3 attempts) if another device updates Drive mid-flight.
     */
    suspend fun pushMergedBackupToDrive(
        context: Context,
        db: AppDatabase,
        dao: AppDao,
        accessToken: String,
        maxAttempts: Int = 3
    ): Long {
        var attempt = 0
        while (true) {
            val localJson = attachSyncMetadata(
                context,
                BackupAndCsvManager.exportFullBackupJson(dao, context, db)
            )
            val baseJson = loadBaseSnapshot(context)
            // Never swallow network/auth/decrypt errors here — abort push rather than overwriting Drive!
            val remoteDownload = GoogleDriveAuthManager.downloadBackupWithMetadata(accessToken)
            val remoteJson = remoteDownload?.let {
                GoogleDriveAuthManager.unwrapDownloadedPayload(context, it.content)
            }
            val hasRemote = !remoteJson.isNullOrBlank()
            val finalJson = if (hasRemote) {
                mergeBackupJson(baseJson, remoteJson, localJson, preferLocalOnTie = true)
            } else {
                localJson
            }
            val payload = GoogleDriveAuthManager.prepareUploadPayload(context, finalJson)
            try {
                GoogleDriveAuthManager.uploadBackupToDrive(
                    accessToken = accessToken,
                    jsonContent = payload,
                    expectedRevisionId = remoteDownload?.file?.headRevisionId,
                    expectedModifiedTime = remoteDownload?.file?.modifiedTime
                )
                // Only mutate local DB and base snapshot AFTER Drive upload succeeds (NEW-02)
                if (hasRemote) {
                    BackupAndCsvManager.restoreFullBackupJson(db, dao, finalJson, context)
                }
                saveBaseSnapshot(context, finalJson)
                val ts = System.currentTimeMillis()
                GoogleDriveAuthManager.saveLastSyncTime(context, ts)
                return ts
            } catch (conflict: GoogleDriveAuthManager.DriveRevisionConflictException) {
                attempt += 1
                if (attempt >= maxAttempts) throw conflict
            }
        }
    }

    fun mergeBackupJson(
        baseJson: String?,
        remoteJson: String?,
        localJson: String,
        preferLocalOnTie: Boolean = true
    ): String {
        if (remoteJson.isNullOrBlank()) return localJson
        val remote = runCatching { JSONObject(remoteJson) }.getOrNull() ?: return localJson
        val local = runCatching { JSONObject(localJson) }.getOrNull() ?: return remoteJson
        val base = baseJson?.takeIf { it.isNotBlank() }?.let { runCatching { JSONObject(it) }.getOrNull() }
        return mergeBackupObjects(base, remote, local, preferLocalOnTie).toString(2)
    }

    fun mergeBackupObjects(
        base: JSONObject?,
        remote: JSONObject,
        local: JSONObject,
        preferLocalOnTie: Boolean = true,
        nowMs: Long = System.currentTimeMillis()
    ): JSONObject {
        val remoteTs = clampClockTs(remote.optLong("exportedAt", 0L), nowMs)
        val localTs = clampClockTs(local.optLong("exportedAt", nowMs), nowMs)

        val ctx = ClockContext(
            remoteClocks = remote.optJSONObject("syncFieldClocks") ?: JSONObject(),
            localClocks = local.optJSONObject("syncFieldClocks") ?: JSONObject(),
            mergedClocks = JSONObject(),
            remoteDeviceId = remote.optString("syncDeviceId", ""),
            localDeviceId = local.optString("syncDeviceId", ""),
            nowMs = nowMs
        )

        val idKey: (JSONObject) -> String = { it.opt("id")?.toString().orEmpty() }
        val titleKey: (JSONObject) -> String = {
            (it.optString("keyword").ifBlank { it.optString("title").ifBlank { it.optString("id") } }).lowercase()
        }
        val vaultKey: (JSONObject) -> String = {
            it.optString("canonicalId")
                .ifBlank { it.optString("rawId") }
                .ifBlank { it.optString("orderId") }
                .ifBlank { it.optString("id") }
        }
        val weightEntryKey: (JSONObject) -> String = {
            it.optString("id").ifBlank { it.optLong("dateMillis", 0L).toString() }
        }

        val mergedWeight = mergeWeightTracker(
            base?.optJSONObject("weightTracker"),
            remote.optJSONObject("weightTracker"),
            local.optJSONObject("weightTracker"),
            weightEntryKey, remoteTs, localTs, preferLocalOnTie, ctx
        )

        val mileageProfileKey: (JSONObject) -> String = {
            it.optString("name").trim().lowercase().ifBlank { it.optString("id") }
        }
        val mileageEntryKey: (JSONObject) -> String = {
            it.optString("id").ifBlank { "${it.optLong("dateMillis", 0L)}_${it.optDouble("odometerKm", 0.0)}" }
        }
        val mergedMileage = JSONObject().apply {
            val bM = base?.optJSONObject("mileage")
            val rM = remote.optJSONObject("mileage")
            val lM = local.optJSONObject("mileage")
            put("profiles", mergeKeyedArray(bM?.optJSONArray("profiles"), rM?.optJSONArray("profiles"), lM?.optJSONArray("profiles"), mileageProfileKey, remoteTs, localTs, preferLocalOnTie, "mileage.profiles", ctx))
            put("entries", mergeKeyedArray(bM?.optJSONArray("entries"), rM?.optJSONArray("entries"), lM?.optJSONArray("entries"), mileageEntryKey, remoteTs, localTs, preferLocalOnTie, "mileage.entries", ctx))
            if (rM?.has("vehicles") == true || lM?.has("vehicles") == true) {
                put("vehicles", mergeKeyedArray(bM?.optJSONArray("vehicles"), rM?.optJSONArray("vehicles"), lM?.optJSONArray("vehicles"), idKey, remoteTs, localTs, preferLocalOnTie, "mileage.vehicles", ctx))
            }
            if (rM?.has("logs") == true || lM?.has("logs") == true) {
                put("logs", mergeKeyedArray(bM?.optJSONArray("logs"), rM?.optJSONArray("logs"), lM?.optJSONArray("logs"), idKey, remoteTs, localTs, preferLocalOnTie, "mileage.logs", ctx))
            }
        }

        val mergedKhata = JSONObject().apply {
            val bK = base?.optJSONObject("businessKhataInventory")
            val rK = remote.optJSONObject("businessKhataInventory")
            val lK = local.optJSONObject("businessKhataInventory")
            put("khataEntries", mergeKeyedArray(bK?.optJSONArray("khataEntries"), rK?.optJSONArray("khataEntries"), lK?.optJSONArray("khataEntries"), idKey, remoteTs, localTs, preferLocalOnTie, "khata.entries", ctx))
            put("inventoryItems", mergeKeyedArray(bK?.optJSONArray("inventoryItems"), rK?.optJSONArray("inventoryItems"), lK?.optJSONArray("inventoryItems"), idKey, remoteTs, localTs, preferLocalOnTie, "khata.inventory", ctx))
        }

        return JSONObject().apply {
            put("app", "LedgeKit")
            put("version", max(remote.optInt("version", 4), local.optInt("version", 4)))
            put("schemaVersion", max(remote.optInt("schemaVersion", 13), local.optInt("schemaVersion", 13)))
            put("exportedAt", max(max(remoteTs, localTs), nowMs))
            if (ctx.localDeviceId.isNotBlank()) put("syncDeviceId", ctx.localDeviceId)
            put("wallets", mergeKeyedArray(base?.optJSONArray("wallets"), remote.optJSONArray("wallets"), local.optJSONArray("wallets"), idKey, remoteTs, localTs, preferLocalOnTie, "wallets", ctx))
            put("categories", mergeKeyedArray(base?.optJSONArray("categories"), remote.optJSONArray("categories"), local.optJSONArray("categories"), idKey, remoteTs, localTs, preferLocalOnTie, "categories", ctx))
            put("transactions", mergeTransactions(base?.optJSONArray("transactions"), remote.optJSONArray("transactions"), local.optJSONArray("transactions"), remoteTs, localTs, preferLocalOnTie, ctx))
            put("budgets", mergeKeyedArray(base?.optJSONArray("budgets"), remote.optJSONArray("budgets"), local.optJSONArray("budgets"), idKey, remoteTs, localTs, preferLocalOnTie, "budgets", ctx))
            put("goals", mergeKeyedArray(base?.optJSONArray("goals"), remote.optJSONArray("goals"), local.optJSONArray("goals"), idKey, remoteTs, localTs, preferLocalOnTie, "goals", ctx))
            put("associatedTitles", mergeKeyedArray(base?.optJSONArray("associatedTitles"), remote.optJSONArray("associatedTitles"), local.optJSONArray("associatedTitles"), titleKey, remoteTs, localTs, preferLocalOnTie, "associatedTitles", ctx))
            put("vaultOrders", mergeKeyedArray(base?.optJSONArray("vaultOrders"), remote.optJSONArray("vaultOrders"), local.optJSONArray("vaultOrders"), vaultKey, remoteTs, localTs, preferLocalOnTie, "vaultOrders", ctx))
            put("weightTracker", mergedWeight)
            put("recurringBills", mergeKeyedArray(base?.optJSONArray("recurringBills"), remote.optJSONArray("recurringBills"), local.optJSONArray("recurringBills"), idKey, remoteTs, localTs, preferLocalOnTie, "recurringBills", ctx))
            put("splitBills", mergeKeyedArray(base?.optJSONArray("splitBills"), remote.optJSONArray("splitBills"), local.optJSONArray("splitBills"), idKey, remoteTs, localTs, preferLocalOnTie, "splitBills", ctx))
            put("mileage", mergedMileage)
            put("businessKhataInventory", mergedKhata)
            put("debtManager", mergeDebtManager(base?.optJSONArray("debtManager"), remote.optJSONArray("debtManager"), local.optJSONArray("debtManager"), remoteTs, localTs, preferLocalOnTie, ctx))
            for (secKey in SecondaryStoresBackupHelper.OPTIONAL_SNAPSHOT_KEYS) {
                val mergedSec = mergeOptionalSecondaryObject(
                    base?.optJSONObject(secKey),
                    remote.optJSONObject(secKey),
                    local.optJSONObject(secKey),
                    remoteTs,
                    localTs,
                    preferLocalOnTie
                )
                if (mergedSec != null) {
                    put(secKey, mergedSec)
                }
            }
            put("syncFieldClocks", ctx.mergedClocks)
            put("checksumSha256", BackupAndCsvManager.computeBackupChecksum(this))
        }
    }

    private fun extractRecordMap(snap: JSONObject): Map<String, JSONObject> {
        val map = linkedMapOf<String, JSONObject>()
        fun addArray(prefix: String, arr: JSONArray?, keyFn: (JSONObject) -> String) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val k = keyFn(obj)
                if (k.isNotEmpty()) map["$prefix:$k"] = obj
            }
        }
        val idKey: (JSONObject) -> String = { it.opt("id")?.toString().orEmpty() }
        val titleKey: (JSONObject) -> String = {
            (it.optString("keyword").ifBlank { it.optString("title").ifBlank { it.optString("id") } }).lowercase()
        }
        val vaultKey: (JSONObject) -> String = {
            it.optString("canonicalId").ifBlank { it.optString("rawId") }.ifBlank { it.optString("orderId") }.ifBlank { it.optString("id") }
        }
        val weightKey: (JSONObject) -> String = { it.optString("id").ifBlank { it.optLong("dateMillis", 0L).toString() } }

        addArray("wallets", snap.optJSONArray("wallets"), idKey)
        addArray("categories", snap.optJSONArray("categories"), idKey)
        addArray("transactions", snap.optJSONArray("transactions"), idKey)
        addArray("budgets", snap.optJSONArray("budgets"), idKey)
        addArray("goals", snap.optJSONArray("goals"), idKey)
        addArray("associatedTitles", snap.optJSONArray("associatedTitles"), titleKey)
        addArray("vaultOrders", snap.optJSONArray("vaultOrders"), vaultKey)
        addArray("recurringBills", snap.optJSONArray("recurringBills"), idKey)
        addArray("splitBills", snap.optJSONArray("splitBills"), idKey)

        snap.optJSONObject("weightTracker")?.let { w ->
            map["weightTracker:meta"] = JSONObject().apply {
                if (w.has("version")) put("version", w.opt("version"))
                if (w.has("heightCm")) put("heightCm", w.opt("heightCm"))
                if (w.has("targetKg")) put("targetKg", w.opt("targetKg"))
            }
            addArray("weightTracker.profiles", w.optJSONArray("profiles")) { it.optString("name").trim().lowercase().ifBlank { it.optString("id") } }
            addArray("weightTracker.entries", w.optJSONArray("entries"), weightKey)
        }
        snap.optJSONObject("mileage")?.let { m ->
            addArray("mileage.profiles", m.optJSONArray("profiles")) { it.optString("name").trim().lowercase().ifBlank { it.optString("id") } }
            addArray("mileage.entries", m.optJSONArray("entries")) { it.optString("id").ifBlank { "${it.optLong("dateMillis", 0L)}_${it.optDouble("odometerKm", 0.0)}" } }
            addArray("mileage.vehicles", m.optJSONArray("vehicles"), idKey)
            addArray("mileage.logs", m.optJSONArray("logs"), idKey)
        }
        snap.optJSONObject("businessKhataInventory")?.let { k ->
            addArray("khata.entries", k.optJSONArray("khataEntries"), idKey)
            addArray("khata.inventory", k.optJSONArray("inventoryItems"), idKey)
        }
        snap.optJSONArray("debtManager")?.let { people ->
            for (i in 0 until people.length()) {
                val p = people.optJSONObject(i) ?: continue
                val pk = p.optString("name").trim().lowercase().ifBlank { p.optString("id") }
                if (pk.isEmpty()) continue
                map["debtManager:$pk"] = copyWithoutKey(p, "entries")
                addArray("debtManager:$pk:entry", p.optJSONArray("entries"), idKey)
            }
        }
        return map
    }

    private fun mergeWeightTracker(
        bW: JSONObject?,
        rW: JSONObject?,
        lW: JSONObject?,
        weightEntryKey: (JSONObject) -> String,
        remoteTs: Long,
        localTs: Long,
        preferLocalOnTie: Boolean,
        ctx: ClockContext
    ): JSONObject {
        val meta = mergeObjectFields(
            bW?.let { copyOnlyKeys(it, "version", "heightCm", "targetKg") },
            rW?.let { copyOnlyKeys(it, "version", "heightCm", "targetKg") },
            lW?.let { copyOnlyKeys(it, "version", "heightCm", "targetKg") },
            remoteTs, localTs, preferLocalOnTie, "weightTracker:meta", ctx
        )
        if (!meta.has("version")) meta.put("version", 2)
        val rWtTs = clampClockTs(rW?.optLong("updatedAt", 0L) ?: 0L, ctx.nowMs)
        val lWtTs = clampClockTs(lW?.optLong("updatedAt", 0L) ?: 0L, ctx.nowMs)
        meta.put("updatedAt", max(max(rWtTs, lWtTs), ctx.nowMs))
        if (!meta.has("heightCm")) meta.put("heightCm", 172.0)
        if (!meta.has("targetKg")) meta.put("targetKg", 70.0)
        fun toPersonSet(arr: JSONArray?): LinkedHashSet<String> {
            val set = linkedSetOf<String>()
            if (arr != null) for (i in 0 until arr.length()) arr.optString(i).trim().takeIf { it.isNotEmpty() }?.let { set.add(it) }
            return set
        }
        val bPersons = toPersonSet(bW?.optJSONArray("persons"))
        val rPersons = toPersonSet(rW?.optJSONArray("persons"))
        val lPersons = toPersonSet(lW?.optJSONArray("persons"))
        val personSet = linkedSetOf<String>()
        (rPersons + lPersons).forEach { name ->
            val inR = name in rPersons
            val inL = name in lPersons
            val inB = name in bPersons
            if ((inR && inL) || (!inB && (inR || inL))) personSet.add(name)
        }
        if (personSet.isNotEmpty()) meta.put("persons", JSONArray(personSet.toList()))
        val profileKey: (JSONObject) -> String = { it.optString("name").trim().lowercase().ifBlank { it.optString("id") } }
        val mergedProfiles = mergeKeyedArray(
            bW?.optJSONArray("profiles"), rW?.optJSONArray("profiles"), lW?.optJSONArray("profiles"),
            profileKey, remoteTs, localTs, preferLocalOnTie, "weightTracker.profiles", ctx
        )
        if (mergedProfiles.length() > 0) meta.put("profiles", mergedProfiles)
        meta.put(
            "entries",
            mergeKeyedArray(
                bW?.optJSONArray("entries"), rW?.optJSONArray("entries"), lW?.optJSONArray("entries"),
                weightEntryKey, remoteTs, localTs, preferLocalOnTie, "weightTracker.entries", ctx
            )
        )
        return meta
    }

    private fun mergeObjectFields(
        base: JSONObject?,
        remote: JSONObject?,
        local: JSONObject?,
        remoteTs: Long,
        localTs: Long,
        preferLocalOnTie: Boolean,
        recordKey: String,
        ctx: ClockContext,
        localRecordKey: String = recordKey
    ): JSONObject {
        if (remote == null && local == null) return JSONObject()
        if (remote == null) return JSONObject(local.toString())
        if (local == null) return JSONObject(remote.toString())

        val recRemoteTs = clampClockTs(extractRecordTs(remote, remoteTs), ctx.nowMs)
        val recLocalTs = clampClockTs(extractRecordTs(local, localTs), ctx.nowMs)
        val rFieldMap = ctx.remoteClocks.optJSONObject(recordKey)
        val lFieldMap = ctx.localClocks.optJSONObject(localRecordKey)
        val mergedFieldMap = JSONObject()

        val allKeys = linkedSetOf<String>()
        remote.keys().forEachRemaining { allKeys.add(it) }
        local.keys().forEachRemaining { allKeys.add(it) }

        val out = JSONObject()
        for (k in allKeys) {
            val rVal = if (remote.has(k)) remote.opt(k) else null
            val lVal = if (local.has(k)) local.opt(k) else null
            val rClockTs = clampClockTs(rFieldMap?.optLong(k, 0L) ?: 0L, ctx.nowMs)
            val lClockTs = clampClockTs(lFieldMap?.optLong(k, 0L) ?: 0L, ctx.nowMs)
            val rFieldTs = when {
                rClockTs > 0L -> rClockTs
                lClockTs > 0L -> 0L
                else -> recRemoteTs
            }
            val lFieldTs = when {
                lClockTs > 0L -> lClockTs
                rClockTs > 0L -> 0L
                else -> recLocalTs
            }

            if (jsonValuesEqual(rVal, lVal)) {
                if (lVal != null) out.put(k, lVal)
                val maxClock = max(rClockTs, lClockTs)
                if (maxClock > 0L) mergedFieldMap.put(k, maxClock)
                continue
            }

            val picked: PickedValue = if (base != null && base.has(k)) {
                val bVal = base.opt(k)
                val lChanged = !jsonValuesEqual(lVal, bVal)
                val rChanged = !jsonValuesEqual(rVal, bVal)
                when {
                    lChanged && !rChanged -> PickedValue(lVal, lFieldTs)
                    rChanged && !lChanged -> PickedValue(rVal, rFieldTs)
                    else -> pickLatestField(rVal, lVal, rFieldTs, lFieldTs, ctx, preferLocalOnTie)
                }
            } else {
                when {
                    isEmptyValue(rVal) && !isEmptyValue(lVal) -> {
                        if (rVal is String && rVal.isEmpty() && rClockTs > 0L && rFieldTs > lFieldTs) {
                            PickedValue(rVal, rFieldTs)
                        } else {
                            PickedValue(lVal, lFieldTs)
                        }
                    }
                    isEmptyValue(lVal) && !isEmptyValue(rVal) -> {
                        if (lVal is String && lVal.isEmpty() && lClockTs > 0L && lFieldTs > rFieldTs) {
                            PickedValue(lVal, lFieldTs)
                        } else {
                            PickedValue(rVal, rFieldTs)
                        }
                    }
                    else -> pickLatestField(rVal, lVal, rFieldTs, lFieldTs, ctx, preferLocalOnTie)
                }
            }
            if (picked.value != null) out.put(k, picked.value)
            if (picked.ts > 0L) mergedFieldMap.put(k, picked.ts)
        }

        if (mergedFieldMap.length() > 0) ctx.mergedClocks.put(recordKey, mergedFieldMap)
        syncPaiseMirror(out, base, mergedFieldMap, "amountPaise", "amount")
        syncPaiseMirror(out, base, mergedFieldMap, "initialBalancePaise", "initialBalance")
        syncPaiseMirror(out, base, mergedFieldMap, "limitAmountPaise", "limitAmount")
        syncPaiseMirror(out, base, mergedFieldMap, "targetAmountPaise", "targetAmount")
        syncPaiseMirror(out, base, mergedFieldMap, "savedAmountPaise", "savedAmount")
        return out
    }

    private fun copySingleSideClock(sourceClocks: JSONObject, mergedClocks: JSONObject, srcKey: String, dstKey: String = srcKey) {
        sourceClocks.optJSONObject(srcKey)?.let {
            mergedClocks.put(dstKey, JSONObject(it.toString()))
        }
    }

    private fun mergeKeyedArray(
        baseArr: JSONArray?,
        remoteArr: JSONArray?,
        localArr: JSONArray?,
        keyFn: (JSONObject) -> String,
        remoteTs: Long,
        localTs: Long,
        preferLocalOnTie: Boolean,
        prefix: String,
        ctx: ClockContext
    ): JSONArray {
        val bMap = indexByKey(baseArr, keyFn)
        val rMap = indexByKey(remoteArr, keyFn)
        val lMap = indexByKey(localArr, keyFn)

        val allKeys = linkedSetOf<String>()
        allKeys.addAll(rMap.keys)
        allKeys.addAll(lMap.keys)

        val out = JSONArray()
        for (k in allKeys) {
            val bItem = bMap[k]
            val rItem = rMap[k]
            val lItem = lMap[k]
            val rk = "$prefix:$k"
            when {
                rItem != null && lItem != null ->
                    out.put(mergeObjectFields(bItem, rItem, lItem, remoteTs, localTs, preferLocalOnTie, rk, ctx))
                lItem != null && rItem == null -> if (bItem == null) {
                    out.put(JSONObject(lItem.toString()))
                    copySingleSideClock(ctx.localClocks, ctx.mergedClocks, rk)
                }
                rItem != null && lItem == null -> if (bItem == null) {
                    out.put(JSONObject(rItem.toString()))
                    copySingleSideClock(ctx.remoteClocks, ctx.mergedClocks, rk)
                }
            }
        }
        return out
    }

    private fun mergeTransactions(
        baseArr: JSONArray?,
        remoteArr: JSONArray?,
        localArr: JSONArray?,
        remoteTs: Long,
        localTs: Long,
        preferLocalOnTie: Boolean,
        ctx: ClockContext
    ): JSONArray {
        val keyFn: (JSONObject) -> String = { it.opt("id")?.toString().orEmpty() }
        val bMap = indexByKey(baseArr, keyFn)
        val rMap = indexByKey(remoteArr, keyFn)
        val lMap = indexByKey(localArr, keyFn)

        var maxId = 0L
        listOf(baseArr, remoteArr, localArr).forEach { arr ->
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val id = arr.optJSONObject(i)?.optLong("id", 0L) ?: 0L
                    if (id > maxId) maxId = id
                }
            }
        }

        val allKeys = linkedSetOf<String>()
        allKeys.addAll(rMap.keys)
        allKeys.addAll(lMap.keys)

        // Order-independent pre-pass to pair re-indexed cross-device transactions (AND-11)
        val localToRemote = hashMapOf<String, String>()
        val remoteToLocal = hashMapOf<String, String>()
        for ((lk, lItem) in lMap) {
            val bItem = bMap[lk]
            val sameIdRemote = rMap[lk]
            if (sameIdRemote != null && sameTxIdentity(sameIdRemote, lItem)) continue
            if (bItem != null && sameIdRemote == null) continue
            val remoteCollidedWithBase = bItem != null && sameIdRemote != null && !sameTxIdentity(sameIdRemote, bItem)
            val matchEntry = rMap.entries.firstOrNull { (rk, rItem) ->
                rk != lk && rk !in remoteToLocal && rk !in lMap &&
                    (sameTxIdentity(rItem, lItem) || (remoteCollidedWithBase && bItem != null && sameTxIdentity(rItem, bItem)))
            }
            if (matchEntry != null) {
                localToRemote[lk] = matchEntry.key
                remoteToLocal[matchEntry.key] = lk
            }
        }

        val mergedList = mutableListOf<JSONObject>()
        for (k in allKeys) {
            val bItem = bMap[k]
            val rItem = rMap[k]
            val lItem = lMap[k]
            val rk = "transactions:$k"

            val pairedLk = remoteToLocal[k]
            if (pairedLk != null && rItem != null) {
                val pairedL = lMap[pairedLk]
                if (pairedL != null) {
                    val alignedLocal = JSONObject(pairedL.toString()).apply { put("id", rItem.optLong("id")) }
                    val alignedBase = bMap[pairedLk]?.let { JSONObject(it.toString()).apply { put("id", rItem.optLong("id")) } }
                    mergedList.add(
                        mergeObjectFields(
                            alignedBase, rItem, alignedLocal, remoteTs, localTs, preferLocalOnTie,
                            rk, ctx, localRecordKey = "transactions:$pairedLk"
                        )
                    )
                    continue
                }
            }
            if (k in localToRemote) {
                if (rItem != null && (bItem == null || (lItem != null && !sameTxIdentity(rItem, lItem)))) {
                    mergedList.add(JSONObject(rItem.toString()))
                    copySingleSideClock(ctx.remoteClocks, ctx.mergedClocks, rk)
                }
                continue
            }

            when {
                rItem != null && lItem != null -> {
                    if (bItem != null || sameTxIdentity(rItem, lItem)) {
                        mergedList.add(mergeObjectFields(bItem, rItem, lItem, remoteTs, localTs, preferLocalOnTie, rk, ctx))
                    } else {
                        mergedList.add(JSONObject(lItem.toString()))
                        copySingleSideClock(ctx.localClocks, ctx.mergedClocks, rk)
                        maxId += 1L
                        mergedList.add(JSONObject(rItem.toString()).apply { put("id", maxId) })
                        copySingleSideClock(ctx.remoteClocks, ctx.mergedClocks, rk, "transactions:$maxId")
                    }
                }
                lItem != null && rItem == null -> if (bItem == null) {
                    mergedList.add(JSONObject(lItem.toString()))
                    copySingleSideClock(ctx.localClocks, ctx.mergedClocks, rk)
                }
                rItem != null && lItem == null -> if (bItem == null) {
                    mergedList.add(JSONObject(rItem.toString()))
                    copySingleSideClock(ctx.remoteClocks, ctx.mergedClocks, rk)
                }
            }
        }

        mergedList.sortByDescending { it.optLong("dateMillis", 0L) }
        return JSONArray().apply { mergedList.forEach { put(it) } }
    }

    private fun mergeDebtManager(
        baseArr: JSONArray?,
        remoteArr: JSONArray?,
        localArr: JSONArray?,
        remoteTs: Long,
        localTs: Long,
        preferLocalOnTie: Boolean,
        ctx: ClockContext
    ): JSONArray {
        val remoteIds = hashSetOf<String>().apply {
            if (remoteArr != null) for (i in 0 until remoteArr.length()) remoteArr.optJSONObject(i)?.optString("id")?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
        }
        val localIds = hashSetOf<String>().apply {
            if (localArr != null) for (i in 0 until localArr.length()) localArr.optJSONObject(i)?.optString("id")?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
        }
        val sharedIds = remoteIds.intersect(localIds)
        val normKey: (JSONObject) -> String = { p ->
            val idVal = p.optString("id").trim()
            if (idVal in sharedIds) "id:$idVal" else p.optString("name").trim().lowercase().ifBlank { idVal }
        }
        val bMap = indexByKey(baseArr, normKey)
        val rMap = indexByKey(remoteArr, normKey)
        val lMap = indexByKey(localArr, normKey)

        val allKeys = linkedSetOf<String>()
        allKeys.addAll(rMap.keys)
        allKeys.addAll(lMap.keys)

        val out = JSONArray()
        for (k in allKeys) {
            val bP = bMap[k]
            val rP = rMap[k]
            val lP = lMap[k]
            val entryPrefix = "debtManager:$k:entry"
            when {
                rP != null && lP != null -> {
                    val mergedEntries = mergeKeyedArray(
                        bP?.optJSONArray("entries"),
                        rP.optJSONArray("entries"),
                        lP.optJSONArray("entries"),
                        { it.optString("id") },
                        remoteTs, localTs, preferLocalOnTie, entryPrefix, ctx
                    )
                    if (mergedEntries.length() > 0) {
                        val meta = mergeObjectFields(
                            bP?.let { copyWithoutKey(it, "entries") },
                            copyWithoutKey(rP, "entries"),
                            copyWithoutKey(lP, "entries"),
                            remoteTs, localTs, preferLocalOnTie, "debtManager:$k", ctx
                        )
                        meta.put("entries", sortByDateDesc(mergedEntries))
                        out.put(meta)
                    }
                }
                lP != null && rP == null -> {
                    val kept = keepNewEntriesAfterDelete(bP, lP, ctx.localClocks, ctx.mergedClocks, k)
                    if (kept != null) out.put(kept)
                }
                rP != null && lP == null -> {
                    val kept = keepNewEntriesAfterDelete(bP, rP, ctx.remoteClocks, ctx.mergedClocks, k)
                    if (kept != null) out.put(kept)
                }
            }
        }
        return out
    }

    private fun keepNewEntriesAfterDelete(
        basePerson: JSONObject?,
        survivingPerson: JSONObject,
        sourceClocks: JSONObject,
        mergedClocks: JSONObject,
        personKey: String
    ): JSONObject? {
        if (basePerson == null) {
            copySingleSideClock(sourceClocks, mergedClocks, "debtManager:$personKey")
            val entries = survivingPerson.optJSONArray("entries")
            if (entries != null) {
                for (i in 0 until entries.length()) {
                    val eid = entries.optJSONObject(i)?.optString("id").orEmpty()
                    if (eid.isNotEmpty()) copySingleSideClock(sourceClocks, mergedClocks, "debtManager:$personKey:entry:$eid")
                }
            }
            return JSONObject(survivingPerson.toString())
        }
        val baseIds = hashSetOf<String>()
        val bEntries = basePerson.optJSONArray("entries")
        if (bEntries != null) {
            for (i in 0 until bEntries.length()) {
                bEntries.optJSONObject(i)?.optString("id")?.let { baseIds.add(it) }
            }
        }
        val newEntries = JSONArray()
        val sEntries = survivingPerson.optJSONArray("entries")
        if (sEntries != null) {
            for (i in 0 until sEntries.length()) {
                val e = sEntries.optJSONObject(i) ?: continue
                val eid = e.optString("id")
                if (!baseIds.contains(eid)) {
                    newEntries.put(JSONObject(e.toString()))
                    copySingleSideClock(sourceClocks, mergedClocks, "debtManager:$personKey:entry:$eid")
                }
            }
        }
        if (newEntries.length() == 0) return null
        return copyWithoutKey(survivingPerson, "entries").apply { put("entries", newEntries) }
    }

    private fun sameTxIdentity(a: JSONObject, b: JSONObject): Boolean {
        val aOrd = a.optString("sourceOrderId")
        val bOrd = b.optString("sourceOrderId")
        if (aOrd.isNotBlank() && bOrd.isNotBlank() && aOrd == bOrd) return true
        return a.optString("type") == b.optString("type") &&
            a.optLong("amountPaise", 0L) == b.optLong("amountPaise", 0L) &&
            a.optLong("dateMillis", 0L) == b.optLong("dateMillis", 0L) &&
            a.optString("title").trim().equals(b.optString("title").trim(), ignoreCase = true)
    }

    private fun indexByKey(arr: JSONArray?, keyFn: (JSONObject) -> String): LinkedHashMap<String, JSONObject> {
        val map = linkedMapOf<String, JSONObject>()
        if (arr == null) return map
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val k = keyFn(obj)
            if (k.isNotEmpty()) map[k] = obj
        }
        return map
    }

    private fun sortByDateDesc(arr: JSONArray): JSONArray {
        val list = mutableListOf<JSONObject>()
        for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { list.add(it) }
        list.sortByDescending { it.optLong("dateMillis", 0L) }
        return JSONArray().apply { list.forEach { put(it) } }
    }

    private fun extractRecordTs(obj: JSONObject, fallbackTs: Long): Long {
        val u = obj.optLong("updatedAt", 0L)
        if (u > 0L) return u
        val d = obj.optLong("dateMillis", 0L)
        return if (d > 0L) d else fallbackTs
    }

    private fun pickLatestField(
        remoteVal: Any?,
        localVal: Any?,
        remoteTs: Long,
        localTs: Long,
        ctx: ClockContext,
        preferLocalOnTie: Boolean
    ): PickedValue {
        return when {
            localTs > remoteTs -> PickedValue(localVal, localTs)
            remoteTs > localTs -> PickedValue(remoteVal, remoteTs)
            ctx.localDeviceId.isNotBlank() && ctx.remoteDeviceId.isNotBlank() && ctx.localDeviceId != ctx.remoteDeviceId ->
                if (ctx.localDeviceId > ctx.remoteDeviceId) PickedValue(localVal, localTs) else PickedValue(remoteVal, remoteTs)
            preferLocalOnTie -> PickedValue(localVal, localTs)
            else -> PickedValue(remoteVal, remoteTs)
        }
    }

    private fun isEmptyValue(v: Any?): Boolean =
        v == null || v == JSONObject.NULL || (v is String && v.isEmpty())

    private fun jsonValuesEqual(a: Any?, b: Any?): Boolean {
        if (a === b) return true
        val aNull = a == null || a == JSONObject.NULL
        val bNull = b == null || b == JSONObject.NULL
        if (aNull || bNull) return aNull && bNull
        return when {
            a is Number && b is Number -> if (a is Long && b is Long) a == b else a.toDouble() == b.toDouble()
            a is Boolean && b is Boolean -> a == b
            a is String && b is String -> a == b
            a is JSONObject && b is JSONObject -> jsonObjectsEqual(a, b)
            a is JSONArray && b is JSONArray -> jsonArraysEqual(a, b)
            else -> false
        }
    }

    private fun jsonObjectsEqual(a: JSONObject, b: JSONObject): Boolean {
        if (a.length() != b.length()) return false
        val keys = a.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (!b.has(k) || !jsonValuesEqual(a.opt(k), b.opt(k))) return false
        }
        return true
    }

    private fun jsonArraysEqual(a: JSONArray, b: JSONArray): Boolean {
        if (a.length() != b.length()) return false
        for (i in 0 until a.length()) {
            if (!jsonValuesEqual(a.opt(i), b.opt(i))) return false
        }
        return true
    }

    private fun syncPaiseMirror(
        obj: JSONObject,
        base: JSONObject?,
        mergedFieldMap: JSONObject,
        paiseKey: String,
        rupeesKey: String
    ) {
        if (!obj.has(paiseKey) || !obj.has(rupeesKey)) return
        val paise = obj.optLong(paiseKey, Long.MIN_VALUE)
        val rupeesRaw = obj.optDouble(rupeesKey, Double.NaN)
        if (paise == Long.MIN_VALUE || rupeesRaw.isNaN()) return
        val paiseFromRupees = (rupeesRaw * 100.0).roundToLong()
        if (paiseFromRupees == paise) return

        val paiseChanged = base != null && base.has(paiseKey) &&
            !jsonValuesEqual(obj.opt(paiseKey), base.opt(paiseKey))
        val rupeesChanged = base != null && base.has(rupeesKey) &&
            !jsonValuesEqual(obj.opt(rupeesKey), base.opt(rupeesKey))

        val useRupees = when {
            rupeesChanged && !paiseChanged -> true
            paiseChanged && !rupeesChanged -> false
            else -> mergedFieldMap.optLong(rupeesKey, 0L) > mergedFieldMap.optLong(paiseKey, 0L)
        }

        if (useRupees) {
            obj.put(paiseKey, paiseFromRupees)
            val rTs = mergedFieldMap.optLong(rupeesKey, 0L)
            if (rTs > 0L) mergedFieldMap.put(paiseKey, rTs)
        } else {
            val rupees = paise.toDouble() / 100.0
            obj.put(rupeesKey, rupees)
            val pTs = mergedFieldMap.optLong(paiseKey, 0L)
            if (pTs > 0L) mergedFieldMap.put(rupeesKey, pTs)
        }
    }

    private fun copyOnlyKeys(src: JSONObject, vararg keys: String): JSONObject {
        val out = JSONObject()
        for (k in keys) if (src.has(k)) out.put(k, src.opt(k))
        return out
    }

    private fun copyWithoutKey(src: JSONObject, excluded: String): JSONObject {
        val out = JSONObject()
        val iter = src.keys()
        while (iter.hasNext()) {
            val k = iter.next()
            if (k != excluded) out.put(k, src.opt(k))
        }
        return out
    }

    private fun mergeOptionalSecondaryObject(
        baseObj: JSONObject?,
        remoteObj: JSONObject?,
        localObj: JSONObject?,
        remoteTs: Long,
        localTs: Long,
        preferLocalOnTie: Boolean
    ): JSONObject? {
        if (remoteObj == null && localObj == null) return null
        if (remoteObj == null) return JSONObject(localObj.toString())
        if (localObj == null) return JSONObject(remoteObj.toString())
        if (jsonValuesEqual(remoteObj, localObj)) return JSONObject(localObj.toString())
        if (baseObj != null && jsonValuesEqual(remoteObj, baseObj)) return JSONObject(localObj.toString())
        if (baseObj != null && jsonValuesEqual(localObj, baseObj)) return JSONObject(remoteObj.toString())
        val pickLocal = localTs > remoteTs || (localTs == remoteTs && preferLocalOnTie)
        return JSONObject((if (pickLocal) localObj else remoteObj).toString())
    }

}
