package com.ledgekit.app.data

import android.database.sqlite.SQLiteConstraintException
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Real schema-to-schema MigrationTestHelper verification for Room MIGRATION_10_11:
 * 1. Validates v10 (`10.json`) -> v11 (`11.json`) schema integrity.
 * 2. Verifies legacy orphan references (e.g., dangling toWalletId, budget categoryId,
 *    associated_titles categoryId) are sanitized without failing the migration.
 * 3. Verifies foreign key enforcement on core tables (RESTRICT/SET NULL/CASCADE)
 *    and new secondary Room tables (split_groups -> split_expenses CASCADE,
 *    vehicle_profiles -> fuel_fill_entries CASCADE, weight_person_profiles -> weight_entries CASCADE).
 */
@RunWith(AndroidJUnit4::class)
class Migration10To11InstrumentedTest {

    private val dbName = "ledgekit_migration_10_11_test.db"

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
    fun migrate10To11SanitizesOrphansAddsForeignKeysAndCreatesSecondaryTables() {
        helper.createDatabase(dbName, 10).apply {
            execSQL(
                "INSERT INTO wallets (id, name, currencySymbol, initialBalance, colorHex, initialBalancePaise) " +
                    "VALUES (1, 'Personal', '₹', 5000.0, 4284704497, 500000)"
            )
            execSQL(
                "INSERT INTO categories (id, name, parentCategoryId, iconKey, colorHex, isIncome) " +
                    "VALUES (1, 'Food', NULL, 'restaurant', 4293869636, 0)"
            )
            // Transaction with a dangling toWalletId (999) that must be nulled during migration
            execSQL(
                "INSERT INTO transactions (id, walletId, toWalletId, categoryId, title, note, amount, type, dateMillis, isPaid, isRecurring, recurringDays, sourceOrderId, recurringAnchorDay, amountPaise) " +
                    "VALUES (1, 1, 999, 1, 'Masala Dosa', '', 120.0, 'EXPENSE', 1734000000000, 1, 0, 30, NULL, NULL, 12000)"
            )
            // Budget referencing a non-existent categoryId (888) -> must become NULL
            execSQL(
                "INSERT INTO budgets (id, name, limitAmount, categoryId, colorHex, periodDays, walletId, limitAmountPaise) " +
                    "VALUES (1, 'Monthly', 20000.0, 888, 4279286145, 30, 1, 2000000)"
            )
            // Associated title: one valid (cat 1) and one orphan (cat 777 -> deleted)
            execSQL("INSERT INTO associated_titles (id, title, categoryId, isExactMatch) VALUES (1, 'Swiggy', 1, 0)")
            execSQL("INSERT INTO associated_titles (id, title, categoryId, isExactMatch) VALUES (2, 'Orphan', 777, 0)")
            close()
        }

        val migrated = helper.runMigrationsAndValidate(dbName, 11, true, AppDatabase.MIGRATION_10_11)
        migrated.use { db ->
            db.execSQL("PRAGMA foreign_keys = ON")

            // 1. Verify existing rows survived & orphans were sanitized
            db.query("SELECT title, toWalletId, amountPaise FROM transactions WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Masala Dosa", c.getString(0))
                assertTrue(c.isNull(1))
                assertEquals(12_000L, c.getLong(2))
            }
            db.query("SELECT categoryId, walletId FROM budgets WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertTrue(c.isNull(0))
                assertEquals(1L, c.getLong(1))
            }
            db.query("SELECT COUNT(*) FROM associated_titles").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(1, c.getInt(0))
            }

            // 2. Verify RESTRICT FK prevents deleting a wallet that still has transactions
            try {
                db.execSQL("DELETE FROM wallets WHERE id = 1")
                fail("Expected SQLiteConstraintException due to ON DELETE RESTRICT on transactions.walletId")
            } catch (_: SQLiteConstraintException) {
                // expected
            }

            // 3. Verify new secondary tables & CASCADE foreign keys
            db.execSQL(
                "INSERT INTO split_groups (id, name, membersJson, upiId, createdAtMillis) " +
                    "VALUES ('g1', 'Goa Trip', '[\"You\",\"Sam\"]', '', 1734000000000)"
            )
            db.execSQL(
                "INSERT INTO split_expenses (id, groupId, title, amount, paidBy, splitAmongJson, customSharesJson, dateMillis, note) " +
                    "VALUES ('e1', 'g1', 'Dinner', 1200.0, 'You', '[\"You\",\"Sam\"]', '{}', 1734000000000, '')"
            )
            db.execSQL("DELETE FROM split_groups WHERE id = 'g1'")
            db.query("SELECT COUNT(*) FROM split_expenses WHERE groupId = 'g1'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(0, c.getInt(0))
            }

            db.execSQL("INSERT INTO vehicle_profiles (name, tankCapacityLiters, reserveCapacityLiters) VALUES ('My Bike', 12.0, 2.0)")
            db.execSQL(
                "INSERT INTO fuel_fill_entries (id, vehicleName, dateMillis, odometerKm, liters, amountPaid, pricePerLiter, isFullTank, isReserve, note, tripName, missedPreviousFill, estimatedMissedLiters, estimatedMissedSpend) " +
                    "VALUES ('f1', 'My Bike', 1734000000000, 12450.0, 5.0, 510.0, 102.0, 1, 0, '', '', 0, 0.0, 0.0)"
            )
            db.execSQL("DELETE FROM vehicle_profiles WHERE name = 'My Bike'")
            db.query("SELECT COUNT(*) FROM fuel_fill_entries").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(0, c.getInt(0))
            }

            db.execSQL("INSERT INTO weight_person_profiles (name, heightCm, goalWeightKg, age, gender) VALUES ('Me', 175.0, 70.0, 30, 'M')")
            db.execSQL("INSERT INTO weight_entries (id, personName, dateMillis, weightKg, note) VALUES ('w1', 'Me', 1734000000000, 72.5, '')")
            db.execSQL("DELETE FROM weight_person_profiles WHERE name = 'Me'")
            db.query("SELECT COUNT(*) FROM weight_entries").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(0, c.getInt(0))
            }

            db.execSQL(
                "INSERT INTO recurring_bills (id, name, amount, amountPaise, cycle, tag, nextDueMillis, remindDaysBefore, autoLogToLedger, walletId, categoryId, note, isActive, lastPaidMillis) " +
                    "VALUES ('b1', 'Fiber', 999.0, 99900, 'MONTHLY', 'BROADBAND', 1735000000000, 2, 0, 1, 1, '', 1, 0)"
            )
            db.query("SELECT amountPaise FROM recurring_bills WHERE id = 'b1'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(99_900L, c.getLong(0))
            }
        }
    }
}
