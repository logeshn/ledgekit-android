package com.ledgekit.app.data

import android.content.Context
import androidx.room.withTransaction
import com.ledgekit.app.security.SecurePrefsHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class VehicleProfile(
    val name: String,
    val tankCapacityLiters: Double = 12.0,
    val reserveCapacityLiters: Double = 2.0
) {
    val usableCapacityLiters: Double
        get() = (tankCapacityLiters - reserveCapacityLiters).coerceAtLeast(0.0)
}

data class FuelFillEntry(
    val id: String = UUID.randomUUID().toString(),
    val vehicleName: String = "My Bike",
    val dateMillis: Long = System.currentTimeMillis(),
    val odometerKm: Double,
    val liters: Double,
    val amountPaid: Double,
    val pricePerLiter: Double,
    val isFullTank: Boolean = false,
    val isReserve: Boolean = false,
    val note: String = "",
    val tripName: String = "",
    val missedPreviousFill: Boolean = false,
    val estimatedMissedLiters: Double = 0.0,
    val estimatedMissedSpend: Double = 0.0,
    val city: String = "",
    val petroleumName: String = ""
)

data class FuelEntryMetrics(
    val entry: FuelFillEntry,
    val distanceSincePrevKm: Double?,
    val mileageKmPerL: Double?,
    val costPerKm: Double?,
    val isMissedFillGap: Boolean = false,
    val isAdaptedWithMissedEstimate: Boolean = false,
    val autoDetectedMissedLiters: Double? = null,
    val rawUnadjustedMileage: Double? = null,
    val calculationMethod: String = "",
    val cycleDistanceKm: Double? = null,
    val cycleLiters: Double? = null
)

data class TripMileageSummary(
    val tripName: String,
    val fillCount: Int,
    val totalDistanceKm: Double,
    val totalLiters: Double,
    val totalSpend: Double,
    val avgMileageKmPerL: Double?,
    val avgCostPerKm: Double?
)

data class VehicleMileageSummary(
    val vehicleName: String,
    val fillCount: Int,
    val totalDistanceKm: Double,
    val totalLiters: Double,
    val totalSpend: Double,
    val averageMileageKmPerL: Double?,
    val latestMileageKmPerL: Double?,
    val bestMileageKmPerL: Double?,
    val avgCostPerKm: Double?,
    val entriesWithMetrics: List<FuelEntryMetrics>,
    val trips: List<TripMileageSummary> = emptyList(),
    val missedGapCount: Int = 0,
    val openReserveSpend: Double = 0.0,
    val openReserveLiters: Double = 0.0,
    val openReserveStartOdo: Double? = null,
    val openReserveFillCount: Int = 0,
    val hasOpenReserveCycle: Boolean = false
)

object MileageStore {
    private const val PREFS_NAME = "ledgekit_mileage_store"
    private const val KEY_ENTRIES = "fuel_fill_entries_v1"
    private const val KEY_VEHICLES = "fuel_vehicles_v1"
    private const val KEY_VEHICLE_PROFILES = "fuel_vehicle_profiles_v2"
    private const val KEY_LAST_PRICE = "last_fuel_price_v1"
    private const val KEY_ROOM_MIGRATED = "room_migrated_v11"
    private const val KEY_ENTRY_CITIES = "fuel_entry_cities_v1"
    private const val KEY_ENTRY_PETROLEUMS = "fuel_entry_petroleums_v1"
    private const val KEY_LEDGER_LINKS = "fuel_ledger_links_v1"

    private val migrationMutex = Mutex()
    @Volatile
    private var migratedInProcess = false

    private val DEFAULT_PROFILES = listOf(
        VehicleProfile(name = "My Bike", tankCapacityLiters = 12.0, reserveCapacityLiters = 2.0),
        VehicleProfile(name = "My Car", tankCapacityLiters = 40.0, reserveCapacityLiters = 6.0)
    )

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getLastFuelPrice(context: Context): Double =
        prefs(context).getFloat(KEY_LAST_PRICE, 102.5f).toDouble()

    fun setLastFuelPrice(context: Context, price: Double) {
        if (price > 0.0) {
            prefs(context).edit().putFloat(KEY_LAST_PRICE, price.toFloat()).apply()
        }
    }

    private fun loadCityMap(context: Context): MutableMap<String, String> {
        val raw = prefs(context).getString(KEY_ENTRY_CITIES, null) ?: return mutableMapOf()
        return runCatching {
            val obj = JSONObject(raw)
            val map = mutableMapOf<String, String>()
            val it = obj.keys()
            while (it.hasNext()) {
                val k = it.next()
                val v = obj.optString(k, "").trim()
                if (v.isNotBlank()) map[k] = v
            }
            map
        }.getOrDefault(mutableMapOf())
    }

    private fun saveCityMap(context: Context, map: Map<String, String>) {
        val obj = JSONObject()
        map.forEach { (k, v) -> if (v.isNotBlank()) obj.put(k, v.trim()) }
        prefs(context).edit().putString(KEY_ENTRY_CITIES, obj.toString()).apply()
    }

    private fun saveEntryCity(context: Context, entryId: String, city: String) {
        val map = loadCityMap(context)
        val clean = city.trim()
        if (clean.isNotBlank()) map[entryId] = clean else map.remove(entryId)
        saveCityMap(context, map)
    }

    private fun removeEntryCity(context: Context, entryId: String) {
        val map = loadCityMap(context)
        if (map.remove(entryId) != null) saveCityMap(context, map)
    }

    private fun loadPetroleumMap(context: Context): MutableMap<String, String> {
        val raw = prefs(context).getString(KEY_ENTRY_PETROLEUMS, null) ?: return mutableMapOf()
        return runCatching {
            val obj = JSONObject(raw)
            val map = mutableMapOf<String, String>()
            val it = obj.keys()
            while (it.hasNext()) {
                val k = it.next()
                val v = obj.optString(k, "").trim()
                if (v.isNotBlank()) map[k] = v
            }
            map
        }.getOrDefault(mutableMapOf())
    }

    private fun savePetroleumMap(context: Context, map: Map<String, String>) {
        val obj = JSONObject()
        map.forEach { (k, v) -> if (v.isNotBlank()) obj.put(k, v.trim()) }
        prefs(context).edit().putString(KEY_ENTRY_PETROLEUMS, obj.toString()).apply()
    }

    private fun saveEntryPetroleum(context: Context, entryId: String, petroleumName: String) {
        val map = loadPetroleumMap(context)
        val clean = IndianPetroleumCatalog.normalizeName(petroleumName)
        if (clean.isNotBlank()) map[entryId] = clean else map.remove(entryId)
        savePetroleumMap(context, map)
    }

    private fun removeEntryPetroleum(context: Context, entryId: String) {
        val map = loadPetroleumMap(context)
        if (map.remove(entryId) != null) savePetroleumMap(context, map)
    }

    private fun loadLedgerLinkMap(context: Context): MutableMap<String, Long> {
        val raw = prefs(context).getString(KEY_LEDGER_LINKS, null) ?: return mutableMapOf()
        return runCatching {
            val obj = JSONObject(raw)
            val map = mutableMapOf<String, Long>()
            val it = obj.keys()
            while (it.hasNext()) {
                val k = it.next()
                val v = obj.optLong(k, 0L)
                if (v > 0L) map[k] = v
            }
            map
        }.getOrDefault(mutableMapOf())
    }

    private fun saveLedgerLinkMap(context: Context, map: Map<String, Long>) {
        val obj = JSONObject()
        map.forEach { (k, v) -> if (v > 0L) obj.put(k, v) }
        prefs(context).edit().putString(KEY_LEDGER_LINKS, obj.toString()).apply()
    }

    private fun saveLedgerLink(context: Context, entryId: String, txId: Long) {
        if (txId <= 0L) return
        val map = loadLedgerLinkMap(context)
        map[entryId] = txId
        saveLedgerLinkMap(context, map)
    }

    private fun getLedgerLink(context: Context, entryId: String): Long? =
        loadLedgerLinkMap(context)[entryId]

    private fun removeLedgerLink(context: Context, entryId: String) {
        val map = loadLedgerLinkMap(context)
        if (map.remove(entryId) != null) saveLedgerLinkMap(context, map)
    }

    private fun List<FuelFillEntryEntity>.toHydratedDomain(context: Context): List<FuelFillEntry> {
        val cityMap = loadCityMap(context)
        val petroleumMap = loadPetroleumMap(context)
        return map { e ->
            e.toDomain().copy(
                city = cityMap[e.id].orEmpty(),
                petroleumName = petroleumMap[e.id].orEmpty()
            )
        }
    }

    private fun VehicleProfile.toEntity(): VehicleProfileEntity = VehicleProfileEntity(
        name = name,
        tankCapacityLiters = tankCapacityLiters,
        reserveCapacityLiters = reserveCapacityLiters
    )

    private fun VehicleProfileEntity.toDomain(): VehicleProfile = VehicleProfile(
        name = name,
        tankCapacityLiters = tankCapacityLiters,
        reserveCapacityLiters = reserveCapacityLiters
    )

    private fun FuelFillEntry.toEntity(): FuelFillEntryEntity = FuelFillEntryEntity(
        id = id,
        vehicleName = vehicleName,
        dateMillis = dateMillis,
        odometerKm = odometerKm,
        liters = liters,
        amountPaid = amountPaid,
        pricePerLiter = pricePerLiter,
        isFullTank = isFullTank,
        isReserve = isReserve,
        note = note,
        tripName = tripName,
        missedPreviousFill = missedPreviousFill,
        estimatedMissedLiters = estimatedMissedLiters,
        estimatedMissedSpend = estimatedMissedSpend
    )

    private fun FuelFillEntryEntity.toDomain(): FuelFillEntry = FuelFillEntry(
        id = id,
        vehicleName = vehicleName,
        dateMillis = dateMillis,
        odometerKm = odometerKm,
        liters = liters,
        amountPaid = amountPaid,
        pricePerLiter = pricePerLiter,
        isFullTank = isFullTank,
        isReserve = isReserve,
        note = note,
        tripName = tripName,
        missedPreviousFill = missedPreviousFill,
        estimatedMissedLiters = estimatedMissedLiters,
        estimatedMissedSpend = estimatedMissedSpend
    )

    private fun parseLegacyProfiles(context: Context): List<VehicleProfile> {
        val rawProfiles = SecurePrefsHelper.getString(prefs(context), KEY_VEHICLE_PROFILES, null)
        if (!rawProfiles.isNullOrBlank()) {
            val parsed = runCatching {
                val arr = JSONArray(rawProfiles)
                buildList<VehicleProfile> {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val name = o.optString("name").trim()
                        if (name.isNotBlank() && none { it.name.equals(name, ignoreCase = true) }) {
                            add(
                                VehicleProfile(
                                    name = name,
                                    tankCapacityLiters = o.optDouble("tankCapacityLiters", 12.0).coerceAtLeast(1.0),
                                    reserveCapacityLiters = o.optDouble("reserveCapacityLiters", 2.0).coerceAtLeast(0.0)
                                )
                            )
                        }
                    }
                }
            }.getOrDefault(emptyList())
            if (parsed.isNotEmpty()) return parsed
        }
        val legacyRaw = SecurePrefsHelper.getString(prefs(context), KEY_VEHICLES, null)
        if (!legacyRaw.isNullOrBlank()) {
            val migrated = runCatching {
                val arr = JSONArray(legacyRaw)
                buildList<VehicleProfile> {
                    for (i in 0 until arr.length()) {
                        val name = arr.optString(i).trim()
                        if (name.isNotBlank() && none { it.name.equals(name, ignoreCase = true) }) {
                            val isCar = name.contains("car", ignoreCase = true)
                            add(
                                VehicleProfile(
                                    name = name,
                                    tankCapacityLiters = if (isCar) 40.0 else 12.0,
                                    reserveCapacityLiters = if (isCar) 6.0 else 2.0
                                )
                            )
                        }
                    }
                }
            }.getOrDefault(emptyList())
            if (migrated.isNotEmpty()) return migrated
        }
        return DEFAULT_PROFILES
    }

    private fun parseLegacyEntries(context: Context): List<FuelFillEntry> {
        val raw = SecurePrefsHelper.getString(prefs(context), KEY_ENTRIES, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val out = mutableListOf<FuelFillEntry>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(
                    FuelFillEntry(
                        id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                        vehicleName = o.optString("vehicleName").ifBlank { "My Bike" },
                        dateMillis = o.optLong("dateMillis", System.currentTimeMillis()),
                        odometerKm = o.optDouble("odometerKm", 0.0),
                        liters = o.optDouble("liters", 0.0),
                        amountPaid = o.optDouble("amountPaid", 0.0),
                        pricePerLiter = o.optDouble("pricePerLiter", 0.0),
                        isFullTank = o.optBoolean("isFullTank", false),
                        isReserve = o.optBoolean("isReserve", false),
                        note = o.optString("note", ""),
                        tripName = o.optString("tripName", ""),
                        missedPreviousFill = o.optBoolean("missedPreviousFill", false),
                        estimatedMissedLiters = o.optDouble("estimatedMissedLiters", 0.0),
                        estimatedMissedSpend = o.optDouble("estimatedMissedSpend", 0.0)
                    )
                )
            }
            out.sortedByDescending { it.dateMillis }
        }.getOrDefault(emptyList())
    }

    suspend fun ensureMigratedToRoomSuspend(context: Context) {
        if (migratedInProcess) return
        val appCtx = context.applicationContext
        migrationMutex.withLock {
            if (migratedInProcess) return
            withContext(Dispatchers.IO) {
                val p = prefs(appCtx)
                val db = AppDatabase.getInstance(appCtx)
                val dao = db.secondaryDao()
                if (!p.getBoolean(KEY_ROOM_MIGRATED, false)) {
                    val legacyProfiles = parseLegacyProfiles(appCtx).toMutableList()
                    val legacyEntries = parseLegacyEntries(appCtx)
                    // Ensure every legacy entry's vehicleName has a parent profile before FK insert
                    val canonicalByLower = linkedMapOf<String, String>()
                    legacyProfiles.forEach { canonicalByLower[it.name.lowercase()] = it.name }
                    val normalizedEntries = legacyEntries.map { e ->
                        val vName = e.vehicleName.trim().ifBlank { "My Bike" }
                        val existing = canonicalByLower[vName.lowercase()]
                        if (existing != null) {
                            e.copy(vehicleName = existing)
                        } else {
                            val isCar = vName.contains("car", ignoreCase = true)
                            legacyProfiles.add(
                                VehicleProfile(
                                    name = vName,
                                    tankCapacityLiters = if (isCar) 40.0 else 12.0,
                                    reserveCapacityLiters = if (isCar) 6.0 else 2.0
                                )
                            )
                            canonicalByLower[vName.lowercase()] = vName
                            e.copy(vehicleName = vName)
                        }
                    }
                    db.withTransaction {
                        if (dao.countVehicleProfiles() == 0) {
                            dao.upsertVehicleProfiles(legacyProfiles.map { it.toEntity() })
                        }
                        if (dao.countFuelFillEntries() == 0 && normalizedEntries.isNotEmpty()) {
                            dao.upsertFuelFillEntries(normalizedEntries.map { it.toEntity() })
                        }
                    }
                    p.edit()
                        .putBoolean(KEY_ROOM_MIGRATED, true)
                        .remove(KEY_ENTRIES)
                        .remove(KEY_VEHICLES)
                        .remove(KEY_VEHICLE_PROFILES)
                        .apply()
                } else if (dao.countVehicleProfiles() == 0) {
                    dao.upsertVehicleProfiles(DEFAULT_PROFILES.map { it.toEntity() })
                }
                migratedInProcess = true
            }
        }
    }

    suspend fun loadVehicleProfilesSuspend(context: Context): List<VehicleProfile> {
        val appCtx = context.applicationContext
        ensureMigratedToRoomSuspend(appCtx)
        return withContext(Dispatchers.IO) {
            val dao = AppDatabase.getInstance(appCtx).secondaryDao()
            val list = dao.getVehicleProfiles().map { it.toDomain() }
            if (list.isNotEmpty()) list else {
                dao.upsertVehicleProfiles(DEFAULT_PROFILES.map { it.toEntity() })
                DEFAULT_PROFILES
            }
        }
    }

    suspend fun addVehicleProfileSuspend(context: Context, profile: VehicleProfile): List<VehicleProfile> {
        val appCtx = context.applicationContext
        ensureMigratedToRoomSuspend(appCtx)
        return withContext(Dispatchers.IO) {
            val dao = AppDatabase.getInstance(appCtx).secondaryDao()
            val cleanName = profile.name.trim()
            val current = dao.getVehicleProfiles().map { it.toDomain() }
            if (cleanName.isNotBlank() && current.none { it.name.equals(cleanName, ignoreCase = true) }) {
                val safeTank = profile.tankCapacityLiters.coerceAtLeast(1.0)
                val safeReserve = profile.reserveCapacityLiters.coerceIn(0.0, (safeTank - 0.5).coerceAtLeast(0.0))
                dao.upsertVehicleProfile(
                    VehicleProfileEntity(
                        name = cleanName,
                        tankCapacityLiters = safeTank,
                        reserveCapacityLiters = safeReserve
                    )
                )
            }
            dao.getVehicleProfiles().map { it.toDomain() }
        }
    }

    suspend fun updateVehicleProfileSuspend(
        context: Context,
        oldName: String,
        updatedProfile: VehicleProfile
    ): Pair<List<VehicleProfile>, List<FuelFillEntry>> {
        val appCtx = context.applicationContext
        ensureMigratedToRoomSuspend(appCtx)
        return withContext(Dispatchers.IO) {
            val db = AppDatabase.getInstance(appCtx)
            val dao = db.secondaryDao()
            val newName = updatedProfile.name.trim().ifBlank { oldName }
            val safeTank = updatedProfile.tankCapacityLiters.coerceAtLeast(1.0)
            val safeReserve = updatedProfile.reserveCapacityLiters.coerceIn(0.0, (safeTank - 0.5).coerceAtLeast(0.0))
            val cleanEntity = VehicleProfileEntity(
                name = newName,
                tankCapacityLiters = safeTank,
                reserveCapacityLiters = safeReserve
            )
            db.withTransaction {
                val existing = dao.getVehicleProfiles().firstOrNull { it.name.equals(oldName, ignoreCase = true) }
                if (existing != null && existing.name != newName) {
                    dao.upsertVehicleProfile(cleanEntity)
                    dao.renameFuelEntriesVehicle(existing.name, newName)
                    dao.deleteVehicleProfileByName(existing.name)
                } else {
                    dao.upsertVehicleProfile(cleanEntity)
                }
            }
            val profiles = dao.getVehicleProfiles().map { it.toDomain() }
            val entries = dao.getFuelFillEntries().toHydratedDomain(appCtx)
            profiles to entries
        }
    }

    suspend fun deleteVehicleProfileSuspend(context: Context, name: String): List<VehicleProfile> {
        val appCtx = context.applicationContext
        ensureMigratedToRoomSuspend(appCtx)
        return withContext(Dispatchers.IO) {
            val dao = AppDatabase.getInstance(appCtx).secondaryDao()
            val current = dao.getVehicleProfiles()
            if (current.size <= 1) return@withContext current.map { it.toDomain() }
            val target = current.firstOrNull { it.name.equals(name, ignoreCase = true) }
            if (target != null) {
                dao.deleteVehicleProfileByName(target.name)
            }
            dao.getVehicleProfiles().map { it.toDomain() }
        }
    }

    suspend fun loadEntriesSuspend(context: Context): List<FuelFillEntry> {
        val appCtx = context.applicationContext
        ensureMigratedToRoomSuspend(appCtx)
        return withContext(Dispatchers.IO) {
            AppDatabase.getInstance(appCtx).secondaryDao().getFuelFillEntries().toHydratedDomain(appCtx)
        }
    }

    suspend fun addEntrySuspend(context: Context, entry: FuelFillEntry): List<FuelFillEntry> =
        addEntryWithLedgerSyncSuspend(context, entry, null)

    suspend fun addEntryWithLedgerSyncSuspend(
        context: Context,
        entry: FuelFillEntry,
        ledgerTx: TransactionEntity?
    ): List<FuelFillEntry> {
        val appCtx = context.applicationContext
        ensureMigratedToRoomSuspend(appCtx)
        return withContext(Dispatchers.IO) {
            val db = AppDatabase.getInstance(appCtx)
            val dao = db.secondaryDao()
            val appDao = db.dao()
            var insertedTxId = 0L
            db.withTransaction {
                val cleanName = entry.vehicleName.trim().ifBlank { "My Bike" }
                val existingProfile = dao.getVehicleProfiles().firstOrNull { it.name.equals(cleanName, ignoreCase = true) }
                val canonicalName = existingProfile?.name ?: cleanName.also {
                    val isCar = it.contains("car", ignoreCase = true)
                    dao.upsertVehicleProfile(
                        VehicleProfileEntity(
                            name = it,
                            tankCapacityLiters = if (isCar) 40.0 else 12.0,
                            reserveCapacityLiters = if (isCar) 6.0 else 2.0
                        )
                    )
                }
                dao.upsertFuelFillEntry(entry.copy(vehicleName = canonicalName).toEntity())
                if (ledgerTx != null && Money.isValidAmount(ledgerTx.amount)) {
                    val syncedTx = LedgerInvariants.syncTransactionFromMajor(
                        ledgerTx.copy(sourceOrderId = ledgerTx.sourceOrderId ?: "fuel:${entry.id}")
                    )
                    val dupWindowMs = 120_000L
                    val existingDup = appDao.getTransactionsInRangeOnce(
                        (syncedTx.dateMillis - dupWindowMs).coerceAtLeast(0L),
                        syncedTx.dateMillis + dupWindowMs
                    ).firstOrNull { tx ->
                        tx.type == TxType.EXPENSE &&
                            (tx.sourceOrderId == syncedTx.sourceOrderId ||
                                (tx.effectiveAmountPaise == syncedTx.effectiveAmountPaise &&
                                    tx.title.equals(syncedTx.title, ignoreCase = true)))
                    }
                    insertedTxId = existingDup?.id ?: appDao.insertTransaction(syncedTx)
                }
            }
            saveEntryCity(appCtx, entry.id, entry.city)
            saveEntryPetroleum(appCtx, entry.id, entry.petroleumName)
            if (insertedTxId > 0L) saveLedgerLink(appCtx, entry.id, insertedTxId)
            if (entry.pricePerLiter > 0.0) setLastFuelPrice(appCtx, entry.pricePerLiter)
            dao.getFuelFillEntries().toHydratedDomain(appCtx)
        }
    }

    suspend fun updateEntrySuspend(context: Context, updatedEntry: FuelFillEntry): List<FuelFillEntry> =
        updateEntryWithLedgerSyncSuspend(context, updatedEntry, null)

    suspend fun updateEntryWithLedgerSyncSuspend(
        context: Context,
        updatedEntry: FuelFillEntry,
        updatedLedgerTx: TransactionEntity?
    ): List<FuelFillEntry> {
        val appCtx = context.applicationContext
        ensureMigratedToRoomSuspend(appCtx)
        return withContext(Dispatchers.IO) {
            val db = AppDatabase.getInstance(appCtx)
            val dao = db.secondaryDao()
            val appDao = db.dao()
            var resolvedTxId = getLedgerLink(appCtx, updatedEntry.id)
            db.withTransaction {
                val cleanName = updatedEntry.vehicleName.trim().ifBlank { "My Bike" }
                val existingProfile = dao.getVehicleProfiles().firstOrNull { it.name.equals(cleanName, ignoreCase = true) }
                val canonicalName = existingProfile?.name ?: cleanName.also {
                    val isCar = it.contains("car", ignoreCase = true)
                    dao.upsertVehicleProfile(
                        VehicleProfileEntity(
                            name = it,
                            tankCapacityLiters = if (isCar) 40.0 else 12.0,
                            reserveCapacityLiters = if (isCar) 6.0 else 2.0
                        )
                    )
                }
                dao.upsertFuelFillEntry(updatedEntry.copy(vehicleName = canonicalName).toEntity())
                if (updatedLedgerTx != null && Money.isValidAmount(updatedLedgerTx.amount)) {
                    val existingTx = resolvedTxId?.let { appDao.getTransactionByIdOnce(it) }
                        ?: appDao.getTransactionsOnce().firstOrNull { tx ->
                            tx.dateMillis == updatedEntry.dateMillis &&
                                tx.title.startsWith("Petrol", ignoreCase = true)
                        }
                    if (existingTx != null) {
                        resolvedTxId = existingTx.id
                        appDao.updateTransaction(
                            LedgerInvariants.syncTransactionFromMajor(
                                existingTx.copy(
                                    title = updatedLedgerTx.title,
                                    note = updatedLedgerTx.note,
                                    amount = updatedLedgerTx.amount,
                                    categoryId = updatedLedgerTx.categoryId,
                                    dateMillis = updatedLedgerTx.dateMillis
                                )
                            )
                        )
                    }
                }
            }
            saveEntryCity(appCtx, updatedEntry.id, updatedEntry.city)
            saveEntryPetroleum(appCtx, updatedEntry.id, updatedEntry.petroleumName)
            if (resolvedTxId != null && resolvedTxId!! > 0L) saveLedgerLink(appCtx, updatedEntry.id, resolvedTxId!!)
            if (updatedEntry.pricePerLiter > 0.0) setLastFuelPrice(appCtx, updatedEntry.pricePerLiter)
            dao.getFuelFillEntries().toHydratedDomain(appCtx)
        }
    }

    suspend fun deleteEntrySuspend(context: Context, id: String): List<FuelFillEntry> {
        val appCtx = context.applicationContext
        ensureMigratedToRoomSuspend(appCtx)
        return withContext(Dispatchers.IO) {
            val db = AppDatabase.getInstance(appCtx)
            val dao = db.secondaryDao()
            val appDao = db.dao()
            val linkedTxId = getLedgerLink(appCtx, id)
            db.withTransaction {
                val target = dao.getFuelFillEntries().firstOrNull { it.id == id }
                dao.deleteFuelFillEntryById(id)
                if (linkedTxId != null && linkedTxId > 0L) {
                    appDao.deleteTransactionsByIds(listOf(linkedTxId))
                } else if (target != null) {
                    val matchedTx = appDao.getTransactionsOnce().firstOrNull { tx ->
                        tx.dateMillis == target.dateMillis &&
                            kotlin.math.abs(tx.amount - target.amountPaid) < 0.01 &&
                            tx.title.startsWith("Petrol", ignoreCase = true)
                    }
                    if (matchedTx != null) {
                        appDao.deleteTransactionsByIds(listOf(matchedTx.id))
                    }
                }
            }
            removeEntryCity(appCtx, id)
            removeEntryPetroleum(appCtx, id)
            removeLedgerLink(appCtx, id)
            dao.getFuelFillEntries().toHydratedDomain(appCtx)
        }
    }

    suspend fun exportSnapshotJsonSuspend(context: Context): String {
        val appCtx = context.applicationContext
        val profiles = loadVehicleProfilesSuspend(appCtx)
        val entries = loadEntriesSuspend(appCtx)
        val root = JSONObject()
        val pArr = JSONArray()
        profiles.forEach { pr ->
            pArr.put(
                JSONObject().apply {
                    put("name", pr.name)
                    put("tankCapacityLiters", pr.tankCapacityLiters)
                    put("reserveCapacityLiters", pr.reserveCapacityLiters)
                }
            )
        }
        val eArr = JSONArray()
        entries.forEach { e ->
            eArr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("vehicleName", e.vehicleName)
                    put("dateMillis", e.dateMillis)
                    put("odometerKm", e.odometerKm)
                    put("liters", e.liters)
                    put("amountPaid", e.amountPaid)
                    put("pricePerLiter", e.pricePerLiter)
                    put("isFullTank", e.isFullTank)
                    put("isReserve", e.isReserve)
                    put("note", e.note)
                    put("tripName", e.tripName)
                    put("missedPreviousFill", e.missedPreviousFill)
                    put("estimatedMissedLiters", e.estimatedMissedLiters)
                    put("estimatedMissedSpend", e.estimatedMissedSpend)
                    put("city", e.city)
                    put("petroleumName", e.petroleumName)
                }
            )
        }
        root.put("profiles", pArr)
        root.put("entries", eArr)
        return root.toString()
    }

    suspend fun importSnapshotJsonSuspend(context: Context, jsonStr: String) {
        val appCtx = context.applicationContext
        ensureMigratedToRoomSuspend(appCtx)
        val root = JSONObject(jsonStr)
        val pArr = root.optJSONArray("profiles") ?: JSONArray()
        val eArr = root.optJSONArray("entries") ?: JSONArray()
        val profileMap = linkedMapOf<String, VehicleProfile>()
        for (i in 0 until pArr.length()) {
            val o = pArr.optJSONObject(i) ?: continue
            val name = o.optString("name").trim()
            if (name.isNotBlank() && !profileMap.containsKey(name.lowercase())) {
                profileMap[name.lowercase()] = VehicleProfile(
                    name = name,
                    tankCapacityLiters = o.optDouble("tankCapacityLiters", 12.0).coerceAtLeast(1.0),
                    reserveCapacityLiters = o.optDouble("reserveCapacityLiters", 2.0).coerceAtLeast(0.0)
                )
            }
        }
        val entries = mutableListOf<FuelFillEntry>()
        for (i in 0 until eArr.length()) {
            val o = eArr.optJSONObject(i) ?: continue
            val rawName = o.optString("vehicleName").trim().ifBlank { "My Bike" }
            val canonical = profileMap[rawName.lowercase()]?.name ?: rawName.also {
                val isCar = it.contains("car", ignoreCase = true)
                profileMap[it.lowercase()] = VehicleProfile(
                    name = it,
                    tankCapacityLiters = if (isCar) 40.0 else 12.0,
                    reserveCapacityLiters = if (isCar) 6.0 else 2.0
                )
            }
            entries.add(
                FuelFillEntry(
                    id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                    vehicleName = canonical,
                    dateMillis = o.optLong("dateMillis", System.currentTimeMillis()),
                    odometerKm = o.optDouble("odometerKm", 0.0),
                    liters = o.optDouble("liters", 0.0),
                    amountPaid = o.optDouble("amountPaid", 0.0),
                    pricePerLiter = o.optDouble("pricePerLiter", 0.0),
                    isFullTank = o.optBoolean("isFullTank", false),
                    isReserve = o.optBoolean("isReserve", false),
                    note = o.optString("note", ""),
                    tripName = o.optString("tripName", ""),
                    missedPreviousFill = o.optBoolean("missedPreviousFill", false),
                    estimatedMissedLiters = o.optDouble("estimatedMissedLiters", 0.0),
                    estimatedMissedSpend = o.optDouble("estimatedMissedSpend", 0.0),
                    city = o.optString("city", ""),
                    petroleumName = o.optString("petroleumName", "")
                )
            )
        }
        val finalProfiles = profileMap.values.toList().ifEmpty { DEFAULT_PROFILES }
        withContext(Dispatchers.IO) {
            val db = AppDatabase.getInstance(appCtx)
            val dao = db.secondaryDao()
            db.withTransaction {
                dao.clearFuelFillEntries()
                dao.clearVehicleProfiles()
                dao.upsertVehicleProfiles(finalProfiles.map { it.toEntity() })
                if (entries.isNotEmpty()) {
                    dao.upsertFuelFillEntries(entries.map { it.toEntity() })
                }
            }
            val cityMap = entries.mapNotNull { e -> e.city.trim().takeIf { it.isNotBlank() }?.let { e.id to it } }.toMap()
            saveCityMap(appCtx, cityMap)
        }
    }

    fun computeVehicleSummary(vehicleName: String, allEntries: List<FuelFillEntry>): VehicleMileageSummary {
        val vehicleEntries = allEntries.filter { it.vehicleName.equals(vehicleName, ignoreCase = true) }
        val sortedAsc = if (vehicleEntries.any { it.odometerKm <= 0.0 }) {
            vehicleEntries.sortedBy { it.dateMillis }
        } else {
            vehicleEntries.sortedWith(compareBy<FuelFillEntry> { it.odometerKm }.thenBy { it.dateMillis })
        }

        if (sortedAsc.isEmpty()) {
            return VehicleMileageSummary(
                vehicleName = vehicleName,
                fillCount = 0,
                totalDistanceKm = 0.0,
                totalLiters = 0.0,
                totalSpend = 0.0,
                averageMileageKmPerL = null,
                latestMileageKmPerL = null,
                bestMileageKmPerL = null,
                avgCostPerKm = null,
                entriesWithMetrics = emptyList(),
                trips = emptyList(),
                missedGapCount = 0
            )
        }

        val metricsList = mutableListOf<FuelEntryMetrics>()
        var lastValidOdo: Double? = null
        var lastFullOdo: Double? = null
        var accumulatedLitersSinceFull = 0.0
        var accumulatedSpendSinceFull = 0.0

        // Reserve-to-Reserve tracking window:
        // When you hit Reserve at Odo1 and put fuel (L1 liters), you burn L1 (+ any partial top-ups)
        // until the NEXT time you hit Reserve at Odo2! So mileage at Odo2 = (Odo2 - Odo1) / (L1 + partials).
        var lastReserveOdo: Double? = null
        var litersSinceLastReserve = 0.0
        var spendSinceLastReserve = 0.0
        var fillsInOpenReserveCycle = 0

        var normalDistSum = 0.0
        var normalLitersSum = 0.0
        var normalSpendSum = 0.0
        var normalSegmentsCount = 0
        var missedGapCount = 0

        for (idx in sortedAsc.indices) {
            val cur = sortedAsc[idx]
            val hasOdo = cur.odometerKm > 0.0
            val rawDist = if (hasOdo && lastValidOdo != null && cur.odometerKm > lastValidOdo) {
                cur.odometerKm - lastValidOdo
            } else {
                null
            }

            // Case 1: User explicitly marked that a previous fill-up was missed
            if (cur.missedPreviousFill) {
                if (cur.estimatedMissedLiters > 0.0 && rawDist != null && rawDist > 0.0) {
                    val adaptedDist = when {
                        cur.isReserve && lastReserveOdo != null && cur.odometerKm > lastReserveOdo ->
                            cur.odometerKm - lastReserveOdo
                        cur.isFullTank && lastFullOdo != null && cur.odometerKm > lastFullOdo ->
                            cur.odometerKm - lastFullOdo
                        else -> rawDist
                    }
                    val adaptedLiters = if (cur.isReserve && litersSinceLastReserve > 0.0) {
                        litersSinceLastReserve + cur.estimatedMissedLiters
                    } else {
                        accumulatedLitersSinceFull + cur.estimatedMissedLiters + cur.liters
                    }
                    val adaptedSpend = if (cur.isReserve && spendSinceLastReserve > 0.0) {
                        spendSinceLastReserve + cur.estimatedMissedSpend
                    } else {
                        accumulatedSpendSinceFull + cur.estimatedMissedSpend + cur.amountPaid
                    }
                    val adaptedMileage = if (adaptedLiters > 0.0) adaptedDist / adaptedLiters else null
                    val adaptedCostPerKm = if (adaptedDist > 0.0 && adaptedSpend > 0.0) adaptedSpend / adaptedDist else null

                    if (adaptedMileage != null) {
                        normalDistSum += adaptedDist
                        normalLitersSum += adaptedLiters
                        normalSpendSum += adaptedSpend
                        normalSegmentsCount++
                    }
                    if (cur.isReserve && hasOdo) {
                        lastReserveOdo = cur.odometerKm
                        litersSinceLastReserve = cur.liters
                        spendSinceLastReserve = cur.amountPaid
                        fillsInOpenReserveCycle = 1
                    }
                    if (cur.isFullTank && hasOdo) {
                        lastFullOdo = cur.odometerKm
                        accumulatedLitersSinceFull = 0.0
                        accumulatedSpendSinceFull = 0.0
                    } else {
                        accumulatedLitersSinceFull += cur.liters
                        accumulatedSpendSinceFull += cur.amountPaid
                    }
                    metricsList.add(
                        FuelEntryMetrics(
                            entry = cur,
                            distanceSincePrevKm = rawDist,
                            mileageKmPerL = adaptedMileage,
                            costPerKm = adaptedCostPerKm,
                            isMissedFillGap = false,
                            isAdaptedWithMissedEstimate = true,
                            rawUnadjustedMileage = if (cur.liters > 0.0) rawDist / cur.liters else null,
                            calculationMethod = if (cur.isReserve) "Reserve Adapted" else "Adapted",
                            cycleDistanceKm = adaptedDist,
                            cycleLiters = adaptedLiters
                        )
                    )
                } else {
                    missedGapCount++
                    lastFullOdo = if (cur.isFullTank && hasOdo) cur.odometerKm else null
                    accumulatedLitersSinceFull = 0.0
                    accumulatedSpendSinceFull = 0.0
                    lastReserveOdo = if (cur.isReserve && hasOdo) cur.odometerKm else null
                    litersSinceLastReserve = if (cur.isReserve && hasOdo) cur.liters else 0.0
                    spendSinceLastReserve = if (cur.isReserve && hasOdo) cur.amountPaid else 0.0
                    fillsInOpenReserveCycle = if (cur.isReserve && hasOdo) 1 else 0
                    metricsList.add(
                        FuelEntryMetrics(
                            entry = cur,
                            distanceSincePrevKm = rawDist,
                            mileageKmPerL = null,
                            costPerKm = null,
                            isMissedFillGap = true,
                            rawUnadjustedMileage = if (rawDist != null && cur.liters > 0.0) rawDist / cur.liters else null,
                            calculationMethod = "Baseline Reset"
                        )
                    )
                }
                if (hasOdo) lastValidOdo = cur.odometerKm
                continue
            }

            // Case 2: Reserve-to-Reserve, Full-to-Full, or standard segment calculation
            var segDist: Double? = rawDist
            var segLiters = cur.liters
            var segSpend = cur.amountPaid
            var cycleDist: Double? = null
            var cycleLiters: Double? = null
            var methodLabel = "Top-Up"

            if (cur.isReserve) {
                if (hasOdo) {
                    if (lastReserveOdo != null && cur.odometerKm > lastReserveOdo && litersSinceLastReserve > 0.0) {
                        segDist = cur.odometerKm - lastReserveOdo
                        segLiters = litersSinceLastReserve
                        segSpend = spendSinceLastReserve
                        cycleDist = segDist
                        cycleLiters = segLiters
                        methodLabel = "Reserve-to-Reserve"
                    } else {
                        // First reserve fill establishes the starting odometer & fuel poured
                        segDist = null
                        segLiters = 0.0
                        segSpend = 0.0
                        methodLabel = "Reserve Start"
                    }
                    lastReserveOdo = cur.odometerKm
                    litersSinceLastReserve = cur.liters
                    spendSinceLastReserve = cur.amountPaid
                    fillsInOpenReserveCycle = 1

                    if (cur.isFullTank) {
                        lastFullOdo = cur.odometerKm
                        accumulatedLitersSinceFull = 0.0
                        accumulatedSpendSinceFull = 0.0
                    }
                } else {
                    // Reserve fill logged without odometer: pool into active reserve cycle without resetting start odo
                    segDist = null
                    segLiters = 0.0
                    segSpend = 0.0
                    if (lastReserveOdo != null) {
                        litersSinceLastReserve += cur.liters
                        spendSinceLastReserve += cur.amountPaid
                        fillsInOpenReserveCycle++
                        methodLabel = "Pooled (Reserve)"
                    } else {
                        methodLabel = "Reserve"
                    }
                }
            } else if (cur.isFullTank) {
                if (hasOdo && lastFullOdo != null && cur.odometerKm > lastFullOdo) {
                    segDist = cur.odometerKm - lastFullOdo
                    segLiters = accumulatedLitersSinceFull + cur.liters
                    segSpend = accumulatedSpendSinceFull + cur.amountPaid
                    cycleDist = segDist
                    cycleLiters = segLiters
                    methodLabel = "Full-to-Full"
                } else {
                    methodLabel = "Full Tank"
                }
                if (hasOdo) {
                    lastFullOdo = cur.odometerKm
                }
                accumulatedLitersSinceFull = 0.0
                accumulatedSpendSinceFull = 0.0
                if (lastReserveOdo != null) {
                    litersSinceLastReserve += cur.liters
                    spendSinceLastReserve += cur.amountPaid
                    fillsInOpenReserveCycle++
                }
            } else {
                accumulatedLitersSinceFull += cur.liters
                accumulatedSpendSinceFull += cur.amountPaid
                if (lastReserveOdo != null) {
                    // Pure Reserve-to-Reserve pooling: accumulate fuel & spend until the next Reserve fill
                    litersSinceLastReserve += cur.liters
                    spendSinceLastReserve += cur.amountPaid
                    fillsInOpenReserveCycle++
                    segDist = null
                    segLiters = 0.0
                    segSpend = 0.0
                    methodLabel = "Pooled (Reserve)"
                } else {
                    methodLabel = "Partial Top-Up"
                }
            }

            val rawSegMileage = if (segDist != null && segDist > 0.0 && segLiters > 0.0) segDist / segLiters else null
            val rawCostPerKm = if (segDist != null && segDist > 0.0 && segSpend > 0.0) segSpend / segDist else null

            val runningBaseline = if (normalSegmentsCount >= 1 && normalLitersSum > 0.0) {
                normalDistSum / normalLitersSum
            } else null

            val isAutoMissedSpike = rawSegMileage != null && segDist != null && (
                (runningBaseline != null && rawSegMileage > runningBaseline * 1.65 && segDist > 120.0) ||
                    (runningBaseline == null && rawSegMileage > 120.0 && segDist > 150.0)
                )

            if (isAutoMissedSpike && segDist != null) {
                missedGapCount++
                val refAvg = runningBaseline ?: 45.0
                val expectedLiters = segDist / refAvg
                val estMissed = (expectedLiters - segLiters).coerceAtLeast(0.5)
                metricsList.add(
                    FuelEntryMetrics(
                        entry = cur,
                        distanceSincePrevKm = rawDist,
                        mileageKmPerL = null,
                        costPerKm = null,
                        isMissedFillGap = true,
                        autoDetectedMissedLiters = estMissed,
                        rawUnadjustedMileage = rawSegMileage,
                        calculationMethod = methodLabel,
                        cycleDistanceKm = cycleDist,
                        cycleLiters = cycleLiters
                    )
                )
            } else {
                if (rawSegMileage != null && segDist != null && segDist > 0.0 && segLiters > 0.0) {
                    normalDistSum += segDist
                    normalLitersSum += segLiters
                    normalSpendSum += segSpend
                    normalSegmentsCount++
                }
                metricsList.add(
                    FuelEntryMetrics(
                        entry = cur,
                        distanceSincePrevKm = rawDist,
                        mileageKmPerL = rawSegMileage,
                        costPerKm = rawCostPerKm,
                        calculationMethod = methodLabel,
                        cycleDistanceKm = cycleDist,
                        cycleLiters = cycleLiters
                    )
                )
            }
            if (hasOdo) lastValidOdo = cur.odometerKm
        }

        val totalSpend = sortedAsc.sumOf { it.amountPaid + it.estimatedMissedSpend }
        val totalLiters = sortedAsc.sumOf { it.liters + it.estimatedMissedLiters }
        val positiveOdos = sortedAsc.mapNotNull { it.odometerKm.takeIf { o -> o > 0.0 } }
        val totalDist = if (positiveOdos.size >= 2) {
            (positiveOdos.last() - positiveOdos.first()).coerceAtLeast(0.0)
        } else {
            0.0
        }

        val avgMileage = if (normalDistSum > 0.0 && normalLitersSum > 0.0) normalDistSum / normalLitersSum else null
        val avgCostKm = if (normalDistSum > 0.0 && normalSpendSum > 0.0) normalSpendSum / normalDistSum else null

        val validMileages = metricsList.mapNotNull { it.mileageKmPerL }
        val latestMileage = validMileages.lastOrNull()
        val bestMileage = validMileages.maxOrNull()

        val tripSummaries = metricsList
            .filter { it.entry.tripName.isNotBlank() }
            .groupBy { it.entry.tripName.trim() }
            .map { (trip, mList) ->
                val tripSpend = mList.sumOf { it.entry.amountPaid + it.entry.estimatedMissedSpend }
                val tripLiters = mList.sumOf { it.entry.liters + it.entry.estimatedMissedLiters }
                val validSegs = mList.filter { it.mileageKmPerL != null && it.distanceSincePrevKm != null && it.distanceSincePrevKm > 0.0 }
                val tripDist = validSegs.sumOf { it.distanceSincePrevKm ?: 0.0 }
                val tripAvg = if (validSegs.isNotEmpty()) {
                    validSegs.mapNotNull { it.mileageKmPerL }.average()
                } else null
                val tripCostKm = if (validSegs.isNotEmpty()) {
                    validSegs.mapNotNull { it.costPerKm }.average()
                } else null
                TripMileageSummary(
                    tripName = trip,
                    fillCount = mList.size,
                    totalDistanceKm = tripDist,
                    totalLiters = tripLiters,
                    totalSpend = tripSpend,
                    avgMileageKmPerL = tripAvg,
                    avgCostPerKm = tripCostKm
                )
            }
            .sortedByDescending { it.fillCount }

        val hasOpenCycle = lastReserveOdo != null && litersSinceLastReserve > 0.0
        return VehicleMileageSummary(
            vehicleName = vehicleName,
            fillCount = sortedAsc.size,
            totalDistanceKm = totalDist,
            totalLiters = totalLiters,
            totalSpend = totalSpend,
            averageMileageKmPerL = avgMileage,
            latestMileageKmPerL = latestMileage,
            bestMileageKmPerL = bestMileage,
            avgCostPerKm = avgCostKm,
            entriesWithMetrics = metricsList.reversed(),
            trips = tripSummaries,
            missedGapCount = missedGapCount,
            openReserveSpend = if (hasOpenCycle) spendSinceLastReserve else 0.0,
            openReserveLiters = if (hasOpenCycle) litersSinceLastReserve else 0.0,
            openReserveStartOdo = if (hasOpenCycle) lastReserveOdo else null,
            openReserveFillCount = if (hasOpenCycle) fillsInOpenReserveCycle else 0,
            hasOpenReserveCycle = hasOpenCycle
        )
    }
}
