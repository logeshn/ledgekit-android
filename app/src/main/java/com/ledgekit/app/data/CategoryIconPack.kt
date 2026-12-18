package com.ledgekit.app.data

import androidx.annotation.DrawableRes
import com.ledgekit.app.R

data class CategoryPackIcon(
    val id: String,
    val label: String,
    val group: String,
    @DrawableRes val drawableRes: Int,
    val fallbackEmoji: String,
    val keywords: List<String>
)

/**
 * Built-in 100-icon illustrated 3D category pack stored via [CategoryEntity.iconKey]
 * using the `pack:<id>` prefix (zero Room schema migration required).
 */
object CategoryIconPack {
    const val PACK_PREFIX = "pack:"

    private const val G_FOOD = "Food & Drinks"
    private const val G_HOME = "Home & Bills"
    private const val G_TRAVEL = "Vehicles & Travel"
    private const val G_HEALTH = "Health & Care"
    private const val G_SHOP = "Shopping & Fun"
    private const val G_FINANCE = "Finance & Work"
    private const val G_FAMILY = "Family & Culture"

    val PACK_GROUPS: List<String> = listOf(
        "All", G_FOOD, G_HOME, G_TRAVEL, G_HEALTH, G_SHOP, G_FINANCE, G_FAMILY
    )

    private fun ic(
        id: String,
        label: String,
        group: String,
        @DrawableRes res: Int,
        emoji: String,
        vararg kw: String
    ) = CategoryPackIcon(id, label, group, res, emoji, kw.toList())

    val ALL_ICONS: List<CategoryPackIcon> = listOf(
        // Food & Drinks (20)
        ic("food", "Food", G_FOOD, R.drawable.ic_cat_food, "🍽️", "food", "dining", "dinner", "lunch", "breakfast", "biryani", "meal", "restaurant", "swiggy", "zomato", "mess", "tiffin"),
        ic("dosa", "Dosa", G_FOOD, R.drawable.ic_cat_dosa, "🥞", "dosa", "idli", "tiffin", "south indian", "chutney", "sambar", "pongal", "vada", "uttapam"),
        ic("snacks", "Snacks", G_FOOD, R.drawable.ic_cat_snacks, "🥟", "snack", "samosa", "street", "quick bite", "chaat", "pani", "paani", "kaalan", "puttu", "vending", "karur snack"),
        ic("coffee", "Tea & Coffee", G_FOOD, R.drawable.ic_cat_coffee, "☕", "tea", "coffee", "chai", "cafe", "espresso", "latte", "filter coffee", "hot choc"),
        ic("burger", "Burger", G_FOOD, R.drawable.ic_cat_burger, "🍔", "burger", "fries", "fast food", "mcdonald", "kfc", "sandwich", "wrap"),
        ic("pizza", "Pizza", G_FOOD, R.drawable.ic_cat_pizza, "🍕", "pizza", "domino", "italian", "pasta", "cheese"),
        ic("noodles", "Noodles", G_FOOD, R.drawable.ic_cat_noodles, "🍜", "noodle", "ramen", "chinese", "fried rice", "momos", "maggi", "asian"),
        ic("chicken", "Chicken", G_FOOD, R.drawable.ic_cat_chicken, "🍗", "chicken", "kfc", "fried chicken", "chicken 65", "non-veg", "non veg", "meat", "mutton", "grill", "shawarma"),
        ic("seafood", "Seafood", G_FOOD, R.drawable.ic_cat_seafood, "🦐", "fish", "prawn", "seafood", "crab", "shrimp", "mutton"),
        ic("soup", "Soup", G_FOOD, R.drawable.ic_cat_soup, "🥣", "soup", "stew", "broth", "healthy", "salad"),
        ic("cake", "Cake", G_FOOD, R.drawable.ic_cat_cake, "🍰", "cake", "pastry", "cupcake", "birthday cake", "dessert"),
        ic("bakery", "Bakery", G_FOOD, R.drawable.ic_cat_bakery, "🥐", "bakery", "bun", "butter bun", "bread", "croissant", "puff", "biscuit"),
        ic("sweets", "Sweets", G_FOOD, R.drawable.ic_cat_sweets, "🍮", "sweet", "mithai", "laddu", "barfi", "halwa", "gulab", "jalebi", "candy", "groundnut"),
        ic("chocolate", "Chocolate", G_FOOD, R.drawable.ic_cat_chocolate, "🍫", "chocolate", "brownie", "cocoa", "fudge", "truffle"),
        ic("kulfi", "Kulfi / Ice", G_FOOD, R.drawable.ic_cat_kulfi, "🍨", "kulfi", "ice cream", "popsicle", "gelato", "sundae", "business - kulfi", "kulfi business"),
        ic("juice", "Juice & Shake", G_FOOD, R.drawable.ic_cat_juice, "🥤", "juice", "milkshake", "rosemilk", "badam milk", "buttermilk", "lassi", "smoothie", "shake"),
        ic("drinks", "Cool Drinks", G_FOOD, R.drawable.ic_cat_drinks, "🧃", "cool drink", "soda", "cola", "pepsi", "coke", "water", "drinking water", "beverage"),
        ic("fruits", "Fruits", G_FOOD, R.drawable.ic_cat_fruits, "🍎", "fruit", "mango", "apple", "banana", "grape", "orange", "watermelon"),
        ic("vegetables", "Vegetables", G_FOOD, R.drawable.ic_cat_vegetables, "🥦", "vegetable", "veggie", "broccoli", "tomato", "onion", "greens", "organic"),
        ic("dry_fruits", "Dry Fruits", G_FOOD, R.drawable.ic_cat_dry_fruits, "🥜", "dry fruit", "almond", "cashew", "pistachio", "nuts", "raisin", "dates"),

        // Home & Bills (16)
        ic("groceries", "Groceries", G_HOME, R.drawable.ic_cat_groceries, "🛒", "grocer", "instamart", "blinkit", "zepto", "bigbasket", "dmart", "daily essential", "supermarket", "provisions", "kirana"),
        ic("dairy", "Dairy & Milk", G_HOME, R.drawable.ic_cat_dairy, "🥛", "milk", "dairy", "curd", "butter", "ghee", "paneer", "cheese"),
        ic("rent", "Rent & Home", G_HOME, R.drawable.ic_cat_rent, "🏠", "rent", "house", "home", "flat", "apartment", "lease", "chennai house", "karur house", "karur home", "chennai home"),
        ic("household", "Furniture", G_HOME, R.drawable.ic_cat_household, "🛋️", "household", "furniture", "sofa", "chair", "table", "bed", "decor", "curtain", "lamp"),
        ic("bills", "Bills", G_HOME, R.drawable.ic_cat_bills, "⚡", "bill", "utilit", "interest", "tax & fine", "monthly", "due", "invoice"),
        ic("electricity", "Electricity", G_HOME, R.drawable.ic_cat_electricity, "💡", "electric", "eb", "tneb", "power", "current", "bulb", "inverter"),
        ic("water_drop", "Water Bill", G_HOME, R.drawable.ic_cat_water_drop, "💧", "water bill", "water can", "tanker", "plumbing", "tap", "purifier"),
        ic("gas_cylinder", "Gas", G_HOME, R.drawable.ic_cat_gas_cylinder, "🔥", "gas", "cylinder", "lpg", "indane", "hp gas", "bharat gas", "stove"),
        ic("wifi", "Wi-Fi & Cloud", G_HOME, R.drawable.ic_cat_wifi, "📶", "wifi", "wi-fi", "broadband", "internet", "fiber", "cloud", "google cloud", "storage", "installation"),
        ic("mobile_recharge", "Recharge", G_HOME, R.drawable.ic_cat_mobile_recharge, "📱", "recharge", "mobile", "prepaid", "postpaid", "jio", "airtel", "vi", "sim", "data pack"),
        ic("tv", "TV & DTH", G_HOME, R.drawable.ic_cat_tv, "📺", "tv", "sundirect", "dth", "cable", "tataplay", "dish", "television", "tv repair"),
        ic("ac", "AC & Cooling", G_HOME, R.drawable.ic_cat_ac, "❄️", "ac", "air conditioner", "cooler", "fan", "fridge", "refrigerator"),
        ic("laundry", "Laundry", G_HOME, R.drawable.ic_cat_laundry, "🧺", "laundry", "washing", "ironing", "dry clean", "detergent"),
        ic("cleaning", "Cleaning", G_HOME, R.drawable.ic_cat_cleaning, "🧹", "clean", "maid", "housekeeping", "mop", "broom", "hygiene"),
        ic("tools", "Repair", G_HOME, R.drawable.ic_cat_tools, "🛠️", "repair", "maintenance", "service", "plumber", "electrician", "carpenter", "hardware", "tool"),
        ic("construction", "Construction", G_HOME, R.drawable.ic_cat_construction, "🏗️", "construction", "builder", "cement", "brick", "sand", "paint", "renovation", "plot", "interior"),

        // Vehicles & Travel (16)
        ic("fuel", "Fuel", G_TRAVEL, R.drawable.ic_cat_fuel, "⛽", "fuel", "petrol", "diesel", "ev", "charging", "petrol - chennai", "petrol - karur", "vehicle"),
        ic("bike", "Bike", G_TRAVEL, R.drawable.ic_cat_bike, "🏍️", "bike", "scooter", "two wheeler", "motorcycle", "helmet", "bike service", "bike accessor"),
        ic("car", "Car", G_TRAVEL, R.drawable.ic_cat_car, "🚗", "car", "four wheeler", "auto", "sedan", "suv", "driving", "fastag", "toll"),
        ic("car_wash", "Waterwash", G_TRAVEL, R.drawable.ic_cat_car_wash, "🧽", "waterwash", "car wash", "bike wash", "wash", "detailing", "polish"),
        ic("tyre_battery", "Tyre & Battery", G_TRAVEL, R.drawable.ic_cat_tyre_battery, "🔋", "tyre", "tire", "battery", "puncture", "wheel", "alignment", "spare"),
        ic("parking", "Parking", G_TRAVEL, R.drawable.ic_cat_parking, "🅿️", "parking", "car parking", "bike parking", "valet", "garage"),
        ic("transport", "Train & Auto", G_TRAVEL, R.drawable.ic_cat_transport, "🚆", "transport", "train", "local - train", "irctc", "auto", "share auto", "rapido", "commute"),
        ic("metro", "Metro / CMRL", G_TRAVEL, R.drawable.ic_cat_metro, "🚇", "metro", "cmrl", "metro - chennai", "smart card", "subway", "transit card"),
        ic("bus", "Bus", G_TRAVEL, R.drawable.ic_cat_bus, "🚌", "bus", "omni bus", "govt bus", "mtc", "redbus", "volvo", "sleeper"),
        ic("taxi", "Cab & Taxi", G_TRAVEL, R.drawable.ic_cat_taxi, "🚕", "taxi", "cab", "uber", "ola", "auto & cab", "airport cab"),
        ic("flight", "Flight", G_TRAVEL, R.drawable.ic_cat_flight, "✈️", "flight", "airline", "indigo", "airport", "air", "boarding"),
        ic("travel", "Travel & Trip", G_TRAVEL, R.drawable.ic_cat_travel, "🧳", "travel", "trip", "tour", "vacation", "holiday", "luggage", "baggage"),
        ic("hills", "Hill Station", G_TRAVEL, R.drawable.ic_cat_hills, "🏞️", "ooty", "coorg", "kodaikanal", "munnar", "tada", "hills", "trek", "mountain", "nature"),
        ic("beach", "Beach", G_TRAVEL, R.drawable.ic_cat_beach, "🏖️", "beach", "pondy", "pondicherry", "goa", "resort", "coast", "sea"),
        ic("hotel", "Hotel", G_TRAVEL, R.drawable.ic_cat_hotel, "🏨", "hotel", "stay", "lodge", "room", "oyo", "airbnb", "hostel", "pg"),
        ic("tickets", "Tickets", G_TRAVEL, R.drawable.ic_cat_tickets, "🎟️", "ticket", "tourist", "entry", "pass", "zoo", "museum", "park", "show"),

        // Health & Care (8)
        ic("medical", "Medical", G_HEALTH, R.drawable.ic_cat_medical, "🏥", "medical", "hospital", "doctor", "clinic", "checkup", "lab", "scan", "health", "consultation"),
        ic("medicine", "Medicine", G_HEALTH, R.drawable.ic_cat_medicine, "💊", "medicine", "pharmacy", "tablet", "pill", "prp", "injection", "vitamin", "syrup"),
        ic("hair_care", "Hair Care", G_HEALTH, R.drawable.ic_cat_hair_care, "🧴", "hair", "psg", "minoxidil", "shampoo", "serum", "hair treatment", "hair medicine", "dermat"),
        ic("eye_care", "Eye Care", G_HEALTH, R.drawable.ic_cat_eye_care, "👓", "eye", "eye hospital", "optical", "glasses", "lens", "vision", "specs"),
        ic("dental", "Dental", G_HEALTH, R.drawable.ic_cat_dental, "🦷", "dental", "dentist", "tooth", "teeth", "braces"),
        ic("personal_care", "Salon & Care", G_HEALTH, R.drawable.ic_cat_personal_care, "💈", "personal care", "haircut", "salon", "barber", "beauty", "self care", "groom", "skincare"),
        ic("spa", "Spa & Massage", G_HEALTH, R.drawable.ic_cat_spa, "💆‍♂️", "spa", "massage", "massage chair", "relax", "wellness", "therapy"),
        ic("fitness", "Gym & Fitness", G_HEALTH, R.drawable.ic_cat_fitness, "🏋️", "gym", "fitness", "workout", "yoga", "protein", "dumbbell"),

        // Shopping & Fun (15)
        ic("shopping", "Shopping", G_SHOP, R.drawable.ic_cat_shopping, "🛍️", "shopping", "amazon", "flipkart", "myntra", "mall", "store", "online"),
        ic("clothing", "Dress", G_SHOP, R.drawable.ic_cat_clothing, "👕", "dress", "cloth", "shirt", "pant", "jeans", "fashion", "apparel", "tailor", "gift dress"),
        ic("footwear", "Footwear", G_SHOP, R.drawable.ic_cat_footwear, "👟", "shoe", "slipper", "sandal", "footwear", "sneaker", "crocs"),
        ic("watch", "Watch", G_SHOP, R.drawable.ic_cat_watch, "⌚", "watch", "smartwatch", "samsung watch", "watch battery", "strap", "accessor"),
        ic("jewelry", "Jewelry", G_SHOP, R.drawable.ic_cat_jewelry, "💍", "jewelry", "jewel", "ring", "chain", "necklace", "diamond", "silver"),
        ic("electronics", "Gadgets", G_SHOP, R.drawable.ic_cat_electronics, "💻", "electronic", "laptop", "phone", "mobile repair", "laptop repair", "charger", "cable", "gadget"),
        ic("monitor", "PC & Monitor", G_SHOP, R.drawable.ic_cat_monitor, "🖥️", "monitor", "desktop", "keyboard", "mouse", "pc", "desk", "setup"),
        ic("parcel", "Parcel", G_SHOP, R.drawable.ic_cat_parcel, "📦", "parcel", "porter", "courier", "delivery", "package", "shipping", "heavy package"),
        ic("books", "Books", G_SHOP, R.drawable.ic_cat_books, "📚", "book", "novel", "kindle", "magazine", "reading", "library"),
        ic("entertainment", "Cinema", G_SHOP, R.drawable.ic_cat_entertainment, "🎬", "entertainment", "cinema", "movie", "popcorn", "theatre", "pvr", "imax"),
        ic("gaming", "Gaming", G_SHOP, R.drawable.ic_cat_gaming, "🎮", "game", "gaming", "beach game", "playstation", "xbox", "steam", "arcade"),
        ic("music", "Music", G_SHOP, R.drawable.ic_cat_music, "🎧", "music", "spotify", "headphone", "earphone", "concert", "audio"),
        ic("subscription", "Subscriptions", G_SHOP, R.drawable.ic_cat_subscription, "🔁", "subscription", "netflix", "prime", "hotstar", "youtube", "ott", "membership", "plan"),
        ic("photography", "Camera", G_SHOP, R.drawable.ic_cat_photography, "📷", "camera", "photo", "studio", "lens", "print", "album"),
        ic("crackers", "Crackers", G_SHOP, R.drawable.ic_cat_crackers, "🎆", "cracker", "diwali", "firework", "festival", "pongal", "celebration"),

        // Finance & Work (12)
        ic("income", "Income", G_FINANCE, R.drawable.ic_cat_income, "💵", "income", "salary", "bonus", "stipend", "dividend", "cashback", "refund", "payout"),
        ic("investments", "Investments", G_FINANCE, R.drawable.ic_cat_investments, "📈", "invest", "ppf", "post office", "sip", "mutual", "stock", "equity", "nps", "sb"),
        ic("savings", "Savings", G_FINANCE, R.drawable.ic_cat_savings, "🐷", "saving", "piggy", "fd", "rd", "deposit", "emergency fund", "goal"),
        ic("gold", "Gold", G_FINANCE, R.drawable.ic_cat_gold, "🪙", "gold", "bullion", "sovereign", "sgb", "coin", "chit"),
        ic("bank", "Bank & ATM", G_FINANCE, R.drawable.ic_cat_bank, "🏦", "bank", "atm", "withdrawal", "branch", "cheque", "locker", "fee"),
        ic("debt", "Debt & EMI", G_FINANCE, R.drawable.ic_cat_debt, "💳", "debt", "emi", "credit", "card", "installment", "repay", "bajaj"),
        ic("lent", "Lent / Loan", G_FINANCE, R.drawable.ic_cat_lent, "🤝", "lent", "loan", "borrow", "owe", "advance", "friend"),
        ic("insurance", "Insurance", G_FINANCE, R.drawable.ic_cat_insurance, "🛡️", "insurance", "lic", "term", "policy", "premium", "health cover"),
        ic("tax", "Tax & Fine", G_FINANCE, R.drawable.ic_cat_tax, "🧾", "tax", "income tax", "fine", "penalty", "challan", "gst", "itr", "stamp"),
        ic("work", "Work", G_FINANCE, R.drawable.ic_cat_work, "💼", "work", "office", "job", "freelance", "client", "meeting", "cowork"),
        ic("shop", "Business", G_FINANCE, R.drawable.ic_cat_shop, "🏪", "business", "shop", "store", "wholesale", "vendor", "sales", "adv"),
        ic("stationery", "Stationery", G_FINANCE, R.drawable.ic_cat_stationery, "✏️", "stationery", "pen", "notebook", "paper", "xerox", "printout", "office supply"),

        // Family & Culture (13)
        ic("transfer", "Family", G_FAMILY, R.drawable.ic_cat_transfer, "👨‍👩‍👦", "family", "transfer to family", "amma", "ammachi", "appa", "mom", "dad", "parent", "home send"),
        ic("gifts", "Gifts", G_FAMILY, R.drawable.ic_cat_gifts, "🎁", "gift", "present", "return gift", "surprise", "hamper"),
        ic("wedding", "Marriage", G_FAMILY, R.drawable.ic_cat_wedding, "💒", "marriage", "wedding", "engagement", "moi", "anniversary", "reception"),
        ic("birthday", "Birthday", G_FAMILY, R.drawable.ic_cat_birthday, "🎈", "birthday", "party", "balloon", "treat", "celebrat"),
        ic("devotional", "Devotional", G_FAMILY, R.drawable.ic_cat_devotional, "🪔", "devotional", "temple", "sabarimala", "pooja", "puja", "church", "mosque", "spiritual", "flower"),
        ic("charity", "Charity", G_FAMILY, R.drawable.ic_cat_charity, "❤️", "charity", "donation", "ngo", "help", "trust", "orphanage"),
        ic("education", "Education", G_FAMILY, R.drawable.ic_cat_education, "🎓", "education", "college", "school", "tuition", "course", "exam", "udemy", "degree", "fee"),
        ic("toys", "Toys", G_FAMILY, R.drawable.ic_cat_toys, "🧸", "toy", "teddy", "doll", "kids", "lego", "play"),
        ic("baby", "Baby", G_FAMILY, R.drawable.ic_cat_baby, "🍼", "baby", "infant", "diaper", "stroller", "child"),
        ic("pets", "Pets", G_FAMILY, R.drawable.ic_cat_pets, "🐾", "pet", "dog", "cat", "vet", "puppy", "pet food"),
        ic("garden", "Garden", G_FAMILY, R.drawable.ic_cat_garden, "🪴", "garden", "plant", "nursery", "pot", "seed", "flower"),
        ic("sports", "Sports", G_FAMILY, R.drawable.ic_cat_sports, "🏏", "sport", "cricket", "football", "badminton", "turf", "ball", "bat"),
        ic("misc", "Explore / Other", G_FAMILY, R.drawable.ic_cat_misc, "🧭", "explore", "other", "misc", "general", "uncategorized", "initial")
    )

    private val BY_ID: Map<String, CategoryPackIcon> = ALL_ICONS.associateBy { it.id }

    fun iconsInGroup(group: String): List<CategoryPackIcon> =
        if (group == "All") ALL_ICONS else ALL_ICONS.filter { it.group == group }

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
        limit: Int = 8
    ): List<CategoryPackIcon> {
        val nameLower = categoryName.trim().lowercase()
        val parentLower = parentName?.trim()?.lowercase().orEmpty()
        if (nameLower.isBlank() && parentLower.isBlank()) {
            return if (isIncome) {
                listOfNotNull(
                    BY_ID["income"], BY_ID["kulfi"], BY_ID["shop"], BY_ID["investments"],
                    BY_ID["savings"], BY_ID["work"], BY_ID["transfer"], BY_ID["gifts"]
                ).take(limit)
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
