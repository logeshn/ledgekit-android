package com.ledgekit.app.data

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale

data class GmailBillScanSummary(
    val detectedCount: Int,
    val newBillCount: Int,
    val flaggedCardCount: Int,
    val allBills: List<WatchedBillItem>
)

internal data class HiddenChargeRule(
    val category: String,
    val label: String,
    val regex: Regex
)

/**
 * On-device Gmail scanner & auditor for:
 * 1. Utility & EB bill reminders (Google Pay TNPDCL/TNEB, TANGEDCO, Amazon Pay reminders)
 * 2. Credit card statements (ICICI, HDFC, SBI, Axis) with on-device PDF unlock & 7-point hidden-charge audit.
 */
object GmailBillAuditEngine {
    private const val GMAIL_BASE_URL = "https://gmail.googleapis.com/gmail/v1/users/me/messages"
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val MAX_SCAN_MESSAGES = 30
    private const val THIRTY_DAYS_MS = 30L * 24L * 3_600_000L

    private val CURRENCY_AMOUNT_REGEX = Regex(
        """(?:₹|rs\.?|inr)\s*([0-9,]+(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val GPAY_BILLER_REGEX = Regex(
        """(?i)new\s+bill\s+from\s+([^\n.]{3,60})"""
    )
    private val BILL_AMOUNT_REGEX = Regex(
        """(?i)\b(?:bill\s+amount|amount\s+payable|total\s+payable|net\s+payable|due\s+for\s+amount[^\n]{0,20})\s*[:\-|\s]{0,12}(?:₹|rs\.?|inr)\s*([0-9,]+(?:\.[0-9]{1,2})?)"""
    )
    private val ACCOUNT_NAME_REGEX = Regex(
        """(?i)\baccount\s+name\s*[:\-]?\s*\n?\s*([^\n]{3,64})"""
    )
    private val DUE_DATE_REGEX = Regex(
        """(?i)\b(?:payment\s+due\s+by|due\s+date|due\s+on|last\s+date\s+for\s+payment)\s*[:\-]?\s*\n?\s*([A-Za-z]{3,9}\s+\d{1,2},?\s+\d{4}|\d{1,2}\s+[A-Za-z]{3,9}\s+\d{4}|\d{1,2}[-/]\d{1,2}[-/]\d{2,4})"""
    )
    private val TOTAL_DUE_REGEX = Regex(
        """(?i)\b(?:total\s+amount\s+due|total\s+due)\s*[:\-|\s]{0,16}(?:₹|rs\.?|inr)?\s*([0-9,]+(?:\.[0-9]{1,2})?)"""
    )
    private val MIN_DUE_REGEX = Regex(
        """(?i)\b(?:minimum\s+amount\s+due|minimum\s+due|min\.?\s+due)\s*[:\-|\s]{0,16}(?:₹|rs\.?|inr)?\s*([0-9,]+(?:\.[0-9]{1,2})?)"""
    )
    private val CARD_LAST4_REGEX = Regex(
        """(?i)(?:XX|X+|\*+)(\d{4})\b"""
    )
    private val PERIOD_REGEX = Regex(
        """(?i)\bfor\s+the\s+period\s+([^\n]{8,48})"""
    )
    private val TANGEDCO_SC_REGEX = Regex(
        """(?i)SC\.?\s*No\.?\s*[:\-]?\s*([0-9/]{6,22})"""
    )

    private val HIDDEN_CHARGE_RULES = listOf(
        HiddenChargeRule(
            category = "FINANCE",
            label = "Interest / Finance Charges",
            regex = Regex("""(?i)(?:finance\s+charges?|interest\s+charges?|revolving\s+credit\s+interest|retail\s+interest)[^\n]{0,45}?(?:₹|rs\.?|inr)?\s*([0-9,]+\.[0-9]{2})""")
        ),
        HiddenChargeRule(
            category = "GST",
            label = "GST / IGST on Bank Fees",
            regex = Regex("""(?i)(?:igst|cgst|sgst|gst\s+(?:on\s+fee|@\s*18%|charges?))[^\n]{0,45}?(?:₹|rs\.?|inr)?\s*([0-9,]+\.[0-9]{2})""")
        ),
        HiddenChargeRule(
            category = "LATE_FEE",
            label = "Late Payment Fee",
            regex = Regex("""(?i)(?:late\s+payment\s+(?:fee|charges?)|late\s+fee)[^\n]{0,45}?(?:₹|rs\.?|inr)?\s*([0-9,]+\.[0-9]{2})""")
        ),
        HiddenChargeRule(
            category = "ANNUAL_FEE",
            label = "Annual / Renewal Fee",
            regex = Regex("""(?i)(?:annual\s+(?:fee|membership)|renewal\s+fee|joining\s+fee)[^\n]{0,45}?(?:₹|rs\.?|inr)?\s*([0-9,]+\.[0-9]{2})""")
        ),
        HiddenChargeRule(
            category = "FOREX",
            label = "Forex Markup Fee",
            regex = Regex("""(?i)(?:forex\s+markup|foreign\s+currency\s+markup|cross\s+currency\s+fee)[^\n]{0,45}?(?:₹|rs\.?|inr)?\s*([0-9,]+\.[0-9]{2})""")
        ),
        HiddenChargeRule(
            category = "FUEL_SURCHARGE",
            label = "Fuel Surcharge",
            regex = Regex("""(?i)(?:fuel\s+surcharge(?!\s*(?:waiver|reversal|credit)))[^\n]{0,45}?(?:₹|rs\.?|inr)?\s*([0-9,]+\.[0-9]{2})""")
        ),
        HiddenChargeRule(
            category = "EMI_OTHER",
            label = "EMI / Overlimit / Cash Advance Fee",
            regex = Regex("""(?i)(?:emi\s+processing\s+fee|foreclosure\s+charges?|preclosure\s+fee|overlimit\s+fee|cash\s+advance\s+fee)[^\n]{0,45}?(?:₹|rs\.?|inr)?\s*([0-9,]+\.[0-9]{2})""")
        )
    )

    fun buildMonitorQuery(lookbackDays: Int = 45): String {
        val safeDays = lookbackDays.coerceIn(7, 180)
        return """("Credit Card Statement" OR "New bill from" OR from:google-pay-noreply@google.com OR from:tnebnet.org OR ("Payment Reminder" ("electricity" OR "TNPDCL" OR "TANGEDCO" OR "TNEB"))) newer_than:${safeDays}d -category:promotions -category:social"""
    }

    suspend fun runMonitorScan(
        context: Context,
        accessToken: String,
        transactions: List<TransactionEntity>,
        lookbackDays: Int = 45
    ): GmailBillScanSummary = withContext(Dispatchers.IO) {
        val config = GmailBillMonitorStore.loadConfig(context)
        val encodedQuery = URLEncoder.encode(buildMonitorQuery(lookbackDays), StandardCharsets.UTF_8.name())
        val listUrl = "$GMAIL_BASE_URL?maxResults=$MAX_SCAN_MESSAGES&q=$encodedQuery"
        val listJson = JSONObject(executeGet(listUrl, accessToken))
        val messagesArray = listJson.optJSONArray("messages") ?: JSONArray()

        val detected = mutableListOf<WatchedBillItem>()
        for (i in 0 until messagesArray.length()) {
            val id = messagesArray.optJSONObject(i)?.optString("id").orEmpty()
            if (id.isBlank()) continue
            runCatching {
                val msgJson = JSONObject(executeGet("$GMAIL_BASE_URL/$id?format=full", accessToken))
                val item = inspectMessageForBill(context, accessToken, msgJson, config, transactions)
                if (item != null) detected.add(item)
            }
        }

        val (allBills, newBills) = GmailBillMonitorStore.mergeDetectedBills(context, detected)
        GmailBillMonitorStore.recordLastChecked(context)
        val flaggedCards = allBills.count {
            it.kind == WatchedBillKind.CREDIT_CARD &&
                it.status == WatchedBillStatus.ACTIVE &&
                it.hiddenCharges.isNotEmpty()
        }
        GmailBillScanSummary(
            detectedCount = detected.size,
            newBillCount = newBills.size,
            flaggedCardCount = flaggedCards,
            allBills = allBills
        )
    }

    private fun inspectMessageForBill(
        context: Context,
        accessToken: String,
        msgJson: JSONObject,
        config: GmailBillMonitorConfig,
        transactions: List<TransactionEntity>
    ): WatchedBillItem? {
        val messageId = msgJson.optString("id").trim()
        if (messageId.isBlank()) return null
        val dateMillis = msgJson.optString("internalDate").toLongOrNull() ?: System.currentTimeMillis()
        val payload = msgJson.optJSONObject("payload") ?: return null
        val headers = extractHeaders(payload.optJSONArray("headers"))
        val from = headers["from"].orEmpty()
        val subject = headers["subject"].orEmpty()
        val body = extractTextFromPayload(payload).ifBlank { msgJson.optString("snippet").orEmpty() }
        val pdfAttachmentIds = findPdfAttachmentIds(payload)

        if (config.ccAuditEnabled && isCreditCardStatement(subject, body)) {
            val (pdfText, unlocked, lockedNeedsPwd) = fetchAndDecryptFirstPdf(
                context = context,
                accessToken = accessToken,
                messageId = messageId,
                attachmentIds = pdfAttachmentIds,
                fromHeader = from
            )
            val trackedSpend = estimateTrackedCardSpend(transactions, dateMillis)
            return parseCreditCardStatementEmail(
                messageId = messageId,
                fromHeader = from,
                subject = subject,
                body = body,
                pdfText = pdfText,
                pdfUnlocked = unlocked,
                pdfLockedNeedsPassword = lockedNeedsPwd,
                dateMillis = dateMillis,
                trackedSpendPaise = trackedSpend
            )
        }

        if (config.utilityBillsEnabled) {
            val pdfText = if (pdfAttachmentIds.isNotEmpty() && from.contains("tnebnet.org", ignoreCase = true)) {
                fetchAndDecryptFirstPdf(context, accessToken, messageId, pdfAttachmentIds, from).first
            } else {
                null
            }
            return parseUtilityBillEmail(
                messageId = messageId,
                fromHeader = from,
                subject = subject,
                body = body,
                pdfText = pdfText,
                dateMillis = dateMillis
            )
        }
        return null
    }

    /**
     * Pure-JVM parser for utility / EB bill reminders (Google Pay TNPDCL, TANGEDCO, Amazon Pay).
     */
    fun parseUtilityBillEmail(
        messageId: String,
        fromHeader: String,
        subject: String,
        body: String,
        pdfText: String? = null,
        dateMillis: Long
    ): WatchedBillItem? {
        val combined = listOf(subject, body, pdfText.orEmpty()).filter { it.isNotBlank() }.joinToString("\n")
        val lower = combined.lowercase(Locale.US)
        val lowerFrom = fromHeader.lowercase(Locale.US)

        val isGpayBill = "google-pay-noreply@google.com" in lowerFrom || "new bill from" in lower
        val isTangedcoDirect = "tnebnet.org" in lowerFrom || "tangedco bill" in lower
        val isAmazonUtility = "amazonpay.in" in lowerFrom &&
            ("electricity" in lower || "tnpdcl" in lower || "tangedco" in lower || "tneb" in lower)
        if (!isGpayBill && !isTangedcoDirect && !isAmazonUtility) return null

        val source = when {
            isGpayBill -> "Google Pay Reminder"
            isTangedcoDirect -> "TANGEDCO Direct"
            else -> "Amazon Pay Reminder"
        }

        val biller = when {
            isTangedcoDirect -> {
                val sc = TANGEDCO_SC_REGEX.find(combined)?.groupValues?.getOrNull(1)?.trim()
                if (!sc.isNullOrBlank()) "TANGEDCO EB Bill (SC $sc)" else "TANGEDCO Electricity Bill"
            }
            isGpayBill -> {
                val matched = GPAY_BILLER_REGEX.find(combined)?.groupValues?.getOrNull(1)?.trim()
                matched?.ifBlank { "Utility Bill" } ?: "Utility Bill"
            }
            else -> if ("tnpdcl" in lower) "TNPDCL Electricity Bill" else "Electricity Bill"
        }

        val amtPaise = extractBillAmountPaise(combined)
        val dueLabel = DUE_DATE_REGEX.find(combined)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val dueMillis = parseFlexibleDateMillis(dueLabel)
        val acctName = ACCOUNT_NAME_REGEX.find(combined)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val subtitle = when {
            acctName.isNotBlank() -> acctName
            isTangedcoDirect -> "Direct PDF bill from noreply@tnebnet.org"
            else -> "Detected from $source"
        }

        val normalizedBillerKey = if ("tnpdcl" in lower || "tangedco" in lower || "tneb" in lower) {
            "tnpdcl"
        } else {
            biller.lowercase(Locale.US).replace(Regex("""[^a-z0-9]"""), "").take(16)
        }
        val dedupeKey = "util_${normalizedBillerKey}_${amtPaise}_${dueLabel.lowercase(Locale.US).replace(" ", "")}"

        return WatchedBillItem(
            id = "bill_$messageId",
            dedupeKey = dedupeKey,
            kind = WatchedBillKind.UTILITY,
            title = biller,
            subtitle = subtitle,
            source = source,
            amountPaise = amtPaise,
            dueDateLabel = if (dueLabel.isNotBlank()) "Due $dueLabel" else "Bill received",
            dueDateMillis = dueMillis,
            status = WatchedBillStatus.ACTIVE,
            detectedAtMillis = dateMillis
        )
    }

    /**
     * Pure-JVM parser & hidden-charges auditor for Credit Card statement emails (+ unlocked PDF text).
     */
    fun parseCreditCardStatementEmail(
        messageId: String,
        fromHeader: String,
        subject: String,
        body: String,
        pdfText: String? = null,
        pdfUnlocked: Boolean = false,
        pdfLockedNeedsPassword: Boolean = false,
        dateMillis: Long,
        trackedSpendPaise: Long? = null
    ): WatchedBillItem? {
        if (!isCreditCardStatement(subject, body)) return null
        val combined = listOf(subject, body, pdfText.orEmpty()).filter { it.isNotBlank() }.joinToString("\n")
        val last4 = CARD_LAST4_REGEX.find(combined)?.groupValues?.getOrNull(1)
        val period = PERIOD_REGEX.find(subject)?.groupValues?.getOrNull(1)?.trim()
        val dueLabel = DUE_DATE_REGEX.find(combined)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        val dueMillis = parseFlexibleDateMillis(dueLabel)
        val totalDuePaise = extractRegexAmountPaise(TOTAL_DUE_REGEX, combined) ?: 0L
        val minDuePaise = extractRegexAmountPaise(MIN_DUE_REGEX, combined)
        val cardTitle = buildCardTitle(subject, fromHeader, last4)
        val hiddenCharges = if (!pdfText.isNullOrBlank()) {
            auditStatementTextForHiddenCharges(pdfText)
        } else {
            auditStatementTextForHiddenCharges(body)
        }

        val subtitleParts = buildList {
            if (!period.isNullOrBlank()) add(period)
            if (minDuePaise != null && minDuePaise > 0L) add("Min due ₹${minDuePaise / 100}")
            if (pdfLockedNeedsPassword) add("PDF locked — add password in Settings")
        }
        val dedupeKey = "cc_${last4 ?: cardTitle.take(12)}_${dueLabel.lowercase(Locale.US).replace(" ", "")}"

        return WatchedBillItem(
            id = "cc_$messageId",
            dedupeKey = dedupeKey,
            kind = WatchedBillKind.CREDIT_CARD,
            title = cardTitle,
            subtitle = subtitleParts.joinToString(" • ").ifBlank { "Credit Card Statement" },
            source = if (pdfUnlocked) "Statement PDF Audited" else "Statement Email",
            amountPaise = totalDuePaise,
            dueDateLabel = if (dueLabel.isNotBlank()) "Due $dueLabel" else "Statement ready",
            dueDateMillis = dueMillis,
            cardLast4 = last4,
            billingPeriod = period,
            minDuePaise = minDuePaise,
            pdfUnlocked = pdfUnlocked,
            pdfLockedNeedsPassword = pdfLockedNeedsPassword,
            hiddenCharges = hiddenCharges,
            trackedSpendPaise = trackedSpendPaise,
            status = WatchedBillStatus.ACTIVE,
            detectedAtMillis = dateMillis
        )
    }

    /**
     * 7-point pure-JVM hidden-charges scanner on credit card statement text.
     */
    fun auditStatementTextForHiddenCharges(statementText: String): List<HiddenChargeFinding> {
        if (statementText.isBlank()) return emptyList()
        val findings = mutableListOf<HiddenChargeFinding>()
        for (rule in HIDDEN_CHARGE_RULES) {
            val match = rule.regex.find(statementText) ?: continue
            val rawNum = match.groupValues.getOrNull(1)?.replace(",", "") ?: continue
            val value = rawNum.toDoubleOrNull() ?: continue
            val paise = Money.toPaise(value)
            if (paise > 0L) {
                val snippet = match.value.replace(Regex("""\s+"""), " ").trim().take(70)
                findings.add(
                    HiddenChargeFinding(
                        category = rule.category,
                        label = rule.label,
                        amountPaise = paise,
                        detail = snippet
                    )
                )
            }
        }
        return findings
    }

    private fun isCreditCardStatement(subject: String, body: String): Boolean {
        val subLower = subject.lowercase(Locale.US)
        val bodyLower = body.lowercase(Locale.US)
        return ("credit card statement" in subLower || "card statement" in subLower) ||
            ("credit card statement" in bodyLower && "payment due" in bodyLower)
    }

    private fun buildCardTitle(subject: String, fromHeader: String, last4: String?): String {
        val subLower = subject.lowercase(Locale.US)
        val base = when {
            "amazon pay icici" in subLower -> "Amazon Pay ICICI"
            "icici" in subLower || "icici" in fromHeader.lowercase(Locale.US) -> "ICICI Credit Card"
            "hdfc" in subLower || "hdfc" in fromHeader.lowercase(Locale.US) -> "HDFC Credit Card"
            "sbi" in subLower || "sbi" in fromHeader.lowercase(Locale.US) -> "SBI Credit Card"
            "axis" in subLower || "axis" in fromHeader.lowercase(Locale.US) -> "Axis Credit Card"
            else -> "Credit Card"
        }
        return if (!last4.isNullOrBlank()) "$base XX$last4" else base
    }

    private fun extractBillAmountPaise(text: String): Long {
        val preferred = extractRegexAmountPaise(BILL_AMOUNT_REGEX, text)
        if (preferred != null && preferred > 0L) return preferred
        val fallback = extractRegexAmountPaise(CURRENCY_AMOUNT_REGEX, text)
        return fallback ?: 0L
    }

    private fun extractRegexAmountPaise(regex: Regex, text: String): Long? {
        val raw = regex.find(text)?.groupValues?.getOrNull(1)?.replace(",", "") ?: return null
        val value = raw.toDoubleOrNull() ?: return null
        return Money.toPaise(value).takeIf { it > 0L }
    }

    internal fun parseFlexibleDateMillis(raw: String): Long? {
        val clean = raw.trim().replace(",", "")
        if (clean.isBlank()) return null
        val patterns = listOf(
            "MMMM d yyyy",
            "MMM d yyyy",
            "d MMMM yyyy",
            "d MMM yyyy",
            "dd/MM/yyyy",
            "dd-MM-yyyy"
        )
        for (p in patterns) {
            val parsed = runCatching {
                LocalDate.parse(clean, DateTimeFormatter.ofPattern(p, Locale.ENGLISH))
            }.getOrNull()
            if (parsed != null) {
                return parsed.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            }
        }
        return null
    }

    private fun estimateTrackedCardSpend(transactions: List<TransactionEntity>, statementMillis: Long): Long? {
        val windowStart = statementMillis - THIRTY_DAYS_MS
        val sum = transactions
            .filter { it.type == TxType.EXPENSE && it.dateMillis in windowStart..statementMillis }
            .sumOf { it.amountPaise }
        return sum.takeIf { it > 0L }
    }

    private fun fetchAndDecryptFirstPdf(
        context: Context,
        accessToken: String,
        messageId: String,
        attachmentIds: List<String>,
        fromHeader: String
    ): Triple<String?, Boolean, Boolean> {
        val attId = attachmentIds.firstOrNull() ?: return Triple(null, false, false)
        val bytes = runCatching {
            val attJson = JSONObject(executeGet("$GMAIL_BASE_URL/$messageId/attachments/$attId", accessToken))
            val data = attJson.optString("data")
            decodeBase64UrlBytes(data)
        }.getOrNull() ?: return Triple(null, false, false)

        if (bytes.isEmpty()) return Triple(null, false, false)
        PDFBoxResourceLoader.init(context.applicationContext)

        val candidates = listOf("") + GmailBillMonitorStore.matchingPasswordsForSender(context, fromHeader)
        for (pwd in candidates) {
            val extracted = runCatching {
                val doc = if (pwd.isEmpty()) PDDocument.load(bytes) else PDDocument.load(bytes, pwd)
                doc.use {
                    PDFTextStripper().apply { sortByPosition = true }.getText(it)
                }
            }.getOrNull()
            if (!extracted.isNullOrBlank()) {
                return Triple(extracted, true, false)
            }
        }
        return Triple(null, false, true)
    }

    private fun findPdfAttachmentIds(payload: JSONObject): List<String> {
        val out = mutableListOf<String>()
        collectPdfAttachmentIds(payload, out)
        return out
    }

    private fun collectPdfAttachmentIds(part: JSONObject, out: MutableList<String>) {
        val filename = part.optString("filename").lowercase(Locale.US)
        val mime = part.optString("mimeType").lowercase(Locale.US)
        val attId = part.optJSONObject("body")?.optString("attachmentId").orEmpty()
        if (attId.isNotBlank() && (filename.endsWith(".pdf") || "pdf" in mime)) {
            out.add(attId)
        }
        val subParts = part.optJSONArray("parts") ?: return
        for (i in 0 until subParts.length()) {
            val sub = subParts.optJSONObject(i) ?: continue
            collectPdfAttachmentIds(sub, out)
        }
    }

    private fun extractHeaders(headersArray: JSONArray?): Map<String, String> {
        if (headersArray == null) return emptyMap()
        val map = mutableMapOf<String, String>()
        for (i in 0 until headersArray.length()) {
            val obj = headersArray.optJSONObject(i) ?: continue
            val name = obj.optString("name").lowercase(Locale.US)
            if (name.isNotBlank()) map[name] = obj.optString("value")
        }
        return map
    }

    private fun extractTextFromPayload(payload: JSONObject): String {
        val plain = mutableListOf<String>()
        val html = mutableListOf<String>()
        collectBody(payload, plain, html)
        val p = plain.joinToString("\n").trim()
        if (p.isNotBlank()) return p
        return GmailTransactionReader.stripHtmlToText(html.joinToString("\n"))
    }

    private fun collectBody(part: JSONObject, plain: MutableList<String>, html: MutableList<String>) {
        val mime = part.optString("mimeType").lowercase(Locale.US)
        val data = part.optJSONObject("body")?.optString("data").orEmpty()
        if (data.isNotBlank()) {
            val decoded = GmailTransactionReader.decodeBase64Url(data)
            when {
                mime.startsWith("text/plain") -> if (decoded.isNotBlank()) plain.add(decoded)
                mime.startsWith("text/html") -> if (decoded.isNotBlank()) html.add(decoded)
            }
        }
        val subParts = part.optJSONArray("parts") ?: return
        for (i in 0 until subParts.length()) {
            val sub = subParts.optJSONObject(i) ?: continue
            collectBody(sub, plain, html)
        }
    }

    private fun decodeBase64UrlBytes(encoded: String): ByteArray {
        val cleaned = encoded.trim()
        if (cleaned.isEmpty()) return ByteArray(0)
        val padded = when (cleaned.length % 4) {
            2 -> "$cleaned=="
            3 -> "$cleaned="
            else -> cleaned
        }
        return Base64.getUrlDecoder().decode(padded)
    }

    private fun executeGet(urlString: String, accessToken: String): String {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Accept", "application/json")
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = if (stream != null) {
                BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).use { it.readText() }
            } else {
                ""
            }
            if (code == 401 || code == 403) {
                throw GmailUnauthorizedException("Gmail access expired or denied (HTTP $code).")
            }
            if (code !in 200..299) throw IOException("Gmail request failed (HTTP $code).")
            return body
        } finally {
            conn.disconnect()
        }
    }
}
