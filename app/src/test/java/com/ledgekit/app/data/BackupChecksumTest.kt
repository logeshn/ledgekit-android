package com.ledgekit.app.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupChecksumTest {

    @Test
    fun verifyBackupChecksum_passesForValidAndRejectsTamperedPayload() {
        val root = JSONObject().apply {
            put("app", "LedgeKit")
            put("version", 4)
            put("schemaVersion", 9)
            put("wallets", JSONArray().put(JSONObject().put("id", 1).put("name", "Personal")))
            put("categories", JSONArray())
            put("transactions", JSONArray())
            put("budgets", JSONArray())
            put("goals", JSONArray())
            put("associatedTitles", JSONArray())
            put("vaultOrders", JSONArray())
        }
        val checksum = BackupAndCsvManager.computeBackupChecksum(root)
        root.put("checksumSha256", checksum)

        BackupAndCsvManager.verifyBackupChecksumIfPresent(root)
        assertEquals(64, checksum.length)

        root.getJSONArray("wallets").getJSONObject(0).put("name", "Tampered")
        assertThrows(IllegalArgumentException::class.java) {
            BackupAndCsvManager.verifyBackupChecksumIfPresent(root)
        }
    }

    @Test
    fun verifyBackupChecksum_coversBusinessKhataInventoryWhenPresent() {
        val root = JSONObject().apply {
            put("app", "LedgeKit")
            put("version", 4)
            put("schemaVersion", 11)
            put("wallets", JSONArray())
            put("categories", JSONArray())
            put("transactions", JSONArray())
            put("budgets", JSONArray())
            put("goals", JSONArray())
            put("associatedTitles", JSONArray())
            put("vaultOrders", JSONArray())
            put("businessKhataInventory", JSONObject().put("parties", JSONArray().put(JSONObject().put("name", "Supplier A"))))
        }
        val checksum = BackupAndCsvManager.computeBackupChecksum(root)
        root.put("checksumSha256", checksum)
        BackupAndCsvManager.verifyBackupChecksumIfPresent(root)

        root.getJSONObject("businessKhataInventory")
            .getJSONArray("parties")
            .getJSONObject(0)
            .put("name", "Tampered Supplier")
        assertThrows(IllegalArgumentException::class.java) {
            BackupAndCsvManager.verifyBackupChecksumIfPresent(root)
        }
    }
}
