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
        VaultOrderEntity::class
    ],
    version = 10,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao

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
            hasSourceOrderId: Boolean
        ): Int = when {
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
                            hasSourceOrderId = columnExists(encDb, "transactions", "sourceOrderId")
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
            val dbFile = context.getDatabasePath(DB_NAME)
            val parent = dbFile.parentFile ?: return
            val backupFile = File(parent, "$DB_NAME.pre_encrypt_bak")

            if ((!dbFile.exists() || dbFile.length() == 0L) && backupFile.exists() && backupFile.length() > 0L) {
                backupFile.copyTo(dbFile, overwrite = true)
            }
            if (!isPlaintextSqliteFile(dbFile)) return

            val tmpEncrypted = File(parent, "$DB_NAME.sqlcipher_tmp")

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
                    }
                    originalVersion = checkpointDb.version
                } finally {
                    checkpointDb.close()
                }

                // Step 2: Copy the now-checkpointed, consistent plaintext DB as safety backup.
                dbFile.copyTo(backupFile, overwrite = true)

                // Step 3: Export plaintext DB into temporary SQLCipher-encrypted DB.
                val plainDb = SQLiteDatabase.openDatabase(
                    dbFile.absolutePath,
                    "",
                    null,
                    SQLiteDatabase.OPEN_READWRITE,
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

                deleteSidecarFiles(parent, DB_NAME)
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
                    MIGRATION_9_10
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
                val passphrase = LedgeKitKeystoreManager.getOrCreateDatabasePassphrase(appCtx)
                migratePlaintextDatabaseIfNeeded(appCtx, passphrase)
                repairEncryptedSchemaVersionIfZero(dbFile, passphrase)
                // IMPORTANT: Do NOT zero this ByteArray before Room opens lazily —
                // SupportOpenHelperFactory retains a reference to the array.
                val factory = SupportOpenHelperFactory(passphrase.toByteArray(Charsets.UTF_8))
                isEncryptionActive = true
                baseRoomBuilder(appCtx)
                    .openHelperFactory(factory)
                    .build()
            } catch (err: Throwable) {
                // Record exact diagnostic in Developer Terminal CRASH tab, and if the DB on disk
                // is still unencrypted (or not yet created), fall back to standard Room SQLite so
                // the app opens cleanly instead of crashing on launch.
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
                db.execSQL("INSERT OR IGNORE INTO wallets (id, name, currencySymbol, initialBalance, colorHex, initialBalancePaise) VALUES (1, 'Personal', '₹', 0.0, ?, 0)", arrayOf<Any>(0xFF6366F1L))
                db.execSQL("INSERT OR IGNORE INTO wallets (id, name, currencySymbol, initialBalance, colorHex, initialBalancePaise) VALUES (2, 'Business', '₹', 0.0, ?, 0)", arrayOf<Any>(0xFF10B981L))
                db.execSQL("INSERT OR IGNORE INTO wallets (id, name, currencySymbol, initialBalance, colorHex, initialBalancePaise) VALUES (3, 'Savings', '₹', 0.0, ?, 0)", arrayOf<Any>(0xFF0EA5E9L))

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
                    "INSERT OR IGNORE INTO budgets (name, limitAmount, categoryId, colorHex, periodDays, walletId, limitAmountPaise) VALUES ('Monthly Spending', 25000.0, NULL, ?, 30, NULL, 2500000)",
                    arrayOf<Any>(0xFF6366F1L)
                )
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }
}
