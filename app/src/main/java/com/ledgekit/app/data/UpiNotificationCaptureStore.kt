package com.ledgekit.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

/**
 * A parsed UPI or bank payment notification waiting in the review queue.
 * LedgeKit NEVER auto-adds captured notifications into Room; the user always
 * reviews and approves them via Statement Import.
 */
data class PendingCapturedNotification(
    val id: String,
    val packageName: String,
    val appLabel: String,
    val merchant: String,
    val amountPaise: Long,
    val txType: String,
    val referenceId: String = "",
    val rawText: String = "",
    val timestampMillis: Long = System.currentTimeMillis()
)

object UpiNotificationCaptureStore {

    private const val PREFS_NAME = "ledgekit_upi_capture_queue"
    private const val KEY_QUEUE = "pending_notifications_v1"
    private const val KEY_ENABLED = "capture_enabled_v1"
    private const val MAX_QUEUE_SIZE = 200
    private const val DEDUP_WINDOW_MILLIS = 120_000L

    val SUPPORTED_PACKAGES: Map<String, String> = mapOf(
        "com.google.android.apps.nbu.paisa.user" to "Google Pay",
        "com.phonepe.app" to "PhonePe",
        "net.one97.paytm" to "Paytm",
        "in.org.npci.upiapp" to "BHIM UPI",
        "com.dreamplug.androidapp" to "CRED",
        "in.amazon.mShop.android.shopping" to "Amazon Pay",
        "com.csam.icici.bank.imobile" to "ICICI iMobile",
        "com.snapwork.hdfc" to "HDFC Bank",
        "com.sbi.lotusintouch" to "YONO SBI",
        "com.axis.mobile" to "Axis Mobile",
        "com.msf.kbank.mobile" to "Kotak Bank",
        "com.google.android.apps.messaging" to "SMS",
        "com.samsung.android.messaging" to "SMS"
    )

    private val AMOUNT_REGEX = Regex(
        """(?:₹|rs\.?|inr)\s*([0-9,]+(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val UTR_REGEX = Regex(
        """(?:utr|ref(?:erence)?|txn(?:\s*id)?|upi\s*ref)[:#\s-]*([A-Za-z0-9]{8,24})""",
        RegexOption.IGNORE_CASE
    )
    private val DEBIT_KEYWORDS = listOf(
        "paid", "debited", "sent", "spent", "payment of", "charged", "withdrawn", "purchase"
    )
    private val CREDIT_KEYWORDS = listOf(
        "received", "credited", "refund", "cashback", "deposited"
    )
    private val IGNORE_KEYWORDS = listOf(
        "otp", "one time password", "verification code", "declined", "failed", "request from", "collect request", "reminder", "due on"
    )
    private val MERCHANT_TO_REGEX = Regex(
        """(?:paid|sent|spent|at|to|from)\s+(?:₹|rs\.?|inr)?\s*[0-9,.]*\s*(?:to|at|from|for)?\s*([A-Za-z][A-Za-z0-9 .&'_-]{1,42})""",
        RegexOption.IGNORE_CASE
    )

    private val queueState = MutableStateFlow<List<PendingCapturedNotification>>(emptyList())
    private val enabledState = MutableStateFlow(true)
    @Volatile
    private var loaded = false

    fun queueFlow(context: Context): StateFlow<List<PendingCapturedNotification>> {
        ensureLoaded(context)
        return queueState.asStateFlow()
    }

    fun enabledFlow(context: Context): StateFlow<Boolean> {
        ensureLoaded(context)
        return enabledState.asStateFlow()
    }

    fun isCaptureEnabled(context: Context): Boolean {
        ensureLoaded(context)
        return enabledState.value
    }

    fun setCaptureEnabled(context: Context, enabled: Boolean) {
        ensureLoaded(context)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_ENABLED, enabled).apply()
        enabledState.value = enabled
    }

    fun enqueue(context: Context, item: PendingCapturedNotification): Boolean {
        ensureLoaded(context)
        val current = queueState.value
        val isDup = current.any { existing ->
            val sameRef = item.referenceId.isNotBlank() && existing.referenceId.equals(item.referenceId, ignoreCase = true)
            val sameSig = existing.amountPaise == item.amountPaise &&
                existing.txType == item.txType &&
                existing.merchant.equals(item.merchant, ignoreCase = true) &&
                abs(existing.timestampMillis - item.timestampMillis) <= DEDUP_WINDOW_MILLIS
            sameRef || sameSig
        }
        if (isDup) return false
        val updated = (listOf(item) + current).take(MAX_QUEUE_SIZE)
        persistQueue(context, updated)
        return true
    }

    fun removeByIds(context: Context, ids: Set<String>) {
        if (ids.isEmpty()) return
        ensureLoaded(context)
        val updated = queueState.value.filterNot { it.id in ids }
        persistQueue(context, updated)
    }

    fun clearAll(context: Context) {
        ensureLoaded(context)
        persistQueue(context, emptyList())
    }

    /**
     * Converts queued notifications into [ParsedStatementEntry] rows so they
     * plug straight into the existing Statement Import review-before-add pipeline.
     */
    fun toParsedStatementEntries(items: List<PendingCapturedNotification>): List<ParsedStatementEntry> {
        return items.map { n ->
            ParsedStatementEntry(
                id = "live_${n.id}",
                title = n.merchant,
                rawDetails = n.rawText.ifBlank { "Live capture (${n.appLabel})" },
                amountPaise = n.amountPaise,
                type = n.txType,
                dateMillis = n.timestampMillis,
                hasTimeComponent = true,
                referenceId = n.referenceId.takeIf { it.isNotBlank() },
                accountHint = n.appLabel,
                sourceApp = "Live • ${n.appLabel}"
            )
        }
    }

    /**
     * Pure-JVM parser for Android UPI & bank notification payloads.
     * Returns null for OTPs, promos, failed payments, or non-transactional alerts.
     */
    fun parseNotificationPayload(
        packageName: String,
        title: String,
        body: String,
        timestampMillis: Long = System.currentTimeMillis()
    ): PendingCapturedNotification? {
        val combined = listOf(title.trim(), body.trim()).filter { it.isNotEmpty() }.joinToString(" - ")
        if (combined.length < 8) return null
        val lower = combined.lowercase(Locale.US)
        if (IGNORE_KEYWORDS.any { it in lower }) return null

        val isDebit = DEBIT_KEYWORDS.any { it in lower }
        val isCredit = CREDIT_KEYWORDS.any { it in lower }
        if (!isDebit && !isCredit) return null

        val amtMatch = AMOUNT_REGEX.find(combined) ?: return null
        val amtDouble = amtMatch.groupValues[1].replace(",", "").toDoubleOrNull() ?: return null
        val amtPaise = Money.toPaise(amtDouble)
        if (amtPaise <= 0L) return null

        val txType = if (isCredit && !isDebit) TxType.INCOME else TxType.EXPENSE
        val ref = UTR_REGEX.find(combined)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val appLabel = SUPPORTED_PACKAGES[packageName] ?: "UPI / Bank"

        val merchant = extractMerchant(title, body, appLabel)
        return PendingCapturedNotification(
            id = UUID.randomUUID().toString(),
            packageName = packageName,
            appLabel = appLabel,
            merchant = merchant,
            amountPaise = amtPaise,
            txType = txType,
            referenceId = ref,
            rawText = combined.take(240),
            timestampMillis = timestampMillis
        )
    }

    private fun extractMerchant(title: String, body: String, appLabel: String): String {
        val fromBody = MERCHANT_TO_REGEX.find(body)?.groupValues?.getOrNull(1)
            ?.replace(Regex("""\b(on|via|using|from|upi|a/c|acct|bank|ref|utr)\b.*""", RegexOption.IGNORE_CASE), "")
            ?.trim()
            ?.takeIf { it.length in 2..40 }
        if (fromBody != null) return fromBody

        val cleanTitle = title
            .replace(AMOUNT_REGEX, "")
            .replace(Regex("""(?i)\b(paid|received|sent|debited|credited|to|from|payment|successful|upi)\b"""), "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
        return cleanTitle.takeIf { it.length in 2..40 } ?: "$appLabel Payment"
    }

    private fun ensureLoaded(context: Context) {
        if (!loaded) {
            synchronized(this) {
                if (!loaded) {
                    val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    enabledState.value = prefs.getBoolean(KEY_ENABLED, true)
                    queueState.value = deserializeQueue(prefs.getString(KEY_QUEUE, null))
                    loaded = true
                }
            }
        }
    }

    private fun persistQueue(context: Context, list: List<PendingCapturedNotification>) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_QUEUE, serializeQueue(list)).apply()
        queueState.value = list
    }

    internal fun serializeQueue(list: List<PendingCapturedNotification>): String {
        val arr = JSONArray()
        for (item in list) {
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("packageName", item.packageName)
                    put("appLabel", item.appLabel)
                    put("merchant", item.merchant)
                    put("amountPaise", item.amountPaise)
                    put("txType", item.txType)
                    put("referenceId", item.referenceId)
                    put("rawText", item.rawText)
                    put("timestampMillis", item.timestampMillis)
                }
            )
        }
        return arr.toString()
    }

    internal fun deserializeQueue(raw: String?): List<PendingCapturedNotification> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val paise = o.optLong("amountPaise", 0L)
                    if (paise <= 0L) continue
                    add(
                        PendingCapturedNotification(
                            id = id,
                            packageName = o.optString("packageName"),
                            appLabel = o.optString("appLabel", "UPI"),
                            merchant = o.optString("merchant", "Payment"),
                            amountPaise = paise,
                            txType = o.optString("txType", TxType.EXPENSE),
                            referenceId = o.optString("referenceId"),
                            rawText = o.optString("rawText"),
                            timestampMillis = o.optLong("timestampMillis", System.currentTimeMillis())
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
