package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class BudgetHistoryAndMonthComparisonTest {

    private val zone: ZoneId = ZoneId.of("UTC")

    private fun epoch(year: Int, month: Int, day: Int): Long =
        LocalDate.of(year, month, day).atStartOfDay(zone).toInstant().toEpochMilli()

    @Test
    fun computeMonthlyHistoryLoadsOlderMonthsAndFlagsOverBudget() {
        val categories = listOf(
            CategoryEntity(id = 1L, name = "Food", iconKey = "pack:food"),
            CategoryEntity(id = 2L, name = "Fuel", iconKey = "pack:fuel")
        )
        val budget = BudgetEntity(
            id = 10L,
            name = "Budget",
            limitAmount = 30000.0,
            limitAmountPaise = 3_000_000L,
            categoryId = null
        )
        val transactions = listOf(
            TransactionEntity(id = 1L, title = "Dec Food", amount = 11000.0, amountPaise = 1_100_000L, type = TxType.EXPENSE, categoryId = 1L, walletId = 1L, dateMillis = epoch(2026, 12, 10)),
            TransactionEntity(id = 2L, title = "Nov Fuel", amount = 35000.0, amountPaise = 3_500_000L, type = TxType.EXPENSE, categoryId = 2L, walletId = 1L, dateMillis = epoch(2026, 11, 15)),
            TransactionEntity(id = 3L, title = "Nov Food", amount = 10000.0, amountPaise = 1_000_000L, type = TxType.EXPENSE, categoryId = 1L, walletId = 1L, dateMillis = epoch(2026, 11, 18)),
            TransactionEntity(id = 4L, title = "Oct Food", amount = 20000.0, amountPaise = 2_000_000L, type = TxType.EXPENSE, categoryId = 1L, walletId = 1L, dateMillis = epoch(2026, 10, 5))
        )

        val history = BudgetHistoryEngine.computeMonthlyHistory(
            budget = budget,
            categories = categories,
            transactions = transactions,
            nowMillis = epoch(2026, 12, 20),
            zoneId = zone
        )

        assertEquals(3, history.size)
        assertEquals(YearMonth.of(2026, 12), history[0].yearMonth)
        assertTrue(history[0].isCurrentPeriod)
        assertEquals(1_100_000L, history[0].spentPaise)
        assertFalse(history[0].isOverBudget)

        assertEquals(YearMonth.of(2026, 11), history[1].yearMonth)
        assertEquals(4_500_000L, history[1].spentPaise)
        assertTrue(history[1].isOverBudget)
        assertEquals(150, history[1].utilizationPercent)
        assertEquals("Fuel", history[1].topCategories.first().first)

        assertEquals(YearMonth.of(2026, 10), history[2].yearMonth)
        assertEquals(2_000_000L, history[2].spentPaise)
    }

    @Test
    fun compareAnyTwoNonAdjacentMonthsComputesExactDeltasAndSubcategories() {
        val categories = listOf(
            CategoryEntity(id = 1L, name = "Food", iconKey = "pack:food"),
            CategoryEntity(id = 2L, name = "Restaurants", parentCategoryId = 1L, iconKey = "pack:restaurant"),
            CategoryEntity(id = 3L, name = "Fuel", iconKey = "pack:fuel")
        )
        val transactions = listOf(
            TransactionEntity(id = 1L, title = "Dinner", amount = 4000.0, amountPaise = 400_000L, type = TxType.EXPENSE, categoryId = 2L, walletId = 1L, dateMillis = epoch(2026, 12, 12)),
            TransactionEntity(id = 2L, title = "Petrol", amount = 2000.0, amountPaise = 200_000L, type = TxType.EXPENSE, categoryId = 3L, walletId = 1L, dateMillis = epoch(2026, 12, 14)),
            TransactionEntity(id = 3L, title = "Sep Dinner", amount = 10000.0, amountPaise = 1_000_000L, type = TxType.EXPENSE, categoryId = 2L, walletId = 1L, dateMillis = epoch(2026, 9, 8))
        )

        val months = MonthComparisonEngine.availableExpenseMonths(
            transactions = transactions,
            nowMillis = epoch(2026, 12, 20),
            zoneId = zone
        )
        assertTrue(YearMonth.of(2026, 12) in months)
        assertTrue(YearMonth.of(2026, 9) in months)

        val res = MonthComparisonEngine.compareMonths(
            transactions = transactions,
            categories = categories,
            monthA = YearMonth.of(2026, 12),
            monthB = YearMonth.of(2026, 9),
            nowMillis = epoch(2026, 12, 20),
            zoneId = zone
        )

        assertEquals(600_000L, res.totalAPaise)
        assertEquals(1_000_000L, res.totalBPaise)
        assertEquals(-400_000L, res.deltaPaise)
        assertEquals(-40, res.deltaPercent)
        assertEquals(2, res.txCountA)
        assertEquals(1, res.txCountB)

        val foodDiff = res.categoryDiffs.first { it.categoryId == 1L }
        assertEquals(-600_000L, foodDiff.deltaPaise)
        assertEquals("Restaurants", foodDiff.subcategoryDiffs.first().name)
    }
}
