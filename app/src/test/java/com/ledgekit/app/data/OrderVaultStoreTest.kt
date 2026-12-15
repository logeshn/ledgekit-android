package com.ledgekit.app.data

import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

class OrderVaultStoreTest {

    @Test
    fun instamartTab_doesNotMislabelRegularFoodOrderAsInstamart() {
        val json = """
            {"data":{"orders":[
              {"order_id":"101","order_type":"regular","restaurant_name":"KFC","order_total":350,"order_status":"Delivered","ordered_time_in_seconds":1730000000},
              {"order_id":"102","order_type":"DASH","store_name":"Instamart","order_total":420,"order_status":"Delivered","ordered_time_in_seconds":1730001000}
            ]}}
        """.trimIndent()
        val orders = OrderVaultStore.extractOrdersFromJson(VaultPlatform.INSTAMART, json, "https://www.swiggy.com/dapi/order/all")
        val byId = orders.associateBy { it.id }
        assertEquals("Swiggy", byId["SWIGGY_101"]?.platform)
        assertEquals("Swiggy Instamart", byId["SWIGGY_102"]?.platform)
    }

    @Test
    fun deduplicateOrders_preservesInstamartAndRicherMetadata() {
        val sparse = VaultOrder("SWIGGY_999", "Swiggy", "Swiggy", 250.0, 0L, "", hasValidDate = false)
        val rich = VaultOrder("INSTAMART_999", "Swiggy Instamart", "Instamart Store", 250.0, 1730000000000L, "Milk x2", district = "Chennai", hasValidDate = true)
        val deduped = OrderVaultStore.deduplicateOrders(listOf(sparse, rich))
        assertEquals(1, deduped.size)
        assertEquals("Swiggy Instamart", deduped[0].platform)
        assertTrue(deduped[0].hasValidDate)
        assertEquals("Milk x2", deduped[0].itemsSummary)
        assertEquals("Chennai", deduped[0].district)
    }

    @Test
    fun paymentFailedAndSnakeCaseOrders_areRejectedWithoutExtractingChildObjects() {
        val json = """
            {"orders":[
              {
                "order_id":"FAIL_1",
                "paymentStatus":"PAYMENT_FAILED",
                "order_total":499,
                "payment_info":{"order_id":"FAIL_1_CHILD","amount":499,"status":"OK"}
              },
              {
                "order_id":"FAIL_2",
                "order_status":"ORDER_CANCELLED",
                "order_total":0,
                "bill_details":{"order_id":"FAIL_2_CHILD","total":320}
              },
              {
                "order_id":"FAIL_3",
                "payment_txn_status":"failure",
                "order_total":210,
                "order_status":"Delivered"
              },
              {
                "order_id":"OK_1",
                "order_status":"Delivered",
                "payment_txn_status":"success",
                "cancellation_policy":"100% cancellation fee applies if you cancel",
                "order_total":275,
                "restaurant_name":"Mani's Dum Biryani",
                "ordered_time_in_seconds":1730000000
              }
            ]}
        """.trimIndent()
        val failed = mutableSetOf<String>()
        val extracted = OrderVaultStore.extractOrdersFromJson(VaultPlatform.SWIGGY, json, "https://www.swiggy.com/dapi/order/all", failed)
        assertEquals(listOf("SWIGGY_OK_1"), extracted.map { it.id })
        assertTrue("SWIGGY_FAIL_1" in failed)
        assertTrue("SWIGGY_FAIL_2" in failed)
        assertTrue("SWIGGY_FAIL_3" in failed)
    }

    @Test
    fun dateParser_handlesSwiggyBlinkitAndIsoVariants() {
        assertNotNull(OrderVaultStore.parseTimestampOrNull("Thu, Oct 12, 2024, 08:15 PM"))
        assertNotNull(OrderVaultStore.parseTimestampOrNull("12 Oct'24, 8:15 pm"))
        assertNotNull(OrderVaultStore.parseTimestampOrNull("Ordered on 12th Oct 2024"))
        assertNotNull(OrderVaultStore.parseTimestampOrNull("2025-01-15T14:22:10.123"))
        assertNotNull(OrderVaultStore.parseTimestampOrNull("1730000000.0"))
    }

    @Test
    fun sameDayCandidates_windowZeroMatchesSameCalendarDayDifferentHours() {
        val morning = Calendar.getInstance().apply { set(2025, Calendar.MARCH, 10, 9, 0, 0) }.timeInMillis
        val night = Calendar.getInstance().apply { set(2025, Calendar.MARCH, 10, 21, 30, 0) }.timeInMillis
        val order = VaultOrder("SWIGGY_1", "Swiggy", "KFC", 300.0, night, "Wings x1", hasValidDate = true)
        val manual = TransactionEntity(id = 1, walletId = 1, categoryId = 1, title = "Dinner", amount = 300.0, dateMillis = morning)
        val matches = OrderVaultStore.findSameDayExpenseCandidates(order, listOf(manual), windowDays = 0)
        assertEquals(1, matches.size)
    }

    @Test
    fun sourceOrderIds_combineAndParseMultipleConsolidatedOrders() {
        val combined = OrderVaultStore.combineSourceOrderIds("SWIGGY_101", listOf("ZOMATO_202", "INSTAMART_101"))
        assertEquals("SWIGGY_101,ZOMATO_202", combined)
        assertEquals(listOf("SWIGGY_101", "ZOMATO_202"), OrderVaultStore.parseSourceOrderIds(combined))

        val day = Calendar.getInstance().apply { set(2025, Calendar.MARCH, 10, 20, 0, 0) }.timeInMillis
        val tx = TransactionEntity(id = 10, walletId = 1, categoryId = 1, title = "Food", amount = 550.0, dateMillis = day, sourceOrderId = combined)
        val matcher = OrderVaultStore.LedgerMatcher(listOf(tx))
        val o1 = VaultOrder("SWIGGY_101", "Swiggy", "KFC", 250.0, day, "Wings x1", hasValidDate = true)
        val o2 = VaultOrder("ZOMATO_202", "Zomato", "Dominos", 300.0, day, "Pizza x1", hasValidDate = true)
        assertTrue(matcher.existsInLedger(o1))
        assertTrue(matcher.existsInLedger(o2))
    }

    @Test
    fun buildMergedLedgerNote_appendsSecondOrderWithoutOverwritingFirst() {
        val day = Calendar.getInstance().apply { set(2025, Calendar.MARCH, 10, 20, 0, 0) }.timeInMillis
        val o1 = VaultOrder("SWIGGY_101", "Swiggy", "KFC", 250.0, day, "Wings x1", hasValidDate = true)
        val o2 = VaultOrder("ZOMATO_202", "Zomato", "Dominos", 300.0, day, "Pizza x1", hasValidDate = true)

        val afterFirst = OrderVaultStore.buildMergedLedgerNote("Friday treat", listOf(o1))
        assertTrue(afterFirst.contains("Swiggy | KFC"))
        assertTrue(afterFirst.contains("(Friday treat)"))

        val afterSecond = OrderVaultStore.buildMergedLedgerNote(afterFirst, listOf(o2))
        assertTrue(afterSecond.contains("Swiggy | KFC"))
        assertTrue(afterSecond.contains("Zomato | Dominos"))
        assertTrue(afterSecond.contains(" ; "))

        // Re-merging o2 is idempotent
        val afterRepeat = OrderVaultStore.buildMergedLedgerNote(afterSecond, listOf(o2))
        assertEquals(afterSecond, afterRepeat)
    }

    @Test
    fun planAutoMatchReconciliation_matchesTwoConsolidatedOrdersIntoOneTx() {
        val lunch = Calendar.getInstance().apply { set(2025, Calendar.MARCH, 10, 13, 0, 0) }.timeInMillis
        val dinner = Calendar.getInstance().apply { set(2025, Calendar.MARCH, 10, 21, 0, 0) }.timeInMillis
        val o1 = VaultOrder("SWIGGY_101", "Swiggy", "KFC", 250.0, lunch, "Wings x1", hasValidDate = true)
        val o2 = VaultOrder("ZOMATO_202", "Zomato", "Dominos", 300.0, dinner, "Pizza x1", hasValidDate = true)
        val consolidatedTx = TransactionEntity(id = 1, walletId = 1, categoryId = 1, title = "Food", amount = 550.0, dateMillis = dinner)

        val plan = OrderVaultStore.planAutoMatchReconciliation(
            unmatchedOrders = listOf(o1, o2),
            allVaultOrders = listOf(o1, o2),
            allTransactions = listOf(consolidatedTx)
        )
        assertEquals(1, plan.actions.size)
        assertTrue(plan.actions[0].isConsolidated)
        assertEquals(listOf("SWIGGY_101", "ZOMATO_202"), plan.actions[0].orders.map { it.id })
        assertEquals(0, plan.unmatchedCount)
    }

    @Test
    fun planAutoMatchReconciliation_completesPartiallyMergedConsolidatedTx() {
        val lunch = Calendar.getInstance().apply { set(2025, Calendar.MARCH, 10, 13, 0, 0) }.timeInMillis
        val dinner = Calendar.getInstance().apply { set(2025, Calendar.MARCH, 10, 21, 0, 0) }.timeInMillis
        val o1 = VaultOrder("SWIGGY_101", "Swiggy", "KFC", 250.0, lunch, "Wings x1", hasValidDate = true)
        val o2 = VaultOrder("ZOMATO_202", "Zomato", "Dominos", 300.0, dinner, "Pizza x1", hasValidDate = true)
        val partialTx = TransactionEntity(
            id = 2, walletId = 1, categoryId = 1, title = "Food", amount = 550.0,
            dateMillis = dinner, sourceOrderId = "SWIGGY_101"
        )

        val plan = OrderVaultStore.planAutoMatchReconciliation(
            unmatchedOrders = listOf(o2),
            allVaultOrders = listOf(o1, o2),
            allTransactions = listOf(partialTx)
        )
        assertEquals(1, plan.actions.size)
        assertTrue(plan.actions[0].isConsolidated)
        assertEquals(listOf("ZOMATO_202"), plan.actions[0].orders.map { it.id })
        assertEquals(0, plan.unmatchedCount)
    }

    @Test
    fun planAutoMatchReconciliation_skipsAmbiguousConsolidatedTargets() {
        val day = Calendar.getInstance().apply { set(2025, Calendar.MARCH, 10, 20, 0, 0) }.timeInMillis
        val o1 = VaultOrder("SWIGGY_101", "Swiggy", "KFC", 250.0, day, "Wings x1", hasValidDate = true)
        val o2 = VaultOrder("ZOMATO_202", "Zomato", "Dominos", 300.0, day, "Pizza x1", hasValidDate = true)
        val tx1 = TransactionEntity(id = 1, walletId = 1, categoryId = 1, title = "Food", amount = 550.0, dateMillis = day)
        val tx2 = TransactionEntity(id = 2, walletId = 1, categoryId = 1, title = "Shopping", amount = 550.0, dateMillis = day)

        val plan = OrderVaultStore.planAutoMatchReconciliation(
            unmatchedOrders = listOf(o1, o2),
            allVaultOrders = listOf(o1, o2),
            allTransactions = listOf(tx1, tx2)
        )
        assertTrue(plan.actions.isEmpty())
        assertEquals(2, plan.unmatchedCount)
    }

    @Test
    fun findConsolidatedMatchesForOrder_suggestsPairAndPartialMatches() {
        val day = Calendar.getInstance().apply { set(2025, Calendar.MARCH, 10, 20, 0, 0) }.timeInMillis
        val o1 = VaultOrder("SWIGGY_101", "Swiggy", "KFC", 250.0, day, "Wings x1", hasValidDate = true)
        val o2 = VaultOrder("ZOMATO_202", "Zomato", "Dominos", 300.0, day, "Pizza x1", hasValidDate = true)
        val unmergedTx = TransactionEntity(id = 1, walletId = 1, categoryId = 1, title = "Food", amount = 550.0, dateMillis = day)

        val pairMatches = OrderVaultStore.findConsolidatedMatchesForOrder(
            order = o1,
            peerUnmatchedOrders = listOf(o1, o2),
            allVaultOrders = listOf(o1, o2),
            existingTransactions = listOf(unmergedTx),
            windowDays = 1
        )
        assertEquals(1, pairMatches.size)
        assertEquals(2, pairMatches[0].orders.size)

        val partialTx = unmergedTx.copy(sourceOrderId = "SWIGGY_101")
        val partialMatches = OrderVaultStore.findConsolidatedMatchesForOrder(
            order = o2,
            peerUnmatchedOrders = listOf(o2),
            allVaultOrders = listOf(o1, o2),
            existingTransactions = listOf(partialTx),
            windowDays = 1
        )
        assertEquals(1, partialMatches.size)
        assertEquals(1, partialMatches[0].alreadyLinkedCount)
        assertEquals(300.0, partialMatches[0].remainingAmount, 0.01)
    }

    @Test
    fun smartCategoryAndTitle_matchCashewSubcategoriesAndConventions() {
        val cats = listOf(
            CategoryEntity(id = 1, name = "Food", isIncome = false),
            CategoryEntity(id = 2, name = "Breakfast", parentCategoryId = 1, isIncome = false),
            CategoryEntity(id = 3, name = "Lunch", parentCategoryId = 1, isIncome = false),
            CategoryEntity(id = 4, name = "Dinner", parentCategoryId = 1, isIncome = false),
            CategoryEntity(id = 5, name = "Snacks", isIncome = false),
            CategoryEntity(id = 6, name = "Ice Cream & Sweets", parentCategoryId = 5, isIncome = false),
            CategoryEntity(id = 7, name = "Juices & Beverages", parentCategoryId = 5, isIncome = false),
            CategoryEntity(id = 8, name = "Chicken & Non-Veg", parentCategoryId = 5, isIncome = false),
            CategoryEntity(id = 9, name = "Street Food & Quick Bites", parentCategoryId = 5, isIncome = false),
            CategoryEntity(id = 10, name = "Tea & Coffee", isIncome = false),
            CategoryEntity(id = 11, name = "Tea", parentCategoryId = 10, isIncome = false),
            CategoryEntity(id = 12, name = "Coffee", parentCategoryId = 10, isIncome = false),
            CategoryEntity(id = 13, name = "Home & Groceries", isIncome = false),
            CategoryEntity(id = 14, name = "Daily Essentials", parentCategoryId = 13, isIncome = false)
        )
        val night = Calendar.getInstance().apply { set(2025, Calendar.MARCH, 10, 21, 0, 0) }.timeInMillis
        val afternoon = Calendar.getInstance().apply { set(2025, Calendar.MARCH, 10, 16, 30, 0) }.timeInMillis

        val dinner = VaultOrder("S1", "Swiggy", "Mani's Dum Biryani", 401.0, night, "Chicken Biryani x1", district = "Ramapuram, Chennai")
        val dinnerCatId = OrderVaultStore.resolveSmartCategoryId(dinner, cats, 1L)
        assertEquals(4L, dinnerCatId)
        assertEquals("Dinner - Chennai Online Order", OrderVaultStore.buildCleanLedgerTitle(dinner, "Dinner"))

        val sweets = VaultOrder("Z1", "Zomato", "Shree Anandhaas Sweets", 254.0, afternoon, "Kaju Katli x1", district = "Porur, Chennai")
        assertEquals(6L, OrderVaultStore.resolveSmartCategoryId(sweets, cats, 1L))
        assertEquals("Sweets - Online Order", OrderVaultStore.buildCleanLedgerTitle(sweets, "Ice Cream & Sweets"))

        val kfc = VaultOrder("S2", "Swiggy", "KFC", 350.0, afternoon, "Hot Wings x1", district = "Karur")
        assertEquals(8L, OrderVaultStore.resolveSmartCategoryId(kfc, cats, 1L))
        assertEquals("KFC - Online Order", OrderVaultStore.buildCleanLedgerTitle(kfc, "Chicken & Non-Veg"))

        val instamart = VaultOrder("IM1", "Swiggy Instamart", "Instamart", 420.0, afternoon, "Milk x2, Curd x1", district = "Chennai")
        assertEquals(14L, OrderVaultStore.resolveSmartCategoryId(instamart, cats, 1L))
        assertEquals("Groceries - Chennai Online Order", OrderVaultStore.buildCleanLedgerTitle(instamart, "Daily Essentials"))

        val chai = VaultOrder("Z2", "Zomato", "Chai Kings", 120.0, afternoon, "Ginger Tea x2", district = "Chennai")
        assertEquals(11L, OrderVaultStore.resolveSmartCategoryId(chai, cats, 1L))
        assertEquals("Tea - Chennai Online Order", OrderVaultStore.buildCleanLedgerTitle(chai, "Tea"))
    }

    @Test
    fun swiggyFoodOrder_onInstamartHintedUrl_isNotMislabeledAsInstamart() {
        val json = """
            {"data":{"orders":[
              {"order_id":"201","order_type":"regular","restaurant_name":"A2B","store_info":null,"order_total":280,"order_status":"Delivered","ordered_time_in_seconds":1730000000},
              {"order_id":"202","order_type":"DASH","store_name":"Instamart","order_total":420,"order_status":"Delivered","ordered_time_in_seconds":1730001000}
            ]}}
        """.trimIndent()
        val orders = OrderVaultStore.extractOrdersFromJson(
            VaultPlatform.SWIGGY,
            json,
            "https://www.swiggy.com/dapi/order/all?order_type=DASH&ov=instamart"
        )
        val byId = orders.associateBy { it.id }
        assertEquals("Swiggy", byId["SWIGGY_201"]?.platform)
        assertEquals("Swiggy Instamart", byId["SWIGGY_202"]?.platform)
    }

    @Test
    fun zeptoOrderWithIdAndPlacedAt_extractsPaiseAmount() {
        val json = """
            {"orders":[
              {"id":"z-uuid-1","grandTotalAmount":34900,"currencyUnit":"PAISE","placedAt":"2025-03-10T18:30:00Z","status":"DELIVERED","storeName":"Zepto"}
            ]}
        """.trimIndent()
        val orders = OrderVaultStore.extractOrdersFromJson(VaultPlatform.ZEPTO, json, "https://api.zeptonow.com/api/v1/orders")
        assertEquals(1, orders.size)
        assertEquals("Zepto", orders[0].platform)
        assertEquals(349.0, orders[0].amount, 0.01)
        assertTrue(orders[0].hasValidDate)
    }

    @Test
    fun zeptoOrder_explicitSubRupeePaiseAndRupeeFallbackFields_handledAccurately() {
        val json = """
            {"orders":[
              {"id":"z-sub-1","grandTotalAmount":50,"currencyUnit":"PAISE","placedAt":"2025-03-10T18:30:00Z","status":"DELIVERED","storeName":"Zepto"},
              {"id":"z-rupee-1","order_total":150,"placedAt":"2025-03-11T18:30:00Z","status":"DELIVERED","storeName":"Zepto"}
            ]}
        """.trimIndent()
        val orders = OrderVaultStore.extractOrdersFromJson(VaultPlatform.ZEPTO, json, "https://api.zeptonow.com/api/v1/orders")
        assertEquals(2, orders.size)
        val byId = orders.associateBy { it.id }
        assertEquals(0.50, requireNotNull(byId["ZEPTO_z-sub-1"]).amount, 0.001)
        assertEquals(150.0, requireNotNull(byId["ZEPTO_z-rupee-1"]).amount, 0.001)
    }

    @Test
    fun planAutoMatchReconciliation_matchesAdjacentDayAndTieBreaksSameDaySwiggy() {
        val lateNight = Calendar.getInstance().apply { set(2025, Calendar.MARCH, 10, 23, 50, 0) }.timeInMillis
        val nextMorning = Calendar.getInstance().apply { set(2025, Calendar.MARCH, 11, 0, 15, 0) }.timeInMillis
        val sameDay = Calendar.getInstance().apply { set(2025, Calendar.MARCH, 12, 13, 0, 0) }.timeInMillis

        val oLate = VaultOrder("SWIGGY_301", "Swiggy", "KFC", 320.0, lateNight, "Wings x1", hasValidDate = true)
        val txNext = TransactionEntity(id = 11, walletId = 1, categoryId = 1, title = "Dinner", amount = 320.0, dateMillis = nextMorning)

        val oTie = VaultOrder("SWIGGY_302", "Swiggy", "Dominos", 250.0, sameDay, "Pizza x1", hasValidDate = true)
        val txFood = TransactionEntity(id = 12, walletId = 1, categoryId = 1, title = "Lunch - Swiggy", amount = 250.0, dateMillis = sameDay)
        val txOther = TransactionEntity(id = 13, walletId = 1, categoryId = 1, title = "Petrol", amount = 250.0, dateMillis = sameDay)

        val plan = OrderVaultStore.planAutoMatchReconciliation(
            unmatchedOrders = listOf(oLate, oTie),
            allVaultOrders = listOf(oLate, oTie),
            allTransactions = listOf(txNext, txFood, txOther)
        )
        assertEquals(2, plan.actions.size)
        assertEquals(0, plan.unmatchedCount)
    }

    @Test
    fun isStatusCancelledOrFailed_handlesCamelCaseAndAvoidsFalsePositives() {
        assertTrue(OrderVaultStore.isStatusCancelledOrFailed("paymentFailed"))
        assertTrue(OrderVaultStore.isStatusCancelledOrFailed("orderCancelled"))
        assertTrue(OrderVaultStore.isStatusCancelledOrFailed("ORDERCANCELLED"))
        assertTrue(OrderVaultStore.isStatusCancelledOrFailed("PAYMENTFAILED"))
        assertTrue(OrderVaultStore.isStatusCancelledOrFailed("USER_DROPPED"))
        assertTrue(OrderVaultStore.isStatusCancelledOrFailed("order voided"))
        assertFalse(OrderVaultStore.isStatusCancelledOrFailed("Avoid late fee"))
        assertFalse(OrderVaultStore.isStatusCancelledOrFailed("Delivered"))
    }

    @Test
    fun mergedManualSourceOrderId_roundTripsAndIdentifiesManualOrigin() {
        val merged = OrderVaultStore.combineSourceOrderIds(
            existing = null,
            newIds = listOf("SWIGGY_12345"),
            markAsMergedManual = true
        )
        assertTrue(OrderVaultStore.isMergedManualTransaction(merged))
        assertEquals(listOf("SWIGGY_12345"), OrderVaultStore.parseSourceOrderIds(merged))

        val appended = OrderVaultStore.combineSourceOrderIds(
            existing = merged,
            newIds = listOf("SWIGGY_67890")
        )
        assertTrue(OrderVaultStore.isMergedManualTransaction(appended))
        assertEquals(listOf("SWIGGY_12345", "SWIGGY_67890"), OrderVaultStore.parseSourceOrderIds(appended))
    }

    @Test
    fun repairDedupKey_keepsSameDaySameAmountDistinctOrderIdsSeparate() {
        val day = "2026-12-08"
        val tx1 = TransactionEntity(
            id = 1L, walletId = 1L, categoryId = 1L,
            title = "Groceries - Zepto", amount = 49.0, dateMillis = 1730000000000L,
            sourceOrderId = "ZEPTO_ORD_101"
        )
        val tx2 = TransactionEntity(
            id = 2L, walletId = 1L, categoryId = 1L,
            title = "Groceries - Zepto", amount = 49.0, dateMillis = 1730000005000L,
            sourceOrderId = "ZEPTO_ORD_102"
        )
        assertNotEquals(
            OrderVaultStore.repairDedupKey(tx1, day, 49L),
            OrderVaultStore.repairDedupKey(tx2, day, 49L)
        )
    }

    @Test
    fun findRepairVaultOrderIndex_prefersExactIdAndBlocksCrossDayFuzzySwap() {
        val day1 = 1730000000000L
        val day5 = day1 + 4 * 86_400_000L
        val earlierFuzzyOrder = VaultOrder(
            id = "ZOMATO_OTHER", platform = "Zomato", restaurant = "A2B",
            amount = 250.0, dateMillis = day1, itemsSummary = "", hasValidDate = true
        )
        val exactIdOrder = VaultOrder(
            id = "ZOMATO_EXACT", platform = "Zomato", restaurant = "A2B",
            amount = 250.0, dateMillis = day5, itemsSummary = "", hasValidDate = true
        )
        val tx = TransactionEntity(
            id = 10L, walletId = 1L, categoryId = 1L,
            title = "A2B", amount = 250.0, dateMillis = day5,
            sourceOrderId = "ZOMATO_EXACT"
        )
        // Exact ID at index 1 must beat earlier fuzzy match at index 0
        assertEquals(
            1,
            OrderVaultStore.findRepairVaultOrderIndex(tx, "Zomato", "A2B", listOf(earlierFuzzyOrder, exactIdOrder))
        )
        // Without exact ID, a fuzzy candidate 4 days away must NOT match (prevents date swap)
        val txNoId = tx.copy(sourceOrderId = null)
        assertEquals(
            -1,
            OrderVaultStore.findRepairVaultOrderIndex(txNoId, "Zomato", "A2B", listOf(earlierFuzzyOrder))
        )
    }

    @Test
    fun foodMealAt1645_resolvesToFoodNotSnacks_andZeptoChipsResolvesToSnacks() {
        val cats = listOf(
            CategoryEntity(id = 1, name = "Food", isIncome = false),
            CategoryEntity(id = 2, name = "Breakfast", parentCategoryId = 1, isIncome = false),
            CategoryEntity(id = 3, name = "Lunch", parentCategoryId = 1, isIncome = false),
            CategoryEntity(id = 4, name = "Dinner", parentCategoryId = 1, isIncome = false),
            CategoryEntity(id = 5, name = "Snacks", isIncome = false),
            CategoryEntity(id = 9, name = "Street Food & Quick Bites", parentCategoryId = 5, isIncome = false)
        )
        val at1645 = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 8, 16, 45, 0) }.timeInMillis
        val at1615 = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 8, 16, 15, 0) }.timeInMillis

        val biryaniEvening = VaultOrder(
            id = "SWIGGY_BIRYANI_1",
            platform = "Swiggy",
            restaurant = "SS Hyderabad Biryani",
            amount = 380.0,
            dateMillis = at1645,
            itemsSummary = "Chicken Biryani x1",
            district = "Karur",
            hasValidDate = true
        )
        val biryaniCatId = OrderVaultStore.resolveSmartCategoryId(biryaniEvening, cats, 1L)
        assertEquals(4L, biryaniCatId) // Dinner under Food, never Snacks (5 or 9)
        assertNotEquals(5L, biryaniCatId)
        assertNotEquals(9L, biryaniCatId)

        val biryaniAfternoon = biryaniEvening.copy(id = "SWIGGY_BIRYANI_2", dateMillis = at1615)
        assertEquals(3L, OrderVaultStore.resolveSmartCategoryId(biryaniAfternoon, cats, 1L)) // Lunch

        val dinnerTitle = OrderVaultStore.buildCleanLedgerTitle(biryaniEvening, "Dinner", "Food - Dinner")
        val parentFoodTitle = OrderVaultStore.buildCleanLedgerTitle(biryaniEvening, "Food", "Food")
        assertFalse(dinnerTitle.startsWith("Snacks -"))
        assertFalse(parentFoodTitle.startsWith("Snacks -"))

        val zeptoChips = VaultOrder(
            id = "ZEPTO_CHIPS_1",
            platform = "Zepto",
            restaurant = "Zepto",
            amount = 60.0,
            dateMillis = at1645,
            itemsSummary = "Lays Classic Salted Chips x2",
            district = "Karur",
            hasValidDate = true
        )
        val chipsCatId = OrderVaultStore.resolveSmartCategoryId(zeptoChips, cats, 1L)
        assertTrue(chipsCatId == 5L || chipsCatId == 9L)
    }

    @Test
    fun suggestCategoryId_swiggyOrder_returnsFoodNeverStreetFood() {
        val cats = listOf(
            CategoryEntity(id = 1, name = "Food", isIncome = false),
            CategoryEntity(id = 5, name = "Snacks", isIncome = false),
            CategoryEntity(id = 9, name = "Street Food & Quick Bites", parentCategoryId = 5, isIncome = false)
        )
        val suggested = BackupAndCsvManager.suggestCategoryId("swiggy order", cats, isIncome = false)
        assertEquals(1L, suggested)
        assertNotEquals(9L, suggested)
    }
}
