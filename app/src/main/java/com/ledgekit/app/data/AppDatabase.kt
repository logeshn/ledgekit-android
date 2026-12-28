package com.ledgekit.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.ledgekit.app.security.LedgeKitKeystoreManager
import net.zetetic.database.sqlcipher.SQLiteDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.io.File
import java.io.RandomAccessFile

@Database(
    entities = [
        WalletEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        BudgetEntity::class,
        GoalEntity::class,
        AssociatedTitleEntity::class,
        VaultOrderEntity::class,
        RecurringBillEntity::class,
        SplitGroupEntity::class,
        SplitExpenseEntity::class,
        SplitSettlementEntity::class,
        VehicleProfileEntity::class,
        FuelFillEntryEntity::class,
        WeightPersonProfileEntity::class,
        WeightEntryEntity::class
    ],
    version = 14,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao
    abstract fun secondaryDao(): SecondaryDao

    companion object {
        const val DB_NAME = "ledgekit.db"
        private val SQLITE_PLAINTEXT_HEADER = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)

        @Volatile
        private var INSTANCE: AppDatabase? = null

        @Volatile
        private var sqlCipherLoaded = false

        @Volatile
        var isEncryptionActive: Boolean = false
            private set

        @Volatile
        var lastEncryptionError: String? = null
            private set

        private fun ensureSqlCipherLoaded() {
            if (!sqlCipherLoaded) {
                synchronized(this) {
                    if (!sqlCipherLoaded) {
                        System.loadLibrary("sqlcipher")
                        sqlCipherLoaded = true
                    }
                }
            }
        }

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

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) = Unit
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) = Unit
        }

        private fun migrateVaultOrdersNonDestructiveToV8(db: SupportSQLiteDatabase) {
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

        /**
         * Room v9 -> v10: Add exact integer minor-unit (paise) columns to all core
         * monetary tables and backfill from existing Double values without data loss.
         */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE wallets ADD COLUMN initialBalancePaise INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE wallets SET initialBalancePaise = CAST(ROUND(initialBalance * 100.0) AS INTEGER)")

                db.execSQL("ALTER TABLE transactions ADD COLUMN amountPaise INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE transactions SET amountPaise = CAST(ROUND(amount * 100.0) AS INTEGER)")

                db.execSQL("ALTER TABLE budgets ADD COLUMN limitAmountPaise INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE budgets SET limitAmountPaise = CAST(ROUND(limitAmount * 100.0) AS INTEGER)")

                db.execSQL("ALTER TABLE goals ADD COLUMN targetAmountPaise INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE goals ADD COLUMN savedAmountPaise INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "UPDATE goals SET targetAmountPaise = CAST(ROUND(targetAmount * 100.0) AS INTEGER), " +
                        "savedAmountPaise = CAST(ROUND(savedAmount * 100.0) AS INTEGER)"
                )
            }
        }

        /**
         * Room v10 -> v11:
         * 1. Add foreign key constraints to transactions, budgets, and associated_titles
         *    (sanitizing any legacy orphan references before table rebuild so upgrades never fail).
         * 2. Create indexed Room tables with foreign keys for RecurringBills, SplitBills,
         *    MileageStore, and WeightTrackerStore.
         */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // --- 1. Sanitize legacy orphan references before enabling FK constraints ---
                db.execSQL("DELETE FROM associated_titles WHERE categoryId NOT IN (SELECT id FROM categories)")
                db.execSQL("UPDATE budgets SET categoryId = NULL WHERE categoryId IS NOT NULL AND categoryId NOT IN (SELECT id FROM categories)")
                db.execSQL("UPDATE budgets SET walletId = NULL WHERE walletId IS NOT NULL AND walletId NOT IN (SELECT id FROM wallets)")
                db.execSQL("UPDATE transactions SET toWalletId = NULL WHERE toWalletId IS NOT NULL AND toWalletId NOT IN (SELECT id FROM wallets)")

                val hasWallets = db.query("SELECT 1 FROM wallets LIMIT 1").use { it.moveToFirst() }
                if (hasWallets) {
                    db.execSQL("UPDATE transactions SET walletId = (SELECT MIN(id) FROM wallets) WHERE walletId NOT IN (SELECT id FROM wallets)")
                } else {
                    db.execSQL("DELETE FROM transactions")
                }
                val hasCategories = db.query("SELECT 1 FROM categories LIMIT 1").use { it.moveToFirst() }
                if (hasCategories) {
                    db.execSQL("UPDATE transactions SET categoryId = (SELECT MIN(id) FROM categories) WHERE categoryId NOT IN (SELECT id FROM categories)")
                } else {
                    db.execSQL("DELETE FROM transactions")
                }

                // --- 2. Rebuild associated_titles with FK -> categories(id) ON DELETE CASCADE ---
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `associated_titles_v11` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`categoryId` INTEGER NOT NULL, " +
                        "`isExactMatch` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "INSERT INTO `associated_titles_v11` (`id`, `title`, `categoryId`, `isExactMatch`) " +
                        "SELECT `id`, `title`, `categoryId`, `isExactMatch` FROM `associated_titles`"
                )
                db.execSQL("DROP TABLE `associated_titles`")
                db.execSQL("ALTER TABLE `associated_titles_v11` RENAME TO `associated_titles`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_associated_titles_categoryId` ON `associated_titles` (`categoryId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_associated_titles_title` ON `associated_titles` (`title`)")

                // --- 3. Rebuild budgets with FKs -> categories(id) & wallets(id) ON DELETE SET NULL ---
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `budgets_v11` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`limitAmount` REAL NOT NULL, " +
                        "`categoryId` INTEGER, " +
                        "`colorHex` INTEGER NOT NULL, " +
                        "`periodDays` INTEGER NOT NULL, " +
                        "`walletId` INTEGER, " +
                        "`limitAmountPaise` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL, " +
                        "FOREIGN KEY(`walletId`) REFERENCES `wallets`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)"
                )
                db.execSQL(
                    "INSERT INTO `budgets_v11` (`id`, `name`, `limitAmount`, `categoryId`, `colorHex`, `periodDays`, `walletId`, `limitAmountPaise`) " +
                        "SELECT `id`, `name`, `limitAmount`, `categoryId`, `colorHex`, `periodDays`, `walletId`, `limitAmountPaise` FROM `budgets`"
                )
                db.execSQL("DROP TABLE `budgets`")
                db.execSQL("ALTER TABLE `budgets_v11` RENAME TO `budgets`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_budgets_categoryId` ON `budgets` (`categoryId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_budgets_walletId` ON `budgets` (`walletId`)")

                // --- 4. Rebuild transactions with FKs -> wallets(id) & categories(id) ---
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `transactions_v11` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`walletId` INTEGER NOT NULL, " +
                        "`toWalletId` INTEGER, " +
                        "`categoryId` INTEGER NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`note` TEXT NOT NULL, " +
                        "`amount` REAL NOT NULL, " +
                        "`type` TEXT NOT NULL, " +
                        "`dateMillis` INTEGER NOT NULL, " +
                        "`isPaid` INTEGER NOT NULL, " +
                        "`isRecurring` INTEGER NOT NULL, " +
                        "`recurringDays` INTEGER NOT NULL, " +
                        "`sourceOrderId` TEXT, " +
                        "`recurringAnchorDay` INTEGER, " +
                        "`amountPaise` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`walletId`) REFERENCES `wallets`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT, " +
                        "FOREIGN KEY(`toWalletId`) REFERENCES `wallets`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL, " +
                        "FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT)"
                )
                db.execSQL(
                    "INSERT INTO `transactions_v11` (`id`, `walletId`, `toWalletId`, `categoryId`, `title`, `note`, `amount`, `type`, `dateMillis`, `isPaid`, `isRecurring`, `recurringDays`, `sourceOrderId`, `recurringAnchorDay`, `amountPaise`) " +
                        "SELECT `id`, `walletId`, `toWalletId`, `categoryId`, `title`, `note`, `amount`, `type`, `dateMillis`, `isPaid`, `isRecurring`, `recurringDays`, `sourceOrderId`, `recurringAnchorDay`, `amountPaise` FROM `transactions`"
                )
                db.execSQL("DROP TABLE `transactions`")
                db.execSQL("ALTER TABLE `transactions_v11` RENAME TO `transactions`")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_transactions_sourceOrderId` ON `transactions` (`sourceOrderId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_walletId` ON `transactions` (`walletId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_toWalletId` ON `transactions` (`toWalletId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_categoryId` ON `transactions` (`categoryId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_dateMillis` ON `transactions` (`dateMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_type` ON `transactions` (`type`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_walletId_dateMillis` ON `transactions` (`walletId`, `dateMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_categoryId_dateMillis` ON `transactions` (`categoryId`, `dateMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_type_dateMillis` ON `transactions` (`type`, `dateMillis`)")

                // --- 5. Secondary store tables (RecurringBills, SplitBills, Mileage, WeightTracker) ---
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `recurring_bills` (" +
                        "`id` TEXT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`amount` REAL NOT NULL, " +
                        "`amountPaise` INTEGER NOT NULL, " +
                        "`cycle` TEXT NOT NULL, " +
                        "`tag` TEXT NOT NULL, " +
                        "`nextDueMillis` INTEGER NOT NULL, " +
                        "`remindDaysBefore` INTEGER NOT NULL, " +
                        "`autoLogToLedger` INTEGER NOT NULL, " +
                        "`walletId` INTEGER NOT NULL, " +
                        "`categoryId` INTEGER NOT NULL, " +
                        "`note` TEXT NOT NULL, " +
                        "`isActive` INTEGER NOT NULL, " +
                        "`lastPaidMillis` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_bills_nextDueMillis` ON `recurring_bills` (`nextDueMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_bills_isActive` ON `recurring_bills` (`isActive`)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `split_groups` (" +
                        "`id` TEXT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`membersJson` TEXT NOT NULL, " +
                        "`upiId` TEXT NOT NULL, " +
                        "`createdAtMillis` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_split_groups_createdAtMillis` ON `split_groups` (`createdAtMillis`)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `split_expenses` (" +
                        "`id` TEXT NOT NULL, " +
                        "`groupId` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`amount` REAL NOT NULL, " +
                        "`paidBy` TEXT NOT NULL, " +
                        "`splitAmongJson` TEXT NOT NULL, " +
                        "`customSharesJson` TEXT NOT NULL, " +
                        "`dateMillis` INTEGER NOT NULL, " +
                        "`note` TEXT NOT NULL, " +
                        "PRIMARY KEY(`id`), " +
                        "FOREIGN KEY(`groupId`) REFERENCES `split_groups`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_split_expenses_groupId` ON `split_expenses` (`groupId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_split_expenses_dateMillis` ON `split_expenses` (`dateMillis`)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `split_settlements` (" +
                        "`id` TEXT NOT NULL, " +
                        "`groupId` TEXT NOT NULL, " +
                        "`fromMember` TEXT NOT NULL, " +
                        "`toMember` TEXT NOT NULL, " +
                        "`amount` REAL NOT NULL, " +
                        "`dateMillis` INTEGER NOT NULL, " +
                        "`loggedToWallet` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`), " +
                        "FOREIGN KEY(`groupId`) REFERENCES `split_groups`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_split_settlements_groupId` ON `split_settlements` (`groupId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_split_settlements_dateMillis` ON `split_settlements` (`dateMillis`)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `vehicle_profiles` (" +
                        "`name` TEXT NOT NULL, " +
                        "`tankCapacityLiters` REAL NOT NULL, " +
                        "`reserveCapacityLiters` REAL NOT NULL, " +
                        "PRIMARY KEY(`name`))"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `fuel_fill_entries` (" +
                        "`id` TEXT NOT NULL, " +
                        "`vehicleName` TEXT NOT NULL, " +
                        "`dateMillis` INTEGER NOT NULL, " +
                        "`odometerKm` REAL NOT NULL, " +
                        "`liters` REAL NOT NULL, " +
                        "`amountPaid` REAL NOT NULL, " +
                        "`pricePerLiter` REAL NOT NULL, " +
                        "`isFullTank` INTEGER NOT NULL, " +
                        "`isReserve` INTEGER NOT NULL, " +
                        "`note` TEXT NOT NULL, " +
                        "`tripName` TEXT NOT NULL, " +
                        "`missedPreviousFill` INTEGER NOT NULL, " +
                        "`estimatedMissedLiters` REAL NOT NULL, " +
                        "`estimatedMissedSpend` REAL NOT NULL, " +
                        "PRIMARY KEY(`id`), " +
                        "FOREIGN KEY(`vehicleName`) REFERENCES `vehicle_profiles`(`name`) ON UPDATE CASCADE ON DELETE CASCADE)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fuel_fill_entries_vehicleName` ON `fuel_fill_entries` (`vehicleName`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fuel_fill_entries_dateMillis` ON `fuel_fill_entries` (`dateMillis`)")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `weight_person_profiles` (" +
                        "`name` TEXT NOT NULL, " +
                        "`heightCm` REAL NOT NULL, " +
                        "`goalWeightKg` REAL NOT NULL, " +
                        "`age` INTEGER NOT NULL, " +
                        "`gender` TEXT NOT NULL, " +
                        "PRIMARY KEY(`name`))"
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `weight_entries` (" +
                        "`id` TEXT NOT NULL, " +
                        "`personName` TEXT NOT NULL, " +
                        "`dateMillis` INTEGER NOT NULL, " +
                        "`weightKg` REAL NOT NULL, " +
                        "`note` TEXT NOT NULL, " +
                        "PRIMARY KEY(`id`), " +
                        "FOREIGN KEY(`personName`) REFERENCES `weight_person_profiles`(`name`) ON UPDATE CASCADE ON DELETE CASCADE)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_weight_entries_personName` ON `weight_entries` (`personName`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_weight_entries_dateMillis` ON `weight_entries` (`dateMillis`)")
            }
        }

        /**
         * Room v11 -> v12:
         * 1. Canonicalizes and backfills all exact integer `*_paise` columns across
         *    wallets, transactions, budgets, and goals, and aligns legacy Double columns
         *    to eliminate floating-point drift in SQLite.
         * 2. Adds composite index `index_transactions_walletId_type_dateMillis` to speed up
         *    wallet-scoped P&L and Analytics SQL range aggregations.
         */
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "UPDATE wallets SET initialBalancePaise = CAST(ROUND(initialBalance * 100.0) AS INTEGER) " +
                        "WHERE initialBalancePaise = 0 AND initialBalance != 0.0"
                )
                db.execSQL("UPDATE wallets SET initialBalance = initialBalancePaise / 100.0")

                db.execSQL(
                    "UPDATE transactions SET amountPaise = CAST(ROUND(amount * 100.0) AS INTEGER) " +
                        "WHERE amountPaise = 0 AND amount != 0.0"
                )
                db.execSQL("UPDATE transactions SET amount = amountPaise / 100.0")

                db.execSQL(
                    "UPDATE budgets SET limitAmountPaise = CAST(ROUND(limitAmount * 100.0) AS INTEGER) " +
                        "WHERE limitAmountPaise = 0 AND limitAmount != 0.0"
                )
                db.execSQL("UPDATE budgets SET limitAmount = limitAmountPaise / 100.0")

                db.execSQL(
                    "UPDATE goals SET targetAmountPaise = CAST(ROUND(targetAmount * 100.0) AS INTEGER) " +
                        "WHERE targetAmountPaise = 0 AND targetAmount != 0.0"
                )
                db.execSQL(
                    "UPDATE goals SET savedAmountPaise = CAST(ROUND(savedAmount * 100.0) AS INTEGER) " +
                        "WHERE savedAmountPaise = 0 AND savedAmount != 0.0"
                )
                db.execSQL("UPDATE goals SET targetAmount = targetAmountPaise / 100.0, savedAmount = savedAmountPaise / 100.0")

                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transactions_walletId_type_dateMillis` " +
                        "ON `transactions` (`walletId`, `type`, `dateMillis`)"
                )
            }
        }



        /**
         * Room v12 -> v13:
         * Physically drops legacy floating-point Double columns (`initialBalance`, `amount`,
         * `limitAmount`, `targetAmount`, `savedAmount`) across wallets, transactions, budgets,
         * and goals so exact integer `*_paise` columns are the single persisted source of truth.
         */
        /**
         * Room v13 -> v14:
         * Adds optional nullable `waistCm` column to `weight_entries` for discreet waist tracking.
         */
        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `weight_entries` ADD COLUMN `waistCm` REAL DEFAULT NULL")
            }
        }

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Belt-and-suspenders backfill before dropping legacy columns
                db.execSQL(
                    "UPDATE wallets SET initialBalancePaise = CAST(ROUND(initialBalance * 100.0) AS INTEGER) " +
                        "WHERE initialBalancePaise = 0 AND initialBalance != 0.0"
                )
                db.execSQL(
                    "UPDATE transactions SET amountPaise = CAST(ROUND(amount * 100.0) AS INTEGER) " +
                        "WHERE amountPaise = 0 AND amount != 0.0"
                )
                db.execSQL(
                    "UPDATE budgets SET limitAmountPaise = CAST(ROUND(limitAmount * 100.0) AS INTEGER) " +
                        "WHERE limitAmountPaise = 0 AND limitAmount != 0.0"
                )
                db.execSQL(
                    "UPDATE goals SET targetAmountPaise = CAST(ROUND(targetAmount * 100.0) AS INTEGER) " +
                        "WHERE targetAmountPaise = 0 AND targetAmount != 0.0"
                )
                db.execSQL(
                    "UPDATE goals SET savedAmountPaise = CAST(ROUND(savedAmount * 100.0) AS INTEGER) " +
                        "WHERE savedAmountPaise = 0 AND savedAmount != 0.0"
                )

                // 1. Rebuild wallets without initialBalance
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `wallets_v13` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`currencySymbol` TEXT NOT NULL, " +
                        "`colorHex` INTEGER NOT NULL, " +
                        "`initialBalancePaise` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "INSERT INTO `wallets_v13` (`id`, `name`, `currencySymbol`, `colorHex`, `initialBalancePaise`) " +
                        "SELECT `id`, `name`, `currencySymbol`, `colorHex`, `initialBalancePaise` FROM `wallets`"
                )
                db.execSQL("DROP TABLE `wallets`")
                db.execSQL("ALTER TABLE `wallets_v13` RENAME TO `wallets`")

                // 2. Rebuild goals without targetAmount & savedAmount
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `goals_v13` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`colorHex` INTEGER NOT NULL, " +
                        "`targetAmountPaise` INTEGER NOT NULL, " +
                        "`savedAmountPaise` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "INSERT INTO `goals_v13` (`id`, `name`, `colorHex`, `targetAmountPaise`, `savedAmountPaise`) " +
                        "SELECT `id`, `name`, `colorHex`, `targetAmountPaise`, `savedAmountPaise` FROM `goals`"
                )
                db.execSQL("DROP TABLE `goals`")
                db.execSQL("ALTER TABLE `goals_v13` RENAME TO `goals`")

                // 3. Rebuild budgets without limitAmount (preserving FKs and indexes)
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `budgets_v13` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`categoryId` INTEGER, " +
                        "`colorHex` INTEGER NOT NULL, " +
                        "`periodDays` INTEGER NOT NULL, " +
                        "`walletId` INTEGER, " +
                        "`limitAmountPaise` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL, " +
                        "FOREIGN KEY(`walletId`) REFERENCES `wallets`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL)"
                )
                db.execSQL(
                    "INSERT INTO `budgets_v13` (`id`, `name`, `categoryId`, `colorHex`, `periodDays`, `walletId`, `limitAmountPaise`) " +
                        "SELECT `id`, `name`, `categoryId`, `colorHex`, `periodDays`, `walletId`, `limitAmountPaise` FROM `budgets`"
                )
                db.execSQL("DROP TABLE `budgets`")
                db.execSQL("ALTER TABLE `budgets_v13` RENAME TO `budgets`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_budgets_categoryId` ON `budgets` (`categoryId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_budgets_walletId` ON `budgets` (`walletId`)")

                // 4. Rebuild transactions without amount (preserving all 3 FKs and 10 indexes)
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `transactions_v13` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`walletId` INTEGER NOT NULL, " +
                        "`toWalletId` INTEGER, " +
                        "`categoryId` INTEGER NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`note` TEXT NOT NULL, " +
                        "`type` TEXT NOT NULL, " +
                        "`dateMillis` INTEGER NOT NULL, " +
                        "`isPaid` INTEGER NOT NULL, " +
                        "`isRecurring` INTEGER NOT NULL, " +
                        "`recurringDays` INTEGER NOT NULL, " +
                        "`sourceOrderId` TEXT, " +
                        "`recurringAnchorDay` INTEGER, " +
                        "`amountPaise` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`walletId`) REFERENCES `wallets`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT, " +
                        "FOREIGN KEY(`toWalletId`) REFERENCES `wallets`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL, " +
                        "FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT)"
                )
                db.execSQL(
                    "INSERT INTO `transactions_v13` (`id`, `walletId`, `toWalletId`, `categoryId`, `title`, `note`, `type`, `dateMillis`, `isPaid`, `isRecurring`, `recurringDays`, `sourceOrderId`, `recurringAnchorDay`, `amountPaise`) " +
                        "SELECT `id`, `walletId`, `toWalletId`, `categoryId`, `title`, `note`, `type`, `dateMillis`, `isPaid`, `isRecurring`, `recurringDays`, `sourceOrderId`, `recurringAnchorDay`, `amountPaise` FROM `transactions`"
                )
                db.execSQL("DROP TABLE `transactions`")
                db.execSQL("ALTER TABLE `transactions_v13` RENAME TO `transactions`")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_transactions_sourceOrderId` ON `transactions` (`sourceOrderId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_walletId` ON `transactions` (`walletId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_toWalletId` ON `transactions` (`toWalletId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_categoryId` ON `transactions` (`categoryId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_dateMillis` ON `transactions` (`dateMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_type` ON `transactions` (`type`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_walletId_dateMillis` ON `transactions` (`walletId`, `dateMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_categoryId_dateMillis` ON `transactions` (`categoryId`, `dateMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_type_dateMillis` ON `transactions` (`type`, `dateMillis`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_walletId_type_dateMillis` ON `transactions` (`walletId`, `type`, `dateMillis`)")
            }
        }

        private fun isPlaintextSqliteFile(file: File): Boolean {
            if (!file.exists() || file.length() < SQLITE_PLAINTEXT_HEADER.size) return false
            return runCatching {
                val header = ByteArray(SQLITE_PLAINTEXT_HEADER.size)
                RandomAccessFile(file, "r").use { raf ->
                    raf.readFully(header)
                }
                header.contentEquals(SQLITE_PLAINTEXT_HEADER)
            }.getOrDefault(false)
        }

        private fun deleteSidecarFiles(parent: File, baseName: String) {
            File(parent, "$baseName-wal").delete()
            File(parent, "$baseName-shm").delete()
            File(parent, "$baseName-journal").delete()
        }

        private fun tableExists(db: SQLiteDatabase, tableName: String): Boolean {
            // IMPORTANT: In sqlcipher-android 4.x, rawQuery takes varargs (Object...);
            // passing arrayOf(...) wraps the array as 1 argument. Pass varargs directly!
            return db.rawQuery(
                "SELECT 1 FROM sqlite_master WHERE type='table' AND name=?",
                tableName
            ).use { it.moveToFirst() }
        }

        private fun indexExists(db: SQLiteDatabase, indexName: String): Boolean {
            return db.rawQuery(
                "SELECT 1 FROM sqlite_master WHERE type='index' AND name=?",
                indexName
            ).use { it.moveToFirst() }
        }

        private val V5_REQUIRED_INDEXES = listOf(
            "index_categories_parentCategoryId",
            "index_categories_isIncome",
            "index_transactions_walletId",
            "index_transactions_toWalletId",
            "index_transactions_categoryId",
            "index_transactions_dateMillis",
            "index_transactions_type",
            "index_transactions_walletId_dateMillis",
            "index_transactions_categoryId_dateMillis",
            "index_transactions_type_dateMillis",
            "index_budgets_categoryId",
            "index_budgets_walletId",
            "index_associated_titles_categoryId",
            "index_associated_titles_title"
        )

        internal fun inferSchemaVersionFromFingerprint(
            hasInitialBalancePaise: Boolean,
            hasRecurringAnchorDay: Boolean,
            hasVaultOrdersTable: Boolean,
            hasV5ScaleIndexes: Boolean,
            hasSourceOrderId: Boolean,
            hasRecurringBillsTable: Boolean = false,
            hasV12WalletTypeDateIndex: Boolean = false,
            hasLegacyAmountColumn: Boolean = true
        ): Int = when {
            hasV12WalletTypeDateIndex && !hasLegacyAmountColumn -> 13
            hasV12WalletTypeDateIndex -> 12
            hasRecurringBillsTable -> 11
            hasInitialBalancePaise -> 10
            hasRecurringAnchorDay -> 9
            hasVaultOrdersTable -> 8
            hasV5ScaleIndexes -> 5
            hasSourceOrderId -> 4
            else -> 3
        }

        private fun columnExists(db: SQLiteDatabase, tableName: String, columnName: String): Boolean {
            return db.rawQuery("PRAGMA table_info($tableName)", null).use { c ->
                val nameIdx = c.getColumnIndex("name")
                var found = false
                while (c.moveToNext()) {
                    if (nameIdx >= 0 && c.getString(nameIdx).equals(columnName, ignoreCase = true)) {
                        found = true
                        break
                    }
                }
                found
            }
        }

        /**
         * Self-heals any encrypted DB that was exported without copying PRAGMA user_version
         * (leaving user_version = 0 while tables already exist, which would otherwise crash Room
         * with "table wallets already exists").
         */
        private fun repairEncryptedSchemaVersionIfZero(dbFile: File, passphrase: String) {
            if (!dbFile.exists() || dbFile.length() == 0L || isPlaintextSqliteFile(dbFile)) return
            runCatching {
                val encDb = SQLiteDatabase.openDatabase(
                    dbFile.absolutePath,
                    passphrase,
                    null,
                    SQLiteDatabase.OPEN_READWRITE,
                    null,
                    null
                )
                try {
                    if (encDb.version == 0 && tableExists(encDb, "wallets")) {
                        val hasV5Indexes = V5_REQUIRED_INDEXES.all { idx -> indexExists(encDb, idx) }
                        val inferredVersion = inferSchemaVersionFromFingerprint(
                            hasInitialBalancePaise = columnExists(encDb, "wallets", "initialBalancePaise"),
                            hasRecurringAnchorDay = columnExists(encDb, "transactions", "recurringAnchorDay"),
                            hasVaultOrdersTable = tableExists(encDb, "vault_orders"),
                            hasV5ScaleIndexes = hasV5Indexes,
                            hasSourceOrderId = columnExists(encDb, "transactions", "sourceOrderId"),
                            hasRecurringBillsTable = tableExists(encDb, "recurring_bills"),
                            hasV12WalletTypeDateIndex = indexExists(encDb, "index_transactions_walletId_type_dateMillis"),
                            hasLegacyAmountColumn = columnExists(encDb, "transactions", "amount")
                        )
                        encDb.version = inferredVersion
                        AppLogger.info("Repaired encrypted database user_version from 0 to $inferredVersion.")
                    }
                } finally {
                    encDb.close()
                }
            }.onFailure { err ->
                AppLogger.warn("Encrypted schema version check skipped", err)
            }
        }

        /**
         * One-time, crash-safe migration from an existing plaintext Room SQLite file
         * to an encrypted SQLCipher database using `sqlcipher_export`.
         * Flushes WAL first, preserves PRAGMA user_version so Room runs MIGRATION_9_10
         * cleanly, verifies the exported DB, and keeps `.pre_encrypt_bak` until swap succeeds.
         */
        private fun migratePlaintextDatabaseIfNeeded(context: Context, passphrase: String) {
            migratePlaintextFileToSqlCipher(context.getDatabasePath(DB_NAME), passphrase)
        }

        internal fun migratePlaintextFileToSqlCipher(dbFile: File, passphrase: String) {
            val parent = dbFile.parentFile ?: return
            if (!parent.exists()) parent.mkdirs()
            val dbName = dbFile.name
            val backupFile = File(parent, "$dbName.pre_encrypt_bak")

            if ((!dbFile.exists() || dbFile.length() == 0L) && backupFile.exists() && backupFile.length() > 0L) {
                backupFile.copyTo(dbFile, overwrite = true)
            }
            if (!isPlaintextSqliteFile(dbFile)) return

            val tmpEncrypted = File(parent, "$dbName.sqlcipher_tmp")

            runCatching {
                if (tmpEncrypted.exists()) tmpEncrypted.delete()
                deleteSidecarFiles(parent, tmpEncrypted.name)

                // Step 1: Checkpoint WAL and close source DB FIRST so dbFile is completely
                // self-contained on disk BEFORE creating the pre-encrypt safety backup copy.
                val originalVersion: Int
                val checkpointDb = SQLiteDatabase.openDatabase(
                    dbFile.absolutePath,
                    "",
                    null,
                    SQLiteDatabase.OPEN_READWRITE,
                    null,
                    null
                )
                try {
                    runCatching {
                        checkpointDb.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
                        checkpointDb.rawQuery("PRAGMA journal_mode = DELETE", null).use { it.moveToFirst() }
                    }
                    originalVersion = checkpointDb.version
                } finally {
                    checkpointDb.close()
                }

                // Step 2: Copy the now-checkpointed, consistent plaintext DB as safety backup.
                dbFile.copyTo(backupFile, overwrite = true)

                // Step 3: Export plaintext DB into temporary SQLCipher-encrypted DB.
                // CREATE_IF_NECESSARY is required so ATTACH DATABASE inherits SQLITE_OPEN_CREATE
                // and can create the new temporary encrypted file without SQLITE_CANTOPEN (code 14).
                val plainDb = SQLiteDatabase.openDatabase(
                    dbFile.absolutePath,
                    "",
                    null,
                    SQLiteDatabase.OPEN_READWRITE or SQLiteDatabase.CREATE_IF_NECESSARY,
                    null,
                    null
                )
                try {
                    val escapedTmp = tmpEncrypted.absolutePath.replace("'", "''")
                    val escapedKey = passphrase.replace("'", "''")
                    plainDb.execSQL("ATTACH DATABASE '$escapedTmp' AS encrypted KEY '$escapedKey';")
                    // Pass null (not emptyArray()) so sqlcipher-android 4.x does not bind 1 arg to a 0-arg query
                    plainDb.rawQuery("SELECT sqlcipher_export('encrypted')", null).use { it.moveToFirst() }
                    plainDb.execSQL("DETACH DATABASE encrypted;")
                } finally {
                    plainDb.close()
                }

                if (!tmpEncrypted.exists() || tmpEncrypted.length() == 0L) {
                    throw IllegalStateException("SQLCipher export produced an empty database file.")
                }

                // sqlcipher_export does NOT copy PRAGMA user_version — copy it explicitly
                // and verify the encrypted DB opens cleanly before replacing the plaintext file.
                val verifyDb = SQLiteDatabase.openDatabase(
                    tmpEncrypted.absolutePath,
                    passphrase,
                    null,
                    SQLiteDatabase.OPEN_READWRITE,
                    null,
                    null
                )
                try {
                    val tableCount = verifyDb.rawQuery(
                        "SELECT count(*) FROM sqlite_master WHERE type='table'",
                        null
                    ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
                    if (tableCount <= 0) {
                        throw IllegalStateException("Encrypted database verification failed (0 tables).")
                    }
                    if (originalVersion > 0) {
                        verifyDb.version = originalVersion
                    }
                } finally {
                    verifyDb.close()
                }

                deleteSidecarFiles(parent, dbName)
                deleteSidecarFiles(parent, tmpEncrypted.name)
                if (!dbFile.delete()) {
                    throw IllegalStateException("Could not remove plaintext database file during encryption swap.")
                }
                if (!tmpEncrypted.renameTo(dbFile)) {
                    tmpEncrypted.copyTo(dbFile, overwrite = true)
                    tmpEncrypted.delete()
                }
                backupFile.delete()
                AppLogger.info("Migrated plaintext LedgeKit database (v$originalVersion) to SQLCipher encryption.")
            }.onFailure { err ->
                AppLogger.warn("SQLCipher plaintext migration failed; restoring original database", err)
                if (tmpEncrypted.exists()) tmpEncrypted.delete()
                deleteSidecarFiles(parent, tmpEncrypted.name)
                if (!dbFile.exists() && backupFile.exists()) {
                    backupFile.copyTo(dbFile, overwrite = true)
                }
                throw err
            }
        }

        private fun baseRoomBuilder(appCtx: Context): RoomDatabase.Builder<AppDatabase> =
            Room.databaseBuilder(appCtx, AppDatabase::class.java, DB_NAME)
                .addMigrations(
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_5_8,
                    MIGRATION_6_8,
                    MIGRATION_7_8,
                    MIGRATION_8_9,
                    MIGRATION_9_10,
                    MIGRATION_10_11,
                    MIGRATION_11_12,
                    MIGRATION_12_13,
                    MIGRATION_13_14
                )
                .addCallback(SeedCallback())

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildEncryptedInstance(context.applicationContext).also {
                    INSTANCE = it
                }
            }
        }

        private fun buildEncryptedInstance(appCtx: Context): AppDatabase {
            val dbFile = appCtx.getDatabasePath(DB_NAME)
            return try {
                ensureSqlCipherLoaded()
                val isPlaintextOrFresh = !dbFile.exists() || dbFile.length() == 0L || isPlaintextSqliteFile(dbFile)
                val passphrase = LedgeKitKeystoreManager.getOrCreateDatabasePassphrase(
                    context = appCtx,
                    canRegenerateIfCorrupt = isPlaintextOrFresh
                )
                migratePlaintextDatabaseIfNeeded(appCtx, passphrase)
                repairEncryptedSchemaVersionIfZero(dbFile, passphrase)
                // IMPORTANT: Do NOT zero this ByteArray before Room opens lazily —
                // SupportOpenHelperFactory retains a reference to the array.
                val factory = SupportOpenHelperFactory(passphrase.toByteArray(Charsets.UTF_8))
                isEncryptionActive = true
                lastEncryptionError = null
                baseRoomBuilder(appCtx)
                    .openHelperFactory(factory)
                    .build()
            } catch (err: Throwable) {
                // Record exact diagnostic in Developer Terminal CRASH tab, and if the DB on disk
                // is still unencrypted (or not yet created), fall back to standard Room SQLite so
                // the app opens cleanly instead of crashing on launch.
                lastEncryptionError = "${err.javaClass.simpleName}: ${err.message ?: "unknown error"}"
                CrashReporter.recordNonFatal(appCtx, "SQLCIPHER_INIT", err)
                AppLogger.error("SQLCipher initialization failed; checking safe fallback", err)
                if (!dbFile.exists() || isPlaintextSqliteFile(dbFile)) {
                    isEncryptionActive = false
                    baseRoomBuilder(appCtx).build()
                } else {
                    throw err
                }
            }
        }
    }

    private class SeedCallback : Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            super.onCreate(db)
            db.beginTransaction()
            try {
                db.execSQL("INSERT OR IGNORE INTO wallets (id, name, currencySymbol, colorHex, initialBalancePaise) VALUES (1, 'Personal', '₹', ?, 0)", arrayOf<Any>(0xFF6366F1L))
                db.execSQL("INSERT OR IGNORE INTO wallets (id, name, currencySymbol, colorHex, initialBalancePaise) VALUES (2, 'Business', '₹', ?, 0)", arrayOf<Any>(0xFF10B981L))
                db.execSQL("INSERT OR IGNORE INTO wallets (id, name, currencySymbol, colorHex, initialBalancePaise) VALUES (3, 'Savings', '₹', ?, 0)", arrayOf<Any>(0xFF0EA5E9L))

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
                    "INSERT OR IGNORE INTO budgets (name, categoryId, colorHex, periodDays, walletId, limitAmountPaise) VALUES ('Monthly Spending', NULL, ?, 30, NULL, 2500000)",
                    arrayOf<Any>(0xFF6366F1L)
                )
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }
}
