package com.ledgekit.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Locale

/**
 * Snapshot of an extracted entry that the user explicitly discarded so it
 * will be skipped on future SMS/statement/Gmail scans until restored.
 */
data class DiscardedExtractEntry(
    val fingerprint: String,
    val title: String,
    val amountPaise: Long,
    val type: String,
    val dateMillis: Long,
    val referenceId: String? = null,
    val accountHint: String? = null,
    val sourceApp: String = "",
    val rawDetails: String = "",
    val hasTimeComponent: Boolean = true,
    val discardedAtMillis: Long = System.currentTimeMillis()
)

/**
 * On-device persistent store for discarded Extract entries.
 * Stores stable transaction fingerprints + display metadata in SharedPreferences
 * so discarded SMS/statement alerts stay hidden across rescans and can be restored anytime.
 */
object ExtractDiscardedStore {

    private const val PREFS_NAME = "ledgekit_extract_discarded"
    private const val KEY_DISCARDED_V1 = "discarded_entries_v1"
    private const val KEY_HIDDEN_V1 = "hidden_entries_v1"
    private const val MAX_DISCARDED_ENTRIES = 500
    private const val MILLIS_PER_MINUTE = 60_000L
    private const val FINGERPRINT_HEX_LEN = 16

    /**
     * Produces a deterministic, scan-independent fingerprint for a [ParsedStatementEntry].
     * Stable across SMS _ID shifts and lookback-window changes.
     */
    fun fingerprintFor(entry: ParsedStatementEntry): String {
        val normType = entry.type.trim().uppercase(Locale.US)
        val normRef = entry.referenceId?.trim()?.lowercase(Locale.US).orEmpty()
        val canonical = if (normRef.isNotEmpty()) {
            "ref|${entry.amountPaise}|$normType|$normRef"
        } else {
            val minuteBucket = entry.dateMillis / MILLIS_PER_MINUTE
            val normTitle = entry.title.trim().lowercase(Locale.US).replace(Regex("""\s+"""), " ")
            val normHint = entry.accountHint?.trim()?.lowercase(Locale.US).orEmpty()
            "msg|$minuteBucket|${entry.amountPaise}|$normType|$normTitle|$normHint"
        }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(canonical.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(FINGERPRINT_HEX_LEN)
    }

    fun fromParsedEntry(
        entry: ParsedStatementEntry,
        displayTitle: String = entry.title,
        displayType: String = entry.type,
        discardedAtMillis: Long = System.currentTimeMillis()
    ): DiscardedExtractEntry {
        return DiscardedExtractEntry(
            fingerprint = fingerprintFor(entry),
            title = displayTitle.ifBlank { entry.title },
            amountPaise = entry.amountPaise,
            type = displayType.ifBlank { entry.type },
            dateMillis = entry.dateMillis,
            referenceId = entry.referenceId,
            accountHint = entry.accountHint,
            sourceApp = entry.sourceApp,
            rawDetails = entry.rawDetails,
            hasTimeComponent = entry.hasTimeComponent,
            discardedAtMillis = discardedAtMillis
        )
    }

    fun toParsedStatementEntry(entry: DiscardedExtractEntry): ParsedStatementEntry {
        return ParsedStatementEntry(
            id = "restored_${entry.fingerprint}",
            title = entry.title,
            rawDetails = entry.rawDetails,
            amountPaise = entry.amountPaise,
            type = entry.type,
            dateMillis = entry.dateMillis,
            hasTimeComponent = entry.hasTimeComponent,
            referenceId = entry.referenceId,
            accountHint = entry.accountHint,
            sourceApp = entry.sourceApp
        )
    }

    fun filterOutDiscarded(
        entries: List<ParsedStatementEntry>,
        discardedFingerprints: Set<String>
    ): List<ParsedStatementEntry> {
        if (discardedFingerprints.isEmpty()) return entries
        return entries.filterNot { fingerprintFor(it) in discardedFingerprints }
    }

    fun serialize(entries: List<DiscardedExtractEntry>): String {
        val arr = JSONArray()
        entries.take(MAX_DISCARDED_ENTRIES).forEach { item ->
            val obj = JSONObject()
                .put("fp", item.fingerprint)
                .put("title", item.title)
                .put("amountPaise", item.amountPaise)
                .put("type", item.type)
                .put("dateMillis", item.dateMillis)
                .put("ref", item.referenceId ?: JSONObject.NULL)
                .put("hint", item.accountHint ?: JSONObject.NULL)
                .put("sourceApp", item.sourceApp)
                .put("rawDetails", item.rawDetails)
                .put("hasTime", item.hasTimeComponent)
                .put("discardedAt", item.discardedAtMillis)
            arr.put(obj)
        }
        return arr.toString()
    }

    fun deserialize(rawJson: String?): List<DiscardedExtractEntry> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(rawJson)
            val result = ArrayList<DiscardedExtractEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val fp = obj.optString("fp", "").trim()
                if (fp.isEmpty()) continue
                result.add(
                    DiscardedExtractEntry(
                        fingerprint = fp,
                        title = obj.optString("title", "Transaction"),
                        amountPaise = obj.optLong("amountPaise", 0L),
                        type = obj.optString("type", TxType.EXPENSE),
                        dateMillis = obj.optLong("dateMillis", 0L),
                        referenceId = obj.optString("ref", "").takeIf { it.isNotBlank() && it != "null" },
                        accountHint = obj.optString("hint", "").takeIf { it.isNotBlank() && it != "null" },
                        sourceApp = obj.optString("sourceApp", ""),
                        rawDetails = obj.optString("rawDetails", ""),
                        hasTimeComponent = obj.optBoolean("hasTime", true),
                        discardedAtMillis = obj.optLong("discardedAt", 0L)
                    )
                )
            }
            result.sortedByDescending { it.discardedAtMillis }
        }.getOrDefault(emptyList())
    }

    fun loadAll(context: Context): List<DiscardedExtractEntry> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return deserialize(prefs.getString(KEY_DISCARDED_V1, null))
    }

    fun loadFingerprints(context: Context): Set<String> {
        return loadAll(context).mapTo(HashSet()) { it.fingerprint }
    }

    fun saveAll(context: Context, entries: List<DiscardedExtractEntry>) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_DISCARDED_V1, serialize(entries)).apply()
    }

    fun discardItems(
        context: Context,
        itemsToDiscard: List<DiscardedExtractEntry>
    ): List<DiscardedExtractEntry> {
        if (itemsToDiscard.isEmpty()) return loadAll(context)
        val existing = loadAll(context)
        val byFp = LinkedHashMap<String, DiscardedExtractEntry>()
        itemsToDiscard.forEach { byFp[it.fingerprint] = it }
        existing.forEach { item ->
            if (item.fingerprint !in byFp) {
                byFp[item.fingerprint] = item
            }
        }
        val merged = byFp.values
            .sortedByDescending { it.discardedAtMillis }
            .take(MAX_DISCARDED_ENTRIES)
        saveAll(context, merged)
        return merged
    }

    fun restoreByFingerprints(
        context: Context,
        fingerprints: Set<String>
    ): List<DiscardedExtractEntry> {
        if (fingerprints.isEmpty()) return loadAll(context)
        val remaining = loadAll(context).filterNot { it.fingerprint in fingerprints }
        saveAll(context, remaining)
        return remaining
    }

    fun loadHidden(context: Context): List<DiscardedExtractEntry> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return deserialize(prefs.getString(KEY_HIDDEN_V1, null))
    }

    fun loadHiddenFingerprints(context: Context): Set<String> {
        return loadHidden(context).mapTo(HashSet()) { it.fingerprint }
    }

    fun loadSuppressedFingerprints(context: Context): Set<String> {
        val combined = HashSet<String>()
        combined.addAll(loadFingerprints(context))
        combined.addAll(loadHiddenFingerprints(context))
        return combined
    }

    fun saveHidden(context: Context, entries: List<DiscardedExtractEntry>) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_HIDDEN_V1, serialize(entries)).apply()
    }

    fun hideItems(
        context: Context,
        itemsToHide: List<DiscardedExtractEntry>
    ): List<DiscardedExtractEntry> {
        if (itemsToHide.isEmpty()) return loadHidden(context)
        val hideFps = itemsToHide.mapTo(HashSet()) { it.fingerprint }
        // Remove moved items from discarded so they never appear in both sections
        restoreByFingerprints(context, hideFps)

        val existing = loadHidden(context)
        val byFp = LinkedHashMap<String, DiscardedExtractEntry>()
        itemsToHide.forEach { byFp[it.fingerprint] = it }
        existing.forEach { item ->
            if (item.fingerprint !in byFp) {
                byFp[item.fingerprint] = item
            }
        }
        val merged = byFp.values
            .sortedByDescending { it.discardedAtMillis }
            .take(MAX_DISCARDED_ENTRIES)
        saveHidden(context, merged)
        return merged
    }

    fun unhideByFingerprints(
        context: Context,
        fingerprints: Set<String>
    ): List<DiscardedExtractEntry> {
        if (fingerprints.isEmpty()) return loadHidden(context)
        val remaining = loadHidden(context).filterNot { it.fingerprint in fingerprints }
        saveHidden(context, remaining)
        return remaining
    }
}
