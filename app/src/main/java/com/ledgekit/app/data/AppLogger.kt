package com.ledgekit.app.data

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

data class AppLogEntry(
    val id: Long,
    val timestampMillis: Long,
    val level: String,
    val tag: String,
    val message: String
)

/**
 * Logging facade with an in-memory ring buffer exposed as a [StateFlow]
 * for the hidden Developer Terminal in Settings.
 */
object AppLogger {
    private const val TAG = "LedgeKit"
    private const val MAX_ENTRIES = 600
    private val seq = AtomicLong(1L)
    private val lock = Any()
    private val buffer = ArrayDeque<AppLogEntry>(MAX_ENTRIES)
    private val _logs = MutableStateFlow<List<AppLogEntry>>(emptyList())
    val logs: StateFlow<List<AppLogEntry>> = _logs.asStateFlow()

    private fun record(level: String, tag: String, message: String, throwable: Throwable? = null) {
        val fullMsg = if (throwable != null) {
            val stack = throwable.stackTraceToString().lineSequence().take(6).joinToString("\n")
            "$message\n$stack"
        } else {
            message
        }
        val entry = AppLogEntry(
            id = seq.getAndIncrement(),
            timestampMillis = System.currentTimeMillis(),
            level = level,
            tag = tag,
            message = fullMsg
        )
        synchronized(lock) {
            if (buffer.size >= MAX_ENTRIES) buffer.removeFirst()
            buffer.addLast(entry)
            _logs.value = buffer.toList()
        }
    }

    fun debug(message: String, tag: String = "APP") {
        record("DBG", tag, message)
        if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, message)
    }

    fun info(message: String, tag: String = "APP") {
        record("INF", tag, message)
        if (Log.isLoggable(TAG, Log.INFO)) Log.i(TAG, message)
    }

    fun vault(message: String) {
        record("VLT", "VAULT", message)
        if (Log.isLoggable(TAG, Log.INFO)) Log.i(TAG, "[VAULT] $message")
    }

    fun warn(message: String, throwable: Throwable? = null, tag: String = "APP") {
        record("WRN", tag, message, throwable)
        Log.w(TAG, message, throwable)
    }

    fun error(message: String, throwable: Throwable? = null, tag: String = "APP") {
        record("ERR", tag, message, throwable)
        Log.e(TAG, message, throwable)
    }

    fun clear() {
        synchronized(lock) {
            buffer.clear()
            _logs.value = emptyList()
        }
    }

    fun exportText(): String {
        val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        return logs.value.joinToString("\n") { e ->
            "[${fmt.format(Date(e.timestampMillis))}] [${e.level}/${e.tag}] ${e.message}"
        }
    }
}
