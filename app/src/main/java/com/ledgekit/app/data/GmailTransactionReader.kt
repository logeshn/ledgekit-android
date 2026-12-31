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

    private val PREFERRED_AMOUNT_PATTERNS = listOf(
        Regex(
            """(?i)\b(?:total\s+paid|paid\s+via\s+[A-Za-z0-9 /\-]{1,28}|you\s+paid\s+using\s+[A-Za-z0-9 /\-]{1,20}|amount\s+paid(?:\s*\([^)]{1,24}\))?|bill\s+total|grand\s+total|order\s+total|total\s+amount|selected\s+price)\s*[:\-|\s]{0,10}(?:₹|rs\.?|inr)\s*([0-9,]+(?:\.[0-9]{1,2})?)"""
        ),
        Regex(
            """(?i)\b(?:amount\s*\(\s*inr\s*\)|amount\s+debited|amount\s+credited)\s*[:\-|\s]{0,8}(?:₹|rs\.?|inr)?\s*([0-9,]+(?:\.[0-9]{1,2})?)"""
        ),
        Regex(
            """(?i)\b(?:grand\s+total|order\s+total|total\s+amount|total)\s*[:\-|\s]{0,6}([0-9,]+(?:\.[0-9]{1,2})?)\s*(?:inr|rs\.?|₹)"""
        ),
        Regex(
            """(?i)\b(?:transaction\s+of|debited\s+for|debited\s+by|credited\s+for|credited\s+by|reversal\s+of|payment\s+of|spent\s+of)\s*(?:₹|rs\.?|inr)\s*([0-9,]+(?:\.[0-9]{1,2})?)"""
        ),
        Regex(
            """(?i)\bamount\s*[:\-|\s]{0,6}(?:₹|rs\.?|inr)\s*([0-9,]+(?:\.[0-9]{1,2})?)"""
        )
    )
    private val IRCTC_TOTAL_FARE_REGEX = Regex(
        """(?i)total\s+fare\s*\*?\s*\|?\s*\n([^\n]{1,140})"""
    )
    private val AMOUNT_REGEX = Regex(
        """(?:₹|rs\.?|inr)\s*([0-9,]+(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val SUFFIX_AMOUNT_REGEX = Regex(
        """\b([0-9,]+(?:\.[0-9]{1,2})?)\s*(?:inr|rs\.?|₹)""",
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
            """\b(?:transaction\s+number|transaction\s+id|payment\s+id|booking\s+id|ride\s+id|pnr\s*(?:no\.?|number)?|utr(?:\s*(?:no\.?|number|id))?|ref(?:erence)?\s*(?:no\.?|id)?|refno|txn\s*id|order\s*(?:id|no\.?|number|#)|upi\s*ref(?:\s*no\.?)?)[:#*|\s-]+([A-Za-z0-9_-]{6,28})""",
            RegexOption.IGNORE_CASE
        )
    )
    private val ACCOUNT_HINT_PATTERNS = listOf(
        Regex("""((?:ICICI|HDFC|SBI|Axis|Kotak|Indian|IOB|Canara|IDFC|IndusInd|Yes|Federal|RBL|AU|HSBC|Amex|Citi)[^.\n,]{0,28}?(?:Card|Account|A/c)\s*(?:account\s*)?(?:ending\s*(?:with|in)?\s*)?(?:XX|X+|\*+)?\d{3,4})""", RegexOption.IGNORE_CASE),
        Regex("""(Last\s+4\s+Digit(?:s)?\s+of\s+(?:Account|Card)\s*[:|]?\s*[A-Z0-9*]{3,8})""", RegexOption.IGNORE_CASE),
        Regex("""((?:Pluxee|Sodexo)\s+(?:Meal|Fuel|Gift|Benefits?)?\s*(?:Card|Wallet)(?:[^.\n,]{0,20})?)""", RegexOption.IGNORE_CASE),
        Regex("""((?:Credit|Debit)\s*Card\s*(?:ending\s*(?:with|in)?\s*)?(?:XX|X+|\*+)?\d{3,4})""", RegexOption.IGNORE_CASE),
        Regex("""((?:A/c|Acct|Account)\s*(?:No\.?\s*)?(?:ending\s*(?:with|in)?\s*)?(?:XX|X+|\*+)?\d{3,6})""", RegexOption.IGNORE_CASE)
    )
    private val DEBIT_KEYWORDS = listOf(
        "debited", "debit inr", "debit rs", "debit ₹", "spent on", "spent using",
        "paid", "payment of", "payment successful", "charged", "withdrawn", "cash withdrawal",
        "purchase", "order confirmed", "order placed", "thanks for your order", "ordered:",
        "booking is confirmed", "booking confirmation", "ticket confirmation",
        "receipt for", "invoice for", "rapido invoice", "selected price",
        "transaction of", "has been used for", "has been done using your",
        "was delivered in just", "order was delivered", "was successfully delivered"
    )
    private val CREDIT_KEYWORDS = listOf(
        "credited", "has credit for", "received", "deposited", "bna-deposit",
        "refund of", "refund credited", "reversal of", "cashback credited",
        "cashback received", "salary credited", "has been cancelled successfully"
    )
    private val SUBJECT_IGNORE_KEYWORDS = listOf(
        "one time password", "verification code", "security code", "login alert",
        "password reset", "declined", "failed", "unsuccessful", "collect request",
        "has requested money", "requested money", "statement is ready",
        "statement is generated", "e-statement", "estatement", "monthly statement",
        "payment reminder", "payment due", "overdue", "emi due", "discontinuation of",
        "new bill from", "pay now on google pay", "are ending soon",
        "important update regarding", "update on applicable charges",
        "cashback recap", "stay vigilant", "daily insights", "weekly insights",
        "unlock", "use code", "promo code", "coupon", "get up to", "% off",
        "biggest sale", "lifetime free", "endless rewards", "invite a friend",
        "scratch card", "pre-approved", "loan offer", "upgrade your card", "kyc"
    )
    private val BODY_IGNORE_KEYWORDS = listOf(
        "one time password", "verification code", "security code", "password reset",
        "collect request", "has requested money", "requested money",
        "transaction declined", "payment declined", "transaction failed", "payment failed",
        "could not be completed", "incorrect atm-pin", "incorrect pin",
        "is unsuccessful", "was unsuccessful", "will be debited",
        "statement is ready", "statement is generated", "monthly statement",
        "bill payment is due", "bill payment was due",
        "revised charges effective", "schedule of charges",
        "daily insights", "weekly insights",
        "use code", "promo code", "scratch card", "invite a friend"
    )
    private val OTP_SUBJECT_REGEX = Regex("""\botp\b""", RegexOption.IGNORE_CASE)
    private val OTP_BODY_PHRASE_REGEX = Regex(
        """(?i)\b(?:your\s+otp\s+is|otp\s+is\s+\d|otp\s+for\b|otp\s+to\b|use\s+otp\b|enter\s+otp\b|one[\s-]+time\s+password\b)"""
    )
    private val EMAIL_BOILERPLATE_CUT = Regex(
        """(?i)(?:\bto\s+dispute\b|\bif\s+you\s+(?:have\s+not|did\s+not|didn't)\b|\bin\s+case\s+you\s+have\s+not\b|\bif\s+not\s+done\s+by\s+you\b|\bif\s+this\s+transaction\s+was\s+not\s+initiated\b|\bnot\s+you\?|\bsms\s+block\b|\bcall\s+1800|\bnever\s+share\s+your\b|\bplease\s+do\s+not\s+share\b|\beternal\s+employees\b|\blooking\s+forward\s+to\s+more\s+opportunities\b|\bwe\s+(?:are\s+happy|look\s+forward)\s+to\s+be\s+of\s+service\b|\bfor\s+any\s+clarification\b|\bthis\s+is\s+a(?:n)?\s+(?:system|computer|auto)[\s-]*generated\b|\bwarm\s+regards\b|\bregards,\s|\bsincerely\b|\bdisclaimer\s*:).*$""",
        RegexOption.DOT_MATCHES_ALL
    )
    private val ICICI_UPI_CC_MERCHANT = Regex(
        """\bUPI-\d{8,20}-([A-Za-z0-9][A-Za-z0-9 &_'/-]{1,40}?)(?=\s*(?:\.\s|\.|,|\n|\bThe\s+Available\b|\bAvailable\b|\bRef\b|$))""",
        RegexOption.IGNORE_CASE
    )
    private val AXIS_HDFC_UPI_SLASH_MERCHANT = Regex(
        """\bUPI/(?:P2A|P2M|P2P)/\d{6,20}/([A-Za-z0-9][A-Za-z0-9 &_'-]{1,40}?)(?=\s*(?:/|\.\s|\.|,|\n|\bIf\s+this\b|\bThe\s+Available\b|\bAvailable\b|\bRef\b|$))""",
        RegexOption.IGNORE_CASE
    )
    private val ZOMATO_SUBJECT_MERCHANT = Regex(
        """(?i)\byour\s+zomato\s+order\s+from\s+(.+)$"""
    )
    private val RAZORPAY_SUBJECT_MERCHANT = Regex(
        """(?i)\bpayment\s+successful\s+for\s+(.+)$"""
    )
    private val SBI_CBS_CREDIT_MERCHANT = Regex(
        """(?i)\bhas\s+credit\s+for\s+([A-Za-z0-9 ,./_-]{3,40}?)\s+of\s+(?:rs\.?|inr|₹)""",
        RegexOption.IGNORE_CASE
    )
    private val INFO_MERCHANT_REGEX = Regex(
        """(?i)\b(?:terminal\s+owner\s+name|sent\s+by|info|merchant|merchant\s+name|towards|for\s+order\s+at|paid\s+to|paid\s+at|spent\s+at)\s*[:\-|]?\s*([A-Za-z][A-Za-z0-9 &._'-]{1,40}?)(?=\s*(?:\||\.\s|\.|,|\n|\bterminal\s+id\b|\bsender\s+bank\b|\bon\b|\busing\b|\bvia\b|\bfrom\b|\bref\b|\butr\b|\bfor\s+(?:rs|inr|₹)|\bthe\s+available\b|\bavail|$))"""
    )
    private val NOISE_MERCHANT_REGEX = Regex(
        """(?i)^(?:be\s+of\s+service.*|serve\s+you.*|dispute.*|call\s+\d+.*|sms\s+block.*|block\s+\d+.*|report.*|know\s+more.*|view.*|manage.*|click.*|visit.*|ensure.*|update.*|contact.*|help.*|the|our|us|you|your|upi|imps|neft|rtgs|bank|alert|alerts|transaction\s+alert|debit\s+alert|credit\s+alert|cbssbi\s+alert|icici\s+bank|hdfc\s+bank|axis\s+bank|sbi|your\s+account|your\s+card|credit\s+card|debit\s+card|icici\s+bank\s+credit\s+card.*|state\s+bank\s+of\s+india.*)$"""
    )
    private val KNOWN_BRANDS = listOf(
        "Instamart" to "Instamart",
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
    private val KNOWN_BANK_DOMAINS = mapOf(
        "icici" to "ICICI Bank",
        "icicibank" to "ICICI Bank",
        "axis" to "Axis Bank",
        "axisbank" to "Axis Bank",
        "hdfc" to "HDFC Bank",
        "hdfcbank" to "HDFC Bank",
        "sbi" to "SBI",
        "kotak" to "Kotak Bank",
        "idfcfirstbank" to "IDFC First",
        "federalbank" to "Federal Bank",
        "canarabank" to "Canara Bank",
        "indianbank" to "Indian Bank",
        "indusind" to "IndusInd Bank",
        "yesbank" to "Yes Bank",
        "rblbank" to "RBL Bank",
        "pluxee" to "Pluxee",
        "sodexo" to "Pluxee",
        "zomato" to "Zomato",
        "instamart" to "Instamart",
        "swiggy" to "Swiggy",
        "razorpay" to "Razorpay",
        "rapido" to "Rapido",
        "irctc" to "IRCTC",
        "bookmyshow" to "BookMyShow",
        "amazon" to "Amazon"
    )

    fun buildSearchQuery(lookbackDays: Int): String {
        val safeDays = lookbackDays.coerceIn(1, 365)
        return """(debited OR credited OR "transaction alert" OR "payment of" OR "payment successful" OR "paid successfully" OR "amount paid" OR "spent on" OR "spent using" OR "spent from Pluxee" OR "Pluxee" OR from:pluxee.in OR from:sodexo.com OR "UPI" OR "NEFT" OR "BNA-DEPOSIT" OR "order confirmed" OR "thanks for your order" OR "successfully delivered" OR "booking confirmation" OR "booking is confirmed" OR "selected price" OR "receipt" OR "invoice" OR "cash withdrawal" OR "reversal of") (INR OR Rs OR "₹") newer_than:${safeDays}d -category:promotions -category:social -subject:OTP -subject:"e-statement" -subject:"monthly statement" -subject:"Payment Reminder" -subject:"New bill from" -subject:"discontinuation of""""
    }

    suspend fun fetchTransactions(
        accessToken: String,
        lookbackDays: Int = 30,
        maxMessages: Int = 100
    ): GmailScanResult = withContext(Dispatchers.IO) {
        val targetMax = maxMessages.coerceIn(1, 200)
        val query = buildSearchQuery(lookbackDays)
        val encodedQuery = URLEncoder.encode(query, StandardCharsets.UTF_8.name())

        val messageIds = mutableListOf<String>()
        var pageToken: String? = null
        while (messageIds.size < targetMax) {
            val remaining = (targetMax - messageIds.size).coerceAtMost(100)
            val tokenParam = if (!pageToken.isNullOrBlank()) {
                "&pageToken=${URLEncoder.encode(pageToken, StandardCharsets.UTF_8.name())}"
            } else {
                ""
            }
            val listUrl = "$GMAIL_BASE_URL?maxResults=$remaining&q=$encodedQuery$tokenParam"
            val listJson = JSONObject(executeGet(listUrl, accessToken))
            val messagesArray = listJson.optJSONArray("messages") ?: JSONArray()
            for (i in 0 until messagesArray.length()) {
                val id = messagesArray.optJSONObject(i)?.optString("id").orEmpty()
                if (id.isNotBlank()) messageIds.add(id)
            }
            pageToken = listJson.optString("nextPageToken").takeIf { it.isNotBlank() }
            if (pageToken == null || messagesArray.length() == 0) break
        }

        if (messageIds.isEmpty()) {
            return@withContext GmailScanResult(
                entries = emptyList(),
                scannedMessages = 0,
                warnings = listOf("No bank or receipt emails found in the last $lookbackDays days.")
            )
        }

        val parsedEntries = mutableListOf<ParsedStatementEntry>()
        var scannedCount = 0
        for (id in messageIds) {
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
        val strippedBody = stripEmailBoilerplate(cleanBody)
        if (isIgnoredEmail(cleanSubject, strippedBody)) return null

        val workingText = listOf(cleanSubject, strippedBody).filter { it.isNotEmpty() }.joinToString(" — ")
        val lower = workingText.lowercase(Locale.US)

        val isDebit = DEBIT_KEYWORDS.any { it in lower }
        val isCredit = CREDIT_KEYWORDS.any { it in lower }
        if (!isDebit && !isCredit) return null

        val amtPaise = extractAmountPaise(workingText) ?: return null

        val isCardBillPayment = ("payment of" in lower || "payment towards" in lower) &&
            "received" in lower &&
            ("credit card" in lower || "card" in lower)
        val isReversal = "reversal of" in lower || "reversal processed" in lower
        val isIrctcCancelRefund = ("irctc" in lower || "irctc" in fromHeader.lowercase(Locale.US)) && "has been cancelled successfully" in lower
        val isAtmWithdrawal = "cash withdrawal" in lower && "atm" in lower
        val isBnaDeposit = "bna-deposit" in lower
        val txType = when {
            isCardBillPayment -> TxType.TRANSFER
            isReversal || isIrctcCancelRefund -> TxType.INCOME
            isCredit && !isDebit -> TxType.INCOME
            else -> TxType.EXPENSE
        }

        val referenceId = extractReference(workingText)
        val accountHint = extractAccountHint(workingText)
        val senderLabel = extractSenderLabel(fromHeader)
        val merchant = when {
            isCardBillPayment -> {
                if (senderLabel.isNotBlank() && senderLabel != "Email") {
                    "$senderLabel Card Payment"
                } else {
                    "Credit Card Bill Payment"
                }
            }
            isReversal -> {
                if (senderLabel.isNotBlank() && senderLabel != "Email") {
                    "$senderLabel Reversal"
                } else {
                    "Card Reversal"
                }
            }
            isIrctcCancelRefund -> "IRCTC Refund"
            isAtmWithdrawal -> "ATM Cash Withdrawal"
            isBnaDeposit -> "ATM / BNA Cash Deposit"
            else -> extractMerchant(cleanSubject, strippedBody, fromHeader, senderLabel)
        }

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
        val subLower = subject.lowercase(Locale.US)
        val bodyLower = body.lowercase(Locale.US)
        val combined = "$subLower $bodyLower"
        if (OTP_SUBJECT_REGEX.containsMatchIn(subLower)) return true
        if (OTP_BODY_PHRASE_REGEX.containsMatchIn(bodyLower)) return true
        if (SUBJECT_IGNORE_KEYWORDS.any { it in subLower }) return true
        if (BODY_IGNORE_KEYWORDS.any { it in bodyLower }) return true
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

    private fun extractAmountPaise(workingText: String): Long? {
        if (workingText.contains("irctc", ignoreCase = true) && workingText.contains("total fare", ignoreCase = true)) {
            val fareRow = IRCTC_TOTAL_FARE_REGEX.find(workingText)?.groupValues?.getOrNull(1)
            val lastFareMatch = fareRow?.let { AMOUNT_REGEX.findAll(it).lastOrNull() }
            val value = lastFareMatch?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()
            if (value != null && value > 0.0) return Money.toPaise(value)
        }
        for (pattern in PREFERRED_AMOUNT_PATTERNS) {
            val match = pattern.find(workingText) ?: continue
            val value = match.groupValues[1].replace(",", "").toDoubleOrNull() ?: continue
            val paise = Money.toPaise(value)
            if (paise > 0L) return paise
        }
        val fallback = AMOUNT_REGEX.find(workingText)
            ?: SUFFIX_AMOUNT_REGEX.find(workingText)
            ?: BARE_BANK_AMOUNT_REGEX.find(workingText)
            ?: return null
        val value = fallback.groupValues[1].replace(",", "").toDoubleOrNull() ?: return null
        val paise = Money.toPaise(value)
        return paise.takeIf { it > 0L }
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
        val domainHost = raw.substringAfter("@", "").substringBefore(">").lowercase(Locale.US)
        val domainTokens = domainHost.split('.').filter { it.isNotBlank() }
        for (token in domainTokens) {
            val mapped = KNOWN_BANK_DOMAINS[token]
            if (mapped != null) return mapped
        }
        val meaningful = domainTokens.firstOrNull {
            it !in setOf("alerts", "alert", "bank", "in", "com", "co", "net", "org", "email", "mail", "info", "custcomm", "customer")
        }
        return if (!meaningful.isNullOrBlank()) {
            meaningful.replaceFirstChar { it.uppercase(Locale.US) }.take(24)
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
        val zomatoRest = ZOMATO_SUBJECT_MERCHANT.find(subject)?.groupValues?.getOrNull(1)?.trim()
        if (!zomatoRest.isNullOrBlank()) {
            return "Zomato - ${zomatoRest.take(32)}"
        }
        val razorpayMerch = RAZORPAY_SUBJECT_MERCHANT.find(subject)?.groupValues?.getOrNull(1)?.trim()
        if (!razorpayMerch.isNullOrBlank()) {
            return razorpayMerch.take(40)
        }
        for (pattern in listOf(ICICI_UPI_CC_MERCHANT, AXIS_HDFC_UPI_SLASH_MERCHANT, SBI_CBS_CREDIT_MERCHANT, INFO_MERCHANT_REGEX)) {
            val hit = pattern.find(strippedBody)?.groupValues?.getOrNull(1)
                ?.trim()
                ?.trimEnd('.', ',', ';', '-', ' ')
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
