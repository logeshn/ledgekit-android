package com.ledgekit.app.data

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage

/**
 * Lightweight SharedPreferences-backed feature toggles & privacy kill switches.
 * Defaults preserve existing behavior while letting users hide optional modules,
 * disable live OrderVault WebView capture (pure offline archive mode), or opt into
 * monthly budget rollover.
 */
object FeatureFlagsStore {
    private const val PREFS_NAME = "ledgekit_feature_flags"
    private const val KEY_ORDERVAULT_WEB_CAPTURE = "ordervault_web_capture_enabled"
    private const val KEY_MILEAGE_MODULE = "mileage_module_enabled"
    private const val KEY_WEIGHT_TRACKER = "weight_tracker_enabled"
    private const val KEY_BUDGET_ROLLOVER = "budget_rollover_enabled"

    fun isOrderVaultWebCaptureEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_ORDERVAULT_WEB_CAPTURE, true)

    fun setOrderVaultWebCaptureEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ORDERVAULT_WEB_CAPTURE, enabled).apply()
    }

    fun isMileageModuleEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_MILEAGE_MODULE, true)

    fun setMileageModuleEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_MILEAGE_MODULE, enabled).apply()
    }

    fun isWeightTrackerEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_WEIGHT_TRACKER, true)

    fun setWeightTrackerEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_WEIGHT_TRACKER, enabled).apply()
    }

    fun isBudgetRolloverEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_BUDGET_ROLLOVER, false)

    fun setBudgetRolloverEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_BUDGET_ROLLOVER, enabled).apply()
    }

    /**
     * Wipes all OrderVault WebView cookies and WebStorage (IndexedDB / localStorage)
     * for clean per-platform session isolation.
     */
    fun clearOrderVaultWebSession(onDone: () -> Unit = {}) {
        runCatching { WebStorage.getInstance().deleteAllData() }
        val cm = CookieManager.getInstance()
        cm.removeAllCookies {
            cm.flush()
            onDone()
        }
    }
}
