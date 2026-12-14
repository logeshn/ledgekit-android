package com.ledgekit.app.data

import android.content.Context
import com.ledgekit.app.security.LedgeKitKeystoreManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

enum class KhataPartyType { CUSTOMER, SUPPLIER }

data class KhataEntry(
    val id: Long,
    val partyName: String,
    val partyType: KhataPartyType,
    /** Positive = they owe you (receivable), Negative = you owe them (payable). */
    val balancePaise: Long,
    val note: String = "",
    val updatedMillis: Long = System.currentTimeMillis()
)

data class InventoryItem(
    val id: Long,
    val name: String,
    val unit: String = "pcs",
    val quantity: Int,
    val reorderLevel: Int = 5,
    val unitCostPaise: Long,
    val unitPricePaise: Long = 0L,
    val updatedMillis: Long = System.currentTimeMillis()
) {
    val isLowStock: Boolean get() = quantity <= reorderLevel
    val stockValuePaise: Long get() = quantity.coerceAtLeast(0).toLong() * unitCostPaise.coerceAtLeast(0L)
}

data class BusinessKhataInventorySnapshot(
    val khataEntries: List<KhataEntry> = emptyList(),
    val inventoryItems: List<InventoryItem> = emptyList()
) {
    val totalReceivablesPaise: Long
        get() = khataEntries.filter { it.balancePaise > 0L }.sumOf { it.balancePaise }

    val totalPayablesPaise: Long
        get() = khataEntries.filter { it.balancePaise < 0L }.sumOf { kotlin.math.abs(it.balancePaise) }

    val totalStockValuePaise: Long
        get() = inventoryItems.sumOf { it.stockValuePaise }

    val lowStockItems: List<InventoryItem>
        get() = inventoryItems.filter { it.isLowStock }
}

/**
 * Local JSON-backed store for small-business Customer/Supplier Khata ledger and
 * Inventory Stock tracking (exact integer paise, zero Room schema migration).
 */
object BusinessKhataAndInventoryStore {
    private const val FILE_NAME = "business_khata_inventory.json"

    fun load(context: Context): BusinessKhataInventorySnapshot {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) return BusinessKhataInventorySnapshot()
        return runCatching {
            val raw = file.readText(Charsets.UTF_8)
            val plain = LedgeKitKeystoreManager.decryptBackupEnvelopeIfEncrypted(raw)
            fromJson(plain)
        }.onFailure { err ->
            AppLogger.warn("Failed to load khata/inventory snapshot: ${err.message}", tag = "KhataStore")
        }.getOrDefault(BusinessKhataInventorySnapshot())
    }

    fun save(context: Context, snapshot: BusinessKhataInventorySnapshot) {
        val dir = context.filesDir
        val target = File(dir, FILE_NAME)
        val tmp = File(dir, "$FILE_NAME.tmp")
        val plain = toJson(snapshot)
        val payload = runCatching { LedgeKitKeystoreManager.encryptBackupEnvelope(plain) }
            .onFailure { err ->
                AppLogger.warn("Keystore encryption failed for khata snapshot: ${err.message}", tag = "KhataStore")
            }
            .getOrDefault(plain)
        FileOutputStream(tmp).use { fos ->
            fos.write(payload.toByteArray(Charsets.UTF_8))
            fos.flush()
            runCatching { fos.fd.sync() }
        }
        if (!tmp.renameTo(target)) {
            target.writeBytes(payload.toByteArray(Charsets.UTF_8))
            tmp.delete()
        }
    }

    fun toJson(snapshot: BusinessKhataInventorySnapshot): String {
        val root = JSONObject()
        val kArr = JSONArray()
        snapshot.khataEntries.forEach { e ->
            kArr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("partyName", e.partyName)
                    put("partyType", e.partyType.name)
                    put("balancePaise", e.balancePaise)
                    put("note", e.note)
                    put("updatedMillis", e.updatedMillis)
                }
            )
        }
        val iArr = JSONArray()
        snapshot.inventoryItems.forEach { item ->
            iArr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("name", item.name)
                    put("unit", item.unit)
                    put("quantity", item.quantity)
                    put("reorderLevel", item.reorderLevel)
                    put("unitCostPaise", item.unitCostPaise)
                    put("unitPricePaise", item.unitPricePaise)
                    put("updatedMillis", item.updatedMillis)
                }
            )
        }
        root.put("khataEntries", kArr)
        root.put("inventoryItems", iArr)
        return root.toString()
    }

    fun fromJson(raw: String): BusinessKhataInventorySnapshot {
        if (raw.isBlank()) return BusinessKhataInventorySnapshot()
        val root = JSONObject(raw)
        val kArr = root.optJSONArray("khataEntries") ?: JSONArray()
        val khata = buildList {
            for (i in 0 until kArr.length()) {
                val o = kArr.optJSONObject(i) ?: continue
                val type = runCatching { KhataPartyType.valueOf(o.optString("partyType", "CUSTOMER")) }
                    .getOrDefault(KhataPartyType.CUSTOMER)
                add(
                    KhataEntry(
                        id = o.optLong("id", i + 1L),
                        partyName = o.optString("partyName", ""),
                        partyType = type,
                        balancePaise = o.optLong("balancePaise", 0L),
                        note = o.optString("note", ""),
                        updatedMillis = o.optLong("updatedMillis", 0L)
                    )
                )
            }
        }
        val iArr = root.optJSONArray("inventoryItems") ?: JSONArray()
        val inv = buildList {
            for (i in 0 until iArr.length()) {
                val o = iArr.optJSONObject(i) ?: continue
                add(
                    InventoryItem(
                        id = o.optLong("id", i + 1L),
                        name = o.optString("name", ""),
                        unit = o.optString("unit", "pcs"),
                        quantity = o.optInt("quantity", 0),
                        reorderLevel = o.optInt("reorderLevel", 5),
                        unitCostPaise = o.optLong("unitCostPaise", 0L),
                        unitPricePaise = o.optLong("unitPricePaise", 0L),
                        updatedMillis = o.optLong("updatedMillis", 0L)
                    )
                )
            }
        }
        return BusinessKhataInventorySnapshot(khataEntries = khata, inventoryItems = inv)
    }
}
