package com.ledgekit.app.data

import android.util.Log

/**
 * Tiny logging facade. Debug logs are gated on [Log.isLoggable] so
 * release builds stay silent except for warnings/errors, and PII /
 * amounts never leak into logcat at scale.
 * Swap for Timber / Crashlytics later without touching call sites.
 */
object AppLogger {
    private const val TAG = "LedgeKit"

    fun debug(message: String) {
        if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, message)
    }

    fun info(message: String) {
        if (Log.isLoggable(TAG, Log.INFO)) Log.i(TAG, message)
    }

    fun warn(message: String, throwable: Throwable? = null) {
        Log.w(TAG, message, throwable)
    }

    fun error(message: String, throwable: Throwable? = null) {
        Log.e(TAG, message, throwable)
    }
}
