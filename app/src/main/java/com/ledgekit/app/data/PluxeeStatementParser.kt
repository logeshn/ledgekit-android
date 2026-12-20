package com.ledgekit.app.data

import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatterBuilder
import java.time.format.ResolverStyle
import java.util.Locale

/**
 * Pure-JVM parser for Pluxee (formerly Sodexo / Zeta) India emailed transaction history reports
 * (CSV, TSV, Excel-extracted tables, or PDF/text statements sent via Pluxee App / Consumer Portal).
 *
 * Recognizes Pluxee/Sodexo header markers and parses Debit (Spend) and Credit (Reload/Refund)
 * rows with Benefit/Wallet metadata (e.g. Meal Card, Fuel Card, Gift Card) while skipping
 * failed/declined entries.
 */
object PluxeeStatementParser {

    private val PLUXEE_MARKER_REGEX = Regex(
        """(?i)\b(?:pluxee|sodexo|zeta\s+(?:meal|card|wallet)|meal\s+card\s+wallet|pluxee\s+meal)\b"""
    )
    private val DATE_TOKEN_REGEX = Regex(
        """(\d{1,2}[-/\s](?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*[-/\s]\d{2,4}|\d{1,2}[-/]\d{1,2}[-/]\d{2,4}|\d{4}-\d{2}-\d{2})""",
        RegexOption.IGNORE_CASE
    )
    private val AMOUNT_TOKEN_REGEX = Regex("""(?:₹|rs\.?|inr)?\s*([0-9,]+(?:\.[0-9]{1,2})?)""", RegexOption.IGNORE_CASE)
    private val FAILED_STATUS_REGEX = Regex("""(?i)\b(?:failed|declined|rejected|cancelled|canceled|pending)\b""")
    private val CREDIT_MARKER_REGEX = Regex("""(?i)\b(?:credit|credited|cr|received|refund|reversal|reload|top[\s-]?up|added)\b""")
    private val DEBIT_MARKER_REGEX = Regex("""(?i)\b(?:debit|debited|dr|spend|spent|purchase|paid|payment)\b""")

    fun isPluxeeStatement(cleanedText: String, sourceLabel: String): Boolean {
        val sample = cleanedText.take(2_400)
        return PLUXEE_MARKER_REGEX.containsMatchIn(sourceLabel) ||
            PLUXEE_MARKER_REGEX.containsMatchIn(sample)
    }

    fun parse(
        cleanedText: String,
        sourceLabel: String,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<ParsedStatementEntry> {
        if (!isPluxeeStatement(cleanedText, sourceLabel)) return emptyList()

        val delimited = parseDelimitedPluxeeRows(cleanedText, zoneId)
        if (delimited.isNotEmpty()) return delimited

        return parseTextPluxeeRows(cleanedText, zoneId)
    }

    private fun parseDelimitedPluxeeRows(
        cleanedText: String,
        zoneId: ZoneId
    ): List<ParsedStatementEntry> {
        val lines = cleanedText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val headerIdx = lines.indexOfFirst { line ->
            val lower = line.lowercase(Locale.US)
            (line.contains(',') || line.contains('\t')) &&
                lower.contains("date") &&
                (lower.contains("amount") || lower.contains("debit") || lower.contains("spend")) &&
                (lower.contains("merchant") || lower.contains("description") || lower.contains("particular") || lower.contains("details"))
        }
        if (headerIdx < 0) return emptyList()

        val delimiter = if (lines[headerIdx].count { it == '\t' } >= lines[headerIdx].count { it == ',' }) '\t' else ','
        val headers = splitCsvRow(lines[headerIdx], delimiter).map { it.lowercase(Locale.US).trim() }

        val dateCol = headers.indexOfFirst { it.contains("date") }
        val merchantCol = headers.indexOfFirst {
            it.contains("merchant") || it.contains("description") || it.contains("particular") || it.contains("details")
        }
        val amountCol = headers.indexOfFirst { it.contains("amount") || it == "value" }
        val debitCol = headers.indexOfFirst { it.contains("debit") || it.contains("spend") }
        val creditCol = headers.indexOfFirst { it.contains("credit") || it.contains("received") }
        val typeCol = headers.indexOfFirst { it.contains("type") || it.contains("dr/cr") }
        val benefitCol = headers.indexOfFirst { it.contains("benefit") || it.contains("wallet") || it.contains("card") }
        val statusCol = headers.indexOfFirst { it.contains("status") }
        val refCol = headers.indexOfFirst { it.contains("ref") || it.contains("txn") || it.contains("transaction id") || it == "id" }

        if (dateCol < 0 || merchantCol < 0) return emptyList()

        val entries = mutableListOf<ParsedStatementEntry>()
        val seenKeys = LinkedHashSet<String>()

        for (idx in (headerIdx + 1) until lines.size) {
            val cols = splitCsvRow(lines[idx], delimiter)
            if (cols.size <= maxOf(dateCol, merchantCol)) continue

            val status = statusCol.takeIf { it in cols.indices }?.let { cols[it].trim() }.orEmpty()
            if (status.isNotBlank() && FAILED_STATUS_REGEX.containsMatchIn(status)) continue

            val dateRaw = cols[dateCol].trim()
            val dateMillis = parseDateMillis(dateRaw, zoneId) ?: continue

            val merchantRaw = cols[merchantCol].trim().ifBlank { "Pluxee Transaction" }
            val benefit = benefitCol.takeIf { it in cols.indices }?.let { cols[it].trim() }.orEmpty()
            val refId = refCol.takeIf { it in cols.indices }?.let { cols[it].trim() }?.takeIf { it.isNotBlank() }
            val typeRaw = typeCol.takeIf { it in cols.indices }?.let { cols[it].trim() }.orEmpty()

            val (amountPaise, txType) = resolveAmountAndType(
                cols = cols,
                amountCol = amountCol,
                debitCol = debitCol,
                creditCol = creditCol,
                typeRaw = typeRaw,
                merchantRaw = merchantRaw
            ) ?: continue

            val dedupKey = refId ?: "${dateMillis}_${amountPaise}_${merchantRaw.lowercase(Locale.US)}"
            if (!seenKeys.add(dedupKey)) continue

            val accountHint = if (benefit.isNotBlank()) "Pluxee • $benefit" else "Pluxee Meal Card"
            val rawDetails = buildList {
                if (benefit.isNotBlank()) add(benefit)
                if (!refId.isNullOrBlank()) add("Ref: $refId")
                if (status.isNotBlank()) add(status)
            }.joinToString(" • ").ifBlank { "Pluxee statement export" }

            entries.add(
                ParsedStatementEntry(
                    id = "pluxee_${idx}_${refId ?: dateMillis}_$amountPaise",
                    title = merchantRaw,
                    rawDetails = rawDetails,
                    amountPaise = amountPaise,
                    type = txType,
                    dateMillis = dateMillis,
                    hasTimeComponent = dateRaw.contains(':'),
                    referenceId = refId,
                    accountHint = accountHint,
                    sourceApp = "Pluxee"
                )
            )
        }
        return entries
    }

    private fun parseTextPluxeeRows(
        cleanedText: String,
        zoneId: ZoneId
    ): List<ParsedStatementEntry> {
        val entries = mutableListOf<ParsedStatementEntry>()
        val seenKeys = LinkedHashSet<String>()
        val lines = cleanedText.lines().map { it.trim() }.filter { it.length >= 10 }

        lines.forEachIndexed { idx, line ->
            if (FAILED_STATUS_REGEX.containsMatchIn(line)) return@forEachIndexed
            val dateMatch = DATE_TOKEN_REGEX.find(line) ?: return@forEachIndexed
            val dateMillis = parseDateMillis(dateMatch.groupValues[1], zoneId)
                ?: return@forEachIndexed

            val remainder = line.removeRange(dateMatch.range).trim()
            val amountMatches = AMOUNT_TOKEN_REGEX.findAll(remainder)
                .mapNotNull { m -> parsePaise(m.groupValues[1])?.let { m to it } }
                .filter { (_, paise) -> paise > 0L }
                .toList()
            if (amountMatches.isEmpty()) return@forEachIndexed

            val (amtMatch, amountPaise) = amountMatches.last()
            val isCredit = CREDIT_MARKER_REGEX.containsMatchIn(remainder) &&
                !DEBIT_MARKER_REGEX.containsMatchIn(remainder)
            val txType = if (isCredit) TxType.INCOME else TxType.EXPENSE

            val merchant = remainder.substring(0, amtMatch.range.first)
                .replace(Regex("""(?i)\b(?:debit|credit|dr|cr|success|completed|meal\s*card|fuel\s*card|gift\s*card)\b"""), "")
                .replace(Regex("""[\s|:\-]{2,}"""), " ")
                .trim(' ', '-', '|', ':')
                .ifBlank { "Pluxee Transaction" }

            val benefit = when {
                remainder.contains("fuel", ignoreCase = true) -> "Fuel Card"
                remainder.contains("gift", ignoreCase = true) -> "Gift Card"
                else -> "Meal Card"
            }

            val dedupKey = "${dateMillis}_${amountPaise}_${merchant.lowercase(Locale.US)}"
            if (!seenKeys.add(dedupKey)) return@forEachIndexed

            entries.add(
                ParsedStatementEntry(
                    id = "pluxee_txt_${idx}_${dateMillis}_$amountPaise",
                    title = merchant,
                    rawDetails = "Pluxee $benefit • ${line.take(120)}",
                    amountPaise = amountPaise,
                    type = txType,
                    dateMillis = dateMillis,
                    hasTimeComponent = false,
                    referenceId = null,
                    accountHint = "Pluxee • $benefit",
                    sourceApp = "Pluxee"
                )
            )
        }
        return entries
    }

    private fun resolveAmountAndType(
        cols: List<String>,
        amountCol: Int,
        debitCol: Int,
        creditCol: Int,
        typeRaw: String,
        merchantRaw: String
    ): Pair<Long, String>? {
        val debitPaise = debitCol.takeIf { it in cols.indices }?.let { parsePaise(cols[it]) }
        val creditPaise = creditCol.takeIf { it in cols.indices }?.let { parsePaise(cols[it]) }
        if (debitPaise != null && debitPaise > 0L) return debitPaise to TxType.EXPENSE
        if (creditPaise != null && creditPaise > 0L) return creditPaise to TxType.INCOME

        val amtRaw = amountCol.takeIf { it in cols.indices }?.let { cols[it].trim() }.orEmpty()
        val paise = parsePaise(amtRaw) ?: return null
        if (paise <= 0L) return null

        val combinedType = "$typeRaw $amtRaw $merchantRaw"
        val isCredit = CREDIT_MARKER_REGEX.containsMatchIn(combinedType) &&
            !DEBIT_MARKER_REGEX.containsMatchIn(typeRaw)
        return paise to if (isCredit) TxType.INCOME else TxType.EXPENSE
    }

    private fun parsePaise(raw: String): Long? {
        val cleaned = raw.replace("₹", "")
            .replace("INR", "", ignoreCase = true)
            .replace("Rs.", "", ignoreCase = true)
            .replace("Rs", "", ignoreCase = true)
            .replace(",", "")
            .replace("+", "")
            .replace("-", "")
            .trim()
        val value = cleaned.toDoubleOrNull() ?: return null
        if (value <= 0.0) return null
        return kotlin.math.round(value * 100.0).toLong()
    }

    private fun splitCsvRow(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == delimiter && !inQuotes -> {
                    result.add(cur.toString().trim())
                    cur.clear()
                }
                else -> cur.append(ch)
            }
        }
        result.add(cur.toString().trim())
        return result
    }

    private val DATE_FORMATTERS = listOf(
        "dd-MMM-yyyy", "d-MMM-yyyy", "dd MMM yyyy", "d MMM yyyy",
        "dd-MMM-yy", "d-MMM-yy", "dd/MM/yyyy", "d/M/yyyy",
        "dd-MM-yyyy", "d-M-yyyy", "dd/MM/yy", "dd-MM-yy", "yyyy-MM-dd"
    ).map { pattern ->
        DateTimeFormatterBuilder()
            .parseCaseInsensitive()
            .appendPattern(pattern)
            .toFormatter(Locale.US)
            .withResolverStyle(ResolverStyle.SMART)
    }

    private fun parseDateMillis(raw: String, zoneId: ZoneId): Long? {
        val token = DATE_TOKEN_REGEX.find(raw.trim())?.groupValues?.get(1)?.trim() ?: raw.trim()
        if (token.isEmpty()) return null
        for (fmt in DATE_FORMATTERS) {
            val parsed = runCatching { LocalDate.parse(token, fmt) }.getOrNull()
            if (parsed != null) {
                return parsed.atStartOfDay(zoneId).toInstant().toEpochMilli()
            }
        }
        return null
    }
}
