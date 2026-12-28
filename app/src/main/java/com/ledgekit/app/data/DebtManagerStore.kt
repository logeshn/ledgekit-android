package com.ledgekit.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import com.ledgekit.app.security.SecurePrefsHelper
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class DebtEntryKind {
    GAVE,
    BORROWED,
    SETTLE_RECEIVED,
    SETTLE_PAID
}

data class DebtEntry(
    val id: String = UUID.randomUUID().toString(),
    val kind: DebtEntryKind,
    val amountPaise: Long,
    val note: String = "",
    val dateMillis: Long = System.currentTimeMillis(),
    val dueDateMillis: Long? = null,
    val linkedWalletId: Long? = null
)

data class DebtPerson(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val phone: String = "",
    val fromContacts: Boolean = false,
    val colorHex: Long = 0xFF2563EB,
    val entries: List<DebtEntry> = emptyList()
)

data class DebtPersonStats(
    val totalGavePaise: Long,
    val totalBorrowedPaise: Long,
    val settledReceivedPaise: Long,
    val settledPaidPaise: Long,
    val netPaise: Long,
    val remainingPaise: Long,
    val principalPaise: Long,
    val settledPaise: Long,
    val progressPct: Int
)

data class DebtGlobalTotals(
    val toReceivePaise: Long,
    val toPayPaise: Long,
    val netPaise: Long,
    val oweMeCount: Int,
    val iOweCount: Int,
    val settledCount: Int
)

/**
 * Local-first encrypted store for the standalone Debt Manager (Lend & Borrow) module.
 * Stores exact integer-paise amounts per person with full partial/full settlement history,
 * backed up seamlessly via BackupAndCsvManager without requiring any Room schema migration.
 */
object DebtManagerStore {
    private const val TAG = "DebtManagerStore"
    private const val PREFS_NAME = "ledgekit_debt_manager_v1"
    private const val KEY_PEOPLE_JSON = "debt_people_json"

    private val AVATAR_COLORS = listOf(
        0xFF2563EBL,
        0xFF059669L,
        0xFF7C3AEDL,
        0xFFD97706L,
        0xFFDB2777L,
        0xFF0891B2L,
        0xFF4F46E5L
    )

    fun loadPeople(context: Context): List<DebtPerson> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = SecurePrefsHelper.getString(prefs, KEY_PEOPLE_JSON).orEmpty()
        if (raw.isBlank()) return emptyList()
        return parsePeopleJson(raw)
    }

    fun savePeople(context: Context, people: List<DebtPerson>): List<DebtPerson> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val serialized = serializePeopleJson(people)
        SecurePrefsHelper.putString(prefs, KEY_PEOPLE_JSON, serialized)
        return people
    }

    fun addRecord(
        context: Context,
        personName: String,
        phone: String,
        fromContacts: Boolean,
        kind: DebtEntryKind,
        amountPaise: Long,
        note: String,
        dateMillis: Long,
        dueDateMillis: Long? = null,
        linkedWalletId: Long? = null,
        existingPersonId: String? = null
    ): List<DebtPerson> {
        val cleanName = personName.trim()
        if (cleanName.isBlank() || amountPaise <= 0L) return loadPeople(context)

        val current = loadPeople(context).toMutableList()
        val entry = DebtEntry(
            id = UUID.randomUUID().toString(),
            kind = kind,
            amountPaise = amountPaise,
            note = note.trim(),
            dateMillis = dateMillis,
            dueDateMillis = dueDateMillis,
            linkedWalletId = linkedWalletId
        )

        val cleanNameKey = normalizePersonKey(cleanName)
        val idx = current.indexOfFirst { p ->
            (existingPersonId != null && p.id == existingPersonId) ||
                normalizePersonKey(p.name) == cleanNameKey
        }

        if (idx >= 0) {
            val existing = current[idx]
            val updated = existing.copy(
                phone = existing.phone.ifBlank { phone.trim() },
                fromContacts = existing.fromContacts || fromContacts,
                entries = listOf(entry) + existing.entries
            )
            current.removeAt(idx)
            current.add(0, updated)
        } else {
            val color = AVATAR_COLORS[current.size % AVATAR_COLORS.size]
            val created = DebtPerson(
                id = UUID.randomUUID().toString(),
                name = cleanName,
                phone = phone.trim(),
                fromContacts = fromContacts,
                colorHex = color,
                entries = listOf(entry)
            )
            current.add(0, created)
        }

        return savePeople(context, current)
    }

    fun recordSettlement(
        context: Context,
        personId: String,
        amountPaise: Long,
        note: String,
        dateMillis: Long = System.currentTimeMillis()
    ): List<DebtPerson> {
        if (amountPaise <= 0L) return loadPeople(context)
        val current = loadPeople(context).toMutableList()
        val idx = current.indexOfFirst { it.id == personId }
        if (idx < 0) return current

        val person = current[idx]
        val stats = computePersonStats(person)
        if (stats.netPaise == 0L) return current

        val clamped = amountPaise.coerceAtMost(stats.remainingPaise)
        val settleKind = if (stats.netPaise > 0L) {
            DebtEntryKind.SETTLE_RECEIVED
        } else {
            DebtEntryKind.SETTLE_PAID
        }
        val defaultNote = if (clamped >= stats.remainingPaise) "Full settlement" else "Partial settlement"
        val entry = DebtEntry(
            id = UUID.randomUUID().toString(),
            kind = settleKind,
            amountPaise = clamped,
            note = note.trim().ifBlank { defaultNote },
            dateMillis = dateMillis
        )
        current[idx] = person.copy(entries = listOf(entry) + person.entries)
        return savePeople(context, current)
    }

    fun deleteEntry(context: Context, personId: String, entryId: String): List<DebtPerson> {
        val current = loadPeople(context).toMutableList()
        val idx = current.indexOfFirst { it.id == personId }
        if (idx < 0) return current

        val person = current[idx]
        val remainingEntries = person.entries.filterNot { it.id == entryId }
        if (remainingEntries.isEmpty()) {
            current.removeAt(idx)
        } else {
            current[idx] = person.copy(entries = remainingEntries)
        }
        return savePeople(context, current)
    }

    fun computePersonStats(person: DebtPerson): DebtPersonStats {
        var totalGave = 0L
        var totalBorrowed = 0L
        var settledReceived = 0L
        var settledPaid = 0L

        for (e in person.entries) {
            when (e.kind) {
                DebtEntryKind.GAVE -> totalGave += e.amountPaise
                DebtEntryKind.BORROWED -> totalBorrowed += e.amountPaise
                DebtEntryKind.SETTLE_RECEIVED -> settledReceived += e.amountPaise
                DebtEntryKind.SETTLE_PAID -> settledPaid += e.amountPaise
            }
        }

        val net = (totalGave - settledReceived) - (totalBorrowed - settledPaid)
        val remaining = kotlin.math.abs(net)
        val netPrincipal = kotlin.math.abs(totalGave - totalBorrowed)
        val principal = if (netPrincipal > 0L) netPrincipal else maxOf(totalGave, totalBorrowed)
        val settled = (principal - remaining).coerceIn(0L, principal)
        val pct = if (principal > 0L) {
            ((settled * 100L) / principal).toInt().coerceIn(0, 100)
        } else {
            100
        }

        return DebtPersonStats(
            totalGavePaise = totalGave,
            totalBorrowedPaise = totalBorrowed,
            settledReceivedPaise = settledReceived,
            settledPaidPaise = settledPaid,
            netPaise = net,
            remainingPaise = remaining,
            principalPaise = principal,
            settledPaise = settled,
            progressPct = pct
        )
    }

    fun computeGlobalTotals(people: List<DebtPerson>): DebtGlobalTotals {
        var toReceive = 0L
        var toPay = 0L
        var oweMe = 0
        var iOwe = 0
        var settled = 0

        for (p in people) {
            val s = computePersonStats(p)
            when {
                s.netPaise > 0L -> {
                    toReceive += s.netPaise
                    oweMe++
                }
                s.netPaise < 0L -> {
                    toPay += kotlin.math.abs(s.netPaise)
                    iOwe++
                }
                else -> settled++
            }
        }

        return DebtGlobalTotals(
            toReceivePaise = toReceive,
            toPayPaise = toPay,
            netPaise = toReceive - toPay,
            oweMeCount = oweMe,
            iOweCount = iOwe,
            settledCount = settled
        )
    }

    fun exportPeopleJsonArray(context: Context): JSONArray =
        JSONArray(serializePeopleJson(loadPeople(context)))

    fun importPeopleJsonArray(context: Context, arr: JSONArray): List<DebtPerson> {
        val parsed = parsePeopleJson(arr.toString())
        return savePeople(context, parsed)
    }

    internal fun serializePeopleJson(people: List<DebtPerson>): String {
        val arr = JSONArray()
        for (p in people) {
            val obj = JSONObject()
            obj.put("id", p.id)
            obj.put("name", p.name)
            obj.put("phone", p.phone)
            obj.put("fromContacts", p.fromContacts)
            obj.put("colorHex", p.colorHex)
            val entriesArr = JSONArray()
            for (e in p.entries) {
                val eo = JSONObject()
                eo.put("id", e.id)
                eo.put("kind", e.kind.name)
                eo.put("amountPaise", e.amountPaise)
                eo.put("note", e.note)
                eo.put("dateMillis", e.dateMillis)
                if (e.dueDateMillis != null) eo.put("dueDateMillis", e.dueDateMillis)
                if (e.linkedWalletId != null) eo.put("linkedWalletId", e.linkedWalletId)
                entriesArr.put(eo)
            }
            obj.put("entries", entriesArr)
            arr.put(obj)
        }
        return arr.toString()
    }

    internal fun parsePeopleJson(raw: String): List<DebtPerson> {
        return runCatching {
            val arr = JSONArray(raw)
            val out = mutableListOf<DebtPerson>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val entriesArr = obj.optJSONArray("entries") ?: JSONArray()
                val entries = mutableListOf<DebtEntry>()
                for (j in 0 until entriesArr.length()) {
                    val eo = entriesArr.optJSONObject(j) ?: continue
                    val kindName = eo.optString("kind", DebtEntryKind.GAVE.name)
                    val kind = DebtEntryKind.entries.firstOrNull { it.name == kindName }
                        ?: DebtEntryKind.GAVE
                    val amt = eo.optLong("amountPaise", 0L)
                    if (amt <= 0L) continue
                    entries.add(
                        DebtEntry(
                            id = eo.optString("id").ifBlank { UUID.randomUUID().toString() },
                            kind = kind,
                            amountPaise = amt,
                            note = eo.optString("note", ""),
                            dateMillis = eo.optLong("dateMillis", System.currentTimeMillis()),
                            dueDateMillis = if (eo.has("dueDateMillis") && !eo.isNull("dueDateMillis")) {
                                eo.optLong("dueDateMillis")
                            } else null,
                            linkedWalletId = if (eo.has("linkedWalletId") && !eo.isNull("linkedWalletId")) {
                                eo.optLong("linkedWalletId")
                            } else null
                        )
                    )
                }
                val name = obj.optString("name", "").trim()
                if (name.isNotBlank()) {
                    out.add(
                        DebtPerson(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            name = name,
                            phone = obj.optString("phone", ""),
                            fromContacts = obj.optBoolean("fromContacts", false),
                            colorHex = obj.optLong("colorHex", 0xFF2563EBL),
                            entries = entries
                        )
                    )
                }
            }
            out
        }.getOrDefault(emptyList())
    }

    fun exportJsonString(context: Context): String =
        serializePeopleJson(loadPeople(context))

    internal fun parseImportPayload(raw: String, replaceExisting: Boolean): List<DebtPerson> {
        val trimmed = raw.trim()
        require(trimmed.isNotEmpty()) { "Debt backup JSON is empty." }
        val parsedArray = if (trimmed.startsWith("{")) {
            val obj = JSONObject(trimmed)
            obj.optJSONArray("debtManager") ?: obj.optJSONArray("people")
                ?: throw IllegalArgumentException("JSON object does not contain a 'debtManager' or 'people' array.")
        } else {
            JSONArray(trimmed) // Validates JSON array syntax strictly (throws JSONException on malformed input)
        }
        val incoming = parsePeopleJson(parsedArray.toString())
        if (replaceExisting && parsedArray.length() > 0 && incoming.isEmpty()) {
            throw IllegalArgumentException("No valid debt records found; existing records were not overwritten.")
        }
        return incoming
    }

    fun importJsonString(context: Context, raw: String, replaceExisting: Boolean = false): Pair<List<DebtPerson>, Int> {
        val incoming = parseImportPayload(raw, replaceExisting)
        val merged = if (replaceExisting) incoming else mergePeople(loadPeople(context), incoming)
        val entryCount = incoming.sumOf { it.entries.size }
        return savePeople(context, merged) to entryCount
    }

    internal fun normalizePersonKey(name: String): String =
        name.trim().lowercase(Locale.ROOT)

    internal fun dmV8PersonId(name: String, contactUuid: String = ""): String {
        val seed = contactUuid.trim().takeIf { it.isNotBlank() }?.let { "contact:$it" }
            ?: "name:${normalizePersonKey(name)}"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(seed.toByteArray(Charsets.UTF_8))
        val hex = digest.take(12).joinToString("") { "%02x".format(Locale.ROOT, it) }
        return "dm8_person_$hex"
    }

    internal fun parseDmV8DebtorIsGave(rawDebtor: String?, debtUuid: String): Boolean {
        return when (rawDebtor?.trim()) {
            "0" -> true
            "1" -> false
            else -> {
                Log.w(
                    TAG,
                    "Unexpected DM-v8 debtor value '${rawDebtor ?: "null"}' for debt '$debtUuid'; defaulting to BORROWED"
                )
                false
            }
        }
    }

    fun importFromDmV8Sqlite(context: Context, dbFile: File, replaceExisting: Boolean = false): Pair<List<DebtPerson>, Int> {
        val db = SQLiteDatabase.openDatabase(dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        val contactsMap = mutableMapOf<String, String>()
        val peopleByKey = linkedMapOf<String, MutableList<DebtEntry>>()
        val displayNameByKey = mutableMapOf<String, String>()
        val contactUuidByKey = mutableMapOf<String, String>()
        val paymentsByDebt = mutableMapOf<String, MutableList<Triple<Long, Long, String>>>()

        db.use { sqlite ->
            runCatching {
                sqlite.rawQuery("SELECT contact_uuid, name FROM contacts", null).use { c ->
                    while (c.moveToNext()) {
                        val cuuid = c.getString(0).orEmpty()
                        val cname = c.getString(1).orEmpty().trim()
                        if (cuuid.isNotBlank() && cname.isNotBlank()) contactsMap[cuuid] = cname
                    }
                }
            }.onFailure { err ->
                Log.w(TAG, "Failed to read contacts table from DM-v8 database", err)
            }
            runCatching {
                sqlite.rawQuery("SELECT debt_id_fk, amount, payment_date, description FROM payments", null).use { c ->
                    while (c.moveToNext()) {
                        val did = c.getString(0).orEmpty()
                        val amtPaise = Money.toPaise(kotlin.math.abs(c.getString(1)?.toDoubleOrNull() ?: 0.0))
                        val dt = c.getString(2)?.toLongOrNull() ?: System.currentTimeMillis()
                        val desc = c.getString(3).orEmpty().trim()
                        if (did.isNotBlank() && amtPaise > 0L) {
                            paymentsByDebt.getOrPut(did) { mutableListOf() }.add(Triple(amtPaise, dt, desc))
                        }
                    }
                }
            }.onFailure { err ->
                Log.w(TAG, "Failed to read payments table from DM-v8 database", err)
            }
            sqlite.rawQuery(
                "SELECT uuid, contact_uuid, name, description, amount_owed, date_incurred, date_due, date_closed, debtor, settled FROM debts",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    val duuid = c.getString(0).orEmpty()
                    val cuuid = c.getString(1).orEmpty().trim()
                    val rawName = c.getString(2).orEmpty().trim()
                    val personName = contactsMap[cuuid]?.ifBlank { rawName } ?: rawName.ifBlank { "Unknown" }
                    val personKey = normalizePersonKey(personName)
                    val desc = c.getString(3).orEmpty().trim()
                    val amtPaise = Money.toPaise(kotlin.math.abs(c.getString(4)?.toDoubleOrNull() ?: 0.0))
                    if (amtPaise <= 0L) continue
                    val dateIncurred = c.getString(5)?.toLongOrNull() ?: System.currentTimeMillis()
                    val dateDue = c.getString(6)?.toLongOrNull()
                    val dateClosed = c.getString(7)?.toLongOrNull()
                    val isGave = parseDmV8DebtorIsGave(c.getString(8), duuid)
                    val isSettled = c.getString(9)?.trim() == "1"

                    displayNameByKey.getOrPut(personKey) { personName }
                    if (cuuid.isNotBlank() && !contactUuidByKey.containsKey(personKey)) {
                        contactUuidByKey[personKey] = cuuid
                    }
                    val list = peopleByKey.getOrPut(personKey) { mutableListOf() }
                    list.add(
                        DebtEntry(
                            id = duuid.ifBlank { UUID.randomUUID().toString() },
                            kind = if (isGave) DebtEntryKind.GAVE else DebtEntryKind.BORROWED,
                            amountPaise = amtPaise,
                            note = desc,
                            dateMillis = dateIncurred,
                            dueDateMillis = dateDue
                        )
                    )

                    val pays = paymentsByDebt[duuid].orEmpty()
                    var paidSum = 0L
                    pays.forEachIndexed { payIdx, (pAmt, pDate, pDesc) ->
                        paidSum += pAmt
                        list.add(
                            DebtEntry(
                                id = "dm8_${duuid}_pay_${payIdx}_${pDate}_$pAmt",
                                kind = if (isGave) DebtEntryKind.SETTLE_RECEIVED else DebtEntryKind.SETTLE_PAID,
                                amountPaise = pAmt,
                                note = pDesc.ifBlank { "Settlement" },
                                dateMillis = pDate
                            )
                        )
                    }
                    if (isSettled && paidSum < amtPaise) {
                        list.add(
                            DebtEntry(
                                id = "dm8_${duuid}_close",
                                kind = if (isGave) DebtEntryKind.SETTLE_RECEIVED else DebtEntryKind.SETTLE_PAID,
                                amountPaise = amtPaise - paidSum,
                                note = "Debt closed",
                                dateMillis = dateClosed ?: dateIncurred
                            )
                        )
                    }
                }
            }
        }

        val imported = peopleByKey.entries.mapIndexed { idx, (key, entries) ->
            val displayName = displayNameByKey[key] ?: key
            DebtPerson(
                id = dmV8PersonId(name = displayName, contactUuid = contactUuidByKey[key].orEmpty()),
                name = displayName,
                phone = "",
                fromContacts = false,
                colorHex = AVATAR_COLORS[idx % AVATAR_COLORS.size],
                entries = entries.sortedByDescending { it.dateMillis }
            )
        }
        val merged = if (replaceExisting) imported else mergePeople(loadPeople(context), imported)
        val totalEntries = imported.sumOf { it.entries.size }
        return savePeople(context, merged) to totalEntries
    }

    internal fun mergePeople(existing: List<DebtPerson>, incoming: List<DebtPerson>): List<DebtPerson> {
        val byName = linkedMapOf<String, DebtPerson>()
        for (p in existing) byName[normalizePersonKey(p.name)] = p
        for (inc in incoming) {
            val key = normalizePersonKey(inc.name)
            val cur = byName[key]
            if (cur == null) {
                byName[key] = inc
            } else {
                val entryMap = linkedMapOf<String, DebtEntry>()
                cur.entries.forEach { entryMap[it.id] = it }
                inc.entries.forEach { entryMap[it.id] = it }
                byName[key] = cur.copy(
                    phone = cur.phone.ifBlank { inc.phone },
                    entries = entryMap.values.sortedByDescending { it.dateMillis }
                )
            }
        }
        return byName.values.toList()
    }
}
