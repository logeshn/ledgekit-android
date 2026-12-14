package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class TransactionTagEngineTest {

    @Test
    fun extractsNormalizesAppendsRemovesAndFiltersTags() {
        val note = "Lunch with team #Office #Food-Trip #office"
        assertEquals(listOf("office", "food-trip"), TransactionTagEngine.extractTags(note))

        val appended = TransactionTagEngine.appendTag("Coffee", "Work")
        assertEquals("Coffee #work", appended)
        assertEquals("Coffee #work", TransactionTagEngine.appendTag(appended, "#WORK"))

        val removed = TransactionTagEngine.removeTag("Coffee #work #karur", "work")
        assertEquals("Coffee #karur", removed)

        val txs = listOf(
            TransactionEntity(id = 1, walletId = 1, categoryId = 1, title = "A", amount = 100.0, amountPaise = 10_000L, type = TxType.EXPENSE, dateMillis = 1L, note = "Milk #kulfi #stock"),
            TransactionEntity(id = 2, walletId = 1, categoryId = 1, title = "B", amount = 200.0, amountPaise = 20_000L, type = TxType.EXPENSE, dateMillis = 2L, note = "Petrol #travel"),
            TransactionEntity(id = 3, walletId = 1, categoryId = 1, title = "C", amount = 300.0, amountPaise = 30_000L, type = TxType.EXPENSE, dateMillis = 3L, note = "Cones #kulfi")
        )
        assertEquals(listOf("kulfi" to 2, "stock" to 1, "travel" to 1), TransactionTagEngine.allTags(txs))
        assertEquals(listOf(1L, 3L), TransactionTagEngine.filterByTag(txs, "#KULFI").map { it.id })
    }
}
