package com.ledgekit.app.data

enum class VaultPlatform(
    val label: String,
    val ordersUrl: String,
    val loginUrl: String,
    val accentHex: Long
) {
    ZOMATO(
        label = "Zomato",
        ordersUrl = "https://www.zomato.com/restaurants",
        loginUrl = "https://www.zomato.com/login",
        accentHex = 0xFFE23744
    ),
    SWIGGY(
        label = "Swiggy",
        ordersUrl = "https://www.swiggy.com/my-account",
        loginUrl = "https://www.swiggy.com/",
        accentHex = 0xFFFC8019
    ),
    INSTAMART(
        label = "Instamart",
        ordersUrl = "https://instamart.in/orders",
        loginUrl = "https://instamart.in/",
        accentHex = 0xFFFB923C
    ),
    ZEPTO(
        label = "Zepto",
        ordersUrl = "https://www.zepto.com/account/orders",
        loginUrl = "https://www.zepto.com/account",
        accentHex = 0xFF8B5CF6
    ),
    BLINKIT(
        label = "Blinkit",
        ordersUrl = "https://blinkit.com/account/orders",
        loginUrl = "https://blinkit.com/account",
        accentHex = 0xFFF8CB46
    ),
    AMAZON(
        label = "Amazon",
        ordersUrl = "https://www.amazon.in/gp/css/order-history",
        loginUrl = "https://www.amazon.in/ap/signin",
        accentHex = 0xFFFF9900
    ),
    FLIPKART(
        label = "Flipkart",
        ordersUrl = "https://www.flipkart.com/account/orders",
        loginUrl = "https://www.flipkart.com/account/login",
        accentHex = 0xFF2874F0
    ),
    BIGBASKET(
        label = "BigBasket",
        ordersUrl = "https://www.bigbasket.com/member/order/",
        loginUrl = "https://www.bigbasket.com/auth/login/",
        accentHex = 0xFF84C225
    ),
    PLUXEE(
        label = "Pluxee",
        ordersUrl = "https://web.zetaapps.in/",
        loginUrl = "https://web.zetaapps.in/",
        accentHex = 0xFF00C4B4
    )
}

data class VaultOrder(
    val id: String,
    val platform: String,
    val restaurant: String,
    val amount: Double,
    val dateMillis: Long,
    val itemsSummary: String,
    val status: String = "Delivered",
    val district: String = "",
    val hasValidDate: Boolean = true,
    val hasTimeComponent: Boolean = true
)

data class VaultMergeResult(
    val allOrders: List<VaultOrder>,
    val newlyAddedCount: Int,
    val updatedCount: Int
)

data class ConsolidatedMatchCandidate(
    val transaction: TransactionEntity,
    val orders: List<VaultOrder>,
    val remainingAmount: Double = 0.0,
    val alreadyLinkedCount: Int = 0
)

data class AutoMatchAction(
    val transaction: TransactionEntity,
    val orders: List<VaultOrder>,
    val isConsolidated: Boolean
)

data class AutoMatchPlan(
    val actions: List<AutoMatchAction>,
    val unmatchedCount: Int
)

internal data class ParsedTimestampResult(
    val millis: Long,
    val hasTime: Boolean
)

internal sealed class CandidateParseResult {
    data object NotAnOrder : CandidateParseResult()
    data class Rejected(val canonicalId: String) : CandidateParseResult()
    data class Accepted(val order: VaultOrder) : CandidateParseResult()
}
