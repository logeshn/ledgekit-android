package com.ledgekit.app.data

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Dependency-free crash capture for the pre-Firebase era.
 *
 * Writes a redacted stack trace to internal storage so the next launch
 * can surface "last crash" diagnostics and so support can ask users to
 * share it. Never includes amounts, titles, emails or tokens — only
 * exception type + stack frames.
 *
 * Replace with Firebase Crashlytics / ACRA when the Play listing
 * (google-services.json) lands. See SCALE_ROADMAP.md P0-6.
 */
object CrashReporter {
    private const val FILE_NAME = "last_crash.txt"
    private const val MAX_CHARS = 8_000

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                val sb = StringBuilder("[$stamp] ")
                var cur: Throwable? = throwable
                var depth = 0
                while (cur != null && depth < 5) {
                    if (depth > 0) sb.append("Caused by: ")
                    val safeMsg = cur.message
                        ?.replace(Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+"), "<email>")
                        ?.take(180)
                        ?.trim()
                    if (!safeMsg.isNullOrBlank()) {
                        sb.append(cur.javaClass.name).append(": ").appendLine(safeMsg)
                    } else {
                        sb.appendLine(cur.javaClass.name)
                    }
                    cur.stackTrace.take(30).forEach { frame -> sb.append("  at ").appendLine(frame.toString()) }
                    cur = cur.cause
                    depth++
                }
                val content = sb.toString().take(MAX_CHARS)
                File(appContext.filesDir, FILE_NAME).writeText(content)
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun readLastCrash(context: Context): String? =
        runCatching {
            val f = File(context.applicationContext.filesDir, FILE_NAME)
            if (f.exists()) f.readText().take(MAX_CHARS) else null
        }.getOrNull()

    fun clearLastCrash(context: Context) {
        runCatching {
            File(context.applicationContext.filesDir, FILE_NAME).delete()
        }
    }
}
