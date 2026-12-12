package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OrderVaultDedupePerformanceTest {

    @Test
    fun `deduplicateOrders handles 5000+ synthetic orders fast via O(1) hash buckets`() {
        val baseTime = 1_760_000_000_000L
        val orders = ArrayList<VaultOrder>(5_200)

        // 5,000 distinct orders across platforms
        val platforms = listOf("Swiggy", "Zomato", "Zepto", "Blinkit", "Instamart")
        for (i in 0 until 5_000) {
            val platform = platforms[i % platforms.size]
            orders.add(
                VaultOrder(
                    id = "ORD-${platform.uppercase()}-$i",
                    platform = platform,
                    restaurant = "Merchant $i",
                    amount = 100.0 + (i % 900),
                    dateMillis = baseTime + i * 60_000L,
                    itemsSummary = "Item A x1",
                    status = "Delivered"
                )
            )
        }
        // Add 200 exact ID duplicates with richer item summaries
        for (i in 0 until 200) {
            val platform = platforms[i % platforms.size]
            orders.add(
                VaultOrder(
                    id = "ORD-${platform.uppercase()}-$i",
                    platform = platform,
                    restaurant = "Merchant $i",
                    amount = 100.0 + (i % 900),
                    dateMillis = baseTime + i * 60_000L,
                    itemsSummary = "Item A x1, Extra Chutney x1",
                    status = "Delivered"
                )
            )
        }

        val startMs = System.currentTimeMillis()
        val deduped = OrderVaultStore.deduplicateOrders(orders)
        val elapsedMs = System.currentTimeMillis() - startMs

        assertEquals(5_000, deduped.size)
        // Must complete comfortably under 3 seconds on any CI runner
        assertTrue("Expected fast O(1) bucket dedupe on 5,200 orders, took ${elapsedMs}ms", elapsedMs < 3_000L)
    }
}
