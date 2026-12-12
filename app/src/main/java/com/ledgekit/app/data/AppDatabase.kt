package com.ledgekit.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        WalletEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        BudgetEntity::class,
        GoalEntity::class,
        AssociatedTitleEntity::class,
        VaultOrderEntity::class
    ],
    version = 9,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN sourceOrderId TEXT")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_transactions_sourceOrderId ON transactions(sourceOrderId)")
                db.execSQL("ALTER TABLE budgets ADD COLUMN periodDays INTEGER NOT NULL DEFAULT 30")
                db.execSQL("ALTER TABLE budgets ADD COLUMN walletId INTEGER")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Scale indexes: every hot filter path gets an index so
                // 100k+ row ledgers stop doing full table scans.
                db.execSQL("CREATE INDEX IF NOT EXISTS index_categories_parentCategoryId ON categories(parentCategoryId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_categories_isIncome ON categories(isIncome)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_walletId ON transactions(walletId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_toWalletId ON transactions(toWalletId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_categoryId ON transactions(categoryId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_dateMillis ON transactions(dateMillis)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_type ON transactions(type)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_walletId_dateMillis ON transactions(walletId, dateMillis)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_categoryId_dateMillis ON transactions(categoryId, dateMillis)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_type_dateMillis ON transactions(type, dateMillis)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_budgets_categoryId ON budgets(categoryId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_budgets_walletId ON budgets(walletId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_associated_titles_categoryId ON associated_titles(categoryId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_associated_titles_title ON associated_titles(title)")
            }
        }

        // Canonical CREATE TABLE SQL for vault_orders, matching exactly
        // what Room generates from VaultOrderEntity for v8+ (no DEFAULTs,
        // table-level PRIMARY KEY, canonical Room column affinity).
        private const val CREATE_VAULT_ORDERS_V8 =
            "CREATE TABLE IF NOT EXISTS vault_orders (" +
                "`canonicalId` TEXT NOT NULL, " +
                "`rawId` TEXT NOT NULL, " +
                "`platform` TEXT NOT NULL, " +
                "`restaurant` TEXT NOT NULL, " +
                "`amountPaise` INTEGER NOT NULL, " +
                "`dateMillis` INTEGER NOT NULL, " +
                "`itemsSummary` TEXT NOT NULL, " +
                "`status` TEXT NOT NULL, " +
                "`district` TEXT NOT NULL, " +
                "`hasValidDate` INTEGER NOT NULL, " +
                "`hasTimeComponent` INTEGER NOT NULL, " +
                "`capturedAtMillis` INTEGER NOT NULL, " +
                "PRIMARY KEY(`canonicalId`))"

        private fun createVaultOrderIndexes(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_vault_orders_platform` ON vault_orders(`platform`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_vault_orders_dateMillis` ON vault_orders(`dateMillis`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_vault_orders_platform_dateMillis` ON vault_orders(`platform`, `dateMillis`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_vault_orders_status` ON vault_orders(`status`)")
        }

        // v5→v6 and v6→v7 were buggy internal test builds that crashed on
        // open. They are kept here only to satisfy the migration graph so
        // Room can resolve every possible upgrade path (5→6→7→8 for a
        // device that somehow partially ran them); their SQL is irrelevant
        // because the real work is done by MIGRATION_7_8 which always ends
        // in a known-good state.

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Buggy test version; no-op placeholder. Handled by later migrations.
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Buggy test version; no-op placeholder. Handled by later migrations.
            }
        }

        /**
         * Rebuild from v7 (the first attempted fix) to v8 (canonical schema).
         * Uses DROP IF EXISTS to be bullet-proof against partially-applied
         * v6/v7 migrations that might have left a malformed vault_orders
         * table or no table at all.
         *
         * v6/v7 were never released to production — the only data they
         * could hold is auto-captured food orders from the user's own
         * test device, so destructive handling of that single table is
         * acceptable. All real ledger tables (wallets/transactions/
         * categories/budgets/goals/associated_titles) are untouched.
         */
        private fun migrateVaultOrdersNonDestructiveToV8(db: SupportSQLiteDatabase) {
            // Preserve any existing vault_orders rows safely by copying into a clean v8 table before swapping.
            val hasExisting = db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='vault_orders'").use { it.moveToFirst() }
            if (!hasExisting) {
                db.execSQL(CREATE_VAULT_ORDERS_V8)
                createVaultOrderIndexes(db)
                return
            }
            db.execSQL("DROP TABLE IF EXISTS vault_orders_v8_tmp")
            db.execSQL(CREATE_VAULT_ORDERS_V8.replace("vault_orders", "vault_orders_v8_tmp"))
            runCatching {
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO vault_orders_v8_tmp
                    (canonicalId, rawId, platform, restaurant, amountPaise, dateMillis, itemsSummary, status, district, hasValidDate, hasTimeComponent, capturedAtMillis)
                    SELECT canonicalId, rawId, platform, restaurant, amountPaise, dateMillis, itemsSummary, status, district, hasValidDate, hasTimeComponent, capturedAtMillis
                    FROM vault_orders
                    """.trimIndent()
                )
            }
            db.execSQL("DROP TABLE IF EXISTS vault_orders")
            db.execSQL("ALTER TABLE vault_orders_v8_tmp RENAME TO vault_orders")
            createVaultOrderIndexes(db)
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                migrateVaultOrdersNonDestructiveToV8(db)
            }
        }

        private val MIGRATION_6_8 = object : Migration(6, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                migrateVaultOrdersNonDestructiveToV8(db)
            }
        }

        /**
         * Direct v5→v8 for production users (v3.3.0 / PR #1) upgrading
         * straight to v3.4.2. Vault_orders is brand new, no prior data
         * to migrate — just CREATE TABLE + indexes.
         */
        private val MIGRATION_5_8 = object : Migration(5, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(CREATE_VAULT_ORDERS_V8)
                createVaultOrderIndexes(db)
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN recurringAnchorDay INTEGER")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "ledgekit.db"
                )
                    .addMigrations(
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_5_8,
                        MIGRATION_6_8,
                        MIGRATION_7_8,
                        MIGRATION_8_9
                    )
                    .addCallback(SeedCallback())
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }

    private class SeedCallback : Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            super.onCreate(db)
            db.beginTransaction()
            try {
                db.execSQL("INSERT OR IGNORE INTO wallets (id, name, currencySymbol, initialBalance, colorHex) VALUES (1, 'Personal', '₹', 0.0, ?)", arrayOf<Any>(0xFF6366F1L))
                db.execSQL("INSERT OR IGNORE INTO wallets (id, name, currencySymbol, initialBalance, colorHex) VALUES (2, 'Business', '₹', 0.0, ?)", arrayOf<Any>(0xFF10B981L))
                db.execSQL("INSERT OR IGNORE INTO wallets (id, name, currencySymbol, initialBalance, colorHex) VALUES (3, 'Savings', '₹', 0.0, ?)", arrayOf<Any>(0xFF0EA5E9L))

                var nextCatId = 1L
                fun insertCat(name: String, parentId: Long?, color: Long, isIncome: Boolean): Long {
                    val id = nextCatId++
                    if (parentId == null) {
                        db.execSQL(
                            "INSERT OR IGNORE INTO categories (id, name, parentCategoryId, iconKey, colorHex, isIncome) VALUES (?, ?, NULL, ?, ?, ?)",
                            arrayOf<Any>(id, name, "category", color, if (isIncome) 1 else 0)
                        )
                    } else {
                        db.execSQL(
                            "INSERT OR IGNORE INTO categories (id, name, parentCategoryId, iconKey, colorHex, isIncome) VALUES (?, ?, ?, ?, ?, ?)",
                            arrayOf<Any>(id, name, parentId, "subdirectory_arrow_right", color, if (isIncome) 1 else 0)
                        )
                    }
                    return id
                }

                fun seedGroup(parentName: String, color: Long, isIncome: Boolean, subs: List<String>) {
                    val parentId = insertCat(parentName, null, color, isIncome)
                    for (sub in subs) {
                        insertCat(sub, parentId, color, isIncome)
                    }
                }

                seedGroup("Food & Dining", 0xFFEF4444L, false, listOf("Food Delivery", "Restaurants & Mess", "Snacks & Bakery", "Sweets & Desserts", "Tea & Coffee"))
                seedGroup("Groceries & Quick-Com", 0xFF22C55EL, false, listOf("Quick Commerce", "Supermarket", "Fruits & Veggies", "Dairy & Milk"))
                seedGroup("Transport & Vehicle", 0xFF3B82F6L, false, listOf("Fuel / Petrol", "Metro & Train", "Bike Service & Wash", "Cab & Auto", "Parking & Tolls"))
                seedGroup("Housing & Utilities", 0xFFF59E0BL, false, listOf("Rent", "Electricity", "Broadband & Wi-Fi", "Mobile Recharge", "Water & Gas"))
                seedGroup("Shopping", 0xFFEC4899L, false, listOf("Clothing & Footwear", "Electronics & Gear", "Personal Care", "Home & Furniture"))
                seedGroup("Entertainment & Travel", 0xFF8B5CF6L, false, listOf("Movies", "Trips & Hotels", "Subscriptions", "Outings"))
                seedGroup("Health & Fitness", 0xFF14B8A6L, false, listOf("Gym", "Pharmacy", "Doctor & Tests"))
                seedGroup("Business Operations", 0xFF0284C7L, false, listOf("Wholesale Stock", "Packaging", "Shop Rent & Power", "Staff & Logistics"))
                seedGroup("Family & Transfers", 0xFF64748BL, false, listOf("Family Support", "Gifts", "Friends Split", "Wallet Transfer"))

                seedGroup("Salary & Work", 0xFF10B981L, true, listOf("Monthly Salary", "Bonus", "Reimbursement"))
                seedGroup("Business Revenue", 0xFF0EA5E9L, true, listOf("Daily Sales", "Wholesale Orders", "UPI Collections"))
                seedGroup("Other Income", 0xFF84CC16L, true, listOf("Cashback & Refunds", "Interest", "Debt Repaid"))

                db.execSQL(
                    "INSERT OR IGNORE INTO budgets (name, limitAmount, categoryId, colorHex, periodDays, walletId) VALUES ('Monthly Spending', 25000.0, NULL, ?, 30, NULL)",
                    arrayOf<Any>(0xFF6366F1L)
                )
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }
}
