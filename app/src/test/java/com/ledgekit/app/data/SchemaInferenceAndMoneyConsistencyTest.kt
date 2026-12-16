package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SchemaInferenceAndMoneyConsistencyTest {

    @Test
    fun `inferSchemaVersionFromFingerprint distinguishes v4 from v5 accurately`() {
        // v3: no sourceOrderId, no v5 indexes
        assertEquals(
            3,
            AppDatabase.inferSchemaVersionFromFingerprint(
                hasInitialBalancePaise = false,
                hasRecurringAnchorDay = false,
                hasVaultOrdersTable = false,
                hasV5ScaleIndexes = false,
                hasSourceOrderId = false
            )
        )

        // v4: has sourceOrderId (from MIGRATION_3_4) but NOT v5 indexes (MIGRATION_4_5)
        assertEquals(
            4,
            AppDatabase.inferSchemaVersionFromFingerprint(
                hasInitialBalancePaise = false,
                hasRecurringAnchorDay = false,
                hasVaultOrdersTable = false,
                hasV5ScaleIndexes = false,
                hasSourceOrderId = true
            )
        )

        // v5: has full set of MIGRATION_4_5 scale indexes
        assertEquals(
            5,
            AppDatabase.inferSchemaVersionFromFingerprint(
                hasInitialBalancePaise = false,
                hasRecurringAnchorDay = false,
                hasVaultOrdersTable = false,
                hasV5ScaleIndexes = true,
                hasSourceOrderId = true
            )
        )

        // v8, v9, v10 progression
        assertEquals(
            8,
            AppDatabase.inferSchemaVersionFromFingerprint(
                hasInitialBalancePaise = false,
                hasRecurringAnchorDay = false,
                hasVaultOrdersTable = true,
                hasV5ScaleIndexes = true,
                hasSourceOrderId = true
            )
        )
        assertEquals(
            9,
            AppDatabase.inferSchemaVersionFromFingerprint(
                hasInitialBalancePaise = false,
                hasRecurringAnchorDay = true,
                hasVaultOrdersTable = true,
                hasV5ScaleIndexes = true,
                hasSourceOrderId = true
            )
        )
        assertEquals(
            10,
            AppDatabase.inferSchemaVersionFromFingerprint(
                hasInitialBalancePaise = true,
                hasRecurringAnchorDay = true,
                hasVaultOrdersTable = true,
                hasV5ScaleIndexes = true,
                hasSourceOrderId = true
            )
        )
        assertEquals(
            11,
            AppDatabase.inferSchemaVersionFromFingerprint(
                hasInitialBalancePaise = true,
                hasRecurringAnchorDay = true,
                hasVaultOrdersTable = true,
                hasV5ScaleIndexes = true,
                hasSourceOrderId = true,
                hasRecurringBillsTable = true
            )
        )
        assertEquals(
            12,
            AppDatabase.inferSchemaVersionFromFingerprint(
                hasInitialBalancePaise = true,
                hasRecurringAnchorDay = true,
                hasVaultOrdersTable = true,
                hasV5ScaleIndexes = true,
                hasSourceOrderId = true,
                hasRecurringBillsTable = true,
                hasV12WalletTypeDateIndex = true
            )
        )
    }

    @Test
    fun `legacy double to paise conversion is consistent across zero, negative, half-paise, and max bounds`() {
        val samples = listOf(
            0.0 to 0L,
            -0.0 to 0L,
            0.005 to 1L,
            1.005 to 101L,
            99.995 to 10_000L,
            -250.75 to -25_075L,
            999_999_999.99 to 99_999_999_999L
        )
        for ((major, expectedPaise) in samples) {
            assertEquals("Money.toPaise($major)", expectedPaise, Money.toPaise(major))
            assertEquals("MoneyPaise.fromMajor($major)", expectedPaise, MoneyPaise.fromMajor(major).minorUnits)
        }
    }

    @Test
    fun `entity effective paise accessors prefer explicit paise and fall back cleanly for legacy rows`() {
        val legacyWallet = WalletEntity(id = 1L, name = "Legacy", initialBalance = 1234.56, initialBalancePaise = 0L)
        assertEquals(123_456L, legacyWallet.effectiveInitialBalancePaise)

        val zeroWallet = WalletEntity(id = 2L, name = "Zero", initialBalance = 0.0, initialBalancePaise = 0L)
        assertEquals(0L, zeroWallet.effectiveInitialBalancePaise)

        val modernTx = TransactionEntity(
            walletId = 1L, categoryId = 1L, title = "Modern",
            amount = 50.0, amountPaise = 5_000L
        )
        assertEquals(5_000L, modernTx.effectiveAmountPaise)
    }

    @Test
    fun `syncFromMajor helpers overwrite stale pre-edit paise on edited migrated rows`() {
        val editedTx = TransactionEntity(
            id = 10L,
            walletId = 1L,
            categoryId = 2L,
            title = "Edited Coffee",
            amount = 249.50,
            amountPaise = 10_000L // stale pre-edit value (₹100.00)
        )
        val syncedTx = LedgerInvariants.syncTransactionFromMajor(editedTx)
        assertEquals(249.50, syncedTx.amount, 0.0001)
        assertEquals(24_950L, syncedTx.amountPaise)
        assertEquals(24_950L, syncedTx.effectiveAmountPaise)

        val editedWallet = WalletEntity(
            id = 1L,
            name = "Main",
            initialBalance = 5_000.75,
            initialBalancePaise = 100_000L // stale pre-edit value
        )
        val syncedWallet = LedgerInvariants.syncWalletFromMajor(editedWallet)
        assertEquals(5_000.75, syncedWallet.initialBalance, 0.0001)
        assertEquals(500_075L, syncedWallet.initialBalancePaise)
        assertEquals(500_075L, syncedWallet.effectiveInitialBalancePaise)

        val editedBudget = BudgetEntity(
            id = 3L,
            name = "Food",
            limitAmount = 12_500.00,
            limitAmountPaise = 800_000L // stale pre-edit value
        )
        val syncedBudget = LedgerInvariants.syncBudgetFromMajor(editedBudget)
        assertEquals(12_500.00, syncedBudget.limitAmount, 0.0001)
        assertEquals(1_250_000L, syncedBudget.limitAmountPaise)
        assertEquals(1_250_000L, syncedBudget.effectiveLimitAmountPaise)

        val editedGoal = GoalEntity(
            id = 4L,
            name = "Emergency Fund",
            targetAmount = 100_000.00,
            savedAmount = 25_000.25,
            targetAmountPaise = 5_000_000L, // stale
            savedAmountPaise = 1_000_000L // stale
        )
        val syncedGoal = LedgerInvariants.syncGoalFromMajor(editedGoal)
        assertEquals(100_000.00, syncedGoal.targetAmount, 0.0001)
        assertEquals(10_000_000L, syncedGoal.targetAmountPaise)
        assertEquals(25_000.25, syncedGoal.savedAmount, 0.0001)
        assertEquals(2_500_025L, syncedGoal.savedAmountPaise)
    }

    @Test
    fun `FinanceUiState computes wallet and total balances in exact paise without float drift`() {
        val w1 = LedgerInvariants.syncWalletFromMajor(WalletEntity(id = 1L, name = "UPI", initialBalance = 0.10))
        val w2 = LedgerInvariants.syncWalletFromMajor(WalletEntity(id = 2L, name = "Cash", initialBalance = 100.00))
        val now = System.currentTimeMillis() - 60_000L
        val txs = listOf(
            LedgerInvariants.syncTransactionFromMajor(
                TransactionEntity(id = 1L, walletId = 1L, categoryId = 1L, title = "Income", amount = 0.20, type = TxType.INCOME, dateMillis = now, isPaid = true)
            ),
            LedgerInvariants.syncTransactionFromMajor(
                TransactionEntity(id = 2L, walletId = 2L, categoryId = 2L, title = "Snack", amount = 19.99, type = TxType.EXPENSE, dateMillis = now, isPaid = true)
            )
        )
        val state = com.ledgekit.app.viewmodel.FinanceUiState(wallets = listOf(w1, w2), transactions = txs)
        assertEquals(0.30, state.walletBalance(w1), 0.0)
        assertEquals(80.01, state.walletBalance(w2), 0.0)
        assertEquals(80.31, state.totalBalance, 0.0)
        assertEquals(0.20, state.monthIncome, 0.0)
        assertEquals(19.99, state.monthExpense, 0.0)
    }
}
