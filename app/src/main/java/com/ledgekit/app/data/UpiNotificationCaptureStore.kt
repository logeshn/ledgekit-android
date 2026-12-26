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
    val timestampMillis: Long = System.currentTimeMillis(),
    val accountHint: String = ""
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
        "in.zeta.android" to "Pluxee",
        "com.sodexo.in" to "Pluxee",
        "com.csam.icici.bank.imobile" to "ICICI iMobile",
        "com.snapwork.hdfc" to "HDFC Bank",
        "com.sbi.lotusintouch" to "YONO SBI",
        "com.axis.mobile" to "Axis Mobile",
        "com.msf.kbank.mobile" to "Kotak Bank",
        "com.google.android.apps.messaging" to "SMS",
        "com.samsung.android.messaging" to "SMS",
        "com.google.android.gm" to "Gmail",
        "com.microsoft.office.outlook" to "Outlook",
        "com.samsung.android.email.provider" to "Samsung Email",
        "com.yahoo.mobile.client.android.mail" to "Yahoo Mail"
    )

    private val AMOUNT_REGEX = Regex(
        """(?:₹|rs\.?|inr)\s*([0-9,]+(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val BARE_BANK_AMOUNT_REGEX = Regex(
        """\b(?:debited|credited)\s+(?:by|for)\s+([0-9,]+(?:\.[0-9]{1,2})?)\b""",
        RegexOption.IGNORE_CASE
    )
    private val UTR_PATTERNS = listOf(
        Regex("""\bUPI-(\d{8,20})-[A-Za-z0-9]""", RegexOption.IGNORE_CASE),
        Regex("""\bUPI/(?:P2A|P2M|P2P)/(\d{8,20})/""", RegexOption.IGNORE_CASE),
        Regex("""\bUPI[:\s]+(\d{8,20})\b""", RegexOption.IGNORE_CASE),
        Regex("""(?:utr|ref(?:erence)?\s*(?:no\.?|id)?|refno|txn(?:\s*id)?|upi\s*ref(?:\s*no\.?)?)[:#\s-]*([A-Za-z0-9]{8,24})""", RegexOption.IGNORE_CASE)
    )
    private val DEBIT_KEYWORDS = listOf(
        "paid", "debited", "debit inr", "debit rs", "debit ₹", "sent", "spent", "payment of", "charged", "withdrawn", "purchase"
    )
    private val CREDIT_KEYWORDS = listOf(
        "received", "credited", "deposited", "refund of", "refund credited",
        "reversal of", "cashback credited", "cashback received"
    )
    private val IGNORE_KEYWORDS = listOf(
        "otp", "one time password", "verification code", "declined", "failed",
        "request from", "collect request", "has requested money", "requested money",
        "on approving", "will be debited", "reminder", "due on", "is due by",
        "total due", "minimum due", "pay total due", "overdue", "emi due",
        "statement is sent", "unlock", "use code", "promo code", "coupon",
        "offer", "get up to", "upto", "up to", "apply now", "avail now",
        "recharge now", "shop now", "wishlist", "% off", "sale is here",
        "biggest sale", "lifetime free", "endless rewards", "invite a friend",
        "plan expired", "t&ca", "t&c", "click http", "https://", "http://",
        "pay above", "on your mobile recharge", "cashback is yours", "cashback today",
        "earn ₹", "earn rs", "earn points", "scratch card", "win ₹", "win rs",
        "jackpot", "pre-approved", "loan offer", "credit limit", "cooling period",
        "usage settings", "cancellation request", "ready to spend", "activated",
        "no longer linked", "one-view", "consent", "kyc"
    )
    private val BOILERPLATE_CUT_REGEX = Regex(
        """(?i)(?:\.\s*|\s+|/)(?:to\s+dispute|if\s+not\s+you|if\s+not\s+u\?|not\s+you\??|call\s+\d{4,}|sms\s+block|avl\s+limit|avl\s+lmt|avl\s+bal|cl\s+bal|total\s+bal|clrbal|acbal|bal\s*:|bal\s+inr|dial\s+1930|for\s+any\s+queries|for\s+help|refer\s+txn|revised\s+total\s+due|always\s+use)\b.*"""
    )

    // Structured Indian bank SMS merchant extractors (highest priority)
    private val ICICI_UPI_CC_MERCHANT = Regex(
        """(?i)\bfor\s+UPI-\d{6,20}-([A-Za-z0-9][A-Za-z0-9 .&'_-]{1,40})"""
    )
    private val AXIS_HDFC_UPI_SLASH_MERCHANT = Regex(
        """(?i)\bUPI/(?:P2A|P2M|P2P)/\d{6,20}/([^/\n]{2,40})"""
    )
    private val SBI_UPI_MERCHANT = Regex(
        """(?i)\b(?:trf\s+to|transfer\s+from)\s+([A-Za-z0-9][A-Za-z0-9 .&'_-]{1,40}?)(?:\s+Ref|\s*$)"""
    )
    private val PLUXEE_MERCHANT = Regex(
        """(?i)\b(?:spent|debited|paid)\s+(?:from|on|using)\s+(?:your\s+)?(?:Pluxee|Sodexo).*?\bat\s+([A-Za-z0-9][A-Za-z0-9 .&'_-]{1,40})"""
    )
    private val ICICI_POS_MERCHANT = Regex(
        """(?i)\bspent\s+(?:using|on)\s+ICICI\s+Bank\s+Card\s+[A-Z0-9]+\s+on\s+\d{2}-[A-Za-z]{3}-\d{2,4}\s+(?:on|at)\s+([A-Za-z0-9][A-Za-z0-9 .&'_-]{1,40})"""
    )
    private val INDIAN_BANK_DEBIT_MERCHANT = Regex(
        """(?i)\bdebited\s+(?:rs\.?|inr|₹)?\s*[0-9,.]+\s+on\s+[0-9/-]+\s+to\s+([A-Za-z0-9][A-Za-z0-9 .&'_-]{1,40}?)(?:\.\s*UPI|\s+UPI|\s*$)"""
    )
    private val VPA_CREDIT_MERCHANT = Regex(
        """(?i)\blinked\s+to\s+VPA\s+([A-Za-z0-9._-]+@[A-Za-z0-9]+)"""
    )
    private val AXIS_CARD_POS_MERCHANT = Regex(
        """(?i)\bSpent\s+Card\s+no\.\s*[A-Z0-9]+\s+(?:INR|Rs\.?|₹)\s*[0-9,.]+\s+\d{2}-\d{2}-\d{2,4}\s+[\d:]+\s+([A-Za-z0-9][A-Za-z0-9 .&'_-]{1,40})"""
    )
    private val BRACKET_MERCHANT = Regex("""\[([A-Za-z0-9][A-Za-z0-9 .&'_-]{1,40})\]""")
    private val MERCHANT_TO_REGEX = Regex(
        """(?:paid|sent|spent|at|to|from)\s+(?:₹|rs\.?|inr)?\s*[0-9,.]*\s*(?:to|at|from|for)?\s*([A-Za-z][A-Za-z0-9 .&'_-]{1,42})""",
        RegexOption.IGNORE_CASE
    )
    private val NOISE_MERCHANT_REGEX = Regex(
        """(?i)^(?:dispute|call|sms|block|bank|card|account|a/c|wallet|your|upi|inr|rs)\b"""
    )
    private val ACCOUNT_HINT_PATTERNS = listOf(
        Regex("""(?i)(ICICI\s+Bank\s+(?:Credit\s+)?Card\s+[A-Z0-9*xX]{4,12})"""),
        Regex("""(?i)((?:Pluxee|Sodexo)\s+(?:Meal|Fuel|Gift|Benefits?)?\s*(?:Card|Wallet)(?:\s+wallet)?(?:,\s*card\s+no\.?\s*[A-Z0-9*xX]{4,10})?)"""),
        Regex("""(?i)((?:SBI|Axis\s+Bank|HDFC\s+Bank|Indian\s+Bank|IOB|Kotak)[^.\n]{0,24}?(?:A/[cC]|Acc|Card)\s*(?:no\.?)?\s*[A-Z0-9*xX-]{4,14})"""),
        Regex("""(?i)(A/[cC]\s*(?:no\.?)?\s*[A-Z0-9*xX-]{4,14})"""),
        Regex("""(?i)(Card\s+(?:no\.?)?\s*[A-Z0-9*xX]{4,12})""")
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
                accountHint = n.accountHint.ifBlank { n.appLabel },
                sourceApp = "Live • ${n.appLabel}"
            )
        }
    }

    internal fun isPromotionalOrIgnored(text: String): Boolean {
        val lower = text.lowercase(Locale.US)
        if (IGNORE_KEYWORDS.any { it in lower }) return true
        val mentionsCashback = "cashback" in lower
        val hasSettlementVerb = "credited" in lower || "received" in lower || "deposited" in lower
        return mentionsCashback && !hasSettlementVerb
    }

    internal fun stripSmsBoilerplate(raw: String): String {
        return BOILERPLATE_CUT_REGEX.replace(raw, "").trim().trimEnd('.', ',', ';')
    }

    /**
     * Pure-JVM parser for Android UPI & bank notification payloads.
     * Returns null for OTPs, promos, failed payments, collect requests, or non-transactional alerts.
     */
    fun parseNotificationPayload(
        packageName: String,
        title: String,
        body: String,
        timestampMillis: Long = System.currentTimeMillis()
    ): PendingCapturedNotification? {
        val combined = listOf(title.trim(), body.trim()).filter { it.isNotEmpty() }.joinToString(" - ")
        if (combined.length < 8) return null
        if (isPromotionalOrIgnored(combined)) return null

        val cleanedBody = stripSmsBoilerplate(body.trim())
        val cleanedCombined = listOf(title.trim(), cleanedBody).filter { it.isNotEmpty() }.joinToString(" - ")
        val lower = cleanedCombined.lowercase(Locale.US)

        val isDebit = DEBIT_KEYWORDS.any { it in lower }
        val isCredit = CREDIT_KEYWORDS.any { it in lower }
        if (!isDebit && !isCredit) return null

        val amtMatch = AMOUNT_REGEX.find(cleanedCombined) ?: BARE_BANK_AMOUNT_REGEX.find(cleanedCombined) ?: return null
        val amtDouble = amtMatch.groupValues[1].replace(",", "").toDoubleOrNull() ?: return null
        val amtPaise = Money.toPaise(amtDouble)
        if (amtPaise <= 0L) return null

        val isCardBillPaymentConfirmation = "payment of" in lower &&
            "received" in lower &&
            ("credit card" in lower || "card" in lower)
        val txType = when {
            isCardBillPaymentConfirmation -> TxType.TRANSFER
            isCredit && !isDebit -> TxType.INCOME
            else -> TxType.EXPENSE
        }
        val ref = extractReference(cleanedCombined)
        val appLabel = SUPPORTED_PACKAGES[packageName] ?: "UPI / Bank"
        val accountHint = extractAccountHint(cleanedCombined)
        val merchant = extractMerchant(title, cleanedBody, appLabel)

        return PendingCapturedNotification(
            id = UUID.randomUUID().toString(),
            packageName = packageName,
            appLabel = appLabel,
            merchant = merchant,
            amountPaise = amtPaise,
            txType = txType,
            referenceId = ref,
            rawText = combined.take(240),
            timestampMillis = timestampMillis,
            accountHint = accountHint
        )
    }

    private fun extractReference(text: String): String {
        for (pattern in UTR_PATTERNS) {
            val hit = pattern.find(text)?.groupValues?.getOrNull(1)?.trim()
            if (!hit.isNullOrBlank()) return hit
        }
        return ""
    }

    private fun extractAccountHint(text: String): String {
        for (pattern in ACCOUNT_HINT_PATTERNS) {
            val hit = pattern.find(text)?.groupValues?.getOrNull(1)?.trim()
            if (!hit.isNullOrBlank()) return hit.replace(Regex("""\s{2,}"""), " ")
        }
        return ""
    }

    private fun extractMerchant(title: String, cleanedBody: String, appLabel: String): String {
        val structuredPatterns = listOf(
            ICICI_UPI_CC_MERCHANT,
            AXIS_HDFC_UPI_SLASH_MERCHANT,
            SBI_UPI_MERCHANT,
            PLUXEE_MERCHANT,
            ICICI_POS_MERCHANT,
            INDIAN_BANK_DEBIT_MERCHANT,
            VPA_CREDIT_MERCHANT,
            AXIS_CARD_POS_MERCHANT,
            BRACKET_MERCHANT
        )
        for (pattern in structuredPatterns) {
            val hit = pattern.find(cleanedBody)?.groupValues?.getOrNull(1)
                ?.trim()
                ?.trimEnd('.', ',', ';', '-')
                ?.takeIf { it.length in 2..40 && !NOISE_MERCHANT_REGEX.containsMatchIn(it) }
            if (hit != null) return hit
        }

        val fromBody = MERCHANT_TO_REGEX.find(cleanedBody)?.groupValues?.getOrNull(1)
            ?.replace(Regex("""\b(on|via|using|from|upi|a/c|acct|bank|ref|utr)\b.*""", RegexOption.IGNORE_CASE), "")
            ?.trim()
            ?.trimEnd('.', ',', ';')
            ?.takeIf { it.length in 2..40 && !NOISE_MERCHANT_REGEX.containsMatchIn(it) }
        if (fromBody != null) return fromBody

        val cleanTitle = title
            .replace(AMOUNT_REGEX, "")
            .replace(Regex("""(?i)\b(paid|received|sent|debited|credited|to|from|payment|successful|upi)\b"""), "")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
        return cleanTitle.takeIf { it.length in 2..40 && !NOISE_MERCHANT_REGEX.containsMatchIn(it) }
            ?: "$appLabel Payment"
    }

    private fun ensureLoaded(context: Context) {
        if (!loaded) {
            synchronized(this) {
                if (!loaded) {
                    val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    enabledState.value = prefs.getBoolean(KEY_ENABLED, true)
                    val deserialized = deserializeQueue(prefs.getString(KEY_QUEUE, null))
                    queueState.value = deserialized
                    loaded = true
                }
            }
        }
    }

    private fun persistQueue(context: Context, list: List<PendingCapturedNotification>) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_QUEUE, serializeQueue(list)).apply()
        queueState.value = list
        runCatching {
            com.ledgekit.app.widget.AutoFetchInboxWidgetProvider.refreshAll(context.applicationContext)
        }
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
                    put("accountHint", item.accountHint)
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
                    val rawText = o.optString("rawText")
                    if (rawText.isNotBlank() && isPromotionalOrIgnored(rawText)) continue
                    val pkg = o.optString("packageName")
                    val appLabel = o.optString("appLabel", "UPI")
                    val storedMerchant = o.optString("merchant", "Payment")
                    val storedRef = o.optString("referenceId")
                    val storedAccountHint = o.optString("accountHint")
                    val ts = o.optLong("timestampMillis", System.currentTimeMillis())
                    val reparsed = if (rawText.isNotBlank()) {
                        parseNotificationPayload(
                            packageName = pkg,
                            title = "",
                            body = rawText,
                            timestampMillis = ts
                        )
                    } else {
                        null
                    }
                    val merchantLooksCorrupted = storedMerchant.isBlank() ||
                        storedMerchant.equals("Payment", ignoreCase = true) ||
                        storedMerchant.contains("dispute", ignoreCase = true) ||
                        storedMerchant.contains("1800", ignoreCase = true) ||
                        storedMerchant.contains("block ", ignoreCase = true) ||
                        storedMerchant.contains("not you", ignoreCase = true) ||
                        storedMerchant.contains("call ", ignoreCase = true)
                    val resolvedMerchant = when {
                        reparsed != null &&
                            reparsed.merchant.isNotBlank() &&
                            !reparsed.merchant.equals("Payment", ignoreCase = true) &&
                            (merchantLooksCorrupted || reparsed.merchant != appLabel) -> reparsed.merchant
                        else -> storedMerchant
                    }
                    add(
                        PendingCapturedNotification(
                            id = id,
                            packageName = pkg,
                            appLabel = appLabel,
                            merchant = resolvedMerchant,
                            amountPaise = paise,
                            txType = o.optString("txType", TxType.EXPENSE),
                            referenceId = storedRef.ifBlank { reparsed?.referenceId.orEmpty() },
                            rawText = rawText,
                            timestampMillis = ts,
                            accountHint = storedAccountHint.ifBlank { reparsed?.accountHint.orEmpty() }
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
