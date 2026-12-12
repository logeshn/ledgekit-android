package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpendAlertManagerTest {

    @Test
    fun calculateBudgetSpent_honorsWalletScopeCustomPeriodAndNestedCategories() {
        val now = 1_750_000_000_000L
        val dayMs = 86_400_000L

        val wallets = listOf(
            WalletEntity(id = 1L, name = "Personal", currencySymbol = "₹", initialBalance = 0.0, colorHex = 0xFF6366F1),
            WalletEntity(id = 2L, name = "Business", currencySymbol = "₹", initialBalance = 0.0, colorHex = 0xFF10B981)
        )
        // 3-level nested category tree: Food (10) -> Dining (11) -> Cafes (12)
        val categories = listOf(
            CategoryEntity(id = 10L, name = "Food", parentCategoryId = null, iconKey = "food", colorHex = 0xFFEF4444, isIncome = false),
            CategoryEntity(id = 11L, name = "Dining", parentCategoryId = 10L, iconKey = "dining", colorHex = 0xFFEF4444, isIncome = false),
            CategoryEntity(id = 12L, name = "Cafes", parentCategoryId = 11L, iconKey = "cafe", colorHex = 0xFFEF4444, isIncome = false),
            CategoryEntity(id = 20L, name = "Transport", parentCategoryId = null, iconKey = "car", colorHex = 0xFF22C55E, isIncome = false)
        )
        val budget = BudgetEntity(
            id = 1L,
            name = "Weekly Food",
            limitAmount = 1000.0,
            categoryId = 10L,
            colorHex = 0xFFEF4444,
            periodDays = 7,
            walletId = 1L
        )
        val txs = listOf(
            // Included: 2 days ago, wallet 1, 3rd-level nested category (Cafes -> Dining -> Food)
            TransactionEntity(id = 1L, walletId = 1L, categoryId = 12L, title = "Coffee", note = "", amount = 850.0, type = TxType.EXPENSE, dateMillis = now - 2 * dayMs, isPaid = true),
            // Excluded: different wallet (wallet 2)
            TransactionEntity(id = 2L, walletId = 2L, categoryId = 12L, title = "Client Coffee", note = "", amount = 500.0, type = TxType.EXPENSE, dateMillis = now - 1 * dayMs, isPaid = true),
            // Excluded: outside 7-day window (10 days ago)
            TransactionEntity(id = 3L, walletId = 1L, categoryId = 10L, title = "Old Groceries", note = "", amount = 400.0, type = TxType.EXPENSE, dateMillis = now - 10 * dayMs, isPaid = true),
            // Excluded: different category
            TransactionEntity(id = 4L, walletId = 1L, categoryId = 20L, title = "Uber", note = "", amount = 300.0, type = TxType.EXPENSE, dateMillis = now - 1 * dayMs, isPaid = true)
        )

        val spent = SpendAlertManager.calculateBudgetSpent(budget, txs, categories, wallets, nowMillis = now)
        assertEquals(850.0, spent, 0.01)

        val alerts = SpendAlertManager.evaluateAlerts(txs, listOf(budget), categories, wallets, nowMillis = now)
        assertTrue(alerts.any { it.id == "budget_near_1" && it.severity == SpendAlertSeverity.WARNING })
    }
}
