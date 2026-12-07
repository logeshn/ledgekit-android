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
        AssociatedTitleEntity::class
    ],
    version = 4,
    exportSchema = false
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

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "ledgekit.db"
                )
                    .addMigrations(MIGRATION_3_4)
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
                    db.execSQL(
                        "INSERT OR IGNORE INTO categories (id, name, parentCategoryId, iconKey, colorHex, isIncome) VALUES (?, ?, ?, ?, ?, ?)",
                        arrayOf<Any>(
                            id,
                            name,
                            parentId as Any,
                            if (parentId != null) "subdirectory_arrow_right" else "category",
                            color,
                            if (isIncome) 1 else 0
                        )
                    )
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
