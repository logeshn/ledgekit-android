package com.ledgekit.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        WalletEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        BudgetEntity::class,
        GoalEntity::class,
        AssociatedTitleEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "ledgekit.db"
                )
                    .fallbackToDestructiveMigration()
                    .addCallback(SeedCallback(context.applicationContext))
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }

    private class SeedCallback(private val appContext: Context) : Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            super.onCreate(db)
            CoroutineScope(Dispatchers.IO).launch {
                val dao = getInstance(appContext).dao()

                // Wallets
                dao.insertWallet(WalletEntity(name = "Personal", currencySymbol = "₹", initialBalance = 0.0, colorHex = 0xFF6366F1))
                dao.insertWallet(WalletEntity(name = "Business", currencySymbol = "₹", initialBalance = 0.0, colorHex = 0xFF10B981))
                dao.insertWallet(WalletEntity(name = "Savings", currencySymbol = "₹", initialBalance = 0.0, colorHex = 0xFF0EA5E9))

                suspend fun seedGroup(parentName: String, color: Long, isIncome: Boolean, subs: List<String>) {
                    val parentId = dao.insertCategory(
                        CategoryEntity(name = parentName, parentCategoryId = null, colorHex = color, isIncome = isIncome)
                    )
                    for (sub in subs) {
                        dao.insertCategory(
                            CategoryEntity(name = sub, parentCategoryId = parentId, colorHex = color, isIncome = isIncome)
                        )
                    }
                }

                // Comprehensive Expense Categories + Subcategories
                seedGroup("Food & Dining", 0xFFEF4444, false, listOf("Food Delivery", "Restaurants & Mess", "Snacks & Bakery", "Sweets & Desserts", "Tea & Coffee"))
                seedGroup("Groceries & Quick-Com", 0xFF22C55E, false, listOf("Quick Commerce", "Supermarket", "Fruits & Veggies", "Dairy & Milk"))
                seedGroup("Transport & Vehicle", 0xFF3B82F6, false, listOf("Fuel / Petrol", "Metro & Train", "Bike Service & Wash", "Cab & Auto", "Parking & Tolls"))
                seedGroup("Housing & Utilities", 0xFFF59E0B, false, listOf("Rent", "Electricity", "Broadband & Wi-Fi", "Mobile Recharge", "Water & Gas"))
                seedGroup("Shopping", 0xFFEC4899, false, listOf("Clothing & Footwear", "Electronics & Gear", "Personal Care", "Home & Furniture"))
                seedGroup("Entertainment & Travel", 0xFF8B5CF6, false, listOf("Movies", "Trips & Hotels", "Subscriptions", "Outings"))
                seedGroup("Health & Fitness", 0xFF14B8A6, false, listOf("Gym", "Pharmacy", "Doctor & Tests"))
                seedGroup("Business Operations", 0xFF0284C7, false, listOf("Wholesale Stock", "Packaging", "Shop Rent & Power", "Staff & Logistics"))
                seedGroup("Family & Transfers", 0xFF64748B, false, listOf("Family Support", "Gifts", "Friends Split", "Wallet Transfer"))

                // Income Categories + Subcategories
                seedGroup("Salary & Work", 0xFF10B981, true, listOf("Monthly Salary", "Bonus", "Reimbursement"))
                seedGroup("Business Revenue", 0xFF0EA5E9, true, listOf("Daily Sales", "Wholesale Orders", "UPI Collections"))
                seedGroup("Other Income", 0xFF84CC16, true, listOf("Cashback & Refunds", "Interest", "Debt Repaid"))

                // Default Monthly Budget
                dao.insertBudget(BudgetEntity(name = "Monthly Spending", limitAmount = 25000.0, categoryId = null, colorHex = 0xFF6366F1))
            }
        }
    }
}
