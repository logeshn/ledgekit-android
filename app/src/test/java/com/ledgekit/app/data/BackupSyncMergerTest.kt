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

    @Test
    fun twoRoundCollisionWithExistingBaseDoesNotMergeUnrelatedOrDuplicate() {
        val tx1 = JSONObject().apply {
            put("id", 1L); put("type", "EXPENSE"); put("title", "Rent"); put("amountPaise", 100000L); put("dateMillis", 1000L)
        }
        val tx2X = JSONObject().apply {
            put("id", 2L); put("type", "EXPENSE"); put("title", "Coffee X"); put("amountPaise", 15000L); put("dateMillis", 2000L)
            put("note", "orig")
        }
        val tx2XEdited = JSONObject(tx2X.toString()).apply { put("note", "edited on A") }
        val tx2Y = JSONObject().apply {
            put("id", 2L); put("type", "EXPENSE"); put("title", "Bus Y"); put("amountPaise", 3000L); put("dateMillis", 2100L)
        }
        val tx3X = JSONObject(tx2X.toString()).apply { put("id", 3L) }

        val base = JSONObject().apply {
            put("exportedAt", 2000L)
            put("transactions", JSONArray().put(tx1).put(tx2X))
        }
        val local = JSONObject().apply {
            put("exportedAt", 2500L)
            put("transactions", JSONArray().put(tx1).put(tx2XEdited))
        }
        val remote = JSONObject().apply {
            put("exportedAt", 2600L)
            put("transactions", JSONArray().put(tx1).put(tx2Y).put(tx3X))
        }

        val merged = BackupSyncMerger.mergeBackupObjects(base, remote, local, preferLocalOnTie = true, nowMs = 3000L)
        val txs = merged.getJSONArray("transactions")
        assertEquals(3, txs.length())
        val byId = (0 until txs.length()).associate { txs.getJSONObject(it).getLong("id") to txs.getJSONObject(it) }
        assertEquals(setOf(1L, 2L, 3L), byId.keys)
        assertEquals("Rent", byId[1L]?.getString("title"))
        assertEquals("Bus Y", byId[2L]?.getString("title"))
        assertEquals(3000L, byId[2L]?.getLong("amountPaise"))
        assertEquals("Coffee X", byId[3L]?.getString("title"))
        assertEquals("edited on A", byId[3L]?.getString("note"))
    }

    @Test
    fun explicitlyClockedRemoteBeatsUnstampedLocalWithNewerExportedAt() {
        val base = JSONObject().apply {
            put("exportedAt", 1000L)
            put("transactions", JSONArray().put(JSONObject().apply {
                put("id", 10L); put("type", "EXPENSE"); put("title", "Original"); put("amountPaise", 5000L); put("dateMillis", 2000L)
            }))
        }
        val remote = JSONObject().apply {
            put("exportedAt", 2000L)
            put("syncDeviceId", "web_1")
            put("syncFieldClocks", JSONObject().put("transactions:10", JSONObject().put("title", 2000L)))
            put("transactions", JSONArray().put(JSONObject().apply {
                put("id", 10L); put("type", "EXPENSE"); put("title", "Remote Clocked"); put("amountPaise", 5000L); put("dateMillis", 2000L)
            }))
        }
        val local = JSONObject().apply {
            put("exportedAt", 9000L)
            put("syncDeviceId", "android_1")
            put("transactions", JSONArray().put(JSONObject().apply {
                put("id", 10L); put("type", "EXPENSE"); put("title", "Local Unstamped"); put("amountPaise", 5000L); put("dateMillis", 2000L)
            }))
        }

        val merged = BackupSyncMerger.mergeBackupObjects(base, remote, local, preferLocalOnTie = true, nowMs = 9500L)
        assertEquals("Remote Clocked", merged.getJSONArray("transactions").getJSONObject(0).getString("title"))
    }

    @Test
    fun clampsFutureSkewedTimestampsBeyond24HoursDownToNow() {
        val nowMs = 1_700_000_000_000L
        val farFuture = nowMs + 10L * 86_400_000L
        val base = JSONObject().apply {
            put("exportedAt", nowMs - 10_000L)
            put("transactions", JSONArray().put(JSONObject().apply {
                put("id", 7L); put("title", "Base"); put("dateMillis", nowMs - 10_000L)
            }))
        }
        val skewedRemote = JSONObject().apply {
            put("exportedAt", farFuture)
            put("syncDeviceId", "web_1")
            put("syncFieldClocks", JSONObject().put("transactions:7", JSONObject().put("title", farFuture)))
            put("transactions", JSONArray().put(JSONObject().apply {
                put("id", 7L); put("title", "Future Skew"); put("dateMillis", nowMs - 10_000L)
            }))
        }
        val local = JSONObject().apply {
            put("exportedAt", nowMs - 5_000L)
            put("syncDeviceId", "android_1")
            put("syncFieldClocks", JSONObject().put("transactions:7", JSONObject().put("title", nowMs - 5_000L)))
            put("transactions", JSONArray().put(JSONObject().apply {
                put("id", 7L); put("title", "Local"); put("dateMillis", nowMs - 10_000L)
            }))
        }

        val merged = BackupSyncMerger.mergeBackupObjects(base, skewedRemote, local, preferLocalOnTie = true, nowMs = nowMs)
        assertEquals(nowMs, merged.getLong("exportedAt"))
        val mergedTitleClock = merged.getJSONObject("syncFieldClocks").getJSONObject("transactions:7").getLong("title")
        assertEquals(nowMs, mergedTitleClock)
    }

    @Test
    fun reorderedObjectKeysDoNotBumpFieldClocksOrOverwriteSecondaryObjects() {
        val prev = JSONObject().apply {
            put("transactions", JSONArray().put(JSONObject().apply {
                put("id", 1L)
                put("meta", JSONObject().put("a", 1).put("b", JSONObject().put("x", "hi").put("y", 2)))
            }))
        }
        val nextReordered = JSONObject().apply {
            put("transactions", JSONArray().put(JSONObject().apply {
                put("id", 1L)
                put("meta", JSONObject().put("b", JSONObject().put("y", 2.0).put("x", "hi")).put("a", 1))
            }))
        }
        val clocks = BackupSyncMerger.computeUpdatedFieldClocks(prev, nextReordered, JSONObject(), 5000L)
        assertEquals(0, clocks.length())

        val baseSec = JSONObject().put("k1", 1).put("k2", 2)
        val remoteSecReordered = JSONObject().put("k2", 2).put("k1", 1)
        val localSecUpdated = JSONObject().put("k1", 1).put("k2", 99)
        val merged = BackupSyncMerger.mergeBackupObjects(
            base = JSONObject().put("exportedAt", 1000L).put("hub2027", baseSec),
            remote = JSONObject().put("exportedAt", 9000L).put("hub2027", remoteSecReordered),
            local = JSONObject().put("exportedAt", 2000L).put("hub2027", localSecUpdated),
            preferLocalOnTie = false,
            nowMs = 9500L
        )
        assertEquals(99, merged.getJSONObject("hub2027").getInt("k2"))
    }

    @Test
    fun syncPaiseMirrorUpdatesPaiseWhenOnlyAmountChanged() {
        val base = JSONObject().apply {
            put("exportedAt", 1000L)
            put("transactions", JSONArray().put(JSONObject().apply {
                put("id", 15L)
                put("title", "Snacks")
                put("amountPaise", 10000L)
                put("amount", 100.0)
                put("dateMillis", 1000L)
            }))
        }
        val remote = JSONObject().apply {
            put("exportedAt", 2000L)
            put("transactions", JSONArray().put(JSONObject().apply {
                put("id", 15L)
                put("title", "Snacks")
                put("amountPaise", 10000L)
                put("amount", 250.5)
                put("dateMillis", 1000L)
            }))
        }
        val local = JSONObject(base.toString()).apply { put("exportedAt", 2100L) }

        val merged = BackupSyncMerger.mergeBackupObjects(base, remote, local, preferLocalOnTie = true, nowMs = 3000L)
        val tx = merged.getJSONArray("transactions").getJSONObject(0)
        assertEquals(250.5, tx.getDouble("amount"), 0.001)
        assertEquals(25050L, tx.getLong("amountPaise"))
    }

    @Test
    fun emptyStringWithNewerExplicitClockClearsFieldWithoutBase() {
        val remote = JSONObject().apply {
            put("exportedAt", 5000L)
            put("syncDeviceId", "web_1")
            put("syncFieldClocks", JSONObject().put("transactions:20", JSONObject().put("note", 5000L)))
            put("transactions", JSONArray().put(JSONObject().apply {
                put("id", 20L)
                put("type", "EXPENSE")
                put("title", "Tea")
                put("amountPaise", 2000L)
                put("note", "")
                put("dateMillis", 1000L)
            }))
        }
        val local = JSONObject().apply {
            put("exportedAt", 2000L)
            put("syncDeviceId", "android_1")
            put("syncFieldClocks", JSONObject().put("transactions:20", JSONObject().put("note", 2000L)))
            put("transactions", JSONArray().put(JSONObject().apply {
                put("id", 20L)
                put("type", "EXPENSE")
                put("title", "Tea")
                put("amountPaise", 2000L)
                put("note", "Old note")
                put("dateMillis", 1000L)
            }))
        }

        val merged = BackupSyncMerger.mergeBackupObjects(null, remote, local, preferLocalOnTie = true, nowMs = 6000L)
        assertEquals("", merged.getJSONArray("transactions").getJSONObject(0).getString("note"))
    }
}
