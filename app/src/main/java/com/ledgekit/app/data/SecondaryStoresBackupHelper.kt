package com.ledgekit.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Exports and restores all secondary SharedPreferences-backed LedgeKit modules so the
 * Full App Snapshot and Google Drive Sync cover every screen end-to-end without storing
 * device-local auth tokens or web session cookies.
 */
object SecondaryStoresBackupHelper {
    private const val PREFS_HUB_2027 = "ledgekit_hub_2027_v1"
    private const val PREFS_MEMORIES = MemoriesStore.PREFS_NAME
    private const val PREFS_HOLIDAYS = HolidayStore.PREFS_NAME
    private const val PREFS_RESERVE_LAB = "ledgekit_reserve_lab_v1"
    private const val PREFS_GPS_ODOMETER = "ledgekit_gps_odometer"
    private const val PREFS_BUDGET_ENHANCEMENTS = "ledgekit_budget_enhancements"
    private const val PREFS_FEATURE_FLAGS = "ledgekit_feature_flags"
    private const val PREFS_FX_RATES = "ledgekit_fx_rates"
    private const val PREFS_AUTOMATION = "ledgekit_automation_prefs"
    private const val PREFS_EXTRACT_DISCARDED = "ledgekit_extract_discarded"

    private val AUTOMATION_EXPORT_KEYS = setOf(
        "spend_alerts_enabled",
        "auto_drive_backup_freq",
        "screen_privacy_flag_secure"
    )

    val OPTIONAL_SNAPSHOT_KEYS = listOf(
        "hub2027",
        "memories",
        "holidays",
        "reserveLab",
        "gpsOdometer",
        "budgetEnhancements",
        "appPreferences"
    )

    fun exportAllInto(context: Context, root: JSONObject) {
        val appCtx = context.applicationContext
        runCatching { exportPrefsAsJson(appCtx, PREFS_HUB_2027) }
            .getOrNull()?.takeIf { it.length() > 0 }?.let { root.put("hub2027", it) }

        runCatching { exportPrefsAsJson(appCtx, PREFS_MEMORIES) }
            .getOrNull()?.takeIf { it.length() > 0 }?.let { root.put("memories", it) }

        runCatching { exportPrefsAsJson(appCtx, PREFS_HOLIDAYS) }
            .getOrNull()?.takeIf { it.length() > 0 }?.let { root.put("holidays", it) }

        runCatching { exportPrefsAsJson(appCtx, PREFS_RESERVE_LAB) }
            .getOrNull()?.takeIf { it.length() > 0 }?.let { root.put("reserveLab", it) }

        runCatching { exportPrefsAsJson(appCtx, PREFS_GPS_ODOMETER) }
            .getOrNull()?.takeIf { it.length() > 0 }?.let { root.put("gpsOdometer", it) }

        runCatching { exportPrefsAsJson(appCtx, PREFS_BUDGET_ENHANCEMENTS) }
            .getOrNull()?.takeIf { it.length() > 0 }?.let { root.put("budgetEnhancements", it) }

        runCatching {
            val prefsBundle = JSONObject()
            exportPrefsAsJson(appCtx, PREFS_FEATURE_FLAGS)
                .takeIf { it.length() > 0 }?.let { prefsBundle.put("featureFlags", it) }
            exportPrefsAsJson(appCtx, PREFS_FX_RATES)
                .takeIf { it.length() > 0 }?.let { prefsBundle.put("fxRates", it) }
            exportPrefsAsJson(appCtx, PREFS_AUTOMATION, allowedKeys = AUTOMATION_EXPORT_KEYS)
                .takeIf { it.length() > 0 }?.let { prefsBundle.put("automation", it) }
            exportPrefsAsJson(appCtx, PREFS_EXTRACT_DISCARDED)
                .takeIf { it.length() > 0 }?.let { prefsBundle.put("extractDiscarded", it) }
            if (prefsBundle.length() > 0) {
                root.put("appPreferences", prefsBundle)
            }
        }.onFailure { AppLogger.warn("Failed exporting appPreferences: ${it.message}", tag = "Backup") }
    }

    fun restoreAllFrom(context: Context, root: JSONObject) {
        val appCtx = context.applicationContext

        root.optJSONObject("hub2027")?.let { obj ->
            runCatching {
                restorePrefsFromJson(appCtx, PREFS_HUB_2027, obj)
                DailyReminderNotificationManager.rescheduleAll(appCtx)
            }.onFailure { AppLogger.warn("Hub2027 restore failed: ${it.message}", tag = "Restore") }
        }

        root.optJSONObject("memories")?.let { obj ->
            runCatching { restorePrefsFromJson(appCtx, PREFS_MEMORIES, obj) }
                .onFailure { AppLogger.warn("Memories restore failed: ${it.message}", tag = "Restore") }
        }

        root.optJSONObject("holidays")?.let { obj ->
            runCatching { restorePrefsFromJson(appCtx, PREFS_HOLIDAYS, obj) }
                .onFailure { AppLogger.warn("Holidays restore failed: ${it.message}", tag = "Restore") }
        }

        root.optJSONObject("reserveLab")?.let { obj ->
            runCatching { restorePrefsFromJson(appCtx, PREFS_RESERVE_LAB, obj) }
                .onFailure { AppLogger.warn("ReserveLab restore failed: ${it.message}", tag = "Restore") }
        }

        root.optJSONObject("gpsOdometer")?.let { obj ->
            runCatching { restorePrefsFromJson(appCtx, PREFS_GPS_ODOMETER, obj) }
                .onFailure { AppLogger.warn("GpsOdometer restore failed: ${it.message}", tag = "Restore") }
        }

        root.optJSONObject("budgetEnhancements")?.let { obj ->
            runCatching { restorePrefsFromJson(appCtx, PREFS_BUDGET_ENHANCEMENTS, obj) }
                .onFailure { AppLogger.warn("BudgetEnhancements restore failed: ${it.message}", tag = "Restore") }
        }

        root.optJSONObject("appPreferences")?.let { bundle ->
            bundle.optJSONObject("featureFlags")?.let { obj ->
                runCatching { restorePrefsFromJson(appCtx, PREFS_FEATURE_FLAGS, obj) }
            }
            bundle.optJSONObject("fxRates")?.let { obj ->
                runCatching { restorePrefsFromJson(appCtx, PREFS_FX_RATES, obj) }
            }
            bundle.optJSONObject("automation")?.let { obj ->
                runCatching {
                    restorePrefsFromJson(
                        appCtx,
                        PREFS_AUTOMATION,
                        obj,
                        allowedKeys = AUTOMATION_EXPORT_KEYS,
                        clearExisting = false
                    )
                }
            }
            bundle.optJSONObject("extractDiscarded")?.let { obj ->
                runCatching { restorePrefsFromJson(appCtx, PREFS_EXTRACT_DISCARDED, obj) }
            }
        }
    }

    internal fun exportPrefsAsJson(
        context: Context,
        prefsName: String,
        allowedKeys: Set<String>? = null
    ): JSONObject {
        val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val out = JSONObject()
        val entries = prefs.all.entries.sortedBy { it.key }
        for ((key, value) in entries) {
            if (allowedKeys != null && key !in allowedKeys) continue
            if (value == null) continue
            val entry = JSONObject()
            when (value) {
                is Boolean -> {
                    entry.put("t", "b")
                    entry.put("v", value)
                }
                is Int -> {
                    entry.put("t", "i")
                    entry.put("v", value)
                }
                is Long -> {
                    entry.put("t", "l")
                    entry.put("v", value)
                }
                is Float -> {
                    entry.put("t", "f")
                    entry.put("v", value.toDouble())
                }
                is String -> {
                    entry.put("t", "s")
                    entry.put("v", value)
                }
                is Set<*> -> {
                    entry.put("t", "ss")
                    val arr = JSONArray()
                    value.mapNotNull { it as? String }.sorted().forEach { arr.put(it) }
                    entry.put("v", arr)
                }
                else -> continue
            }
            out.put(key, entry)
        }
        return out
    }

    internal fun restorePrefsFromJson(
        context: Context,
        prefsName: String,
        obj: JSONObject,
        allowedKeys: Set<String>? = null,
        clearExisting: Boolean = true
    ) {
        val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        if (clearExisting) {
            editor.clear()
        }
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            if (allowedKeys != null && key !in allowedKeys) continue
            val entry = obj.optJSONObject(key) ?: continue
            when (entry.optString("t")) {
                "b" -> editor.putBoolean(key, entry.optBoolean("v"))
                "i" -> editor.putInt(key, entry.optInt("v"))
                "l" -> editor.putLong(key, entry.optLong("v"))
                "f" -> editor.putFloat(key, entry.optDouble("v").toFloat())
                "s" -> editor.putString(key, entry.optString("v"))
                "ss" -> {
                    val arr = entry.optJSONArray("v") ?: JSONArray()
                    val set = LinkedHashSet<String>()
                    for (i in 0 until arr.length()) {
                        set.add(arr.optString(i))
                    }
                    editor.putStringSet(key, set)
                }
            }
        }
        editor.commit()
    }
}
