package com.ledgekit.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Crash-proof atomic write-ahead local shadow mirror.
 *
 * On every save:
 * 1. Writes new JSON to <key>.tmp
 * 2. Verifies JSON is well-formed (never overwrites good data with a truncated/corrupt write)
 * 3. Rotates previous <key>_latest.json -> <key>_prev.json (deleting any older generation)
 * 4. Renames <key>.tmp -> <key>_latest.json and cleans up stale temp files
 *
 * Keeps at most 2 compact files per store (_latest + _prev) so disk usage never grows,
 * while guaranteeing automatic recovery if primary SharedPreferences/DB is ever corrupted.
 */
object AtomicShadowBackup {
    private const val DIR_NAME = "ledgekit_shadow_vault"

    private fun vaultDir(context: Context): File =
        File(context.filesDir, DIR_NAME).apply { if (!exists()) mkdirs() }

    private fun isValidJson(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        return runCatching {
            when {
                trimmed.startsWith("{") -> JSONObject(trimmed)
                trimmed.startsWith("[") -> JSONArray(trimmed)
                else -> return false
            }
            true
        }.getOrDefault(false)
    }

    fun writeAtomic(context: Context, key: String, jsonPayload: String): Boolean {
        if (!isValidJson(jsonPayload)) return false
        return runCatching {
            val dir = vaultDir(context)
            val tmpFile = File(dir, "${key}.tmp")
            val latestFile = File(dir, "${key}_latest.json")
            val prevFile = File(dir, "${key}_prev.json")

            // 1. Write & flush temp file
            tmpFile.writeText(jsonPayload, Charsets.UTF_8)

            // 2. Verify temp file integrity before touching existing backups
            val verifyRead = tmpFile.readText(Charsets.UTF_8)
            if (!isValidJson(verifyRead)) {
                tmpFile.delete()
                return false
            }

            // 3. Rotate latest -> prev (cleaning up older prev automatically)
            if (latestFile.exists()) {
                if (prevFile.exists()) prevFile.delete()
                latestFile.renameTo(prevFile)
            }

            // 4. Promote tmp -> latest
            val promoted = tmpFile.renameTo(latestFile)
            if (!promoted) {
                latestFile.writeText(jsonPayload, Charsets.UTF_8)
                tmpFile.delete()
            }

            // 5. Clean up any stray .tmp files for this key
            dir.listFiles()?.forEach { f ->
                if (f.name.startsWith("${key}") && f.name.endsWith(".tmp")) {
                    f.delete()
                }
            }
            true
        }.getOrDefault(false)
    }

    /**
     * Reads the healthiest available shadow copy: prefers _latest.json,
     * falls back automatically to _prev.json if _latest is missing or corrupted.
     */
    fun readHealthyJson(context: Context, key: String): String? {
        val dir = vaultDir(context)
        val candidates = listOf(
            File(dir, "${key}_latest.json"),
            File(dir, "${key}_prev.json")
        )
        for (file in candidates) {
            if (!file.exists()) continue
            val content = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: continue
            if (isValidJson(content)) return content
        }
        return null
    }

    fun lastBackupMillis(context: Context, key: String): Long {
        val latest = File(vaultDir(context), "${key}_latest.json")
        return if (latest.exists()) latest.lastModified() else 0L
    }
}
