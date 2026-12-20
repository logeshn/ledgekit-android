package com.ledgekit.app.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.ResolverStyle
import java.util.Locale

/**
 * Generic, pure-JVM statement parser supporting payment app exports and bank statements
 * across PDF text, CSV/TSV/XLSX tables, HTML, and plain text.
 *
 * Parsing order:
 * 1. Structured delimited tables (CSV / TSV / XLSX-converted)
 * 2. Multi-line payment app blocks (Google Pay, PhonePe, Paytm, Amazon Pay, CRED PDFs)
 * 3. Single-line tabular statements (BHIM UPI PDFs, Bank PDFs)
 * 4. Universal line/chunk heuristic fallback for unrecognized statement layouts
 */
object StatementImportParser {

    private val DATE_RANGE_REGEX = Regex(
        """\b\d{1,2}\s+[A-Za-z]{3,9},?\s+\d{4}\s*[-–to]+\s*\d{1,2}\s+[A-Za-z]{3,9},?\s+\d{4}\b""",
        RegexOption.IGNORE_CASE
    )
    private val DATE_RANGE_DMY_REGEX = Regex(
        """\b\d{1,2}[/-]\d{1,2}[/-]\d{2,4}\s*(?:to|-|–)\s*\d{1,2}[/-]\d{1,2}[/-]\d{2,4}\b""",
        RegexOption.IGNORE_CASE
    )

    // Matches block-start date lines (both spaced "04 Nov, 2026" / "Mar 30, 2026" and collapsed "04Nov,2026")
    private val BLOCK_DATE_START_REGEX = Regex(
        """^\s*((?:\d{1,2}\s*[A-Za-z]{3,9},?\s*\d{4})|(?:[A-Za-z]{3,9}\s+\d{1,2},?\s*\d{4})|(?:\d{1,2}[/-]\d{1,2}[/-]\d{2,4})|(?:\d{4}-\d{2}-\d{2}))(?:\s|$)"""
    )
    private val TIME_ONLY_REGEX = Regex("""^\s*(\d{1,2}:\d{2}(?::\d{2})?\s*(?:[AaPp][Mm])?)\s*$""")
    private val TIME_INLINE_REGEX = Regex("""\b(\d{1,2}:\d{2}(?::\d{2})?\s*(?:[AaPp][Mm])?)\b""")

    private val BHIM_ROW_REGEX = Regex(
        """^(\d{1,2}[/-]\d{1,2}[/-]\d{2,4})\s+(\d{1,2}:\d{2}(?::\d{2})?(?:\s*[AaPp][Mm])?)\s+(.+?)\s+([A-Za-z0-9]{8,24})\s+(?:PAY|COLLECT|UPI|IMPS|NEFT|RTGS|AUTOPAY)\s+(?:₹|Rs\.?|INR)?\s*([\d,]+(?:\.\d{1,2})?)\s+(DR|CR|DEBIT|CREDIT)\s+([A-Za-z_]+)\s*$""",
        RegexOption.IGNORE_CASE
    )

    private val GENERIC_BANK_ROW_REGEX = Regex(
        """^(\d{1,2}[/-]\d{1,2}[/-]\d{2,4}|\d{1,2}\s+[A-Za-z]{3}\s+\d{2,4}|\d{4}-\d{2}-\d{2})(?:\s+(\d{1,2}:\d{2}(?::\d{2})?(?:\s*[AaPp][Mm])?))?\s+(.+?)\s+(?:₹|Rs\.?|INR|\$|€|£)?\s*([\d,]+(?:\.\d{1,2})?)\s*(DR|CR|DEBIT|CREDIT)\b(.*)$""",
        RegexOption.IGNORE_CASE
    )

    private val CURRENCY_AMOUNT_REGEX = Regex(
        """(?:₹|Rs\.?|INR|\$|€|£)\s*([\d,]+(?:\.\d{1,2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val DEBIT_CREDIT_AMOUNT_REGEX = Regex(
        """\b(DEBIT|CREDIT|DR|CR)\s*(?:₹|Rs\.?|INR|\$|€|£)?\s*([\d,]+(?:\.\d{1,2})?)""",
        RegexOption.IGNORE_CASE
    )
    private val TRAILING_DR_CR_AMOUNT_REGEX = Regex(
        """\b([\d,]+(?:\.\d{1,2})?)\s+(Dr|Cr|DEBIT|CREDIT)\.?(?:\s|$)""",
        RegexOption.IGNORE_CASE
    )
    private val SUMMARY_META_REGEX = Regex(
        """\b(previous\s+balance|total\s+amount\s+due|minimum\s+amount\s+due|purchases\s+and\s+other\s+charges|payments\s+and\s+other\s+credits|total\s+credit\s+limit|available\s+credit\s+limit|total\s+cash\s+limit|cash\s+advances|statement\s+date|payment\s+due\s+date|statement\s+period|opening\s+balance|closing\s+balance|brought\s+forward|carried\s+forward|card\s+holder\s+name|credit\s+limit|available\s+limit)\b""",
        RegexOption.IGNORE_CASE
    )
    private val ICICI_UPI_STANDARD_REGEX = Regex(
        """UPI-(\d{10,16})-[A-Za-z0-9X_\s-]+?_UPI-\s*([\d\s]{8,20})-([^0-9\n][^|\n]*?)(?:\s+\d[\d,]*(?:\.\d{1,2})?\s+(?:Dr|Cr)\.?|\s+\d{10,16}\b|$)""",
        RegexOption.IGNORE_CASE
    )
    private val ICICI_UPI_SIMPLE_REGEX = Regex(
        """_UPI-\s*([\d\s]{8,20})-([A-Za-z][A-Za-z0-9\s&'.]{1,40})""",
        RegexOption.IGNORE_CASE
    )
    private val ICICI_UPI_PAGEBREAK_TAIL_REGEX = Regex(
        """(?:Dr|Cr)\.?\s+\d{1,5}\s+\d{9,16}\s+(\d{3,10})-([A-Za-z][A-Za-z0-9\s&'.]{1,40})$""",
        RegexOption.IGNORE_CASE
    )
    private val UTR_REGEX = Regex(
        """(?:UTR\s*No\.?|UPI\s*Ref(?:erence)?\s*(?:No\.?|ID)?|UPI\s*Transaction\s*ID|Ref(?:erence)?\s*(?:No\.?|ID))\s*[:#-]?\s*([A-Za-z0-9]{8,30})""",
        RegexOption.IGNORE_CASE
    )
    private val TXN_ID_REGEX = Regex(
        """(?:Transaction\s*ID|Txn\s*ID|Order\s*ID)\s*[:#-]?\s*([A-Za-z0-9_-]{8,48})""",
        RegexOption.IGNORE_CASE
    )
    private val UPI_ENTITY_REGEX = Regex("""([^\s@]+@[^\s(]+)(?:\(([^)]*)\)|N/A)?""")
    private val MASKED_PREFIX_REGEX = Regex("""^[xX*]{3,}""")
    private val CAMEL_SPLIT_REGEX = Regex("""([a-z])([A-Z])""")

    private val DATE_FORMATTERS: List<DateTimeFormatter> = listOf(
        "d MMM, uuuu",
        "d MMM uuuu",
        "d MMMM, uuuu",
        "d MMMM uuuu",
        "MMM d, uuuu",
        "MMM d uuuu",
        "MMMM d, uuuu",
        "dd/MM/uuuu",
        "d/M/uuuu",
        "dd-MM-uuuu",
        "d-M-uuuu",
        "dd-MMM-uuuu",
        "d-MMM-uuuu",
        "dd/MMM/uuuu",
        "uuuu-MM-dd",
        "uuuu/MM/dd",
        "dd/MM/uu",
        "dd-MM-uu",
        "d-MMM-uu",
        "MM/dd/uuuu"
    ).map { pattern ->
        DateTimeFormatterBuilder()
            .parseCaseInsensitive()
            .appendPattern(pattern)
            .toFormatter(Locale.ENGLISH)
            .withResolverStyle(ResolverStyle.SMART)
    }

    private val TIME_FORMATTERS: List<DateTimeFormatter> = listOf(
        "HH:mm:ss",
        "H:mm:ss",
        "HH:mm",
        "H:mm",
        "hh:mm:ss a",
        "h:mm:ss a",
        "hh:mm a",
        "h:mm a"
    ).map { pattern ->
        DateTimeFormatterBuilder()
            .parseCaseInsensitive()
            .appendPattern(pattern)
            .toFormatter(Locale.ENGLISH)
    }

    fun detectSourceLabel(text: String, fileName: String? = null): String {
        val sample = "${fileName.orEmpty()}\n${text.take(2000)}".lowercase(Locale.US)
        return when {
            sample.contains("google pay") || sample.contains("googlepay") || sample.contains("gpay") -> "Google Pay"
            sample.contains("phonepe") -> "PhonePe"
            sample.contains("npci bhim") || sample.contains("bhim") ||
                (sample.contains("pay/collect") && sample.contains("dr/cr")) -> "BHIM UPI"
            sample.contains("paytm") -> "Paytm"
            sample.contains("cred") -> "CRED"
            sample.contains("amazon pay") || sample.contains("amazonpay") -> "Amazon Pay"
            sample.contains("hdfc") -> "HDFC Bank"
            sample.contains("state bank") || sample.contains("sbi") -> "SBI"
            sample.contains("icici") -> "ICICI Bank"
            sample.contains("axis bank") -> "Axis Bank"
            sample.contains("kotak") -> "Kotak Bank"
            fileName?.endsWith(".csv", ignoreCase = true) == true -> "CSV Statement"
            fileName?.endsWith(".xlsx", ignoreCase = true) == true -> "Excel Statement"
            fileName?.endsWith(".pdf", ignoreCase = true) == true -> "PDF Statement"
            else -> "Payment Statement"
        }
    }

    fun parseStatementText(
        rawText: String,
        fileName: String? = null,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): StatementParseResult {
        val cleaned = rawText
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .trim()
        val sourceLabel = detectSourceLabel(cleaned, fileName)
        if (cleaned.isBlank()) {
            return StatementParseResult(sourceLabel, emptyList(), listOf("Statement file is empty."))
        }

        val pluxeeEntries = PluxeeStatementParser.parse(cleaned, sourceLabel, zoneId)
        if (pluxeeEntries.isNotEmpty()) return StatementParseResult(sourceLabel, pluxeeEntries)

        // Strategy 1: Delimited CSV/TSV table (best for CSV, TSV, XLSX exports)
        val csvEntries = parseDelimitedTable(cleaned, sourceLabel, zoneId)
        if (csvEntries.isNotEmpty()) return StatementParseResult(sourceLabel, csvEntries)

        // Strategy 1b: Multi-line bank account PDFs (SBI/HDFC/ICICI Value+Post Date)
        val bankEntries = BankAccountStatementParser.parse(cleaned, sourceLabel, zoneId)
        if (bankEntries.isNotEmpty()) return StatementParseResult(sourceLabel, bankEntries)

        // Strategy 2 & 3: Compare single-line tabular rows vs multi-line blocks (mixed PDFs like ICICI CC
        // have mostly multi-line wrapped rows plus 1-2 single-line rows like BBPS Payment received).
        val tabularEntries = parseTabularTextRows(cleaned, sourceLabel, zoneId)
        val blockEntries = parseMultiLineBlocks(cleaned, sourceLabel, zoneId)
        if (blockEntries.isNotEmpty() && blockEntries.size > tabularEntries.size) {
            return StatementParseResult(sourceLabel, blockEntries)
        }
        if (tabularEntries.isNotEmpty()) return StatementParseResult(sourceLabel, tabularEntries)
        if (blockEntries.isNotEmpty()) return StatementParseResult(sourceLabel, blockEntries)

        // Strategy 4: Universal heuristic fallback for arbitrary text/SMS/email dumps
        val fallbackEntries = parseUniversalFallback(cleaned, sourceLabel, zoneId)
        if (fallbackEntries.isNotEmpty()) {
            return StatementParseResult(
                sourceLabel = sourceLabel,
                entries = fallbackEntries,
                warnings = listOf("Parsed using generic pattern detection — please review dates and types.")
            )
        }

        return StatementParseResult(
            sourceLabel = sourceLabel,
            entries = emptyList(),
            warnings = listOf("No transactions found in this statement. Supported formats: PDF, CSV, TSV, XLSX, TXT.")
        )
    }

    // -------------------------------------------------------------------------
    // Strategy 1: Generic Delimited Table (CSV / TSV / XLSX-derived)
    // -------------------------------------------------------------------------

    private data class ColumnMap(
        val dateIdx: Int,
        val timeIdx: Int,
        val titleIdx: Int,
        val amountIdx: Int,
        val debitIdx: Int,
        val creditIdx: Int,
        val typeIdx: Int,
        val refIdx: Int,
        val secondaryRefIdx: Int,
        val accountIdx: Int,
        val statusIdx: Int
    )

    private fun parseDelimitedTable(
        text: String,
        sourceLabel: String,
        zoneId: ZoneId
    ): List<ParsedStatementEntry> {
        val lines = text.lines()
        val delimiter = detectDelimiter(lines.take(30)) ?: return emptyList()

        var headerLineIdx = -1
        var colMap: ColumnMap? = null
        val scanLimit = minOf(lines.size, 30)
        for (i in 0 until scanLimit) {
            val lineText = lines[i]
            if (SUMMARY_META_REGEX.containsMatchIn(lineText) &&
                !lineText.contains("transaction date", ignoreCase = true) &&
                !lineText.contains("narration", ignoreCase = true) &&
                !lineText.contains("description", ignoreCase = true) &&
                !lineText.contains("withdrawal", ignoreCase = true) &&
                !lineText.contains("details", ignoreCase = true)
            ) {
                continue
            }
            val cols = splitDelimitedLine(lineText, delimiter)
            if (cols.size >= 3) {
                val detected = mapHeaderColumns(cols)
                if (detected != null) {
                    headerLineIdx = i
                    colMap = detected
                    break
                }
            }
        }
        val map = colMap ?: return emptyList()
        if (headerLineIdx < 0) return emptyList()

        val entries = mutableListOf<ParsedStatementEntry>()
        for (i in (headerLineIdx + 1) until lines.size) {
            val line = lines[i].trim()
            if (line.isBlank()) continue
            val cols = splitDelimitedLine(line, delimiter)
            if (cols.size < 3) continue

            val rawDate = cols.getOrNull(map.dateIdx)?.trim().orEmpty()
            val rawTime = if (map.timeIdx >= 0) cols.getOrNull(map.timeIdx)?.trim().orEmpty() else ""
            val dateMillis = parseDateTimeMillis(rawDate, rawTime, zoneId) ?: continue

            val rawDetails = cols.getOrNull(map.titleIdx)?.trim().orEmpty()
            val rawType = if (map.typeIdx >= 0) cols.getOrNull(map.typeIdx)?.trim().orEmpty() else ""
            val rawStatus = if (map.statusIdx >= 0) cols.getOrNull(map.statusIdx)?.trim().orEmpty() else "SUCCESS"
            val rawAccount = if (map.accountIdx >= 0) cols.getOrNull(map.accountIdx)?.trim().orEmpty() else ""
            val primaryRef = if (map.refIdx >= 0) cols.getOrNull(map.refIdx)?.trim().orEmpty() else ""
            val secondaryRef = if (map.secondaryRefIdx >= 0) cols.getOrNull(map.secondaryRefIdx)?.trim().orEmpty() else ""

            val (amountPaise, inferredType) = resolveTabularAmountAndType(
                cols = cols,
                map = map,
                rawType = rawType,
                rawDetails = rawDetails
            ) ?: continue

            val finalRef = primaryRef.ifBlank { secondaryRef }.ifBlank { null }
            val finalSecRef = if (primaryRef.isNotBlank() && secondaryRef.isNotBlank() && secondaryRef != primaryRef) {
                secondaryRef
            } else {
                null
            }
            val cleanTitle = cleanCounterpartyTitle(rawDetails)
            val statusClean = rawStatus.ifBlank { "SUCCESS" }.uppercase(Locale.US)

            entries.add(
                ParsedStatementEntry(
                    id = "csv-$i-${entries.size}",
                    title = cleanTitle.ifBlank { "Payment" },
                    rawDetails = rawDetails,
                    amountPaise = amountPaise,
                    type = inferredType,
                    dateMillis = dateMillis,
                    hasTimeComponent = rawTime.isNotBlank() || TIME_INLINE_REGEX.containsMatchIn(rawDate),
                    referenceId = finalRef,
                    secondaryRefId = finalSecRef,
                    accountHint = cleanAccountHint(rawAccount),
                    toAccountHint = extractSelfTransferTarget(rawDetails),
                    status = statusClean,
                    isSuccessfulStatus = isSuccessStatus(statusClean),
                    sourceApp = sourceLabel
                )
            )
        }
        return entries
    }

    private fun detectDelimiter(sampleLines: List<String>): Char? {
        val nonBlank = sampleLines.filter { it.isNotBlank() }
        if (nonBlank.isEmpty()) return null
        val candidates = listOf(',', '\t', ';', '|')
        var bestChar: Char? = null
        var bestScore = 0
        for (delim in candidates) {
            val matchingRows = nonBlank.count { line ->
                splitDelimitedLine(line, delim).size >= 3
            }
            if (matchingRows >= 2 && matchingRows > bestScore) {
                bestScore = matchingRows
                bestChar = delim
            }
        }
        return bestChar
    }

    private fun mapHeaderColumns(rawHeaders: List<String>): ColumnMap? {
        val h = rawHeaders.map { it.trim().lowercase(Locale.US).replace(Regex("\\s+"), " ") }

        fun findCol(vararg keywords: String, exclude: List<String> = emptyList()): Int {
            for (kw in keywords) {
                val idx = h.indexOfFirst { col ->
                    col.contains(kw) && exclude.none { col.contains(it) }
                }
                if (idx >= 0) return idx
            }
            return -1
        }

        val dateIdx = findCol("transaction date", "txn date", "value date", "date")
        if (dateIdx < 0) return null

        val timeIdx = findCol("time")
        val titleIdx = findCol(
            "transaction details", "narration", "particulars", "description",
            "merchant", "payee", "counterparty", "details", "remarks", "title", "name", "receiver"
        )
        val debitIdx = findCol("withdrawal", "debit amt", "debit amount", "debit", "dr amount", "paid out", "expense")
            .takeIf { idx -> idx >= 0 && !h[idx].contains("instrument") && !h[idx].contains("credit/debit") && !h[idx].contains("dr/cr") }
            ?: -1
        val creditIdx = findCol("deposit", "credit amt", "credit amount", "credit", "cr amount", "paid in", "income")
            .takeIf { idx -> idx >= 0 && !h[idx].contains("instrument") && !h[idx].contains("credit/debit") && !h[idx].contains("dr/cr") }
            ?: -1
        val amountIdx = findCol("amount", "amt", "value", "inr", "rs")
        val typeIdx = findCol("transaction type", "dr/cr", "cr/dr", "type", "direction")
        val refIdx = findCol("upi ref", "utr", "rrn", "reference", "ref no", "payment id", "chq")
        val secondaryRefIdx = findCol("transaction id", "txn id", "order id")
        val accountIdx = findCol("instrument", "account", "bank", "wallet", "card", "source")
        val statusIdx = findCol("status", "state")

        val hasAmount = amountIdx >= 0 || debitIdx >= 0 || creditIdx >= 0
        if (!hasAmount) return null

        return ColumnMap(
            dateIdx = dateIdx,
            timeIdx = if (timeIdx != dateIdx) timeIdx else -1,
            titleIdx = if (titleIdx >= 0) titleIdx else h.indices.firstOrNull { it != dateIdx && it != amountIdx } ?: dateIdx,
            amountIdx = amountIdx,
            debitIdx = debitIdx,
            creditIdx = creditIdx,
            typeIdx = typeIdx,
            refIdx = refIdx,
            secondaryRefIdx = if (secondaryRefIdx != refIdx) secondaryRefIdx else -1,
            accountIdx = accountIdx,
            statusIdx = statusIdx
        )
    }

    private fun resolveTabularAmountAndType(
        cols: List<String>,
        map: ColumnMap,
        rawType: String,
        rawDetails: String
    ): Pair<Long, String>? {
        if (map.debitIdx >= 0 && map.creditIdx >= 0 && map.debitIdx != map.creditIdx) {
            val debitPaise = parseAmountPaise(cols.getOrNull(map.debitIdx))
            val creditPaise = parseAmountPaise(cols.getOrNull(map.creditIdx))
            if (debitPaise != null && debitPaise > 0L) {
                val type = if (isSelfTransfer(rawDetails)) TxType.TRANSFER else TxType.EXPENSE
                return debitPaise to type
            }
            if (creditPaise != null && creditPaise > 0L) {
                return creditPaise to TxType.INCOME
            }
        }
        val rawAmtStr = cols.getOrNull(map.amountIdx)?.trim().orEmpty()
        val signedNegative = rawAmtStr.startsWith("-") || (rawAmtStr.startsWith("(") && rawAmtStr.endsWith(")"))
        val amountPaise = parseAmountPaise(rawAmtStr) ?: return null
        if (amountPaise <= 0L) return null

        val inlineDrCr = TRAILING_DR_CR_AMOUNT_REGEX.find(rawAmtStr)?.groupValues?.getOrNull(2).orEmpty()
        val type = classifyDirection(
            typeHint = rawType.ifBlank { inlineDrCr },
            details = rawDetails,
            signedNegative = signedNegative
        )
        return amountPaise to type
    }

    // -------------------------------------------------------------------------
    // Strategy 2: Single-Line Tabular Rows (BHIM PDF, Bank PDFs)
    // -------------------------------------------------------------------------

    private fun parseTabularTextRows(
        text: String,
        sourceLabel: String,
        zoneId: ZoneId
    ): List<ParsedStatementEntry> {
        val entries = mutableListOf<ParsedStatementEntry>()
        val lines = text.lines()

        for ((idx, rawLine) in lines.withIndex()) {
            val line = rawLine.trim().replace(Regex("\\s+"), " ")
            if (line.length < 18) continue
            if (DATE_RANGE_REGEX.containsMatchIn(line) || DATE_RANGE_DMY_REGEX.containsMatchIn(line)) continue

            val bhimMatch = BHIM_ROW_REGEX.matchEntire(line)
            if (bhimMatch != null) {
                val dateStr = bhimMatch.groupValues[1]
                val timeStr = bhimMatch.groupValues[2]
                val middle = bhimMatch.groupValues[3]
                val refId = bhimMatch.groupValues[4]
                val amountStr = bhimMatch.groupValues[5]
                val drCr = bhimMatch.groupValues[6]
                val status = bhimMatch.groupValues[7].uppercase(Locale.US)

                val dateMillis = parseDateTimeMillis(dateStr, timeStr, zoneId) ?: continue
                val amountPaise = parseAmountPaise(amountStr) ?: continue
                if (amountPaise <= 0L) continue

                val isCredit = drCr.equals("CR", ignoreCase = true) || drCr.equals("CREDIT", ignoreCase = true)
                val (accountHint, senderRaw, receiverRaw) = parseBhimMiddle(middle)
                val counterpartyRaw = if (isCredit) {
                    senderRaw.ifBlank { receiverRaw }
                } else {
                    receiverRaw.ifBlank { senderRaw }
                }
                val title = formatUpiCounterpartyTitle(counterpartyRaw)
                val type = if (isCredit) TxType.INCOME else TxType.EXPENSE

                entries.add(
                    ParsedStatementEntry(
                        id = "bhim-$idx-${entries.size}",
                        title = title,
                        rawDetails = counterpartyRaw.ifBlank { middle },
                        amountPaise = amountPaise,
                        type = type,
                        dateMillis = dateMillis,
                        hasTimeComponent = true,
                        referenceId = refId,
                        accountHint = accountHint.ifBlank { null },
                        status = status,
                        isSuccessfulStatus = isSuccessStatus(status),
                        sourceApp = if (sourceLabel == "Payment Statement" || sourceLabel == "PDF Statement") {
                            "BHIM UPI"
                        } else {
                            sourceLabel
                        }
                    )
                )
                continue
            }

            val bankMatch = GENERIC_BANK_ROW_REGEX.matchEntire(line)
            if (bankMatch != null) {
                val dateStr = bankMatch.groupValues[1]
                val timeStr = bankMatch.groupValues[2]
                val narration = bankMatch.groupValues[3].trim()
                val amountStr = bankMatch.groupValues[4]
                val drCr = bankMatch.groupValues[5]
                val trailing = bankMatch.groupValues[6].trim()

                val dateMillis = parseDateTimeMillis(dateStr, timeStr, zoneId) ?: continue
                val amountPaise = parseAmountPaise(amountStr) ?: continue
                if (amountPaise <= 0L) continue

                val type = classifyDirection(drCr, narration, signedNegative = false)
                val ref = UTR_REGEX.find(narration)?.groupValues?.getOrNull(1)
                    ?: Regex("""\b\d{10,20}\b""").find(narration)?.value
                val status = extractStatusWord(trailing) ?: "SUCCESS"

                entries.add(
                    ParsedStatementEntry(
                        id = "tab-$idx-${entries.size}",
                        title = cleanCounterpartyTitle(narration).ifBlank { "Bank Transaction" },
                        rawDetails = narration,
                        amountPaise = amountPaise,
                        type = type,
                        dateMillis = dateMillis,
                        hasTimeComponent = timeStr.isNotBlank(),
                        referenceId = ref,
                        status = status,
                        isSuccessfulStatus = isSuccessStatus(status),
                        sourceApp = sourceLabel
                    )
                )
            }
        }
        return entries
    }

    private fun parseBhimMiddle(middle: String): Triple<String, String, String> {
        val upiMatches = UPI_ENTITY_REGEX.findAll(middle).toList()
        if (upiMatches.isEmpty()) {
            return Triple(middle, "", "")
        }
        val firstUpiStart = upiMatches.first().range.first
        val accountPart = middle.substring(0, firstUpiStart).trim()
        val sender = upiMatches.getOrNull(0)?.value?.trim().orEmpty()
        val receiver = upiMatches.getOrNull(1)?.value?.trim().orEmpty()
        return Triple(accountPart, sender, receiver)
    }

    internal fun formatUpiCounterpartyTitle(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "UPI Payment"
        val parenStart = trimmed.indexOf('(')
        val parenEnd = trimmed.lastIndexOf(')')
        val handle = if (parenStart > 0) trimmed.substring(0, parenStart) else trimmed.removeSuffix("N/A")
        val insideParens = if (parenStart >= 0 && parenEnd > parenStart) {
            trimmed.substring(parenStart + 1, parenEnd).trim()
        } else {
            ""
        }

        val cleanedParen = insideParens
            .replace(MASKED_PREFIX_REGEX, "")
            .trim('_', '-', '.', ' ')
        if (cleanedParen.length >= 3 && cleanedParen.any { it.isLetter() }) {
            return if (insideParens.startsWith("xxxx", ignoreCase = true)) {
                val psp = handle.substringAfter('@', "").takeIf { it.isNotBlank() }
                if (psp != null) "$cleanedParen ($psp)" else cleanedParen
            } else {
                cleanedParen
            }
        }

        val userPart = handle.substringBefore('@')
            .replace(MASKED_PREFIX_REGEX, "")
            .trim('.', '-', '_')
        val pspPart = handle.substringAfter('@', "")
        return when {
            userPart.length >= 3 && userPart.any { it.isLetter() } -> userPart
            pspPart.isNotBlank() -> "UPI • $pspPart"
            else -> trimmed.take(36)
        }
    }

    // -------------------------------------------------------------------------
    // Strategy 3: Multi-Line Payment App Blocks (Google Pay, PhonePe, Paytm PDFs)
    // -------------------------------------------------------------------------

    private fun parseMultiLineBlocks(
        text: String,
        sourceLabel: String,
        zoneId: ZoneId
    ): List<ParsedStatementEntry> {
        val rawLines = text.lines().map { it.trim() }
        val tableHeaderIdx = rawLines.take(40).indexOfFirst { l ->
            Regex("""^(?:transaction\s+date|txn\s+date|date)\b.*\b(?:details|narration|description|particulars)\b.*\b(?:amount|debit|withdrawal)""", RegexOption.IGNORE_CASE).containsMatchIn(l)
        }
        val bodyLines = if (tableHeaderIdx >= 0) rawLines.drop(tableHeaderIdx + 1) else rawLines
        val lines = bodyLines
            .filter { it.isNotEmpty() && !isBoilerplateLine(it) }

        val blockStartIndices = mutableListOf<Int>()
        for (i in lines.indices) {
            val line = lines[i]
            if (DATE_RANGE_REGEX.containsMatchIn(line) || DATE_RANGE_DMY_REGEX.containsMatchIn(line)) continue
            val m = BLOCK_DATE_START_REGEX.find(line) ?: continue
            val dateCandidate = normalizeCollapsedDate(m.groupValues[1])
            if (parseDateOnly(dateCandidate) != null) {
                blockStartIndices.add(i)
            }
        }
        if (blockStartIndices.isEmpty()) return emptyList()

        val entries = mutableListOf<ParsedStatementEntry>()
        for (b in blockStartIndices.indices) {
            val start = blockStartIndices[b]
            val end = if (b + 1 < blockStartIndices.size) blockStartIndices[b + 1] else lines.size
            val blockLines = lines.subList(start, minOf(end, start + 12))
            parseSingleBlock(blockLines, b, sourceLabel, zoneId)?.let { entries.add(it) }
        }
        return entries
    }

    private fun parseSingleBlock(
        blockLines: List<String>,
        blockIndex: Int,
        sourceLabel: String,
        zoneId: ZoneId
    ): ParsedStatementEntry? {
        if (blockLines.isEmpty()) return null
        val firstLine = blockLines.first()
        val dateMatch = BLOCK_DATE_START_REGEX.find(firstLine) ?: return null
        val dateStr = normalizeCollapsedDate(dateMatch.groupValues[1])

        var timeStr = ""
        val detailLines = mutableListOf<String>()
        val remainderFirst = firstLine.substring(dateMatch.range.last + 1).trim()
        if (remainderFirst.isNotEmpty()) {
            val timeInline = TIME_INLINE_REGEX.find(remainderFirst)
            if (timeInline != null && remainderFirst.length <= 14) {
                timeStr = timeInline.groupValues[1]
            } else {
                detailLines.add(remainderFirst)
            }
        }

        for (i in 1 until blockLines.size) {
            val l = blockLines[i]
            if (timeStr.isEmpty()) {
                val tm = TIME_ONLY_REGEX.matchEntire(normalizeCollapsedTime(l))
                if (tm != null) {
                    timeStr = tm.groupValues[1]
                    continue
                }
            }
            detailLines.add(l)
        }

        val dateMillis = parseDateTimeMillis(dateStr, timeStr, zoneId) ?: return null
        val blockJoined = detailLines.joinToString("\n")
        val blockSingleLine = detailLines.joinToString(" ").replace(Regex("\\s+"), " ").trim()
        if (SUMMARY_META_REGEX.containsMatchIn(blockSingleLine)) return null

        // Extract primary amount (prefer DEBIT/CREDIT paired amount on PhonePe, trailing "500 Dr./Cr.", else first currency amount)
        val amountPaise = extractPrimaryBlockAmount(detailLines) ?: return null
        if (amountPaise <= 0L) return null

        // Extract ICICI RuPay UPI CC merchant + 12-digit RRN if present
        val iciciUpi = extractIciciUpiNarration(blockSingleLine)

        // Extract references (prefer ICICI UPI RRN / UTR / UPI Transaction ID over app-internal Transaction ID)
        val normalizedBlock = normalizeCollapsedKeywords(blockJoined)
        val utr = iciciUpi?.second ?: UTR_REGEX.find(normalizedBlock)?.groupValues?.getOrNull(1)
        val txnId = TXN_ID_REGEX.find(normalizedBlock)?.groupValues?.getOrNull(1)
            ?: Regex("""\b(\d{10,16})\b""").findAll(blockSingleLine).map { it.groupValues[1] }.lastOrNull { it != utr }
        val primaryRef = utr ?: txnId
        val secondaryRef = if (utr != null && txnId != null && txnId != utr) txnId else null

        // Extract account hint (Paid by / Credited to / Paid to <Bank>)
        val accountHint = extractBlockAccountHint(detailLines)

        // Extract primary title line (prefer ICICI UPI merchant, else skip Transaction ID / UTR / Paid by / standalone amount lines)
        val trailingDrCrMatch = TRAILING_DR_CR_AMOUNT_REGEX.find(blockSingleLine)
        val rawTitleLine = iciciUpi?.first
            ?: trailingDrCrMatch?.let { blockSingleLine.substring(0, it.range.first).trim().takeIf { s -> s.isNotEmpty() } }
            ?: extractBlockTitleLine(detailLines)
        val spacedTitleLine = normalizeCollapsedKeywords(rawTitleLine)

        val typeHint = DEBIT_CREDIT_AMOUNT_REGEX.find(blockJoined)?.groupValues?.getOrNull(1)
            ?: trailingDrCrMatch?.groupValues?.getOrNull(2).orEmpty()
        val type = classifyDirection(typeHint, spacedTitleLine, signedNegative = false)
        val title = cleanCounterpartyTitle(spacedTitleLine).ifBlank { "Payment" }
        val status = extractStatusWord(blockJoined) ?: "SUCCESS"

        return ParsedStatementEntry(
            id = "blk-$blockIndex",
            title = title,
            rawDetails = spacedTitleLine.ifBlank { blockJoined.take(120) },
            amountPaise = amountPaise,
            type = type,
            dateMillis = dateMillis,
            hasTimeComponent = timeStr.isNotBlank(),
            referenceId = primaryRef,
            secondaryRefId = secondaryRef,
            accountHint = accountHint,
            toAccountHint = extractSelfTransferTarget(spacedTitleLine),
            status = status,
            isSuccessfulStatus = isSuccessStatus(status),
            sourceApp = sourceLabel
        )
    }

    private fun extractPrimaryBlockAmount(detailLines: List<String>): Long? {
        // 1. PhonePe-style "DEBIT ₹355.33" or "CREDIT ₹50" (always the authoritative total)
        for (line in detailLines) {
            val m = DEBIT_CREDIT_AMOUNT_REGEX.find(line)
            if (m != null) {
                parseAmountPaise(m.groupValues[2])?.takeIf { it > 0L }?.let { return it }
            }
        }
        // 1b. ICICI/Bank CC-style trailing "500 Dr." or "12146.59 Cr."
        for (line in detailLines) {
            val m = TRAILING_DR_CR_AMOUNT_REGEX.find(line)
            if (m != null) {
                parseAmountPaise(m.groupValues[1])?.takeIf { it > 0L }?.let { return it }
            }
        }
        // 2. Standalone currency line (GPay-style "₹5,014")
        for (line in detailLines) {
            if (line.matches(Regex("""^(?:₹|Rs\.?|INR|\$|€|£)\s*[\d,]+(?:\.\d{1,2})?$""", RegexOption.IGNORE_CASE))) {
                parseAmountPaise(line)?.takeIf { it > 0L }?.let { return it }
            }
        }
        // 3. First currency amount on a non-instrument breakdown line
        for (line in detailLines) {
            val low = line.lowercase(Locale.US)
            if (low.startsWith("paid by") || low.startsWith("paidby") ||
                low.startsWith("credited to") || low.startsWith("gift card")
            ) {
                continue
            }
            val m = CURRENCY_AMOUNT_REGEX.find(line)
            if (m != null) {
                parseAmountPaise(m.groupValues[1])?.takeIf { it > 0L }?.let { return it }
            }
        }
        // 4. Standalone plain decimal line (e.g. CRED PDF where ₹ glyph is omitted: "12598.04")
        for (line in detailLines) {
            if (line.matches(Regex("""^\d[\d,]*\.\d{2}$"""))) {
                parseAmountPaise(line)?.takeIf { it > 0L }?.let { return it }
            }
        }
        return null
    }

    private fun extractBlockTitleLine(detailLines: List<String>): String {
        for (line in detailLines) {
            val norm = normalizeCollapsedKeywords(line)
            val low = norm.lowercase(Locale.US)
            if (low.startsWith("upi transaction id") || low.startsWith("transaction id") ||
                low.startsWith("utr no") || low.startsWith("airtel prepaid reference") ||
                low.startsWith("paid by") || low.startsWith("credited to") ||
                low.startsWith("debited from") || low.startsWith("gift card") ||
                low.matches(Regex("""^(?:₹|rs\.?|inr|\$|€|£)\s*[\d,]+(?:\.\d{1,2})?$""")) ||
                low.matches(Regex("""^[xX0-9]{6,}$""")) ||
                low.matches(Regex("""^\d[\d,]*\.\d{2}$"""))
            ) {
                continue
            }
            // Strip PhonePe's inline "DEBIT ₹355.33" prefix or suffix from the title line
            val stripped = norm
                .replace(DEBIT_CREDIT_AMOUNT_REGEX, " ")
                .replace(CURRENCY_AMOUNT_REGEX, " ")
                .replace(Regex("""\b(DEBIT|CREDIT)\b""", RegexOption.IGNORE_CASE), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (stripped.isNotBlank()) return stripped
        }
        return detailLines.firstOrNull().orEmpty()
    }

    private fun extractBlockAccountHint(detailLines: List<String>): String? {
        for (i in detailLines.indices) {
            val norm = normalizeCollapsedKeywords(detailLines[i])
            val low = norm.lowercase(Locale.US)
            val prefixMatch = Regex(
                """^(?:Paid\s+by|Credited\s+to|Debited\s+from)\s*(.*)$""",
                RegexOption.IGNORE_CASE
            ).matchEntire(norm)
            if (prefixMatch != null) {
                val sameLine = prefixMatch.groupValues[1]
                    .replace(CURRENCY_AMOUNT_REGEX, "")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                if (sameLine.isNotBlank()) return cleanAccountHint(sameLine)
                val nextLine = detailLines.getOrNull(i + 1)
                    ?.replace(CURRENCY_AMOUNT_REGEX, "")
                    ?.trim()
                if (!nextLine.isNullOrBlank()) return cleanAccountHint(nextLine)
            }
            // GPay uses "Paid to State Bank of India 7648" on the line AFTER UPI Transaction ID for Received items
            if (i > 0 && low.startsWith("paid to ")) {
                val prevNorm = normalizeCollapsedKeywords(detailLines[i - 1]).lowercase(Locale.US)
                if (prevNorm.contains("transaction id") || prevNorm.contains("utr")) {
                    return cleanAccountHint(norm.substringAfter("to ").trim())
                }
            }
        }
        return null
    }

    // -------------------------------------------------------------------------
    // Strategy 4: Universal Line / Chunk Heuristic Fallback
    // -------------------------------------------------------------------------

    private fun parseUniversalFallback(
        text: String,
        sourceLabel: String,
        zoneId: ZoneId
    ): List<ParsedStatementEntry> {
        val entries = mutableListOf<ParsedStatementEntry>()
        val dateRegex = Regex("""(\d{1,2}[/-]\d{1,2}[/-]\d{2,4}|\d{1,2}\s+[A-Za-z]{3,9},?\s+\d{4}|[A-Za-z]{3,9}\s+\d{1,2},?\s+\d{4}|\d{4}-\d{2}-\d{2})""")

        for ((idx, rawLine) in text.lines().withIndex()) {
            val line = rawLine.trim()
            if (line.length < 12 || isBoilerplateLine(line)) continue
            if (DATE_RANGE_REGEX.containsMatchIn(line) || DATE_RANGE_DMY_REGEX.containsMatchIn(line)) continue

            val dm = dateRegex.find(line) ?: continue
            val am = CURRENCY_AMOUNT_REGEX.find(line) ?: continue
            val dateMillis = parseDateTimeMillis(dm.groupValues[1], "", zoneId) ?: continue
            val amountPaise = parseAmountPaise(am.groupValues[1]) ?: continue
            if (amountPaise <= 0L) continue

            val type = classifyDirection("", line, signedNegative = false)
            val titlePart = line
                .replace(dm.value, " ")
                .replace(am.value, " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            entries.add(
                ParsedStatementEntry(
                    id = "fb-$idx",
                    title = cleanCounterpartyTitle(titlePart).ifBlank { "Transaction" },
                    rawDetails = line,
                    amountPaise = amountPaise,
                    type = type,
                    dateMillis = dateMillis,
                    hasTimeComponent = false,
                    referenceId = UTR_REGEX.find(line)?.groupValues?.getOrNull(1),
                    status = "SUCCESS",
                    isSuccessfulStatus = true,
                    sourceApp = sourceLabel
                )
            )
        }
        return entries
    }

    // -------------------------------------------------------------------------
    // Shared Helpers (Date, Amount, Classification, Text Normalization)
    // -------------------------------------------------------------------------

    internal fun parseDateTimeMillis(
        dateStr: String,
        timeStr: String = "",
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        val cleanDate = normalizeCollapsedDate(dateStr.trim().trim('"'))
        if (cleanDate.isEmpty()) return null

        // Handle combined date+time strings inside dateStr
        var datePart = cleanDate
        var timePart = normalizeCollapsedTime(timeStr.trim().trim('"'))
        if (timePart.isEmpty()) {
            val inlineTime = TIME_INLINE_REGEX.find(cleanDate)
            if (inlineTime != null) {
                timePart = inlineTime.groupValues[1].trim()
                datePart = cleanDate.removeRange(inlineTime.range).trim().trimEnd(',')
            }
        }

        val localDate = parseDateOnly(datePart) ?: return null
        val localTime = if (timePart.isNotEmpty()) parseTimeOnly(timePart) ?: LocalTime.NOON else LocalTime.NOON
        return LocalDateTime.of(localDate, localTime).atZone(zoneId).toInstant().toEpochMilli()
    }

    private fun parseDateOnly(raw: String): LocalDate? {
        val cleaned = raw.trim().replace(Regex("\\s+"), " ")
        for (fmt in DATE_FORMATTERS) {
            val parsed = runCatching { LocalDate.parse(cleaned, fmt) }.getOrNull()
            if (parsed != null && parsed.year in 2000..2100) return parsed
        }
        return null
    }

    private fun parseTimeOnly(raw: String): LocalTime? {
        val cleaned = raw.trim().uppercase(Locale.US).replace(Regex("\\s+"), " ")
        for (fmt in TIME_FORMATTERS) {
            val parsed = runCatching { LocalTime.parse(cleaned, fmt) }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    internal fun parseAmountPaise(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim()
            .replace(Regex("""\b(?:Dr|Cr|DEBIT|CREDIT)\.?""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""[₹$€£,\s()]"""), "")
            .replace(Regex("""^(?:Rs\.?|INR|\+|-)""", RegexOption.IGNORE_CASE), "")
            .trimEnd('.')
            .trim()
        if (cleaned.isEmpty()) return null
        val value = cleaned.toDoubleOrNull() ?: return null
        if (!Money.isValidAmount(value) || value <= 0.0) return null
        return Money.toPaise(value)
    }

    internal fun classifyDirection(typeHint: String, details: String, signedNegative: Boolean): String {
        val th = typeHint.trim().lowercase(Locale.US)
        val dt = details.trim().lowercase(Locale.US)

        if (isSelfTransfer(dt) || th.contains("transfer")) return TxType.TRANSFER
        val thClean = th.trimEnd('.')
        if (thClean == "cr" || thClean.endsWith(" cr") || thClean.contains("credit") || thClean.contains("income") || thClean.contains("received") || thClean.contains("deposit")) {
            return TxType.INCOME
        }
        if (thClean == "dr" || thClean.endsWith(" dr") || thClean.contains("debit") || thClean.contains("expense") || thClean.contains("paid") || thClean.contains("withdrawal")) {
            return TxType.EXPENSE
        }
        if (signedNegative) return TxType.EXPENSE

        return when {
            dt.startsWith("received from") || dt.startsWith("refund from") ||
                dt.startsWith("cashback") || dt.contains("credited") ||
                dt.contains("salary") || dt.contains("reward") -> TxType.INCOME
            else -> TxType.EXPENSE
        }
    }

    private fun isSelfTransfer(details: String): Boolean {
        val low = details.lowercase(Locale.US)
        return low.contains("self transfer") || low.contains("selftransfer") || low.contains("own account transfer")
    }

    private fun extractSelfTransferTarget(details: String): String? {
        val m = Regex("""self\s*transfer\s+to\s+(.+)$""", RegexOption.IGNORE_CASE).find(details)
        return m?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    internal fun extractIciciUpiNarration(raw: String): Pair<String, String>? {
        val joined = raw.replace(Regex("[\r\n]+"), " ").replace(Regex("\\s+"), " ").trim()
        ICICI_UPI_STANDARD_REGEX.find(joined)?.let { m ->
            val rrn = m.groupValues[1].trim()
            val merchant = m.groupValues[3]
                .replace(Regex("""\b\d[\d,]*(?:\.\d{1,2})?\s*(?:Dr|Cr)\.?\b.*$""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("""\s+\d{1,4}\s+\d{10,16}\b.*$"""), "")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (merchant.length >= 2) return merchant to rrn
        }
        Regex("""UPI-(\d{10,16})-""", RegexOption.IGNORE_CASE).find(joined)?.let { head ->
            val rrn = head.groupValues[1]
            ICICI_UPI_PAGEBREAK_TAIL_REGEX.find(joined)?.let { tail ->
                if (rrn.endsWith(tail.groupValues[1])) {
                    return tail.groupValues[2].trim() to rrn
                }
            }
        }
        ICICI_UPI_SIMPLE_REGEX.find(joined)?.let { m ->
            val rrn = m.groupValues[1].replace(Regex("\\s+"), "")
            val merchant = m.groupValues[2]
                .replace(Regex("""\b\d[\d,]*(?:\.\d{1,2})?\s*(?:Dr|Cr)\.?\b.*$""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (merchant.length >= 2) return merchant to rrn
        }
        return null
    }

    internal fun cleanCounterpartyTitle(raw: String): String {
        extractIciciUpiNarration(raw)?.first?.let { return it.take(80) }
        val stripped = raw
            .replace(Regex("[\r\n]+"), " ")
            .replace(Regex("""\b\d[\d,]*(?:\.\d{1,2})?\s*(?:Dr|Cr)\.?(?:\s+\d{1,5})?(?:\s+\d{10,20})?\s*$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^(?:Paid\s+to|Payment\s+to|Received\s+from|Money\s+sent\s+to|Transfer\s+to)\s+""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^(?:UPI/|IMPS/|NEFT/|RTGS/)""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""\s+-\s*([A-Za-z]+)"""), " - $1")
            .replace(Regex("\\s+"), " ")
            .trim()
        return stripped.take(80)
    }

    private fun cleanAccountHint(raw: String): String? {
        val cleaned = raw
            .replace(Regex("""^(?:Paid\s+by|Credited\s+to|Paid\s+to|Debited\s+from)\s+""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned.takeIf { it.isNotBlank() }
    }

    private fun isSuccessStatus(status: String): Boolean {
        val up = status.trim().uppercase(Locale.US)
        if (up.isEmpty()) return true
        return !up.contains("FAIL") && !up.contains("DECLIN") &&
            !up.contains("PEND") && !up.contains("REVERS") && !up.contains("CANCEL")
    }

    private fun extractStatusWord(text: String): String? {
        val m = Regex("""\b(SUCCESS|FAILED|FAILURE|PENDING|DECLINED|REVERSED|CANCELLED)\b""", RegexOption.IGNORE_CASE)
            .find(text)
        return m?.groupValues?.getOrNull(1)?.uppercase(Locale.US)
    }

    private fun isBoilerplateLine(line: String): Boolean {
        if (SUMMARY_META_REGEX.containsMatchIn(line)) return true
        val low = line.lowercase(Locale.US)
        return low.startsWith("note:") ||
            low == "view last statement" ||
            low == "transaction details" ||
            low.startsWith("disclaimer") ||
            low.startsWith("this is a system generated") ||
            low.startsWith("this is an automatically generated") ||
            low.startsWith("powered by") ||
            low.matches(Regex("""^page\s*\d+\s*of\s*\d+$""")) ||
            low.startsWith("date & time") ||
            low.startsWith("date&time") ||
            low == "date transaction details type amount" ||
            low == "date transaction details amount" ||
            low == "transaction statement" ||
            low == "transactionstatement" ||
            low == "transaction history" ||
            low == "sent" ||
            low == "received"
    }

    private fun normalizeCollapsedDate(raw: String): String {
        return raw
            .replace(Regex("""^(\d{1,2})([A-Za-z]{3,9})"""), "$1 $2")
            .replace(Regex("""([A-Za-z]),(\d{4})"""), "$1, $2")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun normalizeCollapsedTime(raw: String): String {
        return raw
            .replace(Regex("""(\d{1,2}:\d{2}(?::\d{2})?)([AaPp][Mm])"""), "$1 $2")
            .trim()
    }

    private fun normalizeCollapsedKeywords(text: String): String {
        return text.lines().joinToString("\n") { rawLine ->
            val trimmed = rawLine.trim()
            val withKeywords = trimmed
                .replace("Receivedfrom", "Received from ")
                .replace("Paidto", "Paid to ")
                .replace("Paidby", "Paid by ")
                .replace("Creditedto", "Credited to ")
                .replace("Selftransferto", "Self transfer to ")
                .replace("UPITransactionID:", "UPI Transaction ID: ")
                .replace("TransactionID", "Transaction ID ")
                .replace("StateBankofIndia", "State Bank of India ")
                .replace("AxisBank", "Axis Bank ")
                .replace("IndianOverseasBank", "Indian Overseas Bank ")
                .replace("IndianBank", "Indian Bank ")
                .replace("GooglePayrewards", "Google Pay rewards")
            val expanded = if (!trimmed.contains(' ') && withKeywords != trimmed) {
                withKeywords
                    .replace(CAMEL_SPLIT_REGEX, "$1 $2")
                    .replace(Regex("""([A-Za-z])(\d{4})$"""), "$1 $2")
            } else {
                withKeywords
            }
            expanded.replace(Regex("\\s+"), " ").trim()
        }
    }

    internal fun splitDelimitedLine(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    result.add(current.toString().trim())
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString().trim())
        return result
    }
}
