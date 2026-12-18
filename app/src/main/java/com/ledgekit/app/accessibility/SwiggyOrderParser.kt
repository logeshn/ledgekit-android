package com.ledgekit.app.accessibility

import com.ledgekit.app.data.DateTimeFormatters
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.OrderVaultStore
import com.ledgekit.app.data.VaultOrder
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatterBuilder
import java.time.format.ResolverStyle
import java.time.temporal.ChronoField
import java.util.Locale
import kotlin.math.roundToLong

data class ParsedUiDate(
    val millis: Long,
    val hasTime: Boolean
)

/**
 * Tracks reverse-chronological year rollovers across a Swiggy Past Orders scroll session.
 * When Swiggy omits the year (e.g. `"December 10, 7:36 PM"`), scrolling past January into
 * December automatically rolls the inferred year back (2026 → 2025 → 2024 → ...), while
 * caching already-seen cards so overlapping scroll frames never re-date an earlier card.
 */
class SwiggyYearTracker(private val initialAnchorMillis: Long = System.currentTimeMillis()) {
    private val oldestByPlatform = mutableMapOf<String, Long>()
    private val cachedCardDate = mutableMapOf<String, Long>()

    fun anchorFor(platform: String): Long =
        oldestByPlatform[platform] ?: initialAnchorMillis

    fun lookupCached(cacheKey: String): Long? = cachedCardDate[cacheKey]

    fun recordResolved(platform: String, cacheKey: String, resolvedMillis: Long) {
        cachedCardDate[cacheKey] = resolvedMillis
        val cur = oldestByPlatform[platform] ?: initialAnchorMillis
        if (resolvedMillis < cur) {
            oldestByPlatform[platform] = resolvedMillis
        }
    }

    fun reset() {
        oldestByPlatform.clear()
        cachedCardDate.clear()
    }
}

/**
 * Pure-Kotlin parser for native Swiggy Android app (`in.swiggy.android`) accessibility nodes.
 * Supports:
 * - Swiggy's TalkBack accessibility descriptions (`"Restaurant: ..."`, `"Restaurant address: ..."`,
 *   `"Ordered on December 10, 7:36 PM. Total bill: ₹111 rupees."`, `"Dish, quantity 1"`)
 * - Swiggy's visual Past Orders text (`"Ordered: December 10, 7:36 PM • Bill Total: ₹111"`)
 * - Classic Swiggy order history cards
 */
object SwiggyOrderParser {

    private val PRICE_REGEX = Regex(
        "(?:₹|Rs\\.?|INR)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)",
        RegexOption.IGNORE_CASE
    )
    private val PROMO_PRICE_PREFIX = Regex(
        "(?:save|saved|off|flat|extra|get|upto|up\\s+to|cashback|discount|coupon|above|min(?:imum)?|free\\s+delivery|items\\s+at|costs)\\s*$",
        RegexOption.IGNORE_CASE
    )
    private val PROMO_PRICE_SUFFIX = Regex(
        "^\\s*(?:off|cashback|saved|discount|extra|for\\s+two)",
        RegexOption.IGNORE_CASE
    )
    private val ITEM_QTY_REGEX = Regex(
        "(?:\\(\\s*\\d+\\s*\\)|\\bx\\s*\\d+\\b|\\b\\d+\\s*[x×]\\b|\\b\\d+\\s+items?\\b)",
        RegexOption.IGNORE_CASE
    )
    private val STANDALONE_QTY_REGEX = Regex("^(\\d+)\\s*[x×]$", RegexOption.IGNORE_CASE)
    private val TALKBACK_ITEM_QTY_REGEX = Regex("^(.+?)\\s*,\\s*quantity\\s+(\\d+)$", RegexOption.IGNORE_CASE)
    private val MORE_ITEMS_REGEX = Regex("^&\\s*\\d+\\s+more$", RegexOption.IGNORE_CASE)
    private val STATUS_PREFIX_REGEX = Regex(
        "^(?:order\\s+)?(?:delivered|ordered|placed|completed)(?:\\s+on)?(?:\\s*[:•|\\-,]\\s*|\\s+)",
        RegexOption.IGNORE_CASE
    )
    private val FOOTER_BILL_SPLIT_REGEX = Regex(
        "\\.\\s*(?=(?:total\\s+bill|bill\\s+total)\\b)",
        RegexOption.IGNORE_CASE
    )
    private val ORDINAL_REGEX = Regex("(\\d{1,2})(?:st|nd|rd|th)\\b", RegexOption.IGNORE_CASE)

    private val RESTAURANT_PREFIX = "restaurant:"
    private val RESTAURANT_IMAGE_PREFIX = "restaurant image of "
    private val RESTAURANT_ADDRESS_PREFIX = "restaurant address:"
    private val ORDER_STATUS_PREFIX = "order status:"

    private val UI_NOISE_EXACT = setOf(
        "reorder", "re-order", "reorder >", "reorder ›", "order again", "repeat order",
        "rate order", "rate food", "rate delivery", "rate your order", "rate meal", "rate",
        "your food rating", "delivery rating", "your rating", "food rating",
        "view details", "view order", "more details", "order details", "refund details",
        "help", "get help", "need help", "support",
        "track order", "download invoice", "invoice", "bill details", "bill total", "total bill",
        "view more orders", "show more orders", "load more", "load more orders", "show more",
        "past orders", "my orders", "previous orders", "your orders", "order history",
        "account statement", "instamart orders", "food orders", "my account", "browse past orders", "orders",
        "food", "instamart", "swiggy", "food tab", "instamart tab", "selected",
        "delivered", "order delivered", "completed", "on time", "delivered on time",
        "go back", "open menu",
        ">", "›", "•", "|", "-", "—", "..."
    )

    private val CARD_BOUNDARY_BUTTONS = setOf(
        "reorder", "re-order", "reorder >", "reorder ›", "order again", "repeat order",
        "rate order", "rate food", "rate delivery", "rate your order",
        "view details", "view order", "get help"
    )

    private val ORDERS_SCREEN_MARKERS = listOf(
        "past orders", "my orders", "previous orders", "your orders", "order history",
        "account statement", "ordered:", "ordered on ", "bill total:", "total bill:",
        "bill total", "total bill", "your food rating", "delivery rating", "view more orders",
        "delivered on", "order delivered", "order status:", "instamart orders", "food orders"
    )

    private val NON_ORDERS_BLOCKERS = listOf(
        "proceed to pay", "pay using", "enter upi", "enter otp", "verify otp",
        "add payment method", "credit/debit card", "cvv",
        "search by restaurant or dish", "will be delivered in", "for two"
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
        "MMMM d h:mm a",
        "d MMM, h:mm a",
        "d MMM h:mm a",
        "d MMMM, h:mm a",
        "d MMMM h:mm a",
        "d MMM, HH:mm",
        "MMM d, HH:mm",
        "MMMM d, HH:mm"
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
     * Returns true when the visible Swiggy screen is the Past Orders / Order History list
     * and NOT Home, Reorder menu, Cart, or OTP/Payment.
     */
    fun isOrdersScreen(screenLines: List<String>): Boolean {
        if (screenLines.isEmpty()) return false
        val joined = screenLines.joinToString(" | ").lowercase()
        if (NON_ORDERS_BLOCKERS.any { joined.contains(it) }) return false
        return ORDERS_SCREEN_MARKERS.any { joined.contains(it) }
    }

    private fun isCardBoundaryButton(lower: String): Boolean {
        if (lower in CARD_BOUNDARY_BUTTONS) return true
        return lower.startsWith("reorder ") ||
            lower.startsWith("re-order ") ||
            lower.startsWith("order again ") ||
            lower.startsWith("rate order") ||
            lower.startsWith("rate food")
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

    private fun isOrderFooterLine(line: String): Boolean {
        val low = line.lowercase()
        return (low.startsWith("ordered:") || low.startsWith("ordered on ")) &&
            (low.contains("₹") || low.contains("bill total") || low.contains("total bill"))
    }

    /**
     * Normalizes both TalkBack item rows (`"Boild Egg 1pcs, quantity 1"`) and visual rows
     * (`"1 X"` followed by `"Boild Egg 1pcs"`) into `"1x Boild Egg 1pcs"`, then deduplicates.
     */
    private fun normalizeAndCombineLines(rawLines: List<String>): List<String> {
        val flat = rawLines
            .flatMap { it.split('\n') }
            .map { it.trim().replace(Regex("\\s+"), " ") }
            .filter { it.isNotEmpty() }

        val merged = mutableListOf<String>()
        var i = 0
        while (i < flat.size) {
            val cur = flat[i]
            val qtyMatch = STANDALONE_QTY_REGEX.matchEntire(cur)
            if (qtyMatch != null && i + 1 < flat.size) {
                val next = flat[i + 1]
                if (!isNoiseLine(next.lowercase()) && extractOrderAmount(next) == null) {
                    merged.add("${qtyMatch.groupValues[1]}x $next")
                    i += 2
                    continue
                }
            }
            val tbMatch = TALKBACK_ITEM_QTY_REGEX.matchEntire(cur)
            if (tbMatch != null) {
                val dish = tbMatch.groupValues[1].trim()
                val qty = tbMatch.groupValues[2].trim()
                if (dish.isNotEmpty()) {
                    merged.add("${qty}x $dish")
                    i++
                    continue
                }
            }
            merged.add(cur)
            i++
        }
        val seenLower = mutableSetOf<String>()
        return merged.filter { seenLower.add(it.lowercase()) }
    }

    /**
     * Parses a single Swiggy order card's ordered accessibility text lines into a [VaultOrder].
     * Requires a valid non-promotional amount, a valid order date, AND a real restaurant name
     * (rejecting partial top-of-screen footer fragments).
     */
    fun parseCardNodes(
        rawLines: List<String>,
        nowMillis: Long = System.currentTimeMillis(),
        defaultPlatform: String = "Swiggy",
        yearTracker: SwiggyYearTracker? = null
    ): VaultOrder? {
        val lines = normalizeAndCombineLines(rawLines)
        if (lines.size < 2) return null

        // Reject cancelled / payment-failed / fully-refunded orders (ignore "Refund Details" button on delivered orders)
        for (line in lines) {
            val low = line.lowercase()
            if (low == "refund details") continue
            if (OrderVaultStore.isStatusCancelledOrFailed(line)) return null
        }

        // Extract valid non-promotional amount (handles "Ordered on Dec 10, 7:36 PM. Total bill: ₹111 rupees." and "Ordered: ... • Bill Total: ₹111")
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

        // Determine platform first so year rollover tracking is scoped per tab (Food vs Instamart).
        // Ignore tab-bar/menu chrome ("Instamart tab. Double tap to select.", "My Instamart Wishlist")
        // and never misclassify a Food restaurant card ("Restaurant: ...") as Instamart.
        val hasFoodRestaurantMarker = lines.any { l ->
            val low = l.lowercase()
            low.startsWith(RESTAURANT_PREFIX) || low.startsWith(RESTAURANT_IMAGE_PREFIX)
        }
        val nonNoiseJoinedLower = lines
            .map { it.lowercase() }
            .filterNot { low ->
                isNoiseLine(low) ||
                    low.contains("instamart tab") ||
                    low.contains("instamart wishlist") ||
                    low.contains("food tab")
            }
            .joinToString(" ")
        val isInstamart = !hasFoodRestaurantMarker && (
            defaultPlatform.contains("instamart", ignoreCase = true) ||
                nonNoiseJoinedLower.contains("swiggy instamart") ||
                nonNoiseJoinedLower.contains("instamart order") ||
                nonNoiseJoinedLower.contains("swiggy genie") ||
                nonNoiseJoinedLower.contains("instamart")
            )
        val platform = if (isInstamart) "Swiggy Instamart" else "Swiggy"

        val anchorMillis = yearTracker?.anchorFor(platform) ?: nowMillis

        // Extract valid order date/timestamp
        var parsedDate: ParsedUiDate? = null
        var dateLineIdx = -1
        var rawDateLine = ""
        for (i in lines.indices) {
            val d = parseSwiggyUiDate(lines[i], nowMillis, anchorMillis)
            if (d != null) {
                parsedDate = d
                dateLineIdx = i
                rawDateLine = lines[i]
                break
            }
        }
        var finalDate = parsedDate ?: return null

        // Pre-scan structured TalkBack labels ("Restaurant: ...", "Restaurant image of ...", "Restaurant address: ...")
        var restaurant = ""
        var district = ""
        for (line in lines) {
            val low = line.lowercase()
            when {
                low.startsWith(RESTAURANT_PREFIX) -> {
                    val v = line.substring(RESTAURANT_PREFIX.length).trim()
                    if (v.isNotEmpty()) restaurant = v.take(80)
                }
                low.startsWith(RESTAURANT_IMAGE_PREFIX) && restaurant.isEmpty() -> {
                    val v = line.substring(RESTAURANT_IMAGE_PREFIX.length).trim()
                    if (v.isNotEmpty()) restaurant = v.take(80)
                }
                low.startsWith(RESTAURANT_ADDRESS_PREFIX) -> {
                    val v = line.substring(RESTAURANT_ADDRESS_PREFIX.length).trim()
                    if (v.isNotEmpty()) district = v.take(60)
                }
            }
        }

        // Classify remaining lines into restaurant (fallback), district (fallback), and items
        val itemLines = mutableListOf<String>()

        for (i in lines.indices) {
            val line = lines[i]
            val lower = line.lowercase()
            if (i == dateLineIdx) continue
            if (isNoiseLine(lower)) continue
            if (lower.startsWith(RESTAURANT_PREFIX) ||
                lower.startsWith(RESTAURANT_IMAGE_PREFIX) ||
                lower.startsWith(RESTAURANT_ADDRESS_PREFIX) ||
                lower.startsWith(ORDER_STATUS_PREFIX)
            ) continue
            if (i == amountLineIdx && stripAmountToken(line).isBlank()) continue

            val cleanedLine = if (i == amountLineIdx) stripAmountToken(line) else line
            if (cleanedLine.isBlank() || isNoiseLine(cleanedLine.lowercase())) continue

            if (restaurant.isNotEmpty() && cleanedLine.equals(restaurant, ignoreCase = true)) continue
            if (district.isNotEmpty() && cleanedLine.equals(district, ignoreCase = true)) continue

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

        // Reject partial top-of-screen footer fragments that have no restaurant name
        if (restaurant.isBlank()) {
            if (isInstamart && itemLines.isNotEmpty()) {
                restaurant = "Swiggy Instamart"
            } else {
                return null
            }
        }

        if (yearTracker != null) {
            val paise = (Money.sanitize(finalAmount) * 100.0).roundToLong()
            val normRest = restaurant.lowercase().replace(Regex("[^a-z0-9]+"), "").take(24)
            val cacheKey = "$platform|$normRest|$paise|${rawDateLine.lowercase()}"
            val cachedMillis = yearTracker.lookupCached(cacheKey)
            if (cachedMillis != null) {
                finalDate = finalDate.copy(millis = cachedMillis)
            } else {
                yearTracker.recordResolved(platform, cacheKey, finalDate.millis)
            }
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
     * into separate ViewGroups. Handles BOTH layouts:
     * - 2026 Swiggy layout where `"Ordered on ... Total bill: ₹..."` or `"Ordered: ... • Bill Total: ₹..."` is the **footer** of each card
     * - Classic layout where `"REORDER"` / `"RATE ORDER"` separates cards
     */
    fun parseFlatScreenLines(
        rawLines: List<String>,
        nowMillis: Long = System.currentTimeMillis(),
        defaultPlatform: String = "Swiggy",
        yearTracker: SwiggyYearTracker? = null
    ): List<VaultOrder> {
        val cleaned = rawLines
            .flatMap { it.split('\n') }
            .map { it.trim().replace(Regex("\\s+"), " ") }
            .filter { it.isNotEmpty() }
        if (cleaned.isEmpty()) return emptyList()

        val results = mutableListOf<VaultOrder>()
        val seenIds = mutableSetOf<String>()

        // Pass 1: Footer-anchored chunking ("Ordered on Dec 10, 7:36 PM. Total bill: ₹111 rupees." or "Ordered: ... • Bill Total: ₹...")
        val hasFooterLine = cleaned.any { isOrderFooterLine(it) }
        if (hasFooterLine) {
            var current = mutableListOf<String>()
            for (line in cleaned) {
                current.add(line)
                if (isOrderFooterLine(line)) {
                    val order = parseCardNodes(current, nowMillis, defaultPlatform, yearTracker)
                    if (order != null && seenIds.add(order.id)) {
                        results.add(order)
                    }
                    current = mutableListOf()
                }
            }
            if (results.isNotEmpty()) return results
        }

        // Pass 2: Button-boundary chunking ("REORDER", "RATE ORDER", etc.)
        val chunks = mutableListOf<MutableList<String>>()
        var current = mutableListOf<String>()
        var sawBoundaryInCurrent = false
        for (line in cleaned) {
            val lower = line.lowercase()
            if (isCardBoundaryButton(lower)) {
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

        for (chunk in chunks) {
            val order = parseCardNodes(chunk, nowMillis, defaultPlatform, yearTracker)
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
            .replace(Regex("\\b(?:total|paid|bill|amount|rupees?)\\b:?", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    private fun isNoiseLine(lower: String): Boolean {
        if (lower in UI_NOISE_EXACT) return true
        if (MORE_ITEMS_REGEX.matches(lower)) return true
        if (lower.startsWith("delivered on") && lower.length <= 16) return true
        if (lower.startsWith("rated ") || lower.startsWith("you rated")) return true
        if (lower.startsWith("reorder") || lower.startsWith("rate ")) return true
        if (lower.startsWith("your food rating") || lower.startsWith("delivery rating")) return true
        if (lower.endsWith("double tap to open.") || lower.contains("double tap to select")) return true
        return false
    }

    internal fun parseSwiggyUiDate(
        rawLine: String,
        nowMillis: Long = System.currentTimeMillis(),
        anchorMillis: Long = nowMillis
    ): ParsedUiDate? {
        // Split combined footers:
        // - "Ordered on December 10, 7:36 PM. Total bill: ₹111 rupees."
        // - "Ordered: December 10, 7:36 PM • Bill Total: ₹111"
        val segments = rawLine
            .split('•', '|')
            .flatMap { it.split(FOOTER_BILL_SPLIT_REGEX) }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val candidates = if (segments.size > 1) segments + rawLine else listOf(rawLine)

        for (cand in candidates) {
            parseSingleDateSegment(cand, nowMillis, anchorMillis)?.let { return it }
        }
        return null
    }

    private fun parseSingleDateSegment(segment: String, nowMillis: Long, anchorMillis: Long): ParsedUiDate? {
        val stripped = segment
            .trim()
            .replace(STATUS_PREFIX_REGEX, "")
            .replace(" at ", ", ", ignoreCase = true)
            .replace(ORDINAL_REGEX, "$1")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim(',', '-', ':', '.', ' ')
        if (stripped.length < 5) return null

        // Relative "Today" / "Yesterday"
        val relMatch = Regex("^(today|yesterday)(?:[,\\s]+(\\d{1,2}:\\d{2}(?:\\s*[ap]m)?))?$", RegexOption.IGNORE_CASE)
            .find(stripped)
        if (relMatch != null) {
            val zone = ZoneId.systemDefault()
            var baseZdt = Instant.ofEpochMilli(nowMillis).atZone(zone)
            if (relMatch.groupValues[1].equals("yesterday", ignoreCase = true)) {
                baseZdt = baseZdt.minusDays(1)
            }
            val timePart = relMatch.groupValues[2].trim()
            return if (timePart.isNotEmpty()) {
                val parsedTime = parseTimeOfDay(timePart)
                if (parsedTime != null) {
                    val millis = baseZdt.toLocalDate()
                        .atTime(parsedTime.first, parsedTime.second)
                        .atZone(zone)
                        .toInstant()
                        .toEpochMilli()
                    ParsedUiDate(millis, hasTime = true)
                } else {
                    ParsedUiDate(baseZdt.toInstant().toEpochMilli(), hasTime = false)
                }
            } else {
                val millis = baseZdt.toLocalDate()
                    .atTime(12, 0)
                    .atZone(zone)
                    .toInstant()
                    .toEpochMilli()
                ParsedUiDate(millis, hasTime = false)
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

        // Yearless date + time (roll back year monotonically against reverse-chronological anchor)
        val anchorYear = Instant.ofEpochMilli(anchorMillis).atZone(ZoneId.systemDefault()).year
        for (pattern in YEARLESS_TIME_FORMATS) {
            tryParseFormat(stripped, pattern)?.let { rawMillis ->
                val adjusted = applyInferredYear(rawMillis, anchorYear, anchorMillis)
                return ParsedUiDate(adjusted, hasTime = true)
            }
        }

        // Yearless date-only
        for (pattern in YEARLESS_DATE_ONLY_FORMATS) {
            tryParseFormat(stripped, pattern)?.let { rawMillis ->
                val adjusted = applyInferredYear(rawMillis, anchorYear, anchorMillis)
                return ParsedUiDate(adjusted, hasTime = false)
            }
        }

        return null
    }

    private fun parseTimeOfDay(rawTime: String): Pair<Int, Int>? {
        val norm = rawTime.uppercase(Locale.US).replace(Regex("\\s+"), " ").trim()
        for (fmt in listOf("h:mm a", "h:mma", "HH:mm")) {
            val parsed = runCatching {
                val dtf = DateTimeFormatterBuilder()
                    .parseCaseInsensitive()
                    .appendPattern(fmt)
                    .toFormatter(Locale.US)
                    .withResolverStyle(ResolverStyle.STRICT)
                LocalTime.parse(norm, dtf)
            }.getOrNull()
            if (parsed != null) return parsed.hour to parsed.minute
        }
        return null
    }

    private fun tryParseFormat(input: String, pattern: String): Long? {
        val zone = ZoneId.systemDefault()
        val hasYear = pattern.contains("y")
        val hasTime = pattern.contains("H") || pattern.contains("h")
        val effectiveInput = if (!hasYear && pattern.startsWith("EEE, ")) {
            input.replaceFirst(Regex("^[A-Za-z]{3},\\s*"), "")
        } else input
        val effectivePattern = (if (!hasYear && pattern.startsWith("EEE, ")) {
            pattern.removePrefix("EEE, ")
        } else pattern).replace("yyyy", "uuuu")
        return runCatching {
            val builder = DateTimeFormatterBuilder()
                .parseCaseInsensitive()
                .appendPattern(effectivePattern)
            if (!hasYear) {
                builder.parseDefaulting(ChronoField.YEAR, 2000L)
            }
            val dtf = builder.toFormatter(Locale.US).withResolverStyle(ResolverStyle.SMART)
            if (hasTime) {
                LocalDateTime.parse(effectiveInput, dtf).atZone(zone).toInstant().toEpochMilli()
            } else {
                LocalDate.parse(effectiveInput, dtf).atStartOfDay(zone).toInstant().toEpochMilli()
            }
        }.getOrNull()
    }

    private fun applyInferredYear(rawMillis: Long, anchorYear: Int, anchorMillis: Long): Long {
        val zone = ZoneId.systemDefault()
        var zdt = Instant.ofEpochMilli(rawMillis).atZone(zone).withYear(anchorYear)
        var guard = 0
        while (zdt.toInstant().toEpochMilli() > anchorMillis + 2L * 86_400_000L && guard < 15) {
            zdt = zdt.minusYears(1)
            guard++
        }
        return zdt.toInstant().toEpochMilli()
    }

    private fun isPlausibleYear(millis: Long): Boolean {
        val y = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).year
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
        val dayKey = DateTimeFormatters.formatCompactTimestamp(dateMillis, hasTime)
        val normRest = restaurant.lowercase().replace(Regex("[^a-z0-9]+"), "").take(24)
        val paise = (Money.sanitize(amount) * 100.0).roundToLong()
        val payload = "$prefix|$normRest|$paise|$dayKey"
        val digest = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
        val hex = digest.take(6).joinToString("") { "%02x".format(it) }.uppercase(Locale.US)
        return "${prefix}_$hex"
    }
}
