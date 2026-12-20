package com.ledgekit.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

/**
 * Silent 3-way field-level Last-Write-Wins (LWW) merger for Google Drive sync.
 *
 * Rules (zero conflict prompts):
 * - Different fields modified on phone vs web -> both fields are merged into the record.
 * - Same field modified on both -> the newer timestamp overrides that field while other fields merge.
 * - New records added on both -> both kept (colliding auto-increment transaction IDs re-indexed).
 * - Deletions relative to the last synced baseline -> respected without resurrecting deleted items.
 */
object BackupSyncMerger {

    private const val BASE_SNAPSHOT_FILE = "ledgekit_drive_base_snapshot.json"

    fun loadBaseSnapshot(context: Context): String? = runCatching {
        val f = File(context.filesDir, BASE_SNAPSHOT_FILE)
        if (f.exists() && f.length() > 0L) f.readText(Charsets.UTF_8) else null
    }.getOrNull()

    fun saveBaseSnapshot(context: Context, json: String) {
        runCatching {
            val f = File(context.filesDir, BASE_SNAPSHOT_FILE)
            f.writeText(json, Charsets.UTF_8)
        }
    }

    fun mergeBackupJson(
        baseJson: String?,
        remoteJson: String,
        localJson: String,
        preferLocalOnTie: Boolean = true
    ): String {
        val base = baseJson?.let { runCatching { JSONObject(it) }.getOrNull() }
        val remote = JSONObject(remoteJson)
        val local = JSONObject(localJson)

        val remoteTs = remote.optLong("exportedAt", 0L)
        val localTs = local.optLong("exportedAt", System.currentTimeMillis())

        val out = JSONObject()
        out.put("app", "LedgeKit")
        out.put("version", maxOf(remote.optInt("version", 4), local.optInt("version", 4)))
        out.put("schemaVersion", maxOf(remote.optInt("schemaVersion", 11), local.optInt("schemaVersion", 11)))
        out.put("exportedAt", maxOf(remoteTs, localTs, System.currentTimeMillis()))

        val idKey: (JSONObject) -> String = { it.opt("id")?.toString().orEmpty() }
        val titleKey: (JSONObject) -> String = {
            (it.optString("keyword").ifBlank { it.optString("title").ifBlank { it.optString("id") } }).lowercase(Locale.ROOT)
        }
        val orderKey: (JSONObject) -> String = {
            it.optString("orderId").ifBlank { it.opt("id")?.toString().orEmpty() }
        }

        out.put("wallets", mergeKeyedArray(base?.optJSONArray("wallets"), remote.optJSONArray("wallets"), local.optJSONArray("wallets"), idKey, remoteTs, localTs, preferLocalOnTie))
        out.put("categories", mergeKeyedArray(base?.optJSONArray("categories"), remote.optJSONArray("categories"), local.optJSONArray("categories"), idKey, remoteTs, localTs, preferLocalOnTie))
        out.put("transactions", mergeTransactions(base?.optJSONArray("transactions"), remote.optJSONArray("transactions"), local.optJSONArray("transactions"), remoteTs, localTs, preferLocalOnTie))
        out.put("budgets", mergeKeyedArray(base?.optJSONArray("budgets"), remote.optJSONArray("budgets"), local.optJSONArray("budgets"), idKey, remoteTs, localTs, preferLocalOnTie))
        out.put("goals", mergeKeyedArray(base?.optJSONArray("goals"), remote.optJSONArray("goals"), local.optJSONArray("goals"), idKey, remoteTs, localTs, preferLocalOnTie))
        out.put("associatedTitles", mergeKeyedArray(base?.optJSONArray("associatedTitles"), remote.optJSONArray("associatedTitles"), local.optJSONArray("associatedTitles"), titleKey, remoteTs, localTs, preferLocalOnTie))
        out.put("vaultOrders", mergeKeyedArray(base?.optJSONArray("vaultOrders"), remote.optJSONArray("vaultOrders"), local.optJSONArray("vaultOrders"), orderKey, remoteTs, localTs, preferLocalOnTie))
        out.put("recurringBills", mergeKeyedArray(base?.optJSONArray("recurringBills"), remote.optJSONArray("recurringBills"), local.optJSONArray("recurringBills"), idKey, remoteTs, localTs, preferLocalOnTie))
        out.put("splitBills", mergeKeyedArray(base?.optJSONArray("splitBills"), remote.optJSONArray("splitBills"), local.optJSONArray("splitBills"), idKey, remoteTs, localTs, preferLocalOnTie))
        out.put("weightTracker", mergeWeightTracker(base?.optJSONObject("weightTracker"), remote.optJSONObject("weightTracker"), local.optJSONObject("weightTracker"), remoteTs, localTs, preferLocalOnTie))
        out.put("mileage", mergeMileage(base?.optJSONObject("mileage"), remote.optJSONObject("mileage"), local.optJSONObject("mileage"), remoteTs, localTs, preferLocalOnTie))
        out.put("businessKhataInventory", mergeKhata(base?.optJSONObject("businessKhataInventory"), remote.optJSONObject("businessKhataInventory"), local.optJSONObject("businessKhataInventory"), remoteTs, localTs, preferLocalOnTie))
        out.put("debtManager", mergeDebtManager(base?.optJSONArray("debtManager"), remote.optJSONArray("debtManager"), local.optJSONArray("debtManager"), remoteTs, localTs, preferLocalOnTie))

        return out.toString(2)
    }

    internal fun mergeObjectFields(
        baseObj: JSONObject?,
        remoteObj: JSONObject,
        localObj: JSONObject,
        remoteTs: Long,
        localTs: Long,
        preferLocalOnTie: Boolean
    ): JSONObject {
        val recRemoteTs = remoteObj.optLong("updatedAt", remoteObj.optLong("dateMillis", remoteTs))
        val recLocalTs = localObj.optLong("updatedAt", localObj.optLong("dateMillis", localTs))

        val keys = linkedSetOf<String>()
        remoteObj.keys().forEach { keys.add(it) }
        localObj.keys().forEach { keys.add(it) }

        val out = JSONObject()
        for (k in keys) {
            val rVal = if (remoteObj.has(k)) remoteObj.opt(k) else null
            val lVal = if (localObj.has(k)) localObj.opt(k) else null

            val chosen = when {
                jsonEquals(rVal, lVal) -> lVal
                baseObj != null && baseObj.has(k) -> {
                    val bVal = baseObj.opt(k)
                    val lChanged = !jsonEquals(lVal, bVal)
                    val rChanged = !jsonEquals(rVal, bVal)
                    when {
                        lChanged && !rChanged -> lVal
                        rChanged && !lChanged -> rVal
                        else -> pickLatest(rVal, lVal, recRemoteTs, recLocalTs, preferLocalOnTie)
                    }
                }
                isEmptyValue(rVal) && !isEmptyValue(lVal) -> lVal
                isEmptyValue(lVal) && !isEmptyValue(rVal) -> rVal
                else -> pickLatest(rVal, lVal, recRemoteTs, recLocalTs, preferLocalOnTie)
            }
            if (chosen != null) out.put(k, chosen)
        }

        syncPaiseAndRupees(out, "amountPaise", "amount")
        syncPaiseAndRupees(out, "initialBalancePaise", "initialBalance")
        syncPaiseAndRupees(out, "limitAmountPaise", "limitAmount")
        syncPaiseAndRupees(out, "targetAmountPaise", "targetAmount")
        syncPaiseAndRupees(out, "savedAmountPaise", "savedAmount")
        return out
    }

    private fun syncPaiseAndRupees(obj: JSONObject, paiseKey: String, rupeeKey: String) {
        if (obj.has(paiseKey) && obj.has(rupeeKey)) {
            val paise = obj.optLong(paiseKey, 0L)
            obj.put(rupeeKey, paise / 100.0)
        }
    }

    private fun pickLatest(
        remoteVal: Any?,
        localVal: Any?,
        remoteTs: Long,
        localTs: Long,
        preferLocalOnTie: Boolean
    ): Any? = when {
        localTs > remoteTs -> localVal
        remoteTs > localTs -> remoteVal
        preferLocalOnTie -> localVal
        else -> remoteVal
    }

    private fun isEmptyValue(v: Any?): Boolean =
        v == null || v == JSONObject.NULL || (v is String && v.isEmpty())

    private fun jsonEquals(a: Any?, b: Any?): Boolean {
        if (a === b) return true
        if (a == null || a == JSONObject.NULL) return b == null || b == JSONObject.NULL
        if (b == null || b == JSONObject.NULL) return false
        if (a is Number && b is Number) return a.toDouble() == b.toDouble()
        return a.toString() == b.toString()
    }

    private fun toObjectMap(arr: JSONArray?, keyFn: (JSONObject) -> String): LinkedHashMap<String, JSONObject> {
        val map = linkedMapOf<String, JSONObject>()
        if (arr == null) return map
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val k = keyFn(obj)
            if (k.isNotEmpty()) map[k] = obj
        }
        return map
    }

    private fun mergeKeyedArray(
        baseArr: JSONArray?,
        remoteArr: JSONArray?,
        localArr: JSONArray?,
        keyFn: (JSONObject) -> String,
        remoteTs: Long,
        localTs: Long,
        preferLocalOnTie: Boolean
    ): JSONArray {
        val bMap = toObjectMap(baseArr, keyFn)
        val rMap = toObjectMap(remoteArr, keyFn)
        val lMap = toObjectMap(localArr, keyFn)

        val allKeys = linkedSetOf<String>()
        allKeys.addAll(rMap.keys)
        allKeys.addAll(lMap.keys)

        val out = JSONArray()
        for (k in allKeys) {
            val bItem = bMap[k]
            val rItem = rMap[k]
            val lItem = lMap[k]
            when {
                rItem != null && lItem != null ->
                    out.put(mergeObjectFields(bItem, rItem, lItem, remoteTs, localTs, preferLocalOnTie))
                lItem != null -> if (bItem == null) out.put(JSONObject(lItem.toString()))
                rItem != null -> if (bItem == null) out.put(JSONObject(rItem.toString()))
            }
        }
        return out
    }

    private fun sameTxIdentity(a: JSONObject, b: JSONObject): Boolean {
        val srcA = a.optString("sourceOrderId")
        val srcB = b.optString("sourceOrderId")
        if (srcA.isNotBlank() && srcB.isNotBlank() && srcA == srcB) return true
        return a.optString("type") == b.optString("type") &&
            a.optLong("amountPaise", -1L) == b.optLong("amountPaise", -2L) &&
            a.optLong("dateMillis", -1L) == b.optLong("dateMillis", -2L) &&
            a.optString("title").trim().equals(b.optString("title").trim(), ignoreCase = true)
    }

    private fun mergeTransactions(
        baseArr: JSONArray?,
        remoteArr: JSONArray?,
        localArr: JSONArray?,
        remoteTs: Long,
        localTs: Long,
        preferLocalOnTie: Boolean
    ): JSONArray {
        val idKey: (JSONObject) -> String = { it.opt("id")?.toString().orEmpty() }
        val bMap = toObjectMap(baseArr, idKey)
        val rMap = toObjectMap(remoteArr, idKey)
        val lMap = toObjectMap(localArr, idKey)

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

        val rows = mutableListOf<JSONObject>()
        for (k in allKeys) {
            val bItem = bMap[k]
            val rItem = rMap[k]
            val lItem = lMap[k]
            when {
                rItem != null && lItem != null -> {
                    if (bItem != null || sameTxIdentity(rItem, lItem)) {
                        rows.add(mergeObjectFields(bItem, rItem, lItem, remoteTs, localTs, preferLocalOnTie))
                    } else {
                        rows.add(JSONObject(lItem.toString()))
                        maxId += 1L
                        val copy = JSONObject(rItem.toString())
                        copy.put("id", maxId)
                        rows.add(copy)
                    }
                }
                lItem != null -> if (bItem == null) rows.add(JSONObject(lItem.toString()))
                rItem != null -> if (bItem == null) rows.add(JSONObject(rItem.toString()))
            }
        }
        rows.sortByDescending { it.optLong("dateMillis", 0L) }
        val out = JSONArray()
        rows.forEach { out.put(it) }
        return out
    }

    private fun mergeDebtManager(
        baseArr: JSONArray?,
        remoteArr: JSONArray?,
        localArr: JSONArray?,
        remoteTs: Long,
        localTs: Long,
        preferLocalOnTie: Boolean
    ): JSONArray {
        val personKey: (JSONObject) -> String = {
            it.optString("name").trim().lowercase(Locale.ROOT).ifBlank { it.optString("id") }
        }
        val entryKey: (JSONObject) -> String = { it.optString("id") }

        val bMap = toObjectMap(baseArr, personKey)
        val rMap = toObjectMap(remoteArr, personKey)
        val lMap = toObjectMap(localArr, personKey)

        val allKeys = linkedSetOf<String>()
        allKeys.addAll(rMap.keys)
        allKeys.addAll(lMap.keys)

        val out = JSONArray()
        for (k in allKeys) {
            val bP = bMap[k]
            val rP = rMap[k]
            val lP = lMap[k]

            when {
                rP != null && lP != null -> {
                    val mergedEntries = mergeKeyedArray(
                        bP?.optJSONArray("entries"),
                        rP.optJSONArray("entries"),
                        lP.optJSONArray("entries"),
                        entryKey,
                        remoteTs,
                        localTs,
                        preferLocalOnTie
                    )
                    if (mergedEntries.length() > 0) {
                        val bMeta = bP?.let { JSONObject(it.toString()).apply { remove("entries") } }
                        val rMeta = JSONObject(rP.toString()).apply { remove("entries") }
                        val lMeta = JSONObject(lP.toString()).apply { remove("entries") }
                        val mergedPerson = mergeObjectFields(bMeta, rMeta, lMeta, remoteTs, localTs, preferLocalOnTie)
                        mergedPerson.put("entries", mergedEntries)
                        out.put(mergedPerson)
                    }
                }
                lP != null -> {
                    if (bP == null) {
                        out.put(JSONObject(lP.toString()))
                    } else {
                        val bIds = toObjectMap(bP.optJSONArray("entries"), entryKey).keys
                        val kept = JSONArray()
                        val lEntries = lP.optJSONArray("entries")
                        if (lEntries != null) {
                            for (i in 0 until lEntries.length()) {
                                val e = lEntries.optJSONObject(i) ?: continue
                                if (entryKey(e) !in bIds) kept.put(e)
                            }
                        }
                        if (kept.length() > 0) {
                            val copy = JSONObject(lP.toString())
                            copy.put("entries", kept)
                            out.put(copy)
                        }
                    }
                }
                rP != null -> {
                    if (bP == null) {
                        out.put(JSONObject(rP.toString()))
                    } else {
                        val bIds = toObjectMap(bP.optJSONArray("entries"), entryKey).keys
                        val kept = JSONArray()
                        val rEntries = rP.optJSONArray("entries")
                        if (rEntries != null) {
                            for (i in 0 until rEntries.length()) {
                                val e = rEntries.optJSONObject(i) ?: continue
                                if (entryKey(e) !in bIds) kept.put(e)
                            }
                        }
                        if (kept.length() > 0) {
                            val copy = JSONObject(rP.toString())
                            copy.put("entries", kept)
                            out.put(copy)
                        }
                    }
                }
            }
        }
        return out
    }

    private fun mergeWeightTracker(
        baseObj: JSONObject?,
        remoteObj: JSONObject?,
        localObj: JSONObject?,
        remoteTs: Long,
        localTs: Long,
        preferLocalOnTie: Boolean
    ): JSONObject {
        val out = when {
            remoteObj != null && localObj != null -> {
                val bM = baseObj?.let { JSONObject(it.toString()).apply { remove("entries") } }
                val rM = JSONObject(remoteObj.toString()).apply { remove("entries") }
                val lM = JSONObject(localObj.toString()).apply { remove("entries") }
                mergeObjectFields(bM, rM, lM, remoteTs, localTs, preferLocalOnTie)
            }
            localObj != null -> JSONObject(localObj.toString())
            remoteObj != null -> JSONObject(remoteObj.toString())
            else -> JSONObject()
        }
        val keyFn: (JSONObject) -> String = { it.optString("id").ifBlank { it.optString("dateMillis") } }
        out.put(
            "entries",
            mergeKeyedArray(
                baseObj?.optJSONArray("entries"),
                remoteObj?.optJSONArray("entries"),
                localObj?.optJSONArray("entries"),
                keyFn,
                remoteTs,
                localTs,
                preferLocalOnTie
            )
        )
        return out
    }

    private fun mergeMileage(
        baseObj: JSONObject?,
        remoteObj: JSONObject?,
        localObj: JSONObject?,
        remoteTs: Long,
        localTs: Long,
        preferLocalOnTie: Boolean
    ): JSONObject {
        val idKey: (JSONObject) -> String = { it.opt("id")?.toString().orEmpty() }
        val out = JSONObject()
        out.put("vehicles", mergeKeyedArray(baseObj?.optJSONArray("vehicles"), remoteObj?.optJSONArray("vehicles"), localObj?.optJSONArray("vehicles"), idKey, remoteTs, localTs, preferLocalOnTie))
        out.put("logs", mergeKeyedArray(baseObj?.optJSONArray("logs"), remoteObj?.optJSONArray("logs"), localObj?.optJSONArray("logs"), idKey, remoteTs, localTs, preferLocalOnTie))
        return out
    }

    private fun mergeKhata(
        baseObj: JSONObject?,
        remoteObj: JSONObject?,
        localObj: JSONObject?,
        remoteTs: Long,
        localTs: Long,
        preferLocalOnTie: Boolean
    ): JSONObject {
        val idKey: (JSONObject) -> String = { it.opt("id")?.toString().orEmpty() }
        val out = JSONObject()
        out.put("khataEntries", mergeKeyedArray(baseObj?.optJSONArray("khataEntries"), remoteObj?.optJSONArray("khataEntries"), localObj?.optJSONArray("khataEntries"), idKey, remoteTs, localTs, preferLocalOnTie))
        out.put("inventoryItems", mergeKeyedArray(baseObj?.optJSONArray("inventoryItems"), remoteObj?.optJSONArray("inventoryItems"), localObj?.optJSONArray("inventoryItems"), idKey, remoteTs, localTs, preferLocalOnTie))
        return out
    }
}
