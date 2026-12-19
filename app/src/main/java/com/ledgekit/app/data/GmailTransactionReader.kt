package com.ledgekit.app.data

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
import java.util.Base64
import java.util.Locale

data class GmailScanResult(
    val entries: List<ParsedStatementEntry>,
    val scannedMessages: Int,
    val warnings: List<String> = emptyList()
)

class GmailUnauthorizedException(message: String) : IllegalStateException(message)

/**
 * On-device Gmail REST API v1 transaction scanner.
 * Reads recent bank, card, UPI, and merchant receipt emails using an incremental
 * read-only OAuth token (`gmail.readonly`) and converts them into [ParsedStatementEntry]
 * items for user review in Statement Import.
 */
object GmailTransactionReader {

    private const val GMAIL_BASE_URL = "https://gmail.googleapis.com/gmail/v1/users/me/messages"
    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 18_000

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
        Regex(
            """\b(?:utr|ref(?:erence)?\s*(?:no\.?|id)?|refno|txn\s*id|order\s*(?:id|no\.?|number|#)|upi\s*ref(?:\s*no\.?)?)[:#\s-]+([A-Za-z0-9-]{6,26})""",
            RegexOption.IGNORE_CASE
        )
    )
    private val ACCOUNT_HINT_PATTERNS = listOf(
        Regex("""((?:ICICI|HDFC|SBI|Axis|Kotak|Indian|IOB|Canara|IDFC|IndusInd|Yes|Federal|RBL|AU|HSBC|Amex|Citi)[^.\n,]{0,28}?(?:Card|Account|A/c)\s*(?:ending\s*(?:with|in)?\s*)?(?:XX|X+|\*+)?\d{3,4})""", RegexOption.IGNORE_CASE),
        Regex("""((?:Pluxee|Sodexo)\s+(?:Meal|Fuel|Gift|Benefits?)?\s*(?:Card|Wallet)(?:[^.\n,]{0,20})?)""", RegexOption.IGNORE_CASE),
        Regex("""((?:Credit|Debit)\s*Card\s*(?:ending\s*(?:with|in)?\s*)?(?:XX|X+|\*+)?\d{3,4})""", RegexOption.IGNORE_CASE),
        Regex("""((?:A/c|Acct|Account)\s*(?:No\.?\s*)?(?:ending\s*(?:with|in)?\s*)?(?:XX|X+|\*+)?\d{3,4})""", RegexOption.IGNORE_CASE)
    )
    private val DEBIT_KEYWORDS = listOf(
        "debited", "debit inr", "debit rs", "debit ₹", "spent on", "spent using",
        "paid", "payment of", "charged", "withdrawn", "purchase", "order confirmed",
        "order placed", "receipt for", "invoice for", "transaction of", "has been used for"
    )
    private val CREDIT_KEYWORDS = listOf(
        "credited", "received", "deposited", "refund of", "refund credited",
        "reversal of", "cashback credited", "cashback received", "salary credited"
    )
    private val EMAIL_IGNORE_KEYWORDS = listOf(
        "one time password", "verification code", "security code", "login alert",
        "password reset", "declined", "failed", "unsuccessful", "collect request",
        "has requested money", "requested money", "will be debited",
        "statement is ready", "statement is generated", "e-statement", "estatement",
        "monthly statement", "total due", "minimum due", "pay total due",
        "due on", "is due by", "payment due", "overdue", "emi due",
        "unlock", "use code", "promo code", "coupon", "get up to", "upto",
        "apply now", "avail now", "shop now", "wishlist", "% off", "biggest sale",
        "lifetime free", "endless rewards", "invite a friend", "earn ₹", "earn rs",
        "earn points", "scratch card", "pre-approved", "loan offer", "credit limit",
        "upgrade your card", "no longer linked", "one-view", "kyc"
    )
    private val OTP_WORD_REGEX = Regex("""\botp\b""", RegexOption.IGNORE_CASE)
    private val EMAIL_BOILERPLATE_CUT = Regex(
        """(?i)(?:\bto\s+dispute\b|\bif\s+you\s+(?:have\s+not|did\s+not|didn't)\b|\bnot\s+you\?|\bsms\s+block\b|\bcall\s+1800|\bthis\s+is\s+a\s+(?:system|computer)\s+generated\b|\bwarm\s+regards\b|\bsincerely\b|\bdisclaimer\s*:).*$""",
        RegexOption.DOT_MATCHES_ALL
    )
    private val ICICI_UPI_CC_MERCHANT = Regex(
        """\bUPI-\d{8,20}-([A-Za-z0-9][A-Za-z0-9 &._'-]{1,40})""",
        RegexOption.IGNORE_CASE
    )
    private val AXIS_HDFC_UPI_SLASH_MERCHANT = Regex(
        """\bUPI/(?:P2A|P2M|P2P)/\d{6,20}/([A-Za-z0-9][A-Za-z0-9 &._'-]{1,40})""",
        RegexOption.IGNORE_CASE
    )
    private val INFO_MERCHANT_REGEX = Regex(
        """(?i)\b(?:info|merchant|merchant\s+name|at|to|towards|for\s+order\s+at|paid\s+to)\s*[:\-]?\s*([A-Za-z][A-Za-z0-9 &._'-]{1,40}?)(?=\s*(?:\.|,|\bon\b|\busing\b|\bvia\b|\bfrom\b|\bref\b|\butr\b|\bfor\s+(?:rs|inr|₹)|\bavail|$))"""
    )
    private val NOISE_MERCHANT_REGEX = Regex(
        """(?i)^(?:dispute.*|call\s+\d+.*|sms\s+block.*|block\s+\d+.*|upi|imps|neft|rtgs|bank|alert|transaction\s+alert|debit\s+alert|credit\s+alert|icici\s+bank|hdfc\s+bank|axis\s+bank|sbi|your\s+account|your\s+card|credit\s+card|debit\s+card)$"""
    )
    private val KNOWN_BRANDS = listOf(
        "Swiggy" to "Swiggy",
        "Zomato" to "Zomato",
        "Amazon" to "Amazon",
        "Flipkart" to "Flipkart",
        "Blinkit" to "Blinkit",
        "Zepto" to "Zepto",
        "BigBasket" to "BigBasket",
        "Uber" to "Uber",
        "Ola" to "Ola",
        "Rapido" to "Rapido",
        "IRCTC" to "IRCTC",
        "BookMyShow" to "BookMyShow",
        "Netflix" to "Netflix",
        "Spotify" to "Spotify",
        "Airtel" to "Airtel",
        "Jio" to "Jio",
        "ACT Fibernet" to "ACT Fibernet",
        "Pluxee" to "Pluxee",
        "PhonePe" to "PhonePe",
        "Google Pay" to "Google Pay",
        "Paytm" to "Paytm",
        "CRED" to "CRED"
    )

    fun buildSearchQuery(lookbackDays: Int): String {
        val safeDays = lookbackDays.coerceIn(1, 365)
        return """(debited OR credited OR "transaction alert" OR "payment of" OR "spent on" OR "spent using" OR "spent from Pluxee" OR "Pluxee" OR from:pluxee.in OR from:sodexo.com OR "UPI" OR "order confirmed" OR "receipt") (INR OR Rs OR "₹") newer_than:${safeDays}d -category:promotions -category:social"""
    }

    suspend fun fetchTransactions(
        accessToken: String,
        lookbackDays: Int = 30,
        maxMessages: Int = 60
    ): GmailScanResult = withContext(Dispatchers.IO) {
        val query = buildSearchQuery(lookbackDays)
        val encodedQuery = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val listUrl = "$GMAIL_BASE_URL?maxResults=${maxMessages.coerceIn(1, 100)}&q=$encodedQuery"
        val listJson = JSONObject(executeGet(listUrl, accessToken))
        val messagesArray = listJson.optJSONArray("messages") ?: JSONArray()

        if (messagesArray.length() == 0) {
            return@withContext GmailScanResult(
                entries = emptyList(),
                scannedMessages = 0,
                warnings = listOf("No bank or receipt emails found in the last $lookbackDays days.")
            )
        }

        val parsedEntries = mutableListOf<ParsedStatementEntry>()
        var scannedCount = 0
        for (i in 0 until messagesArray.length()) {
            val id = messagesArray.optJSONObject(i)?.optString("id").orEmpty()
            if (id.isBlank()) continue
            scannedCount++
            try {
                val msgUrl = "$GMAIL_BASE_URL/$id?format=full"
                val msgJson = JSONObject(executeGet(msgUrl, accessToken))
                val entry = parseGmailMessageJson(msgJson)
                if (entry != null) {
                    parsedEntries.add(entry)
                }
            } catch (e: GmailUnauthorizedException) {
                throw e
            } catch (_: Exception) {
                // Skip individual malformed or transient messages without aborting the scan
            }
        }

        val warnings = if (parsedEntries.isEmpty()) {
            listOf("Scanned $scannedCount email(s), but none matched confirmed debit/credit transactions.")
        } else {
            emptyList()
        }

        GmailScanResult(
            entries = parsedEntries.sortedByDescending { it.dateMillis },
            scannedMessages = scannedCount,
            warnings = warnings
        )
    }

    internal fun parseGmailMessageJson(msgJson: JSONObject): ParsedStatementEntry? {
        val messageId = msgJson.optString("id").trim()
        if (messageId.isBlank()) return null

        val dateMillis = msgJson.optString("internalDate").toLongOrNull()
            ?: System.currentTimeMillis()
        val payload = msgJson.optJSONObject("payload") ?: return null
        val headers = extractHeaders(payload.optJSONArray("headers"))
        val from = headers["from"].orEmpty()
        val subject = headers["subject"].orEmpty()
        val snippet = msgJson.optString("snippet").orEmpty()
        val bodyText = extractPlainOrHtmlText(payload).ifBlank { snippet }

        return parseEmailTransaction(
            messageId = messageId,
            fromHeader = from,
            subject = subject,
            body = bodyText,
            dateMillis = dateMillis
        )
    }

    /**
     * Pure-JVM parser for bank, card, UPI, and merchant transaction emails.
     */
    fun parseEmailTransaction(
        messageId: String,
        fromHeader: String,
        subject: String,
        body: String,
        dateMillis: Long
    ): ParsedStatementEntry? {
        val cleanSubject = subject.trim()
        val cleanBody = normalizeWhitespace(body)
        val combined = listOf(cleanSubject, cleanBody).filter { it.isNotEmpty() }.joinToString(" — ")
        if (combined.length < 10) return null
        if (isIgnoredEmail(cleanSubject, cleanBody)) return null

        val strippedBody = stripEmailBoilerplate(cleanBody)
        val workingText = listOf(cleanSubject, strippedBody).filter { it.isNotEmpty() }.joinToString(" — ")
        val lower = workingText.lowercase(Locale.US)

        val isDebit = DEBIT_KEYWORDS.any { it in lower }
        val isCredit = CREDIT_KEYWORDS.any { it in lower }
        if (!isDebit && !isCredit) return null

        val amtMatch = AMOUNT_REGEX.find(workingText) ?: BARE_BANK_AMOUNT_REGEX.find(workingText) ?: return null
        val amtDouble = amtMatch.groupValues[1].replace(",", "").toDoubleOrNull() ?: return null
        val amtPaise = Money.toPaise(amtDouble)
        if (amtPaise <= 0L) return null

        val isCardBillPayment = ("payment of" in lower || "payment towards" in lower) &&
            "received" in lower &&
            ("credit card" in lower || "card" in lower)
        val txType = when {
            isCardBillPayment -> TxType.TRANSFER
            isCredit && !isDebit -> TxType.INCOME
            else -> TxType.EXPENSE
        }

        val referenceId = extractReference(workingText)
        val accountHint = extractAccountHint(workingText)
        val senderLabel = extractSenderLabel(fromHeader)
        val merchant = extractMerchant(cleanSubject, strippedBody, fromHeader, senderLabel)

        return ParsedStatementEntry(
            id = "gmail_$messageId",
            title = merchant,
            rawDetails = workingText.take(280),
            amountPaise = amtPaise,
            type = txType,
            dateMillis = dateMillis,
            hasTimeComponent = true,
            referenceId = referenceId.ifBlank { null },
            accountHint = accountHint.ifBlank { null },
            sourceApp = "Gmail • $senderLabel"
        )
    }

    internal fun isIgnoredEmail(subject: String, body: String): Boolean {
        val combined = "$subject $body".lowercase(Locale.US)
        if (OTP_WORD_REGEX.containsMatchIn(combined)) return true
        if (EMAIL_IGNORE_KEYWORDS.any { it in combined }) return true
        val mentionsCashback = "cashback" in combined
        val hasSettlementVerb = "credited" in combined || "received" in combined || "deposited" in combined
        return mentionsCashback && !hasSettlementVerb
    }

    internal fun stripEmailBoilerplate(raw: String): String {
        val noBoilerplate = EMAIL_BOILERPLATE_CUT.replace(raw, "").trim()
        return UpiNotificationCaptureStore.stripSmsBoilerplate(noBoilerplate)
    }

    internal fun decodeBase64Url(encoded: String): String {
        val cleaned = encoded.trim()
        if (cleaned.isEmpty()) return ""
        return try {
            val padded = when (cleaned.length % 4) {
                2 -> "$cleaned=="
                3 -> "$cleaned="
                else -> cleaned
            }
            String(Base64.getUrlDecoder().decode(padded), StandardCharsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }

    internal fun stripHtmlToText(html: String): String {
        if (html.isBlank()) return ""
        val withoutScripts = html
            .replace(Regex("""(?is)<style[^>]*>.*?</style>"""), " ")
            .replace(Regex("""(?is)<script[^>]*>.*?</script>"""), " ")
            .replace(Regex("""(?i)<br\s*/?>|</p>|</div>|</tr>|</li>"""), "\n")
            .replace(Regex("""<[^>]+>"""), " ")
        val decoded = withoutScripts
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#8377;", "₹")
            .replace("&#x20b9;", "₹", ignoreCase = true)
            .replace("&rupee;", "₹", ignoreCase = true)
        return normalizeWhitespace(decoded)
    }

    private fun extractHeaders(headersArray: JSONArray?): Map<String, String> {
        if (headersArray == null) return emptyMap()
        val map = mutableMapOf<String, String>()
        for (i in 0 until headersArray.length()) {
            val obj = headersArray.optJSONObject(i) ?: continue
            val name = obj.optString("name").lowercase(Locale.US)
            val value = obj.optString("value")
            if (name.isNotBlank()) map[name] = value
        }
        return map
    }

    private fun extractPlainOrHtmlText(payload: JSONObject): String {
        val plainParts = mutableListOf<String>()
        val htmlParts = mutableListOf<String>()
        collectBodyParts(payload, plainParts, htmlParts)
        val plain = plainParts.joinToString("\n").trim()
        if (plain.isNotBlank()) return normalizeWhitespace(plain)
        val html = htmlParts.joinToString("\n").trim()
        return stripHtmlToText(html)
    }

    private fun collectBodyParts(
        part: JSONObject,
        plainOut: MutableList<String>,
        htmlOut: MutableList<String>
    ) {
        val mimeType = part.optString("mimeType").lowercase(Locale.US)
        val bodyData = part.optJSONObject("body")?.optString("data").orEmpty()
        if (bodyData.isNotBlank()) {
            val decoded = decodeBase64Url(bodyData)
            when {
                mimeType.startsWith("text/plain") -> if (decoded.isNotBlank()) plainOut.add(decoded)
                mimeType.startsWith("text/html") -> if (decoded.isNotBlank()) htmlOut.add(decoded)
            }
        }
        val subParts = part.optJSONArray("parts") ?: return
        for (i in 0 until subParts.length()) {
            val sub = subParts.optJSONObject(i) ?: continue
            collectBodyParts(sub, plainOut, htmlOut)
        }
    }

    private fun extractReference(text: String): String {
        for (pattern in UTR_PATTERNS) {
            for (match in pattern.findAll(text)) {
                val hit = match.groupValues.getOrNull(1)?.trim()
                if (!hit.isNullOrBlank() && hit.any { it.isDigit() }) return hit
            }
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

    private fun extractSenderLabel(fromHeader: String): String {
        val raw = fromHeader.trim()
        if (raw.isBlank()) return "Email"
        val display = raw.substringBefore("<").trim().trim('"', '\'')
        if (display.isNotBlank() && !display.contains("@")) {
            return display.take(28)
        }
        val domain = raw.substringAfter("@", "").substringBefore(">").substringBefore(".")
        return if (domain.isNotBlank()) {
            domain.replaceFirstChar { it.uppercase(Locale.US) }.take(24)
        } else {
            "Email"
        }
    }

    private fun extractMerchant(
        subject: String,
        strippedBody: String,
        fromHeader: String,
        senderLabel: String
    ): String {
        for (pattern in listOf(ICICI_UPI_CC_MERCHANT, AXIS_HDFC_UPI_SLASH_MERCHANT, INFO_MERCHANT_REGEX)) {
            val hit = pattern.find(strippedBody)?.groupValues?.getOrNull(1)
                ?.trim()
                ?.trimEnd('.', ',', ';', '-')
                ?.takeIf { it.length in 2..42 && !NOISE_MERCHANT_REGEX.containsMatchIn(it) }
            if (hit != null) return hit
        }

        val combinedMeta = "$fromHeader $subject"
        for ((needle, label) in KNOWN_BRANDS) {
            if (combinedMeta.contains(needle, ignoreCase = true)) {
                return label
            }
        }

        val cleanSubject = subject
            .replace(AMOUNT_REGEX, "")
            .replace(Regex("""(?i)\b(transaction|alert|notification|debited|credited|payment|successful|for|of|your|order|confirmed|receipt|invoice)\b"""), "")
            .replace(Regex("""[:\-|]+"""), " ")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
        if (cleanSubject.length in 2..40 && !NOISE_MERCHANT_REGEX.containsMatchIn(cleanSubject)) {
            return cleanSubject
        }
        return if (senderLabel.isNotBlank() && !NOISE_MERCHANT_REGEX.containsMatchIn(senderLabel)) {
            senderLabel
        } else {
            "Email Transaction"
        }
    }

    private fun normalizeWhitespace(raw: String): String {
        return raw
            .replace("\r\n", "\n")
            .replace(Regex("""[ \t]+"""), " ")
            .replace(Regex("""\n{2,}"""), "\n")
            .trim()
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
                throw GmailUnauthorizedException("Gmail access expired or denied (HTTP $code). Please authorize again.")
            }
            if (code !in 200..299) {
                throw IOException("Gmail request failed (HTTP $code).")
            }
            return body
        } finally {
            conn.disconnect()
        }
    }
}
