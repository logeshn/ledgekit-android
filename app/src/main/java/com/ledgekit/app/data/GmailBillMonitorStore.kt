package com.ledgekit.app.data

import android.content.Context
import com.ledgekit.app.security.SecurePrefsHelper
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class WatchedBillKind {
    UTILITY,
    CREDIT_CARD
}

enum class WatchedBillStatus {
    ACTIVE,
    LOGGED,
    DISMISSED
}

data class HiddenChargeFinding(
    val category: String,
    val label: String,
    val amountPaise: Long,
    val detail: String
)

data class WatchedBillItem(
    val id: String,
    val dedupeKey: String,
    val kind: WatchedBillKind,
    val title: String,
    val subtitle: String,
    val source: String,
    val amountPaise: Long,
    val dueDateLabel: String,
    val dueDateMillis: Long? = null,
    val cardLast4: String? = null,
    val billingPeriod: String? = null,
    val minDuePaise: Long? = null,
    val pdfUnlocked: Boolean = false,
    val pdfLockedNeedsPassword: Boolean = false,
    val hiddenCharges: List<HiddenChargeFinding> = emptyList(),
    val trackedSpendPaise: Long? = null,
    val status: WatchedBillStatus = WatchedBillStatus.ACTIVE,
    val detectedAtMillis: Long = System.currentTimeMillis(),
    val notifiedAtMillis: Long = 0L,
    val escalatedAtMillis: Long = 0L
)

data class PdfUnlockRule(
    val id: String,
    val bankName: String,
    val senderDomain: String,
    val passwordHint: String,
    val hasPassword: Boolean
)

data class GmailBillMonitorConfig(
    val enabled: Boolean = false,
    val intervalHours: Int = 12,
    val wifiOnly: Boolean = false,
    val utilityBillsEnabled: Boolean = true,
    val ccAuditEnabled: Boolean = true,
    val dueEscalationEnabled: Boolean = true,
    val lastCheckedMillis: Long = 0L
)

/**
 * Local-first persistence for LedgeKit's Gmail Bill Monitor & Credit Card Audit.
 * Statement PDF passwords are stored exclusively in Android Keystore via
 * [SecurePrefsHelper.putSecretString] and never written to plaintext JSON or backups.
 */
object GmailBillMonitorStore {
    private const val PREFS_NAME = "ledgekit_gmail_bill_monitor_v1"
    private const val KEY_ENABLED = "monitor_enabled"
    private const val KEY_INTERVAL_HOURS = "interval_hours"
    private const val KEY_WIFI_ONLY = "wifi_only"
    private const val KEY_UTILITY_ENABLED = "utility_bills_enabled"
    private const val KEY_CC_AUDIT_ENABLED = "cc_audit_enabled"
    private const val KEY_DUE_ESCALATION = "due_escalation_enabled"
    private const val KEY_LAST_CHECKED = "last_checked_millis"
    private const val KEY_RULES_JSON = "pdf_rules_json"
    private const val KEY_BILLS_JSON = "watched_bills_json"
    private const val KEY_PDF_PWD_PREFIX = "pdf_pwd_"
    private const val MAX_STORED_BILLS = 80
    private const val MILLIS_PER_HOUR = 3_600_000L

    fun loadConfig(context: Context): GmailBillMonitorConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return GmailBillMonitorConfig(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            intervalHours = prefs.getInt(KEY_INTERVAL_HOURS, 12).coerceIn(6, 24),
            wifiOnly = prefs.getBoolean(KEY_WIFI_ONLY, false),
            utilityBillsEnabled = prefs.getBoolean(KEY_UTILITY_ENABLED, true),
            ccAuditEnabled = prefs.getBoolean(KEY_CC_AUDIT_ENABLED, true),
            dueEscalationEnabled = prefs.getBoolean(KEY_DUE_ESCALATION, true),
            lastCheckedMillis = prefs.getLong(KEY_LAST_CHECKED, 0L)
        )
    }

    fun saveConfig(context: Context, config: GmailBillMonitorConfig) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ENABLED, config.enabled)
            .putInt(KEY_INTERVAL_HOURS, config.intervalHours.coerceIn(6, 24))
            .putBoolean(KEY_WIFI_ONLY, config.wifiOnly)
            .putBoolean(KEY_UTILITY_ENABLED, config.utilityBillsEnabled)
            .putBoolean(KEY_CC_AUDIT_ENABLED, config.ccAuditEnabled)
            .putBoolean(KEY_DUE_ESCALATION, config.dueEscalationEnabled)
            .apply()
    }

    fun recordLastChecked(context: Context, nowMillis: Long = System.currentTimeMillis()) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_CHECKED, nowMillis)
            .apply()
    }

    fun isMonitorDue(context: Context, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val cfg = loadConfig(context)
        if (!cfg.enabled) return false
        if (!cfg.utilityBillsEnabled && !cfg.ccAuditEnabled) return false
        val elapsedMs = nowMillis - cfg.lastCheckedMillis
        return cfg.lastCheckedMillis <= 0L || elapsedMs >= cfg.intervalHours * MILLIS_PER_HOUR
    }

    fun loadPdfRules(context: Context): List<PdfUnlockRule> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = SecurePrefsHelper.getString(prefs, KEY_RULES_JSON, null)
        if (raw.isNullOrBlank()) return defaultPdfRules()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    if (id.isBlank()) continue
                    val pwd = SecurePrefsHelper.getString(prefs, "$KEY_PDF_PWD_PREFIX$id", null)
                    add(
                        PdfUnlockRule(
                            id = id,
                            bankName = obj.optString("bankName"),
                            senderDomain = obj.optString("senderDomain"),
                            passwordHint = obj.optString("passwordHint"),
                            hasPassword = !pwd.isNullOrBlank()
                        )
                    )
                }
            }
        }.getOrElse { defaultPdfRules() }
    }

    fun upsertPdfRule(
        context: Context,
        bankName: String,
        senderDomain: String,
        password: String?,
        existingId: String? = null
    ): List<PdfUnlockRule> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val current = loadPdfRules(context).toMutableList()
        val id = existingId?.takeIf { it.isNotBlank() } ?: "rule_${System.currentTimeMillis()}"
        val cleanPass = password?.trim().orEmpty()
        if (cleanPass.isNotEmpty()) {
            SecurePrefsHelper.putSecretString(prefs, "$KEY_PDF_PWD_PREFIX$id", cleanPass)
        }
        val hint = if (cleanPass.isNotEmpty()) {
            "Password saved in Keystore"
        } else {
            "No password saved"
        }
        val updated = PdfUnlockRule(
            id = id,
            bankName = bankName.trim(),
            senderDomain = senderDomain.trim().lowercase(Locale.US),
            passwordHint = hint,
            hasPassword = cleanPass.isNotEmpty() || !getPasswordForRule(context, id).isNullOrBlank()
        )
        val idx = current.indexOfFirst { it.id == id }
        if (idx >= 0) current[idx] = updated else current.add(updated)
        savePdfRulesList(context, current)
        return current
    }

    fun deletePdfRule(context: Context, ruleId: String): List<PdfUnlockRule> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove("$KEY_PDF_PWD_PREFIX$ruleId").apply()
        val remaining = loadPdfRules(context).filterNot { it.id == ruleId }
        savePdfRulesList(context, remaining)
        return remaining
    }

    fun getPasswordForRule(context: Context, ruleId: String): String? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return SecurePrefsHelper.getString(prefs, "$KEY_PDF_PWD_PREFIX$ruleId", null)
    }

    fun matchingPasswordsForSender(context: Context, fromHeader: String): List<String> {
        val lowerFrom = fromHeader.lowercase(Locale.US)
        val rules = loadPdfRules(context)
        val prioritized = rules.sortedByDescending {
            it.senderDomain.isNotBlank() && lowerFrom.contains(it.senderDomain.lowercase(Locale.US))
        }
        return prioritized.mapNotNull { getPasswordForRule(context, it.id)?.takeIf { p -> p.isNotBlank() } }
            .distinct()
    }

    fun loadWatchedBills(context: Context): List<WatchedBillItem> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = SecurePrefsHelper.getString(prefs, KEY_BILLS_JSON, null) ?: return emptyList()
        return runCatching { deserializeBills(raw) }.getOrDefault(emptyList())
    }

    fun mergeDetectedBills(
        context: Context,
        incoming: List<WatchedBillItem>
    ): Pair<List<WatchedBillItem>, List<WatchedBillItem>> {
        val existing = loadWatchedBills(context).toMutableList()
        val newlyAdded = mutableListOf<WatchedBillItem>()
        for (item in incoming) {
            val matchIdx = existing.indexOfFirst {
                it.id == item.id || (it.dedupeKey.isNotBlank() && it.dedupeKey == item.dedupeKey)
            }
            if (matchIdx < 0) {
                existing.add(0, item)
                newlyAdded.add(item)
            } else {
                val prev = existing[matchIdx]
                if (!prev.pdfUnlocked && item.pdfUnlocked) {
                    existing[matchIdx] = item.copy(
                        status = prev.status,
                        notifiedAtMillis = prev.notifiedAtMillis,
                        escalatedAtMillis = prev.escalatedAtMillis
                    )
                }
            }
        }
        val trimmed = existing.sortedByDescending { it.detectedAtMillis }.take(MAX_STORED_BILLS)
        saveWatchedBills(context, trimmed)
        return trimmed to newlyAdded
    }

    fun updateBillStatus(
        context: Context,
        billId: String,
        newStatus: WatchedBillStatus
    ): List<WatchedBillItem> {
        val updated = loadWatchedBills(context).map {
            if (it.id == billId) it.copy(status = newStatus) else it
        }
        saveWatchedBills(context, updated)
        return updated
    }

    fun markBillsNotified(
        context: Context,
        billIds: Set<String>,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        if (billIds.isEmpty()) return
        val updated = loadWatchedBills(context).map {
            if (it.id in billIds) it.copy(notifiedAtMillis = nowMillis) else it
        }
        saveWatchedBills(context, updated)
    }

    fun markBillsEscalated(
        context: Context,
        billIds: Set<String>,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        if (billIds.isEmpty()) return
        val updated = loadWatchedBills(context).map {
            if (it.id in billIds) it.copy(escalatedAtMillis = nowMillis) else it
        }
        saveWatchedBills(context, updated)
    }

    private fun defaultPdfRules(): List<PdfUnlockRule> = listOf(
        PdfUnlockRule(
            id = "default_icici",
            bankName = "ICICI Bank Credit Cards",
            senderDomain = "icici.bank.in",
            passwordHint = "First 4 letters of card name + DDMM",
            hasPassword = false
        ),
        PdfUnlockRule(
            id = "default_tangedco",
            bankName = "TANGEDCO / TNEB Bill PDF",
            senderDomain = "tnebnet.org",
            passwordHint = "No password needed",
            hasPassword = false
        )
    )

    private fun savePdfRulesList(context: Context, rules: List<PdfUnlockRule>) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val arr = JSONArray()
        for (rule in rules) {
            arr.put(
                JSONObject().apply {
                    put("id", rule.id)
                    put("bankName", rule.bankName)
                    put("senderDomain", rule.senderDomain)
                    put("passwordHint", rule.passwordHint)
                }
            )
        }
        SecurePrefsHelper.putString(prefs, KEY_RULES_JSON, arr.toString())
    }

    private fun saveWatchedBills(context: Context, bills: List<WatchedBillItem>) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val arr = JSONArray()
        for (b in bills) {
            arr.put(serializeBill(b))
        }
        SecurePrefsHelper.putString(prefs, KEY_BILLS_JSON, arr.toString())
    }

    private fun serializeBill(b: WatchedBillItem): JSONObject = JSONObject().apply {
        put("id", b.id)
        put("dedupeKey", b.dedupeKey)
        put("kind", b.kind.name)
        put("title", b.title)
        put("subtitle", b.subtitle)
        put("source", b.source)
        put("amountPaise", b.amountPaise)
        put("dueDateLabel", b.dueDateLabel)
        if (b.dueDateMillis != null) put("dueDateMillis", b.dueDateMillis)
        if (b.cardLast4 != null) put("cardLast4", b.cardLast4)
        if (b.billingPeriod != null) put("billingPeriod", b.billingPeriod)
        if (b.minDuePaise != null) put("minDuePaise", b.minDuePaise)
        put("pdfUnlocked", b.pdfUnlocked)
        put("pdfLockedNeedsPassword", b.pdfLockedNeedsPassword)
        if (b.trackedSpendPaise != null) put("trackedSpendPaise", b.trackedSpendPaise)
        put("status", b.status.name)
        put("detectedAtMillis", b.detectedAtMillis)
        put("notifiedAtMillis", b.notifiedAtMillis)
        put("escalatedAtMillis", b.escalatedAtMillis)
        val chargesArr = JSONArray()
        for (c in b.hiddenCharges) {
            chargesArr.put(
                JSONObject().apply {
                    put("category", c.category)
                    put("label", c.label)
                    put("amountPaise", c.amountPaise)
                    put("detail", c.detail)
                }
            )
        }
        put("hiddenCharges", chargesArr)
    }

    private fun deserializeBills(raw: String): List<WatchedBillItem> {
        val arr = JSONArray(raw)
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                if (id.isBlank()) continue
                val charges = mutableListOf<HiddenChargeFinding>()
                val cArr = obj.optJSONArray("hiddenCharges")
                if (cArr != null) {
                    for (j in 0 until cArr.length()) {
                        val cObj = cArr.optJSONObject(j) ?: continue
                        charges.add(
                            HiddenChargeFinding(
                                category = cObj.optString("category"),
                                label = cObj.optString("label"),
                                amountPaise = cObj.optLong("amountPaise"),
                                detail = cObj.optString("detail")
                            )
                        )
                    }
                }
                add(
                    WatchedBillItem(
                        id = id,
                        dedupeKey = obj.optString("dedupeKey"),
                        kind = runCatching { WatchedBillKind.valueOf(obj.optString("kind")) }
                            .getOrDefault(WatchedBillKind.UTILITY),
                        title = obj.optString("title"),
                        subtitle = obj.optString("subtitle"),
                        source = obj.optString("source"),
                        amountPaise = obj.optLong("amountPaise"),
                        dueDateLabel = obj.optString("dueDateLabel"),
                        dueDateMillis = if (obj.has("dueDateMillis")) obj.optLong("dueDateMillis") else null,
                        cardLast4 = obj.optString("cardLast4").takeIf { it.isNotBlank() },
                        billingPeriod = obj.optString("billingPeriod").takeIf { it.isNotBlank() },
                        minDuePaise = if (obj.has("minDuePaise")) obj.optLong("minDuePaise") else null,
                        pdfUnlocked = obj.optBoolean("pdfUnlocked", false),
                        pdfLockedNeedsPassword = obj.optBoolean("pdfLockedNeedsPassword", false),
                        hiddenCharges = charges,
                        trackedSpendPaise = if (obj.has("trackedSpendPaise")) obj.optLong("trackedSpendPaise") else null,
                        status = runCatching { WatchedBillStatus.valueOf(obj.optString("status")) }
                            .getOrDefault(WatchedBillStatus.ACTIVE),
                        detectedAtMillis = obj.optLong("detectedAtMillis"),
                        notifiedAtMillis = obj.optLong("notifiedAtMillis"),
                        escalatedAtMillis = obj.optLong("escalatedAtMillis")
                    )
                )
            }
        }
    }
}
