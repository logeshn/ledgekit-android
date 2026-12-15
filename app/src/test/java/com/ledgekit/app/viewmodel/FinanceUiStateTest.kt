package com.ledgekit.app.viewmodel

import com.ledgekit.app.data.BudgetEntity
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.WalletEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FinanceUiStateTest {

    private val inrWallet = WalletEntity(
        id = 1L,
        name = "HDFC",
        currencySymbol = "₹",
        initialBalance = 1000.0,
        initialBalancePaise = Money.toPaise(1000.0)
    )
    private val cashWallet = WalletEntity(
        id = 2L,
        name = "Cash",
        currencySymbol = "₹",
        initialBalance = 500.0,
        initialBalancePaise = Money.toPaise(500.0)
    )
    private val usdWallet = WalletEntity(
        id = 3L,
        name = "Travel USD",
        currencySymbol = "$",
        initialBalance = 200.0,
        initialBalancePaise = Money.toPaise(200.0)
    )

    private val foodParent = CategoryEntity(id = 10L, name = "Food", parentCategoryId = null, isIncome = false)
    private val dinnerSub = CategoryEntity(id = 11L, name = "Dinner", parentCategoryId = 10L, isIncome = false)
    private val salaryCat = CategoryEntity(id = 12L, name = "Salary", parentCategoryId = null, isIncome = true)

    @Test
    fun walletBalanceAndTotalBalance_handleIncomeExpenseTransferAndMultiCurrency() {
        val now = System.currentTimeMillis()
        val txs = listOf(
            TransactionEntity(
                id = 1L, walletId = 1L, categoryId = 12L, title = "Salary",
                amount = 2000.0, amountPaise = Money.toPaise(2000.0),
                type = TxType.INCOME, dateMillis = now, isPaid = true
            ),
            TransactionEntity(
                id = 2L, walletId = 1L, categoryId = 11L, title = "Dinner",
                amount = 450.50, amountPaise = Money.toPaise(450.50),
                type = TxType.EXPENSE, dateMillis = now, isPaid = true
            ),
            TransactionEntity(
                id = 3L, walletId = 1L, toWalletId = 2L, categoryId = 10L, title = "ATM Withdrawal",
                amount = 300.0, amountPaise = Money.toPaise(300.0),
                type = TxType.TRANSFER, dateMillis = now, isPaid = true
            ),
            TransactionEntity(
                id = 4L, walletId = 3L, categoryId = 10L, title = "Coffee",
                amount = 15.0, amountPaise = Money.toPaise(15.0),
                type = TxType.EXPENSE, dateMillis = now, isPaid = true
            )
        )

        val state = FinanceUiState(
            wallets = listOf(inrWallet, cashWallet, usdWallet),
            categories = listOf(foodParent, dinnerSub, salaryCat),
            transactions = txs
        )

        // HDFC: 1000 + 2000 - 450.50 - 300 = 2249.50
        assertEquals(2249.50, state.walletBalance(inrWallet), 0.001)
        // Cash: 500 + 300 = 800.00
        assertEquals(800.0, state.walletBalance(cashWallet), 0.001)
        // Travel USD: 200 - 15 = 185.00
        assertEquals(185.0, state.walletBalance(usdWallet), 0.001)

        // Primary currency is INR -> totalBalance sums INR wallets only (2249.50 + 800.00 = 3049.50)
        assertTrue(state.isMultiCurrency)
        assertEquals("₹", state.totalBalanceCurrencySymbol)
        assertEquals(3049.50, state.totalBalance, 0.001)

        // Selecting USD wallet switches totalBalance & symbol to USD
        val usdSelected = state.copy(selectedWalletId = 3L)
        assertEquals("$", usdSelected.totalBalanceCurrencySymbol)
        assertEquals(185.0, usdSelected.totalBalance, 0.001)
        assertEquals(1, usdSelected.filteredTransactions.size)
        assertEquals("Coffee", usdSelected.filteredTransactions.first().title)
    }

    @Test
    fun categoryDisplayName_formatsParentAndSubcategory() {
        val state = FinanceUiState(categories = listOf(foodParent, dinnerSub))
        val subDisplay = state.categoryDisplayName(11L)
        assertTrue(subDisplay.contains("Food › Dinner"))
        assertEquals("Other", state.categoryDisplayName(999L))
        assertEquals("🏷️", state.categoryEmoji(999L))
    }

    @Test
    fun isUpcoming_flagsUnpaidAndFutureTransactions() {
        val now = System.currentTimeMillis()
        val state = FinanceUiState()
        val paidNow = TransactionEntity(
            id = 1L, walletId = 1L, categoryId = 10L, title = "Lunch",
            amount = 120.0, amountPaise = 12000L, type = TxType.EXPENSE,
            dateMillis = now, isPaid = true
        )
        val unpaidNow = paidNow.copy(id = 2L, isPaid = false)
        val paidFuture = paidNow.copy(id = 3L, dateMillis = now + 5L * 86_400_000L)

        assertFalse(state.isUpcoming(paidNow, cutoffMillis = now + 1000L))
        assertTrue(state.isUpcoming(unpaidNow, cutoffMillis = now + 1000L))
        assertTrue(state.isUpcoming(paidFuture, cutoffMillis = now + 1000L))
    }

    @Test
    fun monthTotalsAndBudgetSpent_matchCurrentMonthTransactions() {
        val now = System.currentTimeMillis()
        val state = FinanceUiState(
            wallets = listOf(inrWallet),
            categories = listOf(foodParent, dinnerSub, salaryCat),
            transactions = listOf(
                TransactionEntity(
                    id = 1L, walletId = 1L, categoryId = 12L, title = "Pay",
                    amount = 5000.0, amountPaise = 500000L, type = TxType.INCOME,
                    dateMillis = now, isPaid = true
                ),
                TransactionEntity(
                    id = 2L, walletId = 1L, categoryId = 11L, title = "Biryani",
                    amount = 350.0, amountPaise = 35000L, type = TxType.EXPENSE,
                    dateMillis = now, isPaid = true
                )
            )
        )
        val foodBudget = BudgetEntity(
            id = 1L, name = "Food Budget", limitAmount = 2000.0,
            limitAmountPaise = 200000L, categoryId = 10L, periodDays = 30
        )

        assertEquals(5000.0, state.monthIncome, 0.001)
        assertEquals(350.0, state.monthExpense, 0.001)
        assertEquals(350.0, state.budgetSpent(foodBudget), 0.001)
    }
}
