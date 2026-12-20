package com.ledgekit.app.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupSyncMergerTest {

    @Test
    fun mergesDifferentFieldsAcrossDevicesSilently() {
        val base = JSONObject().apply {
            put("exportedAt", 1000L)
            put("transactions", JSONArray().put(JSONObject().apply {
                put("id", 10L)
                put("title", "Lunch")
                put("amountPaise", 25000L)
                put("amount", 250.0)
                put("note", "Old note")
                put("categoryId", 1L)
                put("dateMillis", 1000L)
            }))
        }
        val remote = JSONObject().apply {
            put("exportedAt", 2000L)
            put("transactions", JSONArray().put(JSONObject().apply {
                put("id", 10L)
                put("title", "Lunch")
                put("amountPaise", 30000L)
                put("amount", 300.0)
                put("note", "Old note")
                put("categoryId", 1L)
                put("dateMillis", 1000L)
            }))
        }
        val local = JSONObject().apply {
            put("exportedAt", 2500L)
            put("transactions", JSONArray().put(JSONObject().apply {
                put("id", 10L)
                put("title", "Lunch")
                put("amountPaise", 25000L)
                put("amount", 250.0)
                put("note", "Updated on phone")
                put("categoryId", 2L)
                put("dateMillis", 1000L)
            }))
        }

        val merged = BackupSyncMerger.mergeBackupObjects(base, remote, local, preferLocalOnTie = true)
        val tx = merged.getJSONArray("transactions").getJSONObject(0)
        assertEquals(30000L, tx.getLong("amountPaise"))
        assertEquals(300.0, tx.getDouble("amount"), 0.001)
        assertEquals("Updated on phone", tx.getString("note"))
        assertEquals(2L, tx.getLong("categoryId"))
    }

    @Test
    fun perFieldClocksBeatLaterExportedAtWhileMergingOtherFields() {
        val base = JSONObject().apply {
            put("exportedAt", 1000L)
            put("transactions", JSONArray().put(JSONObject().apply {
                put("id", 10L)
                put("title", "Coffee")
                put("amountPaise", 15000L)
                put("amount", 150.0)
                put("note", "Morning")
                put("categoryId", 1L)
                put("dateMillis", 1000L)
            }))
        }

        // Phone edits amountPaise at t=1100 and note at t=3000, then pushes LATE at t=5000
        val phoneAfterAmt = JSONObject(base.toString()).apply {
            getJSONArray("transactions").getJSONObject(0).apply {
                put("amountPaise", 18000L)
                put("amount", 180.0)
            }
        }
        var phoneClocks = BackupSyncMerger.computeUpdatedFieldClocks(base, phoneAfterAmt, JSONObject(), 1100L)
        val phoneAfterNote = JSONObject(phoneAfterAmt.toString()).apply {
            getJSONArray("transactions").getJSONObject(0).put("note", "With snacks")
        }
        phoneClocks = BackupSyncMerger.computeUpdatedFieldClocks(phoneAfterAmt, phoneAfterNote, phoneClocks, 3000L)
        val phoneSnap = JSONObject(phoneAfterNote.toString()).apply {
            put("exportedAt", 5000L)
            put("syncDeviceId", "android_1")
            put("syncFieldClocks", phoneClocks)
        }

        // Web edits amountPaise at t=2000 (LATER than phone's 1100!) and categoryId at t=2000
        val webAfterEdit = JSONObject(base.toString()).apply {
            getJSONArray("transactions").getJSONObject(0).apply {
                put("amountPaise", 22000L)
                put("amount", 220.0)
                put("categoryId", 2L)
            }
        }
        val webClocks = BackupSyncMerger.computeUpdatedFieldClocks(base, webAfterEdit, JSONObject(), 2000L)
        val webSnap = JSONObject(webAfterEdit.toString()).apply {
            put("exportedAt", 2500L)
            put("syncDeviceId", "web_1")
            put("syncFieldClocks", webClocks)
        }

        val merged = BackupSyncMerger.mergeBackupObjects(base, webSnap, phoneSnap, preferLocalOnTie = true)
        val tx = merged.getJSONArray("transactions").getJSONObject(0)
        assertEquals(22000L, tx.getLong("amountPaise"))
        assertEquals(220.0, tx.getDouble("amount"), 0.001)
        assertEquals("With snacks", tx.getString("note"))
        assertEquals(2L, tx.getLong("categoryId"))
    }

    @Test
    fun exactMillisecondTieConvergesDeterministicallyAcrossOrder() {
        val base = JSONObject().apply {
            put("exportedAt", 1000L)
            put("transactions", JSONArray().put(JSONObject().apply {
                put("id", 10L)
                put("title", "Original")
                put("dateMillis", 1000L)
            }))
        }
        val devA = JSONObject(base.toString()).apply {
            put("exportedAt", 4000L)
            put("syncDeviceId", "dev_a")
            put("syncFieldClocks", JSONObject().put("transactions:10", JSONObject().put("title", 4000L)))
            getJSONArray("transactions").getJSONObject(0).put("title", "From A")
        }
        val devB = JSONObject(base.toString()).apply {
            put("exportedAt", 4000L)
            put("syncDeviceId", "dev_b")
            put("syncFieldClocks", JSONObject().put("transactions:10", JSONObject().put("title", 4000L)))
            getJSONArray("transactions").getJSONObject(0).put("title", "From B")
        }

        val mAB = BackupSyncMerger.mergeBackupObjects(base, devB, devA, preferLocalOnTie = true)
        val mBA = BackupSyncMerger.mergeBackupObjects(base, devA, devB, preferLocalOnTie = true)
        assertEquals(
            mAB.getJSONArray("transactions").getJSONObject(0).getString("title"),
            mBA.getJSONArray("transactions").getJSONObject(0).getString("title")
        )
    }

    @Test
    fun reindexesCollidingOfflineNewTransactionIds() {
        val base = JSONObject().apply {
            put("exportedAt", 1000L)
            put("transactions", JSONArray())
        }
        val remote = JSONObject().apply {
            put("exportedAt", 2000L)
            put("transactions", JSONArray().put(JSONObject().apply {
                put("id", 50L)
                put("type", "EXPENSE")
                put("title", "Web Tea")
                put("amountPaise", 4000L)
                put("dateMillis", 2000L)
            }))
        }
        val local = JSONObject().apply {
            put("exportedAt", 2100L)
            put("transactions", JSONArray().put(JSONObject().apply {
                put("id", 50L)
                put("type", "EXPENSE")
                put("title", "Phone Bus")
                put("amountPaise", 3000L)
                put("dateMillis", 2100L)
            }))
        }

        val merged = BackupSyncMerger.mergeBackupObjects(base, remote, local, preferLocalOnTie = true)
        val txs = merged.getJSONArray("transactions")
        assertEquals(2, txs.length())
        val ids = setOf(txs.getJSONObject(0).getLong("id"), txs.getJSONObject(1).getLong("id"))
        assertEquals(setOf(50L, 51L), ids)
    }

    @Test
    fun preservesVaultOrdersMileageProfilesAndWeightProfilesAcrossMerge() {
        val base = JSONObject().apply {
            put("exportedAt", 1000L)
            put("vaultOrders", JSONArray().put(JSONObject().apply {
                put("canonicalId", "swiggy_101")
                put("rawId", "101")
                put("restaurant", "Kongu")
                put("amountPaise", 35000L)
            }))
            put("mileage", JSONObject().apply {
                put("profiles", JSONArray().put(JSONObject().apply {
                    put("name", "Activa")
                    put("tankCapacityLiters", 5.3)
                }))
                put("entries", JSONArray().put(JSONObject().apply {
                    put("id", "m1")
                    put("odometerKm", 12000.0)
                    put("liters", 4.0)
                }))
            })
            put("weightTracker", JSONObject().apply {
                put("version", 2)
                put("persons", JSONArray().put("Me").put("Partner"))
                put("profiles", JSONArray().put(JSONObject().apply {
                    put("name", "Me")
                    put("heightCm", 173.0)
                }))
                put("entries", JSONArray().put(JSONObject().apply {
                    put("id", "w1")
                    put("weightKg", 72.5)
                    put("dateMillis", 1000L)
                }))
            })
        }
        val remote = JSONObject(base.toString()).apply { put("exportedAt", 2000L) }
        val local = JSONObject(base.toString()).apply { put("exportedAt", 2500L) }

        val merged = BackupSyncMerger.mergeBackupObjects(base, remote, local, preferLocalOnTie = true)
        assertEquals(1, merged.getJSONArray("vaultOrders").length())
        assertEquals("swiggy_101", merged.getJSONArray("vaultOrders").getJSONObject(0).getString("canonicalId"))
        assertEquals(1, merged.getJSONObject("mileage").getJSONArray("profiles").length())
        assertEquals(1, merged.getJSONObject("mileage").getJSONArray("entries").length())
        assertEquals(2, merged.getJSONObject("weightTracker").getJSONArray("persons").length())
        assertEquals(1, merged.getJSONObject("weightTracker").getJSONArray("profiles").length())
        assertEquals(true, merged.optString("checksumSha256").isNotBlank())
    }

    @Test
    fun respectsWeightTrackerPersonDeletionRelativeToBase() {
        val base = JSONObject().apply {
            put("exportedAt", 1000L)
            put("weightTracker", JSONObject().apply {
                put("version", 2)
                put("persons", JSONArray().put("Me").put("Partner"))
            })
        }
        val remote = JSONObject().apply {
            put("exportedAt", 2000L)
            put("weightTracker", JSONObject().apply {
                put("version", 2)
                put("persons", JSONArray().put("Me")) // Partner deleted on remote
            })
        }
        val local = JSONObject(base.toString()).apply { put("exportedAt", 2100L) }
        val merged = BackupSyncMerger.mergeBackupObjects(base, remote, local, preferLocalOnTie = true)
        val persons = merged.getJSONObject("weightTracker").getJSONArray("persons")
        assertEquals(1, persons.length())
        assertEquals("Me", persons.getString(0))
    }

    @Test
    fun twoRoundCrossDeviceTxIdCollisionConvergesWithoutDuplicates() {
        val base = JSONObject().apply {
            put("exportedAt", 1000L)
            put("transactions", JSONArray())
        }
        val deviceA = JSONObject().apply {
            put("exportedAt", 2000L)
            put("transactions", JSONArray().put(JSONObject().apply {
                put("id", 50L); put("type", "EXPENSE"); put("title", "Phone Bus"); put("amountPaise", 3000L); put("dateMillis", 2000L)
            }))
        }
        val deviceB = JSONObject().apply {
            put("exportedAt", 2100L)
            put("transactions", JSONArray().put(JSONObject().apply {
                put("id", 50L); put("type", "EXPENSE"); put("title", "Web Tea"); put("amountPaise", 4000L); put("dateMillis", 2100L)
            }))
        }
        // Round 1: Device A pulls/merges Device B (re-indexes Web Tea to 51)
        val afterRound1 = BackupSyncMerger.mergeBackupObjects(base, deviceB, deviceA, preferLocalOnTie = true)
        assertEquals(2, afterRound1.getJSONArray("transactions").length())

        // Round 2: Device B pulls afterRound1 against its own base & local (id=50 Web Tea)
        val afterRound2 = BackupSyncMerger.mergeBackupObjects(base, afterRound1, deviceB, preferLocalOnTie = false)
        assertEquals(2, afterRound2.getJSONArray("transactions").length())
    }
}
