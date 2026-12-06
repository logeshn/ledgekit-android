package com.ledgekit.app.data

object CategoryEmojiHelper {
    private val keywordRules: List<Pair<List<String>, String>> = listOf(
        listOf("food", "meal", "lunch", "dinner", "breakfast", "biryani", "briyani", "restaurant", "dine", "mess", "hotel", "parotta", "dosa", "shawarma") to "🍽️",
        listOf("snack", "fried chicken", "kfc", "popcorn", "shawarma", "burger", "pizza", "ice cream", "juice", "sweet", "kulfi", "vada", "bun", "karam", "cool drinks", "water bottle", "chocolate") to "🍿",
        listOf("tea", "coffee", "chai", "cafe", "latte", "espresso") to "☕",
        listOf("grocer", "vegetable", "fruit", "supermarket", "dmart", "zepto", "blinkit", "instamart", "home", "furniture", "monitor", "appliance") to "🛒",
        listOf("transport", "train", "bus", "omnibus", "redbus", "metro", "mtc", "rapido", "auto", "taxi", "cab", "uber", "ola", "commute") to "🚆",
        listOf("vehicle", "petrol", "fuel", "diesel", "bike", "car", "service", "tyre", "battery", "helmet", "parking", "wash") to "⛽",
        listOf("rent", "housing", "house rent", "lease") to "🏠",
        listOf("bill", "utilit", "electricity", "eb", "recharge", "mobile", "wifi", "fiber", "airfiber", "dth", "sundirect", "tax", "repair") to "⚡",
        listOf("shop", "dress", "cloth", "accessori", "slipper", "shoe", "watch", "emi", "cracker") to "🛍️",
        listOf("entertain", "movie", "cinema", "game", "fun", "outing") to "🎬",
        listOf("medical", "health", "medicine", "hospital", "doctor", "pharmacy", "clinic") to "🏥",
        listOf("hair", "skin", "psg", "prp", "minoxidil", "shampoo", "derma", "personal care", "haircut", "hair cut", "moisturizer", "sunscreen", "toothpaste") to "✨",
        listOf("trip", "travel", "ooty", "coorg", "pondy", "pondicherry", "tada", "vacation", "tour") to "🧳",
        listOf("gift", "bday", "birthday", "anniversary", "present") to "🎁",
        listOf("devotional", "temple", "sabarimala", "palani", "prasadam", "irumudi", "pooja") to "🛕",
        listOf("business", "kulfi business", "franchise", "qr", "stock", "wholesale") to "🍨",
        listOf("invest", "mutual fund", "sip", "stock", "fd", "saving") to "📈",
        listOf("transfer", "family", "amma", "ammachi", "thatha", "father", "mother") to "💸",
        listOf("salary", "income", "profit", "freelance", "bonus", "interest") to "💰"
    )

    fun emojiFor(name: String, parentName: String? = null, isIncome: Boolean = false): String {
        val combined = "${name.lowercase()} ${(parentName ?: "").lowercase()}".trim()
        for ((keywords, emoji) in keywordRules) {
            if (keywords.any { kw -> combined.contains(kw) }) {
                return emoji
            }
        }
        return if (isIncome) "💰" else "🏷️"
    }
}
