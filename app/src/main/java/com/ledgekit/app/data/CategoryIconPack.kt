package com.ledgekit.app.data

import androidx.annotation.DrawableRes
import com.ledgekit.app.R

data class CategoryPackIcon(
    val id: String,
    val label: String,
    @DrawableRes val drawableRes: Int,
    val fallbackEmoji: String,
    val keywords: List<String>
)

/**
 * Built-in 30-icon illustrated 3D category pack stored via [CategoryEntity.iconKey]
 * using the `pack:<id>` prefix (zero Room schema migration required).
 */
object CategoryIconPack {
    const val PACK_PREFIX = "pack:"

    val ALL_ICONS: List<CategoryPackIcon> = listOf(
        CategoryPackIcon(
            id = "food",
            label = "Food",
            drawableRes = R.drawable.ic_cat_food,
            fallbackEmoji = "🍽️",
            keywords = listOf("food", "dining", "dinner", "lunch", "breakfast", "biryani", "meal", "restaurant", "swiggy", "zomato", "mess", "tiffin")
        ),
        CategoryPackIcon(
            id = "snacks",
            label = "Snacks",
            drawableRes = R.drawable.ic_cat_snacks,
            fallbackEmoji = "🥟",
            keywords = listOf("snack", "samosa", "street", "quick bite", "vada", "chat", "pani", "paani", "bakery", "cake", "sweet", "chocolate", "brownie", "chicken", "kfc", "kaalan", "puttu", "soup", "candy", "vending")
        ),
        CategoryPackIcon(
            id = "coffee",
            label = "Tea & Coffee",
            drawableRes = R.drawable.ic_cat_coffee,
            fallbackEmoji = "☕",
            keywords = listOf("tea", "coffee", "chai", "cafe", "juice", "milkshake", "rosemilk", "badam", "buttermilk", "cool drink", "beverage", "water", "hot choc")
        ),
        CategoryPackIcon(
            id = "groceries",
            label = "Groceries",
            drawableRes = R.drawable.ic_cat_groceries,
            fallbackEmoji = "🛒",
            keywords = listOf("grocer", "fruit", "vegetable", "instamart", "blinkit", "zepto", "bigbasket", "dmart", "daily essential", "supermarket", "provisions", "milk")
        ),
        CategoryPackIcon(
            id = "kulfi",
            label = "Kulfi / Biz",
            drawableRes = R.drawable.ic_cat_kulfi,
            fallbackEmoji = "🍨",
            keywords = listOf("kulfi", "ice cream", "business", "shop", "store", "dessert", "popsicle", "adv", "inventory")
        ),
        CategoryPackIcon(
            id = "hotel",
            label = "Hotel",
            drawableRes = R.drawable.ic_cat_hotel,
            fallbackEmoji = "🏨",
            keywords = listOf("hotel", "stay", "resort", "lodge", "room", "booking", "oyo", "airbnb", "hostel")
        ),
        CategoryPackIcon(
            id = "rent",
            label = "Rent",
            drawableRes = R.drawable.ic_cat_rent,
            fallbackEmoji = "🏠",
            keywords = listOf("rent", "house", "home", "flat", "apartment", "lease", "chennai house", "karur house", "karur home", "chennai home")
        ),
        CategoryPackIcon(
            id = "household",
            label = "Household",
            drawableRes = R.drawable.ic_cat_household,
            fallbackEmoji = "🛋️",
            keywords = listOf("household", "furniture", "decor", "kitchen", "appliance", "bed", "chair", "table", "curtain")
        ),
        CategoryPackIcon(
            id = "bills",
            label = "Bills",
            drawableRes = R.drawable.ic_cat_bills,
            fallbackEmoji = "⚡",
            keywords = listOf("bill", "utilit", "electric", "eb", "recharge", "mobile", "dth", "sundirect", "gas", "cylinder", "water bill", "subscription", "cmrl")
        ),
        CategoryPackIcon(
            id = "wifi",
            label = "Wi-Fi & Cloud",
            drawableRes = R.drawable.ic_cat_wifi,
            fallbackEmoji = "📶",
            keywords = listOf("wifi", "wi-fi", "broadband", "internet", "fiber", "cloud", "google cloud", "storage", "hosting", "domain", "installation")
        ),
        CategoryPackIcon(
            id = "electronics",
            label = "Electronics",
            drawableRes = R.drawable.ic_cat_electronics,
            fallbackEmoji = "💻",
            keywords = listOf("electronic", "laptop", "mobile repair", "tv repair", "repair", "maintenance", "monitor", "gadget", "watch", "phone", "computer", "charger", "accessor")
        ),
        CategoryPackIcon(
            id = "parcel",
            label = "Parcel",
            drawableRes = R.drawable.ic_cat_parcel,
            fallbackEmoji = "📦",
            keywords = listOf("parcel", "courier", "porter", "delivery", "package", "shipping", "post", "cargo", "packers")
        ),
        CategoryPackIcon(
            id = "fuel",
            label = "Fuel",
            drawableRes = R.drawable.ic_cat_fuel,
            fallbackEmoji = "⛽",
            keywords = listOf("fuel", "petrol", "diesel", "gas", "ev", "charging", "vehicle", "car", "waterwash", "tyre", "battery")
        ),
        CategoryPackIcon(
            id = "bike",
            label = "Bike",
            drawableRes = R.drawable.ic_cat_bike,
            fallbackEmoji = "🏍️",
            keywords = listOf("bike", "scooter", "two wheeler", "motorcycle", "helmet", "bike service", "bike accessor")
        ),
        CategoryPackIcon(
            id = "parking",
            label = "Parking",
            drawableRes = R.drawable.ic_cat_parking,
            fallbackEmoji = "🅿️",
            keywords = listOf("parking", "toll", "fastag", "garage", "valet")
        ),
        CategoryPackIcon(
            id = "transport",
            label = "Transport",
            drawableRes = R.drawable.ic_cat_transport,
            fallbackEmoji = "🚆",
            keywords = listOf("transport", "train", "metro", "bus", "auto", "cab", "taxi", "rapido", "uber", "ola", "mtc", "omni", "commute", "local")
        ),
        CategoryPackIcon(
            id = "travel",
            label = "Travel",
            drawableRes = R.drawable.ic_cat_travel,
            fallbackEmoji = "✈️",
            keywords = listOf("travel", "trip", "ooty", "coorg", "pondy", "tada", "tour", "vacation", "holiday", "flight", "ticket", "tourist")
        ),
        CategoryPackIcon(
            id = "work",
            label = "Work",
            drawableRes = R.drawable.ic_cat_work,
            fallbackEmoji = "💼",
            keywords = listOf("work", "office", "job", "freelance", "client", "meeting", "stationery", "cowork")
        ),
        CategoryPackIcon(
            id = "medical",
            label = "Medical",
            drawableRes = R.drawable.ic_cat_medical,
            fallbackEmoji = "🏥",
            keywords = listOf("medical", "hospital", "doctor", "clinic", "eye", "dental", "checkup", "lab", "scan", "health", "consultation", "insurance")
        ),
        CategoryPackIcon(
            id = "medicine",
            label = "Medicine",
            drawableRes = R.drawable.ic_cat_medicine,
            fallbackEmoji = "💊",
            keywords = listOf("medicine", "pharmacy", "tablet", "pill", "hair", "psg", "minoxidil", "prp", "shampoo", "serum", "treatment", "injection", "vitamin")
        ),
        CategoryPackIcon(
            id = "personal_care",
            label = "Personal Care",
            drawableRes = R.drawable.ic_cat_personal_care,
            fallbackEmoji = "💈",
            keywords = listOf("personal care", "haircut", "salon", "barber", "beauty", "self care", "groom", "spa", "skincare", "cosmetic", "massage")
        ),
        CategoryPackIcon(
            id = "shopping",
            label = "Shopping",
            drawableRes = R.drawable.ic_cat_shopping,
            fallbackEmoji = "🛍️",
            keywords = listOf("shopping", "dress", "cloth", "fashion", "shoe", "slipper", "book", "cracker", "amazon", "flipkart", "myntra", "mall")
        ),
        CategoryPackIcon(
            id = "entertainment",
            label = "Entertainment",
            drawableRes = R.drawable.ic_cat_entertainment,
            fallbackEmoji = "🎬",
            keywords = listOf("entertainment", "cinema", "movie", "popcorn", "game", "beach", "concert", "music", "netflix", "spotify", "fun", "play")
        ),
        CategoryPackIcon(
            id = "gifts",
            label = "Gifts",
            drawableRes = R.drawable.ic_cat_gifts,
            fallbackEmoji = "🎁",
            keywords = listOf("gift", "birthday", "marriage", "wedding", "toy", "dry fruit", "anniversary", "celebrat", "party", "festival")
        ),
        CategoryPackIcon(
            id = "income",
            label = "Income",
            drawableRes = R.drawable.ic_cat_income,
            fallbackEmoji = "💵",
            keywords = listOf("income", "salary", "bonus", "dividend", "cashback", "refund", "profit", "earning", "payout", "freelance")
        ),
        CategoryPackIcon(
            id = "investments",
            label = "Investments",
            drawableRes = R.drawable.ic_cat_investments,
            fallbackEmoji = "📈",
            keywords = listOf("invest", "ppf", "post office", "sip", "mutual", "stock", "equity", "gold", "fd", "rd", "nps", "saving", "deposit", "sb")
        ),
        CategoryPackIcon(
            id = "debt",
            label = "Debt & EMI",
            drawableRes = R.drawable.ic_cat_debt,
            fallbackEmoji = "💳",
            keywords = listOf("debt", "emi", "loan", "lent", "borrow", "credit", "interest", "repay", "installment", "card")
        ),
        CategoryPackIcon(
            id = "tax",
            label = "Tax & Fine",
            drawableRes = R.drawable.ic_cat_tax,
            fallbackEmoji = "🧾",
            keywords = listOf("tax", "fine", "penalty", "challan", "gst", "itr", "income tax", "fee", "stamp", "govt")
        ),
        CategoryPackIcon(
            id = "transfer",
            label = "Family",
            drawableRes = R.drawable.ic_cat_transfer,
            fallbackEmoji = "👨‍👩‍👦",
            keywords = listOf("family", "amma", "ammachi", "appa", "mom", "dad", "parent", "transfer", "home send", "allowance", "pocket money")
        ),
        CategoryPackIcon(
            id = "devotional",
            label = "Devotional",
            drawableRes = R.drawable.ic_cat_devotional,
            fallbackEmoji = "🪔",
            keywords = listOf("devotional", "temple", "sabarimala", "pooja", "puja", "church", "mosque", "charity", "donation", "spiritual", "flower")
        )
    )

    private val BY_ID: Map<String, CategoryPackIcon> = ALL_ICONS.associateBy { it.id }

    fun encodePackIcon(id: String?): String? {
        val clean = id?.trim()?.lowercase()?.removePrefix(PACK_PREFIX) ?: return null
        return if (clean in BY_ID) "$PACK_PREFIX$clean" else null
    }

    fun extractPackIconId(iconKey: String?): String? {
        val raw = iconKey?.trim() ?: return null
        if (!raw.startsWith(PACK_PREFIX)) return null
        val id = raw.removePrefix(PACK_PREFIX).trim().lowercase()
        return id.takeIf { it in BY_ID }
    }

    fun findById(id: String?): CategoryPackIcon? =
        id?.trim()?.lowercase()?.removePrefix(PACK_PREFIX)?.let { BY_ID[it] }

    fun findByIconKey(iconKey: String?): CategoryPackIcon? =
        extractPackIconId(iconKey)?.let { BY_ID[it] }

    @DrawableRes
    fun drawableResForIconKey(iconKey: String?): Int? = findByIconKey(iconKey)?.drawableRes

    fun fallbackEmojiForIconKey(iconKey: String?): String? = findByIconKey(iconKey)?.fallbackEmoji

    /**
     * Dynamically scores and ranks the most relevant pack icons for a given category/parent name.
     */
    fun suggestPackIcons(
        categoryName: String,
        parentName: String? = null,
        isIncome: Boolean = false,
        limit: Int = 6
    ): List<CategoryPackIcon> {
        val nameLower = categoryName.trim().lowercase()
        val parentLower = parentName?.trim()?.lowercase().orEmpty()
        if (nameLower.isBlank() && parentLower.isBlank()) {
            return if (isIncome) {
                listOfNotNull(BY_ID["income"], BY_ID["kulfi"], BY_ID["investments"], BY_ID["work"], BY_ID["transfer"], BY_ID["gifts"]).take(limit)
            } else {
                ALL_ICONS.take(limit)
            }
        }

        val scored = ALL_ICONS.map { icon ->
            var score = 0
            if (nameLower.isNotBlank()) {
                if (nameLower == icon.id || nameLower == icon.label.lowercase()) score += 100
                for (kw in icon.keywords) {
                    if (nameLower.contains(kw)) score += 30 + kw.length
                }
            }
            if (parentLower.isNotBlank()) {
                if (parentLower == icon.id || parentLower == icon.label.lowercase()) score += 40
                for (kw in icon.keywords) {
                    if (parentLower.contains(kw)) score += 14 + kw.length / 2
                }
            }
            if (isIncome && icon.id == "income") score += 20
            icon to score
        }

        val matches = scored.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }
        if (matches.size >= limit) return matches.take(limit)
        val remainder = ALL_ICONS.filter { it !in matches }
        return (matches + remainder).take(limit)
    }

    fun bestAutoMatch(
        categoryName: String,
        parentName: String? = null,
        isIncome: Boolean = false
    ): CategoryPackIcon? {
        val nameLower = categoryName.trim().lowercase()
        val parentLower = parentName?.trim()?.lowercase().orEmpty()
        if (nameLower.isBlank() && parentLower.isBlank()) return if (isIncome) BY_ID["income"] else null
        return ALL_ICONS.maxByOrNull { icon ->
            var score = 0
            if (nameLower == icon.id || nameLower == icon.label.lowercase()) score += 100
            for (kw in icon.keywords) {
                if (nameLower.contains(kw)) score += 30 + kw.length
                if (parentLower.isNotBlank() && parentLower.contains(kw)) score += 14 + kw.length / 2
            }
            if (isIncome && icon.id == "income") score += 20
            score
        }?.takeIf { icon ->
            icon.keywords.any { nameLower.contains(it) || (parentLower.isNotBlank() && parentLower.contains(it)) } ||
                nameLower == icon.id || nameLower == icon.label.lowercase() ||
                (isIncome && icon.id == "income")
        }
    }
}
