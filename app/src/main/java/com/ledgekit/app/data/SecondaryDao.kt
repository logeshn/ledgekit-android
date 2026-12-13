package com.ledgekit.app.data

import androidx.room.Dao
import androidx.room.Upsert
import androidx.room.Query

@Dao
interface SecondaryDao {
    // --- Recurring Bills ---
    @Query("SELECT * FROM recurring_bills ORDER BY nextDueMillis ASC")
    suspend fun getRecurringBills(): List<RecurringBillEntity>

    @Query("SELECT COUNT(*) FROM recurring_bills")
    suspend fun countRecurringBills(): Int

    @Upsert
    suspend fun upsertRecurringBill(bill: RecurringBillEntity)

    @Upsert
    suspend fun upsertRecurringBills(bills: List<RecurringBillEntity>)

    @Query("DELETE FROM recurring_bills WHERE id = :id")
    suspend fun deleteRecurringBillById(id: String)

    @Query("DELETE FROM recurring_bills")
    suspend fun clearRecurringBills()

    // --- Split Bills ---
    @Query("SELECT * FROM split_groups ORDER BY createdAtMillis DESC")
    suspend fun getSplitGroups(): List<SplitGroupEntity>

    @Query("SELECT COUNT(*) FROM split_groups")
    suspend fun countSplitGroups(): Int

    @Query("SELECT * FROM split_expenses WHERE groupId = :groupId ORDER BY dateMillis DESC")
    suspend fun getSplitExpensesForGroup(groupId: String): List<SplitExpenseEntity>

    @Query("SELECT * FROM split_expenses ORDER BY dateMillis DESC")
    suspend fun getAllSplitExpenses(): List<SplitExpenseEntity>

    @Query("SELECT * FROM split_settlements WHERE groupId = :groupId ORDER BY dateMillis DESC")
    suspend fun getSplitSettlementsForGroup(groupId: String): List<SplitSettlementEntity>

    @Query("SELECT * FROM split_settlements ORDER BY dateMillis DESC")
    suspend fun getAllSplitSettlements(): List<SplitSettlementEntity>

    @Upsert
    suspend fun upsertSplitGroup(group: SplitGroupEntity)

    @Upsert
    suspend fun upsertSplitExpenses(expenses: List<SplitExpenseEntity>)

    @Upsert
    suspend fun upsertSplitSettlements(settlements: List<SplitSettlementEntity>)

    @Query("DELETE FROM split_expenses WHERE groupId = :groupId")
    suspend fun deleteSplitExpensesForGroup(groupId: String)

    @Query("DELETE FROM split_settlements WHERE groupId = :groupId")
    suspend fun deleteSplitSettlementsForGroup(groupId: String)

    @Query("DELETE FROM split_groups WHERE id = :groupId")
    suspend fun deleteSplitGroupById(groupId: String)

    @Query("DELETE FROM split_groups")
    suspend fun clearSplitGroups()

    // --- Mileage / Fuel ---
    @Query("SELECT * FROM vehicle_profiles ORDER BY rowid ASC")
    suspend fun getVehicleProfiles(): List<VehicleProfileEntity>

    @Query("SELECT COUNT(*) FROM vehicle_profiles")
    suspend fun countVehicleProfiles(): Int

    @Upsert
    suspend fun upsertVehicleProfile(profile: VehicleProfileEntity)

    @Upsert
    suspend fun upsertVehicleProfiles(profiles: List<VehicleProfileEntity>)

    @Query("DELETE FROM vehicle_profiles WHERE name = :name")
    suspend fun deleteVehicleProfileByName(name: String)

    @Query("DELETE FROM vehicle_profiles")
    suspend fun clearVehicleProfiles()

    @Query("DELETE FROM fuel_fill_entries")
    suspend fun clearFuelFillEntries()

    @Query("SELECT * FROM fuel_fill_entries ORDER BY dateMillis DESC")
    suspend fun getFuelFillEntries(): List<FuelFillEntryEntity>

    @Query("SELECT COUNT(*) FROM fuel_fill_entries")
    suspend fun countFuelFillEntries(): Int

    @Upsert
    suspend fun upsertFuelFillEntry(entry: FuelFillEntryEntity)

    @Upsert
    suspend fun upsertFuelFillEntries(entries: List<FuelFillEntryEntity>)

    @Query("DELETE FROM fuel_fill_entries WHERE id = :id")
    suspend fun deleteFuelFillEntryById(id: String)

    @Query("UPDATE fuel_fill_entries SET vehicleName = :newName WHERE LOWER(vehicleName) = LOWER(:oldName)")
    suspend fun renameFuelEntriesVehicle(oldName: String, newName: String)

    // --- Weight Tracker ---
    @Query("SELECT * FROM weight_person_profiles ORDER BY rowid ASC")
    suspend fun getWeightPersonProfiles(): List<WeightPersonProfileEntity>

    @Query("SELECT COUNT(*) FROM weight_person_profiles")
    suspend fun countWeightPersonProfiles(): Int

    @Upsert
    suspend fun upsertWeightPersonProfile(profile: WeightPersonProfileEntity)

    @Upsert
    suspend fun upsertWeightPersonProfiles(profiles: List<WeightPersonProfileEntity>)

    @Query("DELETE FROM weight_person_profiles WHERE name = :name")
    suspend fun deleteWeightPersonProfileByName(name: String)

    @Query("DELETE FROM weight_person_profiles")
    suspend fun clearWeightPersonProfiles()

    @Query("SELECT * FROM weight_entries ORDER BY dateMillis DESC")
    suspend fun getWeightEntries(): List<WeightEntryEntity>

    @Query("SELECT COUNT(*) FROM weight_entries")
    suspend fun countWeightEntries(): Int

    @Upsert
    suspend fun upsertWeightEntry(entry: WeightEntryEntity)

    @Upsert
    suspend fun upsertWeightEntries(entries: List<WeightEntryEntity>)

    @Query("DELETE FROM weight_entries WHERE id = :id")
    suspend fun deleteWeightEntryById(id: String)

    @Query("DELETE FROM weight_entries")
    suspend fun clearWeightEntries()

    @Query("UPDATE weight_entries SET personName = :newName WHERE LOWER(personName) = LOWER(:oldName)")
    suspend fun renameWeightEntriesPerson(oldName: String, newName: String)
}
