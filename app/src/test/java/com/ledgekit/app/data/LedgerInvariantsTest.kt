package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LedgerInvariantsTest {

    @Test
    fun `rejects self-transfers, missing wallets, and non-positive amounts`() {
        val wallets = setOf(1L, 2L)
        assertTrue(
            LedgerInvariants.validateTransfer(1L, 1L, 500_00L, wallets) is LedgerInvariants.TransferValidation.Invalid
        )
        assertTrue(
            LedgerInvariants.validateTransfer(1L, 99L, 500_00L, wallets) is LedgerInvariants.TransferValidation.Invalid
        )
        assertTrue(
            LedgerInvariants.validateTransfer(1L, 2L, 0L, wallets) is LedgerInvariants.TransferValidation.Invalid
        )
        assertTrue(
            LedgerInvariants.validateTransfer(1L, 2L, -100L, wallets) is LedgerInvariants.TransferValidation.Invalid
        )
        assertEquals(
            LedgerInvariants.TransferValidation.Valid,
            LedgerInvariants.validateTransfer(1L, 2L, 250_50L, wallets)
        )
    }

    @Test
    fun `internal transfers conserve total ledger balance across wallets`() {
        val w1 = WalletEntity(id = 1L, name = "Personal", initialBalance = 1000.0, initialBalancePaise = 100_000L)
        val w2 = WalletEntity(id = 2L, name = "Savings", initialBalance = 500.0, initialBalancePaise = 50_000L)
        val txs = listOf(
            TransactionEntity(
                id = 1L, walletId = 1L, categoryId = 1L, title = "Salary",
                amount = 2000.0, amountPaise = 200_000L, type = TxType.INCOME
            ),
            TransactionEntity(
                id = 2L, walletId = 1L, categoryId = 2L, title = "Lunch",
                amount = 150.25, amountPaise = 15_025L, type = TxType.EXPENSE
            ),
            TransactionEntity(
                id = 3L, walletId = 1L, toWalletId = 2L, categoryId = 3L, title = "Move to Savings",
                amount = 500.0, amountPaise = 50_000L, type = TxType.TRANSFER
            ),
            // Unpaid transaction must not affect settled wallet balance
            TransactionEntity(
                id = 4L, walletId = 1L, categoryId = 2L, title = "Pending Bill",
                amount = 999.0, amountPaise = 99_900L, type = TxType.EXPENSE, isPaid = false
            )
        )

        val b1 = LedgerInvariants.computeWalletBalancePaise(w1, txs)
        val b2 = LedgerInvariants.computeWalletBalancePaise(w2, txs)
        val total = LedgerInvariants.computeTotalLedgerBalancePaise(listOf(w1, w2), txs)

        // w1 = 1000 + 2000 - 150.25 - 500 = 2349.75 -> 234975 paise
        assertEquals(234_975L, b1.minorUnits)
        // w2 = 500 + 500 = 1000.00 -> 100000 paise
        assertEquals(100_000L, b2.minorUnits)
        // Total = 1500 + 2000 - 150.25 = 3349.75 -> 334975 paise (transfer cancels to 0)
        assertEquals(334_975L, total.minorUnits)
    }

    @Test
    fun `synchronizeTransactionAmounts keeps double and paise in lockstep`() {
        val legacyTx = TransactionEntity(
            walletId = 1L, categoryId = 1L, title = "Coffee",
            amount = 149.95, amountPaise = 0L
        )
        val synced = LedgerInvariants.synchronizeTransactionAmounts(legacyTx)
        assertEquals(14_995L, synced.amountPaise)
        assertEquals(149.95, synced.amount, 0.0)
    }

    @Test
    fun `idempotency key is deterministic`() {
        val k1 = LedgerInvariants.buildTransferIdempotencyKey(1L, 2L, 50_000L, 1700000000000L, "abc")
        val k2 = LedgerInvariants.buildTransferIdempotencyKey(1L, 2L, 50_000L, 1700000000000L, " abc ")
        assertEquals(k1, k2)
    }
}
