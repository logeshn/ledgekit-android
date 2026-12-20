package com.ledgekit.app.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupSyncMergerTest {

    @Test
    fun differentFieldsChangedOnSameRecordMergeTogether() {
        val base = """
            {
              "exportedAt": 1000,
              "transactions": [
                {"id": 1, "title": "Lunch", "note": "Old", "amountPaise": 10000, "amount": 100.0, "type": "EXPENSE", "dateMillis": 1000}
              ],
              "debtManager": [
                {"id": "p1", "name": "Raghu", "phone": "", "entries": [
                  {"id": "e1", "kind": "GAVE", "amountPaise": 50000, "note": "Init", "dateMillis": 1000}
                ]}
              ]
            }
        """.trimIndent()

        val remote = """
            {
              "exportedAt": 2000,
              "transactions": [
                {"id": 1, "title": "Lunch", "note": "Web note", "amountPaise": 10000, "amount": 100.0, "type": "EXPENSE", "dateMillis": 1000},
                {"id": 2, "title": "Web coffee", "note": "", "amountPaise": 5000, "amount": 50.0, "type": "EXPENSE", "dateMillis": 2000}
              ],
              "debtManager": [
                {"id": "p1", "name": "Raghu", "phone": "9876543210", "entries": [
                  {"id": "e1", "kind": "GAVE", "amountPaise": 50000, "note": "Web debt note", "dateMillis": 1000},
                  {"id": "e2", "kind": "SETTLE_RECEIVED", "amountPaise": 10000, "note": "Web settle", "dateMillis": 2000}
                ]}
              ]
            }
        """.trimIndent()

        val local = """
            {
              "exportedAt": 3000,
              "transactions": [
                {"id": 1, "title": "Lunch", "note": "Old", "amountPaise": 12500, "amount": 125.0, "type": "EXPENSE", "dateMillis": 1000},
                {"id": 2, "title": "Phone tea", "note": "", "amountPaise": 2000, "amount": 20.0, "type": "EXPENSE", "dateMillis": 3000}
              ],
              "debtManager": [
                {"id": "p1", "name": "Raghu", "phone": "", "entries": [
                  {"id": "e1", "kind": "GAVE", "amountPaise": 60000, "note": "Init", "dateMillis": 1000},
                  {"id": "e3", "kind": "GAVE", "amountPaise": 20000, "note": "Phone add", "dateMillis": 3000}
                ]}
              ]
            }
        """.trimIndent()

        val merged = JSONObject(BackupSyncMerger.mergeBackupJson(base, remote, local, preferLocalOnTie = true))
        val txs = merged.getJSONArray("transactions")
        assertEquals(3, txs.length())

        var tx1: JSONObject? = null
        for (i in 0 until txs.length()) {
            val t = txs.getJSONObject(i)
            if (t.getLong("id") == 1L) tx1 = t
        }
        assertEquals("Web note", tx1!!.getString("note"))
        assertEquals(12500L, tx1.getLong("amountPaise"))

        val dm = merged.getJSONArray("debtManager")
        assertEquals(1, dm.length())
        val raghu = dm.getJSONObject(0)
        assertEquals("9876543210", raghu.getString("phone"))
        assertEquals(3, raghu.getJSONArray("entries").length())
    }

    @Test
    fun sameFieldChangedOverridesWithLatestWhileOtherFieldsMerge() {
        val base = """
            {
              "exportedAt": 1000,
              "debtManager": [
                {"id": "p1", "name": "Raghu", "phone": "", "entries": [
                  {"id": "e1", "kind": "GAVE", "amountPaise": 50000, "note": "Init", "dateMillis": 1000}
                ]}
              ]
            }
        """.trimIndent()

        val remote = """
            {
              "exportedAt": 2000,
              "debtManager": [
                {"id": "p1", "name": "Raghu", "phone": "999", "entries": [
                  {"id": "e1", "kind": "GAVE", "amountPaise": 70000, "note": "Remote note", "dateMillis": 1000}
                ]}
              ]
            }
        """.trimIndent()

        val local = """
            {
              "exportedAt": 4000,
              "debtManager": [
                {"id": "p1", "name": "Raghu", "phone": "", "entries": [
                  {"id": "e1", "kind": "GAVE", "amountPaise": 80000, "note": "Init", "dateMillis": 1000}
                ]}
              ]
            }
        """.trimIndent()

        val merged = JSONObject(BackupSyncMerger.mergeBackupJson(base, remote, local, preferLocalOnTie = true))
        val entry = merged.getJSONArray("debtManager").getJSONObject(0).getJSONArray("entries").getJSONObject(0)
        assertEquals(80000L, entry.getLong("amountPaise"))
        assertEquals("Remote note", entry.getString("note"))
    }
}
