package com.ledgekit.app.data

/**
 * Maps category names to emojis using whole-word tokenization and explicit prefixes,
 * while giving priority to any user-selected custom emoji stored in [CategoryEntity.iconKey].
 * Always evaluates the subcategory name first, falling back to the parent name only
 * when the subcategory has no match.
 */
object CategoryEmojiHelper {
    const val CUSTOM_EMOJI_PREFIX = "emoji:"
    private val TOKEN_SPLIT = Regex("[^a-z0-9]+")

    val CURATED_CATEGORY_COLORS: List<Long> = listOf(
        0xFF22C55EL, // Emerald Green
        0xFF14B8A6L, // Teal
        0xFF06B6D4L, // Cyan
        0xFF3B82F6L, // Royal Blue
        0xFF4F6EF7L, // Indigo Blue
        0xFF8B5CF6L, // Violet
        0xFFEC4899L, // Pink
        0xFFEF4444L, // Coral Red
        0xFFF97316L, // Orange
        0xFFF59E0BL, // Amber
        0xFF84CC16L, // Lime
        0xFF64748BL  // Slate
    )

    val PREDEFINED_EMOJI_GROUPS: List<Pair<String, List<String>>> = listOf(
        "Food" to listOf(
            "🍽️", "🛒", "🍎", "🥦", "🍕", "🍔", "☕", "🥤",
            "🍨", "🍿", "🍗", "🍰", "🍜", "🥗", "🍱", "🥐"
        ),
        "Shopping" to listOf(
            "🛍️", "👕", "👗", "👟", "💻", "📱", "🎧", "💄",
            "🧴", "🎁", "🧸", "💍", "🕶️", "🎒", "🛋️", "🪴"
        ),
        "Travel" to listOf(
            "🚗", "🏍️", "⛽", "🚌", "🚆", "✈️", "🚕", "🚲",
            "🛣️", "🏨", "🗺️", "🧳", "🚇", "🅿️", "🚤", "🏕️"
        ),
        "Home & Health" to listOf(
            "🏠", "💡", "📶", "💧", "🔧", "🏥", "💊", "🏋️",
            "🧘", "🦷", "🧹", "🐾", "🧺", "🩺", "🚿", "🛏️"
        ),
        "Finance" to listOf(
            "💰", "💼", "🏦", "💳", "📈", "🏪", "🧾", "🪙",
            "💎", "📊", "🤝", "🔄", "💸", "🏛️", "📑", "🔐"
        ),
        "Life & Fun" to listOf(
            "🎬", "🎮", "🎵", "📚", "🎓", "🎨", "⚽", "🏏",
            "🎉", "👨‍👩‍👧", "🙏", "⭐", "📷", "🎸", "🧩", "🌴"
        )
    )

    /**
     * Extracts the first full grapheme cluster (preserving ZWJ sequences, variation selectors,
     * and skin-tone modifiers) from mobile keyboard input and encodes it for [CategoryEntity.iconKey].
     */
    private fun isEmojiExtender(cp: Int): Boolean {
        val type = Character.getType(cp)
        return cp == 0x200D || // ZWJ
            cp == 0xFE0E || cp == 0xFE0F || // Variation selectors
            cp == 0x20E3 || // Combining enclosing keycap
            cp in 0x1F3FB..0x1F3FF || // Skin-tone modifiers
            cp in 0xE0020..0xE007F || // Subdivision flag tags
            type == Character.NON_SPACING_MARK.toInt() ||
            type == Character.COMBINING_SPACING_MARK.toInt() ||
            type == Character.ENCLOSING_MARK.toInt()
    }

    private fun isRegionalIndicator(cp: Int): Boolean = cp in 0x1F1E6..0x1F1FF

    fun encodeCustomEmoji(rawInput: String): String? {
        val trimmed = rawInput.replace("\u200B", "").replace("\uFEFF", "").trim()
        if (trimmed.isEmpty()) return null
        val clusters = mutableListOf<String>()
        val current = StringBuilder()
        var prevCp = -1
        var regionalPairOpen = false
        var i = 0
        while (i < trimmed.length) {
            val cp = Character.codePointAt(trimmed, i)
            val charCount = Character.charCount(cp)
            val shouldJoin = current.isNotEmpty() && (
                prevCp == 0x200D ||
                    isEmojiExtender(cp) ||
                    (regionalPairOpen && isRegionalIndicator(cp))
                )
            if (shouldJoin) {
                current.appendCodePoint(cp)
                regionalPairOpen = false
            } else {
                if (current.isNotEmpty()) {
                    val token = current.toString().trim()
                    if (token.isNotEmpty()) clusters.add(token)
                    current.setLength(0)
                }
                current.appendCodePoint(cp)
                regionalPairOpen = isRegionalIndicator(cp)
            }
            prevCp = cp
            i += charCount
        }
        if (current.isNotEmpty()) {
            val token = current.toString().trim()
            if (token.isNotEmpty()) clusters.add(token)
        }
        val chosen = clusters.lastOrNull() ?: return null
        return "$CUSTOM_EMOJI_PREFIX$chosen"
    }

    /**
     * Returns the decoded custom emoji if [iconKey] stores a user-selected emoji,
     * or null when [iconKey] is empty or a legacy Material icon name (e.g. "category").
     */
    private val TEXT_DEFAULT_EMOJI_CODEPOINTS: Set<Int> = setOf(
        0x2601, // ☁ cloud
        0x2640, // ♀ female sign (e.g. 👰‍♀️)
        0x2642, // ♂ male sign (e.g. 💆‍♂️, 🤽‍♂️)
        0x26F0, // ⛰ mountain
        0x1F17F, // 🅿 parking
        0x1F3D6, // 🏖 beach
        0x1F3D8, // 🏘 houses
        0x1F3DB, // 🏛 classical building
        0x1F3DE, // 🏞 national park
        0x1F6CB, // 🛋 couch
        0x1F6E0 // 🛠 hammer and wrench
    )

    private fun ensureColorEmojiPresentation(raw: String): String {
        val cleaned = raw.replace("\u200B", "").replace("\uFEFF", "").trim()
        if (cleaned.isEmpty() || cleaned.endsWith("\uFE0F")) return cleaned
        val lastCp = Character.codePointBefore(cleaned, cleaned.length)
        return if (lastCp in TEXT_DEFAULT_EMOJI_CODEPOINTS) "$cleaned\uFE0F" else cleaned
    }

    fun extractCustomEmoji(iconKey: String?): String? {
        if (iconKey.isNullOrBlank()) return null
        if (iconKey.startsWith(CUSTOM_EMOJI_PREFIX)) {
            return ensureColorEmojiPresentation(iconKey.removePrefix(CUSTOM_EMOJI_PREFIX))
                .takeIf { it.isNotEmpty() }
        }
        // Treat raw non-ASCII glyph strings as custom emojis while ignoring legacy ASCII icon keys
        val hasNonAscii = iconKey.any { it.code > 127 }
        return if (hasNonAscii) ensureColorEmojiPresentation(iconKey).takeIf { it.isNotEmpty() } else null
    }

    private val ICON_SUFFIX_REGEX = Regex("""\(\d+\)$""")

    /**
     * Exact mapping from Cashew bundled category PNG icon stems (e.g. `motor-bike(2).png` -> `motor-bike`)
     * to matching Unicode emojis so imported Cashew PNG categories display faithful icons.
     */
    private val CASHEW_ICON_STEM_TO_EMOJI: Map<String, String> = mapOf(
        "apple" to "🍎",
        "atm-machine" to "🏧",
        "ball" to "⚽",
        "balloons" to "🎈",
        "bank" to "🏦",
        "barber" to "💈",
        "battery-charge" to "🔋",
        "beach-umbrella" to "🏖️",
        "bicycle" to "🚲",
        "bill" to "🧾",
        "bills" to "🧾",
        "boat" to "⛵",
        "book" to "📚",
        "bookshelf" to "📚",
        "bottles" to "🥤",
        "bouquet" to "💐",
        "bowling" to "🎳",
        "box" to "📦",
        "bread" to "🍞",
        "briefcase" to "💼",
        "bubble-tea" to "🧋",
        "burger" to "🍔",
        "bus" to "🚌",
        "cabin" to "🏡",
        "cake" to "🍰",
        "calendar" to "📅",
        "camera" to "📷",
        "candy" to "🍬",
        "car" to "🚗",
        "cat" to "🐱",
        "chicken" to "🍗",
        "church" to "⛪",
        "cinema" to "🎬",
        "clothes" to "👕",
        "coconut-tree" to "🌴",
        "coffee" to "☕",
        "coin" to "🪙",
        "computer" to "💻",
        "cookies" to "🍪",
        "credit-card" to "💳",
        "curry" to "🍛",
        "delivery-truck" to "🚚",
        "dentist" to "🦷",
        "dog" to "🐶",
        "donut" to "🍩",
        "double-bed" to "🛏️",
        "dress" to "👗",
        "electricity" to "⚡",
        "fast-food" to "🍔",
        "fish" to "🐟",
        "flower" to "🌸",
        "food-tray" to "🍽️",
        "fruit" to "🍎",
        "fuel" to "⛽",
        "furniture" to "🛋️",
        "game" to "🎮",
        "gas-station" to "⛽",
        "gift" to "🎁",
        "glasses" to "👓",
        "graduation" to "🎓",
        "groceries" to "🛒",
        "guitar" to "🎸",
        "gym" to "🏋️",
        "haircut" to "💇",
        "headphones" to "🎧",
        "healthcare-and-medical" to "🏥",
        "healthy-food" to "🥗",
        "heart" to "❤️",
        "home" to "🏠",
        "hospital" to "🏥",
        "hotel" to "🏨",
        "house" to "🏠",
        "ice-cream-cup" to "🍨",
        "ice-cream" to "🍨",
        "insurance" to "🛡️",
        "investment" to "📈",
        "jewelry" to "💍",
        "juice" to "🧃",
        "key" to "🔑",
        "laptop" to "💻",
        "laundry" to "🧺",
        "lightning-bolt" to "⚡",
        "loan" to "🤝",
        "luggage" to "🧳",
        "medicine" to "💊",
        "milk" to "🥛",
        "money" to "💵",
        "motor-bike" to "🏍️",
        "motorbike" to "🏍️",
        "movie" to "🎬",
        "multivitamin" to "💊",
        "music" to "🎵",
        "noodles" to "🍜",
        "orange-juice" to "🧃",
        "organic-food" to "🥦",
        "paint" to "🎨",
        "parents" to "👨‍👩‍👧",
        "parking" to "🅿️",
        "paw" to "🐾",
        "phone" to "📱",
        "piggy-bank" to "🐷",
        "pill" to "💊",
        "pizza" to "🍕",
        "plane" to "✈️",
        "plant" to "🪴",
        "popcorn" to "🍿",
        "present" to "🎁",
        "repair" to "🔧",
        "restaurant" to "🍽️",
        "robot" to "🤖",
        "salad" to "🥗",
        "salon" to "💇",
        "school" to "🏫",
        "shirt" to "👕",
        "shoe" to "👟",
        "shopping-bag" to "🛍️",
        "shopping-cart" to "🛒",
        "shopping" to "🛍️",
        "smartphone" to "📱",
        "sneakers" to "👟",
        "socket" to "🔌",
        "sofa" to "🛋️",
        "soup" to "🍲",
        "spa" to "💆",
        "sports" to "⚽",
        "star" to "⭐",
        "steak" to "🥩",
        "stethoscope" to "🩺",
        "subway" to "🚇",
        "sushi" to "🍣",
        "tax" to "📑",
        "taxi" to "🚕",
        "tea" to "🫖",
        "teddy-bear" to "🧸",
        "television" to "📺",
        "temple" to "🛕",
        "ticket" to "🎟️",
        "tickets" to "🎟️",
        "toiletries" to "🧴",
        "tools" to "🔧",
        "tooth" to "🦷",
        "train" to "🚆",
        "trash" to "🗑️",
        "travel" to "✈️",
        "tree" to "🌳",
        "trophy" to "🏆",
        "truck" to "🚚",
        "tv" to "📺",
        "umbrella" to "☂️",
        "vegetable" to "🥦",
        "vegetables" to "🥦",
        "vision" to "👓",
        "wallet" to "👛",
        "watch" to "⌚",
        "water-bottle" to "💧",
        "water" to "💧",
        "wifi" to "📶",
        "wine" to "🍷",
        "wrench" to "🔧"
    )

    /**
     * Resolves a Cashew PNG icon filename stored in [CategoryEntity.iconKey]
     * (such as `motor-bike(2).png` or `multivitamin.png`) to its corresponding emoji.
     * Returns null for generic placeholders (`category`, `image.png`, etc.).
     */
    fun iconNameToEmoji(iconKey: String?): String? {
        if (iconKey.isNullOrBlank()) return null
        val lower = iconKey.trim().lowercase()
        if (lower == "category" || lower == "image.png" || lower == "image") return null
        val stem = lower
            .substringAfterLast('/')
            .removeSuffix(".png")
            .removeSuffix(".svg")
            .removeSuffix(".webp")
            .replace(ICON_SUFFIX_REGEX, "")
            .trim()
        if (stem.isEmpty()) return null
        CASHEW_ICON_STEM_TO_EMOJI[stem]?.let { return it }
        return matchLabel(stem.replace('-', ' ').replace('_', ' '))
    }

    private fun matchLabel(label: String): String? {
        val tokens = label.lowercase().split(TOKEN_SPLIT).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return null
        val tokenSet = tokens.toSet()
        val normalized = tokens.joinToString(" ")

        fun hasWord(vararg words: String): Boolean = words.any { it in tokenSet }
        fun hasPhrase(vararg phrases: String): Boolean = phrases.any { p ->
            normalized == p || normalized.contains(" $p ") || normalized.startsWith("$p ") || normalized.endsWith(" $p")
        }
        fun hasPrefix(vararg prefixes: String): Boolean = prefixes.any { pref ->
            tokens.any { it.startsWith(pref) }
        }

        return when {
            // Snacks, street food, sweets & beverages checked BEFORE generic food
            hasPhrase("street food", "quick bites", "fast food") ||
                hasWord("snack", "snacks", "chips", "samosa", "chat", "chaat", "popcorn", "namkeen") -> "🍿"
            hasPhrase("ice cream") ||
                hasWord("sweet", "sweets", "mithai", "cake", "pastry", "dessert", "desserts", "kulfi", "chocolate", "chocolates", "bakery", "brownie") -> "🍨"
            hasWord("tea", "chai", "coffee", "cafe", "starbucks", "espresso", "latte") -> "☕"
            hasPhrase("cool drink", "cool drinks", "soft drink", "drinking water") ||
                hasWord("juice", "juices", "beverage", "beverages", "drink", "drinks", "cola", "coke", "pepsi", "soda", "milkshake", "lassi", "water") -> "🥤"
            hasWord("chicken", "kfc", "shawarma", "meat", "mutton", "fish", "seafood") ||
                hasPhrase("non veg") -> "🍗"

            // Generic meals & food
            hasWord("food", "dining", "lunch", "dinner", "breakfast", "meal", "meals", "tiffin", "mess", "swiggy", "zomato", "hotel", "canteen") ||
                hasPrefix("biryan", "briyan", "restaur") -> "🍽️"

            // Personal care & grooming (before vehicle so "care" never hits "car")
            hasPhrase("personal care", "self care", "skin care", "hair care") ||
                hasWord("grooming", "salon", "haircut", "barber", "cosmetics", "shampoo", "soap", "skincare", "spa", "hygiene") -> "🧴"

            // Vehicle, fuel & transit
            hasWord("fuel", "petrol", "diesel", "gas", "mileage") -> "⛽"
            hasWord("bike", "scooter", "motorcycle", "two", "wheeler") && hasWord("bike", "scooter", "motorcycle", "service", "repair") -> "🏍️"
            hasWord("car", "auto", "cab", "uber", "ola", "rapido", "taxi", "transport", "transit", "commute", "vehicle", "parking", "toll", "fastag") -> "🚗"
            hasWord("train", "rail", "irctc", "metro") -> "🚆"
            hasWord("flight", "airline", "airport", "indigo", "air") && hasWord("flight", "airline", "airport", "indigo") -> "✈️"
            hasWord("bus", "travel", "trip", "tour", "vacation") -> "🚌"

            // Groceries & household
            hasWord("grocery", "groceries", "supermarket", "provisions", "vegetables", "fruits", "milk", "kirana", "zepto", "blinkit", "instamart", "essentials") ||
                hasPrefix("grocer") -> "🛒"

            // Housing, rent & utilities
            hasWord("rent", "house", "housing", "home", "pg", "hostel", "apartment", "flat", "maintenance") -> "🏠"
            hasWord("bill", "bills", "electricity", "eb", "tneb", "power", "utility", "utilities", "broadband", "wifi", "internet", "fiber", "recharge", "mobile", "postpaid", "prepaid", "dth") ||
                hasPrefix("electr") -> "💡"

            // Shopping & fashion
            hasWord("shopping", "shop", "clothes", "clothing", "fashion", "apparel", "shoes", "footwear", "amazon", "flipkart", "myntra", "accessories") -> "🛍️"
            hasWord("electronics", "gadget", "gadgets", "laptop", "phone", "computer", "tech", "software", "hardware") -> "💻"

            // Health & medical
            hasWord("health", "healthcare", "medical", "medicine", "medicines", "doctor", "hospital", "clinic", "dental", "lab", "checkup", "gym", "fitness") ||
                hasPrefix("pharm") -> "🏥"

            // Entertainment & subscriptions
            hasWord("entertainment", "movie", "movies", "cinema", "netflix", "spotify", "prime", "hotstar", "youtube", "game", "games", "gaming", "fun", "ott") ||
                hasPrefix("subscrip") -> "🎬"

            // Education
            hasWord("education", "course", "courses", "book", "books", "tuition", "college", "school", "exam", "study", "udemy", "coursera") -> "📚"

            // Family, gifts & donations
            hasWord("family", "parents", "mom", "dad", "kids", "children", "baby") -> "👨‍👩‍👧"
            hasWord("gift", "gifts", "donation", "charity", "temple", "wedding", "birthday") -> "🎁"

            // Finance, salary, business & investments
            hasWord("salary", "payroll", "stipend", "wages", "bonus", "income") -> "💼"
            hasWord("business", "shop", "sales", "revenue", "client", "freelance", "profit", "inventory", "stock", "wholesale", "kulfi") -> "🏪"
            hasWord("investment", "investments", "sip", "mutual", "fund", "funds", "stocks", "equity", "fd", "rd", "ppf", "nps", "gold", "crypto", "savings", "saving") -> "📈"
            hasWord("emi", "loan", "debt", "credit", "card", "bank", "fee", "fees", "tax", "taxes", "insurance", "interest", "fine", "penalty") -> "🏦"
            hasWord("transfer", "wallet", "atm", "cash", "withdrawal") -> "🔄"
            else -> null
        }
    }

    fun emojiFor(
        name: String,
        parentName: String? = null,
        isIncome: Boolean = false,
        iconKey: String? = null
    ): String {
        CategoryIconPack.fallbackEmojiForIconKey(iconKey)?.let { return it }
        extractCustomEmoji(iconKey)?.let { return it }
        iconNameToEmoji(iconKey)?.let { return it }
        matchLabel(name)?.let { return it }
        if (!parentName.isNullOrBlank()) {
            matchLabel(parentName)?.let { return it }
        }
        return if (isIncome) "💰" else "🏷️"
    }

    fun emojiFor(category: CategoryEntity, parentName: String? = null): String =
        emojiFor(
            name = category.name,
            parentName = parentName,
            isIncome = category.isIncome,
            iconKey = category.iconKey
        )
}
