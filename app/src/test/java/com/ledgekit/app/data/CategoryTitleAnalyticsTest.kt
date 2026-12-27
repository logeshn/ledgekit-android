package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryTitleAnalyticsTest {

    private fun tx(
        id: Long,
        categoryId: Long,
        title: String,
        amountPaise: Long,
        dateMillis: Long
    ) = TransactionEntity(
        id = id,
        walletId = 1L,
        categoryId = categoryId,
        title = title,
        amount = Money.fromPaise(amountPaise),
        amountPaise = amountPaise,
        type = "expense",
        dateMillis = dateMillis
    )

    @Test
    fun buildTitlesForCategory_aggregatesCountsTotalsAndSavedRules() {
        val txs = listOf(
            tx(1, 10L, "Dinner - Karur", 15000L, 1_000L),
            tx(2, 10L, "Dinner - Karur", 25000L, 2_000L),
            tx(3, 10L, "Lunch - Karur", 18000L, 1_500L),
            tx(4, 20L, "Petrol - Karur", 10100L, 3_000L)
        )
        val rules = listOf(
            AssociatedTitleEntity(id = 1L, title = "Dinner - Karur", categoryId = 10L),
            AssociatedTitleEntity(id = 2L, title = "Dinner - Karur Shawarma", categoryId = 10L)
        )

        val items = CategoryTitleAnalytics.buildTitlesForCategory(10L, txs, rules)
        assertEquals(3, items.size)

        val dinner = items[0]
        assertEquals("Dinner - Karur", dinner.title)
        assertEquals(2, dinner.txCount)
        assertEquals(40000L, dinner.totalPaise)
        assertEquals(2_000L, dinner.lastDateMillis)
        assertEquals(listOf(1L), dinner.associatedRuleIds)

        val savedOnly = items.first { it.title == "Dinner - Karur Shawarma" }
        assertEquals(0, savedOnly.txCount)
        assertEquals(0L, savedOnly.totalPaise)
        assertEquals(listOf(2L), savedOnly.associatedRuleIds)
    }

    @Test
    fun detectCleanupHints_findsDuplicateSpacingVariant() {
        val items = listOf(
            CategoryTitleItem("SunDirect Recharge", txCount = 5, totalPaise = 246500L, lastDateMillis = 100L),
            CategoryTitleItem("Sun Direct Recharge", txCount = 4, totalPaise = 121900L, lastDateMillis = 90L),
            CategoryTitleItem("EB - Karur", txCount = 4, totalPaise = 858500L, lastDateMillis = 120L)
        )
        val hints = CategoryTitleAnalytics.detectCleanupHints(items)
        assertEquals(1, hints.size)
        assertTrue(hints[0].isMerge)
        assertEquals("SunDirect Recharge", hints[0].suggestedTitle)
        assertEquals(listOf("SunDirect Recharge", "Sun Direct Recharge"), hints[0].sourceTitles)
    }

    @Test
    fun detectCleanupHints_findsLowercaseTitleWhenNoDuplicates() {
        val items = listOf(
            CategoryTitleItem("Snacks - Karur", txCount = 67, totalPaise = 552700L, lastDateMillis = 100L),
            CategoryTitleItem("coke", txCount = 26, totalPaise = 118700L, lastDateMillis = 90L)
        )
        val hints = CategoryTitleAnalytics.detectCleanupHints(items)
        assertEquals(1, hints.size)
        assertFalse(hints[0].isMerge)
        assertEquals("Coke", hints[0].suggestedTitle)
    }

    @Test
    fun countDistinctTitlesByCategory_countsBothTransactionsAndSavedRules() {
        val txs = listOf(
            tx(1, 10L, "Tea - Karur", 2000L, 100L),
            tx(2, 10L, "Tea - Karur", 2000L, 200L),
            tx(3, 10L, "Coffee - Karur", 3500L, 300L)
        )
        val rules = listOf(
            AssociatedTitleEntity(id = 1L, title = "tea - karur", categoryId = 10L),
            AssociatedTitleEntity(id = 2L, title = "Filter Coffee", categoryId = 10L)
        )
        val counts = CategoryTitleAnalytics.countDistinctTitlesByCategory(txs, rules)
        assertEquals(3, counts[10L])
    }
}
