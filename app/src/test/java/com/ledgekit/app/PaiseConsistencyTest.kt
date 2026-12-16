package com.ledgekit.app

import com.ledgekit.app.data.BackupAndCsvManager
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.CurrencyCatalog
import com.ledgekit.app.data.OrderVaultReconciliation
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.VaultOrder
import com.ledgekit.app.data.WalletEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PaiseConsistencyTest {

    @Test
    fun csvExportAndDedupUseEffectiveAmountPaise() {
        val wallet = WalletEntity(id = 1L, name = "Personal", currencySymbol = "₹", initialBalance = 0.0, initialBalancePaise = 0L)
        val cat = CategoryEntity(id = 10L, name = "Food", isIncome = false)
        // Simulate legacy Double drift (123.4499999) while exact paise is 12345L (123.45)
        val tx = TransactionEntity(
            id = 1L,
            walletId = 1L,
            categoryId = 10L,
            title = "Swiggy Lunch",
            note = "Biryani",
            amount = 123.4499999,
            amountPaise = 12345L,
            type = TxType.EXPENSE,
            dateMillis = 1_734_260_000_000L,
            isPaid = true
        )

        val csv = BackupAndCsvManager.exportTransactionsCsv(
            transactions = listOf(tx),
            wallets = mapOf(1L to wallet),
            categories = mapOf(10L to cat)
        )
        assertTrue("CSV must format exact paise 123.45", csv.contains(",123.45,"))

        val reimported = BackupAndCsvManager.parseCsvToTransactions(
            csvText = csv,
            targetWalletId = 1L,
            categories = listOf(cat),
            wallets = listOf(wallet),
            existingTransactions = listOf(tx)
        )
        assertEquals("Exact paise dedup must skip duplicate CSV row", 0, reimported.size)
    }

    @Test
    fun currencySubtotalsUseEffectiveInitialBalancePaise() {
        val wallet = WalletEntity(
            id = 2L,
            name = "Cash",
            currencySymbol = "₹",
            initialBalance = 0.0,
            initialBalancePaise = 500_25L
        )
        val subtotals = CurrencyCatalog.computeSubtotals(
            wallets = listOf(wallet),
            balanceByWalletId = emptyMap()
        )
        assertEquals(1, subtotals.size)
        assertEquals(500.25, subtotals.first().totalBalance, 0.0001)
    }

    @Test
    fun autoMatchUsesEffectiveAmountPaise() {
        val dayMillis = 1_734_260_000_000L
        val tx = TransactionEntity(
            id = 5L,
            walletId = 1L,
            categoryId = 10L,
            title = "Swiggy Order",
            note = "",
            amount = 100.0,
            amountPaise = 299_00L,
            type = TxType.EXPENSE,
            dateMillis = dayMillis,
            isPaid = true
        )
        val order = VaultOrder(
            id = "SW_12345",
            platform = "Swiggy",
            restaurant = "Biryani House",
            amount = 299.0,
            dateMillis = dayMillis,
            itemsSummary = "",
            hasValidDate = true
        )

        val plan = OrderVaultReconciliation.planAutoMatchReconciliation(
            unmatchedOrders = listOf(order),
            allVaultOrders = listOf(order),
            allTransactions = listOf(tx)
        )
        assertEquals(1, plan.actions.size)
        assertEquals(5L, plan.actions.first().transaction.id)
    }
}
