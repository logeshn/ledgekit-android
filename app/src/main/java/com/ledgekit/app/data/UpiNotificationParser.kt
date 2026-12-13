package com.ledgekit.app.data

import kotlin.math.roundToLong

data class ParsedUpiAlert(
    val amountPaise: Long,
    val type: String,
    val merchant: String,
    val referenceId: String?,
    val sourceApp: String,
    val rawText: String
)

/**
 * 100% offline parser for Indian UPI & bank SMS/notification alerts
 * (Google Pay, PhonePe, Paytm, BHIM, CRED, HDFC, ICICI, SBI, Axis, Kotak, IDFC).
 */
object UpiNotificationParser {

    private val AMOUNT_REGEX = Regex(
        """(?:₹|rs\.?|inr)\s*([0-9][0-9,]*(?:\.\d{1,2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val DEBIT_REGEX = Regex(
        """\b(?:paid|debited|sent|spent|transferred|withdrawn|purchase|deducted)\b""",
        RegexOption.IGNORE_CASE
    )
    private val CREDIT_REGEX = Regex(
        """\b(?:received|credited|refunded|deposited|cashback|got)\b""",
        RegexOption.IGNORE_CASE
    )
    private val IGNORE_REGEX = Regex(
        """\b(?:otp|one time password|request(?:ed)?|collect request|mandate|offer|win up to|flat \d+% off|pre-approved|loan up to|limit)\b""",
        RegexOption.IGNORE_CASE
    )
    private val MERCHANT_TO_REGEX = Regex(
        """\b(?:to|at|towards)\s+(?!your\b|a/c\b|acct\b|account\b)([A-Za-z0-9&._' -]{2,42}?)(?=\s+(?:via|on|using|from|for|upi|ref|utr|avl|bal|a/c|acct|account)\b|[.,;\n]|$)""",
        RegexOption.IGNORE_CASE
    )
    private val MERCHANT_FROM_REGEX = Regex(
        """\b(?:from|by)\s+(?!your\b|a/c\b|acct\b|account\b)([A-Za-z0-9&._' -]{2,42}?)(?=\s+(?:via|on|using|to|for|upi|ref|utr|avl|bal|a/c|acct|account)\b|[.,;\n]|$)""",
        RegexOption.IGNORE_CASE
    )
    private val REF_REGEX = Regex(
        """\b(?:utr|ref(?:\s*no\.?)?|upi\s*ref(?:\s*no\.?)?)[:\s#-]*([A-Za-z0-9]{8,22})\b""",
        RegexOption.IGNORE_CASE
    )

    fun parse(title: String, body: String, sourceApp: String = "UPI"): ParsedUpiAlert? {
        val combined = "$title $body".replace(Regex("\\s+"), " ").trim()
        if (combined.isBlank() || IGNORE_REGEX.containsMatchIn(combined)) return null

        val amtMatch = AMOUNT_REGEX.find(combined) ?: return null
        val cleanNum = amtMatch.groupValues[1].replace(",", "")
        val rupees = cleanNum.toDoubleOrNull() ?: return null
        if (rupees <= 0.0 || rupees > 10_000_000.0) return null
        val paise = (rupees * 100.0).roundToLong()

        val isDebit = DEBIT_REGEX.containsMatchIn(combined)
        val isCredit = CREDIT_REGEX.containsMatchIn(combined)
        val type = when {
            isDebit && !isCredit -> TxType.EXPENSE
            isCredit && !isDebit -> TxType.INCOME
            isDebit -> TxType.EXPENSE
            else -> return null
        }

        val primaryMerchantRegex = if (type == TxType.INCOME) MERCHANT_FROM_REGEX else MERCHANT_TO_REGEX
        val fallbackMerchantRegex = if (type == TxType.INCOME) MERCHANT_TO_REGEX else MERCHANT_FROM_REGEX
        val merchantRaw = (primaryMerchantRegex.find(combined) ?: fallbackMerchantRegex.find(combined))
            ?.groupValues?.getOrNull(1)?.trim()
            ?.trimEnd('-', '.', ',')
            ?.takeIf { it.length >= 2 }
            ?: title.trim().take(36).ifBlank { sourceApp }

        val ref = REF_REGEX.find(combined)?.groupValues?.getOrNull(1)?.trim()

        return ParsedUpiAlert(
            amountPaise = paise,
            type = type,
            merchant = merchantRaw,
            referenceId = ref,
            sourceApp = sourceApp,
            rawText = combined
        )
    }
}
