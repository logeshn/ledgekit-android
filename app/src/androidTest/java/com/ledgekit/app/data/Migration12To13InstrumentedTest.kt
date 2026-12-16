package com.ledgekit.app.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Schema-to-schema MigrationTestHelper verification for Room MIGRATION_12_13:
 * 1. Validates v12 (`12.json`) -> v13 (`13.json`) schema integrity.
 * 2. Validates chained v10 (`10.json`) -> v11 -> v12 -> v13 upgrade path.
 * 3. Verifies legacy floating-point Double columns (`initialBalance`, `amount`, `limitAmount`,
 *    `targetAmount`, `savedAmount`) are physically dropped while all `*_paise` values,
 *    foreign keys, and composite indexes are preserved.
 */
@RunWith(AndroidJUnit4::class)
class Migration12To13InstrumentedTest {

    private val dbName12To13 = "ledgekit_migration_12_13_test.db"
    private val dbName10To13 = "ledgekit_migration_10_13_test.db"

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java
    )

    @After
    fun tearDown() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        listOf(dbName12To13, dbName10To13).forEach { name ->
            listOf("", "-wal", "-shm", "-journal").forEach { suffix ->
                ctx.getDatabasePath(name + suffix).delete()
            }
        }
    }

    private fun columnNames(db: androidx.sqlite.db.SupportSQLiteDatabase, table: String): Set<String> {
        val cols = mutableSetOf<String>()
        db.query("PRAGMA table_info($table)").use { c ->
            val nameIdx = c.getColumnIndex("name")
            while (c.moveToNext()) {
                if (nameIdx >= 0) cols.add(c.getString(nameIdx))
            }
        }
        return cols
    }

    @Test
    fun migrate12To13DropsLegacyDoubleColumnsAndPreservesPaiseData() {
        helper.createDatabase(dbName12To13, 12).apply {
            execSQL(
                "INSERT INTO wallets (id, name, currencySymbol, initialBalance, colorHex, initialBalancePaise) " +
                    "VALUES (1, 'Primary Bank', '₹', 4500.75, 4284704497, 450075)"
            )
            execSQL(
                "INSERT INTO categories (id, name, parentCategoryId, iconKey, colorHex, isIncome) " +
                    "VALUES (1, 'Food', NULL, 'restaurant', 4293869636, 0)"
            )
            execSQL(
                "INSERT INTO transactions (id, walletId, toWalletId, categoryId, title, note, amount, type, dateMillis, isPaid, isRecurring, recurringDays, sourceOrderId, recurringAnchorDay, amountPaise) " +
                    "VALUES (1, 1, NULL, 1, 'Dinner', 'Karur', 625.50, 'EXPENSE', 1734200000000, 1, 0, 30, NULL, NULL, 62550)"
            )
            execSQL(
                "INSERT INTO budgets (id, name, limitAmount, categoryId, colorHex, periodDays, walletId, limitAmountPaise) " +
                    "VALUES (1, 'Monthly Food', 12000.0, 1, 4279286145, 30, 1, 1200000)"
            )
            execSQL(
                "INSERT INTO goals (id, name, targetAmount, savedAmount, colorHex, targetAmountPaise, savedAmountPaise) " +
                    "VALUES (1, 'Emergency Fund', 100000.0, 35000.25, 4282090230, 10000000, 3500025)"
            )
            close()
        }

        val migrated = helper.runMigrationsAndValidate(dbName12To13, 13, true, AppDatabase.MIGRATION_12_13)
        migrated.use { db ->
            assertFalse("initialBalance must be dropped", "initialBalance" in columnNames(db, "wallets"))
            assertFalse("amount must be dropped", "amount" in columnNames(db, "transactions"))
            assertFalse("limitAmount must be dropped", "limitAmount" in columnNames(db, "budgets"))
            assertFalse("targetAmount must be dropped", "targetAmount" in columnNames(db, "goals"))
            assertFalse("savedAmount must be dropped", "savedAmount" in columnNames(db, "goals"))

            db.query("SELECT initialBalancePaise FROM wallets WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(450_075L, c.getLong(0))
            }
            db.query("SELECT amountPaise FROM transactions WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(62_550L, c.getLong(0))
            }
            db.query("SELECT limitAmountPaise FROM budgets WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1_200_000L, c.getLong(0))
            }
            db.query("SELECT targetAmountPaise, savedAmountPaise FROM goals WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(10_000_000L, c.getLong(0))
                assertEquals(3_500_025L, c.getLong(1))
            }
            db.query(
                "SELECT 1 FROM sqlite_master WHERE type='index' AND name='index_transactions_walletId_type_dateMillis'"
            ).use { c ->
                assertTrue("Composite index must survive MIGRATION_12_13", c.moveToFirst())
            }
        }
    }

    @Test
    fun migrateChained10To13PreservesRealUserDataEndToEnd() {
        helper.createDatabase(dbName10To13, 10).apply {
            execSQL(
                "INSERT INTO wallets (id, name, currencySymbol, initialBalance, colorHex, initialBalancePaise) " +
                    "VALUES (1, 'Kulfi Business', '₹', 9876.50, 4284704497, 0)"
            )
            execSQL(
                "INSERT INTO categories (id, name, parentCategoryId, iconKey, colorHex, isIncome) " +
                    "VALUES (1, 'Stock', NULL, 'store', 4293869636, 0)"
            )
            execSQL(
                "INSERT INTO transactions (id, walletId, toWalletId, categoryId, title, note, amount, type, dateMillis, isPaid, isRecurring, recurringDays, sourceOrderId, recurringAnchorDay, amountPaise) " +
                    "VALUES (1, 1, NULL, 1, 'Milk & Sugar', '', 1450.25, 'EXPENSE', 1734000000000, 1, 0, 30, NULL, NULL, 0)"
            )
            close()
        }

        val migrated = helper.runMigrationsAndValidate(
            dbName10To13,
            13,
            true,
            AppDatabase.MIGRATION_10_11,
            AppDatabase.MIGRATION_11_12,
            AppDatabase.MIGRATION_12_13
        )
        migrated.use { db ->
            db.query("SELECT initialBalancePaise FROM wallets WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(987_650L, c.getLong(0))
            }
            db.query("SELECT amountPaise FROM transactions WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(145_025L, c.getLong(0))
            }
        }
    }
}
