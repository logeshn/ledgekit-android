package com.ledgekit.app.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Verifies that Room @Upsert operations on parent entities with active foreign-key
 * children execute SQLite UPDATE rather than DELETE + INSERT (REPLACE):
 * - Editing a WalletEntity or CategoryEntity referenced by transactions (ON DELETE RESTRICT),
 *   budgets (ON DELETE SET NULL), and associated_titles (ON DELETE CASCADE) neither throws
 *   SQLiteConstraintException nor deletes/nulls child rows.
 * - Upserting an existing SplitGroupEntity, VehicleProfileEntity, or WeightPersonProfileEntity
 *   preserves all ON DELETE CASCADE child rows (split_expenses, split_settlements,
 *   fuel_fill_entries, weight_entries).
 */
@RunWith(AndroidJUnit4::class)
class ForeignKeyUpsertSafetyInstrumentedTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: AppDao
    private lateinit var secondaryDao: SecondaryDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.dao()
        secondaryDao = db.secondaryDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun upsertingWalletAndCategoryWithChildrenPreservesAllChildRows() = runBlocking {
        // Confirm foreign keys are actively enforced by Room
        db.openHelper.writableDatabase.query("PRAGMA foreign_keys").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }

        val walletId = dao.insertWallet(
            WalletEntity(
                id = 1L,
                name = "Main Bank",
                currencySymbol = "₹",
                initialBalance = 1000.0,
                initialBalancePaise = 100_000L
            )
        )
        val catId = dao.insertCategory(
            CategoryEntity(
                id = 10L,
                name = "Food",
                isIncome = false
            )
        )
        dao.insertTransaction(
            TransactionEntity(
                id = 100L,
                walletId = walletId,
                categoryId = catId,
                title = "Masala Dosa",
                amount = 150.0,
                amountPaise = 15_000L,
                dateMillis = 1734000000000L
            )
        )
        dao.insertBudget(
            BudgetEntity(
                id = 200L,
                name = "Food Budget",
                limitAmount = 5000.0,
                limitAmountPaise = 500_000L,
                categoryId = catId,
                walletId = walletId
            )
        )
        dao.insertAssociatedTitle(
            AssociatedTitleEntity(
                id = 300L,
                title = "Swiggy",
                categoryId = catId,
                isExactMatch = false
            )
        )

        // Upsert existing wallet and category (previously OnConflictStrategy.REPLACE would throw
        // SQLiteConstraintException on transactions RESTRICT or cascade-delete associated_titles).
        dao.insertWallet(
            WalletEntity(
                id = walletId,
                name = "Main Bank (Renamed)",
                currencySymbol = "₹",
                initialBalance = 2500.0,
                initialBalancePaise = 250_000L
            )
        )
        dao.insertCategory(
            CategoryEntity(
                id = catId,
                name = "Dining & Food",
                isIncome = false
            )
        )

        val wallets = dao.getWalletsOnce()
        assertEquals(1, wallets.size)
        assertEquals("Main Bank (Renamed)", wallets.first().name)

        val categories = dao.getCategoriesOnce()
        assertEquals(1, categories.size)
        assertEquals("Dining & Food", categories.first().name)

        val txs = dao.getTransactionsOnce()
        assertEquals(1, txs.size)
        assertEquals(walletId, txs.first().walletId)
        assertEquals(catId, txs.first().categoryId)

        val budgets = dao.getBudgetsOnce()
        assertEquals(1, budgets.size)
        assertEquals(walletId, budgets.first().walletId)
        assertEquals(catId, budgets.first().categoryId)

        val assocTitles = dao.getAssociatedTitlesOnce()
        assertEquals(1, assocTitles.size)
        assertEquals("Swiggy", assocTitles.first().title)
        assertEquals(catId, assocTitles.first().categoryId)
    }

    @Test
    fun upsertingSecondaryParentsPreservesCascadeChildren() = runBlocking {
        // 1. SplitGroupEntity -> SplitExpenseEntity & SplitSettlementEntity
        secondaryDao.upsertSplitGroup(
            SplitGroupEntity(
                id = "grp_1",
                name = "Goa Trip",
                membersJson = "[\"You\",\"Sam\"]",
                upiId = "",
                createdAtMillis = 1734000000000L
            )
        )
        secondaryDao.upsertSplitExpenses(
            listOf(
                SplitExpenseEntity(
                    id = "exp_1",
                    groupId = "grp_1",
                    title = "Hotel",
                    amount = 4000.0,
                    paidBy = "You",
                    splitAmongJson = "[\"You\",\"Sam\"]",
                    customSharesJson = "{}",
                    dateMillis = 1734000000000L,
                    note = ""
                )
            )
        )
        secondaryDao.upsertSplitSettlements(
            listOf(
                SplitSettlementEntity(
                    id = "set_1",
                    groupId = "grp_1",
                    fromMember = "Sam",
                    toMember = "You",
                    amount = 2000.0,
                    dateMillis = 1734000010000L,
                    loggedToWallet = false
                )
            )
        )

        // Update existing split group via @Upsert
        secondaryDao.upsertSplitGroup(
            SplitGroupEntity(
                id = "grp_1",
                name = "Goa Trip 2026",
                membersJson = "[\"You\",\"Sam\",\"Priya\"]",
                upiId = "you@upi",
                createdAtMillis = 1734000000000L
            )
        )
        assertEquals("Goa Trip 2026", secondaryDao.getSplitGroups().single().name)
        assertEquals(1, secondaryDao.getSplitExpensesForGroup("grp_1").size)
        assertEquals(1, secondaryDao.getSplitSettlementsForGroup("grp_1").size)

        // 2. VehicleProfileEntity -> FuelFillEntryEntity
        secondaryDao.upsertVehicleProfile(
            VehicleProfileEntity(
                name = "My Bike",
                tankCapacityLiters = 12.0,
                reserveCapacityLiters = 2.0
            )
        )
        secondaryDao.upsertFuelFillEntry(
            FuelFillEntryEntity(
                id = "fuel_1",
                vehicleName = "My Bike",
                dateMillis = 1734000000000L,
                odometerKm = 12450.0,
                liters = 5.0,
                amountPaid = 510.0,
                pricePerLiter = 102.0,
                isFullTank = true,
                isReserve = false,
                note = "",
                tripName = "",
                missedPreviousFill = false,
                estimatedMissedLiters = 0.0,
                estimatedMissedSpend = 0.0
            )
        )

        // Update existing vehicle profile via @Upsert
        secondaryDao.upsertVehicleProfile(
            VehicleProfileEntity(
                name = "My Bike",
                tankCapacityLiters = 13.5,
                reserveCapacityLiters = 2.5
            )
        )
        assertEquals(13.5, secondaryDao.getVehicleProfiles().single().tankCapacityLiters, 0.001)
        assertEquals(1, secondaryDao.getFuelFillEntries().size)

        // 3. WeightPersonProfileEntity -> WeightEntryEntity
        secondaryDao.upsertWeightPersonProfile(
            WeightPersonProfileEntity(
                name = "Self",
                heightCm = 172.0,
                goalWeightKg = 70.0,
                age = 30,
                gender = "Male"
            )
        )
        secondaryDao.upsertWeightEntry(
            WeightEntryEntity(
                id = "wt_1",
                personName = "Self",
                dateMillis = 1734000000000L,
                weightKg = 74.5,
                note = "Morning"
            )
        )

        // Update existing weight profile via @Upsert
        secondaryDao.upsertWeightPersonProfile(
            WeightPersonProfileEntity(
                name = "Self",
                heightCm = 172.0,
                goalWeightKg = 68.0,
                age = 31,
                gender = "Male"
            )
        )
        assertEquals(68.0, secondaryDao.getWeightPersonProfiles().single().goalWeightKg, 0.001)
        assertEquals(1, secondaryDao.getWeightEntries().size)
    }
}
