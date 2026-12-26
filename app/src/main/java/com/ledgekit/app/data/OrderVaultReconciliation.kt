package com.ledgekit.app.data

import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

data class NoteUpdateCandidate(
    val transaction: TransactionEntity,
    val order: VaultOrder,
    val proposedTitle: String,
    val proposedNote: String
)

internal object OrderVaultReconciliation {
    const val SNACK_MAX_AMOUNT = 250.0
    const val AFTERNOON_DINNER_CUTOFF_MINUTES = 16 * 60 + 30

    private fun isMainMealText(hay: String): Boolean =
        hay.contains("biryani") || hay.contains("briyani") || hay.contains("meals") ||
            hay.contains("parotta") || hay.contains("dosa") || hay.contains("idli") ||
            hay.contains("fried rice") || hay.contains("noodles") || hay.contains("thali") ||
            hay.contains("chapati") || hay.contains("naan")

    fun resolveSmartCategoryId(
        order: VaultOrder,
        categories: List<CategoryEntity>,
        fallbackCategoryId: Long?
    ): Long {
        val expenseCats = categories.filter { !it.isIncome }
        if (expenseCats.isEmpty()) return fallbackCategoryId ?: 1L

        fun findByName(vararg keywords: String, parentName: String? = null): Long? =
            CategoryMatcher.findFirst(keywords, expenseCats, parentHint = parentName)?.id

        val hay = "${order.restaurant} ${order.itemsSummary}".lowercase()
        val plat = order.platform.lowercase()

        fun findSubOrParent(subKeywords: Array<String>, parentName: String, vararg fallbackNames: String): Long? {
            findByName(*subKeywords, parentName = parentName)?.let { return it }
            findByName(*subKeywords)?.let { return it }
            findByName(parentName)?.let { return it }
            if (fallbackNames.isNotEmpty()) findByName(*fallbackNames)?.let { return it }
            return null
        }

        fun resolveMealByTime(): Long? {
            if (!order.hasTimeComponent || !order.hasValidDate) {
                return findByName("Food Delivery", "Food")
            }
            val zdt = Instant.ofEpochMilli(order.dateMillis).atZone(ZoneId.systemDefault())
            val hour = zdt.hour
            val totalMinutes = hour * 60 + zdt.minute
            return when (hour) {
                in 5..10 -> findByName("Breakfast", parentName = "Food") ?: findByName("Breakfast")
                in 11..15 -> findByName("Lunch", parentName = "Food") ?: findByName("Lunch")
                in 16..17 -> if (totalMinutes < AFTERNOON_DINNER_CUTOFF_MINUTES) {
                    findByName("Lunch", parentName = "Food") ?: findByName("Lunch")
                } else {
                    findByName("Dinner", parentName = "Food") ?: findByName("Dinner")
                }
                else -> findByName("Dinner", parentName = "Food") ?: findByName("Dinner")
            } ?: findByName("Food Delivery", "Food")
        }

        if (plat.contains("pluxee")) {
            if (hay.contains("fuel") || hay.contains("petrol") || hay.contains("hpcl") || hay.contains("bpcl") || hay.contains("indian oil")) {
                findByName("Fuel", "Petrol", "Transport")?.let { return it }
            }
            if (hay.contains("instamart") || hay.contains("zepto") || hay.contains("blinkit") || hay.contains("bigbasket") ||
                hay.contains("supermarket") || hay.contains("mart") || hay.contains("grocery") || hay.contains("reliance")
            ) {
                findSubOrParent(arrayOf("Daily Essentials"), "Home & Groceries", "Groceries")?.let { return it }
            }
            resolveMealByTime()?.let { return it }
        }

        if (plat.contains("zepto") || plat.contains("blinkit") || plat.contains("instamart")) {
            if (hay.contains("medicine") || hay.contains("tablet") || hay.contains("pharmacy") || hay.contains("syrup") || hay.contains("bandage")) {
                findSubOrParent(arrayOf("Medicine"), "Medical Expense", "Medical", "Pharmacy")?.let { return it }
            }
            if (hay.contains("shampoo") || hay.contains("toothpaste") || hay.contains("toothbrush") || hay.contains("sunscreen") || hay.contains("face wash") || hay.contains("soap") || hay.contains("deodorant")) {
                findSubOrParent(arrayOf("Self Care"), "Personal Care")?.let { return it }
            }
            if (hay.contains("water bottle") || hay.contains("drinking water") || hay.contains("bisleri") || hay.contains("aquafina") || hay.contains("kinley")) {
                findSubOrParent(arrayOf("Drinking Water"), "Snacks")?.let { return it }
            }
            if (hay.contains("chocolate") || hay.contains("dairy milk") || hay.contains("kitkat") || hay.contains("ferrero") || hay.contains("snickers")) {
                findSubOrParent(arrayOf("Chocolates"), "Shopping", "Ice Cream & Sweets", "Snacks")?.let { return it }
            }
            if (hay.contains("ice cream") || hay.contains("kulfi") || hay.contains("cake") || hay.contains("sweet") || hay.contains("mithai") || hay.contains("brownie")) {
                findSubOrParent(arrayOf("Ice Cream & Sweets", "Sweets"), "Snacks")?.let { return it }
            }
            if (hay.contains("cola") || hay.contains("coke") || hay.contains("pepsi") || hay.contains("sprite") || hay.contains("juice") || hay.contains("frooti") || hay.contains("maaza") || hay.contains("soda") || hay.contains("cool drink")) {
                findSubOrParent(arrayOf("Juices & Beverages"), "Snacks")?.let { return it }
            }
            if (hay.contains("chips") || hay.contains("lays") || hay.contains("kurkure") || hay.contains("biscuit") ||
                hay.contains("cookie") || hay.contains("namkeen") || hay.contains("mixture")
            ) {
                findSubOrParent(arrayOf("Street Food & Quick Bites"), "Snacks")?.let { return it }
            }
            if (hay.contains("coffee") || hay.contains("bru") || hay.contains("nescafe")) {
                findSubOrParent(arrayOf("Coffee"), "Tea & Coffee")?.let { return it }
            }
            if (hay.contains("chai") || Regex("\\btea\\b").containsMatchIn(hay)) {
                findSubOrParent(arrayOf("Tea"), "Tea & Coffee")?.let { return it }
            }
            if (hay.contains("fruit") || hay.contains("vegetable") || hay.contains("tomato") || hay.contains("onion") || hay.contains("banana") || hay.contains("apple") || hay.contains("coriander") || hay.contains("potato")) {
                findSubOrParent(arrayOf("Fruits & Vegetables"), "Home & Groceries")?.let { return it }
            }
            findSubOrParent(arrayOf("Daily Essentials"), "Home & Groceries", "Quick Commerce", "Groceries")?.let { return it }
        }

        // Meal detection comes FIRST so main meals are never misfiled under Snacks or sub-items.
        val isMainMealItem = isMainMealText(hay)
        if (isMainMealItem) {
            resolveMealByTime()?.let { return it }
            return findByName("Food Delivery", "Food") ?: fallbackCategoryId ?: expenseCats.first().id
        }

        if (hay.contains("coffee") || hay.contains("starbucks") || hay.contains("cafe coffee")) {
            findSubOrParent(arrayOf("Coffee"), "Tea & Coffee")?.let { return it }
        }
        if (hay.contains("teabon") || hay.contains("chai") || Regex("\\btea\\b").containsMatchIn(hay)) {
            findSubOrParent(arrayOf("Tea"), "Tea & Coffee")?.let { return it }
        }

        if (hay.contains("sweet") || hay.contains("mithai") || hay.contains("anandhaas") ||
            hay.contains("ice cream") || hay.contains("baskin") || hay.contains("ibaco") ||
            hay.contains("kulfi") || hay.contains("waffle") || hay.contains("cake") ||
            hay.contains("pastry") || hay.contains("brownie") || hay.contains("katli") ||
            hay.contains("gulab jamun") || hay.contains("rasmalai")
        ) {
            findSubOrParent(arrayOf("Ice Cream & Sweets", "Sweets"), "Snacks")?.let { return it }
        }

        if (hay.contains("milkshake") || hay.contains("frozen bottle") || hay.contains("juice") ||
            hay.contains("lassi") || hay.contains("cool drink") || hay.contains("coke") ||
            hay.contains("pepsi") || hay.contains("sprite") || hay.contains("mojito")
        ) {
            findSubOrParent(arrayOf("Juices & Beverages"), "Snacks")?.let { return it }
        }

        if (hay.contains("kfc") || hay.contains("fried chicken") || hay.contains("popcorn chicken") ||
            hay.contains("chicken wings") || hay.contains("hot wings") || hay.contains("nuggets") ||
            hay.contains("chicken strips") || hay.contains("shawarma")
        ) {
            findSubOrParent(arrayOf("Chicken & Non-Veg"), "Snacks")?.let { return it }
        }

        if (!order.hasTimeComponent || !order.hasValidDate) {
            return findByName("Food Delivery", "Food") ?: fallbackCategoryId ?: expenseCats.first().id
        }

        val hour = Instant.ofEpochMilli(order.dateMillis).atZone(ZoneId.systemDefault()).hour
        val mealSub = when (hour) {
            in 5..10 -> findByName("Breakfast", parentName = "Food") ?: findByName("Breakfast")
            in 11..15 -> findByName("Lunch", parentName = "Food") ?: findByName("Lunch")
            in 16..17 -> if (order.amount < SNACK_MAX_AMOUNT) {
                findSubOrParent(arrayOf("Street Food & Quick Bites"), "Snacks") ?: resolveMealByTime()
            } else {
                resolveMealByTime()
            }
            else -> findByName("Dinner", parentName = "Food") ?: findByName("Dinner")
        }
        if (mealSub != null) return mealSub

        return findByName("Food Delivery", "Food") ?: fallbackCategoryId ?: expenseCats.first().id
    }

    fun formatCategoryPath(categoryId: Long, categories: List<CategoryEntity>): String {
        val catMap = categories.associateBy { it.id }
        val c = catMap[categoryId] ?: return "Food"
        val p = c.parentCategoryId?.let { catMap[it] }
        return if (p != null) "${p.name} - ${c.name}" else c.name
    }

    /**
     * Finds existing expense transactions within [windowDays] calendar days of [order.dateMillis].
     * windowDays = 0 means same calendar day (previously broken by 0 * 86_400_000L = 0ms!).
     */
    fun findSameDayExpenseCandidates(
        order: VaultOrder,
        existingTransactions: List<TransactionEntity>,
        windowDays: Int = 1
    ): List<TransactionEntity> {
        if (!order.hasValidDate || order.dateMillis <= 0L) return emptyList()
        val maxDayDist = windowDays.coerceAtLeast(0)
        val orderPaise = Money.toPaise(order.amount)
        return existingTransactions
            .filter { tx ->
                tx.type == TxType.EXPENSE &&
                    tx.dateMillis > 0L &&
                    OrderVaultStore.calendarDayDistance(tx.dateMillis, order.dateMillis) <= maxDayDist
            }
            .sortedBy { tx -> abs(tx.effectiveAmountPaise - orderPaise) }
    }

    fun buildCleanLedgerTitle(
        order: VaultOrder,
        resolvedCategoryName: String?,
        formattedCategoryPath: String? = null
    ): String {
        val dist = OrderVaultJsonParser.inferDistrict(order).takeIf { it != "Other / Unspecified" }
        val rawSub = resolvedCategoryName?.trim()?.takeIf { it.isNotBlank() }
            ?: formattedCategoryPath?.substringAfterLast(" - ")?.trim()?.takeIf { it.isNotBlank() }
            ?: "Dinner"
        val lower = rawSub.lowercase()
        val hay = "${order.restaurant} ${order.itemsSummary}".lowercase()

        // Derive prefix from the resolved category; if only parent "Food" / "Food Delivery" was passed,
        // infer Breakfast/Lunch/Dinner using the meal cutoff (never "Snacks" for Food).
        val effectiveLabel = if (lower == "food" || lower == "food delivery") {
            if (order.hasTimeComponent && order.hasValidDate) {
                val zdt = Instant.ofEpochMilli(order.dateMillis).atZone(ZoneId.systemDefault())
                val hour = zdt.hour
                val totalMin = hour * 60 + zdt.minute
                when (hour) {
                    in 5..10 -> "Breakfast"
                    in 11..15 -> "Lunch"
                    in 16..17 -> if (totalMin < AFTERNOON_DINNER_CUTOFF_MINUTES) "Lunch" else "Dinner"
                    else -> "Dinner"
                }
            } else "Dinner"
        } else rawSub
        val effLower = effectiveLabel.lowercase()

        return when {
            effLower in setOf("breakfast", "lunch", "dinner", "tea", "coffee") -> {
                if (dist != null) "$effectiveLabel - $dist Online Order" else "$effectiveLabel - Online Order"
            }
            effLower == "snacks" || effLower.contains("street food") || effLower.contains("quick bites") -> {
                if (dist != null) "Snacks - $dist Online Order" else "Snacks - Online Order"
            }
            effLower.contains("ice cream") || effLower.contains("sweets") -> {
                when {
                    hay.contains("kulfi") -> "Snacks - Kulfi Online Order"
                    hay.contains("ice cream") || hay.contains("baskin") || hay.contains("ibaco") -> "Ice cream - Online Order"
                    else -> "Sweets - Online Order"
                }
            }
            effLower.contains("chicken") || effLower.contains("non-veg") -> {
                when {
                    hay.contains("kfc") -> "KFC - Online Order"
                    hay.contains("fried chicken") -> "Fried chicken - Online Order"
                    dist != null -> "Snacks - $dist Online Order"
                    else -> "Snacks - Online Order"
                }
            }
            effLower.contains("juice") || effLower.contains("beverage") -> {
                when {
                    hay.contains("coke") || hay.contains("pepsi") || hay.contains("sprite") || hay.contains("cola") || hay.contains("cool drink") ->
                        "Cool Drinks - Online Order"
                    dist != null -> "Juice - $dist Online Order"
                    else -> "Juice - Online Order"
                }
            }
            effLower.contains("daily essentials") || effLower.contains("groceries") || effLower.contains("quick commerce") -> {
                if (dist != null) "Groceries - $dist Online Order" else "Groceries - Online Order"
            }
            else -> "$effectiveLabel - Online Order"
        }
    }

    fun buildCleanLedgerNote(order: VaultOrder): String {
        val dist = OrderVaultJsonParser.inferDistrict(order)
        val parts = mutableListOf(order.platform)
        if (order.restaurant.isNotBlank() && !order.restaurant.equals(order.platform, ignoreCase = true)) {
            parts.add(order.restaurant)
        }
        if (dist != "Other / Unspecified") {
            parts.add(dist)
        }
        if (order.itemsSummary.isNotBlank()) {
            parts.add("Items: ${order.itemsSummary}")
        }
        return parts.joinToString(" | ")
    }

    /**
     * Merges one or more [VaultOrder] rich notes into an existing transaction note.
     * Preserves any manual (non-pipe) note and appends additional order notes with " ; "
     * instead of overwriting previously merged orders on a consolidated transaction.
     */
    fun isSmsOrAutoImportNote(note: String): Boolean {
        val n = note.trim()
        if (n.isEmpty()) return false
        val lower = n.lowercase()
        return lower.startsWith("imported from ") ||
            (lower.contains("account:") && (lower.contains("spent from ") || lower.contains("debited for ") || lower.contains("ref:")))
    }

    fun buildMergedLedgerNote(existingNote: String, orders: List<VaultOrder>): String {
        val newNotes = orders
            .map { buildCleanLedgerNote(it).trim() }
            .filter { it.isNotBlank() }
            .distinct()
        if (newNotes.isEmpty()) return existingNote.trim()

        val trimmedExisting = existingNote.trim()
        val existingTags = TransactionTagEngine.extractTags(trimmedExisting)
        fun appendPreservedTags(base: String): String {
            if (existingTags.isEmpty()) return base
            val missingTags = existingTags.filterNot { tag ->
                base.contains("#$tag", ignoreCase = true)
            }
            return if (missingTags.isEmpty()) base else "$base ${missingTags.joinToString(" ") { "#$it" }}"
        }

        if (trimmedExisting.isBlank() || isSmsOrAutoImportNote(trimmedExisting)) {
            return appendPreservedTags(newNotes.joinToString(" ; "))
        }
        if (!trimmedExisting.contains("|")) {
            return "${newNotes.joinToString(" ; ")} ($trimmedExisting)"
        }

        val existingParts = trimmedExisting
            .split(" ; ")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toMutableList()
        for (note in newNotes) {
            val alreadyPresent = existingParts.any { part ->
                part.equals(note, ignoreCase = true) || part.startsWith("$note (", ignoreCase = true)
            }
            if (!alreadyPresent) {
                existingParts.add(note)
            }
        }
        return existingParts.joinToString(" ; ")
    }

    /**
     * Finds consolidated-transaction match suggestions for [order] in the Action Required UI:
     * 1) Partially-merged transactions whose remaining unmatched balance equals [order.amount].
     * 2) Unmerged transactions whose amount equals [order.amount] + another unmatched peer order
     *    on the same/adjacent day.
     */
    fun findConsolidatedMatchesForOrder(
        order: VaultOrder,
        peerUnmatchedOrders: List<VaultOrder>,
        allVaultOrders: List<VaultOrder>,
        existingTransactions: List<TransactionEntity>,
        windowDays: Int = 1
    ): List<ConsolidatedMatchCandidate> {
        if (!order.hasValidDate || order.dateMillis <= 0L) return emptyList()
        val maxDayDist = windowDays.coerceAtLeast(0)
        val orderCanon = OrderVaultStore.canonicalOrderId(order.id)
        val vaultByCanon = allVaultOrders.associateBy { OrderVaultStore.canonicalOrderId(it.id) }
        val results = mutableListOf<ConsolidatedMatchCandidate>()
        val seenTxIds = mutableSetOf<Long>()

        val nearbyExpenses = existingTransactions.filter { tx ->
            tx.type == TxType.EXPENSE &&
                tx.dateMillis > 0L &&
                OrderVaultStore.calendarDayDistance(tx.dateMillis, order.dateMillis) <= maxDayDist
        }

        // 1. Check partially-merged transactions whose remaining amount matches this order
        for (tx in nearbyExpenses) {
            val linkedIds = OrderVaultStore.parseSourceOrderIds(tx.sourceOrderId)
            if (linkedIds.isEmpty() || (orderCanon.isNotBlank() && orderCanon in linkedIds)) continue
            val linkedOrders = linkedIds.mapNotNull { vaultByCanon[it] }
            if (linkedOrders.size != linkedIds.size) continue
            val linkedSumPaise = linkedOrders.sumOf { Money.toPaise(it.amount) }
            val remainingPaise = tx.effectiveAmountPaise - linkedSumPaise
            val orderPaise = Money.toPaise(order.amount)
            val tolPaise = 150L * (linkedIds.size + 1)
            val remaining = Money.fromPaise(remainingPaise)
            if (remainingPaise > 150L && abs(orderPaise - remainingPaise) <= tolPaise) {
                seenTxIds.add(tx.id)
                results.add(
                    ConsolidatedMatchCandidate(
                        transaction = tx,
                        orders = listOf(order),
                        remainingAmount = remaining,
                        alreadyLinkedCount = linkedIds.size
                    )
                )
            }
        }

        // 2. Check unmerged transactions whose amount matches order + a peer unmatched order
        val validPeers = peerUnmatchedOrders.filter { peer ->
            peer.hasValidDate &&
                peer.dateMillis > 0L &&
                !OrderVaultStatusClassifier.isOrderCancelledOrFailed(peer) &&
                OrderVaultStore.canonicalOrderId(peer.id) != orderCanon &&
                OrderVaultStore.calendarDayDistance(peer.dateMillis, order.dateMillis) <= maxDayDist
        }
        if (validPeers.isNotEmpty()) {
            val orderPaise = Money.toPaise(order.amount)
            for (tx in nearbyExpenses) {
                if (tx.id in seenTxIds || !!OrderVaultStore.hasOrderVaultLink(tx.sourceOrderId)) continue
                val txPaise = tx.effectiveAmountPaise
                if (txPaise <= orderPaise + 150L) continue
                val bestPeer = validPeers
                    .filter { peer ->
                        OrderVaultStore.calendarDayDistance(tx.dateMillis, peer.dateMillis) <= maxDayDist &&
                            abs((orderPaise + Money.toPaise(peer.amount)) - txPaise) <= 300L
                    }
                    .minByOrNull { peer -> abs((orderPaise + Money.toPaise(peer.amount)) - txPaise) }
                if (bestPeer != null) {
                    seenTxIds.add(tx.id)
                    results.add(
                        ConsolidatedMatchCandidate(
                            transaction = tx,
                            orders = listOf(order, bestPeer),
                            remainingAmount = 0.0,
                            alreadyLinkedCount = 0
                        )
                    )
                }
            }
        }

        return results.sortedBy { cand ->
            val targetPaise = if (cand.alreadyLinkedCount > 0) Money.toPaise(cand.remainingAmount) else cand.transaction.effectiveAmountPaise
            abs(cand.orders.sumOf { Money.toPaise(it.amount) } - targetPaise)
        }
    }

    /**
     * Pure planner for Auto-Match reconciliation:
     * - Pass 1: Exact 1-to-1 same-day match (within ₹1.50).
     * - Pass 2: Complete partially-merged consolidated transactions whose remaining balance matches a same-day order.
     * - Pass 3: Match unambiguous pairs (2 orders) or triples (3 orders) on the same calendar day whose sum
     *           matches an unmerged same-day expense transaction.
     */
    fun planAutoMatchReconciliation(
        unmatchedOrders: List<VaultOrder>,
        allVaultOrders: List<VaultOrder>,
        allTransactions: List<TransactionEntity>
    ): AutoMatchPlan {
        val existingSourceIds = allTransactions
            .flatMap { OrderVaultStore.parseSourceOrderIds(it.sourceOrderId) }
            .toMutableSet()
        val claimedTxIds = mutableSetOf<Long>()
        val matchedOrderCanons = mutableSetOf<String>()
        val actions = mutableListOf<AutoMatchAction>()

        var invalidDateCount = 0
        val candidates = mutableListOf<VaultOrder>()
        val seenInputCanons = mutableSetOf<String>()
        for (o in unmatchedOrders) {
            if (OrderVaultStatusClassifier.isOrderCancelledOrFailed(o)) continue
            val canonId = OrderVaultStore.canonicalOrderId(o.id)
            if (canonId.isNotBlank() && (canonId in existingSourceIds || !seenInputCanons.add(canonId))) continue
            if (!o.hasValidDate || o.dateMillis <= 0L) {
                invalidDateCount++
                continue
            }
            candidates.add(o)
        }

        fun txMatchesOrderHint(tx: TransactionEntity, o: VaultOrder): Boolean {
            val hay = "${tx.title} ${tx.note}".lowercase()
            val platLow = o.platform.lowercase().trim()
            val platTokens = when {
                platLow.contains("instamart") -> listOf("instamart", "swiggy", "bundl")
                platLow.contains("zomato") -> listOf("zomato", "eternal")
                platLow.contains("swiggy") -> listOf("swiggy", "bundl")
                platLow.isNotBlank() -> listOf(platLow)
                else -> emptyList()
            }
            if (platTokens.any { hay.contains(it) }) return true
            val restTokens = o.restaurant.lowercase().trim().split(Regex("[^a-z0-9]+")).filter {
                it.length >= 4 && it !in setOf("swiggy", "zomato", "zepto", "blinkit", "instamart", "food", "restaurant", "mess", "hotel")
            }
            if (restTokens.any { hay.contains(it) }) return true
            return hay.contains("online order") || hay.contains("food") || hay.contains("dinner") ||
                hay.contains("lunch") || hay.contains("breakfast") || hay.contains("snacks")
        }

        // Pass 1a: Exact 1-to-1 same-day match (with platform/food tie-breaker if multiple same-amount txs exist)
        for (o in candidates) {
            val canonId = OrderVaultStore.canonicalOrderId(o.id)
            val exactMatches = findSameDayExpenseCandidates(o, allTransactions, windowDays = 0)
                .filter { tx ->
                    tx.id !in claimedTxIds &&
                        !OrderVaultStore.hasOrderVaultLink(tx.sourceOrderId) &&
                        abs(tx.effectiveAmountPaise - Money.toPaise(o.amount)) <= 150L
                }
            val chosen = when {
                exactMatches.size == 1 -> exactMatches.first()
                exactMatches.size > 1 -> {
                    val hinted = exactMatches.filter { txMatchesOrderHint(it, o) }
                    if (hinted.size == 1) hinted.first() else null
                }
                else -> null
            }
            if (chosen != null) {
                claimedTxIds.add(chosen.id)
                if (canonId.isNotBlank()) {
                    existingSourceIds.add(canonId)
                    matchedOrderCanons.add(canonId)
                }
                actions.add(AutoMatchAction(transaction = chosen, orders = listOf(o), isConsolidated = false))
            }
        }

        // Pass 1b: Adjacent-day (+/- 1 day) 1-to-1 match for late-night / next-day logged orders
        for (o in candidates) {
            val canonId = OrderVaultStore.canonicalOrderId(o.id)
            if (canonId.isNotBlank() && canonId in matchedOrderCanons) continue
            val adjMatches = findSameDayExpenseCandidates(o, allTransactions, windowDays = 1)
                .filter { tx ->
                    tx.id !in claimedTxIds &&
                        !OrderVaultStore.hasOrderVaultLink(tx.sourceOrderId) &&
                        abs(tx.effectiveAmountPaise - Money.toPaise(o.amount)) <= 150L
                }
            val chosen = when {
                adjMatches.size == 1 -> {
                    val onlyTx = adjMatches.first()
                    val competingOrders = candidates.count { other ->
                        val oc = OrderVaultStore.canonicalOrderId(other.id)
                        oc !in matchedOrderCanons && abs(other.amount - onlyTx.amount) <= 1.50 &&
                            OrderVaultStore.calendarDayDistance(other.dateMillis, onlyTx.dateMillis) <= 1
                    }
                    if (competingOrders == 1 || txMatchesOrderHint(onlyTx, o)) onlyTx else null
                }
                adjMatches.size > 1 -> {
                    val hinted = adjMatches.filter { txMatchesOrderHint(it, o) }
                    if (hinted.size == 1) hinted.first() else null
                }
                else -> null
            }
            if (chosen != null) {
                claimedTxIds.add(chosen.id)
                if (canonId.isNotBlank()) {
                    existingSourceIds.add(canonId)
                    matchedOrderCanons.add(canonId)
                }
                actions.add(AutoMatchAction(transaction = chosen, orders = listOf(o), isConsolidated = false))
            }
        }

        // Pass 2: Complete partially-merged consolidated transactions on the same day
        val vaultByCanon = (allVaultOrders + candidates).associateBy { OrderVaultStore.canonicalOrderId(it.id) }
        val remainingAfterPass1 = candidates.filter { OrderVaultStore.canonicalOrderId(it.id) !in matchedOrderCanons }
        for (o in remainingAfterPass1) {
            val canonId = OrderVaultStore.canonicalOrderId(o.id)
            val partialMatches = findSameDayExpenseCandidates(o, allTransactions, windowDays = 0)
                .filter { tx ->
                    if (tx.id in claimedTxIds) return@filter false
                    val linkedIds = OrderVaultStore.parseSourceOrderIds(tx.sourceOrderId)
                    if (linkedIds.isEmpty() || (canonId.isNotBlank() && canonId in linkedIds)) return@filter false
                    val linkedOrders = linkedIds.mapNotNull { vaultByCanon[it] }
                    if (linkedOrders.size != linkedIds.size) return@filter false
                    val remaining = Money.fromPaise(Money.toPaise(tx.amount) - linkedOrders.sumOf { Money.toPaise(it.amount) })
                    val tol = 1.50 * (linkedIds.size + 1)
                    remaining > 1.50 && abs(o.amount - remaining) <= tol
                }
            if (partialMatches.size == 1) {
                val target = partialMatches.first()
                claimedTxIds.add(target.id)
                if (canonId.isNotBlank()) {
                    existingSourceIds.add(canonId)
                    matchedOrderCanons.add(canonId)
                }
                actions.add(AutoMatchAction(transaction = target, orders = listOf(o), isConsolidated = true))
            }
        }

        // Pass 3: Match unambiguous 2-order or 3-order same-day sums into an unmerged consolidated expense
        val remainingByDay = candidates
            .filter { OrderVaultStore.canonicalOrderId(it.id) !in matchedOrderCanons }
            .groupBy { OrderVaultStore.dayIndex(it.dateMillis) }

        val expensesByDay = allTransactions
            .filter { it.type == TxType.EXPENSE && it.dateMillis > 0L && !OrderVaultStore.hasOrderVaultLink(it.sourceOrderId) }
            .groupBy { OrderVaultStore.dayIndex(it.dateMillis) }

        for ((dayIdx, dayOrders) in remainingByDay) {
            if (dayOrders.size < 2) continue
            val dayTxs = expensesByDay[dayIdx].orEmpty().filter { it.id !in claimedTxIds }
            if (dayTxs.isEmpty()) continue

            val pool = dayOrders.toMutableList()
            for (tx in dayTxs) {
                if (tx.id in claimedTxIds || pool.size < 2) continue

                // Try pairs first (2 orders -> 1 tx)
                val pairTol = 3.00
                val matchingPairs = mutableListOf<List<VaultOrder>>()
                for (i in 0 until pool.size) {
                    for (j in i + 1 until pool.size) {
                        val a = pool[i]
                        val b = pool[j]
                        if (abs((a.amount + b.amount) - tx.amount) <= pairTol) {
                            matchingPairs.add(listOf(a, b))
                        }
                    }
                }
                if (matchingPairs.size == 1) {
                    val competingTxs = dayTxs.count { other ->
                        other.id !in claimedTxIds && abs(other.amount - tx.amount) <= pairTol
                    }
                    if (competingTxs == 1) {
                        val chosen = matchingPairs.first()
                        claimedTxIds.add(tx.id)
                        pool.removeAll(chosen)
                        chosen.forEach { ord ->
                            val c = OrderVaultStore.canonicalOrderId(ord.id)
                            if (c.isNotBlank()) {
                                existingSourceIds.add(c)
                                matchedOrderCanons.add(c)
                            }
                        }
                        actions.add(AutoMatchAction(transaction = tx, orders = chosen, isConsolidated = true))
                        continue
                    }
                }

                // Fallback: try triples (3 orders -> 1 tx) if no pair matched
                if (matchingPairs.isEmpty() && pool.size >= 3) {
                    val tripleTol = 4.50
                    val matchingTriples = mutableListOf<List<VaultOrder>>()
                    for (i in 0 until pool.size) {
                        for (j in i + 1 until pool.size) {
                            for (k in j + 1 until pool.size) {
                                val a = pool[i]
                                val b = pool[j]
                                val c = pool[k]
                                if (abs((a.amount + b.amount + c.amount) - tx.amount) <= tripleTol) {
                                    matchingTriples.add(listOf(a, b, c))
                                }
                            }
                        }
                    }
                    if (matchingTriples.size == 1) {
                        val competingTxs = dayTxs.count { other ->
                            other.id !in claimedTxIds && abs(other.amount - tx.amount) <= tripleTol
                        }
                        if (competingTxs == 1) {
                            val chosen = matchingTriples.first()
                            claimedTxIds.add(tx.id)
                            pool.removeAll(chosen)
                            chosen.forEach { ord ->
                                val c = OrderVaultStore.canonicalOrderId(ord.id)
                                if (c.isNotBlank()) {
                                    existingSourceIds.add(c)
                                    matchedOrderCanons.add(c)
                                }
                            }
                            actions.add(AutoMatchAction(transaction = tx, orders = chosen, isConsolidated = true))
                        }
                    }
                }
            }
        }

        val remainingUnmatched = candidates.count { OrderVaultStore.canonicalOrderId(it.id) !in matchedOrderCanons }
        return AutoMatchPlan(actions = actions, unmatchedCount = invalidDateCount + remainingUnmatched)
    }

    fun isOrderVaultSyncedTx(tx: TransactionEntity): Boolean {
        if (!!OrderVaultStore.hasOrderVaultLink(tx.sourceOrderId)) return true
        val t = tx.title.trim()
        val n = tx.note.trim()
        val suffixes = listOf("(Zomato)", "(Swiggy)", "(Swiggy Instamart)", "(Instamart)", "(Zepto)", "(Blinkit)")
        if (suffixes.any { t.endsWith(it, ignoreCase = true) }) return true
        val notePrefixes = listOf("Zomato |", "Swiggy |", "Swiggy Instamart |", "Instamart |", "Zepto |", "Blinkit |")
        return notePrefixes.any { n.startsWith(it, ignoreCase = true) }
    }

    fun extractPlatformAndMerchant(tx: TransactionEntity): Pair<String, String> {
        val t = tx.title.trim()
        val m = Regex("^(.+?)\\s*\\((Zomato|Swiggy Instamart|Swiggy|Instamart|Zepto|Blinkit)\\)$", RegexOption.IGNORE_CASE).find(t)
        if (m != null) {
            return m.groupValues[2].trim() to m.groupValues[1].trim()
        }
        val n = tx.note.trim()
        if (n.contains("|")) {
            val parts = n.split("|").map { it.trim() }
            val plat = parts.getOrNull(0).orEmpty()
            val candidateMerch = parts.getOrNull(1)?.takeIf { seg ->
                seg.isNotBlank() &&
                    !seg.startsWith("Items:", ignoreCase = true) &&
                    !Regex("^\\d{1,2}:\\d{2}\\s*(?:AM|PM|am|pm)$").matches(seg) &&
                    !seg.startsWith("Arrived in", ignoreCase = true) &&
                    OrderVaultJsonParser.normalizeDistrict(seg).isBlank()
            }
            val merch = candidateMerch ?: plat
            return plat to merch
        }
        return "" to t
    }

    /**
     * Scans [existingTransactions] against [vaultOrders] by same calendar date + matching amount
     * (within ₹1.50), finding records (including SMS-tracker or manual food entries) whose note
     * does not yet have the expected OrderVault format (`Platform | Restaurant | District | Items: ...`).
     */
    fun planNoteUpdatesByDateAndAmount(
        vaultOrders: List<VaultOrder>,
        existingTransactions: List<TransactionEntity>,
        categories: List<CategoryEntity>
    ): List<NoteUpdateCandidate> {
        val validOrders = vaultOrders.filter { o ->
            !OrderVaultStatusClassifier.isOrderCancelledOrFailed(o) &&
                o.hasValidDate &&
                o.dateMillis > 0L &&
                Money.isValidAmount(o.amount) &&
                buildCleanLedgerNote(o).isNotBlank()
        }
        if (validOrders.isEmpty() || existingTransactions.isEmpty()) return emptyList()

        val catMap = categories.associateBy { it.id }
        val claimedTxIds = mutableSetOf<Long>()
        val results = mutableListOf<NoteUpdateCandidate>()

        for (order in validOrders) {
            val expectedNote = buildCleanLedgerNote(order).trim()
            val orderPaise = Money.toPaise(order.amount)
            val matches = existingTransactions
                .filter { tx ->
                    tx.id !in claimedTxIds &&
                        tx.type == TxType.EXPENSE &&
                        tx.dateMillis > 0L &&
                        OrderVaultStore.calendarDayDistance(tx.dateMillis, order.dateMillis) == 0 &&
                        abs(tx.effectiveAmountPaise - orderPaise) <= 150L
                }
                .sortedWith(
                    compareBy<TransactionEntity>(
                        { abs(it.effectiveAmountPaise - orderPaise) },
                        { abs(it.dateMillis - order.dateMillis) }
                    )
                )

            // Pick a matching transaction that is missing the clean OrderVault note format
            val target = matches.firstOrNull { tx ->
                val curNote = tx.note.trim()
                val alreadyHasFormat = curNote.equals(expectedNote, ignoreCase = true) ||
                    curNote.startsWith("$expectedNote (", ignoreCase = true) ||
                    curNote.startsWith("$expectedNote #", ignoreCase = true) ||
                    curNote.startsWith("$expectedNote ;", ignoreCase = true) ||
                    (curNote.contains("|") && curNote.contains(order.platform, ignoreCase = true) &&
                        (order.restaurant.isBlank() || curNote.contains(order.restaurant, ignoreCase = true)))
                !alreadyHasFormat
            } ?: continue

            val proposedNote = buildMergedLedgerNote(target.note, listOf(order)).trim()
            if (proposedNote.isBlank() || proposedNote == target.note.trim()) continue

            val catName = catMap[target.categoryId]?.name
            val catPath = formatCategoryPath(target.categoryId, categories)
            val shouldRefreshTitle = target.title.isBlank() ||
                target.title.equals("Transaction", ignoreCase = true) ||
                isSmsOrAutoImportNote(target.note) && !target.title.contains("Online Order", ignoreCase = true)
            val proposedTitle = if (shouldRefreshTitle) {
                buildCleanLedgerTitle(order, catName, catPath)
            } else {
                target.title
            }

            claimedTxIds.add(target.id)
            results.add(
                NoteUpdateCandidate(
                    transaction = target,
                    order = order,
                    proposedTitle = proposedTitle,
                    proposedNote = proposedNote
                )
            )
        }
        return results
    }
}
