package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

class BudgetRolloverEngineTest {

    private val zone = ZoneOffset.UTC
    private val nov15 = LocalDate.of(2026, 11, 15).atTime(12, 0).toInstant(zone).toEpochMilli()
    private val dec10 = LocalDate.of(2026, 12, 10).atTime(12, 0).toInstant(zone).toEpochMilli()

    private val categories = listOf(
        CategoryEntity(id = 1L, name = "Food", isIncome = false),
        CategoryEntity(id = 2L, name = "Coffee", isIncome = false, parentCategoryId = 1L),
        CategoryEntity(id = 3L, name = "Transport", isIncome = false)
    )

    @Test
    fun carriesUnusedPreviousMonthSurplusIntoCurrentMonthWhenEnabled() {
        val budget = BudgetEntity(
            id = 1L,
            name = "Food Budget",
            limitAmount = 5_000.0,
            limitAmountPaise = 500_000L,
            categoryId = 1L
        )
        val txs = listOf(
            // Last month: ₹3,200 spent (₹2,000 Food + ₹1,200 Coffee subcategory) -> ₹1,800 surplus
            TransactionEntity(id = 1, walletId = 1, categoryId = 1, title = "Dinner", amount = 2_000.0, amountPaise = 200_000L, type = TxType.EXPENSE, dateMillis = nov15),
            TransactionEntity(id = 2, walletId = 1, categoryId = 2, title = "Cafe", amount = 1_200.0, amountPaise = 120_000L, type = TxType.EXPENSE, dateMillis = nov15),
            TransactionEntity(id = 3, walletId = 1, categoryId = 3, title = "Cab", amount = 900.0, amountPaise = 90_000L, type = TxType.EXPENSE, dateMillis = nov15),
            // This month: ₹5,500 spent (over ₹5,000 base, but under ₹6,800 effective limit!)
            TransactionEntity(id = 4, walletId = 1, categoryId = 1, title = "Groceries", amount = 5_500.0, amountPaise = 550_000L, type = TxType.EXPENSE, dateMillis = dec10)
        )

        val withRollover = BudgetRolloverEngine.compute(
            budget = budget,
            categories = categories,
            transactions = txs,
            rolloverEnabled = true,
            currentMonth = YearMonth.of(2026, 12),
            zoneId = zone
        )
        assertEquals(180_000L, withRollover.rolloverPaise)
        assertEquals(680_000L, withRollover.effectiveLimitPaise)
        assertEquals(130_000L, withRollover.remainingPaise)
        assertFalse(withRollover.isOverBudget)

        val withoutRollover = BudgetRolloverEngine.compute(
            budget = budget,
            categories = categories,
            transactions = txs,
            rolloverEnabled = false,
            currentMonth = YearMonth.of(2026, 12),
            zoneId = zone
        )
        assertEquals(0L, withoutRollover.rolloverPaise)
        assertEquals(500_000L, withoutRollover.effectiveLimitPaise)
        assertTrue(withoutRollover.isOverBudget)
    }
}
