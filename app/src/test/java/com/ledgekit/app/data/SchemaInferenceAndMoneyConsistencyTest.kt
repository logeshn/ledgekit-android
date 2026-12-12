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
}
