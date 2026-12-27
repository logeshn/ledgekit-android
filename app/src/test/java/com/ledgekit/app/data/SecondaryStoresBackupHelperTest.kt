package com.ledgekit.app.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SecondaryStoresBackupHelperTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        listOf(
            "ledgekit_hub_2027_v1",
            "ledgekit_reserve_lab_v1",
            "ledgekit_gps_odometer",
            "ledgekit_budget_enhancements",
            "ledgekit_feature_flags",
            "ledgekit_fx_rates",
            "ledgekit_automation_prefs",
            "ledgekit_extract_discarded"
        ).forEach { name ->
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    @Test
    fun exportAndRestoreRoundTripsAllSecondaryStores() {
        // Populate Hub2027
        Hub2027Store.saveTargetUpi(context, "vault@okicici", "My 2027 Vault")
        Hub2027Store.recordTodayDeposit(context, 47, "2027-01-01")

        // Populate ReserveLab
        ReserveLabStore.saveCustomMileage(context, 44.5)
        ReserveLabStore.saveAutoSyncFuelLog(context, false)

        // Populate GpsOdometer
        GpsOdometerStore.setOdometerKm(context, "My Bike", 12345.6)

        // Populate BudgetEnhancements
        BudgetEnhancementsStore.setSubLimit(context, budgetId = 1L, categoryId = 2L, limitPaise = 150000L)

        // Populate AppPreferences (FeatureFlags, FxRates, Automation, ExtractDiscarded)
        FeatureFlagsStore.setWeightTrackerEnabled(context, false)
        FxRateStore.setDisplayCurrencyCode(context, "USD")
        SpendAlertManager.setScreenPrivacyEnabled(context, true)
        ExtractDiscardedStore.saveAll(
            context,
            listOf(
                DiscardedExtractEntry(
                    fingerprint = "fp1",
                    title = "Spam Alert",
                    amountPaise = 10000L,
                    type = TxType.EXPENSE,
                    dateMillis = 1700000000000L,
                    sourceApp = "SMS"
                )
            )
        )

        val root = JSONObject()
        SecondaryStoresBackupHelper.exportAllInto(context, root)

        assertTrue(root.has("hub2027"))
        assertTrue(root.has("reserveLab"))
        assertTrue(root.has("gpsOdometer"))
        assertTrue(root.has("budgetEnhancements"))
        assertTrue(root.has("appPreferences"))

        // Clear all local prefs to simulate fresh device restore
        setUp()
        assertEquals("", Hub2027Store.getTargetUpiId(context))
        assertTrue(Hub2027Store.loadDeposits(context).isEmpty())
        assertTrue(FeatureFlagsStore.isWeightTrackerEnabled(context))

        // Restore from snapshot
        SecondaryStoresBackupHelper.restoreAllFrom(context, root)

        assertEquals("vault@okicici", Hub2027Store.getTargetUpiId(context))
        assertEquals(1, Hub2027Store.loadDeposits(context).size)
        assertEquals(47, Hub2027Store.loadDeposits(context).first().amountInr)
        assertEquals(44.5, ReserveLabStore.loadCustomMileage(context) ?: 0.0, 0.001)
        assertFalse(ReserveLabStore.loadAutoSyncFuelLog(context))
        assertEquals(12345.6, GpsOdometerStore.getOdometerKm(context, "My Bike"), 0.001)
        assertEquals(
            1,
            BudgetEnhancementsStore.deserializeSubLimits(
                context.getSharedPreferences("ledgekit_budget_enhancements", Context.MODE_PRIVATE)
                    .getString("category_sub_limits_v1", null)
            ).size
        )
        assertFalse(FeatureFlagsStore.isWeightTrackerEnabled(context))
        assertEquals("USD", FxRateStore.getDisplayCurrencyCode(context))
        assertTrue(SpendAlertManager.isScreenPrivacyEnabled(context))
        assertEquals(1, ExtractDiscardedStore.loadAll(context).size)
    }

    @Test
    fun backupChecksumIncludesOptionalSecondaryStores() {
        val snap = JSONObject().apply {
            put("wallets", JSONArray())
            put("categories", JSONArray())
            put("transactions", JSONArray())
            put("budgets", JSONArray())
            put("goals", JSONArray())
            put("associatedTitles", JSONArray())
            put("vaultOrders", JSONArray())
            put("hub2027", JSONObject().put("vault_target_upi_id", JSONObject().put("t", "s").put("v", "a@b")))
        }
        val checksum1 = BackupAndCsvManager.computeBackupChecksum(snap)
        snap.put("hub2027", JSONObject().put("vault_target_upi_id", JSONObject().put("t", "s").put("v", "c@d")))
        val checksum2 = BackupAndCsvManager.computeBackupChecksum(snap)
        assertTrue(checksum1 != checksum2)
    }
}
