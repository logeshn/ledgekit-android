package com.ledgekit.app.data

import java.time.ZoneId
import java.util.Locale

/**
 * Pure-JVM parser for multi-line Indian bank account email/PDF statements
 * (e.g. SBI Account Summary PDFs with Value Date + Post Date, wrapped UPI/ATM details,
 * and `-` placeholder debit/credit/balance columns).
 *
 * Handles both `PDFTextStripper(sortByPosition = true)` layout output (where lead-in tags
 * like `DEP TFR` / `ATM WDL ATM CASH` sit on the line above the two-date row and the
 * `- / Debit / Credit / Balance` columns trail on the same line) and stacked text output.
 */
object BankAccountStatementParser {

    private val TWO_DATE_LINE_REGEX = Regex(
        """^\s*(\d{1,2}[/-]\d{1,2}[/-]\d{2,4})\s+(\d{1,2}[/-]\d{1,2}[/-]\d{2,4})(?:\s+(.*))?$"""
    )
    private val LEAD_IN_LINE_REGEX = Regex(
        """(?i)^(?:DEP\s+TFR|WDL\s+TFR|ATM\s+WDL(?:\s+ATM\s+CASH)?|TO\s+TRANSFER|BY\s+TRANSFER)$"""
    )
    private val ACCOUNT_NO_REGEX = Regex(
        """(?i)Account\s*Number\s*[:\-]?\s*([0-9Xx*]{6,20})"""
    )
    private val AMOUNT_TOKEN = """([\d,]+\.\d{2})"""

    // Trailing columns: Ref(-)  Debit(-)  Credit(amt)  Balance(amt)
    private val CREDIT_DASH_TAIL_REGEX = Regex(
        """(?:^|\s)(?:-\s+|[A-Za-z0-9/]{2,24}\s+)-\s+$AMOUNT_TOKEN\s+$AMOUNT_TOKEN(?:\s*(?:CR|DR))?\s*$""",
        RegexOption.IGNORE_CASE
    )
    // Trailing columns: Ref(-)  Debit(amt)  Credit(-)  Balance(amt)
    private val DEBIT_DASH_TAIL_REGEX = Regex(
        """(?:^|\s)(?:-\s+|[A-Za-z0-9/]{2,24}\s+)$AMOUNT_TOKEN\s+-\s+$AMOUNT_TOKEN(?:\s*(?:CR|DR))?\s*$""",
        RegexOption.IGNORE_CASE
    )
    // Fallback when PDF extractor omits '-' placeholders: <amount> <balance>
    private val TWO_NUMBER_TAIL_REGEX = Regex(
        """(?:^|\s)(?:-\s+)?$AMOUNT_TOKEN\s+$AMOUNT_TOKEN(?:\s*(?:CR|DR))?\s*$""",
        RegexOption.IGNORE_CASE
    )

    private val UPI_SLASH_REGEX = Regex(
        """(?i)UPI/(DR|CR)/(\d{8,20})/([^/\n]+)/([^/\n]+)/([^/\s\n]+)"""
    )
    private val ATM_REF_REGEX = Regex("""\b(\d{8,16})\b""")
    private val BRANCH_TAIL_REGEX = Regex(
        """(?i)\b\d{10,16}\s+AT\s+\d{3,6}\b.*$""",
        RegexOption.DOT_MATCHES_ALL
    )
    private val PAGE_NOISE_REGEX = Regex(
        """(?i)^(?:\d+\s*Page\s*no\.?|Page\s*no\.?\s*\d+|Balance|Value\s*Date.*|Ref\s*No/.*|Cheque|No|₹\s*Debit|₹\s*Credit)$"""
    )
    private val SUMMARY_STOP_REGEX = Regex(
        """(?i)^(?:Statement\s+Summary|Brought\s+Forward|Please\s+do\s+not\s+share)"""
    )

    fun parse(
        cleanedText: String,
        sourceLabel: String,
        zoneId: ZoneId
    ): List<ParsedStatementEntry> {
        val lines = cleanedText.lines()
        if (lines.none { TWO_DATE_LINE_REGEX.matches(it) }) return emptyList()

        val accountHint = extractAccountHint(cleanedText)
        val bankLabel = detectBankLabel(cleanedText, sourceLabel)
        val blocks = groupIntoBlocks(lines)
        if (blocks.isEmpty()) return emptyList()

        val entries = mutableListOf<ParsedStatementEntry>()
        blocks.forEachIndexed { idx, (dateStr, bodyLines) ->
            parseBlock(
                index = idx,
                dateStr = dateStr,
                bodyLines = bodyLines,
                accountHint = accountHint,
                sourceApp = bankLabel,
                zoneId = zoneId
            )?.let { entries.add(it) }
        }
        return entries
    }

    private fun groupIntoBlocks(lines: List<String>): List<Pair<String, List<String>>> {
        val blocks = mutableListOf<Pair<String, MutableList<String>>>()
        var currentDate: String? = null
        var currentLines: MutableList<String>? = null
        var pendingLeadIn: String? = null

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty() || PAGE_NOISE_REGEX.matches(line)) continue
            if (SUMMARY_STOP_REGEX.containsMatchIn(line)) break

            val dateMatch = TWO_DATE_LINE_REGEX.matchEntire(line)
            if (dateMatch != null) {
                if (currentDate != null && currentLines != null) {
                    blocks.add(currentDate to currentLines)
                }
                currentDate = dateMatch.groupValues[2].ifBlank { dateMatch.groupValues[1] }
                val trailing = dateMatch.groupValues[3].trim()
                currentLines = mutableListOf<String>().apply {
                    pendingLeadIn?.let { add(it) }
                    if (trailing.isNotEmpty()) add(trailing)
                }
                pendingLeadIn = null
                continue
            }

            if (LEAD_IN_LINE_REGEX.matches(line)) {
                pendingLeadIn?.let { prev -> currentLines?.add(prev) }
                pendingLeadIn = line
                continue
            }

            if (currentLines != null) {
                pendingLeadIn?.let { prev ->
                    currentLines.add(prev)
                    pendingLeadIn = null
                }
                currentLines.add(line)
            } else {
                pendingLeadIn = null
            }
        }
        if (currentDate != null && currentLines != null) {
            blocks.add(currentDate to currentLines)
        }
        return blocks
    }

    private fun parseBlock(
        index: Int,
        dateStr: String,
        bodyLines: List<String>,
        accountHint: String?,
        sourceApp: String,
        zoneId: ZoneId
    ): ParsedStatementEntry? {
        val dateMillis = StatementImportParser.parseDateTimeMillis(dateStr, null, zoneId) ?: return null

        var amountPaise: Long? = null
        var txType: String? = null
        val descLines = mutableListOf<String>()

        for (line in bodyLines) {
            val crMatch = CREDIT_DASH_TAIL_REGEX.find(line)
            if (crMatch != null && amountPaise == null) {
                amountPaise = StatementImportParser.parseAmountPaise(crMatch.groupValues[1])
                txType = TxType.INCOME
                val prefix = line.substring(0, crMatch.range.first).trim()
                if (prefix.isNotEmpty()) descLines.add(prefix)
                continue
            }
            val drMatch = DEBIT_DASH_TAIL_REGEX.find(line)
            if (drMatch != null && amountPaise == null) {
                amountPaise = StatementImportParser.parseAmountPaise(drMatch.groupValues[1])
                txType = TxType.EXPENSE
                val prefix = line.substring(0, drMatch.range.first).trim()
                if (prefix.isNotEmpty()) descLines.add(prefix)
                continue
            }
            val twoNum = TWO_NUMBER_TAIL_REGEX.find(line)
            if (twoNum != null && amountPaise == null) {
                amountPaise = StatementImportParser.parseAmountPaise(twoNum.groupValues[1])
                val prefix = line.substring(0, twoNum.range.first).trim()
                if (prefix.isNotEmpty()) descLines.add(prefix)
                continue
            }
            descLines.add(line)
        }

        val finalAmount = amountPaise?.takeIf { it > 0L } ?: return null
        val joinedRaw = descLines.joinToString(" ").replace(Regex("""\s{2,}"""), " ").trim()
        val unwrappedUpi = unwrapWrappedUpiLines(descLines)
        val lower = joinedRaw.lowercase(Locale.US)

        val finalType = txType ?: when {
            "dep tfr" in lower || "upi/cr/" in unwrappedUpi.lowercase(Locale.US) || "credit" in lower -> TxType.INCOME
            else -> TxType.EXPENSE
        }

        val (title, refId, upiDetails) = extractTitleAndRef(unwrappedUpi, descLines)
        val rawDetails = buildList {
            if (!upiDetails.isNullOrBlank()) add("UPI: $upiDetails")
            if (!refId.isNullOrBlank()) add("Ref: $refId")
            if (joinedRaw.isNotBlank()) add(joinedRaw.take(160))
        }.joinToString(" • ")

        return ParsedStatementEntry(
            id = "bank_${index}_${refId ?: dateMillis}_${finalAmount}",
            title = title,
            rawDetails = rawDetails,
            amountPaise = finalAmount,
            type = finalType,
            dateMillis = dateMillis,
            hasTimeComponent = false,
            referenceId = refId,
            accountHint = accountHint,
            sourceApp = sourceApp
        )
    }

    /**
     * SBI PDFs frequently wrap long UPI strings mid-word right before or after a slash,
     * e.g. `UPI/DR/221538640142/LAKSHMA` + `N/UTIB/pinelabs.1/NO R`.
     */
    private fun unwrapWrappedUpiLines(lines: List<String>): String {
        val sb = StringBuilder()
        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (sb.isEmpty()) {
                sb.append(line)
                continue
            }
            val prev = sb.toString()
            val insideUpi = prev.contains("UPI/", ignoreCase = true) &&
                !line.startsWith("00") &&
                !line.startsWith("AT ", ignoreCase = true) &&
                !line.startsWith("GANDHI", ignoreCase = true)
            if (insideUpi && (line.contains("/") || prev.endsWith("/"))) {
                val lastChar = prev.last()
                val firstChar = line.first()
                val needsSpace = lastChar.isLowerCase() && firstChar.isUpperCase()
                if (needsSpace) sb.append(' ')
                sb.append(line)
            } else {
                sb.append(' ').append(line)
            }
        }
        return sb.toString()
    }

    private fun extractTitleAndRef(
        unwrapped: String,
        descLines: List<String>
    ): Triple<String, String?, String?> {
        val upiMatch = UPI_SLASH_REGEX.find(unwrapped)
        if (upiMatch != null) {
            val ref = upiMatch.groupValues[2].trim()
            val rawName = upiMatch.groupValues[3].trim()
            val bankCode = upiMatch.groupValues[4].trim().lowercase(Locale.US)
            val vpaPart = upiMatch.groupValues[5].trim()
            val fullVpa = when {
                vpaPart.contains("@") -> vpaPart
                bankCode.length in 3..6 && vpaPart.isNotBlank() -> "$vpaPart@$bankCode"
                else -> vpaPart
            }
            val cleanTitle = cleanMerchantName(rawName).ifBlank { "UPI Payment" }
            return Triple(cleanTitle, ref, fullVpa)
        }

        val joined = descLines.joinToString(" ").replace(Regex("""\s{2,}"""), " ").trim()
        if (joined.startsWith("ATM WDL", ignoreCase = true) || joined.contains("ATM CASH", ignoreCase = true)) {
            val ref = ATM_REF_REGEX.find(joined)?.groupValues?.get(1)
            val location = joined
                .replace(Regex("""(?i)\bATM\s+WDL\b"""), "")
                .replace(Regex("""(?i)\bATM\s+CASH\b"""), "")
                .replace(Regex("""\b\d{6,16}\b"""), "")
                .replace("\uFFFD", " ")
                .replace(Regex("""\s{2,}"""), " ")
                .trim()
            val title = if (location.isNotBlank()) "ATM Cash - ${cleanMerchantName(location)}" else "ATM Cash Withdrawal"
            return Triple(title, ref, null)
        }

        val cleaned = BRANCH_TAIL_REGEX.replace(joined, "")
            .replace(Regex("""(?i)^(?:WDL|DEP)\s+TFR\s*"""), "")
            .trim()
        val ref = ATM_REF_REGEX.find(cleaned)?.groupValues?.get(1)
        val title = cleanMerchantName(cleaned.take(48)).ifBlank { "Bank Transfer" }
        return Triple(title, ref, null)
    }

    private fun cleanMerchantName(raw: String): String {
        val trimmed = raw.replace(Regex("""\s{2,}"""), " ").trim()
        if (trimmed.isEmpty()) return ""
        return if (trimmed == trimmed.uppercase(Locale.US) && trimmed.length > 3) {
            trimmed.split(" ").joinToString(" ") { word ->
                if (word.length <= 2) {
                    word
                } else {
                    word.lowercase(Locale.US).replaceFirstChar { it.uppercase(Locale.US) }
                }
            }
        } else {
            trimmed
        }
    }

    private fun extractAccountHint(text: String): String? {
        val inline = ACCOUNT_NO_REGEX.find(text)?.groupValues?.getOrNull(1)?.trim()
        val accNo = inline ?: extractStackedAccountNumber(text) ?: return null
        val last4 = accNo.takeLast(4)
        val bank = detectBankLabel(text, "Bank")
        return "$bank XXXXXX$last4"
    }

    private fun extractStackedAccountNumber(text: String): String? {
        val headerLines = text.lines().take(60).map { it.trim() }
        val accIdx = headerLines.indexOfFirst { it.equals(":Account Number", ignoreCase = true) }
        if (accIdx < 0) return null
        val numericCandidates = headerLines.drop(accIdx + 1).take(12).filter { it.matches(Regex("""^\d{9,18}$""")) }
        return numericCandidates.getOrNull(1) ?: numericCandidates.firstOrNull()
    }

    private fun detectBankLabel(text: String, fallback: String): String {
        val lower = text.take(2500).lowercase(Locale.US)
        return when {
            "state bank of india" in lower || "sbin" in lower -> "State Bank of India"
            "hdfc bank" in lower -> "HDFC Bank"
            "icici bank" in lower -> "ICICI Bank"
            "axis bank" in lower -> "Axis Bank"
            "indian bank" in lower -> "Indian Bank"
            "kotak" in lower -> "Kotak Bank"
            else -> fallback
        }
    }
}
