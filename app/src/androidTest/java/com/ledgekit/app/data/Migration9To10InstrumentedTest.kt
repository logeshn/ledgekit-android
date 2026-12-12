package com.ledgekit.app.data

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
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
 * Instrumented migration verification for Room MIGRATION_9_10 (`*_paise` minor-unit backfill).
 *
 * Uses [MigrationTestHelper] directly against exported Room schemas when both `9.json` and
 * `10.json` are present in `app/schemas/`, and also verifies [AppDatabase.MIGRATION_9_10]
 * against an explicit v9 SQLite table layout so CI stays green even when only `10.json` is
 * committed.
 */
@RunWith(AndroidJUnit4::class)
class Migration9To10InstrumentedTest {

    private val dbName = "ledgekit_migration_9_10_test.db"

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
    fun migrate9To10BackfillsPaiseColumnsAccurately() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val hasV9Schema = runCatching {
            instrumentation.context.assets
                .open("com.ledgekit.app.data.AppDatabase/9.json")
                .use { true }
        }.getOrDefault(false)

        if (hasV9Schema) {
            helper.createDatabase(dbName, 9).apply {
                insertSampleV9Rows(this)
                close()
            }
            val migrated = helper.runMigrationsAndValidate(dbName, 10, true, AppDatabase.MIGRATION_9_10)
            migrated.use { assertBackfilledPaise(it) }
            return
        }

        // Fallback when 9.json is not in assets: create exact v9 schema and run MIGRATION_9_10 directly.
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val config = SupportSQLiteOpenHelper.Configuration.builder(ctx)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(9) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS wallets (" +
                            "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                            "name TEXT NOT NULL, currencySymbol TEXT NOT NULL, " +
                            "initialBalance REAL NOT NULL, colorHex INTEGER NOT NULL)"
                    )
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS transactions (" +
                            "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                            "walletId INTEGER NOT NULL, toWalletId INTEGER, categoryId INTEGER NOT NULL, " +
                            "title TEXT NOT NULL, note TEXT NOT NULL, amount REAL NOT NULL, " +
                            "type TEXT NOT NULL, dateMillis INTEGER NOT NULL, isPaid INTEGER NOT NULL, " +
                            "isRecurring INTEGER NOT NULL, recurringDays INTEGER NOT NULL, " +
                            "sourceOrderId TEXT, recurringAnchorDay INTEGER)"
                    )
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS budgets (" +
                            "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                            "name TEXT NOT NULL, limitAmount REAL NOT NULL, categoryId INTEGER, " +
                            "colorHex INTEGER NOT NULL, periodDays INTEGER NOT NULL, walletId INTEGER)"
                    )
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS goals (" +
                            "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                            "name TEXT NOT NULL, targetAmount REAL NOT NULL, " +
                            "savedAmount REAL NOT NULL, colorHex INTEGER NOT NULL)"
                    )
                    insertSampleV9Rows(db)
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        val openHelper = FrameworkSQLiteOpenHelperFactory().create(config)
        openHelper.use { oh ->
            val db = oh.writableDatabase
            AppDatabase.MIGRATION_9_10.migrate(db)
            assertBackfilledPaise(db)
        }
    }

    private fun insertSampleV9Rows(db: SupportSQLiteDatabase) {
        db.execSQL(
            "INSERT INTO wallets (id, name, currencySymbol, initialBalance, colorHex) " +
                "VALUES (1, 'Main UPI', '₹', 1234.56, 4284704497)"
        )
        db.execSQL(
            "INSERT INTO transactions (id, walletId, toWalletId, categoryId, title, note, amount, type, dateMillis, isPaid, isRecurring, recurringDays, sourceOrderId, recurringAnchorDay) " +
                "VALUES (1, 1, NULL, 1, 'Filter Coffee', '', 49.95, 'EXPENSE', 1734000000000, 1, 0, 30, NULL, NULL)"
        )
        db.execSQL(
            "INSERT INTO budgets (id, name, limitAmount, categoryId, colorHex, periodDays, walletId) " +
                "VALUES (1, 'Food', 15000.50, NULL, 4279286145, 30, NULL)"
        )
        db.execSQL(
            "INSERT INTO goals (id, name, targetAmount, savedAmount, colorHex) " +
                "VALUES (1, 'Bike Fund', 95000.00, 12500.75, 4282090230)"
        )
    }

    private fun assertBackfilledPaise(db: SupportSQLiteDatabase) {
        db.query("SELECT initialBalancePaise FROM wallets WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(123_456L, c.getLong(0))
        }
        db.query("SELECT amountPaise FROM transactions WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(4_995L, c.getLong(0))
        }
        db.query("SELECT limitAmountPaise FROM budgets WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1_500_050L, c.getLong(0))
        }
        db.query("SELECT targetAmountPaise, savedAmountPaise FROM goals WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(9_500_000L, c.getLong(0))
            assertEquals(1_250_075L, c.getLong(1))
        }
    }
}
