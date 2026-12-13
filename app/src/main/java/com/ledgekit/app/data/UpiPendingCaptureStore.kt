package com.ledgekit.app.data

import android.content.Context
import com.ledgekit.app.security.SecurePrefsHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlin.math.abs

data class PendingUpiCapture(
    val id: String = UUID.randomUUID().toString(),
    val amountPaise: Long,
    val type: String,
    val merchant: String,
    val referenceId: String? = null,
    val sourceApp: String = "UPI",
    val capturedAtMillis: Long = System.currentTimeMillis()
)

object UpiPendingCaptureStore {
    private const val PREFS_NAME = "ledgekit_upi_capture_prefs"
    private const val KEY_ENABLED = "upi_auto_capture_enabled"
    private const val KEY_PENDING_JSON = "upi_pending_captures_json"
    private const val MAX_QUEUE_SIZE = 25
    private const val DEDUP_WINDOW_MILLIS = 120_000L

    private val _pendingFlow = MutableStateFlow<List<PendingUpiCapture>>(emptyList())
    val pendingFlow: StateFlow<List<PendingUpiCapture>> = _pendingFlow.asStateFlow()

    fun isEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_ENABLED, false)
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun hydrate(context: Context): List<PendingUpiCapture> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = SecurePrefsHelper.getString(prefs, KEY_PENDING_JSON, null)
        val list = decodeList(raw)
        _pendingFlow.value = list
        return list
    }

    fun enqueue(context: Context, parsed: ParsedUpiAlert, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val current = hydrate(context)
        val candidate = PendingUpiCapture(
            amountPaise = parsed.amountPaise,
            type = parsed.type,
            merchant = parsed.merchant,
            referenceId = parsed.referenceId,
            sourceApp = parsed.sourceApp,
            capturedAtMillis = nowMillis
        )
        val updated = mergeIfNotDuplicate(current, candidate) ?: return false
        persist(context, updated)
        return true
    }

    fun remove(context: Context, captureId: String) {
        val current = hydrate(context)
        val updated = current.filterNot { it.id == captureId }
        persist(context, updated)
    }

    fun clearAll(context: Context) {
        persist(context, emptyList())
    }

    private fun persist(context: Context, list: List<PendingUpiCapture>) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        SecurePrefsHelper.putString(prefs, KEY_PENDING_JSON, encodeList(list))
        _pendingFlow.value = list
    }

    internal fun mergeIfNotDuplicate(
        existing: List<PendingUpiCapture>,
        incoming: PendingUpiCapture
    ): List<PendingUpiCapture>? {
        val isDup = existing.any { item ->
            val refMatch = !incoming.referenceId.isNullOrBlank() &&
                incoming.referenceId.equals(item.referenceId, ignoreCase = true)
            val fuzzyMatch = item.amountPaise == incoming.amountPaise &&
                item.type == incoming.type &&
                item.merchant.equals(incoming.merchant, ignoreCase = true) &&
                abs(item.capturedAtMillis - incoming.capturedAtMillis) <= DEDUP_WINDOW_MILLIS
            refMatch || fuzzyMatch
        }
        if (isDup) return null
        return (listOf(incoming) + existing).take(MAX_QUEUE_SIZE)
    }

    internal fun encodeList(list: List<PendingUpiCapture>): String {
        val arr = JSONArray()
        list.forEach { item ->
            val obj = JSONObject()
            obj.put("id", item.id)
            obj.put("amountPaise", item.amountPaise)
            obj.put("type", item.type)
            obj.put("merchant", item.merchant)
            obj.put("referenceId", item.referenceId ?: JSONObject.NULL)
            obj.put("sourceApp", item.sourceApp)
            obj.put("capturedAtMillis", item.capturedAtMillis)
            arr.put(obj)
        }
        return arr.toString()
    }

    internal fun decodeList(raw: String?): List<PendingUpiCapture> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val paise = obj.optLong("amountPaise", 0L)
                    if (paise <= 0L) continue
                    val refRaw = obj.optString("referenceId", "").takeIf { it.isNotBlank() && it != "null" }
                    add(
                        PendingUpiCapture(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            amountPaise = paise,
                            type = obj.optString("type", TxType.EXPENSE),
                            merchant = obj.optString("merchant", "UPI Payment"),
                            referenceId = refRaw,
                            sourceApp = obj.optString("sourceApp", "UPI"),
                            capturedAtMillis = obj.optLong("capturedAtMillis", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
