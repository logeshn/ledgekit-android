package com.ledgekit.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room v11 entities backing the four secondary trackers previously persisted
 * as encrypted JSON blobs in SharedPreferences:
 * - RecurringBillsStore -> [RecurringBillEntity]
 * - SplitBillsStore -> [SplitGroupEntity], [SplitExpenseEntity], [SplitSettlementEntity]
 * - MileageStore -> [VehicleProfileEntity], [FuelFillEntryEntity]
 * - WeightTrackerStore -> [WeightPersonProfileEntity], [WeightEntryEntity]
 */

@Entity(
    tableName = "recurring_bills",
    indices = [
        Index(value = ["nextDueMillis"]),
        Index(value = ["isActive"])
    ]
)
data class RecurringBillEntity(
    @PrimaryKey val id: String,
    val name: String,
    val amount: Double,
    val amountPaise: Long,
    val cycle: String,
    val tag: String,
    val nextDueMillis: Long,
    val remindDaysBefore: Int,
    val autoLogToLedger: Boolean,
    val walletId: Long,
    val categoryId: Long,
    val note: String,
    val isActive: Boolean,
    val lastPaidMillis: Long
)

@Entity(
    tableName = "split_groups",
    indices = [Index(value = ["createdAtMillis"])]
)
data class SplitGroupEntity(
    @PrimaryKey val id: String,
    val name: String,
    val membersJson: String,
    val upiId: String,
    val createdAtMillis: Long
)

@Entity(
    tableName = "split_expenses",
    foreignKeys = [
        ForeignKey(
            entity = SplitGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["groupId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["groupId"]),
        Index(value = ["dateMillis"])
    ]
)
data class SplitExpenseEntity(
    @PrimaryKey val id: String,
    val groupId: String,
    val title: String,
    val amount: Double,
    val paidBy: String,
    val splitAmongJson: String,
    val customSharesJson: String,
    val dateMillis: Long,
    val note: String
)

@Entity(
    tableName = "split_settlements",
    foreignKeys = [
        ForeignKey(
            entity = SplitGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["groupId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["groupId"]),
        Index(value = ["dateMillis"])
    ]
)
data class SplitSettlementEntity(
    @PrimaryKey val id: String,
    val groupId: String,
    val fromMember: String,
    val toMember: String,
    val amount: Double,
    val dateMillis: Long,
    val loggedToWallet: Boolean
)

@Entity(tableName = "vehicle_profiles")
data class VehicleProfileEntity(
    @PrimaryKey val name: String,
    val tankCapacityLiters: Double,
    val reserveCapacityLiters: Double
)

@Entity(
    tableName = "fuel_fill_entries",
    foreignKeys = [
        ForeignKey(
            entity = VehicleProfileEntity::class,
            parentColumns = ["name"],
            childColumns = ["vehicleName"],
            onUpdate = ForeignKey.CASCADE,
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["vehicleName"]),
        Index(value = ["dateMillis"])
    ]
)
data class FuelFillEntryEntity(
    @PrimaryKey val id: String,
    val vehicleName: String,
    val dateMillis: Long,
    val odometerKm: Double,
    val liters: Double,
    val amountPaid: Double,
    val pricePerLiter: Double,
    val isFullTank: Boolean,
    val isReserve: Boolean,
    val note: String,
    val tripName: String,
    val missedPreviousFill: Boolean,
    val estimatedMissedLiters: Double,
    val estimatedMissedSpend: Double
)

@Entity(tableName = "weight_person_profiles")
data class WeightPersonProfileEntity(
    @PrimaryKey val name: String,
    val heightCm: Double,
    val goalWeightKg: Double,
    val age: Int,
    val gender: String
)

@Entity(
    tableName = "weight_entries",
    foreignKeys = [
        ForeignKey(
            entity = WeightPersonProfileEntity::class,
            parentColumns = ["name"],
            childColumns = ["personName"],
            onUpdate = ForeignKey.CASCADE,
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["personName"]),
        Index(value = ["dateMillis"])
    ]
)
data class WeightEntryEntity(
    @PrimaryKey val id: String,
    val personName: String,
    val dateMillis: Long,
    val weightKg: Double,
    val note: String,
    val waistCm: Double? = null
)
