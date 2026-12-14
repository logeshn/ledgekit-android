package com.ledgekit.app.data

import java.util.Locale
import kotlin.math.roundToLong

data class ParsedReceipt(
    val merchantName: String?,
    val totalAmountPaise: Long?,
    val suggestedCategoryHint: String?,
    val rawText: String
)

/**
 * Pure-JVM bill & receipt OCR text parser.
 * Extracts the grand total (exact integer paise), clean merchant name, and a
 * category hint from ML Kit OCR output while ignoring GSTINs, phone numbers,
 * invoice IDs, and subtotals.
 */
object ReceiptParser {

    private val TOTAL_LINE_REGEX = Regex(
        """(?i)(grand\s*total|net\s*payable|net\s*amount|total\s*amount|bill\s*total|amount\s*paid|amount\s*payable|to\s*pay|final\s*total|total\s*payable|\btotal\b)"""
    )
    private val IGNORE_TOTAL_LINE_REGEX = Regex(
        """(?i)(sub\s*total|subtotal|savings|discount|gst|cgst|sgst|igst|tax|qty|quantity|items|points|balance)"""
    )
    private val AMOUNT_REGEX = Regex("""(?:₹|rs\.?|inr)?\s*(\d{1,3}(?:,\d{3})*(?:\.\d{1,2})?|\d+(?:\.\d{1,2})?)""", RegexOption.IGNORE_CASE)
    private val HEADER_NOISE_REGEX = Regex(
        """(?i)(tax\s*invoice|cash\s*memo|receipt|gstin|fssai|phone|tel|mob|www\.|http|date|time|bill\s*no|inv\s*no|order\s*no|table\s*no|thank\s*you)"""
    )

    fun parse(ocrText: String): ParsedReceipt {
        val lines = ocrText
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toList()

        if (lines.isEmpty()) {
            return ParsedReceipt(null, null, null, ocrText)
        }

        val merchant = extractMerchant(lines)
        val totalPaise = extractTotalPaise(lines)
        val catHint = inferCategoryHint(ocrText)

        return ParsedReceipt(
            merchantName = merchant,
            totalAmountPaise = totalPaise,
            suggestedCategoryHint = catHint,
            rawText = ocrText
        )
    }

    private fun extractMerchant(lines: List<String>): String? {
        for (line in lines.take(6)) {
            if (line.length < 3 || line.length > 48) continue
            if (HEADER_NOISE_REGEX.containsMatchIn(line)) continue
            val digitRatio = line.count { it.isDigit() }.toDouble() / line.length.toDouble()
            if (digitRatio > 0.35) continue
            val clean = line.replace(Regex("""[^\p{L}\p{N}\s&'.-]"""), "").trim()
            if (clean.length >= 3) return clean
        }
        return null
    }

    private fun extractTotalPaise(lines: List<String>): Long? {
        val labeledCandidates = mutableListOf<Long>()
        val fallbackAmounts = mutableListOf<Long>()

        for (i in lines.indices) {
            val line = lines[i]
            val amountsOnLine = extractValidAmounts(line)
            fallbackAmounts.addAll(amountsOnLine)

            if (TOTAL_LINE_REGEX.containsMatchIn(line) && !IGNORE_TOTAL_LINE_REGEX.containsMatchIn(line)) {
                if (amountsOnLine.isNotEmpty()) {
                    labeledCandidates.add(amountsOnLine.last())
                } else if (i + 1 < lines.size) {
                    val nextLineAmts = extractValidAmounts(lines[i + 1])
                    if (nextLineAmts.isNotEmpty()) {
                        labeledCandidates.add(nextLineAmts.last())
                    }
                }
            }
        }

        return labeledCandidates.lastOrNull() ?: fallbackAmounts.maxOrNull()
    }

    private fun extractValidAmounts(line: String): List<Long> {
        // Ignore phone numbers, GSTINs, or 6+ digit IDs without decimal
        return AMOUNT_REGEX.findAll(line).mapNotNull { m ->
            val raw = m.groupValues[1].replace(",", "")
            if (!raw.contains('.') && raw.length >= 7) return@mapNotNull null
            val d = raw.toDoubleOrNull() ?: return@mapNotNull null
            if (d <= 0.0 || d > 10_000_000.0) return@mapNotNull null
            (d * 100.0).roundToLong()
        }.toList()
    }

    private fun inferCategoryHint(ocrText: String): String? {
        val lower = ocrText.lowercase(Locale.US)
        return when {
            listOf("petrol", "diesel", "hpcl", "bpcl", "indian oil", "iocl", "fuel", "shell").any { lower.contains(it) } -> "Fuel"
            listOf("pharmacy", "medical", "apollo", "medplus", "hospital", "clinic", "tablet", "capsule").any { lower.contains(it) } -> "Health"
            listOf("supermarket", "mart", "dmart", "reliance fresh", "bigbasket", "blinkit", "instamart", "zepto", "grocery", "groceries").any { lower.contains(it) } -> "Groceries"
            listOf("restaurant", "cafe", "coffee", "tea", "bakery", "biryani", "pizza", "burger", "swiggy", "zomato", "hotel", "mess", "kulfi").any { lower.contains(it) } -> "Food"
            listOf("electricity", "eb bill", "broadband", "jio", "airtel", "recharge", "gas", "water").any { lower.contains(it) } -> "Bills"
            else -> null
        }
    }
}
