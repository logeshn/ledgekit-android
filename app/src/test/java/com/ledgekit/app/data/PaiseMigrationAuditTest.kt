package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Verifies Room v12 *_paise cutover readiness: every core entity resolves exact
 * integer minor units cleanly whether populated from *_paise or legacy Double fields.
 */
class PaiseMigrationAuditTest {

    @Test
    fun coreEntitiesResolveExactPaiseConsistently() {
        val w = WalletEntity(id = 1, name = "Bank", initialBalance = 123.45, initialBalancePaise = 12_345L)
        assertEquals(12_345L, w.effectiveInitialBalancePaise)

        val wLegacy = WalletEntity(id = 2, name = "Legacy", initialBalance = 99.95, initialBalancePaise = 0L)
        assertEquals(9_995L, wLegacy.effectiveInitialBalancePaise)

        val tx = TransactionEntity(id = 1, walletId = 1, categoryId = 1, title = "Tea", amount = 20.50, amountPaise = 2_050L, type = TxType.EXPENSE, dateMillis = 1L)
        assertEquals(2_050L, tx.effectiveAmountPaise)

        val b = BudgetEntity(id = 1, name = "Food", limitAmount = 5000.0, limitAmountPaise = 500_000L)
        assertEquals(500_000L, b.effectiveLimitAmountPaise)

        val g = GoalEntity(id = 1, name = "Bike", targetAmount = 100000.0, savedAmount = 25000.0, targetAmountPaise = 10_000_000L, savedAmountPaise = 2_500_000L)
        assertEquals(10_000_000L, g.effectiveTargetAmountPaise)
        assertEquals(2_500_000L, g.effectiveSavedAmountPaise)
    }
}
