package com.ledgekit.app.data

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class OcrLineBox(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val centerX: Int get() = (left + right) / 2
    val centerY: Int get() = (top + bottom) / 2
    val height: Int get() = (bottom - top).coerceAtLeast(1)
}

data class ScreenshotParseResult(
    val entries: List<ParsedStatementEntry>,
    val warnings: List<String> = emptyList(),
    val detectedAccountHint: String? = null
)

/**
 * On-device ML Kit OCR + layout-aware bounding-box parser for mobile payment & banking
 * transaction list screenshots (Google Pay / Google Wallet, PhonePe, Paytm, bank apps).
 */
object ScreenshotTransactionParser {

    private const val OCR_TIMEOUT_SECONDS = 20L
    private const val MAX_IMAGES_PER_BATCH = 12
    private const val RIGHT_COLUMN_RATIO = 0.52f
    private const val LEFT_COLUMN_RATIO = 0.68f
    private const val TOP_STATUS_BAR_RATIO = 0.045f
    private const val BOTTOM_NAV_BAR_RATIO = 0.96f

    private val AMOUNT_REGEX = Regex("""^([+\-])?\s*(?:₹|Rs\.?|INR)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)$""", RegexOption.IGNORE_CASE)
    private val CARD_HINT_REGEX = Regex("""\b(Visa|Mastercard|RuPay|Amex|Card|Account|A/c)\b[^\d]{0,12}(\d{4})\b""", RegexOption.IGNORE_CASE)

    private val FULL_DATE_TIME_PATTERNS = listOf(
        DateTimeFormatter.ofPattern("dd/MM/yy HH:mm:ss", Locale.US),
        DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss", Locale.US),
        DateTimeFormatter.ofPattern("dd/MM/yy HH:mm", Locale.US),
        DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm", Locale.US),
        DateTimeFormatter.ofPattern("dd-MM-yy HH:mm:ss", Locale.US),
        DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss", Locale.US),
        DateTimeFormatter.ofPattern("dd-MM-yy HH:mm", Locale.US),
        DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm", Locale.US),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d MMM yyyy, h:mm a").toFormatter(Locale.US),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d MMM yyyy h:mm a").toFormatter(Locale.US),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("dd MMM yy, HH:mm").toFormatter(Locale.US)
    )

    private val DATE_ONLY_PATTERNS = listOf(
        DateTimeFormatter.ofPattern("dd/MM/yy", Locale.US),
        DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.US),
        DateTimeFormatter.ofPattern("dd-MM-yy", Locale.US),
        DateTimeFormatter.ofPattern("dd-MM-yyyy", Locale.US),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d MMM yyyy").toFormatter(Locale.US),
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d MMMM yyyy").toFormatter(Locale.US)
    )

    private val NOISE_LINES = setOf(
        "recent transactions",
        "transactions",
        "transaction history",
        "digital card number",
        "pay",
        "all",
        "filters",
        "search",
        "5g",
        "4g",
        "lte",
        "volte",
        "kb/s"
    )

    fun extractFromUris(
        context: Context,
        uris: List<Uri>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ScreenshotParseResult {
        if (uris.isEmpty()) {
            return ScreenshotParseResult(emptyList(), listOf("No screenshots selected."))
        }
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val allEntries = mutableListOf<ParsedStatementEntry>()
        val seenFingerprints = HashSet<String>()
        val warnings = mutableListOf<String>()
        var sharedAccountHint: String? = null

        try {
            uris.take(MAX_IMAGES_PER_BATCH).forEachIndexed { idx, uri ->
                val dims = readImageDimensions(context, uri)
                val ocrResult = runCatching {
                    val image = InputImage.fromFilePath(context, uri)
                    Tasks.await(recognizer.process(image), OCR_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                }.getOrElse { err ->
                    warnings.add("Image ${idx + 1}: OCR failed (${err.message ?: "unreadable"})")
                    return@forEachIndexed
                }

                val boxes = mutableListOf<OcrLineBox>()
                for (block in ocrResult.textBlocks) {
                    for (line in block.lines) {
                        val box = line.boundingBox ?: continue
                        val clean = line.text.trim()
                        if (clean.isNotEmpty()) {
                            boxes.add(OcrLineBox(clean, box.left, box.top, box.right, box.bottom))
                        }
                    }
                }

                val imgW = dims.first.coerceAtLeast(boxes.maxOfOrNull { it.right } ?: 1080)
                val imgH = dims.second.coerceAtLeast(boxes.maxOfOrNull { it.bottom } ?: 2400)
                val parsed = parseOcrLines(
                    lines = boxes,
                    imageWidth = imgW,
                    imageHeight = imgH,
                    fallbackAccountHint = sharedAccountHint,
                    zoneId = zoneId
                )
                if (sharedAccountHint == null && parsed.detectedAccountHint != null) {
                    sharedAccountHint = parsed.detectedAccountHint
                }
                for (entry in parsed.entries) {
                    val fp = ExtractDiscardedStore.fingerprintFor(entry)
                    if (seenFingerprints.add(fp)) {
                        allEntries.add(entry)
                    }
                }
            }
        } finally {
            runCatching { recognizer.close() }
        }

        // Backfill detected account hint if an earlier screenshot lacked the header
        val finalEntries = if (sharedAccountHint != null) {
            allEntries.map { e -> if (e.accountHint.isNullOrBlank()) e.copy(accountHint = sharedAccountHint) else e }
        } else {
            allEntries
        }

        if (finalEntries.isEmpty() && warnings.isEmpty()) {
            warnings.add("No transactions recognized in the selected screenshot(s). Make sure merchant names, dates, and ₹ amounts are clearly visible.")
        }

        return ScreenshotParseResult(
            entries = finalEntries.sortedByDescending { it.dateMillis },
            warnings = warnings,
            detectedAccountHint = sharedAccountHint
        )
    }

    internal fun parseOcrLines(
        lines: List<OcrLineBox>,
        imageWidth: Int,
        imageHeight: Int,
        fallbackAccountHint: String? = null,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ScreenshotParseResult {
        if (lines.isEmpty()) return ScreenshotParseResult(emptyList(), detectedAccountHint = fallbackAccountHint)

        val accountHint = detectAccountHint(lines) ?: fallbackAccountHint
        val topCutoff = (imageHeight * TOP_STATUS_BAR_RATIO).toInt()
        val bottomCutoff = (imageHeight * BOTTOM_NAV_BAR_RATIO).toInt()

        val contentLines = lines
            .filter { it.bottom > topCutoff && it.top < bottomCutoff && !isChromeNoise(it.text) }
            .sortedWith(compareBy<OcrLineBox> { it.top }.thenBy { it.left })

        val amountLines = mutableListOf<Pair<OcrLineBox, ParsedAmount>>()
        val dateLines = mutableListOf<Pair<OcrLineBox, ParsedDate>>()
        val merchantLines = mutableListOf<OcrLineBox>()

        for (line in contentLines) {
            val parsedAmt = parseAmount(line.text)
            if (parsedAmt != null && line.centerX >= (imageWidth * RIGHT_COLUMN_RATIO).toInt()) {
                amountLines.add(line to parsedAmt)
                continue
            }
            val parsedDate = parseDate(line.text, zoneId)
            if (parsedDate != null) {
                dateLines.add(line to parsedDate)
                continue
            }
            if (line.left <= (imageWidth * LEFT_COLUMN_RATIO).toInt() && !isCardHeaderLine(line.text)) {
                merchantLines.add(line)
            }
        }

        if (amountLines.isEmpty() || dateLines.isEmpty()) {
            return ScreenshotParseResult(emptyList(), detectedAccountHint = accountHint)
        }

        // Estimate typical vertical row spacing between consecutive amount anchors
        val sortedAmounts = amountLines.sortedBy { it.first.top }
        val medianRowPitch = computeMedianRowPitch(sortedAmounts.map { it.first.top }, imageHeight)
        val usedDateIndices = HashSet<Int>()
        val usedMerchantIndices = HashSet<Int>()
        val entries = mutableListOf<ParsedStatementEntry>()

        for (i in sortedAmounts.indices) {
            val (amtBox, amt) = sortedAmounts[i]
            val prevAmtBottom = if (i > 0) sortedAmounts[i - 1].first.bottom else topCutoff
            val nextAmtTop = if (i + 1 < sortedAmounts.size) sortedAmounts[i + 1].first.top else bottomCutoff

            // Find the matching date line below (or aligned with) this amount line and before next row
            val maxDateY = minOf(nextAmtTop - 4, amtBox.bottom + (medianRowPitch * 0.95f).toInt())
            val minDateY = amtBox.top - (amtBox.height * 0.5f).toInt()
            val matchedDateIdx = dateLines.indices
                .filter { idx ->
                    idx !in usedDateIndices &&
                        dateLines[idx].first.top in minDateY..maxDateY
                }
                .minByOrNull { idx -> abs(dateLines[idx].first.top - amtBox.bottom) }
                ?: continue

            usedDateIndices.add(matchedDateIdx)
            val (dateBox, dateVal) = dateLines[matchedDateIdx]

            // Gather left-column merchant lines belonging to this row (between previous row's date/amount and this row's date)
            val rowTopBound = maxOf(
                prevAmtBottom + 4,
                amtBox.top - (amtBox.height * 0.7f).toInt()
            )
            val rowBottomBound = dateBox.top - 2
            val matchedMerchants = merchantLines.indices
                .filter { idx ->
                    idx !in usedMerchantIndices &&
                        merchantLines[idx].top >= rowTopBound &&
                        merchantLines[idx].centerY <= rowBottomBound &&
                        merchantLines[idx].left < amtBox.left - 8
                }
                .sortedBy { merchantLines[it].top }

            if (matchedMerchants.isEmpty()) continue
            matchedMerchants.forEach { usedMerchantIndices.add(it) }

            val title = matchedMerchants
                .joinToString(" ") { merchantLines[it].text.trim() }
                .replace(Regex("""\s+"""), " ")
                .trim()
            if (title.length < 2) continue

            val type = if (amt.isCredit) TxType.INCOME else TxType.EXPENSE
            val rawDetails = buildString {
                append("Screenshot OCR: ")
                append(title)
                append(" • ")
                append(dateBox.text)
                append(" • ")
                append(amtBox.text)
                if (!accountHint.isNullOrBlank()) {
                    append(" • ")
                    append(accountHint)
                }
            }

            entries.add(
                ParsedStatementEntry(
                    id = "img_${dateVal.millis}_${amt.paise}_${title.hashCode()}",
                    title = title,
                    rawDetails = rawDetails,
                    amountPaise = amt.paise,
                    type = type,
                    dateMillis = dateVal.millis,
                    hasTimeComponent = dateVal.hasTime,
                    referenceId = null,
                    accountHint = accountHint,
                    sourceApp = "Screenshot OCR"
                )
            )
        }

        return ScreenshotParseResult(
            entries = entries,
            detectedAccountHint = accountHint
        )
    }

    private data class ParsedAmount(val paise: Long, val isCredit: Boolean)
    private data class ParsedDate(val millis: Long, val hasTime: Boolean)

    private fun parseAmount(raw: String): ParsedAmount? {
        val cleaned = raw.trim().replace(" ", "")
        val match = AMOUNT_REGEX.matchEntire(cleaned) ?: return null
        val sign = match.groupValues[1]
        val numStr = match.groupValues[2].replace(",", "")
        val value = numStr.toDoubleOrNull() ?: return null
        if (value <= 0.0) return null
        val paise = Money.toPaise(value)
        return ParsedAmount(paise = paise, isCredit = sign == "+")
    }

    private fun parseDate(raw: String, zoneId: ZoneId): ParsedDate? {
        val trimmed = raw.trim().replace(Regex("""\s+"""), " ")
        // Reject clipped dates like "/26 17:09:43"
        if (trimmed.startsWith("/") || trimmed.startsWith("-")) return null
        for (fmt in FULL_DATE_TIME_PATTERNS) {
            val ldt = runCatching { LocalDateTime.parse(trimmed, fmt) }.getOrNull()
            if (ldt != null) {
                return ParsedDate(ldt.atZone(zoneId).toInstant().toEpochMilli(), hasTime = true)
            }
        }
        for (fmt in DATE_ONLY_PATTERNS) {
            val ld = runCatching { LocalDate.parse(trimmed, fmt) }.getOrNull()
            if (ld != null) {
                return ParsedDate(ld.atStartOfDay(zoneId).toInstant().toEpochMilli(), hasTime = false)
            }
        }
        return null
    }

    private fun detectAccountHint(lines: List<OcrLineBox>): String? {
        for (line in lines) {
            val match = CARD_HINT_REGEX.find(line.text) ?: continue
            val network = match.groupValues[1].replaceFirstChar { it.uppercase() }
            val last4 = match.groupValues[2]
            return "$network $last4"
        }
        return null
    }

    private fun isCardHeaderLine(text: String): Boolean = CARD_HINT_REGEX.containsMatchIn(text)

    private fun isChromeNoise(text: String): Boolean {
        val lower = text.trim().lowercase(Locale.US)
        if (lower.isEmpty() || lower in NOISE_LINES) return true
        if (lower.length == 1 && !lower[0].isLetterOrDigit()) return true
        if (Regex("""^\d{1,2}:\d{2}$""").matches(lower)) return true
        return false
    }

    private fun computeMedianRowPitch(tops: List<Int>, imageHeight: Int): Int {
        if (tops.size < 2) return (imageHeight * 0.11f).toInt().coerceAtLeast(120)
        val diffs = tops.zipWithNext { a, b -> b - a }.filter { it > 40 }.sorted()
        if (diffs.isEmpty()) return (imageHeight * 0.11f).toInt().coerceAtLeast(120)
        return diffs[diffs.size / 2]
    }

    private fun readImageDimensions(context: Context, uri: Uri): Pair<Int, Int> {
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, opts)
            }
            opts.outWidth to opts.outHeight
        }.getOrDefault(1080 to 2400)
    }
}
