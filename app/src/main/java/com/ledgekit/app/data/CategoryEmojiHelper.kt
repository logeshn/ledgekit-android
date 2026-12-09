package com.ledgekit.app.data

/**
 * Maps category names to emojis using whole-word tokenization and explicit prefixes.
 * Always evaluates the subcategory name first, falling back to the parent name only
 * when the subcategory has no match.
 */
object CategoryEmojiHelper {
    private val TOKEN_SPLIT = Regex("[^a-z0-9]+")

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

    fun emojiFor(name: String, parentName: String? = null, isIncome: Boolean = false): String {
        matchLabel(name)?.let { return it }
        if (!parentName.isNullOrBlank()) {
            matchLabel(parentName)?.let { return it }
        }
        return if (isIncome) "💰" else "🏷️"
    }
}
