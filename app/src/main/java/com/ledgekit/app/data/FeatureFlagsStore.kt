package com.ledgekit.app.data

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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
    private const val KEY_INCOME_TRACKING = "income_tracking_enabled"
    private const val KEY_DEBT_IN_EXPENSE_TRACKER = "debt_in_expense_tracker_enabled"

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

    private val _budgetRolloverEnabled = MutableStateFlow(false)
    @Volatile
    private var budgetRolloverInitialized = false

    fun isBudgetRolloverEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_BUDGET_ROLLOVER, false)

    fun budgetRolloverFlow(context: Context): StateFlow<Boolean> {
        if (!budgetRolloverInitialized) {
            synchronized(this) {
                if (!budgetRolloverInitialized) {
                    _budgetRolloverEnabled.value = isBudgetRolloverEnabled(context)
                    budgetRolloverInitialized = true
                }
            }
        }
        return _budgetRolloverEnabled.asStateFlow()
    }

    fun setBudgetRolloverEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_BUDGET_ROLLOVER, enabled).apply()
        budgetRolloverInitialized = true
        _budgetRolloverEnabled.value = enabled
    }

    private val _incomeTrackingEnabled = MutableStateFlow(true)
    @Volatile
    private var incomeTrackingInitialized = false

    fun isIncomeTrackingEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_INCOME_TRACKING, true)

    fun incomeTrackingFlow(context: Context): StateFlow<Boolean> {
        if (!incomeTrackingInitialized) {
            synchronized(this) {
                if (!incomeTrackingInitialized) {
                    _incomeTrackingEnabled.value = isIncomeTrackingEnabled(context)
                    incomeTrackingInitialized = true
                }
            }
        }
        return _incomeTrackingEnabled.asStateFlow()
    }

    fun setIncomeTrackingEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_INCOME_TRACKING, enabled).apply()
        incomeTrackingInitialized = true
        _incomeTrackingEnabled.value = enabled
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

    private val _debtInExpenseTrackerEnabled = MutableStateFlow(false)
    @Volatile
    private var debtInExpenseTrackerInitialized = false

    fun isDebtInExpenseTrackerEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_DEBT_IN_EXPENSE_TRACKER, false)

    fun debtInExpenseTrackerFlow(context: Context): StateFlow<Boolean> {
        if (!debtInExpenseTrackerInitialized) {
            synchronized(this) {
                if (!debtInExpenseTrackerInitialized) {
                    _debtInExpenseTrackerEnabled.value = isDebtInExpenseTrackerEnabled(context)
                    debtInExpenseTrackerInitialized = true
                }
            }
        }
        return _debtInExpenseTrackerEnabled.asStateFlow()
    }

    fun setDebtInExpenseTrackerEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_DEBT_IN_EXPENSE_TRACKER, enabled).apply()
        _debtInExpenseTrackerEnabled.value = enabled
        debtInExpenseTrackerInitialized = true
    }
}
