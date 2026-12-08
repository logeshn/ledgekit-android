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
}
