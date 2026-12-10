package com.ledgekit.app.accessibility

import com.ledgekit.app.data.Money
import com.ledgekit.app.data.OrderVaultStore
import com.ledgekit.app.data.VaultOrder
import java.security.MessageDigest
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

data class ParsedUiDate(
    val millis: Long,
    val hasTime: Boolean
)

/**
 * Pure-Kotlin parser for native Swiggy Android app (`in.swiggy.android`) accessibility nodes.
 * Zero Android dependencies so every edge case is verified by JVM unit tests.
 */
object SwiggyOrderParser {

    private val PRICE_REGEX = Regex(
        "(?:₹|Rs\\.?|INR)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)",
        RegexOption.IGNORE_CASE
    )
    private val PROMO_PRICE_PREFIX = Regex(
        "(?:save|saved|off|flat|extra|get|upto|up\\s+to|cashback|discount|coupon|above|min(?:imum)?|free\\s+delivery)\\s*$",
        RegexOption.IGNORE_CASE
    )
    private val PROMO_PRICE_SUFFIX = Regex(
        "^\\s*(?:off|cashback|saved|discount|extra)",
        RegexOption.IGNORE_CASE
    )
    private val ITEM_QTY_REGEX = Regex(
        "(?:\\(\\s*\\d+\\s*\\)|\\bx\\s*\\d+\\b|\\b\\d+\\s*[x×]\\b|\\b\\d+\\s+items?\\b)",
        RegexOption.IGNORE_CASE
    )
    private val STATUS_PREFIX_REGEX = Regex(
        "^(?:order\\s+)?(?:delivered|ordered|placed|completed)(?:\\s+on)?(?:\\s*[•|\\-:,]\\s*|\\s+)?",
        RegexOption.IGNORE_CASE
    )
    private val ORDINAL_REGEX = Regex("(\\d{1,2})(?:st|nd|rd|th)\\b", RegexOption.IGNORE_CASE)

    private val UI_NOISE_EXACT = setOf(
        "reorder", "re-order", "order again", "repeat order",
        "rate order", "rate food", "rate delivery", "rate your order", "rate meal", "rate",
        "view details", "view order", "more details", "order details",
        "help", "get help", "need help", "support",
        "track order", "download invoice", "invoice", "bill details",
        "view more orders", "show more orders", "load more", "load more orders", "show more",
        "past orders", "my orders", "orders", "food", "instamart", "swiggy",
        "delivered", "order delivered", "completed", "on time", "delivered on time",
        ">", "›", "•", "|", "-", "—", "..."
    )

    private val CARD_BOUNDARY_BUTTONS = setOf(
        "reorder", "re-order", "order again", "repeat order",
        "rate order", "rate food", "rate delivery", "rate your order",
        "view details", "view order", "get help"
    )

    private val ORDERS_SCREEN_MARKERS = listOf(
        "past orders", "my orders", "reorder", "re-order", "order again", "repeat order",
        "rate order", "rate food", "rate delivery", "rate your order", "view more orders",
        "delivered on", "order delivered", "instamart orders", "food orders"
    )

    private val NON_ORDERS_BLOCKERS = listOf(
        "proceed to pay", "pay using", "enter upi", "enter otp", "verify otp",
        "add payment method", "credit/debit card", "cvv"
    )

    private val FULL_DATE_FORMATS = listOf(
        "EEE, MMM d, yyyy, h:mm a",
        "EEE, MMM d, yyyy h:mm a",
        "EEE, d MMM yyyy, h:mm a",
        "EEE, d MMM yyyy h:mm a",
        "MMM d, yyyy, h:mm a",
        "MMM d, yyyy h:mm a",
        "MMMM d, yyyy, h:mm a",
        "MMMM d, yyyy h:mm a",
        "d MMM yyyy, h:mm a",
        "d MMM yyyy h:mm a",
        "d MMMM yyyy, h:mm a",
        "d MMMM yyyy h:mm a",
        "d MMM''yy, h:mm a",
        "d MMM''yy h:mm a",
        "MMM d''yy, h:mm a",
        "d MMM yyyy, HH:mm",
        "MMM d, yyyy, HH:mm",
        "yyyy-MM-dd HH:mm"
    )

    private val FULL_DATE_ONLY_FORMATS = listOf(
        "EEE, MMM d, yyyy",
        "EEE, d MMM yyyy",
        "MMM d, yyyy",
        "MMMM d, yyyy",
        "d MMM yyyy",
        "d MMMM yyyy",
        "d MMM''yy",
        "MMM d''yy",
        "yyyy-MM-dd"
    )

    private val YEARLESS_TIME_FORMATS = listOf(
        "EEE, MMM d, h:mm a",
        "EEE, d MMM, h:mm a",
        "MMM d, h:mm a",
        "MMM d h:mm a",
        "MMMM d, h:mm a",
        "d MMM, h:mm a",
        "d MMM h:mm a",
        "d MMMM, h:mm a",
        "d MMM, HH:mm",
        "MMM d, HH:mm"
    )

    private val YEARLESS_DATE_ONLY_FORMATS = listOf(
        "EEE, MMM d",
        "EEE, d MMM",
        "MMM d",
        "MMMM d",
        "d MMM",
        "d MMMM"
    )

    /**
     * Returns true when the visible Swiggy screen looks like Past Orders / Order History
     * and NOT a checkout, OTP, or payment screen.
     */
    fun isOrdersScreen(screenLines: List<String>): Boolean {
        if (screenLines.isEmpty()) return false
        val joined = screenLines.joinToString(" | ").lowercase()
        if (NON_ORDERS_BLOCKERS.any { joined.contains(it) }) return false
        // Reject Swiggy Home / Restaurant listing cards ("will be delivered in 30-40 min, costs ₹150 for two")
        if (joined.contains("will be delivered in") || joined.contains("for two")) {
            return joined.contains("past orders") || joined.contains("my orders") ||
                joined.contains("reorder") || joined.contains("rate order")
        }
        return ORDERS_SCREEN_MARKERS.any { joined.contains(it) }
    }

    /** Returns true if a clickable button label represents "View More Orders" / pagination. */
    fun isLoadMoreLabel(label: String?): Boolean {
        val norm = label?.trim()?.lowercase()?.replace(Regex("\\s+"), " ") ?: return false
        return norm == "view more orders" ||
            norm == "show more orders" ||
            norm == "load more orders" ||
            norm == "load more" ||
            norm == "view more"
    }

    /**
     * Parses a single Swiggy order card's ordered accessibility text lines into a [VaultOrder].
     * Requires BOTH a valid non-promotional amount AND a valid order date to avoid false positives
     * from restaurant menus, banners, or home feed cards.
     */
    fun parseCardNodes(rawLines: List<String>, nowMillis: Long = System.currentTimeMillis()): VaultOrder? {
        val lines = rawLines
            .flatMap { it.split('\n') }
            .map { it.trim().replace(Regex("\\s+"), " ") }
            .filter { it.isNotEmpty() }
            .distinct()
        if (lines.size < 2) return null

        // Reject cancelled / payment-failed / refunded orders immediately
        for (line in lines) {
            if (OrderVaultStore.isStatusCancelledOrFailed(line)) return null
        }

        // Extract valid non-promotional amount
        var amount: Double? = null
        var amountLineIdx = -1
        for (i in lines.indices) {
            val extracted = extractOrderAmount(lines[i])
            if (extracted != null) {
                amount = extracted
                amountLineIdx = i
                break
            }
        }
        val finalAmount = amount ?: return null

        // Extract valid order date/timestamp
        var parsedDate: ParsedUiDate? = null
        var dateLineIdx = -1
        for (i in lines.indices) {
            val d = parseSwiggyUiDate(lines[i], nowMillis)
            if (d != null) {
                parsedDate = d
                dateLineIdx = i
                break
            }
        }
        val finalDate = parsedDate ?: return null

        // Determine platform: Swiggy Instamart vs Swiggy Food
        val joinedLower = lines.joinToString(" ").lowercase()
        val isInstamart = joinedLower.contains("instamart") ||
            joinedLower.contains("swiggy genie") ||
            lines.any { it.equals("Instamart", ignoreCase = true) || it.startsWith("Swiggy Instamart", ignoreCase = true) }
        val platform = if (isInstamart) "Swiggy Instamart" else "Swiggy"

        // Classify remaining lines into restaurant, district, and items
        var restaurant = ""
        var district = ""
        val itemLines = mutableListOf<String>()

        for (i in lines.indices) {
            val line = lines[i]
            val lower = line.lowercase()
            if (i == dateLineIdx) continue
            if (isNoiseLine(lower)) continue
            if (i == amountLineIdx && stripAmountToken(line).isBlank()) continue

            val cleanedLine = if (i == amountLineIdx) stripAmountToken(line) else line
            if (cleanedLine.isBlank() || isNoiseLine(cleanedLine.lowercase())) continue

            if (restaurant.isEmpty()) {
                if (!ITEM_QTY_REGEX.containsMatchIn(cleanedLine)) {
                    restaurant = cleanedLine.take(80)
                    continue
                }
            }

            if (ITEM_QTY_REGEX.containsMatchIn(cleanedLine)) {
                itemLines.add(cleanedLine)
            } else if (
                district.isEmpty() &&
                i < (if (dateLineIdx >= 0) dateLineIdx else lines.size) &&
                cleanedLine.length in 2..40 &&
                !cleanedLine.any { it.isDigit() } &&
                !cleanedLine.contains("₹") &&
                !cleanedLine.contains(",")
            ) {
                district = cleanedLine
            } else if (cleanedLine.length >= 3 && !cleanedLine.equals(restaurant, ignoreCase = true)) {
                itemLines.add(cleanedLine)
            }
        }

        if (restaurant.isBlank()) {
            restaurant = if (isInstamart) "Swiggy Instamart" else "Swiggy Order"
        }

        val itemsSummary = itemLines.distinct().joinToString(", ").take(300)
        val stableId = buildDeterministicId(
            platform = platform,
            restaurant = restaurant,
            amount = finalAmount,
            dateMillis = finalDate.millis,
            hasTime = finalDate.hasTime
        )

        return VaultOrder(
            id = stableId,
            platform = platform,
            restaurant = restaurant,
            amount = Money.sanitize(finalAmount),
            dateMillis = finalDate.millis,
            itemsSummary = itemsSummary,
            status = "Delivered",
            district = district,
            hasValidDate = true,
            hasTimeComponent = finalDate.hasTime
        )
    }

    /**
     * Fallback parser for flattened Compose / Accessibility trees where cards aren't isolated
     * into separate ViewGroups. Splits on card action buttons (`REORDER`, `RATE ORDER`, etc.)
     * and parses each chunk with [parseCardNodes].
     */
    fun parseFlatScreenLines(rawLines: List<String>, nowMillis: Long = System.currentTimeMillis()): List<VaultOrder> {
        val cleaned = rawLines
            .flatMap { it.split('\n') }
            .map { it.trim().replace(Regex("\\s+"), " ") }
            .filter { it.isNotEmpty() }
        if (cleaned.isEmpty()) return emptyList()

        val chunks = mutableListOf<MutableList<String>>()
        var current = mutableListOf<String>()
        var sawBoundaryInCurrent = false

        for (line in cleaned) {
            val lower = line.lowercase()
            if (lower in CARD_BOUNDARY_BUTTONS) {
                sawBoundaryInCurrent = true
                continue
            }
            if (sawBoundaryInCurrent && current.isNotEmpty()) {
                chunks.add(current)
                current = mutableListOf()
                sawBoundaryInCurrent = false
            }
            current.add(line)
        }
        if (current.isNotEmpty()) chunks.add(current)

        val results = mutableListOf<VaultOrder>()
        val seenIds = mutableSetOf<String>()
        for (chunk in chunks) {
            val order = parseCardNodes(chunk, nowMillis)
            if (order != null && seenIds.add(order.id)) {
                results.add(order)
            }
        }
        return results
    }

    internal fun extractOrderAmount(line: String): Double? {
        val matches = PRICE_REGEX.findAll(line).toList()
        if (matches.isEmpty()) return null
        for (m in matches) {
            val before = line.substring(0, m.range.first).trimEnd()
            val after = line.substring(m.range.last + 1).trimStart()
            if (PROMO_PRICE_PREFIX.containsMatchIn(before)) continue
            if (PROMO_PRICE_SUFFIX.containsMatchIn(after)) continue
            val value = m.groupValues[1].replace(",", "").toDoubleOrNull() ?: continue
            if (Money.isValidAmount(value)) return Money.sanitize(value)
        }
        return null
    }

    private fun stripAmountToken(line: String): String {
        return PRICE_REGEX.replace(line, "")
            .replace(">", "")
            .replace("›", "")
            .replace("•", "")
            .replace("|", "")
            .replace(Regex("\\b(?:total|paid|bill|amount)\\b", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    private fun isNoiseLine(lower: String): Boolean {
        if (lower in UI_NOISE_EXACT) return true
        if (lower.startsWith("delivered on") && lower.length <= 16) return true
        if (lower.startsWith("rated ") || lower.startsWith("you rated")) return true
        if (lower.startsWith("reorder") || lower.startsWith("rate ")) return true
        return false
    }

    internal fun parseSwiggyUiDate(rawLine: String, nowMillis: Long = System.currentTimeMillis()): ParsedUiDate? {
        val stripped = rawLine
            .trim()
            .replace(STATUS_PREFIX_REGEX, "")
            .replace(" at ", ", ", ignoreCase = true)
            .replace("•", ",")
            .replace("|", ",")
            .replace(ORDINAL_REGEX, "$1")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim(',', '-', ' ')
        if (stripped.length < 5) return null

        // Relative "Today" / "Yesterday"
        val relMatch = Regex("^(today|yesterday)(?:[,\\s]+(\\d{1,2}:\\d{2}(?:\\s*[ap]m)?))?$", RegexOption.IGNORE_CASE)
            .find(stripped)
        if (relMatch != null) {
            val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
            if (relMatch.groupValues[1].equals("yesterday", ignoreCase = true)) {
                cal.add(Calendar.DAY_OF_YEAR, -1)
            }
            val timePart = relMatch.groupValues[2].trim()
            return if (timePart.isNotEmpty()) {
                val parsedTime = parseTimeOfDay(timePart)
                if (parsedTime != null) {
                    cal.set(Calendar.HOUR_OF_DAY, parsedTime.first)
                    cal.set(Calendar.MINUTE, parsedTime.second)
                    cal.set(Calendar.SECOND, 0)
                    cal.set(Calendar.MILLISECOND, 0)
                    ParsedUiDate(cal.timeInMillis, hasTime = true)
                } else {
                    ParsedUiDate(cal.timeInMillis, hasTime = false)
                }
            } else {
                cal.set(Calendar.HOUR_OF_DAY, 12)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                ParsedUiDate(cal.timeInMillis, hasTime = false)
            }
        }

        // Full date + time formats
        for (pattern in FULL_DATE_FORMATS) {
            tryParseFormat(stripped, pattern)?.let { millis ->
                if (isPlausibleYear(millis)) return ParsedUiDate(millis, hasTime = true)
            }
        }

        // Full date-only formats
        for (pattern in FULL_DATE_ONLY_FORMATS) {
            tryParseFormat(stripped, pattern)?.let { millis ->
                if (isPlausibleYear(millis)) return ParsedUiDate(millis, hasTime = false)
            }
        }

        // Yearless date + time (infer current year; roll back 1 year if > 2 days in future)
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val currentYear = nowCal.get(Calendar.YEAR)
        for (pattern in YEARLESS_TIME_FORMATS) {
            tryParseFormat(stripped, pattern)?.let { rawMillis ->
                val adjusted = applyInferredYear(rawMillis, currentYear, nowMillis)
                return ParsedUiDate(adjusted, hasTime = true)
            }
        }

        // Yearless date-only
        for (pattern in YEARLESS_DATE_ONLY_FORMATS) {
            tryParseFormat(stripped, pattern)?.let { rawMillis ->
                val adjusted = applyInferredYear(rawMillis, currentYear, nowMillis)
                return ParsedUiDate(adjusted, hasTime = false)
            }
        }

        return null
    }

    private fun parseTimeOfDay(rawTime: String): Pair<Int, Int>? {
        val norm = rawTime.uppercase(Locale.US).replace(Regex("\\s+"), " ").trim()
        for (fmt in listOf("h:mm a", "h:mma", "HH:mm")) {
            val sdf = SimpleDateFormat(fmt, Locale.US).apply { isLenient = false }
            val pos = ParsePosition(0)
            val d = sdf.parse(norm, pos)
            if (d != null && pos.index == norm.length) {
                val c = Calendar.getInstance().apply { time = d }
                return c.get(Calendar.HOUR_OF_DAY) to c.get(Calendar.MINUTE)
            }
        }
        return null
    }

    private fun tryParseFormat(input: String, pattern: String): Long? {
        val sdf = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
        val pos = ParsePosition(0)
        val date = sdf.parse(input, pos) ?: return null
        if (pos.index != input.length) return null
        return date.time
    }

    private fun applyInferredYear(rawMillis: Long, currentYear: Int, nowMillis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = rawMillis
            set(Calendar.YEAR, currentYear)
        }
        // If inferred date is more than 2 days in the future, it belongs to the previous year.
        if (cal.timeInMillis > nowMillis + 2L * 86_400_000L) {
            cal.add(Calendar.YEAR, -1)
        }
        return cal.timeInMillis
    }

    private fun isPlausibleYear(millis: Long): Boolean {
        val y = Calendar.getInstance().apply { timeInMillis = millis }.get(Calendar.YEAR)
        return y in 2015..2035
    }

    internal fun buildDeterministicId(
        platform: String,
        restaurant: String,
        amount: Double,
        dateMillis: Long,
        hasTime: Boolean
    ): String {
        val prefix = if (platform.contains("instamart", ignoreCase = true)) "INSTAMART_A11Y" else "SWIGGY_A11Y"
        val dayKey = SimpleDateFormat(if (hasTime) "yyyyMMdd_HHmm" else "yyyyMMdd", Locale.US).format(Date(dateMillis))
        val normRest = restaurant.lowercase().replace(Regex("[^a-z0-9]+"), "").take(24)
        val paise = (Money.sanitize(amount) * 100.0).roundToLong()
        val payload = "$prefix|$normRest|$paise|$dayKey"
        val digest = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
        val hex = digest.take(6).joinToString("") { "%02x".format(it) }.uppercase(Locale.US)
        return "${prefix}_$hex"
    }
}
