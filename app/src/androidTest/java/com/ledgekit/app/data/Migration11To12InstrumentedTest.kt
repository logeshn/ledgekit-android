package com.ledgekit.app.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Schema-to-schema MigrationTestHelper verification for Room MIGRATION_11_12:
 * 1. Validates v11 (`11.json`) -> v12 (`12.json`) schema integrity.
 * 2. Verifies legacy rows with `*_paise = 0` are backfilled from Double columns
 *    and Double columns are canonicalized to eliminate floating-point drift.
 * 3. Verifies composite index `index_transactions_walletId_type_dateMillis` exists.
 */
@RunWith(AndroidJUnit4::class)
class Migration11To12InstrumentedTest {

    private val dbName = "ledgekit_migration_11_12_test.db"

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java
    )

    @After
    fun tearDown() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        listOf("", "-wal", "-shm", "-journal").forEach { suffix ->
            ctx.getDatabasePath(dbName + suffix).delete()
        }
    }

    @Test
    fun migrate11To12BackfillsPaiseCanonicalizesDoublesAndCreatesCompositeIndex() {
        helper.createDatabase(dbName, 11).apply {
            execSQL(
                "INSERT INTO wallets (id, name, currencySymbol, initialBalance, colorHex, initialBalancePaise) " +
                    "VALUES (1, 'Personal', '₹', 1234.56, 4284704497, 0)"
            )
            execSQL(
                "INSERT INTO categories (id, name, parentCategoryId, iconKey, colorHex, isIncome) " +
                    "VALUES (1, 'Food', NULL, 'restaurant', 4293869636, 0)"
            )
            // Legacy transaction with amountPaise = 0 and drifted Double 299.5
            execSQL(
                "INSERT INTO transactions (id, walletId, toWalletId, categoryId, title, note, amount, type, dateMillis, isPaid, isRecurring, recurringDays, sourceOrderId, recurringAnchorDay, amountPaise) " +
                    "VALUES (1, 1, NULL, 1, 'Swiggy Lunch', '', 299.5, 'EXPENSE', 1734000000000, 1, 0, 30, NULL, NULL, 0)"
            )
            // Modern transaction with exact amountPaise = 50025 and drifted Double 500.2499999
            execSQL(
                "INSERT INTO transactions (id, walletId, toWalletId, categoryId, title, note, amount, type, dateMillis, isPaid, isRecurring, recurringDays, sourceOrderId, recurringAnchorDay, amountPaise) " +
                    "VALUES (2, 1, NULL, 1, 'Groceries', '', 500.2499999, 'EXPENSE', 1734100000000, 1, 0, 30, NULL, NULL, 50025)"
            )
            execSQL(
                "INSERT INTO budgets (id, name, limitAmount, categoryId, colorHex, periodDays, walletId, limitAmountPaise) " +
                    "VALUES (1, 'Food Budget', 15000.0, 1, 4279286145, 30, 1, 0)"
            )
            execSQL(
                "INSERT INTO goals (id, name, targetAmount, savedAmount, colorHex, targetAmountPaise, savedAmountPaise) " +
                    "VALUES (1, 'Trip', 50000.0, 12500.5, 4282090230, 0, 0)"
            )
            close()
        }

        val migrated = helper.runMigrationsAndValidate(dbName, 12, true, AppDatabase.MIGRATION_11_12)
        migrated.use { db ->
            db.query("SELECT initialBalancePaise, initialBalance FROM wallets WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(123_456L, c.getLong(0))
                assertEquals(1234.56, c.getDouble(1), 0.0001)
            }
            db.query("SELECT amountPaise, amount FROM transactions WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(29_950L, c.getLong(0))
                assertEquals(299.5, c.getDouble(1), 0.0001)
            }
            db.query("SELECT amountPaise, amount FROM transactions WHERE id = 2").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(50_025L, c.getLong(0))
                assertEquals(500.25, c.getDouble(1), 0.0001)
            }
            db.query("SELECT limitAmountPaise FROM budgets WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1_500_000L, c.getLong(0))
            }
            db.query("SELECT targetAmountPaise, savedAmountPaise FROM goals WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(5_000_000L, c.getLong(0))
                assertEquals(1_250_050L, c.getLong(1))
            }
            db.query(
                "SELECT 1 FROM sqlite_master WHERE type='index' AND name='index_transactions_walletId_type_dateMillis'"
            ).use { c ->
                assertTrue("Composite index must exist after MIGRATION_11_12", c.moveToFirst())
            }
        }
    }
}
